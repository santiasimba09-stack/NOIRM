#!/usr/bin/env python3
"""The training wave's things in the hand (docs/WAVE_TRAINING.md): icons, item models and recipes of weights, posts, the run flag, leaping hemp and 28 dishes.

    python3 tools/weapongen/gen_gym_items.py        after lifts.py and posts.py
"""
import json
import os
import sys

import numpy as np
from PIL import Image

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from gen_item_icons import OUT, Paint, S, ink, photo  # noqa: E402

A, D = "src/main/resources/assets/noirm", "src/main/resources/data/noirm"
SOLID = {"lift_lock": (8, 25, 0), "lift_ring": (0, 30, 0), "lift_stone": (14, 24, 0), "lift_bar": (12, 35, 14), "lift_hammer": (0, 20, -45), "post_wood": (14, 28, 0), "post_stone": (14, 28, 0),
         "post_iron": (14, 28, 0), "post_man": (14, 40, 0), "post_target": (8, 24, 0), "post_log": (14, 40, 8), "post_puppet": (10, 24, 0), "post_straw": (8, 20, 0)}
TURN = {"training_dummy": "post_straw"}


def hx(c):
    return np.array([int(c[i:i + 2], 16) for i in (1, 3, 5)], float)


# ------------------------------------------------------------------ dishes

def bowl(p, tone="#7a2e24", inside="#e9dcc0"):
    """A lacquered bowl seen from a little above; what is in it goes on after."""
    p.put(((p.x - 32) / 25) ** 2 + ((p.y - 34) / 21) ** 2 < 1, .55 + .5 * np.clip((40 - p.x) / 40 + .3, 0, 1) - (p.y - 34) * .008, tone)
    p.put((np.abs(p.x - 32) < 11) & (p.y > 52) & (p.y < 58), .7, tone)
    p.put(((p.x - 32) / 25) ** 2 + ((p.y - 29) / 10.5) ** 2 < 1, 1.0, "#c9824a" if tone == "#7a2e24" else "#a9b6c6")
    p.put(((p.x - 32) / 23) ** 2 + ((p.y - 29.5) / 9) ** 2 < 1, .95, inside)
    p.put((((p.x - 32) / 24) ** 2 + ((p.y - 34) / 20) ** 2 < 1) & (np.abs(p.y - 45) < 1.4), .95, "#d9a441")
    return p


def plate(p, tone="#dfe3e0"):
    p.put(((p.x - 32) / 28) ** 2 + ((p.y - 45) / 11) ** 2 < 1, .72, tone)
    p.put(((p.x - 32) / 28) ** 2 + ((p.y - 43) / 10.5) ** 2 < 1, 1.0, tone)
    p.put(((p.x - 32) / 21) ** 2 + ((p.y - 43) / 7) ** 2 < 1, .88, tone)
    return p


def grains(p, cx, cy, rx, ry, n, tones, seed=1, size=1.6):
    r = np.random.default_rng(seed)
    for i in range(n):
        t, d = r.uniform(0, 6.28), np.sqrt(r.uniform(0, 1))
        x, y = cx + rx * d * np.cos(t), cy + ry * d * np.sin(t)
        a = r.uniform(0, 3.14)
        p.bar(x - np.cos(a) * size, y - np.sin(a) * size * .7, x + np.cos(a) * size, y + np.sin(a) * size * .7, 1.05, .9, tones[i % len(tones)], True)
    return p


def egg(p, cx, cy, k=1.0):
    p.ball(cx, cy, 8.5 * k, 6.8 * k, "#fbf6ea", 1.0)
    return p.ball(cx + .6 * k, cy - .4 * k, 4.4 * k, 3.7 * k, "#f2a02c")


def steam(p):
    for x, h in ((22, 5), (33, 2), (43, 6)):
        p.bar(x, 15, x + 2.5, 9, .9, .7, "#f4f1ea", True).bar(x + 2.5, 9, x + .6, h, .7, .4, "#f4f1ea", True)
    return p


def boiled_egg(p):
    p.ball(25, 34, 15, 18, "#fbf7ee")
    return egg(p, 44, 43, 1.75)


