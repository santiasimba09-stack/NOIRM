"""The kit NOIRM's hair is built with (gen_hair.py has the styles): a LOCK is one big tapered strand bundle, the way
anime draws hair. It has a middle line (a few points, smoothed), a width, a RIDGE that stands proud along its middle (so one side
is lit and the other is in shadow), and a sharp tip. Around every lock goes an inked outline.

The game builds the very same shape from the same numbers (com.noirm.client.HairMesh), so keep `rings` here and there alike.

Head model pixels: the head is the box x -4..4, y -8..0, z -4..4; y points down, the face looks towards -z, +x is the character's
left. A point is mostly given as S(az, el, h): az 0 = the face, 90 = their left, 180 = the back; el 90 = the top of the head;
h = how far above the cap, a rounded box that lies .7 px over the skin.
"""
import math

import numpy as np

PX = 8                     # texture pixels per model pixel, the same as the skin's
CAP = 4.70                 # half the size of the rounded cap the hair lies on
CENTRE = np.array([0.0, -4.0, 0.0])
OUTLINE = 0.11             # how far the ink stands out around a lock, in model pixels


def V(*p):
    return np.array(p, float)


def unit(v):
    v = np.asarray(v, float)
    return v / (np.linalg.norm(v) + 1e-9)


def _on_cap(d, h):
    r = (np.sum(np.abs(d / CAP) ** 8.0)) ** (-1 / 8.0)
    return CENTRE + d * (r + h)


def S(az, el, h=0.0):
    """A point over the head, by angles."""
    a, e = math.radians(az), math.radians(el)
    return _on_cap(V(math.sin(a) * math.cos(e), -math.sin(e), -math.cos(a) * math.cos(e)), h)


def On(x, y, z, h=0.0):
    """The point of the cap under (x, y, z): for laying locks on the back and the sides by eye."""
    return _on_cap(unit(V(x, y + 4.0, z)), h)


def spline(points, n):
    """A smooth line through the points, as n + 1 points (Catmull-Rom)."""
    P = [np.array(p, float) for p in points]
    Q = [2 * P[0] - P[1]] + P + [2 * P[-1] - P[-2]]
    m = len(P) - 1
    out = []
    for i in range(n + 1):
        t = i / n * m
        k = min(int(t), m - 1)
        u = t - k
        a, b, c, d = Q[k:k + 4]
        out.append(.5 * ((2 * b) + (-a + c) * u + (2 * a - 5 * b + 4 * c - d) * u * u + (-a + 3 * b - 3 * c + d) * u ** 3))
    return np.array(out)


def profile(t, bulge, base, tip):
    """How wide the lock is at t (0 root .. 1 tip), against its widest."""
    if t < bulge:
        return base + (1 - base) * math.sin(t / bulge * math.pi / 2)
    return max(0.0, math.cos((t - bulge) / (1 - bulge) * math.pi / 2)) ** 1.05 * (1 - tip) + tip


def rings(lock, seg=None):
    """The lock's cross-sections: (middle line, [left edge, ridge, right edge] at each point, the way it faces at each point)."""
    seg = seg or lock["n"]
    C = spline(lock["p"], seg)
    D = np.gradient(C, axis=0)
    out, normals, N = [], [], None
    up, centre = lock.get("up"), lock.get("c")
    for i, c in enumerate(C):
        k = profile(i / seg, lock["b"], lock["base"], lock["tip"])
        if i == seg:
            k = max(k, .02)
        d = unit(D[i])
        if up is not None:
            o = unit(up)
        elif centre is not None:
            o = unit(c - np.array(centre))
        else:
            o = unit(V(c[0], c[1] + 4 if c[1] < -2 else 0, c[2]))   # away from the head; level with it below the ears
        a = o - d * (o @ d)
        if np.linalg.norm(a) < .45 and N is not None:
            a = N - d * (N @ d)
        elif np.linalg.norm(a) < .2:
            a = V(0, -1, .3)
            a = a - d * (a @ d)
        a = unit(a) if N is None else unit(unit(a) * .6 + (N - d * (N @ d)) * .4)
        a = unit(a - d * (a @ d))
        N = a
        s = np.cross(d, a)
        w, t = lock["w"] * k / 2, lock["t"] * (k * .8 + (.2 if i < seg else 0))
        out.append((c - s * w, c + a * t, c + s * w))
        normals.append(a)
    return C, out, normals


