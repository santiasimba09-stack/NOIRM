"""The character creator's furniture: the paper page, the wooden name tags on the rack, the lacquer tray, buttons, tiles, icons, the
hanging cloth. Flat tones, ink lines, one light, like the dojo they lie in (gen_dojo.py).

    python3 tools/uigen/gen_creator_ui.py [out folder]

Writes textures/gui/creator/ui.png and ui.json (each piece's place on it, in pixels: three to a GUI pixel; client/creator/Desk
draws them), and cloth.png.
"""
import json
import math
import os
import random
import sys

import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "../../src/main/resources/assets/noirm/textures/gui/creator")
P, S = 3, 4                      # pixels to a GUI pixel, and how much larger it is drawn first
INK, PAPER, PAPER_LIT, PAPER_SHADE, PAPER_EDGE = "#1c1210", "#ecdcb8", "#f7ecd0", "#d6bf92", "#a98a5c"
WOOD = ["#d0a06a", "#a9784a", "#7d5434", "#543524", "#1c1210"]
LACQ = ["#4a3a3c", "#2b2024", "#1f171b", "#150f13", "#070507"]
RED = ["#e2604a", "#b8322e", "#8c2024", "#5c1319", "#1c0709"]


def rgb(c):
    if not isinstance(c, str):
        return tuple(c)
    c = c.lstrip("#")
    return tuple(int(c[i:i + 2], 16) for i in (0, 2, 4))


def mix(a, b, t):
    return tuple(int(round(x + (y - x) * t)) for x, y in zip(rgb(a), rgb(b)))


class Piece:
    """w x h GUI pixels."""

    def __init__(self, w, h):
        self.w, self.h, self.k = w, h, P * S
        self.im = Image.new("RGBA", (int(w * self.k), int(h * self.k)), (0, 0, 0, 0))
        self.d = ImageDraw.Draw(self.im)

    def poly(self, pts, c, a=255):
        if a < 255:
            over = Image.new("RGBA", self.im.size, (0, 0, 0, 0))
            ImageDraw.Draw(over).polygon([(x * self.k, y * self.k) for x, y in pts], fill=rgb(c) + (a,))
            self.im.alpha_composite(over)
            self.d = ImageDraw.Draw(self.im)
        else:
            self.d.polygon([(x * self.k, y * self.k) for x, y in pts], fill=rgb(c) + (255,))

    def cut(self, pts):
        self.d.polygon([(x * self.k, y * self.k) for x, y in pts], fill=(0, 0, 0, 0))

    def box(self, x0, y0, x1, y1, c, a=255):
        self.poly([(x0, y0), (x1, y0), (x1, y1), (x0, y1)], c, a)

    def round(self, x0, y0, x1, y1, r, c):
        self.d.rounded_rectangle([x0 * self.k, y0 * self.k, x1 * self.k - 1, y1 * self.k - 1], r * self.k, fill=rgb(c) + (255,))

    def disc(self, x, y, r, c, ry=None, a=255):
        ry = ry or r
        n = 48
        self.poly([(x + r * math.cos(i * 2 * math.pi / n), y + ry * math.sin(i * 2 * math.pi / n)) for i in range(n)], c, a)

    def hole(self, x, y, r):
        n = 36
        self.cut([(x + r * math.cos(i * 2 * math.pi / n), y + r * math.sin(i * 2 * math.pi / n)) for i in range(n)])

    def stroke(self, pts, w, c, ends=(.2, .2), smooth=True, cut=False):
        if smooth and len(pts) > 2:
            out = []
            for i in range(len(pts) - 1):
                p0, p1, p2, p3 = pts[max(0, i - 1)], pts[i], pts[i + 1], pts[min(len(pts) - 1, i + 2)]
                for j in range(10):
                    t = j / 10
                    out.append(tuple(.5 * (2 * p1[q] + (p2[q] - p0[q]) * t + (2 * p0[q] - 5 * p1[q] + 4 * p2[q] - p3[q]) * t * t + (3 * p1[q] - p0[q] - 3 * p2[q] + p3[q]) * t ** 3) for q in (0, 1)))
            pts = out + [pts[-1]]
        n = len(pts)
        left, right = [], []
        for i, p in enumerate(pts):
            a, b = pts[max(0, i - 1)], pts[min(n - 1, i + 1)]
            dx, dy = b[0] - a[0], b[1] - a[1]
            m = math.hypot(dx, dy) or 1
            t = i / max(1, n - 1)
            q = w / 2 * min(1, ends[0] + (1 - ends[0]) * t * 4, ends[1] + (1 - ends[1]) * (1 - t) * 4)
            left.append((p[0] - dy / m * q, p[1] + dx / m * q))
            right.append((p[0] + dy / m * q, p[1] - dx / m * q))
        (self.cut if cut else lambda q: self.poly(q, c))(left + right[::-1])

    def done(self):
        return self.im.resize((int(self.w * P), int(self.h * P)), Image.LANCZOS)


