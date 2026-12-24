"""Ink pictures for the moments of childhood (data/noirm/childhood/*.json): washes, one brush, one touch of red.

    python3 tools/uigen/gen_scenes.py [out folder]

Writes textures/gui/creator/scenes.png: the moments below each other in the order of MOMENTS, 678 x 174 pixels each (three to a
GUI pixel), ink on nothing, so the paper shows through. client/creator/ChildhoodPage draws them.
"""
import math
import os
import random
import sys

import numpy as np
from PIL import Image, ImageDraw, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "../../src/main/resources/assets/noirm/textures/gui/creator")
MOMENTS = ["river", "stray", "storm", "academy", "bully", "scroll", "bells", "exam", "grave"]
W, H, S = 226, 58, 6            # GUI pixels, drawn six times as large, kept three times
INK, RED = (32, 20, 18), (172, 38, 28)


def noise(w, h, cells, seed):
    r = np.random.default_rng(seed)
    small = Image.fromarray((r.random((max(2, int(cells * h / w) + 1), cells)) * 255).astype(np.uint8))
    return np.asarray(small.resize((w, h), Image.BICUBIC), dtype=np.float32) / 255


class Scene:
    def __init__(self, seed):
        self.w, self.h = W * S, H * S
        self.r = random.Random(seed)
        self.seed = seed
        self.ink = np.zeros((self.h, self.w), np.float32)
        self.red = np.zeros((self.h, self.w), np.float32)

    def lay(self, mask, dark, red=False):
        to = self.red if red else self.ink
        if red:
            self.ink *= 1 - mask * .9
        np.copyto(to, 1 - (1 - to) * (1 - mask * dark))

    def mask(self, draw):
        im = Image.new("L", (self.w, self.h), 0)
        draw(ImageDraw.Draw(im))
        return im

    def shape(self, pts, dark=.92, soft=0., red=False, rough=.5):
        """Flat ink; {rough} GUI pixels of a trembling edge."""
        im = self.mask(lambda d: d.polygon([(x * S, y * S) for x, y in pts], fill=255))
        self.press(im, dark, soft, red, rough)

    def press(self, im, dark, soft, red, rough):
        self.seed += 7
        a = np.asarray(im.filter(ImageFilter.GaussianBlur(max(.8, soft * S))), dtype=np.float32) / 255
        if rough:
            ys, xs = np.mgrid[0:self.h, 0:self.w]
            dx = ((noise(self.w, self.h, 90, self.seed) - .5) * 2 * rough * S).astype(int)
            dy = ((noise(self.w, self.h, 90, self.seed + 1) - .5) * 2 * rough * S).astype(int)
            a = a[np.clip(ys + dy, 0, self.h - 1), np.clip(xs + dx, 0, self.w - 1)]
        grain = .78 + .34 * noise(self.w, self.h, 14, self.seed + 2) - .12 * noise(self.w, self.h, 240, self.seed + 3)
        self.lay(np.clip(a * grain, 0, 1), dark, red)

    def wash(self, pts, dark, fade, soft=.6):
        """A hill or a wall in thin ink: dark along its top, gone {fade} GUI pixels lower."""
        im = self.mask(lambda d: d.polygon([(x * S, y * S) for x, y in pts], fill=255))
        a = np.asarray(im.filter(ImageFilter.GaussianBlur(soft * S)), dtype=np.float32) / 255
        depth = np.cumsum(a > .3, axis=0) / S
        self.seed += 5
        a = a * np.clip(1 - depth / fade, 0, 1) ** 1.3 * (.55 + .6 * noise(self.w, self.h, 9, self.seed))
        self.lay(np.clip(a, 0, 1), dark)

    def disc(self, x, y, r, dark=.92, soft=0., red=False, ry=None, rough=.4):
        ry = ry or r
        self.shape([(x + r * math.cos(i * math.pi / 24), y + ry * math.sin(i * math.pi / 24)) for i in range(48)], dark, soft, red, rough)

    def stroke(self, pts, w, dark=.92, ends=(.3, .1), soft=0., red=False, rough=.35):
        out = []
        for i in range(len(pts) - 1):
            p0, p1, p2, p3 = pts[max(0, i - 1)], pts[i], pts[i + 1], pts[min(len(pts) - 1, i + 2)]
            for j in range(12):
                t = j / 12
                out.append(tuple(.5 * (2 * p1[q] + (p2[q] - p0[q]) * t + (2 * p0[q] - 5 * p1[q] + 4 * p2[q] - p3[q]) * t * t + (3 * p1[q] - p0[q] - 3 * p2[q] + p3[q]) * t ** 3) for q in (0, 1)))
        out.append(pts[-1])
        left, right = [], []
        n = len(out)
        for i, p in enumerate(out):
            a, b = out[max(0, i - 1)], out[min(n - 1, i + 1)]
            dx, dy = b[0] - a[0], b[1] - a[1]
            m = math.hypot(dx, dy) or 1
            t = i / max(1, n - 1)
            q = w / 2 * min(1, ends[0] + t * 5, ends[1] + (1 - t) * 5)
            left.append((p[0] - dy / m * q, p[1] + dx / m * q))
            right.append((p[0] + dy / m * q, p[1] - dx / m * q))
        self.shape(left + right[::-1], dark, soft, red, rough)

    # ---- what the pictures are made of

    def hills(self, y, rise, dark, fade, seed, soft=.6):
        r = random.Random(seed)
        pts = [(-4, y)]
        x = -4
        while x < W + 4:
            x += r.uniform(7, 19)
            pts.append((x, y - r.uniform(0, rise)))
        self.wash(pts + [(W + 4, H + 4), (-4, H + 4)], dark, fade, soft)

    def grass(self, x0, x1, y, n, tall, dark=.8):
        for _ in range(n):
            x = self.r.uniform(x0, x1)
            t = tall * self.r.uniform(.4, 1)
            k = self.r.uniform(-.5, .6)
            self.stroke([(x, y), (x + k * t * .3, y - t * .6), (x + k * t, y - t)], .7, dark, (1, .05), rough=.1)

    def child(self, x, y, tall, face=1, arms=((.34, .62), (.34, .62)), legs=(.12, -.12), crouch=0., spikes=5, dark=.95, bow=0.):
        """A small figure, feet at x, y. {arms}: where each hand is (out, height), the first on the side it faces."""
        t = tall
        hip = y - t * (.40 - crouch * .22)
        lean = face * (crouch * .16 + bow) * t
        neck = (x + lean, hip - t * (.30 - bow * .2))
        for k in legs:
            knee = (x + k * t * .9 + face * crouch * t * .22, (hip + y) / 2)
            self.stroke([(x + k * t * .3, hip), knee, (x + k * t, y)], t * .13, dark, (1, .8), rough=.15)
            self.stroke([(x + k * t - face * .02 * t, y - .3), (x + k * t + face * .12 * t, y)], t * .07, dark, (1, .5), rough=.1)
        self.shape([(neck[0] - .10 * t, neck[1]), (neck[0] + .10 * t, neck[1]), (x + .13 * t, hip + .05 * t), (x - .13 * t, hip + .05 * t)], dark, rough=.15)
        for i, (out, high) in enumerate(arms):
            side = face if i == 0 else -face
            hand = (neck[0] + side * out * t, y - high * t)
            mid = ((neck[0] + hand[0]) / 2 + side * .03 * t, (neck[1] + hand[1]) / 2 + .05 * t)
            self.stroke([(neck[0], neck[1] + .04 * t), mid, hand], t * .085, dark, (1, .7), rough=.12)
        hx, hy, hr = neck[0] + face * .02 * t, neck[1] - .125 * t, .16 * t
        self.disc(hx, hy, hr, dark, rough=.12)
        for i in range(spikes):
            a = -math.pi / 2 - face * (i - 1) * .52
            c, s = math.cos(a), math.sin(a)
            self.shape([(hx - s * hr * .5, hy + c * hr * .5), (hx + s * hr * .5, hy - c * hr * .5), (hx + c * hr * 1.75, hy + s * hr * 1.75)], dark, rough=.08)
        return hx, hy

    def roof(self, x, y, w, h, dark=.9):
        """A tiled roof with lifted corners, its ridge at x, y."""
        self.shape([(x - w * .5, y + h), (x - w * .57, y + h * .72), (x - w * .3, y + h * .52), (x - w * .16, y), (x + w * .16, y), (x + w * .3, y + h * .52),
                    (x + w * .57, y + h * .72), (x + w * .5, y + h)], dark, rough=.25)
        self.stroke([(x - w * .19, y - .4), (x + w * .19, y - .4)], 1.5, dark, (.6, .6))

    def tree(self, x, y, tall, seed, dark=.9, leaves=True):
        r = random.Random(seed)
        self.stroke([(x - 1, y), (x + tall * .03, y - tall * .3), (x - tall * .04, y - tall * .62)], tall * .10, dark, (1.5, .5))
        tips = []
        for a, n in ((-2.5, .42), (-2.0, .5), (-1.4, .52), (-.8, .46), (-.4, .40)):
            sx, sy = x, y - tall * r.uniform(.42, .62)
            ex, ey = sx + math.cos(a) * tall * n, sy + math.sin(a) * tall * n
            self.stroke([(sx, sy), ((sx + ex) / 2 + r.uniform(-1, 1), (sy + ey) / 2 + 1), (ex, ey)], tall * .035, dark, (1, .1))
            tips.append((ex, ey))
        if leaves:
            for ex, ey in tips:
                for _ in range(7):
                    self.disc(ex + r.gauss(0, tall * .11), ey + r.gauss(0, tall * .07), r.uniform(1.4, 3.4), r.uniform(.25, .7), .5, rough=1.2)
        return tips

    def spatter(self, n, x0, x1, y0, y1, red=False):
        for _ in range(n):
            self.disc(self.r.uniform(x0, x1), self.r.uniform(y0, y1), self.r.uniform(.2, .7), .7, red=red, rough=.1)

    def done(self):
        self.ink = np.clip(self.ink, 0, 1)
        fade = np.minimum(1, np.minimum(np.arange(self.w), np.arange(self.w)[::-1]) / (9. * S))
        edge = noise(self.w, self.h, 26, self.seed + 90)
        a_ink = self.ink * np.clip(fade[None, :] * 1.5 + (edge - .5) * .8 * (1 - fade[None, :]), 0, 1)
        alpha = 1 - (1 - a_ink) * (1 - self.red)
        k = np.where(alpha > 0, self.red / np.maximum(alpha, 1e-4), 0)[..., None]
        rgb = np.array(INK) * (1 - k) + np.array(RED) * k
        out = np.dstack([rgb, alpha * 255]).clip(0, 255).astype(np.uint8)
        return Image.fromarray(out, "RGBA").resize((W * 3, H * 3), Image.LANCZOS)


