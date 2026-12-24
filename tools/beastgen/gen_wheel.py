#!/usr/bin/env python3
"""gen_wheel.py - the eight animals of the Rinnegan's Path of the Beasts (docs/WAVE_RINNEGAN.md, 0.57.0): writes
models/bb/wheel_<kind>.bbmodel and textures/entity/wheel/wheel_<kind>.png with their glow.

The kinds are the old story's (a chameleon whose tail is a snake, a dog that becomes many, a bird with a drill for a beak, a
rhinoceros, an ox, a centipede, a lobster that spits foam, a panda as hard as iron); the bodies, colours and faces are NOIRM's
own. What ties them together: ringed eyes, three black rods in the back, and rings drawn on the flank like ink on wet paper.

One renderer moves them all (client/rinnegan/WheelBeastRenderer), by the names of their bones: root, body, neck, head, jaw,
leg_fl/fr/bl/br with shin_ and foot_, tail0.., wing_l/r with mid_ and tip_, drill, seg0.. with legs, claw_l/r with pinch_.

    python3 tools/beastgen/gen_wheel.py [kind ...]
    python3 tools/models/preview.py src/main/resources/assets/noirm/models/bb/wheel_ox.bbmodel
"""
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import beastkit as bk  # noqa: E402
from beastkit import hx  # noqa: E402

EYES = dict(sclera=hx('1A1030'), iris=hx('9C86DC'), iris_light=hx('D9CCFF'), pupil=hx('120A24'), glow=hx('B9A4FF'))


def ramp(*five):
    return [hx(c) for c in five]


COMMON = {
    'bone': ramp('3A3226', 'A89C80', 'D8CEB4', 'EFE8D4', 'FFFDF4'),
    'mouth': ramp('140808', '3A1014', '6E2228', '8E3036', 'B04A4C'),
    'nose': ramp('08080A', '121216', '1E1E24', '34343E', '5A5A68'),
    'rod': ramp('020204', '08080C', '101016', '1C1C28', '3A3A54'),
    'claw': ramp('0C0A0A', '1E1A1A', '322C2A', '4A423E', '7A6E66'),
}


class WheelKit(bk.Kit):
    """beastkit with the eyes of the wheel: rings in rings, and light in the lines between them."""

    def paint_eye(self, rgb, alpha, glow, tw, th, side_name):
        e = self.eyes
        U, V = np.meshgrid((np.arange(tw) + 0.5) / tw, (np.arange(th) + 0.5) / th)
        x, y = (U * 2 - 1) * max(1, tw / th), (V * 2 - 1) * max(1, th / tw)
        r = np.hypot(x, y)
        almond = np.abs(V * 2 - 1) < (1 - np.abs(U * 2 - 1) ** 2.6) ** 0.7
        rgb[almond] = e['iris']
        alpha[almond] = 255
        rgb[almond & (y < -0.1)] = e['iris'] * 0.6 + e['iris_light'] * 0.4
        rings = almond & (((r + 0.02) % 0.40) < 0.15)
        rgb[rings] = e['pupil']
        rgb[almond & (r < 0.17)] = e['pupil']
        rim = almond & (np.abs(V * 2 - 1) > (1 - np.abs(U * 2 - 1) ** 2.6) ** 0.7 - 2.2 / th)
        rgb[rim] = e['sclera']
        lit = almond & ~rings & ~rim & (r >= 0.17)
        glow[lit, :3] = e['glow']
        glow[lit, 3] = 235


def rings_on(P, centre, first, step, width, count):
    """Rings on the flank, seen from the side: brush lines of uneven width."""
    dz, dy = P[..., 2] - centre[1], P[..., 1] - centre[0]
    r = np.hypot(dz, dy)
    a = np.arctan2(dy, dz)
    w = width * (0.65 + 0.35 * np.sin(a * 2 + 0.7) + 0.2 * np.sin(a * 5))
    m = np.zeros(r.shape, bool)
    for i in range(count):
        m |= np.abs(r - (first + i * step)) < w * (1 - 0.12 * i)
    return m & (np.abs(np.sin(a * 0.5 + 0.4)) > 0.06)


def flank(centre, first, step, width, count, mats=('fur',)):
    def markings(c, P, side, U, V):
        if c['mat'] not in mats or side not in ('east', 'west') or c['name'].startswith(('leg', 'shin', 'foot', 'head', 'skull', 'snout', 'neck', 'ear', 'tail')):
            return None
        return rings_on(P, centre, first, step, width, count)
    return markings


def under(limit, belly='belly'):
    """The underside is pale; the edge between is ragged."""
    def special(c, side, rgb, U, V, P, kit):
        n = c['name']
        if c['mat'] == 'fur' and n.startswith(('trunk', 'chest', 'hip', 'waist')):
            edge = limit + 0.5 * np.sin(P[..., 2] * 1.9) + 0.35 * np.sin(P[..., 2] * 4.3 + 1)
            low = P[..., 1] < edge
            if side == 'down':
                low[...] = True
            lum = rgb[low].mean(axis=-1, keepdims=True) / max(1.0, kit.palette['fur'][2].mean())
            rgb[low] = np.clip(kit.palette[belly][2] * np.clip(lum, 0.55, 1.35), 0, 255)
        mouth_line(c, side, rgb, V, kit)
        rod_line(c, side, rgb, U, kit)
    return special


def mouth_line(c, side, rgb, V, kit):
    if c['name'].startswith('jaw') and side in ('north', 'east', 'west'):
        rgb[V < 0.24] = kit.palette['mouth'][2]
    if c['name'].startswith('jaw') and side == 'up':
        rgb[...] = kit.palette['mouth'][2]


def rod_line(c, side, rgb, U, kit):
    if c['mat'] == 'rod':
        rgb[np.abs(U - 0.5) < 0.16] = hx('5E4A9C')


def rods(kit, group, places):
    """Black rods driven into the back, each leaning its own way."""
    for i, (x, y, z, rx, rz, long_) in enumerate(places):
        kit.cube(group, 'rod_%d' % i, [x - 0.35, y - 1.5, z - 0.35], [x + 0.35, y + long_, z + 0.35], mat='rod', rotation=(rx, 0, rz), origin=[x, y, z])


def both():
    return (('l', 1), ('r', -1))


def leg(kit, end, sx, top, r0, r1, thigh, shin, foot, back, knee=2.0, claws=3, mat='fur', footmat=None, parent='root'):
    """A leg in three bones. top: hip (x, y, z); thigh and shin lengths; back: a hind leg bends the other way."""
    name = end + ('l' if sx > 0 else 'r')
    x, y, z = top[0] * sx, top[1], top[2]
    kz = z + (knee if not back else -knee)
    az = kz + (-knee * 0.8 if not back else knee * 1.8)
    ky, ay = y - thigh, y - thigh - shin
    kit.group('leg_' + name, [x, y, z], parent=parent)
    kit.group('shin_' + name, [x, ky, kz], parent='leg_' + name)
    kit.group('foot_' + name, [x, ay, az], parent='shin_' + name)
    a = math.degrees(math.atan2(kz - z, thigh))
    kit.limb('leg_' + name, 'leg_%s' % name, (x, y + r0 * 0.6, z), math.hypot(thigh, kz - z) + r0 * 0.9, r0, r1 * 1.12, 4, mat=mat, rotation=(-a, 0, 0), origin=[x, y, z], depth=1.15)
    b = math.degrees(math.atan2(az - kz, shin))
    kit.limb('shin_' + name, 'shin_%s' % name, (x, ky + r1 * 0.5, kz), math.hypot(shin, az - kz) + r1 * 0.5, r1 * 1.1, r1 * 0.78, 3, mat=mat, rotation=(-b, 0, 0), origin=[x, ky, kz])
    h, w, d = foot
    kit.cube('foot_' + name, 'foot_%s' % name, [x - w, 0, az - d * 0.72], [x + w, max(h, ay + 0.6), az + d * 0.45], mat=footmat or mat, ink=[('y', 'min', 1.5)])
    for i in range(claws):
        cx = x + (i - (claws - 1) / 2) * w * 0.8
        kit.cube('foot_' + name, 'nail_%s%d' % (name, i), [cx - w * 0.22, 0, az - d * 1.12], [cx + w * 0.22, h * 0.55, az - d * 0.70], mat='claw')


