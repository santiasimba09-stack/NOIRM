"""gen_vanilla_look.py: Minecraft's own fire, water, smoke and flame, drawn like NOIRM's jutsu (docs/WAVE_CHAKRA_LOOKS.md).

Writes, over the game's own ones (assets/minecraft): textures/block/{fire_0,fire_1,soul_fire_0,soul_fire_1,campfire_fire,
soul_campfire_fire,water_still,water_flow}.png with their .mcmeta, and particles/{explosion,smoke,large_smoke,cloud,poof,flame,small_flame,
soul_fire_flame,campfire_cosy_smoke,campfire_signal_smoke}.json with their pictures in assets/noirm/textures/particle/ink_*.png.
Everything loops. Run from the repository root: python3 tools/vfxgen/gen_vanilla_look.py [--sheet out.png]
"""
import json
import os
import sys

import numpy as np
from PIL import Image

MC = "src/main/resources/assets/minecraft"
OWN = "src/main/resources/assets/noirm"
FRAMES = 32
FIRE = [(0xB8, 0x1C, 0x08), (0xFF, 0x68, 0x10), (0xFF, 0xC1, 0x2C), (0xFF, 0xF6, 0xC0)]
SOUL = [(0x14, 0x3C, 0xB0), (0x1E, 0x9C, 0xD8), (0x7C, 0xEC, 0xF4), (0xF0, 0xFF, 0xFF)]
INK_FIRE, INK_SOUL = (0x4A, 0x0C, 0x05), (0x08, 0x1C, 0x50)


def lattice(rng, nx, ny):
    return rng.random((ny, nx))


def noise(grid, x, y):
    """Smooth value noise on a grid that repeats: x and y in cells."""
    ny, nx = grid.shape
    x0, y0 = np.floor(x).astype(int), np.floor(y).astype(int)
    fx, fy = x - x0, y - y0
    fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
    a, b = grid[y0 % ny, x0 % nx], grid[y0 % ny, (x0 + 1) % nx]
    c, d = grid[(y0 + 1) % ny, x0 % nx], grid[(y0 + 1) % ny, (x0 + 1) % nx]
    return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy


def fire(seed, colours, ink, size=16, frames=FRAMES, tall=1.0):
    """Tongues standing on the lower edge: hard bands, a dark line round them, torn points."""
    rng = np.random.default_rng(seed)
    g1, g2, g3 = lattice(rng, 4, 8), lattice(rng, 8, 8), lattice(rng, 3, 4)
    out = np.zeros((size * frames, size, 4), np.uint8)
    py, px = np.mgrid[-1:size + 1, -1:size + 1]
    up = (size - 0.5 - py) / size / tall
    for f in range(frames):
        t = f / frames
        sway = (noise(g3, px / size * 3, up * 2 + t * 4) - 0.5) * 3.2 * up
        x = (px + sway) / size
        n = noise(g1, x * 4, (1 - up) * 2.2 + t * 16) * 0.62 + noise(g2, x * 8, (1 - up) * 4.4 + t * 24) * 0.38
        h = 1.16 - up * 1.0 + (n - 0.5) * 1.6 * (0.3 + up)
        inside = h > 0.42
        edge = inside & ~(np.roll(inside, 1, 0) & np.roll(inside, -1, 0) & np.roll(inside, 1, 1) & np.roll(inside, -1, 1))
        a = np.zeros(h.shape + (4,), np.uint8)
        for limit, c in zip((0.42, 0.56, 0.78, 1.0), colours):
            a[h > limit] = c + (255,)
        a[edge & (up > 0.12) & (h < 0.7)] = ink + (255,)
        out[f * size:(f + 1) * size] = a[1:-1, 1:-1]
    return out


