#!/usr/bin/env python3
"""gen_wild.py - the new land's animals (Senrigan): writes models/bb/<kind>.bbmodel and textures/entity/wild/<kind>.png under
src/senrigan/resources/assets/senrigan. Bodies, colours and faces are NOIRM's own, after real animals: a boar (and its striped
young), a tanuki, a snow monkey, a giant salamander and a giant centipede.

One renderer moves them (com.senrigan.client.wild.WildRenderer) by the names of their bones: root, body, neck, head, jaw,
leg_fl/fr/bl/br with shin_ and foot_, arm_l/r with fore_, tail0.., ear_l/r, seg0.. with legs.

    python3 tools/landgen/gen_wild.py [kind ...]
    python3 tools/models/preview.py src/senrigan/resources/assets/senrigan/models/bb/boar.bbmodel
"""
import math
import os
import sys

import numpy as np

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, os.path.join(HERE, '..', 'beastgen'))
import beastkit as bk  # noqa: E402
from beastkit import hx  # noqa: E402
from gen_wheel import bar, bez, both, chain, ramp, spike, v3  # noqa: E402
from gen_wheel import loft as loft_up  # noqa: E402

ASSETS = os.path.join(bk.ROOT, 'src/senrigan/resources/assets/senrigan')
EYES = dict(sclera=hx('140E0C'), iris=hx('3A2417'), iris_light=hx('7A5230'), pupil=hx('060405'), glow=hx('000000'))
COMMON = {
    'bone': ramp('4A3E2C', 'B8AA88', 'E2D8BE', 'F4EEDC', 'FFFFFA'),
    'mouth': ramp('200C0C', '4A181A', '8A3A3C', 'B05A58', 'D08A84'),
    'nose': ramp('08080A', '14121A', '241F28', '3C3642', '6E6878'),
    'claw': ramp('0C0A0A', '1E1A1A', '322C2A', '4A423E', '7A6E66'),
}


def loft(kit, group, name, stations, n, **kw):
    """gen_wheel's loft wants its stations from front to back."""
    loft_up(kit, group, name, sorted(stations), n, **kw)


class WildKit(bk.Kit):
    """beastkit with an animal's eye: dark and round, with a light in it."""

    def __init__(self, id, k, palette, markings, special=None, eyes=None, seed=1):
        super().__init__(id, k, palette, markings, special, eyes or EYES, 'wild', seed)
        self.model_path = os.path.join(ASSETS, 'models/bb', id + '.bbmodel')
        self.tex_dir = os.path.join(ASSETS, 'textures/entity/wild')
        self.tex = os.path.join(self.tex_dir, id + '.png')
        self.glow = os.path.join('/tmp', id + '_glow.png')
        self.rel = '../../textures/entity/wild/%s.png' % id
        os.makedirs(os.path.dirname(self.model_path), exist_ok=True)

    def paint_eye(self, rgb, alpha, glow, tw, th, side_name):
        e = self.eyes
        U, V = np.meshgrid((np.arange(tw) + .5) / tw * 2 - 1, (np.arange(th) + .5) / th * 2 - 1)
        r = np.hypot(U, V)
        ball = r < 1
        rgb[ball] = e['sclera']
        alpha[ball] = 255
        rgb[ball & (r < .78)] = e['iris']
        rgb[ball & (r < .78) & (V > .15)] = e['iris_light']
        rgb[np.hypot(U, V) < .42] = e['pupil']
        rgb[np.hypot(U + .32, V + .38) < .26] = hx('FFFFFF')


def eye(kit, group, name, at, size, sx):
    x, y, z = at
    kit.cube(group, name, [x - .03, y - size, z - size], [x + .03, y + size, z + size], mat='eye', sides={'east' if sx > 0 else 'west'}, density=2.4)


def eye_front(kit, group, name, at, size, turn=0):
    x, y, z = at
    kit.cube(group, name, [x - size, y - size, z - .03], [x + size, y + size, z + .03], mat='eye', sides={'north'}, density=2.4, rotation=(0, turn, 0), origin=[x, y, z])


