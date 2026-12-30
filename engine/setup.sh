#!/bin/bash
# Builds the phone engine (qembian + QEMU) inside WSL. It needs no firmware; each phone is added afterwards by its own
# setup-....sh. The app's "Import firmware" button does both (engine/import.sh); by hand:
#
#   wsl -d Ubuntu -u root -- bash /mnt/c/.../engine/setup.sh                                      the engine only
#   wsl -d Ubuntu -u root -- bash /mnt/c/.../engine/setup.sh /mnt/c/path/to/unpacked/firmware     and the N95 8GB
#
# It downloads qembian and its sources (about 4 GB, no firmware) and builds them in containers. Safe to run again:
# finished steps are skipped, and an engine from an older version gets the new patches.
set -euo pipefail

FW="${1:-}"
ENGINE="${NOKIAEMU_ENGINE:-$HOME/qembian}"
COMMIT=d9995d3577025f9ab23fe0af997dfc853050cdd0
HERE="$(cd "$(dirname "$0")" && pwd)"
STAMPS="$ENGINE/build/nokiaemu-setup"         # what is done, kept with the engine it is about
QEMU=build/qemu-modern-ct/install/bin/qemu-system-arm

say() { echo "NOKIAEMU-SETUP: $*"; }
die() { echo "NOKIAEMU-SETUP-ERROR: $*" >&2; exit 3; }
step() {                       # step NAME TEXT COMMAND...   run once, remember success
    local name="$1" text="$2"; shift 2
    if [ -e "$STAMPS/$name" ]; then say "$text: already done"; return; fi
    say "$text"
    "$@" < /dev/null || die "this step failed: $text (see the lines above)"
    mkdir -p "$STAMPS"; touch "$STAMPS/$name"
}
# The table of system calls in the kernel's source is an old one until it is generated from all personalities. Some of
# the package's own test programs do not build with this compiler; the kernel and its libraries have to.
build_kernel() {
    local k=build/epocroot/sf/os/kernelhwsrv/kernel/eka/kernel m maps=()
    for m in personalities/*/exec.map; do maps+=("$(basename "$(dirname "$m")")=$m"); done
    python3 -I tools/personality/gen_exec_map.py $k/execs.txt $k/execpers_map.h "${maps[@]}" && scripts/build-kernel.sh udeb && [ -f build/epocroot/epoc32/release/armv5/lib/ekern.dso ] \
        && [ -f build/epocroot/epoc32/release/armv5/udeb/ksrt_gcce.lib ]
}
packages() { export DEBIAN_FRONTEND=noninteractive; apt-get update -q && apt-get install -y -q podman git curl patch unzip xz-utils bzip2 python3 python3-venv python3-pil mtools dosfstools; }

[ "$(id -u)" = 0 ] || die "run this as root inside WSL (wsl -u root)"
[ -z "$FW" ] || [ -d "$FW" ] || die "there is no folder $FW"

for tool in podman git curl patch mcopy mkfs.fat; do
    command -v "$tool" > /dev/null || { say "installing Ubuntu packages"; packages || die "the Ubuntu packages could not be installed (is there an internet connection?)"; break; }
done
python3 -c 'import PIL' 2> /dev/null || packages || die "the Ubuntu packages could not be installed"

if [ ! -d "$ENGINE/.git" ]; then
    say "getting the engine's source"
    git clone -q "${NOKIAEMU_QEMBIAN:-https://github.com/emgfc/qembian}" "$ENGINE" || die "could not download qembian (is there an internet connection?)"
fi
cd "$ENGINE"
git cat-file -e "$COMMIT" 2>/dev/null || git fetch origin "$COMMIT" || die "qembian commit $COMMIT is not available"
[ "$(git rev-parse HEAD)" = "$COMMIT" ] || git checkout -q "$COMMIT" || die "could not check out qembian $COMMIT (local changes?)"

# an engine built before the notes were kept here (or by hand): it is there, so it counts as built
if [ ! -d "$STAMPS" ] && [ -x "$QEMU" ] && [ -f build/epocroot/epoc32/release/armv5/lib/ekern.dso ]; then
    mkdir -p "$STAMPS"; touch "$STAMPS"/{fetch,epocroot,hosttools,kernel,baseport,qemu}
fi

# The patches build on each other (several change the same files), so "is it applied?" is asked forwards:
# a patch that still applies cleanly is missing; the newest one must then be found in the source.
say "applying the phone patches"
LAST=""
for p in "$HERE"/patches/*.patch; do
    LAST="$p"
    if git apply --check "$p" 2>/dev/null; then
        git apply --whitespace=nowarn "$p" || die "could not apply $(basename "$p")"; echo "$(basename "$p"): applied"
        rm -f "$STAMPS/qemu"                             # a new engine change: build QEMU again
    else echo "$(basename "$p"): already applied"; fi
done
[ -z "$LAST" ] || git apply --reverse --check "$LAST" 2>/dev/null \
    || die "the engine source in $ENGINE does not match engine/patches (local changes?)"

step fetch     "downloading the engine's sources (about 4 GB)"  scripts/fetch.sh
step epocroot  "laying out the Symbian sources"                 scripts/setup-epocroot.sh
step hosttools "building the Symbian tools"                     scripts/build-hosttools.sh
step kernel    "building the Symbian kernel and its libraries"  build_kernel
# the other base port (E61, N73) takes files from this one
step baseport  "building the standard base port"                scripts/build-syborg.sh udeb
# in the container: the PC then needs no compiler and no development packages of its own
step qemu      "building the emulator core"                     scripts/build-qemu-modern.sh --container
[ -x "$QEMU" ] || die "the build finished but $ENGINE/$QEMU is missing"
say "engine ready in $ENGINE"
[ -z "$FW" ] || exec bash "$HERE/setup-n95.sh" "$FW"
