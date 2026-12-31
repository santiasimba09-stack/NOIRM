#!/usr/bin/env python3
"""Generates every NOIRM animation (v2) into src/main/resources/assets/noirm/player_animation/.

Run from the repo root:  python3 tools/animgen/gen_anims.py
See motion.py for the conventions. Every attack is timed from its move file
(data/noirm/combat/moves/**), so its contact key lands on the tick the server's hit does.

Design notes (inspired by how Epic Fight and Better Combat animate, built from our own poses):
  * whole-body motion: the hips turn and the feet step into every strike, the torso carries the
    arms, the head is left to the engine (it keeps looking at the opponent);
  * anticipation -> fast contact (easing accelerates into the hit) -> follow-through -> settle;
  * each style has its own stance and footwork; combos alternate sides instead of repeating.
  * 2026-11 rebuild: snap key poses (motion.snap), exaggerated for the blocky model, wider and lower
    stances, sub-stances per style (motion.stance_set), hit reactions for combo enders.
"""
import glob
import json
import os
import sys

sys.path.insert(0, os.path.dirname(__file__))
from motion import Anim, P, mirror, mix, full, stance_set, hold_for  # noqa: E402
# The 2026-11 rebuild: every attack is a snap() (key poses: wind-up, snapped and held strike,
# recovery). snap() takes strike()'s arguments, so the moves below read as before.
from motion import snap as _snap  # noqa: E402

_POSES = {}


def strike(name, *args, **kw):
    """snap(), remembering the poses so the same attack can be re-timed for another move (retime)."""
    _POSES[name] = (args, kw)
    return _snap(name, *args, **kw)


def retime(new, old, move, fn=None):
    """`old`'s poses timed for `move` (its own animation, so its strike lands on that move's hit tick).
    `fn` (e.g. mirror) reshapes the wind-up, strike and follow poses, not the stance."""
    args, kw = _POSES[old]
    args = list(args)
    if fn:
        args[1:4] = [fn(a) if a is not None else None for a in args[1:4]]
    args[4] = timing_of(move)
    return add(_snap(new, *args, **kw))

MOVES = "src/main/resources/data/noirm/combat/moves"


def timing_of(move, default=(3, 2, 6)):
    """(windup, active, recovery) of a move file, e.g. 'basic/jab'."""
    path = os.path.join(MOVES, move + ".json")
    if not os.path.exists(path):
        return default
    t = json.load(open(path)).get("timing", {})
    return (t.get("windup", default[0]), t.get("active", default[1]), t.get("recovery", default[2]))


ANIMS = []


def add(anim):
    ANIMS.append(anim)
    return anim


# ------------------------------------------------------------------ stances
# Orthodox footwork: left foot forward, right foot back and out, knees soft.
LEGS_L = dict(left_leg=(-26, 0, -9, 38), right_leg=(24, 0, 15, 32))
LEGS_R = dict(right_leg=(-26, 0, 9, 38), left_leg=(24, 0, -15, 32))
LOW = dict(pos=(0, -1.6, 0))  # stances sit lower in the knees

BASIC = P(torso=(12, 30, 0, 8), left_arm=(-66, 0, 0, 100), right_arm=(-48, -25, 5, 128), body=LOW, **LEGS_L)
BRAWLER = P(torso=(16, 12, 0, 14), left_arm=(-80, 12, -6, 118), right_arm=(-76, -22, 8, 128),
            left_leg=(-16, 0, -11, 42), right_leg=(16, 0, 13, 38), body=LOW)
STRONG = P(torso=(-2, -40, 0, 0), right_arm=(-80, 25, 0, 10), left_arm=(45, 0, 22, 75), body=LOW, **LEGS_R)
KUNAI = P(torso=(14, -24, 0, 10), right_arm=(-55, 25, 0, 70), left_arm=(-72, 15, -5, 95), body=LOW, **LEGS_R)
STAFF = P(torso=(8, 30, 0, 5), right_arm=(-15, 0, 5, 25), left_arm=(-55, 35, -5, 60), body=LOW, **LEGS_L)
SWORD = P(torso=(8, -20, 0, 4), right_arm=(-40, 15, 0, 10), left_arm=(-50, 30, 0, 90), body=LOW, **LEGS_R)


def stance(name, pose, period, breathe, extra=None):
    """A looping stance: the pose, breathing (or bouncing) by `breathe` halfway through."""
    a = Anim(name, period, loop=True)
    mid = pose.add(**breathe)
    if extra:
        mid = mid(**extra)
    a.key(0, pose, "catmullrom").key(period / 2, mid, "catmullrom").key(period, pose, "catmullrom")
    return add(a)


def stances(name, pose, period, breathe, kinds, lead="left"):
    for a in stance_set(name, pose, period, breathe, kinds, lead):
        add(a)


stances("basic", BASIC, 32, dict(torso=(2, 0, 0, 2), right_arm=(-3, 0, 0, 4), left_arm=(-3, 0, 0, -4)),
        ("aggressive", "defensive", "low", "air"))
stances("brawler", BRAWLER, 14,
        dict(torso=(3, 0, 0, 3), right_arm=(4, 0, 0, -5), left_arm=(4, 0, 0, -5), left_leg=(0, 0, 0, 10), right_leg=(0, 0, 0, 10),
             body=dict(pos=(0, -0.9, 0))), ("aggressive", "defensive", "low"))
stances("strong_fist", STRONG, 36, dict(torso=(-1, 0, 0, 1), right_arm=(-3, 0, 0, 4)), ("aggressive", "defensive", "air"), lead="right")
stances("kunai", KUNAI, 24, dict(torso=(2, 0, 0, 2), right_arm=(-4, 0, 0, 6), left_arm=(-3, 0, 0, 4)), ("aggressive", "defensive", "low"), lead="right")
stances("staff", STAFF, 30, dict(torso=(2, 0, 0, 2), right_arm=(-3, 0, 0, 3), left_arm=(-2, 0, 0, 3)), ("aggressive", "defensive", "low"))
stances("sword", SWORD, 30, dict(torso=(2, 0, 0, 2), right_arm=(-3, 0, 0, 2), left_arm=(-2, 0, 0, 4)), ("aggressive", "defensive"), lead="right")

# ------------------------------------------------------------------ Academy (basic)
t = timing_of("basic/jab")
add(strike("quick_jab", BASIC,
           BASIC(torso=(14, 30, 0, 8), left_arm=(-55, 0, 0, 115)).add(left_leg=(0, 0, 0, 10), right_leg=(0, 0, 0, 10)),
           BASIC(torso=(16, 4, 0, 4), left_arm=(-90, 6, 0, 4), left_leg=(-28, 0, -4, 24), right_leg=(22, 0, 10, 18),
                 body=dict(pos=(0, 0, -2))),
           BASIC(torso=(15, 6, 0, 4), left_arm=(-88, 6, 0, 10), left_leg=(-28, 0, -4, 24), right_leg=(22, 0, 10, 18),
                 body=dict(pos=(0, 0, -2))),
           t))

t = timing_of("basic/hook")
add(strike("turning_hook", BASIC,
           BASIC(torso=(12, 40, 0, 8), right_arm=(-55, -5, 25, 120), right_leg=(16, 0, 12, 30)),
           BASIC(torso=(14, -30, 0, 6), right_arm=(-90, -62, 0, 92), left_arm=(-55, 0, 0, 115),
                 right_leg=(12, 0, 16, 34), left_leg=(-22, 0, -4, 30), body=dict(pos=(0, 0, -1))),
           BASIC(torso=(14, -42, 0, 6), right_arm=(-86, -76, 0, 96), left_arm=(-55, 0, 0, 115),
                 right_leg=(12, 0, 16, 34), left_leg=(-22, 0, -4, 30), body=dict(pos=(0, 0, -1))),
           t))

t = timing_of("basic/spin_kick")
w, a_, r = t
spin = Anim("rotating_kick", sum(t), timing=t)
spin.key(0, BASIC)
spin.key(w * 0.5, BASIC(torso=(-6, 10, 10, 0), right_arm=(-60, -20, 30, 110), left_arm=(-60, 10, -30, 110),
                        right_leg=(-45, 0, 25, 85), left_leg=(-6, 0, -4, 36), body=dict(rot=(0, -35, 0), pos=(0, 0.5, 0))), "easeOutQuad")
spin.snapkey(w, BASIC(torso=(-14, 0, 32, 0), right_arm=(30, 0, 55, 30), left_arm=(-35, 0, -60, 40),
                      right_leg=(-12, 0, 92, 0), left_leg=(-4, 0, -12, 26), body=dict(rot=(0, -100, 0), pos=(0, 1.5, -1))), hold=1)
spin.key(w + a_ + 0.5, BASIC(torso=(-10, 0, 22, 0), right_arm=(30, 0, 45, 30), left_arm=(-35, 0, -50, 40),
                             right_leg=(-12, 0, 76, 20), left_leg=(-4, 0, -8, 24), body=dict(rot=(0, -160, 0), pos=(0, 1, -1))), "easeOutQuad")
spin.key(w + a_ + r * 0.55, BASIC(right_leg=(-10, 0, 20, 70), body=dict(rot=(0, -300, 0), pos=(0, 0.3, 0))), "easeInOutSine")
spin.key(sum(t), BASIC(body=dict(rot=(0, -360, 0), pos=(0, 0, 0))), "easeOutQuad")
add(spin)

t = timing_of("basic/flip_kick")
w, a_, r = t
flip = Anim("aerial_flip_kick", sum(t), timing=t)
crouch = BASIC(torso=(28, 0, 0, 14), right_arm=(40, 0, 15, 30), left_arm=(40, 0, -15, 30),
               right_leg=(-40, 0, 6, 90), left_leg=(-40, 0, -6, 90), body=dict(pos=(0, -3, 0)))
flip.key(0, BASIC)
flip.key(w * 0.6, crouch, "easeOutQuad")
flip.snapkey(w, P(torso=(-24, 0, 0, -5), right_arm=(-165, 0, 25, 0), left_arm=(-165, 0, -25, 0),
                  right_leg=(-160, 0, 0, 0), left_leg=(-30, 0, 0, 100), body=dict(rot=(-115, 0, 0), pos=(0, 12, 2))), hold=1)
flip.key(w + a_ + 1, P(torso=(10, 0, 0, 10), right_arm=(-90, 0, 30, 60), left_arm=(-90, 0, -30, 60),
                       right_leg=(-80, 0, 0, 120), left_leg=(-80, 0, 0, 120), body=dict(rot=(-250, 0, 0), pos=(0, 10, 3))), "linear")
flip.key(w + a_ + r * 0.6, crouch(body=dict(rot=(-360, 0, 0), pos=(0, -1.5, 2))), "easeOutQuad")
flip.key(sum(t), BASIC(body=dict(rot=(-360, 0, 0), pos=(0, 0, 0))), "easeInOutSine")
add(flip)

t = timing_of("basic/heavy_kick")
add(strike("counter_kick", BASIC,
           BASIC(torso=(-14, 18, 0, 0), right_leg=(-100, 0, 0, 125), left_leg=(-8, 0, -4, 34),
                 right_arm=(-60, -25, 15, 120), left_arm=(-75, 0, -10, 105), body=dict(pos=(0, 1, 1))),
           BASIC(torso=(-26, 10, 0, -4), right_leg=(-90, 0, 0, 0), left_leg=(-4, 0, -4, 22),
                 right_arm=(35, 0, 25, 40), left_arm=(-70, 0, -20, 60), body=dict(pos=(0, 1, -4))),
           BASIC(torso=(-24, 10, 0, -4), right_leg=(-86, 0, 0, 8), left_leg=(-4, 0, -4, 22),
                 right_arm=(35, 0, 25, 40), left_arm=(-70, 0, -20, 60), body=dict(pos=(0, 1, -4))),
           t, settle=BASIC(right_leg=(-70, 0, 0, 100), body=dict(pos=(0, 0.5, -2)))))

t = timing_of("basic/uppercut")
add(strike("rising_uppercut", BASIC,
           BASIC(torso=(28, 15, 0, 12), right_arm=(-5, -10, 10, 115), left_leg=(-26, 0, -4, 60), right_leg=(16, 0, 10, 55),
                 body=dict(pos=(0, -2.5, 0))),
           BASIC(torso=(-14, -20, 0, -4), right_arm=(-165, -18, 0, 55), left_leg=(-20, 0, -4, 12), right_leg=(10, 0, 8, 6),
                 body=dict(pos=(0, 2, -1))),
           BASIC(torso=(-16, -24, 0, -4), right_arm=(-172, -18, 0, 45), left_leg=(-20, 0, -4, 12), right_leg=(10, 0, 8, 6),
                 body=dict(pos=(0, 2.5, -1))),
           t, antic_at=0.6))

# ------------------------------------------------------------------ Brawler (Muay Thai)
t = timing_of("brawler/elbow")
add(strike("elbow_strike", BRAWLER,
           BRAWLER(torso=(16, 40, 0, 14), right_arm=(-90, 30, 0, 150)),
           BRAWLER(torso=(20, -38, 0, 14), right_arm=(-92, -68, 0, 150), right_leg=(16, 0, 14, 36), body=dict(pos=(0, 0, -2))),
           BRAWLER(torso=(20, -48, 0, 14), right_arm=(-90, -78, 0, 148), right_leg=(16, 0, 14, 36), body=dict(pos=(0, 0, -2))),
           t))

t = timing_of("brawler/back_elbow")
w, a_, r = t
be = Anim("back_elbow", sum(t), timing=t)
be.key(0, BRAWLER)
be.key(w * 0.6, BRAWLER(torso=(14, -20, 0, 12), right_arm=(-80, 20, 0, 150), body=dict(rot=(0, -60, 0))), "easeOutQuad")
be.snapkey(w, BRAWLER(torso=(20, 32, 0, 14), right_arm=(-90, 80, 0, 150), body=dict(rot=(0, -185, 0), pos=(0, -1, -1.5))), hold=hold_for(a_))
be.key(w + a_ + 0.5, BRAWLER(torso=(18, 30, 0, 14), right_arm=(-86, 80, 0, 150), body=dict(rot=(0, -215, 0), pos=(0, 0, -1))), "easeOutQuad")
be.key(sum(t), BRAWLER(body=dict(rot=(0, -360, 0))), "easeInOutSine")
add(be)

