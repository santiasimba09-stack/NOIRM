"""Vests of the villages and the clans' plates."""
import numpy as np

import gen_look as gl
from basics import BASE, LIT, SHADE, crease, fan, garment, lames, pouches, side_shade, swirl
from clothes import INKY, arms, base, body, collar, folds, fur, legs, mirror, sash, tails

STEEL, STEEL_LIT, STEEL_DARK = "#8d95a1", "#cdd3db", "#4c525e"


def rivets(q, spots, c="#3a3f49"):
    for x, y in spots:
        q["raw"].ell(x, y, .13, .13, c)


def steel(q):
    r = q["raw"]
    r.fill(STEEL)
    r.poly([(0, 0), (q.w, 0), (q.w, q.h * .22), (0, q.h * .5)], STEEL_LIT)
    r.rect(0, q.h - .16, q.w, .16, STEEL_DARK)


VEST = [(0, .3, .45, .45), (1.2, .6, .75, .75), (6, .72, .85, .85), (9.6, .62, .75, .75), (9.9, .45, .55, .55)]


def vest(gid, *colours, paint=None, rows=None, neck=True, bags=3, low=False, pads=None, opening=None, also=None, seams=(6.8, 9.2), **more):
    def build(g):
        def b(q):
            c = q[0]
            c.fill(BASE)
            side_shade(c)
            for y in seams:
                c.rect(0, y, q.w, .13, 3.0)
                c.rect(0, y + .13, q.w, .13, LIT)
            if q.name in ("front", "back"):
                crease(c, [(.8, 7.4), (1.6, 8.0), (3.0, 8.3)], SHADE, .24)
                crease(c, [(7.2, 9.8), (6.2, 10.6), (5.0, 10.8)], SHADE, .24)
            else:
                c.rect(1.7, 0, .5, 12, SHADE)
            c.rect(0, 11.6, q.w, .4, 3.0)
            if paint:
                paint(q)
        g.shell("body", rows or VEST, b, r=.9, opening=opening)
        for s in (-1, 1):
            for i in range(bags):
                g.box("body", (s * (1.05 + 1.12 * i), 3.35, -3.05 + .05 * i * i), (1.0, 2.6, .75), pouches, bevel=.2)
            if low:
                g.box("body", (s * 2.2, 8.4, -2.95), (2.4, 1.5, .5), pouches, bevel=.18)
        for bone in pads or ():
            def pad(q):
                c = q[0]
                base(q)
                c.rect(0, 7, q.w, .8, SHADE)
                c.rect(0, 11, q.w, 1, 3.2)
            g.shell(bone, [(-.45, .3, .35, .35, .3), (.1, .75, .7, .7, .3), (1.7, .7, .65, .65, .2)], pad, r=.9, cap=.3)
        if neck:
            def coll(q):
                c = q[0]
                c.fill(BASE)
                c.rect(0, 0, q.w, 3, LIT)
                c.rect(0, 7.8, q.w, 4.2, SHADE)
                for x in np.arange(.7, q.w, 1.35):
                    c.rect(x, 0, .13, 12, 2.9)
            g.shell("body", [(-1.2, .45, 2.0, 2.2), (-1.4, .8, 2.4, 2.55), (-.5, .9, 2.4, 2.6), (.3, .85, 1.7, 1.8), (.8, .5, .8, .8)], coll, r=1.3, opening=lambda t: (3.0, 5.0), rim=.4)
        if also:
            also(g)
    garment(gid, "armor_chest", *colours, **more)(build)


def zip_(q, x=4.0):
    if q.name == "front":
        q[0].rect(x - .07, 0, .14, 12, 3.8)
        for i in range(16):
            q["raw"].rect(x - .2, .3 + .75 * i, .4, .3, "#a9aeb5")


def spiral(q, r=1.6):
    if q.name == "back":
        q[2].ell(4, 3.6, r, r, BASE)
        swirl(q["raw"], 4, 3.6, r * .84, "#f0e9dc", .34, 2.0)


def cut_side(q, side="right"):
    """A vest that covers one shoulder only."""
    from clothes import _hole
    if q.name in ("front", "back"):
        m = (lambda x: x) if (q.name == "front") == (side == "right") else (lambda x: 8 - x)
        _hole(q, [(m(-.1), -.1), (m(4.6), -.1), (m(1.7), 3.0), (m(-.1), 4.3)])
        q[1].stroke([(m(4.6), 0), (m(1.7), 3.0), (m(0), 4.3)], .3, .3, BASE, .34)
    elif q.name == side:
        _hole(q, [(-.1, -.1), (4.1, -.1), (4.1, 4.3), (-.1, 4.3)])
        q[1].rect(0, 4.2, 4, .34, BASE)


