#!/usr/bin/env python3
"""gen_shukaku_giant.py - Giant Shukaku, the One-Tail's full beast form (about 60 blocks tall in game): writes
models/bb/shukaku_giant.bbmodel, textures/entity/beast/shukaku_giant.png and _glow.png (brief: docs/entities/shukaku.md,
"Giant form"). The partner-sized prototype stays in gen_shukaku.py.

Authored about 6 blocks tall (96 px) so the details hold up at 10x: real tooth cubes in a huge jagged mouth, curved
two-part claws on separate fingers and toes, a layered round belly and shoulder masses, cheek and chest fur, and a tail
as big as the body made of 10 segments each ringed with five overlapping sand slabs. Bone names match the prototype,
so ShukakuRenderer animates both. Painted with beastkit (ink on features only, owner 2026-11-30).

    python3 tools/beastgen/gen_shukaku_giant.py
    python3 tools/models/preview.py src/main/resources/assets/noirm/models/bb/shukaku_giant.bbmodel --size 256
"""
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import beastkit as bk  # noqa: E402
from beastkit import hx, spiral  # noqa: E402

ID = 'shukaku_giant'
PALETTE = {
    'fur': [hx('2A1C14'), hx('8E6A45'), hx('C9A46A'), hx('E2C48C'), hx('F2E2BC')],
    'belly': [hx('2A1C14'), hx('A4825A'), hx('D9BC86'), hx('ECD6A6'), hx('F6EACA')],
    'plate': [hx('241812'), hx('7E5E3E'), hx('B8935E'), hx('D6B47E'), hx('EAD3A4')],
    'mark': [hx('14162A'), hx('1E2240'), hx('2A2F55'), hx('3B4373'), hx('4A5488')],
    'mouth': [hx('140A0A'), hx('2A1212'), hx('3A1818'), hx('4A2020'), hx('5A2828')],
    'bone': [hx('3A3226'), hx('BDB49A'), hx('E6E0CC'), hx('F8F4E8'), hx('FFFFFF')],
    'nose': [hx('0E0C10'), hx('1A1620'), hx('262030'), hx('3A3248'), hx('8A86A0')],
}
EYE_COLOURS = dict(sclera=hx('0E0C10'), iris=hx('E8C030'), iris_light=hx('FFE680'), pupil=hx('0E0C10'), glow=hx('FFD84A'))
# The face is almost flat (owner's references): small mean eyes in black patches, a small flat nose, and a wide mouth
# opening right in the face, rimmed with jagged teeth. The head is small and sits low between broad shoulders.
EYES = {'l': (-4.4, 63.6), 'r': (4.4, 63.6)}
EYE_W, EYE_H = 5.2, 2.6
FACE_FRONT = -47.0
MOUTH_TOP, MOUTH_W = 56.0, 7.5   # the upper lip's edge (y) and the mouth's half-width
HEAD_SHIFT = (0, 2, -4)          # where the head finally sits, relative to the numbers above
# The tail: a wide bushy fan, as big as the body, rising from the lower back and curling forward over it.
TAIL_N = 12
TAIL_STEP = 10.0
TAIL_Y = 22.0
TAIL_Z = 30.0
TAIL_HW = [13, 16, 19, 21, 23, 24, 24, 23, 21, 18, 14, 9]      # half-width (x): fans out, then tapers
TAIL_HT = [12, 13, 14, 15, 15, 15, 14, 13, 12, 10, 8, 5]       # half-thickness
TAIL_CURL = [-78, -5, -6, -8, -10, -12, -14, -15, -16, -17, -17, -16]  # rises tall behind, then curls forward over the back


def X(sx, a, b):
    """An x range on one side (sx = -1 left, +1 right), as (lo, hi)."""
    lo, hi = sorted([a * sx, b * sx])
    return lo, hi