t = timing_of("brawler/rising_knee")
knee_pull = dict(right_arm=(-95, -20, 10, 70), left_arm=(-95, 20, -10, 70))
add(strike("knee_strike", BRAWLER,
           BRAWLER(torso=(4, 0, 0, 6), right_leg=(25, 0, 4, 60), body=dict(pos=(0, -1, 1)), **knee_pull),
           BRAWLER(torso=(-12, 0, 0, 4), right_leg=(-112, 0, 0, 128), left_leg=(-4, 0, -4, 6),
                   right_arm=(-60, -25, 10, 95), left_arm=(-60, 25, -10, 95), body=dict(pos=(0, 2, -2))),
           BRAWLER(torso=(-10, 0, 0, 4), right_leg=(-105, 0, 0, 125), left_leg=(-4, 0, -4, 6),
                   right_arm=(-62, -25, 10, 95), left_arm=(-62, 25, -10, 95), body=dict(pos=(0, 2, -2))),
           t))

t = timing_of("brawler/flying_knee")
add(strike("flying_knee", BRAWLER,
           BRAWLER(torso=(24, 0, 0, 16), right_arm=(30, 0, 15, 30), left_arm=(30, 0, -15, 30),
                   right_leg=(-30, 0, 4, 80), left_leg=(-30, 0, -4, 80), body=dict(pos=(0, -3, 0))),
           P(torso=(-8, 0, 0, 6), right_arm=(40, 0, 25, 20), left_arm=(-75, 0, -10, 85),
             right_leg=(-122, 0, 0, 135), left_leg=(38, 0, 0, 70), body=dict(pos=(0, 9, -7), rot=(-8, 0, 0))),
           P(torso=(-6, 0, 0, 6), right_arm=(40, 0, 25, 20), left_arm=(-75, 0, -10, 85),
             right_leg=(-115, 0, 0, 130), left_leg=(35, 0, 0, 70), body=dict(pos=(0, 7, -8), rot=(-6, 0, 0))),
           t, settle=BRAWLER(right_leg=(-40, 0, 4, 70), body=dict(pos=(0, 1, -4)))))

t = timing_of("brawler/headbutt")
add(strike("headbutt", BRAWLER,
           BRAWLER(torso=(-22, 0, 0, -8), head=(-25, 0, 0), right_arm=(-95, -15, 10, 45), left_arm=(-95, 15, -10, 45),
                   body=dict(pos=(0, 0, 1))),
           BRAWLER(torso=(38, 0, 0, 24), head=(35, 0, 0), right_arm=(-70, -25, 10, 85), left_arm=(-70, 25, -10, 85),
                   left_leg=(-26, 0, -6, 40), body=dict(pos=(0, -1, -3))),
           BRAWLER(torso=(34, 0, 0, 22), head=(30, 0, 0), right_arm=(-68, -25, 10, 85), left_arm=(-68, 25, -10, 85),
                   left_leg=(-26, 0, -6, 40), body=dict(pos=(0, -1, -3))),
           t, ease_in="easeInQuart"))

# ------------------------------------------------------------------ clinch
HOLD = BRAWLER(torso=(14, 0, 0, 10), right_arm=(-80, -12, 8, 85), left_arm=(-80, 12, -8, 85))
t = timing_of("clinch/grab")
w, a_, r = t
g = Anim("clinch_grab", sum(t), timing=t)
g.key(0, BRAWLER)
g.snapkey(w, BRAWLER(torso=(22, 0, 0, 8), right_arm=(-104, -28, 0, 0), left_arm=(-104, 28, 0, 0),
                     left_leg=(-30, 0, -10, 40), body=dict(pos=(0, -1, -2.5))), hold=1)
g.key(w + a_, HOLD(body=dict(pos=(0, 0, -1))), "easeOutQuad")
g.key(sum(t), HOLD, "easeInOutSine")
add(g)

t = timing_of("clinch/throw")
w, a_, r = t
th = Anim("throw", sum(t), timing=t)
th.key(0, HOLD)
th.key(w * 0.6, HOLD(torso=(10, 35, 0, 12), right_arm=(-95, 10, 20, 70), left_arm=(-95, 30, -10, 70),
                     right_leg=(-20, 0, 6, 50), left_leg=(-10, 0, -6, 50), body=dict(pos=(0, -2, 0))), "easeOutQuad")
th.snapkey(w, HOLD(torso=(34, -40, 0, 18), right_arm=(-165, -20, 20, 20), left_arm=(-145, 0, -20, 20),
                   right_leg=(-14, 0, 14, 26), left_leg=(12, 0, -10, 26), body=dict(rot=(0, -100, 0), pos=(0, -1.5, 0))), hold=hold_for(a_))
th.key(w + a_ + 1, HOLD(torso=(40, -20, 0, 24), right_arm=(-40, -10, 20, 20), left_arm=(-40, 10, -20, 20),
                        body=dict(rot=(0, -135, 0), pos=(0, -1, 0))), "easeOutQuad")
th.key(sum(t), BRAWLER(body=dict(rot=(0, -360, 0))), "easeInOutSine")
add(th)

# ------------------------------------------------------------------ Strong Fist (Gōken)
t = timing_of("strong_fist/jab")
add(strike("strong_fist_jab", STRONG,
           STRONG(torso=(0, -20, 0, 2), right_arm=(-70, 25, 0, 95)),
           STRONG(torso=(8, -48, 0, 2), right_arm=(-92, 40, 0, 0), right_leg=(-26, 0, 4, 28), body=dict(pos=(0, 0, -3))),
           STRONG(torso=(8, -46, 0, 2), right_arm=(-90, 40, 0, 4), right_leg=(-26, 0, 4, 28), body=dict(pos=(0, 0, -3))),
           t, ease_in="easeInQuart"))
t = timing_of("strong_fist/straight")
add(strike("strong_fist_straight", STRONG,
           STRONG(torso=(-4, -5, 0, 0), right_arm=(-60, 20, 15, 110), right_leg=(-10, 0, 4, 40), body=dict(pos=(0, -1, 1))),
           STRONG(torso=(14, -55, 0, 4), right_arm=(-93, 50, 0, 0), right_leg=(-38, 0, 4, 34), left_leg=(28, 0, -8, 8),
                  body=dict(pos=(0, -0.5, -5))),
           STRONG(torso=(12, -52, 0, 4), right_arm=(-90, 48, 0, 4), right_leg=(-38, 0, 4, 34), left_leg=(28, 0, -8, 8),
                  body=dict(pos=(0, -0.5, -5))),
           t))
t = timing_of("strong_fist/dynamic_entry")
add(strike("dynamic_entry", STRONG,
           STRONG(torso=(26, -10, 0, 14), right_arm=(40, 0, 15, 20), left_arm=(40, 0, -15, 20),
                  right_leg=(-35, 0, 4, 90), left_leg=(-35, 0, -4, 90), body=dict(pos=(0, -3.5, 1))),
           P(torso=(-14, 0, 0, -2), right_arm=(55, 0, 35, 20), left_arm=(-45, 0, -25, 50),
             right_leg=(-92, 0, 0, 0), left_leg=(30, 0, 0, 110), body=dict(rot=(-12, 0, 0), pos=(0, 9, -13))),
           P(torso=(-12, 0, 0, -2), right_arm=(55, 0, 35, 20), left_arm=(-45, 0, -25, 50),
             right_leg=(-88, 0, 0, 6), left_leg=(30, 0, 0, 105), body=dict(rot=(-10, 0, 0), pos=(0, 6, -12))),
           t, settle=STRONG(body=dict(pos=(0, -1, -6)), right_leg=(-30, 0, 4, 60))))
t = timing_of("strong_fist/leaf_rising_wind")
add(strike("leaf_rising_wind", STRONG,
           STRONG(torso=(30, -10, 0, 16), right_arm=(-20, 20, 25, 40), left_arm=(-20, 0, -25, 40),
                  right_leg=(-30, 0, 4, 85), left_leg=(-25, 0, -4, 80), body=dict(pos=(0, -4, 0))),
           STRONG(torso=(-28, 0, 0, -6), right_arm=(30, 0, 50, 10), left_arm=(30, 0, -50, 10),
                  right_leg=(-172, 0, 0, 0), left_leg=(-4, 0, -4, 10), body=dict(pos=(0, 3, -1), rot=(-10, 0, 0))),
           STRONG(torso=(-24, 0, 0, -6), right_arm=(30, 0, 50, 10), left_arm=(30, 0, -50, 10),
                  right_leg=(-165, 0, 0, 6), left_leg=(-4, 0, -4, 10), body=dict(pos=(0, 3, -1), rot=(-8, 0, 0))),
           t, settle=STRONG(right_leg=(-60, 0, 4, 70))))
t = timing_of("strong_fist/leaf_whirlwind")
w, a_, r = t
lw = Anim("leaf_whirlwind", sum(t), timing=t)
lw.key(0, STRONG)
lw.key(w * 0.6, STRONG(torso=(20, 10, 0, 12), right_arm=(-40, 0, 40, 30), left_arm=(-40, 0, -40, 30),
                       right_leg=(-25, 0, 4, 70), left_leg=(-25, 0, -4, 70), body=dict(pos=(0, -3, 0), rot=(0, 30, 0))), "easeOutQuad")
lw.snapkey(w, P(torso=(-8, 0, -22, 0), right_arm=(0, 0, 80, 0), left_arm=(0, 0, -80, 0),
                right_leg=(-15, 0, 92, 0), left_leg=(10, 0, -14, 46), body=dict(pos=(0, 7, -1), rot=(0, -150, 0))), hold=1)
lw.key(w + a_ + 0.5, P(torso=(-6, 0, -18, 0), right_arm=(0, 0, 75, 10), left_arm=(0, 0, -75, 10),
                       right_leg=(-15, 0, 85, 0), left_leg=(10, 0, -10, 40), body=dict(pos=(0, 6, -1), rot=(0, -300, 0))), "linear")
lw.key(w + a_ + r * 0.5, STRONG(right_leg=(-20, 0, 20, 60), body=dict(pos=(0, 0, 0), rot=(0, -360, 0))), "easeOutQuad")
lw.key(sum(t), STRONG(body=dict(rot=(0, -360, 0))), "easeInOutSine")
add(lw)

# ------------------------------------------------------------------ more moves per style (round 6)
# Academy: a turning backfist (dash), a low sweep (back) and a push kick (back heavy).
t = timing_of("basic/backfist")
add(strike("spinning_backfist", BASIC,
           BASIC(torso=(12, -40, 0, 8), right_arm=(-70, -70, 0, 125), right_leg=(16, 0, 12, 30)),
           BASIC(torso=(12, 30, 0, 6), right_arm=(-92, 55, 0, 12), left_arm=(-55, 0, 0, 115), left_leg=(-26, 0, -4, 28),
                 body=dict(pos=(0, 0, -1.5))),
           BASIC(torso=(12, 38, 0, 6), right_arm=(-88, 62, 0, 18), left_arm=(-55, 0, 0, 115), left_leg=(-26, 0, -4, 28),
                 body=dict(pos=(0, 0, -1.5))),
           t))
t = timing_of("basic/low_sweep")
add(strike("low_sweep", BASIC,
           BASIC(torso=(28, 20, 0, 14), right_arm=(-20, 0, 25, 60), left_arm=(-40, 0, -20, 80), left_leg=(-55, 0, -8, 105),
                 right_leg=(5, 0, 40, 10), body=dict(pos=(0, -4.5, 0))),
           BASIC(torso=(30, -20, 0, 14), right_arm=(10, 0, 30, 40), left_arm=(-40, 0, -25, 80), left_leg=(-55, 0, -8, 105),
                 right_leg=(-55, 0, -15, 5), body=dict(pos=(0, -4.5, -1))),
           BASIC(torso=(30, -30, 0, 14), right_arm=(10, 0, 30, 40), left_arm=(-40, 0, -25, 80), left_leg=(-55, 0, -8, 105),
                 right_leg=(-60, 0, -30, 5), body=dict(pos=(0, -4.5, -1))),
           t, weight=False))
t = timing_of("basic/push_kick")
add(strike("push_kick", BASIC,
           BASIC(torso=(-4, 5, 0, 2), right_leg=(-85, 0, 4, 105), left_leg=(-6, 0, -4, 20)),
           BASIC(torso=(-16, 0, 0, -4), right_arm=(-70, -20, 5, 120), right_leg=(-88, 0, 4, 0), left_leg=(-4, 0, -4, 18),
                 body=dict(pos=(0, 0.5, -1))),
           BASIC(torso=(-14, 0, 0, -4), right_arm=(-70, -20, 5, 120), right_leg=(-80, 0, 4, 10), left_leg=(-4, 0, -4, 18),
                 body=dict(pos=(0, 0.5, -1))),
           t, weight=False))

# Brawler: a body hook (back) and a two-handed hammer fist (heavy finisher).
t = timing_of("brawler/body_hook")
add(strike("body_hook", BRAWLER,
           BRAWLER(torso=(22, 30, 0, 16), left_arm=(-40, 10, -20, 112)),
           BRAWLER(torso=(26, -28, 0, 18), left_arm=(-58, 42, 0, 96), left_leg=(-18, 0, -6, 40), body=dict(pos=(0, -0.5, -1))),
           BRAWLER(torso=(26, -34, 0, 18), left_arm=(-56, 48, 0, 98), left_leg=(-18, 0, -6, 40), body=dict(pos=(0, -0.5, -1))),
           t))