def leg(kit, name, hip, knee, ankle, radii, foot, mat='fur', low='sock', slices=2, parent='root', hoof=False, toes=3):
    """A leg by its joints; foot: half width, height, length ahead."""
    hip, knee, ankle = v3(*hip), v3(*knee), v3(*ankle)
    r0, r1, r2 = radii
    kit.group('leg_' + name, list(hip), parent=parent)
    kit.group('shin_' + name, list(knee), parent='leg_' + name)
    kit.group('foot_' + name, list(ankle), parent='shin_' + name)
    chain(kit, 'leg_' + name, 'leg_' + name, bez([hip + v3(0, r0 * .4, 0), (hip + knee) / 2, knee], slices), r0, r1 * 1.2, mat, flat=1.15, density=.9)
    chain(kit, 'shin_' + name, 'shin_' + name, bez([knee, (knee + ankle) / 2, ankle], slices), r1, r2, low, flat=1.05, density=.9)
    x, y, z = ankle
    w, h, d = foot
    if hoof:
        for s in (-1, 1):
            kit.cube('foot_' + name, 'hoof_%s%d' % (name, s), [x + s * w * .5 - w * .44, 0, z - d], [x + s * w * .5 + w * .44, h, z + d * .5], mat='claw')
        kit.cube('foot_' + name, 'pastern_' + name, [x - w * .8, h * .8, z - d * .6], [x + w * .8, y + .4, z + d * .45], mat=low)
    else:
        kit.cube('foot_' + name, 'paw_' + name, [x - w, 0, z - d], [x + w, h, z + d * .5], mat=low, ink=[('y', 'min', 1.2)])
        kit.cube('foot_' + name, 'wrist_' + name, [x - w * .8, h * .7, z - d * .45], [x + w * .8, y + .5, z + d * .4], mat=low)
        for i in range(toes):
            k = (i - (toes - 1) / 2) / max(1, (toes - 1) / 2)
            cx = x + k * w * .7
            kit.cube('foot_' + name, 'nail_%s%d' % (name, i), [cx - w * .16, 0, z - d - .45], [cx + w * .16, h * .5, z - d + .2], mat='claw')


# ------------------------------------------------------------------------------------------------- the boar

