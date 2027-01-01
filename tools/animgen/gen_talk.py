"""gen_talk.py: what hands and heads do while somebody speaks (docs/WAVE_MASTERS_PEOPLE.md), as player_animation/talk_*.json.

python3 tools/animgen/gen_talk.py [--sheet out.png] [name ...]
Only the trunk, the arms and the head move, so they fit any stance. The lengths stand in talk/Talk.GESTURES too.
"""
import math
import os
import sys

sys.path.insert(0, os.path.dirname(__file__))
from gym import PALM, SOLE, Step, bake, sheet  # noqa: E402

ALL = {}
REST_R, REST_L = (-6.0, 11.8, 0.8), (6.0, 11.8, 0.8)
LEGS = dict(rf=((-2.2, 0, 0), SOLE), lf=((2.2, 0, 0), SOLE), knees=(-3, 6, 9))


def gesture(name, ticks):
    def wrap(f):
        ALL[name] = (f, ticks)
        return f
    return wrap


def mix(a, b, t):
    return a + (b - a) * t if not isinstance(a, tuple) else tuple(x + (y - x) * t for x, y in zip(a, b))


def ease(t):
    t = max(0.0, min(1.0, t))
    return t * t * (3 - 2 * t)


def hold(p, up=0.22, down=0.78):
    """Rises, stays, goes back."""
    return ease(p / up) * (1 - ease((p - down) / (1 - down)))


def stand(k, r=None, l=None, torso=(0, 0, 0), waist=0, head=(0, 0, 0), er=(-10, 13, -1)):
    """Hands from rest to r and l, by k; the trunk and the head with them."""
    return Step((0, 11.25, 0), torso=tuple(v * k for v in torso), waist=waist * k, head=tuple(v * k for v in head), rh=(mix(REST_R, r or REST_R, k), PALM),
                lh=(mix(REST_L, l or REST_L, k), PALM), elbows=er, **LEGS)


@gesture("nod", 20)
def _(p):
    return stand(1, head=(16 * max(0, math.sin(p * math.pi * 3)) * (1 - 0.4 * p), 0, 0), torso=(2.5 * math.sin(p * math.pi), 0, 0))


@gesture("shake", 24)
def _(p):
    return stand(1, head=(5 * math.sin(p * math.pi), 20 * math.sin(p * math.pi * 4) * (1 - 0.5 * p), 0))


@gesture("point", 36)
def _(p):
    k = hold(p, 0.24, 0.7)
    jab = 0.9 * math.sin(max(0, p - 0.3) * 24) * (0.3 < p < 0.56)
    return stand(k, r=(-3.4, 19.4, 10.6 + jab), torso=(3, -9, 0), head=(-2, 6, 0), er=(-10, 15, 2))


@gesture("cross", 70)
def _(p):
    k = hold(p, 0.16, 0.86)
    return stand(k, r=(3.0, 16.4, 4.2), l=(-3.0, 17.6, 4.8), torso=(-3, 0, 0), head=(4, 0, 3), er=(-9, 14, 5))


@gesture("bow", 40)
def _(p):
    k = hold(p, 0.3, 0.62)
    return stand(k, r=(-4.0, 11.6, 9.4), l=(4.0, 11.6, 9.4), torso=(30, 0, 0), waist=8, head=(14, 0, 0))


@gesture("thumb", 50)
def _(p):
    k = hold(p, 0.16, 0.8)
    pump = 1.0 * math.sin(min(1, max(0, (p - 0.14) / 0.16)) * math.pi)
    return stand(k, r=(-4.6, 19.2, 9.4 + pump), l=(5.2, 12.8, 1.8), torso=(-4, -12, 0), head=(-5, 10, 4), er=(-11, 13, 2))


@gesture("shrug", 30)
def _(p):
    k = hold(p, 0.28, 0.6)
    return stand(k, r=(-9.6, 15.6, 4.2), l=(9.6, 15.6, 4.2), torso=(-2, 0, 0), head=(3, 0, 11), er=(-9, 13, -3))


@gesture("scratch", 46)
def _(p):
    k = hold(p, 0.24, 0.8)
    rub = math.sin(p * 44) * (0.24 < p < 0.8)
    return stand(k, r=(-3.6 + 0.3 * rub, 24.2 + 0.6 * rub, -3.6), torso=(2, 0, 0), head=(9, -10, 5), er=(-13, 25, 1))


