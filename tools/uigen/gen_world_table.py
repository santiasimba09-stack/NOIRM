#!/usr/bin/env python3
"""The NOIRM World screen's textures (docs/WAVE_UNIQUE_RUNS.md, wave 1): a folding map spread on a dark desk, with
the props around it. All art is original and drawn by this code (numpy + Pillow), in the UI kit's pixel style.

    textures/gui/world_table/desk.png    128x128  dark walnut planks, tiles in both directions
    textures/gui/world_table/map.png     256x176  the ink map drawn on the parchment (alpha: ink only)
    textures/gui/world_table/atlas.png   256x256  the pieces below
    textures/gui/world_table/light.png   128x128  a soft round light (white alpha), tinted warm: the candle's glow
    textures/gui/world_table/vignette.png 128x128 dark edges (black alpha), stretched over the whole desk

Atlas layout (keep in step with client/run/WorldTableSkin.java):
    (0,0)     96x96   parchment     nine-slice, border 16 (a torn, stained edge), the middle tiles
    (96,0)    32x32   seal ring     white, tinted: an empty carved hanko ring
    (128,0)   32x32   seal disc     white, tinted: a stamped hanko (worn)
    (160,0)   24x24   wax on        red wax seal with a raised rim
    (184,0)   24x24   wax off       a dull, cracked grey wax seal
    (208,0)   48x16   token         wooden tag button, border 4 (normal)
    (208,16)  48x16   token hover
    (208,32)  48x16   token chosen  (ink-red lacquer)
    (96,32)   96x10   brush line    white alpha: under the active tab, a chosen row
    (96,44)   6x12    tally         white alpha: one stroke of a tally count
    (104,44)  12x12   pin           a red map pin
    (120,44)  16x16   tack          a brass tack (holds the map's corners)
    (0,96)    64x16   kunai         lying on the desk
    (64,96)   80x12   brush         an ink brush
    (144,96)  40x40   inkstone      with a pool of ink
    (184,96)  64x32   scrolls       a stack of rolled scrolls
    (0,136)   16x40   candle        the wax body
    (16,136)  12x16   flame         drawn additive, flickering in code
    (48,136)  48x48   compass       an ink compass rose (alpha)
    (96,136)  64x64   ink stain     a splash of old ink (alpha)

Run from the repo root:  python3 tools/uigen/gen_world_table.py
"""
import math
import os
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(__file__))
from gen_ui import (Atlas, brush_stroke, edge_dist, fill, grain, hx, periodic_noise, rng, shade, wood)  # noqa: E402

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
OUT = os.path.join(ROOT, "src/main/resources/assets/noirm/textures/gui/world_table")

PARCH = "#d9c49a"
INK = "#2a1d12"


def save(rgb, alpha, path):
    out = np.zeros(rgb.shape[:2] + (4,), np.float32)
    out[..., :3] = rgb
    out[..., 3] = alpha
    out = np.clip(np.round(out), 0, 255).astype(np.uint8)
    out[out[..., 3] == 0, :3] = 0
    os.makedirs(os.path.dirname(path), exist_ok=True)
    Image.fromarray(out, "RGBA").save(path, optimize=True)


def disc(w, h, cx, cy, r):
    ys, xs = np.mgrid[0:h, 0:w].astype(np.float32)
    return np.hypot(xs - cx, ys - cy) - r


# ---------------------------------------------------------------------------- desk

def desk():
    w = h = 128
    base = wood(w, h, "#3b2416", 71, vertical=True, rings=0.55)
    ys, xs = np.mgrid[0:h, 0:w]
    # plank seams every 32 px, each plank a slightly different tone
    plank = xs // 32
    tone = np.array([0.0, -0.08, 0.05, -0.04])[plank]
    rgb = shade(base, tone)
    seam = (xs % 32 == 0)
    rgb = np.where(seam[..., None], shade(rgb, -0.55), rgb)
    rgb = np.where((xs % 32 == 1)[..., None], shade(rgb, 0.10), rgb)
    # scratches and old ink spots
    g = grain(w, h, 72)
    rgb = np.where((g > 0.997)[..., None], shade(rgb, -0.4), rgb)
    n = periodic_noise(w, h, 3, 73)
    rgb = shade(rgb, (n - 0.5) * 0.18 - 0.12)
    save(rgb, np.full((h, w), 255.0), os.path.join(OUT, "desk.png"))


