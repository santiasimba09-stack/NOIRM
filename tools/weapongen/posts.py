#!/usr/bin/env python3
"""What stands in a training yard (docs/WAVE_TRAINING.md): python3 tools/weapongen/posts.py [names...]

Posts to harden the hands on, the wooden man with his arms, a puppet that turns, a log that swings, a target and a running flag: one OBJ each in
models/item/3d/post_*.obj, made with the kit of lifts.py. 16 units are a metre, y runs DOWN and 0 is the ground; the front is -z.
"""
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_3d as g  # noqa: E402
from lifts import CUTWOOD, GRANITE, IRON, PAPER, ROPE, WOOD, lying, rings, rock, wood  # noqa: E402

STRAW = ("#f0dc9c", "#d8bb6c", "#b8954a", "#836530", "#4a3718")
SACK = ("#d9c8a4", "#bca67c", "#96825a", "#675739", "#33291a")
CLOTH = ("#6d7f63", "#51644b", "#3c4d39", "#293628", "#141b14")
RED = ("#d8584a", "#b23a30", "#8a2822", "#5e1916", "#2c0b0a")
BLUE = ("#6b86a8", "#47617f", "#33485f", "#223141", "#10171f")
POSTS = {}


def post(name, **more):
    def add(fn):
        w = g.Weapon("post_" + name, grow=1.0, **more)
        w.build = fn
        POSTS[name] = w
        return w
    return add


def hoop(w, sec, y, thick, tone=None, paint=None, tilt=0.0):
    """Something round a post at height y, `sec(out)` its outline that far out: a band or a turn of rope, `thick` high."""
    h, n = thick / 2, len(sec(0))
    lean = [tilt * np.sin(i * 2 * np.pi / n) for i in range(n)]
    rows = [(y - h, sec(-.12)), (y - h * .55, sec(h * .8)), (y + h * .55, sec(h * .8)), (y + h, sec(-.12))]
    k = len(w.quads)
    w.loft(rows, [paint or tone or ROPE[1]])
    del w.quads[-2 * n:]                                                     # no lids
    if tilt:
        w.quads[k:] = [(b, a, [(x, yy + tilt * z / 3, z) for x, yy, z in pts], uv) for b, a, pts, uv in w.quads[k:]]


def oval(rx, rz, cx=0.0, cz=0.0, n=12):
    return lambda out: [(cx + (rx + out) * np.cos(t), cz + (rz + out) * np.sin(t)) for t in np.linspace(0, 2 * np.pi, n + 1)[:-1] + np.pi / n]


def twist(q):
    """Rope lying across: the strands slant over it."""
    p = q["raw"]
    p.fill(ROPE[1])
    p.rect(0, p.h * .7, p.w, p.h * .3, ROPE[2])
    for x in np.arange(-1, p.w + 1, .5):
        p.stroke([(x, p.h), (x + .5, 0)], .14, .14, ROPE[3], .16)
        p.stroke([(x + .2, p.h * .6), (x + .55, 0)], .1, .08, ROPE[0], .12)


def stain(q):
    p = q["raw"]
    for x in (.1, .5, .8):
        p.rect(p.w * x, 0, p.w * .22, p.h, "#7c4336")
    p.rect(p.w * .3, p.h * .3, p.w * .3, p.h * .4, "#94563f")


def rope(q):
    p = q["raw"]
    p.fill(ROPE[1])
    for i in np.arange(-2, p.h + 2, .55):
        p.stroke([(0, i), (p.w, i + .7)], .16, .16, ROPE[3], .16)
        p.stroke([(0, i + .22), (p.w, i + .92)], .1, .1, ROPE[0], .12)


