"""The message bird and its scroll (client/NewsPopups): an ink hawk that flies across the top of the screen with a letter.

    python3 tools/uigen/gen_message_bird.py [out folder]

Writes textures/gui/news/bird.png (6 x 4 cells of 192 x 208: twelve wing beats with the letter in its claws, then the same twelve
without it, flying right) and scroll.png (256 x 256: the rolled letter, the open sheet, a rod, three loose feathers). Our own design.
"""
import math
import os
import random
import sys

from PIL import Image, ImageChops, ImageDraw, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "../../src/main/resources/assets/noirm/textures/gui/news")
W, H, S, BEATS = 192, 208, 4, 12
INK = (22, 18, 22)


def mix(a, b, t):
    return tuple(int(round(a[i] + (b[i] - a[i]) * t)) for i in range(3))


def add(a, b, k=1.0):
    return a[0] + b[0] * k, a[1] + b[1] * k


def turn(v, deg):
    c, s = math.cos(math.radians(deg)), math.sin(math.radians(deg))
    return v[0] * c - v[1] * s, v[0] * s + v[1] * c


def unit(v):
    n = math.hypot(*v) or 1
    return v[0] / n, v[1] / n


class Paper:
    def __init__(self, w, h):
        self.im = Image.new("RGBA", (w * S, h * S), (0, 0, 0, 0))
        self.d = ImageDraw.Draw(self.im)

    def poly(self, pts, c, edge=0.0, ink=INK):
        p = [(x * S, y * S) for x, y in pts]
        if edge:
            self.d.line(p + [p[0], p[1]], fill=ink + (255,), width=max(1, int(edge * S * 2)), joint="curve")
        self.d.polygon(p, fill=c + (255,))

    def line(self, pts, w, c=INK, a=255):
        self.d.line([(x * S, y * S) for x, y in pts], fill=c + (a,), width=max(1, int(w * S)), joint="curve")

    def disc(self, x, y, r, c, ry=None):
        ry = ry or r
        self.d.ellipse([(x - r) * S, (y - ry) * S, (x + r) * S, (y + ry) * S], fill=c + (255,))

    def done(self, w, h):
        """Smaller, with hard edges: drawn, not blurred."""
        im = self.im.resize((w, h), Image.LANCZOS)
        a = im.getchannel("A").point(lambda v: max(0, min(255, int((v - 70) * 2.2))))
        im.putalpha(a)
        return im


def feather(p, root, way, long, wide, c, tip=None, edge=0.8):
    """One feather: a slim leaf with a dark end, a pale shaft and an ink edge."""
    way = unit(way)
    side = (-way[1], way[0])
    shape = [(0, .35), (.15, .8), (.45, 1), (.75, .95), (.92, .6), (1, 0), (.93, -.45), (.75, -.75), (.4, -.8), (.12, -.6), (0, -.3)]
    pts = [add(add(root, way, long * a), side, wide * b) for a, b in shape]
    p.poly(pts, c, edge)
    if tip:
        cut = [(.66, .97), (.75, .95), (.92, .6), (1, 0), (.93, -.45), (.75, -.75), (.62, -.77), (.7, .1)]
        p.poly([add(add(root, way, long * a), side, wide * b * .95) for a, b in cut], tip)
    p.line([add(root, way, long * .08), add(root, way, long * .9)], .5, mix(c, (240, 226, 200), .45), 200)


