#!/usr/bin/env python3
"""The masters' outfits (so far: the Copy Ninja's), drawn at full resolution by hd.py like the other gear.

Our own design from a written description (mood only, no franchise art): a navy forehead protector
slanted down over the left eye with a plain steel plate, a black cloth mask over the lower face up to the
nose bridge, a green flak vest with scroll pouches over a dark navy long-sleeved shirt with a small red
spiral on each upper sleeve, fingerless dark gloves with a small steel back plate, dark navy trousers
with a white bandage wrap and a kunai holster on the thigh, and dark sandals.

Writes (seeded: reruns give the same bytes):
    src/main/resources/assets/noirm/textures/models/armor/copy_ninja_layer_1.png  (256x128: head, chest + arms, sandals)
    src/main/resources/assets/noirm/textures/models/armor/copy_ninja_layer_2.png  (256x128: trousers)
    src/main/resources/assets/noirm/textures/item/copy_ninja_{headband,vest,pants,sandals}.png  (16x16)
    src/main/resources/assets/noirm/models/item/copy_ninja_{headband,vest,pants,sandals}.json

The pieces are registered in gear/NoirmGear.java with the layer texture name "copy_ninja". Left limbs mirror
the right ones in the armour model, so the thigh wrap and holster show on both legs.

Run from the repository root:
    python3 tools/gear/master_wear.py [--preview out.png]
"""
import json
import math
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
sys.path.insert(0, os.path.join(HERE, "..", "skingen"))
from pixlib import Canvas, ARMOR_PARTS, hx, tone, mix  # noqa: E402
import gen_gear as G  # noqa: E402  (registers the shared colour families first)
from hd import (Layer, paint_hd, pal, family, SCALE, in_circle, in_rrect, on_polyline,  # noqa: E402
                engrave, spiral, side)

A = ARMOR_PARTS
STEEL, WRAPC, HOLE = G.STEEL, G.WRAPC, G.HOLE
GREEN, GREEN2, POUCH = G.GREEN, G.GREEN2, G.POUCH

NAVY = pal("#222d4a", "#34446a", "#182038", "#0f1526")          # shirt, trousers, the protector's cloth
BAND = pal("#26324f", "#3a4a72", "#1a2340", "#0f1527")
MASKC = pal("#1b1d25", "#2e313d", "#12141a", "#08090c")
GLOVE = pal("#1f2027", "#34363f", "#15161b", "#0a0b0d")
SOLE = pal("#2b2622", "#3f3832", "#1c1815", "#0f0c0a")
BELT = hx("#25262d")
family([BELT, tone(BELT, 0.5)], "leather")
SPIRAL_RED = hx("#b02a2a")
family([SPIRAL_RED, tone(SPIRAL_RED, -0.4)], "print")
PLATE_DARK = hx("#2a2c31")

# the slanted protector: the band's centre line runs from (0, 2.0) down to (8, 5.0) across the front face
BAND_HALF = 1.0
FRONT_Y0, FRONT_Y1 = 2.0, 5.0
BACK_Y = 3.0
SLOPE = math.atan2(FRONT_Y1 - FRONT_Y0, 8.0)
PLATE_C = (3.8, FRONT_Y0 + (FRONT_Y1 - FRONT_Y0) * 3.8 / 8.0)
MASK_TOP = 5.05


def layer():
    return Layer()


def _rot(u, v, cx, cy):
    """Coordinates (along the band, across it) of a point, about the plate's centre."""
    du, dv = u - cx, v - cy
    return du * math.cos(SLOPE) + dv * math.sin(SLOPE), -du * math.sin(SLOPE) + dv * math.cos(SLOPE)


def band_y(face, u, W):
    """The centre line of the cloth band on this face of the head."""
    if face == "front":
        return FRONT_Y0 + (FRONT_Y1 - FRONT_Y0) * u / W
    if face == "right":      # back (u = 0) to front (u = W), meeting the front's left edge
        return BACK_Y + (FRONT_Y0 - BACK_Y) * u / W
    if face == "left":       # front (u = 0), meeting the front's right edge, to the back
        return FRONT_Y1 + (BACK_Y - FRONT_Y1) * u / W
    return BACK_Y


# ---------------------------------------------------------------------------
# Layer 1: head (protector + mask), chest + arms (vest, shirt, gloves), legs (sandals)
# ---------------------------------------------------------------------------