# ---------------------------------------------------------------------------- the map art

def dist_to(src, within, maxd):
    """Steps (4-neighbour) from the src pixels, walking only through `within`, up to maxd (0 elsewhere)."""
    h, w = src.shape
    out = np.zeros((h, w), np.float32)
    front = src.copy()
    seen = src.copy()
    for step in range(1, maxd + 1):
        p = np.pad(front, 1)
        grow = (p[:-2, 1:-1] | p[2:, 1:-1] | p[1:-1, :-2] | p[1:-1, 2:]) & within & ~seen
        out[grow] = step
        seen |= grow
        front = grow
    return out


def map_art():
    w, h = 256, 176
    ys, xs = np.mgrid[0:h, 0:w].astype(np.float32)
    # one continent with bays: falloff from the middle plus noise
    cx, cy = w * 0.5, h * 0.52
    d = np.hypot((xs - cx) / (w * 0.42), (ys - cy) / (h * 0.40))
    n = periodic_noise(w, h, 5, 11) * 0.55 + periodic_noise(w, h, 11, 12) * 0.3 + periodic_noise(w, h, 23, 13) * 0.15
    land = (1.0 - d) + (n - 0.5) * 0.9
    margin = (xs > 10) & (xs < w - 10) & (ys > 10) & (ys < h - 10)
    island = (periodic_noise(w, h, 9, 14) > 0.78) & (d > 0.95) & (d < 1.35) & margin
    is_land = ((land > 0.12) & margin) | island
    alpha = np.zeros((h, w), np.float32)
    # the coast: a thick ink line, then hatching that fades out into the sea
    lp = np.pad(is_land, 1, mode="edge")
    edge = is_land & ~(lp[:-2, 1:-1] & lp[2:, 1:-1] & lp[1:-1, :-2] & lp[1:-1, 2:])
    alpha[edge] = 245
    ep = np.pad(edge, 1)
    thick = (ep[:-2, 1:-1] | ep[2:, 1:-1] | ep[1:-1, :-2] | ep[1:-1, 2:]) & is_land
    alpha[thick & ~edge] = np.maximum(alpha[thick & ~edge], 150)
    sea_d = dist_to(edge, ~is_land, 7)
    hatch = (~is_land) & (sea_d > 0) & (sea_d < 7) & (((xs + ys * 0.0).astype(int) + (sea_d.astype(int) * 3)) % 4 == 0) \
        & ((ys.astype(int) % 2) == 0)
    alpha = np.maximum(alpha, hatch * (190 - sea_d * 22))
    # mountains: little carets in the high ground
    r = rng(15)
    high = land > 0.55
    for _ in range(70):
        x, y = r.randint(6, w - 6), r.randint(6, h - 6)
        if high[y, x]:
            for k in range(-3, 4):
                yy = y + abs(k) - 3
                alpha[yy, x + k] = max(alpha[yy, x + k], 240)
                alpha[yy + 1, x + k] = max(alpha[yy + 1, x + k], 90)
            alpha[y - 1, x + 2] = max(alpha[y - 1, x + 2], 120)
    # forests: clusters of dots
    for _ in range(140):
        x, y = r.randint(4, w - 4), r.randint(4, h - 4)
        if is_land[y, x] and 0.2 < land[y, x] < 0.5 and periodic_noise(w, h, 7, 16)[y, x] > 0.5:
            alpha[y, x] = max(alpha[y, x], 190)
            alpha[y + 1, x - 1] = max(alpha[y + 1, x - 1], 120)
            alpha[y + 1, x + 1] = max(alpha[y + 1, x + 1], 120)
    # rivers: wander from high ground to the sea
    for s in range(6):
        rr = rng(30 + s)
        for _ in range(40):
            x, y = rr.randint(20, w - 20), rr.randint(20, h - 20)
            if land[y, x] > 0.5:
                break
        fx, fy = float(x), float(y)
        ang = rr.rand() * math.tau
        for step in range(220):
            ix, iy = int(fx), int(fy)
            if not (1 <= ix < w - 1 and 1 <= iy < h - 1) or not is_land[iy, ix]:
                break
            alpha[iy, ix] = max(alpha[iy, ix], 215)
            # downhill-ish: away from the middle, with wobble
            out = math.atan2(fy - cy, fx - cx)
            ang = ang * 0.85 + out * 0.15 + (rr.rand() - 0.5) * 0.6
            fx += math.cos(ang) * 0.9
            fy += math.sin(ang) * 0.9
    # a faint grid of map lines
    grid = ((xs.astype(int) % 32 == 0) | (ys.astype(int) % 32 == 0)) & ((xs.astype(int) + ys.astype(int)) % 3 == 0)
    alpha = np.maximum(alpha, grid * 45)
    rgb = fill(w, h, INK)
    save(rgb, alpha * (0.85 + 0.15 * grain(w, h, 17)), os.path.join(OUT, "map.png"))


