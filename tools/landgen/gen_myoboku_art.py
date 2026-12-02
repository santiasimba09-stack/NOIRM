#!/usr/bin/env python3
"""Mount Myoboku's giant leaf plant blocks (world wave 1): our own art, drawn by the code below.

Writes
    assets/noirm/textures/block/myoboku_stalk.png      the stalk's side (16x16): green ribs running up, pale joints
    assets/noirm/textures/block/myoboku_stalk_top.png  its cut end (16x16): pithy rings
    assets/noirm/textures/block/myoboku_leaf.png       the giant leaf's surface (16x16): teal-green with branching veins

Standard library only. Run from the repo root:  python3 tools/landgen/gen_myoboku_art.py
"""
import math
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, "..", "skingen"))
from pixlib import Canvas, hx, mix, noise  # noqa: E402

ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))
OUT = os.path.join(ROOT, "src/main/resources/assets/noirm/textures/block")

INK = hx("#17251a")
DEEP = hx("#2c5a36")
BODY = hx("#4f9a4f")
LIGHT = hx("#8fd17a")
PALE = hx("#c9e6a0")
TEAL_DEEP = hx("#1f5e55")
TEAL = hx("#2f8f7a")
TEAL_LIGHT = hx("#5cc39a")
VEIN = hx("#a6e0b4")


def stalk():
    cv = Canvas(16, 16)
    for y in range(16):
        for x in range(16):
            rib = math.sin((x + 0.5) * math.pi / 2.0)  # four ribs across the face
            n = noise(x, y // 3, 7) * 0.25
            c = mix(DEEP, LIGHT, 0.5 + 0.35 * rib + n)
            if x % 4 == 0:
                c = mix(c, INK, 0.45)
            if y in (5, 13):  # joints
                c = mix(c, PALE, 0.55)
            if y in (6, 14):
                c = mix(c, DEEP, 0.4)
            cv.set(x, y, c + (255,) if len(c) == 3 else c)
    cv.save(os.path.join(OUT, "myoboku_stalk.png"))


def stalk_top():
    cv = Canvas(16, 16)
    for y in range(16):
        for x in range(16):
            d = math.hypot(x - 7.5, y - 7.5)
            if d > 7.2:
                c = DEEP
            elif d > 6.2:
                c = BODY
            else:
                ring = 0.5 + 0.5 * math.sin(d * 1.9)
                c = mix(PALE, LIGHT, 0.35 * ring + 0.2 * noise(x, y, 3))
            cv.set(x, y, c + (255,) if len(c) == 3 else c)
    cv.save(os.path.join(OUT, "myoboku_stalk_top.png"))


def leaf():
    cv = Canvas(16, 16)
    for y in range(16):
        for x in range(16):
            n = noise(x, y, 11)
            c = mix(TEAL_DEEP, TEAL_LIGHT, 0.35 + 0.4 * n)
            # The midrib runs up the middle; side veins branch off it at a slant (they tile edge to edge).
            if x in (7, 8):
                c = mix(c, VEIN, 0.6)
            elif (y + abs(x - 7.5) * 0.9) % 5 < 0.9:
                c = mix(c, VEIN, 0.35)
            if (x + y * 3) % 11 == 0:
                c = mix(c, TEAL, 0.5)
            cv.set(x, y, c + (255,) if len(c) == 3 else c)
    cv.save(os.path.join(OUT, "myoboku_leaf.png"))


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    stalk()
    stalk_top()
    leaf()
    print("wrote the Myoboku block textures")
