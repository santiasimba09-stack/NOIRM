#!/usr/bin/env python3
"""The signs of the seven paths and their powers (docs/WAVE_RINNEGAN_2.md): brush drawings, bold enough to be read at 14 pixels, on the
path bar, the wheel and the pages of the Rinnegan's own screen. Same brush as gen_wheel.py.

Writes src/main/resources/assets/noirm/textures/gui/eyes/signs.png: 8 x 4 signs of 128 px, white with alpha (client/rinnegan/Signs).

    python3 tools/eyegen/gen_signs.py [preview.png]
"""
import math
import os
import sys

from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from gen_wheel import Ink, ROOT  # noqa: E402

OUT = os.path.join(ROOT, "src/main/resources/assets/noirm/textures/gui/eyes/signs.png")
CELL = 128


def ring(i, x, y, r, w, a0=0.0, a1=360.0, dry=0.0):
    n = max(4, int((a1 - a0) / 24))
    return i.stroke(*[(x + r * math.cos(math.radians(a0 + (a1 - a0) * k / n)), y + r * math.sin(math.radians(a0 + (a1 - a0) * k / n)),
                       w * (0.75 + 0.35 * math.sin(math.pi * k / n))) for k in range(n + 1)], dry=dry)


def hand(i, x=50, y=54, s=1.0):
    p = lambda a, b, w: (x + (a - 50) * s, y + (b - 54) * s, w * s)
    i.fill([p(34, 52, 0)[:2], p(40, 46, 0)[:2], p(62, 46, 0)[:2], p(68, 54, 0)[:2], p(65, 78, 0)[:2], p(56, 88, 0)[:2], p(44, 88, 0)[:2], p(36, 76, 0)[:2]])
    for a, top, lean in ((38, 20, -5), (47, 11, -1), (56, 13, 3), (65, 22, 8)):
        i.stroke(p(a, 54, 4.6), p(a + lean * 0.5, (54 + top) / 2, 4.4), p(a + lean, top, 3.3))
    i.stroke(p(37, 74, 5.0), p(24, 62, 4.6), p(16, 48, 3.2))
    return i


def palm():
    return hand(Ink(101))


def arms():
    i = Ink(102)
    i.dot(50, 24, 9).stroke((50, 36, 8), (50, 60, 9), (50, 84, 5))
    for sx in (-1, 1):
        i.stroke((50 + sx * 6, 42, 4.6), (50 + sx * 24, 34, 4.2), (50 + sx * 36, 14, 3.2))
        i.stroke((50 + sx * 6, 50, 4.6), (50 + sx * 30, 52, 4.2), (50 + sx * 44, 38, 3.0))
        i.stroke((50 + sx * 6, 60, 4.6), (50 + sx * 26, 72, 4.2), (50 + sx * 42, 70, 3.0))
    return i


def paw():
    i = Ink(103)
    i.fill([(30, 72), (36, 56), (50, 49), (64, 56), (70, 72), (62, 86), (50, 82), (38, 86)])
    for x, y, r in ((22, 48, 8), (39, 30, 9), (61, 30, 9), (78, 48, 8)):
        i.dot(x, y, r)
    for x, y, dx in ((18, 34, -3), (37, 14, -1), (63, 14, 1), (82, 34, 3)):
        i.stroke((x, y, 2.6), (x + dx, y - 9, 0.4))
    return i


def mouth():
    i = Ink(104)
    i.fill([(6, 50), (26, 26), (50, 20), (74, 26), (94, 50), (74, 76), (50, 84), (26, 76)])
    i.cut((18, 50, 1), (32, 42, 7), (50, 40, 11), (68, 42, 7), (82, 50, 1)).cut((18, 50, 1), (32, 58, 7), (50, 60, 11), (68, 58, 7), (82, 50, 1))
    for x, h in ((30, 10), (42, 14), (56, 14), (69, 10)):
        i.stroke((x, 32, 4.4), (x + 1, 32 + h, 0.4)).stroke((x + 2, 68, 4.4), (x + 1, 68 - h, 0.4))
    return i


def mind():
    i = Ink(105)
    i.fill([(30, 60), (22, 40), (30, 20), (50, 10), (72, 18), (80, 38), (74, 56), (62, 66), (62, 80), (40, 82), (40, 70)])
    i.cut((52, 38, 13), (52.2, 38, 13))
    ring(i, 52, 38, 8.5, 1.9)
    return i.dot(52, 38, 3)


