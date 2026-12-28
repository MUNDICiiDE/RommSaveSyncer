# RommSaveSyncer — Technical Plan (Thor-only rework)

Status: **M4 and the RomM 5.5.2 baseline verified locally. The remaining Thor-only rework is a draft (2026-12-28).** This replaces the plan approved 2026-11-22 (Windows, Bazzite and Android). The scope change was decided by the user: the app now targets **only the AYN Thor**, and the Thor exchanges Saves with **CabinetOS** through the same RomM server. Settled design: [GLOSSARY.md](../GLOSSARY.md) (changes listed in section 4.6), [ADR 0002](adr/0002-gpl-3-license.md). [ADR 0001](adr/0001-hybrid-launch-detection.md) and [ADR 0003](adr/0003-autosave-slot-convention.md) are to be superseded (section 4.6).

## Milestones

- [x] M1: Scaffolding and CI. *Now obsolete in it: the Windows job, MSI, Linux tarball, Compose desktop hello window, and the host-JNI sigil build.*
- [x] M2: Dockerized RomM test harness. *Now obsolete in it: the `rommapp/romm:5.4.1` pin (CabinetOS needs RomM 5.5+).*
- [x] M3: RomM client and device authorization. *Now obsolete in it: negotiate, sync sessions and slot uploads as the sync path (replaced by channels and snapshots), and the 5.4.1 version floor. Device auth, ROMs, play sessions, heartbeat and save download stay.*
- [x] M4: Android-only cleanup and RomM 5.5.2 baseline (verified locally, hosted CI pending)
- [ ] M5: RomM conversion fixtures and layout checks (5.5.2 harness and version floor moved to M4)
- [ ] S2: Spike: Thor game identification, emulator inventory and NeoStation media
- [ ] M6: Channels and snapshots client
- [ ] M7: Cross-emulator conversion matrix against Docker RomM
- [ ] M8: Local state DB, token store, outbox
- [ ] M9: Thor emulator registry and save locator
- [ ] M10: Game Match
- [ ] M11: Sync engine on channels (decisions, conflicts, backups)
- [ ] M12: Android shell: onboarding, sign-in, foreground service, Background Pull
- [ ] M13: App screens: conflict, Manual Match, game detail, Save Versions, settings
- [ ] M14: Unwrapped detection, post-exit upload, play sessions
- [ ] M15: Thor bottom-screen dashboard and DS/3DS notifications
- [ ] M16: v1 hardening and release

Dropped: S1 and old M8–M15 (desktop). Old M4–M7 and M16–M19 are kept, trimmed and renumbered (mapping in section 8).

Later (not v1): PS2, PSP, 3DS, Wii, Switch; save states; shared memory cards (Dolphin raw card, DuckStation shared card) through RomM's container merge or on-device sigil; an optional NeoStation custom-launch contribution (issue #501).

## 1. Summary

