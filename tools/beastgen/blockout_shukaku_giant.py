#!/usr/bin/env python3
"""blockout_shukaku_giant.py - the clay blockout of giant Shukaku, built from the reference sheet in
docs/entities/shukaku.md (skill noirm-reference-reading, step 7). Shapes only: masses, sizes and positions, no
markings. Writes build/blockout/shukaku_giant_blockout.bbmodel. Bone names match the game model.

Unit: H = 80 px (body height without the tail). Every size below is a consensus ratio of the sheet times H or W.

    python3 tools/beastgen/blockout_shukaku_giant.py
    python3 -I tools/models/refcompare.py build/blockout/shukaku_giant_blockout.bbmodel \\
        refs/shukaku/02_front_forest.png=0:-5@185,157,455,365 --flat
"""
import os
import sys

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import beastkit as bk  # noqa: E402
from beastkit import hx  # noqa: E402

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
OUT = os.path.join(ROOT, 'build', 'blockout')
H = 80.0                 # body height without the tail
W = 1.2 * H              # dome width (front), arms included
h = 0.22 * W             # head width
CLAY = [hx('5A5048'), hx('9C9286'), hx('C8BEB0'), hx('DDD4C8'), hx('EEE8DE')]
PALETTE = {k: CLAY for k in ('fur', 'belly', 'plate', 'mark', 'mouth', 'bone', 'nose')}
EYE = dict(sclera=hx('0E0C10'), iris=hx('E8C030'), iris_light=hx('FFE680'), pupil=hx('0E0C10'), glow=hx('FFD84A'))
TAIL_N = 22
TAIL_STEP = 3.2 * W / TAIL_N           # owner: "the tail is much bigger": 3.2 W long...
TAIL_R = 0.2 * W                       # ...and 0.4 W thick (owner: thicker)
TAIL_PITCH = [-50, -12, -12, -12, -10] + [-9] * 8 + [-2] * 9   # rises high from behind, arcs over, then trails out
TAIL_YAW = [-30, -18, -10, -4, 0] + [3] * 8 + [8] * 9           # swings out wide on its left, then over and away (02)


def X(sx, a, b):
    lo, hi = sorted([a * sx, b * sx])
    return lo, hi


