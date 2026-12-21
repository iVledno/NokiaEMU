"""The two picture steps around the upscaler for the N82 photo skin (run by make-skin.bat in WSL).

    python prep.py crop PHOTO CROPPED.png      cut the phone out of the product picture (less for the upscaler to do)
    python prep.py fit  CROPPED-4x.png OUT.png bring the enlarged picture to four pixels per art unit

The product picture is 940x1223 with the phone upright on white; its screen shows 240x320 phone pixels on
about 398x528 picture pixels from (280,150), so one phone pixel is 1.655 picture pixels. One art unit is one
phone pixel: the art is 338x726 units with the screen at (48,83), which puts its corner at (200.46,12.3) of
the picture. MakeSkinN82.java and make-profile.js use the same numbers.
"""
import sys

from PIL import Image

CROP = (196, 8, 764, 1218)         # the phone with a little white around it (the site's mark at the right stays out)
S, X0, Y0 = 1.655, 200.46, 12.3
ART_W, ART_H, K = 338, 726, 4

mode, src, dst = sys.argv[1:4]
im = Image.open(src).convert("RGB")
if mode == "crop":
    if im.size != (940, 1223):
        sys.exit(f"the picture is {im.size[0]}x{im.size[1]}, the positions here are for 940x1223")
    im.crop(CROP).save(dst)
elif mode == "fit":
    f = im.size[0] / (CROP[2] - CROP[0])   # how much the upscaler enlarged it
    box = ((X0 - CROP[0]) * f, (Y0 - CROP[1]) * f, (X0 - CROP[0] + ART_W * S) * f, (Y0 - CROP[1] + ART_H * S) * f)
    im.resize((ART_W * K, ART_H * K), Image.LANCZOS, box=box).save(dst)
else:
    sys.exit("crop or fit")
