#!/usr/bin/env python3
"""What people lift, hit and pull (docs/WAVE_TRAINING.md): python3 tools/weapongen/lifts.py [names...]

The same kit as the weapons (gen_3d.py), one OBJ each in models/item/3d/lift_*.obj. 16 units are a metre, y runs DOWN and 0 is where the hands
hold it (a stone's middle, a bar's axis). A stone is drawn at the size of its `base` kilos; the game makes it larger or smaller by the cube root
(assets/noirm/gym/lifts.json) and writes the kilos on it.
"""
import json
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_3d as g  # noqa: E402

A = g.A
GRANITE = ("#c9c4b8", "#9d998f", "#7a776f", "#55534e", "#2b2a29")
DARKSTONE = ("#9aa0a4", "#6f757a", "#53585d", "#383c41", "#1c1e22")
ROPE = ("#efdcae", "#cdb07a", "#a2834f", "#6c5432", "#352717")
WOOD = ("#a87a4c", "#7d5532", "#5d3d23", "#3e2716", "#1d110a")
CUTWOOD = ("#e6c690", "#c99f64", "#a57a45", "#6f4d2a", "#2c1c0e")
PAPER = ("#fbf4e2", "#ebdcb8", "#c9b387", "#8d7a55", "#40351f")
IRON = ("#8e95a3", "#5d6470", "#434955", "#2d313a", "#15171c")
LIFTS = {}


def lift(name, base=None, **more):
    """base: its kilos at the drawn size (None: it never changes size)."""
    def add(fn):
        w = g.Weapon("lift_" + name, grow=1.0, **more)
        w.build = fn
        LIFTS[name] = (w, base)
        return w
    return add


def rock(m, seed, face, marks=5):
    """One side of a stone: lit from above, chipped, with a few cracks."""
    def paint(q):
        r = q["raw"]
        rng = np.random.default_rng(seed)
        r.fill(m[1])
        r.rect(0, r.h * .55, r.w, r.h * .45, m[2])
        r.rect(0, r.h * .8, r.w, r.h * .2, m[3])
        if face:                                                          # the side the light falls on
            r.rect(r.w * .1, r.h * .1, r.w * .7, r.h * .3, m[0])
        for _ in range(int(marks * 4)):
            x, y = rng.uniform(0, r.w), rng.uniform(0, r.h)
            s = rng.uniform(.1, .32)
            r.rect(x, y, s, s * rng.uniform(.4, .9), m[int(rng.integers(0, 4))])
        for _ in range(2):
            x, y = rng.uniform(.1, .9) * r.w, rng.uniform(.1, .7) * r.h
            line = [(x, y)]
            for _ in range(4):
                x, y = x + rng.uniform(-.7, .7), y + rng.uniform(.3, .9)
                line.append((x, y))
            r.stroke(line, .06, .03, m[4], .1)
    return paint


def mix(m, k):
    """A tone between the palette's (0 lightest to 4 darkest)."""
    k = float(np.clip(k, 0, len(m) - 1.001))
    a, b, f = m[int(k)], m[int(k) + 1], k - int(k)
    c = [round(int(a[i:i + 2], 16) * (1 - f) + int(b[i:i + 2], 16) * f) for i in (1, 3, 5)]
    return "#%02x%02x%02x" % tuple(c)


