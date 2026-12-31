"""gen_particles.py: the small loose bits of NOIRM's drawn jutsu (docs/WAVE_CHAKRA_LOOKS.md): sparks, flecks, little puffs, licks of
flame, splinters, and the circle of written seals. Everything has hard edges on a pixel grid and two or three flat tones; nothing is a
soft round light. The big shapes are not here: client/ink draws those as solid bodies.

Writes textures/particle/*.png with their lists in particles/, and textures/vfx/seal_{circle,strip,mark}.png.
Run from the repository root: python3 tools/vfxgen/gen_particles.py
"""
import json
import math
import os
import random

import numpy as np
from PIL import Image, ImageDraw

BASE = "src/main/resources/assets/noirm/"
OUT, LISTS = BASE + "textures/particle", BASE + "particles"


def save(a, name):
    Image.fromarray(np.clip(a, 0, 255).astype(np.uint8), "RGBA").save(os.path.join(OUT, name + ".png"))


def grid(n):
    ys, xs = np.mgrid[0:n, 0:n].astype(float)
    return (xs + 0.5) / n * 2 - 1, (ys + 0.5) / n * 2 - 1


def tones(field, steps):
    """field > step: that colour (grey number or rgb); below every step nothing."""
    a = np.zeros(field.shape + (4,))
    for at, colour in steps:
        c = (colour,) * 3 if isinstance(colour, (int, float)) else colour
        a[field > at] = [*c, 255]
    return a


def star(seed, n=16, points=4):
    x, y = grid(n)
    r, g = np.hypot(x, y), np.arctan2(y, x)
    rng = random.Random(seed)
    turn = 0 if points == 4 else rng.random() * 6.28
    long_ = [0.95 + 0.2 * rng.random() for _ in range(points)]
    f = np.full(x.shape, -1.0)
    for i in range(points):
        d = np.angle(np.exp(1j * (g - turn - i * 2 * math.pi / points)))
        across, along = np.abs(np.sin(d)) * r, np.cos(d) * r
        f = np.maximum(f, np.where((along > -0.05) & (np.abs(d) < 1.6), 0.27 * (1 - along / long_[i]) - across, -1))
    return tones(f, [(0.0, 205), (0.05, 255)])


def lumps(seed, n, count, spread, sizes):
    """A small cloud: a few round lumps, lit from the upper left, one dark step under."""
    x, y = grid(n)
    rng = random.Random(seed)
    f, light = np.full(x.shape, -1.0), np.zeros(x.shape)
    for i in range(count):
        g, d = rng.random() * 6.28, spread * (i > 0) * (0.6 + 0.4 * rng.random())
        cx, cy, s = math.cos(g) * d, math.sin(g) * d * 0.8, sizes[0] + (sizes[1] - sizes[0]) * rng.random()
        here = s - np.hypot(x - cx, y - cy)
        lit = (-(x - cx) * 0.6 - (y - cy) * 0.8) / s
        light = np.where(here > f, lit, light)
        f = np.maximum(f, here)
    a = np.zeros(x.shape + (4,))
    inside = f > 0
    a[inside] = [186, 186, 186, 255]
    a[inside & (light > -0.15)] = [226, 226, 226, 255]
    a[inside & (light > 0.42)] = [255, 255, 255, 255]
    a[inside & (light < -0.55)] = [148, 148, 148, 255]
    return a


FIRE = [(0.0, (150, 24, 6)), (0.05, (236, 72, 10)), (0.14, (255, 150, 24)), (0.25, (255, 220, 96)), (0.36, (255, 248, 206))]
MAGMA = [(0.0, (38, 12, 9)), (0.09, (120, 26, 8)), (0.14, (240, 82, 12)), (0.24, (255, 176, 42)), (0.36, (255, 238, 150))]


def lick(seed, n, steps, fat=0.42):
    """A tongue of flame: round at its foot, bent, torn to a point."""
    x, y = grid(n)
    rng = random.Random(seed)
    bend, up = (rng.random() - 0.5) * 0.9, (0.75 - y) / 1.7
    mid = bend * np.clip(up, 0, 1) ** 2 + np.sin(up * 5 + rng.random() * 6) * 0.08 * np.clip(up, 0, 1)
    wide = np.where(up < 0.25, np.sqrt(np.clip(1 - ((0.25 - up) / 0.4) ** 2, 0, 1)), np.clip(1 - (up - 0.25) / 0.75, 0, 1) ** 0.9) * fat
    f = np.where((up > -0.14) & (up < 1), wide - np.abs(x - mid), -1)
    second = 0.24 * np.clip(1 - (up - 0.2) / 0.4, 0, 1) - np.abs(x - mid - (0.34 if seed % 2 else -0.34) - up * 0.2)
    f = np.maximum(f, np.where((up > 0) & (up < 0.6), second, -1))
    return tones(f, steps)


