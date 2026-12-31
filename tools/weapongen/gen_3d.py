#!/usr/bin/env python3
"""Weapons in three dimensions at their real sizes (docs/WAVE_WARDROBE.md): python3 tools/weapongen/gen_3d.py [names...]

Each weapon is an OBJ (models/item/3d/<name>.obj, .mtl) with its own painted picture (textures/item/3d/<name>.png), and its item model
shows it in the hand, on the ground and on the body; the inventory keeps the drawn icon. Shapes are built with tools/wear/wear_kit.py.

Coordinates while drawing: 16 units are a metre, y runs DOWN: the grip's middle is 0, the tip is far below zero (up). The blade lies in the
x-y plane: its edge looks to +x, its spine to -x, z is its thickness.
"""
import contextlib
import json
import os
import sys

import numpy as np

sys.path.insert(0, os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "wear"))
import wear_kit as wk  # noqa: E402
from wear_kit import CHANNELS, P, Garment, Patch, Quad4, Sheet  # noqa: E402

import gen_look as gl  # noqa: E402

A = os.path.join(wk.ROOT, "src/main/resources/assets/noirm")
ALL = {}
# Anime sizes: the drawings are true to life, and true to life looks tiny on a body made of blocks (the owner, 2026-12-30: "the sword looks tiny").
GROW = {"kubikiribocho": 1.25, "samehada": 1.28, "nodachi": 1.25, "sheath_long": 1.25, "star_nodachi": 1.25, "yari": 1.12, "bo_staff": 1.12, "scythe": 1.22, "hiramekarei": 1.2,
        "shibuki": 1.22, "kabutowari": 1.25, "nuibari": 1.15, "war_fan": 1.2, "giant_fan": 1.0, "giant_fan_closed": 1.1, "bow": 1.15, "gun": 1.2, "kunai": 1.5,
        "explosive_kunai": 1.5, "hiraishin_kunai": 1.5, "shuriken": 1.6, "senbon": 1.4, "fuma_shuriken": 1.25, "fuma_shuriken_folded": 1.25, "arrest_rope": 1.2,
        "golden_rope": 1.2, "crimson_gourd": 1.1, "smoke_bomb": 1.2, "flash_bomb": 1.2, "weapon_scroll": 1.3, "ninja_wire": 1.2, "smith_hammer": 1.3, "banana_fan": 1.3, "totsuka": 1.25, "tekko_kagi": 1.25, "tonfa": 1.25}


