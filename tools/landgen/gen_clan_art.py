#!/usr/bin/env python3
"""The great clans' own blocks (docs/WAVE_BOTH_EYES.md): our own art, drawn by the code below.

Writes
    assets/noirm/textures/block/tatami.png          a straw mat from above (32x32): woven rushes, dark cloth along two edges
    assets/noirm/textures/block/tatami_side.png     its edge (32x32): packed straw over the floor's wood
    assets/noirm/textures/block/sealed_tatami.png   the seventh mat (32x32): the same mat, worn a little darker by hands
    assets/noirm/textures/block/naka_tablet.png     the old stone of the hidden hall (64x64)

Standard library only. Run from the repo root:  python3 tools/landgen/gen_clan_art.py
"""
import math
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, "..", "skingen"))
from pixlib import Canvas, hx, mix, noise  # noqa: E402

ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))
OUT = os.path.join(ROOT, "src/main/resources/assets/noirm/textures/block")

STRAW_DARK, STRAW, STRAW_LIGHT = hx("#8d8a4e"), hx("#b9b56c"), hx("#d8d393")
CLOTH, CLOTH_LIGHT, GOLD = hx("#1f2a24"), hx("#33443a"), hx("#8a7436")
WOOD, WOOD_DARK = hx("#4b3423"), hx("#2f2016")
STONE, STONE_DARK, STONE_LIGHT, MOSS = hx("#4a4a52"), hx("#26262c"), hx("#74747e"), hx("#3f4a3c")


def rgba(c):
    return tuple(c) + (255,) if len(c) == 3 else c


def mat(name, wear):
    cv = Canvas(32, 32)
    for y in range(32):
        for x in range(32):
            if x < 3 or x > 28:  # the cloth border, with a small woven sign now and then
                c = mix(CLOTH, CLOTH_LIGHT, 0.5 * noise(x, y, 5) + (0.4 if x in (2, 29) else 0))
                if x in (1, 30) and y % 8 in (3, 4):
                    c = mix(c, GOLD, 0.7)
            else:
                row = y % 2
                c = mix(STRAW, STRAW_LIGHT if row else STRAW_DARK, 0.35)
                c = mix(c, STRAW_DARK, 0.45 * noise(x // 5 + y * 3, y, 21))
                if (x - 3) % 9 == 8:  # the warp threads
                    c = mix(c, STRAW_DARK, 0.35)
                d = math.hypot(x - 15.5, (y - 15.5) * 1.1) / 15
                c = mix(c, hx("#5d5630"), wear * max(0, 1 - d))
            cv.set(x, y, rgba(c))
    cv.save(os.path.join(OUT, name))


def side():
    cv = Canvas(32, 32)
    for y in range(32):
        for x in range(32):
            if y < 4:
                c = mix(CLOTH, CLOTH_LIGHT, 0.6 * noise(x, y, 9))
            elif y < 9:
                c = mix(STRAW_DARK, STRAW, noise(x, y // 2, 13))
            else:
                c = mix(WOOD, WOOD_DARK, 0.7 * noise(x // 6, y, 17) + (0.4 if y % 11 == 9 else 0))
            cv.set(x, y, rgba(c))
    cv.save(os.path.join(OUT, "tatami_side.png"))


def tablet():
    cv = Canvas(64, 64)
    for y in range(64):
        for x in range(64):
            n = 0.5 * noise(x // 8, y // 8, 3) + 0.3 * noise(x // 3, y // 3, 4) + 0.2 * noise(x, y, 5)
            c = mix(STONE_DARK, STONE_LIGHT, 0.18 + 0.5 * n)
            if n > 0.62:
                c = mix(c, STONE, 0.5)
            if noise(x // 2, y // 2, 8) > 0.86:
                c = mix(c, STONE_DARK, 0.55)  # pits
            if noise(x // 5, y // 7, 12) > 0.8 and y > 40:
                c = mix(c, MOSS, 0.4)
            # two old cracks
            if abs(x - (12 + 5 * math.sin(y * 0.21) + 2 * math.sin(y * 0.9))) < 0.7 and y > 20:
                c = STONE_DARK
            if abs(y - (17 + 4 * math.sin(x * 0.17) + 1.5 * math.sin(x * 0.8))) < 0.6 and x > 34:
                c = STONE_DARK
            cv.set(x, y, rgba(c))
    cv.save(os.path.join(OUT, "naka_tablet.png"))


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    mat("tatami.png", 0.0)
    mat("sealed_tatami.png", 0.4)
    side()
    tablet()
    print("wrote the clans' block textures")