# ------------------------------------------------------------------------------------------------- the chameleon

def chameleon():
    pal = dict(COMMON, fur=ramp('0E1A18', '24443E', '3E6E5E', '5E9678', '9CC8A0'), belly=ramp('3A3826', '8E8A62', 'BDB78A', 'D8D3AC', 'F0ECD0'),
               mark=ramp('161024', '2E2048', '4A3472', '644C92', '8A70B8'), plate=ramp('10201C', '2C5046', '4C8068', '78A888', 'B0D4B0'))

    def markings(c, P, side, U, V):
        if c['mat'] != 'fur':
            return None
        band = np.abs(((P[..., 2] + 0.35 * P[..., 1] + 1.1 * np.sin(P[..., 1] * 0.5)) % 7.0) - 3.5) < 0.75 + 0.3 * np.sin(P[..., 1] * 0.8)
        dots = (np.sin(P[..., 0] * 2.1 + P[..., 2] * 1.7) * np.sin(P[..., 1] * 2.3) > 0.86)
        return (band & (P[..., 1] > 9)) | dots | (rings_on(P, (14, 3), 1.6, 2.0, 0.5, 2) & (side in ('east', 'west')) if c['name'].startswith('trunk') else dots)

    kit = WheelKit('wheel_chameleon', 3, pal, markings, under(8.6), EYES, 'wheel', 21)
    g, c = kit.group, kit.cube
    g('root', [0, 0, 0])
    g('body', [0, 13, 2], 'root')
    kit.ellipsoid('body', 'trunk', [0, 13.4, 2.5], [4.4, 6.0, 9.6], 6)
    for i in range(11):  # the crest down the spine
        z = -6.4 + i * 1.75
        y = 13.4 + 6.0 * math.sqrt(max(0.05, 1 - ((z - 2.5) / 9.8) ** 2))
        c('body', 'crest_%d' % i, [-0.4, y - 0.8, z - 0.5], [0.4, y + 1.7 - 0.05 * (i - 4) ** 2, z + 0.7], mat='plate', rotation=(28, 0, 0), origin=[0, y, z])
    rods(kit, 'body', [(1.6, 18.6, 1, -14, -24, 4.4), (-1.8, 18.4, 4, 10, 28, 3.8), (0.6, 18.2, 7.4, 24, -8, 4.0)])
    g('neck', [0, 14.4, -5.4], 'body')
    kit.ellipsoid('neck', 'neck', [0, 14.4, -6.6], [3.2, 4.2, 3.4], 4)
    g('head', [0, 14.8, -8.6], 'neck')
    kit.ellipsoid('head', 'skull', [0, 14.8, -12.0], [3.5, 3.3, 4.8], 4)
    c('head', 'casque_a', [-2.2, 16.6, -12.4], [2.2, 20.6, -7.6], mat='fur', rotation=(-26, 0, 0), origin=[0, 17, -9])
    c('head', 'casque_b', [-1.2, 19.6, -10.6], [1.2, 23.2, -7.4], mat='plate', rotation=(-32, 0, 0), origin=[0, 18, -8.4], ink=[('y', 'min', 1.5)])
    c('head', 'snout', [-2.2, 13.6, -18.2], [2.2, 16.2, -14.6], ink=[('y', 'min', 1.5)])
    c('head', 'horn_l', [0.7, 16.0, -18.0], [1.5, 18.4, -17.2], mat='bone', rotation=(-24, 0, -10), origin=[1.1, 16, -17.6])
    c('head', 'horn_r', [-1.5, 16.0, -18.0], [-0.7, 18.4, -17.2], mat='bone', rotation=(-24, 0, 10), origin=[-1.1, 16, -17.6])
    g('jaw', [0, 13.4, -9.6], 'head')
    c('jaw', 'jaw', [-2.3, 11.8, -17.8], [2.3, 13.6, -9.4], ink=[('y', 'max', 1.5)])
    g('tongue', [0, 13.5, -12], 'jaw')
    c('tongue', 'tongue', [-0.7, 13.1, -17.4], [0.7, 13.9, -11.6], mat='mouth')
    c('tongue', 'tongue_tip', [-1.1, 12.8, -18.8], [1.1, 14.2, -17.0], mat='mouth')
    for s, sx in both():  # eyes in turrets that turn by themselves
        g('eye_' + s, [3.2 * sx, 15.6, -12.8], 'head')
        x0, x1 = (3.0, 4.7) if sx > 0 else (-4.7, -3.0)
        c('eye_' + s, 'turret_' + s, [x0, 13.9, -14.5], [x1, 17.3, -11.1], ink=[('y', 'min', 1), ('y', 'max', 1)])
        xe = 4.82 * sx
        c('eye_' + s, 'eye_' + s, [min(xe, xe - 0.05 * sx), 14.2, -14.2], [max(xe, xe - 0.05 * sx), 17.0, -11.4], mat='eye', sides={'east' if sx > 0 else 'west'})
        for end, z in (('f', -3.6), ('b', 8.6)):
            leg(kit, end, sx, (3.6, 11.4, z), 1.9, 1.25, 5.0, 5.2, (1.6, 1.5, 3.2), end == 'b', knee=2.6, claws=2)
    # the tail: a snake that has a mind of its own
    z, y = 11.6, 13.0
    parent = 'body'
    for i in range(8):
        g('tail%d' % i, [0, y, z], parent)
        r = 2.3 - 0.13 * i
        kit.ellipsoid('tail%d' % i, 'tail%d' % i, [0, y, z + 1.7], [r, r, 2.5], 3, axis='z', density=0.6)
        parent = 'tail%d' % i
        z += 3.2
    g('snake', [0, y, z], parent)
    c('snake', 'snake_skull', [-2.0, y - 0.6, z - 0.4], [2.0, y + 1.7, z + 4.6], ink=[('y', 'min', 1.5)])
    c('snake', 'snake_snout', [-1.3, y - 0.6, z + 4.4], [1.3, y + 1.1, z + 6.6], ink=[('y', 'min', 1.5)])
    g('snake_jaw', [0, y - 0.7, z + 0.6], 'snake')
    c('snake_jaw', 'jaw_snake', [-1.7, y - 1.5, z + 0.4], [1.7, y - 0.6, z + 6.2], ink=[('y', 'max', 1)])
    for s, sx in both():
        c('snake', 'fang_' + s, [0.9 * sx - 0.25, y - 1.7, z + 5.6], [0.9 * sx + 0.25, y - 0.5, z + 6.1], mat='bone')
        xe = 2.05 * sx
        c('snake', 'eye_s' + s, [min(xe, xe + 0.05 * sx), y + 0.2, z + 1.6], [max(xe, xe + 0.05 * sx), y + 1.4, z + 3.4], mat='eye', sides={'east' if sx > 0 else 'west'})
    return kit


# ------------------------------------------------------------------------------------------------- the dog