# ---------------------------------------------------------------------------
# The paint: one small atlas for every lock. Each cell is a lock laid flat: root at the top, tip at the bottom, the ridge at
# .58 of its width. Not colours but which TONE a pixel has (red), how far along the lock it is (green) and across it (blue);
# the game mixes the hair colour in (client/HairTextures).
# ---------------------------------------------------------------------------

SHINE, BASE, SHADOW, DARK, INK, OUTLINE_TONE = range(6)     # the hair's own colours
ACCENT, ACCENT_DARK, GOLD, GOLD_DARK, STEEL, STEEL_DARK, CLOTH, CLOTH_DARK, BLACK, BLACK_DARK = range(6, 16)   # what is tied into it
TONE_STEP = 12              # red = tone x 12
ATLAS_W, ATLAS_H = 512, 256
WIDTHS = (10, 15, 21, 28)
LENGTHS = (12, 18, 26, 38, 56, 84)
VARIANTS = 2
RIDGE = .58


def paint(w, length, lit, rng):
    """One lock's tones: lit left of the ridge, shadow right of it, ink towards the tip, a jagged dark root, one shine band."""
    L = length / PX
    u, v = (np.arange(w) + .5) / w, (np.arange(length) + .5) / PX
    U, Y = np.meshgrid(u, v)
    T = Y / L
    k = np.full(U.shape, BASE)
    k[U > RIDGE] = SHADOW
    k[(U > RIDGE) & (T > .55 + .5 * (1 - U))] = DARK
    teeth = max(1, round(w / 8))
    jag = np.abs(((U * teeth + rng.random() * .3) % 1) - .5) * 2
    k[Y < .25 + .6 * jag] = DARK
    k[(Y >= .25 + .6 * jag) & (Y < .7 + 1.1 * jag) & (k < DARK)] = SHADOW
    if lit and L > 1.6:
        c = (.30 + (rng.random() - .5) * .16) * L + .5
        half = min(.55, .10 * L)
        k[(Y > c - half + .9 * jag) & (Y < c + half - .25 * jag) & (U > .10) & (U < .52)] = SHINE
    k[(U < .10) & (T > .30)] = SHADOW
    if not lit:
        k = np.clip(k + 1, 0, INK)
    return k, T, U


def atlas():
    """The atlas image (RGBA array) and its cells: [(x, y, w, h, width px, length px, lit)]; the first 16 are plain tones."""
    img = np.zeros((ATLAS_H, ATLAS_W, 4), np.uint8)
    cells = []
    for tone in range(16):
        x = tone * 6
        img[0:6, x:x + 6] = (tone * TONE_STEP, 128, 128, 255)
        cells.append((x + 1, 1, 4, 4, 0, 0, 0))
    x, y, row = 0, 7, 0
    rng = np.random.default_rng(3)
    for length in LENGTHS[::-1]:
        for lit in (1, 0):
            for _ in range(VARIANTS):
                for w in WIDTHS:
                    if x + w + 1 > ATLAS_W:
                        x, y, row = 0, y + row, 0
                    assert y + length <= ATLAS_H, "the hair atlas is full"
                    k, T, U = paint(w, length, lit, rng)
                    img[y:y + length, x:x + w] = np.stack([k * TONE_STEP, np.clip(T * 255, 0, 255), np.clip(U * 255, 0, 255),
                                                          np.full(k.shape, 255)], -1).astype(np.uint8)
                    cells.append((x, y, w, length, w, length, lit))
                    x, row = x + w + 1, max(row, length + 1)
    return img, cells


