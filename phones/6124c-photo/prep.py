"""Makes the 6124 classic picture four pixels per art unit, without an AI enlarger (run by make-skin.bat in WSL).

    python prep.py plain PHOTO OUT.png         smooth enlarging only
    python prep.py crop PHOTO CROPPED.png      cut the phone out, for the AI enlarger (Real-ESRGAN, upscale.py)
    python prep.py fit  CROPPED-4x.png OUT.png bring the AI-enlarged picture to four pixels per art unit

The product picture is small (500x650), and an AI enlarger invents detail at that size: the keys and the
lettering came out looking painted. So the picture is only enlarged smoothly (Lanczos) and sharpened a little:
softer, but the phone as photographed.

On a 350x455 copy its screen shows 240x320 phone pixels on about 129x170 picture pixels from (110,65), so one
phone pixel is 0.535 of those pixels. One art unit is one phone pixel: the art is 374x822 units with the screen at (61,101),
which puts its corner at (77.37,10.97) of that copy. MakeSkin6124.java and make-profile.js use the same numbers.
"""
import sys

from PIL import Image, ImageFilter

# Positions were measured on a 350x455 copy of the picture; R brings them to the 500x650 one in use.
R = 500 / 350
S, X0, Y0 = 0.535 * R, 77.37 * R, 10.97 * R
ART_W, ART_H, K = 374, 822, 4

CROP = (104, 10, 402, 648)   # the phone with a little white around it, on the 500x650 picture

mode, src, dst = sys.argv[1:4]
im = Image.open(src).convert("RGB")
if mode == "fit":
    f = im.size[0] / (CROP[2] - CROP[0])   # how much the enlarger enlarged it
    box = ((X0 - CROP[0]) * f, (Y0 - CROP[1]) * f, (X0 - CROP[0] + ART_W * S) * f, (Y0 - CROP[1] + ART_H * S) * f)
    im.resize((ART_W * K, ART_H * K), Image.LANCZOS, box=box).save(dst)
    sys.exit()
if mode not in ("plain", "crop"):
    sys.exit("plain, crop or fit")
if im.size != (500, 650):
    sys.exit(f"the picture is {im.size[0]}x{im.size[1]}, the positions here are for 500x650")
if mode == "crop":
    im.crop(CROP).save(dst)
    sys.exit()
# white beyond the picture's edge, where the art reaches a little past it
PAD = 30
big = Image.new("RGB", (im.size[0] + 2 * PAD, im.size[1] + 2 * PAD), (255, 255, 255))
big.paste(im, (PAD, PAD))
box = tuple(int(round(v)) for v in (X0 + PAD - 4, Y0 + PAD - 4, X0 + PAD + ART_W * S + 4, Y0 + PAD + ART_H * S + 4))
cut = big.crop(box)
# Enlarged in steps of two, each followed by a small sharpening: edges stay crisp without the halos one big
# sharpening leaves, and nothing is invented (no AI enlarger).
for _ in range(2):
    cut = cut.resize((cut.size[0] * 2, cut.size[1] * 2), Image.LANCZOS)
    cut = cut.filter(ImageFilter.UnsharpMask(radius=1.6, percent=70, threshold=1))
k = 4.0
fx0, fy0 = (X0 + PAD - box[0]) * k, (Y0 + PAD - box[1]) * k
out = cut.resize((ART_W * K, ART_H * K), Image.LANCZOS, box=(fx0, fy0, fx0 + ART_W * S * k, fy0 + ART_H * S * k))
out.filter(ImageFilter.UnsharpMask(radius=2.5, percent=45, threshold=1)).save(dst)
