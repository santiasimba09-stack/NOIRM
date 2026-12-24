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


# ------------------------------------------------------------------ the great bell (client/rinnegan/RinneBellRenderer)
BW, BH = 512, 256  # all the way round, and from the crown down to the lip
FACE = 256  # the middle of the face


def _ell(x, y, cx, cy, rx, ry):
    return np.hypot((x - cx) / rx, (y - cy) / ry)


def _dome(d, p=0.6):
    return np.clip(1 - d * d, 0, None) ** p


def _bump(d):
    """A smooth hill, 1 in the middle and 0 from d = 1 on."""
    t = np.clip(1 - d, 0, 1)
    return t * t * (3 - 2 * t)


def bell_height():
    """How far the bronze stands out: bands, the four fields of nubs, and the face of the judge."""
    y, x = np.mgrid[0:BH, 0:BW].astype(float)
    h = np.zeros((BH, BW))
    for y0, wide, up in ((34, 3, .5), (41, 2, .35), (118, 3, .45), (125, 2, .3), (206, 3, .5), (214, 5, .7), (224, 3, .5), (246, 10, 1.1)):  # bands round it
        h = np.maximum(h, up * _bump(np.abs(y - y0) / (wide + 1.5)))
    for cx in range(0, BW, 128):  # posts between the fields
        d = np.minimum(np.abs(x - cx), BW - np.abs(x - cx))
        post = np.where((y > 40) & (y < 206), .42 * _bump(np.clip((d - 5) / 3, 0, 1)), 0)
        h = np.maximum(h, post)
    for field in range(4):  # nubs, three rows of five in each field
        for i in range(5):
            for j in range(3):
                h = np.maximum(h, .95 * _dome(_ell(x, y, field * 128 + 26 + i * 19, 56 + j * 21, 6.2, 6.2), .5))
    # the face lies over all that: a broad mask, wider than the field it sits in
    f = np.zeros_like(h)
    fx, fy = x - FACE, y - 128
    mask = _ell(x, y, FACE, 128, 80, 92)
    f = 1.15 * _bump(np.clip((mask - .62) / .38, 0, 1))
    ax = np.abs(fx)
    f += .85 * _bump(_ell(ax, fy, 33, 22, 28, 26))  # cheeks
    f += .75 * _bump(_ell(ax, fy, 30, 78, 30, 22) * 1.1) * .4  # jowls
    f += 1.7 * _bump(np.hypot(np.clip(ax - 10, 0, None) / 44, (fy + 30 - (30 - np.minimum(ax, 60)) * .34) / 12))  # brows that press down to the middle
    f -= .9 * _bump(np.abs(ax - 5) / 4) * (np.abs(fy + 36) < 13)  # the two folds between them
    f += .75 * _bump(_ell(ax, fy, 34, -6, 25, 15))  # lids
    f -= .85 * _bump(np.abs(fy + 1 - 5 * np.sin(np.clip((ax - 10) / 48, 0, 1) * np.pi)) / 2.6) * ((ax > 10) & (ax < 58))  # the line where they meet
    f += 1.35 * _bump(np.hypot(fx / 11, np.clip(np.abs(fy - 0) - 24, 0, None) / 14))  # the nose
    f += 1.1 * _bump(_ell(ax, fy, 11, 27, 11, 9))
    f -= .9 * _bump(_ell(ax, fy, 9, 34, 5, 3))
    lip = 54 + 5 * (ax / 34) ** 2
    f += .85 * _bump(np.abs(fy - lip + 5) / 6.5) * (ax < 34)
    f += .95 * _bump(np.abs(fy - lip - 6) / 7.5) * (ax < 27)
    f -= 1.1 * _bump(np.abs(fy - lip) / 2.4) * (ax < 38)  # the mouth is shut
    f -= .5 * _bump(np.abs(ax - 36 - (fy - 20) * .28) / 3.4) * ((fy > 18) & (fy < 66))  # from the nose down beside it
    f += .8 * _bump(_ell(fx, fy, 0, 79, 20, 12))  # chin
    third = _ell(fx, fy, 0, -62, 12, 12)  # a wheel on the forehead
    f += .5 * (np.abs(np.sin(np.clip(third, 0, 1) * np.pi * 2.5)) * (third < 1))
    over = np.clip((1.0 - mask) / .12, 0, 1)
    return h * (1 - over) + (f + .35) * over


