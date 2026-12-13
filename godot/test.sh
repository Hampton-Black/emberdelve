#!/bin/sh
# The client suite, headless. Finds Godot in $GODOT, then on PATH, then in the macOS app bundle,
# so the command works on a machine where `godot` was never put on PATH.
set -e
cd "$(dirname "$0")"
if [ -z "$GODOT" ]; then
    GODOT="$(command -v godot || true)"
fi
if [ -z "$GODOT" ] && [ -x /Applications/Godot.app/Contents/MacOS/Godot ]; then
    GODOT=/Applications/Godot.app/Contents/MacOS/Godot
fi
if [ -z "$GODOT" ]; then
    echo "Godot not found: put it on PATH or set GODOT to the binary." >&2
    exit 1
fi
# A fresh checkout or worktree has no import cache, and the suite cannot load assets without one.
# One --import pass on an empty cache left the audio samples unimported (2026-12-12, Godot 4.7.2);
# the second finished the job, so a cold start runs two.
if [ ! -d .godot ]; then
    "$GODOT" --headless --import >/dev/null 2>&1 || true
    "$GODOT" --headless --import >/dev/null 2>&1 || true
fi
exec "$GODOT" --headless -d -s addons/gut/gut_cmdln.gd -gdir=res://test -gexit "$@"
