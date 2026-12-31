"""Headbands (worn in five places), masks, hats, hoods, glasses and jewellery."""
import numpy as np

from basics import BASE, LIT, SHADE, crease, drape, garment, plate_head, side_shade, swirl
from clothes import INKY, _hole, base, mirror

# ------------------------------------------------------------------ headbands

MARK = "#23262e"


def _leaf(r, x, y):
    r.stroke([(x - .12, y + .02), (x + .12, y - .16), (x + .3, y + .08), (x + .02, y + .34), (x - .4, y + .1), (x - .22, y - .4), (x + .35, y - .5), (x + .72, y - .1), (x + .5, y + .52)], .07, .05, MARK, .15)
    r.poly([(x + .55, y + .30), (x + .32, y + .62), (x + .78, y + .66)], MARK)
    r.stroke([(x - .32, y + .3), (x - .8, y + .56)], .12, .03, MARK, .14)


def _sand(r, x, y):
    r.poly([(x - .5, y - .6), (x + .5, y - .6), (x + .12, y), (x + .5, y + .6), (x - .5, y + .6), (x - .12, y)], MARK)


def _mist(r, x, y):
    for dx, dy in ((-.75, -.3), (.35, -.3), (-.35, .3), (.75, .3)):
        r.stroke([(x + dx - .42, y + dy + .1), (x + dx - .14, y + dy - .12), (x + dx + .14, y + dy + .12), (x + dx + .42, y + dy - .1)], .07, .07, MARK, .15)


def _cloud(r, x, y):
    for dx, dy, k in ((-.45, -.15, 1), (.5, .2, .85)):
        for ax, ay, rr in ((-.25, .08, .24), (.05, -.1, .3), (.32, .08, .22)):
            r.ell(x + dx + ax * k, y + dy + ay * k, rr * k, rr * k * .85, MARK)


def _stone(r, x, y):
    r.poly([(x - .75, y + .5), (x - .5, y - .25), (x - .05, y - .1), (x + .1, y + .5)], MARK)
    r.poly([(x - .02, y + .5), (x + .1, y - .5), (x + .55, y - .55), (x + .85, y + .5)], MARK)


def _rain(r, x, y):
    for i in range(4):
        r.rect(x - .62 + .36 * i, y - .55, .15, 1.1, MARK)


def _sound(r, x, y):
    r.ell(x - .18, y + .32, .28, .22, MARK)
    r.stroke([(x + .05, y + .3), (x + .05, y - .58)], .13, .13, MARK, .14)
    r.stroke([(x + .05, y - .56), (x + .45, y - .3), (x + .38, y + .02)], .16, .05, MARK, .16)


def _whirl(r, x, y):
    swirl(r, x, y, .62, MARK, .15, 2.4)


def _fall(r, x, y):
    for i in range(3):
        r.stroke([(x - .5 + .34 * i, y - .55), (x - .42 + .34 * i, y), (x - .5 + .34 * i, y + .55)], .12, .12, MARK, .15)
    r.rect(x + .5, y - .55, .14, 1.1, MARK)


def _grass(r, x, y):
    for dx, l in ((-.4, .7), (-.1, 1.1), (.22, .95), (.5, .6)):
        r.stroke([(x + dx * .7, y + .55), (x + dx, y + .55 - l)], .18, .03, MARK, .14)


def _snow(r, x, y):
    for k in range(3):
        a = k * np.pi / 3 + .26
        r.stroke([(x - .6 * np.cos(a), y - .6 * np.sin(a)), (x + .6 * np.cos(a), y + .6 * np.sin(a))], .12, .12, MARK, .14)


def _sage(r, x, y):
    """The toads' mark: a drop with two horns."""
    r.ring(x, y + .1, .42, .16, MARK)
    r.stroke([(x - .3, y - .25), (x - .55, y - .62)], .14, .04, MARK, .14)
    r.stroke([(x + .3, y - .25), (x + .55, y - .62)], .14, .04, MARK, .14)
    r.rect(x - .07, y - .1, .14, .4, MARK)


def _none(r, x, y):
    pass


SYMBOLS = {"leaf": _leaf, "sand": _sand, "mist": _mist, "cloud": _cloud, "stone": _stone, "rain": _rain, "sound": _sound, "whirl": _whirl, "fall": _fall, "grass": _grass,
           "snow": _snow, "sage": _sage, "plain": _none}


def plate(symbol, slash=False):
    def paint(q):
        plate_head(q)
        if q.name in ("front",):
            symbol(q["raw"], q.w / 2, q.h / 2)
            if slash:
                q["raw"].stroke([(.25, q.h * .62), (q.w / 2, q.h * .5), (q.w - .2, q.h * .3)], .05, .05, "#14161c", .2)
                q["raw"].stroke([(.3, q.h * .62 + .13), (q.w / 2, q.h * .5 + .13), (q.w - .3, q.h * .3 + .12)], .03, .03, "#f0f3f6", .08)
    return paint


def band(q):
    c = q[0]
    c.fill(BASE)
    c.rect(0, 0, q.w, 1.6, LIT)
    c.rect(0, 10.2, q.w, 1.8, 3.0)
    c.stroke([(0, 4.4), (q.w / 2, 5.6), (q.w, 4.2)], .1, .1, SHADE, .9)


def tails(g, bone, at, out, long=(4.6, 3.9), rigid=0):
    """The two loose ends of the knot."""
    x0, y0, z0 = at
    for s, l in zip((1, -1), long):
        rows = [[(x0 + s * (.4 + .9 * v) + (u - .5) * (.9 + .3 * v), y0 + l * v, z0 + out * (.1 + .7 * np.sin(v * 2.0))) for u in (1, 0)] for v in (0, .3, .65, 1)]
        g.sheet3(bone, rows, lambda q: (q[0].fill(BASE), q[0].stroke([(.4, 0), (.5, q.h)], .1, .1, SHADE, .3), q[0].rect(0, q.h - .15, q.w, .15, 3)), (1.2, l), rigid=rigid, thick=.12)


def knot(g, bone, at, size=(1.2, 1.2, .7), rigid="auto"):
    g.box(bone, at, size, lambda q: (q[0].fill(BASE), q[0].rect(0, 0, q.w, .3, LIT)), bevel=.3, rigid=rigid)