def _shade(h, deep=2.4):
    gy, gx = np.gradient(h * 6)
    n = np.dstack([-gx, -gy, np.full_like(h, deep)])
    n /= np.linalg.norm(n, axis=2, keepdims=True)
    light = np.array([-.45, -.68, .58])
    return n @ (light / np.linalg.norm(light)), n


def bell():
    rng = np.random.default_rng(108)
    h = bell_height()
    lit, n = _shade(h, 1.7)
    soft = np.array(Image.fromarray((np.clip(h / 3, 0, 1) * 255).astype(np.uint8)).resize((64, 32), Image.BILINEAR).resize((BW, BH), Image.BILINEAR)) / 255. * 3
    hollow = np.clip((soft - h) * 1.7, 0, 1)
    blot = noise(rng, BH, BW, 32) * .5 + noise(rng, BH, BW, 12) * .3 + noise(rng, BH, BW, 4) * .2
    old = np.clip((blot - .52) * 3.2 + hollow * .9, 0, 1)  # green where water stood
    # three tones and a line, as everything here is drawn
    tone = np.clip(.62 + .75 * (lit - .55), .25, 1.45)
    tone = .55 * tone + .45 * np.select([lit < .28, lit < .50, lit < .80], [.34, .68, 1.0], 1.62)
    base = rgb(0x9A6732)[None, None] * (1 - old[..., None]) + rgb(0x3F6E62)[None, None] * old[..., None]
    img = np.zeros((BH, BW, 4))
    img[..., :3] = base * tone[..., None] * (.92 + .16 * rng.random((BH, BW)))[..., None]
    edge = np.clip((np.hypot(*np.gradient(h)) - .16) * 5, 0, 1) * (lit < .5)
    img[..., :3] *= (1 - .62 * edge)[..., None]
    for _ in range(26):  # long runs of green below the bands
        x0, y0, l = rng.integers(0, BW), rng.choice([44, 128, 228]), rng.integers(10, 46)
        for k in range(l):
            if y0 + k < BH:
                img[y0 + k, x0 % BW, :3] = img[y0 + k, x0 % BW, :3] * .5 + rgb(0x6FA891) * .5 * (1 - k / l) + rgb(0x3F6E62) * .5 * (k / l)
    img[..., 3] = 255
    save("bell", img)


def bell_eyes():
    """What shows when the lids open: rings, as in the eyes that called it."""
    y, x = np.mgrid[0:BH, 0:BW].astype(float)
    ax, fy = np.abs(x - FACE), y - 128
    img = np.zeros((BH, BW, 4))
    slit = (np.abs(fy + 2) < 11 * np.sin(np.clip((ax - 9) / 50, 0, 1) * np.pi)) & (ax > 9) & (ax < 59)
    r = np.hypot(ax - 34, (fy + 2) * 1.05)
    ring = np.abs((r / 5.2) % 1 - .5) < .17
    img[..., :3] = np.where(ring[..., None], rgb(0x2A1650), rgb(0xCDBBFF))
    img[..., :3] = np.where((r < 2.6)[..., None], rgb(0x160A2C), img[..., :3])
    img[..., 3] = np.where(slit, 255, 0)
    save("bell_eyes", img)


def bell_runes():
    """The writing round the lip and under the crown; it lights when the bell is struck."""
    rng = np.random.default_rng(1908)
    img = np.zeros((BH, BW, 4))
    for y0, step, tall in ((228, 16, 14), (24, 16, 9)):
        for x0 in range(2, BW - 8, step):
            cells = rng.random((5, 5)) < .42
            cells[:, 2] |= rng.random(5) < .6
            cells[rng.integers(0, 5)] = True
            for j in range(5):
                for i in range(5):
                    if cells[j, i]:
                        a, b = y0 + j * tall // 5, y0 + (j + 1) * tall // 5
                        img[a:max(b, a + 1), x0 + i * 2:x0 + i * 2 + 2] = (*rgb(0xE6DCFF), 255)
    save("bell_runes", img)


def _figure(d, x, y, k, ink, lean=0., arm=0., down=False):
    """Somebody, drawn with six strokes."""
    a = np.radians(lean)
    p = lambda u, v: (x + k * (u * np.cos(a) - v * np.sin(a)), y - k * (v * np.cos(a) + u * np.sin(a)))
    if down:
        p = lambda u, v: (x + k * (v - 9), y - k * (u * .7 + 1.5))
    w = max(1, int(2.6 * k))
    d.line([p(0, 9), p(0, 17)], fill=ink, width=w + 1)
    d.line([p(0, 9), p(-3.4, 0)], fill=ink, width=w)
    d.line([p(0, 9), p(3.6, 0)], fill=ink, width=w)
    d.line([p(0, 16), p(6.5 * np.cos(np.radians(arm)), 16 + 6.5 * np.sin(np.radians(arm)))], fill=ink, width=w)
    d.line([p(0, 16), p(-5, 11)], fill=ink, width=w)
    c = p(0, 20)
    d.ellipse([c[0] - 2.7 * k, c[1] - 2.7 * k, c[0] + 2.7 * k, c[1] + 2.7 * k], fill=ink)


