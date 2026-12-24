"""The dojo behind you in the character creator, by day, at sunset and at night.

    python3 tools/uigen/gen_dojo.py [out folder]

Writes assets/noirm/textures/gui/creator/: sky_<time>.png (the garden through the open doors), room_<time>.png (walls, floor and
roof, with the doorway cut out) and front_<time>.png (what stands nearer than you). The screen slides the three a little against
each other (client/creator/Dojo). Painted like the people who stand in it (docs/ART_STYLE.md, "People"): flat tones with hard
edges, ink lines that taper, light as shapes. Everything is measured on a 1600 x 800 sheet; the doorway's middle is at 640.
"""
import math
import os
import random
import sys

import numpy as np
from PIL import Image, ImageChops, ImageDraw, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "../../src/main/resources/assets/noirm/textures/gui/creator")
W, H, S = 1600, 800, 2          # drawn twice as large
VX, VY = 640, 372               # where every line of the room runs to
L, R, TOP, FLOOR = 170, 1110, 128, 560   # the far wall
DL, DR, DT = 424, 856, 186      # the doorway

TIMES = {
    # wood: light, base, shade, dark, ink; paper: lit, base, shade
    "day": dict(sky=["#7fb4c9", "#9cc8d3", "#bcdcdb", "#dcebdc"], sun="#fbf6df", halo="#e9f0dc", sun_at=(640, 300, 104),
                far=["#8fb3b4", "#6f9a9b"], near=["#3f6f62", "#2c5349"], leaf=["#6c9a4f", "#48763f", "#2c4f35"], stone=["#b9bdb0", "#7f8a83", "#4b5a59"],
                sand=["#e6e0c6", "#cbc6ac"], wood=["#b98a5a", "#8a5f3d", "#5f3d2b", "#3a251f", "#160e10"], paper=["#f6ecd2", "#dcc9a4", "#a98e6c"],
                floor=["#e9cd95", "#a9764a", "#7b5036", "#523427", "#1c1213"], glow="#fff3cf", glow_a=0.55, wall=["#75614b", "#5a4939", "#3d3029"], lamp=0.25),
    "sunset": dict(sky=["#5b3558", "#a4455a", "#e0705a", "#f6b070"], sun="#ffe9b0", halo="#fbc27e", sun_at=(640, 330, 132),
                   far=["#8c3f55", "#6b3049"], near=["#4a2338", "#351a2c"], leaf=["#7a3a36", "#54272f", "#351a26"], stone=["#c57c62", "#7d4350", "#472839"],
                   sand=["#f0a273", "#c4695c"], wood=["#c0764a", "#87472f", "#592c25", "#35191d", "#140a0e"], paper=["#ffd59a", "#d98f62", "#93523f"],
                   floor=["#ffc27a", "#a95a38", "#74362b", "#481f22", "#190b10"], glow="#ffb765", glow_a=0.75, wall=["#6d3f36", "#4f2b2a", "#331a1e"], lamp=0.6),
    "night": dict(sky=["#0e1530", "#16224a", "#223566", "#365484"], sun="#eef3f4", halo="#5d7fa8", sun_at=(640, 292, 96),
                  far=["#1b2b52", "#142141"], near=["#0f1a33", "#0a1226"], leaf=["#28465a", "#182f45", "#0d1c30"], stone=["#6f88a4", "#34496a", "#182640"],
                  sand=["#7f9bb8", "#44608a"], wood=["#6d5a55", "#443540", "#2b2230", "#191421", "#08070e"], paper=["#c7b48c", "#7d7480", "#443f58"],
                  floor=["#8ba4bd", "#4a4350", "#322b3b", "#1f1a28", "#0a0810"], glow="#a9cbe8", glow_a=0.45, wall=["#3c3444", "#2a2433", "#1a1722"], lamp=1.0),
}


def rgb(c):
    c = c.lstrip("#")
    return tuple(int(c[i:i + 2], 16) for i in (0, 2, 4))