def rolled_omelette(p):
    plate(p)
    for i, x in enumerate((14, 27, 40)):
        p.bar(x, 42, x + 8, 26, 7.5, 7.5, "#f3c64e")
        p.ring(x + 8.5, 25.5, 6.4, 6.4, .8, "#c98a2a").ring(x + 8.5, 25.5, 3.4, 3.4, .8, "#c98a2a").ball(x + 8.5, 25.5, 1.4, 1.4, "#c98a2a")
    return p.bar(50, 45, 58, 40, 2.6, 2.0, "#7fa04a")


def fried_chicken(p):
    plate(p, "#cfd6d8")
    p.ball(18, 46, 8, 3, "#6f9a3c")
    for i, (x, y, r) in enumerate(((20, 36, 10), (43, 37, 10.5), (32, 26, 11), (32, 41, 9.5))):
        p.ball(x, y, r, r * .88, "#b8692a")
        grains(p, x, y, r * .8, r * .7, 9, ("#e0a04e", "#8a4518", "#d08a3a"), i + 3, 1.2)
    return p.ball(50, 48, 5, 3.6, "#f1df5a")


def chicken_skewer(p):
    for k in (0, 1):
        d = k * 13
        p.bar(8 + d, 58, 42 + d, 6, 1.2, 1.0, "#d8b981")
        for i in range(4):
            x, y = 17 + d + i * 6.4, 44 - i * 9.8
            p.ball(x, y, 6.6, 5.4, "#a9551f" if i != 1 else "#7fa04a").ball(x - 1.6, y - 1.8, 2.6, 1.4, "#e2a159" if i != 1 else "#b7cf78")
    return p


def grilled_eel(p):
    p.put((np.abs(p.x - 32) < 27) & (np.abs(p.y - 38) < 15), .8, "#2a1a16")
    p.put((np.abs(p.x - 32) < 24) & (np.abs(p.y - 37) < 12), 1.0, "#f4efe2")
    for y in (30, 40):
        p.bar(9, y + 1, 55, y - 1, 5.4, 5.4, "#7e3b16")
        for x in range(12, 54, 5):
            p.bar(x, y - 3, x + 2, y + 3, .7, .7, "#4a1e0b", True)
        p.bar(12, y - 2, 50, y - 3, .8, .5, "#d98d45", True)
    return p


def sashimi(p):
    p.put((np.abs(p.x - 32) < 28) & (np.abs(p.y - 44) < 7), .85, "#8a6238").put((np.abs(p.x - 32) < 28) & (np.abs(p.y - 39) < 4), 1.05, "#c0925a")
    for i, c in enumerate(("#f0815a", "#f0815a", "#b8263a", "#b8263a", "#f3d9d2")):
        x = 11 + i * 9.4
        p.bar(x, 40, x + 7, 22, 5, 5, c)
        for k in range(3):
            p.bar(x + 1 + k * 2, 36 - k * 4, x + 5 + k * 1.6, 33 - k * 4, .6, .4, "#ffd9c4" if i < 2 else "#e0818a", True)
    return p.ball(53, 45, 4, 3, "#a9c65a")


def salmon_rice_ball(p):
    p.put((p.y > 12) & (p.y < 53) & (np.abs(p.x - 32) < 5 + (p.y - 12) * .55), .82 + .25 * np.clip((38 - p.x) / 30, 0, 1), "#f6f2e6")
    grains(p, 32, 38, 17, 11, 40, ("#ffffff", "#e6dfcb", "#d8cfb6"), 6)
    p.put((np.abs(p.x - 32) < 9) & (p.y > 37) & (p.y < 54), .85, "#1f2b24")
    return p.ball(32, 26, 5.5, 4, "#f0815a").ball(30.5, 25, 2, 1.2, "#ffc3a4")


def tofu(p):
    plate(p, "#5f7484")
    p.put((np.abs(p.x - 32) < 16) & (p.y > 28) & (p.y < 46), .86, "#f7f1e2").put((np.abs(p.x - 32 - (28 - p.y) * .4) < 16) & (p.y > 20) & (p.y <= 28), 1.08, "#fffaf0")
    for x, y in ((28, 24), (33, 22.5), (38, 25), (31, 26)):
        p.ring(x, y, 1.9, 1.4, .8, "#6fae3e")
    return p.bar(20, 44, 46, 45, 1.4, 1.4, "#6b3a1c", True)


