# Read by gen_giant.py: layer 4, its legs, and layer 5, the colossus. The hips are where the spine ends; below them the giant
# stands 74 pixels tall, so with legs the whole model is drawn that much higher (client/giant/GiantShape.LEGS).
bone('hips', (0, 12, 10), 'root')
ball('hips', 4, (0, 10, 14), (12, 7, 8), BONE, 0, k=14, m=8)
for s, d in SIDES:
    petal('hips', 4, m((4, 6, 16), s), m((24, 24, 9), s), (s * .4, .2, -1), 20, BONE, .02, curl=.12, cup=-.35, thick=2, bulge=.6, point=.5)
    leg, shin, foot = bone('leg_' + d, m((13, 9, 10), s), 'hips'), bone('shin_' + d, m((16.5, -28, 5), s), 'leg_' + d), bone('foot_' + d, m((17.5, -64, 11), s), 'shin_' + d)
    ball(leg, 4, m((13, 9, 10), s), 6.2, BONE, .05, k=10, m=7)
    tube(leg, 4, ms([(13, 9, 10), (17, -4, 8), (17.5, -18, 5.4), (16.5, -28, 5)], s), [8, 6, 5.6, 9], [7, 6, 5.6, 8], BONE, .1, up=(0, 0, 1), n=12, k=9)
    ball(shin, 4, m((16.5, -28, 4), s), (5.6, 5, 5.4), BONE, .24, k=10, m=6)
    tube(shin, 4, ms([(16.5, -29, 5.5), (17.2, -42, 9), (17.6, -55, 11), (17.5, -64, 11)], s), [8, 6, 4.8, 6.4], [7, 5.4, 4.6, 6], BONE, .28, up=(0, 0, 1), n=12, k=9)
    for j in range(4):
        a0 = j * 1.57
        turn = [m((16 + math.cos(a0 + t * 2.6) * (7.6 - t * 1.6), 4 - t * 30, 7.4 + math.sin(a0 + t * 2.6) * (7.8 - t * 1.8)), s) for t in np.linspace(0, 1, 8)]
        tube(leg, 4, turn, [1.4, 6.4, 6, 1.4], [1, 2.8, 2.6, 1], SINEW, .14 + j * .03, up=(s, 0, 0), n=14, k=6, shape='lens')
        turn = [m((17.4 + math.cos(a0 + .7 + t * 2) * (6.8 - t * 3), -31 - t * 31, 8 + t * 3 + math.sin(a0 + .7 + t * 2) * (7.4 - t * 3.4)), s) for t in np.linspace(0, 1, 8)]
        tube(shin, 4, turn, [1.4, 6, 4, 1.2], [1, 2.6, 2, 1], SINEW, .32 + j * .03, up=(s, 0, 0), n=14, k=6, shape='lens')
    # the foot: a long heel, three splayed toes with claws
    ball(foot, 4, m((17.5, -65, 11), s), (5, 4.4, 5.4), BONE, .44, k=9, m=6)
    tube(foot, 4, ms([(17.5, -66, 14), (17.5, -71, 18), (17.5, -73, 25)], s), [6, 4.6, .5], [5, 4, .5], HORN, .46, n=7, k=7)
    for j in range(3):
        q = rad((j - 1) * 23 + 6)
        dx, dz = math.sin(q), -math.cos(q)
        tube(foot, 4, ms([(17.5, -65, 9), (17.5 + dx * 9, -69, 9 + dz * 9), (17.5 + dx * 17, -71, 9 + dz * 17)], s), [6, 5.4, 5], [6, 5.4, 5], BONE, .48 + j * .02, n=8, k=8)
        tube(foot, 4, ms([(17.5 + dx * 16, -70.6, 9 + dz * 16), (17.5 + dx * 22, -69.8, 9 + dz * 22), (17.5 + dx * 29, -73.4, 9 + dz * 29)], s), [5, 4.4, .4], [5, 4, .4], HORN, .54 + j * .02, n=7, k=7)
    # leaves on the legs: thigh, knee, shin, instep
    petal(leg, 4, m((21, 8, 6), s), m((26, -26, 5), s), (s, 0, -.25), 23, PLATE, .5, curl=.14, cup=.5)
    petal(leg, 4, m((14, 6, -1), s), m((17, -24, -4), s), (s * .1, 0, -1), 20, PLATE, .54, curl=.1, cup=.5)
    petal(shin, 4, m((16.6, -36, -.5), s), m((16.6, -17, -5), s), (0, 0, -1), 14, PLATE, .6, curl=.28, cup=.5)
    petal(shin, 4, m((17, -28, 1), s), m((17.5, -65, 4), s), (0, 0, -1), 16, PLATE, .62, curl=.03, cup=.6, bulge=.3)
    for e in (1, -1):
        petal(shin, 4, m((17.4 + e * 4, -62, 11), s), m((17.4 + e * 11, -32, 14), s), (s * e, 0, .2), 13, PLATE, .66, curl=.18, cup=.5, bulge=.35)
    ring(shin, 4, m((17.5, -61, 11), s), (0, 1, 0), 8, 3.6, TRIM, .68, n=16, k=6)
    petal(foot, 4, m((17.5, -61, 7), s), m((18.5, -70, -7), s), (0, .7, -.5), 14, PLATE, .7, curl=-.08, cup=.5)

