"""One black feather, standing on its quill (docs/WAVE_BOTH_EYES.md: all anyone ever sees of Kotoamatsukami).

    python3 tools/eyegen/gen_feather.py

Writes src/main/resources/assets/noirm/textures/gui/eyes/feather.png (64x160).
"""
import math
import os
import random

from PIL import Image, ImageDraw

OUT = os.path.join(os.path.dirname(__file__), "..", "..", "src", "main", "resources", "assets", "noirm", "textures", "gui", "eyes", "feather.png")
W, H, K = 64, 160, 4
rnd = random.Random(7)
img = Image.new("RGBA", (W * K, H * K), (0, 0, 0, 0))
d = ImageDraw.Draw(img)


def shaft(t):  # t 0 tip .. 1 quill end; a slow bend
    return (32 + 7 * math.sin(t * 2.3 - 0.4)) * K, (6 + 148 * t) * K


def width(t, side):
    if t > 0.78:
        return 0
    body = math.sin(math.pi * min(1, (t + 0.03) / 0.86) ** 0.62) ** 0.7
    return (17 if side > 0 else 11) * body * K


splits = {1: [0.33, 0.58], -1: [0.47]}
for side in (1, -1):
    n = 210
    for i in range(n):
        t = i / n * 0.8
        near = min(abs(t - s) for s in splits[side])
        if near < 0.012:
            continue  # the vane has parted here
        x, y = shaft(t)
        w = width(t, side) * (0.94 + 0.06 * rnd.random()) * (0.82 if near < 0.03 else 1)
        droop = 15 * K * (0.4 + 0.6 * w / (17 * K))
        light = 0.5 + 0.5 * math.sin(t * 9 + side)
        base = (18, 17, 24) if i % 3 else (28, 27, 38)
        sheen = (int(base[0] + 26 * light), int(base[1] + 30 * light), int(base[2] + 58 * light))
        for k in range(10):
            a, b = k / 10, (k + 1) / 10
            c = tuple(int(p + (q - p) * math.sin(math.pi * a) * 0.75) for p, q in zip(base, sheen))
            d.line([x + side * w * a, y - droop * a ** 1.5 + 3 * K, x + side * w * b, y - droop * b ** 1.5 + 3 * K], fill=c + (255,), width=int(1.6 * K))
    for i in range(16):  # down at the foot of the vane
        t = 0.74 + 0.08 * rnd.random()
        x, y = shaft(t)
        d.line([x, y, x + side * (4 + 6 * rnd.random()) * K, y - (rnd.random() * 8 - 2) * K], fill=(52, 50, 62, 200), width=K)
pts = [shaft(i / 60) for i in range(61)]
for i in range(60):
    t = i / 60
    d.line([pts[i], pts[i + 1]], fill=(16, 14, 20, 255), width=int((0.9 + 2.0 * t) * K))
    d.line([(pts[i][0] - 0.3 * K, pts[i][1]), (pts[i + 1][0] - 0.3 * K, pts[i + 1][1])], fill=(150, 146, 158, 255) if t > 0.7 else (84, 82, 98, 255), width=max(1, int((0.3 + 0.9 * t) * K)))
os.makedirs(os.path.dirname(OUT), exist_ok=True)
img.resize((W, H), Image.LANCZOS).save(OUT)
print("wrote", os.path.normpath(OUT))