def wound(w, y0, y1, r, step=.8, thick=.98, dark=None, cx=0.0, cz=0.0, seed=1):
    """Rope wound round and round; `dark` (a height) is where fists land: worn and stained there."""
    rng = np.random.default_rng(seed)
    y = y0
    while y < y1:
        near = dark is not None and abs(y - dark) < 2.2
        hoop(w, oval(r + rng.uniform(-.03, .05), r, cx, cz), y, thick, paint=lambda q, near=near and rng.random() < .7: (twist(q), stain(q) if near else None), tilt=rng.uniform(-.12, .12))
        y += step
    w.tube("w", [(cx + r * .6, y1 - .8, cz - r * .95), (cx + r * .75, y1 + .8, cz - r * 1.2), (cx + r * .62, y1 + 2.0, cz - r * 1.16)], .3, tone=ROPE[1], n=5, seg=4)


def trunk(w, y0, y1, r, m, seed, cut=CUTWOOD, bark=False, n=12, cx=0.0, cz=0.0, bump=.02):
    """Standing wood: each side its own planks of grain, the cut top seen from above."""
    rng = np.random.default_rng(seed)
    a = np.linspace(0, 2 * np.pi, n + 1)[:-1] + np.pi / n
    k = 1 + rng.uniform(-bump, bump, n)
    pts = [(cx + r * b * np.cos(t), cz + r * b * np.sin(t)) for t, b in zip(a, k)]
    w.loft([(y0, pts), (y1, pts)], [wood(m, seed + i, bark) for i in range(n)])
    at = w.patch(2 * r, 2 * r, rings(cut))
    for i in range(n):
        p, q = pts[i], pts[(i + 1) % n]
        uv = [(at[0] + at[2] * (.5 + (x - cx) / (2 * r) * .96), at[1] + at[3] * (.5 + (z - cz) / (2 * r) * .96)) for x, z in ((cx, cz), (cx, cz), q, p)]
        w.quad("w", [(cx, y0 - .02, cz), (cx, y0 - .02, cz), (q[0], y0 - .02, q[1]), (p[0], y0 - .02, p[1])], uv)


def earth(w, r, seed=3):
    """Stones wedged round the foot."""
    rng = np.random.default_rng(seed)
    for i in range(9):
        t = i * 2 * np.pi / 9 + rng.uniform(-.2, .2)
        s = rng.uniform(1.1, 2.0)
        w.box("w", (r * np.cos(t), -s * .35, r * np.sin(t)), (s * 1.3, s * .9, s), paint=None, tone=GRANITE[int(rng.integers(1, 4))], rigid=True)


@post("wood")
def _(w):
    """A round post driven into the ground, rope where the fists go."""
    trunk(w, -29, 0, 3.0, WOOD, 11, bark=True)
    wound(w, -22.5, -14.5, 3.1, dark=-19)
    wound(w, -6.5, -4.2, 3.1, seed=2)
    earth(w, 3.6)


@post("stone")
def _(w):
    """An old pillar with its corners knocked off and a thin pad of straw."""
    def sec(r, c=.72):
        return [(r, -r * c), (r, r * c), (r * c, r), (-r * c, r), (-r, r * c), (-r, -r * c), (-r * c, -r), (r * c, -r)]
    rows = [(-28.3, sec(.06)), (-28.0, sec(2.5)), (-27.0, sec(3.1)), (-15.0, sec(3.2)), (-3.0, sec(3.3)), (-2.6, sec(4.3)), (0, sec(4.5))]
    w.loft(rows, [rock(GRANITE, 100 + i, i in (5, 6, 7), 9) for i in range(8)])
    for y in (-22.6, -16.6):
        hoop(w, lambda out: sec(3.2 + out), y, .9, paint=twist)

    def straw(q):
        p = q["raw"]
        rng = np.random.default_rng(6)
        p.fill(STRAW[2])
        for _ in range(int(p.w * 16)):
            x = rng.uniform(0, p.w)
            p.stroke([(x, rng.uniform(-1, 2)), (x + rng.uniform(-.2, .2), p.h)], .1, .06, STRAW[int(rng.integers(0, 5))], .1)
        for _ in range(9):
            p.rect(p.w * .5 + rng.uniform(-1.2, 1.2), p.h * .5 + rng.uniform(-1.4, 1.4), rng.uniform(.3, 1.1), rng.uniform(.3, .9), "#6d3226")
    w.box("w", (0, -19.6, -3.4), (4.6, 6.6, .9), paint=straw, rigid=True)


