"""Enlarges a picture four times with a super-resolution network (detail is rebuilt, not just blurred up).

    python upscale.py MODEL.pth IN.png OUT.png [--tile 192] [--device cpu|cuda]

Needs torch, spandrel, numpy and pillow; engine/setup-upscaler.sh installs them in WSL together with
the models. The picture is worked on in overlapping tiles that are blended, so memory use stays small.
"""
import argparse
import sys
import time

import numpy as np
import torch
from PIL import Image
from spandrel import ModelLoader


def main():
    p = argparse.ArgumentParser()
    p.add_argument("model")
    p.add_argument("src")
    p.add_argument("dst")
    p.add_argument("--tile", type=int, default=192)
    p.add_argument("--overlap", type=int, default=24)
    p.add_argument("--device", default="cpu")
    a = p.parse_args()

    model = ModelLoader(device=a.device).load_from_file(a.model)
    model.eval()
    s = model.scale
    img = np.asarray(Image.open(a.src).convert("RGB"), dtype=np.float32) / 255.0
    h, w, _ = img.shape
    x = torch.from_numpy(img).permute(2, 0, 1).unsqueeze(0)

    out = torch.zeros(3, h * s, w * s)
    weight = torch.zeros(1, h * s, w * s)
    step = a.tile - a.overlap
    ys = sorted(set(min(y, max(0, h - a.tile)) for y in range(0, h, step)))
    xs = sorted(set(min(v, max(0, w - a.tile)) for v in range(0, w, step)))
    # a tile counts fully in its middle and fades out towards its edges
    ramp = torch.linspace(0, 1, a.overlap * s + 2)[1:-1]
    t0 = time.time()
    n = 0
    for y in ys:
        for v in xs:
            tile = x[:, :, y:y + a.tile, v:v + a.tile].to(a.device)
            with torch.no_grad():
                r = model(tile)[0].float().cpu().clamp(0, 1)
            th, tw = r.shape[1:]
            m = torch.ones(th, tw)
            k = min(len(ramp), th // 2, tw // 2)
            if y > 0: m[:k, :] *= ramp[:k, None]
            if y + a.tile < h: m[th - k:, :] *= ramp[:k].flip(0)[:, None]
            if v > 0: m[:, :k] *= ramp[None, :k]
            if v + a.tile < w: m[:, tw - k:] *= ramp[:k].flip(0)[None, :]
            out[:, y * s:y * s + th, v * s:v * s + tw] += r * m
            weight[:, y * s:y * s + th, v * s:v * s + tw] += m
            n += 1
            print(f"\rtile {n}/{len(ys) * len(xs)}  {time.time() - t0:.0f}s", end="", file=sys.stderr, flush=True)
    out = (out / weight.clamp(min=1e-6)).permute(1, 2, 0).numpy()
    Image.fromarray((out * 255.0 + 0.5).astype(np.uint8)).save(a.dst)
    print(f"\nwrote {a.dst} {w * s}x{h * s}", file=sys.stderr)


if __name__ == "__main__":
    main()
