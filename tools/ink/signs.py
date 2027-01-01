"""Hand-drawn pictures for the jutsu that have nothing of their own to show (an eye's power, a pill, a seal, a pack of insects): flat
shapes in three tones with the light from the upper left, like the drawn jutsu. icons.py puts the ink line and the paper on.

Everything is drawn in a field of 100 x 100; SIGNS says which jutsu gets what."""
import math, random
from PIL import Image, ImageChops, ImageDraw

K = 5


def rgb(c):
    return (c >> 16 & 255, c >> 8 & 255, c & 255)


def lerp(a, b, t):
    return tuple(round(x + (y - x) * t) for x, y in zip(a, b))


def tones(c):
    c = rgb(c)
    return lerp(c, (255, 255, 255), .55), c, lerp(c, (16, 6, 30), .48)


SKIN, WHITE, GREY, BLACK = tones(0xE8B088), (rgb(0xFFFFFF), rgb(0xE6EAF2), rgb(0x9AA4BC)), tones(0x8A90A0), (rgb(0x6A6478), rgb(0x2C2834), rgb(0x121016))
RED, BLUE, GREEN, GOLD, PURPLE = tones(0xD2302C), tones(0x3C9BFF), tones(0x4CBE5A), tones(0xF0B030), tones(0x8A48C8)
BROWN, LEAF, STEEL, BUG, BONE = tones(0x8A5A34), tones(0x5C9A3C), tones(0xB8C4D6), (rgb(0x9A7CC0), rgb(0x3E3050), rgb(0x1A1424)), tones(0xEFE3C8)
SNAKE, HAWK, TEAL, PINK, SAND = tones(0xD8DCCB), tones(0xA8743C), tones(0x5CD8B8), tones(0xF07AA0), tones(0xC8A868)


def smooth(pts, n=10, closed=True):
    out, m = [], len(pts)
    for i in range(m if closed else m - 1):
        a, b, c, d = (pts[j % m] if closed else pts[max(0, min(m - 1, j))] for j in (i - 1, i, i + 1, i + 2))
        for k in range(n):
            t = k / n
            out.append(tuple(.5 * (2 * b[q] + (c[q] - a[q]) * t + (2 * a[q] - 5 * b[q] + 4 * c[q] - d[q]) * t * t + (3 * b[q] - a[q] - 3 * c[q] + d[q]) * t ** 3) for q in (0, 1)))
    return out if closed else out + [pts[-1]]


