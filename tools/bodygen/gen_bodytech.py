#!/usr/bin/env python3
"""Scientific ninja tools (docs/WAVE_GENETICS.md, G2 part 2): item icons and the tool bench, our own pixel art.

Writes (under src/main/resources/assets/noirm/):
    textures/item/scientific_parts.png   a gear, a coil of wire and a chakra conductor
    textures/item/prosthetic_module.png  a steel cartridge with a cyan contact
    textures/item/kote.png               the Kote: an armoured gauntlet with a scroll drum on the forearm
    textures/item/kote_scroll.png        a small sealed scroll with a metal cap
    textures/block/tool_bench_top.png, tool_bench_side.png, tool_bench_front.png
    models/item/*.json, models/block/tool_bench.json, blockstates/tool_bench.json

Run from the repository root:  python3 tools/bodygen/gen_bodytech.py
"""
import json
import os

from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
ASSETS = os.path.join(ROOT, "src/main/resources/assets/noirm")

INK = (22, 18, 20, 255)
STEEL = (150, 156, 164, 255)
STEEL_DK = (96, 100, 110, 255)
STEEL_HI = (206, 212, 220, 255)
GUN = (70, 74, 82, 255)
GUN_DK = (44, 46, 52, 255)
COPPER = (196, 112, 64, 255)
COPPER_DK = (130, 70, 38, 255)
CYAN = (95, 227, 255, 255)
CYAN_DK = (40, 150, 190, 255)
PAPER = (232, 222, 196, 255)
PAPER_DK = (186, 170, 136, 255)
SEAL = (170, 40, 46, 255)
WOOD = (134, 96, 60, 255)
WOOD_DK = (92, 62, 36, 255)
WOOD_HI = (170, 128, 84, 255)


def canvas(w=16, h=16):
    return Image.new("RGBA", (w, h), (0, 0, 0, 0))


def rect(img, x0, y0, x1, y1, c):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            img.putpixel((x, y), c)


def px(img, pts, c):
    for x, y in pts:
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


def scientific_parts():
    img = canvas()
    # a gear (upper left)
    rect(img, 2, 3, 7, 8, STEEL)
    px(img, [(4, 2), (5, 2), (1, 5), (1, 6), (8, 5), (8, 6), (4, 9), (5, 9)], STEEL)
    rect(img, 4, 5, 5, 6, INK)
    px(img, [(2, 3), (3, 3), (2, 4)], STEEL_HI)
    px(img, [(7, 8), (6, 8), (7, 7)], STEEL_DK)
    # a coil of copper wire (right)
    for i, y in enumerate(range(5, 13)):
        rect(img, 10, y, 13, y, COPPER if i % 2 == 0 else COPPER_DK)
    # a chakra conductor rod (bottom)
    rect(img, 2, 11, 8, 12, GUN)
    rect(img, 3, 11, 7, 11, CYAN)
    px(img, [(8, 11), (8, 12)], CYAN_DK)
    return outline(img)


def prosthetic_module():
    img = canvas()
    rect(img, 4, 3, 11, 12, STEEL)
    rect(img, 4, 3, 4, 12, STEEL_HI)
    rect(img, 11, 3, 11, 12, STEEL_DK)
    rect(img, 5, 5, 10, 6, GUN_DK)        # a grille
    rect(img, 6, 9, 9, 11, CYAN_DK)       # the contact
    rect(img, 7, 9, 8, 10, CYAN)
    rect(img, 6, 13, 9, 14, GUN)          # the plug
    return outline(img)


def kote():
    img = canvas()
    # the forearm guard (diagonal, lower left to upper right)
    for i in range(7):
        x, y = 3 + i, 12 - i
        rect(img, x, y - 1, x + 2, y + 1, GUN)
        img.putpixel((x, y - 1), STEEL)
    # the scroll drum on top of the forearm
    rect(img, 5, 5, 9, 8, STEEL_DK)
    rect(img, 6, 6, 8, 7, PAPER)
    px(img, [(6, 6)], PAPER_DK)
    px(img, [(7, 6)], SEAL)
    # the armoured fist (upper right)
    rect(img, 10, 2, 13, 5, STEEL)
    px(img, [(10, 2), (11, 2)], STEEL_HI)
    px(img, [(13, 5), (12, 5)], STEEL_DK)
    rect(img, 11, 3, 12, 3, GUN_DK)
    # the firing port, cyan
    px(img, [(14, 3)], CYAN)
    # the cuff
    rect(img, 2, 12, 4, 14, COPPER_DK)
    return outline(img)


