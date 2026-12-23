"""Smooth shapes for the giant (gen_giant.py): lofts, tubes, petals and cloth, each a grid of places with what the shader needs.

Lengths are pixels (16 to a block), front is -z, up is +y, its right hand is at +x. A vertex carries: place (3), way out (3),
u (0..1 across or round), v (pixels along), tone (0..1 painted light), material, along (0..1: how late in its own piece it
forms) and order (0..1: when its piece begins to form within its layer).
"""
import gzip
import math
import struct

import numpy as np

BONE, HORN, SINEW, PLATE, CLOTH, ROPE, PAPER, GLOW, BLADE, MASK, MANE, TRIM, MIRROR = range(13)

bones = {}   # name -> (index, parent name or None, pivot)
grids = []   # (bone name, layer, vertices (rows, cols, 12), flipped)


def bone(name, pivot, parent=None):
    bones[name] = (len(bones), parent, tuple(map(float, pivot)))
    return name


def unit(v):
    v = np.asarray(v, float)
    n = np.linalg.norm(v, axis=-1, keepdims=True)
    return v / np.where(n < 1e-9, 1, n)


def wide_to(a, R, C):
    """A number, a row, a column or a full table, as a table of R rows and C columns."""
    a = np.asarray(a, float)
    if a.ndim == 2 and a.shape[1] == C - 1 and a.shape[0] == R:
        a = np.concatenate([a, a[:, :1]], 1)
    return np.broadcast_to(a, (R, C))


def grid(name, layer, P, mat, order=0.0, tone=.5, along=None, u=None, v=None, closed=False, flip=False):
    """P: (rows, cols, 3) places, seen from the side where rows go up and columns go to the right. closed: the last column meets the first."""
    P = np.asarray(P, float)
    if closed:
        P = np.concatenate([P, P[:, :1]], 1)
    R, C = P.shape[:2]
    if along is None:
        along = np.linspace(0, 1, R)[:, None]
    if v is None:
        v = np.concatenate([[0], np.cumsum(np.linalg.norm(np.diff(P.mean(1), axis=0), axis=1))])[:, None]
    if u is None:
        u = np.linspace(0, 1, C)[None]
    dr = np.gradient(P, axis=0)
    if closed:
        ext = np.concatenate([P[:, -2:-1], P, P[:, 1:2]], 1)
        dc = (ext[:, 2:] - ext[:, :-2]) / 2
    else:
        dc = np.gradient(P, axis=1)
    X = np.cross(dc, dr)
    N = unit(X)
    small = np.linalg.norm(X, axis=-1) < 1e-6
    for r, near in ((0, 1), (R - 1, R - 2)):  # a pinched end has no way out of its own: its neighbour's
        if small[r].any() and R > 1:
            N[r] = unit(N[near] * .5 + unit((P[r] - P[near]).mean(0)))
    if flip:
        N = -N
    V = np.concatenate([P, N] + [np.array(wide_to(a, R, C))[..., None] for a in (u, v, tone, mat, along, order)], -1)
    grids.append((name, layer, V, flip))


def curve(pts, n):
    """A smooth line through pts, n places on it (Catmull-Rom by length)."""
    pts = np.asarray(pts, float)
    if len(pts) == 2:
        return pts[0] + (pts[1] - pts[0]) * np.linspace(0, 1, n)[:, None]
    d = np.concatenate([[0], np.cumsum(np.linalg.norm(np.diff(pts, axis=0), axis=1) ** .5)])
    P = np.concatenate([[2 * pts[0] - pts[1]], pts, [2 * pts[-1] - pts[-2]]])
    D = np.concatenate([[d[0] - (d[1] - d[0])], d, [d[-1] + (d[-1] - d[-2])]])
    out = []
    for t in np.linspace(0, d[-1], n):
        i = min(max(int(np.searchsorted(D, t, 'right')) - 1, 1), len(D) - 3)
        t0, t1, t2, t3 = D[i - 1:i + 3]
        p0, p1, p2, p3 = P[i - 1:i + 3]
        a1 = (t1 - t) / (t1 - t0) * p0 + (t - t0) / (t1 - t0) * p1
        a2 = (t2 - t) / (t2 - t1) * p1 + (t - t1) / (t2 - t1) * p2
        a3 = (t3 - t) / (t3 - t2) * p2 + (t - t2) / (t3 - t2) * p3
        b1 = (t2 - t) / (t2 - t0) * a1 + (t - t0) / (t2 - t0) * a2
        b2 = (t3 - t) / (t3 - t1) * a2 + (t - t1) / (t3 - t1) * a3
        out.append((t2 - t) / (t2 - t1) * b1 + (t - t1) / (t2 - t1) * b2)
    return np.array(out)