def water(size, cells, flow, seed):
    """Glass with drawn foam lines, in greys: the game lays the biome's water colour over it."""
    rng = np.random.default_rng(seed)
    g1, g2 = lattice(rng, cells, cells), lattice(rng, cells * 2, cells * 2)
    out = np.zeros((size * FRAMES, size, 4), np.uint8)
    y, x = np.mgrid[0:size, 0:size] / size
    for f in range(FRAMES):
        t = f / FRAMES
        if flow:
            a = noise(g1, x * cells, y * cells - t * cells * 2)
            b = noise(g2, x * cells * 2 + a * 1.2, y * cells - t * cells * 2)
        else:
            s, c = np.sin(t * 2 * np.pi), np.cos(t * 2 * np.pi)
            a = noise(g1, x * cells + 0.55 * s, y * cells + 0.55 * c)
            b = noise(g2, x * cells * 2 - 0.7 * c + a, y * cells * 2 + 0.7 * s)
        line = 1 - np.abs(a * 0.6 + b * 0.4 - 0.5) * 2
        grey, alpha = np.full(a.shape, 150), np.full(a.shape, 178)
        grey[a + b > 1.08], grey[a + b < 0.82] = 172, 128
        some = a > 0.42  # not everywhere: the lines come and go
        grey[(line > 0.93) & some], alpha[(line > 0.93) & some] = 200, 194
        grey[(line > 0.975) & some], alpha[(line > 0.975) & some] = 246, 222
        out[f * size:(f + 1) * size] = np.dstack([grey, grey, grey, alpha]).astype(np.uint8)
    return out


def puff(k, seed, size=16):
    """One drawing of a little cloud, k 0 fresh to 1 gone: billows with one shade under them and a line round it all."""
    rng = np.random.default_rng(seed)
    y, x = np.mgrid[0:size, 0:size] + 0.5
    best = np.full((size, size), -99.0)
    tone = np.zeros((size, size))
    order = np.full((size, size), -99.0)
    for i in range(7):
        g = i * 2.39996 + seed
        far = (0 if i == 0 else 3.1 + 1.6 * k) * size / 16
        cx, cy = size / 2 + np.cos(g) * far, size / 2 + np.sin(g) * far * 0.8 - k * 1.2
        r = (3.6 if i == 0 else 2.1 + rng.random() * 1.5) * size / 16 * (1 - max(0, k - 0.3 - rng.random() * 0.25) * 1.5)
        if r < 0.7:
            continue
        d = r - np.hypot(x - cx, y - cy)
        best = np.maximum(best, d)
        front = (d > 0) & (cy > order)
        shade = (y - cy) * 0.8 + (x - cx) * 0.35
        tone[front] = np.where(shade[front] > r * 0.35, 150, np.where(shade[front] < -r * 0.45, 255, 214))
        order[front] = cy
    a = np.zeros((size, size, 4), np.uint8)
    a[best > 0] = np.dstack([tone] * 3 + [np.full_like(tone, 255)])[best > 0]
    a[(best > 0) & (best < 0.95)] = (84, 84, 88, 255)
    return a


def blast(k, seed, size=32):
    """One drawing of an explosion, k 0-1: a torn white star, a ball of flame with an ink line, then smoke that opens from the middle."""
    rng = np.random.default_rng(seed)
    y, x = np.mgrid[0:size, 0:size] + 0.5 - size / 2
    far, way = np.hypot(x, y) / (size / 2), np.arctan2(y, x)
    spikes = rng.random(12)
    a0 = (way / (2 * np.pi) + 0.5) * 12
    i0 = np.floor(a0).astype(int)
    f = np.abs(a0 - i0 - 0.5) * 2
    spike = spikes[i0 % 12] * (1 - f)
    grid = lattice(rng, 8, 8)
    lumps = noise(grid, x / size * 8 + 4, y / size * 8 + 4 + k * 2)
    a = np.zeros((size, size, 4), np.uint8)
    if k < 0.16:
        d = 0.42 + 0.55 * spike - far
        bands = ((0, FIRE[1]), (0.1, FIRE[2]), (0.22, FIRE[3]))
    else:
        r = 0.55 + 0.4 * np.sqrt(k)
        d = r + 0.22 * (lumps - 0.5) * 2 - far
        hole = far - (k - 0.45) * 1.7 - 0.5 * (lumps - 0.5)
        d = np.minimum(d, hole)
        hot = max(0.0, 1 - k * 1.9)
        smoke = ((0, (62, 58, 62)), (0.07, (112, 106, 108)), (0.2, (158, 152, 152)))
        fire_ = ((0, INK_FIRE), (0.07, FIRE[0]), (0.16, FIRE[1]), (0.3, FIRE[2]), (0.46, FIRE[3]))
        bands = fire_ if hot > 0.45 else smoke
    for limit, c in bands:
        a[d > limit] = tuple(c) + (255,)
    if 0.28 < k < 0.55:  # the last of the fire inside the smoke
        a[(d > 0.2) & (lumps > 0.55)] = tuple(FIRE[1]) + (255,)
    return a


