"""Clan crests for the character creator, the ninja card and the dojo's hanging cloths, in the manner of old family crests: one flat
shape, cut by thin lines. Every one is our own design.

    python3 tools/uigen/gen_crests.py [out folder]

Writes textures/gui/creator/crests.png: 128 x 128 cells, 8 to a row, white on nothing (the screen tints them). First the known clans
in the order of CLANS, then 32 shapes for clans a world makes up (8 kinds, turned 3, 4, 5 or 6 times), then 6 frames to put round
those. client/creator/Crests reads the same order.
"""
import math
import os
import sys

from PIL import Image, ImageDraw

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "../../src/main/resources/assets/noirm/textures/gui/creator")
CELL, S = 128, 6
CLANS = ["uchiha", "senju", "hyuga", "uzumaki", "nara", "akimichi", "yamanaka", "aburame", "inuzuka", "hatake", "sarutobi", "kaguya",
         "hozuki", "yuki", "chinoike", "kurama", "fuma", "iburi", "jugo", "kamizuru", "yotsuki", "kazekage", "kurogane", "shimura",
         "hoshigaki", "might", "funato", "hagoromo", "izuno", "kedoin", "tsuchigumo", "wagarashi", "wasabi"]
KINDS = ["petal", "blade", "drop", "wave", "hook", "diamond", "feather", "flame"]
FOLDS = [3, 4, 5, 6]
FRAMES = ["ring", "double", "hexagon", "scallop", "square", "broken"]


def pol(r, a):
    return r * math.sin(math.radians(a)), -r * math.cos(math.radians(a))


class Crest:
    """Drawn in units: the crest is a circle of radius 1. add() paints, cut() takes away."""

    def __init__(self):
        n = CELL * S
        self.im = Image.new("L", (n, n), 0)
        self.d = ImageDraw.Draw(self.im)
        self.k = n / 2 * 0.93
        self.c = n / 2

    def pt(self, p):
        return self.c + p[0] * self.k, self.c + p[1] * self.k

    def poly(self, pts, v=255):
        self.d.polygon([self.pt(p) for p in pts], fill=v)

    def disc(self, x, y, r, v=255, ry=None):
        ry = ry or r
        a, b = self.pt((x - r, y - ry)), self.pt((x + r, y + ry))
        self.d.ellipse([a, b], fill=v)

    def ring(self, r0, r1, x=0, y=0):
        self.disc(x, y, r1)
        self.disc(x, y, r0, 0)

    def line(self, pts, w, v=255, taper=False):
        n = len(pts)
        left, right = [], []
        for i, p in enumerate(pts):
            a, b = pts[max(0, i - 1)], pts[min(n - 1, i + 1)]
            dx, dy = b[0] - a[0], b[1] - a[1]
            m = math.hypot(dx, dy) or 1
            t = i / max(1, n - 1)
            q = w / 2 * ((1 - t) ** .7 if taper else 1)
            left.append((p[0] - dy / m * q, p[1] + dx / m * q))
            right.append((p[0] + dy / m * q, p[1] - dx / m * q))
        self.poly(left + right[::-1], v)

    def arc(self, r, a0, a1, w, v=255, x=0, y=0, taper=False, r1=None):
        r1 = r if r1 is None else r1
        n = 48
        self.line([(x + pol(r + (r1 - r) * i / n, a0 + (a1 - a0) * i / n)[0], y + pol(r + (r1 - r) * i / n, a0 + (a1 - a0) * i / n)[1]) for i in range(n + 1)], w, v, taper)

    def turned(self, pts, a, v=255, at=(0, 0), k=1.0):
        c, s = math.cos(math.radians(a)), math.sin(math.radians(a))
        self.poly([(at[0] + (x * c - y * s) * k, at[1] + (x * s + y * c) * k) for x, y in pts], v)

    def cell(self):
        return self.im.resize((CELL, CELL), Image.LANCZOS)


