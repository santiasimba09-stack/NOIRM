package com.senrigan.world;

import com.noirm.world.lands.LandKind;
import com.senrigan.atlas.Atlas;
import com.senrigan.atlas.Ground;
import com.senrigan.atlas.Noise2;
import com.senrigan.atlas.Rand;
import com.senrigan.atlas.Terrain;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CaveVines;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;

import java.util.Optional;
import java.util.concurrent.ConcurrentHashMap;

import static com.senrigan.world.Kit.b;
import static com.senrigan.world.Kit.f;

/**
 * The great caves: one to a square of land, as wide as a village, each made of its own country and lit by it (glowing
 * mushrooms, lava in the cracks, old lanterns, light in the ice). A sloping way leads down from the open air.
 */
public final class Deeps {
    public enum Kind { ROOTS, BURIED_TOWN, LAKE, FORGE, PILLARS, ICE, GARDEN }

    /** Its middle, the height of its floor, its width and height, and where its way in starts. */
    public record Deep(Kind kind, int x, int y, int z, double wide, double high, double door, int doorX, int doorY, int doorZ, long seed, Terrain terrain) {}

    static final int CELL = 832, EDGE = 170;

    private final AtlasMap map;
    private final long seed;
    private final Noise2 wall, lumps, spots;
    private final ConcurrentHashMap<Long, Optional<Deep>> known = new ConcurrentHashMap<>();

    Deeps(AtlasMap map) {
        this.map = map;
        seed = Rand.hash(map.seed(), 8, 15, 92);
        wall = new Noise2(seed + 1);
        lumps = new Noise2(seed + 2);
        spots = new Noise2(seed + 3);
    }

    /** The great cave of the square holding a block, or null. */
    public Deep at(int x, int z) {
        long key = (long) Math.floorDiv(x, CELL) << 32 | Math.floorDiv(z, CELL) & 0xFFFFFFFFL;
        Optional<Deep> n = known.get(key);
        if (n == null) {
            n = Optional.ofNullable(find(Math.floorDiv(x, CELL), Math.floorDiv(z, CELL)));
            known.put(key, n);
        }
        return n.orElse(null);
    }

    private Deep find(int i, int j) {
        Rand r = new Rand(Rand.hash(seed, i, j, 1));
        for (int tries = 0; tries < 6; tries++) {
            int x = i * CELL + EDGE + r.below(CELL - 2 * EDGE), z = j * CELL + EDGE + r.below(CELL - 2 * EDGE);
            if (!map.tileHolds(map.tileAt(x, z), x, z, 200)) {
                return null;
            }
            Spot s = map.column(x, z);
            if (s.inland < .012 || s.on(Ground.SEA)) {
                continue;
            }
            double wide = r.in(44, 74), low = 1e9;
            for (int a = 0; a < 20; a++) {
                double q = wide * 1.15 * (a % 2 == 0 ? 1 : .5), t = a * .314;
                Spot o = map.column(f(x + q * Math.cos(t)), f(z + q * Math.sin(t)));
                low = Math.min(low, o.top());
            }
            double high = r.in(24, 40);
            int floor = (int) Math.min(low - high - 22, 34 - r.in(0, 40));
            if (floor < -44) {
                floor = -44;
                high = low - 22 - floor;
                if (high < 18) {
                    continue;
                }
            }
            // the way in: up a slope to dry ground
            for (int k = 0; k < 24; k++) {
                double a = r.in(0, 6.283), far = wide * .7 + (low - floor) * 1.25 + r.in(0, 20);
                int dx = f(x + Math.cos(a) * Math.min(far, 160)), dz = f(z + Math.sin(a) * Math.min(far, 160));
                Spot o = map.column(dx, dz);
                if (!o.wet() && !o.on(Ground.BANK | Ground.SHORE | Spot.ROAD | Spot.WONDER | Shapes.MYOBOKU) && !o.has(com.noirm.world.lands.LandMap.SITE) && o.top() - floor < 1.05 * (Math.min(far, 160) - wide * .6)
                        && map.tileAt(dx, dz).toRoad(dx, dz) > 12 && map.nooks.at(dx, dz) == null) {
                    return new Deep(pick(s.terrain, r), x, floor, z, wide, high, a, dx, o.top(), dz, r.next(), s.terrain);
                }
            }
        }
        return null;
    }