t = timing_of("brawler/hammer_fist")
add(strike("hammer_fist", BRAWLER,
           BRAWLER(torso=(-12, 0, 0, -6), right_arm=(-172, -12, 0, 45), left_arm=(-172, 12, 0, 45), body=dict(pos=(0, 0.5, 0))),
           BRAWLER(torso=(34, 0, 0, 18), right_arm=(-62, -14, 0, 18), left_arm=(-62, 14, 0, 18), left_leg=(-24, 0, -6, 44),
                   body=dict(pos=(0, -1, -2))),
           BRAWLER(torso=(36, 0, 0, 20), right_arm=(-52, -14, 0, 22), left_arm=(-52, 14, 0, 22), left_leg=(-24, 0, -6, 44),
                   body=dict(pos=(0, -1, -2))),
           t))

# Strong Fist: a spinning back kick (back), the Leaf Great Flash heel drop (finisher) and the
# Leaf Gale, a low spinning sweep (back heavy).
t = timing_of("strong_fist/back_kick")
add(strike("strong_back_kick", STRONG,
           STRONG(torso=(20, 0, 0, 8), right_leg=(20, 0, 4, 80), body=dict(rot=(0, 90, 0))),
           STRONG(torso=(42, 0, 0, 10), right_arm=(-30, 0, 30, 40), right_leg=(80, 0, 4, 0), left_leg=(-8, 0, -4, 24),
                  body=dict(rot=(0, 180, 0), pos=(0, 0, -1))),
           STRONG(torso=(40, 0, 0, 10), right_arm=(-30, 0, 30, 40), right_leg=(72, 0, 4, 10), left_leg=(-8, 0, -4, 24),
                  body=dict(rot=(0, 190, 0), pos=(0, 0, -1))),
           t, settle=STRONG(body=dict(rot=(0, 270, 0))), end=STRONG(body=dict(rot=(0, 360, 0)))))
t = timing_of("strong_fist/leaf_great_flash")
add(strike("leaf_great_flash", STRONG,
           STRONG(torso=(-18, -10, 0, -4), right_arm=(-40, 25, 40, 15), left_arm=(-40, 0, -40, 15), right_leg=(-160, 0, 4, 0),
                  left_leg=(-4, 0, -4, 16), body=dict(pos=(0, 1, 0))),
           STRONG(torso=(28, -10, 0, 12), right_arm=(-20, 25, 40, 15), left_arm=(-20, 0, -40, 15), right_leg=(-48, 0, 4, 0),
                  left_leg=(-4, 0, -4, 40), body=dict(pos=(0, -2, -2))),
           STRONG(torso=(30, -10, 0, 12), right_arm=(-20, 25, 40, 15), left_arm=(-20, 0, -40, 15), right_leg=(-40, 0, 4, 10),
                  left_leg=(-4, 0, -4, 40), body=dict(pos=(0, -2, -2))),
           t, weight=False))
t = timing_of("strong_fist/leaf_gale")
low = dict(torso=(30, 0, 0, 14), left_leg=(-60, 0, -8, 110), right_arm=(10, 0, 40, 30), left_arm=(-30, 0, -30, 60))
add(strike("leaf_gale", STRONG,
           STRONG(right_leg=(10, 0, 50, 10), body=dict(pos=(0, -5, 0), rot=(0, -60, 0)), **low),
           STRONG(right_leg=(-10, 0, 80, 0), body=dict(pos=(0, -5, 0), rot=(0, -190, 0)), **low),
           STRONG(right_leg=(-10, 0, 75, 5), body=dict(pos=(0, -5, 0), rot=(0, -290, 0)), **low),
           t, weight=False, settle=STRONG(body=dict(pos=(0, -2, 0), rot=(0, -340, 0))), end=STRONG(body=dict(rot=(0, -360, 0)))))


# ------------------------------------------------------------------ the rebuild's new moves (2026-11)
# Academy: the long string's body shot and axe kick, the flying kick (dash heavy), the dodge
# counter, and the low and air variants of the jab.
t = timing_of("basic/body_shot")
add(strike("body_shot", BASIC,
           BASIC(torso=(20, 45, 0, 12), left_arm=(-40, 10, -20, 112), body=dict(pos=(0, -2.5, 0))),
           BASIC(torso=(28, -32, 0, 16), left_arm=(-62, 42, 0, 8), left_leg=(-32, 0, -10, 48), right_leg=(26, 0, 16, 36),
                 body=dict(pos=(0, -3, -1.5))),
           BASIC(torso=(28, -38, 0, 16), left_arm=(-60, 46, 0, 12), left_leg=(-32, 0, -10, 48), right_leg=(26, 0, 16, 36),
                 body=dict(pos=(0, -3, -1.5))),
           t))
t = timing_of("basic/axe_kick")
add(strike("axe_kick", BASIC,
           BASIC(torso=(-20, 10, 0, -6), right_leg=(-168, 0, 6, 0), left_leg=(-4, 0, -4, 22), right_arm=(-20, 0, 40, 30),
                 left_arm=(-40, 0, -40, 40), body=dict(pos=(0, 1, 0.5))),
           BASIC(torso=(34, 0, 0, 16), right_leg=(-42, 0, 4, 0), left_leg=(-6, 0, -6, 46), right_arm=(10, 0, 30, 30),
                 left_arm=(-50, 0, -30, 60), body=dict(pos=(0, -2.5, -2.5))),
           BASIC(torso=(32, 0, 0, 16), right_leg=(-36, 0, 4, 6), left_leg=(-6, 0, -6, 46), right_arm=(10, 0, 30, 30),
                 left_arm=(-50, 0, -30, 60), body=dict(pos=(0, -2.5, -2.5))),
           t, weight=False, antic_at=0.6))
t = timing_of("basic/flying_kick")
add(strike("flying_kick_basic", BASIC,
           BASIC(torso=(26, -10, 0, 14), right_arm=(40, 0, 15, 20), left_arm=(40, 0, -15, 20),
                 right_leg=(-35, 0, 4, 90), left_leg=(-35, 0, -4, 90), body=dict(pos=(0, -3.5, 1))),
           P(torso=(-16, 0, 0, -2), right_arm=(55, 0, 35, 20), left_arm=(-50, 0, -25, 40),
             right_leg=(-95, 0, 0, 0), left_leg=(30, 0, 0, 115), body=dict(rot=(-14, 0, 0), pos=(0, 8, -12))),
           P(torso=(-12, 0, 0, -2), right_arm=(55, 0, 35, 20), left_arm=(-45, 0, -25, 50),
             right_leg=(-88, 0, 0, 6), left_leg=(30, 0, 0, 105), body=dict(rot=(-10, 0, 0), pos=(0, 5, -11))),
           t, settle=BASIC(body=dict(pos=(0, -1, -6)), right_leg=(-30, 0, 4, 60))))
t = timing_of("basic/counter_strike")
add(strike("counter_strike", BASIC,
           BASIC(torso=(14, -55, 0, 10), right_arm=(-70, -70, 0, 125), body=dict(pos=(0, -1.5, 0))),
           BASIC(torso=(18, 45, 0, 6), right_arm=(-94, 62, 0, 0), left_arm=(-40, 0, -20, 110), left_leg=(-34, 0, -10, 40),
                 right_leg=(28, 0, 16, 30), body=dict(pos=(0, -2, -2))),
           BASIC(torso=(18, 52, 0, 6), right_arm=(-90, 70, 0, 6), left_arm=(-40, 0, -20, 110), left_leg=(-34, 0, -10, 40),
                 right_leg=(28, 0, 16, 30), body=dict(pos=(0, -2, -2))),
           t))
t = timing_of("basic/low_kick")
add(strike("low_kick", BASIC,
           BASIC(torso=(10, 15, 0, 6), right_leg=(22, 0, 12, 70), body=dict(pos=(0, -2.5, 0))),
           BASIC(torso=(-4, -32, 0, 0), right_leg=(-42, 0, -22, 0), left_leg=(-8, 0, -8, 46), right_arm=(-30, -10, 20, 90),
                 body=dict(pos=(0, -2.5, -0.5))),
           BASIC(torso=(-4, -36, 0, 0), right_leg=(-38, 0, -26, 6), left_leg=(-8, 0, -8, 46), right_arm=(-30, -10, 20, 90),
                 body=dict(pos=(0, -2.5, -0.5))),
           t, weight=False))
t = timing_of("basic/air_kick")
AIRBORNE = P(torso=(10, 0, 0, 8), right_arm=(-30, 0, 30, 40), left_arm=(-30, 0, -30, 40), right_leg=(-40, 0, 0, 80), left_leg=(-20, 0, 0, 60))
add(strike("air_kick", AIRBORNE,
           AIRBORNE(torso=(24, 0, 0, 16), right_leg=(-70, 0, 0, 130), left_leg=(-50, 0, 0, 115), right_arm=(-150, 0, 30, 30),
                    left_arm=(-150, 0, -30, 30)),
           AIRBORNE(torso=(-14, 0, 0, -2), right_leg=(-72, 0, 0, 0), left_leg=(25, 0, 0, 95), right_arm=(40, 0, 45, 20),
                    left_arm=(-70, 0, -30, 40), body=dict(rot=(-12, 0, 0), pos=(0, 0, -3))),
           AIRBORNE(torso=(-12, 0, 0, -2), right_leg=(-68, 0, 0, 6), left_leg=(25, 0, 0, 95), right_arm=(40, 0, 45, 20),
                    left_arm=(-70, 0, -30, 40), body=dict(rot=(-10, 0, 0), pos=(0, 0, -3))),
           t, weight=False))

# Brawler: the rising elbow ender and the counter knee.
t = timing_of("brawler/uppercut_elbow")
add(strike("uppercut_elbow", BRAWLER,
           BRAWLER(torso=(30, 25, 0, 16), right_arm=(-30, -10, 10, 150), body=dict(pos=(0, -3, 0))),
           BRAWLER(torso=(-18, -30, 0, -4), right_arm=(-168, -22, 0, 150), left_arm=(-60, 25, -10, 110), left_leg=(-22, 0, -10, 14),
                   right_leg=(14, 0, 12, 10), body=dict(pos=(0, 2, -1.5))),
           BRAWLER(torso=(-20, -34, 0, -4), right_arm=(-172, -22, 0, 150), left_arm=(-60, 25, -10, 110), left_leg=(-22, 0, -10, 14),
                   right_leg=(14, 0, 12, 10), body=dict(pos=(0, 2.5, -1.5))),
           t, antic_at=0.6))
t = timing_of("brawler/counter_knee")
add(strike("counter_knee", BRAWLER,
           BRAWLER(torso=(6, 0, 0, 6), right_leg=(28, 0, 4, 70), right_arm=(-100, -20, 10, 60), left_arm=(-100, 20, -10, 60),
                   body=dict(pos=(0, -1.5, 1))),
           BRAWLER(torso=(-14, 0, 0, 4), right_leg=(-118, 0, 0, 135), left_leg=(-4, 0, -6, 8), right_arm=(-110, -25, 10, 40),
                   left_arm=(-110, 25, -10, 40), body=dict(pos=(0, 2, -3))),
           BRAWLER(torso=(-12, 0, 0, 4), right_leg=(-110, 0, 0, 130), left_leg=(-4, 0, -6, 8), right_arm=(-108, -25, 10, 40),
                   left_arm=(-108, 25, -10, 40), body=dict(pos=(0, 2, -3))),
           t))

# Strong Fist: the rapid kick in the string and the counter heel.
t = timing_of("strong_fist/rapid_kick")
add(strike("rapid_kick", STRONG,
           STRONG(torso=(4, -20, 0, 2), right_leg=(-20, 0, 4, 100), left_leg=(-4, 0, -6, 34)),
           STRONG(torso=(-22, -12, 0, -4), right_leg=(-98, 0, 4, 0), left_leg=(-4, 0, -6, 30), right_arm=(30, 25, 30, 20),
                  left_arm=(20, 0, -35, 60), body=dict(pos=(0, 0.5, -1.5))),
           STRONG(torso=(-20, -12, 0, -4), right_leg=(-92, 0, 4, 8), left_leg=(-4, 0, -6, 30), right_arm=(30, 25, 30, 20),
                  left_arm=(20, 0, -35, 60), body=dict(pos=(0, 0.5, -1.5))),
           t, weight=False))
t = timing_of("strong_fist/counter_heel")
add(strike("counter_heel", STRONG,
           STRONG(torso=(10, 55, 0, 6), right_leg=(12, 0, 30, 90), body=dict(pos=(0, -1.5, 0))),
           STRONG(torso=(-16, -45, 0, -2), right_leg=(-94, 0, -12, 0), left_leg=(-4, 0, -6, 30), right_arm=(40, 0, 40, 20),
                  left_arm=(-40, 0, -40, 40), body=dict(pos=(0, 0, -2))),
           STRONG(torso=(-14, -50, 0, -2), right_leg=(-88, 0, -14, 8), left_leg=(-4, 0, -6, 30), right_arm=(40, 0, 40, 20),
                  left_arm=(-40, 0, -40, 40), body=dict(pos=(0, 0, -2))),
           t, weight=False))

# The clinch's knee and headbutt: the Brawler's, timed for the clinch moves.
retime("clinch_knee", "knee_strike", "clinch/knee")
retime("clinch_headbutt", "headbutt", "clinch/headbutt")

# ------------------------------------------------------------------ hit reactions (combo enders)
# Played on whoever an ender hits (CombatEffects.ender), on top of the stagger pose and the flinch.
LIMP = P(torso=(10, 0, 0, 8), head=(10, 0, 0), right_arm=(-10, 0, 20, 30), left_arm=(-10, 0, -20, 30),
         right_leg=(-6, 0, 6, 20), left_leg=(-6, 0, -6, 20))
launch = Anim("hit_launch", 18)
launch.key(0, LIMP)
launch.snapkey(1, P(torso=(-38, 0, 0, -12), head=(-30, 0, 0), right_arm=(-155, 0, 35, 10), left_arm=(-150, 0, -35, 10),
                    right_leg=(18, 0, 6, 40), left_leg=(8, 0, -6, 30), body=dict(rot=(-25, 0, 0))), hold=3)
launch.key(11, P(torso=(-20, 0, 0, -4), head=(-15, 0, 0), right_arm=(-120, 0, 50, 20), left_arm=(-110, 0, -50, 20),
                 right_leg=(-30, 0, 6, 70), left_leg=(-10, 0, -6, 50), body=dict(rot=(-50, 0, 0))), "easeOutQuad")