def wing(p, root, beat, near, rng):
    """beat: 0 to 1 through one stroke. The arm leads, the hand follows a little late."""
    a1 = 40 * math.sin(beat * math.tau) + 8
    a2 = a1 + 27 * math.sin(beat * math.tau - 1.25)
    a3 = a2 + 20 * math.sin(beat * math.tau - 1.9)
    sign = 1 if near else -1
    tone = 1.0 if near else .62

    def reach(long, angle):  # a wing that points at us (or away) shows up lower (or higher) on the paper
        r = math.radians(angle)
        return .30 * long * math.cos(r) * (1 if near else .7), -long * math.sin(r) + sign * .36 * long * math.cos(r)

    elbow = add(root, reach(26, a1))
    wrist = add(elbow, reach(30, a2))
    end = add(wrist, reach(22, a3))
    line = [root, elbow, wrist, end]
    down = math.sin(beat * math.tau + math.pi / 2) < 0  # pressing on the air: the feathers bend up behind
    back = unit((-1, -.16 if down else .22))
    dark, mid, pale = mix((0, 0, 0), (52, 40, 40), tone), mix((0, 0, 0), (112, 84, 66), tone), mix((0, 0, 0), (196, 168, 134), tone)

    def along(t):
        t *= 3
        i = min(2, int(t))
        return (line[i][0] + (line[i + 1][0] - line[i][0]) * (t - i), line[i][1] + (line[i + 1][1] - line[i][1]) * (t - i))

    # long feathers of the hand: fanned from straight back to nearly along the wing
    hand = unit((end[0] - wrist[0], end[1] - wrist[1]))
    fan = []
    for i in range(9):
        t = i / 8
        way = unit((back[0] * (1 - t) + hand[0] * t * 1.35 - .25 * t, back[1] * (1 - t) + hand[1] * t * 1.35))
        fan.append((add(wrist, (end[0] - wrist[0], end[1] - wrist[1]), .15 + .85 * t), way, 40 - 5 * abs(t - .6)))
    for root_, way, long in reversed(fan):
        feather(p, root_, way, long, 3.6, mix(mid, dark, .35), dark)
    for i in range(10):  # feathers of the arm
        t = .60 - i * .062
        feather(p, along(t), turn(back, -3 + i * .8), 33 - i * .7, 4.0, mix(mid, pale, .12 + .1 * (i % 2)), dark)
    for row, (long, wide, c) in enumerate(((19, 3.8, mix(mid, dark, .25)), (11, 3.4, mix(mid, pale, .45)))):
        for i in range(13):  # rows of short feathers over the roots
            t = .92 - i * .073
            feather(p, along(t), turn(back, 6 if row else 0), long * (1 - .25 * max(0, t - .7) / .3), wide, mix(c, dark, rng.random() * .18), None, .55)
    lead = [add(q, (1.2, 0)) for q in line]
    p.line(lead, 5.2, INK)
    p.line(lead, 3.4, mix(mid, pale, .25))


def letter(p, x, y, lean):
    """The rolled letter in its claws."""
    a = turn((1, 0), lean)
    b = (-a[1], a[0])

    def box(u0, u1, v):
        return [add(add((x, y), a, u), b, w) for u, w in ((u0, -v), (u1, -v), (u1, v), (u0, v))]
    p.poly(box(-19, 19, 5.4), (228, 212, 176), .9)
    p.poly(box(-19, 19, 1.0), (246, 236, 208))
    p.poly([add(add((x, y), a, u), b, w) for u, w in ((-19, 2.8), (19, 2.8), (19, 5.4), (-19, 5.4))], (196, 174, 134))
    for e in (-21, 21):
        p.poly(box(e - 2.4, e + 2.4, 6.6), (92, 44, 32), .8)
    p.poly(box(-3.2, 3.2, 6.0), (176, 34, 30), .7)
    c = add((x, y), a, 0)
    p.line([c, add(add(c, b, 13), a, -4)], 1.4, (176, 34, 30))
    p.line([c, add(add(c, b, 15), a, 1)], 1.4, (176, 34, 30))


