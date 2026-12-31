#!/usr/bin/env python3
"""
The icons of clothes: every garment drawn from in front (capes from behind), 64 pixels square, from the very meshes and pictures it is worn with.

  assets/noirm/textures/item/wear/<garment>_<0|1|2|r>.png   what can be dyed, in grey, one picture for each colour, and what can't
  assets/noirm/textures/item/<gear>.png                     the older outfits (wear/looks.json), in their own colours
  assets/noirm/models/item/<garment>.json, <gear>.json

Run it after gen_wear.py: python3 tools/wear/gen_icons.py [names]
"""
import json
import math
import multiprocessing
import os
import sys

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
A = os.path.join(os.path.dirname(os.path.dirname(HERE)), "src/main/resources/assets/noirm")
W = json.load(open(os.path.join(A, "wear/wardrobe.json")))
LOOKS = json.load(open(os.path.join(A, "wear/looks.json")))
BOXES = {"head": (0, 0, 8, 8, 8), "body": (16, 16, 8, 12, 4), "rarm": (40, 16, 4, 12, 4), "larm": (32, 48, 4, 12, 4),
         "rleg": (0, 16, 4, 12, 4), "lleg": (16, 48, 4, 12, 4)}
AT = {"head": (0, -8), "body": (0, 0), "rarm": (-6, 0), "larm": (6, 0), "rleg": (-2, 12), "lleg": (2, 12)}  # middle and top of each box
SIZE, BIG = 64, 256
# only one of a pair where both would be small
PAIRS = ("feet", "hands", "legs", "armor_feet")


def picture(garment, name):
    path = os.path.join(A, "textures/entity/wear/%s_%s.png" % (garment, name))
    return np.asarray(Image.open(path).convert("RGBA"), np.float32) if os.path.exists(path) else None


def quads_of(garment):
    """Every quad: four corners, its uv (0 to 1), the picture it is on."""
    g, out = W[garment], []
    slot = g["slot"]
    if g.get("skin"):
        for box, (u, v, w, h, d) in BOXES.items():
            cx, top = AT[box]
            x0, x1, y0, y1, z0, z1 = cx - w / 2, cx + w / 2, top, top + h, -d / 2, d / 2

            def f(a, b, c, e, r):                                      # in strips, so that what is see-through can be left out
                a, b, c, e = (np.array(i, float) for i in (a, b, c, e))
                n = max(1, int(r[3]))
                for i in range(n):
                    j, k = i / n, (i + 1) / n
                    v0, v1 = r[1] + r[3] * j, r[1] + r[3] * k
                    out.append((np.array([a + (e - a) * j, b + (c - b) * j, b + (c - b) * k, a + (e - a) * k]),
                                np.array([(r[0], v0), (r[0] + r[2], v0), (r[0] + r[2], v1), (r[0], v1)]) / 64, "s"))
            f((x0, y0, z0), (x1, y0, z0), (x1, y1, z0), (x0, y1, z0), (u + d, v + d, w, h))
            f((x1, y0, z0), (x1, y0, z1), (x1, y1, z1), (x1, y1, z0), (u + d + w, v + d, d, h))
            f((x1, y0, z1), (x0, y0, z1), (x0, y1, z1), (x1, y1, z1), (u + d + w + d, v + d, w, h))
            f((x0, y0, z1), (x0, y0, z0), (x0, y1, z0), (x0, y1, z1), (u, v + d, d, h))
            f((x0, y0, z1), (x1, y0, z1), (x1, y0, z0), (x0, y0, z0), (u + d, v, w, d))
    if g.get("mesh"):
        mesh = json.load(open(os.path.join(A, "wear/mesh/%s.json" % garment)))
        for part in mesh["parts"]:
            p, t = np.array(part["p"]).reshape(-1, 4, 3), np.array(part["t"]).reshape(-1, 4, 2)
            bone = part["bone"]
            for side in ((-1, 1) if bone in ("arms", "legs") else (1,) if bone[0] == "l" else (-1,) if bone[0] == "r" else (0,)):
                q = p.copy()
                if bone.endswith(("arm", "arms")):
                    q[..., 0] = side * (q[..., 0] + (0 if side else 0)) + 0
                    q[..., 0] += side * LIMB["arm"] if side else 0
                elif bone.endswith(("leg", "legs")):
                    q[..., 0] = side * q[..., 0] + side * LIMB["leg"]
                    q[..., 1] += 12
                elif bone == "head":
                    pass
                out.extend((a, b, "m") for a, b in zip(q, t))
    for n, d in enumerate(g.get("drapes", ())):
        name = "d%d" % n
        if d["type"] == "skirt":
            ring, rows = 36, 6

            def at(k, i):
                phi = 2 * math.pi * k / ring
                c, s = math.cos(phi), math.sin(phi)
                spread = 1 + d.get("flare", 0) * i / rows
                return (5 * np.sign(c) * abs(c) ** .45 * spread, 6 + d.get("top", 3) + d["length"] * i / rows, 3 * np.sign(s) * abs(s) ** .45 * spread)
            for k in range(ring):
                mid = 2 * math.pi * (k + .5) / ring
                if d.get("open", 0) and math.sin(mid) < -.3 and abs(math.cos(mid) * 5) < d["open"] / 2:
                    continue
                for i in range(rows):
                    u0, u1, v0, v1 = k / ring / 2, (k + 1) / ring / 2, i / rows, (i + 1) / rows
                    out.append((np.array([at(k, i), at(k + 1, i), at(k + 1, i + 1), at(k, i + 1)]), np.array([(u0, v0), (u1, v0), (u1, v1), (u0, v1)]), name))
        else:
            cols, rows, w = 10, 8, d["width"]

            def at(c, i):
                x = (c / cols - .5) * w * (1 + d.get("flare", 0) * i / rows)
                return (x, .3 + d["length"] * i / rows, 2.7 + .9 * i / rows + .35 * math.cos(c * 1.9) * i / rows - d.get("wrap", 0) * abs(2 * c / cols - 1) ** 3)
            for c in range(cols):
                for i in range(rows):
                    u0, u1, v0, v1 = c / cols / 2, (c + 1) / cols / 2, i / rows, (i + 1) / rows
                    # painted from outside, from the wearer's left to the right
                    out.append((np.array([at(cols - c, i), at(cols - c - 1, i), at(cols - c - 1, i + 1), at(cols - c, i + 1)]), np.array([(u0, v0), (u1, v0), (u1, v1), (u0, v1)]), name))
    if slot in PAIRS:
        out = [q for q in out if q[0][:, 0].mean() > 0]
    return out


