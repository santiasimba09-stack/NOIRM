#!/usr/bin/env python3
"""Icons: the new and remade weapons photographed from their own solid models, and the small ninja tools painted here.

    python3 tools/weapongen/gen_item_icons.py       after gen_3d.py
"""
import os
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from draw import draw  # noqa: E402

OUT = "src/main/resources/assets/noirm/textures/item"
INK = np.array((20, 16, 22), float)
S = 64
# name: the turn it is seen at (x, y, z)
SOLID = {
    "scythe": (0, 12, -45), "sai": (0, 15, -45), "giant_fan": (0, 10, -40), "bow": (0, 0, -45), "gun": (0, 0, -45), "raijin_sword": (0, 20, -45), "totsuka": (0, 20, -45),
    "seven_star_sword": (0, 20, -45), "banana_fan": (0, 10, -40), "golden_rope": (0, 20, -20), "crimson_gourd": (0, 20, -20),
    "kubikiribocho": (0, 8, -45), "samehada": (0, 20, -45), "kiba": (0, 12, -45), "nuibari": (0, 15, -45), "kabutowari": (0, 12, -45), "shibuki": (0, 10, -45),
    "hiramekarei": (0, 10, -45), "war_fan": (0, 10, -45), "war_arrow": (0, 0, -45),
}


def ink(im, width=1):
    """The dark line round it, like every other icon of ours."""
    a = np.asarray(im, float).copy()
    solid = a[..., 3] > 110
    a[..., 3] = np.where(solid, 255, 0)
    near = np.zeros_like(solid)
    for dy in range(-width, width + 1):
        for dx in range(-width, width + 1):
            if abs(dx) + abs(dy) <= width:
                near |= np.roll(np.roll(solid, dy, 0), dx, 1)
    line = near & ~solid
    a[line] = (*INK, 255)
    return Image.fromarray(a.astype(np.uint8), "RGBA")


def photo(name, turn):
    return ink(draw(name, S, S, turn, margin=2, over=4))


class Paint:
    """A small picture made of lit solids: coordinates 0..64, light from the upper left."""

    def __init__(self, seed):
        self.c = np.zeros((S, S, 4))
        self.r = np.random.default_rng(seed)
        self.y, self.x = np.mgrid[0:S, 0:S] + .5
        self.grain = self.r.normal(0, .06, (S, S))

    def put(self, on, light, tone):
        t = np.array([int(tone[i:i + 2], 16) for i in (1, 3, 5)], float)
        k = np.clip(light + self.grain, .25, 1.5)[..., None]
        col = np.where(k > 1, 255 - (255 - t) * (2 - k).clip(0, 1), t * k)
        self.c[on] = np.concatenate([col.clip(0, 255), np.full((S, S, 1), 255.)], -1)[on]
        return self

    def ball(self, cx, cy, rx, ry, tone, squash=1.):
        u, v = (self.x - cx) / rx, (self.y - cy) / ry
        d = u * u + v * v
        z = np.sqrt(np.clip(1 - d, 0, 1))
        return self.put(d < 1, .45 + .75 * np.clip(-.45 * u - .6 * v + .66 * z, 0, 1) ** 1.3 * squash, tone)

    def bar(self, x0, y0, x1, y1, w0, w1, tone, flat=False):
        d = np.array((x1 - x0, y1 - y0), float)
        n = np.linalg.norm(d)
        d /= n
        s = (self.x - x0) * d[0] + (self.y - y0) * d[1]
        t = -(self.x - x0) * d[1] + (self.y - y0) * d[0]
        w = w0 + (w1 - w0) * np.clip(s / n, 0, 1)
        q = t / np.maximum(w, .01)
        side = 1 if d[0] >= 0 else -1
        lit = np.full_like(q, .92) if flat else .55 + .6 * np.clip(.75 * np.sqrt(np.clip(1 - q * q, 0, 1)) - .55 * q * side, 0, 1)
        return self.put((s >= 0) & (s <= n) & (np.abs(q) < 1), lit, tone)

    def ring(self, cx, cy, rx, ry, w, tone, a0=0, a1=360):
        ang = np.degrees(np.arctan2(self.y - cy, self.x - cx)) % 360
        k = np.sqrt(((self.x - cx) / rx) ** 2 + ((self.y - cy) / ry) ** 2)
        q = (k - 1) * min(rx, ry) / w
        return self.put((np.abs(q) < 1) & (ang >= a0) & (ang <= a1), .6 + .5 * np.clip(.8 - q * .6 * np.sign(cy - self.y), 0, 1), tone)

    def done(self):
        return ink(Image.fromarray(self.c.clip(0, 255).astype(np.uint8), "RGBA"))


def smoke_bomb():
    p = Paint(1).ball(32, 36, 19, 19, "#5d5a66")
    for a in (-9, 0, 9):
        p.ring(32, 36 + a, np.sqrt(361 - a * a), 5, 1.1, "#3a3742", 0, 180)
    return p.bar(32, 18, 37, 8, 2.2, 1.5, "#b99c6a").ball(38, 7, 3, 3, "#e8a13c").done()


def flash_bomb():
    p = Paint(2).ball(32, 36, 18, 18, "#d9d2bd").ring(32, 36, 18, 5.5, 2.4, "#b5312b", 0, 180)
    p.bar(26, 30, 38, 30, 1.6, 1.6, "#2b2530", True).bar(32, 24, 32, 38, 1.6, 1.6, "#2b2530", True)
    return p.bar(32, 19, 36, 9, 2.2, 1.5, "#c9b27a").ball(37, 8, 3.2, 3.2, "#fff2a8").done()


