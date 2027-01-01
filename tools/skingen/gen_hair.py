#!/usr/bin/env python3
"""NOIRM's hair: every style and every fringe, as data (docs/ART_STYLE.md, "Hair"). The kit is hair_kit.py: big tapered locks
with a lit and a shadow side, sharp tips and an inked outline.

A style is a cap (how low the hair grows on the scalp) and a list of locks. The locks marked "front" are its fringe: the creator can
swap them for another one of FRINGES. Styles that were retired in the character wave (2026-12-24) live on as ALIASES, a style plus a
fringe, so every saved look still loads and still looks like itself.

    python3 tools/skingen/gen_hair.py                          # the atlas, the styles, the fringes and the creator's buttons
    python3 tools/skingen/gen_hair.py --sheet out.png [id ...]  # a contact sheet to look at (writes nothing else)

Written files: assets/noirm/hair/styles/<id>.json, hair/fringes/<id>.json, hair/atlas.json, textures/entity/hair/locks.png,
textures/gui/hair_styles.png, textures/gui/hair_fringes.png. All art is original and drawn by this code.
"""
import argparse
import glob
import json
import math
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import hair_kit as kit  # noqa: E402
from hair_kit import Hair, On, S, V, unit  # noqa: E402

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
ASSETS = os.path.join(ROOT, "src/main/resources/assets/noirm")
UP = V(0, -1, 0)
SIDES = (-1, 1)


# ---------------------------------------------------------------------------
# Pieces that many styles share
# ---------------------------------------------------------------------------

def nape(H, drop=.8, flick=.5, top=True, sides=True):
    """The back of the head: rows of locks that lie close, the upper over the lower."""
    for x, j in zip((-4.0, -2.0, 0, 2.0, 4.0), (0, .7, .2, .9, .1)):
        H.lock([On(x, -4.5, 4.7), On(x, -2, 4.7, .35), On(x * 1.02, drop - .9 + j, 4.7, .3) + V(0, .4, flick * .6)], 2.7, .8, 1, 6,
               bulge=.45, base=.9)
    if sides:
        for s in SIDES:
            for z, y0, y1, t in ((3.0, -4.2, -.4, 1), (1.2, -6.4, -2.2, 0), (3.6, -7.4, -2.8, 0)):
                H.lock([On(s * 4.7, y0 - .8, z - .9, .05), On(s * 4.7, (y0 + y1) / 2, z, .5),
                        On(s * 4.7, y1, z + .9, .35) + V(s * flick * .5, 0, .2)], 2.7, .85, t, 6, bulge=.45, base=.9)
    if top:
        for x, j in zip((-3.2, -1.1, 1.1, 3.2), (.2, .8, 0, .6)):
            H.lock([On(x * .9, -8.4, 3.8, .1), On(x, -6, 4.7, .7), On(x * 1.06, -2.9 + j, 4.7, .7) + V(0, 0, flick)], 2.9, 1.0, 0, 7,
                   bulge=.45, base=.9)


def crown(H, angles=(-150, -90, -30, 30, 90, 150), reach=48, w=3.2, start=88):
    """A flat star of locks over the crown, to close the top."""
    for a in angles:
        H.lock([S(a, start, .1), S(a, (start + reach) / 2 + 2, .55), S(a * 1.02, reach, .5)], w, .8, 0, 5)


def row(H, angles, top, end, w=2.8, t=.9, tone=0, lift=.7, out=.5, turn=0.0, jitter=0.0, seg=7, base=.85, bulge=.42, tip=0.0, start=.1,
        split=True):
    """Locks that fall over the head side by side, from el `top` down to el `end`, each turned by `turn` degrees on its way."""
    for i, a in enumerate(angles):
        j = (H.rng.random(3) - .5) * 2 * jitter if jitter else (0, 0, 0)
        e = end + ((i * 5) % 3 - 1) * 3.5 + j[0] * 8
        H.lock([S(a - turn * .5, top, start), S(a + j[1] * 6, (top + e) / 2, lift), S(a + turn + j[1] * 14, e, out + abs(j[2]) * .8)],
               w * (1 + j[2] * .12), t, tone if isinstance(tone, int) else tone[i % len(tone)], seg, bulge, tip, base=base, split=split)


def spike(H, a, e, length, w, lean=0.0, side=0.0, back=0.0, t=None, tone=0, seg=7, sink=-.6, bulge=.12, up=(0, -1, -.6), aim=None):
    """A spike growing out of the head at (a, e): its tip leans by lean (up is minus), side (their left) and back."""
    p = S(a, e, sink)
    o = unit(p - V(0, -3.4, 0)) if aim is None else unit(aim)
    H.lock([p, p + o * length * .45 + V(side * .15, lean * .15, back * .15), p + o * length + V(side, lean, back)], w,
           w * .46 if t is None else t, tone, seg, base=1, bulge=bulge, up=up)


def pulled(H, knot, angles=None, w=2.8, low=-8, front=50, lift=.35, nape_row=True):
    """Hair combed back tight from the hairline to a knot."""
    knot = np.asarray(knot, float)
    d = unit(knot - kit.CENTRE)
    for i, a in enumerate(angles or (0, 24, -24, 46, -46, 70, -70, 95, -95, 120, -120)):
        e0 = front if abs(a) < 30 else front - 10 if abs(a) < 60 else 6 if abs(a) < 80 else low
        p = S(a, e0, .05)
        m = unit(unit(p - kit.CENTRE) * .8 + d * .9)
        H.lock([p, kit._on_cap(m, lift), knot], w, .55, 1 if i % 3 == 1 else 0, 7, .4, .35, base=.8, split=False)
    if nape_row:
        for i, a in enumerate((138, 159, 180, 201, 222)):
            p = S(a, -33, -.1)
            m = unit(unit(p - kit.CENTRE) * .9 + d * .8)
            H.lock([p, kit._on_cap(m, .4), knot], 2.7, .6, i % 2, 7, .45, .3, base=.35, split=False)


def combed(H, knot, side, low=-38, top=74, n=7, w=2.1, dip=0):
    """The back of the head combed from a parting in the middle to a knot at one side: slim locks, fanned, the two sides out of step."""
    for i in range(n):
        f = (i + (.5 if side > 0 else 0)) / n
        e = low + (top - low) * f
        far = unit(np.asarray(knot, float) - kit.CENTRE)
        p = S(180 - side * 1, e, .0)
        m = unit(unit(p - kit.CENTRE) + far * .55 + V(0, .12 + dip, 0))
        q = unit(unit(p - kit.CENTRE) * .5 + far + V(0, .10 + dip, 0))
        H.lock([p, kit._on_cap(m, .42), kit._on_cap(q, .45), knot], w, .62, 1 if i % 3 == 1 else 0, 8, .45, .3, base=.35, split=False)


def tie(H, at, along, size=1.0, tone=kit.CLOTH_DARK):
    """The cord a tail is tied with: a few turns of it."""
    at, along = np.asarray(at, float), unit(along)
    side = unit(np.cross(along, V(0, 0, 1) if abs(along[2]) < .8 else UP))
    over = np.cross(along, side)
    for k in range(6):
        a0, a1 = k / 6 * 2 * math.pi, (k + 1.15) / 6 * 2 * math.pi
        p, m, q = (at + (side * math.cos(x) + over * math.sin(x)) * size for x in (a0, (a0 + a1) / 2, a1))
        H.lock([p, m, q], .8, .34, 0, 2, .5, 1, base=1, split=False, centre=at, solid=tone if k % 2 else tone - 1)


def fall(root, out, length, bend=.35, gravity=1.0, steps=6, clear=2.7):
    """The middle line of hair that leaves `root` along `out` and then falls, staying clear of the back."""
    p, d = np.asarray(root, float), unit(out)
    pts = [p]
    for i in range(steps):
        d = unit(d + V(0, 1, 0) * gravity * bend * (1 + i * .9))
        p = p + d * length / steps
        if p[1] > -1 and p[2] > 0:
            p = V(p[0], p[1], max(p[2], clear))
        pts.append(p)
    return pts


def tail(H, root, out, length, w=2.4, n=6, spread=1.0, bend=.35, t=None, ragged=.25, steps=6, clear=2.7, flare=0.0):
    """A tail: a bundle of long locks from a tie."""
    line = fall(root, out, length, bend, steps=steps, clear=clear)
    for i in range(n):
        a = i / n * 2 * math.pi + .5
        size = 1 - ragged * ((i * 3) % 4) / 3
        pts = []
        for k, p in enumerate(line):
            f = k / steps
            r = spread * (.25 + .75 * math.sin(min(1, f * 1.7) * math.pi / 2)) + flare * f
            d = unit(line[min(k + 1, steps)] - line[max(k - 1, 0)])
            s = unit(np.cross(d, V(0, 0, 1) if abs(d[2]) < .9 else UP))
            o = np.cross(d, s)
            pts.append(line[0] + (p - line[0]) * size + (s * math.cos(a) + o * math.sin(a)) * r * .8)
        H.lock(pts[::2] if len(pts) > 5 else pts, w, w * .4 if t is None else t, 1 if i % 3 == 1 else 0, 9, .4, 0, base=.6, centre=None,
               up=(math.cos(a) * .7, -.1, .8 if math.sin(a) > -.3 else -.5), swing=1.0, pivot=root)


def braid(H, line, w=2.2, n=9, swing=1.0, tuft=1.8, end=.55, knot=kit.CLOTH_DARK):
    """A plait along a line: fat locks laid left over right, a cord and a tuft at its end."""
    L = kit.spline(line, n)
    D = np.gradient(L, axis=0)
    for i in range(n):
        size = w * (1 - (1 - end) * i / n)
        d = unit(D[i])
        o = V(L[i][0] * .25, 0, L[i][2])
        o = unit(o - d * (o @ d))
        s = np.cross(d, o)
        for g in SIDES:
            step = L[i + 1] - L[i]
            a = L[i] + s * g * size * .46 + step * (.25 if g > 0 else -.25)
            H.lock([a - o * .1, a + step * .7 + o * size * .16 - s * g * size * .18, a + step * 1.5 - s * g * size * .52], size * .86, size * .38,
                   1 if g > 0 or i % 3 else 0, 4, .45, .25, up=o, base=.7, split=False, swing=swing, pivot=L[0])
    d = unit(D[-1])
    if knot is not None:
        tie(H, L[-1], d, w * end * .55, knot)
    for lock in H.locks[-6:]:
        lock["swing"], lock["pivot"] = swing, L[0]
    for g in (-.7, 0, .7):
        s = np.cross(d, V(0, 0, 1))
        H.lock([L[-1], L[-1] + d * tuft * .5 + s * g * .5, L[-1] + d * tuft * (1.1 - abs(g) * .3) + s * g * .8], w * .55, w * .25, 0, 5, .4,
               up=(0, 0, 1 if L[-1][2] > 0 else -1), split=False, swing=swing, pivot=L[0])


def bun(H, centre, r, n=9, tilt=(0, 0, 1)):
    """A bun: locks wound around a ball."""
    c, axis = np.asarray(centre, float), unit(tilt)
    side = unit(np.cross(axis, UP if abs(axis[1]) < .9 else V(1, 0, 0)))
    over = np.cross(axis, side)
    for ring, (k, size) in enumerate(((.0, 1.0), (.62, .80), (.92, .42))):
        m = max(3, n - ring * 3)
        for i in range(m):
            a0 = i / m * 2 * math.pi + ring * .4
            pts = []
            for f in (0, .5, 1.0):
                a = a0 + f * 2 * math.pi / m * 2.0
                pts.append(c + (side * math.cos(a) + over * math.sin(a)) * r * size * (1 - .12 * f) + axis * r * (k + f * .10))
            H.lock(pts, r * .98, r * .34, 1 if (i + ring) % 3 == 1 else 0, 5, .4, .1, base=.55, split=False, centre=c - axis * r * .3)


def back_hair(H, length=9.6, angles=(108, 132, 156, 180, 204, 228, 252), w=2.9, tip=0.0, flare=.9, wave=0.0, ragged=1.0, start=60, z=2.9, out=0.0,
              tones=(0, 1)):
    """Long hair down the back, from the crown."""
    for i, a in enumerate(angles):
        p = S(a, -20, .4)
        y = length + ((i * 2) % 3 - 1) * ragged * .8
        pts = [S(a, start, .1), S(a, 20, .7), p, V(p[0] * .98, 1.6, max(p[2] * .9, z))]
        if wave:
            for k, f in enumerate((.3, .55, .8)):
                pts.append(V(p[0] * (flare + .1) + wave * (1 if (k + i) % 2 else -1), 1.6 + (y - 1.6) * f, max(p[2] * .85, z) + out * f + .25 * (k % 2)))
        elif length > 5:
            pts.append(V(p[0] * (1 + flare) / 2, 1.6 + (y - 1.6) * .5, max(p[2] * .85, z) + out * .5))
        pts.append(V(p[0] * flare, y, max(p[2] * .8, z) + out))
        H.lock(pts, w, .8, tones[i % len(tones)], 12 if wave else 11, .45, tip, base=.8, up=(p[0] * .25, 0, 1), pivot=p, swing=.8)


# ---------------------------------------------------------------------------
# Fringes: what falls over the forehead and beside the face
# ---------------------------------------------------------------------------

def f_none(H):
    pass


def f_spikes(H):                                     # short points over the brow, thrown apart
    for a, a2, e, w, t in ((-46, -50, 14, 2.4, 1), (46, 52, 12, 2.4, 1), (-28, -36, 17, 2.7, 0), (30, 38, 18, 2.7, 0), (-8, -15, 14, 2.9, 0),
                           (12, 16, 20, 2.7, 0)):
        H.lock([S(a * .7, 66, .1), S(a, 40, 1.0), S(a2, e, .9)], w, 1.0, t, 7, base=.9, bulge=.3)
    for s in SIDES:
        H.lock([S(s * 62, 40, .2), S(s * 66, 14, .9), S(s * 64, -14, .7)], 2.0, .8, 1, 6)