def curve(pts, n=14):
    """A smooth closed outline through these points."""
    out = []
    m = len(pts)
    for i in range(m):
        p0, p1, p2, p3 = pts[i - 1], pts[i], pts[(i + 1) % m], pts[(i + 2) % m]
        for j in range(n):
            t = j / n
            out.append(tuple(.5 * (2 * p1[k] + (p2[k] - p0[k]) * t + (2 * p0[k] - 5 * p1[k] + 4 * p2[k] - p3[k]) * t * t + (3 * p1[k] - p0[k] - 3 * p2[k] + p3[k]) * t ** 3) for k in (0, 1)))
    return out


def leaf(r0, r1, w, belly=.5):
    m = r0 + (r1 - r0) * belly
    return curve([(0, -r0), (w * .72, -(r0 + (m - r0) * .55)), (w, -m), (w * .5, -(m + (r1 - m) * .62)), (0, -r1), (-w * .5, -(m + (r1 - m) * .62)), (-w, -m), (-w * .72, -(r0 + (m - r0) * .55))])


def sharp(r0, r1, w, belly=.4):
    m = r0 + (r1 - r0) * belly
    return [(0, -r0), (w, -m), (0, -r1), (-w, -m)]


# ------------------------------------------------------------ the known clans

def uchiha(c):  # a folding fan whose paper burns
    for i in range(9):
        a = -64 + i * 16
        c.turned([(-.04, 0), (.04, 0), (.125, -.86 - .13 * (i % 2)), (0, -1.05 - .1 * (i % 2)), (-.125, -.86 - .13 * (i % 2))], a, at=(0, .62), k=1.12)
    c.arc(.62, -74, 74, .05, 0, y=.62)
    c.arc(.5, -74, 74, .03, 0, y=.62)
    for i in range(8):
        c.line([(0, .62), tuple(q + o for q, o in zip(pol(1.3, -56 + i * 16), (0, .62)))], .022, 0)
    c.disc(0, .66, .16)
    c.disc(0, .66, .07, 0)


def senju(c):  # a tree: crown of three, one trunk, roots
    c.poly([(-.09, .1), (.09, .1), (.13, .62), (.52, .92), (.1, .82), (0, .98), (-.1, .82), (-.52, .92), (-.13, .62)])
    for x, y, r in ((-.44, -.12, .4), (.44, -.12, .4), (0, -.52, .44)):
        c.disc(x, y, r)
    for x, y, r in ((-.44, -.12, .3), (.44, -.12, .3), (0, -.52, .33)):
        c.arc(r, 200, 340, .05, 0, x, y)
        c.arc(r * .55, 200, 340, .05, 0, x, y)
    c.line([(0, .5), (0, -.3)], .05, 0)
    c.line([(0, .18), (-.3, -.02)], .045, 0)
    c.line([(0, .18), (.3, -.02)], .045, 0)


def hyuga(c):  # a still sun: an eye with rays
    for i in range(16):
        c.turned(sharp(.6, 1.0 if i % 2 == 0 else .84, .1, .3), i * 22.5)
    c.ring(.45, .54)
    c.disc(0, 0, .34)
    c.disc(0, 0, .13, 0)


def uzumaki(c):  # three waves chasing each other
    for i in range(3):
        c.arc(.16, i * 120, i * 120 + 235, .36, taper=True, r1=.98)
    c.disc(0, 0, .17)
    c.disc(0, 0, .08, 0)


def nara(c):  # antlers
    for s in (-1, 1):
        c.line(smooth([(s * .07, .82), (s * .16, .4), (s * .5, .12), (s * .66, -.3), (s * .5, -.86)]), .17, taper=True)
        c.line(smooth([(s * .24, .3), (s * .2, -.05), (s * .13, -.42)]), .13, taper=True)
        c.line(smooth([(s * .52, .08), (s * .8, -.02), (s * .96, -.28)]), .13, taper=True)
        c.line(smooth([(s * .64, -.24), (s * .8, -.42), (s * .84, -.7)]), .1, taper=True)
    c.poly(curve([(0, .98), (.17, .8), (.12, .6), (0, .52), (-.12, .6), (-.17, .8)]))


