#!/usr/bin/env python3
"""Every armed fighter's stances, guards and blows (tools/weapongen/wield.py), timed from data/noirm/combat/moves.

    python3 tools/weapongen/swordplay.py [word]      after gen_moves.py; a word writes only the names that hold it

A blow is a stroke (STROKES: where the weapon goes) in a weapon's hands (ARTS: its stance, its grip, how much body is
behind it). "a>b" is a second weapon's stroke behind the first; see `blow` for the options.
"""
import json
import os
import sys
from multiprocessing import Pool

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from wield import K, Move, flip  # noqa: E402

MOVES = "src/main/resources/data/noirm/combat/moves"
Z = (0, 0, 0)

# ---------------------------------------------------------------- strokes: wind-up, contact, follow-through
STROKES = {
    # flat, right to left, and back
    "yoko": (K((8, 2, -1), (.55, .25, -.9), tor=(4, 48, 0, 4), body=(0, 0, 1.5)), K((3, 1, 8.5), (.35, .02, 1), tor=(10, -8, 0, 6), legs="lunge", body=(0, 0, -3)),
             K((-7, 0, 4), (-1, -.1, -.15), tor=(12, -52, 0, 6), legs="lunge", body=(0, 0, -3.5))),
    "yoko_b": (K((-6, 2, 3), (-.8, .25, -.7), tor=(8, -50, 0, 6), body=(0, 0, .5)), K((0, 1, 8.5), (-.3, .02, 1), tor=(8, 6, 0, 5), legs="lungeL", body=(0, 0, -3)),
               K((9, 1, 1), (.95, .05, -.15), tor=(6, 50, 0, 4), legs="lungeL", body=(0, 0, -3.5))),
    # down across, from the right shoulder and from the left
    "kesa": (K((6, 8, -1), (.35, .75, -.75), tor=(-6, 38, -6, -4), body=(0, .6, 1.5)), K((2, 2, 8.5), (.1, .3, 1), tor=(14, -6, 4, 8), legs="lunge", body=(0, 0, -3)),
             K((-6, -6, 4), (-.65, -.55, .35), tor=(24, -44, 8, 12), legs="lunge", body=(0, -1, -4))),
    "kesa_b": (K((-4, 8, 1), (-.5, .75, -.6), tor=(-4, -42, 6, -2), body=(0, .6, 1)), K((1, 2, 8.5), (-.1, .3, 1), tor=(14, 4, -4, 8), legs="lungeL", body=(0, 0, -3)),
               K((8, -6, 2), (.7, -.55, .3), tor=(22, 42, -8, 10), legs="lungeL", body=(0, -1, -4))),
    # up across
    "gyaku": (K((-5, -6, 3), (-.7, -.6, -.2), tor=(22, -44, 6, 10), legs="low", body=(0, 2, 1)), K((1, 0, 8.5), (-.1, -.15, 1), tor=(8, 0, 0, 4), legs="ready", body=(0, 0, -3)),
              K((7, 9, 1), (.5, .85, -.2), tor=(-8, 40, -6, -4), legs="tall", body=(0, 1, -3))),
    "gyaku_b": (K((8, -6, 0), (.5, -.6, -.6), tor=(20, 44, -6, 10), legs="low", body=(0, 2, 1)), K((2, 0, 8.5), (.15, -.15, 1), tor=(8, 0, 0, 4), legs="ready", body=(0, 0, -3)),
                K((-5, 9, 3), (-.5, .85, 0), tor=(-8, -40, 6, -4), legs="tall", body=(0, 1, -3))),
    # straight down, straight up, straight in
    "men": (K((1.5, 10, -1), (0, .5, -1), tor=(-16, 6, 0, -8), legs="tall", body=(0, .8, 2)), K((1, 3, 8.6), (0, .35, 1), tor=(18, 0, 0, 8), legs="lunge", body=(0, 0, -4)),
            K((0, -6, 6), (0, -.5, .9), tor=(36, -4, 0, 18), legs="low", body=(0, 1.5, -5))),
    "age": (K((4, -7, 1), (.1, -.9, -.45), tor=(30, 16, 0, 14), legs="low", body=(0, .5, 1)), K((1.5, 0, 8.5), (0, -.1, 1), tor=(6, -6, 0, 2), legs="ready", body=(0, 0, -3)),
            K((1, 11, 1), (0, .95, -.25), tor=(-14, -14, 0, -8), legs="tall", body=(0, 2.5, -3))),
    "tsuki": (K((5, 0, -3), (-.1, .03, 1), (0, -1, 0), tor=(4, 46, 0, 4), body=(0, 0, 2.5)), K((2.5, 2.5, 10), (0, .02, 1), (0, -1, 0), tor=(14, -30, 0, 4), legs="lunge", body=(0, 0, -6)),
              K((2.2, 2.4, 10.2), (0, .02, 1), (0, -1, 0), tor=(15, -34, 0, 4), legs="lunge", body=(0, 0, -6.6))),
    # out of the sheath on the left hip
    "iai": (K((-4.5, -5, 2.5), (-.35, -.3, -1), (-1, .2, 0), tor=(18, -46, 0, 12), legs="low", body=(0, 2, 1.5)), K((1.5, 1, 9), (-.25, .05, 1), tor=(12, 4, 0, 4), legs="lunge", body=(0, 0, -6)),
            K((9, 3, 2), (.9, .25, -.1), tor=(6, 50, 0, 2), legs="lunge", body=(0, 0, -7))),
    "iai_age": (K((-4.5, -5, 2.5), (-.35, -.3, -1), (-1, .2, 0), tor=(20, -44, 0, 12), legs="low", body=(0, 2, 1.5)), K((0, -1, 8.6), (-.15, -.1, 1), tor=(8, -4, 0, 4), legs="ready", body=(0, 0, -3)),
                K((6, 10, 1), (.35, .95, -.2), tor=(-12, 36, 0, -6), legs="tall", body=(0, 2.5, -3))),
    # leaping, and coming down on it
    "otoshi": (K((1.5, 11, -1), (0, .4, -1), tor=(-18, 6, 0, -10), legs="air", body=(0, 2, 0)), K((1, 1, 8.6), (0, .1, 1), tor=(26, 0, 0, 12), legs="low", body=(0, 1, -6)),
               K((0, -7, 6), (0, -.55, .85), tor=(40, -4, 0, 20), legs="low", body=(0, .5, -7))),
    # backhand grip: the fist crosses and the blade lies behind it; the back stab; the ice pick
    "saka": (K((7, 3, 0), (.5, -.55, -.7), tor=(8, 40, 0, 8), body=(0, 0, 1)), K((2, 1.5, 9), (.95, -.15, .15), (0, 0, 1), tor=(12, -16, 0, 8), legs="lunge", body=(0, 0, -3.5)),
             K((-6, 1, 5.5), (.75, -.2, .8), (-.8, 0, .6), tor=(14, -50, 0, 8), legs="lunge", body=(0, 0, -4))),
    "saka_b": (K((-6, 1, 4), (.4, -.4, .6), (1, 0, 0), tor=(12, -48, 0, 8), body=(0, 0, 0)), K((1, 1.5, 9), (.6, -.1, 1), (1, 0, 0), tor=(10, 6, 0, 6), legs="lungeL", body=(0, 0, -3.5)),
               K((9, 2, 3), (1, -.05, -.25), (0, 0, -1), tor=(8, 48, 0, 6), legs="lungeL", body=(0, 0, -4))),
    "pick": (K((5, 10, 0), (.05, -.35, 1), (0, -1, 0), tor=(-12, 24, 0, -6), legs="tall", body=(0, .8, 1)), K((2, 4, 8.8), (0, -.75, .75), (0, 0, 1), tor=(18, -10, 0, 10), legs="lunge", body=(0, 0, -5)),
             K((1, -3, 7.5), (0, -1, .35), (0, 0, 1), tor=(32, -18, 0, 16), legs="low", body=(0, 1.5, -6))),
    "saka_age": (K((5, -7, 1), (.3, -.6, -.7), tor=(28, 26, 0, 14), legs="low", body=(0, .5, 1)), K((2, -1, 8.6), (.5, -.75, .3), (0, 0, 1), tor=(10, -6, 0, 6), legs="ready", body=(0, 0, -3)),
                 K((0, 11, 3), (.55, .3, .75), (0, 1, .2), tor=(-14, -22, 0, -8), legs="tall", body=(0, 2.5, -3))),
    # the fist itself, with something along the forearm (tonfa, claws)
    "jab": (K((5, 1, 1), "arm", tor=(8, 26, 0, 8), body=(0, 0, .5)), K((1, 2.5, 10.5), "arm", tor=(12, -26, 0, 6), legs="lunge", body=(0, 0, -3)),
            K((1, 2.5, 10.2), "arm", tor=(12, -28, 0, 6), legs="lunge", body=(0, 0, -3))),
    "elbow": (K((3, 0, 2), "arm", tor=(8, 44, 0, 8), body=(0, 0, .5)), K((-3, 3, 6), "arm", tor=(12, -34, 0, 6), legs="lunge", body=(0, 0, -5)),
              K((-5, 3, 4), "arm", tor=(12, -58, 0, 6), legs="lunge", body=(0, 0, -5.5))),
    "out": (K((6, 3, 0), "arm", tor=(6, 42, 0, 6), body=(0, 0, 1)), K((2, 2, 9.2), (.1, .05, 1), tor=(12, -14, 0, 6), legs="lunge", body=(0, 0, -3.5)),
            K((-5, 1, 6), (-.9, 0, .4), tor=(14, -46, 0, 6), legs="lunge", body=(0, 0, -4))),
    "upper": (K((4, -7, 2), "arm", tor=(26, 22, 0, 14), legs="low", body=(0, 1, 0)), K((1, 2, 8.5), "arm", tor=(6, -12, 0, 2), legs="ready", body=(0, 0, -3)),
              K((0, 10.5, 4), "arm", tor=(-14, -26, 0, -8), legs="tall", body=(0, 3, -3))),
    "hammer": (K((4, 10, 0), "arm", tor=(-14, 14, 0, -8), legs="tall", body=(0, 1, 1)), K((1.5, 4, 8.6), (0, .3, 1), tor=(16, -4, 0, 8), legs="lunge", body=(0, 0, -4)),
               K((1, -4, 7.5), (0, -.35, 1), tor=(32, -8, 0, 16), legs="low", body=(0, 1.5, -5))),
    "rake": (K((7, 9, 1), "fist", tor=(-4, 30, -6, 0), legs="wide", body=(0, .5, 1)), K((2, 3, 9.4), "fist", tor=(16, -8, 4, 10), legs="lunge", body=(0, 0, -4)),
             K((-6, -5, 5.5), "fist", tor=(30, -42, 8, 14), legs="lunge", body=(0, -1, -4.5))),
    "rake_f": (K((9, 2, 1), "fist", tor=(10, 44, 0, 10), legs="wide", body=(0, 0, 1)), K((3, 1, 9.6), "fist", tor=(16, -8, 0, 10), legs="lunge", body=(0, 0, -4)),
               K((-7, 0, 6), "fist", tor=(18, -50, 0, 12), legs="lunge", body=(0, 0, -4.5))),
    "rip": (K((4, -7, 3), "fist", tor=(30, 24, 0, 16), legs="low", body=(0, .5, .5)), K((2, 0, 9.4), "fist", tor=(10, -6, 0, 6), legs="ready", body=(0, 0, -3)),
            K((1, 11, 4), "fist", tor=(-14, -20, 0, -8), legs="tall", body=(0, 3, -3))),
    "gore": (K((5, 1, -2), "fist", tor=(12, 40, 0, 10), body=(0, 0, 2)), K((1.5, 2.5, 10.4), "fist", tor=(20, -26, 0, 10), legs="lunge", body=(0, 0, -7)),
             K((1.5, 2.5, 10.4), "fist", tor=(20, -30, 0, 10), legs="lunge", body=(0, 0, -7.5))),
    # the butt of it, a shove with the shaft held across, a flat push
    "butt": (K((4, 2, 1), (.3, .6, -.75), tor=(4, 34, 0, 4), body=(0, 0, 1.5)), K((2, 2, 9), (.2, .55, -.8), tor=(14, -16, 0, 6), legs="lunge", body=(0, 0, -5)),
             K((1.5, 2, 9.4), (.2, .5, -.85), tor=(15, -22, 0, 6), legs="lunge", body=(0, 0, -5.5))),
    "ram": (K((4, -1, 3), (.95, .3, 0), (0, 0, 1), tor=(10, 8, 0, 6), legs="wide", body=(0, 0, 1.5)), K((4, 2, 8.6), (.98, .2, 0), (0, 0, 1), tor=(14, 0, 0, 6), legs="lunge", body=(0, 0, -6)),
            K((4, 2, 8.8), (.98, .2, 0), (0, 0, 1), tor=(15, 0, 0, 6), legs="lunge", body=(0, 0, -6.6))),
}


