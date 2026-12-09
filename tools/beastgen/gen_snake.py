#!/usr/bin/env python3
"""gen_snake.py - Orochimaru's snakes (wave "Orochimaru", docs/WAVE_OROCHIMARU.md): writes models/bb/snake.bbmodel,
textures/entity/snake/snake.png and snake_glow.png. One model for every snake (orochimaru/Snake): the wild snake, the
partner, the battle snake, the giant and the White Snake. The renderer scales it per kind and tints it (the texture is
pale so the tint carries the colour: green-brown wild, slate partner, deep purple giant, bone white for the true form).

A long body of ten chained segments (each one the child of the one before, so the renderer bends them into a slither),
tapering to the tail; a flat wedge head with a hinged jaw, a forked tongue and slit eyes on the sides. Diamond scales
along the back, a pale banded belly. Seeded: reruns give the same bytes.

    python3 tools/beastgen/gen_snake.py
    python3 tools/models/preview.py src/main/resources/assets/noirm/models/bb/snake.bbmodel
"""
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import beastkit as bk  # noqa: E402
from beastkit import hx  # noqa: E402

ID = 'snake'
SEGMENTS = 10
SEG_LEN = 3.2
PALETTE = {
    'fur': [hx('2A2826'), hx('6E6A62'), hx('A8A296'), hx('CEC8BA'), hx('ECE6D8')],     # pale scales (tinted per kind)
    'belly': [hx('3A3630'), hx('B8B0A0'), hx('DCD4C2'), hx('EEE8D8'), hx('FAF6EC')],
    'mouth': [hx('140808'), hx('3A1414'), hx('7A2E30'), hx('9A4448'), hx('B4605E')],
    'tongue': [hx('200808'), hx('5A1018'), hx('9A2030'), hx('C03444'), hx('E05A66')],
    'nose': [hx('0E0C08'), hx('1A1610'), hx('262018'), hx('3A3226'), hx('5A4E3E')],
    'mark': [hx('141210'), hx('2E2A24'), hx('4A443A'), hx('5E5648'), hx('786E5E')],
    'claw': [hx('1E1612'), hx('3E3020'), hx('5E4A30'), hx('7E6644'), hx('9E845C')],
    'bone': [hx('3A3226'), hx('BDB49A'), hx('E6E0CC'), hx('F8F4E8'), hx('FFFFFF')],
}
EYE_COLOURS = dict(sclera=hx('3A2E08'), iris=hx('E8C030'), iris_light=hx('FFE070'), pupil=hx('080604'), glow=hx('FFD24A'))


class SnakeKit(bk.Kit):
    def paint_eye(self, rgb, alpha, glow, tw, th, side_name):
        """A snake's eye: an amber-yellow iris filling the eye, a thin black vertical slit, one highlight, a glow."""
        e = self.eyes
        U, V = np.meshgrid((np.arange(tw) + 0.5) / tw, (np.arange(th) + 0.5) / th)
        x, y = U * 2 - 1, V * 2 - 1
        r = np.hypot(x * 1.05, y)
        ball = r < 0.98
        rgb[ball] = e['sclera']
        alpha[ball] = 255
        iris = r < 0.86
        rgb[iris] = e['iris']
        rgb[iris & (y < -0.3)] = e['iris_light']
        slit = iris & (np.abs(x) < 0.14 + 0.06 * (1 - np.abs(y)))
        rgb[slit] = e['pupil']
        rgb[iris & (np.hypot(x + 0.4, y + 0.42) < 0.13)] = hx('FFFFFF')
        g = iris & ~slit
        glow[g, :3] = e['glow']
        glow[g, 3] = 120


def scales(c, P, side, U, V):
    """Diamonds down the back: a lattice in (x, z) whose cells alternate, only on the upper half of the body."""
    if c['mat'] != 'fur':
        return None
    zc = P[..., 2] / 2.4
    xc = P[..., 0] / 1.6
    d = np.abs((zc - np.floor(zc)) - 0.5) + np.abs((xc - np.floor(xc + 0.5 * np.floor(zc))) - 0.5)
    return (d < 0.28) & (P[..., 1] > 1.1)


