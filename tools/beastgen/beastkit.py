"""beastkit.py - the shared ink painter for NOIRM creatures (skill noirm-entity-textures).

A creature script describes its shapes and markings; this module builds the .bbmodel, packs per-face UVs, paints every
face in the NOIRM ink look and writes the colour and glow sheets. First used by gen_shukaku_giant.py.

    import beastkit as bk
    kit = bk.Kit('shukaku_giant', k=3, palette=PALETTE, markings=markings, special=special, eyes=EYES)
    g = kit.group('body', [0, 30, 0], parent='root')
    kit.cube('body', 'pelvis', [-17, 22, 8], [17, 46, 32], fringe=True)
    kit.write(animations=add_clips)

Rules it follows (ART_STYLE.md, owner 2026-11-30): ink only on features (chosen edges, fur tufts, small parts), never on
every cube edge; tapered brush lines with breaks; soft grain; cel bands from a rounded "form normal"; markings as 3D
functions of the rest-pose point, so they line up across faces and cubes. Seeded: reruns give identical bytes.
"""
import math
import os
import sys
import zlib

import numpy as np
from PIL import Image

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), '..', '..'))
sys.path.insert(0, os.path.join(ROOT, 'tools', 'models'))
import bbmodel as bb  # noqa: E402

MODEL_DIR = os.path.join(ROOT, 'src/main/resources/assets/noirm/models/bb')
TEX_ROOT = os.path.join(ROOT, 'src/main/resources/assets/noirm/textures/entity')
LIGHT = np.array([-0.45, 0.75, -0.5]); LIGHT /= np.linalg.norm(LIGHT)  # above, front, the model's left (-x)
SKIN = ('fur', 'belly', 'plate')  # materials that get grain, markings and fur tufts


def hx(s):
    s = s.lstrip('#')
    return np.array([int(s[i:i + 2], 16) for i in (0, 2, 4)], dtype=np.float32)


def dilate(mask, r=1):
    out = mask.copy()
    for dy in range(-r, r + 1):
        for dx in range(-r, r + 1):
            if dx or dy:
                out |= np.roll(np.roll(mask, dy, 0), dx, 1)
    return out


def spiral(a, b, ca, cb, turns=2.2, size=4.5, width=0.55):
    """A spiral 'comma' on a face plane: (a, b) coordinates around a centre, `turns` turns out to `size`."""
    da, db = a - ca, b - cb
    r = np.hypot(da, db)
    th = np.arctan2(db, da)
    pitch = size / turns
    k = (r - pitch * (th + np.pi) / (2 * np.pi)) % pitch
    return (r < size) & ((k < width) | (k > pitch - width * 0.3)) | (r < width * 1.2)


def brush(t, w):
    """A brush line's width along its length t (0..1): thin at the ends, full in the middle."""
    return w * (0.45 + 0.55 * np.sin(np.pi * np.clip(t, 0, 1)))