CELLS = atlas()[1]


def cell_for(width, length, lit, pick):
    """The painted cell closest to a lock's own size."""
    w = min(range(len(WIDTHS)), key=lambda i: abs(math.log(WIDTHS[i] / (width * PX))))
    n = min(range(len(LENGTHS)), key=lambda i: abs(math.log(LENGTHS[i] / max(4, length * PX))))
    from_top = len(LENGTHS) - 1 - n
    return 16 + from_top * 2 * VARIANTS * len(WIDTHS) + (0 if lit else 1) * VARIANTS * len(WIDTHS) + (pick % VARIANTS) * len(WIDTHS) + w


# ---------------------------------------------------------------------------
# Building a style
# ---------------------------------------------------------------------------

class Hair:
    """A hairstyle being built. Locks made while `front` is set are its fringe (the player can swap that for another one)."""

    def __init__(self, sid, seed=1, shards=.9):
        self.id, self.locks, self.front, self.shards = sid, [], False, shards
        self.rng = np.random.default_rng(seed)
        self.cap = self.scalp = None

    def hairline(self, front=44, side=12, back=-24, tone=1, lift=-.04, shaved=None):
        """The hair on the scalp: how low it reaches on the forehead, over the ears and at the nape (el angles). shaved: the
        same for hair cut to the skin, which is only painted on the head."""
        self.cap = {"line": self.line(front, side, back), "tone": 1 + tone, "h": lift}
        self.scalp = {"line": self.forehead(self.line(*shaved) if shaved else self.cap["line"]), "tone": 2}

    @staticmethod
    def forehead(line, middle=.95, temple=.62, corner=1.7):
        """A hairline on the forehead, in model pixels under the top edge: a low middle, higher at the temples, then down before the
        ears. Painted only: under a fringe it is the shade at the roots, and hair that is tied back still starts somewhere."""
        out = list(line)
        for i, az in enumerate(range(0, 360, 15)):
            a = abs((az + 180) % 360 - 180)
            if a <= 45:
                x = 4 * math.tan(math.radians(a))
                k = x / 2.4
                d = middle + (temple - middle) * k if k < 1 else temple + (corner - temple) * (x - 2.4) / 1.6
                out[i] = round(min(out[i], math.degrees(math.atan2(4 - d, math.hypot(x, 4)))), 1)
        return out

    @staticmethod
    def line(front, side, back):
        def at(az):
            a = abs((az + 180) % 360 - 180)
            if a <= 45:
                return front
            if a < 65:
                return front + (side - front) * (a - 45) / 20
            return side if a < 100 else side + (back - side) * min(1, (a - 100) / 40)
        return [round(at(az), 1) for az in range(0, 360, 15)]

    def lock(self, pts, w, t=None, tone=0, seg=7, bulge=.35, tip=0.0, up=None, base=.75, split=True, centre=None, swing=None,
             pivot=None, solid=None, shard=False):
        """pts: the middle line. w: the widest, in model pixels. t: how proud the ridge stands. bulge: where it is widest.
        tone 1: a lower row, one tone darker and without shine. solid: one plain tone (ties and bands)."""
        t = w * .32 if t is None else t
        lock = {"p": [np.array(p, float) for p in pts], "w": w, "t": t, "n": seg, "b": bulge, "base": base, "tip": tip}
        if up is not None:
            lock["up"] = unit(up)
        if centre is not None:
            lock["c"] = np.array(centre, float)
        C, _, normals = rings(lock)
        length = float(np.sum(np.linalg.norm(np.diff(C, axis=0), axis=1)))
        lock["cell"] = solid if solid is not None else cell_for(w, length, not tone, int(self.rng.integers(0, 8)))
        if self.front:
            lock["front"] = True
        if shard:
            lock["shard"] = True
        hangs = max(p[1] for p in lock["p"]) > 1.2
        lock["swing"] = swing if swing is not None else .85 if hangs else .3 if self.front else .16
        if pivot is not None:
            lock["pivot"] = np.array(pivot, float)
        self.locks.append(lock)
        if split and w > 2.0 and tip < .3 and self.rng.random() < self.shards:
            # one or two thin shards leave the lock before its tip
            sides = (-1, 1) if self.rng.random() < .55 else (int(self.rng.choice((-1, 1))),)
            for g in sides:
                c0, c1, c2 = C[int(seg * .38)], C[int(seg * .72)], C[-1]
                side = unit(np.cross(unit(c2 - c0), normals[-1])) * g
                reach = .60 + .28 * self.rng.random()
                self.lock([c0 + side * w * .16, c1 + side * w * (.42 + .1 * self.rng.random()),
                           c0 + (c2 - c0) * reach + side * w * (.62 + .30 * self.rng.random())],
                          w * .46, t * .6, tone, 4, .3, 0, normals[-1], .8, False, None, lock["swing"],
                          pivot if pivot is not None else pts[0], shard=True)

    def json(self):
        def num(v):
            return round(float(v), 3)
        out = []
        for lock in self.locks:
            o = {"p": [[num(v) for v in p] for p in lock["p"]], "w": num(lock["w"]), "t": num(lock["t"]), "n": lock["n"],
                 "b": num(lock["b"]), "base": num(lock["base"]), "tip": num(lock["tip"]), "cell": int(lock["cell"]),
                 "swing": num(lock["swing"])}
            for key in ("up", "c", "pivot"):
                if key in lock:
                    o[key] = [num(v) for v in lock[key]]
            for key in ("front", "shard"):
                if lock.get(key):
                    o[key] = True
            out.append(o)
        return {"id": self.id, "cap": self.cap, "scalp": self.scalp, "locks": out}


