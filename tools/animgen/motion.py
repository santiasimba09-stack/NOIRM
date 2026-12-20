"""motion.py: a small library for authoring NOIRM's keyframe animations (v2).

The output is the same JSON the game reads (GeckoLib/Bedrock style, plus NOIRM's "bend" channel),
in assets/noirm/player_animation/. The game plays it on players and NPC ninjas alike through
client/anim/HumanoidAnimator, on the jointed model (elbows, knees, waist; the torso carries the arms
and head), and adds springs, so limbs overshoot a little and settle.

Conventions (degrees and pixels, the model facing forward):
  arms / legs  x: negative raises the limb forward/up.  y: positive swings it to the model's right.
               z: positive moves it to the model's right (right limb outward, left limb inward).
               bend: positive flexes the elbow / knee.
  torso        pivots on the hips and carries head and arms.
               x: positive leans forward.  y: positive turns right (left shoulder comes forward).
               z: positive leans to the model's left.  bend: positive hunches at the waist.
  head         x positive looks down; y positive looks right.
  body         the whole character (use for lunges, jumps, spins):
               x: positive pitches forward.  y: positive turns right.  z: positive rolls left.
               pos: (x left, y up, z back) in pixels.
Leave the head out of an attack unless it matters: the game keeps the head looking at the target.

Timing: an attack is written in ticks against its move's windup / active / recovery, so the strike
lands exactly when the server's hit does. Easing names are those the game knows (see
KeyframeAnimation.ease): each key's easing shapes the way INTO that key.

Snappy key poses (the 2026-11 rebuild, docs/COMBAT_DESIGN.md): attacks are written with snap(), as
3-5 strong poses: a quick wind-up, an instant snap ("snap" easing) to an exaggerated strike pose
that is held on the hit tick ("hold"), a short recovery, back to the stance. The game's springs
don't smooth snap keys away. exaggerate() pushes poses further for the blocky model: a bigger
torso twist, wider and lower legs, the striking arm fully straight.
"""
import json
import os

OUT = "src/main/resources/assets/noirm/player_animation"
PARTS = ["torso", "head", "right_arm", "left_arm", "right_leg", "left_leg"]
ALL = ["body"] + PARTS
Z3 = (0.0, 0.0, 0.0)


class Pose:
    """A full or partial pose: bone -> dict(rot=(x,y,z), pos=(x,y,z), bend=b)."""

    def __init__(self, bones=None):
        self.bones = {k: dict(v) for k, v in (bones or {}).items()}

    def copy(self):
        return Pose(self.bones)

    def set(self, bone, rot=None, pos=None, bend=None):
        b = self.bones.setdefault(bone, {})
        if rot is not None:
            b["rot"] = tuple(float(v) for v in rot)
        if pos is not None:
            b["pos"] = tuple(float(v) for v in pos)
        if bend is not None:
            b["bend"] = float(bend)
        return self

    def __call__(self, **changes):
        """A copy with changes: bone=(x,y,z) or bone=dict(rot=..., pos=..., bend=...)
        or bone=(x,y,z,bend) for limbs and torso."""
        p = self.copy()
        for bone, value in changes.items():
            if isinstance(value, dict):
                p.set(bone, **value)
            elif len(value) == 4:
                p.set(bone, rot=value[:3], bend=value[3])
            else:
                p.set(bone, rot=value)
        return p

    def add(self, **changes):
        """A copy with rotations / bends / positions added (bone=(dx,dy,dz[,dbend]) or dict)."""
        p = self.copy()
        for bone, value in changes.items():
            b = p.bones.setdefault(bone, {})
            if not isinstance(value, dict):
                value = dict(rot=value[:3], bend=value[3] if len(value) > 3 else None)
            for key in ("rot", "pos"):
                if value.get(key) is not None:
                    old = b.get(key, Z3)
                    b[key] = tuple(o + d for o, d in zip(old, value[key]))
            if value.get("bend") is not None:
                b["bend"] = b.get("bend", 0.0) + value["bend"]
        return p


def mirror(pose):
    """Left <-> right: swap the limbs, flip yaw, roll and sideways offsets."""
    out = Pose()
    swap = {"right_arm": "left_arm", "left_arm": "right_arm", "right_leg": "left_leg", "left_leg": "right_leg"}
    for bone, b in pose.bones.items():
        nb = {}
        if "rot" in b:
            x, y, z = b["rot"]
            nb["rot"] = (x, -y, -z)
        if "pos" in b:
            x, y, z = b["pos"]
            nb["pos"] = (-x, y, z)
        if "bend" in b:
            nb["bend"] = b["bend"]
        out.bones[swap.get(bone, bone)] = nb
    return out


