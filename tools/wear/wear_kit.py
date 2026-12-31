"""Making clothes (docs/WAVE_WARDROBE.md): what lies on the skin is painted into it, what stands off the body is a thin shell that
bends with it. Both are painted in TONES like people (tools/skingen/look_kit.py), one picture per colour of the garment.

A garment has four channels: 0 its main colour, 1 its second, 2 its trim, "raw" what has colours of its own (metal, wood).

Numbers are model pixels. A limb is described once and worn on both sides: x runs from the body's side outward (0 to 4), y down from
its top (0 to 12), z from the front (-2) to the back (2). The body has x -4 (their right) to 4, the head y -8 to 0.
"""
import json
import math
import multiprocessing
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "skingen"))
import look_kit as lk  # noqa: E402
import raw  # noqa: E402
from look_kit import DARK, INK, K, LINE, P, SHADE, SKIN, Pane, Part  # noqa: E402,F401

ROOT = lk.ROOT
TEX = os.path.join(ROOT, "src/main/resources/assets/noirm/textures/entity/wear")
DATA = os.path.join(ROOT, "src/main/resources/assets/noirm/wear")
CHANNELS = (0, 1, 2, "raw")
HARD = ("mask_", "star_", "kabuto", "armour_", "plate", "greaves", "earrings", "necklace", "chain")
WIDE, HIGH = 64, 96  # a mesh's own picture, in model pixels

SIDES4 = ("right", "front", "left", "back")


class Sheet(Part):
    """The picture of a mesh, one channel."""

    def __init__(self):
        self.a = np.zeros((HIGH * P, WIDE * P, 4), np.float32)


class Patch(Pane):
    """A free piece of a picture."""

    def __init__(self, part, u, v, w, h, name="front", box="body"):
        self.part, self.box, self.name = part, box, name
        self.u, self.v, self.w, self.h = u, v, w, h
        size = (int(round(w * K)), int(round(h * K)))
        self.im = Image.new("RGB", size)
        self.on = Image.new("L", size, 0)
        self.d, self.o = ImageDraw.Draw(self.im), ImageDraw.Draw(self.on)
        self.flat, self.inner, self.outer = name in ("right", "left"), False, False
        self.near_left = True

    def done(self):
        h, w = int(round(self.h * P)), int(round(self.w * P))
        self.im = self.im.resize((w * lk.FINE, h * lk.FINE), Image.NEAREST)
        self.on = self.on.resize((w * lk.FINE, h * lk.FINE), Image.NEAREST)
        u, v, a, b = self.u, self.v, self.w, self.h
        self.u, self.v, self.w, self.h = u, v, w / P, h / P
        on = np.asarray(self.on, np.float32).reshape(h, lk.FINE, w, lk.FINE)
        rgb = np.asarray(self.im, np.float32).reshape(h, lk.FINE, w, lk.FINE, 3)
        cover = on.mean((1, 3))
        mean = (rgb * on[..., None]).sum((1, 3)) / np.maximum(on.sum((1, 3)), 1e-3)[..., None]
        y, x = int(round(v * P)), int(round(u * P))
        dst = self.part.a[y:y + h, x:x + w]
        a0, a1 = dst[..., 3:] / 255, cover[..., None] / 255
        al = a1 + a0 * (1 - a1)
        dst[..., :3] = np.where(al > 0, (mean * a1 + dst[..., :3] * a0 * (1 - a1)) / np.maximum(al, 1e-4), 0)
        dst[..., 3] = al[..., 0] * 255
        self.u, self.v, self.w, self.h = u, v, a, b


class Quad4:
    """The same place in all four channels: q[0], q[1], q[2], q["raw"]; q.x is the first one, for its measures (w, h, g, f, name ...)."""

    def __init__(self, panes):
        self.p = dict(zip(CHANNELS, panes))
        self.x = panes[0]
        self.name, self.w, self.h = self.x.name, self.x.w, self.x.h
        self.inner, self.outer, self.flat = self.x.inner, self.x.outer, self.x.flat
        self.g, self.f = self.x.g, self.x.f

    def __getitem__(self, c):
        return self.p[c]

    def done(self):
        for q in self.p.values():
            if q.on.getbbox():
                q.done()