def f_frame(H):                                      # long locks down both sides of the face, two short ones between
    for s in SIDES:
        H.lock([S(s * 10, 74, .1), S(s * 34, 52, 1.1), S(s * 47, 16, 1.0), S(s * 48, -16, .8), S(s * 43, -42, .9)], 3.1, 1.2, 0, 9, bulge=.4)
        H.lock([S(s * 30, 70, .1), S(s * 58, 36, .9), S(s * 60, 0, .8), S(s * 56, -26, .7)], 2.4, 1.0, 1, 8)
    H.lock([S(6, 76, .2), S(8, 48, 1.1), S(22, 20, 1.0), S(27, 6, .9)], 2.5, 1.0, 0, 7)
    H.lock([S(-4, 76, .2), S(-10, 48, 1.1), S(-24, 24, .9)], 2.2, 1.0, 0, 7)


def f_tossed(H):                                     # short points all blown to their left
    for a, a2, e, w in ((-44, -40, 22, 2.0), (-22, -12, 24, 2.2), (8, 24, 22, 2.4), (32, 46, 14, 2.3)):
        H.lock([S(a - 14, 66, .1), S(a, 44, .9), S(a2, e, .8)], w, .9, 0, 6)
    for s in SIDES:
        H.lock([S(s * 62, 40, .2), S(s * 66, 16, .8), S(s * 62, -8, .6)], 1.9, .7, 1, 6)


def f_level(H):                                      # a level fringe, cut straight above the brows
    for a, e, t in ((-40, 14, 1), (-24, 15, 0), (-8, 14, 1), (8, 15, 0), (24, 14, 1), (40, 15, 0)):
        H.lock([S(a * .55, 72, .1), S(a * .9, 44, .95), S(a, e, .75)], 2.35, .7, 0, 7, base=.85, bulge=.6, tip=.55)


def f_sidelocks(H):                                  # the level fringe with long straight locks before the ears
    f_level(H)
    for s in SIDES:
        H.lock([S(s * 46, 72, .1), S(s * 60, 34, .8), S(s * 58, -8, .8), S(s * 52, -46, .8), V(s * 4.2, 3.4, -3.3), V(s * 4.0, 6.0, -3.0)], 2.3, .9,
               0, 11, bulge=.4, tip=.12)


def f_one_eye(H):                                    # a heavy lock over their left eye
    H.lock([S(-2, 80, .2), S(14, 54, 1.5), S(34, 24, 1.4), S(42, -6, 1.1), S(40, -34, .9)], 3.0, 1.2, 0, 9, bulge=.45)
    H.lock([S(2, 80, .2), S(6, 52, 1.2), S(13, 24, 1.0)], 2.2, .9, 0, 7)
    H.lock([S(-8, 78, .2), S(-22, 50, 1.2), S(-32, 20, .9)], 2.4, 1.0, 0, 7)
    for s in SIDES:
        H.lock([S(s * 14, 78, .1), S(s * 44, 54, 1.4), S(s * 56, 14, 1.5), S(s * 52, -24, 1.2), V(s * 4.9, 2.6, -3.6)], 3.0, 1.2, 0, 10, bulge=.4)


def f_parted(H):                                     # parted on their right, chin-long at the sides
    for s in SIDES:
        H.lock([S(s * 8 - 8, 82, .1), S(s * 40 - 3, 56, .9), On(s * 4.6, -5.6, -4.2, .55), On(s * 4.6, -2.6, -4.2, .55), On(s * 4.5, -.3, -4.2, .35),
                On(s * 4.5, .2, -4.2, .4) + V(s * .5, 1.0, -.2)], 2.9, 1.1, 0, 11, bulge=.5)
    H.lock([S(-14, 82, .1), S(-2, 54, 1.1), S(18, 27, 1.0), S(34, 11, .8)], 2.7, .9, 0, 8)
    H.lock([S(-16, 82, .1), S(-24, 50, 1.0), S(-38, 20, .9)], 2.3, .9, 0, 7)


def f_wisps(H):                                      # what slips out of hair that is tied back
    for s in SIDES:
        H.lock([S(s * 50, 46, .1), S(s * 56, 14, .7), S(s * 53, -24, .6)], 1.9, .7, 1, 7)
    H.lock([S(-6, 54, .1), S(-2, 40, 1.0), S(-16, 14, .9)], 1.7, .7, 0, 7)
    H.lock([S(4, 54, .1), S(8, 40, .9), S(14, 22, .8)], 1.4, .6, 0, 6)


def f_curtain(H):                                    # parted in the middle, swinging out over the cheekbones
    for s in SIDES:
        H.lock([S(s * 3, 82, .1), S(s * 14, 56, 1.3), S(s * 32, 26, 1.3), S(s * 46, 0, 1.2), S(s * 50, -16, 1.4)], 2.9, 1.1, 0, 9, bulge=.45)
        H.lock([S(s * 12, 80, .1), S(s * 42, 50, 1.0), S(s * 58, 8, 1.0), S(s * 56, -28, .9)], 2.7, 1.0, 1, 8, bulge=.45)
        H.lock([S(s * 2, 80, .2), S(s * 8, 52, 1.0), S(s * 18, 28, .9)], 1.7, .7, 0, 6)


def f_swept_left(H, s=1):                            # everything carried over to their left
    H.lock([S(-52 * s, 62, .1), S(-20 * s, 54, 1.3), S(18 * s, 30, 1.3), S(44 * s, 10, 1.1), S(58 * s, -8, 1.2)], 3.2, 1.2, 0, 9, bulge=.45)
    H.lock([S(-50 * s, 50, .1), S(-24 * s, 40, 1.0), S(4 * s, 22, 1.0), S(22 * s, 8, .8)], 2.6, 1.0, 0, 8, bulge=.42)
    H.lock([S(-54 * s, 40, .1), S(-38 * s, 28, .8), S(-22 * s, 14, .7)], 2.0, .8, 1, 6)
    H.lock([S(-10 * s, 74, .2), S(30 * s, 50, 1.2), S(58 * s, 18, 1.1), S(64 * s, -14, .9)], 2.8, 1.0, 1, 8, bulge=.45)
    H.lock([S(-62 * s, 40, .1), S(-66 * s, 12, .7), S(-62 * s, -14, .6)], 2.0, .8, 1, 6)


def f_swept_right(H):
    f_swept_left(H, -1)


def f_messy(H):                                      # a tousled fringe down to the brows, no two locks alike
    for a, a2, e, w, h, t in ((-50, -44, 4, 2.3, .8, 1), (-34, -40, 13, 2.6, 1.1, 0), (-18, -8, 11, 2.4, .9, 0), (0, -6, 18, 2.6, 1.3, 0),
                              (16, 24, 10, 2.5, 1.0, 0), (34, 28, 15, 2.5, 1.2, 0), (50, 46, 2, 2.3, .8, 1)):
        H.lock([S(a * .6, 70, .1), S(a, 42, h), S(a2, e, h * .8)], w, .95, t, 7, base=.9, bulge=.35)
    for s in SIDES:
        H.lock([S(s * 62, 42, .2), S(s * 67, 12, .9), S(s * 61, -20, .8)], 2.1, .8, 1, 6)


def f_heavy(H):                                      # long and uneven, hanging into the eyes
    for a, a2, e, w, t in ((-46, -47, -10, 2.4, 1), (-30, -33, 2, 2.6, 0), (-13, -17, 7, 2.6, 0), (4, 6, 0, 2.7, 0), (21, 18, 8, 2.5, 0),
                           (36, 38, -2, 2.6, 0), (50, 50, -14, 2.4, 1)):
        H.lock([S(a * .5, 76, .1), S(a * .9, 46, 1.2), S(a, 22, 1.1), S(a2, e, .9)], w, .95, t, 8, base=.85, bulge=.45)
    for s in SIDES:
        H.lock([S(s * 60, 44, .2), S(s * 66, 8, .9), S(s * 62, -30, .8)], 2.3, .9, 1, 7)


def f_short(H):                                      # cropped short: small points over the top of the forehead
    for a, a2, e, w, t in ((-46, -48, 26, 2.2, 1), (-31, -35, 31, 2.4, 0), (-15, -13, 27, 2.5, 0), (1, 5, 33, 2.5, 0), (17, 20, 27, 2.5, 0),
                           (33, 31, 32, 2.4, 0), (47, 49, 25, 2.2, 1)):
        H.lock([S(a * .8, 70, .1), S(a, 50, .9), S(a2, e, .7)], w, .9, t, 6, base=.95, bulge=.28)
    for s in SIDES:
        H.lock([S(s * 62, 40, .1), S(s * 66, 20, .5), S(s * 64, 2, .35)], 1.8, .6, 1, 5)


def f_strands(H):                                    # a bare forehead and two long thin strands
    for s in SIDES:
        H.lock([S(s * 5, 60, .1), S(s * 16, 46, 1.5), S(s * 34, 20, 1.5), S(s * 40, -12, 1.2), S(s * 37, -40, 1.0), V(s * 3.4, 1.6, -4.6)], 1.7, .8, 0,
               11, bulge=.35)
        H.lock([S(s * 60, 42, .1), S(s * 64, 10, .7), S(s * 60, -20, .6)], 1.8, .7, 1, 6)


def f_slant(H):                                      # cut on a slant: short on their right, long on their left
    for i, a in enumerate((-46, -29, -12, 5, 22, 39, 54)):
        e = 26 - i * 6.2
        H.lock([S(a * .5 - 8, 74, .1), S(a * .9, 46, 1.0), S(a, max(e, 20), .95), S(a + 1, e, .8)], 2.5, .8, i % 2, 7, base=.85, bulge=.55, tip=.35)
    H.lock([S(-62, 40, .1), S(-66, 14, .7), S(-62, -8, .6)], 2.0, .8, 1, 6)


def f_soft(H):                                       # a plain fringe, lying flat, its ends a little uneven
    for i, (a, e) in enumerate(((-47, 6), (-31, 11), (-15, 9), (1, 12), (17, 9), (32, 11), (47, 6))):
        H.lock([S(a * .5, 76, .1), S(a * .9, 48, .75), S(a, 28, .7), S(a * 1.01, e, .5)], 2.95, .5, 0 if i % 3 else 1, 8, base=.85, bulge=.6, tip=.42, split=False)
    for s in SIDES:
        H.lock([S(s * 60, 50, .1), S(s * 65, 18, .6), S(s * 64, -10, .45)], 2.3, .5, 1, 6, bulge=.5, tip=.25, split=False)


def f_side_soft(H):                                  # parted on their right and laid over to their left, close to the forehead
    for a0, a1, a2, e, w, t in ((-26, 10, 40, 14, 3.0, 0), (-28, -4, 20, 13, 2.9, 0), (-30, -16, 1, 16, 2.6, 1), (-20, 28, 55, 6, 2.9, 0)):
        H.lock([S(a0, 74, .1), S(a1, 50, .8), S((a1 + a2) / 2 + 4, 30, .75), S(a2, e, .5)], w, .6, t, 8, base=.85, bulge=.5, tip=.22, split=False)
    H.lock([S(-32, 72, .1), S(-42, 46, .7), S(-50, 18, .55)], 2.7, .55, 0, 7, base=.85, bulge=.5, tip=.25, split=False)
    for s in SIDES:
        H.lock([S(s * 58, 50, .1), S(s * 65, 18, .6), S(s * 64, -8, .45)], 2.3, .5, 1, 6, bulge=.5, tip=.25, split=False)


def f_open(H):                                       # parted in the middle, the forehead open, tucked away at the temples
    for s in SIDES:
        H.lock([S(s * 2, 80, .1), S(s * 16, 56, .8), S(s * 36, 36, .8), S(s * 54, 12, .6)], 2.9, .6, 0, 8, base=.85, bulge=.5, tip=.25, split=False)
        H.lock([S(s * 14, 78, .1), S(s * 42, 52, .7), S(s * 62, 18, .6), S(s * 66, -10, .45)], 2.7, .55, 1, 8, base=.85, bulge=.5, tip=.25, split=False)


def f_brushed(H):                                    # brushed off the forehead, short and flat
    for i, a in enumerate((-44, -27, -9, 9, 27, 44)):
        H.lock([S(a, 36, .02), S(a * .98, 46, .75), S(a * .9, 62, .7), S(a * .7, 80, .4)], 2.6, .5, i % 2, 6, base=.9, bulge=.45, tip=.3, split=False)
    for s in SIDES:
        H.lock([S(s * 58, 46, .1), S(s * 64, 24, .45), S(s * 65, 4, .3)], 2.1, .45, 1, 5, bulge=.5, tip=.3, split=False)


def f_veil(H):                                       # thin and see-through, long enough to touch the lashes
    for i, (a, e) in enumerate(((-46, 2), (-33, 7), (-20, 3), (-7, 8), (6, 4), (19, 8), (32, 3), (46, 1))):
        H.lock([S(a * .5, 76, .1), S(a * .9, 50, .8), S(a, 30, .75), S(a * 1.02, e, .55)], 1.75, .45, 1 if i % 3 == 1 else 0, 8, base=.95, bulge=.45, tip=.1, split=False)
    for s in SIDES:
        H.lock([S(s * 52, 60, .1), S(s * 62, 24, .75), S(s * 60, -14, .7), S(s * 54, -40, .6)], 2.1, .6, 1, 8, bulge=.45, tip=.1, split=False)


def f_between(H):                                    # one long strand down between the eyes, the rest out of the way
    H.lock([S(-7, 80, .1), S(-3, 54, 1.4), S(3, 28, 1.3), S(5, 2, 1.0), S(1, -20, 1.0)], 2.0, .8, 0, 10, bulge=.35)
    for s in SIDES:
        H.lock([S(s * 8, 80, .1), S(s * 24, 56, 1.1), S(s * 42, 30, 1.0), S(s * 52, 6, .9)], 2.6, .9, 0, 8, bulge=.45)
        H.lock([S(s * 46, 62, .1), S(s * 62, 30, .8), S(s * 62, -6, .7)], 2.2, .8, 1, 7)


