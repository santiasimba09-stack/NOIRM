#!/usr/bin/env python3
"""Hashirama cells on the skin (docs/WAVE_DNA.md), in HD (hdskin.SCALE x the 64x64 layout), our own art.

Writes src/main/resources/assets/noirm/textures/entity/dna/wood_grain_<1-4>.png: raw grey-green wood with deep
ink grain creeping over the body as the cells take over: 1 the right arm (where the cells went in), 2 the arm, the
chest and the right side, 3 everything but the face, 4 all of it (a tree). The grain runs along each limb.

client/CellsLayer draws them over players. Run from the repo root:  python3 tools/skingen/gen_cells.py
"""
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import anatomy as A  # noqa: E402
from hdskin import Part, paint, grain, vnoise, hx, SCALE  # noqa: E402

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
OUT = os.path.join(ROOT, "src/main/resources/assets/noirm/textures/entity/dna")

# The Wood Release palette (tools/woodgen/gen_wood.py): silvery highlight, grey-green body, moss shadow, ink.
LIGHT = np.array(hx("#b4bb9a"), np.float32)
BODY = np.array(hx("#7f8a68"), np.float32)
SHADE = np.array(hx("#525c43"), np.float32)
INK = np.array(hx("#14170f"), np.float32)

OUTER = {"hat": "head", "jacket": "body", "rsleeve": "rarm", "lsleeve": "larm", "rpants": "rleg", "lpants": "lleg"}
BOXES = ("head", "body", "rarm", "larm", "rleg", "lleg")
STAGE_REACH = {1: 0.25, 2: 0.55, 3: 0.92, 4: 9.0}


def reach(f, base):
    """How late the wood reaches this pixel: 0 (the right hand) .. ~1 (the face)."""
    if base == "rarm":
        if f.name == "top":
            return f.full(0.22)
        if f.name == "bottom":
            return f.full(0.0)
        return (12 - f.Y) / 12 * 0.22  # from the hand up to the shoulder
    if base == "body":
        side = f.X / 8.0 if f.name in ("front", "back") else f.full(0.5)
        if f.name == "front":
            side = 1 - side  # the player's right is the left of the front face
        return 0.3 + side * 0.3 + (f.Y / 12) * 0.1
    if base in ("larm", "lleg", "rleg"):
        start = {"larm": 0.6, "rleg": 0.62, "lleg": 0.7}[base]
        if f.name in ("top", "bottom"):
            return f.full(start + 0.1)
        return start + (f.Y / 12) * 0.2
    r = np.full_like(f.X, 0.88)  # the head last, the middle of the face very last
    if f.name == "front":
        r = r + 0.2 * np.clip(1 - (np.abs(f.X - 4) / 3.2) ** 2 - ((f.Y - 4.8) / 2.6) ** 2, 0, 1) + 0.02
    return r


def wood(f, seed, vertical):
    """Grain running along the limb: long wavy streaks, knots, ink lines."""
    along = f.Y if vertical else f.X
    across = f.X if vertical else f.Y
    wave = across * 1.4 + vnoise(along * 0.25, across * 0.3, seed) * 2.2
    streak = np.abs(np.sin(wave * 2.1))
    col = np.where((streak < 0.35)[..., None], SHADE, BODY)
    col = np.where((streak > 0.92)[..., None], LIGHT, col)
    ink = np.abs(np.sin(wave * 2.1)) < 0.08
    col = np.where(ink[..., None], INK, col)
    knot = vnoise(f.X * 0.6 + 5, f.Y * 0.6, seed + 3) > 0.86
    col = np.where(knot[..., None], INK, col)
    g = grain(f, seed + 1)
    col = np.where((g > 0.97)[..., None], LIGHT, col)
    return col


def part_grain(stage):
    p = Part(tint=False)
    limit = STAGE_REACH[stage]
    boxes = {b: b for b in BOXES}
    boxes.update(OUTER)
    for i, (box, base) in enumerate(boxes.items()):
        def fn(f, base=base, outer=box in OUTER, i=i):
            r = reach(f, base) + (vnoise(f.X * 2.0, f.Y * 2.0, 31 + i) - 0.5) * 0.1
            cov = A.crisp((r < limit).astype(np.float32))
            col = wood(f, 40 + i, f.name not in ("top", "bottom"))
            rim = A.crisp(((r >= limit - 0.03) & (r < limit)).astype(np.float32))
            col = np.where((rim > 0)[..., None], INK, col)
            if outer:
                cov = cov * (grain(f, 60 + i) > 0.45)  # bark breaking through the clothes, not covering them
            return col, cov
        paint(p, box, fn, light=True)
    return p


def main():
    os.makedirs(OUT, exist_ok=True)
    for stage in (1, 2, 3, 4):
        part_grain(stage).save(os.path.join(OUT, "wood_grain_%d.png" % stage))
    print("wrote 4 wood grain overlays (%dx%d) to %s" % (64 * SCALE, 64 * SCALE, os.path.relpath(OUT, ROOT)))


if __name__ == "__main__":
    main()
