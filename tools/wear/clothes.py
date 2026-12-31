"""Robes, coats, cloaks, street clothes, clothes for the seasons, shoes and gloves."""
import numpy as np

import gen_look as gl
from basics import BASE, LIT, SEAM, SHADE, bunch, crease, drape, fan, flower, garment, hem, hips, scatter, side_shade, swirl

INKY = "#1b1c24"

# ------------------------------------------------------------------ cuts: how far the cloth stands off, from top to bottom

BODY = {"close": [(0, .12, .16, .16), (6, .2, .24, .24), (12.1, .3, .36, .36)],
        "easy": [(0, .15, .28, .25), (4, .3, .42, .35), (9, .3, .4, .4), (12.2, .5, .6, .6)],
        "loose": [(0, .3, .42, .42), (2.5, .6, .7, .7), (7, .8, .85, .9), (11.9, .85, .9, 1.0)],
        "big": [(0, .4, .55, .55), (2.5, .8, .9, .9), (7, 1.1, 1.1, 1.2), (10.6, 1.2, 1.15, 1.25), (11.6, .8, .8, .85), (12.4, .7, .75, .8)]}
ARM = {"close": [(-.2, .12, .14, .14, 0), (.5, .2, .2, .2, .02), (6, .26, .26, .28, .1), (10.4, .3, .3, .3, .15)],
       "easy": [(-.2, .12, .18, .18, 0), (.4, .45, .42, .42, .05), (5, .62, .6, .66, .15), (10.4, .7, .7, .75, .25)],
       "short": [(-.2, .12, .18, .18, 0), (.5, .5, .48, .48, .1), (4.4, .85, .85, .9, .35)],
       "puff": [(-.25, .25, .3, .3, 0), (.4, .75, .7, .7, .2), (3, .95, .9, .95, .3), (6.5, 1.05, 1.05, 1.15, .45), (8.8, 1.15, 1.2, 1.25, .55), (9.7, .6, .65, .65, .35), (10.4, .5, .55, .55, .3)],
       "square": [(-.2, .1, .15, .15, 0), (.4, .4, .4, .4, .05), (3, .55, .55, .8, .1), (6, .8, .75, 1.9, .2), (8.8, 1.0, .9, 3.1, .3), (9.6, 1.05, .95, 3.3, .3)],
       "bell": [(-.2, .12, .18, .18, 0), (.5, .45, .42, .42, .05), (4, .6, .6, .7, .15), (7, .95, .95, 1.35, .3), (10.2, 1.5, 1.5, 2.5, .5)]}
LEG = {"straight": [(0, .28, .4, .4, .04), (5, .45, .55, .55, .04), (10.6, .55, .62, .65, .04)],
       "wide": [(0, .35, .48, .48, 0), (3, .7, .85, .85, .04), (8, 1.05, 1.2, 1.25, .04), (11.2, 1.2, 1.35, 1.45, .04)],
       "baggy": [(0, .4, .5, .5, 0), (2, .7, .8, .82, .04), (6, 1.05, 1.1, 1.15, .04), (9.6, 1.2, 1.2, 1.35, .04), (11.2, 1.0, 1.0, 1.2, .04)],
       "cuffed": [(0, .4, .5, .5, 0), (2, .7, .8, .82, .04), (6, 1.05, 1.1, 1.15, .04), (8.8, 1.1, 1.1, 1.2, .04), (9.8, .5, .5, .55, .04), (10.5, .4, .42, .45, .04)]}


def base(q, c=0):
    q[c].fill(BASE)
    side_shade(q[c])


def mirror(q):
    return (lambda x: x), (lambda x: q.w - x)


def folds(q, deep=.32, low=9):
    """Folds of a loose top: from the armpits and down the back."""
    c = q[0]
    if q.name in ("front", "back"):
        for m in mirror(q):
            crease(c, [(m(.7), 3), (m(2.1), 4.8), (m(1.8), low)], SHADE, deep)
            c.stroke([(m(1.15), 3.6), (m(2.45), 5.2)], .02, .02, LIT, .14)
        if q.name == "back":
            crease(c, [(4, 1), (4.05, 5), (4, 11)], SHADE, .16)
    else:
        drape(c, 1, 11, 2, 4, SHADE, .3)


def body(g, cut, extra=None, opening=None, r=.7, close=True, **more):
    def paint(q):
        base(q)
        folds(q)
        if close:
            hem(q[0], 11.95)
        if extra:
            extra(q)
    g.shell("body", BODY[cut] if isinstance(cut, str) else cut, paint, r=r, opening=opening, rim=.25, **more)


def arms(g, cut, extra=None, cuff=None, r=.85, inside=False, seed=3, bone="arms", c=0):
    rows = ARM[cut] if isinstance(cut, str) else cut

    def paint(q):
        base(q, c)
        drape(q[c], 2, 11, 2, seed, SHADE, .34)
        if cut in ("puff",):
            bunch(q[c], 8.2, 10.6, 3, 2)
        if cuff is not None:
            q[cuff].rect(0, 11.2, q.w, .8, BASE)
            q[cuff].rect(0, 11.2, q.w, .14, LIT)
            q[c].rect(0, 11.08, q.w, .13, 3.3)
        else:
            hem(q[c], 11.95)
        if extra:
            extra(q)
    g.shell(bone, rows, paint, r=r, cap=.6, inside=inside)


def legs(g, cut, extra=None, r=.8, seat=.35, seed=3, inside=True):
    if seat:
        hips(g, seat)

    def paint(q):
        base(q)
        c = q[0]
        drape(c, .4, 10.5, 2, seed, SHADE, .4)
        if cut in ("cuffed", "baggy"):
            bunch(c, 8.6, 11.6, 3, 5)
        hem(c, 11.95)
        if extra:
            extra(q)
    g.shell("legs", LEG[cut] if isinstance(cut, str) else cut, paint, r=r, inside=inside)


def crossed(q, inner=1, band=0, low=8.6, tone=.45, edge=3.1):
    """A robe closed left over right, with what is worn under it showing at the neck."""
    if q.name == "front":
        c = q[band]
        q[inner].poly([(2.7, 0), (5.3, 0), (4.1, 2.0)], .6)
        c.poly([(5.3, 0), (6.4, 0), (4.6, 3.4), (3.9, 2.3)], tone)
        c.stroke([(5.3, 0), (3.9, 2.3)], .09, .09, edge, .1)
        c.stroke([(6.4, 0), (4.6, 3.4)], .07, .07, 2.8, .09)
        c.poly([(1.6, 0), (2.7, 0), (5.6, 5.6), (6.6, low), (5.5, low), (4.4, 5.9)], tone)
        c.stroke([(2.7, 0), (5.6, 5.6), (6.6, low)], .1, .1, edge, .12)
        c.stroke([(1.6, 0), (4.4, 5.9), (5.5, low)], .07, .07, 2.8, .09)
    elif q.name == "back":
        q[band].poly([(2.0, 0), (6.0, 0), (5.2, .7), (2.8, .7)], tone)


def sash(g, ch=2, y=(8.0, 9.7), out=.55, knot=None):
    def paint(q):
        c = q[ch]
        c.fill(BASE)
        side_shade(c)
        c.rect(0, 0, q.w, 2, LIT)
        for k in (4, 7.5):
            c.stroke([(0, k), (q.w / 2, k + 1), (q.w, k - .4)], .2, .2, SHADE, .9)
        c.rect(0, 11, q.w, 1, 3.3)
    g.shell("body", [(y[0], out - .1, out + .05, out + .05), (y[0] + .25, out, out + .15, out + .15), (y[1], out, out + .15, out + .15)], paint, r=.75, rim=.15)
    if knot:
        x, m, z = knot, sum(y) / 2, -(2 + out + .35)
        g.box("body", (x, m, z), (1.1, 1.0, .5), lambda q: (q[ch].fill(BASE), q[ch].rect(0, 0, q.w, .25, LIT)), bevel=.2, rigid=9)
        for s, l in ((-1, 3.6), (1, 2.9)):
            rows = [[(x + s * (.2 + .7 * v) + (u - .5) * .75, m + .3 + l * v, z - .1 - .4 * np.sin(2 * v)) for u in (0, 1)] for v in (0, .5, 1)]
            g.sheet3("body", rows, lambda q: (q[ch].fill(BASE), q[ch].stroke([(.4, 0), (.4, q.h)], .05, .05, SHADE, .25), q[ch].rect(0, q.h - .12, q.w, .12, 3.2)), (.8, l), rigid=10, thick=.1)


def collar(g, height, wide, ch=0, open_=(3.0, 5.0), low=.9, extra=None, flare=0, r=1.4):
    """A collar that stands round the neck and jaw. open_: where the front is open at the top."""
    def paint(q):
        c = q[ch]
        c.fill(BASE)
        side_shade(c)
        c.rect(0, 0, q.w, 1.0, LIT)
        c.rect(0, 1.0, q.w, .25, SHADE)
        if q.name in ("front", "back"):
            crease(c, [(1.6, 3), (2.0, 7), (1.7, 11)], SHADE, .4)
            crease(c, [(6.4, 3), (6.0, 7), (6.3, 11)], SHADE, .4)
        if extra:
            extra(q)
    a, b = open_
    g.shell("body", [(-height, wide - .15 + flare, wide + 2.05 + flare, wide + 2.05), (-height * .45, wide - .25, wide + 1.8, wide + 1.8), (.1, .5, 1.3, 1.4), (low, .3, .5, .5)],
            paint, r=r, opening=None if open_ is None else (lambda t: (a + (4 - a) * .55 * t, b - (b - 4) * .55 * t)), rim=.35)