# a wide cloth of flame round the legs, open before and behind so they can stride
for lay, (y1, flare, w, o, n) in enumerate(((-52, 2.05, 27, .7, 5), (-30, 1.85, 23, .78, 5))):
    for s, d in SIDES:
        for j in range(n):
            a = 90 + s * (30 + (j + .5) * 128 / n)
            root, tip = waist_at(np.array(a), 26.0, lay * 2), waist_at(np.array(a), float(y1), 0) * [flare, 1, flare]
            name = f'hem_{d}{j}'
            if name not in bones:
                bone(name, root, 'hips')
            petal(name, 4, root, tip, root * [1, 0, 1], w, (MANE, CLOTH)[lay], o + j * .02, curl=.12, cup=.25, rows=13, bulge=.65, point=.5)
for s in (1, -1):  # two long strips before and behind
    for z, a in ((-1, 90 + s * 9), (1, 270 + s * 12)):
        root, tip = waist_at(np.array(a), 32.0, 3), waist_at(np.array(a), -38.0, 0) * [1.25, 1, 1.5]
        petal('hips', 4, root, tip, (0, 0, z), 13, PLATE, .86, curl=.06, cup=.12, rows=13, bulge=.7, point=.5)


# ------------------------------------------------------------------ 5: the colossus
# four wings: a bent spar each, and long banners hung from it like the pages of a book
for s, d in SIDES:
    for w, (tip, elbow, long, o) in enumerate((((118, 176, 40), (64, 128, 44), 92, .0), ((112, 70, 52), (62, 84, 50), 72, .06))):
        name = bone(f'wing_{d}{w}', m((14, 66 - w * 12, 25), s), 'chest')
        spar = curve(ms([(8, 64 - w * 12, 24), (30, 84 - w * 10, 36), elbow, tip], s), 26)
        tube(name, 5, spar, [9, 8, 6.6, 5, .5], [7, 6, 5, 4, .5], HORN, o, k=8, straight=True, tone=.5)
        for j in range(3):
            p = spar[6 + j * 6]
            tube(name, 5, [p, p + [s * 3, 9, 3], p + [s * 9, 15, 5]], [5, 3.6, .4], None, HORN, o + .1 + j * .05, n=5, k=6)
        for j in range(6):
            i = 5 + int(j * 3.9)
            p = spar[i]
            q = spar[min(i + 3, 25)]
            across = unit(q - p) * 20
            l = long * (1 - .32 * abs(j - 3) / 3) * (.72 + .28 * j / 5)
            drop = unit(np.array([s * (.18 + .11 * j), -1, .28]))
            rows, cols = 13, 6
            P = np.zeros((rows, cols, 3))
            for r, t in enumerate(np.linspace(0, 1, rows)):
                for c, u in enumerate(np.linspace(-.5, .5, cols)):
                    width = 1 - .35 * t ** 3
                    notch = 9 * t ** 6 * (1 - abs(u) * 2) * -1
                    P[r, c] = p + across * u * width + drop * (l * t + notch) + np.array([0, 0, 1]) * (3 * math.sin(t * 5 + j) * t + 2.4 * math.cos(u * 6) - j * 1.6)
            if s < 0:
                P = P[:, ::-1]
            cloth(name, 5, P[::-1], CLOTH if j % 2 else MANE, o + .16 + j * .035, .55, along=np.linspace(1, 0, rows)[:, None])
            tube(name, 5, [p + across * -.55, p + across * .55], 2.6, None, TRIM, o + .14 + j * .035, n=3, k=6, tone=.8)

