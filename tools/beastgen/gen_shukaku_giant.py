#!/usr/bin/env python3
"""gen_shukaku_giant.py - Giant Shukaku (the One-Tail's full beast form; its body stands 60 blocks tall in game): writes
models/bb/shukaku_giant.bbmodel, textures/entity/beast/shukaku_giant.png and _glow.png.

The shapes are the owner-approved clay blockout, imported from blockout_shukaku_giant.py (skill noirm-reference-reading:
reference sheet and part maps in docs/entities/shukaku.md, refs/shukaku/). This script only adds the detail the clay
leaves out and paints it with beastkit:
- the face: a black mask round the yellow eyes, blue triangles above them, a small dark nose, jagged diamond teeth in
  the wide mouth, blue-lined ears with dark tips;
- the tail: staggered rows of pointed scales, each with an eye-shaped navy oval;
- dark claw tips;
- thin navy vein lines everywhere, and a sunburst on the belly.
Bone names match the prototype, so ShukakuRenderer animates both.

    python3 tools/beastgen/gen_shukaku_giant.py
    python3 -I tools/models/refmap.py compare src/main/resources/assets/noirm/models/bb/shukaku_giant.bbmodel refs/shukaku/0[124]*.png
"""
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import beastkit as bk  # noqa: E402
import blockout_shukaku_giant as bo  # noqa: E402
from beastkit import hx  # noqa: E402

ID = 'shukaku_giant'
PALETTE = {
    'fur': [hx('2A1C14'), hx('8E6A45'), hx('C9A46A'), hx('E2C48C'), hx('F2E2BC')],
    'belly': [hx('2A1C14'), hx('A4825A'), hx('D9BC86'), hx('ECD6A6'), hx('F6EACA')],
    'plate': [hx('241812'), hx('7E5E3E'), hx('B8935E'), hx('D6B47E'), hx('EAD3A4')],
    'claw': [hx('1E1612'), hx('4E3A2A'), hx('6E5238'), hx('8E6E4C'), hx('B08E66')],
    'mark': [hx('14162A'), hx('1E2240'), hx('2A2F55'), hx('3B4373'), hx('4A5488')],
    'mouth': [hx('140A0A'), hx('2A1212'), hx('3A1818'), hx('4A2020'), hx('5A2828')],
    'bone': [hx('3A3226'), hx('BDB49A'), hx('E6E0CC'), hx('F8F4E8'), hx('FFFFFF')],
    'nose': [hx('0E0C10'), hx('1A1620'), hx('262030'), hx('3A3248'), hx('8A86A0')],
}
BLUE = hx('3E58A8')          # the ear lining and the triangles above the eyes
MASK = hx('100E12')          # the black mask round the eyes
EYE_COLOURS = dict(sclera=hx('0E0C10'), iris=hx('E8C030'), iris_light=hx('FFE680'), pupil=hx('0E0C10'), glow=hx('FFD84A'))
EYES = {'l': (-4.0, 57.0), 'r': (4.0, 57.0)}     # as placed by the blockout
FACE_FRONT = -50.0
MOUTH_TOP = 50.0
BELLY_CENTRE = (0.0, 0.36 * bo.H - 1, -37.0)


def tail_radius(i):
    return bo.TAIL_R * (1.0 if i < bo.TAIL_N * 0.75 else 1.0 - 0.75 * (i - bo.TAIL_N * 0.75) / (bo.TAIL_N * 0.25))


def build(kit):
    bo.build(kit)
    # materials and texture detail for the clay's parts
    for c in kit.cubes:
        n = c['name']
        if n.startswith('belly'):
            c['mat'] = 'belly'
        elif n.startswith('tail'):
            c['mat'] = 'plate'
            c['density'] = 0.2           # mostly hidden under the scales
        elif n.startswith('claw'):
            c['mat'] = 'claw'
            c['outline'] = True
        elif n.startswith(('finger_', 'thumb_')) and n[-1] == '2' or n.startswith('thumb_') and n.endswith('_1'):
            c['ink'] = [('z', 'min', 2)]
    c = kit.cube
    # ---- the face
    c('head', 'nose', [-1.7, 52.2, FACE_FRONT - 0.8], [1.7, 54.2, FACE_FRONT + 0.3], mat='nose', outline=True)
    for i in range(8):   # upper teeth hang from the lip: jagged diamonds, top half inside the face
        x = -6.2 + i * 12.4 / 7
        big = 1.25 if i % 2 == 0 else 0.95
        c('head', 'tooth_u%d' % i, [x - big, MOUTH_TOP - big, FACE_FRONT + 0.2], [x + big, MOUTH_TOP + big, FACE_FRONT + 1.0],
          mat='bone', outline=True, rotation=(0, 0, 45), origin=[x, MOUTH_TOP, FACE_FRONT + 0.6])
    for i in range(7):   # lower teeth stand on the jaw
        x = -6.0 + i * 2.0
        big = 1.1 if i % 2 == 1 else 0.85
        c('jaw', 'tooth_l%d' % i, [x - big, 47 - big, -49.4], [x + big, 47 + big, -48.6],
          mat='bone', outline=True, rotation=(0, 0, 45), origin=[x, 47, -49.0])
    # ---- the tail's scales: eight round each segment, staggered, their tips lifted like shingles
    for i in range(bo.TAIL_N):
        z0 = 36 + bo.TAIL_STEP * i
        r = tail_radius(i)
        tg = 'tail%d' % (i + 1)
        w = 2 * math.pi * r / 8 * 1.6
        ln = bo.TAIL_STEP * 1.45
        for k in range(8):
            a = k * 45 + (22.5 if i % 2 else 0)
            ar = math.radians(a)
            cx, cy = (r + 0.8) * math.sin(ar), 30 - (r + 0.8) * math.cos(ar)
            c(tg, '%s_scale%d' % (tg, k), [cx - w / 2, cy, z0 - 2], [cx + w / 2, cy, z0 - 2 + ln], mat='fur', leaf=True,
              sides={'up', 'down'}, density=0.45, rotation=(12, 0, a), origin=[cx, cy, z0 + 3],
              form=([0, 30, z0 + bo.TAIL_STEP / 2], [r + 1, r + 1, 1000.0]))