@post("iron")
def _(w):
    """An iron column out of a foundry: bands, rivets, and dents where somebody kept at it."""
    def plate(i):
        def paint(q):
            r = q["raw"]
            rng = np.random.default_rng(200 + i)
            r.fill(IRON[1])
            r.rect(0, 0, r.w * .3, r.h, IRON[2])
            r.rect(r.w * .62, 0, r.w * .14, r.h, IRON[0])
            for y in (.9, r.h * .33, r.h * .66, r.h - 1.2):
                r.rect(0, y, r.w, .9, IRON[3])
                r.rect(0, y, r.w, .14, IRON[0])
                r.rect(r.w * .4, y + .3, .36, .36, "#b4bbc6")
                r.rect(r.w * .4, y + .56, .36, .12, IRON[4])
            for _ in range(8):
                r.rect(rng.uniform(0, r.w), rng.uniform(0, r.h), rng.uniform(.1, .5), rng.uniform(.1, .3), ("#7a4a2c", "#5b3420", IRON[4])[int(rng.integers(0, 3))])
            if i in (7, 8, 9, 10):
                for _ in range(4):
                    x, y = rng.uniform(.1, .7) * r.w, rng.uniform(.26, .46) * r.h
                    r.rect(x, y, .8, .6, IRON[4])
                    r.rect(x + .08, y + .42, .7, .2, IRON[0])
        return paint
    a = np.linspace(0, 2 * np.pi, 13)[:-1]
    sec = lambda r: [(r * np.cos(t), r * np.sin(t)) for t in a]
    w.loft([(-28.6, sec(.06)), (-28.4, sec(2.4)), (-27.6, sec(3.0)), (-2.4, sec(3.0)), (-1.6, sec(4.4)), (0, sec(4.6))], [plate(i) for i in range(12)])


@post("man")
def _(w):
    """The wooden man of old kung fu films: a trunk on a cross of beams, three arms and a leg, all worn shiny."""
    trunk(w, -28.5, -1.4, 3.3, CUTWOOD, 31, cut=CUTWOOD)
    for x, z in ((1, 0), (0, 1)):
        w.box("w", (0, -.9, 0), (17 if x else 2.6, 1.8, 17 if z else 2.6), paint=wood(WOOD, 44 + x, False), rigid=True)
    for y in (-26.2, -9.5):
        hoop(w, oval(3.3, 3.3), y, 1.1, tone=IRON[1])
    dark = ("#c2925c", "#99693b", "#724b28", "#4a2f18", "#21140a")
    # two arms side by side, spread a little, and the third below them
    for (x0, y0, z0), (x1, y1, z1), r in (((-1.3, -22.8, -2.4), (-3.4, -23.0, -11.4), .82), ((1.3, -21.3, -2.4), (3.4, -21.5, -11.4), .82), ((0, -16.2, -2.4), (0, -16.3, -11.0), .82)):
        w.tube("w", [(x0, y0, z0), ((x0 + x1) / 2, (y0 + y1) / 2, (z0 + z1) / 2), (x1, y1, z1)], r, paint=wood(dark, 60 + int(y0), False), n=8, seg=6)
    w.tube("w", [(0, -11.0, -2.4), (0, -9.6, -7.6), (0, -5.6, -9.2), (0, -1.6, -9.4)], .95, paint=wood(dark, 77, False), n=8, seg=8)
    for x in (-1, 1):  # the pegs that hold it
        w.box("w", (x * 3.6, -20, 0), (1.4, 1.0, 1.0), tone=WOOD[1], rigid=True)


