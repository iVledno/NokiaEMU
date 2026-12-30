#!/bin/bash
# Adds the Nokia E61 to an engine that engine/setup.sh has already built.
#
#   wsl -d Ubuntu -u root -- bash /mnt/c/.../engine/setup-e61.sh /mnt/c/path/to/unpacked/firmware
#
# The firmware folder must hold the unpacked flash files of the E61, RM-89, version 3.0633.09.04:
# rm89_m128_h20_ks_prod_306330904_c00_combined.bin (core) and the language file
# rm89_m128_h20_ks_prod_306330904_v05_variant.bin (the one the model was checked with, engine patch 0039).
# They are your own files; nothing here downloads firmware. Unpack the firmware archive with an unpacker
# (for a .rar: "unar" in WSL); a firmware installer (.exe) is never run.
# Takes a few minutes. Safe to run again.
set -uo pipefail

FW="${1:-}"
ENGINE="${NOKIAEMU_ENGINE:-$HOME/qembian}"
DEVICE=nokia-e61-rm89

say() { echo "NOKIAEMU-SETUP: $*"; }
die() { echo "NOKIAEMU-SETUP-ERROR: $*" >&2; exit 3; }

[ "$(id -u)" = 0 ] || die "run this as root inside WSL (wsl -u root)"
[ -d "$ENGINE/.git" ] || die "the engine is not in $ENGINE yet: run engine/setup.sh first"
[ -n "$FW" ] && [ -d "$FW" ] || die "give the folder with the unpacked E61 firmware (RM-89 3.0633.09.04) as the first argument"
ls "$FW"/rm89_*_c00_combined.bin > /dev/null 2>&1 || die "the firmware folder has no core file (rm89_..._c00_combined.bin)"
ls "$FW"/rm89_*_variant.bin > /dev/null 2>&1 || die "the firmware folder has no language file (rm89_..._v05_variant.bin)"
cd "$ENGINE"
[ -f models/$DEVICE/model.toml ] || die "the engine has no model for this phone"
grep -q 'qsemi' models/$DEVICE/keymap.toml 2> /dev/null || die "the engine's E61 model is not the checked one yet: run engine/setup.sh again (it applies engine patch 0039)"

if ! ls -d roms/RM-89/3.0633.09.04/ > /dev/null 2>&1; then
    say "taking the firmware into the engine's store"
    python3 tools/fw/store.py import "$FW" < /dev/null || die "tools/fw/store.py import failed"
fi
# on a new engine camera-patches.txt is not there yet: the camera build below writes it
CHECK="$(python3 tools/device.py check "$DEVICE" < /dev/null 2>&1)" || ! grep 'error: ' <<< "$CHECK" | grep -qv 'camera-patches.txt missing' || die "the engine does not accept $DEVICE (was the firmware taken in as RM-89 3.0633.09.04?)"
ROMDIR="$(python3 tools/device.py paths "$DEVICE" | awk '$1=="rom_dir"{print $2}')"
if [ ! -f "$ROMDIR/core-flat.img" ]; then
    say "taking the firmware apart"
    python3 tools/fw/inventory.py --device "$DEVICE" < /dev/null > /dev/null 2>&1 || die "the firmware could not be taken apart"
fi
say "building the phone image"
python3 tools/device.py build "$DEVICE" --kernel < /dev/null || die "the phone image could not be built"
[ -f "$ROMDIR/hybrid.img" ] || die "the build finished but $ROMDIR/hybrid.img is missing"
say "Nokia E61 ready ($DEVICE)"