class Page:
    def __init__(self):
        self.im = Image.new('RGBA', (100 * K, 100 * K))
        self.place = [(0, 0, 1, 0, 1)]

    def to(self, x, y, s=1, turn=0, flip=1):
        """A pen whose 0,0 is at x,y, its measure s, turned (degrees)."""
        p = Page.__new__(Page)
        p.im, p.place = self.im, self.place + [(x, y, s, math.radians(turn), flip)]
        return p

    def put(self, q):
        x, y = q
        for cx, cy, s, a, f in reversed(self.place):
            x, y = x * s * f, y * s
            x, y = cx + x * math.cos(a) - y * math.sin(a), cy + x * math.sin(a) + y * math.cos(a)
        return x * K, y * K

    def mask(self, pts):
        m = Image.new('L', self.im.size)
        ImageDraw.Draw(m).polygon([self.put(q) for q in pts], fill=255)
        return m

    def lay(self, mask, color):
        self.im.paste(color + (255,), (0, 0), mask)

    def form(self, pts, t, round_=True, light=5, ink=True):
        """A shape in three tones."""
        pts = smooth(pts) if round_ else pts
        m = self.mask(pts)
        if ink:
            self.lay(grow(m, 1.6), (12, 8, 16))
        self.lay(m, t[1])
        d = round(light * K * .8)
        self.lay(ImageChops.subtract(m, shift(m, -d, -d)), t[2])
        self.lay(ImageChops.subtract(m, ImageChops.lighter(shift(m, d * 2 // 3, d * 2 // 3), ImageChops.invert(shift(m, -d, -d)))), t[0])
        return self

    def flat(self, pts, c, round_=False):
        self.lay(self.mask(smooth(pts) if round_ else pts), c if isinstance(c, tuple) else rgb(c))
        return self

    def ball(self, x, y, r, t, light=None, ry=None, ink=True):
        return self.form([(x + r * math.cos(a / 16 * math.tau), y + (ry or r) * math.sin(a / 16 * math.tau)) for a in range(16)], t, False, light if light is not None else r * .4, ink)

    def dot(self, x, y, r, c, ry=None):
        return self.flat([(x + r * math.cos(a / 20 * math.tau), y + (ry or r) * math.sin(a / 20 * math.tau)) for a in range(20)], c)

    def ring(self, x, y, r, w, c, a=0, b=360, ry=None):
        n = 40
        k = (ry or r) / r
        o = [(x + math.cos(math.radians(a + (b - a) * i / n)) * (r + w / 2), y + k * math.sin(math.radians(a + (b - a) * i / n)) * (r + w / 2)) for i in range(n + 1)]
        i_ = [(x + math.cos(math.radians(a + (b - a) * i / n)) * (r - w / 2), y + k * math.sin(math.radians(a + (b - a) * i / n)) * (r - w / 2)) for i in range(n, -1, -1)]
        return self.flat(o + i_, c)

    def stroke(self, pts, w, c, end=None, ink=False):
        """A brush stroke, w wide at its start and end (default a point) at its end."""
        q = smooth(pts, 8, False) if len(pts) > 2 else [lerpp(pts[0], pts[1], i / 12) for i in range(13)]
        end = 0.4 if end is None else end
        l, r = [], []
        for i, p in enumerate(q):
            a, b = q[max(0, i - 1)], q[min(len(q) - 1, i + 1)]
            n = math.hypot(b[0] - a[0], b[1] - a[1]) or 1
            k = (w + (end - w) * i / (len(q) - 1)) / 2
            dx, dy = (b[1] - a[1]) / n * k, -(b[0] - a[0]) / n * k
            l.append((p[0] + dx, p[1] + dy))
            r.append((p[0] - dx, p[1] - dy))
        if isinstance(c[0], tuple):
            return self.form(l + r[::-1], c, False, w * .22, True)
        if ink:
            self.lay(grow(self.mask(l + r[::-1]), 1.6), (12, 8, 16))
        return self.flat(l + r[::-1], c)


def lerpp(a, b, t):
    return a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t


def shift(m, x, y):
    return ImageChops.offset(m, x, y)


def grow(m, by):
    from PIL import ImageFilter
    return m.filter(ImageFilter.MaxFilter(int(by * K) | 1))


# ------------------------------------------------------------------ the things

def bug(p, t=BUG, wings=False, eye=RED[1]):
    for s in (-1, 1):
        for i, (y, a) in enumerate(((-8, -14), (2, 0), (12, 16))):
            p.stroke([(6 * s, y), (20 * s, y + a * .5 - 4), (27 * s, y + a + 5)], 3.4, BLACK[2], 1.4)
        p.stroke([(3 * s, -22), (9 * s, -32), (3 * s, -36)], 3.6, BLACK[2], 1)
    if wings:
        for s in (-1, 1):
            p.form([(3 * s, -6), (24 * s, -2), (30 * s, 16), (16 * s, 24)], WHITE)
    p.ball(0, -18, 8, t)
    p.form([(0, -12), (13, -4), (14, 12), (0, 28), (-14, 12), (-13, -4)], t)
    p.stroke([(0, -11), (0, 26)], 1.8, t[2], 1)
    for s in (-1, 1):
        p.dot(4.5 * s, -20, 2, eye)


def swarm(p, n, seed, where, s=.3, t=BUG):
    r = random.Random(seed)
    for i in range(n):
        x, y = where(r, i / n)
        bug(p.to(x, y, s * r.uniform(.75, 1.25), r.uniform(0, 360)), t)


def hand(p, t=SKIN, spread=1):
    """An open palm, its wrist down."""
    for x, a, l in ((-13, -14, 30), (-4.5, -4, 36), (4.5, 5, 34), (13, 15, 27)):
        q = p.to(x, -6, 1, a * spread)
        q.form([(-4, 2), (-4, -l + 4), (0, -l), (4, -l + 4), (4, 2)], t, True, 3)
    p.to(-17, 14, 1, -52).form([(-5, 4), (-5, -18), (0, -23), (5, -18), (5, 6)], t, True, 3)
    p.form([(-18, -8), (0, -11), (18, -8), (18, 14), (11, 26), (11, 40), (-11, 40), (-11, 26), (-18, 14)], t)


def fist(p, t=SKIN):
    p.form([(-20, -14), (-8, -20), (12, -19), (22, -10), (22, 10), (12, 20), (-12, 20), (-22, 8)], t)
    for x in (-9, 1, 11):
        p.stroke([(x, -18), (x + 1, 0)], 2.2, t[2], 1)
    p.form([(-18, 2), (8, 0), (10, 8), (-14, 12)], t, True, 3)


def arm(p, t=SKIN):
    """A bent arm, its muscle up."""
    p.form([(-34, 30), (-36, 12), (-16, -2), (-2, -8), (14, 2), (16, -26), (32, -28), (34, 10), (22, 30), (-4, 34)], t)
    fist(p.to(24, -32, .62), t)


def man(p, t=BLACK, eyes=None, arms=True):
    """A figure as the game has them, from the front."""
    p.form([(-9, 18), (-1, 18), (-1, 44), (-9, 44)], t, False, 2)
    p.form([(1, 18), (9, 18), (9, 44), (1, 44)], t, False, 2)
    if arms:
        for s in (-1, 1):
            p.form([(9 * s, -10), (17 * s, -8), (18 * s, 17), (10 * s, 17)], t, False, 2)
    p.form([(-10, -10), (10, -10), (10, 19), (-10, 19)], t, False, 3)
    p.form([(-10, -32), (10, -32), (10, -12), (-10, -12)], t, False, 3)
    if eyes:
        for s in (-1, 1):
            p.flat([(3 * s, -23), (8 * s, -24), (8 * s, -20), (3 * s, -20)], eyes)


def eye(p, iris, draw, white=WHITE):
    p.form([(-44, 2), (-24, -20), (4, -27), (30, -14), (44, 6), (20, 21), (-10, 23), (-30, 16)], white)
    p.ball(0, -2, 21, iris, 6)
    draw(p.to(0, -2))
    p.stroke([(-46, 4), (-25, -21), (4, -29), (31, -16), (47, 8)], 5, BLACK[2], 3)


def tomoe(p, r=12, s=1, n=3, c=BLACK[2], turn=0):
    for i in range(n):
        q = p.to(0, 0, 1, turn + i * 360 / n).to(0, -r, s)
        q.dot(0, 0, 4.2, c)
        q.stroke([(-3.6, -1), (-3, -7), (4, -9)], 4.4, c, .5)


def pupil(p):
    p.dot(0, 0, 5, BLACK[2])


def pinwheel(p, n=3, c=BLACK[2], r=18, bend=34):
    for i in range(n):
        q = p.to(0, 0, 1, i * 360 / n)
        q.flat([(0, 0), (-7, -r * .5), (-2, -r), (6, -r * .95), (3, -r * .5), (7, -2)], c, True)
    p.dot(0, 0, 5.5, c)


def swirl(p, c, r=40, arms=2, turns=1.4, w=9, back=None):
    if back:
        p.ball(0, 0, r, back)
    for a in range(arms):
        pts = []
        for i in range(26):
            k = i / 25
            g = a * math.tau / arms + k * turns * math.tau
            pts.append((math.cos(g) * r * .96 * (1 - k), math.sin(g) * r * .96 * (1 - k)))
        p.stroke(pts, w, c, 2)


def snake(p, t=SNAKE, long=True):
    """A head striking to the right, its body behind."""
    if long:
        p.stroke([(-52, 34), (-34, 10), (-22, 30), (-4, 22), (-6, 0), (8, -4)], 17, t, 13)
    p.form([(-4, -12), (16, -18), (38, -8), (44, -2), (20, 0), (40, 10), (30, 15), (8, 13), (-6, 6)], t)
    p.flat([(18, 0), (42, -1), (38, 9)], rgb(0x8A1C30))
    p.flat([(33, -2), (36, -2), (34, 6)], (255, 255, 255))
    p.flat([(13, -11), (22, -10), (17, -6)], GOLD[1])
    p.stroke([(28, 4), (44, 6), (52, 2)], 2.4, RED[1], 1)


def dog(p, t=WHITE, eye_=BLACK[2], lion=None):
    """A hound's head from the side, looking right."""
    if lion:
        for i in range(11):
            a = math.radians(70 + i * 24)
            p.form([(math.cos(a - .25) * 18 - 4, math.sin(a - .25) * 18), (math.cos(a) * 40 - 6, math.sin(a) * 38), (math.cos(a + .25) * 18 - 4, math.sin(a + .25) * 18)], lion, False, 3)
    else:
        p.form([(-18, -14), (-22, -40), (-4, -24)], t, False)
    p.form([(-26, 22), (-26, -6), (-12, -24), (8, -22), (18, -10), (38, -4), (40, 4), (22, 8), (34, 16), (16, 20), (4, 30)], t)
    p.stroke([(40, 5), (24, 8), (12, 7)], 2.6, BLACK[2], 1)
    p.dot(38, -2, 3.6, BLACK[2])
    p.flat([(6, -11), (16, -8), (8, -6)], eye_)
    for x in (24, 31):
        p.flat([(x, 7), (x + 4, 7), (x + 2, 12)], (255, 255, 255))


def bird(p, t=HAWK):
    p.form([(-6, 2), (-26, -34), (-50, -30), (-40, -20), (-46, -10), (-34, -6), (-36, 6), (-12, 14)], t)
    p.form([(6, 2), (26, -34), (50, -30), (40, -20), (46, -10), (34, -6), (36, 6), (12, 14)], t)
    p.form([(0, -16), (8, -6), (8, 16), (12, 36), (0, 30), (-12, 36), (-8, 16), (-8, -6)], t)
    p.flat([(-3, -14), (3, -14), (0, -5)], GOLD[1])


def pill(p, t):
    p.ball(0, 0, 25, t)
    p.dot(-9, -10, 5, lerp(t[0], (255, 255, 255), .7))
    for i in range(6):
        a = math.radians(i * 60 + 15)
        p.stroke([(math.cos(a) * 33, math.sin(a) * 33), (math.cos(a) * 46, math.sin(a) * 46)], 5, t[0], 1)


def flames(p, t, n=5, w=34, h=52, seed=1):
    r = random.Random(seed)
    for i in range(n):
        x = (i / (n - 1) - .5) * 2 * w
        k = (1 - .5 * abs(x) / w) * r.uniform(.8, 1.1) * h
        p.form([(x - 9, 0), (x - 7, -k * .45), (x + 2, -k), (x + 6, -k * .5), (x + 9, 0)], t, True, 4)


def bolt(p, pts, w=7, c=None):
    c = c or tones(0x66C8FF)
    out = Page.__new__(Page)
    out.im, out.place = p.im, p.place
    l = [(x - w / 2, y) for x, y in pts]
    r = [(x + w / 2, y) for x, y in pts[::-1]]
    l[-1] = r[0] = pts[-1]
    out.lay(grow(out.mask(l + r), 3.4), c[1])
    out.flat(l + r, (255, 255, 255))


def seal(p, c, r=40, n=8):
    p.ring(0, 0, r, 4, c)
    p.ring(0, 0, r * .62, 3, c)
    for i in range(n):
        q = p.to(0, 0, 1, i * 360 / n)
        q.stroke([(-4, -r * .9), (3, -r * .72)], 4, c, 2)
        q.stroke([(4, -r * .88), (-3, -r * .74)], 3, c, 1)


def orb(p, c=BLUE, r=30):
    p.ball(0, 0, r, c)
    swirl(p, (255, 255, 255), r * .92, 3, .8, r * .2)
    p.dot(0, 0, r * .26, (255, 255, 255))


def cloud(p, t, s=1):
    for x, y, r in ((-24, 6, 15), (22, 8, 16), (-8, -8, 18), (10, -4, 17), (0, 12, 16)):
        p.ball(x * s, y * s, r * s, t, ink=False)


def kunai(p, t=STEEL):
    p.ring(0, 42, 6, 4, t[1])
    p.form([(-3, 34), (3, 34), (3, 12), (-3, 12)], BROWN, False, 2)
    p.form([(0, -46), (11, 4), (0, 13), (-11, 4)], t, False)
    p.stroke([(0, -44), (0, 12)], 2, t[2], 2)


def sword(p, t=STEEL, grip=PURPLE):
    p.form([(-3, 24), (-3, -44), (0, -50), (4, -42), (4, 24)], t, False, 2)
    p.form([(-10, 23), (10, 23), (10, 28), (-10, 28)], GOLD, False, 2)
    p.form([(-3.4, 28), (3.4, 28), (3.4, 48), (-3.4, 48)], grip, False, 2)


def jar(p, t, inside):
    p.form([(-16, -30), (16, -30), (17, -22), (27, -8), (27, 24), (16, 36), (-16, 36), (-27, 24), (-27, -8), (-17, -22)], t)
    p.form([(-20, 0), (20, 0), (21, 20), (12, 29), (-12, 29), (-21, 20)], inside)
    p.form([(-19, -38), (19, -38), (19, -30), (-19, -30)], BROWN, False, 2)


def log(p):
    p.form([(-34, -12), (30, -12), (30, 14), (-34, 14)], BROWN, False)
    p.form([(4, -12), (10, -30), (19, -28), (18, -12)], BROWN, False, 3)
    p.ball(30, 1, 9, BONE, 2, 13)
    p.ring(30, 1, 5, 1.6, BROWN[1], ry=8)
    for y in (-4, 3, 9):
        p.stroke([(-32, y), (12, y + 1)], 2, BROWN[2], 1)
    p.form([(-40, -30), (-26, -36), (-20, -24), (-32, -20)], LEAF, True, 3)


def tree(p, leaf=LEAF):
    p.stroke([(0, 46), (-3, 18), (2, -10)], 22, BROWN, 11)
    for a in ((-16, 44), (18, 45)):
        p.stroke([(0, 30), (a[0] * .7, 38), a], 9, BROWN, 2)
    for x, y, r in ((-20, -10, 17), (20, -12, 18), (0, -28, 21), (0, -6, 15)):
        p.ball(x, y, r, leaf)


def lotus(p, t=PINK):
    for a, s in ((-72, .85), (72, .85), (-46, .95), (46, .95), (-22, 1), (22, 1), (0, 1.05)):
        p.to(0, 26, s, a).form([(0, 2), (-10, -22), (0, -52), (10, -22)], t, True, 4)


def frog(p, t=GREEN):
    for s in (-1, 1):
        p.ball(18 * s, -20, 12, t)
    p.form([(-38, 2), (-26, -18), (0, -22), (26, -18), (38, 2), (30, 20), (0, 27), (-30, 20)], t)
    for s in (-1, 1):
        p.dot(18 * s, -21, 7.5, GOLD[1])
        p.flat([(18 * s - 7, -23), (18 * s + 7, -23), (18 * s + 7, -19), (18 * s - 7, -19)], BLACK[2])
    p.stroke([(-32, 5), (0, 14), (32, 5)], 3, BLACK[2], 3)
    for s in (-1, 1):
        p.stroke([(26 * s, -8), (32 * s, 0)], 4, ORANGE[1], 1)


ORANGE = tones(0xF07A28)


def face(p, paint, t=SKIN, hair=BLACK):
    """A calm face from the front; paint draws on it."""
    p.form([(-26, -24), (26, -24), (26, 22), (14, 34), (-14, 34), (-26, 22)], t, False, 5)
    for s in (-1, 1):
        p.flat([(6 * s, 0), (20 * s, -4), (20 * s, 5), (7 * s, 6)], (255, 255, 255))
        p.stroke([(5 * s, 0), (21 * s, -5)], 3.6, BLACK[2], 3)
    paint(p)
    p.form([(-30, 4), (-34, -28), (-18, -44), (-4, -38), (10, -48), (20, -38), (36, -30), (31, 4), (25, -14), (12, -20), (2, -12), (-8, -22), (-20, -14)], hair, False)


def pupils(p, c, slit=None):
    for s in (-1, 1):
        p.dot(13 * s, 1, 5, c)
        if slit == 'bar':
            p.flat([(13 * s - 4, 0), (13 * s + 4, 0), (13 * s + 4, 2.4), (13 * s - 4, 2.4)], BLACK[2])
        else:
            p.dot(13 * s, 1, 1.8, BLACK[2], 4 if slit else None)


def gate(p, n, t=GREEN):
    """One of the eight gates: so many lights burn."""
    p.stroke([(-44, -32), (0, -25), (44, -32)], 9, RED, 9)
    p.form([(-32, -14), (32, -14), (32, -8), (-32, -8)], RED, False, 2)
    for s in (-1, 1):
        p.form([(24 * s, -26), (31 * s, -26), (33 * s, 44), (25 * s, 44)], RED, False, 3)
    flames(p.to(0, 44), t, 5, 15, 46, n)
    for i in range(n):
        p.dot((i - (n - 1) / 2) * 8, -19, 2.6, (255, 255, 255))


def drop(p, t):
    p.form([(0, -30), (9, -10), (17, 6), (12, 21), (0, 26), (-12, 21), (-17, 6), (-9, -10)], t)


def sun(p, t=GOLD, r=20, rays=12, long=44):
    for i in range(rays):
        q = p.to(0, 0, 1, i * 360 / rays)
        q.flat([(-4.5, -r - 2), (0, -long if i % 2 == 0 else -long * .8), (4.5, -r - 2)], t[1])
    p.ball(0, 0, r, t)


def lines(p, c, n=12, a=30, b=46, w=4):
    for i in range(n):
        q = p.to(0, 0, 1, i * 360 / n + 7)
        q.stroke([(0, -a), (0, -b + (i % 3) * 4)], w, c, .6)


def shadow(p, hands=0):
    c = BLACK[2]
    p.flat([(-50, 44), (-34, 30), (-8, 34), (10, 22), (32, 30), (50, 40), (30, 50), (-20, 50)], c, True)


# ------------------------------------------------------------------ which jutsu gets what

def many(*draws):
    def go(p):
        for d in draws:
            d(p)
    return go


def at(draw, x=50, y=50, s=1, turn=0, flip=1):
    return lambda p: draw(p.to(x, y, s, turn, flip))


def ringed(r, rr=3):
    return lambda q, k: (50 + math.cos(k * math.tau) * r + q.uniform(-rr, rr), 50 + math.sin(k * math.tau) * r + q.uniform(-rr, rr))


def spiral_in(q, k):
    g = k * 2.3 * math.tau
    return 50 + math.cos(g) * 42 * (1 - k * .9), 50 + math.sin(g) * 42 * (1 - k * .9)


W = (255, 255, 255)
SIGNS = {
    'aburame/black_sea': lambda p: (p.form([(2, 92), (6, 60), (26, 26), (52, 12), (80, 20), (72, 32), (58, 34), (54, 52), (70, 72), (98, 92)], BUG), swarm(p, 15, 4, lambda r, k: (12 + 74 * k, 88 - 52 * math.sin(k * 2.6) * r.uniform(.3, 1)), .22, tones(0x6A4E8A))),
    'aburame/bug_bite': lambda p: (p.to(50, 50).ring(0, 0, 40, 5, RED[1]), bug(p.to(50, 56, 1.25, 0))),
    'aburame/chakra_gift': lambda p: (p.ball(50, 32, 20, BLUE), lines(p.to(50, 32), BLUE[0], 10, 24, 32), bug(p.to(50, 72, .78))),
    'aburame/female_insect': lambda p: (bug(p.to(44, 54, 1.2, -14), tones(0xC86A9A), True), p.ring(78, 24, 9, 4, PINK[1]), p.stroke([(78, 34), (78, 48)], 4, PINK[1], 4), p.stroke([(72, 42), (84, 42)], 4, PINK[1], 4)),
    'aburame/giant_insect': lambda p: (bug(p.to(50, 62, 1.5), tones(0x5A4A2C)), [p.stroke([(50 + 5 * s, 26), (50 + 24 * s, 16), (50 + 10 * s, 2)], 9, BLACK, 2) for s in (-1, 1)]),
    'aburame/insect_clone': lambda p: (man(p.to(50, 46, 1.15), BUG), swarm(p, 13, 7, lambda r, k: (r.uniform(34, 66), 14 + 82 * k), .2, tones(0x8A68B0))),
    'aburame/insect_cocoon': lambda p: (p.form([(50, 6), (72, 22), (78, 52), (66, 84), (50, 95), (34, 84), (22, 52), (28, 22)], tones(0xC8BCA0)), [p.stroke([(25, y), (50, y + 9), (76, y - 3)], 3.4, (110, 92, 70), 1) for y in (24, 38, 52, 66, 79)], bug(p.to(70, 78, .5, 30))),
    'aburame/insect_gathering': lambda p: (swarm(p, 15, 2, spiral_in, .27), p.ball(50, 50, 11, BUG)),
    'aburame/insect_jamming': lambda p: (bug(p.to(50, 56, .95)), [p.ring(50, 50, r, 5, PURPLE[0], a, a + 70) for r in (34, 44) for a in (-35, 145)]),
    'aburame/insect_jar': lambda p: (p.ring(50, 82, 42, 6, BUG[0], 180, 360, 62), swarm(p, 17, 9, lambda r, k: (50 - 42 * math.cos(k * math.pi), 82 - 64 * math.sin(k * math.pi)), .25), man(p.to(50, 66, .6), RED)),
    'aburame/insect_legion': lambda p: [bug(p.to(x, y, s)) for x, y, s in ((24, 34, .66), (76, 34, .66), (50, 62, 1))],
    'aburame/insect_sphere': lambda p: (p.ball(50, 50, 34, BUG), swarm(p, 18, 5, lambda r, k: (50 + math.cos(k * 50) * 34 * math.sqrt(r.random()), 50 + math.sin(k * 50) * 34 * math.sqrt(r.random())), .24, tones(0x6E5490))),
    'aburame/insect_tether': lambda p: (p.stroke([(14, 88), (34, 50), (52, 66), (70, 34)], 4, BLUE[0], 3, True), bug(p.to(72, 30, .8, 35)), fist(p.to(18, 84, .6))),
    'aburame/insect_tornado': lambda p: (p.form([(10, 10), (90, 10), (70, 40), (58, 70), (52, 96), (44, 72), (28, 42)], BUG), [p.ring(50, y, r, 4, BUG[0], 10, 170, r * .25) for y, r in ((14, 36), (34, 25), (54, 15))], swarm(p, 11, 3, lambda r, k: (50 + r.uniform(-1, 1) * (40 - 32 * k), 10 + 76 * k), .22, tones(0x7A5EA0))),
    'aburame/insect_wall': lambda p: (p.form([(8, 92), (10, 26), (26, 16), (50, 22), (74, 14), (91, 28), (92, 92)], BUG), swarm(p, 20, 8, lambda r, k: (16 + 68 * r.random(), 26 + 60 * k), .24, tones(0x6E5490))),
    'aburame/jar_of_poison': lambda p: (jar(p.to(50, 52), tones(0x9C7448), PURPLE), bug(p.to(50, 66, .42))),
    'aburame/living_hive': lambda p: (man(p.to(50, 46, 1.15), tones(0xA89878)), [p.dot(x, y, 3.6, BLACK[2]) for x, y in ((45, 40), (56, 48), (46, 58), (57, 36), (36, 50), (65, 52))], swarm(p, 8, 2, ringed(40), .25)),
    'aburame/parasitic_swarm': lambda p: (swarm(p, 12, 12, lambda r, k: (8 + 60 * k, 82 - 50 * k + r.uniform(-16, 16)), .28), man(p.to(78, 42, .7), BLUE)),
    'aburame/poison_cloud': lambda p: (cloud(p.to(50, 48, 1.25), PURPLE), bug(p.to(50, 54, .7))),
    'aburame/poison_draw': lambda p: (drop(p.to(66, 62, 1.1), PURPLE), bug(p.to(38, 38, .9, 130))),
    'aburame/scout_swarm': lambda p: (bug(p.to(50, 66, .85), BUG, True), p.to(50, 24, .6).form([(-34, 0), (0, -22), (34, 0), (0, 20)], WHITE), p.ball(50, 24, 8, BLACK)),
    'clan/parasitic_swarm': lambda p: swarm(p, 15, 21, lambda r, k: (50 + r.uniform(-38, 38), 12 + 78 * k), .3),

    'byakugan/air_palm': lambda p: (hand(p.to(34, 54, 1.05, 0)), [p.ring(34, 46, r, 5, c, -52, 52) for r, c in ((34, W), (46, BLUE[0]), (58, BLUE[1]))]),
    'byakugan/caged_bird': lambda p: (bird(p.to(50, 56, .72), WHITE), [p.stroke([(50, 6), (50 + x, 26), (50 + x * 1.05, 92)], 4.4, GREEN[1], 4.4, True) for x in (-38, -19, 0, 19, 38)], p.ring(50, 92, 40, 5, GREEN[2], 0, 360, 5)),
    'byakugan/gentle_gates': lambda p: (man(p.to(50, 46, 1.15), (rgb(0xDCE8FF), rgb(0x8AA4D8), rgb(0x48588C))), [(p.dot(x, y, 4.6, BLUE[2]), p.dot(x, y, 3, W)) for x, y in ((50, 14), (50, 24), (50, 38), (43, 46), (57, 46), (50, 53), (45, 72), (55, 72))]),
    'byakugan/high_sun': lambda p: (sun(p.to(50, 50), (W, rgb(0xFFF4D0), rgb(0xE8C860)), 24, 16, 48), p.dot(50, 50, 8, rgb(0xD8E0F4)), p.ring(50, 50, 14, 2, rgb(0xB8C4E0))),
    'byakugan/hundred_twenty_eight_palms': lambda p: (p.ball(50, 50, 44, tones(0x2A5AA8)), [p.ring(50, 50, r, 2.4, BLUE[0]) for r in (18, 30, 41)], [p.dot(50 + math.cos(i * math.tau / n + r) * r, 50 + math.sin(i * math.tau / n + r) * r, 2.3, W) for r, n in ((18, 8), (30, 14), (41, 20)) for i in range(n)], hand(p.to(50, 52, .5), WHITE)),
    'byakugan/protective_palms': lambda p: ([p.ring(50, 56, r, 3.4, c, a, a + 110) for r, a, c in ((42, 200, BLUE[1]), (36, 260, W), (44, 300, BLUE[0]), (30, 180, BLUE[0]), (40, 0, BLUE[1]), (33, 80, W))], man(p.to(50, 54, .8), WHITE)),
    'byakugan/rotation': lambda p: (p.ball(50, 50, 42, tones(0x4CA8FF)), [p.ring(50, 50 + y, r, 4.5, W if i % 2 else BLUE[0], 10 + i * 20, 190 + i * 20, r * .32) for i, (y, r) in enumerate(((-26, 30), (-12, 39), (3, 40), (18, 36), (30, 24)))]),
    'byakugan/sixty_four_palms': lambda p: (p.ring(50, 50, 42, 5, BLUE[1]), [p.to(50, 50, 1, i * 45).flat(q, W) for i in range(8) for q in ([(-9, -37), (9, -37), (9, -34), (-9, -34)], [(-9, -32), (-2, -32), (-2, -29), (-9, -29)], [(2, -32), (9, -32), (9, -29), (2, -29)])], hand(p.to(50, 51, .58), WHITE)),
    'byakugan/twin_lion_fists': lambda p: (dog(p.to(34, 34, .82), BLUE, W, BLUE), dog(p.to(60, 68, .82), BLUE, W, tones(0x70C0FF))),

    'clan/chili_pill': at(lambda p: pill(p, RED)), 'clan/curry_pill': at(lambda p: pill(p, GOLD)), 'clan/spinach_pill': at(lambda p: pill(p, GREEN)),
    'clan/multi_size': lambda p: (man(p.to(54, 46, 1.35), ORANGE), man(p.to(14, 80, .4), BLACK)),
    'clan/fang_over_fang': lambda p: [(p.to(x, y, 1, a).form([(0, -44), (13, -18), (17, 14), (0, 34), (-17, 14), (-13, -18)], t), [p.to(x, y, 1, a).stroke([(-15 + i * 2, 16 - i * 14), (0, 8 - i * 14), (14 - i * 2, -6 - i * 12)], 4.5, W, 1) for i in range(3)]) for x, y, a, t in ((34, 50, 30, GREY), (68, 54, 24, BROWN))],
    'clan/sage_frenzy': lambda p: face(p.to(50, 54, 1.1), lambda q: (q.flat([(-26, -24), (-2, -24), (-4, -4), (-10, 14), (-6, 34), (-14, 34), (-26, 22)], rgb(0x6A4A3A), False), pupils(q, GOLD[1], True)), SKIN, ORANGE),
    'clan/smoke_haze': lambda p: cloud(p.to(50, 50, 1.35), GREY),
    'clan/shadow_possession': lambda p: (shadow(p), man(p.to(22, 42, .62), GREEN), man(p.to(78, 42, .62), RED), p.stroke([(22, 72), (40, 84), (62, 84), (78, 72)], 9, BLACK[2], 7)),
    'yin/shadow_imitation': lambda p: (man(p.to(26, 40, .68), GREEN), man(p.to(74, 40, .68), GREY), p.stroke([(26, 72), (38, 88), (62, 88), (74, 72)], 11, BLACK[2], 9, True)),
    'yin/shadow_neck_bind': lambda p: (man(p.to(50, 46, 1.15), GREY), [p.stroke([(50 + 20 * s, 96), (50 + 26 * s, 60), (50 + 8 * s, 42), (50 - 6 * s, 34)], 11, BLACK[2], 4, True) for s in (-1, 1)], [p.stroke([(50 + 6 * s, 36), (50 - 9 * s, 32 + 5 * i)], 4, BLACK[2], 1) for s in (-1, 1) for i in range(3)]),
    'yin/shadow_stitching': lambda p: (man(p.to(50, 44, 1.05), GREY), [p.stroke([(x, 96), (x * .7 + 15, 66), (tx, ty)], 6, BLACK[2], 1, True) for x, tx, ty in ((6, 46, 30), (24, 40, 50), (50, 52, 56), (76, 60, 46), (94, 56, 26))]),
    'yin/demonic_illusion': lambda p: (eye(p.to(50, 52), PURPLE, lambda q: swirl(q, W, 18, 2, 1.1, 5)), [p.stroke([(x, 12), (x + 5, 4)], 4, PURPLE[0], 1) for x in (20, 50, 80)]),
    'yin/false_surroundings': lambda p: (p.form([(4, 84), (30, 34), (44, 54), (62, 22), (96, 84)], PURPLE, False), p.form([(56, 33), (62, 22), (69, 34), (62, 38)], WHITE, False, 2), [p.stroke([(6, y), (34, y - 5), (64, y + 5), (94, y)], 4, PURPLE[0], 1) for y in (64, 74, 84)]),
    'yin/tree_binding_death': lambda p: (tree(p.to(50, 50, 1.02), tones(0x5A3A7A)), man(p.to(50, 62, .55), RED), [p.stroke([(30, y), (50, y + 6), (70, y - 2)], 4.5, BROWN, 2) for y in (58, 72)]),
    'clan/blood_illusion': lambda p: (eye(p.to(50, 46), RED, pupil), [drop(p.to(x, y, .4), RED) for x, y in ((30, 78), (52, 86), (72, 76))]),
    'clan/mind_disturbance': lambda p: (man(p.to(50, 52, 1.05), BLUE, W), [p.ring(50, 26, r, 4, PURPLE[0], a, a + 80) for r in (26, 36) for a in (-40, 140)]),

    'clone/sage_transformation': lambda p: face(p.to(50, 54, 1.1), lambda q: (pupils(q, GOLD[1], True), [q.stroke([(10 * s, 10), (22 * s, 20)], 4, rgb(0x6A4A3A), 1) for s in (-1, 1)])),
    'clone/sage_transformation_full': lambda p: (face(p.to(50, 56, 1.0), lambda q: pupils(q, GOLD[1], True), tones(0x8A9AA8), WHITE), [p.stroke([(50 + 12 * s, 24), (50 + 26 * s, 14), (50 + 28 * s, 2)], 9, BONE, 1) for s in (-1, 1)]),
    'curse/curse_mark': lambda p: (p.form([(4, 96), (10, 56), (34, 40), (40, 6), (66, 6), (66, 42), (92, 56), (97, 96)], SKIN), tomoe(p.to(52, 56, 1.45), 12)),
    'curse/curse_mark_2': lambda p: (p.to(24, 52).form([(0, 30), (-8, 6), (4, -16)], GREY), [p.to(26, 74, 1, a).form([(0, 6), (-7, -30), (0, -58 + abs(a - 30) * .2), (7, -30)], tones(0x6A5A88)) for a in (74, 54, 34, 14, -6)], tomoe(p.to(26, 78, .8), 11)),

    'doton/earth_spear': lambda p: (arm(p.to(50, 52, 1.15), (rgb(0x8A8490), rgb(0x46424E), rgb(0x1E1C24))),),
    'doton/added_weight_rock': lambda p: (p.form([(20, 30), (36, 10), (66, 8), (84, 28), (78, 56), (50, 64), (26, 54)], BROWN, False, 8), [p.flat([(x - 8, 72), (x + 8, 72), (x, 92)], GOLD[1]) for x in (28, 50, 72)]),
    'doton/light_rock': lambda p: (p.form([(20, 64), (36, 42), (66, 40), (84, 62), (78, 88), (50, 95), (26, 86)], BROWN, False, 8), [p.flat([(x - 8, 32), (x + 8, 32), (x, 10)], W) for x in (28, 50, 72)]),
    'doton/headhunter': lambda p: (p.form([(2, 62), (98, 62), (98, 96), (2, 96)], BROWN, False), p.form([(32, 20), (68, 20), (68, 62), (32, 62)], SKIN, False), p.flat([(30, 16), (70, 16), (70, 34), (58, 30), (50, 36), (40, 30), (30, 34)], BLACK[1]), [p.flat([(50 + 6 * s, 44), (50 + 14 * s, 43), (50 + 14 * s, 48), (50 + 6 * s, 48)], W) for s in (-1, 1)], hand(p.to(18, 82, .42), SKIN)),
    'doton/opening_earth': lambda p: (p.form([(2, 30), (40, 34), (52, 66), (40, 96), (2, 96)], BROWN, False), p.form([(98, 30), (62, 32), (58, 64), (64, 96), (98, 96)], BROWN, False), p.flat([(41, 34), (61, 32), (57, 64), (63, 96), (41, 96), (52, 66)], BLACK[2])),
    'engineered/limb_blade': lambda p: (p.form([(4, 84), (18, 60), (40, 50), (48, 66), (30, 86), (14, 97)], SKIN), p.form([(38, 52), (66, 20), (96, 4), (80, 40), (52, 68)], BONE, True)),
    'engineered/limb_hammer': lambda p: (p.form([(4, 90), (14, 66), (36, 48), (52, 64), (32, 84), (18, 98)], SKIN), p.form([(34, 44), (50, 10), (84, 10), (96, 40), (78, 66), (50, 66)], BONE)),
    'engineered/limb_spikes': lambda p: (p.form([(4, 92), (20, 56), (60, 30), (82, 24), (88, 46), (62, 64), (34, 84), (18, 98)], SKIN), [p.to(x, y, 1, a).form([(-6, 4), (0, -24), (6, 4)], BONE, False, 3) for x, y, a in ((28, 54, -40), (44, 42, -32), (62, 32, -18), (82, 28, 20), (86, 42, 80))]),
    'prosthetic/arm_blade': lambda p: (p.form([(4, 84), (18, 60), (40, 50), (48, 66), (30, 86), (14, 97)], STEEL), p.form([(38, 52), (66, 20), (96, 4), (80, 40), (52, 68)], WHITE, False), p.ring(40, 60, 9, 4, GREY[2])),
    'prosthetic/arm_cannon': lambda p: (p.to(50, 54, 1, -32).form([(-44, -14), (20, -14), (20, 14), (-44, 14)], STEEL, False), p.to(50, 54, 1, -32).form([(16, -20), (38, -20), (38, 20), (16, 20)], GREY, False), sun(p.to(84, 30, .5), ORANGE)),
    'prosthetic/arm_shield': lambda p: (p.form([(50, 4), (90, 20), (86, 60), (50, 96), (14, 60), (10, 20)], STEEL, False, 8), p.form([(50, 26), (72, 34), (69, 56), (50, 74), (31, 56), (28, 34)], BLUE, False, 5)),
    'prosthetic/grapple_line': lambda p: (p.stroke([(6, 94), (40, 72), (56, 40), (72, 30)], 5, GREY[0], 4, True), [p.to(74, 28, 1, a).stroke([(0, 0), (4, -20), (-10, -26)], 8, STEEL, 1) for a in (20, 90, 320)], p.ball(74, 28, 8, GREY)),
    'forbidden/edo_tensei': lambda p: (p.form([(30, 8), (70, 8), (82, 34), (72, 96), (28, 96), (18, 34)], BROWN, False), p.form([(36, 18), (64, 18), (72, 38), (64, 88), (36, 88), (28, 38)], BLACK, False), man(p.to(50, 52, .72), BONE, RED[1])),
    'fuinjutsu/barrier_encampment': lambda p: (seal(p.to(50, 50), PURPLE[0], 42, 10), man(p.to(50, 50, .5), GREY)),
    'fuinjutsu/evil_sealing_method': lambda p: (seal(p.to(50, 50), W, 43, 12), tomoe(p.to(50, 50, 1.1), 12, 1, 3, RED[1])),
    'fuinjutsu/five_elements_seal': lambda p: (hand(p.to(50, 60, 1.05)), [p.ball(x, y, 6.5, t) for x, y, t in ((26, 32, ORANGE), (41, 13, BLUE), (57, 13, GREEN), (72, 27, GOLD), (14, 56, BROWN))]),
    'fuinjutsu/five_elements_unseal': lambda p: (hand(p.to(50, 60, 1.05)), [lines(p.to(x, y, .32), t[0], 8, 14, 40, 8) for x, y, t in ((26, 32, ORANGE), (41, 14, BLUE), (57, 14, GREEN), (72, 27, GOLD), (14, 56, BROWN))]),
    'futon/vacuum_blast': lambda p: (p.ball(62, 46, 30, tones(0xA8E8D0)), [p.stroke([(34, y), (4, y + 6)], 6, W, 1) for y in (30, 48, 64)], swirl(p.to(62, 46), W, 26, 2, .9, 5)),
    'futon/vacuum_bullets': lambda p: [(p.ball(x, y, 13, tones(0xA8E8D0)), p.stroke([(x - 13, y + 2), (x - 32, y + 9)], 7, W, 1), swirl(p.to(x, y), W, 10, 2, .8, 3)) for x, y in ((80, 26), (54, 46), (78, 64), (42, 76))],
    'futton/unrivalled_strength': lambda p: (cloud(p.to(50, 38, 1.2), WHITE), arm(p.to(50, 56, 1.05), tones(0xE08068))),
    'futton/vapour_armor': lambda p: (cloud(p.to(50, 66, 1.3), WHITE), man(p.to(50, 48, 1.05), RED, W), [p.stroke([(x, 24), (x + 5, 12), (x - 2, 2)], 5, W, 1) for x in (28, 72)]),
    'hound/dynamic_marking': lambda p: (p.form([(50, 50), (70, 62), (74, 82), (50, 86), (26, 82), (30, 62)], GREY), [p.ball(x, y, 10, GREY, ry=13) for x, y in ((20, 48), (38, 28), (62, 28), (80, 48))]),
    'hound/man_beast_clone': lambda p: (man(p.to(30, 46, 1), GREY, W), man(p.to(70, 46, 1), GREY, W), p.stroke([(40, 14), (50, 6), (60, 14)], 4, W, 4), [p.flat([(x + 4 * s, 18), (x + 11 * s, 6), (x + 12 * s, 20)], GREY[1]) for x in (30, 70) for s in (-1, 1)]),
    'hound/ninken_pack': lambda p: (dog(p.to(28, 32, .66), BROWN), dog(p.to(70, 32, .66), GREY), dog(p.to(50, 68, .86), WHITE)),
    'hound/two_headed_wolf': lambda p: (dog(p.to(62, 44, 1), WHITE, RED[1]), dog(p.to(38, 58, 1, 0, -1), WHITE, RED[1])),
    'kama/kama_release': lambda p: (hand(p.to(50, 54, 1.15)), p.form([(50, 46), (62, 60), (50, 74), (38, 60)], BLACK, False), [p.stroke([(50 + 12 * s, 60), (50 + 22 * s, 48), (50 + 14 * s, 26)], 4, BLACK[2], 1) for s in (-1, 1)], p.stroke([(50, 74), (48, 86), (52, 97)], 5, BLACK[2], 2)),
    'jinton/bewildering_cover': lambda p: (man(p.to(50, 46, 1.2), (rgb(0xF4F8FF), rgb(0xBCC8DC), rgb(0x7C8AA8))), [p.stroke([(18 + i * 3, y), (50, y - 5), (84 - i * 2, y + 2)], 3.4, (28, 30, 44), 1) for i, y in enumerate((26, 38, 50, 62, 74, 86))]),

    'mangekyo/izanagi': lambda p: (eye(p.to(50, 54), WHITE, lambda q: None), p.stroke([(26, 52), (50, 58), (74, 52)], 4, GREY[2], 2), [p.stroke([(50 + x, 84), (50 + x * 1.2, 96)], 4, GREY[0], 1) for x in (-18, 0, 18)]),
    'sharingan/izanagi': lambda p: (eye(p.to(50, 54), RED, lambda q: (tomoe(q, 12), pupil(q))), [p.flat([(x, 90 - i * 9), (x + 6, 88 - i * 9), (x + 3, 96 - i * 9)], W) for i, x in enumerate((14, 84))], p.stroke([(52, 20), (46, 44), (56, 58), (48, 84)], 4, W, 1, True)),
    'sharingan/izanami': lambda p: (eye(p.to(50, 52), RED, lambda q: (tomoe(q, 12), pupil(q))), p.ring(36, 84, 9, 4, W), p.ring(58, 84, 9, 4, W)),
    'sharingan/genjutsu': lambda p: eye(p.to(50, 50, 1.02), RED, lambda q: (q.ring(0, 0, 12, 1.6, BLACK[2]), tomoe(q, 12), pupil(q))),
    'mangekyo/kamui': lambda p: (swirl(p.to(50, 50), W, 46, 3, .8, 15, BLACK),),
    'mangekyo/kamui_phase': lambda p: (man(p.to(50, 46, 1.1), BLACK, RED[1]), p.stroke([(4, 74), (40, 54), (96, 26)], 8, STEEL, 2), swirl(p.to(50, 50), W, 17, 2, .8, 5)),
    'mangekyo/kamui_release': lambda p: (swirl(p.to(34, 50), W, 32, 3, .8, 11, BLACK), kunai(p.to(74, 42, .62, 80)), kunai(p.to(72, 68, .5, 100))),
    'mangekyo/kamui_warp': lambda p: (swirl(p.to(50, 50), W, 46, 3, .8, 14, BLACK), man(p.to(50, 50, .42, 30), RED)),
    'mangekyo/kotoamatsukami': lambda p: eye(p.to(50, 50, 1.02), RED, lambda q: (pinwheel(q, 4, r=19), q.dot(0, 0, 3, RED[1]))),
    'mangekyo/ohirume': lambda p: (sun(p.to(50, 50), (W, rgb(0xFFD0B0), rgb(0xE04A2A)), 27, 16, 49), pinwheel(p.to(50, 50, 1.25), 3, BLACK[2])),
    'mangekyo/telekinesis': lambda p: (eye(p.to(50, 32, .78), RED, lambda q: pinwheel(q, 3)), [p.form([(x, y), (x + 9, y - 9), (x + 19, y - 2), (x + 15, y + 10), (x + 3, y + 11)], BROWN, False, 3) for x, y in ((8, 76), (40, 82), (72, 72))]),
    'mangekyo/tokoyo': lambda p: (eye(p.to(50, 50, 1.02), PURPLE, lambda q: pinwheel(q, 5, r=18)),),
    'mangekyo/tsukuyomi': lambda p: (p.ball(50, 48, 44, (rgb(0xFF8070), rgb(0xC81E20), rgb(0x701018))), tomoe(p.to(50, 48, 1.7), 15), p.dot(50, 48, 8, BLACK[2])),
    'mangekyo/yasakani': lambda p: [(tomoe(p.to(x, y, 2.1 * s, a), 0, 1, 1, RED[2]), tomoe(p.to(x - 1, y - 1, 1.75 * s, a), 0, 1, 1, RED[0])) for x, y, a, s in ((28, 38, 0, 1.2), (66, 34, 60, 1.2), (48, 74, 200, 1.2))],
    'mangekyo/yatagarasu': lambda p: (bird(p.to(50, 48, 1.02), BLACK), p.dot(50, 37, 2, RED[1]), [p.stroke([(50 + x * .4, 80), (50 + x, 96)], 4, GOLD[1], 2) for x in (-10, 0, 10)]),
    'mangekyo/susanoo': lambda p: (p.form([(28, 8), (50, 2), (72, 8), (76, 30), (64, 44), (36, 44), (24, 30)], PURPLE), [p.flat([(50 + 6 * s, 22), (50 + 18 * s, 17), (50 + 17 * s, 29), (50 + 7 * s, 30)], W) for s in (-1, 1)], [p.stroke([(50, y), (50 + 24 * s, y - 2), (50 + 30 * s, y + 9), (50 + 15 * s, y + 14)], 7, PURPLE, 2) for y in (52, 65, 78) for s in (-1, 1)], p.form([(46, 44), (54, 44), (53, 96), (47, 96)], PURPLE, False, 2)),

    'medical/body_pathway_derangement': lambda p: (man(p.to(50, 46, 1.15), (rgb(0x6A7A98), rgb(0x38445E), rgb(0x1C2436))), p.stroke([(50, 20), (47, 36), (54, 48), (50, 64)], 4, GOLD[0], 3), [p.stroke([(50, 40), (50 + 12 * s, 44), (50 + 16 * s, 62)], 3.4, GOLD[0], 1) for s in (-1, 1)], [p.stroke([(50, 62), (50 + 6 * s, 74), (50 + 5 * s, 94)], 3.4, GOLD[0], 1) for s in (-1, 1)]),
    'medical/chakra_scalpel': lambda p: (hand(p.to(40, 66, .85, 20), SKIN, .2), p.form([(50, 48), (58, 14), (76, 2), (72, 30), (62, 52)], TEAL)),
    'medical/deep_mend': lambda p: (p.ball(50, 54, 40, GREEN), hand(p.to(50, 56, .92)), p.flat([(46, 50), (54, 50), (54, 58), (62, 58), (62, 66), (54, 66), (54, 74), (46, 74), (46, 66), (38, 66), (38, 58), (46, 58)], W)),
    'medical/healing_palm': lambda p: (hand(p.to(50, 54, 1.1)), p.ball(50, 56, 13, GREEN), lines(p.to(50, 56), GREEN[0], 10, 17, 30)),
    'medical/healing_field': lambda p: (p.ring(50, 72, 44, 6, GREEN[1], ry=18), p.ring(50, 72, 28, 4, GREEN[0], ry=11), p.flat([(43, 10), (57, 10), (57, 26), (73, 26), (73, 40), (57, 40), (57, 56), (43, 56), (43, 40), (27, 40), (27, 26), (43, 26)], W)),
    'medical/hundred_healings': lambda p: (face(p.to(50, 58, 1.05), lambda q: (pupils(q, GREEN[1]), [q.stroke([(4 * s, -12), (18 * s, -12), (24 * s, 10), (14 * s, 24)], 3, BLACK[2], 1) for s in (-1, 1)]), SKIN, PINK), p.form([(50, 28), (57, 38), (50, 48), (43, 38)], PURPLE, False, 2)),
    'medical/scalpel_strike': lambda p: (p.form([(4, 88), (18, 64), (38, 52), (50, 66), (32, 86), (16, 98)], SKIN), p.form([(38, 52), (70, 24), (96, 6), (80, 42), (52, 68)], TEAL), p.stroke([(54, 92), (78, 70), (96, 44)], 5, W, 1)),
    'mokuton/great_forest': lambda p: (tree(p.to(26, 46, .74)), tree(p.to(76, 46, .74)), tree(p.to(50, 54, .9), tones(0x78B448))),
    'mokuton/pillar_prison': lambda p: (man(p.to(50, 52, .78), RED), [p.form([(x - 5, 10), (x + 5, 10), (x + 6, 96), (x - 6, 96)], BROWN, False, 3) for x in (12, 32, 68, 88)], p.form([(4, 6), (96, 6), (96, 16), (4, 16)], BROWN, False, 3)),
    'mokuton/wood_binding': lambda p: (man(p.to(50, 46, 1.1), GREY), [p.stroke([(20, y), (50, y + 9), (82, y - 4)], 11, BROWN, 7) for y in (44, 60, 78)], p.form([(80, 40), (94, 28), (98, 42), (86, 48)], LEAF, True, 3)),
    'mokuton/thousand_arm_colossus': lambda p: ([p.to(50, 62, 1, a).form([(-4, -16), (-5, -44), (0, -54), (5, -44), (4, -16)], BROWN, True, 3) for a in range(-105, 106, 15)], p.form([(18, 96), (28, 66), (50, 56), (72, 66), (82, 96)], tones(0xA87444)), p.form([(38, 28), (50, 20), (62, 28), (62, 50), (50, 60), (38, 50)], tones(0xC08A54)), [p.stroke([(50 + 3 * s, 40), (50 + 10 * s, 38)], 2.6, BLACK[2], 2) for s in (-1, 1)]),
    'mokuton/root_snare': lambda p: [p.stroke(q, w, BROWN, 3) for q, w in (([(4, 92), (22, 60), (48, 74), (60, 40), (40, 22)], 13), ([(96, 94), (80, 64), (56, 62), (50, 30), (72, 12)], 12))],

    'nature_sage/sage_mode': None,
    'raiton/chidori': lambda p: (hand(p.to(50, 66, .9)), sun(p.to(50, 46, .9), (W, rgb(0xC8F0FF), rgb(0x58B8FF)), 20, 14, 36), [bolt(p, q, 5) for q in ([(50, 44), (30, 34), (34, 22), (8, 6)], [(52, 44), (70, 36), (68, 20), (94, 8)], [(46, 50), (28, 54), (26, 66), (4, 72)], [(54, 50), (74, 54), (76, 68), (97, 74)])]),
    'raiton/raikiri': lambda p: (sword(p.to(50, 50, .01)), p.to(50, 50, 1, 42).form([(0, -52), (13, -20), (10, 26), (0, 44), (-10, 26), (-13, -20)], (W, rgb(0xB8ECFF), rgb(0x3A9AF0))), [bolt(p, q, 5) for q in ([(56, 40), (40, 30), (42, 18), (22, 6)], [(44, 54), (58, 66), (56, 78), (78, 94)], [(38, 62), (22, 58), (18, 70), (2, 68)])]),
    'snake/eight_branches': lambda p: [snake(p.to(x, y, s, a, f), WHITE) for x, y, s, a, f in ((70, 26, .62, -20, 1), (30, 26, .62, 20, -1), (76, 56, .62, 0, 1), (24, 56, .62, 0, -1), (54, 74, .74, -14, 1))],
    'snake/five_pronged_seal': lambda p: (hand(p.to(50, 60, 1.05)), [flames(p.to(x, y, .34), PURPLE, 3, 12, 50, i) for i, (x, y) in enumerate(((26, 36), (41, 20), (57, 20), (72, 33), (14, 60)))]),
    'snake/hidden_shadow_snake_hands': lambda p: (p.form([(0, 60), (30, 50), (34, 74), (4, 92)], PURPLE, False), snake(p.to(56, 32, .8, -14)), snake(p.to(56, 66, .8, 10))),
    'snake/striking_shadow_snakes': lambda p: [snake(p.to(x, y, .74, a), GREEN) for x, y, a in ((50, 22, -16), (54, 50, 0), (48, 78, 14))],
    'snake/shed_skin': lambda p: (snake(p.to(48, 64, .95), (W, rgb(0xD8D4C4), rgb(0xA09A88))), man(p.to(68, 30, .62), SNAKE, GOLD[1])),
    'snake/kusanagi': lambda p: (snake(p.to(36, 62, .9)), sword(p.to(70, 40, .8, 62))),
    'space_time/flying_raijin': lambda p: (bolt(p, [(84, 2), (56, 34), (68, 42), (40, 70), (48, 76), (18, 98)], 9, GOLD), kunai(p.to(40, 42, .82, -30))),
    'space_time/formula_mark': lambda p: (p.form([(28, 4), (72, 4), (72, 96), (28, 96)], BONE, False, 4), [p.stroke(q, 6, BLACK[2], 2) for q in ([(38, 16), (62, 14)], [(50, 12), (48, 40)], [(38, 30), (62, 27)], [(42, 48), (60, 46), (40, 64)], [(38, 72), (64, 70)], [(52, 66), (50, 90)], [(40, 86), (62, 84)])]),
    'suiton/hidden_mist': lambda p: (man(p.to(50, 42, .9), (rgb(0xA8B8CC), rgb(0x6A7C96), rgb(0x46566E)), W), cloud(p.to(28, 70, .95), WHITE), cloud(p.to(72, 74, .95), WHITE), cloud(p.to(50, 84, .8), WHITE)),
    'suiton/tide_lance': lambda p: (p.to(50, 50, 1, 45).form([(0, -58), (11, -24), (7, 34), (0, 52), (-7, 34), (-11, -24)], BLUE), [p.to(50, 50, 1, 45).ring(0, y, r, 4, W, 0, 180, r * .4) for y, r in ((-12, 17), (10, 15), (30, 12))]),
    'suiton/leviathan_maelstrom': lambda p: (swirl(p.to(50, 54), W, 46, 3, .9, 8, BLUE), snake(p.to(50, 44, .8, -16), tones(0x2F6FD0))),
    'suiton/water_clone': lambda p: (man(p.to(50, 46, 1.15), BLUE, W), [drop(p.to(x, y, .34), BLUE) for x, y in ((18, 40), (82, 52), (22, 76))]),
    'suiton/water_prison': lambda p: (p.ball(50, 50, 45, tones(0x4FA8F0)), man(p.to(50, 51, .74), (rgb(0x6A8AB0), rgb(0x2A4A78), rgb(0x142440))), p.ring(50, 50, 38, 4, W, 190, 250)),
    'suiton/water_formation_wall': lambda p: (p.ring(50, 84, 42, 11, BLUE[1], 180, 360, 66), p.ring(50, 84, 45, 4, W, 180, 360, 70), man(p.to(50, 70, .55), RED), p.ring(50, 86, 43, 7, BLUE[0], 0, 360, 9)),

    'taijutsu/daytime_tiger': lambda p: dog(p.to(50, 50, 1.15), (W, rgb(0xE8F2FF), rgb(0x8AB8F0)), BLUE[1], (W, rgb(0xC8E4FF), rgb(0x5A9AE8))),
    'taijutsu/frog_kata': lambda p: (frog(p.to(50, 38, .9)), fist(p.to(50, 78, .8))),
    'taijutsu/front_lotus': lambda p: lotus(p.to(50, 62, 1.0)),
    'taijutsu/gate_of_limit': lambda p: gate(p.to(50, 50), 5, TEAL),
    'taijutsu/gate_of_opening': lambda p: gate(p.to(50, 50), 1, BLUE),
    'universal/rasengan': lambda p: (hand(p.to(50, 76, .8)), orb(p.to(50, 38), BLUE, 31)),
    'universal/big_ball_rasengan': lambda p: (orb(p.to(50, 46), BLUE, 45), hand(p.to(50, 90, .5))),
    'universal/body_flicker': lambda p: (man(p.to(68, 46, 1.02), GREY, W), [p.stroke([(54, y), (4, y + 2)], 6, W, 1) for y in (18, 34, 50, 66, 82)]),
    'universal/clone_swap': lambda p: (man(p.to(26, 44, .82), ORANGE), man(p.to(74, 44, .82), (W, rgb(0xC8D0DC), rgb(0x8A94A8))), p.stroke([(28, 90), (50, 97), (70, 90)], 5, W, 5), p.flat([(68, 82), (82, 86), (70, 96)], W)),
    'universal/genjutsu_release': lambda p: (fist(p.to(50, 62, 1.1)), p.form([(38, 46), (38, 12), (46, 8), (54, 12), (54, 46)], SKIN, True, 4), p.form([(54, 46), (54, 16), (61, 12), (68, 17), (68, 48)], SKIN, True, 4), lines(p.to(52, 30), BLUE[0], 9, 30, 44)),
    'universal/summoning': lambda p: (seal(p.to(50, 50), BLACK[1], 46, 10), hand(p.to(50, 54, .85))),
    'universal/reverse_summoning': lambda p: (cloud(p.to(50, 60, 1.25), WHITE), frog(p.to(50, 52, .8))),
    'universal/substitution': lambda p: log(p.to(52, 54, 1.15, -18)),
    'universal/shadow_clone': lambda p: (man(p.to(28, 42, .8), ORANGE), man(p.to(72, 42, .8), ORANGE), man(p.to(50, 52, 1), ORANGE)),
    'universal/multi_shadow_clone': lambda p: [man(p.to(x, y, s), ORANGE) for x, y, s in ((14, 24, .5), (38, 22, .5), (62, 22, .5), (86, 24, .5), (26, 42, .62), (50, 40, .62), (74, 42, .62), (50, 64, .8))],

    'yang/life_force_conversion': lambda p: (p.form([(50, 90), (12, 50), (14, 24), (34, 14), (50, 28), (66, 14), (86, 24), (88, 50)], RED), swirl(p.to(50, 46), GOLD[0], 22, 2, .9, 6)),
    'yang/life_reincarnation': lambda p: (hand(p.to(30, 70, .7, 0), SKIN), hand(p.to(70, 70, .7, 0, -1), SKIN), p.form([(50, 58), (22, 30), (24, 12), (38, 6), (50, 16), (62, 6), (76, 12), (78, 30)], GOLD)),
    'yang/mystical_palm': lambda p: (flames(p.to(50, 70), GREEN, 5, 30, 62, 3), hand(p.to(50, 62, .9))),
    'yang/partial_multi_size': lambda p: (man(p.to(22, 62, .7), ORANGE), fist(p.to(66, 40, 1.45))),
    'yang/rapid_regeneration': lambda p: (hand(p.to(50, 54, 1.05)), p.stroke([(34, 74), (50, 60), (66, 50)], 7, GREEN[1], 2), [p.stroke([(40 + i * 9, 62 - i * 5), (45 + i * 9, 74 - i * 5)], 4, W, 2) for i in range(3)]),
    'yang/yang_vitality': lambda p: (sun(p.to(50, 46), GOLD, 30, 14, 50), man(p.to(50, 54, .72), (W, rgb(0xFFF4D0), rgb(0xE0A840)))),
    'yin_yang/attraction': lambda p: (p.ball(50, 50, 13, BLACK), [(p.to(50, 50, 1, i * 45 + 20).stroke([(0, -48), (0, -22)], 8, W, 8), p.to(50, 50, 1, i * 45 + 20).flat([(-8, -28), (8, -28), (0, -16)], W)) for i in range(8)]),
    'yin_yang/chakra_hawks': lambda p: (bird(p.to(34, 32, .64), BLUE), bird(p.to(66, 64, .8), BLUE)),
    'yin_yang/creation_rebirth': lambda p: (p.form([(50, 6), (70, 50), (50, 94), (30, 50)], PURPLE, False, 8), lines(p.to(50, 50), GREEN[0], 12, 36, 49)),
    'yin_yang/truth_seeking_orb': lambda p: [(p.dot(x, y, 12.5, W), p.dot(x, y, 10.5, (10, 8, 14))) for x, y in ((50, 14), (24, 26), (76, 26), (14, 54), (86, 54), (28, 80), (72, 80))] + [man(p.to(50, 52, .55), WHITE)],
    'yin_yang/equilibrium_collapse': lambda p: (p.ball(50, 50, 42, WHITE), p.flat([(50, 8)] + [(50 + 42 * math.cos(math.radians(a)), 50 + 42 * math.sin(math.radians(a))) for a in range(-90, 91, 9)] + [(50, 92)], BLACK[2]), p.dot(50, 29, 21, W), p.dot(50, 71, 21, BLACK[2]), p.dot(50, 29, 6, BLACK[2]), p.dot(50, 71, 6, W), p.stroke([(18, 10), (44, 40), (38, 56), (80, 94)], 7, RED[1], 2, True)),
    'yoton/lava_armor': lambda p: (man(p.to(50, 46, 1.15), (rgb(0x8A5A50), rgb(0x3E2A2C), rgb(0x1E1418)), GOLD[0]), [p.stroke(q, 4.4, ORANGE[1], 2) for q in ([(42, 36), (50, 46), (44, 58), (54, 68)], [(34, 42), (32, 56)], [(66, 40), (69, 58)], [(46, 76), (43, 92)], [(56, 74), (58, 94)])]),
    'raiton/chidori_senbon': lambda p: [(p.to(x, y, 1, 62).stroke([(0, 30), (0, -30)], 7, tones(0x58C0FF), 1), p.to(x, y, 1, 62).stroke([(0, 26), (0, -24)], 2.4, W, 1)) for x, y in ((30, 28), (62, 24), (44, 52), (74, 56), (30, 78), (64, 84))],
    'raiton/lightning_clone': lambda p: (man(p.to(50, 46, 1.1), tones(0xE8C83A), W), [bolt(p, q, 4) for q in ([(30, 30), (16, 38), (24, 46), (6, 62)], [(70, 22), (86, 30), (78, 42), (96, 52)], [(40, 70), (22, 78), (28, 86), (12, 96)])]),
    'raiton/lightning_beast': lambda p: (dog(p.to(50, 52, 1.1), (W, rgb(0x9CDCFF), rgb(0x3A8AE8)), W), [bolt(p, q, 4) for q in ([(22, 40), (8, 30), (16, 22), (2, 8)], [(26, 72), (12, 76), (18, 86), (4, 96)])]),
    'raiton/black_panther': lambda p: (dog(p.to(50, 52, 1.1), BLACK, W), [bolt(p, q, 4, PURPLE) for q in ([(22, 40), (8, 30), (16, 22), (2, 8)], [(26, 72), (12, 76), (18, 86), (4, 96)])]),
    'ranton/storm_hounds': lambda p: (dog(p.to(36, 34, .78), tones(0x4A7AD8), W), dog(p.to(60, 66, .86), tones(0x6AA8F0), W)),
    'doton/rock_hounds': lambda p: (dog(p.to(36, 34, .78), tones(0x6E4E34), GOLD[1]), dog(p.to(60, 66, .86), BROWN, GOLD[1])),
    'mokuton/wood_clone': lambda p: (man(p.to(50, 46, 1.15), BROWN, W), [p.stroke([(40 + i * 7, 40), (41 + i * 7, 62)], 2, BROWN[2], 1) for i in range(4)], p.form([(66, 12), (80, 2), (86, 12), (74, 20)], LEAF, True, 3)),
    'mokuton/wood_dragon': lambda p: (snake(p.to(44, 58, 1.0), BROWN), [p.stroke([(50, 48), (36, 34 - i * 8), (24, 32 - i * 12)], 7, BONE, 1) for i in range(2)], [p.form([(22 + i * 9, 70 - i * 2), (26 + i * 9, 56 - i * 3), (32 + i * 9, 68 - i * 2)], LEAF, False, 2) for i in range(2)]),
    'clan/finger_bone_bullets': lambda p: (hand(p.to(40, 66, .95, 24), SKIN, .6), [p.to(x, y, 1, 24).form([(-4, 12), (-5, 2), (0, -14), (5, 2), (4, 12)], BONE, True, 3) for x, y in ((46, 14), (63, 14), (78, 24), (90, 42))]),
    'futon/gale_blades': lambda p: [p.to(x, y, s, a).form([(-30, 10), (-14, -10), (8, -14), (30, 4), (10, -2), (-10, 2)], tones(0xA8F0D0), True, 3) for x, y, s, a in ((44, 24, 1.1, 20), (58, 52, 1.2, 10), (40, 82, 1.1, 24))],
    'hyoton/ice_prison': lambda p: (p.form([(20, 94), (12, 44), (30, 10), (52, 2), (76, 16), (88, 50), (80, 94)], tones(0x9CDCFF), False, 9), man(p.to(50, 54, .85), (rgb(0x8AAAC8), rgb(0x46688E), rgb(0x24405E))), p.stroke([(28, 30), (22, 70)], 4, W, 1), p.stroke([(70, 20), (62, 44)], 3, W, 1)),
    'jiton/iron_sand_bind': lambda p: (man(p.to(50, 46, 1.1), RED), [p.stroke([(18, y), (50, y + 9), (84, y - 4)], 12, BLACK, 8) for y in (44, 60, 78)]),
    'jinton/expanding_cube': lambda p: (p.form([(20, 30), (50, 16), (82, 30), (82, 72), (50, 88), (20, 72)], (W, rgb(0xE4ECFA), rgb(0xA8B8D8)), False, 2), p.stroke([(20, 30), (50, 44), (82, 30)], 3, W, 3), p.stroke([(50, 44), (50, 88)], 3, rgb(0x8898C0), 3), p.ball(50, 54, 9, WHITE), lines(p.to(50, 52), W, 12, 41, 50)),
    'jinton/scattered_grains': None,
}


def sages():
    def sage(p):
        face(p.to(50, 54, 1.1), lambda q: (q.flat([(4, -6), (22, -10), (23, 8), (5, 9)], ORANGE[1]), q.flat([(-4, -6), (-22, -10), (-23, 8), (-5, 9)], ORANGE[1]),
                                          [q.flat([(7 * s, 0), (20 * s, -3), (20 * s, 5), (8 * s, 6)], GOLD[1]) for s in (-1, 1)], pupils(q, GOLD[1], 'bar')), SKIN, tones(0xF0C030))

    def toad(p):
        frog(p.to(50, 54, 1.2))
        for s in (-1, 1):
            p.stroke([(50 + 20 * s, 64), (50 + 34 * s, 72)], 4, ORANGE[1], 1)
    return sage, toad


def find(path):
    """path: nature/name, or the name only for the ones under a longer folder."""
    d = SIGNS.get(path)
    if d is None:
        name = path.split('/')[-1]
        d = next((v for k, v in SIGNS.items() if v and k.split('/')[-1] == name), None) if path not in SIGNS else None
    sage, toad = sages()
    more = {'sage_mode': sage, 'toad_sage_mode': toad,
            'nature_gathering': lambda p: ([p.to(50, 50, 1, i * 30).stroke([(0, -48), (4, -32), (0, -18)], 6, TEAL[0], 1) for i in range(12)], frog(p.to(50, 54, .5))),
            'nature_purge': lambda p: (man(p.to(50, 50, .8), GREY), [p.to(50, 50, 1, i * 30).stroke([(0, -24), (5, -38), (0, -49)], 6, TEAL[0], 1) for i in range(12)]),
            'morning_peacock': lambda p: [flames(p.to(50, 88, 1, a), ORANGE, 2, 5, 74, abs(a)) for a in range(-75, 76, 25)] + [fist(p.to(50, 82, .8))]}
    return more.get(path.split('/')[-1]) or d


def draw(path):
    """The drawing for this jutsu, or None if what it really looks like is its picture."""
    d = find(path)
    if not d:
        return None
    p = Page()
    d(p)
    return p.im