def stone(w, rx, ry, rz, m, seed, n=18, rows=13, cuts=15, deep=(.74, .97), flat=.0, front=None):
    """
    A stone with broken faces: an egg cut by `cuts` planes, each face lit by where it looks, its edges chipped light. flat: how much of its bottom is
    cut off; front: how deep a flat face it has before (where the number is painted).
    """
    rng = np.random.default_rng(seed)
    planes = []
    for i in range(cuts):                                                   # evenly round the egg, a little out of order
        y = 1 - 2 * (i + .5) / cuts
        t = i * 2.39996 + rng.uniform(-.35, .35)
        k = np.sqrt(max(0, 1 - y * y))
        planes.append((np.array([k * np.cos(t), y, k * np.sin(t)]), rng.uniform(*deep)))
    if front:
        planes.append((np.array([0, 0, -1.0]), front))
    if flat:
        planes.append((np.array([0, 1.0, 0]), 1 - flat))
    size = np.array([rx, ry, rz])

    def ray(d):
        """Where the stone's skin is in these directions, and which broken face it is on (many at once)."""
        far, who = np.ones(d.shape[:-1]), np.full(d.shape[:-1], -1)
        for i, (nn, h) in enumerate(planes):
            c = d @ nn
            r = np.where(c > .05, h / np.maximum(c, .05), 9.0)
            who, far = np.where(r < far, i, who), np.minimum(far, r)
        return far, who

    ts, a = np.linspace(0, np.pi, rows), np.linspace(0, 2 * np.pi, n + 1)
    T, S = np.meshgrid(ts, a, indexing="ij")
    D = np.stack([np.sin(T) * np.cos(S), -np.cos(T), np.sin(T) * np.sin(S)], -1)
    P = D * ray(D)[0][..., None]                                            # on the round egg; `size` makes it the stone
    light = np.array([-.35, -.8, -.5]) / np.linalg.norm([-.35, -.8, -.5])
    normals = np.array([p[0] / size for p in planes])
    normals /= np.linalg.norm(normals, axis=1)[:, None]
    step = .125
    grit = rng.normal(0, 1, (64, 64))
    pictures = {}
    # six pictures, one from each side: nothing is stretched, and a broken face goes on over the edge of a picture
    for axis in range(3):
        for sign in (-1, 1):
            u_, v_ = [i for i in range(3) if i != axis] if axis != 0 else (2, 1)

            def paint(c, axis=axis, sign=sign, u_=u_, v_=v_):
                r = c["raw"]
                us, vs = np.arange(0, r.w, step), np.arange(0, r.h, step)
                U, V = np.meshgrid((us + step / 2) / r.w * 2 - 1, (vs + step / 2) / r.h * 2 - 1)
                d = np.zeros(U.shape + (3,))
                d[..., u_], d[..., v_] = U, V
                # the skin over this spot: walk inwards along the axis
                z = np.full(U.shape, 1.1)
                for _ in range(40):
                    d[..., axis] = sign * z
                    l = np.linalg.norm(d, axis=-1)
                    far, who = ray(d / l[..., None])
                    z = np.where(l > far + .004, np.maximum(.02, z - np.maximum(.012, (l - far) * .6)), z)
                egg = d / size
                nn = np.where(who[..., None] >= 0, normals[who], egg / np.linalg.norm(egg, axis=-1)[..., None])
                tone = 1.7 - 1.75 * (nn @ light)
                edge = np.zeros(U.shape, bool)
                edge[:, 1:] |= who[:, 1:] != who[:, :-1]
                edge[1:] |= who[1:] != who[:-1]
                rr = np.random.default_rng(seed * 57 + axis * 2 + (sign > 0))
                big = grit[(vs / .9).astype(int) % 64][:, (us / 1.3).astype(int) % 64]
                small = grit[(vs / .3).astype(int) % 64][:, (us / .4).astype(int) % 64]
                tone = tone + big * .16 + small * .15 + rr.normal(0, .13, U.shape)
                chip = rr.random(U.shape)
                tone = np.where(edge, tone + np.where(chip < .55, -.95, np.where(chip > .85, .9, 0)), tone)
                under = np.zeros(U.shape, bool)
                under[1:] = edge[:-1]
                tone = np.where(under & (chip < .5), tone + .55, tone)
                for y, row in zip(vs, tone):
                    for x, t in zip(us, row):
                        r.rect(x, y, step, step, mix(m, t))
                for _ in range(3):
                    x, y = rr.uniform(.2, .8) * r.w, rr.uniform(.2, .7) * r.h
                    line = [(x, y)]
                    for _ in range(5):
                        x, y = x + rr.uniform(-.7, .7), y + rr.uniform(.15, .8)
                        line.append((x, y))
                    r.stroke(line, .09, .03, m[4], .1)
            pictures[axis, sign] = (w.patch(size[u_] * 2, size[v_] * 2, paint), u_, v_)
    for i in range(rows - 1):
        for j in range(n):
            q = [P[i][j], P[i][j + 1], P[i + 1][j + 1], P[i + 1][j]]
            mid = sum(q)
            axis = int(np.argmax(np.abs(mid)))
            (u, v, pw, ph), u_, v_ = pictures[axis, 1 if mid[axis] > 0 else -1]
            w.quad("w", [tuple(c * size) for c in q], [(u + pw * np.clip((c[u_] + 1) / 2, .01, .99), v + ph * np.clip((c[v_] + 1) / 2, .01, .99)) for c in q])
    w.stuff = None

    def around(y, out=0.0, k=22):
        """A line round the stone at this height, `out` off its skin."""
        pts = []
        for t in np.linspace(0, 2 * np.pi, k + 1):
            r = 1.0
            for _ in range(12):                                            # the direction whose skin is at this height
                d = np.array([r * np.cos(t), y / ry, r * np.sin(t)])
                l = np.linalg.norm(d)
                r *= 1 + (ray(d[None] / l)[0][0] / l - 1) * .8
            pts.append(((r * rx + out) * np.cos(t), y, (r * rz + out) * np.sin(t)))
        return pts
    return around


