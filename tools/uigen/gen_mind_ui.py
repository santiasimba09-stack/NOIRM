"""gen_mind_ui.py: pictures for the games of the mind (docs/WAVE_TRAINING.md): the twelve seals as brush signs, leaves, the pieces of small shogi.

python3 tools/uigen/gen_mind_ui.py [outdir]
"""
import json
import math
import os
import random
import sys

from PIL import Image, ImageChops, ImageDraw, ImageFilter, ImageFont

HERE = os.path.dirname(os.path.abspath(__file__))
OUT = os.path.join(HERE, "../../src/main/resources/assets/noirm/textures/gui/gym")
FONT = "/usr/share/fonts/truetype/fonts-japanese-gothic.ttf"
SEALS = "子丑虎卯辰巳午未申酉戌亥"  # rat ox tiger hare dragon snake horse ram monkey bird dog boar
SHOGI = "玉金銀角飛歩全馬龍と"


def brush(sign, n, seed, thick=0.030):
    """A sign as if painted: the printed one bent, swollen here and there, and split by dry bristles."""
    r, big = random.Random(seed), n * 4
    font = ImageFont.truetype(FONT, int(big * .84))
    im = Image.new("L", (big, big), 0)
    d = ImageDraw.Draw(im)
    box = d.textbbox((0, 0), sign, font=font)
    d.text(((big - box[2] - box[0]) / 2, (big - box[3] - box[1]) / 2), sign, 255, font=font, stroke_width=int(big * thick))
    im = im.rotate(r.uniform(-4, 1), Image.BICUBIC)
    # bend: every row and column a little to the side
    a, b, c = r.uniform(0, 6), r.uniform(0, 6), big * .010
    mesh, s = [], big // 16
    off = lambda x, y: (x + c * math.sin(y / big * 9 + a) + r.uniform(-1, 1) * c * .5, y + c * math.sin(x / big * 11 + b))
    pts = {(i, j): off(i * s, j * s) for i in range(17) for j in range(17)}
    for i in range(16):
        for j in range(16):
            q = pts[i, j] + pts[i, j + 1] + pts[i + 1, j + 1] + pts[i + 1, j]
            mesh.append(((i * s, j * s, (i + 1) * s, (j + 1) * s), q))
    im = im.transform(im.size, Image.MESH, mesh, Image.BICUBIC)
    noise = Image.new("L", (24, 24))
    noise.putdata([r.randint(70, 185) for _ in range(576)])
    im = ImageChops.add(im.filter(ImageFilter.GaussianBlur(big * .012)), noise.resize(im.size, Image.BICUBIC), 1, -128).point(lambda v: 255 if v > 118 else 0)
    dd = ImageDraw.Draw(im)
    for _ in range(26):
        x, y, l = r.uniform(0, big), r.uniform(big * .3, big), r.uniform(.05, .2) * big
        t = r.choice((.1, math.pi / 2 + .1, .2))
        dd.line([(x, y), (x + math.cos(t) * l, y + math.sin(t) * l)], fill=0, width=r.choice((2, 3, 5)))
    return im.resize((n, n), Image.LANCZOS)


def white(mask, tint=(255, 255, 255)):
    im = Image.new("RGBA", mask.size, tint + (0,))
    im.putalpha(mask)
    return im


def seals(n=96):
    out = Image.new("RGBA", (n * 12, n))
    for i, s in enumerate(SEALS):
        out.alpha_composite(white(brush(s, n, 7 + i)), (i * n, 0))
    return out


