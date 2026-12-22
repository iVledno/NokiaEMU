#!/usr/bin/env python3
"""Put the PC's live webcam picture into a running phone's camera.

    camlive.py DRIVE_IMAGE WIDTH HEIGHT        frames on standard input: WIDTH x HEIGHT, 4 bytes a pixel (B, G, R, x)
    camlive.py --device ID [--copy N] WIDTH HEIGHT      the same, for the phone the app started

The phone's camera (engine patch 0036) reads E:\\System\\Data\\n95cam\\live.raw several times a second and takes the
picture when the counter in it has moved; a photo comes from ls<width>.jpg. Both are made by campics.py before the
phone starts. A running phone has its drive open, so nothing can be copied to it: this program finds where the
files lie inside the drive image and writes the new picture straight into those places. Before every write it
looks the files up again; when one is gone or has moved (the memory was formatted, say) it stops.
"""
import os
import struct
import sys
import threading
import time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).resolve().parent))
from PIL import Image

import campics

FOLDER = ["SYSTEM", "DATA", "N95CAM"]
STILL_EVERY = 1.5           # seconds between new photos
VIEW_EVERY = 0.03           # seconds between viewfinder pictures at least (it waits for the next one, not a fixed time)


class Fat:
    """Just enough of FAT16/FAT32 to find a file's places in a drive image (short 8.3 names only)."""

    def __init__(self, fd):
        self.fd = fd
        b = os.pread(fd, 512, 0)
        if b[510:512] != b"\x55\xaa":
            raise ValueError("the drive is not formatted")
        self.bps, self.spc, reserved, nfats, self.rootents, tot16 = struct.unpack_from("<HBHBHH", b, 11)
        spf16, = struct.unpack_from("<H", b, 22)
        tot32, = struct.unpack_from("<I", b, 32)
        if self.bps not in (512, 1024, 2048, 4096) or self.spc == 0 or nfats == 0:
            raise ValueError("the drive is not a FAT drive")
        spf = spf16 or struct.unpack_from("<I", b, 36)[0]
        total = tot16 or tot32
        self.fat_at = reserved * self.bps
        rootsecs = (self.rootents * 32 + self.bps - 1) // self.bps
        self.root_at = (reserved + nfats * spf) * self.bps
        self.data_at = self.root_at + rootsecs * self.bps
        clusters = (total - reserved - nfats * spf - rootsecs) // self.spc
        if clusters < 4085:
            raise ValueError("FAT12 drives are not handled")
        self.fat32 = clusters >= 65525
        self.rootclus = struct.unpack_from("<I", b, 44)[0] if self.fat32 else 0
        self.csize = self.bps * self.spc

    def _next(self, c):
        if self.fat32:
            v = struct.unpack("<I", os.pread(self.fd, 4, self.fat_at + c * 4))[0] & 0x0FFFFFFF
            return None if v >= 0x0FFFFFF8 or v < 2 else v
        v = struct.unpack("<H", os.pread(self.fd, 2, self.fat_at + c * 2))[0]
        return None if v >= 0xFFF8 or v < 2 else v

    def chain(self, first, limit=1 << 20):
        out, c = [], first
        while c is not None and len(out) < limit:
            out.append(c)
            c = self._next(c)
        return out

    def _dir(self, first):
        if first == 0 and not self.fat32:
            return os.pread(self.fd, self.rootents * 32, self.root_at)
        return b"".join(os.pread(self.fd, self.csize, self.data_at + (c - 2) * self.csize)
                        for c in self.chain(first or self.rootclus, 4096))

    def _find(self, first, name):
        base, _, ext = name.upper().partition(".")
        want = base.ljust(8).encode("ascii") + ext.ljust(3).encode("ascii")
        d = self._dir(first)
        for i in range(0, len(d) - 31, 32):
            e = d[i:i + 32]
            if e[0] == 0:
                break
            if e[0] == 0xE5 or e[11] & 0x0F == 0x0F or e[11] & 0x08:
                continue
            if e[:11] == want:
                hi, lo, size = struct.unpack_from("<H", e, 20)[0], struct.unpack_from("<H", e, 26)[0], struct.unpack_from("<I", e, 28)[0]
                return ((hi << 16) if self.fat32 else 0) | lo, size, bool(e[11] & 0x10)
        return None

    def extents(self, folders, name):
        """(first cluster, size, [(offset in the image, length), ...]) of a file, or None."""
        c = 0
        for f in folders:
            e = self._find(c, f)
            if not e or not e[2]:
                return None
            c = e[0]
        e = self._find(c, name)
        if not e or e[2] or e[0] < 2:
            return None
        first, size = e[0], e[1]
        out, left = [], size
        for cl in self.chain(first, (size + self.csize - 1) // self.csize):
            n = min(left, self.csize)
            at = self.data_at + (cl - 2) * self.csize
            if out and out[-1][0] + out[-1][1] == at:
                out[-1] = (out[-1][0], out[-1][1] + n)
            else:
                out.append((at, n))
            left -= n
        return (first, size, out) if left == 0 else None


def put(fd, extents, pos, data):
    """write DATA at POS of the file that lies at EXTENTS"""
    at = 0
    for off, n in extents:
        if pos < at + n and data:
            k = min(len(data), at + n - pos)
            os.pwrite(fd, data[:k], off + (pos - at))
            data, pos = data[k:], pos + k
        at += n


def drive_of(device, copy):
    home = Path(os.environ.get("NOKIAEMU_ENGINE", str(Path.home() / "qembian"))) / "build" / "nokiaemu" / device
    if copy and copy > 1:
        home = home.with_name(home.name + f"-copy{copy}")
    return home / "drives" / "nvmemory2.img"


def main():
    a = sys.argv[1:]
    if a and a[0] == "--device":
        copy = 1
        device = a[1]
        a = a[2:]
        if a and a[0] == "--copy":
            copy = int(a[1])
            a = a[2:]
        img = drive_of(device, copy)
    elif a:
        img, a = Path(a[0]), a[1:]
    if len(a) != 2:
        sys.exit(__doc__)
    w, h = int(a[0]), int(a[1])
    try:
        fd = os.open(img, os.O_RDWR)
    except OSError as e:
        sys.exit(f"camlive: the phone's memory could not be opened ({e.strerror}). Is the phone on?")
    try:
        fat = Fat(fd)
    except ValueError as e:
        sys.exit(f"camlive: {e}")
    names = ["live.raw"] + [f"ls{s[0]}.jpg" for s in campics.BIG_SIZES + campics.SIZES]

    def lookup():
        found = {}
        for n in names:
            e = fat.extents(FOLDER, n)
            if e:
                found[n] = e
        return found

    files = lookup()
    if "live.raw" not in files or files["live.raw"][1] != campics.LIVE_HEADER + campics.LIVE[0] * campics.LIVE[1] * 4:
        sys.exit("camlive: this phone has no place for a live picture yet. Switch the phone off and on once.")
    print(f"camlive: live picture into {img} ({len(files) - 1} photo sizes)", flush=True)
    counter = struct.unpack("<I", os.pread(fd, 4, files["live.raw"][2][0][0] + 12))[0]
    frame_bytes = w * h * 4
    stdin = sys.stdin.buffer
    # Three jobs, so that a slow one never holds the picture back: one takes every picture the source sends and
    # keeps only the newest, one puts the newest into the viewfinder's file, one makes the photos from it.
    state = {"frame": None, "serial": 0, "ended": False, "files": files, "moved": False}
    lock = threading.Lock()
    arrived = threading.Event()

    def reader():
        while True:
            buf = stdin.read(frame_bytes)
            if len(buf) < frame_bytes:
                break
            with lock:
                state["frame"] = buf
                state["serial"] += 1
            arrived.set()
        state["ended"] = True
        arrived.set()

    def stills():
        seen = 0
        while not state["ended"] and not state["moved"]:
            with lock:
                buf, serial, now_files = state["frame"], state["serial"], state["files"]
            if buf is None or serial == seen:
                time.sleep(0.1)
                continue
            seen = serial
            started = time.monotonic()
            full = Image.frombuffer("RGB", (w, h), buf, "raw", "BGRX", 0, 1)
            for size in campics.BIG_SIZES + campics.SIZES:      # (the big ones: phones that have them)
                e = now_files.get(f"ls{size[0]}.jpg")
                if not e or state["moved"]:
                    continue
                room = e[1] - 4
                for quality in (85, 70, 50, 30):
                    jpg = campics.camera_jpeg(full, size, quality, Image.BILINEAR)
                    if len(jpg) <= room:
                        break
                else:
                    continue
                put(fd, e[2], e[1] - 4, struct.pack("<I", 0))          # no photo while it is being written
                put(fd, e[2], 0, jpg)
                put(fd, e[2], e[1] - 4, struct.pack("<I", len(jpg)))
            time.sleep(max(0.1, STILL_EVERY - (time.monotonic() - started)))

    threading.Thread(target=reader, daemon=True).start()
    threading.Thread(target=stills, daemon=True).start()
    last_check = 0.0
    frames = seen = 0
    alpha = Image.new("L", campics.LIVE, 255)
    wrote = 0.0
    while not state["ended"]:
        # as soon as the next picture is here, but not faster than the phone can take them
        arrived.wait(0.5)
        arrived.clear()
        pause = VIEW_EVERY - (time.monotonic() - wrote)
        if pause > 0:
            time.sleep(pause)
        with lock:
            buf, serial = state["frame"], state["serial"]
        if buf is None or serial == seen:
            continue
        seen = serial
        now = time.monotonic()
        if now - last_check >= 1.0:                    # still where they were?
            again = lookup()
            if {n: e[:2] for n, e in again.items()} != {n: e[:2] for n, e in files.items()}:
                state["moved"] = True
                sys.exit("camlive: the live picture's files on the phone's memory have changed; stopped.")
            files, last_check = again, now
            state["files"] = again
        full = Image.frombuffer("RGB", (w, h), buf, "raw", "BGRX", 0, 1)
        small = full if (w, h) == campics.LIVE else full.resize(campics.LIVE, Image.BILINEAR)
        r, g, b = small.split()
        pixels = Image.merge("RGBX", (b, g, r, alpha)).tobytes()
        ext = files["live.raw"][2]
        put(fd, ext, campics.LIVE_HEADER, pixels)
        counter = (counter + 1) & 0xFFFFFFFF or 1
        put(fd, ext, 0, b"NCAL" + struct.pack("<III", campics.LIVE[0], campics.LIVE[1], counter))
        wrote = time.monotonic()
        frames += 1
        if frames == 1:
            print("camlive: the first picture is in the phone", flush=True)
    print(f"camlive: the picture source ended after {frames} pictures", flush=True)


if __name__ == "__main__":
    main()
