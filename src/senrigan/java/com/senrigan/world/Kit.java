package com.senrigan.world;

import com.senrigan.atlas.Rand;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/** Pieces that old places are put together from: ruined houses, towers, gates, stone lanterns, chests, and carving in the round. */
final class Kit {
    private Kit() {}

    /** Below 0 inside a solid. */
    interface Solid {
        double at(double x, double y, double z);
    }

    interface Stone {
        BlockState at(int x, int y, int z, double depth);
    }

    static BlockState b(Block x) {
        return x.defaultBlockState();
    }

    static final BlockState STONE = b(Blocks.STONE), ANDESITE = b(Blocks.ANDESITE), COBBLE = b(Blocks.COBBLESTONE), MOSSY = b(Blocks.MOSSY_COBBLESTONE), TUFF = b(Blocks.TUFF),
            DEEP = b(Blocks.DEEPSLATE), BRICK = b(Blocks.STONE_BRICKS), MOSS_BRICK = b(Blocks.MOSSY_STONE_BRICKS), CRACKED = b(Blocks.CRACKED_STONE_BRICKS), MOSS = b(Blocks.MOSS_BLOCK),
            CARPET = b(Blocks.MOSS_CARPET), GRAVEL = b(Blocks.GRAVEL), COARSE = b(Blocks.COARSE_DIRT), LANTERN = b(Blocks.LANTERN), SOUL = b(Blocks.SOUL_LANTERN),
            HANGING = LANTERN.setValue(LanternBlock.HANGING, true), WEB = b(Blocks.COBWEB), RED = b(Blocks.RED_TERRACOTTA), BLACK = b(Blocks.BLACKSTONE), CHAIN = b(Blocks.CHAIN);

    static double unit(long seed, int x, int y, int z) {
        return Rand.unit(Rand.hash(seed, x * 31L + y * 7919L, z, 11));
    }

    /** Cuts a solid out of a box of space, only where this chunk lies. */
    static void carve(Canvas c, double ax, int ay, double az, double bx, int by, double bz, Solid s, Stone of) {
        int x0 = Math.max(c.x0, f(ax)), x1 = Math.min(c.x1, f(bx)), z0 = Math.max(c.z0, f(az)), z1 = Math.min(c.z1, f(bz));
        for (int z = z0; z <= z1; z++) {
            for (int x = x0; x <= x1; x++) {
                for (int y = ay; y <= by; y++) {
                    double d = s.at(x + .5, y + .5, z + .5);
                    if (d < 0) {
                        BlockState b = of.at(x, y, z, -d);
                        if (b != null) {
                            c.set(x, y, z, b);
                        }
                    } else if (d > 6) {
                        y += (int) d - 4; // nothing near
                    }
                }
            }
        }
    }

    static int f(double v) {
        return (int) Math.floor(v);
    }

    static double ball(double x, double y, double z, double cx, double cy, double cz, double rx, double ry, double rz) {
        double a = (x - cx) / rx, b = (y - cy) / ry, d = (z - cz) / rz, k = Math.sqrt(a * a + b * b + d * d);
        return (k - 1) * Math.min(rx, Math.min(ry, rz));
    }

    /** A limb from one point to another, {@code r0} to {@code r1} thick. */
    static double rod(double x, double y, double z, double ax, double ay, double az, double bx, double by, double bz, double r0, double r1) {
        double dx = bx - ax, dy = by - ay, dz = bz - az, t = Math.max(0, Math.min(1, ((x - ax) * dx + (y - ay) * dy + (z - az) * dz) / (dx * dx + dy * dy + dz * dz)));
        double ex = x - ax - dx * t, ey = y - ay - dy * t, ez = z - az - dz * t;
        return Math.sqrt(ex * ex + ey * ey + ez * ez) - r0 - (r1 - r0) * t;
    }

    static double box(double x, double y, double z, double cx, double cy, double cz, double hx, double hy, double hz) {
        double a = Math.abs(x - cx) - hx, b = Math.abs(y - cy) - hy, d = Math.abs(z - cz) - hz;
        double out = Math.sqrt(sq(Math.max(a, 0)) + sq(Math.max(b, 0)) + sq(Math.max(d, 0)));
        return out + Math.min(0, Math.max(a, Math.max(b, d)));
    }

