#!/usr/bin/env python3
"""The star armour as it is worn (0.58.0): sky iron with its crossed bands, violet silk under it, and rings cut into it that are
still hot. Run from the repository root:

    python3 tools/gear/star_wear.py [--preview out.png]

Writes textures/models/armor/star_layer_1.png and _2.png, and beside each a ``_glow`` one that StarWearLayer draws at full
brightness. The icons, the tools and the blocks come from tools/weapongen/gen_star.py.
"""
import math
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)
sys.path.insert(0, os.path.join(HERE, "..", "skingen"))
sys.path.insert(0, os.path.join(HERE, "..", "weapongen"))
from pixlib import Canvas, ARMOR_PARTS as A, faces, hx, tone, mix  # noqa: E402
import gen_gear as G  # noqa: E402
from hd import Layer, paint_hd, pal, family, SCALE, BASE_W, BASE_H, in_circle, in_poly, on_polyline, side  # noqa: E402
from gen_star import bands  # noqa: E402

STAR = pal("#30355a", "#7f8abf", "#1d2039", "#0d0e1b", mat="metal")
LIT = mix(STAR["b"], STAR["h"], 0.45)
LOW = mix(STAR["b"], STAR["s"], 0.55)
family([LIT, LOW], "metal")
SILK = pal("#2b2540", "#443b62", "#1c182c", "#0f0d19")
BRASS = pal("#b98d45", "#eed08a", "#7f5c26", "#43300f", mat="metal")
CORD = pal("#5d4a86", "#8b76b8", "#3f3160", "#241b3a", mat="rope")
SEAM = hx("#0d0d1a")
HOT, WARM, EMBER, COOL = hx("#fffbe4"), hx("#ffd27e"), hx("#ff9a3c"), hx("#c04a1c")


def layer():
    cv = Layer()
    cv.fold, cv.stitches, cv.wear = 0.5, False, 0.35
    return cv


def crystal(boxes, where):
    """The crossed bands over the bare metal (after the shading), as a thin film: {@code where} says which places are metal."""
    def f(face, u, v, W, H):
        c = where(face, u, v, W, H)
        if c is None or c not in (STAR["b"], STAR["h"], STAR["s"], LIT, LOW):
            return None
        shift = {"front": 0, "back": 31, "left": 13, "right": 47, "top": 71, "bottom": 5}[face]
        b = bands(u * 1.15 + shift, v * 1.15 + shift * 0.6, 21, 0.95)
        return mix(c, STAR["h"], 0.34) if b >= 1 else mix(c, STAR["h"], 0.1) if b > 0 else None
    return f


def ring(u, v, cx, cy, r, w=0.12):
    """How hot it is here, for a ring round a point: None, or a colour."""
    d = abs(math.hypot(u - cx, v - cy) - r)
    return HOT if d < w * 0.5 else WARM if d < w else EMBER if d < w * 1.55 else COOL if d < w * 2.1 else None


def line(u, v, pts, w=0.1):
    return HOT if on_polyline(u, v, pts, w) else WARM if on_polyline(u, v, pts, w * 2) else EMBER if on_polyline(u, v, pts, w * 3.2) else None


def first(*heat):
    order = (HOT, WARM, EMBER, COOL)
    got = [h for h in heat if h is not None]
    return min(got, key=order.index) if got else None


def lames(v, v0, rows, h):
    """Overlapping plates, one over the other: which tone at this height."""
    r = v - v0
    i = math.floor(r / h)
    if r < 0 or i >= rows:
        return None
    k = r / h - i
    return STAR["h"] if k < 0.12 else LIT if k < 0.34 else STAR["b"] if k < 0.76 else LOW if k < 0.92 else SEAM


# ---------------------------------------------------------------- the chest: an eye in front, the wheel behind

