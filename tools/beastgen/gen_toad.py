#!/usr/bin/env python3
"""gen_toad.py - the toads of Mount Myōboku (docs/entities/toad.md): writes models/bb/toad.bbmodel,
textures/entity/toad/toad.png and toad_glow.png. One model for every kind of toad (summon/Toad); the renderer scales it
per kind and shows the vest (chief, battle toad) or the cape (elders) only where they belong.

A squat, wide toad: a round trunk, a broad flat head with the eyes high on top, a wide jaw and a throat sac, short front
legs and folded back legs with long flat feet. Warty olive-brown skin (warts as 3D spots: they line up across cubes),
a cream belly, amber eyes with a horizontal bar pupil. Seeded: reruns give the same bytes.

    python3 tools/beastgen/gen_toad.py
    python3 tools/models/preview.py src/main/resources/assets/noirm/models/bb/toad.bbmodel
"""
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import beastkit as bk  # noqa: E402
from beastkit import hx, dilate  # noqa: E402

ID = 'toad'
PALETTE = {
    'fur': [hx('231C10'), hx('4E4224'), hx('7A6A3A'), hx('A08C52'), hx('C8B47A')],
    'belly': [hx('3A2E1C'), hx('A8956A'), hx('D8C79A'), hx('ECDDB4'), hx('F8F0D8')],
    'plate': [hx('1E0E0C'), hx('5A2018'), hx('8A3222'), hx('A84A32'), hx('C86A4A')],   # the vest
    'cloth': [hx('101418'), hx('222A34'), hx('34404E'), hx('4A5868'), hx('66788C')],   # the elders' cape
    'claw': [hx('1E1612'), hx('3E3020'), hx('5E4A30'), hx('7E6644'), hx('9E845C')],
    'mark': [hx('140E06'), hx('2E2410'), hx('4A3C20'), hx('5E4E2C'), hx('786640')],
    'mouth': [hx('140808'), hx('2A1010'), hx('5A2A26'), hx('6A3430'), hx('7A4038')],
    'nose': [hx('0E0C08'), hx('1A1610'), hx('262018'), hx('3A3226'), hx('5A4E3E')],
    'bone': [hx('3A3226'), hx('BDB49A'), hx('E6E0CC'), hx('F8F4E8'), hx('FFFFFF')],
}
EYE_COLOURS = dict(sclera=hx('1A1408'), iris=hx('E0A030'), iris_light=hx('F6CC66'), pupil=hx('0C0A06'), glow=hx('FFC850'))


class ToadKit(bk.Kit):
    def paint_eye(self, rgb, alpha, glow, tw, th, side_name):
        """A round-ish toad eye: dark rim, amber iris, a black horizontal bar pupil, one highlight, a faint glow."""
        e = self.eyes
        U, V = np.meshgrid((np.arange(tw) + 0.5) / tw, (np.arange(th) + 0.5) / th)
        x, y = U * 2 - 1, V * 2 - 1
        r = np.hypot(x, y * 1.1)
        ball = r < 0.98
        rgb[ball] = e['sclera']
        alpha[ball] = 255
        iris = r < 0.8
        rgb[iris] = e['iris']
        rgb[iris & (y < -0.25)] = e['iris_light']
        pupil = iris & (np.abs(y) < 0.2) & (np.abs(x) < 0.62)
        rgb[pupil] = e['pupil']
        rgb[iris & (np.hypot(x + 0.35, y + 0.4) < 0.14)] = hx('FFFFFF')
        g = iris & ~pupil
        glow[g, :3] = e['glow']
        glow[g, 3] = 90


