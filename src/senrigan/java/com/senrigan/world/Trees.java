package com.senrigan.world;

import com.senrigan.atlas.Rand;
import com.senrigan.atlas.Terrain;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.BambooStalkBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BambooLeaves;

/** The shapes of trees and rocks. Everything is drawn from the plant's own seed, the same in every chunk it reaches into. */
final class Trees {
    private Trees() {}

    private static BlockState leaves(Block b, boolean keep) {
        return b.defaultBlockState().setValue(LeavesBlock.PERSISTENT, keep).setValue(LeavesBlock.DISTANCE, 3);
    }

    private static final BlockState OAK = leaves(Blocks.OAK_LEAVES, false), DARK = leaves(Blocks.DARK_OAK_LEAVES, false), BIRCH = leaves(Blocks.BIRCH_LEAVES, false),
            SPRUCE = leaves(Blocks.SPRUCE_LEAVES, false), ACACIA = leaves(Blocks.ACACIA_LEAVES, false), JUNGLE = leaves(Blocks.JUNGLE_LEAVES, false),
            MANGROVE = leaves(Blocks.MANGROVE_LEAVES, false), CHERRY = leaves(Blocks.CHERRY_LEAVES, false), AZALEA = leaves(Blocks.AZALEA_LEAVES, false);
    private static final BlockState SNOW = Blocks.SNOW.defaultBlockState(), MOSS = Blocks.MOSS_CARPET.defaultBlockState();

    static void draw(Canvas c, Flora.Plant p) {
        Rand r = new Rand(p.seed());
        int x = p.x(), y = p.y(), z = p.z();
        double s = p.size();
        switch (p.kind()) {
            case OAK -> cloud(c, r, x, y, z, 7 * s, 3, 2.9 * s, 2 * s, Blocks.OAK_LOG, r.chance(.2) ? DARK : OAK);
            case MAPLE -> cloud(c, r, x, y, z, 7.5 * s, 4, 3.2 * s, 1.8 * s, Blocks.DARK_OAK_LOG, OAK);
            case TALL -> tall(c, r, x, y, z, 21 * s, r.chance(.35) ? Blocks.DARK_OAK_LOG : Blocks.OAK_LOG, OAK, false);
            case JUNGLE -> tall(c, r, x, y, z, 23 * s, Blocks.JUNGLE_LOG, JUNGLE, true);
            case BIRCH -> birch(c, r, x, y, z, 11 * s);
            case WILLOW -> willow(c, r, x, y, z, 7.5 * s);
            case PINE -> pine(c, r, x, y, z, 11 * s);
            case CEDAR -> cedar(c, r, x, y, z, 23 * s);
            case SNOWPINE -> snowpine(c, r, x, y, z, 13 * s, p.terrain() != Terrain.FAR_TAIGA);
            case DEAD -> bare(c, r, x, y, z, 6 * s, Blocks.STRIPPED_OAK_LOG);
            case STORM -> bare(c, r, x, y, z, 9 * s, r.chance(.5) ? Blocks.DARK_OAK_LOG : Blocks.SPRUCE_LOG);
            case ACACIA -> acacia(c, r, x, y, z, 7 * s);
            case PALM -> palm(c, r, x, y, z, 9 * s);
            case MANGROVE -> mangrove(c, r, x, y, z, 7 * s);
            case BAMBOO -> bamboo(c, r, x, y, z, 11 * s);
            case CHERRY -> cherry(c, r, x, y, z, 6.5 * s);
            case BUSH -> bush(c, r, x, y, z, s, p.terrain());
            case BOULDER -> boulder(c, r, x, y, z, s, p.terrain());
            case LOG -> fallen(c, r, x, y, z, p.terrain());
            case ELDER -> elder(c, r, x, y, z, s);
        }
    }

    // ================================================================ strokes

    private static BlockState along(Block log, double dx, double dy, double dz) {
        BlockState s = log.defaultBlockState();
        if (!s.hasProperty(RotatedPillarBlock.AXIS)) {
            return s;
        }
        double ax = Math.abs(dx), ay = Math.abs(dy) * 1.1, az = Math.abs(dz);
        return s.setValue(RotatedPillarBlock.AXIS, ay >= ax && ay >= az ? Direction.Axis.Y : ax >= az ? Direction.Axis.X : Direction.Axis.Z);
    }