def green_beans(p):
    bowl(p, "#33485f", "#4f7a34")
    for i, (x, y, a) in enumerate(((18, 26, .3), (30, 22, -.4), (42, 25, .5), (24, 31, -.2), (37, 31, .1), (47, 30, -.6), (31, 27, .9))):
        dx, dy = np.cos(a) * 8, np.sin(a) * 5
        p.bar(x - dx, y - dy, x + dx, y + dy, 2.8, 2.2, "#7cb342" if i % 2 else "#93c552")
        for k in (-.5, 0, .5):
            p.ball(x + dx * k, y + dy * k - .6, 1.6, 1.4, "#b9dc7a")
    return p


def gyoza(p):
    plate(p)
    for i in range(5):
        x = 13 + i * 9
        p.ball(x + 1, 36, 8, 9.5, "#ecd9ae").ball(x + 1, 42, 7, 4, "#b8772f")
        for k in range(4):
            p.bar(x - 4 + k * 2.6, 29, x - 3 + k * 2.4, 34, .6, .3, "#b59a63", True)
    return p.ball(54, 48, 5, 3.2, "#6b2a17")


def takoyaki(p):
    p.put((np.abs(p.x - 32) < 27) & (p.y > 38) & (p.y < 52), .9, "#c9a468")
    for i, (x, y) in enumerate(((15, 37), (32, 39), (49, 37), (23, 28), (41, 28))):
        p.ball(x, y, 9.6, 9, "#c37a30").ball(x, y - 2.5, 7.8, 5.6, "#5e2812")
        p.bar(x - 6, y - 4, x + 5, y - 1.5, .9, .9, "#fff5d6", True).bar(x - 4, y - .5, x + 6, y - 5, .8, .8, "#fff5d6", True)
        grains(p, x, y - 3, 5, 3, 4, ("#6fae3e", "#3f7a2c"), i, .8)
    return p.bar(49, 34, 58, 10, .9, .8, "#d8b981")


def cabbage_pancake(p):
    p.put(((p.x - 32) / 28) ** 2 + ((p.y - 38) / 17) ** 2 < 1, .8, "#2b2a2f")
    p.put(((p.x - 32) / 25) ** 2 + ((p.y - 36) / 14.5) ** 2 < 1, .95, "#c98a3c").put(((p.x - 32) / 23) ** 2 + ((p.y - 34) / 12.5) ** 2 < 1, .95, "#6a2c14")
    for k in range(5):
        p.bar(12 + k * 8, 26, 20 + k * 7, 43, .9, .9, "#fff5d6", True)
    grains(p, 32, 33, 17, 8, 14, ("#7cb342", "#4e8f2f"), 4, 1.1)
    return grains(p, 32, 32, 15, 7, 9, ("#f1c9a6", "#e29a77"), 5, 2.0)


def mochi(p):
    p.ball(20, 41, 14, 11, "#f7d9dc").ball(43, 41, 14, 11, "#e4efd0").ball(32, 27, 14, 11, "#fbf7ef")
    return grains(p, 32, 34, 22, 14, 14, ("#ffffff", "#f5e9e2"), 8, .6)


def sweet_potato(p):
    p.ball(32, 36, 27, 14, "#7d2947").ball(41, 31, 13, 9, "#8f3556")
    p.put((((p.x - 43) / 11) ** 2 + ((p.y - 31) / 10) ** 2 < 1), 1.0, "#f3b63c").ball(44, 30, 7, 6, "#ffd76a")
    steam(p)
    return p.bar(12, 34, 24, 28, .8, .4, "#b05a78", True)


def melon_bread(p):
    p.ball(32, 36, 24, 19, "#e8bd62")
    for k in range(-2, 3):
        p.bar(32 + k * 9 - 6, 20 + abs(k) * 3, 32 + k * 9 + 5, 52 - abs(k) * 3, .9, .9, "#b9822f", True).bar(32 + k * 9 + 6, 20 + abs(k) * 3, 32 + k * 9 - 5, 52 - abs(k) * 3, .9, .9, "#b9822f", True)
    return grains(p, 30, 30, 16, 9, 18, ("#fff1c2", "#fff8de"), 9, .7)