def bird(beat, carries):
    rng = random.Random(7)
    p = Paper(W, H)
    lift = -5 * math.sin(beat * math.tau + 2.2)  # the body rises as the wings press down
    cx, cy = 96, 104 + lift
    dark, mid, pale, cream = (52, 40, 40), (112, 84, 66), (196, 168, 134), (236, 220, 190)
    wing(p, (cx + 8, cy - 7), beat, False, rng)
    for i in range(6):  # tail
        feather(p, (cx - 26, cy + 1), turn((-1, .10), (i - 2.5) * 6.5 - 2), 40 - abs(i - 2.5) * 2, 4.2, mix(mid, pale, .15 * (i % 2)), dark)
    # body: a drop, deep at the breast
    out = [(38, -9), (30, -13), (14, -15), (-6, -12), (-26, -5), (-32, 0), (-24, 6), (-6, 14), (12, 17), (26, 13), (36, 5), (41, -2)]
    p.poly([(cx + x, cy + y) for x, y in out], mid, 1.1)
    p.poly([(cx + x, cy + y) for x, y in [(38, -2), (30, 1), (12, 4), (-10, 5), (-24, 5), (-6, 13), (12, 16), (25, 12), (35, 5)]], cream)
    for i in range(34):  # flecks on the breast, in brush dabs
        u, v = rng.uniform(-14, 32), rng.uniform(5, 14)
        if v < 15 - abs(u - 12) * .30:
            p.line([(cx + u, cy + v), (cx + u - 3.2, cy + v + 1.6)], 1.3, mix(mid, dark, rng.random()))
    for i in range(16):  # scales of the back
        u, v = rng.uniform(-22, 26), rng.uniform(-11, -2)
        p.line([(cx + u, cy + v), (cx + u - 5, cy + v + 1)], 1.1, mix(mid, dark, .5 + .5 * rng.random()))
    # legs and claws
    for k in (0, 1):
        lx = cx - 2 + k * 9
        p.poly([(lx - 6, cy + 11), (lx + 5, cy + 11), (lx + 2, cy + 21), (lx - 3, cy + 21)], mix(cream, pale, .5), .8)
        p.line([(lx - 1, cy + 20), (lx, cy + 26)], 3.4, INK)
        p.line([(lx - 1, cy + 20), (lx, cy + 26)], 2.0, (222, 164, 52))
    if carries:
        letter(p, cx + 3, cy + 30, -5)
    for k in (0, 1):
        lx = cx - 2 + k * 9
        for t in (-4, 0, 4):
            p.line([(lx, cy + 25), (lx + t, cy + 29), (lx + t * .9, cy + (33 if carries else 31))], 2.6, INK)
            p.line([(lx, cy + 25), (lx + t, cy + 29)], 1.5, (222, 164, 52))
    # head
    hx, hy = cx + 42, cy - 12
    p.poly([(hx - 12, hy + 9), (hx - 13, hy - 2), (hx - 7, hy - 9), (hx + 2, hy - 10.5), (hx + 9, hy - 7), (hx + 11, hy - 1), (hx + 8, hy + 6), (hx, hy + 10)], mid, 1.1)
    p.poly([(hx - 3, hy + 9), (hx + 1, hy + 2), (hx + 9, hy + 1), (hx + 8, hy + 6), (hx, hy + 10)], cream)
    p.poly([(hx - 13, hy - 1), (hx - 7, hy - 9), (hx + 2, hy - 10.5), (hx + 9, hy - 7), (hx + 4, hy - 5), (hx - 5, hy - 3)], dark)
    for i in range(3):  # crest
        feather(p, (hx - 7, hy - 6 + i * 2), turn((-1, -.35), -i * 13), 12 - i, 1.9, dark, None, .5)
    p.poly([(hx + 8.5, hy - 5), (hx + 15, hy - 4), (hx + 20, hy), (hx + 20, hy + 5.5), (hx + 16.5, hy + 2.6), (hx + 9, hy + 3)], (232, 176, 58), .9)
    p.poly([(hx + 16, hy - 3), (hx + 20, hy), (hx + 20, hy + 5.5), (hx + 17, hy + 1.5)], (70, 52, 44))
    p.disc(hx + 4, hy - 2.6, 2.9, INK)
    p.disc(hx + 4.3, hy - 2.6, 2.0, (250, 196, 60))
    p.disc(hx + 4.8, hy - 2.6, 1.0, INK)
    p.line([(hx - 1, hy - 5.8), (hx + 9, hy - 3.8)], 1.7, INK)
    wing(p, (cx + 11, cy - 5), beat, True, rng)
    return p.done(W, H)


def grain(im, seed, much):
    """Paper tooth: every spot a touch lighter or darker."""
    rng = random.Random(seed)
    n = Image.new("L", im.size)
    n.putdata([rng.randrange(256) for _ in range(im.size[0] * im.size[1])])
    n = ImageChops.add(n.filter(ImageFilter.GaussianBlur(.7)), n.filter(ImageFilter.GaussianBlur(5)), 2)
    lo, hi = im.convert("RGB").point(lambda v: int(v * (1 - much))), im.convert("RGB").point(lambda v: min(255, int(v * (1 + much))))
    out = Image.composite(hi, lo, n.point(lambda v: max(0, min(255, (v - 128) * 4 + 128)))).convert("RGBA")
    out.putalpha(im.getchannel("A"))
    return out


