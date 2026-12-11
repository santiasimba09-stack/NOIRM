#!/usr/bin/env python3
"""The beast cloak's overlays for NOIRM (docs/WAVE_UNIQUE_RUNS.md wave 4), in HD (hdskin.SCALE x the 64x64 layout),
our own art.

Writes src/main/resources/assets/noirm/textures/entity/cloak/:
    skeleton.png      Version 2: the white skeleton seen through the dark cloak (skull with empty sockets and teeth,
                      ribs, spine, shoulder blades, pelvis, limb bones, knuckles). Drawn additively, so black = nothing.
    burn_<1-3>.png    The burns version 2 leaves on the skin (raw red, blistered, charred at the edges), spreading from
                      the hands and face (1) to the limbs and chest (2) to nearly everything (3); scorched clothes on
                      the outer layer.
    marks.png         Full mode's black seal marks: a ring of magatama at the collar, the spiral on the belly and the
                      back, lines down the arms and legs with bands at the wrists and knees.
    seal.png          The seal on the belly (a 128 px decal, not a skin): a spiral in a ring with eight trigram ticks,
                      warm white on black (drawn additively, glowing when the beast stirs).
    white.png         A plain white skin for the full-mode body glow (tinted by the beast's colour in game).

client/vfx/CloakLayer draws them. Run from the repo root:  python3 tools/skingen/gen_cloak.py
"""
import math
import os
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import anatomy as A  # noqa: E402
from hdskin import Part, paint, ell, box_cov, stroke, vnoise, grain, hx, SCALE  # noqa: E402

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
OUT = os.path.join(ROOT, "src/main/resources/assets/noirm/textures/entity/cloak")

BONE = np.array(hx("#f6f1e4"), np.float32)
BONE_SHADE = np.array(hx("#bdb4a0"), np.float32)
RAW = np.array(hx("#a8302a"), np.float32)
RAW_LIGHT = np.array(hx("#d8644a"), np.float32)
BLISTER = np.array(hx("#efb08c"), np.float32)
CHAR = np.array(hx("#2a120c"), np.float32)
SCORCH = np.array(hx("#1c1410"), np.float32)
INK = np.array(hx("#0b0606"), np.float32)

BASE = ("head", "body", "rarm", "larm", "rleg", "lleg")
OUTER = {"hat": "head", "jacket": "body", "rsleeve": "rarm", "lsleeve": "larm", "rpants": "rleg", "lpants": "lleg"}
LIMBS = ("rarm", "larm", "rleg", "lleg")


def put(rgb, a, cov, colour):
    cov = np.asarray(cov, np.float32)
    rgb = np.where((cov > 0.5)[..., None], colour, rgb)
    return rgb, np.maximum(a, cov)


def blank(f):
    return np.zeros(f.X.shape + (3,), np.float32), f.zeros()


# ---------------------------------------------------------------------------
# The skeleton
# ---------------------------------------------------------------------------

def bone_bar(f, x, y0, y1, w, knob=0.0):
    """A long bone down a limb face: a bar with knobby ends."""
    cov = box_cov(f, x - w / 2, y0 + w * 0.3, x + w / 2, y1 - w * 0.3)
    if knob > 0:
        cov = np.maximum(cov, ell(f, x, y0 + knob * 0.6, w * 0.5 + knob * 0.35, knob * 0.7))
        cov = np.maximum(cov, ell(f, x, y1 - knob * 0.6, w * 0.5 + knob * 0.35, knob * 0.7))
    return cov


