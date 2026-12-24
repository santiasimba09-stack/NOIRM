#!/usr/bin/env python3
"""The moon somebody keeps, as it hangs in the sky over the land, and the earth as it hangs in the sky over that moon (rinnegan/KeptMoons).

Writes into src/main/resources/assets/noirm/textures/environment/:
  kept_moon.png    96 x 96, a disc of pale rock with the rings cut into it (the same rings as the place itself: rinnegan/MoonPlace)
  earth.png        256 x 128, the whole round of it unrolled (longitude by latitude)
  earth_clouds.png 256 x 128, what drifts over it, white with alpha

    python3 tools/rinnegen/gen_moon.py
"""
import os

import numpy as np
from PIL import Image

OUT = os.path.join(os.path.dirname(os.path.abspath(__file__)), "..", "..", "src/main/resources/assets/noirm/textures/environment")


def lattice(seed, n=24):
    return np.random.default_rng(seed).random((n, n, n))


def noise(p, grid):
    """Smooth value noise at points p (..., 3), wrapping every len(grid) units."""
    n = len(grid)
    i = np.floor(p).astype(int)
    f = p - i
    f = f * f * (3 - 2 * f)
    out = 0
    for x in (0, 1):
        for y in (0, 1):
            for z in (0, 1):
                w = (f[..., 0] if x else 1 - f[..., 0]) * (f[..., 1] if y else 1 - f[..., 1]) * (f[..., 2] if z else 1 - f[..., 2])
                out = out + w * grid[(i[..., 0] + x) % n, (i[..., 1] + y) % n, (i[..., 2] + z) % n]
    return out


def clouds_of(p, seed, octaves=4, first=2.0):
    total, weight, amp, freq = 0, 0, 1.0, first
    for o in range(octaves):
        total = total + amp * noise(p * freq + 7.3 * o, lattice(seed + o))
        weight += amp
        amp *= 0.55
        freq *= 2.05
    return total / weight


def moon():
    n = 96
    y, x = np.mgrid[0:n, 0:n]
    u, v = (x + .5) / n * 2 - 1, (y + .5) / n * 2 - 1
    r = np.hypot(u, v) / 0.97
    p = np.stack([u * 1.3 + 3, v * 1.3 + 5, np.full_like(u, 2.0)], -1)
    rock = clouds_of(p, 11, 4, 3.0)
    tone = 0.80 + 0.34 * (rock - .5)
    d = r * 31  # in the blocks of the place itself
    for at, wide, dark in ((5.0, .8, .40), (17.2, .95, .40), (24.7, .95, .36)):
        ring = np.clip(1 - np.abs(d - at) / wide, 0, 1)
        lip = np.clip(1 - np.abs(d - at - 1.7) / 1.0, 0, 1) * (v + u < .1)
        tone = tone * (1 - dark * np.sqrt(ring)) + .09 * lip
    tone = np.where(d < 2.7, .20, tone)
    rng = np.random.default_rng(5)
    for _ in range(15):
        a, far, big = rng.random() * 6.283, rng.uniform(7.5, 29), rng.uniform(.8, 2.3)
        cx, cy = np.cos(a) * far, np.sin(a) * far
        e = np.hypot(u / .97 * 31 - cx, v / .97 * 31 - cy)
        tone = np.where(e < big, tone * .80, tone)
        lit = (np.abs(e - big - .3) < .6) & ((u / .97 * 31 - cx) + (v / .97 * 31 - cy) > 0)
        tone = np.where(lit, tone + .10, tone)
    # round: the light comes from above and to the left
    z = np.sqrt(np.clip(1 - np.minimum(r, 1) ** 2, 0, 1))
    light = np.clip(-.36 * u - .42 * v + .83 * z, 0, 1)
    tone = tone * (.42 + .66 * light)
    bayer = np.array([[0, 8, 2, 10], [12, 4, 14, 6], [3, 11, 1, 9], [15, 7, 13, 5]]) / 16 - .47
    steps = 11
    tone = np.clip(np.round(tone * steps + bayer[y % 4, x % 4] * .8) / steps, 0, 1)
    cold, warm = np.array([92, 86, 128.]), np.array([252, 248, 255.])
    rgb = cold * .32 * (1 - tone[..., None]) + warm * tone[..., None]
    garden = (d > 6) & (d < 13.4)  # something grows there: that can be seen from below
    rgb = np.where(garden[..., None], rgb * np.array([.84, .99, .95]), rgb)
    out = np.dstack([np.clip(rgb, 0, 255), np.where(r <= 1, 255, 0)]).astype(np.uint8)
    Image.fromarray(out).save(os.path.join(OUT, "kept_moon.png"))


def earth():
    h, w = 128, 256
    lat = (np.arange(h) + .5) / h * np.pi
    lon = (np.arange(w) + .5) / w * 2 * np.pi
    lon, lat = np.meshgrid(lon, lat)
    p = np.stack([np.sin(lat) * np.cos(lon), np.cos(lat), np.sin(lat) * np.sin(lon)], -1) + 3.1
    land, wet = clouds_of(p, 31, 5, 1.9), clouds_of(p, 71, 4, 2.6)
    cold = np.abs(np.cos(lat)) + .16 * (clouds_of(p, 91, 3, 5) - .5)
    rgb = np.zeros((h, w, 3))
    sea = np.clip((land - .30) / .20, 0, 1)
    rgb[:] = np.array([14, 38, 92]) * (1 - sea[..., None]) + np.array([38, 104, 160]) * sea[..., None]
    is_land = land > .505
    height = np.clip((land - .505) / .2, 0, 1)
    green, dry, rock = np.array([62, 122, 58.]), np.array([186, 160, 98.]), np.array([128, 112, 98.])
    k = np.clip((wet - .43) / .12, 0, 1)[..., None]
    ground = dry * (1 - k) + green * k
    ground = ground * (1 - height[..., None] * .8) + rock * height[..., None] * .8
    rgb = np.where(is_land[..., None], ground, rgb)
    rgb = np.where(((land > .490) & ~is_land)[..., None], np.array([74, 158, 188.]), rgb)
    rgb = np.where((cold > .945)[..., None], np.array([236, 244, 250.]), rgb)
    rgb = np.round(rgb / 14) * 14
    Image.fromarray(np.clip(rgb, 0, 255).astype(np.uint8)).save(os.path.join(OUT, "earth.png"))
    # the clouds are drawn out along the wind
    q = np.stack([np.sin(lat) * np.cos(lon) * 1.0, np.cos(lat) * 3.0, np.sin(lat) * np.sin(lon)], -1) + 9.7
    c = clouds_of(q + .35 * (clouds_of(p, 17, 3, 3)[..., None] - .5) * 3, 53, 5, 2.4)
    a = np.clip((c - .52) / .13, 0, 1)
    a = np.round(a * 4) / 4 * 225
    Image.fromarray(np.dstack([np.full((h, w, 3), 255), a]).astype(np.uint8)).save(os.path.join(OUT, "earth_clouds.png"))


if __name__ == "__main__":
    os.makedirs(OUT, exist_ok=True)
    moon()
    earth()
