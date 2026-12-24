#!/usr/bin/env python3
"""Utsuro, the Hollow: the husk the Outer path calls up out of the ground (docs/WAVE_RINNEGAN.md). NOIRM's own design.

A seated giant of dead wood with nothing inside it: where a belly would be there is a hole, and in the hole hangs the wheel. Its
legs have become roots. Nine eyes, all shut; every life it swallows opens one. Its wrists are in irons, half a wheel of thorns
stands behind its head. Layer 1 is the body, layer 2 what the game places itself: a chain's link, the breath's head and coil.

  python3 tools/giantgen/gen_utsuro.py             writes assets/noirm/models/giant/utsuro.bin
  python3 tools/giantgen/gen_utsuro.py --look DIR  draws it from a few sides in plain clay as well
"""
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(__file__))
from mesh import *  # noqa: E402,F403

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, '../../src/main/resources/assets/noirm/models/giant/utsuro.bin')
SIDES = ((1, 'r'), (-1, 'l'))
rad = math.radians
RNG = np.random.default_rng(9)


def m(p, s):
    return (p[0] * s, p[1], p[2])


def ms(pts, s):
    return [m(p, s) for p in pts]


def rough(P, much, size, seed=0.0):
    """Moves places in and out along their own way out: old wood is never even."""
    P = np.asarray(P, float)
    c = P.reshape(-1, 3).mean(0)
    n = unit(P - c)
    q = P / size + seed
    h = np.sin(q[..., 0] * 1.7 + np.sin(q[..., 1] * .9) * 1.3) * np.cos(q[..., 1] * .6 + q[..., 2] * 1.1) + .5 * np.sin(q[..., 2] * 2.9 + q[..., 0] * 2.3 + q[..., 1])
    return P + n * (h * much)[..., None]


# ------------------------------------------------------------------ what turns
HEAD = np.array([0, 190, -6.])
bone('root', (0, 0, 0))
bone('trunk', (0, 24, 6), 'root')
bone('neck', (0, 156, 4), 'trunk')
bone('head', (0, 172, 0), 'neck')
bone('jaw', (0, 177, -2), 'head')
for s, d in SIDES:
    bone('arm_' + d, m((56, 143, 4), s), 'trunk')
    bone('fore_' + d, m((86, 78, -4), s), 'arm_' + d)
    bone('hand_' + d, m((58, 15, -72), s), 'fore_' + d)
    for f in range(4):
        bone(f'finger_{d}{f}', m((44 + f * 9.4, 9, -90 - (4 if f in (1, 2) else 0)), s), 'hand_' + d)
for i, r in enumerate((11, 19.5, 28.5)):
    bone(f'wheel_{i}', (0, 84, -14), 'trunk')

# ------------------------------------------------------------------ the trunk, hollow
Y_ = np.array([14, 26, 44, 66, 92, 118, 136, 148, 157, 164])
W_ = np.array([50, 56, 61, 63, 65, 66, 61, 48, 28, 18])
F_ = np.array([44, 45, 46, 48, 50, 48, 42, 33, 21, 15])
B_ = np.array([44, 48, 52, 55, 57, 55, 48, 38, 25, 17])
HOLE = (0, 86, 31, 50)  # x, y, half as wide, half as high


def trunk_at(a, y, grow=0.0):
    w, f, b = (np.interp(y, Y_, v) + grow for v in (W_, F_, B_))
    c, s = np.cos(a), np.sin(a)
    return np.stack([c * w, np.broadcast_to(y, np.shape(c * w)).astype(float), -np.where(s > 0, s * f, s * b)], -1)


def hole(y):
    """How far round from the front the hole's edge lies at a height."""
    t = np.clip(1 - ((y - HOLE[1]) / HOLE[3]) ** 2, 0, None)
    return np.arcsin(np.clip(HOLE[2] * np.sqrt(t) / np.interp(y, Y_, W_), 0, .95)) + .004