def smooth(pts, n=12):
    out = []
    for i in range(len(pts) - 1):
        p0, p1, p2, p3 = pts[max(0, i - 1)], pts[i], pts[i + 1], pts[min(len(pts) - 1, i + 2)]
        for j in range(n):
            t = j / n
            out.append(tuple(.5 * (2 * p1[k] + (p2[k] - p0[k]) * t + (2 * p0[k] - 5 * p1[k] + 4 * p2[k] - p3[k]) * t * t + (3 * p1[k] - p0[k] - 3 * p2[k] + p3[k]) * t ** 3) for k in (0, 1)))
    return out + [pts[-1]]


def akimichi(c):  # two ears of rice round a full bowl
    for s in (-1, 1):
        for i in range(7):
            a = 180 - s * (18 + i * 22)
            x, y = pol(.78, a)
            c.turned(leaf(-.17, .17, .085), a + s * 118, at=(x, y))
        c.arc(.66, 180 - s * 8, 180 - s * 160, .04)
    c.poly([(-.42, .02), (.42, .02), (.3, .36), (.14, .44), (.14, .5), (-.14, .5), (-.14, .44), (-.3, .36)])
    c.poly(curve([(-.36, -.04), (-.24, -.27), (0, -.38), (.24, -.27), (.36, -.04), (0, -.03)]))


def yamanaka(c):  # a five-petalled flower with a mind of its own
    for i in range(5):
        c.turned(curve([(0, -.2), (.3, -.5), (.33, -.82), (.1, -.96), (0, -.86), (-.1, -.96), (-.33, -.82), (-.3, -.5)]), i * 72)
    for i in range(5):
        c.line([pol(.24, i * 72), pol(.62, i * 72)], .035, 0)
        c.line([pol(.2, i * 72 + 36), pol(.6, i * 72 + 36)], .05, 0)
    c.disc(0, 0, .25, 0)
    c.disc(0, 0, .17)


def aburame(c):  # a beetle seen from above
    c.poly(curve([(0, -.3), (.42, -.2), (.54, .24), (.32, .74), (0, .92), (-.32, .74), (-.54, .24), (-.42, -.2)]))
    c.poly(curve([(0, -.66), (.3, -.56), (.36, -.34), (0, -.38), (-.36, -.34), (-.3, -.56)]))
    c.line([(0, -.24), (0, .9)], .05, 0)
    for s in (-1, 1):
        c.line(smooth([(s * .12, -.62), (s * .22, -.86), (s * .44, -.94)]), .09, taper=True)
        c.line(smooth([(s * .44, -.06), (s * .74, -.24), (s * .8, -.58)]), .09, taper=True)
        c.line(smooth([(s * .5, .24), (s * .82, .24), (s * .97, .02)]), .09, taper=True)
        c.line(smooth([(s * .4, .56), (s * .7, .7), (s * .78, .95)]), .09, taper=True)
        c.disc(s * .24, .1, .075, 0)
        c.disc(s * .21, .44, .055, 0)


def inuzuka(c):  # two fangs closing on a pad
    for s in (-1, 1):
        c.poly(smooth([(s * .16, -.95), (s * .74, -.7), (s * .95, -.1), (s * .7, .52), (s * .2, .95)]) + smooth([(s * .42, .44), (s * .5, .02), (s * .38, -.38), (s * .16, -.62)]))
    c.poly(curve([(0, -.16), (.2, .02), (.24, .24), (0, .2), (-.24, .24), (-.2, .02)]))
    for x, y in ((-.21, -.17), (0, -.34), (.21, -.17)):
        c.disc(x, y, .085, ry=.11)


