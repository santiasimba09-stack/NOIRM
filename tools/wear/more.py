"""More for the creator (0.69.0): school and city clothes, patterned haori, a fighter's gi, a captain's white coat, a traveller's straw hat,
loafers, high boots, four necklaces."""
import numpy as np

from basics import BASE, LIT, SHADE, bunch, chain_line, crease, drape, garment, side_shade
from clothes import arms, base, body, coat, collar, legs, mirror, pockets, robe, sash, tails


# ------------------------------------------------------------------ tops

def _gold(q, c="#d9b14a", x=4.05, step=2.3):
    if q.name == "front":
        q[0].rect(4.0, 0, .12, 12, 3.4)
        q[0].rect(4.12, 0, .1, 12, LIT)
        for y in np.arange(1.3, 12, step):
            q["raw"].ell(x - .45, y, .3, .3, "#4a3416")
            q["raw"].ell(x - .48, y - .05, .24, .24, c)
            q["raw"].ell(x - .55, y - .12, .08, .08, "#fff0c0")


def _cuffs(q):
    if q.name in ("left", "back"):
        for y in (10.2, 11.1):
            q["raw"].ell(q.w * (.8 if q.name == "left" else .2), y, .16, .16, "#d9b14a")


coat("jacket_uniform", "#20253a", "#151827", "#d9b14a", length=0, cut="easy", arm="easy", neck=(1.5, .5, 0, (3.4, 4.6)), gap=None,
     extra=lambda q: (_gold(q), q.name == "front" and (q[0].rect(5.1, 3.2, 1.8, .3, LIT), q[0].rect(5.1, 3.5, 1.8, .1, 3.3))), arm_extra=_cuffs, item=True, price=90)


@garment("shirt_sailor", "top", "#f1eee6", "#2b3a66", "#b8323a", sleeve=5.0, item=True, price=60)
def _(g):
    """A white shirt with a wide striped collar and a red scarf through it."""
    def b(q):
        q[1].rect(0, 11.1, q.w, .9, BASE)
        q["raw"].rect(0, 11.3, q.w, .12, "#e9e6df")
        if q.name == "front":
            for m in mirror(q):
                q[1].poly([(m(.5), 0), (m(2.7), 0), (m(3.95), 4.6), (m(3.4), 5.0), (m(.5), 2.6)], BASE)
                q["raw"].stroke([(m(.6), 2.2), (m(3.45), 4.5)], .05, .05, "#e9e6df", .12)
                q[1].stroke([(m(2.7), 0), (m(3.95), 4.6)], .08, .08, 3.2, .1)
        elif q.name == "back":
            q[1].rect(.3, 0, 7.4, 4.3, BASE)
            q[1].rect(.3, 4.2, 7.4, .14, 3.4)
            for o in (.45, .8):
                q["raw"].rect(.3 + o, 4.3 - o - .1, 7.4 - 2 * o, .12, "#e9e6df")
                for m in mirror(q):
                    q["raw"].rect(min(m(.3 + o), m(.42 + o)), 0, .12, 4.3 - o, "#e9e6df")
    body(g, "easy", b)
    arms(g, [(-.2, .12, .18, .18, 0), (.5, .5, .48, .48, .1), (4.2, .7, .7, .72, .3), (5.0, .5, .5, .52, .2)], cuff=1)
    g.box("body", (0, 4.5, -2.75), (.9, .8, .5), None, bevel=.2, ch=2, tone=.8, rigid=4)
    for s, l in ((-1, 3.2), (1, 2.8)):
        rows = [[(s * (.25 + 1.0 * v) + (u - .5) * (.5 + 1.3 * v), 4.7 + l * v, -2.75 - .45 * np.sin(2.4 * v)) for u in (0, 1)] for v in (0, .35, .7, 1)]
        g.sheet3("body", rows, lambda q: (q[2].fill(BASE), q[2].stroke([(.6, 0), (.7, q.h)], .06, .1, SHADE, .3), q[2].rect(0, q.h - .15, q.w, .15, 3.2)), (1.5, l), rigid=5, thick=.1)


