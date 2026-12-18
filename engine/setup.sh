#!/bin/bash
# Builds the phone engine (qembian + QEMU) inside WSL for the Nokia N95 8GB.
#
#   wsl -d Ubuntu -u root -- bash /mnt/c/.../engine/setup.sh /mnt/c/path/to/unpacked/firmware
#
# The firmware folder must hold RM-320_35.0.001_PR.C0R, RM-320_35.0.001_PR.v05 and (optional)
# RM320_31.0.002_025_xxx_U01_uda.fpsx. They are your own files; nothing here downloads firmware.
# Safe to run again: finished steps are skipped. The whole build takes roughly an hour and several
# GB of disk. These are the steps that built the working engine on the first PC; the script as a
# whole has not been re-run from an empty machine yet.
set -euo pipefail

FW="${1:-}"
ENGINE="${NOKIAEMU_ENGINE:-$HOME/qembian}"
COMMIT=d9995d3577025f9ab23fe0af997dfc853050cdd0
DEVICE=nokia-n95-8gb-rm320
VARIANT=35.0.001-v05
HERE="$(cd "$(dirname "$0")" && pwd)"
STAMPS="$HOME/.nokiaemu/stamps"

say() { echo "NOKIAEMU-SETUP: $*"; }
die() { echo "NOKIAEMU-SETUP-ERROR: $*" >&2; exit 3; }
step() {                       # step NAME COMMAND...   run once, remember success
    local name="$1"; shift
    if [ -e "$STAMPS/$name" ]; then say "$name: already done"; return; fi
    say "$name ..."
    "$@" || die "step \"$name\" failed (see the output above)"
    mkdir -p "$STAMPS"; touch "$STAMPS/$name"
}

[ "$(id -u)" = 0 ] || die "run this as root inside WSL (wsl -u root)"
[ -n "$FW" ] && [ -d "$FW" ] || die "give the folder with the unpacked RM-320 35.0.001 firmware as the first argument"
for f in RM-320_35.0.001_PR.C0R RM-320_35.0.001_PR.v05; do
    [ -f "$FW/$f" ] || die "the firmware folder has no $f"
done

step packages apt-get install -y podman git curl python3 python3-venv python3-pil mtools dosfstools

if [ ! -d "$ENGINE/.git" ]; then
    say "getting qembian"
    git clone https://github.com/emgfc/qembian "$ENGINE" || die "could not clone qembian"
fi
cd "$ENGINE"
git cat-file -e "$COMMIT" 2>/dev/null || git fetch origin "$COMMIT" || die "qembian commit $COMMIT is not available"
[ "$(git rev-parse HEAD)" = "$COMMIT" ] || git checkout -q "$COMMIT" || die "could not check out qembian $COMMIT (local changes?)"

# The patches build on each other (several change the same files), so "is it applied?" is asked forwards:
# a patch that still applies cleanly is missing; the newest one must then be found in the source.
LAST=""
for p in "$HERE"/patches/*.patch; do
    LAST="$p"
    if git apply --check "$p" 2>/dev/null; then
        git apply "$p" || die "could not apply $(basename "$p")"; say "$(basename "$p"): applied"
        rm -f "$STAMPS/device-build" "$STAMPS/qemu"      # a new engine change: build the phone image and QEMU again
    else say "$(basename "$p"): already applied"; fi
done
[ -z "$LAST" ] || git apply --reverse --check "$LAST" 2>/dev/null \
    || die "the engine source in $ENGINE does not match engine/patches (local changes?)"

STORE="roms/RM-320/35.0.001"
mkdir -p "$STORE"
for f in RM-320_35.0.001_PR.C0R RM-320_35.0.001_PR.v05 RM320_31.0.002_025_xxx_U01_uda.fpsx; do
    [ -f "$FW/$f" ] && [ ! -f "$STORE/$f" ] && cp "$FW/$f" "$STORE/$f"
done

step fetch       scripts/fetch.sh
step epocroot    scripts/setup-epocroot.sh
step hosttools   scripts/build-hosttools.sh
if [ ! -f "models/$DEVICE/firmware/$VARIANT/firmware.toml" ]; then
    say "adding firmware $VARIANT"
    python3 tools/device.py firmware-add "$DEVICE" RM-320/35.0.001 --rofs2 05 --name "$VARIANT" < /dev/null \
        || die "tools/device.py firmware-add failed"
    # same core image as the reference 35.0.001 build, so the same user window
    printf '\n[firmware.rom]\nuser_window_start = 0x80320000\n' >> "models/$DEVICE/firmware/$VARIANT/firmware.toml"
fi
# The phone image holds two libraries of ours that are linked against the firmware's own files: the camera and GPS
# receiver (src/adaptation/n95camera, engine patches 0006 and 0007) and the 3D graphics the Maps application needs
# (src/sygl, OpenGL ES drawn in software; patch 0008 lets it build without Nokia's SDK). The Bluetooth chip driver
# (src/standins/bc02, patch 0009) is built with the kernel by the image build itself. On a new machine the first
# image build lays the firmware's files out and stops at the missing camera library.
build_image() {
    local dir; dir="$(python3 tools/device.py paths "$DEVICE@$VARIANT" | awk '$1=="rom_dir"{print $2}')"
    [ -f "$dir/core-flat.img" ] || python3 tools/device.py build "$DEVICE@$VARIANT" --kernel || true
    CONTAINER=modern scripts/in-container.sh src/adaptation/n95camera/build.sh --device "$DEVICE@$VARIANT" || return 1
    CONTAINER=modern scripts/in-container.sh src/sygl/build.sh --device "$DEVICE@$VARIANT" || return 1
    python3 tools/device.py build "$DEVICE@$VARIANT" --kernel
}
step device-build build_image
step qemu         scripts/build-qemu-modern.sh

ROMDIR="$(python3 tools/device.py paths "$DEVICE@$VARIANT" | awk '$1=="rom_dir"{print $2}')"
[ -f "$ROMDIR/hybrid.img" ] || die "the build finished but $ROMDIR/hybrid.img is missing"
say "engine ready in $ENGINE"
