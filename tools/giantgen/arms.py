# Read by gen_giant.py: what the guardian fights with. Every weapon is a bone named w_*; held ones lie along -z through the
# palm at (28, -20, 6), so a blade points ahead when the arm hangs and up when the arm is raised in front.
GRIP = np.array([28.0, -20.0, 6.0])


def held(name, s=1, on=None):
    d = 'r' if s > 0 else 'l'
    return bone(name, m(GRIP, s), on or 'hand_' + d)


def along_z(g, pts):
    return [(g[0] + x, g[1] + y, g[2] - z) for x, y, z in pts]


def grip(name, g, back=13, front=9, wide=3.6):
    tube(name, 3, along_z(g, [(0, 0, -back), (0, 0, front)]), wide, wide * .85, ROPE, .8, n=14, k=7, twist=math.pi * 6, tone=.5)
    ball(name, 3, along_z(g, [(0, 0, -back - 2)])[0], (3, 3, 3), TRIM, .8, k=8, m=5)


def flame_blade(name, g, z0, z1, wide, order=.86, waves=3, bow=0.0, thick=3.2, tone=.7, tip=.12):
    """A blade like a held flame: its edge swells and thins on the way to the point."""
    n = 26
    t = np.linspace(0, 1, n)
    y = np.sin(t * math.pi * waves) * wide * .16 * (t + .2) + bow * t ** 2
    w = wide * (1 + .22 * np.sin(t * math.pi * waves * 1.5 + 1)) * np.where(t > 1 - tip * 2, np.maximum((1 - t) / (tip * 2), .02) ** .7, 1) * np.minimum(1, .55 + t * 4)
    path = [(g[0], g[1] + b, g[2] - (z0 + (z1 - z0) * a)) for a, b in zip(t, y)]
    tube(name, 3, path, w, thick * np.maximum(1 - t, .12) ** .5, BLADE, order, up=(0, 1, 0), k=8, shape='lens', straight=True, tone=tone)
    # the hotter line through it
    tube(name, 3, path[1:-2], np.maximum(w[1:-2] * .22, .3), thick * 1.25 * np.maximum(1 - t[1:-2], .12) ** .5, GLOW, order + .04, up=(0, 1, 0), k=6, straight=True, tone=.9)


def guard_leaves(name, g, z, n, l, w, order=.82, lean=.45):
    for j in range(n):
        a = 2 * math.pi * j / n + math.pi / 2
        d = np.array([math.cos(a) * .55, math.sin(a), 0])
        root = np.array([g[0], g[1], g[2] - z]) + d * 1.5
        petal(name, 3, root, root + d * l + [0, 0, -l * lean], (0, 0, -1), w, PLATE, order, curl=-.12, cup=.3, rows=7, point=.8)


# the sword: one long flame with a leaf guard
held('w_sword')
grip('w_sword', GRIP)
guard_leaves('w_sword', GRIP, 9, 4, 13, 9)
flame_blade('w_sword', GRIP, 9, 104, 11.5, bow=9)

# the drinking blade: a gourd that pours a blade; whoever it runs through is sealed in it
held('w_totsuka')
G = GRIP
prof = np.array([[-15, 1.6], [-13, 4.6], [-9, 6.6], [-5, 5.6], [-2, 3.4], [1, 3.8], [4, 5.2], [7, 5.0], [10, 3.2], [12, 2.4], [14, 3.6]])
a = np.arange(12) / 12 * 2 * math.pi
grid('w_totsuka', 3, np.stack([np.stack([G[0] + np.cos(a) * r, G[1] + np.sin(a) * r, np.full(12, G[2] - z)], 1) for z, r in prof]), MASK, .8, .45, closed=True, flip=False)
ring('w_totsuka', 3, along_z(G, [(0, 0, -1)])[0], (0, 0, 1), 4.4, 2, ROPE, .84, n=14, k=5)
n = 40
t = np.linspace(0, 1, n)
path = [(G[0] + math.sin(a * 9 + 1) * 2.2 * a, G[1] + math.sin(a * 7) * 5 * (a + .15) + 6 * a * a, G[2] - 13 - 98 * a) for a in t]
w = (6 + 7 * np.sin(t * math.pi * .9 + .2) + 2.4 * np.sin(t * 21)) * np.where(t > .8, np.maximum((1 - t) / .2, .02) ** .6, 1)
tube('w_totsuka', 3, path, w, np.maximum(w * .5, .3), BLADE, .86, k=9, straight=True, tone=.8, twist=1.2)
for j in range(7):  # drops thrown off it
    q = .2 + j * .11
    p = np.array(path[int(q * (n - 1))]) + [math.sin(j * 2.4) * 4, math.cos(j * 1.9) * 8, 0]
    ball('w_totsuka', 3, p, (1.4, 1.4, 2.6), BLADE, .94, k=6, m=4, tone=.9)