@post("puppet_foot")
def _(w):
    trunk(w, -9.0, -1.2, 1.2, WOOD, 52, n=8)
    for x, z in ((1, 0), (0, 1)):
        w.box("w", (0, -.7, 0), (13 if x else 2.2, 1.5, 13 if z else 2.2), paint=wood(WOOD, 58 + x, False), rigid=True)
    hoop(w, oval(1.3, 1.3), -8.8, 1.0, tone=IRON[1])


@post("puppet")
def _(w):
    """What turns on the foot: a ninja puppet with ball joints, a painted face, arms out with padded clubs that come round and hit back."""
    a = np.linspace(0, 2 * np.pi, 13)[:-1]
    sec = lambda rx, rz: [(rx * np.cos(t), rz * np.sin(t)) for t in a]

    def vest(i):
        def paint(q):
            r = q["raw"]
            rng = np.random.default_rng(300 + i)
            r.fill(CLOTH[1 if i in (7, 8, 9, 10) else 2])
            for y in np.arange(.8, r.h, 1.5):
                r.rect(0, y, r.w, .14, CLOTH[4])
                r.rect(0, y + .14, r.w, .1, CLOTH[0])
            for _ in range(10):
                x, y = rng.uniform(0, r.w), rng.uniform(0, r.h)
                r.stroke([(x, y), (x + rng.uniform(-.2, .2), y + rng.uniform(.4, 1.2))], .07, .03, CLOTH[4], .1)
            if i in (8, 9) and True:
                r.rect(r.w * .2, r.h * .3, r.w * .6, 1.3, PAPER[1])
                r.rect(r.w * .44, r.h * .3 + .2, r.w * .12, .9, RED[1])
        return paint
    w.loft([(-21.6, sec(2.0, 1.4)), (-20.6, sec(4.1, 2.3)), (-15, sec(3.7, 2.4)), (-11, sec(3.0, 2.1)), (-8.8, sec(2.5, 1.9))], [vest(i) for i in range(12)])

    def face(i):
        def paint(q):
            r = q["raw"]
            wood(CUTWOOD, 320 + i, False)(q)
            if i in (8, 9):                                                 # calm painted eyes and a stern mouth
                s = 1 if i == 8 else -1
                x = r.w * (.62 if s > 0 else .2)
                r.rect(x - .1, r.h * .5, .95, .16, "#1c1512")
                r.rect(x + .2, r.h * .5, .3, .5, "#1c1512")
                r.rect(r.w * (.75 if s > 0 else 0), r.h * .78, r.w * .25, .14, "#5a2a20")
            if r.h > 2:
                r.rect(0, r.h * .16, r.w, 1.15, BLUE[2])
                r.rect(0, r.h * .16, r.w, .14, BLUE[0])
                if i in (8, 9):
                    r.rect(0 if i == 8 else r.w * .0, r.h * .16 + .2, r.w, .8, "#aab2bd")
                    r.rect(r.w * .4, r.h * .16 + .4, .4, .35, "#3a4048")
        return paint
    w.loft([(-29.6, sec(.06, .06)), (-29.4, sec(1.6, 1.6)), (-28.7, sec(3.0, 3.0)), (-26.4, sec(3.5, 3.5)), (-24.0, sec(3.1, 3.1)), (-22.6, sec(1.8, 1.8)), (-21.4, sec(1.1, 1.1))], [face(i) for i in range(12)])
    for s in (-1, 1):
        w.tube("w", [(s * 4.0, -19.6, 0), (s * 5.0, -19.6, 0)], 1.25, tone=CUTWOOD[1], n=8, seg=3)
        w.tube("w", [(s * 5.0, -19.6, 0), (s * 7.6, -19.4, -.4 * s)], .85, paint=wood(CUTWOOD, 340 + s, False), n=8, seg=4)
        w.tube("w", [(s * 7.6, -19.4, -.4 * s), (s * 8.6, -19.4, -.5 * s)], 1.15, tone=CUTWOOD[2], n=8, seg=3)
        w.tube("w", [(s * 8.6, -19.4, -.5 * s), (s * 13.2, -19.2, -1.0 * s)], .8, paint=wood(CUTWOOD, 350 + s, False), n=8, seg=5)
        w.tube("w", [(s * 13.0, -19.2, -1.0 * s), (s * 16.4, -19.1, -1.3 * s)], 1.55, paint=rope, n=8, seg=6)


