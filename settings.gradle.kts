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
// No toolchain auto-provisioning plugin: CI installs JDK 17 and
// gradle/gradle-daemon-jvm.properties pins toolchainVersion=17, so the build must not
// depend on resolving an external plugin (it broke one CI run when the portal hiccuped).
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "jestk-browser"
include(":app")