def ragged(x0, y0, x1, y1, r, amount, step=3.0):
    """A sheet's outline with an edge that was torn, not cut."""
    pts = []
    def side(a, b):
        n = max(2, int(math.hypot(b[0] - a[0], b[1] - a[1]) / step))
        for i in range(n):
            t = i / n
            pts.append((a[0] + (b[0] - a[0]) * t + r.uniform(-amount, amount), a[1] + (b[1] - a[1]) * t + r.uniform(-amount, amount)))
    side((x0, y0), (x1, y0))
    side((x1, y0), (x1, y1))
    side((x1, y1), (x0, y1))
    side((x0, y1), (x0, y0))
    return pts


# ------------------------------------------------------------ furniture

def page():
    """The paper everything is written on, for a nine-slice with corners of 14."""
    p = Piece(84, 84)
    r = random.Random(4)
    edge = ragged(3, 2.4, 80.4, 79.6, r, .45)
    p.poly([(x + 1.6, y + 2.6) for x, y in edge], "#000000", 90)
    p.poly([(x + .1 + (x - 42) * .012, y + (y - 42) * .012) for x, y in edge], INK)
    p.poly(edge, PAPER_EDGE)
    p.poly([(42 + (x - 42) * .972, 42 + (y - 42) * .972) for x, y in edge], PAPER_SHADE)
    p.poly([(42 + (x - 42) * .93, 42 + (y - 42) * .93) for x, y in edge], PAPER)
    for q in ((7, 7), (77, 7), (7, 77), (77, 77)):  # a small ink corner
        sx, sy = (1 if q[0] < 42 else -1), (1 if q[1] < 42 else -1)
        p.stroke([(q[0], q[1] + 7 * sy), (q[0], q[1]), (q[0] + 7 * sx, q[1])], .8, mix(PAPER_EDGE, INK, .35), smooth=False)
    return p


def tag(state):
    """A wooden name tag: hung, looked at, chosen."""
    w, h = 58, 40
    p = Piece(w, h)
    a, b, c, d, ink = WOOD if state != 2 else RED
    k = .1 if state == 1 else 0
    a, b, c = (mix(q, "#ffe9c0", k) for q in (a, b, c))
    shape = [(6, 1.4), (w - 5, 1.4), (w - 1.6, 6), (w - 1.6, h - 5), (w - 5, h - 1.8), (6, h - 1.8), (1.6, h - 6), (1.6, 6)]
    p.poly([(x + .8, y + 1.6) for x, y in shape], "#000000", 110)
    p.poly([(w / 2 + (x - w / 2) * 1.035, h / 2 + (y - h / 2) * 1.05) for x, y in shape], ink)
    p.poly(shape, b)
    p.poly([shape[0], shape[1], shape[2], (w - 4, 6.4), (w - 6.2, 3.6), (7, 3.6), (3.6, 7), (3.6, h - 6), shape[6], shape[7]], a)
    p.poly([shape[3], shape[4], shape[5], shape[6], (4, h - 5), (7, h - 4), (w - 6, h - 4), (w - 3.8, h - 6.4), (w - 3.8, 7), (w - 1.6, 6)], c)
    r = random.Random(8 + state)
    for _ in range(9):
        y = r.uniform(6, h - 6)
        x = r.uniform(4, w - 24)
        p.stroke([(x, y), (x + r.uniform(8, 20), y + r.uniform(-.6, .6))], .55, mix(b, c, .8), smooth=False)
    return p


def rope():
    p = Piece(4, 24)
    p.box(.6, 0, 3.4, 24, INK)
    for i in range(8):
        y = i * 3
        p.poly([(1, y + .3), (3, y - .9), (3, y + .9), (1, y + 2.1)], "#c9b48a")
        p.poly([(1, y + 1.5), (3, y + .3), (3, y + .9), (1, y + 2.1)], "#8d7648")
    return p


def rail():
    """The beam the tags hang from, and the tray's edge: a lit top, ink below. Tiled across."""
    p = Piece(48, 10)
    p.box(0, 0, 48, 10, LACQ[4])
    p.box(0, 1, 48, 9, LACQ[1])
    p.box(0, 1, 48, 2.2, LACQ[0])
    p.box(0, 7, 48, 9, LACQ[3])
    for x, n in ((3, 16), (26, 12), (18, 9)):
        p.stroke([(x, 4.5 + x % 3 * .5), (x + n, 4.4 + x % 3 * .5)], .5, LACQ[0], smooth=False)
    return p


