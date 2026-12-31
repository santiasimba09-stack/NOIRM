#!/usr/bin/env python3
"""Every garment of the mod (docs/WAVE_WARDROBE.md): python3 tools/wear/gen_wear.py [names...]. The drawing tools are in wear_kit.py."""
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from wear_kit import DARK, LINE, SHADE, SKIN, Garment, write_all  # noqa: E402

import gen_look as gl  # noqa: E402
from gen_look import crease  # noqa: E402

BASE, LIT, SEAM = SKIN, 0.3, 3.1


def garment(gid, slot, *colours, **more):
    def add(fn):
        g = Garment(gid, slot, list(colours), build=fn, **more)
        return g
    return add


# ------------------------------------------------------------------ cloth

def hem(q, y, c=SEAM, lit=LIT):
    q.stroke([(0, y - .2), (q.w / 2, y - .12), (q.w, y - .2)], .10, .10, lit, .13)
    q.stroke([(0, y - .03), (q.w / 2, y + .03), (q.w, y - .03)], .11, .11, c, .14)


def drape(q, y0, y1, n=3, seed=0, c=SHADE, w=.34, lean=.5):
    """Long soft folds falling down."""
    r = np.random.default_rng(seed + ord(q.name[0]))
    for i in range(n):
        x = q.w * (i + .5 + r.uniform(-.25, .25)) / n
        a, b = y0 + r.uniform(0, .25) * (y1 - y0), y1 - r.uniform(0, .3) * (y1 - y0)
        q.stroke([(x, a), (x + r.uniform(-lean, lean) * .5, (a + b) / 2), (x + r.uniform(-lean, lean), b)], .03, .05, c, w)
        q.stroke([(x + w * .8, a + .3), (x + w * .8 + r.uniform(-lean, lean) * .3, (a + b) / 2)], .02, .02, LIT, w * .55)


def bunch(q, y0, y1, n=3, seed=0):
    """Folds pushed together above a cuff."""
    r = np.random.default_rng(seed + ord(q.name[0]))
    for i in range(n):
        y = y0 + (y1 - y0) * (i + .3) / n
        a, b = r.uniform(-.1, .25) * q.w, r.uniform(.7, 1.1) * q.w
        s = r.choice([-1, 1]) * .25
        q.stroke([(a, y - s), ((a + b) / 2, y + .32), (b, y + s)], .04, .04, SHADE if i % 2 else 2.4, .34)
        q.stroke([(a + .3, y - s - .22), ((a + b) / 2, y + .05), (b - .3, y + s - .22)], .02, .02, LIT, .15)


def side_shade(q, c=SHADE):
    """The shadow side of the body: a cel edge down one side."""
    h = 12 if q.h > 9 else 8
    if q.name == "left":
        q.poly([(q.w * .35, 0), (q.w, 0), (q.w, h), (q.w * .5, h), (q.w * .3, h * .5)], c)
    elif q.name == "front":
        q.poly([(q.w, 0), (q.w * .86, h * .2), (q.w * .9, h * .5), (q.w * .82, h * .75), (q.w * .87, h), (q.w, h)], c)
    elif q.name == "back":
        q.poly([(0, 0), (q.w * .1, h * .3), (q.w * .06, h * .6), (q.w * .12, h), (0, h)], c)


def fan(q, x, y, r, red="#c22b2b", white="#f2efe8"):
    """A round paper fan."""
    a = np.linspace(np.pi, 2 * np.pi, 20)
    q.ell(x, y, r + .14, r * .98 + .14, "#1b1c24")
    q.ell(x, y, r, r * .98, white)
    q.poly([(x + r * np.cos(t), y + r * .98 * np.sin(t)) for t in a] + [(x + r, y + r * .12), (x + r * .5, y + r * .3), (x, y + r * .36), (x - r * .5, y + r * .3), (x - r, y + r * .12)], red)
    q.poly([(x - .26, y + r * .8), (x + .26, y + r * .8), (x + .22, y + r * 1.75), (x - .22, y + r * 1.75)], "#1b1c24")
    q.poly([(x - .14, y + r * .8), (x + .14, y + r * .8), (x + .11, y + r * 1.68), (x - .11, y + r * 1.68)], white)


def swirl(q, x, y, r, c, w=.34, turns=2.2):
    t = np.linspace(.15, 1, 26)
    a = t * turns * 2 * np.pi
    q.stroke(np.stack([x + r * t * np.cos(a), y + r * t * np.sin(a)], 1)[::3], w * .4, w * .7, c, w)


# ------------------------------------------------------------------ under-shirts

@garment("net_shirt", "under", "#2a2b33", "#2a2b33", "#15161b", sleeve=5.2)
def _(g):
    def net(q, y0, y1):
        m = q[0].mask([(0, y0), (q.w, y0), (q.w, y1), (0, y1)])
        for i in range(-12, 22):
            y = i * .8
            q[0].stroke([(0, y), (q.w, y + q.w)], .11, .11, 1.6, .11, m)
            q[0].stroke([(q.w, y), (0, y + q.w)], .11, .11, 1.6, .11, m)

    def body(q):
        if q.name in ("front", "back"):
            net(q, .5, 11.5)
            q[0].stroke([(2.0, 0), (2.8, .8), (4, 1.05), (5.2, .8), (6, 0)], .2, .2, SHADE, .3)
        else:
            net(q, 0, 11.5)
        q[0].rect(0, 11.2, q.w, .35, SHADE)
    g.on("body", body)

    def arm(q):
        net(q, 0, 5)
        q[0].rect(0, 4.9, q.w, .35, BASE)
        q[0].rect(0, 5.2, q.w, .1, 3)
    g.limbs("arms", arm)


