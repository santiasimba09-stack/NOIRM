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

    static long hash(int x, int y, int z) {
        long h = x * 3129871L ^ z * 116129781L ^ y;
        h = h * h * 42317861L + h * 11L;
        return h >> 16;
    }
}
