"""gen_gym.py: every exercise of the training wave (docs/WAVE_TRAINING.md), one rep each, as player_animation/gym_*.json.

python3 tools/animgen/gen_gym.py [--sheet out.png] [name ...]
Phase 0 is the start of a rep (up, arms long); 0.5 is the bottom; 1 is up again. The game plays them by phase, not by time.
"""
import math
import os
import sys

sys.path.insert(0, os.path.dirname(__file__))
from gym import HEEL, PALM, SOLE, TOES, Step, bake, sheet  # noqa: E402

ALL = {}


def exercise(name, **kw):
    def wrap(f):
        ALL[name] = (f, kw)
        return f
    return wrap


def dip(p):
    """0 up, 1 at the bottom, slow at both ends."""
    return 0.5 - 0.5 * math.cos(2 * math.pi * p)


def mix(a, b, t):
    return a + (b - a) * t if not isinstance(a, tuple) else tuple(x + (y - x) * t for x, y in zip(a, b))


# ------------------------------------------------------------------ on the floor

def plank_line(shoulder_y, toes_z=-19.0, toe_y=0.0, sag=0.0):
    """A straight body from the toes to the shoulders at that height: the pitch and the hips' place."""
    # toes sit 12*S below the hips along the body and 2*S in front of its line; the shoulders 10*S above
    s = 0.9375
    legs, trunk, depth = 12 * s, 10 * s, 2 * s
    # find the pitch that puts the shoulders at shoulder_y with the toes on the ground
    best = None
    for k in range(600):
        a = math.radians(60 + k * 0.06)
        # along the body (up the spine) = (cos a up, sin a forward); its front = (-sin a up, cos a forward)
        up, fwd = math.cos(a), math.sin(a)
        toe = (-legs * up - depth * fwd, -legs * fwd + depth * up)  # from the hips: (y, z)
        hips_y = toe_y - toe[0]
        sh = hips_y + trunk * up
        if best is None or abs(sh - shoulder_y) < best[0]:
            best = (abs(sh - shoulder_y), math.degrees(a), hips_y, toes_z - toe[1])
    _, pitch, hy, hz = best
    return pitch, (0, hy + sag, hz)


def pushup(p, hands=5.6, hand_z=None, low=4.1, high=9.0, one=False):
    k = dip(p)
    pitch, hips = plank_line(mix(high, low, k))
    z = hips[2] + 9.4 * math.sin(math.radians(pitch)) if hand_z is None else hand_z
    st = Step(hips, pitch=pitch, head=(-44 - 10 * k, 0, 0),
              rh=((-hands, 0, 0.5), PALM), lh=((hands, 0, 0.5), PALM),
              rf=((-1.9, 0, -19.0), TOES), lf=((1.9, 0, -19.0), TOES), elbows=(-hands - 6, 6, -7), knees=(-1.9, 6, -4))
    return st


@exercise("pushup", yaw=70)
def _(p):
    return pushup(p)


@exercise("pushup_one", yaw=70)
def _(p):
    st = pushup(p, low=4.2)
    k = dip(p)
    st.limbs["right_arm"] = ((-3.2, 0, 0.5), PALM)
    st.poles["right_arm"] = (-12, 6, -6)
    st.limbs["left_arm"] = dict(rot=(40, -30, 12), bend=95)  # behind the back
    st.limbs["right_leg"] = ((-5.0, 0, -18.6), TOES)
    st.limbs["left_leg"] = ((5.0, 0, -18.6), TOES)
    st.torso = (0, 8 * k, 0)
    return st


@exercise("plank", yaw=70, ticks=40)
def _(p):
    breath = 0.25 * math.sin(2 * math.pi * p)
    pitch, hips = plank_line(6.6 + breath)
    return Step(hips, pitch=pitch, head=(-28, 0, 0), rh=dict(rot=(-90 + 0, 0, 0), bend=92), lh=dict(rot=(-90, 0, 0), bend=92),
                rf=((-1.9, 0, -19.0), TOES), lf=((1.9, 0, -19.0), TOES), knees=(-1.9, 6, -4))


@exercise("situp", yaw=70)
def _(p):
    k = 1 - dip(p)  # 1 = sitting up
    k = k * k * (3 - 2 * k)
    lean = mix(-84, 6, k)  # the trunk over the hips: lying to upright
    return Step((0, 2.4, 0), pitch=lean, waist=34 * math.sin(math.pi * min(1, k * 1.1)) * 0.8 + 10 * k, head=(18, 0, 0),
                rh=dict(rot=(-128, -38, 0), bend=118), lh=dict(rot=(-128, 38, 0), bend=118),
                rf=((-2.4, 0, 9.5), SOLE), lf=((2.4, 0, 9.5), SOLE), knees=(-3, 14, 8))


def squat_step(k, deep=6.0, lean=34, feet=3.4, back=3.6, rise=0.0):
    """Down to `deep` pixels of hip height; the trunk leans as the hips go back."""
    hy = mix(11.1, deep, k) + rise
    return dict(hips=(0, hy, -back * k), torso=(lean * k, 0, 0), waist=4 * k,
                rf=((-feet, rise, 0.4), SOLE), lf=((feet, rise, 0.4), SOLE), knees=(-feet - 5, 6, 9))


@exercise("squat")
def _(p):
    k = dip(p)
    return Step(**squat_step(k), head=(-24 * k, 0, 0), rh=dict(rot=(mix(-14, -118, k), -8, 0), bend=mix(8, 12, k)),
                lh=dict(rot=(mix(-14, -118, k), 8, 0), bend=mix(8, 12, k)))