def frames(path, up):
    T = unit(np.gradient(path, axis=0))
    x = np.asarray(up, float)
    X = []
    for t in T:
        x = x - t * (x @ t)
        if np.linalg.norm(x) < 1e-6:
            x = np.cross(t, [1, 0, 0.3])
        x = x / np.linalg.norm(x)
        X.append(x)
    X = np.array(X)
    return T, X, np.cross(T, X)


def spread(vals, n):
    vals = np.atleast_1d(np.asarray(vals, float))
    return np.interp(np.linspace(0, 1, n), np.linspace(0, 1, len(vals)), vals)


def tube(name, layer, pts, wide, thick=None, mat=BONE, order=0.0, up=(0, 1, 0), n=None, k=8, shape='round', tone=.5, start=0.0, end=1.0, twist=0.0, straight=False):
    """A body along pts, wide (toward up) and thick (across it), numbers or lists along it. shape: round, lens (two edges) or box."""
    path = np.asarray(pts, float) if straight else curve(pts, n or max(4, int(len(pts) * 3)))
    n = len(path)
    w = spread(wide, n) / 2
    t = w if thick is None else spread(thick, n) / 2
    T, X, Y = frames(path, up)
    a = np.arange(k) / k * 2 * math.pi
    c, s = np.cos(a)[None], np.sin(a)[None]
    if shape == 'lens':
        s = s * (1 - .45 * np.abs(c))
    elif shape == 'box':
        c, s = np.sign(c) * np.abs(c) ** .5, np.sign(s) * np.abs(s) ** .5
    tw = np.linspace(0, twist, n)[:, None]
    cx, sx = c * w[:, None], s * t[:, None]
    A, B = cx * np.cos(tw) - sx * np.sin(tw), cx * np.sin(tw) + sx * np.cos(tw)
    P = path[:, None] + X[:, None] * A[..., None] + Y[:, None] * B[..., None]
    ln = np.concatenate([[0], np.cumsum(np.linalg.norm(np.diff(path, axis=0), axis=1))])
    grid(name, layer, P, mat, order, tone, start + (end - start) * (ln / ln[-1])[:, None], u=np.linspace(0, 1, k + 1)[None], v=ln[:, None], closed=True)
    return path


def ball(name, layer, at, r, mat=BONE, order=0.0, k=10, m=6, tone=.5):
    r = np.broadcast_to(np.asarray(r, float), 3)
    th = np.linspace(0, math.pi, m + 1)
    ph = np.arange(k) / k * 2 * math.pi
    P = np.stack([np.sin(th)[:, None] * np.cos(ph)[None], np.cos(th)[:, None] * np.ones((1, k)), np.sin(th)[:, None] * np.sin(ph)[None]], -1) * r + np.asarray(at, float)
    grid(name, layer, P, mat, order, tone, along=np.linspace(.2, .8, m + 1)[:, None], closed=True)


def ring(name, layer, centre, axis, r, thick, mat=GLOW, order=0.0, n=28, k=6, tone=.7, squash=1.0, up=(0, 1, 0)):
    """A hoop round axis; forms round its circle."""
    z = unit(axis)
    x = unit(np.cross(up, z)) if abs(np.dot(unit(up), z)) < .95 else unit(np.cross([1, 0, 0], z))
    y = np.cross(z, x)
    a = np.linspace(0, 2 * math.pi, n + 1)
    path = np.asarray(centre, float) + (x[None] * np.cos(a)[:, None] + y[None] * np.sin(a)[:, None] * squash) * r
    b = np.arange(k) / k * 2 * math.pi
    out = unit(path - np.asarray(centre, float))
    P = path[:, None] + (out[:, None] * np.cos(b)[None, :, None] - z[None, None] * np.sin(b)[None, :, None] * -1) * thick / 2
    grid(name, layer, P, mat, order, tone, closed=True, flip=True)