def headband(symbol, slash=False):
    name = "band_" + symbol + ("_cut" if slash else "")
    paint = plate(SYMBOLS[symbol], slash)
    big = dict(paint=paint, bevel=.12, tone="#6b727e")
    colours = ("#2f3f74", "#2f3f74", "#a7aeb9")

    @garment(name, "forehead", *colours, hides=["squash"], **(dict(item=True, price=40) if symbol in ("rain", "sound", "whirl", "fall", "grass", "snow", "plain") else {}))
    def _(g):
        g.shell("head", [(-6.75, .38, .38, .38), (-5.05, .42, .42, .42)], band, r=.5, rim=.2)
        g.box("head", (0, -5.9, -4.55), (4.9, 1.65, .38), **big)
        knot(g, "head", (0, -5.8, 4.65), rigid=0)
        tails(g, "head", (0, -5.6, 4.7), 1)

    @garment(name + "_tilt", "forehead", *colours, hides=["squash"])
    def _(g):
        """Pulled down over one eye."""
        # a slanted ring: higher on their right, down over the left eye
        def slope(x, z):
            return -5.6 + .32 * x + (.35 if z < 0 else -.1)
        pts = [(4.42 * np.sign(np.cos(a)) * abs(np.cos(a)) ** .35, 4.42 * np.sign(np.sin(a)) * abs(np.sin(a)) ** .35) for a in np.linspace(0, 2 * np.pi, 25)]
        rows = [[(x, slope(x, z) + dy, z) for x, z in pts] for dy in (-.85, 0, .85)]
        g.sheet3("head", rows, lambda q: band(q) if q.h > 9 else (q[0].fill(BASE), q[0].rect(0, 0, q.w, .3, LIT), q[0].rect(0, q.h - .25, q.w, .25, 3)), (34, 1.7), rigid=0)
        g.sheet3("head", [r[::-1] for r in rows], lambda q: q[0].fill(2.8), (4, 1), rigid=0)
        g.box("head", (.75, -5.0, -4.6), (4.6, 1.65, .38), turn=(0, 0, 17.5), **big)
        knot(g, "head", (-.6, -5.7, 4.65), rigid=0)
        tails(g, "head", (-.6, -5.5, 4.7), 1)

    @garment(name + "_neck", "forehead", *colours)
    def _(g):
        g.shell("body", [(-.95, .1, 1.7, 1.9), (-.2, .4, 1.9, 2.1), (.75, .3, 1.35, 1.3)], band, r=1.4, rim=.25)
        g.box("body", (0, .35, -3.95), (4.2, 1.5, .38), turn=(-14, 0, 0), **big)
        knot(g, "body", (0, .1, 4.1), rigid=0)
        tails(g, "body", (0, .3, 4.0), .6, (4.2, 3.5), rigid=0)

    @garment(name + "_arm", "forehead", *colours)
    def _(g):
        g.shell("larm", [(2.0, .45, .48, .48, .2), (3.7, .5, .52, .52, .2)], band, r=.6, rim=.2)
        rows = [[(4.62, y, z) for z in (-1.9, 1.9)] for y in (2.05, 3.65)]
        del rows
        g.box("larm", (4.72, 2.85, 0), (.38, 1.55, 3.7), lambda q: _side(q, paint), bevel=.12, tone="#6b727e")
        tails(g, "larm", (2.2, 3.0, 2.5), .7, (3.0, 2.4), rigid=3)

    @garment(name + "_waist", "forehead", *colours)
    def _(g):
        g.shell("body", [(9.2, .62, .85, .85), (10.7, .64, .88, .88)], band, r=.7, rim=.2)
        g.box("body", (-1.6, 9.95, -3.05), (4.4, 1.5, .38), **big)
        tails(g, "body", (3.2, 10.2, -3.0), -.6, (4.4, 3.6), rigid=11)


def _side(q, paint):
    if q.name == "left":
        q.name = "front"
        paint(q)
        q.name = "left"
    else:
        paint(q)


for _s in SYMBOLS:
    headband(_s)
headband("leaf", True)
headband("mist", True)
headband("cloud", True)
headband("stone", True)
headband("sand", True)


@garment("head_wrap", "forehead", "#3a3d4a", "#3a3d4a", "#a7aeb9", hides=["crown"])
def _(g):
    """A cloth tied over the whole head with the plate in front."""
    def paint(q):
        base(q)
        crease(q[0], [(q.w * .1, 1), (q.w * .5, 5), (q.w * .8, 7)], SHADE, .4)
        crease(q[0], [(q.w * .9, 1), (q.w * .55, 3)], SHADE, .3)
        q[0].rect(0, 7.4, q.w, .6, 3)
    g.shell("head", [(-8.6, -.6, -.6, -.6), (-8.35, .15, .15, .15), (-7.4, .45, .45, .45), (-5.0, .5, .5, .5)], paint, r=1.1, cap=.4)
    g.box("head", (0, -5.9, -4.65), (4.9, 1.65, .38), plate(_leaf), bevel=.12, tone="#6b727e")
    knot(g, "head", (0, -5.4, 4.75), rigid=0)
    tails(g, "head", (0, -5.2, 4.8), 1, (5.4, 4.6))


# ------------------------------------------------------------------ masks

FACE_W, FACE_H = 11.0, 9.0


def face_grid(grow=.35, chin=.3, top=-8.0, low=.35, wrap=1.0, snout=0.0):
    """A plate over the face that follows its front and bends round the cheeks."""
    rows = []
    for v in np.linspace(0, 1, 8):
        y = top + (low - top) * v
        row = []
        for u in np.linspace(-1, 1, 11):
            a = abs(u)
            x = np.sign(u) * min(4.0 + grow, a * 5.4)
            z = -4.0 - grow - .35 * (1 - a * a)
            if a > .75:
                z += (a - .75) / .25 * 1.9 * wrap
            if v > .7:                                           # the chin narrows
                k = (v - .7) / .3
                x *= 1 - chin * k * a
            z -= snout * np.exp(-((u * 2.6) ** 2 + ((v - .66) * 4.2) ** 2))
            row.append((x, y, z))
        rows.append(row)
    return rows


def aside(g, quads):
    """The same mask pushed round to the side of the head."""
    a = np.radians(-72)
    t = np.radians(-14)
    for bone, rigid, pts, uv in quads:
        out = []
        for x, y, z in pts:
            y2, z2 = (y + 4) * np.cos(t) - z * np.sin(t) - 4 - 1.6, (y + 4) * np.sin(t) + z * np.cos(t)
            out.append((x * np.cos(a) + z2 * np.sin(a), y2, -x * np.sin(a) + z2 * np.cos(a)))
        g.quads.append((bone, rigid, out, uv))


def mask(gid, *colours, extra=None, tie=True, aside_too=True, grid=None, porcelain=True, item=False, price=60):
    def add(paint):
        def build(g):
            def whole(q):
                c = q[0]
                c.fill(.35 if porcelain else BASE)
                # light from the upper left; the far cheek and the chin in shadow
                c.poly([(q.w * .78, 0), (q.w, 0), (q.w, q.h), (q.w * .62, q.h), (q.w * .74, q.h * .62), (q.w * .7, q.h * .3)], SHADE if not porcelain else 1.55)
                c.poly([(0, 0), (q.w * .16, 0), (q.w * .13, q.h * .5), (q.w * .2, q.h), (0, q.h)], 1.2)
                if porcelain:
                    c.poly([(q.w * .24, q.h * .1), (q.w * .5, q.h * .05), (q.w * .46, q.h * .14), (q.w * .26, q.h * .24)], 0)
                paint(q)
            rows = grid() if grid else face_grid()
            g.sheet3("head", rows, whole, (FACE_W, FACE_H), rigid=0)
            inner = [[(x * .97, y, z + .3) for x, y, z in r][::-1] for r in rows]
            g.sheet3("head", inner, lambda q: q[0].fill(3.2), (3, 3), rigid=0)
            rim = [rows[0][k] for k in range(11)] + [r[-1] for r in rows[1:]] + rows[-1][::-1][1:] + [r[0] for r in rows[::-1][1:]]
            back = [inner[0][::-1][k] for k in range(11)] + [r[0] for r in inner[1:]] + inner[-1][1:] + [r[-1] for r in inner[::-1][1:]]
            for i in range(len(rim) - 1):
                g.face("head", [back[i], back[i + 1], rim[i + 1], rim[i]], g.solid(1.8), 0)
            if extra:
                extra(g)
        mine = {"hides": ["face"]}
        if item:
            mine.update(item=True, price=price)

        def worn(g):
            build(g)
            if tie:
                g.shell("head", [(-5.2, .18, .18, .18), (-4.5, .18, .18, .18)], lambda q: q["raw"].fill("#23252e"), sides=("right", "left", "back"), r=.4, rim=0)
        garment(gid, "face", *colours, **mine)(worn)
        if aside_too:
            def side(g):
                build(g)
                quads, g.quads = g.quads, []
                aside(g, quads)
                g.shell("head", [(-7.0, .18, .18, .18), (-6.4, .18, .18, .18)], lambda q: q["raw"].fill("#23252e"), r=.4, rim=0)
            garment(gid + "_aside", "face", *colours)(side)
        return paint
    return add


