#!/usr/bin/env python3
"""Star metal (0.58.0): what lies in the heart of a fallen star, and everything that is forged from it. Run from the repository root:

    python3 tools/weapongen/gen_star.py [--preview out.png]

Iron that has fallen from the sky really has a pattern no smith can make: bands of crystal that cross each other at sixty degrees.
That is the whole look of this metal: blue-black, crossed with pale bands, and rings cut into it that are still hot.

Writes, all of them HD (64x64) with a second layer that shines in the dark (``<name>_glow``):
* the item icons (raw metal, ingot, two swords, four tools, four pieces of armour) and their models;
* the two blocks (the heart of a star, the forged block), their models and block states;
* the held textures and models of the long sword (as gen_held.py does for the nodachi).
The worn armour is painted by tools/gear/star_wear.py.
"""
import json
import math
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import gen_weapons as gw  # noqa: E402
import gen_held as gh  # noqa: E402
from PIL import Image  # noqa: E402

ASSETS = "src/main/resources/assets/noirm"
STAR = gw.Mat(0xD4DAFF, 0x6B74A8, 0x3A4068, 0x20233E, 0x0E0E1A)
EMBER = gw.Mat(0xFFFBE4, 0xFFE09A, 0xFFB24E, 0xE8682A, 0x7A2410)
CORD = gw.Mat(0x8E86A8, 0x575070, 0x3A3450, 0x231F33, 0x110E1A)      # night-violet silk on the grips
SKIN = gw.Mat(0xFFF0CC, 0xE4C48C, 0xB88C50, 0x7A5628, 0x3A260E)      # what shows between the cords
SOOT = gw.Mat(0x8B7F86, 0x4E444C, 0x352D36, 0x211B24, 0x0F0C12)      # the burnt crust of a star


