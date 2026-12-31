"""What people train in (docs/WAVE_TRAINING.md, 0.66.0): torn sleeveless gi, wide trousers tied at the shin, sweatband, towel, wristbands."""
import numpy as np

from basics import BASE, LIT, SEAM, bunch, drape, garment, side_shade  # noqa: F401
from clothes import _strips, body, crossed, legs, sash
from wear_kit import SHADE

from gen_look import crease


def _worn(q):
    """Years of sweat and mending on it."""
    if q.name == "back":
        q[0].poly([(2.0, 2.2), (6.1, 1.9), (5.4, 6.8), (4.1, 8.2), (2.7, 6.6)], SHADE, soft=90)       # wet down the back
        q[1].poly([(1.0, 9.4), (2.6, 9.2), (2.7, 10.9), (1.1, 11.0)], .8, soft=150)                   # a patch
        for y in (9.5, 10.1, 10.7):
            q[0].stroke([(.8, y), (1.15, y + .1)], .06, .06, 3.4, .1)
    elif q.name == "front":
        q[0].stroke([(5.6, 7.6), (6.6, 8.5)], .05, .05, 3.4, .12)
        for i in range(4):
            q[0].stroke([(5.6 + i * .27, 7.95 + i * .2), (5.9 + i * .27, 7.6 + i * .2)], .04, .04, LIT, .1)


def _frays(g):
    """Where the sleeves were torn off: threads and a ragged edge."""
    def edge(q):
        q[0].fill(BASE)
        r = np.random.default_rng(7 + ord(q.name[0]))
        x = 0.0
        while x < q.w:
            q[0].rect(x, 12 - r.uniform(1.5, 6), r.uniform(.12, .4), 12, SEAM)
            x += r.uniform(.3, .8)
        q[0].rect(0, 0, q.w, 1.4, LIT)
    g.shell("arms", [(-.45, .5, .4, .4, 0), (.6, .75, .55, .55, .1), (1.9, .85, .7, .75, .15)], edge, r=.9, rim=.4, wave=lambda t, i: .05 * np.sin(i * 2.3) * t)


@garment("gi_torn", "top", "#d9d2c2", "#efe9dc", "#1f2027", item=True, price=40)
def _(g):
    """An old white gi with the sleeves torn off, a black belt round it."""
    body(g, "easy", lambda q: (crossed(q, 1, 0, 8.6), _worn(q)))
    _frays(g)
    sash(g, 2, (8.3, 9.7), .5, 1.4)


@garment("pants_training", "bottom", "#23242c", "#e6dfcf", "#e6dfcf", leg=11.2, item=True, price=40)
def _(g):
    """Wide trousers, gathered under the knee and tied down with bandages."""
    def x(q):
        c = q[0]
        drape(c, 1.0, 8.0, 2, 5, SHADE, .3)
        if q.name in ("front", "back"):
            bunch(c, 6.6, 8.6, 3, 3)
            crease(c, [(q.g(.6), 4.6), (q.g(2.2), 5.3), (q.g(3.5), 4.7)], 2.8, .2)
    legs(g, [(-.2, .5, .5, .55, .1), (3, .85, .85, .9, .2), (6.6, 1.0, 1.0, 1.05, .25), (8.3, .75, .75, .8, .2), (8.9, .25, .25, .25, .1)], x, seat=.45)
    g.limbs("legs", lambda q: _strips(q, 8.6, 11.6, c=1, seed=9))


@garment("sweatband", "forehead", "#b3262b", "#f1ece2", item=True, price=10)
def _(g):
    """A thick towel band round the brow."""
    def paint(q):
        q[0].fill(BASE)
        for x in np.arange(.1, q.w, .32):
            q[0].rect(x, 0, .1, 8, 2.3)
        q[0].rect(0, 0, q.w, 1.6, LIT)
        q[0].rect(0, 6.8, q.w, 1.2, SHADE)
        q[1].rect(0, 3.0, q.w, 1.9, BASE)
    g.shell("head", [(-7.15, .3, .3, .3), (-6.9, .62, .62, .62), (-5.75, .62, .62, .62), (-5.5, .3, .3, .3)], paint, r=1.0, rim=.25)


@garment("wristbands", "hands", "#b3262b", "#f1ece2", item=True, price=10)
def _(g):
    def paint(q):
        q[0].fill(BASE)
        for x in np.arange(.1, q.w, .32):
            q[0].rect(x, 0, .1, 12, 2.3)
        q[0].rect(0, 0, q.w, 2, LIT)
        q[0].rect(0, 10.4, q.w, 1.6, SHADE)
        q[1].rect(0, 4.4, q.w, 2.6, BASE)
    g.shell("arms", [(8.3, .2, .2, .2, .15), (8.5, .5, .5, .5, .35), (10.2, .5, .5, .5, .35), (10.4, .2, .2, .2, .15)], paint, r=.7, rim=.2)


@garment("towel", "neck", "#efe9dc", "#5f8fb5", item=True, price=15)
def _(g):
    """A towel round the neck, both ends down the chest."""
    def roll(q):
        q[0].fill(BASE)
        r = np.random.default_rng(3 + ord(q.name[0]))
        for x, y in zip(r.uniform(0, q.w, 60), r.uniform(0, 12, 60)):
            q[0].rect(x, y, .12, .35, 2.4)
        crease(q[0], [(0, 5), (q.w * .5, 8), (q.w, 5)], SHADE, .9)
        q[0].rect(0, 0, q.w, 1.8, LIT)
    g.shell("body", [(-1.2, .1, 1.5, 1.8), (-.7, .8, 2.0, 2.2), (.4, .9, 2.0, 2.2), (1.0, .4, 1.3, 1.4)], roll, r=1.5, opening=lambda t: (3.0, 5.0), rim=.35)

    def end(q):
        q[0].fill(BASE)
        r = np.random.default_rng(11)
        for x, y in zip(r.uniform(0, q.w, 70), r.uniform(0, q.h, 70)):
            q[0].rect(x, y, .1, .3, 2.4)
        q[0].stroke([(q.w * .3, 0), (q.w * .36, q.h * .7)], .05, .05, SHADE, .3)
        for y, h in ((q.h - 1.7, .5), (q.h - 1.0, .2)):
            q[1].rect(0, y, q.w, h, BASE)
        q[0].rect(0, q.h - .16, q.w, .16, 3.1)
    for s, l in ((-1, 7.4), (1, 6.2)):
        rows = [[(s * 2.5 + (u - .5) * 2.4 * (1 if s > 0 else 1), .1 + l * v, -2.95 - .25 * np.sin(np.pi * v) - (.25 if v < .2 else 0)) for u in (0, .5, 1)] for v in (0, .15, .5, 1)]
        g.sheet3("body", rows, end, (2.4, l), rigid=3, thick=.22)
