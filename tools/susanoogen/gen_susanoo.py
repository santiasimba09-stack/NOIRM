"""Builds the Susanoo (docs/WAVE_MANGEKYO.md): one Blockbench model with every stage in it, and its painted sheet.

    python3 tools/susanoogen/gen_susanoo.py      # then: python3 tools/models/preview.py .../susanoo.bbmodel --size 260

Writes models/bb/susanoo.bbmodel and textures/entity/susanoo/susanoo.png. The sheet is not colour but tone: red is how
bright the chakra is there (edge, middle, core of the user's own colour), green is glow (light of its own), blue is the
material (0 bone, 0.5 flesh, 1 armour), alpha the shape. The shader rendertype_noirm_susanoo turns it into colour.

Bones (the client shows and poses them by name, client/eyes/SusanooRenderer):
  stage 1  spine0..11, rib_l0..6 / rib_r0..6, sternum          stage 2  neck, skull, jaw, arm_l/r > fore > hand > fingers,
  flesh_* (sinew over the bones)                               stage 3  armour_* (cuirass, helmet, mask, plates, skirt)
  weapons w_* (in the hands; the pattern picks): totsuka, yata, bow, blade_r, blade_l, sword, spear, shuriken, floating
Model units are pixels, y up, front toward -z, the giant's right hand at +x.
"""
import math
import os
import sys

import numpy as np
from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
sys.path.insert(0, os.path.join(ROOT, 'tools', 'models'))
import bbmodel as bb  # noqa: E402

MODEL = os.path.join(ROOT, 'src/main/resources/assets/noirm/models/bb/susanoo.bbmodel')
SHEET = os.path.join(ROOT, 'src/main/resources/assets/noirm/textures/entity/susanoo/susanoo.png')
SIZE = 1024
K = 2  # texels per pixel

groups, cubes = {}, []


def group(name, origin, parent=None):
    groups[name] = (name, list(map(float, origin)), parent)
    return name


def box(g, frm, to, mat='bone', origin=None, rot=(0, 0, 0), tag=''):
    lo = [min(a, b) for a, b in zip(frm, to)]
    hi = [max(a, b) for a, b in zip(frm, to)]
    cubes.append(dict(group=g, frm=lo, to=hi, mat=mat, origin=origin, rot=list(rot), tag=tag))


def seg(g, a, b, w, d, mat='bone', over=0.6, up=(0, 0, 1), tag=''):
    """A box along the line a-b, w wide and d deep, turned to lie on it."""
    a, b = np.array(a, float), np.array(b, float)
    y = b - a
    length = np.linalg.norm(y)
    y /= length
    z = np.array(up, float)
    z -= y * (z @ y)
    if np.linalg.norm(z) < 1e-4:
        z = np.array([1.0, 0, 0]) - y * y[0]
    z /= np.linalg.norm(z)
    x = np.cross(y, z)
    rot = bb.euler_from_matrix(np.stack([x, y, z], axis=1).tolist())
    m = (a + b) / 2
    h = length / 2 + over
    box(g, m - [w / 2, h, d / 2], m + [w / 2, h, d / 2], mat, origin=m.tolist(), rot=rot, tag=tag)


def chain(g, pts, widths, mat='bone', depth=None, tag='', up=(0, 0, 1)):
    for i in range(len(pts) - 1):
        w = (widths[i] + widths[i + 1]) / 2
        seg(g, pts[i], pts[i + 1], w, w if depth is None else depth, mat, tag=tag, up=up)


# ------------------------------------------------------------------ stage 1: spine and ribs
group('root', (0, 0, 0))
SP = []
for i in range(12):
    y = 6 + i * 6.7
    z = 11 + 4.0 * math.sin((y - 6) / 80 * math.pi) - (y / 80) * 3
    SP.append((0, y, z))
for i, (x, y, z) in enumerate(SP):
    g = group('spine%d' % i, (x, y, z), 'root')
    r = 3.4 + 1.2 * (1 - i / 11)
    box(g, (-r, y - 2.4, z - 2.6), (r, y + 2.4, z + 2.6))
    box(g, (-1, y - 1.2, z + 2.4), (1, y + 1.4, z + 7), rot=(-22, 0, 0), origin=(0, y, z + 2.4))
    for s in (-1, 1):
        seg(g, (s * r * .8, y, z + .5), (s * (r + 4.5), y + 1, z + 2.6), 2, 1.8)

