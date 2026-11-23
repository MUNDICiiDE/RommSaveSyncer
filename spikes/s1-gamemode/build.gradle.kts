// Throwaway spike S1 (Bazzite Game Mode). Not part of any release artifact or CI upload.
plugins {
    id("rommsavesyncer.jvm-library")
    id("rommsavesyncer.compose")
}

dependencies {
    implementation(compose.desktop.currentOs)
    implementation(libs.jna)
    implementation(libs.dbus.java.core)
    implementation(libs.dbus.java.transport)
    runtimeOnly(libs.slf4j.nop)
}

compose.desktop {
    application {
        mainClass = "dev.rommsavesyncer.spikes.s1.MainKt"

        nativeDistributions {
            packageName = "s1-gamemode"
            packageVersion = "1.0.0"
            // Throwaway: skip working out the jlink module list for dbus-java and JNA.
            includeAllModules = true
        }
    }
}