def build(kit):
    g, c, ell = kit.group, kit.cube, kit.ellipsoid
    g('root', [0, 0, 0])
    g('body', [0, 18, 14], 'root')
    g('belly', [0, 30, -4], 'body')
    g('chest', [0, 50, -8], 'body')
    g('head', [0, 52, -36], 'chest')
    g('jaw', [0, 48, -44], 'head', rotation=(-10, 0, 0))
    g('brow', [0, 60, -50], 'head')
    for s, sx in (('l', -1), ('r', 1)):
        g('eye_' + s, [4 * sx, 57, -50.2], 'head')
        g('lid_' + s, [4 * sx, 58.2, -50.5], 'head')
        g('ear_' + s, [7 * sx, 62, -41], 'head', rotation=(-10, 0, 20 * sx))
        g('ear_' + s + '_tip', [7.4 * sx, 66, -41], 'ear_' + s)
        g('arm_' + s, [36 * sx, 52, -12], 'chest', rotation=(12, 0, 16 * sx))      # elbows out
        g('forearm_' + s, [36 * sx, 26, -12], 'arm_' + s, rotation=(26, 0, -28 * sx))  # forearm in and forward
        g('hand_' + s, [36 * sx, -2, -12], 'forearm_' + s, rotation=(-38, 0, 12 * sx))  # palm flat on the ground
        g('leg_' + s, [28 * sx, 22, 12], 'root')
        g('shin_' + s, [30 * sx, 7, 10], 'leg_' + s)
        g('foot_' + s, [30 * sx, 3, 6], 'shin_' + s)
    for i in range(TAIL_N):
        g('tail%d' % (i + 1), [0, 30, 36 + TAIL_STEP * i], 'body' if i == 0 else 'tail%d' % i,
          rotation=(TAIL_PITCH[i], TAIL_YAW[i], 0))

    # 1. the dome: a belly ball (0.65 H across), a back dome reaching H, a chest mass in front, shoulders out to W/2
    ell('belly', 'belly', (0, 0.36 * H, -4), (36, 0.36 * H, 33), 14)
    ell('body', 'back', (0, 0.65 * H, 8), (38, 0.35 * H, 34), 12)
    ell('chest', 'chest', (0, 0.57 * H, -16), (32, 0.27 * H, 22), 10)
    for s, sx in (('l', -1), ('r', 1)):
        ell('chest', 'shoulder_' + s, (33 * sx, 0.63 * H, -6), (16, 16, 18), 8)   # lower: the top is an arc
    # 3. a small head set into the front, its top 0.2 H below the dome's top, centre at 0.6 H; a flat face
    ell('head', 'skull', (0, 0.66 * H, -40), (h / 2, h / 2 * 0.95, h / 2 * 0.85), 7)
    c('head', 'face', [-h / 2 * 0.85, 50, -50], [h / 2 * 0.85, 0.66 * H + 6, -46])
    c('head', 'mouth_inside', [-7, 44.5, -49.6], [7, 50, -44], mat='mouth')
    c('jaw', 'jaw', [-8, 41.5, -49.6], [8, 47, -44])
    c('brow', 'brow', [-9, 59, -51], [9, 61, -47])
    for s, sx in (('l', -1), ('r', 1)):
        c('eye_' + s, 'eye_' + s, [4 * sx - 2.4, 55.8, -50.4], [4 * sx + 2.4, 58.2, -50.25], mat='eye', sides={'north'})
        c('lid_' + s, 'lid_' + s, [4 * sx - 2.6, 58.2, -50.7], [4 * sx + 2.6, 61.4, -50.5])
        # 5. ears: 0.3 h, at the head's upper corners
        lo, hi = X(sx, 4.5, 10)
        c('ear_' + s, 'ear_%s_0' % s, [lo, 61.5, -43], [hi, 66, -39])
        lo, hi = X(sx, 5.8, 9)
        c('ear_' + s + '_tip', 'ear_%s_1' % s, [lo, 66, -42.3], [hi, 69.5, -39.7])
        # 4. big, muscular, bent arms (owner): a deltoid cap, biceps and triceps, a big elbow, a forearm that swells
        #    below the elbow; elbows out, forearms angled in and forward to the hands (front stills 02, 05)
        ell('arm_' + s, 'deltoid_' + s, (37 * sx, 55, -10), (15, 14, 15), 7)
        kit.limb('arm_' + s, 'arm_' + s, (36 * sx, 53, -12), 27, 0.16 * H, 0.14 * H, 7)
        ell('arm_' + s, 'bicep_' + s, (36.5 * sx, 40, -20), (11, 12, 8), 6)
        ell('arm_' + s, 'tricep_' + s, (37 * sx, 42, -3.5), (10.5, 12, 8), 6)
        ell('arm_' + s, 'elbow_' + s, (36 * sx, 26, -12), (11.5, 11, 11.5), 6)
        kit.limb('forearm_' + s, 'forearm_' + s, (36 * sx, 26, -12), 28, 0.14 * H, 0.115 * H, 7)
        ell('forearm_' + s, 'forearm_bulge_' + s, (36.5 * sx, 17, -14), (11, 9.5, 10.5), 6)
        # 7. a real hand: a broad palm, four long fingers spread like a fan and curling down into claws, and a thumb
        # a broad palm block; four knuckles spaced along its front edge; each finger springs from its own knuckle,
        # fanning out a little and curling down into a claw (owner: not all from one point)
        lo, hi = X(sx, 23, 49)
        c('hand_' + s, 'hand_' + s, [lo, -10, -30], [hi, 0, -4])
        for k, spread in enumerate((-20, -7, 7, 20)):
            fx = (26 + k * 6.6) * sx
            lo, hi = X(sx, 26 + k * 6.6 - 2.8, 26 + k * 6.6 + 2.8)
            c('hand_' + s, 'knuckle_%s%d' % (s, k), [lo, -8, -32.5], [hi, -1.5, -28])
            fg = 'finger_%s%d' % (s, k)
            kit.group(fg, [fx, -5, -32], 'hand_' + s, rotation=(0, -spread * sx, 0))   # outer fingers fan outward
            z = -32.0
            for j, (w, ln, curl) in enumerate(((5.6, 10.0, -8), (4.8, 9.0, -22), (3.8, 8.0, -36))):
                c(fg, 'finger_%s%d_%d' % (s, k, j), [fx - w / 2, -5 - w / 2, z - ln], [fx + w / 2, -5 + w / 2, z + 0.6],
                  rotation=(curl, 0, 0), origin=[fx, -5 + w / 2, z])
                z -= ln * 0.9
            c(fg, 'claw_%s%d' % (s, k), [fx - 1.5, -8, z - 8], [fx + 1.5, -5, z + 0.5], rotation=(-50, 0, 0),
              origin=[fx, -5.5, z])
        tg = 'thumb_' + s
        kit.group(tg, [23 * sx, -5, -14], 'hand_' + s, rotation=(0, -55 * sx, 0))
        z = -14.0
        for j, (w, ln, curl) in enumerate(((6.0, 10.0, -12), (4.6, 9.0, -30))):
            c(tg, 'thumb_%s_%d' % (s, j), [23 * sx - w / 2, -5 - w / 2, z - ln], [23 * sx + w / 2, -5 + w / 2, z + 0.6],
              rotation=(curl, 0, 0), origin=[23 * sx, -5 + w / 2, z])
            z -= ln * 0.9
        # hind legs: haunches bulging from the belly's sides, feet poking out
        ell('leg_' + s, 'thigh_' + s, (30 * sx, 18, 12), (12, 16, 18), 7)
        lo, hi = X(sx, 22, 38)
        c('foot_' + s, 'foot_' + s, [lo, 0, -12], [hi, 5, 14])
    # 2. the tail: 2.6 W long, 0.22 W thick (even), tapering only over its last quarter
    for i in range(TAIL_N):
        r = TAIL_R * (1.0 if i < TAIL_N * 0.75 else 1.0 - 0.75 * (i - TAIL_N * 0.75) / (TAIL_N * 0.25))
        z0 = 36 + TAIL_STEP * i
        tg = 'tail%d' % (i + 1)
        ell(tg, tg, (0, 30, z0 + TAIL_STEP / 2), (r, r, TAIL_STEP / 2 + 1.5), 3, axis='z', keep_hidden=True)


TAIL_ROOT_SHIFT = (-20, -4, -4)   # the tail leaves the body low on its left side (front still 02)


def main():
    kit = bk.Kit('shukaku_giant_blockout', k=1, palette=PALETTE, markings=lambda c, P, side, U, V: None, eyes=EYE,
                 out_dir=OUT)
    build(kit)
    kit.shift(['tail%d' % (i + 1) for i in range(TAIL_N)], TAIL_ROOT_SHIFT)
    res, w = kit.write(sizes=(256, 384, 512, 768, 1024, 1536, 2048))  # clay: the sheet size does not matter
    print('blockout: %d bones, %d cubes -> %s' % (len(kit.groups), len(kit.cubes), kit.model_path))


if __name__ == '__main__':
    main()
