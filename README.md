# RommSaveSyncer

An Android app for the AYN Thor, intended to exchange emulator saves with CabinetOS through
[RomM](https://github.com/rommapp/romm). The app currently displays a title screen. The shared
Kotlin core includes a RomM client and a Docker test harness. Save synchronization is still planned.

See the [milestones](docs/PLAN.md), [glossary](GLOSSARY.md) and [design decisions](docs/adr).
The project is licensed under [GPL-3.0](LICENSE).

## Build and test

Use JDK 21 and an Android SDK with platforms 37.0 and 37.1 and build tools 36.0.0. Set
`ANDROID_HOME` or put `sdk.dir` in an untracked `local.properties`. The minimum device version
is Android 13 (API 33). The JVM target runs the shared tests on the development machine.

Run these commands from the repository root. In PowerShell use `.\gradlew.bat` in place of `./gradlew`.

```sh
./gradlew check
./gradlew integrationTest -Promm=docker
./gradlew :android:app:assembleDebug
```

- `check` runs unit tests (including the Robolectric launch test), ktlint, detekt and Android lint.
- Integration tests require a running Docker engine. They start an isolated RomM 5.5.2 environment.
  See [the harness](testing/romm-harness). The client requires RomM 5.5.2 or newer.
- The debug APK is written to `android/app/build/outputs/apk/debug/app-debug.apk`.
  Its application ID ends in `.debug` so it keeps separate app data.

[CI](.github/workflows/ci.yml) runs these steps on Ubuntu and uploads the debug APK.