RIBS = 7
for i in range(RIBS):
    y = 36 + i * 6.4
    k = i / (RIBS - 1)
    rx = 21 + 6.5 * math.sin((0.25 + k * 0.62) * math.pi)
    rz = 15 + 4.5 * math.sin((0.25 + k * 0.6) * math.pi)
    drop = 9 - 3 * k
    for s, side in ((-1, 'l'), (1, 'r')):
        zc = -1.5
        pts, ws = [], []
        n = 9
        end = 2.72 if i > 1 else 2.15  # the two lowest float free
        for j in range(n + 1):
            t = 0.12 + (end - 0.12) * j / n
            px = s * rx * math.sin(t) ** (0.86 if t < 2.9 else 1)
            pz = zc + rz * math.cos(t)
            py = y - drop * (j / n) ** 1.25
            pts.append((px, py, pz))
            ws.append(3.9 - 1.5 * abs(j / n - 0.35))
        pts[0] = (s * 2, y, pts[0][2] - 0.5)
        g = group('rib_%s%d' % (side, i), (s * 2, y, pts[0][2]), 'root')
        chain(g, pts, ws, up=(0, 1, 0), depth=3.0)
g = group('sternum', (0, 60, -18), 'root')
chain(g, [(0, 70, -16), (0, 60, -18.6), (0, 48, -19), (0, 40, -17.4)], [6.5, 5, 4.4, 2])

# ------------------------------------------------------------------ stage 2: shoulders, skull, arms
g = group('neck', (0, 80, 8), 'root')
chain(g, [(0, 78, 8), (0, 84, 6), (0, 91, 3.5)], [7, 6, 6])
for s, side in ((-1, 'l'), (1, 'r')):
    g = group('collar_' + side, (s * 3, 78, -8), 'root')
    chain(g, [(s * 3, 75, -14), (s * 16, 80, -9), (s * 30, 81, 1)], [4, 3.6, 4.4])
    chain(g, [(s * 8, 74, 13), (s * 20, 78, 12), (s * 30, 81, 4)], [8, 6, 5], depth=2.6)
    box(g, (s * 7, 56, 13), (s * 21, 74, 15.2), rot=(0, 0, s * 9), origin=(s * 14, 66, 14))

g = group('skull', (0, 91, 2), 'root')
box(g, (-9.5, 101, -9), (9.5, 113, 10))
box(g, (-8, 112, -7), (8, 115.5, 8))
box(g, (-10.6, 103, -6), (-9, 111, 7)); box(g, (9, 103, -6), (10.6, 111, 7))
box(g, (-9, 105.6, -11), (9, 109, -8.4), rot=(8, 0, 0), origin=(0, 107, -9))          # brow
for s in (-1, 1):
    box(g, (s * 2.2, 106.8, -12.2), (s * 9.6, 109, -9), rot=(0, 0, s * 14), origin=(s * 6, 108, -10))   # angry ridge
    box(g, (s * 8, 95.5, -8.5), (s * 10, 102.5, -1), rot=(0, 0, s * 7), origin=(s * 9, 99, -5))         # cheekbone
    box(g, (s * 5.6, 97, -10.4), (s * 9.2, 101, -7.6), rot=(0, s * 20, 0), origin=(s * 7.4, 99, -9))
    box(g, (s * 2.4, 101.6, -9.7), (s * 8.4, 106, -9.2), 'eye')                                          # the eyes
box(g, (-1.8, 98.5, -11), (1.8, 105.6, -9))
box(g, (-6.4, 94.6, -10), (6.4, 98.6, -2))
for i in range(6):
    x = -5.6 + i * 2.24
    box(g, (x - .85, 92.6, -10.6), (x + .85, 95, -9))
g = group('jaw', (0, 97, -1), 'skull')
for s in (-1, 1):
    seg(g, (s * 9, 98, -1), (s * 7.6, 90, -4), 2.6, 4)
    seg(g, (s * 7.6, 90, -4), (s * 3, 87.6, -10), 3, 3.4)
box(g, (-4.4, 86.2, -11.6), (4.4, 90, -8.4))
for i in range(5):
    x = -4 + i * 2
    box(g, (x - .8, 89.8, -11), (x + .8, 92, -9.8))