@exercise("handstand", yaw=70)
def _(p):
    k = dip(p)
    # upside down over the hands: pitch 180, the shoulders 9.4 up with long arms
    sh = mix(9.3, 6.4, k)
    hips = (0, sh + 9.375, mix(0.6, -0.8, k))
    return Step(hips, pitch=180, head=(-52 - 26 * k, 0, 0), rh=((-5.4, 0, 0), PALM), lh=((5.4, 0, 0), PALM), elbows=(-12, 6, -8),
                rf=dict(rot=(-6 + 5 * k, 0, 0), bend=4 + 6 * k), lf=dict(rot=(3 - 3 * k, 0, 0), bend=2 + 10 * k))


@exercise("handstand_one", yaw=70)
def _(p):
    k = dip(p)
    sh = mix(9.2, 6.6, k)
    return Step((1.2, sh + 9.375, mix(0.6, -0.6, k)), pitch=180, roll=6, head=(-52 - 26 * k, 0, 0), rh=((-3.4, 0, 0), PALM), elbows=(-12, 6, -8),
                lh=dict(rot=(-10, 0, -78 + 8 * k), bend=8), rf=dict(rot=(-14, 0, 16), bend=10), lf=dict(rot=(8, 0, -16), bend=6))


@exercise("burpee", ticks=36, steps=36, yaw=70)
def _(p):
    # stand - jump (0..0.2) - crouch - legs back - push-up - legs in - stand
    keys = [(0.0, "stand"), (0.10, "jump"), (0.20, "stand"), (0.34, "crouch"), (0.46, "up"), (0.58, "down"), (0.70, "up"), (0.84, "crouch"), (1.0, "stand")]
    up, down = pushup(0.0, hand_z=0), pushup(0.5, hand_z=0)
    zoff = 19.0 - 17.4

    def shape(n):
        if n == "stand":
            return dict(hips=(0, 11.1, 0), pitch=0, torso=4, rh=(-6, 12, 0.5), rf=(-2.2, 0, 0))
        if n == "jump":
            return dict(hips=(0, 17.5, 0), pitch=0, torso=-4, rh=(-7, 33, 1), rf=(-2.2, 6.2, -0.5))
        if n == "crouch":
            return dict(hips=(0, 6.5, -5.5), pitch=0, torso=74, rh=(-5.2, 0, 4.5), rf=(-3.0, 0, -3.5))
        st = up if n == "up" else down
        return dict(hips=(0, st.hips[1], st.hips[2] + zoff), pitch=st.rot[0], torso=0, rh=(-5.2, 0, 1.6), rf=(-2.0, 0, -19 + zoff))
    for (a, na), (b, nb) in zip(keys, keys[1:]):
        if a <= p <= b:
            t = (p - a) / (b - a)
            t = t * t * (3 - 2 * t)
            A, B = shape(na), shape(nb)
            v = {k: mix(A[k], B[k], t) for k in A}
            break
    r, f = v["rh"], v["rf"]
    if na in ("crouch", "up") and nb in ("crouch", "up"):  # the feet hop back and in
        f = (f[0], f[1] + 2.4 * math.sin(math.pi * t), f[2])
    toes = v["pitch"] > 40
    return Step(v["hips"], pitch=v["pitch"], torso=(v["torso"], 0, 0), head=(-0.42 * (v["pitch"] + v["torso"]), 0, 0), rh=(r, PALM), lh=((-r[0], r[1], r[2]), PALM),
                rf=(f, TOES if toes else SOLE), lf=((-f[0], f[1], f[2]), TOES if toes else SOLE), elbows=(-13, 8, -4), knees=(-4, 5, 12))


@exercise("jumprope", ticks=10, steps=20)
def _(p):
    up = max(0.0, math.sin(2 * math.pi * p)) * 3.4
    k = max(0.0, -math.sin(2 * math.pi * p)) * 0.22
    a = 2 * math.pi * p
    wrist = (1.1 * math.cos(a), 1.1 * math.sin(a))
    st = squat_step(k, feet=1.9, lean=16, back=2, rise=up)
    return Step(**st, rh=((-9.2, 12.6 + up + wrist[1], 2.2 + wrist[0]), PALM), lh=((9.2, 12.6 + up + wrist[1], 2.2 + wrist[0]), PALM), elbows=(-8, 13, -5))


# ------------------------------------------------------------------ with a weight in the hands
# The game hangs the weight half way between the hands: a stone 10 wide, so the hands are 11 apart, a little under its middle.

def held(y, z, half=5.4):
    return dict(rh=((-half, y, z), PALM), lh=((half, y, z), PALM))


@exercise("press", extra=(((130, 126, 120), (-5, 27, -3), (5, 35, 5)),))
def _(p):
    k = dip(p)
    y, z = mix(30.2, 19.0, k), mix(0.8, 5.6, math.sin(math.pi * min(1.0, k)) * 0.55 + 0.45 * k)
    bow = math.sin(math.pi * k)
    return Step((0, 11.1 - 0.3 * bow, 0.9 * bow), torso=(-9 * bow - 3 * k, 0, 0), waist=-3 * bow, head=(-10 * bow, 0, 0), **held(y, z),
                rf=((-3.6, 0, 1.2), SOLE), lf=((3.6, 0, -1.2), SOLE), elbows=(-9, 12, 7), knees=(-5, 6, 9))


@exercise("press_one", extra=(((130, 126, 120), (-9, 28, -2), (-3, 34, 4)),))
def _(p):
    k = dip(p)
    return Step((0.5, 11.1, 0), torso=(-3 * k, 0, mix(9, -2, k)), head=(-14 * (1 - k), 12 * (1 - k), 0),
                rh=((mix(-4.2, -7.2, k), mix(29.4, 19.4, k), mix(0.4, 2.6, k)), PALM), lh=((6.4, 12.4, 0.5), PALM),
                rf=((-3.6, 0, 0), SOLE), lf=((3.6, 0, 0), SOLE), elbows=(-13, 13, 5), knees=(-5, 6, 9))


