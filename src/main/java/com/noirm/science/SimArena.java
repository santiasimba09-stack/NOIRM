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
 * Builds the simulator's arenas (docs/WAVE_SCIENCE.md) in the simulation dimension: a 49 × 49 floor of glowing grid
 * tiles inside walls of light, dressed by program. {@link Simulator.Arena#GRID} is bare; {@link Simulator.Arena#FOREST}
 * grows real trees on the grid; {@link Simulator.Arena#LAKE} sinks a pool for water walking; {@link Simulator.Arena#RUINS}
 * raises broken pillars and walls of data for cover. Each session clears what the last one left and builds afresh.
 */
public final class SimArena {
    /** Half the floor's width: the floor runs from −HALF to +HALF. */
    public static final int HALF = 24;
    /** How tall the walls of light stand. */
    public static final int WALL = 20;
    public static final int LAKE_RADIUS = 13;

    private SimArena() {}

    /** Where the player stands at the start (the south edge, facing north). */
    public static Vec3 playerSpot(BlockPos origin) {
        return new Vec3(origin.getX() + 0.5, origin.getY(), origin.getZ() + HALF - 5 + 0.5);
    }

    /** Where crew mate {@code i} stands at the start (beside the player). */
    public static Vec3 crewSpot(BlockPos origin, int i) {
        int side = i % 2 == 0 ? 1 : -1;
        return new Vec3(origin.getX() + 0.5 + side * (2 + i / 2 * 2), origin.getY(), origin.getZ() + HALF - 6 + 0.5);
    }

    /** Where copy {@code i} of {@code count} appears (the north edge, facing south). */
    public static Vec3 copySpot(BlockPos origin, int i, int count) {
        double x = (i - (count - 1) / 2.0) * 3.0;
        return new Vec3(origin.getX() + 0.5 + x, origin.getY(), origin.getZ() - HALF + 7 + 0.5);
    }

    /** Empties the arena's whole volume (only blocks that aren't air are touched). */
    public static void clear(ServerLevel level, BlockPos origin) {
        BlockState air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = -HALF - 2; x <= HALF + 2; x++) {
            for (int z = -HALF - 2; z <= HALF + 2; z++) {
                for (int y = -4; y <= WALL + 1; y++) {
                    p.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
                    if (!level.getBlockState(p).isAir()) {
                        level.setBlock(p, air, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                    }
                }
            }
        }
    }

    /** Clears and builds {@code arena} around {@code origin} (the floor is just below it). */
    public static void build(ServerLevel level, BlockPos origin, Simulator.Arena arena, RandomSource random) {
        clear(level, origin);
        BlockState grid = Science.SIM_GRID.get().defaultBlockState();
        BlockState wall = Science.SIM_WALL.get().defaultBlockState();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = -HALF - 1; x <= HALF + 1; x++) {
            for (int z = -HALF - 1; z <= HALF + 1; z++) {
                boolean edge = Math.abs(x) == HALF + 1 || Math.abs(z) == HALF + 1;
                p.set(origin.getX() + x, origin.getY() - 1, origin.getZ() + z);
                set(level, p, grid);
                if (edge) {
                    for (int y = 0; y < WALL; y++) {
                        p.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
                        set(level, p, wall);
                    }
                }
            }
        }
        // A lid of light over the arena, so nobody leaps out of the simulation.
        for (int x = -HALF; x <= HALF; x++) {
            for (int z = -HALF; z <= HALF; z++) {
                p.set(origin.getX() + x, origin.getY() + WALL, origin.getZ() + z);
                set(level, p, Blocks.BARRIER.defaultBlockState());
            }
        }
        switch (arena) {
            case FOREST -> forest(level, origin, random);
            case LAKE -> lake(level, origin, random);
            case RUINS -> ruins(level, origin, random);
            default -> { }
        }
    }

    private static void set(ServerLevel level, BlockPos pos, BlockState state) {
        level.setBlock(pos, state, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    /** True if (x, z) is too close to where the player, the crew or the copies start. */
    private static boolean nearSpawn(int x, int z) {
        return Math.abs(x) <= 7 && (Math.abs(z - (HALF - 5)) <= 3 || Math.abs(z + HALF - 7) <= 3);
    }

    private static void forest(ServerLevel level, BlockPos origin, RandomSource random) {
        BlockState leaves = Blocks.OAK_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        BlockState darkLeaves = Blocks.SPRUCE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        int placed = 0;
        for (int tries = 0; tries < 200 && placed < 18; tries++) {
            int x = random.nextInt(HALF * 2 - 5) - HALF + 3;
            int z = random.nextInt(HALF * 2 - 5) - HALF + 3;
            if (nearSpawn(x, z) || Math.abs(x) + Math.abs(z) < 4) {
                continue;
            }
            boolean spruce = random.nextFloat() < 0.4f;
            int height = 5 + random.nextInt(4);
            BlockState log = spruce ? Blocks.SPRUCE_LOG.defaultBlockState() : Blocks.OAK_LOG.defaultBlockState();
            for (int y = 0; y < height; y++) {
                p.set(origin.getX() + x, origin.getY() + y, origin.getZ() + z);
                set(level, p, log);
            }
            int radius = spruce ? 2 : 3;
            for (int dy = -2; dy <= 1; dy++) {
                int r = spruce ? Math.max(0, radius - (dy + 2) / 2) : (dy == 1 ? radius - 1 : radius);
                for (int dx = -r; dx <= r; dx++) {
                    for (int dz = -r; dz <= r; dz++) {
                        if (dx * dx + dz * dz > r * r + 1 || dx == 0 && dz == 0 && dy < 1) {
                            continue;
                        }
                        p.set(origin.getX() + x + dx, origin.getY() + height + dy, origin.getZ() + z + dz);
                        if (level.getBlockState(p).isAir()) {
                            set(level, p, spruce ? darkLeaves : leaves);
                        }
                    }
                }
            }
            placed++;
        }
        // Bushes and ferns between the trees.
        for (int i = 0; i < 40; i++) {
            int x = random.nextInt(HALF * 2 - 1) - HALF + 1;
            int z = random.nextInt(HALF * 2 - 1) - HALF + 1;
            if (nearSpawn(x, z)) {
                continue;
            }
            p.set(origin.getX() + x, origin.getY(), origin.getZ() + z);
            if (level.getBlockState(p).isAir()) {
                set(level, p, random.nextFloat() < 0.5f ? leaves : Blocks.MOSS_CARPET.defaultBlockState());
            }
        }
    }

    private static void lake(ServerLevel level, BlockPos origin, RandomSource random) {
        BlockState water = Blocks.WATER.defaultBlockState();
        BlockState grid = Science.SIM_GRID.get().defaultBlockState();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = -LAKE_RADIUS; x <= LAKE_RADIUS; x++) {
            for (int z = -LAKE_RADIUS; z <= LAKE_RADIUS; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d > LAKE_RADIUS + random.nextFloat() * 0.8f) {
                    continue;
                }
                int depth = d < LAKE_RADIUS - 3 ? 3 : 2;
                for (int y = 1; y <= depth; y++) {
                    p.set(origin.getX() + x, origin.getY() - y, origin.getZ() + z);
                    set(level, p, water);
                }
                p.set(origin.getX() + x, origin.getY() - depth - 1, origin.getZ() + z);
                set(level, p, grid);
            }
        }
        // A few stepping stones of data and lily pads.
        for (int i = 0; i < 10; i++) {
            int x = random.nextInt(LAKE_RADIUS * 2) - LAKE_RADIUS;
            int z = random.nextInt(LAKE_RADIUS * 2) - LAKE_RADIUS;
            p.set(origin.getX() + x, origin.getY() - 1, origin.getZ() + z);
            if (level.getBlockState(p).is(Blocks.WATER)) {
                BlockPos above = p.above();
                set(level, above, random.nextFloat() < 0.5f ? Blocks.LILY_PAD.defaultBlockState() : Blocks.AIR.defaultBlockState());
                if (random.nextFloat() < 0.4f) {
                    set(level, p, Science.SIM_CUBE.get().defaultBlockState());
                }
            }
        }
    }

    private static void ruins(ServerLevel level, BlockPos origin, RandomSource random) {
        BlockState cube = Science.SIM_CUBE.get().defaultBlockState();
        BlockState[] rubble = {Blocks.STONE_BRICKS.defaultBlockState(), Blocks.CRACKED_STONE_BRICKS.defaultBlockState(),
                Blocks.MOSSY_STONE_BRICKS.defaultBlockState(), cube};
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        // Pillars, some broken off.
        for (int i = 0; i < 14; i++) {
            int x = random.nextInt(HALF * 2 - 7) - HALF + 4;
            int z = random.nextInt(HALF * 2 - 7) - HALF + 4;
            if (nearSpawn(x, z)) {
                continue;
            }
            int height = 2 + random.nextInt(6);
            for (int dx = 0; dx < 2; dx++) {
                for (int dz = 0; dz < 2; dz++) {
                    int h = height - (random.nextFloat() < 0.3f ? random.nextInt(2) + 1 : 0);
                    for (int y = 0; y < h; y++) {
                        p.set(origin.getX() + x + dx, origin.getY() + y, origin.getZ() + z + dz);
                        set(level, p, random.nextFloat() < 0.75f ? cube : rubble[random.nextInt(3)]);
                    }
                }
            }
        }
        // Wall pieces with gaps.
        for (int i = 0; i < 8; i++) {
            int x = random.nextInt(HALF * 2 - 9) - HALF + 5;
            int z = random.nextInt(HALF * 2 - 9) - HALF + 5;
            boolean alongX = random.nextBoolean();
            int length = 4 + random.nextInt(5);
            for (int j = 0; j < length; j++) {
                int wx = alongX ? x + j : x, wz = alongX ? z : z + j;
                if (nearSpawn(wx, wz) || Math.abs(wx) > HALF - 1 || Math.abs(wz) > HALF - 1 || random.nextFloat() < 0.2f) {
                    continue;
                }
                int h = 1 + random.nextInt(3);
                for (int y = 0; y < h; y++) {
                    p.set(origin.getX() + wx, origin.getY() + y, origin.getZ() + wz);
                    set(level, p, rubble[random.nextInt(rubble.length)]);
                }
            }
        }
        // Rubble.
        for (int i = 0; i < 30; i++) {
            int x = random.nextInt(HALF * 2 - 1) - HALF + 1;
            int z = random.nextInt(HALF * 2 - 1) - HALF + 1;
            if (nearSpawn(x, z)) {
                continue;
            }
            p.set(origin.getX() + x, origin.getY(), origin.getZ() + z);
            if (level.getBlockState(p).isAir()) {
                set(level, p, random.nextFloat() < 0.5f ? Blocks.COBBLESTONE_SLAB.defaultBlockState() : rubble[random.nextInt(rubble.length)]);
            }
        }
    }
}
