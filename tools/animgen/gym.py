"""gym.py: exercises drawn by where hands and feet are, not by angles.

An exercise is a loop over one rep (phase 0 to 1). For every step the author gives where the hips are, how the trunk leans and
where each hand and foot is ON THE GROUND (or on the bar); the arms and legs are solved for it, so nothing slides or floats.
Used by gen_gym.py. `sheet()` draws a contact sheet without the game.

The person's frame: x to THEIR LEFT, y up, z forward, in pixels of the world (16 to a block), the feet's ground at y = 0.
The chain is the game's own: Rig.bake (torso about the hips, waist, arms), BendyModel (elbow 4 below the shoulder pivot on the
arm's centre line, knee 6 below the hip), NoirmPlayerRenderer.applyBody (the whole body about a point 0.7 blocks up), 15/16 scale.
"""
import math

import numpy as np
from scipy.optimize import least_squares

from motion import Anim, Pose

S = 0.9375
D = math.pi / 180
ARMS = {"right_arm": (-5.0, 2.0, 0.0), "left_arm": (5.0, 2.0, 0.0)}
LEGS = {"right_leg": (-1.9, 12.0, 0.0), "left_leg": (1.9, 12.0, 0.0)}
JOINT = {"right_arm": (-1.0, 4.0, 0.0), "left_arm": (1.0, 4.0, 0.0), "right_leg": (0.0, 6.0, 0.0), "left_leg": (0.0, 6.0, 0.0)}
# what touches the ground: the palm, the fist, the sole, the toes
PALM, SOLE, TOES, HEEL = (0, 6, 0), (0, 6, 0), (0, 6, -2), (0, 6, 2)


def rx(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[1, 0, 0], [0, c, -s], [0, s, c]])


def ry(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, 0, s], [0, 1, 0], [-s, 0, c]])


def rz(a):
    c, s = math.cos(a), math.sin(a)
    return np.array([[c, -s, 0], [s, c, 0], [0, 0, 1]])


def zyx(r):
    return rz(r[2] * D) @ ry(r[1] * D) @ rx(r[0] * D)


class Body:
    """The whole-body transform: rotation (pitch forward, yaw right, roll left) with the hips put at a place."""

    def __init__(self, rot, hips):
        self.rot = tuple(float(v) for v in rot)
        self.R = rz(self.rot[2] * D) @ ry(-self.rot[1] * D) @ rx(-self.rot[0] * D)
        self.pos = (0.0, 0.0, 0.0)
        at = self.world((0, 12, 0))
        want = np.array(hips, float)
        d = want - at
        self.pos = (d[0], d[1], -d[2])  # motion.py: left, up, back

    def world(self, q):
        """A model point (pixels, y down) in the person's frame."""
        r = np.array([-S * q[0] / 16, S * (1.501 - q[1] / 16), S * q[2] / 16]) - (0, 0.7, 0)
        p = self.R @ r + (-self.pos[0] / 16, self.pos[1] / 16 + 0.7, self.pos[2] / 16)
        return np.array([-p[0], p[1], -p[2]]) * 16


class Trunk:
    def __init__(self, rot=(0, 0, 0), bend=0.0):
        self.rot, self.bend = tuple(float(v) for v in rot), float(bend)
        self.T, self.W = zyx(self.rot), rx(self.bend * D)
        self.at = np.array([0, 12.0, 0]) - self.T @ np.array([0, 12.0, 0])

    def upper(self, q):
        """A point riding the chest (rest place, model pixels) after the trunk's turn."""
        v = self.W @ (np.array(q, float) - (0, 6, 0)) + (0, 6, 0)
        return self.T @ v + self.at


def limb_points(name, rot, bend, trunk, end):
    """The joint and the end of a limb, in model pixels."""
    if name in ARMS:
        start, base, fold = trunk.upper(ARMS[name]), trunk.T @ trunk.W, -bend
    else:
        start, base, fold = np.array(LEGS[name]), np.eye(3), bend
    m = base @ zyx(rot)
    joint = start + m @ np.array(JOINT[name])
    return start, joint, joint + m @ (rx(fold * D) @ np.array(end, float)), m


