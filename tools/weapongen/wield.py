"""wield.py: animations for armed fighters, written by where the weapon is instead of by joint angles.

A key says where the main hand's fist is, where the weapon points and what the body does; this module finds the
shoulder, the elbow and the wrist for every tick (the wrist is the game's "right_item"/"left_item" bone, read by
client/wear/Drawing). So a cut travels along a real arc, both hands stay on a long grip, and the edge leads.

Space (pixels, the fighter looking ahead): (right, up, ahead) from the middle of the chest, 4 px under the shoulders.
A fist reaches about 10 px from its shoulder at (+-5, 2, 0). Directions are any length.
"""
import json
import os

import numpy as np

OUT = "src/main/resources/assets/noirm/player_animation"
D = np.pi / 180
TILT = 10 * D  # how the solid models lean in the hand (gen_3d.py's display)
CHEST = 4.0


def V(*a):
    return np.array(a, float)


def unit(v):
    n = np.linalg.norm(v)
    return v / n if n > 1e-9 else v


def model(v):
    """(right, up, ahead) as a direction of the model: x to its left, y down, z back."""
    return V(-v[0], -v[1], -v[2])


def rot(x, y, z):
    cx, sx, cy, sy, cz, sz = np.cos(x), np.sin(x), np.cos(y), np.sin(y), np.cos(z), np.sin(z)
    return np.array([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]]) @ np.array([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]]) \
        @ np.array([[1, 0, 0], [0, cx, -sx], [0, sx, cx]])


def euler(m, near=None):
    """ZYX angles of a rotation; of the two ways to write it, and their turns, the one nearest `near`."""
    sy = np.clip(-m[2, 0], -1, 1)
    y = np.arcsin(sy)
    if abs(sy) < .9999:
        x, z = np.arctan2(m[2, 1], m[2, 2]), np.arctan2(m[1, 0], m[0, 0])
    else:
        x, z = np.arctan2(-m[1, 2], m[1, 1]), 0.
    a = V(x, y, z)
    if near is None:
        return a
    best = None
    for c in (a, V(x + np.pi, np.pi - y, z + np.pi)):
        c = c + 2 * np.pi * np.round((near - c) / (2 * np.pi))
        d = np.abs(c - near).sum()
        if best is None or d < best[0]:
            best = (d, c)
    return best[1]


def frame(tip, edge):
    """A weapon's axes as columns: where it points, where its edge looks, its side."""
    t = unit(tip)
    e = edge - t * (edge @ t)
    if np.linalg.norm(e) < 1e-3:
        e = V(0, 1, 0) - t * t[1] if abs(t[1]) < .9 else V(0, 0, 1) - t * t[2]
    e = unit(e)
    return np.stack([t, e, np.cross(t, e)], 1)


# The weapon's axes in the forearm's own space with a straight wrist: it stands ahead of the fist, edge down the arm.
REST = frame(V(0, np.sin(TILT), -np.cos(TILT)), V(0, np.cos(TILT), np.sin(TILT)))


FLAT = frame(V(0, 0, -1), V(0, 1, 0))  # the same for models that do not lean (tonfa, claws)


def slerp(a, b, k):
    """From rotation matrix a to b."""
    r = a.T @ b
    c = np.clip((np.trace(r) - 1) / 2, -1, 1)
    w = np.arccos(c)
    if w < 1e-5:
        return b if k >= 1 else a
    if w > np.pi - 1e-3:
        ax = unit(np.sqrt(np.maximum(0, (np.diag(r) + 1) / 2)) + 1e-6)
    else:
        ax = V(r[2, 1] - r[1, 2], r[0, 2] - r[2, 0], r[1, 0] - r[0, 1]) / (2 * np.sin(w))
    w *= k
    K = np.array([[0, -ax[2], ax[1]], [ax[2], 0, -ax[0]], [-ax[1], ax[0], 0]])
    return a @ (np.eye(3) + np.sin(w) * K + (1 - np.cos(w)) * K @ K)