def chunk(seed, n, steps, corners=6):
    """A broken piece: a crooked polygon with a lit side."""
    rng = random.Random(seed)
    im = Image.new("RGBA", (n, n))
    d = ImageDraw.Draw(im)
    g = sorted(rng.random() * 6.28 for _ in range(corners))
    p = [(n / 2 + math.cos(k) * n * 0.46 * (0.65 + 0.35 * rng.random()), n / 2 + math.sin(k) * n * 0.46 * (0.65 + 0.35 * rng.random())) for k in g]
    c = (n / 2 - n * 0.08, n / 2 - n * 0.06)
    for i in range(corners):
        a, b = p[i], p[(i + 1) % corners]
        way = math.atan2((a[1] + b[1]) / 2 - c[1], (a[0] + b[0]) / 2 - c[0])
        lit = math.cos(way + 2.2)
        d.polygon([a, b, c], fill=steps[0 if lit > 0.35 else 1 if lit > -0.45 else 2] + (255,))
    return np.array(im)


def splinter(seed, n, steps):
    """Three or four long crystals grown out of one foot."""
    rng = random.Random(seed)
    im = Image.new("RGBA", (n, n))
    d = ImageDraw.Draw(im)
    for i in range(4):
        g = -math.pi / 2 + (i - 1.5) * 0.5 + (rng.random() - 0.5) * 0.3
        l, w = n * (0.95 - 0.16 * abs(i - 1.5)) * (0.8 + 0.2 * rng.random()), n * 0.085
        foot = (n / 2 + (i - 1.5) * n * 0.08, n * 0.94)
        tip = (foot[0] + math.cos(g) * l, foot[1] + math.sin(g) * l)
        s = (-math.sin(g) * w, math.cos(g) * w)
        neck = (foot[0] + math.cos(g) * l * 0.72, foot[1] + math.sin(g) * l * 0.72)
        d.polygon([(foot[0] - s[0], foot[1] - s[1]), (neck[0] - s[0], neck[1] - s[1]), tip, neck, foot], fill=steps[0] + (255,))
        d.polygon([foot, neck, tip, (neck[0] + s[0], neck[1] + s[1]), (foot[0] + s[0], foot[1] + s[1])], fill=steps[1 + i % 2] + (255,))
    return np.array(im)


def flake(seed, n=8):
    rng = np.random.default_rng(seed)
    x, y = grid(n)
    f = 0.75 - np.hypot(x * (1 + 0.5 * (seed % 2)), y * 1.25) + (rng.random((n, n)) - 0.5) * 0.45
    return tones(f, [(0.0, 190), (0.35, 245)])


def ring(n=64):
    x, y = grid(n)
    r = np.hypot(x, y)
    return tones(np.where((r > 0.86) & (r < 0.97), 1, -1), [(0, 255)])


def pool(n=32):
    """Light lying on the ground: three flat steps, the last one broken up into pixels."""
    x, y = grid(n)
    r = np.hypot(x, y)
    a = np.zeros((n, n, 4))
    ys, xs = np.mgrid[0:n, 0:n]
    a[(r < 0.95) & ((xs + ys) % 2 == 0)] = [255, 255, 255, 70]
    a[r < 0.72] = [255, 255, 255, 90]
    a[r < 0.42] = [255, 255, 255, 150]
    return a


