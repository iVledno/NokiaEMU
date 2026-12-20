"""The two picture steps around the upscaler for the E71 photo skin (run by make-skin.bat in WSL).

    python prep.py crop PHOTO CROPPED.png      cut the front view out of the product picture (less for the upscaler)
    python prep.py fit  CROPPED-4x.png OUT.png bring the enlarged picture to four pixels per art unit

The product picture is 550x529 with the front view on the left and the back on the right. The front's screen
shows 320x240 phone pixels on 216x162 picture pixels from (31,91), so one phone pixel is 0.675 picture pixels.
One art unit is one phone pixel: the art is 392x758 units with the screen at (38,125), which puts its corner at
(5.35,6.625) of the picture. MakeSkinE71.java and make-profile.js use the same numbers.
"""
import sys

from PIL import Image

CROP = (0, 0, 276, 529)            # the front view with a little white around it
S, X0, Y0 = 0.675, 5.35, 6.625
ART_W, ART_H, K = 392, 758, 4

mode, src, dst = sys.argv[1:4]
im = Image.open(src).convert("RGB")
if mode == "crop":
    if im.size != (550, 529):
        sys.exit(f"the picture is {im.size[0]}x{im.size[1]}, the positions here are for 550x529")
    im.crop(CROP).save(dst)
elif mode == "fit":
    f = im.size[0] / (CROP[2] - CROP[0])   # how much the upscaler enlarged it
    box = (X0 * f, Y0 * f, (X0 + ART_W * S) * f, (Y0 + ART_H * S) * f)
    white = Image.new("RGB", (im.size[0] + 64, im.size[1] + 64), (255, 255, 255))   # the art reaches past the cut
    white.paste(im, (0, 0))
    white.resize((ART_W * K, ART_H * K), Image.LANCZOS, box=box).save(dst)
else:
    sys.exit("crop or fit")
