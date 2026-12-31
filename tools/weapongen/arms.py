"""The rest of the weapons in three dimensions: every one that isn't one of the first four in gen_3d.py (run that file, not this one)."""
import numpy as np
from gen_3d import (ALL, BLACK, CLOTHW, DARKSTEEL, GOLD, NAVY, RED, STEEL, arc, grip, metal, round_guard, shade, sword, weapon, wound)

WHITE = ("#ffffff", "#ece8de", "#c6c0b4", "#8f897e", "#4a463f")
PURPLE = ("#a48fd0", "#6d569c", "#493a70", "#2e244a", "#151022")
TEAL = ("#7fc0b8", "#3b8079", "#275a56", "#173937", "#081918")
STAR = ("#d3dcff", "#8fa0e8", "#5a66b4", "#37407c", "#171b3c")
WOOD = ("#a87a4c", "#7d5532", "#5d3d23", "#3e2716", "#1d110a")
DARKWOOD = ("#6b4a34", "#4b3122", "#352116", "#22150e", "#0e0805")
PAPER = ("#f6ecd2", "#e6d6b0", "#c3ae83", "#8d7a55", "#40351f")


def no_guard(w, y, x, r, square=False):
    w.rod(y - .1, y + .35, .42, GOLD[2], rx=.62, x=x, n=8)


def wood(m=WOOD, rings=True):
    def paint(q):
        r = q["raw"]
        rng = np.random.default_rng(int(r.w * 100 + r.h * 7))
        r.fill(m[1])
        r.rect(0, 0, r.w * .34, r.h, m[2])
        r.rect(r.w * .55, 0, r.w * .16, r.h, m[0])
        for _ in range(int(3 + r.w * 3)):                                  # the grain
            x, y, l = rng.uniform(0, r.w), rng.uniform(-1, r.h), rng.uniform(1.5, 6)
            r.stroke([(x, y), (x + rng.uniform(-.1, .1), y + l)], .02, .02, m[3], rng.uniform(.04, .1))
        if rings:
            for y in np.arange(1.7, r.h, 4.3):
                r.rect(0, y, r.w, .08, m[3])
    return paint


def horn(w, pts, wide, thick=.4, m=STEEL, inner=True, n=None):
    """A curved blade along a line in the x-y plane, sharp on one side (inner: to the left of the way it goes). wide: at the start (or a list)."""
    pts = np.array(pts, float)
    if n:                                                                 # smooth it
        import wear_kit as wk
        pts = np.array([p[:2] for p in wk.lk.spline([(x, y, 0) for x, y in pts], n)])
    m_ = len(pts)
    k = np.interp(np.linspace(0, 1, m_), np.linspace(0, 1, len(wide)), wide) if hasattr(wide, "__len__") else wide * np.sqrt(np.clip(1 - np.linspace(0, 1, m_) ** 2.2, .0004, 1))
    d = np.gradient(pts, axis=0)
    d /= np.linalg.norm(d, axis=1, keepdims=True) + 1e-9
    side = np.stack([d[:, 1], -d[:, 0]], 1) * (1 if inner else -1)
    run = np.concatenate([[0], np.cumsum(np.linalg.norm(np.diff(pts, axis=0), axis=1))])
    back = pts - side * k[:, None] * .4
    mid = pts + side * k[:, None] * .05
    edge = pts + side * k[:, None] * .6
    t = thick * np.clip(k / max(k), .12, 1) / 2

    def flat(q):
        r = q["raw"]
        r.fill(m[2])
        r.rect(r.w * .2, 0, r.w * .12, r.h, m[3])
        r.rect(r.w * .45, 0, r.w * .55, r.h, m[1])
        r.rect(r.w * .74, 0, r.w * .26, r.h, m[0])
    for s in (-1, 1):
        u, v, W, H = w.patch(max(k), run[-1], flat)
        for a, b in ((0, 1), (1, 2)):
            la, lb = ((back, mid), (mid, edge))[a]
            ua, ub = (0, .45, 1)[a], (0, .45, 1)[b]
            for i in range(m_ - 1):
                za = (t[i], t[i], 0)
                zb = (t[i + 1], t[i + 1], 0)
                f = [(*la[i], s * za[a]), (*lb[i], s * za[b]), (*lb[i + 1], s * zb[b]), (*la[i + 1], s * zb[a])]
                uv = [(u + W * ua, v + H * run[i] / run[-1]), (u + W * ub, v + H * run[i] / run[-1]), (u + W * ub, v + H * run[i + 1] / run[-1]), (u + W * ua, v + H * run[i + 1] / run[-1])]
                turn = np.cross(np.array(f[2]) - f[0], np.array(f[3]) - f[1])[2]
                out = turn * s < 0                                          # the kit's faces look against their cross product
                w.quad("w", f if out else [f[1], f[0], f[3], f[2]], uv if out else [uv[1], uv[0], uv[3], uv[2]])
    for i in range(m_ - 1):                                               # the back
        f = [(*back[i], -t[i]), (*back[i], t[i]), (*back[i + 1], t[i + 1]), (*back[i + 1], -t[i + 1])]
        nrm = -np.cross(np.array(f[2]) - f[0], np.array(f[3]) - f[1])
        w.face("w", f if np.dot(nrm[:2], -side[i]) > 0 else f[::-1], w.solid(m[3], "raw"))


def chain(w, pts, r=.2, tone="#7a8290", n=None):
    """Links along a line, each a short tube, turned by a quarter from one to the next."""
    import wear_kit as wk
    line = np.array(wk.lk.spline(pts, 60))
    run = np.concatenate([[0], np.cumsum(np.linalg.norm(np.diff(line, axis=0), axis=1))])
    links = n or max(2, int(run[-1] / (r * 3.4)))
    at = np.stack([np.interp(np.linspace(0, run[-1], links + 1), run, line[:, c]) for c in range(3)], 1)
    for i in range(links):
        a, b = at[i], at[i + 1]
        d = (b - a) / (np.linalg.norm(b - a) + 1e-9)
        up = np.array((0, 0, 1.0)) if i % 2 else np.cross(d, (0, 0, 1.0))
        up = up / (np.linalg.norm(up) + 1e-9)
        e = d * r * .5
        w.tube("w", [tuple(a - e), tuple((a + b) / 2 + up * r * 1.5), tuple(b + e), tuple((a + b) / 2 - up * r * 1.5), tuple(a - e)], r * .42, tone=tone if i % 2 else shade(tone, .8), n=4, seg=8)


def tassel(w, x, y, z, long, m=RED, n=7):
    rng = np.random.default_rng(int(abs(y) * 10))
    for i in range(n):
        a = i / n * 2 * np.pi
        dx, dz = np.cos(a), np.sin(a)
        l = long * rng.uniform(.8, 1.1)
        w.tube("cord", [(x + dx * .2, y, z + dz * .2), (x + dx * .75, y + l * .45, z + dz * .75), (x + dx * .7, y + l, z + dz * .7)], .17, tone=m[1 + i % 3], n=4, seg=5)


