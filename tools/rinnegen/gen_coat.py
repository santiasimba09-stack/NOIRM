#!/usr/bin/env python3
"""The wheel coat (docs/WAVE_RINNEGAN_2.md, answers 53 and 85): the one long coat of everybody who wears somebody else's rings, or was
born with them. Charcoal gone violet with age, closed at the side with small black rods, a wheel of thin pale thread on the back; the
lining, the cuffs and one line along the hem are the colour of the path. NOIRM's own design.

Writes, for each of the seven paths:
  textures/models/armor/wheel_coat_<path>_layer_1.png     the body (hd.py)
  textures/models/drape/wheel_coat_<path>.png             the skirt and the sleeves (drape_art.py)
  textures/models/drape/wheel_coat_<path>_collar.png      the collar
and the icon textures/item/wheel_coat.png. Which cloth the item carries: DRAPES in tools/gear/clan_wear.py.

Run: python3 tools/rinnegen/gen_coat.py
"""
import math
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, "..", "gear"))
sys.path.insert(0, os.path.join(HERE, "..", "skingen"))
from pixlib import ARMOR_PARTS as A, hx, tone, mix  # noqa: E402
import clan_wear as C  # noqa: E402
import drape_art as D  # noqa: E402
import gen_gear as G  # noqa: E402
from hd import Layer, paint_hd, pal, in_circle, in_ring, on_polyline  # noqa: E402

PATHS = {"deva": "#b9a4ff", "asura": "#ff7a3c", "animal": "#c8a060", "preta": "#5ad0b0", "human": "#9fd8ff", "naraka": "#e8485a", "outer": "#9be86a"}  # RinnePath
CLOTH = pal("#2d2836", "#3f384c", "#211d29", "#15121b")
THREAD = hx("#a79fb8")
ROD = hx("#0c0a10")


def deep(hex_):
    """The path's colour as old cloth has it: darker and less loud."""
    return mix(hx(hex_), hx("#2a2230"), 0.42)


def wheel(u, v, cx, cy, r):
    """Five rings of thread and a small cross mark between them for each of the six ways."""
    d = math.hypot(u - cx, v - cy)
    for i, at in enumerate((0.16, 0.36, 0.58, 0.80, 1.0)):
        if abs(d - at * r) < (0.075 if i == 4 else 0.055):
            a = math.atan2(v - cy, u - cx)
            return None if (a * (6 + 5 * i) / math.pi + i) % 1 < 0.10 else True  # stitches, not a line
    for k in range(6):
        a = k * math.pi / 3 + math.pi / 6
        if math.hypot(u - cx - math.cos(a) * r * 0.69, v - cy - math.sin(a) * r * 0.69) < 0.13:
            return True
    return None


def body(path):
    lining = pal("#%02x%02x%02x" % tuple(deep(PATHS[path])[:3]))
    l1 = Layer()

    def torso(face, u, v, W, H):
        if face == "bottom":
            return None
        if face == "top":
            return CLOTH["b"]
        if face == "front":
            edge = 5.7 - 0.10 * v
            if abs(u - edge) < 0.13:
                return lining["b"]
            if edge < u < edge + 0.5:
                return CLOTH["s"]
        return CLOTH["b"]

    def arm(face, u, v, W, H):
        if face == "bottom":
            return None
        if v > 11.0:
            return lining["b"]
        return CLOTH["b"] if face != "left" else CLOTH["s"]

    def marks(face, u, v, W, H):
        if face == "back" and wheel(u, v, 4.0, 4.6, 3.1):
            return THREAD
        if face == "front":
            for y in (1.8, 4.2, 6.6, 9.0):  # a short rod through a loop of thread
                if abs(v - y - (u - 5.4) * 0.12) < 0.20 and 4.5 < u < 6.5:
                    return ROD
                if abs(v - y - (u - 5.4) * 0.12) < 0.42 and abs(u - 5.0) < 0.10:
                    return THREAD
        if face in ("front", "back", "left", "right") and 11.35 < v < 11.55:
            return lining["s"]
        return None

    paint_hd(l1, A["body"], torso)
    l1.overlay(A["body"], marks, "final")
    paint_hd(l1, A["arm"], arm)
    return l1.render()


def skirt(path, salt):
    lining = "#%02x%02x%02x" % tuple(deep(PATHS[path])[:3])

    def marks(u, v):
        if abs(v - 0.90) < 0.012:
            return hx(lining)
        for i in range(12):  # small wheels sewn along the hem
            x, y = (u - (i + 0.5) / 12) * 32.0 / 12.0, v - 0.78
            d = math.hypot(x, y)
            if abs(d - 0.062) < 0.010 or d < 0.016 or abs(d - 0.036) < 0.007:
                return THREAD
        return None
    return D.ring("#2d2836", lining, salt, front_edge=lining, folds=9, marks=marks, wear=1.2)


def neck(path, salt):
    lining = "#%02x%02x%02x" % tuple(deep(PATHS[path])[:3])
    return D.ring("#2d2836", lining, salt, w=128, h=32, folds=4, wear=0.4, top_band=(lining, 0.10))


def main():
    for i, path in enumerate(PATHS):
        body(path).save(os.path.join(G.ARMOR_DIR, "wheel_coat_%s_layer_1.png" % path))
        skirt(path, 90 + i).save(os.path.join(C.DRAPE_DIR, "wheel_coat_%s.png" % path))
        neck(path, 110 + i).save(os.path.join(C.DRAPE_DIR, "wheel_coat_%s_collar.png" % path))
    icon = C.M.icon(C.COAT_ICON, C.M.cols(CLOTH, None), lambda x, y, ch: THREAD if ch != "o" and round(math.hypot(x - 7.5, y - 7.5) * 2) in (4, 8) and 4 < y < 12 else
                  deep(PATHS["deva"]) if ch != "o" and (y == 13 or x == 7 and y < 4) else None)
    icon.save(os.path.join(G.ITEM_DIR, "wheel_coat.png"))
    print("wheel coat: %d paths" % len(PATHS))


if __name__ == "__main__":
    main()
