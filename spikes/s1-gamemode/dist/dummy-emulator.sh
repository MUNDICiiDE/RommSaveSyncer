#!/usr/bin/env bash
# Stand-in emulator for spike S1: a fullscreen window for about 20 s, or until closed.
# It is the spike app itself in `--phase dummy` mode, so nothing else needs installing.
set -u

HERE="$(cd "$(dirname "$(readlink -f "${BASH_SOURCE[0]}")")" && pwd)"
SPIKE="${S1_BIN:-$HERE/s1-gamemode/bin/s1-gamemode}"

exec "$SPIKE" --phase dummy
