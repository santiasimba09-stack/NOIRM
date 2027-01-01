package com.senrigan.world;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunkSection;

/**
 * One chunk to draw on: anything drawn outside it is left to the chunk it falls in, so big things need no neighbours.
 * The far view draws the same things on a canvas of its own ({@link FarCanvas}), which has no chunk.
 */
public class Canvas {
    static final BlockState AIR = Blocks.AIR.defaultBlockState();

    public final ChunkAccess chunk;
    public final int x0, z0, x1, z1, low, high;
    private final LevelChunkSection[] parts;
    /** What is drawn so far, 16 blocks high at a time (null: nothing but air); {@link #finish} hands it to the chunk in one go. */
    private final char[][] drawn;
    /** What the numbers in it mean. */
    final Ink ink;
    private int peak = -64;
    /** Every chunk's own columns with a rim of {@link Builder#RIM}. */
    final Spot[] spots;
    private final int rim, side;

    /** A piece of land that isn't a chunk. */
    protected Canvas(int x0, int z0, int x1, int z1, int low, int high, Spot[] spots, int rim) {
        chunk = null;
        parts = null;
        drawn = null;
        ink = null;
        this.spots = spots;
        this.x0 = x0;
        this.z0 = z0;
        this.x1 = x1;
        this.z1 = z1;
        this.low = low;
        this.high = high;
        this.rim = rim;
        side = x1 - x0 + 1 + 2 * rim;
    }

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
        drawn = new char[parts.length][];
        ink = Ink.get();
        rim = Builder.RIM;
        side = Builder.SIDE;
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
            char[] part = drawn[k >> 4];
            if (part == null) {
                if (s.isAir()) {
                    return;
                }
                part = drawn[k >> 4] = ink.sheet();
            }
            part[(k & 15) << 8 | (z & 15) << 4 | x & 15] = ink.of(s);
        }
    }

    /** {@link #set} for a spot known to lie in this chunk, counted from its corner, with the number of a block. */
    final void put(int x, int y, int z, char s) {
        if (y > peak) {
            peak = y;
        }
        int k = y - low;
        char[] part = drawn[k >> 4];
        if (part == null) {
            part = drawn[k >> 4] = ink.sheet();
        }
        part[(k & 15) << 8 | z << 4 | x] = s;
    }

    /** The number of the block at a height the world has, in a column of this chunk. */
    final char number(int x, int y, int z) {
        int k = y - low;
        char[] part = drawn[k >> 4];
        return part == null ? Ink.AIR : part[(k & 15) << 8 | (z & 15) << 4 | x & 15];
    }

    /** Whether nothing at all is drawn in the 16 layers a height lies in. */
    final boolean bare(int y) {
        return drawn[y - low >> 4] == null;
    }

    /** Gives the chunk what was drawn. Nothing may be drawn after this. */
    void finish() {
        Packer packer = Packer.get();
        for (int i = 0; i < drawn.length; i++) {
            if (drawn[i] != null) {
                packer.pack(drawn[i], ink, parts[i]);
                ink.done(drawn[i]);
                drawn[i] = null;
            }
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
        return ink.state(number(x, y, z));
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
        int wide = x1 - x0 + 1;
        if (shafts == null) {
            shafts = new boolean[wide * (z1 - z0 + 1)];
            for (int k = 0; k < shafts.length; k++) {
                Spot s = spot(x0 + k % wide, z0 + k / wide);
                shafts[k] = s.terrain == com.senrigan.atlas.Terrain.ELDER_FOREST && GAPS.at(s.x / 9.5, s.z / 9.5) > .47;
            }
        }
        return shafts[(z - z0) * wide + x - x0];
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
        return spots[(z - z0 + rim) * side + x - x0 + rim];
    }
}