def f_crossed(H):                                    # two long strands that cross over the nose
    for s, e in ((1, -6), (-1, 2)):
        H.lock([S(s * 20, 74, .1), S(s * 18, 50, 1.3 + s * .15), S(s * 4, 26, 1.3 + s * .2), S(-s * 12, e, 1.0)], 1.9, .8, 0 if s > 0 else 1, 9, bulge=.35)
        H.lock([S(s * 26, 74, .1), S(s * 42, 46, 1.0), S(s * 50, 16, .9)], 2.5, .9, 0, 7)
        H.lock([S(s * 60, 42, .1), S(s * 65, 12, .7), S(s * 62, -16, .6)], 2.0, .7, 1, 6)


def f_choppy(H):                                     # cut with a kunai: blunt ends at all heights
    for i, (a, e) in enumerate(((-47, 2), (-32, 14), (-17, 6), (-3, 17), (11, 8), (26, 16), (39, 5), (50, -4))):
        H.lock([S(a * .5, 74, .1), S(a * .9, 46, .95), S(a, max(e, 24), .9), S(a, e, .7)], 2.2, .7, i % 2, 7, base=.9, bulge=.6, tip=.5, split=False)


FRINGES = {"none": f_none, "spikes": f_spikes, "frame": f_frame, "tossed": f_tossed, "level": f_level, "sidelocks": f_sidelocks,
           "one_eye": f_one_eye, "parted": f_parted, "wisps": f_wisps, "curtain": f_curtain, "swept_left": f_swept_left,
           "swept_right": f_swept_right, "messy": f_messy, "heavy": f_heavy, "short": f_short, "strands": f_strands, "slant": f_slant,
           "soft": f_soft, "side_soft": f_side_soft, "open": f_open, "brushed": f_brushed,
           "veil": f_veil, "between": f_between, "crossed": f_crossed, "choppy": f_choppy}


# ---------------------------------------------------------------------------
# The styles. Each builds everything but the fringe and names the fringe it is worn with.
# ---------------------------------------------------------------------------

STYLES = {}


def style(fringe, seed=None, shards=.9):
    """Registers a style function: its own fringe and its random seed."""
    def register(fn):
        STYLES[fn.__name__[2:]] = (fn, fringe, seed if seed is not None else 11 + 7 * len(STYLES), shards)
        return fn
    return register


@style("spikes", 21)
def s_spiky(H):                                      # a burst of short thick spikes
    H.hairline(44, 12, -24)
    nape(H, .5, .5, False, False)
    for s in SIDES:
        H.lock([On(s * 4.7, -6.4, .4, .1), On(s * 4.7, -4.2, 2.0, .7), On(s * 4.7, -2.4, 3.8, .5) + V(s * 1.0, 0, 1.2)], 2.8, 1.1, 1, 6, base=1)
        H.lock([On(s * 4.7, -4.4, 3.0, .1), On(s * 4.5, -2.4, 4.4, .5), On(s * 4.2, -.8, 4.7, .5) + V(s * .7, .2, 1.0)], 2.6, 1.0, 1, 6, base=1)
    for x, y, n, dy, w in ((-3.4, -4.0, 2.8, 1.5, 3.0), (-1.2, -3.6, 3.2, 1.9, 3.2), (1.2, -3.8, 3.0, 1.7, 3.2), (3.4, -4.0, 2.8, 1.4, 3.0),
                           (-2.4, -5.8, 3.6, .6, 3.4), (0, -5.6, 4.0, .9, 3.6), (2.4, -5.8, 3.6, .5, 3.4)):
        p = On(x, y, 4.7, -.4)
        H.lock([p, p + V(x * .10, dy * .25, n * .5), p + V(x * .28, dy, n)], w, 1.4, 1 if y > -4.5 else 0, 6, base=1, bulge=.12, up=UP)
    for a, e, n, w, lean in ((80, 34, 4.4, 3.4, -.5), (-80, 34, 4.4, 3.4, -.5), (125, 36, 4.8, 3.6, -.6), (-125, 36, 4.8, 3.6, -.6),
                             (172, 38, 5.2, 3.8, -.8), (58, 56, 4.4, 3.4, -1.4), (-58, 58, 4.4, 3.4, -1.4), (110, 62, 5.2, 3.6, -1.2),
                             (-110, 62, 5.2, 3.6, -1.2), (180, 68, 5.6, 3.8, -1.0), (20, 74, 5.0, 3.6, -1.2), (-28, 70, 4.6, 3.4, -1.0),
                             (0, 88, 5.6, 3.6, -1)):
        spike(H, a, e, n, w, lean, np.sign(round(S(a, e)[0], 3)) * .25, .2, 1.7, sink=-.7)


@style("messy")
def s_messy(H):                                      # just out of bed: short tousled locks, every one its own way
    H.hairline(44, 10, -26)
    nape(H, .6, .7, True, False)
    row(H, (62, 86, 112, 138, -62, -86, -112, -138), 44, -14, 2.8, 1.0, (0, 1), .8, .9, jitter=.7)
    row(H, (20, 58, 96, 134, 172, -150, -112, -74, -30), 78, 34, 3.0, 1.1, (0, 0, 1), 1.0, 1.2, jitter=.9, base=.95, bulge=.3)
    for a, e, n, side, back in ((-30, 74, 3.0, -.8, .4), (40, 66, 3.0, 1.0, .2), (130, 60, 3.2, .9, .9), (-120, 58, 3.4, -1.0, .8), (180, 72, 3.4, .3, 1.2),
                                (75, 44, 2.6, 1.0, .5), (-80, 42, 2.6, -1.0, .5)):
        spike(H, a, e, n, 2.8, -.2, side, back, 1.2, sink=-.4, bulge=.2)


@style("short")
def s_short(H):                                      # a tidy short cut
    H.hairline(46, 14, -20)
    for x, j in zip((-4.0, -2.0, 0, 2.0, 4.0), (0, .5, .2, .6, .1)):
        H.lock([On(x, -5.4, 4.7), On(x, -3.4, 4.7, .3), On(x, -1.8 + j, 4.7, .15)], 2.7, .7, 1, 5, bulge=.45, base=.9)
    row(H, (66, 90, 114, 140, 165, -66, -90, -114, -140, -165), 58, 14, 2.9, .85, (0, 0, 1), .55, .5, turn=6, jitter=.25)
    row(H, (70, 94, 118, -70, -94, -118), 26, -2, 2.4, .6, 1, .35, .15)
    row(H, (15, 55, 95, 135, 175, -145, -105, -65, -25), 84, 42, 3.1, .95, 0, .7, .65, turn=14, jitter=.3)


@style("swept_left", 35)
def s_swept(H):                                      # all of it carried over to their left
    H.hairline(46, 8, -26)
    nape(H, .7, .5, True, False)
    row(H, (62, 86, 110, 134, 158), 60, -8, 3.0, 1.0, (0, 1), .9, 1.0, turn=10, jitter=.3)
    row(H, (-62, -86, -110, -134, -158), 52, 4, 2.9, .9, (1, 0), .6, .5, turn=16, jitter=.2)
    for a, a1, a2, e, w in ((-70, -10, 60, 26, 3.2), (-110, 175, 105, 26, 3.2), (-140, 178, 135, 18, 3.0), (-40, 20, 76, 34, 3.0)):
        H.lock([S(a, 62, .1), S(a1, 80, .9), S(a2, 56, 1.1), S(a2 + 6, e, 1.3)], w, 1.1, 0, 8, bulge=.45, base=.85)


@style("level", shards=0)
def s_bowl(H):                                       # a smooth dome cut level all around
    H.hairline(42, -4, -12)
    row(H, (60, 84, 108, 132, 156, 180, -156, -132, -108, -84, -60), 74, -6, 2.9, .7, (0, 1), .95, .75, base=.85, bulge=.62, tip=.55)
    crown(H, (-160, -120, -80, -40, 0, 40, 80, 120, 160), 46, 3.0)


@style("none", shards=0)
def s_buzz(H):                                       # shaved close, a hard hairline: only paint
    H.hairline(36, 6, -20)
    H.cap = None


@style("wisps", 41)
def s_topknot(H):                                    # pulled up into a wound knot on the crown
    H.hairline(52, 0, -26, 0)
    knot = V(0, -9.0, 1.6)
    pulled(H, knot)
    tie(H, knot + V(0, -.1, 0), UP, 1.15)
    bun(H, knot + V(0, -1.5, 0), 1.75, 8, (0, -1, 0))
    for a in (150, 185, 215):
        d = V(math.sin(math.radians(a)), -.15, -math.cos(math.radians(a)))
        H.lock([knot + V(0, -.5, 0), knot + d * 1.9 + V(0, -.9, 0), knot + d * 3.3 + V(0, .3, 0)], 1.5, .7, 1, 6, up=UP)


@style("frame", 35)
def s_duck(H):                                       # the back kicked up into sharp points
    H.hairline(46, 0, -26)
    nape(H, 1.0, .5, True, False)
    for a, e, n, w, lift, t in ((150, 14, 4.4, 3.2, 1.2, 1), (-150, 14, 4.4, 3.2, 1.2, 1), (180, 16, 5.0, 3.4, 1.6, 1), (128, 34, 4.6, 3.2, 2.0, 0),
                                (-128, 34, 4.6, 3.2, 2.0, 0), (164, 38, 5.8, 3.4, 2.8, 0), (-164, 40, 5.8, 3.4, 2.8, 0), (142, 58, 5.0, 3.2, 3.0, 0),
                                (-142, 58, 5.0, 3.2, 3.0, 0), (180, 60, 5.8, 3.4, 3.6, 0)):
        p = S(a, e, -.5)
        o = unit(p * V(1, 0, 1) + V(0, -.4, 0))
        H.lock([p, p + o * n * .5 + V(0, -.1 * lift, 0), p + o * n * .92 + V(0, -lift, 0)], w, 1.4, t, 7, base=1, bulge=.15, up=UP)
    for s in SIDES:
        for a, e, t in ((78, -6, 0), (104, -14, 1)):
            H.lock([S(s * a * .9, 78, .1), S(s * a, 40, .8), S(s * (a + 6), e, .8)], 3.0, 1.0, t, 7)
    crown(H)


@style("wisps", 43)
def s_bun(H):                                        # a wound bun at the back of the head
    H.hairline(52, 0, -28, 0)
    knot = V(0, -5.6, 5.0)
    pulled(H, knot, low=-14)
    bun(H, knot + V(0, 0, .9), 2.1, 9, (0, -.25, 1))
    tie(H, knot + V(0, 0, .35), (0, -.2, 1), 1.5)


@style("sidelocks", 56)
def s_hime(H):                                       # long and straight, cut level
    H.hairline(44, -20, -40)
    for i, a in enumerate((108, 132, 156, 180, 204, 228, 252)):
        p = S(a, -20, .4)
        H.lock([S(a, 60, .1), S(a, 20, .7), p, V(p[0] * .96, 3.5, max(p[2], 2.7)), V(p[0] * .9, 9.6 + (i % 2) * .7, max(p[2] * .8, 2.9))], 2.9, .8,
               i % 2, 11, bulge=.45, base=.8, tip=.22, up=(p[0] * .25, 0, 1), pivot=p, swing=.8)
    for s in SIDES:
        H.lock([S(s * 84, 72, .1), S(s * 88, 30, .7), S(s * 88, -20, .7), V(s * 5.0, 2.2, .9), V(s * 4.6, 5.6, 2.6)], 3.0, .9, 1, 10, bulge=.4, tip=.15)
    crown(H, (-160, -110, -60, -20, 20, 60, 110, 160), 48, 3.3)


@style("tossed", 47)
def s_ponytail(H):                                   # tied low at the back
    H.hairline(50, 0, -26, 0)
    knot = V(0, -4.2, 5.2)
    pulled(H, knot, low=-12, front=48)
    tie(H, knot + V(0, .1, .3), (0, .2, 1), .95)
    tail(H, knot, (0, .1, 1), 11.0, 2.5, 6, 1.0, .5)


@style("curtain", 61)
def s_long(H):                                       # long and loose, down to the waist
    H.hairline(46, -14, -40)
    back_hair(H, 10.6, w=3.2)
    for s in SIDES:
        H.lock([S(s * 80, 74, .1), S(s * 86, 34, .9), S(s * 86, -18, .9), V(s * 5.0, 2.0, .8), V(s * 4.9, 7.4, 2.4)], 3.0, 1.0, 1, 10, bulge=.42)
        H.lock([S(s * 60, 76, .1), S(s * 68, 34, 1.0), S(s * 68, -16, 1.0), V(s * 5.1, 1.8, -1.6), V(s * 4.9, 5.0, -2.2)], 2.7, 1.0, 0, 10, bulge=.42)
    row(H, (100, 128, 154, 180, -154, -128, -100), 80, 10, 3.0, .8, (0, 0, 1), .8, .9)
    crown(H, (-160, -110, -60, 60, 110, 160), 50, 3.3)


@style("swept_right", 53)
def s_high_ponytail(H):                              # tied high, falling in an arc to the shoulder blades
    H.hairline(50, 0, -26, 0)
    knot = V(0, -8.6, 3.8)
    pulled(H, knot, front=48)
    tie(H, knot + V(0, -.35, .35), (0, -.8, 1), 1.05)
    tail(H, knot + V(0, -.3, .3), (0, -1.0, 1.0), 14.5, 2.6, 7, 1.15, .32, steps=8, clear=4.0)


@style("wisps", 59)
def s_braid(H):                                      # one thick plait down the back
    H.hairline(50, 0, -26, 0)
    knot = V(0, -2.8, 5.1)
    pulled(H, knot, low=-14, front=48)
    braid(H, [knot, V(0, -.6, 5.5), V(0, 2.4, 4.6), V(0, 5.8, 3.8), V(0, 9.4, 3.7)], 2.7, 9)