    static double sq(double v) {
        return v * v;
    }

    /** Joins two solids with a soft seam {@code k} wide. */
    static double melt(double a, double b, double k) {
        double h = Math.max(k - Math.abs(a - b), 0) / k;
        return Math.min(a, b) - h * h * k * .25;
    }

    // ================================================================ blocks with something in them

    static void chest(Canvas c, int x, int y, int z, Direction to, String table, long seed) {
        if (!c.holds(x, y, z)) {
            return;
        }
        c.set(x, y, z, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, to));
        CompoundTag t = new CompoundTag();
        t.putString("id", "minecraft:chest");
        t.putInt("x", x);
        t.putInt("y", y);
        t.putInt("z", z);
        t.putString("LootTable", table);
        t.putLong("LootTableSeed", seed | 1);
        if (c.chunk != null) {
            c.chunk.setBlockEntityNbt(t);
        }
    }

    /** A banner, a sign or anything else whose data is only its default. */
    static void plain(Canvas c, int x, int y, int z, BlockState s) {
        if (c.holds(x, y, z)) {
            c.set(x, y, z, s);
            CompoundTag t = new CompoundTag();
            t.putString("id", "DUMMY");
            t.putInt("x", x);
            t.putInt("y", y);
            t.putInt("z", z);
            if (c.chunk != null) {
                c.chunk.setBlockEntityNbt(t);
            }
        }
    }

    // ================================================================ old buildings

    /** What a ruin is made of. */
    record Look(Block wall, Block old, Block post, Block roof, Block floor) {}

    static final Look GREY = new Look(Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.DARK_OAK_LOG, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.COBBLESTONE),
            GREEN = new Look(Blocks.STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.STRIPPED_SPRUCE_LOG, Blocks.DARK_PRISMARINE_STAIRS, Blocks.MOSSY_COBBLESTONE),
            SAND = new Look(Blocks.CUT_SANDSTONE, Blocks.SMOOTH_SANDSTONE, Blocks.STRIPPED_ACACIA_LOG, Blocks.SANDSTONE_STAIRS, Blocks.SANDSTONE),
            CLAY = new Look(Blocks.WHITE_TERRACOTTA, Blocks.LIGHT_GRAY_TERRACOTTA, Blocks.STRIPPED_DARK_OAK_LOG, Blocks.SPRUCE_STAIRS, Blocks.PACKED_MUD),
            DARK = new Look(Blocks.DEEPSLATE_BRICKS, Blocks.CRACKED_DEEPSLATE_BRICKS, Blocks.SPRUCE_LOG, Blocks.DEEPSLATE_TILE_STAIRS, Blocks.COBBLED_DEEPSLATE),
            RED_LOOK = new Look(Blocks.WHITE_TERRACOTTA, Blocks.CALCITE, Blocks.STRIPPED_MANGROVE_LOG, Blocks.RED_NETHER_BRICK_STAIRS, Blocks.POLISHED_ANDESITE);

    /** A house with half its walls and little of its roof left. {@code whole} from 0 (footings) to 1 (nearly standing). */
    static void house(Canvas c, int x, int y, int z, int hw, int hd, int high, double whole, Look k, long seed, String loot) {
        if (!c.touches(x - hw - 2, z - hd - 2, x + hw + 3, z + hd + 3)) {
            return;
        }
        Rand r = new Rand(seed);
        double cut = r.in(0, 6.28), cx = Math.cos(cut), cz = Math.sin(cut);
        int door = r.below(4);
        for (int j = -hd; j <= hd; j++) {
            for (int i = -hw; i <= hw; i++) {
                boolean wall = Math.abs(i) == hw || Math.abs(j) == hd, corner = Math.abs(i) == hw && Math.abs(j) == hd;
                double n = unit(seed, x + i, 0, z + j), side = (i * cx / hw + j * cz / hd) * .5;
                double up = high * Math.max(0, Math.min(1, whole + side + .35 * (n - .5)));
                if (corner) {
                    up = Math.max(up, high * whole * .9);
                }
                for (int h = -4; h < 0; h++) {
                    c.set(x + i, y + h, z + j, b(n < .5 ? k.floor : Blocks.COBBLESTONE));
                }
                for (int h = 0; h <= high + 1; h++) {
                    boolean gap = door == 0 && j == -hd && Math.abs(i) < 1 || door == 1 && j == hd && Math.abs(i) < 1 || door == 2 && i == -hw && Math.abs(j) < 1 || door == 3 && i == hw && Math.abs(j) < 1;
                    boolean window = h == 2 && !corner && (Math.abs(i) == hw ? Math.floorMod(j, 3) == 0 : Math.floorMod(i, 3) == 0);
                    if (wall && h < up && !(gap && h < 3) && !(window && h < up)) {
                        boolean post = corner || !gap && (Math.abs(i) == hw ? Math.floorMod(j, 4) == 2 : Math.floorMod(i, 4) == 2);
                        c.set(x + i, y + h, z + j, post ? b(k.post) : unit(seed, x + i, h, z + j) < .3 ? b(k.old) : b(k.wall));
                    } else if (h < high) {
                        c.set(x + i, y + h, z + j, Canvas.AIR);
                    }
                }
                double left = whole + side - .28 + .3 * n;
                if (left > .55) { // what remains of the roof, climbing to the middle
                    int over = Math.min(hw - Math.abs(i), hd - Math.abs(j)), ry = y + high + Math.min(over, 4);
                    Direction to = hw - Math.abs(i) < hd - Math.abs(j) ? i > 0 ? Direction.WEST : Direction.EAST : j > 0 ? Direction.NORTH : Direction.SOUTH;
                    c.set(x + i, ry, z + j, b(k.roof).setValue(StairBlock.FACING, to).setValue(StairBlock.HALF, Half.BOTTOM));
                } else if (!wall && n < .16) {
                    c.set(x + i, y, z + j, n < .05 ? WEB : n < .1 ? b(k.old) : b(k.post));
                }
            }
        }
        if (loot != null) {
            chest(c, x + (hw - 1) * (r.chance(.5) ? 1 : -1), y, z + (hd - 1) * (r.chance(.5) ? 1 : -1), Direction.from2DDataValue(r.below(4)), loot, r.next());
        }
    }

    /** A round tower broken off at the top. */
    static void tower(Canvas c, int x, int y, int z, double rad, int high, Look k, long seed, String loot) {
        int m = (int) Math.ceil(rad) + 1;
        if (!c.touches(x - m, z - m, x + m + 1, z + m + 1)) {
            return;
        }
        double lean = Rand.unit(seed) * 6.28;
        for (int j = -m; j <= m; j++) {
            for (int i = -m; i <= m; i++) {
                double d = Math.hypot(i, j);
                if (d > rad + .3) {
                    continue;
                }
                double a = Math.atan2(j, i), up = high * (.72 + .28 * Math.cos(a - lean)) + 3 * unit(seed, x + i, 1, z + j);
                boolean wall = d > rad - 1.3;
                for (int h = -5; h < high + 4; h++) {
                    double u = unit(seed, x + i, h, z + j);
                    if (h < 0) {
                        c.set(x + i, y + h, z + j, b(k.floor));
                    } else if (wall && h < up) {
                        boolean door = h < 4 && Math.abs(Math.atan2(Math.sin(a - lean), Math.cos(a - lean))) < 1.3 / rad, window = h % 8 == 5 && Math.floorMod((int) Math.round(a * 4 / 3.1416), 2) == 0 && Math.abs(Math.sin(a * 2)) < .35;
                        if (!door && !window) {
                            c.set(x + i, y + h, z + j, h % 9 == 8 ? b(k.post) : u < .3 ? b(k.old) : b(k.wall));
                        } else {
                            c.set(x + i, y + h, z + j, Canvas.AIR);
                        }
                    } else if (!wall && h < up) {
                        boolean floor = h % 9 == 8 && u < .75;
                        // a stair winding up the inside
                        double turn = Math.floorMod((int) ((a + 3.1416) / 6.2832 * 9), 9);
                        boolean step = d > rad - 3 && h % 9 == (int) turn && u < .9;
                        c.set(x + i, y + h, z + j, step ? b(k.floor) : floor && !(d > rad - 3) ? b(Blocks.SPRUCE_PLANKS) : Canvas.AIR);
                    }
                }
            }
        }
        if (loot != null) {
            chest(c, x, y, z, Direction.from2DDataValue((int) (seed & 3)), loot, seed);
        }
    }

    /** A gate of two leaning posts and two beams; {@code broken} takes a corner off it. Runs along x, or along z when {@code turned}. */
    static void torii(Canvas c, int x, int y, int z, int half, int high, boolean turned, boolean broken, Block red, long seed) {
        if (!c.touches(x - half - 5, z - half - 5, x + half + 5, z + half + 5)) {
            return;
        }
        int thick = high > 16 ? 1 : 0;
        for (int side = -1; side <= 1; side += 2) {
            for (int h = -4; h < high; h++) {
                if (broken && side > 0 && h > high * .55 + 3 * unit(seed, h, 0, 0)) {
                    break;
                }
                for (int i = -thick; i <= thick; i++) {
                    for (int j = -thick; j <= thick; j++) {
                        int along = side * half + i;
                        c.set(x + (turned ? j : along), y + h, z + (turned ? along : j), h < 1 ? b(Blocks.BLACKSTONE) : b(red));
                    }
                }
            }
        }
        for (int i = -half - 3; i <= half + 3; i++) {
            if (broken && i > half * .1 + 2 * unit(seed, i, 1, 0)) {
                break;
            }
            int lift = Math.abs(i) > half + 1 ? 1 : 0;
            for (int j = -thick; j <= thick; j++) {
                int wx = x + (turned ? j : i), wz = z + (turned ? i : j);
                c.set(wx, y + high + lift, wz, b(red));
                c.set(wx, y + high + 1 + lift, wz, b(Blocks.POLISHED_BLACKSTONE_SLAB).setValue(SlabBlock.TYPE, SlabType.BOTTOM));
                if (Math.abs(i) <= half + 1) {
                    c.set(wx, y + high - 3 - thick, wz, b(red));
                }
            }
        }
    }

    /** A stone lantern as tall as a person. */
    static void light(Canvas c, int x, int y, int z, boolean lit, long seed) {
        if (!c.holds(x, y, z)) {
            return;
        }
        boolean moss = (seed & 1) == 0;
        c.set(x, y - 1, z, moss ? MOSS_BRICK : BRICK);
        c.set(x, y, z, b(moss ? Blocks.MOSSY_COBBLESTONE_WALL : Blocks.COBBLESTONE_WALL));
        c.set(x, y + 1, z, lit ? LANTERN : b(Blocks.COBBLESTONE_WALL));
        c.set(x, y + 2, z, b(moss ? Blocks.MOSSY_STONE_BRICK_SLAB : Blocks.STONE_BRICK_SLAB));
    }

    /** A pillar, whole or broken. */
    static void pillar(Canvas c, int x, int y, int z, int high, double rad, Block of, Block old, long seed) {
        int m = (int) Math.ceil(rad);
        for (int j = -m; j <= m; j++) {
            for (int i = -m; i <= m; i++) {
                double d = Math.hypot(i, j);
                for (int h = -3; h < high; h++) {
                    double r = h < 1 || h == high - 1 ? rad + .7 : rad;
                    if (d <= r && h < high - 2 * unit(seed, i, 0, j)) {
                        c.set(x + i, y + h, z + j, b(unit(seed, x + i, h, z + j) < .3 ? old : of));
                    }
                }
            }
        }
    }

    /** Worn grey stone: bands of colour, moss where rain sits. */
    static BlockState worn(long seed, int x, int y, int z, boolean top, double green) {
        double u = unit(seed, x, y, z), n = Shapes.grain(x + y * .4, z - y * .3, 11);
        if (top && u < green) {
            return u < green * .5 ? MOSS : MOSSY;
        }
        return n > .3 ? u < .7 ? ANDESITE : STONE : n < -.35 ? u < .75 ? TUFF : COBBLE : u < .08 ? COBBLE : STONE;
    }
}