launch.key(18, LIMP, "easeInOutSine")
add(launch)
crumple = Anim("hit_crumple", 32)
crumple.key(0, LIMP)
crumple.snapkey(1, P(torso=(52, 0, 0, 30), head=(32, 0, 0), right_arm=(20, 0, 15, 40), left_arm=(25, 0, -15, 40),
                     right_leg=(-20, 0, 6, 50), left_leg=(-10, 0, -6, 40), body=dict(pos=(0, -2, 0))), hold=2)
crumple.key(8, P(torso=(40, 0, 0, 30), head=(20, 0, 0), right_arm=(-30, 0, 30, 30), left_arm=(-30, 0, -30, 30),
                 right_leg=(-90, 0, 10, 150), left_leg=(-80, 0, -10, 150), body=dict(pos=(0, -9, 0), rot=(10, 0, 0))), "easeInQuad")
crumple.key(13, P(torso=(10, 0, 0, 5), head=(0, 0, 0), right_arm=(-160, 0, 20, 20), left_arm=(-150, 0, -20, 20),
                  right_leg=(-10, 0, 6, 20), left_leg=(-10, 0, -6, 30), body=dict(pos=(0, -16, 4), rot=(78, 0, 0))), "easeInQuad", hold=12)
crumple.key(32, LIMP, "easeInOutSine")
add(crumple)
fly = Anim("hit_fly", 18)
fly.key(0, LIMP)
fly.snapkey(1, P(torso=(-30, 0, 0, -8), head=(-35, 0, 0), right_arm=(-70, 0, 25, 20), left_arm=(-70, 0, -25, 20),
                 right_leg=(-55, 0, 6, 15), left_leg=(-45, 0, -6, 25), body=dict(rot=(-35, 0, 0), pos=(0, 2, 0))), hold=6)
fly.key(13, P(torso=(-10, 0, 0, 4), head=(-10, 0, 0), right_arm=(-40, 0, 30, 30), left_arm=(-40, 0, -30, 30),
              right_leg=(-40, 0, 6, 60), left_leg=(-30, 0, -6, 50), body=dict(rot=(-15, 0, 0))), "easeOutQuad")
fly.key(18, LIMP, "easeInOutSine")
add(fly)

# ------------------------------------------------------------------ dodge rolls
# A tight ball rolling about a point ~0.4 blocks up (the body pivot is 0.7 up, hence the small drop).
TUCK = P(torso=(55, 0, 0, 60), head=(45, 0, 0), right_arm=(-70, 0, 20, 130), left_arm=(-70, 0, -20, 130),
         right_leg=(-125, 0, 0, 150), left_leg=(-125, 0, 0, 150))
roll = Anim("forward_roll", 12)
roll.key(0, P(torso=(20, 0, 0, 10), right_leg=(-30, 0, 0, 60), left_leg=(-30, 0, 0, 60), body=dict(pos=(0, -2, 0))))
roll.key(3, TUCK(body=dict(rot=(100, 0, 0), pos=(0, -4.5, -3))), "snap")  # the rebuild: tucked at once
roll.key(7, TUCK(body=dict(rot=(260, 0, 0), pos=(0, -4.5, -8))), "linear")
roll.key(10, P(torso=(25, 0, 0, 15), right_leg=(-60, 0, 0, 110), left_leg=(-40, 0, 0, 90),
               body=dict(rot=(345, 0, 0), pos=(0, -3, -10))), "easeOutQuad")
roll.key(12, P(body=dict(rot=(360, 0, 0), pos=(0, 0, -10))), "easeInOutSine")
add(roll)
back = Anim("backward_roll", 12)
back.key(0, P(torso=(10, 0, 0, 10), right_leg=(-40, 0, 0, 80), left_leg=(-40, 0, 0, 80), body=dict(pos=(0, -3, 0))))
back.key(3, TUCK(body=dict(rot=(-100, 0, 0), pos=(0, -4.5, 3))), "snap")
back.key(7, TUCK(body=dict(rot=(-260, 0, 0), pos=(0, -4.5, 8))), "linear")
back.key(10, P(torso=(25, 0, 0, 15), right_leg=(-60, 0, 0, 110), left_leg=(-40, 0, 0, 90),
               body=dict(rot=(-345, 0, 0), pos=(0, -3, 10))), "easeOutQuad")
back.key(12, P(body=dict(rot=(-360, 0, 0), pos=(0, 0, 10))), "easeInOutSine")
add(back)
# Side steps (the rebuild): a sideways dodge snaps low and wide to the side, leaning away, hands up;
# the dodge counter then comes in from that side.
for side, sign in (("left", 1), ("right", -1)):
    out = P(torso=(18, 0, 22 * sign, 10), head=(0, 0, -12 * sign), right_arm=(-100, -20, 8, 120), left_arm=(-104, 20, -8, 125),
            right_leg=(-10, 0, 30 if sign < 0 else 6, 60), left_leg=(-10, 0, -30 if sign > 0 else -6, 60),
            body=dict(pos=(1.5 * sign, -4, 0), rot=(0, 0, 10 * sign)))  # the entity itself slides sideways
    step = Anim("dodge_side_" + side, 10)
    step.key(0, P(torso=(8, 0, 0, 4), right_arm=(-60, 0, 5, 90), left_arm=(-60, 0, -5, 90), right_leg=(0, 0, 4, 20),
                  left_leg=(0, 0, -4, 20)))
    step.key(2, out, "snap", hold=4)
    step.key(10, P(torso=(8, 0, 0, 4), right_arm=(-60, 0, 5, 90), left_arm=(-60, 0, -5, 90), right_leg=(0, 0, 4, 20),
                   left_leg=(0, 0, -4, 20)), "easeOutQuad")
    add(step)

# ------------------------------------------------------------------ weapons
t = timing_of("kunai/slash", (3, 2, 6))
add(strike("kunai_slash", KUNAI,
           KUNAI(torso=(10, 20, 0, 8), right_arm=(-70, 55, 0, 45)),
           KUNAI(torso=(16, -40, 0, 8), right_arm=(-85, -55, 0, 25), body=dict(pos=(0, 0, -2))),
           KUNAI(torso=(16, -48, 0, 8), right_arm=(-80, -68, 0, 30), body=dict(pos=(0, 0, -2))),
           t))
t = timing_of("kunai/backhand", (3, 2, 6))
add(strike("kunai_backhand", KUNAI,
           KUNAI(torso=(14, -45, 0, 8), right_arm=(-80, -65, 0, 60)),
           KUNAI(torso=(14, 25, 0, 6), right_arm=(-88, 55, 0, 15), left_arm=(-50, 0, -20, 100), body=dict(pos=(0, 0, -2))),
           KUNAI(torso=(14, 32, 0, 6), right_arm=(-84, 66, 0, 20), left_arm=(-50, 0, -20, 100), body=dict(pos=(0, 0, -2))),
           t))
t = timing_of("kunai/stab", (6, 3, 10))
add(strike("kunai_stab", KUNAI,
           KUNAI(torso=(4, 0, 0, 4), right_arm=(-35, 15, 15, 125), body=dict(pos=(0, -1, 1))),
           KUNAI(torso=(18, -40, 0, 6), right_arm=(-94, 30, 0, 0), right_leg=(-40, 0, 4, 38), left_leg=(30, 0, -8, 10),
                 body=dict(pos=(0, -1.5, -6))),
           KUNAI(torso=(18, -38, 0, 6), right_arm=(-92, 30, 0, 4), right_leg=(-40, 0, 4, 38), left_leg=(30, 0, -8, 10),
                 body=dict(pos=(0, -1.5, -6))),
           t))

t = timing_of("staff/sweep", (5, 3, 8))
add(strike("staff_sweep", STAFF,
           STAFF(torso=(8, 55, 0, 6), right_arm=(-50, 60, 10, 20), left_arm=(-60, 60, -5, 50)),
           STAFF(torso=(14, -45, 0, 6), right_arm=(-75, -50, 0, 10), left_arm=(-80, -30, 0, 30), body=dict(pos=(0, -1, -2))),
           STAFF(torso=(14, -60, 0, 6), right_arm=(-70, -65, 0, 10), left_arm=(-75, -45, 0, 30), body=dict(pos=(0, -1, -2))),
           t))
t = timing_of("staff/thrust", (4, 2, 7))
add(strike("staff_thrust", STAFF,
           STAFF(torso=(4, 35, 0, 4), right_arm=(-20, 20, 10, 80), left_arm=(-50, 40, 0, 80), body=dict(pos=(0, 0, 1))),
           STAFF(torso=(16, 5, 0, 4), right_arm=(-80, 10, 0, 5), left_arm=(-85, 25, 0, 10), left_leg=(-36, 0, -4, 34),
                 body=dict(pos=(0, -1, -5))),
           STAFF(torso=(16, 5, 0, 4), right_arm=(-78, 10, 0, 8), left_arm=(-83, 25, 0, 12), left_leg=(-36, 0, -4, 34),
                 body=dict(pos=(0, -1, -5))),
           t))
t = timing_of("staff/overhead", (7, 3, 11))
add(strike("staff_overhead", STAFF,
           STAFF(torso=(-16, 10, 0, -6), right_arm=(-175, 0, 10, 20), left_arm=(-170, 15, -10, 30), body=dict(pos=(0, 1, 1))),
           STAFF(torso=(30, 0, 0, 16), right_arm=(-70, 0, 0, 5), left_arm=(-75, 15, 0, 10), left_leg=(-34, 0, -4, 46),
                 right_leg=(26, 0, 10, 30), body=dict(pos=(0, -2.5, -3))),
           STAFF(torso=(32, 0, 0, 16), right_arm=(-62, 0, 0, 5), left_arm=(-68, 15, 0, 10), left_leg=(-34, 0, -4, 46),
                 right_leg=(26, 0, 10, 30), body=dict(pos=(0, -2.5, -3))),
           t, antic_at=0.6))
t = timing_of("staff/spin", (6, 4, 10))
w, a_, r = t
sp = Anim("staff_spin", sum(t), timing=t)
sp.key(0, STAFF)
sp.key(w * 0.6, STAFF(torso=(8, 40, 0, 6), right_arm=(-80, 50, 0, 10), left_arm=(-80, 60, 0, 20), body=dict(rot=(0, 30, 0))), "easeOutQuad")
sp.snapkey(w, STAFF(torso=(10, 0, 0, 4), right_arm=(-88, 0, 34, 0), left_arm=(-88, 0, -34, 0), body=dict(rot=(0, -150, 0), pos=(0, 0, 0))), hold=1)
sp.key(w + a_, STAFF(torso=(8, 0, 0, 4), right_arm=(-85, 0, 30, 0), left_arm=(-85, 0, -30, 0), body=dict(rot=(0, -330, 0), pos=(0, 1, 0))), "linear")
sp.key(sum(t), STAFF(body=dict(rot=(0, -360, 0))), "easeOutQuad")
add(sp)

t = timing_of("sword/slash", (4, 2, 7))
add(strike("sword_slash", SWORD,
           SWORD(torso=(-4, 20, 0, -2), right_arm=(-165, 35, 25, 20), left_arm=(-60, 30, 0, 100)),
           SWORD(torso=(20, -35, 0, 10), right_arm=(-55, -45, 0, 5), right_leg=(-32, 0, 4, 34), body=dict(pos=(0, -1, -3))),
           SWORD(torso=(22, -45, 0, 10), right_arm=(-35, -60, 0, 8), right_leg=(-32, 0, 4, 34), body=dict(pos=(0, -1, -3))),
           t))
t = timing_of("sword/cross", (4, 2, 7))
add(strike("sword_cross", SWORD,
           SWORD(torso=(14, -45, 0, 8), right_arm=(-30, -55, 0, 30)),
           SWORD(torso=(-6, 30, 0, -2), right_arm=(-150, 45, 0, 10), body=dict(pos=(0, 0.5, -2))),
           SWORD(torso=(-8, 38, 0, -2), right_arm=(-160, 55, 0, 12), body=dict(pos=(0, 0.5, -2))),
           t))
t = timing_of("sword/thrust", (5, 2, 9))
add(strike("sword_thrust", SWORD,
           SWORD(torso=(2, 10, 0, 2), right_arm=(-50, 30, 20, 100), body=dict(pos=(0, -1, 1))),
           SWORD(torso=(18, -40, 0, 6), right_arm=(-88, 35, 0, 0), right_leg=(-44, 0, 4, 40), left_leg=(32, 0, -8, 10),
                 body=dict(pos=(0, -2, -7))),
           SWORD(torso=(18, -38, 0, 6), right_arm=(-86, 35, 0, 4), right_leg=(-44, 0, 4, 40), left_leg=(32, 0, -8, 10),
                 body=dict(pos=(0, -2, -7))),
           t))
t = timing_of("sword/rising", (6, 3, 11))
add(strike("sword_rising", SWORD,
           SWORD(torso=(28, 20, 0, 14), right_arm=(15, 20, 25, 20), body=dict(pos=(0, -3, 0))),
           SWORD(torso=(-14, -20, 0, -4), right_arm=(-175, -10, 0, 5), body=dict(pos=(0, 4, -2))),
           SWORD(torso=(-16, -24, 0, -4), right_arm=(-180, -10, 0, 8), body=dict(pos=(0, 4.5, -2))),
           t, antic_at=0.6))


# The rebuild: every move has its own animation (timed to it), and every moveset a dodge counter.
retime("kunai_slash_2", "kunai_slash", "kunai/slash_2", mirror)
retime("kunai_backhand_2", "kunai_backhand", "kunai/backhand_2")
retime("kunai_finishing_stab", "kunai_stab", "kunai/finishing_stab")
retime("kunai_rising_cut", "kunai_backhand", "kunai/rising_cut")
retime("kunai_lunging_stab", "kunai_stab", "kunai/lunging_stab")
retime("kunai_counter", "kunai_backhand", "kunai/counter")
retime("staff_return_sweep", "staff_sweep", "staff/return_sweep", mirror)
retime("staff_rising_sweep", "staff_sweep", "staff/rising_sweep")
retime("staff_lunging_thrust", "staff_thrust", "staff/lunging_thrust")
retime("staff_counter", "staff_sweep", "staff/counter")
retime("sword_finishing_slash", "sword_slash", "sword/finishing_slash")
retime("sword_dash_thrust", "sword_thrust", "sword/dash_thrust")
retime("sword_counter", "sword_cross", "sword/counter")