@style("one_eye", 28)
def s_side_bangs(H):                                 # shoulder-short, one eye behind the fringe
    H.hairline(46, -6, -34)
    row(H, (100, 126, 152, 178, -156, -130, -104), 40, -52, 3.0, .9, (1, 0), .8, .8, jitter=.4)
    row(H, (82, 108, 136, 164, -168, -140, -112, -84), 76, -16, 3.0, 1.0, (0, 0, 1), .95, 1.0, jitter=.4)
    crown(H, (-160, -110, -60, 60, 110, 160))


@style("messy", 71)
def s_shoulder_messy(H):                             # layers down to the shoulders, the points kicking out
    H.hairline(46, -10, -38)
    for i, a in enumerate((78, 104, 130, 156, 182, -152, -126, -100, -76)):
        p = S(a, -26, .7)
        o = unit(p * V(1, 0, 1))
        H.lock([S(a, 52, .1), S(a, 12, .9), p, p + V(0, 2.6, 0) + o * .3, p + V(0, 3.6 + (i * 3 % 4) * .55, 0) + o * 1.7], 3.0, 1.1, (1, 0, 0)[i % 3], 10,
               bulge=.45, base=.8, pivot=p, swing=.6)
    row(H, (66, 94, 122, 150, 178, -150, -122, -94, -66), 78, 0, 3.1, 1.1, (0, 1, 0), 1.1, 1.4, jitter=.5)
    crown(H, (-150, -100, 100, 150))


@style("level", 73)
def s_twin_buns(H):                                  # two wound buns, high at the sides
    H.hairline(46, 0, -26, 0)
    for s in SIDES:
        knot = V(s * 3.6, -8.2, 1.6)
        pulled(H, knot, [s * a for a in (12, 36, 60, 84, 108, 130)], 2.6, nape_row=False)
        combed(H, knot, s)
        bun(H, knot + V(s * .9, -.9, .1), 1.85, 8, (s * .75, -.75, 0))
        tie(H, knot + V(s * .35, -.35, 0), (s, -1, 0), 1.25, kit.ACCENT_DARK)


@style("one_eye", 28)
def s_wild_mane(H):                                  # a wild mane to the waist
    H.hairline(46, -10, -40)
    rows = ((60, 3.4, 5.2, 3.0), (30, 4.6, 8.6, 3.4), (2, 5.0, 11.6, 3.6), (-24, 3.8, 14.0, 3.4))
    for r, (e, out, drop, w) in reversed(list(enumerate(rows))):
        for i, a in enumerate((100, 128, 154, 180, 206, 232, 260) if r % 2 else (114, 141, 167, 193, 219, 246)):
            p = S(a, e, -.2)
            o = unit(p * V(1, 0, 1))
            k = 1 + .16 * ((i * 7 + r * 3) % 3 - 1)
            H.lock([p, p + o * out * .55 + V(0, drop * .16, 0), p + o * out * .85 * k + V(0, drop * .55, .3), p + o * (out + .5) * k + V(0, drop * k, .5)],
                   w, 1.3, 1 if (r + i) % 3 == 0 else 0, 9, bulge=.4, base=.9, swing=.45)
    for s in SIDES:
        H.lock([S(s * 40, 76, .1), S(s * 76, 44, 1.3), S(s * 78, 4, 1.7), V(s * 6.6, 1.0, -1.0), V(s * 6.4, 5.0, -.6)], 3.2, 1.3, 1, 9, swing=.4)
        for a, e in ((60, 66), (110, 64), (150, 66)):
            p = S(s * a, e, -.5)
            o = unit(p - kit.CENTRE)
            H.lock([p, p + o * 1.5, p + o * 3.0 + V(0, .3, .6)], 3.2, 1.5, 0, 6, base=1, bulge=.15, up=(0, -1, -.4))


@style("none", 83)
def s_undercut(H):                                   # shaved sides, a long top thrown back
    H.hairline(46, 50, 44, 1, .1, shaved=(37, 4, -20))
    for i, (x, dx, n, w) in enumerate(((-3.2, -.7, 8.4, 2.8), (-1.6, -.3, 9.6, 3.0), (0, .3, 9.2, 3.2), (1.7, .5, 9.8, 3.0), (3.2, .7, 8.2, 2.8))):
        p = V(x, -7.7, -3.9)
        H.lock([p, p + V(dx * .2, -2.4, .3), p + V(dx * .5, -2.5, n * .45), p + V(dx * .9, -.9, n * .85), p + V(dx * 1.1, .8 + (i % 2) * .8, n)], w, 1.2, i % 2, 10,
               bulge=.4, base=.9, up=UP)
    for x, n in ((-3.4, 1.2), (-1.8, 2.4), (0, 1.8), (1.8, 2.6), (3.4, 1.4)):
        H.lock([V(x, -8.6, 1.4), V(x * 1.02, -8.8, 3.6), On(x, -6.4, 4.7, .5), On(x, -5.2 + n * .5, 4.7, .5) + V(0, 0, .3)], 2.6, .9, 1, 7, bulge=.35, base=.95)
    for s in SIDES:
        H.lock([V(s * 3.0, -7.9, -4.0), V(s * 4.5, -8.9, -3.2), V(s * 5.0, -8.2, -.6), V(s * 5.1, -6.8, 2.2), V(s * 4.8, -5.8, 4.2)], 2.4, .9, 0, 9, bulge=.4)


@style("none", 89)
def s_mohawk(H):                                     # shaved, with one tall ridge
    H.hairline(36, 4, -20)
    H.cap = None
    for i, (a, e, n) in enumerate(((0, 44, 3.6), (0, 58, 4.8), (0, 74, 5.8), (180, 86, 6.4), (180, 70, 6.2), (180, 54, 5.6), (180, 36, 5.0), (180, 16, 4.2),
                                   (180, -6, 3.4))):
        for x in SIDES:
            p = S(a, e, -.6) + V(x * .7, 0, 0)
            o = unit(S(a, e) - V(0, -4.6, -.4))
            H.lock([p, p + o * n * .5 + V(x * .15, 0, .1), p + o * n * (1 if (i + x) % 2 else .86) + V(x * .3, -.1, 1.1)], 2.9, 1.2, (i + (x > 0)) % 2, 6,
                   base=1, bulge=.15, up=(x, 0, 0))


@style("none", 97)
def s_slick_back(H):                                 # combed flat back, the ends kicking at the nape
    H.hairline(47, 10, -24, 1)
    for i, x in enumerate((-3.9, -2.4, -.8, .8, 2.4, 3.9)):
        H.lock([V(x, -7.4, -4.5), V(x * .98, -9.2, -3.2), V(x, -9.15, .8), V(x, -8.2, 4.3), On(x, -4.6, 4.7, .5), On(x, -2.6, 4.7, .9) + V(0, .1, .9)], 2.4, .75,
               1 if i % 3 == 1 else 0, 11, bulge=.4, base=.8)
    for s in SIDES:
        for i, (y, z, y1, z1) in enumerate(((-7.2, -3.8, -4.4, 4.0), (-5.9, -3.9, -3.0, 4.3), (-6.9, -.6, -3.6, 4.7), (-4.7, -3.4, -1.7, 4.2), (-5.4, .8, -2.2, 4.7))):
            H.lock([On(s * 4.7, y, z, .05), On(s * 4.7, y * .75 + y1 * .25 - .2, z * .6 + z1 * .4, .6), On(s * 4.7, y1 - .4, z1 - .8, .6), On(s * 3.6, y1 + .7, 5.2, .9)], 2.0, .8,
                   1 if i in (2, 3) else 0, 8, bulge=.35, base=.7)
    nape(H, .4, .8, False, False)


@style("none", 101, shards=0)
def s_curly(H):                                      # a head of loose curls
    H.hairline(43, -2, -30)
    n = 0
    for e, count, r in ((82, 5, 1.25), (58, 9, 1.35), (34, 12, 1.35), (10, 13, 1.3), (-16, 10, 1.2)):
        for i in range(count):
            a = 360 * (i + .5 * (n % 2)) / count + (H.rng.random() - .5) * 12
            off = abs((a + 180) % 360 - 180)
            if (e < 30 and off < 56) or (e < 0 and off < 78):
                continue
            curl(H, a, e + (H.rng.random() - .5) * 6, r, i % 3 == 1)
        n += 1
    for a, e in ((-44, 28), (-24, 33), (-5, 28), (16, 34), (35, 28), (55, 18), (-60, 16)):
        curl(H, a, e, 1.15, False)


def curl(H, a, e, r, dark, lift=.55, w=1.75, seg=9):
    """One curl: a lock that rolls up on itself."""
    c = S(a, e, lift)
    o = unit(c - kit.CENTRE)
    s = unit(np.cross(o, UP if abs(o[1]) < .9 else V(0, 0, 1)))
    d = np.cross(s, o)
    turn = 1 if H.rng.random() < .5 else -1
    start = H.rng.random() * 6.28
    pts = []
    for k in range(6):
        q = start + turn * k * 1.15
        k_ = r * (1.0 - k * .13)
        pts.append(c + (s * math.cos(q) + d * math.sin(q)) * k_ + o * (.15 + k * .17))
    H.lock(pts, w, w * .43, 1 if dark else 0, seg, .35, .25, base=.7, split=False, up=o)


@style("level", 103)
def s_twin_tails(H):                                 # two long tails, tied at the sides
    H.hairline(46, 0, -26, 0)
    for s in SIDES:
        knot = V(s * 4.6, -6.6, 2.4)
        pulled(H, knot, [s * a for a in (10, 34, 58, 82, 108)], 2.6, nape_row=False)
        combed(H, knot, s)
        tie(H, knot + V(s * .45, 0, .1), (s, -.1, .2), .95, kit.ACCENT_DARK)
        tail(H, knot + V(s * .3, 0, .1), (s, -.35, .25), 12.5, 2.3, 5, .9, .42, steps=7, clear=2.4)


@style("short", 105)
def s_flame_spikes(H):                               # standing straight up, like a fire
    H.hairline(46, 12, -24)
    nape(H, .4, .4, False, True)
    for e, n, length, w in ((14, 9, 4.0, 3.0), (40, 9, 6.0, 3.3), (64, 7, 7.6, 3.5), (84, 3, 8.6, 3.6)):
        for i in range(n):
            a = 360 * (i + .5) / n + (e == 40) * 12
            off = abs((a + 180) % 360 - 180)
            if e < 30 and off < 60:
                continue
            p = S(a, e, -.7)
            o = unit(V(p[0] * .13, -1, (p[2] + .6) * .13))
            k = .86 + .28 * H.rng.random()
            H.lock([p, p + o * length * .4 * k + unit(p * V(1, 0, 1)) * .7, p + o * length * k + V(p[0] * .02, 0, .7)], w, 1.5, 1 if e < 20 else i % 3 == 1, 7, base=1,
                   bulge=.18, up=p * V(1, 0, 1) + V(0, 0, -.01))


@style("tossed", 49)
def s_windswept(H):                                  # everything thrown up and to one side
    H.hairline(46, 14, -24)
    nape(H, .4, .4, True, True)
    for a, e, n, w, t in ((-92, 34, 2.8, 3.0, 1), (92, 34, 4.0, 3.2, 0), (128, 34, 4.2, 3.4, 1), (-128, 34, 3.2, 3.2, 0), (165, 36, 4.0, 3.4, 1),
                          (-165, 36, 3.6, 3.4, 0)):
        p = S(a, e, -.4)
        o = unit(p - kit.CENTRE)
        H.lock([p, p + o * n * .5 + V(.2, -.4, 0), p + o * n + V(.8, -1.4, 0)], w, 1.3, t, 6, base=1, bulge=.1)
    for x, z, dx, dy, dz, w in ((-3.4, -2.8, 1.0, -3.6, -1.0, 2.8), (-1.6, -3.4, 2.2, -4.6, -1.2, 3.0), (.6, -3.4, 3.4, -4.4, -1.0, 3.0),
                                (2.8, -3.0, 4.2, -3.2, -.6, 2.8), (-3.6, 0, .4, -4.2, .4, 3.0), (-1.4, -.6, 2.0, -5.8, .2, 3.4), (1.2, -.4, 3.6, -5.6, .2, 3.4),
                                (3.4, 0, 4.4, -3.6, .6, 3.0), (-3.0, 2.8, .2, -4.0, 2.0, 3.0), (-.4, 2.6, 2.0, -5.2, 2.0, 3.4), (2.4, 2.8, 3.6, -4.2, 2.0, 3.2)):
        p = V(x, -8.0, z)
        H.lock([p, p + V(dx * .35, dy * .55, dz * .4), p + V(dx, dy, dz)], w, 1.6, 0, 7, base=1, bulge=.15, up=(-.7, -.2, -.7))


@style("heavy", 107)
def s_wolf_cut(H):                                   # choppy and full on top, thin ragged points down the neck
    H.hairline(46, -4, -36)
    for i, a in enumerate((92, 116, 140, 164, 188, -148, -124, -98)):
        p = S(a, -30, .5)
        o = unit(p * V(1, 0, 1))
        H.lock([S(a, 24, .1), S(a, -6, .8), p, p + V(0, 3.2 + (i * 5 % 4) * .8, 0) + o * .6], 2.3, .8, 1 if i % 2 else 0, 9, bulge=.35, base=.8, pivot=p, swing=.6)
    row(H, (64, 90, 116, 142, 168, -166, -140, -114, -90, -64), 62, 4, 3.1, 1.2, (0, 1), 1.2, 1.6, jitter=.5, bulge=.35)
    for a, e, n, side in ((-60, 66, 3.2, -.7), (60, 66, 3.2, .7), (120, 64, 3.4, .7), (-120, 62, 3.4, -.7), (180, 70, 3.6, 0), (0, 80, 3.2, .4)):
        spike(H, a, e, n, 3.2, .2, side, .5, 1.4, sink=-.4, bulge=.2)


