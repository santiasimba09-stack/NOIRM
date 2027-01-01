#!/usr/bin/env python3
"""Paints every part a person's skin is stacked from: head and body, underwear, wraps, scars, marks, paint, tattoos, beards,
earrings, glasses and the clothes ninja wear, in the look of docs/ART_STYLE.md ("People"). Steve's boxes stay untouched: a jaw,
a chest, a fold is only a flat shape with a hard edge. Eyes, brows, nose and mouth are not here: the game paints those itself
(com.noirm.creator.FacePaint), because they move.

    python3 tools/skingen/gen_look.py              all parts, into textures/entity/look/
    python3 tools/skingen/gen_look.py scar_ beard_ only parts whose name starts so

Which part goes on whom, in what colour and order: com.noirm.creator.LookLayers.
"""
import math
import sys

import numpy as np

from look_kit import DARK, INK, LINE, OUT, SHADE, SKIN, Part

PARTS = {}


def part(name, raw=False):
    def add(fn):
        PARTS[name] = (fn, raw)
        return fn
    return add


def both(fn):
    """Runs fn(m) for a shape and its mirror on the front of the head: m(x)."""
    fn(lambda x: x)
    fn(lambda x: 8 - x)


# ------------------------------------------------------------------ the head

JAWS = {  # how deep the shade cuts in at the cheek, the jaw's corner and the chin
    "soft": (.30, .75, 1.45, 7.55), "square": (.16, .34, .95, 7.75), "sharp": (.45, 1.15, 2.35, 7.25), "round": (.34, .62, 1.10, 7.78),
    "long": (.62, 1.00, 1.75, 7.70), "heart": (.20, 1.35, 2.75, 7.15)}


def jaw(name):
    cheek, corner, chin, low = JAWS[name]

    def head(p):
        f = p.side("head", "front")
        f.fill(SKIN)
        for left in (0, 1):                                   # their left side lies a little deeper in the shade
            m = (lambda x: 8 - x) if left else (lambda x: x)
            e = .30 if left else 0
            f.poly([(m(0), 4.9), (m(cheek + e), 5.8), (m(corner + e), 6.65), (m(chin + e), 7.4), (m(chin + 1.3), 8), (m(0), 8)], SHADE)
            f.poly([(m(0), 6.5), (m(corner * .55), 7.2), (m(chin * .85), low), (m(chin + .3), 8), (m(0), 8)], 2.7)
        if name == "square":
            f.poly([(3.3, 7.72), (4.7, 7.72), (4.5, 7.9), (3.5, 7.9)], SHADE)
        if name == "long":
            for m in (lambda x: x, lambda x: 8 - x):
                f.stroke([(m(1.0), 5.5), (m(1.7), 6.0), (m(1.9), 6.8)], .04, .04, SHADE, .22)
        f.done()
        for side in ("right", "left"):
            q = p.side("head", side)
            x = q.f
            q.fill(SKIN)
            back = 5.4 if name in ("square", "round") else 4.7
            q.poly([(x(0), 5.1), (x(1.5), 6.1), (x(3.1), 5.9), (x(back), 4.8), (x(8), 4.3), (x(8), 8), (x(0), 8)], 1.85)
            q.poly([(x(0), 7.0 if name != "square" else 7.4), (x(2.2), 7.55), (x(4.2), 6.9), (x(8), 6.1), (x(8), 8), (x(0), 8)], 2.6)
            # the ear: drawn, not built
            q.poly([(x(3.1), 3.6), (x(3.5), 3.1), (x(4.5), 3.1), (x(4.8), 4.0), (x(4.3), 4.9), (x(3.8), 5.5), (x(3.3), 5.0)], SKIN)
            q.stroke([(x(3.15), 3.7), (x(3.6), 3.1), (x(4.5), 3.2), (x(4.72), 4.1), (x(4.2), 5.0), (x(3.75), 5.5)], .06, .06, LINE, .15)
            q.poly([(x(3.5), 3.7), (x(4.2), 3.6), (x(4.1), 4.5), (x(3.7), 4.9)], DARK)
            q.done()
        q = p.side("head", "back")
        q.fill(SHADE)
        q.poly([(0, 6.6), (2.6, 6.9), (4, 6.6), (5.4, 6.9), (8, 6.6), (8, 8), (0, 8)], 2.8)
        q.done()
        q = p.side("head", "top")
        q.fill(SKIN)
        q.done()
        q = p.side("head", "bottom")
        q.fill(DARK)
        q.done()
    return head


for j in JAWS:
    part("head_" + j)(jaw(j))


# ------------------------------------------------------------------ the body, soft (0) to ripped (3)

def body(woman, level):
    def paint(p):
        f = p.side("body", "front")
        f.fill(SKIN)
        s = .82 if woman else 0
        f.poly([(2.2, 0), (5.8, 0), (5.0, .9), (4, 1.25), (3.0, .9)], 2.6)                     # the head's shadow on the neck
        f.poly([(8, 0), (6.9, 1.6), (7.25 - s * .3, 3.6), (6.5 - s, 6.2), (6.9 - s * .4, 8), (6.4, 9.6), (6.7, 12), (8, 12)], SHADE)
        f.poly([(8, 2), (7.5, 4), (7.65 - s * .5, 5.8), (7.25 - s * .5, 7.4), (7.5, 9.5), (7.5, 12), (8, 12)], 2.7)
        if woman:
            f.poly([(0, 4.6), (.75, 5.6), (.95, 6.8), (.55, 8.4), (0, 9)], SHADE)
        else:
            f.poly([(0, 4.4), (.45, 5.6), (.35, 7.2), (.6, 9), (0, 9.4)], SHADE)
        f.stroke([(3.3, 1.35), (2.2, 1.25), (.9, .85)], .10, .03, 2.3, .12)                     # collarbones
        f.stroke([(4.7, 1.35), (5.8, 1.25), (7.1, .85)], .10, .03, 2.5, .12)
        if woman:
            for m in (lambda x: x, lambda x: 8 - x):
                f.poly([(m(.75), 3.5), (m(1.3), 4.35), (m(2.3), 4.75), (m(3.3), 4.45), (m(3.85), 3.7), (m(3.8), 4.4), (m(3.0), 5.05), (m(1.8), 5.1), (m(.9), 4.6)], SHADE)
            f.poly([(3.8, 2.4), (4.25, 2.4), (4.15, 4.4), (3.9, 4.3)], SHADE)
        else:
            d = (.0, .10, .22, .30)[level]
            c = (1.6, 2.15, 2.25, 2.4)[level]
            for k, m in enumerate((lambda x: x, lambda x: 8 - x)):
                f.poly([(m(.6), 3.5), (m(1.4), 4.25), (m(2.8), 4.5), (m(3.8), 4.0), (m(3.9), 4.4), (m(2.9), 4.85 + d), (m(1.4), 4.7 + d)], c)
                if level >= 1:
                    f.stroke([(m(1.4), 4.72), (m(2.8), 5.02), (m(3.85), 4.42)], .03, .03, (0, 2.6, 3.0, 3.2)[level], .12)
            if level >= 1:
                f.stroke([(4, 1.9), (4.03, 3.0), (4, 4.2)], .05, .04, SHADE, .14)
        if level >= 1:                                                                          # the belly
            c = (0, 2.0, 2.2, 2.5)[level]
            f.stroke([(4, 5.0), (4.05, 7.6), (4, 9.2)], .10, .04, c, .12)
            if level >= 2 or not woman:
                for y in (6.0, 7.2) + ((8.3,) if level == 3 else ()):
                    for m in (lambda x: x, lambda x: 8 - x):
                        f.stroke([(m(2.45), y - .05), (m(3.0), y + .16), (m(3.8), y + .10)], .03, .06, c - .1 * (level == 1), .14 + .04 * (level == 3))
                for m in (lambda x: x, lambda x: 8 - x):
                    f.stroke([(m(2.15), 5.2), (m(1.95), 6.6), (m(2.2), 8.3), (m(2.9), 9.7)], .03, .03, c - .15, .14)
            if level == 3:
                for m in (lambda x: x, lambda x: 8 - x):
                    for i in range(3):
                        f.stroke([(m(.7), 5.3 + .75 * i), (m(1.3), 5.7 + .75 * i), (m(1.75), 5.55 + .75 * i)], .04, .03, 2.3, .15)
        f.poly([(3.86, 8.0), (4.14, 8.0), (4.08, 8.42), (3.92, 8.42)], 2.9)                      # navel
        f.done()

        b = p.side("body", "back")
        b.fill(SHADE if False else SKIN)
        b.poly([(1.8, 0), (6.2, 0), (5.2, 1.0), (4, 1.3), (2.8, 1.0)], 2.5)
        b.poly([(0, 0), (.8, 1.8), (.45, 4), (1.0 + s, 6.4), (.6, 9), (.8, 12), (0, 12)], SHADE)
        b.poly([(8, 0), (7.3, 1.8), (7.6, 4), (7.0 - s, 6.4), (7.4, 9), (7.2, 12), (8, 12)], 2.4)
        b.stroke([(4, 1.6), (3.95, 5), (4, 9.4)], .04, .08, (1.7, 2.0, 2.2, 2.6)[level], .16)
        for m in (lambda x: x, lambda x: 8 - x):
            b.stroke([(m(1.5), 1.9), (m(2.8), 3.2), (m(2.7), 4.9)], .03, .03, (1.6, 1.9, 2.1, 2.5)[level], .20)
            if level >= 2:
                b.stroke([(m(1.0), 5.0), (m(2.1), 6.4), (m(3.2), 8.6)], .03, .03, 2.0 + .3 * (level - 2), .16)
        b.done()
        for side in ("right", "left"):
            q = p.side("body", side)
            q.fill(SKIN if side == "right" else SHADE)
            x = q.f
            c = 2.0 if side == "right" else 2.7
            q.poly([(x(4), 0), (x(2.9), 2.6), (x(3.2), 5), (x(2.5 - s * .4), 7), (x(3.0), 9.5), (x(3.0), 12), (x(4), 12)], c)
            if level >= 2:
                for i in range(3):
                    q.stroke([(x(.5), 5.0 + .8 * i), (x(1.4), 5.4 + .8 * i), (x(2.4), 5.1 + .8 * i)], .03, .03, c + .1, .15)
            q.done()
        t = p.side("body", "top")
        t.fill(SKIN)
        t.poly([(1.6, 0), (6.4, 0), (6.4, 4), (1.6, 4)], DARK)
        t.done()
        t = p.side("body", "bottom")
        t.fill(DARK)
        t.done()
        for a in ("rarm", "larm"):
            arm(p, a, level, woman)
        for a in ("rleg", "lleg"):
            leg(p, a, level, woman)
    return paint


def arm(p, box, level, woman):
    c = (1.75, 2.35, 2.7, 3.0)[level]

    def paint(q):
        w, g = q.w, q.g
        q.fill(SKIN)
        if q.inner:
            q.fill(SHADE)
            q.poly([(0, 4), (w, 4.6), (w, 12), (0, 12)], 2.7)
        elif q.name in ("front", "back"):
            b = (.75, 1.0, 1.35, 1.6)[level]
            q.poly([(g(0), 2.6), (g(1.1 * b), 4.2), (g(.85 * b), 5.6), (g(1.4 * b), 7.0), (g(1.05 * b), 9.2), (g(.75 * b), 12), (g(0), 12)], SHADE)
            q.poly([(g(0), 3.6), (g(.5 * b), 5), (g(.38 * b), 6.6), (g(.70 * b), 8), (g(.36 * b), 12), (g(0), 12)], 2.7)
            if level >= 1:                                         # under the shoulder, then the arm's own lines
                t = (0, .16, .30, .40)[level]
                q.poly([(g(4), 3.55 - t), (g(2.7), 4.45 - t), (g(1.2), 4.55), (g(2.6), 4.62 + t * .4), (g(4), 3.7 + t)], c)
            if level >= 1:
                q.stroke([(g(3.5), 5.2), (g(3.1), 6.3), (g(2.1), 7.0)], .04, .03, c, .14)
            if level >= 2:
                q.stroke([(g(2.9), 7.4), (g(2.4), 9.0), (g(2.5), 10.3)], .04, .02, c, .11)
                q.stroke([(g(3.5), 7.6), (g(3.2), 9.2)], .02, .02, SHADE, .16)
            if level == 3:
                q.stroke([(g(3.3), 1.2), (g(2.6), 2.4), (g(2.7), 3.6)], .03, .03, 2.2, .14)
                q.stroke([(g(3.2), 8.2), (g(2.9), 9.4), (g(3.2), 10.4)], .02, .02, 2.4, .09)
        else:
            x = q.f
            b = (.7, .9, 1.0, 1.1)[level]
            q.poly([(x(4), 2.8), (x(4 - 1.2 * b), 4.4), (x(4 - .8 * b), 6), (x(4 - 1.6 * b), 7.6), (x(4 - 1.1 * b), 9.6), (x(4 - 1.2 * b), 12), (x(4), 12)], SHADE)
            if level >= 1:
                q.poly([(.5, 3.5), (1.4, 4.7), (2.1, 5.2), (2.7, 4.6), (3.5, 3.5), (2.6, 4.45), (2.05, 4.9), (1.5, 4.45)], c)
            if level >= 2:
                q.stroke([(1.2, 5.6), (1.5, 6.8), (2.4, 7.2)], .04, .03, c, .13)
                q.stroke([(1.4, 7.8), (1.7, 9.4), (1.5, 10.6)], .04, .02, c, .11)
        q.stroke([(.4, 10.9), (2, 11.05), (3.6, 10.9)], .02, .02, 2.8, .08)                       # a hand: knuckles, no fingers
    p.each(box, paint)
    for side, tone in (("top", SKIN), ("bottom", SHADE)):
        q = p.side(box, side)
        q.fill(tone)
        q.done()