@garment("jacket_leather", "top", "#26242a", "#1a181d", "#c7ccd4", sleeve=10.4, item=True, price=130)
def _(g):
    """A short black jacket: wide lapels, a slanted zip, buckles."""
    def b(q):
        c = q[0]
        c.rect(0, 10.6, q.w, 1.4, 1.5)
        c.rect(0, 10.5, q.w, .13, 3.5)
        if q.name == "front":
            for m in mirror(q):
                c.poly([(m(.9), 0), (m(2.7), 0), (m(3.3), 5.6), (m(1.4), 4.2), (m(1.7), 3.2), (m(.7), 2.3)], LIT)
                c.stroke([(m(.9), 0), (m(.7), 2.3), (m(1.7), 3.2), (m(1.4), 4.2), (m(3.3), 5.6)], .09, .09, 3.7, .12)
                c.stroke([(m(.9), 7.6), (m(2.3), 8.9)], .1, .1, 3.7, .18)
                q["raw"].stroke([(m(.95), 7.55), (m(2.35), 8.85)], .05, .05, "#c7ccd4", .1)
                q["raw"].ell(m(1.15), 2.6, .13, .13, "#c7ccd4")
            for y in np.arange(5.4, 11.8, .32):
                q["raw"].rect(5.1, y, .34, .16, "#aeb5bf")
        elif q.name == "back":
            c.stroke([(.3, 3.0), (4, 2.5), (7.7, 3.0)], .08, .08, 3.3, .12)
            c.stroke([(.3, 3.15), (4, 2.65), (7.7, 3.15)], .06, .06, LIT, .1)
        for k in (.2, .6):
            c.stroke([(q.w * k, 1), (q.w * (k + .08), 5), (q.w * k, 9.5)], .05, .16, .15, .2)
    body(g, "easy", b, opening=lambda t: (2.7, 5.3), close=False)

    def a(q):
        c = q[0]
        c.stroke([(q.w * .3, .6), (q.w * .36, 9)], .06, .14, .15, .2)
        for y in (5.0, 5.9):
            c.stroke([(0, y), (q.w / 2, y + .5), (q.w, y)], .1, .1, 3.4, .3)
        c.rect(0, 10.4, q.w, .12, 3.6)
        if q.name == "left":
            q["raw"].rect(1.5, 10.8, .9, .6, "#c7ccd4")
            q["raw"].rect(1.7, 10.95, .5, .3, "#2a2c35")
    arms(g, "easy", a)
    collar(g, 1.5, .55, open_=(1.6, 6.4), flare=.25)
    for s in (-1, 1):
        g.box("arms", (1.9, -.55, 0), (2.8, .3, 1.3), lambda q: (q[0].fill(1.4), q["raw"].ell(q.w * .8, q.h / 2, .14, .14, "#c7ccd4")), bevel=.1, rigid=0) if s > 0 else None


@garment("sweater_knit", "top", "#d9cdb4", "#b9a988", "#8a6a48", sleeve=10.4, item=True, price=55)
def _(g):
    """A thick knitted jumper with braids down the front."""
    def knit(q, lines):
        c = q[0]
        for y in np.arange(.3, 12, .5):
            for x in np.arange(.15, q.w, .5):
                c.stroke([(x, y), (x + .14, y + .2), (x + .28, y)], .03, .03, 2.1, .09)
        for x in lines:
            c.rect(x - .55, 0, 1.1, 12, .9)
            for i, y in enumerate(np.arange(-.3, 12, .85)):
                k = 1 if i % 2 else -1
                c.stroke([(x - .4 * k, y), (x, y + .5), (x + .4 * k, y + 1.0)], .2, .2, 3.1, .44)
                c.stroke([(x - .4 * k, y), (x, y + .5), (x + .4 * k, y + 1.0)], .16, .16, LIT, .3)
            for s in (-.62, .62):
                c.rect(x + s - .05, 0, .1, 12, 3.1)

    def rib(q, y):
        q[1].rect(0, y, q.w, 12 - y, BASE)
        for x in np.arange(.1, q.w, .42):
            q[1].rect(x, y, .14, 12 - y, 3)
    body(g, "big", lambda q: (knit(q, (2.2, 5.8) if q.name in ("front", "back") else ()), rib(q, 10.8)), close=False)
    arms(g, "puff", lambda q: (knit(q, (2.0,) if q.name == "left" else ()), rib(q, 10.9)))

    def neck(q):
        rib(q, 0)
        q[1].rect(0, 0, q.w, 1.5, LIT)
    g.shell("body", [(-1.2, .35, 1.9, 1.9), (-.3, .5, 2.0, 2.1), (.5, .4, .9, 1.0)], neck, r=1.3, rim=.35)