# ---------------------------------------------------------------------------
# A picture of it (the creator's style buttons, and contact sheets to look at while drawing)
# ---------------------------------------------------------------------------

def ramp(rgb):
    """The hair's six tones from its colour (0..1): shine, base, shadow, dark, ink and the outline. The same sums as client/HairTextures."""
    c = np.array(rgb, float)
    luma = c @ (.299, .587, .114)
    lift = max(0.0, 1 - luma / .22)                          # black hair is drawn as a dark blue-grey, or its shape is lost
    base = c + (np.array((.225, .215, .27)) - c) * lift * .8
    top = max(base.max(), 1e-3)
    sat = (top - base.min()) / top
    shine = base + (base / top * .5 + np.array((.5, .49, .48)) - base) * (.52 + .2 * luma)      # its own colour, bleached
    shadow = base * (np.array((.66, .66, .70)) * (1 - sat) + np.array((.72, .60, .62)) * sat)   # colours turn warm in the dark
    dark = base * (np.array((.38, .38, .42)) * (1 - sat) + np.array((.44, .32, .36)) * sat)
    ink = base * (.14, .11, .13)
    return np.array([shine, base, shadow, dark, ink, ink * .4 + np.array((8, 5, 8)) / 255 * .6])


def quads(style, seg_scale=1.0):
    """Every face to draw: (4 points, 4 uv in atlas pixels, normal, ink?)."""
    out = []
    cap = style["cap"]
    if cap:
        x, y, w, h = CELLS[cap["tone"]][:4]
        uv = np.full((4, 2), 0.0) + (x + w / 2, y + h / 2)
        line = cap["line"]
        for i in range(24):
            for k in range(6):
                l0, l1 = line[i], line[(i + 1) % 24]
                e = [90 - (90 - l0) * k / 6, 90 - (90 - l1) * k / 6, 90 - (90 - l1) * (k + 1) / 6, 90 - (90 - l0) * (k + 1) / 6]
                P = np.array([S(i * 15, e[0], cap["h"]), S(i * 15 + 15, e[1], cap["h"]), S(i * 15 + 15, e[2], cap["h"]), S(i * 15, e[3], cap["h"])])
                n = unit(np.cross(P[2] - P[0], P[3] - P[1]))
                out.append((P, uv, n if n @ (P.mean(0) - CENTRE) > 0 else -n, False))
    ink = CELLS[OUTLINE_TONE]
    ink_uv = np.full((4, 2), 0.0) + (ink[0] + 2, ink[1] + 2)
    for lock in style["locks"]:
        seg = max(2, round(lock["n"] * seg_scale))
        C, R, _ = rings({**lock, "up": np.array(lock["up"]) if "up" in lock else None}, seg)
        D = np.gradient(C, axis=0)
        x, y, w, h = CELLS[lock["cell"]][:4]
        at = np.concatenate([[0], np.cumsum(np.linalg.norm(np.diff(C, axis=0), axis=1))])
        at = at / at[-1]
        us = (x + .2, x + .2 + RIDGE * (w - .4), x + w - .2, x + .62 * w)
        far = []
        for i in range(seg + 1):
            far.append([p + unit(p - C[i]) * OUTLINE + (unit(D[i]) * OUTLINE * 1.5 if i == seg else 0) for p in R[i]])
        for i in range(seg):
            v0, v1 = y + .2 + at[i] * (h - .4), y + .2 + at[i + 1] * (h - .4)
            for j in range(3):
                j1 = (j + 1) % 3
                P = np.array([R[i][j], R[i][j1], R[i + 1][j1], R[i + 1][j]])
                n = np.cross(P[2] - P[0], P[3] - P[1])
                if np.linalg.norm(n) < 1e-7:
                    continue
                n = unit(n)
                away = P.mean(0) - np.concatenate([R[i], R[i + 1]]).mean(0)
                n = n if n @ away > 0 else -n
                u0, u1 = (us[j], us[j1]) if j < 2 else (us[2], us[3])
                out.append((P, np.array([(u0, v0), (u1, v0), (u1, v1), (u0, v1)]), n, False))
                out.append((np.array([far[i][j], far[i][j1], far[i + 1][j1], far[i + 1][j]]), ink_uv, n, True))
    return out