def head_piece(l1):
    def head(face, u, v, W, H):
        if face in ("top", "bottom"):
            return None
        yc = band_y(face, u, W)
        in_band = abs(v - yc) < BAND_HALF
        if face == "front":
            if in_band:
                a, b = _rot(u, v, *PLATE_C)
                if in_rrect(a, b, -1.9, -0.72, 1.9, 0.72, 0.3):
                    if in_rrect(a, b, -1.62, -0.48, 1.62, 0.48, 0.2):
                        return STEEL["b"]
                    return tone(STEEL["b"], 0.35)         # the plate's rim
                if v > yc + BAND_HALF - 0.38:
                    return BAND["s"]                      # the sewn lower hem
                return BAND["b"]
            if v >= MASK_TOP:
                top = MASK_TOP
                if v < top + 0.5 and abs(u - 4.0) < 1.2:
                    return MASKC["h"]                     # across the bridge of the nose
                return MASKC["b"]
            return None
        if face == "back":
            if in_band:
                if in_rrect(u, v, 3.1, yc - 0.65, 4.9, yc + 0.7, 0.45):
                    return tone(BAND["b"], 0.35)          # the knot
                return BAND["s"] if v > yc + BAND_HALF - 0.38 else BAND["b"]
            if on_polyline(u, v, [(3.7, yc + 0.5), (3.2, yc + 2.5), (2.7, yc + 4.6)], 0.8):
                return tone(BAND["b"], -0.15)             # the knot's two tails
            if on_polyline(u, v, [(4.3, yc + 0.5), (4.8, yc + 2.6), (5.2, yc + 4.2)], 0.72):
                return BAND["s"]
            if 5.1 <= v < 6.3:
                return MASKC["s"]                         # the mask's strap
            return None
        # sides: the band slopes up toward the back; the mask runs from the jaw to the ear
        if in_band:
            return BAND["s"] if v > yc + BAND_HALF - 0.38 else BAND["b"]
        if v >= MASK_TOP and side(face, u, W) >= 3.0:
            return MASKC["b"] if v < 7.4 else MASKC["s"]
        if 5.1 <= v < 6.3 and side(face, u, W) < 3.0:
            return MASKC["s"]
        return None

    def marks(face, u, v, W, H):
        if face == "front":
            a, b = _rot(u, v, *PLATE_C)
            if in_rrect(a, b, -1.9, -0.72, 1.9, 0.72, 0.3):
                for sx in (-1.45, 1.45):                  # rivets
                    if in_circle(a, b, sx - 0.06, -0.3 - 0.06, 0.08):
                        return STEEL["h"]
                # the leaf-and-spiral glyph (our own mark), engraved across the plate
                pts = [(a0 * 0.55, b0 * 0.55) for a0, b0 in
                       [(1.0, 0.0), (0.5, -0.6), (-0.2, -0.65), (-0.75, -0.2), (-0.7, 0.4), (-0.15, 0.7)]]
                hit = engrave(a, b, pts, 0.17, PLATE_DARK, STEEL["h"])
                if hit:
                    return hit
            # creases in the mask
            if v >= MASK_TOP:
                if on_polyline(u, v, [(3.0, 5.7), (1.7, 6.7), (0.8, 7.7)], 0.16) or \
                        on_polyline(u, v, [(5.0, 5.7), (6.3, 6.7), (7.2, 7.7)], 0.16):
                    return MASKC["d"]
        if face == "back" and 5.1 <= v < 6.3 and abs(u - 4.0) < 0.4:
            return MASKC["h"]
        return None

    paint_hd(l1, A["head"], head)
    l1.overlay(A["head"], marks, "final")


def chest_piece(l1):
    def body(face, u, v, W, H):
        if face == "bottom":
            return None
        if face == "top":
            return GREEN["h"]
        if v >= 11.3:
            return None
        if v < 1.3:                                       # the vest's padded collar over the navy shirt
            if face == "front" and abs(u - 4.0) < 0.6:
                return NAVY["b"]
            return GREEN["h"]
        if face == "front":
            if abs(u - 4.0) <= 0.28:
                return GREEN["d"]                         # the zip's tape
            for x0, x1 in ((0.45, 1.85), (2.05, 3.5), (4.5, 5.95), (6.15, 7.55)):
                for y0, y1 in ((2.3, 4.5), (4.75, 7.0)):  # two rows of scroll pouches each side
                    p = G.pouch(u, v, x0, x1, y0, y1, POUCH, GREEN["h"])
                    if p:
                        return p
        if face == "back":
            if v < 2.3:
                return GREEN2                             # the yoke
        if face in ("right", "left") and v < 2.3:
            return NAVY["b"]                              # the armhole shows the shirt
        if v >= 10.6:
            return GREEN["s"]
        return GREEN2 if 7.4 <= v < 9.1 else GREEN["b"]

    def body_marks(face, u, v, W, H):
        z = G.zip_teeth(face, u, v, W, H, 4.0, 1.3, 11.0)
        if z:
            return z
        if face == "front":
            for cx in (1.15, 2.8, 5.2, 6.85):
                for cy in (3.05, 5.55):
                    if in_circle(u, v, cx, cy, 0.14):
                        return GREEN["d"]                 # snap buttons
        return None

    def arm(face, u, v, W, H):
        if face == "top":
            return GREEN["h"]
        if face == "bottom":
            return None
        if v < 1.7:
            return GREEN["h"] if face != "left" else NAVY["d"]  # the vest's shoulder
        if v >= 11.2:
            return None                                   # bare fingers
        if v >= 9.3:                                      # fingerless glove
            if face in ("right", "front", "back") and in_rrect(u, v, 0.75, 9.75, 3.25, 10.75, 0.2):
                return STEEL["b"] if face == "right" else STEEL["s"]   # the small back plate
            return GLOVE["b"] if v < 10.6 else GLOVE["s"]
        if 8.7 <= v < 9.3:
            return NAVY["s"]                              # the cuff
        return NAVY["b"]

    def arm_marks(face, u, v, W, H):
        if face == "right":
            # the small red spiral on the upper sleeve
            if on_polyline(u, v, spiral(2.0, 3.4, 0.08, 0.85, 1.6, 0.4, 40), 0.42):
                return SPIRAL_RED
            if in_rrect(u, v, 0.9, 9.85, 3.1, 10.65, 0.15):
                for rx in (1.25, 2.75):
                    if in_circle(u, v, rx, 10.25, 0.1):
                        return STEEL["h"]
        return None

    paint_hd(l1, A["body"], body)
    l1.overlay(A["body"], body_marks, "final")
    paint_hd(l1, A["arm"], arm)
    l1.overlay(A["arm"], arm_marks, "final")