def rolled():
    p = Paper(112, 32)
    letter_ = Paper(112, 32)
    del letter_
    p.poly([(8, 5), (104, 5), (104, 25), (8, 25)], (226, 210, 174), 1.2)
    p.poly([(8, 7), (104, 7), (104, 11), (8, 11)], (246, 236, 210))
    p.poly([(8, 19), (104, 19), (104, 25), (8, 25)], (194, 171, 130))
    p.line([(8, 22), (104, 21)], .8, (150, 122, 84))
    for x in (4, 108):
        p.poly([(x - 3.4, 2), (x + 3.4, 2), (x + 3.4, 28), (x - 3.4, 28)], (96, 46, 32), 1.0)
        p.poly([(x - 1.6, 3), (x - .2, 3), (x - .2, 27), (x - 1.6, 27)], (168, 96, 62))
    p.poly([(47, 3.6), (65, 3.6), (65, 26.4), (47, 26.4)], (172, 32, 30), 1.0)
    p.poly([(47, 6), (65, 6), (65, 9), (47, 9)], (222, 78, 62))
    p.disc(56, 15, 7.4, INK)
    p.disc(56, 15, 6.4, (238, 222, 186))
    p.line([(52.5, 12), (56, 18.5), (59.5, 12)], 1.7, (150, 26, 26))
    p.line([(56, 18), (56, 11)], 1.5, (150, 26, 26))
    return grain(p.done(112, 32), 3, .07)


def sheet():
    w, h = 256, 128
    rng = random.Random(11)
    im = Image.new("RGBA", (w, h), (232, 217, 184, 255))
    d = ImageDraw.Draw(im, "RGBA")
    for _ in range(240):  # fibres
        x, y, a = rng.uniform(0, w), rng.uniform(0, h), rng.uniform(-.5, .5)
        n = rng.uniform(4, 15)
        d.line([(x, y), (x + n * math.cos(a), y + n * math.sin(a))], fill=((168, 140, 98, 80) if rng.random() < .6 else (250, 242, 220, 110)))
    for _ in range(5):  # old stains
        x, y, r = rng.uniform(0, w), rng.uniform(0, h), rng.uniform(12, 34)
        stain = Image.new("RGBA", (w, h), (0, 0, 0, 0))
        ImageDraw.Draw(stain).ellipse([x - r, y - r * .7, x + r, y + r * .7], fill=(170, 134, 84, 46))
        im = Image.alpha_composite(im, stain.filter(ImageFilter.GaussianBlur(5)))
    shade = Image.new("L", (w, h), 0)
    ImageDraw.Draw(shade).rectangle([10, 12, w - 10, h - 12], fill=255)
    shade = shade.filter(ImageFilter.GaussianBlur(9))
    im = Image.composite(im, Image.blend(im, Image.new("RGBA", (w, h), (120, 84, 46, 255)), .42), shade)
    im = grain(im, 5, .06)
    a = Image.new("L", (w, h), 255)
    da = ImageDraw.Draw(a)
    for y0, s in ((0, 1), (h - 1, -1)):  # edges worn by the wind
        depth = 1.0
        for x in range(w):
            depth = max(0, min(3.4, depth + rng.uniform(-.8, .8)))
            da.line([(x, y0), (x, y0 + s * int(depth))], fill=0)
            im.putpixel((x, max(0, min(h - 1, y0 + s * (int(depth) + 1)))), (104, 74, 44, 255))
    im.putalpha(a)
    return im


def rod():
    p = Paper(16, 128)
    p.poly([(4, 8), (12, 8), (12, 120), (4, 120)], (96, 46, 32), 1.0)
    p.poly([(5.4, 8), (7, 8), (7, 120), (5.4, 120)], (176, 104, 68))
    p.poly([(10.4, 8), (12, 8), (12, 120), (10.4, 120)], (58, 26, 22))
    for y in (6, 122):
        p.disc(8, y, 5.6, INK, 5)
        p.disc(8, y, 4.6, (206, 158, 72), 4)
        p.disc(6.6, y - 1.2, 1.5, (250, 226, 150))
    return p.done(16, 128)


def main():
    out = sys.argv[1] if len(sys.argv) > 1 else OUT
    os.makedirs(out, exist_ok=True)
    atlas = Image.new("RGBA", (W * 6, H * 4), (0, 0, 0, 0))
    for i in range(BEATS):
        for k, carries in enumerate((True, False)):
            n = i + k * BEATS
            atlas.paste(bird(i / BEATS, carries), (n % 6 * W, n // 6 * H))
    atlas.save(os.path.join(out, "bird.png"), optimize=True)
    s = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
    s.paste(sheet(), (0, 0))
    s.paste(rolled(), (0, 128))
    s.paste(rod(), (240, 128))
    for i in range(3):
        p = Paper(32, 32)
        feather(p, (3, 16), turn((1, 0), i * 7 - 7), 25, 4.4, (112, 84, 66) if i != 1 else (196, 168, 134), (52, 40, 40), .9)
        s.paste(p.done(32, 32), (i * 32, 168))
    s.save(os.path.join(out, "scroll.png"), optimize=True)


if __name__ == "__main__":
    main()