# ------------------------------------------------------------ the moments

def river():
    s = Scene(11)
    s.hills(20, 13, .5, 20, 3)
    s.hills(27, 8, .55, 13, 8)
    for i in range(15):
        y = 32 + i * 1.9
        x = s.r.uniform(-10, 120)
        n = s.r.uniform(40, 130)
        s.stroke([(x, y), (x + n * .3, y - 1.4), (x + n * .6, y + 1.2), (x + n, y - .6)], s.r.uniform(.5, 1.6), s.r.uniform(.35, .75), (.05, .05))
    s.wash([(-4, 38), (40, 36), (110, 41), (170, 37), (W + 4, 40), (W + 4, 62), (-4, 62)], .4, 30)
    s.shape([(-4, 60), (-4, 36), (18, 37), (34, 43), (43, 52), (46, 60)], .92, rough=.9)
    s.grass(2, 34, 41, 22, 13)
    # a small head and an arm where the water is fastest
    s.disc(128, 38.4, 3.2)
    for a in (-2.5, -1.9, -1.3, -.7):
        s.shape([(128 - 1.6, 37), (128 + 1.6, 37), (128 + math.cos(a) * 6, 38 + math.sin(a) * 6)], .92, rough=.1)
    s.stroke([(133, 41), (138, 35), (137, 29)], 1.7, ends=(1, .8))
    s.stroke([(120, 42.4), (128, 44), (141, 42.2), (150, 43.4)], 1.4, .85)
    s.stroke([(114, 45.6), (128, 47.6), (146, 46)], 1, .6)
    s.stroke([(168, 60), (176, 38), (186, 25), (205, 17)], 3.4, .9, (1, .2))
    s.stroke([(184, 28), (174, 24), (166, 26)], 1.1, .85)
    s.spatter(14, 108, 152, 28, 42)
    s.disc(66, 13, 6.4, .85, red=True)
    return s


