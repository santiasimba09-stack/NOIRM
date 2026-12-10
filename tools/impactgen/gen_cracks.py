"""Ground cracks for heavy hits (unique runs wave 2, client/impact/CrackDecals).

Writes src/main/resources/assets/noirm/textures/entity/impact/cracks.png: a 2x2 sheet of 128 px cells, four
different radial crack patterns. Each is dark, jagged fissures running out from a crushed centre, with side
branches and a little grit; transparent elsewhere, so the block below shows through. The decal is drawn
flat on the ground and fades out over about 8 seconds.

    python3 tools/impactgen/gen_cracks.py
"""
import math
import os
import random

from PIL import Image, ImageDraw, ImageFilter

CELL = 128
OUT = "src/main/resources/assets/noirm/textures/entity/impact/cracks.png"


def fissure(draw, rng, x, y, angle, length, width, depth=0):
    """One jagged crack from (x, y): short wandering steps, thinning out, sometimes branching."""
    steps = max(3, int(length / 6))
    for i in range(steps):
        angle += rng.uniform(-0.3, 0.3)
        step = length / steps * rng.uniform(0.7, 1.3)
        nx, ny = x + math.cos(angle) * step, y + math.sin(angle) * step
        w = max(1, int(round(width * (1 - i / steps * 0.8))))
        draw.line([(x, y), (nx, ny)], fill=(14, 10, 8, 235), width=w)
        if w > 1:  # a lighter broken edge beside the dark gap
            draw.line([(x + 1, y + 1), (nx + 1, ny + 1)], fill=(70, 60, 52, 120), width=1)
        if depth < 2 and rng.random() < 0.16:
            fissure(draw, rng, nx, ny, angle + rng.choice([-1, 1]) * rng.uniform(0.5, 1.0),
                    length * rng.uniform(0.25, 0.45), max(1, w - 1), depth + 1)
        x, y = nx, ny


def cell(seed):
    rng = random.Random(seed)
    img = Image.new("RGBA", (CELL, CELL), (0, 0, 0, 0))
    draw = ImageDraw.Draw(img)
    c = CELL / 2
    # the crushed centre: a dark, uneven dent
    for _ in range(26):
        r = rng.uniform(3, 11)
        a = rng.uniform(0, math.tau)
        d = rng.uniform(0, 6)
        x, y = c + math.cos(a) * d, c + math.sin(a) * d
        draw.ellipse([x - r, y - r, x + r, y + r], fill=(24, 18, 14, rng.randint(70, 130)))
    arms = rng.randint(6, 9)
    base = rng.uniform(0, math.tau)
    for k in range(arms):
        a = base + k * math.tau / arms + rng.uniform(-0.25, 0.25)
        fissure(draw, rng, c, c, a, rng.uniform(34, 58), rng.choice([4, 4, 5]))
    # a broken ring part-way out, the way stone splits around a blow
    ring = rng.uniform(20, 28)
    a = rng.uniform(0, math.tau)
    while a < math.tau * 2:
        span = rng.uniform(0.2, 0.5)
        pts = [(c + math.cos(t) * (ring + rng.uniform(-2, 2)), c + math.sin(t) * (ring + rng.uniform(-2, 2)))
               for t in [a + span * i / 5 for i in range(6)]]
        draw.line(pts, fill=(18, 13, 10, 200), width=2)
        a += span + rng.uniform(0.4, 0.9)
        if a > math.tau + rng.uniform(0, math.tau):
            break
    # grit thrown out
    for _ in range(60):
        a, d = rng.uniform(0, math.tau), rng.uniform(8, 56)
        x, y = c + math.cos(a) * d, c + math.sin(a) * d
        s = rng.choice([1, 1, 2])
        draw.rectangle([x, y, x + s, y + s], fill=(30, 24, 20, rng.randint(90, 180)))
    img = img.filter(ImageFilter.SMOOTH)
    # fade the outer edge so the square never shows
    mask = Image.new("L", (CELL, CELL), 0)
    md = ImageDraw.Draw(mask)
    for r in range(int(c), 0, -1):
        v = int(255 * min(1.0, (c - r) / 10 + (0 if r > c - 10 else 1)))
        md.ellipse([c - r, c - r, c + r, c + r], fill=min(255, v))
    alpha = Image.composite(img.getchannel("A"), Image.new("L", (CELL, CELL), 0), mask)
    img.putalpha(alpha)
    return img


def main():
    sheet = Image.new("RGBA", (CELL * 2, CELL * 2), (0, 0, 0, 0))
    for i in range(4):
        sheet.paste(cell(4100 + i * 31), ((i % 2) * CELL, (i // 2) * CELL))
    os.makedirs(os.path.dirname(OUT), exist_ok=True)
    sheet.save(OUT)
    print("wrote", OUT)


if __name__ == "__main__":
    main()
