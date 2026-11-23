# S1: Bazzite Game Mode

Throwaway spike (plan: S1). It answers three questions on the Bazzite box:

1. Does gamescope (Steam Game Mode) show a fullscreen window opened by a wrapper started from a non-Steam shortcut? Does focus go to the "emulator" afterwards, and back to the wrapper window when the emulator exits?
2. Does SDL3 (loaded through JNA) see the controller in Game Mode?
3. Is the Secret Service (`org.freedesktop.secrets`) unlocked in Game Mode after autologin?

The code is in `spikes/s1-gamemode` (package `dev.rommsavesyncer.spikes.s1`). It is not part of any release artifact or CI upload.

## What the spike does

`s1-wrap.sh <emulator command...>` runs three steps and logs each, with exit codes, to one file `~/rommsavesyncer-s1/s1-<timestamp>.log`:

1. `s1-gamemode --phase pre`: a fullscreen, undecorated window that mimics the conflict prompt ("Keep local" / "Use RomM" / "Continue"). It exits with code 0 when you press Continue.
2. The emulator command (`"$@"`).
3. `s1-gamemode --phase post`: the same window again, to show focus coming back after the emulator exits.

`s1-gamemode --phase dummy` (used by `dummy-emulator.sh`) is a red fullscreen window that closes after 20 s, on Esc, on A or B, or on a click. It stands in for an emulator.

Controls on the prompt: D-pad or left stick moves the selection (yellow border), A activates, B backs out (clears the choice and returns to the first button). Arrows, Enter and Esc work, and so does the mouse. Besides the prompt buttons there are two Secret Service buttons:

- **Test write/read/delete** creates an item labelled `RommSaveSyncer S1 spike test`, reads it back, deletes it and reports each step. It touches no other item. It refuses to write if the default collection is locked.
- **Try unlock** calls `Service.Unlock` on the default collection. If a prompt object comes back it calls `Prompt.Prompt` and reports the `Completed` signal. This shows whether an unlock prompt appears in gamescope. It waits up to 120 s.

The screen shows live panels for SDL3 (load result and version, `SDL_Init(GAMEPAD)`, connected gamepads with name, GUID and type, last 10 button/axis events), the Secret Service, the window (AWT size, Compose size, screen size, focus), a focus log with timestamps (AWT and Compose), and the environment (`XDG_*`, `DISPLAY`, `WAYLAND_DISPLAY`, `DBUS_SESSION_BUS_ADDRESS`, `Steam*`, `GAMESCOPE_WAYLAND_DISPLAY`, `STEAM_COMPAT_*`, `LD_LIBRARY_PATH`, `LD_PRELOAD`, `SDL_GAMECONTROLLERCONFIG`, `SDL_GAMECONTROLLER_IGNORE_DEVICES`, `SDL_GAMECONTROLLER_IGNORE_DEVICES_EXCEPT`, `SteamDeck`). Everything shown is also written to the log: the environment once at startup, the window lines when the window attaches and after each size or focus change. Panels that would overflow the screen (Secret Service) show only the latest lines; the log has the full detail.

By default the spike ends its process with libc `_exit` after the window closes, which skips the C destructors. In testing under Xvfb, libGLX's destructor deadlocked in libX11 about 1 launch in 20 to 30 when the JVM exited normally (not yet confirmed under Xwayland or gamescope). If **Try unlock** returns at once with `dismissed=true`, the keyring's unlock prompter probably couldn't open a window: that is the environment, not the spike. Set `S1_EXIT=normal` to use the normal JVM exit instead (see the Q1 hang check below). The log line `[lifecycle] exit <code> after N ms, mode=...` records which mode ran.

## Build (on the Windows machine)

Needs Docker Desktop (Linux containers).

```powershell
.\spikes\s1-gamemode\build-linux.ps1
```

This builds the `s1-builder` image once (`eclipse-temurin:21-jdk` plus `binutils`), runs Gradle inside it with `-Prommsavesyncer.spikeOnly=true` (only the spike module is configured, so no Android SDK is needed), and writes `spikes/s1-gamemode/build/s1-linux-x64.tar.gz`. Gradle caches are kept in the Docker volume `s1-gradle-home`. The tarball holds the app image `s1-gamemode/` (with its own JRE), `s1-wrap.sh` and `dummy-emulator.sh`.

## Run on the Bazzite box

### 1. Copy and extract

```bash
# on Windows
scp spikes/s1-gamemode/build/s1-linux-x64.tar.gz <user>@<bazzite-host>:~/

# on Bazzite (SSH)
mkdir -p ~/rommsavesyncer-s1/app
tar -xzf ~/s1-linux-x64.tar.gz -C ~/rommsavesyncer-s1/app
ls ~/rommsavesyncer-s1/app            # s1-gamemode  s1-wrap.sh  dummy-emulator.sh
chmod +x ~/rommsavesyncer-s1/app/*.sh ~/rommsavesyncer-s1/app/s1-gamemode/bin/*
```