def boar(young=False):
    """A wedge: all head and shoulder, high in front and small behind, with a ridge of bristles and tusks that curl up."""
    if young:
        pal = dict(COMMON, fur=ramp('3A2212', '6E4422', '9A6632', 'B8834A', 'DDB47C'), belly=ramp('4A3018', '9A7448', 'C49E6C', 'DCBC8C', 'F0DCB8'),
                   sock=ramp('2A180C', '4E3018', '704826', '8A5E36', 'AE8250'), mark=ramp('5A3818', 'C09458', 'E8CA92', 'F4DDB0', 'FFF2D4'), plate=ramp('2A180C', '4E3018', '704826', '8A5E36', 'AE8250'),
                   snout=ramp('2C1A14', '5C3C32', '86594C', 'A47466', 'C89C8C'))
    else:
        pal = dict(COMMON, fur=ramp('140E0A', '30221A', '4E392A', '6A5040', '9A7E66'), belly=ramp('1C1410', '443428', '6A5442', '86705C', 'AE9A84'),
                   sock=ramp('0A0808', '1A1412', '2A201C', '3C302A', '5C4C42'), mark=ramp('0A0806', '1E1610', '30241A', '463628', '6A5440'), plate=ramp('0A0706', '1C1410', '2E221A', '4A392C', '8A7058'),
                   snout=ramp('1C1210', '40302C', '665048', '82685E', 'A88C80'))

    def markings(c, P, side, U, V):
        if c['mat'] != 'fur' or not c['name'].startswith(('trunk', 'neck')):
            return None
        if young:  # the stripes a piglet wears
            a = np.arctan2(np.abs(P[..., 0]), P[..., 1] - 7.0)
            return (np.abs((a * 3.3 + .08 * np.sin(P[..., 2] * 1.3)) % 1.0 - .5) < .19) & (P[..., 1] > 7.4)
        return (np.sin(P[..., 2] * 1.7 + P[..., 1] * 2.2) * np.sin(P[..., 1] * 1.1 - P[..., 2] * .6) > .72) & (P[..., 1] > 9)

    kit = WildKit('boar_young' if young else 'boar', 4, pal, markings, None, seed=31)
    g, c = kit.group, kit.cube
    g('root', [0, 0, 0])
    g('body', [0, 9.5, 2], 'root')
    loft(kit, 'body', 'trunk', [(-7.5, 11.0, 3.6, 4.6), (-4.5, 11.4, 4.5, 5.4), (-1, 10.9, 4.5, 5.0), (4, 10.0, 4.0, 4.3), (8.0, 9.6, 3.5, 3.9), (10.4, 9.4, 2.2, 2.8)], 8, density=.8)
    for s, sx in both():
        kit.ellipsoid('body', 'shoulder_' + s, [3.6 * sx, 10.4, -4.4], [1.5, 4.0, 2.9], 3, density=.8)
        kit.ellipsoid('body', 'haunch_' + s, [2.9 * sx, 9.4, 7.0], [1.4, 3.5, 2.9], 3, density=.8)
    if not young:
        for i in range(11):  # the ridge
            z = -8.6 + i * 1.55
            y = float(np.interp(z, (-9, -4.5, 0, 6, 9), (15.0, 16.6, 15.7, 14.0, 12.8)))
            far = 2.9 * math.sin(math.pi * (i + 1.4) / 12.6) + .5
            spike(kit, 'body', 'ridge_%d' % i, (0, y - .6, z), (.25 * (-1) ** i, y + far, z + far * .75), .62, 'plate', 1.5, 2)
    g('tail0', [0, 11.0, 10.0], 'body')
    chain(kit, 'tail0', 'tail', bez([(0, 11.0, 9.8), (0, 10.6, 11.8), (0, 7.2, 11.9)], 3), .42, .28, 'fur')
    c('tail0', 'tuft', [-.7, 5.0, 11.4], [.7, 7.6, 12.6], mat='plate', fringe=True)
    g('neck', [0, 11.6, -6.4], 'body')
    loft(kit, 'neck', 'neck', [(-6.2, 11.4, 3.7, 4.7), (-9.4, 11.0, 3.4, 4.2)], 2, density=.85)
    g('head', [0, 11.0, -8.8], 'neck')
    loft(kit, 'head', 'skull', [(-8.8, 11.2, 3.3, 3.9), (-11.0, 10.8, 3.1, 3.4), (-13.0, 10.0, 2.4, 2.6)], 3, density=1)
    loft(kit, 'head', 'snout', [(-13.0, 9.4, 1.95, 2.0), (-16.6, 8.5, 1.6, 1.6)], 3, density=1, corner=False)
    c('head', 'disc', [-1.75, 6.9, -17.3], [1.75, 10.1, -16.5], mat='snout', outline=True)
    for s, sx in both():
        c('head', 'nostril_' + s, [min(.35 * sx, 1.1 * sx), 8.2, -17.36], [max(.35 * sx, 1.1 * sx), 9.2, -17.2], mat='nose')
        eye(kit, 'head', 'eye_' + s, (3.0 * sx, 11.5, -11.4), .62, sx)
        bar(kit, 'head', 'brow_' + s, (2.2 * sx, 12.2, -12.8), (3.2 * sx, 13.0, -9.8), .55, .5, mat='plate')
        g('ear_' + s, [2.3 * sx, 13.8, -9.2], 'head')
        chain(kit, 'ear_' + s, 'ear_' + s, bez([(2.3 * sx, 13.6, -9.4), (3.2 * sx, 15.8, -9.6), (4.0 * sx, 17.4, -8.6)], 3), 1.15, .35, 'fur', flat=.45)
        if not young:
            c('head', 'jowl_' + s, [min(1.6 * sx, 3.4 * sx), 6.6, -12.6], [max(1.6 * sx, 3.4 * sx), 10.4, -9.4], mat='plate', fringe=True)
            chain(kit, 'head', 'tusk_' + s, bez([(1.5 * sx, 7.6, -14.6), (3.0 * sx, 7.4, -15.2), (3.3 * sx, 10.2, -15.4)], 4), .5, .14, 'bone')
    g('jaw', [0, 8.0, -10.2], 'head')
    c('jaw', 'jaw', [-1.6, 6.4, -15.8], [1.6, 7.7, -9.8], mat='belly')
    for s, sx in both():
        leg(kit, 'f' + s, (2.7 * sx, 8.4, -4.6), (2.8 * sx, 4.9, -4.0), (2.7 * sx, 1.7, -4.4), (1.75, 1.05, .8), (.95, 1.1, 1.0), hoof=True)
        leg(kit, 'b' + s, (2.4 * sx, 8.2, 7.2), (2.6 * sx, 5.2, 6.4), (2.4 * sx, 1.8, 8.2), (1.75, 1.0, .75), (.9, 1.1, 1.0), hoof=True)
    return kit


# ------------------------------------------------------------------------------------------------- the tanuki

