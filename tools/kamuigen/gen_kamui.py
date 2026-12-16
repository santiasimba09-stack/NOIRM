#!/usr/bin/env python3
"""The Kamui's textures (docs/WAVE_EYES.md): its stone, the vortex, the eyepatch.

Our own designs from written descriptions (no franchise art):
- kamui_stone: the floating prisms' pale grey-beige stone, smooth with soft mottling, faint layer lines and a few
  hairline cracks (the anime's earthen boxes; the manga's plain blocks). Tiles seamlessly.
- kamui_stone_dark: the same stone in shadow, cooler and darker (the prisms' undersides and bands).
- kamui_vortex: white spiral arms fading outward, on transparent (tinted and layered by the renderer).
- kamui_vortex_core: a soft round dark core with a tight spiral, on transparent.
- kamui_vortex_ring: a thin dark rim with a slow ripple (space bending at the vortex's edge), on transparent.
- kamui_vortex_ring_screen: the same rim at 512x512, for the first-person swirl drawn across the whole screen.
- eyepatch: a dark cloth patch over the left eye on a thin band around the head (armour layer, 256x128 like the
  other gear) and its 16x16 item icon.

Writes (seeded: reruns give the same bytes):
    src/main/resources/assets/noirm/textures/block/kamui_stone.png, kamui_stone_dark.png  (16x16)
    src/main/resources/assets/noirm/textures/entity/kamui_vortex.png, kamui_vortex_core.png, kamui_vortex_ring.png  (64x64),
        kamui_vortex_ring_screen.png  (512x512)
    src/main/resources/assets/noirm/textures/models/armor/eyepatch_layer_1.png  (256x128)
    src/main/resources/assets/noirm/textures/item/eyepatch.png  (16x16)

Run from the repository root:
    python3 tools/kamuigen/gen_kamui.py
"""
import math
import os
import random

from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..")
ASSETS = os.path.join(ROOT, "src", "main", "resources", "assets", "noirm", "textures")


def save(img, *parts):
    path = os.path.join(ASSETS, *parts)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    img.save(path, optimize=True)
    print("wrote", os.path.relpath(path, ROOT))


def clamp(v):
    return max(0, min(255, int(round(v))))


def tile_noise(size, cells, rng):
    """Smooth value noise that tiles (a grid of random values, bilinear with wrap)."""
    grid = [[rng.random() for _ in range(cells)] for _ in range(cells)]

    def at(x, y):
        gx, gy = x / size * cells, y / size * cells
        x0, y0 = int(gx) % cells, int(gy) % cells
        x1, y1 = (x0 + 1) % cells, (y0 + 1) % cells
        fx, fy = gx - int(gx), gy - int(gy)
        fx, fy = fx * fx * (3 - 2 * fx), fy * fy * (3 - 2 * fy)
        a = grid[y0][x0] * (1 - fx) + grid[y0][x1] * fx
        b = grid[y1][x0] * (1 - fx) + grid[y1][x1] * fx
        return a * (1 - fy) + b * fy

    return at


def stone(base, seed, dark=False):
    rng = random.Random(seed)
    big = tile_noise(16, 4, rng)
    small = tile_noise(16, 8, rng)
    img = Image.new("RGBA", (16, 16))
    px = img.load()
    for y in range(16):
        for x in range(16):
            n = 0.6 * big(x, y) + 0.4 * small(x, y)
            shade = (n - 0.5) * (22 if not dark else 16)
            layer = -6 if y in (5, 12) else 0  # faint layer lines
            grain = rng.uniform(-4, 4)
            r, g, b = (c + shade + layer + grain for c in base)
            px[x, y] = (clamp(r), clamp(g), clamp(b), 255)
    # A few hairline cracks, wrapping at the edges.
    for _ in range(2):
        x, y = rng.randrange(16), rng.randrange(16)
        for _ in range(rng.randint(4, 7)):
            r, g, b, _a = px[x % 16, y % 16]
            px[x % 16, y % 16] = (clamp(r - 26), clamp(g - 26), clamp(b - 24), 255)
            x += rng.choice((-1, 0, 1, 1))
            y += rng.choice((0, 1))
    return img