def skull(f):
    rgb, a = blank(f)
    if f.name == "front":
        X, Y = f.X, f.Y
        face = ell(f, 4, 3.6, 3.7, 3.9)
        jaw = box_cov(f, 1.6, 5.6, 6.4, 7.8)
        cov = np.maximum(face, jaw)
        rgb, a = put(rgb, a, cov, BONE)
        # shading down the cheekbones
        shade = cov * (np.abs(X - 4) > 2.4) * (Y > 4)
        rgb = np.where((shade > 0.5)[..., None], BONE_SHADE, rgb)
        # empty sockets, the nose hole, the gaps between the teeth (cut out: additive black = the cloak shows)
        holes = np.maximum.reduce([ell(f, 2.6, 3.7, 1.15, 1.0), ell(f, 5.4, 3.7, 1.15, 1.0),
                                   stroke(f, [(3.6, 5.4), (4.0, 4.6), (4.4, 5.4)], 0.55)])
        teeth_gaps = (box_cov(f, 1.8, 6.6, 6.2, 7.0) * (np.mod(X * 1.6, 1.0) < 0.22))
        a = a * (1 - np.clip(holes + teeth_gaps, 0, 1))
        brow = stroke(f, [(1.2, 2.5), (2.6, 2.3), (3.8, 2.6)], 0.3) + stroke(f, [(4.2, 2.6), (5.4, 2.3), (6.8, 2.5)], 0.3)
        rgb = np.where((np.clip(brow, 0, 1) > 0.5)[..., None], BONE_SHADE, rgb)
    elif f.name in ("top", "back", "right", "left"):
        cov = f.full(1.0) * (vnoise(f.X * 1.3, f.Y * 1.3, 7) > 0.08)
        rgb, a = put(rgb, a, cov, BONE)
        suture = np.abs(vnoise(f.X * 0.9 + 2, f.Y * 0.9, 9) - 0.5) < 0.035
        rgb = np.where(suture[..., None], BONE_SHADE, rgb)
        if f.name in ("right", "left"):
            a = a * (1 - ell(f, 4.2, 4.6, 0.9, 0.7))  # the ear hole
    return rgb, a


def torso_bones(f):
    rgb, a = blank(f)
    X, Y = f.X, f.Y
    if f.name == "front":
        cov = box_cov(f, 3.5, 0.8, 4.5, 7.2)                                   # sternum
        cov = np.maximum(cov, stroke(f, [(0.4, 0.6), (2.0, 0.9), (3.6, 0.7)], 0.55))  # clavicles
        cov = np.maximum(cov, stroke(f, [(4.4, 0.7), (6.0, 0.9), (7.6, 0.6)], 0.55))
        for i, y in enumerate((1.9, 3.2, 4.5, 5.8)):                         # ribs, curving down to the sides
            w = 0.5 if i < 3 else 0.42
            cov = np.maximum(cov, stroke(f, [(3.6, y), (2.0, y + 0.25), (0.6, y + 0.9)], w))
            cov = np.maximum(cov, stroke(f, [(4.4, y), (6.0, y + 0.25), (7.4, y + 0.9)], w))
        cov = np.maximum(cov, box_cov(f, 3.65, 7.2, 4.35, 9.2) * (np.mod(Y * 2.2, 1.0) > 0.25))  # lower spine
        pelvis = np.maximum(ell(f, 2.3, 10.3, 1.9, 1.5), ell(f, 5.7, 10.3, 1.9, 1.5))
        pelvis = pelvis * (1 - ell(f, 4, 11.2, 1.3, 1.1))
        cov = np.maximum(cov, pelvis)
        rgb, a = put(rgb, a, cov, BONE)
        rgb = np.where(((pelvis > 0.5) & (Y > 10.6))[..., None], BONE_SHADE, rgb)
    elif f.name == "back":
        vert = box_cov(f, 3.4, 0.2, 4.6, 11.8) * (np.mod(Y * 1.6, 1.0) > 0.22)  # vertebrae
        blades = np.maximum(stroke(f, [(1.0, 1.0), (3.0, 1.2), (1.6, 5.0)], 1.3, 0.5),
                            stroke(f, [(7.0, 1.0), (5.0, 1.2), (6.4, 5.0)], 1.3, 0.5))
        cov = np.maximum(vert, blades)
        for y in (6.0, 7.2):
            cov = np.maximum(cov, stroke(f, [(3.5, y), (1.8, y + 0.3), (0.4, y + 0.8)], 0.45))
            cov = np.maximum(cov, stroke(f, [(4.5, y), (6.2, y + 0.3), (7.6, y + 0.8)], 0.45))
        cov = np.maximum(cov, np.maximum(ell(f, 2.2, 10.6, 1.8, 1.3), ell(f, 5.8, 10.6, 1.8, 1.3)))
        rgb, a = put(rgb, a, cov, BONE)
    elif f.name in ("right", "left"):
        cov = np.zeros_like(X)
        for y in (1.9, 3.2, 4.5, 5.8, 7.0):
            cov = np.maximum(cov, stroke(f, [(0.2, y + 0.6), (2.0, y + 0.9), (3.8, y + 0.7)], 0.45))
        cov = np.maximum(cov, ell(f, 2.0, 10.4, 1.6, 1.2))
        rgb, a = put(rgb, a, cov, BONE)
    return rgb, a


