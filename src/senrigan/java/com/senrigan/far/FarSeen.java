package com.senrigan.far;

import net.minecraft.core.Holder;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LightLayer;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.DataLayer;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.LevelChunkSection;

/** A chunk at the moment it is left behind: its blocks and its light, taken in a moment and looked at later on another thread. */
public final class FarSeen {
    public final ChunkPos pos;
    private final LevelChunkSection[] sections;
    private final DataLayer[] sky, lamps;
    private final int bottom;
    /** When it comes from disk: its heights as they lie there. */
    private final FarDisk.Layer[] kept;

    public FarSeen(LevelChunk chunk) {
        Level level = chunk.getLevel();
        pos = chunk.getPos();
        sections = chunk.getSections().clone();
        bottom = chunk.getMinBuildHeight();
        sky = new DataLayer[sections.length];
        lamps = new DataLayer[sections.length];
        kept = null;
        boolean dark = skyless = !level.dimensionType().hasSkyLight();
        var skies = level.getLightEngine().getLayerListener(LightLayer.SKY);
        var blocks = level.getLightEngine().getLayerListener(LightLayer.BLOCK);
        for (int i = 0; i < sections.length; i++) {
            SectionPos p = SectionPos.of(pos, (bottom >> 4) + i);
            sky[i] = dark ? null : skies.getDataLayerData(p);
            DataLayer l = blocks.getDataLayerData(p);
            lamps[i] = l == null || l.isEmpty() ? null : l;
        }
    }

    /** Land out of a file. */
    FarSeen(FarDisk.Layer[] kept, int bottom) {
        this.kept = kept;
        this.bottom = bottom;
        pos = null;
        sections = null;
        sky = new DataLayer[kept.length];
        lamps = new DataLayer[kept.length];
        boolean lit = false;
        for (int i = 0; i < kept.length; i++) {
            if (kept[i] != null) {
                sky[i] = kept[i].sky == null ? null : new DataLayer(kept[i].sky);
                lamps[i] = kept[i].lamps == null ? null : new DataLayer(kept[i].lamps);
                lit |= sky[i] != null;
            }
        }
        unlit = !lit;
    }

    private int top = -1;
    /** No daylight was written down: whatever lies under the highest block counts as closed. */
    private boolean unlit;
    /** A world without a sky. */
    private boolean skyless;
    private final int[] tops = new int[256], lows = new int[256];

    /** Light from the sky; above the last piece the game keeps light for, it is day. */
    private boolean open(int x, int y, int z) {
        int s = y >> 4;
        if (s >= sky.length) {
            return true;
        }
        if (unlit) {
            return y > lows[z << 4 | x];
        }
        DataLayer l = sky[s];
        return l == null ? s > top : l.get(x, y & 15, z) > 0;
    }

    private int lamp(int x, int y, int z) {
        if (x < 0 || x > 15 || z < 0 || z > 15 || y < 0 || y >> 4 >= lamps.length || lamps[y >> 4] == null) {
            return 0;
        }
        return lamps[y >> 4].get(x, y & 15, z);
    }

    private boolean empty(int i) {
        return kept != null ? kept[i] == null || kept[i].air() : sections[i].hasOnlyAir();
    }

    private int biome(int x, int y, int z) {
        if (kept != null) {
            return kept[y >> 4] == null ? 0 : kept[y >> 4].biome(x >> 2, y >> 2 & 3, z >> 2);
        }
        Holder<Biome> b = sections[y >> 4].getNoiseBiome(x >> 2, y >> 2 & 3, z >> 2);
        return b.unwrapKey().map(n -> Mats.biome(n.location().toString())).orElse(0);
    }

    private BlockState at(int x, int y, int z) {
        if (kept != null) {
            FarDisk.Layer l = kept[y >> 4];
            return l == null ? Blocks.AIR.defaultBlockState() : l.at(x, y & 15, z);
        }
        LevelChunkSection s = sections[y >> 4];
        return s.hasOnlyAir() ? Blocks.AIR.defaultBlockState() : s.getBlockState(x, y & 15, z);
    }

