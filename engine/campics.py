#!/usr/bin/env python3
"""Make the files the phone's camera "sees" from one picture on the PC.

    campics.py OUTDIR [PICTURE] [FRONT_PICTURE]

Writes into OUTDIR, for copying to E:\\System\\Data\\n95cam on the phone:
    view.raw              what the viewfinder shows ("NCAM", width, height, then XRGB8888 pixels)
    still-<w>x<h>.jpg     the photo the camera "takes" at each size it offers (Exif JPEG, as a real one)
Without PICTURE (or when it cannot be read) a drawn landscape is used.
With FRONT_PICTURE the front (secondary) camera gets its own front-view.raw and front-still-<w>x<h>.jpg;
without it the phone shows the main picture in the front camera too.
Also the places for the PC's live webcam picture, which camlive.py fills while the phone runs (a file cannot be
added to a drive the phone is using, so they are there from the start):
    live.raw              "NCAL", width, height, a counter, then XRGB8888 pixels
    ls<width>.jpg         the photo of each size; the JPEG, zeros, and in the last four bytes the JPEG's length
"""
import io
import os
import struct
import sys
import time
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageOps

SIZES = [(2592, 1944), (2048, 1536), (1600, 1200), (1024, 768), (640, 480), (320, 240)]
BIG_SIZES = [(3264, 2448)]              # only made when NOKIAEMU_CAM_8MP is set (launch.sh: the N86 8MP)
VIEW = (640, 480)
FRONT_SIZES = [(640, 480), (320, 240)]
LIVE = (320, 240)                       # the live picture: small, the phone reads it several times a second
LIVE_HEADER = 16


def live_still_room(size):
    """bytes kept for the live photo of this size (a webcam picture made larger compresses well)"""
    return size[0] * size[1] // 3 + 65536