def petal(name, layer, root, tip, out, wide, mat=PLATE, order=0.0, curl=.25, cup=.3, rows=9, cols=5, thick=1.2, point=.8, tone=.5, bulge=.45, start=0.0, end=1.0, side=0.0):
    """A leaf from root to tip whose face looks toward out; curl bends its end outward, cup folds its sides back, side bows it sideways."""
    root, tip, out = (np.asarray(x, float) for x in (root, tip, out))
    axis = tip - root
    L = np.linalg.norm(axis)
    y = axis / L
    z = unit(out - y * (out @ y))
    x = np.cross(y, z)
    t = np.linspace(0, 1, rows)
    s = np.linspace(-1, 1, cols)
    w = np.where(t < bulge, .55 + .45 * np.sin(t / bulge * math.pi / 2), np.cos(np.clip((t - bulge) / (1 - bulge), 0, 1) * math.pi / 2) ** point)
    w = np.maximum(w, .02)
    c = root + y * (t * L)[:, None] + z * (L * curl * t ** 2.4 - L * .06 * np.sin(t * math.pi))[:, None] + x * (side * L * np.sin(t * math.pi))[:, None]
    P = c[:, None] + x * (s[None] * w[:, None] * wide / 2)[..., None] - z * (cup * wide / 2 * (np.abs(s)[None] ** 1.7) * w[:, None])[..., None]
    B = P - z * (thick * np.minimum(1, w * 3))[:, None, None]
    al, uu, vv = start + (end - start) * t[:, None], (s * .5 + .5)[None], (t * L)[:, None]
    grid(name, layer, P, mat, order, tone + .08 * t[:, None], al, u=uu, v=vv)
    grid(name, layer, B, mat, order, tone - .16, al, u=uu, v=vv, flip=True)
    for edge in (0, cols - 1):
        grid(name, layer, np.stack([P[:, edge], B[:, edge]], 1), TRIM, order, .8, al, u=np.zeros((1, 2)), v=vv, flip=edge == 0)
    return P


def cloth(name, layer, P, mat=CLOTH, order=0.0, tone=.5, along=None):
    """Something thin: the same places seen from both sides."""
    grid(name, layer, P, mat, order, tone, along)
    grid(name, layer, P, mat, order, tone - .12, along, flip=True)


def save(path):
    """The game reads this (client/giant/GiantMesh). Numbers are big-endian."""
    out = bytearray(b'NGM1')
    out += struct.pack('>H', len(bones))
    names = list(bones)
    for name in names:
        _, parent, pivot = bones[name]
        raw = name.encode()
        out += struct.pack('>H', len(raw)) + raw + struct.pack('>h3f', names.index(parent) if parent else -1, *pivot)
    out += struct.pack('>I', len(grids))
    for name, layer, V, flip in grids:
        R, C = V.shape[:2]
        out += struct.pack('>HBHHB', bones[name][0], layer, R, C, int(flip))
        a = V.reshape(-1, 12)
        rec = np.zeros(len(a), dtype=[('p', '>i2', 3), ('n', 'i1', 3), ('u', 'u1'), ('v', '>u2'), ('m', 'u1', 4)])
        rec['p'] = np.clip(np.round(a[:, 0:3] * 64), -32767, 32767)
        rec['n'] = np.round(a[:, 3:6] * 127)
        rec['u'] = np.clip(np.round(a[:, 6] * 255), 0, 255)
        rec['v'] = np.clip(np.round(a[:, 7] * 64), 0, 65535)
        rec['m'] = np.stack([np.clip(np.round(a[:, 8] * 255), 0, 255), a[:, 9] * 16, np.clip(np.round(a[:, 10] * 255), 0, 255), np.clip(np.round(a[:, 11] * 255), 0, 255)], 1)
        out += rec.tobytes()
    with open(path, 'wb') as f:
        f.write(gzip.compress(bytes(out), 9, mtime=0))
    quads = sum((V.shape[0] - 1) * (V.shape[1] - 1) for _, _, V, _ in grids)
    return len(names), len(grids), quads
