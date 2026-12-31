package com.noirm.science;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The places of a dream (0.66.0), built in the simulation dimension for each fight and cleared by the next: {@link Simulator.Arena#FIELD} long grass and white flowers,
 * {@link Simulator.Arena#FOREST} tall dark trees far apart, {@link Simulator.Arena#LAKE} a wide pool that holds the moon, {@link Simulator.Arena#RUINS} what is left of a
 * temple. The ground runs on past where anybody can go and rises into low hills, so the mist hides its end.
 */
public final class SimArena {
    /** Half the width of where they can go: −HALF to +HALF. */
    public static final int HALF = 24;
    /** How high they can go. */
    public static final int WALL = 24;
    /** How far the ground runs on after that. */
    public static final int BEYOND = 18;
    public static final int LAKE_RADIUS = 16;

    private SimArena() {}

    /** Where the dreamer stands at first (the south, facing the moon). */
    public static Vec3 playerSpot(BlockPos origin) {
        return new Vec3(origin.getX() + 0.5, origin.getY(), origin.getZ() + HALF - 10 + 0.5);
    }

    /** Where crew mate {@code i} stands (beside them). */
    public static Vec3 crewSpot(BlockPos origin, int i) {
        int side = i % 2 == 0 ? 1 : -1;
        return new Vec3(origin.getX() + 0.5 + side * (2 + i / 2 * 2), origin.getY(), origin.getZ() + HALF - 11 + 0.5);
    }

    /** Where the remembered stand: across from them, the moon behind. */
    public static Vec3 copySpot(BlockPos origin, int i, int count) {
        double x = (i - (count - 1) / 2.0) * 3.0;
        return new Vec3(origin.getX() + 0.5 + x, origin.getY(), origin.getZ() - 4 + 0.5);
    }

    /** Empties the whole place (only blocks that aren't air are touched). */
    public static void clear(ServerLevel level, BlockPos origin) {
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int out = HALF + BEYOND;
        for (int x = -out; x <= out; x++) {
            for (int z = -out; z <= out; z++) {
                for (int y = -5; y <= WALL + 1; y++) {
                    p.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
                    if (!level.getBlockState(p).isAir()) {
                        level.setBlock(p, air, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    }
                }
            }
        }
    }

    /** Clears and builds {@code arena} around {@code origin} (the ground is just below it). */
    public static void build(ServerLevel level, BlockPos origin, Simulator.Arena arena, RandomSource random) {
        clear(level, origin);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int out = HALF + BEYOND;
        double a = random.nextDouble() * 6, b = random.nextDouble() * 6;
        BlockState barrier = Blocks.BARRIER.defaultBlockState();
        for (int x = -out; x <= out; x++) {
            for (int z = -out; z <= out; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > out) {
                    continue; // round: no corners in the mist
                }
                int far = Math.max(Math.abs(x), Math.abs(z)) - HALF;
                double rise = Math.max(0, far - 1) * (0.22 + 0.13 * Math.sin(x * 0.17 + a) + 0.13 * Math.cos(z * 0.15 + b));
                int top = (int) Math.round(rise);
                for (int y = far > 0 ? Math.max(-1, top - 3) : -2; y < top; y++) {
                    p.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
                    set(level, p, y == top - 1 ? ground(arena, random, x, z) : Blocks.DIRT.defaultBlockState());
                }
                p.set(origin.getX() + x, origin.getY() + top, origin.getZ() + z);
                if (top > 0 || !nearSpawn(x, z)) {
                    grown(level, p, arena, random);
                }
                if (far > 1 && arena != Simulator.Arena.LAKE && random.nextInt(arena == Simulator.Arena.FOREST ? 26 : 90) == 0) {
                    tree(level, p.immutable(), random, false);
                }
                if (far == 1) {
                    for (int y = Math.max(0, top); y < WALL; y++) {
                        p.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
                        if (level.getBlockState(p).isAir()) {
                            set(level, p, barrier);
                        }
                    }
                }
                if (far <= 0) {
                    p.set(origin.getX() + x, origin.getY() + WALL, origin.getZ() + z);
                    set(level, p, barrier);
                }
            }
        }
        switch (arena) {
            case FOREST -> forest(level, origin, random);
            case LAKE -> lake(level, origin, random);
            case RUINS -> ruins(level, origin, random);
            default -> field(level, origin, random);
        }
    }

    private static BlockState ground(Simulator.Arena arena, RandomSource random, int x, int z) {
        float r = random.nextFloat();
        return (switch (arena) {
            case FOREST -> r < 0.55f ? Blocks.PODZOL : r < 0.8f ? Blocks.MOSS_BLOCK : Blocks.GRASS_BLOCK;
            case RUINS -> r < 0.3f ? Blocks.GRASS_BLOCK : r < 0.55f ? Blocks.COARSE_DIRT : r < 0.75f ? Blocks.GRAVEL : r < 0.9f ? Blocks.MOSSY_COBBLESTONE : Blocks.STONE_BRICKS;
            default -> r < 0.94f ? Blocks.GRASS_BLOCK : Blocks.MOSS_BLOCK;
        }).defaultBlockState();
    }

    /** What stands on the ground: waves of grass, a flower now and then. */
    private static void grown(ServerLevel level, BlockPos.MutableBlockPos at, Simulator.Arena arena, RandomSource random) {
        double wave = Math.sin(at.getX() * 0.31) + Math.cos(at.getZ() * 0.27 + at.getX() * 0.11);
        float thick = arena == Simulator.Arena.FIELD ? 0.55f + 0.25f * (float) wave : arena == Simulator.Arena.FOREST ? 0.22f : 0.14f;
        if (random.nextFloat() > thick) {
            if (random.nextInt(arena == Simulator.Arena.FIELD ? 9 : 40) == 0) {
                set(level, at, (random.nextInt(3) == 0 ? Blocks.AZURE_BLUET : Blocks.LILY_OF_THE_VALLEY).defaultBlockState());
            }
            return;
        }
        if (arena == Simulator.Arena.FIELD && wave > 0.6 && random.nextInt(3) == 0) {
            set(level, at, Blocks.TALL_GRASS.defaultBlockState());
            set(level, at.above(), Blocks.TALL_GRASS.defaultBlockState().setValue(net.minecraft.world.level.block.DoublePlantBlock.HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER));
        } else {
            set(level, at, (arena == Simulator.Arena.FOREST ? Blocks.FERN : Blocks.GRASS).defaultBlockState());
        }
    }

    private static void set(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    /** Too close to where somebody starts, or between them. */
    private static boolean nearSpawn(int x, int z) {
        return Math.abs(x) <= 6 && z >= -8 && z <= HALF - 6;
    }

    /** A dead cherry tree a little to the side, still in bloom. */
    private static void field(ServerLevel level, BlockPos origin, RandomSource random) {
        cherry(level, origin.offset(random.nextBoolean() ? 11 : -11, 0, -12 + random.nextInt(5)), random);
        cherry(level, origin.offset(random.nextBoolean() ? 17 : -17, 0, 6 + random.nextInt(8)), random);
    }

    private static void cherry(ServerLevel level, BlockPos foot, RandomSource random) {
        BlockState log = Blocks.CHERRY_LOG.defaultBlockState(), leaves = Blocks.CHERRY_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        double lean = random.nextDouble() * Math.PI * 2;
        for (int arm = 0; arm < 3; arm++) {
            double way = lean + arm * 2.1, x = 0, z = 0;
            int tall = 6 + random.nextInt(3);
            for (int y = 0; y < tall; y++) {
                if (y > 2) {
                    x += Math.cos(way) * 0.8;
                    z += Math.sin(way) * 0.8;
                }
                set(level, foot.offset((int) Math.round(x), y, (int) Math.round(z)), log);
            }
            BlockPos crown = foot.offset((int) Math.round(x), tall, (int) Math.round(z));
            for (BlockPos q : BlockPos.betweenClosed(crown.offset(-3, -1, -3), crown.offset(3, 1, 3))) {
                double d = Math.sqrt(q.distSqr(crown)) + (q.getY() - crown.getY()) * 0.4;
                if (d < 2.6 + random.nextDouble() * 0.8 && level.getBlockState(q).isAir()) {
                    set(level, q, leaves);
                }
            }
        }
        for (int i = 0; i < 26; i++) {
            BlockPos q = foot.offset(random.nextInt(11) - 5, 0, random.nextInt(11) - 5);
            if ((level.getBlockState(q).isAir() || level.getBlockState(q).is(Blocks.GRASS)) && !level.getBlockState(q.below()).isAir()) {
                set(level, q, Blocks.PINK_PETALS.defaultBlockState().setValue(net.minecraft.world.level.block.PinkPetalsBlock.AMOUNT, 1 + random.nextInt(4)));
            }
        }
    }

    /** A straight dark trunk, bare for a long way up. */
    private static void tree(ServerLevel level, BlockPos foot, RandomSource random, boolean thick) {
        int tall = 13 + random.nextInt(7);
        BlockState log = Blocks.DARK_OAK_LOG.defaultBlockState(), leaves = Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        for (int y = -1; y < tall; y++) {
            for (int k = 0; k < (thick && y < tall - 3 ? 4 : 1); k++) {
                set(level, foot.offset(k % 2, y, k / 2), log);
            }
        }
        for (int y = tall / 2 + 1; y <= tall + 2; y++) {
            int r = y > tall ? 1 : 1 + (tall + 2 - y) % 3;
            for (int dx = -r; dx <= r; dx++) {
                for (int dz = -r; dz <= r; dz++) {
                    BlockPos q = foot.offset(dx, y, dz);
                    if (dx * dx + dz * dz <= r * r + random.nextInt(2) && y + foot.getY() < level.getMaxBuildHeight() && level.getBlockState(q).isAir()) {
                        set(level, q, leaves);
                    }
                }
            }
        }
    }

    private static void forest(ServerLevel level, BlockPos origin, RandomSource random) {
        int placed = 0;
        for (int tries = 0; tries < 200 && placed < 22; tries++) {
            int x = random.nextInt(HALF * 2 - 3) - HALF + 2, z = random.nextInt(HALF * 2 - 3) - HALF + 2;
            BlockPos foot = origin.offset(x, 0, z);
            if (nearSpawn(x, z) || BlockPos.betweenClosedStream(foot.offset(-3, 1, -3), foot.offset(4, 1, 4)).anyMatch(q -> !level.getBlockState(q).isAir())) {
                continue;
            }
            tree(level, foot, random, random.nextInt(3) == 0);
            placed++;
        }
        for (int i = 0; i < 7; i++) { // one that fell, long ago
            set(level, origin.offset(-14 + i, 0, 9), (i % 3 == 2 ? Blocks.MOSS_BLOCK : Blocks.DARK_OAK_LOG).defaultBlockState());
        }
    }

    private static void lake(ServerLevel level, BlockPos origin, RandomSource random) {
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        double a = random.nextDouble() * 6;
        for (int x = -HALF; x <= HALF; x++) {
            for (int z = -HALF; z <= HALF; z++) {
                double d = Math.sqrt(x * x + (z + 3) * (z + 3)), way = Math.atan2(z, x);
                double edge = LAKE_RADIUS + Math.sin(way * 3 + a) * 1.6 + Math.sin(way * 7 + a) * 0.7;
                if (d > edge) {
                    continue;
                }
                p.set(origin.getX() + x, origin.getY(), origin.getZ() + z);
                set(level, p, Blocks.AIR.defaultBlockState());
                int depth = d < edge - 4 ? 3 : d < edge - 1.5 ? 2 : 1;
                for (int y = 1; y <= depth + 1; y++) {
                    p.set(origin.getX() + x, origin.getY() - y, origin.getZ() + z);
                    set(level, p, (y <= depth ? Blocks.WATER : random.nextInt(3) == 0 ? Blocks.CLAY : Blocks.DEEPSLATE).defaultBlockState());
                }
                if (depth > 1 && !nearSpawn(x, z) && random.nextInt(24) == 0) {
                    p.set(origin.getX() + x, origin.getY(), origin.getZ() + z);
                    set(level, p, Blocks.LILY_PAD.defaultBlockState());
                }
            }
        }
        for (int i = 0; i < 7; i++) { // a few stones to stand on
            int x = random.nextInt(LAKE_RADIUS * 2 - 6) - LAKE_RADIUS + 3, z = random.nextInt(LAKE_RADIUS * 2 - 8) - LAKE_RADIUS;
            for (int y = 1; y <= 4; y++) {
                set(level, origin.offset(x, -y, z), Blocks.DEEPSLATE.defaultBlockState());
            }
            set(level, origin.offset(x, 0, z), Blocks.AIR.defaultBlockState());
        }
        for (int i = 0; i < 2; i++) { // under the copies and the dreamer: firm ground
            cherry(level, origin.offset(i == 0 ? -20 : 20, 0, 16 - i * 9), random);
        }
    }

    private static void ruins(ServerLevel level, BlockPos origin, RandomSource random) {
        Block[] old = {Blocks.STONE_BRICKS, Blocks.CRACKED_STONE_BRICKS, Blocks.MOSSY_STONE_BRICKS, Blocks.STONE_BRICKS};
        // two rows of columns that led to the moon
        for (int row = 0; row < 6; row++) {
            for (int side = -1; side <= 1; side += 2) {
                int x = side * 9, z = 15 - row * 7, tall = row == 5 ? 10 : 2 + random.nextInt(8);
                for (int dx = 0; dx < 2; dx++) {
                    for (int dz = 0; dz < 2; dz++) {
                        int h = row == 5 ? tall : tall - random.nextInt(3);
                        for (int y = 0; y < h; y++) {
                            set(level, origin.offset(x + dx, y, z + dz), old[random.nextInt(4)].defaultBlockState());
                        }
                    }
                }
                if (tall < 7) { // the rest of it lies beside
                    for (int k = 0; k < 8 - tall; k++) {
                        set(level, origin.offset(x + side * (3 + k), 0, z + (k > 3 ? 1 : 0)), old[random.nextInt(4)].defaultBlockState());
                    }
                }
            }
        }
        for (int x = -11; x <= 12; x++) { // the beam that still lies across the last two
            for (int y = 10; y < 12; y++) {
                if (y == 10 || Math.abs(x) > 1 && random.nextInt(6) > 0) {
                    set(level, origin.offset(x, y, -20), (y == 10 ? Blocks.POLISHED_DEEPSLATE : old[random.nextInt(4)]).defaultBlockState());
                }
            }
        }
        for (int side = -1; side <= 1; side += 2) { // two lanterns nobody lit
            set(level, origin.offset(side * 5, 0, -12), Blocks.COBBLED_DEEPSLATE_WALL.defaultBlockState());
            set(level, origin.offset(side * 5, 1, -12), Blocks.SOUL_LANTERN.defaultBlockState());
        }
        // low walls and rubble
        for (int i = 0; i < 9; i++) {
            int x = random.nextInt(HALF * 2 - 9) - HALF + 5, z = random.nextInt(HALF * 2 - 9) - HALF + 5, length = 4 + random.nextInt(5);
            boolean along = random.nextBoolean();
            for (int j = 0; j < length; j++) {
                int wx = along ? x + j : x, wz = along ? z : z + j;
                if (nearSpawn(wx, wz) || Math.abs(wx) > HALF - 1 || Math.abs(wz) > HALF - 1 || random.nextInt(5) == 0) {
                    continue;
                }
                int h = 1 + random.nextInt(3);
                for (int y = 0; y < h; y++) {
                    set(level, origin.offset(wx, y, wz), old[random.nextInt(4)].defaultBlockState());
                }
            }
        }
        for (int i = 0; i < 40; i++) {
            int x = random.nextInt(HALF * 2 - 1) - HALF + 1, z = random.nextInt(HALF * 2 - 1) - HALF + 1;
            BlockPos q = origin.offset(x, 0, z);
            if (!nearSpawn(x, z) && level.getBlockState(q).isAir()) {
                set(level, q, (random.nextBoolean() ? Blocks.COBBLESTONE_SLAB : Blocks.STONE_BRICK_SLAB).defaultBlockState());
            }
        }
    }
}