ys = np.concatenate([np.linspace(14, 34, 5), np.linspace(38, 134, 30), np.linspace(138, 164, 9)])
cols = 73
for grow, flip, tone in ((0, False, .5), (-7, True, .02)):
    P = []
    for y in ys:
        q = hole(y)
        a = np.linspace(math.pi / 2 + q, math.pi * 2.5 - q, cols)[::-1]
        p = trunk_at(a, y, grow)
        # bark: long ridges that wander as they climb
        ridge = np.sin(a * 17 + np.sin(y * .045) * 2.2) * 1.5 + np.sin(a * 41 + y * .05) * .6
        p = p + unit(p * [1, 0, 1]) * ridge[:, None]
        P.append(p)
    P = np.array(P)
    t = tone + (0 if flip else .16 * np.sin(np.linspace(math.pi / 2, math.pi * 2.5, cols) * 17 + np.sin(ys * .045)[:, None] * 2.2))
    grid('trunk', 1, P, BONE if not flip else PLATE, .1, t, flip=not flip)
rim = []
for k in np.linspace(0, 2 * math.pi, 56):  # the hole's lip, swollen like a healed wound
    y = HOLE[1] + math.sin(k) * HOLE[3]
    q = hole(np.array(y)) * (1 if math.cos(k) >= 0 else -1)
    rim.append(trunk_at(np.array(math.pi / 2 - q), y, -2.0))
tube('trunk', 1, rim, 9.5 + 1.6 * np.sin(np.arange(30) * 2.1), 8, TRIM, .3, up=(0, 0, -1), n=84, k=9, tone=.42)

# its back: a spine that broke through, and thorns
for i in range(10):
    y = 34 + i * 12.6
    p = trunk_at(np.array(1.5 * math.pi), y, 2)
    long = 9 + 15 * math.exp(-((i - 7) / 2.4) ** 2)
    ball('trunk', 1, p, (7.5, 5.4, 6), BONE, .2, k=9, m=6)
    tube('trunk', 1, [p, p + [0, 3, long * .55], p + [0, long * .8, long * 1.2]], [7, 5, .4], [6, 4, .4], HORN, .3, n=7, k=7)

# ribs: they come round from the back and bend into the hole, fingers that hold it open
for i in range(7):
    y = 124 - i * 12.4
    for s, d in SIDES:
        a0, a1 = 1.5 * math.pi - .25, math.pi / 2 + (hole(np.array(y)) - .02)
        path = []
        for j, a in enumerate(np.linspace(a0, a1, 13)):
            t = j / 12
            p = trunk_at(np.array(a), y + 9 * math.sin(t * math.pi) - 13 * t ** 2, 2.4)
            path.append(p * [-s, 1, 1])
        tip = path[-1] * np.array([.55, 1, .86]) + [0, -5, 5]
        path.append(tip)
        tube('trunk', 1, path, [4, 7.5, 8, 7.6, 7, 6, .5], [3, 5, 5.4, 5, 4.4, 4, .5], MASK, .25 + i * .02, up=(0, 1, 0), n=30, k=8, tone=.62)

# the wheel in it: three rings on six spokes, each ring turning its own way
for i, r in enumerate((11, 19.5, 28.5)):
    ring(f'wheel_{i}', 1, (0, 84, -14), (0, 0, -1), r, 2.6 - i * .35, GLOW, .5, n=40, k=6, tone=1)
    for j in range(6):
        q = j * math.pi / 3 + i * .35
        a, b = (0, r - 8.2), (r - 8.2, r)
        lo = 4.5 if i == 0 else (11 if i == 1 else 19.5)
        tube(f'wheel_{i}', 1, [(math.cos(q) * lo, 84 + math.sin(q) * lo, -14), (math.cos(q) * r, 84 + math.sin(q) * r, -14)], [1.5, 1], [1.5, 1], HORN, .5, n=3, k=5)