def solve(name, body, trunk, target, end, near, pole=None, turn=None):
    """Angles that put `end` of the limb on `target` (person's frame). `near` = (rx, ry, rz, bend) to stay close to; `pole` = a point the
    elbow or knee should point to; `turn` = the direction (person's frame) the back of the limb's end should face, for flat hands and feet."""
    target = np.array(target, float)
    near = np.array(near, float)

    def miss(a):
        s, j, e, _ = limb_points(name, a[:3], a[3], trunk, end)
        out = list((body.world(e) - target) * 1.0)
        if pole is not None:
            out += list((body.world(j) - np.array(pole, float)) * 0.06)
        out += list((a - near) * 0.004)
        out.append(min(0.0, a[3]) * 0.3 + max(0.0, a[3] - 150) * 0.1)
        return out
    best = None
    for start in (near, near + (0, 0, 0, 40), near + (-30, 0, 0, 60), near + (30, 0, 0, 60)):
        r = least_squares(miss, start, method="lm", max_nfev=400)
        if best is None or r.cost < best.cost:
            best = r
    a = best.x
    a[3] = max(0.0, a[3])
    s, j, e, _ = limb_points(name, a[:3], a[3], trunk, end)
    return a, float(np.linalg.norm(body.world(e) - target))


class Step:
    """One moment of an exercise. Hands and feet: a place, or (place, end), or angles as a dict(rot=, bend=)."""

    def __init__(self, hips, pitch=0, yaw=0, roll=0, torso=(0, 0, 0), waist=0, head=(0, 0, 0), rh=None, lh=None, rf=None, lf=None,
                 elbows=None, knees=None):
        self.hips, self.rot, self.torso, self.waist, self.head = hips, (pitch, yaw, roll), torso, waist, head
        self.limbs = {"right_arm": rh, "left_arm": lh, "right_leg": rf, "left_leg": lf}
        self.poles = {"right_arm": elbows, "left_arm": elbows and mirror_x(elbows), "right_leg": knees, "left_leg": knees and mirror_x(knees)}


def mirror_x(p):
    return (-p[0], p[1], p[2])


NEAR = {"right_arm": (-60, 0, 0, 30), "left_arm": (-60, 0, 0, 30), "right_leg": (-20, 0, 0, 20), "left_leg": (-20, 0, 0, 20)}