def ringat(w, x, y, r, t, tone):
    a = np.linspace(0, 2 * np.pi, 13)
    w.tube("w", [(x + r * np.cos(i), y + r * np.sin(i), 0) for i in a], t, tone=tone, n=5, seg=14)


# ------------------------------------------------------------------ swords

@weapon("ninjato", tilt=10)
def _(w):
    sword(w, 9.6, 3.8, 1.05, .12, BLACK, round_guard, straight=True, tsuba=1.35, square=True)


@weapon("tanto", tilt=14)
def _(w):
    sword(w, 5.4, 2.6, 1.0, .25, RED, round_guard, tsuba=.95)


@weapon("white_chakra_sabre", tilt=12)
def _(w):
    """Broad for its length, bright as paper, a plain white hilt."""
    sword(w, 7.6, 3.2, 1.25, .2, WHITE, round_guard, steel=("#ffffff", "#e6eefa", "#b9c8de", "#7f90ac", "#3a4458"), tsuba=1.1, square=True)


@weapon("kusanagi", tilt=8)
def _(w):
    """Long, narrow, nearly straight, without a guard; the hilt runs on in the sheath's line."""
    sword(w, 14.2, 5.0, .95, .45, ("#3d4350", "#22262f", "#171a21", "#0f1116", "#050608"), no_guard, steel=("#f4f8ff", "#ccd6e6", "#98a4b8", "#5e6980", "#2a3040"))


@weapon("nodachi", tilt=6)
def _(w):
    sword(w, 19.5, 7.4, 1.35, 2.2, RED, round_guard, tsuba=1.8)


@weapon("star_katana", tilt=9)
def _(w):
    sword(w, 12.6, 4.6, 1.2, 1.1, NAVY, round_guard, steel=STAR, tsuba=1.6)


@weapon("star_nodachi", tilt=6)
def _(w):
    sword(w, 19.5, 7.4, 1.6, 1.9, NAVY, round_guard, steel=STAR, tsuba=2.0, square=True)


@weapon("kiba", tilt=9)
def _(w):
    """One of the two fangs: a straight blade with two teeth curving from it, bandaged hilt."""
    sword(w, 12.2, 4.2, 1.15, .1, CLOTHW, no_guard, steel=("#f5f7fb", "#cdd3dd", "#99a1b0", "#5c6473", "#2a2e39"), straight=True)
    horn(w, [(.7, -4.0), (1.9, -4.5), (2.6, -5.8), (2.5, -7.4)], 1.0, .4, n=9)
    horn(w, [(.2, -6.6), (-1.0, -7.1), (-1.7, -8.3), (-1.6, -9.8)], 1.0, .4, inner=False, n=9)


@weapon("chakra_blade", tilt=12)
def _(w):
    """A trench knife: the fist goes through its rings, the broad blade stands out past the little finger's side."""
    m = DARKSTEEL
    w.plate([(-.9, -2.0), (1.2, -2.0), (1.55, -4.6), (1.2, -7.2), (.1, -9.2), (-.7, -6.6)], lambda x: .5 if x < .5 else .5 - (x - .5) * .4, metal(STEEL), breaks=(.5,), wall=STEEL[3])
    w.box("w", (.2, -1.7, 0), (2.5, .8, 1.0), metal(m), bevel=.18, tone=m[2])
    w.rod(-1.4, 2.2, .42, wound(DARKWOOD, .6, .25), n=8)
    for y in (-.75, .25, 1.25):
        ringat(w, 1.35, y, .62, .24, m[1])
    w.box("w", (.6, 2.45, 0), (2.4, .5, .9), metal(m), bevel=.15, tone=m[2])


# ------------------------------------------------------------------ poles

@weapon("yari", tilt=4)
def _(w):
    """2.4 m: a dark shaft, a long straight head, red horsehair under it."""
    w.rod(-16, 17, .38, wood(DARKWOOD), n=8)
    w.rod(-17.4, -15.2, .5, GOLD[2], n=8)
    w.rod(-15.0, -14.4, .5, "#30343d", n=8)
    w.loft([(-24.0, [(-.03, 0), (0, -.02), (.03, 0), (0, .02)]), (-22.4, [(-.55, 0), (0, -.2), (.55, 0), (0, .2)]), (-19.4, [(-.78, 0), (0, -.32), (.78, 0), (0, .32)]), (-17.3, [(-.35, 0), (0, -.3), (.35, 0), (0, .3)])],
           [metal(STEEL), metal(STEEL)])
    tassel(w, 0, -15.3, 0, 2.6)
    w.rod(-1.6, 3.4, .45, wound(RED, .6, .25), n=8)
    w.rod(16.6, 17.6, .46, "#474d59", n=8)


@weapon("bo_staff", tilt=3)
def _(w):
    w.rod(-15, 15, .46, wood(WOOD), n=8)
    for a, b in ((-15.4, -12.6), (12.6, 15.4)):
        w.rod(a, b, .56, metal(DARKSTEEL), n=8)
    w.rod(-2.6, 2.6, .54, wound(RED, .7, .25), n=8)


@weapon("scythe", tilt=5)
def _(w):
    """Three red blades, one above the other, on a shaft as tall as a man; a cord runs from its end."""
    m = ("#f08a80", "#c23a3a", "#8c2229", "#54141c", "#22070b")
    w.rod(-17, 15, .42, metal(DARKSTEEL), n=8)
    for i, (y, l) in enumerate(((-16.4, 11.2), (-13.6, 8.8), (-11.0, 6.6))):
        horn(w, [(-.2, y), (l * .35, y - .9), (l * .72, y - .1), (l, y + 2.6)], [1.9, 2.0, 1.5, .05], .42, m, inner=False, n=12)
        w.box("w", (0, y + .1, 0), (1.3, 1.3, 1.3), metal(DARKSTEEL), bevel=.22, tone="#30343d")
    w.rod(-3.0, 3.6, .5, wound(BLACK, .7, .25), n=8)
    ringat(w, 0, 15.8, .7, .2, "#626977")
    w.tube("w", [(0, 16.4, 0), (.8, 18.0, .4), (-.4, 19.4, .2), (.5, 21, -.2)], .16, tone="#8c8f99", n=5)


# ------------------------------------------------------------------ the Mist's swords

