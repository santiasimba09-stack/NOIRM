#!/usr/bin/env python3
"""Twelve pictures out of somebody's past (docs/WAVE_RINNEGAN_2.md): what a hand on a head finds, painted over the page as it is written.
The same brush as the dreams of the wheel (tools/eyegen/gen_wheel.py).

Writes src/main/resources/assets/noirm/textures/gui/eyes/past.png: 4 x 3 pictures of 256 px, white with alpha.
Ninja have 0-7, villagers 6-9 and 2, animals 10 and 11 (rinnegan/RinneMinds#picture).

    python3 tools/rinnegen/gen_past.py [preview.png]
"""
import os
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "eyegen"))
from gen_wheel import Ink, ground, ROOT, SIZE  # noqa: E402

OUT = os.path.join(ROOT, "src/main/resources/assets/noirm/textures/gui/eyes/past.png")


def person(i, x, y, h, lean=0.0, arm=None):
    """Somebody standing, as three strokes: h tall, feet at y."""
    top = y - h
    i.fill([(x - h * .12 + lean * .7, top + h * .24), (x + h * .12 + lean * .7, top + h * .24), (x + h * .17, y - h * .04), (x - h * .17, y - h * .04)])
    i.dot(x + lean, top + h * .11, h * .10)
    i.stroke((x - h * .07, y - h * .08, h * .035), (x - h * .08, y, h * .045)).stroke((x + h * .07, y - h * .08, h * .035), (x + h * .08, y, h * .045))
    if arm:
        i.stroke((x + lean * .7, top + h * .30, h * .045), ((x + arm[0]) / 2, (top + h * .30 + arm[1]) / 2 + h * .03, h * .035), (arm[0], arm[1], h * .03))
    return i


def burning():  # the house, that night
    i = ground(Ink(101), 86)
    i.stroke((26, 86, 1.6), (26, 56, 1.4)).stroke((66, 86, 1.6), (65, 58, 1.4)).stroke((26, 70, .8), (66, 71, .7))
    i.stroke((16, 58, 1.0), (30, 48, 2.6), (47, 34, 3.2)).stroke((47, 34, 3.2), (62, 47, 2.4), (75, 59, .8))
    for x, w, h in ((36, 5, 34), (47, 7, 50), (58, 5, 38), (28, 3, 20), (68, 3, 22)):
        i.fill([(x - w, 66), (x - w * .8, 66 - h * .5), (x + w * .1, 66 - h), (x + w * .5, 66 - h * .55), (x + w, 66)], tone=.8)
        i.cut((x, 64, w * .32), (x + w * .1, 66 - h * .32, .3))
    i.wash((44, 20, 7), (56, 9, 10), (78, 4, 9), tone=.42)
    i.stroke((50, 14, 1.8), (60, 8, 1.4), (76, 8, .3), dry=1)
    person(i, 86, 86, 14)
    return i.splash(48, 26, 26, 30)


def grave():  # a sword stands where somebody lies
    i = ground(Ink(102), 82)
    i.fill([(24, 82), (32, 73), (50, 69), (68, 74), (77, 82)], tone=.9).cut((34, 78, .4), (50, 74, .5), (66, 79, .3))
    i.stroke((50, 74, 1.7), (50.5, 44, 1.6), (51, 25, 1.3)).cut((50.3, 70, .28), (51, 46, .28))
    i.stroke((41, 42, 1.5), (51, 40.5, 2.0), (61, 41, 1.2)).dot(51.3, 23, 2.0)
    i.stroke((52, 45, 1.0), (63, 48, 1.6), (72, 43, 1.9), (84, 49, .5), dry=.8)       # the band, tied to the hilt
    i.stroke((52, 46, .8), (62, 54, 1.3), (75, 53, .3), dry=.8)
    for x in (18, 22, 83, 88):
        i.stroke((x, 83, .6), (x + 1, 77, .5), (x + 4, 72, .1))
    i.wash((14, 30, 5), (30, 22, 7), (48, 14, 4), tone=.2)
    return i


