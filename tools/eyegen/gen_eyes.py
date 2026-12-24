"""Draws NOIRM's Mangekyo pattern atlas (dojutsu/MangekyoPattern, same order) and the eye item icons.

Cells 0-7 and 18-23 are our own designs; 8-17 are drawn after the eyes the manga and the anime show.

    python3 tools/eyegen/gen_eyes.py

Writes:
  src/main/resources/assets/noirm/textures/entity/mangekyo_patterns.png  (24 cells of 128x128, left to right)
  src/main/resources/assets/noirm/textures/item/sharingan_eye.png         (16x16)
  src/main/resources/assets/noirm/textures/item/mangekyo_eyes.png         (16x16)
  src/main/resources/assets/noirm/textures/item/rinnegan_eyes.png         (16x16)

Each pattern is a red iris with a black design, drawn supersampled then shrunk so the edges are
smooth. The cell order matches pattern.noirm.mangekyo.<n> in the lang files.
"""
import math
import os

from PIL import Image, ImageDraw

ROOT = os.path.join(os.path.dirname(__file__), "..", "..", "src", "main", "resources", "assets", "noirm", "textures")
S = 256  # supersampled cell size
CELL = 128  # atlas cell size (HD 4x; client/MangekyoEffects.CELL must match)
RED = (205, 18, 26, 255)
DARK_RED = (120, 6, 12, 255)
BLACK = (12, 6, 8, 255)


def polar(cx, cy, r, a):
    return cx + r * math.cos(a), cy + r * math.sin(a)


def iris(draw):
    c = S / 2
    draw.ellipse([2, 2, S - 3, S - 3], fill=BLACK)
    draw.ellipse([10, 10, S - 11, S - 11], fill=RED)
    return c


def pupil(draw, c, r=16):
    draw.ellipse([c - r, c - r, c + r, c + r], fill=BLACK)


def five_petals(draw, c):
    # Five rounded petals with red gaps between them.
    for i in range(5):
        a = i * 2 * math.pi / 5 - math.pi / 2
        px, py = polar(c, c, 62, a)
        draw.ellipse([px - 34, py - 34, px + 34, py + 34], fill=BLACK)
    pupil(draw, c, 22)
    for i in range(5):
        a = i * 2 * math.pi / 5 - math.pi / 2
        px, py = polar(c, c, 66, a)
        draw.ellipse([px - 10, py - 10, px + 10, py + 10], fill=DARK_RED)


def twin_moons(draw, c):
    # Two crescents facing each other around the pupil.
    for side in (0, math.pi):
        ox, oy = polar(c, c, 46, side)
        draw.ellipse([ox - 70, oy - 70, ox + 70, oy + 70], fill=BLACK)
        ix, iy = polar(c, c, 70, side)
        draw.ellipse([ix - 66, iy - 66, ix + 66, iy + 66], fill=RED)
    pupil(draw, c, 20)


def whirlpool(draw, c):
    # Two thin arms spiralling out of the pupil.
    for arm in range(2):
        pts = []
        for t in range(0, 140):
            a = arm * math.pi + t * 0.045
            r = 18 + t * 0.78
            pts.append(polar(c, c, r, a))
        draw.line(pts, fill=BLACK, width=16, joint="curve")
    pupil(draw, c, 22)


def thorn_crown(draw, c):
    # A ring with seven thorns pointing outward.
    draw.ellipse([c - 62, c - 62, c + 62, c + 62], outline=BLACK, width=18)
    for i in range(7):
        a = i * 2 * math.pi / 7
        tip = polar(c, c, 112, a)
        l = polar(c, c, 58, a - 0.22)
        r = polar(c, c, 58, a + 0.22)
        draw.polygon([tip, l, r], fill=BLACK)
    pupil(draw, c)