ball('wheel_0', 1, (0, 84, -14), 4.4, GLOW, .5, k=12, m=8, tone=1)
for s in (1, -1):  # what it hangs from
    for y0, y1 in ((132, 113), (38, 56)):
        tube('trunk', 1, [(s * 20, y0, 4), (s * 12, (y0 + y1) / 2, -8), (s * 3, y1, -13)], [5, 3, 1.2], None, SINEW, .4, n=8, k=6, tone=.3)

# ------------------------------------------------------------------ legs that became roots
for s, d in SIDES:
    thigh = tube('root', 1, ms([(22, 26, 8), (58, 34, -8), (96, 27, -30)], s), [44, 42, 36], [38, 36, 32], BONE, .1, n=16, k=14, tone=.5)
    ball('root', 1, m((98, 25, -32), s), (20, 19, 19), BONE, .1, k=14, m=9)
    y0 = 20 if s > 0 else 13
    tube('root', 1, ms([(98, 24, -32), (62, y0, -58), (14, y0 - 2, -62), (-24, y0 - 4, -50)], s), [34, 30, 25, 15], [30, 25, 20, 11], BONE, .12, n=22, k=13, tone=.45)
    tube('root', 1, ms([(-20, y0 - 4, -52), (-36, 6, -58), (-52, 0, -74)], s), [13, 9, 1], None, SINEW, .2, n=9, k=8)
for j in range(34):  # and hold on to the ground all round
    a = j / 34 * 2 * math.pi + RNG.normal(0, .05)
    r0, far = 50 + RNG.uniform(0, 26), RNG.uniform(105, 178)
    if abs(math.sin(a) - 1) < .06:
        far = 95
    w = RNG.uniform(7, 15)
    ca, sa = math.cos(a), -math.sin(a)
    bend = RNG.normal(0, .22)
    pts = [(ca * r0, RNG.uniform(16, 26), sa * r0 * .8)]
    for t in (.35, .6, .8, 1):
        q = a + bend * t * 1.6
        r = r0 + (far - r0) * t
        pts.append((math.cos(q) * r, 12 * (1 - t) ** 1.3 + 3 * math.sin(t * 7 + j) * (1 - t), -math.sin(q) * r * .92))
    pts[-1] = (pts[-1][0], -4, pts[-1][2])
    tube('root', 1, pts, [w * 1.3, w, w * .8, w * .55, w * .2], None, SINEW, .15, n=16, k=8, tone=.42 + RNG.uniform(-.08, .1))
for j in range(16):  # strands that climb it
    a = j / 16 * 2 * math.pi + .2
    if abs(math.cos(a)) < .5 and math.sin(a) > 0:
        continue
    y0 = 16
    path = [trunk_at(np.array(a + .25 * math.sin(t * 5 + j)), y0 + t * RNG.uniform(60, 110), 2.0) for t in np.linspace(0, 1, 9)]
    tube('trunk', 1, path, [9, 7, 5, 3, .5], [6, 4, 3, 2, .5], SINEW, .2, up=(0, 0, -1), n=22, k=7, tone=.4)

