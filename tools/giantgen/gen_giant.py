#!/usr/bin/env python3
"""Kagemori, the shadow guardian: the giant of chakra an awakened eye raises (docs/WAVE_BOTH_EYES.md). NOIRM's own design.

Layers: 1 a cage of curved bone that closes in front like two hands; 2 a long-armed, antlered skeleton with its sinews;
3 a temple guardian in a cloak of flame petals with a twisted rope round its waist; 4 its whole body, on legs; 5 the
colossus: four banner wings, a ring of lanterns, plates closed over everything. Weapons are layer 3 (bones named w_*).

  python3 tools/giantgen/gen_giant.py             writes assets/noirm/models/giant/kagemori.bin
  python3 tools/giantgen/gen_giant.py --look DIR  draws it from a few sides in plain clay as well
"""
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(__file__))
from mesh import *  # noqa: E402,F403

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, '../../src/main/resources/assets/noirm/models/giant/kagemori.bin')
SIDES = ((1, 'r'), (-1, 'l'))
rad = math.radians


def m(p, s):
    """The same place on the other side."""
    return (p[0] * s, p[1], p[2])


def ms(pts, s):
    return [m(p, s) for p in pts]


# ------------------------------------------------------------------ the bones everything hangs on
bone('root', (0, 0, 0))
bone('waist', (0, 16, 8), 'root')
bone('chest', (0, 40, 12), 'waist')
bone('neck', (0, 74, 15), 'chest')
bone('head', (0, 87, 8), 'neck')
bone('jaw', (0, 92, 3), 'head')
for s, d in SIDES:
    bone('mantle_' + d, m((22, 74, 8), s), 'chest')
    bone('arm_' + d, m((32, 72, 8), s), 'chest')
    bone('fore_' + d, m((32, 34, 8), s), 'arm_' + d)
    bone('hand_' + d, m((32, -6, 6), s), 'fore_' + d)
    for f in range(4):
        bone(f'finger_{d}{f}', m((31, -20.5 + abs(f - 1.5) * .8, 6 + (f - 1.5) * 4.6), s), 'hand_' + d)
        bone(f'tip_{d}{f}', m((30.6, -31 + abs(f - 1.5) * 1.6, 6 + (f - 1.5) * 5.2), s), f'finger_{d}{f}')
    bone('thumb_' + d, m((30, -10, -.5), s), 'hand_' + d)
    bone('thumbtip_' + d, m((28, -18, -6.5), s), 'thumb_' + d)


# ------------------------------------------------------------------ 1: the cage
def spine_z(y):
    return np.interp(y, [0, 14, 40, 62, 76, 88], [20, 17, 20, 21, 16, 9])


VERT = 11
for i in range(VERT):
    y = 5 + i * 6.7
    z = spine_z(y)
    on = 'waist' if y < 34 else 'chest'
    o = i / VERT * .55
    r = 4.4 - .1 * i
    a = np.arange(10) / 10 * 2 * math.pi
    rows = []
    for t, w in ((0, .82), (.18, 1.06), (.5, .8), (.82, 1.06), (1, .82)):
        yy = y - 2.7 + 5.4 * t
        rows.append(np.stack([np.cos(a) * r * w * 1.12, np.full(10, yy), spine_z(yy) - np.sin(a) * r * w], 1))
    grid(on, 1, np.stack(rows), BONE, o, .5, closed=True)
    # the thorn on its back, longest between the shoulders; two short ones at its sides
    long = 7 + 13 * math.exp(-((i - 7.2) / 2.6) ** 2)
    tube(on, 1, [(0, y, z + 2), (0, y + 1.5, z + 3 + long * .5), (0, y + long * .55, z + 3 + long)], [4.6, 3.4, .3], [3.2, 2.2, .3], HORN, o + .1, up=(0, 1, 0), n=6, k=6)
    for s, d in SIDES:
        tube(on, 1, [(s * 3, y, z), (s * 8, y + 1, z + 2.5)], [3.4, .6], [2.6, .6], BONE, o + .05, n=3, k=6)

