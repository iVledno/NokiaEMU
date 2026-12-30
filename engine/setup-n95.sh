#!/bin/bash
# Adds the Nokia N95 8GB to an engine that engine/setup.sh has already built.
#
#   wsl -d Ubuntu -u root -- bash /mnt/c/.../engine/setup-n95.sh /mnt/c/path/to/unpacked/firmware
#
# The firmware folder must hold RM-320_35.0.001_PR.C0R (core), RM-320_35.0.001_PR.v05 (the language pack) and, if you
# have it, RM320_31.0.002_025_xxx_U01_uda.fpsx. They are your own files; nothing here downloads firmware. A firmware
# installer (.exe) is never run.
# Takes a few minutes. Safe to run again.
set -uo pipefail

FW="${1:-}"
ENGINE="${NOKIAEMU_ENGINE:-$HOME/qembian}"
MODEL=nokia-n95-8gb-rm320
VARIANT=35.0.001-v05
DEVICE="$MODEL@$VARIANT"

say() { echo "NOKIAEMU-SETUP: $*"; }
die() { echo "NOKIAEMU-SETUP-ERROR: $*" >&2; exit 3; }

[ "$(id -u)" = 0 ] || die "run this as root inside WSL (wsl -u root)"
[ -d "$ENGINE/.git" ] || die "the engine is not in $ENGINE yet: run engine/setup.sh first"
[ -n "$FW" ] && [ -d "$FW" ] || die "give the folder with the unpacked RM-320 35.0.001 firmware as the first argument"
for f in RM-320_35.0.001_PR.C0R RM-320_35.0.001_PR.v05; do
    [ -f "$FW/$f" ] || die "the firmware folder has no $f"
done
cd "$ENGINE"

if [ ! -f roms/RM-320/35.0.001/rom.toml ]; then
    say "taking the firmware into the engine's store"
    python3 tools/fw/store.py import "$FW" < /dev/null || die "tools/fw/store.py import failed"
fi
if [ ! -f "models/$MODEL/firmware/$VARIANT/firmware.toml" ]; then
    python3 tools/device.py firmware-add "$MODEL" RM-320/35.0.001 --rofs2 05 --name "$VARIANT" < /dev/null \
        || die "tools/device.py firmware-add failed"
    # same core image as the reference 35.0.001 build, so the same user window
    printf '\n[firmware.rom]\nuser_window_start = 0x80320000\n' >> "models/$MODEL/firmware/$VARIANT/firmware.toml"
fi
say "building the phone image"
# The image holds two libraries of ours that are linked against the firmware's own files: the camera, GPS receiver and
# FM tuner (src/adaptation/n95camera) and the 3D graphics the Maps application needs (src/sygl). On a new machine the
# first image build lays the firmware's files out and stops at the missing library.
ROMDIR="$(python3 tools/device.py paths "$DEVICE" | awk '$1=="rom_dir"{print $2}')"
[ -f "$ROMDIR/core-flat.img" ] || python3 tools/fw/inventory.py --device "$DEVICE" < /dev/null > /dev/null 2>&1 || true
[ -f "$ROMDIR/core-flat.img" ] || python3 tools/device.py build "$DEVICE" --kernel < /dev/null > /dev/null 2>&1 || true
CONTAINER=modern scripts/in-container.sh src/adaptation/n95camera/build.sh --device "$DEVICE" < /dev/null \
    || die "the camera library could not be built"
CONTAINER=modern scripts/in-container.sh src/sygl/build.sh --device "$DEVICE" < /dev/null || die "the 3D library could not be built"
python3 tools/device.py build "$DEVICE" --kernel < /dev/null || die "the phone image could not be built"
[ -f "$ROMDIR/hybrid.img" ] || die "the build finished but $ROMDIR/hybrid.img is missing"
say "Nokia N95 8GB ready ($DEVICE)"