def noodles(p, tone, dark, broth, n=9):
    bowl(p, inside=broth)
    for k in range(n):
        x = 13 + k * 38 / (n - 1)
        p.ring(x, 29, 7, 5.5, 1.1, tone if k % 2 else dark, 180, 360)
    return p


def buckwheat_noodles(p):
    noodles(p, "#9c7a5a", "#7f6045", "#5a3a22", 11)
    for x, y in ((24, 26), (33, 30), (41, 25), (29, 31)):
        p.ring(x, y, 2, 1.5, .9, "#7cb342")
    p.bar(40, 34, 50, 22, 2.8, 2.8, "#1f2b24", True)
    return steam(p)


def thick_noodles(p):
    noodles(p, "#fbf3dc", "#e2d5b0", "#b98544", 7)
    p.ball(24, 27, 6, 4, "#f7f2ee").ring(24, 27, 3.4, 2.2, .9, "#e2738a").bar(36, 32, 50, 25, 4.2, 4.2, "#d99a4e")
    return steam(p)


def miso_soup(p):
    bowl(p, inside="#b87a3a")
    for x, y in ((22, 28), (31, 32), (40, 27), (33, 25)):
        p.bar(x - 2.6, y, x + 2.6, y, 2.4, 2.4, "#fbf4e4", True)
    p.bar(25, 33, 30, 30, 1.6, 1.2, "#2f5c3a").bar(43, 32, 47, 30, 1.6, 1.2, "#2f5c3a").ring(27, 25, 1.8, 1.3, .7, "#7cb342")
    return steam(p)


def rice_top(p, heap=0):
    bowl(p, inside="#f6f1e4")
    p.put((((p.x - 32) / 21) ** 2 + ((p.y - 28 + heap) / (9 + heap)) ** 2 < 1) & (p.y < 34), 1.0, "#f6f1e4")
    return grains(p, 32, 28 - heap * .6, 19, 6 + heap * .8, 36, ("#ffffff", "#e6dfcb", "#d8cfb6"), 12)


def beef_bowl(p):
    rice_top(p, 3)
    for i, (x, y) in enumerate(((20, 25), (30, 20), (41, 23), (26, 29), (37, 29), (46, 28))):
        p.ball(x, y, 7.5, 3.8, "#8a4a28" if i % 2 else "#74381c").bar(x - 5, y - .8, x + 4, y - 1.8, .9, .5, "#c98f62", True)
    return egg(p, 33, 25, .8).ball(47, 24, 2.6, 2, "#d8402f")


def cutlet_bowl(p):
    rice_top(p, 3)
    for i in range(4):
        x = 15 + i * 9
        p.bar(x, 30, x + 5, 16, 4.6, 4.6, "#c98232").bar(x + 1.4, 29, x + 6, 17, 1.5, 1.5, "#f0d6b4", True)
    grains(p, 32, 27, 17, 5, 10, ("#fff3b8", "#f5c542"), 3, 2.4)
    return p.ring(30, 24, 2, 1.5, .9, "#7cb342").ring(39, 27, 2, 1.5, .9, "#7cb342")


def egg_on_rice(p):
    rice_top(p, 5)
    egg(p, 32, 20, 1.35)
    return p.bar(22, 26, 40, 29, .9, .5, "#5a2c14", True)


def winter_stew(p):
    p.put(((p.x - 32) / 28) ** 2 + ((p.y - 38) / 18) ** 2 < 1, .7 + .3 * np.clip((36 - p.x) / 30, 0, 1), "#3c3a40")
    p.bar(3, 36, 9, 34, 3, 3, "#2a282d").bar(55, 34, 61, 36, 3, 3, "#2a282d")
    p.put(((p.x - 32) / 25) ** 2 + ((p.y - 31) / 10.5) ** 2 < 1, .95, "#c08a4c")
    p.bar(14, 32, 22, 24, 4, 4, "#e9f0c8").bar(20, 34, 26, 26, 3.4, 3.4, "#9cc25a").ball(33, 27, 6, 4.4, "#6b4326").bar(30, 27, 36, 27, .8, .8, "#f3e2c6", True)
    p.bar(41, 31, 48, 26, 3.6, 3.6, "#f7f0e0").ball(44, 34, 4.4, 3, "#f08a3c").ball(27, 36, 4, 2.8, "#f0815a").ball(36, 35, 4.6, 3, "#f5efe2").ring(36, 35, 2.6, 1.6, .7, "#e2738a")
    return steam(p)