def mix(a, b, t):
    a, b = (rgb(v) if isinstance(v, str) else v for v in (a, b))
    return tuple(int(round(x + (y - x) * t)) for x, y in zip(a, b))


class Sheet:
    """A canvas twice the size, with the few brushes everything here is made of."""

    def __init__(self, fill=(0, 0, 0, 0)):
        self.im = Image.new("RGBA", (W * S, H * S), fill)
        self.d = ImageDraw.Draw(self.im)

    def poly(self, pts, c, a=255):
        c = rgb(c) if isinstance(c, str) else c
        if a >= 255:
            self.d.polygon([(x * S, y * S) for x, y in pts], fill=c + (255,))
        else:
            layer = Image.new("RGBA", self.im.size, c + (0,))
            ImageDraw.Draw(layer).polygon([(x * S, y * S) for x, y in pts], fill=c + (int(a),))
            self.im.alpha_composite(layer)
            self.d = ImageDraw.Draw(self.im)

    def box(self, x0, y0, x1, y1, c, a=255):
        self.poly([(x0, y0), (x1, y0), (x1, y1), (x0, y1)], c, a)

    def disc(self, x, y, r, c, ry=None):
        ry = r if ry is None else ry
        self.d.ellipse([(x - r) * S, (y - ry) * S, (x + r) * S, (y + ry) * S], fill=(rgb(c) if isinstance(c, str) else c) + (255,))

    def ink(self, pts, w, c, ends=(0.15, 0.15)):
        """A line that is thickest in the middle and tapers to its ends (what is left of the width there)."""
        c = rgb(c) if isinstance(c, str) else c
        pts = [np.array(p, float) for p in pts]
        n = len(pts)
        left, right = [], []
        for i, p in enumerate(pts):
            t = i / max(1, n - 1)
            d = pts[min(n - 1, i + 1)] - pts[max(0, i - 1)]
            d = d / (np.hypot(*d) or 1)
            k = w / 2 * min(1, ends[0] + (1 - ends[0]) * t * 4, ends[1] + (1 - ends[1]) * (1 - t) * 4)
            nrm = np.array([-d[1], d[0]]) * k
            left.append(tuple(p + nrm))
            right.append(tuple(p - nrm))
        self.poly(left + right[::-1], c)

    def line(self, x0, y0, x1, y1, w, c, ends=(0.15, 0.15), sag=0, steps=10):
        pts = []
        for i in range(steps + 1):
            t = i / steps
            pts.append((x0 + (x1 - x0) * t, y0 + (y1 - y0) * t + sag * 4 * t * (1 - t)))
        self.ink(pts, w, c, ends)

    def save(self, path, opaque=False, soft=0):
        im = self.im.resize((W, H), Image.LANCZOS)
        if soft:
            im = im.filter(ImageFilter.GaussianBlur(soft))
        if opaque:
            im = im.convert("RGB").quantize(224, method=Image.MEDIANCUT, dither=Image.NONE)
        im.save(path)


def out_of(x, y, k):
    """The point k times as far from the vanishing point (k > 1 comes nearer to you)."""
    return VX + (x - VX) * k, VY + (y - VY) * k


# ------------------------------------------------------------ outside