def landscape(w=1296, h=972):
    """A calm drawn scene: sky, sun, two ranges of hills, a field and a tree."""
    img = Image.new("RGB", (w, h))
    d = ImageDraw.Draw(img)
    horizon = int(h * 0.62)
    for y in range(h):
        t = min(1.0, y / horizon)
        d.line([(0, y), (w, y)], fill=(int(70 + 130 * t), int(140 + 85 * t), int(230 + 15 * t)))
    glow = Image.new("L", (w, h), 0)
    sx, sy, sr = int(w * 0.74), int(h * 0.22), int(h * 0.075)
    ImageDraw.Draw(glow).ellipse([sx - sr * 4, sy - sr * 4, sx + sr * 4, sy + sr * 4], fill=150)
    glow = glow.filter(ImageFilter.GaussianBlur(sr * 1.6))
    img = Image.composite(Image.new("RGB", (w, h), (255, 246, 205)), img, glow)
    d = ImageDraw.Draw(img)
    d.ellipse([sx - sr, sy - sr, sx + sr, sy + sr], fill=(255, 250, 220))
    for cx, cy, s in [(0.2, 0.18, 1.0), (0.45, 0.3, 0.7), (0.9, 0.38, 0.55)]:
        cloud = Image.new("L", (w, h), 0)
        cd = ImageDraw.Draw(cloud)
        for dx, dy, r in [(-0.05, 0.005, 0.035), (0, -0.012, 0.05), (0.05, 0.004, 0.04), (0.095, 0.012, 0.028)]:
            x, y, rr = int((cx + dx * s) * w), int((cy + dy * s) * h), int(r * s * w)
            cd.ellipse([x - rr, y - rr // 2, x + rr, y + rr // 2], fill=235)
        img = Image.composite(Image.new("RGB", (w, h), (255, 255, 255)), img, cloud.filter(ImageFilter.GaussianBlur(w // 160)))
    d = ImageDraw.Draw(img)

    def ridge(base, amp, phase, colour):
        import math
        pts = [(0, h)]
        for x in range(0, w + 8, 8):
            u = x / w
            y = base + amp * (math.sin(u * 5.1 + phase) * 0.6 + math.sin(u * 11.3 + phase * 2) * 0.25 + math.sin(u * 2.2 + phase) * 0.5)
            pts.append((x, int(y)))
        pts.append((w, h))
        d.polygon(pts, fill=colour)

    ridge(h * 0.56, h * 0.05, 0.4, (112, 146, 170))
    ridge(h * 0.63, h * 0.045, 2.1, (76, 128, 104))
    ridge(h * 0.72, h * 0.03, 4.0, (58, 132, 62))
    for y in range(int(h * 0.76), h):
        t = (y - h * 0.76) / (h * 0.24)
        d.line([(0, y), (w, y)], fill=(int(70 + 60 * t), int(150 + 30 * t), int(60 - 10 * t)))
    tx, ty = int(w * 0.24), int(h * 0.80)
    d.rectangle([tx - w // 160, ty - h // 9, tx + w // 160, ty], fill=(88, 60, 38))
    for dx, dy, r in [(0, -0.17, 0.075), (-0.045, -0.13, 0.055), (0.045, -0.135, 0.058), (0, -0.115, 0.06)]:
        rr = int(r * h)
        d.ellipse([tx + int(dx * w) - rr, ty + int(dy * h) - rr, tx + int(dx * w) + rr, ty + int(dy * h) + rr], fill=(40, 108, 48))
    return img.filter(ImageFilter.GaussianBlur(0.8))


def _jpeg(img, quality):
    """the picture as JPEG bytes without the JFIF header (a camera file starts with its Exif block)"""
    b = io.BytesIO()
    img.save(b, "JPEG", quality=quality)
    d = b.getvalue()
    while d[2:4] == b"\xff\xe0":                       # APP0
        d = d[:2] + d[4 + struct.unpack_from(">H", d, 4)[0]:]
    return d


def _ifd(entries, at, next_ifd=0):
    """one TIFF directory at file offset AT: entries (tag, type, count, value bytes), sorted; values over 4 bytes
    go behind the directory. Returns its bytes."""
    entries = sorted(entries)
    data_at = at + 2 + len(entries) * 12 + 4
    out, blob = struct.pack("<H", len(entries)), b""
    for tag, typ, count, value in entries:
        if len(value) <= 4:
            field = value.ljust(4, b"\0")
        else:
            field = struct.pack("<I", data_at + len(blob))
            blob += value + (b"\0" if len(value) & 1 else b"")
        out += struct.pack("<HHI", tag, typ, count) + field
    return out + struct.pack("<I", next_ifd) + blob


def camera_jpeg(img, size, quality=88, resample=Image.LANCZOS):
    """IMG at SIZE as the file a camera writes: Exif 2.2 with every mandatory tag and a 160x120 thumbnail first, no
    JFIF header. The phone's Exif reader refuses less, and its Camera takes the preview of a front-camera photo from
    the thumbnail."""
    main = _jpeg(ImageOps.fit(img, size, resample), quality)
    thumb = _jpeg(ImageOps.fit(img, (160, 120), resample), 75)
    now = time.strftime("%Y:%m:%d %H:%M:%S").encode() + b"\0"
    asc = lambda t: (2, len(t) + 1, t.encode() + b"\0")
    short = lambda v: (3, 1, struct.pack("<H", v))
    long_ = lambda v: (4, 1, struct.pack("<I", v))
    res = (5, 1, struct.pack("<II", 72, 1))
    exif_entries = [(0x9000, 7, 4, b"0220"), (0x9003, 2, len(now), now), (0x9101, 7, 4, b"\x01\x02\x03\x00"),
                    (0xA000, 7, 4, b"0100"), (0xA001, *short(1)), (0xA002, *long_(size[0])), (0xA003, *long_(size[1]))]
    ifd0_entries = [(0x010F, *asc("Nokia")), (0x0110, *asc("N95 8GB")), (0x0112, *short(1)), (0x011A, *res),
                    (0x011B, *res), (0x0128, *short(2)), (0x0131, *asc("nokiaemu")), (0x0132, 2, len(now), now),
                    (0x0213, *short(1)), (0x8769, *long_(0))]
    ifd0_len = len(_ifd(ifd0_entries, 8))
    exif_at = 8 + ifd0_len
    exif_ifd = _ifd(exif_entries, exif_at)
    ifd1_at = exif_at + len(exif_ifd)
    ifd1_entries = [(0x0103, *short(6)), (0x011A, *res), (0x011B, *res), (0x0128, *short(2)), (0x0201, *long_(0)),
                    (0x0202, *long_(len(thumb)))]
    thumb_at = ifd1_at + len(_ifd(ifd1_entries, ifd1_at))
    ifd1_entries[4] = (0x0201, *long_(thumb_at))
    ifd0_entries[-1] = (0x8769, *long_(exif_at))
    tiff = b"II*\0" + struct.pack("<I", 8) + _ifd(ifd0_entries, 8, ifd1_at) + exif_ifd + _ifd(ifd1_entries, ifd1_at) + thumb
    app1 = b"Exif\0\0" + tiff
    return main[:2] + b"\xff\xe1" + struct.pack(">H", len(app1) + 2) + app1 + main[2:]


def main():
    if len(sys.argv) < 2:
        sys.exit(__doc__)
    out = Path(sys.argv[1])
    out.mkdir(parents=True, exist_ok=True)
    img = None
    if len(sys.argv) > 2 and sys.argv[2]:
        try:
            img = ImageOps.exif_transpose(Image.open(sys.argv[2])).convert("RGB")
        except Exception as e:  # a bad picture must not stop the phone from starting
            print(f"campics: cannot read {sys.argv[2]} ({e}), using the drawn landscape")
    if img is None:
        img = landscape()
    view = ImageOps.fit(img, VIEW, Image.LANCZOS)
    r, g, b = view.split()
    bgrx = Image.merge("RGBX", (b, g, r, Image.new("L", VIEW, 255))).tobytes()
    (out / "view.raw").write_bytes(b"NCAM" + struct.pack("<II", *VIEW) + bgrx)
    sizes = (BIG_SIZES if os.environ.get("NOKIAEMU_CAM_8MP") else []) + SIZES
    for size in sizes:
        (out / f"still-{size[0]}x{size[1]}.jpg").write_bytes(camera_jpeg(img, size))
    print(f"campics: wrote view.raw and {len(sizes)} stills to {out}")
    (out / "live.raw").write_bytes(b"NCAL" + struct.pack("<III", LIVE[0], LIVE[1], 0) + bytes(LIVE[0] * LIVE[1] * 4))
    for size in sizes:
        (out / f"ls{size[0]}.jpg").write_bytes(bytes(live_still_room(size)))
    if len(sys.argv) > 3 and sys.argv[3]:
        try:
            front = ImageOps.exif_transpose(Image.open(sys.argv[3])).convert("RGB")
        except Exception as e:
            print(f"campics: cannot read {sys.argv[3]} ({e}), the front camera shows the main picture")
            return
        r, g, b = ImageOps.fit(front, VIEW, Image.LANCZOS).split()
        bgrx = Image.merge("RGBX", (b, g, r, Image.new("L", VIEW, 255))).tobytes()
        (out / "front-view.raw").write_bytes(b"NCAM" + struct.pack("<II", *VIEW) + bgrx)
        for size in FRONT_SIZES:
            (out / f"front-still-{size[0]}x{size[1]}.jpg").write_bytes(camera_jpeg(front, size))
        print(f"campics: wrote front-view.raw and {len(FRONT_SIZES)} front stills to {out}")


if __name__ == "__main__":
    main()