ARM = {}
for s, side in ((-1, 'l'), (1, 'r')):
    sh, el, wr = (s * 35, 79, 2), (s * 35, 47, 2), (s * 35, 18, 2)
    a = group('arm_' + side, sh, 'root')
    box(a, (s * 35 - 5, 74, -3), (s * 35 + 5, 84, 7))
    chain(a, [(s * 35, 78, 2), (s * 35, 66, 2), (s * 35, 54, 2), (s * 35, 47, 2)], [6, 4.6, 4.6, 7])
    f = group('fore_' + side, el, a)
    box(f, (s * 35 - 4.4, 43.5, -2), (s * 35 + 4.4, 49.5, 6.6))
    chain(f, [(s * 35 - 2, 46, 2), (s * 35 - 3, 33, 2), (s * 35 - 1.6, 18, 2)], [3.6, 3, 4])
    chain(f, [(s * 35 + 2.4, 46, 2.6), (s * 35 + 3.4, 33, 2.6), (s * 35 + 1.8, 18, 2)], [3, 2.8, 3.4])
    h = group('hand_' + side, wr, f)
    box(h, (s * 35 - 4.6, 10, -1.6), (s * 35 + 4.6, 19, 5.4))
    for n in range(4):
        z = -2.4 + n * 2.7
        fg = group('finger_%s%d' % (side, n), (s * 35, 10.6, z + .6), h)
        ln = (6.4, 7.4, 7, 5.6)[n]
        chain(fg, [(s * 35, 11, z), (s * 35 - s * .6, 11 - ln, z)], [2.5, 2.3])
        f2 = group('tip_%s%d' % (side, n), (s * 35 - s * .6, 11 - ln, z), fg)
        chain(f2, [(s * 35 - s * .6, 11 - ln, z), (s * 35 - s * 2.6, 11 - ln * 1.75, z)], [2.1, 1.3])
    th = group('thumb_' + side, (s * 35 - s * 3, 16, -2), h)
    chain(th, [(s * 35 - s * 3, 16, -2), (s * 35 - s * 6, 11.4, -4.6), (s * 35 - s * 6.4, 6.6, -4.8)], [3, 2.4, 1.5])
    ARM[side] = s

    # sinew over the bones (stage 2 half covers them, stage 3 fills in)
    g = group('flesh_arm_' + side, sh, a)
    box(g, (s * 35 - 7.4, 63, -5.4), (s * 35 + 7.4, 82, 9.4), 'flesh')
    box(g, (s * 35 - 6, 49, -4), (s * 35 + 6, 64, 8), 'flesh')
    g = group('flesh_fore_' + side, el, f)
    box(g, (s * 35 - 6.4, 33, -4.2), (s * 35 + 6.4, 47, 8.2), 'flesh')
    box(g, (s * 35 - 5, 19, -2.6), (s * 35 + 5, 34, 6.6), 'flesh')
    g = group('flesh_hand_' + side, wr, h)
    box(g, (s * 35 - 5.4, 9.6, -3), (s * 35 + 5.4, 18.6, 7), 'flesh')

g = group('flesh_chest', (0, 60, 0), 'root')
box(g, (-25, 58, -15), (25, 82, 13), 'flesh')
box(g, (-22, 40, -14), (22, 59, 12), 'flesh')
box(g, (-17, 20, -11), (17, 41, 12), 'flesh')
for s in (-1, 1):
    box(g, (s * 3, 62, -18.4), (s * 23, 78, -14), 'flesh', rot=(0, s * -7, 0), origin=(s * 12, 70, -15))
g = group('flesh_neck', (0, 82, 5), 'root')
box(g, (-9, 79, -3), (9, 92, 12), 'flesh')
for s in (-1, 1):
    seg(g, (s * 7, 88, 5), (s * 27, 81, 4), 9, 13, 'flesh')
g = group('flesh_head', (0, 91, 2), 'skull')
box(g, (-10.6, 92, -9.4), (10.6, 115, 11), 'flesh')

# ------------------------------------------------------------------ stage 3: the warrior's armour
g = group('armour_chest', (0, 60, 0), 'root')
# a breastplate folded along its middle, then lames that narrow to the waist; the back the same way
for s in (-1, 1):
    box(g, (s * -.6, 63, -20), (s * 28, 81, -15), 'plate', rot=(-6, s * -15, 0), origin=(0, 72, -20))
    box(g, (s * -.6, 63, 14), (s * 28, 82, 18), 'plate', rot=(5, s * 11, 0), origin=(0, 72, 18))
    box(g, (s * 25, 60, -11), (s * 29, 80, 12), 'plate', rot=(0, 0, s * -7), origin=(s * 26, 80, 0))
    box(g, (s * 6, 80.4, -15), (s * 32, 84.4, 16), 'plate', rot=(0, 0, s * -13), origin=(s * 8, 82, 0))   # sloping to the shoulder
    seg(g, (s * 14, 85, -15), (s * 15, 74, -19.6), 7, 3, 'plate')