vest("vest_jonin", "#4b5a38", "#66784c", "#b8322c", paint=lambda q: (zip_(q), spiral(q)), low=True, pads=("arms",))
vest("vest_sand", "#c2a26c", "#8a6a3c", "#6b4a2a", bags=0, neck=False, paint=lambda q: (cut_side(q), q.name == "front" and (q[1].rect(4.4, 5.2, 2.6, 1.6, .8), q[1].rect(4.4, 5.2, 2.6, .5, LIT))),
     pads=("larm",), also=lambda g: g.box("body", (2.9, 1.3, -3.05), (1.5, 1.1, .4), None, bevel=.12, ch=1))
vest("vest_snow", "#dfe5ec", "#9fb4cc", "#4a6fa5", paint=lambda q: (zip_(q), q[2].rect(0, 5.4, q.w, .5, BASE)), bags=2, pads=("arms",),
     also=lambda g: fur(g, "body", [(4.2 * np.cos(a), -.3 - .4 * np.sin(a), 2.9 * np.sin(a) + .2) for a in np.linspace(-np.pi / 2 + .35, 1.5 * np.pi - .35, 12)], .75, rigid=0))


def mist(q):
    for x in np.arange(.35, q.w, .72):
        q[1].rect(x, 0, .2, 11.6, BASE)
    if q.name == "front":
        q[0].rect(3.93, 0, .14, 12, 3.6)


vest("vest_mist", "#8b98a6", "#76838f", "#3c5468", paint=mist, bags=0, seams=(9.2,), pads=("arms",), also=lambda g: sash(g, 2, (9.4, 10.3), .85))
vest("vest_cloud", "#e6e3da", "#b9b4a6", "#8f2430", paint=lambda q: (cut_side(q), q.name == "front" and [q[1].rect(0, y, 8, .3, BASE) for y in (5.4, 7.4)]), bags=0, neck=False, seams=(9.2,),
     also=lambda g: (g.box("body", (2.6, 1.4, -3.05), (2.2, .9, .5), None, bevel=.12, ch=1), sash(g, 2, (9.6, 10.5), .85)))
vest("vest_stone", "#8a4a32", "#5e3022", "#c9a767", paint=lambda q: (zip_(q, 5.0), q.name == "front" and q[1].poly([(5, 0), (6.4, 0), (6.2, 3.4), (5, 4.4)], .8)), bags=0, low=True, neck=True, pads=("larm",))
vest("vest_shadow", "#4b5a3a", "#66784c", "#23252e", paint=lambda q: (zip_(q), q.name == "back" and (q[2].ring(4, 3.6, 1.5, .3, BASE), q[2].stroke([(2.6, 3.6), (4, 2.8), (5.4, 3.6)], .1, .1, BASE, .3), q[2].stroke([(2.6, 3.6), (4, 4.4), (5.4, 3.6)], .1, .1, BASE, .3))), low=True)
vest("vest_whirl", "#7c3a24", "#a35a34", "#e9b46a", paint=lambda q: (zip_(q), q.name == "back" and swirl(q[2], 4, 4.4, 2.1, BASE, .5, 2.2)), bags=2, low=True, pads=("arms",))
vest("vest_strap", "#e6e3da", "#b9b4a6", "#2a2c35", bags=0, neck=False, seams=(9.0,), paint=lambda q: (cut_side(q, "left"), q.name in ("front", "back") and q[2].poly([(0, 7.2), (8, 5.6), (8, 6.6), (0, 8.2)], BASE)),
     also=lambda g: sash(g, 2, (9.4, 10.4), .85))


