#!/usr/bin/env python3
"""The messenger hawk (models/bb/hawk.bbmodel + textures/entity/hawk/hawk.png): the crow's skeleton with a hawk's build and coat, a red
scroll case on its back and a letter in its claws (the parts "case" and "letter").  python3 tools/models/gen_hawk.py"""
import base64, copy, io, json, math, os, random, uuid
from PIL import Image

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..', 'src/main/resources/assets/noirm')
m = json.load(open(os.path.join(ROOT, 'models/bb/crow.bbmodel')))
art = Image.open(os.path.join(ROOT, 'textures/entity/crow/crow.png')).convert('RGBA')
px = art.load()
R = random.Random(7)
DARK, BROWN, LIGHT, CREAM, GOLD, HORN = (58, 34, 22), (112, 68, 38), (168, 112, 64), (238, 222, 190), (236, 178, 48), (62, 58, 66)


def mix(a, b, t):
    return tuple(round(x + (y - x) * max(0, min(1, t))) for x, y in zip(a, b))


def step(t, n=5):
    return math.floor(t * n) / (n - 1)


def coat(name, u, v, lum, face):
    """u, v: 0-1 across the face; lum: how light the crow was there (its feathers' drawing)."""
    lum = step(lum)
    if name in ('chest', 'belly', 'thigh_l', 'thigh_r') and face != 'up':
        bar = (v * 5 + .25 * math.sin(u * 9)) % 1 < .32
        return mix(mix(LIGHT, BROWN, .5) if bar else CREAM, DARK, .28 * (1 - lum))
    if name == 'neck' and face in ('north', 'down'):
        return mix(CREAM, LIGHT, .5 - .4 * lum)
    if name == 'head' or name == 'neck':
        if face in ('east', 'west', 'north') and v > .62:
            return mix(CREAM, LIGHT, .5 - .4 * lum)
        return mix(DARK, BROWN, .35 + .65 * lum)
    if name in ('beak', 'jaw'):
        return mix(GOLD, (255, 226, 130), lum)
    if name == 'hook':
        return HORN
    if name.startswith(('foot', 'shank')):
        return mix(GOLD, (150, 96, 22), .8 - lum)
    if name.startswith(('second', 'first', 'fan')):  # flight feathers: pale bars, dark ends
        if v > .84:
            return mix(DARK, (26, 16, 14), .6)
        bar = (v * 4.5) % 1 < .3
        if face != 'down':  # brown above, pale below
            return mix(mix(BROWN, LIGHT, .25), DARK, (.6 if bar else .1) + .4 * (1 - lum))
        return mix(mix(LIGHT, CREAM, .6) if not bar else DARK, BROWN, .32 * (1 - lum))
    return mix(DARK, mix(BROWN, LIGHT, .45), .2 + .8 * lum)


TAKEN = []


def free(w, h):
    for y in range(127 - h, 0, -1):
        for x in range(127 - w, 0, -1):
            if not any(f['uv'][0] != f['uv'][2] and min(f['uv'][::2]) < x + w + 1 and max(f['uv'][::2]) > x - 1 and min(f['uv'][1::2]) < y + h + 1 and max(f['uv'][1::2]) > y - 1
                       for e in m['elements'] for f in e['faces'].values()) and not any(x < a + c + 1 and a < x + w + 1 and y < b + d + 1 and b < y + h + 1 for a, b, c, d in TAKEN):
                TAKEN.append((x, y, w, h))
                return x, y
    raise SystemExit('no room on the sheet')


for e in m['elements']:  # the wings' undersides get a drawing of their own
    up, down = e['faces']['up'], e['faces']['down']
    if e['name'].startswith(('second', 'first', 'fan')) and sorted(up['uv'][1::2]) == sorted(down['uv'][1::2]):
        x0, y0, x1, y1 = (round(c) for c in up['uv'])
        x, y = free(x1 - x0, y1 - y0)
        art.paste(art.crop((x0, y0, x1, y1)), (x, y))
        down['uv'] = [x, y + y1 - y0, x + x1 - x0, y]