class Kit:
    def __init__(self, id, k, palette, markings, special=None, eyes=None, group_dir='beast', seed=1, out_dir=None):
        """palette: {material: [ink, shadow, base, light, highlight]} plus 'mark', 'mouth', 'bone', 'nose'.
        markings(c, P) -> bool mask; special(c, side, rgb, U, V, P, kit) paints faces by name (mouth, nose...).
        eyes: dict(sclera, iris, iris_light, pupil, glow) colours for faces of material 'eye'."""
        self.id, self.k, self.palette, self.markings, self.special, self.eyes = id, k, palette, markings, special, eyes
        self.seed = seed
        self.cubes, self.groups = [], {}
        self.doc = None
        self.model_path = os.path.join(MODEL_DIR, id + '.bbmodel')
        self.tex_dir = os.path.join(TEX_ROOT, group_dir)
        self.tex = os.path.join(self.tex_dir, id + '.png')
        self.glow = os.path.join(self.tex_dir, id + '_glow.png')
        self.rel = '../../textures/entity/%s/%s.png' % (group_dir, id)
        if out_dir:  # a blockout or a test: write next to each other there, not into the mod's assets
            self.model_path = os.path.join(out_dir, id + '.bbmodel')
            self.tex_dir = out_dir
            self.tex = os.path.join(out_dir, id + '.png')
            self.glow = os.path.join(out_dir, id + '_glow.png')
            self.rel = id + '.png'
        self._group_specs = []

    # ---------------------------------------------------------------- building

    def group(self, name, origin, parent=None, rotation=(0, 0, 0)):
        self._group_specs.append((name, list(origin), parent, tuple(rotation)))
        return name

    def cube(self, group, name, frm, to, mat='fur', rotation=(0, 0, 0), origin=None, sides=None, ink=(), fringe=False,
             outline=False, form=None, leaf=False, density=1.0):
        """ink: feature lines on chosen edges in cube space, (axis, 'min'|'max', texels). fringe: fur tufts along the
        bottom of the side faces. outline: a thin line round every face (small feature parts only). form: (centre, radii)
        of the rounded mass this cube is a slice of, so it shades as part of one smooth body. leaf: a flat card (zero
        thickness) painted as a pointed leaf/scale with cut-out edges (its tip at the +z end). density: texture detail
        for this cube (1 = full; big plain masses can take 0.6-0.8 so the sheet stays within budget)."""
        self.cubes.append(dict(group=group, name=name, frm=list(frm), to=list(to), mat=mat, rotation=tuple(rotation),
                               origin=origin, sides=sides, ink=list(ink), fringe=fringe, outline=outline, form=form, leaf=leaf,
                               density=density))

    def shift(self, groups, offset):
        """Moves everything in these groups (cubes, their pivots and the groups' own pivots) by `offset` pixels."""
        groups = set(groups)
        for c in self.cubes:
            if c['group'] in groups:
                c['frm'] = [a + b for a, b in zip(c['frm'], offset)]
                c['to'] = [a + b for a, b in zip(c['to'], offset)]
                if c['origin'] is not None:
                    c['origin'] = [a + b for a, b in zip(c['origin'], offset)]
                if c.get('form'):
                    centre, radii = c['form']
                    c['form'] = ([a + b for a, b in zip(centre, offset)], radii)
                c['shift'] = list(offset)
        self._group_specs = [(n, [a + b for a, b in zip(o, offset)] if n in groups else o, par, rot)
                             for n, o, par, rot in self._group_specs]

    # ---------------------------------------------------------------- rounded shapes from slices

    def ellipsoid(self, group, name, centre, radii, slices, mat='fur', rotation=(0, 0, 0), ink_bottom=0, fringe=False,
                  axis='y', keep_hidden=False, density=0.75):
        """A round mass built from `slices` layers along `axis` ('y' or 'z'), each layer a plus of two cubes (one wide,
        one deep), so the outline reads round from every side. Faces hidden inside the stack are left out. All slices
        shade from the ellipsoid's own normal and rotate together about its centre."""
        cx, cy, cz = centre
        rx, ry, rz = radii
        ai = 'xyz'.index(axis)
        r_axis = radii[ai]
        step = 2 * r_axis / slices
        for i in range(slices):
            a0 = -r_axis + i * step
            a1 = a0 + step
            mid = (a0 + a1) / 2
            k = math.sqrt(max(0.05, 1 - (mid / r_axis) ** 2))
            # the two other axes of this layer
            others = [j for j in range(3) if j != ai]
            half = [radii[j] * k for j in others]
            sides = None
            if not keep_hidden:
                lo_side, hi_side = {'y': ('down', 'up'), 'z': ('north', 'south'), 'x': ('west', 'east')}[axis]
                drop = set()
                if i > 0 and mid > 0:
                    drop.add(lo_side)       # upper half: its bottom face is inside the layer below
                if i < slices - 1 and mid < 0:
                    drop.add(hi_side)       # lower half: its top face is inside the layer above
                sides = set(bb.SIDES) - drop
            for n, (f0, f1) in enumerate(((0.94, 0.66), (0.66, 0.94))):
                lo, hi = [0, 0, 0], [0, 0, 0]
                lo[ai], hi[ai] = centre[ai] + a0, centre[ai] + a1
                if n == 1:  # keep the two cubes' caps from sharing a plane (no flicker)
                    lo[ai] += step * 0.02
                    hi[ai] -= step * 0.02
                for j, h, f in ((others[0], half[0], f0), (others[1], half[1], f1)):
                    lo[j], hi[j] = centre[j] - h * f, centre[j] + h * f
                ink = [(axis, 'min', ink_bottom)] if ink_bottom and i == 0 else ()
                self.cube(group, '%s_%d%s' % (name, i, 'ab'[n]), lo, hi, mat=mat, rotation=rotation, origin=list(centre),
                          sides=sides, form=(list(centre), list(radii)), ink=ink, fringe=fringe and i == 0, density=density)
            if tuple(rotation) == (0, 0, 0):
                # a third cube turned 45 degrees round the axis rounds the octagon toward a circle
                d = 0.80 * (half[0] + half[1]) / 2
                lo, hi = [0, 0, 0], [0, 0, 0]
                lo[ai], hi[ai] = centre[ai] + a0 + step * 0.04, centre[ai] + a1 - step * 0.04
                for j in others:
                    lo[j], hi[j] = centre[j] - d, centre[j] + d
                rot = [0, 0, 0]
                rot[ai] = 45
                self.cube(group, '%s_%dc' % (name, i), lo, hi, mat=mat, rotation=tuple(rot), origin=list(centre),
                          sides=sides, form=(list(centre), list(radii)), density=density * 0.8)

    def limb(self, group, name, top, length, r0, r1, slices, mat='fur', rotation=(0, 0, 0), origin=None, depth=1.0):
        """A tapered limb hanging down from `top` (x, y, z): radius r0 at the top to r1 at the bottom, rounded ends."""
        tx, ty, tz = top
        step = length / slices
        for i in range(slices):
            t = (i + 0.5) / slices
            r = r0 + (r1 - r0) * t
            end = 1.0
            if i == 0 or i == slices - 1:
                end = 0.86  # round off the ends
            y1 = ty - i * step
            y0 = y1 - step
            for n, (f0, f1) in enumerate(((0.94, 0.66), (0.66, 0.94))):
                pad = step * 0.02 if n else 0
                lo = [tx - r * f0 * end, y0 + pad, tz - r * f1 * depth * end]
                hi = [tx + r * f0 * end, y1 - pad, tz + r * f1 * depth * end]
                self.cube(group, '%s_%d%s' % (name, i, 'ab'[n]), lo, hi, mat=mat, rotation=rotation, origin=origin,
                          form=([tx, (y0 + y1) / 2, tz], [r, 1000.0, r * depth]), density=0.85)

    # ---------------------------------------------------------------- UV packing

    @staticmethod
    def face_size(c, side):
        dx, dy, dz = (abs(c['to'][i] - c['frm'][i]) * c.get('density', 1.0) for i in range(3))
        w, h = {'north': (dx, dy), 'south': (dx, dy), 'east': (dz, dy), 'west': (dz, dy), 'up': (dx, dz), 'down': (dx, dz)}[side]
        return max(1, math.ceil(w - 1e-4)), max(1, math.ceil(h - 1e-4))

    def pack(self, res):
        items = []
        for ci, c in enumerate(self.cubes):
            for side in bb.SIDES:
                if c['sides'] and side not in c['sides']:
                    continue
                w, h = self.face_size(c, side)
                items.append((h, w, ci, side))
        items.sort(key=lambda t: (-t[0], -t[1]))
        x = y = shelf = 1
        out = {}
        for h, w, ci, side in items:
            if x + w + 1 > res:
                x, y = 1, y + shelf + 1
                shelf = 0
            if y + h + 1 > res:
                return None
            out[(ci, side)] = (x, y, w, h)
            x += w + 1
            shelf = max(shelf, h)
        return out

    # ---------------------------------------------------------------- painting

    def rng_for(self, *parts):
        return np.random.default_rng(zlib.crc32(':'.join(map(str, (self.id, self.seed) + parts)).encode()))

    @staticmethod
    def face_world(c, side, tw, th):
        x0, y0, z0 = c['frm']; x1, y1, z1 = c['to']
        tl, tr, br, bl = (np.array(p, dtype=np.float32) for p in bb.corners(side, x0, y0, z0, x1, y1, z1))
        U, V = np.meshgrid((np.arange(tw) + 0.5) / tw, (np.arange(th) + 0.5) / th)
        P = tl[None, None, :] + U[..., None] * (tr - tl)[None, None, :] + V[..., None] * (bl - tl)[None, None, :]
        return P, U, V

    @staticmethod
    def form_normal(c, side, P):
        n = np.array(bb.NORMALS[side], dtype=np.float32)
        if c.get('form'):
            centre, radii = (np.array(v, dtype=np.float32) for v in c['form'])
            g = (P - centre) / (radii * radii)  # the ellipsoid's gradient: one smooth body across all its slices
            g /= np.maximum(np.linalg.norm(g, axis=-1, keepdims=True), 1e-6)
            N = g * 0.85 + n[None, None, :] * 0.15
            return N / np.linalg.norm(N, axis=-1, keepdims=True)
        centre = (np.array(c['frm']) + np.array(c['to'])) / 2
        half = np.maximum(np.abs(np.array(c['to']) - np.array(c['frm'])) / 2, 0.5)
        N = n[None, None, :] * 0.85 + (P - centre) / half * 0.55
        return N / np.linalg.norm(N, axis=-1, keepdims=True)

    @staticmethod
    def cel(pal, lam, rng, highlight=True):
        l = lam + (rng.random(lam.shape) - 0.5) * 0.08
        out = np.empty(lam.shape + (3,), dtype=np.float32)
        out[:] = pal[2]
        out[l < 0.12] = pal[1]
        out[l > 0.58] = pal[3]
        if highlight:
            out[(l > 0.86) & (rng.random(lam.shape) > 0.55)] = pal[4]
        return out

    @staticmethod
    def streaks(rng, th, tw, length=3):
        a = rng.random((th + length, tw))
        k = np.ones(length) / length
        return np.apply_along_axis(lambda col: np.convolve(col, k, mode='valid'), 0, a)[:th]

    def feature_ink(self, c, side, P, U, V, tw, th, rng):
        mask = np.zeros((th, tw), dtype=bool)
        normal_axis = [i for i, v in enumerate(bb.NORMALS[side]) if v][0]
        for axis, end, width in c['ink']:
            ai = 'xyz'.index(axis)
            if ai == normal_axis:
                continue
            bound = (min if end == 'min' else max)(c['frm'][ai], c['to'][ai])
            dist = np.abs(P[..., ai] - bound) * self.k
            along = U if abs(dist[-1, 0] - dist[0, 0]) > abs(dist[0, -1] - dist[0, 0]) else V
            mask |= dist < brush(along, width)
        if c['outline']:
            yy, xx = np.mgrid[0:th, 0:tw]
            mask |= (xx < 1.5) | (xx >= tw - 1.5) | (yy < 1.5) | (yy >= th - 1.5)
        if mask.any() and c['mat'] in SKIN:
            for _ in range(2):
                gx, gy = rng.integers(0, max(1, tw - 3)), rng.integers(0, max(1, th - 3))
                mask[gy:gy + 3, gx:gx + 5] = False
        return mask

    def fur_fringe(self, rgb, pal, U, V, tw, th, rng):
        """Fur tufts along the bottom of a side face: pointed clumps, shadow under them, a tapered ink zig-zag."""
        n = max(2, int(round(tw / (3.2 * self.k))))
        depth = min(0.3, 3.0 * self.k / th)
        tri = 1 - np.abs(((U * n + 0.5 * rng.random()) % 1.0) - 0.5) * 2
        edge = 1 - depth * (1 - tri) - 0.02
        below = V > edge
        rgb[below] = rgb[below] * 0.55 + pal[1] * 0.45
        return np.abs(V - edge) < (0.8 + 0.9 * tri) / th

    def paint_eye(self, rgb, alpha, glow, tw, th, side_name):
        """Black sclera (almond, sharp corners), yellow iris, black four-point star pupil with four dots, one highlight."""
        e = self.eyes
        U, V = np.meshgrid((np.arange(tw) + 0.5) / tw, (np.arange(th) + 0.5) / th)
        x = U * 2 - 1
        outer = x if side_name == 'r' else -x
        v = V - 0.5 + 0.12 * outer
        almond = np.abs(v) < 0.5 * (1 - np.abs(x) ** 1.8) ** 0.8
        rgb[almond] = e['sclera']
        alpha[almond] = 255
        ix, iy = x / (th / tw), v * 2
        r = np.hypot(ix, iy)
        iris = almond & (r < 0.62)
        rgb[iris] = e['iris']
        rgb[iris & (iy < -0.15)] = e['iris_light']
        star = (np.abs(ix) ** 0.5 + np.abs(iy) ** 0.5) < 0.5 ** 0.5
        rgb[iris & star] = e['pupil']
        for a in (45, 135, 225, 315):
            dx, dy = 0.42 * math.cos(math.radians(a)), 0.42 * math.sin(math.radians(a))
            rgb[iris & (np.hypot(ix - dx, iy - dy) < 0.09)] = e['pupil']
        rgb[iris & (np.hypot(ix + 0.3, iy + 0.32) < 0.08)] = hx('FFFFFF')
        gm = iris & ~star
        glow[gm, :3] = e['glow']
        glow[gm, 3] = 255
        halo = dilate(iris, 1) & almond & ~gm & ~star
        glow[halo, :3] = e['glow']
        glow[halo, 3] = np.maximum(glow[halo, 3], 110)

    def paint_face(self, c, side, tw, th):
        rng = self.rng_for(c['name'], side)
        rgb = np.zeros((th, tw, 3), dtype=np.float32)
        alpha = np.full((th, tw), 255, dtype=np.uint8)
        glow = np.zeros((th, tw, 4), dtype=np.float32)
        if c['mat'] == 'eye':
            alpha[:] = 0
            self.paint_eye(rgb, alpha, glow, tw, th, c['name'][-1])
            return rgb, alpha, glow
        leaf = None
        if c.get('leaf'):
            # a pointed scale: round at the front (-z), a point at the back (+z); cut out everywhere else
            U0, V0 = np.meshgrid((np.arange(tw) + 0.5) / tw, (np.arange(th) + 0.5) / th)
            sb = 1 - V0 if side == 'down' else V0          # 0 at the front edge, 1 at the tip
            width = 0.5 * np.clip(np.sin(np.pi * np.clip(sb * 0.82 + 0.18, 0, 1)), 0, 1) ** 0.75
            leaf = np.abs(U0 - 0.5) < width
            alpha[~leaf] = 0
        P, U, V = self.face_world(c, side, tw, th)
        lam = np.clip(self.form_normal(c, side, P) @ LIGHT, -1, 1)
        pal = self.palette[c['mat']]
        rgb[:] = self.cel(pal, lam, rng, highlight=c['mat'] != 'mouth')
        if c['mat'] in SKIN and not c.get('leaf'):
            s = self.streaks(rng, th, tw)
            rgb *= (1 + (s - 0.5)[..., None] * 0.22)
        if c['mat'] in SKIN:
            speck = rng.random((th, tw))
            rgb[speck < 0.035] = rgb[speck < 0.035] * 0.82
            rgb[speck > 0.975] = rgb[speck > 0.975] * 0.75 + pal[4] * 0.25
            Pm = P - np.array(c['shift'], dtype=np.float32) if c.get('shift') else P   # markings see the design-time point
            m = self.markings(c, Pm, side, U, V)
            if m is not None and m.any():
                mk = self.cel(self.palette['mark'], lam, rng, highlight=False)
                rgb[m] = mk[m]
                edge = dilate(m, 1) & ~m
                rgb[edge] = rgb[edge] * 0.45 + self.palette['mark'][0] * 0.55
        if self.special:
            self.special(c, side, rgb, U, V, P, self)
        rgb *= (1 + (rng.random((th, tw, 1)) - 0.5) * 0.06)
        ink = self.palette['mark'][0] * 0.4 + pal[0] * 0.6
        line = self.feature_ink(c, side, P, U, V, tw, th, rng)
        if leaf is not None:
            line |= dilate(~leaf, 1) & leaf & (rng.random((th, tw)) > 0.15)  # the scale's rim, brushy
            line |= (np.abs(U - 0.5) < 0.6 / tw) & leaf & (rng.random((th, tw)) > 0.25)  # a broken midrib
        if c['fringe'] and side in ('north', 'south', 'east', 'west'):
            line |= self.fur_fringe(rgb, pal, U, V, tw, th, rng)
        rgb[line] = rgb[line] * 0.12 + ink * 0.88
        return np.clip(rgb, 0, 255), alpha, glow

    # ---------------------------------------------------------------- writing

    def write(self, animations=None, sizes=(128, 160, 192, 224, 256, 320, 384, 448, 512, 640)):
        res = next(r for r in sizes if self.pack(r) is not None)
        layout = self.pack(res)
        W = res * self.k
        sheet = np.zeros((W, W, 4), dtype=np.float32)
        glow = np.zeros((W, W, 4), dtype=np.float32)
        for (ci, side), (u, v, w, h) in layout.items():
            rgb, a, gl = self.paint_face(self.cubes[ci], side, w * self.k, h * self.k)
            sl = (slice(v * self.k, (v + h) * self.k), slice(u * self.k, (u + w) * self.k))
            sheet[sl[0], sl[1], :3] = rgb
            sheet[sl[0], sl[1], 3] = a
            glow[sl[0], sl[1]] = gl
        os.makedirs(self.tex_dir, exist_ok=True)
        Image.fromarray(sheet.round().astype(np.uint8), 'RGBA').save(self.tex, optimize=True)
        Image.fromarray(glow.round().astype(np.uint8), 'RGBA').save(self.glow, optimize=True)
        doc = bb.new_model(self.id, res, res)
        for name, origin, parent, rot in self._group_specs:
            self.groups[name] = bb.add_group(doc, name, origin=origin, rotation=rot, parent=self.groups[parent] if parent else None)
        bb.add_texture(doc, self.tex, relative_path=self.rel, name=self.id + '.png')
        for ci, c in enumerate(self.cubes):
            faces = {}
            for side in bb.SIDES:
                if (ci, side) in layout:
                    u, v, w, h = layout[(ci, side)]
                    faces[side] = [u, v, u + w, v + h]
            extra = None
            if c.get('form') and not c.get('leaf'):
                centre, radii = c['form']
                extra = {'noirm_form': {'centre': [round(v, 4) for v in centre], 'radii': [round(v, 4) for v in radii]}}
            bb.add_cube(doc, self.groups[c['group']], c['name'], c['frm'], c['to'], origin=c['origin'], rotation=c['rotation'],
                        faces=faces, extra=extra)
        self.doc = doc
        if animations:
            animations(self, doc, self.groups)
        bb.save(doc, self.model_path)
        return res, W

    def add_animation(self, name, length, tracks, loop='once'):
        """tracks: {bone: [(time, channel, (x, y, z), interpolation)]}; rotation keyframes in Blockbench's sense
        (x and y inverted, as BakedBbModel.animate reads them)."""
        animators = {}
        for bone, keys in tracks.items():
            g = self.groups[bone]
            kfs = [{'channel': ch, 'data_points': [{'x': xyz[0], 'y': xyz[1], 'z': xyz[2]}],
                    'uuid': bb.stable_uid(self.id, 'anim', name, bone, n), 'time': t, 'color': -1, 'interpolation': interp}
                   for n, (t, ch, xyz, interp) in enumerate(keys)]
            animators[g['uuid']] = {'name': bone, 'type': 'bone', 'keyframes': kfs}
        self.doc['animations'].append({'uuid': bb.stable_uid(self.id, 'anim', name), 'name': name, 'loop': loop, 'override': False,
                                       'length': length, 'snapping': 20, 'selected': False, 'anim_time_update': '',
                                       'blend_weight': '', 'start_delay': '', 'loop_delay': '', 'animators': animators})