# ---------------------------------------------------------------------------- the atlas

def parchment(a):
    w = h = 96
    # The middle 64x64 (and the edges' middle 64) repeat across a big sheet: noise that repeats every 64 px leaves no
    # seams there, which noise made for the whole 96 did (hard square tiles all over the paper).
    def tiled(img):
        return np.tile(img, (2, 2))[:h, :w]
    n = tiled(periodic_noise(64, 64, 4, 41))
    g = tiled(grain(64, 64, 42))
    rgb = shade(fill(w, h, PARCH), (n - 0.5) * 0.1 + ((g > 0.95) * 0.35 - (g < 0.04) * 0.3) * 0.08)
    d = edge_dist(w, h).astype(np.float32)
    rough = tiled(periodic_noise(64, 64, 16, 43)) * 5 + tiled(grain(64, 64, 44)) * 2
    # burnt, darker edges and a torn outline
    rgb = shade(rgb, -np.clip((10 - d) / 10, 0, 1) ** 1.6 * 0.55)
    cov = (d + 1 > rough * 0.9).astype(np.float32)
    rgb = np.where((np.abs(d + 1 - rough * 0.9) < 1.2)[..., None], shade(rgb, -0.6), rgb)
    a.put(0, 0, rgb, cov * 255)


def hanko(a):
    w = h = 32
    dd = disc(w, h, 15.5, 15.5, 13.5)
    n = periodic_noise(w, h, 6, 51) * 0.6 + grain(w, h, 52) * 0.4
    ring = (dd < 0) & (dd > -2.6) & ~((n < 0.33) & (dd > -1.2))
    inner = (dd < -4) & (dd > -5) & (n > 0.45)
    cov = (ring | inner).astype(np.float32)
    a.put(96, 0, fill(w, h, "#ffffff"), cov * 255)
    solid = (dd < 0) & ~((n < 0.28) & (dd > -1.5)) & ~(grain(w, h, 53) > 0.94)
    a.put(128, 0, shade(fill(w, h, "#ffffff"), (n - 0.5) * 0.18), solid * 255)


def wax(a, x, base, seed, cracked):
    w = h = 24
    dd = disc(w, h, 11.5, 12, 10.2) + (periodic_noise(w, h, 8, seed) - 0.5) * 2.4
    cov = (dd < 0).astype(np.float32)
    rim = (dd > -2.4) & (dd < 0)
    ys, xs = np.mgrid[0:h, 0:w].astype(np.float32)
    light = np.clip(((12 - ys) + (12 - xs)) / 24, -1, 1)
    rgb = shade(fill(w, h, base), light * 0.25)
    rgb = np.where(rim[..., None], shade(rgb, 0.18), rgb)
    inner = disc(w, h, 11.5, 12, 6)
    rgb = np.where((np.abs(inner) < 0.8)[..., None], shade(rgb, -0.25), rgb)
    if cracked:
        crack = (np.abs(xs - ys * 0.7 - 3) < 0.6) & (dd < -1)
        rgb = np.where(crack[..., None], shade(rgb, -0.5), rgb)
    a.put(x, 0, rgb, cov * 255)


