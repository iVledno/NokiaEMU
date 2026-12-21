"""Enlarge a picture four times smoothly, without an AI enlarger (run by make-skin.bat in WSL).

    python plain4x.py IN.png OUT.png

Lanczos and a light sharpening: softer than Real-ESRGAN's result, but nothing in it is invented, so the
phone looks like its photograph and not like a painting of it. Transparency is kept.
"""
import sys

from PIL import Image, ImageFilter

src, dst = sys.argv[1:3]
im = Image.open(src)
im = im.convert("RGBA") if im.mode in ("RGBA", "LA", "P") else im.convert("RGB")
big = im.resize((im.size[0] * 4, im.size[1] * 4), Image.LANCZOS)
if big.mode == "RGBA":
    a = big.getchannel("A")
    rgb = big.convert("RGB").filter(ImageFilter.UnsharpMask(radius=5, percent=55, threshold=2))
    big = Image.merge("RGBA", (*rgb.split(), a))
else:
    big = big.filter(ImageFilter.UnsharpMask(radius=5, percent=55, threshold=2))
big.save(dst)
print(f"wrote {dst} {big.size[0]}x{big.size[1]}")
