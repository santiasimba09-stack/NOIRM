"""What is worn in the hair: its paint and where each hairstyle is tied.

    python3 tools/skingen/gen_ornaments.py [--preview out.png]

Writes textures/entity/hair/ornaments.png, hair/ornaments.json (its paint cells) and hair/knots.json (where a hairstyle is tied: the
middle of the tie, the way the hair leaves it, how thick it is there; from the locks gen_hair.py wrote, so run that one first).
The shapes themselves are built in com.noirm.creator.HairOrnaments.

Every material is painted three times next to each other: lit, half lit, in shadow. A pixel with alpha 254 has no colour yet: its red
channel says which tone of the ornament's own colour it takes (0 shine, 1 base, 2 shadow, 3 dark, 4 ink); the rest keep theirs.
"""
import glob
import json
import math
import os
import sys

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ASSETS = os.path.join(HERE, "../../src/main/resources/assets/noirm")
W, H = 256, 192
INK = (24, 18, 24)
GOLD = [(255, 243, 190), (236, 188, 88), (176, 120, 46), (108, 66, 30)]
STEEL = [(244, 248, 252), (186, 196, 210), (118, 128, 146), (66, 72, 90)]
WHITE = [(250, 245, 232), (226, 216, 194), (184, 170, 144), (126, 112, 96)]
WOOD = [(196, 142, 92), (150, 98, 60), (104, 64, 42), (64, 38, 30)]
LEAF = [(150, 190, 96), (92, 142, 74), (54, 96, 60), (32, 60, 46)]
YOLK = [(255, 240, 150), (248, 206, 70), (212, 146, 44), (140, 88, 36)]
DOWN = [(248, 242, 230), (222, 208, 184), (150, 120, 92), (62, 46, 44)]
TONE = [0, 1, 2, 3]


def tone(i):
    return (max(0, min(4, i)), 0, 0, 254)


class Cell:
    """One material: paint(u, v, step) gives a colour, u across and v along, step 0 lit, 1 half lit, 2 in shadow."""

    def __init__(self, w, h, paint):
        self.w, self.h, self.paint = w, h, paint


def of(ramp, i):
    i = max(0, min(3, i))
    return tone(ramp[i]) if ramp is TONE else ramp[i] + (255,)


def plain(ramp):
    return lambda x, y, u, v, s: of(ramp, s + (0 if u < .7 else 1))


