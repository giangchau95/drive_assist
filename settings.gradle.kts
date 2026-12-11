pluginManagement {
    includeBuild("build-logic")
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
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
    }
}

rootProject.name = "DriveAssist"

enableFeaturePreview("TYPESAFE_PROJECT_ACCESSORS")

// The legacy apktool project (src/, tools/release.sh) keeps living next to this build
// until cut-over; Gradle never touches it.

include(":app")

include(":core:common")
include(":core:model")
include(":core:network")
include(":core:prefs")
include(":core:vehicle")
include(":core:data")
include(":core:database")
include(":core:engine")
include(":core:car-stubs")
include(":core:designsystem")
include(":core:testing")

include(":feature:update")
include(":feature:trends")
include(":feature:charging")
include(":feature:daily")
include(":feature:apps")
include(":feature:dashboard")
include(":feature:inspector")
