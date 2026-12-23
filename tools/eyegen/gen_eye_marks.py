"""Draws what a dojutsu does to the face round it (client/eyes/EyeMarks), for every viewer.

    python3 tools/eyegen/gen_eye_marks.py

Writes:
  textures/entity/eye_marks.png   (5 cells of 64x128: half a face front, 16 px per skin pixel, the eye left clear)
      0 the skin darkening with strain, 1 veins, 2 the tear, 3 the hollows of a nearly blind eye, 4 the Byakugan's veins
  textures/entity/eye_glow.png    (32x32, a soft round light, white: tinted in game)
  textures/entity/tomoe_discs.png (6 cells of 128x128: the Sharingan with 1, 2 and 3 tomoe, for the spin as it opens, then the same on white: both clans' child)
"""
import math
import os
import random

from PIL import Image, ImageChops, ImageDraw, ImageFilter

ROOT = os.path.join(os.path.dirname(__file__), "..", "..", "src", "main", "resources", "assets", "noirm", "textures", "entity")
W, H, K = 64, 128, 16
EX, EY = 2.375 * K, 4.5 * K  # the eye's middle in half a face


def soft(cx, cy, rx, ry, peak, power=1.6):
    """An ellipse of alpha fading outward."""
    a = Image.new("L", (W, H), 0)
    px = a.load()
    for y in range(H):
        for x in range(W):
            d = math.hypot((x + 0.5 - cx) / rx, (y + 0.5 - cy) / ry)
            if d < 1:
                px[x, y] = int(255 * peak * (1 - d ** power))
    return a


def clear_eye(alpha):
    """Leaves the eyeball itself alone (the eye decals are drawn there)."""
    hole = Image.new("L", (W, H), 255)
    ImageDraw.Draw(hole).ellipse([EX - 1.35 * K, EY - 0.62 * K, EX + 1.35 * K, EY + 0.62 * K], fill=0)
    return ImageChops.multiply(alpha, hole.filter(ImageFilter.GaussianBlur(1.6)))


def cell(rgb, alpha):
    out = Image.new("RGBA", (W, H), rgb + (0,))
    out.putalpha(alpha)
    return out


def shade():
    a = ImageChops.lighter(soft(EX, EY + 6, 2.2 * K, 1.75 * K, 0.62), soft(EX + 6, EY + 12, 1.7 * K, 1.3 * K, 0.55))
    return cell((46, 18, 30), clear_eye(a))


def hollow():
    a = ImageChops.lighter(soft(EX, EY, 2.35 * K, 1.9 * K, 0.85, 2.2), soft(EX, EY + 16, 1.9 * K, 1.8 * K, 0.6))
    return cell((14, 4, 10), clear_eye(a))


def veins():
    rng = random.Random(7)
    big = Image.new("L", (W * 4, H * 4), 0)
    d = ImageDraw.Draw(big)

    def grow(x, y, angle, length, width, deep):
        n = int(length / 5)
        for i in range(n):
            angle += rng.uniform(-0.32, 0.32)
            x2, y2 = x + math.cos(angle) * 5, y + math.sin(angle) * 5
            d.line([x, y, x2, y2], fill=int(235 * (1 - 0.55 * i / n)), width=max(1, round(width * (1 - 0.6 * i / n))))
            x, y = x2, y2
            if deep and rng.random() < 0.13:
                grow(x, y, angle + rng.choice((-1, 1)) * rng.uniform(0.5, 0.9), length * 0.45, width * 0.6, deep - 1)

    # from the outer corner toward the temple, and up and down from the lids
    for a, l in ((math.pi - 0.35, 92), (math.pi + 0.05, 104), (math.pi + 0.42, 90), (math.pi - 0.85, 62), (math.pi + 0.95, 60), (-0.5, 38), (0.6, 42)):
        sx, sy = EX + math.cos(a) * 1.3 * K, EY + math.sin(a) * 0.75 * K
        grow(sx * 4, sy * 4, a, l, 6.5, 2)
    a = big.resize((W, H), Image.LANCZOS)
    return cell((70, 12, 30), clear_eye(a))