def stray():
    s = Scene(23)
    s.wash([(-4, 6), (86, 10), (86, 62), (-4, 62)], .55, 60, .3)
    for x in (12, 30, 49, 67):
        s.stroke([(x, 9), (x + .6, 45)], .6, .5, rough=.2)
    s.stroke([(-2, 22), (87, 24)], .6, .45, rough=.2)
    s.shape([(84, 7), (92, 5), (93, 50), (85, 50)], .9)
    s.stroke([(-2, 51), (60, 50), (130, 52), (228, 50)], 1.3, .8, (.2, .1), rough=.6)
    s.child(104, 51, 27, 1, arms=((.44, .30), (.2, .4)), legs=(.15, -.18), crouch=1)
    # the dog: thin, ears down, one step back
    s.stroke([(140, 39), (149, 37), (159, 39)], 6.2, .93, (.8, .8), rough=.25)
    for x, k in ((141, -1), (145, 1), (156, -1), (160, .4)):
        s.stroke([(x, 41), (x + k, 46), (x - k * .6, 51)], 1.7, .93, (1, .8), rough=.12)
    s.stroke([(141, 38), (136, 34), (133, 33)], 4.4, .93, (1, .8), rough=.15)
    s.shape([(136, 30.4), (129, 32.4), (126.4, 35), (129, 36.6), (136, 36.6)], .93, rough=.12)
    s.shape([(135, 32), (139, 28.6), (140.4, 33.4)], .93, rough=.1)
    s.stroke([(160, 38), (166, 41), (165, 46)], 1.5, .93, (1, .2))
    s.stroke([(116.5, 43.5), (119, 42.6)], 1.8, .9, red=True)
    s.stroke([(194, 0), (194, 11)], .6, .8)
    s.disc(194, 17, 5.4, .85, red=True, ry=6.4)
    s.stroke([(189.6, 12.4), (198.4, 12.4)], 1.2)
    s.stroke([(189.6, 21.8), (198.4, 21.8)], 1.2)
    s.spatter(10, 100, 180, 52, 57)
    return s