# the ring of lanterns behind its head
bone('halo', (0, 112, 27), 'chest')
ring('halo', 5, (0, 112, 27), (0, 0, 1), 47, 3.4, TRIM, .4, n=56, k=6, tone=.7)
ring('halo', 5, (0, 112, 27), (0, 0, 1), 40, 1.4, GLOW, .44, n=48, k=5, tone=1)
for j in range(9):
    q = rad(90 + (j - 4) * 32)
    p = np.array([math.cos(q) * 47, 112 + math.sin(q) * 47, 27.0])
    d = np.array([math.cos(q), math.sin(q), 0])
    petal('halo', 5, p + d * 1, p + d * 17, (0, 0, -1), 10, PLATE, .48 + j * .01, curl=.1, cup=.3, rows=7)
    if j % 2 == 0:
        c = p + [0, -9, 0]
        tube('halo', 5, [p, c + [0, 5, 0]], 1, None, ROPE, .6, n=3, k=5)
        prof = np.array([[-5.6, 1.6], [-5, 3], [-3, 4.6], [0, 5.2], [3, 4.6], [5, 3], [5.6, 1.6]])
        a = -np.arange(10) / 10 * 2 * math.pi
        grid('halo', 5, np.stack([np.stack([c[0] + np.cos(a) * r, np.full(10, c[1] + y), c[2] + np.sin(a) * r], 1) for y, r in prof]), GLOW, .62 + j * .01, .8, closed=True)
        for y in (-5.4, 5.4):
            ring('halo', 5, c + [0, y, 0], (0, 1, 0), 2.6, 1.8, HORN, .64, n=10, k=5)

# plates close over the breast, the face and the shoulders
for s, d in SIDES:
    for j in range(4):
        root, tip = chest_at(66, 70 - j * 9, 4), chest_at(14, 64 - j * 9.5, 7)
        petal('chest', 5, root * [s, 1, 1], tip * [s, 1, 1], (s * .5, .15, -1), 14, PLATE, .3 + j * .05, curl=.22, cup=.35, rows=8)
    petal('head', 5, m((3.5, 97, -13), s), m((11, 74, -12), s), (s * .5, 0, -1), 11, MASK, .66, curl=.06, cup=.45, bulge=.35)      # the lower face
    petal('head', 5, m((4, 118, -8), s), m((20, 146, -14), s), (s * .3, 0, -1), 10, PLATE, .7, curl=.16, cup=.35)                    # horns of its helm
    tube('head', 5, ms([(7, 120, 4), (17, 131, 15), (33, 142, 21), (50, 146, 17), (61, 156, 8)], s), [6, 5.4, 4.6, 3.6, .4], None, HORN, .72, n=20, k=8)
    for at, bend, tip in (((24, 137, 18.6), (30, 148, 12), (29, 159, 5)), ((40, 144.5, 20), (45, 155, 19), (43, 167, 15)), ((50, 146, 17), (61, 146, 20), (70, 151, 22))):
        tube('head', 5, ms([at, bend, tip], s), [3.4, 2.4, .3], None, HORN, .8, n=8, k=6)
    for j in range(3):
        q = (j - 1) * 30
        root = (20, 82, 8 + math.sin(rad(q)) * 9)
        tip = (20 + math.cos(rad(q)) * 34, 98 + (1 - abs(j - 1)) * 6, 8 + math.sin(rad(q)) * 34)
        petal('mantle_' + d, 5, m(root, s), m(tip, s), (s * -.6, 1, 0), 20, PLATE, .5 + j * .03, curl=.36, cup=.35, rows=10)
petal('head', 5, (0, 118, -9), (0, 152, -15), (0, 0, -1), 9, PLATE, .76, curl=.12, cup=.35)
petal('chest', 5, (0, 74, -20), (0, 44, -32), (0, 0, -1), 13, TRIM, .54, curl=.03, cup=.4, bulge=.5)