def hatake(c):  # a sown field and what grows in it
    c.poly([(0, .98), (.62, .36), (0, -.02), (-.62, .36)])
    c.line([(-.34, .06), (.34, .74)], .05, 0)
    c.line([(.34, .06), (-.34, .74)], .05, 0)
    c.line([(0, .02), (0, -.9)], .06)
    for i, y in enumerate((-.12, -.36, -.6)):
        for s in (-1, 1):
            c.poly(curve([(0, y), (s * .22, y - .13), (s * (.62 - i * .12), y - .12), (s * (.46 - i * .1), y + .1), (s * .2, y + .1)]))
    c.turned(leaf(0, .34, .1), 0, at=(0, -.66))


def sarutobi(c):  # a leap: three flames round a ball
    for i in range(3):
        c.turned(curve([(0, -.34), (.34, -.42), (.52, -.74), (.3, -.7), (.26, -1.0), (0, -.82), (-.2, -.62)]), i * 120)
    c.disc(0, 0, .27)
    c.arc(.15, 20, 200, .05, 0)


def bone(c, a):
    c.turned([(-.07, .62), (.07, .62), (.07, -.62), (-.07, -.62)], a)
    for y in (-.68, .68):
        for x in (-.1, .1):
            p = (x * math.cos(math.radians(a)) - y * math.sin(math.radians(a)), x * math.sin(math.radians(a)) + y * math.cos(math.radians(a)))
            c.disc(p[0], p[1], .135)


def kaguya(c):  # bones, crossed under a new moon
    bone(c, 45)
    c.line([pol(.3, 135), pol(.3, 315)], .27, 0)
    bone(c, -45)
    c.disc(0, -.66, .24)
    c.disc(0, -.76, .2, 0)
    c.disc(0, .68, .1)


def hozuki(c):  # three drops falling together
    for i, (x, y, k) in enumerate(((0, -.36, 1.0), (-.47, .42, .86), (.47, .42, .86))):
        c.poly([(x + a * k, y + b * k) for a, b in curve([(0, -.62), (.1, -.3), (.33, .05), (.27, .36), (0, .48), (-.27, .36), (-.33, .05), (-.1, -.3)])])
        c.arc(.2 * k, 95, 200, .055, 0, x, y + .13 * k)


def yuki(c):  # ice
    for i in range(6):
        c.turned([(-.045, 0), (.045, 0), (.045, -.9), (0, -1), (-.045, -.9)], i * 60)
        for r, n in ((.4, .28), (.64, .22)):
            for s in (-1, 1):
                x, y = pol(r, i * 60)
                q = pol(n, i * 60 + s * 52)
                c.line([(x, y), (x + q[0], y + q[1])], .07)
    c.poly([pol(.2, i * 60 + 30) for i in range(6)], 0)
    c.poly([pol(.13, i * 60 + 30) for i in range(6)])


def chinoike(c):  # a drop over a still pond
    c.poly(curve([(0, -.98), (.12, -.6), (.32, -.28), (.22, .02), (0, .1), (-.22, .02), (-.32, -.28), (-.12, -.6)]))
    c.arc(.16, 90, 190, .05, 0, 0, -.17)
    for i, (w, y) in enumerate(((.95, .34), (.72, .58), (.42, .8))):
        c.poly(curve([(-w, y), (-w * .4, y - .08), (w * .4, y - .08), (w, y), (w * .4, y + .08), (-w * .4, y + .08)]))


def kurama(c):  # half a face smiling, half a face not there
    face = curve([(0, -.9), (.5, -.78), (.66, -.2), (.44, .5), (0, .95), (-.44, .5), (-.66, -.2), (-.5, -.78)])
    c.poly(face)
    c.poly([(0, -1), (1, -1), (1, 1), (0, 1)], 0)
    c.line([p for p in face if p[0] >= -.001], .06)
    c.poly(curve([(-.46, -.2), (-.28, -.34), (-.1, -.2), (-.28, -.13)]), 0)
    c.poly(curve([(.46, -.2), (.28, -.34), (.1, -.2), (.28, -.13)]))
    c.line(smooth([(-.32, .28), (-.16, .42), (0, .44)]), .07, 0)
    c.line(smooth([(0, .44), (.14, .46), (.3, .58)]), .07)