def lattice(draw, c):
    # A square turned on its corner inside a ring; the corners pierce the ring.
    draw.ellipse([c - 80, c - 80, c + 80, c + 80], outline=BLACK, width=12)
    pts = [polar(c, c, 104, a) for a in (0, math.pi / 2, math.pi, 3 * math.pi / 2)]
    draw.polygon(pts, outline=BLACK, width=14)
    inner = [polar(c, c, 50, a + math.pi / 4) for a in (0, math.pi / 2, math.pi, 3 * math.pi / 2)]
    draw.polygon(inner, fill=BLACK)
    draw.ellipse([c - 14, c - 14, c + 14, c + 14], fill=RED)


def eclipse(draw, c):
    # A black disc with a red crescent cut off-centre, and four dots around it.
    draw.ellipse([c - 72, c - 72, c + 72, c + 72], fill=BLACK)
    draw.ellipse([c - 40, c - 78, c + 92, c + 54], fill=RED)
    for i in range(4):
        a = i * math.pi / 2 + math.pi / 4
        px, py = polar(c, c, 100, a)
        draw.ellipse([px - 11, py - 11, px + 11, py + 11], fill=BLACK)
    pupil(draw, c, 14)


def tide(draw, c):
    # A wavy ring with five lobes.
    pts = []
    for t in range(0, 361, 3):
        a = math.radians(t)
        r = 70 + 20 * math.sin(5 * a)
        pts.append(polar(c, c, r, a))
    draw.line(pts, fill=BLACK, width=18, joint="curve")
    pupil(draw, c, 26)


def broken_halo(draw, c):
    # Three thick arcs with gaps, and three small inner wedges between them.
    for i in range(3):
        start = i * 120 + 15
        draw.arc([c - 92, c - 92, c + 92, c + 92], start, start + 90, fill=BLACK, width=26)
        a = math.radians(start - 15)
        tip = polar(c, c, 70, a)
        l = polar(c, c, 30, a - 0.35)
        r = polar(c, c, 30, a + 0.35)
        draw.polygon([tip, l, r], fill=BLACK)
    pupil(draw, c, 18)


def turned(fn, n, *args):
    """fn(angle) once for each of n even turns, the first pointing up."""
    for i in range(n):
        fn(i * 2 * math.pi / n - math.pi / 2, *args)


def blade(draw, c, a, r0, r1, wide, bend, fill=BLACK, steps=28):
    """A blade from radius r0 to a point at r1, wide at its foot, swept round by bend radians on the way."""
    left, right = [], []
    for i in range(steps + 1):
        t = i / steps
        r = r0 + (r1 - r0) * t
        at = a + bend * t ** 1.5
        half = wide * (1 - t) ** 0.8
        x, y = polar(c, c, r, at)
        left.append(polar(x, y, half, at + math.pi / 2))
        right.append(polar(x, y, half, at - math.pi / 2))
    draw.polygon(left + right[::-1], fill=fill)


def oval(c, a, long, wide, off=0, steps=72):
    """Points of an ellipse whose long side lies along a, its middle off from the centre."""
    out = []
    for i in range(steps):
        t = i * 2 * math.pi / steps
        x, y = off + long * math.cos(t), wide * math.sin(t)
        out.append((c + x * math.cos(a) - y * math.sin(a), c + x * math.sin(a) + y * math.cos(a)))
    return out


# ------------------------------------------------------------------ after the manga and the anime

def itachi(draw, c):
    # Three broad blades swept round the pupil: the pinwheel.
    turned(lambda a: blade(draw, c, a, 8, 112, 42, 1.15), 3)
    pupil(draw, c, 30)
    draw.ellipse([c - 11, c - 11, c + 11, c + 11], fill=RED)


def sasuke(draw, c):
    # Three crossed ovals: a red six-petalled star on black.
    draw.ellipse([c - 112, c - 112, c + 112, c + 112], fill=BLACK)
    turned(lambda a: draw.polygon(oval(c, a, 104, 35), fill=RED), 3)
    turned(lambda a: draw.line(oval(c, a, 104, 35) + [oval(c, a, 104, 35)[0]], fill=BLACK, width=7), 3)
    pupil(draw, c, 27)