def garden(name, p):
    r = random.Random(7)
    s = Sheet(rgb(p["sky"][0]) + (255,))
    bands = p["sky"]
    for i, c in enumerate(bands[1:], 1):  # the sky in steps, each edge a slow wave
        y = [0, 170, 268, 352][i]
        pts = [(x, y + 9 * math.sin(x / 90 + i * 2) + 5 * math.sin(x / 37 + i)) for x in range(0, W + 20, 20)]
        s.poly(pts + [(W, H), (0, H)], c)
    x, y, rad = p["sun_at"]
    s.disc(x, y, rad + 26, mix(p["halo"], bands[2], 0.45))
    s.disc(x, y, rad + 12, p["halo"])
    s.disc(x, y, rad, p["sun"])
    if name == "night":
        for cx, cy, cr in ((-34, -22, 17), (24, 30, 22), (40, -34, 9), (-14, 44, 8), (-52, 26, 6)):
            s.disc(x + cx, y + cy, cr, mix(p["sun"], p["halo"], 0.28))
        for _ in range(150):
            a, b = r.uniform(300, 1000), r.uniform(120, 420)
            if (a - x) ** 2 + (b - y) ** 2 > (rad + 40) ** 2:
                q = r.choice((0.8, 0.8, 1.2, 1.9))
                s.poly([(a - q, b), (a, b - q * 1.6), (a + q, b), (a, b + q * 1.6)], mix(p["sun"], bands[1], r.uniform(0, 0.5)))
    for cy, cx, cw in ((236, 500, 210), (292, 815, 190), (372, 470, 170), (338, 640, 250), (214, 760, 120)):  # long flat clouds
        c = mix(p["halo"], bands[2], 0.25 if name != "night" else 0.7)
        for k in range(3):
            w = cw * (1 - 0.24 * k)
            yy = cy - k * 5
            s.poly([(cx - w / 2 + 14 * k, yy), (cx - w / 2 + 34, yy - 4), (cx + w / 2 - 50, yy - 5), (cx + w / 2, yy), (cx + w / 4, yy + 3), (cx - w / 4, yy + 3)], c)

    def ridge(base, amp, seed, c, lit=None):
        q = random.Random(seed)
        pts, x = [], 280
        up = True
        while x < 1020:
            pts.append((x, base - (amp * q.uniform(0.55, 1) if up else amp * q.uniform(0.05, 0.4))))
            x += q.uniform(28, 74)
            up = not up
        s.poly([(260, H)] + pts + [(1040, H)], c)
        if lit:
            for i in range(1, len(pts) - 1):
                if pts[i][1] < pts[i - 1][1] and pts[i][1] < pts[i + 1][1]:
                    a, b = pts[i], pts[i + 1]
                    s.poly([a, (a[0] + (b[0] - a[0]) * 0.7, a[1] + (b[1] - a[1]) * 0.7), (a[0] + 3, a[1] + (b[1] - a[1]) * 0.8 + 12)], lit)
    ridge(462, 96, 3, p["far"][0], mix(p["far"][0], p["halo"], 0.35))
    ridge(482, 52, 11, p["far"][1])
    # mist, then the garden wall of trees
    s.poly([(260, 470)] + [(x, 466 + 4 * math.sin(x / 40)) for x in range(260, 1040, 20)] + [(1040, 486), (260, 486)], mix(p["far"][0], p["halo"], 0.5))
    for cx, cy, rr, c in ((410, 486, 40, 0), (452, 494, 30, 1), (868, 484, 44, 0), (820, 495, 31, 1), (560, 501, 17, 1), (716, 500, 19, 1), (500, 500, 20, 0), (772, 500, 24, 0)):
        col = p["near"][c]
        for k in range(7):
            a = math.pi * (k / 6)
            s.disc(cx + math.cos(a) * rr * 0.72, cy - math.sin(a) * rr * 0.55, rr * 0.45, col)
        s.box(cx - rr, cy, cx + rr, 540, col)
        s.poly([(cx - rr * 0.6, cy - rr * 0.8), (cx - rr * 0.1, cy - rr), (cx + rr * 0.1, cy - rr * 0.72), (cx - rr * 0.4, cy - rr * 0.5)], mix(col, p["halo"], 0.22))
    s.box(260, 512, 1040, H, p["sand"][1])
    for i in range(7):  # raked sand
        yy = 517 + i * 6.4
        s.poly([(x, yy + 1.7 * math.sin(x / 22 + i)) for x in range(260, 1041, 10)] + [(x, yy + 3 + 1.7 * math.sin(x / 22 + i)) for x in range(1040, 259, -10)], p["sand"][0])
    for cx, cy, w, h in ((470, 536, 50, 34), (520, 541, 26, 17), (808, 538, 44, 27), (770, 544, 20, 11)):  # stones
        ink = mix(p["stone"][2], "#000000", 0.45)
        shape = [(-1, .4), (-.86, -.2), (-.45, -.82), (.1, -1), (.62, -.66), (.95, -.05), (1, .4)]
        s.poly([(cx + a * (w / 2 + 2), cy + b * (h * .62 + 2)) for a, b in shape], ink)
        s.poly([(cx + a * w / 2, cy + b * h * .62) for a, b in shape], p["stone"][1])
        s.poly([(cx + a * w / 2, cy + b * h * .62) for a, b in ((-.7, -.25), (-.4, -.76), (.08, -.92), (.3, -.62), (-.1, -.42), (-.35, .0))], p["stone"][0])
        s.poly([(cx + a * w / 2, cy + b * h * .62) for a, b in ((.4, -.5), (.62, -.6), (.93, -.02), (.98, .38), (.3, .38))], p["stone"][2])
    # a maple branch leaning in from the left, bamboo at the right
    bark = mix(p["leaf"][2], "#100808", 0.5)
    s.ink([(405, 252), (452, 246), (498, 256), (536, 248), (566, 254)], 8, bark, (1, .1))
    s.ink([(470, 249), (496, 226), (520, 220)], 4, bark, (.8, .1))
    for _ in range(80):
        a, b = r.uniform(410, 575), 0
        b = 246 + r.gauss(0, 15) - (a - 410) * 0.02
        q = r.uniform(5, 9)
        rot = r.uniform(0, 6.28)
        c = r.choice(p["leaf"])
        star = []
        for k in range(10):
            rr = q if k % 2 == 0 else q * 0.36
            star.append((a + math.cos(rot + k * math.pi / 5) * rr, b + math.sin(rot + k * math.pi / 5) * rr * 0.8))
        s.poly(star, c)
    for bx, lean, w in ((842, -8, 9), (822, -14, 7), (806, 5, 5)):
        c = mix(p["leaf"][1], p["leaf"][2], r.random())
        s.poly([(bx, 530), (bx + w, 530), (bx + w + lean, 150), (bx + lean, 150)], c)
        s.poly([(bx, 530), (bx + w * .35, 530), (bx + w * .35 + lean, 150), (bx + lean, 150)], mix(c, p["halo"], 0.3))
        for k in range(6):
            yy = 505 - k * 62 - w * 3
            xx = bx + lean * (530 - yy) / 380
            s.box(xx - 1, yy, xx + w + 1, yy + 2.5, p["leaf"][2])
            for q in range(4):
                a = r.uniform(-2.9, -0.2)
                n = r.uniform(22, 38)
                tip = (xx + math.cos(a) * n, yy - math.sin(a) * n * 0.35 + 9)
                s.poly([(xx, yy), ((xx + tip[0]) / 2, (yy + tip[1]) / 2 - 3), tip, ((xx + tip[0]) / 2, (yy + tip[1]) / 2 + 3)], r.choice(p["leaf"][:2]))
    return s