@exercise("deadlift", extra=(((130, 126, 120), (-5, 9, 2), (5, 17, 10)),))
def _(p):
    k = dip(p)
    y = mix(11.6, 3.4, k)
    return Step((0, mix(11.1, 7.2, k), -4.6 * k), torso=(mix(-4, 62, k), 0, 0), waist=8 * k, head=(-34 * k, 0, 0), **held(y, mix(4.4, 5.4, k)),
                rf=((-3.8, 0, 0), SOLE), lf=((3.8, 0, 0), SOLE), elbows=(-8, 12, 0), knees=(-7, 6, 9))


@exercise("front_squat", extra=(((130, 126, 120), (-5, 15, 3), (5, 23, 11)),))
def _(p):
    k = dip(p)
    st = squat_step(k, lean=16, back=2.4, deep=5.6)
    drop = 11.1 - st["hips"][1]
    lean = math.sin(math.radians(st["torso"][0])) * 9
    return Step(**st, head=(-12 * k, 0, 0), **held(17.2 - drop - 0.8 * k, 6.2 - 2.4 * k + lean), elbows=(-9, 9, 6))


@exercise("back_squat", extra=(((150, 110, 70), (-16, 20, -5), (16, 24, -1)),))
def _(p):
    k = dip(p)
    st = squat_step(k, lean=30, back=4.2, deep=5.6, feet=4.0)
    return Step(**st, head=(-24 * k, 0, 0), rh=dict(rot=(-58, 0, 62), bend=132), lh=dict(rot=(-58, 0, -62), bend=132))


@exercise("row", extra=(((130, 126, 120), (-5, 2, 2), (5, 10, 10)),))
def _(p):
    k = 1 - dip(p)
    return Step((0, 9.6, -3.6), torso=(58, 0, 0), waist=6, head=(-34, 0, 0), **held(mix(4.6, 11.0, 1 - k), 5.6), elbows=(-10, 20, -6),
                rf=((-3.4, 0, 0), SOLE), lf=((3.4, 0, 0), SOLE), knees=(-5, 6, 9))


@exercise("curl", extra=(((130, 126, 120), (-5, 9, 4), (5, 17, 12)),))
def _(p):
    k = 1 - dip(p)
    a = mix(math.radians(8), math.radians(142), 1 - k)
    y, z = 15.6 - 5.6 * math.cos(a), 0.6 + 5.6 * math.sin(a)
    return Step((0, 11.1, 0), torso=(-5 * math.sin(math.pi * k), 0, 0), **held(y, z + 1.0, 5.0), rf=((-3.2, 0, 0.8), SOLE), lf=((3.2, 0, -0.8), SOLE),
                elbows=(-5, 15, -1))


@exercise("hammer", ticks=30, steps=30)
def _(p):
    """The stone hammer: from behind the shoulder over the head and down before the knees, both hands on the shaft."""
    k = 1 - dip(p)
    y = mix(9.5, 27.6, k ** 0.8)
    z = mix(8.2, -1.8, k)
    return Step((0, mix(9.2, 11.1, k), -1.6 * (1 - k)), torso=(mix(30, -14, k), 0, 0), waist=mix(8, -4, k), head=(mix(-12, 6, k), 0, 0),
                rh=((-1.6, y, z), PALM), lh=((1.8, y + 1.2 * (2 * k - 1), z - 1.0), PALM), rf=((-4.4, 0, -1.0), SOLE), lf=((4.4, 0, 1.0), SOLE), knees=(-7, 6, 9))


# ------------------------------------------------------------------ hanging

@exercise("pullup", ticks=30, steps=30, extra=(((110, 84, 60), (-14, 38, -1), (14, 40, 1)),))
def _(p):
    k = 1 - dip(p)  # phase 0 = chin over the bar, 0.5 = hanging long (a rep is: down, then up)
    bar = 38.0
    sh = mix(bar - 9.3, bar - 2.0, k)
    lean = -12 * k
    return Step((0, sh - 9.3, -1.6 * k), torso=(lean, 0, 0), head=(-10 * k, 0, 0), rh=((-6.0, bar, 0), PALM), lh=((6.0, bar, 0), PALM), elbows=(-10, sh - 7, 3),
                rf=dict(rot=(-10 - 12 * k, 0, 3), bend=26 + 26 * k), lf=dict(rot=(-4 - 6 * k, 0, -3), bend=34 + 30 * k))


# ------------------------------------------------------------------ in the water: the ground line is the entity's feet, the surface about 8 up

def swim_kick(p, beats, amp, side):
    w = math.sin(2 * math.pi * beats * p + (0 if side > 0 else math.pi))
    lag = math.sin(2 * math.pi * beats * p + (0 if side > 0 else math.pi) - 0.9)
    return dict(rot=(amp * w, 0, -side * 2), bend=max(0.0, 12 - 16 * lag))


@exercise("crawl", ticks=30, steps=36, yaw=60)
def _(p):
    a = 2 * math.pi * p
    roll = 34 * math.sin(a)

    def arm(q, side):
        q = q % 1.0
        # 0 reach .. 0.5 pull under the body to the hip .. 1 back over the water
        if q < 0.5:
            t = q / 0.5
            t = t * t * (3 - 2 * t) * 0.5 + t * 0.5
            return dict(rot=(mix(-176, 14, t), side * 10 * math.sin(math.pi * t), -side * 4), bend=62 * math.sin(math.pi * t) ** 1.2)
        t = (q - 0.5) / 0.5
        return dict(rot=(mix(14, 184, t), 0, -side * (10 + 26 * math.sin(math.pi * t))), bend=max(0.0, 96 * math.sin(math.pi * min(1, t * 1.15))) if t < 0.87 else 0)
    breathe = max(0.0, math.sin(a)) ** 2
    return _crawl(p, roll, breathe, arm)