def rope_round(w, pts, r):
    """A straw rope laid round a stone, twisted."""
    def twist(q):
        p = q["raw"]
        p.fill(ROPE[1])
        for i in np.arange(-2, p.h + 2, .55):
            p.stroke([(0, i), (p.w, i + .7)], .16, .16, ROPE[3], .16)
            p.stroke([(0, i + .22), (p.w, i + .92)], .1, .1, ROPE[0], .12)
    w.tube("w", pts, r, paint=twist, n=6, seg=30)


def zigzag(w, x, y, z, s=1.0):
    """A folded paper streamer hanging from the rope (what marks a stone as belonging to a shrine)."""
    for i, dx in enumerate((0, .5, 0, .5)):
        w.box("w", (x + dx * s, y + (.45 + i * .72) * s, z - .06 * (i % 2)), (.75 * s, .72 * s, .08), paint=None, tone=PAPER[0 if i % 2 else 1], rigid=True)


def wood(m, seed, bark=True):
    def paint(q):
        r = q["raw"]
        rng = np.random.default_rng(seed)
        r.fill(m[1])
        r.rect(0, 0, r.w * .4, r.h, m[2])
        r.rect(r.w * .6, 0, r.w * .2, r.h, m[0])
        for _ in range(int(5 + r.w * r.h * .22)):
            x, y, l = rng.uniform(0, r.w), rng.uniform(-1, r.h), rng.uniform(.8, 3.6)
            r.stroke([(x, y), (x + rng.uniform(-.12, .12), y + l)], .06, .03, m[4] if bark else m[3], rng.uniform(.08, .2))
        for _ in range(3 if bark else 1):
            x, y = rng.uniform(.2, .8) * r.w, rng.uniform(.1, .9) * r.h
            r.rect(x, y, .5, .35, m[4])
            r.rect(x + .1, y + .08, .3, .16, m[2])
    return paint


def rings(m):
    """The cut end of a trunk."""
    def paint(q):
        r = q["raw"]
        r.fill(m[1])
        c = (r.w / 2, r.h / 2)
        for k, tone in ((.5, m[3]), (.44, m[0]), (.36, m[2]), (.33, m[0]), (.24, m[2]), (.21, m[1]), (.12, m[3]), (.08, m[0])):
            n = 14
            r.poly([(c[0] + r.w * k * np.cos(t), c[1] + r.h * k * np.sin(t)) for t in np.linspace(0, 2 * np.pi, n + 1)[:-1]], tone)
    return paint


