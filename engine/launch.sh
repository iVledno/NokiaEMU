#!/usr/bin/env bash
# nokiaemu engine launcher. Runs inside WSL (the Windows app copies it there and starts it).
#   launch.sh DEVICE_ID VNC_DISPLAY QMP_PORT [--reset|--save|--restore] [--sim OPERATOR] [--sound] [--clock-now] [--files DIR]
# Starts qembian's QEMU headless with the phone's screen on VNC display VNC_DISPLAY (TCP 5900+N)
# and QMP on TCP QMP_PORT, both on loopback. The phone's drives are kept between runs in
# <engine>/build/nokiaemu/<DEVICE_ID>/drives/; --reset deletes them first (factory reset).
# --save first copies the drives to <...>/saved/ (a state to go back to), --restore copies them back.
# --sim puts a virtual SIM card in (the phone registers on a network called OPERATOR), --sound plays
# the phone's audio through WSLg, --clock-now forgets the date set in the phone (it follows the PC).
# --files DIR exchanges files with the phone's mass memory (E:) before it starts, in place of the USB cable:
# what lies in DIR/to-phone is copied onto E: and moved to DIR/sent, and the phone's own folders on E: are
# copied out to DIR/from-phone.
# Errors the app shows to the user are printed as "NOKIAEMU-ERROR: <text>".
set -uo pipefail
DEVICE="${1:?device id}"; VNC="${2:?vnc display}"; QMP="${3:?qmp port}"; shift 3
RESET=""; SAVE=""; RESTORE=""; SIM=""; SOUND=""; CLOCK=""; FILES=""
while [ $# -gt 0 ]; do
  case "$1" in
    --reset) RESET=1 ;;
    --save) SAVE=1 ;;
    --restore) RESTORE=1 ;;
    --sim) SIM="${2:-}"; shift ;;
    --sound) SOUND=1 ;;
    --clock-now) CLOCK=1 ;;
    --files) FILES="${2:-}"; shift ;;
  esac
  shift
done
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
# a previous engine of ours still holding the drives or the ports (the app was killed)
for pid in $(pgrep -f 'qemu-system-arm.*-name nokiaemu' 2>/dev/null); do
  echo "NOKIAEMU: stopping a left-over engine (pid $pid)"
  kill "$pid" 2>/dev/null
done
sleep 0.3

SAVED="$HOME_DIR/saved"
if [ -n "$SAVE" ]; then
  [ -f "$DRIVES/nvmemory.img" ] || fail "there is no phone state to save yet"
  echo "NOKIAEMU: saving the phone's drives"
  mkdir -p "$SAVED" && cp -f "$DRIVES"/nvmemory.img "$DRIVES"/nvmemory2.img "$SAVED"/ || fail "could not save the phone's drives (is the disk full?)"
fi
if [ -n "$RESTORE" ]; then
  [ -f "$SAVED/nvmemory.img" ] || fail "no saved phone state was found. Use Save phone state first."
  echo "NOKIAEMU: going back to the saved drives"
  cp -f "$SAVED"/nvmemory.img "$SAVED"/nvmemory2.img "$DRIVES"/ || fail "could not copy the saved drives back"
fi
if [ -n "$RESET" ]; then
  echo "NOKIAEMU: factory reset, deleting the phone's drives"
  rm -f "$DRIVES"/nvmemory.img "$DRIVES"/nvmemory2.img "$DRIVES"/rtc-offset
fi
[ -n "$CLOCK" ] && rm -f "$DRIVES"/rtc-offset