def ninja_wire():
    p = Paint(3).bar(32, 12, 32, 52, 9, 9, "#6d4a2c")
    for i in range(9):
        p.bar(20, 18 + i * 3.4, 44, 16.6 + i * 3.4, 1.35, 1.35, "#c3cad6" if i % 2 else "#8e97a6")
    p.bar(18, 12, 46, 12, 3.4, 3.4, "#8a6036").bar(18, 52, 46, 52, 3.4, 3.4, "#8a6036")
    return p.bar(44, 44, 58, 57, .9, .9, "#c3cad6").done()


def weapon_scroll():
    p = Paint(4).bar(12, 46, 46, 12, 9.5, 9.5, "#7b2a2a").bar(17, 41, 41, 17, 9.8, 9.8, "#d8c79c")
    p.bar(27, 31, 31, 27, 10.4, 10.4, "#2b2730").bar(7, 51, 13, 45, 4, 4, "#3a2c22").bar(45, 13, 51, 7, 4, 4, "#3a2c22")
    return p.bar(26, 41, 34, 49, 1.6, 1.2, "#b5312b").ball(29, 29, 3.6, 3.6, "#d9a441").done()


def vial(tone, seed):
    def make():
        p = Paint(seed).ball(32, 40, 15, 16, tone).bar(32, 26, 32, 12, 5, 5, "#b9c6c8").bar(26, 13, 38, 13, 2.4, 2.4, "#dfe8e6").bar(32, 12, 32, 5, 4.2, 4.6, "#8a6036")
        p.ring(32, 28, 7, 2.5, 1.5, "#d8c79c", 0, 180)
        return p.ball(26, 35, 3, 4.4, "#ffffff").done()
    return make


def whetstone():
    p = Paint(8).bar(8, 44, 50, 20, 9, 9, "#77736c").bar(12, 38.5, 48, 18, 4.6, 4.6, "#a8a297", True)
    return p.bar(20, 34, 42, 21.5, .7, .7, "#d9d4c8", True).bar(47, 26, 54, 22, 9.6, 9.6, "#5a4630").done()


def ingot(tone, top, seed, veins=None):
    def make():
        p = Paint(seed)
        p.put((np.abs(p.x - 32) < 26 - (p.y - 28) * -.25) & (p.y > 30) & (p.y < 47), .72 + 0 * p.x, tone)
        p.put((np.abs(p.x - 32) < 14 + (p.y - 18) * .95) & (p.y > 18) & (p.y <= 30.5), 1.02 - (p.x - 32) * .006, top)
        if veins:
            for k in range(4):
                x = 14 + k * 10
                p.bar(x, 45 - k % 2 * 4, x + 7, 33 + k % 3 * 2, .9, .5, veins, True)
        return p.done()
    return make


def raw_chakra_metal():
    p = Paint(12).ball(26, 38, 15, 13, "#5d6b86").ball(41, 32, 13, 14, "#6d7f9e").ball(33, 25, 9, 9, "#7f93b5")
    for a in ((20, 40, 30, 32), (30, 32, 36, 38), (40, 24, 44, 36), (44, 36, 38, 43)):
        p.bar(*a, 1.1, .7, "#8fe6ff", True)
    return p.done()


def bell_trap():
    p = Paint(13).ball(32, 36, 14, 14, "#d8a63e").bar(20, 38, 44, 38, 1.6, 1.6, "#4a3413", True).ball(32, 45, 3, 3, "#4a3413")
    return p.ring(32, 20, 5, 5, 1.6, "#b5312b").bar(6, 14, 28, 19, .9, .9, "#c3cad6").bar(36, 19, 58, 14, .9, .9, "#c3cad6").done()


def spike_trap():
    p = Paint(14)
    for x, h in ((14, 30), (24, 38), (34, 42), (44, 36), (53, 27)):
        p.bar(x, 54, x + (x - 33) * .18, 54 - h, 3.2, .3, "#a9b1bf")
    return p.bar(5, 54, 59, 54, 3.4, 3.4, "#6d4a2c").done()


def smith_hammer():
    p = Paint(15).bar(12, 54, 42, 22, 3.2, 3.4, "#7a4d2b").bar(12, 54, 22, 43.5, 3.8, 3.8, "#2f2a33")
    return p.bar(30, 9, 55, 34, 8.4, 8.4, "#5a606d").bar(30, 9, 34, 13, 9.2, 9.2, "#8f97a6").bar(51, 30, 55, 34, 9.2, 9.2, "#8f97a6").done()


SMALL = {
    "smoke_bomb": smoke_bomb, "flash_bomb": flash_bomb, "ninja_wire": ninja_wire, "weapon_scroll": weapon_scroll, "coating_numbing": vial("#6f8fd6", 5),
    "coating_weakening": vial("#7fae4a", 6), "coating_fire": vial("#d9772c", 7), "whetstone": whetstone, "chakra_metal_ingot": ingot("#4f6488", "#8fa9d2", 9, "#a9efff"),
    "raw_chakra_metal": raw_chakra_metal, "bell_trap": bell_trap, "spike_trap": spike_trap, "smith_hammer": smith_hammer,
}

if __name__ == "__main__":
    word = sys.argv[1] if len(sys.argv) > 1 else ""
    for n, t in SOLID.items():
        if word in n:
            photo(n, t).save(os.path.join(OUT, n + ".png"))
    for n, f in SMALL.items():
        if word in n:
            f().save(os.path.join(OUT, n + ".png"))
