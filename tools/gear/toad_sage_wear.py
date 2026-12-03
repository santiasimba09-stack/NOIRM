#!/usr/bin/env python3
"""The Toad Sage's outfit (wave "Jiraiya"), drawn at full resolution by hd.py like the other gear.

Our own design from a written description (mood only, no franchise art): a forehead protector with a broad steel
plate, a small horn painted at each end and the kanji for "oil" (油) engraved on it; an olive short kimono crossed at
the chest with a dark mesh undershirt at the neck and wrists, a black belt; a red sleeveless haori over it, with a
yellow circle on each side; grey hand guards; olive trousers with mesh at the ankles; wooden geta.

Writes (seeded: reruns give the same bytes):
    src/main/resources/assets/noirm/textures/models/armor/toad_sage_layer_1.png  (head, haori + arms, geta)
    src/main/resources/assets/noirm/textures/models/armor/toad_sage_layer_2.png  (trousers)
    src/main/resources/assets/noirm/textures/item/toad_sage_{headband,haori,pants,geta}.png  (16x16)
    src/main/resources/assets/noirm/models/item/toad_sage_{headband,haori,pants,geta}.json

Registered in gear/NoirmGear.java with the layer texture name "toad_sage".
Run from the repository root:  python3 tools/gear/toad_sage_wear.py [--preview out.png]
"""
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
sys.path.insert(0, os.path.join(HERE, "..", "skingen"))
from pixlib import Canvas, ARMOR_PARTS, hx, tone  # noqa: E402
import gen_gear as G  # noqa: E402
from hd import Layer, paint_hd, pal, family, in_circle, in_rrect, on_polyline, engrave, side  # noqa: E402
import master_wear as MW  # noqa: E402

A = ARMOR_PARTS
STEEL = G.STEEL
OLIVE = pal("#6b6a3a", "#858450", "#52512c", "#33321b")
RED = pal("#a3262a", "#c2403c", "#7c1a1f", "#4a0f13")
YELLOW = pal("#e2b83c", "#f2d468", "#b48a24", "#6e5212", mat="print")
MESH = pal("#2a2c2e", "#3e4144", "#1c1d1f", "#0e0f10", mat="leather")
BELT = hx("#1c1b1e")
family([BELT, tone(BELT, 0.5)], "leather")
WOOD = pal("#8a6238", "#a87c4c", "#6a4826", "#3e2a14", mat="leather")
STRAP = hx("#2a1c18")
family([STRAP, tone(STRAP, 0.5)], "leather")
PLATE_DARK = hx("#2a2c31")


def head_piece(l1):
    def head(face, u, v, W, H):
        if face in ("top", "bottom"):
            return None
        if 1.4 <= v < 3.6:
            if face == "front":
                if in_rrect(u, v, 0.6, 1.2, 7.4, 3.8, 0.35):
                    return STEEL["b"] if in_rrect(u, v, 0.9, 1.5, 7.1, 3.5, 0.25) else tone(STEEL["b"], 0.35)
            return MESH["b"] if v < 3.2 else MESH["s"]
        return None

    def marks(face, u, v, W, H):
        if face != "front":
            if face == "back" and 1.4 <= v < 3.6 and in_rrect(u, v, 3.2, 1.6, 4.8, 3.6, 0.4):
                return MESH["h"]                           # the knot
            return None
        # a small horn at each end of the plate
        for x0, sgn in ((1.1, -1), (6.9, 1)):
            if on_polyline(u, v, [(x0, 1.6), (x0 + sgn * 0.35, 1.1), (x0 + sgn * 0.6, 0.55)], 0.32):
                return STEEL["h"]
        # 油: three water drops on the left, and the field (田) with a stem on the right
        for cy in (1.85, 2.5, 3.15):
            if in_circle(u, v, 2.45, cy, 0.17):
                return PLATE_DARK
        strokes = [[(3.4, 1.95), (3.4, 3.3)], [(5.4, 1.95), (5.4, 3.3)], [(3.4, 1.95), (5.4, 1.95)],
                   [(3.4, 2.62), (5.4, 2.62)], [(3.4, 3.3), (5.4, 3.3)], [(4.4, 1.55), (4.4, 3.3)]]
        for s in strokes:
            hit = engrave(u, v, s, 0.12, PLATE_DARK, STEEL["h"])
            if hit:
                return hit
        return None

    paint_hd(l1, A["head"], head)
    l1.overlay(A["head"], marks, "final")