    private static Kind pick(Terrain t, Rand r) {
        return switch (t.land) {
            case WIND -> r.chance(.6) ? Kind.BURIED_TOWN : Kind.PILLARS;
            case LIGHTNING -> r.chance(.8) ? Kind.FORGE : Kind.PILLARS;
            case EARTH, SOUND -> r.chance(.75) ? Kind.PILLARS : Kind.GARDEN;
            case WATER, RAIN, WAVES, WHIRLPOOL, RIVERS, WATERFALL -> r.chance(.8) ? Kind.LAKE : Kind.GARDEN;
            case IRON, FROST -> Kind.ICE;
            case HOT_WATER -> Kind.FORGE;
            case FIRE -> r.chance(.75) ? Kind.ROOTS : Kind.LAKE;
            default -> Kind.values()[new int[] {0, 2, 4, 6}[r.below(4)]];
        };
    }

    // ================================================================ the hole

    /** The open heights of a column in the great cave: floor (last solid block) and roof (first solid block), or false. */
    private boolean span(Deep d, int x, int z, int[] out) {
        double dx = x + .5 - d.x, dz = z + .5 - d.z, q = Math.hypot(dx, dz);
        if (q > d.wide * 1.3) {
            return false;
        }
        double a = q < 1 ? 0 : 1 / q, rim = d.wide * (1 + .26 * wall.at(dx * a * 1.6 + d.seed % 91, dz * a * 1.6)) + 5 * lumps.at(x / 17.0, z / 17.0), t = q / rim;
        if (t >= 1) {
            return false;
        }
        double e = Math.sqrt(1 - t * t), n = lumps.fbm(x / 34.0, z / 34.0, 3), m = lumps.at(x / 11.0 + 60, z / 11.0);
        double low = d.y + 6 * n + 9 * (1 - Math.min(1, e * 1.6)) + 1.2 * m, high = d.y + d.high * Math.min(1, e * 1.25) * (1 + .3 * lumps.at(x / 27.0 - 80, z / 27.0)) + 2 * m;
        // pillars that never fell
        double p = spots.at(x / 23.0, z / 23.0);
        if (p > .72) {
            double k = (p - .72) / .1;
            low += k * d.high * .55;
            high -= k * d.high * .55;
        }
        if (d.kind == Kind.PILLARS || d.kind == Kind.ICE) {
            double s = spots.at(x / 7.0 + 30, z / 7.0);
            low += 26 * Kit.sq(Math.max(0, s - .56)) * 5;
            high -= 34 * Kit.sq(Math.max(0, -s - .5)) * 5;
        }
        out[0] = f(low);
        out[1] = f(high);
        return high > low + 2;
    }

    static final int LAKE_LEVEL = 3;