def obito(draw, c):
    # Three hooked blades whose backs open into triangles.
    turned(lambda a: blade(draw, c, a, 14, 116, 34, 1.5), 3)
    turned(lambda a: blade(draw, c, a + 0.42, 40, 92, 13, 0.95, RED), 3)
    draw.ellipse([c - 34, c - 34, c + 34, c + 34], fill=BLACK)
    pupil(draw, c, 30)
    draw.ellipse([c - 9, c - 9, c + 9, c + 9], fill=RED)


def shisui(draw, c):
    # A four-pointed shuriken.
    turned(lambda a: blade(draw, c, a, 6, 114, 40, 0.35), 4)
    draw.ellipse([c - 21, c - 21, c + 21, c + 21], fill=RED)
    pupil(draw, c, 12)


def madara(draw, c):
    # Three rings on a heavy band, each drawn out into a tail.
    draw.ellipse([c - 72, c - 72, c + 72, c + 72], outline=BLACK, width=20)

    def ring(a):
        x, y = polar(c, c, 66, a)
        draw.ellipse([x - 36, y - 36, x + 36, y + 36], fill=BLACK)
        draw.ellipse([x - 15, y - 15, x + 15, y + 15], fill=RED)
        blade(draw, c, a + 0.35, 86, 112, 22, 0.75)
    turned(ring, 3)
    pupil(draw, c, 17)


def izuna(draw, c):
    # Three straight bars that widen outward, joined at the pupil.
    def bar(a):
        near, far = 0.75, 0.32
        draw.polygon([polar(c, c, 14, a - near), polar(c, c, 108, a - far), polar(c, c, 116, a), polar(c, c, 108, a + far), polar(c, c, 14, a + near)], fill=BLACK)
        x, y = polar(c, c, 82, a)
        draw.ellipse([x - 11, y - 11, x + 11, y + 11], fill=RED)
    turned(bar, 3)
    pupil(draw, c, 24)


def fugaku(draw, c):
    # Three crescents, back to back.
    def moon(a):
        x, y = polar(c, c, 62, a)
        draw.ellipse([x - 48, y - 48, x + 48, y + 48], fill=BLACK)
        x, y = polar(c, c, 88, a + 0.38)
        draw.ellipse([x - 38, y - 38, x + 38, y + 38], fill=RED)
    turned(moon, 3)
    pupil(draw, c, 28)


def shin(draw, c):
    # A saw: a black disc with six hooked teeth, two eyes of red in it.
    turned(lambda a: blade(draw, c, a, 52, 114, 24, 0.5), 6)
    draw.ellipse([c - 62, c - 62, c + 62, c + 62], fill=BLACK)
    turned(lambda a: draw.polygon(oval(c, a, 24, 11, 34), fill=RED), 2)
    draw.ellipse([c - 7, c - 7, c + 7, c + 7], fill=RED)


def sarada(draw, c):
    # Six petals round a six-pointed heart.
    turned(lambda a: draw.polygon(oval(c, a, 38, 23, 70), fill=BLACK), 6)
    turned(lambda a: draw.polygon(oval(c, a, 20, 7, 74), fill=RED), 6)
    turned(lambda a: blade(draw, c, a + math.pi / 6, 6, 62, 18, 0), 6)
    pupil(draw, c, 20)


def indra(draw, c):
    # A coil of three tails that never leaves the pupil.
    def tail(a):
        pts = [polar(c, c, 16 + t * 0.68, a + t * 0.026) for t in range(0, 140)]
        for i, (x, y) in enumerate(pts):
            w = 17 - 11 * i / len(pts)
            draw.ellipse([x - w, y - w, x + w, y + w], fill=BLACK)
    turned(tail, 3)
    pupil(draw, c, 26)
    draw.ellipse([c - 12, c - 12, c + 12, c + 12], fill=RED)