def cloth(x, y, u, v, s):
    edge = min(u, 1 - u)
    if edge < .07:
        return tone(s + 2)
    if .13 < edge < .21:
        return tone(s if (y // 2) % 3 else s + 1)  # a stitched seam
    fold = math.sin(v * 9 + u * 3) + .6 * math.sin(v * 21 - u * 7)
    return tone(s + 1 + (1 if fold > .85 else 0) + (1 if v < .08 else 0))


def wrap(x, y, u, v, s):
    edge = min(u, 1 - u)
    if edge < .08:
        return of(WHITE, s + 2)
    if edge < .16 and (x * 5 + y * 3) % 7 == 0:
        return of(WHITE, s + 2)  # threads that came loose
    k = (x + 2 * y) % 5
    dirt = math.sin(v * 13 + 1.3) * math.sin(u * 5 + v * 4)
    return of(WHITE, s + (1 if k == 0 else 0) + (1 if dirt > .72 else 0))


def shiny(ramp):
    def paint(x, y, u, v, s):
        band = .18 < u < .34
        if s < 2 and band:
            return of(ramp, 0)
        return of(ramp, 1 + s if u > .78 or v > .88 else max(1, s) if ramp is not TONE else s + (0 if s else 1))
    return paint


def lacquer(x, y, u, v, s):
    if s < 2 and .2 < u < .36 and not .46 < v < .52:
        return of(TONE, 0)
    return of(TONE, 1 + s if u < .72 else 2 + s)


def wood(x, y, u, v, s):
    grain = math.sin(u * 17 + math.sin(v * 6) * 1.6)
    return of(WOOD, s + (1 if grain > .55 else 0))


def petal(x, y, u, v, s):
    mid = abs(u - .5) * 2
    if v < .2 + .1 * (1 - mid):
        return tone(s + 3)
    if v > .9 - .16 * mid * mid and s < 2:
        return tone(s)  # the light catches the rim
    if mid < .08 and v < .72 or abs(mid - .2 - v * .55) < .05 and .3 < v < .74:
        return tone(s + 2)
    return tone(s + 1 + (1 if v < .38 else 0))


def leaf(x, y, u, v, s):
    mid = abs(u - .5) * 2
    if mid < .1:
        return of(LEAF, max(0, s - 1))
    vein = abs((mid * 1.6 - v * 4) % 1) < .16
    return of(LEAF, s + 1 if vein else s + (0 if u < .5 else 1) * (1 if s < 2 else 0))


def feather(x, y, u, v, s):
    mid = abs(u - .5) * 2
    if mid < .1:
        return of(DOWN, 0)
    barb = (v * 26 + mid * 3.4) % 1
    if v > .74 - .1 * mid:
        return tone(1 + s + (1 if barb < .2 else 0))
    band = .5 < v + .05 * mid < .62 or .3 < v + .05 * mid < .36
    if band:
        return of(DOWN, 3 if barb > .15 else 2)
    return of(DOWN, s + (1 if barb < .22 else 0) + (1 if u > .5 and s < 1 else 0))


def bead(ramp):
    def paint(x, y, u, v, s):
        if s < 2 and .3 < v < .5 and .2 < (u * 2) % 1 < .6:
            return of(ramp, 0)
        return of(ramp, 1 + s + (1 if v > .7 else 0))
    return paint


def bell(x, y, u, v, s):
    if .52 < v < .62:
        return of(GOLD, 0 if s < 2 else 1)  # the raised band
    if .62 <= v < .68:
        return of(GOLD, 3)
    if v > .8 and (u * 2) % 1 < .3:
        return INK + (255,)  # the slit
    if s < 2 and .2 < v < .42 and .15 < (u * 2) % 1 < .5:
        return of(GOLD, 0)
    return of(GOLD, 1 + s)


def cord(x, y, u, v, s):
    return tone(s + (3 if (x + y) % 4 == 0 else 1 if (x + y) % 4 < 3 else 2))


def horn(x, y, u, v, s):                     # bone with rings, the tip in the chosen colour
    ring = math.sin(v * 46) > .62 and v < .72
    if v > .8 - .05 * math.sin(u * 19):
        return tone(1 + s)
    if v > .66 and (x + y) % 2 == 0:
        return of(WHITE, 2 + (s > 1))
    return of(WHITE, s + (1 if ring else 0) + (1 if v < .1 else 0))


def fur(x, y, u, v, s):
    edge = min(u, 1 - u)
    hair = math.sin(u * 40 + math.sin(v * 11) * 2)
    return tone(s + (0 if v > .55 and hair > .3 else 1) + (1 if edge < .1 or hair < -.82 else 0))


PINK = [(255, 224, 216), (240, 178, 172), (208, 130, 130), (150, 84, 92)]


def ear(x, y, u, v, s):
    return of(PINK, (0 if .3 < u < .62 and v > .25 else 1) + (1 if s > 1 or v < .2 else 0))


def china(x, y, u, v, s):                    # lacquered white
    if s < 2 and .2 < u < .32:
        return of(WHITE, 0)
    return of(WHITE, min(2, s))


def fox(x, y, u, v, s):                      # the mask's face: brow at v 0, chin at 1
    a = abs(u - .5) * 2
    eye = .30 < v < .46 and .22 < a < .78 and abs(v - .40 + (a - .22) * .17) < .035 + .03 * math.sin((a - .22) / .56 * math.pi)
    if eye:
        return INK + (255,)
    lid = .24 < v < .5 and .18 < a < .9 and abs(v - .33 + (a - .2) * .2) < .022
    brow = .12 < v < .26 and .2 < a < .62 and abs(v - .2 + (a - .4) ** 2 * .6) < .03
    drop = a < .16 and .05 < v < .22 and a < .16 * math.sin((v - .05) / .17 * math.pi)
    whisk = .55 < v < .8 and a > .42 and min(abs(v - .58 - (a - .4) * .1), abs(v - .68 - (a - .4) * .02)) < .018
    if lid or brow or drop or whisk:
        return tone(1 + s)
    if v > .93:
        return of(WHITE, 2)
    return of(WHITE, min(2, (0 if a < .6 else 1) + (1 if s > 1 else 0)))


def glass(x, y, u, v, s):
    k = (u * 2 + v) % 1
    if .2 < k < .34 and v < .8:
        return (226, 244, 248, 255)
    return [(118, 176, 196, 255), (74, 128, 156, 255), (46, 84, 112, 255)][min(2, s + (1 if v < .3 else 0))]


def strap(x, y, u, v, s):                    # black rubber and leather
    return [(74, 70, 82, 255), (50, 46, 58, 255), (32, 28, 38, 255), (24, 20, 28, 255)][min(3, s + (1 if min(u, 1 - u) < .14 else 0))]


def petal_white(x, y, u, v, s):
    mid = abs(u - .5) * 2
    return of(WHITE, min(3, s + (2 if v < .2 else 1 if mid < .1 and v < .7 else 0)))


CELLS = {
    "horn": Cell(10, 44, horn), "fur": Cell(18, 24, fur), "ear": Cell(10, 14, ear), "down": Cell(6, 14, plain(DOWN)), "china": Cell(10, 14, china),
    "fox": Cell(30, 36, fox), "glass": Cell(16, 10, glass), "strap": Cell(10, 12, strap), "petal_white": Cell(12, 14, petal_white),
    "cloth": Cell(18, 40, cloth), "wrap": Cell(16, 40, wrap), "gold": Cell(8, 8, shiny(GOLD)), "steel": Cell(8, 24, shiny(STEEL)),
    "lacquer": Cell(8, 40, lacquer), "wood": Cell(10, 40, wood), "petal": Cell(18, 20, petal), "leaf": Cell(14, 20, leaf),
    "feather": Cell(16, 48, feather), "bead": Cell(12, 8, bead(TONE)), "bead_gold": Cell(12, 8, bead(GOLD)), "bead_wood": Cell(12, 8, bead(WOOD)),
    "bead_white": Cell(12, 8, bead(WHITE)), "bell": Cell(20, 16, bell), "cord": Cell(4, 24, cord), "stamen": Cell(6, 6, plain(YOLK)),
    "ink": Cell(4, 4, lambda x, y, u, v, s: INK + (255,)),
}


def paint():
    img = np.zeros((H, W, 4), np.uint8)
    places, x, y, row = {}, 0, 0, 0
    for name, c in sorted(CELLS.items(), key=lambda kv: -kv[1].h):
        steps = 1 if name == "ink" else 3
        wide = (c.w + 1) * steps
        if x + wide > W:
            x, y, row = 0, y + row + 1, 0
        places[name] = [x, y, c.w, c.h]
        for s in range(steps):
            for j in range(c.h):
                for i in range(c.w):
                    img[y + j, x + s * (c.w + 1) + i] = c.paint(i, j, (i + .5) / c.w, (j + .5) / c.h, s)
        x += wide
        row = max(row, c.h)
        assert y + row <= H, name
    return img, places


def tied():
    """Where every hairstyle is tied: at (the middle), to (the way the hair leaves), r (how thick it is there), bun."""
    #            the middle of the tie, the way the hair leaves it, a bun?
    ties = {
        "ponytail": [((0, -4.2, 5.5), (0, -.1, 1), 0)], "high_ponytail": [((0, -8.9, 4.3), (0, -.55, .85), 0)],
        "side_ponytail": [((5.4, -5.2, 2.3), (1, -.05, .1), 0)], "spiky_tail": [((0, -9.2, 3.8), (0, -.7, .7), 0)],
        "locs_tied": [((0, -6.1, 5.6), (0, -.1, 1), 0)], "half_up": [((0, -7.0, 5.3), (0, -.1, 1), 0)],
        "twin_tails": [((-5.1, -6.6, 2.5), (-1, -.05, .1), 0), ((5.1, -6.6, 2.5), (1, -.05, .1), 0)],
        "rat_tail": [((.6, -.9, 4.9), (0, 1, .2), 0)], "ronin": [((0, 1.1, 3.8), (0, 1, .1), 0)],
        "braid": [((0, -2.2, 5.3), (0, 1, .1), 0)], "side_braid": [((4.7, -.8, 1.4), (0, 1, -.2), 0)],
        "twin_braids": [((-4.9, -1.0, .8), (0, 1, -.2), 0), ((4.9, -1.0, .8), (0, 1, -.2), 0)],
        "bun": [((0, -5.4, 5.3), (0, -.25, 1), 1)], "topknot": [((0, -9.1, 1.6), (0, -1, .15), 1)],
        "low_bun": [((0, -2.6, 5.0), (0, .45, 1), 1)], "low_tail": [((0, -2.7, 5.0), (0, .1, 1), 0)],
        "low_tails": [((-3.7, -1.3, 3.9), (-.3, 1, .5), 0), ((3.7, -1.3, 3.9), (.3, 1, .5), 0)],
        "bound_long": [((0, 6.0, 3.1), (0, 1, 0), 0)], "half_knot": [((0, -9.3, 2.4), (0, -1, 0), 1)],
        "samurai_tail": [((0, -9.3, 3.3), (0, -1, .7), 0)],
        "looped_braids": [((-5.2, -3.3, 1.7), (0, 1, 0), 0), ((5.2, -3.3, 1.7), (0, 1, 0), 0)],
        "ringlets": [((-4.7, -4.8, -3.0), (0, 1, 0), 0), ((4.7, -4.8, -3.0), (0, 1, 0), 0)],
        "four_tails": [((-4.3, -7.0, 2.2), (-1, -.7, .55), 0), ((4.3, -7.0, 2.2), (1, -.7, .55), 0), ((-3.4, -2.2, 4.6), (-.9, .55, .9), 0), ((3.4, -2.2, 4.6), (.9, .55, .9), 0)],
        "twin_buns": [((-4.1, -8.7, 1.7), (-.6, -.8, .1), 1), ((4.1, -8.7, 1.7), (.6, -.8, .1), 1)],
    }
    out = {}
    styles = {}
    for f in glob.glob(os.path.join(ASSETS, "hair/styles/*.json")):
        d = json.load(open(f))
        styles[d["id"]] = d
    for name, knots in ties.items():
        locks = styles[name]["locks"]
        written = []
        for at, to, bun in knots:
            to = np.array(to, float) / np.linalg.norm(to)
            near = [np.array(p) for l in locks for p in l["p"] if not l.get("front")]
            if bun:
                own = [np.array(p) for l in locks if l.get("c") and np.linalg.norm(np.array(l["c"]) - at) < 1 for p in l["p"]]
                lift = np.array([(p - at) @ to for p in own])
                off = np.array([np.linalg.norm(p - at - to * ((p - at) @ to)) for p in own])
                r = float(np.percentile(off, 85)) + .35
                at = np.array(at) + to * float(lift.min() * .5 + lift.max() * .5)  # the middle of the ball as it is drawn
            else:
                ring = [(np.array(p), l["w"]) for l in locks if l.get("c") and np.linalg.norm(np.array(l["c"]) - at) < 1.6 for p in l["p"]]
                off = [p - at for p in near]
                r = max([float(np.linalg.norm(o - to * (o @ to))) for o in off if abs(o @ to) < .8 and np.linalg.norm(o) < 2.2] or [1.0]) + .3
                r = min(r, 1.6)
                if ring:  # the tie gen_hair.py drew there
                    r = float(np.mean([np.linalg.norm(p - at - to * ((p - at) @ to)) + w * .25 for p, w in ring])) + .2
            written.append({"at": [round(float(v), 2) for v in at], "to": [round(float(v), 3) for v in to], "r": round(r, 2), **({"bun": True} if bun else {})})
        out[name] = written
    for name, d in styles.items():
        if d.get("style") in out:
            out[name] = out[d["style"]]
    return dict(sorted(out.items()))


def preview(img, path):
    import colorsys
    base = np.array((184, 38, 31)) / 255
    tones = [tuple(int(255 * min(1, c * k + a)) for c in base) for k, a in ((.75, .45), (1, 0), (.68, 0), (.4, .02), (.12, .03))]
    out = img.copy()
    for y in range(H):
        for x in range(W):
            if img[y, x, 3] == 254:
                out[y, x] = tones[img[y, x, 0]] + (255,)
    Image.fromarray(out).resize((W * 5, H * 5), Image.NEAREST).save(path)


if __name__ == "__main__":
    img, places = paint()
    Image.fromarray(img).save(os.path.join(ASSETS, "textures/entity/hair/ornaments.png"))
    json.dump({"w": W, "h": H, "cells": places}, open(os.path.join(ASSETS, "hair/ornaments.json"), "w"), indent=1)
    knots = tied()
    with open(os.path.join(ASSETS, "hair/knots.json"), "w") as f:
        f.write("{\n" + ",\n".join(f" {json.dumps(k)}: {json.dumps(v)}" for k, v in knots.items()) + "\n}\n")
    if "--preview" in sys.argv:
        preview(img, sys.argv[-1])
    for k, v in knots.items():
        print(k, v)