    /** Opens the cave and its way in, and dresses them; before plants grow. */
    void dig(Canvas c) {
        Deep d = at(c.x0, c.z0);
        if (d == null) {
            return;
        }
        double m = d.wide * 1.3;
        if (c.touches(d.x - m, d.z - m, d.x + m, d.z + m)) {
            int[] s = new int[2];
            for (int z = c.z0; z <= c.z1; z++) {
                for (int x = c.x0; x <= c.x1; x++) {
                    boolean open = span(d, x, z, s);
                    double q = Math.hypot(x + .5 - d.x, z + .5 - d.z);
                    if (q < d.wide * 1.3) { // its walls and pillars are of its own rock
                        int from = open ? s[0] - 9 : d.y - 5, to = open ? s[1] + 8 : f(d.y + d.high * .9), gap0 = open ? s[0] : 999, gap1 = open ? s[1] : 999;
                        double edge = Math.max(0, q / d.wide - 1.08) / .22;
                        for (int y = from; y <= to; y++) {
                            if (y <= gap0 || y >= gap1) {
                                double u = Kit.unit(d.seed, x, y, z);
                                Block k = u > edge ? c.get(x, y, z).getBlock() : null;
                                if (k == Blocks.STONE || k == Blocks.DEEPSLATE) {
                                    BlockState r = rock(d.kind, u, x, y, z);
                                    if (r != null) {
                                        c.set(x, y, z, r);
                                    }
                                }
                            }
                        }
                    }
                    if (open) {
                        int top = Math.min(s[1], c.spot(x, z).top() - 9);
                        for (int y = s[0] + 1; y < top; y++) {
                            c.set(x, y, z, Canvas.AIR);
                        }
                        if (top > s[0] + 2) {
                            dress(c, d, x, s[0], z, top);
                        }
                    }
                }
            }
        }
        way(c, d);
    }

    private void way(Canvas c, Deep d) {
        double bx = d.x + Math.cos(d.door) * d.wide * .55, bz = d.z + Math.sin(d.door) * d.wide * .55;
        if (!c.touches(Math.min(bx, d.doorX) - 16, Math.min(bz, d.doorZ) - 16, Math.max(bx, d.doorX) + 16, Math.max(bz, d.doorZ) + 16)) {
            return;
        }
        int n = 16;
        double px = d.doorX, py = d.doorY + 2.5, pz = d.doorZ, bend = 11 * (Rand.unit(d.seed) - .5) * 2;
        for (int i = 1; i <= n; i++) {
            double t = i / (double) n, off = bend * Math.sin(t * 6.283), x = Shapes.lerp(d.doorX, bx, t) - Math.sin(d.door) * off, z = Shapes.lerp(d.doorZ, bz, t) + Math.cos(d.door) * off, y = Shapes.lerp(d.doorY + 2.5, d.y + 6, t);
            double ax = px, ay = py, az = pz, r = 3.5 + 1.1 * Math.sin(i * 1.7);
            Kit.carve(c, Math.min(px, x) - 6, f(Math.min(py, y)) - 5, Math.min(pz, z) - 6, Math.max(px, x) + 6, f(Math.max(py, y)) + 6, Math.max(pz, z) + 6,
                    (qx, qy, qz) -> Math.max(Kit.rod(qx, qy, qz, ax, ay, az, x, y, z, r, r) + .8 * Shapes.grain(qx + qy, qz - qy, 5), -2.4 - (qy - Kit.f(lineY(qx, qz, ax, ay, az, x, y, z)))), (qx, qy, qz, in) -> c.get(qx, qy, qz).getFluidState().isEmpty() ? Canvas.AIR : null);
            if (i > 1 && i % 3 == 0) {
                int lx = f(x - Math.sin(d.door) * 2), lz = f(z + Math.cos(d.door) * 2);
                for (int y1 = f(y) + 5; y1 > f(y) - 1; y1--) {
                    if (c.get(lx, y1, lz).isAir() && !c.get(lx, y1 + 1, lz).isAir() && c.holds(lx, y1, lz)) {
                        c.set(lx, y1, lz, Kit.HANGING);
                        break;
                    }
                }
            }
            px = x;
            py = y;
            pz = z;
        }
        // stones round the mouth
        for (int i = 0; i < 9; i++) {
            double a = d.door - 1.9 + i * .475, x = d.doorX + Math.cos(a) * 5.6, z = d.doorZ + Math.sin(a) * 5.6, r = 1.2 + 1.3 * Kit.unit(d.seed, i, 1, 1);
            int y = map.column(f(x), f(z)).top();
            Block of = d.terrain.land == LandKind.WIND ? Blocks.SANDSTONE : d.terrain.wet >= 1 ? Blocks.MOSSY_COBBLESTONE : Blocks.STONE;
            Kit.carve(c, x - 4, y - 2, z - 4, x + 4, y + 5, z + 4, (qx, qy, qz) -> Kit.ball(qx, qy, qz, x, y + .8, z, r, r * 1.3, r), (qx, qy, qz, in) -> b(Kit.unit(d.seed, qx, qy, qz) < .4 ? Blocks.ANDESITE : of));
        }
        int lx = f(d.doorX + Math.cos(d.door) * 7), lz = f(d.doorZ + Math.sin(d.door) * 7);
        Kit.light(c, lx, map.column(lx, lz).top() + 1, lz, true, d.seed);
    }

