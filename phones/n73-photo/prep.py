"""The two picture steps around the upscaler for the N73 photo skin (run by make-skin.bat in WSL).

    python prep.py crop PHOTO CROPPED.png      cut the phone out of the photograph (less for the upscaler to do)
    python prep.py fit  CROPPED-4x.png OUT.png bring the enlarged picture to four pixels per art unit

The photograph is 1414x2000 with the phone upright on white; its screen shows 240x320 phone pixels on
607x810 photo pixels, so one phone pixel is 2.53 photo pixels. One art unit is one phone pixel: the cut
(315,77)-(1160,1924) is 334x730 art units with the screen at (46,84). MakeSkinN73.java and phone.json use
the same numbers.
"""
import sys

from PIL import Image

X0, Y0, X1, Y1 = 315, 77, 1160, 1924
ART_W, ART_H, K = 334, 730, 4

mode, src, dst = sys.argv[1:4]
im = Image.open(src).convert("RGB")
if mode == "crop":
    if im.size != (1414, 2000):
        sys.exit(f"the photograph is {im.size[0]}x{im.size[1]}, the positions here are for 1414x2000")
    im.crop((X0, Y0, X1, Y1)).save(dst)
elif mode == "fit":
    im.resize((ART_W * K, ART_H * K), Image.LANCZOS).save(dst)
else:
    sys.exit("crop or fit")