@garment("shirt_striped", "top", "#1f2028", "#8f2430", "#c7ccd4", sleeve=10.6, item=True, price=35)
def _(g):
    """A loose long shirt in two stripes, a hole or two in it."""
    def stripes(q):
        for y in np.arange(1.2, 12, 2.4):
            q[1].poly([(0, y), (q.w / 2, y + .12), (q.w, y), (q.w, y + 1.15), (q.w / 2, y + 1.27), (0, y + 1.15)], BASE)
            q[1].stroke([(0, y + 1.1), (q.w, y + 1.1)], .05, .05, SHADE, .12)

    def b(q):
        stripes(q)
        if q.name == "front":
            q["raw"].poly([(5.7, 9.3), (6.4, 9.0), (6.6, 9.8), (6.0, 10.1)], "#14151b")
            q["raw"].stroke([(1.2, 10.5), (1.9, 10.9)], .1, .1, "#14151b", .2)
    body(g, "loose", b)
    arms(g, [(-.2, .12, .18, .18, 0), (.4, .55, .5, .5, .05), (5, .75, .72, .8, .15), (10.4, .95, .95, 1.0, .25)], stripes)


@garment("shirt_tie", "top", "#f1eee6", "#1d1e25", "#f1eee6", sleeve=10.4, item=True, price=50)
def _(g):
    """A white shirt, sleeves buttoned, and a black tie pulled loose."""
    def b(q):
        if q.name == "front":
            q[0].rect(3.5, 0, .1, 12, 2.9)
            q[0].rect(4.5, 0, .1, 12, 2.9)
            for m in mirror(q):
                q[0].poly([(m(1.7), 0), (m(3.7), 0), (m(2.9), 2.0), (m(1.8), 1.3)], 0)
                q[0].stroke([(m(1.7), 0), (m(1.8), 1.3), (m(2.9), 2.0), (m(3.75), .1)], .07, .07, 3, .1)
            q[0].rect(5.0, 3.4, 1.8, 2.0, .6)
            q[0].rect(5.0, 3.4, 1.8, .1, 2.9)
    body(g, "easy", b)
    arms(g, "easy", lambda q: q[0].rect(0, 10.5, q.w, .1, 2.9), cuff=0)
    g.box("body", (.1, 1.2, -2.75), (.95, .85, .5), None, bevel=.2, ch=1, tone=.7, rigid=1)
    rows = [[(.1 + .25 * np.sin(v * 2) + (u - .5) * w, 1.5 + 7.0 * v, -2.72 - .32 * np.sin(v * 2.6)) for u in (0, .5, 1)] for v, w in ((0, .6), (.3, .95), (.65, 1.2), (.88, 1.45), (1, .1))]
    g.sheet3("body", rows, lambda q: (q[1].fill(BASE), [q[1].stroke([(0, y), (q.w, y + .9)], .07, .07, LIT, .1) for y in np.arange(-.5, q.h, 1.2)], q[1].rect(q.w * .7, 0, q.w * .3, q.h, SHADE)), (1.4, 7.0), rigid=3, thick=.14)