@post("log_frame", texel=.45)
def _(w):
    """Two uprights and a beam a log hangs from."""
    for s in (-1, 1):
        trunk(w, -46, 0, 1.7, WOOD, 71 + s, bark=True, n=8, cx=s * 26.0)
        w.tube("w", [(s * 26, -6, 6.5), (s * 26, -22, 0)], .9, paint=wood(WOOD, 75 + s), n=6, seg=5)
        w.tube("w", [(s * 26, -6, -6.5), (s * 26, -22, 0)], .9, paint=wood(WOOD, 79 + s), n=6, seg=5)
        wound(w, -45.6, -42.4, 1.85, step=.66, thick=.8, cx=s * 26.0, seed=5 + s)
    n = len(w.quads)
    lying(w, -29.5, 29.5, 1.45, lambda i: wood(WOOD, 90 + i), rings(CUTWOOD), n=8, bumpy=.04)
    w.quads[n:] = [(b, a, [(x, y - 44.0, z) for x, y, z in pts], uv) for b, a, pts, uv in w.quads[n:]]


@post("log", texel=.8)
def _(w):
    """The log itself, 0 at the beam it hangs from: it swings side to side at chest height."""
    n = len(w.quads)
    lying(w, -11, 11, 2.7, lambda i: wood(WOOD, 110 + i), rings(CUTWOOD), n=10, bumpy=.05)
    for x in (-7.5, 7.5):
        for k in (-1, 0, 1):
            w.tube("w", [(x + k * .75, 2.95 * np.cos(t), 2.95 * np.sin(t)) for t in np.linspace(0, 2 * np.pi, 13)], .4, tone=ROPE[1 if k else 2], n=5, seg=20)
    w.quads[n:] = [(b, a, [(x, y + 23.0, z) for x, y, z in pts], uv) for b, a, pts, uv in w.quads[n:]]
    for x in (-7.5, 7.5):
        w.tube("w", [(x, 0, 0), (x, 20.4, 0)], .36, paint=rope, n=5, seg=20)


@post("target")
def _(w):
    """Straw rolled into a disc, painted rings, on a stand of crossed poles."""
    for s in (-1, 1):
        w.tube("w", [(s * 6.5, 0, 1.6), (s * 1.2, -26.5, .9)], .7, paint=wood(CUTWOOD, 120 + s, False), n=6, seg=8)
    w.tube("w", [(0, 0, 7.5), (0, -21, 1.5)], .7, paint=wood(CUTWOOD, 124, False), n=6, seg=8)

    def disc(q):
        r = q["raw"]
        rng = np.random.default_rng(8)
        r.fill(STRAW[2])
        c = r.w / 2
        turn = np.linspace(0, 2 * np.pi, 29)
        for k, (rad, tone) in enumerate(((.98, STRAW[2]), (.78, PAPER[1]), (.60, RED[1]), (.42, PAPER[1]), (.25, RED[1]), (.1, "#2a1512"))):
            r.poly([(c + c * rad * np.cos(t), c + c * rad * np.sin(t)) for t in turn[:-1]], tone)
        for rad in np.arange(.08, .98, .072):                                # the coils of the straw show through the paint
            pts = [(c + c * rad * np.cos(t), c + c * rad * np.sin(t)) for t in turn]
            for a, b in zip(pts, pts[1:]):
                if rng.random() < .8:
                    r.stroke([a, b], .08, .08, STRAW[3], .1)
        for _ in range(16):
            t, d = rng.uniform(0, 6.28), rng.uniform(0, .8) * c
            r.rect(c + d * np.cos(t), c + d * np.sin(t), .4, .2, "#2a1a10")
    at = w.patch(14.4, 14.4, disc)
    turn = np.linspace(0, 2 * np.pi, 21)[:-1]
    for i in range(20):
        t, u = turn[i], turn[(i + 1) % 20]
        p, q = (7.2 * np.cos(t), -19 + 7.2 * np.sin(t)), (7.2 * np.cos(u), -19 + 7.2 * np.sin(u))
        uv = lambda x, y: (at[0] + at[2] * (.5 + x / 14.8), at[1] + at[3] * (.5 + (y + 19) / 14.8))
        w.quad("w", [(0, -19, -1.4), (0, -19, -1.4), (*p, -1.4), (*q, -1.4)], [uv(0, -19), uv(0, -19), uv(*p), uv(*q)])
        w.face("w", [(0, -19, .7), (0, -19, .7), (*q, .7), (*p, .7)], w.solid(STRAW[3], "raw"))
        w.face("w", [(*q, -1.4), (*p, -1.4), (*p, .7), (*q, .7)], w.solid(STRAW[1 + i % 3], "raw"))
    w.tube("w", [(7.3 * np.cos(t), -19 + 7.3 * np.sin(t), -.35) for t in np.linspace(0, 2 * np.pi, 25)], .75, paint=rope, n=6, seg=40)


