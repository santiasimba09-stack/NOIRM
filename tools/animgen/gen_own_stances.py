"""How you stand before you learnt a style: the stances picked in the character creator (PlayerLook.Slot.STANCE, "by the book" is the
basic style's own). Run from the repo's root:

    python3 tools/animgen/gen_own_stances.py

Writes assets/noirm/player_animation/stance_own_<id>[_aggressive|_defensive|_low|_air].json. Looks only: no move reads them.
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from motion import P, stance_set  # noqa: E402

KINDS = ("aggressive", "defensive", "low", "air")
LOW = dict(pos=(0, -1.6, 0))
OWN = {}

# hands low: nothing to see, everything ready
OWN["loose"] = (P(torso=(6, 22, 0, 4), head=(0, 0, 0), left_arm=(-16, 0, -13, 30), right_arm=(4, 0, 14, 36),
                  left_leg=(-20, 0, -8, 26), right_leg=(20, 0, 12, 24), body=dict(pos=(0, -0.8, 0))),
                44, dict(torso=(2, 0, 0, 2), right_arm=(-3, 0, 2, 5), left_arm=(-3, 0, -2, 5)), "left")
# one hand behind the back, the other open towards you
OWN["hidden"] = (P(torso=(-2, 34, 0, 0), left_arm=(-74, -8, 0, 34), right_arm=(38, -42, 0, 74),
                   left_leg=(-18, 0, -4, 20), right_leg=(16, 0, 12, 18), body=dict(pos=(0, -0.5, 0))),
                 48, dict(torso=(1, 0, 0, 1), left_arm=(-3, 0, 0, 6)), "left")
# wide and low: a gate
OWN["wide"] = (P(torso=(20, 8, 0, 10), left_arm=(-46, -16, -20, 74), right_arm=(-36, 16, 24, 84),
                 left_leg=(-34, -20, -26, 62), right_leg=(-20, 20, 28, 56), body=dict(pos=(0, -3.6, 0))),
               40, dict(torso=(3, 0, 0, 2), body=dict(pos=(0, -0.4, 0)), right_arm=(-3, 0, 0, 5), left_arm=(-3, 0, 0, 5)), "left")
# side on: the smallest target, the lead hand as far out as it goes
OWN["side"] = (P(torso=(2, 66, 0, 2), left_arm=(-78, -44, 0, 26), right_arm=(-34, -10, 6, 122),
                 left_leg=(-24, 0, -10, 22), right_leg=(26, 0, 16, 40), body=dict(pos=(0, -1.4, 0.8))),
               30, dict(torso=(1, 2, 0, 1), left_arm=(-3, 0, 0, 6), body=dict(pos=(0, -0.3, 0))), "left")
# arms crossed, until it starts
OWN["folded"] = (P(torso=(-5, 6, 0, -3), head=(4, 0, 0), left_arm=(-46, 34, 0, 92), right_arm=(-54, -34, 0, 96),
                   left_leg=(-6, 0, -9, 6), right_leg=(5, 0, 9, 5), body=dict(pos=(0, 0, 0))),
                 56, dict(torso=(-1, 0, 0, -1), head=(1, 0, 0), right_arm=(-2, 0, 0, 0), left_arm=(-2, 0, 0, 0)), "left")
# ...and then they are not
READY = P(torso=(10, 28, 0, 6), left_arm=(-62, 0, 0, 84), right_arm=(-44, -20, 5, 112), left_leg=(-24, 0, -9, 34), right_leg=(22, 0, 14, 30), body=LOW)

if __name__ == "__main__":
    n = 0
    for name, (pose, period, breathe, lead) in OWN.items():
        anims = stance_set("own_" + name, pose, period, breathe, KINDS, lead)
        if name == "folded":
            anims = anims[:1] + stance_set("own_" + name, READY, 34, dict(torso=(2, 0, 0, 2), right_arm=(-3, 0, 0, 4), left_arm=(-3, 0, 0, -4)), KINDS, lead)[1:]
        for a in anims:
            a.write()
            n += 1
    print(n, "animations")
