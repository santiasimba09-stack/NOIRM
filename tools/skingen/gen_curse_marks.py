#!/usr/bin/env python3
"""The Curse Mark on the skin (wave "Orochimaru", docs/WAVE_OROCHIMARU.md), in HD (hdskin.SCALE x the 64x64 layout),
our own art (a written description only: dark flame-like marks spreading from the side of the neck).

Writes src/main/resources/assets/noirm/textures/entity/curse/curse_mark_1.png: level 1, black-violet flame tongues and
commas spreading from the left side of the neck over the face's edge, the chest, the left arm and the back.
And curse_mark_2.png: level 2, the transformation: the whole skin turned ash-grey, the marks darker and everywhere,
shadowed eyes.

client/CurseMarkLayer draws them over players while the Mark is active. Run from the repo root:
    python3 tools/skingen/gen_curse_marks.py
"""
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import anatomy as A  # noqa: E402
from hdskin import Part, paint, grain, vnoise, hx, SCALE  # noqa: E402

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
OUT = os.path.join(ROOT, "src/main/resources/assets/noirm/textures/entity/curse")

INK = np.array(hx("#120814"), np.float32)
VIOLET = np.array(hx("#3a1440"), np.float32)
ASH = np.array(hx("#7a767c"), np.float32)
ASH_SHADE = np.array(hx("#55525a"), np.float32)
BOXES = ("head", "body", "rarm", "larm", "rleg", "lleg")


def reach(f, base):
    """How late the marks reach this pixel: 0 (the left side of the neck) .. 1+ (far away)."""
    if base == "head":
        r = 0.2 + (8 - f.Y) / 8 * 0.5
        if f.name == "front":
            r = r + np.clip((f.X - 1) / 7, 0, 1) * 0.3   # from the left cheek (texture right) across
        return r
    if base == "body":
        side = f.X / 8.0 if f.name in ("front", "back") else f.full(0.5)
        if f.name == "back":
            side = 1 - side
        return 0.05 + f.Y / 12 * 0.5 + side * 0.35
    if base == "larm":
        return 0.25 + f.Y / 12 * 0.45
    if base == "rarm":
        return 0.7 + f.Y / 12 * 0.3
    return np.full_like(f.X, 0.9) + f.Y / 12 * 0.2


def flames(f, seed):
    """Flame tongues and commas: thresholded, stretched noise with ink rims."""
    n = vnoise(f.X * 0.9, f.Y * 0.45, seed) * 0.7 + vnoise(f.X * 2.2, f.Y * 1.1, seed + 7) * 0.3
    return n


def part_mark(level):
    p = Part(tint=False)
    limit = 0.75 if level == 1 else 9.0
    for i, base in enumerate(BOXES):
        def fn(f, base=base, i=i):
            r = reach(f, base) + (vnoise(f.X * 1.7, f.Y * 1.7, 11 + i) - 0.5) * 0.25
            n = flames(f, 70 + i)
            mark = (n > (0.62 if level == 1 else 0.55)) & (r < limit)
            rim = (n > (0.57 if level == 1 else 0.5)) & ~mark & (r < limit)
            if level == 1:
                col = np.where(mark[..., None], INK, VIOLET)
                cov = A.crisp(np.maximum(mark, rim).astype(np.float32))
                return col, cov
            # level 2: grey skin everywhere, the marks over it, dark shadows round the eyes
            g = grain(f, 90 + i)
            col = np.where((g > 0.6)[..., None], ASH_SHADE, ASH)
            col = np.where(rim[..., None], VIOLET, col)
            col = np.where(mark[..., None], INK, col)
            cov = np.ones_like(f.X)
            if base == "head" and f.name == "front":
                eyes = (np.abs(f.Y - A.EYE_Y) < 0.9) & ((np.abs(f.X - 2.0) < 1.4) | (np.abs(f.X - 6.0) < 1.4))
                col = np.where(eyes[..., None], INK, col)
                cov = np.where((np.abs(f.Y - A.EYE_Y) < 0.5) & ((np.abs(f.X - 2.0) < 0.8) | (np.abs(f.X - 6.0) < 0.8)), 0.0, cov)
            return col, A.crisp(cov.astype(np.float32))
        paint(p, base, fn, light=True)
    return p


def main():
    os.makedirs(OUT, exist_ok=True)
    for level in (1, 2):
        part_mark(level).save(os.path.join(OUT, "curse_mark_%d.png" % level))
    print("wrote 2 curse mark overlays (%dx%d) to %s" % (64 * SCALE, 64 * SCALE, os.path.relpath(OUT, ROOT)))


if __name__ == "__main__":
    main()
