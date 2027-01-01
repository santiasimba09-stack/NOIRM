package com.senrigan.world;

import com.senrigan.far.FarTile;
import com.senrigan.far.Mats;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;

/**
 * A piece of land to draw on for the far view, in steps of 2^level blocks. Trees, wonders and small places are drawn on it by the same
 * code that builds them in the world; a step that was hit often enough counts as solid.
 */
final class FarCanvas extends Canvas {
    static final int HIGH = 512;

    private final AtlasMap map;
    private final int level, tall, enough, full;
    /** What each step is made of, plus one; 0 is air. */
    private final int[] mats;
    private final short[] hits;
    /** By column: the biome's number, the lowest step that was filled in, the highest. */
    final int[] biome = new int[FarTile.SIDE * FarTile.SIDE], floor = new int[FarTile.SIDE * FarTile.SIDE], peak = new int[FarTile.SIDE * FarTile.SIDE];

    /** By column: from this height on, snow lies on whatever is on top. */
    final short[] white = new short[FarTile.SIDE * FarTile.SIDE];

    FarCanvas(AtlasMap map, int level, int x0, int z0, Spot[] spots, int rim) {
        super(x0, z0, x0 + (FarTile.SIDE << level) - 1, z0 + (FarTile.SIDE << level) - 1, FarTile.BOTTOM, HIGH, spots, rim);
        this.map = map;
        this.level = level;
        tall = HIGH - FarTile.BOTTOM >> level;
        full = 1 << 3 * level;
        enough = Mth.clamp(full / 5, 1, Short.MAX_VALUE); // (hits are counted in a short)
        mats = new int[FarTile.SIDE * FarTile.SIDE * tall];
        hits = level == 0 ? null : new short[mats.length];
    }

    private int column(int x, int z) {
        return (z - z0 >> level) * FarTile.SIDE + (x - x0 >> level);
    }

    /** Fills a step of the ground. */
    void ground(int column, int y, BlockState s) {
        if (y >= 0 && y < tall) {
            int m = Mats.of(s, biome[column]);
            if (m != Mats.NONE) {
                mats[column * tall + y] = m + 1;
                if (hits != null) {
                    hits[column * tall + y] = Short.MAX_VALUE;
                }
                peak[column] = Math.max(peak[column], y);
            }
        }
    }

    @Override
    public void set(int x, int y, int z, BlockState s) {
        if (!holds(x, y, z)) {
            return;
        }
        int c = column(x, z), v = y - low >> level, k = c * tall + v;
        if (level == 0) {
            int m = Mats.of(s, biome[c]);
            if (m == Mats.NONE && !s.isAir()) {
                if (s.is(Blocks.SNOW) && v > 0 && mats[k - 1] != 0) {
                    mats[k - 1] = Mats.of(Blocks.SNOW_BLOCK.defaultBlockState(), 0) + 1;
                }
                return; // a flower
            }
            mats[k] = m + 1;
            if (m != Mats.NONE) {
                peak[c] = Math.max(peak[c], v);
            }
            return;
        }
        if (s.isAir()) {
            if (hits[k] > 0 && hits[k] != Short.MAX_VALUE) {
                hits[k]--;
            }
            return;
        }
        int m = Mats.of(s, biome[c]);
        if (m == Mats.NONE) {
            return;
        }
        if (hits[k] == Short.MAX_VALUE) {
            if (!(s.getBlock() instanceof LeavesBlock)) {
                mats[k] = m + 1; // paint on the ground
            }
            return;
        }
        // leaves hide the wood in them
        if (mats[k] == 0 || s.getBlock() instanceof LeavesBlock || !(Mats.get(mats[k] - 1).block() instanceof LeavesBlock)) {
            mats[k] = m + 1;
        }
        hits[k]++;
        peak[c] = Math.max(peak[c], v);
    }

    @Override
    public BlockState get(int x, int y, int z) {
        if (level > 0 || !holds(x, y, z)) {
            return AIR;
        }
        int m = mats[column(x, z) * tall + y - low];
        if (m == 0) {
            return y - low < floor[column(x, z)] ? Blocks.STONE.defaultBlockState() : AIR;
        }
        Block b = Mats.get(m - 1).block();
        return b.defaultBlockState();
    }

    @Override
    public Spot spot(int x, int z) {
        return level == 0 ? super.spot(x, z) : map.column(x, z);
    }

    @Override
    public void wake(int x, int y, int z) {}

    @Override
    int peak() {
        return high - 1;
    }

    /** What was drawn, as runs. */
    FarTile tile(int tx, int tz) {
        FarTile.Maker out = new FarTile.Maker();
        for (int c = 0; c < floor.length; c++) {
            int at = c * tall, y = Math.min(tall - 1, peak[c]), end = Math.max(0, floor[c]);
            if (white[c] < HIGH) {
                snow(c, at, y, end);
            }
            while (y >= end) {
                int m = solid(at + y);
                if (m == 0) {
                    y--;
                    continue;
                }
                int from = y;
                while (from > end && solid(at + from - 1) == m) {
                    from--;
                }
                out.add(from, y + 1, m - 1, Mats.get(m - 1).glow());
                y = from - 1;
            }
            out.add(0, end, Mats.INSIDE, 0);
            out.next();
        }
        return out.done(level, tx, tz);
    }

    private int solid(int k) {
        return hits != null && hits[k] < enough ? 0 : mats[k];
    }

    /** The first snow of the country: on the ground, on roofs and rocks, and on the crowns of the trees (far away on about half of them). */
    private void snow(int c, int at, int y, int end) {
        while (y >= end && solid(at + y) == 0) {
            y--;
        }
        if (y < end || (y << level) + low < white[c]) {
            return;
        }
        Block b = Mats.get(mats[at + y] - 1).block();
        if (b == Blocks.WATER || b == Blocks.ICE || b == Blocks.LAVA || level > 0 && (!(b instanceof LeavesBlock) || (c * 0x9E3779B9 >>> 24) > 120)) {
            return;
        }
        mats[at + y] = Mats.of(Blocks.SNOW_BLOCK.defaultBlockState(), 0) + 1;
    }
}