def tongue(colours, ink, size=16):
    y, x = np.mgrid[0:size, 0:size] + 0.5
    up = 1 - y / size
    mid = size / 2 + np.sin(up * 5) * 1.6 * up
    wide = 4.6 * np.sqrt(np.clip(up + 0.02, 0, 1)) * np.where(up < 0.35, np.sqrt(np.clip(up / 0.35, 0, 1)), 1) * (1 - up) ** 0.8 * 2.1
    d = wide - np.abs(x - mid)
    a = np.zeros((size, size, 4), np.uint8)
    for limit, c in zip((0, 1.0, 1.9, 3.0), (ink, colours[1], colours[2], colours[3])):
        a[d > limit] = c + (255,)
    return a


def save(path, a, meta=None):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    Image.fromarray(a, "RGBA").save(path, optimize=True)
    if meta is not None:
        with open(path + ".mcmeta", "w") as f:
            json.dump({"animation": meta}, f)
            f.write("\n")


def main():
    block = MC + "/textures/block/"
    made = {}
    for name, colours, ink, seed, tall in (("fire_0", FIRE, INK_FIRE, 3, 1), ("fire_1", FIRE, INK_FIRE, 8, 1), ("soul_fire_0", SOUL, INK_SOUL, 3, 0.9),
                                           ("soul_fire_1", SOUL, INK_SOUL, 8, 0.9)):
        made[name] = fire(seed, colours, ink, tall=tall)
        save(block + name + ".png", made[name], {"frametime": 2})
    made["water_still"] = water(16, 2, False, 5)
    save(block + "water_still.png", made["water_still"], {"frametime": 3})
    made["water_flow"] = water(32, 4, True, 6)
    save(block + "water_flow.png", made["water_flow"], {"frametime": 2})
    art = OWN + "/textures/particle/ink_"
    puffs = []
    for kind in range(2):
        for i in range(8):
            a = puff(i / 7.5, 11 + kind * 7)
            puffs.append(a)
            save(f"{art}puff_{kind}_{i}.png", a)
    save(art + "flame.png", tongue(FIRE, INK_FIRE))
    save(art + "soul_flame.png", tongue(SOUL, INK_SOUL))
    for i in range(12):
        save(f"{art}blast_{i}.png", blast(i / 11, 5))
    puff_names = [f"noirm:ink_puff_0_{i}" for i in range(8)]
    lists = {"explosion": [f"noirm:ink_blast_{i}" for i in range(12)], "smoke": puff_names, "large_smoke": [n.replace("_0_", "_1_") for n in puff_names], "cloud": puff_names, "poof": [n.replace("_0_", "_1_") for n in puff_names],
             "flame": ["noirm:ink_flame"], "small_flame": ["noirm:ink_flame"], "soul_fire_flame": ["noirm:ink_soul_flame"],
             "campfire_cosy_smoke": [f"noirm:ink_puff_{k}_{i}" for i in (0, 1, 2) for k in (0, 1)], "campfire_signal_smoke": [f"noirm:ink_puff_{k}_{i}" for i in (0, 1, 2) for k in (0, 1)]}
    os.makedirs(MC + "/particles", exist_ok=True)
    for name, textures in lists.items():
        with open(f"{MC}/particles/{name}.json", "w") as f:
            json.dump({"textures": textures}, f, indent=2)
            f.write("\n")
    if "--sheet" in sys.argv:
        big = Image.new("RGBA", (16 * 6 * 12 + 40, 16 * 6 * 5), (60, 110, 50, 255))
        for r, name in enumerate(("fire_0", "fire_1", "water_still")):
            for i in range(12):
                f = Image.fromarray(made[name][i * 32:i * 32 + 16] if r == 2 else made[name][i * 16:i * 16 + 16], "RGBA").resize((96, 96), 0)
                big.paste(f, (i * 96, r * 96), f)
        for i in range(12):
            f = Image.fromarray(puffs[i] if i < 8 else puffs[i], "RGBA").resize((96, 96), 0)
            big.paste(f, (i * 96, 288), f)
        f = Image.fromarray(tongue(FIRE, INK_FIRE), "RGBA").resize((96, 96), 0)
        big.paste(f, (0, 384), f)
        w = Image.fromarray(made["water_flow"][:32], "RGBA").resize((96, 96), 0)
        big.paste(w, (120, 384), w)
        big.convert("RGB").save(sys.argv[sys.argv.index("--sheet") + 1])


main()