@gesture("think", 60)
def _(p):
    k = hold(p, 0.2, 0.84)
    tap = 0.25 * math.sin(p * 30) * (0.2 < p < 0.84)
    return stand(k, r=(-0.9, 21.4 + tap, 5.6), l=(-3.4, 15.6, 5.0), torso=(3, 0, 0), head=(9, 8, -4), er=(-6, 12, 9))


@gesture("open", 40)
def _(p):
    k = hold(p, 0.26, 0.7)
    return stand(k, r=(-8.6, 16.4, 8.0), l=(8.6, 16.4, 8.0), torso=(-3, 0, 0), head=(-3, 0, 0), er=(-10, 12, -1))


@gesture("fist", 40)
def _(p):
    k = hold(p, 0.2, 0.76)
    shake = 0.5 * math.sin(p * 60) * (0.22 < p < 0.6)
    return stand(k, r=(-4.2, 20.4 + shake, 6.8), l=(5.6, 12.8, 2.2), torso=(4, 8, 0), head=(2, -4, 0), er=(-8, 12, 3))


@gesture("wave", 36)
def _(p):
    k = hold(p, 0.22, 0.78)
    w = math.sin((p - 0.2) * 34) * (0.2 < p < 0.8)
    return stand(k, r=(-8.8 + 2.0 * w, 27.4, 2.0), torso=(0, 0, 2), head=(-3, 0, -5), er=(-13, 20, 1))


@gesture("laugh", 44)
def _(p):
    k = hold(p, 0.16, 0.8)
    ha = math.sin(p * 50) * (0.14 < p < 0.84)
    return stand(k, r=(-1.6, 15.0 + 0.3 * ha, 4.2), l=(5.6, 12.6, 1.6), torso=(-9 + 2.4 * ha, 0, 0), head=(-15 + 3 * ha, 0, 4), er=(-10, 13, 1))


@gesture("hips", 70)
def _(p):
    k = hold(p, 0.16, 0.86)
    return stand(k, r=(-5.4, 12.4, 1.6), l=(5.4, 12.4, 1.6), torso=(-4, 0, 0), head=(-4, 0, 0), er=(-13, 16, -3))


@gesture("shoulder", 50)
def _(p):
    k = hold(p, 0.24, 0.74)
    pat = 0.9 * abs(math.sin(p * 20)) * (0.28 < p < 0.66)
    return stand(k, r=(-2.4, 19.0 + pat, 10.4), torso=(7, -12, 0), head=(3, 8, 3), er=(-9, 13, 3))


@gesture("help", 40)
def _(p):
    k = hold(p, 0.3, 0.7)
    pull = ease((p - 0.42) / 0.24)
    return stand(k, r=(-2.8, 11.8 + 4.5 * pull, 11.2 - 3 * pull), torso=(26 - 16 * pull, -8, 0), waist=8, head=(-10, 6, 0), er=(-9, 11, 3))


@gesture("slump", 60)
def _(p):
    k = hold(p, 0.3, 0.8)
    return stand(k, r=(-5.2, 11.4, 3.2), l=(5.2, 11.4, 3.2), torso=(10, 0, 0), waist=8, head=(24, 0, 3))


def main():
    args = sys.argv[1:]
    out = None
    if "--sheet" in args:
        i = args.index("--sheet")
        out = args[i + 1]
        del args[i:i + 2]
    done = []
    for name, (f, ticks) in ALL.items():
        if args and name not in args:
            continue
        a = bake("talk_" + name, f, ticks=ticks, steps=max(12, ticks // 2), loop=False)
        full = [(ph, {b: dict(v) for b, v in pose.bones.items()}) for ph, pose in a.frames]
        for _, pose in a.frames:
            for bone in [b for b in pose.bones if b in ("body", "right_leg", "left_leg")]:
                del pose.bones[bone]
        a.write()
        for (_, pose), (_, bones) in zip(a.frames, full):
            pose.bones.update(bones)
        a.yaw = 40
        done.append(a)
    if out:
        sheet(done, out, phases=(0, .15, .3, .45, .6, .8))
    print(len(done), "gestures")


if __name__ == "__main__":
    main()
