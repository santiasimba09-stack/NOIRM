#!/usr/bin/env python3
"""The twelve small pictures on the rim of the wheel (docs/WAVE_RINNEGAN.md): brush drawings for the five nights before the
Rinnegan opens. Old subjects (a blind man, a potter, a monkey, a boat, a house, two who touch, an arrow, a drinker, a fruit, a
full jar, a newborn, one who is carried), drawn for NOIRM as ink on paper.

Writes src/main/resources/assets/noirm/textures/gui/eyes/wheel.png: 4 x 3 pictures of 256 px, white with alpha (client/rinnegan/WheelDream gives the ink its colour).

    python3 tools/eyegen/gen_wheel.py [preview.png]
"""
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
OUT = os.path.join(ROOT, "src/main/resources/assets/noirm/textures/gui/eyes/wheel.png")
SIZE, SS = 256, 3


def spline(points, step=0.6):
    """Points along a smooth line through (x, y, width) points."""
    p = [points[0]] + list(points) + [points[-1]]
    out = []
    for i in range(1, len(p) - 2):
        a, b, c, d = (np.array(q, float) for q in p[i - 1:i + 3])
        n = max(2, int(np.hypot(*(c - b)[:2]) / step))
        for k in range(n):
            t = k / n
            q = 0.5 * (2 * b + (c - a) * t + (2 * a - 5 * b + 4 * c - d) * t * t + (3 * b - a - 3 * c + d) * t ** 3)
            q[2] = b[2] + (c[2] - b[2]) * t
            out.append(q)
    out.append(np.array(p[-2], float))
    return out


