#!/usr/bin/env python3
"""gen_wheel.py - the eight animals of the Rinnegan's Path of the Beasts (docs/WAVE_RINNEGAN_2.md, 0.58.0): writes
models/bb/wheel_<kind>.bbmodel and textures/entity/wheel/wheel_<kind>.png with their glow.

The kinds are the old story's (a chameleon whose tail is a snake, a dog that becomes many, a bird with a drill for a beak, a
rhinoceros, an ox, a centipede, a lobster that spits foam, a panda as hard as iron); the bodies, colours and faces are NOIRM's
own. What ties them together: ringed eyes, black rods in the back, and rings drawn on the flank like ink on wet paper.
0.58.0 (the owner: "bigger and more terrifying to look at, with more exaggerated features"): each is built round one thing that
is far too large: the drill, the horn, the claws, the jaws, the sail.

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
    'steel': ramp('0C0E14', '2A2E3A', '505868', '868EA2', 'D8DEEA'),
    'bronze': ramp('24140A', '5E381A', '96602E', 'C28C4A', 'F0C884'),
    'lit': ramp('4A2E9A', '7A5CD8', '9C86EC', 'C4B2FF', 'F0EAFF'),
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

    def paint_face(self, c, side, tw, th):
        rgb, alpha, glow = super().paint_face(c, side, tw, th)
        if c['mat'] == 'lit':  # light that comes out of a crack
            glow[..., :3] = self.palette['lit'][3]
            glow[..., 3] = 150 + 90 * self.rng_for('lit', c['name'], side).random((th, tw))
        return rgb, alpha, glow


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
        kit.cube(group, 'rod_%d%s' % (i, group), [x - 0.5, y - 2, z - 0.5], [x + 0.5, y + long_, z + 0.5], mat='rod', rotation=(rx, 0, rz), origin=[x, y, z])
        kit.cube(group, 'rodtip_%d%s' % (i, group), [x - 0.28, y + long_, z - 0.28], [x + 0.28, y + long_ + 1.4, z + 0.28], mat='rod', rotation=(rx, 0, rz), origin=[x, y, z])


def both():
    return (('l', 1), ('r', -1))


def v3(*a):
    return np.array(a, dtype=float)


def bez(points, n):
    """n + 1 points along the curve those points pull (any number of them)."""
    out = []
    for i in range(n + 1):
        p = [v3(*q) for q in points]
        t = i / n
        while len(p) > 1:
            p = [a * (1 - t) + b * t for a, b in zip(p, p[1:])]
        out.append(p[0])
    return out


def bar(kit, group, name, a, b, w, h=None, mat='fur', over=0.0, **kw):
    """A box from a to b, w and h its half width and half height."""
    a, b = v3(*a), v3(*b)
    d = b - a
    long_ = max(1e-3, float(np.linalg.norm(d)))
    d = d / long_
    m = (a + b) / 2
    h = w if h is None else h
    rot = (math.degrees(math.asin(max(-1, min(1, d[1])))), math.degrees(math.atan2(-d[0], -d[2])) if abs(d[0]) + abs(d[2]) > 1e-6 else 0, 0)
    half = long_ / 2 + over
    kit.cube(group, name, [m[0] - w, m[1] - h, m[2] - half], [m[0] + w, m[1] + h, m[2] + half], mat=mat, rotation=rot, origin=list(m), **kw)


def chain(kit, group, name, pts, r0, r1, mat='fur', flat=1.0, over=0.25, power=1.0, **kw):
    """Boxes that follow a curve, thinner towards its end: horns, claws, necks."""
    n = len(pts) - 1
    for i in range(n):
        r = r0 + (r1 - r0) * ((i + 0.35) / n) ** power
        bar(kit, group, '%s_%d' % (name, i), pts[i], pts[i + 1], r, r * flat, mat=mat, over=over * r, **kw)


def spike(kit, group, name, at, to, w, mat='bone', flat=1.0, steps=2):
    """Something with a point."""
    a, b = v3(*at), v3(*to)
    for i in range(steps):
        k = 1 - i / steps
        bar(kit, group, '%s_%d' % (name, i), a + (b - a) * (i / steps), a + (b - a) * ((i + 1) / steps), w * k, w * k * flat, mat=mat, density=0.8)


def teeth(kit, group, name, a, b, n, long_, down, w=0.42, mat='bone', big=(), seed=0):
    """n of them from a to b, uneven, in the direction down."""
    rng = np.random.default_rng(seed + n)
    a, b, down = v3(*a), v3(*b), v3(*down)
    for i in range(n):
        at = a + (b - a) * ((i + 0.5) / n)
        far = long_ * (0.7 + 0.5 * rng.random()) * (1.75 if i in big else 1)
        lean = v3((rng.random() - 0.5) * 0.25, 0, (rng.random() - 0.5) * 0.35)
        spike(kit, group, '%s%d' % (name, i), at, at + (down + lean) * far, w * (1.35 if i in big else 1), mat=mat)


def loft(kit, group, name, stations, n, mat='fur', x=0.0, density=0.7, corner=True, **kw):
    """A round body along z: (z, middle height, half width, half height) here and there, n slices between."""
    zs = np.linspace(stations[0][0], stations[-1][0], n + 1)
    st = np.array(stations, dtype=float)
    for i in range(n):
        z = (zs[i] + zs[i + 1]) / 2
        y, w, h = (float(np.interp(z, st[:, 0], st[:, j])) for j in (1, 2, 3))
        form = ([x, y, z], [w, h, 1000.0])
        for k, (fw, fh) in enumerate(((0.97, 0.62), (0.62, 0.97), (0.84, 0.84))):
            if k == 2 and not corner:
                continue
            pad = 0.03 * k
            kit.cube(group, '%s_%d%s' % (name, i, 'abc'[k]), [x - w * fw, y - h * fh, zs[i] + pad], [x + w * fw, y + h * fh, zs[i + 1] - pad], mat=mat, form=form, density=density, **kw)


def eye(kit, group, name, at, size, side, turn=0.0):
    """One ringed eye: a plate that looks north, or out to a side; turn leans it towards the nose."""
    x, y, z = at
    w, h = size
    if side == 'north':
        kit.cube(group, name, [x - w, y - h, z - 0.03], [x + w, y + h, z + 0.03], mat='eye', sides={'north'}, rotation=(0, 0, turn), origin=[x, y, z], density=2.2)
    else:
        kit.cube(group, name, [x - 0.03, y - h, z - w], [x + 0.03, y + h, z + w], mat='eye', sides={side}, rotation=(turn, 0, 0), origin=[x, y, z], density=2.2)


def limb(kit, name, points, radii, mat='fur', parent='root', foot=None, claws=4, claw=2.4, footmat=None, clawmat='claw', slices=3, flat=1.1):
    """A leg by its joints (hip, knee, ankle), radii at each; foot: half width, height, how far forward."""
    hip, knee, ankle = (v3(*p) for p in points)
    r0, r1, r2 = radii
    kit.group('leg_' + name, list(hip), parent=parent)
    kit.group('shin_' + name, list(knee), parent='leg_' + name)
    kit.group('foot_' + name, list(ankle), parent='shin_' + name)
    chain(kit, 'leg_' + name, 'leg_' + name, bez([hip + v3(0, r0 * 0.5, 0), (hip + knee) / 2, knee], slices), r0, r1 * 1.15, mat, flat=flat, density=0.75)
    kit.ellipsoid('shin_' + name, 'knee_' + name, list(knee), [r1 * 1.12] * 3, 2, mat=mat, density=0.7)
    chain(kit, 'shin_' + name, 'shin_' + name, bez([knee, (knee + ankle) / 2 + v3(0, 0, (knee[2] - ankle[2]) * 0.12), ankle], slices), r1, r2, mat, flat=flat, density=0.8)
    if foot:
        w, h, d = foot
        x, y, z = ankle
        kit.cube('foot_' + name, 'foot_%s' % name, [x - w, 0, z - d * 0.72], [x + w, max(h, y * 0.7), z + d * 0.42], mat=footmat or mat, ink=[('y', 'min', 1.5)])
        kit.cube('foot_' + name, 'ankle_%s' % name, [x - w * 0.72, h * 0.6, z - d * 0.4], [x + w * 0.72, y + r2 * 0.6, z + d * 0.36], mat=footmat or mat)
        for i in range(claws):
            k = (i - (claws - 1) / 2) / max(1, (claws - 1) / 2)
            cx = x + k * w * 0.80
            kit.cube('foot_' + name, 'toe_%s%d' % (name, i), [cx - w * 0.22, 0, z - d * (1.02 - 0.12 * abs(k))], [cx + w * 0.22, h * 0.8, z - d * 0.6], mat=footmat or mat)
            chain(kit, 'foot_' + name, 'nail_%s%d' % (name, i), bez([(cx, h * 0.55, z - d * (0.98 - 0.12 * abs(k))), (cx + k * 0.3, h * 0.7, z - d - claw * 0.6), (cx + k * 0.6, 0.05, z - d - claw)], 3), w * 0.20, w * 0.06, clawmat)


# CREATURES
# ------------------------------------------------------------------------------------------------- the chameleon

def chameleon():
    """A stalker on legs like a spider's, a sail of spines down its back, eyes in towers, and at its other end a hooded snake that is
    as awake as it is."""
    pal = dict(COMMON, fur=ramp('060E0C', '142A24', '24493C', '3C6E56', '7AAE84'), belly=ramp('24241A', '5C5A40', '8A8664', 'ACA684', 'D6D0AE'),
               mark=ramp('100818', '2A1640', '46266A', '633C90', '9068BE'), plate=ramp('081410', '183228', '2C5644', '4A7E60', '8EBE94'),
               web=ramp('1A0A26', '3E1C58', '66328A', '8E50B0', 'C48CDC'))

    def markings(c, P, side, U, V):
        if c['mat'] != 'fur':
            return None
        band = np.abs(((P[..., 2] + 0.35 * P[..., 1] + 1.1 * np.sin(P[..., 1] * 0.5)) % 7.0) - 3.5) < 0.75 + 0.3 * np.sin(P[..., 1] * 0.8)
        dots = (np.sin(P[..., 0] * 2.1 + P[..., 2] * 1.7) * np.sin(P[..., 1] * 2.3) > 0.86)
        return (band & (P[..., 1] > 8)) | dots

    def special(c, side, rgb, U, V, P, kit):
        under(10.4)(c, side, rgb, U, V, P, kit)
        if c['mat'] == 'web' and side in ('east', 'west'):
            x = np.abs(U - 0.5)
            rgb *= (1.12 - 0.5 * x)[..., None]
            rgb[np.abs(np.sin(V * 9 + U * 3)) < 0.10] *= 0.6
        if c['name'].startswith('hood') and side in ('up', 'down'):
            r = np.hypot((U - 0.5) * 2, (V - 0.5) * 2)
            rgb[(r % 0.42) < 0.13] = kit.palette['mark'][3]
    kit = WheelKit('wheel_chameleon', 4, pal, markings, special, EYES, 'wheel', 21)
    g, c = kit.group, kit.cube
    g('root', [0, 0, 0])
    g('body', [0, 14, 2], 'root')
    loft(kit, 'body', 'trunk', [(-9.5, 15.6, 3.8, 4.8), (-5, 16.4, 5.2, 6.8), (0, 16.6, 5.8, 7.6), (5.5, 15.6, 4.8, 6.2), (11, 14.6, 3.0, 3.8)], 9)
    tops = []
    for i in range(12):  # the sail, behind the place where somebody sits
        z = -2.6 + i * 1.45
        y = 15.8 + float(np.interp(z, (-9.5, -5, 0, 5.5, 11), (5.0, 7.0, 7.8, 6.4, 3.8))) - 0.6
        far = 5.0 + 11.5 * math.sin(math.pi * (i + 1.6) / 13.4) ** 1.1
        tip = v3(0, y + far, z + far * 0.42)
        tops.append((v3(0, y, z), tip))
        spike(kit, 'body', 'sail_%d' % i, (0, y - 1.2, z), tip, 0.62, 'bone', 1.0, 4)
    for i in range(11):
        (a, b), (p, q) = tops[i], tops[i + 1]
        for k in range(3):  # skin between the spines, torn at the top
            t0, t1 = k * 0.27, (k + 1) * 0.27 - (0.06 if k == 2 and i % 3 == 0 else 0)
            m0, m1 = (a + (b - a) * t0 + p + (q - p) * t0) / 2, (a + (b - a) * t1 + p + (q - p) * t1) / 2
            wide = np.linalg.norm((a + (b - a) * (t0 + t1) / 2) - (p + (q - p) * (t0 + t1) / 2)) * 0.52
            bar(kit, 'body', 'web_%d%d' % (i, k), m0, m1, 0.16, wide, mat='web', over=0.12)
    rods(kit, 'body', [(3.0, 20.6, -4, -14, -44, 6.8), (-3.4, 20.4, -0.4, 10, 46, 6.4), (3.0, 19.6, 4.4, 24, -42, 6.0)])
    g('neck', [0, 16.4, -8.0], 'body')
    loft(kit, 'neck', 'neck', [(-7.4, 16.2, 4.0, 5.0), (-10.4, 16.8, 4.2, 5.0), (-13.4, 17.2, 4.4, 4.8)], 3)
    g('head', [0, 17.0, -12.4], 'neck')
    loft(kit, 'head', 'skull', [(-12.2, 17.6, 4.4, 4.6), (-16.4, 17.6, 4.8, 4.6), (-21, 16.4, 4.0, 3.2), (-26, 15.6, 3.2, 2.3), (-31.6, 15.2, 2.5, 1.7)], 7, density=0.9)
    for i in range(5):  # the casque: a blade thrown back
        a, b = v3(0, 20.4 - 0.2 * i, -19.4 + 1.7 * i), v3(0, 25.6 + 2.7 * i, -15.4 + 1.9 * i)
        bar(kit, 'head', 'casque_%d' % i, a, b, 1.5 - 0.16 * i, 1.9, mat='plate' if i % 2 else 'fur')
        spike(kit, 'head', 'casquetip_%d' % i, b, b + v3(0, 3.0, 1.2), 0.7, 'bone')
    for i in range(3):
        chain(kit, 'head', 'horn_%d' % i, bez([(0, 16.6 + 0.3 * i, -30.8 + 3.2 * i), (0, 20.0 + 0.6 * i, -33.4 + 3.2 * i), (0, 22.0 + i, -31.0 + 3.6 * i)], 3), 0.8, 0.18, 'bone')
    c('head', 'gum', [-2.4, 13.4, -31.0], [2.4, 14.4, -17.0], mat='mouth')
    for s, sx in both():
        teeth(kit, 'head', 'fang_u' + s, (2.2 * sx, 13.8, -31.0), (3.4 * sx, 13.8, -17.4), 12, 1.8, (0.15 * sx, -1, 0), 0.4, big=(1, 6), seed=2)
        for i in range(4):
            spike(kit, 'head', 'cheek_%d%s' % (i, s), (4.0 * sx, 18.4 - 1.7 * i, -12.8), ((8.2 - 0.6 * i) * sx, 20.8 - 2.6 * i, -8.0), 0.9, 'plate', 0.7)
    g('jaw', [0, 14.0, -13.4], 'head', rotation=(-15, 0, 0))
    c('jaw', 'jaw', [-3.2, 11.0, -20.4], [3.2, 13.2, -12.0], density=0.9)
    c('jaw', 'jaw_b', [-2.5, 11.4, -30.4], [2.5, 13.1, -20.2], density=0.9)
    for s, sx in both():
        teeth(kit, 'jaw', 'fang_l' + s, (2.2 * sx, 13.0, -30.0), (2.9 * sx, 13.0, -16.4), 11, 1.6, (0.15 * sx, 1, 0), 0.4, big=(0, 5), seed=4)
    g('tongue', [0, 13.7, -13], 'jaw')
    c('tongue', 'tongue', [-0.9, 13.2, -18.8], [0.9, 14.0, -12.6], mat='mouth')
    c('tongue', 'tongue_tip', [-1.6, 12.8, -20.8], [1.6, 14.4, -18.4], mat='mouth')
    for s, sx in both():  # eyes in turrets that turn by themselves
        g('eye_' + s, [4.0 * sx, 18.8, -17.6], 'head')
        for i, (r, a, b) in enumerate(((3.1, 3.4, 5.0), (2.6, 5.0, 6.2), (2.1, 6.2, 7.0))):
            x0, x1 = sorted((a * sx, b * sx))
            c('eye_' + s, 'turret_%d%s' % (i, s), [x0, 18.8 - r, -17.6 - r], [x1, 18.8 + r, -17.6 + r], mat='plate' if i % 2 else 'fur')
            c('eye_' + s, 'turretb_%d%s' % (i, s), [x0 + 0.03, 18.8 - r * 0.8, -17.6 - r * 0.8], [x1 - 0.03, 18.8 + r * 0.8, -17.6 + r * 0.8], mat='plate' if i % 2 else 'fur', rotation=(45, 0, 0), origin=[a * sx, 18.8, -17.6])
        eye(kit, 'eye_' + s, 'eye_' + s, (7.08 * sx, 18.8, -17.6), (2.0, 2.0), 'east' if sx > 0 else 'west')
        for end, z, back in (('f', -5.4, -1), ('b', 7.0, 1)):  # knees higher than its back
            name = end + s
            hip, knee, ankle = v3(4.4 * sx, 14.4, z), v3(11.0 * sx, 18.6, z + 2.4 * back), v3(11.8 * sx, 3.0, z + 3.4 * back)
            limb(kit, name, [hip, knee, ankle], (2.7, 1.5, 0.95), foot=None, slices=4)
            spike(kit, 'shin_' + name, 'knee_' + name, knee + v3(0, 0.6, 0), knee + v3(3.0 * sx, 5.0, 1.6 * back), 0.8, 'bone')
            for i, (dx, dz, k) in enumerate(((-0.35, -1, 1.0), (0.45, -0.95, 1.0), (0.1, 1, 0.8))):
                p, d = ankle + v3(0, -0.6, 0), v3(dx * sx, 0, dz)
                chain(kit, 'foot_' + name, 'toe_%s%d' % (name, i), bez([p, p + d * 2.4 * k + v3(0, 1.0, 0), p + d * 4.6 * k + v3(0, -1.6, 0)], 3), 1.1, 0.9)
                chain(kit, 'foot_' + name, 'nail_%s%d' % (name, i), bez([p + d * 4.4 * k + v3(0, -1.4, 0), p + d * 6.6 * k + v3(0, 0.6, 0), p + d * 7.6 * k + v3(0, -2.3, 0)], 3), 0.65, 0.12, 'claw')
    # the tail: a snake that has a mind of its own
    z, y = 11.0, 14.4
    parent = 'body'
    for i in range(8):
        g('tail%d' % i, [0, y, z], parent)
        r = 2.9 - 0.10 * i
        kit.ellipsoid('tail%d' % i, 'tail%d' % i, [0, y, z + 2.0], [r, r, 3.0], 3, axis='z', density=0.65)
        spike(kit, 'tail%d' % i, 'tailspine_%d' % i, (0, y + r * 0.7, z + 1.0), (0, y + r + 2.4, z + 3.4), 0.5, 'bone')
        parent = 'tail%d' % i
        z += 3.8
    g('snake', [0, y, z], parent)
    for i in range(3):  # the hood
        w = (3.6, 6.4, 5.0)[i]
        c('snake', 'hood_%d' % i, [-w, y - 0.7, z - 3.4 + 2.3 * i], [w, y + 0.7, z - 1.0 + 2.3 * i], mat='plate', density=1.0)
    c('snake', 'snake_skull', [-3.0, y - 0.8, z + 2.6], [3.0, y + 2.4, z + 9.0], density=0.9)
    c('snake', 'snake_snout', [-2.2, y - 0.8, z + 8.8], [2.2, y + 1.6, z + 13.0], density=0.9)
    c('snake', 'snake_gum', [-1.9, y - 1.2, z + 4.0], [1.9, y - 0.6, z + 12.6], mat='mouth')
    g('snake_jaw', [0, y - 0.9, z + 3.4], 'snake', rotation=(16, 0, 0))
    c('snake_jaw', 'jaw_snake', [-2.4, y - 2.2, z + 3.0], [2.4, y - 1.0, z + 12.2], density=0.9)
    for s, sx in both():
        bar(kit, 'snake', 'brow_s' + s, (3.3 * sx, y + 3.0, z + 3.4), (1.6 * sx, y + 2.0, z + 10.4), 0.8, 0.55, mat='plate')
        chain(kit, 'snake', 'fang_' + s, bez([(1.5 * sx, y - 0.9, z + 11.8), (1.6 * sx, y - 3.4, z + 12.6), (1.5 * sx, y - 5.2, z + 10.8)], 3), 0.55, 0.14, 'bone')
        teeth(kit, 'snake_jaw', 'fang_j' + s, (1.8 * sx, y - 1.2, z + 11.6), (2.0 * sx, y - 1.2, z + 5.0), 6, 1.0, (0, 1, 0), 0.3, seed=4)
        eye(kit, 'snake', 'eye_s' + s, (3.08 * sx, y + 1.0, z + 6.2), (1.35, 1.05), 'east' if sx > 0 else 'west')
        bar(kit, 'snake_jaw', 'fork_' + s, (0, y - 0.8, z + 11.0), (1.1 * sx, y - 1.2, z + 17.4), 0.22, 0.18, mat='mouth')
    return kit


# ------------------------------------------------------------------------------------------------- the dog

def dog():
    """Starved, all ribs and hackles, with a head as long as its chest and a seam of light down the middle of it: that is where it
    comes apart into two. The model has one head; the game draws as many as there are (client/rinnegan/WheelBeastRenderer)."""
    pal = dict(COMMON, fur=ramp('07060A', '18161F', '2A2732', '423D4E', '6E6880'), belly=ramp('1C1418', '483A3C', '6E5C58', '8E7C74', 'B4A496'),
               mark=ramp('1A0608', '4E1214', '8A2420', 'AE3A2C', 'D06848'), plate=ramp('050508', '100E16', '1C1A26', '34303F', '625C74'))

    def markings(c, P, side, U, V):
        n = c['name']
        if c['mat'] != 'fur':
            return None
        if n.startswith('trunk') and side in ('east', 'west', 'up'):
            return rings_on(P, (18.6, -6.4), 1.5, 2.0, 0.5, 2)
        if n.startswith(('leg', 'shin')):
            return np.abs(((P[..., 1] + 0.4 * np.sin(P[..., 0] * 3)) % 3.0) - 1.5) < 0.30
        if n.startswith('skull'):
            return (np.abs(np.abs(P[..., 0]) - 1.9) < 0.28) & (P[..., 2] < -16)
        return None

    kit = WheelKit('wheel_dog', 4, pal, markings, under(13.4), EYES, 'wheel', 22)
    g, c = kit.group, kit.cube
    g('root', [0, 0, 0])
    g('body', [0, 16, 1], 'root')
    loft(kit, 'body', 'trunk', [(-12.5, 18.4, 3.0, 4.2), (-9.5, 18.4, 5.0, 6.4), (-6, 18.2, 5.6, 7.4), (-1, 17.8, 4.9, 6.4), (4, 18.4, 2.7, 3.5), (8.4, 18.0, 3.7, 4.6), (12.4, 17.6, 2.0, 2.8)], 10)
    for s, sx in both():
        kit.ellipsoid('body', 'shoulder_' + s, [4.4 * sx, 18.0, -7.2], [2.6, 5.6, 4.0], 4, density=0.7)
        kit.ellipsoid('body', 'haunch_' + s, [3.4 * sx, 17.4, 8.6], [2.4, 4.6, 3.8], 4, density=0.7)
        for i in range(6):  # ribs that stand out of the hide
            z = -4.4 + i * 1.75
            w = 5.6 - 0.42 * i
            chain(kit, 'body', 'rib_%s%d' % (s, i), bez([(1.0 * sx, 24.0 - 0.32 * i, z - 0.6), (w * 1.35 * sx, 22.6 - 0.3 * i, z), (w * 1.22 * sx, 15.0, z + 0.9), (1.8 * sx, 11.8 + 0.55 * i, z + 0.2)], 5), 0.52, 0.42, 'bone', density=0.7)
    for i in range(12):  # the spine, and what stands on it
        z = -11.0 + i * 2.1
        y = 24.2 - 0.02 * i - (2.2 if i > 6 else 0) - (0.9 if i in (5, 6) else 0)
        far = 7.4 - abs(i - 2.4) * 0.62
        spike(kit, 'body', 'hackle_%d' % i, (0, y - 1.4, z), (0.5 * (-1) ** i, y + far * 0.72, z + far * 0.78), 1.05 - 0.04 * i, 'plate', 0.8, 3)
        for s, sx in both():
            if i < 8:
                spike(kit, 'body', 'hackle_%d%s' % (i, s), (1.6 * sx, y - 1.2, z + 0.8), (3.6 * sx, y + far * 0.42, z + 0.8 + far * 0.62), 0.8, 'plate', 0.8, 2)
        c('body', 'vert_%d' % i, [-0.75, y - 0.6, z - 0.7], [0.75, y + 0.7, z + 0.5], mat='bone')
    rods(kit, 'body', [(2.4, 22.4, -5, -10, -34, 7.4), (-2.6, 22.2, -2, 16, 34, 6.6), (1.2, 21.0, 6.5, 30, -12, 6.4), (-1.6, 21.0, 9.5, 12, 24, 5.4)])
    # one neck, one head
    g('neck', [0, 19.6, -9.6], 'body')
    chain(kit, 'neck', 'neck', bez([(0, 18.8, -8.6), (0, 21.0, -12.6), (0, 25.4, -14.6), (0, 26.0, -17.4)], 5), 4.2, 3.1, 'fur', density=0.75)
    for i in range(4):
        spike(kit, 'neck', 'nape_%d' % i, (0, 23.8 + i * 1.5, -10.2 - i * 1.7), (0.4 * (-1) ** i, 27.6 + i * 1.4, -5.4 - i * 1.5), 1.1, 'plate', 0.8, 3)
        for s, sx in both():
            spike(kit, 'neck', 'nape_%d%s' % (i, s), (2.2 * sx, 22.0 + i * 1.5, -10.6 - i * 1.7), (5.0 * sx, 24.0 + i * 1.4, -6.0 - i * 1.6), 0.95, 'plate', 0.8, 2)
    g('head', [0, 25.8, -16.6], 'neck')
    loft(kit, 'head', 'skull', [(-15.0, 26.0, 2.9, 3.0), (-18.5, 26.4, 4.0, 3.5), (-22.0, 26.2, 3.5, 2.7)], 4, density=0.9)
    loft(kit, 'head', 'snout', [(-22.0, 25.9, 2.9, 2.3), (-27, 25.4, 2.3, 1.8), (-33.0, 25.0, 1.9, 1.5)], 5, density=0.9, corner=False)
    c('head', 'gum_u', [-2.2, 23.3, -32.6], [2.2, 24.3, -19.0], mat='mouth')
    c('head', 'nosetip', [-1.3, 25.4, -34.2], [1.3, 27.0, -32.4], mat='nose')
    for i in range(4):  # the skin of its nose drawn up in folds
        c('head', 'fold_%d' % i, [-2.5 + 0.12 * i, 26.6 - 0.12 * i, -24.0 - i * 1.7], [2.5 - 0.12 * i, 27.9 - 0.2 * i, -23.2 - i * 1.7], mat='plate', rotation=(16, 0, 0), origin=[0, 27, -24 - i * 1.7])
    c('head', 'seam_a', [-0.22, 27.2, -33.0], [0.22, 28.1, -22.0], mat='lit', rotation=(-7, 0, 0), origin=[0, 27.8, -22])
    c('head', 'seam_b', [-0.24, 28.4, -22.4], [0.24, 30.1, -15.0], mat='lit')
    c('neck', 'seam_c', [-0.22, 27.4, -15.4], [0.22, 28.6, -13.6], mat='lit')
    for s, sx in both():
        bar(kit, 'head', 'brow_' + s, (0.8 * sx, 27.4, -24.6), (4.2 * sx, 30.4, -17.4), 1.0, 0.9, mat='plate')
        c('head', 'socket_' + s, [min(3.3 * sx, 4.05 * sx), 25.7, -22.6], [max(3.3 * sx, 4.05 * sx), 28.4, -18.4], mat='nose')
        eye(kit, 'head', 'eye_' + s, (4.14 * sx, 27.0, -20.6), (1.75, 1.15), 'east' if sx > 0 else 'west', -14)
        eye(kit, 'head', 'eyef_' + s, (2.7 * sx, 27.5, -22.2), (1.15, 0.95), 'north', 20 * sx)
        teeth(kit, 'head', 'fang_u' + s, (2.05 * sx, 23.7, -32.4), (2.25 * sx, 23.7, -19.6), 9, 1.9, (0.1 * sx, -1, 0), 0.44, big=(1,), seed=3)
        chain(kit, 'head', 'cheek_' + s, bez([(2.9 * sx, 24.4, -20.4), (3.7 * sx, 22.6, -19.4), (3.0 * sx, 20.8, -20.0)], 3), 0.5, 0.35, 'mouth')
        g('ear_' + s, [2.6 * sx, 28.6, -16.6], 'head')
        chain(kit, 'ear_' + s, 'ear_' + s, bez([(2.6 * sx, 28.6, -17.0), (4.0 * sx, 33.0, -15.0), (6.2 * sx, 36.0, -9.6)], 4), 1.5, 0.35, 'fur', flat=0.45)
    teeth(kit, 'head', 'fang_f', (-1.5, 23.7, -32.9), (1.5, 23.7, -32.9), 4, 1.6, (0, -1, -0.15), 0.38, seed=9)
    g('jaw', [0, 23.6, -18.6], 'head', rotation=(-17, 0, 0))
    c('jaw', 'jaw', [-2.3, 21.4, -24.0], [2.3, 23.2, -17.0], density=0.9)
    c('jaw', 'jaw_b', [-1.8, 21.6, -31.4], [1.8, 23.0, -23.8], density=0.9)
    c('jaw', 'jaw_c', [-1.3, 20.9, -30.6], [1.3, 21.9, -22.0], mat='plate')
    for s, sx in both():
        teeth(kit, 'jaw', 'fang_l' + s, (1.65 * sx, 22.9, -31.0), (2.0 * sx, 22.9, -20.4), 8, 1.7, (0.1 * sx, 1, 0), 0.4, big=(0,), seed=5)
    chain(kit, 'jaw', 'tongue', bez([(0, 23.3, -21), (0, 24.0, -28), (0.4, 23.6, -33.4), (0.9, 18.6, -34.6)], 7), 1.15, 0.7, 'mouth', flat=0.35)
    # legs like stilts
    for s, sx in both():
        limb(kit, 'f' + s, [(4.6 * sx, 16.0, -7.4), (5.2 * sx, 9.6, -5.0), (4.8 * sx, 3.0, -7.6)], (2.5, 1.35, 1.0), foot=(1.9, 1.6, 3.4), claw=2.8)
        limb(kit, 'b' + s, [(3.8 * sx, 16.6, 8.8), (4.7 * sx, 10.6, 5.6), (4.3 * sx, 5.4, 12.0)], (2.9, 1.45, 0.95), foot=None)
        chain(kit, 'foot_b' + s, 'hock_' + s, bez([(4.3 * sx, 5.4, 12.0), (4.3 * sx, 3.6, 11.6), (4.3 * sx, 1.4, 10.4)], 2), 1.05, 0.95)
        c('foot_b' + s, 'paw_' + s, [4.3 * sx - 1.8, 0, 6.6], [4.3 * sx + 1.8, 1.7, 11.4], ink=[('y', 'min', 1.5)])
        for i in range(4):
            k = (i - 1.5) / 1.5
            chain(kit, 'foot_b' + s, 'nail_b%s%d' % (s, i), bez([((4.3 * sx) + k * 1.4, 1.0, 6.8), ((4.3 * sx) + k * 1.6, 1.4, 5.2), ((4.3 * sx) + k * 1.8, 0.05, 4.0)], 3), 0.42, 0.12, 'claw')
        spike(kit, 'shin_f' + s, 'spur_' + s, (5.1 * sx, 9.0, -4.2), (5.6 * sx, 10.4, -0.6), 0.7, 'bone')
    parent = 'body'
    pts = bez([(0, 19.0, 11.4), (0, 21.0, 18), (0, 17.0, 26), (0, 21.0, 38)], 10)
    for i in range(5):
        a, m, b = pts[2 * i], pts[2 * i + 1], pts[2 * i + 2]
        g('tail%d' % i, list(a), parent)
        chain(kit, 'tail%d' % i, 'tail%d' % i, [a, m, b], 1.5 - 0.24 * i, 1.3 - 0.24 * i, 'fur')
        spike(kit, 'tail%d' % i, 'barb_%d' % i, a + v3(0, 0.6, 0.4), a + v3(0, 3.4 - 0.3 * i, 3.4), 0.5, 'bone')
        parent = 'tail%d' % i
    spike(kit, 'tail4', 'sting', pts[10], pts[10] + v3(0, 1.4, 6.4), 0.9, 'bone', 0.5, 3)
    return kit


# ------------------------------------------------------------------------------------------------- the bird

def bird():
    """A carrion bird: a bare neck out of a black ruff, wings of knives, feet that close round a man, and a drill as long as the
    rest of it. The drill turns in three parts, each faster than the one behind it."""
    pal = dict(COMMON, fur=ramp('0E0606', '34120E', '5C2216', '86381E', 'C0683A'), belly=ramp('2A1210', '6A342C', '96574A', 'B87C6A', 'DCB0A0'),
               mark=ramp('080606', '161010', '261C1A', '3A2C28', '584640'), plate=ramp('050506', '121016', '201C26', '3A3442', '6A6276'),
               gold=ramp('241606', '6A4212', 'A8701E', 'D8A040', 'FFE09A'))

    def markings(c, P, side, U, V):
        n = c['name']
        if n.startswith('feather') and c['mat'] == 'fur':
            return (V > 0.72) | (np.abs(V - 0.46) < 0.05)
        if n.startswith('trunk') and side in ('east', 'west'):
            return rings_on(P, (17, 1), 1.4, 1.9, 0.5, 2)
        return None

    def special(c, side, rgb, U, V, P, kit):
        under(12.8)(c, side, rgb, U, V, P, kit)
        n = c['name']
        if n.startswith('drill'):  # turned metal: fine lines round it, a bright edge
            rgb *= 0.86 + 0.24 * (np.sin(V * 40) > 0)[..., None]
            rgb[V < 0.14] = kit.palette['steel'][4]
        if n.startswith('flute'):
            rgb[...] = kit.palette['steel'][4] * 0.75 + rgb * 0.25
            rgb[V > 0.7] = kit.palette['steel'][1]
        if n.startswith('feather') and side in ('up', 'down'):
            rgb[np.abs(U - 0.5) < 0.05] *= 0.5
        if n.startswith('neck') and c['mat'] == 'belly':
            rgb[np.sin(P[..., 1] * 5 + np.sin(P[..., 0] * 2)) > 0.72] *= 0.62
    kit = WheelKit('wheel_bird', 4, pal, markings, special, EYES, 'wheel', 23)
    g, c = kit.group, kit.cube
    g('root', [0, 0, 0])
    g('body', [0, 16, 1], 'root')
    loft(kit, 'body', 'trunk', [(-8.5, 18.4, 3.6, 4.0), (-5, 18.6, 5.4, 6.0), (-1, 17.4, 5.6, 6.2), (4, 16.2, 4.4, 4.8), (9, 15.6, 2.4, 2.8), (12, 15.6, 1.3, 1.6)], 9)
    rods(kit, 'body', [(4.4, 20.8, -4.6, -12, -62, 6.4), (-4.4, 20.8, -4.0, -6, 62, 6.4), (2.2, 18.4, 8.6, 40, -26, 6.0), (-2.2, 18.2, 9.4, 46, 26, 5.6)])
    for i in range(22):  # the ruff: black knives all round the root of its neck
        a = i * math.tau / 22
        r, out = 3.4, 6.6 + 1.2 * (i % 2) + (1.8 if math.sin(a) > 0.4 else 0)
        x, y = math.cos(a), math.sin(a)
        spike(kit, 'body', 'ruff_%d' % i, (x * r, 20.2 + y * r, -8.6), (x * out, 20.6 + y * out + 0.8, -5.4 + 2.2 * (i % 2)), 1.25, 'plate', 0.32, 3)
    g('neck', [0, 20.0, -8.4], 'body')
    chain(kit, 'neck', 'neck', bez([(0, 19.6, -7.2), (0, 20.0, -13.6), (0, 26.6, -11.2), (0, 28.6, -14.6)], 7), 3.1, 2.3, 'belly')
    for i in range(6):
        spike(kit, 'neck', 'bone_n%d' % i, (0, 22.8 + i * 1.15, -10.6 + 0.25 * i), (0, 24.0 + i * 1.3, -8.2 + 0.3 * i), 0.55, 'bone')
    g('head', [0, 28.4, -14.4], 'neck')
    loft(kit, 'head', 'skull', [(-12.6, 28.8, 2.9, 2.8), (-15.6, 29.2, 4.1, 3.9), (-19.6, 28.6, 3.9, 3.7), (-21.4, 28.2, 3.6, 3.5)], 4, density=0.9)
    for i in range(9):  # the crest: laid back
        for s, sx in both():
            k = i / 8
            spike(kit, 'head', 'plume_%d%s' % (i, s), ((0.5 + 0.35 * i) * sx, 32.2 - 0.28 * i, -17.4 + 0.5 * i), ((1.0 + 0.95 * i) * sx, 39.6 - 0.8 * i, -4.6 + 1.0 * i), 0.8, 'plate', 0.35, 3)
    for s, sx in both():
        bar(kit, 'head', 'brow_' + s, (1.4 * sx, 30.6, -21.6), (4.5 * sx, 32.6, -14.4), 0.9, 0.8, mat='plate')
        c('head', 'socket_' + s, [min(3.6 * sx, 4.15 * sx), 27.0, -19.4], [max(3.6 * sx, 4.15 * sx), 31.4, -14.8], mat='nose')
        eye(kit, 'head', 'eye_' + s, (4.24 * sx, 29.4, -17.2), (2.0, 1.75), 'east' if sx > 0 else 'west')
    # the drill
    names = ('drill', 'drill_mid', 'drill_tip')
    zs = (-21.0, -31.0, -40.0)
    g('drill', [0, 28.0, zs[0]], 'head')
    g('drill_mid', [0, 28.0, zs[1]], 'drill')
    g('drill_tip', [0, 28.0, zs[2]], 'drill_mid')
    n, long_ = 24, 30.0
    for i in range(n):
        t = i / n
        r = 5.0 * (1 - t) ** 0.78 + 0.18
        z = zs[0] - 0.2 - t * long_
        group = names[0] if z > zs[1] else names[1] if z > zs[2] else names[2]
        c(group, 'drill_%d' % i, [-r * 0.80, 28 - r * 0.80, z - long_ / n - 0.12], [r * 0.80, 28 + r * 0.80, z], mat='steel', rotation=(0, 0, i * 15), origin=[0, 28, z])
        t2 = (i + 1) / n
        r2 = 5.0 * (1 - t2) ** 0.78 + 0.18
        for k in range(2):  # two blades that wind round it, one long thread each
            p, q = i * 0.55 + k * math.pi, (i + 1) * 0.55 + k * math.pi
            o, o2 = r * 0.98 + 0.12, r2 * 0.98 + 0.12
            bar(kit, group, 'flute_%d%d' % (i, k), (math.cos(p) * o, 28 + math.sin(p) * o, z), (math.cos(q) * o2, 28 + math.sin(q) * o2, z - long_ / n), 0.30 + 0.13 * r, 0.30 + 0.13 * r, mat='steel', over=0.25)
    c('drill', 'collar', [-4.7, 23.3, -22.2], [4.7, 32.7, -20.4], mat='bronze', rotation=(0, 0, 45), origin=[0, 28, -21])
    c('drill', 'collar_b', [-4.7, 23.3, -21.9], [4.7, 32.7, -20.6], mat='bronze')
    g('jaw', [0, 25.2, -17.6], 'head', rotation=(-14, 0, 0))
    chain(kit, 'jaw', 'jaw', bez([(0, 25.0, -16.6), (0, 23.2, -22.6), (0, 24.0, -28.6), (0, 26.0, -31.0)], 6), 1.9, 0.5, 'steel', flat=0.5)
    for s, sx in both():
        teeth(kit, 'jaw', 'saw' + s, (1.3 * sx, 24.6, -27.4), (1.7 * sx, 25.0, -18.0), 7, 1.2, (0, 1, 0.3), 0.36, 'steel', seed=4)
        at = lambda a, b: ([a, b] if sx > 0 else [-b, -a])

        def blade(group, nm, x, y, z, wide, long_, turn, droop=0.0, mat='fur'):
            """One feather: a flat board with a point, turned about its quill."""
            t, d = math.radians(turn), math.radians(droop)
            dx, dz, dy = math.sin(t) * math.cos(d) * sx, math.cos(t) * math.cos(d), -math.sin(d)
            p = v3(x * sx, y, z)
            q = p + v3(dx, dy, dz) * long_ * 0.74
            bar(kit, group, nm, p, q, wide, 0.17, mat=mat)
            bar(kit, group, nm + 'p', q, q + v3(dx, dy, dz) * long_ * 0.26, wide * 0.5, 0.13, mat='plate' if mat == 'fur' else mat)
        g('wing_' + s, [4.4 * sx, 21.0, -3.6], 'body')
        chain(kit, 'wing_' + s, 'arm_' + s, bez([(3.8 * sx, 20.6, -3.6), (9 * sx, 22.4, -5.0), (15 * sx, 21.0, -5.4)], 4), 2.0, 1.4)
        for i in range(6):
            blade('wing_' + s, 'feather_a%d%s' % (i, s), 4.6 + i * 1.9, 20.6 + 0.05 * i, -3.4 - 0.2 * i, 1.35, 13.5 + i * 0.9, 2 + 3 * i)
            blade('wing_' + s, 'covert_a%d%s' % (i, s), 4.4 + i * 1.9, 21.5 + 0.05 * i, -4.0 - 0.2 * i, 1.3, 6.4, 3 + 3 * i, -4, 'plate')
        g('mid_' + s, [15.0 * sx, 21.0, -5.4], 'wing_' + s)
        chain(kit, 'mid_' + s, 'arm2_' + s, bez([(15 * sx, 21.0, -5.4), (21 * sx, 21.4, -7.0), (27.4 * sx, 21.0, -5.8)], 4), 1.5, 1.0)
        for i in range(7):
            blade('mid_' + s, 'feather_b%d%s' % (i, s), 15.6 + i * 1.8, 20.7 + 0.05 * i, -5.2 - 0.12 * i, 1.35, 17.5 + i * 0.7, 14 + 3 * i)
            blade('mid_' + s, 'covert_b%d%s' % (i, s), 15.4 + i * 1.8, 21.5 + 0.05 * i, -5.6 - 0.12 * i, 1.25, 7.4, 14 + 3 * i, -4, 'plate')
        for i in range(3):  # a hand it has kept
            chain(kit, 'mid_' + s, 'hook_%d%s' % (i, s), bez([((25.6 + 0.8 * i) * sx, 21.4, -6.2), ((26.0 + 1.8 * i) * sx, 22.4, -10.4), ((25.4 + 2.6 * i) * sx, 19.2, -12.4)], 4), 0.62, 0.14, 'claw')
        g('tip_' + s, [27.2 * sx, 21.0, -5.8], 'mid_' + s)
        for i in range(8):
            blade('tip_' + s, 'feather_c%d%s' % (i, s), 26.8 + i * 0.35, 20.8 + 0.07 * i, -5.6 - 0.1 * i, 1.15, 21.5 - 0.35 * abs(i - 3), 34 + 8.4 * i)
        # legs: bare below, and feet for carrying
        limb(kit, 'b' + s, [(3.0 * sx, 13.4, 2.6), (4.0 * sx, 9.0, -0.4), (3.6 * sx, 2.4, 3.2)], (3.0, 1.35, 0.95), foot=None, slices=3)
        for i, turn in enumerate((-34, 0, 34, 180)):
            t = math.radians(turn)
            dx, dz = math.sin(t), -math.cos(t)
            p = v3(3.6 * sx, 2.2, 3.2)
            k = 0.9 if turn == 180 else 1.2
            chain(kit, 'foot_b' + s, 'toe_%s%d' % (s, i), bez([p, p + v3(dx * 2.6, 1.6, dz * 2.6) * k, p + v3(dx * 5.4, -1.0, dz * 5.4) * k], 3), 1.15, 0.85, 'gold')
            chain(kit, 'foot_b' + s, 'talon_%s%d' % (s, i), bez([p + v3(dx * 5.2, -0.9, dz * 5.2) * k, p + v3(dx * 8.4, 1.4, dz * 8.4) * k, p + v3(dx * 9.0, -2.4, dz * 9.0) * k], 4), 0.9, 0.12, 'claw')
    g('tail0', [0, 16.0, 10.4], 'body')
    for i in range(9):
        a = math.radians((i - 4) * 9)
        long_ = 19 - abs(i - 4) * 1.6 + (7 if i in (2, 4, 6) else 0)
        p, d = v3((i - 4) * 0.4, 15.8 + 0.06 * i, 9.6), v3(math.sin(a), -0.10, math.cos(a))
        bar(kit, 'tail0', 'feather_t%d' % i, p, p + d * long_ * 0.72, 1.35, 0.17)
        bar(kit, 'tail0', 'feather_tp%d' % i, p + d * long_ * 0.72, p + d * long_, 0.7, 0.13, mat='plate')
    return kit


# ------------------------------------------------------------------------------------------------- the rhinoceros

def rhino():
    """A siege engine with a heart: everything it has is in front. The horn is as long as its body."""
    pal = dict(COMMON, fur=ramp('0A090C', '24222A', '3E3A46', '5A5564', '8C8698'), belly=ramp('141216', '36323A', '565058', '706A72', '948E96'),
               mark=ramp('08060C', '1A1424', '2C2240', '40335C', '5E4E84'), plate=ramp('0C0B10', '2C2A34', '4E4A58', '757082', 'B4AEC2'))

    def markings(c, P, side, U, V):
        n = c['name']
        if n.startswith(('trunk', 'plate_s')) and side in ('east', 'west'):
            return rings_on(P, (18, 4), 2.2, 2.6, 0.7, 3)
        return None

    def special(c, side, rgb, U, V, P, kit):
        under(9.6)(c, side, rgb, U, V, P, kit)
        if c['mat'] in ('fur', 'plate'):  # old skin: folds and cracks
            crack = (np.abs(np.sin(P[..., 1] * 1.1 + 1.7 * np.sin(P[..., 2] * 0.45) + P[..., 0] * 0.3)) < 0.055)
            rgb[crack] *= 0.5
        if c['name'].startswith('horn_a'):  # rings cut into it
            rgb[(np.sin(V * 9 + U) > 0.80)] *= 0.55
    kit = WheelKit('wheel_rhino', 4, pal, markings, special, EYES, 'wheel', 24)
    g, c = kit.group, kit.cube
    g('root', [0, 0, 0])
    g('body', [0, 17, 2], 'root')
    loft(kit, 'body', 'trunk', [(-14.5, 19.4, 6.2, 7.0), (-10, 21.0, 9.4, 10.4), (-5, 20.6, 10.0, 11.2), (2, 18.0, 9.2, 9.6), (9, 17.4, 8.8, 8.8), (15, 16.6, 6.2, 6.8), (17.4, 16.4, 4.2, 5.0)], 9, density=0.6)
    for i, (z, w, y, d, up) in enumerate(((-9.6, 10.4, 17.4, 8.6, 31.4), (-1.6, 10.4, 15.8, 7.6, 29.6), (5.6, 10.0, 15.2, 7.0, 27.2), (12.0, 8.6, 15.0, 6.2, 24.8))):  # plates like laid roof tiles
        for s, sx in both():
            x0, x1 = sorted((w * sx, (w - 1.5) * sx))
            c('body', 'plate_s%d%s' % (i, s), [x0, y - 6.0, z - d / 2], [x1, y + 9.0, z + d / 2], mat='plate', rotation=(0, 0, 9 * sx), origin=[w * sx, y + 8, z], ink=[('y', 'min', 2.5), ('z', 'max', 2)], density=0.7)
            for j in range(3):  # and what grows out of them
                spike(kit, 'body', 'thorn_%d%d%s' % (i, j, s), ((w - 0.4 - 0.5 * j) * sx, y + 7.4 + 1.6 * j, z - 1.6 + 1.6 * j), ((w + 4.4 - 1.0 * j) * sx, y + 11.6 + 2.4 * j, z + 2.6 + 1.6 * j), 1.0 - 0.1 * j, 'bone')
        c('body', 'plate_t%d' % i, [-w * 0.74, up - 2.0, z - d / 2], [w * 0.74, up, z + d / 2], mat='plate', rotation=(-7, 0, 0), origin=[0, up, z], ink=[('z', 'max', 2)], density=0.7)
        c('body', 'plate_u%d' % i, [-w * 0.42, up - 0.6, z - d / 2 + 0.6], [w * 0.42, up + 1.1, z + d / 2 - 0.4], mat='plate', rotation=(-7, 0, 0), origin=[0, up, z], density=0.7)
        spike(kit, 'body', 'ridge_%d' % i, (0, up - 0.2, z - 1.0), (0, up + 6.6 - 1.1 * i, z + 4.0), 1.7 - 0.2 * i, 'bone', 0.8, 3)
    rods(kit, 'body', [(4.6, 30.6, -8, -14, -30, 8.6), (-5.0, 30.0, -1, 10, 32, 8.0), (3.4, 27.2, 7, 26, -16, 7.4), (-3.0, 25.2, 12, 30, 18, 6.6)])
    g('neck', [0, 19.4, -13], 'body')
    loft(kit, 'neck', 'neck', [(-12.0, 19.0, 7.0, 7.4), (-15.5, 17.6, 6.4, 6.8), (-19.0, 16.4, 5.4, 6.0)], 4, density=0.65)
    g('head', [0, 16.4, -17.4], 'neck')
    loft(kit, 'head', 'skull', [(-16.6, 16.4, 5.0, 5.2), (-20, 16.6, 5.4, 5.4), (-25, 14.8, 4.4, 4.4), (-29, 13.6, 3.9, 4.0), (-34.4, 12.6, 3.7, 3.7)], 7, density=0.8)
    c('head', 'boss', [-3.4, 15.2, -36.2], [3.4, 18.6, -27.4], mat='plate', rotation=(-12, 0, 0), origin=[0, 16, -32], ink=[('y', 'min', 2)])
    chain(kit, 'head', 'horn_a', bez([(0, 15.6, -31.6), (0, 20.0, -44.0), (0, 34.0, -46.0), (0, 47.0, -35.0)], 13), 3.5, 0.30, 'bone', power=0.9)
    chain(kit, 'head', 'horn_b', bez([(0, 18.0, -25.6), (0, 24.0, -30.0), (0, 30.4, -26.0)], 6), 2.2, 0.25, 'bone')
    chain(kit, 'head', 'horn_c', bez([(0, 21.0, -20.6), (0, 25.0, -22.6), (0, 27.6, -19.0)], 4), 1.4, 0.22, 'bone')
    g('jaw', [0, 11.6, -20.0], 'head', rotation=(-9, 0, 0))
    c('jaw', 'jaw', [-3.5, 8.4, -32.4], [3.5, 10.8, -18.4], ink=[('y', 'max', 1.5)])
    c('head', 'gum', [-3.2, 9.4, -33.6], [3.2, 10.6, -22.0], mat='mouth')
    for s, sx in both():
        teeth(kit, 'head', 'tusk_u' + s, (3.0 * sx, 10.2, -33.0), (3.4 * sx, 10.4, -22.4), 6, 1.5, (0.1 * sx, -1, 0), 0.6, seed=6)
        teeth(kit, 'jaw', 'tusk_l' + s, (2.8 * sx, 10.6, -31.6), (3.1 * sx, 10.6, -21.0), 6, 1.3, (0.1 * sx, 1, 0), 0.6, seed=7)
        chain(kit, 'jaw', 'tusk_' + s, bez([(3.2 * sx, 9.6, -28.4), (8.4 * sx, 7.4, -32.0), (8.8 * sx, 13.6, -39.6), (5.8 * sx, 19.6, -41.0)], 8), 1.5, 0.2, 'bone')
        bar(kit, 'head', 'brow_' + s, (2.4 * sx, 18.0, -28.0), (5.9 * sx, 21.4, -19.0), 1.4, 1.1, mat='plate')
        c('head', 'socket_' + s, [min(4.4 * sx, 5.25 * sx), 15.2, -25.0], [max(4.4 * sx, 5.25 * sx), 18.8, -20.6], mat='nose')
        eye(kit, 'head', 'eye_' + s, (5.34 * sx, 17.0, -22.9), (1.7, 1.25), 'east' if sx > 0 else 'west', -12)
        eye(kit, 'head', 'eyef_' + s, (3.5 * sx, 17.4, -25.6), (1.2, 0.95), 'north', 22 * sx)
        g('ear_' + s, [4.0 * sx, 21.0, -17.4], 'head')
        chain(kit, 'ear_' + s, 'ear_' + s, bez([(4.0 * sx, 20.4, -17.6), (6.6 * sx, 24.4, -17.4), (8.8 * sx, 25.8, -13.6)], 3), 1.6, 0.5, 'fur', flat=0.45)
        limb(kit, 'f' + s, [(6.6 * sx, 15.0, -8.0), (7.2 * sx, 8.4, -7.0), (7.0 * sx, 3.0, -7.6)], (4.9, 3.6, 3.3), foot=(3.7, 2.4, 5.4), claws=3, claw=1.8, slices=3)
        limb(kit, 'b' + s, [(5.8 * sx, 14.6, 11.0), (6.4 * sx, 8.4, 9.6), (6.2 * sx, 3.0, 11.4)], (4.6, 3.0, 2.7), foot=(3.1, 2.2, 4.8), claws=3, claw=1.6, slices=3)
        for i in range(3):
            spike(kit, 'shin_f' + s, 'greave_%d%s' % (i, s), (7.2 * sx, 9.6 - 2.2 * i, -9.8), (7.8 * sx, 12.0 - 2.2 * i, -13.4 + 0.5 * i), 1.3 - 0.15 * i, 'bone')
    parent = 'body'
    pts = bez([(0, 18.0, 16.4), (0, 17.0, 21.4), (0, 9.4, 25.6)], 6)
    for i in range(3):
        g('tail%d' % i, list(pts[2 * i]), parent)
        chain(kit, 'tail%d' % i, 'tail%d' % i, pts[2 * i:2 * i + 3], 1.5 - 0.25 * i, 1.3 - 0.25 * i, 'fur')
        parent = 'tail%d' % i
    e = pts[6]
    kit.ellipsoid('tail2', 'mace', list(e), [2.7, 2.7, 2.7], 3, mat='plate', density=0.7)
    for i in range(9):
        a, b = i * 2.4, -0.75 + i * 0.19
        d = v3(math.cos(a) * math.sqrt(1 - b * b), b, math.sin(a) * math.sqrt(1 - b * b))
        spike(kit, 'tail2', 'mace_%d' % i, e + d * 2.0, e + d * 5.2, 0.7, 'bone')
    return kit


# ------------------------------------------------------------------------------------------------- the ox

def ox():
    """Its face is bare bone. Four horns, two of them wider than it is long, with bronze rings on chains that ring when it walks."""
    pal = dict(COMMON, fur=ramp('05060C', '12162A', '20284A', '34406C', '5C6CA0'), belly=ramp('0E0E16', '262836', '40445A', '5A5F78', '848AA2'),
               mark=ramp('3A3444', '8C849C', 'BCB4CA', 'D8D2E2', 'FFFFFF'), plate=ramp('1C1822', '5E586C', '8E879E', 'B6B0C4', 'E6E2EE'),
               skull=ramp('2A241C', '8E8168', 'C8BCA0', 'E4DAC2', 'FCF6E4'))

    def markings(c, P, side, U, V):
        n = c['name']
        if n.startswith('trunk') and side in ('east', 'west'):
            return rings_on(P, (19, 6), 2.0, 2.4, 0.5, 3)
        return None

    def special(c, side, rgb, U, V, P, kit):
        under(11.4)(c, side, rgb, U, V, P, kit)
        if c['mat'] == 'skull':
            crack = np.abs(np.sin(P[..., 1] * 0.9 + 2.0 * np.sin(P[..., 0] * 0.9 + P[..., 2] * 0.5))) < 0.045
            rgb[crack] *= 0.42
            rgb *= 0.9 + 0.14 * np.sin(P[..., 1] * 1.3 + P[..., 2] * 0.8)[..., None]
        if c['name'].startswith('horn'):
            rgb[np.sin(V * 11) > 0.82] *= 0.62
    kit = WheelKit('wheel_ox', 4, pal, markings, special, EYES, 'wheel', 25)
    g, c = kit.group, kit.cube
    g('root', [0, 0, 0])
    g('body', [0, 19, 2], 'root')
    loft(kit, 'body', 'trunk', [(-14, 21.4, 5.4, 7.4), (-9.6, 23.6, 8.0, 11.0), (-4, 23.4, 8.4, 11.6), (3, 20.4, 7.0, 8.6), (10, 19.6, 6.8, 7.8), (16, 19.0, 5.6, 6.8), (19, 18.6, 3.6, 4.6)], 10, density=0.6)
    for i in range(15):  # a mane that hangs from the hump to the ground
        z = -14.4 + i * 1.35
        for s, sx in both():
            w = 5.4 + 3.4 * math.sin(math.pi * (i + 1.5) / 17)
            top, low = 31.0 - 0.055 * (i - 6) ** 2, 8.0 + 2.6 * ((i * 7) % 4) / 3 + 0.35 * abs(i - 5)
            pts = [v3(w * 0.62 * sx, top, z), v3((w + 1.0) * sx, (top + low) * 0.54, z + 0.3), v3((w + 0.4) * sx, low, z + 0.9)]
            bar(kit, 'body', 'mane_%d%s' % (i, s), pts[0], pts[1], 0.85, 0.5, mat='plate', density=0.7)
            bar(kit, 'body', 'maneb_%d%s' % (i, s), pts[1], pts[2], 0.7, 0.36, mat='plate', density=0.7)
        spike(kit, 'body', 'crest_%d' % i, (0, top - 0.6, z), (0.5 * (-1) ** i, top + 4.4 - 0.18 * abs(i - 5), z + 3.0), 1.3, 'plate', 0.6, 2)
    rods(kit, 'body', [(3.4, 32.0, -8, -16, -28, 8.0), (-3.8, 31.6, -3, 8, 32, 7.6), (1.4, 28.0, 8, 26, -8, 7.0), (-2.4, 26.0, 13, 16, 26, 6.0)])
    g('neck', [0, 21.6, -12.6], 'body')
    loft(kit, 'neck', 'neck', [(-11.6, 21.6, 5.4, 7.2), (-15, 20.4, 4.8, 6.4), (-18.4, 19.8, 4.2, 5.4)], 4, density=0.65)
    for i in range(6):
        for s, sx in both():
            bar(kit, 'neck', 'beard_%d%s' % (i, s), ((3.0 - 0.4 * i) * sx, 16.4, -17.4 + i * 1.1), ((2.8 - 0.4 * i) * sx, 7.6 + (i % 3) * 1.3, -16.4 + i * 1.1), 0.7, 0.45, mat='plate', density=0.7)
    g('head', [0, 21.0, -17.4], 'neck')
    loft(kit, 'head', 'skull', [(-16.6, 21.6, 3.8, 4.0), (-19.4, 21.8, 4.8, 4.6), (-23.4, 20.6, 4.4, 4.2)], 4, mat='skull', density=0.9)
    pts = bez([(0, 19.6, -22.0), (0, 17.6, -28.4), (0, 11.4, -31.4)], 5)  # the long bone of its face, going down
    for i in range(5):
        w = (4.2, 3.7, 3.3, 3.1, 3.3)[i]
        bar(kit, 'head', 'skull_f%d' % i, pts[i], pts[i + 1], w, 2.7 - 0.2 * i, mat='skull', over=0.5, density=0.9)
        bar(kit, 'head', 'skull_r%d' % i, pts[i] + v3(0, 1.0, -0.7), pts[i + 1] + v3(0, 1.0, -0.7), w * 0.45, 2.6 - 0.2 * i, mat='skull', over=0.4, density=0.9)
    for s, sx in both():
        c('head', 'hole_' + s, [min(0.5 * sx, 2.2 * sx), 10.4, -35.2], [max(0.5 * sx, 2.2 * sx), 14.6, -32.2], mat='nose', rotation=(24, 0, 0), origin=[0, 12.4, -33.4])
        c('head', 'socket_' + s, [min(3.4 * sx, 4.95 * sx), 18.6, -25.2], [max(3.4 * sx, 4.95 * sx), 23.2, -19.8], mat='nose', rotation=(-10, 0, 0), origin=[4 * sx, 21, -22.6])
        c('head', 'socketf_' + s, [min(1.2 * sx, 4.2 * sx), 19.4, -26.0], [max(1.2 * sx, 4.2 * sx), 23.0, -23.4], mat='nose', rotation=(0, 0, 14 * sx), origin=[2.7 * sx, 21, -25])
        eye(kit, 'head', 'eye_' + s, (5.04 * sx, 20.9, -22.6), (1.35, 1.35), 'east' if sx > 0 else 'west')
        eye(kit, 'head', 'eyef_' + s, (2.7 * sx, 21.1, -26.1), (1.0, 1.0), 'north')
        bar(kit, 'head', 'brow_' + s, (0.8 * sx, 22.6, -26.0), (5.4 * sx, 25.0, -19.4), 0.95, 0.9, mat='skull')
        teeth(kit, 'head', 'tooth_u' + s, (2.9 * sx, 10.8, -30.4), (3.4 * sx, 15.4, -23.4), 7, 1.5, (0, -1, 0.25), 0.55, 'skull', seed=6)
        # the great horns: out, down a little, then forward and up
        h = bez([(4.0 * sx, 23.6, -18.6), (17.0 * sx, 27.6, -15.0), (30.0 * sx, 17.0, -19.0), (28.0 * sx, 28.0, -35.0), (17.0 * sx, 40.0, -39.0)], 15)
        chain(kit, 'head', 'horn_' + s, h, 2.9, 0.30, 'bone', power=1.1)
        for k, i in enumerate((2, 6)):
            r = 3.1 - 0.75 * k
            bar(kit, 'head', 'cuff_%d%s' % (k, s), h[i] + (h[i + 1] - h[i]) * 0.2, h[i] + (h[i + 1] - h[i]) * 0.9, r, r, mat='bronze')
        for i in range(5):  # rings on a chain from the second cuff
            p = h[6] + v3(0, -2.6 - 2.1 * i, 0)
            c('head', 'link_%d%s' % (i, s), list(p + v3(-0.75, -1.0, -0.3)) if i % 2 else list(p + v3(-0.3, -1.0, -0.75)), list(p + v3(0.75, 1.0, 0.3)) if i % 2 else list(p + v3(0.3, 1.0, 0.75)), mat='bronze', density=0.7)
        p = h[6] + v3(0, -14.6, 0)
        for i in range(8):
            a, b = math.radians(i * 45), math.radians((i + 1) * 45)
            bar(kit, 'head', 'hoop_%d%s' % (i, s), p + v3(math.cos(a) * 2.4, math.sin(a) * 2.4, 0), p + v3(math.cos(b) * 2.4, math.sin(b) * 2.4, 0), 0.42, 0.42, mat='bronze', over=0.2)
        chain(kit, 'head', 'hornb_' + s, bez([(4.4 * sx, 20.4, -18.6), (12.0 * sx, 17.0, -15.0), (13.0 * sx, 8.6, -21.0), (9.4 * sx, 7.4, -28.4)], 8), 1.6, 0.22, 'bone')
        g('ear_' + s, [4.4 * sx, 22.0, -17.0], 'head')
        chain(kit, 'ear_' + s, 'ear_' + s, bez([(4.2 * sx, 22.6, -16.8), (8.0 * sx, 21.4, -14.6), (10.4 * sx, 18.4, -13.6)], 3), 1.5, 0.5, 'fur', flat=0.45)
        limb(kit, 'f' + s, [(5.4 * sx, 17.4, -8.4), (5.8 * sx, 9.6, -6.8), (5.6 * sx, 3.6, -7.4)], (4.4, 2.6, 2.1), foot=(2.9, 3.0, 3.6), claws=2, claw=1.0, footmat='claw', slices=3)
        limb(kit, 'b' + s, [(4.8 * sx, 17.6, 12.4), (5.4 * sx, 10.4, 9.4), (5.2 * sx, 4.0, 13.4)], (4.6, 2.4, 1.9), foot=(2.7, 2.8, 3.4), claws=2, claw=1.0, footmat='claw', slices=3)
        for i in range(5):
            a = i * 1.25
            for end, z in (('f', -7.4), ('b', 13.4)):
                x = (5.6 if end == 'f' else 5.2) * sx
                bar(kit, 'foot_' + end + s, 'fetlock_%d%s%s' % (i, end, s), (x + math.cos(a) * 1.8, 5.8, z + math.sin(a) * 1.8), (x + math.cos(a) * 3.3, 1.4, z + math.sin(a) * 3.3), 0.75, 0.4, mat='plate', density=0.7)
    g('ring', [0, 10.4, -33.0], 'head')
    for i in range(10):
        a, b = math.radians(i * 36), math.radians((i + 1) * 36)
        bar(kit, 'ring', 'ring_%d' % i, (math.cos(a) * 3.0, 8.0 + math.sin(a) * 3.0, -33.8), (math.cos(b) * 3.0, 8.0 + math.sin(b) * 3.0, -33.8), 0.55, 0.55, mat='bronze', over=0.25)
    g('jaw', [0, 16.4, -20.4], 'head', rotation=(-8, 0, 0))
    chain(kit, 'jaw', 'jawbone', bez([(0, 16.0, -20.0), (0, 12.0, -24.0), (0, 8.8, -29.6)], 4), 2.7, 2.2, 'skull', flat=0.5, density=0.9)
    for s, sx in both():
        teeth(kit, 'jaw', 'tooth_l' + s, (2.1 * sx, 9.8, -29.4), (2.5 * sx, 14.0, -22.4), 6, 1.4, (0, 1, -0.3), 0.5, 'skull', seed=8)
    parent = 'body'
    pts = bez([(0, 22.4, 18.0), (0, 24.0, 24.0), (0, 17.0, 29.0), (0, 13.0, 36.0)], 10)
    for i in range(5):
        g('tail%d' % i, list(pts[2 * i]), parent)
        chain(kit, 'tail%d' % i, 'tail%d' % i, pts[2 * i:2 * i + 3], 0.95 - 0.1 * i, 0.85 - 0.1 * i, 'fur')
        parent = 'tail%d' % i
    for i in range(9):
        a = i * 0.7
        bar(kit, 'tail4', 'tuft_%d' % i, pts[9], pts[10] + v3(math.cos(a) * 1.9, math.sin(a) * 1.9 - 1.0, 4.4 + (i % 3)), 0.6, 0.6, mat='plate', density=0.7)
    return kit


# ------------------------------------------------------------------------------------------------- the centipede

SEGMENTS = 16


def centipede():
    """Plates like roof tiles with blades at their edges, thirty-two scythes to walk on, and pincers that could close round a horse."""
    pal = dict(COMMON, fur=ramp('0E0303', '34100C', '641E14', '94341E', 'DE7038'), belly=ramp('1E100A', '5C3820', '8E6032', 'B68A50', 'E6C48A'),
               mark=ramp('050406', '100E14', '1C1A24', '2C2A38', '484660'), plate=ramp('050407', '100E16', '1E1C28', '363244', '706A8A'),
               tip=ramp('2A0E04', '86320E', 'C85C1E', 'F08E40', 'FFD090'))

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
    kit = WheelKit('wheel_centipede', 4, pal, lambda *a: None, special, EYES, 'wheel', 26)
    g, c = kit.group, kit.cube
    g('root', [0, 0, 0])
    long_ = 4.0
    z = -10.0
    parent = 'root'
    for i in range(SEGMENTS):
        g('seg%d' % i, [0, 5.4, z], parent)
        w = 5.6 * (1 - 0.35 * (i / SEGMENTS) ** 2) * (0.84 if i % 2 else 1.0)
        c('seg%d' % i, 'under%d' % i, [-w * 0.74, 3.2, z], [w * 0.74, 5.6, z + long_], mat='belly', density=0.6)
        c('seg%d' % i, 'shell%d' % i, [-w, 5.2, z - 0.9], [w, 7.6, z + long_ + 0.8], mat='plate', rotation=(7, 0, 0), origin=[0, 6, z], ink=[('z', 'max', 1.5)])
        c('seg%d' % i, 'ridge%d' % i, [-w * 0.5, 7.3, z - 0.3], [w * 0.5, 8.7, z + long_ + 0.2], mat='plate', rotation=(7, 0, 0), origin=[0, 6, z])
        spike(kit, 'seg%d' % i, 'thorn%d' % i, (0, 8.2, z + 0.6), (0, 11.8 - 0.09 * i, z + 4.6), 0.8, 'tip', 0.7)
        for s, sx in both():
            spike(kit, 'seg%d' % i, 'blade%d%s' % (i, s), ((w - 0.4) * sx, 6.4, z + 1.2), ((w + 3.2) * sx, 7.8, z + 5.2), 0.9, 'tip', 0.45)
            # a leg goes up and out, then all the way down
            hip, knee, tip = v3(w * 0.7 * sx, 4.4, z + 2), v3((w + 6.6) * sx, 9.0, z + 1.4), v3((w + 11.4) * sx, 0.0, z + 2.6)
            g('legs%d_%s' % (i, s), list(hip), 'seg%d' % i)
            chain(kit, 'legs%d_%s' % (i, s), 'thigh%d%s' % (i, s), bez([hip, (hip + knee) / 2 + v3(0, 0.9, 0), knee], 2), 0.95, 0.75, 'fur', density=0.7)
            g('shins%d_%s' % (i, s), list(knee), 'legs%d_%s' % (i, s))
            chain(kit, 'shins%d_%s' % (i, s), 'scythe%d%s' % (i, s), bez([knee + v3(0, 0.3, 0), knee + v3(4.6 * sx, -1.0, 0.4), tip], 3), 0.78, 0.14, 'plate', density=0.7)
        parent = 'seg%d' % i
        z += long_
    for s, sx in both():  # the last pair is a pair of hooks
        g('hook_' + s, [1.8 * sx, 5.6, z], parent)
        chain(kit, 'hook_' + s, 'hook_' + s, bez([(1.8 * sx, 5.6, z - 0.4), (8.0 * sx, 7.0, z + 6.0), (7.0 * sx, 8.4, z + 15.0), (1.4 * sx, 10.0, z + 18.0)], 7), 1.15, 0.16, 'fur')
    rods(kit, 'seg3', [(1.4, 8.4, 3.4, -14, -24, 5.4)])
    rods(kit, 'seg6', [(-1.4, 8.4, 15.6, 6, 26, 5.0)])
    rods(kit, 'seg9', [(1.2, 8.4, 27.6, -10, -20, 4.6)])
    g('head', [0, 6.0, -10.0], 'seg0')
    loft(kit, 'head', 'skull', [(-9.0, 6.2, 5.0, 2.6), (-13, 6.4, 5.8, 3.0), (-17.4, 6.0, 4.6, 2.6)], 4, density=0.9)
    c('head', 'helm', [-4.6, 8.4, -16.8], [4.6, 10.0, -8.6], mat='plate', rotation=(6, 0, 0), origin=[0, 9, -12], ink=[('z', 'min', 1.5)])
    for i in range(3):
        spike(kit, 'head', 'crown_%d' % i, ((i - 1) * 2.6, 9.4, -13.0), ((i - 1) * 4.6, 14.6 - abs(i - 1) * 1.4, -7.4), 0.95, 'tip', 0.6, 3)
    for i in range(14):  # a mouth that is a ring of teeth
        a = i * math.tau / 14
        x, y = math.cos(a), math.sin(a)
        spike(kit, 'head', 'maw_%d' % i, (x * 2.7, 5.4 + y * 1.9, -17.4), (x * 0.9, 5.4 + y * 0.6, -20.0), 0.42, 'bone')
    c('head', 'throat', [-2.7, 3.6, -17.62], [2.7, 7.3, -17.2], mat='mouth')
    g('jaw', [0, 3.8, -12], 'head', rotation=(-8, 0, 0))
    c('jaw', 'jaw', [-3.0, 2.0, -18.4], [3.0, 3.6, -11.0])
    for s, sx in both():
        g('claw_' + s, [4.4 * sx, 5.0, -14.6], 'head')
        p = bez([(4.0 * sx, 5.0, -13.6), (12.4 * sx, 5.4, -17.0), (12.6 * sx, 4.6, -30.0), (1.2 * sx, 4.2, -34.0)], 9)
        chain(kit, 'claw_' + s, 'mandible_' + s, p, 2.1, 0.22, 'fur', flat=0.8)
        for i in range(5):  # teeth along the inside
            q = p[3 + i]
            spike(kit, 'claw_' + s, 'barb_%d%s' % (i, s), q, q + v3(-3.0 * sx, 0, -1.0 + 0.3 * i), 0.6 - 0.05 * i, 'tip', 0.7)
        spike(kit, 'claw_' + s, 'sting_' + s, p[8], p[9] + v3(-1.2 * sx, -0.3, -1.6), 0.55, 'lit', 0.8)
        chain(kit, 'jaw', 'inner_' + s, bez([(2.4 * sx, 3.0, -17.6), (5.0 * sx, 2.4, -21.4), (1.0 * sx, 2.0, -24.0)], 4), 0.75, 0.15, 'tip')
        g('feeler_' + s, [2.4 * sx, 9.0, -15.8], 'head')
        chain(kit, 'feeler_' + s, 'feeler_' + s, bez([(2.4 * sx, 9.0, -15.8), (7.0 * sx, 17.0, -24.0), (14.0 * sx, 18.0, -34.0), (19.0 * sx, 9.0, -44.0)], 11), 0.55, 0.14, 'fur')
        eye(kit, 'head', 'eye_' + s, (5.86 * sx, 7.0, -13.8), (1.8, 1.3), 'east' if sx > 0 else 'west')
        eye(kit, 'head', 'eyef_' + s, (3.4 * sx, 7.4, -17.62), (1.35, 1.1), 'north', 16 * sx)
        eye(kit, 'head', 'eyes_' + s, (5.2 * sx, 5.0, -16.6), (0.8, 0.7), 'east' if sx > 0 else 'west')
    return kit


# ------------------------------------------------------------------------------------------------- the lobster

def lobster():
    """It stands on eight stilts with its knees over its back, and carries two claws each as heavy as the rest of it: one that breaks,
    one that cuts. Under its face are four small hands that never stop moving."""
    pal = dict(COMMON, fur=ramp('040C12', '0E2836', '1A465C', '2E6A82', '74B4C4'), belly=ramp('1E1C18', '6A604C', '988C70', 'BAAE92', 'E4DCC6'),
               mark=ramp('060A0E', '0C1A24', '14303E', '22465A', '3A6478'), plate=ramp('06121A', '14384A', '245A70', '3E8298', '92CCD4'),
               tip=ramp('2A0C04', '8A300E', 'D05A20', 'F28E48', 'FFD29A'))

    def markings(c, P, side, U, V):
        if c['name'].startswith('trunk') and side in ('east', 'west'):
            return rings_on(P, (15.4, 0), 1.6, 2.0, 0.5, 2)
        if c['name'].startswith('trunk') and side == 'up':
            return np.abs(np.hypot(P[..., 0], P[..., 2] + 1) - 3.6) < 0.45
        return None

    def special(c, side, rgb, U, V, P, kit):
        n = c['name']
        if n.startswith(('finger', 'thumb')) and c['mat'] == 'plate':
            t = np.clip((-P[..., 2] - 34) / 14, 0, 1)[..., None]
            rgb[...] = rgb * (1 - t * 0.8) + kit.palette['tip'][2] * t * 0.8
        if n.startswith('palm') and side in ('up', 'east', 'west', 'north'):  # scars of what fought back
            rgb[np.abs(np.sin(P[..., 0] * 0.7 + P[..., 2] * 1.1 + 1.4 * np.sin(P[..., 1]))) < 0.05] = kit.palette['plate'][4]
        mouth_line(c, side, rgb, V, kit)
        rod_line(c, side, rgb, U, kit)
    kit = WheelKit('wheel_lobster', 4, pal, markings, special, EYES, 'wheel', 27)
    g, c = kit.group, kit.cube
    g('root', [0, 0, 0])
    g('body', [0, 14, 0], 'root')
    loft(kit, 'body', 'trunk', [(-11.4, 14.6, 4.0, 3.4), (-7, 15.0, 6.6, 5.0), (0, 15.4, 7.4, 5.8), (6, 14.8, 6.8, 5.2), (10, 14.4, 5.4, 4.4)], 7)
    chain(kit, 'body', 'rostrum', bez([(0, 18.0, -8.0), (0, 20.4, -16.0), (0, 24.0, -25.0)], 6), 1.7, 0.2, 'plate')
    for i in range(6):
        z = -7.6 + i * 2.9
        spike(kit, 'body', 'keel_%d' % i, (0, 19.4 + 0.6 * math.sin(i), z), (0, 26.0 - 0.7 * i, z + 4.0), 1.15, 'tip', 0.6, 3)
        for s, sx in both():
            spike(kit, 'body', 'keel_%d%s' % (i, s), (5.4 * sx, 18.0, z), (10.4 * sx, 22.6 - 0.5 * i, z + 3.4), 0.95, 'tip', 0.6)
    rods(kit, 'body', [(3.2, 19.8, -2, -14, -34, 6.6), (-3.4, 19.8, 2, 8, 34, 6.2), (0.8, 20.6, 6, 26, -6, 6.0)])
    g('head', [0, 14.6, -10.0], 'body')
    loft(kit, 'head', 'skull', [(-9.0, 14.4, 5.0, 3.8), (-12.6, 14.2, 4.6, 3.6), (-14.8, 13.8, 3.4, 2.8)], 3, density=0.9)
    c('head', 'throat', [-2.2, 11.8, -15.1], [2.2, 14.4, -14.4], mat='mouth')
    g('jaw', [0, 11.8, -12.4], 'head')
    c('jaw', 'jaw', [-3.2, 9.6, -15.4], [3.2, 11.6, -11.0], mat='belly')
    for i in range(4):  # a beard that chews
        for s, sx in both():
            chain(kit, 'jaw', 'palp_%d%s' % (i, s), bez([((0.6 + 0.85 * i) * sx, 11.0, -15.2), ((1.0 + 1.2 * i) * sx, 9.6, -18.4), ((0.5 + 0.7 * i) * sx, 5.0 + 0.5 * i, -17.0)], 4), 0.5, 0.18, 'tip')
    for s, sx in both():
        for i in range(2):  # the small hands
            p = bez([((3.4 + i) * sx, 10.6, -11.0 + 2.6 * i), ((9.0 + 1.5 * i) * sx, 8.0, -15.0), ((5.6 + 2.4 * i) * sx, 7.0 - i, -21.0 + 2.0 * i)], 5)
            chain(kit, 'jaw', 'arm_%d%s' % (i, s), p, 0.85, 0.65, 'fur')
            e = p[5]
            for k, dx in enumerate((-1.5, 1.5)):
                chain(kit, 'jaw', 'hand_%d%d%s' % (i, k, s), bez([e, e + v3(dx * 1.3, 0.3, -2.0), e + v3(dx * 0.2, 0, -4.4)], 3), 0.62, 0.15, 'tip')
        g('eye_' + s, [3.0 * sx, 16.8, -12.0], 'head')
        chain(kit, 'eye_' + s, 'stalk_' + s, bez([(3.0 * sx, 16.6, -12.0), (4.6 * sx, 20.0, -14.4), (6.0 * sx, 23.0, -15.2)], 4), 1.0, 0.8, 'fur')
        c('eye_' + s, 'ball_' + s, [6.2 * sx - 2.1, 21.8, -17.4], [6.2 * sx + 2.1, 26.0, -13.2], mat='mark')
        eye(kit, 'eye_' + s, 'eye_f' + s, (6.2 * sx, 23.9, -17.48), (1.95, 1.95), 'north')
        eye(kit, 'eye_' + s, 'eye_o' + s, ((6.2 + 2.18) * sx, 23.9, -15.3), (1.95, 1.95), 'east' if sx > 0 else 'west')
        g('feeler_' + s, [1.8 * sx, 15.8, -14.0], 'head')
        for k in range(2):  # whips
            chain(kit, 'feeler_' + s, 'feeler_%d%s' % (k, s), bez([(1.8 * sx, 15.8, -14.0), ((5.0 + 6 * k) * sx, 26.0 - 5 * k, -26.0), ((12.0 + 8 * k) * sx, 30.0 - 9 * k, -42.0), ((22.0 + 6 * k) * sx, 20.0 - 9 * k, -52.0)], 11), 0.6, 0.12, 'tip')
        # the great claws
        k = 1.42 if sx > 0 else 1.12  # one is for breaking, the other for cutting
        g('claw_' + s, [6.0 * sx, 14.4, -8.0], 'body')
        chain(kit, 'claw_' + s, 'uparm_' + s, bez([(5.4 * sx, 14.4, -7.4), (12.0 * sx, 19.0, -8.6), (15.6 * sx, 17.0, -13.0)], 4), 1.9, 2.3, 'fur')
        spike(kit, 'claw_' + s, 'elbow_' + s, (13.4 * sx, 18.4, -10.0), (17.4 * sx, 24.0, -7.4), 1.2, 'tip')
        g('fore_' + s, [15.6 * sx, 17.0, -13.0], 'claw_' + s)
        chain(kit, 'fore_' + s, 'forearm_' + s, bez([(15.6 * sx, 17.0, -12.4), (17.6 * sx, 15.6, -17.0), (15.4 * sx, 14.4, -21.4)], 3), 2.4, 2.9, 'fur')
        px, pz = 14.6 * sx, -21.0
        kit.ellipsoid('fore_' + s, 'palm_' + s, [px, 14.4, pz - 5.2 * k], [5.0 * k, 3.6 * k, 6.6 * k], 5, mat='plate', density=0.7)
        for i in range(5):
            spike(kit, 'fore_' + s, 'knuckle_%d%s' % (i, s), (px + 4.0 * sx * k, 14.4 + 0.6 * i, pz - (1.4 + 2.0 * i) * k), (px + 8.0 * sx * k, 16.6 + 0.8 * i, pz - (0.8 + 2.0 * i) * k), 0.95, 'tip', 0.7)
        # the fixed finger curves in, and so does the one that moves
        f = bez([(px + 2.6 * sx * k, 14.4, pz - 9.0 * k), (px + 6.4 * sx * k, 14.8, pz - 16.0 * k), (px + 1.0 * sx * k, 14.2, pz - 24.0 * k)], 7)
        chain(kit, 'fore_' + s, 'finger_' + s, f, 2.5 * k, 0.35, 'plate', flat=0.9)
        g('pinch_' + s, [px - 2.6 * sx * k, 14.4, pz - 8.6 * k], 'fore_' + s)
        t = bez([(px - 2.6 * sx * k, 14.4, pz - 8.0 * k), (px - 7.6 * sx * k, 14.8, pz - 14.6 * k), (px - 0.8 * sx * k, 14.2, pz - 22.6 * k)], 7)
        chain(kit, 'pinch_' + s, 'thumb_' + s, t, 2.1 * k, 0.35, 'plate', flat=0.9)
        for i in range(5):
            wide, far = (1.05, 1.7) if sx > 0 else (0.55, 2.5)
            a, b = f[1 + i], t[1 + i]
            spike(kit, 'fore_' + s, 'saw_f%d%s' % (i, s), a + v3(-0.8 * sx * k, 0, 0), a + v3(-(0.9 * k + far) * sx, 0, -0.7), wide * (1.05 - 0.1 * i), 'bone')
            spike(kit, 'pinch_' + s, 'saw_t%d%s' % (i, s), b + v3(0.7 * sx * k, 0, 0), b + v3((0.8 * k + far) * sx, 0, -0.7), wide * (1.05 - 0.1 * i), 'bone')
        for i in range(4):
            z = -5.0 + i * 3.6
            dz = (i - 1.2) * 4.2
            hip, knee, tip = v3(5.6 * sx, 13.0, z), v3(16.0 * sx, 25.0 - 0.8 * abs(i - 1), z + dz * 0.6), v3(25.0 * sx, 0, z + dz * 1.5)
            g('legs%d_%s' % (i, s), list(hip), 'body')
            chain(kit, 'legs%d_%s' % (i, s), 'thigh%d%s' % (i, s), bez([hip, (hip + knee) / 2 + v3(1.0 * sx, -0.6, 0), knee], 4), 1.7, 1.3, 'fur', density=0.75)
            spike(kit, 'legs%d_%s' % (i, s), 'kneespur%d%s' % (i, s), knee, knee + v3(1.4 * sx, 5.6, 0), 0.9, 'tip')
            g('shins%d_%s' % (i, s), list(knee), 'legs%d_%s' % (i, s))
            m = knee + (tip - knee) * 0.5 + v3(2.6 * sx, 1.6, 0)
            chain(kit, 'shins%d_%s' % (i, s), 'stilt%d%s' % (i, s), bez([knee, m, tip], 6), 1.25, 0.16, 'plate', density=0.75)
            for j in range(3):
                q = knee + (m - knee) * (0.35 + 0.3 * j)
                spike(kit, 'shins%d_%s' % (i, s), 'hair%d%d%s' % (i, j, s), q, q + v3(2.4 * sx, 0.6, -1.0), 0.4, 'tip')
    parent, z = 'body', 9.0
    for i in range(6):  # the tail: hoops that slide into each other, and a fan of blades
        g('tail%d' % i, [0, 14.0, z], parent)
        w = 6.0 - i * 0.45
        c('tail%d' % i, 'hoop%d' % i, [-w, 10.8, z - 0.8], [w, 18.2 - 0.45 * i, z + 4.0], mat='plate' if i % 2 else 'fur', ink=[('z', 'max', 1.5)], form=([0, 13, z + 1], [w * 1.1, 5.0, 50]))
        c('tail%d' % i, 'hoopb%d' % i, [-w * 0.6, 17.6 - 0.45 * i, z - 0.6], [w * 0.6, 19.6 - 0.45 * i, z + 3.6], mat='plate')
        spike(kit, 'tail%d' % i, 'tailkeel%d' % i, (0, 18.8 - 0.45 * i, z + 0.6), (0, 23.0 - 0.6 * i, z + 4.8), 0.9, 'tip', 0.6)
        for s, sx in both():
            spike(kit, 'tail%d' % i, 'tailspur%d%s' % (i, s), ((w - 0.3) * sx, 12.6, z + 1.4), ((w + 3.4) * sx, 11.0, z + 5.0), 0.85, 'tip', 0.6)
        parent = 'tail%d' % i
        z += 3.8
    for i in range(7):
        a = math.radians((i - 3) * 24)
        d = v3(math.sin(a), 0.05, math.cos(a))
        p = v3(0, 13.4 + 0.06 * i, z - 1.0)
        far = 13.6 - abs(i - 3) * 0.7
        bar(kit, 'tail5', 'fan%d' % i, p, p + d * far * 0.74, 2.0, 0.42, mat='plate')
        spike(kit, 'tail5', 'fantip%d' % i, p + d * far * 0.72, p + d * far * 1.12, 1.5, 'tip', 0.3)
    return kit


# ------------------------------------------------------------------------------------------------- the panda

def panda():
    """Nothing to stroke. It walks on its fists, its head hangs between shoulders like doors, iron is riveted round its arms, and it
    smiles with all its teeth."""
    pal = dict(COMMON, fur=ramp('2E2C34', '86828C', 'BAB6BC', 'DAD6DA', 'FFFFFF'), belly=ramp('2E2A30', '86808A', 'B4AEB2', 'D2CCD0', 'F6F2F4'),
               mark=ramp('050508', '0E0E14', '1A1A22', '2C2A36', '4E4A5E'), plate=ramp('050508', '0E0E14', '1A1A22', '2C2A36', '565264'))

    def markings(c, P, side, U, V):
        n = c['name']
        if n.startswith('trunk'):  # the black yoke, and rings on the belly
            yoke = P[..., 1] > 22.0 + 0.9 * np.sin(P[..., 0] * 1.1) + 0.5 * np.sin(P[..., 0] * 2.9)
            r = np.hypot(P[..., 0], P[..., 1] - 13.6)
            belly = (side == 'north') & ((np.abs(r - 4.6) < 0.55) | (np.abs(r - 2.2) < 0.45))
            return yoke | belly
        if n.startswith('skull') and side in ('north', 'east', 'west', 'down'):  # black round the eyes that has run down its face
            x = np.abs(P[..., 0])
            return (np.hypot((x - 3.6) * 0.75, P[..., 1] - 27.2) < 2.7) | ((np.abs(x - 3.6 - 0.3 * np.sin(P[..., 1] * 2)) < 0.8) & (P[..., 1] < 27))
        return None

    def special(c, side, rgb, U, V, P, kit):
        mouth_line(c, side, rgb, V, kit)
        rod_line(c, side, rgb, U, kit)
        if c['name'].startswith('cuff'):
            rgb[(np.hypot(((U * 5) % 1) - 0.5, (V - 0.5) * 1.6) < 0.24)] = kit.palette['steel'][4]
    kit = WheelKit('wheel_panda', 4, pal, markings, special, EYES, 'wheel', 28)
    g, c = kit.group, kit.cube
    g('root', [0, 0, 0])
    g('body', [0, 11, 3], 'root')
    kit.ellipsoid('body', 'trunk', [0, 17.0, 2.0], [10.4, 11.0, 8.8], 9, density=0.6)
    for s, sx in both():
        kit.ellipsoid('body', 'trap_' + s, [8.0 * sx, 26.4, 1.4], [6.2, 4.6, 6.0], 4, mat='plate', density=0.65)
        for i in range(4):
            spike(kit, 'body', 'bristle_%d%s' % (i, s), ((4.0 + 2.6 * i) * sx, 29.4 - 0.5 * i, 2.0), ((5.4 + 3.4 * i) * sx, 35.6 - 1.4 * i, 6.4), 1.3, 'plate', 0.7, 3)
    for i in range(6):
        spike(kit, 'body', 'spine_%d' % i, (0, 29.0 - 2.4 * i, 6.2 + 1.1 * i - 0.13 * i * i), (0, 33.4 - 3.0 * i, 12.6 + 1.3 * i - 0.2 * i * i), 1.3, 'steel', 0.8, 3)
    rods(kit, 'body', [(5.0, 28.4, 5.6, 30, -26, 8.4), (-5.4, 28.0, 6.0, 34, 28, 8.0), (3.0, 22.0, 9.6, 56, -14, 7.4), (-3.2, 21.0, 9.8, 60, 16, 7.0)])
    g('neck', [0, 25, -4], 'body')
    g('head', [0, 25.4, -5.4], 'neck')
    kit.ellipsoid('head', 'skull', [0, 27.0, -8.0], [6.8, 5.6, 6.0], 6, density=0.8)
    c('head', 'muzzle', [-4.2, 22.8, -16.4], [4.2, 26.6, -11.0], density=0.9)
    c('head', 'muzzle_b', [-3.2, 24.6, -16.8], [3.2, 27.4, -11.4], density=0.9)
    c('head', 'nosetip', [-1.9, 26.0, -17.4], [1.9, 28.0, -15.8], mat='nose')
    c('head', 'gum', [-4.0, 22.2, -16.2], [4.0, 23.2, -10.0], mat='mouth')
    g('jaw', [0, 22.8, -9.0], 'head', rotation=(-13, 0, 0))
    c('jaw', 'jaw', [-4.2, 19.6, -15.8], [4.2, 22.0, -8.0], density=0.9)
    teeth(kit, 'head', 'grin_u', (-3.6, 22.6, -16.4), (3.6, 22.6, -16.4), 8, 1.7, (0, -1, -0.05), 0.46, big=(1, 6), seed=3)
    teeth(kit, 'jaw', 'grin_l', (-3.6, 21.8, -15.8), (3.6, 21.8, -15.8), 7, 1.6, (0, 1, -0.05), 0.46, big=(0, 6), seed=4)
    for s, sx in both():
        teeth(kit, 'head', 'side_u' + s, (4.1 * sx, 22.6, -15.6), (4.2 * sx, 22.6, -10.6), 5, 1.5, (0.1 * sx, -1, 0), 0.42, seed=5)
        teeth(kit, 'jaw', 'side_l' + s, (4.0 * sx, 21.8, -15.0), (4.1 * sx, 21.8, -9.6), 5, 1.3, (0.1 * sx, 1, 0), 0.42, seed=6)
        c('head', 'socket_' + s, [3.7 * sx - 2.5, 24.6, -14.9], [3.7 * sx + 2.5, 29.6, -11.6], mat='mark', rotation=(0, 0, -10 * sx), origin=[3.7 * sx, 27.3, -13])
        eye(kit, 'head', 'eyef_' + s, (3.75 * sx, 27.2, -15.1), (1.5, 1.35), 'north', 14 * sx)
        bar(kit, 'head', 'brow_' + s, (0.9 * sx, 28.6, -15.0), (6.4 * sx, 30.4, -12.6), 0.9, 0.9, mat='mark')
        g('ear_' + s, [5.4 * sx, 31.0, -6.8], 'head')
        kit.ellipsoid('ear_' + s, 'ear_' + s, [5.9 * sx, 32.4, -6.8], [2.7, 2.7, 1.2], 3, mat='plate')
        for i in range(8):
            a, b = math.radians(i * 45), math.radians((i + 1) * 45)
            bar(kit, 'ear_' + s, 'earring_%d%s' % (i, s), (8.2 * sx, 31.2 + math.sin(a) * 1.5, -6.8 + math.cos(a) * 1.5), (8.2 * sx, 31.2 + math.sin(b) * 1.5, -6.8 + math.cos(b) * 1.5), 0.28, 0.28, mat='bronze', over=0.15)
        # arms: longer than its legs, in riveted iron
        g('claw_' + s, [11.0 * sx, 25.6, 0.4], 'body')
        kit.ellipsoid('claw_' + s, 'deltoid_' + s, [12.0 * sx, 24.6, 0.2], [4.8, 5.2, 4.9], 4, mat='plate', density=0.65)
        chain(kit, 'claw_' + s, 'uparm_' + s, bez([(12.0 * sx, 24.0, 0.2), (15.0 * sx, 18.6, 1.0), (14.6 * sx, 13.6, 0.4)], 4), 4.1, 3.4, 'plate', density=0.7)
        g('fore_' + s, [14.6 * sx, 13.6, 0.4], 'claw_' + s)
        chain(kit, 'fore_' + s, 'forearm_' + s, bez([(14.6 * sx, 14.4, 0.4), (15.6 * sx, 9.0, -1.4), (14.6 * sx, 4.0, -3.4)], 4), 3.7, 4.7, 'plate', density=0.7)
        for i, (y, z, r) in enumerate(((11.4, -0.2, 4.7), (7.4, -1.8, 5.1))):
            c('fore_' + s, 'cuff_%d%s' % (i, s), [15.0 * sx - r, y - 1.2, z - r], [15.0 * sx + r, y + 1.2, z + r], mat='steel', rotation=(-18, 0, 0), origin=[15.0 * sx, y, z], ink=[('y', 'min', 1.5), ('y', 'max', 1.5)])
            for j in range(3):
                spike(kit, 'fore_' + s, 'stud_%d%d%s' % (i, j, s), ((15.0 + r - 0.4) * sx, y, z - 2.6 + 2.6 * j), ((15.0 + r + 2.6) * sx, y + 0.8, z - 2.6 + 2.6 * j), 0.8, 'steel')
        c('fore_' + s, 'fist_' + s, [14.6 * sx - 4.4, 0.2, -8.4], [14.6 * sx + 4.4, 5.2, 0.2], mat='plate', density=0.8, ink=[('y', 'min', 1.5)])
        for i in range(4):
            x = (11.4 + i * 2.15) * sx
            chain(kit, 'fore_' + s, 'nail_%d%s' % (i, s), bez([(x, 3.0, -7.8), (x, 4.4, -12.4), (x, 0.1, -14.6)], 4), 0.95, 0.16, 'bone')
        g('leg_b' + s, [6.0 * sx, 10.4, 3.6], 'root')
        chain(kit, 'leg_b' + s, 'leg_b' + s, bez([(6.0 * sx, 11.4, 3.6), (8.0 * sx, 8.4, 0.6), (7.4 * sx, 5.0, 1.8)], 3), 4.9, 3.9, 'plate', density=0.7)
        g('shin_b' + s, [7.4 * sx, 5.6, 1.6], 'leg_b' + s)
        g('foot_b' + s, [7.4 * sx, 3.0, 2.4], 'shin_b' + s)
        c('shin_b' + s, 'shin_b' + s, [7.4 * sx - 3.4, 1.8, -1.6], [7.4 * sx + 3.4, 6.2, 5.6], mat='plate')
        c('foot_b' + s, 'foot_b' + s, [7.4 * sx - 3.5, 0, -5.6], [7.4 * sx + 3.5, 3.4, 5.4], mat='plate', ink=[('y', 'min', 1.5)])
        for i in range(4):
            x = (5.0 + i * 1.6) * sx
            chain(kit, 'foot_b' + s, 'toe_%d%s' % (i, s), bez([(x, 1.8, -5.2), (x, 2.2, -7.6), (x, 0.1, -8.8)], 3), 0.65, 0.14, 'bone')
    g('tail0', [0, 9.6, 10.0], 'body')
    kit.ellipsoid('tail0', 'tail0', [0, 9.8, 10.8], [2.3, 2.3, 2.1], 3)
    return kit


ALL = dict(chameleon=chameleon, dog=dog, bird=bird, rhino=rhino, ox=ox, centipede=centipede, lobster=lobster, panda=panda)

if __name__ == '__main__':
    for kind in sys.argv[1:] or ALL:
        kit = ALL[kind]()
        res, w = kit.write()
        print('%s: %d cubes, %dx%d texture' % (kind, len(kit.cubes), w, w))