# The session's settings that reach the engine at start (qembian "instance"): the SIM card.
cat > "$HOME_DIR/instance.toml" <<TOML
name = "nokiaemu"
model = "${DEVICE%%@*}"
firmware = "$( [ "$DEVICE" != "${DEVICE#*@}" ] && echo "${DEVICE#*@}" )"
TOML
if [ -n "$SIM" ]; then
  SPN="$(printf '%s' "$SIM" | tr -cd 'A-Za-z0-9 ._-' | cut -c1-16)"
  printf '\n[overrides.sim]\npresent = true\nspn = "%s"\n' "${SPN:-Nokia}" >> "$HOME_DIR/instance.toml"
fi
export SYBORG_INSTANCE="$HOME_DIR"
python3 tools/device.py qemu-args "$DEVICE" > /dev/null 2> "$HOME_DIR/args-error.txt" \
  || fail "the engine rejected the phone's settings: $(tail -1 "$HOME_DIR/args-error.txt")"

for kind in nvmem nvmem2; do
  img="$DRIVES/nvmemory.img"; [ "$kind" = nvmem2 ] && img="$DRIVES/nvmemory2.img"
  if [ ! -f "$img" ]; then
    echo "NOKIAEMU: creating drive $(basename "$img")"
    python3 tools/device.py drive-image --kind "$kind" --out "$img" "$DEVICE" < /dev/null \
      || fail "could not create the phone's drive $(basename "$img") (is mtools installed? re-run engine/setup.sh)"
  fi
done

# Files in and out of the phone's mass memory (a FAT image), while the phone is off.
phone_folder() {                 # where a loose file belongs on the phone, by its type
  case "$(printf '%s' "${1##*.}" | tr 'A-Z' 'a-z')" in
    jpg|jpeg|png|gif|bmp|svg) echo Images ;;
    mp3|aac|m4a|wma|wav|amr|mid|midi|rng|awb) echo Sounds/Digital ;;
    mp4|3gp|3g2|rm|flv|avi) echo Videos ;;
    *) echo Others ;;
  esac
}
exchange_files() {
  local img="$DRIVES/nvmemory2.img" in="$FILES/to-phone" sent="$FILES/sent" out="$FILES/from-phone" n=0 f rel dest dir part
  command -v mcopy > /dev/null || { echo "NOKIAEMU: mtools is not installed, files were not exchanged"; return; }
  mkdir -p "$in" "$out" || { echo "NOKIAEMU: cannot use the files folder $FILES"; return; }
  export MTOOLS_SKIP_CHECK=1
  while IFS= read -r -d '' f; do
    rel="${f#"$in"/}"
    case "$rel" in */*) dest="$rel" ;; *) dest="$(phone_folder "$rel")/$rel" ;; esac
    dir=""
    IFS=/ read -r -a parts <<< "$(dirname "$dest")"
    for part in "${parts[@]}"; do
      dir="$dir/$part"; mmd -i "$img" -D s "::$dir" > /dev/null 2>&1
    done
    if mcopy -i "$img" -o -m "$f" "::/$dest" 2> /dev/null; then
      mkdir -p "$sent/$(dirname "$rel")" && mv -f "$f" "$sent/$rel"; n=$((n + 1))
    else
      echo "NOKIAEMU: could not copy $rel to the phone (name not allowed there, or the phone's memory is full)"
    fi
  done < <(find "$in" -type f -print0 2> /dev/null)
  find "$in" -mindepth 1 -type d -empty -delete 2> /dev/null
  [ "$n" -gt 0 ] && echo "NOKIAEMU: $n file(s) copied to the phone's memory (E:)"
  for dir in $(mdir -i "$img" -b :: 2> /dev/null | tr -d '\r' | sed -n 's#^::/\([^/]*\)/$#\1#p'); do
    case "$(printf '%s' "$dir" | tr 'A-Z' 'a-z')" in private|sys|system|resource|cities) continue ;; esac
    mcopy -i "$img" -s -n -m "::/$dir" "$out/" > /dev/null 2>&1
  done
}
[ -n "$FILES" ] && [ -f "$DRIVES/nvmemory2.img" ] && exchange_files

AUDIO=none
if [ -n "$SOUND" ]; then
  if [ -S /mnt/wslg/PulseServer ]; then
    AUDIO=pa,server=unix:/mnt/wslg/PulseServer
    # the container mounts XDG_RUNTIME_DIR; this socket of WSLg needs no login cookie
    export XDG_RUNTIME_DIR=/mnt/wslg PULSE_SERVER=unix:/mnt/wslg/PulseServer
  else
    echo "NOKIAEMU: no WSLg sound server found, starting without sound"
  fi
fi
echo "NOKIAEMU: starting $DEVICE (vnc :$VNC, qmp $QMP, audio $AUDIO, sim ${SIM:-none})"
exec scripts/run-modern.sh --name nokiaemu \
  --nvmem "$DRIVES/nvmemory.img" --nvmem2 "$DRIVES/nvmemory2.img" \
  --serial-log "$HOME_DIR/serial.log" --dtb "$ROMDIR/syborg-device.dtb" "$ROMDIR/hybrid.img" \
  -vnc "127.0.0.1:$VNC" -qmp "tcp:127.0.0.1:$QMP,server=on,wait=off" \
  -audiodev "$AUDIO,id=snd0" -machine audiodev=snd0 \
  -global syborg-gl.backend=off \
  -global "syborg-rtc.offset-file=$DRIVES/rtc-offset" < /dev/null