@garment("tank", "under", "#1f2027")
def _(g):
    def body(q):
        c = q[0]
        if q.name in ("front", "back"):
            low = 2.4 if q.name == "front" else 1.2
            c.poly([(1.2, 0), (2.3, 0), (2.9, low * .75), (4, low), (5.1, low * .75), (5.7, 0), (6.8, 0), (7.2, 2.2), (8, 3.3), (8, 11.6), (0, 11.6), (0, 3.3), (.8, 2.2)], BASE)
            if q.name == "front":
                gl.folds_front(c)
                c.poly([(0, 0), (1.2, 0), (.8, 2.2), (0, 3.3)], 0, soft=0)
                for z in ([(0, 0), (1.15, 0), (.75, 2.2), (0, 3.2)], [(8, 0), (6.85, 0), (7.25, 2.2), (8, 3.2)]):
                    c.on.paste(0, (0, 0), _mask(c, z))
            else:
                crease(c, [(4, 2.4), (3.95, 5), (4, 9)], SHADE, .2)
                crease(c, [(1.6, 4), (2.8, 5), (2.6, 7)], SHADE, .24)
                crease(c, [(6.4, 4), (5.2, 5), (5.4, 7)], SHADE, .24)
            c.stroke([(2.3, 0), (2.9, low * .75), (4, low), (5.1, low * .75), (5.7, 0)], .1, .1, LIT, .16)
        else:
            c.rect(0, 3.3, 4, 8.3, BASE if q.name == "right" else SHADE)
            c.stroke([(0, 3.35), (4, 3.35)], .1, .1, LIT, .12)
        c.rect(0, 11.5, q.w, .14, 3.4)
    g.on("body", body)


def _mask(c, pts):
    from PIL import Image
    return Image.fromarray(c.mask(pts))


for kind, name, sleeve in (("tee", "tee", 3.6), ("longsleeve", "shirt_long", 10.2), ("turtleneck", "shirt_neck", 10.2)):
    garment(name, "under", "#2b3350", sleeve=sleeve)(lambda g, kind=kind: (gl.shirt(kind)(g.skin[0]), setattr(g, "uses_skin", True)))


# ------------------------------------------------------------------ trousers

@garment("pants_ninja", "bottom", "#2b3350", leg=10.3)
def _(g):
    gl.pants(10.3)(g.skin[0])
    g.uses_skin = True


def hips(g, loose=.35, c=0):
    """The seat of loose trousers."""
    def paint(q):
        p = q[c]
        p.fill(BASE)
        side_shade(p)
        if q.name in ("front", "back"):
            p.stroke([(4, 1.5), (4, 12)], .12, .12, 2.8, .14)
            crease(p, [(1.2, 3), (2.4, 8), (3.6, 11)], SHADE, .3)
            crease(p, [(6.8, 3), (5.6, 8), (4.4, 11)], SHADE, .3)
        p.rect(0, 0, q.w, 2.6, LIT)
        p.rect(0, 2.6, q.w, .5, SEAM)
    g.shell("body", [(9.0, loose * .6, loose * .7, loose * .7), (10.4, loose, loose * 1.2, loose * 1.2), (12.05, loose, loose * 1.3, loose * 1.3)], paint, r=.6, rim=.2)


@garment("pants_wide", "bottom", "#f0ece2", "#22232b", "#22232b", leg=11)
def _(g):
    """Very wide trousers gathered at the ankle."""
    hips(g, .4)

    def leg(q):
        c = q[0]
        c.fill(BASE)
        side_shade(c)
        if q.name in ("front", "back"):
            for x0, x1, x2, w in ((.7, 1.3, .8, .5), (2.1, 2.3, 1.7, .4), (3.2, 2.9, 3.3, .42)):
                c.stroke([(q.g(x0), .3), (q.g(x1), 4.5), (q.g(x2), 9.4)], .05, .1, SHADE, w)
            c.stroke([(q.g(2.75), .6), (q.g(2.9), 4), (q.g(2.5), 8)], .03, .03, LIT, .3)
            c.stroke([(q.g(1.1), 1.4), (q.g(1.9), 5), (q.g(1.4), 8.6)], .03, .03, 2.7, .16)
        else:
            drape(c, .4, 9.4, 3, 3, SHADE, .42)
        bunch(c, 8.4, 11, 3, 5)
        q[1].rect(0, 11.05, q.w, 1.0, BASE)
        q[1].rect(0, 11.05, q.w, .16, LIT)
        q[1].rect(0, 10.95, q.w, .12, 3.4)
    g.shell("legs", [(0, .4, .5, .5), (2, .62, .72, .74), (5, 1.0, 1.05, 1.1), (7.6, 1.38, 1.35, 1.45), (8.9, 1.5, 1.45, 1.6), (9.7, 1.2, 1.15, 1.3), (10.15, .5, .5, .55), (10.6, .4, .45, .45)],
            leg, r=1.0, rim=.15)


@garment("shorts_loose", "bottom", "#ece8dd", leg=7.2)
def _(g):
    hips(g, .3)

    def leg(q):
        c = q[0]
        c.fill(BASE)
        side_shade(c)
        drape(c, .5, 11, 2, 8, SHADE, .4)
        if q.name in ("front", "back"):
            crease(c, [(q.g(.2), .6), (q.g(2.2), 3.2)], 2.6, .22)
        hem(c, 11.95)
    g.shell("legs", [(0, .28, .4, .4, .05), (3, .6, .7, .7, .1), (7.2, .85, .9, .95, .15)], leg, r=.7)


# ------------------------------------------------------------------ feet

@garment("sandals", "feet", "#2b3452", "#434f74", "#181e32")
def _(g):
    def paint(q):
        c, w, x = q[0], q.w, q.f
        c.poly([(0, 9.9), (w * .5, 9.7), (w, 9.9), (w, 12), (0, 12)], BASE)
        c.stroke([(0, 9.95), (w * .5, 9.75), (w, 9.95)], .13, .13, LIT, .16)
        c.stroke([(0, 10.2), (w * .5, 10.0), (w, 10.2)], .07, .07, 3, .09)
        if q.name == "front":
            c.on.paste(0, tuple(int(k * 48) for k in (.4, 11.0, w - .4, 11.6)))
            c.stroke([(.35, 11.0), (w - .35, 11.0)], .09, .09, 3.6, .11)
        elif q.x.flat:
            c.poly([(x(1.7), 10.8), (x(2.8), 10.6), (x(2.6), 11.35), (x(1.8), 11.4)], 3)
        elif q.name == "back":
            c.rect(w / 2 - .5, 10.0, 1.0, 1.6, SHADE)
    g.limbs("legs", paint)
    g.shell("legs", [(11.45, .16, .3, .18, .08), (12.0, .2, .38, .2, .1)], lambda q: (q[2].fill(1.6), q[2].rect(0, 0, q.w, 3, .5)), r=.8, rim=0, rigid=11.7)


