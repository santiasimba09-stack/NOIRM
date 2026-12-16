#!/usr/bin/env python3
"""The shaped auras' outlines for NOIRM (docs/WAVE_UNIQUE_RUNS.md wave 6), our own designs.

Writes src/main/resources/assets/noirm/vfx/aura_shapes/<id>.json: polylines and eye points in blocks around a
character of a normal-sized aura (x right, y up from the feet, z forward). client/aura/ClientAuras traces them in
chakra motes every tick, turned with the body and grown with the aura's size:
    shark   a shark rising behind you, nose over your head
    lion    a lion's head and mane behind you
    dragon  a long dragon coiling up around you, head over your shoulder
    toad    a great toad squatting behind you (Jiraiya's)
    snake   a snake rising from coils at your feet, head over you (Orochimaru's)

Run from the repo root:  python3 tools/vfxgen/gen_aura_shapes.py
"""
import json
import math
import os

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
OUT = os.path.join(ROOT, "src/main/resources/assets/noirm/vfx/aura_shapes")


def r3(p):
    return [round(p[0], 3), round(p[1], 3), round(p[2], 3)]


def poly(points):
    return [r3(p) for p in points]


def lerp(a, b, t):
    return [a[i] + (b[i] - a[i]) * t for i in range(3)]


def circle(cx, cy, cz, rx, ry, n=24, plane="xy", start=0.0, end=2 * math.pi):
    out = []
    for i in range(n + 1):
        a = start + (end - start) * i / n
        if plane == "xy":
            out.append((cx + math.cos(a) * rx, cy + math.sin(a) * ry, cz))
        elif plane == "zy":
            out.append((cx, cy + math.sin(a) * ry, cz + math.cos(a) * rx))
        else:
            out.append((cx + math.cos(a) * rx, cy, cz + math.sin(a) * ry))
    return out


def shark():
    lines, eyes = [], []

    def spine(s):  # tail low behind, nose high over the head
        z = -1.5 + 2.3 * s
        y = 0.9 + 1.55 * math.sin(math.pi * 0.62 * s)
        return z, y

    def thick(s):
        return 0.42 * max(0.0, math.sin(math.pi * min(1.0, s * 1.05))) ** 0.6 + 0.03

    n = 28
    top, bottom, left, right = [], [], [], []
    for i in range(n + 1):
        s = i / n
        z, y = spine(s)
        z2, y2 = spine(min(1.0, s + 0.01))
        dz, dy = z2 - z, y2 - y
        ln = math.hypot(dz, dy) or 1.0
        nz, ny = -dy / ln, dz / ln  # the normal pointing up
        t = thick(s)
        top.append((0, y + ny * t, z + nz * t))
        bottom.append((0, y - ny * t * 0.8, z - nz * t * 0.8))
        left.append((-t * 0.55, y, z))
        right.append((t * 0.55, y, z))
    lines += [poly(top), poly(bottom), poly(left), poly(right)]
    # dorsal fin
    z, y = spine(0.48)
    base = top[int(0.4 * n)]
    tip = (0, base[1] + 0.55, base[2] - 0.35)
    lines.append(poly([top[int(0.38 * n)], tip, top[int(0.56 * n)]]))
    # tail fins
    tail = (0, spine(0)[1], spine(0)[0])
    lines.append(poly([tail, (0, tail[1] + 0.6, tail[2] - 0.45)]))
    lines.append(poly([tail, (0, tail[1] - 0.45, tail[2] - 0.35)]))
    # pectoral fins
    for side in (-1, 1):
        root = bottom[int(0.62 * n)]
        lines.append(poly([root, (side * 0.6, root[1] - 0.25, root[2] - 0.25), (side * 0.15, root[1], root[2] - 0.2)]))
    # jaw and teeth
    nose = top[n]
    jaw = [lerp(bottom[int(0.82 * n)], nose, t) for t in (0, 0.25, 0.5, 0.75, 1.0)]
    lines.append(poly([(p[0], p[1] + 0.05, p[2]) for p in jaw]))
    for k in range(4):
        p = lerp(bottom[int(0.84 * n)], nose, 0.15 + k * 0.2)
        lines.append(poly([(0, p[1] + 0.05, p[2]), (0, p[1] - 0.06, p[2] + 0.04)]))
    for side in (-1, 1):
        z, y = spine(0.9)
        eyes.append(r3((side * 0.16, y + 0.12, z)))
    return {"lines": lines, "eyes": eyes, "density": 46}


