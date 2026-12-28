pluginManagement {
    includeBuild("build-logic")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositoriesMode = RepositoriesMode.FAIL_ON_PROJECT_REPOS
    repositories {
        google()
        mavenCentral()
    }
}

rootProject.name = "RommSaveSyncer"

include(
    ":core:model",
    ":core:romm",
    ":core:db",
    ":core:saves",
    ":core:matching",
    ":core:engine",
    ":android:app",
    ":testing:romm-harness",
    ":testing:fixtures",
)
