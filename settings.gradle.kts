pluginManagement {
    // FakeStation single-APK: local-maven has no com.android.library
    // plugin marker; map the id to the AGP module that is present.
    resolutionStrategy {
        eachPlugin {
            if (requested.id.id == "com.android.library") {
                useModule("com.android.tools.build:gradle:9.2.1")
            }
        }
    }
    repositories {
        maven { url = uri("file:///home/hatch/workspace/fakestation-cores/armsx2-spike/local-maven") }
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        maven { url = uri("file:///home/hatch/workspace/fakestation-cores/armsx2-spike/local-maven") }
        // Discord Social SDK ships as a local .aar. Consumed as a dependency rather than unpacked
        // by hand: hand-staging silently dropped its consumer proguard rules (crash at boot), its
        // <queries> entry, and its androidx.browser dependency (sign-in completed and the result
        // was discarded). An .aar is its manifest and dependency graph too, not just a .so.
        // The SDK .aar itself is NOT in this repository: Discord's terms permit shipping it inside
        // a working application but not republishing the raw SDK, so private release CI supplies it
        // through DISCORD_SDK_DIR. app/libs stays on the list for any other local .aar and for
        // developers who keep their own copy there.
        val discordSdkDir = providers.environmentVariable("DISCORD_SDK_DIR").orNull
            ?: providers.gradleProperty("DISCORD_SDK_DIR").orNull
        flatDir { dirs(listOfNotNull("app/libs", discordSdkDir)) }
    }
}

rootProject.name = "ARMSX2"
include(":app")
include(":ppsspp")
include(":ps3core")
 