def warts(c, P, side, U, V):
    """Warts on the back and the head: hashed spots on a 3D lattice (they line up across cubes); not on the belly."""
    if c['mat'] != 'fur':
        return None
    cell = 2.2
    q = np.floor(P / cell)
    h = np.sin(q[..., 0] * 12.9898 + q[..., 1] * 78.233 + q[..., 2] * 37.719) * 43758.5453
    h = h - np.floor(h)
    centre = (q + 0.5 + (h[..., None] - 0.5) * 0.5) * cell
    d = np.linalg.norm(P - centre, axis=-1)
    return (h > 0.45) & (d < 0.55 + 0.35 * h) & (P[..., 1] > 4.0)


def special(c, side, rgb, U, V, P, kit):
    """The mouth line along the jaw, light rims on the warts, the throat's pale stripes, the toes' dark tips."""
    n = c['name']
    if n.startswith('jaw') and side in ('north', 'east', 'west'):
        top = V < 0.22
        rgb[top] = kit.palette['mouth'][2]
    if n.startswith('throat') and side in ('north', 'down'):
        stripes = (np.sin(P[..., 0] * 3.0) > 0.7)
        rgb[stripes] = rgb[stripes] * 0.85 + kit.palette['belly'][4] * 0.15
    if n.startswith('toe') and side != 'up':
        tip = (U > 0.7) if side in ('east', 'west') else (V > 0.6)
        rgb[tip] = kit.palette['claw'][2]
    if c['mat'] == 'fur':
        m = warts(c, P, side, U, V)
        if m is not None and m.any():
            rim = dilate(m, 1) & ~m
            rgb[rim] = rgb[rim] * 0.6 + kit.palette['fur'][4] * 0.4


