package com.jettstation.app;

import android.app.Activity;
import android.net.Uri;
import android.os.Bundle;
import android.util.Base64;
import android.view.Gravity;
import android.view.ViewGroup;
import android.webkit.WebSettings;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.InputStream;

/** Embedded WASM (EmulatorJS) player — OPTIONAL retro systems
 *  (PS1/N64/SNES/GBA/NES/NDS, PSP optional). Native PS2/PS3/PSP
 *  internal cores remain the default; this never replaces them.
 *  Cores load from the EmulatorJS CDN (cdn.emulatorjs.org, GPL
 *  project) into the WebView cache (pruned at 512MB). No Sony
 *  BIOS/firmware is shipped; PS1/PSP WASM may need user BIOS. */
public class WasmActivity extends Activity {
    private WebView web;

    @Override protected void onCreate(Bundle saved) {
        super.onCreate(saved);
        String core = getIntent().getStringExtra("core");
        if (core == null) core = "nes";
        String title = getIntent().getStringExtra("title");
        String uriStr = getIntent().getStringExtra("uri");
        String streamUrl = getIntent().getStringExtra("streamUrl");

        FrameLayout root = new FrameLayout(this);
        root.setBackgroundColor(0xFF000000);
        web = new WebView(this);
        root.addView(web, new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                ViewGroup.LayoutParams.MATCH_PARENT));
        // Overlay: fullscreen, topbar 48dp, pill controls, danger quit.
        LinearLayout bar = new LinearLayout(this);
        bar.setOrientation(LinearLayout.HORIZONTAL);
        bar.setGravity(Gravity.CENTER_VERTICAL);
        bar.setPadding(dp(12), 0, dp(12), 0);
        bar.setBackgroundColor(0xCC0B1220);
        TextView label = new TextView(this);
        label.setText((title != null ? title : "Embedded") + " · WASM " + core);
        label.setTextColor(0xFFFFFFFF);
        label.setTextSize(13);
        bar.addView(label, new LinearLayout.LayoutParams(0,
                ViewGroup.LayoutParams.WRAP_CONTENT, 1f));
        bar.addView(pill("Quick Save", v -> js(
                "try{EJS_emulator.gameManager.quickSave(1)}catch(e){}")));
        bar.addView(pill("Quick Load", v -> js(
                "try{EJS_emulator.gameManager.quickLoad(1)}catch(e){}")));
        Button quit = pill("Quit", v -> finish());
        quit.setTextColor(0xFFFF6B6B); // danger
        bar.addView(quit);
        FrameLayout.LayoutParams barLp = new FrameLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT, dp(48), Gravity.TOP);
        root.addView(bar, barLp);
        setContentView(root);

        WebSettings ws = web.getSettings();
        ws.setJavaScriptEnabled(true);
        ws.setDomStorageEnabled(true);
        ws.setCacheMode(WebSettings.LOAD_DEFAULT);
        ws.setMediaPlaybackRequiresUserGesture(false);
        web.setWebViewClient(new WebViewClient());
        pruneCache512();

        String gameUrl = streamUrl;
        if (gameUrl == null && uriStr != null) gameUrl = blobDataUrl(Uri.parse(uriStr));
        if (gameUrl == null) {
            Toast.makeText(this, "Embedded: could not read ROM (64MB cap)",
                    Toast.LENGTH_LONG).show();
            finish();
            return;
        }
        String html = "<!DOCTYPE html><html><head><meta name='viewport' "
            + "content='width=device-width,initial-scale=1'>"
            + "<style>html,body{margin:0;background:#000;height:100%}"
            + "#game{width:100%;height:100%;padding-top:48px;box-sizing:border-box}</style>"
            + "</head><body><div id='game'></div><script>"
            + "EJS_player='#game';EJS_core='" + core + "';"
            + "EJS_gameUrl='" + gameUrl + "';"
            + "EJS_pathtodata='https://cdn.emulatorjs.org/latest/data/';"
            + "EJS_startOnLoaded=true;"
            + "</script><script src='https://cdn.emulatorjs.org/latest/data/loader.js'>"
            + "</script></body></html>";
        web.loadDataWithBaseURL("https://cdn.emulatorjs.org/", html,
                "text/html", "UTF-8", null);
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }
    private Button pill(String text, android.view.View.OnClickListener l) {
        Button b = new Button(this);
        b.setText(text);
        b.setAllCaps(false);
        b.setTextSize(12);
        b.setTextColor(0xFFFFFFFF);
        b.setOnClickListener(l);
        return b;
    }
    private void js(String code) { web.evaluateJavascript(code, null); }

    /** Local picker blob: ROM bytes as data URL (retro ROMs are small). */
    private String blobDataUrl(Uri uri) {
        try (InputStream in = getContentResolver().openInputStream(uri)) {
            if (in == null) return null;
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buf = new byte[65536];
            int n;
            while ((n = in.read(buf)) > 0) {
                out.write(buf, 0, n);
                if (out.size() > 64 * 1024 * 1024) return null;
            }
            return "data:application/octet-stream;base64,"
                    + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
        } catch (Exception e) { return null; }
    }

    /** Cache cap 512MB: prune oldest WebView cache files. */
    private void pruneCache512() {
        new Thread(() -> {
            try {
                long cap = 512L * 1024 * 1024, total = 0;
                java.util.List<File> files = new java.util.ArrayList<>();
                collect(getCacheDir(), files);
                files.sort(java.util.Comparator.comparingLong(File::lastModified));
                for (File f : files) total += f.length();
                for (File f : files) {
                    if (total <= cap) break;
                    total -= f.length();
                    //noinspection ResultOfMethodCallIgnored
                    f.delete();
                }
            } catch (Exception ignored) { }
        }).start();
    }
    private void collect(File dir, java.util.List<File> out) {
        File[] kids = dir.listFiles();
        if (kids == null) return;
        for (File k : kids) {
            if (k.isDirectory()) collect(k, out); else out.add(k);
        }
    }

    @Override protected void onPause() {
        super.onPause();
        if (web != null) web.onPause(); // XMB polling pauses while active
    }
    @Override protected void onResume() {
        super.onResume();
        if (web != null) web.onResume();
    }
    @Override protected void onDestroy() {
        if (web != null) web.destroy();
        super.onDestroy();
    }
}