LIMB = {"arm": 4.0, "leg": 0.0}


def turned(p, yaw, pitch):
    a, b = math.radians(yaw), math.radians(pitch)
    x, y, z = p[..., 0], p[..., 1], p[..., 2]
    x, z = x * math.cos(a) + z * math.sin(a), -x * math.sin(a) + z * math.cos(a)
    y, z = y * math.cos(b) - z * math.sin(b), y * math.sin(b) + z * math.cos(b)
    return np.stack([x, y, z], -1)


def draw(garments):
    """[(garment, colours)] -> channel pictures, BIG square: for each garment its four channels (brightness, coverage)."""
    behind = all(any(d["type"] == "cape" for d in W[g].get("drapes", ())) and not W[g].get("mesh") for g, _ in garments)
    slot = W[garments[0][0]]["slot"]
    yaw, pitch = (155, 8) if behind else (62, 18) if slot in ("feet", "armor_feet") else (24, 10)
    todo = []
    for n, (g, _) in enumerate(garments):
        for p, t, pic in quads_of(g):
            todo.append((turned(p, yaw, pitch), t, n, pic))
    pics = {}
    for n, (g, _) in enumerate(garments):
        for pic in {q[3] for q in todo if q[2] == n}:
            pics[n, pic] = [picture(g, pic + c) for c in "012r"]
    solid = []
    for p, t, n, pic in todo:                                       # leave out what is see-through, so the picture is filled by what shows
        for a in pics[n, pic]:
            if a is not None:
                h, w = a.shape[:2]
                us = np.clip((t[:, 0].min() * w + .01, t[:, 0].max() * w + .99), 0, w).astype(int)
                vs = np.clip((t[:, 1].min() * h + .01, t[:, 1].max() * h + .99), 0, h).astype(int)
                if a[vs[0]:vs[1], us[0]:us[1], 3].any():
                    solid.append((p, t, n, pic))
                    break
    if not solid:
        return None
    pts = np.concatenate([q[0] for q in solid])
    lo, hi = pts.min(0), pts.max(0)
    k = BIG * .93 / max(hi[0] - lo[0], hi[1] - lo[1])
    off = np.array([BIG / 2, BIG / 2]) - k * (lo + hi)[:2] / 2
    depth = np.full((BIG, BIG), 1e9)
    layer = np.zeros((len(garments), 4, BIG, BIG, 4), np.float32)
    owner = np.full((BIG, BIG), -1)
    for p, t, n, pic in solid:
        xy, z = p[:, :2] * k + off, p[:, 2]
        nrm = np.cross(p[2] - p[0], p[3] - p[1])
        ln = np.linalg.norm(nrm)
        if ln < 1e-9:
            continue
        for tri in ((0, 1, 2), (0, 2, 3)):
            a, b, c = xy[list(tri)]
            den = (b[1] - c[1]) * (a[0] - c[0]) + (c[0] - b[0]) * (a[1] - c[1])
            if abs(den) < 1e-9:
                continue
            x0, y0 = np.floor(np.minimum(np.minimum(a, b), c)).astype(int).clip(0, BIG - 1)
            x1, y1 = np.ceil(np.maximum(np.maximum(a, b), c)).astype(int).clip(0, BIG - 1)
            X, Y = np.meshgrid(np.arange(x0, x1 + 1) + .5, np.arange(y0, y1 + 1) + .5)
            l0 = ((b[1] - c[1]) * (X - c[0]) + (c[0] - b[0]) * (Y - c[1])) / den
            l1 = ((c[1] - a[1]) * (X - c[0]) + (a[0] - c[0]) * (Y - c[1])) / den
            l2 = 1 - l0 - l1
            on = (l0 >= -1e-4) & (l1 >= -1e-4) & (l2 >= -1e-4)
            if not on.any():
                continue
            Z = l0 * z[tri[0]] + l1 * z[tri[1]] + l2 * z[tri[2]] - .02 * (pic != "s")
            U = l0 * t[tri[0], 0] + l1 * t[tri[1], 0] + l2 * t[tri[2], 0]
            V = l0 * t[tri[0], 1] + l1 * t[tri[1], 1] + l2 * t[tri[2], 1]
            on &= Z < depth[y0:y1 + 1, x0:x1 + 1]
            if not on.any():
                continue
            ys, xs = np.nonzero(on)
            u, v = U[on], V[on]
            got, cover = [], np.zeros(len(u), bool)
            for a4 in pics[n, pic]:
                if a4 is None:
                    got.append(None)
                    continue
                h, w = a4.shape[:2]
                s = a4[np.clip((v * h).astype(int), 0, h - 1), np.clip((u * w).astype(int), 0, w - 1)]
                got.append(s)
                cover |= s[:, 3] > 90
            if not cover.any():
                continue
            ys, xs = ys[cover] + y0, xs[cover] + x0
            depth[ys, xs] = Z[on][cover]
            owner[ys, xs] = n
            layer[:, :, ys, xs] = 0
            for c4, s in enumerate(got):
                if s is not None:
                    layer[n, c4, ys, xs] = s[cover]
    return layer