def fuma(c):  # a great shuriken
    for i in range(4):
        c.turned([(-.1, -.12), (.22, -.24), (.4, -.52), (.06, -1.0), (-.1, -.6)], i * 90)
        c.turned([(.08, -.3), (.2, -.48), (.08, -.72)], i * 90, 0)
    c.disc(0, 0, .22)
    c.disc(0, 0, .11, 0)


def iburi(c):  # smoke that holds a shape
    for s, x, y in ((1, -.3, .1), (-1, .3, .1), (1, 0, -.42)):
        c.arc(.36, 0, 300 * s, .15, 255, x, y, True, .06)
    c.poly(smooth([(-.75, .55), (-.3, .44), (.2, .58), (.75, .48)]) + smooth([(.7, .66), (.2, .76), (-.3, .62), (-.7, .72)]))
    c.poly(smooth([(-.5, .82), (0, .78), (.5, .84)]) + smooth([(.4, .95), (0, .9), (-.4, .96)]))


def jugo(c):  # a small bird on a scaled ring
    for i in range(12):
        c.turned(curve([(0, -.7), (.15, -.78), (.14, -.94), (0, -1.0), (-.14, -.94), (-.15, -.78)]), i * 30)
    c.poly(smooth([(-.5, .02), (-.3, -.22), (-.06, -.18), (.12, -.38), (.34, -.34)]) + [(.52, -.24)] + smooth([(.36, -.18), (.32, .12), (.02, .34), (-.24, .26)]) + [(-.52, .46), (-.42, .18)])
    c.disc(.26, -.24, .04, 0)
    c.line(smooth([(-.24, -.02), (-.02, .12), (.16, -.02)]), .05, 0)


def kamizuru(c):  # honeycomb, and who lives there
    for i in range(6):
        x, y = pol(.62, i * 60)
        c.poly([(x + pol(.33, k * 60 + 30)[0], y + pol(.33, k * 60 + 30)[1]) for k in range(6)])
        c.poly([(x + pol(.22, k * 60 + 30)[0], y + pol(.22, k * 60 + 30)[1]) for k in range(6)], 0)
    c.poly([pol(.32, k * 60 + 30) for k in range(6)])
    c.line([(-.24, -.02), (.24, -.02)], .06, 0)
    c.line([(-.2, .12), (.2, .12)], .06, 0)


def bolt(c, a, r0, r1, w):
    m = (r0 + r1) / 2
    c.turned([(-w * .2, -r0), (w, -m - .02), (w * .3, -m - .04), (w * .5, -r1), (-w, -m + .04), (-w * .25, -m + .06)], a)


def yotsuki(c):  # a ring of thunder drums and one bolt
    for i in range(8):
        x, y = pol(.76, i * 45 + 22.5)
        c.disc(x, y, .22)
        c.disc(x, y, .145, 0)
        c.disc(x, y, .07)
    c.poly([(.12, -.56), (-.3, .08), (-.05, .06), (-.14, .56), (.3, -.1), (.05, -.08)])


def kazekage(c):  # dunes under a hard sun
    c.disc(0, -.3, .4)
    for i in range(9):
        c.turned(sharp(.48, .66, .05), -80 + i * 20, at=(0, -.3))
    c.poly(smooth([(-.98, .2), (-.5, -.02), (0, .16), (.5, .0), (.98, .24)]) + [(.9, .44)] + smooth([(.4, .26), (0, .42), (-.5, .24), (-.9, .42)]))
    c.poly(smooth([(-.82, .56), (-.36, .4), (.1, .56), (.5, .42), (.84, .54)]) + [(.62, .78)] + smooth([(.3, .66), (0, .78), (-.36, .62), (-.62, .76)]))
    c.poly(smooth([(-.44, .9), (0, .8), (.44, .9)]) + [(0, 1.0)])