def dog():
    pal = dict(COMMON, fur=ramp('0C0A10', '22202C', '3A3644', '585264', '8C8498'), belly=ramp('2A2226', '6A5A5A', '9A8880', 'B8A898', 'D8CCBC'),
               mark=ramp('1A0A0C', '4A1A1C', '7E2E2C', '9E4438', 'C06A50'), plate=ramp('100E16', '2A2836', '4A4658', '6E687E', 'A49CB4'))

    def markings(c, P, side, U, V):
        n = c['name']
        if c['mat'] != 'fur':
            return None
        if n.startswith('chest') and side in ('east', 'west'):
            return rings_on(P, (16, -5), 1.4, 1.9, 0.45, 2)
        if n.startswith(('leg', 'shin')):
            return np.abs((P[..., 1] % 3.4) - 1.7) < 0.35
        return None

    kit = WheelKit('wheel_dog', 3, pal, markings, under(12.4), EYES, 'wheel', 22)
    g, c = kit.group, kit.cube
    g('root', [0, 0, 0])
    g('body', [0, 15, 1], 'root')
    kit.ellipsoid('body', 'chest', [0, 15.6, -4.6], [4.8, 5.6, 6.4], 6, fringe=True)
    kit.ellipsoid('body', 'waist', [0, 15.4, 2.4], [3.3, 3.9, 6.0], 4, axis='z')
    kit.ellipsoid('body', 'hip', [0, 15.4, 7.8], [4.1, 4.7, 5.0], 5)
    for i in range(8):  # a mane that stands up
        z = -9.6 + i * 2.2
        c('body', 'mane_%d' % i, [-1.5 + 0.1 * i, 19.6 - 0.32 * i, z - 0.6], [1.5 - 0.1 * i, 23.2 - 0.62 * i, z + 1.4], mat='plate', rotation=(34, 0, 6 * (-1) ** i), origin=[0, 20 - 0.35 * i, z])
    rods(kit, 'body', [(2.0, 20.2, -4, -10, -30, 4.2), (-2.2, 20.0, -1, 14, 30, 3.8), (0.4, 19.0, 6, 26, 6, 3.8)])
    heads = (('head', 0, 0, 1.0), ('head_l', 1, 30, 0.86), ('head_r', -1, -30, 0.86))
    for name, sx, turn, k in heads:
        suffix = name[4:]
        nx = 2.6 * sx
        g('neck' + suffix, [nx, 17.4, -8.4], 'body', rotation=(0, -turn, 0))
        kit.limb('neck' + suffix, 'neck' + suffix, (nx, 21.6 if not sx else 20.2, -12.4), 7.6 * k, 2.4 * k, 3.3 * k, 4, rotation=(-46, 0, 0), origin=[nx, 18.4, -9.6])
        hy, hz = (21.0, -13.0) if not sx else (19.6, -12.6)
        g(name, [nx, hy, hz], 'neck' + suffix)
        q = lambda a: [nx + a[0] * k, hy + a[1] * k, hz + a[2] * k]
        def box(n, a, b, **kw):
            lo, hi = q(a), q(b)
            if 'origin' in kw:
                kw['origin'] = q(kw['origin'])
            c(kw.pop('group', name), n + suffix, lo, hi, **kw)
        box('skull', [-2.9, -1.6, -4.6], [2.9, 3.0, 1.4])
        box('brow', [-3.0, 1.9, -5.2], [3.0, 3.1, -3.2], ink=[('y', 'min', 1.5)])
        box('snout', [-1.7, -1.4, -10.4], [1.7, 1.1, -4.4], ink=[('y', 'min', 1.5)])
        box('nosetip', [-0.9, 0.1, -10.9], [0.9, 1.3, -10.0], mat='nose')
        for i in range(3):
            for s in (-1, 1):
                box('fang_%d%d' % (i, s), [1.2 * s - 0.28, -2.5 + 0.35 * i, -10.0 + 1.7 * i], [1.2 * s + 0.28, -1.2, -9.4 + 1.7 * i], mat='bone')
        g('jaw' + suffix, q([0, -1.6, -2.6]), name)
        box('jaw', [-1.6, -3.0, -9.6], [1.6, -1.5, -1.6], group='jaw' + suffix, ink=[('y', 'max', 1.5)])
        for s, ex in both():
            g('ear' + suffix + '_' + s, q([2.0 * ex, 2.6, -0.8]), name)
            box('ear_' + s, [2.0 * ex - 1.0, 2.2, -1.6], [2.0 * ex + 1.0, 6.6, -0.8], group='ear' + suffix + '_' + s, rotation=(-14, 0, -16 * ex), origin=[2.0 * ex, 2.6, -0.8])
            xe = 2.95 * ex
            box('eye' + '_' + s, [min(xe, xe + 0.05 * ex), 0.2, -4.4], [max(xe, xe + 0.05 * ex), 1.9, -2.0], mat='eye', sides={'east' if ex > 0 else 'west'})
            box('eyef_' + s, [1.55 * ex - 1.0, 0.3, -4.72], [1.55 * ex + 1.0, 1.9, -4.66], mat='eye', sides={'north'})
    for s, sx in both():
        leg(kit, 'f', sx, (3.2, 13.6, -6.4), 2.2, 1.25, 6.0, 6.0, (1.7, 1.55, 3.2), False, knee=1.2)
        leg(kit, 'b', sx, (3.0, 14.4, 8.4), 2.7, 1.3, 6.4, 6.2, (1.7, 1.5, 3.2), True, knee=2.0)
    parent, y, z = 'body', 17.0, 12.0
    for i in range(5):
        g('tail%d' % i, [0, y, z], parent)
        r = 1.0 + 0.55 * math.sin(math.pi * (i + 0.7) / 5.4)
        kit.ellipsoid('tail%d' % i, 'tail%d' % i, [0, y, z + 1.5], [r, r, 2.2], 3, axis='z', density=0.6)
        parent = 'tail%d' % i
        z += 2.7
    return kit


# ------------------------------------------------------------------------------------------------- the bird

