package com.senrigan.world;

import com.senrigan.atlas.Atlas;
import com.senrigan.atlas.Ground;
import com.senrigan.atlas.Rand;
import com.senrigan.atlas.Terrain;
import com.senrigan.atlas.Wonder;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.DoubleTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LightningRodBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.List;

import static com.senrigan.world.Kit.b;
import static com.senrigan.world.Kit.f;

/** What stands on the one-time places: the stump, the drowned city, the two giants, the frozen armies, and what wars left behind. */
final class Relics {
    static final String LOOT = "senrigan:chests/relic", POOR = "senrigan:chests/ruin";

    private final AtlasMap map;

    Relics(AtlasMap map) {
        this.map = map;
    }

    /** The wonders that reach into a chunk. */
    List<Wonder> near(Canvas c) {
        Tile t = map.tileAt(c.x0, c.z0);
        for (Wonder w : t.plan.wonders) {
            if (c.touches(w.x + t.ox - w.radius, w.z + t.oz - w.radius, w.x + t.ox + w.radius, w.z + t.oz + w.radius)) {
                return t.plan.wonders.stream().filter(q -> c.touches(q.x + t.ox - q.radius, q.z + t.oz - q.radius, q.x + t.ox + q.radius, q.z + t.oz + q.radius)).toList();
            }
        }
        return List.of();
    }

    private int top(double x, double z) {
        return map.column(f(x), f(z)).top();
    }

    private static final BlockState SAND = b(Blocks.SAND), BASALT = b(Blocks.SMOOTH_BASALT), MAGMA = b(Blocks.MAGMA_BLOCK), SOOT = b(Blocks.GRAY_CONCRETE_POWDER), PITCH = b(Blocks.BLACK_CONCRETE_POWDER),
            SLATE = b(Blocks.COBBLED_DEEPSLATE), PODZOL = b(Blocks.PODZOL), GRASS = b(Blocks.GRASS_BLOCK), ROOTED = b(Blocks.ROOTED_DIRT), SNOW = b(Blocks.SNOW_BLOCK), ICE = b(Blocks.PACKED_ICE),
            BLUE = b(Blocks.BLUE_ICE), CLEAR = b(Blocks.ICE), WATER = b(Blocks.WATER);

    // ================================================================ the skin of the ground

    /** Repaints the ground of a wonder, before anything grows on it. */
    void ground(Canvas c, Wonder w) {
        Tile t = map.tileAt(c.x0, c.z0);
        for (int z = c.z0; z <= c.z1; z++) {
            for (int x = c.x0; x <= c.x1; x++) {
                double dx = x - t.ox + .5 - w.x, dz = z - t.oz + .5 - w.z, d = Math.hypot(dx, dz);
                if (d >= w.radius) {
                    continue;
                }
                Spot s = c.spot(x, z);
                int y = s.top();
                double u = Kit.unit(w.seed, x, 0, z), n = Shapes.grain(x, z, w.kind == Wonder.Kind.CRATER ? 41 : 23) + .3 * (u - .5);
                switch (w.kind) {
                    case STUMP -> {
                        if (d < 112 + 20 * n && !s.wet()) {
                            skin(c, x, y, z, n > .28 ? Kit.MOSS : n > -.05 ? PODZOL : n < -.4 ? ROOTED : GRASS, ROOTED, 3);
                        }
                    }
                    case CRATER -> {
                        double edge = d / Shapes.PIT;
                        if (edge < 1.12 + .1 * n) {
                            boolean wet = s.wet();
                            BlockState a = wet ? n > 0 ? Kit.GRAVEL : b(Blocks.CLAY) : n > .42 ? Kit.COBBLE : n > .15 ? Kit.GRAVEL : n > -.12 ? Kit.COARSE : n > -.4 ? green(s) : Kit.TUFF;
                            skin(c, x, y, z, a, u < .5 ? Kit.STONE : Kit.TUFF, 5);
                        }
                    }
                    case SPIRAL -> {
                        if (d < Shapes.HOLE + 1) {
                            double turn = Math.sin(2 * Math.atan2(dz, dx) + 5.2 * Math.log(d + 2));
                            boolean gone = n > .34;
                            skin(c, x, y, z, gone ? u < .5 ? SAND : Kit.GRAVEL : d < 5 ? b(Blocks.CHISELED_QUARTZ_BLOCK) : turn > 0 ? b(u < .8 ? Blocks.DARK_PRISMARINE : Blocks.PRISMARINE) : b(u < .85 ? Blocks.QUARTZ_BRICKS : Blocks.CALCITE),
                                    b(Blocks.PRISMARINE_BRICKS), 4);
                        } else if (d < 190) {
                            skin(c, x, y, z, n > .3 ? b(Blocks.PRISMARINE) : n < -.3 ? Kit.GRAVEL : SAND, SAND, 3);
                        }
                    }
                    case FROZEN -> {
                        if (d < 215 + 20 * n) {
                            skin(c, x, y, z, n > .5 ? CLEAR : n < -.62 ? ICE : SNOW, SNOW, 3);
                        }
                    }
                    case SKYFALL -> {
                        if (s.wet()) {
                            skin(c, x, y, z, n > 0 ? Kit.STONE : Kit.MOSSY, Kit.STONE, 3);
                        } else if (y < Shapes.summit(w) - 10 && y > w.y + 12 && u < .05 + .12 * Math.max(0, n)) {
                            c.set(x, y, z, Kit.MOSS);
                        }
                    }
                    case MYOBOKU -> {
                        if (s.on(Shapes.MYOBOKU) && !s.wet() && y > w.y + 16) {
                            skin(c, x, y, z, n > .1 ? Kit.MOSS : Kit.MOSSY, Kit.STONE, 2);
                        }
                    }
                    case SCAR -> scarred(c, w, x, y, z, dx, dz, d, n, u, s);
                    default -> {
                    }
                }
            }
        }
    }

    private static BlockState green(Spot s) {
        return s.terrain.wet > .5 ? GRASS : Kit.COARSE;
    }

    private static void skin(Canvas c, int x, int y, int z, BlockState top, BlockState below, int deep) {
        for (int i = 0; i < deep; i++) {
            BlockState was = c.get(x, y - i, z);
            if (!was.isAir() && was.getFluidState().isEmpty()) {
                c.set(x, y - i, z, i == 0 ? top : below);
            }
        }
    }

    private void scarred(Canvas c, Wonder w, int x, int y, int z, double dx, double dz, double d, double n, double u, Spot s) {
        double far = d / w.radius;
        switch (Shapes.scarOf(w)) {
            case 0 -> {
                if (y < natural(w, s) - 2) {
                    skin(c, x, y, z, u < .5 ? SLATE : Kit.TUFF, Kit.DEEP, 6);
                }
            }
            case 1 -> {
                double t = 9;
                for (int i = 0; i < 15; i++) {
                    double[] o = Shapes.hole(w, i);
                    t = Math.min(t, Math.hypot(dx - o[0], dz - o[1]) / o[2]);
                }
                if (t < 1.35 + .3 * n) {
                    skin(c, x, y, z, t < .3 ? u < .12 ? MAGMA : u < .6 ? BASALT : Kit.BLACK : t < .85 ? n > .1 ? Kit.TUFF : Kit.GRAVEL : n > .2 ? Kit.COBBLE : Kit.COARSE, Kit.STONE, 4);
                }
            }
            case 2 -> {
                if (far < .7 + .2 * n && n > .05) {
                    skin(c, x, y, z, n > .35 ? Kit.COBBLE : Kit.COARSE, Kit.STONE, 3);
                }
            }
            case 3 -> {
                if (far < .82 + .25 * n) {
                    double vein = Math.abs(Shapes.grain(x + 900, z, 17));
                    BlockState a = vein < .035 && far < .55 ? MAGMA : n > .3 ? PITCH : n > 0 ? SOOT : n < -.42 ? b(Blocks.GRAY_STAINED_GLASS) : n < -.25 ? BASALT : Kit.COARSE;
                    if (a.getBlock() == Blocks.GRAY_STAINED_GLASS && s.terrain.land != com.noirm.world.lands.LandKind.WIND) {
                        a = Kit.TUFF; // only sand melts to glass
                    }
                    skin(c, x, y, z, a, far < .5 ? BASALT : Kit.COARSE, 3);
                }
            }
            case 4 -> {
                double t = d / (w.radius * .52);
                if (t < 1.05) {
                    double turn = Math.sin(3 * Math.atan2(dz, dx) + 7 * Math.log(d + 4));
                    skin(c, x, y, z, turn > .55 ? b(Blocks.CALCITE) : turn > -.2 ? Kit.STONE : turn > -.7 ? Kit.TUFF : Kit.DEEP, Kit.STONE, 6);
                }
            }
            default -> {
                if (y < natural(w, s) - 3) {
                    skin(c, x, y, z, n > .2 ? b(Blocks.PACKED_MUD) : n < -.3 ? Kit.MOSS : Kit.COARSE, Kit.COARSE, 4);
                }
            }
        }
    }