def tanuki():
    """A round loaf of a body on short dark legs, a mask over the eyes, small round ears and a fat plain tail."""
    pal = dict(COMMON, fur=ramp('2C2016', '5C4632', '8A6E50', 'AC9070', 'D8C2A2'), belly=ramp('3A2C1E', '9A8260', 'CDB892', 'E4D4B4', 'F8EEDA'),
               sock=ramp('0C0808', '1E1614', '30241F', '44352E', '665248'), mark=ramp('0E0A08', '241A16', '3A2C26', '4E3E36', '6E5A50'), plate=ramp('241A12', '54402E', '7E654A', 'A08468', 'CEB696'))

    def markings(c, P, side, U, V):
        n = c['name']
        if c['mat'] != 'fur':
            return None
        if n.startswith(('skull', 'cheek')):  # the mask runs down and out from the eyes
            x = np.abs(P[..., 0])
            return (np.hypot((x - 2.2 - (9.0 - P[..., 1]) * .5) * .8, (P[..., 1] - 8.6) * .75) < 1.35) & (P[..., 2] < -6.6) & (x > .8)
        if n.startswith('trunk'):
            return ((P[..., 2] < -2.6 + .6 * np.sin(P[..., 0] * 2)) & (P[..., 1] < 9.4)) | ((np.abs(P[..., 0]) < 1.0 + .3 * np.sin(P[..., 2] * 2)) & (P[..., 1] > 9.4))
        if n.startswith('tail'):
            return P[..., 2] > 14.6
        return None

    def special(c, side, rgb, U, V, P, kit):
        if c['mat'] == 'fur' and c['name'].startswith('trunk'):
            low = P[..., 1] < 4.4 + .4 * np.sin(P[..., 2] * 2.2)
            low &= P[..., 2] > -2
            lum = rgb[low].mean(axis=-1, keepdims=True) / max(1.0, kit.palette['fur'][2].mean())
            rgb[low] = np.clip(kit.palette['belly'][2] * np.clip(lum, .6, 1.3), 0, 255)

    kit = WildKit('tanuki', 5, pal, markings, special, seed=32)
    g, c = kit.group, kit.cube
    g('root', [0, 0, 0])
    g('body', [0, 6.4, 1], 'root')
    loft(kit, 'body', 'trunk', [(-4.6, 7.0, 2.5, 2.9), (-2.4, 7.0, 3.4, 3.7), (1.4, 6.8, 3.9, 4.1), (5.0, 6.6, 3.5, 3.8), (7.4, 6.6, 1.9, 2.4)], 7, density=1)
    c('body', 'skirt', [-3.0, 2.7, -3.0], [3.0, 4.8, 5.6], mat='belly', fringe=True)
    g('neck', [0, 7.6, -3.6], 'body')
    loft(kit, 'neck', 'ruff', [(-3.2, 7.4, 3.2, 3.2), (-5.4, 7.8, 3.0, 2.9)], 2, mat='plate', density=1)
    g('head', [0, 8.2, -5.0], 'neck')
    loft(kit, 'head', 'skull', [(-4.8, 8.8, 2.9, 2.5), (-6.8, 8.9, 3.3, 2.7), (-8.6, 8.4, 2.4, 2.1)], 4, density=1.2)
    loft(kit, 'head', 'snout', [(-8.4, 7.6, 1.4, 1.2), (-11.0, 7.3, .95, .85)], 2, mat='belly', density=1.2, corner=False)
    c('head', 'nosetip', [-.62, 7.5, -11.5], [.62, 8.4, -10.8], mat='nose')
    for s, sx in both():
        kit.ellipsoid('head', 'cheek_' + s, [2.7 * sx, 7.6, -6.2], [1.2, 1.7, 1.5], 3, density=1.1)
        eye_front(kit, 'head', 'eye_' + s, (1.45 * sx, 9.0, -8.72), .55, -16 * sx)
        g('ear_' + s, [2.0 * sx, 10.8, -5.8], 'head')
        c('ear_' + s, 'ear_' + s, [2.1 * sx - 1.05, 10.5, -6.3], [2.1 * sx + 1.05, 12.4, -5.5], mat='sock', density=1.3)
        c('ear_' + s, 'earin_' + s, [2.1 * sx - .6, 10.7, -6.38], [2.1 * sx + .6, 11.9, -6.1], mat='belly', density=1.3)
        c('ear_' + s, 'eartip_' + s, [2.1 * sx - .7, 12.4, -6.2], [2.1 * sx + .7, 12.9, -5.6], mat='sock', density=1.3)
    g('jaw', [0, 6.9, -7.6], 'head')
    c('jaw', 'jaw', [-.9, 6.0, -10.4], [.9, 6.7, -7.4], mat='belly')
    for s, sx in both():
        leg(kit, 'f' + s, (2.1 * sx, 5.2, -2.6), (2.2 * sx, 3.2, -2.3), (2.1 * sx, 1.3, -2.6), (1.25, .95, .85), (1.0, .95, 1.3), mat='sock')
        leg(kit, 'b' + s, (2.2 * sx, 5.2, 4.6), (2.4 * sx, 3.4, 4.0), (2.2 * sx, 1.3, 5.0), (1.5, 1.0, .85), (1.0, .95, 1.3), mat='sock')
    par = 'body'
    for i, (z, y, r) in enumerate(((6.6, 6.8, 1.7), (9.4, 6.0, 2.1), (12.4, 5.4, 1.9))):
        g('tail%d' % i, [0, y, z], par)
        kit.ellipsoid('tail%d' % i, 'tail%d' % i, [0, y - .2, z + 1.5], [r, r, 2.4], 3, axis='z', density=1)
        par = 'tail%d' % i
    return kit