class Weapon(Garment):
    def __init__(self, name, icon=None, grow=None, tilt=10, texel=1.0):
        """texel: picture sizes are shrunk by this (big weapons need less). grow: how much larger than drawn it is made (GROW)."""
        super().__init__(name, "", [])
        Garment.ALL.pop(name)
        self.icon, self.tilt, self.k = icon or "noirm:item/" + name, tilt, texel
        self.grow = grow or GROW.get(name, 1.4)
        self.shelf = [0.0, 0.0, 0.0]
        self.waiting = []
        ALL[name] = self

    def patch(self, w, h, paint, name="front"):
        w, h = max(.25, w * self.k), max(.25, h * self.k)
        y, x, tall = self.shelf
        if x + w > wk.WIDE:
            y, x, tall = y + tall + .25, 0.0, 0.0
        if y + h > wk.HIGH:
            raise SystemExit("%s: its picture is full" % self.id)
        at = (np.ceil(x * P) / P, np.ceil(y * P) / P, w, h)
        self.shelf = [y, at[0] + w + .25, max(tall, h)]
        q = Quad4([Patch(self.sheet[c], *at, name=name) for c in CHANNELS])
        paint(q)
        q.done()
        return at

    # ------------------------------------------------------------ shapes

    def plate(self, contour, thick, paint, breaks=(), holes=(), wall="#4a4f59", size=None):
        """
        A flat thing cut out of sheet: contour [(x, y)...] going round, thick(x): how thick it is there, breaks: where the thickness turns.
        paint(q): q's units are the thing's own, from its top left corner.
        """
        pts = np.array(contour, float)
        lo, hi = pts.min(0), pts.max(0)
        w, h = hi - lo

        at = self.patch(w, h, paint)
        loops = [np.array(c, float) for c in (contour, *holes)]
        edges = [(tuple(p), tuple(q)) for c in loops for p, q in zip(c, np.roll(c, -1, 0)) if abs(p[1] - q[1]) > 1e-6]
        ys = {round(float(y), 5) for c in loops for y in c[:, 1]}
        for p, q in edges:                                                # and where an edge crosses a break of the thickness
            for b in breaks:
                if (p[0] - b) * (q[0] - b) < 0:
                    ys.add(round(p[1] + (q[1] - p[1]) * (b - p[0]) / (q[0] - p[0]), 5))
        ys = sorted(ys)

        def uv(x, y):
            return at[0] + (x - lo[0]) / w * at[2], at[1] + (y - lo[1]) / h * at[3]
        for ya, yb in zip(ys, ys[1:]):
            if yb - ya < 1e-4:
                continue
            mid, cross = (ya + yb) / 2, []
            for p, q in edges:
                if min(p[1], q[1]) < mid < max(p[1], q[1]):
                    cross.append(tuple(p[0] + (q[0] - p[0]) * (y - p[1]) / (q[1] - p[1]) for y in (mid, ya, yb)))
            cross.sort()
            for (ml, la, lb), (mr, ra, rb) in zip(cross[::2], cross[1::2]):
                line = [(la, lb)] + [(b, b) for b in sorted(breaks) if ml < b < mr] + [(ra, rb)]
                for (xa, xb), (za, zb) in zip(line, line[1:]):
                    f = [(xa, ya), (za, ya), (zb, yb), (xb, yb)]
                    self.quad("w", [(x, y, -thick(x) / 2) for x, y in f], [uv(*c) for c in f])
                    g = [f[1], f[0], f[3], f[2]]
                    self.quad("w", [(x, y, thick(x) / 2) for x, y in g], [uv(*c) for c in g])
        for loop, sign in [(contour, 1)] + [(hole, -1) for hole in holes]:
            loop = np.array(loop, float)
            area = np.sum(loop[:, 0] * np.roll(loop[:, 1], -1) - np.roll(loop[:, 0], -1) * loop[:, 1])
            if (area > 0) != (sign > 0):
                loop = loop[::-1]
            for p, q in zip(loop, np.roll(loop, -1, 0)):
                n = np.array((q[1] - p[1], p[0] - q[0]))
                n = n / (np.linalg.norm(n) + 1e-9)
                lit = -n[1] * .6 - n[0] * .3
                tp, tq = thick(p[0]) / 2, thick(q[0]) / 2
                self.face("w", [(p[0], p[1], tp), (p[0], p[1], -tp), (q[0], q[1], -tq), (q[0], q[1], tq)][::-1], self.solid(shade(wall, 1 + lit * .5), "raw"))

    def loft(self, rows, paints, n=None):
        """
        A blade that may curve: rows of (y, [(x, z), ...]) round the outline of its cross-section (seen from its butt), all with as many corners.
        paints: one paint per side of the section (or a colour); its picture is the side's width by the blade's length.
        """
        rows = [(y, np.array(p, float)) for y, p in rows]
        m = len(rows[0][1])
        run = np.concatenate([[0], np.cumsum([np.hypot(b[0] - a[0], (b[1] - a[1]).mean(0)[0]) for a, b in zip(rows, rows[1:])])])
        for i in range(m):
            j = (i + 1) % m
            wide = max(np.linalg.norm(p[j] - p[i]) for _, p in rows)
            paint = paints[i % len(paints)]
            at = self.solid(paint, "raw") if isinstance(paint, str) else self.patch(wide, run[-1], paint)
            for k, ((ya, a), (yb, b)) in enumerate(zip(rows, rows[1:])):
                quad = [(a[i][0], ya, a[i][1]), (a[j][0], ya, a[j][1]), (b[j][0], yb, b[j][1]), (b[i][0], yb, b[i][1])]
                if isinstance(paint, str):
                    self.face("w", quad, at)
                else:
                    u, v, w, h = at
                    va, vb = v + h * run[k] / run[-1], v + h * run[k + 1] / run[-1]
                    wa, wb = np.linalg.norm(a[j] - a[i]) / wide * w, np.linalg.norm(b[j] - b[i]) / wide * w
                    self.quad("w", quad, [(u, va), (u + wa, va), (u + wb, vb), (u, vb)])
        for (y, p), up in ((rows[0], True), (rows[-1], False)):
            if np.ptp(p, 0).max() < .15:
                continue
            c = p.mean(0)
            for i in range(m):
                a, b = p[i], p[(i + 1) % m]
                q = [(c[0], y, c[1]), (c[0], y, c[1]), (b[0], y, b[1]), (a[0], y, a[1])]
                self.face("w", q if up else q[::-1], self.solid(paints[0] if isinstance(paints[0], str) else "#3a3d46", "raw"))

    def rod(self, y0, y1, r, paint, rx=None, n=8, x=0.0, taper=1.0):
        """A round grip or shaft from y0 (upper) to y1, painted once around."""
        rx = rx or r
        a = np.linspace(0, 2 * np.pi, n + 1)[:-1] + np.pi / n
        ring = [(x + rx * np.cos(t), r * np.sin(t)) for t in a]
        part = getattr(paint, "part", None) or "w"
        around = 2 * np.pi * (r + rx) / 2
        at = self.patch(around, abs(y1 - y0), paint) if not isinstance(paint, str) else self.solid(paint, "raw")
        for i in range(n):
            j = (i + 1) % n
            A_, B = ring[i], ring[j]
            t = taper
            quad = [(A_[0], y0, A_[1]), (B[0], y0, B[1]), (x + (B[0] - x) * t, y1, B[1] * t), (x + (A_[0] - x) * t, y1, A_[1] * t)]
            u, v, w, h = at
            if isinstance(paint, str):
                self.face(part, quad, at)
            else:
                self.quad(part, quad, (u + w * i / n, v, u + w * (i + 1) / n, v + h))
        for y, up in ((y0, True), (y1, False)):
            k = 1 if up else taper
            for i in range(0, n - 2, 2):
                f = [ring[0], ring[i + 1], ring[i + 2], ring[(i + 3) % n] if i + 3 < n else ring[0]]
                f = [(x + (px - x) * k, y, pz * k) for px, pz in f]
                self.face("w", f if up else f[::-1], self.solid(paint if isinstance(paint, str) else "#23252c", "raw"))

    @contextlib.contextmanager
    def dyes(self, part):
        """What is made in here is the weapon's guard or cord: a smith can give it another colour."""
        kept, n = self.solids, len(self.quads)
        self.solids = {}
        yield
        self.solids = kept
        self.quads[n:] = [(part, *q[1:]) if q[0] == "w" else q for q in self.quads[n:]]

    # ------------------------------------------------------------ files

    def write3d(self):
        import zlib
        name = self.id
        if getattr(self, "stuff", "steel"):                                  # stones are painted rough already (lifts.py)
            wk.raw.weather({"raw": self.sheet["raw"].a}, zlib.crc32(name.encode()), "steel")
        a = self.sheet["raw"].a
        used = int(np.ceil((self.shelf[0] + self.shelf[2]) * P / 64.0) * 64)
        a = a[:used]
        xs = np.nonzero(a[..., 3].any(0))[0].max() + 1
        wide = int(np.ceil(xs / 64.0) * 64)
        a = a[:, :wide]
        # colours bleed under the see-through part so no dark seam shows when it is drawn small
        self.picture(a, os.path.join(A, "textures/item/3d", name + ".png"))
        sx, sy = wk.WIDE * P / wide, wk.HIGH * P / used
        v, vt, vn, f = [], [], [], []
        for bone, _, pts, uv in self.quads:
            p = np.array(pts)
            n = np.cross(p[2] - p[0], p[3] - p[1])
            n = -n / (np.linalg.norm(n) + 1e-9)
            vn.append((n[0], -n[1], -n[2]))
            idx = []
            for q, t in zip(pts, uv):
                g = self.grow / 16
                v.append((q[0] * g + .5, -q[1] * g + .5, -q[2] * g + .5))
                vt.append((t[0] / wk.WIDE * sx, 1 - t[1] / wk.HIGH * sy))
                idx.append("%d/%d/%d" % (len(v), len(vt), len(vn)))
            f.append("f " + " ".join(idx[::-1]))
        d = os.path.join(A, "models/item/3d")
        os.makedirs(d, exist_ok=True)

        def obj(id_, parts):
            with open(os.path.join(d, id_ + ".obj"), "w") as o:
                o.write("mtllib %s.mtl\no weapon\nusemtl skin\n" % id_)
                for t, rows in (("v", v), ("vt", vt), ("vn", vn)):
                    o.writelines("%s %s\n" % (t, " ".join("%.5f" % c for c in r)) for r in rows)
                for part in parts:
                    o.write("usemtl %s\n" % ("skin" if part == "w" else part))
                    o.write("\n".join(l for l, q in zip(f, self.quads) if len(parts) == 1 or q[0] == part) + "\n")
            with open(os.path.join(d, id_ + ".mtl"), "w") as o:
                for part in parts:
                    o.write("newmtl %s\nKd 1 1 1\nmap_Kd noirm:item/3d/%s\n" % ("skin" if part == "w" else part, id_))
                    if part != "w":
                        o.write("forge_TintIndex %d\n" % PARTS_DYED.index(part))
        obj(name, ["w"])
        dyed = [p for p in PARTS_DYED if any(q[0] == p for q in self.quads)]
        self.dyed = len(dyed) > 1
        if self.dyed:                                                     # the same weapon with its wrap, guard and cord bleached, for the smith's dyes
            b = a.astype(float)
            for part in dyed[1:]:
                mask = np.zeros(b.shape[:2], bool)
                for q in self.quads:
                    if q[0] == part:
                        t = np.array(q[3])
                        x0, y0 = np.floor(t.min(0) * P).astype(int)
                        x1, y1 = np.ceil(t.max(0) * P).astype(int)
                        mask[max(0, y0 - 1):y1 + 1, max(0, x0 - 1):x1 + 1] = True
                mask &= b[..., 3] > 0
                light = b[mask][:, :3].max(1)
                top = np.percentile(light, 80)
                b[mask, :3] = np.clip(light / max(top, 1) * 225, 0, 255)[:, None]
            self.picture(b.astype(a.dtype), os.path.join(A, "textures/item/3d", name + "_dyed.png"))
            obj(name + "_dyed", dyed)
        solid = {"loader": "forge:obj", "model": "noirm:models/item/3d/%s.obj" % name, "flip_v": True, "render_type": "minecraft:cutout",
                 "textures": {"particle": "noirm:item/3d/" + name}}
        s = round(1 / .9375, 3)
        solid["display"] = {
            "thirdperson_righthand": {"rotation": [0, -90, self.tilt], "translation": [0, -1.33, 1.44], "scale": [s, s, s]},
            "thirdperson_lefthand": {"rotation": [0, 90, -self.tilt], "translation": [0, -1.33, 1.44], "scale": [s, s, s]},
            "firstperson_righthand": {"rotation": [0, -90, 15], "translation": [1.13, .2, 1.13], "scale": [.8, .8, .8]},
            "firstperson_lefthand": {"rotation": [0, 90, -15], "translation": [1.13, .2, 1.13], "scale": [.8, .8, .8]},
            "ground": {"rotation": [90, 0, 45], "translation": [0, 1, 0], "scale": [.8, .8, .8]},
        }
        with open(os.path.join(d, name + ".json"), "w") as o:
            json.dump(solid, o, indent=1)
        if self.dyed:
            with open(os.path.join(d, name + "_dyed.json"), "w") as o:
                json.dump(solid | {"model": "noirm:models/item/3d/%s_dyed.obj" % name, "textures": {"particle": "noirm:item/3d/%s_dyed" % name}}, o, indent=1)
        print("%-18s %4d quads, %d x %d" % (name, len(self.quads), wide, used))


