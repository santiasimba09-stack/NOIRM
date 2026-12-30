package com.senrigan.world;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;

/** One chunk to draw on: anything drawn outside it is left to the chunk it falls in, so big things need no neighbours. */
public final class Canvas {
    static final BlockState AIR = Blocks.AIR.defaultBlockState();

    public final ChunkAccess chunk;
    public final int x0, z0, x1, z1, low, high;
    private final LevelChunkSection[] parts;
    private int peak = -64;
    /** Every chunk's own columns with a rim of {@link Builder#RIM}. */
    final Spot[] spots;

    Canvas(ChunkAccess chunk, Spot[] spots) {
        this.chunk = chunk;
        this.spots = spots;
        x0 = chunk.getPos().getMinBlockX();
        z0 = chunk.getPos().getMinBlockZ();
        x1 = x0 + 15;
        z1 = z0 + 15;
        low = chunk.getMinBuildHeight();
        high = chunk.getMaxBuildHeight();
        parts = chunk.getSections();
    }

    public boolean holds(int x, int y, int z) {
        return x >= x0 && x <= x1 && z >= z0 && z <= z1 && y >= low && y < high;
    }

    /** Whether a box comes anywhere near this chunk. */
    public boolean touches(double ax, double az, double bx, double bz) {
        return bx >= x0 && ax <= x1 + 1 && bz >= z0 && az <= z1 + 1;
    }

    public void set(int x, int y, int z, BlockState s) {
        if (holds(x, y, z)) {
            peak = Math.max(peak, y);
            int k = y - low;
            parts[k >> 4].setBlockState(x & 15, k & 15, z & 15, s, false);
        }
    }

    /** The highest block set so far. */
    int peak() {
        return peak;
    }

    public BlockState get(int x, int y, int z) {
        if (!holds(x, y, z)) {
            return AIR;
        }
        int k = y - low;
        LevelChunkSection p = parts[k >> 4];
        return p.hasOnlyAir() ? AIR : p.getBlockState(x & 15, k & 15, z & 15);
    }

    /** Puts a block only where there's air, a plant or leaves (what a tree may grow through). */
    public void grow(int x, int y, int z, BlockState s) {
        if (holds(x, y, z) && soft(get(x, y, z))) {
            set(x, y, z, s);
        }
    }

    /** Columns of the elder forest that light falls down through: no leaves close them. */
    private boolean[] shafts;
    private static final com.senrigan.atlas.Noise2 GAPS = new com.senrigan.atlas.Noise2(0x11647L);

    private boolean shaft(int x, int z) {
        if (shafts == null) {
            shafts = new boolean[256];
            for (int k = 0; k < 256; k++) {
                Spot s = spot(x0 + (k & 15), z0 + (k >> 4));
                shafts[k] = s.terrain == com.senrigan.atlas.Terrain.ELDER_FOREST && GAPS.at(s.x / 9.5, s.z / 9.5) > .47;
            }
        }
        return shafts[(z & 15) << 4 | x & 15];
    }

    public void leaf(int x, int y, int z, BlockState s) {
        if (holds(x, y, z)) {
            if (s.getBlock() instanceof net.minecraft.world.level.block.LeavesBlock && shaft(x, z)) {
                return;
            }
            BlockState b = get(x, y, z);
            if (b.isAir() || b.canBeReplaced() && b.getFluidState().isEmpty()) {
                set(x, y, z, s);
            }
        }
    }

    static boolean soft(BlockState b) {
        return b.isAir() || b.canBeReplaced() || b.getBlock() instanceof net.minecraft.world.level.block.LeavesBlock || b.getBlock() instanceof net.minecraft.world.level.block.BushBlock;
    }

    private static final java.util.Set<net.minecraft.world.level.block.Block> SOIL = java.util.Set.of(Blocks.GRASS_BLOCK, Blocks.DIRT, Blocks.COARSE_DIRT, Blocks.PODZOL,
            Blocks.ROOTED_DIRT, Blocks.MOSS_BLOCK, Blocks.MUD);

    /** Whether plants can root in a block (asked by name: tags are slower and not there while the first land is made). */
    static boolean soil(BlockState s) {
        return SOIL.contains(s.getBlock());
    }

    /** Water put here should start to run once the chunk is alive. */
    public void wake(int x, int y, int z) {
        if (holds(x, y, z)) {
            chunk.markPosForPostprocessing(new BlockPos(x, y, z));
        }
    }

    public Spot spot(int x, int z) {
        return spots[(z - z0 + Builder.RIM) * Builder.SIDE + x - x0 + Builder.RIM];
    }
}