# seven ribs a side: they leave the spine, go round and reach past the middle like the fingers of two hands
RIB_W = (17, 22.5, 26, 27.5, 27.5, 25.5, 22)
RIB_F = (14, 18.5, 21.5, 23, 23, 21.5, 18.5)
for i in range(7):
    y = 70 - i * 7.6
    for s, d in SIDES:
        name = bone(f'rib_{d}{i}', (s * 3, y, spine_z(y)), 'chest')
        w, f = RIB_W[i], RIB_F[i]
        low = (-3.6 if s < 0 else 0)  # the left ones lie between the right ones
        reach = -(5 + (i % 2) * 2.5)
        z0 = spine_z(y)
        path = ms([(3, y, z0 - 1), (w * .55, y + 2.6, z0 + .5), (w * .95, y + 1, z0 * .45), (w * 1.02, y - 3.5 + low * .3, -2), (w * .78, y - 7 + low * .7, -f * .78),
                   (w * .32, y - 9.5 + low, -f * 1.0), (reach, y - 10.2 + low, -f * 1.03)], s)
        o = .28 + i * .05 + (.03 if s < 0 else 0)
        tube(name, 1, path, [5.4, 5.6, 5.4, 5.2, 4.6, 3.6, .4], [3.4, 3.2, 3.0, 2.8, 2.6, 2.2, .4], BONE, o, up=(0, 1, 0), n=20, k=8)
        if i in (1, 3, 5):  # a small thorn where it turns
            tube(name, 1, ms([(w * 1.0, y - 2.5, 0), (w * 1.0 + 4, y - 1, 1.5), (w * 1.0 + 6.5, y + 3, 3)], s), [3.4, 2.2, .3], [2.6, 1.6, .3], HORN, o + .2, n=5, k=6)

# below the cage its spine runs out into a wisp
tube('waist', 1, [(0, 4, 20), (0, -2, 24), (0, -5, 32), (0, -3, 41)], [6, 5, 3, .4], [6, 5, 3, .4], MANE, .0, n=10, k=7)


# ------------------------------------------------------------------ 2: the skeleton
for i in range(3):
    y = 77.5 + i * 4.2
    ball('neck', 2, (0, y, spine_z(y)), (4.3 - i * .2, 2.7, 4), BONE, i * .05, k=10, m=5)
    tube('neck', 2, [(0, y, spine_z(y) + 3), (0, y + 2, spine_z(y) + 8 - i)], [2.8, .3], [2, .3], HORN, .08 + i * .05, n=3, k=5)