Sanity check from SSH (no display, so only the startup log line appears, then the window fails to open; that is fine):
`~/rommsavesyncer-s1/app/s1-gamemode/bin/s1-gamemode --phase pre; tail ~/rommsavesyncer-s1/s1-*.log`.

### 2. Add the non-Steam shortcut (desktop mode)

In Steam (desktop mode): Games, Add a Non-Steam Game to My Library, Browse, and pick `~/rommsavesyncer-s1/app/dummy-emulator.sh` (choose "All Files" in the file filter). Then open the shortcut's Properties:

- Name: `S1 spike`
- Target: `"/home/<user>/rommsavesyncer-s1/app/dummy-emulator.sh"`
- Launch Options: `/home/<user>/rommsavesyncer-s1/app/s1-wrap.sh %command%`

Steam replaces `%command%` with the Target, so the wrapper receives the dummy emulator as `"$@"`. Leave the compatibility tool unset (native).

Optional second shortcut with a real emulator from EmuDeck: copy the shortcut, set the Target to the EmuDeck launcher script for the emulator (look in `~/Emulation/tools/launchers/`; use `ls` to see the names on your box) and put the ROM after the command in Launch Options, for example:
`/home/<user>/rommsavesyncer-s1/app/s1-wrap.sh %command% "/home/<user>/Emulation/roms/gba/Some Game.gba"`.
For a Flatpak emulator you can also use Target `/usr/bin/flatpak` and Launch Options `.../s1-wrap.sh %command% run org.DolphinEmu.dolphin-emu "<rom>"`. Any command works: the wrapper runs `"$@"` unchanged.

### 3. Run it in Game Mode

1. Switch to Game Mode (Return to Gaming Mode, or reboot into it).
2. Library, Non-Steam: launch `S1 spike`.
3. Expected sequence: prompt window (phase pre) -> press Continue -> red dummy emulator window for 20 s (or close it with B) -> prompt window again (phase post) -> Continue -> back to Steam.
4. Try the controller: D-pad, left stick, A, B on the prompt. Check the SDL3 panel (library loaded? gamepad listed? events appearing?).
5. Press **Test write/read/delete** and **Try unlock**, and read the Secret Service panel.
6. Take screenshots at each of the stages above (see below).

If the prompt window does not appear, you land back in the library after a moment: check the log (it will say whether the JVM started and what it printed). Things to try, by setting env vars at the start of the Launch Options (for example `SKIKO_RENDER_API=SOFTWARE /home/<user>/.../s1-wrap.sh %command%`):

- `SKIKO_RENDER_API=SOFTWARE` if Skia cannot create a GL context in gamescope;
- `S1_SDL3_PATH=/usr/lib64/libSDL3.so.0` if the SDL3 panel shows the library did not load;
- `LD_LIBRARY_PATH=` (empty) if the Steam runtime libraries break the JVM or SDL3 (the environment panel shows what Steam set).

### 4. Screenshots

Press **Steam + R1** (the Steam button and the right bumper) in Game Mode. Screenshots are saved to
`~/.local/share/Steam/userdata/<steamid>/760/remote/<appid>/screenshots/`. For a non-Steam shortcut the `<appid>` is a large number, and `<steamid>` is your numeric account folder. Find the newest files from SSH:

```bash
find ~/.local/share/Steam/userdata -path '*/760/remote/*' -name '*.jpg' -printf '%TY-%Tm-%Td %TH:%TM  %p\n' | sort | tail -20
```

(The Flatpak Steam keeps them under `~/.var/app/com.valvesoftware.Steam/.local/share/Steam/` instead.) Steam also saves a `thumbnails` copy; use the full-size file. Note the time of each screenshot so you can match it with the focus log.

### 5. Reboot with autologin (Secret Service question)

The Secret Service is normally unlocked by the login password via PAM. With autologin there is no password, so it may stay locked. To test the real case:

1. Reboot the box so it autologins into Game Mode (your normal setup), and do not open desktop mode first.
2. Launch `S1 spike` from Game Mode and read the Secret Service panel before pressing anything: is `org.freedesktop.secrets` owned, and is the `default` collection `Locked`?
3. Press **Test write/read/delete**, then **Try unlock**, and note whether a prompt appeared on screen (take a screenshot) or only appears in the log.
4. Repeat once after logging in to desktop mode with your password and switching to Game Mode, for comparison.

Optional cross-check from SSH (the session bus of the logged-in user is usually `/run/user/<uid>/bus`):

```bash
export DBUS_SESSION_BUS_ADDRESS=unix:path=/run/user/$(id -u)/bus
busctl --user list | grep -i secret
busctl --user get-property org.freedesktop.secrets /org/freedesktop/secrets/aliases/default org.freedesktop.Secret.Collection Locked
```

### 6. Copy the results back

```bash
# on Windows (PowerShell), into the repo
scp "<user>@<bazzite-host>:~/rommsavesyncer-s1/s1-*.log" docs/spikes/s1-results/
scp "<user>@<bazzite-host>:~/.local/share/Steam/userdata/<steamid>/760/remote/<appid>/screenshots/*.jpg" docs/spikes/s1-results/
```