def P(**kw):
    return Pose()(**kw)




def hands_at(bones, tick):
    """Both hands' places (model pixels: x to HIS LEFT, y down, z forward is negative) at `tick` of an animation's
    JSON bones, the rig as Rig.bake builds it: the torso turns about the hips and bends at the waist, each arm hangs
    from its shoulder with its elbow on the limb's centre line (JOINT_X), and every channel is played as the client
    plays it (sample_keys: easings, snaps, catmull-rom). Not modelled: the arm springs and the layer fades (a move
    fading in over a guard); the client draws a guard that came down for a move under that move, and one let go
    while an older move plays on top (HumanoidAnimator.composeLayers)."""
    import math as m
    d = m.pi / 180

    def rot(r):
        cx, sx, cy, sy, cz, sz = (m.cos(r[0] * d), m.sin(r[0] * d), m.cos(r[1] * d), m.sin(r[1] * d),
                                  m.cos(r[2] * d), m.sin(r[2] * d))
        rx = [[1, 0, 0], [0, cx, -sx], [0, sx, cx]]
        ry = [[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]]
        rz = [[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]]
        return _mul(rz, _mul(ry, rx))

    def sample(bone, kind, n):
        keys = channel_keys(bones.get(bone, {}).get(kind) or {})
        return sample_keys(keys, tick) if keys else [0.0] * n
    torso = rot(sample("torso", "rotation", 3))
    waist = rot((sample("torso", "bend", 1)[0], 0, 0))
    lift = _app(torso, [0, 12, 0])
    out = {}
    for side, rest in (("right_arm", [-5, 2, 0]), ("left_arm", [5, 2, 0])):
        p = sample(side, "position", 3)
        v = _app(waist, [rest[0] + p[0], rest[1] - p[1] - 6, rest[2] + p[2]])
        v[1] += 6
        v = _app(torso, v)
        shoulder = [v[0] - lift[0], v[1] + 12 - lift[1], v[2] - lift[2]]
        arm = _mul(torso, _mul(waist, rot(sample(side, "rotation", 3))))
        bend = sample(side, "bend", 1)[0]
        elbow = _app(arm, [JOINT_X[side], 4, 0])
        fore = _app(_mul(arm, rot((-bend, 0, 0))), [0, 6, 0])
        out[side] = [shoulder[i] + elbow[i] + fore[i] for i in range(3)]
    return out



# The elbow sits on the arm's centre line, a pixel in from the shoulder pivot (BendyModel: jointX, the box's centre).
JOINT_X = {"right_arm": -1.0, "left_arm": 1.0}


def hand_world(torso_rot, waist_bend, side, arm_rot, bend, arm_pos=(0, 0, 0)):
    """One hand's place in model pixels for a pose (see hands_at): the torso's rotation (pitch, yaw, roll), the waist
    bend, which arm, its rotation and elbow bend."""
    import math as m
    d = m.pi / 180

    def rot(r):
        cx, sx, cy, sy, cz, sz = (m.cos(r[0] * d), m.sin(r[0] * d), m.cos(r[1] * d), m.sin(r[1] * d),
                                  m.cos(r[2] * d), m.sin(r[2] * d))
        return _mul([[cz, -sz, 0], [sz, cz, 0], [0, 0, 1]], _mul([[cy, 0, sy], [0, 1, 0], [-sy, 0, cy]],
                                                                [[1, 0, 0], [0, cx, -sx], [0, sx, cx]]))
    torso, waist = rot(torso_rot), rot((waist_bend, 0, 0))
    rest = [-5, 2, 0] if side == "right_arm" else [5, 2, 0]
    lift = _app(torso, [0, 12, 0])
    v = _app(waist, [rest[0] + arm_pos[0], rest[1] - arm_pos[1] - 6, rest[2] + arm_pos[2]])
    v[1] += 6
    v = _app(torso, v)
    arm = _mul(torso, _mul(waist, rot(arm_rot)))
    elbow = _app(arm, [JOINT_X[side], 4, 0])
    fore = _app(_mul(arm, rot((-bend, 0, 0))), [0, 6, 0])
    return [v[0] - lift[0] + elbow[0] + fore[0], v[1] + 12 - lift[1] + elbow[1] + fore[1], v[2] - lift[2] + elbow[2] + fore[2]]


