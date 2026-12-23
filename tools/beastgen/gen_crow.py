#!/usr/bin/env python3
"""The crow: models/bb/crow.bbmodel, textures/entity/crow/crow.png and crow_eye.png (what glows).

One crow serves them all: the ones a body bursts into (Yatagarasu), the genjutsu ones and the crow that carries an eye.
Bones: body, neck, head, jaw, tail, wing_l/wing_r (shoulder), tip_l/tip_r (wrist), leg_l/leg_r. Front toward -z, feet at y 0.
Run from the repository root: python3 tools/beastgen/gen_crow.py
"""
import random
import sys

sys.path.insert(0, 'tools/models')
import bbmodel as bb
from PIL import Image

W = H = 128
TEX = 'src/main/resources/assets/noirm/textures/entity/crow/crow.png'
EYE = 'src/main/resources/assets/noirm/textures/entity/crow/crow_eye.png'
OUT = 'src/main/resources/assets/noirm/models/bb/crow.bbmodel'
rng = random.Random(8)
img = Image.new('RGBA', (W, H), (0, 0, 0, 0))
eye = Image.new('RGBA', (W, H), (0, 0, 0, 0))
px, ex = img.load(), eye.load()

INK = (9, 9, 14)
COAT = [(17, 17, 24), (23, 23, 33), (30, 31, 45), (41, 43, 64)]
SHEEN = [(38, 34, 66), (34, 48, 78), (52, 46, 88)]
HORN = [(26, 26, 30), (44, 44, 50), (70, 70, 78)]
place = [0, 0, 0]  # x, y, row height


def spot(w, h):
    """A free rectangle of the sheet."""
    x, y, row = place
    if x + w > W:
        x, y, row = 0, y + row + 1, 0
    if y + h > H:
        raise SystemExit('the sheet is full')
    place[:] = [x + w + 1, y, max(row, h)]
    return x, y


def coat(x0, y0, w, h, light=0, scale=3):
    """Overlapping feathers: each a dark edge, a mid body and a sheen on its shoulder."""
    for y in range(h):
        for x in range(w):
            row = y // scale
            fx, fy = (x + (row % 2) * 2) % 4, y % scale
            c = COAT[min(3, max(0, 1 + light + (1 if fy == 0 and fx in (1, 2) else 0) - (1 if fy == scale - 1 else 0)))]
            if fx == 1 and fy == 0 and rng.random() < 0.45:
                c = rng.choice(SHEEN)
            if fx == 3 and fy == scale - 1:
                c = INK
            j = rng.randint(-2, 2)
            px[x0 + x, y0 + y] = (max(0, c[0] + j), max(0, c[1] + j), max(0, c[2] + j), 255)


def horn(x0, y0, w, h, light=0):
    for y in range(h):
        for x in range(w):
            c = HORN[min(2, max(0, (1 if y == 0 else 0) + light))]
            px[x0 + x, y0 + y] = c + (255,)


def quills(x0, y0, w, h, tips):
    """A flat fan of long feathers along +v; {tips(i)}: how long feather i is. Each two pixels wide with a pale shaft."""
    for x in range(w):
        i = x // 2
        n = max(1, min(h, tips(i)))
        for y in range(n):
            c = COAT[2] if x % 2 == 0 else COAT[1]
            if y < h * 0.35:
                c = COAT[3] if (x + y) % 3 == 0 else COAT[2]
            if x % 2 == 0 and y > 2 and y % 5 == 1:
                c = SHEEN[i % 3]
            if y >= n - 1 or (x % 2 == 1 and y > h * 0.4):
                c = INK
            px[x0 + x, y0 + y] = c + (255,)


doc = bb.new_model('crow', W, H)
model = []


def cube(parent, name, frm, to, paint, light=0, **kw):
    """A cube with its own patch of the sheet on every side."""
    w, h, d = (max(1, round(abs(to[k] - frm[k]) * 1.0)) for k in range(3))
    faces = {}
    for side, (fw, fh) in {'north': (w, h), 'south': (w, h), 'east': (d, h), 'west': (d, h), 'up': (w, d), 'down': (w, d)}.items():
        fw, fh = fw * 2, fh * 2  # 32 px to the block
        x, y = spot(fw, fh)
        paint(x, y, fw, fh, light + (1 if side == 'up' else -1 if side == 'down' else 0))
        faces[side] = [x, y, x + fw, y + fh]
    model.append((parent, name, frm, to, faces, kw))
    return faces


def flat(parent, name, frm, to, w, h, tips, **kw):
    """A sheet of feathers: seen from above and below."""
    x, y = spot(w, h)
    quills(x, y, w, h, tips)
    model.append((parent, name, frm, to, {'up': [x, y, x + w, y + h], 'down': [x, y + h, x + w, y]}, kw))


groups = {}


def bone(name, origin, parent=None, rotation=None):
    groups[name] = (origin, parent, rotation)