def lying(w, x0, x1, r, side, end=None, n=10, x=None, seed=1, bumpy=0.0):
    """A round thing lying along x (a trunk, a bar): its sides painted by `side(i)`, its ends by `end`."""
    a = np.linspace(0, 2 * np.pi, n + 1)[:-1] + np.pi / n
    rng = np.random.default_rng(seed)
    b = 1 + rng.uniform(-bumpy, bumpy, n)
    b2 = b + rng.uniform(-bumpy, bumpy, n) * .5
    for i in range(n):
        j = (i + 1) % n
        wide = 2 * r * np.sin(np.pi / n) * 1.02
        paint = side(i)
        at = w.patch(wide, abs(x1 - x0), paint) if not isinstance(paint, str) else None
        q = [(x0, r * b[i] * np.sin(a[i]), r * b[i] * np.cos(a[i])), (x0, r * b[j] * np.sin(a[j]), r * b[j] * np.cos(a[j])),
             (x1, r * b2[j] * np.sin(a[j]), r * b2[j] * np.cos(a[j])), (x1, r * b2[i] * np.sin(a[i]), r * b2[i] * np.cos(a[i]))]
        if at:
            u, v, pw, ph = at
            w.quad("w", q, [(u, v), (u + pw, v), (u + pw, v + ph), (u, v + ph)])
        else:
            w.face("w", q, w.solid(paint, "raw"))
    if end:
        at = w.patch(2 * r, 2 * r, end) if not isinstance(end, str) else None
        for xx, bb, flip in ((x0, b, False), (x1, b2, True)):
            for i in range(n):
                j = (i + 1) % n
                p = [(xx, 0, 0), (xx, 0, 0), (xx, r * bb[j] * np.sin(a[j]), r * bb[j] * np.cos(a[j])), (xx, r * bb[i] * np.sin(a[i]), r * bb[i] * np.cos(a[i]))]
                p = p if not flip else p[::-1]
                if at:
                    u, v, pw, ph = at
                    w.quad("w", p, [(u + pw * (.5 + c[2] / (2 * r) * .96), v + ph * (.5 + c[1] / (2 * r) * .96)) for c in p])
                else:
                    w.face("w", p, w.solid(end, "raw"))


# ------------------------------------------------------------------ the things

@lift("stone", 100)
def _(w):
    """A strength stone of a shrine: a river stone with a straw rope and two paper streamers."""
    around = stone(w, 5.6, 4.7, 4.9, GRANITE, 5, front=.86, deep=(.8, 1))
    rope_round(w, around(-2.3, .2), .42)
    zigzag(w, 2.1, -2.1, -4.35, .8)
    zigzag(w, -2.9, -2.1, -4.35, .8)


@lift("field_stone", 100)
def _(w):
    """The same without the shrine: a grey stone out of a river."""
    stone(w, 5.6, 4.4, 5.0, DARKSTONE, 9, front=.86)


@lift("boulder", 2600)
def _(w):
    """A piece of a mountain, a block and more across."""
    stone(w, 10.4, 9.2, 9.8, GRANITE, 21, n=22, rows=15, cuts=19, flat=.14, front=.84)


@lift("lock", 16)
def _(w):
    """The stone padlock: a block with a handle cut out of it, for one hand."""
    hole = [(-1.5, -.5), (-1.7, .1), (-1.6, 1.0), (1.6, 1.0), (1.7, .1), (1.5, -.5)]
    body = [(-2.3, -1.7), (-2.7, -1.2), (-2.8, 1.2), (-3.0, 1.8), (-3.0, 4.2), (-2.5, 4.8), (2.5, 4.8), (3.0, 4.2), (3.0, 1.8), (2.8, 1.2), (2.7, -1.2), (2.3, -1.7)]
    w.plate(body, lambda x: 2.9 if abs(x) < 2.6 else 2.3, rock(GRANITE, 4, True, 8), breaks=(-2.6, 2.6), holes=(hole,), wall=GRANITE[2])


@lift("log", 120)
def _(w):
    """A trunk with two loops of rope where the hands go."""
    lying(w, -17, 17, 3.1, lambda i: wood(WOOD, 40 + i), rings(CUTWOOD), n=10, bumpy=.05)
    for s in (-1, 1):
        for k in range(3):
            pts = [(s * 6.2 + (k - 1) * .85, 3.35 * np.cos(t), 3.35 * np.sin(t)) for t in np.linspace(0, 2 * np.pi, 13)]
            w.tube("w", pts, .42, tone=ROPE[1 if k % 2 else 2], n=5, seg=20)
    w.tube("w", [(9.5, -2.8, 0), (11.2, -4.6, .3), (12.0, -5.4, .2)], .8, paint=wood(WOOD, 60), n=6, seg=4)


