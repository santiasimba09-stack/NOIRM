"""
What makes painted cloth, leather and steel look used instead of moulded (the owner, 2026-12-30: "more raw looking and realistic ... too
soft, like a toy"): wrinkles with light on one side and shadow on the other, thread, worn edges, scratches, dirt towards the ground.

weather() works on finished pictures. A tone picture holds grays (255 lit, 204 the colour itself, then darker: com.noirm.creator.Tones);
the raw one holds real colours. Both get the same wrinkles, since they are the same piece.
"""
import numpy as np
from PIL import Image

P = 8


def field(rng, h, w, sx, sy):
    """Smooth noise, -1 to 1; its bumps are sx wide and sy tall, in pixels."""
    a = rng.uniform(-1, 1, (max(4, int(h / sy) + 4), max(4, int(w / sx) + 4))).astype(np.float32)
    im = Image.fromarray(a).resize((int(a.shape[1] * sx), int(a.shape[0] * sy)), Image.BICUBIC)
    a = np.asarray(im)
    y, x = int(sy), int(sx)
    a = a[y:y + h, x:x + w]
    return np.pad(a, ((0, h - a.shape[0]), (0, w - a.shape[1])), "edge") * 1.5


def warp(a, dx, dy):
    h, w = a.shape
    y, x = np.mgrid[0:h, 0:w]
    return a[np.clip(y + dy, 0, h - 1).astype(int), np.clip(x + dx, 0, w - 1).astype(int)]


def emboss(h):
    """Light from the upper left on a relief."""
    gy, gx = np.gradient(h)
    return -(gx * .55 + gy * .85)


def ridge(n, wide):
    """A fold along every line where the noise passes zero, wide in its units; soft on one flank, sharp on the other."""
    t = np.clip(1 - np.abs(n) / wide, 0, 1)
    return np.where(n > 0, t ** 1.4, t ** 3)


def wrinkles(rng, h, w):
    """Relief of worn cloth: a few long folds that pull downward and run out, short sharp creases where it bunches, hardly any net."""
    dx, dy = field(rng, h, w, 40, 30) * 8, field(rng, h, w, 36, 36) * 8
    y, x = np.mgrid[0:h, 0:w].astype(np.float32)

    def fade(sx, sy, more=.0):
        return np.clip(field(rng, h, w, sx, sy) * 1.6 + more, 0, 1)
    down = ridge(warp(field(rng, h, w, 13, 110), dx, dy), .42) * fade(16, 34, .15)
    slant = ridge(warp(field(rng, h, w, 60, 12), dx, dy + (x % 64) * .35), .36) * fade(20, 14, -.12)
    other = ridge(warp(field(rng, h, w, 60, 12), dx, dy - (x % 64) * .35), .36) * fade(20, 14, -.12)
    fine = ridge(warp(field(rng, h, w, 26, 7), dx * .5, dy * .5), .3) * fade(12, 9, -.25)
    big = field(rng, h, w, 26, 40)
    return down * 1.7 + (slant + other) * 1.25 + fine * .6, big


def scratches(rng, h, w, n, long_=(6, 34), lean=.5):
    from PIL import ImageDraw
    im = Image.new("L", (w * 2, h * 2), 0)
    d = ImageDraw.Draw(im)
    for _ in range(n):
        x, y, a = rng.uniform(0, w * 2), rng.uniform(0, h * 2), rng.normal(np.pi / 2 * (rng.random() < .5), lean)
        s = rng.uniform(*long_) * 2
        d.line([(x, y), (x + np.cos(a) * s, y + np.sin(a) * s)], fill=int(rng.uniform(70, 255)), width=1)
    return np.asarray(im.resize((w, h), Image.BOX), np.float32) / 255


def edges(on, r=2):
    """How near the border of what is painted (1 at the border)."""
    a = on.astype(np.float32)
    inner = a.copy()
    for _ in range(r):
        inner = np.minimum.reduce([inner, np.roll(inner, 1, 0), np.roll(inner, -1, 0), np.roll(inner, 1, 1), np.roll(inner, -1, 1)])
    return a - inner