def two():  # a big hand and a small one
    i = ground(Ink(103), 88)
    person(i, 40, 88, 58, arm=(56, 62)).cut((38, 50, .5), (39, 68, .6), (36, 82, .3))
    person(i, 66, 88, 32, arm=(57, 63))
    i.stroke((30, 42, 1.0), (24, 56, 1.3), (27, 66, .6))
    i.wash((74, 22, 9), (76, 22, 9), tone=.3)
    i.stroke((66, 21, 1.0), (75, 12, 1.2), (85, 20, 1.2), (80, 31, 1.0), (69, 30, .4))       # an evening sun
    i.stroke((44, 89, .4), (60, 95, .9), (86, 98, 1.6), dry=.8)
    return i


def fire():  # three round a fire
    i = ground(Ink(104), 84)
    for x, s in ((22, 1), (77, -1)):
        i.fill([(x - 7 * s, 84), (x - 6 * s, 66), (x + 1 * s, 58), (x + 7 * s, 68), (x + 12 * s, 84)])
        i.dot(x + 1 * s, 52, 5.6).stroke((x + 3 * s, 68, 1.7), (x + 13 * s, 70, 1.3), (x + 17 * s, 74, .8))
    i.fill([(43, 74), (45, 60), (50, 54), (56, 60), (58, 74)], tone=.7).dot(50.5, 49, 4.8, tone=.75)
    i.stroke((40, 85, 1.5), (62, 80, 1.3)).stroke((41, 80, 1.3), (62, 85, 1.5))
    i.cut((50, 82, 4.4), (51, 72, 2.6), (50, 62, .5))
    i.stroke((45, 82, 1.0), (43, 74, 1.3), (49, 68, .9), (51, 60, .2)).stroke((57, 82, 1.0), (59, 75, 1.2), (54, 70, .8), (52, 64, .2))
    for x, y in ((14, 18), (30, 10), (48, 20), (66, 9), (84, 22), (75, 33), (24, 32)):
        i.dot(x, y, .8)
    i.stroke((52, 52, .5), (55, 42, .9), (50, 32, .7), (54, 22, .1), dry=.8)
    return i


def bridge():  # somebody waits in the rain
    i = Ink(105)
    i.stroke((8, 74, 1.4), (30, 63, 2.6), (54, 60, 2.8), (78, 64, 2.4), (94, 73, 1.2))
    i.stroke((8, 62, .8), (30, 50, 1.1), (54, 47, 1.2), (78, 51, 1.0), (94, 60, .6))
    for x, a, b in ((20, 55, 68), (37, 49, 61), (54, 47, 60), (71, 50, 62), (86, 56, 68)):
        i.stroke((x, a - 2, 1.0), (x, b, 1.1))
    i.stroke((26, 65, 2.0), (25, 84, 2.4)).stroke((76, 64, 2.0), (77, 84, 2.4))
    i.stroke((10, 86, .5), (40, 88, 1.3), (70, 86, .3), dry=.9).stroke((34, 93, .4), (62, 94, 1.1), (92, 91, .2), dry=.9)
    person(i, 46, 59, 24)
    i.fill([(31, 35), (37, 27), (46, 24), (55, 27), (61, 35), (46, 32.5)]).stroke((46, 26, .7), (47, 45, .6))
    rng = np.random.default_rng(5)
    for _ in range(34):
        x, y = rng.uniform(4, 98), rng.uniform(2, 70)
        i.stroke((x, y, .12), (x - 1.2, y + 5, .30), (x - 2.2, y + 9, .05))
    return i


def band():  # the plate, and a line through it
    i = Ink(106)
    i.fill([(26, 40), (50, 37), (75, 41), (76, 58), (51, 62), (25, 58)])
    i.cut((30, 44, .5), (50, 41.4, .5), (71, 45, .5)).cut((30, 55.5, .4), (51, 58.2, .5), (71, 55.5, .4))
    i.cut((22, 53, .5), (50, 49.5, 1.5), (80, 46, .4))
    for x, y in ((31, 50), (70, 51)):
        i.cut((x, y, 1.1), (x + .2, y, 1.1))
    i.stroke((26, 48, 4.8), (15, 45, 4.4), (8, 53, 3.6), (4, 70, 1.0), dry=.9)
    i.stroke((75, 49, 4.8), (86, 47, 4.6), (92, 60, 4.0), (88, 82, 1.2), dry=.9)
    i.stroke((86, 54, 3.0), (80, 70, 2.8), (83, 90, .5), dry=1)
    return i.splash(56, 72, 22, 16)