def limb_bones(f, leg):
    rgb, a = blank(f)
    if f.name in ("top", "bottom"):
        if f.name == "bottom" and not leg:
            cov = np.maximum.reduce([box_cov(f, 0.4 + i * 0.85, 0.6, 0.85 + i * 0.85, 3.4) for i in range(4)])
            return put(rgb, a, cov, BONE)
        return put(rgb, a, ell(f, f.W / 2, f.H / 2, f.W * 0.32, f.H * 0.32), BONE)
    W = f.W
    upper = bone_bar(f, W / 2, 0.0, 6.0, 1.9 if leg else 1.5, knob=1.0)
    if f.name in ("front", "back"):
        lower = np.maximum(bone_bar(f, W / 2 - 0.65, 6.3, 12.0 if leg else 10.8, 0.75, knob=0.5),
                           bone_bar(f, W / 2 + 0.65, 6.3, 12.0 if leg else 10.8, 0.65, knob=0.5))
    else:
        lower = bone_bar(f, W / 2, 6.3, 12.0 if leg else 10.8, 1.1, knob=0.6)
    cov = np.maximum(upper, lower)
    if leg and f.name == "front":
        cov = np.maximum(cov, ell(f, W / 2, 6.1, 1.2, 0.85))   # the kneecap
    if not leg:
        knuckles = np.maximum.reduce([ell(f, 0.5 + i * 1.0, 11.4, 0.36, 0.5) for i in range(4)])
        cov = np.maximum(cov, knuckles * (1 if f.name in ("front", "back") else 0))
    rgb, a = put(rgb, a, cov, BONE)
    edge = cov * (np.abs(f.X - W / 2) > (0.75 if not leg else 0.9))
    rgb = np.where((edge > 0.5)[..., None], BONE_SHADE, rgb)
    return rgb, a


def part_skeleton():
    p = Part(tint=False)
    paint(p, "head", skull, light=False)
    paint(p, "body", torso_bones, light=False)
    for limb in LIMBS:
        paint(p, limb, lambda f, leg=limb.endswith("leg"): limb_bones(f, leg), light=False)
    return p


# ---------------------------------------------------------------------------
# Burns
# ---------------------------------------------------------------------------

STAGE_REACH = {1: 0.22, 2: 0.55, 3: 0.92}


def reach(f, base):
    """How late a burn reaches this pixel: 0 (the hands, where the chakra is thickest) .. ~1."""
    if base in ("rarm", "larm"):
        if f.name == "bottom":
            return f.full(0.0)
        if f.name == "top":
            return f.full(0.4)
        return (12 - f.Y) / 12 * 0.4
    if base in ("rleg", "lleg"):
        if f.name == "bottom":
            return f.full(0.35)
        if f.name == "top":
            return f.full(0.6)
        return 0.35 + (12 - f.Y) / 12 * 0.25
    if base == "body":
        return f.full(0.45) + (f.Y / 12) * 0.35 if f.name not in ("top", "bottom") else f.full(0.6)
    # the head: the cheeks early (whisker scars), the eyes and mouth never
    r = np.full_like(f.X, 0.7)
    if f.name == "front":
        cheeks = np.maximum(ell(f, 1.4, 5.2, 1.3, 1.1), ell(f, 6.6, 5.2, 1.3, 1.1))
        r = r - cheeks * 0.55
        r = r + (ell(f, 2.6, 3.8, 1.3, 0.9) + ell(f, 5.4, 3.8, 1.3, 0.9) + ell(f, 4, 6.3, 1.3, 0.6)) * 5
    return r