def two(q):
    """The paint is the same on both cheeks: x counted from the nose."""
    c = q.w / 2
    return (lambda x: c - x), (lambda x: c + x)


def slits(q, y=3.7, x0=.9, x1=2.9, tilt=.35, tall=.42, c="#15161b"):
    for m in two(q):
        q["raw"].poly([(m(x0), y + .1), (m((x0 + x1) / 2), y - tall * .7 - tilt * .3), (m(x1), y - tilt), (m((x0 + x1) / 2), y + tall * .8)], c)


def ears(g, x=3.0, h=2.0, lean=14, ch=0, inner=None):
    for s in (-1, 1):
        pts = [(s * (x - 1.2), -7.6, -4.3), (s * (x + 1.25), -7.2, -3.9), (s * (x + .5), -7.6 - h, -4.0)]
        if s > 0:
            pts = [pts[1], pts[0], pts[2]]
        a, b, c = [np.array(p) for p in pts]
        at = g.patch(2.4, h, lambda q: (q[ch].fill(.5), (q[inner] if inner is not None else q[ch]).poly([(q.w * .3, q.h * .9), (q.w * .72, q.h * .9), (q.w * .5, q.h * .3)], 2)))
        u, v, w, hh = at
        z = np.array((0, 0, .9))
        # front, back and the two edges
        g.quad("head", [c, c, a, b] if s > 0 else [c, c, b, a], [(u + w / 2, v), (u + w / 2, v), (u + w, v + hh), (u, v + hh)][:4], 0)
        dark = g.solid(2.0, ch)
        for p, r in ((a, c), (c, b)):
            g.face("head", [p, r, r + z * .3, p + z], dark, 0)
            g.face("head", [p + z, r + z * .3, r, p], dark, 0)
        g.face("head", [a + z, b + z, c + z * .3, c + z * .3], dark, 0)


RED = "#b8232c"


def whiskers(q, c=RED, y=5.6):
    for m in two(q):
        for i in range(3):
            q["raw"].stroke([(m(2.2), y + .55 * i), (m(4.3), y - .25 + .75 * i)], .2, .04, c, .2)


@mask("mask_leaf", "#efece4")
def _(q):
    r = q["raw"]
    slits(q)
    for m in two(q):
        r.poly([(m(1.2), 1.2), (m(2.0), .9), (m(2.2), 2.7), (m(1.5), 2.9)], RED)
        r.poly([(m(3.2), 5.0), (m(4.4), 4.4), (m(4.2), 5.4), (m(3.3), 5.9)], RED)
    r.stroke([(4.4, 7.0), (5.5, 7.3), (6.6, 7.0)], .05, .05, INKY, .16)


@mask("mask_cat", "#efece4", extra=lambda g: ears(g))
def _(q):
    slits(q, tall=.55)
    whiskers(q, "#6b3f8c")
    r = q["raw"]
    r.poly([(5.1, 5.1), (5.9, 5.1), (5.5, 5.6)], INKY)
    r.stroke([(4.5, 6.4), (5.0, 6.5), (5.5, 6.1), (6.0, 6.5), (6.5, 6.4)], .05, .05, INKY, .14)
    r.stroke([(5.5, .4), (5.5, 2.2)], .5, .05, "#6b3f8c", .4)


@mask("mask_fox", "#efece4", extra=lambda g: ears(g, h=2.6, inner=2), grid=lambda: face_grid(snout=1.1))
def _(q):
    slits(q, tilt=.7, tall=.36)
    r = q["raw"]
    for m in two(q):
        r.stroke([(m(.7), 4.0), (m(1.8), 3.0), (m(3.4), 2.4)], .1, .02, RED, .26)
        r.poly([(m(3.0), 5.0), (m(4.6), 4.2), (m(4.0), 5.8), (m(3.1), 6.3)], RED)
    r.poly([(5.0, .4), (6.0, .4), (5.5, 2.6)], RED)
    r.poly([(5.0, 5.2), (6.0, 5.2), (5.5, 5.8)], INKY)
    r.stroke([(4.3, 6.9), (5.5, 6.5), (6.7, 6.9)], .05, .05, INKY, .14)


@mask("mask_dog", "#efece4", extra=lambda g: ears(g, 3.3, 1.5), grid=lambda: face_grid(snout=.9))
def _(q):
    slits(q, tilt=.1)
    r = q["raw"]
    for m in two(q):
        r.poly([(m(2.0), 1.3), (m(3.0), 1.0), (m(2.9), 2.5), (m(2.3), 2.6)], "#2f5f9a")
        r.stroke([(m(1.2), 5.6), (m(1.7), 6.8), (m(1.2), 7.8)], .08, .08, "#2f5f9a", .3)
    r.ell(5.5, 5.4, .55, .4, INKY)
    r.stroke([(5.5, 5.7), (5.5, 6.6)], .12, .12, INKY, .12)


@mask("mask_bird", "#efece4", grid=lambda: face_grid(snout=1.6))
def _(q):
    slits(q, 3.5, tall=.36)
    r = q["raw"]
    r.poly([(4.7, 4.6), (6.3, 4.6), (5.5, 7.4)], "#d99a2c")
    r.poly([(5.5, 4.6), (6.3, 4.6), (5.5, 7.4)], "#a8701c")
    for m in two(q):
        for i in range(3):
            r.stroke([(m(.6 + .9 * i), .5), (m(.9 + 1.0 * i), 2.0 - .2 * i)], .3, .05, "#2c7a62", .32)


@mask("mask_wolf", "#e6e6ea", extra=lambda g: ears(g, 3.1, 2.4), grid=lambda: face_grid(snout=1.3))
def _(q):
    slits(q, tilt=.6)
    r = q["raw"]
    for m in two(q):
        r.poly([(m(.4), .3), (m(3.8), .3), (m(2.6), 2.4), (m(1.6), 1.6)], "#5b6f8c")
        r.poly([(m(3.4), 5.0), (m(4.9), 4.0), (m(4.4), 6.0), (m(3.2), 6.8)], "#5b6f8c")
    r.poly([(4.9, 5.2), (6.1, 5.2), (5.5, 5.9)], INKY)
    r.stroke([(3.9, 7.2), (4.7, 6.8), (5.5, 7.2), (6.3, 6.8), (7.1, 7.2)], .05, .05, INKY, .16)


@mask("mask_hawk", "#efece4", grid=lambda: face_grid(snout=1.4))
def _(q):
    slits(q, 3.6, tilt=.6, tall=.34)
    r = q["raw"]
    for m in two(q):
        r.poly([(m(.4), 2.9), (m(3.8), 1.4), (m(4.6), 2.2), (m(3.6), 2.8), (m(1.4), 3.2)], RED)
    r.poly([(4.8, 4.4), (6.2, 4.4), (5.9, 6.0), (5.5, 7.0), (5.1, 6.0)], "#d9a63a")