# ------------------------------------------------------------------ arms, too long, in irons
for s, d in SIDES:
    a, f, h = 'arm_' + d, 'fore_' + d, 'hand_' + d
    ball(a, 1, m((57, 142, 4), s), (22, 20, 21), BONE, .1, k=16, m=10)
    tube(a, 1, ms([(54, 143, 4), (74, 122, 6), (85, 98, 3), (86, 78, -4)], s), [34, 31, 27, 25], [32, 29, 25, 24], BONE, .1, up=(0, 0, 1), n=18, k=14)
    ball(f, 1, m((86.5, 77, -4), s), (13.5, 13, 13.5), BONE, .1, k=13, m=8)
    tube(f, 1, ms([(87, 80, 2), (92, 86, 16), (93, 97, 27)], s), [12, 8, .5], None, HORN, .2, n=8, k=8)  # the elbow's thorn
    tube(f, 1, ms([(86, 78, -4), (82, 56, -28), (70, 32, -54), (58, 16, -72)], s), [25, 26, 21, 17], [24, 24, 20, 16], BONE, .1, up=(0, 1, 0), n=20, k=14)
    for j in range(5):  # sinews laid round the arm
        q0 = j * 1.257
        A, B = np.array(m((57, 138, 4), s)), np.array(m((86, 80, -4), s))
        path = []
        for t in np.linspace(0, 1, 9):
            c = A + (B - A) * t + np.array([s * 11 * math.sin(t * math.pi), 0, 2 * math.sin(t * math.pi)])
            r = 15.5 - 3 * t
            path.append(c + np.array([math.cos(q0 + t * 2.4) * r, 0, math.sin(q0 + t * 2.4) * r]))
        tube(a, 1, path, [2, 6, 5, 1], [1.5, 4, 3.4, 1], SINEW, .2, n=18, k=6, tone=.42)
    # shoulder: three thorns
    for j, (dx, dy, dz, l, w) in enumerate(((.55, .8, .1, 48, 15), (.75, .45, .5, 34, 12), (.3, .85, -.4, 28, 10))):
        o = np.array([dx, dy, dz]) / math.sqrt(dx * dx + dy * dy + dz * dz)
        p = np.array([57, 146, 4.]) + o * 12
        tube(a, 1, ms([p, p + o * l * .5 + [3, 4, 0], p + o * l + [-6, 14, 0]], s), [w, w * .7, .5], None, HORN, .25, n=10, k=9)
    # irons
    for y, z, x, r in ((26, -61, 65.5, 15.5), (21, -66.5, 62, 15)):
        ring(f, 1, m((x, y, z), s), m((-12, -16, -18), s), r, 6.4, ROPE, .4, n=26, k=8, tone=.55)
    # the hand lies on the land
    tube(h, 1, ms([(60, 18, -69), (57, 12.5, -80), (58, 9.5, -92)], s), [21, 33, 38], [15, 13, 10], BONE, .1, up=(1, 0, 0), n=8, k=12)
    for fi in range(4):
        x = 44 + fi * 9.4
        z = -90 - (4 if fi in (1, 2) else 0)
        l = (33, 40, 38, 29)[fi]
        spread_ = (fi - 1.5) * 3.2
        tube(f'finger_{d}{fi}', 1, ms([(x, 10, z + 4), (x + spread_ * .4, 15, z - l * .36), (x + spread_, 9, z - l * .72), (x + spread_ * 1.25, 1.5, z - l)], s), [10, 9.4, 8, 3], [9.5, 9, 7.4, 3], BONE, .1, up=(1, 0, 0), n=13, k=9)
        tube(f'finger_{d}{fi}', 1, ms([(x + spread_ * 1.1, 7, z - l * .82), (x + spread_ * 1.3, 4.5, z - l * 1.04), (x + spread_ * 1.4, -1, z - l * 1.2)], s), [6, 4.6, .4], [4, 3, .4], HORN, .2, up=(1, 0, 0), n=7, k=7)
    tube(h, 1, ms([(48, 12, -76), (34, 12, -80), (24, 8, -92), (21, 1, -102)], s), [13, 11, 9, 2.5], [11, 9.6, 8, 2.5], BONE, .1, n=12, k=9)

# ------------------------------------------------------------------ neck and head
tube('neck', 1, [(0, 150, 6), (0, 162, 4), (0, 176, 0)], [38, 29, 30], [34, 27, 28], BONE, .1, up=(1, 0, 0), n=8, k=16)
for j in range(9):
    a = j / 9 * 2 * math.pi
    c, s_ = math.cos(a), math.sin(a)
    tube('neck', 1, [(c * 22, 148, 6 + s_ * 20), (c * 15.5, 162, 4 + s_ * 14.5), (c * 17, 176, s_ * 16)], [4, 6, 3], [3, 4, 3], SINEW, .15, n=9, k=6, tone=.4)

