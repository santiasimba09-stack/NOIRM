#!/usr/bin/env python3
"""Utsuro, the Hollow: the husk the Outer path calls up out of the ground (docs/WAVE_RINNEGAN.md, _2). NOIRM's own design.

A colossus grown, not carved: one withered tree that took the shape of a starved, stooping body. Every limb is a braid of dead
strands wound round a hollow, its back is a wood of broken trunks, its arms hang to its shins. Where a belly would be there is a
hole, ribs hold it open, and in it hangs the wheel. Nine eyes, all shut; every life it swallows opens one. Its wrists are in
irons, half a wheel of thorns stands behind its head, its mouth is a split from ear to ear. It is modelled standing; the game
folds it to sit (HuskView). Layer 1 is the body, layer 2 what the game places itself: a chain's link, the breath's head and coil.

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


# ------------------------------------------------------------------ what turns (HuskView knows these places by heart)
HEAD = np.array([0, 318, -46.])
HIP, KNEE, ANKLE = (23, 164, 4), (31, 90, -10), (30, 15, 6)
SHOULDER, ELBOW, WRIST = (60, 268, 0), (83, 188, 9), (78, 106, -10)
bone('root', (0, 0, 0))
bone('hips', (0, 172, 5), 'root')
bone('trunk', (0, 184, 8), 'hips')
bone('neck', (0, 290, -14), 'trunk')
bone('head', (0, 303, -30), 'neck')
bone('jaw', (0, 306, -34), 'head')
for s, d in SIDES:
    bone('leg_' + d, m(HIP, s), 'hips')
    bone('shin_' + d, m(KNEE, s), 'leg_' + d)
    bone('foot_' + d, m(ANKLE, s), 'shin_' + d)
    bone('arm_' + d, m(SHOULDER, s), 'trunk')
    bone('fore_' + d, m(ELBOW, s), 'arm_' + d)
    bone('hand_' + d, m(WRIST, s), 'fore_' + d)
    for f in range(4):
        bone(f'finger_{d}{f}', m((62 + f * 8.6, 74, -16), s), 'hand_' + d)
        bone(f'tip_{d}{f}', m((60 + f * 9.6, 50, -20), s), f'finger_{d}{f}')
WHEEL = (0, 226, -13)
for i, r in enumerate((9, 16, 23)):
    bone(f'wheel_{i}', WHEEL, 'trunk')


# ------------------------------------------------------------------ how it is grown
def braid(name, pts, wide, strands=6, twist=1.6, order=.1, n=16, seed=0, mat=BONE, tone=.5, flat=1.0, up=(0, 0, 1), swell=None, loose=0.0, k=7):
    """A limb: a dark core with strands wound round it, each thick and thin at its own places. flat: how deep it is against how wide."""
    rng = np.random.default_rng(seed + 100)
    path = curve(pts, n)
    w = spread(wide, n) / 2
    if swell is not None:
        w = w * (1 + swell(np.linspace(0, 1, n)))
    tube(name, 1, path, w * 1.36, w * 1.36 * flat, SINEW, order, up=up, k=9, tone=.16, straight=True)
    T, X, Y = frames(path, up)
    t = np.linspace(0, 1, n)
    for i in range(strands):
        a = i / strands * 2 * math.pi + rng.uniform(-.18, .18) + twist * t + .22 * np.sin(t * rng.uniform(4, 8) + rng.uniform(0, 6))
        own = 1 + .24 * np.sin(t * rng.uniform(5, 9) + rng.uniform(0, 6))
        r = w * (.62 + loose * np.sin(t * math.pi))
        c = path + X * (np.cos(a) * r)[:, None] + Y * (np.sin(a) * r * flat)[:, None]
        thick = w * 2 * (1.62 / strands ** .72) * own
        tube(name, 1, c, thick, thick * .84, mat, order + .02 * i, up=up, k=k, tone=tone + rng.uniform(-.13, .13), straight=True)
    return path


def knob(name, at, r, order=.1, seed=0, mat=BONE, tone=.46):
    """A burr: the round scar a joint or a lost branch leaves, ringed like a healed wound."""
    rng = np.random.default_rng(seed + 300)
    r = np.broadcast_to(np.asarray(r, float), 3)
    M_, K_ = 10, 18
    th, ph = np.linspace(0, math.pi, M_ + 1), np.arange(K_) / K_ * 2 * math.pi
    P = np.stack([np.sin(th)[:, None] * np.cos(ph)[None], np.cos(th)[:, None] * np.ones((1, K_)), np.sin(th)[:, None] * np.sin(ph)[None]], -1)
    f = 1 + .10 * np.sin(P[..., 0] * 5 + rng.uniform(0, 6)) * np.sin(P[..., 1] * 6 + rng.uniform(0, 6)) + .06 * np.sin(P[..., 2] * 11 + P[..., 1] * 7)
    grid(name, 1, P * f[..., None] * r + np.asarray(at, float), mat, order, tone + (f - 1) * 1.6, along=np.linspace(.2, .8, M_ + 1)[:, None], closed=True)


def snag(name, at, way, long, wide, order=.3, seed=0, forks=1, mat=BONE):
    """A trunk that broke off: ridged, bent a little, its end torn into splinters round the pale heartwood."""
    rng = np.random.default_rng(seed + 500)
    at, way = np.asarray(at, float), unit(way)
    side = unit(np.cross(way, [.3, 1, .2]))
    bow = side * rng.uniform(-.16, .16) * long
    path = curve([at - way * wide * .5, at + way * long * .5 + bow, at + way * long + bow * .4 + np.array([0, long * .10, 0])], 9)
    T, X, Y = frames(path, side)
    K_ = 14
    a = np.arange(K_) / K_ * 2 * math.pi
    w = np.linspace(1.25, .74, 9) * wide / 2
    rid = 1 + .13 * np.sin(a * 5 + rng.uniform(0, 6))[None] + .07 * np.sin(a * 9 + np.arange(9)[:, None] * .5)
    P = path[:, None] + (X[:, None] * np.cos(a)[None, :, None] + Y[:, None] * np.sin(a)[None, :, None]) * (w[:, None] * rid)[..., None]
    grid(name, 1, P, mat, order, .48 + (rid - 1) * 1.5, closed=True)
    end, t_ = path[-1], T[-1]
    rim = P[-1]
    rows = np.array([rim, end + (rim - end) * .55 - t_ * wide * .10, end + (rim - end) * .06 - t_ * wide * .16])
    grid(name, 1, rows, MASK, order, np.array([.66, .52, .24])[:, None], closed=True)
    for j in range(5):  # splinters
        q = int(j * K_ / 5 + rng.integers(0, 2)) % K_
        p = rim[q] * .86 + end * .14
        l = wide * rng.uniform(.5, 1.25)
        tube(name, 1, [p - t_ * wide * .2, p + t_ * l * .5, p + t_ * l + (rim[q] - end) * .15], [wide * .34, wide * .22, .4], [wide * .2, wide * .13, .4], mat, order, up=tuple(unit(rim[q] - end)), n=4, k=5, tone=.55)
    for j in range(forks):  # what is left of a branch
        u = rng.uniform(.35, .75)
        p = path[int(u * 8)]
        o = unit(X[4] * rng.choice([-1, 1]) + T[4] * .7 + Y[4] * rng.uniform(-.5, .5))
        l = long * rng.uniform(.35, .6)
        tube(name, 1, [p, p + o * l * .5 + [0, l * .08, 0], p + o * l + [0, l * .3, 0]], [wide * .46, wide * .28, .5], None, mat, order, n=7, k=6, tone=.42)


# ------------------------------------------------------------------ the trunk, stooping and hollow
Y_ = np.array([172, 184, 200, 220, 242, 260, 274, 286, 296])
W_ = np.array([33, 31, 32, 39, 50, 55, 50, 34, 19])       # half as wide
F_ = np.array([22, 21, 22, 27, 33, 34, 30, 22, 16])       # how far to the front
B_ = np.array([23, 22, 24, 30, 36, 38, 35, 26, 16])       # to the back
Z_ = np.array([5, 9, 14, 16, 12, 4, -4, -13, -21])        # where its middle is: it stoops
HOLE = (0, 226, 21, 37)


def trunk_at(a, y, grow=0.0):
    w, f, b, z = (np.interp(y, Y_, v) + g for v, g in ((W_, grow), (F_, grow), (B_, grow), (Z_, 0)))
    c, s = np.cos(a), np.sin(a)
    return np.stack([c * w, np.broadcast_to(y, np.shape(c * w)).astype(float), z - np.where(s > 0, s * f, s * b)], -1)


def hole(y):
    t = np.clip(1 - ((y - HOLE[1]) / HOLE[3]) ** 2, 0, None)
    return np.arcsin(np.clip(HOLE[2] * np.sqrt(t) / np.interp(y, Y_, W_), 0, .95)) + .004


ys = np.concatenate([np.linspace(172, 187, 4), np.linspace(190, 263, 30), np.linspace(267, 296, 10)])
cols = 97
for grow, flip, tone in ((-2.5, False, .40), (-7, True, .02)):
    P, tt = [], []
    for y in ys:
        q = hole(y)
        a = np.linspace(math.pi / 2 + q, math.pi * 2.5 - q, cols)[::-1]
        wander = np.sin(y * .05) * 1.6 + np.sin(y * .021 + a) * .8
        ridge = np.abs(np.sin(a * 9 + wander)) ** .6 * 3.4 + np.sin(a * 31 + y * .09) * .7
        p = trunk_at(a, y, grow)
        P.append(p + unit(p * [1, 0, 1] - [0, 0, np.interp(y, Y_, Z_)]) * ridge[:, None])
        tt.append(tone + (ridge - 2) * (0 if flip else .09))
    grid('trunk', 1, np.array(P), BONE if not flip else PLATE, .1, np.array(tt), flip=not flip)
rim = []
for k in np.linspace(0, 2 * math.pi, 56):  # the hole's lip, swollen like a healed wound
    y = HOLE[1] + math.sin(k) * HOLE[3]
    q = hole(np.array(y)) * (1 if math.cos(k) >= 0 else -1)
    rim.append(trunk_at(np.array(math.pi / 2 - q), y, -1.0))
tube('trunk', 1, rim, 6.4 + 1.6 * np.sin(np.arange(30) * 2.1), 6, TRIM, .3, up=(0, 0, -1), n=84, k=9, tone=.42)

# strands climb from its hips over flanks and back to its shoulders and neck
for j in range(30):
    a0 = math.pi / 2 + .62 + j / 29 * (2 * math.pi - 1.24)
    front = math.sin(a0) > .1
    lean = RNG.uniform(-.25, .25)
    top = RNG.uniform(262, 292) if not front else RNG.uniform(250, 284)
    path = []
    for t in np.linspace(0, 1, 12):
        y = 174 + (top - 174) * t
        a = a0 + lean * t + .10 * math.sin(t * 7 + j)
        if front and abs(y - HOLE[1]) < HOLE[3] + 4:  # round the hole, not over it
            q = float(hole(np.array(y))) + .16
            d_ = a - math.pi / 2
            a = math.pi / 2 + (max(d_, q) if d_ > 0 else min(d_, -q))
        path.append(trunk_at(np.array(a), y, 1.0))
    w = RNG.uniform(6.5, 11.5)
    tube('trunk', 1, path, [w * .7, w, w * 1.15, w, w * .5], [w * .5, w * .72, w * .8, w * .7, w * .3], BONE, .12, up=(0, 0, -1), n=22, k=7, tone=.5 + RNG.uniform(-.12, .14))

# ribs: they come round from the back and bend into the hole, fingers that hold it open
for i in range(7):
    y = 257 - i * 9.6
    for s, d in SIDES:
        a0, a1 = 1.5 * math.pi - .4, math.pi / 2 + float(hole(np.array(max(y - 8, 190.)))) - .04
        path = []
        for j, a in enumerate(np.linspace(a0, a1, 13)):
            t = j / 12
            p = trunk_at(np.array(a), y + 7 * math.sin(t * math.pi) - 10 * t ** 2, 3.6)
            path.append(p * [-s, 1, 1])
        tip = path[-1] * np.array([.5, 1, 1]) + [0, -5, 7]
        path.append(tip)
        tube('trunk', 1, path, [3, 6.2, 6.8, 6.4, 5.8, 5, .5], [3, 4.4, 4.8, 4.4, 4, 3.6, .5], MASK, .25 + i * .02, up=(0, 1, 0), n=30, k=8, tone=.56)

# the wheel in it: three rings on their spokes, each ring turning its own way
for i, r in enumerate((9, 16, 23)):
    ring(f'wheel_{i}', 1, WHEEL, (0, 0, -1), r, 2.3 - i * .3, GLOW, .5, n=40, k=6, tone=1)
    lo = (3.6, 9, 16)[i]
    for j in range(6):
        q = j * math.pi / 3 + i * .35
        tube(f'wheel_{i}', 1, [(math.cos(q) * lo, WHEEL[1] + math.sin(q) * lo, WHEEL[2]), (math.cos(q) * r, WHEEL[1] + math.sin(q) * r, WHEEL[2])], [1.3, .9], None, HORN, .5, n=3, k=5)
ball('wheel_0', 1, WHEEL, 3.7, GLOW, .5, k=12, m=8, tone=1)
for s in (1, -1):  # what it hangs from
    for y0, y1 in ((264, 249), (188, 203)):
        tube('trunk', 1, [(s * 17, y0, 4), (s * 10, (y0 + y1) / 2, -6), (s * 3, y1, WHEEL[2])], [5, 3, 1.2], None, SINEW, .4, n=8, k=6, tone=.3)

# its back: a spine that broke through, and a wood of trunks that lightning took
for i in range(11):
    y = 184 + i * 10.2
    p = trunk_at(np.array(1.5 * math.pi), y, 2)
    knob('trunk', p, (7, 5, 6.5), .2, i, MASK, .5)
    long = 8 + 9 * math.exp(-((i - 7) / 3) ** 2)
    tube('trunk', 1, [p, p + [0, 3, long * .55], p + [0, long * .8, long * 1.1]], [6.4, 4.6, .4], [5.4, 3.6, .4], MASK, .3, n=7, k=7)
WOOD = [  # round (0 = its left, 90 = front ... as trunk_at), height, up, long, wide, forks
    (252, 276, 1.15, 74, 19, 2), (290, 272, 1.0, 62, 17, 2), (226, 268, .9, 50, 15, 1), (316, 266, .8, 46, 14, 1), (266, 262, .7, 52, 15, 1),
    (240, 250, .45, 36, 12, 1), (302, 246, .45, 38, 12, 1), (276, 238, .3, 28, 10, 0), (206, 270, 1.3, 34, 11, 1), (336, 272, 1.4, 38, 12, 1), (222, 232, .2, 22, 9, 0), (318, 226, .2, 24, 9, 0)]
for j, (deg, y, up_, long, wide, forks) in enumerate(WOOD):
    a = rad(deg)
    p = trunk_at(np.array(a), y, -4)
    snag('trunk', p, (math.cos(a) * .62, up_, -math.sin(a) * .85), long, wide, .32, j, forks)

# ------------------------------------------------------------------ hips and legs: starved, long, standing on roots
knob('hips', (0, 172, 6), (35, 17, 23), .1, 40)
for j in range(9):
    a = rad(195 + j * 41)
    c, s_ = math.cos(a), math.sin(a)
    tube('hips', 1, [(c * 32, 184, 7 - s_ * 21), (c * 36, 171, 6 - s_ * 24), (c * 26, 155, 5 - s_ * 18), (c * 21 + RNG.normal(0, 3), RNG.uniform(120, 142), 5 - s_ * 17)], [7, 10, 8, .5], [5, 7, 6, .5], SINEW, .15, n=11, k=7, tone=.42)
for s, d in SIDES:
    l, h, f = 'leg_' + d, 'shin_' + d, 'foot_' + d
    seed = 7 if s > 0 else 8
    knob(l, m((25, 163, 4), s), (17, 17, 18), .1, seed)
    braid(l, ms([(24, 168, 4), (30, 142, -1), (32, 114, -8), (31, 90, -10)], s), [34, 33, 25, 21], 7, 1.5 * s, .1, 16, seed, tone=.5)
    knob(h, m((31, 90, -11), s), (13.5, 13, 14), .1, seed + 2, MASK, .44)
    braid(h, ms([(31, 92, -10), (33, 66, 0), (31, 38, 5), (30, 15, 6)], s), [22, 25, 17, 15], 6, -1.9 * s, .1, 16, seed + 4, tone=.5)
    tube(h, 1, ms([(31, 94, -20), (31.5, 70, -13), (31, 40, -5), (30, 18, -2)], s), [5, 7, 5, 3], [4, 5, 4, 2], MASK, .15, up=(1, 0, 0), n=14, k=7, tone=.5)   # the shin's edge
    for j in range(3):  # splinters off the knee and the calf
        snag(h, m((31 + (j - 1) * 7, 88 - j * 14, 2 + j * 3), s), (s * (j - 1) * .6, .7, .9), 15 - j * 2, 6, .3, 60 + j + seed, 0)
    knob(f, m((30, 15, 6), s), (12, 11, 12), .1, seed + 6)
    for j, (deg, long, w) in enumerate(((-34, 46, 13), (-11, 54, 15), (12, 54, 15), (34, 45, 13), (82, 28, 10), (142, 30, 11), (205, 32, 11), (268, 27, 10))):  # toes are roots
        a = rad(deg)
        o = np.array([math.sin(a) * s, 0, -math.cos(a)])
        side = np.array([o[2], 0, -o[0]]) * RNG.uniform(-.14, .14) * long
        p0 = np.array(m((30, 0, 6), s))
        pts = [p0 + o * 4 + [0, 15, 0], p0 + o * long * .38 + [0, 12, 0], p0 + o * long * .72 + side + [0, 5.4, 0], p0 + o * long + side * .5 + [0, -2, 0]]
        tube(f, 1, pts, [w * 1.05, w * 1.1, w * .8, 1.4], [w, w * .9, w * .62, 1.2], BONE if j < 4 else SINEW, .1, n=12, k=8, tone=.46)
        if j < 4:
            p = pts[1] + [0, w * .40, 0]
            tube(f, 1, [p - o * 8, p + o * 8, p + o * 20 - [0, 5, 0]], [3, 4.4, .6], None, SINEW, .2, n=7, k=6, tone=.4)

# ------------------------------------------------------------------ arms, too long, in irons
for s, d in SIDES:
    a, f, h = 'arm_' + d, 'fore_' + d, 'hand_' + d
    seed = 17 if s > 0 else 18
    knob(a, m((58, 268, 0), s), (20, 18, 20), .1, seed)
    for j in range(6):  # roots that hold the shoulder on: they lie over it from the chest and the back
        q = rad(20 + j * 28)
        tube(a, 1, ms([(38, 262 + 14 * math.sin(q), 2 - 27 * math.cos(q)), (56, 272 + 12 * math.sin(q), -22 * math.cos(q)), (74, 258 + 6 * math.sin(q), 1 - 15 * math.cos(q)), (80, 226, 4 - 10 * math.cos(q))], s),
             [6, 9, 8, .8], [4, 6, 5.4, .8], BONE, .12, n=14, k=7, tone=.48 + .05 * math.sin(j * 2.2))
    braid(a, ms([(60, 268, 0), (74, 244, 7), (81, 214, 10), (83, 188, 9)], s), [31, 29, 23, 19], 7, 1.7 * s, .1, 16, seed, tone=.5)
    knob(f, m((83, 188, 9), s), (12.5, 12.5, 13), .1, seed + 2, MASK, .44)
    tube(f, 1, ms([(84, 190, 14), (88, 198, 26), (88, 212, 34)], s), [11, 7, .5], None, MASK, .2, n=8, k=8, tone=.5)  # the elbow's thorn
    braid(f, ms([(83, 190, 9), (85, 166, 5), (82, 134, -4), (78, 106, -10)], s), [21, 27, 20, 14], 7, -1.8 * s, .1, 16, seed + 4, tone=.5)
    for j, (o, long, w, fk) in enumerate((((.45, 1, .15), 46, 14, 1), ((.9, .62, .5), 34, 11, 1), ((.6, .7, -.5), 26, 9, 0))):  # what grew on its shoulders broke as well
        snag(a, m((60 + o[0] * 10, 270 + o[1] * 8, o[2] * 12), s), (o[0] * s, o[1], o[2]), long, w, .3, 30 + j + seed, fk)
    for y, z, x, r in ((118, -7.6, 80, 13.4), (109, -9.6, 78.6, 12.8)):  # irons
        ring(f, 1, m((x, y, z), s), m((-5, -28, -8), s), r, 6.0, ROPE, .4, n=26, k=8, tone=.55)
    # the hand hangs: a palm of strands, four long fingers, a thumb
    for j in range(6):
        x = 62 + j * 5.4
        tube(h, 1, ms([(76 + (j - 2.5) * 2.2, 108, -10), (x + 4, 90, -13), (x, 72, -16)], s), [8, 10, 9], [9, 11, 9], BONE, .1, up=(1, 0, 0), n=8, k=8, tone=.46 + .06 * (j % 2))
    for fi in range(4):
        x, dx = 62 + fi * 8.6, (fi - 1.5) * 1.6
        l = (21, 25, 24, 19)[fi]
        A_, B_2, C_2 = (x, 76, -16), (60 + fi * 9.6, 50 if fi in (1, 2) else 53, -20), (58.6 + fi * 10.4 + dx, (50 if fi in (1, 2) else 53) - l, -20)
        knob(f'finger_{d}{fi}', m(A_, s), 5.6, .1, seed + fi, BONE, .42)
        tube(f'finger_{d}{fi}', 1, ms([A_, ((A_[0] + B_2[0]) / 2, 63, -20), B_2], s), [9, 9.4, 7.4], [9, 9, 7], BONE, .1, up=(1, 0, 0), n=9, k=8)
        knob(f'tip_{d}{fi}', m(B_2, s), 4.6, .1, seed + 9 + fi, MASK, .42)
        tube(f'tip_{d}{fi}', 1, ms([B_2, ((B_2[0] + C_2[0]) / 2, B_2[1] - l * .5, -21.4), C_2], s), [7.4, 6.6, 4], [7, 6, 3.6], BONE, .1, up=(1, 0, 0), n=8, k=8)
        tube(f'tip_{d}{fi}', 1, ms([(C_2[0], C_2[1] + 6, -21), (C_2[0], C_2[1] - 3, -19), (C_2[0], C_2[1] - 12, -14)], s), [5, 3.8, .4], [3.6, 2.6, .4], MASK, .2, up=(1, 0, 0), n=7, k=7, tone=.36)
    tube(h, 1, ms([(66, 98, -12), (55, 86, -20), (52, 72, -26), (55, 60, -28)], s), [11, 10, 8, 4], [10, 9, 7, 4], BONE, .1, n=12, k=8)
    tube(h, 1, ms([(54.4, 63, -28), (57, 54, -27), (61, 47, -24)], s), [4.6, 3.4, .4], None, MASK, .2, n=6, k=7, tone=.36)
    for j in range(5):  # rags of bark hang from the forearm
        p = (84 - j * 1.2, 172 - j * 13, 12 - j * 3.2)
        tube(f, 1, ms([p, (p[0] + 3, p[1] - 12, p[2] + 6), (p[0] + 2 + RNG.normal(0, 2), p[1] - 27 - RNG.uniform(0, 12), p[2] + 4)], s), [6, 4.4, .4], [2, 1.6, .4], SINEW, .3, n=8, k=6, tone=.38)

# ------------------------------------------------------------------ neck and head
braid('neck', [(0, 284, -8), (0, 295, -20), (0, 306, -34)], [34, 27, 28], 9, .9, .1, 9, 77, SINEW, .42, up=(1, 0, 0))
for j in range(7):  # it is thrust forward: the strands of its nape stand out
    x = (j - 3) * 5.4
    tube('neck', 1, [(x * 1.7, 278, 14), (x * 1.3, 296, -2), (x, 316, -22)], [5, 7, 4], [4, 6, 3], BONE, .15, n=10, k=7, tone=.46)

RX, RY, RZ = 25.5, 38.0, 29.0
EYES = [(0, 19.5, 7.0), (-9.6, 5.0, 5.2), (9.6, 5.0, 5.2), (-12.6, 16.8, 3.9), (12.6, 16.8, 3.9), (-17.4, 7.6, 3.2), (17.4, 7.6, 3.2), (-8.6, 29.0, 3.0), (8.6, 29.0, 3.0)]


def head_at(x, y, grow=0.0):
    """The face's front at x, y from the head's middle: z."""
    r = np.sqrt(np.clip(1 - (np.asarray(x) / RX) ** 2 - (np.asarray(y) / RY) ** 2, 0, None))
    return -(r ** .82) * RZ - grow


def dent(x, y, at, sig):
    return np.exp(-((x - at[0]) / sig[0]) ** 2 - ((y - at[1]) / sig[1]) ** 2)


R, C = 58, 84
th = np.linspace(.02, math.pi * .86, R)
ph = np.arange(C) / C * 2 * math.pi
T, PH = np.meshgrid(th, ph, indexing='ij')
x = np.sin(T) * np.cos(PH) * RX
y = np.cos(T) * RY
z = -np.sign(np.sin(PH)) * (np.abs(np.sin(T) * np.sin(PH)) ** .82) * np.where(np.sin(PH) > 0, RZ, RZ * 1.35)   # a long skull behind
narrow = 1 - .36 * np.clip((-y - 2) / 32, 0, 1) ** 1.2      # it narrows to the jaw
x = x * narrow
front = np.clip(np.sin(PH), 0, 1) ** .6
ax = np.abs(x)
z += front * (5.4 * dent(ax, y, (9.6, 4.6), (7.0, 5.6)) + 9.5 * dent(ax, y, (15, -7), (5.0, 8)) + 5.5 * dent(ax, y, (2.6, -3.4), (2.2, 4.0)))   # sockets, cheeks fallen in, no nose: two holes
z -= front * (6.0 * dent(ax, y, (9, 11.2), (9.5, 2.4)) + 3.0 * dent(x, y, (0, 2), (2.6, 9)) + 5.4 * dent(ax, y, (15.0, 0.4), (5, 2.6)))   # brow, the bridge, cheekbones
z -= front * 4.4 * dent(x, y, (0, -18), (13, 5.5))          # the mouth stands forward
for ex, ey, er in EYES:
    z += front * er * .26 * dent(x, y, (ex, ey), (er * 1.15, er * .95))
wav = np.sin(PH * 15 + np.sin(y * .10) * 2.2 + np.sin(y * .31 + PH * 2) * .5)
grain = np.abs(wav) ** .55 * 1.7 * (1 - front * .55)
P = np.stack([x, y, z], -1)
P = P + unit(P) * grain[..., None] + HEAD
tone = .46 + .16 * np.abs(wav) ** .6 * (1 - front * .45) - .30 * front * dent(ax, y, (15, -8), (5, 8)) - .26 * front * dent(ax, y, (9.6, 4.6), (7, 6)) - .4 * front * dent(ax, y, (2.6, -3.4), (2, 3.6))
CUT = int(np.argmin(np.abs(np.cos(th) * RY + 17.5)))      # the mouth's line runs all the way round to the hinge
back_ = np.clip(-np.sin(PH) + .15, 0, 1)                  # behind the ears it is one piece
grid('head', 1, P[:CUT + 1][::-1], MASK, .1, tone[:CUT + 1][::-1], closed=True)
grid('head', 1, np.where((back_ > 0)[..., None], P, (P - HEAD) * [.8, 1, .8] + HEAD)[CUT:][::-1], MASK, .1, tone[CUT:][::-1] - .1, closed=True)
low = slice(0, C // 2 + 1)
jawP = P[CUT:, low].copy()
jawP[..., 1] -= np.linspace(0, 5, len(jawP))[:, None] * np.sin(PH[CUT:, low])      # a long chin
grid('jaw', 1, jawP[::-1], MASK, .15, tone[CUT:, low][::-1])
grid('jaw', 1, (jawP - unit(P[CUT:, low] - HEAD) * 3.0)[::-1], PLATE, .15, .05, flip=True)
tube('jaw', 1, jawP[0], [1.2, 2.2, 2.6, 2.2, 1.2], [1.6, 3, 3.4, 3, 1.6], SINEW, .2, n=40, k=7, tone=.2)
tube('head', 1, P[CUT, low], [1.2, 2.2, 2.6, 2.2, 1.2], [1.6, 3, 3.4, 3, 1.6], SINEW, .2, n=40, k=7, tone=.2)


def face(ex, ey, grow=0.0):
    k = 5.4 * float(dent(abs(ex), ey, (9.6, 4.6), (7.0, 5.6))) - 6.0 * float(dent(abs(ex), ey, (9, 11.2), (9.5, 2.4)))
    return np.array([ex, ey, float(head_at(ex, ey, grow)) + k]) + HEAD


for i, (ex, ey, er) in enumerate(EYES):
    c = face(ex, ey, 0)
    out = unit(np.array([ex / RX ** 2 * 700, ey / RY ** 2 * 700, -RZ]))
    c = c - out * er * .42
    side = unit(np.cross([0, 1, 0], out))
    up = np.cross(out, side)
    name = bone(f'eye_{i}', c, 'head')
    # the eye: pale, with the wheel's rings laid on it
    ball(name, 1, c, er * .94, GLOW, .5, k=18, m=12, tone=.35)
    for r in ((.22, .48, .74) if er > 4.5 else (.3, .66)):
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
        grid(lb, 1, L if sg > 0 else L[::-1], TRIM, .3, np.linspace(.40, .60, rows)[:, None] if sg > 0 else np.linspace(.54, .38, rows)[:, None])
        edge = L[0]
        tube(lb, 1, edge, [.3, er * .18, er * .22, er * .18, .3], [.3, er * .15, er * .17, er * .15, .3], HORN, .4, up=tuple(up), n=18, k=6, tone=0)
    # bark has grown round it, ring upon ring
    ringed = []
    for q in np.linspace(0, 2 * math.pi, 22):
        ringed.append(c + (side * math.cos(q) * 1.28 + up * math.sin(q) * 1.10) * er + out * er * .30)
    tube('head', 1, ringed, er * .34, er * .40, MASK, .3, up=tuple(out), n=30, k=7, tone=.42)
    if i in (1, 2):  # sap ran from the two old ones, and set
        s = 1 if ex > 0 else -1
        tr = [face(ex + s * dx, ey - 5.5 - dy, 1.0) for dx, dy in ((0, 0), (1.0, 6), (.4, 12))]
        tube('head', 1, tr, [2.8, 2.2, .3], [1.4, 1.2, .3], HORN, .5, up=(1, 0, 0), n=12, k=6, tone=0)

# bark grew over the skull like a hood: slabs that end in points over the brow and hang beside the cheeks
for j in range(13):
    q = rad(-22 + j * 18.7)
    c_, s_ = math.cos(q), math.sin(q)
    base = HEAD + [c_ * 21, 8 + s_ * 26, 26]
    mid_ = HEAD + [c_ * 26.5, 6 + s_ * 37, -2]
    l = 7 + 5 * ((j * 7) % 3)
    tip = HEAD + [c_ * (25.5 if s_ < .5 else 21), 4 + s_ * 33 - (10 if s_ < .3 else 2), -16 - l * .55]
    tube('head', 1, [base, mid_, tip], [9, 12.5, .8], [4, 5, .8], BONE, .3, up=(-s_, c_, 0), n=12, k=8, tone=.44 + .05 * (j % 3))
for j in range(6):
    s = 1 if j % 2 else -1
    k = j // 2
    p = HEAD + [s * (23 - k * 1.5), -4 - k * 3, -2 + k * 8]
    tube('head', 1, [p, p + [s * 3, -16, -1], p + [s * 1 + RNG.normal(0, 2), -38 - k * 9, 4]], [8, 6, .5], [3.4, 2.6, .5], SINEW, .35, n=11, k=7, tone=.42)

# half a wheel stands behind the head: nine thorns on a broken hoop
hc = np.array([0, HEAD[1] + 8, HEAD[2] + 31])
hoop = [hc + [math.cos(rad(a)) * 43, math.sin(rad(a)) * 41, 0] for a in np.linspace(-20, 200, 34)]
tube('head', 1, hoop, 6.2 + 1.4 * np.sin(np.arange(17) * 1.7), 5.4, SINEW, .4, up=(0, 0, 1), n=70, k=8, tone=.36)
tube('head', 1, [p + [0, 0, -2.4] for p in hoop], 2.4, 2.0, MASK, .4, up=(0, 0, 1), n=70, k=6, tone=.5)
for j in range(9):
    a = rad(-10 + j * 25)
    o = np.array([math.cos(a), math.sin(a), 0])
    p = hc + o * [42, 40, 0]
    l = (24, 30, 17, 36, 42, 33, 38, 14, 25)[j]
    if l < 20:  # some broke
        snag('head', p, o + [0, 0, .1], l, 9, .5, 90 + j, 0, MASK)
    else:
        tube('head', 1, [p - o * 21 + [0, 0, -5], p, p + o * l * .55 + [0, 0, 3], p + o * l + [0, 5, -3]], [5, 9, 6.4, .4], [4, 8, 5.6, .4], MASK, .5, up=(0, 0, 1), n=14, k=8, tone=.46)

# pegs for teeth, above and below, never closed: it grins from ear to ear
for j in range(17):
    q = int(round(C * (.035 + .43 * j / 16)))
    for on, sg in (('head', -1), ('jaw', 1)):
        q_ = q if sg < 0 else min(q + 1, C // 2)
        p = P[CUT, q_] - unit((P[CUT, q_] - HEAD) * [1, 0, 1]) * 1.0
        mid_ = 1 - abs(j - 8) / 8
        l = (4.4 + 3.4 * mid_) * (1 if (j * 5 + (sg > 0)) % 7 else .45)
        w = 2.5 + 1.5 * mid_
        tube(on, 1, [p - [0, sg * 2, 0], p + [0, sg * l * .6, -.3], p + [0, sg * l, .4]], [w, w * .95, w * .45], [w * .8, w * .7, w * .4], MASK, .4, up=tuple(unit(np.cross([0, 1, 0], P[CUT, q_] - HEAD))), n=4, k=7, tone=.62)
Q = np.array([[HEAD + [math.cos(q) * r * .72, -16.5, -math.sin(q) * r] for q in np.linspace(0, 2 * math.pi, 26)] for r in (.5, 11, 21)])
grid('head', 1, Q, PLATE, .15, 0.0, flip=True)
grid('head', 1, Q, PLATE, .15, 0.0)
for j in range(9):  # dead roots for a beard
    q = rad(22 + j * 17)
    p = np.array([math.cos(q) * 13, HEAD[1] - 32, HEAD[2] - 2 - math.sin(q) * 15])
    l = 24 + 26 * math.sin(j / 8 * math.pi) + RNG.uniform(-5, 5)
    tube('jaw', 1, [p + [0, 5, 0], p + [RNG.normal(0, 1.5), -l * .5, -4], p + [RNG.normal(0, 3), -l, 3]], [6, 4.4, .4], [5, 3.6, .4], SINEW, .4, n=10, k=6, tone=.38)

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
        views = {'front': ({1}, 14, 4, (560, 760), {}, (0, 178, 0), 400), 'side': ({1}, -62, 4, (560, 760), {}, (0, 178, 0), 400), 'back': ({1}, 200, 8, (560, 760), {}, (0, 178, 0), 400),
                 'face': ({1}, 16, 2, (620, 620), {'jaw': (-16, 0, 0), 'lid_0_up': (-64, 0, 0), 'lid_0_low': (56, 0, 0)}, (0, 316, -40), 120), 'wind': ({2}, 40, 14, (620, 620), {}, (0, 6, 14), 110)}
        for w in which:
            layers, yaw, pitch, size, stance, centre, tall = views[w]
            shot(layers, yaw, pitch, size, stance=stance, centre=centre, tall=tall, skip=('link', 'wind_coil') if w == 'wind' else ()).save(f'{folder}/{w}.png')