def reach_for(torso_rot, waist_bend, side, target, roll=0.0):
    """The arm rotation (pitch, yaw) and elbow bend that put `side`'s hand nearest `target` (model pixels) for this
    torso: a small search from a few starting poses (it can settle in a dead end from one), for shapes drawn by the
    hands (a ring, a sweep across). Returns (pitch, yaw, bend, miss)."""
    found = [_reach_from(torso_rot, waist_bend, side, target, roll, s)
             for s in ((-80.0, 0.0, 30.0), (-40.0, 0.0, 90.0), (-120.0, 0.0, 60.0), (-30.0, 30.0, 110.0), (-60.0, -30.0, 80.0))]
    return min(found, key=lambda r: (round(r[3], 2), abs(r[2])))


def _reach_from(torso_rot, waist_bend, side, target, roll, start):
    best = list(start)

    def miss(p):
        h = hand_world(torso_rot, waist_bend, side, (p[0], p[1], roll), p[2])
        return sum((h[i] - target[i]) ** 2 for i in range(3)) ** 0.5
    err = miss(best)
    for step in (16.0, 8.0, 4.0, 2.0, 1.0, 0.5):
        moved = True
        while moved:
            moved = False
            for i in range(3):
                for sgn in (1, -1):
                    trial = list(best)
                    trial[i] += sgn * step
                    trial[0] = max(-170.0, min(10.0, trial[0]))
                    trial[2] = max(0.0, min(130.0, trial[2]))
                    e = miss(trial)
                    if e < err - 1e-6:
                        best, err, moved = trial, e, True
    return round(best[0], 1), round(best[1], 1), round(best[2], 1), err

def _mul(a, b):
    return [[sum(a[i][k] * b[k][j] for k in range(3)) for j in range(3)] for i in range(3)]


def _app(a, v):
    return [sum(a[i][k] * v[k] for k in range(3)) for i in range(3)]

# How the client plays a one-number channel (KeyframeAnimation.Track.sample), to keep arm bends off backwards.
SNAP_REACH, SNAP_OVERSHOOT = 0.35, 0.06  # KeyframeAnimation.SNAP_REACH / SNAP_OVERSHOOT


def _snap(x, reach):
    if x >= reach:
        return 1.0
    u = max(0.0, x / reach)
    c1 = 1.70158 * SNAP_OVERSHOOT / 0.1
    v = u - 1.0
    return 1.0 + (c1 + 1.0) * v ** 3 + c1 * v ** 2


def _ease(name, x):
    """KeyframeAnimation.ease: the way into a key."""
    import math as m
    n = (name or "").lower()
    pi = m.pi
    table = {
        "step": lambda: 0.0, "constant": lambda: 0.0,
        "snap": lambda: _snap(x, SNAP_REACH),
        "easeinsine": lambda: 1 - m.cos(x * pi / 2),
        "easeoutsine": lambda: m.sin(x * pi / 2),
        "easeinoutsine": lambda: -(m.cos(pi * x) - 1) / 2, "catmullrom": lambda: -(m.cos(pi * x) - 1) / 2,
        "easeinquad": lambda: x * x,
        "easeoutquad": lambda: 1 - (1 - x) * (1 - x),
        "easeinoutquad": lambda: 2 * x * x if x < 0.5 else 1 - (-2 * x + 2) ** 2 / 2,
        "easeincubic": lambda: x ** 3,
        "easeoutcubic": lambda: 1 - (1 - x) ** 3,
        "easeinoutcubic": lambda: 4 * x ** 3 if x < 0.5 else 1 - (-2 * x + 2) ** 3 / 2,
        "easeinquart": lambda: x ** 4,
        "easeoutquart": lambda: 1 - (1 - x) ** 4,
        "easeinoutquart": lambda: 8 * x ** 4 if x < 0.5 else 1 - (-2 * x + 2) ** 4 / 2,
        "easeinexpo": lambda: 0.0 if x <= 0 else 2 ** (10 * x - 10),
        "easeoutexpo": lambda: 1.0 if x >= 1 else 1 - 2 ** (-10 * x),
        "easeinback": lambda: 2.70158 * x ** 3 - 1.70158 * x ** 2,
        "easeoutback": lambda: 1 + 2.70158 * (x - 1) ** 3 + 1.70158 * (x - 1) ** 2,
        "easeinoutback": lambda: ((2 * x) ** 2 * ((2.5949095 + 1) * 2 * x - 2.5949095)) / 2 if x < 0.5
        else ((2 * x - 2) ** 2 * ((2.5949095 + 1) * (x * 2 - 2) + 2.5949095) + 2) / 2,
    }
    return table[n]() if n in table else x