def _crawl(p, roll, breathe, arm):
    st = Step((0, 5.2, 0), pitch=84, torso=(-4, roll * 0.9, 0), head=(-26 + 10 * breathe, -roll * 0.5 + 62 * breathe, 0),
              rh=arm(p, -1), lh=arm(p + 0.5, 1), rf=swim_kick(p, 3, 17, -1), lf=swim_kick(p, 3, 17, 1))
    return st


@exercise("breaststroke", ticks=36, steps=36, yaw=60)
def _(p):
    # 0..0.35 arms sweep out and in, 0.35..0.55 shoot forward while the legs draw up and kick, then glide
    out = math.sin(math.pi * min(1.0, p / 0.35)) if p < 0.35 else 0.0
    up = math.sin(math.pi * min(1.0, p / 0.5)) if p < 0.5 else 0.0
    fold = math.sin(math.pi * (p - 0.12) / 0.45) if 0.12 < p < 0.57 else 0.0
    tuck = math.sin(math.pi * (p - 0.2) / 0.22) if 0.2 < p < 0.42 else 0.0
    arm = lambda s: dict(rot=(-176 + 62 * out + 40 * tuck, 0, -s * (46 * out)), bend=70 * out * out + 96 * tuck)
    leg = lambda s: dict(rot=(-46 * fold, 0, -s * (4 + 30 * fold)), bend=112 * fold)
    return Step((0, 5.0 + 1.2 * up, 0), pitch=84 - 16 * up, torso=(-6 - 14 * up, 0, 0), waist=-6 * up, head=(-20 - 34 * up, 0, 0), rh=arm(-1), lh=arm(1), rf=leg(-1), lf=leg(1))


@exercise("butterfly", ticks=28, steps=36, yaw=60)
def _(p):
    a = 2 * math.pi * p
    if p < 0.5:
        t = p / 0.5
        rot, bend, wide = mix(-176, 14, t * t * (3 - 2 * t)), 58 * math.sin(math.pi * t), 16 * math.sin(math.pi * t)
    else:
        t = (p - 0.5) / 0.5
        rot, bend, wide = mix(14, 184, t), 10 * math.sin(math.pi * t), 74 * math.sin(math.pi * t)
    arm = lambda s: dict(rot=(rot, 0, -s * wide), bend=bend)
    wave, kick = math.sin(a - 0.5), math.sin(2 * a)
    leg = lambda s: dict(rot=(16 * math.sin(2 * a), 0, -s * 1.5), bend=max(0.0, 18 - 30 * math.sin(2 * a - 0.9)))
    lift = max(0.0, math.sin(a - 2.4))
    return Step((0, 5.2 + 1.0 * kick, 0), pitch=84 - 10 * lift, torso=(-12 * lift + 8 * wave, 0, 0), waist=-10 * lift + 8 * wave, head=(-16 - 36 * lift, 0, 0),
                rh=arm(-1), lh=arm(1), rf=leg(-1), lf=leg(1))


@exercise("backstroke", ticks=30, steps=36, yaw=60)
def _(p):
    a = 2 * math.pi * p
    roll = -26 * math.sin(a)

    def arm(q, side):
        q = q % 1.0
        if q < 0.5:  # over the water, straight, past the ear
            return dict(rot=(mix(0, -180, q / 0.5), 0, -side * 6), bend=0)
        t = (q - 0.5) / 0.5  # the pull, beside the body and a little under it
        return dict(rot=(mix(-180, -360, t), 0, -side * 34 * math.sin(math.pi * t)), bend=54 * math.sin(math.pi * t))
    return Step((0, 5.4, 0), pitch=-82, torso=(4, roll * 0.8, 0), head=(14, -roll * 0.7, 0), rh=arm(p, -1), lh=arm(p + 0.5, 1),
                rf=swim_kick(p, 3, 15, -1), lf=swim_kick(p, 3, 15, 1))


@exercise("tree_run", ticks=10, steps=20, yaw=70)
def _(p):
    """Up a trunk 5 px before the hips: the body lies in the air with its feet on the bark, arms trailing like a ninja's."""
    a = 2 * math.pi * p
    s = math.sin(a)
    return Step((0, 7.6 + 0.5 * abs(s), -6.2), pitch=-76, torso=(14, 5 * s, 0), head=(-22, 0, 0), rh=dict(rot=(56 + 6 * s, 0, 10), bend=14), lh=dict(rot=(56 - 6 * s, 0, -10), bend=14),
                rf=dict(rot=(-8 - 48 * s, 0, 0), bend=30 + 34 * math.cos(a)), lf=dict(rot=(-8 + 48 * s, 0, 0), bend=30 - 34 * math.cos(a)))


@exercise("kata", ticks=17, yaw=130)
def _(p):
    """Only for the wheel's picture and for ninjas without a style: a deep step and a straight fist (the game plays the style's own blows)."""
    k = dip(p)
    return Step((0, 9.6 - 0.8 * k, 1.4 * k), torso=(8 * k, -34 + 62 * k, 0), head=(0, 26 - 44 * k, 0), rh=dict(rot=(-60 - 28 * k, 6, 6), bend=96 * (1 - k)), lh=dict(rot=(-78 + 62 * k, 0, -6), bend=30 + 70 * k),
                rf=((-3.8, 0, -4.6), SOLE), lf=((3.8, 0, 5.4), SOLE), knees=(-5, 6, 8))