def leg(p, box, level, woman):
    c = (1.7, 2.0, 2.4, 2.8)[level]

    def paint(q):
        w, g = q.w, q.g
        q.fill(SKIN)
        if q.inner:
            q.fill(1.8)
            q.poly([(0, 5), (w, 5.4), (w, 12), (0, 12)], 2.2)
        elif q.name == "front":
            q.poly([(g(0), 0), (g(.8), 1.5), (g(.5), 4), (g(.7), 5.4), (g(.4), 7), (g(.7), 9), (g(.4), 11), (g(0), 11.2)], 1.75)
            q.poly([(1.0, 5.35), (1.5, 5.75), (2.5, 5.75), (3.0, 5.35), (2.8, 6.0), (2.0, 6.25), (1.2, 6.0)], (1.7, 2.0, 2.1, 2.3)[level])   # knee
            if level >= 2:
                q.stroke([(g(3.3), .8), (g(2.7), 2.8), (g(2.9), 4.6)], .03, .03, c, .14)
                q.stroke([(g(1.4), 2.6), (g(1.7), 4.2), (g(2.3), 4.9)], .03, .03, c, .14)
                q.stroke([(g(3.0), 7.0), (g(3.2), 8.6), (g(2.7), 10.2)], .03, .03, c - .2, .13)
        elif q.name == "back":
            q.fill(1.5)
            q.poly([(g(0), 0), (g(.9), 2), (g(.6), 5), (g(1.0), 8), (g(.5), 11), (g(0), 11)], 2.1)
            q.stroke([(.8, 5.5), (2, 5.7), (3.2, 5.5)], .03, .03, 2.7, .14)
            if level >= 1:
                q.poly([(1.0, 8.6), (2.0, 9.4), (3.0, 8.6), (2.7, 9.6), (2.0, 10.0), (1.3, 9.6)], 2.0 + .3 * level)
        else:
            x = q.f
            q.poly([(x(4), 0), (x(2.7), 2.5), (x(3.0), 5.4), (x(2.4), 8), (x(3.0), 11), (x(4), 11)], SHADE)
            if level >= 2:
                q.stroke([(x(1.5), .8), (x(1.9), 3), (x(1.4), 5)], .03, .03, c, .14)
                q.stroke([(x(1.4), 6.8), (x(2.0), 8.4), (x(1.7), 10)], .03, .03, c, .13)
        # the foot: an ankle, toes without gaps
        q.stroke([(0, 10.25), (w / 2, 10.4), (w, 10.25)], .02, .02, 2.2, .11)
        if q.name == "front":
            for x in (1.05, 1.75, 2.45, 3.1):
                q.rect(x, 11.15, .08, .62, DARK)
        q.rect(0, 11.76, w, .24, DARK)
    p.each(box, paint)
    for side, tone in (("top", SHADE), ("bottom", DARK)):
        q = p.side(box, side)
        q.fill(tone)
        q.done()


for level in range(4):
    part("body_m%d" % level)(body(False, level))
    part("body_f%d" % level)(body(True, level))


@part("nails_hands")
def _(p):
    for box in ("rarm", "larm"):
        def paint(q):
            for x in ((.55, 1.35, 2.15, 2.95) if not q.flat else (.6, 1.45, 2.3, 3.1)):
                q.rect(x, 11.35, .42, .5, 1.2)
                q.rect(x, 11.35, .14, .5, 0.3)
        p.each(box, paint, ("front", "right", "left"))


@part("nails_feet")
def _(p):
    for box in ("rleg", "lleg"):
        def paint(q):
            for x in (.45, 1.25, 1.95, 2.65, 3.3):
                q.rect(x, 11.3, .42, .36, 1.2)
        p.each(box, paint, ("front",))


# ------------------------------------------------------------------ cloth

def crease(q, pts, c=SHADE, w=.2):
    q.stroke(pts, .03, .03, c, w)


def waistband(q, y, h, line=True):
    q.rect(0, y, q.w, h, 1.0)
    q.rect(0, y, q.w, .13, 0.2)
    q.rect(0, y + h, q.w, .16, 3.2)


def shorts(top, hem, loose=.0, band=1.0):
    """Boxers, briefs, shorts: cloth from `top` on the body to `hem` on the legs."""
    def paint(p):
        def hips(q):
            q.poly([(0, top), (q.w, top), (q.w, 12), (0, 12)], SKIN)
            if q.name == "front":
                q.poly([(8, top), (7.0, 10), (7.3, 12), (8, 12)], SHADE)
                crease(q, [(1.2, 9.8), (1.9, 11), (3.0, 11.9)])
                crease(q, [(6.6, 9.8), (6.0, 11), (5.0, 11.9)])
                q.stroke([(4.25, top + band), (4.35, 10.9), (3.9, 11.9)], .06, .06, DARK, .10)
                crease(q, [(1.0, 9.7), (.9, 11.4)], 0.4, .16)
            elif q.name == "back":
                q.stroke([(4, top + band), (4, 12)], .06, .06, DARK, .10)
                crease(q, [(1.2, 11.2), (2.4, 11.7), (3.6, 11.5)])
                crease(q, [(6.8, 11.2), (5.6, 11.7), (4.4, 11.5)])
            else:
                q.fill(SHADE) if False else q.poly([(q.f(2.6), top), (q.f(4), top), (q.f(4), 12), (q.f(2.9), 12)], SHADE)
            if band:
                waistband(q, top, band)
        p.each("body", hips)

        def thigh(q):
            if hem <= 0:
                return
            g = q.g
            q.poly([(0, 0), (q.w, 0), (q.w, hem), (q.w * .5, hem + .16), (0, hem)], SHADE if q.inner else SKIN)
            if q.name in ("front", "back"):
                q.poly([(g(0), 0), (g(.7), 1.0), (g(.4), hem * .7), (g(.55), hem), (g(0), hem)], SHADE)
                crease(q, [(g(1.0), .3), (g(1.5), hem * .5), (g(1.2), hem * .9)])
                crease(q, [(g(3.3), .4), (g(3.0), hem * .55)], 0.4, .16)
            elif q.outer:
                crease(q, [(1.2, .4), (1.6, hem * .5), (1.3, hem * .9)])
                q.stroke([(2.6, 0), (2.6, hem)], .05, .05, DARK, .08)
            q.stroke([(0, hem - .32), (q.w * .5, hem - .16), (q.w, hem - .32)], .08, .08, 2.6, .10)
            q.stroke([(0, hem), (q.w * .5, hem + .14), (q.w, hem)], .10, .10, 3.2, .12)
        for box in ("rleg", "lleg"):
            p.each(box, thigh)
            q = p.side(box, "top")
            q.fill(SHADE)
            q.done()
        q = p.side("body", "bottom")
        q.fill(DARK)
        q.done()
    return paint


part("under_boxers")(shorts(8.7, 4.6))
part("under_shorts")(shorts(8.9, 3.0, band=.8))


@part("under_briefs")
def _(p):
    shorts(9.0, 0, band=.7)(p)
    for box in ("rleg", "lleg"):
        def cut(q):
            g = q.g
            if q.name in ("front", "back"):
                q.poly([(g(0), 0), (g(4), 0), (g(4), .12), (g(1.6), .7), (g(0), 1.5)], SKIN)
                q.stroke([(g(4), .14), (g(1.6), .72), (g(0), 1.52)], .10, .10, 3.0, .12)
            elif q.inner:
                q.rect(0, 0, q.w, 1.4, SHADE)
        p.each(box, cut)


@part("under_fundoshi")
def _(p):
    def hips(q):
        q.rect(0, 9.0, q.w, 1.15, SKIN)
        q.stroke([(0, 9.35), (q.w / 2, 9.55), (q.w, 9.3)], .06, .06, SHADE, .14)
        q.rect(0, 10.12, q.w, .15, 3.0)
        if q.name == "front":
            q.poly([(2.7, 9.6), (5.3, 9.6), (5.0, 12), (3.0, 12)], SKIN)
            crease(q, [(3.4, 10.2), (3.6, 11.9)])
            crease(q, [(4.6, 10.2), (4.4, 11.9)])
        elif q.name == "back":
            q.poly([(3.4, 9.6), (4.6, 9.6), (4.3, 12), (3.7, 12)], SHADE)
            q.poly([(3.2, 8.7), (4.8, 8.7), (4.9, 9.9), (3.1, 9.9)], 0.6)
    p.each("body", hips)
    for box in ("rleg", "lleg"):
        def flap(q):
            g = q.g
            q.poly([(g(0), 0), (g(1.25), 0), (g(1.0), 3.0), (g(0), 3.2)], SKIN)
            q.stroke([(g(1.22), 0), (g(.98), 3.0), (g(0), 3.2)], .08, .08, 2.8, .10)
            crease(q, [(g(.5), .2), (g(.6), 2.6)])
        p.each(box, flap, ("front",))


def bandage(q, y0, y1, seed=0, step=.72, slope=.5, edge=True, clip=None):
    """Cloth strips wound around: every strip a light band over the shadow of the one below."""
    w = q.w
    m = q.mask([(0, y0), (w, y0), (w, y1), (0, y1)])
    if clip is not None:
        m = np.minimum(m, clip)
    q.poly([(0, y0), (w, y0), (w, y1), (0, y1)], SKIN, m)
    rng = np.random.default_rng(seed + int(q.u))
    y, i = y0 - slope, 0
    while y < y1 + slope:
        a = y + rng.uniform(-.08, .08)
        b = y + slope * (.8 if i % 2 else -.55) + rng.uniform(-.08, .08)
        mid = (a + b) / 2
        q.stroke([(-.1, a), (w / 2, mid + .06), (w + .1, b)], .13, .13, 2.7, .15, m)
        q.stroke([(-.1, a + .19), (w / 2, mid + .25), (w + .1, b + .19)], .13, .13, 0.25, .17, m)
        y += step
        i += 1
    if edge:
        q.poly([(0, y0), (w, y0), (w, y0 + .12), (0, y0 + .12)], 3.1, m)
        q.poly([(0, y1 - .14), (w, y1 - .14), (w, y1), (0, y1)], 2.4, m)


def torn_tail(q, x, y, length, lean=.4):
    q.poly([(x, y), (x + .75, y), (x + .75 + lean, y + length * .8), (x + .45 + lean, y + length * .7), (x + .30 + lean, y + length), (x + lean * .6, y + length * .75)], SKIN)
    q.stroke([(x + .1, y), (x + lean * .6 + .05, y + length * .75)], .08, .05, 2.6, .10)
    q.stroke([(x + .5, y + .1), (x + .5 + lean, y + length * .6)], .04, .04, SHADE, .12)


WRAPS = {"arms": (("rarm", "larm"), 6.0, 10.7), "legs": (("rleg", "lleg"), 6.8, 11.1), "chest": (("body",), 2.4, 8.4), "face": (("head",), 5.3, 8.0)}


def wrap(where, style):
    boxes, y0, y1 = WRAPS[where]

    def paint(p):
        for n, box in enumerate(boxes):
            def one(q):
                seed = 7 * n + len(where)
                if where == "chest" and q.name == "front":
                    top = y0
                    clip = q.mask([(0, top), (8, top), (8, y1), (0, y1)])
                else:
                    clip = None
                if style == "clean":
                    bandage(q, y0, y1, seed, .78, .28, clip=clip)
                elif style == "loose":
                    bandage(q, y0 + (.8 if where != "face" else 0), y1, seed, .95, .9, clip=clip)
                    if q.name == ("front" if where in ("chest", "face") else "right"):
                        torn_tail(q, 1.2, y1 - (1.6 if where != "face" else 1.2), 1.6 if where != "face" else 1.1, .5)
                elif style == "crossed":
                    m = q.mask([(0, y0), (q.w, y0), (q.w, y1), (0, y1)])
                    tall = q.w * .95
                    y = y0 - tall
                    while y < y1 + tall:
                        for a, b in ((y, y + tall), (y + tall, y)):
                            q.stroke([(-.1, a), (q.w / 2, (a + b) / 2), (q.w + .1, b)], .62, .62, 2.6, .62, m)
                            q.stroke([(-.1, a), (q.w / 2, (a + b) / 2), (q.w + .1, b)], .46, .46, SKIN, .46, m)
                            q.stroke([(-.1, a - .1), (q.w / 2, (a + b) / 2 - .1), (q.w + .1, b - .1)], .12, .12, 0.3, .12, m)
                        y += tall
                    for y in (y0, y1 - .5):
                        q.rect(0, y, q.w, .5, SKIN)
                        q.rect(0, y + .40, q.w, .12, 2.7)
                else:                                                        # torn: gaps where the skin shows
                    m = np.full(q.im.size[::-1], 255, np.uint8)
                    rng = np.random.default_rng(seed + int(q.u))
                    for _ in range(3):
                        x, y = rng.uniform(.4, q.w - .8), rng.uniform(y0 + .6, y1 - 1.0)
                        hole = q.mask([(x, y), (x + .9, y - .2), (x + 1.3, y + .35), (x + .7, y + .6), (x + .2, y + .5)])
                        m = np.minimum(m, 255 - hole)
                    bandage(q, y0, y1, seed, .72, .55, edge=False, clip=m)
                    for x in np.arange(.2, q.w, .9):
                        q.poly([(x, y1 - .2), (x + .4, y1 - .2), (x + .2, y1 + rng.uniform(.2, .7))], 1.6)
            p.each(box, one)
            if where == "face":
                q = p.side("head", "bottom")
                q.fill(SHADE)
                q.done()
    return paint