    private static double lineY(double x, double z, double ax, double ay, double az, double bx, double by, double bz) {
        double dx = bx - ax, dz = bz - az, t = Math.max(0, Math.min(1, ((x - ax) * dx + (z - az) * dz) / Math.max(1, dx * dx + dz * dz)));
        return ay + (by - ay) * t;
    }

    // ================================================================ what it is made of

    private static final BlockState WATER = b(Blocks.WATER), LAVA = b(Blocks.LAVA), MAGMA = b(Blocks.MAGMA_BLOCK), BASALT = b(Blocks.SMOOTH_BASALT), COLUMN = b(Blocks.BASALT), SAND = b(Blocks.SAND),
            ROOTED = b(Blocks.ROOTED_DIRT), DRIP = b(Blocks.DRIPSTONE_BLOCK), ICE = b(Blocks.PACKED_ICE), BLUE = b(Blocks.BLUE_ICE), SNOW = b(Blocks.SNOW_BLOCK), CLAY = b(Blocks.CLAY), GLOW = b(Blocks.SEA_LANTERN);

    private static BlockState rock(Kind k, double u, int x, int y, int z) {
        double n = Shapes.grain(x + y * .6, z - y * .6, 13);
        return switch (k) {
            case ROOTS, GARDEN -> n > .25 ? u < .5 ? ROOTED : Kit.MOSS : n < -.3 ? Kit.MOSSY : null;
            case BURIED_TOWN -> Math.floorMod(y, 7) == 0 ? b(Blocks.CUT_SANDSTONE) : n > .3 ? b(Blocks.SMOOTH_SANDSTONE) : b(Blocks.SANDSTONE);
            case LAKE -> n > .2 ? DRIP : n < -.3 ? Kit.TUFF : u < .06 ? Kit.MOSSY : null;
            case FORGE -> Math.abs(n) < .025 ? MAGMA : n > .2 ? Kit.BLACK : n > -.25 ? BASALT : Kit.DEEP;
            case PILLARS -> n > .3 ? b(Blocks.GRANITE) : n > -.35 ? DRIP : null;
            case ICE -> n > .3 ? BLUE : n > -.35 ? ICE : SNOW;
        };
    }

    private static void soil(Canvas c, int x, int y, int z, BlockState a, BlockState below) {
        c.set(x, y, z, a);
        c.set(x, y - 1, z, below);
        c.set(x, y - 2, z, below);
    }

    private static void vines(Canvas c, int x, int y, int z, int floor, double u) {
        int many = 2 + (int) (u * 9);
        for (int i = 0; i < many && y - i > floor + 3; i++) {
            c.set(x, y - i, z, b(i == many - 1 ? Blocks.CAVE_VINES : Blocks.CAVE_VINES_PLANT).setValue(CaveVines.BERRIES, (i * 7 + (int) (u * 97)) % 3 == 0));
        }
    }