# ------------------------------------------------------------ the room

def beam(s, x0, y0, x1, y1, w, seed, grain=True, side="top"):
    """A straight timber seen from the front: a lit edge, a shaded edge, a few long strokes of grain, ink round it."""
    r = random.Random(seed)
    s.box(x0 - 1.6, y0 - 1.6, x1 + 1.6, y1 + 1.6, w[4])
    s.box(x0, y0, x1, y1, w[2])
    wide = x1 - x0 > y1 - y0
    if wide:
        h = y1 - y0
        s.box(x0, y1 - h * .34, x1, y1, w[1] if side == "bottom" else w[3])
        s.box(x0, y0, x1, y0 + max(1.5, h * .12), w[1])
        for _ in range(int((x1 - x0) / 46) if grain else 0):
            a, n = r.uniform(x0, x1 - 30), r.uniform(26, 120)
            yy = r.uniform(y0 + h * .2, y1 - h * .2)
            s.line(a, yy, min(x1 - 2, a + n), yy + r.uniform(-1, 1), 1.5, w[3])
    else:
        h = x1 - x0
        s.box(x1 - h * .34, y0, x1, y1, w[3])
        s.box(x0, y0, x0 + max(1.5, h * .16), y1, w[1])
        for _ in range(int((y1 - y0) / 46) if grain else 0):
            a, n = r.uniform(y0, y1 - 30), r.uniform(26, 120)
            xx = r.uniform(x0 + h * .25, x1 - h * .2)
            s.line(xx, a, xx + r.uniform(-1, 1), min(y1 - 2, a + n), 1.5, w[3])