for s, d in SIDES:
    tube('chest', 2, ms([(4, 71, -13), (13, 75.5, -11), (22, 77, -3), (30, 76, 5)], s), [4, 4.4, 4.2, 5.4], [3.4, 3.4, 3.2, 5], BONE, .05, n=10, k=8)  # collarbone
    blade = [(9, 74, 20), (20, 75, 19), (29, 73, 12), (24, 62, 19), (17, 50, 22)]  # shoulder blade
    petal('chest', 2, m((22, 76, 17), s), m((14, 47, 24), s), (s * .35, .1, 1), 17, BONE, .08, curl=.02, cup=.15, thick=1.6, bulge=.2, point=.6)
    tube('chest', 2, ms([(10, 68, 23), (20, 72, 21.5), (30, 77, 12)], s), [4.4, 4, 5], [3, 3, 4], BONE, .1, n=7, k=7)
    # sinews from the breast to the arm
    for j, (y0, y1) in enumerate(((66, 72), (59, 68), (51, 64))):
        tube('chest', 2, ms([(5 + j * 2, y0 - 2, -20 - j), (17 + j, y0 + 2, -19), (26, y1, -6), (32, y1 - 3, 5)], s), [2, 6, 5, 2], [1, 2, 2, 1.4], SINEW, .2 + j * .06, n=10, k=6, shape='lens')

    # the arm: longer than any man's
    a, f, h = 'arm_' + d, 'fore_' + d, 'hand_' + d
    ball(a, 2, m((32, 72, 8), s), 4.9, BONE, .15, k=10, m=7)
    tube(a, 2, ms([(32, 72, 8), (33.2, 62, 9.4), (33, 48, 9), (32, 35, 8)], s), [6.4, 4.4, 4, 6.4], [5.6, 4, 3.8, 7.6], BONE, .2, up=(0, 0, 1), n=12, k=9)
    ball(f, 2, m((32, 34, 8), s), (4.2, 3.9, 3.7), BONE, .35, k=9, m=6)
    tube(f, 2, ms([(32, 36, 11), (33.6, 40, 15.5)], s), [4.4, .5], [4, .5], HORN, .4, n=4, k=6)  # the elbow's spur
    tube(f, 2, ms([(33.6, 33, 9.5), (35.2, 18, 10.6), (34.2, 4, 8.6), (33, -5, 7.4)], s), [5, 3.6, 3.2, 4.4], [4, 3, 2.8, 3.6], BONE, .38, up=(0, 0, 1), n=12, k=7)
    tube(f, 2, ms([(30.6, 33, 5.5), (29.8, 18, 3.2), (30.6, 4, 3.4), (31.4, -5, 4.6)], s), [4.4, 3.2, 3, 4], [3.6, 2.8, 2.6, 3.4], BONE, .42, up=(0, 0, 1), n=12, k=7)
    for j in range(3):  # sinews wind down it
        a0 = j * 2.1
        turn = [m((32 + math.cos(a0 + t * 3.6) * (5.4 - t * 1.4), 70 - t * 33, 8 + math.sin(a0 + t * 3.6) * (5.6 - t * 1.4)), s) for t in np.linspace(0, 1, 9)]
        tube(a, 2, turn, [1.2, 4.6, 4.4, 1.2], [.8, 1.8, 1.8, .8], SINEW, .3 + j * .05, up=(s, 0, 0), n=16, k=6, shape='lens')
        turn = [m((32.2 + math.cos(a0 + 1 + t * 3.2) * (6 - t * 2.4), 32 - t * 35, 7.4 + math.sin(a0 + 1 + t * 3.2) * (6.4 - t * 2.2)), s) for t in np.linspace(0, 1, 9)]
        tube(f, 2, turn, [1.2, 4.8, 3.6, 1], [.8, 2, 1.6, .8], SINEW, .5 + j * .05, up=(s, 0, 0), n=16, k=6, shape='lens')
    # the hand: four long fingers and a thumb, a palm of four bones
    ball(h, 2, m((32, -7.5, 6), s), (3.4, 3, 5.4), BONE, .6, k=9, m=5)
    for fi in range(4):
        z = 6 + (fi - 1.5) * 4.6
        end = -20.5 + abs(fi - 1.5) * .8
        tube(h, 2, ms([(32, -9, 6 + (fi - 1.5) * 2.4), (31.8, -14, 6 + (fi - 1.5) * 3.7), (31, end, z)], s), [3, 2.6, 3.4], [3, 2.8, 3.4], BONE, .62 + fi * .02, up=(0, 0, 1), n=5, k=7)
        z2 = 6 + (fi - 1.5) * 5.2
        mid = -31 + abs(fi - 1.5) * 1.6
        tube(f'finger_{d}{fi}', 2, ms([(31, end, z), (31.6, (end + mid) / 2, (z + z2) / 2), (30.6, mid, z2)], s), [3.6, 2.5, 3.2], [3.6, 2.5, 3.2], BONE, .7 + fi * .02, up=(0, 0, 1), n=6, k=7)
        tube(f'tip_{d}{fi}', 2, ms([(30.6, mid, z2), (30.4, mid - 5.5, z2 + (fi - 1.5) * .3), (28.6, mid - 12.5, z2 + (fi - 1.5) * .5)], s), [3.2, 2.6, .3], [3.2, 2.4, .3], HORN, .78 + fi * .02, up=(0, 0, 1), n=7, k=7)
    tube('thumb_' + d, 2, ms([(31, -9, 1), (30, -13, -3), (28, -18, -6.5)], s), [3.6, 3, 3.2], [3.4, 2.8, 3], BONE, .7, up=(1, 0, 0), n=5, k=7)
    tube('thumbtip_' + d, 2, ms([(28, -18, -6.5), (26.4, -23, -8), (24.4, -28, -7.6)], s), [3, 2.4, .3], [3, 2.4, .3], HORN, .78, up=(1, 0, 0), n=6, k=7)
    petal(h, 2, m((33.6, -6, 6), s), m((32.6, -21, 6), s), (s, 0, 0), 14, SINEW, .66, curl=.02, cup=-.1, thick=.8, bulge=.6, point=.4)

