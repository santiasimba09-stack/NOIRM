#!/usr/bin/env python3
"""The first minute of a life: one animation for each way of waking up (living/origin/Opening, client/creator/FirstSight).

Run from the repo root:  python3 tools/animgen/gen_waking.py
Every one is the whole scene from its first tick to standing; the camera's times in FirstSight follow these.
"""
import os
import sys

sys.path.insert(0, os.path.dirname(__file__))
from motion import Anim, P  # noqa: E402

STAND = P(torso=(0, 0, 0, 0), head=(0, 0, 0), right_arm=(0, 0, 4, 6), left_arm=(0, 0, -4, 6), right_leg=(0, 0, 2, 0), left_leg=(0, 0, -2, 0),
          body=dict(pos=(0, 0, 0)))
S = "easeInOutSine"

# ---------------------------------------------------------------- on the edge, legs over it
ledge = Anim("wake_ledge", 175)
OVER = STAND(torso=(-6, 0, 0, 8), head=(10, 0, 0), right_arm=(24, 0, 16, 0), left_arm=(24, 0, -16, 0),
             right_leg=(-88, 6, 4, 78), left_leg=(-88, -6, -4, 66), body=dict(pos=(0, -10.4, 0)))
ledge.key(0, OVER)
for i in range(1, 6):
    k = 1 if i % 2 else -1
    # the feet swing over nothing
    ledge.key(i * 24, OVER.add(torso=(k, 0, 0, k), right_leg=(0, 0, 0, 14 * k), left_leg=(0, 0, 0, -13 * k), head=(-6, 0, 0)), S)
ledge.key(134, OVER.add(torso=(22, 0, 0, 8), right_arm=(-8, 0, 8, 10), left_arm=(-8, 0, -8, 10)), S)
ledge.key(148, STAND(torso=(34, 0, 0, 14), head=(-10, 0, 0), right_arm=(-24, 0, 8, 20), left_arm=(-44, 0, -6, 12), right_leg=(-66, 0, 6, 96), left_leg=(2, 0, -6, 78),
                     body=dict(pos=(0, -4.6, 0))), S)
ledge.key(162, STAND(torso=(6, 0, 0, 4)), S)
ledge.key(175, STAND, S)

# ---------------------------------------------------------------- standing before all of it
look = Anim("wake_horizon", 230)
PROUD = STAND(torso=(-3, 0, 0, -1), right_arm=(4, 0, 9, 12), left_arm=(4, 0, -9, 12), right_leg=(5, 0, 7, 2), left_leg=(-7, 0, -6, 4))
SHADE = PROUD(torso=(1, -6, 0, 1), head=(-2, 6, 0), right_arm=(-126, -34, 0, 96))
look.key(0, PROUD)
look.key(34, PROUD.add(torso=(-2, 0, 0, -1), right_arm=(0, 0, 2, 3), left_arm=(0, 0, -2, 3)), S)
look.key(66, PROUD, S)
look.key(84, SHADE, S)
look.key(118, SHADE.add(torso=(0, 14, 0, 0), head=(0, 10, 0)), S)
look.key(146, SHADE.add(torso=(0, -8, 0, 0), head=(0, -10, 0)), S)
look.key(166, PROUD.add(torso=(-3, 0, 0, -2)), S)
look.key(200, STAND, S)
look.key(230, STAND, S)

# ---------------------------------------------------------------- on your back in the grass
grass = Anim("wake_grass", 215)
FLAT = STAND(torso=(0, 0, 0, 0), head=(16, 0, 0), right_arm=(-168, 0, 28, 104), left_arm=(-14, 0, -34, 20), right_leg=(-52, 0, 4, 92), left_leg=(-4, 0, -10, 6),
             body=dict(rot=(-88, 0, 0), pos=(0, -6.4, 12)))
grass.key(0, FLAT)
grass.key(40, FLAT.add(torso=(0, 0, 0, 2), left_arm=(-4, 0, 0, 0)), S)
grass.key(80, FLAT, S)
grass.key(108, FLAT.add(torso=(0, 0, 0, 2)), S)
SEAT = STAND(torso=(18, 0, 0, 16), head=(-4, 0, 0), right_arm=(30, 0, 18, 4), left_arm=(-52, 0, -4, 24), right_leg=(-104, 6, 6, 96), left_leg=(-88, -8, -6, 30),
             body=dict(pos=(0, -10.2, 0)))
grass.key(134, SEAT, S)
grass.key(160, SEAT.add(torso=(-6, 0, 0, -4), head=(-4, 0, 0)), S)
grass.key(184, STAND(torso=(34, 0, 0, 14), head=(-8, 0, 0), right_arm=(-20, 0, 8, 26), left_arm=(-46, 0, -6, 12), right_leg=(-62, 0, 6, 92), left_leg=(6, 0, -6, 72),
                     body=dict(pos=(0, -4.4, 0))), S)
grass.key(200, STAND(torso=(5, 0, 0, 3)), S)
grass.key(215, STAND, S)

# ---------------------------------------------------------------- by last night's fire
fire = Anim("wake_fire", 250)
WARM = STAND(torso=(26, 0, 0, 22), head=(4, 0, 0), right_arm=(-66, -12, 0, 22), left_arm=(-66, 12, 0, 22), right_leg=(-112, 8, 6, 118), left_leg=(-112, -8, -6, 118),
             body=dict(pos=(0, -10.4, 0)))
HUG = WARM(torso=(20, 0, 0, 26), head=(-4, 0, 0), right_arm=(-62, -34, 0, 44), left_arm=(-62, 34, 0, 44))
fire.key(0, WARM)
fire.key(18, WARM.add(right_arm=(-3, 0, 0, 5), left_arm=(3, 0, 0, -4)), S)
fire.key(36, WARM.add(right_arm=(3, 0, 0, -4), left_arm=(-3, 0, 0, 5)), S)
fire.key(56, WARM, S)
fire.key(82, HUG, S)
fire.key(120, HUG.add(torso=(-3, 0, 0, -2), head=(-6, 0, 0)), S)
fire.key(152, HUG.add(torso=(-2, 0, 0, -2), head=(-10, 0, 0)), S)
fire.key(178, STAND(torso=(36, 0, 0, 14), head=(-12, 0, 0), right_arm=(-30, 0, 8, 26), left_arm=(-52, 0, -6, 12), right_leg=(-68, 0, 6, 96), left_leg=(4, 0, -6, 78),
                    body=dict(pos=(0, -4.6, 0))), S)
fire.key(196, STAND(torso=(-5, 0, 0, -3)), S)
fire.key(214, STAND, S)
fire.key(250, STAND, S)

if __name__ == "__main__":
    for anim in (ledge, look, grass, fire):
        anim.write()
        print("wrote", anim.name)