EYES = [(0, 21.5, 7.6), (-10.8, 4.5, 6.0), (10.8, 4.5, 6.0), (-13.6, 18.5, 4.5), (13.6, 18.5, 4.5), (-21.6, 9.6, 3.9), (21.6, 9.6, 3.9), (-9.6, 31.6, 3.5), (9.6, 31.6, 3.5)]


def head_at(x, y, grow=0.0):
    """The face's front at x, y from the head's middle: z."""
    r = np.sqrt(np.clip(1 - (np.asarray(x) / 30.5) ** 2 - (np.asarray(y) / 36.0) ** 2, 0, None))
    return -(r ** .82) * 31 - grow


def dent(x, y, at, sig):
    return np.exp(-((x - at[0]) / sig[0]) ** 2 - ((y - at[1]) / sig[1]) ** 2)


R, C = 46, 60
th = np.linspace(.02, math.pi * .81, R)
ph = np.arange(C) / C * 2 * math.pi
T, PH = np.meshgrid(th, ph, indexing='ij')
x = np.sin(T) * np.cos(PH) * 30.5
y = np.cos(T) * 36
z = -np.sign(np.sin(PH)) * (np.abs(np.sin(T) * np.sin(PH)) ** .82) * np.where(np.sin(PH) > 0, 31, 33)
narrow = 1 - .42 * np.clip((-y - 2) / 32, 0, 1) ** 1.1      # it narrows to the jaw
x = x * narrow
front = np.clip(np.sin(PH), 0, 1) ** .6
ax = np.abs(x)
z += front * (3.4 * dent(ax, y, (10.8, 5), (7.5, 5)) + 7.5 * dent(ax, y, (15, -12), (5.5, 8)))   # sockets, hollow cheeks
z -= front * (4.2 * dent(ax, y, (10, 11.8), (8.5, 2.6)) + 8.5 * dent(x, y, (0, -3.5), (3.2, 6.5)) + 3.2 * dent(x, y, (0, 5), (2.6, 7)) + 4.0 * dent(ax, y, (17.5, -3.0), (5, 3.0)))   # brow, nose, cheekbones
z -= front * 2.4 * dent(x, y, (0, -15), (10, 2.4))      # the lip
for ex, ey, er in EYES:
    z += front * er * .28 * dent(x, y, (ex, ey), (er * 1.15, er * .95))
grain = np.sin(PH * 23 + np.sin(y * .12) * 2) * .35 * (1 - front * .6)
P = np.stack([x, y, z], -1)
P = P + unit(P) * grain[..., None] + HEAD
tone = .52 + .10 * np.sin(PH * 23 + np.sin(y * .12) * 2) * (1 - front * .7) - .25 * front * dent(ax, y, (15.5, -13), (5, 8)) - .2 * front * dent(ax, y, (10.8, 5), (8, 6))
CUT = int(np.argmin(np.abs(np.cos(th) * 36 + 15.5)))      # the mouth's line runs all the way round to the hinge
back_ = np.clip(-np.sin(PH) + .15, 0, 1)                  # behind the ears it is one piece
grid('head', 1, P[:CUT + 1][::-1], MASK, .1, tone[:CUT + 1][::-1], closed=True)
grid('neck', 1, np.where((back_ > 0)[..., None], P, P * [.8, 1, .8] + HEAD * [0, 0, .2])[CUT:][::-1], MASK, .1, tone[CUT:][::-1] - .1, closed=True)
low = slice(int(C * .0), int(C * .5) + 1)
jawP = P[CUT:, low].copy()
grid('jaw', 1, jawP[::-1], MASK, .15, tone[CUT:, low][::-1])
grid('jaw', 1, (jawP - unit(P[CUT:, low] - HEAD) * 3.2)[::-1], PLATE, .15, .05, flip=True)
tube('jaw', 1, jawP[0], [1.4, 2.0, 2.2, 2.0, 1.4], [1.6, 2.8, 3.0, 2.8, 1.6], HORN, .2, n=30, k=7, tone=.1)
tube('head', 1, P[CUT, low], [1.4, 2.0, 2.4, 2.0, 1.4], [1.6, 2.8, 3.2, 2.8, 1.6], HORN, .2, n=30, k=7, tone=.1)


