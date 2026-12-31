"""Garments that only the special pieces wear (data/noirm/wear/special.json): the dark cloak, the crow mantle, the great comma beads, the chakra gloves."""
import numpy as np

from basics import BASE, LIT, SHADE, garment
from clothes import _hole, cloak, coat, crease


def _dark_front(q):
    if q.name == "front":
        q[0].rect(4, 0, .16, 12, 3.7)
        for y in (1.2, 4.2):
            q["raw"].poly([(2.7, y), (5.5, y - .1), (5.5, y + .34), (2.7, y + .44)], "#15151c")
            q["raw"].ell(4.1, y + .16, .34, .34, "#8d95a1")
            q["raw"].ell(4.04, y + .1, .2, .2, "#dfe3ea")
    for x in (1.2, 6.6):
        crease(q[0], [(x, 0), (x + .4, 5), (x - .2, 12)], SHADE, .4)


def _dark_tail(q):
    rng = np.random.default_rng(41)
    for p in (q[0], q[1], q[2], q["raw"]):
        p.cuts = getattr(p, "cuts", [])
    x = 0
    while x < q.w:
        a, d = rng.uniform(.7, 1.6), rng.uniform(.6, 2.9)
        _hole(q, [(x, q.h + .1), (x + a * .5, q.h - d), (x + a, q.h + .1)])
        x += a + rng.uniform(.3, 1.0)
    for _ in range(4):
        x, y = rng.uniform(2, q.w - 2), rng.uniform(q.h * .45, q.h - 4)
        _hole(q, [(x, y), (x + .5, y + .5), (x + .3, y + 1.8), (x - .15, y + .9)])
    for x in np.linspace(1, q.w - 1, 9):                                                  # long heavy folds
        q[0].stroke([(x, 0), (x + .2, q.h * .5), (x - .1, q.h)], .15, .7, 3.0, .5)


coat("coat_dark", "#17171e", "#5a1218", "#8d95a1", slot="cloak", length=15.2, arm="bell", sleeve=10.4, open_=1.2, neck=(4.3, 1.05, 0, (2.5, 5.5), .9, None, .3), gap=None, lining=1.2, cut="big",
     extra=_dark_front, tail=_dark_tail, item=False)


def _feathers(q):
    rng = np.random.default_rng(7)
    y = q.h - 1.2
    while y > -1:                                                                            # rows from the hem up, each over the last
        for x in np.arange(-.6 + (int(y * 2) % 2) * .6, q.w + .6, 1.15):
            x0, l = x + rng.uniform(-.12, .12), rng.uniform(2.6, 3.4)
            tone = rng.choice([BASE, BASE, LIT, SHADE])
            q[0].poly([(x0 - .62, y), (x0 + .62, y), (x0 + .5, y + l * .7), (x0, y + l), (x0 - .5, y + l * .7)], tone)
            q[0].stroke([(x0 - .62, y + .2), (x0 - .5, y + l * .7), (x0, y + l), (x0 + .5, y + l * .7)], .07, .07, 3.8, .1)
            q[1].stroke([(x0, y + .2), (x0 + .04, y + l * .85)], .09, .04, LIT, .12)
            for k in (.3, .55):
                q[0].stroke([(x0, y + l * k), (x0 + .45, y + l * (k + .16))], .04, .03, 3.2, .08)
        y -= 1.9


cloak("cape_feather", "#1a1b24", "#3d4a78", "#8d95a1", motif=_feathers, torn=.6, seed=21, length=18.5, width=12.5, wrap=1.9, flare=.34, clasp="#8d95a1", item=False)


@garment("necklace_comma", "neck", "#c22b34", "#2f8f6a", "#23242c")
def _(g):
    """Six comma beads as big as a thumb on a black cord."""
    for i in range(23):
        a = np.pi * i / 22
        x, y = 3.3 * np.cos(a), .1 + 4.6 * np.sin(a) ** .8
        g.box("body", (x, y, -2.72 - .1 * np.sin(a)), (.5, .5, .4), None, bevel=.18, ch=2, tone=1.1)
    for k, a in enumerate(np.linspace(np.pi * .16, np.pi * .84, 6)):
        x, y = 3.3 * np.cos(a), .1 + 4.6 * np.sin(a) ** .8
        s = 1 if x < 0 else -1
        g.tube("body", [(x, y + .1, -2.95), (x + s * .35, y + .8, -3.05), (x + s * .15, y + 1.45, -3.0), (x - s * .35, y + 1.75, -2.9)], .48, ch=0 if k % 2 == 0 else 1, tone=.6, n=6, seg=9,
               taper=lambda t: 1 - .85 * t ** 1.6)


@garment("gloves_chakra", "hands", "#23242c", "#4fb6e8", "#9aa1ab")
def _(g):
    """Long dark gloves with a plate on the back of the hand and seals that lead chakra down to it."""
    def paint(q):
        c = q[0]
        c.rect(0, 6.2, q.w, 5.9, BASE)
        c.rect(0, 6.2, q.w, .22, LIT)
        c.rect(0, 11.9, q.w, .2, 3.6)
        q[2].rect(0, 7.0, q.w, .55, BASE)
        q[2].rect(0, 7.0, q.w, .12, LIT)
        crease(c, [(.4, 8.6), (q.w / 2, 9.0), (q.w - .4, 8.5)], SHADE, .2)
        q[1].stroke([(q.w / 2, 7.6), (q.w / 2, 11.4)], .16, .16, LIT, .2)
        for y in (8.4, 9.4):
            q[1].stroke([(q.w / 2 - 1.1, y - .5), (q.w / 2, y), (q.w / 2 + 1.1, y - .5)], .1, .1, BASE, .15)
    g.limbs("arms", paint)

    def plate(q):
        q["raw"].fill("#6d7581")
        q["raw"].poly([(0, 0), (q.w, 0), (q.w, q.h * .3), (0, q.h * .7)], "#b9c0ca")
        q["raw"].rect(0, q.h - .16, q.w, .16, "#3a3f49")
        q[1].ring(q.w / 2, q.h / 2, .55, .14, LIT)
        q[1].ell(q.w / 2, q.h / 2, .22, .22, LIT)
    g.box("arms", (4.2, 10.0, 0), (.44, 2.0, 2.8), plate, bevel=.14, tone="#4c525e")