def token(a, y, base, seed, edge_light=0.25):
    w, h = 48, 16
    rgb = wood(w, h, base, seed, rings=0.5)
    d = edge_dist(w, h)
    rgb = np.where((d == 0)[..., None], shade(rgb, -0.6), rgb)
    rgb = np.where((d == 1)[..., None], shade(rgb, edge_light), rgb)
    ys, _ = np.mgrid[0:h, 0:w]
    rgb = np.where(((ys == h - 2) & (d >= 1))[..., None], shade(rgb, -0.3), rgb)
    cov = np.ones((h, w), np.float32)
    for (cx, cy) in ((0, 0), (w - 1, 0), (0, h - 1), (w - 1, h - 1)):
        cov[cy, cx] = 0
    a.put(208, y, rgb, cov * 255)


def kunai(a):
    w, h = 64, 16
    ys, xs = np.mgrid[0:h, 0:w].astype(np.float32)
    cy = 7.5
    # blade: a leaf shape from x=24 to 63
    t = np.clip((xs - 24) / 39, 0, 1)
    half = np.where(xs >= 24, 5.2 * np.maximum(0, np.sin(np.clip(t, 0, 1) * math.pi)) ** 0.8 * (1 - t * 0.25), 0)
    blade = (np.abs(ys - cy) < half) & (xs >= 24)
    grip = (xs >= 6) & (xs < 24) & (np.abs(ys - cy) < 1.8)
    ring_ = disc(w, h, 4, cy, 3.2)
    ringm = (ring_ < 0) & (ring_ > -1.4)
    guard = (xs >= 22) & (xs < 25) & (np.abs(ys - cy) < 3.2)
    rgb = fill(w, h, "#6f7378")
    rgb = np.where(blade[..., None], shade(fill(w, h, "#9aa0a6"), np.clip((cy - ys) / 6, -1, 1) * 0.35), rgb)
    rgb = np.where(((np.abs(ys - cy) < 0.6) & blade)[..., None], shade(fill(w, h, "#c9ced3"), 0), rgb)
    wrap = grip & (((xs.astype(int)) % 3) == 0)
    rgb = np.where(grip[..., None], fill(w, h, "#2b2a2e"), rgb)
    rgb = np.where(wrap[..., None], fill(w, h, "#4a4650"), rgb)
    rgb = np.where(guard[..., None], fill(w, h, "#3b3d42"), rgb)
    rgb = np.where(ringm[..., None], fill(w, h, "#5d6066"), rgb)
    cov = (blade | grip | ringm | guard).astype(np.float32)
    a.put(0, 96, rgb, cov * 255)


def brush(a):
    w, h = 80, 12
    ys, xs = np.mgrid[0:h, 0:w].astype(np.float32)
    cy = 5.5
    handle = (xs >= 18) & (np.abs(ys - cy) < 1.6)
    ferrule = (xs >= 14) & (xs < 18) & (np.abs(ys - cy) < 2.2)
    t = np.clip((14 - xs) / 14, 0, 1)
    tip = (xs < 14) & (np.abs(ys - cy) < 3.2 * np.sqrt(1 - t) * (0.3 + 0.7 * (1 - t ** 3)))
    rgb = shade(wood(w, h, "#8a5a2b", 61, rings=0.3), 0)
    rgb = np.where(ferrule[..., None], fill(w, h, "#b08d3c"), rgb)
    rgb = np.where(tip[..., None], shade(fill(w, h, "#1b1410"), (xs / 14) * 0.25), rgb)
    rgb = np.where(((xs >= w - 3) & handle)[..., None], fill(w, h, "#2a1a10"), rgb)
    cov = (handle | ferrule | tip).astype(np.float32)
    a.put(64, 96, rgb, cov * 255)


def inkstone(a):
    w = h = 40
    ys, xs = np.mgrid[0:h, 0:w].astype(np.float32)
    body = (np.abs(xs - 19.5) < 17) & (np.abs(ys - 19.5) < 18)
    cut = edge_dist(w, h) < 3
    corners = (np.hypot(np.minimum(xs, w - 1 - xs) - 5, np.minimum(ys, h - 1 - ys) - 5) > 5) & \
              (np.minimum(xs, w - 1 - xs) < 5) & (np.minimum(ys, h - 1 - ys) < 5)
    body = body & ~corners
    rgb = shade(fill(w, h, "#2f3134"), (periodic_noise(w, h, 5, 81) - 0.5) * 0.3)
    well = (np.hypot((xs - 19.5) / 12, (ys - 25) / 9) < 1)
    rgb = np.where(well[..., None], shade(fill(w, h, "#08070a"), np.clip((ys - 20) / 12, 0, 1) * 0.15), rgb)
    shine = (np.hypot(xs - 15, ys - 21) < 2.2)
    rgb = np.where((shine & well)[..., None], fill(w, h, "#4c4f56"), rgb)
    rgb = np.where((cut & body)[..., None], shade(rgb, 0.12), rgb)
    a.put(144, 96, rgb, body * 255)