def face(ex, ey, grow=0.0):
    k = (np.abs(dent(abs(ex), ey, (10.8, 5), (7.5, 5)))) * 3.4
    return np.array([ex, ey, float(head_at(ex, ey, grow)) + k]) + HEAD


for i, (ex, ey, er) in enumerate(EYES):
    c = face(ex, ey, 0)
    out = unit(np.array([ex / 30.5 ** 2 * 900, (ey) / 36 ** 2 * 900, -31.]))
    c = c - out * er * .45
    side = unit(np.cross([0, 1, 0], out))
    up = np.cross(out, side)
    name = bone(f'eye_{i}', c, 'head')
    # the eye: pale, with the wheel's rings laid on it
    k_, m_ = 18, 12
    ball(name, 1, c, er * .94, GLOW, .5, k=k_, m=m_, tone=.35)
    for r in ((.22, .48, .74) if er > 5 else (.3, .66)):
        ring(name, 1, c + out * er * math.sqrt(1 - r * r) * .95, out, er * r, er * .10, HORN, .5, n=26, k=5, tone=0)
    ball(name, 1, c + out * er * .93, er * .09, HORN, .5, k=8, m=5, tone=0)
    # two lids that meet in a line: each a cap round the eye's own side to side
    for sg, lid in ((1, 'up'), (-1, 'low')):
        lb = bone(f'lid_{i}_{lid}', c, 'head')
        rows, cs = 9, 17
        L = np.zeros((rows, cs, 3))
        for r_, v in enumerate(np.linspace(0, 1, rows)):
            for c_, q in enumerate(np.linspace(-1, 1, cs)):
                lon = q * rad(84)
                lat = (v * rad(82) if sg > 0 else -v * rad(82)) - rad(14) * math.cos(q * math.pi / 2)
                bulge = 1.10 + .07 * math.sin(v * math.pi)
                L[r_, c_] = c + (side * math.sin(lon) * math.cos(lat * .75) + up * math.sin(lat) * math.cos(lon * .55) + out * math.cos(lon) * math.cos(lat)) * er * bulge
        grid(lb, 1, L if sg > 0 else L[::-1], MASK, .3, np.linspace(.42, .62, rows)[:, None] if sg > 0 else np.linspace(.55, .40, rows)[:, None])
        edge = L[0]
        tube(lb, 1, edge, [.3, er * .20, er * .24, er * .20, .3], [.3, er * .16, er * .18, er * .16, .3], HORN, .4, up=tuple(up), n=18, k=6, tone=0)
    # a tear's track under the two old ones
    if i in (1, 2):
        s = 1 if ex > 0 else -1
        tr = [face(ex + s * dx, ey - 5.5 - dy, .7) for dx, dy in ((0, 0), (1.2, 7), (.5, 15), (1.5, 23))]
        tube('head', 1, tr, [3.0, 2.2, 1.6, .3], [1, 1, 1, .3], HORN, .5, up=(1, 0, 0), n=12, k=6, tone=0)

# half a wheel stands behind the head: nine thorns on a broken hoop
hoop = [(math.cos(rad(a)) * 45, 197 + math.sin(rad(a)) * 40, 21) for a in np.linspace(-24, 204, 34)]
tube('head', 1, hoop, 6.4 + 1.4 * np.sin(np.arange(17) * 1.7), 5.4, SINEW, .4, up=(0, 0, 1), n=70, k=8, tone=.3)
for j in range(9):
    a = rad(-14 + j * 26)
    o = np.array([math.cos(a), math.sin(a), 0])
    p = np.array([0, 197, 21]) + o * [44, 39, 0]
    l = 24 + 10 * math.sin(j / 8 * math.pi)
    tube('head', 1, [p - o * 21 + [0, 0, -5], p, p + o * l * .55 + [0, 0, 3], p + o * l + [0, 4, -3]], [5, 9, 6.4, .4], [4, 8, 5.6, .4], HORN, .5, up=(0, 0, 1), n=14, k=8)

