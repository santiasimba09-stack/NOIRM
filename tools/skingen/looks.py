"""A body to hang clothes on, for the sheets the gear generators draw (tools/gear/): a ninja's first features as
com.noirm.entity.NinjaLook picks them, on the painted parts of gen_look.py, without a face or hair. Only for those sheets.
"""
import json
import os

import numpy as np
from PIL import Image

from pixlib import Canvas, hx

M64 = (1 << 64) - 1
GOLDEN = 0x9E3779B97F4A7C15
FIELDS = ["skin", "hair_style", "hair_color", "eyes", "eye_color", "brows", "shirt", "shirt_color",
          "pants", "pants_color", "wraps", "mark", "accessory", "accessory_color"]


class SplitMix:
    def __init__(self, seed):
        self.state = seed & M64

    def next(self):
        self.state = (self.state + GOLDEN) & M64
        z = self.state
        z = ((z ^ (z >> 30)) * 0xBF58476D1CE4E5B9) & M64
        z = ((z ^ (z >> 27)) * 0x94D049BB133111EB) & M64
        return z ^ (z >> 31)

    def next_int(self, n):
        return (self.next() >> 1) % n

    def pick(self, table):
        total = sum(e[1] for e in table)
        r = self.next_int(total)
        for value, weight in table:
            r -= weight
            if r < 0:
                return str(value)
        return str(table[-1][0])


def parse_key(key):
    folder, _, seed = key.partition(":")
    return folder, int(seed, 16) & M64


def decode(key, looks):
    folder, seed = parse_key(key)
    table = looks["clans"].get(folder) or looks["clans"]["generic"]
    rng = SplitMix(seed)
    f = {"folder": folder}
    for field in FIELDS:
        f[field] = rng.pick(table[field])
    family = seed >> 48
    if folder == "generic" and family != 0:
        fam = SplitMix((family * GOLDEN) & M64)
        fam_mark = fam.pick(looks["family"]["mark"])
        fam_hair = fam.pick(table["hair_color"])
        if rng.next_int(100) < looks["family"]["mark_chance"]:
            f["mark"] = fam_mark
        if rng.next_int(100) < looks["family"]["hair_chance"]:
            f["hair_color"] = fam_hair
    return f


def load_looks(assets):
    with open(os.path.join(assets, "ninja/looks.json")) as fh:
        return json.load(fh)


def cloth(colour):
    """The six tones of a cloth colour (com.noirm.creator.Tones: light, base, shade, dark, line, ink), close enough for a sheet."""
    c = np.array(hx(colour), np.float32)
    return [c * 0.75 + 60, c, c * 0.68, c * 0.4, c * 0.14, c * 0.06 + 6]


def skin_tones(colour):
    r, g, b = (v / 255 for v in hx(colour))
    luma = r * .299 + g * .587 + b * .114
    return [np.array(t, np.float32) * 255 for t in (
        (r * .5 + .5, g * .5 + .47, b * .5 + .44), (r, g, b), (r * (.58 + .27 * luma), g * (.56 + .18 * luma), b * (.53 + .17 * luma)),
        (r * (.31 + .285 * luma), g * (.31 + .14 * luma), b * .41), (r * (.135 + .125 * luma), g * .138, b * .165), (.106, .063, .094))]


def layers(f):
    """(part, tones or None) from the skin up. No face and no hair: those the game draws (FacePaint, HairLayer)."""
    skin = skin_tones(f["skin"])
    out = [("head_soft", skin), ("body_m1", skin), ("shirt_" + f["shirt"], cloth(f["shirt_color"])), ("pants_" + f["pants"], cloth(f["pants_color"])), ("sandals", None)]
    if f["accessory"] == "mask":
        out.append(("acc_mask", cloth(f["accessory_color"])))
    return out


def compose(f, looks, assets):
    """The clothes a look wears on its bare body, as a pixlib Canvas four times Minecraft's size (what the gear sheets are drawn at)."""
    out = np.zeros((256, 256, 4), np.float32)
    for name, tones in layers(f):
        path = os.path.join(assets, "textures/entity/look", name + ".png")
        if not os.path.exists(path):
            continue
        p = np.array(Image.open(path).convert("RGBA").resize((256, 256), Image.BOX), np.float32)
        rgb = p[..., :3]
        if tones:
            t = np.clip(5 - p[..., 0] / 51.0, 0, 5)  # white is the light, black the ink
            i = np.minimum(t.astype(int), 4)
            table = np.array(tones, np.float32)
            rgb = table[i] + (table[i + 1] - table[i]) * (t - i)[..., None]
        a = p[..., 3:4] / 255
        out[..., :3] = out[..., :3] * (1 - a) + rgb * a
        out[..., 3:4] = np.maximum(out[..., 3:4], p[..., 3:4])
    arr = np.clip(out, 0, 255).astype(np.uint8)
    cv = Canvas(256, 256)
    cv.px = [[tuple(int(v) for v in px) for px in row] for row in arr]
    return cv
