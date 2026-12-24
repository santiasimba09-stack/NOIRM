"""Paints the Rinnegan's own textures (0.57.0): the metal inside the Warriors' arms, the bell of the Judged, the husk, the black rods.

    python3 tools/rinnegen/gen_textures.py            # all of them
    python3 tools/rinnegen/gen_textures.py arm_metal  # one

Everything is painted from numbers with a fixed seed: no picture is read in. Output: textures/entity/rinne/*.png.
"""
import os
import sys

import numpy as np
from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), "..", "..", "src/main/resources/assets/noirm/textures/entity/rinne")


def rgb(h):
    return np.array([h >> 16 & 255, h >> 8 & 255, h & 255], float)


def noise(rng, h, w, cell):
    """Soft blotches that repeat at the edges."""
    a = rng.random((max(1, h // cell), max(1, w // cell)))
    y, x = np.arange(h) / cell, np.arange(w) / cell
    y0, x0 = y.astype(int), x.astype(int)
    fy, fx = (y - y0)[:, None], (x - x0)[None, :]
    g = lambda i, j: a[(y0 + i) % a.shape[0]][:, (x0 + j) % a.shape[1]]
    return (g(0, 0) * (1 - fx) + g(0, 1) * fx) * (1 - fy) + (g(1, 0) * (1 - fx) + g(1, 1) * fx) * fy


def save(name, img):
    os.makedirs(OUT, exist_ok=True)
    Image.fromarray(np.clip(img, 0, 255).astype(np.uint8), "RGBA").save(os.path.join(OUT, name + ".png"))
    print(name)


def panel(img, x, y, w, h, base, rng, seam=True, rivets=True):
    """One plate of steel: lighter at the top edge, dark at the bottom, brushed, with a rivet in each corner."""
    v = np.linspace(1.22, 0.78, h)[:, None] + (rng.random((h, 1)) - 0.5) * 0.10 + (rng.random((h, w)) - 0.5) * 0.10
    img[y:y + h, x:x + w, :3] = rgb(base) * v[..., None]
    img[y:y + h, x:x + w, 3] = 255
    if seam:
        img[y, x:x + w, :3] = rgb(base) * 1.55
        img[y:y + h, x, :3] = rgb(base) * 1.3
        img[y + h - 1, x:x + w, :3] = rgb(0x14141C)
        img[y:y + h, x + w - 1, :3] = rgb(0x1A1A24)
    if rivets and w > 5 and h > 5:
        for cx, cy in ((1, 1), (w - 3, 1), (1, h - 3), (w - 3, h - 3)):
            img[y + cy, x + cx, :3] = rgb(0xD8DCE8)
            img[y + cy + 1, x + cx, :3] = rgb(0x20202A)


def arm_metal():
    """64 x 64. Top left: plates; top right: a barrel's mouth and a gear; middle: a piston; bottom: bronze, and a strip of heat."""
    rng = np.random.default_rng(57)
    img = np.zeros((64, 64, 4))
    for x, y, w, h, c in ((0, 0, 16, 16, 0x5A6070), (16, 0, 16, 16, 0x4A4F60), (0, 16, 10, 16, 0x505668), (10, 16, 12, 9, 0x666C7E), (10, 25, 12, 7, 0x424656), (22, 16, 10, 16, 0x565C6E)):
        panel(img, x, y, w, h, c, rng)
    for x in range(2, 9):  # vents in one of the plates
        if x % 2 == 0:
            img[20:28, x, :3] = rgb(0x12121A)
    yy, xx = np.mgrid[0:16, 0:16]
    r = np.hypot(yy - 7.5, xx - 7.5)
    a = np.arctan2(yy - 7.5, xx - 7.5)
    mouth = np.where(r[..., None] < 3.4, rgb(0x0A0608), np.where(r[..., None] < 4.6, rgb(0xC8784A), np.where(r[..., None] < 7.6, rgb(0x4C5262) * (1.1 - 0.05 * r[..., None]), rgb(0x23252F))))
    img[0:16, 32:48, :3] = mouth
    gear = np.where((r < 6.2 + 1.3 * (np.cos(a * 8) > 0))[..., None], rgb(0x8A6A46) * (1.25 - 0.06 * r[..., None]), rgb(0x15151D))
    gear = np.where((r < 2.0)[..., None], rgb(0x1A1A22), gear)
    img[0:16, 48:64, :3] = gear
    img[0:16, 32:64, 3] = 255
    shine = np.array([0.35, 0.55, 0.9, 1.6, 1.9, 1.3, 0.9, 0.75, 0.62, 0.5, 0.42, 0.36, 0.33, 0.3, 0.28, 0.26])
    img[16:32, 32:64, :3] = (rgb(0x9AA2B6)[None, None] * np.repeat(shine, 2)[None, :, None]) * (1 + (rng.random((16, 32, 1)) - 0.5) * 0.06)
    img[16:32, 32:64, 3] = 255
    for y in range(17, 32, 5):
        img[y, 32:64, :3] *= 0.45
    # bronze trim
    img[32:48, 0:32, :3] = rgb(0xA8723C) * (np.linspace(1.3, 0.62, 16)[:, None, None] + (rng.random((16, 32, 1)) - 0.5) * 0.12)
    img[32:48, 0:32, 3] = 255
    for x in range(0, 32, 4):
        img[34:46, x, :3] *= 0.55
        img[34:46, (x + 1) % 32, :3] *= 1.25
    # inside of a shell: cables between ribs
    panel(img, 32, 32, 32, 16, 0x343846, rng, rivets=False)
    for i, c in enumerate((0x8C3A2A, 0x3A3E4E, 0xA8723C, 0x2A2D3A)):
        x = 35 + i * 7
        wave = (np.sin(np.arange(14) * 0.7 + i) * 0.9).astype(int)
        for k in range(14):
            img[33 + k, x + wave[k]:x + wave[k] + 2, :3] = rgb(c) * (1.15 if k % 3 else 0.7)
    # heat
    t = np.linspace(0, 1, 64)
    img[48:64, :, :3] = (rgb(0xFF7A3C)[None, None] * (0.75 + 0.5 * np.sin(np.linspace(0, np.pi, 16)))[:, None, None]) * (0.85 + 0.3 * np.sin(t * 40)[None, :, None])
    img[52:60, :, :3] = np.maximum(img[52:60, :, :3], rgb(0xFFE2B0))
    img[48:64, :, 3] = 255
    save("arm_metal", img)


ALL = {"arm_metal": arm_metal}

if __name__ == "__main__":
    for name in sys.argv[1:] or ALL:
        ALL[name]()