def markings(c, P, side, U, V):
    """Thin flowing navy lines: veins all over, a sunburst on the belly's front, streaks down the limbs, dark ear tips,
    an eye-shaped oval on every scale."""
    x, y, z = P[..., 0], P[..., 1], P[..., 2]
    g, name = c['group'], c['name']
    if c.get('leaf'):
        m = np.zeros(x.shape, dtype=bool)
        if side == 'down':
            d = np.hypot((U - 0.5) / 0.19, (V - 0.46) / 0.25)
            m |= (d < 1.0) & (d > 0.66)
            m |= np.hypot((U - 0.5) / 0.07, (V - 0.5) / 0.09) < 1
        return m
    if g.startswith('tail') or name.startswith(('nose', 'tooth', 'mouth')):
        return np.zeros(x.shape, dtype=bool)
    f1 = np.sin(0.27 * x + 0.17 * y + 1.6 * np.sin(0.075 * z + 0.09 * y))
    f2 = np.sin(0.22 * y - 0.16 * z + 1.4 * np.sin(0.11 * x + 0.04 * z))
    strokes = np.sin(0.06 * x + 0.04 * y + 0.065 * z + 1.0) > -0.35
    m = ((np.abs(f1) < 0.085) | (np.abs(f2) < 0.075)) & strokes
    if g.startswith(('arm', 'forearm', 'leg')):
        f3 = np.sin(0.36 * x + 0.3 * z + 1.3 * np.sin(0.08 * y))
        m = (np.abs(f3) < 0.1) & (np.sin(0.07 * y + 0.16 * x) > -0.5)
    if g == 'belly':
        cx, cy, cz = BELLY_CENTRE
        r = np.hypot(x - cx, (y - cy) * 1.05)
        th = np.arctan2(y - cy, x - cx)
        front = z < -20
        ray = (np.abs(np.sin(10 * th + 0.55 * np.sin(r * 0.25))) < 0.05 + 0.09 * (r / 34)) & (r > 8) & (r < 34)
        ray &= np.sin(r * 0.38 + th * 3) > -0.6
        m = np.where(front, ray, m)
    if g in ('head', 'brow', 'jaw'):
        m &= ~(z < -45.5)            # the face is painted by special(): mask, triangles, mouth
    if name.startswith('ear_') and name.endswith('_1'):
        m = y > 67.5                 # dark ear tips
    if g.startswith(('finger_', 'thumb_', 'hand')):
        m &= np.sin(x * 0.5 + z * 0.3) > 0.6
    return m


def special(c, side, rgb, U, V, P, kit):
    """The face (black mask, blue triangles, lips, the dark mouth), the blue ear lining, the nose shine."""
    pal = kit.palette
    n = c['name']
    x, y = P[..., 0], P[..., 1]
    if n in ('face', 'brow') and side == 'north':
        for s, (ex, ey) in EYES.items():
            sx = np.sign(ex)
            # the black mask: a patch round each eye, drawn out toward the temple and down the cheek
            d = np.hypot((x - ex) / 3.7, (y - ey - 0.25 * (x - ex) * sx) / 2.3)
            rgb[d < 1.0] = MASK
            tear = (np.abs((x - ex) * sx - 2.5 - 0.5 * (ey - 1.8 - y)) < 0.55) & (y < ey - 1.0) & (y > ey - 4.0)
            rgb[tear] = MASK
            # a blue triangle above the eye, rising to a point toward the outside
            ax = (x - ex) * sx
            top = ey + 2.0 + 0.55 * (ax + 2.5)
            tri = (ax > -2.6) & (ax < 4.2) & (y > ey + 1.9) & (y < top)
            rgb[tri] = BLUE
        if n == 'face':
            rgb[V > 0.9] = pal['fur'][0] * 0.75 + pal['mouth'][1] * 0.25   # the upper lip
    elif n == 'face' and side == 'down':
        rgb[:] = pal['mouth'][1]
    elif n == 'jaw':
        if side == 'up':
            rgb[:] = pal['mouth'][2]
        elif side == 'north':
            rgb[V < 0.14] = pal['fur'][0] * 0.75 + pal['mouth'][1] * 0.25
    elif n.startswith('ear_') and side in ('north', 'east', 'west'):
        inner = (np.abs(U - 0.5) < 0.3) & (V > 0.15)
        rgb[inner] = BLUE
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
    kit.shift(['tail%d' % (i + 1) for i in range(bo.TAIL_N)], bo.TAIL_ROOT_SHIFT)
    res, w = kit.write(animations=clips, sizes=(576, 640, 704, 768))
    print('%s: %d bones, %d cubes, UV %dx%d -> %dx%d px' % (ID, len(kit.groups), len(kit.cubes), res, res, w, w))


if __name__ == '__main__':
    main()