@lift("bar", 80)
def _(w):
    """Two millstones on an oak pole."""
    lying(w, -16.5, 16.5, .72, lambda i: wood(CUTWOOD, 70 + i, False), CUTWOOD[2], n=8)
    for s in (-1, 1):
        def side(i):
            def paint(q):
                rock(GRANITE, 90 + i, 1 < i < 6, 2)(q)
            return paint
        x0, x1 = (9.6, 12.6) if s > 0 else (-12.6, -9.6)
        lying(w, x0, x1, 5.6, side, rock(GRANITE, 33, True, 9), n=14, bumpy=.02, seed=3)
        w.box("w", (s * 13.2, 0, 0), (.7, 2.4, .7), tone=WOOD[1], rigid=True)
        w.box("w", (s * 9.0, 0, 0), (.7, 2.4, .7), tone=WOOD[1], rigid=True)
        for k in (-1, 1):
            w.tube("w", [(s * 7.9 + k * .5, 1.0 * np.cos(t), 1.0 * np.sin(t)) for t in np.linspace(0, 2 * np.pi, 9)], .26, tone=ROPE[1], n=5, seg=10)


@lift("hammer", 12)
def _(w):
    """The stone hammer: a long oak handle set in a drum of stone."""
    w.rod(-12.5, 1.6, .62, wood(CUTWOOD, 5, False), n=8)
    a = np.linspace(0, 2 * np.pi, 13)[:-1]
    w.loft([(y, [(r * np.cos(t), r * np.sin(t)) for t in a]) for y, r in ((-16.6, 2.5), (-16.2, 2.9), (-12.6, 2.95), (-12.1, 2.5))], [rock(GRANITE, 50 + i, i in (6, 7, 8, 9, 10), 2) for i in range(12)])
    for k in range(4):
        w.tube("w", [(.72 * np.cos(t), -.6 + k * .5, .72 * np.sin(t)) for t in np.linspace(0, 2 * np.pi, 9)], .24, tone=ROPE[1 if k % 2 else 2], n=5, seg=10)


@lift("ring", 30)
def _(w):
    """An iron ring as thick as a wrist, carried in both hands."""
    def iron(q):
        r = q["raw"]
        r.fill(IRON[1])
        r.rect(0, 0, r.w * .3, r.h, IRON[2])
        r.rect(r.w * .5, 0, r.w * .16, r.h, IRON[0])
        for y in np.arange(1.1, r.h, 2.3):
            r.rect(0, y, r.w, .1, IRON[3])
    n, m = 28, 8
    at = w.patch(2 * np.pi, 2 * np.pi * 5.6 / 4, iron)
    spot = lambda i, j: ((5.6 + np.cos(j * 2 * np.pi / m)) * np.cos(i * 2 * np.pi / n), (5.6 + np.cos(j * 2 * np.pi / m)) * np.sin(i * 2 * np.pi / n) + 4.4, np.sin(j * 2 * np.pi / m))
    for i in range(n):
        for j in range(m):
            u, v, pw, ph = at
            k = i % 7
            w.quad("w", [spot(i, j), spot(i, j + 1), spot(i + 1, j + 1), spot(i + 1, j)], (u + pw * j / m, v + ph * k / 7, u + pw * (j + 1) / m, v + ph * (k + 1) / 7))
    for s in (-1, 1):
        for k in range(3):
            c = np.pi * 1.5 + s * (.72 + k * .11)
            w.tube("w", [((5.6 + 1.1 * np.cos(t)) * np.cos(c), (5.6 + 1.1 * np.cos(t)) * np.sin(c) + 4.4, 1.1 * np.sin(t)) for t in np.linspace(0, 2 * np.pi, 9)], .2, tone=ROPE[1], n=4, seg=10)


def main():
    out = {}
    for name, (w, base) in LIFTS.items():
        w.build(w)
        ys = [p[1] for _, _, pts, _ in w.quads for p in pts]
        zs = [p[2] for _, _, pts, _ in w.quads for p in pts]
        xs = [p[0] for _, _, pts, _ in w.quads for p in pts]
        out[name] = {"model": "lift_" + name, "base": base or 0, "up": round(-min(ys), 2), "down": round(max(ys), 2), "front": round(-min(zs), 2), "wide": round(max(xs) - min(xs), 2)}
        if not sys.argv[1:] or name in sys.argv[1:]:
            w.write3d()
    os.makedirs(os.path.join(A, "gym"), exist_ok=True)
    with open(os.path.join(A, "gym/lifts.json"), "w") as f:
        json.dump(out, f, indent=1)
        f.write("\n")


if __name__ == "__main__":
    main()