def shoji(s, x0, y0, x1, y1, p, cols, rows, lit):
    """A paper door: the paper glows where the light is behind it."""
    w = p["wood"]
    s.box(x0 - 2, y0 - 2, x1 + 2, y1 + 2, w[4])
    s.box(x0, y0, x1, y1, w[2])
    s.box(x0, y0, x0 + 3, y1, w[1])
    a0, b0, a1, b1 = x0 + 8, y0 + 9, x1 - 8, y1 - 62
    s.box(a0, b0, a1, b1, p["paper"][1])
    # the light comes slanting through
    m = (a1 - a0)
    s.poly([(a0, b0 + 40), (a0 + m * .7, b0), (a1, b0), (a1, b0 + (b1 - b0) * .42), (a0, b0 + (b1 - b0) * .78)], p["paper"][0] if lit else mix(p["paper"][1], p["paper"][0], .5))
    s.box(a0, b1 - 26, a1, b1, p["paper"][2])
    for i in range(cols + 1):
        x = a0 + (a1 - a0) * i / cols
        s.box(x - 1.4, b0, x + 1.4, b1, w[3])
    for i in range(rows + 1):
        y = b0 + (b1 - b0) * i / rows
        s.box(a0, y - 1.3, a1, y + 1.3, w[3])
    s.box(a0, y1 - 54, a1, y1 - 8, w[1])
    s.poly([(a0, y1 - 54), (a1, y1 - 54), (a1, y1 - 44), (a0 + 6, y1 - 30), (a0, y1 - 14)], w[0])
    s.box(a0, y1 - 12, a1, y1 - 8, w[3])