PARTS_DYED = ["w", "wrap", "guard", "cord"]                              # their tint numbers in the model


def shade(c, k):
    v = [int(c[i:i + 2], 16) for i in (1, 3, 5)]
    v = [max(0, min(255, int(round(x * k if k <= 1 else 255 - (255 - x) * max(0, 2 - k))))) for x in v]
    return "#%02x%02x%02x" % tuple(v)


def weapon(name, **more):
    def add(fn):
        w = Weapon(name, **more)
        w.build = fn
        return w
    return add


# ------------------------------------------------------------------ surfaces

STEEL = ("#eef2f6", "#c3cad4", "#959dab", "#5f6674", "#2c2f38")
DARKSTEEL = ("#8e95a3", "#626977", "#474d59", "#30343d", "#17191e")
GOLD = ("#ffe9a6", "#d9ab4a", "#a87a2c", "#6d4c1b", "#2f200c")
CLOTHW = ("#f7f1e3", "#e4dac4", "#bfb299", "#8c7f69", "#3b342a")


def grip(cloth, skin="#e6e0d2", step=1.0):
    """The crossed cord of a sword's handle, the ray skin showing in diamonds."""
    a, b, c, d, e = cloth

    def paint(q):
        r = q["raw"]
        r.fill(skin)
        for i in np.arange(0, r.h, .16):
            r.stroke([(0, i), (r.w, i)], .02, .02, shade(skin, .86), .05)
        n = 4
        half = r.w / n
        for i in range(-n, int(r.h / step) + n):
            for s in (1, -1):
                y = i * step
                p = [(0, y), (r.w, y + s * step * n / 1.0)]
                r.stroke(p, .66 * step, .66 * step, e, .66 * step)
                r.stroke(p, .5 * step, .5 * step, b if s > 0 else c, .5 * step)
                r.stroke([(p[0][0], p[0][1] - .12 * step), (p[1][0], p[1][1] - .12 * step)], .1, .1, a if s > 0 else b, .1)
    paint.part = "wrap"
    return paint