    /** The columns of the chunk as far land keeps them, or null when there is nothing in it. */
    public FarCell cell() {
        int high = 0;
        for (int i = 0; i < sky.length; i++) {
            if (!empty(i)) {
                high = i * 16 + 16;
            }
            if (sky[i] != null) {
                top = i;
            }
        }
        if (high == 0) {
            return null;
        }
        int shift = bottom - FarTile.BOTTOM;
        FarCell.Maker m = new FarCell.Maker();
        for (int k = 0; k < 256; k++) {
            int y = high - 1;
            while (y > 0 && Mats.of(at(k & 15, y, k >> 4), 0) == Mats.NONE) {
                y--;
            }
            tops[k] = y;
        }
        if (!lit()) {
            if (kept == null) {
                return null; // left before its light had come: what is known of it is better than this
            }
            unlit = true;
            for (int k = 0; k < 256; k++) { // then it is taken for day down to the lowest top near by: under a crown, not in a cave
                int low = tops[k];
                for (int z = Math.max(0, (k >> 4) - 3); z <= Math.min(15, (k >> 4) + 3); z++) {
                    for (int x = Math.max(0, (k & 15) - 3); x <= Math.min(15, (k & 15) + 3); x++) {
                        low = Math.min(low, tops[z * 16 + x]);
                    }
                }
                lows[k] = low;
            }
        }
        // how far down daylight reaches beside each column: everything above that may be seen from the side
        int[] floors = new int[256];
        for (int k = 0; k < 256; k++) {
            int x = k & 15, z = k >> 4, low = tops[k] + 1;
            for (int y = tops[k]; y >= (unlit ? lows[k] : 0); y--) {
                if (!unlit && sky[y >> 4] == null) {
                    if (y >> 4 <= top) {
                        y &= ~15; // no light at all in these sixteen
                    }
                } else if (open(x, y, z) && Mats.of(at(x, y, z), 0) == Mats.NONE) {
                    low = y;
                }
            }
            floors[k] = low;
        }
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int k = z * 16 + x, y = tops[k], low = Math.min(y - 2, floors[k]);
                low = Math.min(low, Math.min(x > 0 ? floors[k - 1] : low, x < 15 ? floors[k + 1] : low));
                low = Math.min(low, Math.min(z > 0 ? floors[k - 16] : low, z < 15 ? floors[k + 16] : low)) - 1;
                int biome = 0, quart = -1, closed = 0;
                for (; y >= Math.max(0, low); y--) {
                    if (y >> 2 != quart) {
                        quart = y >> 2;
                        biome = biome(x, y, z);
                    }
                    BlockState s = at(x, y, z);
                    int mat = Mats.of(s, biome);
                    if (mat == Mats.NONE) {
                        if (open(x, y, z)) {
                            closed = 0;
                            if (s.is(Blocks.SNOW) && y > 0) { // a thin cover whitens what is under it
                                y--;
                                m.add(y + shift, y + 1 + shift, Mats.of(Blocks.SNOW_BLOCK.defaultBlockState(), 0), light(x, y, z));
                            }
                            continue;
                        }
                        mat = Mats.INSIDE;
                    }
                    closed++;
                    m.add(y + shift, y + 1 + shift, closed > 3 && !bare(x, y, z) ? Mats.INSIDE : mat, light(x, y, z));
                }
                m.add(0, y + 1 + shift, Mats.INSIDE, 0);
                m.next();
            }
        }
        return m.done();
    }

    /** Whether day lies on top of it, as it does on all land whose light is worked out. */
    private boolean lit() {
        int dark = 0;
        for (int k = 5; k < 256; k += 13) {
            if (!open(k & 15, tops[k] + 1, k >> 4)) {
                dark++;
            }
        }
        return !unlit && dark < 4 && (top >= 0 || kept == null && skyless);
    }

    /** Whether one of its sides can be seen: a trunk under its crown, a pillar under a roof. At the edge of the chunk nobody knows. */
    private boolean bare(int x, int y, int z) {
        return x == 0 || x == 15 || z == 0 || z == 15 || free(x - 1, y, z) || free(x + 1, y, z) || free(x, y, z - 1) || free(x, y, z + 1);
    }

    private boolean free(int x, int y, int z) {
        return Mats.of(at(x, y, z), 0) == Mats.NONE;
    }

    /** Lamplight on a block, in few steps so that faces stay large. */
    private int light(int x, int y, int z) {
        if (lamps[y >> 4] == null && (y & 15) != 15) {
            return 0;
        }
        int l = Math.max(lamp(x, y + 1, z), Math.max(Math.max(lamp(x - 1, y, z), lamp(x + 1, y, z)), Math.max(lamp(x, y, z - 1), lamp(x, y, z + 1))));
        return l < 3 ? 0 : l < 6 ? 5 : l < 9 ? 8 : l < 12 ? 11 : 14;
    }
}
