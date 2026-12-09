#!/usr/bin/env python3
"""Item icons for the living-world wave (16x16, our own pixel art, ink outline, light from the top left).

Writes, in src/main/resources/assets/noirm/textures/item/ and models/item/:
    clan_relic.png   an old jade-and-bronze clan pendant on a frayed red cord, a worn crest in the middle
and a flat item model JSON. The item is registered in Java (living/LivingItems).

Run from the repo root:  python3 tools/icons/gen_living_icons.py
"""
import json
import math
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from gen_master_icons import ASSETS, canvas, outline, put, RED, RED_DK, BR_HI, BR, BR_SH  # noqa: E402

JADE_HI, JADE, JADE_SH, JADE_DK = (170, 226, 190), (86, 168, 120), (46, 112, 78), (26, 70, 48)


def clan_relic():
    img = canvas()
    p = img.load()
    # the cord, a loop over the top
    for x, y in ((5, 1), (6, 1), (7, 1), (8, 1), (9, 1), (10, 1), (4, 2), (11, 2), (4, 3), (11, 3), (5, 4), (10, 4)):
        put(p, x, y, RED if (x + y) % 3 else RED_DK)
    # the round pendant: a bronze rim around jade
    cx, cy, r = 7.5, 9.5, 5.2
    for y in range(4, 16):
        for x in range(16):
            d = math.hypot(x - cx, y - cy)
            if d <= r:
                if d > r - 1.2:
                    c = BR_HI if x + y < 15 else BR if x + y < 19 else BR_SH
                else:
                    lit = (x - cx) + (y - cy) < -2
                    c = JADE_HI if lit else JADE if (x - cx) + (y - cy) < 2 else JADE_SH
                put(p, x, y, c)
    # the worn crest: a simple three-tomoe-free mark (our own): a ring and a bar
    for x, y in ((6, 8), (7, 8), (8, 8), (9, 8), (6, 11), (7, 11), (8, 11), (9, 11), (5, 9), (5, 10), (10, 9), (10, 10), (7, 9), (8, 10)):
        put(p, x, y, JADE_DK)
    put(p, 5, 7, (255, 255, 255))  # a glint
    return outline(img)


ICONS = {"clan_relic": clan_relic}


def main():
    for name, draw in ICONS.items():
        draw().save(os.path.join(ASSETS, "textures/item", name + ".png"))
        with open(os.path.join(ASSETS, "models/item", name + ".json"), "w") as f:
            f.write(json.dumps({"parent": "minecraft:item/generated", "textures": {"layer0": "noirm:item/" + name}}) + "\n")
    print("living icons: wrote", len(ICONS))


if __name__ == "__main__":
    main()
