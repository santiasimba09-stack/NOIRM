#!/usr/bin/env python3
"""Art for "science that trains" (docs/WAVE_SCIENCE.md, 0.41.0): our own pixel art, drawn by the code below.

    python3 tools/sciencegen/gen_science.py [--preview docs/screenshots/science-icons.png]

Writes (under src/main/resources/assets/noirm/; seeded, so reruns give the same bytes):
    textures/item/<item>.png                16x16 icons: the gauge, training gear, reagent, notes, formula, 8 drugs
    textures/models/armor/weighted_suit_layer_1.png, blindfold_layer_1.png   worn layers (hd.py, 256x128)
    textures/block/sci_*.png (+ .mcmeta)    the four lab machines and the simulation's blocks (some animated)
    models/block/*.json, blockstates/*.json, models/item/*.json

The look: Amado's lab. Off-white enamel panels over gunmetal, cyan chakra light (the same cyan as the
hologram shader), amber and red status lights. Glowing parts are full-bright (Forge "forge_data").
The simulation's blocks are dark teal glass with light running through them, animated.
"""
import json
import math
import os
import sys

from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))
sys.path.insert(0, os.path.join(ROOT, "tools", "pillgen"))
sys.path.insert(0, os.path.join(ROOT, "tools", "gear"))
sys.path.insert(0, os.path.join(ROOT, "tools", "skingen"))
import gen_pills as P  # noqa: E402
from gen_pills import Icon, tones, rgb, mix, shade, hsh, INK  # noqa: E402

ASSETS = os.path.join(ROOT, "src/main/resources/assets/noirm")
ITEM_TEX = os.path.join(ASSETS, "textures/item")
BLOCK_TEX = os.path.join(ASSETS, "textures/block")
ARMOR_DIR = os.path.join(ASSETS, "textures/models/armor")

# ---------------------------------------------------------------- palette
CYAN = rgb("#5fe3ff")
CYAN_H = rgb("#d4fbff")
CYAN_D = rgb("#1f8cb4")
CYAN_DD = rgb("#0d3f55")
TEAL_DK = rgb("#06161d")
TEAL = rgb("#0c2a33")
ENAMEL = rgb("#d9dcd8")
ENAMEL_S = rgb("#a9aeac")
ENAMEL_D = rgb("#7d8382")
GUN_H = rgb("#8c95a0")
GUN = rgb("#5b636d")
GUN_S = rgb("#3e444c")
GUN_D = rgb("#262a30")
GUN_DD = rgb("#16191d")
AMBER = rgb("#ffb347")
RED = rgb("#ff4b4b")
RED_D = rgb("#9a1f24")
VIOLET = rgb("#b07aff")
BRASS = rgb("#c9a03a")
GLASS_HI = rgb("#f2fdff")


def clamp(v):
    return max(0, min(255, int(round(v))))


def lit(c, k):
    """Brighter (k > 0, toward white) or darker (k < 0)."""
    if k >= 0:
        return mix(c, (255, 255, 255), min(1.0, k))
    return shade(c, 1 + k)


# ====================================================================== item icons

def chakra_gauge():
    """A round dial in a brass bezel: cyan ticks, a needle swinging into the red, a grip below."""
    ic = Icon(301)
    cx, cy = 8.0, 7.0
    for y in range(16):
        for x in range(16):
            dx, dy = x + 0.5 - cx, y + 0.5 - cy
            d = math.hypot(dx, dy)
            if d <= 6.3:
                if d > 5.0:
                    t = (dx * -0.6 + dy * -0.7) / d
                    ic.put(x, y, P.grit(lit(BRASS, 0.35) if t > 0.3 else BRASS if t > -0.3 else shade(BRASS, 0.62), x, y, 7))
                else:
                    ic.put(x, y, mix(TEAL_DK, TEAL, max(0.0, 1 - d / 5.0)))
    # ticks round the dial, the last ones red
    for i in range(9):
        a = math.radians(210 - i * 30)
        x, y = cx + math.cos(a) * 4.0, cy - math.sin(a) * 4.0
        ic.put(int(x), int(y), RED if i >= 7 else CYAN)
    # the needle, pointing past the top into the high range
    ic.line(8, 7, 11, 3, CYAN_H)
    ic.put(8, 7, AMBER)
    ic.put(7, 7, AMBER)
    # the grip
    ic.rect(6, 12, 9, 13, GUN)
    ic.rect(6, 14, 9, 14, GUN_S)
    ic.outline()
    ic.put(5, 4, GLASS_HI)  # glass glint
    ic.put(4, 5, lit(TEAL, 0.5))
    return ic.image()


def weighted_suit():
    """A charcoal training suit hung with steel weight plates and a weight belt."""
    import gen_gear as G
    charcoal = {"o": (14, 14, 18), "h": (78, 80, 92), "b": (52, 54, 64), "s": (36, 38, 46)}

    def detail(x, y, ch):
        if ch == "o":
            return None
        if y in (8, 9):  # the weight belt
            return GUN_H if y == 8 else GUN_S
        if 3 <= y <= 6 and x in (5, 6, 9, 10):  # chest plates
            return lit(GUN, 0.25) if y == 3 else GUN if y < 6 else GUN_S
        if y in (4, 5) and x in (2, 13):  # arm cuffs
            return GUN_H
        if 10 <= y <= 11 and x in (6, 9):
            return GUN
        return None
    return canvas_to_image(G.icon(G.CHEST, charcoal, detail))


def canvas_to_image(cv):
    img = Image.new("RGBA", (cv.w, cv.h), (0, 0, 0, 0))
    for y in range(cv.h):
        for x in range(cv.w):
            c = cv.get(x, y)
            if c and len(c) >= 3 and (len(c) < 4 or c[3] > 0):
                img.putpixel((x, y), (c[0], c[1], c[2], c[3] if len(c) > 3 else 255))
    return img