def scrolls(a):
    w, h = 64, 32
    rgb = np.zeros((h, w, 3), np.float32)
    cov = np.zeros((h, w), np.float32)
    ys, xs = np.mgrid[0:h, 0:w].astype(np.float32)
    rolls = [(4, 22, 58, 5.5, "#cdb588"), (8, 13, 52, 5, "#c2a774"), (14, 5, 44, 4.5, "#d8c49b")]
    for (x0, cy, length, r, col) in rolls:
        body = (xs >= x0) & (xs < x0 + length) & (np.abs(ys - cy) < r)
        light = np.clip((cy - ys) / r, -1, 1)
        rr = shade(fill(w, h, col), light * 0.25)
        band = body & (np.abs(xs - (x0 + length * 0.5)) < 2)
        rr = np.where(band[..., None], fill(w, h, "#8e2a20"), rr)
        end = (np.hypot((xs - (x0 + length)) / 2.2, (ys - cy) / r) < 1)
        rr = np.where(end[..., None], shade(fill(w, h, "#a68a5a"), -0.2), rr)
        core = (np.hypot((xs - (x0 + length)) / 0.9, (ys - cy) / (r * 0.35)) < 1)
        rr = np.where(core[..., None], fill(w, h, "#3a2a18"), rr)
        m = body | end
        rgb = np.where(m[..., None], rr, rgb)
        cov = np.maximum(cov, m)
    a.put(184, 96, rgb, cov * 255)


def candle(a):
    w, h = 16, 40
    ys, xs = np.mgrid[0:h, 0:w].astype(np.float32)
    body = (np.abs(xs - 7.5) < 5) & (ys > 6)
    drip = (np.abs(xs - 3) < 1.2) & (ys > 6) & (ys < 14)
    rgb = shade(fill(w, h, "#efe2c8"), np.clip((7.5 - xs) / 6, -1, 1) * 0.2)
    wick = (np.abs(xs - 7.5) < 0.6) & (ys > 2) & (ys <= 6)
    rgb = np.where(wick[..., None], fill(w, h, "#1a1410"), rgb)
    cov = body | drip | wick
    a.put(0, 136, rgb, cov * 255)
    fw, fh = 12, 16
    ys, xs = np.mgrid[0:fh, 0:fw].astype(np.float32)
    t = ys / (fh - 1)
    half = 4.6 * np.sin(np.clip(t, 0, 1) * math.pi * 0.95) ** 1.4
    flame = np.abs(xs - 5.5) < half
    col = np.where((np.abs(xs - 5.5) < half * 0.45)[..., None], fill(fw, fh, "#fff6c8"), fill(fw, fh, "#ffb43c"))
    a.put(16, 136, col, flame * np.clip(t * 1.6, 0.2, 1) * 255)


def compass(a):
    w = h = 48
    ys, xs = np.mgrid[0:h, 0:w].astype(np.float32)
    c = 23.5
    dx, dy = xs - c, ys - c
    r = np.hypot(dx, dy)
    ang = np.arctan2(dy, dx)
    star = np.zeros((h, w), bool)
    for k, ln in ((0, 22), (1, 13), (2, 22), (3, 13), (4, 22), (5, 13), (6, 22), (7, 13)):
        a0 = k * math.pi / 4 - math.pi / 2
        da = np.abs((ang - a0 + math.pi) % math.tau - math.pi)
        star |= (r < ln) & (da < (1 - r / ln) * 0.32 + 0.02)
    circle = np.abs(r - 15) < 0.7
    circle2 = np.abs(r - 17) < 0.5
    alpha = (star * 220 + circle * 170 + circle2 * 120).clip(0, 230)
    a.put(48, 136, fill(w, h, INK), alpha)