def tray():
    """The lacquer tray along the bottom. Tiled across."""
    p = Piece(48, 30)
    p.box(0, 0, 48, 30, LACQ[4])
    p.box(0, 1.2, 48, 30, LACQ[1])
    p.box(0, 1.2, 48, 2.4, "#8a5a34")
    p.box(0, 2.4, 48, 3.2, LACQ[4])
    p.poly([(0, 3.2), (48, 3.2), (48, 11), (0, 13)], mix(LACQ[1], LACQ[0], .35))
    p.box(0, 26, 48, 30, LACQ[3])
    return p


def button(tones, state):
    """Nine-slice, corners of 6: a lacquered plate."""
    p = Piece(36, 18)
    a, b, c, d, ink = tones
    if state == 1:
        a, b, c = (mix(q, "#ffd9a8", .16) for q in (a, b, c))
    if state == 2:
        a, b, c, d = (mix(q, "#6a6468", .55) for q in (a, b, c, d))
    p.round(0, 0, 36, 18, 3, ink)
    p.round(.9, .9, 35.1, 16.6, 2.4, c)
    p.round(.9, .9, 35.1, 15, 2.4, b)
    p.poly([(3, 1.6), (33, 1.6), (33.6, 2.6), (2.4, 2.6)], a)
    return p


def tile(state):
    """A little card a picture of you lies on. Nine-slice, corners of 5."""
    p = Piece(36, 36)
    base = [mix(PAPER_SHADE, PAPER, .25), PAPER_LIT, mix(PAPER_LIT, "#ffffff", .3)][state]
    p.round(.5, 1, 35.5, 35.6, 2.4, mix(PAPER_EDGE, INK, .55 if state == 0 else .8))
    p.round(1.2, 1.4, 34.8, 34, 2, base)
    p.poly([(1.6, 34), (34.4, 34), (34, 32.6), (2, 32.6)], mix(base, PAPER_EDGE, .45))
    return p


def ring():
    """The red brush stroke round what is chosen (stretched)."""
    p = Piece(60, 60)
    pts = []
    for i in range(41):
        a = -1.9 + i / 40 * 6.62
        q = 25.6 + 1.5 * math.sin(a * 2 + .6) + (i / 40) * 1.5
        c, s = math.cos(a), math.sin(a)
        f = (abs(c) ** 5 + abs(s) ** 5) ** (-1 / 5)  # nearly a square
        pts.append((30 + c * f * q, 30 + s * f * q))
    p.stroke(pts, 3.4, RED[1], ends=(.35, .05), smooth=False)
    p.stroke([(x - .3, y - .5) for x, y in pts[3:26]], .7, RED[0], smooth=False)
    return p


def brush(w, h, seed, c="#ffffff"):
    """A dry brush line, white, to be tinted."""
    p = Piece(w, h)
    r = random.Random(seed)
    top = [(w * i / 30, h * (.16 + .1 * math.sin(i * .7 + seed)) + r.uniform(-.25, .25)) for i in range(31)]
    low = [(w * i / 30, h * (.84 + .09 * math.sin(i * .5 + seed * 2)) + r.uniform(-.3, .3)) for i in range(31)]
    top[0], low[0] = (1.4, h * .42), (1.8, h * .6)
    top[-1], low[-1] = (w - 1, h * .34), (w - 6, h * .52)
    p.poly(top + low[::-1], c)
    for _ in range(7):
        x = w * r.uniform(.5, .94)
        y = h * r.uniform(.2, .8)
        p.stroke([(x, y), (x + w * r.uniform(.06, .2), y + r.uniform(-.3, .3))], h * r.uniform(.03, .08), c, cut=True, smooth=False)
    return p


def knob(hot):
    p = Piece(9, 11)
    p.poly([(4.5, .2), (8.6, 4), (8.6, 7.4), (4.5, 10.8), (.4, 7.4), (.4, 4)], INK)
    p.poly([(4.5, 1.5), (7.6, 4.4), (7.6, 7), (4.5, 9.5), (1.4, 7), (1.4, 4.4)], RED[0] if hot else RED[1])
    p.poly([(4.5, 1.5), (4.5, 5.4), (1.4, 4.4)], mix(RED[0], "#ffffff", .3))
    return p


def ground():
    """The shadow you stand in: white, tinted dark by the screen."""
    p = Piece(80, 24)
    p.disc(40, 12, 38, "#ffffff", 11, 90)
    p.disc(40, 12, 27, "#ffffff", 7.6, 150)
    return p