def sandal_piece(l1):
    def boot(face, u, v, W, H):
        if face == "top":
            return None
        if face == "bottom":
            return hx("#1a1a1e")
        if v < 8.5:
            return None
        if v >= 11.4:
            return SOLE["d"]                              # the sole
        if face == "front":
            if 10.0 <= v < 10.7:
                return SOLE["h"]                          # toe strap
            if v >= 10.7 and (u < 0.35 or u > 3.65):
                return SOLE["s"]
            return None                                   # open toes
        if face == "back":
            return SOLE["h"] if v < 9.1 else SOLE["b"]
        s = side(face, u, W)
        if s < 1.9:
            return SOLE["h"] if v < 9.1 else SOLE["b"]    # heel cup
        if 10.0 <= v < 10.7:
            return SOLE["h"]
        if on_polyline(u if face == "right" else W - u, v, [(1.9, 9.2), (3.6, 10.2)], 0.5):
            return SOLE["h"]
        return None

    paint_hd(l1, A["leg"], boot)


# ---------------------------------------------------------------------------
# Layer 2: trousers with a thigh wrap and a kunai holster
# ---------------------------------------------------------------------------

def trousers(l2):
    def waist(face, u, v, W, H):
        if face in ("top", "bottom") or v < 9:
            return None
        if 9.35 <= v < 10.35:
            if face == "front" and in_rrect(u, v, 3.4, 9.3, 4.6, 10.4, 0.18):
                return STEEL["b"] if not in_rrect(u, v, 3.7, 9.6, 4.3, 10.1, 0.1) else BELT
            return BELT
        return NAVY["b"]

    def leg(face, u, v, W, H):
        if face == "top":
            return NAVY["b"]
        if face == "bottom" or v >= 10.9:
            return None
        if v >= 10.2:
            return NAVY["d"]                              # the cuff, tucked toward the sandal
        if 3.6 <= v < 6.2:
            return WRAPC                                  # the bandage wrap round the thigh
        if face == "right" and in_rrect(u, v, 0.55, 0.5, 3.45, 3.3, 0.25):
            return BELT if v >= 1.2 else GLOVE["s"]       # the kunai holster pouch and its flap
        if face == "front" and in_rrect(u, v, 0.45, 6.6, 3.55, 8.4, 0.5):
            return NAVY["h"]                              # knee patch
        return NAVY["b"]

    def leg_marks(face, u, v, W, H):
        if face == "right":
            if 0.5 <= v < 3.4 and (abs(v - 0.95) < 0.12 or abs(v - 2.9) < 0.12):
                return BELT                               # the holster's straps round the thigh
            if on_polyline(u, v, [(1.7, 1.2), (1.7, 0.2)], 0.4):
                return STEEL["h"]                         # a kunai's ring poking out
        if 3.6 <= v < 6.2 and face != "top" and (v - 3.6) % 0.8 < 0.1:
            return tone(WRAPC, -0.25)                     # bandage turns
        return None

    paint_hd(l2, A["body"], waist)
    paint_hd(l2, A["leg"], leg)
    l2.overlay(A["leg"], leg_marks, "final")


def textures():
    l1, l2 = layer(), layer()
    head_piece(l1)
    chest_piece(l1)
    sandal_piece(l1)
    trousers(l2)
    return l1, l2


# ---------------------------------------------------------------------------
# Item icons (16x16)
# ---------------------------------------------------------------------------