def a_bell(i, x=50, y=50, s=1.0):
    p = lambda a, b: (x + (a - 50) * s, y + (b - 50) * s)
    i.fill([p(34, 26), p(42, 17), p(58, 17), p(66, 26), p(69, 54), p(78, 74), p(22, 74), p(31, 54)])
    i.stroke((*p(18, 77), 3.4 * s), (*p(50, 79), 4.2 * s), (*p(82, 77), 3.4 * s))
    ring(i, *p(50, 11), 6 * s, 2.4 * s)
    i.cut((*p(33, 40), 1.3 * s), (*p(50, 42), 1.5 * s), (*p(67, 40), 1.3 * s))
    return i.cut((*p(28, 62), 1.2 * s), (*p(50, 64), 1.4 * s), (*p(72, 62), 1.2 * s))


def bell():
    return a_bell(Ink(106)).dot(50, 88, 5)


def rod():
    i = Ink(107)
    i.stroke((82, 10, 1.0), (60, 36, 5.2), (36, 64, 5.6), (14, 92, 1.0))
    i.stroke((24, 20, 0.6), (36, 40, 3.2), (42, 52, 3.0)).stroke((78, 84, 0.6), (66, 66, 3.2), (58, 54, 3.0))
    return i


def shadows():
    i = Ink(108)
    for x, y, t in ((22, 44, 0.45), (78, 44, 0.45)):
        i.dot(x, y - 22, 8, t).stroke((x, y - 8, 9), (x, y + 14, 8), (x, y + 38, 5), tone=t)
    return i.dot(50, 22, 10).stroke((50, 38, 11), (50, 62, 10), (50, 88, 6)).cut((46, 21, 1.6), (46.3, 21, 1.6)).cut((54, 21, 1.6), (54.3, 21, 1.6))


def star():
    i = Ink(109)
    i.dot(36, 66, 21).splash(36, 66, 14, 30)
    for a, b, w in (((52, 46), (92, 8), 6), ((44, 42), (70, 8), 3.6), ((58, 58), (94, 34), 3.6)):
        i.stroke((*a, w), ((a[0] + b[0]) / 2, (a[1] + b[1]) / 2, w * 0.7), (*b, 0.3), dry=0.5)
    return i.cut((30, 60, 4), (30.3, 60, 4)).cut((42, 74, 2.6), (42.3, 74, 2.6))


def trade():
    i = Ink(110)
    i.stroke((14, 58, 1), (26, 26, 5), (56, 20, 5.4), (78, 34, 3.6)).stroke((86, 42, 0.4), (76, 32, 6.2), (62, 40, 0.4)).stroke((82, 18, 0.4), (79, 34, 4))
    i.stroke((86, 48, 1), (74, 78, 5), (44, 82, 5.4), (22, 68, 3.6)).stroke((14, 60, 0.4), (24, 70, 6.2), (38, 62, 0.4)).stroke((18, 84, 0.4), (21, 68, 4))
    return i


def door():
    i = Ink(111)
    ring(i, 50, 50, 38, 5.4, -100, 236, 0.3)
    ring(i, 50, 50, 25, 3.6, 40, 380)
    return ring(i, 50, 50, 13, 3.0, 160, 500).dot(50, 50, 4)


def push():
    i = hand(Ink(112), 34, 54, 0.72)
    for r, w in ((44, 3.6), (56, 3.0), (68, 2.2)):
        ring(i, 24, 52, r, w, -38, 38)
    return i


def great():
    i = Ink(113)
    ring(i, 50, 50, 42, 5.6, 10, 380, 0.4)
    ring(i, 50, 50, 28, 4.2, 100, 455)
    ring(i, 50, 50, 15, 3.4, -30, 325)
    i.dot(50, 50, 5.4)
    for k in range(8):
        a = math.radians(k * 45 + 22)
        i.stroke((50 + 34 * math.cos(a), 50 + 34 * math.sin(a), 2.8), (50 + 49 * math.cos(a), 50 + 49 * math.sin(a), 0.3))
    return i


def pull():
    i = hand(Ink(114), 72, 52, 0.70)
    for y, x in ((26, 8), (50, 2), (74, 8)):
        i.stroke((x, y, 0.4), (x + 18, 50 + (y - 50) * 0.7, 3.4), (x + 36, 50 + (y - 50) * 0.4, 2.0)).stroke((x + 28, 50 + (y - 50) * 0.45 - 8, 0.4), (x + 38, 50 + (y - 50) * 0.38, 3.0), (x + 28, 50 + (y - 50) * 0.45 + 8, 0.4))
    return i


def moon():
    i = Ink(115)
    i.dot(50, 38, 27).cut((40, 30, 5), (40.3, 30, 5)).cut((58, 44, 7), (58.3, 44, 7)).cut((46, 54, 3), (46.3, 54, 3))
    for x, y, h in ((22, 84, 10), (38, 90, 14), (58, 88, 12), (76, 84, 10)):
        i.stroke((x, y, 4.0), (x + (50 - x) * 0.12, y - h, 1.0))
    return i


