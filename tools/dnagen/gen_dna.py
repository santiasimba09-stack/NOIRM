#!/usr/bin/env python3
"""The DNA wave's icons and blocks (docs/WAVE_DNA.md), our own pixel art in the ink style (docs/ART_STYLE.md).

Writes under src/main/resources/assets/noirm/:
    textures/item/dna_sample.png       a stoppered vial of dark blood with a pale helix
    textures/item/sample_kit.png       a leather case with a syringe
    textures/item/sample_jar.png       a squat glass jar with a wax seal
    textures/item/hashirama_cells.png  a vial of glowing green cells with a sprouting leaf
    textures/item/limiter_seal.png     a paper tag with a blue sealing formula
    textures/block/gene_lab_side.png, gene_lab_top.png, gene_lab_front.png   the gene lab (steel, glass vats)
    textures/mob_effect/dna_rejection.png    a broken helix (18x18)
    models/item/*.json, models/block/gene_lab.json, blockstates/gene_lab.json

Run from the repository root:  python3 tools/dnagen/gen_dna.py
"""
import json
import math
import os

from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
ASSETS = os.path.join(ROOT, "src/main/resources/assets/noirm")

INK = (22, 18, 20, 255)
GLASS = (196, 222, 230, 150)
GLASS_HI = (240, 250, 255, 210)
BLOOD = (128, 22, 30, 255)
BLOOD_DK = (78, 12, 18, 255)
HELIX = (238, 214, 200, 255)
CORK = (150, 102, 58, 255)
CORK_DK = (96, 62, 32, 255)
LEATHER = (110, 70, 40, 255)
LEATHER_DK = (70, 42, 24, 255)
STEEL = (150, 156, 164, 255)
STEEL_DK = (96, 100, 110, 255)
STEEL_HI = (200, 206, 214, 255)
WAX = (196, 150, 40, 255)
WAX_DK = (130, 92, 20, 255)
GREEN = (98, 190, 84, 255)
GREEN_HI = (178, 240, 140, 255)
GREEN_DK = (40, 100, 44, 255)
PAPER = (232, 222, 196, 255)
PAPER_DK = (186, 170, 136, 255)
SEAL_INK = (40, 70, 170, 255)


def canvas(w=16, h=16):
    return Image.new("RGBA", (w, h), (0, 0, 0, 0))


def rect(img, x0, y0, x1, y1, c):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            img.putpixel((x, y), c)


def outline(img):
    """Ink outline around every opaque shape (the house style)."""
    w, h = img.size
    src = img.copy()
    for y in range(h):
        for x in range(w):
            if src.getpixel((x, y))[3] > 0:
                continue
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                nx, ny = x + dx, y + dy
                if 0 <= nx < w and 0 <= ny < h and src.getpixel((nx, ny))[3] > 0:
                    img.putpixel((x, y), INK)
                    break
    return img


def vial(fill, fill_dk, top):
    img = canvas()
    rect(img, 6, 3, 9, 12, GLASS)          # the tube
    rect(img, 6, 13, 9, 13, GLASS)
    rect(img, 7, 14, 8, 14, GLASS)
    rect(img, 6, 6, 9, 13, fill)           # the content
    rect(img, 7, 14, 8, 14, fill_dk)
    rect(img, 9, 6, 9, 13, fill_dk)
    rect(img, 6, 3, 6, 11, GLASS_HI)       # a glint
    rect(img, 5, 1, 10, 2, top[0])         # the stopper
    rect(img, 5, 2, 10, 2, top[1])
    return img


