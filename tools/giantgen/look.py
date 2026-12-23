"""Draws the giant in plain clay with ink lines, from a few sides, without the game (needs numpy and Pillow)."""
import math
import os

import numpy as np
from PIL import Image

import mesh

# a stance, degrees: lift, out, spread for the arms; elbow and wrist bend
STANCE = {'arm_r': (22, 6, 16), 'arm_l': (22, -6, -16), 'fore_r': (62, 0, 0), 'fore_l': (62, 0, 0), 'hand_r': (-6, 0, 0), 'hand_l': (-6, 0, 0), 'jaw': (-6, 0, 0),
          'mantle_r': (6, 0, 5), 'mantle_l': (6, 0, -5)}
for _d, _s in (('r', 1), ('l', -1)):
    for _f in range(4):
        STANCE[f'finger_{_d}{_f}'] = (0, 0, -_s * 30)
        STANCE[f'tip_{_d}{_f}'] = (0, 0, -_s * 32)
TINT = {mesh.BONE: (.93, .9, .86), mesh.HORN: (.55, .5, .55), mesh.SINEW: (.75, .45, .5), mesh.PLATE: (.72, .42, .5), mesh.CLOTH: (.5, .3, .42), mesh.ROPE: (.85, .75, .55), mesh.PAPER: (1, 1, 1),
        mesh.GLOW: (1, .85, .5), mesh.BLADE: (1, .8, .75), mesh.MASK: (.95, .93, .95), mesh.MANE: (.62, .35, .48), mesh.TRIM: (.95, .75, .6), mesh.MIRROR: (.8, .85, .95)}


def turn(deg):
    x, y, z = (math.radians(a) for a in deg)
    X = np.array([[1, 0, 0], [0, math.cos(x), -math.sin(x)], [0, math.sin(x), math.cos(x)]])
    Y = np.array([[math.cos(y), 0, math.sin(y)], [0, 1, 0], [-math.sin(y), 0, math.cos(y)]])
    Z = np.array([[math.cos(z), -math.sin(z), 0], [math.sin(z), math.cos(z), 0], [0, 0, 1]])
    return Z @ Y @ X


def placed(stance):
    M = {}
    for name, (_, parent, pivot) in mesh.bones.items():
        R0, t0 = M[parent] if parent else (np.eye(3), np.zeros(3))
        R, p = turn(stance.get(name, (0, 0, 0))), np.array(pivot)
        M[name] = (R0 @ R, t0 + R0 @ (p - R @ p))
    return M