def seal(on):
    """A step's seal: carved (not reached), stamped (done or here)."""
    p = Piece(26, 26)
    r = random.Random(3)
    pts = [(13 + math.cos(i / 40 * 2 * math.pi) * (11.6 + r.uniform(-.35, .35)), 13 + math.sin(i / 40 * 2 * math.pi) * (11.6 + r.uniform(-.35, .35))) for i in range(40)]
    p.poly(pts, "#ffffff")
    inner = [(13 + (x - 13) * (.9 if on else .84), 13 + (y - 13) * (.9 if on else .84)) for x, y in pts]
    p.cut(inner)
    if on:
        p.poly([(13 + (x - 13) * .82, 13 + (y - 13) * .82) for x, y in pts], "#ffffff")
    return p


# ------------------------------------------------------------ fate: the scroll that spins, and the ninja card

def band():
    """The paper of the scroll the reel runs on. Nine-slice, corners of 5."""
    p = Piece(40, 60)
    p.box(0, 0, 40, 60, INK)
    p.box(0, 1, 40, 59, "#8c2024")
    p.box(0, 3.4, 40, 56.6, "#c9a35a")
    p.box(0, 4.4, 40, 55.6, PAPER)
    p.box(0, 4.4, 40, 6.6, PAPER_SHADE)
    p.box(0, 53.8, 40, 55.6, PAPER_LIT)
    return p


def rod():
    """The wooden rod at a scroll's end."""
    p = Piece(12, 76)
    a, b, c, d, ink = WOOD
    p.round(2, 0, 10, 76, 2, ink)
    p.round(3, 1, 9, 8, 1.4, RED[1])
    p.round(3, 68, 9, 75, 1.4, RED[1])
    p.box(3.4, 2, 4.8, 7, RED[0])
    p.box(3.4, 69, 4.8, 74, RED[0])
    p.round(.4, 7, 11.6, 69, 1.4, ink)
    p.round(1.3, 8, 10.7, 68, 1, b)
    p.box(2.2, 8.6, 4.2, 67.4, a)
    p.box(8, 8.6, 10, 67.4, c)
    p.box(1.3, 12, 10.7, 13.4, "#c9a35a")
    p.box(1.3, 62.6, 10.7, 64, "#c9a35a")
    return p


def rays():
    """What bursts out behind something rare: white, tinted, turned by the screen."""
    p = Piece(110, 110)
    r = random.Random(17)
    for i in range(26):
        a = i * 2 * math.pi / 26 + r.uniform(-.08, .08)
        long = r.uniform(34, 54)
        k = r.uniform(.02, .075)
        p.poly([(55 + math.cos(a - k) * 13, 55 + math.sin(a - k) * 13), (55 + math.cos(a) * long, 55 + math.sin(a) * long), (55 + math.cos(a + k) * 13, 55 + math.sin(a + k) * 13)], "#ffffff", r.choice((255, 190, 130)))
    return p


def card():
    """The ninja card's face: ink, a gold line, paper. Nine-slice, corners of 9."""
    p = Piece(48, 48)
    p.round(0, 0, 48, 48, 4, INK)
    p.round(1.2, 1.2, 46.8, 46.8, 3.2, LACQ[1])
    p.round(3, 3, 45, 45, 2.4, "#94620e")
    p.round(3.5, 3.5, 44.5, 44.5, 2.1, "#e0b45a")
    p.round(4.4, 4.4, 43.6, 43.6, 1.8, INK)
    p.round(5, 5, 43, 43, 1.5, PAPER)
    for x, y, sx, sy in ((5, 5, 1, 1), (43, 5, -1, 1), (5, 43, 1, -1), (43, 43, -1, -1)):
        p.poly([(x, y), (x + 3.6 * sx, y), (x, y + 3.6 * sy)], "#c9a35a")
    return p


def frame():
    """What the portrait lies behind: a hole. Nine-slice, corners of 5."""
    p = Piece(30, 30)
    p.round(0, 0, 30, 30, 1.6, INK)
    p.round(.7, .7, 29.3, 29.3, 1.2, "#c9a35a")
    p.round(1.4, 1.4, 28.6, 28.6, .9, INK)
    p.cut([(2, 2), (28, 2), (28, 28), (2, 28)])
    return p


def waves():
    """The cloth on a card's back: rows of waves, white, dyed in the clan's colour. Laid side by side."""
    p = Piece(48, 48)
    for row in range(-1, 10):
        for col in range(-1, 5):
            x, y = col * 16 + (8 if row % 2 else 0), 4 + row * 6
            for r_, c in ((8, "#8a8a8a"), (7.1, "#ffffff"), (5.2, "#8a8a8a"), (4.5, "#ffffff"), (2.6, "#8a8a8a"), (1.9, "#ffffff")):
                p.disc(x, y + 6, r_, c)
    return p


