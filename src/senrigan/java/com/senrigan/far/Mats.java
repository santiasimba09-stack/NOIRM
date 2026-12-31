package com.senrigan.far;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.VoxelShape;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What far land is made of: a block and, where its colour depends on it (grass, leaves, water), the biome. Each gets a number of
 * 16 bits. One table for a whole session; files keep the names, never the numbers.
 */
public final class Mats {
    /** Not worth showing: air, flowers, fences. */
    public static final int NONE = -1;
    /** The dark inside of the ground. */
    public static final int INSIDE = 0;
    public static final int MOST = 65535;

    /** @param biome empty where the colour doesn't depend on it */
    public record Mat(Block block, String biome, int glow) {}

    private static final List<Mat> ALL = new ArrayList<>();
    private static final ConcurrentHashMap<Long, Integer> NUMBERS = new ConcurrentHashMap<>();
    private static final ConcurrentHashMap<String, Integer> BIOMES = new ConcurrentHashMap<>();
    private static final List<String> BIOME_NAMES = new ArrayList<>();
    /** By block state: 0 not asked yet, 1 nothing, 2 a plain block, 3 one with the biome's colour, 4 a plant under water: water. */
    private static volatile byte[] sorts = new byte[0];
    private static volatile int size;

    static {
        biome("");
        of(Blocks.STONE.defaultBlockState(), 0);
    }

    private Mats() {}

    /** The number of a biome's name. */
    public static int biome(String name) {
        Integer n = BIOMES.get(name);
        if (n == null) {
            synchronized (BIOME_NAMES) {
                n = BIOMES.computeIfAbsent(name, k -> {
                    BIOME_NAMES.add(k);
                    return BIOME_NAMES.size() - 1;
                });
            }
        }
        return n;
    }

    /** The number of a block in a biome, or {@link #NONE}. */
    public static int of(BlockState s, int biome) {
        int sort = sort(s);
        if (sort == 1) {
            return NONE;
        }
        if (sort == 4) {
            return of(Blocks.WATER.defaultBlockState(), biome);
        }
        long key = (long) BuiltInRegistries.BLOCK.getId(s.getBlock()) << 32 | (sort == 3 ? biome : 0);
        Integer n = NUMBERS.get(key);
        return n != null ? n : add(key, s, sort == 3 ? biome : 0);
    }

    private static int add(long key, BlockState s, int biome) {
        synchronized (ALL) {
            Integer n = NUMBERS.get(key);
            if (n != null) {
                return n;
            }
            if (ALL.size() >= MOST) {
                return INSIDE;
            }
            ALL.add(new Mat(s.getBlock(), biome == 0 ? "" : BIOME_NAMES.get(biome), s.getLightEmission()));
            NUMBERS.put(key, ALL.size() - 1);
            size = ALL.size();
            return size - 1;
        }
    }

    public static int count() {
        return size;
    }

    public static Mat get(int n) {
        synchronized (ALL) {
            return ALL.get(n);
        }
    }

    /** The name a file keeps: block, a bar, biome. */
    public static String name(int n) {
        Mat m = get(n);
        return BuiltInRegistries.BLOCK.getKey(m.block) + "|" + m.biome;
    }

    /** The number behind a kept name; a block that is gone becomes stone. */
    public static int byName(String name) {
        int bar = name.indexOf('|');
        ResourceLocation id = ResourceLocation.tryParse(bar < 0 ? name : name.substring(0, bar));
        Block b = id == null ? Blocks.AIR : BuiltInRegistries.BLOCK.get(id);
        int n = b == Blocks.AIR ? NONE : of(b.defaultBlockState(), biome(bar < 0 ? "" : name.substring(bar + 1)));
        return n == NONE ? INSIDE : n;
    }

    private static int sort(BlockState s) {
        int id = Block.BLOCK_STATE_REGISTRY.getId(s);
        byte[] a = sorts;
        if (id < a.length && a[id] != 0) {
            return a[id];
        }
        int v = work(s);
        synchronized (ALL) {
            if (id >= sorts.length) {
                sorts = java.util.Arrays.copyOf(sorts, Math.max(id + 1, Block.BLOCK_STATE_REGISTRY.size()));
            }
            sorts[id] = (byte) v;
        }
        return v;
    }

    private static int work(BlockState s) {
        Block b = s.getBlock();
        if (s.isAir() || b == Blocks.BARRIER || b == Blocks.STRUCTURE_VOID || b == Blocks.LIGHT) {
            return 1;
        }
        if (b instanceof LiquidBlock) {
            return b == Blocks.WATER ? 3 : 2;
        }
        if (b instanceof LeavesBlock || b == Blocks.GRASS_BLOCK) {
            return 3;
        }
        if (s.getLightEmission() >= 7) {
            return 2; // a lamp is a spark at night however small it is
        }
        double full;
        try {
            // Grass, ferns and kelp have a large outline but nothing you bump into: as blocks they would be grey cubes on the land and holes in the sea.
            if (s.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty()) {
                return s.getFluidState().is(net.minecraft.tags.FluidTags.WATER) ? 4 : 1;
            }
            VoxelShape shape = s.getShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            if (shape.isEmpty()) {
                return 1;
            }
            var box = shape.bounds();
            full = box.getXsize() * box.getYsize() * box.getZsize();
        } catch (RuntimeException e) {
            full = s.canOcclude() ? 1 : 0;
        }
        return full < .4 ? 1 : 2;
    }

    public static boolean water(int n) {
        return get(n).block == Blocks.WATER;
    }
}