# ------ the skull: long and narrow, more mask than man
T_ROWS = np.array([0, .1, .22, .34, .46, .56, .66, .76, .87, .95, 1])
WIDE = np.array([5.8, 7.4, 8.8, 10.2, 10.0, 10.0, 10.6, 10.8, 9.2, 6, .3])
FRONT = np.array([15.5, 15.4, 14.2, 13.2, 12.6, 13.6, 13.2, 11.6, 8.2, 4.6, .3])
BACK = np.array([3, 5, 7, 9, 10.6, 11.4, 12, 11.6, 9.4, 5.6, .3])
SK_LO, SK_HI = 87.5, 121.0


def bump(x, y, at, sig):
    return np.exp(-((x - at[0]) / sig[0]) ** 2 - ((y - at[1]) / sig[1]) ** 2)


def skull(t, phi, grow=1.0, holes=1.0):
    """The face at height t (0 the teeth, 1 the crown), phi round from its right (0) by the front (pi/2). (rows, cols, 3)"""
    t, phi = np.meshgrid(t, phi, indexing='ij')
    y = SK_LO + (SK_HI - SK_LO) * t
    c, s = np.cos(phi), np.sin(phi)
    w, f, b = (np.interp(t, T_ROWS, a) for a in (WIDE, FRONT, BACK))
    x = np.sign(c) * np.abs(c) ** .8 * w * grow
    z = -np.where(s > 0, np.abs(s) ** .85 * f, -np.abs(s) ** .9 * b) * grow
    front = np.clip(s, 0, 1) ** .5
    ax = np.abs(x)
    z += holes * front * (7.5 * bump(ax, y, (5.0, 103.5), (3.3, 2.6)) + 4.0 * bump(x, y, (0, 96), (1.7, 3.0)) + 1.6 * bump(ax, y, (7.2, 93), (2.0, 3.5)))
    z -= front * (1.7 * bump(ax, y, (4.6, 107.4), (4.5, 1.5)) + 1.4 * bump(ax, y, (8.0, 99), (2.2, 1.6)) + .8 * bump(x, y, (0, 101), (1.2, 4)))
    x -= np.sign(x) * holes * 1.6 * bump(np.abs(z), y, (2, 97), (5, 4))
    return np.stack([x, y, z], -1)


