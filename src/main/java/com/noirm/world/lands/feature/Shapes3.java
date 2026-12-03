package com.noirm.world.lands.feature;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;

/** Small helpers the land features share. */
final class Shapes3 {
    private Shapes3() {}

    /** Whether a feature may put a block here (air, plants, leaves, snow: never other solid blocks or water). */
    static boolean free(WorldGenLevel level, BlockPos pos) {
        BlockState s = level.getBlockState(pos);
        return s.isAir() || (s.getFluidState().isEmpty() && (s.canBeReplaced() || s.is(BlockTags.LEAVES) || s.is(BlockTags.FLOWERS)));
    }

    /** Puts a block if the spot is free (or always, when {@code force}). */
    static void put(WorldGenLevel level, BlockPos pos, BlockState state, boolean force) {
        if (force || free(level, pos)) {
            level.setBlock(pos, state, 2);
        }
    }

    /** Whether there's solid natural ground under (x, y, z). */
    static boolean onGround(WorldGenLevel level, BlockPos pos) {
        BlockState below = level.getBlockState(pos.below());
        return below.isSolidRender(level, pos.below()) && !below.is(BlockTags.LOGS) && !below.is(BlockTags.LEAVES);
    }

    /**
     * Moves an origin toward the middle of its chunk so a shape reaching {@code reach} blocks out stays
     * within the chunks a feature may write (its own and the ring around it), then drops it onto the ground.
     */
    static BlockPos fit(WorldGenLevel level, BlockPos origin, int reach) {
        int lo = reach - 16, hi = 31 - reach;
        int lx = origin.getX() & 15, lz = origin.getZ() & 15;
        if (lo <= lx && lx <= hi && lo <= lz && lz <= hi) {
            return origin;
        }
        if (lo > hi) {
            lx = lz = 8;
        } else {
            lx = Math.max(lo, Math.min(hi, lx));
            lz = Math.max(lo, Math.min(hi, lz));
        }
        int x = (origin.getX() & ~15) + lx, z = (origin.getZ() & ~15) + lz;
        return new BlockPos(x, level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG, x, z), z);
    }

    /** The first free block above the ground (or the sea bed) at (x, z). */
    static int ground(WorldGenLevel level, int x, int z) {
        return level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.OCEAN_FLOOR_WG, x, z);
    }

    /** Natural rock and soil a path or vein may cut through (never logs, planks or other builds). */
    static boolean natural(BlockState s) {
        return s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(BlockTags.TERRACOTTA)
                || s.is(net.minecraft.world.level.block.Blocks.GRAVEL) || s.is(net.minecraft.world.level.block.Blocks.SANDSTONE)
                || s.is(net.minecraft.world.level.block.Blocks.RED_SANDSTONE) || s.is(net.minecraft.world.level.block.Blocks.SNOW_BLOCK)
                || s.is(net.minecraft.world.level.block.Blocks.SNOW) || s.is(net.minecraft.world.level.block.Blocks.CALCITE)
                || s.is(net.minecraft.world.level.block.Blocks.COARSE_DIRT) || s.is(net.minecraft.world.level.block.Blocks.POWDER_SNOW);
    }

    static long hash(int x, int y, int z) {
        long h = x * 3129871L ^ z * 116129781L ^ y;
        h = h * h * 42317861L + h * 11L;
        return h >> 16;
    }
}