def turned(stroke, sign=-1):
    """A stroke thrown out of a full turn of the body."""
    w, c, f = STROKES[stroke]
    return [(.0, K(turn=Z).over(w)), (1., K(turn=(0, sign * 200, 0)).over(c)), (2., K(turn=(0, sign * 345, 0)).over(f)), (3., K(turn=(0, sign * 360, 0)).over(f))]


# ---------------------------------------------------------------- arts
HAND = ((-5, 1, 6),)       # a free hand up in front
BACK = ((-8.5, -3, -1),)   # and thrown back as the other strikes
HIP = ((-5.2, -7, 1.5),)   # on the sheath


class Art:
    """stance: the neutral key; grip: the off hand on the same grip (px toward the tip) or None; body: how much of the
    body goes into a blow; far: how far ahead the fists go."""

    def __init__(self, stance, guard, grip=None, free=(HAND, BACK, BACK), body=1., far=1., kinds=(), period=30, sink=0):
        self.stance, self.guard, self.grip, self.free, self.body, self.far, self.kinds, self.period, self.sink = \
            stance, guard, grip, free, body, far, kinds, period, sink
        base = K((3, -2, 6), (0, .7, .7), (0, -.7, .7), (8, 10, 0, 6), "ready", Z, Z, grip if grip is not None else (free[0] if free else None))
        self.stance = stance.over(base)
        self.guard = guard.over(self.stance)