def kote_scroll():
    img = canvas()
    rect(img, 4, 5, 11, 10, PAPER)
    rect(img, 4, 10, 11, 10, PAPER_DK)
    rect(img, 2, 4, 3, 11, STEEL)         # metal caps
    rect(img, 12, 4, 13, 11, STEEL)
    px(img, [(2, 4), (12, 4)], STEEL_HI)
    px(img, [(3, 11), (13, 11)], STEEL_DK)
    rect(img, 7, 5, 8, 10, SEAL)          # the seal band
    px(img, [(7, 7), (8, 8)], CYAN)
    return outline(img)


def bench_top():
    img = Image.new("RGBA", (16, 16), WOOD)
    for y in (3, 8, 13):
        rect(img, 0, y, 15, y, WOOD_DK)
    rect(img, 0, 0, 15, 0, WOOD_HI)
    rect(img, 2, 4, 6, 7, STEEL)          # a vice
    rect(img, 3, 5, 5, 6, GUN_DK)
    rect(img, 9, 9, 13, 12, STEEL_DK)     # a parts tray
    px(img, [(10, 10), (12, 11)], COPPER)
    px(img, [(11, 10)], CYAN)
    rect(img, 9, 4, 13, 4, GUN)           # a screwdriver
    px(img, [(13, 4)], SEAL)
    return img


def bench_side(front=False):
    img = Image.new("RGBA", (16, 16), STEEL_DK)
    rect(img, 0, 0, 15, 3, WOOD)
    rect(img, 0, 0, 15, 0, WOOD_HI)
    rect(img, 0, 3, 15, 3, WOOD_DK)
    rect(img, 1, 4, 2, 15, GUN)           # legs
    rect(img, 13, 4, 14, 15, GUN)
    if front:
        rect(img, 4, 5, 11, 10, GUN_DK)   # a drawer of tools
        rect(img, 4, 5, 11, 5, STEEL)
        rect(img, 7, 7, 8, 8, STEEL_HI)
        rect(img, 4, 12, 11, 14, GUN_DK)
        rect(img, 5, 13, 6, 13, CYAN)
    else:
        rect(img, 3, 7, 12, 8, GUN)       # a crossbar
    return img


def write_json(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w", encoding="utf-8") as f:
        json.dump(data, f, indent=2)
        f.write("\n")


def main():
    items = {"scientific_parts": scientific_parts, "prosthetic_module": prosthetic_module, "kote": kote, "kote_scroll": kote_scroll}
    for name, fn in items.items():
        path = os.path.join(ASSETS, "textures/item", name + ".png")
        os.makedirs(os.path.dirname(path), exist_ok=True)
        fn().save(path)
        write_json(os.path.join(ASSETS, "models/item", name + ".json"),
                   {"parent": "minecraft:item/handheld" if name == "kote" else "minecraft:item/generated",
                    "textures": {"layer0": "noirm:item/" + name}})
    bench_top().save(os.path.join(ASSETS, "textures/block/tool_bench_top.png"))
    bench_side().save(os.path.join(ASSETS, "textures/block/tool_bench_side.png"))
    bench_side(front=True).save(os.path.join(ASSETS, "textures/block/tool_bench_front.png"))
    write_json(os.path.join(ASSETS, "models/block/tool_bench.json"), {
        "parent": "minecraft:block/orientable_with_bottom",
        "textures": {"top": "noirm:block/tool_bench_top", "bottom": "noirm:block/tool_bench_side",
                     "side": "noirm:block/tool_bench_side", "front": "noirm:block/tool_bench_front"}})
    write_json(os.path.join(ASSETS, "blockstates/tool_bench.json"), {"variants": {"": {"model": "noirm:block/tool_bench"}}})
    write_json(os.path.join(ASSETS, "models/item/tool_bench.json"), {"parent": "noirm:block/tool_bench"})
    print("wrote the scientific tool icons and the tool bench")


if __name__ == "__main__":
    main()