    /** Where the ground of a scar would be without it, near enough. */
    private double natural(Wonder w, Spot s) {
        Tile t = map.tileAt(s.x, s.z);
        return t.atlas.height(s.x - t.ox, s.z - t.oz);
    }

    // ================================================================ what stands there

    void build(Canvas c, Wonder w) {
        Tile t = map.tileAt(c.x0, c.z0);
        double x = w.x + t.ox, z = w.z + t.oz;
        switch (w.kind) {
            case STUMP -> stump(c, w, x, z);
            case CRATER -> city(c, w, x, z);
            case STATUES -> giants(c, w, x, z);
            case SPIRAL -> drowned(c, w, x, z);
            case SKYFALL -> behindTheFall(c, w, x, z);
            case FROZEN -> armies(c, w, x, z);
            case MYOBOKU -> toads(c, w, x, z);
            case SCAR -> leftovers(c, w, x, z);
        }
    }

    // ---------------------------------------------------------------- the stump of the tree that held up the sky

    private static final double TRUNK = 57;
    private static final BlockState[] BARK = {b(Blocks.DARK_OAK_WOOD), b(Blocks.DARK_OAK_WOOD), b(Blocks.SPRUCE_WOOD), b(Blocks.STRIPPED_DARK_OAK_WOOD)},
            RINGS = {b(Blocks.STRIPPED_SPRUCE_WOOD), b(Blocks.STRIPPED_SPRUCE_WOOD), b(Blocks.STRIPPED_DARK_OAK_WOOD), b(Blocks.STRIPPED_SPRUCE_WOOD), b(Blocks.STRIPPED_OAK_WOOD)};

    private void stump(Canvas c, Wonder w, double cx, double cz) {
        int base = w.y + 8, floor = base + 21;
        Rand r = new Rand(w.seed);
        double p1 = r.in(0, 6), p2 = r.in(0, 6), gate = w.turn;
        for (int z = c.z0; z <= c.z1; z++) {
            for (int x = c.x0; x <= c.x1; x++) {
                double dx = x + .5 - cx, dz = z + .5 - cz, d = Math.hypot(dx, dz);
                if (d > 86) {
                    continue;
                }
                double a = Math.atan2(dz, dx), fold = 4 * Math.sin(5 * a + p1) + 2.4 * Math.sin(11 * a + p2) + 1.1 * Math.sin(29 * a), off = Math.atan2(Math.sin(a - gate), Math.cos(a - gate));
                double jag = Shapes.grain(Math.cos(a) * 60 + 500, Math.sin(a) * 60, 13), rim = 40 + 13 * Math.sin(a + p1) + 9 * Math.sin(2 * a + p2) + 26 * Math.max(0, jag) + 34 * Math.exp(-Kit.sq((Math.atan2(Math.sin(a - gate - 2.6), Math.cos(a - gate - 2.6))) / .42));
                double in = 41 + 2.5 * Math.sin(6 * a + p2);
                boolean pool = d < 17 && d > 7.5;
                for (int y = base - 12; y < base + 110; y++) {
                    double h = y - base, out = TRUNK + fold * .55 + 17 * Math.exp(-Math.max(0, h) / 8.5) + 2 * fold * Math.exp(-Math.max(0, h) / 12);
                    if (d > out) {
                        break;
                    }
                    double taper = (d - in) / Math.max(1, out - in), wall = rim * (1 - .5 * Math.abs(taper - .55)) + 5 * Kit.unit(w.seed, x, 3, z);
                    boolean solid = d < in + .8 * Math.sin(y * .5) ? y < floor + Kit.sq(d / 41) * 3 : h < wall;
                    if (d > in - 3 && Math.abs(off) * d < 5.5 - Math.max(0, h - 34) * .4 && y >= floor && y < floor + 20) {
                        solid = false; // the crack one walks in by
                    }
                    if (!solid) {
                        if (d >= in) {
                            c.set(x, y, z, Canvas.AIR);
                        }
                        continue;
                    }
                    double u = Kit.unit(w.seed, x, y, z);
                    boolean skin = d > out - 1.8;
                    if (skin) {
                        double groove = Math.sin(a * 46 + 1.6 * Math.sin(y * .11));
                        c.set(x, y, z, u < .05 + .1 * Math.max(0, 1 - h / 26) ? Kit.MOSS : BARK[groove > .55 ? 3 : groove < -.4 ? 2 : (int) (u * 2)]);
                    } else {
                        c.set(x, y, z, RINGS[Math.floorMod((int) (d / 1.7 + 1.4 * Math.sin(3 * a) + u * .5), RINGS.length)]);
                    }
                }
                if (d < in) {
                    int y = (int) Math.ceil(floor + Kit.sq(d / 41) * 3);
                    double u = Kit.unit(w.seed, x, 5, z), n = Shapes.grain(x, z, 9);
                    if (pool) {
                        c.set(x, y - 1, z, WATER);
                        c.set(x, y - 2, z, WATER);
                        c.set(x, y - 3, z, u < .12 ? b(Blocks.SEA_LANTERN) : Kit.MOSS);
                        c.set(x, y, z, u > .93 ? b(Blocks.LILY_PAD) : Canvas.AIR);
                    } else if (d > 7.5 ? n > -.15 : true) {
                        c.set(x, y - 1, z, Kit.MOSS);
                        if (u < .1) {
                            c.set(x, y, z, u < .02 ? b(Blocks.FLOWERING_AZALEA) : u < .06 ? b(Blocks.PINK_PETALS) : b(Blocks.FERN));
                        } else if (u < .3) {
                            c.set(x, y, z, Kit.CARPET);
                        }
                    }
                }
            }
        }
        // roots like hills; the one before the crack is a way up
        for (int i = 0; i < 9; i++) {
            double a = gate + i * 6.2832 / 9 + (i == 0 ? 0 : r.in(-.18, .18)), len = r.in(66, 86), bend = r.in(-.35, .35), r0 = i == 0 ? 7 : r.in(6, 9), hump = r.in(3, 9);
            double px = cx + Math.cos(a) * 52, pz = cz + Math.sin(a) * 52, py = i == 0 ? floor - 7.6 : base + r.in(10, 17);
            for (int k = 1; k <= 14; k++) {
                double t = k / 14.0, b2 = a + bend * t * t, q = 52 + len * t, x = cx + Math.cos(b2) * q, z = cz + Math.sin(b2) * q;
                double thick = r0 * (1 - .82 * t), under = Shapes.lerp(i == 0 ? floor - 7.6 : base + 12, w.y - 1 - 3 * t, Math.pow(t, i == 0 ? .8 : .55)) + (i == 0 ? 0 : hump * Math.sin(t * 9) * (1 - t));
                root(c, px, py, pz, x, under, z, Math.max(1.2, thick + r0 * .06), thick, w.seed + i);
                px = x;
                py = under;
                pz = z;
            }
        }
        // a young tree where the heart was
        int hx = f(cx), hz = f(cz), hy = floor;
        if (c.touches(cx - 12, cz - 12, cx + 12, cz + 12)) {
            BlockState leaf = b(Blocks.CHERRY_LEAVES).setValue(LeavesBlock.PERSISTENT, true);
            Trees.trunk(c, cx, hy - 2, cz, cx + 1.5, hy + 11, cz, 1.6, .9, Blocks.CHERRY_WOOD);
            for (int i = 0; i < 6; i++) {
                double a = i * 1.05 + .4, q = 5.5 + 1.5 * Math.sin(i * 3.0), y = hy + 9 + (i % 3) * 2;
                Trees.limb(c, cx + 1, y - 2, cz, cx + Math.cos(a) * q, y + 1, cz + Math.sin(a) * q, .4, 0, Blocks.CHERRY_WOOD);
                Trees.puff(c, cx + Math.cos(a) * q, y + 2, cz + Math.sin(a) * q, 4.4, 2.6, leaf, w.seed + i);
            }
            Trees.puff(c, cx + 1, hy + 16, cz, 5, 3.4, leaf, w.seed + 9);
            for (int i = 0; i < 4; i++) {
                c.set(hx + (i < 2 ? i * 2 - 1 : 0) * 5, hy + 7, hz + (i < 2 ? 0 : i * 2 - 5) * 5, Kit.HANGING);
            }
        }
        double gx = Math.cos(gate), gz = Math.sin(gate);
        Kit.torii(c, f(cx + gx * 30), floor + 1, f(cz + gz * 30), 4, 7, Math.abs(gx) > Math.abs(gz), false, Blocks.STRIPPED_MANGROVE_LOG, w.seed);
        for (int i = 0; i < 6; i++) {
            double a = gate + .5 + i * .88;
            Kit.light(c, f(cx + Math.cos(a) * 22), floor + 1, f(cz + Math.sin(a) * 22), true, i);
        }
        Kit.chest(c, f(cx - gx * 4), floor, f(cz - gz * 4), Direction.getNearest(gx, 0, gz), LOOT, w.seed);
    }