def drain_band():
    """A gunmetal wrist band seen at an angle, its seal runes glowing violet."""
    ic = Icon(303)
    cx, cy = 8.0, 8.5
    for y in range(16):
        for x in range(16):
            dx, dy = (x + 0.5 - cx) / 6.6, (y + 0.5 - cy) / 4.6
            outer = dx * dx + dy * dy <= 1.0
            ix, iy = (x + 0.5 - cx) / 4.4, (y + 0.5 - (cy - 1.2)) / 2.5
            inner = ix * ix + iy * iy <= 1.0
            if outer and not inner:
                front = y + 0.5 > cy - 0.6
                base = GUN if front else GUN_S
                if front and abs(y + 0.5 - (cy + 2.6)) < 0.6:
                    base = GUN_H
                ic.put(x, y, P.grit(base, x, y, 9))
    # runes on the front of the band
    for x, y in ((4, 10), (6, 11), (8, 11), (10, 11), (12, 10)):
        ic.put(x, y, VIOLET)
    ic.outline()
    ic.put(8, 12, lit(VIOLET, 0.5))
    # a paper seal tag hanging from the side
    for y in range(11, 15):
        ic.put(13, y, rgb("#e8dec4"))
        ic.put(14, y, rgb("#c9bb98"))
    ic.put(13, 13, RED_D)
    ic.put(14, 15, INK)
    ic.put(13, 15, INK)
    return ic.image()


