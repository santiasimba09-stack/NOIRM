#!/usr/bin/env python3
"""Item icons for the Jiraiya wave (16x16, our own pixel art, ink outline, light from the top left).

Writes, in src/main/resources/assets/noirm/textures/item/ and models/item/:
    summoning_contract.png   a big rolled scroll: cream paper, red caps, a dark tie
    toad_oil.png             a small round amber bottle with a cork
    water_balloon.png        a blue balloon with a knot and a highlight
    rubber_ball.png          a red rubber ball with a pale band
    paper_balloon.png        a white paper balloon with fold lines
    research_notebook.png    a green notebook with a red bookmark
    coded_letter.png         a sealed envelope with a little green toad stamp
    transformation_charm.png a green, warty toad-skin charm on a cord
    dedication_page.png      a page with gold corners and a signature
and a flat item model JSON for each. The items are registered in Java (jiraiya/JiraiyaItems, summon/SummonRegistry).

Run from the repo root:  python3 tools/icons/gen_jiraiya_icons.py
"""
import json
import math
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from gen_master_icons import ASSETS, canvas, outline, put, PAGE, PAGE_SH, RED, RED_DK, RED_HI, CREAM  # noqa: E402

AMBER_HI, AMBER, AMBER_SH = (250, 200, 90), (214, 142, 40), (150, 88, 22)
CORK = (150, 108, 66)
BLUE_HI, BLUE, BLUE_SH = (150, 206, 250), (64, 140, 220), (34, 82, 160)
GREEN_HI, GREEN, GREEN_SH = (140, 196, 96), (78, 140, 56), (44, 88, 34)
TOAD_HI, TOAD, TOAD_SH = (196, 168, 90), (150, 120, 58), (96, 74, 34)
GOLD = (232, 190, 70)
DARK = (60, 46, 40)


def ball(p, cx, cy, r, hi, base, sh):
    for y in range(16):
        for x in range(16):
            d = math.hypot(x + 0.5 - cx, y + 0.5 - cy)
            if d <= r:
                light = (x - cx) * -0.7 + (y - cy) * -0.7
                c = hi if light > r * 0.45 else sh if light < -r * 0.35 else base
                put(p, x, y, c)


def summoning_contract():
    img = canvas()
    p = img.load()
    for i in range(10):                      # the roll, diagonal, from bottom-left to top-right
        x, y = 3 + i, 12 - i
        for d in (-2, -1, 0, 1, 2):
            c = PAGE if d < 1 else PAGE_SH
            if d == -2:
                c = CREAM
            put(p, x + (1 if d > 0 else 0), y + d, c)
    for (x, y) in ((2, 12), (3, 13), (2, 13), (3, 12), (12, 3), (13, 2), (12, 2), (13, 3)):
        put(p, x, y, RED)
    put(p, 2, 11, RED_HI)
    put(p, 12, 1, RED_HI)
    for (x, y) in ((7, 9), (8, 8), (7, 8), (8, 9)):  # the tie
        put(p, x, y, DARK)
    put(p, 9, 10, RED_DK)
    return outline(img)


def toad_oil():
    img = canvas()
    p = img.load()
    ball(p, 8, 10, 4.6, AMBER_HI, AMBER, AMBER_SH)
    for y in range(3, 6):
        for x in range(7, 10):
            put(p, x, y, AMBER if y > 3 else AMBER_SH)
    for x in range(7, 10):
        put(p, x, 2, CORK)
    put(p, 6, 9, (255, 236, 170))
    return outline(img)


def water_balloon():
    img = canvas()
    p = img.load()
    ball(p, 8, 7.5, 5.2, BLUE_HI, BLUE, BLUE_SH)
    put(p, 8, 13, BLUE_SH)
    put(p, 7, 14, BLUE_SH)
    put(p, 9, 14, BLUE_SH)
    put(p, 6, 5, (230, 245, 255))
    return outline(img)


