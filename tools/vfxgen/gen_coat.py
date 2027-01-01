"""The plates of a hardened skin (InkKind.COAT, client/ink/BodyCoat): five steps, from the first patches to all of it. python3 tools/vfxgen/gen_coat.py"""
import os
import random

from PIL import Image

OUT = os.path.join(os.path.dirname(__file__), "../../src/main/resources/assets/noirm/textures/vfx")
SIZE, CELLS = 256, 420


def main():
    rng = random.Random(67)
    seeds = [(rng.random() * SIZE, rng.random() * SIZE, rng.random(), rng.choice((0.62, 0.78, 0.92, 1.1, 1.3))) for _ in range(CELLS)]
    plates = Image.new("RGBA", (SIZE, SIZE)), []
    grid = {}
    for y in range(0, SIZE, 2):
        for x in range(0, SIZE, 2):
            near = sorted(((x - a) ** 2 + (y - b) ** 2 * 1.6, i) for i, (a, b, _, _) in enumerate(seeds) if abs(x - a) < 34 and abs(y - b) < 30)[:2]
            (d1, i), (d2, _) = near
            edge = d2 ** 0.5 - d1 ** 0.5
            _, sy, when, shade = seeds[i]
            v = 120 * shade + (22 if y < sy - 2 else -10) + rng.uniform(-7, 7)
            grid[x, y] = (when, 34 if edge < 1.7 else min(255, max(0, int(v))))
    for step in range(5):
        im = Image.new("RGBA", (SIZE, SIZE), (0, 0, 0, 0))
        px = im.load()
        for (x, y), (when, v) in grid.items():
            if when < (step + 1) / 5:
                for k in range(4):
                    px[x + k % 2, y + k // 2] = (v, v, v, 255)
        im.save(os.path.join(OUT, f"coat_{step + 1}.png"))


if __name__ == "__main__":
    main()