def storm():
    s = Scene(37)
    for i in range(9):
        s.disc(20 + i * 25, 5 + s.r.uniform(-3, 4), s.r.uniform(14, 22), .5, 3, ry=9, rough=3)
    s.shape([(150, 9), (163, 8), (156, 20), (164, 19), (147, 42), (152, 26), (144, 27)], .95, red=True, rough=.3)
    s.hills(44, 6, .6, 14, 5)
    s.roof(62, 18, 72, 17)
    s.shape([(36, 34), (88, 34), (88, 52), (36, 52)], .9)
    for x in (45, 60, 75):  # lit paper windows
        a = np.asarray(s.mask(lambda d, x=x: d.rectangle([x * S - 4 * S, 38 * S, x * S + 4 * S, 47 * S], fill=255)), dtype=np.float32) / 255
        s.ink *= 1 - a * .8
        s.stroke([(x, 38), (x, 47)], .6, .8, (1, 1), rough=.1)
        s.stroke([(x - 4, 42.4), (x + 4, 42.4)], .6, .8, (1, 1), rough=.1)
    s.disc(60, 43.6, 1.9, .95, rough=.1)
    s.stroke([(60, 45), (60, 47)], 3, .95, (1, 1), rough=.1)
    s.stroke([(-2, 53), (110, 52), (228, 54)], 1.6, .85, (.3, .2), rough=.7)
    s.stroke([(196, 54), (200, 36), (189, 24), (172, 18)], 3, .9, (1, .1))
    s.stroke([(198, 34), (186, 34), (176, 30)], 1.2, .85)
    for _ in range(70):
        x, y = s.r.uniform(-4, W), s.r.uniform(-4, H)
        s.stroke([(x, y), (x - 2.2, y + 6), (x - 4.4, y + 12)], .45, .55, (.1, .1), rough=.05)
    return s


def academy():
    s = Scene(41)
    s.disc(172, 15, 9, .32, .4)
    s.disc(172, 15, 7.6, .1, 0)
    s.hills(36, 8, .5, 15, 6)
    s.roof(46, 13, 62, 13, .85)
    s.shape([(24, 25), (68, 25), (68, 51), (24, 51)], .8)
    s.roof(46, 3, 30, 8, .85)
    s.stroke([(-2, 52), (110, 51), (228, 52)], 1.2, .8, (.2, .1), rough=.6)
    for i, x in enumerate((88, 96, 105)):  # the others, going home
        s.child(x, 51 - i * .4, 17 + i, -1, arms=((.16, .42), (.16, .42)), dark=.5)
    s.child(150, 53, 29, 1, arms=((.46, .60), (.30, .5)), legs=(.24, -.24), spikes=6)
    s.shape([(172, 54), (172.6, 22), (178.4, 22), (179, 54)], .93, rough=.5)  # the post
    for y in (29, 33, 37):
        s.stroke([(171, y), (180, y - .8)], 1.4, .9, red=True, rough=.2)
    s.stroke([(166, 34), (160, 31)], .6, .7)
    s.stroke([(166, 37), (159, 38)], .6, .7)
    s.grass(140, 214, 55, 22, 6, .7)
    return s