for where in WRAPS:
    for style in ("clean", "loose", "crossed", "torn"):
        part("wrap_%s_%s" % (where, style))(wrap(where, style))


@part("under_bindings")
def _(p):
    shorts(9.0, 1.6, band=.0)(p)
    p.each("body", lambda q: bandage(q, 9.0, 11.2, 3, .6, .3))


@part("under_bindings_top")
def _(p):
    """The same strips around a woman's chest: she is never drawn without a top."""
    def chest(q):
        bandage(q, 1.7, 5.5, 8, .62, .3)
        if q.name == "front":
            for m in (lambda x: x, lambda x: 8 - x):
                q.poly([(m(.9), 3.8), (m(2.2), 4.5), (m(3.7), 3.95), (m(3.6), 4.35), (m(2.2), 4.9), (m(1.0), 4.4)], SHADE)
    p.each("body", chest)


@part("under_top")
def _(p):
    def chest(q):
        if q.name == "front":
            q.poly([(1.2, 0), (2.7, 0), (3.1, 1.5), (4, 1.9), (4.9, 1.5), (5.3, 0), (6.8, 0), (8, 1.9), (8, 5.4), (0, 5.4), (0, 1.9)], SKIN)
            q.poly([(8, 1.9), (7.1, 3), (7.4, 5.4), (8, 5.4)], SHADE)
            for m in (lambda x: x, lambda x: 8 - x):
                q.poly([(m(.9), 3.7), (m(2.2), 4.5), (m(3.7), 3.9), (m(3.6), 4.4), (m(2.2), 4.95), (m(1.0), 4.4)], SHADE)
            q.stroke([(2.7, 0), (3.1, 1.5), (4, 1.9), (4.9, 1.5), (5.3, 0)], .10, .10, 0.2, .12)
        elif q.name == "back":
            q.poly([(1.2, 0), (2.7, 0), (3.2, 1.0), (4.8, 1.0), (5.3, 0), (6.8, 0), (8, 1.9), (8, 5.4), (0, 5.4), (0, 1.9)], SKIN)
            crease(q, [(1.6, 2.4), (2.6, 3.4), (2.4, 4.6)])
            crease(q, [(6.4, 2.4), (5.4, 3.4), (5.6, 4.6)])
        else:
            q.rect(0, 2.0, 4, 3.4, SKIN if q.name == "right" else SHADE)
        q.rect(0, 4.85, q.w, .6, 0.8)
        q.rect(0, 5.38, q.w, .16, 3.2)
    p.each("body", chest)
    q = p.side("body", "top")
    q.poly([(1.2, 0), (2.7, 0), (2.7, 4), (1.2, 4)], SKIN)
    q.poly([(5.3, 0), (6.8, 0), (6.8, 4), (5.3, 4)], SKIN)
    q.done()


# ------------------------------------------------------------------ scars: a dark cut with a lit lower edge, no stitches

def cut(q, pts, w=.28):
    q.stroke(pts, .05, .05, 2.75, w)
    q.stroke([(x + .06, y - .09) for x, y in pts], .02, .02, 0.35, w * .38)


def head_scar(name, *lines, w=.24):
    @part("scar_" + name)
    def paint(p):
        q = p.side("head", "front")
        for pts in lines:
            cut(q, pts, w)
        q.done()


head_scar("nose", [(2.0, 5.2), (4.0, 4.95), (6.2, 5.3)])
head_scar("cheek", [(5.3, 5.5), (6.2, 6.0), (7.2, 6.9)])
head_scar("lip", [(4.85, 5.95), (5.05, 6.7), (4.95, 7.5)], w=.2)
head_scar("jaw", [(.4, 6.3), (1.5, 7.1), (2.9, 7.7)])
head_scar("cross", [(5.3, 5.5), (6.2, 6.3), (7.1, 7.2)], [(7.0, 5.6), (6.2, 6.4), (5.4, 7.1)], w=.22)
head_scar("brow", [(6.75, 2.3), (6.45, 3.1), (6.7, 3.9)], w=.24)
head_scar("eye", [(6.6, 2.2), (6.15, 4.2), (6.5, 6.6)], w=.28)
head_scar("claws", *[[(.5 + .62 * i, 4.9 + .1 * i), (.95 + .62 * i, 6.1), (1.25 + .62 * i, 7.3)] for i in range(3)], w=.22)


@part("scar_burn")
def _(p):
    q = p.side("head", "front")
    q.poly([(8, 2.4), (6.9, 2.7), (6.2, 3.3), (6.6, 4.0), (5.5, 5.2), (4.9, 6.0), (5.6, 6.6), (5.9, 7.5), (6.8, 7.7), (8, 7.3)], 2.0)
    q.poly([(8, 3.3), (7.2, 3.6), (7.5, 4.6), (6.4, 5.4), (6.0, 6.2), (6.7, 6.9), (8, 6.6)], 2.6)
    for pts in ([(5.6, 5.6), (6.3, 5.9), (7.4, 5.5)], [(5.9, 6.7), (6.8, 6.4), (7.8, 6.9)], [(6.6, 3.4), (7.1, 4.2), (7.8, 4.3)]):
        q.stroke(pts, .03, .03, 0.6, .13)
    q.done()
    q = p.side("head", "left")
    q.poly([(0, 2.4), (1.3, 3.0), (2.4, 4.3), (2.0, 5.6), (2.8, 6.8), (1.4, 7.4), (0, 7.3)], 2.3)
    q.stroke([(.2, 4.2), (1.1, 5.0), (1.9, 5.0)], .03, .03, 0.8, .13)
    q.done()


def body_scar(name, box, side, *lines, w=.32):
    @part("scar_" + name)
    def paint(p):
        q = p.side(box, side)
        for pts in lines:
            cut(q, pts, w)
        q.done()


body_scar("chest", "body", "front", [(6.9, 1.2), (4.6, 4.2), (1.6, 8.4)], w=.36)
body_scar("back", "body", "back", [(1.2, 2.0), (4.0, 5.4), (6.8, 8.4)], [(6.6, 2.2), (4.0, 5.8), (1.6, 8.2)], w=.34)
body_scar("belly", "body", "front", [(2.2, 6.9), (4.5, 7.4), (6.4, 6.8)])
body_scar("chest_claws", "body", "front", *[[(1.8 + 1.15 * i, 1.8), (2.5 + 1.15 * i, 5), (3.0 + 1.15 * i, 8.2)] for i in range(3)])
body_scar("shoulder", "larm", "front", [(.3, 1.0), (1.9, 2.3), (3.7, 3.0)], w=.34)


@part("scar_arm")
def _(p):
    q = p.side("rarm", "front")
    cut(q, [(.1, 5.2), (1.8, 6.0), (3.6, 6.2)], .30)
    cut(q, [(.6, 7.6), (1.9, 8.1), (3.2, 8.0)], .24)
    q.done()
    q = p.side("rarm", "right")
    cut(q, [(2.2, 4.8), (3.2, 5.0), (4.0, 5.2)], .28)
    q.done()


# ------------------------------------------------------------------ marks on the face

def face(name, raw=False):
    def add(fn):
        @part(name, raw)
        def paint(p):
            q = p.side("head", "front")
            fn(q)
            q.done()
        return fn
    return add


@face("mark_whiskers")
def _(q):
    for m in (lambda x: x, lambda x: 8 - x):
        for i, y in enumerate((5.35, 5.95, 6.55)):
            q.stroke([(m(.25), y - .10 + .06 * i), (m(1.0), y), (m(1.85 - .1 * i), y + .08 - .10 * i)], .15, .02, 3.3, .13)


@face("mark_fangs", True)
def _(q):
    for m in (lambda x: x, lambda x: 8 - x):
        q.poly([(m(.75), 5.35), (m(1.55), 5.35), (m(1.2), 7.25)], "#a8202a")
        q.poly([(m(.75), 5.35), (m(1.0), 5.35), (m(1.12), 6.9)], "#d4454a")


@face("mark_swirls", True)
def _(q):
    for m in (lambda x: x, lambda x: 8 - x):
        t = np.linspace(0, 2.5 * math.pi, 9)
        q.stroke([(m(1.25 + (.10 + .085 * a) * math.cos(a)), 6.05 + (.10 + .085 * a) * math.sin(a)) for a in t], .16, .06, "#a8202a", .18)


@face("mark_tear_lines")
def _(q):
    for m in (lambda x: x, lambda x: 8 - x):
        q.stroke([(m(2.95), 5.2), (m(2.55), 6.1), (m(1.75), 7.0)], .14, .02, 3.0, .15)


@face("mark_diamond", True)
def _(q):
    q.poly([(4, 1.9), (4.42, 2.5), (4, 3.1), (3.58, 2.5)], "#5f2f8e")
    q.poly([(4, 1.9), (4, 3.1), (3.58, 2.5)], "#9a5fd0")


@face("mark_war_paint", True)
def _(q):
    for m in (lambda x: x, lambda x: 8 - x):
        q.poly([(m(0), 5.2), (m(1.9), 5.55), (m(1.7), 5.8), (m(0), 5.75)], "#6a2f8a")
        q.poly([(m(0), 6.1), (m(1.5), 6.3), (m(1.3), 6.55), (m(0), 6.6)], "#6a2f8a")


FRECKLES = [(1.2, 5.55), (1.75, 5.85), (1.0, 6.1), (1.6, 6.3), (2.3, 5.6), (3.2, 5.4), (4.8, 5.35), (6.8, 5.55), (6.25, 5.85), (7.0, 6.1), (6.4, 6.3), (5.7, 5.6)]


@face("mark_freckles")
def _(q):
    for x, y in FRECKLES:
        q.rect(x, y, .13, .13, 2.3)


@face("mark_heavy_freckles")
def _(q):
    rng = np.random.default_rng(77)
    for _ in range(54):
        x, y = rng.uniform(.6, 7.3), rng.uniform(5.0, 6.7)
        if abs(x - 4) < .5 and y > 5.7:
            continue
        s = rng.uniform(.11, .20)
        q.rect(x, y, s, s, rng.uniform(1.9, 2.6))


@face("mark_stripes", True)
def _(q):
    for m in (lambda x: x, lambda x: 8 - x):
        q.poly([(m(.35), 5.0), (m(.75), 5.0), (m(.78), 7.1), (m(.55), 6.9)], "#2b4c94")
        q.poly([(m(1.1), 5.3), (m(1.4), 5.3), (m(1.35), 6.8), (m(1.18), 6.6)], "#2b4c94")


@face("mark_mole")
def _(q):
    q.ell(5.55, 6.15, .14, .14, 3.6)


@face("mark_birthmark", True)
def _(q):
    q.poly([(.6, 5.4), (1.5, 5.2), (2.3, 5.6), (2.1, 6.1), (2.5, 6.5), (1.6, 6.9), (.9, 6.6), (.4, 6.2)], "#a04a48", soft=150)


@face("mark_blush", True)
def _(q):
    for m in (lambda x: x, lambda x: 8 - x):
        for i in range(3):
            q.stroke([(m(.95 + .42 * i), 5.7), (m(.72 + .42 * i), 6.15)], .08, .08, "#d0565e", .11, soft=215)


@face("mark_snake_eyes", True)
def _(q):
    for m in (lambda x: x, lambda x: 8 - x):
        q.poly([(m(.45), 4.1), (m(1.4), 3.55), (m(3.3), 3.95), (m(3.55), 4.8), (m(3.1), 5.5), (m(2.9), 5.9), (m(2.5), 5.35), (m(1.2), 5.3), (m(.55), 5.0)], "#6a2f8a")
        q.poly([(m(.45), 4.1), (m(1.4), 3.55), (m(2.2), 3.7), (m(1.0), 4.3)], "#9358b6")


# ------------------------------------------------------------------ face paint (tinted by the paint colour)

@face("paint_eye_band")
def _(q):
    q.poly([(0, 3.7), (1.5, 3.55), (4, 3.75), (6.4, 3.5), (8, 3.7), (8, 5.4), (6.6, 5.55), (4, 5.3), (1.4, 5.55), (0, 5.35)], SKIN)
    q.poly([(4.2, 3.72), (6.4, 3.5), (8, 3.7), (8, 5.4), (6.6, 5.55), (5.6, 5.45), (6.2, 4.6)], SHADE)


@face("paint_cheek_fangs")
def _(q):
    for m in (lambda x: x, lambda x: 8 - x):
        for x, w, y in ((.45, .5, 6.4), (1.15, .7, 7.2), (2.0, .45, 6.3)):
            q.poly([(m(x), 5.45), (m(x + w), 5.45), (m(x + w * .55), y)], SKIN)