    private static void root(Canvas c, double ax, double ay, double az, double bx, double by, double bz, double r0, double r1, long seed) {
        double m = Math.max(r0, r1) + 1;
        if (!c.touches(Math.min(ax, bx) - m, Math.min(az, bz) - m, Math.max(ax, bx) + m, Math.max(az, bz) + m)) {
            return;
        }
        Kit.carve(c, Math.min(ax, bx) - m, f(Math.min(ay, by) - m), Math.min(az, bz) - m, Math.max(ax, bx) + m, f(Math.max(ay, by) + m), Math.max(az, bz) + m,
                (x, y, z) -> Kit.rod(x, y, z, ax, ay, az, bx, by, bz, r0, r1), (x, y, z, in) -> {
                    double u = Kit.unit(seed, x, y, z);
                    BlockState was = c.get(x, y, z);
                    if (was.getBlock() == Blocks.STRIPPED_SPRUCE_WOOD || was.getBlock() == Blocks.STRIPPED_DARK_OAK_WOOD) {
                        return null;
                    }
                    return y > (ay + by) / 2 + r1 * .55 && u < .34 ? Kit.MOSS : BARK[(int) (u * 4)];
                });
    }

    // ---------------------------------------------------------------- the city in the crater

    private void city(Canvas c, Wonder w, double cx, double cz) {
        int lake = Shapes.craterLake(w);
        for (int ring = 0; ring < 9; ring++) {
            double q = 82 + ring * 22;
            int n = (int) (q * 6.283 / 27);
            for (int i = 0; i < n; i++) {
                Rand r = new Rand(Rand.hash(w.seed, ring, i, 31));
                double a = (i + r.in(-.22, .22) + ring * .37) * 6.283 / n, d = q + r.in(-6, 6);
                if (Math.abs(Math.sin(a * 2.5 + 1)) < .09 || r.chance(.24)) {
                    continue; // streets run to the middle
                }
                int x = f(cx + Math.cos(a) * d), z = f(cz + Math.sin(a) * d);
                if (!c.touches(x - 12, z - 12, x + 12, z + 12)) {
                    continue;
                }
                int y = Math.min(Math.min(top(x - 4, z - 4), top(x + 4, z + 4)), Math.min(top(x + 4, z - 4), top(x - 4, z + 4))) + 1;
                Kit.Look k = r.chance(.45) ? Kit.RED_LOOK : r.chance(.5) ? Kit.CLAY : Kit.GREY;
                double whole = .12 + .5 * d / 270 + r.in(-.12, .2);
                if (r.chance(.13)) {
                    Kit.tower(c, x, y - 1, z, r.in(3.6, 5.4), (int) (30 * whole + r.in(4, 12)), k, r.next(), r.chance(.4) ? POOR : null);
                } else {
                    Kit.house(c, x, y - r.below(2), z, 3 + r.below(4), 3 + r.below(4), 4 + r.below(5), whole, k, r.next(), r.chance(.16) ? POOR : null);
                }
            }
        }
        // the great tower fell across the lake
        double a = w.turn, ux = Math.cos(a), uz = Math.sin(a);
        double ax = cx - ux * 150, az = cz - uz * 150, bx = cx + ux * 26, bz = cz + uz * 26;
        int ay = top(ax, az) + 6, by = lake + 2;
        if (c.touches(Math.min(ax, bx) - 16, Math.min(az, bz) - 16, Math.max(ax, bx) + 16, Math.max(az, bz) + 16)) {
            double len = Math.sqrt(Kit.sq(bx - ax) + Kit.sq(by - ay) + Kit.sq(bz - az));
            Kit.carve(c, Math.min(ax, bx) - 14, by - 14, Math.min(az, bz) - 14, Math.max(ax, bx) + 14, ay + 16, Math.max(az, bz) + 14, (x, y, z) -> {
                double o = Kit.rod(x, y, z, ax, ay, az, bx, by, bz, 11.5, 8.5), in = Kit.rod(x, y, z, ax, ay, az, bx, by, bz, 9.6, 6.8);
                double along = ((x - ax) * (bx - ax) + (y - ay) * (by - ay) + (z - az) * (bz - az)) / len;
                double broke = along > len * .55 && along < len * .55 + 8 + 5 * Shapes.grain(x * 3, z * 3 + y, 9) ? 1 : along < 0 || along > len ? 1 : -1;
                double hole = Shapes.grain(x + y * 1.3, z - y, 7) - .52;
                return Math.max(Math.max(o, -in), Math.max(broke, hole * 6));
            }, (x, y, z, in) -> {
                double along = ((x - ax) * (bx - ax) + (y - ay) * (by - ay) + (z - az) * (bz - az)) / len, u = Kit.unit(w.seed, x, y, z);
                int band = Math.floorMod((int) along, 12);
                return band == 0 ? b(Blocks.STRIPPED_MANGROVE_WOOD) : band == 6 && u < .7 ? Canvas.AIR : u < .1 ? Kit.MOSS_BRICK : u < .3 ? b(Blocks.CALCITE) : b(Blocks.WHITE_TERRACOTTA);
            });
        }
        // an island with what they were guarding
        int ix = f(cx), iz = f(cz);
        Kit.carve(c, cx - 13, lake - 14, cz - 13, cx + 13, lake + 2, cz + 13, (x, y, z) -> Kit.ball(x, y, z, cx, lake - 6, cz, 12, 8, 12), (x, y, z, in) -> Kit.worn(w.seed, x, y, z, in < 1.2 && y > lake - 2, .7));
        Kit.torii(c, ix, lake + 2, iz, 3, 6, (w.seed & 1) == 0, true, Blocks.STRIPPED_MANGROVE_LOG, w.seed);
        Kit.chest(c, ix, lake + 2, iz, Direction.NORTH, LOOT, w.seed);
    }

    // ---------------------------------------------------------------- the two giants

    private void giants(Canvas c, Wonder w, double cx, double cz) {
        double ux = Math.cos(w.turn), uz = Math.sin(w.turn);
        int floor = Shapes.pool(w) - 12;
        for (int side = -1; side <= 1; side += 2) {
            double off = side * (Shapes.GAP - 13), px = cx + ux * 46 - uz * off, pz = cz + uz * 46 + ux * off;
            if (!c.touches(px - 34, pz - 34, px + 34, pz + 34)) {
                continue;
            }
            // its front looks over the water at the other one
            double fx = uz * side, fz = -ux * side, rx = fz, rz = -fx;
            boolean spear = side < 0;
            Kit.Solid s = spear ? Relics::warden : Relics::pilgrim;
            Kit.carve(c, px - 32, floor, pz - 32, px + 32, floor + 104, pz + 32, (x, y, z) -> {
                double dx = x - px, dz = z - pz;
                return s.at(dx * rx + dz * rz, y - floor, dx * fx + dz * fz);
            }, (x, y, z, in) -> {
                double dx = x + .5 - px, dz = z + .5 - pz, ax = dx * rx + dz * rz, az = dx * fx + dz * fz;
                int h = y - floor;
                BlockState cut = marks(spear, ax, h, az);
                if (cut != null) {
                    return cut;
                }
                // cracks run through them
                double crack = Math.abs(Shapes.grain(x + y * .7 + (spear ? -300 : 300), z + y * .9, 26));
                if (crack < .018 && in < 2.5) {
                    return Canvas.AIR;
                }
                boolean top = in < 1.4 && s.at(ax, h + 1.6, az) > 0;
                double low = Math.max(0, 1 - (h - 12) / 34.0);
                double u = Kit.unit(w.seed, x, y, z), n = Shapes.grain(x + y * .5, z + y * .5, 24);
                if (top && u < .26 + .3 * low || in < 1.2 && u < .3 * low) {
                    return u < .1 ? Kit.MOSS : Kit.MOSSY;
                }
                return n > .28 ? Kit.ANDESITE : u < .03 ? Kit.COBBLE : Kit.STONE;
            });
        }
        // a hand of one of them lies in the pool
        double hx = cx + ux * 84 + uz * 9, hz = cz + uz * 84 - ux * 9;
        int hy = Shapes.pool(w) - 3;
        Kit.carve(c, hx - 22, hy - 8, hz - 22, hx + 22, hy + 16, hz + 22, (x, y, z) -> {
            double a = (x - hx) * ux + (z - hz) * uz, d = (z - hz) * ux - (x - hx) * uz, h = y - hy;
            double s = Kit.box(a, h, d, 0, 2, 0, 5, 3, 6) - 1;
            for (int i = 0; i < 4; i++) {
                double q = (i - 1.5) * 3.6;
                s = Math.min(s, Math.min(Kit.rod(a, h, d, 5, 3, q, 11, 7 - i % 2, q * 1.1, 1.7, 1.6), Kit.rod(a, h, d, 11, 7 - i % 2, q * 1.1, 14, 2.5, q * 1.15, 1.6, 1.3)));
            }
            return Math.min(s, Math.min(Kit.rod(a, h, d, 1, 3, 7, 6, 8, 10, 1.9, 1.5), Kit.rod(a, h, d, -5, 2, 0, -15, -2, -1, 4.4, 4)));
        }, (x, y, z, in) -> Kit.worn(w.seed, x, y, z, in < 1.2 && y > hy + 3, .7));
        // steps and lanterns along the shore
        for (int i = 0; i < 7; i++) {
            for (int side = -1; side <= 1; side += 2) {
                double q = 100 + i * 11, o = side * (Shapes.lerp(Shapes.GAP, 20, Shapes.smooth((q - 105) / 70)) + 1), x = cx + ux * q - uz * o, z = cz + uz * q + ux * o;
                if (c.holds(f(x), 0, f(z)) && !map.column(f(x), f(z)).wet()) {
                    Kit.light(c, f(x), top(x, z) + 1, f(z), i % 3 != 1, w.seed + i);
                }
            }
        }
        int k = f(cx + ux * 46 - uz * 24), q = f(cz + uz * 46 + ux * 24);
        if (c.touches(k - 8, q - 8, k + 8, q + 8)) { // a shrine on a rock at the first one's feet
            int sy = Shapes.pool(w);
            Kit.carve(c, k - 8, sy - 12, q - 8, k + 8, sy + 1, q + 8, (x, y, z) -> Kit.ball(x, y, z, k + .5, sy - 5, q + .5, 7, 6.6, 7), (x, y, z, in) -> Kit.worn(w.seed, x, y, z, in < 1.2 && y > sy - 1, .8));
            Kit.chest(c, k, sy + 2, q, Direction.NORTH, LOOT, w.seed);
            Kit.light(c, k + 2, sy + 2, q, true, 1);
            Kit.light(c, k - 2, sy + 2, q, true, 2);
        }
    }

