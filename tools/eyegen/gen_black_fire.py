"""Draws Amaterasu's black fire (dojutsu/BlackFlameBlock) and writes its block models.

    python3 tools/eyegen/gen_black_fire.py

Writes, under src/main/resources/assets/noirm/:
  textures/block/black_flames_0.png, black_flames_1.png  (32x32, 24 frames, with .mcmeta)
  blockstates/black_flames.json, models/block/black_flames_*.json  (vanilla's fire shapes, our texture)

The flames are black all through; only their edges glow, violet to a thin hot rim, so they still read at night. The noise
repeats after the last frame, so the loop has no seam.
"""
import json
import os

import numpy as np
from PIL import Image

ROOT = os.path.join(os.path.dirname(__file__), '..', '..', 'src', 'main', 'resources', 'assets', 'noirm')
SIZE, FRAMES = 32, 24


def tiling(rng, h, w):
    """Smooth value noise that repeats both ways, sampled by (y, x) in cells."""
    grid = rng.random((h, w))

    def at(y, x):
        y0, x0 = np.floor(y).astype(int), np.floor(x).astype(int)
        fy, fx = y - y0, x - x0
        fy, fx = fy * fy * (3 - 2 * fy), fx * fx * (3 - 2 * fx)
        a, b = grid[y0 % h, x0 % w], grid[y0 % h, (x0 + 1) % w]
        c, d = grid[(y0 + 1) % h, x0 % w], grid[(y0 + 1) % h, (x0 + 1) % w]
        return (a * (1 - fx) + b * fx) * (1 - fy) + (c * (1 - fx) + d * fx) * fy
    return at


def sheet(seed):
    rng = np.random.default_rng(seed)
    broad, fine = tiling(rng, 4, 4), tiling(rng, 8, 8)
    y, x = np.mgrid[0:SIZE, 0:SIZE].astype(float)
    out = np.zeros((SIZE * FRAMES, SIZE, 4), np.uint8)
    for f in range(FRAMES):
        t = f / FRAMES
        # both layers climb a whole number of their own tiles in one loop
        lean = 1.6 * np.sin(2 * np.pi * (t + y / SIZE)) * (1 - y / SIZE)
        n = .66 * broad(y / 17 + 4 * t, (x + lean) / 8) + .34 * fine(y / 9 + 8 * t, (x + lean) / 4)
        up = 1 - (y + .5) / SIZE
        heat = n * 1.5 + .5 - up * 1.12 - .35 * np.abs(((x + .5) / 8) % 1 - .5) * up
        color = np.zeros((SIZE, SIZE, 4))
        for low, rgb in ((.42, (150, 66, 196)), (.47, (86, 22, 128)), (.53, (38, 6, 60)), (.6, (12, 2, 20)), (.7, (3, 0, 6))):
            color[heat > low] = (*rgb, 255)
        out[f * SIZE:(f + 1) * SIZE] = color
    return Image.fromarray(out, 'RGBA')


def save(path, doc):
    path = os.path.join(ROOT, path)
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, 'w') as f:
        json.dump(doc, f, indent=2)
        f.write('\n')


for i, seed in enumerate((11, 29)):
    name = os.path.join(ROOT, 'textures', 'block', 'black_flames_%d.png' % i)
    os.makedirs(os.path.dirname(name), exist_ok=True)
    sheet(seed).save(name)
    with open(name + '.mcmeta', 'w') as f:
        json.dump({'animation': {'frametime': 2}}, f)
        f.write('\n')
shapes = {'floor': 'template_fire_floor', 'side': 'template_fire_side', 'side_alt': 'template_fire_side_alt', 'up': 'template_fire_up',
          'up_alt': 'template_fire_up_alt'}
for shape, parent in shapes.items():
    for i in (0, 1):
        save('models/block/black_flames_%s%d.json' % (shape, i), {'parent': 'minecraft:block/' + parent, 'render_type': 'minecraft:cutout',
                                                                  'textures': {'fire': 'noirm:block/black_flames_%d' % i, 'particle': 'noirm:block/black_flames_%d' % i}})


def any_of(*shape_names, y=0):
    return [{'model': 'noirm:block/black_flames_%s%d' % (s, i), **({'y': y} if y else {})} for s in shape_names for i in (0, 1)]


NONE = {side: 'false' for side in ('north', 'east', 'south', 'west', 'up')}
parts = [{'when': NONE, 'apply': any_of('floor')}]
for side, turn in (('north', 0), ('east', 90), ('south', 180), ('west', 270)):
    # on the floor it stands on all four sides as vanilla's does; on a wall only on that one
    parts.append({'when': {'OR': [{side: 'true'}, NONE]}, 'apply': any_of('side', 'side_alt', y=turn)})
parts.append({'when': {'up': 'true'}, 'apply': any_of('up', 'up_alt')})
save('blockstates/black_flames.json', {'multipart': parts})
print('black fire: 2 textures, %d models, 1 blockstate' % (2 * len(shapes)))