def channel_keys(channel):
    """A channel's keys as KeyframeAnimation reads them: (tick, vector, easing into it, snap reach), a held key
    followed by its held copy (linear), sorted by time."""
    keys = []
    for stamp, k in channel.items():
        try:
            t = float(stamp) * 20
        except ValueError:
            continue
        ease, snap, hold, v = None, 0.0, 0.0, k
        if isinstance(k, dict):
            ease = k.get("easing") or ("catmullrom" if k.get("lerp_mode") == "catmullrom" else None)
            if (ease or "").lower() == "snap":
                snap = SNAP_REACH
            if "snap" in k:
                snap = (SNAP_REACH if k["snap"] else 0.0) if isinstance(k["snap"], bool) else max(0.01, min(1.0, k["snap"]))
            hold = k.get("hold", 0) * 20
            v = k.get("vector", k.get("post", k.get("pre", k.get("value"))))
        v = list(v) if isinstance(v, list) else [v]
        keys.append((t, v, ease, snap))
        if hold > 0:
            keys.append((t + hold, list(v), "linear", 0.0))
    keys.sort(key=lambda q: q[0])
    return keys


def sample_keys(keys, t):
    """KeyframeAnimation.Track.sample: the channel's value at tick `t` (snap, catmull-rom and every easing)."""
    if not keys:
        return None
    if t <= keys[0][0]:
        return list(keys[0][1])
    if t >= keys[-1][0]:
        return list(keys[-1][1])
    i = 0
    while i < len(keys) - 2 and t >= keys[i + 1][0]:
        i += 1
    (t0, p1, _, _), (t1, p2, ease, snap) = keys[i], keys[i + 1]
    f = 1.0 if t1 <= t0 else (t - t0) / (t1 - t0)
    if snap > 0:
        g = _snap(f, snap)
        return [a + (b - a) * g for a, b in zip(p1, p2)]
    if (ease or "").lower() == "catmullrom":
        p0, p3 = keys[max(0, i - 1)][1], keys[min(len(keys) - 1, i + 2)][1]
        return [0.5 * (2 * b + (-a + c) * f + (2 * a - 5 * b + 4 * c - d) * f * f + (-a + 3 * b - 3 * c + d) * f ** 3)
                for a, b, c, d in zip(p0, p1, p2, p3)]
    g = _ease(ease, f)
    return [a + (b - a) * g for a, b in zip(p1, p2)]


def min_between_keys(channel):
    """The lowest value a one-number channel reaches as the client plays it (sample_keys), and when (seconds)."""
    keys = channel_keys(channel)
    if not keys:
        return None
    low = min((q[1][0], q[0] / 20) for q in keys)
    for (t0, _, _, _), (t1, _, _, _) in zip(keys, keys[1:]):
        for n in range(1, 40):
            t = t0 + (t1 - t0) * n / 40
            low = min(low, (sample_keys(keys, t)[0], t / 20))
    return low


def lift_arm_bend(channel):
    """Raises arm bend keys until nothing the client plays between them bends backwards (a snap's overshoot,
    a catmull-rom curve or a back ease can dip below a key at 0). Changes the channel in place."""
    for _ in range(12):
        low = min_between_keys(channel)
        if low is None or low[0] >= 0.0:
            return
        stamps = sorted(channel, key=float)
        at = low[1]
        # the key the dip leads into, and the one before it for a curve's dip
        after = next((st for st in stamps if float(st) >= at - 1e-6), stamps[-1])
        before = [st for st in stamps if float(st) < at - 1e-6]
        for st in [after] + before[-1:]:
            f = channel[st]
            f["vector"] = [round(f["vector"][0] - low[0] + 0.3, 2)]