def strip(state):
    """A strip of paper with an answer on it. Nine-slice, corners of 6."""
    p = Piece(48, 24)
    r = random.Random(29)
    edge = ragged(1.4, 1.2, 46.6, 22, r, .28, 2.4)
    base = [mix(PAPER_SHADE, PAPER, .5), PAPER_LIT, "#f3d9c0"][state]
    p.poly([(x + .5, y + 1) for x, y in edge], INK, 90)
    p.poly(edge, mix(PAPER_EDGE, INK, .35) if state < 2 else RED[1])
    p.poly([(24 + (x - 24) * (.968 if state < 2 else .95), 11.6 + (y - 11.6) * (.92 if state < 2 else .88)) for x, y in edge], base)
    return p


# ------------------------------------------------------------ icons: 16 x 16, white, tinted

def icons():
    W = "#ffffff"
    out = {}

    def icon(name):
        p = Piece(16, 16)
        out["i_" + name] = p
        return p
    p = icon("undo")
    p.stroke([(4, 7), (8, 4.6), (12, 6.4), (13, 10), (10.4, 13)], 2, W, (1, .25))
    p.poly([(1.4, 7.6), (6.4, 2.8), (6.8, 9)], W)
    p = icon("redo")
    p.stroke([(12, 7), (8, 4.6), (4, 6.4), (3, 10), (5.6, 13)], 2, W, (1, .25))
    p.poly([(14.6, 7.6), (9.6, 2.8), (9.2, 9)], W)
    p = icon("dice")
    p.poly([(8, 1), (14.4, 4.4), (8, 7.8), (1.6, 4.4)], W)
    p.poly([(1.4, 5.4), (7.5, 8.7), (7.5, 15.2), (1.4, 11.8)], W)
    p.poly([(14.6, 5.4), (8.5, 8.7), (8.5, 15.2), (14.6, 11.8)], W)
    for x, y in ((8, 4.4), (3.2, 8.2), (5.7, 12.2), (11.5, 10.4)):
        p.hole(x, y, 1.05)
    p = icon("sun")
    p.disc(8, 8, 3.5, W)
    for i in range(8):
        a = i * math.pi / 4
        p.stroke([(8 + math.cos(a) * 4.9, 8 + math.sin(a) * 4.9), (8 + math.cos(a) * 7.4, 8 + math.sin(a) * 7.4)], 1.5, W, (.9, .3), False)
    p = icon("dusk")
    p.poly([(8 + math.cos(math.pi + i * math.pi / 20) * 4.4, 10.4 + math.sin(math.pi + i * math.pi / 20) * 4.4) for i in range(21)], W)
    for a in (-2.7, -2.1, -1.57, -1.04, -.44):
        p.stroke([(8 + math.cos(a) * 5.6, 10.4 + math.sin(a) * 5.6), (8 + math.cos(a) * 8, 10.4 + math.sin(a) * 8)], 1.4, W, (.9, .3), False)
    p.stroke([(1, 11.9), (15, 11.9)], 1.3, W, smooth=False)
    p.stroke([(3.6, 14.2), (12.4, 14.2)], 1.1, W, smooth=False)
    p = icon("moon")
    p.disc(8, 8, 6.2, W)
    p.hole(10.9, 6.3, 5.3)
    p = icon("stand")
    p.disc(8, 2.8, 2, W)
    p.poly([(5, 5.4), (11, 5.4), (11.6, 10), (10.2, 10), (9.8, 7.6), (9.8, 15), (8.4, 15), (8, 11), (7.6, 15), (6.2, 15), (6.2, 7.6), (5.8, 10), (4.4, 10)], W)
    p = icon("run")
    p.disc(11.4, 2.7, 1.9, W)
    p.stroke([(10, 5.4), (7, 9), (10, 11), (8.6, 14.8)], 2, W, (1, .5), False)
    p.stroke([(7.4, 9), (4.6, 12), (1.6, 11.6)], 1.9, W, (1, .5), False)
    p.stroke([(9.6, 5.6), (6, 5.2), (3.6, 7.6)], 1.5, W, (1, .5), False)
    p.stroke([(9.8, 6), (12, 8.4), (14.6, 7.6)], 1.5, W, (1, .5), False)
    p = icon("fist")
    p.poly([(2, 6), (4, 3.6), (13, 3.6), (14.4, 5.4), (14.4, 10), (12, 12.8), (5, 12.8), (2, 10.4)], W)
    for x in (5.6, 8.2, 10.8):
        p.stroke([(x, 3.2), (x, 7.8)], .75, W, (1, 1), False, True)
    p.stroke([(2, 8.6), (6.4, 8.2), (8.6, 10)], .8, W, (1, .6), True, True)
    p = icon("seals")
    for s in (-1, 1):
        p.poly([(8 + s * .5, 1.2), (8 + s * 2, 2), (8 + s * 2.2, 6.6), (8 + s * 4.4, 9), (8 + s * 5.4, 14.6), (8 + s * 1.6, 14.6), (8 + s * .5, 10)], W)
    p.stroke([(8.6, 5.4), (5, 4.4), (3, 5.4)], 1.4, W)
    p.stroke([(7.4, 7.4), (11, 6.4), (13, 7.4)], 1.4, W)
    p = icon("jutsu")
    p.poly([(8, .8), (10.8, 4.4), (10.4, 6.6), (12.8, 5.6), (13.6, 10), (10.8, 14.6), (5, 14.8), (2.4, 11), (3.2, 6.8), (5, 8), (5.4, 4)], W)
    p.cut([(8, 7.2), (10, 10.4), (9.4, 13), (6.6, 13), (5.8, 10.6)])
    p = icon("shirt")
    p.poly([(5.4, 2), (8, 4), (10.6, 2), (15, 5), (13, 8.6), (11.4, 7.6), (11.4, 14.4), (4.6, 14.4), (4.6, 7.6), (3, 8.6), (1, 5)], W)
    p.stroke([(5.6, 2.4), (9.6, 8.4), (11.2, 8.4)], .8, W, (1, 1), False, True)
    p = icon("code")
    p.poly([(3, 3), (13, 3), (13, 13), (3, 13)], W)
    for y in (2.2, 13.8):
        p.round(1.4, y - 1.4, 14.6, y + 1.4, 1.3, W)
    for y, n in ((6, 6), (8, 4.4), (10, 5.4)):
        p.stroke([(5, y), (5 + n, y)], .8, W, (1, 1), False, True)
    p = icon("lock")
    p.round(2.8, 7, 13.2, 14.6, 1.4, W)
    p.stroke([(5, 7.6), (5, 4.6), (8, 1.9), (11, 4.6), (11, 7.6)], 1.7, W, (1, 1))
    p.hole(8, 10.2, 1.2)
    p.cut([(7.5, 10.4), (8.5, 10.4), (8.8, 12.8), (7.2, 12.8)])
    p = icon("open")
    p.round(2.8, 7, 13.2, 14.6, 1.4, W)
    p.stroke([(5, 7.6), (5, 4.4), (2.6, 1.9), (-.2, 4.4)], 1.7, W, (1, .6))
    p.hole(8, 10.2, 1.2)
    p.cut([(7.5, 10.4), (8.5, 10.4), (8.8, 12.8), (7.2, 12.8)])
    p = icon("flip")
    p.poly([(6.8, 2.6), (6.8, 13.4), (1.2, 13.4)], W)
    p.poly([(9.2, 2.6), (9.2, 13.4), (14.8, 13.4)], W)
    p.cut([(10.2, 7.2), (10.2, 12.4), (12.9, 12.4)])
    p = icon("note")
    p.disc(4.6, 12.6, 2.6, W, 2)
    p.disc(11.8, 11, 2.4, W, 1.9)
    p.poly([(5.8, 3.4), (14.2, 1.4), (14.2, 11), (12.8, 11), (12.8, 5), (7.2, 6.4), (7.2, 12.8), (5.8, 12.8)], W)
    p = icon("music_off")
    p.disc(4.6, 12.6, 2.6, W, 2)
    p.disc(11.8, 11, 2.4, W, 1.9)
    p.poly([(5.8, 3.4), (14.2, 1.4), (14.2, 11), (12.8, 11), (12.8, 5), (7.2, 6.4), (7.2, 12.8), (5.8, 12.8)], W)
    p.stroke([(.6, 2.4), (15, 13.6)], 3.4, W, (1, 1), False, True)
    p.stroke([(1.2, 2.6), (14.8, 13.4)], 1.5, W, (.8, .5), False)
    p = icon("paste")
    p.poly([(3, 7), (13, 7), (13, 14), (3, 14)], W)
    p.round(1.4, 12.6, 14.6, 15.4, 1.3, W)
    p.cut([(4.6, 5.4), (11.4, 5.4), (8, 11.6)])
    p.stroke([(8, .8), (8, 6.4)], 2, W, (1, 1), False)
    p.poly([(5, 5.4), (11, 5.4), (8, 9.8)], W)
    p = icon("camera")
    p.round(1, 4, 15, 13.6, 1.6, W)
    p.poly([(5, 4.4), (6.2, 2), (9.8, 2), (11, 4.4)], W)
    p.hole(8, 8.8, 3)
    p.disc(8, 8.8, 1.7, W)
    p = icon("next")
    p.poly([(4.6, 1.6), (12.6, 8), (4.6, 14.4), (7, 8)], W)
    p = icon("back")
    p.poly([(11.4, 1.6), (3.4, 8), (11.4, 14.4), (9, 8)], W)
    p = icon("tick")
    p.stroke([(1.6, 8.4), (6, 13), (14.6, 2.4)], 2.4, W, (.5, .2), False)
    p = icon("cross")
    p.stroke([(2.6, 2.6), (13.4, 13.4)], 2.2, W, (.5, .4), False)
    p.stroke([(13.4, 2.6), (2.6, 13.4)], 2.2, W, (.5, .4), False)
    p = icon("bolt")
    p.poly([(9.6, .8), (3, 9), (7.2, 8.6), (5.8, 15.2), (13, 6.6), (8.6, 7)], W)
    p = icon("scales")
    p.stroke([(8, 1.4), (8, 14.4)], 1.5, W, (1, 1), False)
    p.stroke([(1.6, 4.4), (14.4, 4.4)], 1.4, W, (1, 1), False)
    p.stroke([(4.6, 14.4), (11.4, 14.4)], 1.6, W, (1, 1), False)
    for x in (3.4, 12.6):
        p.poly([(x - 3, 9), (x + 3, 9), (x + 1.8, 11.6), (x - 1.8, 11.6)], W)
        p.stroke([(x, 4.4), (x - 2.6, 9)], .6, W, (1, 1), False)
        p.stroke([(x, 4.4), (x + 2.6, 9)], .6, W, (1, 1), False)
    p = icon("star")
    p.poly([(8 + math.cos(-math.pi / 2 + i * math.pi / 4) * (7.6 if i % 2 == 0 else 2.6), 8 + math.sin(-math.pi / 2 + i * math.pi / 4) * (7.6 if i % 2 == 0 else 2.6)) for i in range(8)], W)
    # ---- the sections
    p = icon("face")
    p.poly([(3, 2.4), (13, 2.4), (13.4, 9.4), (10.4, 13.8), (8, 14.8), (5.6, 13.8), (2.6, 9.4)], W)
    p.stroke([(4, 7.4), (5.4, 6.6), (6.9, 7.5)], 1, W, (.6, .5), True, True)
    p.stroke([(12, 7.4), (10.6, 6.6), (9.1, 7.5)], 1, W, (.6, .5), True, True)
    p.stroke([(6.4, 11.4), (9.6, 11.4)], .8, W, (.5, .5), False, True)
    p.stroke([(8.1, 8), (8.6, 9.6), (7.8, 9.8)], .6, W, (.4, .6), False, True)
    p = icon("eyes")
    p.poly([(.6, 8.6), (4, 4.4), (9, 3.4), (13, 5), (15.6, 9), (11.6, 11.8), (6, 12.4)], W)
    p.hole(8.3, 7.9, 3.4)
    p.disc(8.3, 7.9, 2.3, W)
    p.hole(8.3, 7.9, 1)
    p = icon("hair")
    p.poly([(1.4, 13.6), (2, 7), (.6, 5.4), (4, 4.4), (3.8, 1.2), (7.4, 3), (9.6, .4), (10.6, 3), (14.4, 2.4), (13.4, 5.4), (15.6, 7), (14, 8.4), (14.8, 13.8), (12.4, 9.4),
            (11.6, 11.4), (10.2, 8.2), (8.4, 11.6), (7, 8), (5.2, 10.8), (4.4, 8.6)], W)
    p = icon("body")
    p.poly([(5.6, 1), (10.4, 1), (10.6, 3.4), (14.6, 4.8), (15.2, 10.6), (12.6, 10.8), (12, 7.6), (11.4, 15), (4.6, 15), (4, 7.6), (3.4, 10.8), (.8, 10.6), (1.4, 4.8), (5.4, 3.4)], W)
    p.stroke([(8, 4.6), (8, 14)], .7, W, (.5, .4), False, True)
    p.stroke([(4.8, 7.2), (6.6, 8), (8, 7.4)], .7, W, (.5, .8), True, True)
    p.stroke([(11.2, 7.2), (9.4, 8), (8, 7.4)], .7, W, (.5, .8), True, True)
    p.stroke([(5.8, 10.8), (10.2, 10.8)], .6, W, (.4, .4), False, True)
    p = icon("marks")
    p.stroke([(3, 13.8), (6, 8), (11.6, 1.8)], 2.4, W, (.1, .2))
    p.stroke([(7.4, 14.6), (9.4, 10.4), (13.8, 5.4)], 2, W, (.1, .2))
    p.stroke([(1.4, 8.6), (3.2, 5.4), (6.8, 1.6)], 1.8, W, (.1, .2))
    p = icon("worn")
    p.poly([(12, 1), (14.8, 3.6), (5.4, 12), (4, 10.6)], W)
    p.stroke([(5.6, 10.8), (1.4, 14.8)], 1.5, W, (1, .3), False)
    for i in range(5):
        a = i * 2 * math.pi / 5 - .4
        p.disc(11.2 + math.cos(a) * 2.7, 4.6 + math.sin(a) * 2.7, 1.9, W)
    p.hole(11.2, 4.6, 1.3)
    p = icon("moves")  # somebody runs, arms back
    p.disc(11.6, 3.2, 2.1, W)
    p.stroke([(10.4, 5), (8.4, 7.4), (7, 9.8)], 3, W, (1, .9))
    p.stroke([(9.4, 6.2), (5.4, 5.4), (1.4, 6.6)], 1.5, W, (1, .4), False)
    p.stroke([(7.2, 9.6), (11, 10.4), (11.8, 13.8), (14.2, 14)], 1.8, W, (1, .5), False)
    p.stroke([(7, 9.8), (5.4, 12.6), (1.4, 13.6)], 1.8, W, (1, .5), False)
    return out