PHI = np.arange(34) / 34 * 2 * math.pi
grid('head', 2, skull(np.linspace(0, 1, 24), PHI), BONE, .1, .5, closed=True, along=np.linspace(0, 1, 24)[:, None])
base = skull(np.array([0.0]), PHI)[0]
grid('head', 2, np.stack([np.repeat(base.mean(0)[None] + [0, 2.5, 2], 34, 0), base]), BONE, .1, .15, closed=True)
for s, d in SIDES:
    # the eyes burn deep in it
    tube('head', 2, ms([(1.9, 102.2, -8.6), (4.8, 103.4, -8.8), (8.4, 105.2, -7)], s), [.4, 3.4, .3], [.4, 2.6, .3], GLOW, .7, n=7, k=8, tone=1)
    # antlers: a beam that sweeps out, up and back in, with its tines
    beam = [(6.5, 116.5, 1), (12, 121, 5), (20, 127, 9), (26, 136, 9), (26.5, 147, 5), (21.5, 157, 0)]
    tube('head', 2, ms(beam, s), [5.6, 4.8, 4.2, 3.6, 2.8, .4], None, HORN, .45, n=20, k=8)
    for at, tip, bend, w in (((12.5, 121.5, 5), (12, 134, -5), (9.5, 127, -1), 3.2), ((21, 128.5, 9.2), (33.5, 137, 3), (28, 129.5, 6), 3.0),
                             ((26, 138, 8.6), (37, 149, 8), (33, 141, 9), 2.6), ((25.5, 149, 4), (33.5, 159, -1), (30.5, 152, 2), 2.2)):
        tube('head', 2, ms([at, bend, tip], s), [w, w * .75, .3], None, HORN, .6, n=8, k=6)
    ring('head', 2, m((7.8, 118, 2), s), m((.6, .6, .3), s), 3.6, 1.8, BONE, .4, n=14, k=5, tone=.4)
    # teeth above
    for j in range(5):
        a = rad(90 - 12 - j * 17)
        p = skull(np.array([.03]), np.array([a]))[0, 0]
        long = 6.4 if j == 2 else 3.4
        tube('head', 2, ms([(p[0] * .95, p[1] + 1, p[2] * .95), (p[0] * .93, p[1] - long, p[2] * .97)], s), [2.4, .4], [2.2, .4], BONE, .55 + j * .01, n=3, k=5, tone=.75)
    # the jaw
    tube('jaw', 2, ms([(9.6, 97, 3), (9.6, 88.5, 1), (8, 83.5, -5), (4.2, 80, -11.5), (0, 79.4, -13.6)], s), [4.4, 6.4, 5.8, 5, 5.4], [2.8, 2.8, 3, 3.6, 4], BONE, .35, up=(0, 1, 0), n=13, k=8)
    for j in range(4):
        a = rad(90 - 8 - j * 19)
        p = np.array([math.cos(a) * 7, 82.4 + j * .7, -math.sin(a) * 13.2 + 1])
        long = 5.2 if j == 1 else 2.8
        tube('jaw', 2, ms([p, p + [0, long, 0]], s), [2.3, .4], [2.1, .4], BONE, .6, n=3, k=5, tone=.75)
tube('jaw', 2, [(0, 80.5, -13), (0, 75, -15), (0, 70, -13)], [6, 3.6, .4], [5, 3, .4], HORN, .65, up=(1, 0, 0), n=6, k=7)  # a horn of a beard


# ------------------------------------------------------------------ 3: the guardian
def chest_at(a, y, grow=0.0):
    """Just outside the ribs: a in degrees from its right by the front (90)."""
    a = np.radians(a)
    w = np.interp(y, [16, 24, 40, 56, 68, 76], [22, 25, 30, 30.5, 27, 19]) + grow
    f = np.interp(y, [16, 24, 40, 56, 68, 76], [17, 20.5, 25, 26, 22, 14]) + grow
    b = np.interp(y, [16, 24, 40, 56, 68, 76], [22, 23, 24, 25.5, 24.5, 20]) + grow
    c, s = np.cos(a), np.sin(a)
    return np.stack([c * w, np.broadcast_to(y, np.shape(c * w)).astype(float), -np.where(s > 0, s * f, s * b)], -1)


def lapel(s, order, lift):
    """One side of the robe: from the shoulder across the breast to the other hip, its edge trimmed."""
    rows, cols = 15, 7
    P = np.zeros((rows, cols, 3))
    for r, t in enumerate(np.linspace(0, 1, rows)):
        y = 76 - 41 * t
        inner = 58 + 62 * t ** 1.15     # degrees: past the middle as it comes down
        outer = 2 + 6 * math.sin(t * math.pi)
        for c, q in enumerate(np.linspace(0, 1, cols)):
            P[r, c] = chest_at(outer + (inner - outer) * q, y, 1.4 + lift + .8 * math.sin(q * math.pi) + (1.4 if q == 1 else 0))
    P[..., 0] *= s
    if s < 0:
        P = P[:, ::-1]
    grid('chest', 3, P[::-1], PLATE, order, .5, along=np.linspace(1, 0, rows)[:, None], u=np.linspace(.12, .88, cols)[None])
    grid('chest', 3, (P - unit(P * [1, 0, 1]) * 1.4)[::-1], PLATE, order, .25, along=np.linspace(1, 0, rows)[:, None], u=np.linspace(.12, .88, cols)[None], flip=True)
    edge = P[:, -1 if s > 0 else 0]
    tube('chest', 3, edge, 4.6, 2.4, TRIM, order + .05, up=(0, 0, -1), k=6, tone=.8, n=20)