def room(name, p):
    r = random.Random(21)
    s = Sheet()
    w, f, wall = p["wood"], p["floor"], p["wall"]
    ink = w[4]
    # ---- roof: boards running away from you, crossed by rafters
    s.poly([(0, 0), (W, 0), out_of(R, TOP, 3), (R, TOP), (L, TOP), out_of(L, TOP, 3)], w[3])
    for i in range(15):
        a = L + (R - L) * i / 14
        s.poly([(a - 1, TOP), (a + 1, TOP), out_of(a + 1, TOP, 3.4), out_of(a - 1, TOP, 3.4)], ink)
        if i % 3 == 1:
            b = a + (R - L) / 14
            s.poly([(a + 1, TOP), (b - 1, TOP), out_of(b - 1, TOP, 3.4), out_of(a + 1, TOP, 3.4)], mix(w[3], w[2], .45))
    for k in (1.0, 1.24, 1.62):
        (x0, y0), (x1, _) = out_of(L, TOP, k), out_of(R, TOP, k)
        t = 15 * k
        s.box(x0 - 60, y0 - t - 2, x1 + 60, y0 + 2, ink)
        s.box(x0 - 60, y0 - t, x1 + 60, y0, w[2])
        s.box(x0 - 60, y0 - t * .3, x1 + 60, y0, mix(w[1], p["glow"], .12))
    # ---- side walls: plaster between posts, wainscot below
    for sx, sign in ((L, -1), (R, 1)):
        s.poly([(sx, TOP), out_of(sx, TOP, 3), out_of(sx, FLOOR, 3), (sx, FLOOR)], wall[2])
        s.poly([(sx, TOP + 150), out_of(sx, TOP + 150, 3), out_of(sx, FLOOR, 3), (sx, FLOOR)], w[3])
        for k in range(26):  # wainscot boards
            q = 1.0 + 0.045 * k * (1 + k * .06)
            a, b = out_of(sx, TOP + 152, q), out_of(sx, FLOOR, q)
            s.poly([a, b, (b[0] + sign * 1.6 * q, b[1]), (a[0] + sign * 1.6 * q, a[1])], ink)
            if k % 4 == 2:
                q2 = 1.0 + 0.045 * (k + 1) * (1 + (k + 1) * .06)
                c, d = out_of(sx, FLOOR, q2), out_of(sx, TOP + 152, q2)
                s.poly([a, b, c, d], mix(w[3], w[2], .5))
        a, b = out_of(sx, TOP + 146, 3), out_of(sx, TOP + 158, 3)
        s.poly([(sx, TOP + 146), a, b, (sx, TOP + 158)], w[2])
        s.poly([(sx, TOP + 157), b, (b[0], b[1] + 4), (sx, TOP + 159)], ink)
        for q0, q1 in ((1.0, 1.035), (1.42, 1.5), (2.1, 2.24)):  # posts
            pts = [out_of(sx, TOP, q0), out_of(sx, TOP, q1), out_of(sx, FLOOR, q1), out_of(sx, FLOOR, q0)]
            s.poly([(x + sign * -2, y) for x, y in pts[:1]] + [(pts[1][0] + sign * 2, pts[1][1]), (pts[2][0] + sign * 2, pts[2][1]), (pts[3][0] - sign * 2, pts[3][1])], ink)
            s.poly(pts, w[2])
            m0, m1 = out_of(sx, TOP, q0 + (q1 - q0) * .3), out_of(sx, FLOOR, q0 + (q1 - q0) * .3)
            s.poly([pts[0], m0, m1, pts[3]], w[1])
    # ---- the far wall
    s.box(L, TOP, R, FLOOR, wall[1])
    s.poly([(L, TOP), (R, TOP), (R, TOP + 16), (L, TOP + 28)], wall[2])
    # painted sliding doors either side: gold leaf, for the clan's own painting (drawn over it by the screen)
    for x0, x1 in ((L + 18, 316), (964, R - 18)):
        s.box(x0 - 3, DT - 3, x1 + 3, FLOOR, ink)
        s.box(x0, DT, x1, FLOOR - 4, w[3])
        s.box(x0 + 6, DT + 6, x1 - 6, FLOOR - 12, p["paper"][2])
        g = mix(p["paper"][2], p["paper"][1], .55)
        for i in range(3):  # squares of leaf
            for j in range(8):
                a = x0 + 6 + (x1 - x0 - 12) * i / 3
                b = DT + 6 + (FLOOR - 18 - DT) * j / 8
                if (i * 3 + j * 5) % 4:
                    s.box(a + .7, b + .7, a + (x1 - x0 - 12) / 3 - .7, b + (FLOOR - 18 - DT) / 8 - .7, g if (i + j) % 2 else mix(g, p["paper"][2], .5))
        s.disc((x0 + 14) if x0 > VX else (x1 - 14), 400, 6, ink)
        s.disc((x0 + 14) if x0 > VX else (x1 - 14), 400, 4, w[1])
    # the opened paper doors
    shoji(s, 326, DT, DL - 2, FLOOR - 4, p, 3, 8, True)
    shoji(s, DR + 2, DT, 954, FLOOR - 4, p, 3, 8, True)
    # carved boards over the doors, a long lintel, a sill
    s.box(L, TOP + 14, R, DT - 12, wall[1])
    for i in range(7):
        a = L + 16 + i * (R - L - 32) / 7
        b = a + (R - L - 32) / 7 - 10
        s.box(a - 2, TOP + 18, b + 2, DT - 16, ink)
        s.box(a, TOP + 20, b, DT - 18, w[3])
        for k in range(5):  # waves cut through them
            cx = a + (b - a) * (k + .5) / 5
            s.d.arc([(cx - 14) * S, (TOP + 22) * S, (cx + 14) * S, (TOP + 50) * S], 180, 360, fill=rgb(mix(w[1], p["glow"], .2)) if isinstance(mix(w[1], p["glow"], .2), str) else mix(w[1], p["glow"], .2) + (255,), width=5)
            s.d.arc([(cx - 7) * S, (TOP + 29) * S, (cx + 7) * S, (TOP + 43) * S], 180, 360, fill=mix(w[2], p["glow"], .1) + (255,), width=4)
    beam(s, L, DT - 14, R, DT, w, 5, side="bottom")
    beam(s, L, TOP, R, TOP + 14, w, 6)
    for x in (L, 316, 954, R - 16):
        beam(s, x, TOP, x + (16 if x in (L, R - 16) else 10), FLOOR, w, int(x))
    s.box(DL - 4, FLOOR - 8, DR + 4, FLOOR + 1, w[1])
    s.box(DL - 4, FLOOR - 8, DR + 4, FLOOR - 5.5, w[0])
    # ---- the floor: long polished boards
    edge = out_of(L, FLOOR, 4), out_of(R, FLOOR, 4)
    s.poly([(L, FLOOR), (R, FLOOR), edge[1], edge[0]], f[2])
    n = 22
    for i in range(n):
        a, b = L + (R - L) * i / n, L + (R - L) * (i + 1) / n
        tone = [f[2], mix(f[2], f[1], .35), mix(f[2], f[3], .3)][(i * 7) % 3]
        s.poly([(a, FLOOR), (b, FLOOR), out_of(b, FLOOR, 4), out_of(a, FLOOR, 4)], tone)
    # the doorway's light lies on it
    lit = [(DL + 4, FLOOR), (DR - 4, FLOOR), out_of(DR + 26, FLOOR, 2.05), out_of(DL - 26, FLOOR, 2.05)]
    layer = Sheet()
    layer.poly(lit, f[1])
    layer.poly([(DL + 40, FLOOR), (DR - 40, FLOOR), out_of(DR - 30, FLOOR, 1.78), out_of(DL + 30, FLOOR, 1.78)], mix(f[1], f[0], .55))
    layer.poly([(DL + 96, FLOOR), (DR - 96, FLOOR), out_of(DR - 104, FLOOR, 1.5), out_of(DL + 104, FLOOR, 1.5)], f[0])
    s.im.alpha_composite(layer.im)
    s.d = ImageDraw.Draw(s.im)
    for i in range(n + 1):  # seams, and where boards meet end to end
        a = L + (R - L) * i / n
        c = f[3] if DL < a < DR else f[4]
        s.poly([(a - .5, FLOOR), (a + .5, FLOOR), out_of(a + .5, FLOOR, 4), out_of(a - .5, FLOOR, 4)], c)
        if i < n:
            q = 1.12 + ((i * 37) % 23) / 23 * 1.3
            b = L + (R - L) * (i + 1) / n
            p0, p1 = out_of(a, FLOOR, q), out_of(b, FLOOR, q)
            s.poly([p0, p1, (p1[0], p1[1] + 1.6 * q), (p0[0], p0[1] + 1.6 * q)], c)
            for _ in range(3):  # grain, along the board
                u = a + (b - a) * r.uniform(.2, .8)
                q0 = r.uniform(1.05, 1.9)
                q1 = q0 + r.uniform(.1, .35)
                s.line(*out_of(u, FLOOR, q0), *out_of(u, FLOOR, q1), 1.1 * q0, mix(f[3], f[2], .4) if c == f[4] else mix(f[1], f[2], .6))
    s.poly([(L, FLOOR), (DL - 4, FLOOR), (DL - 14, FLOOR + 9), (L - 9, FLOOR + 7)], f[3])  # shadow along the wall
    s.poly([(R, FLOOR), (DR + 4, FLOOR), (DR + 14, FLOOR + 9), (R + 9, FLOOR + 7)], f[3])
    # ---- cut the doorway out
    hole = Image.new("L", s.im.size, 255)
    ImageDraw.Draw(hole).rectangle([DL * S, DT * S, DR * S, (FLOOR - 8) * S], fill=0)
    alpha = ImageChops.multiply(s.im.getchannel("A"), hole)
    s.im.putalpha(alpha)
    # the frame round it, inside edges lit
    s.d = ImageDraw.Draw(s.im)
    s.box(DL - 6, DT, DL, FLOOR - 8, w[1])
    s.box(DL - 1.6, DT, DL, FLOOR - 8, mix(w[0], p["glow"], .4))
    s.box(DR, DT, DR + 6, FLOOR - 8, w[1])
    s.box(DR, DT, DR + 1.6, FLOOR - 8, mix(w[0], p["glow"], .4))
    # corners of the room fall into the dark
    a = np.array(s.im)
    yy, xx = np.mgrid[0:H * S, 0:W * S].astype(np.float32) / S
    d = np.hypot((xx - VX) / 760, (yy - 430) / 520)
    for edge_at, k in ((.86, .84), (1.06, .8), (1.3, .78)):  # in steps, like everything
        wob = edge_at + .012 * np.sin(xx / 31) + .012 * np.sin(yy / 23)
        a[..., :3] = np.where((d > wob)[..., None], a[..., :3] * k, a[..., :3]).astype(np.uint8)
    s.im = Image.fromarray(a)
    return s


