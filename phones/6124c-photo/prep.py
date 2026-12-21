"""The two picture steps around the upscaler for the 6124 classic photo skin (run by make-skin.bat in WSL).

    python prep.py crop PHOTO CROPPED.png      cut the phone out of the product picture (the site's mark stays out)
    python prep.py fit  CROPPED-4x.png OUT.png bring the enlarged picture to four pixels per art unit

The product picture is 350x455 with the phone upright on white; its screen shows 240x320 phone pixels on
about 129x170 picture pixels from (110,65), so one phone pixel is 0.535 picture pixels. One art unit is one
phone pixel: the art is 374x822 units with the screen at (61,101), which puts its corner at (77.37,10.97) of
the picture. MakeSkin6124.java and make-profile.js use the same numbers.
"""
import sys

from PIL import Image

CROP = (73, 7, 281, 453)
S, X0, Y0 = 0.535, 77.37, 10.97
ART_W, ART_H, K = 374, 822, 4

mode, src, dst = sys.argv[1:4]
im = Image.open(src).convert("RGB")
if mode == "crop":
    if im.size != (350, 455):
        sys.exit(f"the picture is {im.size[0]}x{im.size[1]}, the positions here are for 350x455")
    im.crop(CROP).save(dst)
elif mode == "fit":
    f = im.size[0] / (CROP[2] - CROP[0])   # how much the upscaler enlarged it
    box = ((X0 - CROP[0]) * f, (Y0 - CROP[1]) * f, (X0 - CROP[0] + ART_W * S) * f, (Y0 - CROP[1] + ART_H * S) * f)
    im.resize((ART_W * K, ART_H * K), Image.LANCZOS, box=box).save(dst)
else:
    sys.exit("crop or fit")