@weapon("hiramekarei", tilt=6)
def _(w):
    """The flatfish: a broad bandaged paddle with two eyes in it and two hilts side by side."""
    shape = [(-1.6, -4.4), (-3.0, -7.0), (-3.9, -11.5), (-3.8, -16.5), (-2.7, -20.5), (-.8, -22.6), (.8, -22.6), (2.7, -20.5), (3.8, -16.5), (3.9, -11.5), (3.0, -7.0), (1.6, -4.4)]
    hole = [arc(x, -18.2, .72, 0, 2 * np.pi * 13 / 14, 14) for x in (-1.35, 1.35)]
    lo = np.array(shape).min(0)
    cloth = ("#efe6d0", "#d8ccb0", "#b0a284", "#7d7058", "#3a3224")

    def paint(q):
        wound(cloth, 1.5, .5, 21)(q)
        r = q["raw"]
        for x in (-1.35, 1.35):
            r.ring(x - lo[0], -18.2 - lo[1], .95, .2, "#5c5340")
        r.stroke([(3.9, 6), (3.9, r.h - .6)], .05, .05, "#7d7058", .12)
        for x, y in ((1.6, 9), (5.8, 13), (2.4, 14.5)):
            r.poly([(x, y), (x + .5, y - .2), (x + .7, y + 1.1), (x + .2, y + 1.5)], "#8fb7c9")
    w.plate(shape, lambda x: 1.3 if abs(x) < 2.4 else 1.3 - (abs(x) - 2.4) * .6, paint, breaks=(-2.4, 2.4), holes=hole, wall="#a39677")
    w.box("w", (0, -4.0, 0), (4.0, 1.0, 1.5), metal(DARKSTEEL), bevel=.22, tone="#30343d")
    for x in (-1.05, 1.05):
        w.rod(-3.6, 4.8, .46, grip(BLACK, "#8c8f99", 1.0), x=x, n=8)
        w.rod(4.8, 5.4, .58, "#474d59", x=x, n=8)


@weapon("shibuki", tilt=6)
def _(w):
    """The splash: a slab wearing a book of burning tags, its big roll along the back."""
    x0, x1, y0, y1 = -1.6, 2.6, -4.4, -21.5

    def tags(q):
        r = q["raw"]
        r.fill(PAPER[1])
        for j, y in enumerate(np.arange(-.4, r.h, 1.45)):
            r.rect(0, y, r.w, 1.45, (PAPER[1], PAPER[0])[j % 2])
            r.rect(0, y + 1.3, r.w, .18, PAPER[3])
            for x in np.arange(.35, r.w - .3, 1.15):
                r.rect(x, y + .22, .8, .9, "#b9352c")
                r.rect(x + .14, y + .36, .52, .62, PAPER[0])
                r.stroke([(x + .4, y + .42), (x + .4, y + .92)], .05, .05, "#201612", .1)
                r.stroke([(x + .22, y + .62), (x + .58, y + .62)], .05, .05, "#201612", .1)
    w.plate([(x0, y0), (x0, y1), (x1 - .8, y1), (x1, y1 + 1.2), (x1, y0)], lambda x: 1.25, tags, wall=PAPER[2])
    w.plate([(x1 - .1, y0), (x1 - .1, y1 + 1.4), (x1 + .9, y1 + 3.0), (x1 + .9, y0 - .8)], lambda x: .55 - (x - x1) * .45, metal(STEEL), wall=STEEL[2])
    w.rod(y1 + 1.0, y0 - .6, 1.0, lambda q: (wound(PAPER, 1.6, .05, 5)(q)), x=x0 - .5, n=10)
    for y in (y1 + .6, y0 - .9):
        w.rod(y, y + .5, 1.15, "#8e2622", x=x0 - .5, n=10)
    w.box("w", (.3, -4.0, 0), (4.6, .9, 1.7), metal(DARKSTEEL), bevel=.2, tone="#30343d")
    w.rod(-3.6, 5.4, .5, grip(BLACK, "#8c8f99", 1.1), n=8)
    w.rod(5.4, 6.0, .64, "#474d59", n=8)


@weapon("kabutowari", tilt=6)
def _(w):
    """The helmet splitter: a great axe, and on its cord the hammer that drives it home."""
    m = DARKSTEEL
    w.rod(-15.5, 8.5, .5, wood(DARKWOOD), n=8)
    shape = [(-.9, -15.4), (.8, -15.4), (2.6, -16.4), (4.6, -18.4)] + arc(-1.6, -13.2, 8.2, -.68, .62, 9) + [(2.8, -10.8), (.8, -11.6), (-.9, -11.6)]
    w.plate(shape, lambda x: 1.1 if x < 1.4 else max(.06, 1.1 - (x - 1.4) * .21), metal(STEEL), breaks=(1.4,), wall=STEEL[3])
    w.box("w", (-.2, -13.5, 0), (2.0, 4.4, 1.7), metal(m), bevel=.25, tone=m[2])
    w.box("w", (-3.6, -4.0, 1.4), (3.4, 2.3, 2.3), metal(m), bevel=.35, tone=m[2])
    w.rod(-7.4, -4.6, .34, wood(WOOD), x=-3.6, n=6)
    w.tube("w", [(-3.6, -7.4, .4), (-3.0, -9.6, .7), (-1.4, -11.2, .6), (-.6, -11.6, .2)], .2, tone=CLOTHW[2], n=5)
    w.tube("w", [(-3.6, -2.9, 1.4), (-3.4, 1.0, 1.6), (-1.8, 3.4, 1.0), (0, 2.6, .5)], .2, tone=CLOTHW[2], n=5)
    w.rod(-2.6, 3.4, .58, wound(CLOTHW, .8, .3), n=8)
    w.rod(8.3, 9.2, .64, metal(m), n=8)


@weapon("nuibari", tilt=5)
def _(w):
    """The sewing needle: longer than a man, thin as a finger, its wire coming back to the hand."""
    w.rod(-3.2, -26.0, .42, metal(STEEL), n=6, taper=.08)
    w.rod(-3.5, -2.8, .62, GOLD[2], n=8)
    w.rod(-2.8, 3.8, .42, grip(RED, "#e6e0d2", .8), n=8)
    ringat(w, 0, 4.6, .85, .22, GOLD[1])
    w.tube("w", [(0, 5.4, 0), (1.8, 6.6, .6), (2.4, 3.0, 1.0), (1.4, -1.6, .8), (1.7, -5.5, .4), (.4, -8.2, .2)], .07, tone="#cfd6e2", n=4, seg=28)
    w.tube("w", [(0, 5.4, 0), (-1.6, 7.6, -.5), (-.4, 9.4, .3), (1.0, 8.0, .4)], .07, tone="#aab2c2", n=4, seg=16)


# ------------------------------------------------------------------ hands, ropes, fans

@weapon("kusarigama", tilt=10)
def _(w):
    """A sickle, a long chain looped at the wrist, an iron weight."""
    w.rod(-6.6, 4.4, .42, wood(DARKWOOD), n=8)
    horn(w, [(-.3, -6.0), (2.2, -6.9), (4.8, -6.2), (6.6, -3.6)], [1.5, 1.7, 1.3, .05], .4, STEEL, inner=False, n=12)
    w.box("w", (0, -6.0, 0), (1.2, 1.4, 1.2), metal(DARKSTEEL), bevel=.2, tone="#30343d")
    w.rod(-1.8, 2.6, .5, wound(BLACK, .6, .25), n=8)
    chain(w, [(0, 4.4, 0), (1.6, 6.4, .6), (3.2, 3.4, .9), (2.2, -.4, .8), (.9, 2.6, .9), (1.8, 7.0, .4), (1.2, 10.4, 0)], .26)
    w.box("w", (1.2, 11.2, 0), (1.5, 1.7, 1.5), metal(DARKSTEEL), bevel=.45, tone="#474d59")