# the mirror: a disc nothing gets past, hung on nothing before its left side
bone('w_yata', (-50, 58, -14), 'chest')
Y = np.array([-50.0, 58.0, -14.0])
prof = [(0, -3.4), (5, -3.4), (6, -2), (12, -2.2), (13, -3.6), (15, -3.6), (16, -2), (22, -1.4), (23, -3), (25.5, -2.4), (26, 0), (23, 1.6), (0, 2)]
a = np.arange(36) / 36 * 2 * math.pi
rows = np.stack([np.stack([Y[0] - np.cos(a) * r, Y[1] + np.sin(a) * r, np.full(36, Y[2] + z)], 1) for r, z in prof])
grid('w_yata', 3, rows, MIRROR, .8, .6, closed=True, v=np.array([p[0] for p in prof], float)[:, None], flip=True)
for j in range(9):
    q = 2 * math.pi * j / 9 + math.pi / 2
    d = np.array([math.cos(q), math.sin(q), 0])
    petal('w_yata', 3, Y + d * 23, Y + d * 36, (0, 0, -1), 13, PLATE, .86 + j * .008, curl=.25, cup=.3, rows=7)

# two blades, one for each hand
for s, d in SIDES:
    name = held('w_blade_' + d, s)
    g = np.array(m(GRIP, s))
    grip(name, g, 10, 8)
    guard_leaves(name, g, 8, 2, 10, 8, lean=.8)
    flame_blade(name, g, 8, 84, 10, waves=4, bow=-12 if s > 0 else -12)

# beads on a cord, each a drop that bends to a point, worn round its neck until it throws them
bone('w_magatama', (0, 60, -31), 'chest')


def on_chest(a, y, grow):
    return chest_at(np.array(float(a)), y, grow)


cord = [on_chest(a, 77 - 24 * math.sin(rad(a)) ** 1.5, 5.4) for a in np.linspace(4, 176, 22)]
tube('w_magatama', 3, cord, 1.3, None, ROPE, .8, n=30, k=5)
for j in range(7):
    at = 90 + (j - 3) * 19
    c = on_chest(at, 77 - 24 * math.sin(rad(at)) ** 1.5 - 3, 6.4)
    size = 1.45 - abs(j - 3) * .14
    face = unit(c * [1, 0, 1])
    side = unit(np.cross([0, 1, 0], face))
    down = np.array([0, -1.0, 0])
    pts = [c - down * 3 * size, c + down * 1.2 * size, c + down * 4 * size + side * 1.6 * size, c + down * 4.6 * size + side * 5 * size]
    tube('w_magatama', 3, pts, np.array([1.6, 6, 6.2, 4, .4]) * size, np.array([1.2, 3.6, 3.6, 2.6, .3]) * size, GLOW, .84 + j * .015, up=side, n=11, k=8, tone=.55)

# the spear: a shaft with a head that turns like a drill
held('w_spear')
tube('w_spear', 3, along_z(GRIP, [(0, 0, -62), (0, 0, 66)]), 3.4, None, HORN, .8, n=16, k=7, tone=.5)
tube('w_spear', 3, along_z(GRIP, [(0, 0, -62), (0, 0, -74)]), [5, .4], [3, .4], BLADE, .84, n=5, k=6)
for j in range(3):
    n = 28
    t = np.linspace(0, 1, n)
    q = j * 2.094 + t * 7
    r = 7.5 * np.sin(np.clip(t * 1.25, 0, 1) * math.pi * .5) * (1 - t) ** .8 + .1
    tube('w_spear', 3, [(GRIP[0] + math.cos(b) * c, GRIP[1] + math.sin(b) * c, GRIP[2] - 62 - 46 * a) for a, b, c in zip(t, q, r)], 6.4 * (1 - t) ** .6 + .3, 3 * (1 - t) ** .6 + .3, BLADE, .86 + j * .02,
         k=6, straight=True, tone=.75, shape='lens')
ring('w_spear', 3, along_z(GRIP, [(0, 0, 60)])[0], (0, 0, 1), 4.4, 3, TRIM, .85, n=14, k=6)
for j in range(4):
    q = j * 1.57 + .6
    tube('w_spear', 3, [along_z(GRIP, [(math.cos(q) * 3, math.sin(q) * 3, 58)])[0], along_z(GRIP, [(math.cos(q) * 7, math.sin(q) * 7 - 4, 48)])[0], along_z(GRIP, [(math.cos(q) * 6, math.sin(q) * 6 - 9, 34)])[0]], [2, 5, .4],
         [1.5, 2.5, .4], MANE, .9, n=8, k=6, shape='lens')