@face("paint_jaw_lines")
def _(q):
    for m in (lambda x: x, lambda x: 8 - x):
        q.stroke([(m(.1), 5.9), (m(1.2), 6.9), (m(2.7), 7.9)], .32, .10, SKIN, .30)
        q.stroke([(m(0), 6.7), (m(.8), 7.4), (m(1.6), 8)], .26, .10, SKIN, .22)


@face("paint_chin_stripe")
def _(q):
    q.poly([(3.6, 7.15), (4.4, 7.15), (4.5, 8), (3.5, 8)], SKIN)
    q.rect(4.1, 7.15, .35, .85, SHADE)


@face("paint_forehead_dot")
def _(q):
    q.ell(4, 2.7, .34, .38, SKIN)
    q.ell(4.12, 2.8, .16, .20, SHADE)


@face("paint_crescent")
def _(q):
    a = np.linspace(.12 * math.pi, .88 * math.pi, 14)
    q.poly([(4 + .95 * math.cos(t), 2.2 + .85 * math.sin(t)) for t in a] + [(4 + .80 * math.cos(t), 2.05 + .55 * math.sin(t)) for t in a[::-1]], SKIN)


@face("paint_cheek_bars")
def _(q):
    for m in (lambda x: x, lambda x: 8 - x):
        for i in range(3):
            q.poly([(m(.3), 5.4 + .56 * i), (m(1.9 - .25 * i), 5.5 + .56 * i), (m(1.75 - .25 * i), 5.78 + .56 * i), (m(.3), 5.74 + .56 * i)], SKIN)


@face("paint_tear_trails")
def _(q):
    for m in (lambda x: x, lambda x: 8 - x):
        q.poly([(m(1.85), 5.05), (m(2.3), 5.05), (m(2.25), 6.4), (m(1.95), 7.7), (m(1.8), 6.4)], SKIN)


@face("paint_lightning")
def _(q):
    q.poly([(6.2, 5.0), (6.9, 5.0), (6.6, 5.75), (7.2, 5.75), (6.1, 7.8), (6.35, 6.4), (5.8, 6.4)], SKIN)
    q.poly([(6.6, 5.75), (7.2, 5.75), (6.1, 7.8), (6.6, 6.1)], SHADE)


@face("paint_spiral")
def _(q):
    t = np.linspace(0, 3.2 * math.pi, 13)
    q.stroke([(6.35 + (.08 + .092 * a) * math.cos(a), 6.2 + (.08 + .092 * a) * math.sin(a)) for a in t], .16, .10, SKIN, .22)


@face("paint_brow_flames")
def _(q):
    for m in (lambda x: x, lambda x: 8 - x):
        for x, top in ((.35, 2.2), (1.15, 1.5), (2.0, 1.9), (2.8, 2.4)):
            q.poly([(m(x), 3.35), (m(x + .1), 2.6), (m(x + .45), top), (m(x + .5), 2.6), (m(x + .75), 3.3)], SKIN)


@face("paint_half_mask")
def _(q):
    top = [(0, 5.35), (.9, 5.6), (1.5, 5.35), (2.3, 5.7), (3.2, 5.45), (4.1, 5.95), (5.0, 5.5), (5.7, 5.75), (6.6, 5.4), (7.3, 5.65), (8, 5.4)]
    q.poly(top + [(8, 8), (0, 8)], SKIN)
    q.poly([(8, 5.4), (7.3, 5.65), (6.9, 6.8), (5.9, 7.5), (5.6, 8), (8, 8)], SHADE)


# ------------------------------------------------------------------ tattoos (flat ink in the paint colour)

def seal(q, x, y, r):
    q.ring(x, y, r, .20, SKIN)
    for i in range(8):
        a = i * math.pi / 4
        q.stroke([(x + (r + .22) * math.cos(a), y + (r + .22) * math.sin(a)), (x + (r + .62) * math.cos(a), y + (r + .62) * math.sin(a))], .20, .06, SKIN)
    t = np.linspace(0, 2.6 * math.pi, 11)
    q.stroke([(x + r * .092 * a * math.cos(a), y + r * .092 * a * math.sin(a)) for a in t], .14, .16, SKIN, .16)


@part("tattoo_shoulder_seal")
def _(p):
    p.each("larm", lambda q: seal(q, 2, 2.4, 1.0) if q.outer else None, ("left",))


@part("tattoo_arm_bands")
def _(p):
    for box in ("rarm", "larm"):
        def paint(q):
            q.rect(0, 5.3, q.w, .36, SKIN)
            q.rect(0, 5.95, q.w, .18, SKIN)
            for x in np.arange(0, q.w, 1.0):
                q.poly([(x, 5.3), (x + 1.0, 5.3), (x + .5, 4.7)], SKIN)
        p.each(box, paint)


@part("tattoo_chest_seal")
def _(p):
    q = p.side("body", "front")
    seal(q, 4, 6.6, 1.5)
    q.done()


@part("tattoo_back_crest")
def _(p):
    q = p.side("body", "back")
    q.ring(4, 4.0, 1.0, .26, SKIN)
    for i in range(3):
        a = -math.pi / 2 + i * 2 * math.pi / 3
        c, s = math.cos(a), math.sin(a)
        q.poly([(4 + 1.2 * c - .5 * s, 4 + 1.2 * s + .5 * c), (4 + 2.9 * c, 4 + 2.9 * s), (4 + 1.2 * c + .5 * s, 4 + 1.2 * s - .5 * c)], SKIN)
    q.done()


@part("tattoo_flame_sleeve")
def _(p):
    def paint(q):
        q.rect(0, 10.2, q.w, .3, SKIN)
        for x, top, w in ((.0, 5.6, 1.3), (1.2, 4.2, 1.5), (2.5, 6.0, 1.4)):
            q.poly([(x, 10.2), (x + .05, 8.4), (x + w * .75, 7.4), (x + w * .45, top), (x + w, 7.6), (x + w * .95, 10.2)], SKIN)
            q.poly([(x + w * .35, 10.1), (x + w * .5, 8.7), (x + w * .7, 10.1)], 0)
    p.each("rarm", paint)


@part("tattoo_spine_marks")
def _(p):
    q = p.side("body", "back")
    for i in range(6):
        y = 1.4 + 1.2 * i
        q.poly([(4, y), (4.75, y + .45), (4, y + .95), (3.25, y + .45)], SKIN)
        q.poly([(4, y + .3), (4.25, y + .45), (4, y + .65), (3.75, y + .45)], 0)
    q.done()


@part("tattoo_rib_slashes")
def _(p):
    q = p.side("body", "front")
    for m in (lambda x: x, lambda x: 8 - x):
        for i in range(3):
            q.poly([(m(0), 5.0 + .95 * i), (m(2.3 - .3 * i), 4.7 + .95 * i), (m(0), 5.45 + .95 * i)], SKIN)
    q.done()
    for side in ("right", "left"):
        q = p.side("body", side)
        for i in range(3):
            x = q.f
            q.poly([(x(0), 5.0 + .95 * i), (x(2.6), 5.5 + .95 * i), (x(0), 5.45 + .95 * i)], SKIN)
        q.done()


@part("tattoo_leg_bands")
def _(p):
    for box in ("rleg", "lleg"):
        def paint(q):
            q.rect(0, 6.9, q.w, .36, SKIN)
            q.rect(0, 7.6, q.w, .18, SKIN)
        p.each(box, paint)


# ------------------------------------------------------------------ dirt, only for who wants it

def dirt(amount):
    def paint(p):
        rng = np.random.default_rng(int(amount * 100))
        for box, y0 in (("head", 5), ("body", 0), ("rarm", 3), ("larm", 3), ("rleg", 4), ("lleg", 4)):
            def one(q):
                for _ in range(int(amount * q.w * 1.1)):
                    x, y = rng.uniform(0, q.w), rng.uniform(y0, q.h)
                    a = rng.uniform(-.3, .3)
                    l = rng.uniform(.5, 1.5)
                    q.stroke([(x, y), (x + l * .5, y + a * .6), (x + l, y + a)], .05, .03, "#4a3626", rng.uniform(.14, .34), soft=150)
            p.each(box, one)
    return paint


part("weather_light", True)(dirt(.5))
part("weather_worn", True)(dirt(1.0))
part("weather_battered", True)(dirt(1.9))


# ------------------------------------------------------------------ beards (tinted by the hair colour)

BEARD, HAIRS = 2.1, 3.0


def strands(q, x0, x1, y0, y1, c, step=.5, jag=.35, seed=1):
    rng = np.random.default_rng(seed)
    x = x0
    while x < x1:
        q.poly([(x, y0), (x + step * .72, y0), (x + step * .4 + rng.uniform(-.1, .1), y1 + rng.uniform(-jag, jag))], c)
        x += step


def beard(name, front, side=None):
    @part("beard_" + name)
    def paint(p):
        q = p.side("head", "front")
        front(q)
        q.done()
        if side:
            for s in ("right", "left"):
                q = p.side("head", s)
                side(q, q.f)
                q.done()


def lip_hair(q, w=1.7, low=.55, c=BEARD):
    q.poly([(4 - w, 7.05), (4 - w * .62, 6.18), (4, 6.32), (4 + w * .62, 6.18), (4 + w, 7.05), (4 + w * .55, 6.72), (4, 6.7), (4 - w * .55, 6.72)], c)


def stubble(q, x0=0, x1=8, keep=lambda x, y: True, n=330, seed=5):
    rng = np.random.default_rng(seed)
    for x, y in zip(rng.uniform(x0, x1, n), rng.uniform(5.3, 8, n)):
        if keep(x, y):
            q.rect(x, y, .11, .15, 2.4, soft=105)


def around_mouth(x, y):
    return (abs(x - 4) > 1.5 or y > 7.25 or y < 6.5) and y > 5.4 + .35 * (abs(x - 4) < 2.6)


beard("stubble", lambda q: stubble(q, keep=around_mouth), lambda q, x: [q.rect(x(a) - .06, b, .11, .15, 2.4, soft=105) for a, b in np.random.default_rng(3).uniform((0, 5.0), (3.4, 8), (110, 2))])


def goatee(q):
    q.poly([(3.0, 7.15), (3.5, 7.05), (4, 7.2), (4.5, 7.05), (5.0, 7.15), (4.9, 8), (3.1, 8)], BEARD)
    strands(q, 3.1, 4.9, 7.3, 8.0, HAIRS, .45, .05)


beard("goatee", goatee)


def full(q):
    q.poly([(0, 4.7), (.45, 5.6), (1.1, 6.2), (2.0, 6.2), (2.6, 6.55), (2.85, 7.02), (3.4, 7.10), (4, 7.05), (4.6, 7.10), (5.15, 7.02), (5.4, 6.55), (6.0, 6.2), (6.9, 6.2), (7.55, 5.6), (8, 4.7), (8, 8), (0, 8)], BEARD)
    lip_hair(q)
    for x, y, h, lean in ((.5, 6.5, 1.2, .1), (1.35, 6.9, .9, .15), (1.9, 6.75, .7, .1), (2.7, 7.35, .65, .05), (3.45, 7.3, .5, 0), (4.35, 7.4, .6, 0),
                          (5.1, 7.3, .5, -.05), (5.9, 6.85, .95, -.1), (6.55, 6.7, .6, -.15), (7.3, 6.45, 1.15, -.1)):
        q.poly([(x - .13, y), (x + .16, y + .08), (x + lean, y + h)], HAIRS)


def full_side(q, x):
    q.poly([(x(0), 4.7), (x(1.2), 5.3), (x(2.3), 4.9), (x(3.0), 4.6), (x(3.5), 5.6), (x(3.2), 6.8), (x(3.6), 8), (x(0), 8)], BEARD)
    for i in range(4):
        q.poly([(x(.3 + .8 * i), 6.6), (x(.8 + .8 * i), 6.6), (x(.5 + .8 * i), 8)], HAIRS)


beard("full", full, full_side)
beard("moustache", lambda q: (q.poly([(1.9, 7.35), (2.6, 6.35), (3.4, 6.05), (4, 6.25), (4.6, 6.05), (5.4, 6.35), (6.1, 7.35), (5.2, 6.75), (4, 6.68), (2.8, 6.75)], BEARD),
                              strands(q, 2.6, 5.4, 6.4, 6.8, HAIRS, .5, .1)))
beard("chin_strap", lambda q: [q.poly([(m(0), 4.6), (m(.5), 5.0), (m(.75), 6.4), (m(1.8), 7.35), (m(4), 7.6), (m(4), 8), (m(0), 8)], BEARD) for m in (lambda x: x, lambda x: 8 - x)],
      lambda q, x: q.poly([(x(0), 4.6), (x(2.6), 4.4), (x(3.2), 5.4), (x(2.2), 6.4), (x(1.6), 8), (x(0), 8)], BEARD))
beard("mutton_chops", lambda q: [(q.poly([(m(0), 4.4), (m(.9), 5.2), (m(1.7), 6.4), (m(1.9), 7.3), (m(1.0), 7.6), (m(0), 7.2)], BEARD),
                                  q.poly([(m(.5), 5.6), (m(1.0), 5.7), (m(1.2), 7.4)], HAIRS)) for m in (lambda x: x, lambda x: 8 - x)],
      lambda q, x: (q.poly([(x(0), 4.4), (x(1.6), 4.0), (x(3.1), 4.2), (x(3.5), 5.6), (x(2.6), 7.0), (x(0), 7.4)], BEARD), q.poly([(x(1.2), 4.8), (x(1.9), 4.8), (x(1.3), 6.9)], HAIRS)))