def wound(cloth, step=.8, slope=.5, seed=3):
    """Strips of bandage wound around."""
    a, b, c, d, e = cloth

    def paint(q):
        r = q["raw"]
        rng = np.random.default_rng(seed)
        r.fill(b)
        y = -slope - step
        while y < r.h + slope + step:
            s = slope + rng.uniform(-.12, .12)
            j = rng.uniform(-.1, .1)
            r.stroke([(-.1, y + s + j), (r.w / 2, y + j), (r.w + .1, y - s + j)], .18, .18, d, .2)
            r.stroke([(-.1, y + s + j + .28), (r.w / 2, y + j + .28), (r.w + .1, y - s + j + .28)], .26, .26, a, .3)
            r.stroke([(-.1, y + s + j - .22), (r.w / 2, y + j - .22), (r.w + .1, y - s + j - .22)], .16, .16, c, .2)
            y += step
    paint.part = "wrap"
    return paint


def metal(m, along=True):
    def paint(q):
        r = q["raw"]
        r.fill(m[1])
        r.rect(0, 0, r.w * .3, r.h, m[2])
        r.rect(r.w * .5, 0, r.w * .14, r.h, m[0])
        r.rect(r.w * .8, 0, r.w * .2, r.h, m[2])
        r.rect(0, r.h - .12, r.w, .12, m[3])
    return paint


# ------------------------------------------------------------------ the first four

@weapon("kunai", tilt=20)
def _(w):
    """A leaf of black iron, a wound grip, a ring. 40 cm."""
    m = DARKSTEEL
    rows = [(-1.35, .3), (-1.7, 1.0), (-2.3, 1.15), (-5.1, .04)]

    def flat(left):
        def paint(q):
            r = q["raw"]
            r.fill(m[2] if left else m[1])
            r.rect(0, 0, r.w, .1, m[4])
            r.stroke([((.98 if left else .05) * r.w, 0), ((.98 if left else .05) * r.w, r.h)], .1, .1, m[0], .1)
            r.poly([(0, 0), (.16, 0), (.16, r.h), (0, r.h)] if left else [(r.w - .2, 0), (r.w, 0), (r.w, r.h), (r.w - .2, r.h)], STEEL[1])
        return paint
    w.loft([(y, [(-x, 0), (0, -.28 if x > .1 else -.02), (x, 0), (0, .28 if x > .1 else .02)]) for y, x in rows[::-1]], [flat(True), flat(False)])
    w.rod(-1.45, 1.05, .27, wound(CLOTHW, .55, .3), n=6)
    w.rod(-1.6, -1.3, .36, m[2], n=6)
    a = np.linspace(-np.pi / 2, 1.5 * np.pi, 13)
    w.tube("w", [(.52 * np.cos(t), 1.6 + .52 * np.sin(t), 0) for t in a], .15, tone=m[2], n=6, seg=16)