def bully():
    s = Scene(53)
    s.disc(38, 15, 10, .85, red=True)
    s.hills(33, 9, .45, 16, 12)
    s.stroke([(-2, 49), (110, 48), (228, 50)], 1.4, .8, (.2, .1), rough=.6)
    for x, t in ((128, 38), (147, 43), (166, 37)):
        s.wash([(x - 6, 49), (x + 6, 49), (x + 40, 60), (x + 14, 60)], .6, 14)
        s.child(x, 49, t, -1, arms=((.24, .5), (.26, .55)), legs=(.13, -.13), spikes=4)
    s.child(82, 50, 26, 1, arms=((.2, .42), (.2, .42)), legs=(.1, -.1), spikes=6)
    s.shape([(97, 52.4), (107, 51.4), (107.6, 55.4), (98, 56.2)], .9, rough=.2)  # what they knocked out of your hands
    s.spatter(9, 92, 114, 50, 57)
    s.stroke([(206, 50), (209, 28), (202, 12)], 2.4, .85, (1, .3))
    s.stroke([(208, 26), (217, 18)], 1.1, .8)
    return s


def scroll():
    s = Scene(61)
    s.wash([(-4, 40), (W + 4, 34), (W + 4, 62), (-4, 62)], .5, 34)
    outline = [(52, 14), (100, 11), (150, 14), (178, 12), (180, 45), (150, 48), (100, 45), (50, 48)]
    a = np.asarray(s.mask(lambda d: d.polygon([(x * S, y * S) for x, y in outline], fill=255)).filter(ImageFilter.GaussianBlur(2)), dtype=np.float32) / 255
    s.ink *= 1 - a
    s.stroke(outline[:4], 1, .9, (1, 1))
    s.stroke(outline[4:], 1, .9, (1, 1))
    for x in (50, 179):
        s.stroke([(x, 8), (x + .4, 30), (x - .4, 52)], 6.4, .93, (1, 1))
        s.stroke([(x, 5), (x, 9)], 3, .93, (1, 1))
        s.stroke([(x, 51), (x, 55)], 3, .93, (1, 1))
    for i in range(9):  # writing nobody can read
        x = 62 + i * 5.4 + (30 if i > 4 else 0)
        yy = 17.
        while yy < (40 if i % 3 else 34):
            for _ in range(3):
                k = s.r.choice((0, 0, 1.2, 1.9))
                ox, oy = s.r.uniform(-.8, .8), s.r.uniform(-1, 1)
                s.stroke([(x + ox - 1.2 * math.cos(k), yy + oy - 1.2 * math.sin(k)), (x + ox + .2, yy + oy + .1), (x + ox + 1.2 * math.cos(k), yy + oy + 1.2 * math.sin(k))], .75, .85, (1, .3), rough=.15)
            yy += 4.6
    for r_, w in ((11, 1.7), (6.4, 1)):
        s.stroke([(102 + math.cos(i * .33 - 1.4) * r_, 30 + math.sin(i * .33 - 1.4) * r_) for i in range(19)], w, .9, (.6, .1), red=True)
    s.stroke([(208, 6), (199, 28), (194, 40)], 2, .9, (1, 1))
    s.stroke([(194, 40), (191.6, 45), (189, 50)], 3, .93, (.8, .05))
    s.disc(24, 44, 8, .9, ry=3.6)
    s.disc(24, 42.6, 5.4, .5, ry=2)
    return s