def st(h, tip, edge=(0, -1, 0), tor=(8, 12, 0, 6), legs="ready", body=Z, **kw):
    return K(h, tip, edge, tor, legs, body, Z, **kw)


def pair(k):
    """Both hands the same way."""
    k.off = flip(k)
    return k


ARTS = {
    # one hand
    "kunai": Art(st((3.5, 1, 6.5), (-.5, -.1, .85), (-.4, 0, -1), (16, -18, 0, 10)), st((0, 4, 7), (-1, .35, .15), (0, 0, 1), (4, -8, 0, 4), off=((-2, 1, 6),)),
                 kinds=("aggressive", "defensive", "low"), period=20),
    "sword": Art(st((4.5, -3, 5), (-.25, .3, 1), (0, -1, .3), (12, 22, 0, 6), off=HIP), st((3, 5, 6.5), (-1, .35, .1), (0, .5, 1), (2, -6, 0, 2), off=((-4, 2, 5.5),)),
                 free=(HIP, HIP, HIP), kinds=("aggressive", "defensive"), period=28),
    "tanto": Art(st((3.5, 1.5, 6), (.55, -.6, -.3), (0, 0, 1), (20, -20, 0, 12)), st((1, 4, 7), (.15, -1, .1), (0, 0, 1), (8, -8, 0, 6), off=((-2.5, 3, 5),)),
                 kinds=("aggressive", "defensive", "low"), period=20),
    # two hands
    "katana": Art(st((1.2, -3, 6), (-.05, .55, 1), (0, -1, .4), (6, 12, 0, 4)), st((3.5, 5, 6), (-1, .5, .1), (.2, .6, 1), (0, -4, 0, 0)), grip=-3.6, kinds=("aggressive", "defensive"), period=34),
    "greatsword": Art(st((5.5, -4, -.5), (.45, -.32, -1), (0, -1, 0), (14, 34, 0, 8), "wide"), st((3.2, 3, 6), (-.85, -.6, .3), (0, 0, 1), (8, 10, 0, 6), "wide"),
                      grip=-5, body=1.25, kinds=("aggressive", "defensive"), period=42),
    "spear": Art(st((3.5, -1.5, 5), (-.35, .12, 1), tor=(10, 30, 0, 6), legs="readyL"), st((3, 2, 6), (-.75, .8, .15), tor=(4, 14, 0, 4)), grip=-8, kinds=("aggressive", "defensive", "low"), period=32),
    "staff": Art(st((4, 0, 5), (-.65, .7, .55), tor=(8, 20, 0, 4), legs="ready"), st((3.2, 1.5, 6), (-.9, .55, 0), tor=(6, 0, 0, 4)), grip=-8.5, kinds=("aggressive", "defensive", "low"), period=32),
    "scythe": Art(st((4, 1, 4.5), (.15, .95, -.35), (-1, .1, .3), (14, 24, 0, 8), "wide"), st((4, 2, 6), (-.45, .9, .1), (-1, 0, .6), (6, 4, 0, 4), "wide"), grip=-8.5, body=1.15, period=38),
    "hammer": Art(st((4, -1, 3), (.5, .6, -.75), (0, -.3, 1), (14, 26, 0, 8), "wide"), st((3.5, 3, 6), (-.8, .55, .1), (0, 0, 1), (6, 4, 0, 4), "wide"), grip=-5.5, body=1.25, period=40),
    "shark": Art(st((5, 4, 1), (.3, .55, -1), (0, -1, 0), (16, 26, 0, 10), "wide"), st((3.2, 3, 6), (-.9, .15, .25), (0, 0, 1), (6, 6, 0, 4), "wide"), grip=-5, body=1.25, period=42),
    "greatfan": Art(st((4.5, -3, 2), (.35, .75, -.55), (0, 0, 1), (8, 28, 0, 4), "wide"), st((3, 2, 6.5), (-.2, 1, .1), (0, 0, 1), (4, 0, 0, 2), "wide"), grip=-5, body=1.2, period=40),
    # one in each hand
    "twin": Art(pair(st((5, -1, 5.5), (-.25, .35, 1), (0, -1, .3), (14, 10, 0, 8))), pair(st((.8, 5, 7), (-.75, .75, .05), (0, 0, 1), (2, 0, 0, 2))), free=None, period=24),
    "sai": Art(pair(st((4.5, 1, 6.5), (-.1, .45, .9), tor=(14, 14, 0, 8))), pair(st((1.5, 5, 7), (-.6, .8, .1), (0, 0, 1), (4, 0, 0, 4))), free=None, period=22),
    "tonfa": Art(pair(st((4, 2.5, 6), "arm", tor=(14, 14, 0, 10))), pair(st((2, 5.5, 6), "arm", tor=(10, 0, 0, 10))), free=None, kinds=("aggressive", "defensive", "low"), period=16),
    "claws": Art(pair(st((6, 0, 6.5), "fist", tor=(28, 4, 0, 18), legs="horse")), pair(st((1.2, 4, 6.5), "fist", tor=(16, 0, 0, 14), legs="wide")), free=None,
                 kinds=("aggressive", "defensive", "low"), period=18),
    # the sickle in one hand, the weight in the other
    "chain": Art(st((5, 4, 4), (-.4, .75, .5), (-1, 0, .3), (12, 26, 0, 8), "wide", off=((-6, 1, 5),)), st((2, 5, 6.5), (-1, .3, .1), (0, 0, 1), (4, 0, 0, 4), off=((-5, 2, 6),)),
                 free=(((-7, 6, 2),), ((-2, 2, 9),), ((-6, -3, 4),)), period=22),
    "fan": Art(st((4, 3, 7), (-.5, .85, .3), (0, 0, 1), (4, -22, 0, 2), off=BACK), st((1, 4, 7.5), (-.35, 1, .1), (0, 0, 1), (0, -10, 0, 0), off=BACK), kinds=("aggressive", "defensive"), period=36),
}
# the weapon styles somebody teaches: another stance in the same hands
ARTS["blade_iai"] = Art(st((-3.5, -5, 3.5), (-.35, -.3, -1), (-1, .2, 0), (14, -30, 0, 10), "low", (0, 2.5, 0), off=HIP), ARTS["katana"].guard, free=(HIP, HIP, HIP), kinds=("aggressive", "defensive"), period=44)
ARTS["blade_dance"] = Art(st((6, 6, 2), (.2, .8, -.55), (0, 0, 1), (0, 24, 0, 0), "tall", off=((-6, 2, 6),)), ARTS["sword"].guard, free=(HAND, BACK, BACK), kinds=("aggressive", "air"), period=26)
ARTS["spear_dance"] = Art(st((4, 3, 2), (-.3, -.35, 1), tor=(6, 34, 0, 4), legs="tall"), ARTS["spear"].guard, grip=-8, kinds=("aggressive", "air"), period=26)
ARTS["staff_wall"] = Art(st((3.4, 0, 6), (-.25, 1, .1), tor=(6, 6, 0, 4), legs="horse"), ARTS["staff"].guard, grip=-8.5, kinds=("aggressive", "defensive"), period=40)
ARTS["sheath"] = ARTS["katana"]

