#!/usr/bin/env python3
"""The little pictures of the jutsu (bar, wheel, J screen), made from what each one really looks like.

  1. In a running client: InkIcons.start(ids, folder) writes <folder>/<nature>/<name>.a.png (only the drawing) and .b.png (with the caster).
  2. python3 tools/ink/icons.py <folder> [sheet.png]   writes textures/gui/jutsu/<nature>/<name>.png, 64 x 64 (and a sheet of all to look at)

Jutsu with nothing of their own to show are drawn by hand in signs.py. PICK below says which of the two a jutsu takes where the rule (the drawing, if there is enough of it) picks badly."""
import json, math, os, random, sys
from PIL import Image, ImageChops, ImageDraw, ImageFilter

ROOT = os.path.join(os.path.dirname(os.path.abspath(__file__)), '..', '..')
OUT = os.path.join(ROOT, 'src/main/resources/assets/noirm/textures/gui/jutsu')
DATA = os.path.join(ROOT, 'src/main/resources/data/noirm/jutsu')
N = 64
COLORS = {'fire': 0xFF6A1F, 'water': 0x2F8BFF, 'wind': 0x8FE8B8, 'earth': 0xB0793F, 'lightning': 0xFFE14A, 'wood': 0x6FA84A, 'ice': 0x9FE0FF, 'lava': 0xFF5A1F,
          'storm': 0x6FB8FF, 'boil': 0xF0A8A0, 'explosion': 0xFFC04A, 'magnet': 0x8A8FA8, 'scorch': 0xFF8A3A, 'dust': 0xE8F0FF, 'yin': 0x8A5AE0, 'yang': 0xFFD86A,
          'yin_yang': 0xC8C0E8}
PICK = {}
ONLY = [w for w in os.environ.get('ONLY', '').split(',') if w]  # ONLY=chidori,wood_ : just these
sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import signs


def rgb(c):
    return (c >> 16 & 255, c >> 8 & 255, c & 255)


def mix(a, b, t):
    return tuple(round(x + (y - x) * t) for x, y in zip(a, b))


def back(color, seed):
    """Dark paper, its nature's colour soaked into the middle, a few dry strokes of the brush."""
    r = random.Random(seed)
    dark, mid = (14, 12, 17), mix((14, 12, 17), color, 0.42)
    im = Image.new('RGB', (N, N))
    px = im.load()
    turn = r.random() * 6.28
    for y in range(N):
        for x in range(N):
            dx, dy = (x - N / 2) / (N / 2), (y - N / 2) / (N / 2)
            d = math.hypot(dx, dy) + 0.10 * math.sin(math.atan2(dy, dx) * 5 + turn) + 0.05 * math.sin(math.atan2(dy, dx) * 11 - turn)
            t = max(0, 1 - d / 1.15)
            t = math.floor(t * 5 + (0.5 if (x + y) % 2 else 0.2)) / 5
            px[x, y] = mix(dark, mid, min(1, t))
    return im


def content(im):
    """Cuts it to what is there, and how much of it there is."""
    a = im.getchannel('A').point(lambda v: 255 if v > 70 else 0)
    box = a.getbbox()
    if not box:
        return None, 0
    return im.crop(box), sum(a.crop(box).histogram()[255:]) / (im.width * im.height)


def icon(src, color, seed):
    im, _ = content(src)
    size = N - 6
    k = size / max(im.width, im.height)
    if min(im.width, im.height) * k < size * 0.42:  # long and thin: cut closer
        k = min(size * 0.42 / min(im.width, im.height), 1.7 * k)
    im = im.convert('RGBa').resize((max(1, round(im.width * k)), max(1, round(im.height * k))), Image.BOX).convert('RGBA')
    im.putalpha(im.getchannel('A').point(lambda v: 255 if v > 110 else 0))
    layer = Image.new('RGBA', (N, N))
    layer.paste(im, ((N - im.width) // 2, (N - im.height) // 2), im)
    a = layer.getchannel('A')
    out = back(color, seed).convert('RGBA')
    halo = a.filter(ImageFilter.GaussianBlur(5)).point(lambda v: int(v * 0.55))
    out.paste(Image.new('RGBA', (N, N), mix(color, (255, 255, 255), 0.15) + (255,)), (0, 0), halo)
    line = ImageChops.subtract(a.filter(ImageFilter.MaxFilter(3)), a)
    out.paste(Image.new('RGBA', (N, N), (8, 6, 10, 255)), (0, 0), line)
    out.paste(layer, (0, 0), a)
    return out.convert('RGB')


def main():
    src = sys.argv[1]
    done = []
    for root, _, files in sorted(os.walk(DATA)):  # what has no picture yet but a drawing in signs.py
        for f in files:
            id = os.path.relpath(os.path.join(root, f), DATA)[:-5].replace(os.sep, '/')
            sign = None if os.path.exists(os.path.join(src, id + '.b.png')) or ONLY and not any(w in id for w in ONLY) else signs.draw(id)
            if sign:
                nature = json.load(open(os.path.join(root, f))).get('nature')
                im = icon(sign, rgb(COLORS.get(nature, 0xCFC4B0)), id)
                im.quantize(64, method=Image.MEDIANCUT, dither=Image.NONE).save(os.path.join(OUT, id + '.png'), optimize=True)
                done.append((id, 's', im))
    for root, _, files in sorted(os.walk(src)):
        for f in sorted(files):
            if not f.endswith('.b.png'):
                continue
            id = os.path.relpath(os.path.join(root, f), src)[:-6].replace(os.sep, '/')
            if ONLY and not any(w in id for w in ONLY):
                continue
            b = Image.open(os.path.join(root, f)).convert('RGBA')
            pa = os.path.join(root, f[:-6] + '.a.png')
            a = Image.open(pa).convert('RGBA') if os.path.exists(pa) else None
            sign = signs.draw(id)
            pick = PICK.get(id) or ('a' if a is not None and content(a)[1] > 0.10 else 'b')
            nature = json.load(open(os.path.join(DATA, id + '.json'))).get('nature')
            color = rgb(COLORS.get(nature, 0xCFC4B0))
            im = icon(sign, color, id) if sign else icon(a if pick == 'a' and a is not None else b, color, id)
            to = os.path.join(OUT, id + '.png')
            os.makedirs(os.path.dirname(to), exist_ok=True)
            im.quantize(64, method=Image.MEDIANCUT, dither=Image.NONE).save(to, optimize=True)
            done.append((id, 's' if sign else pick, im))
    print(len(done), 'pictures')
    if len(sys.argv) > 2:
        cols, k = 14, 1
        cell = N * 2 + 14
        sheet = Image.new('RGB', (cols * (N * 2 + 4), (len(done) + cols - 1) // cols * cell), (40, 40, 44))
        d = ImageDraw.Draw(sheet)
        for i, (id, pick, im) in enumerate(done):
            x, y = i % cols * (N * 2 + 4), i // cols * cell
            sheet.paste(im.resize((N * 2, N * 2), Image.NEAREST), (x, y))
            d.text((x + 1, y + N * 2), (id.split('/')[1][:18] + ' ' + pick), (230, 230, 230))
        sheet.save(sys.argv[2])


if __name__ == '__main__':
    main()