def bell_in():
    """The inside is polished: it throws the light about, and it remembers. Eight small pictures of how things ended."""
    from PIL import ImageDraw
    rng = np.random.default_rng(8)
    y, x = np.mgrid[0:BH, 0:BW].astype(float)
    shine = .62 + .22 * np.sin(x / BW * np.pi * 14 + .8 * np.sin(y / 30)) ** 3 + .20 * np.sin(x / BW * np.pi * 6 + 1) ** 5 + .10 * np.sin(y / 9)
    col = rgb(0xC98A3C)[None, None] * shine[..., None] + rgb(0xFFE3A0)[None, None] * (np.clip(shine - .86, 0, 1) * 1.6)[..., None]
    img = Image.fromarray(np.clip(np.dstack([col, np.full((BH, BW), 255)]), 0, 255).astype(np.uint8), "RGBA")
    big = Image.new("L", (BW * 2, BH * 2), 0)
    d = ImageDraw.Draw(big)
    for i in range(8):
        cx, g = i * 128 + 64, 330
        d.line([(cx - 52, g), (cx - 20, g + 3), (cx + 18, g - 2), (cx + 52, g + 2)], fill=230, width=4)  # the ground
        if i == 0:
            _figure(d, cx - 22, g, 2.6, 255, -10, 10); _figure(d, cx + 26, g, 2.6, 255, 16, 40)
            d.line([(cx - 6, g - 46), (cx + 20, g - 58)], fill=255, width=3)
        elif i == 1:
            _figure(d, cx - 20, g, 2.6, 255, 0, -20); _figure(d, cx + 26, g, 2.4, 255, down=True)
        elif i == 2:
            for k in range(3):
                d.rectangle([cx - 40 + k * 30, g - 30 - k * 6, cx - 26 + k * 30, g], fill=235)
                d.pieslice([cx - 40 + k * 30, g - 38 - k * 6, cx - 26 + k * 30, g - 22 - k * 6], 180, 360, fill=235)
        elif i == 3:
            d.polygon([(cx - 34, g), (cx - 34, g - 34), (cx, g - 60), (cx + 34, g - 34), (cx + 34, g)], fill=225)
            for k in range(5):
                fx = cx - 30 + k * 15
                d.polygon([(fx - 7, g - 40), (fx, g - 84 - (k % 2) * 18), (fx + 7, g - 40)], fill=255)
        elif i == 4:
            _figure(d, cx, g, 1.9, 255, 0, -60)
            d.ellipse([cx - 44, g - 128, cx + 44, g - 40], outline=200, width=4)
        elif i == 5:
            for k in range(4):
                _figure(d, cx - 40 + k * 26, g, 1.6 + .2 * (k % 2), 255, 0, 80 if k % 2 else -40)
        elif i == 6:
            d.line([(cx - 4, g), (cx + 2, g - 70), (cx - 10, g - 104)], fill=255, width=8)
            for a, l in ((40, 44), (140, 40), (75, 36), (110, 48)):
                d.line([(cx, g - 74), (cx + l * np.cos(np.radians(a)), g - 74 - l * np.sin(np.radians(a)))], fill=255, width=4)
            for k in range(3):
                bx, by = cx - 30 + k * 28, g - 118 + (k % 2) * 16
                d.line([(bx - 9, by - 5), (bx, by), (bx + 9, by - 6)], fill=255, width=4)
        else:
            _figure(d, cx - 8, g, 2.6, 255, 0, -75)
            d.ellipse([cx - 30, g - 82, cx + 14, g - 38], outline=160, width=3)
    ink = np.array(big.resize((BW, BH), Image.LANCZOS)) / 255.
    a = np.array(img, float)
    a[..., :3] = a[..., :3] * (1 - .86 * ink[..., None]) + rgb(0x1C0F1E) * .86 * ink[..., None]
    a[:14, :, :3] *= .35
    a[-12:, :, :3] = rgb(0x8A5A2E) * (1.1 + .25 * (np.arange(12) % 6 < 2))[:, None, None]
    save("bell_in", a)