# ------------------------------------------------------------------------------------------------- the monkey

def monkey():
    """A snow monkey: a thick grey-gold coat like a cape, a bare red face, long arms and hardly any tail."""
    pal = dict(COMMON, fur=ramp('2A241C', '5E5444', '8C7F6A', 'B0A48E', 'DCD4C2'), belly=ramp('3A342A', '8E8674', 'BDB5A2', 'D8D2C2', 'F2EEE4'),
               skin=ramp('4A1614', '8E3A32', 'C2604E', 'D98270', 'F0B0A0'), mark=ramp('241E16', '4E4636', '70664F', '92866C', 'B8AC92'), plate=ramp('241E18', '574D3E', '82755F', 'A89B84', 'D6CDB8'),
               sock=ramp('2A1A16', '5A3A30', '86594A', 'A47262', 'C89A8A'))

    def markings(c, P, side, U, V):
        if c['mat'] != 'fur' or not c['name'].startswith(('trunk', 'cape')):
            return None
        return (np.abs(P[..., 0]) < .8 + .4 * np.sin(P[..., 1] * 1.8)) & (P[..., 2] > 1.4)

    kit = WildKit('monkey', 5, pal, markings, None, seed=33)
    g, c = kit.group, kit.cube
    g('root', [0, 0, 0])
    # It sits upright in its rest pose; walking tips the body forward.
    g('body', [0, 4.6, 2.0], 'root')
    kit.ellipsoid('body', 'trunk_low', [0, 5.6, 1.4], [3.1, 3.2, 2.9], 5, density=1)
    kit.ellipsoid('body', 'trunk_up', [0, 9.4, .8], [2.6, 3.5, 2.3], 5, density=1)
    c('body', 'cape', [-2.9, 7.0, -.2], [2.9, 11.8, 3.4], mat='plate', fringe=True)
    c('body', 'chest', [-1.7, 4.6, -1.9], [1.7, 10.8, -1.0], mat='belly', fringe=True)
    c('body', 'seat', [-1.6, 2.7, 3.2], [1.6, 4.8, 4.2], mat='skin')
    g('tail0', [0, 5.4, 4.0], 'body')
    c('tail0', 'tail', [-.6, 5.0, 3.8], [.6, 6.2, 5.8], mat='plate')
    g('neck', [0, 12.2, .4], 'body')
    g('head', [0, 12.6, .2], 'neck')
    kit.ellipsoid('head', 'skull', [0, 14.8, .4], [2.7, 2.6, 2.6], 5, density=1.1)
    kit.ellipsoid('head', 'crown', [0, 15.7, .7], [2.2, 2.0, 2.3], 4, mat='plate', density=1)
    c('head', 'face', [-1.75, 12.9, -2.55], [1.75, 16.0, -1.7], mat='skin', density=1.3)
    c('head', 'muzzle', [-1.2, 12.6, -3.5], [1.2, 14.2, -2.3], mat='skin', density=1.3)
    c('head', 'brow', [-1.9, 15.7, -2.85], [1.9, 16.4, -1.8], mat='plate', density=1.2)
    c('head', 'nose', [-.4, 14.0, -3.58], [.4, 14.5, -3.2], mat='nose')
    for s, sx in both():
        eye_front(kit, 'head', 'eye_' + s, (.85 * sx, 15.1, -2.6), .42)
        c('head', 'whisk_' + s, [min(1.6 * sx, 3.2 * sx), 12.2, -1.9], [max(1.6 * sx, 3.2 * sx), 15.6, .4], mat='belly', fringe=True)
        g('ear_' + s, [2.6 * sx, 15.0, -.2], 'head')
        c('ear_' + s, 'ear_' + s, [min(2.5 * sx, 3.2 * sx), 14.4, -.6], [max(2.5 * sx, 3.2 * sx), 15.8, .2], mat='skin')
    g('jaw', [0, 13.0, -1.8], 'head')
    c('jaw', 'jaw', [-1.0, 12.0, -3.3], [1.0, 12.8, -1.6], mat='skin', density=1.3)
    for s, sx in both():
        # arms: shoulder, elbow, hand
        g('arm_' + s, [2.6 * sx, 11.0, .2], 'body')
        chain(kit, 'arm_' + s, 'arm_' + s, [v3(2.7 * sx, 11.4, .2), v3(3.3 * sx, 9.2, .2), v3(3.4 * sx, 6.9, .1)], 1.15, .95, 'fur', density=1)
        g('fore_' + s, [3.4 * sx, 6.9, .1], 'arm_' + s)
        chain(kit, 'fore_' + s, 'fore_' + s, [v3(3.4 * sx, 7.0, .1), v3(3.4 * sx, 4.8, -.5), v3(3.4 * sx, 2.4, -.9)], 1.0, .7, 'fur', density=1)
        g('hand_' + s, [3.4 * sx, 2.4, -.9], 'fore_' + s)
        c('hand_' + s, 'palm_' + s, [3.4 * sx - .7, .9, -1.4], [3.4 * sx + .7, 2.5, -.5], mat='sock')
        for i in range(3):
            c('hand_' + s, 'finger_%s%d' % (s, i), [3.4 * sx - .7 + .5 * i, 0, -1.35], [3.4 * sx - .3 + .5 * i, 1.1, -.8], mat='sock')
        # legs: hip, knee (folded forward when it sits), foot
        g('leg_b' + s, [1.7 * sx, 4.8, 1.0], 'root')
        chain(kit, 'leg_b' + s, 'leg_b' + s, [v3(1.7 * sx, 5.2, 1.0), v3(1.9 * sx, 4.0, .6), v3(2.0 * sx, 2.7, .3)], 1.4, 1.1, 'fur', density=1)
        g('shin_b' + s, [2.0 * sx, 2.7, .3], 'leg_b' + s)
        chain(kit, 'shin_b' + s, 'shin_b' + s, [v3(2.0 * sx, 2.8, .3), v3(2.0 * sx, .9, .9)], 1.0, .75, 'fur', density=1)
        g('foot_b' + s, [2.0 * sx, .9, .9], 'shin_b' + s)
        c('foot_b' + s, 'sole_' + s, [2.0 * sx - .75, 0, -1.5], [2.0 * sx + .75, .9, 1.6], mat='sock')
    g('fruit', [3.4, .6, -1.6], 'hand_l')
    c('fruit', 'fruit', [2.8, .2, -2.4], [4.2, 1.6, -1.1], mat='skin')
    return kit


