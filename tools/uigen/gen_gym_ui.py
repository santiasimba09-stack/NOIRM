"""What the screen shows while you train: brush numbers, the ink ring that closes, the little ink figure whose tired parts darken, and a picture for every exercise.

    python3 tools/uigen/gen_gym_ui.py [out folder]

Writes textures/gui/gym/{digits,ring,sweep,figure,moves}.png (and moves.json: which cell is which exercise). client/workout/GymHud and GymWheel draw them.
"""
import json
import math
import os
import random
import sys

from PIL import Image, ImageChops, ImageDraw, ImageFilter

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
sys.path.insert(0, os.path.join(HERE, "../animgen"))
from gen_creator_ui import Piece  # noqa: E402

OUT = os.path.join(HERE, "../../src/main/resources/assets/noirm/textures/gui/gym")

# each digit as strokes on a field 0..1 across and down
DIGITS = {
    "0": [[(.52, .10), (.24, .24), (.15, .56), (.34, .90), (.66, .88), (.86, .54), (.74, .20), (.44, .12)]],
    "1": [[(.30, .26), (.52, .10), (.51, .50), (.50, .92)]],
    "2": [[(.20, .28), (.44, .10), (.74, .22), (.66, .48), (.38, .72), (.18, .88)], [(.18, .87), (.52, .82), (.86, .88)]],
    "3": [[(.22, .18), (.56, .10), (.74, .28), (.44, .46)], [(.42, .46), (.80, .60), (.70, .86), (.38, .92), (.17, .80)]],
    "4": [[(.58, .08), (.36, .36), (.13, .64), (.50, .62), (.88, .60)], [(.64, .34), (.62, .64), (.60, .94)]],
    "5": [[(.34, .14), (.29, .46), (.58, .44), (.80, .64), (.62, .90), (.20, .86)], [(.33, .14), (.58, .13), (.82, .10)]],
    "6": [[(.68, .08), (.36, .32), (.18, .64), (.36, .91), (.70, .84), (.76, .60), (.50, .52), (.24, .68)]],
    "7": [[(.15, .17), (.50, .15), (.84, .12), (.62, .46), (.44, .92)]],
    "8": [[(.70, .18), (.40, .10), (.24, .28), (.52, .48), (.80, .70), (.56, .92), (.22, .80), (.36, .56), (.70, .34), (.68, .18)]],
    "9": [[(.74, .28), (.46, .12), (.22, .32), (.44, .52), (.74, .38), (.75, .28), (.70, .60), (.50, .93)]],
}


def dry(piece, seed, much):
    """Bristle lines and specks: white scratches cut out of the ink."""
    r = random.Random(seed)
    w, h = piece.im.size
    d = ImageDraw.Draw(piece.im)
    for _ in range(much):
        x, y, a, n = r.uniform(0, w), r.uniform(h * .2, h), r.uniform(-.5, .5) + math.pi / 2, r.uniform(.04, .16) * h
        d.line([(x, y), (x + math.cos(a) * n, y + math.sin(a) * n)], fill=(0, 0, 0, 0), width=r.choice((3, 4, 6)))


def digits():
    w, h = 22, 28
    out = Image.new("RGBA", (w * 3 * 10, h * 3))
    for i, strokes in DIGITS.items():
        p = Piece(w, h)
        for k, s in enumerate(strokes):
            p.stroke([(1.5 + x * (w - 3), 1.5 + y * (h - 3)) for x, y in s], 5.2, "#ffffff", ends=(.55, .12))
        dry(p, 40 + int(i), 9)
        out.alpha_composite(p.done(), (int(i) * w * 3, 0))
    return out


def ring():
    """Two cells: the resting ring, thick, drawn in one pull of the brush; and the thin one that closes on it."""
    n = 64
    out = Image.new("RGBA", (n * 3 * 2, n * 3))
    p = Piece(n, n)
    pts = [(32 + 24 * math.cos(-1.2 + i / 60 * 6.75) * (1 + .012 * math.sin(i * .9)), 32 + 24 * math.sin(-1.2 + i / 60 * 6.75)) for i in range(61)]
    p.stroke(pts, 4.6, "#ffffff", ends=(.5, .05), smooth=False)
    dry(p, 5, 26)
    out.alpha_composite(p.done(), (0, 0))
    p = Piece(n, n)
    pts = [(32 + 28 * math.cos(i / 90 * 2 * math.pi), 32 + 28 * math.sin(i / 90 * 2 * math.pi)) for i in range(92)]
    p.stroke(pts, 1.5, "#ffffff", ends=(1, 1), smooth=False)
    out.alpha_composite(p.done(), (n * 3, 0))
    return out