@style("short", 109)
def s_mullet(H):                                     # short in front and at the sides, long behind
    H.hairline(46, 12, -34)
    for i, a in enumerate((118, 138, 158, 178, -162, -142, -122)):
        p = S(a, -30, .5)
        o = unit(p * V(1, 0, 1))
        H.lock([S(a, 30, .1), S(a, 0, .7), p, p + V(0, 3.4, 0) + o * .2, p + V(0, 5.4 + (i * 2 % 3) * .7, 0) + o * .9], 2.6, .9, i % 2, 10, bulge=.42, base=.85, pivot=p,
               swing=.75)
    row(H, (68, 92, -68, -92), 56, 10, 2.8, .85, (0, 1), .55, .5, turn=6)
    row(H, (25, 62, 98, 134, 170, -152, -116, -80, -42), 82, 34, 3.1, 1.1, (0, 0, 1), .9, 1.1, jitter=.4)


@style("parted", 113)
def s_parted(H):                                     # a neat parting, short behind
    H.hairline(48, 8, -22)
    for x, j in zip((-4.0, -2.0, 0, 2.0, 4.0), (0, .4, .2, .5, .1)):
        H.lock([On(x, -5.4, 4.7), On(x, -3.4, 4.7, .3), On(x, -1.9 + j, 4.7, .15)], 2.7, .7, 1, 5, bulge=.45, base=.9)
    row(H, (70, 94, 118, 144, 168, -70, -94, -118, -144, -168), 66, 8, 2.9, .85, (0, 1), .7, .5, turn=4)
    for a, a2 in ((20, 60), (50, 90), (95, 120), (140, 150), (-40, -72), (-80, -104), (-125, -136), (-165, -168)):
        H.lock([S(-14 if abs(a) < 90 else a, 84, .1), S(a, 70, .8), S(a2, 40, .8)], 3.1, .9, 0, 6, bulge=.45)


@style("none", 127)
def s_side_shave(H):                                 # shaved on their right, the rest falling to the left
    H.hairline(46, 10, -24)
    H.scalp["line"] = H.line(38, 4, -24)
    H.cap["line"] = [50 if 180 < a else v for a, v in zip(range(0, 360, 15), H.cap["line"])]
    for i, (a, e, w) in enumerate(((30, -6, 2.8), (52, -26, 3.0), (76, -34, 3.0), (100, -34, 3.0), (126, -30, 3.0), (150, -22, 2.8))):
        H.lock([S(a - 56, 62, .1), S(a - 22, 72, 1.0), S(a, 36, 1.3), S(a + 2, 4, 1.2), S(a, e, 1.1)], w, 1.1, 1 if i % 3 == 1 else 0, 10, bulge=.45, base=.85, swing=.35)
    for a, a2, e in ((-38, 16, 36), (-20, 34, 24), (-60, 60, 48), (-120, 110, 44), (-150, 140, 36)):
        H.lock([S(a, 60, .05), S((a + a2) / 2 if abs(a) < 90 else 180, 82, 1.1), S(a2, 58, 1.5), S(a2 + 5, e, 1.6)], 3.0, 1.1, 0, 8, bulge=.42, base=.85)


@style("none", 131)
def s_faux_hawk(H):                                  # short sides, the middle brushed up to a point
    H.hairline(46, 40, 30, 1, .0, shaved=(37, 6, -22))
    row(H, (62, 84, 106, 128, 150, 172, -62, -84, -106, -128, -150, -172), 58, 16, 2.7, .7, (1, 0), .45, .25, split=False)
    for i, (x, z, n, back) in enumerate(((-1.8, -4.0, 3.2, .2), (0, -4.2, 4.0, .2), (1.8, -4.0, 3.2, .2), (-1.7, -2.2, 3.8, .8), (.2, -2.0, 4.6, .9), (1.9, -2.2, 3.7, .8),
                                         (-1.6, .2, 3.6, 1.2), (.3, .4, 4.2, 1.4), (1.8, .2, 3.5, 1.2), (-1.3, 2.6, 3.2, 1.8), (1.4, 2.6, 3.2, 1.8))):
        p = V(x, -7.8, z)
        H.lock([p, p + V(-x * .15, -n * .55, back * .2), p + V(-x * .42, -n, back)], 2.7, 1.3, 1 if i % 4 == 3 else 0, 6, base=1, bulge=.18, up=(x * .5, -.1, -.8))
    for x, y, n in ((-1.4, -7.2, 3.4), (1.4, -7.2, 3.4), (0, -5.6, 3.0)):
        p = On(x, y, 4.7, -.4)
        H.lock([p, p + V(0, -.2, n * .5), p + V(0, .4, n)], 2.8, 1.2, 1, 6, base=1, bulge=.15, up=UP)


@style("curtain", 137)
def s_twin_braids(H):                                # two plaits brought forward over the shoulders
    H.hairline(48, -8, -30, 0)
    for s in SIDES:
        knot = V(s * 4.9, -1.6, 1.0)
        pulled(H, knot, [s * a for a in (34, 58, 82, 108)], 2.8, nape_row=False)
        combed(H, knot, s, -36, 82, 8, 2.3)
        braid(H, [knot, V(s * 5.3, .4, -.8), V(s * 4.4, 2.6, -3.0), V(s * 4.0, 6.0, -3.2), V(s * 3.8, 9.0, -3.1)], 2.0, 8, .8)


@style("swept_right", 139)
def s_side_braid(H):                                 # one loose plait over their left shoulder
    H.hairline(48, -6, -32, 0)
    knot = V(4.7, -1.4, 1.8)
    pulled(H, knot, (0, 24, 48, 72, 98, 126), 2.9, nape_row=False)
    across(H, knot)
    braid(H, [knot, V(5.4, .4, .4), V(4.6, 2.8, -2.7), V(4.1, 6.4, -3.3), V(3.7, 10.0, -3.2)], 2.6, 9, .8)


def across(H, knot):
    """Hair carried around the back of the head from their right to a knot at their left."""
    for i, (a, e, e1) in enumerate(((-60, 30, 58), (-74, 8, 34), (-88, -6, 14), (-104, -14, -4), (-128, -22, -16), (-160, -32, -26), (-46, 56, 78))):
        H.lock([S(a, e, .05), S((a - 180) / 2 - 6, (e + e1) / 2, .7), S(178, e1, .8), S(146, (e1 - 6) * .7, .7), knot], 2.7, .85, i % 2, 10, .42, .25, base=.7)


@style("curtain", 149)
def s_curtain(H):                                    # parted in the middle, to the jaw
    H.hairline(48, -10, -32)
    for i, x in enumerate((-4.2, -2.1, 0, 2.1, 4.2)):
        H.lock([On(x * .5, -8.6, 2.2, .1), On(x, -7.4, 4.7, .8), On(x, -3.8, 4.7, .9), On(x, -1.0 + (i % 2) * .5, 4.7, .35)], 3.0, .95, i % 2, 8, bulge=.5, base=.8)
    for s in SIDES:
        for a, e, t in ((70, -32, 0), (94, -30, 1), (118, -28, 0)):
            H.lock([S(s * (a - 30), 80, .1), S(s * a, 48, 1.0), S(s * a, 0, 1.2), S(s * (a - 4), e, .7)], 3.0, 1.0, t, 9, bulge=.48, base=.8)
    crown(H, (-150, -100, -50, 50, 100, 150), 52)


@style("parted", 151)
def s_side_ponytail(H):                              # gathered over their left ear
    H.hairline(48, -4, -30, 0)
    knot = V(4.9, -5.2, 2.2)
    pulled(H, knot, (0, 24, 48, 74, 104, 132), 2.9, nape_row=False)
    across(H, knot)
    tie(H, knot + V(.4, 0, .1), (1, .05, .1), 1.0, kit.ACCENT_DARK)
    tail(H, knot + V(.2, 0, .1), (1, -.15, .1), 10.5, 2.5, 6, 1.0, .5, clear=1.6)


@style("wisps", 49)
def s_spiky_tail(H):                                 # pulled back tight into a tail that bursts open
    H.hairline(52, 0, -26, 0)
    knot = V(0, -8.9, 3.2)
    for a, w in ((0, 2.8), (24, 2.8), (-24, 2.8), (46, 2.6), (-46, 2.6), (70, 2.8), (-70, 2.8), (95, 3.0), (-95, 3.0), (120, 3), (-120, 3)):
        e0 = 50 if abs(a) < 30 else 40 if abs(a) < 60 else 6 if abs(a) < 80 else -8
        H.lock([S(a, e0, .05), S(a * 1.12, 66 if abs(a) < 60 else 44, .35), knot], w, .55, 1 if abs(a) in (24, 70, 120) else 0, 7, base=.8, bulge=.4, tip=.35)
    for a in (145, 180, 215):
        H.lock([S(a, -30, .1), S(a, 16, .4), V(0, -8.7, 3.6)], 3.0, .6, 1 if a == 180 else 0, 7, base=.8, tip=.4)
    c = V(0, -9.2, 3.7)
    tie(H, c + V(0, .15, -.1), (0, -.7, 1), .95)
    for i in range(9):
        a = i / 9 * 2 * math.pi
        d = V(math.sin(a), -math.cos(a) * .8 - .55, .75)
        H.lock([c, c + d * 2.0, c + d * 3.7 + V(0, .7, .8)], 2.3, 1.0, 1 if i % 3 == 1 else 0, 6, base=.6, bulge=.45, up=(d[0], d[1], -.8), swing=.35, pivot=c)
    H.lock([c, c + V(0, -1.4, 2.2), c + V(0, -1.2, 4.6)], 2.4, 1.2, 0, 6, base=.6, bulge=.45, up=UP, swing=.35, pivot=c)


@style("curtain", 157)
def s_half_up(H):                                    # long, with the top half tied back
    H.hairline(48, -14, -40)
    back_hair(H, 9.6, w=3.2)
    for s in SIDES:
        H.lock([S(s * 84, 40, .1), S(s * 86, 6, .7), S(s * 86, -26, .7), V(s * 4.9, 2.0, .8), V(s * 4.7, 6.4, 2.4)], 2.9, .9, 1, 9, bulge=.42)
    knot = V(0, -7.0, 5.0)
    pulled(H, knot, (0, 24, -24, 46, -46, 72, -72, 100, -100), 2.8, 26, nape_row=False)
    tie(H, knot + V(0, 0, .2), (0, 0, 1), .9, kit.ACCENT_DARK)
    tail(H, knot, (0, -.3, 1), 8.0, 2.2, 5, .8, .6, clear=4.6)


@style("none", 163, shards=0)
def s_puff(H):                                       # a big round cloud of curls
    H.hairline(42, -2, -28, 1, 1.0)
    for ring, (e, n, r) in enumerate(((84, 4, 1.7), (60, 9, 1.75), (36, 12, 1.75), (12, 12, 1.7), (-14, 9, 1.55))):
        for i in range(n):
            a = 360 * (i + .5 * (ring % 2)) / n + (H.rng.random() - .5) * 8
            off = abs((a + 180) % 360 - 180)
            if (e < 32 and off < 52) or (e < 0 and off < 72):
                continue
            curl(H, a, e, r, (i + ring) % 3 == 1, 1.9 - .5 * (e < 0), 2.2, 8)
    for a in (-42, -14, 14, 42):
        curl(H, a, 40, 1.45, False, 1.0, 1.9, 8)


@style("none", 167, shards=0)
def s_locs(H):                                       # thick ropes to the shoulders
    H.hairline(46, 0, -34)
    for e0, e1, angles, y in ((40, -20, (76, 96, 116, 136, 156, 176, -164, -144, -124, -104, -84), 3.2), (74, 20, (62, 88, 114, 140, 166, -168, -142, -116, -90, -64), 1.6)):
        for i, a in enumerate(angles):
            loc(H, [S(a, e0, .1), S(a, (e0 + e1) / 2, .95), S(a, e1 - 10, 1.05), drop(S(a, -26, .8), y + (i * 3 % 4) * .5)], i % 2)
    for a, a2, e in ((-14, -44, -18), (12, 42, -26), (-6, -24, 12), (8, 20, 8)):
        loc(H, [S(a * .5, 82, .1), S(a, 56, 1.2), S((a + a2) / 2, 26, 1.2), S(a2, e, 1.0)], 0)


def loc(H, pts, dark, swing=.55, pivot=None, w=1.35):
    """One loc: a rope of even width with a blunt end, bound here and there."""
    H.lock(pts, w, w * .62, 1 if dark else 0, 9, .5, .8, base=.95, split=False, swing=swing, pivot=pivot)


def drop(p, y):
    return V(p[0], y, max(p[2], 2.7) if p[2] > 1.2 else p[2])


@style("none", 173, shards=0)
def s_locs_tied(H):                                  # the same ropes gathered behind
    H.hairline(48, 0, -30, 0)
    knot = V(0, -6.2, 5.2)
    for i, a in enumerate((0, 16, -16, 34, -34, 54, -54, 76, -76, 100, -100, 126, -126, 152, -152, 180)):
        e0 = 48 if abs(a) < 45 else 26 if abs(a) < 60 else 0 if abs(a) < 110 else -24
        m = unit(unit(S(a, e0) - kit.CENTRE) * .8 + unit(knot - kit.CENTRE) * .9)
        loc(H, [S(a, e0, .1), kit._on_cap(m, .45), knot], i % 3 == 1, .1, w=1.7)
    tie(H, knot + V(0, .1, .4), (0, .1, 1), 1.25, kit.CLOTH_DARK)
    for i in range(11):
        a = i / 11 * 2 * math.pi
        d = V(math.cos(a) * .8, math.sin(a) * .5 - .1, 1)
        line = fall(knot + V(0, 0, .3), d, 8.6 + (i * 3 % 4) * .8, .55, clear=2.9)
        loc(H, line[::2], i % 2, .95, knot)