def sword(w, length, hilt, wide, curve, cord, guard, steel=STEEL, straight=False, tsuba=1.45, square=False):
    """A single-edged sword. length: the blade, hilt: the handle, curve: how far the tip bends back."""
    top = -hilt * .42
    end = top - length
    a, b, c, d, e = steel
    rows = []
    for i, t in enumerate(np.linspace(0, 1, 11)):
        k = 1 if t < .9 else 1 - ((t - .9) / .1) ** 1.6
        x = -curve * t * t                                                # the spine
        half = wide * (1 - .18 * t)
        edge = x + half * max(.02, k)
        rows.append((top - length * t, [(x, .20), (x, -.20), (x + (edge - x) * .55, -.24 * max(.1, k)), (edge, 0), (x + (edge - x) * .55, .24 * max(.1, k))]))

    def back(q):
        q["raw"].fill(d)
        q["raw"].rect(0, 0, q["raw"].w * .4, q["raw"].h, c)

    def flat(s):
        def paint(q):
            r = q["raw"]
            r.fill(b)
            x = (lambda v: v) if s < 0 else (lambda v: r.w - v)
            r.poly([(x(0), 0), (x(r.w * .5), 0), (x(r.w * .36), r.h * .5), (x(r.w * .5), r.h), (x(0), r.h)], c)
            r.stroke([(x(r.w * .8), 0), (x(r.w * .8), r.h)], .07, .07, a, .09)
            r.stroke([(x(r.w * .32), r.h * .12), (x(r.w * .32), r.h * .96)], .05, .05, d, .1)
        return paint

    def bevel(s):
        def paint(q):
            r = q["raw"]
            r.fill(b)
            x = (lambda v: v) if s < 0 else (lambda v: r.w - v)
            n = 16
            wave = [(x(r.w * (.42 + .17 * np.sin(i * 2.2) + .06 * np.sin(i * 5.1))), r.h * i / n) for i in range(n + 1)]
            r.poly([(x(0), 0)] + wave + [(x(0), r.h)], c)
            r.poly(wave + [(x(r.w), r.h), (x(r.w), 0)], a)
            for p, q2 in zip(wave, wave[1:]):
                r.stroke([p, q2], .05, .05, "#ffffff", .06)
        return paint
    # sections run spine, near face, near edge, far edge, far face; the order must turn the way the loft expects
    w.loft([(y, p) for y, p in rows][::-1], [back, flat(-1), bevel(-1), bevel(1), flat(1)])
    w.rod(top - .42, top + .02, .3, GOLD[2], rx=wide * .62, x=wide * .45, n=8)
    with w.dyes("guard"):
        guard(w, top, wide * .42, tsuba, square)
    w.rod(top + .3, top + .3 + hilt * .93, .36, grip(cord), rx=.5, x=wide * .3, n=8)
    w.rod(top + .3 + hilt * .93, top + .55 + hilt * .93, .4, GOLD[2], rx=.54, x=wide * .3, n=8)


def round_guard(w, y, x, r, square=False):
    n = 4 if square else 12
    a = np.linspace(0, 2 * np.pi, n + 1)[:-1] + np.pi / n

    def paint(q):
        q["raw"].fill(GOLD[2])
    k = 1.25 if square else 1
    ring = [(x + r * k * np.cos(t), r * k * .92 * np.sin(t)) for t in a]
    w.loft([(y, ring), (y + .3, ring)], [GOLD[3]])
    for yy, up in ((y, True), (y + .3, False)):                            # the faces, a little brighter, with a rim
        c = np.array([(p[0], yy + (-.02 if up else .02), p[1]) for p in ring])
        m = np.array((x, yy + (-.02 if up else .02), 0))
        for i in range(n):
            p, q = c[i], c[(i + 1) % n]
            for s0, s1, t in ((1, .8, GOLD[1]), (.8, .0, GOLD[3])):
                f = [m + (p - m) * s1, m + (q - m) * s1, m + (q - m) * s0, m + (p - m) * s0]
                w.face("w", f if up else f[::-1], w.solid(t, "raw"))


NAVY = ("#5d74b8", "#34498a", "#263667", "#19234a", "#0c1024")
RED = ("#ef7a63", "#c03a2e", "#8e2622", "#5b1719", "#26090b")
BLACK = ("#5b5f6d", "#33363f", "#24262e", "#17181d", "#08080a")


@weapon("katana")
def _(w):
    """1.05 m, a slow curve, a wave along the edge."""
    sword(w, 11.6, 4.3, .92, 1.0, NAVY, round_guard)


@weapon("katana_sheath", icon="noirm:item/katana")
def _(w):
    """Its sheath, as worn: the same curve, black lacquer, a tied cord."""
    top, length, wide, curve = -4.3 * .42, 12.0, .92, 1.05
    rows = []
    for t in np.linspace(0, 1, 9):
        x = -curve * t * t + wide * .42
        a = np.linspace(0, 2 * np.pi, 9)[:-1] + np.pi / 8
        k = 1 if t < .97 else .8
        rows.append((top - length * t, [(x + .66 * k * np.cos(s), .4 * k * np.sin(s)) for s in a]))
    c = ("#3b3e49", "#1b1c23", "#101116")

    def lacquer(i):
        def paint(q):
            r = q["raw"]
            r.fill((c[1], c[1], c[2], c[2], c[2], c[2], c[1], c[0])[i])
            if i in (0, 7):
                r.stroke([(r.w / 2, .4), (r.w / 2, r.h - .5)], .05, .05, "#7a8093", .1)
            r.rect(0, r.h - .5, r.w, .5, GOLD[2])
            r.rect(0, 0, r.w, .7, GOLD[2])
            r.rect(0, r.h - 3.4, r.w, .9, RED[1])
            r.rect(0, r.h - 3.4, r.w, .14, RED[0])
            r.rect(0, r.h - 2.62, r.w, .14, RED[3])
        return paint
    w.loft(rows[::-1], [lacquer(i) for i in range(8)])
    x = wide * .42 - .05
    w.tube("cord", [(x + .5, top - 2.4, .4), (x + 1.3, top - 3.4, .6), (x + 1.0, top - 5.2, .7), (x + .4, top - 6.2, .5)], .13, tone=RED[1], n=5)


def arc(cx, cy, r, a0, a1, n, ry=None):
    return [(cx + r * np.cos(a), cy + (ry or r) * np.sin(a)) for a in np.linspace(a0, a1, n)]


