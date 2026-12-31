#!/usr/bin/env python3
"""Draws the 3D weapons without the game: python3 tools/weapongen/draw.py out.png [names...] (a sheet), or icon(name, size) for the item icons."""
import json
import os
import sys

import numpy as np
from PIL import Image, ImageDraw

A = os.path.join(os.path.dirname(os.path.abspath(__file__)), "../../src/main/resources/assets/noirm")


def load(name):
    v, vt, f = [], [], []
    for line in open(os.path.join(A, "models/item/3d", name + ".obj")):
        p = line.split()
        if p and p[0] == "v":
            v.append([float(c) for c in p[1:]])
        elif p and p[0] == "vt":
            vt.append([float(c) for c in p[1:]])
        elif p and p[0] == "f":
            f.append([[int(i) - 1 for i in c.split("/")[:2]] for c in p[1:]])
    return np.array(v) - .5, np.array(vt), f, np.asarray(Image.open(os.path.join(A, "textures/item/3d", name + ".png")).convert("RGBA"), np.uint8)


def spin(ax, ay, az):
    ax, ay, az = np.radians((ax, ay, az))
    x = np.array([[1, 0, 0], [0, np.cos(ax), -np.sin(ax)], [0, np.sin(ax), np.cos(ax)]])
    y = np.array([[np.cos(ay), 0, np.sin(ay)], [0, 1, 0], [-np.sin(ay), 0, np.cos(ay)]])
    z = np.array([[np.cos(az), -np.sin(az), 0], [np.sin(az), np.cos(az), 0], [0, 0, 1]])
    return z @ x @ y


def draw(name, w, h, turn=(0, 20, 0), scale=None, margin=4, over=2, cull=True):
    """A picture of it, w x h, seen along -z after the turn; scale: pixels per block (None: as large as fits)."""
    v, vt, faces, tex = load(name)
    w, h = w * over, h * over
    p = v @ spin(*turn).T
    lo, hi = p.min(0), p.max(0)
    s = scale * over if scale else min((w - 2 * margin * over) / (hi[0] - lo[0] + 1e-6), (h - 2 * margin * over) / (hi[1] - lo[1] + 1e-6))
    xy = np.stack([(p[:, 0] - (lo[0] + hi[0]) / 2) * s + w / 2, h / 2 - (p[:, 1] - (lo[1] + hi[1]) / 2) * s], 1)
    out, depth = np.zeros((h, w, 4), np.float32), np.full((h, w), -1e9, np.float32)
    th, tw = tex.shape[:2]
    light = np.array((-.35, .7, .62))
    for f in faces:
        for tri in ((0, 1, 2), (0, 2, 3)) if len(f) > 3 else ((0, 1, 2),):
            i, t = [f[k][0] for k in tri], [f[k][1] for k in tri]
            a, b, c = xy[i]
            area = (b[0] - a[0]) * (c[1] - a[1]) - (b[1] - a[1]) * (c[0] - a[0])
            if abs(area) < 1e-6 or (cull and area > 0):                    # y runs down here, so a face towards us turns the other way
                continue
            x0, x1 = max(0, int(min(a[0], b[0], c[0]))), min(w - 1, int(max(a[0], b[0], c[0])) + 1)
            y0, y1 = max(0, int(min(a[1], b[1], c[1]))), min(h - 1, int(max(a[1], b[1], c[1])) + 1)
            if x1 < x0 or y1 < y0:
                continue
            X, Y = np.meshgrid(np.arange(x0, x1 + 1) + .5, np.arange(y0, y1 + 1) + .5)
            w1 = ((X - a[0]) * (c[1] - a[1]) - (Y - a[1]) * (c[0] - a[0])) / area
            w2 = ((b[0] - a[0]) * (Y - a[1]) - (b[1] - a[1]) * (X - a[0])) / area
            w0 = 1 - w1 - w2
            on = (w0 >= -1e-4) & (w1 >= -1e-4) & (w2 >= -1e-4)
            z = w0 * p[i[0], 2] + w1 * p[i[1], 2] + w2 * p[i[2], 2]
            uv = w0[..., None] * vt[t[0]] + w1[..., None] * vt[t[1]] + w2[..., None] * vt[t[2]]
            col = tex[np.clip(((1 - uv[..., 1]) * th).astype(int), 0, th - 1), np.clip((uv[..., 0] * tw).astype(int), 0, tw - 1)].astype(np.float32)
            n = np.cross(p[i[1]] - p[i[0]], p[i[2]] - p[i[0]])
            n = n / (np.linalg.norm(n) + 1e-12)
            k = .62 + .42 * max(0, float(n @ light))
            on &= (z > depth[y0:y1 + 1, x0:x1 + 1]) & (col[..., 3] > 25)
            depth[y0:y1 + 1, x0:x1 + 1][on] = z[on]
            out[y0:y1 + 1, x0:x1 + 1][on] = np.concatenate([np.clip(col[..., :3] * k, 0, 255), np.full_like(col[..., :1], 255)], -1)[on]
    a = out[..., 3:] / 255
    pre = np.concatenate([out[..., :3] * a, out[..., 3:]], -1).reshape(h // over, over, w // over, over, 4).mean((1, 3))
    pre[..., :3] /= np.maximum(pre[..., 3:] / 255, 1e-3)
    return Image.fromarray(np.clip(pre, 0, 255).astype(np.uint8), "RGBA")


if __name__ == "__main__":
    names = sys.argv[2:] or sorted(f[:-4] for f in os.listdir(os.path.join(A, "models/item/3d")) if f.endswith(".obj"))
    W, H, C = 190, 420, 9
    sheet = Image.new("RGB", (W * C, H * ((len(names) + C - 1) // C)), (206, 198, 182))
    d = ImageDraw.Draw(sheet)
    for i, n in enumerate(names):
        im = draw(n, W, H - 24, (0, 22, 0))
        at = (W * (i % C), H * (i // C))
        sheet.paste(im, at, im)
        d.text((at[0] + W // 2, at[1] + H - 12), n, fill=(30, 26, 22), anchor="mm")
    sheet.save(sys.argv[1])