# splinters for teeth, above and below
for j in range(12):
    q = int(round(C * (.055 + .39 * j / 11)))
    for on, sg in (('head', -1), ('jaw', 1)):
        p = P[CUT, q] - unit((P[CUT, q] - HEAD) * [1, 0, 1]) * 2.6
        l = (6.8 + 2.6 * math.sin(j * 2.4 + sg)) * (1 if (j + (sg > 0)) % 3 else .55)
        tube(on, 1, [p, p + [0, sg * l, .8]], [4.2, .4], [3.4, .4], HORN, .4, n=3, k=6, tone=.25)
Q = np.array([[HEAD + [math.cos(q) * r * .72, -14.5, -math.sin(q) * r] for q in np.linspace(0, 2 * math.pi, 26)] for r in (.5, 12, 23)])
grid('head', 1, Q, PLATE, .15, 0.0, flip=True)
grid('head', 1, Q, PLATE, .15, 0.0)
for j in range(7):  # dead roots for a beard
    q = rad(28 + j * 20.7)
    p = np.array([math.cos(q) * 11, 160.5, -6 - math.sin(q) * 13])
    l = 26 + 14 * math.sin(j / 6 * math.pi) + RNG.uniform(-4, 4)
    tube('jaw', 1, [p, p + [RNG.normal(0, 1.5), -l * .5, -4], p + [RNG.normal(0, 3), -l, 1]], [4.6, 3.4, .4], None, SINEW, .4, n=9, k=6, tone=.35)

# ------------------------------------------------------------------ layer 2: pieces the game lays out itself, each round 0,0,0
bone('link', (0, 0, 0))
A = np.linspace(0, 2 * math.pi, 29)
path = np.stack([np.zeros(29), np.sin(A) * 5.6 + np.sign(np.sin(A)) * 2.4 * np.abs(np.sin(A)) ** .3, np.cos(A) * 4.2], -1)
T_ = unit(np.gradient(path, axis=0))
T_[0] = T_[-1] = unit(T_[0] + T_[-1])
b = np.arange(8) / 8 * 2 * math.pi
o_ = unit(np.cross(T_, [1, 0, 0]))
P = path[:, None] + (o_[:, None] * np.cos(b)[None, :, None] + np.array([1, 0, 0])[None, None] * np.sin(b)[None, :, None]) * 1.55
grid('link', 2, P, ROPE, 0, .55, closed=True, flip=True)

# the breath: a drawn-out thing of wind and hair with a face like a mask that has been cried off
bone('wind_head', (0, 0, 0))
bone('wind_jaw', (0, -3, 4), 'wind_head')
rows = np.linspace(0, 1, 22)
prof = np.interp(rows, [0, .12, .3, .5, .7, .86, 1], [.4, 5.2, 7.2, 9.6, 12, 11, 8])
top = np.interp(rows, [0, .2, .45, .6, .8, 1], [.5, 3.5, 5.5, 9, 9.5, 7])
k_ = np.arange(20) / 20 * 2 * math.pi
P = np.stack([np.cos(k_)[None] * prof[:, None], np.where(np.sin(k_) > 0, np.sin(k_)[None] * top[:, None], np.sin(k_)[None] * 2.6) + 1, np.broadcast_to((-26 + rows * 40)[:, None], (22, 20))], -1)
sock = np.exp(-((np.abs(P[..., 0]) - 6) / 2.6) ** 2 - ((P[..., 2] + 3) / 5) ** 2) * (np.sin(k_) > .2)
P[..., 1] -= sock * 3.4
grid('wind_head', 2, P, BONE, 0, .7 - sock * .7, closed=True, flip=True)
for s in (1, -1):
    ball('wind_head', 2, (s * 6, 5.6, -3.5), (2.0, 1.3, 2.4), GLOW, 0, k=9, m=6, tone=1)
    tube('wind_head', 2, [(s * 6, 8, 6), (s * 12, 15, 20), (s * 11, 18, 42), (s * 15, 27, 60)], [5, 4, 2.8, .4], None, HORN, 0, n=15, k=7)
    tube('wind_head', 2, [(s * 4, 1, -23), (s * 13, -1, -20), (s * 22, 5, -2), (s * 25, 3, 26)], [1.6, 1.5, 1.2, .3], None, MANE, 0, n=14, k=5)
    for j in range(6):
        tube('wind_head', 2, [(s * (1.6 + j * 1.15), -1, -24 + j * 4.4), (s * (1.6 + j * 1.15), -5.4 + (j % 2) * 1.6, -23.6 + j * 4.4)], [1.8, .3], None, BONE, 0, n=3, k=5, tone=.85)
