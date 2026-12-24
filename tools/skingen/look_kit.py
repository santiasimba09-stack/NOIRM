"""Painting a skin like a manga cel: flat shapes with hard edges on Steve's plain boxes, 8 pixels per model pixel (docs/ART_STYLE.md).

A part image has no colours of its own but TONES, as grays (com.noirm.creator.Tones): 0 the light, 1 the colour itself, 2 its
shadow, 3 the dark, 4 a line, 5 ink, and everything between. The game turns them into somebody's skin, hair or cloth. A part with
fixed colours (metal, a mask) is painted in "#rrggbb" instead: Part(raw=True).

Coordinates are model pixels on one side of a box, x to the picture's right, y down.
"""
import os

import numpy as np
from PIL import Image, ImageDraw

P = 8       # pixels per model pixel
FINE = 6    # how much finer a shape is drawn before it is set on the grid
K = P * FINE
ROOT = os.path.abspath(os.path.join(os.path.dirname(__file__), "..", ".."))
OUT = os.path.join(ROOT, "src/main/resources/assets/noirm/textures/entity/look")

BOXES = {"head": (0, 0, 8, 8, 8), "body": (16, 16, 8, 12, 4), "rarm": (40, 16, 4, 12, 4), "larm": (32, 48, 4, 12, 4),
         "rleg": (0, 16, 4, 12, 4), "lleg": (16, 48, 4, 12, 4)}
SIDES = ("right", "front", "left", "back")
SKIN, SHADE, DARK, LINE, INK = 1, 2, 3, 4, 5


def rect(box, side):
    """(u, v, width, height) of a side of a box in the 64 x 64 layout."""
    u, v, w, h, d = BOXES[box]
    return {"right": (u, v + d, d, h), "front": (u + d, v + d, w, h), "left": (u + d + w, v + d, d, h),
            "back": (u + 2 * d + w, v + d, w, h), "top": (u + d, v, w, d), "bottom": (u + d + w, v, w, d)}[side]


def spline(pts, n=24):
    p = np.array(pts, float)
    m = len(p) - 1
    out = []
    for t in np.linspace(0, m, n + 1):
        k = min(int(t), m - 1)
        u = t - k
        p1, p2 = p[k], p[k + 1]
        p0 = p[k - 1] if k > 0 else 2 * p1 - p2
        p3 = p[k + 2] if k + 2 <= m else 2 * p2 - p1
        out.append(0.5 * (2 * p1 + (p2 - p0) * u + (2 * p0 - 5 * p1 + 4 * p2 - p3) * u * u + (3 * p1 - p0 - 3 * p2 + p3) * u ** 3))
    return np.array(out)


class Part:
    """One part image: a whole 64 x 64 layout, mostly empty."""

    def __init__(self, raw=False):
        self.raw = raw
        self.a = np.zeros((64 * P, 64 * P, 4), np.float32)

    def side(self, box, side):
        return Pane(self, box, side)

    def each(self, box, paint, sides=SIDES):
        """paint(pane) on several sides of a box."""
        for s in sides:
            pane = Pane(self, box, s)
            paint(pane)
            pane.done()

    def save(self, name):
        os.makedirs(OUT, exist_ok=True)
        a = np.clip(np.round(self.a), 0, 255).astype(np.uint8)
        a[a[..., 3] < 6] = 0
        Image.fromarray(a, "RGBA").save(os.path.join(OUT, name + ".png"), optimize=True)