def ink_stain(a):
    w = h = 64
    ys, xs = np.mgrid[0:h, 0:w].astype(np.float32)
    r = np.hypot(xs - 31.5, ys - 31.5)
    n = periodic_noise(w, h, 9, 91)
    blob = r < 14 + (n - 0.5) * 14
    drops = np.zeros((h, w), bool)
    rr = rng(92)
    for _ in range(14):
        ang = rr.rand() * math.tau
        dist = 16 + rr.rand() * 13
        size = 0.8 + rr.rand() * 2.4
        drops |= np.hypot(xs - (31.5 + math.cos(ang) * dist), ys - (31.5 + math.sin(ang) * dist)) < size
    alpha = blob * (120 + n * 60) + drops * 140
    a.put(96, 136, fill(w, h, "#1a120c"), alpha.clip(0, 200))


def small_bits(a):
    # brush line and tally (white alpha, tinted in game)
    a.put(96, 32, fill(96, 10, "#ffffff"), brush_stroke(96, 10, 101, taper=0.18, dry=0.2))
    t = np.zeros((12, 6), np.float32)
    ys, xs = np.mgrid[0:12, 0:6].astype(np.float32)
    t = (np.abs(xs - 2.5 - (ys - 6) * 0.12) < 1.1 - np.abs(ys - 6) / 14) & (ys > 0) & (ys < 11)
    a.put(96, 44, fill(6, 12, "#ffffff"), t * 255)
    # pin
    w = h = 12
    dd = disc(w, h, 5.5, 4.5, 3.6)
    ys, xs = np.mgrid[0:h, 0:w].astype(np.float32)
    needle = (np.abs(xs - 5.5) < 0.6) & (ys > 6) & (ys < 11)
    rgb = shade(fill(w, h, "#b3241b"), np.clip((4.5 - ys + 5.5 - xs) / 8, -1, 1) * 0.35)
    rgb = np.where(needle[..., None], fill(w, h, "#8a8f96"), rgb)
    a.put(104, 44, rgb, ((dd < 0) | needle) * 255)
    # brass tack
    w = h = 16
    dd = disc(w, h, 7.5, 7.5, 5.5)
    ys, xs = np.mgrid[0:h, 0:w].astype(np.float32)
    rgb = shade(fill(w, h, "#b08d3c"), np.clip((7.5 - ys + 7.5 - xs) / 10, -1, 1) * 0.4)
    rgb = np.where((np.abs(dd) < 0.8)[..., None], shade(rgb, -0.35), rgb)
    a.put(120, 44, rgb, (dd < 0.5) * 255)


def atlas():
    a = Atlas()
    parchment(a)
    hanko(a)
    wax(a, 160, "#9e1f17", 61, False)
    wax(a, 184, "#6d6a66", 62, True)
    token(a, 0, "#6b4a2b", 63)
    token(a, 16, "#86603a", 64, edge_light=0.35)
    token(a, 32, "#8e231b", 65, edge_light=0.3)
    small_bits(a)
    kunai(a)
    brush(a)
    inkstone(a)
    scrolls(a)
    candle(a)
    compass(a)
    ink_stain(a)
    a.save(os.path.join(OUT, "atlas.png"))


def lights():
    w = h = 128
    ys, xs = np.mgrid[0:h, 0:w].astype(np.float32)
    r = np.hypot(xs - 63.5, ys - 63.5) / 63.5
    save(fill(w, h, "#ffffff"), (np.clip(1 - r, 0, 1) ** 2.2) * 255, os.path.join(OUT, "light.png"))
    ex = np.abs(xs - 63.5) / 63.5
    ey = np.abs(ys - 63.5) / 63.5
    v = np.clip((np.maximum(ex, ey) ** 3 * 0.6 + np.hypot(ex, ey) ** 2.5 * 0.45), 0, 1)
    save(fill(w, h, "#000000"), v * 235, os.path.join(OUT, "vignette.png"))


def main():
    lights()
    desk()
    map_art()
    atlas()
    print("wrote", OUT)


if __name__ == "__main__":
    main()
