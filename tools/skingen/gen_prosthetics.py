#!/usr/bin/env python3
"""Prosthetic arms over the skin (docs/WAVE_GENETICS.md, G2 part 2), in HD (hdskin.SCALE x the 64x64 layout), our own art.

Writes src/main/resources/assets/noirm/textures/entity/prosthetic/<kind>_<side>.png for the three arms a scientist
fits (veteran, combat, scientific) on the right and left arm: plated metal with an elbow and a wrist joint, seams and
rivets. The veteran's is dull steel bound with cloth, the combat arm dark gunmetal with red bands, Amado's scientific
arm pale alloy with glowing cyan chakra conduits.

client/ProstheticLayer draws them over players (darker when the arm is broken). Run from the repo root:
    python3 tools/skingen/gen_prosthetics.py
"""
import os
import sys

import numpy as np

sys.path.insert(0, os.path.dirname(os.path.abspath(__file__)))
from hdskin import Part, paint, grain, vnoise, hx, SCALE  # noqa: E402

ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
OUT = os.path.join(ROOT, "src/main/resources/assets/noirm/textures/entity/prosthetic")


def c(h):
    return np.array(hx(h), np.float32)


KINDS = {
    #            plate light, plate, plate shade, ink, accent, wrap (cloth band or None)
    "veteran": (c("#a9aca8"), c("#7d817e"), c("#555956"), c("#16181a"), c("#8c6b45"), c("#cdbf9f")),
    "combat": (c("#6b7078"), c("#43474e"), c("#2a2d32"), c("#0b0c0e"), c("#a3262b"), None),
    "scientific": (c("#e7ecef"), c("#c3cad0"), c("#8d969e"), c("#1a1f24"), c("#5fe3ff"), None),
}
ELBOW, WRIST = 5.0, 10.0  # joint rows (model pixels from the shoulder)


def arm(f, kind, seed):
    light, plate, shade, ink, accent, wrap = KINDS[kind]
    col = np.broadcast_to(plate, f.X.shape + (3,)).copy()
    # Long plates along the arm: a lit edge and a shaded edge on each side face.
    edge = f.X / max(f.W, 1)
    col = np.where((edge < 0.18)[..., None], light, col)
    col = np.where((edge > 0.82)[..., None], shade, col)
    g = grain(f, seed)
    col = np.where((g > 0.96)[..., None], light, col)
    col = np.where((g < 0.04)[..., None], shade, col)
    if f.name in ("top", "bottom"):
        ring = (np.abs(f.X - f.W / 2) > f.W / 2 - 0.6) | (np.abs(f.Y - f.H / 2) > f.H / 2 - 0.6)
        col = np.where(ring[..., None], ink, col)
        if f.name == "bottom":  # the hand's palm: a dark grip pad, the absorber's seal on the scientific arm
            pad = (np.abs(f.X - f.W / 2) < 1.2) & (np.abs(f.Y - f.H / 2) < 1.2)
            col = np.where(pad[..., None], accent if kind == "scientific" else shade, col)
        return col, f.full(1.0)
    # Joints: a dark band with a lit rim at the elbow and the wrist.
    for row in (ELBOW, WRIST):
        band = np.abs(f.Y - row) < 0.55
        col = np.where(band[..., None], ink, col)
        col = np.where((np.abs(f.Y - row - 0.75) < 0.2)[..., None], light, col)
    # Seams between plates, and rivets beside them.
    seam = (np.abs(f.X - f.W / 2) < 0.18) & (f.Y > 0.6)
    col = np.where(seam[..., None], ink, col)
    for ry in (2.0, 7.5):
        for rx in (0.9, f.W - 0.9):
            rivet = (f.X - rx) ** 2 + (f.Y - ry) ** 2 < 0.12
            col = np.where(rivet[..., None], light, col)
    # The shoulder cap.
    col = np.where((f.Y < 0.6)[..., None], shade, col)
    if kind == "veteran" and wrap is not None:  # cloth bound round the forearm, a leather strap at the shoulder
        cloth = (f.Y > 6.2) & (f.Y < 9.2) & (np.abs(np.sin((f.Y + f.X * 0.35) * 2.6)) > 0.25)
        col = np.where(cloth[..., None], wrap, col)
        strap = (f.Y > 1.0) & (f.Y < 1.8)
        col = np.where(strap[..., None], accent, col)
    elif kind == "combat":  # red bands at the upper arm and the forearm
        band = ((f.Y > 2.6) & (f.Y < 3.3)) | ((f.Y > 11.0) & (f.Y < 11.5))
        col = np.where(band[..., None], accent, col)
    elif kind == "scientific":  # glowing conduits down the arm, branching at the joints
        wob = (vnoise(f.Y * 0.5, f.X * 0.2, seed + 7) - 0.5) * 0.5
        line = np.abs(f.X - f.W * 0.32 - wob) < 0.22
        line |= (np.abs(f.Y - ELBOW - 1.4) < 0.18) & (f.X > f.W * 0.32)
        col = np.where(line[..., None], accent, col)
        col = np.where((np.abs(f.X - f.W * 0.32 - wob) < 0.45)[..., None] & ~line[..., None], (col + accent) * 0.5, col)
    return col, f.full(1.0)


def main():
    os.makedirs(OUT, exist_ok=True)
    n = 0
    for k_i, kind in enumerate(KINDS):
        for side, box in (("right", "rarm"), ("left", "larm")):
            p = Part(tint=False)
            paint(p, box, lambda f, kind=kind, s=k_i * 10 + (0 if side == "right" else 5): arm(f, kind, 70 + s), light=True)
            p.save(os.path.join(OUT, "%s_%s.png" % (kind, side)))
            n += 1
    print("wrote %d prosthetic arm overlays (%dx%d) to %s" % (n, 64 * SCALE, 64 * SCALE, os.path.relpath(OUT, ROOT)))


if __name__ == "__main__":
    main()