# the bow, in its left hand: two horns of flame and a string of light; the arrow lies along the arm
bone('w_bow', m(GRIP, -1), 'hand_l')
g = np.array(m(GRIP, -1))
for e in (1, -1):
    limb = [(g[0], g[1] - 2, g[2] + e * 5), (g[0], g[1] - 7, g[2] + e * 26), (g[0], g[1] + 2, g[2] + e * 48), (g[0], g[1] + 19, g[2] + e * 58), (g[0], g[1] + 17, g[2] + e * 72)]
    tube('w_bow', 3, limb, [5.4, 7, 6, 4, .4], [4.4, 4.4, 3.6, 2.6, .4], HORN, .82, up=(0, 1, 0), n=20, k=8, tone=.6)
    for j, (z, l) in enumerate(((20, 16), (32, 14), (43, 11))):
        root = np.array([g[0], g[1] - 5 + j * 2.4, g[2] + e * z])
        petal('w_bow', 3, root, root + [0, -l * .75, e * l * .8], (1, 0, 0), 7, BLADE, .86 + j * .02, curl=0, cup=.1, rows=7, thick=1.6, side=.15 * e)
    tube('w_bow', 3, [(g[0], g[1] + 19, g[2] + e * 58), (g[0], g[1] + 21, g[2])], .9, None, GLOW, .93, n=6, k=5, tone=1)
tube('w_bow', 3, [(g[0], g[1] - 2, g[2] - 7), (g[0], g[1] - 2, g[2] + 7)], 5, 4.4, ROPE, .8, n=8, k=7, twist=math.pi * 3)
bone('w_arrow', m(GRIP, -1), 'hand_l')
tube('w_arrow', 3, [(g[0] + 3.4, g[1] + 21, g[2]), (g[0] + 3.4, g[1] - 44, g[2])], 1.8, None, GLOW, .86, up=(0, 0, 1), n=10, k=6, tone=.9)
tube('w_arrow', 3, [(g[0] + 3.4, g[1] - 38, g[2]), (g[0] + 3.4, g[1] - 46, g[2]), (g[0] + 3.4, g[1] - 64, g[2])], [2, 11, .4], [2, 3.4, .4], BLADE, .9, up=(0, 0, 1), n=12, k=8, shape='lens', tone=.85)
for j in range(3):
    q = j * 2.094
    d = np.array([math.cos(q), 0, math.sin(q)])
    root = np.array([g[0] + 3.4, g[1] + 6, g[2]]) + d
    petal('w_arrow', 3, root, root + d * 5 + [0, 17, 0], np.cross(d, [0, 1, 0]), 6, MANE, .9, curl=0, cup=0, rows=6, thick=.6)

# the wheel: four hooked blades round an eye that swallows
bone('w_shuriken', (40, -22, 6), 'hand_r')
c = np.array([40.0, -22.0, 6.0])
ring('w_shuriken', 3, c, (1, 0, 0), 8, 4.4, TRIM, .8, n=22, k=6)
ring('w_shuriken', 3, c, (1, 0, 0), 4.6, 1.6, GLOW, .84, n=16, k=5, tone=1)
for j in range(4):
    q0 = j * math.pi / 2
    pts = []
    for a in np.linspace(0, 1, 12):
        q, r = q0 + a * 1.25, 8 + 30 * a
        pts.append(c + [0, math.sin(q) * r, math.cos(q) * r])
    tube('w_shuriken', 3, pts, [9, 13, 12, 8, .4], [3.4, 3.6, 3, 2, .3], BLADE, .85 + j * .025, up=(0, math.sin(q0 + 1), math.cos(q0 + 1)), k=8, shape='lens', straight=True, tone=.7)

# five blades that hang behind it
bone('w_floating', (0, 60, 30), 'chest')
for j in range(5):
    q = rad(90 + (j - 2) * 34)
    p = np.array([math.cos(q) * 58, 66 + math.sin(q) * 42, 34.0])
    name = bone(f'w_float{j}', p, 'w_floating')
    d = np.array([math.cos(q), math.sin(q), 0])
    x = np.array([-d[1], d[0], 0])
    tube(name, 3, [p - d * 26, p - d * 12], 3.4, None, ROPE, .8 + j * .02, up=x, n=9, k=6, twist=math.pi * 4)
    petal(name, 3, p - d * 12, p - d * 10 + x * 9, (0, 0, -1), 7, TRIM, .82 + j * .02, curl=0, cup=.2, rows=5)
    petal(name, 3, p - d * 12, p - d * 10 - x * 9, (0, 0, -1), 7, TRIM, .82 + j * .02, curl=0, cup=.2, rows=5)
    tube(name, 3, [p - d * 11, p + d * 8, p + d * 24 + x * 2, p + d * 40 + x * 5], [5, 8, 8.4, .4], [2.6, 2.8, 2.2, .3], BLADE, .86 + j * .02, up=x, n=14, k=8, shape='lens', tone=.75)