    /** A limb from one point to another, {@code r0} to {@code r1} thick (0 is one block). */
    /** Bark on every side: roots and branches end in the open, where a log would show its rings. */
    private static final java.util.Map<Block, Block> BARK = java.util.Map.of(Blocks.OAK_LOG, Blocks.OAK_WOOD, Blocks.DARK_OAK_LOG, Blocks.DARK_OAK_WOOD, Blocks.SPRUCE_LOG, Blocks.SPRUCE_WOOD,
            Blocks.BIRCH_LOG, Blocks.BIRCH_WOOD, Blocks.JUNGLE_LOG, Blocks.JUNGLE_WOOD, Blocks.ACACIA_LOG, Blocks.ACACIA_WOOD, Blocks.MANGROVE_LOG, Blocks.MANGROVE_WOOD,
            Blocks.CHERRY_LOG, Blocks.CHERRY_WOOD, Blocks.STRIPPED_OAK_LOG, Blocks.STRIPPED_OAK_WOOD);

    static void limb(Canvas c, double ax, double ay, double az, double bx, double by, double bz, double r0, double r1, Block log) {
        double most = Math.max(r0, r1) + 1;
        if (!c.touches(Math.min(ax, bx) - most, Math.min(az, bz) - most, Math.max(ax, bx) + most, Math.max(az, bz) + most)) {
            return;
        }
        double dx = bx - ax, dy = by - ay, dz = bz - az, len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        BlockState s = along(BARK.getOrDefault(log, log), dx, dy, dz);
        int n = (int) Math.ceil(len * 1.6) + 1;
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n, r = r0 + (r1 - r0) * t, x = ax + dx * t, y = ay + dy * t, z = az + dz * t;
            ball(c, x, y, z, r, s);
        }
    }

    private static void ball(Canvas c, double x, double y, double z, double r, BlockState s) {
        if (r < .5) {
            c.grow(f(x), f(y), f(z), s);
            return;
        }
        int m = (int) Math.ceil(r);
        for (int k = -m; k <= m; k++) {
            for (int j = -m; j <= m; j++) {
                for (int i = -m; i <= m; i++) {
                    if (i * i + j * j + k * k <= r * r + .2) {
                        c.grow(f(x + i), f(y + j), f(z + k), s);
                    }
                }
            }
        }
    }

    /** A round upright trunk with its own thickness at foot and top. */
    static void trunk(Canvas c, double x, double y, double z, double tx, double ty, double tz, double r0, double r1, Block log) {
        double most = Math.max(r0, r1) + 1;
        if (!c.touches(Math.min(x, tx) - most, Math.min(z, tz) - most, Math.max(x, tx) + most, Math.max(z, tz) + most)) {
            return;
        }
        BlockState s = log.defaultBlockState();
        int a = f(y), b = f(ty);
        for (int h = a; h <= b; h++) {
            double t = b == a ? 0 : (h - a) / (double) (b - a), r = r0 + (r1 - r0) * t, px = x + (tx - x) * t, pz = z + (tz - z) * t;
            int m = (int) Math.ceil(r);
            for (int k = -m; k <= m; k++) {
                for (int i = -m; i <= m; i++) {
                    int bx = f(px + i), bz = f(pz + k);
                    double ex = bx + .5 - px, ez = bz + .5 - pz;
                    if (ex * ex + ez * ez <= r * r) {
                        c.grow(bx, h, bz, s);
                    }
                }
            }
        }
    }

    private static int f(double v) {
        return (int) Math.floor(v);
    }

    /** A cushion of leaves, round on top and flat below, its rim a little ragged. */
    static void puff(Canvas c, double x, double y, double z, double rx, double ry, BlockState leaf, long seed) {
        if (!c.touches(x - rx - 1, z - rx - 1, x + rx + 1, z + rx + 1)) {
            return;
        }
        int ax = Math.max(c.x0, f(x - rx)), bx = Math.min(c.x1, f(x + rx + 1)), az = Math.max(c.z0, f(z - rx)), bz = Math.min(c.z1, f(z + rx + 1));
        double under = Math.max(.7, ry * .45);
        for (int k = f(y - under); k <= f(y + ry); k++) {
            double dy = (k + .5 - y) / (k + .5 < y ? under : ry);
            for (int j = az; j <= bz; j++) {
                for (int i = ax; i <= bx; i++) {
                    double dx = (i + .5 - x) / rx, dz = (j + .5 - z) / rx, d = dx * dx + dy * dy + dz * dz;
                    if (d < .72 || d < 1.1 && d < .8 + .4 * Rand.unit(Rand.hash(seed, i * 31L + k, j, 1))) {
                        c.leaf(i, k, j, leaf);
                    }
                }
            }
        }
    }

    // ================================================================ trees

    /** A broad tree whose crown is a few round clouds on short limbs. */
    private static void cloud(Canvas c, Rand r, int x, int y, int z, double high, int limbs, double rx, double ry, Block log, BlockState leaf) {
        double lean = r.in(0, 6.28), tx = x + .5 + Math.cos(lean) * high * .12, tz = z + .5 + Math.sin(lean) * high * .12, ty = y + high;
        limb(c, x + .5, y - 1, z + .5, tx, ty, tz, 0, 0, log);
        double turn = r.in(0, 6.28);
        for (int i = 0; i < limbs; i++) {
            double a = turn + i * 6.283 / limbs + r.in(-.4, .4), len = high * r.in(.32, .5), h = y + high * r.in(.5, .72);
            double t = (h - y) / high, sx = x + .5 + (tx - x - .5) * t, sz = z + .5 + (tz - z - .5) * t;
            double ex = sx + Math.cos(a) * len, ez = sz + Math.sin(a) * len, ey = h + len * r.in(.35, .7);
            limb(c, sx, h, sz, ex, ey, ez, 0, 0, log);
            puff(c, ex, ey, ez, rx * r.in(.8, 1.05), ry * r.in(.85, 1.1), leaf, r.next());
        }
        puff(c, tx, ty, tz, rx * 1.12, ry * 1.25, leaf, r.next());
    }

    /** The Leaf's own kind of tree: a straight thick trunk, bare to half its height, then limbs a ninja can stand on. */
    private static void tall(Canvas c, Rand r, int x, int y, int z, double high, Block log, BlockState leaf, boolean vines) {
        double cx = x + 1, cz = z + 1;
        trunk(c, cx, y - 2, cz, cx, y + high, cz, 1.45, 1.1, log);
        double turn = r.in(0, 6.28);
        int roots = 4 + r.below(2);
        for (int i = 0; i < roots; i++) {
            double a = turn + i * 6.283 / roots + r.in(-.3, .3), len = r.in(2.4, 3.8);
            limb(c, cx + Math.cos(a), y + r.in(1.5, 3), cz + Math.sin(a), cx + Math.cos(a) * len, y - 1.5, cz + Math.sin(a) * len, .3, 0, log);
        }
        int limbs = 5 + r.below(3);
        for (int i = 0; i < limbs; i++) {
            double t = .48 + .46 * i / limbs, a = turn + i * 2.4 + r.in(-.3, .3), len = (1.12 - t * .62) * r.in(6.5, 9);
            double ex = cx + Math.cos(a) * len, ez = cz + Math.sin(a) * len, h = y + high * t, ey = h + len * r.in(.12, .4);
            limb(c, cx, h, cz, ex, ey, ez, i < 3 ? .5 : 0, 0, log);
            double rx = r.in(3.3, 4.5) * (1.12 - .25 * t);
            puff(c, ex, ey + .6, ez, rx, r.in(1.7, 2.5), leaf, r.next());
            if (vines) {
                hang(c, r, ex, ey - 1, ez, rx, 5);
            }
        }
        puff(c, cx, y + high + .5, cz, r.in(4, 5), r.in(2.4, 3.2), leaf, r.next());
    }

    /** Vines hanging from the rim of a crown. */
    private static void hang(Canvas c, Rand r, double x, double y, double z, double rx, int n) {
        for (int i = 0; i < n; i++) {
            double a = r.in(0, 6.28), d = rx * r.in(.4, .85);
            int px = f(x + Math.cos(a) * d), pz = f(z + Math.sin(a) * d), len = 3 + r.below(8);
            var side = switch (r.below(4)) {
                case 0 -> VineBlock.NORTH;
                case 1 -> VineBlock.SOUTH;
                case 2 -> VineBlock.EAST;
                default -> VineBlock.WEST;
            };
            BlockState v = Blocks.VINE.defaultBlockState().setValue(side, true);
            int top = f(y) + 2;
            while (top > f(y) - 3 && !c.get(px, top, pz).isAir()) {
                top--;
            }
            for (int k = 0; k < len; k++) {
                if (c.holds(px, top - k, pz) && c.get(px, top - k, pz).isAir()) {
                    c.set(px, top - k, pz, v);
                }
            }
        }
    }

    private static void birch(Canvas c, Rand r, int x, int y, int z, double high) {
        limb(c, x + .5, y - 1, z + .5, x + .5, y + high, z + .5, 0, 0, Blocks.BIRCH_LOG);
        for (int i = 0; i < 4; i++) {
            double t = .45 + i * .18, a = r.in(0, 6.28), d = r.in(.3, 1.2);
            puff(c, x + .5 + Math.cos(a) * d, y + high * t, z + .5 + Math.sin(a) * d, (2.7 - i * .4) * r.in(.9, 1.1), 1.7, BIRCH, r.next());
        }
    }

    private static void willow(Canvas c, Rand r, int x, int y, int z, double high) {
        double lean = r.in(0, 6.28), tx = x + .5 + Math.cos(lean) * 1.6, tz = z + .5 + Math.sin(lean) * 1.6, ty = y + high;
        limb(c, x + .5, y - 1, z + .5, tx, ty, tz, .5, 0, Blocks.OAK_LOG);
        double rx = r.in(4, 5.2);
        for (int i = 0; i < 4; i++) {
            double a = lean + i * 1.57 + r.in(-.4, .4), d = rx * .55;
            limb(c, tx, ty - 1, tz, tx + Math.cos(a) * d, ty + .6, tz + Math.sin(a) * d, 0, 0, Blocks.OAK_LOG);
            puff(c, tx + Math.cos(a) * d, ty + .6, tz + Math.sin(a) * d, rx * .62, 1.9, OAK, r.next());
        }
        puff(c, tx, ty + 1, tz, rx * .75, 2.4, OAK, r.next());
        int strands = 26;
        for (int i = 0; i < strands; i++) {
            double a = i * 6.283 / strands + r.in(-.1, .1), d = rx * r.in(.86, 1.12);
            int px = f(tx + Math.cos(a) * d), pz = f(tz + Math.sin(a) * d), len = 3 + r.below((int) Math.max(2, high * .6));
            for (int k = 0; k < len; k++) {
                c.leaf(px, f(ty) + 1 - k, pz, OAK);
            }
        }
    }

    /** A crooked pine with flat green pads, the kind that holds on to rocks. */
    private static void pine(Canvas c, Rand r, int x, int y, int z, double high) {
        double px = x + .5, py = y - 1, pz = z + .5, a = r.in(0, 6.28);
        int joints = 4;
        for (int i = 0; i < joints; i++) {
            double step = high / joints, lean = r.in(.25, .75) * step;
            double nx = px + Math.cos(a) * lean, nz = pz + Math.sin(a) * lean, ny = py + step;
            limb(c, px, py, pz, nx, ny, nz, i < 2 && high > 11 ? .5 : 0, 0, Blocks.SPRUCE_LOG);
            if (i > 0) {
                double b = a + r.in(1.6, 4.6), len = r.in(2.6, 4.6) * (1.25 - i * .15);
                double ex = nx + Math.cos(b) * len, ez = nz + Math.sin(b) * len;
                limb(c, nx, ny - .5, nz, ex, ny + .4, ez, 0, 0, Blocks.SPRUCE_LOG);
                puff(c, ex, ny + .9, ez, r.in(2.4, 3.3), 1.05, SPRUCE, r.next());
            }
            px = nx;
            py = ny;
            pz = nz;
            a += r.in(1.8, 4.4);
        }
        puff(c, px, py + .8, pz, r.in(3, 3.9), 1.5, SPRUCE, r.next());
    }

    /** A straight cedar with a narrow crown, for misty slopes and shrine woods. */
    private static void cedar(Canvas c, Rand r, int x, int y, int z, double high) {
        limb(c, x + .5, y - 1, z + .5, x + .5, y + high, z + .5, 0, 0, Blocks.SPRUCE_LOG);
        for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
            limb(c, x + .5 + d[0], y - 1, z + .5 + d[1], x + .5 + d[0], y + r.below(3), z + .5 + d[1], 0, 0, Blocks.SPRUCE_LOG);
        }
        double from = r.in(.28, .45);
        for (double h = high * from; h < high; h += 2.3) {
            double t = (h / high - from) / (1 - from), a = r.in(0, 6.28);
            puff(c, x + .5 + Math.cos(a) * .7, y + h, z + .5 + Math.sin(a) * .7, 3.5 * (1 - t) + 1.1, 1.3, SPRUCE, r.next());
        }
        puff(c, x + .5, y + high, z + .5, 1.2, 2.4, SPRUCE, r.next());
    }

    private static void snowpine(Canvas c, Rand r, int x, int y, int z, double high, boolean snow) {
        limb(c, x + .5, y - 1, z + .5, x + .5, y + high - 1, z + .5, 0, 0, Blocks.SPRUCE_LOG);
        double wide = high * .27;
        int top = (int) high;
        for (int k = 2; k <= top + 1; k++) {
            double t = (k - 2) / (high - 1), skirt = (k % 3 == 0 ? 1.15 : k % 3 == 1 ? .82 : .5), rr = Math.max(k >= top ? .4 : .9, wide * (1 - t) * skirt + .35);
            int m = (int) Math.ceil(rr);
            for (int j = -m; j <= m; j++) {
                for (int i = -m; i <= m; i++) {
                    if (i * i + j * j <= rr * rr + .3) {
                        c.leaf(x + i, y + k, z + j, SPRUCE);
                    }
                }
            }
        }
        if (snow) {
            int m = (int) Math.ceil(wide + 1);
            for (int j = -m; j <= m; j++) {
                for (int i = -m; i <= m; i++) {
                    if (!c.holds(x + i, y, z + j)) {
                        continue;
                    }
                    for (int k = top + 3; k > 1; k--) {
                        BlockState s = c.get(x + i, y + k, z + j);
                        if (!s.isAir()) {
                            if (s.getBlock() instanceof LeavesBlock) {
                                c.set(x + i, y + k + 1, z + j, SNOW);
                            }
                            break;
                        }
                    }
                }
            }
        }
    }

    private static void bare(Canvas c, Rand r, int x, int y, int z, double high, Block log) {
        double a = r.in(0, 6.28), px = x + .5, py = y - 1, pz = z + .5;
        for (int i = 0; i < 3; i++) {
            double step = high / 3, nx = px + Math.cos(a) * step * .4, nz = pz + Math.sin(a) * step * .4, ny = py + step;
            limb(c, px, py, pz, nx, ny, nz, 0, 0, log);
            for (int k = 0; k < 1 + i; k++) {
                double b = r.in(0, 6.28), len = r.in(1.5, 3.6);
                double ex = nx + Math.cos(b) * len, ez = nz + Math.sin(b) * len, ey = ny + len * r.in(.2, .8);
                limb(c, nx, ny - .5, nz, ex, ey, ez, 0, 0, log);
                if (r.chance(.4)) {
                    limb(c, ex, ey, ez, ex + r.in(-1, 1), ey + r.in(1, 2), ez + r.in(-1, 1), 0, 0, log);
                }
            }
            px = nx;
            py = ny;
            pz = nz;
            a += r.in(1.5, 4.7);
        }
    }

    private static void acacia(Canvas c, Rand r, int x, int y, int z, double high) {
        double a = r.in(0, 6.28), k = y + high * .45, mx = x + .5 + Math.cos(a) * .6, mz = z + .5 + Math.sin(a) * .6;
        limb(c, x + .5, y - 1, z + .5, mx, k, mz, 0, 0, Blocks.ACACIA_LOG);
        for (int i = 0; i < 2 + r.below(2); i++) {
            double b = a + i * 2.3 + r.in(-.4, .4), len = r.in(2.4, 4.4), ex = mx + Math.cos(b) * len, ez = mz + Math.sin(b) * len, ey = y + high * r.in(.85, 1.1);
            limb(c, mx, k, mz, ex, ey, ez, 0, 0, Blocks.ACACIA_LOG);
            puff(c, ex, ey + .8, ez, r.in(3.1, 4.3), 1.05, ACACIA, r.next());
        }
    }

    private static void palm(Canvas c, Rand r, int x, int y, int z, double high) {
        double a = r.in(0, 6.28), px = x + .5, py = y - 1, pz = z + .5;
        for (int i = 0; i < 4; i++) {
            double step = high / 4, nx = px + Math.cos(a) * i * .45, nz = pz + Math.sin(a) * i * .45, ny = py + step;
            limb(c, px, py, pz, nx, ny, nz, 0, 0, Blocks.JUNGLE_LOG);
            px = nx;
            py = ny;
            pz = nz;
        }
        int tx = f(px), ty = f(py) + 1, tz = f(pz);
        c.leaf(tx, ty, tz, JUNGLE);
        for (int i = 0; i < 8; i++) {
            double b = i * .785 + .2, len = i % 2 == 0 ? 5 : 4;
            for (int k = 1; k <= len; k++) {
                double drop = k * k * .11 - .35 * k * .3;
                c.leaf(f(px + Math.cos(b) * k), ty - f(drop), f(pz + Math.sin(b) * k), JUNGLE);
            }
        }
    }

    private static void mangrove(Canvas c, Rand r, int x, int y, int z, double high) {
        int foot = y + 4;
        double turn = r.in(0, 6.28);
        for (int i = 0; i < 6; i++) {
            double a = turn + i * 1.05, len = r.in(2, 3.6);
            limb(c, x + .5, foot, z + .5, x + .5 + Math.cos(a) * len, foot - 2, z + .5 + Math.sin(a) * len, 0, 0, Blocks.MANGROVE_ROOTS);
            root(c, f(x + .5 + Math.cos(a) * len), foot - 2, f(z + .5 + Math.sin(a) * len));
        }
        cloud(c, r, x, foot, z, high * .8, 4, 3, 1.9, Blocks.MANGROVE_LOG, MANGROVE);
    }

    private static void root(Canvas c, int x, int y, int z) {
        for (int k = 0; k < 8 && c.holds(x, y - k, z); k++) {
            BlockState s = c.get(x, y - k, z);
            if (s.isAir() || s.canBeReplaced()) {
                BlockState root = Blocks.MANGROVE_ROOTS.defaultBlockState();
                c.set(x, y - k, z, s.getFluidState().isSource() ? root.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, true) : root);
            } else if (!s.is(Blocks.MANGROVE_ROOTS)) {
                return;
            }
        }
    }

    private static void bamboo(Canvas c, Rand r, int x, int y, int z, double high) {
        BlockState thick = Blocks.BAMBOO.defaultBlockState().setValue(BambooStalkBlock.AGE, 1).setValue(BambooStalkBlock.STAGE, 1);
        for (int i = 0; i < 7; i++) {
            int px = x + r.below(6) - 3, pz = z + r.below(6) - 3, n = (int) (high * r.in(.75, 1.15));
            if (!c.holds(px, y, pz)) {
                continue;
            }
            Spot s = c.spot(px, pz);
            int foot = s.top() + 1;
            if (s.wet() || s.on(Spot.ROAD) || !Canvas.soil(c.get(px, foot - 1, pz)) || c.get(px, foot, pz).is(Blocks.BAMBOO)) {
                continue;
            }
            for (int k = 0; k < n; k++) {
                BambooLeaves l = k >= n - 3 ? BambooLeaves.LARGE : k == n - 4 ? BambooLeaves.SMALL : BambooLeaves.NONE;
                c.grow(px, foot + k, pz, thick.setValue(BambooStalkBlock.LEAVES, l));
            }
        }
    }

    private static void cherry(Canvas c, Rand r, int x, int y, int z, double high) {
        double a = r.in(0, 6.28), k = y + high * .4;
        limb(c, x + .5, y - 1, z + .5, x + .5, k, z + .5, .5, .5, Blocks.CHERRY_LOG);
        for (int i = 0; i < 4; i++) {
            double b = a + i * 1.57 + r.in(-.35, .35), len = r.in(3, 4.6), ex = x + .5 + Math.cos(b) * len, ez = z + .5 + Math.sin(b) * len, ey = y + high * r.in(.85, 1.1);
            limb(c, x + .5, k, z + .5, ex, ey, ez, 0, 0, Blocks.CHERRY_LOG);
            puff(c, ex, ey + .5, ez, r.in(3.2, 4.2), 2.1, CHERRY, r.next());
        }
        puff(c, x + .5, y + high + 1, z + .5, 3.6, 2.2, CHERRY, r.next());
        for (int i = 0; i < 40; i++) {
            double b = r.in(0, 6.28), d = 7 * Math.sqrt(r.unit());
            int px = f(x + Math.cos(b) * d), pz = f(z + Math.sin(b) * d), n = 1 + r.below(4);
            if (c.holds(px, y, pz)) {
                int py = c.spot(px, pz).top() + 1;
                if (Canvas.soil(c.get(px, py - 1, pz)) && c.get(px, py, pz).canBeReplaced() && c.get(px, py, pz).getFluidState().isEmpty()) {
                    c.set(px, py, pz, Blocks.PINK_PETALS.defaultBlockState().setValue(net.minecraft.world.level.block.PinkPetalsBlock.AMOUNT, n));
                }
            }
        }
    }

    private static void bush(Canvas c, Rand r, int x, int y, int z, double s, Terrain t) {
        BlockState leaf = switch (t) {
            case THORN_STEPPE, FAR_SAVANNA, ROCK_WASTES, MESAS -> ACACIA;
            case PINE_STACKS, FROST_PINES, STORM_PEAKS -> SPRUCE;
            case FAR_JUNGLE, WAVE_ISLES -> JUNGLE;
            case ELDER_FOREST -> r.chance(.5) ? AZALEA : OAK;
            default -> OAK;
        };
        c.grow(x, y, z, Blocks.OAK_LOG.defaultBlockState());
        puff(c, x + .5, y + .5, z + .5, 1.7 * s, 1.5 * s, leaf, r.next());
        if (r.chance(.5)) {
            puff(c, x + .5 + r.in(-1.5, 1.5), y + .2, z + .5 + r.in(-1.5, 1.5), 1.3 * s, 1, leaf, r.next());
        }
    }

    private static final Block[] GREY = {Blocks.STONE, Blocks.ANDESITE, Blocks.COBBLESTONE, Blocks.STONE}, GREEN = {Blocks.STONE, Blocks.MOSSY_COBBLESTONE, Blocks.ANDESITE, Blocks.MOSSY_COBBLESTONE},
            SANDY = {Blocks.SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.SANDSTONE, Blocks.TERRACOTTA}, DARKS = {Blocks.TUFF, Blocks.DEEPSLATE, Blocks.COBBLED_DEEPSLATE, Blocks.STONE},
            EARTH = {Blocks.STONE, Blocks.DRIPSTONE_BLOCK, Blocks.GRANITE, Blocks.ANDESITE};

    private static Block[] stone(Terrain t) {
        return switch (t) {
            case WIND_ROCKS, MESAS, RED_BADLANDS -> SANDY;
            case STORM_PEAKS, GREY_STEPPE, FAR_ASH, IRON_SNOW -> DARKS;
            case ROCK_WASTES, HIGH_GRASS, THORN_STEPPE, FAR_SAVANNA -> EARTH;
            default -> t.wet >= .8 ? GREEN : GREY;
        };
    }

    private static void boulder(Canvas c, Rand r, int x, int y, int z, double s, Terrain t) {
        Block[] of = stone(t);
        int n = 1 + r.below(3);
        for (int i = 0; i < n; i++) {
            double rr = r.in(1.2, 3.4) * s * (i == 0 ? 1.1 : .6), px = x + (i == 0 ? 0 : r.in(-3, 3)), pz = z + (i == 0 ? 0 : r.in(-3, 3)), py = y + rr * .2, sx = r.in(.8, 1.3), sy = r.in(.7, 1.15);
            int m = (int) Math.ceil(rr * 1.4);
            if (!c.touches(px - m, pz - m, px + m, pz + m)) {
                continue;
            }
            long k = r.next();
            for (int j = -m; j <= m; j++) {
                for (int h = -m; h <= m; h++) {
                    for (int g = -m; g <= m; g++) {
                        double dx = g / sx, dy = h / sy, d = Math.sqrt(dx * dx + dy * dy + j * j);
                        int bx = f(px) + g, by = f(py) + h, bz = f(pz) + j;
                        long q = Rand.hash(k, bx * 31L + by, bz, 2);
                        if (d < rr - .35 + .7 * Rand.unit(q)) {
                            c.grow(bx, by, bz, of[(int) (q >>> 40 & 3)].defaultBlockState());
                        }
                    }
                }
            }
        }
    }

    private static void fallen(Canvas c, Rand r, int x, int y, int z, Terrain t) {
        boolean ew = r.chance(.5);
        int n = 5 + r.below(4);
        Block log = t == Terrain.FROST_PINES || t == Terrain.FAR_TAIGA ? Blocks.SPRUCE_LOG : Blocks.OAK_LOG;
        BlockState s = log.defaultBlockState().setValue(RotatedPillarBlock.AXIS, ew ? Direction.Axis.X : Direction.Axis.Z);
        for (int i = 0; i < n; i++) {
            int px = x + (ew ? i : 0), pz = z + (ew ? 0 : i);
            c.grow(px, y, pz, s);
            double u = r.unit();
            if (u < .7) {
                c.leaf(px, y + 1, pz, u < .5 ? MOSS : Blocks.BROWN_MUSHROOM.defaultBlockState());
            }
        }
    }

    /**
     * A giant of the elder forest: sixty to eighty blocks tall, five to nine thick, standing on roots like walls, with level
     * limbs three blocks wide to run along and room under its lowest ones for a house.
     */
    private static void elder(Canvas c, Rand r, int x, int y, int z, double s) {
        double high = 72 * s, foot = 1.8 + 2.6 * s, cx = x + .5, cz = z + .5;
        if (!c.touches(cx - 38, cz - 38, cx + 38, cz + 38)) {
            return;
        }
        Block log = switch (r.below(3)) {
            case 0 -> Blocks.DARK_OAK_WOOD;
            case 1 -> Blocks.SPRUCE_WOOD;
            default -> Blocks.OAK_WOOD;
        };
        BlockState leaf = leaves(r.chance(.3) ? Blocks.DARK_OAK_LEAVES : Blocks.OAK_LEAVES, true);
        double a = r.in(0, 6.28), bend = high * r.in(.03, .08), mx = cx + Math.cos(a) * bend, mz = cz + Math.sin(a) * bend;
        double tx = mx + Math.cos(a + 2.2) * bend, tz = mz + Math.sin(a + 2.2) * bend;
        trunk(c, cx, y - 5, cz, cx, y + 5, cz, foot * 1.3, foot, log);
        trunk(c, cx, y + 5, cz, mx, y + high * .5, mz, foot, foot * .82, log);
        trunk(c, mx, y + high * .5, mz, tx, y + high * .95, tz, foot * .82, foot * .38, log);
        int roots = 6 + r.below(3);
        for (int i = 0; i < roots; i++) {
            double b = a + i * 6.283 / roots + r.in(-.25, .25), len = foot * r.in(1.9, 3), h = foot * r.in(1, 2);
            double px = cx + Math.cos(b) * foot * .8, pz = cz + Math.sin(b) * foot * .8, bx = cx + Math.cos(b + .15) * len, bz = cz + Math.sin(b + .15) * len;
            double ex = cx + Math.cos(b + .35) * len * 1.55, ez = cz + Math.sin(b + .35) * len * 1.55;
            limb(c, px, y + h, pz, bx, y + h * .22, bz, 1.3, 1, log);
            limb(c, px, y + h * .4, pz, bx, y - 1, bz, 1.2, 1, log);
            limb(c, bx, y + h * .22, bz, ex, y - 3, ez, 1, .5, log);
        }
        int limbs = 8 + r.below(4);
        for (int i = 0; i < limbs; i++) {
            double t = .34 + .56 * i / limbs, b = a + i * 2.4 + r.in(-.3, .3), len = (1.25 - t * .7) * r.in(20, 27) * Math.sqrt(s), h = y + high * t;
            double sx = t < .5 ? cx + (mx - cx) * t * 2 : mx + (tx - mx) * (t - .5) * 2.2, sz = t < .5 ? cz + (mz - cz) * t * 2 : mz + (tz - mz) * (t - .5) * 2.2;
            double kx = sx + Math.cos(b) * len * .6, kz = sz + Math.sin(b) * len * .6, ky = h + len * r.in(.03, .12);
            double b2 = b + r.in(-.5, .5), ex = kx + Math.cos(b2) * len * .4, ez = kz + Math.sin(b2) * len * .4, ey = ky + len * r.in(.05, .2);
            level(c, sx, h, sz, kx, ky, kz, 1.5, 1.2, log);
            level(c, kx, ky, kz, ex, ey, ez, 1.1, .5, log);
            puff(c, ex, ey + 1.5, ez, r.in(6.5, 8.5), r.in(2.6, 3.6), leaf, r.next());
            hang(c, r, ex, ey, ez, 7, 4);
            double b3 = b + (r.chance(.5) ? .9 : -.9), l3 = len * .38, gx = kx + Math.cos(b3) * l3, gz = kz + Math.sin(b3) * l3;
            limb(c, kx, ky, kz, gx, ky + 2.5, gz, .5, 0, log);
            puff(c, gx, ky + 3.6, gz, r.in(4.5, 6.5), r.in(2, 3), leaf, r.next());
            if (r.chance(.6)) {
                puff(c, kx, ky + r.in(4, 6), kz, r.in(3.6, 5), 2.2, leaf, r.next());
            }
        }
        for (int i = 0; i < 4; i++) {
            double b = a + 1 + i * 1.57, d = r.in(4, 7);
            limb(c, tx, y + high * .9, tz, tx + Math.cos(b) * d, y + high + r.in(-2, 2), tz + Math.sin(b) * d, .5, 0, log);
            puff(c, tx + Math.cos(b) * d, y + high + r.in(-1, 2), tz + Math.sin(b) * d, r.in(6, 8), 3.4, leaf, r.next());
        }
        puff(c, tx, y + high + 3, tz, 7.5, 4, leaf, r.next());
    }

    /** A limb with a flat top wide enough to run along. */
    private static void level(Canvas c, double ax, double ay, double az, double bx, double by, double bz, double r0, double r1, Block log) {
        double most = Math.max(r0, r1) + 1;
        if (!c.touches(Math.min(ax, bx) - most, Math.min(az, bz) - most, Math.max(ax, bx) + most, Math.max(az, bz) + most)) {
            return;
        }
        double dx = bx - ax, dy = by - ay, dz = bz - az, len = Math.sqrt(dx * dx + dy * dy + dz * dz);
        BlockState s = log.defaultBlockState();
        int n = (int) Math.ceil(len * 1.5) + 1;
        for (int i = 0; i <= n; i++) {
            double t = i / (double) n, r = r0 + (r1 - r0) * t, x = ax + dx * t, y = ay + dy * t, z = az + dz * t;
            int m = (int) Math.ceil(r);
            for (int k = -m; k <= m; k++) {
                for (int j = -m; j <= m; j++) {
                    double d = j * j + k * k;
                    if (d <= r * r + .3) {
                        c.grow(f(x + j), f(y), f(z + k), s);
                        if (d <= (r - .6) * (r - .6)) {
                            c.grow(f(x + j), f(y) - 1, f(z + k), s);
                        }
                    }
                }
            }
        }
    }
}
