#!/bin/bash
# Adds the Nokia E71 to an engine that engine/setup.sh has already built.
#
#   wsl -d Ubuntu -u root -- bash /mnt/c/.../engine/setup-e71.sh /mnt/c/path/to/unpacked/firmware
#
# The firmware folder must hold the unpacked flash files of the E71, RM-346, version 200.21.118:
# rm346_200.21.118_prd.c00 (core), rm346_200.21.118_prd.v14 (the language pack) and the two .??U files. That
# is the firmware phones/e71-photo names and the one the key map was checked with (engine patches 0026 and 0027). They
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
# on a new engine camera-patches.txt is not there yet: the camera build below writes it
CHECK="$(python3 tools/device.py check "$DEVICE" < /dev/null 2>&1)" || ! grep 'error: ' <<< "$CHECK" | grep -qv 'camera-patches.txt missing' || die "the engine does not accept $DEVICE (was the firmware taken in as RM-346 200.21.118?)"
grep -q 'nokia-e71-' src/adaptation/n95camera/build.sh 2> /dev/null || die "the engine has no E71 camera yet: run engine/setup.sh again (it applies engine patch 0027)"
grep -q 'N95Fm_NewL' src/adaptation/n95camera/build.sh 2> /dev/null || die "the engine has no FM tuner yet: run engine/setup.sh again (it applies engine patch 0029)"
say "building the phone image"
# The image holds a library of ours that is linked against the firmware's own files: the camera and the GPS
# receiver, with copies of the phone's two GPS plug-ins that lead to it (engine patch 0027). WLAN and Bluetooth
# are drivers in the engine and need nothing here. On a new machine the first image build lays the firmware's
# files out and stops at the missing library.
ROMDIR="$(python3 tools/device.py paths "$DEVICE" | awk '$1=="rom_dir"{print $2}')"
[ -f "$ROMDIR/core-flat.img" ] || python3 tools/fw/inventory.py --device "$DEVICE" < /dev/null > /dev/null 2>&1 || true
[ -f "$ROMDIR/core-flat.img" ] || python3 tools/device.py build "$DEVICE" --kernel < /dev/null > /dev/null 2>&1 || true
CONTAINER=modern scripts/in-container.sh src/adaptation/n95camera/build.sh --device "$DEVICE" < /dev/null \
    || die "the camera library could not be built"
python3 tools/device.py build "$DEVICE" --kernel < /dev/null || die "the phone image could not be built"
[ -f "$ROMDIR/hybrid.img" ] || die "the build finished but $ROMDIR/hybrid.img is missing"
say "Nokia E71 ready ($DEVICE)"
