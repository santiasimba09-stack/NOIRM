package com.noirm.client;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The ground under the trees, as a client sees it. The server sends only the tops of things (MOTION_BLOCKING): on a client the height
 * "without leaves" is always the bottom of the world, so never ask for that one here.
 */
public final class Underfoot {
    private Underfoot() {}

    /** The height somebody stands at in this column. */
    public static int height(Level level, int x, int z) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z) - 1, z);
        for (int i = 0; i < 48; i++, at.move(0, -1, 0)) {
            BlockState state = level.getBlockState(at);
            if (!state.isAir() && !state.is(BlockTags.LEAVES) && !state.is(BlockTags.LOGS)) {
                break;
            }
        }
        return at.getY() + 1;
    }
}