def chest():
    def body(face, u, v, W, H):
        if face == "bottom":
            return None
        if face == "top":
            return LIT if 0.9 < u < W - 0.9 else STAR["b"]
        if v < 0.7:
            return SILK["b"]
        if v < 7.2:
            if face in ("front", "back"):
                d = math.hypot(u - 4, v - 3.15)
                if d < 0.75:
                    return STAR["h"]
                if abs(d - 1.3) < 0.09 or abs(d - 2.4) < 0.09:
                    return SEAM  # the rings are cut deep
                if d < 1.3:
                    return LIT
                if d < 2.4:
                    a = (math.atan2(v - 3.15, u - 4) + math.pi) / (math.pi / 4)
                    return SEAM if abs(a - round(a)) * d < 0.1 and d > 1.4 else STAR["b"] if math.floor(a) % 2 else LIT
                # the plate round it, raised at the collar bones, drawn in at the ribs
                if v < 1.15:
                    return STAR["h"]
                if abs(u - 4) > 3.72:
                    return SEAM
                return LOW if v > 5.8 else STAR["b"]
            return lames(v, 0.7, 4, 1.63)
        if v < 7.9:
            return BRASS["b"] if abs(v - 7.55) < 0.16 else STAR["s"]
        if v < 11.0:
            return lames(v, 7.9, 3, 1.04)
        if v < 11.7:
            return CORD["b"]
        return SILK["s"]

    def marks(face, u, v, W, H):
        if face in ("top", "bottom"):
            return None
        if face in ("front", "back"):
            for x, y in ((0.75, 1.3), (7.25, 1.3), (0.75, 5.3), (7.25, 5.3)):
                if in_circle(u, v, x, y, 0.2):
                    return BRASS["h"] if u - x + v - y < 0 else BRASS["s"]
        if face == "front" and 11.0 <= v < 12 and in_circle(u, v, 4, 11.4, 0.55):
            return BRASS["h"] if in_circle(u, v, 3.9, 11.25, 0.3) else BRASS["b"]
        return None

    def arm(face, u, v, W, H):
        if face == "bottom":
            return None
        if face == "top":
            return LIT
        if v < 4.4:
            if face == "left" and v > 2.6:
                return SILK["b"]
            return lames(v, 0.0, 3, 1.47)
        if v < 6.4:
            return SILK["b"] if (v * 2) % 1 > 0.3 else SILK["s"]
        if v < 10.4:  # the bracer
            if v < 6.8 or v > 10.0:
                return BRASS["b"] if abs(v - (6.6 if v < 8 else 10.2)) < 0.14 else STAR["s"]
            return LIT if face == "right" and abs(u - W / 2) < 1.0 else STAR["b"]
        if v < 11.3:
            return CORD["s"] if face == "left" else STAR["b"]  # the plate over the back of the hand
        return None

    def body_hot(face, u, v, W, H):
        if face == "front":
            return first(ring(u, v, 4, 3.15, 0.0, 0.26), ring(u, v, 4, 3.15, 1.3, 0.11), ring(u, v, 4, 3.15, 2.4, 0.11))
        if face == "back":
            d = math.hypot(u - 4, v - 3.15)
            a = (math.atan2(v - 3.15, u - 4) + math.pi) / (math.pi / 4)
            spoke = abs(a - round(a)) * d * 0.8
            return first(ring(u, v, 4, 3.15, 2.4, 0.13), ring(u, v, 4, 3.15, 1.3, 0.09), HOT if spoke < 0.05 and 1.4 < d < 2.3 else WARM if spoke < 0.11 and 1.4 < d < 2.3 else None)
        if face in ("left", "right") and 0.7 < v < 7.2 and abs(((v - 0.7) / 1.63) % 1 - 0.95) < 0.045:
            return EMBER if abs(u - W / 2) < 1.2 else COOL
        return None

    def arm_hot(face, u, v, W, H):
        if face == "right":  # outward
            return first(ring(u, v, W / 2, 2.2, 1.15, 0.11), ring(u, v, W / 2, 2.2, 0.0, 0.18), line(u, v, [(W / 2, 7.1), (W / 2, 9.8)], 0.09))
        if face in ("front", "back"):
            return first(ring(u, v, W / 2, 8.4, 0.75, 0.1), None)
        return None

    cv = layer()
    paint_hd(cv, A["body"], body)
    cv.overlay(A["body"], crystal(A["body"], body), "final")
    cv.overlay(A["body"], marks, "final")
    paint_hd(cv, A["arm"], arm)
    cv.overlay(A["arm"], crystal(A["arm"], arm), "final")
    return cv, [(A["body"], body_hot), (A["arm"], arm_hot)]


