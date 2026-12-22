#!/usr/bin/env bash
# nokiaemu engine launcher. Runs inside WSL (the Windows app copies it there and starts it).
#   launch.sh DEVICE_ID VNC_DISPLAY QMP_PORT [--reset|--save|--restore] [--sim OPERATOR] [--sound] [--clock-now] [--files DIR] [--gps LAT,LON] [--bt-name NAME]
# Starts qembian's QEMU headless with the phone's screen on VNC display VNC_DISPLAY (TCP 5900+N)
# and QMP on TCP QMP_PORT, both on loopback. The phone's drives are kept between runs in
# <engine>/build/nokiaemu/<DEVICE_ID>/drives/; --reset deletes them first (factory reset).
# --save first copies the drives to <...>/saved/ (a state to go back to), --restore copies them back.
# --sim puts a virtual SIM card in (the phone registers on a network called OPERATOR), --sound plays
# the phone's audio through WSLg, --clock-now forgets the date set in the phone (it follows the PC).
# --files DIR exchanges files with the phone's mass memory (E:) before it starts, in place of the USB cable:
# what lies in DIR/to-phone is copied onto E: and moved to DIR/sent, and the phone's own folders on E: are
# copied out to DIR/from-phone. The newest picture in DIR/camera is what the phone's camera sees (campics.py
# beside this script turns it into the viewfinder picture and the photos); with none, a drawn landscape.
# --gps LAT,LON is where the phone's GPS receiver says it is (decimal degrees); without it the receiver
# sees no satellites and the phone keeps searching.
# Bluetooth: the phone's radio is a scripted one (the engine's hostbridged, started here and stopped with the
# engine). One device is in range, a computer called NAME (default "My PC"): a search finds it and it pairs with
# any passcode. It takes files: what the phone sends it ("Send - Via Bluetooth") is written to DIR/bluetooth at
# once (without --files: to <...>/bluetooth-received). A file put in DIR/bluetooth-send is sent to the phone while
# Bluetooth is on there (the phone asks whether to receive it) and then moved to DIR/bluetooth-send/sent.
# Errors the app shows to the user are printed as "NOKIAEMU-ERROR: <text>".
set -uo pipefail
DEVICE="${1:?device id}"; VNC="${2:?vnc display}"; QMP="${3:?qmp port}"; shift 3
RESET=""; SAVE=""; RESTORE=""; SIM=""; SOUND=""; CLOCK=""; FILES=""; GPS=""; BTNAME="My PC"; COPY=""
while [ $# -gt 0 ]; do
  case "$1" in
    --reset) RESET=1 ;;
    --save) SAVE=1 ;;
    --restore) RESTORE=1 ;;
    --sim) SIM="${2:-}"; shift ;;
    --sound) SOUND=1 ;;
    --clock-now) CLOCK=1 ;;
    --files) FILES="${2:-}"; shift ;;
    --gps) GPS="${2:-}"; shift ;;
    --bt-name) BTNAME="${2:-}"; shift ;;
    --copy) COPY="${2:-}"; shift ;;
  esac
  shift
done
ENGINE="${NOKIAEMU_ENGINE:-$HOME/qembian}"
fail() { echo "NOKIAEMU-ERROR: $*"; exit 3; }

[ -x "$ENGINE/scripts/run-modern.sh" ] || fail "the engine is not installed in WSL ($ENGINE is missing). Run engine/setup.sh first (see README)."
cd "$ENGINE" || fail "cannot enter $ENGINE"
export SYBORG_DEVICE="$DEVICE"
# WSL's own disk is one growing file on the Windows drive. When that drive is full, Linux puts the disk in read-only
# mode at the next write and every phone stops, though "df /" still shows plenty of room: say it before that happens.
# Windows knows which drive that is (C:, or where "wsl --manage ... --move" put it); without an answer it is taken to be C:.
WSL_DRIVE="$(timeout 5 /mnt/c/Windows/System32/reg.exe query 'HKCU\Software\Microsoft\Windows\CurrentVersion\Lxss' /s < /dev/null 2>/dev/null | tr -d '\r' | awk -v d="${WSL_DISTRO_NAME:-Ubuntu}" '
  /^HKEY/ { b = ""; n = "" }
  $1 == "BasePath" { b = $0; sub(/.*REG_SZ +/, "", b); if (match(b, /[A-Za-z]:/)) b = tolower(substr(b, RSTART, 1)); else b = "" }
  $1 == "DistributionName" { n = $0; sub(/.*REG_SZ +/, "", n) }
  b != "" && n == d { print b; exit }')"