def lion():
    lines, eyes = [], []
    cx, cy, cz = 0.0, 1.95, -0.55
    # the mane: an inner ring and a spiky outer one
    lines.append(poly(circle(cx, cy, cz, 0.62, 0.66, 28)))
    spikes = []
    for i in range(37):
        a = 2 * math.pi * i / 36
        r = 1.05 if i % 2 == 0 else 0.78
        r += 0.08 * math.sin(i * 1.7)
        spikes.append((cx + math.cos(a) * r, cy + math.sin(a) * r * 1.05, cz - 0.1))
    lines.append(poly(spikes))
    flames = []
    for i in range(12):
        a = 2 * math.pi * i / 12 + 0.2
        flames.append(poly([(cx + math.cos(a) * 0.7, cy + math.sin(a) * 0.72, cz - 0.05),
                            (cx + math.cos(a + 0.12) * 1.25, cy + math.sin(a + 0.12) * 1.3, cz - 0.15)]))
    lines += flames
    # the face: brow, muzzle, nose, jaw, ears
    lines.append(poly([(-0.36, cy + 0.2, cz + 0.12), (-0.12, cy + 0.12, cz + 0.2), (0.12, cy + 0.12, cz + 0.2), (0.36, cy + 0.2, cz + 0.12)]))
    lines.append(poly(circle(cx, cy - 0.24, cz + 0.28, 0.24, 0.17, 16)))
    lines.append(poly([(-0.09, cy - 0.06, cz + 0.36), (0.09, cy - 0.06, cz + 0.36), (0, cy - 0.17, cz + 0.4), (-0.09, cy - 0.06, cz + 0.36)]))
    lines.append(poly([(-0.3, cy - 0.3, cz + 0.2), (-0.14, cy - 0.5, cz + 0.22), (0.14, cy - 0.5, cz + 0.22), (0.3, cy - 0.3, cz + 0.2)]))
    for side in (-1, 1):
        lines.append(poly([(side * 0.36, cy + 0.42, cz), (side * 0.5, cy + 0.68, cz - 0.02), (side * 0.6, cy + 0.38, cz)]))
        # fangs
        lines.append(poly([(side * 0.1, cy - 0.33, cz + 0.32), (side * 0.08, cy - 0.47, cz + 0.33)]))
        eyes.append(r3((side * 0.22, cy + 0.05, cz + 0.22)))
    return {"lines": lines, "eyes": eyes, "density": 50}


def dragon():
    lines, eyes = [], []
    n = 60
    turns = 1.35
    spine = []
    for i in range(n + 1):
        s = i / n
        a = 2 * math.pi * turns * s - math.pi / 2
        r = 1.0 - 0.15 * s
        spine.append((math.cos(a) * r, 0.15 + 2.2 * s, math.sin(a) * r))
    for side, k in ((1, 0.16), (-1, 0.16)):
        off = []
        for i, p in enumerate(spine):
            s = i / n
            t = k * (0.4 + 0.8 * math.sin(math.pi * min(1, s * 1.2)))
            # push outward from the axis and up/down
            ln = math.hypot(p[0], p[2]) or 1
            off.append((p[0] + p[0] / ln * t * side * 0.6, p[1] + t * side, p[2] + p[2] / ln * t * side * 0.6))
        lines.append(poly(off))
    lines.append(poly(spine))
    # spines along the back
    for i in range(4, n - 4, 4):
        p = spine[i]
        lines.append(poly([p, (p[0] * 1.15, p[1] + 0.22, p[2] * 1.15)]))
    # the head: over the right shoulder, facing forward
    head = spine[n]
    hx, hy, hz = head
    snout = (hx * 0.6, hy - 0.05, hz + 0.75)
    lines.append(poly([head, (hx * 0.8, hy + 0.15, hz + 0.35), snout]))
    lines.append(poly([head, (hx * 0.8, hy - 0.2, hz + 0.3), (snout[0], snout[1] - 0.22, snout[2] - 0.05)]))
    for side in (-1, 1):
        lines.append(poly([(hx + side * 0.12, hy + 0.12, hz + 0.1), (hx + side * 0.25, hy + 0.55, hz - 0.3), (hx + side * 0.2, hy + 0.7, hz - 0.55)]))
        lines.append(poly([(snout[0] + side * 0.05, snout[1], snout[2]), (snout[0] + side * 0.45, snout[1] - 0.1, snout[2] - 0.2),
                           (snout[0] + side * 0.7, snout[1] - 0.35, snout[2] - 0.5)]))
        eyes.append(r3((hx * 0.75 + side * 0.11, hy + 0.12, hz + 0.32)))
    # claws near the feet
    tail = spine[0]
    lines.append(poly([tail, (tail[0] - 0.3, 0.05, tail[2] - 0.3)]))
    return {"lines": lines, "eyes": eyes, "density": 56}