@mask("mask_boar", "#eae4d6", grid=lambda: face_grid(snout=1.5),
      extra=lambda g: [g.tube("head", [(s * 1.7, -1.7, -5.2), (s * 2.5, -2.1, -6.0), (s * 2.6, -3.3, -6.2)], .32, tone=.2, n=6, seg=8, taper=lambda t: 1 - .85 * t, rigid=0) for s in (-1, 1)])
def _(q):
    slits(q, 3.5, tilt=.2, tall=.34)
    r = q["raw"]
    r.ell(5.5, 6.0, 1.3, .95, "#8a5a3c")
    for m in two(q):
        r.ell(m(.5), 6.0, .28, .4, INKY)
        r.stroke([(m(.8), 2.4), (m(2.0), 2.0), (m(3.4), 2.6)], .1, .1, "#8a5a3c", .5)


@mask("mask_crane", "#f1efe8", grid=lambda: face_grid(snout=1.0))
def _(q):
    slits(q, 3.7, tilt=.15, tall=.3)
    r = q["raw"]
    r.ell(5.5, .9, 1.3, 1.1, RED)
    r.poly([(5.0, 4.8), (6.0, 4.8), (5.5, 7.9)], "#3a3d4a")
    for m in two(q):
        r.stroke([(m(2.9), 3.6), (m(3.9), 4.2), (m(4.4), 5.6)], .1, .04, INKY, .24)


@mask("mask_hunter", "#efece4")
def _(q):
    """The Mist's hunters: a red whirl on the brow, a wave along the jaw."""
    slits(q, 3.9, tall=.3, tilt=.1)
    r = q["raw"]
    for i in range(3):
        r.stroke([(4.4 + .1 * i, 1.0 + .5 * i), (5.5, .7 + .55 * i), (6.6 - .1 * i, 1.0 + .5 * i)], .05, .05, RED, .2)
    r.poly([(2.2, 6.6), (4.0, 7.4), (5.5, 6.7), (7.0, 7.4), (8.8, 6.6), (8.2, 9), (2.8, 9)], RED)
    r.stroke([(2.2, 6.6), (4.0, 7.4), (5.5, 6.7), (7.0, 7.4), (8.8, 6.6)], .1, .1, "#7a1019", .14)


@mask("mask_spiral", "#e07a2a", "#7a3a10", item=True, price=220)
def _(q):
    """One hole, everything turning round it."""
    x, y = 3.55, 3.7
    t = np.linspace(.12, 1, 60)
    for k in range(3):
        a = t * 2.1 * 2 * np.pi + k * 2.09
        pts = np.stack([x + t * 8.6 * np.cos(a), y + t * 8.0 * np.sin(a)], 1)
        q[0].stroke(pts[::5], .06, .3, 2.9, .22)
        pts = np.stack([x + t * 8.6 * np.cos(a + .16), y + t * 8.0 * np.sin(a + .16)], 1)
        q[0].stroke(pts[::5], .04, .2, .1, .16)
    q["raw"].ell(x, y, .95, .85, "#5a2a0c")
    q["raw"].ell(x + .05, y + .05, .72, .64, "#0c0c10")


@mask("mask_rings", "#dcd6e4", item=True, price=260)
def _(q):
    """Pale, with rings spreading from between the eyes and three commas."""
    r = q["raw"]
    for i, k in enumerate((1.3, 2.4, 3.5, 4.6, 5.7)):
        r.ring(5.5, 3.6, k, .16, "#4a3f63")
    for a in (-np.pi / 2, np.pi / 6, np.pi * 5 / 6):
        px, py = 5.5 + 2.4 * np.cos(a), 3.6 + 2.4 * np.sin(a)
        r.ell(px, py, .34, .34, "#1c1826")
        r.stroke([(px, py), (px + .5 * np.cos(a + 1.9), py + .5 * np.sin(a + 1.9))], .4, .04, "#1c1826", .26)
    slits(q, 3.7, .5, 2.5, .1, .5)


@mask("mask_oni", "#a5241f", porcelain=False, grid=lambda: face_grid(snout=.7),
      extra=lambda g: [g.tube("head", [(s * 2.3, -7.4, -4.4), (s * 2.9, -9.0, -5.0), (s * 2.5, -10.6, -5.0)], .55, tone="#e6dcc0", n=6, seg=10, taper=lambda t: 1 - .9 * t, rigid=0) for s in (-1, 1)])
def _(q):
    r = q["raw"]
    for m in two(q):
        q[0].stroke([(m(.4), 3.0), (m(1.8), 2.1), (m(3.7), 1.7)], .2, .1, 3.6, .55)
        r.poly([(m(.8), 4.0), (m(1.9), 3.2), (m(3.1), 3.2), (m(2.2), 4.3)], "#e9c84a")
        r.ell(m(1.9), 3.7, .24, .32, INKY)
        r.poly([(m(1.4), 6.4), (m(2.0), 6.4), (m(1.7), 5.0)], "#f1ead8")
        r.poly([(m(.7), 7.4), (m(1.2), 7.4), (m(.95), 8.2)], "#f1ead8")
    r.poly([(3.2, 6.4), (7.8, 6.4), (7.2, 7.5), (3.8, 7.5)], "#3a0c0c")
    for x in np.arange(3.9, 7.0, .55):
        r.poly([(x, 6.4), (x + .45, 6.4), (x + .22, 6.95)], "#f1ead8")
    for m in two(q):
        r.poly([(m(1.35), 6.6), (m(1.95), 6.6), (m(1.7), 4.9)], "#f1ead8")
    q[0].stroke([(5.5, 3.8), (5.2, 5.2), (5.8, 5.6)], .1, .1, 3.2, .3)


@mask("mask_tengu", "#a5241f", porcelain=False, item=True, price=160,
      extra=lambda g: g.tube("head", [(0, -3.2, -4.4), (0, -3.5, -6.8), (0, -3.9, -9.2)], .62, tone=.9, n=8, seg=10, taper=lambda t: 1 - .35 * t, rigid=0))
def _(q):
    r = q["raw"]
    for m in two(q):
        r.stroke([(m(.6), 2.9), (m(2.0), 1.9), (m(4.0), 2.4)], .3, .1, "#efe9dc", .6)
        r.poly([(m(1.0), 3.9), (m(2.0), 3.3), (m(3.1), 3.7), (m(2.0), 4.2)], "#e9c84a")
        r.ell(m(2.0), 3.8, .22, .26, INKY)
    r.stroke([(3.4, 6.9), (5.5, 7.5), (7.6, 6.9)], .1, .1, "#3a0c0c", .4)
    r.stroke([(3.6, 6.2), (5.5, 6.3), (7.4, 6.2)], .1, .1, "#efe9dc", .5)


@mask("mask_crow", "#23242c", "#6b727e", porcelain=False, grid=lambda: face_grid(snout=2.4), item=True, price=140)
def _(q):
    r = q["raw"]
    for m in two(q):
        q[1].ring(m(1.9), 3.6, .85, .3, BASE)
        r.ell(m(1.9), 3.6, .62, .62, "#b8232c")
        r.ell(m(2.05), 3.45, .2, .2, "#f7b0a0")
        for i in range(4):
            q[0].stroke([(m(2.6 + .4 * i), .6), (m(3.0 + .5 * i), 3.0)], .12, .02, 3.2, .14)
    q[1].poly([(4.4, 4.2), (6.6, 4.2), (5.5, 8.4)], 1.4)
    q[1].stroke([(5.5, 4.2), (5.5, 8.2)], .08, .04, 3, .1)