case "$WSL_DRIVE" in [a-z]) ;; *) WSL_DRIVE=c ;; esac
FREE_MB="$(df -Pm "/mnt/$WSL_DRIVE" 2>/dev/null | awk 'NR==2{print $4}')"
case "$FREE_MB" in
  ''|*[!0-9]*) ;;
  *) [ "$FREE_MB" -ge "${NOKIAEMU_MIN_FREE_MB:-300}" ] || fail "Windows drive ${WSL_DRIVE^^}: is almost full ($FREE_MB MB free). The phones' memory is kept on it and they stop when it runs out. Free some space, then restart the phone." ;;
esac

ROMDIR="$(python3 tools/device.py paths "$DEVICE" 2>/dev/null | awk '$1=="rom_dir"{print $2}')"
[ -n "$ROMDIR" ] && [ -f "$ROMDIR/hybrid.img" ] || fail "no built phone image for $DEVICE. Run engine/setup.sh with your firmware folder (see README)."
[ -f "$ROMDIR/syborg-device.dtb" ] || fail "the phone image for $DEVICE is incomplete (no device tree). Re-run engine/setup.sh."

HOME_DIR="$ENGINE/build/nokiaemu/$DEVICE"   # inside the engine tree: the QEMU container only sees that
# a further copy of the same phone (--copy 2..9) keeps its own memory, card and settings beside the first one's
case "$COPY" in [2-9]) HOME_DIR="$HOME_DIR-copy$COPY" ;; esac
DRIVES="$HOME_DIR/drives"
mkdir -p "$DRIVES" || fail "cannot create $DRIVES"
# a previous engine of ours still holding this phone's drives or ports (the app was killed). Other phones' engines
# stay: several phones can be on at once, each with its own drives and ports.
for pid in $(pgrep -f 'qemu-system-arm.*-name nokiaemu' 2>/dev/null); do
  grep -qaF -e "$DRIVES/nvmemory.img" /proc/"$pid"/cmdline 2>/dev/null || continue
  echo "NOKIAEMU: stopping a left-over engine (pid $pid)"
  kill "$pid" 2>/dev/null
done
pkill -f "hostbridged.py --socket $HOME_DIR/bt.sock" 2>/dev/null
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
  rm -f "$DRIVES"/home-city-set
fi
if [ -n "$RESET" ]; then
  echo "NOKIAEMU: factory reset, deleting the phone's drives"
  rm -f "$DRIVES"/nvmemory.img "$DRIVES"/nvmemory2.img "$DRIVES"/rtc-offset "$DRIVES"/home-city-set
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

# An empty memory card as the phone itself would format it. (Left blank, the phone does that at its first start, too late
# for the camera's pictures and the GPS position, which are put on the card before: no photo could be taken until the second.)
format_card() {      # image-file
  local rc="$HOME_DIR/mtoolsrc" at
  command -v mformat > /dev/null || return 1
  printf 'drive n: file="%s"\nmtools_skip_check=1\n' "$1" > "$rc"
  MTOOLSRC="$rc" mformat -F -c 8 n: < /dev/null || return 1
  for at in 71 3143; do printf '           ' | dd of="$1" bs=1 seek="$at" conv=notrunc 2> /dev/null; done   # no "NO NAME" label (boot sector and its copy)
}

for kind in nvmem nvmem2; do
  img="$DRIVES/nvmemory.img"; [ "$kind" = nvmem2 ] && img="$DRIVES/nvmemory2.img"
  if [ ! -f "$img" ]; then
    echo "NOKIAEMU: creating drive $(basename "$img")"
    python3 tools/device.py drive-image --kind "$kind" --out "$img" "$DEVICE" < /dev/null \
      || fail "could not create the phone's drive $(basename "$img") (is mtools installed? re-run engine/setup.sh)"
    [ "$kind" = nvmem2 ] && ! mdir -i "$img" :: > /dev/null 2>&1 < /dev/null && [ "$(stat -c %s "$img")" -gt 536870912 ] && format_card "$img"
  fi
done