def figure():
    """Five cells of a standing body in brush strokes: head and outline, arms, legs, core, lungs."""
    w, h = 26, 40
    cells = [Piece(w, h) for _ in range(5)]
    base, arms, legs, core, lungs = cells
    base.disc(13, 5.4, 3.6, "#ffffff", 4)
    for s in (-1, 1):
        arms.stroke([(13 + s * 5.0, 11.6), (13 + s * 7.8, 17.0), (13 + s * 9.0, 24.4)], 3.8, "#ffffff", ends=(.8, .35))
        legs.stroke([(13 + s * 2.4, 23.6), (13 + s * 3.6, 30.6), (13 + s * 4.2, 38.4)], 4.6, "#ffffff", ends=(.8, .4))
        lungs.stroke([(13 + s * 2.3, 10.6), (13 + s * 3.1, 13.0), (13 + s * 2.6, 15.8)], 4.0, "#ffffff", ends=(.6, .6))
    core.stroke([(13, 16.6), (13, 19.6), (13, 22.8)], 7.4, "#ffffff", ends=(.8, .8))
    out = Image.new("RGBA", (w * 3 * 5, h * 3))
    for i, c in enumerate(cells):
        dry(c, 60 + i, 3)
        out.alpha_composite(c.done(), (i * w * 3, 0))
    return out


# which moment of the movement tells what it is, and from where it is seen
MOMENT = {"pushup": .32, "pushup_one": .3, "plank": 0, "situp": .22, "squat": .5, "handstand": .1, "handstand_one": .1, "burpee": .1, "jumprope": .25, "press": .08, "press_one": 0,
          "deadlift": .4, "front_squat": .4, "back_squat": .4, "row": .3, "curl": .5, "hammer": .5, "pullup": .1, "crawl": .2, "breaststroke": .3, "butterfly": .3, "backstroke": .2,
          "tread": .2, "stance": 0, "stretch": .25, "balance": .25, "post": .2, "wooden_man": .2, "dodge": .25, "climb": .3, "climb_one": .3, "carry": 0, "handwalk": .2, "run": 0,
          "seals": .2, "kata": .4, "tree_run": .25, "listen": 0, "leaves": .25, "sit": 0, "iron_body": 0, "arm_wrestle": .5, "read": 0}
VIEW = {"iron_body": 35, "arm_wrestle": 40, "seals": 20, "listen": 25, "leaves": 20, "sit": 40, "balance": 20, "stance": 30, "dodge": 10, "press": 40, "press_one": 25, "jumprope": 25, "breaststroke": 50, "tread": 25, "back_squat": 40, "climb": 125, "climb_one": 125, "carry": 40}
STONE = {"press": ((-5, 28, -4), (5, 37, 5)), "press_one": ((-9, 28, -3), (-2, 35, 4)), "deadlift": ((-5, 0, 2), (5, 9, 11)), "front_squat": ((-5, 9, 4), (5, 18, 12)),
         "row": ((-5, 3, 2), (5, 11, 10)), "curl": ((-4, 17, 5), (4, 24, 12)), "back_squat": ((-15, 16, -6), (15, 20, -2)), "carry": ((-6, 28, -5), (6, 38, 6)),
         "hammer": ((-3, 24, -14), (3, 30, -6)), "pullup": ((-14, 38, -1), (14, 40, 1)), "post": ((-2, 0, 13), (2, 26, 16)), "wooden_man": ((-3, 0, 11), (3, 28, 16)),
         "climb": ((-10, 0, 7), (10, 34, 10)), "climb_one": ((-10, 0, 7), (10, 34, 10)), "balance": ((-2, -9, -2), (3, 0, 3))}