@weapon("tekko_kagi", tilt=0)
def _(w):
    """Four iron claws standing out over the knuckles, a plate and straps over the back of the hand."""
    m = DARKSTEEL
    w.box("w", (1.5, .1, 0), (.5, 3.6, 3.4), metal(m), bevel=.16, tone=m[2])
    for z in (-1.2, -.4, .4, 1.2):
        a, b = np.array([(1.5, -1.2), (1.9, -4.2), (1.6, -7.2), (.7, -9.8)]), [.62, .6, .5, .04]
        k = len(w.quads)
        horn(w, a, b, .3, STEEL, inner=False, n=9)
        w.quads[k:] = [(bone, i, [(p[0], p[1], p[2] + z) for p in pts], uv) for bone, i, pts, uv in w.quads[k:]]
    w.rod(-.5, .5, .4, wound(RED, .5, .2), n=8)
    for y in (-.9, 1.2):
        w.tube("w", [(1.6, y, -1.5), (-.6, y, -1.75), (-1.3, y, 0), (-.6, y, 1.75), (1.6, y, 1.5)], .24, tone=DARKWOOD[1], n=4, seg=12)


@weapon("tonfa", tilt=0)
def _(w):
    """A club along the forearm, held by the short handle that stands out from it."""
    w.rod(-4.0, 9.4, .56, wood(DARKWOOD), x=1.7, n=8)
    for a, b in ((-4.4, -3.2), (8.6, 9.8)):
        w.rod(a, b, .66, metal(DARKSTEEL), x=1.7, n=8)
    w.tube("w", [(1.7, 0, 0), (.6, 0, 0), (-1.5, 0, 0)], .42, tone=RED[2], n=7, seg=5)
    w.box("w", (-1.7, 0, 0), (.5, 1.2, 1.2), metal(DARKSTEEL), bevel=.2, tone="#30343d")


@weapon("sai", tilt=10)
def _(w):
    """One of a pair: a needle of steel with two arms that catch a blade."""
    w.rod(-1.6, -12.4, .34, metal(STEEL), n=8, taper=.12)
    for s in (1, -1):
        horn(w, [(s * .2, -1.6), (s * 1.8, -1.9), (s * 2.3, -3.4), (s * 1.9, -5.4)], [.7, .72, .6, .05], .5, STEEL, inner=s < 0, n=9)
    w.box("w", (0, -1.6, 0), (1.3, .9, 1.0), metal(STEEL), bevel=.2, tone=STEEL[2])
    w.rod(-1.2, 2.8, .4, wound(RED, .5, .25), n=8)
    w.rod(2.8, 3.5, .52, STEEL[2], n=8)


def fan(w, r0, r1, half, ribs, paint, thick=.3, y=0.0, tone="#30343d"):
    """An open folding fan standing up from (0, y)."""
    a = np.radians(np.linspace(-90 - half, -90 + half, ribs * 2 + 1))
    out = [(r1 * np.cos(t), y + r1 * np.sin(t)) for t in a]
    inn = [(r0 * np.cos(t), y + r0 * np.sin(t)) for t in a[::-1]]
    w.plate(out + inn, lambda x: thick, paint, wall=tone)
    for t in a[::2]:
        d = np.array((np.cos(t), np.sin(t)))
        p, q, s = d * r1 * 1.02, d * .2, np.array((-d[1], d[0])) * .2
        for z in (-1, 1):
            f = [(*(q - s) + (0, y), z * (thick / 2 + .06)), (*(q + s) + (0, y), z * (thick / 2 + .06)), (*(p + s) + (0, y), z * (thick / 2 + .06)), (*(p - s) + (0, y), z * (thick / 2 + .06))]
            turn = np.cross(np.array(f[2]) - f[0], np.array(f[3]) - f[1])[2]
            w.face("w", f if turn * z < 0 else f[::-1], w.solid(shade(tone, 1.25), "raw"))
    w.box("w", (0, y, 0), (.9, .9, thick + .5), None, bevel=.2, tone=GOLD[2])


@weapon("tessen", tilt=12)
def _(w):
    """An iron fan: grey ribs, black cloth, a red half moon."""
    def paint(q):
        r = q["raw"]
        r.fill("#2b2a33")
        cx = r.w / 2
        cy = 7.6
        r.ring(cx, cy, 6.6, 1.1, "#8d9099")
        r.ring(cx, cy, 5.1, 1.0, "#b8302b")
        for t in np.radians(np.linspace(-155, -25, 23)):
            r.stroke([(cx + 1.4 * np.cos(t), cy + 1.4 * np.sin(t)), (cx + 7.4 * np.cos(t), cy + 7.4 * np.sin(t))], .05, .05, "#16151b", .12)
    fan(w, 1.6, 7.6, 65, 8, paint, .3, .6, "#5b606c")
    w.rod(.4, 2.4, .36, "#474d59", n=6)


def desert_fan(w, half, moons):
    def paint(q):
        r = q["raw"]
        r.fill("#ece2c8")
        cx, cy = r.w / 2, 23.0
        for t in np.radians(np.linspace(-90 - half * 5 / 6, -90 + half * 5 / 6, int(half * .28) + 1)):
            r.stroke([(cx + 6 * np.cos(t), cy + 6 * np.sin(t)), (cx + 23 * np.cos(t), cy + 23 * np.sin(t))], .06, .06, "#b7a888", .16)
        for deg in moons:
            t = np.radians(-90 + deg)
            r.ell(cx + 16 * np.cos(t), cy + 16 * np.sin(t), 2.5, 2.5, "#6a4c8c")
            r.ell(cx + 16 * np.cos(t) - .5, cy + 16 * np.sin(t) - .6, 1.7, 1.7, "#8464a8")
        r.ring(cx, cy, 22.6, 1.0, "#3a3540")
        r.ring(cx, cy, 7.4, .8, "#3a3540")
    w.k = .55
    fan(w, 6.0, 23.0, half, max(3, round(half / 7.5)), lambda q: paint(Scaled(q, .55)), .5, 1.5, "#3f434f")
    w.rod(.4, 5.4, .6, wound(BLACK, .9, .3), n=8)


@weapon("giant_fan", tilt=6)
def _(w):
    """The desert's great folding fan, open: cream paper, three purple moons, iron ribs. Two metres."""
    desert_fan(w, 60, (-38, 0, 38))


@weapon("giant_fan_1", icon="noirm:item/giant_fan", grow=1.0, tilt=6)
def _(w):
    """Open to its first moon."""
    desert_fan(w, 21, (0,))


@weapon("giant_fan_2", icon="noirm:item/giant_fan", grow=1.0, tilt=6)
def _(w):
    """Open to its second."""
    desert_fan(w, 40, (-19, 19))


class Scaled:
    """A picture drawn in the thing's own units although it is kept smaller."""
    def __init__(self, q, k):
        self.q, self.k = q, k

    def __getitem__(self, ch):
        return Half(self.q[ch], self.k)