def snapping_turtle_soup(p):
    bowl(p, "#33485f", "#8a5a28")
    p.ball(33, 27, 13, 8, "#4f5a34")
    for x, y in ((27, 25), (34, 23), (40, 27), (32, 30)):
        p.ring(x, y, 3.6, 2.5, .7, "#2e361d")
    p.ball(49, 27, 4.4, 3.4, "#7c8a50").ball(51, 26, .9, .9, "#15120e").ball(18, 30, 4.2, 2.6, "#7c8a50").ring(24, 33, 1.8, 1.2, .8, "#7cb342")
    return steam(p)


def red_bean_soup(p):
    bowl(p, inside="#5a1f1c")
    grains(p, 32, 29, 19, 6.5, 22, ("#7c2e28", "#8f3d34"), 5, 1.5)
    return steam(p.ball(26, 28, 6.4, 4.8, "#fbf7ef").ball(39, 29, 6.4, 4.8, "#fbf7ef"))


def fire_curry(p):
    rice_top(p)
    p.put((((p.x - 38) / 17) ** 2 + ((p.y - 28) / 8.5) ** 2 < 1), .95, "#a8200e")
    p.ball(33, 27, 4, 3, "#d85a1e").ball(43, 30, 4.4, 3, "#7a2a12").ball(41, 24, 3.4, 2.4, "#f0b03a")
    p.bar(46, 27, 54, 19, 2.6, .8, "#e8291c").bar(53, 20, 55, 16, .9, .7, "#4e8f2f")
    for x, y, h in ((26, 17, 13), (35, 14, 12), (43, 13, 9)):
        p.ball(x, y, 4.2, h * .6, "#f07a1e").ball(x, y + 2, 2.4, h * .4, "#ffd45a")
    return p


def meat_mountain(p):
    plate(p, "#c9a468")
    for i, (x, y, r) in enumerate(((16, 40, 10), (32, 42, 11), (48, 40, 10), (23, 29, 10), (41, 29, 10), (32, 18, 10))):
        p.ball(x, y, r, r * .85, "#9a4a22" if i % 2 else "#b05a28").ball(x - 2.5, y - 3, r * .45, r * .3, "#dc9a5c")
        p.bar(x + r * .5, y - r * .4, x + r * 1.05, y - r * .95, 1.6, 1.6, "#f4ead4").ball(x + r * 1.1, y - r, 2.2, 1.8, "#fbf6ea")
    return p


def honey_lemons(p):
    p.put((np.abs(p.x - 32) < 17) & (p.y > 18) & (p.y < 56), .85 + .2 * np.clip((30 - p.x) / 20, -.6, 1), "#f0b63a")
    for x, y in ((25, 28), (38, 31), (27, 41), (39, 45), (31, 51)):
        p.ball(x, y, 7, 5.6, "#f7e35a").ring(x, y, 5.6, 4.4, .9, "#fff8cf")
        for a in (0, 1.05, 2.1):
            p.bar(x - 4 * np.cos(a), y - 3.2 * np.sin(a), x + 4 * np.cos(a), y + 3.2 * np.sin(a), .5, .5, "#fff8cf", True)
    p.bar(20, 25, 20, 52, 1, .7, "#fff3c9", True)
    return p.put((np.abs(p.x - 32) < 15) & (p.y > 8) & (p.y < 18), .85, "#a8743c").put((np.abs(p.x - 32) < 18) & (np.abs(p.y - 17) < 1.8), 1.0, "#d8b981")


