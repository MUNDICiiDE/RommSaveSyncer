#!/usr/bin/env bash
# Spike S1 wrapper. Steam Launch Options: /path/to/s1-wrap.sh %command%
# Runs: spike --phase pre, then the given command (the emulator), then spike --phase post.
# All three steps append to one log: ~/rommsavesyncer-s1/s1-<timestamp>.log
set -u

HERE="$(cd "$(dirname "$(readlink -f "${BASH_SOURCE[0]}")")" && pwd)"
SPIKE="${S1_BIN:-$HERE/s1-gamemode/bin/s1-gamemode}"
LOG_DIR="${S1_LOG_DIR:-$HOME/rommsavesyncer-s1}"
mkdir -p "$LOG_DIR"
export S1_LOG="$LOG_DIR/s1-$(date +%Y%m%d-%H%M%S).log"

log() {
    printf '%s [wrap] %s\n' "$(date +%Y-%m-%dT%H:%M:%S.%3N%:z)" "$*" >>"$S1_LOG"
}

# Without arguments there is no emulator: fall back to the dummy one.
if [ "$#" -eq 0 ]; then
    set -- "$HERE/dummy-emulator.sh"
fi

log "wrapper start pid=$$ user=$(id -un) cwd=$(pwd)"
log "emulator command: $*"
log "env: DISPLAY=${DISPLAY:-} WAYLAND_DISPLAY=${WAYLAND_DISPLAY:-} XDG_SESSION_TYPE=${XDG_SESSION_TYPE:-} SteamGameId=${SteamGameId:-} GAMESCOPE_WAYLAND_DISPLAY=${GAMESCOPE_WAYLAND_DISPLAY:-}"
log "env: LD_LIBRARY_PATH=${LD_LIBRARY_PATH:-} LD_PRELOAD=${LD_PRELOAD:-}"

run_spike() {
    phase="$1"
    shift
    log "step spike --phase $phase: start"
    "$SPIKE" --phase "$phase" -- "$@" >>"$S1_LOG" 2>&1
    rc=$?
    log "step spike --phase $phase: exit code $rc"
    return "$rc"
}

run_spike pre "$@"

log "step emulator: start: $*"
"$@" >>"$S1_LOG" 2>&1
emulator_rc=$?
log "step emulator: exit code $emulator_rc"

run_spike post "$@"

log "wrapper done (emulator exit code $emulator_rc)"
exit "$emulator_rc"