for n, w in enumerate((25.4, 24, 21.4)):
    y = 63 - n * 8.4
    box(g, (-w, y - 8.6, -18.6 + n * .9), (w, y + .8, -14 + n * .9), 'plate', rot=(5, 0, 0), origin=(0, y, -16 + n))
    box(g, (-w, y - 8.6, 12.6 - n * .8), (w, y + .8, 16.6 - n * .8), 'plate', rot=(-5, 0, 0), origin=(0, y, 14 - n))
    for s in (-1, 1):
        box(g, (s * (w - 1), y - 8.6, -15 + n), (s * (w + 2.4), y + .8, 14 - n), 'plate', rot=(0, 0, s * -4), origin=(s * w, y, 0))
chain(g, [(-11, 82, -17.5), (0, 71, -22.5), (11, 82, -17.5)], [4, 5, 4], 'cord')       # the knotted cord
box(g, (-3.4, 68, -24), (3.4, 74.8, -20), 'cord', rot=(0, 0, 45), origin=(0, 71.4, -22))
for i, (x, y) in enumerate(((-17, 70), (0, 57), (17, 70))):
    box(g, (x - 3.2, y - 3.2, -23.4), (x + 3.2, y + 3.2, -20), 'cord', rot=(0, 0, 45), origin=(x, y, -21))
g = group('armour_collar', (0, 82, 4), 'root')
for s in (-1, 1):
    seg(g, (s * 11, 83, -10), (s * 15, 95, -7), 3, 13, 'plate', up=(1, 0, 0))
    seg(g, (s * 13, 83, 8), (s * 17, 99, 11), 3, 16, 'plate', up=(1, 0, 0))
box(g, (-15, 83, 14), (15, 101, 17), 'plate', rot=(-10, 0, 0), origin=(0, 83, 15))

g = group('armour_head', (0, 91, 2), 'skull')
box(g, (-12.4, 107, -11.6), (12.4, 116, 12.6), 'plate')                                # the helmet's bowl
box(g, (-10.6, 115.6, -9.6), (10.6, 119.6, 10.6), 'plate')
box(g, (-6.6, 119.4, -6), (6.6, 122, 7), 'plate')
box(g, (-13.6, 107.6, -15.6), (13.6, 110, -10.6), 'plate', rot=(12, 0, 0), origin=(0, 109, -11))    # the peak
box(g, (-1.6, 110, -14.4), (1.6, 124.6, -9), 'plate')                                   # the ridge
for s in (-1, 1):
    # neck guards, three lames each side
    for n in range(3):
        box(g, (s * (12 + n * 1.8), 101 - n * 5, -7), (s * (14.6 + n * 1.8), 108 - n * 5, 13.4), 'plate', rot=(0, 0, s * (10 + n * 5)),
            origin=(s * 13, 107 - n * 5, 2))
    # the mask: long cheeks, fangs, eyes that burn under the peak
    box(g, (s * 2, 101.4, -13), (s * 9.6, 104.6, -11.4), 'eye', rot=(0, 0, s * 12), origin=(s * 6, 103, -12))
    box(g, (s * 5.4, 91.4, -13), (s * 11.4, 101.4, -7), 'mask', rot=(0, s * 14, 0), origin=(s * 8, 97, -10))
    box(g, (s * 3.2, 86.4, -14.6), (s * 5, 93, -12.6), 'horn', rot=(6, 0, s * 4), origin=(s * 4, 93, -13.6))
    box(g, (s * 1.4, 104.4, -13.6), (s * 10.4, 107.2, -10.6), 'mask', rot=(0, 0, s * 16), origin=(s * 5, 105.6, -12))
seg(g, (0, 104.6, -11), (0, 99.4, -21.5), 4.2, 4, 'mask')                               # the tengu's nose
seg(g, (0, 99.8, -20.6), (0, 98.4, -25.6), 2.8, 2.6, 'mask')
box(g, (-7, 93.6, -12.8), (7, 98.8, -10), 'mask')
for n in range(3):
    box(g, (-12 - n * 1.4, 102 - n * 5.4, 11 + n * 1.6), (12 + n * 1.4, 109 - n * 5.4, 14 + n * 1.6), 'plate',
        rot=(-10 - n * 5, 0, 0), origin=(0, 107 - n * 5, 12))
# what crowns the helmet tells the warriors apart (SusanooRenderer.CRESTS): sweeping horns, blades swept back, a moon, a flame
g = group('crest_horns', (0, 112, -8), 'armour_head')
for s in (-1, 1):
    chain(g, [(s * 6, 113, -13), (s * 14, 120, -14.4), (s * 20, 130, -13), (s * 22, 142, -9), (s * 20, 152, -4)],
          [5.4, 4.8, 3.8, 2.6, 1.2], 'horn')