class Half:
    def __init__(self, r, k):
        self.r, self.k, self.w, self.h = r, k, r.w / k, r.h / k

    def fill(self, c):
        self.r.fill(c)

    def ell(self, x, y, a, b, c):
        self.r.ell(x * self.k, y * self.k, a * self.k, b * self.k, c)

    def ring(self, x, y, a, t, c):
        self.r.ring(x * self.k, y * self.k, a * self.k, t * self.k, c)

    def rect(self, x, y, a, b, c):
        self.r.rect(x * self.k, y * self.k, a * self.k, b * self.k, c)

    def poly(self, p, c):
        self.r.poly([(x * self.k, y * self.k) for x, y in p], c)

    def stroke(self, p, a, b, c, w):
        self.r.stroke([(x * self.k, y * self.k) for x, y in p], a * self.k, b * self.k, c, w * self.k)


@weapon("giant_fan_closed", icon="noirm:item/giant_fan", tilt=6)
def _(w):
    """The same, folded: a long flat bundle of iron ribs."""
    w.box("w", (0, -10.5, 0), (2.2, 22, 2.6), lambda q: (q["raw"].fill("#ece2c8"), [q["raw"].rect(i * .37, 0, .12, q["raw"].h, "#8f8266") for i in range(12)]), bevel=.2, tone="#cbbf9f")
    for z in (-1.45, 1.45):
        w.box("w", (0, -10.2, z), (2.5, 23, .45), metal(DARKSTEEL), bevel=.12, tone="#30343d")
    for y in (-18, -4):
        w.box("w", (0, y, 0), (2.7, .7, 3.5), metal(RED), bevel=.1, tone=RED[2])
    w.rod(.8, 5.4, .6, wound(BLACK, .9, .3), n=8)


@weapon("arrest_rope", tilt=0)
def _(w):
    for i, (r, y) in enumerate(((2.3, 1.6), (2.0, 1.9), (2.45, 2.2), (2.1, 1.4))):
        a = np.linspace(0, 2 * np.pi, 15)
        w.tube("w", [(r * np.cos(t), y + r * np.sin(t), (i - 1.5) * .42 + .1 * np.sin(3 * t)) for t in a], .27, tone=RED[1 + i % 3], n=5, seg=22)
    w.tube("w", [(-.4, -.6, 0), (0, .4, .9), (.5, -.6, 0), (0, -1.0, -.9), (-.4, -.6, 0)], .3, tone=RED[1], n=5, seg=10)
    w.tube("w", [(.4, 3.8, .4), (1.2, 5.6, .5), (.8, 7.4, .2)], .27, tone=RED[2], n=5)
    w.rod(7.2, 8.2, .36, GOLD[2], x=.8, n=6)


# ------------------------------------------------------------------ thrown

def star(points, r, waist, turn=0.0, swirl=0.0):
    out = []
    for i in range(points):
        a = turn + i * 2 * np.pi / points
        out.append((r * np.sin(a), -r * np.cos(a)))
        b = a + np.pi / points + swirl
        out.append((waist * np.sin(b), -waist * np.cos(b)))
    return out


@weapon("shuriken", tilt=0)
def _(w):
    hole = arc(0, 0, .42, 0, 2 * np.pi * 9 / 10, 10)
    w.plate(star(4, 2.5, .85), lambda x: .22, metal(STEEL), holes=(hole,), wall=STEEL[3])


@weapon("fuma_shuriken", tilt=0)
def _(w):
    """The windmill, open: four long blades round a ring you can put your hand through."""
    m = DARKSTEEL
    for i in range(4):
        a = i * np.pi / 2
        c, s = np.cos(a), np.sin(a)
        line = [(1.0, 0), (4.0, -.7), (7.4, -.4), (10.6, 1.6)]
        horn(w, [(x * c - y * s, x * s + y * c) for x, y in line], [1.7, 2.6, 2.3, .05], .4, STEEL, inner=False, n=10)
        w.box("w", (1.55 * c, 1.55 * s, 0), (1.2, 1.2, .8), metal(m), turn=(0, 0, i * 90), bevel=.2, tone=m[2])
    ringat(w, 0, 0, 1.15, .32, m[1])


@weapon("fuma_shuriken_folded", icon="noirm:item/fuma_shuriken", tilt=6)
def _(w):
    """Folded: the four blades lie on each other like a closed fan."""
    m = DARKSTEEL
    for i in range(4):
        k = len(w.quads)
        horn(w, [(0, -.8), (-.5 + i * .3, -4.0), (-.2 + i * .35, -7.4), (1.6 + i * .3, -10.6)], [1.5, 2.4, 2.2, .05], .28, STEEL, inner=False, n=10)
        w.quads[k:] = [(b, r, [(p[0], p[1], p[2] + (i - 1.5) * .34) for p in pts], uv) for b, r, pts, uv in w.quads[k:]]
    ringat(w, 0, .4, 1.15, .32, m[1])
    w.box("w", (0, -1.1, 0), (1.3, 1.1, 1.7), metal(m), bevel=.2, tone=m[2])


@weapon("senbon", tilt=16)
def _(w):
    for x, z, s in ((-.45, -.15, -.05), (0, .15, 0), (.45, -.1, .06)):
        w.tube("w", [(x * .6, 2.6, z), (x + s * 3, -2.4, z), (x * 1.6 + s * 8, -6.8, z)], .1, tone=STEEL[1], n=4, seg=4, taper=lambda t: 1.0 - .8 * t)
        w.tube("w", [(x * .6, 2.2, z), (x * .8, .6, z)], .15, tone=RED[1], n=4, seg=2)


def kunai(w, cloth=CLOTHW, k=1.0):
    m = DARKSTEEL
    w.loft([(y, [(-x, 0), (0, -.3 if x > .1 else -.02), (x, 0), (0, .3 if x > .1 else .02)]) for y, x in ((-6.0 * k, .04), (-2.5, 1.2), (-1.8, 1.05), (-1.35, .3))], [metal(m), metal(STEEL)])
    w.rod(-1.5, 1.3, .29, wound(cloth, .55, .3), n=6)
    ringat(w, 0, 1.9, .56, .17, m[2])


@weapon("explosive_kunai", tilt=20)
def _(w):
    """A kunai with a burning tag tied behind its blade."""
    kunai(w)

    def tag(q):
        r = q["raw"]
        r.fill(PAPER[1])
        r.rect(0, 0, r.w, .16, PAPER[3])
        r.rect(.18, .25, r.w - .36, r.h - .5, "#b9352c")
        r.rect(.32, .4, r.w - .64, r.h - .8, PAPER[0])
        r.stroke([(r.w / 2, .5), (r.w / 2, r.h - .5)], .06, .06, "#201612", .14)
        for y in (.9, 1.5, 2.1):
            r.stroke([(.5, y), (r.w - .5, y + .1)], .06, .06, "#201612", .12)
    w.box("w", (.75, -.1, .34), (1.5, 3.2, .06), tag, turn=(0, 0, -16), bevel=0, tone=PAPER[2])
    w.tube("w", [(0, -1.3, .36), (.42, -1.2, .1), (0, -1.1, -.36), (-.42, -1.2, 0), (0, -1.3, .36)], .1, tone=RED[1], n=4, seg=10)