def skirt_cloth(g, length=14.2, flare=.36, paint=None, top=3, stiff=.18, lining=2.4, band=1, **more):
    """The part of a robe below the belt: one ring of cloth that moves with the legs."""
    def out(q):
        c = q[0]
        c.fill(BASE)
        w, h = q.w, q.h
        for i in range(13):
            x = w * (i + .5) / 13
            c.stroke([(x, h * .05), (x + .2, h * .5), (x - .1, h)], .08, .3, SHADE if i % 3 else 2.6, .5)
            c.stroke([(x + .55, h * .1), (x + .7, h * .7)], .04, .04, LIT, .22)
        c.poly([(0, 0), (w * .06, 0), (w * .1, h), (0, h)], SHADE, soft=140)
        x = w * .72                                                  # where it overlaps in front
        c.stroke([(x, 0), (x + .7, h * .6), (x + 1.2, h)], .12, .14, 3.2, .16)
        c.stroke([(x + .2, 0), (x + .9, h * .6), (x + 1.4, h)], .1, .1, LIT, .14)
        if band is not None:
            q[band].rect(0, h - .7, w, .7, BASE)
            q[band].rect(0, h - .7, w, .15, LIT)
        c.rect(0, h - .84, w, .14, 3.2)
        if paint:
            paint(q)
    g.cloth("skirt", (28, length), out, lining=lining, length=length, top=top, flare=flare, stiff=stiff, **more)


# ------------------------------------------------------------------ robes

def robe(gid, *colours, body_cut="easy", arm="square", sleeve=9.6, extra=None, arm_extra=None, belt=None, cuff=1, inner=1, band=0, low=8.6, **more):
    def build(g):
        def b(q):
            crossed(q, inner, band, low)
            if extra:
                extra(q)
        body(g, body_cut, b)
        if arm:
            arms(g, arm, arm_extra, cuff=cuff, inside=arm in ("square", "bell"))
        if belt:
            sash(g, *belt)
    garment(gid, "top", *colours, **({"sleeve": sleeve} if arm else {}), **more)(build)


def blossoms(q):
    if q.name == "front":
        scatter(q, [(1.1, 2.4, 1.5), (6.9, 4.4, 1.2), (1.9, 10.4, 1.3), (5.0, 11.0, .9)])
    elif q.name == "back":
        scatter(q, [(6.2, 2.6, 1.7), (1.6, 4.2, 1.1), (3.2, 10.4, 1.3)])


def arm_blossoms(q):
    if q.name == "left":
        scatter(q, [(1.4, 3.0, 1.3), (2.9, 6.8, 1.6), (1.1, 9.4, 1.1)])
    elif q.name == "back":
        scatter(q, [(2.2, 8.2, 1.6), (1.3, 3.8, 1.0)])


robe("kimono_top", "#33406e", "#f4eee6", "#d8b04a", extra=blossoms, arm_extra=arm_blossoms, belt=(2,))
robe("robe_plain", "#5d6b45", "#efe9dc", "#3a2a20", belt=(2,), item=True, price=70)
robe("robe_bell", "#e9e6f0", "#e9e6f0", "#7d6fa8", arm="bell", sleeve=10.2, cuff=2, belt=(2,))
robe("robe_short", "#4e6243", "#efe9dc", "#8a5a34", arm="short", sleeve=4.4, cuff=None, belt=(2,), item=True, price=60)
robe("robe_sleeveless", "#5d3b78", "#efe9dc", "#2a2030", arm=None, belt=(2, (8.2, 9.5), .5, 1.4), item=True, price=50)


def flames(q, y=12.0, n=4, ch=2, tall=2.4):
    """Licking tongues of cloth-dye rising from a hem."""
    w = q.w / n
    for i in range(n):
        x = i * w
        q[ch].poly([(x, y), (x + w * .1, y - tall * .5), (x + w * .42, y - tall), (x + w * .5, y - tall * .55), (x + w * .72, y - tall * .8), (x + w * .85, y - tall * .35), (x + w, y)], BASE)
        q[ch].stroke([(x + w * .3, y), (x + w * .38, y - tall * .7)], .04, .02, SHADE, .12)


robe("robe_flame", "#ece7da", "#ece7da", "#6b5aa0", arm="bell", sleeve=10.2, cuff=None, band=2, belt=(2,), arm_extra=lambda q: flames(q, 12, 2), extra=lambda q: None)


@garment("robe_open", "top", "#eae6db", "#eae6db", "#c22b34", sleeve=9.6)
def _(g):
    """Open to the belt, with thick red cord and round knots."""
    def b(q):
        if q.name == "front":
            for m in mirror(q):
                q[0].stroke([(m(1.5), 0), (m(3.6), 8.4)], .1, .1, 3, .14)
    body(g, "easy", b, opening=lambda t: (1.7 + 2.3 * min(1, t * 1.42), 6.3 - 2.3 * min(1, t * 1.42)))
    arms(g, "square", cuff=2, inside=True)
    sash(g, 2, (8.6, 9.9))
    for s in (-1, 1):
        g.tube("body", [(s * 3.0, .2, -2.45), (s * 2.6, 3.0, -2.75), (s * 1.6, 6.2, -2.85), (s * .4, 8.4, -2.8)], .22, ch=2, tone=.9, seg=10)
        for x, y in ((2.75, 2.2), (1.75, 5.7)):
            g.box("body", (s * x, y, -3.0), (.85, .85, .7), None, bevel=.28, ch=2, tone=.8)


@garment("robe_half", "top", "#1f2028", "#e9e4d8", "#b3292c", sleeve=10.2)
def _(g):
    """One long sleeve, one bare arm, and a red strap."""
    def b(q):
        if q.name in ("front", "back"):
            m = (lambda x: x) if q.name == "front" else (lambda x: 8 - x)
            q[2].poly([(m(5.6), 0), (m(6.7), 0), (m(6.7), 11.8), (m(5.6), 11.8)], BASE)
            q[2].rect(min(m(6.5), m(6.7)), 0, .2, 11.8, 2.8)
            q["raw"].rect(min(m(5.5), m(6.8)), 3.4, 1.3, .9, "#aeb5bf")
            q["raw"].rect(min(m(5.8), m(6.5)), 3.65, .7, .4, "#22242c")
    body(g, "close", b)
    arms(g, "close", bone="larm")
    collar(g, 1.1, .3, open_=(3.4, 4.6))


@garment("robe_gown", "top", "#e9e6db", "#e9e6db", "#c9a03a", sleeve=10.2)
def _(g):
    """A ruler's gown: broad bands down the front, wide sleeves, a high soft neck."""
    def b(q):
        if q.name == "front":
            q[2].rect(2.7, 0, 2.6, 12, BASE)
            q[2].rect(2.7, 0, .16, 12, 3)
            q[2].rect(5.14, 0, .16, 12, 3)
            q[1].rect(3.4, 0, 1.2, 12, .7)
        elif q.name == "back":
            q[2].poly([(1, 0), (7, 0), (6, 1.2), (2, 1.2)], BASE)
    body(g, "loose", b)
    arms(g, "bell", cuff=2, inside=True)
    collar(g, .9, .35, ch=2, open_=(2.4, 5.6))


@garment("gown_medic", "top", "#dfe9e2", "#f4f6f2", "#3f8f5a", sleeve=10.4)
def _(g):
    def b(q):
        if q.name == "front":
            q[0].rect(4.9, 0, .14, 12, 3)
            for y in (2, 5, 8):
                q["raw"].ell(5.4, y, .22, .22, "#8b979c")
            q[2].rect(1.2, 3.1, 2.0, .7, BASE)
            q[2].rect(1.85, 2.45, .7, 2.0, BASE)
        elif q.name == "back":
            q[2].rect(2.6, 3.3, 2.8, 1.0, BASE)
            q[2].rect(3.5, 2.4, 1.0, 2.8, BASE)
    body(g, "easy", b)
    arms(g, "easy", cuff=2)
    sash(g, 2, (8.6, 9.5))


@garment("tunic_rope", "top", "#cdbf98", "#1c1d25", "#6b3f8c", sleeve=10.2)
def _(g):
    """A pale tunic over black, tied with a thick violet rope in a great knot at the back."""
    def b(q):
        if q.name == "front":
            q[1].poly([(2.4, 0), (5.6, 0), (4.0, 4.6)], BASE)
            for m in mirror(q):
                q[0].stroke([(m(2.4), 0), (4, 4.6)], .16, .16, 3, .2)
    body(g, "loose", b)
    arms(g, "easy")

    def coil(q):
        q[2].fill(BASE)
        for x in np.arange(-2, q.w + 2, .8):
            q[2].stroke([(x, 0), (x + .9, q.h)], .1, .1, 2.8, .14)
            q[2].stroke([(x + .25, 0), (x + 1.15, q.h)], .06, .06, LIT, .1)
    ring = [(5.0 * np.cos(a), 9.2 + .25 * np.sin(2 * a), 3.15 * np.sin(a)) for a in np.linspace(0, 2 * np.pi, 13)]
    ring = [(np.sign(x) * min(abs(x) ** .9 * 1.15, 4.95), y, np.sign(z) * abs(z) ** .55 * 1.62) for x, y, z in ring]
    g.tube("body", ring, .72, ch=2, paint=coil, n=7, seg=26, rigid=9.2)
    for s in (-1, 1):
        g.tube("body", [(s * .3, 9.1, 3.5), (s * 2.6, 7.2, 4.1), (s * 4.3, 7.9, 4.0), (s * 3.0, 9.6, 3.9), (s * .4, 9.3, 3.7)], .55, ch=2, paint=coil, n=6, seg=18, rigid=9.2)
        g.tube("body", [(s * .3, 9.4, 3.7), (s * 1.2, 12, 4.0), (s * 1.5, 15.0, 3.9)], .5, ch=2, paint=coil, n=6, seg=10, rigid=11)


