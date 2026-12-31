#!/usr/bin/env python3
"""How the body casts: gathering chakra, lending it, and one way per nature of drawing a jutsu up and letting it go (jutsu/CastPoses).

Run from the repo root:  python3 tools/animgen/gen_casts.py [--sheet out.png]
draw_X: over the last seals it is drawn up in 5 ticks, then held as long as it is fed. let_go_X: the release, held, settled.
"""
import os
import sys

sys.path.insert(0, os.path.dirname(__file__))
from motion import Anim, P  # noqa: E402

S, Q, IN = "easeInOutSine", "easeOutQuad", "easeInQuad"
STAND = P(torso=(0, 0, 0, 0), head=(0, 0, 0), right_arm=(0, 0, 4, 6), left_arm=(0, 0, -4, 6), right_leg=(0, 0, 2, 0), left_leg=(0, 0, -2, 0), body=dict(pos=(0, 0, 0)))
WIDE = dict(right_leg=(-14, 0, 15, 26), left_leg=(-14, 0, -15, 26))
STEP = dict(left_leg=(-34, 0, -8, 40), right_leg=(26, 0, 12, 28))
ALL = []

# ---------------------------------------------------------------- gathering: feet planted, fists closed low, the whole body tight
fists = STAND(torso=(8, 0, 0, 6), head=(-8, 0, 0), right_arm=(-14, -16, 26, 74), left_arm=(-14, 16, -26, 74), body=dict(pos=(0, -1.9, 0)), **WIDE)
c = Anim("chakra_charge", 40, loop=True)
c.key(0, fists)
for t in range(2, 40, 2):  # trembling with it; a breath every two seconds
    k, b = (1 if t % 4 else -1), (1 if 8 < t < 28 else 0)
    c.key(t, fists.add(torso=(-3 * b, 0, 0.6 * k, 0), right_arm=(0, 0, 1.6 * k, -2 * k), left_arm=(0, 0, 1.6 * k, 2 * k), head=(-3 * b, 0, 0), body=dict(pos=(0.12 * k, 0.25 * b, 0))), "linear")
c.key(40, fists)
ALL.append(c)
open_ = STAND(torso=(-14, 0, 0, -6), head=(-24, 0, 0), right_arm=(6, 0, 52, 16), left_arm=(6, 0, -52, 16), body=dict(pos=(0, -1.0, 0)), **WIDE)
b = Anim("chakra_burst", 16)
b.key(0, fists)
b.key(2, fists.add(torso=(14, 0, 0, 8), body=dict(pos=(0, -1.2, 0))), Q)
b.snapkey(4, open_, hold=5, strike=False)
b.key(16, fists, S)
ALL.append(b)
lend = Anim("chakra_lend", 40, loop=True)
hand = STAND(torso=(12, -14, 0, 6), head=(-6, 10, 0), right_arm=(-84, 12, 0, 6), left_arm=(-30, 40, 0, 96), body=dict(pos=(0, -1.0, 0)), **STEP)
lend.key(0, hand)
lend.key(20, hand.add(torso=(2, 0, 0, 1), right_arm=(2, 0, 0, -3)), S)
lend.key(40, hand, S)
ALL.append(lend)

