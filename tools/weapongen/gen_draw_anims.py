#!/usr/bin/env python3
"""Weapons drawn from where they hang, and put back (client/wear/Drawing): python3 tools/weapongen/gen_draw_anims.py

The weapon changes places (body to hand, hand to body) at the "grab" key: 45% of a draw, 65% of putting away, as Drawing has it.
"""
import os
import sys

sys.path.insert(0, os.path.join(os.path.dirname(__file__), "..", "animgen"))
from motion import Anim, P, reach_for  # noqa: E402


def to(torso, side, target, roll=0.0):
    x, y, b, _ = reach_for(torso[:3], torso[3], side, target, roll)
    return x, y, roll, b


REST = P(torso=(0, 0, 0, 0), right_arm=(0, 0, 2, 4), left_arm=(0, 0, -2, 4))
READY = P(torso=(6, -8, 0, 4), right_arm=(-48, 4, 4, 38), left_arm=(-14, 0, -8, 22))


def hip(name, right_hip=False):
    """Across the belly to the handle; the other hand steadies the sheath, the thumb on its guard."""
    s = -1 if right_hip else 1
    turn = (10, 6 if right_hip else 26, 0, 6)
    grab = P(torso=turn, right_arm=to(turn, "right_arm", (4.6 * s, 11.0, -5.0), 0), left_arm=(-8, 0, -10, 30) if right_hip else to(turn, "left_arm", (5.6, 12.0, -2.5), 0))
    out = P(torso=(4, -34, 0, 2), right_arm=(-92, 34, 8, 4), left_arm=(12, 0, -20, 34))
    a = Anim("draw_" + name, 7)
    a.key(0, REST).key(2.6, grab, "easeOutQuad", hold=.6).snapkey(4.4, out, hold=.6, strike=False).key(7, READY, "easeInOutSine")
    a.write()
    b = Anim("sheathe_" + name, 7)
    side = P(torso=(6, -14, 0, 4), right_arm=(-80, 20, 0, 20), left_arm=grab.bones["left_arm"]["rot"] + [grab.bones["left_arm"].get("bend", 0)] if False else (-10, 0, -8, 40))
    b.key(0, READY).key(1.8, side, "easeOutQuad").key(4.6, grab, "easeInOutSine", hold=.8).key(7, REST, "easeInOutSine")
    b.write()


hip("hip")
hip("hip_right", True)

# over the shoulder, one hand
grab = P(torso=(6, 14, -4, 8), right_arm=(-168, 10, 14, 112), left_arm=(-6, 0, -12, 26))
a = Anim("draw_back", 7)
a.key(0, REST).key(2.8, grab, "easeOutQuad", hold=.4).key(4.2, P(torso=(-4, 6, 0, -2), right_arm=(-162, 0, 10, 14), left_arm=(-20, 0, -18, 30)), "easeInQuad")
a.snapkey(5.4, P(torso=(12, -18, 0, 6), right_arm=(-62, -6, 0, 8), left_arm=(14, 0, -16, 26)), hold=.4, strike=False).key(7, READY, "easeInOutSine")
a.write()
b = Anim("sheathe_back", 7)
b.key(0, READY).key(2.4, P(torso=(-4, 8, 0, -2), right_arm=(-160, 4, 12, 30), left_arm=(-6, 0, -10, 24)), "easeOutQuad").key(4.6, grab, "easeInOutSine", hold=.6).key(7, REST, "easeInOutSine")
b.write()

# something as long as the fighter: both hands, the knees, the whole back
heave = P(torso=(20, 16, -6, 16), right_arm=(-166, 14, 16, 116), left_arm=(-150, 34, -4, 96), body=dict(pos=(0, -2.2, 0)), right_leg=(-20, 0, 8, 34), left_leg=(12, 0, -10, 30))
high = P(torso=(-14, 4, 0, -8), right_arm=(-172, 2, 8, 12), left_arm=(-168, 22, -2, 22), body=dict(pos=(0, .6, 0)), right_leg=(-8, 0, 6, 8), left_leg=(8, 0, -8, 6))
land = P(torso=(30, -12, 0, 16), right_arm=(-52, 6, 2, 6), left_arm=(-52, 34, -4, 26), body=dict(pos=(0, -3.2, -1)), right_leg=(-36, 0, 12, 52), left_leg=(26, 0, -16, 40))
hold = P(torso=(12, 16, 0, 8), right_arm=(-38, 22, 6, 28), left_arm=(-42, 46, -4, 42), body=dict(pos=(0, -1.8, 0)), right_leg=(-26, 0, 10, 38), left_leg=(22, 0, -14, 32))
a = Anim("draw_big", 12)
a.key(0, REST).key(4.6, heave, "easeOutQuad", hold=.8).key(7.4, high, "easeInQuad").snapkey(8.8, land, hold=1.2, strike=False).key(12, hold, "easeInOutSine")
a.write()
b = Anim("sheathe_big", 10)
b.key(0, hold).key(3.4, high, "easeInOutSine").key(6.5, heave, "easeInQuad", hold=.8).key(10, REST, "easeInOutSine")
b.write()
print("wrote 8 drawing animations")