@garment("trainers", "feet", "#e9e6df", "#1d1e25", "#d23b34")
def _(g):
    """Chunky street shoes with a high collar."""
    def sock(q):
        q[1].rect(0, 9.6, q.w, 2.4, BASE)
        q[1].rect(0, 9.6, q.w, .16, LIT)
    g.limbs("legs", sock)

    def ankle(q):
        c = q[0]
        c.fill(BASE)
        side_shade(c)
        c.rect(0, 0, q.w, 1.8, LIT)
        c.rect(0, 1.8, q.w, .7, 3)
        if q.name == "front":
            q[1].poly([(.9, 2), (3.1, 2), (3.4, 12), (.6, 12)], BASE)
            for i in range(3):
                q[0].stroke([(.7, 3.5 + 3 * i), (3.3, 4.5 + 3 * i)], .3, .3, 0, .5)
        elif q.x.outer:
            q[2].poly([(q.f(1.0), 5), (q.f(3.4), 3.4), (q.f(3.4), 6.0), (q.f(1.4), 8)], BASE)
    g.shell("legs", [(9.9, .35, .3, .4, .15), (10.9, .42, .55, .5, .2)], ankle, r=.8, rim=.2, rigid=11.3)

    def shoe(q):
        c = q[0]
        c.fill(BASE)
        if q.name in ("left", "right"):
            f = (lambda x: x) if q.name == "left" else (lambda x: q.w - x)
            c.stroke([(f(1.5), 0), (f(1.9), q.h)], .07, .07, 2.8, .12)
            c.poly([(f(0), q.h * .55), (f(1.75), q.h * .7), (f(1.9), q.h), (f(0), q.h)], SHADE)
            q[2].poly([(f(2.6), q.h), (f(3.6), .1), (f(4.3), .1), (f(3.4), q.h)], BASE)
            c.stroke([(f(4.7), 0), (f(4.9), q.h)], .06, .06, SHADE, .12)
        elif q.name == "front":
            c.rect(0, 0, q.w, q.h * .4, LIT)
            c.rect(0, q.h * .75, q.w, q.h, SHADE)
        elif q.name == "top":
            q[1].rect(q.w * .3, 0, q.w * .4, q.h - 1.5, BASE)
            for y in np.arange(.4, q.h - 1.6, .7):
                q["raw"].stroke([(q.w * .22, y), (q.w * .78, y + .25)], .2, .2, "#f7f5ef", .24)
        elif q.name == "back":
            q[2].rect(q.w / 2 - .6, 0, 1.2, q.h, BASE)
    g.box("legs", (2.2, 10.75, -.5), (4.3, 1.7, 5.8), shoe, bevel=.45, rigid=11.3)

    def sole(q):
        q[0].fill(LIT)
        q[0].rect(0, q.h * .55, q.w, q.h, SHADE)
        q[0].rect(0, 0, q.w, .08, 3)
    g.box("legs", (2.25, 11.73, -.5), (4.45, .54, 6.2), sole, bevel=.12, rigid=11.3)


# ------------------------------------------------------------------ jackets, tunics

@garment("jacket_street", "top", "#23242c", "#e8e4da", "#c9362f", sleeve=10.2)
def _(g):
    """An open jacket, a size too big: dropped shoulders, wide sleeves, a high soft collar."""
    def body(q):
        c = q[0]
        c.fill(BASE)
        side_shade(c)
        if q.name == "back":
            crease(c, [(4, 3.2), (3.9, 6), (4.1, 10)], SHADE, .2)
            crease(c, [(1.0, 3), (2.6, 4.6), (2.2, 7)], SHADE, .36)
            crease(c, [(7.0, 3), (5.4, 4.6), (5.8, 7)], SHADE, .36)
            q[1].rect(0, 1.1, 8, .55, BASE)
            swirl(q[2], 4, 5.6, 1.9, BASE, .5, 1.8)
        elif q.name == "front":
            for m in (lambda x: x, lambda x: 8 - x):
                crease(c, [(m(.6), 3.2), (m(1.3), 5), (m(.8), 7.2)], SHADE, .36)
                q[1].rect(min(m(0), m(2.4)), 1.1, 2.4, .55, BASE)
                c.poly([(m(.5), 7.7), (m(1.7), 7.3), (m(1.75), 7.6), (m(.55), 8.0)], 3.2)
        else:
            drape(c, 1, 10, 2, 4, SHADE, .3)
            q[1].rect(0, 1.1, q.w, .55, BASE)
        c.rect(0, 10.6, q.w, 1.4, 1.6)
        c.rect(0, 10.5, q.w, .14, 3.4)
        for x in np.arange(.2, q.w, .4):
            c.rect(x, 10.75, .12, 1.2, 3)

    def opening(t):
        return 2.5 - .5 * t, 5.5 + .5 * t
    g.shell("body", [(.0, .35, .5, .5), (2.5, .75, .85, .85), (7, .95, 1.0, 1.05), (10, 1.05, 1.0, 1.1), (11.0, .7, .7, .75), (11.9, .65, .65, .7)], body, r=1.0, opening=opening, rim=.35)

    def arm(q):
        c = q[0]
        c.fill(BASE)
        side_shade(c)
        if q.name == "left":
            q[1].rect(1.25, 0, .5, 10.4, BASE)
            q[1].rect(2.25, 0, .5, 10.4, BASE)
        elif q.name in ("front", "back"):
            crease(c, [(q.g(.4), .6), (q.g(1.6), 2.0), (q.g(1.4), 3.6)], SHADE, .4)
        bunch(c, 4.8, 7.0, 2, 9)
        bunch(c, 8.0, 10.4, 3, 2)
        c.rect(0, 10.8, q.w, 1.2, 1.6)
        c.rect(0, 10.7, q.w, .14, 3.4)
        for x in np.arange(.2, q.w, .4):
            c.rect(x, 10.95, .12, 1.0, 3)
    g.shell("arms", [(-.25, .25, .3, .3, .0), (.4, .75, .7, .7, .2), (3, .95, .9, .95, .3), (6.5, 1.05, 1.05, 1.15, .45), (8.6, 1.15, 1.2, 1.25, .6), (9.4, .7, .75, .75, .4), (10.2, .55, .6, .6, .35)],
            arm, r=1.0, cap=.6)

    def collar(q):
        q[0].fill(1.5)
        q[0].rect(0, 0, q.w, 2.4, LIT)
        for x in np.arange(.2, q.w, .5):
            q[0].rect(x, 2.4, .1, 9.6, SHADE)
    g.shell("body", [(-1.1, .45, 1.1, 2.3), (-.4, .55, 1.0, 2.2), (.7, .3, .6, .6)], collar, r=1.3, opening=lambda t: (2.4 * t - .6 * (1 - t), 8.6 - 2.4 * t - .6 * t), rim=.35)