def bird():
    pal = dict(COMMON, fur=ramp('180A08', '4A1E16', '7E3420', 'A85230', 'D88A54'), belly=ramp('3A2A1C', 'A08868', 'CDB890', 'E4D4B0', 'F8F0D8'),
               mark=ramp('0A0808', '1C1616', '302624', '483A34', '6A564A'), plate=ramp('100C0E', '2C2228', '463840', '66545C', '988088'),
               steel=ramp('101218', '343A48', '626A7C', '98A2B4', 'E0E6F0'))

    def markings(c, P, side, U, V):
        n = c['name']
        if n.startswith('feather') and c['mat'] == 'fur':
            return (V > 0.80) | (np.abs(V - 0.55) < 0.05)
        if n.startswith('trunk') and side in ('east', 'west'):
            return rings_on(P, (14, 0), 1.3, 1.8, 0.42, 2)
        return None

    def special(c, side, rgb, U, V, P, kit):
        under(11.8)(c, side, rgb, U, V, P, kit)
        if c['name'].startswith('drill'):  # a bright edge that winds round it
            rgb[V < 0.22] = kit.palette['steel'][4]
            rgb[V > 0.86] = kit.palette['steel'][0]
        if c['name'].startswith('feather') and side in ('up', 'down'):
            rgb[np.abs(U - 0.5) < 0.05] *= 0.55
    kit = WheelKit('wheel_bird', 3, pal, markings, special, EYES, 'wheel', 23)
    g, c = kit.group, kit.cube
    g('root', [0, 0, 0])
    g('body', [0, 14, 1], 'root')
    kit.ellipsoid('body', 'trunk', [0, 14, 1], [4.4, 4.6, 8.0], 6)
    rods(kit, 'body', [(1.4, 18.0, -1, -16, -22, 3.8), (-1.6, 18.0, 2, 8, 26, 3.6), (0.2, 17.6, 5, 24, 0, 3.6)])
    g('neck', [0, 16, -5.4], 'body')
    kit.limb('neck', 'neck', (0, 22.6, -9.6), 8.6, 2.2, 3.2, 5, rotation=(-32, 0, 0), origin=[0, 17, -6.4])
    g('head', [0, 22.0, -10.0], 'neck')
    kit.ellipsoid('head', 'skull', [0, 22.6, -11.4], [2.9, 2.9, 3.6], 4)
    for i in range(5):
        c('head', 'plume_%d' % i, [-0.8 + 0.1 * i, 24.4, -11 + i * 1.3], [0.8 - 0.1 * i, 28.8 - 0.4 * i, -10 + i * 1.3], mat='plate', rotation=(44 + 6 * i, 0, 0), origin=[0, 24.4, -10.6 + i * 1.3])
    g('drill', [0, 22.0, -14.4], 'head')
    for i in range(12):  # the beak: square plates on one axle, each turned a little further than the last
        r = 2.1 * (1 - i / 12.5) ** 0.85
        c('drill', 'drill_%d' % i, [-r, 22.0 - r, -15.6 - i * 1.15], [r, 22.0 + r, -14.3 - i * 1.15], mat='steel', rotation=(0, 0, i * 21), origin=[0, 22, -14.4])
    g('jaw', [0, 20.6, -12.6], 'head')
    c('jaw', 'jaw', [-1.2, 19.6, -18.0], [1.2, 20.5, -12.2], mat='steel')
    for s, sx in both():
        xe = 2.75 * sx
        c('head', 'eye_' + s, [min(xe, xe + 0.05 * sx), 22.0, -13.4], [max(xe, xe + 0.05 * sx), 24.4, -10.8], mat='eye', sides={'east' if sx > 0 else 'west'})
        # a wing in three parts; every feather a flat board
        at = lambda a, b: ([a, b] if sx > 0 else [-b, -a])
        def slab(group, n, x0, x1, y0, y1, z0, z1, mat='fur', turn=0.0, ox=0.0, oz=0.0):
            lx, hx_ = at(x0, x1)
            c(group, n + s, [lx, y0, z0], [hx_, y1, z1], mat=mat, rotation=(0, -turn * sx, 0), origin=[ox * sx, y0, oz])
        g('wing_' + s, [3.6 * sx, 17.0, -2.6], 'body')
        slab('wing_' + s, 'arm_', 3.4, 12.0, 16.2, 17.8, -4.0, -1.4)
        for i in range(5):
            slab('wing_' + s, 'feather_a%d' % i, 3.8 + i * 1.7, 5.9 + i * 1.7, 16.7, 17.05, -1.6, 8.4 + 0.5 * i, turn=3 * i, ox=4.8 + i * 1.7, oz=-1.6)
        slab('wing_' + s, 'covert_a', 3.8, 12.0, 17.05, 17.45, -1.8, 3.4, mat='plate')
        g('mid_' + s, [12.0 * sx, 17.0, -2.8], 'wing_' + s)
        slab('mid_' + s, 'arm2_', 11.8, 21.0, 16.4, 17.6, -3.8, -1.8)
        for i in range(5):
            slab('mid_' + s, 'feather_b%d' % i, 12.0 + i * 1.8, 14.2 + i * 1.8, 16.7, 17.05, -2.0, 10.6 + 0.5 * i, turn=12 + 3 * i, ox=13.0 + i * 1.8, oz=-2.0)
        slab('mid_' + s, 'covert_b', 12.0, 21.0, 17.05, 17.4, -2.0, 3.0, mat='plate')
        g('tip_' + s, [21.0 * sx, 17.0, -2.8], 'mid_' + s)
        for i in range(6):
            slab('tip_' + s, 'feather_c%d' % i, 20.6 + i * 0.5, 22.8 + i * 0.5, 16.7 + 0.03 * i, 17.05 + 0.03 * i, -3.0, 13.4 - 0.5 * i, turn=30 + 11 * i, ox=21.4 + i * 0.3, oz=-2.6)
        leg(kit, 'b', sx, (2.2, 10.8, 2.4), 1.7, 0.85, 4.0, 5.6, (1.0, 1.3, 3.4), True, knee=1.0, footmat='claw')
    g('tail0', [0, 14.6, 8.0], 'body')
    for i in range(7):
        a = (i - 3) * 11
        c('tail0', 'feather_t%d' % i, [-1.3, 14.2 + 0.05 * i, 7.0], [1.3, 14.55 + 0.05 * i, 18.6 - abs(i - 3) * 0.9], rotation=(0, a, 0), origin=[0, 14.4, 7.0])
    return kit


# ------------------------------------------------------------------------------------------------- the rhinoceros

def rhino():
    pal = dict(COMMON, fur=ramp('121014', '34303A', '565060', '7A7284', 'A8A0B0'), belly=ramp('1E1A1E', '4C444C', '726870', '8E848C', 'B0A6AC'),
               mark=ramp('100C16', '241E30', '3A324C', '50466A', '70648E'), plate=ramp('16141A', '3E3A46', '686272', '8E8898', 'C4BECC'))

    def markings(c, P, side, U, V):
        n = c['name']
        if n.startswith(('trunk', 'plate_s')) and side in ('east', 'west'):
            return rings_on(P, (17, 4), 2.0, 2.4, 0.55, 3)
        return None

    def special(c, side, rgb, U, V, P, kit):
        under(8.6)(c, side, rgb, U, V, P, kit)
        if c['mat'] in ('fur', 'plate'):  # old skin: folds and cracks
            crack = (np.abs(np.sin(P[..., 1] * 1.1 + 1.7 * np.sin(P[..., 2] * 0.45) + P[..., 0] * 0.3)) < 0.055)
            rgb[crack] *= 0.6
    kit = WheelKit('wheel_rhino', 3, pal, markings, special, EYES, 'wheel', 24)
    g, c = kit.group, kit.cube
    g('root', [0, 0, 0])
    g('body', [0, 16, 2], 'root')
    kit.ellipsoid('body', 'trunk', [0, 16.0, 3.0], [8.6, 8.4, 13.0], 7, density=0.6)
    kit.ellipsoid('body', 'chest', [0, 18.0, -7.0], [7.8, 7.6, 6.6], 5, density=0.6)
    for i, (z, w, y, d) in enumerate(((-8.6, 8.4, 15.0, 6.2), (-1.2, 9.2, 13.6, 7.6), (7.2, 8.9, 13.8, 6.8))):  # plates like laid roof tiles
        for s, sx in both():
            x0, x1 = sorted((w * sx, (w - 1.4) * sx))
            c('body', 'plate_s%d%s' % (i, s), [x0, y - 4.0, z - d / 2], [x1, y + 6.6, z + d / 2], mat='plate', rotation=(0, 0, 7 * sx), origin=[w * sx, y + 6, z], ink=[('y', 'min', 2), ('z', 'max', 1.5)], density=0.7)
        c('body', 'plate_t%d' % i, [-w * 0.72, 23.2 + (0.9 if i == 0 else 0), z - d / 2], [w * 0.72, 25.0 + (0.9 if i == 0 else 0), z + d / 2], mat='plate', ink=[('z', 'max', 1.5)], density=0.7)
    rods(kit, 'body', [(3.4, 25.0, -7, -12, -26, 5.4), (-3.6, 25.0, 0, 8, 28, 5.0), (1.0, 24.6, 8, 22, -8, 5.0)])
    g('neck', [0, 17, -12], 'body')
    kit.ellipsoid('neck', 'neck', [0, 16.6, -13.6], [5.8, 6.0, 4.4], 4, density=0.6)
    g('head', [0, 15.6, -16.0], 'neck')
    c('head', 'skull', [-4.2, 12.4, -22.4], [4.2, 19.4, -15.4], form=([0, 15.8, -19], [5.0, 4.4, 6.0]))
    c('head', 'snout', [-3.3, 11.0, -29.6], [3.3, 16.6, -22.0], ink=[('y', 'min', 2)], form=([0, 14, -26], [4.0, 3.6, 6.0]))
    c('head', 'lip', [-2.6, 10.4, -30.8], [2.6, 14.4, -29.2], ink=[('y', 'min', 2)])
    for i in range(7):  # the great horn, curving back
        r = 1.9 * (1 - i / 8.2)
        c('head', 'horn_a%d' % i, [-r, 15.6 + i * 1.75, -29.4 + 0.10 * i * i - r * 0.4], [r, 17.6 + i * 1.75, -26.4 + 0.10 * i * i + r * 0.1 - 0.30 * i], mat='bone', rotation=(-7 * i * 0.4, 0, 0), origin=[0, 16, -28])
    for i in range(4):
        r = 1.35 * (1 - i / 5)
        c('head', 'horn_b%d' % i, [-r, 18.2 + i * 1.3, -24.2 - r + 0.25 * i], [r, 19.7 + i * 1.3, -24.2 + r + 0.25 * i], mat='bone')
    g('jaw', [0, 12.2, -18.6], 'head')
    c('jaw', 'jaw', [-2.7, 9.0, -29.0], [2.7, 11.4, -17.6], ink=[('y', 'max', 1.5)])
    for s, sx in both():
        g('ear_' + s, [3.0 * sx, 19.0, -16.8], 'head')
        c('ear_' + s, 'ear_' + s, [3.0 * sx - 1.0, 18.8, -17.4], [3.0 * sx + 1.0, 22.6, -16.4], rotation=(-10, 0, -20 * sx), origin=[3 * sx, 19, -16.8])
        xe = 4.24 * sx
        c('head', 'eye_' + s, [min(xe, xe + 0.05 * sx), 15.6, -21.8], [max(xe, xe + 0.05 * sx), 17.8, -19.2], mat='eye', sides={'east' if sx > 0 else 'west'})
        leg(kit, 'f', sx, (5.0, 12.6, -7.0), 3.5, 2.7, 5.4, 5.6, (2.4, 2.9, 4.4), False, knee=0.5)
        leg(kit, 'b', sx, (5.0, 13.2, 10.4), 4.1, 2.8, 5.8, 5.8, (2.4, 2.9, 4.4), True, knee=0.9)
    parent, z = 'body', 15.6
    for i in range(3):
        g('tail%d' % i, [0, 18.0 - i * 0.2, z], parent)
        c('tail%d' % i, 'tail%d' % i, [-0.7 + 0.1 * i, 17.4, z - 0.2], [0.7 - 0.1 * i, 18.6, z + 3.0])
        parent = 'tail%d' % i
        z += 2.8
    c('tail2', 'tail_tuft', [-1.0, 16.9, z - 0.4], [1.0, 19.1, z + 3.0], mat='mark')
    pal['mark'] = pal['mark']
    return kit