def giant_drumstick(p):
    p.bar(16, 50, 30, 36, 3.4, 3.4, "#f4ead4").ball(12, 50, 5, 4.4, "#fbf6ea").ball(16, 55, 5, 4.4, "#fbf6ea")
    p.ball(40, 25, 20, 18, "#a4511f").ball(30, 36, 9, 8, "#8f441a").ball(35, 18, 9, 6, "#d98d45")
    return p.bar(47, 14, 56, 25, 1, .6, "#6e2f10", True).bar(38, 34, 50, 37, 1, .6, "#6e2f10", True).bar(44, 21, 52, 30, .9, .5, "#6e2f10", True)


M, N = "minecraft:", "noirm:"
RICE = N + "steamed_rice"
DISHES = {  # picture, what goes in, how many
    boiled_egg: ((M + "egg", M + "egg", M + "water_bucket"), 2), rolled_omelette: ((M + "egg", M + "egg", M + "sugar"), 1), fried_chicken: ((M + "cooked_chicken", M + "wheat", M + "egg"), 1),
    chicken_skewer: ((M + "cooked_chicken", M + "stick", M + "stick"), 2), grilled_eel: ((N + "grilled_fish", RICE, M + "sugar", M + "honey_bottle"), 1),
    sashimi: ((M + "salmon", M + "cod", M + "dried_kelp"), 1), salmon_rice_ball: ((RICE, M + "cooked_salmon", M + "dried_kelp"), 2), tofu: ((M + "wheat_seeds", M + "wheat_seeds", M + "water_bucket"), 1),
    green_beans: ((M + "wheat_seeds", M + "melon_seeds", M + "pumpkin_seeds"), 2), gyoza: ((M + "wheat", M + "cooked_porkchop", M + "carrot"), 2), takoyaki: ((M + "wheat", M + "egg", M + "ink_sac"), 2),
    cabbage_pancake: ((M + "wheat", M + "egg", M + "beetroot", M + "cooked_porkchop"), 1), mochi: ((RICE, M + "sugar"), 2), sweet_potato: ((M + "baked_potato", M + "sugar"), 1),
    melon_bread: ((M + "wheat", M + "wheat", M + "melon_slice", M + "sugar"), 2), buckwheat_noodles: ((M + "bowl", M + "wheat", M + "wheat_seeds", M + "dried_kelp"), 1),
    thick_noodles: ((M + "bowl", M + "wheat", M + "wheat", M + "egg"), 1), miso_soup: ((M + "bowl", N + "tofu", M + "dried_kelp"), 1), beef_bowl: ((M + "bowl", RICE, M + "cooked_beef", M + "egg"), 1),
    cutlet_bowl: ((M + "bowl", RICE, M + "cooked_porkchop", M + "egg", M + "wheat"), 1), egg_on_rice: ((M + "bowl", RICE, M + "egg"), 1),
    winter_stew: ((M + "bowl", N + "tofu", M + "cooked_beef", M + "brown_mushroom", M + "carrot", N + "grilled_fish"), 2),
    snapping_turtle_soup: ((M + "bowl", M + "scute", M + "cooked_beef", M + "carrot"), 1), red_bean_soup: ((M + "bowl", N + "mochi", M + "cocoa_beans", M + "sugar"), 1),
    fire_curry: ((M + "bowl", RICE, M + "blaze_powder", M + "cooked_beef", M + "carrot"), 1), meat_mountain: ((M + "bowl", M + "cooked_beef", M + "cooked_porkchop", M + "cooked_chicken", M + "cooked_mutton", N + "giant_drumstick"), 1),
    honey_lemons: ((M + "honey_bottle", M + "glow_berries", M + "sugar"), 2), giant_drumstick: ((M + "cooked_chicken", M + "cooked_chicken", M + "bone", M + "honey_bottle"), 1),
}
RECIPES = {
    "lift_lock": ("SS", "SS", {"S": M + "smooth_stone"}), "lift_ring": ("III", "I I", "III", {"I": M + "iron_ingot"}), "lift_stone": ("RCR", "CCC", "RCR", {"C": M + "cobblestone", "R": M + "string"}),
    "lift_hammer": ("SSS", " L ", " L ", {"S": M + "smooth_stone", "L": M + "stick"}), "post_wood": ("RLR", " L ", " L ", {"L": M + "spruce_log", "R": M + "string"}),
    "post_log": ("LLL", "R R", "LGL", {"L": M + "stick", "R": M + "lead", "G": M + "spruce_log"}), "post_target": ("SHS", "S S", {"S": M + "stick", "H": M + "target"}),
    "post_man": (" L ", "SLS", "SLS", {"L": M + "oak_log", "S": M + "stick"}), "run_flag": ("RW", "S ", "S ", {"R": M + "red_wool", "W": M + "white_wool", "S": M + "stick"}),
}


