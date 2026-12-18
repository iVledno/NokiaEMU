#!/usr/bin/env python3
"""Make the files the phone's camera "sees" from one picture on the PC.

    campics.py OUTDIR [PICTURE]

Writes into OUTDIR, for copying to E:\\System\\Data\\n95cam on the phone:
    view.raw              what the viewfinder shows ("NCAM", width, height, then XRGB8888 pixels)
    still-<w>x<h>.jpg     the photo the camera "takes" at each size it offers (Exif JPEG, as a real one)
Without PICTURE (or when it cannot be read) a drawn landscape is used.
"""
import struct
import sys
from pathlib import Path

from PIL import Image, ImageDraw, ImageFilter, ImageOps

SIZES = [(2592, 1944), (2048, 1536), (1600, 1200), (1024, 768), (640, 480), (320, 240)]
VIEW = (640, 480)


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
    exif = Image.Exif()
    exif[0x010F] = "Nokia"          # Make
    exif[0x0110] = "N95 8GB"        # Model
    exif[0x0112] = 1                # Orientation: as stored
    exif[0x0131] = "nokiaemu"       # Software
    view = ImageOps.fit(img, VIEW, Image.LANCZOS)
    r, g, b = view.split()
    bgrx = Image.merge("RGBX", (b, g, r, Image.new("L", VIEW, 255))).tobytes()
    (out / "view.raw").write_bytes(b"NCAM" + struct.pack("<II", *VIEW) + bgrx)
    for size in SIZES:
        ImageOps.fit(img, size, Image.LANCZOS).save(out / f"still-{size[0]}x{size[1]}.jpg", "JPEG", quality=88, exif=exif)
    print(f"campics: wrote view.raw and {len(SIZES)} stills to {out}")


if __name__ == "__main__":
    main()