@weapon("hiraishin_kunai", tilt=20)
def _(w):
    """Three points like a flower, a grip wound in written cloth."""
    m = STEEL
    w.loft([(y, [(-x, 0), (0, -.32 if x > .1 else -.02), (x, 0), (0, .32 if x > .1 else .02)]) for y, x in ((-6.6, .04), (-4.0, 1.0), (-2.6, .62), (-1.6, .45))], [metal(DARKSTEEL), metal(m)])
    for s in (1, -1):
        horn(w, [(s * .3, -1.8), (s * 1.3, -2.3), (s * 1.9, -3.4), (s * 2.0, -4.9)], [.9, 1.0, .8, .05], .4, m, inner=s < 0, n=9)

    def written(q):
        wound(("#f6efdc", "#e8dec4", "#c4b897", "#8f8466", "#40392a"), .7, .2)(q)
        r = q["raw"]
        for y in np.arange(.4, r.h - .2, .55):
            r.stroke([(r.w * .3, y), (r.w * .62, y + .12)], .06, .06, "#2a2018", .13)
            r.stroke([(r.w * .46, y - .15), (r.w * .44, y + .3)], .05, .05, "#2a2018", .1)
    w.rod(-1.7, 2.2, .36, written, n=6)
    ringat(w, 0, 2.8, .56, .18, DARKSTEEL[2])


# ------------------------------------------------------------------ new names

@weapon("bow", tilt=0)
def _(w):
    """A tall war bow of hardened gold thread, thick at the grip, its ends curling forward."""
    m = ("#f2d58a", "#c99a46", "#93692c", "#5c3f1b", "#251809")
    w.tube("w", [(-3.6, -13.5, 0), (-4.4, -11.4, 0), (-2.4, -8.0, 0), (-.3, -3.4, 0), (0, 0, 0), (-.3, 3.4, 0), (-2.4, 8.0, 0), (-4.4, 11.4, 0), (-3.6, 13.5, 0)], .5, tone=m[1], n=6, seg=36)
    for y in (-9.6, -5.4, 5.4, 9.6):
        x = -2.0 * (abs(y) / 8) ** 1.6 - .2
        w.rod(y - .5, y + .5, .66, m[3], x=x, n=8)
    w.rod(-1.8, 1.8, .66, wound(BLACK, .6, .25), n=8)
    w.tube("w", [(-3.7, -13.2, 0), (-3.9, 0, 0), (-3.7, 13.2, 0)], .07, tone="#efe8d6", n=4, seg=2)


@weapon("raijin_sword", tilt=9)
def _(w):
    """A hilt like a thunder god's tool; the blade is lightning."""
    y = ("#ffffff", "#fff7b8", "#ffe45c", "#f2b92c", "#a86a14")

    def bolt(q):
        r = q["raw"]
        r.fill(y[2])
        r.rect(r.w * .3, 0, r.w * .4, r.h, y[1])
        rng = np.random.default_rng(5)
        x = r.w / 2
        for i in np.arange(0, r.h, .9):
            n = np.clip(x + rng.uniform(-.5, .5) * r.w, .05, r.w - .05)
            r.stroke([(x, i), (n, i + .9)], .08, .08, y[0], .2)
            x = n
    w.loft([(-16.5, [(-.03, 0), (0, -.03), (.03, 0), (0, .03)]), (-14.6, [(-.62, 0), (0, -.3), (.62, 0), (0, .3)]), (-9, [(-.75, 0), (0, -.36), (.75, 0), (0, .36)]), (-2.4, [(-.7, 0), (0, -.36), (.7, 0), (0, .36)])], [bolt, bolt])
    for s in (1, -1):
        horn(w, [(s * .2, -2.2), (s * 1.5, -2.6), (s * 1.9, -3.8), (s * 1.1, -5.0)], [.8, .8, .6, .05], .6, GOLD, inner=s < 0, n=8)
        horn(w, [(s * .2, 3.2), (s * 1.3, 3.6), (s * 1.6, 4.6), (s * .9, 5.6)], [.7, .7, .5, .05], .55, GOLD, inner=s > 0, n=8)
    w.box("w", (0, -2.0, 0), (1.5, 1.0, 1.3), metal(GOLD), bevel=.25, tone=GOLD[2])
    w.rod(-1.6, 3.0, .46, grip(NAVY, GOLD[1], .9), n=8)
    w.box("w", (0, 3.3, 0), (1.3, .9, 1.2), metal(GOLD), bevel=.25, tone=GOLD[2])


@weapon("totsuka", tilt=7)
def _(w):
    """The sealing blade: a gourd for a hilt, and what pours out of it burns like wine."""
    f = ("#fff1c4", "#ffb84a", "#f0761f", "#b23c12", "#4a1405")

    def flame(q):
        r = q["raw"]
        r.fill(f[2])
        rng = np.random.default_rng(int(r.w * 10))
        for _ in range(int(r.h * 1.2)):
            x, y0, l = rng.uniform(0, r.w), rng.uniform(-2, r.h), rng.uniform(1.5, 5)
            r.stroke([(x, y0), (x + rng.uniform(-.4, .4), y0 + l * .5), (x, y0 + l)], .05, .05, f[int(rng.integers(0, 4))], rng.uniform(.1, .4))
    rng = np.random.default_rng(2)
    rows = []
    for i, t in enumerate(np.linspace(0, 1, 13)):
        wob = np.sin(i * 1.7) * .35 * t
        k = (1.25 + .25 * np.sin(i * 2.3)) * (1 if t < .8 else 1 - ((t - .8) / .2) ** 1.5 * .97)
        rows.append((-3.4 - 19 * t, [(wob - k, 0), (wob, -.45 * k), (wob + k, 0), (wob, .45 * k)]))
    w.loft(rows[::-1], [flame, flame])
    clay = ("#c98f6a", "#9a5f40", "#71422b", "#48281a", "#1f100a")
    a = np.linspace(0, 2 * np.pi, 11)[:-1] + .3
    prof = [(-3.6, .85), (-3.1, 1.05), (-2.4, 1.0), (-1.7, .62), (-1.1, .5), (-.4, .62), (.3, .6), (.9, .55), (1.6, 1.1), (2.6, 1.5), (3.6, 1.35), (4.3, .7)]
    w.loft([(y, [(r * np.cos(t), r * np.sin(t)) for t in a]) for y, r in prof], [wood(clay, False)] * 10)
    w.tube("w", [(.7, -1.0, .2), (1.4, .6, .3), (1.0, 2.4, 1.0)], .14, tone=RED[1], n=4)


@weapon("seven_star_sword", tilt=8)
def _(w):
    """One of the Sage's five: a broad straight blade with seven stars set along it."""
    a, b, c, d, e = ("#f1f6f2", "#c5d2c8", "#93a398", "#5b6a60", "#28302b")
    x, top, tip = 1.05, -2.2, -16.5

    def paint(q):
        r = q["raw"]
        r.fill(b)
        r.rect(0, 0, .3, r.h, a)
        r.rect(r.w - .3, 0, .3, r.h, a)
        r.rect(.62, .8, r.w - 1.24, r.h - 1, c)
        pts = [(1.05, 1.9), (.85, 3.6), (1.2, 5.4), (1.0, 7.2), (1.3, 9.0), (.8, 10.6), (1.1, 12.4)]
        for p, q2 in zip(pts, pts[1:]):
            r.stroke([p, q2], .04, .04, "#d9b45a", .07)
        for p in pts:
            r.ell(*p, .3, .3, "#6d4c1b")
            r.ell(*p, .22, .22, "#ffe08a")
    w.plate([(-x, top), (-x, tip + 1.6), (0, tip), (x, tip + 1.6), (x, top)], lambda v: .42 - abs(v) * .34, paint, breaks=(0,), wall=d)
    w.box("w", (0, -2.0, 0), (3.6, .8, 1.2), metal(GOLD), bevel=.25, tone=GOLD[2])
    w.rod(-1.7, 2.8, .42, grip(TEAL, GOLD[1], .9), n=8)
    ringat(w, 0, 3.6, .8, .22, GOLD[1])
    tassel(w, 0, 4.4, 0, 3.0, RED, 6)