def unit(v):
    v = np.asarray(v, float)
    return v / (np.linalg.norm(v) + 1e-9)


class Garment:
    ALL = {}

    def __init__(self, gid, slot, colours, sleeve=None, leg=None, hides=(), **more):
        """sleeve / leg: how long it is as made (0 to 12); the wearer can set it shorter. hides: hair, feet, hands."""
        self.id, self.slot, self.colours, self.sleeve, self.leg, self.hides, self.more = gid, slot, colours, sleeve, leg, hides, more
        self.skin = {c: Part() for c in CHANNELS}
        self.sheet = {c: Sheet() for c in CHANNELS}
        self.quads = []                                            # (bone, rigid, 4 points, 4 uvs)
        self.shelf = [32.0, 0.0, 0.0]                              # y, x, height: free places are filled row by row
        self.solids = {}
        self.taken = set()
        self.uses_skin = self.uses_mesh = False
        self.cloths = []                                           # cloth that hangs and moves (gear/Drapes): (its data, its picture by channel)
        self.first = {}                                            # where the first shell round a box is painted: (left, top, first and last row)
        Garment.ALL[gid] = self

    # ------------------------------------------------------------ on the skin

    def on(self, box, paint, sides=SIDES4):
        """paint(q) on the sides of a box of the body."""
        self.uses_skin = True
        for s in sides:
            q = Quad4([Pane(self.skin[c], box, s) for c in CHANNELS])
            paint(q)
            q.done()

    def limbs(self, kind, paint, sides=SIDES4):
        for box in ("rarm", "larm") if kind == "arms" else ("rleg", "lleg"):
            self.on(box, paint, sides)

    # ------------------------------------------------------------ off the body

    def patch(self, w, h, paint, name="front"):
        """Room in the picture for a loose piece, painted; its (u, v, w, h)."""
        w, h = max(.25, w), max(.25, h)
        y, x, tall = self.shelf
        if x + w > WIDE:
            y, x, tall = y + tall + .25, 0.0, 0.0
        if y < 48 and y + h > 48:
            y, x, tall = 64.0, 0.0, 0.0
        if y + h > HIGH:
            raise SystemExit("%s: its picture is full" % self.id)
        at = (math.ceil(x * P) / P, math.ceil(y * P) / P, w, h)
        self.shelf = [y, at[0] + w + .25, max(tall, h)]
        q = Quad4([Patch(self.sheet[c], *at, name=name) for c in CHANNELS])
        paint(q)
        q.done()
        return at

    def strip(self, w, h):
        """Room for one more shell, unpainted."""
        at = self.patch(w, h, lambda q: None)
        return int(math.ceil(at[0])), int(math.ceil(at[1]))

    def solid(self, tone, ch=0):
        """A small patch of one tone."""
        key = (tone, ch)
        if key not in self.solids:
            self.solids[key] = self.patch(1, 1, lambda q: q[ch].fill(tone))
        return self.solids[key]

    def quad(self, bone, pts, uv, rigid=None):
        """Four corners in order (seen from outside: top left, top right, bottom right, bottom left), uv = (u0, v0, u1, v1) or 4 pairs."""
        if len(uv) == 4 and not hasattr(uv[0], "__len__"):
            u0, v0, u1, v1 = uv
            uv = [(u0, v0), (u1, v0), (u1, v1), (u0, v1)]
        self.uses_mesh = True
        self.quads.append((bone, rigid, [tuple(map(float, p)) for p in pts], [tuple(map(float, t)) for t in uv]))

    def face(self, bone, pts, at, rigid=None):
        e = .06
        u, v, w, h = at
        self.quad(bone, pts, (u + e, v + e, u + w - e, v + h - e), rigid)

    BONES = {"arms": "larm", "rarm": "larm", "larm": "larm", "legs": "lleg", "rleg": "lleg", "lleg": "lleg", "body": "body", "head": "head"}

    def shell(self, bone, rows, paint, r=.7, sides=SIDES4, opening=None, rim=.3, rigid=None, wave=None, lining=2.8, cap=None, inside=False):
        """
        A thin tube of cloth round a box. rows: (y, side, front, back[, inner]): how far it stands off at that height. paint(q): each side, in a
        picture 12 high (8 for the head) from the first row to the last. opening(t): where the front is open, (from, to) in its own width.
        """
        box = self.BONES[bone]
        if bone == "body" and rows[0][0] < -.6 and rows[-1][0] > 0:       # a collar: the head (8 deep on a body 4 deep) has to fit in it
            r = min(r, .5)
            at = [np.interp(0, [r[0] for r in rows], [r[k] for r in rows]) for k in range(4)] if all(a[0] < b[0] for a, b in zip(rows, rows[1:])) else None
            rows = [tuple(r) if r[0] > 0 else (r[0], max(r[1], .25), max(r[2], 2.2), max(r[3], 2.2)) + tuple(r[4:]) for r in rows]
            if at and not any(r[0] == 0 for r in rows):
                rows = sorted(rows + [(0, max(at[1], .25), max(at[2], 2.2), max(at[3], 2.2))])
        u0, v0, w, h, d = lk.BOXES[box]
        if box in self.taken:                                            # its usual place in the picture is used: another strip as big
            u0, v0 = self.strip(2 * (w + d), h)
            v0 -= d
        self.taken.add(box)
        self.first.setdefault(box, (u0, v0 + d, rows[0][0], rows[-1][0]))
        for s in sides:
            panes = []
            for c in CHANNELS:
                q = Pane(self.sheet[c], box, s)
                q.u, q.v = u0 + {"right": 0, "front": d, "left": d + w, "back": 2 * d + w}[s], v0 + d
                panes.append(q)
            q = Quad4(panes)
            paint(q)
            q.done()
        x0, zf = (-w / 2, -d / 2) if box in ("body", "head") else (0, -d / 2)
        top, end = rows[0][0], rows[-1][0]

        def ring(row, k):
            y, gs, gf, gb = row[:4]
            gi = row[4] if len(row) > 4 else gs
            if box in ("rleg", "lleg"):
                gi = min(gi, .04)                                        # the two legs touch: overlapping cloth would flicker
            a, b, f, e = x0 - gi, x0 + w + gs, zf - gf, zf + d + gb
            c = min(r, (b - a) / 2 - .1, (e - f) / 2 - .1)
            t = (y - top) / (end - top)
            # a cut corner may not go so deep that the body's own corner looks out
            lf, rf_, rb_, lb = (max(.03, min(c, m)) for m in (gi + gf - .03, gs + gf - .03, gs + gb - .03, gi + gb - .03))
            if box in ("rleg", "lleg"):
                lf, lb = min(lf, .25), min(lb, .25)
            pts = [(a, e - lb), (a, f + lf), (a + lf, f), (b - rf_, f), (b, f + rf_), (b, e - rb_), (b - rb_, e), (a + lb, e)]
            if wave:
                m = ((a + b) / 2, (f + e) / 2)
                pts = [(px + (px - m[0]) * wave(t, i), pz + (pz - m[1]) * wave(t, i)) for i, (px, pz) in enumerate(pts)]
            return y, t, pts
        rings = [ring(row, k) for k, row in enumerate(rows)]
        n = .55  # how much of a side the rounded corner takes in the picture
        # the sides' places round the picture: right, front, left, back
        cols = [("right", 0, 1, n, d - n), ("rf", 1, 2, d - n, d + n), ("front", 2, 3, d + n, d + w - n), ("fl", 3, 4, d + w - n, d + w + n),
                ("left", 4, 5, d + w + n, 2 * d + w - n), ("lb", 5, 6, 2 * d + w - n, 2 * d + w + n), ("back", 6, 7, 2 * d + w + n, 2 * d + 2 * w - n),
                ("br", 7, 0, 2 * d + 2 * w - n, 2 * d + 2 * w)]
        near = {"right": ("right",), "rf": ("right", "front"), "front": ("front",), "fl": ("front", "left"), "left": ("left",), "lb": ("left", "back"),
                "back": ("back",), "br": ("back", "right")}
        dark = self.solid(lining)

        def at(k, i):
            y, _, pts = rings[k]
            return (pts[i][0], y, pts[i][1])

        for name, i, j, ua, ub in cols:
            if not all(s in sides for s in near[name]):
                continue
            for k in range(len(rings) - 1):
                if opening and name in ("rf", "fl"):                     # wide open: the corner goes too
                    o = opening(rings[k + 1][1])
                    if name == "rf" and o[0] <= n or name == "fl" and o[1] >= w - n:
                        continue
                va, vb = v0 + d + rings[k][1] * h, v0 + d + rings[k + 1][1] * h
                if name == "front" and opening:
                    for left in (True, False):
                        pts, uvs = [], []
                        for kk, v in ((k, va), (k + 1, vb)):
                            o = opening(rings[kk][1])
                            p, q = np.array(at(kk, i)), np.array(at(kk, j))
                            f0, f1 = (d + n - d) / w, (w - n) / w           # the front's share between the corners
                            cut = o[0] / w if left else o[1] / w
                            s = min(1, max(0, (cut - f0) / (f1 - f0)))
                            m = p + (q - p) * s
                            um = u0 + d + n + (w - 2 * n) * s
                            pts.append((p, m) if left else (m, q))
                            uvs.append((u0 + d + n, um) if left else (um, u0 + d + w - n))
                        if abs(uvs[0][0] - uvs[0][1]) + abs(uvs[1][0] - uvs[1][1]) > .02:
                            self.quad(bone, [pts[0][0], pts[0][1], pts[1][1], pts[1][0]], [(uvs[0][0], va), (uvs[0][1], va), (uvs[1][1], vb), (uvs[1][0], vb)], rigid)
                            e0, e1 = (pts[0][1], pts[1][1]) if left else (pts[0][0], pts[1][0])  # its edge, folded in
                            back = np.array((0, 0, rim * 1.3))
                            self.face(bone, [e0, e0 + back, e1 + back, e1], dark, rigid)
                    continue
                self.quad(bone, [at(k, i), at(k, j), at(k + 1, j), at(k + 1, i)], (u0 + ua, va, u0 + ub, vb), rigid)
        if cap is not None:                                              # closed on top (a shoulder)
            y, _, pts = rings[0]
            top3 = [(px, y, pz) for px, pz in pts]
            a = self.solid(cap)
            for f in ([0, 1, 2, 7], [7, 2, 3, 6], [6, 3, 4, 5]):
                self.face(bone, [top3[i] for i in f], a, rigid)
        if inside:                                                       # the lining, seen from below
            def lin(k, i):
                y, _, pts = rings[k]
                cx, cz = sum(p[0] for p in pts) / 8, sum(p[1] for p in pts) / 8
                v = np.array((cx - pts[i][0], cz - pts[i][1]))
                v = v / (np.linalg.norm(v) + 1e-6) * .22
                return pts[i][0] + v[0], y, pts[i][1] + v[1]
            for k in range(max(0, len(rings) - 3), len(rings) - 1):
                for name, i, j, _, _ in cols:
                    if all(s in sides for s in near[name]) and not (name == "front" and opening):
                        self.face(bone, [lin(k, j), lin(k, i), lin(k + 1, i), lin(k + 1, j)], dark, rigid)
        if rim:
            for k in ((len(rings) - 1,) if cap is not None else (0, len(rings) - 1)):
                y, t, pts = rings[k]
                cx, cz = sum(p[0] for p in pts) / 8, sum(p[1] for p in pts) / 8
                for name, i, j, _, _ in cols:
                    if not all(s in sides for s in near[name]) or name == "front" and opening:
                        continue
                    def inn(p):
                        v = np.array((cx - p[0], cz - p[1]))
                        v = v / (np.linalg.norm(v) + 1e-6) * rim * 1.6
                        return p[0] + v[0], y, p[1] + v[1]
                    self.face(bone, [at(k, i), at(k, j), inn(pts[j]), inn(pts[i])], dark, rigid)

    def box(self, bone, centre, size, paint=None, turn=(0, 0, 0), bevel=.18, tone=1.0, ch=0, rigid="auto", faces=("front", "back", "left", "right", "top", "bottom")):
        """A small block with cut edges (a pouch, a buckle, a plate). paint(q) paints every face it is asked for (q.name)."""
        w, h, d = (s / 2 for s in size)
        rx, ry, rz = (math.radians(a) for a in turn)
        rot = self.turn(rx, ry, rz)
        c = np.array(centre, float)
        b = min(bevel, w * .9, h * .9, d * .9)
        if rigid == "auto":
            rigid = float(centre[1])

        def pt(x, y, z):
            return c + rot @ np.array((x, y, z))
        # each face: its corners, a little in from the block's edges, seen from outside
        F = {"front": [(-w + b, -h + b, -d), (w - b, -h + b, -d), (w - b, h - b, -d), (-w + b, h - b, -d)],
             "back": [(w - b, -h + b, d), (-w + b, -h + b, d), (-w + b, h - b, d), (w - b, h - b, d)],
             "left": [(w, -h + b, -d + b), (w, -h + b, d - b), (w, h - b, d - b), (w, h - b, -d + b)],
             "right": [(-w, -h + b, d - b), (-w, -h + b, -d + b), (-w, h - b, -d + b), (-w, h - b, d - b)],
             "top": [(-w + b, -h, d - b), (w - b, -h, d - b), (w - b, -h, -d + b), (-w + b, -h, -d + b)],
             "bottom": [(-w + b, h, -d + b), (w - b, h, -d + b), (w - b, h, d - b), (-w + b, h, d - b)]}
        dims = {"front": (2 * w, 2 * h), "back": (2 * w, 2 * h), "left": (2 * d, 2 * h), "right": (2 * d, 2 * h), "top": (2 * w, 2 * d), "bottom": (2 * w, 2 * d)}
        shade = {"front": 0, "left": .15, "right": .35, "back": .4, "top": -.45, "bottom": 1.3}
        for f in faces:
            if paint:
                at = self.patch(*dims[f], paint, name=f)
            else:
                at = self.solid(tone if isinstance(tone, str) else round(max(0, tone + shade[f]), 2), ch if not isinstance(tone, str) else "raw")
            self.face(bone, [pt(*p) for p in F[f]], at, rigid)
        def outward(q):
            m = np.array(q)
            return q if np.dot(-np.cross(m[2] - m[0], m[3] - m[1]), m.mean(0) - c) >= 0 else q[::-1]
        if b > .02:
            E = [("front", "left"), ("left", "back"), ("back", "right"), ("right", "front"), ("top", "front"), ("top", "back"), ("top", "left"), ("top", "right"),
                 ("bottom", "front"), ("bottom", "back"), ("bottom", "left"), ("bottom", "right")]
            for a, e in E:
                if a not in faces or e not in faces:
                    continue
                A, B = F[a], F[e]
                best = sorted(((np.linalg.norm(np.subtract(p, q)), i, j) for i, p in enumerate(A) for j, q in enumerate(B)))[:2]
                (_, i, j), (_, k, m) = best
                if a == "bottom":
                    t = 2.6
                else:
                    t = .25 if a == "top" else 1.7
                t = max(0, t + (tone - 1 if not isinstance(tone, str) else 0))
                at = self.solid(tone, "raw") if isinstance(tone, str) else self.solid(round(t, 2), ch)
                self.face(bone, outward([pt(*A[i]), pt(*A[k]), pt(*B[m]), pt(*B[j])]), at, rigid)

            for fx in ("left", "right"):                                    # the eight cut corners
                for fy in ("top", "bottom"):
                    for fz in ("front", "back"):
                        if not all(f in faces for f in (fx, fy, fz)):
                            continue
                        sx, sy, sz = (1 if fx == "left" else -1), (1 if fy == "bottom" else -1), (1 if fz == "back" else -1)
                        tri = [pt(sx * w, sy * (h - b), sz * (d - b)), pt(sx * (w - b), sy * h, sz * (d - b)), pt(sx * (w - b), sy * (h - b), sz * d)]
                        t = 2.4 if fy == "bottom" else .9
                        at = self.solid(tone, "raw") if isinstance(tone, str) else self.solid(round(max(0, t + tone - 1), 2), ch)
                        self.face(bone, outward([tri[0], tri[1], tri[2], tri[2]]), at, rigid)

    @staticmethod
    def turn(rx, ry, rz):
        cx, sx, cy, sy, cz, sz = math.cos(rx), math.sin(rx), math.cos(ry), math.sin(ry), math.cos(rz), math.sin(rz)
        X = np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])
        Y = np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]])
        Z = np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]])
        return Z @ Y @ X

    def tube(self, bone, pts, r, tone=1.0, ch=0, n=6, seg=None, taper=None, paint=None, rigid=None, closed=False):
        """A cord or a belt roll along a smooth line."""
        q = lk.spline(pts, seg or max(6, 4 * (len(pts) - 1)))
        m = len(q)
        d = np.gradient(q, axis=0)
        up = np.array((0.0, 1.0, .01))
        frames = []
        for t in d:
            t = unit(t)
            a = np.cross(up, t)
            if np.linalg.norm(a) < .2:
                a = np.cross((1.0, 0, 0), t)
            a = unit(a)
            frames.append((a, np.cross(t, a)))
        length = float(np.linalg.norm(np.diff(q, axis=0), axis=1).sum())
        if paint:
            at = self.patch(2 * math.pi * r, min(length, 30), paint)
        for i in range(m - 1):
            for k in range(n):
                P4 = []
                for (ii, kk) in ((i, k), (i, k + 1), (i + 1, k + 1), (i + 1, k)):
                    a = 2 * math.pi * kk / n
                    s = r * (taper(ii / (m - 1)) if taper else 1)
                    A, B = frames[ii]
                    P4.append(q[ii] + A * math.cos(a) * s + B * math.sin(a) * s)
                if paint:
                    u, v, w, h = at
                    self.quad(bone, P4, (u + w * k / n, v + h * i / (m - 1), u + w * (k + 1) / n, v + h * (i + 1) / (m - 1)), rigid)
                else:
                    out = (np.mean(P4, axis=0) - (q[i] + q[i + 1]) / 2)
                    lit = -out[1] / r * .8 - out[2] / r * .25
                    self.face(bone, P4, self.solid(tone, "raw") if isinstance(tone, str) else self.solid(round(max(0, tone - round(lit * 2) / 2 * .6), 2), ch), rigid)

    def sheet3(self, bone, grid, paint, size, rigid=None, thick=0.0, lining=2.6):
        """A piece of cloth through a grid of points (rows of points, seen from outside from the left), painted on one picture."""
        g = np.array(grid, float)
        R, C = g.shape[:2]
        u, v, w, h = self.patch(size[0], size[1], paint)
        e = .05
        for i in range(R - 1):
            for j in range(C - 1):
                self.quad(bone, [g[i, j], g[i, j + 1], g[i + 1, j + 1], g[i + 1, j]],
                          (u + e + (w - 2 * e) * j / (C - 1), v + e + (h - 2 * e) * i / (R - 1), u + e + (w - 2 * e) * (j + 1) / (C - 1), v + e + (h - 2 * e) * (i + 1) / (R - 1)), rigid)
        if thick:
            dark = self.solid(lining)
            nrm = unit(np.cross(g[0, -1] - g[0, 0], g[-1, 0] - g[0, 0])) * thick
            edge = [g[0, j] for j in range(C)] + [g[i, -1] for i in range(1, R)] + [g[-1, j] for j in range(C - 2, -1, -1)] + [g[i, 0] for i in range(R - 2, -1, -1)]
            for a, b in zip(edge, edge[1:]):
                self.face(bone, [a, b, b + nrm, a + nrm], dark, rigid)

    def cloth(self, kind, size, paint, lining=2.6, inside=None, **data):
        """
        Cloth that hangs and moves with the wearer: cape, skirt, sleeves, collar, hat (gear/Drapes has their numbers). It is painted as seen
        from outside, left to right: a cape from their left shoulder to the right; a skirt from their left side over the back (a quarter of
        the way) and the right side to the front (three quarters).
        """
        w, h = (math.ceil(k * P) / P for k in size)
        sheets = {}
        for c in CHANNELS:
            sheets[c] = Sheet()
            sheets[c].a = np.zeros((round(h * P), round(2 * w * P), 4), np.float32)
        q = Quad4([Patch(sheets[c], 0, 0, w, h, name="back") for c in CHANNELS])
        paint(q)
        q.done()
        q = Quad4([Patch(sheets[c], w, 0, w, h, name="inside") for c in CHANNELS])
        if inside:
            inside(q)
        else:
            q[0].fill(lining)
            for i in range(int(w / 2.2)):
                x = 1 + 2.2 * i
                q[0].stroke([(x, h * .1), (x + .3, h * .5), (x, h)], .05, .12, lining + .7, .4)
        q.done()
        self.cloths.append((dict({"type": kind}, **data), sheets))

    # ------------------------------------------------------------ writing it down

    @staticmethod
    def picture(a, path):
        a = np.clip(np.round(a), 0, 255).astype(np.uint8)
        a[a[..., 3] < 6] = 0
        if not a[..., 3].any():
            if os.path.exists(path):
                os.remove(path)
            return False
        os.makedirs(os.path.dirname(path), exist_ok=True)
        Image.fromarray(a, "RGBA").save(path, optimize=True)
        return True

    def crests(self):
        """Where a crest can be sewn on: [0 back, 1 chest, 2 shoulders; the picture; left, top, wide, high], in its model pixels."""
        out = []
        for n, (data, _) in enumerate(self.cloths):
            if data["type"] == "cape":
                w = data["width"]
                out.append([0, "d%d" % n, w / 2 - 2.4, 4.0, 4.8, 4.8])

        def spot(where, box, side, x, y, w):
            if box in self.first:
                u0, v0, a, b = self.first[box]
                if a > y or b < y + w * .8:
                    return
                k = 12 / (b - a)
                out.append([where, "m", u0 + side + x, round(v0 + (y - a) * k, 3), w, round(w * k, 3)])
            elif self.uses_skin:
                u, v, _, _, d = lk.BOXES[box]
                out.append([where, "s", u + side + x, v + d + y, w, w])
        if not out:
            spot(0, "body", 16, 2.1, 1.9, 3.8)
        spot(1, "body", 4, 5.0, 2.6, 1.9)
        spot(2, "larm", 8, .8, 1.2, 2.4)
        return out

    def used(self):
        """Wear and tear on everything painted (raw.py)."""
        import zlib
        seed = zlib.crc32(self.id.split("_tilt")[0].encode())
        stuff = self.more.pop("stuff", None) or ("hard" if self.id.startswith(HARD) else "cloth")
        if self.uses_skin:
            h = np.full((64 * P, 64 * P), 6, np.float32)
            for box, (u, v, w, tall, d) in lk.BOXES.items():
                if box != "head":
                    h[(v + d) * P:(v + d + tall) * P, u * P:(u + 2 * (w + d)) * P] = (np.arange(tall * P) / P + (12 if "leg" in box else 0))[:, None]
            raw.weather({c: self.skin[c].a for c in CHANNELS}, seed, stuff, h)
        if self.uses_mesh:
            a = {c: self.sheet[c].a for c in CHANNELS}
            raw.weather(a, seed + 1, stuff, raw.heights(self.quads, *a[0].shape[:2], WIDE, HIGH))
        for n, (data, sheets) in enumerate(self.cloths):
            a = {c: sheets[c].a for c in CHANNELS}
            top = 6 + data.get("top", 3) if data["type"] == "skirt" else 0
            raw.weather(a, seed + 2 + n, stuff, np.linspace(top, top + data.get("length", 12), a[0].shape[0])[:, None] * np.ones((1, a[0].shape[1])))

    def write(self):
        self.used()
        skin = [str(c) for c in CHANNELS if self.picture(self.skin[c].a, os.path.join(TEX, "%s_s%s.png" % (self.id, str(c)[0])))]
        mesh = [str(c) for c in CHANNELS if self.picture(self.sheet[c].a if self.uses_mesh else np.zeros((8, 8, 4)), os.path.join(TEX, "%s_m%s.png" % (self.id, str(c)[0])))]
        o = {"slot": self.slot, "colours": self.colours, "skin": [c[0] for c in skin]}
        if self.sleeve is not None:
            o["sleeve"] = self.sleeve
        if self.leg is not None:
            o["leg"] = self.leg
        if self.hides:
            o["hides"] = list(self.hides)
        o.update(self.more)
        if self.slot in ("under", "top", "cloak", "armor_chest") and "crests" not in o:
            o["crests"] = self.crests()
        if self.cloths:
            o["drapes"], o["drape"] = [], []
            for n, (data, sheets) in enumerate(self.cloths):
                on = [str(c)[0] for c in CHANNELS if self.picture(sheets[c].a, os.path.join(TEX, "%s_d%d%s.png" % (self.id, n, str(c)[0])))]
                o["drapes"].append(dict(data, paint=n))
                o["drape"].append("".join(on))
        path = os.path.join(DATA, "mesh", self.id + ".json")
        if self.uses_mesh:
            o["mesh"] = [c[0] for c in mesh]
            parts = {}
            for bone, rigid, pts, uv in self.quads:
                part = parts.setdefault((bone, rigid), ([], []))
                part[0].extend(round(c, 3) for p in pts for c in p)
                part[1].extend(round(c / (WIDE if k % 2 == 0 else HIGH), 5) for k, c in enumerate(x for t in uv for x in t))
            os.makedirs(os.path.dirname(path), exist_ok=True)
            with open(path, "w") as f:
                json.dump({"parts": [dict({"bone": b, "p": p, "t": t}, **({} if r is None else {"rigid": round(r, 2)})) for (b, r), (p, t) in parts.items()]}, f, separators=(",", ":"))
        elif os.path.exists(path):
            os.remove(path)
        return o