class Anim:
    """An animation built from keys at tick times; every key is a full pose of the bones used."""

    def __init__(self, name, ticks, loop=False, timing=None):
        self.name = name
        self.ticks = float(ticks)
        self.loop = loop
        self.timing = timing
        self.keys = []

        self.strike = None
        self.strike_hold = 0.0
        # ticks the game takes to blend into this animation from whatever was playing (None: its usual fade)
        self.blend_in = None

    def key(self, tick, pose, ease="easeInOutSine", hold=0.0):
        """A key at `tick`. ease="snap": reached almost at once (see KeyframeAnimation.snap);
        `hold` (ticks): the pose is held that long before the next key starts."""
        self.keys.append((float(tick), pose, ease, float(hold)))
        return self

    def snapkey(self, tick, pose, hold=0.0, strike=True):
        """A snap key, optionally the strike marker (the hit lands here, held `hold` ticks)."""
        self.key(tick, pose, "snap", hold)
        if strike:
            self.strike = float(tick)
            self.strike_hold = float(hold)
        return self

    def bones_used(self):
        used = []
        for bone in ALL:
            if any(bone in k[1].bones for k in self.keys):
                used.append(bone)
        return used

    def to_json(self):
        keys = sorted(self.keys, key=lambda k: k[0])
        bones = {}
        for bone in self.bones_used():
            rot, pos, bend = {}, {}, {}
            has_pos = any("pos" in k[1].bones.get(bone, {}) for k in keys)
            has_bend = any("bend" in k[1].bones.get(bone, {}) for k in keys)
            for tick, pose, ease, hold in keys:
                b = pose.bones.get(bone, {})
                stamp = f"{round(tick / 20.0, 4)}"

                def frame(vector):
                    f = {"vector": vector, "easing": ease}
                    if hold > 0:
                        f["hold"] = round(hold / 20.0, 4)
                    return f
                rot[stamp] = frame([round(v, 2) for v in b.get("rot", Z3)])
                if has_pos:
                    pos[stamp] = frame([round(v, 2) for v in b.get("pos", Z3)])
                if has_bend:
                    # an elbow never bends backwards: an overshoot or an idle sway past straight stays straight
                    value = b.get("bend", 0.0)
                    bend[stamp] = frame([round(max(0.0, value) if "arm" in bone else value, 2)])
            entry = {"rotation": rot}
            if has_pos:
                entry["position"] = pos
            if has_bend:
                if "arm" in bone:
                    lift_arm_bend(bend)
                entry["bend"] = bend
            bones[bone] = entry
        anim = {"animation_length": round(self.ticks / 20.0, 4), "bones": bones}
        if self.loop:
            anim["loop"] = True
        if self.strike is not None:
            anim["strike"] = round(self.strike / 20.0, 4)
            anim["strike_hold"] = round(self.strike_hold / 20.0, 4)
        if self.blend_in:
            anim["blend_in"] = round(self.blend_in / 20.0, 4)
        return {"format_version": "1.8.0", "animations": {self.name: anim}}

    def write(self, out=OUT):
        os.makedirs(out, exist_ok=True)
        with open(os.path.join(out, self.name + ".json"), "w") as f:
            json.dump(self.to_json(), f, indent=1)


# Weight transfer added to every strike (pixels): the body sinks into the legs on the wind-up and
# drives forward and down at contact. The game keeps standing feet planted (leg IK), so this
# becomes bent knees and a pushing rear leg instead of feet sinking or sliding.
SINK_WINDUP = (0.0, -1.0, 0.5)
DRIVE_CONTACT = (0.0, -1.4, -1.5)


def _weighted(pose, offset):
    b = pose.bones.get("body", {})
    if "rot" in b and any(abs(v) > 20 for v in b["rot"]):
        return pose  # spins and flips leave the ground: no weight transfer
    return pose.add(body=dict(pos=offset))


def strike(name, start, windup, contact, follow, timing, end=None, antic_at=0.55, settle=None,
           ease_in="easeInCubic", hold=0.6, weight=True):
    """The standard attack shape, timed to the move (windup, active, recovery ticks):
    start pose -> wind-up (anticipation) -> contact (exactly when the hit lands) -> follow-through
    (held through the active frames) -> settle -> back to the start (or `end`).
    With `weight`, the body sinks on the wind-up and drives through the contact (footwork)."""
    if weight:
        windup = _weighted(windup, SINK_WINDUP)
        contact = _weighted(contact, DRIVE_CONTACT)
        follow = _weighted(follow, DRIVE_CONTACT)
    w, a, r = timing
    total = w + a + r
    anim = Anim(name, total, timing=timing)
    anim.key(0, start)
    anim.key(max(0.6, w * antic_at), windup, "easeOutQuad")
    anim.key(w, contact, ease_in)
    anim.key(w + a * hold + 0.5, follow, "easeOutQuad")
    anim.key(w + a + r * 0.45, settle if settle is not None else follow, "easeInOutSine")
    anim.key(total, end if end is not None else start, "easeInOutSine")
    return anim


