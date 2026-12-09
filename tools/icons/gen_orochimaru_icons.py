#!/usr/bin/env python3
"""Orochimaru-wave textures (docs/WAVE_OROCHIMARU.md), our own art, seeded (reruns give the same bytes).

Writes:
    src/main/resources/assets/noirm/textures/block/shed_snake_skin.png   (16x16: a pale papery shed skin, scale ridges)
    src/main/resources/assets/noirm/textures/item/sealed_scroll.png      (16x16: a scroll bound with a violet seal tag)
and the block/item model JSON, blockstate and loot table for the shed skin carpet and the scroll's item model.
Run from the repo root:  python3 tools/icons/gen_orochimaru_icons.py
"""
import json
import os
import random

from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
A = os.path.join(ROOT, "src/main/resources/assets/noirm")
D = os.path.join(ROOT, "src/main/resources/data/noirm")


def hx(s, a=255):
    s = s.lstrip("#")
    return (int(s[0:2], 16), int(s[2:4], 16), int(s[4:6], 16), a)


def shed_skin():
    rnd = random.Random(7)
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    base, light, ridge = hx("#d9cfb8", 200), hx("#efe7d4", 220), hx("#a89c82", 230)
    for y in range(16):
        for x in range(16):
            # a loose curling ribbon of skin across the tile
            band = abs((x + y * 0.6) % 9 - 4.5)
            if band < 3.2 or rnd.random() < 0.06:
                c = base
                if (x + 2 * y) % 4 == 0:
                    c = ridge          # the scale ridges
                elif rnd.random() < 0.18:
                    c = light
                im.putpixel((x, y), c)
    return im


def sealed_scroll():
    im = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    paper, shade, ink = hx("#e9dcb8"), hx("#c2b088"), hx("#1a1418")
    rod, tag, tag_dark = hx("#5a3a24"), hx("#7a3aa0"), hx("#4a1e66")
    for i in range(10):                      # the rolled scroll, on a diagonal
        x, y = 3 + i, 12 - i
        for dx, dy in ((0, 0), (1, 0), (0, -1), (1, -1), (-1, 0), (0, 1)):
            px, py = x + dx, y + dy
            if 0 <= px < 16 and 0 <= py < 16:
                im.putpixel((px, py), paper if dy <= 0 else shade)
    for (x, y) in ((2, 13), (3, 14), (12, 3), (13, 2)):
        im.putpixel((x, y), rod)
    for (x, y) in ((7, 8), (8, 7), (7, 7), (8, 8), (6, 8), (8, 6)):
        im.putpixel((x, y), tag)
    for (x, y) in ((7, 9), (9, 7), (6, 9), (9, 6)):
        im.putpixel((x, y), tag_dark)
    im.putpixel((7, 8), ink)
    # an outline
    out = im.copy()
    for y in range(16):
        for x in range(16):
            if im.getpixel((x, y))[3] == 0 and any(0 <= x + dx < 16 and 0 <= y + dy < 16 and im.getpixel((x + dx, y + dy))[3] > 0
                                                   for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1))):
                out.putpixel((x, y), ink)
    return out


def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        f.write(json.dumps(data, indent=2) + "\n")


def main():
    os.makedirs(os.path.join(A, "textures/block"), exist_ok=True)
    shed_skin().save(os.path.join(A, "textures/block/shed_snake_skin.png"))
    sealed_scroll().save(os.path.join(A, "textures/item/sealed_scroll.png"))
    write(os.path.join(A, "blockstates/shed_snake_skin.json"), {"variants": {"": {"model": "noirm:block/shed_snake_skin"}}})
    write(os.path.join(A, "models/block/shed_snake_skin.json"), {"parent": "minecraft:block/carpet", "textures": {"wool": "noirm:block/shed_snake_skin"},
                                                               "render_type": "minecraft:cutout"})
    write(os.path.join(A, "models/item/shed_snake_skin.json"), {"parent": "noirm:block/shed_snake_skin"})
    write(os.path.join(A, "models/item/sealed_scroll.json"), {"parent": "minecraft:item/generated", "textures": {"layer0": "noirm:item/sealed_scroll"}})
    write(os.path.join(D, "loot_tables/blocks/shed_snake_skin.json"), {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [
        {"type": "minecraft:item", "name": "noirm:shed_snake_skin"}], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    print("orochimaru icons: shed skin block and sealed scroll")


if __name__ == "__main__":
    main()