# ---------------------------------------------------------------- which stroke each move is
# "stroke" [+left stroke: "a|b" together, "a>b" the left one a beat later], options: c a string's later blow (it starts
# from its own wind-up), spin, spin+ (the other way), jump, deep (more body), one (one hand on a two-handed grip)
BLOWS = {
    "kunai": {"slash": "yoko", "backhand": "yoko_b c", "slash_2": "kesa c", "backhand_2": "gyaku c", "finishing_stab": "tsuki c deep", "stab": "tsuki", "rising_cut": "age",
              "lunging_stab": "tsuki deep", "counter": "yoko_b"},
    "tanto": {"slash": "saka", "cut_2": "saka_b c", "cut_3": "pick c", "flurry": "saka spin c", "stab": "pick deep", "rising": "saka_age", "draw": "saka_b deep c", "shadow_step": "saka_b deep", "counter": "saka_b"},
    "sword": {"slash": "kesa", "cross": "yoko_b c", "finishing_slash": "kesa spin c", "thrust": "tsuki", "rising": "gyaku", "draw": "iai deep one c", "dash_thrust": "tsuki deep", "counter": "yoko_b"},
    "katana": {"slash": "kesa", "cut_2": "gyaku c", "finisher": "men c deep", "iaido": "iai deep one", "thrust": "tsuki", "rising": "gyaku_b", "dash_cut": "yoko deep", "counter": "yoko_b",
               "draw": "iai deep one c", "draw_2": "kesa c"},
    "greatsword": {"sweep": "yoko deep", "return_sweep": "yoko_b deep c", "spin": "yoko spin deep c", "cleave": "men deep", "rising": "gyaku_b deep", "charge": "tsuki deep", "counter": "yoko_b deep",
                   "drop": "otoshi jump deep", "ram": "butt deep", "drag": "gyaku deep c"},
    "tonfa": {"jab_l": "|jab", "jab_r": "jab c", "hook_l": "|elbow c", "hammer": "hammer|hammer c", "spin_strike": "out>out", "uppercut": "upper", "rush": "jab>jab deep", "counter": "elbow",
              "whirl": "out|out spin c"},
    "spear": {"thrust": "tsuki", "thrust_2": "tsuki c", "lunge_thrust": "tsuki deep c", "sweep": "yoko", "vault": "age", "charge": "tsuki deep", "counter": "yoko_b", "return": "yoko_b c", "nail": "otoshi jump"},
    "staff": {"sweep": "yoko", "return_sweep": "yoko_b c", "spin": "yoko spin c", "thrust": "tsuki", "overhead": "men deep", "rising_sweep": "gyaku", "lunging_thrust": "tsuki deep", "counter": "yoko_b", "butt": "butt c"},
    "claws": {"rake": "rake", "rake_back": "|rake c", "rake_3": "rake_f c", "shred": "rake|rake c deep", "maul": "rake_f|rake_f", "rising": "rip|rip", "pounce": "gore|gore jump deep", "counter": "rake_f"},
    "fan": {"snap": "yoko", "snap_back": "yoko_b c", "flourish": "yoko spin c", "gust": "gyaku_b deep", "rising": "age", "glide": "yoko deep", "counter": "yoko_b"},
    "scythe": {"reap": "yoko", "reap_back": "yoko_b c", "hook": "gyaku c", "harvest": "yoko spin deep c", "fell": "men deep", "rising": "gyaku_b", "dash": "yoko deep", "counter": "yoko_b"},
    "chain": {"lash": "kesa", "lash_2": "yoko_b c", "sickle": "kesa c", "whirl": "yoko spin", "drag": "gyaku deep", "slam": "men deep c", "rising": "age", "dash": "tsuki deep", "counter": "yoko_b"},
    "sai": {"poke": "tsuki", "poke_l": "|tsuki c", "cross": "kesa|kesa c", "twist": "gyaku|gyaku c deep", "spin": "yoko>yoko_b spin c", "rising": "age|age", "dash": "tsuki|tsuki deep", "counter": "yoko_b"},
    "greatfan": {"sweep": "yoko deep", "sweep_back": "yoko_b deep c", "gust": "gyaku_b deep", "smash": "men deep c", "whirlwind": "yoko spin deep c", "rising": "age deep", "dash": "yoko deep", "counter": "yoko_b"},
    "twin": {"cut": "kesa", "cut_l": "|kesa c", "cross": "kesa|kesa c", "scissor": "yoko|yoko c deep", "whirl": "yoko>yoko_b spin c", "thrust": "tsuki|tsuki deep", "rising": "age>age", "dash": "yoko>yoko deep",
             "counter": "yoko_b"},
    "hammer": {"chop": "kesa deep", "chop_back": "kesa_b deep c", "split": "men deep", "drive": "otoshi jump deep c", "spin": "yoko spin deep c", "rising": "gyaku_b deep", "dash": "butt deep", "counter": "yoko_b"},
    "shark": {"shave": "yoko deep", "shave_back": "yoko_b deep c", "maul": "men deep", "grind": "tsuki deep c", "spin": "yoko spin deep c", "rising": "gyaku deep", "dash": "kesa deep", "counter": "yoko_b deep"},
    "sheath": {"bash": "tsuki|kesa", "cross": "kesa|yoko c", "sweep": "gyaku|yoko_b c", "finish": "iai deep c one"},
    "blade_iai": {"draw_cut": "iai", "return_cut": "kesa c", "flash_draw": "iai deep", "iai_thrust": "tsuki c", "rising_draw": "iai_age", "dash_draw": "iai deep", "whirl_cut": "iai spin+", "sheathing_cut": "men c",
                  "iai_counter": "yoko_b"},
    "blade_dance": {"dance_cut": "yoko", "dance_spin": "kesa spin c", "dance_whirlwind": "yoko spin c", "dance_crescent": "otoshi jump", "dance_lunge": "tsuki deep", "dance_rising": "gyaku", "dance_flip_cut": "age jump",
                    "dance_counter": "yoko_b"},
    "spear_dance": {"dance_thrust": "tsuki", "double_thrust": "tsuki c", "skewer": "tsuki deep c", "dance_whirl": "yoko spin c", "spin_cut": "yoko_b spin+", "dance_vault": "age", "dance_lunge": "tsuki deep",
                    "retreat_thrust": "tsuki", "dance_counter": "yoko_b"},
    "staff_wall": {"wall_sweep": "yoko", "wall_return": "yoko_b c", "wall_thrust": "tsuki", "wall_ward": "ram", "wall_ram": "ram deep", "wall_crash": "men deep", "wall_spin": "yoko spin c", "wall_vault_kick": "age jump",
                   "wall_counter": "yoko_b"},
}