@mask("mask_skull", "#e6dfcf", grid=lambda: face_grid(chin=.42), item=True, price=140)
def _(q):
    r = q["raw"]
    for m in two(q):
        r.ell(m(1.9), 3.7, 1.0, .95, "#1c1a1c")
        q[0].stroke([(m(3.3), 5.2), (m(2.6), 6.2)], .1, .1, 2.8, .4)
    r.poly([(5.5, 4.5), (5.05, 5.7), (5.95, 5.7)], "#1c1a1c")
    for x in np.arange(3.7, 7.3, .5):
        q[0].rect(x, 6.5, .12, 1.6, 3.4)
    q[0].rect(3.5, 7.2, 4.0, .16, 3.6)
    q[0].stroke([(6.6, .4), (6.2, 1.4), (6.8, 2.3)], .08, .02, 3.6, .14)


@mask("mask_puppet", "#c9a06a", porcelain=False, item=True, price=120)
def _(q):
    """Carved wood with a jaw that opens."""
    r = q["raw"]
    for i in range(5):
        q[0].stroke([(0, 1 + 1.8 * i), (5.5, 1.3 + 1.8 * i), (11, .9 + 1.8 * i)], .04, .04, SHADE, .1)
    slits(q, 3.7, .8, 2.8, .0, .55)
    for m in two(q):
        q[0].rect(min(m(1.5), m(1.68)), 6.2, .18, 3, 3.8)
    r.rect(4.0, 6.2, 3.0, .22, "#2a1a10")
    r.stroke([(4.4, 1.2), (5.5, .6), (6.6, 1.2)], .1, .1, "#7a2a2c", .3)


def low_mask(gid, *colours, paint, rows, item=True, price=25, hides=("face",), **more):
    def build(g):
        g.shell("head", rows, paint, r=.6, **more)
    garment(gid, "face", *colours, hides=list(hides), item=item, price=price)(build)


def cloth_face(q):
    base(q)
    c = q[0]
    c.rect(0, 0, q.w, .5, LIT)
    c.rect(0, .5, q.w, .14, 3)
    if q.name == "front":
        c.poly([(3.4, 0), (4.6, 0), (4.9, 2.2), (3.1, 2.2)], LIT)
        c.stroke([(3.1, 2.2), (4, 2.7), (4.9, 2.2)], .1, .1, 3, .2)
        crease(c, [(1.0, 2.0), (2.4, 4.0), (2.0, 7)], SHADE, .4)
        crease(c, [(7.0, 2.0), (5.6, 4.0), (6.0, 7)], SHADE, .4)
    else:
        crease(c, [(q.f(.4) if q.x.flat else 1, 2), (q.w / 2, 4), (q.w * .7, 7)], SHADE, .5)


low_mask("mask_cloth", "#2b3350", paint=cloth_face, rows=[(-3.3, .16, .2, .16), (-1.6, .24, .32, .2), (.6, .3, .36, .3)], item=False)
low_mask("scarf_face", "#8f2430", paint=cloth_face, rows=[(-3.1, .3, .42, .3), (-1.4, .6, .85, .5), (.9, .75, 1.1, .9)], price=25)


@garment("bandage_face", "face", "#e6dfcf", hides=["face"], item=True, price=15)
def _(g):
    import gen_look as gl
    g.shell("head", [(-3.4, .14, .18, .14), (.3, .2, .24, .2)], lambda q: (gl.bandage(q[0], 0, 8, 3, 1.5, .5)), r=.5, rim=.12)


@garment("mask_steel", "face", "#8d95a1", "#23252e", hides=["face"])
def _(g):
    """A half mask of steel with a jaw of teeth."""
    def paint(q):
        r = q["raw"]
        r.fill("#6b727e")
        r.poly([(0, 0), (q.w, 0), (q.w, 1.4), (0, 2.6)], "#b9c0ca")
        r.rect(0, 0, q.w, .3, "#e2e6eb")
        if q.name == "front":
            for x in np.arange(1.2, 6.9, .8):
                r.poly([(x, 4.6), (x + .7, 4.6), (x + .35, 6.2)], "#e2e6eb")
            r.rect(1.0, 4.3, 6.0, .3, "#23252e")
            for m in mirror(q):
                r.ell(m(1.2), 2.6, .28, .28, "#3a3f49")
        else:
            r.rect(0, 5.4, q.w, .3, "#3a3f49")
    g.shell("head", [(-3.2, .2, .26, .0), (-1.7, .3, .55, .0), (.35, .2, .4, .0)], paint, sides=("right", "front", "left"), r=.7)
    g.shell("head", [(-2.6, .16, .16, .16), (-1.9, .16, .16, .16)], lambda q: q[1].fill(BASE), sides=("back",), r=.3, rim=0)


@garment("mask_gas", "face", "#4a4438", "#2a2c35", "#8d95a1", hides=["face"], item=True, price=200)
def _(g):
    """A breathing mask with two canisters."""
    g.shell("head", [(-3.8, .2, .3, .1), (-2.0, .35, .9, .1), (.3, .25, .6, .1)], lambda q: (base(q), q[1].rect(0, 0, q.w, .8, BASE)), r=.8)
    for s in (-1, 1):
        g.box("head", (s * 1.9, -1.2, -5.5), (1.7, 1.7, 1.5), lambda q: (q["raw"].fill("#6b727e"), q["raw"].rect(0, 0, q.w, .3, "#b9c0ca"), q.name == "front" and [q["raw"].rect(.3, y, q.w - .6, .16, "#23252e") for y in (.5, .85, 1.2)]), turn=(0, s * -24, 0), bevel=.35, rigid=0)
    g.box("head", (0, -1.9, -5.1), (1.4, 1.2, .8), None, bevel=.3, ch=1, rigid=0)


@garment("mask_veil", "face", "#ece8f2", "#c9a03a", "#c9a03a", hides=["face"], item=True, price=60)
def _(g):
    rows = [[(x, -3.6 + 5.2 * v, -4.45 - .5 * v - .25 * np.sin(v * 3)) for x in np.linspace(-4.3, 4.3, 5) * (1 - .05 * v)] for v in (0, .35, .7, 1)]
    g.sheet3("head", rows, lambda q: (q[0].fill(.6), drape(q[0], .4, 5, 5, 3, SHADE, .3), q[1].rect(0, 0, q.w, .4, BASE), [q[1].ell(x, q.h - .3, .2, .2, BASE) for x in np.arange(.5, q.w, .9)]), (8.6, 5.2), rigid=0, thick=.1)


@garment("glasses_dark", "face", "#23252e", hides=[])
def _(g):
    def lens(q):
        r = q["raw"]
        r.fill("#15161b")
        if q.name == "front":
            r.poly([(.3, .25), (1.3, .25), (.6, q.h - .3), (.2, q.h * .6)], "#4a5468")
    for s in (-1, 1):
        g.box("head", (s * 2.0, -3.9, -4.45), (2.9, 1.8, .45), lens, bevel=.35, rigid=0)
    g.box("head", (0, -4.3, -4.45), (1.4, .4, .3), None, bevel=.05, ch=0, rigid=0)
    g.shell("head", [(-4.6, .2, .2, .2), (-4.1, .2, .2, .2)], lambda q: q[0].fill(BASE), sides=("right", "left"), r=.3, rim=0)