@garment("armour_white", "armor_chest", "#cfd3d8", "#8b919b", "#23252e")
def _(g):
    """The masked guards' white plates over black."""
    def b(q):
        base(q)
        c = q[0]
        for y in (2.6, 5.2, 7.8):
            c.rect(0, y, q.w, .18, 3.2)
            c.rect(0, y + .18, q.w, .25, LIT)
        if q.name in ("front", "back"):
            for m in mirror(q):
                q[2].poly([(m(1.0), 0), (m(2.4), 0), (m(2.2), 2.6), (m(1.2), 2.6)], BASE)
        c.rect(0, 11.4, q.w, .6, 2.6)
    g.shell("body", [(.6, .25, .4, .4), (1.6, .5, .65, .65), (6, .55, .7, .7), (8.6, .5, .62, .62)], b, r=.8, rim=.3)
    sash(g, 2, (8.9, 9.8), .5)

    def guard(q):
        base(q)
        q[0].rect(0, 0, q.w, 2, LIT)
        q[0].rect(0, 10.6, q.w, 1.4, 2.8)
    g.shell("arms", [(6.2, .28, .3, .3, .15), (7, .42, .42, .42, .2), (10.4, .36, .38, .38, .2)], guard, r=.7)
    g.limbs("arms", lambda q: (q[2].rect(0, 5.4, q.w, .5, BASE), q[2].rect(0, 10.4, q.w, 1.0, BASE)))


@garment("armour_first", "armor_chest", "#a8321f", "#2f3a58", "#c9a24a")
def _(g):
    """The forest clan's laced plates: broad shoulder boards, a guard for the jaw."""
    def b(q):
        lames(q, 5)
        if q.name in ("front", "back"):
            q[2].rect(0, 0, q.w, .4, BASE)
        q[2].rect(0, 11.6, q.w, .4, BASE)
    g.shell("body", [(1.0, .4, .62, .62), (3.2, .55, .85, .8), (9.2, .45, .68, .68)], b, r=.8, rim=.35)
    for s in (-1, 1):
        g.box("body", (s * 2.9, 1.0, -2.75), (1.2, 1.4, .4), lambda q: (q[1].fill(BASE), q[1].rect(0, 0, .15, q.h, LIT)), bevel=.12)
    collar(g, 1.5, .55, ch=0, open_=(1.6, 6.4), extra=lambda q: lames(q, 2))
    sash(g, 1, (9.2, 10.2), .6)

    def board(q):
        lames(q, 1, True, 0, q.h, 1.0) if q.name in ("front", "back", "left", "right") else q[0].fill(LIT)
    for i in range(4):
        g.box("arms", (4.95 + .16 * i, .5 + 1.35 * i, 0), (.45, 1.6, 5.2 + .15 * i), board, turn=(0, 0, -10), bevel=.12, rigid=1.0)
    g.box("arms", (4.55, -.45, 0), (.6, .5, 5.2), lambda q: q[2].fill(BASE), turn=(0, 0, -10), bevel=.15, rigid=1.0)


def thigh(gid, *colours, laps=4, **more):
    @garment(gid, "armor_legs", *colours, **more)
    def _(g):
        def board(q):
            lames(q, 1, True, 0, q.h, 1.0) if q.name in ("front", "back", "left", "right") else q[0].fill(LIT)
        for i in range(laps):
            y = .1 + 1.45 * i
            g.box("legs", (2.05, y, -2.95 - .13 * i), (3.7, 1.7, .4), board, turn=(-5, 0, 0), bevel=.12, rigid=1.0)
            g.box("legs", (4.75 + .13 * i, y, 0), (.4, 1.7, 3.9), board, turn=(0, 0, -5), bevel=.12, rigid=1.0)
            g.box("legs", (2.05, y, 2.95 + .13 * i), (3.7, 1.7, .4), board, turn=(5, 0, 0), bevel=.12, rigid=1.0)
        g.shell("body", [(10.6, .5, .7, .7), (11.6, .55, .75, .75)], lambda q: (q[1].fill(BASE), q[1].rect(0, 0, q.w, 3, LIT), q[1].rect(0, 9.6, q.w, 2.4, 3.2)), r=.8, rim=.2)


thigh("tassets", "#a3231f", "#1f2129", "#c9a24a")


@garment("greaves", "armor_feet", "#23252e", "#a3231f", "#c9a24a")
def _(g):
    """Shin plates over soft shoes."""
    g.limbs("legs", lambda q: (q[0].rect(0, 9.4, q.w, 2.6, BASE), q[0].rect(0, 9.4, q.w, .2, LIT)))
    g.shell("legs", [(5.6, .35, .5, .35, .04), (6.4, .45, .65, .4, .04), (10.2, .4, .5, .38, .04)], lambda q: (lames(q, 4, True), q[2].rect(0, 0, q.w, .7, BASE)), r=.8, rim=.25)
    g.box("legs", (2.0, 5.5, -2.7), (2.4, 1.7, .6), lambda q: (q[0].fill(BASE), q[2].rect(0, 0, q.w, .25, BASE), q[0].rect(0, .3, q.w, .4, LIT)), bevel=.3, rigid=4)
    g.shell("legs", [(11.45, .16, .3, .18, .04), (12.0, .2, .38, .2, .04)], lambda q: q[0].fill(3), r=.8, rim=0, rigid=11.7)