@weapon("banana_fan", tilt=8)
def _(w):
    """One of the Sage's five: a fan of feathers, one for each nature, that breathes whichever you ask."""
    tones = (RED, ("#ffe79a", "#e6b83c", "#a87f22", "#6a4d12", "#2a1d05"), WHITE, TEAL, ("#8fb4ea", "#3f6cb8", "#29488a", "#182b58", "#080f22"), PURPLE, RED)
    for i, m in enumerate(tones):
        t = np.radians(-90 + (i - 3) * 21)
        d, s = np.array((np.cos(t), np.sin(t))), np.array((-np.sin(t), np.cos(t)))
        k = len(w.quads)

        def feather(q, m=m):
            r = q["raw"]
            r.fill(m[1])
            r.rect(0, 0, r.w * .5, r.h, m[2])
            for y in np.arange(0, r.h, .55):
                r.stroke([(r.w / 2, y + .5), (0, y)], .03, .03, m[3], .08)
                r.stroke([(r.w / 2, y + .5), (r.w, y)], .03, .03, m[0], .08)
            r.rect(r.w / 2 - .06, 0, .12, r.h, m[4])
        L = 10.5 - abs(i - 3) * .5
        w.plate([(-.35, 0), (-1.5, -L * .45), (-1.35, -L * .8), (0, -L), (1.35, -L * .8), (1.5, -L * .45), (.35, 0)], lambda x: .16, feather, wall=m[2])
        w.quads[k:] = [(b, r, [(*(d * -p[1] + s * p[0] + d * 1.2 + (0, -1.6)), p[2] + (i - 3) * .12) for p in pts], uv) for b, r, pts, uv in w.quads[k:]]
    w.box("w", (0, -2.2, 0), (2.6, 1.9, 1.5), metal(GOLD), bevel=.4, tone=GOLD[2])
    w.rod(-1.4, 4.2, .42, grip(RED, GOLD[1], .9), n=8)
    w.rod(4.2, 5.0, .6, GOLD[2], n=8)


@weapon("golden_rope", tilt=0)
def _(w):
    """One of the Sage's five: a rope of gold that pulls the word soul out of whoever it touches."""
    for i, (r, y) in enumerate(((2.5, 1.8), (2.2, 2.1), (2.7, 2.4), (2.3, 1.6))):
        a = np.linspace(0, 2 * np.pi, 15)
        w.tube("w", [(r * np.cos(t), y + r * np.sin(t), (i - 1.5) * .46 + .12 * np.sin(3 * t)) for t in a], .3, tone=GOLD[i % 3], n=5, seg=22)
    w.tube("w", [(-.4, -.6, 0), (0, .4, 1.0), (.5, -.6, 0), (0, -1.0, -1.0), (-.4, -.6, 0)], .32, tone=GOLD[1], n=5, seg=10)
    w.tube("w", [(.4, 4.2, .4), (1.4, 6.2, .5), (.8, 8.6, .2)], .3, tone=GOLD[1], n=5)


@weapon("crimson_gourd", tilt=0)
def _(w):
    """One of the Sage's five: a red gourd that swallows whoever says the word they say most."""
    m = ("#f08a70", "#c43a2c", "#8d231d", "#561312", "#220607")
    a = np.linspace(0, 2 * np.pi, 13)[:-1]
    prof = [(-5.0, .5), (-4.4, .75), (-3.6, 1.7), (-2.4, 2.1), (-1.2, 1.7), (-.4, 1.25), (.6, 2.1), (2.2, 3.1), (4.0, 3.2), (5.4, 2.4), (6.2, 1.2)]
    w.loft([(y, [(r * np.cos(t), r * np.sin(t)) for t in a]) for y, r in prof], [wood(m, False)] * 12)
    w.rod(-6.0, -4.8, .5, GOLD[2], n=8)
    for y in (-.5, -.1):
        w.tube("w", [(1.4 * np.cos(t), y, 1.4 * np.sin(t)) for t in np.linspace(0, 2 * np.pi, 13)], .2, tone=GOLD[1], n=5, seg=14)
    tassel(w, 1.5, 0, 0, 2.8, GOLD, 5)


@weapon("gun", tilt=0)
def _(w):
    """A matchlock: loud, slow, and no use against somebody who sees it coming."""
    w.rod(-15, 1.0, .42, metal(DARKSTEEL), x=.5, n=8)
    w.rod(-15.6, -14.6, .56, "#30343d", x=.5, n=8)
    w.box("w", (-.35, -5.6, 0), (1.1, 13.6, 1.1), wood(WOOD, False), bevel=.2, tone=WOOD[2])
    w.box("w", (-.6, 2.4, 0), (1.5, 3.4, 1.2), wood(WOOD, False), turn=(0, 0, 14), bevel=.25, tone=WOOD[2])
    w.box("w", (-1.5, 5.4, 0), (1.9, 3.4, 1.2), wood(WOOD, False), turn=(0, 0, 24), bevel=.3, tone=WOOD[2])
    for y in (-11.5, -7.0, -2.0):
        w.box("w", (0, y, 0), (1.9, .5, 1.25), metal(GOLD), bevel=.1, tone=GOLD[2])
    w.tube("w", [(.6, .6, .7), (1.5, -.2, .8), (1.9, .8, .8)], .16, tone=GOLD[1], n=5)
    ringat(w, -1.5, 1.2, .55, .12, "#626977")


@weapon("sheath_blade", icon="noirm:item/ninjato")
def _(w):
    """A plain black sheath for a straight blade."""
    plain_sheath(w, 3.8, 10.0, 1.05, .12, BLACK, "#626977")


@weapon("sheath_long", icon="noirm:item/nodachi")
def _(w):
    plain_sheath(w, 7.4, 19.9, 1.35, 2.2, RED, GOLD[2])


@weapon("sheath_kusanagi", icon="noirm:item/kusanagi")
def _(w):
    plain_sheath(w, 5.0, 14.6, .95, .45, BLACK, "#23262f")


@weapon("sheath_short", icon="noirm:item/tanto")
def _(w):
    plain_sheath(w, 2.6, 5.8, 1.0, .25, RED, GOLD[2])