@garment("goggles", "forehead", "#5e4630", "#c9a03a", "#3f7f9a", hides=["squash"], item=True, price=60)
def _(g):
    """Goggles pushed up on the forehead."""
    def lens(q):
        if q.name == "front":
            q[1].fill(BASE)
            q[2].ell(q.w / 2, q.h / 2, q.w * .36, q.h * .36, BASE)
            q[2].poly([(q.w * .3, q.h * .3), (q.w * .5, q.h * .22), (q.w * .32, q.h * .6)], 0)
        else:
            q[1].fill(1.6)
    g.shell("head", [(-7.0, .36, .36, .36), (-5.8, .38, .38, .38)], lambda q: (q[0].fill(BASE), q[0].rect(0, 0, q.w, 2, LIT)), r=.5, rim=.2)
    for s in (-1, 1):
        g.box("head", (s * 2.0, -6.4, -4.85), (3.0, 2.3, 1.0), lens, bevel=.55, rigid=0)
    g.box("head", (0, -6.4, -4.7), (1.2, .6, .5), None, bevel=.1, ch=1, rigid=0)


@garment("eyepatch", "face", "#23252e", hides=[])
def _(g):
    g.box("head", (2.0, -3.8, -4.2), (2.7, 2.3, .4), lambda q: (q[0].fill(BASE), q[0].rect(0, 0, q.w, .4, LIT)), bevel=.4, rigid=0)
    line = [(2.0, -4.6, -4.2), (0, -6.2, -4.25), (-3.6, -7.2, -4.15), (-4.2, -7.4, -2), (-4.2, -6.4, 3.6), (0, -4.9, 4.2), (4.0, -4.0, 4.1), (4.2, -3.6, 0), (4.1, -3.7, -4.0), (2.6, -3.8, -4.3)]
    g.tube("head", line, .16, tone=1.2, n=5, seg=40, rigid=0)


@garment("blindfold", "face", "#e6dfcf", hides=[])
def _(g):
    import gen_look as gl
    g.shell("head", [(-5.0, .24, .26, .24), (-2.9, .24, .26, .24)], lambda q: gl.bandage(q[0], 0, 8, 2, 3.4, .5), r=.5, rim=.15)
    knot(g, "head", (0, -3.9, 4.5), rigid=0)
    tails(g, "head", (0, -3.7, 4.5), 1)


# ------------------------------------------------------------------ hats and hoods

def cone(g, radius, brim, tip, paint, ch=0, n=20, cap=1.2, under=2.4):
    """A wide round hat: the straw from the tip to the brim, its underside."""
    at = g.patch(20, 6, paint, "straw")
    u, v, w, h = at
    dark = g.solid(under, ch)
    rings = [(0, tip), (cap, tip + .25), (radius * .55, (tip + brim) / 2 + .1), (radius, brim)]
    for i in range(n):
        a, b = 2 * np.pi * i / n, 2 * np.pi * (i + 1) / n
        for k, ((r0, y0), (r1, y1)) in enumerate(zip(rings, rings[1:])):
            p = lambda t, r, y: (r * np.sin(t), y, -r * np.cos(t))
            g.quad("head", [p(b, r0, y0), p(a, r0, y0), p(a, r1, y1), p(b, r1, y1)][::-1][::-1],
                   [(u + w * (i + 1) / n - .02, v + h * r0 / radius), (u + w * i / n + .02, v + h * r0 / radius), (u + w * i / n + .02, v + h * r1 / radius - .05), (u + w * (i + 1) / n - .02, v + h * r1 / radius - .05)], 0)
            if k:
                g.face("head", [p(a, r0, y0 + .3), p(b, r0, y0 + .3), p(b, r1, y1 + .25), p(a, r1, y1 + .25)], dark, 0)
        g.face("head", [p(b, radius, brim), p(a, radius, brim), p(a, radius, brim + .28), p(b, radius, brim + .28)], g.solid(1.8, ch), 0)


def straw(q):
    c = q[0]
    c.fill(BASE)
    for y in np.arange(.2, q.h, .55):
        c.rect(0, y, q.w, .1, 2.7)
        c.rect(0, y + .1, q.w, .16, LIT)
    r = np.random.default_rng(3)
    for _ in range(130):
        x, y = r.uniform(0, q.w), r.uniform(0, q.h)
        c.stroke([(x, y), (x + .05, y + .5)], .05, .02, r.choice([SHADE, 2.6, LIT]), .07)


@garment("hat_straw", "armor_head", "#d2b26c", "#8f2430", hides=["crown"], item=False)
def _(g):
    cone(g, 7.6, -6.6, -10.4, straw)
    g.shell("head", [(-7.6, .3, .3, .3), (-6.9, .35, .35, .35)], lambda q: q[1].fill(BASE), r=.8, rim=0)


@garment("hat_kasa", "armor_head", "#c9ab68", "#e9e4d8", "#e9e4d8", hides=["crown"])
def _(g):
    cone(g, 9.0, -5.8, -10.2, straw, n=24)
    rng = np.random.default_rng(4)
    for i in range(15):                                             # paper strips from the brim, the face stays free
        a = np.radians(38 + i * (360 - 76) / 14)
        x, z = 8.6 * np.sin(a), -8.6 * np.cos(a)
        tx, tz = np.cos(a) * .55, np.sin(a) * .55
        l = rng.uniform(4.6, 6.4)
        rows = [[(x + s * tx * (1 - .1 * v), -5.6 + l * v, z + s * tz) for s in (-1, 1)] for v in (0, .5, 1)]
        g.sheet3("head", rows, lambda q: (q[1].fill(LIT), q[1].rect(0, 0, .14, q.h, SHADE)), (1, 4), rigid=0)
    g.box("head", (0, -10.3, 0), (1.0, .8, 1.0), None, bevel=.3, ch=1, rigid=0)


@garment("hat_ruler", "armor_head", "#ece7da", "#b3262b", "#c9a03a", hides=["crown"])
def _(g):
    """A ruler's wide hat: a coloured panel in front, a veil behind."""
    def top(q):
        q[0].fill(.5)
        for x in np.arange(0, q.w, 1.0):
            q[0].rect(x, 0, .08, q.h, SHADE)
        for x0 in (0, q.w):
            q[1].poly([(x0 - 1.7, q.h), (x0 - .4, 0), (x0 + .4, 0), (x0 + 1.7, q.h)], BASE)
            q[2].stroke([(x0 - 1.7, q.h), (x0 - .4, 0)], .1, .1, BASE, .12)
            q[2].stroke([(x0 + 1.7, q.h), (x0 + .4, 0)], .1, .1, BASE, .12)
        q[2].rect(0, q.h - .3, q.w, .3, BASE)
    cone(g, 7.8, -6.4, -10.6, top)
    g.box("head", (0, -10.7, 0), (.9, .7, .9), None, bevel=.25, ch=2, rigid=0)
    rows = [[(x, -6.6 + 7.4 * v, 4.75 + 1.0 * v * (1 - (x / 6) ** 2)) for x in np.linspace(5.0, -5.0, 6)] for v in (0, .3, .65, 1)]
    g.sheet3("head", rows, lambda q: (q[0].fill(BASE), drape(q[0], .2, 7, 5, 3, SHADE, .4), q[1].rect(0, q.h - .7, q.w, .7, BASE)), (10, 7.4), rigid=0, thick=.15)
    for s in (-1, 1):
        rows = [[(s * 4.75, -6.6 + 6.6 * v, z) for z in ((4.6, 2.2, -.6) if s < 0 else (-.6, 2.2, 4.6))] for v in (0, .5, 1)]
        g.sheet3("head", rows, lambda q: (q[0].fill(BASE), q[1].rect(0, q.h - .6, q.w, .6, BASE)), (5.2, 6.6), rigid=0, thick=.12)