def shot(layers, yaw, pitch, size=(700, 800), stance=STANCE, skip=(), only=None, centre=(0, 66, 0), tall=190, slope=0.0):
    W, H = size
    img, zbuf, idb = np.ones((H, W, 3)) * .8, np.full((H, W), 1e9), np.zeros((H, W), int)
    M = placed(stance)
    V = turn((pitch, 0, 0)) @ turn((0, yaw, 0))
    k = H / tall
    L = np.array([-.45, .7, -.55]) / 1.0
    L = V @ (L / np.linalg.norm(L))
    for gi, (name, layer, G, flip) in enumerate(mesh.grids):
        if layer not in layers or name.startswith(tuple(skip)) and skip or only and not name.startswith(tuple(only)):
            continue
        R, t = M[name]
        P = (G[..., :3] @ R.T + t - centre) @ V.T
        N = G[..., 3:6] @ R.T @ V.T
        x, y, z = W / 2 - P[..., 0] * k * -1, H / 2 - P[..., 1] * k, P[..., 2]
        x = W / 2 + P[..., 0] * k * -1  # seen from the front its right hand is on our left
        z = P[..., 2]
        mat = int(G[0, 0, 9])
        lit = np.clip(N @ L, 0, 1)
        t = G[..., 8] - .5
        shade = np.clip(.32 + .68 * lit + t * .5, 0, 1.15)
        if mat == mesh.GLOW:
            shade = np.ones_like(shade) * 1.1
        for r in range(G.shape[0] - 1):
            for c in range(G.shape[1] - 1):
                q = ((r, c), (r, c + 1), (r + 1, c + 1), (r + 1, c))
                for tri in ((q[0], q[1], q[2]), (q[0], q[2], q[3])):
                    X, Y, Z, S = ([a[i] for i in tri] for a in (x, y, z, shade))
                    det = (X[1] - X[0]) * (Y[2] - Y[0]) - (X[2] - X[0]) * (Y[1] - Y[0])
                    if abs(det) < 1e-9 or (det > 0) != flip:
                        continue
                    x0, x1 = max(int(min(X)), 0), min(int(max(X)) + 1, W - 1)
                    y0, y1 = max(int(min(Y)), 0), min(int(max(Y)) + 1, H - 1)
                    if x0 > x1 or y0 > y1:
                        continue
                    yy, xx = np.mgrid[y0:y1 + 1, x0:x1 + 1]
                    b = ((xx - X[0]) * (Y[2] - Y[0]) - (X[2] - X[0]) * (yy - Y[0])) / det
                    g = ((X[1] - X[0]) * (yy - Y[0]) - (xx - X[0]) * (Y[1] - Y[0])) / det
                    a = 1 - b - g
                    zz = a * Z[0] + b * Z[1] + g * Z[2]
                    ok = (a >= -1e-4) & (b >= -1e-4) & (g >= -1e-4) & (zz < zbuf[y0:y1 + 1, x0:x1 + 1])
                    if ok.any():
                        zbuf[y0:y1 + 1, x0:x1 + 1][ok] = zz[ok]
                        sh = a * S[0] + b * S[1] + g * S[2]
                        img[y0:y1 + 1, x0:x1 + 1][ok] = (np.floor(sh * 6 + .5) / 6)[ok][:, None] * .6 * np.array(TINT[mat]) + sh[ok][:, None] * .4 * np.array(TINT[mat])
                        idb[y0:y1 + 1, x0:x1 + 1][ok] = gi + 1
    ink = np.zeros((H, W), bool)
    for ax in (0, 1):
        for sh in (1, -1):
            o = np.roll(zbuf, sh, ax)
            ink |= (o - zbuf > 2.2) & (zbuf < 1e8)
    img[ink] = (.08, .05, .1)
    return Image.fromarray((np.clip(img, 0, 1) * 255).astype(np.uint8))


def sheet(shots, cols, path):
    w, h = shots[0].size
    out = Image.new('RGB', (w * cols, h * ((len(shots) + cols - 1) // cols)))
    for i, s in enumerate(shots):
        out.paste(s, (i % cols * w, i // cols * h))
    out.save(path)


def look(folder):
    os.makedirs(folder, exist_ok=True)
    skip = ('w_',)
    a, b = {1, 2, 3, 4}, {1, 2, 3, 4, 5}
    sheet([shot({1, 2, 3}, y, 6, (640, 760), skip=skip, centre=(0, 76, 0), tall=180) for y in (20, -35, 200)], 3, folder + '/three.png')
    sheet([shot(a, y, 3, (560, 760), skip=skip, centre=(0, 40, 0), tall=250) for y in (15, -40, 200)], 3, folder + '/four.png')
    sheet([shot(b, y, 3, (900, 860), skip=skip, centre=(0, 50, 0), tall=290) for y in (12, -40)], 2, folder + '/five.png')
    weapons = [['w_sword'], ['w_totsuka', 'w_yata'], ['w_blade', 'w_magatama'], ['w_spear'], ['w_bow', 'w_arrow'], ['w_shuriken'], ['w_float']]
    out = []
    for w in weapons:
        rest = [n for n in mesh.bones if n.startswith('w_') and not n.startswith(tuple(w))]
        out.append(shot({1, 2, 3}, -28, 8, (520, 560), skip=tuple(rest) or ('zz',), centre=(0, 62, -10), tall=215, stance=dict(STANCE, arm_r=(48, 4, 18), hand_r=(-30, 0, 0), arm_l=(60, 0, -10), fore_l=(26, 0, 0))))
    sheet(out, 4, folder + '/arms.png')