class Pane:
    """One side of a box. `inner` sides of arms and legs face the body; g(x) counts x from the body's side outward."""

    def __init__(self, part, box, side):
        self.part, self.box, self.name = part, box, side
        self.u, self.v, self.w, self.h = rect(box, side)
        size = (self.w * K, self.h * K)
        self.im = Image.new("RGB", size)
        self.on = Image.new("L", size, 0)
        self.d, self.o = ImageDraw.Draw(self.im), ImageDraw.Draw(self.on)
        self.flat = side in ("right", "left")
        self.inner = self.flat and (box in ("rarm", "rleg")) == (side == "left") and box not in ("head", "body")
        self.outer = self.flat and not self.inner and box not in ("head", "body")
        # does the picture's left edge touch the body?
        self.near_left = (side == "front") == (box in ("larm", "lleg"))

    def g(self, x):
        return x if self.near_left else self.w - x

    def f(self, x):
        """On the sides: x counted from the front edge."""
        return x if self.name == "left" else self.w - x

    def colour(self, c):
        if isinstance(c, str):
            return tuple(int(c.lstrip("#")[i:i + 2], 16) for i in (0, 2, 4))
        v = int(round(255 - 51 * max(0.0, min(5.0, float(c)))))
        return v, v, v

    def fill(self, c):
        self.im.paste(self.colour(c), (0, 0, *self.im.size))
        self.on.paste(255, (0, 0, *self.im.size))

    def mask(self, pts):
        m = Image.new("L", self.im.size, 0)
        ImageDraw.Draw(m).polygon([(x * K, y * K) for x, y in pts], fill=255)
        return np.array(m)

    def poly(self, pts, c, clip=None, soft=255):
        """A flat shape; soft under 255 lets what is below show through."""
        p = [(x * K, y * K) for x, y in pts]
        if clip is None:
            self.d.polygon(p, fill=self.colour(c))
            self.o.polygon(p, fill=soft)
            return
        m = np.minimum(self.mask(pts), clip)
        img = Image.fromarray(m)
        self.im.paste(self.colour(c), (0, 0), img)
        self.on.paste(soft, (0, 0), img)

    def rect(self, x, y, w, h, c, soft=255):
        self.poly([(x, y), (x + w, y), (x + w, y + h), (x, y + h)], c, soft=soft)

    def ell(self, x, y, rx, ry, c, clip=None, soft=255):
        a = np.linspace(0, 2 * np.pi, 36)
        self.poly(np.stack([x + rx * np.cos(a), y + ry * np.sin(a)], 1), c, clip, soft)

    def ring(self, x, y, r, w, c, ry=None):
        ry = ry or r
        a = np.linspace(0, 2 * np.pi, 40)
        out = np.stack([x + (r + w / 2) * np.cos(a), y + (ry + w / 2) * np.sin(a)], 1)
        inn = np.stack([x + (r - w / 2) * np.cos(a), y + (ry - w / 2) * np.sin(a)], 1)
        for i in range(len(a) - 1):
            self.poly([out[i], out[i + 1], inn[i + 1], inn[i]], c)

    def stroke(self, pts, w0, w1, c, wm=None, clip=None, soft=255):
        """A brush line: w0 wide at the start, wm in the middle, w1 at the end."""
        q = spline(pts)
        d = np.gradient(q, axis=0)
        n = np.stack([-d[:, 1], d[:, 0]], 1)
        n /= np.linalg.norm(n, axis=1)[:, None] + 1e-9
        t = np.linspace(0, 1, len(q))
        wm = max(w0, w1) if wm is None else wm
        w = np.where(t < .5, w0 + (wm - w0) * np.sin(t * np.pi), w1 + (wm - w1) * np.sin(t * np.pi)) / 2
        self.poly(np.concatenate([q + n * w[:, None], (q - n * w[:, None])[::-1]]), c, clip, soft)

    def done(self):
        h, w = self.h * P, self.w * P
        on = np.asarray(self.on, np.float32).reshape(h, FINE, w, FINE)
        rgb = np.asarray(self.im, np.float32).reshape(h, FINE, w, FINE, 3)
        cover = on.mean((1, 3))
        mean = (rgb * on[..., None]).sum((1, 3)) / np.maximum(on.sum((1, 3)), 1e-3)[..., None]
        dst = self.part.a[self.v * P:self.v * P + h, self.u * P:self.u * P + w]
        a0, a1 = dst[..., 3:] / 255, cover[..., None] / 255
        a = a1 + a0 * (1 - a1)
        dst[..., :3] = np.where(a > 0, (mean * a1 + dst[..., :3] * a0 * (1 - a1)) / np.maximum(a, 1e-4), 0)
        dst[..., 3] = a[..., 0] * 255