# A memory card smaller than the model now asks for is moved into one of the model's size, with everything on it.
# (The 5800's own "install to which memory" list crashes while a drive has 1000 to 1023 MB free, because its
# firmware writes that figure into five characters. An empty 1 GB card is always in that range.)
grow_card() {
  local img="$DRIVES/nvmemory2.img" toml="$ENGINE/models/${DEVICE%%@*}/model.toml" want have new rc old_n new_n
  want="$(awk '/^\[\[board.drives\]\]/{k=0} /^kind = "nvmem2"/{k=1} k&&/^size = /{gsub(/"/,"",$3); print $3}' "$toml" 2> /dev/null | head -1)"
  want="$(numfmt --from=iec "${want:-0}" 2> /dev/null || echo 0)"; have="$(stat -c %s "$img")"
  [ "$want" -gt "$have" ] || return 0
  command -v mformat > /dev/null && command -v mcopy > /dev/null || return 0
  mdir -i "$img" :: > /dev/null 2>&1 || return 0      # never formatted by the phone: nothing to move
  new="$img.new"; rc="$HOME_DIR/mtoolsrc"; rm -f "$new"
  truncate -s "$want" "$new" && format_card "$new" || { rm -f "$new"; return 0; }
  printf 'drive o: file="%s"\ndrive n: file="%s"\nmtools_skip_check=1\n' "$img" "$new" > "$rc"
  old_n="$(MTOOLSRC="$rc" mdir -/ -a -b o: 2> /dev/null | wc -l)"
  [ "$old_n" -gt 0 ] && MTOOLSRC="$rc" mcopy -s -p -m -Q -n "o:/*" n:/ > /dev/null 2>&1
  new_n="$(MTOOLSRC="$rc" mdir -/ -a -b n: 2> /dev/null | wc -l)"
  if [ "$new_n" -ge "$old_n" ]; then
    mv -f "$new" "$img" && echo "NOKIAEMU: the memory card is now $((want >> 20)) MB (was $((have >> 20)) MB), $new_n files and folders moved"
  else
    rm -f "$new"; echo "NOKIAEMU: the memory card could not be enlarged ($new_n of $old_n entries copied); it stays as it was"
  fi
}
[ -f "$DRIVES/nvmemory2.img" ] && grow_card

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