for gid, hemch, motif in (("skirt_robe", 1, None), ("skirt_kimono", 1, "flowers"), ("skirt_flame", None, "flames")):
    def _skirt(g, hemch=hemch, motif=motif):
        hips(g, .2)

        def more(q):
            if motif == "flowers":
                scatter(q, [(2.6, 5.2, 1.7), (4.6, 10.6, 1.4), (8.4, 7.4, 1.9), (11.2, 11.0, 1.2), (14.6, 5.0, 1.5), (17.6, 9.6, 1.8), (23.4, 7.8, 1.9), (25.6, 11.2, 1.3), (19.4, 4.0, 1.1)])
            elif motif == "flames":
                flames(q, q.h, 9, 2, 3.6)
        skirt_cloth(g, paint=more, band=hemch)
    garment(gid, "bottom", "#33406e" if motif else "#e9e6db", "#f4eee6", "#e2574c" if motif == "flowers" else "#6b5aa0", item=motif is None, price=50)(_skirt)


# ------------------------------------------------------------------ jackets and coats

def tails(g, length, flare=.3, open_=2.2, band=None, paint=None, lining=2.4, top=3.4, back=None):
    def out(q):
        c = q[0]
        c.fill(BASE)
        w, h = q.w, q.h
        for i in range(12):
            x = w * (i + .5) / 12
            c.stroke([(x, h * .05), (x + .15, h * .5), (x, h)], .06, .3, SHADE if i % 3 else 2.6, .42)
            c.stroke([(x + .5, h * .1), (x + .6, h * .7)], .04, .04, LIT, .2)
        c.stroke([(w * .25, 0), (w * .25, h)], .12, .12, 3.2, .16)            # the seam down the back
        if band is not None:
            q[band].rect(0, h - .7, w, .7, BASE)
            q[band].rect(0, h - .7, w, .14, LIT)
        c.rect(0, h - (.84 if band is not None else .14), w, .14, 3.2)
        if paint:
            paint(q)
    g.cloth("skirt", (28, length), out, lining=lining, length=length, top=top, flare=flare, stiff=.2, open=open_)


def lapels(q, ch=1, w=1.0, low=7.5):
    if q.name == "front":
        for m in mirror(q):
            q[ch].poly([(m(1.4), 0), (m(2.6), 0), (m(3.6), low), (m(3.6 - w * .5), low + .4), (m(1.9 - w * .3), 2.4)], BASE)
            q[ch].stroke([(m(1.4), 0), (m(1.8), 2.4), (m(3.2), low + .3)], .09, .09, 3.2, .1)


@garment("haori", "top", "#23252e", "#e9e4d8", "#c9a03a", sleeve=9.6)
def _(g):
    """A short open coat with square sleeves and a pale band down the front."""
    def b(q):
        if q.name == "front":
            for m in mirror(q):
                q[1].poly([(m(1.4), 0), (m(2.5), 0), (m(2.9), 12), (m(2.0), 12)], .7)
                q[1].stroke([(m(1.4), 0), (m(2.0), 12)], .09, .09, 3, .1)
        elif q.name == "back":
            q[1].poly([(2.2, 0), (5.8, 0), (5.1, .7), (2.9, .7)], .7)
    body(g, "loose", b, opening=lambda t: (2.5 + .5 * t, 5.5 - .5 * t))
    arms(g, "square", cuff=1, inside=True)
    tails(g, 5.5, .22, 3.4, band=1)
    g.tube("body", [(-1.3, 5.0, -3.0), (0, 5.5, -3.15), (1.3, 5.0, -3.0)], .16, ch=2, tone=.8)
    g.box("body", (0, 5.6, -3.2), (.8, .8, .4), None, bevel=.2, ch=2, tone=.8)


@garment("haori_sage", "top", "#b3262b", "#1c1d25", "#1c1d25", sleeve=4.4, item=True, price=140)
def _(g):
    """A red travelling coat with short sleeves and black flames climbing from the hem."""
    def b(q):
        if q.name == "front":
            for m in mirror(q):
                q[1].poly([(m(1.6), 0), (m(2.5), 0), (m(2.9), 12), (m(2.3), 12)], BASE)
    body(g, "loose", b, opening=lambda t: (2.5 + .4 * t, 5.5 - .4 * t), close=False)
    arms(g, "short", lambda q: flames(q, 12, 2, 2, 3.4))
    tails(g, 13.0, .34, 3.2, paint=lambda q: flames(q, q.h, 10, 2, 3.4))


def coat(gid, *colours, length=11, arm="easy", neck=None, extra=None, tail=None, open_=2.2, gap=lambda t: (3.2, 4.8), sleeve=10.4, slot="top", band=None, cuff=None, cut="loose", arm_extra=None, lap=False, lining=2.4, also=None, **more):
    def build(g):
        def b(q):
            if lap:
                lapels(q)
            if extra:
                extra(q)
        body(g, cut, b, opening=gap, close=False)
        arms(g, arm, arm_extra, cuff=cuff, inside=arm in ("square", "bell"))
        if neck:
            collar(g, *neck)
        if length:
            tails(g, length, open_=open_, band=band, paint=tail, lining=lining)
        if also:
            also(g)
    garment(gid, slot, *colours, sleeve=sleeve, **more)(build)


def buttons(q, x=3.5, step=2.2, c="#c7ccd4"):
    if q.name == "front":
        q[0].rect(4.0, 0, .14, 12, 3.3)
        for y in np.arange(1.2, 12, step):
            q["raw"].ell(x, y, .24, .24, "#2a2c35")
            q["raw"].ell(x - .03, y - .04, .19, .19, c)


def pockets(q, y=8.0, ch=0):
    if q.name == "front":
        for m in mirror(q):
            q[ch].rect(min(m(.5), m(2.7)), y, 2.2, 2.4, .7)
            q[ch].rect(min(m(.5), m(2.7)), y, 2.2, .6, LIT)
            q[ch].rect(min(m(.5), m(2.7)), y + .6, 2.2, .12, 3.2)


coat("coat_lab", "#ebe9e2", "#ebe9e2", "#b8322c", length=11.5, lap=True, extra=lambda q: (pockets(q), q.name == "front" and (q[2].rect(5.3, 3.3, 1.5, .5, BASE), q[2].rect(5.8, 2.8, .5, 1.5, BASE))), item=True, price=90)
coat("coat_long", "#2b2e38", "#22242c", "#c7ccd4", length=11.5, neck=(1.4, .55, 0, (2.6, 5.4)), extra=lambda q: (buttons(q), pockets(q)), item=True, price=120)
coat("coat_collar", "#8f9a86", "#5e6a5b", "#2a2c34", length=10.5, neck=(3.9, .75, 0, (3.3, 4.7)), gap=None, extra=lambda q: (buttons(q), pockets(q, 7.4)), open_=2.0, item=True, price=120)
coat("jacket_high", "#6a6d78", "#4a4c56", "#c7ccd4", length=0, neck=(3.0, .7, 0, (3.0, 5.0)), gap=None, extra=lambda q: (buttons(q, 3.5, 2.6), pockets(q, 7.6)), cut="big", arm="puff", item=True, price=80)
coat("coat_uzu", "#b8391f", "#23252e", "#e88a2c", length=9.5, neck=(1.7, .6, 1, (2.6, 5.4)), band=2, cuff=2, extra=lambda q: (q.name == "back" and swirl(q[2], 4, 5.0, 2.0, BASE, .5, 2.0), q.name == "front" and [q[2].rect(x, 0, .5, 12, BASE) for x in (2.2, 5.3)]))


def cloud(q, x, y, r):
    """A red cloud edged in white: three curls on a flat foot."""
    raw = q["raw"]
    for grow, c in ((.22, "#f1ece2"), (0, "#b5202a")):
        for dx, dy, k in ((-.75, .1, .62), (.05, -.35, .8), (.85, .1, .58), (.3, .35, .55), (-.35, .4, .5)):
            raw.ell(x + dx * r, y + dy * r, k * r + grow, k * r * .85 + grow, c)
    raw.stroke([(x - .5 * r, y + .15 * r), (x - .1 * r, y - .35 * r), (x + .45 * r, y - .1 * r), (x + .15 * r, y + .2 * r)], .05, .03, "#7a1019", .12)