# ------------------------------------------------------------ nearer than you

def front(name, p):
    s = Sheet()
    w = p["wood"]
    for cx, cy, k in ((228, 640, 1.0), (1052, 640, 1.0)):  # floor lamps: paper in a black frame
        x0, x1, y0, y1 = cx - 30 * k, cx + 30 * k, cy - 128 * k, cy - 14 * k
        on = p["lamp"]
        glow = mix(p["paper"][1], "#ffc56a", .35 + .5 * on)
        s.disc(cx, cy + 3, 48 * k, mix(w[4], p["floor"][3], .3), 9 * k)
        s.box(x0 - 3, y0 - 3, x1 + 3, y1 + 3, w[4])
        s.box(x0, y0, x1, y1, glow)
        s.poly([(cx - 14 * k, y1), (cx + 14 * k, y1), (cx + 17 * k, cy - 66 * k), (cx, cy - 104 * k), (cx - 17 * k, cy - 66 * k)], mix(glow, "#fff2c8", .25 + .6 * on))
        s.box(x0, y0, x0 + 8, y1, mix(glow, w[2], .4))
        for q in (0, 1):
            xx = x0 + (x1 - x0) * (1 + q) / 3
            s.box(xx - 1.3, y0, xx + 1.3, y1, w[3])
        for q in range(1, 4):
            yy = y0 + (y1 - y0) * q / 4
            s.box(x0, yy - 1.3, x1, yy + 1.3, w[3])
        for xx in (x0 - 4, x1):
            s.box(xx, y0 - 10, xx + 5, cy, w[4])
            s.box(xx + 1, y0 - 8, xx + 2.4, cy - 2, w[2])
        s.box(x0 - 10, y0 - 12, x1 + 11, y0 - 5, w[4])
        s.box(x0 - 8, y0 - 11, x1 + 9, y0 - 9.4, w[1])
    return s


def main():
    out = sys.argv[1] if len(sys.argv) > 1 else OUT
    os.makedirs(out, exist_ok=True)
    for name, p in TIMES.items():
        garden(name, p).save(os.path.join(out, f"sky_{name}.png"), opaque=True)
        room(name, p).save(os.path.join(out, f"room_{name}.png"))
        front(name, p).save(os.path.join(out, f"front_{name}.png"))


if __name__ == "__main__":
    main()