# What the camera sees: E:\System\Data\n95cam, made again only when the picture changes or the phone was reset.
camera_pictures() {
  local img="$DRIVES/nvmemory2.img" tool work="$HOME_DIR/camera" pic="" front="" stamp
  newest() { find "$1" -maxdepth 1 -type f \( -iname '*.jpg' -o -iname '*.jpeg' -o -iname '*.png' -o -iname '*.bmp' -o -iname '*.gif' -o -iname '*.webp' \) -printf '%T@ %p\n' 2> /dev/null | sort -rn | head -1 | cut -d' ' -f2-; }
  tool="$(dirname "$(readlink -f "$0")")/campics.py"
  [ -f "$tool" ] && command -v mcopy > /dev/null || return 0
  python3 -c "import PIL" 2> /dev/null || { echo "NOKIAEMU: the camera has no picture (python3-pil is missing, re-run engine/setup.sh)"; return 0; }
  if [ -n "$FILES" ] && mkdir -p "$FILES/camera" 2> /dev/null; then
    pic="$(newest "$FILES/camera")"
  fi
  # the front (secondary) camera's own picture; without one it shows the main picture
  [ -n "$FILES" ] && mkdir -p "$FILES/camera-front" 2> /dev/null && front="$(newest "$FILES/camera-front")"
  stamp="${pic:-drawn} $( [ -n "$pic" ] && stat -c '%Y %s' "$pic" 2> /dev/null) front ${front:-same} $( [ -n "$front" ] && stat -c '%Y %s' "$front" 2> /dev/null) $(stat -c %Y "$tool")"
  export MTOOLS_SKIP_CHECK=1
  if [ "$(cat "$work/stamp" 2> /dev/null)" = "$stamp" ] && mdir -i "$img" ::/System/Data/n95cam/view.raw > /dev/null 2>&1; then return 0; fi
  rm -rf "$work"
  python3 "$tool" "$work" "$pic" "$front" > /dev/null || { echo "NOKIAEMU: the camera's picture could not be made"; return 0; }
  mmd -i "$img" -D s ::/System ::/System/Data ::/System/Data/n95cam > /dev/null 2>&1
  mdel -i "$img" '::/System/Data/n95cam/front-*' > /dev/null 2>&1 < /dev/null
  if mcopy -i "$img" -o "$work"/*.raw "$work"/*.jpg ::/System/Data/n95cam/ 2> /dev/null; then
    echo "$stamp" > "$work/stamp"
    [ -n "$pic" ] && echo "NOKIAEMU: the camera now sees $(basename "$pic")" || echo "NOKIAEMU: the camera now sees the drawn landscape"
  else
    echo "NOKIAEMU: the camera's picture could not be copied to the phone (is its memory full?)"
  fi
}
# what this phone model has in the engine: the camera and GPS of the N95 image, the Bluetooth/WLAN radio's other end
MODELDIR="$ENGINE/models/${DEVICE%%@*}"
HAS_CAMERA=""; [ -f "$MODELDIR/camera-patches.txt" ] && HAS_CAMERA=1
case "$DEVICE" in nokia-n86-*) export NOKIAEMU_CAM_8MP=1 ;; esac    # its Camera takes 3264x2448 photos (campics.py)
# (a model that extends another one, as the N73 RM-133 does the RM-132, has that one's drivers too)
BASEMODEL=$(sed -n 's/^extends = "\([^"]*\)".*/\1/p' "$MODELDIR/model.toml" 2> /dev/null | head -1)
HAS_RADIO=""; cat "$MODELDIR/model.toml" ${BASEMODEL:+"$ENGINE/models/$BASEMODEL/model.toml"} 2> /dev/null | grep -q '^name = "hostbridge"' && HAS_RADIO=1
[ -n "$HAS_CAMERA" ] && [ -f "$DRIVES/nvmemory2.img" ] && camera_pictures

# Where the GPS receiver is: E:\System\Data\n95gps\position.bin, read by the positioner in the phone image
# ("NGPS", latitude and longitude as doubles, then altitude, accuracy, speed and heading as floats).
gps_position() {
  local img="$DRIVES/nvmemory2.img" work="$HOME_DIR/gps"
  command -v mcopy > /dev/null || return 0
  export MTOOLS_SKIP_CHECK=1
  if [ -z "$GPS" ]; then
    mdel -i "$img" ::/System/Data/n95gps/position.bin > /dev/null 2>&1
    return 0
  fi
  mkdir -p "$work"
  python3 - "$GPS" "$work/position.bin" <<'PY' || { echo "NOKIAEMU: the GPS position $GPS was not understood (use LAT,LON)"; return 0; }
import struct, sys
lat, lon = (float(x) for x in sys.argv[1].split(","))
assert -90 <= lat <= 90 and -180 <= lon <= 180
open(sys.argv[2], "wb").write(struct.pack("<4sddffff", b"NGPS", lat, lon, 20.0, 6.0, 0.0, 0.0))
PY
  mmd -i "$img" -D s ::/System ::/System/Data ::/System/Data/n95gps > /dev/null 2>&1
  mcopy -i "$img" -o "$work/position.bin" ::/System/Data/n95gps/ 2> /dev/null \
    && echo "NOKIAEMU: the GPS receiver is at $GPS" || echo "NOKIAEMU: the GPS position could not be copied to the phone (is its memory full?)"
}
[ -n "$HAS_CAMERA" ] && [ -f "$DRIVES/nvmemory2.img" ] && gps_position

# The FM stations the Radio application finds: E:\System\Data\n95fm\stations.txt, read by the tuner in the phone
# image (one frequency in kHz a line). They come from radio-stations.txt of the files folder ("91.3 a name" lines,
# MHz); without that file the tuner uses its built-in list.
radio_stations() {
  local img="$DRIVES/nvmemory2.img" work="$HOME_DIR/radio" list="$FILES/radio-stations.txt"
  command -v mcopy > /dev/null || return 0
  export MTOOLS_SKIP_CHECK=1
  if [ -z "$FILES" ] || [ ! -f "$list" ]; then
    mdel -i "$img" ::/System/Data/n95fm/stations.txt > /dev/null 2>&1
    return 0
  fi
  mkdir -p "$work"
  python3 - "$list" "$work/stations.txt" <<'PY' || return 0
import re, sys
out = set()
for line in open(sys.argv[1], encoding="utf-8", errors="replace"):
    m = re.match(r"\s*(\d{2,3})(?:[.,](\d{1,2}))?(?![\d.,])", line)
    if m:
        frac = m.group(2) or "0"
        khz = int(m.group(1)) * 1000 + int(frac) * (100 if len(frac) == 1 else 10)
        if 76000 <= khz <= 108000:
            out.add(khz)
open(sys.argv[2], "w", newline="\n").write("".join("%d\n" % k for k in sorted(out)[:32]))
print("NOKIAEMU: the radio finds %d stations" % len(out))
PY
  mmd -i "$img" -D s ::/System ::/System/Data ::/System/Data/n95fm > /dev/null 2>&1
  mcopy -i "$img" -o "$work/stations.txt" ::/System/Data/n95fm/ 2> /dev/null \
    || echo "NOKIAEMU: the radio stations could not be copied to the phone (is its memory full?)"
}
grep -qs 'N95Fm_NewL\|H-n95-fm' "$MODELDIR/camera-patches.txt" "$MODELDIR/model.toml" && [ -f "$DRIVES/nvmemory2.img" ] && radio_stations

# WLAN: the phone's feature list on C: says whether it has WLAN. Drives made before the engine had a WLAN driver
# say no; the engine's copy of the file says yes.
wlan_feature() {
  local img="$DRIVES/nvmemory.img" file="$ENGINE/models/${DEVICE%%@*}/runtimefeatures.txt"
  [ -f "$file" ] && command -v mcopy > /dev/null || return 0
  export MTOOLS_SKIP_CHECK=1
  mmd -i "$img" -D s ::/Private ::/Private/10205054 > /dev/null 2>&1
  mcopy -i "$img" -o "$file" ::/Private/10205054/runtimefeatures.txt 2> /dev/null \
    || echo "NOKIAEMU: the WLAN setting could not be written to the phone's memory"
}
[ -f "$DRIVES/nvmemory.img" ] && wlan_feature

# The video player notes on C: what each of its parts can do, once and for all. A phone that tried a clip before the engine
# could show video has the note "the video part can do nothing" (an empty format list) and would go on saying "Unable to
# play media clip"; such notes are removed, the player writes them anew.
player_cache() {
  local img="$DRIVES/nvmemory.img" f
  command -v mtype > /dev/null || return 0
  export MTOOLS_SKIP_CHECK=1
  for f in MdfPluginArchive.txt plugin_archive.txt hxthumbnail_archive.txt; do
    if mtype -i "$img" "::/Data/$f" 2> /dev/null < /dev/null | grep -aq 'mdfvidrender\.dll;RendererMime;S;'; then
      mdel -i "$img" "::/Data/$f" > /dev/null 2>&1 < /dev/null && echo "NOKIAEMU: the video player looks at its parts again ($f)"
    fi
  done
  return 0
}
[ -f "$DRIVES/nvmemory.img" ] && player_cache

# The home city: the phone's clock runs on universal time and shows it in its home city's zone. The first-start question
# offers the alphabet's first city (Kabul, 4.5 h ahead), and a phone never asked stays in London, so the time shown was hours
# off the PC's. The zone is kept in C:\Private\10202BE9\persists\1020383e.cre (key 2 of the time zone server's settings, a
# number of Nokia's own); here it gets the PC's zone: with --clock-now always, else once, while it is still one of those two.
# After that the city chosen in the phone stays. A zone without a city of the phone's list, or whose summer time has changed
# since the phone was made, is replaced by a city that shows the same time. The first start also leaves the date on the
# phone's own 1 January (2009 on the N79) when its questions are just confirmed: such a clock follows the PC from then on,
# and so does one set by hand to the PC's time under the wrong city.
home_city() {
  local img="$DRIVES/nvmemory.img" work="$HOME_DIR/homecity" at="::/Private/10202BE9/persists/1020383e.cre" said
  command -v mcopy > /dev/null || return 0
  export MTOOLS_SKIP_CHECK=1
  [ -n "$CLOCK" ] || [ ! -f "$DRIVES/home-city-set" ] || return 0
  mkdir -p "$work"; rm -f "$work/zone.cre"
  mcopy -n -o -i "$img" "$at" "$work/zone.cre" 2> /dev/null < /dev/null || return 0     # a new phone: after its first start
  said="$(python3 - "$work/zone.cre" "$(readlink -f /etc/localtime)" "${CLOCK:-0}" <<'PY'
import re, struct, sys
from datetime import datetime, timezone
from zoneinfo import ZoneInfo
CITIES = """64=Africa/Algiers 104=Africa/Bissau 136=Africa/Cairo 144=Africa/Casablanca 224=Africa/Harare 232=Africa/Johannesburg
264=Africa/Kinshasa 272=Africa/Lagos 304=Africa/Lubumbashi 320=Africa/Malabo 352=Africa/Mogadishu 360=Africa/Monrovia
368=Africa/Nairobi 432=Africa/Tripoli 440=Africa/Tunis 448=Africa/Windhoek 456=America/Adak
496=America/Argentina/Buenos_Aires 592=America/Asuncion 640=America/Bogota 648=America/Boise 664=America/Campo_Grande
680=America/Caracas 688=America/Cayenne 696=America/Cayman 704=America/Chicago 712=America/Chihuahua
720=America/Costa_Rica 760=America/Dawson_Creek 768=America/Denver 776=America/Detroit 784=America/Dominica
792=America/Edmonton 808=America/El_Salvador 832=America/Godthab 840=America/Goose_Bay 872=America/Guatemala
880=America/Guayaquil 888=America/Guyana 896=America/Halifax 904=America/Havana 944=America/Indiana/Indianapolis
968=America/Jamaica 976=America/Juneau 992=America/La_Paz 1000=America/Lima 1008=America/Los_Angeles
1032=America/Managua 1040=America/Manaus 1080=America/Mexico_City 1104=America/Montevideo 1128=America/Nassau
1136=America/New_York 1160=America/Noronha 1176=America/Panama 1208=America/Port_of_Spain 1224=America/Puerto_Rico
1248=America/Recife 1256=America/Regina 1264=America/Rio_Branco 1272=America/Santiago 1280=America/Santo_Domingo
1288=America/Sao_Paulo 1304=America/St_Johns 1376=America/Tijuana 1384=America/Toronto 1400=America/Vancouver
1416=America/Winnipeg 1512=Asia/Aden 1520=Asia/Almaty 1528=Asia/Amman 1536=Asia/Anadyr 1568=Asia/Baghdad
1576=Asia/Bahrain 1584=Asia/Baku 1592=Asia/Bangkok 1624=Asia/Calcutta 1648=Asia/Colombo 1664=Asia/Dhaka 1680=Asia/Dubai
1712=Asia/Hong_Kong 1728=Asia/Irkutsk 1736=Asia/Jakarta 1744=Asia/Jayapura 1752=Asia/Jerusalem 1760=Asia/Kabul
1776=Asia/Karachi 1792=Asia/Katmandu 1800=Asia/Krasnoyarsk 1808=Asia/Kuala_Lumpur 1824=Asia/Kuwait 1840=Asia/Magadan
1848=Asia/Makassar 1856=Asia/Manila 1864=Asia/Muscat 1872=Asia/Nicosia 1880=Asia/Novosibirsk 1928=Asia/Qatar
1944=Asia/Rangoon 1952=Asia/Riyadh 1984=Asia/Seoul 1992=Asia/Shanghai 2000=Asia/Singapore 2008=Asia/Taipei
2016=Asia/Tashkent 2024=Asia/Tbilisi 2032=Asia/Tehran 2048=Asia/Tokyo 2056=Asia/Ulaanbaatar 2080=Asia/Vladivostok
2088=Asia/Yakutsk 2096=Asia/Yekaterinburg 2104=Asia/Yerevan 2120=Atlantic/Bermuda 2128=Atlantic/Canary
2136=Atlantic/Cape_Verde 2160=Atlantic/Reykjavik 2184=Atlantic/Stanley 2192=Australia/Adelaide 2200=Australia/Brisbane
2216=Australia/Darwin 2224=Australia/Hobart 2240=Australia/Lord_Howe 2248=Australia/Melbourne 2256=Australia/Perth
2264=Australia/Sydney 2488=Europe/Amsterdam 2496=Europe/Andorra 2504=Europe/Athens 2520=Europe/Belgrade
2528=Europe/Berlin 2536=Europe/Brussels 2544=Europe/Bucharest 2552=Europe/Budapest 2560=Europe/Chisinau
2568=Europe/Copenhagen 2576=Europe/Dublin 2592=Europe/Helsinki 2600=Europe/Istanbul 2608=Europe/Kaliningrad
2616=Europe/Kiev 2624=Europe/Lisbon 2632=Europe/London 2640=Europe/Luxembourg 2648=Europe/Madrid 2656=Europe/Malta
2664=Europe/Minsk 2672=Europe/Monaco 2680=Europe/Moscow 2688=Europe/Oslo 2696=Europe/Paris 2704=Europe/Prague
2712=Europe/Riga 2720=Europe/Rome 2728=Europe/Samara 2744=Europe/Sofia 2752=Europe/Stockholm 2760=Europe/Tallinn
2784=Europe/Vaduz 2792=Europe/Vienna 2800=Europe/Vilnius 2808=Europe/Warsaw 2824=Europe/Zurich 2832=Indian/Antananarivo
2848=Indian/Christmas 2880=Indian/Mahe 2920=Pacific/Apia 2928=Pacific/Auckland 2936=Pacific/Chatham 2976=Pacific/Fiji
3008=Pacific/Guadalcanal 3016=Pacific/Guam 3024=Pacific/Honolulu 3104=Pacific/Norfolk 3152=Pacific/Port_Moresby
3192=Pacific/Tongatapu 3352=America/Atikokan 3360=America/Blanc-Sablon 3456=Atlantic/Faroe 3464=Australia/Eucla"""
path, pc, force = sys.argv[1], sys.argv[2].split("/zoneinfo/")[-1], sys.argv[3] == "1"
ids = {n: int(i) for i, n in (c.split("=") for c in CITIES.split())}
data = open(path, "rb").read()
m = re.search(rb"\x02\0\0\0.{4}\0(.{4})\0{4}$", data, re.S)
if not m:
    sys.exit(1)
now = struct.unpack("<I", m.group(1))[0]
if not force and now not in (0, ids["Asia/Kabul"], ids["Europe/London"]):
    sys.exit(2)                                     # chosen in the phone
def offsets(name, year):                            # through the year; the phone's rules are those of 2008
    z = ZoneInfo(name)
    return [datetime(year, mo, d, tzinfo=timezone.utc).astimezone(z).utcoffset() for mo in range(1, 13) for d in (2, 20)]
want = offsets(pc, datetime.now().year)
def score(name):
    wrong = sum(a != b for a, b in zip(want, offsets(name, 2008)))
    return (wrong if wrong > 1 else 0, name != pc, name.split("/")[0] != pc.split("/")[0])
best = min(ids, key=score)
data = bytearray(data)
data[m.start(1):m.end(1)] = struct.pack("<I", ids[best])
open(path, "wb").write(data)
if ids[best] != now:
    print(best)
PY
)"
  case $? in 0|2) ;; *) return 0 ;; esac                    # 2: a city chosen in the phone, left alone
  if [ -n "$said" ]; then
    mcopy -i "$img" -o "$work/zone.cre" "$at" 2> /dev/null < /dev/null || return 0
    echo "NOKIAEMU: the phone's home city now follows the PC's time zone ($said)"
  fi
  : > "$DRIVES/home-city-set"
  if [ -f "$DRIVES/rtc-offset" ] && python3 - "$DRIVES/rtc-offset" "$said" <<'PY'