    /** Darker blocks for eyes, mouths and the edges of cloth. */
    private static BlockState marks(boolean spear, double x, double y, double z) {
        double ax = Math.abs(x);
        if (z > 3 && y > 60 && y < 82) {
            if (spear) {
                if (Math.abs(y - 73.5 - .25 * (ax - 3)) < .8 && ax > 1.3 && ax < 4.6 || Math.abs(y - 68) < .5 && ax < 2.2) {
                    return Kit.DEEP;
                }
            } else if (Math.abs(y - 71.5) < .7 && ax > 1.3 && ax < 4.4) {
                return Kit.DEEP;
            }
        }
        if (Math.abs(y - (spear ? 43 : 41)) < 1.4 && z > -9) {
            return ax < 2.2 && z > 0 ? b(Blocks.CHISELED_STONE_BRICKS) : b(Blocks.POLISHED_ANDESITE);
        }
        return null;
    }

    private static double robe(double x, double y, double z, double folds) {
        double t = Shapes.smooth((y - 9) / 34), a = Math.atan2(z, x), fold = folds * Math.sin(9 * a + 1.2 * Math.sin(y * .09)) * (1 - .8 * t);
        double rx = Shapes.lerp(15.5, 9.4, t) + fold, rz = Shapes.lerp(12, 7, t) + fold * .8;
        double side = (Math.sqrt(x * x / (rx * rx) + z * z / (rz * rz)) - 1) * rz;
        return Math.max(side, Math.max(7 - y, y - 46));
    }

    /** The first: long hair, a cuirass, one hand held out against whatever comes, the other on a spear. Front is +z; 88 tall. */
    static double warden(double x, double y, double z) {
        double s = Math.max(Math.hypot(x, z * 1.1) - 20 + .5 * Math.sin(y * 2), Math.max(-y, y - 8)); // plinth
        s = Math.min(s, robe(x, y, z, 1.1));
        s = Kit.melt(s, Kit.ball(x, y, z, 0, 52, -.5, 12.5, 11.5, 8), 5);
        s = Kit.melt(s, Kit.rod(x, y, z, -12, 59, -.5, 12, 59, -.5, 5, 5), 3);
        for (int k = 0; k < 3; k++) { // plates on the shoulders
            s = Math.min(s, Kit.ball(x, y, z, 15.5 + k, 61 - k * 3.4, 0, 6.4 - k * .4, 2.6, 6.6));
            s = Math.min(s, Kit.ball(x, y, z, -15.5 - k, 61 - k * 3.4, 0, 6.4 - k * .4, 2.6, 6.6));
        }
        // the arm held out
        s = Math.min(s, Kit.rod(x, y, z, 15.5, 58, 1, 14, 55, 13, 4.4, 3.8));
        s = Math.min(s, Kit.rod(x, y, z, 14, 55, 13, 10, 58, 24, 3.8, 3));
        s = Math.min(s, Kit.box(x, y, z, 9.6, 62, 26, 3.4, 4, 1.1) - .6);
        for (int i = 0; i < 4; i++) {
            s = Math.min(s, Kit.rod(x, y, z, 6.8 + i * 1.9, 65, 26, 6.2 + i * 2.2, 71 - Math.abs(i - 1.4), 26.4, 1, .8));
        }
        s = Math.min(s, Kit.rod(x, y, z, 6.4, 60, 26, 3, 64, 26.4, 1.1, .8));
        // the arm on the spear, and the spear
        s = Math.min(s, Kit.rod(x, y, z, -15.5, 58, 0, -18.5, 46, 5, 4.4, 3.8));
        s = Math.min(s, Kit.rod(x, y, z, -18.5, 46, 5, -17, 45, 14, 3.8, 3));
        s = Math.min(s, Kit.ball(x, y, z, -17, 45.5, 16, 3.6, 3.8, 3.4));
        s = Math.min(s, Math.max(Math.hypot(x + 17, z - 16) - 1.55, y - 84));
        s = Math.min(s, Math.max(Math.abs(x + 17) * .9 + Math.abs(z - 16) * 1.9 - 4.4 * Math.max(0, Math.min(1, (103 - y) / 15)), Math.max(82 - y, y - 103)));
        // head and hair
        s = Kit.melt(s, Kit.rod(x, y, z, 0, 60, -.5, 0, 66, 0, 3.6, 3.4), 2);
        double head = Kit.ball(x, y, z, 0, 72, 0, 6.3, 8, 6.6);
        head = Kit.melt(head, Kit.ball(x, y, z, 0, 66.5, 1.8, 3.6, 3, 3.8), 2.5);
        head = Math.max(head, -Kit.ball(x, y, z, 3, 73, 6.6, 1.9, .9, 1.6));
        head = Math.max(head, -Kit.ball(x, y, z, -3, 73, 6.6, 1.9, .9, 1.6));
        head = Math.min(head, Kit.rod(x, y, z, 0, 74, 6, 0, 70.2, 7.6, .7, 1.1));
        s = Math.min(s, head);
        double hair = Kit.ball(x, y, z, 0, 75, -2.4, 8.2, 8, 7.6);
        hair = Math.max(hair, z - 3.4 - .55 * Math.max(0, y - 76));
        double lock = Math.abs(Math.sin(x * 1.15)) * 1.3, wide = 8.8 + 2.4 * Shapes.smooth((74 - y) / 26);
        hair = Math.min(hair, Math.max(Math.max(Math.abs(x) - wide, Math.abs(z + 8.6) - 3 + lock * .6), Math.max(y - 78, 33 + lock * 3 + Math.abs(x) * .6 - y)));
        for (int i = -1; i <= 1; i += 2) { // two long locks before the shoulders
            hair = Math.min(hair, Kit.rod(x, y, z, i * 6.4, 75, 2.4, i * 8.2, 54, 7.4, 1.9, .9));
        }
        return Math.min(s, hair);
    }

