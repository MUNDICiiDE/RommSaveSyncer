---
name: s1-spike-gotchas
description: S1 spike (spikes/s1-gamemode) findings: dbus-java 5.2.0 / JNA / Compose desktop module setup and detekt traps
metadata:
  type: project
---

- Spike module `:spikes:s1-gamemode` is included from settings.gradle.kts; `-Prommsavesyncer.spikeOnly` includes only it (used by build-linux.ps1 in Docker, avoids Android SDK/CMake).
- dbus-java 5.2.0 typed-proxy API compiles as written: `DBusConnectionBuilder.forSessionBus().build()`, `Tuple`/`Struct` with `@field:Position @JvmField val`, `DBusSignal` nested in the interface, `addSigHandler(Class, DBusInterface, DBusSigHandler)` returns AutoCloseable. Runtime behaviour on a real bus is unverified.
- detekt: `@Position(3)` trips MagicNumber (suppress per class); TooGenericExceptionCaught needs `@Suppress`; TooManyFunctions pushed Secret code into several files; line limit 120 hits string templates.
- Tester-caught (round 1): Tuple array fields (`Array<DBusPath>`) fail to deserialize, use `List<@JvmSuppressWildcards X>`; jpackage app image has no lib/runtime/bin; Compose `application{}` exitProcess hangs in libGLX destructor, use `application(exitProcessOnExit=false)` + libc `_exit` (ProcessExit.kt). Never chmod globs that may not exist under `set -e`.
- Run ktlintFormat as its own gradle invocation before ktlintCheck (same invocation checks stale files).
- ktlint wants `class X(\n val a,\n)` one param per line even for single param; `./gradlew :spikes:s1-gamemode:ktlintFormat` works from the Writer.