def blow(art, spec):
    """The keys of one blow: [(phase 0 wind-up, 1 contact, 2 follow, 3 rest, key)]."""
    a = ARTS[art]
    parts = spec.split()
    what, opts = parts[0], set(parts[1:])
    lag = ">" in what
    right, _, leftS = what.replace(">", "|").partition("|")
    amp = a.body * (1.2 if "deep" in opts else 1.)
    keys = []
    idle = a.stance
    for phase in range(3):
        k = STROKES[right][phase] if right else K(idle.h, idle.tip, idle.edge, STROKES[leftS][phase].tor and None)
        k = K().over(k)
        k.off = ""
        lead = STROKES[right or leftS][phase]
        tor = lead.tor if right else tuple(v * s for v, s in zip(lead.tor, (1, -1, -1, 1)))
        k.tor = (tor[0] * (.6 + .4 * amp), max(-78, min(78, tor[1] * amp)), tor[2], tor[3])
        legs = lead.legs or idle.legs
        if not right:
            legs = {"lunge": "lungeL", "lungeL": "lunge", "ready": "readyL"}.get(legs, legs)
        k.legs = legs
        b = lead.body or Z
        k.body = (b[0], b[1], b[2] * amp * (1.5 if "deep" in opts and phase else 1.))
        k.turn = Z
        if "jump" in opts and phase == 0:
            k.legs, k.body = "air", (0, 3, -1)
        if "spin" in opts or "spin+" in opts:
            s = 1 if "spin+" in opts else -1
            k.turn = (0, s * (0, 210, 345)[phase], 0)
        if leftS:
            p = max(0, phase - 1) if lag else phase
            if lag and phase == 2:
                p = 2
            m = STROKES[leftS][p]
            k.off = flip(m)
        elif a.grip is not None and "one" not in opts:
            k.off = a.grip
        elif a.free is None:
            k.off = idle.off
        else:
            k.off = (HIP if "one" in opts else a.free[phase])
        k = k.over(idle)
        if art == "tonfa":  # swung out, it is the long end that strikes
            back = lambda v: v if v is None or isinstance(v, str) else tuple(-x for x in v)
            k.tip = back(k.tip)
            if isinstance(k.off, tuple) and len(k.off) > 1:
                k.off = (k.off[0], back(k.off[1])) + tuple(k.off[2:])
        keys.append(k)
    if art == "sheath":  # the sheath in the left hand strikes with it
        for k in keys:
            if not isinstance(k.off, tuple) or len(k.off) < 2:
                k.off = ((-5, -6, 2), (-.2, -.4, -1), (0, -1, 0))
    return keys, opts


