#!/bin/bash
# Adds the Nokia N86 8MP to an engine that engine/setup.sh has already built.
#
#   wsl -d Ubuntu -u root -- bash /mnt/c/.../engine/setup-n86.sh /mnt/c/path/to/unpacked/firmware
#
# The firmware folder must hold the unpacked flash files of RM-484, version 20.115: the core (*core.fpsx), one
# language pack (*language.fpsx), one customer file (*customer.fpsx) and, if you have it, the user area (*uda.fpsx);
# that is the set the model was checked with (engine patch 0045). Unpack the archive with an unpacker; only the
# .fpsx files are used. They are your own files; nothing here downloads firmware. A firmware installer (.exe) is
# never run.
# Takes a few minutes. Safe to run again.
set -uo pipefail

FW="${1:-}"
ENGINE="${NOKIAEMU_ENGINE:-$HOME/qembian}"
DEVICE=nokia-n86-rm484

say() { echo "NOKIAEMU-SETUP: $*"; }
die() { echo "NOKIAEMU-SETUP-ERROR: $*" >&2; exit 3; }

[ "$(id -u)" = 0 ] || die "run this as root inside WSL (wsl -u root)"
[ -d "$ENGINE/.git" ] || die "the engine is not in $ENGINE yet: run engine/setup.sh first"
[ -n "$FW" ] && [ -d "$FW" ] || die "give the folder with the unpacked N86 8MP firmware (RM-484 20.115) as the first argument"
for part in core language customer; do
    ls "$FW"/RM-484_20.115*"$part".fpsx > /dev/null 2>&1 || ls "$FW"/RM-484*"$part".fpsx > /dev/null 2>&1 \
        || die "the firmware folder has no $part file (RM-484_...$part.fpsx)"
done
cd "$ENGINE"
[ -f models/$DEVICE/model.toml ] || die "the engine has no model for this phone yet: run engine/setup.sh again (it applies engine patch 0045)"
grep -q 'nokia-n86-' src/adaptation/n95camera/build.sh 2> /dev/null || die "the engine has no camera for this phone yet: run engine/setup.sh again (it applies engine patch 0045)"

if ! ls -d roms/RM-484/20.115/ > /dev/null 2>&1; then
    say "taking the firmware into the engine's store"
    python3 tools/fw/store.py import "$FW" < /dev/null || die "tools/fw/store.py import failed"
fi
# on a new engine camera-patches.txt is not there yet: the camera build below writes it
CHECK="$(python3 tools/device.py check "$DEVICE" < /dev/null 2>&1)" || ! grep 'error: ' <<< "$CHECK" | grep -qv 'camera-patches.txt missing' || die "the engine does not accept $DEVICE (was the firmware taken in as RM-484 20.115?)"
ROMDIR="$(python3 tools/device.py paths "$DEVICE" | awk '$1=="rom_dir"{print $2}')"
if [ ! -f "$ROMDIR/core-flat.img" ]; then
    say "taking the firmware apart"
    python3 tools/fw/inventory.py --device "$DEVICE" < /dev/null > /dev/null 2>&1 || die "the firmware could not be taken apart"
fi
say "building the phone image"
# The image holds a library of ours that is linked against the firmware's own files: the camera and the FM
# tuner. Bluetooth is a driver in the engine and needs nothing here. The first image build stops at the
# missing library, so it is tried once, the library is built, and the image is built again.
[ -f "$ROMDIR/hybrid-manifest.txt" ] || python3 tools/device.py build "$DEVICE" --kernel < /dev/null > /dev/null 2>&1 || true
CONTAINER=modern scripts/in-container.sh src/adaptation/n95camera/build.sh --device "$DEVICE" < /dev/null \
    || die "the camera library could not be built"
python3 tools/device.py build "$DEVICE" --kernel < /dev/null || die "the phone image could not be built"
[ -f "$ROMDIR/hybrid.img" ] || die "the build finished but $ROMDIR/hybrid.img is missing"
say "Nokia N86 8MP ready ($DEVICE)"