def swing():  # a tree, and a swing nobody sits on
    i = ground(Ink(107), 87)
    i.stroke((24, 88, 5.4), (26, 66, 3.6), (24, 44, 3.2), (30, 28, 2.0)).stroke((25, 48, 2.4), (44, 34, 2.2), (68, 31, 1.7), (84, 34, .5))
    i.stroke((18, 88, 2.4), (12, 89, .6)).stroke((29, 87, 2.4), (37, 89, .5)).cut((25, 84, .5), (26.5, 66, .6), (24.5, 50, .3))
    for x, y, r in ((18, 24, 11), (34, 15, 12), (52, 20, 11), (70, 23, 9), (10, 36, 7), (84, 29, 6)):
        i.wash((x, y, r * .75), (x + 2, y, r * .75), tone=.55).splash(x, y, 26, r)
    i.stroke((56, 33, .45), (62, 54, .45), (67, 72, .45)).stroke((68, 32, .45), (74, 52, .45), (79, 69, .45))
    i.stroke((64, 73.5, 1.4), (73, 71, 1.5), (82, 68, 1.3))
    i.stroke((60, 84, .3), (70, 86, .7), (82, 84, .1))
    return i


def pot():  # it smelled like this
    i = Ink(108)
    i.fill([(26, 56), (74, 56), (72, 74), (62, 83), (38, 83), (28, 74)]).cut((32, 62, .5), (34, 73, .7), (41, 79, .3))
    i.stroke((22, 55, 1.8), (50, 53.4, 2.3), (78, 55, 1.6)).stroke((27, 60, 1.5), (19, 63, 1.4), (24, 69, 1.0)).stroke((73, 60, 1.5), (81, 63, 1.4), (76, 69, 1.0))
    i.stroke((66, 54, 1.2), (77, 36, 1.1), (84, 24, 1.9))
    for x, s in ((37, 1), (49, -1), (59, 1)):
        i.stroke((x, 48, .5), (x + 5 * s, 39, 1.4), (x - 3 * s, 28, 1.3), (x + 3 * s, 14, .1), dry=.7)
    for x in (34, 44, 54, 64):
        i.stroke((x, 94, .9), (x - 3, 90, 1.3), (x + 1, 86, .2))
    return i.stroke((22, 95, 1.2), (50, 96, 1.6), (80, 95, 1.0), dry=.4)