def special(c, side, rgb, U, V, P, kit):
    """The belly bands underneath and low on the flanks, the jaw's mouth line, darker diamonds on the back."""
    n = c['name']
    if c['mat'] == 'fur':
        if side == 'down':
            band = (np.sin(P[..., 2] * 2.6) > 0.55)
            rgb[...] = kit.palette['belly'][2]
            rgb[band] = kit.palette['belly'][1]
        elif side in ('east', 'west'):
            low = V > 0.72
            rgb[low] = kit.palette['belly'][2]
        m = scales(c, P, side, U, V)
        if m is not None and m.any():
            rgb[m] = rgb[m] * 0.55 + kit.palette['fur'][0] * 0.45
    if n == 'jaw' and side in ('north', 'east', 'west'):
        rgb[V < 0.25] = kit.palette['mouth'][2]
    if n == 'skull' and side == 'down':
        rgb[...] = kit.palette['mouth'][2]


def build(kit):
    g, c = kit.group, kit.cube
    g('root', [0, 0, 0])
    z0 = -13.0
    # the body: segment 0 is the neck (the head's parent); each next one hangs off the one before
    for i in range(SEGMENTS):
        z = z0 + i * SEG_LEN
        parent = 'root' if i == 0 else 'seg%d' % (i - 1)
        g('seg%d' % i, [0, 1.4, z], parent=parent)
        w = 3.8 - i * 0.27
        h = w * 0.78
        c('seg%d' % i, 'body%d' % i, [-w / 2, 0, z - 0.1], [w / 2, h, z + SEG_LEN + 0.15], mat='fur',
          form=([0, h / 2, z + SEG_LEN / 2], [w / 2, h / 2, SEG_LEN]), density=0.75)
    c('seg%d' % (SEGMENTS - 1), 'tip', [-0.4, 0, z0 + SEGMENTS * SEG_LEN], [0.4, 0.7, z0 + SEGMENTS * SEG_LEN + 2.2], mat='fur')
    # the head: a flat wedge, wider at the back, on the neck
    g('head', [0, 1.6, -13], parent='seg0')
    g('jaw', [0, 0.9, -13.6], parent='head')
    g('tongue', [0, 0.9, -20.4], parent='head')
    c('head', 'skull', [-2.3, 0.8, -18.6], [2.3, 3.4, -12.8], mat='fur', ink=[('y', 'min', 1.5)],
      form=([0, 2.1, -15.7], [2.3, 1.3, 2.9]))
    c('head', 'snout', [-1.6, 0.8, -20.6], [1.6, 2.6, -18.6], mat='fur', ink=[('y', 'min', 1.5)])
    c('head', 'brow_l', [1.5, 3.0, -17.8], [2.5, 3.6, -15.4], mat='fur')
    c('head', 'brow_r', [-2.5, 3.0, -17.8], [-1.5, 3.6, -15.4], mat='fur')
    c('head', 'nostril_l', [0.5, 2.3, -20.7], [1.1, 2.6, -20.5], mat='nose', outline=True)
    c('head', 'nostril_r', [-1.1, 2.3, -20.7], [-0.5, 2.6, -20.5], mat='nose', outline=True)
    c('head', 'eye_l', [2.25, 2.0, -17.6], [2.45, 3.1, -16.0], mat='eye', sides={'east'})
    c('head', 'eye_r', [-2.45, 2.0, -17.6], [-2.25, 3.1, -16.0], mat='eye', sides={'west'})
    c('jaw', 'jaw', [-2.0, 0.0, -20.2], [2.0, 0.9, -13.2], mat='fur', ink=[('y', 'max', 1.5)])
    c('jaw', 'fang_l', [1.1, 0.9, -20.0], [1.5, 1.6, -19.6], mat='bone', outline=True)
    c('jaw', 'fang_r', [-1.5, 0.9, -20.0], [-1.1, 1.6, -19.6], mat='bone', outline=True)
    c('tongue', 'tongue', [-0.25, 0.75, -23.0], [0.25, 0.95, -20.2], mat='tongue')
    c('tongue', 'fork_l', [0.05, 0.75, -23.9], [0.45, 0.95, -22.9], mat='tongue')
    c('tongue', 'fork_r', [-0.45, 0.75, -23.9], [-0.05, 0.95, -22.9], mat='tongue')


def main():
    kit = SnakeKit(ID, k=4, palette=PALETTE, markings=scales, special=special, eyes=EYE_COLOURS, group_dir='snake', seed=11)
    build(kit)
    res, w = kit.write()
    print('snake: %d cubes, %dx%d texture' % (len(kit.cubes), w, w))


if __name__ == '__main__':
    main()
