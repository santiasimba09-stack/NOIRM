#!/usr/bin/env python3
"""The colour seal's icon (dojutsu/ColourSealItem): a paper tag, and on its own layer the seal's ink, white, tinted in game.

    python3 tools/eyegen/gen_colour_seal.py

Writes textures/item/colour_seal.png, colour_seal_ink.png and models/item/colour_seal.json. Pillow only.
"""
import json
import os

from PIL import Image

ASSETS = os.path.join(os.path.dirname(__file__), "..", "..", "src", "main", "resources", "assets", "noirm")
INK, PAPER, PAPER_DK = (22, 18, 20, 255), (232, 222, 196, 255), (186, 170, 136, 255)
# the tag, and the seal on it: a flame in a ring (# full ink, + lighter, - faint)
SEAL = ["  ####  ",
        " #----# ",
        "#--+---#",
        "#--#+--#",
        "#-+##--#",
        "#-####-#",
        " #-##-# ",
        "  ####  "]
STROKES = [(5, 11, 10), (6, 13, 9)]
LEVEL = {"#": 255, "+": 215, "-": 150}


def main():
    tag = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    ink = Image.new("RGBA", (16, 16), (0, 0, 0, 0))
    for y in range(0, 16):
        for x in range(2, 14):
            edge = y in (0, 15) or x in (2, 13)
            tag.putpixel((x, y), INK if edge else PAPER_DK if x == 12 or y == 14 else PAPER)
    for corner in ((2, 0), (13, 0), (2, 15), (13, 15)):
        tag.putpixel(corner, (0, 0, 0, 0))
    for y, row in enumerate(SEAL):
        for x, c in enumerate(row):
            if c != " ":
                v = LEVEL[c]
                ink.putpixel((4 + x, 2 + y), (v, v, v, 255))
    for x0, y, x1 in STROKES:
        for x in range(x0, x1 + 1):
            ink.putpixel((x, y), (190, 190, 190, 255))
    tag.save(os.path.join(ASSETS, "textures/item/colour_seal.png"))
    ink.save(os.path.join(ASSETS, "textures/item/colour_seal_ink.png"))
    with open(os.path.join(ASSETS, "models/item/colour_seal.json"), "w", encoding="utf-8") as f:
        json.dump({"parent": "minecraft:item/generated",
                   "textures": {"layer0": "noirm:item/colour_seal", "layer1": "noirm:item/colour_seal_ink"}}, f, indent=2)
        f.write("\n")


if __name__ == "__main__":
    main()