# ------------------------------------------------------------------------------------------------- the giant salamander

def salamander():
    """Four blocks of old river: a flat shovel of a head that is nearly all mouth, folds of loose skin and a tail like an oar."""
    pal = dict(COMMON, fur=ramp('120E0A', '2E241A', '4A3C2C', '665642', '94846A'), belly=ramp('2A221A', '6A5C48', '94846C', 'B2A48A', 'D6CCB4'),
               sock=ramp('100C08', '2A2018', '423426', '5C4C3A', '84725C'), mark=ramp('0A0806', '16110C', '241C14', '34291E', '52442F'), plate=ramp('161009', '3A2C1E', '5A4732', '786248', 'A48E70'))
    eyes = dict(EYES, sclera=hx('2A2016'), iris=hx('8A7444'), iris_light=hx('C8AE6A'))

    def markings(c, P, side, U, V):
        if c['mat'] not in ('fur', 'plate') or side == 'down':
            return None
        n = np.sin(P[..., 0] * .9 + 1.3) * np.sin(P[..., 2] * .62 + P[..., 0] * .4) + .6 * np.sin(P[..., 0] * 2.1 - P[..., 2] * 1.4) * np.sin(P[..., 1] * 1.3 + P[..., 2])
        return n > .62

    kit = WildKit('giant_salamander', 3, pal, markings, None, eyes, seed=34)
    g, c = kit.group, kit.cube
    g('root', [0, 0, 0])
    g('body', [0, 6, 0], 'root')
    loft(kit, 'body', 'trunk', [(-12, 6.2, 6.2, 4.0), (-7, 6.4, 7.4, 4.8), (0, 6.6, 8.0, 5.2), (8, 6.4, 7.0, 4.8), (14, 6.2, 5.0, 4.2)], 8, density=.7)
    c('body', 'under', [-5.6, 1.4, -11], [5.6, 3.0, 13], mat='belly', density=.7)
    for s, sx in both():  # loose skin along the side
        for i in range(8):
            z = -11 + i * 3.1
            w = 7.5 + .8 * math.sin(i * .8 + .4)
            kit.cube('body', 'fold_%s%d' % (s, i), [min(w * .8 * sx, (w + 1.5) * sx), 4.0 + .4 * (i % 2), z], [max(w * .8 * sx, (w + 1.5) * sx), 5.6 + .4 * (i % 2), z + 3.3], mat='plate', rotation=(0, 0, -14 * sx), origin=[w * sx, 5, z])
    g('neck', [0, 6.0, -11], 'body')
    g('head', [0, 6.0, -12], 'neck')
    loft(kit, 'head', 'skull', [(-11.5, 6.9, 6.6, 3.1), (-16, 6.8, 8.6, 2.9), (-21, 6.4, 8.2, 2.3), (-25, 6.0, 5.8, 1.6), (-26.6, 5.8, 3.4, 1.0)], 7, density=.8)
    c('head', 'gum', [-5.6, 4.3, -23.0], [5.6, 5.2, -12], mat='mouth', density=.7)
    for i in range(14):  # warts on its head
        a = i * 2.4
        x, z = 5.6 * math.cos(a) * (.4 + .6 * (i % 3) / 2), -18.4 + 4.6 * math.sin(a)
        c('head', 'wart_%d' % i, [x - .5, 8.2, z - .5], [x + .5, 9.5 - .1 * (z + 22 if z < -20 else 0), z + .5], mat='plate', density=.9)
    for s, sx in both():
        c('head', 'lid_' + s, [5.4 * sx - .9, 8.0, -21.6], [5.4 * sx + .9, 9.0, -19.8], mat='plate')
        eye(kit, 'head', 'eye_' + s, (6.45 * sx, 8.4, -20.8), .8, sx)
        c('head', 'nostril_' + s, [1.6 * sx - .3, 6.6, -26.7], [1.6 * sx + .3, 7.0, -26.3], mat='nose')
    g('jaw', [0, 4.4, -12.4], 'head')
    loft(kit, 'jaw', 'jaw', [(-12, 3.6, 6.4, 1.5), (-17, 3.5, 8.0, 1.5), (-22, 3.5, 7.0, 1.3), (-25.6, 3.7, 4.0, .9)], 5, mat='belly', density=.7, corner=False)
    c('jaw', 'tongue', [-4.0, 4.3, -21.6], [4.0, 4.9, -13], mat='mouth', density=.7)
    for s, sx in both():
        for end, z in (('f', -8.6), ('b', 10.4)):
            leg(kit, end + s, (6.0 * sx, 5.6, z), (10.0 * sx, 4.8, z + (1.4 if end == 'f' else -1.0)), (11.4 * sx, 1.5, z - 1.2), (2.2, 1.6, 1.3), (1.9, 1.1, 2.2), toes=4 if end == 'f' else 5)
    par, z = 'body', 13.4
    for i in range(6):  # the oar
        g('tail%d' % i, [0, 6.2, z], par)
        t = i / 5
        w, h = 3.8 - 2.7 * t, 4.4 + 1.5 * math.sin(t * math.pi) - 1.6 * t * t
        loft(kit, 'tail%d' % i, 'tail%d' % i, [(z, 6.4, w, h * .8), (z + 5.0, 6.4, w - .5, h * .8)], 2, density=.7, corner=i < 3)
        c('tail%d' % i, 'fin_%d' % i, [-.35, 6.0, z], [.35, 7.0 + h * 1.35, z + 5.2], mat='plate')
        c('tail%d' % i, 'finb_%d' % i, [-.3, 6.4 - h * 1.15, z], [.3, 6.4, z + 5.2], mat='plate')
        par = 'tail%d' % i
        z += 4.8
    return kit