# ------------------------------------------------------------------ more of our own

def crows_wheel(draw, c):
    # Five wings in flight round the pupil.
    turned(lambda a: blade(draw, c, a, 22, 114, 25, 0.95), 5)
    turned(lambda a: blade(draw, c, a + 0.5, 38, 78, 9, 0.7), 5)
    pupil(draw, c, 32)
    draw.ellipse([c - 10, c - 10, c + 10, c + 10], fill=RED)


def sun_gate(draw, c):
    # Twelve rays behind a gate.
    turned(lambda a: blade(draw, c, a, 60, 114, 11, 0), 12)
    draw.ellipse([c - 66, c - 66, c + 66, c + 66], fill=BLACK)
    draw.ellipse([c - 48, c - 48, c + 48, c + 48], fill=RED)
    draw.rectangle([c - 34, c - 32, c - 20, c + 40], fill=BLACK)
    draw.rectangle([c + 20, c - 32, c + 34, c + 40], fill=BLACK)
    draw.rectangle([c - 46, c - 34, c + 46, c - 20], fill=BLACK)
    pupil(draw, c, 13)


def black_lotus(draw, c):
    # Two crowns of pointed petals, one inside the other.
    def petal(a, near, far, wide):
        mid = (near + far) / 2
        draw.polygon([polar(c, c, near, a), polar(c, c, mid, a - wide), polar(c, c, far, a), polar(c, c, mid, a + wide)], fill=BLACK)
    turned(lambda a: petal(a, 34, 116, 0.33), 8)
    turned(lambda a: draw.line([polar(c, c, 58, a), polar(c, c, 100, a)], fill=RED, width=6), 8)
    turned(lambda a: petal(a + math.pi / 8, 10, 62, 0.42), 8)
    draw.ellipse([c - 16, c - 16, c + 16, c + 16], fill=RED)
    pupil(draw, c, 9)


def serpent_coil(draw, c):
    # Two snakes chasing each other's tail.
    for side in (0, math.pi):
        for i in range(120):
            t = i / 119
            x, y = polar(c, c, 80 - 8 * math.sin(t * 9), side + t * 2.75)
            w = 6 + 13 * t ** 0.7
            draw.ellipse([x - w, y - w, x + w, y + w], fill=BLACK)
        x, y = polar(c, c, 80 - 8 * math.sin(9), side + 2.82)
        draw.ellipse([x - 25, y - 25, x + 25, y + 25], fill=BLACK)
        draw.ellipse([x - 7, y - 7, x + 7, y + 7], fill=RED)
    turned(lambda a: blade(draw, c, a, 4, 44, 12, 0), 4)
    pupil(draw, c, 13)


def shattered_star(draw, c):
    # A five-pointed star broken along its lines.
    pts = [polar(c, c, 114 if i % 2 == 0 else 46, i * math.pi / 5 - math.pi / 2) for i in range(10)]
    draw.polygon(pts, fill=BLACK)
    for i in range(10):
        draw.line([(c, c), pts[i]], fill=RED, width=6 if i % 2 else 4)
    draw.ellipse([c - 26, c - 26, c + 26, c + 26], fill=RED)
    pupil(draw, c, 18)


def nine_blades(draw, c):
    # Nine thin swords, points out, held by a ring.
    def sword(a):
        blade(draw, c, a, 44, 116, 10, 0)
        draw.line([polar(c, c, 54, a - 0.2), polar(c, c, 54, a + 0.2)], fill=BLACK, width=8)
    turned(sword, 9)
    draw.ellipse([c - 44, c - 44, c + 44, c + 44], outline=BLACK, width=10)
    pupil(draw, c, 20)