def signs(p):
    from seals import SEAL_SHAPES
    names = ["rat", "ox", "tiger", "hare", "dragon", "snake", "horse", "ram", "monkey", "bird", "dog", "boar"]
    r, l, turn = SEAL_SHAPES[names[int(p * 12) % 12]]
    return Step((0, 11.2, 0), torso=(4, turn, 0), head=(6, -turn, 0), rh=dict(rot=(r[0] + 26, r[1], 0), bend=r[3] - 34), lh=dict(rot=(l[0] + 26, l[1], 0), bend=l[3] - 34),
                rf=((-3.6, 0, 1.4), SOLE), lf=((3.6, 0, -1.4), SOLE), knees=(-4, 6, 6))


@exercise("seals", ticks=48, steps=48)
def _(p):
    return signs(min(p, 0.9999))


@exercise("listen", ticks=80, steps=20)
def _(p):
    b = math.sin(2 * math.pi * p)
    return Step((0, 10.4 + 0.12 * b, 0), torso=(6, 0, 0), head=(16, 6 * b, 0), rh=dict(rot=(-34, 0, 14), bend=52), lh=dict(rot=(-22, 0, -16), bend=44),
                rf=((-4.6, 0, 2.6), SOLE), lf=((4.6, 0, -2.6), SOLE), knees=(-6, 6, 6))


@exercise("leaves", ticks=80, steps=40)
def _(p):
    a = 2 * math.pi * p
    r, l = max(0, math.sin(a)) ** 2, max(0, -math.sin(a)) ** 2
    return Step((1.2 * math.sin(a), 10.6, 0), torso=(-4, 14 * math.sin(a), 0), head=(-20, -10 * math.sin(a), 0), rh=dict(rot=(-40 - 105 * r, 0, 10), bend=70 - 50 * r),
                lh=dict(rot=(-40 - 105 * l, 0, -10), bend=70 - 50 * l), rf=((-4.6, 0, 1.6), SOLE), lf=((4.6, 0, -1.6), SOLE), knees=(-6, 6, 6))


@exercise("sit", ticks=80, steps=20)
def _(p):
    b = math.sin(2 * math.pi * p)
    return Step((0, 3.6 + 0.08 * b, 0), torso=(12, 0, 0), waist=4, head=(16, 0, 0), rh=dict(rot=(-34, 0, 8), bend=44), lh=dict(rot=(-34, 0, -8), bend=44),
                rf=dict(rot=(-86, 34, 0), bend=112), lf=dict(rot=(-86, -34, 0), bend=112))


@exercise("read", ticks=100, steps=25)
def _(p):
    b = math.sin(2 * math.pi * p)
    turn = max(0, 1 - abs(p - 0.9) / 0.08)
    return Step((0, 11.6, 0), torso=(2, 0, 0), head=(24, 5 * b, 0), rh=dict(rot=(-46 - 8 * turn, -18 - 16 * turn, 0), bend=62), lh=dict(rot=(-46, 18, 0), bend=62),
                rf=((-2.6, 0, 0.6), SOLE), lf=((2.6, 0, -0.6), SOLE), knees=(-3, 6, 9))


@exercise("soak", ticks=80, steps=20)
def _(p):
    b = math.sin(2 * math.pi * p)
    return Step((0, 2.2 + 0.15 * b, -2), torso=(-14 + b, 0, 0), waist=-4, head=(-8 + 2 * b, 0, 3), rh=dict(rot=(-28, 0, 66), bend=26), lh=dict(rot=(-28, 0, -66), bend=26),
                rf=dict(rot=(-82, 8, 0), bend=10), lf=dict(rot=(-76, -8, 0), bend=22))


@exercise("tread", ticks=30, steps=36)
def _(p):
    a = 2 * math.pi * p
    arm = lambda s: dict(rot=(-42 + 8 * math.sin(2 * a), 0, -s * (40 + 22 * math.sin(a * 2 + 0.6))), bend=48)
    leg = lambda s: dict(rot=(-44 + 18 * math.sin(a + (0 if s > 0 else math.pi)), 0, -s * (16 + 10 * math.cos(a + (0 if s > 0 else math.pi)))), bend=62 + 34 * math.sin(a + (0.8 if s > 0 else math.pi + 0.8)))
    return Step((0, 11 + 0.5 * math.sin(2 * a), 0), torso=(8, 0, 0), head=(-10, 0, 0), rh=arm(-1), lh=arm(1), rf=leg(-1), lf=leg(1))


# ------------------------------------------------------------------ on the way: carrying, on the hands, up a wall

@exercise("carry", only=("right_arm", "left_arm", "head", "torso"), extra=(((130, 126, 120), (-5, 29, -3), (5, 37, 5)),))
def _(p):
    b = 0.35 * math.sin(2 * math.pi * p)
    return Step((0, 11.1, 0), torso=(-3, 0, 0), head=(5, 0, 0), **held(29.0 + b, 0.2, 5.8), elbows=(-11, 20, 6))


@exercise("handwalk", ticks=20, steps=20, yaw=70)
def _(p):
    a = 2 * math.pi * p
    up = lambda s: 2.6 * max(0.0, math.sin(a + (0 if s < 0 else math.pi)))
    fwd = lambda s: 3.4 * math.cos(a + (0 if s < 0 else math.pi))
    sway = 1.0 * math.sin(a)
    return Step((-sway, 9.1 + 9.375, 1.4), pitch=180, roll=3.5 * math.sin(a), head=(-62, 0, 0), rh=((-4.6 - sway * 0.2, up(-1), fwd(-1)), PALM), lh=((4.6 - sway * 0.2, up(1), fwd(1)), PALM),
                elbows=(-12, 6, -8), rf=dict(rot=(-34 + 10 * math.sin(a), 0, 4), bend=64 + 8 * math.sin(a)), lf=dict(rot=(-24 - 10 * math.sin(a), 0, -4), bend=52 - 8 * math.sin(a)))