def checks(q, ch=1, s=1.0, x0=0, x1=None):
    """Squares of two colours, the old stage pattern."""
    w = q.w if x1 is None else x1
    for j in range(int(q.h / s) + 1):
        for i in range(int((w - x0) / s) + 1):
            if (i + j) % 2 == 0:
                a, b = x0 + i * s, min(w, x0 + i * s + s)
                if b > a:
                    q[ch].rect(a, j * s, b - a, s, BASE)
                    q[ch].rect(a, j * s + s - .12, b - a, .12, SHADE)


def scales(q, ch=1, s=1.5, x0=0, x1=None):
    """Triangles standing on each other, the old charm against bad luck."""
    w = q.w if x1 is None else x1
    for j in range(int(q.h / s) + 1):
        for i in range(-1, int((w - x0) / s) + 2):
            x = x0 + (i + (j % 2) * .5) * s
            p = [(max(x0, min(w, x)), (j + 1) * s), (max(x0, min(w, x + s / 2)), j * s), (max(x0, min(w, x + s)), (j + 1) * s)]
            q[ch].poly(p, BASE)
            q[ch].stroke([p[0], p[2]], .05, .05, SHADE, .1)


def patterned(gid, *colours, motif, half=False, **more):
    """A loose haori with a pattern all over; half: another pattern on the left half."""
    def build(g):
        def b(q):
            if half and q.name in ("front", "back"):
                left = (4, 8) if q.name == "front" else (0, 4)
                motif(q, 1, x0=0 if left[0] else 4, x1=4 if left[0] else 8)
                q[1].rect(left[0], 0, 4, 12, BASE)
                scales(q, 2, 1.5, *left)
            elif half and q.name == "left":
                q[1].fill(BASE)
                scales(q, 2, 1.5)
            else:
                motif(q, 1)
            if q.name == "front":
                for m in mirror(q):
                    q["raw"].poly([(m(1.4), 0), (m(2.4), 0), (m(2.9), 12), (m(2.3), 12)], "#1a1b22")
                    q["raw"].stroke([(m(1.4), 0), (m(2.3), 12)], .05, .05, "#3a3c48", .1)
        body(g, "loose", b, opening=lambda t: (2.5 + .5 * t, 5.5 - .5 * t), close=False)
        if half:
            arms(g, "square", lambda q: motif(q, 1), inside=True, bone="rarm")
            arms(g, "square", lambda q: (base(q, 1), drape(q[1], 2, 11, 2, 3, SHADE, .34), scales(q, 2, 1.5)), inside=True, bone="larm")
        else:
            arms(g, "square", lambda q: motif(q, 1), inside=True)

        def tail(q):
            if half:                                                 # their left side first, over the back to the right, then the front
                motif(q, 1, x0=7, x1=21)
                for a, e in ((0, 7), (21, q.w)):
                    q[1].rect(a, 0, e - a, q.h, BASE)
                    scales(q, 2, 1.5, a, e)
            else:
                motif(q, 1)
        tails(g, 6.2, .24, 3.2, paint=tail)
    garment(gid, "top", *colours, sleeve=9.6, item=True, **more)(build)


patterned("haori_check", "#2f8a72", "#1d2024", "#1d2024", motif=checks, price=120)
patterned("haori_halves", "#34305a", "#a8482c", "#e6d2a0", motif=lambda q, ch, x0=0, x1=None: None, half=True, price=140)