# ------------------------------------------------------------------ throws
NEUTRAL = P(torso=(6, 0, 0, 4), right_arm=(-30, 0, 5, 30), left_arm=(-30, 0, -5, 30),
            left_leg=(-10, 0, -4, 16), right_leg=(10, 0, 6, 14))
t = (3, 2, 5)
add(strike("throw_kunai", NEUTRAL,
           NEUTRAL(torso=(-6, 35, 0, -4), right_arm=(-160, 10, 25, 95), left_arm=(-80, 0, -10, 20), right_leg=(18, 0, 8, 26)),
           NEUTRAL(torso=(18, -35, 0, 10), right_arm=(-85, -10, 0, 0), left_arm=(10, 0, -20, 30), left_leg=(-24, 0, -4, 26),
                   body=dict(pos=(0, 0, -2))),
           NEUTRAL(torso=(22, -40, 0, 12), right_arm=(-45, -25, 0, 10), left_arm=(10, 0, -20, 30), left_leg=(-24, 0, -4, 26),
                   body=dict(pos=(0, 0, -2))),
           t, ease_in="easeInQuart"))
t = (2, 2, 5)
add(strike("throw_shuriken", NEUTRAL,
           NEUTRAL(torso=(8, -30, 0, 6), right_arm=(-80, -75, 0, 125), left_arm=(-60, 20, -10, 60)),
           NEUTRAL(torso=(10, 30, 0, 4), right_arm=(-88, 50, 0, 0), left_arm=(-30, 0, -20, 40)),
           NEUTRAL(torso=(10, 35, 0, 4), right_arm=(-85, 60, 0, 5), left_arm=(-30, 0, -20, 40)),
           t, ease_in="easeInQuart"))
t = (5, 2, 7)
add(strike("throw_fuma", NEUTRAL,
           NEUTRAL(torso=(4, 60, 0, 6), right_arm=(-90, 85, 0, 10), left_arm=(-70, 30, -20, 40), right_leg=(22, 0, 12, 30),
                   body=dict(pos=(0, -1, 1))),
           NEUTRAL(torso=(16, -45, 0, 8), right_arm=(-90, -40, 0, 0), left_arm=(20, 0, -30, 20), left_leg=(-34, 0, -4, 34),
                   body=dict(pos=(0, -1, -4))),
           NEUTRAL(torso=(18, -55, 0, 8), right_arm=(-75, -60, 0, 5), left_arm=(20, 0, -30, 20), left_leg=(-34, 0, -4, 34),
                   body=dict(pos=(0, -1, -4))),
           t, antic_at=0.6))

# ------------------------------------------------------------------ jutsu: hand seals and release
SEAL_L = (-32, 35, 0, 70)  # hands together at chest height
SEAL_R = (-32, -35, 0, 70)
seals = Anim("cast_seals", 14)
base = P(torso=(-2, 0, 0, 0), right_arm=SEAL_R, left_arm=SEAL_L, head=(-4, 0, 0), left_leg=(-8, 0, -4, 14), right_leg=(8, 0, 6, 12))
seals.key(0, NEUTRAL)
seals.key(3, base, "easeOutQuad")
for i, tick in enumerate([5, 7, 9, 11]):
    shift = 6 if i % 2 == 0 else -6
    seals.key(tick, base.add(right_arm=(-shift, 0, 0, 8), left_arm=(shift, 0, 0, -8), torso=(0, shift * 0.5, 0, 0)), "easeInOutQuad")
seals.key(14, base, "easeOutQuad")
add(seals)
# One hand weaves at the chest, the other keeps the weapon low and back (0.65.0, enough skill in hand seals).
one = Anim("cast_seals_one", 14)
ONE = P(torso=(4, -24, 0, 2), left_arm=(-62, 34, 0, 82), right_arm=(24, 0, 26, 18), head=(-4, 14, 0), left_leg=(-20, 0, -8, 26),
        right_leg=(18, 0, 12, 22), body=dict(pos=(0, -1, 0)))
one.key(0, NEUTRAL)
one.key(3, ONE, "easeOutQuad")
for i, tick in enumerate([5, 7, 9, 11]):
    shift = 9 if i % 2 == 0 else -9
    one.key(tick, ONE.add(left_arm=(shift, shift, 0, -shift), torso=(0, shift * 0.3, 0, 0)), "easeInOutQuad")
one.key(14, ONE, "easeOutQuad")
add(one)
release = Anim("cast_release", 10)
release.key(0, base)
release.key(2, base.add(torso=(-10, 0, 0, -6), right_arm=(20, 0, 0, 0), left_arm=(20, 0, 0, 0)), "easeOutQuad")
# The cast pose snaps out and holds (the rebuild): both palms thrust, wide low base.
release.snapkey(4, NEUTRAL(torso=(20, 0, 0, 8), right_arm=(-92, 5, 0, 0), left_arm=(-92, -5, 0, 0), left_leg=(-34, 0, -10, 40),
                           right_leg=(24, 0, 14, 30), body=dict(pos=(0, -1.6, -2.5))), hold=2, strike=False)
release.key(7.5, NEUTRAL(torso=(14, 0, 0, 8), right_arm=(-84, 5, 0, 10), left_arm=(-84, -5, 0, 10), left_leg=(-30, 0, -8, 36),
                         right_leg=(20, 0, 12, 26), body=dict(pos=(0, -1.2, -2))), "easeOutQuad")
release.key(10, NEUTRAL, "easeInOutSine")
add(release)

# ------------------------------------------------------------------ meditation (senjutsu)
# Cross-legged on the ground: hips dropped to the floor, thighs forward and splayed out, shins folded
# in front; back straight, head a little bowed, hands resting together in the lap (a calm seal).
# meditate_sit (sitting down) -> meditate (a long loop of slow breaths, re-sent by the server every
# 4 breaths so it never ends) -> meditate_rise (standing back up). See senjutsu/Meditation.
SEATED = P(torso=(2, 0, 0, 0), head=(8, 0, 0),
           right_arm=(-28, -32, 0, 62), left_arm=(-28, 32, 0, 62),
           right_leg=(-82, 38, 0, 150), left_leg=(-82, -38, 0, 150),
           body=dict(pos=(0, -10.5, 0)))
INHALE = SEATED.add(torso=(-3, 0, 0, -1), head=(-2, 0, 0), right_arm=(-2, 0, 0, -3), left_arm=(-2, 0, 0, -3),
                    body=dict(pos=(0, 0.35, 0)))
BREATH = 80  # ticks per breath: 4 s, slow and calm
sit = Anim("meditate_sit", 16)
sit.key(0, NEUTRAL)
sit.key(7, NEUTRAL(torso=(18, 0, 0, 8), right_arm=(-40, -20, 0, 50), left_arm=(-40, 20, 0, 50),
                   right_leg=(-60, 20, 0, 110), left_leg=(-60, -20, 0, 110), body=dict(pos=(0, -6, 0))), "easeInQuad")
sit.key(16, SEATED, "easeOutQuad")
add(sit)
meditate = Anim("meditate", BREATH * 5, loop=True)
for i in range(5):
    meditate.key(i * BREATH, SEATED)
    meditate.key(i * BREATH + BREATH * 0.45, INHALE)  # in through the nose, a little faster than out
meditate.key(BREATH * 5, SEATED)
add(meditate)
rise = Anim("meditate_rise", 12)
rise.key(0, SEATED)
rise.key(6, NEUTRAL(torso=(20, 0, 0, 8), right_leg=(-50, 15, 0, 95), left_leg=(-50, -15, 0, 95), body=dict(pos=(0, -5, 0))),
         "easeOutQuad")
rise.key(12, NEUTRAL, "easeInOutSine")
add(rise)


# ------------------------------------------------------------------ power moments (unique runs wave 2, impact/PowerMoments)
# power_up: power floods in. Gather low (fists at the hips, knees bent), then burst open: chest up, arms flung
# out and down, head thrown back in a roar, held while the shockwave goes out.
power_up = Anim("power_up", 32)
power_up.key(0, NEUTRAL)
power_up.key(9, NEUTRAL(torso=(25, 0, 0, 15), head=(15, 0, 0), right_arm=(-20, 0, 20, 90), left_arm=(-20, 0, -20, 90),
                        right_leg=(-35, 0, 8, 60), left_leg=(-35, 0, -8, 60), body=dict(pos=(0, -3, 0))), "easeOutQuad")
power_up.snapkey(12, NEUTRAL(torso=(-18, 0, 0, -6), head=(-28, 0, 0), right_arm=(-25, 0, 70, 10), left_arm=(-25, 0, -70, 10),
                             right_leg=(-10, 0, 14, 15), left_leg=(-10, 0, -14, 15), body=dict(pos=(0, -1, 0))), hold=10, strike=False)
power_up.key(32, NEUTRAL, "easeInOutSine")
add(power_up)
# form_exhale: a form let go. Sag forward with hands near the knees, drop to one knee, two heavy breaths, stand.
KNEEL = NEUTRAL(torso=(30, 0, 0, 15), head=(25, 0, 0), right_arm=(-35, 0, 15, 30), left_arm=(-60, 0, -10, 50),
                right_leg=(-5, 0, 6, 95), left_leg=(-80, 0, -6, 90), body=dict(pos=(0, -7, 0)))
form_exhale = Anim("form_exhale", 36)
form_exhale.key(0, NEUTRAL)
form_exhale.key(8, NEUTRAL(torso=(40, 0, 0, 20), head=(20, 0, 0), right_arm=(-50, 0, 10, 40), left_arm=(-50, 0, -10, 40),
                           right_leg=(-40, 0, 6, 70), left_leg=(-40, 0, -6, 70), body=dict(pos=(0, -4, 0))), "easeInQuad")
form_exhale.key(14, KNEEL, "easeOutQuad")
form_exhale.key(21, KNEEL(torso=(18, 0, 0, 8), head=(10, 0, 0)), "easeInOutSine")
form_exhale.key(28, KNEEL, "easeInOutSine")
form_exhale.key(36, NEUTRAL, "easeInOutSine")
add(form_exhale)

# ------------------------------------------------------------------ the Rinnegan (rinnegan/RinneArts)
# rinne_hold: the great push gathers. The fighter is really lifted off the ground (server side); the body hangs from its
# own chest: hands meet, then open as slowly as a door that has been shut for a hundred years.
HANG = dict(right_leg=(6, 0, 5, 14), left_leg=(-14, 0, -4, 38))
OPEN_ARMS = NEUTRAL(torso=(-10, 0, 0, -4), head=(-16, 0, 0), right_arm=(-14, 0, 84, 8), left_arm=(-14, 0, -84, 8), **HANG)
hold = Anim("rinne_hold", 410)
hold.key(0, NEUTRAL)
hold.key(10, NEUTRAL(torso=(14, 0, 0, 10), head=(14, 0, 0), right_arm=(-62, -34, 0, 78), left_arm=(-62, 34, 0, 78), **HANG), "easeOutQuad")
hold.key(34, NEUTRAL(torso=(6, 0, 0, 4), head=(6, 0, 0), right_arm=(-48, -8, 30, 52), left_arm=(-48, 8, -30, 52), **HANG))
hold.key(100, OPEN_ARMS, "easeInOutSine")
for i, t in enumerate(range(125, 411, 25)):
    hold.key(t, OPEN_ARMS.add(right_arm=(0, 0, 4 if i % 2 else -3, 0), left_arm=(0, 0, -4 if i % 2 else 3, 0), torso=(1.5 if i % 2 else -1.5, 0, 0, 0)))
add(hold)
# rinne_great: everything goes. Arms in, then thrown wide and down, chest to the sky; it takes a while to come back from that.
great = Anim("rinne_great", 40)
great.key(0, OPEN_ARMS)
great.snapkey(2, NEUTRAL(torso=(-24, 0, 0, -10), head=(-30, 0, 0), right_arm=(22, 0, 66, 0), left_arm=(22, 0, -66, 0),
                         right_leg=(20, 0, 12, 24), left_leg=(-4, 0, -12, 40), body=dict(pos=(0, 1.2, 0))), hold=15, strike=False)
great.key(28, NEUTRAL(torso=(20, 0, 0, 14), head=(16, 0, 0), right_arm=(-14, 0, 12, 24), left_arm=(-14, 0, -12, 24),
                      right_leg=(-20, 0, 6, 38), left_leg=(-20, 0, -6, 38), body=dict(pos=(0, -1.4, 0))), "easeInOutSine")
great.key(40, NEUTRAL, "easeInOutSine")
add(great)
# rinne_centre: the hands meet, the wheel is let go, and the ground with it. (What hangs afterwards is client/anim/CentrePose.)
centre = Anim("rinne_centre", 22)
centre.key(0, NEUTRAL)
centre.key(4, NEUTRAL(torso=(16, 0, 0, 12), head=(18, 0, 0), right_arm=(-58, -30, 0, 88), left_arm=(-58, 30, 0, 88), right_leg=(-26, 0, 3, 46), left_leg=(-20, 0, -3, 40), body=dict(pos=(0, -2.0, 0))), "easeOutQuad")
centre.snapkey(9, NEUTRAL(torso=(-14, 0, 0, -8), head=(-20, 0, 0), right_arm=(-10, 0, 78, 4), left_arm=(-10, 0, -78, 4), right_leg=(-30, 0, 6, 62), left_leg=(10, 0, -4, 20), body=dict(pos=(0, 1.0, 0))), hold=4, strike=False)
centre.key(22, NEUTRAL, "easeInOutSine")
add(centre)
# rinne_push: one open palm, and the room is empty.
push = Anim("rinne_push", 16)
push.key(0, NEUTRAL)
push.key(1, NEUTRAL(torso=(2, 26, 0, 4), right_arm=(-40, 20, 0, 116), left_arm=(-20, 0, -10, 30)), "easeOutQuad")
push.snapkey(2, NEUTRAL(torso=(6, -34, 0, 0), right_arm=(-92, 30, 0, 0), left_arm=(34, 0, -30, 20),
                        right_leg=(20, 0, 10, 20), left_leg=(-24, 0, -8, 34), body=dict(pos=(0, -1.2, -1))), hold=6, strike=False)
