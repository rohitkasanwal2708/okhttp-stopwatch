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

rootProject.name = "okhttp-stopwatch-root"

// The module names are the artifact names.
include(":okhttp-stopwatch", ":okhttp-stopwatch-no-op", ":sample")
project(":okhttp-stopwatch").projectDir = file("library")
project(":okhttp-stopwatch-no-op").projectDir = file("library-no-op")
