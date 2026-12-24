#!/usr/bin/env python3
"""The Sharingan and the Byakugan for somebody who plays with their own account's skin: eyes painted where Minecraft's faces
have them (a character made in the creator has a painted face of its own, com.noirm.creator.FacePaint).

    python3 tools/skingen/account_eyes.py      writes textures/entity/{sharingan,byakugan}_eyes_round.png

gen_sage.py takes the lids from here.
"""
import math
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
import anatomy as A  # noqa: E402
from hdskin import *  # noqa: E402,F401,F403

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
ENTITY_DIR = os.path.join(ROOT, "src/main/resources/assets/noirm/textures/entity")
LASH = hx("#0e090b")


def head_front(part, fn):
    paint(part, "head", lambda f: fn(f) if f.name == "front" else None, light=False)


def lid_points(cx, s, which, n=32, x0=None, x1=None):
    """Points along the upper or lower lid, from the inner corner to the outer corner."""
    xin, xout = A.corner_xs(cx, s)
    xs = np.linspace(xin if x0 is None else x0, xout if x1 is None else x1, n)
    top, bottom = A.lid_curves(xs, cx, s)
    ys = top if which == "top" else bottom
    return list(zip(xs, ys))


def upper_lid(f, cx, s):
    """The upper lid line: heavy, thicker towards the outer corner, then a flick out and down. It
    overlaps the top of the opening, so it cuts across the iris."""
    dirx = -1 if cx < 4 else 1
    up = lid_points(cx, s, "top", n=40)
    lid = A.crisp(stroke(f, [(x, y - s["lash"] * 0.3) for x, y in up], s["lash"] * 0.4, s["lash"]))
    # (the old flick past the outer corner is gone: the owner's rule, nothing black runs past the eye)
    return lid


def visible_iris(f, cx, s):
    """The iris pixels you can see: inside the opening and not under the upper lid's line."""
    ix, iy = A.iris_centre(cx, s)
    rx, ry = A.iris_radii(s)
    return A.crisp(ell(f, ix, iy, rx, ry)) * A.eye_inside(f, cx, s) * (1 - upper_lid(f, cx, s))


DOJUTSU_RED = hx("#c8121c")
DOJUTSU_RED_LIGHT = hx("#ec3a36")
DOJUTSU_RED_DARK = hx("#7a0a10")
DOJUTSU_RING = hx("#3a0508")
DOJUTSU_BLACK = hx("#0c0204")


def _dot(f, x, y):
    """One HD pixel's worth (a quarter model pixel) centred at (x, y): the Sharingan's marks are
    designed in quarter pixels around the iris centre, which sits on a pixel centre."""
    q = 0.125
    return A.crisp(box_cov(f, x - q, y - q, x + q, y + q))


def _sharingan_pixels(f, style, xs):
    """The Sharingan's pixels on a head front face for the eyes at x positions xs: (rgb, alpha)."""
    s = A.EYE_SHAPES[style]
    q = 0.25
    rgb = np.zeros(f.X.shape + (3,), np.float32)
    a = f.zeros()
    for cx in xs:
        vis = visible_iris(f, cx, s)
        ix, iy = A.iris_centre(cx, s)
        rx, ry = A.iris_radii(s)
        top, _ = A.lid_curves(f.X, cx, s)
        d = ell_d(f, ix, iy, rx, ry)
        v = (f.Y - iy) / ry
        col = rgb_of(DOJUTSU_RED, f.X.shape).copy()
        col = np.where((v > 0.15)[..., None], np.array(DOJUTSU_RED_LIGHT, np.float32), col)
        col = np.where((f.Y - top < 0.3)[..., None], np.array(DOJUTSU_RED_DARK, np.float32), col)
        col = np.where(((d > 0.8) & (v > 0.3))[..., None], np.array(DOJUTSU_RING, np.float32), col)
        # the pupil, and three tomoe around it (one above, two below: a turning pinwheel)
        marks = _dot(f, ix, iy)
        for dx, dy in ((0, -1), (-1, 1), (1, 1)):
            marks = np.maximum(marks, _dot(f, ix + dx * q, iy + dy * q))
        col = np.where((marks > 0)[..., None], np.array(DOJUTSU_BLACK, np.float32), col)
        shine = _dot(f, ix - q, iy - q)
        col = np.where((shine > 0)[..., None], np.array((255, 214, 206), np.float32), col)
        rgb = np.where((vis > 0)[..., None], col, rgb)
        a = np.maximum(a, vis)
    return rgb, a


def part_sharingan_eyes(style):
    """The Sharingan over one eye style (client/SharinganEyesLayer draws it opaque and full-bright
    over the head): a red iris that fits that style's opening exactly (the lid still cuts across
    it), a dark ring, a lighter lower half, a black pupil with three tomoe around it and a small
    highlight. Only the iris pixels you can see are drawn."""
    p = Part(tint=False)
    head_front(p, lambda f: _sharingan_pixels(f, style, A.EYE_XS))
    return p


def part_byakugan_eyes(style):
    """The Byakugan over one eye style (drawn additively at full brightness): the iris glows pale
    inside that style's opening, and thin veins bulge from around the eye to the temple and cheek."""
    s = A.EYE_SHAPES[style]
    p = Part(tint=False)
    pale = hx("#e9e4f6")

    def fn(f):
        rgb = rgb_of(pale, f.X.shape).copy()
        a = f.zeros()
        for cx in A.EYE_XS:
            sgn = -1 if cx < 4 else 1
            disc = visible_iris(f, cx, s)
            a = np.maximum(a, disc * 0.6)
            # (drawn additively at full brightness, so the veins are a dim violet, thin and few)
            veins = f.zeros()
            for ang in (-0.6, 0.0, 0.6, 2.6):
                ang_o = ang if sgn > 0 else math.pi - ang
                x0, y0 = cx + 1.45 * math.cos(ang_o), A.EYE_Y + 0.8 * math.sin(ang_o)
                x1, y1 = cx + 1.9 * math.cos(ang_o + 0.2 * sgn), A.EYE_Y + 1.25 * math.sin(ang_o + 0.2 * sgn)
                x2, y2 = cx + 2.3 * math.cos(ang_o - 0.15 * sgn), A.EYE_Y + 1.5 * math.sin(ang_o - 0.15 * sgn)
                veins = np.maximum(veins, stroke(f, [(x0, y0), (x1, y1), (x2, y2)], 0.08, 0.02))
            veins = veins * (1 - A.eye_inside(f, cx, s))
            a = np.maximum(a, veins * 0.6)
            rgb = np.where((veins > disc)[..., None], np.array(hx("#4e4866"), np.float32), rgb)
        return rgb, a
    head_front(p, fn)
    return p


def main():
    part_sharingan_eyes("round").save(os.path.join(ENTITY_DIR, "sharingan_eyes_round.png"))
    part_byakugan_eyes("round").save(os.path.join(ENTITY_DIR, "byakugan_eyes_round.png"))
    print("wrote the account skin's eyes")


if __name__ == "__main__":
    main()