def build(kit):
    g = kit.group
    g('root', [0, 0, 0])
    g('body', [0, 18, 14], 'root')          # pivots over the hind legs: +x rears the front up
    g('belly', [0, 30, 0], 'body')
    g('chest', [0, 56, -14], 'body')
    g('head', [0, 56, -30], 'chest')        # small and low, sunk between the shoulders
    g('jaw', [0, 53, -40], 'head', rotation=(-14, 0, 0))  # rests a little open: the jagged mouth shows
    g('brow', [0, 67, -47], 'head')
    for s, sx in (('l', -1), ('r', 1)):
        ex, ey = EYES[s]
        g('eye_' + s, [ex, ey, FACE_FRONT], 'head')
        g('lid_' + s, [ex, ey + EYE_H / 2, FACE_FRONT - 0.3], 'head')
        g('ear_' + s, [7.5 * sx, 69, -34], 'head', rotation=(-18, 0, 18 * sx))   # pointed, swept back like small horns
        g('ear_' + s + '_tip', [7.7 * sx, 75.5, -34], 'ear_' + s, rotation=(-12, 0, 0))
        g('arm_' + s, [24 * sx, 60, -20], 'chest', rotation=(26, 0, 16 * sx))   # long arms reaching the ground in front
        g('forearm_' + s, [24 * sx, 35, -20], 'arm_' + s, rotation=(-6, 0, -12 * sx))
        g('hand_' + s, [24 * sx, 4, -20], 'forearm_' + s, rotation=(-20, 0, -4 * sx))
        g('leg_' + s, [19 * sx, 22, 12], 'root')
        g('shin_' + s, [23 * sx, 7, 10], 'leg_' + s)
        g('foot_' + s, [23 * sx, 3, 8], 'shin_' + s)
    for i in range(TAIL_N):
        g('tail%d' % (i + 1), [0, TAIL_Y, TAIL_Z + TAIL_STEP * i], 'body' if i == 0 else 'tail%d' % i, rotation=(TAIL_CURL[i], 0, 0))

    c, ell = kit.cube, kit.ellipsoid
    # ---- the body: a huge round belly almost on the ground, an arched back, a hunched chest leaning forward
    ell('belly', 'belly', (0, 30, 0), (31, 28, 31), 20, mat='belly')
    ell('body', 'back', (0, 50, 12), (23, 20, 20), 12)
    ell('chest', 'chest', (0, 56, -12), (28, 18, 20), 12)
    for s, sx in (('l', -1), ('r', 1)):
        ell('chest', 'shoulder_' + s, (25 * sx, 61, -20), (11.5, 12.5, 12), 7)   # broad shoulders the head sinks between
    ell('chest', 'neck_roll', (0, 51, -34), (14, 3.5, 9.5), 2, ink_bottom=2)
    ell('chest', 'neck_roll2', (0, 46.5, -32), (13, 3, 9), 2, ink_bottom=2)
    # ---- the head: a small round skull with an almost flat face; the mouth opens in the face itself
    ell('head', 'skull', (0, 61, -36), (11.5, 9.5, 10.5), 8, density=1.0)
    for s, sx in (('l', -1), ('r', 1)):
        ell('head', 'cheek_' + s, (8.6 * sx, 55.5, -40), (4, 5, 5.5), 3, density=1.0)
    c('head', 'face', [-9.5, MOUTH_TOP, FACE_FRONT], [9.5, 67, -44])            # the flat face above the mouth
    c('head', 'face_low', [-8, MOUTH_TOP - 1, FACE_FRONT + 0.4], [-MOUTH_W, MOUTH_TOP + 1, -44])   # the mouth's corners
    c('head', 'face_low_r', [MOUTH_W, MOUTH_TOP - 1, FACE_FRONT + 0.4], [8, MOUTH_TOP + 1, -44])
    c('head', 'nose', [-1.9, 59.6, FACE_FRONT - 1], [1.9, 61.8, FACE_FRONT + 0.2], mat='nose', outline=True)
    c('head', 'mouth_inside', [-MOUTH_W, 48.5, FACE_FRONT + 0.8], [MOUTH_W, MOUTH_TOP + 0.2, -39], mat='mouth')
    c('brow', 'brow', [-9.5, 65.8, FACE_FRONT - 1.0], [9.5, 68, -44.5], ink=[('y', 'min', 2)])
    for i in range(8):   # upper teeth hang from the lip: jagged diamonds, their top half inside the face
        x = -MOUTH_W + 0.9 + i * (2 * MOUTH_W - 1.8) / 7
        big = 1.25 if i % 2 == 0 else 0.95
        c('head', 'tooth_u%d' % i, [x - big, MOUTH_TOP - big, FACE_FRONT + 0.1], [x + big, MOUTH_TOP + big, FACE_FRONT + 0.9],
          mat='bone', outline=True, rotation=(0, 0, 45), origin=[x, MOUTH_TOP, FACE_FRONT + 0.5])
    # the jaw: a flat chin plate that drops open, with its own row of teeth pointing up
    c('jaw', 'jaw', [-8.5, 46.5, FACE_FRONT + 0.4], [8.5, 52, -40], ink=[('y', 'min', 2)])
    ell('jaw', 'chin', (0, 47, -42.5), (7, 2.4, 4.2), 2, density=1.0)
    for i in range(6):
        x = -MOUTH_W + 1.6 + i * (2 * MOUTH_W - 3.2) / 5
        big = 1.1 if i % 2 == 1 else 0.85
        c('jaw', 'tooth_l%d' % i, [x - big, 52 - big, FACE_FRONT + 0.5], [x + big, 52 + big, FACE_FRONT + 1.3],
          mat='bone', outline=True, rotation=(0, 0, 45), origin=[x, 52, FACE_FRONT + 0.9])
    for s, sx in (('l', -1), ('r', 1)):
        ex, ey = EYES[s]
        c('eye_' + s, 'eye_' + s, [ex - EYE_W / 2, ey - EYE_H / 2, FACE_FRONT - 0.2], [ex + EYE_W / 2, ey + EYE_H / 2, FACE_FRONT - 0.05],
          mat='eye', sides={'north'})
        c('lid_' + s, 'lid_' + s, [ex - EYE_W / 2 - 0.2, ey + EYE_H / 2, FACE_FRONT - 0.45],
          [ex + EYE_W / 2 + 0.2, ey + EYE_H / 2 + 3.4, FACE_FRONT - 0.25])
        # short pointed ears set to the sides, dark tips
        lo, hi = X(sx, 5, 10)
        c('ear_' + s, 'ear_%s_0' % s, [lo, 68, -37], [hi, 72, -32])
        lo, hi = X(sx, 5.8, 9.4)
        c('ear_' + s, 'ear_%s_1' % s, [lo, 72, -36.4], [hi, 75.5, -32.6])
        lo, hi = X(sx, 6.6, 8.8)
        c('ear_' + s + '_tip', 'ear_%s_2' % s, [lo, 75.5, -35.8], [hi, 78.5, -33.2])
        lo, hi = X(sx, 7.2, 8.2)
        c('ear_' + s + '_tip', 'ear_%s_3' % s, [lo, 78.5, -35], [hi, 81, -34])
        # ---- long arms, elbows bent, big hands on the ground in front with four long curved claws and a thumb
        # thick, muscular arms (owner): a heavy upper arm with a bulging bicep and triceps, a big elbow, a forearm
        # that swells below the elbow before narrowing to the wrist
        kit.limb('arm_' + s, 'arm_' + s, (24 * sx, 61, -20), 26, 11, 8.5, 6)
        ell('arm_' + s, 'bicep_' + s, (24 * sx, 48, -24.5), (8.5, 9.5, 6.5), 5)
        ell('arm_' + s, 'tricep_' + s, (24 * sx, 50, -15), (8, 10, 6), 5)
        ell('arm_' + s, 'elbow_' + s, (24 * sx, 35, -20), (9, 8.5, 9), 5)
        kit.limb('forearm_' + s, 'forearm_' + s, (24 * sx, 35, -20), 31, 9, 6.8, 7)
        ell('forearm_' + s, 'forearm_muscle_' + s, (24 * sx, 25, -21.5), (8.6, 9, 7.6), 5)
        lo, hi = X(sx, 17, 31)
        c('hand_' + s, 'hand_' + s, [lo, -2, -33], [hi, 5, -15])
        # finger-like claws (owner's references): four long digits fanning out from the palm, each tapering through
        # three curled joints to a point, sand-coloured with a dark tip, and a thumb on the inner side
        for k in range(4):
            fx = 18.8 + k * 3.5
            spread = (k - 1.5) * 11 * sx           # fan outward from the middle of the hand
            fg = 'finger_%s%d' % (s, k)
            kit.group(fg, [fx * sx, 1.2, -32.5], 'hand_' + s, rotation=(0, -spread, 0))
            cx = fx * sx
            for j, (w, h, z0, ln, curl) in enumerate(((3.0, 3.4, -32.5, 6.5, -6), (2.5, 2.8, -38.6, 6.0, -16), (1.9, 2.2, -44.2, 5.5, -30))):
                c(fg, 'finger_%s%d_%d' % (s, k, j), [cx - w / 2, 1.2 - h / 2, z0 - ln], [cx + w / 2, 1.2 + h / 2, z0 + 0.4],
                  rotation=(curl, 0, 0), origin=[cx, 1.2 + h / 2, z0], ink=[('z', 'min', 2)] if j == 2 else ())
            c(fg, 'finger_%s%d_tip' % (s, k), [cx - 0.7, 0.2, -52.4], [cx + 0.7, 1.6, -49.3], mat='bone', outline=True,
              rotation=(-40, 0, 0), origin=[cx, 1.6, -49.3])
        tg = 'thumb_' + s
        kit.group(tg, [16.5 * sx, 1.2, -26], 'hand_' + s, rotation=(0, -38 * sx, 0))
        tx = 16.5 * sx
        for j, (w, h, z0, ln, curl) in enumerate(((2.8, 3.2, -26, 5.5, -8), (2.1, 2.5, -31.1, 5.0, -24))):
            c(tg, 'thumb_%s_%d' % (s, j), [tx - w / 2, 1.2 - h / 2, z0 - ln], [tx + w / 2, 1.2 + h / 2, z0 + 0.4],
              rotation=(curl, 0, 0), origin=[tx, 1.2 + h / 2, z0])
        c(tg, 'thumb_%s_tip' % s, [tx - 0.65, 0.3, -38.6], [tx + 0.65, 1.6, -35.8], mat='bone', outline=True,
          rotation=(-38, 0, 0), origin=[tx, 1.6, -35.8])
        # ---- short hind legs: haunches bulging from the belly's sides, clawed feet poking out
        ell('leg_' + s, 'thigh_' + s, (23 * sx, 18, 12), (9, 12, 13), 6)
        lo, hi = X(sx, 19, 27)
        c('shin_' + s, 'shin_' + s, [lo, 3, 5], [hi, 9, 15])
        lo, hi = X(sx, 16, 30)
        c('foot_' + s, 'foot_' + s, [lo, 0, -8], [hi, 4.6, 14])
        for k in range(4):
            tx = 16.6 + k * 3.4
            lo, hi = X(sx, tx, tx + 3.0)
            c('foot_' + s, 'toe_%s%d' % (s, k), [lo, 0, -12], [hi, 3.6, -7])
            m = (lo + hi) / 2
            c('foot_' + s, 'toe_claw_%s%d' % (s, k), [m - 1.1, 0.4, -16], [m + 1.1, 3.2, -11.5], mat='bone', outline=True,
              rotation=(-14, 0, 0), origin=[m, 3.2, -11.5])
            c('foot_' + s, 'toe_tip_%s%d' % (s, k), [m - 0.8, 0.4, -19.5], [m + 0.8, 2.6, -15.5], mat='bone', outline=True,
              rotation=(-30, 0, 0), origin=[m, 2.6, -15.5])
    # the head pokes forward and a little up from the shoulders (the side-view figure), clear of the arms
    head_parts = ['head', 'jaw', 'brow'] + [p + s for p in ('eye_', 'lid_', 'ear_') for s in ('l', 'r')] + ['ear_l_tip', 'ear_r_tip']
    kit.shift(head_parts, HEAD_SHIFT)
    # ---- the tail: a fan of staggered pointed scales round a core, each with a dark mark
    for i in range(TAIL_N):
        z0 = TAIL_Z + TAIL_STEP * i
        hw, ht = TAIL_HW[i], TAIL_HT[i]
        tg = 'tail%d' % (i + 1)
        form = ([0, TAIL_Y, z0 + 5], [hw, ht, 1000.0])
        c(tg, tg + '_a', [-hw * 0.94, TAIL_Y - ht * 0.66, z0], [hw * 0.94, TAIL_Y + ht * 0.66, z0 + TAIL_STEP + 1], mat='plate', form=form, density=0.5)
        c(tg, tg + '_b', [-hw * 0.66, TAIL_Y - ht * 0.94, z0 + 0.1], [hw * 0.66, TAIL_Y + ht * 0.94, z0 + TAIL_STEP + 0.9], mat='plate', form=form, density=0.5)
        w = 2 * math.pi * (hw + ht) / 2 / 8 * 1.7
        ln = 18.0 if i < TAIL_N - 1 else 14.0
        for k in range(8):
            a = k * 45 + (22.5 if i % 2 else 0)
            ar = math.radians(a)
            cx, cy = (hw + 0.6) * math.sin(ar), TAIL_Y - (ht + 0.6) * math.cos(ar)
            c(tg, '%s_scale%d' % (tg, k), [cx - w / 2, cy, z0 - 2], [cx + w / 2, cy, z0 - 2 + ln], mat='fur', leaf=True,
              sides={'up', 'down'}, rotation=(12, 0, a), origin=[cx, cy, z0 + 4],
              form=([0, TAIL_Y, z0 + 5], [hw + 1, ht + 1, 1000.0]))  # lit as one round tail, not card by card


