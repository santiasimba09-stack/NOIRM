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
    private final boolean dark;

    public FarSeen(LevelChunk chunk) {
        Level level = chunk.getLevel();
        pos = chunk.getPos();
        sections = chunk.getSections().clone();
        bottom = chunk.getMinBuildHeight();
        sky = new DataLayer[sections.length];
        lamps = new DataLayer[sections.length];
        dark = !level.dimensionType().hasSkyLight();
        var skies = level.getLightEngine().getLayerListener(LightLayer.SKY);
        var blocks = level.getLightEngine().getLayerListener(LightLayer.BLOCK);
        for (int i = 0; i < sections.length; i++) {
            SectionPos p = SectionPos.of(pos, (bottom >> 4) + i);
            sky[i] = dark ? null : skies.getDataLayerData(p);
            DataLayer l = blocks.getDataLayerData(p);
            lamps[i] = l == null || l.isEmpty() ? null : l;
        }
    }

    private int top = -1;

    /** Light from the sky; above the last piece the game keeps light for, it is day. */
    private boolean open(int x, int y, int z) {
        int s = y >> 4;
        if (s >= sky.length) {
            return true;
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

    private BlockState at(int x, int y, int z) {
        LevelChunkSection s = sections[y >> 4];
        return s.hasOnlyAir() ? Blocks.AIR.defaultBlockState() : s.getBlockState(x, y & 15, z);
    }

    /** The columns of the chunk as far land keeps them, or null when there is nothing in it. */
    public FarCell cell() {
        int high = 0;
        for (int i = 0; i < sections.length; i++) {
            if (!sections[i].hasOnlyAir()) {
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
        int[] tops = new int[256];
        for (int k = 0; k < 256; k++) {
            int y = high - 1;
            while (y > 0 && Mats.of(at(k & 15, y, k >> 4), 0) == Mats.NONE) {
                y--;
            }
            tops[k] = y;
        }
        for (int z = 0; z < 16; z++) {
            for (int x = 0; x < 16; x++) {
                int k = z * 16 + x, y = tops[k], least = y;
                least = Math.min(least, Math.min(x > 0 ? tops[k - 1] : y - 2, x < 15 ? tops[k + 1] : y - 2));
                least = Math.min(least, Math.min(z > 0 ? tops[k - 16] : y - 2, z < 15 ? tops[k + 16] : y - 2)) - 2;
                int biome = 0, quart = -1, closed = 0;
                for (; y >= 0; y--) {
                    if (y >> 2 != quart) {
                        quart = y >> 2;
                        Holder<Biome> b = sections[y >> 4].getNoiseBiome(x >> 2, y >> 2 & 3, z >> 2);
                        biome = b.unwrapKey().map(n -> Mats.biome(n.location().toString())).orElse(0);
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
                    if (y <= least && closed > 3 && !below(x, y, z)) {
                        break;
                    }
                    m.add(y + shift, y + 1 + shift, closed > 6 && y < least ? Mats.INSIDE : mat, light(x, y, z));
                }
                m.add(0, y + 1 + shift, Mats.INSIDE, 0);
                m.next();
            }
        }
        return m.done();
    }

    /** Whether daylight falls somewhere in the next 24 blocks down: under a bridge, an arch, a tree. */
    private boolean below(int x, int y, int z) {
        for (int d = 1; d <= 24 && y - d >= 0; d += 2) {
            if (open(x, y - d, z) && !at(x, y - d, z).canOcclude()) {
                return true;
            }
        }
        return false;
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