def scalp_faces(style):
    """The hair painted on the head itself, as little squares on its box (in the game this is part of the skin)."""
    out, scalp = [], style.get("scalp")
    if not scalp:
        return out
    x, y = CELLS[scalp["tone"]][:2]
    uv = np.full((4, 2), 0.0) + (x + 2, y + 2)
    e, n = 4.03, 16
    for axis in range(3):
        for sign in (-1, 1):
            u, v = [k for k in range(3) if k != axis]
            for i in range(n):
                for j in range(n):
                    P = np.zeros((4, 3))
                    P[:, axis] = sign * e
                    for k, (di, dj) in enumerate(((0, 0), (1, 0), (1, 1), (0, 1))):
                        P[k, u], P[k, v] = -e + 2 * e * (i + di) / n, -e + 2 * e * (j + dj) / n
                    m = P.mean(0)
                    az = math.degrees(math.atan2(m[0], -m[2])) % 360
                    el = math.degrees(math.atan2(-m[1], math.hypot(m[0], m[2])))
                    line = scalp["line"]
                    f = az / 15
                    low = line[int(f) % 24] * (1 - f % 1) + line[(int(f) + 1) % 24] * (f % 1)
                    if el >= low:
                        normal = np.zeros(3)
                        normal[axis] = sign
                        out.append((P + CENTRE, uv, normal, False))
    return out


LIGHTS = [unit(V(.2, -1, -.7)), unit(V(-.2, -1, .7))]


