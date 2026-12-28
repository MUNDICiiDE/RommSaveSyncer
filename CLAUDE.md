# RommSaveSyncer

Read the current milestone in [docs/PLAN.md](docs/PLAN.md) before making changes.
The app targets the AYN Thor. Keep the JVM target for core tests and the Docker harness.

Use the [build and test commands](README.md#build-and-test) from the repository root.
Run `./gradlew :android:app:testDebugUnitTest` for a focused Android launch check.
Run `./gradlew integrationTest -Promm=docker` separately when verifying RomM behavior.