def weather(pictures, seed, stuff="cloth", height=None):
    """pictures: {0, 1, 2, "raw": rgba floats}, changed in place. height: how high each pixel is worn (0 shoulders, 12 hips, 24 soles)."""
    some = next(iter(pictures.values()))
    h, w = some.shape[:2]
    rng = np.random.default_rng(seed)
    y, x = np.mgrid[0:h, 0:w]
    grime = np.clip(field(rng, h, w, 30, 30) * .5 + field(rng, h, w, 9, 9) * .35, -1, 1)
    speck = rng.normal(0, 1, (h, w)).astype(np.float32)
    # everything painted, as one relief: darker is deeper
    tone = np.zeros((h, w), np.float32)
    on = np.zeros((h, w), bool)
    for c in (0, 1, 2, "raw"):
        a = pictures.get(c)
        if a is None:
            continue
        m = a[..., 3] > 100
        tone[m] = (a[..., 0][m] / 255 if c != "raw" else a[..., :3][m].mean(-1) / 255)
        on |= m
    edge = edges(on)
    painted = np.clip(emboss(tone) * 1.0, -.35, .35)
    low = np.zeros((h, w), np.float32) if height is None else np.clip((height - 17) / 7, 0, 1) ** 1.6
    if stuff == "hard":                                                # lacquer, plates, porcelain
        cut = scratches(rng, h, w, int(h * w / 420))
        rust = np.clip(field(rng, h, w, 12, 12) + field(rng, h, w, 4, 4) * .6 - .55, 0, 1)
        light = painted * .9 + cut * .30 - rust * .22 + speck * .018 + grime * .07 - low * .16
        light += edge * np.clip(field(rng, h, w, 7, 7) + .2, 0, 1) * .35
    elif stuff == "steel":                                             # weapons: forged, ground, used, never quite clean
        brushed = field(rng, h, w, 2.2, 60) * .10 + field(rng, h, w, 1.6, 22) * .07
        cut = scratches(rng, h, w, int(h * w / 300), (4, 26), .7)
        pits = np.clip(field(rng, h, w, 4, 4) + field(rng, h, w, 14, 14) * .8 - 1.15, 0, 1)
        light = painted * 1.3 + brushed + cut * .26 - pits * .4 + speck * .022 - .13 + np.clip(field(rng, h, w, 20, 50), -1, .2) * .16
        light += edge * np.clip(field(rng, h, w, 5, 5) + .1, 0, 1) * .3
    else:
        relief, big = wrinkles(rng, h, w)
        light = np.clip(emboss(relief), -.45, .45) * 1.0 + painted * .8 + big * .10
        thread = (((x + y) % 4 < 2) * 2 - 1) * .022 + (((x - y) % 7) == 0) * -.03 + speck * .022
        light += thread + grime * .06 - low * .20 * (1 + grime)
        light += edge * np.clip(field(rng, h, w, 6, 6) + .1, 0, 1) * .22   # frayed
    for c, a in pictures.items():
        m = a[..., 3] > 6
        if c == "raw":
            k = 1 + light * (.75 if stuff == "cloth" else .9)
            g = a[..., :3].mean(-1, keepdims=True)
            v = ((a[..., :3] - g) * .82 + g) * k[..., None]
            if stuff == "steel":                                       # what is dark turns to rust and old oil
                v = v * (1 + np.clip(-light, 0, .5)[..., None] * np.array((.22, .0, -.22)))
            a[..., :3] = np.where(m[..., None], np.clip(v, 0, 255), a[..., :3])
        else:
            v = a[..., 0]
            v = np.where(v > 204, 204 + (v - 204) * .55, v)             # no shine like plastic
            v = np.clip(v - 6 + light * 175, 24, 250)
            a[..., :3] = np.where(m[..., None], v[..., None], a[..., :3])


def heights(quads, h, w, wide, high):
    """Each pixel's height on the body, from the quads that show it."""
    out = np.full((h, w), 6, np.float32)
    for bone, _, pts, uv in quads:
        u = [t[0] * w / wide for t in uv]
        v = [t[1] * h / high for t in uv]
        ys = [p[1] + (12 if "leg" in bone else -8 if bone == "head" else 0) for p in pts]
        x0, x1, y0, y1 = int(min(u)), int(np.ceil(max(u))), int(min(v)), int(np.ceil(max(v)))
        if x1 <= x0 or y1 <= y0:
            continue
        top, end = (ys[0] + ys[1]) / 2, (ys[2] + ys[3]) / 2
        if v[0] > v[3]:
            top, end = end, top
        out[y0:y1, x0:x1] = np.linspace(top, end, y1 - y0)[:, None]
    return out
