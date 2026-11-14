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
        mavenCentral()
    }
}

rootProject.name = "ScidPocket"
// ":app" kommt dazu, sobald app/build.gradle.kts existiert (siehe STAND.md Abschnitt 0).
include(":chess", ":uci", ":scidcore", ":engines")