def path(a, b, k):
    """A fist from a to b around the chest, not through it."""
    ra, rb = np.linalg.norm(a), np.linalg.norm(b)
    ua, ub = unit(a), unit(b)
    w = np.arccos(np.clip(ua @ ub, -1, 1))
    if w < .05 or w > 2.9:
        return a + (b - a) * k
    u = (np.sin((1 - k) * w) * ua + np.sin(k * w) * ub) / np.sin(w)
    return u * (ra + (rb - ra) * k)


EASE = {
    "lin": lambda x: x, "in": lambda x: x * x, "in3": lambda x: x ** 3, "out": lambda x: 1 - (1 - x) ** 2, "out3": lambda x: 1 - (1 - x) ** 3,
    "io": lambda x: x * x * (3 - 2 * x), "back": lambda x: 1 + 2.7 * (x - 1) ** 3 + 1.7 * (x - 1) ** 2,
}

LEGS = {  # right leg, left leg (x ahead is negative, y, z outward, knee), how low the hips are
    "stand": ((6, 0, 6, 12), (-8, 0, -5, 14), -.3),
    "ready": ((-28, 0, 9, 40), (26, 0, -13, 32), -1.7),        # right foot ahead
    "readyL": ((26, 0, 13, 32), (-28, 0, -9, 40), -1.7),
    "wide": ((-24, 0, 22, 46), (24, 0, -22, 44), -2.5),
    "horse": ((-34, 14, 24, 62), (-30, -14, -24, 58), -3.2),
    "lunge": ((-58, 0, 6, 56), (44, 0, -10, 12), -3.4),
    "lungeL": ((44, 0, 10, 12), (-58, 0, -6, 56), -3.4),
    "low": ((-66, 0, 16, 96), (30, 0, -16, 78), -5.2),
    "tall": ((-6, 0, 5, 6), (10, 0, -5, 8), .3),
    "air": ((-72, 0, 10, 104), (8, 0, -8, 74), 7.),
    "airL": ((8, 0, 8, 74), (-72, 0, -10, 104), 7.),
    "knee": ((-88, 0, 8, 92), (28, 0, -12, 96), -7.),
    "kick": ((-96, 0, 4, 4), (8, 0, -8, 22), -.6),
}


class K:
    """One key. h: the main fist; tip: where the weapon points ("arm": a tonfa along the forearm, "fist": claws on past the fist);
    edge: where it cuts (None: along its way). tor: lean ahead, turn right, tip left, hunch. body: left/up/back px;
    turn: the whole body (pitch, right, roll). off: the other hand: None (free), a number (on the same grip, that many
    pixels toward the tip), or (fist, tip, edge) of a second weapon / a bare fist (fist,)."""

    def __init__(self, h=None, tip=None, edge=None, tor=None, legs=None, body=None, turn=None, off="", roll=None):
        self.h, self.tip, self.edge, self.tor, self.legs, self.body, self.turn, self.off = h, tip, edge, tor, legs, body, turn, off

    def over(self, base):
        """This key with whatever it leaves out taken from `base`."""
        out = K()
        for f in ("h", "tip", "edge", "tor", "legs", "body", "turn"):
            v = getattr(self, f)
            setattr(out, f, getattr(base, f) if v is None else v)
        out.off = base.off if isinstance(self.off, str) and self.off == "" else self.off
        if self.tip is not None and self.edge is None:
            out.edge = None
        return out


def flip(k):
    """The same key with the other hand (for a second weapon)."""
    m = lambda v: None if v is None or isinstance(v, str) else (-v[0], v[1], v[2])
    return m(k.h), (k.tip if isinstance(k.tip, str) else m(k.tip)), m(k.edge)


def arm(side, torso, waist, target, pole):
    """Shoulder rotation matrix and elbow bend for a fist at `target` (model space). side: -1 right, 1 left."""
    lift = torso @ V(0, 12, 0)
    s = waist @ V(5 * side, 2 - 6, 0)
    s[1] += 6
    s = torso @ s + V(0, 12, 0) - lift
    base = torso @ waist
    t = base.T @ (target - s)
    d = np.clip(np.linalg.norm(t), 3.2, 10.04)
    jx = side * 1.0
    c = np.clip((d * d - 53) / 48, -1, 1)
    b = np.arccos(c)
    h = V(jx, 4 + 6 * np.cos(b), -6 * np.sin(b))
    y = unit(h)
    x = unit(V(1, 0, 0) - y * y[0])
    local = np.stack([x, y, np.cross(x, y)], 1)
    ty = unit(t)
    p = base.T @ pole
    z = p - ty * (p @ ty)
    if np.linalg.norm(z) < 1e-3:
        z = V(0, 0, 1) - ty * ty[2]
    z = unit(z)
    world = np.stack([np.cross(ty, z), ty, z], 1)
    return world @ local.T, b, base


