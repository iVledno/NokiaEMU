#!/bin/bash
# What the app's "Import firmware" button runs inside WSL: builds the engine if it is not there yet, then adds one phone.
#   import.sh setup-PHONE.sh FOLDER      FOLDER holds that phone's firmware files (the app has collected them)
#   import.sh --unpack ARCHIVE FOLDER NAME...   takes these files out of an archive Windows cannot unpack (older .rar)
#   import.sh --stop                     ends a running import; what is finished stays finished
# Lines that start with NOKIAEMU-SETUP: are shown in the app, NOKIAEMU-SETUP-ERROR: is why it stopped.
set -uo pipefail
HERE="$(cd "$(dirname "$0")" && pwd)"
ENGINE="${NOKIAEMU_ENGINE:-$HOME/qembian}"
RUN="$HOME/.nokiaemu"; mkdir -p "$RUN"
die() { echo "NOKIAEMU-SETUP-ERROR: $*"; exit 3; }

if [ "${1:-}" = --stop ]; then
    [ -s "$RUN/import.pid" ] && kill -TERM -- "-$(cat "$RUN/import.pid")" 2> /dev/null
    # the build's containers do not belong to that process group; a phone's container does not carry this label
    sleep 1; for c in $(podman ps -q --filter label=nokiaemu-import 2> /dev/null); do podman kill "$c" > /dev/null 2>&1; done
    exit 0
fi
if [ "${1:-}" = --unpack ]; then
    ARCHIVE="$2" OUT="$3"; shift 3
    if ! command -v unar > /dev/null; then
        echo "installing the unpacker (unar)"
        export DEBIAN_FRONTEND=noninteractive; { apt-get update -q && apt-get install -y -q unar; } 2>&1 || die "the unpacker could not be installed (is there an internet connection?)"
    fi
    TMP="$OUT/unpacked"; rm -rf "$TMP"; mkdir -p "$TMP"
    WANT=(); for n in "$@"; do WANT+=("*$n"); done
    unar -q -f -D -o "$TMP" "$ARCHIVE" "${WANT[@]}" < /dev/null 2>&1 | tail -5
    for n in "$@"; do find "$TMP" -type f -name "$n" -exec mv -f {} "$OUT/$n" \; ; done
    rm -rf "$TMP"; exit 0
fi
case "${1:-}" in setup-*.sh) [ -f "$HERE/$1" ] || die "engine/$1 is missing" ;; *) die "which phone?" ;; esac
[ -d "${2:-}" ] || die "the folder with the firmware files is missing"
# its own process group, so that --stop reaches everything it started
[ "$(ps -o pgid= $$ | tr -d ' ')" = $$ ] || exec setsid --wait bash "$0" "$@"
exec 9> "$RUN/import.lock"; flock -n 9 || die "another import is still running"
echo $$ > "$RUN/import.pid"; trap 'rm -f "$RUN/import.pid"' EXIT

# room on the Windows drive that holds WSL's disk (launch.sh explains how it is found)
WSL_DRIVE="$(timeout 5 /mnt/c/Windows/System32/reg.exe query 'HKCU\Software\Microsoft\Windows\CurrentVersion\Lxss' /s < /dev/null 2>/dev/null | tr -d '\r' | awk -v d="${WSL_DISTRO_NAME:-Ubuntu}" '
  /^HKEY/ { b = ""; n = "" }
  $1 == "BasePath" { b = $0; sub(/.*REG_SZ +/, "", b); if (match(b, /[A-Za-z]:/)) b = tolower(substr(b, RSTART, 1)); else b = "" }
  $1 == "DistributionName" { n = $0; sub(/.*REG_SZ +/, "", n) }
  b != "" && n == d { print b; exit }')"
case "$WSL_DRIVE" in [a-z]) ;; *) WSL_DRIVE=c ;; esac
FREE_GB=$(( $(df -Pm "/mnt/$WSL_DRIVE" 2>/dev/null | awk 'NR==2{print $4}') / 1024 ))
NEED=2; [ -x "$ENGINE/build/qemu-modern-ct/install/bin/qemu-system-arm" ] || NEED=16
[ "${NOKIAEMU_SKIP_SPACE:-}" ] || [ "$FREE_GB" -ge "$NEED" ] || die "Windows drive ${WSL_DRIVE^^}: has $FREE_GB GB free, this needs about $NEED GB. Free some space and try again."

export CONTAINER_ARGS="${CONTAINER_ARGS:-} --label nokiaemu-import=1"        # so that --stop finds them
bash "$HERE/setup.sh" 2>&1 || exit 3
bash "$HERE/$1" "$2" 2>&1 || exit 3