def vortex(size, arms, twist, width, seed, core=False):
    rng = random.Random(seed)
    img = Image.new("RGBA", (size, size))
    px = img.load()
    c = (size - 1) / 2
    for y in range(size):
        for x in range(size):
            dx, dy = x - c, y - c
            r = math.hypot(dx, dy) / c
            if r > 1:
                continue
            a = math.atan2(dy, dx)
            phase = arms * (a + twist * math.log(r + 0.08))
            arm = 0.5 + 0.5 * math.cos(phase)
            arm = arm ** width
            fade = (1 - r) ** 0.9
            if core:
                disc = max(0.0, 1 - (r / 0.75) ** 3)
                alpha = 255 * min(1.0, disc * (0.75 + 0.25 * arm))
                v = 255 * (0.15 + 0.35 * arm * r)
            else:
                # Strong, near-opaque arms that thin out toward the rim (the renderer tints and layers them).
                alpha = 255 * min(1.0, 3.0 * arm * fade ** 0.6 * min(1.0, r * 4))
                v = 200 + 55 * arm
            alpha *= 1 + rng.uniform(-0.04, 0.04)
            px[x, y] = (clamp(v), clamp(v), clamp(v + 8), clamp(alpha))
    return img


def ring(size, seed):
    """A thin dark rim with a slow ripple: where space bends round the vortex's edge."""
    rng = random.Random(seed)
    wobble = [rng.uniform(0, math.tau) for _ in range(3)]
    img = Image.new("RGBA", (size, size))
    px = img.load()
    c = (size - 1) / 2
    for y in range(size):
        for x in range(size):
            dx, dy = x - c, y - c
            r = math.hypot(dx, dy) / c
            a = math.atan2(dy, dx)
            mid = 0.80 + 0.035 * math.sin(5 * a + wobble[0]) + 0.02 * math.sin(9 * a + wobble[1])
            width = 0.07 + 0.03 * (0.5 + 0.5 * math.sin(3 * a + wobble[2]))
            d = abs(r - mid) / width
            if d >= 1:
                continue
            alpha = 235 * (1 - d * d)
            v = 34 + 26 * d
            px[x, y] = (clamp(v), clamp(v), clamp(v + 12), clamp(alpha))
    return img


def eyepatch():
    s = 4  # 64x32 armour layout at 4x
    img = Image.new("RGBA", (64 * s, 32 * s), (0, 0, 0, 0))
    px = img.load()
    band = (24, 22, 26, 255)
    band_hi = (46, 44, 50, 255)
    cloth = (16, 15, 18, 255)
    stitch = (58, 56, 62, 255)
    # The band at eye height (head rows 11-12 of 64x32) around the front, both sides and the back.
    faces = [(0, 8), (8, 8), (16, 8), (24, 8)]  # right, front, left, back: x origin, y origin (8x8 each)
    for fx, fy in faces:
        for x in range(fx * s, (fx + 8) * s):
            for y in range((fy + 3) * s + 1, (fy + 4) * s - 1):
                px[x, y] = band_hi if y == (fy + 3) * s + 1 else band
    # The patch over the left eye: on the front face, the viewer's right (head x 13-15, rows 10-13).
    x0, x1 = 12 * s + 2, 15 * s + 2
    y0, y1 = 10 * s + 1, 13 * s + 3
    for x in range(x0, x1):
        for y in range(y0, y1):
            nx = (x - x0) / (x1 - x0) - 0.5
            ny = (y - y0) / (y1 - y0) - 0.5
            if (nx * nx) / 0.25 + (ny * ny) / 0.25 > 1.0:
                continue  # rounded
            edge = (nx * nx) / 0.25 + (ny * ny) / 0.25 > 0.72
            px[x, y] = stitch if edge and (x + y) % 3 == 0 else cloth
    save(img, "models", "armor", "eyepatch_layer_1.png")

    icon = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    ip = icon.load()
    for x in range(1, 15):
        ip[x, 6] = band_hi
        ip[x, 7] = band
    for x in range(8, 14):
        for y in range(4, 11):
            nx, ny = (x - 10.5) / 3.0, (y - 7.0) / 3.5
            if nx * nx + ny * ny <= 1.0:
                ip[x, y] = stitch if nx * nx + ny * ny > 0.7 else cloth
    save(icon, "item", "eyepatch.png")


def main():
    save(stone((176, 170, 158), 0x4A3E1), "block", "kamui_stone.png")
    save(stone((92, 90, 96), 0x4A3E2, dark=True), "block", "kamui_stone_dark.png")
    save(vortex(64, 3, 2.4, 2.2, 0x4A3E3), "entity", "kamui_vortex.png")
    save(vortex(64, 4, 3.2, 1.5, 0x4A3E4, core=True), "entity", "kamui_vortex_core.png")
    save(ring(64, 0x4A3E5), "entity", "kamui_vortex_ring.png")
    save(ring(512, 0x4A3E5), "entity", "kamui_vortex_ring_screen.png")  # stretched across the screen: needs the pixels
    eyepatch()


if __name__ == "__main__":
    main()
