#!/usr/bin/env python3
"""The Snake Sannin's outfit (wave "Orochimaru"), drawn at full resolution by hd.py like the other gear.

Our own design from the owner's written description (mood only, no franchise art): a long beige tunic with a
crossed collar over a black undershirt, its hem falling over the thighs; a thick purple rope tied round the waist
with a big bow at the back and a knot in front; black arm warmers from elbow to wrist; dark grey trousers;
bandaged shins over plain dark sandals.

Writes (seeded: reruns give the same bytes):
    src/main/resources/assets/noirm/textures/models/armor/snake_sannin_layer_1.png  (tunic + arms, shins + sandals)
    src/main/resources/assets/noirm/textures/models/armor/snake_sannin_layer_2.png  (trousers, the tunic's hem)
    src/main/resources/assets/noirm/textures/item/snake_sannin_{tunic,trousers,sandals}.png  (16x16)
    src/main/resources/assets/noirm/models/item/snake_sannin_{tunic,trousers,sandals}.json

Registered in gear/NoirmGear.java with the layer texture name "snake_sannin".
Run from the repository root:  python3 tools/gear/snake_sannin_wear.py [--preview out.png]
"""
import json
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
sys.path.insert(0, os.path.join(HERE, "..", "skingen"))
from pixlib import Canvas, ARMOR_PARTS, hx, tone  # noqa: E402
import gen_gear as G  # noqa: E402
from hd import Layer, paint_hd, pal, family, in_circle, in_rrect, on_polyline, side  # noqa: E402
import master_wear as MW  # noqa: E402

A = ARMOR_PARTS
BEIGE = pal("#cdbb94", "#ddcda8", "#ab9a74", "#6e624a")
BLACK = pal("#1d1d22", "#2c2c33", "#141418", "#0a0a0c", mat="leather")
ROPE = pal("#6a3a92", "#8550b0", "#4e2870", "#2c1440", mat="rope")
GREY = pal("#3a3b42", "#4a4b54", "#2c2d33", "#18181c")
WRAP = pal("#d8d2c2", "#ece6d8", "#b4ae9e", "#7e786a", mat="wrap")
SOLE = hx("#24201e")
family([SOLE, tone(SOLE, 0.5)], "leather")


def tunic(l1):
    def body(face, u, v, W, H):
        if face == "bottom":
            return None
        if face == "top":
            return BEIGE["h"]
        if 7.6 <= v < 9.2:
            return ROPE["b"] if v < 8.6 else ROPE["s"]     # the thick rope round the waist
        if face == "front":
            # the crossed collar: a deep V over the black undershirt, the right side over the left
            depth = 5.2 - abs(u - 4.0) * 1.5
            if v < depth:
                return BLACK["b"]
            if v < depth + 0.5:
                return BEIGE["h"]
            return BEIGE["b"] if u > 3.6 else BEIGE["s"]
        if face == "back":
            return BEIGE["b"] if v < 11 else BEIGE["s"]
        return BEIGE["b"] if v < 11 else BEIGE["s"]

    def body_marks(face, u, v, W, H):
        if face == "back":
            # the big bow: two loops either side of a knot, and two tails hanging below
            if in_circle(u, v, 4.0, 8.1, 0.75):
                return ROPE["h"]
            for cx in (2.1, 5.9):
                if in_rrect(u, v, cx - 1.4, 6.9, cx + 1.4, 9.3, 0.9):
                    inner = in_rrect(u, v, cx - 0.7, 7.6, cx + 0.7, 8.6, 0.4)
                    return BEIGE["s"] if inner else ROPE["b"]
            for x0, x1 in ((3.6, 3.0), (4.4, 5.0)):
                if on_polyline(u, v, [(x0, 8.6), (x1, 11.6)], 0.32):
                    return ROPE["s"]
        if face == "front":
            if in_circle(u, v, 4.6, 8.1, 0.6):
                return ROPE["h"]                           # the knot in front
            if on_polyline(u, v, [(4.6, 8.6), (4.9, 11.4)], 0.25):
                return ROPE["s"]
            depth = 5.2 - abs(u - 4.0) * 1.5
            if v < 7.6 and abs(v - (depth + 0.25)) < 0.12:
                return BEIGE["d"]                          # the collar's seam
        return None

    def arm(face, u, v, W, H):
        if face == "top":
            return BEIGE["h"]
        if face == "bottom":
            return None
        if v < 4.6:
            return BEIGE["b"] if face != "back" else BEIGE["s"]   # the tunic's short wide sleeve
        if v < 5.0:
            return BEIGE["d"]
        if v >= 11.4:
            return None
        return BLACK["b"] if v < 10.6 else BLACK["s"]      # the black arm warmers

    def arm_marks(face, u, v, W, H):
        if 5.0 <= v < 11.4 and int(v * 1.6) % 3 == 0:
            return BLACK["h"]                              # the warmers' ribbing
        return None

    paint_hd(l1, A["body"], body)
    l1.overlay(A["body"], body_marks, "final")
    paint_hd(l1, A["arm"], arm)
    l1.overlay(A["arm"], arm_marks, "final")