@style("strands", 179)
def s_ronin(H):                                      # loose at the front, tied once low on the back
    H.hairline(47, -10, -36)
    knot = V(0, .9, 3.7)
    for i, a in enumerate((78, 101, 124, 147, 170, -168, -146, -123, -100, -78)):
        x = S(a, 0)[0]
        H.lock([S(a, 72, .1), S(a, 34, .6 + (i * 3 % 4) * .12), S(a * .99, -10, .45), S(a, -36, .2) + V(-x * .12, 0, .2), knot + V(x * .1, 0, 0)], 2.8, .95, (1, 0, 0)[i % 3], 10,
               bulge=.4, base=.8, tip=.25)
    row(H, (92, 134, 176, -142, -100), 60, -14, 2.4, .9, 0, .95, 1.0, jitter=.6)
    crown(H, (-160, -110, -60, -20, 20, 60, 110, 160), 46, 3.2)
    tie(H, knot + V(0, .2, .1), (0, 1, .1), .95)
    tail(H, knot, (0, 1, .25), 9.0, 2.3, 5, .8, .3)
    for s, y in ((-1, .6), (1, 1.4)):
        H.lock([S(s * 88, 20, .4), S(s * 88, -20, .9), V(s * 5.3, y + 1.4, .6)], 1.9, .7, 1, 7)


@style("tossed", 181)
def s_rat_tail(H):                                   # short all over, one thin tail left to grow
    s_short(H)
    H.hairline(46, 14, -24)
    p = V(.6, -1.4, 4.6)
    tie(H, p + V(0, .5, .3), (0, 1, .3), .55)
    tail(H, p, (0, .8, .5), 9.0, 1.5, 3, .35, .4)


@style("spikes", 191)
def s_spiky_long(H):                                 # a spiked crown and a heavy spiked fall to the waist
    H.hairline(45, -4, -38)
    for r, (e, out, down, w) in reversed(list(enumerate(((36, 3.2, 6.4, 3.4), (8, 3.2, 10.0, 3.6), (-20, 2.4, 13.2, 3.4))))):
        for i, a in enumerate((104, 130, 156, 182, -152, -126, -102) if r % 2 else (116, 142, 168, -166, -140, -114)):
            p = S(a, e, -.2)
            o = unit(p * V(1, 0, 1))
            k = 1 + .15 * ((i * 7 + r * 3) % 3 - 1)
            H.lock([p, p + o * out * .7 + V(0, down * .14, 0), p + o * out + V(0, down * .5 * k, 0), p + o * (out * .8 + .4) + V(0, down * k, .5)], w, 1.4,
                   1 if (i + r) % 3 == 0 else 0, 9, bulge=.4, base=.9, swing=.45)
    for a, e, n, w in ((80, 30, 3.8, 3.2), (-80, 30, 3.8, 3.2), (60, 58, 4.4, 3.4), (-60, 58, 4.4, 3.4), (120, 56, 5.0, 3.6), (-120, 56, 5.0, 3.6), (165, 60, 5.6, 3.6),
                       (-165, 62, 5.4, 3.6), (25, 76, 4.8, 3.4), (-25, 74, 4.8, 3.4)):
        spike(H, a, e, n, w, -.9, np.sign(a) * .4, .7, sink=-.7)
    for s in SIDES:
        H.lock([S(s * 70, 50, .1), S(s * 78, 10, 1.3), S(s * 76, -30, 1.2), V(s * 5.4, 2.4, -.8)], 2.8, 1.1, 1, 9)


@style("curtain", 193)
def s_wave(H):                                       # long, in slow waves
    H.hairline(47, -14, -40)
    back_hair(H, 11.0, w=3.1, wave=.75, tones=(0, 1, 0))
    for s in SIDES:
        H.lock([S(s * 78, 76, .1), S(s * 86, 36, 1.2), S(s * 84, 0, .7), S(s * 86, -34, 1.3), V(s * 4.5, 2.6, .6), V(s * 5.5, 5.4, 1.2), V(s * 4.6, 8.4, 2.4)], 3.0, 1.0, 1, 12,
               bulge=.45)
        H.lock([S(s * 52, 78, .1), S(s * 66, 40, 1.4), S(s * 66, 6, .8), S(s * 68, -28, 1.4), V(s * 4.4, 1.8, -2.6), V(s * 5.2, 4.4, -2.9), V(s * 4.4, 7.0, -3.1)], 2.6, .95, 0, 12,
               bulge=.45)
    row(H, (100, 128, 154, 180, -154, -128, -100), 80, 8, 3.0, .9, (0, 0, 1), 1.1, .7)
    crown(H, (-160, -110, -60, 60, 110, 160), 50, 3.3)


@style("spikes", 197, shards=.35)
def s_porcupine(H):                                  # short sharp points all over, like quills
    H.hairline(45, 2, -26)
    for ring, (e, n, length) in enumerate(((-22, 9, 2.4), (-4, 13, 3.0), (16, 14, 3.4), (38, 13, 3.6), (60, 9, 3.9), (82, 4, 4.2))):
        for i in range(n):
            a = 360 * (i + .5 * (ring % 2)) / n + (H.rng.random() - .5) * 9
            off = abs((a + 180) % 360 - 180)
            if (e < 42 and off < 58) or (e < 0 and off < 78):
                continue
            spike(H, a, e + (H.rng.random() - .5) * 8, length * (.85 + .3 * H.rng.random()), 3.0, -.3 if e > 0 else .5, 0, .35, 1.3, 1 if (i + ring) % 3 == 1 else 0, 5, sink=-.5)


@style("parted", 35)
def s_bob(H):                                        # chin length, parted, the tips flicked out
    H.hairline(48, -16, -34)
    for i, x in enumerate((-4.2, -2.1, 0, 2.1, 4.2)):
        H.lock([On(x * .5, -8.6, 2.2, .1), On(x, -7.4, 4.7, .8), On(x, -3.6, 4.7, .95), On(x, -.4, 4.7, .5), On(x, .2, 4.7, .9) + V(x * .06, .5 + (i % 2) * .4, .5)], 3.0, 1.0,
               i % 2, 9, bulge=.5, base=.8, swing=.3)
    for s in SIDES:
        for z, t in ((2.7, 0), (.6, 1)):
            H.lock([On(s * 2.4, -8.6, z, .1), On(s * 4.7, -7.4, z, .8), On(s * 4.7, -3.6, z, .95), On(s * 4.7, -.6, z, .6),
                    On(s * 4.7, .2, z, .6) + V(s * .8, .6 + (z > 1) * .4, .2)], 3.0, 1.0, t, 9, bulge=.5, base=.8, swing=.3)
        H.lock([On(s * 3.4, -8.6, -1.4, .1), On(s * 4.7, -7.2, -1.6, .75), On(s * 4.7, -3.6, -1.6, .85), On(s * 4.7, -.8, -1.7, .6), On(s * 4.7, .2, -1.8, .6) + V(s * .7, .8, 0)],
               3.0, 1.0, 1, 9, bulge=.5, base=.8, swing=.3)
    for a in (-150, -95, 95, 150):
        H.lock([S(a * .3, 88, .1), S(a, 74, .5), S(a, 50, .8)], 3.4, .8, 0, 6, tip=.4)


# ---- the calm styles (owner, 2026-12-29: "i dont want them that spiky and extending that long up"): they lie on the head, their ends are
# soft, nothing stands up. shards=0 keeps the thin points out, a low ridge keeps them flat.

def between(angles):
    """The directions between a row's locks: a second, darker row there closes its gaps, so that the ends read as one edge."""
    return [(a + b) / 2 for a, b in zip(angles, angles[1:])]


def laid(H, angles, end, part=0.0, w=3.3, t=.55, lift=.55, out=.4, tip=.42, tones=(0,), drift=0.0, seg=8, uneven=1.6, under=True):
    """Hair laid down over the head from a parting on top (at x = part) to el `end`, side by side."""
    if under:
        laid(H, between(angles), end + 1.5, part, w * .92, t * .8, lift * .6, out * .5, tip, (1,), drift, seg, uneven * .5, False)
    for i, a in enumerate(angles):
        p = S(a, 0)
        e = end + ((i * 5) % 3 - 1) * uneven
        H.lock([On(part + (p[0] - part) * .12, -9.2, max(-2.6, min(3.4, p[2] * .72)), .05), S(a - drift, 54, lift), S(a, (46 + e) / 2, lift), S(a + drift, e, out)],
               w, t, tones[i % len(tones)], seg, .5, tip, base=.85, split=False)


def hang(H, angles, y, part=0.0, w=3.3, t=.55, lift=.6, inward=.92, tip=.42, tones=(0,), wave=0.0, uneven=.3, seg=10, z=2.7, out=0.0, under=True):
    """Hair that hangs from the parting past the ears, down to the height y (0 = the shoulders)."""
    if under:
        hang(H, between(angles), y - .35, part, w * .92, t * .8, lift * .55, inward, tip, (1,), -wave, uneven * .5, seg, z - .25, out, False)
    for i, a in enumerate(angles):
        p = S(a, -14, lift)
        end = y + ((i * 5) % 3 - 1) * uneven
        back = abs((a + 180) % 360 - 180) > 100
        low = max(p[2], z) if back else p[2]                    # behind the shoulders it has to clear the back
        pts = [On(part + (p[0] - part) * .12, -9.2, max(-2.6, min(3.4, p[2] * .72)), .05), S(a, 50, lift)] + ([] if wave else [S(a, 18, lift)]) + [p]
        steps = (1 if end < 1 else 2 if end < 5 else 3) + (1 if wave else 0)
        for k in range(1, steps + 1):
            f = k / steps
            side = wave * (1 if (k + i) % 2 else -1)
            pts.append(V(p[0] * (1 + (inward - 1) * f) + side, p[1] + (end - p[1]) * f, p[2] + (low * (1 if back else inward) - p[2]) * min(1, f * 1.4) + out * f))
        H.lock(pts, w, t, tones[i % len(tones)], min(14, seg + steps), .5, tip, base=.85, split=False, pivot=S(a, -10, .3))


ROUND = (62, 84, 106, 128, 150, 172, 194, 216, 238, 260, 280, 298)      # every direction but the face


def low_nape(H, y=-2.0, w=2.7):
    """The short hair at the back of the neck, under the rest."""
    for i, x in enumerate((-3.9, -2.0, 0, 2.0, 3.9)):
        H.lock([On(x, -5.6, 4.7), On(x, -3.6, 4.7, .3), On(x, y + (i % 2) * .4, 4.7, .12)], w, .5, 1, 5, bulge=.5, tip=.3, base=.9, split=False)


@style("side_soft", 163, shards=0)
def s_side_part(H):                                  # short, parted, laid flat
    H.hairline(46, 10, -22)
    low_nape(H, -1.8)
    laid(H, ROUND, 0, -1.6)


@style("brushed", 167, shards=0)
def s_close_crop(H):                                 # very short all over, following the head
    H.hairline(42, 8, -20)
    laid(H, ROUND, 12, 0, 3.0, .4, .3, .2, .45, uneven=1)
    laid(H, ROUND, -7, 0, 2.9, .3, .12, .1, .45, (1,), uneven=.6, under=False)


@style("soft", 173, shards=0)
def s_plain_short(H):                                # short and straight, falling where it wants
    H.hairline(44, 6, -26)
    low_nape(H, -1.4)
    laid(H, ROUND, -2, 0, lift=.65, out=.45)


@style("side_soft", 179, shards=0)
def s_taper(H):                                      # flat on top, short at the sides
    H.hairline(46, 34, 24, 1, .0, shaved=(38, 4, -22))
    laid(H, ROUND, 10, -1.6, 3.0, .3, .15, .05, .5, (1,), uneven=.6, under=False)
    laid(H, (52, 76, 100, 124, 150, 178, 206, 232, 256, 280, 304), 27, -1.6, 3.1, .5, .45, .2, .3, uneven=3.5)


@style("open", 181, shards=0)
def s_medium(H):                                     # straight, parted in the middle, to the jaw
    H.hairline(46, -10, -34)
    hang(H, (60, 82, 106, 131, 156, 180, 204, 229, 254, 278, 300), -.5, inward=.97)


@style("soft", 191, shards=0)
def s_round_bob(H):                                  # a rounded bob, its ends turned in under the jaw
    H.hairline(44, -12, -36)
    hang(H, (62, 85, 109, 133, 157, 180, 203, 227, 251, 275, 298), .5, t=.7, lift=.95, inward=.82, tip=.55, uneven=.1)


@style("open", 193, shards=0)
def s_tucked(H):                                     # to the shoulders, tucked behind the ears
    H.hairline(47, 4, -36)
    for s in SIDES:
        for i, (y, y1) in enumerate(((-7.6, -4.6), (-6.6, -3.6), (-8.4, -5.6))):
            H.lock([On(s * 2.2, -9, -3.2 + i * .9, .05), On(s * 4.7, y, -2.6 + i * .6, .5), On(s * 4.7, (y + y1) / 2 + .3, .8, .55), On(s * 4.7, y1 + .8, 3.4, .6),
                    V(s * 4.2, .4, 4.6)], 2.4, .55, i % 2, 9, .5, .25, base=.85, split=False)
    hang(H, (112, 134, 157, 180, 203, 226, 248), 2.4, inward=.95)


@style("side_soft", 197, shards=0)
def s_plain_long(H):                                 # long and smooth, down the back
    H.hairline(46, -12, -40)
    hang(H, (104, 126, 148, 170, 192, 214, 236, 256), 8.6, -1.4, inward=.86, uneven=.45)
    for a in ((64, 86), (274, 296)):
        hang(H, a, 1.8, -1.4, 3.0, inward=.95)


@style("open", 199, shards=0)
def s_soft_waves(H):                                 # loose waves to below the shoulders
    H.hairline(46, -12, -38)
    hang(H, (100, 122, 144, 168, 192, 216, 238, 260), 5.4, 0, 3.4, .7, .75, .95, .3, wave=.42, uneven=.5, seg=14)
    for a in ((62, 84), (276, 298)):
        hang(H, a, 2.6, 0, 3.1, .65, .8, 1.0, .3, wave=.36, seg=13)