def chest_piece(l1):
    def body(face, u, v, W, H):
        if face == "bottom":
            return None
        if face == "top":
            return RED["h"]
        if v >= 11.6:
            return None
        if 8.4 <= v < 9.4 and face in ("front", "back") or 8.4 <= v < 9.4 and face in ("left", "right") and side(face, u, W) > 2.6:
            return BELT
        if face == "front":
            if u < 1.5 or u > 6.5:
                return RED["b"] if u < 1.5 else RED["s"]   # the haori's open front
            # the kimono's crossed collar, a V over the mesh undershirt
            depth = 4.6 - abs(u - 4.0) * 1.6
            if v < depth:
                return MESH["b"]
            if v < depth + 0.6:
                return OLIVE["h"]                          # the collar's edge
            return OLIVE["b"]
        if face == "back":
            return RED["b"] if v < 10.8 else RED["s"]
        return RED["b"]

    def body_marks(face, u, v, W, H):
        if face in ("right", "left") and in_circle(u, v, W / 2, 4.6, 1.25):
            return YELLOW["b"] if not in_circle(u, v, W / 2 - 0.2, 4.4, 0.55) else YELLOW["h"]
        if face == "front" and 1.5 < u < 6.5:
            depth = 4.6 - abs(u - 4.0) * 1.6
            if v < depth - 0.1 and (int(u * 2.2) + int(v * 2.2)) % 2 == 0:
                return MESH["h"]                           # the mesh's weave
            if 8.4 <= v < 9.4 and abs(u - 4.0) < 0.35:
                return tone(BELT, 0.5)                     # the knot
        return None

    def arm(face, u, v, W, H):
        if face == "top":
            return RED["h"]
        if face == "bottom":
            return None
        if v < 1.4:
            return RED["b"]                                # the haori's shoulder
        if v >= 11.3:
            return None
        if v >= 9.0:
            if face in ("right", "front", "back") and in_rrect(u, v, 0.5, 9.2, 3.5, 11.1, 0.3):
                return STEEL["b"] if face == "right" else STEEL["s"]   # the hand guard
            return MESH["b"]
        if v >= 6.8:
            return MESH["b"]                               # mesh at the wrist
        return OLIVE["b"] if v < 6.2 else OLIVE["s"]

    def arm_marks(face, u, v, W, H):
        if 6.8 <= v < 9.0 and (int(u * 2.2) + int(v * 2.2)) % 2 == 0:
            return MESH["h"]
        return None

    paint_hd(l1, A["body"], body)
    l1.overlay(A["body"], body_marks, "final")
    paint_hd(l1, A["arm"], arm)
    l1.overlay(A["arm"], arm_marks, "final")


def geta_piece(l1):
    def boot(face, u, v, W, H):
        if face == "top":
            return None
        if face == "bottom":
            return WOOD["d"]
        if v >= 10.6:
            return WOOD["b"] if v < 11.4 else WOOD["s"]    # the wooden sole and its teeth
        if face == "front" and 9.4 <= v < 10.6 and abs(u - 2.0) < 0.5:
            return STRAP                                   # the thong between the toes
        if face in ("left", "right") and 9.8 <= v < 10.6 and side(face, u, W) > 1.0:
            return STRAP
        return None

    paint_hd(l1, A["leg"], boot)


def trousers(l2):
    def waist(face, u, v, W, H):
        if face in ("top", "bottom") or v < 9:
            return None
        return BELT if 9.3 <= v < 10.4 else OLIVE["b"]

    def leg(face, u, v, W, H):
        if face == "top":
            return OLIVE["b"]
        if face == "bottom" or v >= 10.6:
            return None
        if v >= 8.6:
            return MESH["b"]                               # mesh at the ankle
        return OLIVE["b"] if v < 8.1 else OLIVE["s"]

    def leg_marks(face, u, v, W, H):
        if 8.6 <= v < 10.6 and (int(u * 2.2) + int(v * 2.2)) % 2 == 0:
            return MESH["h"]
        return None

    paint_hd(l2, A["body"], waist)
    paint_hd(l2, A["leg"], leg)
    l2.overlay(A["leg"], leg_marks, "final")


def textures():
    l1, l2 = Layer(), Layer()
    head_piece(l1)
    chest_piece(l1)
    geta_piece(l1)
    trousers(l2)
    return l1, l2


