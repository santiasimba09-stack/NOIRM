#!/usr/bin/env python3
"""The ringed eye people hang over the door of a shrine (rinnegan/RinneShrine). Run from the repository root:

    python3 tools/landgen/gen_wheel_plaque.py [--preview out.png]

Writes textures/block/wheel_plaque.png (the painted board, 64x64), wheel_plaque_glow.png (its rings, which shine a little in the dark) and
wheel_plaque_side.png (dark lacquered wood), with the block state, the models and what it drops.
"""
import json
import math
import os
import random
import sys

from PIL import Image, ImageFilter

ASSETS = "src/main/resources/assets/noirm"
DATA = "src/main/resources/data/noirm"
S = 64
rnd = random.Random(58)


def noise(seed, cell):
    r = random.Random(seed)
    n = S // cell + 2
    g = [[r.random() for _ in range(n)] for _ in range(n)]

    def f(x, y):
        gx, gy = x / cell, y / cell
        i, j = int(gx), int(gy)
        u, v = gx - i, gy - j
        u, v = u * u * (3 - 2 * u), v * v * (3 - 2 * v)
        return (g[j][i] * (1 - u) + g[j][i + 1] * u) * (1 - v) + (g[j + 1][i] * (1 - u) + g[j + 1][i + 1] * u) * v
    return f


def mix(a, b, t):
    t = max(0.0, min(1.0, t))
    return tuple(round(a[i] + (b[i] - a[i]) * t) for i in range(3))


WOOD, WOOD_DARK, WOOD_LIGHT = (62, 38, 34), (30, 17, 20), (104, 66, 50)
PAPER, PAPER_DARK, STAIN = (226, 214, 190), (176, 156, 128), (128, 104, 88)
INK, INK_SOFT = (30, 20, 40), (74, 54, 96)
IRIS, IRIS_LIGHT, IRIS_DARK = (146, 118, 204), (196, 176, 238), (92, 66, 150)
coarse, fine, wear = noise(1, 9), noise(2, 3), noise(3, 14)


def wood(x, y, along):
    a, b = (x, y) if along else (y, x)
    grain = 0.5 + 0.5 * math.sin(b * 0.9 + 3.2 * coarse(x, y) + 0.05 * a)
    c = mix(WOOD_DARK, WOOD, 0.35 + 0.65 * grain)
    return mix(c, WOOD_LIGHT, 0.24 if grain > 0.86 and fine(x, y) > 0.45 else 0)


def side():
    im = Image.new("RGB", (S, S))
    for y in range(S):
        for x in range(S):
            c = wood(x, y, True)
            if y % 21 == 0:
                c = WOOD_DARK
            elif y % 21 == 1:
                c = mix(c, WOOD_LIGHT, 0.35)
            if x in (0, S - 1) or y in (0, S - 1):
                c = mix(c, (12, 7, 10), 0.6)
            im.putpixel((x, y), c)
    return im


