#!/usr/bin/env python3
"""The new land's weather art and sound. Run from the repo root:  python3 tools/landgen/gen_sky.py  (needs numpy, Pillow, ffmpeg)

Writes under src/senrigan/resources/assets/senrigan/: textures/sky/drift.png (a 4x2 sheet of 32 px cells: three leaves and a
petal, then a grain, a flake, a soft puff and a streak), four loops of weather sound, the monkey's and the
tanuki's voices, and sounds.json. Everything is made from
maths (tools/soundgen's toolkit); nothing is loaded from anywhere.
"""
import json
import os
import sys

import numpy as np
from PIL import Image

HERE = os.path.dirname(os.path.abspath(__file__))
ROOT = os.path.abspath(os.path.join(HERE, "..", ".."))
sys.path.insert(0, os.path.join(ROOT, "tools", "soundgen"))
import dsp  # noqa: E402
from gen_sounds import write_ogg  # noqa: E402
from recipes import bandpass, brown, lowpass, pink, white  # noqa: E402

OUT = os.path.join(ROOT, "src/senrigan/resources/assets/senrigan")
C = 32


def art():
    y, x = np.mgrid[0:C, 0:C] / (C - 1) * 2 - 1
    sheet = np.zeros((C * 2, C * 4, 4))

    def cell(i, shade, alpha):
        r, c = divmod(i, 4)
        sheet[r * C:(r + 1) * C, c * C:(c + 1) * C, :3] = np.clip(shade, 0, 1)[..., None]
        sheet[r * C:(r + 1) * C, c * C:(c + 1) * C, 3] = np.clip(alpha, 0, 1)

    # A pointed leaf with an inked edge and a pale middle rib.
    w = .52 * (1 - np.abs(x) ** 1.7) * (1 - .35 * x)
    cell(0, np.where(np.abs(y) > w - .13, .45, np.where(np.abs(y) < .06, 1, .84 - .12 * (y > 0))), (np.abs(y) < w))
    # A five-pointed maple leaf.
    a, r = np.arctan2(y, x), np.hypot(x, y)
    edge = .42 + .5 * np.abs(np.cos(a * 2.5)) ** 1.6
    stem = (np.abs(y) < .05) & (x < 0)
    cell(1, np.where(r > edge - .12, .45, np.where(np.abs(np.sin(a * 2.5)) < .16, 1, .85)), (r < edge) | stem)
    # A small round leaf, folded.
    r = np.hypot(x / .78, y / .5)
    cell(2, np.where(r > .82, .5, np.where(y > .02, .74, .95)), r < 1)
    # A petal with a notch.
    r = np.hypot(x / .8, y / .56)
    cell(3, np.where(r > .85, .8, .92 + .1 * x), (r < 1) & ~((x > .5) & (np.abs(y) < (x - .5) * .8)))
    # A grain, a flake, a puff, a streak.
    cell(4, np.ones((C, C)), np.clip(1.2 - np.hypot(x / .95, y / .22), 0, 1) * 1.5)
    r = np.hypot(x, y)
    cell(5, np.ones((C, C)), np.clip((.62 - r) * 4, 0, 1))
    rng = np.random.default_rng(5)
    lump = sum(np.exp(-((x - px) ** 2 + (y - py) ** 2) / s) for px, py, s in zip(rng.uniform(-.4, .4, 9), rng.uniform(-.25, .25, 9), rng.uniform(.05, .16, 9)))
    cell(6, .9 + .1 * lump / lump.max(), np.clip(lump / lump.max(), 0, 1) * np.clip((1 - r) * 2.2, 0, 1))
    cell(7, np.ones((C, C)), np.exp(-(y / .1) ** 2) * np.clip((1 - np.abs(x)) * 1.6, 0, 1))
    path = os.path.join(OUT, "textures/sky")
    os.makedirs(path, exist_ok=True)
    Image.fromarray((sheet * 255).round().astype("uint8"), "RGBA").save(os.path.join(path, "drift.png"))


def slow(dur, rng, turns, low):
    """A gust: 1 at its height, `low` between gusts, joined end to end."""
    t = np.arange(int(dur * dsp.SR)) / dsp.SR / dur
    s = sum(np.sin(2 * np.pi * k * t + rng.uniform(0, 6.3)) / k for k in turns)
    s = (s - s.min()) / (s.max() - s.min())
    return low + (1 - low) * s ** 1.5