def rubber_ball():
    img = canvas()
    p = img.load()
    ball(p, 8, 8, 5.5, RED_HI, RED, RED_DK)
    for x in range(3, 14):
        y = 8 + round(math.sin((x - 3) / 10 * math.pi) * -1)
        if p[x, y][3]:
            put(p, x, y, (240, 220, 200))
    return outline(img)


def paper_balloon():
    img = canvas()
    p = img.load()
    ball(p, 8, 8, 5.4, (255, 255, 250), (236, 232, 220), (196, 190, 176))
    for y in range(3, 14):
        for x in (6, 10):
            if p[x, y][3]:
                put(p, x, y, (200, 194, 180))
    put(p, 8, 2, RED)
    return outline(img)


def research_notebook():
    img = canvas()
    p = img.load()
    for y in range(2, 14):
        for x in range(4, 12):
            put(p, x, y, GREEN_HI if x == 4 else GREEN if x < 10 else GREEN_SH)
    for y in range(3, 13):
        put(p, 12, y, PAGE)
    for y in range(10, 15):
        put(p, 9, y, RED)
    put(p, 6, 5, GOLD)
    put(p, 7, 5, GOLD)
    return outline(img)


def coded_letter():
    img = canvas()
    p = img.load()
    for y in range(4, 12):
        for x in range(2, 14):
            put(p, x, y, CREAM if y < 6 else PAGE)
    for i in range(6):                       # the flap's lines
        put(p, 2 + i, 4 + i // 2 + i % 2, PAGE_SH)
        put(p, 13 - i, 4 + i // 2 + i % 2, PAGE_SH)
    for (x, y) in ((10, 8), (11, 8), (10, 9), (11, 9)):  # the toad stamp
        put(p, x, y, GREEN)
    put(p, 10, 8, GREEN_HI)
    put(p, 7, 7, RED)
    return outline(img)


def transformation_charm():
    img = canvas()
    p = img.load()
    for x in range(4, 12):                   # the cord
        put(p, x, 2 + abs(x - 8) // 2, DARK)
    ball(p, 8, 9.5, 4.6, TOAD_HI, TOAD, TOAD_SH)
    for (x, y) in ((6, 8), (9, 10), (7, 11), (10, 8)):  # warts
        put(p, x, y, TOAD_HI)
    put(p, 7, 9, (40, 30, 20))                # eyes
    put(p, 9, 9, (40, 30, 20))
    return outline(img)


def dedication_page():
    img = canvas()
    p = img.load()
    for y in range(2, 14):
        for x in range(3, 13):
            put(p, x, y, PAGE if x < 11 else PAGE_SH)
    for (x, y) in ((3, 2), (12, 2), (3, 13), (12, 13), (4, 2), (3, 3)):
        put(p, x, y, GOLD)
    for x in range(5, 10):
        put(p, x, 5, DARK)
    for x in range(5, 11):
        put(p, x, 7, (120, 110, 100))
    for x in range(6, 11):                    # the signature
        put(p, x, 11 - (x % 2), RED_DK)
    return outline(img)


ICONS = {"summoning_contract": summoning_contract, "toad_oil": toad_oil, "water_balloon": water_balloon,
         "rubber_ball": rubber_ball, "paper_balloon": paper_balloon, "research_notebook": research_notebook,
         "coded_letter": coded_letter, "transformation_charm": transformation_charm, "dedication_page": dedication_page}


def main():
    for name, draw in ICONS.items():
        draw().save(os.path.join(ASSETS, "textures/item", name + ".png"))
        with open(os.path.join(ASSETS, "models/item", name + ".json"), "w") as f:
            f.write(json.dumps({"parent": "minecraft:item/generated", "textures": {"layer0": "noirm:item/" + name}}) + "\n")
    print("jiraiya icons: wrote %d icons" % len(ICONS))


if __name__ == "__main__":
    main()
