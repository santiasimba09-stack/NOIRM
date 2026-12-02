#!/usr/bin/env python3
"""Item icons for the masters' plain items (16x16, our own pixel art, ink outline, light from the top left).

Writes, in src/main/resources/assets/noirm/textures/item/ and models/item/:
    joke_novel.png     a small orange paperback with a red stripe across the cover
    training_bell.png  a small brass bell on a red string
    master_letter.png  a folded paper letter closed with a red wax seal
and a flat item model JSON for each (models/item/<id>.json). The items are registered in Java elsewhere.

Run from the repo root:  python3 tools/icons/gen_master_icons.py
"""
import json
import os

from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
ASSETS = os.path.join(ROOT, "src/main/resources/assets/noirm")

INK = (22, 17, 20)
O_HI, O_BASE, O_SH = (244, 156, 66), (220, 112, 34), (160, 70, 24)
PAGE, PAGE_SH = (236, 226, 200), (184, 170, 140)
RED, RED_DK, RED_HI = (178, 34, 30), (112, 18, 18), (222, 76, 60)
CREAM = (250, 240, 214)
BR_HI, BR, BR_SH, BR_DK = (255, 226, 130), (216, 164, 56), (160, 112, 34), (104, 70, 20)
PAPER_HI, PAPER, PAPER_SH = (248, 240, 220), (226, 212, 180), (178, 162, 128)


def canvas():
    return Image.new("RGBA", (16, 16), (0, 0, 0, 0))


def outline(img):
    src = img.copy().load()
    p = img.load()
    for y in range(16):
        for x in range(16):
            if src[x, y][3]:
                continue
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                nx, ny = x + dx, y + dy
                if 0 <= nx < 16 and 0 <= ny < 16 and src[nx, ny][3]:
                    p[x, y] = INK + (255,)
                    break
    return img


def put(p, x, y, c):
    p[x, y] = tuple(c) + (255,)


def joke_novel():
    img = canvas()
    p = img.load()
    for y in range(2, 14):                        # the cover
        for x in range(3, 12):
            put(p, x, y, O_BASE)
    for x in range(3, 12):
        put(p, x, 2, O_HI)
    for y in range(2, 14):
        put(p, 3, y, O_HI)
        put(p, 11, y, O_SH)
    for x in range(3, 12):
        put(p, x, 13, O_SH)
    for y in range(3, 13):                        # page edges at the right
        put(p, 12, y, PAGE if y % 2 else PAGE_SH)
    for y in range(2, 14):                        # the spine
        put(p, 4, y, O_SH)
    for x in range(5, 11):                        # the red stripe across the cover
        put(p, x, 5, RED_HI)
        put(p, x, 6, RED)
        put(p, x, 7, RED_DK)
    for x in range(5, 10):                        # a plain title line and an author line
        put(p, x, 10, CREAM if x % 3 else O_HI)
    for x in range(5, 8):
        put(p, x, 11, CREAM)
    return outline(img)


def training_bell():
    img = canvas()
    p = img.load()
    for y in (1, 2):                              # the red string looping over the top
        put(p, 7, y, RED)
        put(p, 8, y, RED_DK)
    put(p, 6, 2, RED)
    put(p, 9, 2, RED)
    put(p, 6, 3, RED_DK)
    put(p, 9, 3, RED_DK)
    # the bell body: a dome flaring at the lip
    rows = {4: (6, 9), 5: (5, 10), 6: (5, 10), 7: (4, 11), 8: (4, 11), 9: (3, 12), 10: (3, 12), 11: (2, 13)}
    for y, (a, b) in rows.items():
        for x in range(a, b + 1):
            c = BR
            if x <= a + 1:
                c = BR_HI
            elif x >= b - 1:
                c = BR_SH
            put(p, x, y, c)
    for x in range(2, 14):                        # the rim
        put(p, x, 12, BR_SH if x > 6 else BR)
    put(p, 7, 13, BR_DK)                          # the clapper
    put(p, 8, 13, BR_DK)
    put(p, 7, 14, BR_SH)
    put(p, 8, 14, BR_DK)
    return outline(img)


def master_letter():
    img = canvas()
    p = img.load()
    for y in range(3, 13):                        # the folded sheet
        for x in range(2, 14):
            put(p, x, y, PAPER)
    for x in range(2, 14):
        put(p, x, 3, PAPER_HI)
        put(p, x, 12, PAPER_SH)
    for y in range(3, 13):
        put(p, 2, y, PAPER_HI)
        put(p, 13, y, PAPER_SH)
    for i in range(0, 6):                         # the flap: two diagonal folds meeting in the middle
        put(p, 3 + i, 4 + i, PAPER_SH)
        put(p, 12 - i, 4 + i, PAPER_SH)
    for dx, dy, c in ((0, 0, RED), (1, 0, RED), (0, 1, RED_DK), (1, 1, RED_DK), (-1, 0, RED_DK), (2, 0, RED_DK),
                      (-1, 1, RED_DK), (2, 1, RED_DK), (0, -1, RED), (1, -1, RED), (0, 2, RED_DK), (1, 2, RED_DK)):
        put(p, 7 + dx, 7 + dy, c)                 # the red seal
    put(p, 7, 6, RED_HI)
    put(p, 8, 6, RED_HI)
    return outline(img)


ICONS = {"joke_novel": joke_novel, "training_bell": training_bell, "master_letter": master_letter}


def main():
    for name, draw in ICONS.items():
        draw().save(os.path.join(ASSETS, "textures/item", name + ".png"))
        with open(os.path.join(ASSETS, "models/item", name + ".json"), "w") as f:
            f.write(json.dumps({"parent": "minecraft:item/generated", "textures": {"layer0": "noirm:item/" + name}}) + "\n")
    print("master icons: wrote", len(ICONS))


if __name__ == "__main__":
    main()