def seals(n=256):
    """The circle of written seals: two brushed rings, a band of strokes between them, eight arms of writing to the middle. The marks are
    made up, not any real script."""
    im = Image.new("RGBA", (n, n))
    d = ImageDraw.Draw(im)
    ink, c = (255, 255, 255, 255), n / 2
    rng = random.Random(7)

    def ringed(r, w):
        for k in range(720):
            g = k / 720 * math.tau
            ww = w * (0.75 + 0.4 * abs(math.sin(g * 1.5 + r)))
            x, y = c + math.cos(g) * r, c + math.sin(g) * r
            d.ellipse([x - ww / 2, y - ww / 2, x + ww / 2, y + ww / 2], fill=ink)

    def mark(x, y, turn, s):
        """One written mark: two to five strokes, thick to thin, on a small square."""
        def to(u, v):
            return x + (u * math.cos(turn) - v * math.sin(turn)) * s, y + (u * math.sin(turn) + v * math.cos(turn)) * s
        kinds = rng.sample(["across", "down", "left", "right", "dot", "low", "box"], rng.randint(3, 5))
        for k in kinds:
            line = {"across": [(-0.8, -0.35), (0.8, -0.45)], "down": [(0.05, -0.9), (0, 0.9)], "left": [(0, -0.3), (-0.35, 0.3), (-0.85, 0.75)],
                    "right": [(0, -0.2), (0.4, 0.4), (0.9, 0.7)], "dot": [(0.45, -0.95), (0.6, -0.75)], "low": [(-0.65, 0.45), (0.65, 0.4)],
                    "box": [(-0.5, -0.1), (0.5, -0.1), (0.5, 0.55), (-0.5, 0.55), (-0.5, -0.1)]}[k]
            for (a, b) in zip(line, line[1:]):
                for i in range(9):
                    t = i / 8
                    px, py = to(a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t)
                    w = s * (0.2 - 0.1 * t)
                    d.ellipse([px - w, py - w, px + w, py + w], fill=ink)

    ringed(n * 0.475, 4)
    ringed(n * 0.36, 3)
    ringed(n * 0.13, 3)
    for k in range(24):
        g = k / 24 * math.tau
        mark(c + math.cos(g) * n * 0.418, c + math.sin(g) * n * 0.418, g + math.pi / 2, n * 0.035)
    for k in range(8):
        g = k / 8 * math.tau
        for j in range(4):
            r = n * (0.175 + j * 0.05)
            mark(c + math.cos(g) * r, c + math.sin(g) * r, g + math.pi / 2, n * 0.022)
    mark(c, c, 0, n * 0.075)
    a = np.array(im)
    a[..., 3] = np.where(a[..., 3] > 127, 255, 0)
    os.makedirs(BASE + "textures/vfx", exist_ok=True)
    Image.fromarray(a, "RGBA").save(BASE + "textures/vfx/seal_circle.png")

    # two columns of writing between two thin lines, to lay along the ground or up a wall
    im = Image.new("RGBA", (64, 128))
    d = ImageDraw.Draw(im)
    for x in (4, 59):
        d.line([x, 0, x, 128], fill=ink, width=2)
    for k in range(5):
        mark(21, 13 + k * 25.6, 0, 8.5)
        mark(44, 13 + k * 25.6, 0, 8.5)
    hard(im, "seal_strip")

    # a mark set on a body: a spiral, five prongs of writing round it
    n = 128
    c = n / 2
    im = Image.new("RGBA", (n, n))
    d = ImageDraw.Draw(im)
    for k in range(900):
        t = k / 900
        g, r, w = t * math.tau * 2.6, 3 + t * n * 0.2, 2.4 + 4.2 * t * (1 - t) * 2
        x, y = c + math.cos(g) * r, c + math.sin(g) * r
        d.ellipse([x - w / 2, y - w / 2, x + w / 2, y + w / 2], fill=ink)
    for k in range(5):
        g = k / 5 * math.tau - math.pi / 2
        for j in range(3):
            r = n * (0.29 + j * 0.075)
            mark(c + math.cos(g) * r, c + math.sin(g) * r, g + math.pi / 2, n * (0.045 - j * 0.007))
        for i in range(40):
            t, r = i / 39, n * 0.255
            h = g + (t - 0.5) * 0.9
            w = 3.2 * math.sin(t * math.pi) + 0.6
            x, y = c + math.cos(h) * r, c + math.sin(h) * r
            d.ellipse([x - w / 2, y - w / 2, x + w / 2, y + w / 2], fill=ink)
    hard(im, "seal_mark")


def hard(im, name):
    a = np.array(im)
    a[..., 3] = np.where(a[..., 3] > 127, 255, 0)
    Image.fromarray(a, "RGBA").save(BASE + f"textures/vfx/{name}.png")


def main():
    made = {
        "glow": [star(1), star(2, points=4)],
        "spark": [star(3, 16)],
        "zap": [star(10 + i, 24, 7 + i) for i in range(3)],
        "smoke": [lumps(20 + i, 16, 4, 0.36, (0.36, 0.52)) for i in range(4)],
        "soot": [lumps(30 + i, 20, 6, 0.42, (0.3, 0.5)) for i in range(4)],
        "steam": [lumps(40 + i, 20, 6, 0.4, (0.32, 0.54)) for i in range(4)],
        "flame": [lick(50 + i, 20, FIRE, 0.5) for i in range(4)],
        "tongue": [lick(60 + i, 20, FIRE, 0.34) for i in range(3)],
        "magma": [chunk(70 + i, 16, [(255, 170, 40), (236, 78, 14), (58, 18, 12)], 7) for i in range(4)],
        "crystal": [splinter(80 + i, 24, [(250, 254, 255), (150, 214, 244), (92, 164, 218)]) for i in range(4)],
        "shard": [chunk(90 + i, 8, [(255, 255, 255), (210, 210, 210), (140, 140, 140)], 5) for i in range(3)],
        "ash": [flake(100 + i) for i in range(2)],
        "ring": [ring()],
        "ground_glow": [pool()],
    }
    for kind, pictures in made.items():
        names = []
        for i, a in enumerate(pictures):
            save(a, f"{kind}_{i}")
            names.append(f"noirm:{kind}_{i}")
        with open(os.path.join(LISTS, kind + ".json"), "w") as f:
            json.dump({"textures": names}, f, indent=2)
            f.write("\n")
    seals()
    print("drew", sum(map(len, made.values())), "pictures and the seal circle")


if __name__ == "__main__":
    main()