lapel(-1, .08, 0)
lapel(1, .14, 1.8)
for j, a in enumerate((205, 232, 270, 308, 335)):  # its back is closed by long leaves, the spine's thorns between them
    top, low = chest_at(a, 76, 1), chest_at(a, 36, 3.5)
    petal('chest', 3, top, low, chest_at(a, 56, 0) * [1, 0, 1], 23, PLATE, .1 + abs(j - 2) * .03, curl=.05, cup=.28, bulge=.5)

# a high collar of leaves behind the head
for j in range(7):
    a = 180 + 18 + j * 24
    top = np.array([math.cos(rad(a)) * 27, 107 - abs(j - 3) * 4.5, -math.sin(rad(a)) * 24 + 8])
    petal('chest', 3, (math.cos(rad(a)) * 13, 75, -math.sin(rad(a)) * 9 + 10), top, -(top - [0, 90, 10]) * [1, .2, 1], 17, PLATE, .34 + abs(j - 3) * .03, curl=-.3, cup=-.3, thick=1.3)

for s, d in SIDES:
    mantle, a, f, h = 'mantle_' + d, 'arm_' + d, 'fore_' + d, 'hand_' + d
    # shoulder leaves: three rows, each longer, their ends turned up like flames
    for row, (n, l0, w, y0, o) in enumerate(((3, 40, 25, 71, .22), (3, 32, 22, 75, .27), (2, 23, 19, 79, .32))):
        for j in range(n):
            q = (j - (n - 1) / 2) * (34 - row * 4)
            dx, dz = math.cos(rad(q)), math.sin(rad(q))
            root = (17 + row, y0, 8 + dz * 8)
            tip = (17 + row + dx * l0, y0 - 5 + row * 2.4, 8 + dz * (l0 + 2))
            petal(mantle, 3, m(root, s), m(tip, s), (s * .3, 1, 0), w, PLATE, o + abs(j - (n - 1) / 2) * .03, curl=.42, cup=.34, rows=10, bulge=.4)
    # the upper arm: two bands and a leaf
    for y in (60, 54):
        ring(a, 3, m((33, y, 9), s), (0, 1, 0), 7.2, 3, TRIM, .36, n=16, k=6)
    petal(a, 3, m((36, 66, 9), s), m((38.5, 41, 9), s), (s, 0, 0), 16, PLATE, .38, curl=.12, cup=.5)
    # the forearm: a bracer whose leaves stand back at the elbow
    for j, (q, l) in enumerate(((-52, 40), (52, 40), (0, 52))):
        dx, dz = math.cos(rad(q)), math.sin(rad(q))
        petal(f, 3, m((32 + dx * 4.6, -5, 6 + dz * 5), s), m((32.6 + dx * 9, -5 + l, 8 + dz * 10), s), (s * dx, 0, dz), 15, PLATE, .42 + j * .03, curl=.2, cup=.55, bulge=.35)
    ring(f, 3, m((32, -3, 6), s), (0, 1, 0), 7, 3.4, TRIM, .42, n=16, k=6)
    petal(h, 3, m((35, -5, 6), s), m((33.6, -22, 6), s), (s, 0, 0), 15, PLATE, .5, curl=.03, cup=.3, bulge=.55, point=.45)