def bell_warm():
    """And when it mends: lotus flowers that stand on water, cranes, and a wheel for a sun."""
    from PIL import ImageDraw
    S = 2
    y, x = np.mgrid[0:BH, 0:BW].astype(float)
    glow = .86 + .10 * np.sin(x / BW * np.pi * 10 + .7 * np.sin(y / 26)) ** 3 + .12 * np.exp(-((y - 120) / 60) ** 2)
    col = rgb(0xE9B65C)[None, None] * glow[..., None]
    col = col + (rgb(0xFFF2CC) - col) * np.clip(1 - np.abs(y - 118) / 110, 0, 1)[..., None] * .45
    big = Image.fromarray(np.clip(np.dstack([col, np.full((BH, BW), 255)]), 0, 255).astype(np.uint8), "RGBA").resize((BW * S, BH * S), Image.BILINEAR)
    over = Image.new("RGBA", big.size, (0, 0, 0, 0))
    d = ImageDraw.Draw(over)

    def petal(cx, cy, a, l, w, fill, line):
        t = np.linspace(0, np.pi, 14)
        along, out = (1 - np.cos(t)) / 2 * l, np.sin(t) ** .8 * w * (1 - .25 * (1 - np.cos(t)) / 2)
        pts = [(u, v) for u, v in zip(along, out)] + [(u, -v) for u, v in zip(along[::-1], out[::-1])]
        c, n = np.cos(a), np.sin(a)
        p = [(cx + u * c - v * n, cy - (u * n + v * c)) for u, v in pts]
        d.polygon(p, fill=fill)
        d.line(p + [p[0]], fill=line, width=3)

    line = (*[int(v) for v in rgb(0x8A4A1E)], 255)
    for i in range(6):
        cx, cy, k = (i + .5) * BW * S / 6, (150 + (i % 2) * 14) * S, 1.0 - .22 * (i % 2)
        for r in range(3):  # rings on the water it stands on
            d.ellipse([cx - (46 + r * 22) * k, cy - 5 - r * 4, cx + (46 + r * 22) * k, cy + 11 + r * 5], outline=(255, 246, 214, 210 - r * 50), width=3)
        for a in (12, 168, 34, 146):
            petal(cx, cy, np.radians(a), 74 * k, 12 * k, (247, 176, 150, 255), line)
        for a in (56, 124):
            petal(cx, cy, np.radians(a), 82 * k, 15 * k, (252, 200, 176, 255), line)
        for a in (72, 108, 90):
            petal(cx, cy, np.radians(a), 86 * k, 15 * k, (255, 226, 206, 255), line)
        d.ellipse([cx - 9 * k, cy - 14 * k, cx + 9 * k, cy + 2], fill=(255, 214, 96, 255), outline=line)
    for i in range(3):  # suns with spokes
        cx, cy = (i + .5) * BW * S / 3 + BW * S / 12, 62 * S
        for r in (40, 30, 14):
            d.ellipse([cx - r, cy - r, cx + r, cy + r], outline=line, width=4)
        for a in range(8):
            c, n = np.cos(a * np.pi / 4), np.sin(a * np.pi / 4)
            d.line([(cx + 14 * c, cy + 14 * n), (cx + 30 * c, cy + 30 * n)], fill=line, width=4)
    for i in range(6):  # cranes
        cx, cy, f = (i + .1) * BW * S / 6 + 20, (84 + 13 * (i * 2 % 3)) * S, 1 if i % 2 else -1
        ink, white = (74, 40, 30, 255), (255, 250, 238, 255)
        d.polygon([(cx - 4 * f, cy), (cx - 34 * f, cy - 26), (cx - 16 * f, cy - 2)], fill=white, outline=ink)
        d.polygon([(cx + 2 * f, cy), (cx - 12 * f, cy - 36), (cx + 12 * f, cy - 2)], fill=white, outline=ink)
        d.ellipse([cx - 16, cy - 5, cx + 16, cy + 6], fill=white, outline=ink)
        d.line([(cx + 14 * f, cy), (cx + 30 * f, cy - 5), (cx + 40 * f, cy - 4)], fill=ink, width=4)
        d.line([(cx - 14 * f, cy + 1), (cx - 36 * f, cy + 7)], fill=ink, width=3)
        d.ellipse([cx + 27 * f - 3, cy - 9, cx + 27 * f + 3, cy - 3], fill=(208, 48, 40, 255))
    big.alpha_composite(over)
    a = np.array(big.resize((BW, BH), Image.LANCZOS), float)
    a[:10, :, :3] *= .7
    save("bell_warm", a)