def cloth():
    """A hanging cloth, white, to be dyed: a rod, folds, a ragged hem."""
    w, h = 62, 170
    p = Piece(w, h)
    r = random.Random(12)
    hem = [(4 + (w - 8) * i / 14, h - 6 + (3.6 if i % 2 else 0) + r.uniform(-1.4, 1.4)) for i in range(15)]
    p.poly([(4, 5), (w - 4, 5)] + hem[::-1], "#d2d2d2")
    folds = [(4, 12, "#f4f4f4"), (12, 17, "#a8a8a8"), (22, 32, "#f4f4f4"), (33, 37, "#a0a0a0"), (44, 52, "#ececec"), (54, 58, "#8f8f8f")]
    for a, b, c in folds:
        d = r.uniform(-2, 2)
        p.poly([(a, 5), (b, 5), (b + d + 1.5, h * .6), (b + d, h - 10), (a + d + 1, h - 10), (a + d - .6, h * .55)], c)
    p.box(4, 5, w - 4, 9, "#7c7c7c")
    p.box(4, h - 26, w - 4, h - 24.4, "#7c7c7c")
    p.box(4, h - 23, w - 4, h - 22.2, "#8a8a8a")
    im = p.done()
    q = Piece(w, h)
    q.round(0, .6, w, 5.6, 2.4, INK)
    q.round(.8, 1.4, w - .8, 4.6, 1.6, "#6b4a30")
    q.box(3, 1.6, w - 3, 2.4, "#a9784a")
    im.alpha_composite(q.done())
    return im