def slot():
    shape = """
................
....########....
...#oooooooo#...
...#oo####oo#...
...#o#....#o#...
..####....####..
.#oooo#..#oooo#.
.#oooo#..#oooo#.
.######..######.
.#oooo#..#oooo#.
.#oooo#..#oooo#.
.######..######.""".strip("\n").split("\n")
    out = np.zeros((16, 16, 4), np.uint8)
    for y, row in enumerate(shape):
        for x, c in enumerate(row):
            if c != ".":
                out[y + 2, x] = (0x55, 0x55, 0x55, 255) if c == "#" else (0x73, 0x73, 0x73, 255)
    Image.fromarray(out).save(os.path.join(OUT, "wear/slot_weights.png"))


def weights():
    """A pair of leg weights: iron bars in leather, buckled."""
    p = Paint(31)
    for x in (18, 45):
        p.put((np.abs(p.x - x) < 11) & (np.abs(p.y - 33) < 22), .55 + .55 * np.clip(1 - np.abs(p.x - x + 3) / 12, 0, 1), "#6a4a2e")
        for k in (-6.6, 0, 6.6):
            p.bar(x + k, 14, x + k, 52, 2.7, 2.7, "#7d8694")
            p.bar(x + k - 1, 16, x + k - 1, 50, .6, .4, "#c8d0dc", True)
        for y in (21, 44):
            p.put((np.abs(p.x - x) < 12) & (np.abs(p.y - y) < 2.6), .9, "#3b2618")
            p.put((np.abs(p.x - x - 2) < 3) & (np.abs(p.y - y) < 2.2), 1.1, "#d9b24a").put((np.abs(p.x - x - 2) < 1.6) & (np.abs(p.y - y) < 1), .5, "#3b2618")
    return p.done()


def hemp():
    """The plant: the upper half of the block picture is its tip, the lower half a piece of stalk that repeats."""
    W, H = 64, 128
    r = np.random.default_rng(5)
    out = np.zeros((H, W, 4))
    yy, xx = np.mgrid[0:H, 0:W] + .5

    def leaf(x0, y0, a, l, w, tone):
        dx, dy = np.cos(a), np.sin(a)
        s, t = (xx - x0) * dx + (yy - y0) * dy, -(xx - x0) * dy + (yy - y0) * dx
        half = w * np.sin(np.pi * np.clip(s / l, 0, 1) ** .7) * (1 + .22 * (np.floor(s / 1.6) % 2))
        on = (s > 0) & (s < l) & (np.abs(t) < half)
        k = np.where(np.abs(t) < .6, 1.25, np.where(t < 0, 1.02, .74)) + r.normal(0, .05, xx.shape)
        out[on] = np.concatenate([(hx(tone) * k[..., None]).clip(0, 255), np.full((H, W, 1), 255.)], -1)[on]

    def fan(x, y, a, size):
        for k in (-2, 2, -1, 1, 0):
            leaf(x, y, a + k * .46, size * (1 - .16 * abs(k)), 2.5, ("#5d9440", "#4b8034", "#73ab4e")[abs(k) % 3])

    def stalk(y0, y1, w):
        on = (yy >= y0) & (yy < y1) & (np.abs(xx - 32) < w)
        k = 1.15 - np.abs(xx - 30.5) * .16
        out[on] = np.concatenate([(hx("#7d9a4c") * k[..., None]).clip(0, 255), np.full((H, W, 1), 255.)], -1)[on]
    stalk(64, 128, 2.6)
    stalk(16, 64, 2.2)
    for y, s in ((120, 1), (104, -1), (88, 1), (74, -1)):
        fan(32 + s * 2, y, -.35 if s > 0 else np.pi + .35, 25)
    for y, s in ((58, 1), (46, -1), (35, 1), (26, -1)):
        fan(32 + s * 1.5, y, -.6 if s > 0 else np.pi + .6, 16 + (y - 26) * .25)
    fan(32, 20, -np.pi / 2, 18)
    im = np.array(ink(Image.fromarray(out.astype(np.uint8), "RGBA")))
    im[:2, :, 3] = 0                                                         # the ink line comes round from the other end
    im = Image.fromarray(im)
    im.save(os.path.join(A, "textures/block/leaping_hemp.png"))
    return im.crop((0, 0, 64, 64))