def dna_sample():
    img = vial(BLOOD, BLOOD_DK, (CORK, CORK_DK))
    for i, y in enumerate(range(7, 13)):   # a pale helix in the blood
        x = 7 + (1 if (i // 2) % 2 else 0)
        img.putpixel((x, y), HELIX)
    return outline(img)


def hashirama_cells():
    img = vial(GREEN, GREEN_DK, (CORK, CORK_DK))
    for (x, y) in ((7, 8), (8, 10), (7, 12), (8, 7)):
        img.putpixel((x, y), GREEN_HI)
    # a leaf sprouting from the stopper
    for (x, y) in ((11, 1), (12, 0), (12, 1), (13, 0), (11, 2)):
        img.putpixel((x, y), GREEN)
    img.putpixel((12, 2), GREEN_DK)
    return outline(img)


def sample_kit():
    img = canvas()
    rect(img, 2, 6, 13, 13, LEATHER)
    rect(img, 2, 12, 13, 13, LEATHER_DK)
    rect(img, 6, 5, 9, 5, LEATHER_DK)      # the handle
    rect(img, 7, 9, 8, 10, WAX)            # the clasp
    # a syringe lying on top
    for i in range(9):
        img.putpixel((3 + i, 4 - i // 4), GLASS_HI if i < 6 else STEEL)
    img.putpixel((12, 2), STEEL_HI)
    img.putpixel((4, 4), BLOOD)
    img.putpixel((5, 4), BLOOD)
    return outline(img)


def sample_jar():
    img = canvas()
    rect(img, 4, 6, 11, 14, GLASS)
    rect(img, 5, 5, 10, 5, GLASS)
    rect(img, 4, 6, 4, 13, GLASS_HI)
    rect(img, 4, 2, 11, 4, WAX)            # the wax seal
    rect(img, 4, 4, 11, 4, WAX_DK)
    img.putpixel((7, 3), WAX_DK)
    img.putpixel((8, 3), WAX_DK)
    return outline(img)


def limiter_seal():
    img = canvas()
    rect(img, 5, 1, 10, 14, PAPER)
    rect(img, 10, 1, 10, 14, PAPER_DK)
    # the formula: a ring with a cross and strokes
    cx, cy = 7.5, 6.0
    for a in range(0, 360, 20):
        x = int(round(cx + math.cos(math.radians(a)) * 2.0))
        y = int(round(cy + math.sin(math.radians(a)) * 2.0))
        img.putpixel((x, y), SEAL_INK)
    img.putpixel((7, 6), SEAL_INK)
    img.putpixel((8, 6), SEAL_INK)
    for y in (10, 12):
        rect(img, 6, y, 9, y, SEAL_INK)
    return outline(img)


def lab_side(front=False):
    img = Image.new("RGBA", (16, 16), STEEL)
    rect(img, 0, 0, 15, 0, STEEL_HI)
    rect(img, 0, 15, 15, 15, STEEL_DK)
    rect(img, 0, 0, 0, 15, STEEL_HI)
    rect(img, 15, 0, 15, 15, STEEL_DK)
    for x in (2, 13):                      # rivets
        for y in (2, 13):
            img.putpixel((x, y), STEEL_DK)
    if front:
        # two vats: one blood, one green
        for x0, fill, dk in ((3, BLOOD, BLOOD_DK), (9, GREEN, GREEN_DK)):
            rect(img, x0, 3, x0 + 3, 12, INK)
            rect(img, x0 + 1, 4, x0 + 2, 11, GLASS)
            rect(img, x0 + 1, 7, x0 + 2, 11, fill)
            rect(img, x0 + 2, 7, x0 + 2, 11, dk)
            img.putpixel((x0 + 1, 4), GLASS_HI)
    else:
        rect(img, 3, 6, 12, 9, STEEL_DK)   # a vent
        for x in range(4, 12, 2):
            rect(img, x, 7, x, 8, INK)
    return img


def lab_top():
    img = Image.new("RGBA", (16, 16), STEEL_DK)
    rect(img, 1, 1, 14, 14, STEEL)
    for cx, cy, fill in ((5, 5, BLOOD), (10, 5, GREEN), (5, 10, GREEN), (10, 10, BLOOD)):
        rect(img, cx - 1, cy - 1, cx + 1, cy + 1, INK)
        img.putpixel((cx, cy), fill)
    return img


def rejection_icon():
    img = canvas(18, 18)
    for i in range(14):
        y = 2 + i
        if 7 <= y <= 9:
            continue                        # the break
        x1 = int(round(9 + math.sin(i * 0.9) * 4))
        x2 = int(round(9 - math.sin(i * 0.9) * 4))
        img.putpixel((x1, y), (196, 60, 90, 255))
        img.putpixel((x2, y), (120, 40, 140, 255))
        if i % 3 == 0:
            for x in range(min(x1, x2) + 1, max(x1, x2)):
                img.putpixel((x, y), (230, 210, 220, 255))
    return outline(img)


def write_json(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(data, f, indent=2)
        f.write("\n")


def main():
    items = {"dna_sample": dna_sample, "sample_kit": sample_kit, "sample_jar": sample_jar,
             "hashirama_cells": hashirama_cells, "limiter_seal": limiter_seal}
    for name, fn in items.items():
        path = os.path.join(ASSETS, "textures/item", name + ".png")
        os.makedirs(os.path.dirname(path), exist_ok=True)
        fn().save(path)
        write_json(os.path.join(ASSETS, "models/item", name + ".json"),
                   {"parent": "minecraft:item/generated", "textures": {"layer0": "noirm:item/" + name}})
    lab_side().save(os.path.join(ASSETS, "textures/block/gene_lab_side.png"))
    lab_side(front=True).save(os.path.join(ASSETS, "textures/block/gene_lab_front.png"))
    lab_top().save(os.path.join(ASSETS, "textures/block/gene_lab_top.png"))
    write_json(os.path.join(ASSETS, "models/block/gene_lab.json"), {
        "parent": "minecraft:block/orientable_with_bottom",
        "textures": {"top": "noirm:block/gene_lab_top", "bottom": "noirm:block/gene_lab_side",
                     "side": "noirm:block/gene_lab_side", "front": "noirm:block/gene_lab_front"}})
    write_json(os.path.join(ASSETS, "blockstates/gene_lab.json"), {"variants": {"": {"model": "noirm:block/gene_lab"}}})
    write_json(os.path.join(ASSETS, "models/item/gene_lab.json"), {"parent": "noirm:block/gene_lab"})
    os.makedirs(os.path.join(ASSETS, "textures/mob_effect"), exist_ok=True)
    rejection_icon().save(os.path.join(ASSETS, "textures/mob_effect/dna_rejection.png"))
    print("wrote the DNA icons, the gene lab and the Rejection icon")


if __name__ == "__main__":
    main()