@garment("tunic_collar", "top", "#2c3557", "#2c3557", "#e9e6df", sleeve=4.2)
def _(g):
    """A loose short-sleeved tunic with a wide standing collar."""
    def body(q):
        c = q[0]
        c.fill(BASE)
        side_shade(c)
        if q.name == "front":
            gl.folds_front(c)
        elif q.name == "back":
            crease(c, [(1.0, 6.5), (2.4, 8), (2.1, 10.5)], SHADE, .36)
            crease(c, [(7.0, 6.5), (5.6, 8), (5.9, 10.5)], SHADE, .36)
            fan(q["raw"], 4, 3.6, 1.55)
        else:
            drape(c, 1, 11, 2, 1, SHADE, .32)
        hem(c, 11.9)
    g.shell("body", [(0, .2, .3, .3), (3, .4, .5, .45), (8, .6, .65, .65), (11.4, .8, .85, .85)], body, r=.8)

    def arm(q):
        c = q[0]
        c.fill(BASE)
        side_shade(c)
        drape(c, 3, 11, 2, 6, SHADE, .4)
        hem(c, 11.9)
    g.shell("arms", [(-.2, .15, .2, .2, 0), (.5, .55, .5, .5, .1), (4.2, .95, .95, 1.0, .4)], arm, r=.9, cap=.6)

    def collar(q):
        c = q[0]
        c.fill(BASE)
        side_shade(c)
        c.rect(0, 0, q.w, .9, LIT)
        c.rect(0, .95, q.w, .3, SHADE)
        if q.name in ("front", "back"):
            crease(c, [(1.4, 3), (1.9, 7), (1.6, 11)], SHADE, .4)
            crease(c, [(6.6, 3), (6.1, 7), (6.4, 11)], SHADE, .4)
    g.shell("body", [(-1.9, .95, 3.0, 3.0), (-1.0, .75, 2.75, 2.7), (.0, .55, 1.6, 1.6), (1.3, .25, .45, .45)], collar, r=1.5, opening=lambda t: (1.5 + 2.3 * t ** 1.2, 6.5 - 2.3 * t ** 1.2), rim=.35)


FLOWER = [(np.cos(a) * .5, np.sin(a) * .5) for a in np.linspace(-np.pi / 2, 1.5 * np.pi, 6)[:5]]


def flower(q, x, y, r=1.0, petals=1, heart=2):
    for px, py in FLOWER:
        q[petals].ell(x + px * r, y + py * r, .37 * r, .37 * r, BASE)
    for px, py in FLOWER:
        q[petals].stroke([(x, y), (x + px * r * .9, y + py * r * .9)], .05, .02, SHADE, .1)
    q[heart].ell(x, y, .19 * r, .19 * r, BASE)


def scatter(q, spots, r=1.0):
    for x, y, k in spots:
        flower(q, x, y, r * k)


@garment("yukata", "top", "#33406e", "#f4eee6", "#e2574c", sleeve=9.6)
def _(g):
    """A summer robe with hanging sleeves and scattered blossoms."""
    def body(q):
        c = q[0]
        c.fill(BASE)
        side_shade(c)
        if q.name == "front":
            crease(c, [(1.0, 3), (2.2, 5), (2.0, 7.5)], SHADE, .3)
            crease(c, [(7.2, 3), (6.0, 5), (6.2, 7.5)], SHADE, .3)
            q[1].poly([(2.7, 0), (5.3, 0), (4.1, 2.0)], .6)
            c.poly([(5.3, 0), (6.4, 0), (4.6, 3.4), (3.9, 2.3)], .45)
            c.stroke([(5.3, 0), (3.9, 2.3)], .09, .09, 3, .1)
            c.stroke([(6.4, 0), (4.6, 3.4)], .07, .07, 2.8, .09)
            c.poly([(1.6, 0), (2.7, 0), (5.6, 5.6), (6.6, 8.6), (5.5, 8.6), (4.4, 5.9)], .45)
            c.stroke([(2.7, 0), (5.6, 5.6), (6.6, 8.6)], .1, .1, 3.2, .12)
            c.stroke([(1.6, 0), (4.4, 5.9), (5.5, 8.6)], .07, .07, 2.8, .09)
            scatter(q, [(1.1, 2.4, 1.5), (6.9, 4.4, 1.2), (1.9, 10.4, 1.3), (5.0, 11.2, .9)])
        elif q.name == "back":
            crease(c, [(4, 1), (4.05, 5), (4, 11)], SHADE, .16)
            crease(c, [(1.2, 2), (2.6, 4), (2.2, 7)], SHADE, .3)
            c.poly([(2.2, 0), (5.8, 0), (5.1, .6), (2.9, .6)], .4)
            scatter(q, [(6.2, 2.6, 1.7), (1.6, 4.2, 1.1), (3.2, 10.6, 1.3)])
        else:
            scatter(q, [(1.6, 3.2, 1.2), (2.7, 10.6, 1.0)])
        hem(c, 12)
    g.shell("body", [(0, .15, .28, .25), (4, .3, .42, .35), (9, .3, .4, .4), (12.2, .5, .6, .6)], body, r=.7, rim=.2)

    def arm(q):
        c = q[0]
        c.fill(BASE)
        side_shade(c)
        drape(c, 2, 11, 2, 12, SHADE, .34)
        if q.name == "left":
            scatter(q, [(1.4, 3.0, 1.3), (2.9, 6.8, 1.6), (1.1, 9.4, 1.1)])
        elif q.name == "front":
            scatter(q, [(2.9, 5.6, 1.1), (1.2, 9.0, 1.3)])
        elif q.name == "back":
            scatter(q, [(2.2, 8.2, 1.6), (1.3, 3.8, 1.0)])
        q[1].rect(0, 11.45, q.w, .55, .8)
        c.rect(0, 11.35, q.w, .12, 3.2)
    g.shell("arms", [(-.2, .1, .15, .15, 0), (.4, .4, .4, .4, .05), (3, .55, .55, .8, .1), (6, .8, .75, 1.9, .2), (8.8, 1.0, .9, 3.1, .3), (9.6, 1.05, .95, 3.3, .3)], arm, r=.8, cap=.6, inside=True)

    def skirt(q):
        c = q[0]
        c.fill(BASE)
        side_shade(c)
        drape(c, .4, 11, 2, 21, SHADE, .3, .3)
        if q.name == "front":
            scatter(q, [(1.4, 3.6, 1.4), (2.8, 7.6, 1.7), (1.1, 10.6, 1.2)])
        elif q.name == "left":
            scatter(q, [(2.4, 5.2, 1.4), (1.3, 9.6, 1.6)])
        elif q.name == "back":
            scatter(q, [(1.6, 5.8, 1.6), (2.9, 10.0, 1.3)])
        q[1].rect(0, 11.6, q.w, .4, .9)
        c.rect(0, 11.5, q.w, .12, 3.2)
    g.shell("legs", [(0, .4, .5, .5, 0), (4, .5, .65, .65, .05), (8, .55, .75, .75, .1), (10.7, .7, .9, .9, .1)], skirt, r=.8, inside=True)