def markings(c, P, side, U, V):
    """Thin, flowing navy lines like the references: wavy veins all over, a sunburst radiating from the belly's centre,
    black eye patches, dark ear tips, a dark comma on every tail scale."""
    x, y, z = P[..., 0], P[..., 1], P[..., 2]
    g, name = c['group'], c['name']
    if c.get('leaf'):
        m = np.zeros(x.shape, dtype=bool)
        if side == 'down':  # the scale's outer face: an eye-shaped navy oval with a dot, like the figure
            d = np.hypot((U - 0.5) / 0.19, (V - 0.46) / 0.25)
            m |= (d < 1.0) & (d > 0.66)
            m |= np.hypot((U - 0.5) / 0.07, (V - 0.5) / 0.09) < 1
        return m
    if g.startswith('tail'):
        return np.zeros(x.shape, dtype=bool)
    # wavy veins: two families of thin lines, broken into strokes
    f1 = np.sin(0.33 * x + 0.21 * y + 1.6 * np.sin(0.09 * z + 0.11 * y))
    f2 = np.sin(0.27 * y - 0.19 * z + 1.4 * np.sin(0.13 * x + 0.05 * z))
    strokes = np.sin(0.07 * x + 0.05 * y + 0.08 * z + 1.0) > -0.35
    m = ((np.abs(f1) < 0.09) | (np.abs(f2) < 0.08)) & strokes
    if g.startswith(('arm', 'forearm', 'leg')):
        f3 = np.sin(0.45 * x + 0.38 * z + 1.3 * np.sin(0.1 * y))   # streaks running down the limbs
        m = (np.abs(f3) < 0.11) & (np.sin(0.09 * y + 0.2 * x) > -0.5)
    if g == 'belly':
        # the sunburst: wavy lines radiating from a clear centre on the belly's front
        r = np.hypot(x, (y - 27) * 1.05)
        th = np.arctan2(y - 27, x)
        front = z < -12
        ray = (np.abs(np.sin(9 * th + 0.55 * np.sin(r * 0.3))) < 0.06 + 0.1 * (r / 30)) & (r > 7) & (r < 30)
        ray &= np.sin(r * 0.45 + th * 3) > -0.6
        m = np.where(front, ray, m)
    if g in ('head', 'brow'):
        front = z < -44.2
        patch = np.zeros(x.shape, dtype=bool)
        for s, (ex, ey) in EYES.items():
            d = np.hypot((x - ex) / (EYE_W / 2 + 1.5), (y - ey - 0.2 * (x - ex) * np.sign(ex)) / (EYE_H / 2 + 1.3))
            patch |= front & (d < 1.0)
        # a dark stripe from each eye back over the side of the head toward the ear
        ax = np.abs(x)
        stripe = (ax > 6.5) & (ax < 11.8) & (np.abs(y - (64.2 + 0.45 * (ax - 6.5))) < 0.75 - 0.04 * (ax - 6.5)) & (z < -30)
        if name.startswith(('face', 'brow', 'nose')):
            m = patch                       # a clean flat face: just the patches
        else:
            m |= patch | stripe
    if name.startswith('ear_'):
        m = y > 76.5
    if name.startswith(('jaw', 'chin')):
        m &= np.sin(x * 0.6) > 0.9
    return m