def long_beard(q):
    full(q)
    q.poly([(1.2, 7.4), (6.8, 7.4), (6.8, 8), (1.2, 8)], BEARD)


beard("long", long_beard, full_side)
beard("thin_moustache", lambda q: [q.poly([(m(4.0), 6.42), (m(3.2), 6.35), (m(2.2), 6.75), (m(1.95), 7.6), (m(2.45), 6.95), (m(3.2), 6.55), (m(4.0), 6.58)], BEARD) for m in (lambda x: x, lambda x: 8 - x)])
beard("soul_patch", lambda q: q.poly([(3.65, 7.12), (4.35, 7.12), (4.2, 7.75), (4, 7.9), (3.8, 7.75)], BEARD))
beard("circle", lambda q: (lip_hair(q, 1.55), [q.poly([(m(2.4), 6.75), (m(2.8), 6.5), (m(2.95), 7.2), (m(3.3), 7.3), (m(4), 7.25), (m(4), 8), (m(2.9), 8), (m(2.45), 7.5)], BEARD) for m in (lambda x: x, lambda x: 8 - x)],
                           strands(q, 3.0, 5.0, 7.3, 8.0, HAIRS, .5, .05)))


@part("beard_long_chest")
def _(p):
    """What of a long beard lies on the chest."""
    q = p.side("body", "front")
    q.poly([(1.9, 0), (6.1, 0), (5.6, 1.4), (5.0, 1.1), (4.6, 2.5), (4.0, 1.9), (3.5, 2.7), (3.1, 1.2), (2.4, 1.5)], BEARD)
    strands(q, 2.2, 5.8, 0, 1.6, HAIRS, .7, .5)
    q.done()


# ------------------------------------------------------------------ earrings and piercings (painted at the ear's lobe)

GOLD, STEEL = ("#f0c860", "#b07a26", "#5c3a12"), ("#e4eaf0", "#98a2b0", "#3f4754")


def earring(name, fn, metal):
    @part("ear_" + name, True)
    def paint(p):
        for s in ("right", "left"):
            q = p.side("head", s)
            fn(q, q.f, metal)
            q.done()


def stud(q, x, m):
    q.ell(x(3.85), 5.35, .24, .24, m[2])
    q.ell(x(3.85), 5.33, .17, .17, m[1])
    q.ell(x(3.80), 5.27, .08, .08, m[0])


def hoop(q, x, m):
    q.ring(x(3.85), 5.95, .52, .24, m[2])
    q.ring(x(3.85), 5.93, .52, .13, m[1])
    q.stroke([(x(3.5), 5.7), (x(3.42), 5.95), (x(3.5), 6.2)], .05, .05, m[0], .10)


def rings3(q, x, m):
    for i in range(3):
        q.ell(x(4.62 - .10 * i), 3.6 + .62 * i, .26, .15, m[2])
        q.ell(x(4.62 - .10 * i), 3.58 + .62 * i, .19, .09, m[1])


def drop(q, x, m):
    q.stroke([(x(3.85), 5.3), (x(3.85), 6.4)], .10, .10, m[2])
    q.poly([(x(3.85), 6.1), (x(4.18), 6.75), (x(3.85), 7.5), (x(3.52), 6.75)], m[2])
    q.poly([(x(3.85), 6.25), (x(4.06), 6.75), (x(3.85), 7.3), (x(3.64), 6.75)], m[1])
    q.poly([(x(3.85), 6.25), (x(3.85), 7.3), (x(3.66), 6.75)], m[0])


def cuff(q, x, m):
    q.poly([(x(4.35), 3.2), (x(4.95), 3.5), (x(4.95), 4.4), (x(4.35), 4.3)], m[2])
    q.poly([(x(4.42), 3.35), (x(4.87), 3.58), (x(4.87), 4.25), (x(4.42), 4.18)], m[1])
    q.poly([(x(4.42), 3.35), (x(4.60), 3.44), (x(4.60), 4.2), (x(4.42), 4.18)], m[0])


def magatama(q, x, m):
    q.stroke([(x(3.85), 5.3), (x(3.85), 5.8)], .08, .08, "#3f2a1a")
    q.ell(x(3.85), 6.2, .38, .38, "#143c33")
    q.stroke([(x(4.1), 6.3), (x(3.95), 6.85), (x(3.45), 7.0)], .34, .05, "#143c33", .26)
    q.ell(x(3.85), 6.2, .28, .28, "#3fa088")
    q.ell(x(3.78), 6.12, .10, .10, "#c8f4e4")


def tassel(q, x, m):
    q.ell(x(3.85), 5.4, .2, .2, m[1])
    q.poly([(x(3.65), 5.6), (x(4.05), 5.6), (x(4.25), 7.6), (x(4.0), 7.4), (x(3.85), 7.75), (x(3.65), 7.4), (x(3.45), 7.6)], "#8e1c22")
    q.stroke([(x(3.78), 5.7), (x(3.7), 7.3)], .06, .06, "#d2453c")


earring("studs", stud, STEEL)
earring("hoops", hoop, GOLD)
earring("rings", rings3, STEEL)
earring("drops", drop, GOLD)
earring("cuffs", cuff, STEEL)
earring("magatama", magatama, GOLD)
earring("tassels", tassel, GOLD)


@part("ear_piercings", True)
def _(p):
    q = p.side("head", "front")
    for x, y in ((3.42, 5.62), (4.62, 5.62), (4.0, 7.55), (1.15, 3.35), (1.45, 3.2)):
        q.ell(x, y, .16, .16, STEEL[2])
        q.ell(x - .02, y - .02, .10, .10, STEEL[0])
    q.done()
    for s in ("right", "left"):
        q = p.side("head", s)
        rings3(q, q.f, STEEL)
        q.done()


# ------------------------------------------------------------------ worn on the eyes

def on_sides(p, fn):
    for s in ("right", "left"):
        q = p.side("head", s)
        fn(q, q.f)
        q.done()


def frames(p, lens, c="#2b2d34", light="#8a909c", y=3.95):
    q = p.side("head", "front")
    for m in (lambda x: x, lambda x: 8 - x):
        lens(q, m)
    q.stroke([(3.2, y + .25), (4, y + .05), (4.8, y + .25)], .15, .15, c, .15)
    for m in (lambda x: x, lambda x: 8 - x):
        q.stroke([(m(.75), y + .15), (m(0), y + .05)], .16, .16, c)
    q.done()
    on_sides(p, lambda q, x: (q.stroke([(x(0), y + .05), (x(2.2), y + .05), (x(3.6), y - .05), (x(4.3), y + .5)], .17, .17, c, .17), q.stroke([(x(.2), y), (x(3), y - .02)], .05, .05, light, .05)))


def glass(q, pts, c, tint="#cfe2ee", soft=60):
    q.poly(pts, tint, soft=soft)
    n = len(pts)
    for i in range(n):
        a, b = pts[i], pts[(i + 1) % n]
        q.stroke([a, b], .17, .17, c)


@part("wear_round_glasses", True)
def _(p):
    def lens(q, m):
        a = np.linspace(0, 2 * np.pi, 21)[:-1]
        glass(q, [(m(2.05) + 1.25 * math.cos(t), 4.6 + 1.05 * math.sin(t)) for t in a], "#2b2d34")
        q.stroke([(m(2.05) - .6, 4.35), (m(2.05) - .2, 3.95)], .10, .10, "#ffffff", .14, soft=200)
    frames(p, lens)


@part("wear_square_glasses", True)
def _(p):
    frames(p, lambda q, m: (glass(q, [(m(.75), 3.8), (m(3.3), 3.8), (m(3.15), 5.4), (m(1.0), 5.4)], "#2b2d34"),
                            q.stroke([(m(2.05) - .6, 4.6), (m(2.05) - .2, 4.1)], .10, .10, "#ffffff", .14, soft=200)))


@part("wear_half_rim", True)
def _(p):
    frames(p, lambda q, m: (q.poly([(m(.8), 3.95), (m(3.25), 3.95), (m(3.05), 5.2), (m(1.1), 5.2)], "#cfe2ee", soft=50),
                            q.stroke([(m(.75), 3.95), (m(3.3), 3.95)], .24, .24, "#6a1c22"), q.stroke([(m(.9), 5.2), (m(3.1), 5.2)], .06, .06, "#8a909c")), c="#6a1c22", light="#c86a6a")


@part("wear_shades", True)
def _(p):
    def lens(q, m):
        q.poly([(m(.5), 3.75), (m(3.5), 3.75), (m(3.3), 5.1), (m(2.4), 5.55), (m(1.2), 5.35), (m(.6), 4.7)], "#15161b")
        q.poly([(m(.9), 3.95), (m(1.9), 3.95), (m(1.2), 4.9), (m(.95), 4.6)], "#4a5262")
        q.poly([(m(2.2), 3.95), (m(2.5), 3.95), (m(1.7), 5.2), (m(1.5), 5.15)], "#4a5262")
    frames(p, lens, c="#15161b", light="#4a5262", y=3.75)


@part("wear_eyepatch", True)
def _(p):
    q = p.side("head", "front")
    q.stroke([(4.7, 3.85), (0, 2.3)], .26, .26, "#17161b")
    q.stroke([(7.3, 3.9), (8, 3.5)], .26, .26, "#17161b")
    q.poly([(4.5, 3.6), (7.55, 3.6), (7.25, 5.5), (6.05, 6.05), (4.85, 5.4)], "#17161b")
    q.stroke([(4.85, 3.85), (7.15, 3.85)], .04, .04, "#4d4a55", .11)
    q.stroke([(5.2, 5.3), (6.05, 5.75), (6.95, 5.3)], .04, .04, "#33313a", .10)
    q.done()
    q = p.side("head", "right")
    q.stroke([(8, 2.3), (4, 1.6), (0, 1.5)], .26, .26, "#17161b")
    q.done()
    q = p.side("head", "left")
    q.stroke([(0, 3.5), (4, 2.2), (8, 1.5)], .26, .26, "#17161b")
    q.done()
    q = p.side("head", "back")
    q.stroke([(0, 1.5), (8, 1.5)], .26, .26, "#17161b")
    q.done()


@part("wear_bandaged_eye")
def _(p):
    """Bandages across one eye and round the head (tinted by the wraps' colour)."""
    q = p.side("head", "front")
    m = q.mask([(8, 2.7), (4.7, 3.1), (0, 1.5), (0, 3.2), (4.0, 5.2), (5.2, 6.1), (8, 5.8)])
    q.poly([(0, 0), (8, 0), (8, 8), (0, 8)], SKIN, m)
    for i in range(7):
        a = 1.0 + .72 * i
        q.stroke([(-.1, a - .5), (4, a + 1.0), (8.1, a + 1.0)], .15, .15, 2.7, .16, m)
        q.stroke([(-.1, a - .3), (4, a + 1.2), (8.1, a + 1.2)], .14, .14, 0.25, .17, m)
    q.done()
    for s, y0, y1 in (("left", 2.7, 5.8), ("back", 1.8, 4.2), ("right", 1.5, 3.2)):
        q = p.side("head", s)
        bandage(q, y0, y1, 4, .72, .3)
        q.done()


# ------------------------------------------------------------------ what ninja wear (tinted by their clothes' colours)

def folds_front(q, sleeves=True):
    q.poly([(8, 0), (6.8, 1.6), (7.2, 3.6), (6.3, 5.4), (6.9, 7.2), (6.4, 9), (6.7, 12), (8, 12)], SHADE)
    q.poly([(8, 2), (7.5, 4), (7.7, 5.6), (7.2, 7.4), (7.5, 9), (8, 9)], 2.8)
    q.poly([(0, 4.2), (.7, 5.4), (.4, 7), (.8, 9), (0, 9)], SHADE)
    for m in (lambda x: x, lambda x: 8 - x):
        q.poly([(m(.6), 3.5), (m(1.4), 4.3), (m(2.8), 4.6), (m(3.8), 4.0), (m(3.9), 4.5), (m(2.9), 5.1), (m(1.4), 4.9)], SHADE)
    q.stroke([(4, 4.6), (4.05, 8.4)], .10, .03, SHADE, .12)
    crease(q, [(.9, 7.1), (2.2, 7.7), (2.9, 8.8)], SHADE, .24)
    crease(q, [(6.9, 6.6), (5.7, 7.4), (5.2, 8.7)], 2.4, .24)
    crease(q, [(1.0, .8), (1.3, 2.0), (1.0, 3.2)], 0.2, .22)


def folds_back(q):
    q.poly([(0, 0), (.9, 1.8), (.5, 4), (1.1, 6), (.6, 9), (.8, 12), (0, 12)], SHADE)
    q.poly([(8, 0), (7.4, 3), (7.7, 6), (7.2, 9), (7.4, 12), (8, 12)], SHADE)
    crease(q, [(4, 1.4), (3.95, 5), (4, 8.6)], SHADE, .18)
    crease(q, [(1.5, 2.2), (2.7, 3.4), (2.5, 4.8)], SHADE, .22)
    crease(q, [(6.5, 2.2), (5.3, 3.4), (5.5, 4.8)], SHADE, .22)


