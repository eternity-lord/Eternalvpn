pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        // Local AARs (AndroidLibXrayLite / hev-socks5-tunnel JNI libs).
        // See scripts/fetch-native-libs.sh
        flatDir { dirs("libs") }
    }
}

rootProject.name = "EternalVPN"

include(":app")
include(":core-parser")
include(":core-brain")
include(":core-engine")
include(":core-tester")
include(":data")
include(":ui")