@weapon("kubikiribocho", texel=1.0, tilt=6)
def _(w):
    """The executioner's cleaver: 2.1 m, a round window near the tip and a half moon bitten out of its edge by the guard."""
    a, b, c, d, e = STEEL
    x0, x1, top, tip = -2.6, 2.9, -4.2, -27.5
    moon = arc(x1 + .15, top - 3.1, 1.75, np.pi / 2, 3 * np.pi / 2, 10)
    contour = [(x0, top), (-.6, top), (-.6, top + .2), (.9, top + .2), (.9, top), (x1, top)] + moon + [(x1, tip + 4.4), (x1 - .5, tip + 3.2), (x0 + .15, tip)]
    hole = arc(.1, tip + 6.9, 1.35, 0, 2 * np.pi * 19 / 20, 20)

    def thick(x):
        return .95 if x < 1.3 else .95 + (x - 1.3) / (x1 - 1.3) * (.10 - .95)

    def paint(q):
        r, k = q["raw"], w.k
        W, H = (x1 - x0) * k, (top + .2 - tip) * k
        r.fill(b)
        r.rect(0, 0, .55 * k, H, c)                                               # the spine's own band
        r.rect(.55 * k, 0, .12, H, d)
        r.poly([(1.2 * k, H), (2.9 * k, H), (2.2 * k, H * .55), (3.1 * k, H * .1), (1.6 * k, 0), (.67 * k, 0), (.67 * k, H)], c)
        r.poly([(3.0 * k, H * .95), (3.5 * k, H * .95), (3.3 * k, H * .5), (3.7 * k, H * .12), (3.2 * k, H * .12), (2.8 * k, H * .5)], a)
        r.rect(3.9 * k, 0, 1.7 * k, H, a)                                         # the ground edge
        r.rect(3.86 * k, 0, .11, H, d)
        r.rect(5.0 * k, 0, .6 * k, H, "#ffffff")
        rng = np.random.default_rng(4)
        for _ in range(26):                                                       # scratches of a long life
            x, y, l = rng.uniform(.8, 5.2) * k, rng.uniform(.5, H - 1), rng.uniform(.4, 1.6)
            r.stroke([(x, y), (x + l * .55, y + l)], .02, .02, d if rng.random() < .6 else "#ffffff", .07)
        for x, y in ((1.6, 2.2), (4.2, 2.6)):
            pass
        cx, cy = (.1 - x0) * k, 6.9 * k
        r.ring(cx, cy, 1.62 * k, .16, d)
        r.ring(cx, cy, 1.48 * k, .14, "#ffffff")
        mx, my = (x1 + .15 - x0) * k, (top - 3.1 - tip) * k
        r.ring(mx, my, 1.95 * k, .16, d)
        r.rect(0, H - 1.3 * k, W, .12, d)
        # a thin wash of old blood at the notch
        r.poly([(mx - 2.6 * k, my - .4), (mx - 1.9 * k, my - 1.6), (mx - 1.7 * k, my + .6), (mx - 2.2 * k, my + 1.8)], "#a9464a", soft=70)
    w.plate(contour, thick, paint, breaks=(1.3,), holes=(hole,), wall="#6b7280")
    w.box("w", (.15, -3.75, 0), (2.6, 1.0, 1.35), lambda q: metal(DARKSTEEL)(q), bevel=.2, tone="#30343d")
    w.rod(-3.3, 6.2, .52, grip(BLACK, "#8c8f99", 1.15), rx=.6, x=.15, n=8)
    w.rod(6.2, 6.8, .62, "#474d59", rx=.7, x=.15, n=8)
    for y in (-3.3, 1.2):
        w.rod(y, y + .3, .58, "#626977", rx=.66, x=.15, n=8)