def write_blow(art, name):
    data = json.load(open(os.path.join(MOVES, art, name + ".json")))
    t = data["timing"]
    w, a, r = t["windup"], t["active"], t["recovery"]
    keys, opts = blow(art, BLOWS[art][name])
    idle = ARTS[art].stance
    if art == "sheath":
        idle = K(off=((-5, -6, 2), (-.2, -.4, -1), (0, -1, 0))).over(idle)
    total = w + a + r
    m = Move(data["animation"].split(":")[1], total)
    m.strike, m.hold = w, a
    m.exact = (max(0, w - 2.5), w + a + 1.5)
    W, C, F = keys
    spin = W.turn != F.turn
    end = K(turn=(0, 360 if F.turn[1] > 0 else -360, 0) if spin else Z).over(idle)
    end.off, end.edge = idle.off, idle.edge
    start = K().over(idle)
    start.off = idle.off
    if "c" in opts and (w < 3 or name == "draw"):
        start = K().over(W)
        start.off = W.off
    m.key(0, start)
    if w >= 2:
        up = max(1., w * .5)
        m.key(up, W, "out")
        if w - up > 2.2:  # a heavy one gathers itself, deeper by the tick
            deep = K(h=tuple(x * 1.04 for x in W.h), tor=(W.tor[0], W.tor[1] * 1.12, W.tor[2], W.tor[3] * 1.2), body=(W.body[0], W.body[1] - .5, W.body[2] + .6)).over(W)
            deep.off, deep.edge = W.off, W.edge
            m.key(w - 1.4, deep, "io")
    m.key(w, C, "in")
    m.key(w + a, F, "out")
    lag = K(h=tuple(x * .97 for x in F.h), tor=(F.tor[0] * .92, F.tor[1] * .95, F.tor[2], F.tor[3]), turn=end.turn if spin else F.turn).over(F)
    lag.off, lag.edge = F.off, F.edge
    m.key(w + a + max(1., r * (.45 if ARTS[art].body > 1.1 else .3)), lag, "io")
    m.key(total, end, "io")
    m.write()