def field():  # rows, a hat, a sun
    i = Ink(109)
    i.wash((74, 24, 9), (75, 24, 9), tone=.55).stroke((63, 24, .6), (72, 13, .9), (85, 20, 1.0), (82, 33, .8), (68, 35, .2))
    for k in range(5):
        y = 62 + k * 8.5
        i.stroke((4 + k, y + 3, .4), (40, y - 1, 1.0 + k * .25), (96, y + 2 - k, .3), dry=.6)
        for x in range(10, 96, 9 - k // 2):
            i.stroke((x + k, y + 1, .5), (x + k + 1, y - 3 - k * .5, .4), (x + k + 3, y - 5 - k * .7, .1))
    i.fill([(33, 46), (47, 44), (52, 60), (50, 76), (30, 76), (30, 60)])
    i.fill([(24, 42), (32, 33), (41, 28), (50, 33), (59, 41), (41, 39.5)]).stroke((44, 52, 2.0), (56, 58, 1.7), (64, 56, 1.2))
    return i.stroke((70, 34, .9), (62, 58, .9), (53, 82, .9)).stroke((71, 34, 1.7), (80, 38, 1.4), (83, 44, .4))


def cart():  # everything they owned
    i = ground(Ink(110), 86)
    i.stroke((44, 74, 11.5), (44.3, 74, 11.5)).cut((44, 74, 9.4), (44.3, 74, 9.4)).dot(44, 74, 2.2)
    for a in range(0, 360, 45):
        i.stroke((44, 74, .7), (44 + 10 * np.cos(np.radians(a)), 74 + 10 * np.sin(np.radians(a)), .6))
    i.stroke((20, 60, 1.6), (50, 59, 2.0), (90, 66, 1.0)).stroke((20, 60, 1.4), (19, 49, 1.2)).stroke((67, 60, 1.4), (67, 49, 1.2))
    i.fill([(21, 59), (22, 40), (36, 34), (42, 44), (44, 59)], tone=.85).fill([(42, 59), (43, 38), (58, 30), (66, 40), (66, 59)])
    i.cut((24, 47, .5), (32, 45, .5), (41, 48, .3)).cut((45, 44, .4), (56, 42, .6), (65, 46, .3)).cut((55, 32, .4), (55, 44, .5), (53, 58, .3))
    i.stroke((58, 29, 1.2), (63, 20, .8), (61, 13, 1.7))
    person(i, 87, 86, 32, lean=5, arm=(78, 65))
    return i


def den():  # the mother, and the smallest of them
    i = ground(Ink(111), 86)

    def fox(x, y, h, way):
        i.fill([(x, y - h * .62), (x + way * h * .20, y - h * .34), (x + way * h * .24, y), (x - way * h * .20, y), (x - way * h * .24, y - h * .28)])       # it sits
        i.fill([(x + way * h * .30, y - h * .66), (x + way * h * .10, y - h * .58), (x - way * h * .16, y - h * .66), (x - way * h * .12, y - h * .84), (x + way * h * .08, y - h * .84)])
        i.stroke((x - way * h * .10, y - h * .80, h * .05), (x - way * h * .13, y - h * .99, h * .008)).stroke((x + way * h * .05, y - h * .81, h * .05), (x + way * h * .06, y - h, h * .008))
        i.stroke((x - way * h * .18, y - h * .04, h * .05), (x - way * h * .42, y - h * .05, h * .085), (x - way * h * .56, y - h * .24, h * .075), (x - way * h * .50, y - h * .42, h * .01))
        i.cut((x + way * h * .06, y - h * .70, h * .012), (x + way * h * .12, y - h * .69, h * .012))
        i.cut((x + way * h * .12, y - h * .40, h * .012), (x + way * h * .10, y - h * .06, h * .012))

    fox(38, 86, 58, 1)
    fox(70, 86, 30, -1)
    for x, y in ((14, 20), (28, 12), (62, 10), (80, 22), (90, 9), (74, 38)):
        i.dot(x, y, .7)
    return i


def moon():  # grass at night
    i = Ink(112)
    i.stroke((62, 32, 15), (62.3, 32, 15), tone=.18).stroke((47, 34, .5), (56, 18, 1.2), (74, 21, 1.4), (76, 40, 1.2), (60, 47, .3))
    rng = np.random.default_rng(12)
    for _ in range(46):
        x, h, b = rng.uniform(4, 96), rng.uniform(14, 44), rng.uniform(-3, 13)
        i.stroke((x, 96, rng.uniform(.6, 1.2)), (x + b * .3, 96 - h * .6, .7), (x + b, 96 - h, .08))
    i.stroke((16, 26, .4), (22, 22, .9), (27, 25, .3)).stroke((27, 25, .3), (32, 21, .9), (39, 24, .2))
    return i


ALL = [burning, grave, two, fire, bridge, band, swing, pot, field, cart, den, moon]


def main(argv):
    sheet = Image.new("L", (SIZE * 4, SIZE * 3), 0)
    for k, draw in enumerate(ALL):
        sheet.paste(draw().done(), (k % 4 * SIZE, k // 4 * SIZE))
    out = Image.new("RGBA", sheet.size, (255, 255, 255, 0))
    out.putalpha(sheet)
    out.save(OUT)
    print("wrote", os.path.relpath(OUT, ROOT))
    if argv:
        paper = Image.new("RGB", sheet.size, (0xF3, 0xE8, 0xCC))
        paper.paste(Image.new("RGB", sheet.size, (0x1C, 0x14, 0x20)), mask=sheet)
        paper.save(argv[0])


if __name__ == "__main__":
    main(sys.argv[1:])