def climb_step(p, one=False):
    """Up a wall 5 px before the hips. Phase 0..0.5 the right hand and left foot reach, 0.5..1 the others; holds pass under them by 12 px a cycle."""
    def hold(q):
        """0..0.5 reaches up, 0.5..1 pulled down as the body rises: height against the middle, and how far off the wall."""
        q %= 1.0
        if q < 0.42:
            t = q / 0.42
            t = t * t * (3 - 2 * t)
            return -6 + 12 * t, 2.2 * math.sin(math.pi * t)
        return 6 - 12 * (q - 0.42) / 0.58, 0.0
    rh, ro = hold(p)
    lh, lo = hold(p + 0.5)
    lf, lfo = hold(p + 0.04)
    rf, rfo = hold(p + 0.54)
    wall = 6.4
    sway = 1.0 * math.sin(2 * math.pi * p)
    st = Step((sway, 11.0, 0.6), torso=(6, -8 * math.sin(2 * math.pi * p), -4 * math.sin(2 * math.pi * p)), head=(-24, 10 * math.sin(2 * math.pi * p), 0),
              rh=((-5.4, 25.4 + rh * 0.55, wall - ro), PALM), lh=((5.4, 25.4 + lh * 0.55, wall - lo), PALM),
              rf=((-3.6, 4.4 + rf * 0.42, wall - 1.2 - rfo), TOES), lf=((3.6, 4.4 + lf * 0.42, wall - 1.2 - lfo), TOES), elbows=(-11, 17, -2), knees=(-9, 9, 6))
    if one:
        st.limbs["left_arm"] = dict(rot=(38, -34, 14), bend=96)
        st.limbs["right_arm"] = ((-2.6, 26.0 + rh * 0.5, wall - ro), PALM)
    return st


@exercise("climb", ticks=24, steps=24, yaw=130)
def _(p):
    return climb_step(p)


@exercise("climb_one", ticks=24, steps=24, yaw=130)
def _(p):
    return climb_step(p, one=True)


# ------------------------------------------------------------------ standing still, and against wood

@exercise("stance", ticks=40)
def _(p):
    b = math.sin(2 * math.pi * p)
    return Step((0, 7.3 + 0.18 * b, -0.6), torso=(3, 0, 0), waist=2, head=(-2, 0, 0), rh=((-3.4, 15.6, 7.4), PALM), lh=((3.4, 15.6, 7.4), PALM), elbows=(-11, 13, 1),
                rf=((-7.2, 0, 0), SOLE), lf=((7.2, 0, 0), SOLE), knees=(-12, 7, 6))


@exercise("balance", ticks=40)
def _(p):
    b = math.sin(2 * math.pi * p)
    return Step((0.9, 11.0, 0), torso=(4, 0, 3 * b), head=(-3, 0, -2 * b), rh=dict(rot=(-20, 0, 74 + 7 * b), bend=12), lh=dict(rot=(-20, 0, -74 + 7 * b), bend=12),
                rf=dict(rot=(-86, 10, 0), bend=104), lf=((0.6, 0, 0), SOLE), knees=(-3, 6, 9))


@exercise("stretch", ticks=60, steps=30)
def _(p):
    side = math.sin(2 * math.pi * p)
    k = abs(side) ** 0.7
    s = 1 if side > 0 else -1
    return Step((0, 10.6 - 1.6 * k, -2.6 * k), torso=(66 * k, 0, 14 * s * k), waist=16 * k, head=(6 * k, 0, 0),
                rh=(mix((-6.2, 12.5, 0.6), (4.8 * s - 1.6, 3.4, 3.0), k), PALM), lh=(mix((6.2, 12.5, 0.6), (4.8 * s + 1.6, 3.4, 3.0), k), PALM),
                elbows=(-12, 12, 4), rf=((-5.6, 0, 0), SOLE), lf=((5.6, 0, 0), SOLE), knees=(-7, 6, 6))


def strike(p, right_hit, left_hit, base, twist=26):
    """Two halves: first the right strikes, then the left; `hit(t)` 0 in guard, 1 out on the wood."""
    def out(q):
        q %= 1.0
        if q < 0.16:
            t = q / 0.16
            return t * t
        if q < 0.24:
            return 1.0
        return max(0.0, 1 - (q - 0.24) / 0.22)
    r, l = out(p), out(p + 0.5)
    st = base(r, l)
    st.torso = (st.torso[0], twist * (l - r) * -1, 0)
    st.limbs["right_arm"], st.limbs["left_arm"] = right_hit(r), left_hit(l)
    return st


def fighting(r, l):
    return Step((0, 9.6, -0.8 + 1.0 * max(r, l)), torso=(8, 0, 0), waist=3, head=(-4, 0, 0), rf=((-4.0, 0, -4.4), SOLE), lf=((3.6, 0, 4.4), SOLE), knees=(-7, 6, 9), elbows=(-10, 13, 0))


@exercise("post", ticks=20, steps=40)
def _(p):
    return strike(p, lambda k: (mix((-4.6, 15.0, 4.0), (-1.2, 19.4, 13.2), k), PALM), lambda k: (mix((4.6, 15.0, 4.0), (1.2, 19.4, 13.2), k), PALM), fighting)


