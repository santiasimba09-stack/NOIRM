#!/usr/bin/env python3
"""
The grain of everybody's skin (textures/entity/look/grain.png): 128 changes nothing, less is deeper in shadow, more is lighter
(com.noirm.creator.SkinPaint adds it to every skin tone). Pores, blotches, sinews and veins, some dirt on hands, knees and feet. The face
gets little of it.

    python3 tools/skingen/gen_grain.py
"""
import os
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "wear"))
import raw  # noqa: E402
import look_kit as lk  # noqa: E402

P = lk.P


def main():
    n = 64 * P
    rng = np.random.default_rng(77)
    f = raw.field
    warp = lambda a, k: raw.warp(a, f(rng, n, n, 30, 30) * k, f(rng, n, n, 26, 26) * k)
    fade = lambda sx, sy, more: np.clip(f(rng, n, n, sx, sy) * 1.6 + more, 0, 1)
    sinew = raw.ridge(warp(f(rng, n, n, 11, 70), 7), .5) * fade(16, 26, .05)
    vein = raw.ridge(warp(f(rng, n, n, 16, 44), 12), .10) * fade(12, 20, -.15)
    crease = raw.ridge(warp(f(rng, n, n, 50, 9), 5), .22) * fade(12, 9, -.35)
    light = np.clip(raw.emboss(sinew * 1.1 + vein * .7 - crease * .8), -.4, .4) * .75
    light += f(rng, n, n, 22, 26) * .06 + f(rng, n, n, 5, 5) * .035 + rng.normal(0, .020, (n, n))
    pores = rng.random((n, n)) < .02
    light -= pores * .06
    cuts = raw.scratches(rng, n, n, 260, (4, 14), .6)
    light -= cuts * .10
    for box, (u, v, w, h, d) in lk.BOXES.items():
        y = np.arange(h * P) / P
        s = np.s_[(v + d) * P:(v + d + h) * P, u * P:(u + 2 * (w + d)) * P]
        if box == "head":
            light[s] *= .45
            light[(v + d) * P:(v + d + h) * P, (u + d) * P:(u + d + w) * P] *= .45      # the face itself
            continue
        dirt = np.clip((y - 9.4) / 2.6, 0, 1) if box != "body" else y * 0
        if "leg" in box:
            dirt = np.maximum(dirt, np.exp(-((y - 5.6) / 1.1) ** 2) * .6)
        light[s] -= dirt[:, None] * (.10 + .10 * np.clip(f(rng, h * P, 2 * (w + d) * P, 9, 9) + .3, 0, 1))
    a = np.clip(128 + light * 150, 1, 255).astype(np.uint8)
    out = np.dstack([a, a, a, np.full_like(a, 255)])
    Image.fromarray(out, "RGBA").save(os.path.join(lk.OUT, "grain.png"), optimize=True)


if __name__ == "__main__":
    main()