def sash(q):
    """The hem of the shirt, tied with its own cloth."""
    q.poly([(0, 8.9), (q.w, 8.9), (q.w, 10.0), (0, 10.0)], 0.55)
    q.stroke([(0, 9.25), (q.w / 2, 9.4), (q.w, 9.2)], .05, .05, SHADE, .12)
    q.stroke([(0, 9.7), (q.w / 2, 9.6), (q.w, 9.75)], .05, .05, SHADE, .12)
    q.rect(0, 9.95, q.w, .16, 3.0)
    if q.name == "front":
        q.poly([(5.0, 9.7), (5.9, 9.7), (6.3, 11.9), (5.4, 11.7)], 0.7)
        q.poly([(5.9, 9.7), (6.5, 9.7), (7.1, 11.2), (6.5, 11.4)], SHADE)
        q.poly([(5.0, 8.8), (6.5, 8.7), (6.7, 9.9), (5.1, 10.0)], 0.3)


def sleeve(p, length, torn=False, trim=True):
    for box in ("rarm", "larm"):
        def paint(q):
            w, L = q.w, length
            q.poly([(0, 0), (w, 0), (w, L), (w * .5, L + .16), (0, L)], SHADE if q.inner else SKIN)
            if not q.inner:
                q.poly([(0, L - 1.5), (w * .35, L - .5), (w, L - .9), (w, L), (w * .5, L + .16), (0, L)], SHADE)
                crease(q, [(w * .2, .8), (w * .55, 1.5), (w * .5, 2.4)], SHADE, .2)
                crease(q, [(w * .85, .3), (w * .75, 1.2)], 0.2, .18)
                if L > 6:
                    crease(q, [(.5, 5.0), (1.8, 5.6), (3.4, 5.1)], SHADE, .24)
                    crease(q, [(.7, 6.1), (2.0, 6.4), (3.2, 6.0)], 2.4, .18)
                    crease(q, [(q.g(3.4), 2.6), (q.g(3.1), 4.4)], 0.2, .18)
            q.stroke([(0, L), (w * .5, L + .14), (w, L)], .16, .16, 0.3 if trim else 3.0, .18)
            q.stroke([(0, L + .13), (w * .5, L + .27), (w, L + .13)], .08, .08, 3.2, .10)
        p.each(box, paint)
        q = p.side(box, "top")
        q.fill(SKIN)
        q.done()
        if length > 11.5:
            q = p.side(box, "bottom")
            q.fill(DARK)
            q.done()


def shirt(kind):
    def paint(p):
        def chest(q):
            if kind == "strap":
                if q.name in ("front", "back"):
                    a, b = ((1.0, 7.8), (6.8, .2))[q.name == "back"]
                    q.stroke([(a, -.3), ((a + b) / 2, 4.5), (b, 9.4)], 1.35, 1.35, 3.2, 1.35)
                    q.stroke([(a, -.3), ((a + b) / 2, 4.5), (b, 9.4)], 1.1, 1.1, SKIN, 1.1)
                    q.stroke([(a - .3, -.3), ((a + b) / 2 - .3, 4.5), (b - .3, 9.4)], .12, .12, 0.2, .12)
                return
            q.fill(SKIN)
            if q.name == "front":
                folds_front(q)
                if kind in ("tee", "longsleeve", "mesh"):
                    q.poly([(2.1, 0), (5.9, 0), (5.1, 1.0), (4, 1.45), (2.9, 1.0)], 0, soft=0)
                    q.stroke([(2.0, -.1), (2.8, 1.1), (4, 1.6), (5.2, 1.1), (6.0, -.1)], .16, .16, 0.3, .26)
                    q.stroke([(1.9, .15), (2.7, 1.3), (4, 1.82), (5.3, 1.3), (6.1, .15)], .06, .06, 2.8, .10)
                elif kind == "wrap":                                                    # a crossed jacket, their left over right
                    q.poly([(2.0, 0), (6.0, 0), (4.1, 3.4)], 0, soft=0)
                    q.poly([(6.3, 0), (5.5, 0), (3.9, 3.0), (4.35, 3.9)], 0.35)
                    q.poly([(1.7, 0), (2.5, 0), (5.2, 5.2), (6.4, 8.8), (5.5, 8.8), (4.2, 5.3)], 0.35)
                    q.stroke([(2.5, 0), (5.2, 5.2), (6.4, 8.8)], .10, .10, 2.9, .13)
                    q.stroke([(1.7, 0), (4.2, 5.3), (5.5, 8.8)], .10, .10, 2.9, .13)
                elif kind in ("sleeveless", "turtleneck"):                              # a high collar
                    q.poly([(2.0, 0), (6.0, 0), (5.5, .95), (4, 1.35), (2.5, .95)], SHADE)
                    q.stroke([(2.0, .05), (2.6, 1.05), (4, 1.45), (5.4, 1.05), (6.0, .05)], .10, .10, 0.3, .20)
                    if kind == "sleeveless":
                        q.stroke([(4, 1.45), (4.02, 5), (4, 8.8)], .06, .06, 2.9, .12)
            elif q.name == "back":
                folds_back(q)
                q.poly([(2.2, 0), (5.8, 0), (5.2, .5), (2.8, .5)], 0.4)
            else:
                q.fill(SKIN if q.name == "right" else SHADE)
                crease(q, [(1, 5.8), (2.4, 6.6), (3.4, 6.2)], SHADE if q.name == "right" else 2.8, .22)
                crease(q, [(.8, 7.4), (2, 8.0), (3.2, 7.6)], SHADE if q.name == "right" else 2.8, .2)
            sash(q)
        p.each("body", chest)
        if kind != "strap":
            q = p.side("body", "top")
            q.poly([(0, 0), (2, 0), (2, 4), (0, 4)], SKIN)
            q.poly([(6, 0), (8, 0), (8, 4), (6, 4)], SKIN)
            q.done()
        if kind in ("tee", "mesh"):
            sleeve(p, 3.6)
        elif kind == "wrap":
            sleeve(p, 5.4)
        elif kind in ("longsleeve", "turtleneck"):
            sleeve(p, 10.2)
        if kind == "mesh":                                                               # fishnet from the sleeve to the wrist
            for box in ("rarm", "larm"):
                def net(q):
                    m = q.mask([(0, 3.9), (q.w, 3.9), (q.w, 9.6), (0, 9.6)])
                    for i in range(-3, 9):
                        q.stroke([(0, 3 + i), (q.w, 3 + i + q.w)], .12, .12, 3.0, .12, m)
                        q.stroke([(q.w, 3 + i), (0, 3 + i + q.w)], .12, .12, 3.0, .12, m)
                    q.rect(0, 9.5, q.w, .24, 2.8)
                p.each(box, net)
    return paint


for kind in ("tee", "longsleeve", "sleeveless", "strap", "mesh", "turtleneck", "wrap"):
    part("shirt_" + kind)(shirt(kind))


def pants(hem):
    def paint(p):
        def hips(q):
            q.rect(0, 9.0, q.w, 3.0, SKIN if q.name != "left" else SHADE)
            if q.name == "front":
                q.poly([(8, 9), (7.2, 10), (7.4, 12), (8, 12)], SHADE)
                q.stroke([(4, 10.2), (4, 12)], .05, .05, 2.9, .12)
                crease(q, [(1.4, 10.3), (2.2, 11.2), (3.4, 11.8)])
                crease(q, [(6.6, 10.3), (5.8, 11.2), (4.6, 11.8)])
            elif q.name == "back":
                q.stroke([(4, 10), (4, 12)], .05, .05, 2.9, .12)
            q.rect(0, 9.0, q.w, .5, 0.6)
            q.rect(0, 9.48, q.w, .13, 3.0)
        p.each("body", hips)
        q = p.side("body", "bottom")
        q.fill(DARK)
        q.done()
        for box in ("rleg", "lleg"):
            def legs(q):
                w, g, e = q.w, q.g, hem
                q.poly([(0, 0), (w, 0), (w, e), (w * .6, e + .22), (0, e)], SHADE if q.inner else SKIN)
                if q.name in ("front", "back"):
                    q.poly([(g(0), .4), (g(.6), 1.4), (g(.3), 3.4), (g(.35), e), (g(0), e)], SHADE)
                    crease(q, [(g(.5), .3), (g(2.0), 1.5)], 2.8, .14)
                    if e > 5:
                        crease(q, [(g(3.5), 4.5), (g(2.4), 5.0), (g(1.1), 4.6)], SHADE, .24)
                        crease(q, [(g(3.4), 5.5), (g(2.2), 5.75), (g(1.4), 5.5)], SHADE, .18)
                    if e > 8:
                        crease(q, [(g(3.4), 8.4), (g(2.0), 8.9), (g(.9), 8.5)], SHADE, .22)
                    crease(q, [(g(3.3), .6), (g(3.0), 2.4), (g(3.2), 3.8)], 0.2, .20)
                elif not q.inner:
                    crease(q, [(w * .3, .8), (w * .4, 3), (w * .3, 5 if e > 5 else 3.8)], 0.2, .18)
                    if e > 5:
                        crease(q, [(w * .5, 4.6), (w * .9, 5.1)], SHADE, .2)
                    crease(q, [(w * .8, .5), (w * .7, 3)], SHADE, .2)
                q.stroke([(0, e - .1), (w * .6, e + .12), (w, e - .1)], .12, .12, 2.9, .15)
            p.each(box, legs)
            q = p.side(box, "top")
            q.fill(SHADE)
            q.done()
    return paint


part("pants_long")(pants(10.3))
part("pants_capri")(pants(8.0))
part("pants_shorts")(pants(4.8))


@part("sandals", True)
def _(p):
    a, b, c = "#434f74", "#2b3452", "#181e32"
    for box in ("rleg", "lleg"):
        def paint(q):
            w, x = q.w, q.f
            q.poly([(0, 10.3), (w * .5, 10.15), (w, 10.3), (w, 12), (0, 12)], b)
            q.stroke([(0, 10.32), (w * .5, 10.18), (w, 10.32)], .13, .13, a, .16)
            if q.name == "front":
                q.poly([(.35, 11.05), (w - .35, 11.05), (w - .3, 11.75), (.3, 11.75)], 0, soft=0)
                q.on.paste(0, tuple(int(k * 48) for k in (.35, 11.05, w - .35, 11.75)))
                q.stroke([(.35, 11.03), (w - .35, 11.03)], .09, .09, c, .11)
            elif q.flat:
                q.poly([(x(1.7), 10.9), (x(2.8), 10.75), (x(2.6), 11.45), (x(1.8), 11.5)], c)
            q.rect(0, 11.74, w, .26, c)
        p.each(box, paint)
        q = p.side(box, "bottom")
        q.fill(c)
        q.done()


# ------------------------------------------------------------------ what ninja wear on the head

def cloth_mask(q, tones, nose=True):
    a, b, c, d = tones
    if q.name == "front":
        q.poly([(0, 5.2), (2.6, 5.4), (4.2, 4.95), (5.4, 5.4), (8, 5.2), (8, 8), (0, 8)], b)
        q.poly([(8, 5.2), (5.4, 5.4), (4.6, 5.1), (4.9, 6.2), (5.9, 7.2), (5.6, 8), (8, 8)], c)
        q.stroke([(0, 5.25), (2.6, 5.45), (4.2, 5.0), (5.4, 5.45), (8, 5.25)], .08, .08, a, .11)
        q.stroke([(1.0, 6.0), (2.4, 6.7), (3.6, 6.5)], .02, .02, c, .16)
        q.stroke([(1.4, 7.0), (2.8, 7.4)], .02, .02, c, .14)
    elif q.flat:
        x = q.f
        q.poly([(x(0), 5.2), (x(3.4), 4.95), (x(8), 5.3), (x(8), 8), (x(0), 8)], c)
        q.stroke([(x(0), 5.25), (x(3.4), 5.0), (x(8), 5.35)], .06, .06, a, .09)
        q.stroke([(x(.8), 6.0), (x(3), 6.6), (x(6), 6.2)], .02, .02, d, .16)
    else:
        q.rect(0, 5.3, 8, 2.7, c)


@part("acc_mask")
def _(p):
    p.each("head", lambda q: cloth_mask(q, (0.3, SKIN, SHADE, 2.8)))
    q = p.side("head", "bottom")
    q.fill(DARK)
    q.done()


@part("acc_head_bandage")
def _(p):
    p.each("head", lambda q: bandage(q, 1.0, 2.75, 2, .62, .22))


@part("acc_face_bandage")
def _(p):
    q = p.side("head", "front")
    q.poly([(2.0, 4.95), (6.0, 4.95), (6.2, 5.75), (1.8, 5.75)], SKIN)
    q.stroke([(1.8, 5.75), (4, 5.8), (6.2, 5.75)], .10, .10, 2.8, .12)
    q.stroke([(2.0, 5.05), (6.0, 5.05)], .08, .08, 0.3, .10)
    q.stroke([(3.1, 4.95), (3.0, 5.75)], .06, .06, SHADE, .08)
    q.stroke([(4.9, 4.95), (5.0, 5.75)], .06, .06, SHADE, .08)
    q.done()