class Ink:
    def __init__(self, seed):
        self.rng = np.random.default_rng(seed)
        self.n = SIZE * SS
        self.ink = np.zeros((self.n, self.n), np.float32)

    def stroke(self, *points, dry=0.0, tone=1.0):
        """One stroke of the brush: (x, y, half width) in picture units (0-100). dry: how far the hairs part towards its end."""
        s = self.n / 100
        img = Image.new("L", (self.n, self.n), 0)
        d = ImageDraw.Draw(img)
        line = spline([(x * s, y * s, w * s) for x, y, w in points])
        wob = np.cumsum(self.rng.normal(0, 0.03, len(line)))
        wob -= np.linspace(wob[0], wob[-1], len(wob))
        for (x, y, w), k in zip(line, wob):
            r = max(0.4, w * (1 + 0.10 * k))
            d.ellipse((x - r, y - r, x + r, y + r), fill=255)
        a = np.asarray(img, np.float32) / 255
        if dry > 0:
            total = len(line)
            hairs = Image.new("L", (self.n, self.n), 255)
            h = ImageDraw.Draw(hairs)
            for _ in range(int(14 * dry) + 3):
                off = self.rng.uniform(-0.95, 0.95)
                start = int(total * self.rng.uniform(0.35, 0.85) * (1.1 - dry * 0.5))
                last = None
                for i in range(start, total, 3):
                    x, y, w = line[i]
                    x2, y2, _ = line[min(total - 1, i + 3)]
                    dx, dy = x2 - x, y2 - y
                    ln = math.hypot(dx, dy) or 1
                    q = (x - dy / ln * w * off, y + dx / ln * w * off)
                    if last:
                        h.line((last, q), fill=0, width=max(1, int(SS * 0.7)))
                    last = q
            a = a * np.asarray(hairs, np.float32) / 255
        self.ink = np.maximum(self.ink, a * tone)
        return self

    def fill(self, points, tone=1.0):
        s = self.n / 100
        img = Image.new("L", (self.n, self.n), 0)
        line = spline([(x * s, y * s, 0) for x, y in list(points) + [points[0]]])
        ImageDraw.Draw(img).polygon([(q[0], q[1]) for q in line], fill=255)
        self.ink = np.maximum(self.ink, np.asarray(img, np.float32) / 255 * tone)
        return self

    def cut(self, *points):
        """Bare paper inside the ink."""
        s = self.n / 100
        img = Image.new("L", (self.n, self.n), 0)
        d = ImageDraw.Draw(img)
        for x, y, w in spline([(x * s, y * s, w * s) for x, y, w in points]):
            d.ellipse((x - w, y - w, x + w, y + w), fill=255)
        self.ink = self.ink * (1 - np.asarray(img, np.float32) / 255)
        return self

    def dot(self, x, y, r, tone=1.0):
        return self.stroke((x, y, r), (x + 0.2, y, r), tone=tone)

    def splash(self, x, y, n, far):
        for _ in range(n):
            a, d = self.rng.uniform(0, 2 * math.pi), far * self.rng.uniform(0.3, 1) ** 0.7
            self.dot(x + math.cos(a) * d, y + math.sin(a) * d, self.rng.uniform(0.15, 0.7))
        return self

    def wash(self, *points, tone=0.24):
        """Thin grey ink under the drawing."""
        s = self.n / 100
        img = Image.new("L", (self.n, self.n), 0)
        d = ImageDraw.Draw(img)
        for x, y, w in spline([(x * s, y * s, w * s) for x, y, w in points], 3):
            d.ellipse((x - w, y - w, x + w, y + w), fill=255)
        img = img.filter(ImageFilter.GaussianBlur(self.n * 0.012))
        self.ink = np.maximum(self.ink, np.asarray(img, np.float32) / 255 * tone)
        return self

    def done(self):
        img = Image.fromarray((np.clip(self.ink, 0, 1) * 255).astype(np.uint8))
        # the edge of the ink creeps into the paper
        rough = Image.fromarray((self.rng.random((self.n // 5, self.n // 5)) * 255).astype(np.uint8)).resize((self.n, self.n), Image.BICUBIC)
        a = np.asarray(img.filter(ImageFilter.GaussianBlur(SS * 0.55)), np.float32) / 255
        a = np.clip(a + (np.asarray(rough, np.float32) / 255 - 0.5) * 0.35 * (a > 0.03) * (a < 0.97), 0, 1)
        return Image.fromarray((a * 255).astype(np.uint8)).resize((SIZE, SIZE), Image.LANCZOS)


def ground(i, y=88, x0=14, x1=88):
    i.wash((x0, y + 2, 3), (50, y + 3, 4), (x1, y + 2, 2.5))
    return i.stroke((x0, y, 0.5), ((x0 + x1) / 2, y + 0.8, 1.0), (x1, y - 0.4, 0.2), dry=0.6)


def blind():  # an old man feels his way with a stick
    i = ground(Ink(1))
    i.fill([(44, 34), (56, 32), (64, 52), (69, 84), (40, 85), (41, 60)])           # the cloak, bent forward
    i.dot(41, 28, 6.6).stroke((37, 33, 2.6), (33, 40, 1.3), (32, 46, 0.3))          # head and beard
    i.cut((35.5, 26, 0.8), (40, 25.6, 1.0), (45, 25.4, 0.7))                        # the cloth over his eyes
    i.stroke((47, 24, 1.1), (54, 26, 0.7), (59, 31, 0.2))
    i.stroke((50, 44, 2.6), (40, 50, 2.0), (29, 47, 1.4))                           # the arm
    i.stroke((30, 38, 0.9), (26, 62, 0.8), (19, 88, 0.7))                           # the stick
    i.stroke((50, 84, 1.8), (48, 88, 2.4)).stroke((62, 83, 1.8), (61, 88, 2.4))
    i.cut((55, 42, 0.5), (58, 60, 0.6), (56, 80, 0.4)).cut((48, 56, 0.4), (47, 70, 0.5), (45, 82, 0.3))
    return i


def potter():  # hands round a turning pot
    i = ground(Ink(2))
    i.stroke((28, 80, 2.6), (50, 83, 3.2), (72, 80, 2.4)).stroke((50, 82, 3.4), (50, 89, 4.2))
    i.fill([(40, 78), (35, 62), (40, 49), (45, 43), (55, 43), (60, 49), (65, 62), (60, 78)])
    i.cut((41, 45.5, 0.5), (50, 47.4, 0.7), (59, 45.5, 0.5)).cut((37, 60, 0.4), (50, 63, 0.6), (63, 60, 0.4)).cut((38, 67, 0.3), (50, 70, 0.45), (62, 67, 0.3))
    i.stroke((8, 40, 3.4), (22, 46, 3.0), (31, 56, 2.4), (35, 60, 1.6))
    i.stroke((92, 36, 3.4), (79, 43, 3.0), (69, 54, 2.4), (65, 59, 1.6))
    for k in range(4):
        i.stroke((32 + k * 0.6, 55 + k * 2.4, 1.0), (37 + k * 0.5, 55 + k * 2.6, 0.7), (40, 57 + k * 2.6, 0.3))
        i.stroke((68 - k * 0.6, 53 + k * 2.4, 1.0), (63 - k * 0.5, 53 + k * 2.6, 0.7), (60, 55 + k * 2.6, 0.3))
    i.stroke((20, 76, 0.2), (12, 80, 0.7), (18, 86, 0.2)).stroke((80, 75, 0.2), (89, 79, 0.7), (82, 86, 0.2))
    i.stroke((48, 36, 0.2), (46, 30, 0.6), (51, 25, 0.5), (48, 18, 0.15))
    return i


def monkey():  # it swings from branch to branch
    i = Ink(3)
    i.stroke((4, 20, 2.8), (30, 16, 2.2), (60, 19, 1.6), (96, 12, 0.5), dry=0.5)
    i.stroke((66, 18, 1.0), (76, 26, 0.8), (90, 28, 0.2)).stroke((22, 17, 0.8), (18, 26, 0.6), (9, 31, 0.2))
    for x, y in ((90, 29), (84, 32), (79, 27), (9, 32), (14, 34), (95, 15), (90, 19), (71, 28)):
        i.stroke((x, y, 0.2), (x + 2, y + 3, 1.3), (x + 1, y + 6, 0.2))
    i.stroke((46, 18, 1.8), (43, 30, 1.7), (46, 43, 2.4))                            # the long arm
    i.fill([(44, 42), (54, 39), (63, 47), (65, 60), (58, 68), (48, 64), (43, 53)])
    i.dot(41, 47, 6.4).cut((36.6, 47.5, 1.9), (39.6, 48.6, 2.2)).dot(37, 46.6, 0.6).dot(40.2, 46.8, 0.6).stroke((37, 50, 0.3), (39.4, 50.4, 0.35))
    i.stroke((60, 48, 2.0), (71, 44, 1.6), (78, 34, 1.4), (76, 30, 1.0))             # the other reaches on
    i.stroke((60, 64, 2.4), (70, 69, 1.9), (66, 80, 1.4), (70, 83, 1.0))
    i.stroke((52, 65, 2.4), (47, 76, 1.9), (53, 85, 1.3), (57, 86, 0.8))
    i.stroke((63, 58, 1.3), (80, 60, 1.0), (88, 72, 0.9), (82, 82, 0.8), (77, 77, 0.3))
    return i


def boat():  # two in a boat, one of them rows
    i = Ink(4)
    i.fill([(10, 60), (22, 66), (50, 69), (78, 65), (93, 54), (84, 73), (62, 79), (34, 78), (19, 73)])
    i.cut((18, 67.5, 0.35), (50, 72.6, 0.55), (84, 64, 0.3))
    i.fill([(58, 40), (66, 39), (71, 52), (72, 66), (53, 68), (54, 52)]).dot(61, 33, 5.0)
    i.stroke((51, 30, 0.6), (61, 25, 2.2), (72, 31, 0.6))                            # a straw hat
    i.stroke((60, 48, 1.8), (50, 52, 1.5), (45, 50, 1.1)).stroke((40, 34, 0.7), (48, 56, 0.8), (57, 86, 1.0), (59, 92, 1.8))
    i.fill([(28, 51), (35, 50), (39, 58), (40, 68), (23, 66), (25, 57)]).dot(32, 45, 4.5)
    i.stroke((29, 41, 1.0), (33, 38, 1.2), (37, 42, 0.8))
    for y, a, b in ((84, 6, 40), (88, 48, 94), (93, 16, 62), (81, 74, 96)):
        i.stroke((a, y, 0.2), ((a * 2 + b) / 3, y - 1.6, 0.7), ((a + 2 * b) / 3, y + 1.3, 0.6), (b, y, 0.15), dry=0.4)
    i.wash((8, 84, 3), (50, 88, 5), (92, 84, 3), tone=0.18)
    i.stroke((70, 12, 0.15), (76, 8, 0.8), (82, 12, 0.2)).stroke((82, 12, 0.2), (87, 8.6, 0.7), (92, 13, 0.15))
    return i


def house():  # six windows and nobody at them
    i = ground(Ink(5))
    i.stroke((10, 44, 0.5), (24, 40, 2.0), (50, 20, 3.0), (76, 40, 2.0), (90, 44, 0.5))
    i.fill([(22, 42), (50, 22), (78, 42), (50, 40)])
    i.stroke((25, 43, 1.7), (25.5, 88, 1.5)).stroke((75, 43, 1.7), (74.5, 88, 1.5)).stroke((25, 64, 0.8), (50, 64.6, 1.0), (75, 64, 0.8))
    for k, x in enumerate((33, 50, 67)):
        for y in (48, 70):
            i.fill([(x - 5, y), (x + 5, y - 0.3), (x + 5, y + 11), (x - 5, y + 11)])
            if (k + y) % 2:
                i.cut((x, y + 1, 0.35), (x, y + 10, 0.35)).cut((x - 4, y + 5.4, 0.3), (x + 4, y + 5.4, 0.3))
    i.stroke((50, 20, 1.6), (50, 13, 0.9), (46, 9, 0.2)).stroke((50, 13, 0.8), (54, 9, 0.2))
    i.wash((30, 78, 6), (50, 80, 7), (70, 78, 6), tone=0.13)
    i.stroke((86, 87, 0.8), (88, 76, 0.6), (85, 66, 0.2)).stroke((88, 77, 0.4), (93, 70, 0.15))
    return i


def touch():  # two foreheads
    i = Ink(6)
    i.fill([(4, 97), (9, 74), (21, 62), (32, 60), (40, 72), (41, 97)]).fill([(96, 97), (91, 72), (80, 60), (68, 58), (60, 70), (59, 97)])
    i.fill([(22, 40), (28, 27), (40, 26), (48, 36), (46.5, 42), (48.6, 47), (44.6, 49.4), (44.4, 55), (36, 58), (27, 55)])
    i.fill([(78, 38), (72, 25), (60, 24), (52, 35), (53.6, 41), (51.6, 46), (55.4, 48.4), (55.6, 54), (64, 57), (73, 54)])
    i.stroke((28, 54, 4.2), (27, 64, 4.4)).stroke((72, 53, 4.2), (73, 63, 4.4))
    i.stroke((46, 29, 1.0), (32, 20, 3.2), (20, 32, 2.8), (17, 52, 1.6), (12, 62, 0.2), dry=0.5)
    i.stroke((54, 28, 1.0), (68, 18, 3.2), (81, 30, 2.8), (85, 54, 2.4), (90, 76, 0.4), dry=0.6)
    i.cut((38, 42.4, 0.5), (41, 43.4, 0.7), (44.4, 42.6, 0.3)).cut((62, 41.4, 0.5), (59, 42.4, 0.7), (55.6, 41.6, 0.3))
    i.cut((40, 80, 0.6), (49, 74, 0.5), (57, 72, 0.3))
    i.wash((50, 20, 10), (50, 44, 9), tone=0.10)
    return i


def arrow():  # what a feeling is: an arrow, and an eye
    i = Ink(7)
    i.stroke((8, 56, 0.5), (26, 40, 2.6), (50, 33, 3.2), (76, 40, 2.4), (94, 55, 0.5))
    i.stroke((14, 58, 0.4), (32, 69, 1.4), (52, 73, 1.7), (74, 68, 1.3), (90, 57, 0.4))
    i.dot(50, 53, 14.5).cut((50, 53, 9.6), (50.1, 53, 9.6)).dot(50, 53, 7.0).cut((50, 53, 3.6), (50.1, 53, 3.6)).dot(50, 53, 2.0)
    for x, y, a in ((22, 40, -13), (32, 34, -9), (44, 30, -4), (57, 30, 2), (69, 33, 7), (80, 39, 12)):
        i.stroke((x, y, 1.0), (x + a * 0.5, y - 8, 0.6), (x + a, y - 13, 0.1))
    i.stroke((96, 6, 0.9), (74, 28, 1.0), (53, 50, 1.0)).stroke((97, 14, 1.4), (90, 13, 1.0), (84, 18, 0.2)).stroke((88, 5, 1.4), (90, 12, 1.0), (83, 19, 0.2))
    i.stroke((50, 73, 0.6), (49, 80, 1.0), (50, 87, 1.8)).splash(50, 92, 7, 6)
    return i


def drinker():  # the bowl is never empty enough
    i = ground(Ink(8))
    i.fill([(34, 48), (48, 42), (62, 50), (72, 72), (80, 87), (26, 88), (28, 66)])
    i.dot(43, 31, 8.0).stroke((36, 25, 1.4), (44, 20.4, 2.2), (52, 26, 1.6), (54, 34, 0.8)).stroke((44, 20, 1.6), (47, 14, 1.8))
    i.stroke((46, 52, 3.2), (32, 53, 2.6), (24, 43, 2.0), (25, 37, 1.4))
    i.fill([(14, 28), (34, 34), (31, 41), (23, 43), (16, 38)]).cut((15.4, 29, 0.4), (24, 32.6, 0.7), (33, 34.6, 0.4))
    i.stroke((22, 43, 0.3), (21, 50, 0.6), (22, 56, 0.9)).stroke((28, 43, 0.2), (27, 47, 0.5)).splash(21, 62, 6, 5)
    i.stroke((84, 88, 3.4), (84, 80, 4.0), (84, 72, 2.2)).stroke((80, 69, 0.9), (88, 69, 0.9)).stroke((92, 88, 2.4), (92, 82, 2.8), (92, 77, 1.4))
    i.cut((54, 56, 0.6), (60, 70, 0.7), (64, 85, 0.4)).cut((42, 60, 0.5), (40, 74, 0.6), (38, 86, 0.3))
    return i


def fruit():  # a hand takes it
    i = Ink(9)
    i.stroke((2, 16, 2.8), (24, 14, 2.2), (48, 20, 1.6), (72, 16, 1.1), (94, 22, 0.3), dry=0.4)
    i.stroke((50, 20, 0.6), (52, 29, 0.6)).stroke((26, 15, 0.5), (24, 26, 0.4)).stroke((76, 17, 0.5), (78, 27, 0.4))
    i.fill([(52, 28), (60, 30), (64, 39), (59, 49), (52, 51), (45, 49), (41, 39), (45, 30)]).cut((46.4, 38, 0.9), (48.4, 33, 0.6))
    i.fill([(24, 25), (29, 28), (29, 35), (24, 38), (19, 35), (19, 28)], 0.8).fill([(78, 26), (83, 29), (83, 36), (78, 39), (73, 36), (73, 29)], 0.8)
    for x, y, t in ((36, 15, -1), (62, 16, 1), (86, 19, 1), (13, 13, -1)):
        i.stroke((x, y, 0.3), (x + 4 * t, y - 4, 1.9), (x + 10 * t, y - 6, 0.15))
    i.stroke((78, 98, 6.0), (70, 82, 5.4), (62, 70, 5.8))
    i.stroke((58, 70, 2.4), (47, 62, 1.9), (42, 52, 1.7), (43, 46, 1.1))
    i.stroke((60, 68, 2.2), (54, 60, 1.8), (50, 54, 1.6)).stroke((62, 68, 2.2), (60, 59, 1.8), (57, 53, 1.5)).stroke((66, 69, 2.2), (68, 58, 1.8), (64, 48, 1.4), (62, 45, 0.9))
    i.cut((62, 80, 0.4), (69, 77, 0.5), (76, 80, 0.3))
    return i


def jar():  # something waits inside
    i = ground(Ink(10))
    i.fill([(41, 27), (59, 27), (58, 35), (75, 48), (79, 64), (70, 81), (58, 88), (42, 88), (30, 81), (21, 64), (25, 48), (42, 35)])
    i.stroke((37, 25, 1.8), (50, 24, 2.3), (63, 25, 1.8)).stroke((40, 20, 1.2), (50, 18.6, 2.4), (60, 20, 1.2)).dot(50, 14.6, 1.9)
    i.cut((50, 62, 14.5), (50.1, 62, 14.5))
    i.fill([(47, 53), (55, 53), (60, 60), (58, 69), (50, 73), (43, 70), (47, 66), (51, 63), (46, 61)]).dot(45.5, 57, 4.7)  # curled up, asleep
    i.stroke((50, 72, 0.6), (43, 75, 0.7), (39, 70, 0.4), (37, 66, 0.2))
    return i


def born():  # two hands lift a child to the sun
    i = Ink(11)
    i.dot(50, 29, 17.5).cut((50, 29, 15.6), (50.1, 29, 15.6))
    for k in range(18):
        a = math.radians(k * 20 + 6)
        if 0.2 < math.sin(a) and abs(math.cos(a)) < 0.9:
            continue  # behind the child and the hands
        r = 21.5 + (k % 2) * 1.5
        i.stroke((50 + math.cos(a) * r, 29 + math.sin(a) * r, 0.7), (50 + math.cos(a) * (r + 5 + (k % 3) * 2), 29 + math.sin(a) * (r + 5 + (k % 3) * 2), 0.1))
    for m in (-1, 1):  # one hand and the other: a bowl of palms, fingers up at the sides, a sleeve
        x = lambda v: 50 + m * v
        i.stroke((x(30), 99, 6.2), (x(27), 90, 5.6), (x(21), 82, 6.4), (x(12), 77, 6.4), (x(3), 77, 5.0), tone=0.62)
        for k, (fx, fy, tx, ty) in enumerate(((27, 78, 30, 60), (23, 75, 25.6, 56), (19, 74, 20.6, 57))):
            i.stroke((x(fx), fy, 2.5), (x((fx + tx) / 2 + 1.2), (fy + ty) / 2, 2.2), (x(tx - 2), ty, 1.5), tone=0.62)
        i.cut((x(24.6), 76, 0.35), (x(27), 66, 0.35), (x(27), 60, 0.2)).cut((x(20.6), 74, 0.35), (x(22.6), 65, 0.35), (x(22.4), 59, 0.2))
        i.stroke((x(39), 99, 1.4), (x(33), 91, 2.4), (x(21), 95, 2.0), (x(17), 99, 1.2))
    i.cut((50, 41, 9.4), (50, 55, 13.4), (50, 66, 13.0))
    i.fill([(43, 48), (57, 48), (61.5, 57), (61, 69), (55, 75), (45, 75), (39, 69), (38.5, 57)]).dot(50, 40.5, 7.4)
    i.stroke((43, 52, 2.0), (36.4, 47, 1.7), (33.4, 40, 1.5)).stroke((57, 52, 2.0), (63.6, 47, 1.7), (66.6, 40, 1.5))
    i.cut((40, 60, 0.4), (50, 65, 0.7), (60.5, 59, 0.4)).cut((41, 67, 0.35), (50, 71, 0.6), (59, 66, 0.35))  # the cloth it is wrapped in
    i.cut((45.6, 40.6, 0.35), (47, 41.6, 0.5), (48.4, 40.8, 0.35)).cut((51.6, 40.8, 0.35), (53, 41.6, 0.5), (54.4, 40.6, 0.35))
    i.cut((48.4, 44.6, 0.3), (50, 45.3, 0.4), (51.6, 44.6, 0.3))
    return i


def carried():  # one is carried, bound in cloth, over a hill
    i = Ink(12)
    i.stroke((2, 86, 0.6), (30, 80, 1.8), (60, 78, 1.8), (98, 84, 0.4), dry=0.6).wash((6, 90, 4), (50, 86, 7), (94, 90, 4))
    for x, lean in ((27, 0), (69, 1)):
        i.fill([(x - 4, 52), (x + 5, 51), (x + 7, 66), (x + 4, 73), (x - 5, 73), (x - 6, 62)]).dot(x + 1 - lean, 44, 4.8)
        i.stroke((x - 1, 71, 2.0), (x - 6, 78, 1.6), (x - 8, 83, 1.2)).stroke((x + 2, 71, 2.0), (x + 6, 77, 1.6), (x + 8, 81, 1.2))
        i.stroke((x, 54, 1.7), (x + 4, 45, 1.4), (x + 3, 37, 1.2))
    i.stroke((6, 36, 1.0), (50, 33, 1.2), (94, 35, 1.0))
    i.stroke((22, 40, 1.8), (38, 45, 5.4), (54, 46, 5.6), (68, 42, 4.6), (76, 37, 1.6))
    for x in (32, 42, 52, 62):
        i.cut((x - 1, 38.6, 0.5), (x + 1.6, 46, 0.55), (x + 0.6, 52, 0.4)).stroke((x, 34, 0.5), (x + 0.6, 39, 0.5))
    i.dot(82, 16, 7.2).cut((85.4, 14.4, 6.2), (85.5, 14.4, 6.2))
    i.stroke((16, 20, 0.15), (22, 16, 0.8), (27, 20, 0.2)).stroke((27, 20, 0.2), (31, 16.6, 0.7), (37, 21, 0.15)).stroke((40, 12, 0.1), (43, 10, 0.5), (46, 12, 0.15)).stroke((46, 12, 0.15), (49, 10, 0.5), (52, 12.6, 0.1))
    return i


PICTURES = [blind, potter, monkey, boat, house, touch, arrow, drinker, fruit, jar, born, carried]


def main(argv):
    sheet = Image.new("L", (SIZE * 4, SIZE * 3), 0)
    for k, make in enumerate(PICTURES):
        sheet.paste(make().done(), (k % 4 * SIZE, k // 4 * SIZE))
    out = Image.new("RGBA", sheet.size, (255, 255, 255, 0))  # white: the game paints it (ink, red for your own, a path's colour)
    out.putalpha(sheet)
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    out.save(OUT)
    if argv:
        paper = Image.new("RGB", sheet.size, (226, 214, 190))
        paper.paste(Image.new("RGB", sheet.size, (22, 18, 20)), mask=sheet)
        paper.save(argv[0])


if __name__ == "__main__":
    main(sys.argv[1:])
