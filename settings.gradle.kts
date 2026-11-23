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

// `-Prommsavesyncer.spikeOnly` configures just the S1 spike, so spikes/s1-gamemode/build-linux.ps1
// can build it in a Docker container that has no Android SDK or CMake.
if (providers.gradleProperty("rommsavesyncer.spikeOnly").isPresent) {
    include(":spikes:s1-gamemode")
} else {
    include(
        ":core:model",
        ":core:romm",
        ":core:db",
        ":core:saves",
        ":core:matching",
        ":core:engine",
        ":core:ipc",
        ":ui:shared",
        ":desktop:app",
        ":desktop:platform",
        ":desktop:hooks",
        ":android:app",
        ":testing:romm-harness",
        ":testing:fixtures",
        ":spikes:s1-gamemode",
    )
}