@garment("shin_guards", "legs", "#23252e", "#23252e", "#b9c0ca")
def _(g):
    g.limbs("legs", lambda q: (q[0].rect(0, 5.8, q.w, 4.8, BASE), q[0].rect(0, 5.8, q.w, .16, LIT), [q[0].rect(0, y, q.w, .4, 3) for y in (6.6, 9.4)]))

    def plate(q):
        steel(q)
        q["raw"].rect(q.w * .48, 0, .14, q.h, "#6b727e")
        rivets(q, [(.35, .35), (q.w - .35, .35), (.35, q.h - .4), (q.w - .35, q.h - .4)])
    g.box("legs", (2.0, 8.1, -2.25), (3.0, 4.0, .5), plate, bevel=.18, tone="#5b626e")


@garment("armour_samurai", "armor_chest", "#23242c", "#8f2430", "#c9a24a")
def _(g):
    """A samurai's cuirass: thick, ribbed, heavy at the shoulders."""
    def b(q):
        lames(q, 6, True, 0, 12, 1.1)
        if q.name == "front":
            q[2].ell(4, 3.2, 1.0, 1.0, BASE)
            q[0].ell(4, 3.2, .7, .7, 2)
            q[2].stroke([(4, 2.4), (4, 4.0)], .1, .1, BASE, .2)
            q[2].stroke([(3.2, 3.2), (4.8, 3.2)], .1, .1, BASE, .2)
        q[2].rect(0, 0, q.w, .5, BASE)
        q[2].rect(0, 11.5, q.w, .5, BASE)
    g.shell("body", [(.6, .5, .8, .8), (2.8, .85, 1.25, 1.1), (6, .8, 1.15, 1.05), (9.6, .65, .95, .95)], b, r=1.0, rim=.4)
    collar(g, 1.0, .7, open_=(2.4, 5.6), extra=lambda q: lames(q, 2))
    sash(g, 1, (9.5, 10.5), .85, .0001)


def pauldrons(g, laps=5, tilt=-9, wide=5.6, out=5.0):
    def board(q):
        if q.name in ("front", "back", "left", "right"):
            lames(q, 1, True, 0, q.h, 1.0)
        else:
            q[0].fill(LIT)
    for i in range(laps):
        g.box("arms", (out + .15 * i, .45 + 1.3 * i, 0), (.5, 1.6, wide + .15 * i), board, turn=(0, 0, tilt), bevel=.12, rigid=1.0)
    g.box("arms", (out - .45, -.55, 0), (.7, .6, wide), lambda q: q[2].fill(BASE), turn=(0, 0, tilt), bevel=.18, rigid=1.0)
    g.box("arms", (out - 1.6, -.75, 0), (2.4, .5, wide - .8), lambda q: (q[0].fill(LIT), q[0].rect(0, 0, q.w, .3, 0)), turn=(0, 0, 8), bevel=.18, rigid=1.0)


garment("pauldrons", "armor_chest", "#23242c", "#8f2430", "#c9a24a")(lambda g: pauldrons(g))


@garment("armour_heavy", "armor_chest", "#8f2a20", "#3a2a24", "#e9e4d8")
def _(g):
    """Round steel-studded armour of the big eaters."""
    def b(q):
        base(q)
        c = q[0]
        for x in np.arange(.5, q.w, 1.0):
            for y in np.arange(.8, 12, 1.6):
                q["raw"].ell(x, y, .2, .2, "#5e2018")
                q["raw"].ell(x - .04, y - .05, .13, .13, "#c9a24a")
        if q.name in ("front", "back"):
            q[2].ell(4, 5, 2.0, 2.0, BASE)
            q["raw"].stroke([(4, 3.4), (4, 6.6)], .2, .2, INKY, .3)
            q["raw"].stroke([(2.7, 4.3), (4, 3.5), (5.3, 4.3)], .1, .1, INKY, .3)
            q["raw"].stroke([(3.0, 5.4), (5.0, 5.4)], .16, .16, INKY, .24)
        q[1].rect(0, 0, q.w, .6, BASE)
        q[1].rect(0, 11.3, q.w, .7, BASE)
    g.shell("body", [(.4, .5, .8, .8), (3, .95, 1.5, 1.2), (6.4, 1.1, 1.75, 1.3), (9.8, .8, 1.2, 1.05)], b, r=1.3, rim=.4)

    def pad(q):
        steel(q)
    g.shell("arms", [(-.6, .3, .4, .4, .2), (.1, .9, .85, .85, .3), (3.0, 1.0, .95, .95, .25)], lambda q: (base(q), q[1].rect(0, 10.6, q.w, 1.4, BASE)), r=1.0, cap=.4)
    sash(g, 1, (9.7, 10.7), .95, .0001)