POLE = {-1: V(-.55, .75, .55), 1: V(.55, .75, .55)}


def wrist(side, m, b, base, tip, edge):
    fore = base @ m @ rot(-b, 0, 0)
    if isinstance(tip, str):
        # tonfa: the long end runs back under the forearm; claws: on past the knuckles, the plate on the back of the hand
        want = frame(V(0, 1, 0), V(0, 0, 1 if tip == "arm" else -1))
        return want @ FLAT.T
    return fore.T @ frame(model(tip), model(edge)) @ REST.T


class Move:
    def __init__(self, name, ticks, loop=False):
        self.name, self.ticks, self.loop, self.keys = name, float(ticks), loop, []
        self.strike, self.hold, self.exact, self.pole = None, 0., None, None

    def key(self, t, k, ease="io"):
        self.keys.append((float(t), k, ease))
        return self

    def edges(self):
        """Edges left open follow the weapon's way: into the next key before the blow, along the arc after it."""
        rows = [[(k.h, k.tip, k.edge) for _, k, _ in self.keys]]
        two = all(isinstance(k.off, tuple) and len(k.off) > 1 for _, k, _ in self.keys)
        if two:
            rows.append([(k.off + (None,))[:3] for _, k, _ in self.keys])
        for row in rows:
            pt = lambda q: V(*q[0]) + (14 * unit(V(*q[1])) if not isinstance(q[1], str) else 0)
            for i, (h, tip, edge) in enumerate(row):
                if edge is not None or isinstance(tip, str):
                    continue
                after = i and self.strike is not None and self.keys[i][0] >= self.strike
                e = pt(row[min(len(row) - 1, i + 1)]) - pt(row[i - 1] if after else row[i])
                t = unit(V(*tip))
                if i == len(row) - 1 or np.linalg.norm(e - t * (e @ t)) < 1.5:
                    e = V(*row[i - 1][2]) if i and row[i - 1][2] is not None else V(0, -1, 0)
                row[i] = (h, tip, tuple(e))
        for i, (_, k, _) in enumerate(self.keys):
            k.edge = rows[0][i][2]
            if two:
                k.off = rows[1][i]

    def at(self, t):
        ks = self.keys
        i = 0
        while i < len(ks) - 2 and t >= ks[i + 1][0]:
            i += 1
        (t0, a, _), (t1, b, ease) = ks[i], ks[min(i + 1, len(ks) - 1)]
        k = EASE[ease](np.clip((t - t0) / max(1e-6, t1 - t0), 0, 1))
        return a, b, k

    def bake(self):
        self.edges()
        out = {n: {} for n in ("body", "torso", "head", "right_arm", "left_arm", "right_leg", "left_leg", "right_item", "left_item")}
        last = {}
        n = int(round(self.ticks))
        step = 1 if not self.loop else max(1, n // 8)
        times = sorted(set(list(range(0, n + 1, step)) + [n] + [k[0] for k in self.keys]))
        for t in times:
            a, b, k = self.at(t)
            mix = lambda p, q: V(*p) + (V(*q) - V(*p)) * k
            tor = mix(a.tor, b.tor)
            ra, la, ya = LEGS[a.legs]
            rb, lb, yb = LEGS[b.legs]
            torso, waist = rot(*(tor[:3] * D)), rot(tor[3] * D, 0, 0)
            row = {"torso": (tor[:3], None, tor[3]), "head": (V(-.8 * tor[0] - .9 * tor[3], 0, -.6 * tor[2]), None, None), "right_leg": (mix(ra, rb)[:3], None, mix(ra, rb)[3]),
                   "left_leg": (mix(la, lb)[:3], None, mix(la, lb)[3])}
            pos = mix(a.body, b.body)
            row["body"] = (mix(a.turn, b.turn), V(pos[0], pos[1] + ya + (yb - ya) * k, pos[2]), None)
            h = path(V(*a.h), V(*b.h), k)
            fist = V(-h[0], CHEST - h[1], -h[2])
            m, bend, base = arm(-1, torso, waist, fist, POLE[-1] if self.pole is None else self.pole)
            tip, edge = b.tip if k > .5 else a.tip, V(0, 0, 0)
            f = None
            if not isinstance(a.tip, str) and not isinstance(b.tip, str):
                f = slerp(frame(V(*a.tip), V(*a.edge)), frame(V(*b.tip), V(*b.edge)), k)
                tip, edge = f[:, 0], f[:, 1]
            elif not isinstance(tip, str):
                edge = V(*(b.edge if k > .5 else a.edge))
            self.put(row, last, "right", m, bend, wrist(-1, m, bend, base, tip, edge))
            oa, ob = a.off, b.off
            if oa is None and ob is None:
                pass
            else:
                spot = lambda o, q: V(*q.h) + unit(V(*q.tip)) * o if isinstance(o, (int, float)) else V(*o[0])
                if isinstance(oa, (int, float)) and isinstance(ob, (int, float)) and f is not None:
                    g = h + f[:, 0] * (oa + (ob - oa) * k)
                else:
                    g = path(spot(oa if oa is not None else ob, a), spot(ob if ob is not None else oa, b), k)
                m2, bend2, base2 = arm(1, torso, waist, V(-g[0], CHEST - g[1], -g[2]), POLE[1])
                w2 = None
                if isinstance(oa, tuple) and isinstance(ob, tuple) and len(oa) > 1 and len(ob) > 1:
                    if isinstance(oa[1], str) or isinstance(ob[1], str):
                        w2 = wrist(1, m2, bend2, base2, ob[1] if k > .5 else oa[1], V(0, 0, 0))
                    else:
                        f2 = slerp(frame(V(*oa[1]), V(*(oa[2] or (0, -1, 0)))), frame(V(*ob[1]), V(*(ob[2] or (0, -1, 0)))), k)
                        w2 = wrist(1, m2, bend2, base2, f2[:, 0], f2[:, 1])
                self.put(row, last, "left", m2, bend2, w2)
            for bone, (r, p, bd) in row.items():
                stamp = "%s" % round(t / 20, 4)
                o = out[bone]
                o.setdefault("rotation", {})[stamp] = {"vector": [round(float(v), 1) for v in r], "easing": "linear"}
                if p is not None:
                    o.setdefault("position", {})[stamp] = {"vector": [round(float(v), 2) for v in p], "easing": "linear"}
                if bd is not None:
                    o.setdefault("bend", {})[stamp] = {"vector": [round(float(bd), 1)], "easing": "linear"}
        for o in out.values():  # a key between two equal ones says nothing
            for part, keys in o.items():
                ts = list(keys)
                drop = [b for a, b, c in zip(ts, ts[1:], ts[2:]) if keys[a]["vector"] == keys[b]["vector"] == keys[c]["vector"]]
                for t in drop:
                    del keys[t]
        return {n: o for n, o in out.items() if o}

    @staticmethod
    def put(row, last, side, m, bend, w):
        e = euler(m, last.get(side))
        last[side] = e
        row[side + "_arm"] = (e / D, None, bend / D)
        if w is not None:
            i = euler(w, last.get(side + "i"))
            last[side + "i"] = i
            row[side + "_item"] = (i / D, None, None)

    def write(self):
        anim = {"animation_length": round(self.ticks / 20, 4), "bones": self.bake()}
        if self.loop:
            anim["loop"] = True
        if self.strike is not None:
            anim["strike"], anim["strike_hold"] = round(self.strike / 20, 4), round(self.hold / 20, 4)
        if self.exact:
            anim["exact"] = [round(v / 20, 4) for v in self.exact]
        with open(os.path.join(OUT, self.name + ".json"), "w") as f:
            json.dump({"format_version": "1.8.0", "animations": {self.name: anim}}, f, separators=(",", ":"))