def bells():
    s = Scene(71)
    for x, w in ((60, 26), (100, 34), (150, 30)):  # smoke
        for i in range(8):
            s.disc(x + i * 4.4 + s.r.uniform(-3, 3), 34 - i * 5, w * .22 + i * 1.7, .34, 2, rough=2.6)
    for x, y, w in ((22, 38, 40), (58, 35, 34), (112, 38, 34), (150, 34, 48), (196, 38, 46)):
        s.roof(x, y, w, 10)
        s.shape([(x - w * .36, y + 9), (x + w * .36, y + 9), (x + w * .36, 60), (x - w * .36, 60)], .88)
    for x, y, t in ((56, 35, 15), (64, 36, 11), (148, 34, 17), (157, 35, 12), (114, 38, 11)):
        s.shape([(x - t * .25, y + 2), (x - t * .3, y - t * .35), (x - t * .08, y - t * .3), (x, y - t), (x + t * .14, y - t * .42), (x + t * .3, y - t * .55),
                 (x + t * .28, y + 2)], .9, red=True, rough=.5)
    # the tower and its bell
    for x in (186, 206):
        s.stroke([(x + (196 - x) * .25, 12), (x, 60)], 2.2, .95, (1, 1))
    s.stroke([(187, 30), (205, 42)], 1.2, .9)
    s.stroke([(205, 30), (187, 42)], 1.2, .9)
    s.roof(196, 3, 30, 8, .95)
    s.shape([(192.6, 13), (199.4, 13), (201, 21), (202.4, 23), (189.6, 23), (191, 21)], .95, rough=.15)
    for q in (1, -1):
        for d in (8, 11.4):
            s.stroke([(196 + q * d, 13), (196 + q * (d + 1.7), 18), (196 + q * d, 23)], .8, .75, (.2, .2))
    s.stroke([(40, 58), (74, 57), (112, 58)], 2, .95, (.3, .1))
    s.child(84, 57.4, 21, 1, arms=((.36, .5), (.3, .5)), legs=(.28, -.26), crouch=.2)
    return s


def exam():
    s = Scene(83)
    s.wash([(-4, 4), (W + 4, 4), (W + 4, 30), (-4, 30)], .6, 24, .5)
    for row in range(3):  # everyone watches
        for i in range(39):
            s.disc(4 + i * 5.8 + row * 2.6 + s.r.uniform(-.8, .8), 9 + row * 6 + s.r.uniform(-.7, .7), 1.9, .5 + row * .13, rough=.3)
    s.stroke([(-2, 27), (110, 26), (228, 27)], 2.6, .9, (1, 1), rough=.3)
    s.stroke([(-2, 52), (110, 51), (228, 53)], 1, .6, (.2, .1), rough=.7)
    s.wash([(46, 53), (92, 51), (92, 58), (40, 58)], .5, 9)
    s.child(78, 53, 30, 1, arms=((.48, .56), (.36, .34)), legs=(.32, -.36), crouch=.45, spikes=6)
    s.child(148, 53, 31, -1, arms=((.42, .7), (.42, .46)), legs=(.26, -.32), crouch=.25, spikes=3)
    for i in range(5):
        s.stroke([(98 + i * 2, 33 + i * 4.4), (120 + i, 32.4 + i * 4.4)], .6, .6, (.05, .1))
    s.shape([(126, 37.4), (119, 38.8), (126, 40)], .9, red=True, rough=.1)
    s.stroke([(126, 38.7), (131, 38.6)], 1, .9, red=True)
    s.spatter(16, 56, 100, 50, 57)
    return s


def grave():
    s = Scene(97)
    s.hills(30, 11, .45, 18, 21)
    s.stroke([(-2, 53), (60, 50), (130, 51), (228, 53)], 1.5, .85, (.2, .1), rough=.6)
    tips = s.tree(168, 53, 46, 4)
    s.shape([(119, 52), (119.6, 31), (123, 28.6), (129, 28.6), (131.8, 31), (132.4, 52)], .9, rough=.35)
    s.shape([(114, 53.6), (115, 50), (136, 50), (137.4, 53.6)], .93, rough=.35)
    for y in (34, 38, 42):
        a = np.asarray(s.mask(lambda d, y=y: d.rectangle([124.8 * S, y * S, 126.8 * S, (y + 2.4) * S], fill=255)), dtype=np.float32) / 255
        s.ink *= 1 - a * .6
    s.child(92, 52, 27, 1, arms=((.13, .5), (.13, .5)), legs=(.07, -.07), bow=.1, spikes=5)
    s.stroke([(110, 51), (109.4, 44)], .7, .9)
    s.disc(109.2, 43, 1.7, .9, red=True, rough=.2)
    for _ in range(16):
        x, y = s.r.choice(tips)
        s.disc(x + s.r.uniform(-56, 26), y + s.r.uniform(2, 40), s.r.uniform(.5, 1.1), .85, red=True, ry=.5, rough=.15)
    s.grass(20, 80, 54, 16, 6, .6)
    return s


def main():
    out = sys.argv[1] if len(sys.argv) > 1 else OUT
    sheet = Image.new("RGBA", (W * 3, H * 3 * len(MOMENTS)), INK + (0,))
    for i, name in enumerate(MOMENTS):
        sheet.paste(globals()[name]().done(), (0, i * H * 3))
    sheet.save(os.path.join(out, "scenes.png"))
    print(len(MOMENTS), "scenes")


if __name__ == "__main__":
    main()