def kurogane(c):  # hammer and sparks
    c.turned([(-.07, .9), (.07, .9), (.07, -.2), (-.07, -.2)], 38, at=(-.02, .1))
    c.turned([(-.42, -.2), (.34, -.2), (.46, -.36), (.34, -.54), (-.42, -.54)], 38, at=(-.02, .1))
    c.turned([(-.3, -.2), (-.24, -.2), (-.24, -.54), (-.3, -.54)], 38, 0, at=(-.02, .1))
    for a, r in ((-75, .9), (-50, .98), (-25, .92), (-98, .82)):
        c.turned(sharp(.52, r, .06), a)
    c.disc(-.62, .62, .1)
    c.disc(-.36, .84, .06)


def shimura(c):  # roots, below a line nobody sees under
    c.poly([(-.95, -.3), (.95, -.3), (.95, -.18), (-.95, -.18)])
    c.poly(curve([(0, -.95), (.2, -.66), (.1, -.36), (-.1, -.36), (-.2, -.66)]))
    for x, k in ((0, 1.1), (-.3, .8), (.3, .8), (-.6, .5), (.6, .5)):
        s = -1 if x < 0 else 1
        c.line(smooth([(x * .55, -.2), (x * .9, .1 * k), (x + s * .1 * (x != 0), .5 * k), (x * 1.35, .98 * k)]), .14, taper=True)


def hoshigaki(c):  # jaws
    c.ring(.62, .8)
    for i in range(14):
        a = i * 360 / 14
        c.turned([(-.12, -.66), (.12, -.66), (0, -.3)], a)
    c.poly(curve([(.02, -.24), (.2, .06), (.16, .22), (-.18, .22), (-.06, .02)]))
    for s in (-1, 1):
        c.turned([(-.1, -.78), (.1, -.78), (0, -1.0)], s * 90)


def might(c):  # eight gates, seven open
    for i in range(8):
        a = i * 45 + 22.5
        c.arc(.84, a - 17, a + 17, .2)
        if i != 7:
            c.arc(.84, a - 5, a + 5, .21, 0)
    c.poly(curve([(-.34, -.3), (0, -.42), (.34, -.3), (.4, .1), (.2, .44), (-.22, .44), (-.4, .1)]))
    for x in (-.17, .02, .2):
        c.line([(x, -.34), (x, .02)], .035, 0)
    c.line(smooth([(-.36, .06), (-.05, .02), (.14, .16)]), .05, 0)


def funato(c):  # a sail and the sea
    c.poly(smooth([(-.02, -.92), (.4, -.5), (.5, .12)]) + [(-.02, .12)])
    c.poly(smooth([(-.1, -.7), (-.34, -.3), (-.46, .12)]) + [(-.1, .12)])
    c.poly(smooth([(-.8, .22), (-.3, .3), (.3, .3), (.8, .2)]) + [(.5, .56), (-.5, .56)])
    for y, w in ((.68, .92), (.88, .6)):
        c.line(smooth([(-w, y), (-w * .5, y + .07), (0, y), (w * .5, y + .07), (w, y)]), .08)


def hagoromo(c):  # a robe of feathers, spread
    for s in (-1, 1):
        for i in range(6):
            c.turned(leaf(.2, .98 - i * .06, .1, .62), s * (28 + i * 26), at=(0, .12))
    c.poly(curve([(0, -.86), (.13, -.6), (.1, .4), (0, .95), (-.1, .4), (-.13, -.6)]))
    c.disc(0, -.2, .05, 0)