# ------------------------------------------------------------------------------------------------- the giant centipede

SEGMENTS = 18


def centipede():
    """The giant forest's own fright: plates like lacquered armour, a red head, and legs that move in waves. Every seg bone is
    drawn along the line the head has walked, so it is modelled as one straight animal, segment i four pixels long."""
    pal = dict(COMMON, fur=ramp('0A0605', '241110', '3E1D18', '5C2E24', '94543E'), belly=ramp('1C120C', '5A4022', '8C6A38', 'AE8A50', 'D8BA80'),
               sock=ramp('2A1206', '7A3C10', 'B8641C', 'D88830', 'F6BE6A'), mark=ramp('040303', '0C0808', '180F0D', '281A16', '4A3228'), plate=ramp('0A0606', '1C1212', '2C1C1A', '4A302A', '946A54'),
               head=ramp('220806', '5E1810', '96301C', 'BE4A2C', 'EC8A5C'))
    eyes = dict(sclera=hx('0A0404'), iris=hx('E8A030'), iris_light=hx('FFD870'), pupil=hx('2A0C04'), glow=hx('000000'))
    kit = WildKit('giant_centipede', 4, pal, lambda c, P, side, U, V: None, None, eyes, seed=35)
    g, c = kit.group, kit.cube
    g('root', [0, 0, 0])
    par = 'root'
    for i in range(SEGMENTS):
        z = i * 8.0
        t = i / (SEGMENTS - 1)
        w = 5.0 * (.86 + .3 * math.sin(math.pi * min(1, t * 1.15 + .12))) * (1 - .35 * t ** 3)
        name = 'seg%d' % i
        g(name, [0, 5.0, z], par)
        c(name, 'plate_%d' % i, [-w, 5.4, z - 4.4], [w, 7.6, z + 3.6], mat='plate', ink=[('z', 'max', 2.0)], form=([0, 3.5, z], [w * 1.05, 4.4, 1000.0]))
        c(name, 'plateb_%d' % i, [-w * .7, 7.2, z - 4.0], [w * .7, 8.4, z + 3.0], mat='plate', form=([0, 3.5, z], [w * 1.05, 4.9, 1000.0]))
        c(name, 'under_%d' % i, [-w * .78, 3.2, z - 3.4], [w * .78, 5.6, z + 3.2], mat='belly')
        for s, sx in both():
            c(name, 'rim_%s%d' % (s, i), [min(w * .8 * sx, (w + .8) * sx), 4.8, z - 3.6], [max(w * .8 * sx, (w + .8) * sx), 5.8, z + 3.8], mat='sock')
            leg_ = 'leg_%s%d' % (s, i)
            g(leg_, [w * .8 * sx, 4.6, z], name)
            last = i == SEGMENTS - 1
            if last:  # the last pair trails behind like a second set of feelers
                chain(kit, leg_, leg_, bez([(w * .6 * sx, 5, z), (w * 1.4 * sx, 7.4, z + 8), (w * 1.6 * sx, 2.4, z + 18)], 4), .9, .22, 'sock')
            else:
                knee, toe = v3((w + 5.4) * sx, 7.4, z + 1.2 * (t * 2 - .6)), v3((w + 9.8) * sx, .2, z + 3.4 * (t * 2 - .6))
                chain(kit, leg_, leg_ + 'a', [v3(w * .8 * sx, 4.6, z), knee], .75, .6, 'sock')
                chain(kit, leg_, leg_ + 'b', [knee, (knee + toe) / 2 + v3(.7 * sx, .5, 0), toe], .6, .16, 'sock')
        par = name
    g('head', [0, 5.2, -3.4], 'seg0')
    loft(kit, 'head', 'skull', [(-3.0, 5.8, 4.3, 2.4), (-7.0, 5.7, 4.9, 2.4), (-11.0, 5.3, 3.4, 1.7)], 3, mat='head', density=1)
    for s, sx in both():
        eye(kit, 'head', 'eye_' + s, (4.95 * sx, 6.6, -7.6), .75, sx)
        eye(kit, 'head', 'eyeb_' + s, (4.6 * sx, 6.0, -9.2), .5, sx)
        g('claw_' + s, [3.0 * sx, 4.2, -6.4], 'head')
        chain(kit, 'claw_' + s, 'claw_' + s, bez([(3.0 * sx, 4.0, -5.6), (7.2 * sx, 3.6, -9.6), (4.4 * sx, 3.0, -14.4), (.9 * sx, 3.0, -13.6)], 5), 1.45, .3, 'head')
        g('feeler_' + s, [1.9 * sx, 6.6, -10.6], 'head')
        chain(kit, 'feeler_' + s, 'feeler_' + s, bez([(1.9 * sx, 6.6, -10.6), (5.0 * sx, 13.0, -16), (10.5 * sx, 9.0, -25)], 6), .5, .16, 'sock')
    return kit


ALL = dict(boar=boar, boar_young=lambda: boar(True), tanuki=tanuki, monkey=monkey, giant_salamander=salamander, giant_centipede=centipede)

if __name__ == '__main__':
    for kind in sys.argv[1:] or ALL:
        kit = ALL[kind]()
        res, w = kit.write()
        print(kind, len(kit.cubes), 'cubes', w, 'px')