@weapon("samehada", texel=1.0, tilt=8)
def _(w):
    """The shark skin, asleep in its bandages: 1.9 m, thicker toward the end, some scales already through the cloth."""
    rows = []
    prof = [(-3.6, .75), (-4.6, 1.35), (-8, 1.8), (-13, 2.25), (-18, 2.55), (-21.5, 2.3), (-23.6, 1.35), (-24.4, .25)]
    n = 10
    a = np.linspace(0, 2 * np.pi, n + 1)[:-1] + np.pi / n
    for i, (y, r) in enumerate(prof):
        rows.append((y, [(r * np.cos(t) + .12 * np.sin(i * 2.3), r * .78 * np.sin(t)) for t in a]))

    def side(i):
        base = wound(("#d8ccb2", "#b3a486", "#8b7c61", "#5b4e3b", "#241d16"), 1.05, .32, 11)

        def paint(q):
            base(q)
            r = q["raw"]
            rng = np.random.default_rng(i)
            for k in np.arange(0, r.h * .3, .42):                                     # the end has eaten through its cloth: scales in rows
                for x in np.arange(-.2, r.w, .5):
                    x += .25 * (round(k / .42) % 2)
                    r.poly([(x, k), (x + .5, k), (x + .25, k - .75)], "#1d1b28")
                    r.poly([(x + .06, k - .04), (x + .44, k - .04), (x + .25, k - .62)], ("#4a4860", "#3b3a50", "#56536c")[int(rng.integers(3))])
            for x in np.arange(0, r.w, .5):                                           # a torn border
                r.poly([(x, r.h * .3 - rng.uniform(0, .9)), (x + .3, r.h * .3 + rng.uniform(0, .8)), (x + .55, r.h * .3 - .1), (x + .3, r.h * .3 - .6)], "#1d1b28")
            for _ in range(2):                                                    # rents where the scales look through
                x, y = rng.uniform(.1, .6) * r.w, rng.uniform(.08, .6) * r.h
                h = rng.uniform(.8, 1.7)
                r.poly([(x, y), (x + .35, y - .2), (x + .6, y + h * .5), (x + .3, y + h), (x - .05, y + h * .6)], "#241f2a")
                r.poly([(x + .08, y + .12), (x + .34, y), (x + .46, y + h * .5), (x + .26, y + h * .8), (x + .06, y + h * .5)], "#4a4860")
                r.stroke([(x + .14, y + .15), (x + .3, y + h * .6)], .04, .04, "#7d7a96", .08)
        return paint
    w.loft(rows[::-1], [side(i) for i in range(n)])
    rng = np.random.default_rng(8)
    for _ in range(84):                                                           # the scales that stick out, long and leaning to the end
        t = rng.uniform(0, 2 * np.pi)
        y = rng.uniform(-23.2, -17.5) if rng.random() < .72 else rng.uniform(-17.5, -8)
        r = np.interp(-y, [-p[0] for p in prof], [p[1] for p in prof])
        o = np.array((np.cos(t), 0, np.sin(t) * .78))
        side_ = np.array((-np.sin(t), 0, np.cos(t) * .78)) * rng.uniform(.2, .34)
        p = o * (r - .12) + (0, y, 0)
        tip = o * (r + rng.uniform(.35, .75)) + (0, y - rng.uniform(1.1, 2.0), 0)
        up, lo = p + (0, -.9, 0), p + (0, .4, 0)
        for f, c in (([lo - side_, lo + side_, tip, tip], "#6b6882"), ([lo + side_, up, tip, tip], "#393750"), ([up, lo - side_, tip, tip], "#29283a")):
            w.face("w", f[::-1], w.solid(c, "raw"))
    w.rod(-3.8, 5.0, .5, wound(("#8f88a8", "#57516e", "#3f3a54", "#292539", "#121019"), .9, .3), n=8)
    w.rod(-4.0, -3.3, .85, "#292539", n=8)
    # a small skull at the end of the grip
    bone = "#e9e2d0"

    def skull(q):
        r = q["raw"]
        r.fill(bone)
        r.rect(0, r.h * .7, r.w, r.h, "#b9ae97")
        if q.name in ("front", "back"):
            for x in (.28, .72):
                r.ell(r.w * x, r.h * .42, r.w * .15, r.h * .18, "#1c1820")
            r.poly([(r.w * .5, r.h * .55), (r.w * .43, r.h * .7), (r.w * .57, r.h * .7)], "#1c1820")
            for x in np.arange(.2, .85, .15):
                r.rect(r.w * x, r.h * .84, .04, r.h * .16, "#4a4238")
    w.box("w", (0, 5.9, 0), (1.9, 1.9, 1.7), skull, bevel=.38, tone=bone)


@weapon("war_fan", texel=1.0, tilt=6)
def _(w):
    """The great fan: 1.9 m, bone white with a black edge and three marks, a cloth-wound handle and its chain."""
    shape = arc(0, -17.2, 6.2, -np.pi, 0, 17, 6.6) + arc(0, -16.4, 6.2, 0, np.pi * .30, 5, 7.4)[1:] + [(2.3, -8.6), (1.25, -6.8), (1.0, -5.2), (-1.0, -5.2), (-1.25, -6.8), (-2.3, -8.6)] + arc(0, -16.4, 6.2, np.pi * .70, np.pi, 5, 7.4)[:-1]
    lo = np.array(shape).min(0)

    def paint(q):
        r, k = q["raw"], w.k
        pts = [((x - lo[0]) * k, (y - lo[1]) * k) for x, y in shape]
        r.fill("#e9dfc8")
        cx = -lo[0] * k
        r.poly([(cx + 1.6 * k, 0), (r.w, 0), (r.w, r.h), (cx + .5 * k, r.h)], "#d2c4a6")
        for i in range(-5, 6):                                                    # the ribs under the paper
            r.stroke([(cx + i * .16 * k, r.h * .93), (cx + i * .8 * k, r.h * .5), (cx + i * 1.22 * k, r.h * .04)], .05, .05, "#bfae8c", .09)
        for ang in (-90, 18, 162):
            x, y = cx + 2.9 * k * np.cos(np.radians(ang)), (-16.8 - lo[1]) * k + 2.9 * k * np.sin(np.radians(ang))
            r.ell(x, y, 1.02 * k, 1.02 * k, "#1b1a20")
            t = np.radians(np.linspace(ang - 20, ang + 95, 8))
            r.stroke([(x + (1.0 + .2 * j * .3) * k * np.cos(a) * 1.05, y + 1.05 * k * np.sin(a)) for j, a in enumerate(t)], .75 * k, .05, "#1b1a20", .62 * k)
            r.ell(x, y, .3 * k, .3 * k, "#e9dfc8")
        for p, q2 in zip(pts, pts[1:] + pts[:1]):
            r.stroke([p, q2], 1.3 * k, 1.3 * k, "#1b1a20", 1.3 * k)
        for p, q2 in zip(pts[:17], pts[1:17]):
            r.stroke([(p[0] * .94 + cx * .06, p[1] * .95 + 1.0 * k), (q2[0] * .94 + cx * .06, q2[1] * .95 + 1.0 * k)], .08, .08, "#5b5866", .1)
    w.plate(shape, lambda x: .75, paint, wall="#2a2831")
    w.box("w", (0, -5.0, 0), (2.4, .9, 1.2), lambda q: metal(DARKSTEEL)(q), bevel=.2, tone="#30343d")
    w.rod(-4.6, 6.0, .5, wound(RED, .95, .3), n=8)
    w.rod(6.0, 6.6, .62, "#474d59", n=8)
    ring = np.linspace(0, 2 * np.pi, 11)
    w.tube("w", [(.7 * np.cos(t), 7.2 + .7 * np.sin(t), 0) for t in ring], .17, tone="#626977", n=5, seg=14)