def combed_to(H, knot, part=0.0, w=2.7, t=.5):
    """All of the hair combed flat from its parting to a knot low at the back."""
    for s in SIDES:
        for i, (a, e, a1, e1) in enumerate(((40, 52, 74, 44), (56, 34, 88, 22), (66, 14, 100, 4), (72, -6, 108, -14), (30, 70, 80, 64))):
            H.lock([S(s * a, e, .05), S(s * a1, (e + e1) / 2 + 4, .5), S(s * (a1 + 34), e1, .6), S(s * 160, -14 + e1 * .35, .55), knot + V(s * .3, 0, -.2)], w, t, i % 2, 9, .45, .3,
                   base=.8, split=False)
        H.lock([On(part + s * .8, -9.2, -1.4, .05), On(part * .5 + s * 1.6, -9, 2.6, .5), On(s * 1.5, -6.4, 4.7, .6), knot + V(s * .2, -.2, -.1)], 2.9, t, 0, 9, .45, .3, base=.8, split=False)
        H.lock([On(s * 3.4, -1.7, 4.7, .02), On(s * 1.8, -2.4, 4.7, .3), knot + V(s * .2, .3, -.3)], 2.2, .45, 1, 5, .4, .3, base=.85, split=False)


@style("side_soft", 211, shards=0)
def s_low_tail(H):                                   # combed smooth, a short tail at the neck
    H.hairline(48, 2, -26, 0)
    knot = V(0, -2.6, 5.0)
    combed_to(H, knot, -1.2)
    tie(H, knot + V(0, .15, .3), (0, .45, 1), .8)
    for i, x in enumerate((-1.1, 1.1, 0, -.55, .55)):
        H.lock([knot + V(x * .3, 0, .1), knot + V(x * .9, 1.4, 1.2), knot + V(x * 1.1, 4.0, 1.0), knot + V(x * .8, 7.0 + (i % 3) * .35, .4)], 2.3, .7, i % 2, 9, .4, .2, up=(x * .4, 0, 1),
               base=.6, split=False, pivot=knot, swing=.8)


@style("open", 223, shards=0)
def s_low_bun(H):                                    # combed smooth into a small bun at the neck
    H.hairline(48, 2, -26, 0)
    knot = V(0, -2.7, 5.0)
    combed_to(H, knot)
    bun(H, knot + V(0, 0, 1.0), 1.55, 8, (0, .15, 1))
    tie(H, knot + V(0, 0, .15), (0, .1, 1), 1.05)


@style("soft", 227, shards=0)
def s_low_tails(H):                                  # two short tails resting on the shoulders
    H.hairline(48, 0, -28, 0)
    for s in SIDES:
        knot = V(s * 3.7, -1.3, 3.9)
        for i, (a, e, a1, e1) in enumerate(((44, 58, 84, 48), (60, 36, 94, 24), (68, 14, 102, 2), (74, -8, 108, -14))):
            H.lock([S(s * a, e, .05), S(s * a1, (e + e1) / 2 + 3, .55), S(s * 122, e1 * .5 - 8, .6), knot + V(0, -.2, -.1)], 2.8, .5, i % 2, 8, .45, .3, base=.8, split=False)
        for i, (x, y) in enumerate(((.2, -8.9), (.3, -7.2), (.3, -5.2))):
            H.lock([On(s * x, y, 4.0 + i * .3, .05), On(s * 2.4, y + 1.0, 4.7, .55), knot + V(-s * .2, -.2, 0)], 2.8, .5, (i + 1) % 2, 7, .45, .3, base=.85, split=False)
        tie(H, knot + V(s * .1, .25, .15), (s * .3, 1, .5), .75)
        for i, x in enumerate((-.7, .7, 0)):
            H.lock([knot + V(x * .3, .2, .1), knot + V(x * .7 + s * .4, 1.8, .5), knot + V(x * .8 + s * .3, 3.6, .3), knot + V(x * .5 + s * .2, 5.0 + i * .3, .2)], 1.9, .7, i % 2, 8, .4, .2,
                   up=(s * .8, 0, .6), base=.6, split=False, pivot=knot, swing=.7)


# ---- more for the creator (2027-01-01): eight calm ones, then the lively ones

@style("soft", 233, shards=0)
def s_two_block(H):                                  # long on top, falling over sides cut short
    H.hairline(45, 20, 4, 1, .0, shaved=(38, 2, -24))
    laid(H, ROUND, -4, 0, 2.9, .28, .12, .04, .5, (1,), uneven=.6, under=False)
    laid(H, ROUND, 18, 0, 3.4, .65, .85, .68, .35, uneven=2.5)


@style("veil", 239, shards=0)
def s_fluffy(H):                                     # soft and airy, a little of it everywhere
    H.hairline(44, 4, -28)
    low_nape(H, -1.0)
    laid(H, ROUND, -6, .4, 2.9, .68, .82, .68, .18, (0, 1, 0), 7, 8, 3)
    laid(H, (40, 75, 110, 145, 180, 215, 250, 285, 320), 34, .4, 2.8, .68, 1.0, .88, .15, (0,), -9, 7, 3, False)


@style("strands", 241, shards=0)
def s_bound_long(H):                                 # long and straight, tied once near its end
    H.hairline(46, -12, -40)
    hang(H, (104, 130, 156, 180, 204, 230, 256), 5.4, 0, 3.3, lift=.52, inward=.72, uneven=.1)
    for a in ((66, 88), (272, 294)):
        hang(H, a, 1.6, 0, 2.7, lift=.52, inward=.97)
    tie(H, V(0, 6.0, 3.1), (0, 1, 0), 1.45, kit.CLOTH)
    for i, x in enumerate((-1.3, 1.3, 0, -.6, .7)):
        H.lock([V(x * .6, 5.6, 3.2), V(x * 1.0, 7.4, 3.5), V(x * .9, 9.6 + (i % 3) * .5, 3.3)], 2.3, .7, i % 2, 6, .4, .15, up=(x * .4, 0, 1), base=.7, split=False, pivot=V(0, 5.4, 3), swing=.8)


@style("open", 251, shards=0)
def s_half_knot(H):                                  # long, the top half wound into a knot: a scholar with a sword
    H.hairline(48, -12, -40)
    hang(H, (100, 124, 150, 180, 210, 236, 260), 8.4, 0, 3.3, inward=.84, uneven=.5)
    knot = V(0, -9.0, 2.4)
    for s in SIDES:
        for i, (a, e) in enumerate(((16, 50), (38, 46), (62, 34), (86, 24), (112, 20), (140, 18))):
            H.lock([S(s * a, e, .05), S(s * (a + 8), (e + 78) / 2, .6), knot], 2.7, .5, i % 2, 7, .45, .3, base=.8, split=False)
    tie(H, knot + V(0, .1, 0), UP, 1.0, kit.ACCENT_DARK)
    bun(H, knot + V(0, -1.0, 0), 1.45, 8, (0, -1, 0))
    H.lock([knot + V(-3.0, -1.5, .2), knot + V(0, -1.1, .2), knot + V(3.0, -1.7, .2)], .6, .5, 0, 3, .5, .8, base=.8, split=False, solid=kit.GOLD if hasattr(kit, "GOLD") else 8)


@style("veil", 257, shards=0)
def s_slant_bob(H):                                  # short on their right, to the jaw on their left
    H.hairline(45, -8, -30)
    for i, a in enumerate((62, 84, 106, 128, 150, 172, 194, 216, 238, 260, 280, 298)):
        left = math.sin(math.radians(a))
        hang(H, (a,), -1.6 + 2.9 * left, -1.2, 3.3, .65, .85, .9, .45, (i % 2,), uneven=0, under=False)
    laid(H, ROUND, -16, -1.2, 3.0, .4, .35, .3, .4, (1,), under=False)


@style("side_soft", 263, shards=0)
def s_looped_braids(H):                              # two plaits taken up again behind the ears
    H.hairline(48, 0, -28, 0)
    for s in SIDES:
        knot = V(s * 3.9, -1.7, 3.7)
        for i, (a, e, a1, e1) in enumerate(((40, 58, 78, 48), (56, 36, 88, 26), (66, 14, 96, 6), (72, -8, 102, -10))):
            H.lock([S(s * a, e, .05), S(s * a1, (e + e1) / 2 + 3, .55), S(s * 122, e1 * .5 - 8, .6), knot + V(0, -.2, -.1)], 2.8, .5, i % 2, 8, .45, .3, base=.8, split=False)
        for i, (x, y) in enumerate(((.2, -8.9), (.3, -7.0), (.3, -5.0), (.3, -3.0))):
            H.lock([On(s * x, y, 3.6 + i * .3, .05), On(s * 2.4, y + .8, 4.7, .55), knot + V(-s * .2, -.2, 0)], 2.8, .5, (i + 1) % 2, 7, .45, .3, base=.85, split=False)
        braid(H, [knot, V(s * 4.6, .6, 4.3), V(s * 5.2, 1.7, 3.4), V(s * 5.6, .2, 2.2), V(s * 5.2, -3.6, 1.6)], 1.7, 9, .3, .5, .9, None)
        tie(H, V(s * 5.2, -3.3, 1.7), (0, 1, 0), 1.1, kit.ACCENT_DARK)


@style("none", 269, shards=0)
def s_cornrows(H):                                   # plaited flat to the head, the ends short at the neck
    H.hairline(44, 6, -28, 1)
    for i, x in enumerate((-3.4, -1.7, 0, 1.7, 3.4)):
        line = [V(x, -7.2, -4.45), V(x, -8.3, -2.6), V(x, -8.35, 1.6), V(x * .97, -7.2, 4.6), V(x * .9, -3.6, 5.0), V(x * .85, -.6, 5.1), V(x * .85, 1.6 + (i % 2) * .7, 4.5)]
        braid(H, line, 2.2, 6, .15, .7, .8, None if i % 2 else kit.ACCENT_DARK)
    for s in SIDES:
        line = [V(s * 4.45, -6.2, -3.4), V(s * 4.75, -5.6, -.6), V(s * 4.75, -4.2, 2.6), V(s * 4.3, -2.2, 4.6), V(s * 3.9, .8, 4.6)]
        braid(H, line, 2.3, 3, .15, .7, .8, None)


@style("soft", 271, shards=0)
def s_cowlick(H):                                    # a plain cut, and one strand that never lies down
    s_plain_short(H)
    H.hairline(44, 6, -26)
    H.lock([S(-20, 82, -.2), V(-.6, -10.6, -.2), V(.6, -12.0, -1.0), V(2.2, -11.9, -2.0), V(3.1, -10.9, -2.7)], 1.15, .5, 0, 10, .35, 0, base=.8, up=(0, -1, -.3), split=False)
    H.lock([S(150, 80, -.2), V(.4, -10.0, 2.4), V(.0, -10.4, 3.6)], .9, .4, 1, 6, .35, 0, base=.8, up=(0, -1, .3), split=False)