def pieces(w=48, h=54):
    """Ten pieces of boxwood; the promoted ones in red."""
    out = Image.new("RGBA", (w * len(SHOGI), h))
    k = 4
    for i, s in enumerate(SHOGI):
        r = random.Random(90 + i)
        small = {5: .86, 9: .86, 0: 1.0}.get(i, .94)
        im = Image.new("RGBA", (w * k, h * k))
        d = ImageDraw.Draw(im)
        cx, W, H = w * k / 2, w * k * .46 * small, h * k * .93 * small
        top = h * k * .97 - H
        shape = [(cx, top), (cx + W * .70, top + H * .20), (cx + W, h * k * .97), (cx - W, h * k * .97), (cx - W * .70, top + H * .20)]
        d.polygon([(x + 5, y + 5) for x, y in shape], fill=(30, 20, 12, 150))
        d.polygon(shape, fill=(222, 178, 112, 255))
        grain = Image.new("RGBA", im.size)
        gd = ImageDraw.Draw(grain)
        for _ in range(26):
            x = r.uniform(cx - W, cx + W)
            gd.line([(x, 0), (x + r.uniform(-14, 14), h * k)], fill=r.choice(((186, 136, 74, 130), (240, 204, 142, 130), (160, 112, 60, 90))), width=r.choice((2, 3, 5)))
        mask = Image.new("L", im.size, 0)
        ImageDraw.Draw(mask).polygon(shape, fill=255)
        im.paste(Image.alpha_composite(im, grain), (0, 0), mask)
        d = ImageDraw.Draw(im)
        d.line(shape + [shape[0]], fill=(74, 44, 22, 255), width=6, joint="curve")
        d.line([(cx - W * .6, h * k * .93), (cx + W * .9, h * k * .93)], fill=(150, 100, 54, 255), width=5)
        sign = brush(s, int(w * .72 * small), 30 + i, .02)
        im = im.resize((w, h), Image.LANCZOS)
        ink = white(sign, (170, 32, 26) if i >= 6 else (24, 16, 14))
        im.alpha_composite(ink, ((w - ink.size[0]) // 2, int(h * .60 - ink.size[1] / 2 + (1 - small) * h * .3)))
        out.alpha_composite(im, (i * w, 0))
    return out


def leaves(n=64):
    """Four leaves: green, yellow, brown, and the red one nobody should touch."""
    out = Image.new("RGBA", (n * 4, n))
    for i, (c, dark) in enumerate((((112, 148, 62), (52, 80, 36)), ((222, 168, 52), (138, 88, 26)), ((166, 104, 54), (84, 48, 28)), ((186, 40, 32), (92, 16, 18)))):
        k, r = 4, random.Random(i)
        im = Image.new("RGBA", (n * k, n * k))
        d = ImageDraw.Draw(im)
        m = n * k / 2
        if i % 2:  # five fingers
            pts = []
            for f in range(5):
                a = math.radians(-90 + (f - 2) * 52)
                long = (.40, .46, .48, .46, .40)[f] * n * k
                for t, l in ((-.40, .20), (-.20, .62), (0, 1.0), (.20, .62), (.40, .20)):
                    pts.append((m + math.cos(a + t) * long * l, m * 1.12 + math.sin(a + t) * long * l))
            pts.append((m, m * 1.2))
        else:
            pts = [(m + math.sin(t / 24 * math.pi * 2) * m * .46 * (1 - .25 * math.cos(t / 24 * math.pi * 2)), m - math.cos(t / 24 * math.pi * 2) * m * .84 + r.uniform(-3, 3)) for t in range(24)]
        d.line([(m, m), (m + 8, n * k * .97)], fill=dark + (255,), width=9)
        d.polygon(pts, fill=c + (255,))
        d.line(pts + [pts[0]], fill=(24, 16, 14, 255), width=9, joint="curve")
        d.line([(m, m * .3), (m, m * 1.7)], fill=dark + (255,), width=6)
        for s in (-1, 1):
            for y in (.6, .9, 1.2):
                d.line([(m, m * y + 18), (m + s * m * .3, m * y - 14)], fill=dark + (255,), width=4)
        out.alpha_composite(im.resize((n, n), Image.LANCZOS), (i * n, 0))
    return out


BOOKS = {"seals": ("#7a2a22", "手"), "body": ("#33406e", "体"), "breath": ("#4e7a86", "息"), "eyes": ("#5c4a78", "目"), "hands": ("#6e4a2a", "拳"), "sleep": ("#23283e", "眠"), "shogi": ("#a8803e", "将"), "jutsu": ("#2c2a30", "術")}


def book(colour, sign, seed, n=64):
    """A thread-bound book lying at a slant: cloth cover, four stitches, a paper label with one sign."""
    k, r = 4, random.Random(seed)
    im = Image.new("RGBA", (n * k, n * k))
    d = ImageDraw.Draw(im)
    c = tuple(int(colour[i:i + 2], 16) for i in (1, 3, 5))
    x0, y0, x1, y1 = 44, 26, 208, 226
    d.polygon([(x0 + 10, y1 + 2), (x1 + 12, y1 + 2), (x1 + 12, y0 + 12), (x1, y0), (x0, y1)], fill=(226, 214, 186, 255))
    for i in range(3):
        d.line([(x0 + 8, y1 + 1 + i * 5 - 4), (x1 + 10, y1 + 1 + i * 5 - 4)], fill=(150, 134, 104, 255), width=2)
        d.line([(x1 + 2 + i * 4, y0 + 6 + i * 3), (x1 + 2 + i * 4, y1)], fill=(150, 134, 104, 255), width=2)
    d.rectangle([x0, y0, x1, y1 - 6], fill=c + (255,))
    for _ in range(240):  # cloth: thread and wear
        x, y = r.uniform(x0, x1), r.uniform(y0, y1 - 8)
        f = r.choice((.82, .9, 1.12, 1.22))
        d.line([(x, y), (x + r.choice((0, 9)), y + r.choice((9, 0)))], fill=tuple(min(255, int(v * f)) for v in c) + (255,), width=2)
    for y in (y0 + 18, y0 + 66, y0 + 116, y0 + 168):
        d.line([(x0, y), (x0 + 22, y)], fill=(236, 226, 200, 255), width=5)
    d.line([(x0 + 22, y0), (x0 + 22, y1 - 6)], fill=(236, 226, 200, 255), width=4)
    d.rectangle([x0 + 52, y0 + 18, x0 + 126, y0 + 130], fill=(232, 220, 190, 255), outline=(60, 42, 30, 255), width=4)
    im.alpha_composite(white(brush(sign, 70, seed, .022), (24, 16, 14)), (x0 + 54, y0 + 40))
    edge = im.getchannel("A").filter(ImageFilter.MaxFilter(9))
    ink = Image.new("RGBA", im.size, (18, 12, 12, 0))
    ink.putalpha(edge)
    ink.alpha_composite(im)
    return ink.rotate(-9, Image.BICUBIC).resize((n, n), Image.LANCZOS)


def board(n=64):
    """The board from above and its side."""
    r = random.Random(3)
    top = Image.new("RGBA", (n, n), (208, 158, 90, 255))
    d = ImageDraw.Draw(top)
    for x in range(n):
        f = r.choice((.9, .96, 1, 1.05))
        d.line([(x, 0), (x, n)], fill=tuple(min(255, int(v * f)) for v in (208, 158, 90)) + (255,))
    for i in range(6):
        a = 9 + round(i * 46 / 5)
        d.line([(9, a), (55, a)], fill=(40, 24, 16, 255))
        d.line([(a, 9), (a, 55)], fill=(40, 24, 16, 255))
    small = pieces(48, 54)
    for i, (c, y) in enumerate([(0, 4), (1, 4), (2, 4), (3, 4), (4, 4), (5, 3)]):
        p = small.crop((c * 48, 0, c * 48 + 48, 54)).resize((9, 10), Image.LANCZOS)
        x = c if c < 5 else 0
        top.alpha_composite(p, (9 + round(x * 46 / 5), 9 + round(y * 46 / 5)))
        top.alpha_composite(p.rotate(180), (9 + round((4 - x) * 46 / 5), 9 + round((4 - y) * 46 / 5)))
    side = Image.new("RGBA", (n, n), (176, 126, 66, 255))
    d = ImageDraw.Draw(side)
    for y in range(n):
        f = r.choice((.84, .94, 1, 1.06))
        d.line([(0, y), (n, y)], fill=tuple(min(255, int(v * f)) for v in (176, 126, 66)) + (255,))
    d.line([(0, 0), (n, 0)], fill=(60, 36, 20, 255))
    return top, side


def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(data, f, indent=2)
        f.write("\n")


def arm_top():
    """The lid of a barrel, 32 by 32: planks, an iron hoop, two leather pads for the elbows, scratches and rings of cups between them."""
    r = random.Random(77)
    im = Image.new("RGBA", (32, 32))
    px = im.load()
    for y in range(32):
        for x in range(32):
            plank = (y + 1) // 6
            v = 118 + (plank * 37 % 5 - 2) * 7 + r.randint(-7, 7) + (4 if (x * 7 + plank * 13) % 9 < 2 else 0)
            if (y + 1) % 6 == 0:
                v -= 42
            c = (v, int(v * .73), int(v * .45))
            if min(x, y, 31 - x, 31 - y) < 2:
                g = 74 + r.randint(-9, 9) + (18 if y < 2 or x < 2 else 0)
                c = (g, g, g + 3)
            px[x, y] = c + (255,)
    d = ImageDraw.Draw(im)
    for cx, cy in ((20, 9), (11, 22)):
        d.ellipse((cx - 5, cy - 4, cx + 5, cy + 4), fill=(74, 40, 27, 255), outline=(38, 20, 15, 255))
        d.arc((cx - 4, cy - 3, cx + 3, cy + 2), 190, 300, fill=(112, 66, 44, 255))
        for k in range(5):
            px[cx - 3 + k * 2 - (k > 3), cy + r.choice((-1, 0, 1, 2))] = (92, 54, 37, 255)
    d.arc((21, 18, 28, 25), 0, 300, fill=(82, 56, 36, 255))
    d.line((5, 6, 12, 11), fill=(76, 52, 33, 255))
    d.line((6, 12, 9, 7), fill=(150, 112, 72, 255))
    return im


def things():
    a, d = os.path.join(HERE, "../../src/main/resources/assets/noirm"), os.path.join(HERE, "../../src/main/resources/data/noirm")
    for i, (name, (colour, sign)) in enumerate(BOOKS.items()):
        book(colour, sign, 60 + i).save(os.path.join(a, "textures/item/book_%s.png" % name))
        write(os.path.join(a, "models/item/book_%s.json" % name), {"parent": "minecraft:item/generated", "textures": {"layer0": "noirm:item/book_%s" % name}})
    top, side = board()
    top.save(os.path.join(a, "textures/block/shogi_board_top.png"))
    side.save(os.path.join(a, "textures/block/shogi_board_side.png"))
    box = lambda f, t, up=False: {"from": f, "to": t, "faces": {x: {"texture": "#top" if up and x == "up" else "#side", "uv": [0, 0, 16, 16] if up and x == "up" else [f[0], 0, t[0], max(1, t[1] - f[1])]}
                                                                 for x in ("up", "down", "north", "south", "east", "west")}}
    write(os.path.join(a, "models/block/shogi_board.json"), {"parent": "minecraft:block/block", "textures": {"top": "noirm:block/shogi_board_top", "side": "noirm:block/shogi_board_side", "particle": "noirm:block/shogi_board_side"},
                                                             "elements": [box([1, 3, 1], [15, 8, 15], True)] + [box([x, 0, z], [x + 3, 3, z + 3]) for x in (2, 11) for z in (2, 11)]})
    write(os.path.join(a, "blockstates/shogi_board.json"), {"variants": {"": {"model": "noirm:block/shogi_board"}}})
    write(os.path.join(a, "models/item/shogi_board.json"), {"parent": "noirm:block/shogi_board"})
    write(os.path.join(d, "loot_tables/blocks/shogi_board.json"), {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "noirm:shogi_board"}]}]})
    write(os.path.join(d, "recipes/shogi_board.json"), {"type": "minecraft:crafting_shaped", "category": "misc", "pattern": ["BBB", "PPP", "S S"], "key": {"B": {"item": "minecraft:birch_button"}, "P": {"tag": "minecraft:planks"}, "S": {"item": "minecraft:stick"}},
                                                        "result": {"item": "noirm:shogi_board"}})
    # the barrel two elbows have been leaning on for years
    arm_top().save(os.path.join(a, "textures/block/arm_barrel_top.png"))
    write(os.path.join(a, "models/block/arm_barrel.json"), {"parent": "minecraft:block/cube_bottom_top", "textures": {"top": "noirm:block/arm_barrel_top", "side": "minecraft:block/barrel_side", "bottom": "minecraft:block/barrel_bottom"}})
    write(os.path.join(a, "blockstates/arm_barrel.json"), {"variants": {"": {"model": "noirm:block/arm_barrel"}}})
    write(os.path.join(a, "models/item/arm_barrel.json"), {"parent": "noirm:block/arm_barrel"})
    write(os.path.join(d, "loot_tables/blocks/arm_barrel.json"), {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": "noirm:arm_barrel"}]}]})
    write(os.path.join(d, "recipes/arm_barrel.json"), {"type": "minecraft:crafting_shapeless", "category": "misc", "ingredients": [{"item": "minecraft:barrel"}, {"item": "minecraft:leather"}, {"item": "minecraft:leather"}],
                                                        "result": {"item": "noirm:arm_barrel"}})


def main():
    out = sys.argv[1] if len(sys.argv) > 1 else OUT
    os.makedirs(out, exist_ok=True)
    seals().save(os.path.join(out, "seals.png"))
    pieces().save(os.path.join(out, "shogi.png"))
    leaves().save(os.path.join(out, "leaves.png"))
    things()


if __name__ == "__main__":
    main()