def toad():
    lines, eyes = [], []
    cz = -0.9
    lines.append(poly(circle(0, 1.35, cz, 1.05, 0.9, 30, "xy", math.pi * 1.05, math.pi * 1.95 + 2 * math.pi * 0)))
    body = circle(0, 1.25, cz, 1.05, 1.0, 30, "xy", -0.1, math.pi + 0.1)
    lines.append(poly(body))
    lines.append(poly(circle(0, 1.0, cz + 0.35, 0.75, 0.55, 22, "xy", math.pi * 1.1, math.pi * 1.9)))  # the belly
    lines.append(poly([(-0.9, 1.45, cz + 0.2), (-0.4, 1.3, cz + 0.45), (0.4, 1.3, cz + 0.45), (0.9, 1.45, cz + 0.2)]))  # the mouth
    for side in (-1, 1):
        lines.append(poly(circle(side * 0.55, 2.25, cz + 0.1, 0.24, 0.22, 14)))
        eyes.append(r3((side * 0.55, 2.25, cz + 0.25)))
        lines.append(poly([(side * 0.9, 0.9, cz + 0.2), (side * 1.0, 0.35, cz + 0.55), (side * 1.25, 0.05, cz + 0.75),
                           (side * 0.85, 0.05, cz + 0.85)]))
        for k in range(3):
            lines.append(poly([(side * (0.85 + 0.12 * k), 0.05, cz + 0.8), (side * (0.9 + 0.2 * k), 0.02, cz + 1.05)]))
    lines.append(poly([(-0.25, 2.55, cz - 0.1), (0, 2.75, cz - 0.15), (0.25, 2.55, cz - 0.1)]))  # the elder's brow tuft
    return {"lines": lines, "eyes": eyes, "density": 44}


def snake():
    lines, eyes = [], []
    coil = []
    for i in range(41):
        a = 2 * math.pi * 1.6 * i / 40
        r = 0.95 - 0.25 * i / 40
        coil.append((math.cos(a) * r, 0.08 + 0.1 * i / 40, math.sin(a) * r))
    lines.append(poly(coil))
    lines.append(poly([(p[0] * 0.82, p[1] + 0.14, p[2] * 0.82) for p in coil]))
    rise = []
    for i in range(21):
        s = i / 20
        rise.append((0.35 * math.sin(math.pi * 2 * s) * (1 - s), 0.2 + 2.3 * s, -0.75 + 0.55 * s * s))
    lines.append(poly(rise))
    lines.append(poly([(p[0] + 0.14, p[1], p[2]) for p in rise]))
    lines.append(poly([(p[0] - 0.14, p[1], p[2]) for p in rise]))
    hx, hy, hz = rise[-1]
    head = [(hx - 0.2, hy, hz), (hx - 0.18, hy + 0.08, hz + 0.35), (hx, hy + 0.06, hz + 0.6), (hx + 0.18, hy + 0.08, hz + 0.35),
            (hx + 0.2, hy, hz)]
    lines.append(poly(head))
    lines.append(poly([(hx - 0.18, hy - 0.12, hz + 0.3), (hx, hy - 0.16, hz + 0.55), (hx + 0.18, hy - 0.12, hz + 0.3)]))
    lines.append(poly([(hx, hy - 0.1, hz + 0.6), (hx, hy - 0.12, hz + 0.85), (hx - 0.06, hy - 0.12, hz + 0.95)]))
    lines.append(poly([(hx, hy - 0.12, hz + 0.85), (hx + 0.06, hy - 0.12, hz + 0.95)]))
    for side in (-1, 1):
        eyes.append(r3((hx + side * 0.13, hy + 0.08, hz + 0.38)))
        lines.append(poly([(hx + side * 0.07, hy - 0.04, hz + 0.5), (hx + side * 0.05, hy - 0.22, hz + 0.52)]))
    return {"lines": lines, "eyes": eyes, "density": 42}


def main():
    os.makedirs(OUT, exist_ok=True)
    shapes = {"shark": shark(), "lion": lion(), "dragon": dragon(), "toad": toad(), "snake": snake()}
    for name, shape in shapes.items():
        with open(os.path.join(OUT, name + ".json"), "w") as f:
            json.dump(shape, f, separators=(",", ":"))
            f.write("\n")
    print("wrote %d aura shapes to %s" % (len(shapes), os.path.relpath(OUT, ROOT)))


if __name__ == "__main__":
    main()