# ---------------------------------------------------------------- the helmet: open in front, a ring over the brow

def helmet():
    def hat(face, u, v, W, H):
        if face == "bottom":
            return None
        if face == "top":
            d = math.hypot(u - 4, v - 4)
            if abs(d - 1.3) < 0.1 or abs(d - 2.9) < 0.1:
                return SEAM
            a = (math.atan2(v - 4, u - 4) + math.pi) / (math.pi / 4)
            return SEAM if d > 1.4 and abs(a - round(a)) * d < 0.1 else STAR["h"] if d < 1.2 else LIT if math.floor(a) % 2 else STAR["b"]
        if face == "front":
            # it comes down in a point between the eyes and round the cheeks
            brow = 2.7 - 0.55 * abs(math.cos((u - 4) / 4 * math.pi / 2)) * 0 + (0.9 if abs(u - 4) < 0.5 else 0.45 if abs(u - 4) < 1.1 else 0)
            if v < brow:
                return STAR["h"] if v > brow - 0.35 else LIT if abs(u - 4) < 1.5 else STAR["b"]
            cheek = 1.15 - 0.3 * max(0.0, (4.6 - v)) if v < 4.6 else 1.15 + 0.32 * (v - 4.6)
            if v < 7.6 and (u < cheek or u > 8 - cheek):
                return STAR["b"] if v < 7.2 else BRASS["b"]
            return None
        if face == "back":
            return STAR["b"] if v < 3.2 else lames(v, 3.2, 3, 1.5)
        s = side(face, u, W)  # 0 behind, 8 in front
        if v < 3.0:
            return STAR["b"] if v < 2.7 else BRASS["b"]
        if s < 3.4:
            return lames(v, 3.0, 3, 1.55)
        return LIT if s > 5.6 and v < 7.2 else STAR["b"] if v < 7.6 else None

    def hot(face, u, v, W, H):
        if face == "front":
            return first(ring(u, v, 4, 1.3, 0.85, 0.12), ring(u, v, 4, 1.3, 0.0, 0.2)) if v < 2.9 else None
        if face == "top":
            return first(ring(u, v, 4, 4, 1.3, 0.1), ring(u, v, 4, 4, 2.9, 0.1))
        if face in ("left", "right"):
            s = side(face, u, W)
            return first(ring(s, v, 4.6, 4.6, 1.0, 0.11), ring(s, v, 4.6, 4.6, 0.0, 0.16))
        if face == "back" and v > 3.2 and abs(((v - 3.2) / 1.5) % 1 - 0.95) < 0.05:
            return EMBER if abs(u - 4) < 1.6 and v > 5.8 else None
        return None

    cv = layer()
    paint_hd(cv, A["hat"], hat)
    cv.overlay(A["hat"], crystal(A["hat"], hat), "final")
    return cv, [(A["hat"], hot)]


# ---------------------------------------------------------------- feet and legs

def boots():
    def leg(face, u, v, W, H):
        if face == "top":
            return None
        if face == "bottom":
            return STAR["s"]
        if v < 5.6 or v < 6.6 and abs(u - W / 2) > 1.3:
            return None
        if v < 9.8:
            if face == "front":
                return STAR["h"] if abs(u - W / 2) < 0.3 else LIT if u < W / 2 else STAR["b"]
            return STAR["b"] if v < 9.4 else LOW
        if v < 10.3:
            return BRASS["b"]
        return lames(v, 10.3, 2, 0.86)

    def hot(face, u, v, W, H):
        if face == "front" and v < 9.8:
            return first(ring(u, v, W / 2, 7.4, 0.95, 0.11), ring(u, v, W / 2, 7.4, 0.0, 0.17))
        if face == "back" and 7.0 < v < 9.4:
            return line(u, v, [(W / 2, 7.2), (W / 2, 9.2)], 0.08)
        return None

    cv = layer()
    paint_hd(cv, A["leg"], leg)
    cv.overlay(A["leg"], crystal(A["leg"], leg), "final")
    return cv, [(A["leg"], hot)]


