#!/bin/bash
# Adds the Nokia E71 to an engine that engine/setup.sh has already built.
#
#   wsl -d Ubuntu -u root -- bash /mnt/c/.../engine/setup-e71.sh /mnt/c/path/to/unpacked/firmware
#
# The firmware folder must hold the unpacked flash files of the E71, RM-346, version 200.21.118:
# rm346_200.21.118_prd.c00 (core), rm346_200.21.118_prd.v14 (the language pack) and the two .??U files. That
# is the firmware phones/e71-photo names and the one the key map was checked with (engine patch 0026). They
# are your own files; nothing here downloads firmware. A firmware installer (.exe) is never run: unpack it
# with an unpacker, and if that fails use a firmware set that comes as plain files.
# Takes a few minutes. Safe to run again.
set -uo pipefail

FW="${1:-}"
ENGINE="${NOKIAEMU_ENGINE:-$HOME/qembian}"
DEVICE=nokia-e71-rm346@200.21.118

say() { echo "NOKIAEMU-SETUP: $*"; }
die() { echo "NOKIAEMU-SETUP-ERROR: $*" >&2; exit 3; }

[ "$(id -u)" = 0 ] || die "run this as root inside WSL (wsl -u root)"
[ -d "$ENGINE/.git" ] || die "the engine is not in $ENGINE yet: run engine/setup.sh first"
[ -n "$FW" ] && [ -d "$FW" ] || die "give the folder with the unpacked E71 firmware as the first argument"
ls "$FW"/rm346_200.21.118_prd.c00 > /dev/null 2>&1 || die "the firmware folder has no core file (rm346_200.21.118_prd.c00)"
ls "$FW"/rm346_200.21.118_prd.v?? > /dev/null 2>&1 || die "the firmware folder has no language file (rm346_200.21.118_prd.v14)"
cd "$ENGINE"
grep -q 'EStdKeyRightFunc' models/nokia-e71-rm346/keymap.toml || die "the engine has no E71 key map yet: run engine/setup.sh again (it applies engine patch 0026)"

if ! ls -d roms/RM-346/*200.21.118*/ > /dev/null 2>&1; then
    say "taking the firmware into the engine's store"
    python3 tools/fw/store.py import "$FW" < /dev/null || die "tools/fw/store.py import failed"
fi
python3 tools/device.py check "$DEVICE" < /dev/null > /dev/null || die "the engine does not accept $DEVICE (was the firmware taken in as RM-346 200.21.118?)"
say "building the phone image"
python3 tools/device.py build "$DEVICE" --kernel < /dev/null || die "the phone image could not be built"
ROMDIR="$(python3 tools/device.py paths "$DEVICE" | awk '$1=="rom_dir"{print $2}')"
[ -f "$ROMDIR/hybrid.img" ] || die "the build finished but $ROMDIR/hybrid.img is missing"
say "Nokia E71 ready ($DEVICE)"