# ------------------------------------------------------------------------------------------------- the ox

def ox():
    pal = dict(COMMON, fur=ramp('0A0C18', '1C2136', '303A5A', '4A5880', '7E90B8'), belly=ramp('24222A', '5A5662', '88848E', 'A8A4AC', 'CCC8CE'),
               mark=ramp('3A3444', 'A49CB0', 'D4CEDC', 'E8E4EE', 'FFFFFF'), plate=ramp('2A2430', '8A8296', 'BCB4C6', 'DCD6E4', 'FFFFFF'),
               bronze=ramp('24140A', '6A4020', 'A86C34', 'D09A54', 'F4D090'))

    def markings(c, P, side, U, V):
        n = c['name']
        if n.startswith('trunk') and side in ('east', 'west'):
            return rings_on(P, (18, 4), 1.8, 2.2, 0.42, 3)
        if n.startswith('skull') and side == 'north':
            return np.abs(P[..., 0]) < 0.9 + 0.3 * np.sin(P[..., 1] * 2)
        return None
    kit = WheelKit('wheel_ox', 3, pal, markings, under(11.0), EYES, 'wheel', 25)
    g, c = kit.group, kit.cube
    g('root', [0, 0, 0])
    g('body', [0, 17, 2], 'root')
    kit.ellipsoid('body', 'trunk', [0, 17.0, 4.0], [7.0, 7.4, 12.0], 6, density=0.65)
    kit.ellipsoid('body', 'chest', [0, 19.0, -6.4], [6.8, 8.0, 6.8], 6, fringe=True, density=0.65)
    kit.ellipsoid('body', 'hump', [0, 25.0, -5.6], [4.0, 3.4, 5.2], 4, density=0.65)
    for i in range(9):  # a white mane that hangs from the hump
        z = -11.0 + i * 1.6
        for s, sx in both():
            c('body', 'mane_%d%s' % (i, s), [min(4.4 * sx, 6.4 * sx), 17.0 - (i % 3), z - 0.9], [max(4.4 * sx, 6.4 * sx), 26.0 - 0.3 * abs(i - 4), z + 0.9], mat='plate', rotation=(0, 0, 14 * sx), origin=[4.6 * sx, 26, z], density=0.8)
    rods(kit, 'body', [(2.0, 27.0, -7, -14, -22, 4.8), (-2.4, 26.6, -3, 6, 26, 4.6), (0.6, 24.0, 7, 22, -6, 4.6)])
    g('neck', [0, 18.6, -11.4], 'body')
    kit.ellipsoid('neck', 'neck', [0, 18.0, -13.0], [4.6, 6.0, 4.0], 4, density=0.65)
    c('neck', 'dewlap', [-0.8, 9.8, -15.4], [0.8, 15.0, -10.0], fringe=True)
    g('head', [0, 19.0, -15.6], 'neck')
    c('head', 'skull', [-3.6, 14.6, -21.0], [3.6, 21.8, -15.0], form=([0, 18.4, -18], [4.4, 4.6, 5.0]))
    c('head', 'snout', [-2.7, 11.2, -25.0], [2.7, 16.8, -20.6], ink=[('y', 'min', 2)], form=([0, 14, -23], [3.4, 3.6, 4.0]))
    c('head', 'nosepad', [-2.2, 12.8, -25.6], [2.2, 15.6, -24.8], mat='nose')
    for i in range(4):
        c('head', 'lock_%d' % i, [-3.0 + i * 1.5, 17.6 - (i % 2) * 1.4, -21.8], [-1.5 + i * 1.5, 23.0, -20.6], mat='plate', rotation=(-8, 0, 0), origin=[0, 22, -20])
    g('ring', [0, 12.8, -25.4], 'head')  # the rings, again: a bronze one through its nose
    for i in range(10):
        a = i * 36
        c('ring', 'ring_%d' % i, [-0.75, 8.5, -25.9], [0.75, 9.2, -25.2], mat='bronze', rotation=(0, 0, a), origin=[0, 11.0, -25.5])
    g('jaw', [0, 13.6, -17.8], 'head')
    c('jaw', 'jaw', [-2.2, 9.6, -24.2], [2.2, 11.6, -16.8], ink=[('y', 'max', 1.5)])
    for s, sx in both():  # horns: out, forward and up, like a new moon
        x, y, z, a = 3.4, 20.6, -17.8, 0.0
        for i in range(9):
            r = 1.65 * (1 - i / 10.5)
            nx, ny, nz = x + 2.0 * math.cos(a), y + 2.0 * math.sin(a), z - 0.42
            mx, my, mz = (x + nx) / 2, (y + ny) / 2, (z + nz) / 2
            c('head', 'horn_%s%d' % (s, i), [mx * sx - 1.35, my - r, mz - r], [mx * sx + 1.35, my + r, mz + r], mat='bone', rotation=(0, 0, math.degrees(a) * sx), origin=[mx * sx, my, mz])
            x, y, z = nx, ny, nz
            a += 0.21
        g('ear_' + s, [3.6 * sx, 19.4, -16.0], 'head')
        c('ear_' + s, 'ear_' + s, [min(3.4 * sx, 7.4 * sx), 18.4, -16.6], [max(3.4 * sx, 7.4 * sx), 20.2, -15.6], rotation=(0, 0, -18 * sx), origin=[3.6 * sx, 19.4, -16])
        xe = 3.64 * sx
        c('head', 'eye_' + s, [min(xe, xe + 0.05 * sx), 17.2, -20.6], [max(xe, xe + 0.05 * sx), 19.4, -17.9], mat='eye', sides={'east' if sx > 0 else 'west'})
        leg(kit, 'f', sx, (4.4, 14.0, -6.8), 2.9, 1.8, 6.4, 6.2, (2.4, 1.9, 3.2), False, knee=0.6, claws=2, footmat='claw')
        leg(kit, 'b', sx, (4.4, 15.4, 11.4), 3.5, 1.9, 7.0, 6.8, (2.4, 1.9, 3.2), True, knee=1.5, claws=2, footmat='claw')
    parent, y, z = 'body', 21.4, 15.4
    for i in range(5):
        g('tail%d' % i, [0, y, z], parent)
        c('tail%d' % i, 'tail%d' % i, [-0.42, y - 0.42, z - 0.2], [0.42, y + 0.42, z + 3.2])
        parent = 'tail%d' % i
        z += 3.0
    kit.ellipsoid('tail4', 'tail_tuft', [0, y, z + 1.6], [1.5, 1.5, 3.0], 3, mat='plate', axis='z')
    return kit


