#!/usr/bin/env python3
"""The puffs a chimney's smoke column is made of (client/speed/SmokeColumns): four soft puffs of 32 px in one picture."""
import math
import random
from pathlib import Path

from PIL import Image

OUT = Path(__file__).resolve().parents[2] / "src/main/resources/assets/noirm/textures/environment/chimney_smoke.png"
CELL = 32
random.seed(601)
sheet = Image.new("RGBA", (CELL * 2, CELL * 2), (255, 255, 255, 0))
for cell in range(4):
    lumps = [(0.5, 0.52, 0.30)]
    for i in range(9):
        a = i / 9 * math.tau + random.random() * 0.6
        r = 0.15 + random.random() * 0.09
        lumps.append((0.5 + math.cos(a) * r, 0.5 + math.sin(a) * r, 0.13 + random.random() * 0.08))
    for y in range(CELL):
        for x in range(CELL):
            u, v = (x + 0.5) / CELL, (y + 0.5) / CELL
            thin, lit = 1.0, 0.0
            for cx, cy, r in lumps:
                d = math.hypot(u - cx, v - cy) / r
                if d < 1:
                    k = (1 - d * d) ** 1.5
                    thin *= 1 - 0.62 * k
                    lit = max(lit, k * (0.55 + (cy - v) / r * 0.45))  # each lump is lighter on top
            a = 1 - thin
            a = round(a * 9) / 9  # steps, like the rest of the game's pictures
            shade = 0.78 + 0.22 * round(min(1, lit * 1.5) * 4) / 4
            c = int(255 * shade)
            sheet.putpixel((cell % 2 * CELL + x, cell // 2 * CELL + y), (c, c, min(255, c + 3), int(a * 235)))
sheet.save(OUT)
print(OUT)