def plain_sheath(w, hilt, length, wide, curve, cord, cap):
    top = -hilt * .42
    rows = []
    for t in np.linspace(0, 1, 9):
        x = -curve * t * t + wide * .42
        a = np.linspace(0, 2 * np.pi, 9)[:-1] + np.pi / 8
        k = 1 if t < .97 else .8
        rows.append((top - length * t, [(x + wide * .74 * k * np.cos(s), .44 * k * np.sin(s)) for s in a]))
    c = ("#3b3e49", "#1d1e26", "#111217")

    def lacquer(i):
        def paint(q):
            r = q["raw"]
            r.fill((c[1], c[1], c[2], c[2], c[2], c[2], c[1], c[0])[i])
            r.rect(0, r.h - .5, r.w, .5, cap)
            r.rect(0, 0, r.w, .7, cap)
            r.rect(0, r.h * .78, r.w, .9, cord[1])
            r.rect(0, r.h * .78, r.w, .14, cord[0])
        return paint
    w.loft(rows[::-1], [lacquer(i) for i in range(8)])


@weapon("war_arrow", tilt=0)
def _(w):
    """The war bow's arrow: a metre of the same hard gold thread, a drill for a head."""
    m = GOLD
    w.rod(6.2, -5.4, .2, wound(m, .5, .5, 5), n=6)
    rows = [(-5.0, .34), (-5.6, .62), (-7.0, .44), (-9.4, .03)]
    ring = np.linspace(0, 2 * np.pi, 7)[:-1]
    w.loft([(y, [(r * np.cos(t + y * .5), r * np.sin(t + y * .5)) for t in ring]) for y, r in rows[::-1]], [m[1], m[2], m[0]])
    for i in range(3):
        t = i * 2 * np.pi / 3
        c, z = np.cos(t), np.sin(t)
        for s in (1, -1):
            f = [(.18 * c, 3.6, .18 * z), (1.0 * c, 4.6, 1.0 * z), (1.0 * c, 6.3, 1.0 * z), (.18 * c, 5.9, .18 * z)]
            w.face("w", f if s > 0 else [f[1], f[0], f[3], f[2]], w.solid(m[1 if s > 0 else 2], "raw"))


def ball(w, y, r, m, band=None, cross=False, sides=8):
    """A round clay ball, wound with cord or painted: rows down its height, darker below."""
    a = np.linspace(0, 2 * np.pi, sides + 1)[:-1] + np.pi / sides

    def side(i):
        def paint(q):
            p = q["raw"]
            p.fill(m[1])
            p.rect(0, p.h * .62, p.w, p.h * .38, m[2])
            p.rect(0, p.h * .84, p.w, p.h * .16, m[3])
            if i % 4 == 1:
                p.rect(p.w * .3, p.h * .12, p.w * .3, p.h * .3, m[0])
            if band:
                p.rect(0, p.h * .44, p.w, p.h * .16, band[1])
                p.rect(0, p.h * .56, p.w, p.h * .04, band[3])
            if cross and i % 4 == 2:
                p.rect(p.w * .4, p.h * .08, p.w * .2, p.h * .3, m[4])
                p.rect(p.w * .15, p.h * .17, p.w * .7, p.h * .11, m[4])
        return paint
    rows = [(y - r * np.cos(t), [(max(.12, r * np.sin(t)) * np.cos(s), max(.12, r * np.sin(t)) * np.sin(s)) for s in a]) for t in np.linspace(.05, np.pi - .05, 7)]
    w.loft(rows, [side(i) for i in range(sides)])


@weapon("smoke_bomb", tilt=0)
def _(w):
    """A clay ball packed with powder and wound with black cord, a short fuse on top."""
    ball(w, 0, 1.7, DARKSTEEL)
    for y in (-.7, 0, .7):
        r = (1.7 ** 2 - y * y) ** .5
        w.tube("w", [(r * np.cos(t), y, r * np.sin(t)) for t in np.linspace(0, 2 * np.pi, 13)], .17, tone=BLACK[1], n=5, seg=14)
    w.tube("w", [(0, -1.6, 0), (.15, -2.2, .1), (.6, -2.7, .1)], .16, tone=PAPER[2], n=5, seg=5)


@weapon("flash_bomb", tilt=0)
def _(w):
    """The same ball in white paper with a red belt and a cross: don't look at it."""
    ball(w, 0, 1.7, PAPER, band=RED, cross=True)
    w.tube("w", [(0, -1.6, 0), (-.1, -2.2, .1), (.4, -2.8, .1)], .16, tone=GOLD[1], n=5, seg=5)


@weapon("weapon_scroll", tilt=0)
def _(w):
    """A roll of paper as long as a forearm, black ends, bound in red."""
    def paper(q):
        p = q["raw"]
        p.fill(PAPER[1])
        p.rect(0, 0, p.w * .5, p.h, PAPER[2])
        p.rect(p.w * .8, 0, .1, p.h, PAPER[3])
        for y in (p.h * .1, p.h * .8):
            p.rect(0, y, p.w, p.h * .1, RED[1])
            p.rect(0, y + p.h * .08, p.w, p.h * .02, RED[3])
    w.rod(-3.6, 3.6, 1.15, paper, n=10)
    for a, b in ((-4.6, -3.6), (3.6, 4.6)):
        w.rod(a, b, .75, wood(DARKWOOD, False), n=8)
    for y in (-4.7, 4.5):
        w.rod(y, y + .25, .9, GOLD[2], n=8)
    w.tube("w", [(1.24 * np.cos(t), 0, 1.24 * np.sin(t)) for t in np.linspace(0, 2 * np.pi, 13)], .2, tone=RED[1], n=5, seg=14)
    tassel(w, 1.3, .1, 0, 2.2, RED, 5)


@weapon("ninja_wire", tilt=0)
def _(w):
    """A reel of steel wire too thin to see, with a ring for the finger."""
    for y in (-1.7, 1.5):
        w.rod(y, y + .45, 1.5, wood(WOOD, False), n=10)
    w.rod(-1.5, 1.6, .95, wound(STEEL, .16, .16, 8), n=9)
    ringat(w, 0, 2.9, .75, .16, STEEL[2])
    w.tube("w", [(.9, -.9, .3), (1.9, -.6, .5), (2.6, .6, .3), (2.4, 2.2, .1)], .05, tone=STEEL[0], n=4, seg=9)


@weapon("smith_hammer", tilt=0)
def _(w):
    """Short in the handle and heavy in the head, one face flat and one drawn to an edge."""
    w.rod(-6.2, 4.6, .48, wood(WOOD), n=8)
    w.rod(2.4, 4.7, .56, wound(BLACK, .4, .4, 5), n=8)
    w.box("w", (.5, -6.4, 0), (4.0, 2.4, 2.2), metal(DARKSTEEL), bevel=.3, tone=DARKSTEEL[2])
    w.box("w", (2.7, -6.4, 0), (.8, 2.7, 2.5), metal(STEEL), bevel=.25, tone=STEEL[2])
    w.box("w", (-2.0, -6.4, 0), (1.4, 1.5, 2.0), metal(DARKSTEEL), bevel=.35, tone=DARKSTEEL[2])
    w.box("w", (.2, -7.7, 0), (.8, .5, .8), metal(STEEL), bevel=.1, tone=STEEL[2])