coat("coat_cloud", "#1c1d25", "#8f1f28", "#8f1f28", slot="cloak", length=13.6, arm="bell", sleeve=10.2, open_=0, neck=(3.7, .85, 0, (2.8, 5.2), .9, None, .25), gap=None, lining=1.4, cut="big",
     extra=lambda q: (q.name == "front" and (cloud(q, 6.0, 4.4, 1.25), cloud(q, 1.6, 9.4, 1.0), q[0].rect(4, 0, .14, 12, 3.6)), q.name == "back" and (cloud(q, 2.4, 3.6, 1.35), cloud(q, 6.0, 8.4, 1.2))),
     arm_extra=lambda q: q.name == "left" and (cloud(q, 1.8, 3.4, 1.0), cloud(q, 2.4, 8.6, 1.1)),
     tail=lambda q: [cloud(q, x, y, r) for x, y, r in ((3.5, 5.0, 1.5), (7.6, 9.8, 1.7), (12.0, 4.4, 1.5), (16.5, 9.0, 1.7), (24.4, 5.4, 1.6), (18.9, 3.6, 1.2), (26.2, 11.0, 1.2))], item=False)


def wheel(q):
    if q.name == "back":
        for r in (.7, 1.5, 2.3):
            q[2].ring(4, 5, r, .16, BASE)
        for a in np.linspace(0, 2 * np.pi, 9)[:8]:
            q[2].stroke([(4 + .7 * np.cos(a), 5 + .7 * np.sin(a)), (4 + 2.3 * np.cos(a), 5 + 2.3 * np.sin(a))], .08, .08, SHADE, .1)
    elif q.name == "front":
        q[0].rect(4, 0, .14, 12, 3.6)
        for y in (2, 4.6, 7.2, 9.8):
            q["raw"].poly([(3.2, y), (4.9, y - .12), (4.9, y + .16), (3.2, y + .28)], "#0d0e12")


coat("coat_wheel", "#2a2833", "#7a62b0", "#cfc9da", slot="cloak", length=13.2, open_=1.4, neck=(3.5, .85, 0, (2.9, 5.1), .9, None, .25), gap=None, cuff=1, band=1, lining=1.4, extra=wheel, arm="bell", sleeve=10.2)


def fur(g, bone, line, r, ch=1, n=9, rigid=None, seed=1):
    """A thick roll of fur, spiky all round."""
    rng = np.random.default_rng(seed)

    def paint(q):
        q[ch].fill(BASE)
        for _ in range(int(q.w * q.h * 5)):
            x, y = rng.uniform(0, q.w), rng.uniform(0, q.h)
            q[ch].stroke([(x, y), (x + rng.uniform(-.25, .25), y + .5)], .09, .02, rng.choice([LIT, SHADE, 0, 2.6]), .1)
    bumps = 1 + rng.uniform(-.14, .14, 64)
    g.tube(bone, line, r, ch=ch, n=n, seg=22, paint=paint, rigid=rigid, taper=lambda t: bumps[int(t * 63)])


def _fur_coat(g):
    ring = [(4.3 * np.cos(a), -.35 - .5 * np.sin(a) + (.9 if np.sin(a) < -.6 else 0), 3.0 * np.sin(a) + .2) for a in np.linspace(-np.pi / 2 + .32, 1.5 * np.pi - .32, 12)]
    fur(g, "body", ring, .95, rigid=0)
    fur(g, "arms", [(1.5 + 2.9 * np.cos(a), 10.2, 2.9 * np.sin(a)) for a in np.linspace(0, 2 * np.pi, 9)], .55, seed=4, rigid=11)


coat("coat_fur", "#3c3a42", "#cfc6b4", "#8a8276", length=6.5, extra=lambda q: (q.name == "front" and q[0].rect(4, 0, .14, 12, 3.4), pockets(q)), also=_fur_coat, open_=2.4, sleeve=10.2, item=True, price=130)


def chains(g):
    g.tube("body", [(-3.2, -.3, -2.9), (-2.4, 2.2, -3.35), (-.9, 3.4, -3.3), (.4, 2.9, -3.2)], .17, ch=2, tone=.6, n=5, seg=16,
           paint=lambda q: (q[2].fill(LIT), [q[2].rect(0, y, q.w, .16, 3.2) for y in np.arange(.1, q.h, .42)]), rigid=1)


coat("coat_star", "#23263a", "#c9a03a", "#d9b14a", length=13.0, neck=(2.6, .75, 0, (2.3, 5.7), .9, None, .35), gap=lambda t: (2.4 - .3 * t, 5.6 + .3 * t), open_=4.4, cuff=1, cut="big", arm="puff", band=1, also=chains,
     extra=lambda q: (q.name == "front" and [q["raw"].ell(m(1.7), y, .3, .3, "#d9b14a") for m in mirror(q) for y in (2.4, 5, 7.6)], q.name == "back" and (q[1].rect(1.5, 8.6, 5, .6, BASE),)), item=True, price=220)
coat("coat_trench", "#a58a5e", "#5e4a30", "#5e4a30", length=11.5, neck=(1.6, .6, 0, (2.0, 6.0), .9, None, .25), lap=False, cuff=None, extra=lambda q: (buttons(q, 2.6, 2.4, "#3a2d1e"), buttons(q, 5.4, 2.4, "#3a2d1e")), gap=None, also=lambda g: sash(g, 1, (8.4, 9.6), .95, 1.0), item=True, price=120)


# ------------------------------------------------------------------ cloaks

def cape_paint(motif=None, torn=0, band=None, seed=1):
    def out(q):
        c, w, h = q[0], q.w, q.h
        c.fill(BASE)
        for i in range(6):
            x = w * (i + .5) / 6
            c.stroke([(x, 0), (x + .3, h * .4), (x - .1, h * .75), (x + .15, h)], .1, .55, SHADE, .55)
            c.stroke([(x + .7, h * .05), (x + .95, h * .45), (x + .7, h * .9)], .05, .1, LIT, .26)
            c.stroke([(x - .3, h * .55), (x - .25, h)], .03, .22, 2.8, .2)
        c.rect(0, 0, w, .7, LIT)
        if band is not None:
            q[band].rect(0, h - 1.6, w, 1.6, BASE)
            q[band].rect(0, h - 1.6, w, .2, LIT)
            c.rect(0, h - 1.75, w, .16, 3.2)
        else:
            c.rect(0, h - .16, w, .16, 3.2)
        if motif:
            motif(q)
        if torn:
            rng = np.random.default_rng(seed)
            for p in (q[0], q[1], q[2], q["raw"]):
                p.cuts = getattr(p, "cuts", [])
            x = 0
            while x < w:
                a, d = rng.uniform(.5, 1.3), rng.uniform(.6, 3.0) * torn
                _hole(q, [(x, h + .1), (x + a * .5, h - d), (x + a, h + .1)])
                x += a + rng.uniform(.1, .7)
            for _ in range(3):
                x, y = rng.uniform(1, w - 2), rng.uniform(h * .5, h - 4)
                _hole(q, [(x, y), (x + .5, y + .5), (x + .3, y + 1.7), (x - .15, y + .9)])
    return out


def _hole(q, pts):
    for c in (0, 1, 2, "raw"):
        p = q[c]
        p.on.paste(0, (0, 0), _im(p.mask(pts)))


def _im(a):
    from PIL import Image
    return Image.fromarray(a)


def yoke(g, ch=0, out=.95, low=3.0, extra=None, front=(3.1, 4.9), clasp="#c9a03a"):
    """What holds a cloak: cloth over the shoulders, closed in front."""
    def paint(q):
        c = q[ch]
        c.fill(BASE)
        side_shade(c)
        drape(c, 1, 11, 3, 14, SHADE, .4)
        hem(c, 11.9)
        if extra:
            extra(q)
    g.shell("body", [(-.35, .1, .4, .5), (.1, .7, .75, .85), (low, out, out, out + .1)], paint, r=1.0, opening=lambda t: front, rim=.3)
    g.shell("arms", [(-.5, .3, .45, .55, .3), (.2, .75, .75, .8, .3), (low, 1.05, .95, 1.1, .3)], paint, r=1.0, cap=.6)
    if clasp:
        for s in (-1, 1):
            g.box("body", (s * 1.5, .75, -3.1), (.9, .9, .4), None, bevel=.2, tone=clasp)
        g.tube("body", [(-1.4, .8, -3.2), (0, 1.35, -3.35), (1.4, .8, -3.2)], .14, ch=2, tone=.8)


def cloak(gid, *colours, motif=None, length=19, width=11.5, wrap=1.6, flare=.28, torn=0, band=None, neck=None, clasp="#c9a03a", hood=False, lining=1.5, extra=None, inner=1, seed=1, **more):
    def build(g):
        yoke(g, clasp=clasp, extra=extra)
        g.cloth("cape", (width, length), cape_paint(motif, torn, band, seed), inside=lambda q: (q[inner].fill(lining), [q[inner].stroke([(x, 0), (x + .2, q.h)], .1, .4, lining + .8, .4) for x in np.arange(1, q.w, 1.9)]),
                length=length, width=width, wrap=wrap, flare=flare, stiff=.12)
        if neck:
            collar(g, *neck)
        if hood:
            hood_down(g)
    garment(gid, "cloak", *colours, **more)(build)


def hood_down(g):
    """A hood lying on the back."""
    def paint(q):
        base(q)
        c = q[0]
        c.rect(0, 0, q.w, 1.2, LIT)
        crease(c, [(q.w * .2, 2), (q.w * .5, 7), (q.w * .8, 2)], SHADE, .5)
        crease(c, [(q.w * .1, 5), (q.w * .5, 10.5), (q.w * .9, 5)], SHADE, .5)
    g.shell("body", [(-1.0, .75, 1.3, 2.7), (-.3, 1.0, 1.4, 3.5), (1.6, .8, .9, 3.3), (3.6, .1, .3, 2.0), (4.3, -.6, .0, 1.0)], paint, r=1.4, opening=lambda t: (1.6 - 1.7 * t, 6.4 + 1.7 * t), rim=.45)