g = group('crest_blades', (0, 112, -8), 'armour_head')
for s in (-1, 1):
    for n, (dx, dy, dz) in enumerate(((30, 26, 22), (24, 14, 24), (15, 5, 24))):
        chain(g, [(s * 9, 114 - n * 5, -6), (s * (9 + dx * .55), 114 - n * 5 + dy * .45, dz * .3), (s * (9 + dx), 114 - n * 5 + dy, dz)],
              [5, 3.6, 1.2], 'horn')
g = group('crest_moon', (0, 112, -8), 'armour_head')
chain(g, [(math.sin(t) * 19, 131 - math.cos(t) * 15, -13) for t in np.linspace(-2.5, 2.5, 13)],
      [1.4, 2.8, 4, 5, 6, 6.6, 7, 6.6, 6, 5, 4, 2.8, 1.4], 'horn')
g = group('crest_flame', (0, 112, -8), 'armour_head')
chain(g, [(0, 114, -13), (0, 128, -12), (0, 141, -5), (0, 151, 6)], [8, 7, 4.4, 1.4], 'horn')
for s in (-1, 1):
    chain(g, [(s * 7, 112, -13), (s * 13, 121, -11), (s * 14, 131, -5)], [5, 3.8, 1.2], 'horn')
g = group('armour_jaw', (0, 97, -1), 'jaw')
box(g, (-8, 85, -13.6), (8, 91.4, -6), 'mask')
box(g, (-3, 79, -13), (3, 86, -10), 'mask', rot=(10, 0, 0), origin=(0, 86, -12))
for s in (-1, 1):
    box(g, (s * 4.6, 90.6, -14), (s * 6.4, 96, -12.4), 'horn')

for s, side in ((-1, 'l'), (1, 'r')):
    g = group('armour_shoulder_' + side, (s * 35, 79, 2), 'arm_' + side)
    box(g, (s * 27, 82, -11), (s * 49, 87, 15), 'plate', rot=(0, 0, s * -8), origin=(s * 35, 83, 2))
    box(g, (s * 30, 86, -8), (s * 45, 90, 12), 'plate', rot=(0, 0, s * -8), origin=(s * 35, 83, 2))
    chain(g, [(s * 46, 86, 2), (s * 54, 90, 2), (s * 59, 97, 2)], [5, 3.6, 1.4], 'horn')          # a spur at the point
    for n in range(4):
        o = n * 3.4
        box(g, (s * (45 + o), 74 - n * 7, -13.6 - n), (s * (48.6 + o), 84 - n * 7, 17.6 + n), 'plate', rot=(0, 0, s * (17 + n * 3)),
            origin=(s * (46 + o), 82 - n * 7, 2))
    box(g, (s * 35 - 8, 50, -6.6), (s * 35 + 8, 62, 10.6), 'plate')
    g = group('armour_fore_' + side, (s * 35, 47, 2), 'fore_' + side)
    box(g, (s * 35 - 8, 22, -6.4), (s * 35 + 8, 42, 10), 'plate')
    box(g, (s * 35 - 9, 38, -7.6), (s * 35 + 9, 43, 11), 'plate')
    box(g, (s * 41.4, 20, -4), (s * 45.4, 48, 8), 'plate')
    g = group('armour_hand_' + side, (s * 35, 18, 2), 'hand_' + side)
    box(g, (s * 39, 9, -4), (s * 42, 21, 8), 'plate')

g = group('armour_skirt', (0, 40, 0), 'root')
for n in range(3):
    w = 21 + n * 3.4
    y = 38 - n * 9
    box(g, (-w * .62, y - 9, -17 - n * 2.6), (w * .62, y + 1.4, -14 - n * 2.6), 'plate', rot=(9, 0, 0), origin=(0, y, -15 - n * 2.6))
    box(g, (-w * .66, y - 9, 13 + n * 2.6), (w * .66, y + 1.4, 16 + n * 2.6), 'plate', rot=(-9, 0, 0), origin=(0, y, 14 + n * 2.6))
    for s in (-1, 1):
        box(g, (s * w, y - 9, -12 - n * 2), (s * (w + 3), y + 1.4, 12 + n * 2), 'plate', rot=(0, 0, s * 10), origin=(s * w, y, 0))