@garment("gi_fighter", "top", "#d9742a", "#2b4a8a", "#2b4a8a", item=True, price=60)
def _(g):
    """A bright fighting gi without sleeves over a dark blue shirt, a sash tied at the side."""
    def b(q):
        if q.name == "front":
            q[1].poly([(2.3, 0), (5.7, 0), (4.2, 4.6), (3.8, 4.6)], BASE)
            q[1].stroke([(2.9, .3), (4, 1.2), (5.1, .3)], .08, .08, 3, .12)
            for m in mirror(q):
                q[0].stroke([(m(2.2), 0), (m(4.0), 5.0), (m(4.4), 8.4)], .22, .22, LIT, .3)
                q[0].stroke([(m(2.45), 0), (m(4.15), 4.7)], .07, .07, 3.4, .1)
        elif q.name == "back":
            q["raw"].ell(4, 4.2, 1.9, 1.9, "#f1ece2")
            q["raw"].ell(4, 4.2, 1.72, 1.72, "#f7f4ec")
            q["raw"].stroke([(3.0, 3.4), (4.0, 2.9), (4.9, 3.6), (4.1, 4.5), (3.2, 5.3), (4.9, 5.4)], .2, .12, "#1d1e25", .26)
    body(g, "easy", b)
    g.limbs("arms", lambda q: (q[1].rect(0, 0, q.w, 3.1, BASE), q[1].rect(0, 2.95, q.w, .2, 3.1)))
    g.shell("arms", [(-.45, .45, .4, .4, 0), (.5, .6, .5, .5, .1), (1.2, .7, .6, .62, .15)], lambda q: (base(q), q[0].rect(0, 10.5, q.w, 1.5, LIT), q[0].rect(0, 10.3, q.w, .3, 3)), r=.9, rim=.3)
    sash(g, 2, (8.3, 9.8), .5, 1.6)


# ------------------------------------------------------------------ over the shoulders

def _captain(g):
    for s in (-1, 1):
        g.box("arms", (2.1, -.55, 0), (3.6, .4, 3.0), lambda q: (q["raw"].fill("#c9a03a"), q["raw"].rect(0, 0, q.w, q.h * .35, "#f1d98a"), q["raw"].rect(q.w * .3, 0, .12, q.h, "#7d5c1c")), bevel=.16, rigid=0) if s > 0 else None
    for k in range(7):
        z = -1.2 + .4 * k
        g.box("arms", (4.0, .25, z), (.25, 1.3, .28), None, bevel=.06, tone="#d9b14a", rigid=0)


def _diamonds(q, y, h, n):
    w = q.w / n
    q[1].rect(0, y, q.w, h, BASE)
    for i in range(n):
        x = (i + .5) * w
        q["raw"].poly([(x, y + .2), (x + w * .42, y + h / 2), (x, y + h - .2), (x - w * .42, y + h / 2)], "#f4f1ea")


coat("coat_captain", "#f1eee6", "#1d1e25", "#c9a03a", slot="cloak", length=13.4, arm="square", sleeve=9.6, open_=3.2, gap=lambda t: (2.2, 5.8), cut="big", lining=1.2, neck=(1.9, .8, 0, (2.0, 6.0), .9, None, .3),
     extra=lambda q: q.name == "back" and (q["raw"].stroke([(4, 2.2), (4, 8.8)], .28, .18, "#1d1e25", .5), q["raw"].stroke([(2.2, 4.0), (5.9, 3.7)], .2, .12, "#1d1e25", .36), q["raw"].stroke([(2.6, 6.4), (5.5, 6.2)], .16, .1, "#1d1e25", .3)),
     arm_extra=lambda q: _diamonds(q, 10.0, 2.0, 2), tail=lambda q: _diamonds(q, q.h - 2.2, 2.2, 16), also=_captain, item=True, price=260)


# ------------------------------------------------------------------ below the belt