@garment("obi", "belt", "#c9403a", "#f1d9a8", "#8f2430")
def _(g):
    """A broad sash with a great bow at the back."""
    def paint(q):
        c = q[0]
        c.fill(BASE)
        side_shade(c)
        for y in (3.0, 6.3, 9.4):
            c.stroke([(0, y), (q.w / 2, y + .5), (q.w, y - .2)], .05, .05, SHADE, .3)
        q[1].rect(0, 5.0, q.w, 1.7, BASE)
        q[1].rect(0, 5.0, q.w, .35, LIT)
        q[1].rect(0, 6.7, q.w, .3, 3)
        c.rect(0, 0, q.w, .5, LIT)
        c.rect(0, 11.5, q.w, .5, 3.2)
        if q.name == "front":
            q[1].poly([(3.3, 4.2), (4.7, 4.2), (4.9, 7.6), (3.1, 7.6)], .7)
            q[1].poly([(3.7, 4.2), (4.0, 4.2), (4.0, 7.6), (3.6, 7.6)], SHADE)
    g.shell("body", [(5.3, .4, .55, .5), (5.6, .55, .7, .65), (8.8, .55, .7, .7), (9.1, .4, .55, .55)], paint, r=.8, rim=.2)

    def loop(q):
        c = q[0]
        c.fill(BASE)
        c.poly([(0, q.h * .35), (q.w, .1), (q.w, q.h * .3), (0, q.h * .5)], LIT)
        c.poly([(0, q.h * .55), (q.w * .8, q.h * .7), (q.w, q.h), (0, q.h * .75)], SHADE)
        c.rect(0, 0, q.w, .12, 3)
        c.rect(0, q.h - .12, q.w, .12, 3.4)
        q[2].rect(q.w - .25, 0, .25, q.h, BASE)
    for s in (1, -1):
        def pt(a, b, s=s):                               # a: out along the loop, b: from its top to its bottom
            open_ = 1.0 + 1.15 * np.sin(min(1, a) * np.pi * .55)
            return (s * (.5 + 3.9 * a), 6.9 - .55 * a + (b - .5) * 2 * open_, 3.0 + .75 * np.sin(a * np.pi * .8) - .3 * a)
        cols = np.linspace(0, 1, 5)
        grid = [[pt(a, b) for a in (cols if s < 0 else cols)] for b in (0, .33, .67, 1)]
        out = [r[::-1] for r in grid] if s > 0 else grid
        g.sheet3("body", [r if s < 0 else r for r in out], loop if s < 0 else (lambda q: loop(q)), (4, 2.6), rigid=7.0, thick=.45)
        inner = [[(x, y, z + .5) for x, y, z in r][::-1] for r in out]
        g.sheet3("body", inner, lambda q: (q[2].fill(1.4), q[2].rect(0, 0, q.w, .2, 3)), (4, 2.6), rigid=7.0)
        tail = [[(s * (.35 + .4 * v + (u - .5) * 1.3) , 7.6 + 4.6 * v, 3.25 + .35 * np.sin(v * 2.4)) for u in ((0, .5, 1) if s < 0 else (1, .5, 0))] for v in (0, .35, .7, 1)]
        g.sheet3("body", tail, lambda q: (loop(q), q[1].rect(0, q.h - .9, q.w, .3, BASE)), (1.4, 4.6), rigid=9.0, thick=-.25)
    g.box("body", (0, 7.0, 3.3), (1.5, 1.9, 1.1), lambda q: (q[0].fill(BASE), q[0].rect(0, 0, q.w, .3, LIT), q[0].stroke([(q.w * .3, 0), (q.w * .4, q.h)], .05, .05, SHADE, .3)), bevel=.35, rigid=7.0)


@garment("geta", "feet", "#b0834f", "#c9403a")
def _(g):
    def strap(q):
        if q.name == "front":
            q[1].stroke([(.2, 10.8), (2, 11.35), (3.8, 10.8)], .3, .3, BASE, .34)
        elif q.x.flat:
            q[1].stroke([(q.f(0), 10.8), (q.f(2.4), 11.3)], .3, .3, BASE, .34)
    g.limbs("legs", strap)

    def wood(q):
        q[0].fill(BASE)
        for i in range(3):
            q[0].stroke([(0, q.h * (.2 + .3 * i)), (q.w * .5, q.h * (.3 + .3 * i)), (q.w, q.h * (.2 + .3 * i))], .03, .03, SHADE, .08)
        q[0].rect(0, 0, q.w, .08, LIT)
    g.box("legs", (2.0, 11.55, -.2), (4.4, .4, 5.0), wood, bevel=.12, rigid=11.6)
    for z in (-1.5, 1.2):
        g.box("legs", (2.0, 11.86, z), (4.0, .26, .8), wood, bevel=.03, rigid=11.6)


# ------------------------------------------------------------------ the Leaf's uniform