box(g, (-22, 36, -18.6), (22, 41.6, 17), 'cord')
g = group('robe', (0, 22, 0), 'root')
for n in range(16):
    a = n / 16 * 2 * math.pi
    b = (n + .5) / 16 * 2 * math.pi
    top = (math.sin(a) * 21, 24, math.cos(a) * 16)
    low = (math.sin(b) * (31 + 4 * (n % 2)), 0.2, math.cos(b) * (25 + 4 * (n % 2)))
    seg(g, low, top, 11.5, 1.6, 'cloth', up=(math.sin(a), 0, math.cos(a)))

# ------------------------------------------------------------------ the weapons
HR, HL = (35, 9, 1), (-35, 9, 1)
g = group('w_totsuka', HR, 'hand_r')
seg(g, (35, 9, 10), (35, 9, -9), 4.6, 4.6, 'cord')
box(g, (28.5, 4.5, -18), (41.5, 13.5, -9), 'plate')                                       # the gourd's mouth
chain(g, [(35, 9, -16), (35, 10.4, -40), (35, 9, -66), (35, 11, -92), (35, 9, -116)], [6, 9.5, 8.6, 6.6, 1.6], 'blade', depth=3.4, up=(1, 0, 0))
chain(g, [(35, 12, -26), (35, 15.6, -46), (35, 13, -64)], [3, 4, 1], 'blade', depth=2.2, up=(1, 0, 0))
g = group('w_sword', HR, 'hand_r')
seg(g, (35, 9, 14), (35, 9, -8), 3.6, 3.6, 'cord')
box(g, (30, 4, -10.4), (40, 14, -8), 'plate')
chain(g, [(35, 9, -10), (35, 9.4, -38), (35, 10.6, -66), (35, 13, -92)], [6.6, 6.2, 5.6, 1.6], 'blade', depth=2.2, up=(1, 0, 0))
for s, side, o in ((1, 'r', HR), (-1, 'l', HL)):
    g = group('w_blade_' + side, o, 'hand_' + side)
    x = 35 * s
    seg(g, (x, 9, 12), (x, 9, -8), 3.8, 3.8, 'cord')
    chain(g, [(x, 9, -6), (x, 12, -30), (x, 9, -54), (x, 13, -76), (x, 9, -96)], [6, 8, 7.6, 6.4, 1.4], 'blade', depth=2.8, up=(1, 0, 0))
    for n in range(3):
        z = -28 - n * 18
        seg(g, (x, 13, z), (x, 19, z - 6), 3, 1.6, 'blade', up=(1, 0, 0))
g = group('w_spear', HR, 'hand_r')
seg(g, (35, 9, 58), (35, 9, -62), 3.2, 3.2, 'horn')
box(g, (31.6, 5.6, -66), (38.4, 12.4, -60), 'cord')
for n in range(4):                                                                        # Shisui's twisting head
    z = -66 - n * 9
    r = 6.4 - n * 1.5
    box(g, (35 - r, 9 - r, z - 10), (35 + r, 9 + r, z), 'blade', rot=(0, 0, 22 * n), origin=(35, 9, z))
g = group('w_yata', HL, 'hand_l')
for n in range(12):
    a = n / 12 * 2 * math.pi
    c, si = math.cos(a), math.sin(a)
    seg(g, (-43.5, 12 + si * 9, 1 + c * 9), (-42.5, 12 + si * 28, 1 + c * 28), 15.4, 2.6, 'mirror', up=(1, 0, 0))
    b = a + math.pi / 12
    seg(g, (-44, 12 + math.sin(a - .27) * 29, 1 + math.cos(a - .27) * 29), (-44, 12 + math.sin(b + .14) * 29, 1 + math.cos(b + .14) * 29), 3.4, 4, 'plate', up=(1, 0, 0))
box(g, (-47, 2, -9), (-42, 22, 11), 'mirror')
for n in range(3):
    a = n / 3 * 2 * math.pi + .5
    y, z = 12 + math.sin(a) * 17, 1 + math.cos(a) * 17
    box(g, (-47.4, y - 3, z - 3), (-44, y + 3, z + 3), 'cord', rot=(math.degrees(a), 0, 0), origin=(-45, y, z))
g = group('w_bow', HL, 'hand_l')
box(g, (-37.6, 2, -2), (-32.4, 16, 4), 'cord')
for s in (-1, 1):
    chain(g, [(-35, 9 + s * 6, 1), (-35, 9 + s * 24, -8), (-35, 9 + s * 42, -7), (-35, 9 + s * 58, 6), (-35, 9 + s * 64, 15)],
          [5.6, 5.4, 4.4, 3, 1.4], 'horn', depth=3.6, up=(1, 0, 0))
    for n in range(3):
        seg(g, (-35, 9 + s * (20 + n * 12), -8), (-35, 9 + s * (24 + n * 12), -17 + n * 2), 3, 1.8, 'blade', up=(1, 0, 0))