def _skirt(gid, *colours, plaid=False, price=45):
    @garment(gid, "bottom", *colours, leg=2.5, item=True, price=price)
    def _(g):
        """A pleated skirt over short tights."""
        g.limbs("legs", lambda q: (q["raw"].rect(0, 0, q.w, 2.4, "#1d1e25"), q["raw"].rect(0, 2.3, q.w, .12, "#3a3c48")))
        g.on("body", lambda q: q["raw"].rect(0, 10.6, q.w, 1.4, "#1d1e25"))

        def out(q):
            c, w, h = q[0], q.w, q.h
            c.fill(BASE)
            if plaid:
                for y in (1.2, 3.4, 5.2):
                    q[1].rect(0, y, w, .7, BASE)
                    q[2].rect(0, y + .95, w, .16, BASE)
            n = 20
            for i in range(n):
                x = w * i / n
                if plaid and i % 2:
                    q[1].rect(x + .3, 0, .5, h, 1.8)
                    q[2].rect(x + 1.0, 0, .12, h, BASE)
                for k in (c,) + ((q[1],) if plaid else ()):
                    k.poly([(x, .8), (x + .5, .8), (x + .62, h), (x, h)], 3 if k is c else 3, soft=150)
                c.stroke([(x, .6), (x + .02, h)], .07, .1, 3.6, .12)
                c.stroke([(x + .75, .8), (x + .85, h)], .05, .05, LIT, .18)
            if not plaid:
                q[1].rect(0, h - 1.0, w, .22, BASE)
            c.rect(0, 0, w, .7, 1.4)
            c.rect(0, .7, w, .12, 3.4)
            c.rect(0, h - .14, w, .14, 3.3)
        g.cloth("skirt", (28, 6.4), out, lining=3, length=6.4, top=3.0, flare=.62, stiff=.35)


_skirt("skirt_pleated", "#2b3a66", "#e9e6df")
_skirt("skirt_plaid", "#8f2430", "#23242c", "#e8c13a", plaid=True, price=55)


@garment("pants_flames", "bottom", "#1d1e25", "#d8502a", "#f0b03a", leg=11, item=True, price=65)
def _(g):
    """Black trousers with fire climbing from the ankle."""
    def x(q):
        for ch, k, o in ((1, 1.0, 0), (2, .55, .2)):
            n = 3
            w = q.w / n
            for i in range(n):
                a, tall = i * w, (5.6 if i % 2 else 4.2) * k
                q[ch].poly([(a, 12), (a + w * .04, 12 - tall * .42), (a + w * .34, 12 - tall), (a + w * .46, 12 - tall * .55), (a + w * .74, 12 - tall * .8), (a + w * .86, 12 - tall * .36), (a + w, 12)], BASE)
    legs(g, "wide", x, seat=.35)


@garment("socks_knee", "legs", "#1d1e25", "#e9e6df", item=True, price=10)
def _(g):
    def paint(q):
        q[0].rect(0, 5.2, q.w, 6.8, BASE)
        q[0].rect(0, 5.2, q.w, .9, LIT)
        q[0].rect(0, 6.1, q.w, .12, 3.2)
        side = q[0]
        side.stroke([(0, 9.8), (q.w / 2, 10.2), (q.w, 9.8)], .05, .05, LIT, .12)
        for y in (6.5, 7.0):
            q[1].rect(0, y, q.w, .22, BASE)
    g.limbs("legs", paint)


@garment("loafers", "feet", "#3a241c", "#e9e6df", "#c9a03a", item=True, price=45)
def _(g):
    """Polished school shoes over white socks."""
    def sock(q):
        q[1].rect(0, 9.2, q.w, 2.8, BASE)
        q[1].rect(0, 9.2, q.w, .5, LIT)
        q[1].rect(0, 9.7, q.w, .1, 3)
    g.limbs("legs", sock)
    g.shell("legs", [(10.5, .22, .1, .3, .04), (11.3, .34, .5, .42, .04)], lambda q: (base(q), q[0].rect(0, 0, q.w, 2.5, LIT)), r=.8, rim=.2, rigid=11.3)

    def shoe(q):
        c = q[0]
        c.fill(BASE)
        if q.name == "top":
            c.rect(0, 0, q.w, q.h, .7)
            c.rect(q.w * .12, q.h * .42, q.w * .76, .8, 2.6)
            q[2].rect(q.w * .38, q.h * .45, q.w * .24, .35, BASE)
            c.ell(q.w * .35, q.h * .8, .7, .35, 0)
        else:
            c.rect(0, 0, q.w, q.h * .3, LIT)
            c.rect(0, q.h * .72, q.w, q.h, SHADE)
    g.box("legs", (2.2, 11.05, -.6), (4.25, 1.15, 5.6), shoe, bevel=.42, rigid=11.3)
    g.box("legs", (2.22, 11.78, -.55), (4.35, .44, 5.8), lambda q: q[0].fill(3.6), bevel=.08, rigid=11.3)