def back_leaf(q, x=5.75, y=6.4, r=1.9, c=2):
    """The tree-and-hands crest, simply: a ring with a forked trunk."""
    q[c].ring(x, y, r, .3, BASE)
    q[c].stroke([(x, y + r * .8), (x, y - r * .1)], .4, .3, BASE, .45)
    for s in (-1, 1):
        q[c].stroke([(x, y + r * .2), (x + s * r * .45, y - r * .1), (x + s * r * .4, y - r * .6)], .3, .1, BASE, .34)
    q[c].stroke([(x, y), (x, y - r * .7)], .25, .1, BASE, .3)


cloak("cape_plain", "#d8d3c8", "#bdb7a9", "#8a5a34", item=False)
cloak("cape_fan", "#232a44", "#171b2c", "#c9a03a", motif=lambda q: fan(q["raw"], 5.75, 5.2, 1.9))
cloak("cape_tree", "#34482f", "#24331f", "#c3a05a", motif=back_leaf, band=None)
cloak("cape_swirl", "#9c3020", "#5c1a14", "#e9b46a", motif=lambda q: swirl(q[2], 5.75, 6.2, 2.4, BASE, .55, 2.2))
cloak("cape_ruler", "#ebe7dc", "#b3262b", "#b3262b", band=2, length=20, motif=lambda q: (q[2].ell(5.75, 6, 2.0, 2.0, BASE), q[2].ell(5.75, 6, 1.5, 1.5, SHADE), q["raw"].stroke([(5.75, 4.8), (5.2, 6.2), (5.75, 7.2), (6.3, 6.2), (5.75, 4.8)], .16, .16, "#f1ece2", .26)))
cloak("cape_torn", "#2b2b33", "#1b1b21", "#6b6f7a", torn=1, seed=3, clasp="#8d95a1", length=18.5)
cloak("cape_travel", "#7a6146", "#574330", "#574330", torn=.3, seed=5, length=18, hood=True, item=True, price=80)
cloak("cape_mist", "#3c5468", "#26384a", "#8d95a1", torn=.7, seed=9, neck=(2.2, .7, 0, (2.5, 5.5), .9, None, .25), clasp="#8d95a1", length=18)
cloak("cape_war", "#1b1c26", "#4a1518", "#7a1f22", length=21, width=13, flare=.4, wrap=2.0, neck=(3.4, .9, 0, (1.6, 6.4), .9, None, .45), clasp="#8d95a1", torn=.35, seed=12, item=True, price=260)
cloak("cape_fur", "#4a2f2a", "#2d1c1a", "#c9a03a", hood=False, extra=None, item=True, price=160)
_old = None


def _fur_cape(g, build=None):
    ring = [(5.6 * np.cos(a), .2 - .6 * np.sin(a), 3.3 * np.sin(a) + .2) for a in np.linspace(-np.pi / 2 + .5, 1.5 * np.pi - .5, 12)]
    fur(g, "body", ring, 1.15, ch=1, rigid=0, seed=8)


from wear_kit import Garment  # noqa: E402

_first = Garment.ALL["cape_fur"].more["build"]
Garment.ALL["cape_fur"].more["build"] = lambda g: (_first(g), _fur_cape(g))
Garment.ALL["cape_fur"].colours[1] = "#d8cdb8"


@garment("poncho", "cloak", "#8a6a48", "#d8c9a4", "#5e4630", item=True, price=70)
def _(g):
    """A desert wrap: one wide piece over both shoulders, stripes at the hem."""
    def paint(q):
        base(q)
        drape(q[0], 1, 11, 3, 6, SHADE, .42)
        for y, c in ((8.4, 1), (9.6, 2)):
            q[c].rect(0, y, q.w, .55, BASE)
        hem(q[0], 11.95)
    g.shell("body", [(-.4, .1, .4, .5), (.3, .9, .9, .95), (5, 1.3, 1.3, 1.4), (9.4, 1.4, 1.5, 1.6)], paint, r=1.3, inside=True)
    g.shell("arms", [(-.6, .3, .45, .5, .3), (.3, .9, .85, .9, .3), (5, 1.35, 1.25, 1.35, .3), (7.2, 1.5, 1.4, 1.5, .3)], paint, r=1.1, cap=.6, inside=True)
    collar(g, 1.7, .7, open_=None and (0, 0) or (3.9, 4.1), extra=None)


# ------------------------------------------------------------------ street clothes

@garment("hoodie", "top", "#8a8f9c", "#8a8f9c", "#ece8dd", sleeve=10.4, item=True, price=60)
def _(g):
    def b(q):
        c = q[0]
        c.rect(0, 10.9, q.w, 1.1, 1.6)
        c.rect(0, 10.8, q.w, .13, 3.3)
        if q.name == "front":
            c.poly([(1.6, 7.2), (6.4, 7.2), (7.0, 9.4), (7.0, 10.6), (1.0, 10.6), (1.0, 9.4)], .75)
            c.stroke([(1.6, 7.2), (1.0, 9.4), (1.0, 10.6)], .1, .1, 3, .12)
            c.stroke([(6.4, 7.2), (7.0, 9.4), (7.0, 10.6)], .1, .1, 3, .12)
            c.stroke([(1.6, 7.2), (6.4, 7.2)], .1, .1, 3, .12)
            for x, l in ((3.2, 4.2), (4.8, 3.6)):
                q[2].stroke([(x, .8), (x + .05, l)], .17, .17, BASE, .19)
                q["raw"].rect(x - .09, l, .28, .4, "#8b929e")
    body(g, "big", b, close=False)
    arms(g, "puff", cuff=0)
    hood_down(g)


@garment("bomber", "top", "#3d4a35", "#1d1e25", "#d8762c", sleeve=10.4, item=True, price=85)
def _(g):
    """A short flight jacket, orange inside."""
    def b(q):
        q[1].rect(0, 10.7, q.w, 1.3, BASE)
        for x in np.arange(.1, q.w, .4):
            q[1].rect(x, 10.8, .13, 1.2, 3)
        if q.name == "front":
            for m in mirror(q):
                q[2].poly([(m(2.3), 0), (m(3.0), 0), (m(3.0), 10.7), (m(2.6), 10.7)], BASE)
                q[0].poly([(m(.5), 7.4), (m(1.8), 7.0), (m(1.85), 7.35), (m(.55), 7.75)], 3.3)
        elif q.name == "back":
            q["raw"].stroke([(2, 5.8), (3.2, 3.4), (4, 5.2), (4.8, 3.4), (6, 5.8)], .1, .1, "#e6dfcf", .4)
            q["raw"].ell(4, 4.0, .5, .5, "#d8762c")
    body(g, "big", b, opening=lambda t: (2.8, 5.2), close=False)

    def a(q):
        q[1].rect(0, 10.9, q.w, 1.1, BASE)
        for x in np.arange(.1, q.w, .4):
            q[1].rect(x, 11, .13, 1, 3)
        if q.name == "left":
            q[2].rect(1.2, 2.4, 1.6, .35, BASE)
            q[0].rect(1.2, 2.75, 1.6, 1.5, .6)
    arms(g, "puff", a)

    def neck(q):
        q[1].fill(BASE)
        for x in np.arange(.1, q.w, .4):
            q[1].rect(x, 0, .13, 12, 3)
        q[1].rect(0, 0, q.w, 1.5, LIT)
    g.shell("body", [(-.9, .5, 1.6, 1.9), (.5, .4, .9, 1.0)], neck, r=1.2, opening=lambda t: (2.6, 5.4), rim=.35)


@garment("shirt_open", "top", "#c9362f", "#f1d9a8", "#23242c", sleeve=4.4, item=True, price=55)
def _(g):
    """A loose holiday shirt worn open, big leaves printed on it."""
    def leafs(q, spots):
        for x, y, r, a in spots:
            for k in (-.7, -.35, 0, .35, .7):
                q[1].stroke([(x, y), (x + r * np.cos(a + k), y + r * np.sin(a + k))], .05, .03, BASE, .34)

    def b(q):
        leafs(q, [(1.6, 3.4, 1.9, .6), (6.6, 6.4, 1.8, 2.4), (2.0, 10.4, 1.7, -.8), (6.4, 1.8, 1.4, 1.8)])
        if q.name == "front":
            for m in mirror(q):
                q[0].poly([(m(1.2), 0), (m(2.6), 0), (m(2.5), 2.8), (m(1.3), 1.6)], LIT)
                q[0].stroke([(m(1.2), 0), (m(1.3), 1.6), (m(2.5), 2.8)], .1, .1, 3.2, .12)
    body(g, "loose", b, opening=lambda t: (2.6 - .2 * t, 5.4 + .2 * t))
    arms(g, "short", lambda q: leafs(q, [(1.4, 7, 2.6, -.4)]))