# ------------------------------------------------------------------ snappy key poses (2026-11)

def full(pose, like):
    """`pose` with every bone/channel `like` has (missing ones taken from `like`), so keys line up."""
    out = pose.copy()
    for bone, b in like.bones.items():
        nb = out.bones.setdefault(bone, {})
        for k, v in b.items():
            nb.setdefault(k, v)
    return out


def mix(a, b, t):
    """The pose a fraction `t` of the way from `a` to `b` (missing channels count as zero)."""
    out = Pose()
    for bone in set(a.bones) | set(b.bones):
        ba, bb = a.bones.get(bone, {}), b.bones.get(bone, {})
        nb = {}
        for key in ("rot", "pos"):
            if key in ba or key in bb:
                va, vb = ba.get(key, Z3), bb.get(key, Z3)
                nb[key] = tuple(x + (y - x) * t for x, y in zip(va, vb))
        if "bend" in ba or "bend" in bb:
            nb["bend"] = ba.get("bend", 0.0) + (bb.get("bend", 0.0) - ba.get("bend", 0.0)) * t
        out.bones[bone] = nb
    return out


# How far exaggerate() pushes a pose (1 = the rebuild's default).
TWIST = 0.35      # torso yaw x(1 + 0.35)
LEAN = 0.2        # torso pitch x(1 + 0.2)
STRIDE = 0.25     # leg swing x(1 + 0.25)
SPREAD = 0.45     # leg spread (sideways) x(1 + 0.45), plus SPREAD_PX
SPREAD_PX = 2.0
LOWER = 1.2       # the body drops this many pixels
KNEES = 8.0       # knees bend this many degrees more
DRIVE = 0.3       # forward drive x(1 + 0.3)
STRAIGHT = 25.0   # on a strike, an arm (or leg) bent less than this is snapped fully straight


def exaggerate(pose, amount=1.0, strike=False):
    """A bigger version of `pose` for the blocky model: more twist and lean, legs wider and lower,
    the body driven further; on a strike, the hitting arm or leg goes fully straight."""
    out = pose.copy()
    t = out.bones.get("torso")
    if t and "rot" in t:
        x, y, z = t["rot"]
        t["rot"] = (x * (1 + LEAN * amount), max(-80.0, min(80.0, y * (1 + TWIST * amount))), z)
    for leg, side in (("right_leg", 1.0), ("left_leg", -1.0)):
        b = out.bones.get(leg)
        if b and "rot" in b:
            x, y, z = b["rot"]
            if abs(x) < 60:  # a stance or stepping leg (not a kick): wider, longer stride, lower
                z = z * (1 + SPREAD * amount) + side * SPREAD_PX * amount
                x = x * (1 + STRIDE * amount)
                b["bend"] = b.get("bend", 0.0) + KNEES * amount
            elif strike and b.get("bend", 0.0) <= STRAIGHT:
                b["bend"] = 0.0  # a kick lands with the leg straight
            b["rot"] = (x, y, z)
    if strike:
        for arm in ("right_arm", "left_arm"):
            b = out.bones.get(arm)
            if b and "rot" in b and b.get("bend", 99.0) <= STRAIGHT and b["rot"][0] < -40:
                b["bend"] = 0.0  # the hitting arm: fully extended
    body = out.bones.get("body", {})
    if not ("rot" in body and any(abs(v) > 20 for v in body["rot"])):  # not mid-spin or flip
        x, y, z = body.get("pos", Z3)
        out.bones.setdefault("body", {})["pos"] = (x, y - LOWER * amount, z * (1 + DRIVE * amount))
    return out


def hold_for(active):
    """How long a strike pose is held on the hit tick: the active frames, 1-3 ticks."""
    return max(1.0, min(3.0, float(active)))