@post("straw")
def _(w):
    """The man of straw: bundles tied to a cross, a sack for a head, a face somebody drew on it, an old vest."""
    trunk(w, -9.5, 0, 1.0, WOOD, 141, n=7)

    def bundle(seed, m=STRAW):
        def paint(q):
            p = q["raw"]
            rng = np.random.default_rng(seed)
            p.fill(m[2])
            for _ in range(int(p.w * p.h * 1.5) + 8):
                x, y = rng.uniform(0, p.w), rng.uniform(-1, p.h)
                p.stroke([(x, y), (x + rng.uniform(-.3, .3), y + rng.uniform(1.2, 3.5))], .11, .05, m[int(rng.integers(0, 5))], .1)
        return paint
    a = np.linspace(0, 2 * np.pi, 11)[:-1]
    sec = lambda rx, rz: [(rx * np.cos(t), rz * np.sin(t)) for t in a]
    w.loft([(-22.4, sec(2.2, 1.6)), (-21.2, sec(4.2, 2.5)), (-16.5, sec(3.9, 2.7)), (-13.2, sec(3.1, 2.3)), (-9.0, sec(4.0, 2.9)), (-7.4, sec(4.4, 3.2))], [bundle(150 + i) for i in range(10)])
    for y, r in ((-20.6, 1.0), (-13.4, .82)):
        hoop(w, oval(4.05 * r, 2.55 * r), y, 1.0, paint=twist)
    for s in (-1, 1):
        w.tube("w", [(s * 3.4, -20.0, 0), (s * 8, -20.3, 0), (s * 12.2, -19.9, -.3)], 1.35, paint=bundle(170 + s), n=8, seg=10)
        w.tube("w", [(s * 12.0 + s * .1 * k, -19.9 + .9 * np.sin(k * 2.4), .9 * np.cos(k * 2.4)) for k in range(2)], .6, tone=STRAW[1], n=5, seg=3)
        for k in range(6):
            t = k * 1.05
            w.tube("w", [(s * 11.8, -19.9 + .8 * np.sin(t), .8 * np.cos(t)), (s * 14.0, -19.8 + 1.9 * np.sin(t), 1.9 * np.cos(t))], .22, tone=STRAW[k % 3], n=4, seg=3)
        w.tube("w", [(s * 10.6, -20.0 + 1.45 * np.cos(t), 1.45 * np.sin(t)) for t in np.linspace(0, 2 * np.pi, 11)], .34, tone=ROPE[2], n=5, seg=12)
    for k in range(16):                                                      # the hem of straw below
        t = k * 2 * np.pi / 16
        w.tube("w", [(4.1 * np.cos(t), -7.6, 3.0 * np.sin(t)), (4.9 * np.cos(t + .1), -4.6 - (k % 3) * .5, 3.6 * np.sin(t + .1))], .34, tone=STRAW[k % 4], n=4, seg=4)

    def sack(i):
        def paint(q):
            r = q["raw"]
            rng = np.random.default_rng(190 + i)
            r.fill(SACK[1])
            r.rect(0, r.h * .6, r.w, r.h * .4, SACK[2])
            for y in np.arange(0, r.h, .32):
                r.rect(0, y, r.w, .07, SACK[2])
            for _ in range(5):
                x, y = rng.uniform(0, r.w), rng.uniform(0, r.h)
                r.stroke([(x, y), (x + rng.uniform(-.3, .3), y + 1.4)], .1, .04, SACK[3], .1)
            if i in (6, 7, 8):
                if i != 7:                                                  # two crosses for eyes
                    x = r.w * (.62 if i == 6 else .16)
                    r.stroke([(x - .1, r.h * .42), (x + .75, r.h * .42 + .85)], .2, .16, "#241712", .1)
                    r.stroke([(x + .75, r.h * .42), (x - .1, r.h * .42 + .85)], .2, .16, "#241712", .1)
                r.stroke([(0, r.h * .72 + (.12 if i != 7 else 0)), (r.w, r.h * .72 - (.12 if i != 7 else 0))], .17, .17, "#241712", .1)
                for k in (.2, .5, .8):
                    r.stroke([(r.w * k, r.h * .72 - .35), (r.w * k, r.h * .72 + .35)], .12, .1, "#241712", .1)
        return paint
    w.loft([(-31.5, sec(.06, .06)), (-31.2, sec(1.5, 1.5)), (-30.4, sec(3.1, 3.1)), (-27.6, sec(3.7, 3.7)), (-24.6, sec(3.2, 3.2)), (-23.0, sec(2.0, 2.0)), (-22.2, sec(2.5, 2.5))], [sack(i) for i in range(10)])
    hoop(w, oval(2.1, 2.1), -23.0, 1.0, paint=twist)
    hoop(w, oval(3.45, 3.45), -28.9, 1.5, tone=RED[1])
    w.tube("w", [(-1.0, -28.8, 3.6), (-1.6, -26.8, 4.6), (-2.2, -24.0, 4.7)], .9, tone=RED[2], n=5, seg=5)