def voices():
    """A monkey's coo and cry, and a tanuki falling over."""
    sounds = {}

    def put(name, takes, db):
        for i, x in enumerate(takes):
            write_ogg(dsp.norm(dsp.fade(dsp.remove_dc(x), .004, .03), db), os.path.join(OUT, f"sounds/wild/{name}_{i + 1}.ogg"))
        sounds[f"wild.{name}"] = {"sounds": [f"senrigan:wild/{name}_{i + 1}" for i in range(len(takes))]}

    def voice(freq, amp, rough, rng):
        ph = 2 * np.pi * np.cumsum(freq) / dsp.SR
        n = lowpass(rng.standard_normal(len(freq)), 60) * rough
        x = sum(np.sin(ph * k + n * k) / k ** 1.5 for k in range(1, 7))
        return (x + bandpass(rng.standard_normal(len(freq)), 900, 4200) * .12) * amp

    coos, cries = [], []
    for i in range(4):
        rng = np.random.default_rng(40 + i)
        n = int(dsp.SR * (.42 + .1 * i))
        t = np.linspace(0, 1, n)
        base = 520 + 40 * i
        coos.append(voice(base * (1 + .55 * np.sin(np.pi * np.clip(t * 1.15 - .1, 0, 1)) ** 2 + .02 * np.sin(t * 60)), np.sin(np.pi * t) ** .7 * (1 - .3 * t), .8, rng))
        parts = []
        for k in range(2 + i % 3):
            n = int(dsp.SR * rng.uniform(.10, .17))
            t = np.linspace(0, 1, n)
            parts += [voice(rng.uniform(950, 1250) * (1 + .5 * np.sin(np.pi * t)), np.sin(np.pi * t) ** .5, 5, rng), np.zeros(int(dsp.SR * .05))]
        cries.append(np.concatenate(parts))
    put("monkey_coo", coos, -9)
    put("monkey_cry", cries, -7)
    rng = np.random.default_rng(50)
    t = np.arange(int(dsp.SR * .4)) / dsp.SR
    flop = np.sin(2 * np.pi * np.cumsum(60 + 90 * np.exp(-t * 30)) / dsp.SR) * np.exp(-t * 14) + bandpass(rng.standard_normal(len(t)), 500, 3000) * np.exp(-t * 22) * .5
    put("tanuki_flop", [flop], -6)
    return sounds


def loops():
    dur = 14
    out = {}
    rng = np.random.default_rng(11)
    g = slow(dur, rng, (1, 2, 3, 5), .35)
    out["wind"] = bandpass(pink(dur, rng, circular=True), 90, 520, circular=True) * g + bandpass(pink(dur, rng, circular=True), 520, 1400, circular=True) * g ** 3 * .5
    rng = np.random.default_rng(12)
    g = slow(dur, rng, (2, 3, 5, 7), .3)
    out["sand"] = bandpass(pink(dur, rng, circular=True), 120, 700, circular=True) * g * .8 + bandpass(white(dur, rng), 2600, 9000, circular=True) * g ** 2 * .3
    rng = np.random.default_rng(13)
    g = slow(dur, rng, (1, 3, 4, 7), .12)
    tick = np.clip(np.abs(lowpass(white(dur, rng), 90, circular=True)) * 14, 0, 3)
    out["leaves"] = bandpass(white(dur, rng), 1900, 6800, circular=True) * g ** 2 * (.3 + tick) * .5 + bandpass(pink(dur, rng, circular=True), 200, 800, circular=True) * g * .4
    rng = np.random.default_rng(14)
    g = slow(dur, rng, (1, 2, 5), .3)
    x = bandpass(pink(dur, rng, circular=True), 140, 800, circular=True) * g
    t = np.arange(len(x)) / dsp.SR
    note = 430 + 120 * np.sin(2 * np.pi * 2 * t / dur) + 45 * np.sin(2 * np.pi * 7 * t / dur)
    phase = 2 * np.pi * np.cumsum(note) / dsp.SR
    phase += t / dur * (np.round(phase[-1] / (2 * np.pi)) * 2 * np.pi - phase[-1])
    howl = np.sin(phase) * lowpass(np.abs(white(dur, rng)), 6, circular=True)
    out["snow"] = x + howl * g ** 2 * .35 * np.std(x) / np.std(howl)
    sounds = voices()
    for name, x in out.items():
        write_ogg(dsp.norm(dsp.remove_dc(x, circular=True), -7), os.path.join(OUT, f"sounds/sky/{name}.ogg"))
        sounds[f"sky.{name}"] = {"sounds": [{"name": f"senrigan:sky/{name}", "stream": True}]}
    with open(os.path.join(OUT, "sounds.json"), "w") as f:
        json.dump(sounds, f, indent=1)
        f.write("\n")


art()
loops()