@garment("boots_high", "feet", "#1d1e25", "#3a3c48", "#c7ccd4", item=True, price=70)
def _(g):
    """Long narrow boots to under the knee, a turned-down top, two buckles."""
    def shaft(q):
        c = q[0]
        base(q)
        crease(c, [(0, 7.4), (q.w * .5, 8.2), (q.w, 7.3)], SHADE, .3)
        crease(c, [(0, 9.2), (q.w * .5, 9.8), (q.w, 9.0)], SHADE, .3)
        c.stroke([(q.w * .3, .6), (q.w * .34, 8)], .06, .12, .1, .2)
        for y in (3.4, 9.9):
            q[1].rect(0, y, q.w, .75, BASE)
            if q.name == "left":
                q["raw"].rect(1.3, y - .1, 1.1, .95, "#c7ccd4")
                q["raw"].rect(1.6, y + .15, .5, .45, "#23242c")
    g.shell("legs", [(4.2, .42, .45, .5, .04), (8.6, .36, .4, .44, .04), (10.4, .36, .44, .44, .04), (11.5, .44, .6, .46, .04)], shaft, r=.8, rim=.2)
    g.shell("legs", [(4.0, .62, .66, .7, .04), (5.3, .72, .76, .8, .04)], lambda q: (q[1].fill(BASE), q[1].rect(0, 0, q.w, 2.4, LIT), q[1].rect(0, 11, q.w, 1, 3)), r=.85, rim=.25)
    g.box("legs", (2.2, 10.98, -.6), (4.2, 1.3, 5.6), lambda q: (q[0].fill(BASE), q[0].rect(0, 0, q.w, q.h * .35, LIT), q.name == "top" and q[0].ell(q.w * .36, q.h * .8, .8, .4, 0)), bevel=.45, rigid=11.3)
    g.box("legs", (2.22, 11.76, -.55), (4.35, .48, 5.9), lambda q: q[0].fill(3.6), bevel=.08, rigid=11.3)


# ------------------------------------------------------------------ on the head, over the face

@garment("hat_sun", "armor_head", "#dcb968", "#b3262b", hides=["crown"], item=True, price=40)
def _(g):
    """A flat straw hat with a wide brim and a red band."""
    def weave(q):
        q[0].fill(BASE)
        for y in np.arange(0, q.h + .1, .42):
            q[0].rect(0, y, q.w, .1, 2.6)
            for x in np.arange((y * 7) % .9, q.w, .9):
                q[0].rect(x, y + .1, .42, .28, LIT)

    def bowl(q):
        weave(q)
        side_shade(q[0])
        q[1].rect(0, 5.0, q.w, 2.2, BASE)
        q[1].rect(0, 5.0, q.w, .35, LIT)
        q[1].rect(0, 6.9, q.w, .3, 3)
    g.shell("head", [(-10.7, -2.2, -2.2, -2.2), (-10.5, -1.0, -1.0, -1.0), (-9.6, .15, .15, .15), (-7.4, .6, .6, .6), (-6.5, .75, .75, .75)], bowl, r=2.2, cap=.7)
    n = 28
    rows = []
    for k, r in enumerate((5.0, 6.4, 7.8, 8.7)):
        rows.append([(r * np.cos(a) * 1.0, -6.75 + (.0, .1, .32, .72)[k] + .28 * np.sin(2 * a + .6) * (k / 3), r * np.sin(a)) for a in np.linspace(0, -2 * np.pi, n + 1)])

    def brim(q):
        weave(q)
        q[0].rect(0, 0, q.w, .6, 3)
        q[0].rect(0, q.h - .25, q.w, .25, 3)
    g.sheet3("head", rows, brim, (40, 3.8), rigid=0)
    g.sheet3("head", [[(x, y + .22, z) for x, y, z in r] for r in rows][::-1], lambda q: q[0].fill(3.0), (20, 2), rigid=0)
    edge = rows[-1]
    g.sheet3("head", [edge, [(x, y + .22, z) for x, y, z in edge]], lambda q: q[0].fill(1.6), (20, .5), rigid=0)