def pouches(q):
    c = q[0]
    c.fill(BASE)
    c.rect(0, 0, q.w, q.h * .36, LIT)
    c.rect(0, q.h * .36, q.w, .1, 3.4)
    if q.name == "front":
        c.rect(q.w / 2 - .12, q.h * .25, .24, q.h * .25, 2.9)
        c.rect(0, 0, .07, q.h, SHADE)
        c.rect(q.w - .14, 0, .14, q.h, SHADE)
    else:
        c.rect(0, q.h * .45, q.w, q.h, SHADE)
    c.rect(0, q.h - .1, q.w, .1, 3.4)


@garment("vest_leaf", "armor_chest", "#5d7048", "#7d8f63", "#b8322c")
def _(g):
    def body(q):
        c = q[0]
        c.fill(BASE)
        side_shade(c)
        for y in (6.8, 9.2):
            c.rect(0, y, q.w, .13, 3.0)
            c.rect(0, y + .13, q.w, .13, LIT)
        if q.name == "front":
            c.rect(3.93, 0, .14, 12, 3.8)
            for i in range(16):
                q["raw"].rect(3.8, .3 + .75 * i, .4, .3, "#a9aeb5")
            crease(c, [(.8, 7.4), (1.6, 8.0), (3.0, 8.3)], SHADE, .24)
            crease(c, [(7.2, 9.8), (6.2, 10.6), (5.0, 10.8)], SHADE, .24)
        elif q.name == "back":
            q["raw"].ell(4, 3.6, 1.75, 1.75, "#20222a")
            q[2].ell(4, 3.6, 1.6, 1.6, BASE)
            swirl(q["raw"], 4, 3.6, 1.35, "#f0e9dc", .34, 2.0)
        else:
            c.rect(1.7, 0, .5, 12, SHADE)
            for y in (4, 8):
                c.rect(.4, y, 3.2, .7, 2.6)
                c.rect(.4, y, 3.2, .14, LIT)
        c.rect(0, 11.6, q.w, .4, 3.0)
    g.shell("body", [(0, .3, .45, .45), (1.2, .6, .75, .75), (6, .72, .85, .85), (9.6, .62, .75, .75), (9.9, .45, .55, .55)], body, r=.9)
    for s in (-1, 1):
        for i in range(3):
            g.box("body", (s * (1.05 + 1.12 * i), 3.35, -3.05 + .1 * i * i * .5), (1.0, 2.6, .75), pouches, bevel=.2)
        g.box("body", (s * 2.2, 8.4, -2.95), (2.4, 1.5, .5), pouches, bevel=.18)

    def pad(q):
        c = q[0]
        c.fill(BASE)
        side_shade(c)
        c.rect(0, 7, q.w, .8, SHADE)
        c.rect(0, 11, q.w, 1, 3.2)
    g.shell("arms", [(-.45, .3, .35, .35, .3), (.1, .75, .7, .7, .3), (1.7, .7, .65, .65, .2)], pad, r=.9, cap=.3)

    def collar(q):
        c = q[0]
        c.fill(BASE)
        c.rect(0, 0, q.w, 3, LIT)
        c.rect(0, 7.8, q.w, 4.2, SHADE)
        for x in np.arange(.7, q.w, 1.35):
            c.rect(x, 0, .13, 12, 2.9)
    g.shell("body", [(-1.5, .5, 2.3, 2.45), (-1.7, .95, 2.75, 2.9), (-.7, 1.05, 2.8, 3.0), (.3, .9, 1.9, 2.0), (.8, .5, .8, .8)], collar, r=1.3, opening=lambda t: (3.2, 4.8), rim=.4)


@garment("gloves_plate", "hands", "#23242c", "#23242c", "#9aa1ab")
def _(g):
    def paint(q):
        c = q[0]
        c.rect(0, 8.7, q.w, 2.5, BASE)
        c.rect(0, 8.7, q.w, .16, LIT)
        c.rect(0, 9.15, q.w, .12, 3.4)
        c.rect(0, 11.1, q.w, .13, 3.4)
        crease(c, [(.5, 9.8), (q.w / 2, 10.2), (q.w - .4, 9.7)], SHADE, .2)
    g.limbs("arms", paint)

    def plate(q):
        q["raw"].fill("#8d95a1")
        q["raw"].poly([(0, 0), (q.w, 0), (q.w, q.h * .3), (0, q.h * .7)], "#c5cbd4")
        q["raw"].rect(0, q.h - .15, q.w, .15, "#4c525e")
        for x in (.25, q.w - .25):
            for y in (.3, q.h - .35):
                q["raw"].ell(x, y, .11, .11, "#3a3f49")
    g.box("arms", (4.18, 10.1, 0), (.42, 1.75, 2.6), plate, bevel=.14, tone="#5b626e")


@garment("leg_wraps", "legs", "#e6dfcf")
def _(g):
    g.limbs("legs", lambda q: gl.bandage(q[0], 7.4, 11.4, 5, .7, .35))


@garment("holster", "pouch", "#e6dfcf", "#2b2d36", "#9aa1ab")
def _(g):
    """A kunai holster on the right thigh, over a few turns of bandage."""
    g.on("rleg", lambda q: gl.bandage(q[0], 2.6, 5.6, 2, .7, .3))

    def wrap(q):
        gl.bandage(q[0].__class__ and q[0], 0, 12, 2, 2.6, 1.0)
    g.shell("rleg", [(2.7, .3, .45, .45, .05), (5.7, .5, .55, .55, .1)], wrap, r=.6, rim=.12)

    def case(q):
        c = q[1]
        c.fill(BASE)
        c.rect(0, 0, q.w, q.h * .4, .6)
        c.rect(0, q.h * .4, q.w, .1, 3.4)
        if q.name == "left":
            q["raw"].ell(q.w / 2, q.h * .4, .2, .2, "#aab1bb")
    g.box("rleg", (4.8, 4.3, -.1), (.85, 3.0, 2.3), case, bevel=.2)
    for z in (-.65, .1, .85):
        g.box("rleg", (4.8, 2.45, z - .1), (.22, .9, .22), None, bevel=.04, tone="#6d7480", rigid=4.3)