def blindfold():
    """A loop of black cloth seen at an angle, tied at the side, two tails trailing down."""
    ic = Icon(304)
    cloth = tones("#2e2e38")
    cx, cy = 7.0, 7.5
    for y in range(16):
        for x in range(16):
            dx, dy = (x + 0.5 - cx) / 6.2, (y + 0.5 - cy) / 4.2
            ix, iy = (x + 0.5 - cx) / 4.6, (y + 0.5 - (cy - 0.9)) / 2.4
            if dx * dx + dy * dy <= 1.0 and not ix * ix + iy * iy <= 1.0:
                front = y + 0.5 > cy - 0.4
                t = (1 if y + 0.5 < cy + 1.6 else 2) if front else 3
                ic.put(x, y, P.grit(cloth[t], x, y, 11))
    # the knot on the right and its two tails
    ic.rect(11, 6, 13, 9, cloth[1])
    ic.put(12, 7, cloth[0])
    for i in range(5):
        ic.put(12 + (i + 1) // 3, 10 + i, cloth[2])
        ic.put(14 + i // 4, 9 + i, cloth[3])
    ic.outline()
    ic.put(5, 10, lit(cloth[1], 0.25))  # a fold catching the light
    ic.put(6, 10, lit(cloth[1], 0.15))
    return ic.image()


def lab_reagent():
    """An Erlenmeyer flask of glowing yellow-green reagent with a cork."""
    ic = Icon(305)
    liquid = tones("#b6ff4a")
    glass = (186, 214, 220)
    for y in range(3, 15):
        if y < 7:
            x0, x1 = 6, 9
        else:
            half = 2 + (y - 7) * 0.8
            x0, x1 = int(round(7.5 - half)), int(round(7.5 + half))
        for x in range(x0, x1 + 1):
            if y >= 9:
                t = 0 if (x, y) in ((5, 11), (9, 10)) else 1 if x < 7 else 2 if x < 10 else 3
                ic.put(x, y, liquid[t])
            else:
                ic.put(x, y, glass)
    ic.rect(6, 1, 9, 2, rgb("#9a6b3e"))
    ic.put(6, 1, rgb("#c48c55"))
    ic.outline()
    ic.put(7, 4, GLASS_HI)
    ic.put(7, 5, GLASS_HI)
    ic.put(4, 12, lit(liquid[1], 0.4))
    ic.put(8, 12, lit(liquid[0], 0.3))  # a bubble
    return ic.image()


def drug_notes():
    """A clipboard of lab notes: a capsule sketch and a rising chart."""
    ic = Icon(306)
    ic.rect(3, 2, 12, 14, rgb("#7a5634"))
    ic.rect(4, 3, 11, 13, rgb("#ece6d4"))
    for y in (5, 7, 9):
        for x in range(5, 11):
            if hsh(x, y, 4) > 0.25:
                ic.put(x, y, rgb("#8a8478"))
    ic.line(5, 12, 7, 11, CYAN_D)
    ic.line(7, 11, 8, 12, CYAN_D)
    ic.line(8, 12, 10, 10, CYAN_D)
    ic.put(9, 6, RED)
    ic.put(10, 6, rgb("#ffffff"))
    ic.outline()
    ic.rect(6, 1, 9, 2, GUN_H)
    ic.put(6, 1, GUN)
    ic.put(9, 1, GUN)
    ic.put(7, 0, INK)
    ic.put(8, 0, INK)
    return ic.image()


def overdrive_formula():
    """Kara's formula: a black folder with a red hazard triangle and a stripe."""
    ic = Icon(307)
    ic.rect(4, 2, 12, 13, rgb("#e2dccb"))  # paper behind, peeking out
    ic.rect(2, 4, 11, 14, rgb("#1d1c22"))
    for i in range(10):
        x, y = 2 + i, 13 - i
        if 4 <= y <= 14:
            ic.put(x, y, RED_D)
            if x + 1 <= 11:
                ic.put(x + 1, y, RED_D)
    for y in range(6, 11):
        half = (y - 6) * 0.6
        for x in range(int(round(6.5 - half)), int(round(6.5 + half)) + 1):
            ic.put(x, y, RED)
    ic.put(6, 8, INK)
    ic.put(6, 10, INK)
    ic.outline()
    ic.put(3, 5, rgb("#3a3944"))
    return ic.image()


def syringe(liquid_hex, salt, fill=0.75, band=None, glow=None):
    """A syringe lying diagonally: plunger bottom left, needle top right."""
    ic = Icon(salt)
    liq = tones(liquid_hex)
    glass = (198, 222, 228)
    ax, ay = 1 / math.sqrt(2), -1 / math.sqrt(2)  # along the barrel
    cx, cy = 7.0, 9.0
    for y in range(16):
        for x in range(16):
            px, py = x + 0.5 - cx, y + 0.5 - cy
            s = px * ax + py * ay
            t = px * -ay + py * ax
            if -3.6 <= s <= 3.6 and abs(t) <= 1.55:
                if s <= -3.6 + 7.2 * fill:
                    k = 0 if t < -0.9 else 1 if t < 0 else 2 if t < 0.8 else 3
                    col = liq[k]
                    if band and abs(s - 1.2) < 0.55:
                        col = band
                    ic.put(x, y, col)
                else:
                    ic.put(x, y, glass)
            elif -4.3 <= s < -3.6 and abs(t) <= 2.6:
                ic.put(x, y, GUN_H)  # the finger flange
            elif -6.3 <= s < -4.3 and abs(t) <= 0.6:
                ic.put(x, y, ENAMEL_S)  # the rod
            elif -7.2 <= s < -6.3 and abs(t) <= 1.9:
                ic.put(x, y, ENAMEL)  # the thumb press
            elif 3.6 < s <= 4.6 and abs(t) <= 0.8:
                ic.put(x, y, GUN)  # the hub
    ic.outline()
    # the needle, after the outline so it stays thin and bright
    ic.line(11, 5, 13, 3, rgb("#dfe6ea"))
    ic.put(14, 2, rgb("#9aa4aa"))
    # a glint on the glass
    ic.put(6, 8, GLASS_HI)
    ic.put(8, 6, lit(liq[0], 0.4))
    if glow:
        for p in glow:
            ic.put(p[0], p[1], p[2])
    return ic.image()


def autoinjector(body_hex, window_hex, cap_hex, salt, stripe=None):
    """A thick injector pen: coloured body, a window showing the dose, a cap at the needle end."""
    ic = Icon(salt)
    body = tones(body_hex)
    win = tones(window_hex)
    cap = tones(cap_hex)
    ax, ay = 1 / math.sqrt(2), -1 / math.sqrt(2)
    cx, cy = 7.5, 8.5
    for y in range(16):
        for x in range(16):
            px, py = x + 0.5 - cx, y + 0.5 - cy
            s = px * ax + py * ay
            t = px * -ay + py * ax
            if abs(t) > 2.1 or s < -6.4 or s > 6.4:
                continue
            k = 1 if t < -0.8 else 2 if t < 0.8 else 3
            if s > 3.8:
                col = cap[k]
            elif -0.4 <= s <= 2.6 and abs(t) <= 1.2:
                col = win[0 if t < -0.4 else 2]
            elif stripe and -2.4 <= s <= -1.4:
                col = stripe
            else:
                col = body[k]
            ic.put(x, y, P.grit(col, x, y, salt))
    ic.outline()
    return ic.image()


def vial(liquid_hex, cap_hex, salt, glow=False, label=None):
    """An upright glass vial with a coloured cap and a label band."""
    ic = Icon(salt)
    liq = tones(liquid_hex)
    cap = tones(cap_hex)
    glass = (196, 220, 226)
    for y in range(4, 15):
        for x in range(5, 11):
            if y == 14 and x in (5, 10):
                continue
            if y >= 7:
                k = 0 if x == 6 else 1 if x < 8 else 2 if x < 10 else 3
                ic.put(x, y, liq[k])
            else:
                ic.put(x, y, glass)
    if label:
        for x in range(5, 11):
            ic.put(x, 10, label if x not in (5, 10) else shade(label, 0.7))
            ic.put(x, 11, shade(label, 0.85))
    ic.rect(5, 1, 10, 3, cap[2])
    ic.rect(5, 1, 10, 1, cap[1])
    ic.outline()
    ic.put(6, 5, GLASS_HI)
    ic.put(6, 8, lit(liq[0], 0.5))
    if glow:
        ic.put(8, 12, CYAN_H)
        ic.put(7, 13, lit(liq[0], 0.6))
    return ic.image()


def dropper(liquid_hex, salt):
    """A dropper bottle: a rubber bulb on a slim neck over a square bottle; a drop falling."""
    ic = Icon(salt)
    liq = tones(liquid_hex)
    glass = (200, 224, 230)
    ic.rect(4, 7, 10, 14, glass)
    for y in range(9, 15):
        for x in range(4, 11):
            ic.put(x, y, liq[0 if x == 5 else 1 if x < 8 else 2 if x < 10 else 3])
    ic.rect(6, 5, 8, 6, GUN_H)
    ic.rect(6, 1, 8, 4, rgb("#2b2f3a"))
    ic.put(6, 1, rgb("#454b5c"))
    ic.outline()
    ic.put(5, 8, GLASS_HI)
    # the falling drop, its own outline
    ic.put(12, 4, liq[1])
    ic.put(12, 5, liq[2])
    ic.put(12, 3, INK)
    ic.put(11, 4, INK)
    ic.put(13, 4, INK)
    ic.put(11, 5, INK)
    ic.put(13, 5, INK)
    ic.put(12, 6, INK)
    return ic.image()


def mind_seal_scroll():
    """Taiko's mind seal (S2, the mindscape): a rolled paper scroll, a deep blue seal circle with a spiral, a water-blue cord."""
    ic = Icon(319)
    paper, paper_s = rgb("#efe7d2"), rgb("#c9bd9c")
    ic.rect(2, 4, 13, 11, paper)
    for x in range(2, 14):
        ic.put(x, 11, paper_s)
    ic.rect(1, 3, 2, 12, rgb("#7a5634"))  # the rod ends
    ic.rect(13, 3, 14, 12, rgb("#7a5634"))
    ink = rgb("#1d2a55")
    for a in range(0, 360, 20):  # the seal circle
        r = 2.6
        ic.put(int(round(7.5 + r * math.cos(math.radians(a)))), int(round(7.5 + r * math.sin(math.radians(a)))), ink)
    for i in range(10):  # a spiral in it
        t = i * 0.6
        r = 0.25 * t
        ic.put(int(round(7.5 + r * math.cos(t))), int(round(7.5 + r * math.sin(t))), rgb("#3b63c9"))
    ic.put(7, 7, CYAN)
    ic.line(7, 12, 9, 14, rgb("#4fb8e8"))  # the cord
    ic.put(10, 14, rgb("#2f86b8"))
    ic.outline()
    return ic.image()


def items():
    return {
        "mind_seal_scroll": mind_seal_scroll(),
        "chakra_gauge": chakra_gauge(),
        "weighted_suit": weighted_suit(),
        "chakra_drain_band": drain_band(),
        "blindfold": blindfold(),
        "lab_reagent": lab_reagent(),
        "drug_notes": drug_notes(),
        "overdrive_formula": overdrive_formula(),
        "muscle_stimulant": syringe("#d8333a", 311, fill=0.8, band=rgb("#f4f4f4")),
        "adrenal_booster": autoinjector("#f2a12e", "#ffe08a", "#3b3f48", 312, stripe=rgb("#262a30")),
        "chakra_expander": vial("#3b8cff", "#d9dcd8", 313, glow=True, label=rgb("#f0ede4")),
        "clarity_drops": dropper("#9ff1ff", 314),
        "nerve_tonic": vial("#4fd27a", "#7a5634", 315, label=rgb("#e8dec4")),
        "pain_dampener": syringe("#e6e2f4", 316, fill=0.7, band=rgb("#6b7bd6")),
        "neural_accelerator": syringe("#a35cff", 317, fill=0.85, glow=[(3, 4, CYAN_H), (12, 9, VIOLET), (2, 7, lit(VIOLET, 0.5))]),
        "overdrive_serum": autoinjector("#16151a", "#ff2a3a", "#c4202c", 318, stripe=rgb("#ffcc33")),
    }


# ====================================================================== worn layers (hd.py)

def worn_layers():
    from pixlib import ARMOR_PARTS as A, hx, tone
    from hd import Layer, paint_hd, pal, family, in_rrect, in_circle, on_polyline
    suit = pal("#34363f", "#454853", "#262830", "#15161a")
    plate = pal("#7f8893", "#aab3bd", "#5a626c", "#353a41", mat="metal")
    strap = pal("#3b2f26", "#56463a", "#2a211b", "#16110d", mat="leather")
    cyan = hx("#5fe3ff")
    family([cyan, tone(cyan, 0.5)], "print")
    cloth = pal("#24242c", "#34343f", "#18181e", "#0c0c10")

    l1 = Layer()

    def body(face, u, v, W, H):
        if face == "bottom":
            return None
        if face == "top":
            return suit["h"]
        if 7.4 <= v < 9.0:  # the weight belt: plates on a leather strap
            if face in ("front", "back") and int(u * 1.0) % 2 == 0 and 7.6 <= v < 8.8:
                return plate["b"]
            return strap["b"]
        if face == "front":
            # two columns of chest plates, the dial in the middle
            for x0 in (0.7, 4.9):
                for y0 in (1.6, 3.9):
                    if in_rrect(u, v, x0, y0, x0 + 2.4, y0 + 1.9, 0.3):
                        return plate["h"] if v < y0 + 0.5 else plate["b"]
            if in_circle(u, v, 4.0, 5.9, 0.7):
                return plate["s"]
            # crossed straps
            if abs((u - 4.0) - (v - 6.0) * 0.55) < 0.32 or abs((u - 4.0) + (v - 6.0) * 0.55) < 0.32:
                return strap["b"]
        if face == "back":
            if in_rrect(u, v, 1.4, 1.4, 6.6, 6.6, 0.5):
                return plate["b"] if v > 2.0 else plate["h"]
        if v >= 11.2:
            return suit["s"]
        return suit["b"]

    def body_marks(face, u, v, W, H):
        if face == "front" and in_circle(u, v, 4.0, 5.9, 0.32):
            return cyan  # the weight dial's light
        if face == "front":
            for x0 in (0.7, 4.9):
                for y0 in (1.6, 3.9):
                    for rx, ry in ((x0 + 0.35, y0 + 0.35), (x0 + 2.05, y0 + 0.35)):
                        if in_circle(u, v, rx, ry, 0.16):
                            return plate["d"]
        if face == "back" and in_rrect(u, v, 3.6, 3.2, 4.4, 4.9, 0.2):
            return cyan
        return None

    def arm(face, u, v, W, H):
        if face == "bottom":
            return None
        if face == "top":
            return suit["h"]
        if 7.0 <= v < 10.2:  # forearm weight cuffs
            if 7.3 <= v < 9.9 and face != "left":
                return plate["b"] if v > 7.8 else plate["h"]
            return strap["b"]
        if v >= 11.0:
            return strap["s"]
        return suit["b"] if v > 1.5 else suit["h"]

    paint_hd(l1, A["body"], body)
    l1.overlay(A["body"], body_marks, "final")
    paint_hd(l1, A["arm"], arm)
    l1.save(os.path.join(ARMOR_DIR, "weighted_suit_layer_1.png"))

    bl = Layer()

    def head(face, u, v, W, H):
        if face in ("top", "bottom"):
            return None
        if face == "back":
            if in_rrect(u, v, 3.0, 2.8, 5.0, 5.6, 0.6):
                return tone(cloth["b"], 0.35)  # the knot
            if on_polyline(u, v, [(3.5, 5.4), (3.1, 7.9)], 0.85):
                return cloth["s"]
            if on_polyline(u, v, [(4.5, 5.4), (5.1, 7.6)], 0.8):
                return cloth["b"]
        if 2.9 <= v < 5.3:
            return cloth["b"] if v < 4.9 else cloth["s"]
        return None

    paint_hd(bl, A["head"], head)
    bl.save(os.path.join(ARMOR_DIR, "blindfold_layer_1.png"))


# ====================================================================== block textures

def img(w=16, h=16, c=(0, 0, 0, 0)):
    return Image.new("RGBA", (w, h), c)


def put(im, x, y, c, a=255):
    if 0 <= x < im.width and 0 <= y < im.height:
        im.putpixel((x, y), (c[0], c[1], c[2], a if len(c) < 4 else c[3]))


def fill(im, x0, y0, x1, y1, c, salt=0, grit=0.05, a=255):
    for y in range(y0, y1 + 1):
        for x in range(x0, x1 + 1):
            put(im, x, y, P.grit(c, x, y, salt, grit) if grit else c, a)


def bevel(im, x0, y0, x1, y1, hi, sh):
    for x in range(x0, x1 + 1):
        put(im, x, y0, hi)
        put(im, x, y1, sh)
    for y in range(y0, y1 + 1):
        put(im, x0, y, hi)
        put(im, x1, y, sh)


def rivets(im, pts, c=GUN_H, d=GUN_D):
    for x, y in pts:
        put(im, x, y, c)
        put(im, x + 1, y + 1, d)


def panel(salt=0, enamel=True):
    """An enamel panel in a gunmetal frame: the lab machines' shared skin."""
    im = img()
    fill(im, 0, 0, 15, 15, GUN_S, salt, 0.06)
    if enamel:
        fill(im, 1, 1, 14, 14, ENAMEL, salt + 1, 0.035)
        bevel(im, 1, 1, 14, 14, rgb("#f3f5f2"), ENAMEL_D)
    bevel(im, 0, 0, 15, 15, GUN, GUN_DD)
    return im


def machine_side():
    im = panel(21)
    for y in (5, 10):
        for x in range(2, 14):
            put(im, x, y, ENAMEL_S)
    rivets(im, [(2, 2), (12, 2), (2, 12), (12, 12)])
    return im


def machine_base_top():
    im = img()
    fill(im, 0, 0, 15, 15, GUN_S, 22, 0.07)
    bevel(im, 0, 0, 15, 15, GUN, GUN_DD)
    for i in range(2, 14, 3):  # tread plate
        for j in range(2, 14, 3):
            put(im, i, j, GUN_H)
            put(im, i + 1, j + 1, GUN_D)
    return im


def machine_base_side(light=CYAN):
    im = img()
    fill(im, 0, 0, 15, 15, GUN, 23, 0.06)
    bevel(im, 0, 0, 15, 15, GUN_H, GUN_DD)
    for x in range(2, 14):  # a light strip
        put(im, x, 7, light)
        put(im, x, 8, shade(light, 0.6))
    rivets(im, [(1, 2), (13, 2), (1, 11), (13, 11)])
    return im


def pod_console():
    """The pod's front console: a little screen with a pulse line, two status lights."""
    im = img()
    fill(im, 0, 0, 15, 15, GUN_D, 24, 0.05)
    bevel(im, 0, 0, 15, 15, GUN, GUN_DD)
    fill(im, 2, 2, 13, 9, TEAL_DK, grit=0)
    pulse = [5, 5, 5, 4, 2, 7, 5, 5, 6, 5, 5, 5]
    for i, y in enumerate(pulse):
        put(im, 2 + i, y, CYAN)
    for x in range(2, 14):
        put(im, x, 9, CYAN_DD)
    put(im, 4, 12, AMBER)
    put(im, 7, 12, rgb("#5cff7a"))
    put(im, 10, 12, CYAN)
    return im


def pod_glass_frames():
    """The capsule glass: faint blue, a hex pattern, a scan line sweeping down (16 frames)."""
    frames = []
    for f in range(16):
        im = img()
        for y in range(16):
            for x in range(16):
                a = 70
                c = mix(CYAN_D, CYAN, 0.3)
                # hex-ish cells
                hx_ = (x + (y // 4) % 2 * 2) % 4
                if y % 4 == 0 or hx_ == 0:
                    a = 105
                    c = mix(CYAN_D, CYAN, 0.6)
                d = (y - f) % 16
                if d == 0:
                    a, c = 200, CYAN_H
                elif d == 1:
                    a, c = 140, CYAN
                elif d == 2:
                    a = max(a, 110)
                if x in (0, 15):
                    a, c = 255, GUN
                put(im, x, y, c, a)
        put(im, 2, 2, GLASS_HI, 200)
        put(im, 3, 3, GLASS_HI, 150)
        put(im, 2, 4, GLASS_HI, 120)
        frames.append(im)
    return frames


def pod_core_frames():
    """The data column inside the pod: rising light (8 frames)."""
    frames = []
    for f in range(8):
        im = img()
        for y in range(16):
            for x in range(16):
                band = ((y + f * 2) % 8) / 8.0
                k = 0.35 + 0.65 * (1 - band) ** 2
                c = mix(CYAN_DD, CYAN_H, k)
                if (x + y * 3) % 7 == 0:
                    c = mix(c, (255, 255, 255), 0.4)
                put(im, x, y, c, 255)
        frames.append(im)
    return frames


def pod_cap_top():
    im = img()
    fill(im, 0, 0, 15, 15, GUN_S, 25, 0.06)
    for y in range(16):
        for x in range(16):
            d = math.hypot(x + 0.5 - 8, y + 0.5 - 8)
            if 4.0 <= d < 5.0:
                put(im, x, y, CYAN)
            elif d < 4.0:
                put(im, x, y, GUN_D if (x + y) % 2 else GUN)
            elif 6.2 <= d < 7.0:
                put(im, x, y, GUN_H)
    bevel(im, 0, 0, 15, 15, GUN, GUN_DD)
    return im


def scanner_top():
    """The scanner plate: concentric rings, foot marks, corner lights."""
    im = img()
    fill(im, 0, 0, 15, 15, ENAMEL, 26, 0.035)
    for y in range(16):
        for x in range(16):
            d = math.hypot(x + 0.5 - 8, y + 0.5 - 8)
            if 6.4 <= d < 7.2 or 3.0 <= d < 3.6:
                put(im, x, y, ENAMEL_D)
            elif d < 3.0:
                put(im, x, y, GUN_S)
    for x, y in ((6, 6), (6, 7), (9, 8), (9, 9)):  # foot marks
        put(im, x, y, GUN_D)
    for x, y in ((1, 1), (14, 1), (1, 14), (14, 14)):
        put(im, x, y, CYAN)
    bevel(im, 0, 0, 15, 15, rgb("#f3f5f2"), ENAMEL_D)
    return im


def scanner_ring():
    """The glowing ring laid over the plate (transparent elsewhere)."""
    im = img()
    for y in range(16):
        for x in range(16):
            d = math.hypot(x + 0.5 - 8, y + 0.5 - 8)
            if 4.6 <= d < 5.8:
                put(im, x, y, CYAN if d < 5.3 else CYAN_D)
            elif 1.0 <= d < 1.6:
                put(im, x, y, CYAN_H)
    return im


def scanner_post():
    im = img()
    fill(im, 0, 0, 15, 15, GUN, 27, 0.06)
    for y in range(16):
        put(im, 0, y, GUN_H)
        put(im, 15, y, GUN_DD)
        if y % 4 == 1:
            for x in range(1, 15):
                put(im, x, y, GUN_S)
    for y in range(2, 15, 4):  # light strips
        put(im, 7, y, CYAN)
        put(im, 8, y, CYAN)
    return im


def scanner_beam_frames():
    """A sheet of light that ripples upward (16 frames)."""
    frames = []
    for f in range(16):
        im = img()
        for y in range(16):
            for x in range(16):
                ripple = (math.sin((y + f) * math.pi / 4) + 1) / 2
                edge = min(x, 15 - x)
                a = int(40 + ripple * 60 + (30 if edge < 2 else 0))
                line = (y + f) % 8 == 0
                put(im, x, y, CYAN_H if line else CYAN, min(220, a + (80 if line else 0)))
        frames.append(im)
    return frames


def glow_strip():
    im = img()
    for y in range(16):
        for x in range(16):
            put(im, x, y, CYAN_H if y in (7, 8) else CYAN)
    return im


def reflex_side():
    im = panel(28)
    fill(im, 3, 6, 12, 9, GUN_D, grit=0)
    for x in range(4, 12, 2):  # vents
        put(im, x, 7, GUN_DD)
        put(im, x, 8, GUN_DD)
    put(im, 12, 3, AMBER)
    return im


def reflex_head():
    im = img()
    fill(im, 0, 0, 15, 15, GUN, 29, 0.06)
    bevel(im, 0, 0, 15, 15, GUN_H, GUN_DD)
    for x in range(2, 14):
        put(im, x, 4, GUN_S)
        put(im, x, 11, GUN_S)
    rivets(im, [(2, 2), (12, 2), (2, 12), (12, 12)])
    return im


def reflex_face():
    """The turret's face: an armoured plate, a sensor eye beside the barrel's housing."""
    im = reflex_head()
    fill(im, 3, 3, 12, 12, GUN_D, grit=0)
    bevel(im, 3, 3, 12, 12, GUN_S, GUN_DD)
    return im


def reflex_muzzle():
    im = img()
    fill(im, 0, 0, 15, 15, GUN_H, 30, 0.05)
    for y in range(16):
        for x in range(16):
            d = math.hypot(x + 0.5 - 8, y + 0.5 - 8)
            if d < 4:
                put(im, x, y, rgb("#ff7a2a") if d < 1.6 else GUN_DD)
            elif d < 5.5:
                put(im, x, y, GUN_S)
    bevel(im, 0, 0, 15, 15, rgb("#c0c7cf"), GUN_S)
    return im


def red_light():
    im = img()
    fill(im, 0, 0, 15, 15, RED, grit=0)
    fill(im, 4, 4, 11, 11, rgb("#ffb0b0"), grit=0)
    return im


def press_side():
    im = panel(31)
    for y in range(3, 13):  # a vertical chakra conduit
        put(im, 7, y, CYAN_D if y % 3 else CYAN)
        put(im, 8, y, CYAN_DD)
    rivets(im, [(2, 2), (12, 2), (2, 12), (12, 12)])
    return im


def press_front():
    im = panel(32)
    for y in range(16):
        for x in range(16):
            d = math.hypot(x + 0.5 - 8, y + 0.5 - 7.5)
            if d < 5.4:
                put(im, x, y, TEAL_DK)
    for x in range(4, 12):
        put(im, x, 13, GUN_S)
    put(im, 4, 13, AMBER)
    put(im, 11, 13, CYAN)
    return im


def press_dial():
    """The dial's lit ring, the target band and the needle (transparent elsewhere; full-bright)."""
    im = img()
    for y in range(16):
        for x in range(16):
            dx, dy = x + 0.5 - 8, y + 0.5 - 8
            d = math.hypot(dx, dy)
            ang = math.degrees(math.atan2(-dy, dx))
            if 5.0 <= d < 6.2 and -40 <= ang <= 220:
                inband = 40 <= ang <= 85
                put(im, x, y, rgb("#5cff7a") if inband else CYAN)
    for i in range(5):
        a = math.radians(160 - i * 15)
        put(im, int(8 + math.cos(a) * i), int(8 - math.sin(a) * i), CYAN_H)
    put(im, 7, 7, CYAN_H)
    put(im, 8, 8, CYAN_H)
    return im


def press_top():
    """Two hand plates on the press's top."""
    im = panel(33)
    for x0 in (2, 9):
        fill(im, x0, 3, x0 + 4, 12, GUN_D, grit=0)
        bevel(im, x0, 3, x0 + 4, 12, GUN_S, GUN_DD)
    return im


def press_pads():
    """Glowing hand outlines over the plates (transparent elsewhere)."""
    im = img()
    hand = [
        "..#.#..",
        ".#.#.#.",
        ".#.#.#.",
        ".#####.",
        "#.....#",
        "#.....#",
        ".#...#.",
        "..###..",
    ]
    for x0 in (1, 8):
        for j, row in enumerate(hand):
            for i, ch in enumerate(row):
                if ch == "#":
                    put(im, x0 + i, 4 + j, CYAN)
    return im


def sim_grid_frames():
    """The arena floor: dark teal glass tiles, glowing grid lines that pulse (8 frames, interpolated)."""
    frames = []
    for f in range(8):
        k = (math.sin(f / 8 * 2 * math.pi) + 1) / 2
        im = img()
        for y in range(16):
            for x in range(16):
                c = mix(TEAL_DK, TEAL, 0.5 + 0.5 * hsh(x // 4, y // 4, 3) * 0.6)
                if x in (0, 15) or y in (0, 15):
                    c = mix(CYAN_D, CYAN_H, 0.3 + 0.5 * k)
                elif x in (1, 14) or y in (1, 14):
                    c = mix(c, CYAN_D, 0.35 + 0.2 * k)
                elif x in (7, 8) and y in (7, 8):
                    c = mix(CYAN_D, CYAN, k)
                elif (x == 7 or y == 7) and hsh(x, y, f // 4) > 0.82:
                    c = mix(c, CYAN_D, 0.6)
                put(im, x, y, c)
        frames.append(im)
    return frames


def sim_wall_frames():
    """The arena's edge: a pane of light, a hex lattice drifting up (16 frames)."""
    frames = []
    for f in range(16):
        im = img()
        for y in range(16):
            for x in range(16):
                yy = (y + f) % 16
                col = (x + (yy // 4) % 2 * 2) % 4
                edge = yy % 4 == 0 or col == 0
                a = 150 if edge else 55
                c = CYAN if edge else CYAN_D
                if (yy * 3 + x) % 16 == 0:
                    a, c = 220, CYAN_H
                put(im, x, y, c, a)
        frames.append(im)
    return frames


def sim_cube():
    """A solid block of data: navy glass, bright edges, a faint circuit inside."""
    im = img()
    fill(im, 0, 0, 15, 15, rgb("#0b1d33"), 34, 0.05)
    for x in range(16):
        for y in (0, 15):
            put(im, x, y, CYAN)
            put(im, y, x, CYAN)
    for x in range(1, 15):
        put(im, x, 1, CYAN_DD)
        put(im, 1, x, CYAN_DD)
    path = [(3, 4), (4, 4), (5, 4), (6, 4), (6, 5), (6, 6), (6, 7), (7, 7), (8, 7), (9, 7), (10, 7), (10, 8), (10, 9),
            (10, 10), (11, 10), (12, 10), (4, 11), (5, 11), (6, 11), (7, 11), (7, 12)]
    for x, y in path:
        put(im, x, y, CYAN_D)
    for x, y in ((3, 4), (12, 10), (7, 12), (10, 7)):
        put(im, x, y, CYAN_H)
    return im


def save_anim(name, frames, frametime, interpolate=False):
    w = frames[0].width
    strip = img(w, w * len(frames))
    for i, f in enumerate(frames):
        strip.paste(f, (0, i * w))
    strip.save(os.path.join(BLOCK_TEX, name + ".png"))
    write_json(os.path.join(BLOCK_TEX, name + ".png.mcmeta"), {"animation": {"frametime": frametime, "interpolate": interpolate}})


def block_textures():
    tex = {
        "sci_machine_side": machine_side(), "sci_base_top": machine_base_top(), "sci_base_side": machine_base_side(),
        "sci_pod_console": pod_console(), "sci_pod_cap": pod_cap_top(),
        "sci_scanner_top": scanner_top(), "sci_scanner_ring": scanner_ring(), "sci_scanner_post": scanner_post(),
        "sci_glow": glow_strip(), "sci_reflex_side": reflex_side(), "sci_reflex_head": reflex_head(),
        "sci_reflex_face": reflex_face(), "sci_reflex_muzzle": reflex_muzzle(), "sci_red_light": red_light(),
        "sci_press_side": press_side(), "sci_press_front": press_front(), "sci_press_dial": press_dial(),
        "sci_press_top": press_top(), "sci_press_pads": press_pads(), "sim_cube": sim_cube(),
        "sci_base_side_amber": machine_base_side(AMBER),
    }
    for name, im in tex.items():
        im.save(os.path.join(BLOCK_TEX, name + ".png"))
    save_anim("sci_pod_glass", pod_glass_frames(), 2)
    save_anim("sci_pod_core", pod_core_frames(), 2, True)
    save_anim("sci_scanner_beam", scanner_beam_frames(), 2)
    save_anim("sim_grid", sim_grid_frames(), 5, True)
    save_anim("sim_wall", sim_wall_frames(), 2)
    return tex


# ====================================================================== models

GLOW = {"block_light": 15, "sky_light": 15, "ambient_occlusion": False}


def faces(tex, sides=("north", "east", "south", "west", "up", "down"), uv=None, front=None):
    out = {}
    for s in sides:
        t = tex.get(s, tex.get("all")) if isinstance(tex, dict) else tex
        if t is None:
            continue
        f = {"texture": "#" + t}
        if uv and s in uv:
            f["uv"] = uv[s]
        out[s] = f
    return out


def el(fr, to, fcs, glow=False, shade=True):
    e = {"from": fr, "to": to, "faces": fcs}
    if glow:
        e["forge_data"] = GLOW
        e["shade"] = False
    elif not shade:
        e["shade"] = False
    return e


def gui_display(scale=0.625, y=0):
    return {
        "gui": {"rotation": [30, 225, 0], "translation": [0, y, 0], "scale": [scale, scale, scale]},
        "ground": {"rotation": [0, 0, 0], "translation": [0, 3, 0], "scale": [0.25, 0.25, 0.25]},
        "fixed": {"rotation": [0, 0, 0], "translation": [0, 0, 0], "scale": [0.5, 0.5, 0.5]},
        "thirdperson_righthand": {"rotation": [75, 45, 0], "translation": [0, 2.5, 0], "scale": [0.375, 0.375, 0.375]},
        "firstperson_righthand": {"rotation": [0, 45, 0], "translation": [0, 0, 0], "scale": [0.4, 0.4, 0.4]},
        "firstperson_lefthand": {"rotation": [0, 225, 0], "translation": [0, 0, 0], "scale": [0.4, 0.4, 0.4]},
    }


def T(**kw):
    return {k: "noirm:block/" + v for k, v in kw.items()}


def pod_model():
    sides4 = ("north", "east", "south", "west")
    return {
        "parent": "minecraft:block/block",
        "render_type": "minecraft:translucent",
        "ambientocclusion": False,
        "textures": T(particle="sci_machine_side", base_top="sci_base_top", base_side="sci_base_side", console="sci_pod_console",
                      glass="sci_pod_glass", core="sci_pod_core", cap="sci_pod_cap", steel="sci_machine_side", glow="sci_glow"),
        "display": gui_display(0.5, -2),
        "elements": [
            el([1, 0, 1], [15, 4, 15], {**faces("base_side", sides4), "up": {"texture": "#base_top"}, "down": {"texture": "#base_top"}}),
            el([4.5, 0.5, 0.5], [11.5, 5.5, 1], {"north": {"texture": "#console"}, "east": {"texture": "#steel"}, "west": {"texture": "#steel"},
                                                 "up": {"texture": "#steel"}}, glow=True),
            el([6, 4, 6], [10, 21, 10], faces("core", sides4 + ("up",)), glow=True),
            el([2, 4, 2], [14, 22, 14], faces("glass", sides4), shade=False),
            el([2, 4, 2], [3, 22, 3], faces("steel", sides4)),
            el([13, 4, 2], [14, 22, 3], faces("steel", sides4)),
            el([2, 4, 13], [3, 22, 14], faces("steel", sides4)),
            el([13, 4, 13], [14, 22, 14], faces("steel", sides4)),
            el([1.5, 22, 1.5], [14.5, 24, 14.5], {**faces("steel", sides4, uv={s: [0, 0, 16, 2] for s in sides4}),
                                                  "up": {"texture": "#cap"}, "down": {"texture": "#steel"}}),
            el([1.4, 21.4, 1.4], [14.6, 22, 14.6], faces("glow", sides4, uv={s: [0, 7, 16, 8] for s in sides4}), glow=True),
        ],
    }


def scanner_model():
    sides4 = ("north", "east", "south", "west")
    post = {**faces("post", sides4), "up": {"texture": "#post"}, "down": {"texture": "#post"}}
    return {
        "parent": "minecraft:block/block",
        "render_type": "minecraft:translucent",
        "ambientocclusion": False,
        "textures": T(particle="sci_scanner_top", top="sci_scanner_top", side="sci_base_side", ring="sci_scanner_ring",
                      post="sci_scanner_post", beam="sci_scanner_beam", glow="sci_glow"),
        "display": gui_display(0.42, -3),
        "elements": [
            el([0, 0, 0], [16, 2, 16], {**faces("side", sides4, uv={s: [0, 6, 16, 8] for s in sides4}),
                                        "up": {"texture": "#top"}, "down": {"texture": "#top"}}),
            el([0, 2.05, 0], [16, 2.1, 16], {"up": {"texture": "#ring"}}, glow=True),
            el([0, 2, 13], [2, 30, 15], post),
            el([14, 2, 13], [16, 30, 15], post),
            el([0, 28, 12.5], [16, 31, 15.5], {**faces("post", sides4, uv={s: [0, 0, 16, 3] for s in sides4}),
                                               "up": {"texture": "#post"}, "down": {"texture": "#post"}}),
            el([2, 27.4, 13.5], [14, 28, 14.5], {"down": {"texture": "#glow"}, "north": {"texture": "#glow"}, "south": {"texture": "#glow"}}, glow=True),
            el([2, 2.2, 14], [14, 27.4, 14], {"north": {"texture": "#beam"}, "south": {"texture": "#beam"}}, glow=True),
        ],
    }


def reflex_model():
    sides4 = ("north", "east", "south", "west")
    return {
        "parent": "minecraft:block/block",
        "render_type": "minecraft:cutout",
        "textures": T(particle="sci_reflex_side", base_top="sci_base_top", side="sci_reflex_side", band="sci_base_side_amber",
                      head="sci_reflex_head", face="sci_reflex_face", muzzle="sci_reflex_muzzle", red="sci_red_light", steel="sci_machine_side"),
        "display": gui_display(0.625, 0),
        "elements": [
            el([2, 0, 2], [14, 5, 14], {**faces("side", sides4, uv={s: [0, 0, 16, 7] for s in sides4}),
                                        "up": {"texture": "#base_top"}, "down": {"texture": "#base_top"}}),
            el([2.5, 5, 2.5], [13.5, 6.5, 13.5], {**faces("band", sides4, uv={s: [0, 6, 16, 9] for s in sides4}), "up": {"texture": "#base_top"}}),
            el([4, 6.5, 4], [12, 14, 12], {"north": {"texture": "#face"}, "east": {"texture": "#head"}, "south": {"texture": "#head"},
                                           "west": {"texture": "#head"}, "up": {"texture": "#head"}, "down": {"texture": "#head"}}),
            el([6.5, 8.5, 0.5], [9.5, 11.5, 4], {"north": {"texture": "#muzzle"}, "east": {"texture": "#steel", "uv": [0, 0, 4, 3]},
                                                 "west": {"texture": "#steel", "uv": [0, 0, 4, 3]}, "up": {"texture": "#steel", "uv": [0, 0, 3, 4]},
                                                 "down": {"texture": "#steel", "uv": [0, 0, 3, 4]}}),
            el([10, 12, 3.6], [11.2, 13.2, 4], {"north": {"texture": "#red"}}, glow=True),
            el([4.8, 12, 3.6], [6, 13.2, 4], {"north": {"texture": "#red"}}, glow=True),
        ],
    }


def press_model():
    sides4 = ("north", "east", "south", "west")
    return {
        "parent": "minecraft:block/block",
        "render_type": "minecraft:cutout",
        "textures": T(particle="sci_press_side", base_top="sci_base_top", base_side="sci_base_side", side="sci_press_side",
                      front="sci_press_front", top="sci_press_top", dial="sci_press_dial", pads="sci_press_pads"),
        "display": gui_display(0.625, 0),
        "elements": [
            el([1, 0, 1], [15, 3, 15], {**faces("base_side", sides4, uv={s: [0, 6, 16, 9] for s in sides4}),
                                        "up": {"texture": "#base_top"}, "down": {"texture": "#base_top"}}),
            el([3, 3, 3], [13, 13, 13], {"north": {"texture": "#front"}, "east": {"texture": "#side"}, "south": {"texture": "#side"},
                                         "west": {"texture": "#side"}, "up": {"texture": "#top"}}),
            el([3.5, 3.5, 2.95], [12.5, 12.5, 2.95], {"north": {"texture": "#dial"}}, glow=True),
            el([3, 13.02, 3], [13, 13.02, 13], {"up": {"texture": "#pads"}}, glow=True),
        ],
    }


def facing_states(model):
    return {"variants": {"facing=%s" % f: ({"model": model, "y": y} if y else {"model": model})
                         for f, y in (("north", 0), ("east", 90), ("south", 180), ("west", 270))}}


def write_json(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(obj, f, indent=2)
        f.write("\n")


def models():
    mb = os.path.join(ASSETS, "models/block")
    bs = os.path.join(ASSETS, "blockstates")
    mi = os.path.join(ASSETS, "models/item")
    machines = {"simulator_pod": pod_model(), "body_scanner": scanner_model(), "reflex_trainer": reflex_model(), "chakra_press": press_model()}
    for name, m in machines.items():
        write_json(os.path.join(mb, name + ".json"), m)
        write_json(os.path.join(bs, name + ".json"), facing_states("noirm:block/" + name))
        write_json(os.path.join(mi, name + ".json"), {"parent": "noirm:block/" + name})
    write_json(os.path.join(mb, "sim_grid.json"), {"parent": "minecraft:block/cube_all", "textures": {"all": "noirm:block/sim_grid"}})
    write_json(os.path.join(mb, "sim_cube.json"), {"parent": "minecraft:block/cube_all", "textures": {"all": "noirm:block/sim_cube"}})
    write_json(os.path.join(mb, "sim_wall.json"), {"parent": "minecraft:block/cube_all", "render_type": "minecraft:translucent",
                                                   "textures": {"all": "noirm:block/sim_wall"}})
    for name in ("sim_grid", "sim_cube", "sim_wall"):
        write_json(os.path.join(bs, name + ".json"), {"variants": {"": {"model": "noirm:block/" + name}}})
        write_json(os.path.join(mi, name + ".json"), {"parent": "noirm:block/" + name})


def main():
    icons = items()
    mi = os.path.join(ASSETS, "models/item")
    for name, im in icons.items():
        im.save(os.path.join(ITEM_TEX, name + ".png"))
        write_json(os.path.join(mi, name + ".json"), {"parent": "minecraft:item/generated", "textures": {"layer0": "noirm:item/" + name}})
    worn_layers()
    tex = block_textures()
    models()
    print("science: wrote %d icons, 2 worn layers, %d block textures + 5 animated, 7 blocks" % (len(icons), len(tex)))
    if "--preview" in sys.argv:
        out = sys.argv[sys.argv.index("--preview") + 1]
        s = 4
        sheet = Image.new("RGBA", (16 * s * 8 + 9 * 4, 16 * s * 2 + 3 * 4 + 16 * s * 3 + 4 * 3), (46, 48, 54, 255))
        for i, im in enumerate(icons.values()):
            x, y = 4 + (i % 8) * (16 * s + 4), 4 + (i // 8) * (16 * s + 4)
            sheet.alpha_composite(im.resize((16 * s, 16 * s), Image.NEAREST), (x, y))
        allt = list(tex.values())
        for i, im in enumerate(allt[:24]):
            x, y = 4 + (i % 8) * (16 * s + 4), 2 * (16 * s + 4) + 4 + (i // 8) * (16 * s + 4)
            sheet.alpha_composite(im.resize((16 * s, 16 * s), Image.NEAREST), (x, y))
        sheet.save(out)


if __name__ == "__main__":
    main()