def bulge():
    """The Byakugan: veins standing out under the skin from the eye to the temple and the cheek, lit from above. Not dark lines:
    a ridge, a light side and a shadow under it."""
    rng = random.Random(23)
    ridge = Image.new("L", (W * 4, H * 4), 0)
    d = ImageDraw.Draw(ridge)

    def grow(x, y, angle, home, length, width, deep):
        n = max(2, int(length / 5))
        for i in range(n):
            angle += rng.uniform(-0.38, 0.38) + (home - angle) * 0.16
            x2, y2 = x + math.cos(angle) * 5, y + math.sin(angle) * 5
            w = max(2, width * (1 - 0.62 * i / n))
            d.line([x, y, x2, y2], fill=255, width=round(w))
            d.ellipse([x2 - w / 2, y2 - w / 2, x2 + w / 2, y2 + w / 2], fill=255)
            x, y = x2, y2
            if deep and i > 1 and rng.random() < 0.2:
                side = rng.choice((-1, 1))
                grow(x, y, angle + side * 0.8, home + side * 0.45, length * 0.42, width * 0.62, deep - 1)

    # (half a face: its outer edge, the temple, is at x = 0)
    for a, l, w in ((math.pi - 0.62, 118, 9), (math.pi - 0.12, 116, 11), (math.pi + 0.38, 104, 10), (math.pi + 0.86, 92, 8),
                    (math.pi - 1.15, 84, 7), (-1.05, 48, 6), (1.2, 52, 6)):
        sx, sy = EX + math.cos(a) * 1.42 * K, EY + math.sin(a) * 0.72 * K
        grow(sx * 4, sy * 4, a, a, l, w, 2)
    ridge = ridge.resize((W, H), Image.LANCZOS)
    soft_ridge = ridge.filter(ImageFilter.GaussianBlur(0.7))
    shadow = ImageChops.subtract(ImageChops.offset(soft_ridge, 1, 1), soft_ridge)
    shadow = ImageChops.lighter(shadow, ridge.filter(ImageFilter.GaussianBlur(1.5)).point(lambda v: int(v * 0.42)))
    light = ImageChops.subtract(soft_ridge, ImageChops.offset(soft_ridge, 1, 1)).point(lambda v: min(255, int(v * 1.5)))
    out = Image.new("RGBA", (W, H))
    px, sh, li = out.load(), clear_eye(shadow).load(), clear_eye(light).load()
    for y in range(H):
        for x in range(W):
            a, b = sh[x, y] / 255 * 0.85, li[x, y] / 255 * 0.55
            t = a + b - a * b
            if t > 0:
                k = b / t
                px[x, y] = tuple(int(c0 * (1 - k) + c1 * k) for c0, c1 in zip((64, 30, 44), (255, 232, 224))) + (int(255 * t),)
    return out


def tear():
    big = Image.new("L", (W * 4, H * 4), 0)
    d = ImageDraw.Draw(big)
    x, y = (EX - 3) * 4, (EY + 0.55 * K) * 4
    n = 46
    for i in range(n):
        f = i / n
        w = 5.5 * (1 - 0.35 * f) + (3.2 if i > n - 6 else 0)
        px, py = x + math.sin(f * 4.5) * 5, y + f * 3.0 * K * 4 * 0.92
        d.ellipse([px - w, py - w, px + w, py + w], fill=int(240 - 50 * f))
    return cell((58, 2, 8), big.resize((W, H), Image.LANCZOS))


def glow():
    im = Image.new("RGBA", (32, 32))
    px = im.load()
    for y in range(32):
        for x in range(32):
            d = min(1.0, math.hypot(x - 15.5, y - 15.5) / 16)
            v = int(255 * (1 - d) ** 2.2)
            px[x, y] = (v, v, v, 255)
    return im


def tomoe_disc(count, white=False):
    """The Sharingan; {white}: the eye of a child of both clans, a white iris with the tomoe on a thin red track."""
    s = 512
    im = Image.new("RGBA", (s, s), (0, 0, 0, 0))
    d = ImageDraw.Draw(im)
    c = s / 2
    black, red = (12, 6, 8, 255), (205, 18, 26, 255)
    if white:
        d.ellipse([4, 4, s - 5, s - 5], fill=(58, 52, 92, 255))
        rim, middle, n = (170, 162, 214), (252, 250, 255), 40
        for i in range(n):  # lavender at the edge, white within
            f = i / (n - 1)
            e, t = 20 + 150 * f, min(1.0, f * 1.5)
            d.ellipse([e, e, s - 1 - e, s - 1 - e], fill=tuple(int(rim[k] + (middle[k] - rim[k]) * t) for k in range(3)) + (255,))
        d.ellipse([c - 134, c - 134, c + 134, c + 134], outline=(196, 24, 40, 255), width=14)
        d.ellipse([c - 46, c - 46, c + 46, c + 46], fill=(226, 220, 246, 255), outline=(120, 110, 170, 255), width=8)
    else:
        d.ellipse([4, 4, s - 5, s - 5], fill=black)
        d.ellipse([22, 22, s - 23, s - 23], fill=red)
        d.ellipse([c - 130, c - 130, c + 130, c + 130], outline=(120, 6, 12, 255), width=10)
        d.ellipse([c - 44, c - 44, c + 44, c + 44], fill=black)
    for i in range(count):
        at = -math.pi / 2 + i * 2 * math.pi / count
        for j in range(40):  # the head, then a tail that thins along the ring
            f = j / 39
            a, r = at - f * 0.95, 130 + 34 * f * f
            w = 40 * (1 - f) ** 0.75 + 1
            x, y = c + math.cos(a) * r, c + math.sin(a) * r
            d.ellipse([x - w, y - w, x + w, y + w], fill=black)
    return im.resize((128, 128), Image.LANCZOS)


def main():
    marks = Image.new("RGBA", (W * 5, H))
    for i, im in enumerate((shade(), veins(), tear(), hollow(), bulge())):
        marks.paste(im, (i * W, 0))
    marks.save(os.path.join(ROOT, "eye_marks.png"))
    glow().save(os.path.join(ROOT, "eye_glow.png"))
    discs = Image.new("RGBA", (128 * 6, 128))
    for i in range(6):
        discs.paste(tomoe_disc(i % 3 + 1, i >= 3), (i * 128, 0))
    discs.save(os.path.join(ROOT, "tomoe_discs.png"))


if __name__ == "__main__":
    main()