def main():
    out = sys.argv[1] if len(sys.argv) > 1 else OUT
    os.makedirs(out, exist_ok=True)
    pieces = {"page": page(), "tag": tag(0), "tag_hover": tag(1), "tag_chosen": tag(2), "rope": rope(), "rail": rail(), "tray": tray(),
              "button": button(LACQ, 0), "button_hover": button(LACQ, 1), "button_off": button(LACQ, 2),
              "red": button(RED, 0), "red_hover": button(RED, 1), "red_off": button(RED, 2),
              "tile": tile(0), "tile_hover": tile(1), "tile_chosen": tile(2), "ring": ring(),
              "brush": brush(120, 14, 5), "line": brush(120, 4, 9), "knob": knob(False), "knob_hover": knob(True), "ground": ground(),
              "seal": seal(False), "seal_on": seal(True), "band": band(), "rod": rod(), "rays": rays(), "card": card(), "frame": frame(), "waves": waves(),
              "strip": strip(0), "strip_hover": strip(1), "strip_chosen": strip(2)}
    pieces.update(icons())
    size, x, y, row = 1024, 0, 0, 0
    sheet = Image.new("RGBA", (size, size), (0, 0, 0, 0))
    where = {}
    for name, p in sorted(pieces.items(), key=lambda e: -e[1].h):
        im = p.done()
        if x + im.width + 2 > size:
            x, y, row = 0, y + row + 2, 0
        assert y + im.height <= size, "the sheet is full"
        sheet.paste(im, (x, y))
        where[name] = [x, y, im.width, im.height]
        x += im.width + 2
        row = max(row, im.height)
    sheet.save(os.path.join(out, "ui.png"))
    with open(os.path.join(out, "ui.json"), "w") as f:
        json.dump({"_comment": "Generated by tools/uigen/gen_creator_ui.py", "size": size, "pieces": dict(sorted(where.items()))}, f, indent=1)
        f.write("\n")
    cloth().save(os.path.join(out, "cloth.png"))
    print(len(where), "pieces, used", y + row, "of", size)


if __name__ == "__main__":
    main()
