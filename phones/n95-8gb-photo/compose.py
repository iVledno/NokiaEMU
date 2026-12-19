"""Builds source/photo-4x.png for MakeSkin from two separate front-on photos instead of one double photo.

  python compose.py OPEN.png OPEN-4x.png CLOSED-4x.png OUT.png

OPEN:      the phone with the keypad slid out, on a transparent background (400x600), and OPEN-4x, its 4x
           upscale (the upscaler drops the transparency, so it is taken from the small picture)
CLOSED-4x: the closed phone on white (500x650 before the upscale)
Both are placed in the 4000x4000 layout MakeSkin was written for (open phone left, closed phone right), so the
key positions in make-profile.js stay as they are. The numbers are positions measured in the two photos.
"""
import sys
from PIL import Image

K = 4
# closed photo: lit screen x 128..369, y 112..435 -> MakeSkin's opening (507, 132.5) 426 wide
B_SCALE = 426 / 242.0
B_X, B_Y, B_TO_X, B_TO_Y = 128, 112, 507, 132.5
B_BODY = (99, 44, 401, 597)          # everything outside is background (shadow, watermark)
# open photo: body x 84..314, bottom 579 -> the old left picture's body x 26..419, bottom 968
A_SCALE = 385 / 230.0               # a little under the measured 393: the keypad half is no wider than the top
A_X, A_Y, A_TO_X, A_TO_Y = 199, 579, 222.5, 968   # the body's middle column and bottom row

def place(canvas, img, scale, x, y, to_x, to_y):
    w, h = round(img.width * scale), round(img.height * scale)
    img = img.resize((w, h), Image.LANCZOS)
    canvas.alpha_composite(img, (round(to_x * K - x * K * scale), round(to_y * K - y * K * scale)))

open1, open4, closed4, out = sys.argv[1:5]
canvas = Image.new("RGBA", (1000 * K, 1000 * K), "white")
a = Image.open(open4).convert("RGBA")
a.putalpha(Image.open(open1).convert("RGBA").getchannel("A").resize(a.size, Image.LANCZOS))
place(canvas, a, A_SCALE, A_X, A_Y, A_TO_X, A_TO_Y)
# the right half belongs to the closed phone alone
canvas.paste("white", (441 * K, 0, 1000 * K, 1000 * K))
b = Image.open(closed4).convert("RGBA")
clean = Image.new("RGBA", b.size, (255, 255, 255, 0))
box = tuple(v * K for v in B_BODY)
body = b.crop(box)
# the soft shadow under the phone is grey, not white: MakeSkin would keep it as a pale rim
SHADOW_TOP = (565 - B_BODY[1]) * K
px = body.load()
for y in range(SHADOW_TOP, body.height):
    for x in range(body.width):
        r, g, bl, _ = px[x, y]
        if min(r, g, bl) > 120:
            px[x, y] = (255, 255, 255, 255)
clean.paste(body, box[:2])
place(canvas, clean, B_SCALE, B_X, B_Y, B_TO_X, B_TO_Y)
canvas.convert("RGB").save(out)
print("wrote", out)