# Where the black rods of each of the six go into the face (0-8 across from their right, 0-8 down): SixLayer.FACE has the same places.
FACES = {
    "deva": [(1.0, 5.2), (1.0, 6.2), (7.0, 5.2), (7.0, 6.2), (4.0, 7.4), (4.0, 1.2)],
    "asura": [(2.4, 1.6), (5.6, 1.6), (0.6, 6.6), (7.4, 6.6), (4.0, 7.2)],
    "animal": [(1.2, 5.0), (0.8, 5.9), (6.8, 5.0), (7.2, 5.9), (3.0, 2.2), (5.0, 2.2)],
    "preta": [(2.6, 6.2), (3.3, 6.2), (4.0, 6.2), (4.7, 6.2), (5.4, 6.2)],
    "human": [(4.0, 0.9), (4.0, 1.9), (0.5, 3.0), (7.5, 3.0), (2.4, 6.8), (5.6, 6.8)],
    "naraka": [(2.6, 1.0), (5.4, 1.0), (4.0, 2.2), (2.2, 6.9), (5.8, 6.9), (4.0, 7.5)],
}


def six():
    """Over the skin of whoever is held up by black rods, 256 x 256 over a player's skin: grey, see-through, dark round the eyes, veins, a bruise
    round every hole. One for each path."""
    for n, (path, holes) in enumerate(FACES.items()):
        rng = np.random.default_rng(580 + n)
        size, k = 256, 4
        img = np.zeros((size, size, 4))
        tone = 0.86 + 0.20 * noise(rng, size, size, 16) + 0.10 * noise(rng, size, size, 4)
        img[..., :3] = rgb(0xAAA4AE) * tone[..., None]
        img[..., 3] = 214
        veins = np.zeros((size, size))
        for _ in range(130):  # thin dark lines that wander and fork
            x, y, a = rng.random() * size, rng.random() * size, rng.random() * 6.28
            for step in range(int(10 + 26 * rng.random())):
                a += (rng.random() - 0.5) * 0.9
                x, y = (x + np.cos(a)) % size, (y + np.sin(a)) % size
                veins[int(y), int(x)] = max(veins[int(y), int(x)], 0.65 - step * 0.014)
        img[..., :3] = img[..., :3] * (1 - veins[..., None] * 0.55) + rgb(0x3A2E52) * (veins[..., None] * 0.55)
        fy, fx = np.mgrid[0:8 * k, 0:8 * k]
        u, v = (fx + 0.5) / k, (fy + 0.5) / k
        face = img[8 * k:16 * k, 8 * k:16 * k]
        dark = np.zeros_like(u)
        for ex in (2.1, 5.9):  # the eyes lie deep
            dark = np.maximum(dark, 0.72 * np.exp(-(((u - ex) / 1.35) ** 2 + ((v - 4.3) / 1.0) ** 2)))
        for ex in (0.9, 7.1):  # no cheeks left
            dark = np.maximum(dark, 0.42 * np.exp(-(((u - ex) / 0.9) ** 2 + ((v - 6.1) / 1.2) ** 2)))
        for hx_, hy in holes:
            dark = np.maximum(dark, 0.85 * np.exp(-(((u - hx_) ** 2 + (v - hy) ** 2) / 0.22)))
        mouth = (abs(v - 6.35) < 0.14) & (abs(u - 4) < 1.25)
        dark[mouth] = np.maximum(dark[mouth], 0.8)
        face[..., :3] = face[..., :3] * (1 - dark[..., None]) + rgb(0x1E1628) * dark[..., None]
        face[..., 3] = 214 + 30 * dark
        img[0:8 * k, 0:64 * k, 3] = 0  # their own hair stays theirs: not the top, the back, nor under it at the sides
        img[8 * k:16 * k, 24 * k:64 * k, 3] = 0
        img[8 * k:11 * k, 0:24 * k, 3] *= np.linspace(0, 1, 3 * k)[:, None] ** 0.6
        for x, y, w, h in ((0, 32, 56, 16), (0, 48, 16, 16), (48, 48, 16, 16)):  # nothing on what is worn over the skin
            img[y * k:(y + h) * k, x * k:(x + w) * k, 3] = 0
        save("six_" + path, img)


ALL = {"bell_warm": bell_warm, "arm_metal": arm_metal, "bell": bell, "bell_eyes": bell_eyes, "bell_runes": bell_runes, "bell_in": bell_in, "six": six}

if __name__ == "__main__":
    for name in sys.argv[1:] or ALL:
        ALL[name]()