def part_burn(stage):
    p = Part(tint=False)
    limit = STAGE_REACH[stage]
    for i, box in enumerate(BASE + tuple(OUTER)):
        base = OUTER.get(box, box)
        outer = box in OUTER

        def fn(f, base=base, outer=outer, i=i):
            n = vnoise(f.X * 1.6, f.Y * 1.6, 31 + i)
            r = reach(f, base) + (n - 0.5) * 0.35
            inside = r < limit
            cov = A.crisp(inside.astype(np.float32))
            rim = A.crisp(((r >= limit - 0.06) & inside).astype(np.float32))
            g = grain(f, 60 + i)
            if outer:
                # scorched holes in clothes and hair: charred patches only
                cov = cov * (vnoise(f.X * 2.4, f.Y * 2.4, 90 + i) > 0.45)
                col = np.where((g > 0.7)[..., None], CHAR, SCORCH)
                return col, cov * 0.92
            col = np.broadcast_to(RAW, f.X.shape + (3,)).copy()
            col = np.where((n > 0.62)[..., None], RAW_LIGHT, col)
            blisters = (vnoise(f.X * 4.5, f.Y * 4.5, 70 + i) > 0.78) & (g > 0.3)
            col = np.where(blisters[..., None], BLISTER, col)
            col = np.where((rim > 0.5)[..., None], CHAR, col)
            col = np.where(((g < 0.06) & inside)[..., None], CHAR, col)
            return col, cov * (0.82 + 0.18 * rim)
        paint(p, box, fn, light=True)
    return p


# ---------------------------------------------------------------------------
# Full mode's seal marks
# ---------------------------------------------------------------------------

def magatama(f, cx, cy, r, ang):
    """A comma: a round head with a tail curling around it."""
    head = ell(f, cx, cy, r, r)
    pts = []
    for k in range(9):
        t = k / 8
        a = ang + t * 2.2
        rr = r * (1.0 + 0.9 * t)
        pts.append((cx + math.cos(a) * rr * 0.9, cy + math.sin(a) * rr * 0.9))
    tail = stroke(f, pts, r * 1.1, 0.12)
    return np.maximum(head, tail)


def spiral(f, cx, cy, turns, r, w):
    pts = []
    n = int(28 * turns)
    for k in range(n + 1):
        t = k / n
        a = t * turns * 2 * math.pi
        rr = r * t
        pts.append((cx + math.cos(a) * rr, cy + math.sin(a) * rr))
    return stroke(f, pts, w * 0.6, w)


def marks_body(f):
    rgb, a = blank(f)
    X, Y = f.X, f.Y
    cov = np.zeros_like(X)
    if f.name == "front":
        for k in range(6):                                  # magatama around the collar
            x = 0.9 + k * 1.24
            cov = np.maximum(cov, magatama(f, x, 1.1 + 0.35 * abs(k - 2.5) / 2.5, 0.42, 0.6 + k))
        cov = np.maximum(cov, spiral(f, 4.0, 8.0, 2.2, 2.2, 0.45))   # the belly spiral
        cov = np.maximum(cov, stroke(f, [(0.35, 2.4), (0.6, 7.0), (0.35, 11.8)], 0.4))
        cov = np.maximum(cov, stroke(f, [(7.65, 2.4), (7.4, 7.0), (7.65, 11.8)], 0.4))
    elif f.name == "back":
        cov = np.maximum(cov, spiral(f, 4.0, 4.0, 2.0, 2.6, 0.5))
        for k in range(4):
            cov = np.maximum(cov, magatama(f, 4 + 3.1 * math.cos(k * math.pi / 2 + 0.4), 4 + 3.1 * math.sin(k * math.pi / 2 + 0.4) * 0.9, 0.4, k * 1.57))
        cov = np.maximum(cov, stroke(f, [(4.0, 7.2), (4.0, 11.8)], 0.4))
    elif f.name in ("right", "left"):
        cov = stroke(f, [(2.0, 0.4), (2.0, 11.6)], 0.42)
    return put(rgb, a, cov, INK)


