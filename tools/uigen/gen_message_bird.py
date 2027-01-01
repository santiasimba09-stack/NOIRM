"""The letters a messenger hawk brings (living/news/LetterItem, client/LetterScreen).

    python3 tools/uigen/gen_message_bird.py [out folder]

Writes textures/gui/news/scroll.png (256 x 256: the open sheet, the rolled letter, a rod, three loose feathers) and the item icon
textures/item/letter.png. The hawk itself is a model: tools/models/gen_hawk.py. Our own design.
"""
import math
import os
import random
import sys

from PIL import Image, ImageChops, ImageDraw, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "../../src/main/resources/assets/noirm/textures/gui/news")
S = 4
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


def icon():
    """16 x 16, by hand: a rolled sheet across the corner, its red band and seal."""
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    ink, lit, paper, dim = (58, 38, 28, 255), (250, 240, 214, 255), (228, 210, 172, 255), (188, 162, 118, 255)
    wood, wood2, red, red2, gold = (104, 50, 34, 255), (164, 92, 58, 255), (184, 36, 32, 255), (120, 18, 24, 255), (232, 182, 78, 255)
    for i in range(10):  # from low left to high right, five across
        x, y = 3 + i, 12 - i
        for k, c in ((-2, ink), (-1, lit), (0, paper), (1, dim), (2, ink)):
            for q in (0, 1):
                u, v = x + k + q, y + k
                if 0 <= u < 16 and 0 <= v < 16:
                    im.putpixel((u, v), c)
    for i, cs in ((4, (ink, red, red, red2, ink)), (5, (ink, red, gold, red2, ink)), (6, (ink, red, red, red2, ink))):
        for k, c in zip(range(-2, 3), cs):
            for q in (0, 1):
                im.putpixel((3 + i + k + q, 12 - i + k), c)
    for cx, cy in ((2, 13), (13, 2)):  # the rods' ends
        for k in range(-2, 3):
            u, v = cx + k, cy + k
            if 0 <= u < 16 and 0 <= v < 16:
                im.putpixel((u, v), ink if abs(k) == 2 else wood2 if k == -1 else wood)
                if u + 1 < 16:
                    im.putpixel((u + 1, v), ink if abs(k) == 2 else wood)
    return im


def main():
    out = sys.argv[1] if len(sys.argv) > 1 else OUT
    os.makedirs(out, exist_ok=True)
    s = Image.new("RGBA", (256, 256), (0, 0, 0, 0))
    s.paste(sheet(), (0, 0))
    s.paste(rolled(), (0, 128))
    s.paste(rod(), (240, 128))
    for i in range(3):
        p = Paper(32, 32)
        feather(p, (3, 16), turn((1, 0), i * 7 - 7), 25, 4.4, (112, 84, 66) if i != 1 else (196, 168, 134), (52, 40, 40), .9)
        s.paste(p.done(32, 32), (i * 32, 168))
    s.save(os.path.join(out, "scroll.png"), optimize=True)
    icon().save(os.path.join(out, "../../item/letter.png") if out == OUT else os.path.join(out, "letter.png"), optimize=True)


if __name__ == "__main__":
    main()