def leggings():
    def body(face, u, v, W, H):
        if face in ("top", "bottom") or v < 9.0:
            return None
        if v < 9.7:
            return BRASS["b"] if abs(v - 9.35) < 0.15 else STAR["s"]
        return lames(v, 9.7, 2, 1.15)

    def leg(face, u, v, W, H):
        if face == "bottom":
            return None
        if face == "top":
            return STAR["b"]
        if v < 4.5 and face != "left":
            return lames(v, 0.0, 3, 1.5)
        if v < 5.0:
            return SILK["b"]
        if v < 7.4 and face in ("front", "right"):  # the knee
            d = math.hypot((u - W / 2), v - 6.2) if face == "front" else 9
            return STAR["h"] if d < 0.5 else LIT if d < 1.2 else STAR["b"]
        return SILK["b"] if (v * 1.7) % 1 > 0.24 else SILK["s"]

    def leg_hot(face, u, v, W, H):
        if face == "right":  # outward, on the thigh
            return first(ring(u, v, W / 2, 2.6, 0.95, 0.11), ring(u, v, W / 2, 2.6, 0.0, 0.17))
        if face == "front" and v < 4.4:
            return line(u, v, [(W / 2, 1.0), (W / 2, 3.9)], 0.07)
        return None

    cv = layer()
    paint_hd(cv, A["body"], body)
    paint_hd(cv, A["leg"], leg)
    cv.overlay(A["body"], crystal(A["body"], body), "final")
    cv.overlay(A["leg"], crystal(A["leg"], leg), "final")
    return cv, [(A["leg"], leg_hot)]


def glow(parts):
    out = Canvas(BASE_W * SCALE, BASE_H * SCALE)
    for box, fn in parts:
        for face, (fx, fy, fw, fh) in faces(box).items():
            for y in range(fh * SCALE):
                for x in range(fw * SCALE):
                    c = fn(face, (x + 0.5) / SCALE, (y + 0.5) / SCALE, fw, fh)
                    if c is not None:
                        out.set(fx * SCALE + x, fy * SCALE + y, tuple(int(t) for t in c[:3]) + (255,))
    return out


def merge(a, b):
    out = Canvas(BASE_W * SCALE, BASE_H * SCALE)
    for cv in (a, b):
        for y in range(BASE_H * SCALE):
            for x in range(BASE_W * SCALE):
                c = cv.get(x, y)
                if c[3]:
                    out.set(x, y, c)
    return out


def main():
    (head, head_hot), (chest_, chest_hot), (feet, feet_hot), (legs, legs_hot) = helmet(), chest(), boots(), leggings()
    one = merge(merge(head.render(), chest_.render()), feet.render())
    lit = glow(head_hot + chest_hot + feet_hot)
    two, lit2 = legs.render(), glow(legs_hot)
    # nothing shines where there is no metal
    for cv, base in ((lit, one), (lit2, two)):
        for y in range(BASE_H * SCALE):
            for x in range(BASE_W * SCALE):
                if cv.get(x, y)[3] and not base.get(x, y)[3]:
                    cv.set(x, y, (0, 0, 0, 0))
    for name, cv in (("star_layer_1", one), ("star_layer_1_glow", lit), ("star_layer_2", two), ("star_layer_2_glow", lit2)):
        cv.save(os.path.join(G.ARMOR_DIR, name + ".png"))
    print("star armour: 4 textures")
    if "--preview" in sys.argv:
        out = sys.argv[sys.argv.index("--preview") + 1]
        looks = G.L.load_looks(G.PARTS_DIR)
        skin = G.L.compose(G.L.decode("generic:3a7f00c9b2", looks), looks, G.PARTS_DIR)
        a, b = merge(one, lit), merge(two, lit2)
        s = 12
        sheet = Canvas(16 * s * 2 + 60, 32 * s + 20, (46, 48, 54, 255))
        worn = {"chest": a, "legs": b, "feet": a, "head": a}
        G.doll(sheet, skin, worn, 10, 10, s, "front")
        G.doll(sheet, skin, worn, 16 * s + 40, 10, s, "back")
        sheet.save(out)


if __name__ == "__main__":
    main()