@garment("suit_weighted", "armor_chest", "#5b5348", "#3b352d", "#8d95a1")
def _(g):
    """A training vest full of iron bars."""
    def b(q):
        base(q)
        q[1].rect(0, 0, q.w, .6, BASE)
        q[1].rect(0, 11.2, q.w, .8, BASE)
    g.shell("body", [(.4, .4, .6, .6), (1.6, .8, .95, .95), (9.0, .8, .95, .95), (9.6, .5, .6, .6)], b, r=.9, rim=.35)
    for s in (-1, 1):
        for y in (2.6, 5.2, 7.8):
            for z in (-3.15, 3.15):
                g.box("body", (s * 2.0, y, z), (3.2, 1.9, .6), lambda q: (q[0].fill(BASE), q[0].rect(0, 0, q.w, .3, LIT), q["raw"].rect(.3, .55, q.w - .6, q.h - 1.0, STEEL), q["raw"].rect(.3, .55, q.w - .6, .25, STEEL_LIT)), bevel=.15)
        g.box("body", (s * 2.8, .5, 0), (1.5, .6, 5.8), None, bevel=.18, ch=1)


def star(gid, slot, build):
    garment(gid, slot, "#2a3160", "#5a6fd0", "#cfe0ff", glow=True)(build)


def night(q, seed=2):
    """Dark star metal: edges of light, a few sparks."""
    base(q)
    r = np.random.default_rng(seed + ord(q.name[0]))
    for _ in range(int(q.w * q.h / 5)):
        x, y = r.uniform(.3, q.w - .3), r.uniform(.3, q.h - .3)
        q[2].ell(x, y, .07, .07, 0)
    q[1].rect(0, 0, q.w, .4, BASE)
    q[1].rect(0, q.h - .4, q.w, .4, BASE)


def _star_chest(g):
    def b(q):
        night(q)
        if q.name in ("front", "back"):
            q[1].poly([(4, 1.4), (4.6, 4.2), (7.2, 5), (4.6, 5.8), (4, 9), (3.4, 5.8), (.8, 5), (3.4, 4.2)], BASE)
            q[2].poly([(4, 2.8), (4.3, 4.7), (5.6, 5), (4.3, 5.3), (4, 7.4), (3.7, 5.3), (2.4, 5), (3.7, 4.7)], 0)
    g.shell("body", [(.4, .4, .6, .6), (2.6, .7, 1.0, .9), (9.4, .5, .72, .72)], b, r=.9, rim=.35)
    g.shell("arms", [(-.6, .3, .4, .4, .2), (.0, .85, .8, .8, .3), (3.4, .75, .7, .7, .25)], night, r=1.0, cap=.5)
    g.shell("arms", [(7, .4, .42, .42, .2), (10.6, .45, .45, .45, .2)], night, r=.8)


star("star_plate", "armor_chest", _star_chest)
star("star_legs", "armor_legs", lambda g: (g.shell("legs", [(.2, .4, .5, .5, .04), (5.4, .55, .62, .62, .04)], night, r=.8), g.shell("body", [(9.6, .5, .7, .7), (12, .55, .75, .75)], night, r=.8)))
star("star_boots", "armor_feet", lambda g: (g.shell("legs", [(7, .4, .5, .45, .04), (11.2, .45, .6, .5, .04)], night, r=.8), g.box("legs", (2.2, 11.2, -.5), (4.4, 1.6, 5.8), night, bevel=.5, rigid=11.3)))
star("star_helm", "armor_head", lambda g: g.shell("head", [(-8.5, .1, .1, .1), (-7.8, .6, .6, .6), (-4.6, .65, .65, .65), (-2.4, .6, .6, .65)], lambda q: night(q, 5), r=1.2, cap=1.0, opening=lambda t: (4, 4) if t < .42 else (.9, 7.1)))


@garment("tights_leg", "legs", "#23252e", item=True, price=15)
def _(g):
    gl.pants(9.0)(g.skin[0])
    g.uses_skin = True