def moves():
    import gen_gym
    import gym
    from gen_gym import ALL, Step
    ALL["run"] = (lambda p: Step((0, 11.4, 0), torso=(22, 0, 0), waist=4, head=(-16, 0, 0), rh=dict(rot=(-70, 0, 6), bend=96), lh=dict(rot=(46, 0, -6), bend=84),
                                 rf=dict(rot=(46, 0, 0), bend=74), lf=dict(rot=(-58, 0, 0), bend=46)), {})
    n, across = 96, 8
    names = [k for k in MOMENT if k in ALL]
    out = Image.new("RGBA", (n * across, n * ((len(names) + across - 1) // across)))
    where = {}
    for i, name in enumerate(names):
        f, kw = ALL[name]
        # a cheap single pose: solve only that moment
        anim = gym.bake("tmp", lambda p, f=f, name=name: f(MOMENT[name]), ticks=4, steps=1, loop=False)
        big = Image.new("RGB", (n * 4, n * 4), (255, 255, 255))
        flat = gym.draw
        stone = [((120, 120, 120),) + STONE[name]] if name in STONE else []
        flat(big, anim.frames[0][1], n * 2, n * 3.25, n * 4 / 56, VIEW.get(name, 62), extra=stone)
        # the floor away, the tones to three greys, an ink line round it
        px = big.load()
        mask = Image.new("L", big.size, 0)
        mp = mask.load()
        for y in range(big.size[1]):
            for x in range(big.size[0]):
                c = px[x, y]
                if c not in ((255, 255, 255), (232, 228, 216), (200, 194, 180)):
                    mp[x, y] = 255
        grey = big.convert("L").point(lambda v: 60 if v < 70 else 150 if v < 118 else 205 if v < 165 else 250)
        edge = mask.filter(ImageFilter.MaxFilter(9))
        icon = Image.merge("RGBA", (grey, grey, grey, mask))
        ink = Image.new("RGBA", big.size, (20, 14, 14, 0))
        ink.putalpha(edge)
        ink.alpha_composite(icon)
        box = edge.getbbox()
        cut = ink.crop(box)
        k = min((n - 8) * 4 / cut.size[0], (n - 8) * 4 / cut.size[1], 1.35)
        cut = cut.resize((max(1, int(cut.size[0] * k / 4)), max(1, int(cut.size[1] * k / 4))), Image.LANCZOS)
        cx, cy = (i % across) * n, (i // across) * n
        out.alpha_composite(cut, (cx + (n - cut.size[0]) // 2, cy + (n - cut.size[1]) // 2))
        where[name] = i
    return out, where


def sweep():
    """One wide pull of a big brush, left to right: full where it lands, split into bristles where it runs dry. The ground under records and good mornings."""
    import numpy as np
    w, h, r = 512, 160, np.random.default_rng(66)

    def smooth(a, k):
        return np.convolve(np.pad(a, k, mode="edge"), np.ones(2 * k + 1) / (2 * k + 1), "same")[k:-k]
    y, x = np.mgrid[0:h, 0:w].astype(float)
    top, low = 12 + smooth(r.normal(0, 26, w), 9) * .8 + 7 * np.cos(np.linspace(0, 5, w)), h - 13 + smooth(r.normal(0, 26, w), 9) * .8 + 6 * np.sin(np.linspace(1, 5, w))
    a = np.clip((y - top) / 2.5, 0, 1) * np.clip((low - y) / 2.5, 0, 1)
    rows = smooth(r.normal(0, 1, h), 1) * 1.7
    left = 15 + rows * 9 + 20 * np.abs(np.linspace(-1, 1, h)) ** 2.4
    right = w - 58 + smooth(r.normal(0, 1, h), 2) * 62
    a *= np.clip((x - left[:, None]) / 3, 0, 1) * np.clip((right[:, None] - x) / 5, 0, 1)
    dry_ = smooth(r.normal(0, 1, h), 1) * 1.4
    split = np.clip((x / w - .62) * 2.4, 0, 1) * (dry_[:, None] > .35) + np.clip((x / w - .35) * .8, 0, 1) * (dry_[:, None] > 1.25)
    a *= 1 - .85 * np.clip(split, 0, 1)
    grain = Image.fromarray((r.random((h // 2, w // 6)) * 255).astype("uint8")).resize((w, h), Image.BILINEAR)
    a *= .84 + .16 * np.asarray(grain) / 255
    im = np.full((h, w, 4), 255, "uint8")
    im[..., 3] = (a * 255).astype("uint8")
    return Image.fromarray(im)


def paper(w, h, seed, tint=(226, 211, 178), spine=False, specks=26):
    """Rough old paper with thumbed corners and a ragged edge."""
    import numpy as np
    r = np.random.default_rng(seed)

    def cloud(n, a):
        t = Image.fromarray((r.random((h // n + 2, w // n + 2)) * 255).astype("uint8")).resize((w, h), Image.BICUBIC)
        return (np.asarray(t) / 255. - .5) * a
    y, x = np.mgrid[0:h, 0:w].astype(float)
    base = np.zeros((h, w, 3)) + tint
    shade = cloud(40, 26) + cloud(9, 12) + cloud(2, 10) + r.normal(0, 3.2, (h, w))
    if spine:
        spine = np.abs(x - w / 2)
        shade -= 74 * np.exp(-spine / 7) - 12 * np.exp(-((spine - 17) / 9) ** 2)
    edge = np.minimum(np.minimum(x, w - 1 - x), np.minimum(y, h - 1 - y))
    shade -= 46 * np.exp(-edge / 6)
    for cx, cy, k in ((10, h - 8, 34), (w - 9, h - 10, 38), (w - 12, 8, 20)):  # thumbed corners
        shade -= k * np.exp(-((x - cx) ** 2 + (y - cy) ** 2) / 700)
    im = np.clip(base + shade[..., None] * (1, 1.04, 1.16), 0, 255)
    out = np.dstack([im, np.full((h, w), 255.)])
    ragged = 2 + np.abs(cloud(5, 5))
    out[..., 3] = np.where(edge < ragged, 0, 255)
    img = Image.fromarray(out.astype("uint8"))
    d = ImageDraw.Draw(img)
    if spine is not False:
        for yy in range(14, h - 12, 22):  # the thread
            d.line((w / 2 - 1, yy, w / 2 - 1, yy + 11), fill=(92, 40, 32, 255), width=2)
    for _ in range(specks):  # ink from the brush
        px, py, s = r.integers(12, w - 12), r.integers(10, h - 10), r.choice([.5, .5, 1, 1.4])
        d.ellipse((px - s, py - s, px + s, py + s), fill=(60, 44, 36, 110))
    return img


def journal():
    """An open notebook, 384 by 236."""
    w, h = 376, 228
    back = Image.new("RGBA", (w + 8, h + 8), (0, 0, 0, 0))
    ImageDraw.Draw(back).rounded_rectangle((0, 0, w + 7, h + 7), 5, fill=(52, 27, 24, 255), outline=(24, 12, 12, 255), width=2)
    back.alpha_composite(paper(w, h, 12, spine=True), (4, 4))
    return back


def scroll():
    """The scroll of remembered fights, 384 by 236, unrolled between two dark rods, a night sky brushed along its top."""
    import numpy as np
    w, h = 356, 216
    sheet = paper(w, h, 31, tint=(206, 200, 190), specks=40)
    a = np.asarray(sheet).astype(float).copy()
    y, x = np.mgrid[0:h, 0:w].astype(float)
    r = np.random.default_rng(5)
    drift = np.asarray(Image.fromarray((r.random((6, 14)) * 255).astype("uint8")).resize((w, h), Image.BICUBIC)) / 255.
    dry = np.asarray(Image.fromarray((r.random((h // 2, 9)) * 255).astype("uint8")).resize((w, h), Image.BICUBIC)) / 255.
    night = np.clip((44 + 26 * drift - y) / 22, 0, 1) * (0.72 + 0.28 * dry)
    moon = np.clip(1.2 - np.hypot(x - w * .5, y - 24) / 1.0 + 13, 0, 1)
    night = night * (1 - moon)
    ink = np.array([34, 36, 52.])
    a[..., :3] = a[..., :3] * (1 - night[..., None] * .9) + ink * night[..., None] * .9
    img = Image.fromarray(a.astype("uint8"))
    back = Image.new("RGBA", (384, 236), (0, 0, 0, 0))
    back.alpha_composite(img, (14, 10))
    d = ImageDraw.Draw(back)
    for x0 in (2, 366):  # the rods
        for k in range(16):
            c = np.array([58, 38, 34]) * (0.55 + 0.9 * np.sin(np.pi * (k + 1) / 17))
            d.line((x0 + k, 6, x0 + k, 229), fill=tuple(int(v) for v in c) + (255,))
        for yy in (0, 228):
            d.rounded_rectangle((x0 + 2, yy, x0 + 13, yy + 7), 2, fill=(122, 92, 52, 255), outline=(48, 32, 22, 255))
    return back


def blood():
    """Blood paper, 300 by 236: a medic's sheet, a drop that ran along its fibres in the corner."""
    import numpy as np
    w, h = 300, 236
    a = np.asarray(paper(w, h, 77, tint=(228, 220, 202), specks=8)).astype(float).copy()
    y, x = np.mgrid[0:h, 0:w].astype(float)
    r = np.random.default_rng(9)
    n = np.asarray(Image.fromarray((r.random((30, 38)) * 255).astype("uint8")).resize((w, h), Image.BICUBIC)) / 255.
    ang, dist = np.arctan2(y - 50, x - 54), np.hypot(x - 54, y - 50)
    reach = 31 + 7 * n * 2 + 3 * np.sin(ang * 3 + 1) + 1.5 * np.sin(ang * 9)
    k = np.clip((reach - dist) / 3, 0, 1) * (0.62 + 0.38 * np.clip(dist / reach, 0, 1) ** 3)
    a[..., :3] = a[..., :3] * (1 - k[..., None] * .86) + np.array([112, 18, 20.]) * k[..., None] * .86
    return Image.fromarray(a.astype("uint8"))


def main():
    out = sys.argv[1] if len(sys.argv) > 1 else OUT
    os.makedirs(out, exist_ok=True)
    digits().save(os.path.join(out, "digits.png"))
    ring().save(os.path.join(out, "ring.png"))
    sweep().save(os.path.join(out, "sweep.png"))
    figure().save(os.path.join(out, "figure.png"))
    journal().save(os.path.join(out, "journal.png"))
    scroll().save(os.path.join(out, "scroll.png"))
    blood().save(os.path.join(out, "blood.png"))
    im, where = moves()
    im.save(os.path.join(out, "moves.png"))
    json.dump(dict(cell=96, across=8, cells=where), open(os.path.join(out, "moves.json"), "w"), indent=1)


if __name__ == "__main__":
    main()