def sandals(l1):
    def boot(face, u, v, W, H):
        if face == "top":
            return None
        if face == "bottom":
            return SOLE
        if v >= 11.2:
            return SOLE                                    # the sole
        if 10.4 <= v < 11.2:
            if face == "front" and abs(u - 2.0) < 0.45 or face in ("left", "right") and side(face, u, W) > 1.4:
                return SOLE                                # the straps
            return None
        if 6.4 <= v < 10.4:
            return WRAP["b"] if v < 10.0 else WRAP["s"]   # bandaged shins
        return None

    def boot_marks(face, u, v, W, H):
        if 6.4 <= v < 10.4:
            # the bandage's diagonal turns
            k = (v + u * 0.45) % 1.2
            if k < 0.14:
                return WRAP["d"]
            if k < 0.32:
                return WRAP["h"]
        return None

    paint_hd(l1, A["leg"], boot)
    l1.overlay(A["leg"], boot_marks, "final")


def trousers(l2):
    def waist(face, u, v, W, H):
        if face in ("top", "bottom") or v < 9:
            return None
        return BEIGE["b"] if face in ("front", "back") else BEIGE["s"]   # the tunic over the hips

    def leg(face, u, v, W, H):
        if face == "top":
            return BEIGE["b"]
        if face == "bottom" or v >= 10.6:
            return None
        if v < 3.2:
            return BEIGE["b"] if face in ("front", "right", "left") else BEIGE["s"]  # the tunic's hem over the thighs
        if v < 3.6:
            return BEIGE["d"]
        return GREY["b"] if v < 9.6 else GREY["s"]

    paint_hd(l2, A["body"], waist)
    paint_hd(l2, A["leg"], leg)


def textures():
    l1, l2 = Layer(), Layer()
    tunic(l1)
    sandals(l1)
    trousers(l2)
    return l1, l2


def icon_tunic():
    def detail(x, y, ch):
        if ch == "o":
            return None
        if 6 <= x <= 9 and y <= 5 and y < 2 + (9 - abs(x - 7.5) * 2):
            return BLACK["b"] if y < 5 - abs(x - 7.5) else None
        if y in (8, 9):
            return ROPE["b"] if y == 8 else ROPE["s"]
        if y >= 10 and x in (9, 10) and y <= 12:
            return ROPE["s"]
        if x <= 2 or x >= 13:
            return BLACK["b"] if y >= 5 else None
        return None
    return G.icon(G.CHEST, {"o": tone(BEIGE["d"], -0.6), "h": BEIGE["h"], "b": BEIGE["b"], "s": BEIGE["s"]}, detail)


def icon_trousers():
    def detail(x, y, ch):
        if ch == "o":
            return None
        if y <= 4:
            return BEIGE["b"]
        return None
    return G.icon(G.LEGS, {"o": tone(GREY["d"], -0.6), "h": GREY["h"], "b": GREY["b"], "s": GREY["s"]}, detail)


def icon_sandals():
    def detail(x, y, ch):
        if ch == "o":
            return None
        if y >= 11:
            return SOLE
        if y % 2 == 0:
            return WRAP["s"]
        return None
    return G.icon(G.BOOTS, {"o": tone(WRAP["d"], -0.6), "h": WRAP["h"], "b": WRAP["b"], "s": WRAP["s"]}, detail)


ICONS = {"snake_sannin_tunic": icon_tunic, "snake_sannin_trousers": icon_trousers, "snake_sannin_sandals": icon_sandals}


def save():
    l1, l2 = textures()
    l1.save(os.path.join(G.ARMOR_DIR, "snake_sannin_layer_1.png"))
    l2.save(os.path.join(G.ARMOR_DIR, "snake_sannin_layer_2.png"))
    models = os.path.join(G.ASSETS, "models/item")
    icons = {}
    for name, draw in ICONS.items():
        icons[name] = draw()
        icons[name].save(os.path.join(G.ITEM_DIR, name + ".png"))
        with open(os.path.join(models, name + ".json"), "w") as f:
            f.write(json.dumps({"parent": "minecraft:item/generated", "textures": {"layer0": "noirm:item/" + name}}) + "\n")
    print("snake sannin wear: wrote 2 armour layers and %d icons" % len(icons))
    return l1, l2, icons


def preview(path, l1, l2, icons):
    looks = G.L.load_looks(G.PARTS_DIR)
    skin = G.L.compose(G.L.decode("snake_sannin:1", looks), looks, G.PARTS_DIR)
    s = 4
    doll_w, doll_h = 16 * s, 32 * s
    sheet = Canvas(2 * (doll_w * 2 + 3 * s + 12) + 20, doll_h + 10 + 74 + 30, (46, 48, 54, 255))
    armor = {"chest": l1, "legs": l2, "feet": l1}
    G.doll(sheet, skin, armor, 10, 10, s, "front")
    G.doll(sheet, skin, armor, 10 + doll_w + 3 * s, 10, s, "back")
    G.doll(sheet, skin, {}, 10 + 2 * (doll_w + 3 * s), 10, s, "front")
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