def make(job):
    gid, build = job
    g = Garment.ALL[gid]
    build = g.more.pop("build", None)
    if build:
        build(g)
    return gid, g.write(), len(g.quads)


def write_all(only=()):
    os.makedirs(DATA, exist_ok=True)
    index = os.path.join(DATA, "wardrobe.json")
    old = json.load(open(index)) if os.path.exists(index) and only else {}
    jobs = [(gid, None) for gid in Garment.ALL if not only or gid not in old or any(gid.startswith(o) for o in only)]
    with multiprocessing.get_context("fork").Pool(4) as pool:
        made = {gid: o for gid, o, quads in pool.imap(make, jobs)}
    out = {gid: made.get(gid) or old[gid] for gid in Garment.ALL}
    keep = {f for gid in out for f in os.listdir(TEX) if f[:-4].rsplit("_", 1)[0] == gid}
    for f in os.listdir(TEX):                                            # what an earlier run left
        if f not in keep:
            os.remove(os.path.join(TEX, f))
    for f in os.listdir(os.path.join(DATA, "mesh")):
        if "mesh" not in out.get(f[:-5], {}):
            os.remove(os.path.join(DATA, "mesh", f))
    print(len(out), "garments,", len(made), "made")
    with open(index, "w") as f:
        json.dump(out, f, indent=1)
        f.write("\n")