@style("short", 277, shards=0)
def s_swept_up(H):                                   # thick and soft, pushed up off the forehead and falling back
    H.hairline(46, 22, 6, 1, .0, shaved=(38, 2, -24))
    laid(H, ROUND, 2, 0, 2.9, .3, .14, .05, .45, (1,), uneven=.6, under=False)
    for r, (z, e, n) in enumerate(((-3.6, 44, 4.6), (-1.0, 66, 5.0), (1.8, 92, 4.4))):
        for i, x in enumerate((-3.4, -1.7, 0, 1.7, 3.4) if r != 1 else (-4.0, -2.4, -.8, .8, 2.4, 4.0)):
            p = V(x * .95, -7.6, z)
            k = 1 - abs(x) * .07 + (i % 2) * .12
            H.lock([p, p + V(x * .10, -n * .55 * k, -.2), p + V(x * .22 + .3, -n * .95 * k, 1.0), p + V(x * .30 + .6, -n * 1.0 * k, 2.6)], 2.9, 1.2, (i + r) % 2, 8, base=.95, bulge=.3,
                   up=(x * .1, -.5, -1), split=False)
    for a, e in ((70, 30), (94, 24), (120, 22), (150, 22), (180, 22), (210, 22), (240, 22), (266, 24), (290, 30)):
        H.lock([S(a, 66, .3), S(a, 48, 1.3), S(a, e, 1.0)], 3.2, .9, (a // 10) % 2, 6, base=.9, bulge=.45, tip=.1, split=False)


@style("between", 281)
def s_samurai_tail(H):                               # tied high, the tail bursting open in points
    H.hairline(50, 0, -26, 0)
    knot = V(0, -8.9, 3.0)
    pulled(H, knot, front=48)
    tie(H, knot + V(0, -.4, .3), (0, -1, .7), 1.1, kit.CLOTH_DARK)
    for i in range(9):
        a = i / 9 * 2 * math.pi
        d = V(math.cos(a) * 1.0, -1.05 + .75 * math.sin(a), 1.0)
        n = 5.8 + (i * 4 % 3) * .9
        o = unit(d)
        p = knot + V(0, -.5, .4)
        H.lock([p, p + o * n * .5, p + o * n + V(0, 1.4 + .6 * (i % 2), .5)], 2.5, 1.0, i % 2, 7, base=.55, bulge=.4, up=(d[0], -.4, -.6), swing=.5, pivot=knot)


@style("none", 283, shards=0)
def s_pompadour(H):                                  # a great roll over the forehead, the sides combed back
    H.hairline(46, 10, -24, 1)
    for i, x in enumerate((-3.3, -2.0, -.7, .7, 2.0, 3.3)):
        k = 1 - abs(x) / 9
        H.lock([V(x, -7.3, -4.3), V(x * 1.08, -8.4 - .8 * k, -6.3 * k - .6), V(x * 1.12, -11.2 * k - .6, -6.6 * k), V(x * 1.05, -12.3 * k, -3.6), V(x, -10.6, .4), V(x, -8.9, 3.0)], 2.1, .9,
               i % 2, 12, bulge=.4, base=.85, tip=.3, split=False)
    for s in SIDES:
        for i, (y, z, y1, z1) in enumerate(((-7.4, -3.9, -5.8, 4.2), (-6.3, -3.9, -4.4, 4.5), (-5.2, -3.6, -3.0, 4.6), (-4.1, -2.0, -1.9, 4.5))):
            H.lock([On(s * 4.7, y, z, .05), On(s * 4.7, (y + y1) / 2 - .3, .2, .6), On(s * 4.7, y1, z1 - .7, .6), On(s * 1.6, y1 + .5, 4.9, .6)], 2.1, .7, i % 2, 9, .4, .25, base=.8, split=False)
    for s in SIDES:  # the ends of the roll, wound shut
        for k, r in enumerate((1.5, .8)):
            c = V(s * (3.5 + .25 * k), -9.0, -4.5)
            H.lock([c + V(0, math.sin(q) * r, math.cos(q) * r * 1.15) for q in (0, 1.5, 3.0, 4.6, 6.2)], 1.9 - .5 * k, .5, k, 9, .4, .5, base=.8, split=False, up=(s, 0, 0))
        H.lock([V(s * 3.9, -7.6, -3.9), V(s * 4.2, -9.4, -3.4), V(s * 4.0, -9.3, .2), V(s * 3.8, -8.3, 3.0)], 3.2, .8, 1, 8, .45, .3, base=.9, split=False, up=(s, -.3, 0))
    for x in (-2.8, -.9, .9, 2.8):
        H.lock([V(x, -9.0, 1.6), On(x, -7.0, 4.7, .7), On(x * .9, -4.0, 4.7, .55), On(x * .5, -1.4, 4.7, .5)], 2.5, .7, 0 if abs(x) > 1 else 1, 8, .45, .25, base=.9, split=False)


@style("curtain", 293, shards=0)
def s_four_tails(H):                                 # four short thick tails, two high and two low
    H.hairline(48, 0, -26, 0)

    def burst(knot, out, n):
        o = unit(out)
        u = unit(np.cross(o, V(0, 0, 1)))
        v = np.cross(o, u)
        tie(H, knot + o * .3, out, .95, kit.ACCENT_DARK)
        for i in range(6):
            a = i / 6 * 2 * math.pi
            d = unit(o + (u * math.cos(a) + v * math.sin(a)) * .62)
            k = n * (1 + .16 * (i % 3))
            H.lock([knot + o * .2, knot + d * k * .55 + o * .3, knot + d * k + V(0, .8, 0)], 2.6, 1.1, i % 2, 6, base=.5, bulge=.42, up=tuple(d - o * .3), split=False, swing=.4, pivot=knot)
    for s in SIDES:
        high, low = V(s * 4.3, -7.0, 2.2), V(s * 3.4, -2.2, 4.6)
        pulled(H, high, [s * a for a in (10, 32, 54, 76, 98)], 2.6, low=14, nape_row=False)
        combed(H, high, s, 18, 74, 4)
        for i, (a, e) in enumerate(((92, -10), (112, -14), (134, -18), (176, 8), (172, -8), (160, -24))):
            H.lock([S(s * a, e, .05), unit(unit(S(s * a, e) - kit.CENTRE) + unit(low - kit.CENTRE)) * 5.6 + kit.CENTRE, low], 2.7, .6, i % 2, 7, .45, .3, base=.8, split=False)
        burst(high, (s, -.7, .55), 4.0)
        burst(low, (s * .9, .55, .9), 3.5)


@style("spikes", 307, shards=0)
def s_star_spikes(H):                                # great thick points, like a star somebody put on
    H.hairline(45, 2, -28)
    nape(H, .4, .9, True, False)
    for a, e, n, w, lean in ((88, 30, 5.2, 4.8, .2), (-88, 30, 5.2, 4.8, .2), (72, 64, 5.4, 4.8, -.9), (-72, 64, 5.4, 4.8, -.9), (180, 84, 5.2, 5.0, -.8),
                             (118, 4, 4.4, 4.2, 1.2), (-118, 4, 4.4, 4.2, 1.2), (150, 36, 4.8, 4.6, .3), (-150, 36, 4.8, 4.6, .3), (180, 10, 4.2, 4.2, 1.2)):
        spike(H, a, e, n, w, lean, 0, .4, 2.2, sink=-.9, bulge=.15, tone=0)
    for a, e in ((110, 52), (-110, 52), (0, 66), (165, 62), (-165, 62)):
        spike(H, a, e, 2.6, 3.6, -.3, 0, .4, 1.6, sink=-.7, tone=1)


@style("curtain", 311)
def s_feathered(H):                                  # brushed out from the face in big soft layers
    H.hairline(46, -8, -36)
    for r, (e, y, flick) in enumerate(((-20, 3.0, 1.5), (4, .4, 1.9), (28, -2.6, 1.8))):
        for i, a in enumerate((72, 98, 124, 150, 180, 210, 236, 262, 288) if r % 2 == 0 else (84, 110, 137, 165, 195, 223, 250, 276)):
            p = S(a, e, .9)
            o = unit(p * V(1, 0, 1))
            H.lock([S(a, 78, .1), S(a, (e + 78) / 2, 1.0 + .15 * r), p + o * .2, V(p[0], (p[1] + y) / 2, max(p[2], 2.2) if p[2] > 1 else p[2]) + o * .3,
                    V(p[0], y, max(p[2], 2.6) if p[2] > 1 else p[2]) + o * flick], 3.2, .9, (i + r) % 2, 10, bulge=.5, base=.8, tip=.12, pivot=p, swing=.5)
    crown(H, (-150, -100, -50, 50, 100, 150), 50, 3.3)


@style("level", 313, shards=0)
def s_ringlets(H):                                   # two long drills beside the face: somebody's mother is very rich
    H.hairline(47, 0, -28)
    low_nape(H, -1.6)
    laid(H, ROUND, 0, 0, lift=.6)
    for s in SIDES:
        knot = V(s * 4.7, -4.7, -3.0)
        tie(H, knot + V(0, -.1, 0), (0, 1, 0), .95, kit.ACCENT_DARK)
        for g, n in ((0, 1.0), (math.pi, .96)):
            for k in range(5):  # a spiral in pieces, so it turns tightly
                pts = []
                for j in range(4):
                    f = (k + j / 3) / 5
                    q = g + f * 4.6 * math.pi
                    r = 1.35 * (1 - .62 * f)
                    pts.append(knot + V(s * (.4 - .9 * f) + math.cos(q) * r, .2 + f * 9.6 * n, math.sin(q) * r - .2 - .8 * f))
                H.lock(pts, 2.0 * (1 - .45 * k / 5), .55, (k + (g > 0)) % 2, 6, .5, .9 if k < 4 else 0, base=.95, split=False, centre=knot + V(0, 5, -.5), swing=.6, pivot=knot)


# Retired styles: (the style, the fringe) they are drawn with now. They still load; the creator no longer lists them.
ALIASES = {
    "drill_spikes": ("spiky_long", "short"), "crown_spikes": ("porcupine", "messy"), "bedhead": ("messy", "tossed"), "messy_layers": ("shoulder_messy", "swept_right"),
    "shaggy": ("wolf_cut", "messy"), "crop": ("short", "short"), "tall_mohawk": ("mohawk", "none"), "shaved_knot": ("undercut", "none"), "mushroom": ("bowl", "slant"),
    "veil_bangs": ("side_bangs", "heavy"), "drill_tails": ("twin_tails", "sidelocks"), "high_twin_tails": ("twin_tails", "curtain"), "bun_tails": ("twin_buns", "sidelocks"),
    "horn_buns": ("twin_buns", "curtain"), "spiky_fringe": ("short", "spikes"), "crescent": ("swept", "slant"), "swept_long": ("long", "swept_left"),
}


# ---------------------------------------------------------------------------
# Writing it all
# ---------------------------------------------------------------------------

def build(sid):
    """A style's data, its own fringe included."""
    fn, fringe, seed, shards = STYLES[sid]
    H = Hair(sid, seed, shards)
    H.front = True
    H.shards = .9 if shards else 0
    FRINGES[fringe](H)
    H.front, H.shards = False, shards
    fn(H)
    data = H.json()
    data["fringe"] = fringe
    return data


def build_fringe(fid):
    H = Hair(fid, 5 + 3 * len(fid))
    H.front = True
    FRINGES[fid](H)
    data = H.json()
    del data["cap"], data["scalp"]
    return data


HEAD = ((-4, -8, -4, 4, 0, 4), (.84, .67, .52))
BODY = [((-4, 0, -2, 4, 12, 2), (.26, .27, .32)), ((-8, 0, -2, -4, 12, 2), (.24, .25, .30)), ((4, 0, -2, 8, 12, 2), (.24, .25, .30))]
SHEET_COLOURS = ("ecb93e", "3a3746", "b8232a", "6d6480", "43332c", "b9bec9", "5a3a24", "2b3a6e")


def sheet(ids, path, cell=230, cols=2):
    """A contact sheet: each style from three sides."""
    views = ((28, 6), (90, 4), (205, 6))
    per = cols
    rows = -(-len(ids) // per)
    out = Image.new("RGB", (cell * 3 * per, cell * rows), (104, 99, 94))
    for i, sid in enumerate(ids):
        c = SHEET_COLOURS[i % len(SHEET_COLOURS)]
        tones = np.concatenate([kit.ramp([int(c[k:k + 2], 16) / 255 for k in (0, 2, 4)]), np.array(FIXED) / 255])
        data = build(sid)
        faces = kit.scalp_faces(data) + kit.quads(data)
        for j, (yaw, pitch) in enumerate(views):
            a = kit.draw(faces, tones, cell, cell / 25, V(0, -2.6, 0), yaw, pitch, 2, [HEAD] + BODY)
            im = Image.fromarray((np.clip(a, 0, 1) * 255).astype(np.uint8), "RGBA")
            out.paste(im, ((i % per * 3 + j) * cell, i // per * cell), im)
        ImageDraw.Draw(out).text((i % per * 3 * cell + 5, i // per * cell + 4), "%s (%d)" % (sid, len(faces)), fill=(255, 255, 255))
    out.save(path)


# what is tied into hair, tones 6..15 (client/HairTextures has the same table): accent, gold, steel, cloth, black
FIXED = [(178, 42, 40), (112, 20, 28), (232, 184, 84), (150, 100, 34), (196, 204, 214), (104, 112, 126), (226, 214, 190), (150, 134, 110), (52, 50, 60), (26, 24, 30)]


ICON, ICON_COLS = 48, 8


def option_order():
    """The hair ids in PlayerLook.Slot.HAIR's order: the creator's buttons are found by number."""
    with open(os.path.join(ROOT, "src/main/java/com/noirm/creator/PlayerLook.java")) as f:
        text = f.read()
    body = text[text.index('HAIR("hair",') + 12:]
    body = "\n".join(line.split("//")[0] for line in body[:body.index("HAIR_LENGTH(")].split("\n"))
    return [part.strip().strip('"') for part in body.strip().rstrip("),").split(",")]


def icons(pictures, path):
    """The creator's buttons: hair in light grey (the screen tints it) on a dark head, 48 px each, eight in a row."""
    tones = np.concatenate([kit.ramp((.92, .92, .92)), np.array(FIXED) / 255])
    out = Image.new("RGBA", (ICON * ICON_COLS, ICON * -(-len(pictures) // ICON_COLS)))
    head = [((-4, -8, -4, 4, 0, 4), (.34, .32, .31))]
    for i, (data, yaw, scale, y) in enumerate(pictures):
        faces = kit.scalp_faces(data) + kit.quads(data) if data else []
        a = kit.draw(faces, tones, ICON, ICON / scale, V(0, y, 0), yaw, 8, 4, head)
        out.paste(Image.fromarray((np.clip(a, 0, 1) * 255).astype(np.uint8), "RGBA"), (i % ICON_COLS * ICON, i // ICON_COLS * ICON))
    out.save(path, optimize=True)


def write(path, data):
    path = os.path.join(ASSETS, path)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(data, f, separators=(",", ":"))
        f.write("\n")


def main():
    ap = argparse.ArgumentParser()
    ap.add_argument("--sheet")
    ap.add_argument("ids", nargs="*")
    a = ap.parse_args()
    if a.sheet:
        sheet(a.ids or list(STYLES), a.sheet)
        return
    order = option_order()
    known = set(STYLES) | set(ALIASES) | {"none"}
    assert set(order) == known, "PlayerLook's hair list and the styles differ: %s" % sorted(set(order) ^ known)
    for old in glob.glob(os.path.join(ASSETS, "hair/styles/*.json")) + glob.glob(os.path.join(ASSETS, "hair/fringes/*.json")):
        os.remove(old)
    img, cells = kit.atlas()
    os.makedirs(os.path.join(ASSETS, "textures/entity/hair"), exist_ok=True)
    Image.fromarray(img, "RGBA").save(os.path.join(ASSETS, "textures/entity/hair/locks.png"), optimize=True)
    write("hair/atlas.json", {"w": kit.ATLAS_W, "h": kit.ATLAS_H, "ridge": kit.RIDGE, "cells": [c[:4] for c in cells]})
    built = {sid: build(sid) for sid in STYLES}
    fringes = {fid: build_fringe(fid) for fid in FRINGES}
    for sid, data in built.items():
        write("hair/styles/%s.json" % sid, data)
    for fid, data in fringes.items():
        write("hair/fringes/%s.json" % fid, data)
    for aid, (sid, fid) in ALIASES.items():
        write("hair/styles/%s.json" % aid, {"id": aid, "style": sid, "fringe": fid})
        built[aid] = {**built[sid], "locks": [x for x in built[sid]["locks"] if not x.get("front")] + fringes[fid]["locks"]}
    icons([(built.get(o), 205 if "braid" in o or "tail" in o or "bun" in o and "twin" not in o else 28, 21, -4.4) for o in order],
          os.path.join(ASSETS, "textures/gui/hair_styles.png"))
    icons([(None, 12, 13, -5.2)] + [({"cap": None, "scalp": None, **d}, 12, 13, -5.2) for d in fringes.values()],
          os.path.join(ASSETS, "textures/gui/hair_fringes.png"))
    print("%d styles, %d aliases, %d fringes, %d locks, %d paint cells" % (
        len(STYLES), len(ALIASES), len(FRINGES), sum(len(d["locks"]) for s, d in built.items() if s in STYLES), len(cells)))


if __name__ == "__main__":
    main()