import os, sys
from datetime import datetime, timezone
off = int(open(sys.argv[1]).read())
at = datetime.fromtimestamp(os.path.getmtime(sys.argv[1]) + off, timezone.utc)      # the phone's clock when it was set
first_start = at.year < 2012       # the date the phone proposes at its first start: 1 January, the N86 1 September 2009
sys.exit(0 if first_start or sys.argv[2] and abs(off) < 86400 else 1)
PY
  then rm -f "$DRIVES/rtc-offset"; echo "NOKIAEMU: the phone's clock now follows the PC"; fi
  return 0
}
[ -f "$DRIVES/nvmemory.img" ] && home_city

AUDIO=none
# the 3D chip (N95 8GB, N82): host = the engine draws for it, off = the phone draws in software (much slower)
GL="${NOKIAEMU_GL:-host}"; [ "$GL" = host ] || GL=off
if [ -n "$SOUND" ]; then
  if [ -S /mnt/wslg/PulseServer ]; then
    AUDIO=pa,server=unix:/mnt/wslg/PulseServer
    # the container mounts XDG_RUNTIME_DIR; this socket of WSLg needs no login cookie
    export XDG_RUNTIME_DIR=/mnt/wslg PULSE_SERVER=unix:/mnt/wslg/PulseServer
  else
    echo "NOKIAEMU: no WSLg sound server found, starting without sound"
  fi
