#!/usr/bin/env bash
# nokiaemu engine launcher. Runs inside WSL (the Windows app copies it there and starts it).
#   launch.sh DEVICE_ID VNC_DISPLAY QMP_PORT [--reset]
# Starts qembian's QEMU headless with the phone's screen on VNC display VNC_DISPLAY (TCP 5900+N)
# and QMP on TCP QMP_PORT, both on loopback. The phone's drives are kept between runs in
# <engine>/build/nokiaemu/<DEVICE_ID>/drives/; --reset deletes them first (factory reset).
# Errors the app shows to the user are printed as "NOKIAEMU-ERROR: <text>".
set -uo pipefail
DEVICE="${1:?device id}"; VNC="${2:?vnc display}"; QMP="${3:?qmp port}"; RESET="${4:-}"
ENGINE="${NOKIAEMU_ENGINE:-$HOME/qembian}"
fail() { echo "NOKIAEMU-ERROR: $*"; exit 3; }

[ -x "$ENGINE/scripts/run-modern.sh" ] || fail "the engine is not installed in WSL ($ENGINE is missing). Run engine/setup.sh first (see README)."
cd "$ENGINE" || fail "cannot enter $ENGINE"
export SYBORG_DEVICE="$DEVICE"

ROMDIR="$(python3 tools/device.py paths "$DEVICE" 2>/dev/null | awk '$1=="rom_dir"{print $2}')"
[ -n "$ROMDIR" ] && [ -f "$ROMDIR/hybrid.img" ] || fail "no built phone image for $DEVICE. Run engine/setup.sh with your firmware folder (see README)."
[ -f "$ROMDIR/syborg-device.dtb" ] || fail "the phone image for $DEVICE is incomplete (no device tree). Re-run engine/setup.sh."

HOME_DIR="$ENGINE/build/nokiaemu/$DEVICE"   # inside the engine tree: the QEMU container only sees that
DRIVES="$HOME_DIR/drives"
mkdir -p "$DRIVES" || fail "cannot create $DRIVES"
if [ "$RESET" = "--reset" ]; then
  echo "NOKIAEMU: factory reset, deleting the phone's drives"
  rm -f "$DRIVES"/nvmemory.img "$DRIVES"/nvmemory2.img "$DRIVES"/rtc-offset
fi
for kind in nvmem nvmem2; do
  img="$DRIVES/nvmemory.img"; [ "$kind" = nvmem2 ] && img="$DRIVES/nvmemory2.img"
  if [ ! -f "$img" ]; then
    echo "NOKIAEMU: creating drive $(basename "$img")"
    python3 tools/device.py drive-image --kind "$kind" --out "$img" "$DEVICE" < /dev/null \
      || fail "could not create the phone's drive $(basename "$img") (is mtools installed? re-run engine/setup.sh)"
  fi
done

# a previous engine of ours still holding the drives or the ports (the app was killed)
for pid in $(pgrep -f 'qemu-system-arm.*-name nokiaemu' 2>/dev/null); do
  echo "NOKIAEMU: stopping a left-over engine (pid $pid)"
  kill "$pid" 2>/dev/null
done
sleep 0.3

AUDIO="${NOKIAEMU_AUDIO:-none}"
echo "NOKIAEMU: starting $DEVICE (vnc :$VNC, qmp $QMP, audio $AUDIO)"
exec scripts/run-modern.sh --name nokiaemu \
  --nvmem "$DRIVES/nvmemory.img" --nvmem2 "$DRIVES/nvmemory2.img" \
  --serial-log "$HOME_DIR/serial.log" --dtb "$ROMDIR/syborg-device.dtb" "$ROMDIR/hybrid.img" \
  -vnc "127.0.0.1:$VNC" -qmp "tcp:127.0.0.1:$QMP,server=on,wait=off" \
  -audiodev "$AUDIO,id=snd0" -machine audiodev=snd0 \
  -global syborg-gl.backend=off \
  -global "syborg-rtc.offset-file=$DRIVES/rtc-offset" < /dev/null