def build(kit):
    g, c = kit.group, kit.cube
    g('root', [0, 0, 0])
    g('body', [0, 6, 2], parent='root')
    g('belly', [0, 5, 1], parent='body')
    g('head', [0, 8, -4], parent='body')
    g('jaw', [0, 7, -3], parent='head')
    g('throat', [0, 6, -5], parent='head')
    g('eye_l', [2.4, 11.4, -5.2], parent='head')
    g('eye_r', [-2.4, 11.4, -5.2], parent='head')
    g('vest', [0, 6, 2], parent='body')
    g('cape', [0, 10, 4], parent='body')
    for s, sx in (('l', 1), ('r', -1)):
        g('arm_' + s, [4 * sx, 6, -3], parent='root')
        g('hand_' + s, [4.6 * sx, 1.2, -4.2], parent='arm_' + s)
        g('thigh_' + s, [5 * sx, 5, 4], parent='root')
        g('shin_' + s, [7.2 * sx, 3.4, 1.5], parent='thigh_' + s)
        g('foot_' + s, [6.8 * sx, 0.6, 4.6], parent='shin_' + s)
    # ---- the trunk: wide and squat, highest over the hips
    kit.ellipsoid('body', 'trunk', [0, 6.2, 2.0], [6.4, 4.4, 6.8], 4, mat='fur', density=0.8)
    kit.ellipsoid('belly', 'belly', [0, 4.2, 0.4], [5.0, 2.6, 5.2], 3, mat='belly', density=0.6)
    # ---- the head: broad and flat, wider than long
    kit.ellipsoid('head', 'skull', [0, 8.6, -5.0], [5.6, 2.8, 4.2], 3, mat='fur', density=0.8)
    c('head', 'brow_l', [1.6, 9.8, -8.4], [4.6, 10.8, -4.0], mat='fur', ink=[('y', 'min', 1.5)])
    c('head', 'brow_r', [-4.6, 9.8, -8.4], [-1.6, 10.8, -4.0], mat='fur', ink=[('y', 'min', 1.5)])
    c('head', 'snout', [-3.4, 7.6, -9.4], [3.4, 9.8, -7.6], mat='fur', ink=[('y', 'min', 2)])
    c('head', 'nostril_l', [0.9, 9.3, -9.6], [1.7, 9.8, -9.3], mat='nose', outline=True)
    c('head', 'nostril_r', [-1.7, 9.3, -9.6], [-0.9, 9.8, -9.3], mat='nose', outline=True)
    c('jaw', 'jaw', [-5.0, 6.0, -9.2], [5.0, 7.6, -3.0], mat='fur', ink=[('y', 'max', 2)])
    kit.ellipsoid('throat', 'throat', [0, 5.6, -5.6], [3.6, 1.4, 3.0], 2, mat='belly', density=0.7)
    for s, sx in (('l', 1), ('r', -1)):
        # the eyes: bumps high on the head, the eye panel on their front and outer side
        c('eye_' + s, 'eyebump_' + s, [2.4 * sx - 1.5, 10.2, -6.6], [2.4 * sx + 1.5, 12.8, -4.0], mat='fur')
        c('eye_' + s, 'eye_' + s, [2.4 * sx - 1.35, 10.4, -6.75], [2.4 * sx + 1.35, 12.6, -6.6], mat='eye', sides={'north'})
        # front legs: short and bowed, hands splayed on the ground
        c('arm_' + s, 'upperarm_' + s, [4.6 * sx - 1.1, 1.4, -4.8], [4.6 * sx + 1.1, 6.4, -2.8], mat='fur', rotation=(0, 0, -12 * sx),
          origin=[4 * sx, 6, -3])
        c('hand_' + s, 'hand_' + s, [4.6 * sx - 1.6, 0.0, -6.4], [4.6 * sx + 1.6, 1.2, -3.4], mat='fur')
        for t in range(3):
            tx = 4.6 * sx + (t - 1) * 1.1
            c('hand_' + s, 'toe_h%s%d' % (s, t), [tx - 0.4, 0.0, -7.4], [tx + 0.4, 0.8, -6.2], mat='fur')
        # back legs: a fat thigh folded forward, the shin back, a long flat foot
        c('thigh_' + s, 'thigh_' + s, [5.2 * sx - 1.9, 2.6, 0.2], [5.2 * sx + 1.9, 7.2, 7.0], mat='fur', fringe=False,
          form=([5.2 * sx, 4.9, 3.6], [2.4, 2.6, 3.8]))
        c('shin_' + s, 'shin_' + s, [7.2 * sx - 1.0, 0.8, 1.0], [7.2 * sx + 1.0, 4.0, 5.6], mat='fur')
        c('foot_' + s, 'foot_' + s, [6.8 * sx - 1.4, 0.0, -1.6], [6.8 * sx + 1.4, 0.8, 5.6], mat='fur')
        for t in range(3):
            tx = 6.8 * sx + (t - 1) * 1.2
            c('foot_' + s, 'toe_f%s%d' % (s, t), [tx - 0.4, 0.0, -3.0], [tx + 0.4, 0.7, -1.4], mat='fur')
    # ---- the chief's vest and the elders' cape (shown by kind)
    c('vest', 'vest_back', [-6.0, 4.2, 2.0], [6.0, 10.8, 9.2], mat='plate', ink=[('y', 'min', 2)], density=0.7)
    c('vest', 'vest_side_l', [5.6, 3.8, -3.0], [6.8, 9.8, 7.0], mat='plate', density=0.7)
    c('vest', 'vest_side_r', [-6.8, 3.8, -3.0], [-5.6, 9.8, 7.0], mat='plate', density=0.7)
    c('cape', 'cape', [-5.0, 3.0, 7.6], [5.0, 10.6, 8.6], mat='cloth', rotation=(-12, 0, 0), origin=[0, 10.6, 8.1], density=0.7)
    c('cape', 'collar', [-4.4, 9.8, 3.0], [4.4, 11.0, 8.4], mat='cloth', ink=[('y', 'min', 1.5)], density=0.7)


def main():
    kit = ToadKit(ID, k=4, palette=PALETTE, markings=warts, special=special, eyes=EYE_COLOURS, group_dir='toad', seed=7)
    build(kit)
    res, w = kit.write()
    print('toad: %d cubes, %dx%d texture' % (len(kit.cubes), w, w))


if __name__ == '__main__':
    main()