@garment("jacket_crop", "top", "#7b2f8f", "#e8c13a", "#23242c", sleeve=10.4, item=True, price=110)
def _(g):
    """A short loud jacket with sharp shoulders and gold hooks."""
    def b(q):
        q[1].rect(0, 10.8, q.w, 1.2, BASE)
        q[1].rect(0, 10.8, q.w, .2, LIT)
        if q.name == "front":
            for m in mirror(q):
                q[1].poly([(m(1.3), 0), (m(2.6), 0), (m(2.6), 10.8), (m(2.0), 10.8)], BASE)
        elif q.name == "back":
            q[1].poly([(4, 2.0), (4.7, 4.2), (6.6, 4.2), (5.1, 5.6), (5.7, 7.8), (4, 6.5), (2.3, 7.8), (2.9, 5.6), (1.4, 4.2), (3.3, 4.2)], BASE)
    body(g, [(0, .35, .5, .5), (2.5, .7, .8, .8), (6.4, .8, .85, .9), (7.4, .6, .65, .7)], b, opening=lambda t: (2.6, 5.4), close=False)
    arms(g, [(-.7, .5, .3, .3, 0), (.1, 1.2, .7, .7, .2), (3, .9, .8, .85, .3), (10.4, .55, .55, .6, .3)], cuff=1)
    collar(g, 2.0, .6, open_=(1.8, 6.2), flare=.3)
    for s in (-1, 1):
        for y in (2.2, 5.0):
            g.box("body", (s * 1.7, y, -3.1), (.8, .5, .3), None, bevel=.1, tone="#e8c13a")


@garment("pants_baggy", "bottom", "#4a5a78", "#6f7f9c", "#d8b04a", leg=11.2, item=True, price=50)
def _(g):
    """Very loose trousers that stack on the shoe."""
    def x(q):
        c = q[0]
        if q.name == "left":
            c.rect(1.9, 0, .12, 12, 3)
            c.rect(2.1, 0, .1, 12, LIT)
        if q.name in ("front", "back"):
            q[1].poly([(q.g(1.0), 3.4), (q.g(3.0), 3.1), (q.g(3.2), 6.6), (q.g(1.2), 6.9)], 1.0, soft=150)
            bunch(c, 9.0, 11.8, 3, 7)
    legs(g, "baggy", x, seat=.45)


@garment("pants_cargo", "bottom", "#6b6a4a", "#565539", "#23242c", leg=10.6, item=True, price=55)
def _(g):
    legs(g, "cuffed", lambda q: q.name in ("front", "back") and crease(q[0], [(q.g(.4), 5.4), (q.g(3.4), 6.2)], 2.8, .16), seat=.4)

    def pocket(q):
        q[0].fill(.85)
        q[0].rect(0, 0, q.w, q.h * .35, LIT)
        q[0].rect(0, q.h * .35, q.w, .1, 3.3)
        q[0].rect(0, q.h - .1, q.w, .1, 3.3)
        if q.name == "left":
            q[2].ell(q.w / 2, q.h * .33, .16, .16, BASE)
    g.box("legs", (4.95, 6.2, 0), (.55, 2.9, 2.9), pocket, bevel=.18, rigid=5)


@garment("joggers", "bottom", "#23242c", "#e9e6df", "#e9e6df", leg=10.6, item=True, price=40)
def _(g):
    legs(g, "cuffed", lambda q: q.name == "left" and [q[1].rect(x, 0, .42, 12, BASE) for x in (1.2, 2.0)], seat=.35)


@garment("pants_ripped", "bottom", "#2a2c36", "#8b929e", "#8b929e", leg=11, item=True, price=60)
def _(g):
    """Black trousers with straps, a chain and torn knees."""
    def x(q):
        if q.name == "front":
            for y in (4.6, 6.0, 7.2):
                q["raw"].poly([(q.g(.7), y), (q.g(2.0), y - .15), (q.g(3.4), y + .1), (q.g(2.0), y + .35)], "#14151b")
                q[1].stroke([(q.g(1.0), y + .1), (q.g(3.1), y + .12)], .03, .03, LIT, .08)
    legs(g, "straight", x, seat=.3)
    for y in (2.0, 8.8):
        g.shell("legs", [(y, .62, .72, .75, .04), (y + .8, .62, .72, .75, .04)], lambda q: (q[2].fill(3.4), q[2].rect(0, 0, q.w, 3, 2.2)), r=.8, rim=.12)
    g.tube("body", [(4.75, 10.4, -1.6), (5.4, 13.2, -1.2), (5.5, 13.8, .6), (4.9, 10.6, 1.9)], .16, ch=1, tone=.4, n=5, seg=16, rigid=11)


@garment("trousers_suit", "bottom", "#3a3d4a", "#3a3d4a", "#23242c", leg=10.9, item=True, price=60)
def _(g):
    legs(g, "straight", lambda q: q.name in ("front", "back") and q[0].stroke([(q.g(2.1), 0), (q.g(2.1), 11.8)], .1, .1, LIT, .12), seat=.28)


@garment("hakama_wide", "bottom", "#f0ece2", "#f0ece2", "#c9403a", leg=11.2, item=True, price=70)
def _(g):
    """Pleated wide trousers tied with a cord."""
    def x(q):
        c = q[0]
        for i in range(3):
            v = (i + .6) * q.w / 3
            c.stroke([(v, .3), (v + .05, 6), (v + .15, 11.8)], .06, .12, 2.7, .16)
            c.stroke([(v + .22, .8), (v + .3, 9)], .03, .03, LIT, .14)
    legs(g, "wide", x, seat=.35)
    sash(g, 2, (9.0, 9.8), .5, .6)


# ------------------------------------------------------------------ on the skin

def thin(gid, slot, *colours, **more):
    return garment(gid, slot, *colours, **more)


def _strips(q, y0, y1, c=0, seed=3, step=.78, slope=.3):
    gl.bandage(q[c], y0, y1, seed, step, slope)


@thin("sarashi", "under", "#e6dfcf", item=True, price=15)
def _(g):
    g.on("body", lambda q: _strips(q, 2.6, 9.2))
    g.limbs("arms", lambda q: _strips(q, 6.2, 10.6, seed=5))


@thin("net_long", "under", "#2a2b33", "#2a2b33", "#15161b", sleeve=10.4, item=True, price=25)
def _(g):
    def net(q, y0, y1):
        m = q[0].mask([(0, y0), (q.w, y0), (q.w, y1), (0, y1)])
        for i in range(-12, 22):
            y = i * .8
            q[0].stroke([(0, y), (q.w, y + q.w)], .11, .11, 1.6, .11, m)
            q[0].stroke([(q.w, y), (0, y + q.w)], .11, .11, 1.6, .11, m)
        q[0].rect(0, y1 - .1, q.w, .3, SHADE)
    g.on("body", lambda q: net(q, .4 if q.name in ("front", "back") else 0, 11.4))
    g.limbs("arms", lambda q: net(q, 0, 10.2))
    g.limbs("legs", lambda q: net(q, 0, 4.2))


@thin("suit_dark", "under", "#22232c", "#34363f", "#8f2430", sleeve=10.6, item=True, price=60)
def _(g):
    """A close suit with crossed straps."""
    gl.shirt("turtleneck")(g.skin[0])
    g.uses_skin = True

    def b(q):
        if q.name in ("front", "back"):
            for a, z in ((1.0, 6.8), (7.0, 1.2)):
                q[1].stroke([(a, .3), ((a + z) / 2, 4.4), (z, 8.8)], .75, .75, BASE, .8)
                q[1].stroke([(a + .3, .3), ((a + z) / 2 + .3, 4.4), (z + .3, 8.8)], .08, .08, 3, .1)
            if q.name == "front":
                q["raw"].rect(3.5, 4.0, 1.0, 1.0, "#8d95a1")
                q["raw"].rect(3.75, 4.25, .5, .5, "#3a3f49")
        q[2].rect(0, 9.0, q.w, .9, BASE)
        q[2].rect(0, 9.0, q.w, .15, LIT)
    g.on("body", b)


@thin("jumpsuit", "under", "#3f9a45", "#3f9a45", "#e9e6df", sleeve=10.2, item=True, price=45)
def _(g):
    """One tight green piece."""
    gl.shirt("longsleeve")(g.skin[0])
    g.uses_skin = True

    def b(q):
        if q.name == "front":
            q[0].stroke([(4, 1), (4, 11.8)], .1, .1, 2.8, .12)
        q[0].rect(0, 10.6, q.w, 1.4, BASE)
    g.on("body", b)

    def neck(q):
        q[0].fill(LIT)
        q[0].rect(0, 7, q.w, 5, SHADE)
    g.shell("body", [(-.7, .1, .7, .7), (.2, .15, .3, .3)], neck, r=1.0, opening=lambda t: (3.0, 5.0), rim=.2)


thin("jumpsuit_legs", "bottom", "#3f9a45", leg=11.2)(lambda g: (gl.pants(11.2)(g.skin[0]), setattr(g, "uses_skin", True)))


@thin("wetsuit", "under", "#1f2230", "#2f6f9a", "#e9e6df", sleeve=5.2, item=True, price=45)
def _(g):
    def b(q):
        c = q[0]
        c.fill(BASE)
        side_shade(c)
        if q.name in ("front", "back"):
            gl.folds_front(c) if q.name == "front" else crease(c, [(4, 1), (4, 10)], SHADE, .2)
        else:
            q[1].poly([(.8, 0), (3.2, 0), (2.6, 12), (1.4, 12)], BASE)
        if q.name == "front":
            q[2].rect(3.93, .6, .14, 6, BASE)
    g.on("body", b)
    g.limbs("arms", lambda q: (q[0].rect(0, 0, q.w, 5, BASE), q[1].rect(0, 5, q.w, .35, BASE)))
    g.limbs("legs", lambda q: (q[0].rect(0, 0, q.w, 5.4, BASE), q[1].rect(0, 5.4, q.w, .35, BASE)))