    /** The second: a wide straw hat over a calm face, a long scarf, a travelling cloak, both hands closed in a seal. 86 tall. */
    static double pilgrim(double x, double y, double z) {
        double s = Math.max(Math.hypot(x, z * 1.1) - 20 + .5 * Math.sin(y * 2), Math.max(-y, y - 8));
        s = Math.min(s, robe(x, y, z, .7));
        s = Kit.melt(s, Kit.ball(x, y, z, 0, 51, -.5, 11, 11.5, 7.6), 5);
        // the cloak, open in front
        double t = Shapes.smooth((64 - y) / 46), rx = Shapes.lerp(9, 18.5, Math.sqrt(t)), rz = Shapes.lerp(7, 13, t), a = Math.atan2(z, x);
        double cloak = Math.abs((Math.sqrt(x * x / (rx * rx) + (z + 1) * (z + 1) / (rz * rz)) - 1) * rz + .8 * Math.sin(11 * a) * t) - 1.3;
        cloak = Math.max(cloak, Math.max(15 + 3 * Math.sin(a * 7) - y, y - 64));
        cloak = Math.max(cloak, Math.min(z - 1, 2.5 + 7 * t - Math.abs(x)));
        s = Math.min(s, cloak);
        // both arms to one seal before the chest
        for (int i = -1; i <= 1; i += 2) {
            s = Math.min(s, Kit.rod(x, y, z, i * 12, 57, 0, i * 14, 46, 7, 4.8, 4.2));
            s = Math.min(s, Kit.rod(x, y, z, i * 14, 46, 7, i * 2.4, 51, 15.5, 4.2, 2.6));
        }
        s = Math.min(s, Kit.ball(x, y, z, 0, 52, 16.4, 4, 3.2, 3));
        s = Math.min(s, Kit.rod(x, y, z, .9, 53, 17, .7, 60.5, 17, 1, .8));
        s = Math.min(s, Kit.rod(x, y, z, -1, 53, 17, -.8, 60.5, 17, 1, .8));
        // scarf, blown to one side
        s = Math.min(s, Math.max(Math.abs(Kit.ball(x, y, z, 0, 63, 0, 8.6, 3.6, 8.2)) - 1.6, 0) - .4);
        double sway = 2 * Math.sin(x * .28);
        s = Math.min(s, Math.max(Math.max(Math.abs(z + 8 + sway) - 1.2, Math.abs(y - 61 + (x - 6) * .16 + .5 * sway) - 2.8), Math.max(4 - x, x - 29 + 2 * Math.abs(Math.sin(y)))));
        double head = Kit.ball(x, y, z, 0, 70.5, 0, 6, 7.6, 6.2);
        head = Kit.melt(head, Kit.ball(x, y, z, 0, 65.6, 2, 3.3, 2.6, 3.4), 2.5);
        head = Math.min(head, Kit.rod(x, y, z, 0, 72, 5.6, 0, 68.8, 7, .7, 1));
        head = Math.max(head, -Kit.ball(x, y, z, 3, 71.5, 6.2, 1.8, .7, 1.2));
        head = Math.max(head, -Kit.ball(x, y, z, -3, 71.5, 6.2, 1.8, .7, 1.2));
        s = Math.min(s, head);
        double d = Math.hypot(x, z), brim = 74.5 + (17.5 - d) * .62; // the hat, with a bite out of its rim
        double hat = Math.max(Math.abs(y - brim + .8) - 1.5, d - 17.5 + .35 * Math.sin(Math.atan2(z, x) * 24));
        hat = Math.max(hat, -Kit.ball(x, y, z, -15, 76, -8, 8, 7, 6));
        return Math.min(s, hat);
    }

    // ---------------------------------------------------------------- under the spiral sea