def snap(name, start, windup, contact, follow=None, timing=(2, 2, 4), end=None, antic_at=0.5, settle=None,
         ease_in=None, hold=None, weight=True, amp=1.0, recover=0.4, antic_hold=0.0, **_):
    """The rebuild's attack shape, 3-5 strong poses timed to the move (windup, active, recovery):
    stance -> a quick wind-up -> SNAP to the exaggerated strike pose on the hit tick, held through
    the active frames -> a short recovery -> back to the stance (or `end`).
    `follow` / `settle` (from the old strike()) shape the recovery pose. Takes strike()'s arguments.
    `antic_hold` (ticks): the wind-up pose is held that long before the snap (the redesign's N28: breaks and
    finishers show a readable key pose); the wind-up key moves earlier so the hold ends a tick before the hit."""
    if weight:
        windup = _weighted(windup, SINK_WINDUP)
        contact = _weighted(contact, DRIVE_CONTACT)
    w, a, r = timing
    total = w + a + r
    h = hold_for(a) if hold is None else float(hold)
    hit = full(exaggerate(contact, amp, strike=True), start)
    wind = full(exaggerate(windup, amp * 0.8), start)
    back = settle if settle is not None else (follow if follow is not None else contact)
    rec = full(mix(full(exaggerate(back, amp * 0.6), start), start, 0.35), start)
    anim = Anim(name, total, timing=timing)
    anim.key(0, full(start, hit))
    if w >= 1.5:
        t_wind = max(0.6, w * antic_at)
        if antic_hold > 0:
            t_wind = max(0.6, min(t_wind, w - antic_hold - 1.0))
        anim.key(t_wind, wind, "easeOutCubic", hold=antic_hold)
    anim.snapkey(w, hit, hold=h)
    t_rec = w + h + max(1.0, (total - w - h) * recover)
    if t_rec < total - 0.5:
        anim.key(t_rec, rec, "easeOutQuad")
    anim.key(total, full(end if end is not None else start, hit), "easeInOutSine")
    return anim


def stance_set(name, pose, period, breathe, kinds=("aggressive", "defensive", "low"), lead="left"):
    """A style's stance and its sub-stances (each a loop): stance_<name>[_<kind>]. Returns the Anims.
    aggressive: forward on the toes, lead hand reaching, a faster bounce; defensive: hands high and
    tight, hunched, weight back; low: deep in the knees; air: limbs out for balance."""
    lead_arm = lead + "_arm"
    rear_arm = ("right" if lead == "left" else "left") + "_arm"
    out = [_loop("stance_" + name, pose, period, breathe)]
    for kind in kinds:
        if kind == "aggressive":
            p = pose.add(torso=(8, 0, 0, 4), body=dict(pos=(0, -0.8, -1.2)))
            p = p.add(**{lead_arm: (-14, 0, 0, -25), rear_arm: (-8, 0, 0, -5)})
            b = dict(breathe)
            b["body"] = dict(pos=(0, -0.9, 0))
            out.append(_loop("stance_%s_aggressive" % name, p, max(8, period * 0.5), b))
        elif kind == "defensive":
            p = pose.add(torso=(12, 0, 0, 10), head=(8, 0, 0), body=dict(pos=(0, -0.6, 1.0)),
                         right_leg=(0, 0, 0, 8), left_leg=(0, 0, 0, 8))
            p = p(right_arm=(-112, -24, 8, 128), left_arm=(-116, 26, -8, 132))
            out.append(_loop("stance_%s_defensive" % name, p, period, dict(torso=(1, 0, 0, 1), right_arm=(-2, 0, 0, 3), left_arm=(-2, 0, 0, 3))))
        elif kind == "low":
            p = pose.add(torso=(22, 0, 0, 12), body=dict(pos=(0, -4.5, 0)),
                         right_leg=(-12, 0, 0, 42), left_leg=(-12, 0, 0, 46))
            p = p.add(**{lead_arm: (14, 0, 0, -10), rear_arm: (10, 0, 0, 0)})
            out.append(_loop("stance_%s_low" % name, p, period, dict(torso=(2, 0, 0, 2), body=dict(pos=(0, -0.3, 0)))))
        elif kind == "air":
            p = pose.add(torso=(-8, 0, 0, -2), right_arm=(10, 0, 22, -20), left_arm=(10, 0, -22, -20),
                         right_leg=(-30, 0, 0, 60), left_leg=(-10, 0, 0, 40))
            out.append(_loop("stance_%s_air" % name, p, period, breathe))
    return out


def _loop(name, pose, period, breathe):
    a = Anim(name, period, loop=True)
    mid = pose.add(**breathe)
    a.key(0, pose, "catmullrom").key(period / 2, full(mid, pose), "catmullrom").key(period, pose, "catmullrom")
    return a