push.key(16, NEUTRAL, "easeInOutSine")
add(push)
# rinne_pull: the hand opens at them, closes, and comes home.
pull = Anim("rinne_pull", 18)
pull.key(0, NEUTRAL)
pull.snapkey(2, NEUTRAL(torso=(8, -30, 0, 2), right_arm=(-94, 24, 0, 0), left_arm=(20, 0, -16, 20),
                        right_leg=(16, 0, 8, 18), left_leg=(-22, 0, -8, 32), body=dict(pos=(0, -1.0, -1))), hold=2.5, strike=False)
pull.key(9, NEUTRAL(torso=(-6, 30, 0, -2), right_arm=(-34, 10, 16, 118), left_arm=(-40, 0, -8, 40),
                    right_leg=(22, 0, 10, 30), left_leg=(-14, 0, -8, 26), body=dict(pos=(0, -1.4, 1))), "easeInCubic")
pull.key(18, NEUTRAL, "easeInOutSine")
add(pull)
# rinne_seed: something very small and very heavy between two palms.
SEED_HELD = NEUTRAL(torso=(12, 0, 0, 10), head=(20, 0, 0), right_arm=(-58, -30, 0, 66), left_arm=(-58, 30, 0, 66),
                    right_leg=(-14, 0, 9, 30), left_leg=(-14, 0, -9, 30), body=dict(pos=(0, -1.2, 0)))
seed = Anim("rinne_seed", 160)
seed.key(0, NEUTRAL)
seed.key(8, NEUTRAL(torso=(4, 0, 0, 4), right_arm=(-56, 26, 0, 40), left_arm=(-56, -26, 0, 40)), "easeOutQuad")
seed.key(40, SEED_HELD, "easeInOutSine")
for i in range(1, 13): # the arms shake under the weight
    seed.key(40 + i * 10, SEED_HELD.add(right_arm=(1.6 * (-1) ** i, 0, 0, 0), left_arm=(-1.6 * (-1) ** i, 0, 0, 0)))
add(seed)
# rinne_moon: it is let go upward, and the hands stay up until the sky has taken it.
UP = NEUTRAL(torso=(-14, 0, 0, -6), head=(-34, 0, 0), right_arm=(-164, 0, 10, 6), left_arm=(-164, 0, -10, 6),
             right_leg=(8, 0, 8, 10), left_leg=(-10, 0, -8, 18))
moon = Anim("rinne_moon", 64)
moon.key(0, SEED_HELD)
moon.key(3, SEED_HELD(torso=(20, 0, 0, 14), body=dict(pos=(0, -2.2, 0))), "easeOutQuad")
moon.snapkey(6, UP, hold=20, strike=False)
moon.key(44, UP.add(torso=(2, 0, 0, 0), right_arm=(4, 0, 6, 8), left_arm=(4, 0, -6, 8)))
moon.key(64, NEUTRAL, "easeInOutSine")
add(moon)
# rinne_fall: one hand up to the moon, and down.
fall = Anim("rinne_fall", 44)
fall.key(0, NEUTRAL)
fall.key(6, NEUTRAL(torso=(-10, 14, 0, -4), head=(-26, 0, 0), right_arm=(-170, 0, 12, 0), left_arm=(10, 0, -14, 14)), "easeOutQuad")
fall.key(12, NEUTRAL(torso=(-12, 16, 0, -4), head=(-28, 0, 0), right_arm=(-174, 0, 12, 0), left_arm=(12, 0, -16, 14)))
fall.key(30, NEUTRAL(torso=(16, -22, 0, 8), head=(6, 0, 0), right_arm=(-48, 22, 0, 0), left_arm=(20, 0, -20, 20),
                     right_leg=(16, 0, 8, 20), left_leg=(-22, 0, -8, 34), body=dict(pos=(0, -1.4, 0))), "easeInCubic")
fall.key(44, NEUTRAL, "easeInOutSine")
add(fall)
# rinne_hungry: the mouth is held open between two palms, and the whole body stands behind it so as not to be drawn in.
MOUTH = NEUTRAL(torso=(16, 0, 0, 10), head=(4, 0, 0), right_arm=(-88, -13, -8, 14), left_arm=(-88, 13, 8, 14),
                right_leg=(26, 0, 11, 26), left_leg=(-34, 0, -9, 46), body=dict(pos=(0, -2.2, 0)))
hungry = Anim("rinne_hungry", 220)
hungry.key(0, NEUTRAL)
hungry.key(3, NEUTRAL(torso=(-6, 0, 0, -4), right_arm=(-50, 24, 0, 96), left_arm=(-50, -24, 0, 96), body=dict(pos=(0, -0.8, 1))), "easeOutQuad")
hungry.snapkey(6, MOUTH, hold=6, strike=False)
for i in range(1, 11): # it swallows: a pull through the shoulders, over and over
    pull_in = MOUTH.add(torso=(3, 0, 0, 2), right_arm=(-2, 2, 0, 5), left_arm=(-2, -2, 0, 5), body=dict(pos=(0, -0.4, 0)))
    hungry.key(i * 20 + 4, pull_in if i % 2 else MOUTH, "easeInOutSine")
hungry.key(220, MOUTH)
add(hungry)
# rinne_drink: one hand on them, the other shut on what comes over.
DRINKS = NEUTRAL(torso=(12, -28, 0, 6), head=(6, 22, 0), right_arm=(-90, 22, 0, 4), left_arm=(-36, 10, -14, 92),
                 right_leg=(20, 0, 9, 22), left_leg=(-28, 0, -8, 38), body=dict(pos=(0, -1.6, -0.6)))
drink = Anim("rinne_drink", 200)
drink.key(0, NEUTRAL)
drink.snapkey(4, DRINKS, hold=6, strike=False)
for i in range(1, 10):
    drink.key(i * 20 + 6, DRINKS.add(right_arm=(2 if i % 2 else -2, 0, 0, 5 if i % 2 else 0), left_arm=(-5 if i % 2 else 0, 0, 0, 0)), "easeInOutSine")
drink.key(200, DRINKS)
add(drink)
# rinne_give: everything goes out again. The body folds over it once, and opens from the middle.
give = Anim("rinne_give", 26)
give.key(0, NEUTRAL)
give.key(2, NEUTRAL(torso=(30, 0, 0, 26), head=(26, 0, 0), right_arm=(-52, -30, 0, 112), left_arm=(-52, 30, 0, 112),
                    right_leg=(-30, 0, 6, 52), left_leg=(-30, 0, -6, 52), body=dict(pos=(0, -3.0, 0))), "easeOutQuad")
give.snapkey(4, NEUTRAL(torso=(-16, 0, 0, -10), head=(-14, 0, 0), right_arm=(-74, 48, 12, 0), left_arm=(-74, -48, -12, 0),
                        right_leg=(22, 0, 13, 24), left_leg=(-26, 0, -11, 40), body=dict(pos=(0, -1.0, 0))), hold=10, strike=False)
give.key(26, NEUTRAL, "easeInOutSine")
add(give)
# rinne_door: a palm laid on the air, and the air turned like a wheel. Then the arm swings wide: after you.
TURNS = NEUTRAL(torso=(4, -20, 0, 0), head=(2, 14, 0), right_arm=(-94, 16, 0, 6), left_arm=(12, 0, -14, 26),
                right_leg=(16, 0, 8, 18), left_leg=(-18, 0, -8, 28), body=dict(pos=(0, -0.9, -0.6)))
door = Anim("rinne_door", 26)
door.key(0, NEUTRAL)
door.snapkey(3, TURNS, hold=1, strike=False)
for i, (dx, dy) in enumerate(((-16, 12), (-4, 26), (14, 14), (6, -6))): # once round the rim
    door.key(6 + i * 2.5, TURNS.add(right_arm=(dx, dy, 0, 8), torso=(0, dy * 0.3, 0, 0)), "linear")
door.key(18, NEUTRAL(torso=(2, 12, 0, 0), head=(0, -6, 0), right_arm=(-70, 58, 10, 10), left_arm=(8, 0, -10, 18),
                     right_leg=(6, 0, 7, 10), left_leg=(-10, 0, -6, 16), body=dict(pos=(0, -0.4, 0))), "easeOutQuad")
door.key(26, NEUTRAL, "easeInOutSine")
add(door)
# rinne_wake: the rings open (client/rinnegan/RinneOpening lifts the body, 20 ticks a second of its own clock). The breath stops, the
# body leaves the ground and hangs; the head comes level while the rings form; the hands go to the face; down, on one knee, and up.
FLOATS = NEUTRAL(torso=(-12, 0, 0, -6), head=(-24, 0, 0), right_arm=(10, 0, 34, 14), left_arm=(10, 0, -34, 14), **HANG)
LEVEL = FLOATS(torso=(-4, 0, 0, -2), head=(0, 0, 0))
COVERS = NEUTRAL(torso=(20, 0, 0, 20), head=(34, 0, 0), right_arm=(-104, -30, 4, 122), left_arm=(-104, 30, -4, 122),
                 right_leg=(-26, 0, 4, 52), left_leg=(-34, 0, -4, 64))
SINKS = NEUTRAL(torso=(12, 0, 0, 10), head=(26, 0, 0), right_arm=(-30, -4, 14, 40), left_arm=(-30, 4, -14, 40),
                right_leg=(-6, 0, 4, 30), left_leg=(-22, 0, -4, 48))
wake = Anim("rinne_wake", 360)
wake.key(0, NEUTRAL)
wake.key(12, NEUTRAL(torso=(-4, 0, 0, -4), head=(-10, 0, 0), right_arm=(4, 0, 14, 10), left_arm=(4, 0, -14, 10)), "easeInOutSine")
wake.key(66, FLOATS, "easeInOutSine")
wake.key(86, LEVEL, "easeInOutSine")
wake.key(140, LEVEL.add(right_arm=(0, 0, 4, 0), left_arm=(0, 0, -4, 0)), "easeInOutSine")
wake.key(205, LEVEL, "easeInOutSine")
wake.key(212, LEVEL.add(torso=(-6, 0, 0, -4), head=(-12, 0, 0), right_arm=(0, 0, 10, 0), left_arm=(0, 0, -10, 0)), "easeOutQuad")
wake.key(224, COVERS, "easeInOutCubic")
for i, t in enumerate((230, 236, 242, 248, 254)): # it is too much to look at
    wake.key(t, COVERS.add(torso=(3 if i % 2 else 0, 0, 0, 2 if i % 2 else 0), head=(3 if i % 2 else 0, 0, 0)), "easeInOutSine")
wake.key(272, COVERS.add(right_leg=(12, 0, 0, -14), left_leg=(8, 0, 0, -8)), "easeInOutSine")
wake.key(300, SINKS, "easeInOutSine")
wake.key(320, SINKS.add(right_leg=(2, 0, 0, -10), left_leg=(6, 0, 0, -16)), "easeInOutSine")
wake.key(328, KNEEL, "easeOutQuad")
wake.key(340, KNEEL.add(head=(-14, 0, 0)), "easeInOutSine")
wake.key(360, NEUTRAL, "easeInOutSine")
add(wake)
# rinne_cannon: the body is only what the four other arms stand on: feet wide, low, the own hands on the hips.
STAND = NEUTRAL(torso=(8, 0, 0, 10), head=(-6, 0, 0), right_arm=(12, 0, 26, 58), left_arm=(12, 0, -26, 58),
                right_leg=(-16, 0, 14, 30), left_leg=(18, 0, -14, 28), body=dict(pos=(0, -2.0, 0)))
cannon = Anim("rinne_cannon", 120)
cannon.key(0, NEUTRAL)
cannon.key(6, STAND, "easeOutQuad")
for i in range(1, 12): # and it shakes, more and more
    k = min(1.0, i / 6)
    cannon.key(6 + i * 10, STAND.add(torso=(1.2 * k * (-1) ** i, 0, 0, 0), head=(-1.0 * k * (-1) ** i, 0, 0)))
add(cannon)
# rinne_volley: a short kick from behind the shoulders.
volley = Anim("rinne_volley", 14)
volley.key(0, STAND)
volley.snapkey(2, STAND.add(torso=(-18, 0, 0, -10), head=(10, 0, 0), body=dict(pos=(0, 0.4, 2.0))), hold=2, strike=False)
volley.key(14, NEUTRAL, "easeInOutSine")
add(volley)
# rinne_beam: leaning into it with everything there is, or it would carry them off.
LEAN = STAND.add(torso=(16, 0, 0, 6), head=(-14, 0, 0), right_leg=(-10, 0, 0, 12), left_leg=(16, 0, 0, 8), body=dict(pos=(0, -0.8, -2.0)))
beam = Anim("rinne_beam", 60)
beam.key(0, STAND)
beam.snapkey(2, STAND.add(torso=(-14, 0, 0, -8), body=dict(pos=(0, 0, 2.0))), hold=1, strike=False)
beam.key(7, LEAN, "easeOutQuad")
for i in range(1, 9):
    beam.key(7 + i * 5, LEAN.add(torso=(1.6 * (-1) ** i, 0, 0, 0), body=dict(pos=(0.15 * (-1) ** i, 0, 0))))
beam.key(60, NEUTRAL, "easeInOutSine")
add(beam)
# rinne_call: a palm laid on the floor, the other arm out behind: the rings run out from the hand.
DOWN = NEUTRAL(torso=(38, 14, 0, 26), head=(-18, 0, 0), right_arm=(-52, 0, 8, 6), left_arm=(46, 0, -34, 14),
               right_leg=(-78, 0, 6, 92), left_leg=(26, 0, -6, 74), body=dict(pos=(0, -6.6, 0)))