seen = [p[:3] for p in art.getdata() if p[3] > 0]
low, high = min(sum(p) for p in seen), sorted(sum(p) for p in seen)[int(len(seen) * .97)]
WIDER = {'chest': (1.16, 1.06, 1.05), 'belly': (1.12, 1.04, 1.05), 'head': (1.3, 1.12, 1.1), 'neck': (1.2, 1.05, 1)}
for e in m['elements']:
    name = e['name']
    for face, f in e['faces'].items():
        x0, y0, x1, y1 = (round(c) for c in f['uv'])
        xs, ys = range(min(x0, x1), max(x0, x1)), range(min(y0, y1), max(y0, y1))
        for y in ys:
            for x in xs:
                p = px[x, y]
                if p[3]:
                    c = coat(name, (x - xs[0] + .5) / len(xs), (y - ys[0] + .5) / len(ys), (sum(p[:3]) - low) / max(1, high - low), face)
                    px[x, y] = c + (255,)
    if name in WIDER:
        for i, k in enumerate(WIDER[name]):
            mid = (e['from'][i] + e['to'][i]) / 2
            e['from'][i], e['to'][i] = mid + (e['from'][i] - mid) * k, mid + (e['to'][i] - mid) * k
    if name == 'beak':
        e['from'][2] = -6.9
    if name == 'hook':
        e['from'], e['to'] = [-.45, 6.5, -7.3], [.45, 8.1, -6.6]
    if name == 'jaw':
        e['from'][2] = -6.5
    for side, s in (('_l', 1), ('_r', -1)):  # broad wings
        if name in ('second' + side, 'first' + side):
            e['to'][2] += 1.3
    if name.startswith('fan'):
        for i, k in ((0, 1.2),):
            e['from'][i], e['to'][i] = e['from'][i] * k, e['to'][i] * k

# the eyes: gold, with a dark brow over them
head = next(e for e in m['elements'] if e['name'] == 'head')
for face in ('east', 'west'):
    x0, y0, x1, y1 = (round(c) for c in head['faces'][face]['uv'])
    w, h = abs(x1 - x0), abs(y1 - y0)
    front = min(x0, x1) + (w * 2 // 3 if face == 'east' else w // 3 - 1)
    y = min(y0, y1) + h * 2 // 5
    for dx in (0, 1):
        px[front + dx, y - 1] = (20, 12, 12, 255)
        px[front + dx, y] = GOLD + (255,)
    px[front + (1 if face == 'west' else 0), y] = (16, 10, 10, 255)


def box(name, a, b, draw, parent, origin):
    e = copy.deepcopy(m['elements'][0])
    e.update(name=name, **{'from': a, 'to': b}, origin=origin, uuid=str(uuid.uuid5(uuid.NAMESPACE_DNS, 'noirm.hawk.' + name)))
    size = [b[i] - a[i] for i in range(3)]
    for face, (i, j) in (('north', (0, 1)), ('south', (0, 1)), ('east', (2, 1)), ('west', (2, 1)), ('up', (0, 2)), ('down', (0, 2))):
        w, h = max(2, round(size[i] * 2)), max(2, round(size[j] * 2))
        x, y = free(w, h)
        for q in range(w):
            for r in range(h):
                px[x + q, y + r] = draw(face, q, r, w, h) + (255,)
        e['faces'][face] = {'uv': [x, y, x + w, y + h], 'texture': 0}
    m['elements'].append(e)
    g = copy.deepcopy({k: v for k, v in m['outliner'][0].items() if k != 'children'})
    g.update(name=name, origin=origin, uuid=str(uuid.uuid5(uuid.NAMESPACE_DNS, 'noirm.hawk.group.' + name)), children=[e['uuid']])

    def put(nodes):
        for n in nodes:
            if isinstance(n, dict):
                if n['name'] == parent:
                    n['children'].append(g)
                    return True
                if put(n['children']):
                    return True
    assert put(m['outliner'])


def case(face, q, r, w, h):
    if face in ('up', 'down', 'east', 'west') and (r if face in ('up', 'down') else q) in (1, (h if face in ('up', 'down') else w) - 2):
        return GOLD
    return mix((178, 34, 30), (96, 14, 20), .15 * (r % 3) + (.4 if face == 'down' else 0))


def letter(face, q, r, w, h):
    return (196, 36, 32) if abs(q - w / 2 + .5) < 1 and face != 'north' and face != 'south' else mix((246, 236, 210), (206, 186, 146), .25 * (r % 2))


box('case', [-1.1, 7.0, -2.2], [1.1, 8.5, 2.6], case, 'body', [0, 7.4, 0])
box('letter', [-2.6, -.9, -.9], [2.6, .5, .5], letter, 'leg_l', [1, .2, -.2])

os.makedirs(os.path.join(ROOT, 'textures/entity/hawk'), exist_ok=True)
art.save(os.path.join(ROOT, 'textures/entity/hawk/hawk.png'), optimize=True)
buf = io.BytesIO()
art.save(buf, 'PNG', optimize=True)
t = m['textures'][0]
txt = json.dumps(t).replace('crow', 'hawk')
t = json.loads(txt)
t['source'] = 'data:image/png;base64,' + base64.b64encode(buf.getvalue()).decode()
m['textures'] = [t]
m['name'] = m['model_identifier'] = 'hawk'
json.dump(m, open(os.path.join(ROOT, 'models/bb/hawk.bbmodel'), 'w'), separators=(',', ':'))
print('hawk:', len(m['elements']), 'boxes')