def write(path, data):
    os.makedirs(os.path.dirname(path), exist_ok=True)
    with open(path, "w") as f:
        json.dump(data, f, indent=2)
        f.write("\n")


def item(name, im):
    im.save(os.path.join(OUT, name + ".png"))
    write(os.path.join(A, "models/item", name + ".json"), {"parent": "minecraft:item/generated", "textures": {"layer0": "noirm:item/" + name}})


def main():
    for name, turn in SOLID.items():
        if name != "post_straw":
            item(name, photo(name, turn))
    item("training_dummy", photo("post_straw", SOLID["post_straw"]))
    item("run_flag", photo("post_flag", (6, 20, 0)))
    item("training_weights", weights())
    item("leaping_hemp", hemp())
    slot()
    for i, (paint, (into, n)) in enumerate(DISHES.items()):
        name = paint.__name__
        item(name, paint(Paint(500 + i)).done())
        write(os.path.join(D, "recipes", name + ".json"), {"type": "minecraft:crafting_shapeless", "category": "misc", "ingredients": [{"item": x} for x in into], "result": {"item": N + name, "count": n}})
    for name, r in RECIPES.items():
        write(os.path.join(D, "recipes", name + ".json"), {"type": "minecraft:crafting_shaped", "category": "equipment", "pattern": list(r[:-1]), "key": {k: {"item": v} for k, v in r[-1].items()},
                                                          "result": {"item": N + name}})
    write(os.path.join(A, "blockstates/run_flag.json"), {"variants": {"facing=%s" % f: {"model": "noirm:block/run_flag", "y": y} for f, y in (("north", 180), ("east", 270), ("south", 0), ("west", 90))}})
    write(os.path.join(A, "models/block/run_flag.json"), {"loader": "forge:obj", "model": "noirm:models/item/3d/post_flag.obj", "flip_v": True, "render_type": "minecraft:cutout",
                                                          "transform": {"translation": [0, -.5, 0]}, "textures": {"particle": "minecraft:block/oak_planks"}})
    write(os.path.join(A, "blockstates/leaping_hemp.json"), {"variants": {"": {"model": "noirm:block/leaping_hemp"}}})
    write(os.path.join(A, "models/block/leaping_hemp.json"), {"textures": {"particle": "minecraft:block/fern"}})
    for name in ("run_flag", "leaping_hemp"):
        write(os.path.join(D, "loot_tables/blocks", name + ".json"), {"type": "minecraft:block", "pools": [{"rolls": 1, "entries": [{"type": "minecraft:item", "name": N + name}]}]})
    # what muscles are made of
    write(os.path.join(D, "tags/items/builds_muscle.json"), {"values": [M + x for x in ("cooked_beef", "cooked_porkchop", "cooked_chicken", "cooked_mutton", "cooked_rabbit", "cooked_cod", "cooked_salmon", "rabbit_stew", "egg")]
                                                             + [N + x for x in ("grilled_fish", "fish_ramen", "beef_ramen", "curry_rice", "nutrient_bar")]})
    if len(sys.argv) > 1:                                                  # a sheet to look at
        names = [f.__name__ for f in DISHES] + list(SOLID) + ["run_flag", "training_weights", "leaping_hemp"]
        sheet = Image.new("RGB", (11 * 130, 4 * 130), (139, 139, 139))
        for i, n in enumerate(names[:44]):
            im = Image.open(os.path.join(OUT, ("training_dummy" if n == "post_straw" else n) + ".png")).resize((128, 128), 0)
            sheet.paste(im, (i % 11 * 130, i // 11 * 130), im)
        sheet.save(sys.argv[1])


if __name__ == "__main__":
    main()