def draw(faces, colours, size, scale, centre, yaw=0, pitch=0, ss=2, boxes=()):
    """Draws the faces (and flat boxes) from the front turned by yaw and pitch. colours: tone -> rgb 0..1. Returns RGBA 0..1."""
    img, _ = atlas()
    tone_of = img[..., 0] // TONE_STEP
    W = size * ss
    rgb, zbuf = np.zeros((W, W, 3), np.float32), np.full((W, W), 1e9, np.float32)
    a, b = math.radians(yaw), math.radians(pitch)
    M = np.array([[1, 0, 0], [0, math.cos(b), -math.sin(b)], [0, math.sin(b), math.cos(b)]]) @ np.array(
        [[math.cos(a), 0, math.sin(a)], [0, 1, 0], [-math.sin(a), 0, math.cos(a)]])
    s = scale * ss
    todo = [(P, uv, n, ink, None) for P, uv, n, ink in faces]
    for (x0, y0, z0, x1, y1, z1), c in boxes:
        q = [V(x, y, z) for x in (x0, x1) for y in (y0, y1) for z in (z0, z1)]
        for i, n in (((0, 1, 3, 2), (-1, 0, 0)), ((4, 6, 7, 5), (1, 0, 0)), ((0, 4, 5, 1), (0, -1, 0)), ((2, 3, 7, 6), (0, 1, 0)),
                     ((0, 2, 6, 4), (0, 0, -1)), ((1, 5, 7, 3), (0, 0, 1))):
            todo.append((np.array([q[k] for k in i]), np.zeros((4, 2)), V(*n), False, np.array(c)))
    for P, uv, n, ink, flat in todo:
        facing = (M @ n)[2]
        if (facing <= .02) if ink else (facing > .15 and flat is None):
            continue
        q = (P - centre) @ M.T
        light = 1.0 if ink else min(1.0, (min(1.0, (max(0, n @ LIGHTS[0]) + max(0, n @ LIGHTS[1])) * .6 + .4)) * 1.22)
        X, Y, Z = q[:, 0] * s + W / 2, q[:, 1] * s + W / 2, q[:, 2]
        for i, j, k in ((0, 1, 2), (0, 2, 3)):
            area = (X[j] - X[i]) * (Y[k] - Y[i]) - (X[k] - X[i]) * (Y[j] - Y[i])
            if abs(area) < 1e-6:
                continue
            x0, x1 = max(0, int(min(X[i], X[j], X[k]))), min(W, int(max(X[i], X[j], X[k])) + 2)
            y0, y1 = max(0, int(min(Y[i], Y[j], Y[k]))), min(W, int(max(Y[i], Y[j], Y[k])) + 2)
            if x0 >= x1 or y0 >= y1:
                continue
            gx, gy = np.arange(x0, x1)[None, :] + .5, np.arange(y0, y1)[:, None] + .5
            wj = ((gx - X[i]) * (Y[k] - Y[i]) - (X[k] - X[i]) * (gy - Y[i])) / area
            wk = ((X[j] - X[i]) * (gy - Y[i]) - (gx - X[i]) * (Y[j] - Y[i])) / area
            wi = 1 - wj - wk
            z = wi * Z[i] + wj * Z[j] + wk * Z[k]
            sl = (slice(y0, y1), slice(x0, x1))
            on = (wi >= -1e-4) & (wj >= -1e-4) & (wk >= -1e-4) & (z < zbuf[sl])
            if not on.any():
                continue
            if flat is not None:
                col = np.broadcast_to(flat, on.shape + (3,))
            else:
                tx = np.clip((wi * uv[i, 0] + wj * uv[j, 0] + wk * uv[k, 0]).astype(int), 0, ATLAS_W - 1)
                ty = np.clip((wi * uv[i, 1] + wj * uv[j, 1] + wk * uv[k, 1]).astype(int), 0, ATLAS_H - 1)
                col = colours[tone_of[ty, tx]]
            rgb[sl][on] = (col * light)[on]
            zbuf[sl][on] = z[on]
    out = np.concatenate([rgb, (zbuf < 1e8)[..., None].astype(np.float32)], -1)
    return out.reshape(size, ss, size, ss, 4).mean((1, 3))