@post("flag")
def _(w):
    """A runner's flag: a thin pole and a red pennant with a white stripe."""
    w.tube("w", [(0, 0, 0), (0, -23, 0)], .42, paint=wood(CUTWOOD, 210, False), n=6, seg=8)
    hoop(w, oval(.4, .4, n=8), -23.2, .8, tone=IRON[0])

    def cloth(q):
        r = q["raw"]
        r.fill(RED[1])
        r.rect(0, r.h * .4, r.w, r.h * .2, PAPER[0])
        for x in np.arange(1, r.w, 2.1):
            r.rect(x, 0, .5, r.h, RED[2])
            r.rect(x, r.h * .4, .5, r.h * .2, PAPER[2])
    at = w.patch(9, 6, cloth)
    n = 6
    line = [(1.5 * k, .55 * np.sin(k * 1.35) * k / n) for k in range(n + 1)]
    for (k, (x0, z0)), (x1, z1) in zip(enumerate(line), line[1:]):
        half = lambda i: 3.0 * (1 - i / n * .92)
        q = [(x0, -20 - half(k), z0), (x1, -20 - half(k + 1), z1), (x1, -20 + half(k + 1), z1), (x0, -20 + half(k), z0)]
        uv = [(at[0] + at[2] * i / n, at[1] + at[3] * (.5 + s * half(i) / 6)) for i, s in ((k, -1), (k + 1, -1), (k + 1, 1), (k, 1))]
        w.quad("w", q, uv)
        w.quad("w", q[::-1], uv[::-1])


def main():
    for name, w in POSTS.items():
        if not sys.argv[1:] or name in sys.argv[1:]:
            w.build(w)
            w.write3d()


if __name__ == "__main__":
    main()