# the mask: calm, over the upper face; below it the bare jaw
rows = np.linspace(.18, .99, 20)
wrap = np.radians(np.linspace(-14, 194, 27))[::-1]
face = skull(rows, wrap, 1.0, 0.0)
face[..., :] = np.stack([face[..., 0] * 1.1, face[..., 1] + (face[..., 1] - 104) * .03, face[..., 2] * 1.09 - .8], -1)
low = np.clip(1 - np.abs(face[..., 0]) / 10, 0, 1)      # its lower edge runs to a point over the nose
face[..., 1] = np.maximum(face[..., 1], 97.5 - 5.5 * low + 0 * face[..., 1])
grid('head', 3, face, MASK, .55, .55, u=(wrap / math.pi)[None], v=(rows * 40)[:, None], flip=True)
for s, d in SIDES:
    # its eyes: long slits of light in lacquer black, painted on to the temples, with a brow over them and a line down the cheek
    tube('head', 3, ms([(.8, 100.6, -15.4), (5.2, 102.6, -14.5), (10.2, 106.4, -9.6), (11.6, 111, -5)], s), [.4, 4.6, 3.6, .3], [1, 1.5, 1.4, .3], HORN, .72, n=13, k=8, tone=0)
    tube('head', 3, ms([(1.9, 101.3, -15.9), (5.2, 102.7, -15.2), (9.2, 105.3, -10.9)], s), [.3, 2.2, .3], [.8, 1.4, .3], GLOW, .85, n=9, k=6, tone=1)
    tube('head', 3, ms([(1.4, 105.4, -16), (5.6, 108.4, -15), (10.6, 112.6, -8.8)], s), [.6, 2.2, .3], [.7, 1.2, .3], HORN, .74, n=9, k=6, tone=0)
    tube('head', 3, ms([(5.4, 100.6, -14.6), (6.2, 97.6, -13.8), (5.4, 94.5, -13.9)], s), [1.7, 1.2, .3], [1.2, 1, .3], HORN, .78, n=7, k=6, tone=0)
    petal('head', 3, m((10.5, 106, -3), s), m((13.5, 76, -10), s), (s, 0, -.4), 11, PLATE, .6, curl=.12, cup=.3, bulge=.3, side=.04 * s)  # cheek guards
    petal('head', 3, m((10.4, 112, 2), s), m((25, 106, 8), s), (s * .2, .6, -.6), 9, PLATE, .62, curl=.3, cup=.3)
ring('head', 3, (0, 112.4, -14.6), (0, .28, -1), 3.4, 1.3, GLOW, .8, n=18, k=6, tone=1)
ball('head', 3, (0, 112.4, -14.9), (1.2, 1.2, .8), GLOW, .85, k=8, m=4, tone=1)
for j in range(5):  # a crown of leaves over the brow
    q = (j - 2) * 24
    petal('head', 3, (math.sin(rad(q)) * 9, 113, -math.cos(rad(q)) * 10), (math.sin(rad(q)) * 17, 128 - abs(j - 2) * 3, -math.cos(rad(q)) * 13), (math.sin(rad(q)), .2, -math.cos(rad(q))), 9, PLATE, .64 + abs(j - 2) * .02, curl=.22, cup=.35)
# hair of flame down its back
for j in range(9):
    q = (j - 4) / 4
    root = (q * 9, 116 - abs(q) * 9, 8 - abs(q) * 5)
    tube('head', 3, [root, (q * 17, 110 - abs(q) * 6, 21), (q * 24, 90, 34), (q * 25 + math.sin(j * 2.1) * 4, 62 + math.sin(j * 1.7) * 8, 42 + math.cos(j * 1.3) * 4)],
         [5, 10, 8, .5], [4, 4, 3, .5], MANE, .7 + abs(q) * .08, up=(1, 0, 0), n=14, k=7, shape='lens')


def waist_at(a, y, grow=0.0):
    a = np.radians(a)
    c, s = np.cos(a), np.sin(a)
    return np.stack([c * (28 + grow), np.broadcast_to(y, np.shape(c)).astype(float), -np.where(s > 0, s * (24 + grow), s * (25 + grow))], -1)