    private void drowned(Canvas c, Wonder w, double cx, double cz) {
        if (!c.touches(cx - 40, cz - 40, cx + 40, cz + 40)) {
            return;
        }
        int y = Shapes.SPIRAL_FLOOR;
        for (int i = 0; i < 10; i++) {
            double a = i * .6283, x = cx + Math.cos(a) * 21, z = cz + Math.sin(a) * 21;
            int high = 6 + (int) (12 * Kit.unit(w.seed, i, 1, 1));
            Kit.pillar(c, f(x), y, f(z), high, 1.5, Blocks.QUARTZ_BRICKS, Blocks.CALCITE, w.seed + i);
            if (i % 3 == 0) {
                c.set(f(x), y + high - 1, f(z), b(Blocks.SEA_LANTERN));
            }
        }
        Kit.torii(c, f(cx), y, f(cz + 27), 6, 13, false, false, Blocks.RED_NETHER_BRICKS, w.seed);
        Kit.torii(c, f(cx), y, f(cz - 27), 6, 13, false, true, Blocks.RED_NETHER_BRICKS, w.seed);
        for (int r = 6; r >= 3; r--) {
            int h = y + (6 - r);
            for (int j = -r; j <= r; j++) {
                for (int i = -r; i <= r; i++) {
                    if (i * i + j * j <= r * r + 1) {
                        c.set(f(cx) + i, h, f(cz) + j, b((i + j & 3) == 0 ? Blocks.PRISMARINE : Blocks.PRISMARINE_BRICKS));
                    }
                }
            }
        }
        for (int i = 0; i < 4; i++) {
            int x = f(cx) + (i % 2 * 2 - 1) * 2, z = f(cz) + (i / 2 * 2 - 1) * 2;
            c.set(x, y + 4, z, b(Blocks.PRISMARINE_WALL));
            c.set(x, y + 5, z, b(Blocks.SEA_LANTERN));
        }
        Kit.chest(c, f(cx), y + 4, f(cz), Direction.SOUTH, LOOT, w.seed);
        for (int i = 0; i < 26; i++) { // the sea leaves things behind
            double a = Kit.unit(w.seed, i, 2, 2) * 6.283, d = 9 + 22 * Kit.unit(w.seed, i, 3, 2);
            int x = f(cx + Math.cos(a) * d), z = f(cz + Math.sin(a) * d);
            c.leaf(x, y, z, i % 4 == 0 ? b(Blocks.DEAD_BRAIN_CORAL_BLOCK) : i % 4 == 1 ? b(Blocks.DEAD_TUBE_CORAL_FAN).setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.WATERLOGGED, false)
                    : i % 4 == 2 ? b(Blocks.MOSS_CARPET) : b(Blocks.PRISMARINE_BRICK_SLAB));
        }
    }

    // ---------------------------------------------------------------- behind the waterfall

    private void behindTheFall(Canvas c, Wonder w, double cx, double cz) {
        double ux = Math.cos(w.turn), uz = Math.sin(w.turn);
        int low = Shapes.plunge(w), y0 = low + 1, high = Shapes.summit(w);
        double mx = cx + ux * 36, mz = cz + uz * 36;
        if (c.touches(mx - 40, mz - 40, mx + 40, mz + 40)) {
            for (int z = c.z0; z <= c.z1; z++) {
                for (int x = c.x0; x <= c.x1; x++) {
                    double dx = x + .5 - cx, dz = z + .5 - cz, u = dx * ux + dz * uz, v = dz * ux - dx * uz, av = Math.abs(v);
                    if (u > Shapes.FALL_EDGE + 1 || u < 8) {
                        continue;
                    }
                    double half = u > 48 ? 7 + 2 * Shapes.grain(x, z, 8) : 12.5;
                    int roof = (int) (u > 48 ? 9 : 15 - Kit.sq(av / 12.5) * 5);
                    if (av > half + 1.6) {
                        continue;
                    }
                    for (int h = -2; h <= roof; h++) {
                        double n = Kit.unit(w.seed, x, h, z);
                        if (av > half || u < 9.4 || h < 0 || h == roof) {
                            if (u < 49) {
                                c.set(x, y0 + h, z, n < .3 ? Kit.MOSS_BRICK : n < .42 ? Kit.CRACKED : Kit.BRICK);
                            } else if (h < 0) {
                                c.set(x, y0 + h, z, n < .5 ? Kit.MOSSY : Kit.STONE);
                            }
                        } else {
                            if (c.get(x, y0 + h, z).getFluidState().isEmpty()) {
                                c.set(x, y0 + h, z, Canvas.AIR);
                            }
                        }
                    }
                    if (av < 1.6 && u < 48) {
                        c.set(x, y0 - 1, z, b(Blocks.POLISHED_ANDESITE));
                    } else if (av > 9.5 && av < 11.5 && u > 14) {
                        c.set(x, y0 - 1, z, WATER);
                    }
                }
            }
            for (int i = 0; i < 4; i++) {
                for (int side = -1; side <= 1; side += 2) {
                    double q = 16 + i * 9, x = cx + ux * q - uz * side * 7.5, z = cz + uz * q + ux * side * 7.5;
                    Kit.pillar(c, f(x), y0, f(z), 13, .8, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, w.seed + i);
                    c.set(f(x - uz * -side * 2.2), y0 + 5, f(z + ux * -side * 2.2), Kit.LANTERN);
                }
            }
            // whoever is carved here sits with closed eyes
            double sx = cx + ux * 14.5, sz = cz + uz * 14.5;
            Kit.carve(c, sx - 9, y0, sz - 9, sx + 9, y0 + 12, sz + 9, (x, y, z) -> {
                double a = (x - sx) * -uz + (z - sz) * ux, f = (x - sx) * ux + (z - sz) * uz, h = y - y0;
                double s = Math.max(Math.hypot(a, f) - 5.6, h - 1.5);
                s = Math.min(s, Kit.ball(a, h, f, 0, 2.6, 1, 5.4, 1.7, 3.2));
                s = Math.min(s, Kit.ball(a, h, f, 0, 5.4, -.4, 2.8, 3.4, 2));
                s = Math.min(s, Math.min(Kit.rod(a, h, f, 2.7, 7, -.3, 3.4, 4, 1.4, 1, .8), Kit.rod(a, h, f, -2.7, 7, -.3, -3.4, 4, 1.4, 1, .8)));
                s = Math.min(s, Kit.rod(a, h, f, -3, 3.8, 2, 3, 3.8, 2, .9, .9));
                return Math.min(s, Kit.ball(a, h, f, 0, 10, 0, 1.8, 2.1, 1.8));
            }, (x, y, z, in) -> Kit.unit(w.seed, x, y, z) < .25 ? Kit.MOSSY : Kit.STONE);
            Kit.chest(c, f(cx + ux * 21.5), y0, f(cz + uz * 21.5), Direction.getNearest(ux, 0, uz), LOOT, w.seed);
        }
        // a gate where the water leaves the top, and a hut by the tarn
        double gx = cx + ux * 30 - uz * 0, gz = cz + uz * 30;
        Kit.torii(c, f(gx), high + 1, f(gz), 17, 19, Math.abs(ux) > Math.abs(uz), false, Blocks.STRIPPED_MANGROVE_WOOD, w.seed);
        double kx = cx - ux * 62 - uz * 52, kz = cz - uz * 62 + ux * 52;
        if (c.touches(kx - 10, kz - 10, kx + 10, kz + 10)) {
            Kit.house(c, f(kx), top(kx, kz) + 1, f(kz), 4, 5, 5, .85, Kit.GREEN, w.seed, POOR);
        }
    }

    // ---------------------------------------------------------------- the frozen battlefield

    private void armies(Canvas c, Wonder w, double cx, double cz) {
        double ux = Math.cos(w.turn), uz = Math.sin(w.turn);
        for (int side = -1; side <= 1; side += 2) {
            for (int row = 0; row < 9; row++) {
                for (int i = -24; i <= 24; i++) {
                    long h = Rand.hash(w.seed, row * side + 40, i, 51);
                    if (Rand.unit(h) > .62 - row * .03) {
                        continue;
                    }
                    double u = side * (16 + row * 6 + 5 * Rand.unit(Rand.mix(h + 1)) - (row == 0 ? 9 * Rand.unit(Rand.mix(h + 5)) : 0)), v = i * 4.4 + 3.4 * Rand.unit(Rand.mix(h + 2));
                    int x = f(cx + ux * u - uz * v), z = f(cz + uz * u + ux * v);
                    if (c.touches(x - 2, z - 2, x + 2, z + 2)) {
                        if (row < 4 && Rand.unit(Rand.mix(h + 7)) < .5) {
                            figure(c, x, top(x, z) + 1, z, Math.toDegrees(Math.atan2(side * ux, -side * uz)), Rand.mix(h + 3), side > 0);
                        } else {
                            soldier(c, x, top(x, z) + 1, z, Direction.getNearest(-side * ux, 0, -side * uz), Rand.mix(h + 3), side > 0);
                        }
                    }
                }
            }
        }
        // a wave as high as a wall, caught as it broke
        double wx = cx - uz * 62, wz = cz + ux * 62;
        int g = w.y - 3;
        Kit.carve(c, wx - 62, g, wz - 62, wx + 62, g + 48, wz + 62, (x, y, z) -> {
            double u = (x - wx) * ux + (z - wz) * uz, v = (z - wz) * ux - (x - wx) * uz, t = 1 - Math.pow(Math.abs(v) / 50, 2.4);
            if (t <= 0) {
                return 7;
            }
            double high = (36 + 5 * Math.sin(v * .16)) * Math.pow(t, .6), q = (y - g) / high;
            // the back rises, the crest curls over
            double back = -17 + 15 * q * q, r = high * .36, eye = Math.hypot(u - r * .42, y - g - high * .62) - r * (1 + .07 * Math.sin(v * .5));
            double body = Math.max(back - u, Math.max(u - 6 - 12 * Math.pow(1 - Math.min(1, q), 2), y - g - high));
            double crest = Math.max(Math.hypot(u - r * .42, y - g - high * .62) - r - 4.2, Math.max(-(y - g - high * .5), u - r * 1.35));
            return Math.max(Math.min(body, crest), -eye);
        }, (x, y, z, in) -> {
            double n = Kit.unit(w.seed, x, y, z), s = Shapes.grain(x + y, z - y, 9);
            return in < 1.3 && y > g + 27 + 7 * s && n < .85 ? SNOW : s > .25 ? BLUE : s < -.3 ? b(Blocks.LIGHT_BLUE_STAINED_GLASS) : ICE;
        });
        // a fire that froze with it
        double fx = cx + uz * 58, fz = cz - ux * 58;
        Kit.carve(c, fx - 40, g, fz - 40, fx + 40, g + 38, fz + 40, (x, y, z) -> {
            double u = (x - fx) * ux + (z - fz) * uz, v = (z - fz) * ux - (x - fx) * uz, h = y - g, s = 9;
            for (int i = 0; i < 7; i++) {
                double t = i / 6.0, px = -26 + 50 * t, r = 3 + 7 * t, ph = 2 + 15 * t, sway = 3.5 * Math.sin(h * .25 + i);
                s = Math.min(s, Kit.ball(u, h, v, px + sway * .4, ph, sway + 5 * Math.sin(i * 2.1), r, r * (1.3 + .5 * t), r * .85));
                s = Math.min(s, Kit.rod(u, h, v, px, ph + r, 5 * Math.sin(i * 2.1), px - 5, ph + r * 2.1 + 3, 6 * Math.sin(i * 2.1), r * .4, .3));
            }
            return s;
        }, (x, y, z, in) -> {
            double n = Kit.unit(w.seed, x, y, z);
            return in < 1.1 ? n < .55 ? CLEAR : b(Blocks.RED_STAINED_GLASS) : in < 2.6 ? b(n < .3 ? Blocks.RED_STAINED_GLASS : Blocks.ORANGE_STAINED_GLASS) : in < 4.5 ? b(Blocks.YELLOW_STAINED_GLASS) : in < 6 ? b(Blocks.SHROOMLIGHT) : null;
        });
        // a dragon of water over their heads
        double[] px = new double[40], py = new double[40], pz = new double[40];
        for (int i = 0; i < 40; i++) {
            double t = i / 39.0, a = 1 + t * 9.5, q = 46 * (1 - t) + 11;
            double u = Math.cos(a) * q * .75, v = Math.sin(a) * q;
            px[i] = cx + ux * u - uz * v;
            pz[i] = cz + uz * u + ux * v;
            py[i] = g + 3 + 44 * Math.pow(t, 1.4) + 5 * Math.sin(t * 21) * (1 - t);
        }
        for (int i = 0; i < 39; i++) {
            double r = i < 3 ? 1.3 + i * .6 : 3.2 + 1.2 * Math.sin(i * .08);
            int k = i;
            double m = r + 3;
            if (c.touches(Math.min(px[i], px[i + 1]) - m, Math.min(pz[i], pz[i + 1]) - m, Math.max(px[i], px[i + 1]) + m, Math.max(pz[i], pz[i + 1]) + m)) {
                Kit.carve(c, Math.min(px[i], px[i + 1]) - m, f(Math.min(py[i], py[i + 1]) - m), Math.min(pz[i], pz[i + 1]) - m, Math.max(px[i], px[i + 1]) + m, f(Math.max(py[i], py[i + 1]) + m), Math.max(pz[i], pz[i + 1]) + m,
                        (x, y, z) -> Kit.rod(x, y, z, px[k], py[k], pz[k], px[k + 1], py[k + 1], pz[k + 1], r, r), (x, y, z, in) -> {
                            double n = Kit.unit(w.seed, x, y, z);
                            return y > (py[k] + py[k + 1]) / 2 + r * .7 ? (x + z & 3) == 0 ? BLUE : SNOW : n < .3 ? BLUE : ICE;
                        });
                if (i % 2 == 0) {
                    Trees.limb(c, px[i], py[i] + r, pz[i], px[i] - (px[i + 1] - px[i]) * .5, py[i] + r + 3, pz[i] - (pz[i + 1] - pz[i]) * .5, .5, 0, Blocks.BLUE_ICE);
                }
            }
        }
        dragonHead(c, px[39], py[39], pz[39], px[39] - px[37], pz[39] - pz[37], w.seed);
        // spears of ice that came up through the ranks
        for (int i = 0; i < 34; i++) {
            Rand r = new Rand(Rand.hash(w.seed, i, 9, 52));
            double u = r.in(-60, 60), v = r.in(-95, 95), x = cx + ux * u - uz * v, z = cz + uz * u + ux * v;
            spike(c, x, top(x, z), z, r.in(5, 19), r.in(1, 2.7), r.in(-.4, .4), r.in(-.4, .4), r.chance(.5) ? Blocks.BLUE_ICE : Blocks.PACKED_ICE, Blocks.PACKED_ICE, r.next());
        }
        Kit.chest(c, f(cx), top(cx, cz) + 1, f(cz), Direction.NORTH, LOOT, w.seed);
    }

    private static void dragonHead(Canvas c, double x0, double y0, double z0, double dx, double dz, long seed) {
        double l = Math.hypot(dx, dz), fx = dx / l, fz = dz / l;
        Kit.carve(c, x0 - 22, f(y0) - 12, z0 - 22, x0 + 22, f(y0) + 18, z0 + 22, (x, y, z) -> {
            double a = (x - x0) * fx + (z - z0) * fz, s = (z - z0) * fx - (x - x0) * fz, h = y - y0, as = Math.abs(s);
            double d = Kit.ball(a, h, s, 2, 1, 0, 7, 5, 5);
            d = Kit.melt(d, Kit.box(a, h, s, 10, 2.2, 0, 6, 1.4, 2.6) - .8, 2); // snout
            d = Math.min(d, Kit.rod(a, h, s, 3, -2, 0, 14, -5.6, 0, 2.4, 1.4)); // jaw, open
            d = Math.min(d, Kit.rod(a, h, as, 0, 5, 3, -9, 11, 6, 1.4, .4)); // horns
            d = Math.min(d, Kit.rod(a, h, as, -9, 11, 6, -11, 16, 6, .7, .3));
            d = Math.min(d, Kit.rod(a, h, as, 15, 3.6, 2, 9, 0, 11, .6, .4)); // whiskers
            d = Math.min(d, Kit.ball(a, h, as, 5, 5, 3.4, 2.4, 1.5, 1.4)); // brow
            for (int i = 0; i < 4; i++) {
                d = Math.min(d, Kit.rod(a, h, as, 9 + i * 1.9, .6, 2.4, 9.4 + i * 1.9, -1.6, 2.4, .6, .3));
            }
            for (int i = 0; i < 5; i++) { // mane
                d = Math.min(d, Kit.rod(a, h, as, -2, 4 - i * 2, 4, -9, 6 - i * 2.6, 8, 1.3, .3));
            }
            return d;
        }, (x, y, z, in) -> {
            double a = (x + .5 - x0) * fx + (z + .5 - z0) * fz, s = (z + .5 - z0) * fx - (x + .5 - x0) * fz, h = y + .5 - y0;
            if (Math.abs(a - 6.4) < 1 && Math.abs(h - 3.2) < .7 && Math.abs(Math.abs(s) - 4) < 1.4) {
                return b(Blocks.SEA_LANTERN);
            }
            return in < 1 && Kit.unit(seed, x, y, z) < .3 && h > 3 ? SNOW : Shapes.grain(x + y, z, 6) > 0 ? BLUE : ICE;
        });
    }

    private static CompoundTag item(String id, int dye) {
        CompoundTag t = new CompoundTag();
        t.putString("id", id);
        t.putByte("Count", (byte) 1);
        if (dye >= 0) {
            CompoundTag tag = new CompoundTag(), look = new CompoundTag();
            look.putInt("color", dye);
            tag.put("display", look);
            t.put("tag", tag);
        }
        return t;
    }

    private static ListTag angles(double a, double b, double c) {
        ListTag l = new ListTag();
        l.add(FloatTag.valueOf((float) a));
        l.add(FloatTag.valueOf((float) b));
        l.add(FloatTag.valueOf((float) c));
        return l;
    }

    /** One of the frozen as they stood: clothes, a blade and the last thing they did, with ice up to the knees. */
    private static void figure(Canvas c, int x, int y, int z, double yaw, long h, boolean blue) {
        if (!c.holds(x, y, z)) {
            return;
        }
        Rand r = new Rand(h);
        CompoundTag t = new CompoundTag();
        t.putString("id", "minecraft:armor_stand");
        ListTag pos = new ListTag();
        pos.add(DoubleTag.valueOf(x + .5));
        pos.add(DoubleTag.valueOf(y));
        pos.add(DoubleTag.valueOf(z + .5));
        t.put("Pos", pos);
        ListTag turn = new ListTag();
        turn.add(FloatTag.valueOf((float) (yaw + r.in(-25, 25))));
        turn.add(FloatTag.valueOf(0));
        t.put("Rotation", turn);
        t.putUUID("UUID", new java.util.UUID(h & ~0xF000L | 0x4000L, r.next() & 0x3FFFFFFFFFFFFFFFL | 0x8000000000000000L));
        t.putBoolean("NoBasePlate", true);
        t.putBoolean("ShowArms", true);
        t.putBoolean("NoGravity", true);
        t.putBoolean("Invulnerable", true);
        t.putInt("DisabledSlots", 0x3F3F3F);
        int cloth = blue ? 0x5E7FA8 : 0x6B5B57, dark = blue ? 0x2F4360 : 0x3A3230;
        ListTag armour = new ListTag(), hands = new ListTag();
        armour.add(item("minecraft:leather_boots", dark));
        armour.add(item("minecraft:leather_leggings", dark));
        armour.add(item(r.chance(.35) ? "minecraft:chainmail_chestplate" : "minecraft:leather_chestplate", cloth));
        armour.add(item(r.chance(.4) ? "minecraft:iron_helmet" : "minecraft:chainmail_helmet", -1));
        hands.add(item(r.chance(.75) ? "minecraft:iron_sword" : "minecraft:stick", -1));
        hands.add(new CompoundTag());
        t.put("ArmorItems", armour);
        t.put("HandItems", hands);
        CompoundTag pose = new CompoundTag();
        int act = r.below(4);
        pose.put("RightArm", act == 0 ? angles(-150, 10, 0) : act == 1 ? angles(-85, -20, 0) : act == 2 ? angles(-60, 40, 0) : angles(-110, 30, 0));
        pose.put("LeftArm", act == 0 ? angles(-40, 0, -15) : act == 1 ? angles(30, 0, -20) : act == 2 ? angles(-75, -30, 0) : angles(-100, -30, 0));
        pose.put("RightLeg", angles(r.in(10, 32), 0, 3));
        pose.put("LeftLeg", angles(r.in(-32, -10), 0, -3));
        pose.put("Body", angles(r.in(0, 9), 0, 0));
        pose.put("Head", angles(r.in(-10, 12), r.in(-20, 20), 0));
        t.put("Pose", pose);
        if (c.chunk instanceof net.minecraft.world.level.chunk.ProtoChunk p) {
            p.addEntity(t);
        }
        c.set(x, y, z, b(Blocks.SNOW).setValue(SnowLayerBlock.LAYERS, 1 + r.below(3)));
    }

    private static void soldier(Canvas c, int x, int y, int z, Direction to, long h, boolean blue) {
        double u = Rand.unit(h), v = Rand.unit(Rand.mix(h + 1));
        if (u < .16) { // one who fell
            c.leaf(x, y, z, ICE);
            c.leaf(x + to.getStepX(), y, z + to.getStepZ(), SNOW);
            return;
        }
        BlockState body = b(blue ? Blocks.LIGHT_BLUE_STAINED_GLASS : Blocks.LIGHT_GRAY_STAINED_GLASS);
        c.set(x, y, z, u < .5 ? ICE : BLUE);
        c.set(x, y + 1, z, v < .5 ? ICE : body);
        c.set(x, y + 2, z, b(Blocks.SNOW).setValue(SnowLayerBlock.LAYERS, 3 + (int) (v * 4)));
        Direction arm = to.getClockWise();
        if (v < .55) {
            c.leaf(x + arm.getStepX(), y + 1, z + arm.getStepZ(), b(Blocks.LIGHTNING_ROD).setValue(LightningRodBlock.FACING, v < .3 ? Direction.UP : to));
        } else if (v < .7) {
            c.leaf(x + to.getStepX(), y + 1, z + to.getStepZ(), b(Blocks.END_ROD).setValue(net.minecraft.world.level.block.EndRodBlock.FACING, to));
        }
    }

    /** A leaning cone. */
    private static void spike(Canvas c, double x, double y, double z, double high, double r, double lx, double lz, Block of, Block old, long seed) {
        double m = r + 1, ex = x + lx * high, ez = z + lz * high;
        if (c.touches(Math.min(x, ex) - m, Math.min(z, ez) - m, Math.max(x, ex) + m, Math.max(z, ez) + m)) {
            Kit.carve(c, Math.min(x, ex) - m, f(y) - 4, Math.min(z, ez) - m, Math.max(x, ex) + m, f(y + high), Math.max(z, ez) + m, (a, h, b) -> {
                double t = (h - y) / high;
                return t > 1 ? 1 : Math.hypot(a - x - lx * high * t, b - z - lz * high * t) - r * (1 - Math.max(0, t)) - .25 * Math.sin(Math.atan2(b - z, a - x) * 5);
            }, (a, h, b, in) -> Kit.b(Kit.unit(seed, a, h, b) < .3 ? old : of));
        }
    }

    // ---------------------------------------------------------------- the toads' mountain

    private void toads(Canvas c, Wonder w, double cx, double cz) {
        for (int i = 0; i < 22; i++) {
            Rand r = new Rand(Rand.hash(w.seed, i, 4, 61));
            double a = i < 6 ? i * 1.0472 + .5 : r.in(0, 6.283), d = i < 6 ? 92 : r.in(140, w.radius * .72), k = i < 6 ? 1.35 : r.in(.6, 1.7);
            double x = cx + Math.cos(a) * d, z = cz + Math.sin(a) * d, m = 13 * k;
            if (!c.touches(x - m, z - m, x + m, z + m) || map.column(f(x), f(z)).wet()) {
                continue;
            }
            int y = Math.min(top(x + 5, z), Math.min(top(x - 5, z), Math.min(top(x, z + 5), top(x, z - 5))));
            double turn = i < 6 ? a + Math.PI : r.in(0, 6.283), fx = Math.cos(turn), fz = Math.sin(turn);
            boolean scroll = r.chance(.4);
            Kit.carve(c, x - m, y - 3, z - m, x + m, y + (int) (22 * k), z + m, (px, py, pz) -> toad(((pz - z) * fx - (px - x) * fz) / k, (py - y) / k, ((px - x) * fx + (pz - z) * fz) / k, scroll) * k, (px, py, pz, in) -> {
                double s = ((pz + .5 - z) * fx - (px + .5 - x) * fz) / k, h = (py + .5 - y) / k, q = ((px + .5 - x) * fx + (pz + .5 - z) * fz) / k;
                if (Math.abs(h - 13.4) < .7 && Math.abs(Math.abs(s) - 3.9) < 1.3 && q > 3.4) {
                    return Kit.DEEP; // the slit of the eye
                }
                if (Math.abs(h - 8.6 + .05 * s * s) < .5 && q > 3) {
                    return Kit.DEEP; // the mouth
                }
                return Kit.worn(w.seed, px, py, pz, in < 1.2 && toad(s, h + 1.4 / k, q, scroll) > 0, .75);
            });
        }
    }

    private static double toad(double x, double y, double z, boolean scroll) {
        double ax = Math.abs(x);
        double s = Kit.ball(x, y, z, 0, 5, -1.5, 7, 6, 7);
        s = Kit.melt(s, Kit.ball(x, y, z, 0, 10, 2.6, 6, 3.7, 4.6), 2.4);
        s = Math.min(s, Kit.ball(ax, y, z, 3.9, 13, 3, 2.2, 2.2, 2.2));
        s = Math.min(s, Kit.ball(ax, y, z, 6.6, 2.8, -2.4, 2.8, 3, 5)); // folded hind legs
        s = Math.min(s, Kit.box(ax, y, z, 7.4, .5, 3, 1.8, .6, 2.6) - .3);
        s = Math.min(s, Kit.rod(ax, y, z, 5, 7, 3, 4.6, .8, 6.4, 1.6, 1.3)); // forelegs
        s = Math.min(s, Kit.box(ax, y, z, 4.6, .4, 7.6, 1.8, .5, 1.4) - .3);
        for (int i = 0; i < 3; i++) {
            s = Math.min(s, Kit.ball(ax, y, z, 2.4 + i * 1.6, 9.4 - i * 1.6, -5.2 - .4 * i, 1.2, 1.2, 1));
        }
        return scroll ? Math.min(s, Math.max(Math.hypot(y - 12.2, z + 5) - 2, ax - 6)) : s;
    }

    // ---------------------------------------------------------------- what wars left

    private void leftovers(Canvas c, Wonder w, double cx, double cz) {
        double ux = Math.cos(w.turn), uz = Math.sin(w.turn);
        int kind = Shapes.scarOf(w);
        Spot mid = map.column(f(cx), f(cz));
        boolean dark = mid.terrain == Terrain.STORM_PEAKS || mid.terrain == Terrain.GREY_STEPPE, sand = mid.kind == com.noirm.world.lands.LandKind.WIND;
        if (kind == 2) {
            Block a = sand ? Blocks.SANDSTONE : dark ? Blocks.TUFF : Blocks.STONE, o = sand ? Blocks.SMOOTH_SANDSTONE : dark ? Blocks.DEEPSLATE : Blocks.ANDESITE;
            for (int i = 0; i < 54; i++) {
                Rand r = new Rand(Rand.hash(w.seed, i, 2, 71));
                double u = r.in(-.7, .7) * w.radius, v = r.gauss() * 26, big = Math.exp(-Kit.sq(v / 34)), x = cx + ux * u - uz * v, z = cz + uz * u + ux * v;
                double lean = .28 + .2 * r.unit(), side = r.in(-.25, .25);
                spike(c, x, top(x, z), z, r.in(9, 38) * (.35 + .65 * big), r.in(2, 5.4) * (.5 + .5 * big), ux * lean - uz * side, uz * lean + ux * side, a, o, r.next());
            }
        }
        if (kind == 3) {
            for (int i = 0; i < 90; i++) {
                Rand r = new Rand(Rand.hash(w.seed, i, 2, 72));
                double a = r.in(0, 6.283), d = w.radius * .8 * Math.sqrt(r.unit()), x = cx + Math.cos(a) * d, z = cz + Math.sin(a) * d;
                if (!sand && c.touches(x - 8, z - 8, x + 8, z + 8)) {
                    burnt(c, x, top(x, z) + 1, z, r);
                }
            }
        }
        if (kind == 0) { // the blade that did it, broken off in the ground
            double x = cx + ux * w.radius * .5 - uz * 58, z = cz + uz * w.radius * .5 + ux * 58;
            blade(c, x, top(x, z), z, ux, uz, 44, w.seed);
        }
        for (int i = 0; i < 60; i++) {
            Rand r = new Rand(Rand.hash(w.seed, i, 2, 73));
            double a = r.in(0, 6.283), d = w.radius * .85 * Math.sqrt(r.unit());
            int x = f(cx + Math.cos(a) * d), z = f(cz + Math.sin(a) * d);
            if (!c.holds(x, 0, z) || map.column(x, z).wet() || c.get(x, top(x, z), z).isAir()) {
                continue;
            }
            int y = top(x, z) + 1;
            double u = r.unit();
            if (u < .45) {
                c.set(x, y, z, b(Blocks.LIGHTNING_ROD).setValue(LightningRodBlock.FACING, r.chance(.8) ? Direction.UP : Direction.DOWN)); // a sword left standing
            } else if (u < .62) {
                Kit.plain(c, x, y, z, b(r.chance(.5) ? Blocks.RED_BANNER : Blocks.GRAY_BANNER).setValue(net.minecraft.world.level.block.BannerBlock.ROTATION, r.below(16)));
            } else if (u < .8) {
                c.set(x, y, z, b(sand ? Blocks.SANDSTONE_WALL : Blocks.COBBLESTONE_WALL));
            } else {
                c.set(x, y, z, Kit.COBBLE);
            }
        }
        if (kind == 1 || kind == 4) {
            Kit.chest(c, f(cx), top(cx, cz) + 1, f(cz), Direction.NORTH, LOOT, w.seed);
        } else {
            double x = cx + ux * 20, z = cz + uz * 20;
            if (c.holds(f(x), 0, f(z)) && !map.column(f(x), f(z)).wet()) {
                Kit.chest(c, f(x), top(x, z) + 1, f(z), Direction.NORTH, POOR, w.seed);
            }
        }
    }

    private static void burnt(Canvas c, double x, int y, double z, Rand r) {
        Block log = r.chance(.6) ? Blocks.POLISHED_BASALT : Blocks.STRIPPED_DARK_OAK_WOOD;
        double h = r.in(4, 13), lx = r.in(-.25, .25), lz = r.in(-.25, .25);
        Trees.limb(c, x, y - 2, z, x + lx * h, y + h, z + lz * h, r.in(.4, 1), 0, log);
        for (int i = 0; i < 3; i++) {
            double t = r.in(.45, .9), a = r.in(0, 6.28), q = r.in(2, 5);
            Trees.limb(c, x + lx * h * t, y + h * t, z + lz * h * t, x + lx * h * t + Math.cos(a) * q, y + h * t + r.in(0, 3), z + lz * h * t + Math.sin(a) * q, .2, 0, log);
        }
    }

    /** A sword for a giant, standing in the earth, its grip to the sky. */
    private static void blade(Canvas c, double x0, int y0, double z0, double ux, double uz, double high, long seed) {
        if (!c.touches(x0 - 26, z0 - 26, x0 + 26, z0 + 26)) {
            return;
        }
        Kit.carve(c, x0 - 26, y0 - 12, z0 - 26, x0 + 26, y0 + (int) high + 26, z0 + 26, (x, y, z) -> {
            double h = y - y0, a = (x - x0) * ux + (z - z0) * uz - h * .22, s = (z - z0) * ux - (x - x0) * uz;
            double steel = Math.max(Math.abs(a) * .28 + Math.abs(s) - 1.5, Math.max(Math.abs(a) - 5 - (h > high * .7 && a > 0 ? 1.5 : 0), h - high));
            double guard = Math.max(Math.max(Math.abs(h - high - 1) - 1.4, Math.abs(a) - 9), Math.abs(s) - 2.6);
            double grip = Math.max(Math.hypot(a, s) - 1.9, Math.max(high - h, h - high - 19));
            return Math.min(Math.min(steel, guard), Math.min(grip, Kit.ball(a, h, s, 0, high + 20, 0, 3, 2.6, 3)));
        }, (x, y, z, in) -> {
            double h = y - y0, u = Kit.unit(seed, x, y, z);
            return h > high + 18 ? b(Blocks.GOLD_BLOCK) : h > high + 2.4 ? (y + (x + z & 1) & 3) < 2 ? b(Blocks.RED_WOOL) : b(Blocks.BLACK_WOOL) : h > high - .5 ? b(Blocks.CUT_COPPER)
                    : u < .13 ? b(Blocks.EXPOSED_COPPER) : u < .55 ? b(Blocks.IRON_BLOCK) : b(Blocks.LIGHT_GRAY_CONCRETE);
        });
    }
}