def stance_of(art, kind=None):
    s = ARTS[art].stance
    k = K().over(s)
    if kind == "aggressive":
        k.tor, k.body, k.h = (s.tor[0] + 10, s.tor[1], s.tor[2], s.tor[3] + 5), (0, -.8, -2), (s.h[0], s.h[1], s.h[2] + 1)
        k.legs = "lunge" if s.legs.startswith("ready") else s.legs
    elif kind == "defensive":
        g = ARTS[art].guard
        mid = lambda a, b: a if isinstance(a, str) or isinstance(b, str) else tuple((x + y) / 2 for x, y in zip(a, b))
        k.h, k.tip, k.tor, k.body = mid(s.h, g.h), mid(s.tip, g.tip), (s.tor[0] - 8, s.tor[1], s.tor[2], s.tor[3]), (0, 0, 1.5)
        if isinstance(s.off, tuple) and len(s.off) > 1:
            k.off = flip(k)
    elif kind == "low":
        k.legs, k.tor = "low", (s.tor[0] + 8, s.tor[1], s.tor[2], s.tor[3] + 6)
    elif kind == "air":
        k.legs = "air"
        k.body = (0, -7, 0)
    return k


def write_stance(art, kind=None):
    p = ARTS[art].period
    a = stance_of(art, kind)
    b = K(h=(a.h[0], a.h[1] + .45, a.h[2] - .25), tor=(a.tor[0] + 2, a.tor[1], a.tor[2], a.tor[3] + 2), body=(a.body[0], a.body[1] - .35, a.body[2])).over(a)
    b.off, b.edge = a.off, a.edge
    m = Move("stance_" + art + ("_" + kind if kind else ""), p, loop=True)
    m.key(0, a).key(p / 2, b).key(p, a).write()


def write_guard(art):
    g = ARTS[art].guard
    Move("guard_" + art, 20, loop=True).key(0, g).key(10, K(body=(0, -.2, 0)).over(g)).key(20, g).write()


def jobs():
    out = []
    for art in ARTS:
        if art != "sheath":
            out.append((write_stance, (art,), "stance_" + art))
            out += [(write_stance, (art, kind), "stance_%s_%s" % (art, kind)) for kind in ARTS[art].kinds]
            out.append((write_guard, (art,), "guard_" + art))
        out += [(write_blow, (art, name), art + "_" + name) for name in BLOWS.get(art, {})]
    return out


def run(job):
    try:
        job[0](*job[1])
    except Exception as e:  # say which one
        raise RuntimeError("%s: %r" % (job[2], e)) from e
    return 1


if __name__ == "__main__":
    word = sys.argv[1] if len(sys.argv) > 1 else ""
    todo = [j for j in jobs() if word in j[2]]
    with Pool() as pool:
        print("wrote", sum(pool.map(run, todo)), "animations")