@part("acc_mouth_wraps")
def _(p):
    def paint(q):
        bandage(q, 5.2 if q.name == "front" else 4.8, 8.0, 6, .66, .3)
    p.each("head", paint)
    q = p.side("head", "bottom")
    q.fill(SHADE)
    q.done()


@part("acc_spiral_mask", True)
def _(p):
    a, b, c, hole = "#f4a04e", "#dd7420", "#9a4310", "#140c0a"

    def paint(q):
        if q.name == "back":
            q.rect(0, 3.2, 8, .8, "#1c1512")
            return
        off = {"front": 0, "right": -8, "left": 8}[q.name]
        if q.name == "front":
            q.fill(b)
        else:
            x = q.f
            q.poly([(x(0), 0), (x(2.8), 0), (x(2.4), 4), (x(2.8), 8), (x(0), 8)], c)
            q.poly([(x(2.4), 3.2), (x(8), 3.2), (x(8), 4.0), (x(2.4), 4.0)], "#1c1512")
        m = None if q.name == "front" else q.mask([(q.f(0), 0), (q.f(2.8), 0), (q.f(2.4), 4), (q.f(2.8), 8), (q.f(0), 8)])
        for turn in np.linspace(0, 2 * math.pi, 5)[:-1]:                                  # grooves winding in to the one hole
            pts = []
            for r in np.linspace(.9, 9.5, 9):
                an = turn + r * .62
                pts.append((2.15 + r * math.cos(an) - off, 4.55 + r * math.sin(an)))
            q.stroke(pts, .10, .42, c, .26, m)
            q.stroke([(x_ - .16, y_ - .14) for x_, y_ in pts], .06, .16, a, .11, m)
    p.each("head", paint)
    q = p.side("head", "front")
    q.poly([(2.15 + 1.2 * math.cos(t), 4.55 + .95 * math.sin(t)) for t in np.linspace(0, 2 * math.pi, 24)], hole)
    q.stroke([(1.15, 4.1), (2.15, 3.72), (3.2, 4.15)], .05, .05, a, .13)
    q.done()


@part("acc_copy_mask", True)
def _(p):
    p.each("head", lambda q: cloth_mask(q, ("#4d5060", "#2a2c36", "#181920", "#0f1014")))
    q = p.side("head", "bottom")
    q.fill("#0f1014")
    q.done()


# ------------------------------------------------------------------ more for the creator (2027-01-01): our own drawings, a few of them a nod

def rays(x, y, n, far, near, turn=-math.pi / 2):
    return [(x + (far if i % 2 == 0 else near) * math.cos(turn + i * math.pi / n), y + (far if i % 2 == 0 else near) * math.sin(turn + i * math.pi / n)) for i in range(n * 2)]


# scars
@part("scar_stitched")
def _(p):
    """Across the whole face under the eyes, sewn up by somebody in a hurry."""
    q = p.side("head", "front")
    pts = [(0, 6.05), (2.0, 5.55), (4, 5.35), (6.0, 5.65), (8, 5.45)]
    cut(q, pts, .24)
    for x, y in ((.5, 5.92), (1.4, 5.70), (2.4, 5.50), (5.4, 5.55), (6.4, 5.62), (7.3, 5.52)):
        q.stroke([(x - .08, y - .36), (x + .08, y + .36)], .10, .10, 3.6, .11)
    q.done()


head_scar("both_eyes", [(0, 4.15), (2.1, 4.5), (4, 4.2), (6.0, 4.55), (8, 4.3)], w=.30)
head_scar("lightning", [(5.2, .9), (4.75, 1.9), (5.5, 2.15), (4.95, 3.3)], w=.24)
head_scar("crescent", [(6.9, 4.9), (7.35, 5.8), (6.9, 6.8), (5.9, 7.3)], w=.26)
body_scar("chest_cross", "body", "front", [(1.3, 1.6), (4.2, 4.6), (6.9, 8.0)], [(6.8, 1.4), (4.0, 4.5), (1.5, 7.8)], w=.40)


@part("scar_throat")
def _(p):
    """Once all the way round the neck, just below the head."""
    for side in ("front", "right", "left", "back"):
        q = p.side("body", side)
        cut(q, [(0, .55), (q.w / 2, .75 if side == "front" else .5), (q.w, .55)], .26)
        for x in np.arange(.5, q.w, 1.0):
            q.stroke([(x, .25), (x + .08, 1.0)], .08, .08, 3.4, .10)
        q.done()


# marks
@face("mark_flame_mark", True)
def _(q):
    """An old burn that looks like a flame, over one brow."""
    q.poly([(4.9, 3.2), (4.7, 2.3), (5.2, 2.6), (5.1, 1.2), (5.8, 2.0), (6.0, .6), (6.6, 1.9), (7.1, 1.3), (7.1, 2.5), (7.5, 2.3), (7.0, 3.3), (6.0, 3.5)], "#8e2f2a")
    q.poly([(5.3, 3.1), (5.3, 2.5), (5.7, 2.7), (5.9, 1.7), (6.3, 2.6), (6.8, 2.3), (6.6, 3.1), (6.0, 3.3)], "#b9503f")


@face("mark_hunter_lines", True)
def _(q):
    for m in (lambda x: x, lambda x: 8 - x):
        q.poly([(m(.5), 5.2), (m(2.9), 5.55), (m(2.6), 5.85), (m(.7), 5.7)], "#b32630")
        q.stroke([(m(1.0), 5.35), (m(2.5), 5.62)], .05, .05, "#e2605c", .09)


@face("mark_star", True)
def _(q):
    q.poly(rays(6.5, 6.15, 5, .80, .34), "#2a1f4e")
    q.poly(rays(6.5, 6.15, 5, .58, .24), "#6a56c0")


@face("mark_scales")
def _(q):
    for m in (lambda x: x, lambda x: 8 - x):
        for i in range(3):
            for j in range(3 - i):
                x, y = .35 + .62 * j + .3 * (i % 2), 5.15 + .55 * i
                q.poly([(m(x - .28), y), (m(x), y - .22), (m(x + .28), y), (m(x), y + .42)], 2.4)
                q.poly([(m(x - .20), y), (m(x), y - .14), (m(x + .12), y), (m(x - .02), y + .24)], 1.1)


@face("mark_cracks")
def _(q):
    """Like a cup that fell once."""
    for pts in ([(8, 2.6), (7.0, 3.2), (6.9, 4.0)], [(8, 5.2), (7.0, 5.6), (6.5, 6.5), (5.6, 6.9), (5.3, 7.7)], [(6.5, 6.5), (7.1, 7.2), (6.9, 8)], [(7.0, 5.6), (6.2, 5.45)],
                [(0, 6.4), (.8, 6.7), (1.1, 7.4)], [(1.4, 0), (1.8, 1.0), (1.3, 1.9), (1.7, 2.6)]):
        q.stroke(pts, .16, .03, 3.3, .13)


@face("mark_two_moles")
def _(q):
    q.ell(2.25, 5.75, .14, .14, 3.6)
    q.ell(2.75, 6.05, .11, .11, 3.6)


@face("mark_cheek_stitches")
def _(q):
    for m in (lambda x: x, lambda x: 8 - x):
        pts = [(m(0), 6.2), (m(1.0), 6.55), (m(2.3), 6.75)]
        q.stroke(pts, .12, .12, 3.4, .13)
        for x, y in ((.45, 6.35), (1.05, 6.56), (1.7, 6.67)):
            q.stroke([(m(x - .03), y - .28), (m(x + .05), y + .28)], .09, .09, 3.6, .09)


# face paint
@face("paint_sun")
def _(q):
    q.ell(4, 2.3, .46, .46, SKIN)
    for i in range(8):
        a = i * math.pi / 4
        q.poly([(4 + .62 * math.cos(a - .22), 2.3 + .62 * math.sin(a - .22)), (4 + 1.15 * math.cos(a), 2.3 + 1.1 * math.sin(a)), (4 + .62 * math.cos(a + .22), 2.3 + .62 * math.sin(a + .22))], SKIN)


@face("paint_star_eye")
def _(q):
    q.poly(rays(5.95, 4.55, 5, 2.35, 1.15), SKIN)
    q.poly([(5.95, 4.55)] + rays(5.95, 4.55, 5, 2.35, 1.15)[1:6], SHADE)


@face("paint_tiger")
def _(q):
    for m in (lambda x: x, lambda x: 8 - x):
        for y0, x1, y1, t in ((2.3, 1.7, 2.9, .34), (3.1, 1.3, 3.5, .28), (5.5, 1.9, 5.7, .32), (6.3, 1.6, 6.25, .32), (7.1, 1.5, 6.8, .30)):
            q.poly([(m(0), y0 - t), (m(x1), y1), (m(0), y0 + t)], SKIN)
        q.poly([(m(3.5), .9), (m(3.9), .9), (m(3.9), 2.6)], SKIN)


@face("paint_fox")
def _(q):
    for m in (lambda x: x, lambda x: 8 - x):
        q.poly([(m(.2), 3.0), (m(1.4), 3.95), (m(3.3), 4.55), (m(3.0), 5.35), (m(1.6), 5.45), (m(.6), 4.8)], SKIN)
        q.stroke([(m(.3), 6.0), (m(1.7), 6.35)], .22, .04, SKIN, .18)
        q.stroke([(m(.5), 6.9), (m(1.7), 6.85)], .20, .04, SKIN, .16)
    q.poly([(3.55, 5.75), (4.45, 5.75), (4, 6.2)], SKIN)


@face("paint_kabuki")
def _(q):
    for m in (lambda x: x, lambda x: 8 - x):
        q.stroke([(m(3.3), 3.9), (m(2.2), 2.7), (m(.9), 1.6), (m(.4), .6)], .20, .30, SKIN, .46)
        q.stroke([(m(3.1), 5.3), (m(2.1), 5.85), (m(.9), 5.6), (m(0), 4.7)], .16, .24, SKIN, .38)
        q.stroke([(m(2.7), 6.3), (m(1.9), 7.0), (m(1.6), 8)], .14, .30, SKIN, .30)


@part("paint_split_face")
def _(p):
    """One half of the face, the other left as it is."""
    q = p.side("head", "front")
    q.poly([(4.0, 0), (8, 0), (8, 8), (3.9, 8), (4.15, 6), (3.85, 4), (4.1, 2)], SKIN)
    q.poly([(7.1, 0), (8, 0), (8, 8), (6.3, 8), (7.0, 6.2)], SHADE)
    q.done()
    q = p.side("head", "left")
    q.poly([(0, 0), (3.2, 0), (3.0, 3.0), (3.4, 5.5), (2.9, 8), (0, 8)], SHADE)
    q.done()


# tattoos
@part("tattoo_dragon_back")
def _(p):
    """A long one, winding up the whole back."""
    q = p.side("body", "back")
    way = [(1.4, 11.2), (3.6, 10.5), (6.3, 9.4), (6.5, 7.7), (4.2, 6.7), (1.8, 5.8), (1.5, 4.1), (3.4, 3.1), (5.0, 2.7)]
    q.stroke(way, .16, .95, SKIN, .95)
    q.stroke(way, .05, .34, 0, .30)
    for i in range(8):  # spines along it
        x, y = way[i][0] * .5 + way[i + 1][0] * .5, way[i][1] * .5 + way[i + 1][1] * .5
        q.poly([(x - .42, y - .30), (x + .02, y - 1.05), (x + .42, y - .30)], SKIN)
    q.poly([(4.6, 1.9), (5.9, 1.5), (7.2, 2.1), (7.3, 2.6), (6.5, 2.7), (7.0, 3.3), (5.9, 3.5), (4.8, 3.4)], SKIN)
    for pts in ([(5.2, 1.8), (4.5, .9), (4.3, .3)], [(5.8, 1.6), (5.6, .8), (5.8, .2)], [(6.9, 2.9), (7.5, 3.6), (7.3, 4.5)], [(6.0, 3.4), (6.3, 4.3), (5.9, 5.0)]):
        q.stroke(pts, .26, .06, SKIN, .20)
    q.ell(5.95, 2.25, .20, .16, 0)
    for x, y in ((2.6, 8.9), (6.9, 5.9), (.9, 7.4)):  # clouds
        for k in range(3):
            q.ring(x + .42 * k - .4, y + (.12 if k != 1 else -.1), .30, .13, SKIN)
    q.done()


@part("tattoo_tiger_stripes")
def _(p):
    def paint(q):
        for i in range(5):
            y = 1.3 + 1.9 * i
            q.poly([(0, y - .30), (q.w * .62, y + .22), (0, y + .30)], SKIN)
            q.poly([(q.w, y + .62), (q.w * .42, y + 1.12), (q.w, y + 1.18)], SKIN)
    for box in ("rarm", "larm"):
        p.each(box, paint)
    for side in ("front", "back"):
        q = p.side("body", side)
        for m in (lambda x: x, lambda x: 8 - x):
            for i in range(4):
                y = 2.0 + 2.1 * i
                q.poly([(m(0), y - .34), (m(2.5 - .35 * (i % 2)), y + .35), (m(0), y + .34)], SKIN)
        q.done()