def tones(colour):
    """com.noirm.creator.Tones.cloth, as a table of 256."""
    c = np.array([int(colour[i:i + 2], 16) / 255 for i in (1, 3, 5)])
    luma = c @ (.299, .587, .114)
    c = luma + (c - luma) * .8
    c = (c + (np.array((.30, .28, .25)) - c) * max(0, 1 - luma / .16) * .35) * .95
    rows = [c * .8 + np.array((.9, .87, .84)) * .2, c, c * (.67, .63, .59), c * (.40, .35, .31), c * (.17, .14, .12), c * .07 + .018]
    x = (255 - np.arange(256)) / 51
    return np.stack([np.interp(x, range(6), [r[k] for r in rows]) for k in range(3)], -1) * 255


def small(rgba):
    """BIG to SIZE, weighing colours by how much is there."""
    f = BIG // SIZE
    a = rgba[..., 3:] / 255
    s = np.concatenate([rgba[..., :3] * a, a], -1).reshape(SIZE, f, SIZE, f, 4).mean((1, 3))
    return np.concatenate([s[..., :3] / np.maximum(s[..., 3:], 1e-6), s[..., 3:] * 255], -1)


def ink(alpha):
    """The dark line around everything, so it reads on any background."""
    on = alpha > 110
    grown = on.copy()
    for dx, dy in ((1, 0), (-1, 0), (0, 1), (0, -1)):
        grown |= np.roll(np.roll(on, dx, 1), dy, 0)
    return grown & ~on


