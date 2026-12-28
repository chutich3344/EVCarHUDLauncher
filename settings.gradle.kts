pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        // Keep large Robolectric test artifacts off rate-limited shared runner endpoints.
        if (System.getenv("GITHUB_ACTIONS") == "true") {
            maven("https://maven-central.storage-download.googleapis.com/maven2") {
                content { includeGroup("org.robolectric") }
            }
        }
        mavenCentral()
    }
}

rootProject.name = "EVLauncherV39"
include(":app")