@garment("helm_samurai", "armor_head", "#23242c", "#8f2430", "#d9b14a", hides=["crown"])
def _(g):
    """A lacquered helmet with golden horns and a laced neck guard."""
    def bowl(q):
        base(q)
        for x in np.arange(.3, q.w, .95):
            q[0].rect(x, 0, .1, 8, 3.4)
            q[0].rect(x + .1, 0, .12, 8, LIT)
        q[2].rect(0, 7.2, q.w, .8, BASE)
    g.shell("head", [(-10.0, -2.2, -2.2, -2.2), (-9.5, -.6, -.6, -.6), (-8.4, .5, .5, .5), (-6.4, .85, .85, .85)], bowl, r=2.0, cap=.6)
    g.box("head", (0, -6.3, -5.5), (8.6, .4, 2.0), lambda q: (q[0].fill(LIT), q[2].rect(0, 0, q.w, .12, BASE)), turn=(14, 0, 0), bevel=.15, rigid=0)
    for i in range(3):
        o = 1.0 + .55 * i
        g.shell("head", [(-6.3 + 1.45 * i, o, 0, o), (-4.7 + 1.45 * i, o + .35, 0, o + .35)], lambda q: lames_(q), sides=("right", "left", "back"), r=1.0, rim=.2)
    for s in (-1, 1):
        g.tube("head", [(s * .5, -7.4, -5.3), (s * 2.6, -9.0, -5.7), (s * 3.6, -12.2, -5.5)], .48, ch=2, tone=.7, n=6, seg=14, taper=lambda t: 1 - .85 * t, rigid=0)
    g.box("head", (0, -7.4, -5.35), (1.5, 1.5, .4), lambda q: (q[2].fill(BASE), q[1].ell(q.w / 2, q.h / 2, .45, .45, BASE)), bevel=.3, rigid=0)


def lames_(q):
    from basics import lames
    lames(q, 1, True)


def hood(gid, *colours, torn=False, slot="armor_head", mantle=True, extra=None, **more):
    def build(g):
        def paint(q):
            base(q)
            c = q[0]
            crease(c, [(q.w * .2, 1), (q.w * .45, 5), (q.w * .3, 8)], SHADE, .45)
            crease(c, [(q.w * .8, 2), (q.w * .62, 6)], SHADE, .35)
            if q.name == "front":
                c.rect(0, 0, q.w, .7, LIT)
            if extra:
                extra(q)
        g.shell("head", [(-10.4, -2.6, -2.8, -.4), (-9.8, -.8, -.6, 1.2), (-8.6, .7, .8, 1.5), (-6, .95, 1.1, 1.5), (-2.4, 1.0, 1.1, 1.4), (.6, .7, .9, 1.2)], paint, r=1.7, cap=.6,
                opening=lambda t: (4, 4) if t < .2 else (.55 + .3 * abs(t - .6), 7.45 - .3 * abs(t - .6)), rim=.7, inside=True)
        if mantle:
            def m(q):
                base(q)
                drape(q[0], 1, 11, 3, 7, SHADE, .45)
                if torn:
                    rng = np.random.default_rng(ord(q.name[0]))
                    for x in np.arange(0, q.w, .8):
                        d = rng.uniform(1, 5)
                        _hole(q, [(x, 12.1), (x + .35, 12 - d), (x + .7, 12.1)])
            g.shell("body", [(-.6, .3, 1.0, 1.4), (.3, .8, 1.0, 1.1), (3.0, .95, 1.1, 1.2)], m, r=1.1, rim=0 if torn else .25)
            g.shell("arms", [(-.6, .3, .5, .55, .3), (.2, .85, .8, .85, .3), (2.6, 1.1, 1.0, 1.1, .3)], m, r=1.0, cap=.6, rim=0 if torn else .25)
    garment(gid, slot, *colours, hides=["hair"], **more)(build)


hood("hood_travel", "#6b5137")
hood("hood_torn", "#3a3630", torn=True)
hood("hood_pale", "#bdb7a6", mantle=False)
hood("hood_dark", "#1c1d25", item=True, price=70)


@garment("cap", "armor_head", "#23242c", "#c9362f", "#e9e6df", hides=["crown"], item=True, price=30)
def _(g):
    """A street cap."""
    g.shell("head", [(-9.3, -1.6, -1.6, -1.6), (-9.0, -.4, -.4, -.4), (-8.0, .5, .5, .5), (-6.2, .55, .55, .55)], lambda q: (base(q), q.name == "front" and (q[1].poly([(2.6, 2.6), (5.4, 2.6), (5.0, 6.4), (3.0, 6.4)], BASE), swirl(q[2], 4, 4.4, 1.0, BASE, .3, 1.6))), r=1.4, cap=.5)
    g.box("head", (0, -6.35, -6.2), (7.4, .35, 3.6), lambda q: q[1].fill(BASE if q.name != "bottom" else 2.4), turn=(8, 0, 0), bevel=.5, rigid=0)


@garment("beanie", "armor_head", "#8f2430", "#e6dfcf", hides=["crown"], item=True, price=20)
def _(g):
    def knit(q):
        base(q)
        for x in np.arange(.2, q.w, .5):
            q[0].rect(x, 0, .12, 8, 2.5)
    g.shell("head", [(-10.0, -1.8, -1.8, -1.6), (-9.4, -.3, -.3, -.1), (-8.0, .55, .55, .7), (-6.8, .6, .6, .7)], knit, r=1.6, cap=.6)
    g.shell("head", [(-7.3, .75, .75, .8), (-5.6, .8, .8, .85)], knit, r=.9, rim=.3)


@garment("earmuffs", "armor_head", "#e6dfcf", "#b3262b", hides=["squash"], item=True, price=20)
def _(g):
    from clothes import fur
    g.tube("head", [(-4.6, -4.4, 0), (-4.4, -7.6, 0), (0, -9.2, 0), (4.4, -7.6, 0), (4.6, -4.4, 0)], .3, ch=1, n=6, seg=18, rigid=0)
    for s in (-1, 1):
        g.box("head", (s * 4.95, -3.8, 0), (1.3, 2.8, 2.8), lambda q: (q[0].fill(BASE), [q[0].stroke([(x, y), (x + .1, y + .4)], .1, .02, c, .12) for x, y, c in zip(np.random.default_rng(2).uniform(0, q.w, 40), np.random.default_rng(3).uniform(0, q.h, 40), [LIT, SHADE] * 20)]), bevel=.6, rigid=0)


@garment("nightcap", "armor_head", "#8fa9c9", "#f1ece2", hides=["crown"], item=True, price=15)
def _(g):
    g.shell("head", [(-7.6, .4, .4, .4), (-6.0, .6, .6, .6)], lambda q: (q[1].fill(BASE), q[1].rect(0, 0, q.w, 3, LIT)), r=.9, rim=.3)
    g.tube("head", [(0, -7.4, 0), (.4, -10.4, .6), (2.4, -11.6, 1.6), (4.8, -9.6, 2.2)], 3.9, n=10, seg=14, taper=lambda t: (1 - t) ** .75 * .95 + .1, rigid=0,
           paint=lambda q: (q[0].fill(BASE), [q[1].ell(x, y, .3, .3, BASE) for x, y in zip(np.random.default_rng(5).uniform(1, q.w - 1, 26), np.random.default_rng(6).uniform(.5, q.h - .5, 26))]))
    g.box("head", (5.0, -9.0, 2.3), (1.6, 1.6, 1.6), None, bevel=.6, ch=1, rigid=0)