@thin("swimsuit", "under", "#c9362f", "#f1ece2", "#f1ece2", item=True, price=25)
def _(g):
    def b(q):
        c = q[0]
        if q.name in ("front", "back"):
            low = 2.2 if q.name == "front" else 3.4
            c.poly([(1.4, 0), (2.1, 0), (2.8, low * .8), (4, low), (5.2, low * .8), (5.9, 0), (6.6, 0), (7.1, 2.2), (8, 3.4), (8, 12), (0, 12), (0, 3.4), (.9, 2.2)], BASE)
            if q.name == "front":
                gl.folds_front(c)
                c.on.paste(0, (0, 0), _im(c.mask([(2.1, 0), (2.8, low * .8), (4, low), (5.2, low * .8), (5.9, 0)])))
                c.on.paste(0, (0, 0), _im(c.mask([(0, 0), (1.35, 0), (.85, 2.2), (0, 3.3)])))
                c.on.paste(0, (0, 0), _im(c.mask([(8, 0), (6.65, 0), (7.15, 2.2), (8, 3.3)])))
            q[1].stroke([(2.1, 0), (2.8, low * .8), (4, low), (5.2, low * .8), (5.9, 0)], .14, .14, BASE, .16)
        else:
            c.rect(0, 3.4, 4, 8.6, BASE if q.name == "right" else SHADE)
    g.on("body", b)
    g.limbs("legs", lambda q: q[0].poly([(0, 0), (q.w, 0), (q.w, .7), (0, 1.0)], BASE))


@garment("swim_shorts", "bottom", "#2f7f9a", "#f1ece2", "#f1ece2", leg=5.6, item=True, price=25)
def _(g):
    legs(g, [(0, .28, .38, .38, .04), (3, .5, .58, .58, .04), (5.6, .65, .72, .75, .04)],
         lambda q: (q[1].rect(0, 9.6, q.w, .7, BASE), q[1].rect(0, 10.8, q.w, .35, BASE), q.name == "left" and flower(q, 2, 5, 2.0, 1, 2)), seat=.28)


@garment("pajama_top", "top", "#8fa9c9", "#f1ece2", "#f1ece2", sleeve=9.8, item=True, price=30)
def _(g):
    def stars(q):
        for x, y in ((1.2, 2.6), (3.0, 6.0), (6.4, 4.2), (5.2, 9.6), (1.4, 9.2)):
            if x < q.w - .5:
                q[1].poly([(x, y - .55), (x + .16, y - .16), (x + .55, y), (x + .16, y + .16), (x, y + .55), (x - .16, y + .16), (x - .55, y), (x - .16, y - .16)], BASE)

    def b(q):
        stars(q)
        if q.name == "front":
            q[1].stroke([(4, 1.6), (4, 11.8)], .12, .12, BASE, .14)
            for y in (3, 5.4, 7.8, 10.2):
                q[1].ell(4.4, y, .2, .2, LIT)
            for m in mirror(q):
                q[1].poly([(m(2.2), 0), (m(3.2), 0), (4, 1.8), (m(2.6), 1.9)], BASE)
    body(g, "loose", b)
    arms(g, "easy", stars, cuff=1)


garment("pajama_pants", "bottom", "#8fa9c9", "#f1ece2", "#f1ece2", leg=10.6, item=True, price=25)(
    lambda g: legs(g, "straight", lambda q: [q[1].poly([(x, y - .5), (x + .15, y - .15), (x + .5, y), (x + .15, y + .15), (x, y + .5), (x - .15, y + .15), (x - .5, y), (x - .15, y - .15)], BASE) for x, y in ((1.1, 2.4), (2.8, 5.2), (1.4, 8.2))], seat=.3))


@garment("puffer", "top", "#c96a2c", "#23242c", "#e9e6df", sleeve=10.4, item=True, price=90)
def _(g):
    """A thick quilted winter jacket."""
    def quilt(q):
        q[0].fill(BASE)
        for i in range(5):
            y = i * 2.4
            q[0].rect(0, y + .15, q.w, .6, LIT)
            q[0].rect(0, y + 1.6, q.w, .6, SHADE)
            q[0].rect(0, y + 2.25, q.w, .16, 3.4)
            for x in np.arange(.5, q.w, 1.3):
                q[0].stroke([(x, y + 2.3), (x + .1, y + 1.7)], .04, .02, 2.8, .1)
        if q.name == "front":
            q[1].rect(3.85, 0, .3, 12, BASE)
    rows = []
    for i in range(5):
        y = 12.2 * i / 5
        rows += [(y + .05, .75, .85, .85), (y + 1.2, 1.35, 1.4, 1.45)]
    g.shell("body", rows + [(12.3, .75, .85, .9)], quilt, r=1.2)
    rows = [(-.4, .3, .4, .4, 0)]
    for i in range(5):
        y = .4 + 2.0 * i
        rows += [(y + 1.0, 1.3, 1.2, 1.25, .5), (y + 2.0, .8, .75, .8, .3)]
    g.shell("arms", rows, quilt, r=1.1, cap=.4)
    collar(g, 2.0, .75, open_=(3.0, 5.0))


# ------------------------------------------------------------------ feet

@garment("boots_ninja", "feet", "#22242e", "#3a3d4a", "#14151b", item=True, price=40)
def _(g):
    """High soft boots, open at the toes, strapped up the shin."""
    def paint(q):
        c = q[0]
        c.rect(0, 5.6, q.w, 6.4, BASE)
        side_shade(c) if False else None
        c.rect(0, 5.6, q.w, .3, LIT)
        for y in (6.6, 8.0, 9.4):
            q[1].poly([(0, y), (q.w, y + .3), (q.w, y + .85), (0, y + .55)], BASE)
            q[1].stroke([(0, y + .58), (q.w, y + .88)], .1, .1, 3.2, .1)
        if q.name == "front":
            c.on.paste(0, tuple(int(k * 48) for k in (.4, 11.2, q.w - .4, 11.75)))
    g.limbs("legs", paint)
    g.shell("legs", [(5.5, .2, .24, .24, .04), (6.1, .22, .26, .26, .04)], lambda q: (q[0].fill(LIT), q[0].rect(0, 9, q.w, 3, 3)), r=.6, rim=.15)
    g.shell("legs", [(11.45, .16, .3, .18, .04), (12.0, .2, .38, .2, .04)], lambda q: q[2].fill(1.6), r=.8, rim=0, rigid=11.7)


def tabi(gid, colour, second, claps=0, straw=False, wraps=False, **more):
    @garment(gid, "feet", colour, second, "#c7ccd4", **more)
    def _(g):
        def paint(q):
            c, w = q[0], q.w
            top = 9.0 if not claps else 6.4
            if not straw:
                c.rect(0, top, w, 12 - top, BASE)
                c.rect(0, top, w, .2, LIT)
                c.rect(0, 10.9, w, .2, SHADE)
                if q.name == "front":
                    c.stroke([(q.g(1.4), 10.4), (q.g(1.4), 12)], .1, .16, 4, .16)
                if claps and q.x.inner is False and q.name in ("back",):
                    for i in range(claps):
                        q["raw"].rect(w / 2 - .5, top + .7 + i * 1.0, 1.0, .4, "#b9c0ca")
            if wraps:
                gl.bandage(q[1], 7.0, 10.8, 5, .7, .35)
            if straw:
                q[0].stroke([(0, 9.8), (w / 2, 10.1), (w, 9.8)], .4, .4, BASE, .42)
                q[0].stroke([(0, 9.95), (w / 2, 10.25), (w, 9.95)], .1, .1, 3, .1)
                if q.name == "front":
                    for m in ((lambda x: x), (lambda x: w - x)):
                        q[0].stroke([(m(.1), 10.6), (w / 2, 11.5)], .32, .32, BASE, .34)
        g.limbs("legs", paint)
        ch = 0 if straw else 1

        def sole(q):
            q[ch].fill(1.2)
            if straw:
                for x in np.arange(0, q.w, .35):
                    q[ch].rect(x, 0, .1, 12, 2.6)
            q[ch].rect(0, 0, q.w, 3, .5)
        g.shell("legs", [(11.5, .16, .3, .18, .04), (12.0, .2, .36, .2, .04)], sole, r=.8, rim=0, rigid=11.7)


tabi("tabi", "#e9e4d8", "#8a5a34")
tabi("jika_tabi", "#23252e", "#14151b", claps=4)
tabi("waraji", "#c9a767", "#c9a767", straw=True)
tabi("sandals_wrapped", "#3a3d4a", "#e6dfcf", wraps=True)