# ------------------------------------------------------------------------------------------------- the centipede

SEGMENTS = 16


def centipede():
    pal = dict(COMMON, fur=ramp('140606', '3E1210', '6E2018', '9A3822', 'D06A3A'), belly=ramp('2A1A10', '7A5430', 'AC8048', 'CCA468', 'ECCE98'),
               mark=ramp('050406', '100E14', '1C1A24', '2C2A38', '484660'), plate=ramp('08070A', '16141C', '282634', '444054', '7C7894'))

    def special(c, side, rgb, U, V, P, kit):
        n = c['name']
        if n.startswith('shell') and side == 'up':  # a ring on every plate
            x, z = U * 2 - 1, V * 2 - 1
            r = np.hypot(x * 1.4, z)
            rgb[np.abs(r - 0.62) < 0.10] = kit.palette['fur'][3]
            rgb[r < 0.16] = kit.palette['fur'][3]
        if n.startswith('shell') and side in ('east', 'west', 'south'):
            rgb[V > 0.62] = kit.palette['fur'][2]
        mouth_line(c, side, rgb, V, kit)
        rod_line(c, side, rgb, U, kit)
    kit = WheelKit('wheel_centipede', 3, pal, lambda *a: None, special, EYES, 'wheel', 26)
    g, c = kit.group, kit.cube
    g('root', [0, 0, 0])
    long_ = 4.0
    z = -10.0
    parent = 'root'
    for i in range(SEGMENTS):
        g('seg%d' % i, [0, 3.4, z], parent)
        w = 4.6 * (1 - 0.35 * (i / SEGMENTS) ** 2) * (0.86 if i % 2 else 1.0)
        c('seg%d' % i, 'under%d' % i, [-w * 0.78, 1.6, z], [w * 0.78, 3.6, z + long_], mat='belly', density=0.6)
        c('seg%d' % i, 'shell%d' % i, [-w, 3.2, z - 0.7], [w, 5.2, z + long_ + 0.4], mat='plate', rotation=(5, 0, 0), origin=[0, 4, z], ink=[('z', 'max', 1.5)])
        c('seg%d' % i, 'ridge%d' % i, [-w * 0.45, 5.0, z - 0.2], [w * 0.45, 6.0, z + long_ - 0.4], mat='plate', rotation=(5, 0, 0), origin=[0, 4, z])
        for s, sx in both():
            g('legs%d_%s' % (i, s), [w * 0.8 * sx, 3.0, z + 2], 'seg%d' % i)
            x0, x1 = sorted((w * 0.8 * sx, (w * 0.8 + 4.2) * sx))
            c('legs%d_%s' % (i, s), 'thigh%d%s' % (i, s), [x0, 2.5, z + 1.4], [x1, 3.7, z + 2.6], rotation=(0, 0, 20 * sx), origin=[w * 0.8 * sx, 3, z + 2])
            g('shins%d_%s' % (i, s), [(w * 0.8 + 4.0) * sx, 4.4, z + 2], 'legs%d_%s' % (i, s))
            x0, x1 = sorted(((w * 0.8 + 3.6) * sx, (w * 0.8 + 9.2) * sx))
            c('shins%d_%s' % (i, s), 'spike%d%s' % (i, s), [x0, 3.9, z + 1.6], [x1, 4.8, z + 2.4], mat='plate', rotation=(0, 0, -50 * sx), origin=[(w * 0.8 + 4) * sx, 4.4, z + 2])
        parent = 'seg%d' % i
        z += long_
    for s, sx in both():  # the last pair is a pair of hooks
        g('hook_' + s, [1.6 * sx, 3.6, z], parent)
        c('hook_' + s, 'hook_' + s, [1.6 * sx - 0.7, 3.0, z - 0.4], [1.6 * sx + 0.7, 4.4, z + 6.4], rotation=(-14, 16 * sx, 0), origin=[1.6 * sx, 3.6, z])
        c('hook_' + s, 'hookb_' + s, [2.9 * sx - 0.5, 5.0, z + 5.6], [2.9 * sx + 0.5, 6.0, z + 10.0], mat='plate', rotation=(18, -10 * sx, 0), origin=[2.9 * sx, 5.4, z + 6])
    rods(kit, 'seg3', [(1.2, 5.8, 3.4, -14, -20, 3.6)])
    rods(kit, 'seg6', [(-1.2, 5.8, 15.6, 6, 22, 3.4)])
    g('head', [0, 4.0, -10.0], 'seg0')
    c('head', 'skull', [-3.9, 2.6, -16.2], [3.9, 6.2, -9.6], mat='fur', form=([0, 4.2, -13], [4.6, 2.4, 4.4]))
    c('head', 'helm', [-3.0, 5.9, -15.4], [3.0, 7.2, -9.4], mat='plate', ink=[('z', 'min', 1.5)])
    g('jaw', [0, 2.8, -11], 'head')
    c('jaw', 'jaw', [-2.2, 1.6, -15.6], [2.2, 2.7, -10.4])
    for s, sx in both():
        g('claw_' + s, [3.0 * sx, 3.2, -14.6], 'head')
        c('claw_' + s, 'mandible_' + s, [3.0 * sx - 0.9, 2.4, -20.0], [3.0 * sx + 0.9, 4.0, -14.2], mat='fur', rotation=(0, 16 * sx, 0), origin=[3 * sx, 3.2, -14.6])
        c('claw_' + s, 'mandibleb_' + s, [3.9 * sx - 0.6, 2.6, -23.6], [3.9 * sx + 0.6, 3.7, -19.2], mat='claw', rotation=(0, 40 * sx, 0), origin=[4.0 * sx, 3.2, -19.6])
        g('feeler_' + s, [1.6 * sx, 6.4, -15.4], 'head')
        c('feeler_' + s, 'feeler_a' + s, [1.6 * sx - 0.35, 6.1, -23.0], [1.6 * sx + 0.35, 6.8, -15.0], rotation=(-24, 20 * sx, 0), origin=[1.6 * sx, 6.4, -15.4])
        c('feeler_' + s, 'feeler_b' + s, [1.6 * sx - 0.22, 6.25, -31.4], [1.6 * sx + 0.22, 6.65, -22.8], rotation=(-24, 20 * sx, 0), origin=[1.6 * sx, 6.4, -15.4])
        xe = 3.95 * sx
        c('head', 'eye_' + s, [min(xe, xe + 0.05 * sx), 3.8, -15.6], [max(xe, xe + 0.05 * sx), 5.8, -13.0], mat='eye', sides={'east' if sx > 0 else 'west'})
        c('head', 'eyef_' + s, [2.2 * sx - 1.2, 3.8, -16.28], [2.2 * sx + 1.2, 5.6, -16.22], mat='eye', sides={'north'})
    return kit