fi
# The Bluetooth radio's other end. It goes when this engine goes (exec below keeps our process id).
BT=()
if [ -n "$HAS_RADIO" ] && [ -f tools/hostbridge/hostbridged.py ]; then
  rm -f "$HOME_DIR/bt.sock" "$HOME_DIR/bluetooth.log"
  BTNAME="$(printf %s "$BTNAME" | tr -d '=;\n' | cut -c1-40)"; [ -n "$BTNAME" ] || BTNAME="My PC"
  BTINBOX="$HOME_DIR/bluetooth-received"
  BTOUTBOX=""
  # The WLAN networks the phone finds: a list the user can edit. Their traffic leaves through this PC.
  WLANNETS="$HOME_DIR/wlan-networks.json"
  [ -n "$FILES" ] && mkdir -p "$FILES" 2> /dev/null && WLANNETS="$FILES/wlan-networks.json"
  [ -f "$WLANNETS" ] || cat > "$WLANNETS" <<'JSON'
{"aps": [
  {"ssid": "Nokia Emulator", "bssid": "02:51:3e:00:00:01", "channel": 6, "security": "open", "rcpi": 180},
  {"ssid": "Nokia Emulator WPA2", "bssid": "02:51:3e:00:00:02", "channel": 11, "security": "wpa2", "passphrase": "nokiaemu", "rcpi": 160}
]}
JSON
  rm -f "$HOME_DIR/wlan-qemu.sock" "$HOME_DIR/wlan-frames.sock"
  [ -n "$FILES" ] && mkdir -p "$FILES/bluetooth" 2> /dev/null && BTINBOX="$FILES/bluetooth"
  [ -n "$FILES" ] && mkdir -p "$FILES/bluetooth-send" 2> /dev/null && BTOUTBOX="$FILES/bluetooth-send"
  (
    HOSTBRIDGE_WLAN_WORLD="$WLANNETS" HOSTBRIDGE_BT_INBOX="$BTINBOX" HOSTBRIDGE_BT_OUTBOX="$BTOUTBOX" HOSTBRIDGE_BT_DEVICES="00:1a:7d:da:71:13=$BTNAME=104" python3 tools/hostbridge/hostbridged.py \
      --socket "$HOME_DIR/bt.sock" --mode fake --log "$HOME_DIR/bluetooth.log" < /dev/null > /dev/null 2>&1 &
    d=$!
    while kill -0 $$ 2>/dev/null && kill -0 $d 2>/dev/null; do sleep 2; done
    kill $d 2>/dev/null
  ) &
  BT=(-global "syborg-hostbridge.socket=$HOME_DIR/bt.sock"
      -netdev user,id=wlanslirp,net=10.0.3.0/24
      -netdev "dgram,id=wlandg,local.type=unix,local.path=$HOME_DIR/wlan-qemu.sock,remote.type=unix,remote.path=$HOME_DIR/wlan-frames.sock"
      -netdev hubport,id=wlanhp0,hubid=73,netdev=wlanslirp -netdev hubport,id=wlanhp1,hubid=73,netdev=wlandg)
  echo "NOKIAEMU: WLAN finds the networks listed in $WLANNETS"
  echo "NOKIAEMU: Bluetooth sees a computer called $BTNAME; files sent to it go to $BTINBOX"
fi
echo "NOKIAEMU: starting $DEVICE (vnc :$VNC, qmp $QMP, audio $AUDIO, sim ${SIM:-none})"
exec scripts/run-modern.sh --name nokiaemu \
  --nvmem "$DRIVES/nvmemory.img" --nvmem2 "$DRIVES/nvmemory2.img" \
  --serial-log "$HOME_DIR/serial.log" --dtb "$ROMDIR/syborg-device.dtb" "$ROMDIR/hybrid.img" \
  -vnc "127.0.0.1:$VNC" -qmp "tcp:127.0.0.1:$QMP,server=on,wait=off" \
  -audiodev "$AUDIO,id=snd0" -machine audiodev=snd0 \
  -global "syborg-gl.backend=$GL" "${BT[@]}" \
  -global "syborg-rtc.offset-file=$DRIVES/rtc-offset" < /dev/null