def write_items(name):
    """The item's model: the icon in the inventory and in frames, the solid thing everywhere else."""
    w = ALL[name]
    path = os.path.join(A, "models/item", name + ".json")
    old = json.load(open(path)) if os.path.exists(path) else {}
    flat = {"parent": "minecraft:item/handheld", "loader": "forge:item_layers", "textures": {"layer0": w.icon}}
    with open(os.path.join(A, "models/item/3d", name + ".json")) as f:
        solid = json.load(f)
    out = {"loader": "forge:separate_transforms", "textures": {"particle": w.icon}, "base": solid,
           "perspectives": {"gui": flat, "fixed": flat}}
    more = [o for o in old.get("overrides", []) if not {"noirm:flow", "noirm:dyed"} & set(o["predicate"])]
    if w.dyed:
        more.append({"predicate": {"noirm:dyed": 1}, "model": "noirm:item/%s_dyed" % name})
        with open(os.path.join(A, "models/item/3d", name + "_dyed.json")) as f:
            out["base"] = json.load(f)
        with open(path[:-5] + "_dyed.json", "w") as f:
            json.dump(out, f, indent=1)
            f.write("\n")
        out["base"] = solid
    if name == "giant_fan":                                               # folded until its first moon is open
        more = [o for o in more if "noirm:closed" not in o["predicate"]]
        for shut, part in ((.25, "giant_fan_2"), (.5, "giant_fan_1"), (1, "giant_fan_closed")):
            with open(os.path.join(A, "models/item/3d", part + ".json")) as f:
                out["base"] = json.load(f)
            with open(os.path.join(A, "models/item", part + ".json"), "w") as f:
                json.dump(out, f, indent=1)
                f.write("\n")
            more.append({"predicate": {"noirm:closed": shut}, "model": "noirm:item/" + part})
        out["base"] = solid
    if name == "gun":                                                     # loaded: it lies along the arms that hold it out
        aimed = json.loads(json.dumps(solid))
        for hand in ("thirdperson_righthand", "thirdperson_lefthand"):
            aimed["display"][hand]["rotation"][0] = -80
            aimed["display"][hand]["translation"] = [0, 1.5, -1]
        out["base"] = aimed
        with open(os.path.join(A, "models/item/gun_aimed.json"), "w") as f:
            json.dump(out, f, indent=1)
            f.write("\n")
        out["base"] = solid
        more = [o for o in more if "noirm:aimed" not in o["predicate"]] + [{"predicate": {"noirm:aimed": 1}, "model": "noirm:item/gun_aimed"}]
    if more:
        out["overrides"] = more
    with open(path, "w") as f:
        json.dump(out, f, indent=1)
        f.write("\n")


# Where each weapon hangs on the body: over the back, on a hip, or either. The small throwing things live in the pouch.
CARRY = {
    "back": "kubikiribocho samehada hiramekarei shibuki kabutowari nuibari nodachi star_nodachi yari bo_staff scythe "
            "war_fan giant_fan fuma_shuriken bow gun banana_fan",
    "hip": "katana star_katana tekko_kagi tonfa tessen arrest_rope kusarigama",
    "both": "ninjato tanto chakra_blade white_chakra_sabre kusanagi kiba sai raijin_sword totsuka seven_star_sword golden_rope crimson_gourd",
}


def write_carry():
    """Where each hangs, with which sheath or folded shape, and how far it reaches from the hand (blocks: tip, butt)."""
    place = {n: at for at, names in CARRY.items() for n in names.split()}
    out = {}
    for n, w in ALL.items():
        if n in PARTS:
            continue
        ys = [p[1] * w.grow / 16 for _, _, pts, _ in w.quads for p in pts]
        out[n] = {"at": place.get(n, "hand"), "tip": round(-min(ys), 2), "butt": round(max(ys), 2), **({"sheath": SHEATHS[n]} if n in SHEATHS else {}),
                  **({"body": BODY[n]} if n in BODY else {})}
    with open(os.path.join(A, "wear/carry.json"), "w") as f:
        json.dump(out, f, indent=1, sort_keys=True)
        f.write("\n")


# The body's own model of what is carried: another one than the hand's.
SHEATHS = {"katana": "katana_sheath", "star_katana": "katana_sheath", "ninjato": "sheath_blade", "tanto": "sheath_short", "white_chakra_sabre": "sheath_short",
           "kusanagi": "sheath_kusanagi", "nodachi": "sheath_long", "star_nodachi": "sheath_long"}
BODY = {"giant_fan": "giant_fan_closed", "fuma_shuriken": "fuma_shuriken_folded"}
PARTS = {"giant_fan_closed", "giant_fan_1", "giant_fan_2", "fuma_shuriken_folded"} | set(SHEATHS.values())           # models that are no item of their own


if __name__ == "__main__":
    sys.modules["gen_3d"] = sys.modules["__main__"]
    import arms  # noqa: E402,F401
    for n, one in ALL.items():
        one.build(one)
        if sys.argv[1:] and n not in sys.argv[1:]:
            continue
        one.write3d()
    for n in ALL:
        if n not in PARTS and (not sys.argv[1:] or n in sys.argv[1:]):
            write_items(n)
    write_carry()