def bands(u, v, salt=0, width=0.62):
    """The crossed crystal bands of sky iron: -1 (a dark plate) to 1 (a bright band's edge)."""
    best = 0.0
    for i, a in enumerate((0.32, 0.32 + math.pi / 3, 0.32 + 2 * math.pi / 3)):
        d = u * math.cos(a) + v * math.sin(a)
        k = math.floor(d / width)
        if gw.hsh(int(k), i * 7 + int((u * -math.sin(a) + v * math.cos(a)) // 4.2), salt + 11) < 0.42:
            f = d / width - k
            best = 1.0 if f < 0.24 else max(best, 0.45 if f < 0.7 else -0.4)
    return best


def sky(col, c, salt=0, much=0.5):
    """{@code col}, crossed with the bands."""
    b = bands(c.u, c.v, salt)
    if b >= 1:
        return gw.mix(col, STAR.hi, 0.42 * much * 2 if c.n < 0.3 else 0.24 * much * 2)
    if b > 0:
        return gw.mix(col, STAR.light, 0.3 * much * 2)
    return gw.mix(col, STAR.deep, 0.22 * much * 2) if b < 0 else col


def star_blade(salt, ridge=0.05):
    plain = gw.blade(STAR, salt, ridge=ridge)

    def f(c):
        col = plain(c)
        if -0.68 < c.n < ridge - 0.04 or ridge + 0.18 < c.n < 0.8:
            col = sky(col, c, salt)
        return col
    return f


def star_metal(salt, dark=0.0):
    plain = gw.metal(STAR, salt)

    def f(c):
        return gw.shade(sky(plain(c), c, salt, 0.4), 1 - dark)
    return f


def groove(a, b, until):
    """One hot groove down the blade; it cools towards the point."""
    def f(c):
        if not a <= c.n < b or c.k > until:
            return None
        k = c.k / until + 0.16 * math.sin(c.lt * 3.1)
        return EMBER.hi if k < 0.25 else EMBER.light if k < 0.5 else EMBER.mid if k < 0.78 else EMBER.dark
    return f


def rings_on(cx, cy, step, width=0.13, first=0.8, inside=lambda c: True):
    """The hot rings: circles round one point, wherever {@code inside} lets them show."""
    def f(c):
        d = math.hypot(c.u - cx, c.v - cy)
        if d < first or not inside(c):
            return None
        k = (d - first) / step
        off = abs(k - round(k)) * step
        return EMBER.hi if off < width * 0.45 else EMBER.mid if off < width else EMBER.dark if off < width * 1.7 else None
    return f


# ---------------------------------------------------------------- the metal itself

def lump(cv, pts, salt, mat=STAR):
    cx = sum(p[0] for p in pts) / len(pts)
    cy = sum(p[1] for p in pts) / len(pts)

    def f(c):
        # facets: which side of the lump this is
        a = math.atan2(c.v - cy, c.u - cx)
        k = math.floor((a + math.pi) / (math.pi / 3.5))
        light = math.cos(k * (math.pi / 3.5) - math.pi + 0.45 + 2.3)
        d = math.hypot(c.u - cx, c.v - cy)
        col = mat.hi if light > 0.86 and d > 1.6 else mat.light if light > 0.35 else mat.mid if light > -0.4 else mat.dark
        if d < 1.7:
            col = mat.light
        c.n = -light
        return gw.gritty(sky(col, c, salt, 0.5), c.x, c.y, salt, 0.08, 0.04, SOOT.dark)
    gw.polygon(cv, pts, f)


RAW = [(3.2, 6.0), (6.2, 2.7), (10.4, 2.4), (13.4, 5.6), (13.9, 9.6), (11.2, 13.2), (6.4, 13.8), (2.7, 10.8)]


def raw(glow=False):
    cv = gw.Canvas()
    cracks = [[(8.2, 7.8), (6.3, 6.1), (5.6, 3.9)], [(8.2, 7.8), (11.0, 7.1), (13.2, 7.9)], [(8.2, 7.8), (8.6, 10.6), (7.6, 13.3)], [(6.3, 6.1), (3.6, 7.6)], [(8.6, 10.6), (11.4, 11.6)]]
    if glow:
        for i, line in enumerate(cracks):
            for a, b in zip(line, line[1:]):
                gw.along(cv, a, b, [(-0.02, 1.02, 0.34 if i < 3 else 0.24, 0.2, lambda c: EMBER.hi if abs(c.n) < 0.35 else EMBER.light if abs(c.n) < 0.7 else EMBER.dark)])
        gw.disc(cv, 8.2, 7.8, 1.15, lambda c: EMBER.hi if c.n < 0.55 else EMBER.light if c.n < 0.8 else EMBER.mid)
        return cv
    lump(cv, RAW, 401)
    for line in cracks:
        for a, b in zip(line, line[1:]):
            gw.along(cv, a, b, [(0, 1, 0.5, 0.36, lambda c: SOOT.deep)])
    gw.outline(cv)
    return cv


def ingot(glow=False):
    cv = gw.Canvas()
    top = [(3.4, 5.6), (11.2, 3.6), (14.6, 6.4), (6.6, 8.8)]
    front = [(6.6, 8.8), (14.6, 6.4), (14.9, 9.6), (6.9, 12.6)]
    side = [(3.4, 5.6), (6.6, 8.8), (6.9, 12.6), (1.6, 9.0)]
    if glow:  # one ring stamped into the top, seen aslant, and its light down the front
        for x, y, u, v in gw.pixels():
            du, dv = (u - 9.0), (v - 6.15 + (u - 9.0) * 0.26) * 2.1
            d = math.hypot(du, dv)
            if abs(d - 2.5) < 0.42:
                cv.put(x, y, EMBER.hi if abs(d - 2.5) < 0.2 else EMBER.mid)
            elif d < 0.75:
                cv.put(x, y, EMBER.hi if d < 0.4 else EMBER.mid)
        return cv

    def face(col, salt, n):
        def f(c):
            c.n = n
            return gw.gritty(sky(col, c, salt, 0.55), c.x, c.y, salt, 0.05, 0.02)
        return f
    gw.polygon(cv, side, face(STAR.mid, 411, 0.2))
    gw.polygon(cv, front, face(STAR.dark, 412, 0.5))
    gw.polygon(cv, top, face(STAR.light, 413, -0.5))
    for a, b in ((top[0], top[1]), (top[0], top[3]), (top[3], top[2])):
        gw.along(cv, a, b, [(0, 1, 0.16, 0.16, lambda c: STAR.hi)])
    gw.outline(cv)
    return cv


# ---------------------------------------------------------------- the two swords

def katana(glow=False):
    cv = gw.Canvas()
    start, end = (1.0, 15.0), (15.3, 0.7)
    at = 0.345
    gx, gy = start[0] + (end[0] - start[0]) * at, start[1] + (end[1] - start[1]) * at
    if glow:
        gw.along(cv, start, end, [(0.40, 0.62, 0.86, 0.82, rings_on(gx, gy, 1.15, 0.13, 2.4, lambda c: -0.66 < c.n < 0.9))], curve=-0.7, curve_from=0.4)
        gw.along(cv, start, end, [(0.40, 0.97, 0.86, 0.6, groove(0.02, 0.24, 0.92))], curve=-0.7, curve_from=0.4)
        gw.disc(cv, gx, gy, 1.75, lambda c: EMBER.hi if c.n > 0.5 else EMBER.mid, r_in=1.42)
        return cv
    segs = [
        (0.00, 0.05, 0.95, 0.95, star_metal(421)),
        (0.05, 0.30, 0.85, 0.85, gw.wrap_diamond(CORD, SKIN, 422, 1.1)),
        (0.30, 0.325, 0.95, 0.95, gw.metal(gw.BRASS, 423)),
        (0.365, 0.40, 1.0, 1.0, gw.metal(gw.BRASS, 425)),
        (0.40, 0.90, 0.86, 0.76, star_blade(426)),
        (0.90, 1.00, 0.76, 0.0, star_blade(426)),
    ]
    gw.along(cv, start, end, segs, curve=-0.7, curve_from=0.4)
    # the guard is a broken ring with a second one in it
    gw.disc(cv, gx, gy, 2.2, lambda c: gw.gritty(STAR.hi if math.cos(c.t + 2.36) > 0.55 and c.n > 0.6 else STAR.light if math.cos(c.t + 2.36) > 0 else STAR.dark, c.x, c.y, 428, 0.07, 0.03), r_in=0.95)
    gw.along(cv, start, end, segs[1:4])
    gw.outline(cv)
    return cv


def nodachi(glow=False):
    cv = gw.Canvas()
    start, end = (0.7, 15.3), (15.5, 0.5)
    if glow:
        gx, gy = start[0] + (end[0] - start[0]) * 0.40, start[1] + (end[1] - start[1]) * 0.40
        gw.along(cv, start, end, [(0.45, 0.66, 1.35, 1.28, rings_on(gx, gy, 1.25, 0.14, 2.2, lambda c: -0.66 < c.n < 0.9))], curve=-0.4, curve_from=0.42)
        gw.along(cv, start, end, [(0.44, 0.97, 1.35, 0.8, groove(0.02, 0.18, 0.93))], curve=-0.4, curve_from=0.42)
        return cv
    gw.along(cv, start, end, [
        (0.00, 0.04, 1.05, 1.05, star_metal(431)),
        (0.04, 0.33, 0.95, 0.95, gw.wrap_diamond(CORD, SKIN, 432, 1.25)),
        (0.33, 0.36, 1.15, 1.15, gw.metal(gw.BRASS, 433)),
        (0.36, 0.40, 2.7, 2.7, star_metal(434)),
        (0.40, 0.44, 1.5, 1.5, gw.metal(gw.BRASS, 435)),
        (0.44, 0.88, 1.35, 1.2, star_blade(436)),
        (0.88, 1.00, 1.2, 0.0, star_blade(436)),
    ], curve=-0.4, curve_from=0.42)
    gw.outline(cv)
    return cv


def held_nodachi(glow=False):
    cv = gh.canvas()
    if glow:
        gw.along(cv, gh.START, gh.END, [(0.355, 0.56, 1.25, 1.2, rings_on(2.0, gh.START[1] + (gh.END[1] - gh.START[1]) * 0.33, 1.5, 0.16, 1.7, lambda c: -0.66 < c.n < 0.9))], curve=-0.35, curve_from=0.36)
        gw.along(cv, gh.START, gh.END, [(0.35, 0.985, 1.25, 0.8, groove(0.02, 0.2, 0.95))], curve=-0.35, curve_from=0.36)
        return cv
    gw.along(cv, gh.START, gh.END, [
        (0.00, 0.025, 0.95, 0.95, star_metal(441)),
        (0.025, 0.28, 0.82, 0.82, gw.wrap_diamond(CORD, SKIN, 442, 1.25)),
        (0.28, 0.30, 0.95, 0.95, gw.metal(gw.BRASS, 443)),
        (0.30, 0.325, 1.95, 1.95, star_metal(444)),
        (0.325, 0.35, 1.15, 1.15, gw.metal(gw.BRASS, 445)),
        (0.35, 0.92, 1.25, 1.1, star_blade(446)),
        (0.92, 1.00, 1.1, 0.0, star_blade(446)),
    ], curve=-0.35, curve_from=0.36)
    gw.outline(cv)
    return cv


# ---------------------------------------------------------------- the tools

HANDLE = (1.6, 14.4), (12.0, 4.0)


def handle(cv):
    gw.along(cv, *HANDLE, [
        (0.00, 0.07, 0.95, 0.95, star_metal(451)),
        (0.07, 0.42, 0.78, 0.78, gw.wrap_diamond(CORD, SKIN, 452, 1.2)),
        (0.42, 0.46, 0.9, 0.9, gw.metal(gw.BRASS, 453)),
        (0.46, 1.10, 0.62, 0.62, gw.wood(gw.DARK_WOOD, 454, lacquer=CORD.mid)),
    ])


def head(cv, pts, salt, lit):
    """A forged head; {@code lit}: which way (u, v) its bright side looks."""
    cx = sum(p[0] for p in pts) / len(pts)
    cy = sum(p[1] for p in pts) / len(pts)

    def f(c):
        side = ((c.u - cx) * lit[0] + (c.v - cy) * lit[1])
        col = STAR.hi if side > 2.3 else STAR.light if side > 0.5 else STAR.mid if side > -1.2 else STAR.dark
        c.n = -side / 4
        return gw.gritty(sky(col, c, salt, 0.55), c.x, c.y, salt, 0.06, 0.02)
    gw.polygon(cv, pts, f)


def headed(pts, salt, lit, ring, step=1.35, first=1.0):
    def draw(glow=False):
        cv = gw.Canvas()
        if glow:
            mask = gw.Canvas()
            gw.polygon(mask, pts, lambda c: STAR.mid)
            show = rings_on(ring[0], ring[1], step, 0.17, first)
            gw.polygon(cv, pts, show)
            # nothing on the very edge: that's where it is ground sharp
            for x, y, u, v in list(gw.pixels()):
                if cv.get(x, y) is not None and any(mask.get(x + dx, y + dy) is None for dx, dy in ((2, 0), (-2, 0), (0, 2), (0, -2))):
                    cv.px[y][x] = None
            return cv
        handle(cv)
        head(cv, pts, salt, lit)
        gw.along(cv, (10.2, 5.8), (12.6, 3.4), [(0.0, 0.3, 0.95, 0.95, gw.metal(gw.BRASS, salt + 1))])
        gw.outline(cv)
        return cv
    return draw


def arc_pts(cx, cy, r, a0, a1, n=16):
    return [(cx + r * math.cos(math.radians(a0 + (a1 - a0) * i / n)), cy + r * math.sin(math.radians(a0 + (a1 - a0) * i / n))) for i in range(n + 1)]


# the pick is a piece of a ring: an arc round the far end of the handle
PICK = arc_pts(5.6, 10.4, 9.6, -86, -4) + arc_pts(4.6, 11.4, 9.0, -10, -80)
AXE = [(8.2, 2.6), (11.0, 1.0), (13.6, 3.0), (12.0, 5.4), (10.8, 6.2)] + arc_pts(9.6, 5.8, 5.6, 100, 210)
SHOVEL = [(9.6, 4.6), (10.6, 2.0), (13.0, 0.9), (15.1, 0.9), (15.1, 3.0), (14.0, 5.4), (11.4, 6.4)]
HOE = [(4.0, 4.6), (5.0, 2.8), (10.4, 1.4), (13.4, 1.6), (14.4, 3.4), (12.6, 5.0), (10.6, 4.0), (6.6, 4.2), (4.8, 6.0)]

pickaxe = headed(PICK, 461, (0.6, -0.8), (5.1, 10.9), 5.0, 9.05)
axe = headed(AXE, 471, (-0.8, 0.3), (12.4, 4.2), 1.9, 2.2)
shovel = headed(SHOVEL, 481, (-0.5, -0.85), (12.9, 3.2), 1.3, 0.75)
hoe = headed(HOE, 491, (-0.2, -1), (12.6, 3.0), 1.7, 1.4)


# ---------------------------------------------------------------- the armour, as it lies in a chest

def plates(cv, polys, salt):
    """Several plates that overlap, the last on top; each with its own bright upper edge."""
    for i, (pts, tone) in enumerate(polys):
        top, bottom = min(p[1] for p in pts), max(p[1] for p in pts)
        left, right = min(p[0] for p in pts), max(p[0] for p in pts)

        def f(c, tone=tone, top=top, bottom=bottom, left=left, right=right, i=i):
            k = (c.v - top) / max(0.1, bottom - top)
            side = (c.u - left) / max(0.1, right - left)
            q = k * 0.62 + side * 0.38 + tone
            col = STAR.hi if q < 0.10 else STAR.light if q < 0.36 else STAR.mid if q < 0.68 else STAR.dark
            c.n = q * 2 - 1
            return gw.gritty(sky(col, c, salt + i, 0.5), c.x, c.y, salt + i, 0.05, 0.02)
        before = [row[:] for row in cv.px]
        gw.polygon(cv, pts, f)
        # a seam where it lies over the one under it
        new = {(x, y) for x, y, u, v in gw.pixels() if cv.px[y][x] is not before[y][x]}
        for x, y, u, v in list(gw.pixels()):
            if before[y][x] is not None and (x, y) not in new and any((x + dx, y + dy) in new for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                cv.px[y][x] = STAR.deep


def mirror(pts):
    return [(16 - u, v) for u, v in reversed(pts)]


HELMET = [([(3.2, 9.8), (3.0, 6.2), (4.8, 3.2), (8.0, 2.0), (11.2, 3.2), (13.0, 6.2), (12.8, 9.8), (10.6, 8.6), (8.0, 8.2), (5.4, 8.6)], 0.0),
          ([(2.4, 7.4), (4.6, 8.4), (5.6, 9.2), (5.4, 13.0), (3.4, 12.0), (2.2, 9.8)], 0.12), (mirror([(2.4, 7.4), (4.6, 8.4), (5.6, 9.2), (5.4, 13.0), (3.4, 12.0), (2.2, 9.8)]), 0.3),
          ([(7.0, 3.6), (8.0, 0.9), (9.0, 3.6), (8.8, 7.6), (8.0, 8.8), (7.2, 7.6)], -0.12)]
CHEST = [([(4.4, 3.4), (6.4, 4.6), (9.6, 4.6), (11.6, 3.4), (12.2, 8.0), (11.4, 11.2), (4.6, 11.2), (3.8, 8.0)], 0.02),
         ([(4.6, 10.4), (11.4, 10.4), (12.0, 13.8), (9.8, 14.6), (8.0, 13.6), (6.2, 14.6), (4.0, 13.8)], 0.16),
         ([(1.2, 5.2), (2.6, 2.6), (5.2, 2.4), (5.6, 5.4), (4.2, 8.6), (1.4, 8.4)], -0.04), (mirror([(1.2, 5.2), (2.6, 2.6), (5.2, 2.4), (5.6, 5.4), (4.2, 8.6), (1.4, 8.4)]), 0.14)]
LEGS = [([(3.8, 2.4), (12.2, 2.4), (12.4, 5.4), (3.6, 5.4)], 0.0), ([(3.4, 4.8), (7.8, 4.8), (7.4, 9.4), (3.6, 9.4)], 0.04), (mirror([(3.4, 4.8), (7.8, 4.8), (7.4, 9.4), (3.6, 9.4)]), 0.18),
        ([(3.8, 8.6), (7.2, 8.6), (6.8, 14.2), (4.0, 14.2)], 0.1), (mirror([(3.8, 8.6), (7.2, 8.6), (6.8, 14.2), (4.0, 14.2)]), 0.24)]
BOOTS = [([(2.0, 4.0), (6.2, 4.0), (6.4, 10.6), (2.2, 10.6)], 0.0), (mirror([(2.0, 4.0), (6.2, 4.0), (6.4, 10.6), (2.2, 10.6)]), 0.12),
         ([(0.8, 9.8), (6.8, 9.8), (7.0, 13.4), (0.6, 13.4)], 0.08), (mirror([(0.8, 9.8), (6.8, 9.8), (7.0, 13.4), (0.6, 13.4)]), 0.2)]


def armour(polys, salt, hot):
    def draw(glow=False):
        cv = gw.Canvas()
        if glow:
            mask = gw.Canvas()
            plates(mask, polys, salt)
            for cx, cy, r in hot:
                for x, y, u, v in gw.pixels():
                    d = abs(math.hypot(u - cx, v - cy) - r)
                    if d < 0.3 and mask.get(x, y) is not None and mask.get(x, y) != STAR.deep:
                        cv.put(x, y, EMBER.hi if d < 0.13 else EMBER.mid)
            return cv
        plates(cv, polys, salt)
        gw.outline(cv)
        return cv
    return draw


helmet = armour(HELMET, 501, [(8, 5.6, 0.1), (8, 5.6, 2.9), (8, 5.6, 4.6)])
chestplate = armour(CHEST, 511, [(8, 7.6, 0.2), (8, 7.6, 1.5), (8, 7.6, 2.9), (3.4, 5.4, 1.2), (12.6, 5.4, 1.2)])
leggings = armour(LEGS, 521, [(8, 3.9, 0.7), (5.5, 9.0, 1.3), (10.5, 9.0, 1.3)])
boots = armour(BOOTS, 531, [(4.2, 7.0, 1.2), (11.8, 7.0, 1.2)])

ITEMS = {
    "raw_star_metal": raw, "star_metal_ingot": ingot, "star_katana": katana, "star_nodachi": nodachi, "star_pickaxe": pickaxe, "star_axe": axe,
    "star_shovel": shovel, "star_hoe": hoe, "star_helmet": helmet, "star_chestplate": chestplate, "star_leggings": leggings, "star_boots": boots,
}
IN_HAND = {"star_katana", "star_nodachi", "star_pickaxe", "star_axe", "star_shovel", "star_hoe"}


# ---------------------------------------------------------------- the blocks (they go on without a seam)

def tile(u, v, salt):
    """The bands, on a square that repeats: the angles are chosen so that they come round again."""
    best = 0.0
    for i, (a, b) in enumerate(((3, 1), (-1, 3), (2, -2))):
        d = (u * a + v * b) / 16 * 4
        k = math.floor(d)
        if gw.hsh(int(k) % (4 * math.gcd(abs(a), abs(b)) * 2), i * 7, salt) < 0.5:
            f = d - k
            best = 1.0 if f < 0.2 else max(best, 0.45 if f < 0.7 else -0.4)
    return best


def value(u, v, cells, salt):
    """Soft noise that repeats."""
    x, y = u / 16 * cells, v / 16 * cells
    x0, y0 = math.floor(x), math.floor(y)
    fx, fy = x - x0, y - y0
    fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
    g = lambda i, j: gw.hsh(i % cells, j % cells, salt)
    return (g(x0, y0) * (1 - fx) + g(x0 + 1, y0) * fx) * (1 - fy) + (g(x0, y0 + 1) * (1 - fx) + g(x0 + 1, y0 + 1) * fx) * fy


def heart(glow=False):
    """A lump of a star: burnt crust that has cracked like dried mud, the metal in the plates, and it is still hot between them."""
    cells = [(gw.hsh(i, 1, 601) * 16, gw.hsh(i, 2, 602) * 16) for i in range(11)]
    cv = gw.Canvas()
    for x, y, u, v in gw.pixels():
        wrap = lambda d: (d + 8) % 16 - 8
        near = sorted((math.hypot(wrap(a - u), wrap(b - v)), i, wrap(a - u), wrap(b - v)) for i, (a, b) in enumerate(cells))
        who = near[0][1]
        gap = min((o[0] ** 2 - near[0][0] ** 2) / (2 * max(0.1, math.hypot(o[2] - near[0][2], o[3] - near[0][3]))) for o in near[1:5])  # to the middle of the crack
        gap += (value(u, v, 8, 603) - 0.5) * 0.45
        if glow:
            wide = 0.18 + 0.42 * value(u, v, 5, 608)
            if gap < wide:
                k = gap / wide
                cv.put(x, y, EMBER.hi if k < 0.3 and wide > 0.36 else EMBER.light if k < 0.5 else EMBER.mid if k < 0.75 else EMBER.dark)
            continue
        tone = value(u, v, 6, 604) * 0.6 + 0.4 * gw.hsh(who, 5, 605)
        if gap < 0.7:
            col = SOOT.deep
        elif who % 3 == 0 or gap > 1.9:  # the metal itself, bare
            col = STAR.light if gap > 1.2 and tone > 0.5 else STAR.mid if tone > 0.42 else STAR.dark
            b = tile(u, v, 606)
            col = gw.mix(col, STAR.hi, 0.42) if b >= 1 else gw.mix(col, STAR.light, 0.3) if b > 0 else col
        else:
            col = SOOT.light if tone > 0.62 and gap < 1.2 else SOOT.mid if tone > 0.42 else SOOT.dark
        cv.put(x, y, gw.gritty(col, x, y, 607, 0.10, 0.03))
    return cv


def forged(glow=False):
    """The forged block: four plates riveted round one, with two rings."""
    cv = gw.Canvas()
    for x, y, u, v in gw.pixels():
        d = math.hypot(u - 8, v - 8)
        if glow:
            for r in (2.3, 5.1):
                off = abs(d - r)
                if off < 0.34:
                    cv.put(x, y, EMBER.hi if off < 0.13 else EMBER.mid)
            if d < 0.7:
                cv.put(x, y, EMBER.hi if d < 0.4 else EMBER.mid)
            continue
        edge = min(u, v, 16 - u, 16 - v)
        inner = min(u - 1.2, v - 1.2, 14.8 - u, 14.8 - v)
        q = (u + v) / 32
        col = STAR.light if q < 0.36 else STAR.mid if q < 0.72 else gw.mix(STAR.mid, STAR.dark, 0.6)
        b = tile(u, v, 616)
        col = gw.mix(col, STAR.hi, 0.36) if b >= 1 else gw.mix(col, STAR.light, 0.28) if b > 0 else gw.mix(col, STAR.deep, 0.18) if b < 0 else col
        if edge < 0.3:
            col = STAR.deep
        elif edge < 0.8:
            col = STAR.hi if u + v < 16 else STAR.dark
        elif abs(inner) < 0.18:
            col = STAR.deep
        for cx in (2.6, 13.4):
            for cy in (2.6, 13.4):
                r = math.hypot(u - cx, v - cy)
                if r < 0.75:
                    col = STAR.hi if (u - cx) + (v - cy) < 0 else STAR.dark
                elif r < 1.0:
                    col = STAR.deep
        if abs(d - 2.3) < 0.55 or abs(d - 5.1) < 0.55:
            col = STAR.deep
        cv.put(x, y, gw.gritty(col, x, y, 617, 0.05, 0.015))
    return cv


BLOCKS = {"star_heart": heart, "star_metal_block": forged}


# ---------------------------------------------------------------- everything into its file

def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        f.write(json.dumps(data, indent=2) + "\n")


def main():
    images = {}
    for name, draw in ITEMS.items():
        gw.configure(4)
        images[name] = draw().image()
        images[name + "_glow"] = draw(True).image()
        for n in (name, name + "_glow"):
            images[n].save(f"{ASSETS}/textures/item/{n}.png")
        if name != "star_nodachi":
            write(f"{ASSETS}/models/item/{name}.json", {
                "parent": "minecraft:item/handheld" if name in IN_HAND else "minecraft:item/generated", "loader": "forge:item_layers",
                "textures": {"layer0": f"noirm:item/{name}", "layer1": f"noirm:item/{name}_glow"},
                "forge_data": {"layers": {"1": {"block_light": 15, "sky_light": 15}}}})
    for name, draw in BLOCKS.items():
        gw.configure(4)
        images[name] = draw().image()
        images[name + "_glow"] = draw(True).image()
        for n in (name, name + "_glow"):
            os.makedirs(f"{ASSETS}/textures/block", exist_ok=True)
            images[n].save(f"{ASSETS}/textures/block/{n}.png")
        faces = ("north", "south", "east", "west", "up", "down")
        write(f"{ASSETS}/models/block/{name}.json", {
            "parent": "minecraft:block/block", "render_type": "minecraft:cutout",
            "textures": {"particle": f"noirm:block/{name}", "all": f"noirm:block/{name}", "hot": f"noirm:block/{name}_glow"},
            "elements": [
                {"from": [0, 0, 0], "to": [16, 16, 16], "faces": {f: {"texture": "#all", "cullface": f} for f in faces}},
                {"from": [0, 0, 0], "to": [16, 16, 16], "shade": False,
                 "faces": {f: {"texture": "#hot", "cullface": f, "forge_data": {"block_light": 15, "sky_light": 15}} for f in faces}}]})
        write(f"{ASSETS}/blockstates/{name}.json", {"variants": {"": {"model": f"noirm:block/{name}"}}})
        write(f"{ASSETS}/models/item/{name}.json", {"parent": f"noirm:block/{name}"})
    held = held_nodachi().image()
    held.save(f"{ASSETS}/textures/item/held/star_nodachi.png")
    lit = held_nodachi(True).image()
    lit.save(f"{ASSETS}/textures/item/held/star_nodachi_glow.png")
    _, length, grip, _ = gh.HELD["nodachi"]
    write(f"{ASSETS}/models/item/star_nodachi.json", gh.model("star_nodachi", length, grip, True))
    if "--preview" in sys.argv:
        out = sys.argv[sys.argv.index("--preview") + 1]
        names = list(ITEMS) + list(BLOCKS)
        sheet = Image.new("RGBA", (7 * 264, 4 * 264), (0x76, 0x76, 0x76, 255))
        for i, n in enumerate(names):
            ox, oy = (i % 7) * 264 + 4, (i // 7) * 528 + 4
            both = images[n].copy()
            both.alpha_composite(images[n + "_glow"])
            sheet.alpha_composite(both.resize((256, 256), Image.NEAREST), (ox, oy))
            sheet.alpha_composite(both.resize((32, 32), Image.BOX), (ox, oy + 262))
            sheet.alpha_composite(both.resize((16, 16), Image.BOX), (ox + 40, oy + 262))
        h = held.copy()
        h.alpha_composite(lit)
        sheet.alpha_composite(h.resize((h.width * 2, h.height * 2), Image.NEAREST), (100, 270))
        sheet.save(out)
    print("star metal:", len(images) + 2, "textures")


if __name__ == "__main__":
    main()