- **Stack (unchanged language, slimmer build):** Kotlin 2.4.21. Core modules stay **Kotlin Multiplatform with `jvm()` + Android targets**. The JVM target runs fast unit tests and the Testcontainers suite, and the Android target compiles the same code against the real Android API. The UI moves into `android:app` with **Jetpack Compose**. Compose Multiplatform, desktop modules, `core:ipc` and `ui:shared` go.
- **Interop with CabinetOS is the main design driver.** Current CabinetOS (MMagTech/cabinetos, an MIT-licensed console OS built on Bazzite) needs **RomM 5.5 or newer** (it is tested on 5.5.2). It stores each game's Save in RomM's **save channel `default`** as **snapshots**, pushed once after the game closes. It registers every console as one Device `cabinetos`, and it lets **RomM convert** other apps' Saves through the sigil copy built into the server. The Thor will do the same: RomM 5.5.2 is the floor, it pushes snapshots into `default`, and it downloads with `GET /api/saves/{id}/content?core=<sigil layout id>` so the server converts.
- **No on-device sigil in v1.** RomM 5.5.2 builds in argosy-sigil at commit `a82df252` and converts between emulators on download. CabinetOS relies on this too. That removes the sigil submodule, the NDK build, the host-JNI build and `native/msvc-compat`. Cross-emulator correctness is tested where it actually happens, against the real server in Docker (M7). Where a Thor emulator has no sigil layout, a small in-house converter fills the gap, with the server's sigil as its test oracle.
- **Sync decisions are still made by the client**, now using RomM's snapshot concurrency. Each game keeps a baseline of `(channel id, base snapshot id, local file hash)`. Each push names `expected_current_id`. If another device moved the channel meanwhile, RomM keeps the push as a **branch** (409), which becomes a Conflict for the user. Nothing is ever deleted.
- **Detection stays unwrapped** (ADR 0001's wrapped launch is gone). The app watches UsageStats and Shizuku for emulator start and exit, uploads after exit, and Background Pulls while nothing runs. It shows a bottom-screen dashboard through the Presentation API while a single-screen game runs.
- **Tests:** JVM unit tests with fakes, Robolectric and Roborazzi for Android components and screen layouts at 1240×1080, and Testcontainers with pinned `rommapp/romm:5.5.2`. The Testcontainers suite includes a **simulated CabinetOS device** that sends the same requests CabinetOS sends. CI is a single Linux job that produces the APK.

## 2. Requirements and constraints

**Hard (settled by the user):**
- Thor-only Android app. AYN Thor: Android 13, bottom screen 1240×1080 (Android treats it as an external display), NeoStation frontend with its own sync turned off, mostly standalone emulators, unrooted, sideloading allowed.
- Exchange Saves with CabinetOS through the same RomM server (romm.curious-coders.com).
- Syncs Saves only, never Save States.
- Unwrapped detection: sync after the game exits, plus Background Pull while idle. Nothing syncs during play.
- The user resolves Conflicts. Deletions are never synced. Manual Match is the fallback.
- Play Sessions are recorded in RomM.
- The user can choose Save Locations.
- Local Backups and Save Versions.
- v1 systems: GB/GBC, GBA, NES, SNES, N64, DS, PS1, GameCube.
- The app is hidden when idle. While a game runs, the bottom-screen dashboard shows box art and fanart behind a dark scrim; art comes from RomM first, with NeoStation's scraped media optional.
- DS/3DS games get notifications instead of the dashboard.
- The existing Thor mockups still apply.
- S2 stays early.
- Milestones are small and verifiable by an automated Tester where possible.
- ADR 0002 (GPL-3.0) stays.
- Android-only project: desktop pieces are removed. M3's RomM client, the M2 harness, the fixtures and the lint setup are kept.
- From the 2026-11-22 answers still in force:
  - Display over other apps and the battery-optimization exemption are allowed.
  - The losing copy of a Conflict is kept, both on RomM and as a Local Backup.
  - Background Pull runs every 5 minutes.
  - Release APKs are signed with a free self-generated key kept in GitHub secrets.

**Provisional, challenged by this research:**
- **"RomM 5.4.1".** The brief and the old plan pin 5.4.1, but current CabinetOS needs RomM 5.5 or newer. On an older server it "neither reads nor writes saves or states" and holds console updates back. Either the server is already on 5.5.x, or CabinetOS is not actually syncing Saves yet. The plan assumes **5.5.2** (Q1).
- **ADR 0003's `autosave` slot.** CabinetOS doesn't use slots. RomM 5.5 maps the legacy slots `autosave` and `default` onto the channel `default`, but its legacy bridge refuses to make an upload the channel's current Save when the upload comes from a different emulator than the one holding it. That is exactly the Thor-vs-CabinetOS case (for example a DuckStation card against PCSX ReARMed). So the Thor must use the snapshot API, with the same channel name CabinetOS uses. The intent of ADR 0003 holds (be visible to the other clients); only the mechanism changes.
- **Sigil on the device (old M6).** No longer needed for v1. See section 3.

## 3. CabinetOS findings and what the Thor must do

Sources are CabinetOS `main` as of 2026-12-28 (last push 2026-12-28) and RomM 5.5.2 source. See section 11.

### 3.1 How CabinetOS syncs

| Question | Finding (primary source) |
|---|---|
| Client | CabinetOS's own C++ frontend (`frontend/src/romm_*.cpp`, `savepush.cpp`, `saves.cpp`) talks to RomM directly. It uses no sync daemon, and the 5.4 negotiate protocol isn't used for Saves. |
| RomM API | RomM 5.5 **save channels and snapshots**: `GET /api/channels?rom_file_id=…` (repeatable, one request for all of a game's files), `GET /api/snapshots?channel_id=`, and `POST /api/snapshots` (multipart `manifest` + parts) with `expected_current_id`; a 409 response carries `branch`, `current` and `reason`. Downloads use `GET /api/saves/{id}/content?core=&option=&profile=`. Plus `/api/play-sessions`, `/api/heartbeat` and `/api/auth/device/*`. The full call list is in `ci/romm-api-uses.txt`. |
| RomM version | "RomM 5.5 or newer. Tested with 5.5.2" (`docs/wiki/romm.md`). Older servers: saves stay on the console. PR #722, which moved saves to channels, was merged 2026-11-22, and consoles update through System update (often several times a day). |
| Device registration | The device flow with `client_device_identifier: "cabinetos"`, `name: "CabinetOS"`, `client: "cabinetos"` and `platform: "linux"`. **All CabinetOS consoles share one RomM Device.** |
| Slot / channel naming | Channel **`default`** (RomM's `DEFAULT_CHANNEL_LABEL`) for normal progress, and **`softcore`** when the newest channel is a hardcore one from another app. There are no slots. RomM maps the legacy slots `autosave` and `default` to the channel `default` (`handler/snapshots/legacy.py`). |
| Push timing | Once, after the game closes, as one snapshot (the Save plus CabinetOS's states). Retried at start-up, every 5 minutes, and when the server returns. |
| Save format pushed | `save.format: "native"`, the emulator's own file. The manifest carries `emulator` (CabinetOS's tag, for example `mgba-native`, `gambatte-native`, `dolphin`) and `core` (sigil's spelling, for example `mgba`, `gambatte`, `mupen64plus_next`, `melonds`, `pcsx_rearmed`, `dolphin`). |
| Which Save wins | **Automatic, no prompt.** An unsent local Save wins first. Otherwise the newest on RomM wins, by when it was made. A blank memory card never replaces one with saves. Before replacing its own Save it keeps one copy in a `replaced` folder, and RomM keeps the other Save as a branch or in history. |
| Other apps' Saves | Used when newest. CabinetOS asks RomM to convert them to its core (`?core=`), checks the size and format markers, and otherwise starts from its own Save ("Couldn't use the newest save"). Saves outside channels are read but never copied into one. |
| Play sessions | Yes: `POST /api/play-sessions` with `rom_id`, `start_time`, `end_time` and `duration_ms`. |
| Deletions | Never deletes Saves or states on RomM. |
| Edge cases | If a game's files change on RomM, the 422 "channel belongs to another game" response is answered by pushing into a new `default` channel on the current file (#841, decided 2026-12-14). |

**CabinetOS emulators for the v1 systems** (all libretro cores inside CabinetOS's own frontend, per `docs/wiki/systems.md` and `frontend/src/savetable.cpp`):

| System | RomM slug | CabinetOS core (sigil name) | Its Save file |
|---|---|---|---|
| GB, GBC | `gb`, `gbc` | Gambatte (`gambatte`) | `{stem}.srm`, with the clock travelling with the Save |
| GBA | `gba` | mGBA (`mgba`) | `{stem}.srm` (save chip bytes, up to 128 KiB) |
| NES | `nes` | FCEUmm (`fceumm`) | `{stem}.srm` |
| SNES | `snes` | Snes9x (`snes9x`) | `{stem}.srm` |
| N64 | `n64` | Mupen64Plus-Next (`mupen64plus_next`) | `{stem}.srm`, one 296,960-byte struct (EEPROM, 4 paks, SRAM, flash) |
| DS | `nds` | melonDS (`melonds`) | `{stem}.sav` (raw) |
| PS1 | `psx` | PCSX ReARMed (`pcsx_rearmed`) | `{stem}.srm` (raw 128 KiB card, slot 1) |
| GameCube | `ngc` | Dolphin libretro (`dolphin`) | the game's `.gci` files (`User/GC/<region>/Card A/`) |

### 3.2 What RomM 5.5.2 does with it

- `GET /api/saves/{id}/content?core=<layout>` restores the stored Save as the files that emulator reads. A single file comes back with its relative path in `X-Save-Path`; several files come back as a zip. Restore accepts "units from before sigil": any emulator's native file or a zip of them (`docs/sync.md`, *Units from before sigil*).
- **NES and SNES are served as stored, with no conversion** (`NATIVE_SAVE_PLATFORM_SLUGS`), since every emulator reads the raw battery.
- `GET /api/saves/layouts?platform=` lists the layouts a platform converts to.
- Restoring to a shared container (a raw memory card) needs `POST /api/saves/{id}/content`, where the client sends its card.
- Snapshot pushes that leave `states` out **inherit the parent's states bank**. A Thor push that sends only a Save keeps CabinetOS's states in the channel.
- A push whose Save has the same identity hash as the current one is a no-op. The identity hash ignores clock ticks, so an RTC-only change doesn't create a new version.

### 3.3 What the Thor must do to interoperate

1. **Pin RomM 5.5.2 as the floor** (heartbeat check).
2. **Register as its own Device** through the device flow: a per-install `client_device_identifier`, `client: "rommsavesyncer"`, `platform: "android"`, and the name the user types. CabinetOS will then show "Continuing from another device" for Thor Saves, which is correct.
3. **Push into the channel `default`** on the matched ROM file, as a snapshot with `format: "native"`, `emulator` (the Thor emulator's id, Argosy's convention), `core` (only for RetroArch cores, in sigil spelling), `expected_current_id`, and **no `states` key**. Never push into a hardcore channel; mirror CabinetOS's `softcore` rule instead.
4. **Download with `?core=<Thor layout id>`**, so the server converts. Write the files at `X-Save-Path`, or from the zip, under the emulator's Save Location.
5. **Upload shapes sigil reads:** single native files as they are; a flat zip for multi-file Saves (M64Plus FZ's `.eep/.sra/.fla/.mpk`, Dolphin `.gci` files, RetroArch Gambatte `.srm` + `.rtc`).
6. **List channels on every file of the game** in one `GET /api/channels` request, as CabinetOS does. If RomM answers 422 "channel belongs to another game", push into a new `default` channel on the current file.
7. **Post play sessions** the same way CabinetOS does.

### 3.4 Conversion pairs per v1 system

Layout ids are at RomM 5.5.2's sigil pin `a82df252`. "Verify" means M7 must prove the pair against Docker.

| System | Thor emulator (typical, confirmed by S2) | Layout to request | Expected status |
|---|---|---|---|
| GB/GBC | RetroArch Gambatte | `gambatte` (libretro default row) | Same core as CabinetOS: same bytes. Clock carried as `.rtc`. |
| GB/GBC | Pizza Boy GBC / other standalone | none matches by name (closest `gearboy_standalone` / `mgba_standalone`: `.sav` + appended clock) | **Gap**: verify the format in S2/M7, or recommend RetroArch |
| GBA | RetroArch mGBA | `mgba` | Same core: works |
| GBA | Pizza Boy GBA / My Boy! | `mgba_standalone` (`.sav` at chip size) is the likely fit | **Verify**. CabinetOS accepts a shorter battery and refuses a longer one (decision 2026-11-22). |
| NES | RetroArch FCEUmm or any raw `.srm`/`.sav` | none (served as stored) | Works with a rename. RZIP compression must be off or undone (R8). |
| SNES | RetroArch Snes9x / Snes9x EX+ | none (served as stored) | Works with a rename (same RZIP caveat) |
| N64 | M64Plus FZ (and forks like Joey64) | `m64plus_fz`: `GameData/*{md5}/SramData/*` | **Verify**. sigil needs "one of the game's files" to name the folder: the client resolves the `*` from the folder already on disk, or falls back to an in-house split of the 296,960-byte struct (documented offsets, tested against server sigil). |
| N64 | RetroArch Mupen64Plus-Next | `mupen64plus_next` | Same core: works |
| DS | melonDS Android forks (WatermelonDS, SapphireRhodonite's) | `melonds` (`{stem}.sav` raw) | Expected to work (both raw); verify sizes |
| DS | DraStic | `desmume` (`.dsv` with footer); no DraStic row exists even in sigil v2.2.0 | **Verify** that DraStic reads DeSmuME's `.dsv` footer; otherwise an in-house footer writer |
| PS1 | DuckStation | `duckstation` (`memcards/{stem}_1.mcd` by default) | Works for per-game cards. The default names the card after DuckStation's database title, so either send a content path named after the existing card, or ask the user for `PerGameFileTitle`. Shared cards are not supported in v1. |
| PS1 | RetroArch SwanStation / PCSX ReARMed | `swanstation` / `pcsx_rearmed` | Works (raw card) |
| GameCube | Dolphin (standalone) | `dolphin_standalone` (GCI folder `GC/{region}/Card A/`) | Works for GCI-folder mode. A raw `MemoryCardA.*.raw` is a shared container: v1 refuses it and asks the user to switch Dolphin to GCI folders. |

**Recommendation to the user** (Q3): run RetroArch with CabinetOS's cores for GB/GBC, GBA, NES and SNES. The Saves are then byte-identical and need no conversion. Keep standalone emulators where they matter (DS, N64, PS1, GameCube); their pairs are covered by sigil layouts and M7.

## 4. Architecture and modules

### 4.1 Modules after M4

- `core:model` (KMP): Game, RomFileRef, SaveRef, ChannelRef, SnapshotRef, SyncStatus, Conflict, PlaySession, EmulatorId, LayoutId.
- `core:romm` (KMP, kept from M3):
  - Kept: device auth, heartbeat (floor 5.5.2), ROMs (`/api/roms`, `/api/roms/{id}` with `files[]`, `/api/roms/by-hash`), saves download with conversion params, `GET /api/saves/layouts`, and play sessions.
  - New in M6: channels and snapshots.
  - Retired: negotiate, sync sessions and slot upload. They are removed in M6 once nothing calls them.
- `core:db` (KMP, SQLDelight 2.4.1; Android driver on device, sqlite JDBC on the JVM): the schema in 4.2.
- `core:saves` (KMP, pure Kotlin, no native code):
  - the emulator registry (Thor emulators per system: package, Save Location defaults, layout id, file rule);
  - the save locator: which files are this game's;
  - packaging: single file or flat zip;
  - restore writer: Local Backup first, then temp file and atomic rename;
  - overrides.
  - Filesystem through Okio's `FileSystem` (already on the classpath via OkHttp), so tests use `FakeFileSystem` fixture trees.
- `core:matching` (KMP): ROM hash cache keyed by (path, size, mtime), RomM catalog cache, hash → (rom_id, rom_file_id), filename suggestions, Manual Match, excludes.
- `core:engine` (KMP): per-game state machine, decision table, outbox worker, Local Backups (10 kept), Background Pull scheduler logic, play-session recorder, and an event `SharedFlow`. Time, filesystem, RomM and foreground-app state are injected.
- `android:app`, the only app module:
  - Jetpack Compose UI: onboarding, sign-in, status, conflict, Manual Match, game detail, settings;
  - `specialUse` foreground service with a boot receiver;
  - UsageStats poller, Shizuku executor and FileObserver;
  - Presentation on the bottom screen;
  - notifications;
  - Android Keystore token store.
- `testing:romm-harness` (kept; pin bumped to 5.5.2) and `testing:fixtures` (kept; ROMs gain headers sigil identifies, plus native Save fixtures per emulator).

Removed: `desktop:{app,platform,hooks}`, `core:ipc`, `ui:shared`, `spikes:s1-gamemode`, `third_party/argosy-sigil` (submodule), `native/msvc-compat`, and the convention plugins `sigil-host-jni` (with `BuildSigilHostJni.kt`, `CmakeLocator.kt`), `jvm-library` (if unused) and the Compose Multiplatform plugin.

**Why KMP stays instead of plain JVM libraries.** The KMP setup already works (M3 builds for Android). The JVM target keeps the fast tests and Testcontainers. The Android target compiles core code against the real Android API, so a JDK-only call fails at build time rather than on the Thor. Plain `kotlin-jvm` modules would save a little Gradle configuration but lose that check. JVM-only code (zip writing through `java.util.zip`) lives in a shared `jvmAndAndroidMain` intermediate source set.

**Why no host JNI build is needed.** No module calls sigil on the device. The cross-emulator behaviour is tested through RomM's own sigil in Docker (M7), which is the same sigil commit CabinetOS meets. If on-device sigil is ever needed (shared cards, offline conversion), it comes back as Android NDK only, following Argosy's `SigilSaveHandler`. Its tests would then need either the host JNI build again or instrumented tests. That decision is deferred.

### 4.2 Local state, per game (rom_id, rom_file_id)

- `sync_state`:
  - `channel_id` and `channel_label` (normally `default`);
  - `base_snapshot_id` (what this device last synced) and `known_current_id` (the newest current it has seen);
  - `baseline_local_hash` (sha256 of the packaged local Save at the last sync);
  - `emulator_id` and `layout_id`;
  - status: InSync / RemoteNewer / UploadPending / Conflict / Offline / Error / Unsupported.
- `outbox`: kind (push_snapshot / play_session); a staged copy frozen at exit; hash; `expected_current_id`; attempt count; `next_attempt_at`.
- `conflicts`:
  - phase: postexit / background / first_sync;
  - for each side: time, device name and client (for example "CabinetOS"), emulator, size, and the RomM screenshot;
  - the branch snapshot id when RomM kept the push as a branch;
  - the resolution.
- Plus `local_backups`, `play_sessions`, `games`/`matches`/`exclusions` and `save_bindings` (emulator, Save Location, override).

### 4.3 Decision table

L = the local Save differs from `baseline_local_hash`. R = the channel's current differs from `base_snapshot_id`.

- No baseline, and both a local Save and a channel current exist:
  - if the server-converted current equals the local file (byte compare after `?core=` download) → adopt it as the baseline;
  - otherwise → **Conflict** (first_sync).
- Only R changed → download with `?core=`, Local Backup, then write. This is the only case Background Pull acts on, and only while no watched emulator runs.
- Only L changed → push with `expected_current_id = base_snapshot_id`.
  - 201 → new baseline.
  - **409 with `branch`** → Conflict. RomM already holds both versions, so nothing is lost.
- Both changed → Conflict, without pushing until the user chooses.
  - "Use Thor's" → push with `expected_current_id = current`. The Thor's Save becomes current, and the other stays in history.
  - "Use RomM's" → Local Backup, then download.
- `422` file mismatch → push into a new `default` channel on the current file.
- A hardcore channel → push into `softcore`, as CabinetOS does.
- Deletions: a missing local file is "no Save", never an upload; the app never calls a delete endpoint.
- Background Pull polls `GET /api/channels?rom_file_id=…` for all matched local games in batches (one request per ~100 files), every 5 minutes. A full snapshot read happens only when a current moved.

### 4.4 Thor runtime

- **Foreground service** (`specialUse`), started on boot, with a silent minimised notification. It runs:
  - UsageStats polling (about 1 s while an emulator is foreground, slower otherwise);
  - Shizuku `ps` liveness when Shizuku is running;
  - the outbox worker and the Background Pull timer.
- **Game start:** an emulator package comes to the foreground. The game is identified by S2's per-emulator method (recent-files lists, RetroArch `content_history.lpl`, FileObserver on the Save Location). If none works, a "Which game?" prompt opens Manual Match.
  - If RomM is newer for that game, the bottom screen shows "Newer save on RomM: quit, then Download".
- **Game exit:** the process is gone (Shizuku), or the emulator has been in the background for longer than a grace time (degraded mode without Shizuku). The app then freezes a staged copy, runs the decision, pushes, and posts the play session.
- **Bottom screen:** a Presentation on the external display while a single-screen system runs. DS/3DS games get notifications instead. Outside play, nothing is visible.

### 4.5 Project structure

```
RommSaveSyncer/
├── build-logic/                 convention plugins: kmp-library, android-app, serialization, integration-test, lint
├── gradle/libs.versions.toml    single version catalog (desktop entries removed)
├── core/{model,romm,db,saves,matching,engine}/
├── android/app/                 the app: Compose UI, service, detection, Presentation, notifications
├── testing/romm-harness/        Testcontainers RomM 5.5.2 + MariaDB, simulated devices (Thor-shaped and CabinetOS-shaped)
├── testing/fixtures/            fixture ROMs with real headers; native Save fixtures per emulator; real-saves/ (gitignored)
├── docs/{adr,PLAN.md,manual-tests/,spikes/S2-*}
└── .github/workflows/{ci.yml,release.yml}
```

### 4.6 ADR and glossary changes

Proposed ADRs, to be written as separate files and not written here:
- **ADR 0004 "Thor-only, unwrapped detection"**, superseding 0001. The Thor is the only target. Every launch is unwrapped because NeoStation can't wrap. Background Pull plus the bottom-screen warning stand in for Pre-launch Sync. NeoStation #501 stays a later option.
- **ADR 0005 "Saves live in RomM's `default` save channel (RomM 5.5.2+)"**, superseding 0003. It uses the snapshot API with `expected_current_id`, the same channel CabinetOS uses; RomM maps the legacy `autosave` slot to this channel, so other clients still see the Saves.
- **ADR 0006 "RomM converts Saves between emulators"**. There is no on-device sigil in v1. The client requests `?core=<layout>` and uploads native files. In-house converters exist only for pairs sigil lacks, and are tested against the server's sigil.

Glossary:
- **Obsolete:** Wrapped Launch and Pre-launch Sync. Remove them, or mark them "not used since 2026-12".
- **Changed:**
  - **Unwrapped Launch** → just "Launch", or keep the term with the note "every Thor launch".
  - **Device**: examples become "the AYN Thor; all CabinetOS consoles appear as one Device".
  - **Launcher**: example NeoStation.
  - **Save Version**: "a snapshot in the game's channel history".
  - **Conflict**: also "RomM kept the push as a branch".
- **New:**
  - **Save Channel**: RomM's per-ROM-file playthrough; RommSaveSyncer uses `default`.
  - **Snapshot**: one fixed version in a channel.
  - **Save Layout**: sigil's id for how an emulator stores Saves, which RomM converts to.
  - **CabinetOS**: the user's other system; a peer, not a Launcher.

## 5. Tooling

- **Dev PC:** Temurin JDK 21, Docker Desktop (must run for integration tests), gh, and PowerShell 7. Android SDK platforms 37.0 (core) and 37.1 (app), build-tools 36.0.0 and adb. The NDK and CMake are **no longer needed**.
- **Versions (checked 2026-12-28):**
  - Kotlin 2.4.21, AGP 9.5.2, Gradle 9.9 wrapper;
  - Ktor 3.6.1 (OkHttp engine), kotlinx.serialization 1.13.0, SQLDelight 2.4.1;
  - JUnit 6.1.3, Testcontainers 2.0.5;
  - Robolectric 4.18.1 (2026-11-18), Roborazzi 1.84.0 (2026-12-25);
  - Shizuku API 13.x (Maven `dev.rikka.shizuku`; confirm the exact version in M12);
  - AndroidX Compose BOM 2026.12.00 (pinned in M4);
  - RomM `rommapp/romm:5.5.2` (2026-12-08), MariaDB 11.8.9.
  - The catalog drops JNA, dbus-java, slf4j-nop and Compose Multiplatform.
- **Lint:** ktlint, detekt and Android Lint (kept).
- **Commands:**
  - `./gradlew check`: unit tests including Robolectric, ktlint, detekt and Android lint.
  - `./gradlew integrationTest -Promm=docker`: the Docker RomM 5.5.2 suite.
  - `./gradlew :android:app:assembleDebug`: debug APK.
  - Planned after M4: configure Roborazzi recording and verification. M4 only pins the library in the catalog.
  - `adb install -r android/app/build/outputs/apk/debug/*.apk`: install on the Thor over Wi-Fi.
- **CI:** one `ubuntu-latest` job: `check` → `integrationTest -Promm=docker` → `assembleDebug` → upload the APK. There is no submodule checkout and no apt step. `release.yml` (M16) builds the signed release APK on tags.
- **Manual testing:** the dev PC's Docker RomM, reachable on the LAN, plus `adb install -r` to the Thor. Dry-run mode on the first real run. Each milestone with device steps gets a checklist in `docs/manual-tests/`.

## 6. Practices

- The engine is pure and suspend-based. Everything external is injected, so every decision row is a unit test.
- No Save is written without a Local Backup first. Writes go to a temp file and are then renamed. Uploads use staged copies frozen at exit.
- **Interop is a contract.** The CabinetOS-shaped simulated device in the harness is built from CabinetOS's `ci/romm-api-uses.txt` and `savetable.cpp`. When CabinetOS changes its client, update the simulated device and re-run.
- Each emulator mapping (layout id, file rule) has a fixture tree test and an M7 round-trip test against Docker. A pair that isn't proved is marked Unsupported in the registry and refused with a message, never guessed.
- A dry-run mode logs intended writes and pushes without making them. It is used on the first real-device run.
- Debug builds keep a separate applicationId (`.debug`) and data directory, and register as a separate RomM Device.
- Logs and the diagnostics export record the RomM version, the Thor build and the emulator versions.

## 7. Milestone details

### M1: Scaffolding and CI (done)
Obsolete now: the Windows CI job, MSI, Linux tarball, desktop hello window and its Compose UI test, and the host-JNI sigil build with its smoke test. M4 removed them.

### M2: Dockerized RomM test harness (done)
M4 moved the Docker harness and manual Compose stack to 5.5.2.

### M3: RomM client and device authorization (done)
Still used: device auth, heartbeat, ROMs, save download, play sessions, typed errors. M4 raised the minimum to 5.5.2. M6 retires the unused legacy sync calls.

### M4: Android-only cleanup

Local verification passed on Windows with RomM 5.5.2. Gradle checks, 27 Docker tests, Android compilation of the RomM and saves modules, and debug APK assembly passed. The Robolectric test launches the real activity. The retired module names remain in historical documentation. Hosted CI and physical Thor validation are pending.
- Goal: the repository builds only the Android app and the shared core, and every remaining test passes.
- Scope:
  - From `settings.gradle.kts`, remove `desktop:*`, `core:ipc`, `ui:shared` and `spikes:s1-gamemode`, and the `spikeOnly` switch.
  - Delete their folders, plus `docs/spikes/S1-*`, `native/msvc-compat`, and the `third_party/argosy-sigil` submodule (`.gitmodules` entry and the module's `SigilJniSmokeTest`).
  - In `build-logic`, delete the `SigilHostJniConventionPlugin`, `BuildSigilHostJni` and `CmakeLocator`; drop the Compose Multiplatform plugin in favour of the androidx Compose compiler and BOM in the android-app convention; drop `jvm-library` if nothing uses it.
  - `core:saves` becomes a KMP module with a placeholder `SaveLocator` interface.
  - Move `HelloScreen` into `android:app`.
  - In `libs.versions.toml`, remove the desktop and compose-multiplatform entries and add Robolectric, Roborazzi and the Compose BOM.
  - In `ci.yml`, keep one Linux job with no submodules, no apt step, no tarball, and the APK artifact.
  - Update the README and CLAUDE.md commands.
- Acceptance criteria:
  - `./gradlew check` passes on the dev PC (Windows) and in CI;
  - `./gradlew integrationTest -Promm=docker` passes against 5.5.2 (baseline moved forward from M5);
  - `:android:app:assembleDebug` produces an APK and CI uploads it as the only artifact;
  - no file references `desktop`, `ipc`, `ui:shared`, `sigil-host-jni`, `msvc-compat`, `jna`, `dbus` or `compose-multiplatform`;
  - `git submodule status` is empty;
  - a Robolectric test renders the hello screen in `android:app`.
- Tests to write: the Robolectric hello-screen test (replacing the desktop Compose test). Existing tests stay green.
- Depends on: M3.
- S1 cleanup: removed the untracked experiment and report as agreed in Q7.

### M5: RomM 5.5.2 conversion fixtures and layout checks
- Goal: every test runs against RomM 5.5.2, and the fixtures are good enough for server-side conversion.
- Scope:
  - Done in M4: `ROMM_IMAGE` and `docker-compose.yml` use `rommapp/romm:5.5.2`.
  - Done in M4: `MINIMUM_ROMM_VERSION` is 5.5.2.
  - M4 re-ran the M3 integration tests and updated the device registration expectation for 5.5.2. M5 still needs explicit coverage of channel-aware negotiation and legacy slot mapping to the `default` channel.
  - Fixture ROMs gain the headers sigil reads:
    - N64 header with byte-order magic, so `n64_md5` is filled;
    - GameCube disc header with a game id and region;
    - PS1 image with a `SYSTEM.CNF` serial;
    - GB/GBA headers naming cartridge type, clock and save chip.
  - A harness helper that reads back each fixture ROM's file ids and sigil-derived fields.
- Acceptance criteria:
  - heartbeat reports 5.5.2;
  - a 5.4.1 server version is refused with a typed error;
  - every fixture ROM gets a rom_id, `files[].id` and the sigil fields RomM stores for that platform;
  - `GET /api/saves/layouts?platform=<slug>` returns rows for psx, n64, nds, ngc, gba and gb;
  - a second run starts clean.
- Tests to write: version floor (unit); fixture header generators (unit, byte-exact); harness integration for scan results and layouts.
- Depends on: M4.

### S2: Spike: Thor game identification, emulator inventory, NeoStation media
- Goal: written facts, from the user's Thor, that M9 and M14 build on.
- Scope: a throwaway debug APK (a separate applicationId) that logs:
  - UsageStats events, and Shizuku `ps` liveness;
  - for each installed emulator on the v1 list:
    - package name and version;
    - Save Location, and whether it is readable via All files access or only via Shizuku (`Android/data`);
    - a sample Save file's name, size and first bytes, and whether it is RZIP-compressed;
    - the settings that matter: RetroArch `savefile_directory`, sort-by-core/content and `save_file_compression`; DuckStation `Card1Type`; Dolphin `SlotA` (GCI folder vs raw); the M64Plus FZ / Joey64 GameData layout; DraStic `backup/*.dsv`;
  - candidate "current game" sources: RetroArch `content_history.lpl`, emulator recent-files lists, FileObserver hits on Save Locations;
  - NeoStation's scraped media folder and whether it is readable;
  - which `Display` ids the Thor reports, and whether a Presentation shows on the bottom screen while an emulator is foreground on the top screen.
- Acceptance criteria: `docs/spikes/S2-thor-identification.md` with a table per emulator (package, Save Location, file rule, sample sizes, identification method, exit method, verdict) and the Display findings. Each v1 system has at least one emulator with a working identification method or a stated fallback. Copies of sample Saves go to `testing/fixtures/real-saves/` (gitignored) with a committed manifest.
- Manual: the user runs it on the Thor.
- Depends on: M4. It can run in parallel with M5–M8.

### M6: Channels and snapshots client
- Goal: `core:romm` speaks RomM 5.5's save channels the way CabinetOS does.
- Scope:
  - `ChannelsApi`: `GET /api/channels` with repeatable `rom_file_id`, `rom_id` and `channel_id`.
  - `SnapshotsApi`:
    - `GET /api/snapshots?channel_id=&limit=`;
    - `POST /api/snapshots`, multipart with a `manifest` part (`rom_file_id`, `label`, `expected_current_id`, `save {hash, shape, format: "native"}`, `emulator`, `emulator_version`, `core`, no `states`) and the save part;
    - typed results: `Created`, `Branched(branch, current, reason)` from 409, `FileMismatch` from 422, `HardcoreDowngrade`, and `ContentMismatch`.
  - `SavesApi.download(id, core, options, profile)` returning `Single(path from X-Save-Path, bytes)` or `Multi(zip entries)`.
  - `SavesApi.layouts(platform)`.
  - Device registration fields: client `rommsavesyncer`, platform `android`, and a per-install identifier.
  - Remove `SyncApi` negotiate/sessions and the slot-upload code, once nothing references them.
  - In the harness:
    - a **CabinetOS-shaped simulated device**: registers as `cabinetos`, pushes a `mgba-native`/`mgba` snapshot with a state in its bank, and downloads with `?core=mgba`;
    - a **Thor-shaped simulated device**.
- Acceptance criteria (against Docker 5.5.2):
  - the Thor device pushes into a fresh `default` channel, and the CabinetOS device sees it as current;
  - CabinetOS pushes on top, and a Thor push with the stale `expected_current_id` returns `Branched`, with both versions listed in `/api/snapshots`;
  - a Thor push with no `states` keeps CabinetOS's state bank in the new current;
  - an identical re-push is a no-op;
  - `?core=` downloads return `X-Save-Path`;
  - removing the channel's file returns `FileMismatch`;
  - every request the CabinetOS-shaped device makes appears in CabinetOS's `ci/romm-api-uses.txt`;
  - nothing calls a delete endpoint.
- Tests to write: MockEngine unit tests for every request and response shape, including the multipart manifest JSON byte-for-byte, the 409 body parsing and the 422 detail; integration tests for the cases above.
- Depends on: M5.

### M7: Cross-emulator conversion matrix against Docker RomM
- Goal: proved knowledge of which Thor ↔ CabinetOS pairs RomM converts correctly, kept as data plus tests.
- Scope:
  - `testing/fixtures/saves/<system>/<emulator>/…`: native Save fixtures, synthetic and built to each format's documented layout, plus S2's real samples when present.
  - An integration test per pair:
    - CabinetOS → Thor: the CabinetOS device pushes a native Save, the Thor downloads with `?core=<thor layout>`, and the files and bytes are compared to the expected Thor files;
    - Thor → CabinetOS: the Thor pushes its native Save, the CabinetOS device downloads with `?core=<cabinet core>`, and the bytes are compared.
  - Results go to `core:saves`' `compatibility.json` (pair → supported / unsupported / converter), which the registry reads.
  - Small in-house converters, only where the server can't do a pair (candidates: the N64 struct split for M64Plus FZ without a folder; the DraStic `.dsv` footer). Each converter is tested against the server's output as the oracle.
- Acceptance criteria:
  - every pair in section 3.4 has a passing test or is recorded `unsupported` with the server's refusal message;
  - NES/SNES pass through byte-identical;
  - GB with a clock keeps the clock both ways;
  - a GBA Save shorter than 128 KiB reaches CabinetOS's form;
  - an N64 M64Plus FZ Save reaches `{stem}.srm` and back;
  - a DuckStation per-game card reaches PCSX ReARMed slot 1 and back;
  - Dolphin GCI ↔ Dolphin libretro GCI works;
  - the matrix file is generated from the tests and checked in.
- Tests to write: the integration tests above; unit tests of each in-house converter against recorded server outputs.
- Depends on: M6. S2's real samples are used when available but don't block.

### M8: Local state DB, token store, outbox
- Goal: durable local state that survives process death.
- Scope:
  - SQLDelight schema (section 4.2) with a migration test.
  - A `TokenStore` interface: Android Keystore-wrapped AES key encrypting the token in app-private storage on the device; an in-memory implementation for JVM tests.
  - A durable outbox with exponential backoff and jitter.
- Acceptance criteria:
  - state survives a kill in the middle of a transaction (JVM test with the SQLite JDBC driver);
  - the outbox replays each item exactly once after a restart;
  - the token round-trips through the Keystore implementation in a Robolectric test (shadowed), with a manual check on the Thor.
- Tests to write: migrations, the transaction kill test, outbox ordering, backoff, de-duplication by hash.
- Depends on: M4. It can run in parallel with M5–M7.

### M9: Thor emulator registry and save locator
- Goal: for each Thor emulator, know where a game's Save is, how to package it, which layout to request, and how to write a download back.
- Scope:
  - Emulator definitions for the v1 list from S2, ported from Argosy's `SavePathRegistry`/`EmulatorRegistry` data (GPL-3.0) where it matches: package, default Save Location, file rule per system, layout id, required settings.
  - The RetroArch config reader: `savefile_directory`, sort-by-core/content, `save_file_compression`.
  - Locator: from a ROM path or stem to the game's files.
  - Packager: single file or flat zip, using staged copies.
  - Restore writer: `X-Save-Path` or zip → files under the Save Location; Local Backup first; temp file and rename; refuses paths outside the root.
  - Per-emulator and per-game overrides; detection of "several emulators for a system" so the app can ask.
  - Setting checks: Dolphin raw card, DuckStation shared card, RZIP on.
- Acceptance criteria:
  - `FakeFileSystem` fixture trees for each emulator resolve to the right files, and overrides win;
  - packaging is byte-stable (same input, same zip bytes and hash);
  - restore refuses `../` paths;
  - an unsupported setting gives a clear Unsupported status;
  - every layout id in the registry exists in the server's `layouts` response for that platform (integration contract test).
- Tests to write: per-emulator fixture tree tests; RetroArch cfg parsing; packager determinism; restore safety; backup-before-write ordering.
- Depends on: S2, M7.

### M10: Game Match
- Goal: link local ROMs to RomM games and files.
- Scope:
  - ROM scan of NeoStation's ROM folders, or folders the user picks;
  - hash cache;
  - RomM catalog fetch with `updated_after`;
  - hash → `(rom_id, rom_file_id)`, using `files[]` from `/api/roms/{id}` and `/api/roms/by-hash`;
  - filename suggestions, Manual Match, excludes per system and per game.
- Acceptance criteria:
  - the fixture library matches 100% by hash;
  - a renamed ROM still matches;
  - a multi-file PS1 game maps to the file RomM's channels key to (the `.cue`);
  - an unmatched ROM gets ranked suggestions;
  - a Manual Match persists across restarts.
- Tests to write: unit tests with a fake catalog; integration against the Docker fixture library.
- Depends on: M5, M8.

### M11: Sync engine on channels
- Goal: the decision table (section 4.3) runs end-to-end, so no version is ever lost.
- Scope:
  - the per-game state machine;
  - first-sync adoption by byte compare;
  - push with `expected_current_id`;
  - Branched → Conflict, plus resolutions;
  - Local Backups (10 kept);
  - the `softcore` rule;
  - the 422 new-channel rule;
  - Background Pull logic: only R changed, no emulator running, local unchanged;
  - play-session queue;
  - dry-run mode.
- Acceptance criteria. Every table row against a fake RomM, and against Docker with the Thor-shaped and CabinetOS-shaped devices:
  - a CabinetOS Save reaches the Thor files (converted) when the Thor is unchanged;
  - a Thor Save reaches CabinetOS's form;
  - both changed → a Conflict with both sides' details, and each resolution leaves both versions on RomM;
  - offline pushes drain on reconnect;
  - nothing is ever deleted, locally or on RomM;
  - dry-run writes nothing.
- Tests to write: table-driven tests per row; a property test (random interleavings of Thor/CabinetOS saves, pushes and outages never lose a version); integration scenarios.
- Depends on: M6, M7, M8, M9, M10.

### M12: Android shell
- Goal: the app installs, signs in and runs in the background on the Thor.
- Scope:
  - Onboarding: All files access, Usage access, Shizuku, notifications, Display over other apps, battery optimization. Each step shows live status and can be re-checked.
  - Device-code sign-in screen (the mockup).
  - `specialUse` foreground service started on boot, with a silent notification.
  - Engine wiring and the Background Pull timer (5 min) in the service.
  - A minimal status screen.
- Acceptance criteria:
  - Robolectric: the boot receiver starts the service, and the permission state machine moves correctly through each grant and denial;
  - Roborazzi: onboarding and sign-in screenshots match the references;
  - manual on the Thor: the service runs after a reboot, and a Save pushed by CabinetOS (or the PC's Docker CabinetOS-shaped device) appears in the Thor emulator's folder within one interval while nothing runs.
- Depends on: M11.

### M13: App screens
- Goal: everything the user needs to act on sync state.
- Scope:
  - conflict screen with both sides (device, emulator, time, size, screenshot);
  - Manual Match and "Which game?";
  - game detail with Save Versions (channel history from `/api/snapshots`) and restore-as-current;
  - Local Backups with restore;
  - settings: Save Locations, overrides, excludes, interval, dry-run, diagnostics;
  - controller (D-pad/A/B) focus navigation throughout.
- Acceptance criteria:
  - Roborazzi references for each screen on the top screen;
  - Robolectric: every screen can be operated with D-pad/A/B key events only;
  - restoring a Save Version produces a new current and a Local Backup (integration);
  - a conflict choice drives the M11 resolution path.
- Depends on: M12.

### M14: Unwrapped detection, post-exit upload, play sessions
- Goal: playing a game on the Thor syncs it after exit, with no action by the user.
- Scope:
  - UsageStats poller and Shizuku liveness;
  - game identification per S2;
  - session start and end;
  - staged copy at exit, then decide and push;
  - play-session posting;
  - degraded mode without Shizuku (grace time, plus a status warning);
  - the "newer save on RomM" check at game start (feeds M15).
- Acceptance criteria:
  - unit: synthetic event streams produce the correct sessions (start, exit, background, kill, reboot mid-game);
  - no sync happens while an emulator is foreground (tested on the engine gate);
  - Robolectric with fake UsageStats;
  - manual on the Thor: for each v1 emulator, start and exit are detected, the Save uploads after exit, the play session appears in RomM, and the Save shows up in CabinetOS.
- Depends on: M13, S2.

### M15: Thor bottom-screen dashboard and DS/3DS notifications
- Goal: the bottom-screen experience from the mockups.
- Scope:
  - Presentation on the external display at 1240×1080 while a single-screen game runs: title, box art and fanart behind a dark scrim, status, last sync, session timer;
  - art from RomM media first (`path_cover_large`, screenshots/fanart), NeoStation's media optional if S2 found it readable;
  - "Newer save on RomM: quit, then Download" (Download waits for the emulator to exit);
  - DS/3DS: notifications instead of the dashboard;
  - hide after play.
- Acceptance criteria:
  - Roborazzi at 1240×1080 for each dashboard state (in sync, newer on RomM, offline, conflict pending);
  - unit: the Presentation controller shows and hides on session events, and never for DS/3DS;
  - manual: the dashboard appears and hides with each session on the Thor.
- Depends on: M14.

### M16: v1 hardening and release
- Scope:
  - diagnostics export (logs, versions, sanitised state);
  - `release.yml` with a signed APK (free self-generated key in secrets, backup held by the user);
  - user docs: setup per emulator and required settings;
  - a first-run dry-run checklist.
- Acceptance criteria:
  - a tagged build installs over the debug-signed one, after an uninstall;
  - a 7-day soak alternating play between the Thor and CabinetOS loses no Saves (Local Backups and RomM history are checked);
  - all automated suites are green.
- Depends on: all.

## 8. Old → new milestone mapping

| Old | New |
|---|---|
| S1, M8, M9 (desktop parts), M10, M11 (desktop GUI), M12, M13, M14, M15 | dropped |
| M4 Local state DB, secret store | M8 (Android Keystore only) |
| M5 Sync engine | M11 (on channels) |
| M6 sigil save units | M7 (conversion done by RomM; tested in Docker) |
| M7 Game Match | M10 |
| M8 emulator registry (desktop) | M9 (Thor emulators) |
| M16 Android shell | M12 |
| M11's screens (conflict, detail, settings) | M13 |
| M17 Android detection | M14 |
| M18 bottom screen | M15 |
| M19 hardening | M16 |
| new | M4 cleanup, M5 5.5.2 baseline, M6 channels client |

## 9. Risks

- **R1. The server version.** CabinetOS needs RomM 5.5 or newer. If the user's server is still on 5.4.1, CabinetOS isn't syncing Saves (it holds them on the console), and the Thor can't interoperate. Mitigation: Q1 first; heartbeat floor 5.5.2; the harness is pinned to 5.5.2.
- **R2. RomM 5.5 is new** (5.5.0 released 2026-12-06), and the snapshot API may change in 5.5.x or 5.6. Mitigation: pin the harness; a contract test per call; warn on server versions above the tested one; re-read the source at each bump (memory note: verify at the release tag).
- **R3. Conversion gaps for Thor standalone emulators.** sigil (even v2.2.0) has no DraStic or Pizza Boy GB/GBA layout. M64Plus FZ needs the game's folder name. DuckStation's default card name comes from its game database. Shared cards (Dolphin raw, DuckStation shared) can't be split without on-device sigil. Mitigation:
  - M7 proves every pair; unproved pairs are refused, not guessed;
  - small in-house converters checked against the server's sigil;
  - a recommendation to use RetroArch with CabinetOS's cores for the 2D systems (Q3);
  - required per-game card settings (Q4).
- **R4. CabinetOS resolves automatically (newest wins), the Thor asks the user.** CabinetOS can make its own Save current after the Thor's choice when its Save was "made later". Thor Saves pushed late (offline) look newer than they are, because RomM stamps them when it receives them. Mitigation: push promptly after exit; show "CabinetOS replaced this Save" from the channel history; nothing is lost, since both stay on RomM and in Local Backups.
- **R5. CabinetOS changes fast** (one maintainer; console updates several times a day; recent save fixes #841, #881). Mitigation: the CabinetOS-shaped harness device built from its `ci/romm-api-uses.txt`; a monthly re-check of its save decisions; GitHub issues there if interop breaks.
- **R6. All CabinetOS consoles are one Device.** RomM history can't tell the user's CabinetOS machines apart; the UI says "CabinetOS". This is cosmetic.
- **R7. The Thor can't easily tell which game started** (old R2). Mitigation: S2, the "Which game?" prompt, and NeoStation #501 later.
- **R8. Shizuku must be restarted after each reboot** on an unrooted device; RetroArch's HOME button doesn't flush SRAM (sigil `saves-on-android.md`); RetroArch's `save_file_compression` writes RZIP, which CabinetOS may not read for NES/SNES, because RomM serves those as stored. Mitigation: a status warning when Shizuku is down; a setting check for RZIP (or an in-house RZIP decode before upload; zstd RZIP would need a decoder, so prefer "turn it off"); user docs.
- **R9. Hashing large GameCube images is slow.** Mitigation: the hash cache; match by RomM's stored file size + name as a suggestion, confirmed by hash in the background.
- **R10. RomM retention.** A channel keeps a limited history (CabinetOS: "a channel keeps ten"). Mitigation: Local Backups (10) on the Thor; branches are kept by RomM.
- **R11. Removing local sigil is a bet on RomM's conversion.** If a needed pair can't be done server-side and the in-house converter is too complex, on-device sigil (Android NDK, Argosy's approach) comes back, and its JVM tests would then need the host JNI build or instrumented tests. Mitigation: M7 settles this before any app code depends on it.

## 10. Open questions

- **Q1. Which RomM version does romm.curious-coders.com run?** Answered 2026-12-28: `/api/heartbeat` reports `SYSTEM.VERSION` **5.5.2**, which matches the plan's floor.
- **Q2. Do CabinetOS Saves show up in RomM?** Answered 2026-12-28: yes, CabinetOS Saves appear on the game's page as a save channel named `default`.
- **Q3. Which emulator per system on the Thor?** Answered 2026-12-28: the user doesn't know which emulators CabinetOS uses (the research above found libretro cores: Gambatte, mGBA, FCEUmm, Snes9x, Mupen64Plus-Next, melonDS, PCSX ReARMed, Dolphin). The Thor's emulators are taken as they are installed today, and S2 records them per system. M7's priorities follow S2. RetroArch with CabinetOS's cores stays the recommendation where the user is willing to switch.
- **Q4. Per-game Save files only in v1?** Answered 2026-12-28: yes. The Thor is already set up with per-game saves (Dolphin GCI folders, DuckStation per-game cards), as CabinetOS is. Shared memory cards come later.
- **Q5. Drop on-device sigil and rely on RomM's conversion?** Answered 2026-12-28: yes, RomM converts.
- **Q6. Device name for the Thor in RomM?** Answered 2026-12-28: ask for it at sign-in.
- **Q7. Archive the S1 spike first?** Answered 2026-12-28: no. M4 deletes `spikes/` and `docs/spikes/` without archiving.

## 11. Sources (accessed 2026-12-28)

- CabinetOS repository: https://github.com/MMagTech/cabinetos (MIT; latest ISO release 2026.11.13.2; `main` pushed 2026-12-28)
  - Saves wiki: https://github.com/MMagTech/cabinetos/blob/main/docs/wiki/saves.md
  - RomM wiki (needs 5.5+, tested 5.5.2): https://github.com/MMagTech/cabinetos/blob/main/docs/wiki/romm.md
  - Systems and emulators: https://github.com/MMagTech/cabinetos/blob/main/docs/wiki/systems.md
  - Save channels decision: https://github.com/MMagTech/cabinetos/blob/main/docs/decisions/2026-11-15-save-channels.md
  - RomM version decision: https://github.com/MMagTech/cabinetos/blob/main/docs/decisions/2026-11-17-romm-version-needed.md
  - RomM converts saves: https://github.com/MMagTech/cabinetos/blob/main/docs/decisions/2026-11-20-romm-converts-saves.md
  - Battery size rule: https://github.com/MMagTech/cabinetos/blob/main/docs/decisions/2026-11-22-another-apps-battery-fits-the-emulator.md
  - Channel on no file (#841): https://github.com/MMagTech/cabinetos/blob/main/docs/decisions/2026-12-14-a-channel-on-no-file-is-left.md
  - API calls used: https://github.com/MMagTech/cabinetos/blob/main/ci/romm-api-uses.txt
  - Device registration: https://github.com/MMagTech/cabinetos/blob/main/frontend/src/romm_pairing.cpp
  - Save table (cores, tags, sigil names): https://github.com/MMagTech/cabinetos/blob/main/frontend/src/savetable.cpp
  - Save channels PR #722 (merged 2026-11-22): https://github.com/MMagTech/cabinetos/pull/722
  - Issue #841: https://github.com/MMagTech/cabinetos/issues/841
- RomM releases (5.5.0 2026-12-06, 5.5.2 2026-12-08): https://github.com/rommapp/romm/releases
- RomM 5.5.2 source:
  - `backend/endpoints/snapshots.py`, `channels.py`, `saves.py`, `sync/__init__.py`;
  - `backend/handler/snapshots/{legacy,bridge,write,manifest,neutral,restore}.py`;
  - `backend/adapters/services/sigil.py`;
  - `Dockerfile` (`SIGIL_VERSION=a82df252`).
  - https://github.com/rommapp/romm/tree/5.5.2
- argosy-sigil at a82df252 (platforms, layouts, restore targets, sync): https://github.com/rommapp/argosy-sigil/tree/a82df252bc48053edcf015da2362e626f34d56e3/docs ; v2.2.0 (2026-12-26): https://github.com/rommapp/argosy-sigil/releases
- Argosy (Kotlin channels client: `data/sync/snapshot/*`, `SnapshotEmulatorStamp.kt`, `SavePathRegistry.kt`; v3.13.0 2026-12-27): https://github.com/rommapp/argosy-launcher
- Thor emulator guides: https://www.joeysretrohandhelds.com/guides/ayn-thor-setup-guide/ ; https://retrogamecorps.com/2025/10/27/dual-screen-android-handheld-guide/
- Third-party summary of RomM channels (secondary): https://www.greptile.com/grepository/rommapp/romm/docs/save-snapshots-and-channels
- Robolectric releases: https://github.com/robolectric/robolectric/releases ; Roborazzi: https://github.com/takahirom/roborazzi/releases
- NeoStation: https://github.com/misobadev/neostation-frontend
- Shizuku: https://shizuku.rikka.app/guide/setup/