# ------------------------------------------------------------------ neck

@garment("scarf", "neck", "#b3262b", "#e9d8a4", item=True, price=25)
def _(g):
    """A long scarf: two turns round the neck and an end that flies behind."""
    def paint(q):
        base(q)
        crease(q[0], [(0, 3), (q.w * .5, 6), (q.w, 4)], SHADE, 1.0)
        crease(q[0], [(0, 8), (q.w * .5, 10), (q.w, 7)], SHADE, .8)
        q[0].rect(0, 0, q.w, 1.6, LIT)
    g.shell("body", [(-1.5, .1, 1.7, 1.9), (-1.0, .7, 2.3, 2.5), (.1, .8, 2.4, 2.5), (.9, .4, 1.4, 1.4)], paint, r=1.6)
    g.cloth("cape", (3.4, 15), lambda q: (q[0].fill(BASE), drape(q[0], .5, 14, 2, 3, SHADE, .5), q[1].rect(0, 11.6, q.w, .8, BASE), q[1].rect(0, 13.2, q.w, .8, BASE)),
            length=15, width=3.4, wrap=.2, flare=.25, stiff=0)


@garment("necklace_gem", "neck", "#2a2c35", "#3fae7f", item=True, price=120)
def _(g):
    from basics import chain_line
    g.tube("body", chain_line(2.6, .1, 3.2, -2.7), .11, tone=1.0, n=5, seg=18)
    g.box("body", (0, 4.1, -2.95), (.55, 1.9, .55), lambda q: (q[1].fill(BASE), q[1].poly([(0, 0), (q.w * .6, 0), (0, q.h)], 0)), bevel=.18)
    for s in (-1, 1):
        g.box("body", (s * .55, 3.3, -2.85), (.4, .4, .4), None, bevel=.1, ch=1, tone=.4)


@garment("necklace_beads", "neck", "#7a4a2c", "#b3262b", item=True, price=35)
def _(g):
    for i in range(15):
        a = np.pi * i / 14
        x, y = 3.0 * np.cos(a), .2 + 4.4 * np.sin(a) ** .8
        g.box("body", (x, y, -2.75 - .15 * np.sin(a)), (.85, .85, .7), None, bevel=.28, ch=1 if i == 7 else 0, tone=.9)


@garment("necklace_fang", "neck", "#4b3b28", "#efe6d0", item=True, price=30)
def _(g):
    from basics import chain_line
    g.tube("body", chain_line(2.6, .1, 3.0, -2.7), .1, tone=1.0, n=5, seg=16)
    for x, l in ((-1.0, 1.1), (0, 1.7), (1.0, 1.1)):
        y = 3.0 - abs(x) * .35
        g.tube("body", [(x, y, -2.8), (x * 1.02, y + l * .6, -2.95), (x * .9, y + l, -2.8)], .26, ch=1, tone=.4, n=5, seg=6, taper=lambda t: 1 - .92 * t)


@garment("necklace_rings", "neck", "#c7ccd4", "#c7ccd4", item=True, price=45)
def _(g):
    """A leather cord with a plate and two rings."""
    from basics import chain_line
    g.tube("body", chain_line(2.8, .1, 2.0, -2.75), .1, tone=2.6, n=5, seg=16)
    g.tube("body", chain_line(2.4, .1, 4.4, -2.8), .1, tone=2.6, n=5, seg=16)
    g.box("body", (0, 4.8, -2.95), (.9, 1.5, .25), None, bevel=.1, tone="#c7ccd4")
    for s in (-1, 1):
        g.tube("body", [(s * .9 + .42 * np.cos(a), 2.3 + .42 * np.sin(a), -2.9) for a in np.linspace(0, 2 * np.pi, 9)], .1, tone="#aeb5bf", n=4, seg=16)


@garment("choker", "neck", "#23242c", "#c7ccd4", item=True, price=20)
def _(g):
    g.shell("head", [(-.55, -.7, -.62, -.62), (.25, -.6, -.55, -.55)], lambda q: q[0].fill(BASE), r=1.0, rim=0)
    g.box("body", (0, .35, -2.35), (.7, .7, .3), None, bevel=.12, tone="#c7ccd4")


def earring(gid, colour, build, price=40):
    @garment(gid, "neck", colour, item=True, price=price)
    def _(g):
        for s in (-1, 1):
            build(g, s)


def _ring(g, s, r=.8, w=.14, y=-2.0):
    g.tube("head", [(s * 4.35, y + r * np.sin(a) + r * .7, r * np.cos(a) - .2) for a in np.linspace(0, 2 * np.pi, 11)], w, tone=.5, n=5, seg=20, rigid=0)


def _comma(g, s):
    g.box("head", (s * 4.3, -2.6, -.2), (.3, .35, .35), None, bevel=.1, tone="#c7ccd4", rigid=0)
    g.box("head", (s * 4.4, -1.5, -.2), (.45, 1.0, 1.0), None, bevel=.3, rigid=0)
    g.box("head", (s * 4.4, -.75, .1), (.4, .8, .5), None, bevel=.18, rigid=0, turn=(24, 0, 0))


earring("earrings_hoop", "#d9b14a", _ring)
earring("earrings_comma", "#b3262b", _comma)
earring("earrings_stud", "#c7ccd4", lambda g, s: g.box("head", (s * 4.2, -2.5, -.2), (.4, .55, .55), None, bevel=.18, rigid=0), 20)
earring("earrings_long", "#c7ccd4", lambda g, s: (g.box("head", (s * 4.2, -2.6, -.2), (.3, .4, .4), None, bevel=.1, rigid=0), g.box("head", (s * 4.3, -1.0, -.2), (.25, 2.6, .5), None, bevel=.1, rigid=0)), 50)


# ------------------------------------------------------------------ on the back

@garment("scroll_big", "back", "#d8c9a4", "#8f2430", "#5e4630", item=True, price=120)
def _(g):
    """A great scroll across the small of the back."""
    def paper(q):
        q[0].fill(BASE)
        for x in (.14, .5, .86):
            q[1].rect(q.w * x - .4, 0, .8, q.h, BASE)
        for y in np.arange(.3, q.h, .7):
            q[0].stroke([(0, y), (q.w, y + .1)], .04, .04, SHADE, .08)
    g.tube("body", [(-6.5, 9.2, 4.4), (0, 8.6, 4.5), (6.5, 8.0, 4.4)], 1.7, n=10, seg=8, paint=lambda q: (q[0].fill(BASE), [q[1].rect(0, q.h * y, q.w, .9, BASE) for y in (.12, .46, .8)], drape(q[0], 0, q.h, 6, 2, SHADE, .25)), rigid=8.6)
    for s in (-1, 1):
        g.tube("body", [(s * 6.4, 8.6 - s * .6, 4.4), (s * 7.6, 8.6 - s * .72, 4.4)], .75, ch=2, n=8, seg=3, rigid=8.6)
        g.box("body", (s * 7.7, 8.6 - s * .72, 4.4), (.4, 1.9, 1.9), None, bevel=.4, ch=2, rigid=8.6)
    g.sheet3("body", [[(3.9 - 8.0 * v + d, .0 + 9.4 * v + d, -2.75) for d in (-.45, .45)] for v in np.linspace(0, 1, 5)], lambda q: (q[1].fill(BASE), q[1].rect(0, 0, .15, q.h, LIT)), (1.2, 11), thick=.15)