def izuno(c):  # a cat that doesn't blink
    c.poly([(-.78, -.86), (-.3, -.52), (.3, -.52), (.78, -.86), (.8, .05), (.44, .66), (0, .88), (-.44, .66), (-.8, .05)])
    for s in (-1, 1):
        c.poly(curve([(s * .16, .06), (s * .36, -.14), (s * .62, -.12), (s * .42, .12)]), 0)
        c.line([(s * .39, -.12), (s * .39, .1)], .05)
        c.line([(s * .24, .42), (s * .7, .34)], .035, 0)
        c.line([(s * .22, .5), (s * .6, .56)], .035, 0)
    c.poly([(-.1, .3), (.1, .3), (0, .42)], 0)


def kedoin(c):  # stairs that go round
    for i in range(3):
        a = i * 120
        c.turned([(-.62, -.2), (.3, -.2), (.3, -.56), (-.2, -.56), (.14, -.98), (.62, -.32), (.62, .04), (-.44, .04)], a, k=.92)
        c.line([pol(.32, a + 40), pol(.86, a + 62)], .05, 0)
    c.poly([pol(.2, k * 120) for k in range(3)], 0)


def tsuchigumo(c):  # a spider in the ground
    c.disc(0, .22, .34, ry=.4)
    c.disc(0, -.3, .2)
    for s in (-1, 1):
        for a, b, d in (((.16, -.32), (.5, -.62), (.44, -.98)), ((.2, -.22), (.7, -.4), (.94, -.6)), ((.24, .02), (.72, .06), (.95, .34)), ((.24, .22), (.56, .46), (.6, .95))):
            c.line(smooth([(s * a[0], a[1]), (s * b[0], b[1]), (s * d[0], d[1])]), .1, taper=True)
    c.poly([(0, .06), (.12, .22), (0, .4), (-.12, .22)], 0)


def wagarashi(c):  # a seed about to be hot
    for i in range(4):
        c.turned(curve([(0, -.16), (.26, -.36), (.3, -.7), (0, -.98), (-.3, -.7), (-.26, -.36)]), i * 90 + 45)
        c.disc(*pol(.6, i * 90 + 45), .12, 0)
    c.disc(0, 0, .16)
    for i in range(4):
        c.turned(sharp(.3, .62, .06), i * 90)


def wasabi(c):  # three round leaves on one stem
    for a in (0, -118, 118):
        x, y = pol(.5, a)
        c.poly(curve([(x + pol(.42, a)[0], y + pol(.42, a)[1]), (x + pol(.45, a + 62)[0], y + pol(.45, a + 62)[1]), (x + pol(.38, a + 130)[0], y + pol(.38, a + 130)[1]),
                      (x + pol(.16, a + 180)[0], y + pol(.16, a + 180)[1]), (x + pol(.38, a - 130)[0], y + pol(.38, a - 130)[1]), (x + pol(.45, a - 62)[0], y + pol(.45, a - 62)[1])]))
        for q in (-34, 0, 34):
            o = pol(.36, a + q)
            c.line([(x - pol(.12, a)[0], y - pol(.12, a)[1]), (x + o[0], y + o[1])], .035, 0)
    c.line([(0, .02), (0, .98)], .09)


# ------------------------------------------------------------ for clans a world makes up