P2 = P[2:].copy()
P2[..., 1] = np.where(P2[..., 1] > 0, -1.0, P2[..., 1] * 1.6 - 1.5) - 2
P2[..., 0] *= .86
grid('wind_jaw', 2, P2, BONE, 0, .5, closed=True, flip=True)
for j in range(11):  # its mane streams back
    q = rad(-20 + j * 22)
    p = np.array([math.cos(q) * 10, 2 + math.sin(q) * 8, 10])
    tube('wind_head', 2, [p, p * [1.6, 1.7, 1] + [0, 0, 16], p * [1.5, 1.5, 1] + [0, 0, 44]], [6, 5, .4], [3, 2, .4], MANE, 0, n=10, k=6, shape='lens')
bone('wind_coil', (0, 0, 0))
rows = np.linspace(0, 1, 7)
P = np.stack([np.cos(k_)[None] * 8.6 * np.ones((7, 1)), np.sin(k_)[None] * 8.6 * np.ones((7, 1)), np.broadcast_to((-9 + rows * 18)[:, None], (7, 20))], -1) * [1, 1, 1]
P[..., :2] *= (1 + .10 * np.sin(rows * math.pi))[:, None, None]
grid('wind_coil', 2, P, BONE, 0, np.tile(np.where(np.sin(k_) > -.3, .55, .8), (7, 1)), closed=True, flip=True)
for s in (0,):
    petal('wind_coil', 2, (0, 7.5, -6), (0, 22, 13), (0, .3, -1), 9, MANE, 0, curl=.2, cup=.4, thick=.8, rows=7)

if __name__ == '__main__':
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    print('bones %d, pieces %d, faces %d' % save(OUT), os.path.getsize(OUT) // 1024, 'KB')
    if '--look' in sys.argv:
        from look import shot
        folder = sys.argv[sys.argv.index('--look') + 1]
        os.makedirs(folder, exist_ok=True)
        which = sys.argv[sys.argv.index('--look') + 2:] or ['front', 'side', 'back', 'face', 'wind']
        views = {'front': ({1}, 14, 4, (620, 620), {}, (0, 112, 0), 290), 'side': ({1}, -62, 4, (620, 620), {}, (0, 112, 0), 290), 'back': ({1}, 200, 8, (620, 620), {}, (0, 112, 0), 290),
                 'face': ({1}, 12, 2, (620, 620), {'jaw': (-16, 0, 0), 'lid_0_up': (-64, 0, 0), 'lid_0_low': (56, 0, 0)}, (0, 196, -10), 110), 'wind': ({2}, 40, 14, (620, 620), {}, (0, 6, 14), 110)}
        for w in which:
            layers, yaw, pitch, size, stance, centre, tall = views[w]
            shot(layers, yaw, pitch, size, stance=stance, centre=centre, tall=tall, skip=('link', 'wind_coil') if w == 'wind' else ()).save(f'{folder}/{w}.png')