@garment("boots_combat", "feet", "#2a2320", "#3f352f", "#c9a03a", item=True, price=60)
def _(g):
    """Heavy laced boots."""
    def shaft(q):
        c = q[0]
        base(q)
        c.rect(0, 0, q.w, 1.2, LIT)
        c.rect(0, 1.2, q.w, .3, 3)
        if q.name == "front":
            for y in np.arange(2, 11, 1.5):
                q["raw"].stroke([(.9, y), (3.1, y + .7)], .16, .16, "#d8cfb8", .2)
                q["raw"].stroke([(3.1, y), (.9, y + .7)], .16, .16, "#d8cfb8", .2)
        elif q.name == "back":
            q[2].rect(1.6, 0, .8, 2.4, BASE)
    g.shell("legs", [(6.6, .4, .45, .5, .04), (7.2, .5, .5, .55, .04), (10.4, .42, .5, .5, .04), (11.4, .5, .7, .5, .04)], shaft, r=.8, rim=.2)

    def shoe(q):
        q[1].fill(BASE)
        if q.name == "top":
            q[1].rect(0, 0, q.w, q.h, LIT)
        else:
            q[1].rect(0, 0, q.w, q.h * .35, LIT)
            q[1].rect(0, q.h * .7, q.w, q.h, SHADE)
    g.box("legs", (2.2, 10.85, -.55), (4.3, 1.5, 5.6), shoe, bevel=.5, rigid=11.3)
    g.box("legs", (2.25, 11.72, -.5), (4.6, .56, 6.0), lambda q: (q[0].fill(2.6), [q[0].rect(x, .2, .3, 1, 4.4) for x in np.arange(.2, q.w, .7)]), bevel=.1, rigid=11.3)


@garment("boots_snow", "feet", "#8a6a48", "#e6dfcf", "#5e4630", item=True, price=50)
def _(g):
    g.shell("legs", [(6.4, .5, .55, .55, .04), (9, .6, .65, .65, .04), (11.5, .55, .8, .6, .04)], lambda q: (base(q), bunch(q[0], 4, 9, 2, 3)), r=.9)
    fur(g, "legs", [(2.0 + 2.55 * np.cos(a), 6.5, 2.6 * np.sin(a)) for a in np.linspace(0, 2 * np.pi, 9)], .5, seed=6, rigid=7)
    g.box("legs", (2.2, 11.1, -.5), (4.4, 1.7, 5.8), lambda q: (q[0].fill(BASE), q[0].rect(0, 0, q.w, .4, LIT)), bevel=.55, rigid=11.3)


@garment("leg_warmers", "legs", "#d8762c", "#b85a1c", item=True, price=20)
def _(g):
    def paint(q):
        base(q)
        for x in np.arange(.2, q.w, .55):
            q[0].stroke([(x, 0), (x + .06, 12)], .12, .12, 2.7, .14)
        for y in (3.5, 7.0):
            q[0].stroke([(0, y), (q.w / 2, y + .6), (q.w, y)], .1, .1, SHADE, .7)
    g.shell("legs", [(6.0, .3, .35, .35, .04), (6.6, .6, .62, .65, .04), (8.4, .8, .8, .85, .04), (10.4, .95, 1.0, 1.0, .04), (11.0, .75, .8, .8, .04)], paint, r=.8)


# ------------------------------------------------------------------ hands

garment("hand_wraps", "hands", "#e6dfcf")(lambda g: g.limbs("arms", lambda q: _strips(q, 6.6, 11.3, seed=4)))


@garment("gloves_cut", "hands", "#23242c", "#8f2430", "#9aa1ab", item=True, price=20)
def _(g):
    g.limbs("arms", lambda q: (q[0].rect(0, 9.0, q.w, 2.2, BASE), q[0].rect(0, 9.0, q.w, .2, LIT), q[1].rect(0, 9.5, q.w, .5, BASE), q[0].rect(0, 11.1, q.w, .13, 3.6)))
    g.shell("arms", [(8.7, .2, .22, .22, .1), (9.4, .22, .24, .24, .12)], lambda q: (q[0].fill(LIT), q[0].rect(0, 8, q.w, 4, 2.4)), r=.6, rim=.12)


@garment("mittens", "hands", "#b3262b", "#e6dfcf", "#e6dfcf", hides=["hands"], item=True, price=20)
def _(g):
    def paint(q):
        base(q)
        for x in np.arange(.2, q.w, .5):
            q[0].rect(x, 0, .1, 12, 2.4)
        q[1].rect(0, 0, q.w, 3.6, BASE)
        for x in np.arange(.2, q.w, .45):
            q[1].rect(x, 0, .12, 3.4, 2.6)
    g.shell("arms", [(8.6, .5, .5, .5, .3), (9.4, .45, .45, .45, .3), (10.4, .65, .6, .65, .45), (12.2, .55, .55, .6, .4)], paint, r=.8)
    g.shell("arms", [(12.2, .55, .55, .6, .4), (12.35, .1, .1, .1, 0)], lambda q: q[0].fill(2.2), r=.9, rim=.6)


@garment("sleeves_loose", "hands", "#e9e4d8", "#33406e", "#33406e", item=True, price=30)
def _(g):
    """Sleeves by themselves, tied above the elbow."""
    arms(g, [(4.2, .3, .32, .32, .15), (5, .55, .55, .6, .2), (8, .95, .95, 1.4, .3), (10.6, 1.4, 1.4, 2.3, .5)], lambda q: (q[2].rect(0, .4, q.w, .9, BASE),), cuff=1, inside=True)


@garment("arm_guards", "hands", "#23252e", "#5b626e", "#b9c0ca", item=False)
def _(g):
    g.limbs("arms", lambda q: (q[0].rect(0, 5.6, q.w, 5.4, BASE), q[0].rect(0, 5.6, q.w, .16, LIT), [q[0].rect(0, y, q.w, .4, 2.8) for y in (6.4, 9.8)]))

    def plate(q):
        q["raw"].fill("#8d95a1")
        q["raw"].poly([(0, 0), (q.w, 0), (q.w, q.h * .2), (0, q.h * .4)], "#cdd3db")
        q["raw"].rect(q.w * .48, 0, .16, q.h, "#6b727e")
        q["raw"].rect(0, q.h - .16, q.w, .16, "#4c525e")
        for y in (.35, q.h - .4):
            for x in (.35, q.w - .35):
                q["raw"].ell(x, y, .13, .13, "#3a3f49")
    g.box("arms", (4.2, 8.2, 0), (.5, 4.4, 3.2), plate, bevel=.18, tone="#5b626e", turn=(0, 0, -1))


# ------------------------------------------------------------------ belts

@garment("belt_rope", "belt", "#6b3f8c", item=True, price=20)
def _(g):
    def coil(q):
        q[0].fill(BASE)
        for x in np.arange(-2, q.w + 2, .8):
            q[0].stroke([(x, 0), (x + .9, q.h)], .1, .1, 2.8, .14)
    g.shell("body", [(9.0, .55, .8, .8), (9.5, .75, 1.0, 1.0), (10.1, .55, .8, .8)], lambda q: (q[0].fill(BASE), [q[0].stroke([(x, 0), (x + 1.2, 12)], .15, .15, 2.8, .2) for x in np.arange(-1, q.w, .7)], q[0].rect(0, 0, q.w, 3, LIT)), r=.8)
    for s in (-1, 1):
        g.tube("body", [(s * .3, 9.6, -3.3), (s * 1.6, 11.6, -3.5), (s * 1.4, 14.2, -3.4)], .34, paint=coil, n=6, seg=10, rigid=11)
    g.box("body", (0, 9.6, -3.3), (1.1, 1.0, .7), None, bevel=.3)


garment("sash_wide", "belt", "#c9403a", "#c9403a", "#c9403a", item=True, price=20)(lambda g: sash(g, 0, (8.2, 10.0), .75, 1.6))


@garment("belt_pouches", "belt", "#4b3b28", "#6f5a3e", "#c3b27a", item=True, price=45)
def _(g):
    g.shell("body", [(9.2, .6, .8, .8), (10.1, .62, .82, .82)], lambda q: (q[0].fill(BASE), q[0].rect(0, 0, q.w, 3, LIT), q[0].rect(0, 10, q.w, 2, 3)), r=.7, rim=.15)

    def bag(q):
        q[1].fill(BASE)
        q[1].rect(0, 0, q.w, q.h * .45, LIT)
        q[1].rect(0, q.h * .45, q.w, .1, 3.3)
        if q.name in ("front", "back"):
            q[2].ell(q.w / 2, q.h * .44, .2, .2, BASE)
    for x, z in ((-2.6, -3.2), (2.7, -3.2), (-2.4, 3.2), (.4, 3.2)):
        g.box("body", (x, 10.3, z), (1.9, 2.1, 1.0), bag, bevel=.25, rigid=10)
    g.box("body", (0, 9.7, -3.0), (1.2, 1.1, .3), None, bevel=.1, tone="#b9c0ca")


@garment("bandolier", "belt", "#5e4630", "#3f2f20", "#b9c0ca")
def _(g):
    """A strap across the chest with loops for kunai."""
    def strap(q):
        q[0].fill(BASE)
        q[0].rect(0, 0, q.w, q.h * .25, LIT)
    for z, s in ((-2.7, 1), (2.7, -1)):
        rows = [[(3.6 - 7.4 * v + d * .55, .2 + 9.6 * v + d * .55, z * (1.0 if .1 < v < .9 else .9)) for d in ((-1, 1) if s > 0 else (1, -1))] for v in np.linspace(0, 1, 6)]
        g.sheet3("body", rows, lambda q: (q[0].fill(BASE), q[0].rect(0, 0, .2, q.h, LIT), q[0].rect(q.w - .2, 0, .2, q.h, 3)), (1.5, 11), thick=.2 * s)
    for v in (.25, .42, .59, .76):
        g.box("body", (3.6 - 7.4 * v, .2 + 9.6 * v, -3.0), (.6, 1.6, .5), lambda q: (q[1].fill(BASE), q["raw"].rect(0, 0, q.w, .35, "#b9c0ca")), turn=(0, 0, 38), bevel=.12)