bone('body', [0, 5, 0], rotation=[0, 0, 0])
bone('neck', [0, 6.2, -2.6], 'body')
bone('head', [0, 7.4, -3.6], 'neck')
bone('jaw', [0, 7.4, -5.6], 'head')
bone('tail', [0, 5.6, 3.4], 'body')
bone('wing_l', [1.6, 6.8, -1.8], 'body')
bone('tip_l', [6.6, 6.8, -1.4], 'wing_l')
bone('wing_r', [-1.6, 6.8, -1.8], 'body')
bone('tip_r', [-6.6, 6.8, -1.4], 'wing_r')
bone('leg_l', [1, 3.4, 0.6], 'body')
bone('leg_r', [-1, 3.4, 0.6], 'body')

cube('body', 'chest', [-1.9, 3.4, -3], [1.9, 7, 0.6], coat)
cube('body', 'belly', [-1.6, 3.6, 0.4], [1.6, 6.6, 3.6], coat, -1)
cube('neck', 'neck', [-1.3, 5.6, -4], [1.3, 8, -1.9], coat)
head = cube('head', 'head', [-1.4, 6.8, -5.7], [1.4, 9.2, -2.8], coat, 1)
cube('head', 'beak', [-0.6, 7.5, -8.3], [0.6, 8.4, -5.6], horn, 1)
cube('head', 'hook', [-0.4, 7.2, -8.7], [0.4, 8.0, -8.1], horn, 0)
cube('jaw', 'jaw', [-0.5, 7.0, -7.7], [0.5, 7.5, -5.4], horn, 0)
flat('tail', 'fan', [-2.4, 5.6, 3], [2.4, 5.62, 9.4], 12, 16, lambda i: [12, 14, 16, 16, 14, 12][i % 6])
flat('tail', 'fan2', [-1.5, 5.85, 3], [1.5, 5.87, 7.4], 8, 11, lambda i: [9, 11, 11, 9][i % 4])
for s, side in ((1, 'l'), (-1, 'r')):
    a, b = sorted((s * 1.4, s * 6.8))
    cube('wing_' + side, 'arm_' + side, [a, 6.5, -2.4], [b, 7.1, -0.9], coat)
    flat('wing_' + side, 'second_' + side, [a, 6.62, -1.2], [b, 6.64, 4.4], 12, 13,
         (lambda i: 11 + i // 3) if s > 0 else (lambda i: 13 - i // 3))
    a, b = sorted((s * 6.4, s * 11.6))
    cube('tip_' + side, 'hand_' + side, [a, 6.55, -2.2], [b if s > 0 else b, 7.05, -1.2], coat, 1)
    a, b = sorted((s * 6.4, s * 13.6))
    order = [13, 15, 17, 18, 18, 16, 13, 9]
    flat('tip_' + side, 'first_' + side, [a, 6.7, -1.5], [b, 6.72, 6.2], 16, 18, (lambda i: order[i % 8]) if s > 0 else (lambda i: order[7 - i % 8]))
    x = s * 1.0
    cube('leg_' + side, 'thigh_' + side, [x - 0.7, 2.4, -0.1], [x + 0.7, 4, 1.3], coat, -1)
    cube('leg_' + side, 'shank_' + side, [x - 0.25, 0.3, 0.4], [x + 0.25, 2.5, 0.9], horn)
    cube('leg_' + side, 'foot_' + side, [x - 0.7, 0, -1.1], [x + 0.7, 0.35, 1.3], horn)

# the eyes: a bright bead with a dark rim, one on each side of the head
for side in ('east', 'west'):
    x0, y0, x1, y1 = head[side]
    cx = x0 + 1 if side == 'east' and False else (x0 + x1) // 2 + (1 if side == 'east' else -1)
    cy = y0 + 1
    for dx in range(-1, 2):
        for dy in range(-1, 2):
            if x0 <= cx + dx < x1 and y0 <= cy + dy < y1:
                px[cx + dx, cy + dy] = INK + (255,)
    px[cx, cy] = (210, 24, 30, 255)
    ex[cx, cy] = (255, 60, 50, 255)
    px[cx, max(y0, cy - 1)] = (120, 12, 20, 255)

img.save(TEX)
eye.save(EYE)
one = eye.copy()  # the crow that carries somebody's eye: only its left one is lit
a, b, c, d = head['west']
one.paste((0, 0, 0, 0), (a, b, c, d))
one.save(EYE.replace('crow_eye', 'crow_one_eye'))
bb.add_texture(doc, TEX, relative_path='../../textures/entity/crow/crow.png')
made = {}
for name, (origin, parent, rotation) in groups.items():
    made[name] = bb.add_group(doc, name, origin=origin, parent=made.get(parent), **({'rotation': rotation} if rotation else {}))
for parent, name, frm, to, faces, kw in model:
    bb.add_cube(doc, made[parent], name, frm, to, faces=faces, **kw)
bb.save(doc, OUT)
print('crow:', len(model), 'cubes, sheet used to row', place[1] + place[2])