call = Anim("rinne_call", 24)
call.key(0, NEUTRAL)
call.key(3, NEUTRAL.add(right_arm=(-150, 0, 14, 20), torso=(-10, -16, 0, 0), head=(-8, 0, 0)), "easeOutQuad")
call.snapkey(6, DOWN, hold=7, strike=False)
call.key(24, NEUTRAL, "easeInOutSine")
add(call)
# rinne_send: two fingers, thrown forward from the shoulder.
send = Anim("rinne_send", 16)
send.key(0, NEUTRAL)
send.key(3, NEUTRAL.add(right_arm=(-70, 40, 0, 96), torso=(0, 24, 0, 0), head=(0, -20, 0)), "easeOutQuad")
send.snapkey(5, NEUTRAL.add(right_arm=(-92, -14, 0, 2), left_arm=(18, 0, -16, 30), torso=(6, -22, 0, 0), head=(-2, 18, 0),
                            right_leg=(-16, 0, 0, 12), left_leg=(14, 0, 0, 10)), hold=4, strike=False)
send.key(16, NEUTRAL, "easeInOutSine")
add(send)
# rinne_far_sight: one hand before the face, and nobody at home behind it.
AWAY = NEUTRAL(torso=(4, 0, 0, 4), head=(16, 0, 0), right_arm=(-58, -34, 0, 112), left_arm=(4, 0, -6, 8), right_leg=(0, 0, 4, 2), left_leg=(0, 0, -4, 2))
away = Anim("rinne_far_sight", 40)
away.key(0, NEUTRAL)
away.key(5, AWAY, "easeOutQuad")
away.key(20, AWAY.add(torso=(1.5, 0, 0, 0), head=(2, 0, 0)), "easeInOutSine")
away.key(40, AWAY, "easeInOutSine")
add(away)
# rinne_bow: three bows, quick and small, one for each knock; then one hand comes down slowly, and the bell with it.
bow = Anim("rinne_bow", 34)
PALMS = NEUTRAL(right_arm=(-62, -38, 0, 84), left_arm=(-62, 38, 0, 84), torso=(0, 0, 0, 2))
bow.key(0, PALMS)
for i in range(3):
    bow.key(2 + i * 4, PALMS.add(torso=(24, 0, 0, 12), head=(18, 0, 0)), "easeOutQuad")
    bow.key(4 + i * 4, PALMS.add(torso=(4, 0, 0, 2)), "easeInOutSine")
bow.key(18, NEUTRAL(torso=(-6, -14, 0, -2), head=(-10, 0, 0), right_arm=(-122, 0, 26, 22), left_arm=(-34, 26, 0, 96)), "easeOutQuad")
bow.key(29, NEUTRAL(torso=(12, -20, 0, 6), head=(4, 14, 0), right_arm=(-46, -6, 16, 8), left_arm=(-34, 26, 0, 96), right_leg=(16, 0, 8, 16), left_leg=(-20, 0, -8, 28),
                    body=dict(pos=(0, -1.0, 0))), "easeInCubic")
bow.key(34, NEUTRAL, "easeInOutSine")
add(bow)
# rinne_mend: on the knees, palms together, until the bell has rung; then the head comes up.
KNEEL = NEUTRAL(torso=(12, 0, 0, 8), head=(20, 0, 0), right_arm=(-58, -36, 0, 88), left_arm=(-58, 36, 0, 88), right_leg=(-4, 0, 6, 92), left_leg=(-4, 0, -6, 92), body=dict(pos=(0, -5.6, 0)))
mend = Anim("rinne_mend", 90)
mend.key(0, NEUTRAL)
mend.key(9, KNEEL, "easeInOutSine")
mend.key(34, KNEEL.add(torso=(2, 0, 0, 1)), "easeInOutSine")
mend.key(56, KNEEL, "easeInOutSine")
mend.key(61, KNEEL.add(torso=(-20, 0, 0, -10), head=(-38, 0, 0), right_arm=(24, 30, 34, -50), left_arm=(24, -30, -34, -50)), "easeOutQuad")
mend.key(76, KNEEL.add(torso=(-14, 0, 0, -8), head=(-28, 0, 0), right_arm=(24, 30, 30, -50), left_arm=(24, -30, -30, -50)), "easeInOutSine")
mend.key(90, NEUTRAL, "easeInOutSine")
add(mend)
# rinne_read: one open hand on their head, the other quiet; nothing moves but the breath.
READS = NEUTRAL(torso=(6, -22, 0, 2), head=(6, 18, 0), right_arm=(-104, -8, 6, 10), left_arm=(8, 0, -10, 18), right_leg=(-10, 0, 4, 12), left_leg=(12, 0, -4, 10))
read = Anim("rinne_read", 90)
read.key(0, NEUTRAL)
read.key(6, READS, "easeOutQuad")
for i in range(1, 5):
    read.key(6 + i * 18, READS.add(torso=(1.5 * (i % 2), 0, 0, 0), right_arm=(-2 * (i % 2), 0, 0, 0)), "easeInOutSine")
read.key(90, NEUTRAL, "easeInOutSine")
add(read)
# rinne_soul: a palm laid on the chest, and then something heavy drawn out by it, a hand's breadth at a time.
soul = Anim("rinne_soul", 90)
soul.key(0, NEUTRAL)
soul.key(5, NEUTRAL(torso=(10, -30, 0, 4), head=(0, 24, 0), right_arm=(-88, -6, 0, 2), left_arm=(18, 0, -18, 34), right_leg=(-18, 0, 4, 18), left_leg=(20, 0, -6, 20)), "easeOutQuad")
for i in range(1, 6):
    k = i / 5
    soul.key(5 + i * 13, NEUTRAL(torso=(10 - 22 * k, -30 + 52 * k, 0, 4 - 6 * k), head=(0, 24 - 38 * k, 0), right_arm=(-88 + 14 * k, -6 - 16 * k, 0, 2 + 84 * k), left_arm=(18 - 40 * k, 0, -18, 34 + 30 * k),
                                 right_leg=(-18 + 6 * k, 0, 4, 18 + 14 * k), left_leg=(20 - 4 * k, 0, -6, 20 + 12 * k), body=dict(pos=(0, -0.8 * k, 0.4 * k))).add(torso=(0, 2 * (-1) ** i, 0, 0)), "easeInOutSine")
soul.snapkey(80, NEUTRAL(torso=(-16, 34, 0, -6), head=(-10, -22, 0), right_arm=(-40, 10, 24, 104), left_arm=(-30, 0, -20, 60), right_leg=(-8, 0, 6, 26), left_leg=(18, 0, -8, 30), body=dict(pos=(0, -1.2, 1.0))), hold=4, strike=False)
soul.key(90, NEUTRAL, "easeInOutSine")
add(soul)
# rinne_held: somebody else has them now. On the toes, arms hanging, the head back.
HELD = NEUTRAL(torso=(-12, 0, 0, -6), head=(-30, 0, 4), right_arm=(12, 0, 10, 12), left_arm=(12, 0, -10, 12), right_leg=(6, 0, 3, 16), left_leg=(10, 0, -3, 24), body=dict(pos=(0, 0.6, 0)))
held = Anim("rinne_held", 90)
held.key(0, NEUTRAL)
held.key(5, HELD, "easeOutQuad")
for i in range(1, 7):
    held.key(5 + i * 12, HELD.add(right_arm=(3 * (-1) ** i, 0, 2, 0), left_arm=(-3 * (-1) ** i, 0, -2, 0), head=(2 * (-1) ** i, 0, 0)), "easeInOutSine")
held.key(90, NEUTRAL, "easeInOutSine")
add(held)
# rinne_shades: nothing much to see. Two open hands a little away from the body, the head goes down and comes up again, and four have stepped out.
shades = Anim("rinne_shades", 34)
shades.key(0, NEUTRAL)
shades.key(7, NEUTRAL(torso=(12, 0, 0, 4), head=(20, 0, 0), right_arm=(-14, 0, 16, 26), left_arm=(-14, 0, -16, 26), right_leg=(-6, 0, 5, 10), left_leg=(8, 0, -5, 12), body=dict(pos=(0, -0.5, 0))), "easeOutQuad")
shades.key(17, NEUTRAL(torso=(-6, 0, 0, -3), head=(-10, 0, 0), right_arm=(-24, 14, 46, 18), left_arm=(-24, -14, -46, 18), right_leg=(-4, 0, 5, 6), left_leg=(6, 0, -5, 8)), "easeInOutSine")
shades.key(24, NEUTRAL(torso=(-5, 0, 0, -3), head=(-9, 0, 0), right_arm=(-22, 14, 44, 20), left_arm=(-22, -14, -44, 20), right_leg=(-4, 0, 5, 6), left_leg=(6, 0, -5, 8)), "easeInOutSine")
shades.key(34, NEUTRAL, "easeInOutSine")
add(shades)
# rinne_star: one arm straight up, open hand, and the face after it; the other arm hangs. As long as it takes.
STARS = NEUTRAL(torso=(-10, 14, 0, -4), head=(-38, -8, 0), right_arm=(-176, 0, 6, 6), left_arm=(10, 0, -14, 12), right_leg=(8, 0, 5, 6), left_leg=(-10, 0, -5, 10))
star = Anim("rinne_star", 400)
star.key(0, NEUTRAL)
star.key(8, NEUTRAL(torso=(6, 10, 0, 4), head=(8, -4, 0), right_arm=(-60, 0, 10, 58), left_arm=(6, 0, -12, 16), right_leg=(4, 0, 5, 10), left_leg=(-8, 0, -5, 12)), "easeOutQuad")
star.key(24, STARS, "easeInOutSine")
for i in range(1, 14):
    star.key(24 + i * 27, STARS.add(right_arm=(2.5 * (-1) ** i, 0, 1.5 * (-1) ** i, 2), torso=(1.2 * (i % 2), 0, 0, 0)), "easeInOutSine")
star.key(400, NEUTRAL, "easeInOutSine")
add(star)
# rinne_star_falls: the hand closes up there, and is drawn down as if the sky hung on it.
falls = Anim("rinne_star_falls", 40)
falls.key(0, STARS)
falls.key(5, STARS.add(right_arm=(-6, 0, 0, 26), torso=(-4, 0, 0, 0)), "easeOutQuad")
falls.key(18, NEUTRAL(torso=(16, -18, 0, 8), head=(-16, 12, 0), right_arm=(-96, -6, 8, 34), left_arm=(-10, 0, -18, 34), right_leg=(-22, 0, 6, 26), left_leg=(20, 0, -6, 24), body=dict(pos=(0, -1.4, 0))), "easeInCubic")
falls.key(30, NEUTRAL(torso=(12, -14, 0, 6), head=(-14, 10, 0), right_arm=(-48, 0, 10, 28), left_arm=(-6, 0, -16, 30), right_leg=(-16, 0, 6, 20), left_leg=(16, 0, -6, 20), body=dict(pos=(0, -1.0, 0))), "easeInOutSine")
falls.key(40, NEUTRAL, "easeInOutSine")
add(falls)
# rinne_rod: the palm snaps out, and something long has left it.
rod = Anim("rinne_rod", 14)
rod.key(0, NEUTRAL(torso=(4, 26, 0, 2), head=(0, -20, 0), right_arm=(-40, 18, 20, 92), left_arm=(-24, 0, -10, 40), right_leg=(14, 0, 4, 16), left_leg=(-12, 0, -4, 14)))
rod.snapkey(4, NEUTRAL(torso=(8, -34, 0, 2), head=(0, 28, 0), right_arm=(-94, -10, 0, 0), left_arm=(26, 0, -22, 62), right_leg=(16, 0, 4, 20), left_leg=(-22, 0, -4, 26), body=dict(pos=(0, -0.8, -0.6))), hold=3)
rod.key(14, NEUTRAL, "easeInOutSine")
add(rod)
# rinne_six: both hands low, palms down; six strings nobody sees are taken up, and drawn up with great weight.
six = Anim("rinne_six", 60)
STRINGS = NEUTRAL(torso=(14, 0, 0, 10), head=(8, 0, 0), right_arm=(-34, 0, 16, 18), left_arm=(-34, 0, -16, 18), right_leg=(-16, 0, 8, 30), left_leg=(14, 0, -8, 26), body=dict(pos=(0, -1.6, 0)))
six.key(0, NEUTRAL)
six.key(8, STRINGS, "easeOutQuad")
six.key(20, STRINGS.add(torso=(2, 0, 0, 2)), "easeInOutSine")
for i in range(1, 5):
    k = i / 4
    six.key(20 + i * 6, STRINGS.add(torso=(-22 * k, 2 * (-1) ** i, 0, -14 * k), head=(-22 * k, 0, 0), right_arm=(-62 * k, 0, 20 * k, 58 * k), left_arm=(-62 * k, 0, -20 * k, 58 * k)), "easeInOutSine")