def bake(name, moment, ticks=24, steps=24, near=None, loop=True, worst=0.6):
    """`moment(phase)` -> Step. Solves every step (warm-started from the one before) and returns the Anim; prints what can't be reached."""
    near = dict(NEAR, **(near or {}))
    was = {k: np.array(v, float) for k, v in near.items()}
    anim = Anim(name, ticks, loop=loop)
    frames, far = [], {}
    for i in range(-steps // 4 if loop else 0, steps + 1):
        phase = (i / steps) % 1.0 if loop else i / steps
        st = moment(phase)
        body, trunk = Body(st.rot, st.hips), Trunk(st.torso, st.waist)
        p = Pose().set("body", rot=st.rot, pos=body.pos).set("torso", rot=st.torso, bend=st.waist).set("head", rot=st.head)
        for limb, want in st.limbs.items():
            if want is None:
                want = dict(rot=(0, 0, 0), bend=0)
            if isinstance(want, dict):
                a = np.array(tuple(want["rot"]) + (want.get("bend", 0),), float)
            else:
                end = PALM if limb in ARMS else SOLE
                if len(want) == 2:
                    want, end = want
                a, off = solve(limb, body, trunk, want, end, was[limb], st.poles[limb])
                if i >= 0 and off > far.get(limb, (0, 0))[0]:
                    far[limb] = (off, phase)
            # the same turn, written nearest the last one
            for k in range(3):
                while a[k] - was[limb][k] > 180:
                    a[k] -= 360
                while a[k] - was[limb][k] < -180:
                    a[k] += 360
            was[limb] = a
            p.set(limb, rot=a[:3], bend=a[3])
        if i >= 0:
            anim.key(i * ticks / steps, p, "linear")
            frames.append((phase, p))
    bad = {k: (round(v[0], 1), round(v[1], 2)) for k, v in far.items() if v[0] > worst}
    if bad:
        print(f"  {name}: out of reach (px, phase): {bad}")
    anim.frames = frames
    return anim


# ------------------------------------------------------------------ a look without the game

BOXES = {"head": ((-4, -8, -4), (4, 0, 4)), "chest": ((-4, 0, -2), (4, 6, 2)), "belly": ((-4, 6, -2), (4, 12, 2))}
COL = {"head": (226, 178, 140), "chest": (70, 96, 140), "belly": (60, 84, 124), "right_arm": (214, 120, 96), "left_arm": (226, 178, 140),
       "right_leg": (90, 60, 60), "left_leg": (64, 64, 80)}


def corners(lo, hi):
    return [np.array([(lo, hi)[(n >> a) & 1][a] for a in range(3)], float) for n in range(8)]


FACES = ((0, 1, 3, 2), (4, 5, 7, 6), (0, 1, 5, 4), (2, 3, 7, 6), (0, 2, 6, 4), (1, 3, 7, 5))


def solid(pose):
    """The body's boxes for a pose, in the person's frame: [(colour, 8 corners)]."""
    b = pose.bones
    body = Body.__new__(Body)
    body.rot = b["body"].get("rot", (0, 0, 0))
    body.R = rz(body.rot[2] * D) @ ry(-body.rot[1] * D) @ rx(-body.rot[0] * D)
    body.pos = b["body"].get("pos", (0, 0, 0))
    t = Trunk(b["torso"]["rot"], b["torso"].get("bend", 0))
    out = []
    h = zyx(b.get("head", {}).get("rot", (0, 0, 0)))
    out.append((COL["head"], [body.world(t.upper(h @ c)) for c in corners(*BOXES["head"])]))
    out.append((COL["chest"], [body.world(t.upper(c)) for c in corners(*BOXES["chest"])]))
    out.append((COL["belly"], [body.world(t.T @ c + t.at) for c in corners(*BOXES["belly"])]))
    for limb in ("right_arm", "left_arm", "right_leg", "left_leg"):
        rot, bend = b[limb]["rot"], b[limb].get("bend", 0)
        s, j, _, m = limb_points(limb, rot, bend, t, (0, 6, 0))
        arm = limb in ARMS
        fold = rx((-bend if arm else bend) * D)
        x = JOINT[limb][0]
        top = -2 if arm else 0
        out.append((COL[limb], [body.world(s + m @ c) for c in corners((x - 2, top, -2), (x + 2, JOINT[limb][1], 2))]))
        out.append((tuple(int(v * 0.86) for v in COL[limb]), [body.world(j + m @ (fold @ c)) for c in corners((-2, 0, -2), (2, 6, 2))]))
    return out


def draw(img, pose, ox, oy, scale, yaw, pitch=12, extra=()):
    from PIL import ImageDraw
    d = ImageDraw.Draw(img)
    view = rx(pitch * D) @ ry(yaw * D)
    faces = []

    def put(col, cs):
        cs = [view @ np.array(c) for c in cs]
        mid = np.mean(cs, axis=0)
        for f in FACES:
            pts = [cs[k] for k in f]
            n = np.cross(pts[1] - pts[0], pts[2] - pts[0])
            c = np.mean(pts, axis=0)
            if np.dot(n, c - mid) < 0:
                n = -n
            if n[2] <= 0:
                continue
            n = n / (np.linalg.norm(n) + 1e-9)
            light = 0.62 + 0.3 * max(0, n[1]) + 0.12 * n[2]
            faces.append((c[2], [(ox + p[0] * scale, oy - p[1] * scale) for p in pts], tuple(int(min(255, v * light)) for v in col)))
    ground = [view @ np.array(p, float) for p in ((-14, 0, -26), (14, 0, -26), (14, 0, 26), (-14, 0, 26))]
    d.polygon([(ox + p[0] * scale, oy - p[1] * scale) for p in ground], fill=(232, 228, 216), outline=(200, 194, 180))
    for col, cs in solid(pose):
        put(col, cs)
    for col, lo, hi in extra:
        put(col, corners(lo, hi))
    for _, pts, col in sorted(faces, key=lambda f: f[0]):
        d.polygon(pts, fill=col, outline=(30, 26, 30))


def sheet(anims, path, phases=(0, .125, .25, .375, .5, .625, .75, .875), size=118, yaw=60):
    """A row per exercise, a column per phase."""
    from PIL import Image, ImageDraw
    img = Image.new("RGB", (size * len(phases) + 70, size * len(anims)), (250, 248, 242))
    d = ImageDraw.Draw(img)
    for r, a in enumerate(anims):
        d.text((4, r * size + 6), a.name.replace("gym_", ""), fill=(40, 30, 30))
        for c, ph in enumerate(phases):
            pose = min(a.frames, key=lambda f: abs(f[0] - ph))[1]
            draw(img, pose, 70 + size * c + size / 2, size * r + size * 0.82, size / 50, getattr(a, "yaw", yaw), extra=getattr(a, "extra", ()))
    img.save(path)
