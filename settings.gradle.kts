pluginManagement {
    repositories {
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        // Google's mirror of Maven Central is tried first: Maven Central itself has answered
        // 429 Too Many Requests on CI runners, which failed a build before any code was compiled.
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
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
        // Check Mozilla first for GeckoView only so Maven Central rate limits (429) never abort resolution.
        maven("https://maven.mozilla.org/maven2/") {
            content {
                includeGroup("org.mozilla.geckoview")
            }
        }
        google()
        // Same mirror first, so a Maven Central rate limit cannot fail the test classpath.
        maven("https://maven-central.storage-download.googleapis.com/maven2/")
        mavenCentral()
    }
}

rootProject.name = "jestk-browser"
include(":app")
include(":core-shared")
include(":desktop-app")