six.key(50, NEUTRAL(torso=(-8, 0, 0, -4), head=(-12, 0, 0), right_arm=(-96, 0, 34, 70), left_arm=(-96, 0, -34, 70), right_leg=(-6, 0, 8, 12), left_leg=(8, 0, -8, 14)), "easeOutQuad")
six.key(60, NEUTRAL, "easeInOutSine")
add(six)
# rinne_rise: out of the ground, hung from the back: the hips first, arms and head after them, and then all at once somebody.
rise = Anim("rinne_rise", 44)
LIMP = NEUTRAL(torso=(38, 0, 8, 22), head=(44, 0, 14), right_arm=(-36, 0, 8, 10), left_arm=(-30, 0, -6, 14), right_leg=(8, 0, 4, 22), left_leg=(-4, 0, -4, 30))
rise.key(0, LIMP.add(body=dict(pos=(0, -34, 0))))
rise.key(9, LIMP.add(torso=(2, 6, -10, 2), body=dict(pos=(0, -25, 0))), "easeOutQuad")
rise.key(14, LIMP.add(torso=(4, 4, -8, 0), body=dict(pos=(0, -24, 0))), "easeInOutSine")
rise.key(23, LIMP.add(torso=(-4, -8, -4, 4), head=(6, 0, -20), body=dict(pos=(0, -11, 0))), "easeOutQuad")
rise.key(27, LIMP.add(torso=(0, -6, -4, 2), head=(8, 0, -20), body=dict(pos=(0, -10.4, 0))), "easeInOutSine")
rise.key(35, LIMP.add(torso=(-10, 4, -12, -4), body=dict(pos=(0, -0.6, 0))), "easeOutQuad")
rise.key(38, LIMP.add(torso=(-8, 2, -10, -4), body=dict(pos=(0, 0, 0))), "easeInOutSine")
rise.key(41, NEUTRAL(torso=(-10, 0, 0, -6), head=(-14, 0, 0), right_arm=(10, 0, 22, 24), left_arm=(10, 0, -22, 24), right_leg=(-6, 0, 8, 14), left_leg=(10, 0, -8, 18)), "easeOutQuad")
rise.key(44, NEUTRAL, "easeInOutSine")
add(rise)
# rinne_sit: cross-legged on nothing, hands open on the knees, the head a little down: Nagato in front of his wheel, and whoever
# you let live. rinne_sit_hand: the same, and one hand comes up.
AFLOAT = P(torso=(4, 0, 0, 2), head=(12, 0, 0), right_arm=(-34, -4, 16, 26), left_arm=(-34, 4, -16, 26),
           right_leg=(-82, 38, 0, 150), left_leg=(-82, -38, 0, 150), body=dict(pos=(0, -2.5, 0)))
afloat = Anim("rinne_sit", 80, loop=True)
afloat.key(0, AFLOAT)
afloat.key(40, AFLOAT.add(torso=(-3, 0, 0, -1), head=(-2, 0, 0), body=dict(pos=(0, 1.4, 0))))
afloat.key(80, AFLOAT)
add(afloat)
one_hand = Anim("rinne_sit_hand", 36)
one_hand.key(0, AFLOAT)
one_hand.key(6, AFLOAT(torso=(0, -14, 0, 0), head=(-6, 0, 0), right_arm=(-94, 6, 0, 4)), "easeOutQuad")
one_hand.key(24, AFLOAT(torso=(0, -14, 0, 0), head=(-6, 0, 0), right_arm=(-90, 6, 0, 8)))
one_hand.key(36, AFLOAT, "easeInOutSine")
add(one_hand)
# rinne_kneel: there are too many of them. The knees go, the arms hang, the head stays down.
KNEES = NEUTRAL(torso=(26, 0, 0, 16), head=(34, 0, 0), right_arm=(-26, 0, 8, 16), left_arm=(-26, 0, -8, 16), right_leg=(-4, 0, 8, 92), left_leg=(-4, 0, -8, 92), body=dict(pos=(0, -5.6, 0)))
kneel = Anim("rinne_kneel", 80)
kneel.snapkey(3, NEUTRAL(torso=(-14, 0, 6, -8), head=(-24, 0, 0), right_arm=(20, 0, 40, 30), left_arm=(20, 0, -40, 30), right_leg=(-10, 0, 6, 40), left_leg=(-6, 0, -6, 44), body=dict(pos=(0, -1.6, 0))), hold=2)
kneel.key(11, KNEES, "easeInCubic")
kneel.key(30, KNEES.add(torso=(-6, 0, 0, -4), head=(-8, 0, 0)), "easeInOutSine")
kneel.key(48, KNEES.add(torso=(2, 0, 0, 2)), "easeInOutSine")
kneel.key(68, KNEES.add(torso=(-4, 0, 0, -2)), "easeInOutSine")
kneel.key(80, NEUTRAL, "easeInOutSine")
add(kneel)
# rinne_pray: on the knees, hands together; all the way down, up again, and once more.
PRAYS = NEUTRAL(torso=(12, 0, 0, 8), head=(22, 0, 0), right_arm=(-62, -26, 0, 62), left_arm=(-62, 26, 0, 62), right_leg=(-4, 0, 6, 92), left_leg=(-4, 0, -6, 92), body=dict(pos=(0, -5.6, 0)))
BOWED = PRAYS.add(torso=(48, 0, 0, 14), head=(10, 0, 0), right_arm=(-46, 10, 0, -34), left_arm=(-46, -10, 0, -34))
pray = Anim("rinne_pray", 160)
pray.key(12, PRAYS, "easeInOutSine")
pray.key(34, PRAYS.add(head=(4, 0, 0)), "easeInOutSine")
pray.key(52, BOWED, "easeInOutSine")
pray.key(74, BOWED.add(torso=(2, 0, 0, 0)), "easeInOutSine")
pray.key(94, PRAYS, "easeInOutSine")
pray.key(112, BOWED, "easeInOutSine")
pray.key(130, BOWED.add(torso=(2, 0, 0, 0)), "easeInOutSine")
pray.key(152, PRAYS, "easeInOutSine")
pray.key(160, PRAYS, "linear")
add(pray)
# rinne_husk: both palms go down on the ground, and stay there, listening.
LISTENS = NEUTRAL(torso=(58, 0, 0, 22), head=(-28, 0, 0), right_arm=(-88, 8, 0, 4), left_arm=(-88, -8, 0, 4), right_leg=(-70, 0, 8, 108), left_leg=(18, 0, -8, 78), body=dict(pos=(0, -5.8, 0)))
husk = Anim("rinne_husk", 60)
husk.key(0, NEUTRAL)
husk.key(5, NEUTRAL(torso=(-16, 0, 0, -8), head=(-18, 0, 0), right_arm=(-168, 0, 14, 26), left_arm=(-168, 0, -14, 26)), "easeOutQuad")
husk.key(11, LISTENS, "easeInCubic")
husk.key(34, LISTENS.add(torso=(2, 0, 0, 2)), "easeInOutSine")
husk.key(60, LISTENS, "easeInOutSine")
add(husk)
# rinne_husk_up: what is down there comes, and they come up with it.
up_ = Anim("rinne_husk_up", 120)
up_.key(0, LISTENS)
up_.key(26, LISTENS.add(torso=(4, 0, 0, 4), head=(6, 0, 0)), "easeInOutSine")
up_.key(38, LISTENS.add(torso=(-3, 0, 0, 0)), "easeInOutSine")
up_.key(66, NEUTRAL(torso=(20, 0, 0, 14), head=(4, 0, 0), right_arm=(-52, 0, 18, 30), left_arm=(-52, 0, -18, 30), right_leg=(-20, 0, 8, 42), left_leg=(14, 0, -8, 34), body=dict(pos=(0, -2.4, 0))), "easeInOutSine")
up_.key(96, NEUTRAL(torso=(-10, 0, 0, -6), head=(-16, 0, 0), right_arm=(-34, 0, 66, 20), left_arm=(-34, 0, -66, 20), right_leg=(-4, 0, 8, 10), left_leg=(8, 0, -8, 12)), "easeInOutSine")
up_.key(108, NEUTRAL(torso=(-10, 0, 0, -6), head=(-16, 0, 0), right_arm=(-34, 0, 68, 20), left_arm=(-34, 0, -68, 20), right_leg=(-4, 0, 8, 10), left_leg=(8, 0, -8, 12)), "easeInOutSine")
up_.key(120, NEUTRAL, "easeInOutSine")
add(up_)
# rinne_bring: a hand held down to somebody who lies there; and it lifts.
bring = Anim("rinne_bring", 60)
OFFERS = NEUTRAL(torso=(24, -16, 0, 12), head=(16, 12, 0), right_arm=(-52, -10, 0, 16), left_arm=(-20, 20, 0, 70), right_leg=(-26, 0, 6, 40), left_leg=(16, 0, -6, 30), body=dict(pos=(0, -2.0, 0)))
bring.key(0, NEUTRAL)
bring.key(9, OFFERS, "easeInOutSine")
bring.key(26, OFFERS.add(right_arm=(-4, 0, 0, 4)), "easeInOutSine")
bring.key(46, NEUTRAL(torso=(-6, -10, 0, -3), head=(-8, 8, 0), right_arm=(-92, -8, 6, 44), left_arm=(-20, 20, 0, 70), right_leg=(-6, 0, 5, 10), left_leg=(8, 0, -5, 12)), "easeInOutSine")
bring.key(60, NEUTRAL, "easeInOutSine")
add(bring)
# rinne_everybody: palms together; then everything they have goes up and out, and there is nothing left to stand with.
every = Anim("rinne_everybody", 90)
every.key(0, NEUTRAL)
every.key(8, NEUTRAL(torso=(10, 0, 0, 6), head=(18, 0, 0), right_arm=(-62, -38, 0, 84), left_arm=(-62, 38, 0, 84)), "easeInOutSine")
every.key(18, NEUTRAL(torso=(14, 0, 0, 8), head=(24, 0, 0), right_arm=(-62, -38, 0, 86), left_arm=(-62, 38, 0, 86), body=dict(pos=(0, -0.6, 0))), "easeInOutSine")
every.snapkey(25, NEUTRAL(torso=(-20, 0, 0, -10), head=(-34, 0, 0), right_arm=(-150, 0, 52, 14), left_arm=(-150, 0, -52, 14), right_leg=(-8, 0, 8, 14), left_leg=(12, 0, -8, 16), body=dict(pos=(0, 0.8, 0))), hold=6)
every.key(60, NEUTRAL(torso=(-16, 0, 0, -8), head=(-28, 0, 0), right_arm=(-138, 0, 60, 18), left_arm=(-138, 0, -60, 18), right_leg=(-8, 0, 8, 14), left_leg=(12, 0, -8, 16)), "easeInOutSine")
every.key(74, NEUTRAL(torso=(30, 0, 0, 16), head=(26, 0, 0), right_arm=(-40, 0, 6, 20), left_arm=(-52, 14, 0, 60), right_leg=(-58, 0, 8, 96), left_leg=(8, 0, -8, 88), body=dict(pos=(0, -5.2, 0))), "easeInCubic")
every.key(84, NEUTRAL(torso=(26, 0, 0, 14), head=(20, 0, 0), right_arm=(-40, 0, 6, 20), left_arm=(-52, 14, 0, 60), right_leg=(-58, 0, 8, 96), left_leg=(8, 0, -8, 88), body=dict(pos=(0, -5.2, 0))), "easeInOutSine")
every.key(90, NEUTRAL, "easeInOutSine")
add(every)
# rinne_up: they were dead. They sit there, look at their own hands, hold their head; then they get up.
up = Anim("rinne_up", 70)
SITS = NEUTRAL(torso=(34, 0, 0, 20), head=(30, 0, 0), right_arm=(-30, 0, 10, 22), left_arm=(-30, 0, -10, 22), right_leg=(-86, 8, 6, 44), left_leg=(-86, -8, -6, 34), body=dict(pos=(0, -9.6, 0)))
up.key(0, SITS.add(torso=(14, 0, 0, 10), head=(18, 0, 0)))
up.key(12, SITS, "easeInOutSine")
up.key(22, SITS.add(torso=(-14, 0, 0, -8), head=(-4, 0, 0), right_arm=(-34, -14, 0, 46), left_arm=(-34, 14, 0, 46)), "easeInOutSine")
up.key(32, SITS.add(torso=(-14, 0, 0, -8), head=(-2, 10, 6), right_arm=(-34, -14, 0, 46), left_arm=(-34, 14, 0, 46)), "easeInOutSine")
up.key(42, SITS.add(torso=(-6, 14, 0, -4), head=(-12, -26, 0), right_arm=(-110, -26, 0, 92), left_arm=(10, 0, -10, 0)), "easeInOutSine")
up.key(50, SITS.add(torso=(-18, -10, 0, -8), head=(-34, 34, 0), right_arm=(-110, -26, 0, 92), left_arm=(10, 0, -10, 0)), "easeInOutSine")
up.key(60, NEUTRAL(torso=(36, 0, 0, 16), head=(6, 0, 0), right_arm=(-20, 0, 8, 26), left_arm=(-46, 0, -6, 12), right_leg=(-62, 0, 6, 92), left_leg=(6, 0, -6, 72), body=dict(pos=(0, -4.4, 0))), "easeInOutSine")
up.key(70, NEUTRAL, "easeInOutSine")
add(up)
# rinne_bow_down: on one knee before whoever did this.
low = Anim("rinne_bow_down", 70)
DOWN = NEUTRAL(torso=(34, 0, 0, 18), head=(26, 0, 0), right_arm=(-58, 10, 0, 6), left_arm=(-40, 24, 0, 84), right_leg=(12, 0, 6, 88), left_leg=(-72, 0, -6, 92), body=dict(pos=(0, -5.4, 0)))
low.key(0, NEUTRAL)
low.key(14, DOWN, "easeInOutSine")
low.key(36, DOWN.add(torso=(3, 0, 0, 2)), "easeInOutSine")
low.key(56, DOWN, "easeInOutSine")
low.key(70, NEUTRAL, "easeInOutSine")
add(low)
# rinne_rest: what was gathered is let go of, unspent.
rest = Anim("rinne_rest", 8)
rest.key(0, NEUTRAL)
rest.key(8, NEUTRAL)
add(rest)


if __name__ == "__main__":
    # Which to write: names on the command line, "all", or nothing = only what doesn't exist yet. 41 older ones were tuned by hand since, and the
    # weapon moves belong to tools/weapongen/swordplay.py now: "all" would write over them.
    import sys
    want = sys.argv[1:]
    for anim in ANIMS:
        there = os.path.exists(os.path.join("src/main/resources/assets/noirm/player_animation", anim.name + ".json"))
        if "all" in want or anim.name in want or not want and not there:
            anim.write()
            print("wrote", anim.name)
    # Old files whose animations no longer exist here are left alone; list them so they can be reviewed.
    names = {a.name for a in ANIMS}
    for f in sorted(glob.glob(os.path.join("src/main/resources/assets/noirm/player_animation", "*.json"))):
        if os.path.basename(f)[:-5] not in names and not os.path.basename(f).startswith("seals_"):
            print("not generated here:", os.path.basename(f))