def opened():
    i = Ink(116)
    for sx in (-1, 1):
        i.stroke((50 + sx * 3, 56, 5.4), (50 + sx * 24, 40, 5.0), (50 + sx * 26, 14, 3.6))
        i.stroke((50 + sx * 3, 62, 5.4), (50 + sx * 34, 66, 5.0), (50 + sx * 46, 44, 3.4))
        i.dot(50 + sx * 26, 11, 6).dot(50 + sx * 46, 40, 6)
    return i.dot(50, 60, 9)


def beam():
    i = Ink(117)
    for y in (32, 44, 58, 70):
        i.stroke((6, y, 4), (26, 50 + (y - 50) * 0.5, 4), (40, 51, 3))
    i.stroke((36, 51, 5), (60, 51, 10), (97, 51, 14))
    return i.cut((50, 51, 0.4), (74, 51, 3.2), (99, 51, 5))


def called():
    i = Ink(118)
    ring(i, 50, 62, 40, 4.4, 200, 520, 0.4)
    i.fill([(38, 68), (42, 58), (50, 54), (58, 58), (62, 68), (56, 76), (50, 74), (44, 76)])
    for x, y, r in ((33, 53, 5), (44, 43, 5.4), (56, 43, 5.4), (67, 53, 5)):
        i.dot(x, y, r)
    for x in (24, 50, 76):
        i.stroke((x, 24, 3.0), (x, 4, 0.4))
    return i


def eye():
    i = Ink(119)
    i.fill([(4, 52), (26, 30), (50, 22), (76, 30), (96, 50), (74, 70), (50, 78), (26, 72)])
    i.cut((50, 50, 20), (50.3, 50, 20))
    ring(i, 50, 50, 14.5, 2.8)
    return i.dot(50, 50, 7)


def drink():
    i = Ink(120)
    for k in range(5):
        a0 = k * 72
        i.stroke(*[(50 + r * math.cos(math.radians(a0 + t)), 50 + r * math.sin(math.radians(a0 + t)), w) for r, t, w in ((46, 0, 0.6), (36, 34, 4.4), (24, 72, 4.6), (13, 120, 3.0))])
    return i.dot(50, 50, 8)


def give():
    i = Ink(121)
    i.dot(50, 50, 12)
    for k in range(9):
        a, far = math.radians(k * 40), 46 if k % 2 else 38
        i.stroke((50 + 17 * math.cos(a), 50 + 17 * math.sin(a), 4.8), (50 + 28 * math.cos(a + 0.12), 50 + 28 * math.sin(a + 0.12), 3.6), (50 + far * math.cos(a), 50 + far * math.sin(a), 0.3))
    return i


def read():
    i = Ink(122)
    i.fill([(34, 90), (26, 68), (34, 48), (52, 42), (70, 48), (76, 66), (68, 80), (66, 92)])
    i.stroke((8, 14, 6), (30, 18, 6.4), (50, 26, 6.0)).stroke((44, 24, 4), (52, 36, 2.6)).stroke((52, 24, 4), (64, 34, 2.6)).stroke((54, 20, 4), (76, 28, 2.4))
    return i.cut((52, 66, 6), (52.3, 66, 6)).dot(52, 66, 2.4)


def soul():
    i = Ink(123)
    i.dot(30, 36, 9, 0.5).stroke((30, 50, 10), (30, 72, 9), (30, 92, 5), tone=0.5)
    i.dot(62, 20, 10).stroke((62, 34, 9), (56, 52, 8), (44, 64, 4), (34, 66, 0.6))
    return i.stroke((66, 34, 4), (82, 40, 3), (92, 30, 0.6)).cut((59, 19, 1.7), (59.3, 19, 1.7)).cut((66, 19, 1.7), (66.3, 19, 1.7))


def judged():
    i = a_bell(Ink(124), 50, 38, 0.82)
    i.stroke((50, 70, 3), (50, 74, 3)).dot(50, 80, 4.6).stroke((50, 84, 4.4), (50, 96, 3.0))
    return i.stroke((8, 16, 0.4), (8, 48, 2.8), (12, 70, 0.4)).stroke((92, 16, 0.4), (92, 48, 2.8), (88, 70, 0.4))


def warm():
    i = a_bell(Ink(125), 50, 52, 0.72)
    for k in range(9):
        a = math.radians(-180 + k * 22.5)
        i.stroke((50 + 38 * math.cos(a), 54 + 40 * math.sin(a), 2.8), (50 + 49 * math.cos(a), 54 + 52 * math.sin(a), 0.4))
    return i


def rods():
    i = Ink(126)
    i.dot(50, 22, 9).stroke((50, 38, 10), (50, 60, 10), (50, 90, 5))
    for a, b in (((8, 26), (68, 58)), ((92, 34), (34, 66)), ((14, 78), (72, 44))):
        i.cut((*a, 3.6), (*b, 3.6))
        i.stroke((*a, 0.8), ((a[0] + b[0]) / 2, (a[1] + b[1]) / 2, 2.4), (*b, 1.0))
    return i