def cv_outline(cv):
    src = [[cv.get(x, y) for x in range(16)] for y in range(16)]
    for y in range(16):
        for x in range(16):
            if src[y][x][3]:
                continue
            for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
                nx, ny = x + dx, y + dy
                if 0 <= nx < 16 and 0 <= ny < 16 and src[ny][nx][3]:
                    cv.set(x, y, (16, 14, 18, 255))
                    break
    return cv


def icon_headband():
    cv = Canvas(16, 16)
    for x in range(1, 15):                                # the slanted band
        yc = 3.0 + (x - 1) * 0.42
        for y in range(16):
            if abs(y + 0.5 - yc) <= 1.7:
                cv.set(x, y, BAND["h"] if y + 0.5 < yc - 0.8 else BAND["s"] if y + 0.5 > yc + 0.9 else BAND["b"])
    for x in range(4, 9):                                 # the plate on it
        yc = 3.0 + (x - 1) * 0.42
        for y in range(16):
            if abs(y + 0.5 - yc) <= 1.2:
                cv.set(x, y, STEEL["h"] if y + 0.5 < yc - 0.4 else STEEL["b"] if y + 0.5 < yc + 0.8 else STEEL["s"])
    cv.set(6, 5, PLATE_DARK)
    cv.set(5, 4, PLATE_DARK)
    cv.set(7, 5, PLATE_DARK)
    for y in range(9, 14):                                # the black mask below
        half = 5 - (y - 9) // 2 - (1 if y == 13 else 0)
        for x in range(8 - half, 8 + half):
            if cv.get(x, y)[3] == 0:
                cv.set(x, y, MASKC["h"] if x < 6 and y == 9 else MASKC["s"] if x > 9 or y > 11 else MASKC["b"])
    cv.set(7, 9, MASKC["h"])
    cv.set(8, 9, MASKC["h"])
    return cv_outline(cv)


def icon_vest():
    def detail(x, y, ch):
        if ch == "o":
            return None
        if 3 <= y <= 5 and (x <= 3 or x >= 12):
            return NAVY["h"] if y == 3 else NAVY["b"] if y == 4 else GLOVE["b"]   # sleeve, glove
        if y == 4 and x in (2, 13):
            return SPIRAL_RED
        if x in (7, 8) and y >= 3:
            return GREEN["d"]
        if y in (7, 8) and x in (4, 5, 10, 11):
            return POUCH
        if y == 7 and x in (4, 5, 10, 11):
            return GREEN["h"]
        return None
    return G.icon(G.CHEST, {"o": tone(GREEN["d"], -0.6), "h": GREEN["h"], "b": GREEN["b"], "s": GREEN["s"]}, detail)


def icon_pants():
    def detail(x, y, ch):
        if ch == "o":
            return None
        if 5 <= y <= 7 and 4 <= x <= 6:
            return WRAPC if y != 6 else tone(WRAPC, -0.25)
        if y == 4 and x in (3, 4, 5, 6, 7) and False:
            return None
        if y == 2 and ch in "hbs":
            return BELT
        if 8 <= y <= 9 and x in (10, 11):
            return BELT
        return None
    return G.icon(G.LEGS, {"o": tone(NAVY["d"], -0.6), "h": NAVY["h"], "b": NAVY["b"], "s": NAVY["s"]}, detail)


def icon_sandals():
    def detail(x, y, ch):
        if y == 9 and ch in "hbs":
            return SOLE["h"]
        return None
    return G.icon(G.BOOTS, {"o": tone(SOLE["d"], -0.6), "h": SOLE["h"], "b": SOLE["b"], "s": SOLE["s"]}, detail)


ICONS = {"copy_ninja_headband": icon_headband, "copy_ninja_vest": icon_vest,
         "copy_ninja_pants": icon_pants, "copy_ninja_sandals": icon_sandals}


def save():
    l1, l2 = textures()
    l1.save(os.path.join(G.ARMOR_DIR, "copy_ninja_layer_1.png"))
    l2.save(os.path.join(G.ARMOR_DIR, "copy_ninja_layer_2.png"))
    models = os.path.join(G.ASSETS, "models/item")
    icons = {}
    for name, draw in ICONS.items():
        icons[name] = draw()
        icons[name].save(os.path.join(G.ITEM_DIR, name + ".png"))
        with open(os.path.join(models, name + ".json"), "w") as f:
            f.write(json.dumps({"parent": "minecraft:item/generated", "textures": {"layer0": "noirm:item/" + name}}) + "\n")
    print("master wear: wrote 2 armour layers and %d icons" % len(icons))
    return l1, l2, icons


def preview(path, l1, l2, icons):
    looks = G.L.load_looks(G.PARTS_DIR)
    skin = G.L.compose(G.L.decode("copy_ninja:1", looks), looks, G.PARTS_DIR)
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