# ------------------------------------------------------------------ round the neck

@garment("necklace_bell", "neck", "#b3262b", "#d9b14a", item=True, price=30)
def _(g):
    """A red collar with a round bell on it."""
    g.shell("head", [(-.5, -.66, -.6, -.6), (.3, -.55, -.5, -.5)], lambda q: (q[0].fill(BASE), q[0].rect(0, 0, q.w, 2.5, LIT)), r=1.0, rim=0)
    g.box("body", (0, .95, -2.75), (1.35, 1.3, 1.1), lambda q: (q[1].fill(BASE), q[1].rect(0, 0, q.w, q.h * .3, LIT), q[1].rect(0, q.h * .46, q.w, .14, 3.2),
                                                                q.name == "front" and (q["raw"].rect(q.w / 2 - .08, q.h * .58, .16, q.h * .4, "#2a1c10"), q["raw"].ell(q.w / 2, q.h * .64, .17, .17, "#2a1c10"))), bevel=.42)


@garment("necklace_cross", "neck", "#c7ccd4", item=True, price=60)
def _(g):
    """A silver cross on a long chain."""
    g.tube("body", chain_line(2.6, .1, 4.2, -2.75), .1, tone=1.0, n=5, seg=20)
    g.box("body", (0, 5.5, -2.98), (.5, 2.5, .3), None, bevel=.1, tone=.6)
    g.box("body", (0, 5.05, -3.0), (1.6, .5, .3), None, bevel=.1, tone=.4)


@garment("necklace_medal", "neck", "#d9b14a", "#7a1f2a", item=True, price=90)
def _(g):
    """A heavy gold disc with a red stone."""
    g.tube("body", chain_line(2.8, .1, 3.4, -2.75), .14, tone=.8, n=5, seg=20)
    g.box("body", (0, 4.7, -2.98), (2.1, 2.1, .3), lambda q: (q[0].fill(BASE), q.name == "front" and (q[0].ring(q.w / 2, q.h / 2, .8, .12, 3), q[0].poly([(0, 0), (q.w, 0), (0, q.h)], LIT, soft=120),
                                                              q[1].ell(q.w / 2, q.h / 2, .5, .5, BASE), q[1].ell(q.w / 2 - .14, q.h / 2 - .16, .14, .14, 0))), bevel=.6)


@garment("necklace_collar", "neck", "#23242c", "#c7ccd4", item=True, price=35)
def _(g):
    """A wide leather collar with studs."""
    def strap(q):
        q[0].fill(BASE)
        q[0].rect(0, 0, q.w, 1.6, LIT)
        q[0].rect(0, 7, q.w, 1, 3.4)
    g.shell("head", [(-.95, -.62, -.56, -.56), (.45, -.45, -.4, -.4)], strap, r=1.0, rim=.1)
    for a in np.linspace(-1.25, 1.25, 6):
        x, z = 3.35 * np.sin(a), -3.35 * np.cos(a)
        x, z = max(-3.5, min(3.5, x * 1.25)), max(-3.62, min(3.6, z * 1.2))
        g.tube("head", [(x, -.25, z), (x * 1.13, -.25, z * 1.13 - .28)], .3, ch=1, tone=.5, n=5, seg=3, taper=lambda t: 1 - .85 * t, rigid=0)