g = group('w_arrow', HR, 'hand_r')
seg(g, (35, 9, 10), (35, 9, -72), 2.6, 2.6, 'blade')
seg(g, (35, 9, -70), (35, 9, -86), 7.4, 3, 'blade')
seg(g, (35, 9, -84), (35, 9, -96), 3.4, 2, 'blade')
g = group('w_shuriken', (35, 9, -8), 'hand_r')
for n in range(4):
    a = n / 4 * 2 * math.pi
    c, si = math.cos(a), math.sin(a)
    c2, s2 = math.cos(a + .55), math.sin(a + .55)
    chain(g, [(35 + c * 5, 9 + si * 5, -8), (35 + c * 19, 9 + si * 19, -8), (35 + c2 * 33, 9 + s2 * 33, -8)], [10, 9, 1.4], 'blade', depth=2.8)
box(g, (28, 2, -10.4), (42, 16, -5.6), 'cord', rot=(0, 0, 45), origin=(35, 9, -8))
g = group('w_floating', (0, 92, 26), 'root')
for n in range(5):
    a = (-60 + n * 30) * math.pi / 180
    x, y = math.sin(a), math.cos(a)
    gg = group('w_float%d' % n, (x * 40, 78 + y * 44, 27), g)
    chain(gg, [(x * 38, 78 + y * 40, 27), (x * 46, 78 + y * 52, 27), (x * 62, 78 + y * 74, 27)], [4, 7.6, 1.2], 'blade', depth=2)
g = group('w_magatama', (0, 84, -4), 'root')
for n in range(3):
    a = (-34 + n * 34) * math.pi / 180
    x, z = math.sin(a) * 17, -math.cos(a) * 26
    box(g, (x - 3, 83, z - 2), (x + 3, 89.4, z + 2), 'cord', rot=(0, math.degrees(-a), 28), origin=(x, 86, z))
    seg(g, (x + 1.4, 84, z), (x - 2.4, 79.4, z), 3, 2.6, 'cord')

# ================================================================== paint
rng = np.random.default_rng(54)
sheet = np.zeros((SIZE, SIZE, 4), np.float32)
MAT = dict(bone=0.0, eye=0.1, horn=0.25, flesh=0.5, cloth=0.6, blade=0.75, cord=0.85, mask=0.9, plate=1.0, mirror=1.0)
SHADE = dict(up=.12, north=.05, east=0, west=0, south=-.04, down=-.14)


def smooth(h, w, cell):
    """Soft value noise in 0..1."""
    gh, gw = max(2, int(h / cell) + 2), max(2, int(w / cell) + 2)
    base = rng.random((gh, gw)).astype(np.float32)
    ys, xs = np.linspace(0, gh - 1.001, h), np.linspace(0, gw - 1.001, w)
    y0, x0 = ys.astype(int), xs.astype(int)
    fy, fx = (ys - y0)[:, None], (xs - x0)[None]
    fy, fx = fy * fy * (3 - 2 * fy), fx * fx * (3 - 2 * fx)
    a, b = base[y0][:, x0], base[y0][:, x0 + 1]
    c, d = base[y0 + 1][:, x0], base[y0 + 1][:, x0 + 1]
    return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy


def paint(h, w, mat, side):
    yy, xx = np.mgrid[0:h, 0:w].astype(np.float32)
    v, u = (yy + .5) / h, (xx + .5) / w
    edge = np.minimum(np.minimum(xx, w - 1 - xx), np.minimum(yy, h - 1 - yy))
    n = smooth(h, w, 9) * .6 + smooth(h, w, 3.5) * .4
    tone = np.full((h, w), .5, np.float32)
    glow = np.zeros((h, w), np.float32)
    alpha = np.ones((h, w), np.float32)
    if mat in ('bone', 'horn'):
        across = np.abs(u - .5) * 2 if w < h else np.abs(v - .5) * 2
        tone = .74 - .3 * across ** 2 + (n - .5) * .22
        crack = np.abs(smooth(h, w, 11) - .5) < .016 * K
        tone = np.where(crack, tone - .22, tone)
        if mat == 'horn':
            tone -= .1 + .12 * ((yy + xx * .3) % (6 * K) < 1.2 * K)
    elif mat == 'eye':
        tone[:] = 1
        glow = np.clip(1.1 - np.abs(v - .5) * 1.1, 0, 1)
    elif mat == 'flesh':
        fibre = np.sin((xx + (smooth(h, w, 14) - .5) * 26) * (2 * math.pi / (5.5 * K)))
        tone = .4 + .1 * fibre + (n - .5) * .24
        glow = np.clip((smooth(h, w, 8) - .72) * 1.6, 0, .4)
    elif mat == 'cloth':
        tone = .34 + .4 * (1 - v) + (n - .5) * .4
        fray = 1 - v + (smooth(h, w, 5) - .5) * .55
        alpha = np.clip(np.where(side in ('up', 'down'), 0, fray * 3.2 + .3), 0, 1) * np.ones_like(v)
        glow = np.clip((n - .7), 0, 1) * .7
    elif mat == 'blade':
        along = v if h > w else u
        across = np.abs((u if h > w else v) - .5) * 2
        tone = .95 - .45 * across ** 1.6 + .1 * np.sin(along * 20 + n * 6)
        glow = np.clip(.75 - across, 0, 1) * .9
    elif mat in ('plate', 'mirror', 'mask', 'cord'):
        tone = .44 + .12 * (1 - v) + (n - .5) * .13
        if mat == 'plate' and w > 14 * K and h > 7 * K:
            lame = (yy % (4.6 * K)) / (4.6 * K)
            tone += .1 * (1 - lame) - .1 * (lame > .84)
            lace = ((xx + (yy // (4.6 * K)) * 2 * K) % (6 * K) < 1.3 * K) & (lame > .5)
            tone = np.where(lace, tone + .2, tone)
        if mat == 'mirror':
            r = np.hypot(u - .5, v - .5)
            tone += .2 * np.cos(r * 26)
            glow = np.clip(.35 - np.abs(r - .3) * 3, 0, 1)
        if mat == 'cord':
            tone += .16 + .1 * np.sin((xx + yy) * (2 * math.pi / (4 * K)))
        if mat == 'mask':
            tone += .12
        rim = edge < 1.4 * K
        lit = rim & ((yy < 1.4 * K) | (xx < 1.4 * K))
        tone = np.where(rim, np.where(lit, tone + .3, tone - .2), tone)
        tone = np.where((edge >= 1.4 * K) & (edge < 2.1 * K), tone - .13, tone)
    tone = tone + SHADE[side]
    return np.stack([np.clip(tone, 0, 1), np.clip(glow, 0, 1), np.full((h, w), MAT[mat], np.float32), alpha], -1)


faces = []
for ci, c in enumerate(cubes):
    dx, dy, dz = (c['to'][i] - c['frm'][i] for i in range(3))
    for side, (w, h) in dict(north=(dx, dy), south=(dx, dy), east=(dz, dy), west=(dz, dy), up=(dx, dz), down=(dx, dz)).items():
        faces.append((ci, side, max(2, int(math.ceil(w * K))), max(2, int(math.ceil(h * K)))))
faces.sort(key=lambda f: (-f[3], -f[2], f[0], f[1]))
x = y = row = 0
uvs, painted = {}, {}
for ci, side, w, h in faces:
    twin = (cubes[ci]['mat'], side if side in ('up', 'down') else 'side', w, h)  # mirrored parts share their paint
    if twin in painted:
        uvs[(ci, side)] = painted[twin]
        continue
    if x + w + 1 > SIZE:
        x, y, row = 0, y + row + 1, 0
    if y + h > SIZE:
        raise SystemExit('the sheet is full: %d faces placed' % len(uvs))
    sheet[y:y + h, x:x + w] = paint(h, w, cubes[ci]['mat'], side)
    uvs[(ci, side)] = painted[twin] = [x, y, x + w, y + h]
    x += w + 1
    row = max(row, h)
print('%d bones, %d cubes, sheet used to row %d of %d' % (len(groups), len(cubes), y + row, SIZE))
os.makedirs(os.path.dirname(SHEET), exist_ok=True)
Image.fromarray((sheet * 255 + .5).astype(np.uint8), 'RGBA').save(SHEET)

doc = bb.new_model('susanoo', SIZE, SIZE)
bb.add_texture(doc, SHEET, relative_path='../../textures/entity/susanoo/susanoo.png')
made = {}
for name, origin, parent in groups.values():
    made[name] = bb.add_group(doc, name, origin=origin, parent=made[parent] if parent else None)
for i, c in enumerate(cubes):
    bb.add_cube(doc, made[c['group']], '%s_%d' % (c['group'], i), c['frm'], c['to'], origin=c['origin'], rotation=c['rot'],
                faces={s: uvs[(i, s)] for s in bb.SIDES})
bb.save(doc, MODEL)