def front():
    """A frame of dark wood, old paper behind it, and an eye put there with one full brush."""
    im = Image.new("RGB", (S, S))
    glow = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    cx, cy = 31.5, 32.5
    for y in range(S):
        for x in range(S):
            edge = min(x, y, S - 1 - x, S - 1 - y)
            if edge < 7:
                c = wood(x, y, y < 7 or y > S - 8)
                if edge == 0:
                    c = mix(c, (10, 6, 9), 0.7)
                elif edge == 1:
                    c = mix(c, WOOD_LIGHT, 0.45)
                elif edge == 6:
                    c = (14, 8, 12)
                # brass at the corners
                if max(abs(x - cx), abs(y - cy)) > 24 and min(abs(x - cx), abs(y - cy)) > 22 and edge not in (0, 6):
                    c = mix((150, 112, 52), (222, 186, 104), fine(x, y))
                im.putpixel((x, y), c)
                continue
            c = mix(PAPER_DARK, PAPER, 0.35 + 0.75 * coarse(x, y))
            c = mix(c, STAIN, 0.5 * max(0, wear(x, y) - 0.62) * 2.6)
            if edge < 9:
                c = mix(c, (60, 44, 40), 0.42)
            dx, dy = x - cx, y - cy
            # the lids: two arcs that meet in the corners, the upper one heavier
            u = dx / 24.5
            if abs(u) <= 1:
                up, low = -14.5 * (1 - abs(u) ** 2.1), 12.0 * (1 - abs(u) ** 2.2)
                r = math.hypot(dx, dy)
                inside = up < dy < low
                if inside:
                    if r < 12.6:
                        ring = r / 2.75
                        near = abs(ring - round(ring))
                        t = 0.35 + 0.5 * (1 - r / 12.6) + 0.25 * (fine(x, y) - 0.5)
                        c = mix(IRIS_DARK, IRIS, t * 1.3)
                        c = mix(c, IRIS_LIGHT, 0.4 if dy < 0 and r > 6 and near > 0.3 else 0.12)
                        if r < 1.5:
                            c = INK
                        elif near < 0.2 + 0.09 * fine(x + 7, y) and round(ring) > 0:
                            c = mix(INK, INK_SOFT, 0.3 * fine(x, y))
                        else:
                            glow.putpixel((x, y), mix(IRIS_LIGHT, (255, 250, 255), 0.2) + (int(76 + 60 * (1 - r / 12.6)),))
                    else:
                        c = mix(c, (246, 238, 224), 0.55)
                        if r < 13.9:
                            c = INK
                        if dy < up + 3.2:
                            c = mix(c, INK_SOFT, 0.45)  # the lid's shadow
                thick = 2.7 + 1.1 * fine(x, 5) - 1.2 * abs(u)
                if abs(dy - up) < thick * (0.62 + 0.3 * (1 - abs(u))) or abs(dy - low) < 1.05 + 0.5 * fine(x, 40):
                    c = INK
            # the ends of the stroke run out, and three lashes go up like flames
            if 24 <= abs(dx) < 25.5 and abs(dy) < 1.4:
                c = INK
            for k, (ax, h) in enumerate(((-11, 4.5), (0, 6.5), (11, 4.5))):
                top = -14.5 * (1 - abs(ax / 24.5) ** 2.1) - 2.6
                if top - h < dy < top + 1 and abs(dx - ax - 0.25 * (dy - top)) < 1.35 * (1 - (top - dy) / h):
                    c = INK
            im.putpixel((x, y), c)
    return im, glow


def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(data, f, indent=2)
        f.write("\n")


def main():
    board, glow = front()
    wood_side = side()
    out = os.path.join(ASSETS, "textures/block")
    board.save(os.path.join(out, "wheel_plaque.png"))
    glow.save(os.path.join(out, "wheel_plaque_glow.png"))
    wood_side.save(os.path.join(out, "wheel_plaque_side.png"))
    faces = {d: {"texture": "#side", "cullface": d} for d in ("south", "east", "west", "up", "down")}
    faces["north"] = {"texture": "#front", "cullface": "north"}
    write(os.path.join(ASSETS, "models/block/wheel_plaque.json"), {
        "parent": "minecraft:block/block", "render_type": "minecraft:translucent",
        "textures": {"particle": "noirm:block/wheel_plaque_side", "side": "noirm:block/wheel_plaque_side", "front": "noirm:block/wheel_plaque", "glow": "noirm:block/wheel_plaque_glow"},
        "elements": [
            {"from": [0, 0, 0], "to": [16, 16, 16], "faces": faces},
            {"from": [0, 0, -0.01], "to": [16, 16, 0], "shade": False,
             "faces": {"north": {"texture": "#glow", "uv": [0, 0, 16, 16], "forge_data": {"block_light": 13, "sky_light": 13}}}}]})
    write(os.path.join(ASSETS, "models/item/wheel_plaque.json"), {"parent": "noirm:block/wheel_plaque"})
    write(os.path.join(ASSETS, "blockstates/wheel_plaque.json"), {"variants": {
        "facing=north": {"model": "noirm:block/wheel_plaque"}, "facing=east": {"model": "noirm:block/wheel_plaque", "y": 90},
        "facing=south": {"model": "noirm:block/wheel_plaque", "y": 180}, "facing=west": {"model": "noirm:block/wheel_plaque", "y": 270}}})
    write(os.path.join(DATA, "loot_tables/blocks/wheel_plaque.json"), {"type": "minecraft:block", "pools": [
        {"rolls": 1, "entries": [{"type": "minecraft:item", "name": "noirm:wheel_plaque"}], "conditions": [{"condition": "minecraft:survives_explosion"}]}]})
    if "--preview" in sys.argv:
        sheet = Image.new("RGB", (S * 3, S), (20, 20, 24))
        lit = board.convert("RGBA")
        lit.alpha_composite(glow)
        dark = Image.eval(board, lambda v: v // 6).convert("RGBA")
        dark.alpha_composite(glow)
        for i, one in enumerate((lit, dark, wood_side)):
            sheet.paste(one.convert("RGB"), (i * S, 0))
        sheet.resize((S * 15, S * 5), Image.NEAREST).save(sys.argv[sys.argv.index("--preview") + 1])
    print("wrote the ringed plaque")


if __name__ == "__main__":
    main()
