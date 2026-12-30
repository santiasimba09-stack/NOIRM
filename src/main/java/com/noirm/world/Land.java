package com.noirm.world;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Whether land is there to be asked about. The game's own {@code hasChunkAt} and {@code isLoaded} only say that a piece of
 * land is <i>wanted</i>: at the edge of what you see, while you travel, it's still being made, and the next question about it
 * (how high is the ground?) makes the whole world wait until it's done. That was behind most freezes while exploring.
 * Ask here first, and leave it for later when the answer is no.
 */
public final class Land {
    private Land() {}

    /** Whether the land at {@code pos} is made and loaded. Never waits. */
    public static boolean ready(Level level, BlockPos pos) {
        return !level.isOutsideBuildHeight(pos) && chunkReady(level, pos.getX() >> 4, pos.getZ() >> 4);
    }

    /** Whether the column at (x, z) is made and loaded. Never waits. */
    public static boolean ready(Level level, int x, int z) {
        return chunkReady(level, x >> 4, z >> 4);
    }

    /** Whether chunk (cx, cz) is made and loaded. Never waits. */
    public static boolean chunkReady(Level level, int cx, int cz) {
        return level.getChunkSource().getChunkNow(cx, cz) != null;
    }

    /** The surface at (x, z) (leaves don't count), or null while its land isn't there. Never waits. */
    public static BlockPos top(Level level, int x, int z) {
        return ready(level, x, z) ? new BlockPos(x, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z) : null;
    }
}