def icon_headband():
    cv = Canvas(16, 16)
    for x in range(1, 15):
        for y in range(5, 10):
            cv.set(x, y, MESH["h"] if y == 5 else MESH["s"] if y == 9 else MESH["b"])
    for x in range(3, 13):
        for y in range(4, 11):
            cv.set(x, y, STEEL["h"] if y == 4 else STEEL["s"] if y == 10 else STEEL["b"])
    for (x, y) in ((3, 3), (2, 2), (12, 3), (13, 2)):      # the horns
        cv.set(x, y, STEEL["h"])
    for (x, y) in ((5, 6), (5, 8), (7, 6), (8, 6), (9, 6), (7, 7), (9, 7), (7, 8), (8, 8), (9, 8), (8, 5)):
        cv.set(x, y, PLATE_DARK)                           # 油, small
    return MW.cv_outline(cv)


def icon_haori():
    def detail(x, y, ch):
        if ch == "o":
            return None
        if 6 <= x <= 9 and y >= 2:
            return OLIVE["b"] if y > 3 + abs(x - 7.5) else MESH["b"]
        if y in (4, 5) and x in (3, 12):
            return YELLOW["b"]
        if y == 9 and 6 <= x <= 9:
            return BELT
        return None
    return G.icon(G.CHEST, {"o": tone(RED["d"], -0.6), "h": RED["h"], "b": RED["b"], "s": RED["s"]}, detail)


def icon_pants():
    def detail(x, y, ch):
        if ch == "o":
            return None
        if y == 2 and ch in "hbs":
            return BELT
        if y >= 12:
            return MESH["b"]
        return None
    return G.icon(G.LEGS, {"o": tone(OLIVE["d"], -0.6), "h": OLIVE["h"], "b": OLIVE["b"], "s": OLIVE["s"]}, detail)


def icon_geta():
    def detail(x, y, ch):
        if ch == "o":
            return None
        if y <= 8:
            return STRAP if y >= 7 else None
        return None
    return G.icon(G.BOOTS, {"o": tone(WOOD["d"], -0.6), "h": WOOD["h"], "b": WOOD["b"], "s": WOOD["s"]}, detail)


ICONS = {"toad_sage_headband": icon_headband, "toad_sage_haori": icon_haori,
         "toad_sage_pants": icon_pants, "toad_sage_geta": icon_geta}


def save():
    l1, l2 = textures()
    l1.save(os.path.join(G.ARMOR_DIR, "toad_sage_layer_1.png"))
    l2.save(os.path.join(G.ARMOR_DIR, "toad_sage_layer_2.png"))
    models = os.path.join(G.ASSETS, "models/item")
    icons = {}
    for name, draw in ICONS.items():
        icons[name] = draw()
        icons[name].save(os.path.join(G.ITEM_DIR, name + ".png"))
        with open(os.path.join(models, name + ".json"), "w") as f:
            f.write(json.dumps({"parent": "minecraft:item/generated", "textures": {"layer0": "noirm:item/" + name}}) + "\n")
    print("toad sage wear: wrote 2 armour layers and %d icons" % len(icons))
    return l1, l2, icons


def preview(path, l1, l2, icons):
    looks = G.L.load_looks(G.PARTS_DIR)
    skin = G.L.compose(G.L.decode("toad_sage:1", looks), looks, G.PARTS_DIR)
    s = 4
    doll_w, doll_h = 16 * s, 32 * s
    sheet = Canvas(2 * (doll_w * 2 + 3 * s + 12) + 20, doll_h + 10 + 74 + 30, (46, 48, 54, 255))
    armor = {"chest": l1, "legs": l2, "feet": l1, "head": l1}
    G.doll(sheet, skin, armor, 10, 10, s, "front")
    G.doll(sheet, skin, armor, 10 + doll_w + 3 * s, 10, s, "back")
    for i, cv in enumerate(icons.values()):
        x, y = 10 + i * 74, doll_h + 30
        sheet.fill_rect(x - 2, y - 2, 68, 68, (62, 64, 72, 255))
        sheet.blit(cv, 0, 0, 16, 16, x, y, 4)
    sheet.save(path)


def main():
    l1, l2, icons = save()
    if "--preview" in sys.argv:
        preview(sys.argv[sys.argv.index("--preview") + 1], l1, l2, icons)


if __name__ == "__main__":
    main()