@exercise("wooden_man", ticks=20, steps=40)
def _(p):
    st = strike(p, lambda k: (mix((-3.6, 17.6, 6.4), (2.4, 21.0, 10.6), k), PALM), lambda k: (mix((3.6, 17.6, 6.4), (-2.4, 21.0, 10.6), k), PALM), fighting, twist=18)
    return st


@exercise("dodge", ticks=24, steps=24)
def _(p):
    a = 2 * math.pi * p
    s = math.sin(a)
    return Step((4.6 * s, 9.2 - 1.8 * abs(s), -0.5), torso=(14, 0, 24 * s), waist=5, head=(-8, 0, -16 * s), rh=dict(rot=(-74, -8, 6), bend=100), lh=dict(rot=(-74, 8, -6), bend=100),
                rf=((-5.4, 0, -1.5), SOLE), lf=((5.4, 0, 1.5), SOLE), knees=(-8, 6, 9))


@exercise("sit", ticks=60, steps=12)
def _(p):
    b = 0.8 * math.sin(2 * math.pi * p)
    return Step((0, 2.6, 0), torso=(4 + b, 0, 0), waist=4, head=(10, 0, 0), rh=dict(rot=(-34, -14, 2), bend=36), lh=dict(rot=(-34, 14, -2), bend=36),
                rf=dict(rot=(-88, 44, 0), bend=112), lf=dict(rot=(-88, -44, 0), bend=112))


@exercise("armwrestle", ticks=40, steps=20)
def _(p):
    """Phase 0 losing (the back of the hand goes down), 0.5 even, 1 won."""
    w = mix(-1.0, 1.0, p)
    return Step((0, 6.4, -5.0), torso=(26, 0, -10 * w), waist=6, head=(-6, 0, 8 * w), rh=((-1.6 - 5.0 * w, mix(20.4, 16.8, abs(w)), 9.4), PALM), elbows=(-6, 10, 9),
                lh=((6.4, 14.4, 6.0), PALM), rf=((-4.4, 0, -4), SOLE), lf=((4.4, 0, 0), SOLE), knees=(-6, 7, 9))


# ------------------------------------------------------------------ the life of people (talk/, master/MasterLife)

FEET = dict(rf=((-2.6, 0, 0.5), SOLE), lf=((2.6, 0, -0.5), SOLE), knees=(-3, 6, 9))
CROSSED = dict(rf=dict(rot=(-88, 44, 0), bend=112), lf=dict(rot=(-88, -44, 0), bend=112))


@exercise("tea", ticks=120, steps=40)
def _(p):
    b = math.sin(2 * math.pi * p)
    k = max(0, 1 - abs(p - 0.7) / 0.16)
    k = k * k * (3 - 2 * k)  # a sip now and then
    return Step((0, 2.6, 0), torso=(6 - 6 * k, 0, 0), waist=4, head=(14 - 24 * k, 0, 0), rh=(mix((-2.2, 9.4 + 0.1 * b, 6.4), (-1.2, 14.6, 5.6), k), PALM),
                lh=(mix((2.2, 9.0 + 0.1 * b, 6.4), (1.4, 14.0, 5.4), k), PALM), elbows=(-9, 8, 2), **CROSSED)


@exercise("doze", ticks=130, steps=40)
def _(p):
    b = math.sin(2 * math.pi * p)
    nod = max(0, 1 - abs(p - 0.82) / 0.1)
    return Step((0, 2.6, 0), torso=(15 + 1.5 * b, 0, 2), waist=8, head=(38 + 2 * b - 20 * nod, 0, 9), rh=dict(rot=(-30, -16, 2), bend=40), lh=dict(rot=(-30, 16, -2), bend=40), **CROSSED)


@exercise("write", ticks=60, steps=40)
def _(p):
    w = math.sin(2 * math.pi * p)
    return Step((0, 2.6, 0), torso=(16, 0, 0), waist=8, head=(26, 4 * w, 0), rh=((-1.6 + 1.4 * w, 6.4 + 0.25 * math.sin(p * 120), 8.2), PALM), lh=((4.0, 6.2, 7.4), PALM), elbows=(-10, 7, 2), **CROSSED)


@exercise("crossed", ticks=90, steps=24)
def _(p):
    b = math.sin(2 * math.pi * p)
    return Step((0, 11.0, 0), torso=(-2 + 0.8 * b, 0, 0), head=(3 - b, 0, 0), rh=((3.0, 16.0 + 0.15 * b, 4.0), PALM), lh=((-3.0, 17.2 + 0.15 * b, 4.6), PALM), elbows=(-9, 14, 4), **FEET)


@exercise("hips", ticks=90, steps=24)
def _(p):
    b = math.sin(2 * math.pi * p)
    return Step((0, 11.0, 0), torso=(-3 + 0.8 * b, 0, 0), head=(-2 - b, 0, 0), rh=((-5.4, 12.4 + 0.1 * b, 1.6), PALM), lh=((5.4, 12.4 + 0.1 * b, 1.6), PALM), elbows=(-13, 16, -3),
                rf=((-3.8, 0, 0), SOLE), lf=((3.8, 0, 0), SOLE), knees=(-5, 6, 9))


# ------------------------------------------------------------------ against somebody

@exercise("arm_wrestle", ticks=40, steps=20, loop=False, extra=(((120, 86, 52), (-7.5, 0, 6), (7.5, 17, 21)),))
def _(p):
    """0: their hand has mine down; 0.5 even; 1: theirs is down. The elbow stays on the barrel."""
    w = p * 2 - 1
    k = abs(w)
    return Step((0, 9.6, -4.0), torso=(30 + 3 * k, 0, 11 * w), waist=8, head=(-20, 0, -9 * w), rh=((-0.4 + 5.2 * w, 23.2 - 3.4 * k * k, 10.8 - 1.2 * k), PALM), elbows=(-8, 15, 9),
                lh=((6.6, 17.6, 8.6), PALM), rf=((-4.6, 0, -8.6), SOLE), lf=((4.6, 0, 1.2), SOLE), knees=(-6, 7, 9))