def made_up(c, kind, n):
    wide = {3: 1.25, 4: 1.05, 5: .9, 6: .78, 7: .7}[n]
    for i in range(n):
        a = i * 360 / n
        if kind == "petal":
            c.turned(curve([(0, -.16), (.24 * wide, -.4), (.3 * wide, -.72), (.09, -.92), (0, -.84), (-.09, -.92), (-.3 * wide, -.72), (-.24 * wide, -.4)]), a)
            c.line([pol(.3, a), pol(.6, a)], .04, 0)
        elif kind == "blade":
            c.turned([(0, -.12), (.17 * wide, -.4), (.05, -.96), (-.05, -.96), (-.17 * wide, -.4)], a)
            c.line([pol(.24, a), pol(.84, a)], .035, 0)
        elif kind == "drop":
            c.turned(curve([(0, -.14), (.1, -.36), (.27 * wide, -.66), (.16 * wide, -.9), (0, -.95), (-.16 * wide, -.9), (-.27 * wide, -.66), (-.1, -.36)]), a)
            c.disc(*pol(.7, a), .1, 0)
        elif kind == "wave":
            c.arc(.2, a, a + 210 - n * 8, .3 * wide, taper=True, r1=.95)
        elif kind == "hook":
            c.turned(smooth([(0, -.12), (.1, -.5), (.02, -.9)]) + smooth([(.36 * wide, -.86), (.56 * wide, -.62), (.5 * wide, -.4)]) + smooth([(.36 * wide, -.6), (.22, -.68), (.24, -.4), (.14, -.12)]), a)
        elif kind == "diamond":
            c.turned([(0, -.2), (.25 * wide, -.56), (0, -.94), (-.25 * wide, -.56)], a)
            c.turned([(0, -.42), (.1 * wide, -.56), (0, -.7), (-.1 * wide, -.56)], a, 0)
        elif kind == "feather":
            c.turned(leaf(.14, .96, .22 * wide, .6), a)
            c.line([pol(.1, a), pol(.86, a)], .035, 0)
            for q in (.4, .56, .72):
                for s in (-1, 1):
                    x, y = pol(q, a)
                    o = pol(.24, a + s * 50)
                    c.line([(x, y), (x + o[0], y + o[1])], .03, 0)
        else:
            c.turned(curve([(-.05, -.14), (.26 * wide, -.34), (.3 * wide, -.62), (.1, -.62), (.14, -.98), (-.14, -.72), (-.28 * wide, -.42)]), a)
    if kind not in ("wave",):
        c.disc(0, 0, .13)


def frame(c, kind):
    if kind == "ring":
        c.ring(.9, .99)
    elif kind == "hexagon":
        c.poly([pol(1.02, i * 60) for i in range(6)])
        c.poly([pol(.92, i * 60) for i in range(6)], 0)
    elif kind == "scallop":
        for i in range(12):
            c.disc(*pol(.86, i * 30), .17)
        c.disc(0, 0, .88, 0)
    elif kind == "square":
        c.poly([(-.94, -.94), (.94, -.94), (.94, .94), (-.94, .94)])
        c.poly([(-.85, -.85), (.85, -.85), (.85, .85), (-.85, .85)], 0)
    else:
        for i in range(4):
            c.arc(.94, i * 90 + 8, i * 90 + 82, .09)


def main():
    out = sys.argv[1] if len(sys.argv) > 1 else OUT
    os.makedirs(out, exist_ok=True)
    cells = []
    for name in CLANS:
        c = Crest()
        globals()[name](c)
        cells.append(c.cell())
    for kind in KINDS:
        for n in FOLDS:
            c = Crest()
            made_up(c, kind, 7 if (kind, n) == ("hook", 4) else n)  # (four hooks would make a shape nobody wants)
            cells.append(c.cell())
    for kind in FRAMES:
        c = Crest()
        if kind == "double":
            c.ring(.94, 1.0)
            inner = Crest()
            inner.ring(.84, .89)
            cells.append(Image.composite(c.cell(), inner.cell(), c.cell()))
            continue
        frame(c, kind)
        cells.append(c.cell())
    rows = (len(cells) + 7) // 8
    sheet = Image.new("LA", (CELL * 8, CELL * rows), (255, 0))
    for i, m in enumerate(cells):
        tile = Image.new("LA", (CELL, CELL), (255, 0))
        tile.putalpha(m)
        sheet.paste(tile, (i % 8 * CELL, i // 8 * CELL))
    sheet.convert("RGBA").save(os.path.join(out, "crests.png"))
    print(len(cells), "crests,", rows, "rows")


if __name__ == "__main__":
    main()