def six():
    i = Ink(127)
    for x, y, s in ((18, 34, 0.7), (50, 26, 0.7), (82, 34, 0.7), (32, 62, 0.95), (68, 62, 0.95)):
        i.dot(x, y - 12 * s, 7 * s, 0.55 if s < 0.8 else 1).stroke((x, y, 8 * s), (x, y + 14 * s, 7 * s), (x, y + 30 * s, 4 * s), tone=0.55 if s < 0.8 else 1)
    return i.dot(50, 62, 7.4).stroke((50, 76, 8.6), (50, 88, 7.6), (50, 97, 5))


def wake():
    i = Ink(128)
    i.stroke((8, 84, 3.4), (30, 80, 6), (56, 80, 6), (72, 76, 3.0)).dot(84, 70, 7.6)
    for x in (24, 42, 60):
        i.stroke((x, 66, 0.6), (x + 5, 50, 3.0), (x - 2, 36, 2.6), (x + 4, 18, 0.4))
    return i.stroke((78, 54, 0.4), (84, 40, 2.4), (80, 26, 0.4))


def colossus():
    i = Ink(129)
    i.fill([(22, 96), (18, 62), (28, 40), (40, 34), (38, 20), (50, 10), (62, 20), (60, 34), (72, 40), (82, 62), (78, 96)])
    for sx in (-1, 1):
        i.stroke((50 + sx * 16, 38, 4), (50 + sx * 28, 22, 3), (50 + sx * 40, 16, 0.4)).stroke((50 + sx * 24, 46, 4), (50 + sx * 40, 36, 2.6), (50 + sx * 47, 22, 0.4))
    for y in (17, 22.5):
        i.cut((44, y, 1.3), (56, y, 1.3))
    for y in (52, 62, 72):
        i.cut((36, y, 0.6), (50, y + 3, 1.7), (64, y, 0.6))
    return i


def flight():
    i = Ink(130)
    i.dot(62, 18, 8.4).stroke((58, 30, 8.4), (48, 50, 8), (40, 64, 5)).stroke((42, 60, 4.6), (28, 74, 3.6), (20, 92, 0.6)).stroke((46, 62, 4.4), (42, 78, 3.4), (36, 94, 0.6))
    i.stroke((62, 34, 4.4), (80, 44, 3.6), (94, 38, 0.8)).stroke((52, 32, 4.4), (32, 30, 3.6), (18, 38, 0.8))
    return i.stroke((74, 66, 0.4), (68, 80, 2.4), (62, 94, 0.4)).stroke((90, 62, 0.4), (84, 76, 2.4), (78, 90, 0.4))


def stays():
    i = Ink(131)
    i.dot(28, 24, 9).stroke((28, 40, 9), (28, 62, 8), (28, 92, 5))
    i.stroke((92, 58, 3), (78, 66, 9), (62, 68, 9), (52, 62, 6)).dot(50, 54, 8).stroke((46, 48, 3), (43, 38, 0.6)).stroke((54, 48, 3), (56, 38, 0.6))
    return i.stroke((60, 72, 4), (58, 94, 2.6)).stroke((82, 70, 4), (84, 94, 2.6)).stroke((92, 58, 2.6), (98, 42, 0.6))


def wheel():
    i = Ink(132)
    ring(i, 50, 50, 42, 5.0, 0, 372)
    ring(i, 50, 50, 14, 3.6, 0, 372)
    for k in range(6):
        a = math.radians(k * 60 + 30)
        i.stroke((50 + 16 * math.cos(a), 50 + 16 * math.sin(a), 3.0), (50 + 40 * math.cos(a), 50 + 40 * math.sin(a), 3.0))
    return i.dot(50, 50, 4)


SIGNS = [palm, arms, paw, mouth, mind, bell, rod, shadows, star, trade, door, push, great, pull, moon, opened,
         beam, called, eye, drink, give, read, soul, judged, warm, rods, six, wake, colossus, flight, stays, wheel]


def main(argv):
    sheet = Image.new("L", (CELL * 8, CELL * 4), 0)
    for k, make in enumerate(SIGNS):
        sheet.paste(make().done().resize((CELL, CELL), Image.LANCZOS), (k % 8 * CELL, k // 8 * CELL))
    out = Image.new("RGBA", sheet.size, (255, 255, 255, 0))
    out.putalpha(sheet)
    out.save(OUT)
    if argv:
        paper = Image.new("RGB", sheet.size, (18, 14, 28))
        paper.paste(Image.new("RGB", sheet.size, (220, 208, 255)), mask=sheet)
        paper.save(argv[0])


if __name__ == "__main__":
    main(sys.argv[1:])