    private void dress(Canvas c, Deep d, int x, int low, int z, int high) {
        double u = Kit.unit(d.seed, x, 1, z), v = Kit.unit(d.seed, x, 2, z), n = Shapes.grain(x, z, 15);
        int y = low + 1;
        switch (d.kind) {
            case ROOTS, GARDEN -> {
                boolean pool = low < d.y - 2;
                soil(c, x, low, z, pool ? u < .06 ? GLOW : CLAY : n > .35 ? ROOTED : Kit.MOSS, ROOTED);
                if (pool) {
                    for (int h = y; h <= d.y - 2; h++) {
                        c.set(x, h, z, WATER);
                    }
                    if (u > .95) {
                        c.leaf(x, d.y - 1, z, b(Blocks.LILY_PAD));
                    }
                } else if (u < .4) {
                    c.set(x, y, z, u < .16 ? Kit.CARPET : u < .27 ? b(Blocks.GRASS) : u < .36 ? b(Blocks.FERN) : u < .385 ? b(Blocks.AZALEA) : b(Blocks.FLOWERING_AZALEA));
                }
                c.set(x, high, z, v < .5 ? Kit.MOSS : ROOTED);
                if (v > .965) {
                    vines(c, x, high - 1, z, low, (v - .965) * 28);
                } else if (v > .9) {
                    c.set(x, high - 1, z, b(Blocks.HANGING_ROOTS));
                }
            }
            case BURIED_TOWN -> {
                soil(c, x, low, z, n > .45 ? b(Blocks.RED_SAND) : SAND, b(Blocks.SANDSTONE));
                c.set(x, high, z, v < .6 ? b(Blocks.SANDSTONE) : b(Blocks.SMOOTH_SANDSTONE));
                if (u < .004) {
                    c.set(x, y, z, b(Blocks.DEAD_BUSH));
                }
            }
            case LAKE -> {
                int level = d.y + LAKE_LEVEL;
                boolean under = low < level;
                soil(c, x, low, z, under ? u < .035 ? GLOW : n > .1 ? CLAY : Kit.GRAVEL : n > 0 ? Kit.MOSS : Kit.STONE, Kit.STONE);
                for (int h = y; h <= level && h < high; h++) {
                    c.set(x, h, z, WATER);
                }
                if (under && u > .985 && level < high - 1) {
                    c.set(x, level + 1, z, b(Blocks.LILY_PAD));
                } else if (!under && u < .2) {
                    c.set(x, y, z, u < .1 ? Kit.CARPET : b(Blocks.FERN));
                }
                c.set(x, high, z, v < .4 ? DRIP : Kit.STONE);
                if (v > .97) {
                    vines(c, x, high - 1, z, Math.max(low, level), (v - .97) * 33);
                } else if (v > .93) {
                    tooth(c, x, high, z, -1, 1 + (int) (u * 4), Math.max(low, level));
                }
            }
            case FORGE -> {
                double crack = Math.abs(spots.at(x / 19.0, z / 19.0 + 200)) - .02 * n;
                boolean sea = low < d.y - 3;
                soil(c, x, low, z, crack < .05 || sea ? MAGMA : n > .3 ? Kit.BLACK : n > -.2 ? BASALT : Kit.DEEP, Kit.DEEP);
                if (sea) {
                    for (int h = y; h <= d.y - 3; h++) {
                        c.set(x, h, z, LAVA);
                    }
                } else if (crack < .022) {
                    c.set(x, low, z, LAVA);
                    c.set(x, low - 1, z, MAGMA);
                } else {
                    // columns of basalt in steps
                    double k = Kit.unit(d.seed, Math.floorDiv(x, 2), 3, Math.floorDiv(z + (Math.floorDiv(x, 2) & 1), 2)), s = spots.at(x / 30.0 - 9, z / 30.0);
                    int up = s > .25 ? (int) ((s - .25) * 26 * (.4 + .6 * k)) : 0;
                    for (int h = 0; h < up && y + h < high; h++) {
                        c.set(x, y + h, z, COLUMN);
                    }
                }
                c.set(x, high, z, v < .5 ? BASALT : Kit.BLACK);
                double k = Kit.unit(d.seed, Math.floorDiv(x, 2), 4, Math.floorDiv(z + (Math.floorDiv(x, 2) & 1), 2)), s = spots.at(x / 26.0 + 90, z / 26.0);
                for (int h = 1; s > .2 && h < (s - .2) * 30 * k && high - h > low + 5; h++) {
                    c.set(x, high - h, z, COLUMN);
                }
            }
            case PILLARS -> {
                soil(c, x, low, z, n > .3 ? Kit.COARSE : n > -.3 ? DRIP : Kit.STONE, n > .3 ? b(Blocks.PACKED_MUD) : DRIP);
                c.set(x, high, z, DRIP);
                if (u < .07) {
                    tooth(c, x, low, z, 1, 1 + (int) (v * 5), high);
                } else if (v > .92) {
                    tooth(c, x, high, z, -1, 1 + (int) (u * 6), low);
                } else if (u > .975) {
                    c.set(x, y, z, b(u > .987 ? Blocks.BROWN_MUSHROOM : Blocks.RED_MUSHROOM));
                }
                if (n > .1 && v < .012) { // veins the miners left
                    c.set(x, low, z, b(v < .004 ? Blocks.RAW_GOLD_BLOCK : v < .008 ? Blocks.RAW_COPPER_BLOCK : Blocks.RAW_IRON_BLOCK));
                }
            }
            case ICE -> {
                boolean lake = low < d.y - 1;
                soil(c, x, low, z, u < .02 ? GLOW : n > .2 ? SNOW : n > -.2 ? ICE : BLUE, ICE);
                if (lake) {
                    for (int h = y; h <= d.y - 1; h++) {
                        c.set(x, h, z, h == d.y - 1 ? b(Blocks.ICE) : WATER);
                    }
                } else if (u > .9) {
                    c.set(x, y, z, b(Blocks.SNOW).setValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS, 1 + (int) (v * 3)));
                }
                c.set(x, high, z, v < .018 ? GLOW : v < .5 ? BLUE : ICE);
                for (int h = 1; v > .94 && h < (v - .94) * 130 && high - h > low + 4; h++) {
                    c.set(x, high - h, z, ICE);
                }
            }
        }
    }

    /** Pointed dripstone, {@code n} long, up from the floor or down from the roof. */
    private static void tooth(Canvas c, int x, int y, int z, int way, int n, int far) {
        var tip = net.minecraft.world.level.block.PointedDripstoneBlock.TIP_DIRECTION;
        var part = net.minecraft.world.level.block.PointedDripstoneBlock.THICKNESS;
        BlockState s = b(Blocks.POINTED_DRIPSTONE).setValue(tip, way > 0 ? Direction.UP : Direction.DOWN);
        n = Math.min(n, Math.abs(far - y) - 4);
        for (int i = 1; i <= n; i++) {
            c.set(x, y + way * i, z, s.setValue(part, i == n ? net.minecraft.world.level.block.state.properties.DripstoneThickness.TIP : i == n - 1 ? net.minecraft.world.level.block.state.properties.DripstoneThickness.FRUSTUM
                    : i == 1 ? net.minecraft.world.level.block.state.properties.DripstoneThickness.BASE : net.minecraft.world.level.block.state.properties.DripstoneThickness.MIDDLE));
        }
    }

    // ================================================================ what stands in it

    void build(Canvas c) {
        Deep d = at(c.x0, c.z0);
        if (d == null || !c.touches(d.x - d.wide - 12, d.z - d.wide - 12, d.x + d.wide + 12, d.z + d.wide + 12)) {
            return;
        }
        int[] s = new int[2];
        int many = (int) (d.wide * switch (d.kind) {
            case ROOTS, GARDEN -> .75;
            case BURIED_TOWN -> .34;
            case PILLARS -> .5;
            default -> .3;
        });
        for (int i = 0; i < many; i++) {
            Rand r = new Rand(Rand.hash(d.seed, i, 6, 2));
            double a = r.in(0, 6.283), q = d.wide * .86 * Math.sqrt(r.unit());
            int x = f(d.x + Math.cos(a) * q), z = f(d.z + Math.sin(a) * q);
            if (!c.touches(x - 11, z - 11, x + 11, z + 11) || !span(d, x, z, s) || s[1] - s[0] < 9) {
                continue;
            }
            int low = s[0], room = s[1] - s[0];
            switch (d.kind) {
                case ROOTS, GARDEN -> {
                    if (d.kind == Kind.ROOTS && i % 3 == 0) {
                        double k = r.in(.8, 2.2), ex = x + r.in(-7, 7), ez = z + r.in(-7, 7);
                        Trees.limb(c, x, s[1] + 3, z, ex, low + room * .4, ez, k, k * .8, Blocks.DARK_OAK_WOOD);
                        Trees.limb(c, ex, low + room * .4, ez, ex + r.in(-5, 5), low - 2, ez + r.in(-5, 5), k * .8, k * .4, Blocks.DARK_OAK_WOOD);
                    } else if (low > d.y - 2) {
                        Nooks.mushroom(c, x + .5, low + 1, z + .5, r.in(3, Math.min(13, room - 5)), r.in(1.8, 5), r.chance(.4), r.next());
                    }
                }
                case BURIED_TOWN -> {
                    if (i % 4 == 3) {
                        lantern(c, x, s[1], z, Math.min(room - 5, 3 + r.below(9)));
                    } else if (i % 5 == 1) {
                        Kit.tower(c, x, low - 2, z, r.in(3, 5), Math.min(room - 4, 8 + r.below(12)), Kit.SAND, r.next(), i < 6 ? Relics.LOOT : null);
                    } else {
                        Kit.house(c, x, low + 1 - r.below(3), z, 3 + r.below(3), 3 + r.below(3), 5, r.in(.35, .9), Kit.SAND, r.next(), r.chance(.25) ? Relics.POOR : null);
                    }
                }
                case PILLARS -> {
                    if (i % 3 == 0) {
                        Nooks.mushroom(c, x + .5, low + 1, z + .5, r.in(2, 7), r.in(1.4, 3), r.chance(.3), r.next());
                    } else if (i % 3 == 1) {
                        lantern(c, x, s[1], z, 2 + r.below(8));
                    }
                }
                case LAKE -> {
                    if (i % 4 == 0 && low > d.y + LAKE_LEVEL) {
                        Kit.pillar(c, x, low + 1, z, Math.min(room - 3, 5 + r.below(9)), 1.2, Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, r.next());
                    } else if (i % 4 == 1) {
                        lantern(c, x, s[1], z, 2 + r.below(6));
                    }
                }
                case ICE -> {
                    if (i % 2 == 0) {
                        double h = r.in(3, 11), k = r.in(.6, 2);
                        Kit.carve(c, x - 3, low - 1, z - 3, x + 4, low + (int) h, z + 4, (qx, qy, qz) -> Math.hypot(qx - x - .5, qz - z - .5) - k * (1 - (qy - low) / h), (qx, qy, qz, in) -> in > k * .5 && k > 1.3 ? GLOW : BLUE);
                    }
                }
                default -> {
                }
            }
        }
        if (span(d, d.x, d.z, s) && s[1] - s[0] > 5) {
            int y = Math.max(s[0] + 1, d.kind == Kind.LAKE ? d.y + LAKE_LEVEL + 1 : -99);
            for (int j = -2; j <= 2; j++) {
                for (int i = -2; i <= 2; i++) {
                    if (Math.abs(i) + Math.abs(j) < 4) {
                        for (int h = -9; h < 0; h++) {
                            c.set(d.x + i, y + h, d.z + j, Kit.unit(d.seed, i, h, j) < .4 ? Kit.MOSS_BRICK : Kit.BRICK);
                        }
                        c.set(d.x + i, y, d.z + j, Canvas.AIR);
                    }
                }
            }
            Kit.chest(c, d.x, y, d.z, Direction.SOUTH, Relics.LOOT, d.seed);
            Kit.light(c, d.x + 2, y, d.z, true, 1);
            Kit.light(c, d.x - 2, y, d.z, true, 2);
        }
    }

    private static void lantern(Canvas c, int x, int roof, int z, int n) {
        for (int i = 1; i <= n; i++) {
            c.set(x, roof - i, z, i == n ? Kit.HANGING : Kit.CHAIN);
        }
    }
}
