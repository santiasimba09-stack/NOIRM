#!/usr/bin/env python3
"""Item icons of the character wave: the ninja card and the hair scissors (32 x 32, drawn small, no blur).

    python3 tools/icons/gen_creator_icons.py     writes assets/noirm/textures/item/{ninja_card,hair_scissors}.png
"""
import math
import os

from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
OUT = os.path.join(ROOT, "src/main/resources/assets/noirm/textures/item")
K = 8  # drawn this much larger, then each pixel takes the commonest colour


def picture(paint):
    """`paint(x, y)` gives a colour or None for a point in pixels; an ink line goes round the whole."""
    im = Image.new("RGBA", (32, 32), (0, 0, 0, 0))
    solid = set()
    for y in range(32):
        for x in range(32):
            seen = {}
            for j in range(K):
                for i in range(K):
                    c = paint(x + (i + .5) / K, y + (j + .5) / K)
                    seen[c] = seen.get(c, 0) + 1
            best = max(seen, key=seen.get)
            if best is not None:
                im.putpixel((x, y), best + (255,))
                solid.add((x, y))
    for y in range(32):
        for x in range(32):
            if (x, y) not in solid and any((x + a, y + b) in solid for a, b in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                im.putpixel((x, y), (28, 16, 18, 255))
    return im


def card():
    a = math.radians(-14)
    ca, sa = math.cos(a), math.sin(a)

    def paint(x, y):
        u, v = (x - 16) * ca + (y - 16) * sa, -(x - 16) * sa + (y - 16) * ca
        if abs(u) > 9 or abs(v) > 12.6 or abs(u) > 8 and abs(v) > 11.6:
            return None
        if abs(u) > 7.6 or abs(v) > 11.2:
            return (201, 176, 132) if u + v < 6 else (168, 140, 98)
        if v < 3.2:  # the picture: clan red behind a head
            hx, hy = u, v + 3.4
            if v > -0.2 and abs(u) < 5.4 - (3.2 - v) * .55:
                return (44, 46, 66)
            if abs(hx) < 3.1 and -2.4 < hy < 3.4:
                if hy < -.5 or hx < -2.2 and hy < 1.2:
                    return (36, 30, 40)
                if .2 < hy < 1.6 and (abs(hx + 1.3) < .75 or abs(hx - 1.6) < .75):
                    return (28, 16, 18)
                return (236, 190, 150)
            if hy > -4.6 and abs(hx) < 4.2 and hy < -1 + abs(math.sin(hx * 2.1)) * 1.1:
                return (36, 30, 40)
            return (178, 44, 36) if (math.degrees(math.atan2(v + 3, u)) // 24) % 2 else (143, 31, 28)
        if v < 5.4:
            return (178, 44, 36) if abs(u) < 6.2 else (232, 214, 178)
        if 6.4 < v < 7.4 and u < 4.6 or 8.6 < v < 9.6 and u < 1.5:
            return (122, 92, 66)
        if u > 3 and v > 8:
            return (196, 144, 52)
        return (232, 214, 178)

    return picture(paint)


def scissors():
    """Japanese snips: one bent strip of black iron, two bright edges."""
    a = math.radians(45)
    ca, sa = math.cos(a), math.sin(a)

    def paint(x, y):
        u, v = (x - 16) * ca + (y - 16) * sa, -(x - 16) * sa + (y - 16) * ca  # v along the blades, the points at -v
        d = math.hypot(u, v - 12.2)
        if 2.2 < d < 5.2 and v > 11.4:  # the bow of the spring
            return (92, 90, 104) if u < 0 else (62, 60, 74)
        if 1 < v <= 11.6:  # the grips, wound in red cord
            side = abs(u) - (3.7 - (11.6 - v) * .07)
            if abs(side) < 1.5:
                if 3.4 < v < 9.6:
                    return (176, 44, 38) if (v * .8 + abs(u) * .5) % 2 < 1.2 else (120, 26, 28)
                return (74, 72, 86)
        if -15.4 < v <= 1:  # the blades
            wide = 3.4 * (1 - ((-v) / 15.6) ** 1.8) if v < 0 else 3.4
            if .25 < abs(u) < max(.9, wide + .9):
                if abs(u) < 1.35:
                    return (236, 238, 244)
                return (150, 154, 168) if u < 0 else (112, 116, 132)
        return None

    return picture(paint)


if __name__ == "__main__":
    for name, im in (("ninja_card", card()), ("hair_scissors", scissors())):
        im.save(os.path.join(OUT, name + ".png"))
        print("wrote", name)