Create `docs/spikes/s1-results/` first. Then fill in the tables below. Each log line is `timestamp [tag] message`; useful tags: `wrap` (script steps and exit codes), `focus` (focus gained/lost), `sdl`/`sdl-event`, `secrets*`, `lifecycle`.

## Results

### Q1: gamescope shows the wrapper window, and focus handoff

| Check | Observed | Screenshot | Log excerpt | Verdict |
|---|---|---|---|---|
| Phase pre window visible fullscreen in Game Mode | | | | |
| Window has focus when it appears (AWT and Compose) | | | | |
| Continue closes it and the dummy emulator window appears | | | | |
| Emulator window gets focus (pre window `focus LOST`) | | | | |
| After the emulator exits, phase post window appears and has focus | | | | |
| Exit codes in the wrap log (pre, emulator, post) | | | | |
| Same with a real EmuDeck emulator (optional) | | | | |

Q1 sub-question: **Did any phase hang on exit with `S1_EXIT=normal`?**

Steps: put `S1_EXIT=normal` in the shortcut's Launch Options before `s1-wrap.sh` (for example `S1_EXIT=normal /path/s1-wrap.sh %command% ...`), or `export` it before running the wrapper from a terminal. Run the full pre, emulator, post sequence at least 20 times in Game Mode. A hang means a phase window closed but the wrapper step never returned (the JVM ignores SIGTERM; kill it with `kill -9`). Find the `[lifecycle] exit ... mode=normal` line in the log: a hang shows that line with no `wrap` step-finished line after it.

| Check | Observed | Log excerpt | Verdict |
|---|---|---|---|
| Launches with `S1_EXIT=normal` | | | |
| Launches that hung on exit | | | |
| Any hang with the default (`_exit`) mode | | | |

`SKIKO_RENDER_API=SOFTWARE` is a fallback for either symptom (a hang on exit, or a GPU-related window problem); it was 0 hangs in 36 launches in the Docker test. Try it by adding it to the Launch Options if the hang appears.

Consequence for M4 / M12 / M14: _

### Q2: SDL3 through JNA sees the controller

| Check | Observed | Screenshot | Log excerpt | Verdict |
|---|---|---|---|---|
| `libSDL3.so.0` / `libSDL3.so` loads (version) | | | | |
| `SDL_Init(GAMEPAD)` succeeds | | | | |
| Gamepad listed (name, GUID, type) | | | | |
| Button and axis events arrive in Game Mode | | | | |
| D-pad/stick/A/B drive the prompt | | | | |
| Steam Input virtual pad vs real pad (which one SDL sees) | | | | |

Consequence for M4 / M12 / M14: _

### Q3: Secret Service unlocked in Game Mode after autologin

| Check | Observed | Screenshot | Log excerpt | Verdict |
|---|---|---|---|---|
| Bus name `org.freedesktop.secrets` has an owner (autologin boot) | | | | |
| Activatable (not running yet) | | | | |
| `default` alias collection `Locked` | | | | |
| Collection list | | | | |
| Test write/read/delete | | | | |
| Try unlock: prompt object returned? Prompt visible in gamescope? `Completed` result | | | | |
| Same after a password login to desktop mode, then Game Mode | | | | |

Consequence for M4 / M12 / M14: _

## Decisions this spike feeds

Quoted from `docs/PLAN.md`:

> **R4. Game Mode visibility.** The gamescope prompt might not show, and the Secret Service might be locked in Game Mode. Mitigation: spike S1.

> **Q4.** If the Secret Service is locked, the token **may fall back to a 0600 file**.

Also from the plan's architecture: "The wrapper draws the fullscreen conflict prompt itself, so it is visible in gamescope." This spike is the check of that statement.

| Result | Decision it drives |
|---|---|
| Q1 fails (window not shown, or focus not returned) | M10/M11 and M15: the wrapper cannot draw its own prompt in Game Mode. Consider a notification-only flow, resolving conflicts in the GUI, or a different mechanism (R4 mitigation). |
| Q1 passes | M10/M11 keep the in-wrapper fullscreen prompt; M15's acceptance check "prompt visible in gamescope" is expected to pass. |
| Q2 fails | M11 controller navigation on Bazzite needs another input path (for example Steam Input keyboard bindings or evdev). Note whether the Steam Input virtual pad is the only pad SDL sees. |
| Q3: unlocked | M4 `SecretStore` uses the Secret Service (dbus-java 5.2) on Bazzite as planned. |
| Q3: locked and no usable prompt in Game Mode | M4 applies Q4: fall back to a 0600 token file on Linux (and say so in settings). |
| Q3: locked but the prompt works | M4 may call `Unlock` and rely on the prompt; the file fallback still covers unattended launches. |

Dependent milestones: M4 (secret store), M10 and M11 (wrapper and its fullscreen prompt, SDL3 navigation), M12 and M14 (hooks and watcher, which rely on launching through the wrapper), M15 (Bazzite packaging and the Game Mode checklist).