def special(c, side, rgb, U, V, P, kit):
    """Faces painted by name: the mouth (dark roof, gums, lips), the inner ears, the nose shine."""
    pal = kit.palette
    n = c['name']
    if n == 'face':
        if side == 'north':
            rgb[V > 0.9] = pal['fur'][0] * 0.75 + pal['mouth'][1] * 0.25     # the upper lip's dark line
        elif side == 'down':
            rgb[:] = pal['mouth'][1]                                           # the roof of the mouth
    elif n == 'jaw':
        if side == 'up':
            rgb[:] = pal['mouth'][2]
        elif side == 'north':
            rgb[V < 0.14] = pal['fur'][0] * 0.75 + pal['mouth'][1] * 0.25
    elif n in ('ear_l_0', 'ear_r_0') and side == 'north':
        rgb[(np.abs(U - 0.5) < 0.28) & (V > 0.2)] = pal['mark'][1]
    elif n == 'nose' and side in ('north', 'up'):
        rgb[np.hypot(U - 0.35, V - 0.3) < 0.14] = pal['nose'][4]


def clips(kit, doc, groups):
    """The same two clips as the prototype (the bones share names), so the owner can tune each model's in Blockbench."""
    c = 'catmullrom'
    kit.add_animation('drum', 1.0, {
        'body': [(0, 'rotation', (0, 0, 0), c), (0.2, 'rotation', (-50, 0, 0), c), (0.7, 'rotation', (-46, 0, 0), c),
                 (0.88, 'rotation', (6, 0, 0), c), (1.0, 'rotation', (0, 0, 0), c)],
        'head': [(0, 'rotation', (0, 0, 0), c), (0.2, 'rotation', (38, 0, 0), c), (0.7, 'rotation', (30, 0, 0), c),
                 (1.0, 'rotation', (0, 0, 0), c)],
        'arm_r': [(0, 'rotation', (0, 0, 0), c), (0.18, 'rotation', (-45, 0, 15), c), (0.3, 'rotation', (35, 0, -28), 'linear'),
                  (0.45, 'rotation', (-45, 0, 15), c), (0.58, 'rotation', (35, 0, -28), 'linear'), (1.0, 'rotation', (0, 0, 0), c)],
        'arm_l': [(0, 'rotation', (0, 0, 0), c), (0.25, 'rotation', (-45, 0, -15), c), (0.37, 'rotation', (35, 0, 28), 'linear'),
                  (0.52, 'rotation', (-45, 0, -15), c), (0.64, 'rotation', (35, 0, 28), 'linear'), (1.0, 'rotation', (0, 0, 0), c)],
        'belly': [(0, 'scale', (1, 1, 1), c), (0.3, 'scale', (1.07, 0.93, 0.93), 'linear'), (0.4, 'scale', (1, 1, 1), c),
                  (0.58, 'scale', (1.08, 0.92, 0.92), 'linear'), (0.68, 'scale', (1, 1, 1), c)],
        'jaw': [(0, 'rotation', (0, 0, 0), c), (0.6, 'rotation', (0, 0, 0), c), (0.7, 'rotation', (42, 0, 0), c),
                (0.86, 'rotation', (36, 0, 0), c), (1.0, 'rotation', (0, 0, 0), c)],
    })
    kj, kb, kd = [], [], []
    for n in range(9):
        t = round(0.2 + n * 0.15, 3)
        kj.append((t, 'rotation', (32 if n % 2 == 0 else 12, 0, 0), c))
        kb.append((t, 'scale', ((1.05, 0.96, 1.05) if n % 2 == 0 else (0.98, 1.02, 0.98)), c))
        kd.append((t, 'rotation', ((-26 if n % 2 == 0 else -20), 0, (3 if n % 4 == 0 else -3)), c))
    kit.add_animation('laugh', 1.8, {
        'body': [(0, 'rotation', (0, 0, 0), c)] + kd + [(1.8, 'rotation', (0, 0, 0), c)],
        'jaw': [(0, 'rotation', (0, 0, 0), c)] + kj + [(1.8, 'rotation', (0, 0, 0), c)],
        'belly': [(0, 'scale', (1, 1, 1), c)] + kb + [(1.8, 'scale', (1, 1, 1), c)],
        'head': [(0, 'rotation', (0, 0, 0), c), (0.3, 'rotation', (-5, 0, 0), c), (1.5, 'rotation', (2, 0, 0), c),
                 (1.8, 'rotation', (0, 0, 0), c)],
        'arm_l': [(0, 'rotation', (0, 0, 0), c), (0.3, 'rotation', (-35, 0, -40), c), (1.5, 'rotation', (-30, 0, -32), c),
                  (1.8, 'rotation', (0, 0, 0), c)],
        'arm_r': [(0, 'rotation', (0, 0, 0), c), (0.3, 'rotation', (-35, 0, 40), c), (1.5, 'rotation', (-30, 0, 32), c),
                  (1.8, 'rotation', (0, 0, 0), c)],
    })


def main():
    kit = bk.Kit(ID, k=3, palette=PALETTE, markings=markings, special=special, eyes=EYE_COLOURS)
    build(kit)
    res, w = kit.write(animations=clips)
    print('%s: %d bones, %d cubes, UV %dx%d -> %dx%d px' % (ID, len(kit.groups), len(kit.cubes), res, res, w, w))


if __name__ == '__main__':
    main()