PATTERNS = [five_petals, twin_moons, whirlpool, thorn_crown, lattice, eclipse, tide, broken_halo,
            itachi, sasuke, obito, shisui, madara, izuna, fugaku, shin, sarada, indra,
            crows_wheel, sun_gate, black_lotus, serpent_coil, shattered_star, nine_blades]


def cell(fn, size):
    img = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    draw = ImageDraw.Draw(img)
    c = iris(draw)
    fn(draw, c)
    # whatever the design cut into, the iris keeps its round black rim
    round_ = Image.new("L", (S, S), 0)
    ImageDraw.Draw(round_).ellipse([2, 2, S - 3, S - 3], fill=255)
    img.putalpha(round_)
    draw.ellipse([2, 2, S - 3, S - 3], outline=BLACK, width=9)
    return img.resize((size, size), Image.LANCZOS)


def atlas():
    out = Image.new("RGBA", (CELL * len(PATTERNS), CELL), (0, 0, 0, 0))
    for i, fn in enumerate(PATTERNS):
        out.paste(cell(fn, CELL), (CELL * i, 0))
    out.save(os.path.join(ROOT, "entity", "mangekyo_patterns.png"))


def eye_icon(fn, name, pair):
    big = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(big)
    if pair:
        # Two small eyes in a sealed jar (a glass outline).
        d.rounded_rectangle([40, 30, 216, 236], 30, fill=(180, 220, 230, 90), outline=(220, 240, 245, 255), width=10)
        d.rectangle([60, 14, 196, 40], fill=(120, 80, 50, 255))
        for ox, oy in ((96, 104), (160, 168)):
            d.ellipse([ox - 46, oy - 46, ox + 46, oy + 46], fill=(240, 236, 230, 255))
            sub = cell(fn, 72)
            big.alpha_composite(sub, (ox - 36, oy - 36))
    else:
        d.ellipse([28, 28, 228, 228], fill=(240, 236, 230, 255), outline=(90, 40, 40, 255), width=8)
        big.alpha_composite(cell(fn, 150), (53, 53))
    big.resize((16, 16), Image.LANCZOS).save(os.path.join(ROOT, "item", name + ".png"))


def rings_icon(name):
    """The jar again, and in it two eyes that are all rings."""
    big = Image.new("RGBA", (S, S), (0, 0, 0, 0))
    d = ImageDraw.Draw(big)
    d.rounded_rectangle([40, 30, 216, 236], 30, fill=(196, 188, 236, 90), outline=(232, 226, 250, 255), width=10)
    d.rectangle([60, 14, 196, 40], fill=(58, 44, 82, 255))
    for ox, oy in ((92, 100), (162, 170)):
        for r, c in ((48, (30, 20, 58, 255)), (44, (192, 178, 236, 255)), (33, (52, 38, 96, 255)), (27, (206, 194, 246, 255)), (15, (24, 16, 44, 255))):
            d.ellipse([ox - r, oy - r, ox + r, oy + r], fill=c)
    big.resize((16, 16), Image.LANCZOS).save(os.path.join(ROOT, "item", name + ".png"))


def tomoe(draw, c):
    for i in range(3):
        a = i * 2 * math.pi / 3 - math.pi / 2
        px, py = polar(c, c, 66, a)
        draw.ellipse([px - 20, py - 20, px + 20, py + 20], fill=BLACK)
        tail = [polar(px, py, 18, a + 1.4), polar(px, py, 40, a + 2.3), polar(px, py, 18, a + 2.6)]
        draw.polygon(tail, fill=BLACK)
    draw.ellipse([c - 64, c - 64, c + 64, c + 64], outline=DARK_RED, width=4)
    pupil(draw, c, 20)


if __name__ == "__main__":
    atlas()
    eye_icon(tomoe, "sharingan_eye", False)
    eye_icon(thorn_crown, "mangekyo_eyes", True)
    rings_icon("rinnegan_eyes")
    print("wrote the pattern atlas and three item icons")