@part("tattoo_number")
def _(p):
    """A number on the shoulder: nobody asks twice which one it was."""
    def paint(q):
        if not q.outer:
            return
        q.stroke([(1.1, 1.9), (1.1, 4.4)], .36, .36, SKIN, .36)
        q.stroke([(.75, 2.3), (1.1, 1.9)], .24, .24, SKIN, .24)
        q.stroke([(2.0, 2.4), (2.5, 1.95), (3.05, 2.35), (2.9, 3.1), (2.0, 4.25), (3.15, 4.25)], .32, .32, SKIN, .32)
        q.rect(.7, 4.85, 2.6, .18, SKIN)
    p.each("larm", paint, ("left",))


@part("tattoo_curse_lines")
def _(p):
    """Bands and hooks over the face, the chest and the wrists."""
    q = p.side("head", "front")
    for m in (lambda x: x, lambda x: 8 - x):
        q.stroke([(m(1.0), 5.55), (m(2.1), 5.95), (m(3.0), 5.75)], .05, .05, SKIN, .22)
        q.stroke([(m(0), 6.4), (m(1.0), 6.9), (m(1.3), 8)], .24, .10, SKIN, .26)
        q.stroke([(m(3.2), 1.3), (m(3.55), 2.2), (m(3.45), 3.0)], .06, .06, SKIN, .22)
    q.poly([(3.75, 7.35), (4.25, 7.35), (4, 8)], SKIN)
    q.done()
    q = p.side("body", "front")
    for m in (lambda x: x, lambda x: 8 - x):
        q.stroke([(m(0), 1.4), (m(1.7), 2.0), (m(3.1), 1.5), (m(3.6), .4)], .34, .12, SKIN, .32)
        q.stroke([(m(.5), 4.4), (m(2.0), 5.1), (m(3.5), 4.5)], .08, .08, SKIN, .30)
        q.stroke([(m(1.4), 9.9), (m(2.4), 8.7), (m(2.1), 7.5)], .22, .06, SKIN, .26)
    q.poly([(4, 5.6), (4.4, 6.6), (4, 7.8), (3.6, 6.6)], SKIN)
    q.done()
    for box in ("rarm", "larm"):
        def paint(q):
            q.rect(0, 8.6, q.w, .34, SKIN)
            q.rect(0, 9.5, q.w, .34, SKIN)
            q.rect(0, 2.9, q.w, .34, SKIN)
        p.each(box, paint)


@part("tattoo_wings")
def _(p):
    q = p.side("body", "back")
    for m in (lambda x: x, lambda x: 8 - x):
        q.stroke([(m(3.5), 2.4), (m(2.0), 1.1), (m(.3), 1.5)], .30, .18, SKIN, .34)
        for i in range(6):
            x0, x1 = 3.35 - .58 * i, 3.1 - .55 * i
            q.poly([(m(x0), 1.9 - .12 * i), (m(x0 - .50), 1.7 - .05 * i), (m(x1 - .30), 7.6 - .75 * i), (m(x1 + .05), 6.6 - .7 * i)], SKIN)
            q.stroke([(m(x0 - .24), 2.3), (m(x1 - .15), 6.4 - .7 * i)], .05, .05, 0, .09)
    q.done()


@part("tattoo_sun_chest")
def _(p):
    q = p.side("body", "front")
    q.ring(4, 3.6, 1.05, .22, SKIN)
    q.ell(4, 3.6, .62, .62, SKIN)
    for i in range(12):
        a = i * math.pi / 6
        far = 2.3 if i % 2 == 0 else 1.8
        q.poly([(4 + 1.3 * math.cos(a - .16), 3.6 + 1.3 * math.sin(a - .16)), (4 + far * math.cos(a), 3.6 + far * math.sin(a)), (4 + 1.3 * math.cos(a + .16), 3.6 + 1.3 * math.sin(a + .16))], SKIN)
    q.done()


@part("tattoo_throat_bands")
def _(p):
    for side in ("front", "right", "left", "back"):
        q = p.side("body", side)
        q.rect(0, .2, q.w, .28, SKIN)
        for x in np.arange(0, q.w, 1.0):
            q.poly([(x, .7), (x + 1, .7), (x + .5, 1.45)], SKIN)
        q.done()


# earrings
def card(q, x, m):
    """A paper card with a red sun over hills: as long as the jaw."""
    q.ell(x(3.85), 5.25, .15, .15, m[1])
    q.poly([(x(3.42), 5.5), (x(4.28), 5.5), (x(4.28), 7.85), (x(3.42), 7.85)], "#3a2a22")
    q.poly([(x(3.50), 5.58), (x(4.20), 5.58), (x(4.20), 7.77), (x(3.50), 7.77)], "#efe6d2")
    q.ell(x(3.85), 6.25, .26, .28, "#b8262a")
    q.poly([(x(3.50), 7.77), (x(3.50), 7.2), (x(3.75), 6.95), (x(4.0), 7.25), (x(4.20), 7.05), (x(4.20), 7.77)], "#3c5f6e")


def crystal(q, x, m):
    q.stroke([(x(3.85), 5.3), (x(3.85), 5.9)], .08, .08, m[1])
    q.poly([(x(3.85), 5.8), (x(4.14), 6.35), (x(3.95), 7.5), (x(3.75), 7.5), (x(3.56), 6.35)], "#1e5a72")
    q.poly([(x(3.85), 5.95), (x(4.04), 6.38), (x(3.90), 7.3), (x(3.68), 6.38)], "#58c8e4")
    q.poly([(x(3.85), 5.95), (x(3.90), 7.2), (x(3.68), 6.38)], "#c8f6ff")


def bars(q, x, m):
    for i in range(3):
        a = x(4.25 - .40 * i)
        q.poly([(a - .13, 5.3), (a + .13, 5.3), (a + .13, 6.9), (a - .13, 6.9)], m[2])
        q.poly([(a - .07, 5.38), (a + .07, 5.38), (a + .07, 6.8), (a - .07, 6.8)], m[1])
        q.poly([(a - .07, 5.38), (a, 5.38), (a, 6.5), (a - .07, 6.5)], m[0])


def plume(q, x, m):
    q.ell(x(3.85), 5.35, .17, .17, m[1])
    q.poly([(x(3.85), 5.5), (x(4.25), 6.2), (x(4.15), 7.3), (x(3.75), 7.95), (x(3.55), 7.0), (x(3.58), 6.1)], "#26323a")
    q.poly([(x(3.85), 5.6), (x(4.12), 6.25), (x(4.0), 7.0), (x(3.72), 6.9), (x(3.66), 6.15)], "#5f8a92")
    q.stroke([(x(3.85), 5.5), (x(3.85), 7.5)], .05, .03, "#d8e4e0", .07)


def crux(q, x, m):
    q.stroke([(x(3.85), 5.3), (x(3.85), 7.6)], .24, .24, m[2], .24)
    q.stroke([(x(3.42), 6.25), (x(4.28), 6.25)], .24, .24, m[2], .24)
    q.stroke([(x(3.85), 5.4), (x(3.85), 7.5)], .12, .12, m[0], .12)
    q.stroke([(x(3.50), 6.25), (x(4.20), 6.25)], .12, .12, m[0], .12)


def chains(q, x, m):
    for i in range(7):
        q.ring(x(3.85 - .03 * i), 5.4 + .36 * i, .17, .10, m[i % 2])
    for i in range(6):
        t = i / 5
        q.ring(x(3.95 + 1.0 * t), 5.4 - 1.5 * t + .9 * math.sin(math.pi * t), .15, .09, m[i % 2])
    q.ell(x(4.95), 3.9, .20, .20, m[1])


earring("cards", card, GOLD)
earring("crystals", crystal, STEEL)
earring("bars", bars, GOLD)
earring("feathers", plume, STEEL)
earring("crosses", crux, STEEL)
earring("chains", chains, STEEL)


# worn on the eyes
@part("wear_blindfold")
def _(p):
    """A band of cloth over both eyes and round the head (the wraps' colour)."""
    for s in ("front", "left", "back", "right"):
        q = p.side("head", s)
        m = q.mask([(0, 3.35), (4, 3.2), (8, 3.35), (8, 5.6), (4, 5.75), (0, 5.6)])
        q.poly([(0, 0), (8, 0), (8, 8), (0, 8)], SKIN, m)
        for y, c in ((3.62, .3), (4.35, 2.3), (4.5, .35), (5.1, 2.5), (5.42, 2.9)):
            q.stroke([(-.1, y), (2.5, y + .14), (5.4, y - .1), (8.1, y + .05)], .07, .07, c, .13, m)
        if s == "front":
            q.poly([(1.1, 5.0), (3.1, 4.9), (2.9, 5.35), (1.5, 5.4)], 2.0, m)
            q.poly([(6.9, 5.0), (4.9, 4.9), (5.1, 5.35), (6.5, 5.4)], 2.0, m)
        q.done()
    q = p.side("head", "back")
    q.poly([(3.3, 3.9), (4.7, 3.9), (4.9, 5.2), (3.1, 5.2)], SHADE)
    for x in (3.0, 4.5):
        q.poly([(x, 5.0), (x + .8, 5.0), (x + (.9 if x > 4 else -.1), 7.9), (x + (.2 if x > 4 else -.8), 7.6)], SKIN)
    q.done()


@part("wear_monocle", True)
def _(p):
    q = p.side("head", "front")
    a = np.linspace(0, 2 * np.pi, 21)[:-1]
    glass(q, [(5.95 + 1.30 * math.cos(t), 4.6 + 1.10 * math.sin(t)) for t in a], "#b07a26")
    q.stroke([(5.3, 4.35), (5.75, 3.95)], .10, .10, "#ffffff", .14, soft=200)
    for i in range(6):
        q.ring(7.15 + .12 * i, 5.0 + .42 * i, .14, .08, "#f0c860" if i % 2 else "#b07a26")
    q.done()


@part("wear_goggles", True)
def _(p):
    q = p.side("head", "front")
    q.rect(0, 4.0, 8, 1.1, "#2a2622")
    for m in (lambda x: x, lambda x: 8 - x):
        q.poly([(m(.55), 3.7), (m(3.35), 3.7), (m(3.6), 4.6), (m(3.1), 5.65), (m(.9), 5.65), (m(.45), 4.7)], "#4a3a2a")
        q.poly([(m(.85), 3.95), (m(3.12), 3.95), (m(3.28), 4.6), (m(2.9), 5.38), (m(1.08), 5.38), (m(.78), 4.7)], "#15181c")
        q.poly([(m(1.0), 4.08), (m(3.0), 4.08), (m(3.12), 4.6), (m(2.8), 5.25), (m(1.2), 5.25), (m(.95), 4.7)], "#e09a34", soft=150)
    for x in (1.5, 5.5):
        q.poly([(x, 4.15), (x + .6, 4.15), (x - .05, 5.1), (x - .35, 4.85)], "#ffe6b0", soft=170)
    q.done()
    for s in ("left", "right", "back"):
        q = p.side("head", s)
        q.rect(0, 4.0, 8, 1.1, "#2a2622")
        q.rect(0, 4.15, 8, .16, "#564c42")
        q.done()


@part("wear_lens", True)
def _(p):
    """One green glass before their left eye, and the little machine at the ear that fills it with numbers."""
    q = p.side("head", "front")
    pts = [(4.55, 3.7), (7.7, 3.55), (8, 3.7), (8, 5.3), (7.2, 5.6), (4.9, 5.35)]
    glass(q, pts, "#2b3a34", tint="#58e08a", soft=95)
    q.stroke([(5.0, 4.0), (6.2, 3.92)], .09, .09, "#e2ffe8", .11, soft=220)
    for i, w in enumerate((.9, .6, .75)):
        q.rect(6.5, 4.15 + .30 * i, w, .12, "#d8ffe0", soft=210)
    q.done()
    q = p.side("head", "left")
    q.poly([(0, 3.7), (2.6, 3.9), (2.6, 4.9), (0, 5.2)], "#7e8794")
    q.poly([(2.2, 3.2), (4.9, 3.0), (5.3, 3.6), (5.3, 5.4), (4.8, 5.9), (2.4, 5.7)], "#3f4754")
    q.poly([(2.5, 3.5), (4.7, 3.35), (5.0, 3.7), (5.0, 5.2), (4.6, 5.55), (2.6, 5.4)], "#98a2b0")
    q.ell(3.8, 4.45, .62, .62, "#3f4754")
    q.ell(3.8, 4.45, .40, .40, "#d8413c")
    q.done()


@part("wear_thin_shades", True)
def _(p):
    def lens(q, m):
        a = np.linspace(0, 2 * np.pi, 21)[:-1]
        q.poly([(m(2.05) + 1.10 * math.cos(t), 4.65 + .92 * math.sin(t)) for t in a], "#8a909c")
        q.poly([(m(2.05) + .96 * math.cos(t), 4.65 + .78 * math.sin(t)) for t in a], "#121216")
        q.stroke([(m(2.05) - .5, 4.75), (m(2.05) + .05, 4.1)], .08, .08, "#6a7488", .18)
    frames(p, lens, c="#8a909c", light="#dfe4ea", y=4.3)


def main():
    want = sys.argv[1:]
    n = 0
    for name, (fn, raw) in PARTS.items():
        if want and not any(name.startswith(w) for w in want):
            continue
        p = Part(raw)
        fn(p)
        p.save(name)
        n += 1
    print("wrote %d parts to %s" % (n, OUT))


if __name__ == "__main__":
    main()