def save(a, path):
    a = np.clip(np.round(a), 0, 255).astype(np.uint8)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    Image.fromarray(a, "RGBA").save(path, optimize=True)


def model(name, layers):
    path = os.path.join(A, "models/item/%s.json" % name)
    with open(path, "w") as f:
        json.dump({"parent": "minecraft:item/generated", "textures": {"layer%d" % i: l for i, l in enumerate(layers)}}, f, indent=1)
        f.write("\n")


def garment_icon(g):
    layer = draw([(g, None)])
    if layer is None:
        return g
    out, total = [], np.zeros((SIZE, SIZE))
    for c in range(4):
        s = small(layer[0, c])
        total = total + s[..., 3] * (1 - total / 255)
        out.append(s)
    edge = ink(total)
    names = []
    for c in range(4):
        s = out[c]
        s[..., 3] = np.where(total > 110, np.where(s[..., 3] > 0, np.maximum(s[..., 3], (s[..., 3] > 120) * 255), 0), 0)
        if c < 3:                                                   # grey, to be multiplied with the colour
            t = tones("#b0b0b0")
            grey = t[np.clip(s[..., 0], 0, 255).astype(int)].mean(-1) / 176 * 212
            s[..., :3] = grey[..., None]
        else:
            s[edge] = (24, 18, 26, 255)
        if s[..., 3].any():
            path = "item/wear/%s_%s" % (g, "012r"[c])
            save(s, os.path.join(A, "textures", path + ".png"))
            names.append("noirm:" + path)
        else:
            names.append("noirm:item/wear/none")
    model(g, names)
    return g


def gear_icon(item):
    garments = []
    for spec in LOOKS[item].get("wear", ()):
        bits = spec.split("%")[0].split("#")
        own = W[bits[0]]["colours"]
        cols = [("#" + bits[i + 1]) if len(bits) > i + 1 and bits[i + 1] else own[min(i, len(own) - 1)] for i in range(3)]
        garments.append((bits[0], cols))
    if not garments:
        return item
    layer = draw(garments)
    if layer is None:
        return item
    full = np.zeros((BIG, BIG, 4), np.float32)
    for n, (g, cols) in enumerate(garments):
        for c in range(4):
            s = layer[n, c].copy()
            if c < 3:
                s[..., :3] = tones(cols[c])[np.clip(s[..., 0], 0, 255).astype(int)]
            a = s[..., 3:] / 255
            under = full[..., 3:] / 255
            tot = a + under * (1 - a)
            full[..., :3] = (s[..., :3] * a + full[..., :3] * under * (1 - a)) / np.maximum(tot, 1e-6)
            full[..., 3:] = tot * 255
    s = small(full)
    edge = ink(s[..., 3])
    s[..., 3] = np.where(s[..., 3] > 110, 255, 0)
    s[edge] = (24, 18, 26, 255)
    save(s, os.path.join(A, "textures/item/%s.png" % item))
    model(item, ["noirm:item/" + item])
    return item


def one(job):
    return garment_icon(job[1]) if job[0] else gear_icon(job[1])


if __name__ == "__main__":
    only = sys.argv[1:]
    jobs = [(True, g) for g in W if W[g].get("item")] + [(False, i) for i in LOOKS]
    jobs = [j for j in jobs if not only or any(j[1].startswith(o) for o in only)]
    save(np.zeros((SIZE, SIZE, 4)), os.path.join(A, "textures/item/wear/none.png"))
    if not only:
        for f in os.listdir(os.path.join(A, "textures/item/wear")):
            if f != "none.png":
                os.remove(os.path.join(A, "textures/item/wear", f))
    with multiprocessing.get_context("fork").Pool(4) as pool:
        print(len(pool.map(one, jobs, 4)), "icons")