# the rope: two strands laid together, a knot in front, paper streamers
A = np.linspace(-90, 270, 100)
tube('waist', 3, waist_at(A, 35.5 - 2.5 * np.sin(np.radians(A))), 8.4, 5.0, ROPE, .5, k=10, twist=math.pi * 17, straight=True, tone=.6)
tube('waist', 3, waist_at(A[8:-8], 41.5 - 2 * np.sin(np.radians(A[8:-8]))), 4.4, 2.8, ROPE, .54, k=7, twist=math.pi * 24, straight=True, tone=.55)
tube('waist', 3, [(-6, 34, -27), (0, 39, -31), (6, 34, -27), (0, 30, -30.5), (-6, 34, -27)], 6, 5, ROPE, .6, n=20, k=8, twist=math.pi * 4, tone=.65)
for s, d in SIDES:
    end = tube('waist', 3, ms([(3, 33, -30), (7, 27, -32), (9, 18, -31), (9.6, 12, -30)], s), [4.6, 4.4, 4.2, 5], [3.4, 3.2, 3, 4], ROPE, .64, n=12, k=7, twist=math.pi * 4, tone=.6)[-1]
    for j in range(5):
        q = j * 1.26
        tube('waist', 3, [end, end + [math.cos(q) * 1.8, -5, math.sin(q) * 1.8], end + [math.cos(q) * 2.8, -12, math.sin(q) * 2.8]], [1.6, 2.2, .3], None, MANE, .7, up=(1, 0, 0), n=5, k=5)


def streamer(a, order):
    """Folded paper on a cord: four leaves, each hung off the last one's corner."""
    at = waist_at(np.array(a), 33.0, 4.0)
    out = unit(at * [1, 0, 1])
    side = np.cross([0, 1, 0], out)
    y, x = 33.0, 0.0
    for j in range(4):
        step = 1.9 if j % 2 == 0 else -1.9
        q = [[(x - 2.4, y), (x + 2.4, y)], [(x - 2.4 + step * 1.4, y - 6.2), (x + 2.4 + step * 1.4, y - 6.2)]]
        P = np.array([[at * [1, 0, 1] + side * px + [0, py, 0] + out * (j * .5) for px, py in row] for row in q])
        cloth('waist', 3, P[::-1], PAPER, order + j * .04, .9, along=np.array([[1.], [0.]]))
        x += step * 1.4 + (-step * .5)
        y -= 5.4


for a in (52, 128, 12, 168, 216, 324, 270):
    streamer(a, .66)

# the skirt: long leaves over a wide cloth whose hem burns; open in front, where its user stands
for lay, (n, y1, flare, w, mat, o, curl) in enumerate(((13, 1, 1.72, 21, CLOTH, .4, .16), (12, 13, 1.5, 17, PLATE, .46, .3))):
    for j in range(n):
        a = 90 + 24 + (360 - 48) * (j + .5) / n
        root, tip = waist_at(np.array(a), 34.0, -1 + lay * 2.5), waist_at(np.array(a), float(y1), 0) * [flare, 1, flare]
        petal('waist', 3, root, tip, root * [1, 0, 1], w, mat, o + abs(j - (n - 1) / 2) / n * .1, curl=curl, cup=.22, rows=11, bulge=.6, point=.5 if lay == 0 else .8)

# the cloak on its back
rows, cols = 18, 21
P = np.zeros((rows, cols, 3))
for r, t in enumerate(np.linspace(0, 1, rows)):
    for c, q in enumerate(np.linspace(-1, 1, cols)):
        a = rad(270 + q * (62 + 10 * t))
        fold = math.sin(q * 15) * (1 + 3.4 * t)
        rx = 24 + 24 * t ** 1.1 + fold
        rz = 25 + 26 * t ** 1.3 + fold
        P[r, c] = (math.cos(a) * rx, 79 - 80 * t + 2 * math.cos(q * 3), 4 - math.sin(a) * rz)
cloth('chest', 3, P[::-1], MANE, .3, .5, along=np.linspace(1, 0, rows)[:, None])
print('body done', len(grids))

exec(open(os.path.join(HERE, 'arms.py')).read())
exec(open(os.path.join(HERE, 'colossus.py')).read())

if __name__ == '__main__':
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    print('bones %d, pieces %d, faces %d' % save(OUT), os.path.getsize(OUT) // 1024, 'KB')
    if '--look' in sys.argv:
        from look import look
        look(sys.argv[sys.argv.index('--look') + 1])
