#!/bin/bash
# Adds the Nokia 5800 XpressMusic (RM-356) to an engine that engine/setup.sh has already built.
#
#   wsl -d Ubuntu -u root -- bash /mnt/c/.../engine/setup-5800.sh /mnt/c/path/to/unpacked/firmware
#
# The firmware folder must hold the unpacked RM-356 31.0.101 files: RM-356_31.0.101_prd.core.C00,
# RM-356_31.0.101_prd.rofs2.V05, RM-356_31.0.101_C01_prd.rofs3.fpsx and (optional) the user area
# RM356_31.0.008_020_xxx_U01.uda.fpsx. They are your own files; nothing here downloads firmware. Unpack the
# firmware archive with an unpacker (for a .rar: "unar" in WSL); a firmware installer (.exe) is never run.
# Takes a few minutes. Safe to run again.
set -uo pipefail

FW="${1:-}"
ENGINE="${NOKIAEMU_ENGINE:-$HOME/qembian}"
DEVICE=nokia-5800-rm356

say() { echo "NOKIAEMU-SETUP: $*"; }
die() { echo "NOKIAEMU-SETUP-ERROR: $*" >&2; exit 3; }

[ "$(id -u)" = 0 ] || die "run this as root inside WSL (wsl -u root)"
[ -d "$ENGINE/.git" ] || die "the engine is not in $ENGINE yet: run engine/setup.sh first"
[ -n "$FW" ] && [ -d "$FW" ] || die "give the folder with the unpacked RM-356 31.0.101 firmware as the first argument"
for f in RM-356_31.0.101_prd.core.C00 RM-356_31.0.101_prd.rofs2.V05 RM-356_31.0.101_C01_prd.rofs3.fpsx; do
    [ -f "$FW/$f" ] || die "the firmware folder has no $f"
done
cd "$ENGINE"

if [ ! -d roms/RM-356/31.0.101 ]; then
    say "taking the firmware into the engine's store"
    python3 tools/fw/store.py import "$FW" < /dev/null || die "tools/fw/store.py import failed"
fi
python3 tools/fw/inventory.py --device "$DEVICE" < /dev/null > /dev/null || die "tools/fw/inventory.py failed"
# Engine patch 0034: when a driver writes straight into a buffer a program passed in a request, the kernel
# keeps the request's own note of the buffer's length in step. Without it the 5800's File manager gets the
# first bytes of a file back with length 0 and cannot open app files ("File type not supported"). The engine
# applies its kernel patches only when its source tree is first set up, so an engine built before 0034 gets
# this one here.
KSRC=build/epocroot/sf/os/kernelhwsrv
KPATCH="$ENGINE/patches/kernelhwsrv/policy/0031-driver-write-keeps-message-length.patch"
[ -f "$KPATCH" ] || die "the engine has no kernel fix for the 5800's File manager yet: run engine/setup.sh again (it applies engine patch 0034)"
if ! grep -q 'a driver has written straight into a descriptor of this thread' "$KSRC/kernel/eka/kernel/sthread.cpp" 2> /dev/null; then
    say "applying the kernel fix for opening app files"
    patch -s -p1 -d "$KSRC" < "$KPATCH" || die "the kernel fix could not be applied to $KSRC"
fi
say "building the phone image"
# The image holds a library of ours that is linked against the firmware's own files: the camera
# (src/adaptation/n95camera with the newer camera interface, engine patch 0023) and the GPS receiver, with copies
# of the phone's two GPS plug-ins that lead to it (patch 0024). WLAN (0025) and Bluetooth (0028) are drivers in the engine and need
# nothing here. On a new machine the first image build lays the
# firmware's files out and stops at the missing library.
ROMDIR="$(python3 tools/device.py paths "$DEVICE" | awk '$1=="rom_dir"{print $2}')"
[ -f "$ROMDIR/core-flat.img" ] || python3 tools/device.py build "$DEVICE" --kernel < /dev/null > /dev/null 2>&1 || true
CONTAINER=modern scripts/in-container.sh src/adaptation/n95camera/build.sh --device "$DEVICE" < /dev/null \
    || die "the camera library could not be built"
python3 tools/device.py build "$DEVICE" --kernel < /dev/null || die "the phone image could not be built"
ROMDIR="$(python3 tools/device.py paths "$DEVICE" | awk '$1=="rom_dir"{print $2}')"
[ -f "$ROMDIR/hybrid.img" ] || die "the build finished but $ROMDIR/hybrid.img is missing"
say "Nokia 5800 XpressMusic ready"