@garment("hip_pouch", "pouch", "#6f5a3e", "#4b3b28", "#9aa1ab")
def _(g):
    def bag(q):
        c = q[0]
        c.fill(BASE)
        if q.name == "back":
            c.poly([(0, 0), (q.w, 0), (q.w, q.h * .5), (q.w * .5, q.h * .66), (0, q.h * .5)], LIT)
            c.stroke([(0, q.h * .5), (q.w * .5, q.h * .66), (q.w, q.h * .5)], .1, .1, 3.4, .12)
            q["raw"].ell(q.w / 2, q.h * .56, .22, .22, "#c3b27a")
        else:
            c.rect(0, 0, q.w, q.h * .45, .5)
            c.rect(0, q.h * .45, q.w, .1, 3.2)
        c.rect(0, q.h - .12, q.w, .12, 3.4)
    g.box("body", (-1.9, 10.2, 3.0), (3.2, 2.5, 1.5), bag, bevel=.35, rigid=10)

    def strap(q):
        q[1].fill(BASE)
        q[1].rect(0, 0, q.w, 3, LIT)
        q[1].rect(0, 10, q.w, 2, 3)
    g.shell("body", [(9.1, .42, .6, .6), (10.0, .45, .65, .65)], strap, r=.7, rim=.15)


def plate_head(q, leaf=True):
    r = q["raw"]
    r.fill("#a7aeb9")
    r.poly([(0, 0), (q.w, 0), (q.w, q.h * .2), (0, q.h * .55)], "#dfe4ea")
    r.rect(0, q.h - .16, q.w, .16, "#5b626e")
    r.rect(0, 0, q.w, .07, "#f4f7fa")
    for x in (.3, q.w - .3):
        for y in (.32, q.h - .36):
            r.ell(x, y, .11, .11, "#454b57")
    if leaf and q.name == "front":
        x, y = q.w / 2, q.h / 2
        r.stroke([(x - .12, y + .02), (x + .12, y - .16), (x + .3, y + .08), (x + .02, y + .34), (x - .4, y + .1), (x - .22, y - .4), (x + .35, y - .5), (x + .72, y - .1), (x + .5, y + .52)], .07, .05, "#23262e", .15)
        r.poly([(x + .55, y + .30), (x + .32, y + .62), (x + .78, y + .66)], "#23262e")
        r.stroke([(x - .32, y + .3), (x - .8, y + .56)], .12, .03, "#23262e", .14)


@garment("headband_leaf", "forehead", "#2f3f74", "#2f3f74", "#a7aeb9")
def _(g):
    def band(q):
        c = q[0]
        c.fill(BASE)
        c.rect(0, 0, q.w, 1.2, LIT)
        c.rect(0, 6.8, q.w, 1.2, 3.0)
        c.stroke([(0, 3.4), (q.w / 2, 4.4), (q.w, 3.2)], .1, .1, SHADE, .5)
    g.shell("head", [(-6.75, .38, .38, .38), (-5.05, .42, .42, .42)], band, r=.5, rim=.2)
    g.box("head", (0, -5.9, -4.55), (4.9, 1.65, .38), plate_head, bevel=.12, tone="#6b727e")
    g.box("head", (0, -5.8, 4.65), (1.2, 1.2, .7), lambda q: (q[0].fill(BASE), q[0].rect(0, 0, q.w, .3, LIT)), bevel=.3)
    for s, l in ((1, 4.6), (-1, 3.9)):
        rows = [[(s * (.4 + .9 * v) + (u - .5) * (.9 + .3 * v), -5.6 + l * v, 4.75 + .7 * np.sin(v * 2.0)) for u in (1, 0)] for v in (0, .3, .65, 1)]
        g.sheet3("head", rows, lambda q: (q[0].fill(BASE), q[0].stroke([(.4, 0), (.5, q.h)], .1, .1, SHADE, .3), q[0].rect(0, q.h - .15, q.w, .15, 3)), (1.2, l), rigid=0, thick=.12)


# ------------------------------------------------------------------ small things

def chain_line(w, y0, low, z):
    return [(-w, y0, z + .3), (-w * .72, y0 + low * .55, z), (0, y0 + low, z - .12), (w * .72, y0 + low * .55, z), (w, y0, z + .3)]


@garment("chain", "neck", "#d9b14a")
def _(g):
    g.tube("body", chain_line(2.6, .2, 3.6, -2.75), .15, tone=.7, n=5, seg=18, paint=lambda q: (q[0].fill(BASE), [q[0].rect(0, y, q.w, .16, 3) for y in np.arange(.1, q.h, .42)]))
    g.box("body", (0, 4.25, -2.95), (.95, 1.0, .28), lambda q: (q[0].fill(BASE), q[0].poly([(0, 0), (q.w, 0), (0, q.h)], LIT)), turn=(0, 0, 45), bevel=.1)


@garment("belt_long", "belt", "#c9362f", "#c9362f", "#9aa1ab")
def _(g):
    """A street belt with a long loose end."""
    def strap(q):
        q[0].fill(BASE)
        q[0].rect(0, 0, q.w, 2.5, LIT)
        q[0].rect(0, 10, q.w, 2, 3)
        for x in np.arange(.4, q.w, .8):
            q[0].ell(x, 6, .09, 1.1, 3.6)
    g.shell("body", [(9.0, .62, .8, .8), (9.95, .66, .85, .85)], strap, r=.7, rim=.15)
    g.box("body", (.6, 9.5, -2.95), (1.5, 1.3, .4), lambda q: (q["raw"].fill("#b9c0ca"), q["raw"].rect(.35, .35, q.w - .7, q.h - .7, "#2a2d35") if q.name == "front" else None), bevel=.12, tone="#7a818d")
    end = [[(1.4 + .5 * v + (u - .5) * .9, 9.7 + 5.2 * v, -3.1 - .55 * np.sin(v * 2.2)) for u in (0, 1)] for v in (0, .3, .6, 1)]
    g.sheet3("body", end, lambda q: (strap(q), q[2].rect(0, q.h - .5, q.w, .5, BASE)), (.9, 5.2), rigid=11, thick=.12)


# ------------------------------------------------------------------ old war armour