@exercise("iron_body", ticks=40)
def _(p):
    """Hands behind the back, the belly open; at the start of every beat the whole body closes."""
    k = max(0, math.cos(2 * math.pi * p)) ** 3
    return Step((0, mix(10.9, 9.7, k), -0.6), torso=(mix(-4, 9, k), 0, 0), waist=mix(-3, 7, k), head=(mix(2, 8, k), 0, 0), rh=((-4.4, mix(12.4, 14.6, k), mix(-3.4, 1.4, k)), PALM),
                lh=((4.4, mix(12.4, 14.6, k), mix(-3.4, 1.4, k)), PALM), elbows=(-13, 15, mix(-5, -1, k)), rf=((-5.4, 0, 0), SOLE), lf=((5.4, 0, 0), SOLE), knees=(-9, 7, 6))


# ------------------------------------------------------------------ once: played by time, not by phase

@exercise("strain", ticks=24, steps=24, loop=False, extra=(((130, 126, 120), (-6, 0, 3), (6, 10, 13)),))
def _(p):
    k = math.sin(math.pi * min(1, p * 1.15)) if p < 0.87 else 0
    shake = 0.35 * math.sin(p * 90) * k
    return Step((0, mix(11.1, 7.4, k), -4.8 * k), torso=(mix(0, 58, k) + 3 * shake, 0, shake * 3), waist=8 * k, head=(-30 * k, shake * 5, 0),
                rh=(mix((-6.2, 12.2, 0.6), (-5.4, 4.4 + shake, 5.4), k), PALM), lh=(mix((6.2, 12.2, 0.6), (5.4, 4.4 + shake, 5.4), k), PALM),
                rf=((-3.8, 0, 0), SOLE), lf=((3.8, 0, 0), SOLE), elbows=(-9, 12, 0), knees=(-7, 6, 9))


@exercise("hurl", ticks=14, steps=14, loop=False)
def _(p):
    back = math.sin(math.pi * min(1, p / 0.45)) if p < 0.45 else 0
    out = 0 if p < 0.3 else min(1, (p - 0.3) / 0.25)
    end = 0 if p < 0.7 else (p - 0.7) / 0.3
    y, z = mix(29.4, 17.5, out), mix(0.2, 11.0, out) - 3.4 * back * (1 - out)
    y, z = mix(y, 12.4, end), mix(z, 1.0, end)
    return Step((0, 10.4 + 0.7 * end, 2.6 * out * (1 - end) - 1.4 * back), torso=(mix(-20 * back, 30, out) * (1 - end), 0, 0), waist=6 * out * (1 - end), head=(-10 * out * (1 - end), 0, 0),
                **held(y, z, 5.6), elbows=(-11, 18, 2), rf=((-3.4, 0, -4.6 * (1 - end)), SOLE), lf=((3.4, 0, 5.0 * (1 - end)), SOLE), knees=(-5, 6, 9))


@exercise("tear", ticks=20, steps=20, loop=False)
def _(p):
    k = math.sin(math.pi * 0.5 * min(1, p / 0.3)) if p < 0.55 else max(0, 1 - (p - 0.55) / 0.3)
    pull = 0 if p < 0.4 else min(1, (p - 0.4) / 0.3)
    shake = 0.4 * math.sin(p * 110) if 0.2 < p < 0.55 else 0
    return Step((0, mix(11.1, 6.6, k), -5.0 * k), torso=(mix(0, 62, k) - 14 * pull * (1 - k), 0, shake * 3), waist=8 * k, head=(-26 * k, 0, 0),
                rh=(mix((-6.2, 12.2, 0.6), (-5.0, 2.6 + shake, 6.6), k), PALM), lh=(mix((6.2, 12.2, 0.6), (5.0, 2.6 + shake, 6.6), k), PALM),
                rf=((-4.4, 0, 0), SOLE), lf=((4.4, 0, 0), SOLE), elbows=(-9, 12, 0), knees=(-7, 6, 9))


@exercise("drop_weights", ticks=18, steps=18, loop=False)
def _(p):
    k = math.sin(math.pi * p) ** 0.6 if 0 < p < 1 else 0
    return Step((0, 11.1, 0), torso=(-6 * k, 0, 0), head=(10 * k, 0, 0), rh=dict(rot=(8 * k, 0, 6 + 34 * k), bend=6), lh=dict(rot=(8 * k, 0, -6 - 34 * k), bend=6),
                rf=((-2.2 - 1.6 * k, 0, 0), SOLE), lf=((2.2 + 1.6 * k, 0, 0), SOLE))


def main():
    args = sys.argv[1:]
    out = None
    if "--sheet" in args:
        i = args.index("--sheet")
        out = args[i + 1]
        del args[i:i + 2]
    done = []
    for name, (f, kw) in ALL.items():
        if args and not any(a in name for a in args):
            continue
        a = bake("gym_" + name, f, **{k: v for k, v in kw.items() if k in ("ticks", "steps", "near", "loop", "worst")})
        if "only" in kw:
            for _, pose in a.frames:
                for bone in [b for b in pose.bones if b not in kw["only"]]:
                    del pose.bones[bone]
        a.yaw = kw.get("yaw", 60)
        a.extra = kw.get("extra", ())
        a.write()
        done.append(a)
    if out:
        sheet([a for a in done if "body" in a.frames[0][1].bones], out)
    print(len(done), "exercises")


if __name__ == "__main__":
    main()
