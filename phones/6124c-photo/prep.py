"""Makes the 6124 classic picture four pixels per art unit, without an AI enlarger (run by make-skin.bat in WSL).

    python prep.py plain PHOTO OUT.png

The product picture is small (350x455), and an AI enlarger invents detail at that size: the keys and the
lettering came out looking painted. So the picture is only enlarged smoothly (Lanczos) and sharpened a little:
softer, but the phone as photographed.

Its screen shows 240x320 phone pixels on about 129x170 picture pixels from (110,65), so one phone pixel is
0.535 picture pixels. One art unit is one phone pixel: the art is 374x822 units with the screen at (61,101),
which puts its corner at (77.37,10.97) of the picture. MakeSkin6124.java and make-profile.js use the same numbers.
"""
import sys

from PIL import Image, ImageFilter

S, X0, Y0 = 0.535, 77.37, 10.97
ART_W, ART_H, K = 374, 822, 4

mode, src, dst = sys.argv[1:4]
im = Image.open(src).convert("RGB")
if mode != "plain":
    sys.exit("plain PHOTO OUT.png")
if im.size != (350, 455):
    sys.exit(f"the picture is {im.size[0]}x{im.size[1]}, the positions here are for 350x455")
box = (X0, Y0, X0 + ART_W * S, Y0 + ART_H * S)
# white beyond the picture's edge, where the art reaches a little past it
big = Image.new("RGB", (im.size[0] + 40, im.size[1] + 40), (255, 255, 255))
big.paste(im, (20, 20))
box = tuple(v + 20 for v in box)
out = big.resize((ART_W * K, ART_H * K), Image.LANCZOS, box=box)
out.filter(ImageFilter.UnsharpMask(radius=6, percent=60, threshold=2)).save(dst)