# ---------------------------------------------------------------- name: (drawn up, let go, held-after, ticks after the release)
SEAL = dict(right_arm=(-38, -34, 0, 78), left_arm=(-38, 34, 0, 78))
WAYS = {
    # the lungs fill until the chest stands out, back they lean, and the head is thrown forward with it, one hand at the mouth
    "fire": (STAND(torso=(-24, 0, 0, -12), head=(-26, 0, 0), right_arm=(24, -20, 22, 62), left_arm=(24, 20, -22, 62), body=dict(pos=(0, -0.6, 1.6)), **STEP),
             STAND(torso=(30, 0, 0, 16), head=(6, 0, 0), right_arm=(-112, -34, 0, 104), left_arm=(26, 0, -34, 34), body=dict(pos=(0, -2.0, -3.0)), **STEP), 9, 22),
    # drawn up from the ground with both palms, then sent
    "water": (STAND(torso=(-10, 0, 0, -4), head=(-12, 0, 0), right_arm=(-150, 0, 26, 24), left_arm=(-150, 0, -26, 24), body=dict(pos=(0, -0.4, 0.8)), **WIDE),
              STAND(torso=(22, -16, 0, 8), head=(-4, 12, 0), right_arm=(-88, 8, 0, 0), left_arm=(-58, -20, -20, 24), body=dict(pos=(0, -2.0, -2.4)), **STEP), 6, 20),
    # both hands up, then driven into the ground on one knee
    "earth": (STAND(torso=(-16, 0, 0, -8), head=(-14, 0, 0), right_arm=(-168, 0, 8, 28), left_arm=(-168, 0, -8, 28), right_leg=(-62, 0, 4, 92), left_leg=(6, 0, -6, 8), body=dict(pos=(0, 0.6, 0))),
              STAND(torso=(54, 0, 0, 26), head=(-34, 0, 0), right_arm=(-76, 0, 10, 0), left_arm=(-76, 0, -10, 0), right_leg=(-4, 0, 8, 96), left_leg=(-84, 0, -8, 92), body=dict(pos=(0, -7.2, -2))), 9, 26),
    # one arm held down by the other while it runs along it, then thrown out flat
    "lightning": (STAND(torso=(18, 34, 0, 12), head=(-10, -30, 0), right_arm=(26, 0, 24, 14), left_arm=(-34, 52, 0, 66), body=dict(pos=(0, -2.2, 0.6)), **STEP),
                  STAND(torso=(16, -38, 0, 6), head=(-6, 34, 0), right_arm=(-92, 6, 0, 0), left_arm=(30, 0, -30, 58), body=dict(pos=(0, -1.8, -3.0)), **STEP), 6, 18),
    # wound up across the body and swept open
    "wind": (STAND(torso=(6, 58, 0, 4), head=(0, -46, 0), right_arm=(-66, 74, 0, 34), left_arm=(22, 0, -26, 46), body=dict(pos=(0, -1.6, 0.6)), **STEP),
             STAND(torso=(12, -52, 0, 6), head=(-4, 44, 0), right_arm=(-84, -58, 0, 0), left_arm=(-40, -14, -34, 40), body=dict(pos=(0, -1.8, -1.6)), **STEP), 6, 18),
    # hands crossed at the chest, then opened over it
    "ice": (STAND(torso=(16, 0, 0, 12), head=(10, 0, 0), right_arm=(-64, -54, 0, 74), left_arm=(-64, 54, 0, 74), body=dict(pos=(0, -1.8, 0)), **WIDE),
            STAND(torso=(-8, 0, 0, -2), head=(-6, 0, 0), right_arm=(-72, 40, 14, 6), left_arm=(-72, -40, -14, 6), body=dict(pos=(0, -1.0, -1.2)), **WIDE), 7, 20),
    # the snake seal, pressed together until the forest answers
    "wood": (STAND(torso=(18, 0, 0, 14), head=(16, 0, 0), right_arm=(-54, -40, 0, 88), left_arm=(-54, 40, 0, 88), body=dict(pos=(0, -2.8, 0)), **WIDE),
             STAND(torso=(-4, 0, 0, 0), head=(-10, 0, 0), right_arm=(-62, -38, 0, 74), left_arm=(-62, 38, 0, 74), body=dict(pos=(0, -1.4, 0)), **WIDE), 14, 28),
    # held between two palms, then the palms part
    "dust": (STAND(torso=(8, 0, 0, 6), head=(4, 0, 0), right_arm=(-60, -30, 0, 58), left_arm=(-60, 30, 0, 58), body=dict(pos=(0, -1.0, 0)), **STEP),
             STAND(torso=(10, 0, 0, 2), head=(-4, 0, 0), right_arm=(-90, 14, 0, 0), left_arm=(-90, -14, 0, 0), body=dict(pos=(0, -1.6, -2.4)), **STEP), 10, 22),
    # crouched over the seal, and something else moves
    "yin": (STAND(torso=(26, 0, 0, 16), head=(8, 0, 0), right_arm=(-46, -44, 0, 98), left_arm=(-46, 44, 0, 98), body=dict(pos=(0, -3.6, 0)), right_leg=(-50, 0, 10, 82), left_leg=(-34, 0, -10, 74)),
            STAND(torso=(16, 0, 0, 10), head=(-12, 0, 0), right_arm=(-50, -42, 0, 92), left_arm=(-50, 42, 0, 92), body=dict(pos=(0, -3.0, 0)), right_leg=(-46, 0, 10, 74), left_leg=(-30, 0, -10, 66)), 12, 26),
    # a throw from the shoulder
    "throw": (STAND(torso=(-10, 48, 0, -4), head=(4, -40, 0), right_arm=(-156, 0, 28, 62), left_arm=(-70, -20, -10, 14), body=dict(pos=(0, -0.8, 1.4)), **STEP),
              STAND(torso=(30, -42, 0, 12), head=(-14, 36, 0), right_arm=(-62, 26, 0, 6), left_arm=(30, 0, -22, 52), body=dict(pos=(0, -2.2, -3.0)), **STEP), 5, 18),
    # both arms wide, and lifted: what is out there rises
    "raise": (STAND(torso=(22, 0, 0, 14), head=(8, 0, 0), right_arm=(-8, 0, 30, 20), left_arm=(-8, 0, -30, 20), body=dict(pos=(0, -3.2, 0)), **WIDE),
              STAND(torso=(-14, 0, 0, -6), head=(-18, 0, 0), right_arm=(-124, 0, 40, 22), left_arm=(-124, 0, -40, 22), body=dict(pos=(0, 0, 0)), **WIDE), 10, 26),
    # one hand to the sky, and down with it
    "heaven": (STAND(torso=(-14, 20, 0, -8), head=(-34, -14, 0), right_arm=(-176, 0, 6, 0), left_arm=(16, 0, -22, 34), body=dict(pos=(0, 0.2, 0.6)), **STEP),
               STAND(torso=(34, -20, 0, 18), head=(-22, 16, 0), right_arm=(-70, 0, 0, 0), left_arm=(34, 0, -34, 40), body=dict(pos=(0, -2.8, -2.0)), **STEP), 10, 24),
    # both palms out
    "palms": (STAND(torso=(-12, 0, 0, -6), head=(-4, 0, 0), right_arm=(-30, -14, 0, 116), left_arm=(-30, 14, 0, 116), body=dict(pos=(0, -1.0, 1.0)), **STEP),
              STAND(torso=(22, 0, 0, 8), head=(-8, 0, 0), right_arm=(-94, 5, 0, 0), left_arm=(-94, -5, 0, 0), body=dict(pos=(0, -1.8, -2.8)), **STEP), 6, 18),
}
for name, (up, out, hold, after) in WAYS.items():
    a = Anim("draw_" + name, 120)
    a.key(0, STAND(torso=(-2, 0, 0, 0), head=(-4, 0, 0), left_leg=(-8, 0, -4, 14), right_leg=(8, 0, 6, 12), **SEAL))
    a.key(4.6, up, Q)
    for t in range(6, 120, 3):  # held, trembling more the longer it is held
        k = (1 if t % 2 else -1) * min(2, 0.5 + t / 40)
        a.key(t, up.add(torso=(0, 0, 0.5 * k, 0), right_arm=(0, 0, 1.4 * k, 0), left_arm=(0, 0, 1.4 * k, 0), body=dict(pos=(0.08 * k, 0, 0))), "linear")
    a.key(120, up)
    ALL.append(a)
    g = Anim("let_go_" + name, after + 1)
    g.key(0, up)
    g.snapkey(1.4, out, hold=hold, strike=False)
    g.key(after + 1, STAND, S)
    ALL.append(g)

if __name__ == "__main__":
    for a in ALL:
        a.write()
    print("wrote", len(ALL))
    if "--sheet" in sys.argv:
        import json
        from PIL import Image, ImageDraw
        from gym import draw  # noqa: E402
        from review import at  # noqa: E402
        root = "src/main/resources/assets/noirm/player_animation/"
        names = ["chakra_charge", "chakra_burst", "chakra_lend"] + ["draw_" + n for n in WAYS]
        size = 150
        out = Image.new("RGB", (8 * size, -(-len(names) // 2) * size), (250, 248, 242))
        d = ImageDraw.Draw(out)
        for i, n in enumerate(names):
            an = json.load(open(root + n + ".json"))["animations"][n]
            ox, oy = i % 2 * 4 * size, i // 2 * size
            for k, t in enumerate((0.05, 0.23, 0.36, 0.75)):
                draw(out, at(an, t), ox + k * size + size / 2, oy + size * 0.86, size / 52, 62)
            d.text((ox + 3, oy + 2), n, fill=(150, 30, 24))
        out.save(sys.argv[sys.argv.index("--sheet") + 1])
