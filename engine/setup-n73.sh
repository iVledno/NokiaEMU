#!/bin/bash
# Adds the Nokia N73 to an engine that engine/setup.sh has already built.
#
#   wsl -d Ubuntu -u root -- bash /mnt/c/.../engine/setup-n73.sh /mnt/c/path/to/unpacked/firmware
#
# The firmware folder must hold the unpacked flash files of the N73 Music Edition, RM-133, version
# 4.0839.42.2.1: N73_4.0839.42.2.1_western_C00_PRD_cc.fpsx (core) and N73_rofx_4.0839.42.2.1_PRD.V05 (the
# language pack with English). That is the firmware the engine's N73 model was made with, and the one
# phones/n73-photo names. They are your own files; nothing here downloads firmware. Unpack the firmware
# archive with an unpacker (for a .rar: "unar" in WSL); a firmware installer (.exe) is never run.
# The files of the plain N73, RM-132 version 3.0717.1.4.1, are taken as well (the engine knows that phone
# as nokia-n73-rm132; its language pack .V16 is Chinese); the script then says what to change in phone.json.
# Takes a few minutes. Safe to run again.
set -uo pipefail

FW="${1:-}"
ENGINE="${NOKIAEMU_ENGINE:-$HOME/qembian}"

say() { echo "NOKIAEMU-SETUP: $*"; }
die() { echo "NOKIAEMU-SETUP-ERROR: $*" >&2; exit 3; }

[ "$(id -u)" = 0 ] || die "run this as root inside WSL (wsl -u root)"
[ -d "$ENGINE/.git" ] || die "the engine is not in $ENGINE yet: run engine/setup.sh first"
[ -n "$FW" ] && [ -d "$FW" ] || die "give the folder with the unpacked N73 firmware as the first argument"
ls "$FW"/N73_*_C00_PRD_cc.fpsx > /dev/null 2>&1 || die "the firmware folder has no core file (N73_..._C00_PRD_cc.fpsx)"
ls "$FW"/N73_rofx_*.V?? > /dev/null 2>&1 || die "the firmware folder has no language file (N73_rofx_....V05)"
cd "$ENGINE"

have() { ls -d "roms/$1"/*/ > /dev/null 2>&1; }
if ! have RM-133 && ! have RM-132; then
    say "taking the firmware into the engine's store"
    python3 tools/fw/store.py import "$FW" < /dev/null || die "tools/fw/store.py import failed"
fi
if have RM-133; then DEVICE=nokia-n73-rm133
elif have RM-132; then DEVICE=nokia-n73-rm132
else die "the files were not recognised as N73 firmware (RM-133 or RM-132)"
fi
# The N73's kernel is the engine's "moving memory model" build for the ARM926 processor. In an engine set up
# before engine patch 0019 its generated settings carry a processor control value meant for the N95's processor,
# and that kernel stops in its first instructions (black screen). Take the line out; the build below redoes the kernel.
CFG=build/epocroot/sf/adapt/qemu/baseport/syborgmv/config.inc
[ -f "$CFG" ] && sed -i '/^\tINIT_NUMERIC_CONSTANT\tInitialMMUCR,/d' "$CFG"
# Engine patch 0033: the kernel lets a thread that resumes another one go on running. Without it the N73's Java
# manager loses a start-up signal and the app installer stays at "Installing". The engine applies its kernel
# patches only when its source tree is first set up, so an engine built before 0033 gets this one here.
KSRC=build/epocroot/sf/os/kernelhwsrv
KPATCH="$ENGINE/patches/kernelhwsrv/policy/0030-resume-keeps-caller-running.patch"
[ -f "$KPATCH" ] || die "the engine has no kernel fix for the N73 app installer yet: run engine/setup.sh again (it applies engine patch 0033)"
if ! grep -q 'a thread that resumes another one goes on running' "$KSRC/kernel/eka/kernel/sexec.cpp" 2> /dev/null; then
    say "applying the kernel fix for the app installer"
    patch -s -p1 -d "$KSRC" < "$KPATCH" || die "the kernel fix could not be applied to $KSRC"
fi
python3 tools/fw/inventory.py --device "$DEVICE" < /dev/null > /dev/null || die "tools/fw/inventory.py failed (the engine's N73 model is made for RM-133 4.0839.42.2.1 and RM-132 3.0717.1.4.1)"
# The image of the RM-133 holds a library of ours that is linked against the firmware's own files: the camera and
# the FM tuner. It has to exist before the image is built.
if [ "$DEVICE" = nokia-n73-rm133 ]; then
    grep -q 'nokia-n73-' src/adaptation/n95camera/build.sh 2> /dev/null || die "the engine has no N73 camera yet: run engine/setup.sh again"
    say "building the camera library"
    # on a new machine the first image build takes the firmware apart and then stops at the missing library
    ROMDIR="$(python3 tools/device.py paths "$DEVICE" | awk '$1=="rom_dir"{print $2}')"
    [ -f "$ROMDIR/core-flat.img" ] || python3 tools/device.py build "$DEVICE" --kernel < /dev/null > /dev/null 2>&1 || true
    CONTAINER=modern scripts/in-container.sh src/adaptation/n95camera/build.sh --device "$DEVICE" < /dev/null \
        || die "the camera library could not be built"
fi
say "building the phone image"
python3 tools/device.py build "$DEVICE" --kernel < /dev/null || die "the phone image could not be built"
ROMDIR="$(python3 tools/device.py paths "$DEVICE" | awk '$1=="rom_dir"{print $2}')"
[ -f "$ROMDIR/hybrid.img" ] || die "the build finished but $ROMDIR/hybrid.img is missing"
[ "$DEVICE" = nokia-n73-rm133 ] || say "this is the plain N73 (RM-132): put \"device\": \"$DEVICE\" in phones/n73-photo/phone.json"
say "Nokia N73 ready ($DEVICE)"
