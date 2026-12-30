#!/bin/bash
# Adds the Nokia N82 to an engine that engine/setup.sh has already built.
#
#   wsl -d Ubuntu -u root -- bash /mnt/c/.../engine/setup-n82.sh /mnt/c/path/to/unpacked/firmware
#
# The firmware folder must hold the unpacked flash files of the N82, RM-313, version 31.0.016:
# RM-313_31.0.016_PR.C0R (core) and RM-313_31.0.016_PR.v05 (the language pack). That is the firmware
# phones/n82-photo names and the one the model was checked with (engine patch 0032). They are your own
# files; nothing here downloads firmware. A firmware installer (.exe) is never run: unpack it with an
# unpacker, and if that fails use a firmware set that comes as plain files.
# Takes a few minutes. Safe to run again.
set -uo pipefail

FW="${1:-}"
ENGINE="${NOKIAEMU_ENGINE:-$HOME/qembian}"
DEVICE=nokia-n82-rm313

say() { echo "NOKIAEMU-SETUP: $*"; }
die() { echo "NOKIAEMU-SETUP-ERROR: $*" >&2; exit 3; }

[ "$(id -u)" = 0 ] || die "run this as root inside WSL (wsl -u root)"
[ -d "$ENGINE/.git" ] || die "the engine is not in $ENGINE yet: run engine/setup.sh first"
[ -n "$FW" ] && [ -d "$FW" ] || die "give the folder with the unpacked N82 firmware as the first argument"
ls "$FW"/RM-313_31.0.016_PR.C0R > /dev/null 2>&1 || die "the firmware folder has no core file (RM-313_31.0.016_PR.C0R)"
ls "$FW"/RM-313_31.0.016_PR.v?? > /dev/null 2>&1 || die "the firmware folder has no language file (RM-313_31.0.016_PR.v05)"
cd "$ENGINE"
[ -f models/nokia-n82-rm313/model.toml ] || die "the engine has no N82 model yet: run engine/setup.sh again (it applies engine patch 0032)"
grep -q 'nokia-n82-' src/adaptation/n95camera/build.sh 2> /dev/null || die "the engine has no N82 camera yet: run engine/setup.sh again (it applies engine patch 0032)"

if ! ls -d roms/RM-313/*31.0.016*/ > /dev/null 2>&1; then
    say "taking the firmware into the engine's store"
    python3 tools/fw/store.py import "$FW" < /dev/null || die "tools/fw/store.py import failed"
fi
# on a new engine camera-patches.txt is not there yet: the camera build below writes it
CHECK="$(python3 tools/device.py check "$DEVICE" < /dev/null 2>&1)" || ! grep 'error: ' <<< "$CHECK" | grep -qv 'camera-patches.txt missing' || die "the engine does not accept $DEVICE (was the firmware taken in as RM-313 31.0.016?)"
say "building the phone image"
# The image holds a library of ours that is linked against the firmware's own files: the camera, the GPS
# receiver and the FM tuner. WLAN and Bluetooth are drivers in the engine and need nothing here. On a new
# machine the firmware is taken apart first, and the first image build stops at the missing library.
ROMDIR="$(python3 tools/device.py paths "$DEVICE" | awk '$1=="rom_dir"{print $2}')"
[ -f "$ROMDIR/core-flat.img" ] || python3 tools/fw/inventory.py --device "$DEVICE" < /dev/null > /dev/null 2>&1 || true
[ -f "$ROMDIR/core-flat.img" ] || python3 tools/device.py build "$DEVICE" --kernel < /dev/null > /dev/null 2>&1 || true
CONTAINER=modern scripts/in-container.sh src/adaptation/n95camera/build.sh --device "$DEVICE" < /dev/null \
    || die "the camera library could not be built"
# Maps needs OpenGL ES: the engine's software one (as on the N95), when the engine's N82 model asks for it
if grep -q '^impl = "sygl"' models/nokia-n82-rm313/model.toml; then
    CONTAINER=modern scripts/in-container.sh src/sygl/build.sh --device "$DEVICE" < /dev/null \
        || die "the 3D library could not be built"
fi
python3 tools/device.py build "$DEVICE" --kernel < /dev/null || die "the phone image could not be built"
[ -f "$ROMDIR/hybrid.img" ] || die "the build finished but $ROMDIR/hybrid.img is missing"
say "Nokia N82 ready ($DEVICE)"