def marks_limb(f, leg):
    rgb, a = blank(f)
    if f.name in ("top", "bottom"):
        return rgb, a
    W = f.W
    cov = stroke(f, [(W / 2, 0.3), (W / 2, 11.7)], 0.4)
    band_y = 6.0 if leg else 10.2
    cov = np.maximum(cov, box_cov(f, 0, band_y - 0.3, W, band_y + 0.3))
    if f.name in ("front", "back") and not leg:
        cov = np.maximum(cov, magatama(f, W / 2, 3.0, 0.45, 1.0))
    return put(rgb, a, cov, INK)


def part_marks():
    p = Part(tint=False)
    paint(p, "body", marks_body, light=False)
    for limb in LIMBS:
        paint(p, limb, lambda f, leg=limb.endswith("leg"): marks_limb(f, leg), light=False)
    return p


# ---------------------------------------------------------------------------
# The belly seal decal and the white skin
# ---------------------------------------------------------------------------

def seal_decal(size=128):
    """A spiral in a ring, eight trigram ticks around it; warm white on black, soft at the edges."""
    s = size
    yy, xx = np.mgrid[0:s, 0:s].astype(np.float32)
    u = (xx + 0.5) / s * 2 - 1
    v = (yy + 0.5) / s * 2 - 1
    r = np.sqrt(u * u + v * v)
    ang = np.arctan2(v, u)
    px = 2.0 / s
    cov = np.zeros_like(u)
    # the spiral: distance to an Archimedean curve r = k * theta
    turns = 3.0
    k = 0.42 / (turns * 2 * math.pi)
    theta = ang % (2 * math.pi)
    best = np.full_like(u, 9.0)
    for n in range(int(turns) + 1):
        rr = k * (theta + n * 2 * math.pi)
        best = np.minimum(best, np.abs(r - rr))
    spiral_cov = np.clip((0.035 - best) / px + 0.5, 0, 1) * (r < 0.44)
    cov = np.maximum(cov, spiral_cov)
    ring = np.clip((0.03 - np.abs(r - 0.52)) / px + 0.5, 0, 1)
    cov = np.maximum(cov, ring)
    # eight trigram ticks: three short bars each, broken or whole
    for i in range(8):
        a0 = i * math.pi / 4
        da = np.angle(np.exp(1j * (ang - a0)))
        for j, rad in enumerate((0.62, 0.7, 0.78)):
            bar = (np.abs(r - rad) < 0.022) & (np.abs(da) < 0.17)
            if (i + j) % 3 == 0:
                bar = bar & (np.abs(da) > 0.035)          # a broken line
            cov = np.maximum(cov, bar.astype(np.float32))
    outer = np.clip((0.025 - np.abs(r - 0.88)) / px + 0.5, 0, 1)
    cov = np.maximum(cov, outer)
    glow = np.exp(-((r - 0.45) ** 2) / 0.06) * 0.18 * (r < 0.95)
    warm = np.array(hx("#ffd890"), np.float32)
    hot = np.array(hx("#fff6e0"), np.float32)
    col = warm[None, None] * glow[..., None] + hot[None, None] * cov[..., None]
    img = np.clip(np.concatenate([col, np.full(u.shape + (1,), 255, np.float32)], -1), 0, 255).astype(np.uint8)
    return Image.fromarray(img, "RGBA")


def main():
    os.makedirs(OUT, exist_ok=True)
    part_skeleton().save(os.path.join(OUT, "skeleton.png"))
    for stage in (1, 2, 3):
        part_burn(stage).save(os.path.join(OUT, "burn_%d.png" % stage))
    part_marks().save(os.path.join(OUT, "marks.png"))
    seal_decal().save(os.path.join(OUT, "seal.png"), optimize=True)
    Image.new("RGBA", (16, 16), (255, 255, 255, 255)).save(os.path.join(OUT, "white.png"))
    print("wrote 7 cloak overlays to %s" % os.path.relpath(OUT, ROOT))


if __name__ == "__main__":
    main()