# ------------------------------------------------------------------------------------------------- the lobster

def lobster():
    pal = dict(COMMON, fur=ramp('08141C', '163446', '265A72', '3E86A0', '86C4D0'), belly=ramp('2C2A24', '8A7E66', 'B8AC8E', 'D4CAB0', 'F0EADA'),
               mark=ramp('0A1016', '10222E', '1A3646', '284C60', '3E6A80'), plate=ramp('0A1820', '1C4458', '327088', '56A0B4', 'A8DCE0'),
               tip=ramp('2A1006', '8A3A14', 'C8602A', 'EC8C4C', 'FFC890'))

    def markings(c, P, side, U, V):
        if c['name'].startswith('trunk') and side in ('east', 'west', 'up'):
            return rings_on(P, (8.6, 0), 1.6, 2.0, 0.4, 2) if side != 'up' else np.abs(np.hypot(P[..., 0], P[..., 2] + 1) - 3.2) < 0.4
        return None

    def special(c, side, rgb, U, V, P, kit):
        n = c['name']
        if c['mat'] in ('fur', 'plate') and n.startswith(('finger', 'thumb')):
            rgb[...] = rgb * 0.35 + kit.palette['tip'][2] * 0.65
        mouth_line(c, side, rgb, V, kit)
        rod_line(c, side, rgb, U, kit)
    kit = WheelKit('wheel_lobster', 3, pal, markings, special, EYES, 'wheel', 27)
    g, c = kit.group, kit.cube
    g('root', [0, 0, 0])
    g('body', [0, 7, 0], 'root')
    kit.ellipsoid('body', 'trunk', [0, 7.6, 0], [6.4, 4.4, 9.0], 5)
    c('body', 'keel', [-1.0, 11.4, -8.0], [1.0, 13.0, 7.0], mat='plate', rotation=(-3, 0, 0), origin=[0, 11, 0])
    c('body', 'spike', [-0.8, 9.6, -13.6], [0.8, 11.2, -7.0], mat='plate', rotation=(-12, 0, 0), origin=[0, 10, -8])
    rods(kit, 'body', [(2.6, 11.0, -1, -14, -26, 4.2), (-2.6, 11.0, 2, 8, 26, 4.0), (0.6, 12.0, 5, 22, -4, 4.0)])
    g('head', [0, 7.6, -8.0], 'body')
    c('head', 'skull', [-3.8, 5.0, -11.0], [3.8, 9.6, -6.6], form=([0, 7.2, -8.6], [4.6, 3.0, 4.0]))
    g('jaw', [0, 5.6, -9.4], 'head')
    c('jaw', 'jaw', [-2.4, 3.8, -11.6], [2.4, 5.2, -8.4], mat='belly')
    for i in range(3):
        for s, sx in both():
            c('jaw', 'palp_%d%s' % (i, s), [(0.6 + 0.8 * i) * sx - 0.3, 1.8 + 0.3 * i, -12.2], [(0.6 + 0.8 * i) * sx + 0.3, 5.0, -11.4], mat='plate')
    for s, sx in both():
        g('eye_' + s, [2.4 * sx, 9.0, -10.2], 'head')
        c('eye_' + s, 'stalk_' + s, [2.4 * sx - 0.6, 8.8, -10.8], [2.4 * sx + 0.6, 12.0, -9.6], rotation=(0, 0, -14 * sx), origin=[2.4 * sx, 9, -10.2])
        c('eye_' + s, 'ball_' + s, [3.2 * sx - 1.3, 11.6, -11.6], [3.2 * sx + 1.3, 14.0, -9.2], mat='mark')
        c('eye_' + s, 'eye_f' + s, [3.2 * sx - 1.2, 11.7, -11.68], [3.2 * sx + 1.2, 13.9, -11.62], mat='eye', sides={'north'})
        xe = (3.2 + 1.34) * sx
        c('eye_' + s, 'eye_o' + s, [min(xe, xe + 0.05 * sx), 11.7, -11.5], [max(xe, xe + 0.05 * sx), 13.9, -9.3], mat='eye', sides={'east' if sx > 0 else 'west'})
        g('feeler_' + s, [1.4 * sx, 8.6, -11.0], 'head')
        for i in range(4):  # one long rod, thinner and thinner
            w = 0.34 - 0.06 * i
            c('feeler_' + s, 'feeler_%d%s' % (i, s), [1.4 * sx - w, 8.6 - w, -17.2 - i * 5.6], [1.4 * sx + w, 8.6 + w, -11.0 - i * 5.6], mat='tip', rotation=(26, -16 * sx, 0), origin=[1.4 * sx, 8.6, -11.0])
        k = 1.25 if sx > 0 else 0.95  # one claw is for breaking, the other for holding
        g('claw_' + s, [5.0 * sx, 6.4, -6.4], 'body')
        x0, x1 = sorted((4.6 * sx, 9.8 * sx))
        c('claw_' + s, 'uparm_' + s, [x0, 5.4, -8.0], [x1, 8.0, -5.4], rotation=(0, 24 * sx, 8 * sx), origin=[5 * sx, 6.4, -6.6])
        g('fore_' + s, [9.4 * sx, 7.0, -8.8], 'claw_' + s)
        c('fore_' + s, 'forearm_' + s, [9.4 * sx - 1.6, 5.6, -15.4], [9.4 * sx + 1.6, 8.8, -8.4], rotation=(0, -8 * sx, 0), origin=[9.4 * sx, 7, -8.8])
        px, pz = 9.0 * sx, -15.0
        kit.ellipsoid('fore_' + s, 'palm_' + s, [px, 7.4, pz - 3.4 * k], [3.3 * k, 2.3 * k, 4.4 * k], 4, mat='plate')
        c('fore_' + s, 'finger_' + s, [px + 0.4 * sx * k - 1.2 * k, 6.4, pz - 13.6 * k], [px + 0.4 * sx * k + 1.2 * k, 8.8, pz - 6.4 * k], mat='plate', rotation=(0, 7 * sx, 0), origin=[px, 7.4, pz - 6 * k])
        g('pinch_' + s, [px - 1.6 * sx * k, 7.4, pz - 6.0 * k], 'fore_' + s)
        c('pinch_' + s, 'thumb_' + s, [px - 2.2 * sx * k - 0.9 * k, 6.6, pz - 12.4 * k], [px - 2.2 * sx * k + 0.9 * k, 8.4, pz - 5.6 * k], mat='plate', rotation=(0, -12 * sx, 0), origin=[px - 1.8 * sx * k, 7.4, pz - 6 * k])
        for i in range(4):
            z = -3.6 + i * 2.7
            g('legs%d_%s' % (i, s), [5.0 * sx, 5.6, z], 'body')
            x0, x1 = sorted((4.6 * sx, 11.4 * sx))
            c('legs%d_%s' % (i, s), 'thigh%d%s' % (i, s), [x0, 5.0, z - 0.7], [x1, 6.4, z + 0.7], rotation=(0, (-10 + 10 * i) * -sx, 24 * sx), origin=[5 * sx, 5.6, z])
            g('shins%d_%s' % (i, s), [10.8 * sx, 8.4, z + (i - 1) * 1.0], 'legs%d_%s' % (i, s))
            x0, x1 = sorted((10.6 * sx, 20.0 * sx))
            c('shins%d_%s' % (i, s), 'spike%d%s' % (i, s), [x0, 7.8, z + (i - 1) - 0.5], [x1, 8.8, z + (i - 1) + 0.5], mat='tip', rotation=(0, 0, -62 * sx), origin=[10.8 * sx, 8.4, z + (i - 1)])
    parent, z = 'body', 8.0
    for i in range(6):  # the tail: hoops that slide into each other, and a fan
        g('tail%d' % i, [0, 6.8, z], parent)
        w = 5.4 - i * 0.45
        c('tail%d' % i, 'hoop%d' % i, [-w, 4.0, z - 0.6], [w, 10.0 - 0.45 * i, z + 3.4], mat='plate' if i % 2 else 'fur', ink=[('z', 'max', 1.5)], form=([0, 6, z + 1], [w * 1.1, 4.4, 50]))
        parent = 'tail%d' % i
        z += 3.2
    for i in range(5):
        a = (i - 2) * 26
        c('tail5', 'fan%d' % i, [-2.0, 5.4 + 0.05 * i, z - 0.4], [2.0, 6.2 + 0.05 * i, z + 7.4 - abs(i - 2) * 0.5], mat='plate', rotation=(0, a, 0), origin=[0, 5.8, z - 0.8], ink=[('z', 'max', 2)])
    return kit


