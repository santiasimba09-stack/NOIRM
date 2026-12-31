#!/usr/bin/env python3
"""Art for "science that trains" (docs/WAVE_SCIENCE.md, 0.41.0): our own pixel art, drawn by the code below.

    python3 tools/sciencegen/gen_science.py [--preview docs/screenshots/science-icons.png]

Writes (under src/main/resources/assets/noirm/; seeded, so reruns give the same bytes):
    textures/item/<item>.png                16x16 icons: the gauge, training gear, reagent, notes, formula, 8 drugs
    textures/models/armor/weighted_suit_layer_1.png, blindfold_layer_1.png   worn layers (hd.py, 256x128)
    models/item/*.json

The look: Amado's lab. Off-white enamel panels over gunmetal, cyan chakra light (the same cyan as the
hologram shader), amber and red status lights. (The lab machines went with 0.66.0.)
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


def dream_scroll():
    """The scroll of remembered fights: grey night paper, a moon, ink that runs out of it, a black cord."""
    ic = Icon(331)
    sky, sky_s, pale = rgb("#4a4f6e"), rgb("#2c3049"), rgb("#cfc8ba")
    ic.rect(2, 4, 13, 11, pale)
    ic.rect(2, 4, 13, 7, sky)
    for x in range(2, 14):
        ic.put(x, 4, sky_s)
        if (x * 7) % 5 < 2:
            ic.put(x, 8, sky)
    for x, y in ((8, 5), (9, 5), (8, 6), (9, 6), (7, 6), (10, 5), (8, 7), (9, 7)):  # the moon
        ic.put(x, y, rgb("#f3ead6"))
    for x, y in ((4, 9), (4, 10), (6, 10), (11, 9), (11, 10), (11, 11)):  # somebody standing under it
        ic.put(x, y, rgb("#23202c"))
    ic.rect(1, 3, 2, 12, rgb("#4a2f28"))
    ic.rect(13, 3, 14, 12, rgb("#4a2f28"))
    ic.line(7, 12, 5, 14, rgb("#1c1a22"))
    ic.outline()
    return ic.image()


def blood_paper():
    """A folded medic's slip with one drop on it."""
    ic = Icon(332)
    paper, fold, red, dark = rgb("#eee6d3"), rgb("#cabfa5"), rgb("#a51d22"), rgb("#6c0f16")
    ic.rect(3, 2, 12, 13, paper)
    for y in range(2, 14):
        ic.put(12, y, fold)
        if y in (5, 9):
            for x in range(3, 12):
                ic.put(x, y, mix(paper, fold, 0.5))
    for x, y in ((7, 6), (6, 7), (7, 7), (8, 7), (5, 8), (6, 8), (7, 8), (8, 8), (9, 8), (6, 9), (7, 9), (8, 9), (7, 10), (4, 9), (10, 7)):
        ic.put(x, y, red)
    for x, y in ((7, 8), (8, 8), (7, 9)):
        ic.put(x, y, dark)
    ic.outline()
    return ic.image()


def items():
    return {
        "dream_scroll": dream_scroll(),
        "blood_paper": blood_paper(),
        "mind_seal_scroll": mind_seal_scroll(),
        "chakra_gauge": chakra_gauge(),
        "chakra_drain_band": drain_band(),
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


def write_json(path, obj):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(obj, f, indent=2)
        f.write("\n")


def main():
    icons = items()
    mi = os.path.join(ASSETS, "models/item")
    for name, im in icons.items():
        im.save(os.path.join(ITEM_TEX, name + ".png"))
        write_json(os.path.join(mi, name + ".json"), {"parent": "minecraft:item/generated", "textures": {"layer0": "noirm:item/" + name}})
    worn_layers()
    print("science: wrote %d icons, 2 worn layers" % len(icons))
    if "--preview" in sys.argv:
        out = sys.argv[sys.argv.index("--preview") + 1]
        s = 4
        sheet = Image.new("RGBA", (16 * s * 8 + 9 * 4, 16 * s * 2 + 3 * 4 + 16 * s * 3 + 4 * 3), (46, 48, 54, 255))
        for i, im in enumerate(icons.values()):
            x, y = 4 + (i % 8) * (16 * s + 4), 4 + (i // 8) * (16 * s + 4)
            sheet.alpha_composite(im.resize((16 * s, 16 * s), Image.NEAREST), (x, y))
        sheet.save(out)


if __name__ == "__main__":
    main()