@garment("robe_war", "top", "#20222c", "#20222c", "#11121a", sleeve=10.6)
def _(g):
    """The dark robe under the plates: a high collar, full sleeves tied at the wrist."""
    def body(q):
        c = q[0]
        c.fill(BASE)
        side_shade(c)
        drape(c, 1, 11, 3, 31, SHADE, .3)
        hem(c, 12)
    g.shell("body", [(0, .15, .2, .2), (9, .25, .3, .3), (12.4, .7, .8, .85)], body, r=.7, rim=.2)

    def arm(q):
        c = q[0]
        c.fill(BASE)
        side_shade(c)
        drape(c, 1, 8, 2, 17, SHADE, .42)
        bunch(c, 7.4, 10.2, 3, 3)
        c.rect(0, 10.5, q.w, 1.5, 1.7)
        c.rect(0, 10.4, q.w, .15, 3.6)
    g.shell("arms", [(-.2, .15, .2, .2, 0), (.5, .5, .5, .5, .1), (5, .85, .85, .95, .3), (8.4, 1.05, 1.05, 1.2, .5), (9.3, .5, .5, .5, .2), (10.4, .4, .4, .4, .2)], arm, r=.9, cap=.8)

    def collar(q):
        c = q[0]
        c.fill(BASE)
        side_shade(c)
        c.rect(0, 0, q.w, 1.2, LIT)
        crease(c, [(q.w * .3, 2), (q.w * .35, 11)], SHADE, .4)
    g.shell("body", [(-1.7, .75, 2.75, 2.75), (-.6, .7, 2.5, 2.5), (.9, .3, .5, .5)], collar, r=1.4, opening=lambda t: (.9 + 2.6 * t, 7.1 - 2.6 * t), rim=.35)


@garment("hakama_dark", "bottom", "#262833", leg=10.6)
def _(g):
    hips(g, .3)

    def leg(q):
        c = q[0]
        c.fill(BASE)
        side_shade(c)
        for i in range(3):
            x = (i + .6) * q.w / 3
            c.stroke([(x, .5), (x + .05, 6), (x + .15, 11.6)], .06, .12, 2.7, .16)
            c.stroke([(x + .22, .8), (x + .3, 7)], .03, .03, LIT, .14)
        hem(c, 11.95)
    g.shell("legs", [(0, .3, .45, .45, 0), (3, .6, .75, .75, .05), (8, .95, 1.1, 1.15, .1), (10.6, 1.15, 1.3, 1.4, .12)], leg, r=.8, inside=True)


def lames(q, n, cords=True, y0=0.0, y1=None, step=.95):
    """Rows of lacquered scales laced together: each row lit on top, dark where the next one covers it."""
    c, y1 = q[0], y1 or q.h
    h = (y1 - y0) / n
    for i in range(n):
        y = y0 + h * i
        c.rect(0, y, q.w, h, BASE)
        c.rect(0, y, q.w, h * .16, LIT)
        c.rect(0, y + h * .62, q.w, h * .26, SHADE)
        c.rect(0, y + h * .86, q.w, h * .14, 3.9)
        k = max(1, int(round(q.w / step)))
        for j in range(k):
            x = (j + .5) * q.w / k
            if cords:
                s = min(.17, q.w / k * .22)
                q[1].poly([(x - s * 1.5, y + h * .12), (x - s * .5, y + h * .12), (x - s * .2, y + h * .8), (x - s * 1.2, y + h * .8)], BASE)
                q[1].poly([(x + s * .5, y + h * .12), (x + s * 1.5, y + h * .12), (x + s * 1.2, y + h * .8), (x + s * .2, y + h * .8)], SHADE)
        for j in range(1, k):
            c.rect(j * q.w / k - .035, y + h * .1, .07, h * .8, 2.6)


@garment("armour_war", "armor_chest", "#a3231f", "#1f2129", "#c9a24a")
def _(g):
    """Laced plates of the warring clans: a high cuirass, shoulder boards that hang free, thigh boards."""
    def body(q):
        lames(q, 5)
        side = q[0]
        if q.name in ("front", "back"):
            q[2].rect(0, 0, q.w, .5, BASE)
        q[2].rect(0, 11.6, q.w, .4, BASE)
        if q.name == "left":
            side.poly([(2.6, 0), (4, 0), (4, 12), (3.0, 12)], 2.6, soft=110)
    g.shell("body", [(1.0, .4, .62, .62), (3.2, .55, .85, .8), (5.4, .5, .8, .75), (9.2, .42, .65, .65)], body, r=.8, rim=.35)
    for s in (-1, 1):                                                               # the straps over the shoulders
        def strap(q):
            q[0].fill(BASE)
            q[0].rect(0, 0, .15, q.h, LIT)
            q[0].rect(q.w - .15, 0, .15, q.h, 3)
        g.box("body", (s * 2.9, .95, -2.72), (1.2, 1.3, .4), strap, bevel=.12)
        g.box("body", (s * 2.9, 1.9, -2.95), (.55, .55, .3), None, bevel=.12, tone="#c9a24a")

    def belt(q):
        q[1].fill(BASE)
        q[1].stroke([(0, 4), (q.w / 2, 6), (q.w, 4)], .3, .3, LIT, 1.4)
        q[1].rect(0, 10, q.w, 2, 3.4)
    g.shell("body", [(9.0, .6, .85, .85), (10.1, .6, .85, .85)], belt, r=.8, rim=.2)

    def board(n):
        return lambda q: lames(q, 1, True, 0, q.h, 1.0) if q.name in ("front", "back", "left", "right") else q[0].fill(LIT)
    # shoulder boards: five laps, each a little farther out than the one above
    for i in range(5):
        y = .55 + 1.25 * i
        g.box("arms", (4.95 + .13 * i, y, 0), (.42, 1.5, 4.9 + .12 * i), board(1), turn=(0, 0, -7), bevel=.12, rigid=1.0)
    g.box("arms", (4.65, -.35, 0), (.5, .5, 5.0), lambda q: q[2].fill(BASE), turn=(0, 0, -7), bevel=.15, rigid=1.0)
    # thigh boards
    for i in range(4):
        y = .1 + 1.45 * i
        g.box("legs", (2.05, y, -2.95 - .13 * i), (3.7, 1.7, .4), board(1), turn=(-5, 0, 0), bevel=.12, rigid=1.0)
        g.box("legs", (4.75 + .13 * i, y, 0), (.4, 1.7, 3.9), board(1), turn=(0, 0, -5), bevel=.12, rigid=1.0)
        g.box("legs", (2.05, y, 2.95 + .13 * i), (3.7, 1.7, .4), board(1), turn=(5, 0, 0), bevel=.12, rigid=1.0)


if __name__ == "__main__":
    write_all(sys.argv[1:])