# ------------------------------------------------------------------------------------------------- the panda

def panda():
    pal = dict(COMMON, fur=ramp('4A4650', 'AAA4AE', 'DAD6DA', 'EFECEE', 'FFFFFF'), belly=ramp('48444C', 'A8A2AA', 'D6D2D4', 'ECE8EA', 'FFFFFF'),
               mark=ramp('08080C', '16161E', '262630', '3C3A48', '605E70'), plate=ramp('08080C', '16161E', '262630', '3C3A48', '605E70'))

    def markings(c, P, side, U, V):
        n = c['name']
        if n.startswith('trunk'):  # the black yoke, and iron rings on the belly
            yoke = P[..., 1] > 19.4 + 0.6 * np.sin(P[..., 0] * 1.3)
            belly = side == 'north' and np.abs(np.hypot(P[..., 0], P[..., 1] - 12.4) - 3.6) < 0.4
            return yoke | belly
        if n.startswith('skull') and side in ('north', 'east', 'west'):
            return np.hypot((np.abs(P[..., 0]) - 3.1) * 0.85, P[..., 1] - 27.4) < 1.9
        return None

    def special(c, side, rgb, U, V, P, kit):
        mouth_line(c, side, rgb, V, kit)
        rod_line(c, side, rgb, U, kit)
    kit = WheelKit('wheel_panda', 3, pal, markings, special, EYES, 'wheel', 28)
    g, c = kit.group, kit.cube
    g('root', [0, 0, 0])
    g('body', [0, 9, 2], 'root')
    kit.ellipsoid('body', 'trunk', [0, 13.4, 1.0], [8.2, 9.2, 7.4], 8, density=0.65)
    rods(kit, 'body', [(3.0, 19.6, 4.6, 30, -20, 4.6), (-3.2, 19.0, 5.0, 34, 22, 4.4), (0.2, 16.6, 7.2, 56, 0, 4.4)])
    g('neck', [0, 21, -1], 'body')
    g('head', [0, 21.6, -1.6], 'neck')
    kit.ellipsoid('head', 'skull', [0, 26.4, -2.6], [6.4, 5.4, 5.6], 6, density=0.75)
    c('head', 'snout', [-2.4, 22.8, -10.0], [2.4, 26.0, -6.6], ink=[('y', 'min', 1.5)], form=([0, 24.4, -8], [3, 2.2, 3]))
    c('head', 'nosetip', [-1.2, 25.0, -10.4], [1.2, 26.3, -9.6], mat='nose')
    g('jaw', [0, 23.0, -6.4], 'head')
    c('jaw', 'jaw', [-2.0, 21.6, -9.6], [2.0, 23.0, -5.6], ink=[('y', 'max', 1.5)])
    for s, sx in both():
        g('ear_' + s, [4.6 * sx, 30.6, -1.8], 'head')
        kit.ellipsoid('ear_' + s, 'ear_' + s, [4.8 * sx, 31.8, -1.8], [2.0, 2.0, 1.0], 3, mat='plate')
        c('head', 'eyef_' + s, [2.9 * sx - 1.15, 26.3, -8.24], [2.9 * sx + 1.15, 28.3, -8.18], mat='eye', sides={'north'})
        c('head', 'socket_' + s, [2.9 * sx - 1.7, 25.6, -8.12], [2.9 * sx + 1.7, 29.0, -6.4], mat='mark')
        # arms: thick and black, with iron cuffs in rings
        g('claw_' + s, [7.2 * sx, 19.4, -0.6], 'body')
        kit.limb('claw_' + s, 'uparm_' + s, (7.8 * sx, 20.6, -0.8), 8.6, 3.3, 2.8, 4, mat='plate', rotation=(0, 0, 16 * sx), origin=[7.2 * sx, 19.4, -0.6])
        g('fore_' + s, [9.6 * sx, 12.8, -1.0], 'claw_' + s)
        kit.limb('fore_' + s, 'forearm_' + s, (9.8 * sx, 13.8, -1.0), 7.6, 2.9, 3.1, 4, mat='plate', origin=[9.6 * sx, 12.8, -1])
        for i in range(4):
            c('fore_' + s, 'nail_%d%s' % (i, s), [(8.2 + i * 1.0) * sx - 0.3, 5.0, -4.6], [(8.2 + i * 1.0) * sx + 0.3, 7.0, -3.4], mat='bone')
        g('leg_b' + s, [4.6 * sx, 7.4, 0.6], 'root')
        kit.limb('leg_b' + s, 'leg_b' + s, (4.8 * sx, 9.4, 0.4), 6.4, 3.9, 3.4, 3, mat='plate')
        g('shin_b' + s, [4.8 * sx, 4.2, 0], 'leg_b' + s)
        g('foot_b' + s, [4.8 * sx, 2.6, 0], 'shin_b' + s)
        c('shin_b' + s, 'shin_b' + s, [4.8 * sx - 3.0, 1.6, -3.0], [4.8 * sx + 3.0, 4.6, 3.4], mat='plate')
        c('foot_b' + s, 'foot_b' + s, [4.8 * sx - 2.9, 0, -6.4], [4.8 * sx + 2.9, 2.8, 3.0], mat='plate', ink=[('y', 'min', 1.5)])
        for i in range(4):
            c('foot_b' + s, 'toe_%d%s' % (i, s), [(3.0 + i * 1.2) * sx - 0.35, 0, -7.4], [(3.0 + i * 1.2) * sx + 0.35, 1.2, -6.2], mat='bone')
    g('tail0', [0, 7.2, 8.0], 'body')
    kit.ellipsoid('tail0', 'tail0', [0, 7.4, 8.8], [1.9, 1.9, 1.7], 3)
    return kit


ALL = dict(chameleon=chameleon, dog=dog, bird=bird, rhino=rhino, ox=ox, centipede=centipede, lobster=lobster, panda=panda)

if __name__ == '__main__':
    for kind in sys.argv[1:] or ALL:
        kit = ALL[kind]()
        res, w = kit.write()
        print('%s: %d cubes, %dx%d texture' % (kind, len(kit.cubes), w, w))
