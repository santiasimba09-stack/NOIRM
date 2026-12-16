package com.noirm.dojutsu.kamui;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * The Kamui dimension's endless prisms (ch. 467, 595; the anime's grid of stone blocks): big plain rectangular
 * blocks set out on a loose grid in every direction, tall pillars and wide blocks, all straight and axis-aligned,
 * with wide dark lanes between them. One block per grid cell (a few cells stay empty); each cell's block is worked
 * out from its own coordinates, so a block that spans several chunks comes out whole whichever chunk is built
 * first. Every chunk only writes its own part. Never near a region's arrival slab.
 */
public class KamuiBoxesFeature extends Feature<NoneFeatureConfiguration> {
    /** Grid cell size across and up: one block per cell, with at least {@link #LANE} blocks of open lane round it. */
    public static final int CELL = 28;
    public static final int CELL_Y = 34;
    public static final int LANE = 8;
    /** Blocks sit between these heights: the lowest stays well above the void catch, so falling is always caught. */
    public static final int LOW = KamuiSpace.VOID_CATCH_Y + 8;
    public static final int HIGH = 220;
    /** No block within this many blocks (across) of an arrival slab, nor within {@link #SLAB_CLEAR_Y} up or down. */
    public static final int SLAB_CLEAR = KamuiSpace.SLAB_RADIUS + 12;
    public static final int SLAB_CLEAR_Y = 14;

    public KamuiBoxesFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    /** One grid cell's block, in world blocks (inclusive min, exclusive max), or null for an empty cell. */
    record Box(int x0, int y0, int z0, int x1, int y1, int z1) {}

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        long seed = level.getSeed();
        int chunkX = context.origin().getX() & ~15;
        int chunkZ = context.origin().getZ() & ~15;
        BlockState stone = KamuiRegistry.KAMUI_STONE.get().defaultBlockState();
        BlockState dark = KamuiRegistry.KAMUI_STONE_DARK.get().defaultBlockState();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        boolean placed = false;
        for (int cx = Math.floorDiv(chunkX, CELL); cx <= Math.floorDiv(chunkX + 15, CELL); cx++) {
            for (int cz = Math.floorDiv(chunkZ, CELL); cz <= Math.floorDiv(chunkZ + 15, CELL); cz++) {
                for (int cy = 0; LOW + cy * CELL_Y < HIGH; cy++) {
                    Box box = box(seed, cx, cy, cz);
                    if (box == null) {
                        continue;
                    }
                    int x0 = Math.max(box.x0(), chunkX), x1 = Math.min(box.x1(), chunkX + 16);
                    int z0 = Math.max(box.z0(), chunkZ), z1 = Math.min(box.z1(), chunkZ + 16);
                    for (int x = x0; x < x1; x++) {
                        for (int z = z0; z < z1; z++) {
                            boolean edge = x == box.x0() || x == box.x1() - 1 || z == box.z0() || z == box.z1() - 1;
                            for (int y = box.y0(); y < box.y1(); y++) {
                                // Darker on the underside, the corners and in thin bands, like cut rock seen from below.
                                boolean corner = edge && (x == box.x0() || x == box.x1() - 1) && (z == box.z0() || z == box.z1() - 1);
                                boolean shade = y == box.y0() || corner || (box.y1() - box.y0() > 8 && Math.floorMod(y, 9) == 0);
                                pos.set(x, y, z);
                                level.setBlock(pos, shade ? dark : stone, 2);
                            }
                            placed = true;
                        }
                    }
                }
            }
        }
        return placed;
    }

    /** The block of grid cell (cx, cy, cz): the same every time for the same world seed. */
    static Box box(long seed, int cx, int cy, int cz) {
        long h = mix(seed ^ (cx * 0x9E3779B97F4A7C15L) ^ (cy * 0xC2B2AE3D27D4EB4FL) ^ (cz * 0x165667B19E3779F9L));
        if ((h & 0xFF) < 46) {
            return null; // about one cell in six is open: long sight lines through the grid
        }
        int kind = (int) ((h >>> 8) & 0xF);
        int room = CELL - LANE;
        int w;
        int d;
        int tall;
        if (kind < 7) { // a pillar: narrow and tall, often running through two cells' height
            w = 4 + (int) ((h >>> 12) & 3);
            d = 4 + (int) ((h >>> 14) & 3);
            tall = 18 + (int) ((h >>> 16) & 31);
        } else if (kind < 12) { // a block: as wide as it is high
            w = 7 + (int) ((h >>> 12) & 7);
            d = 7 + (int) ((h >>> 15) & 7);
            tall = 7 + (int) ((h >>> 18) & 7);
        } else { // a slab: wide and flat, somewhere to stand
            w = 10 + (int) ((h >>> 12) & 7);
            d = 10 + (int) ((h >>> 15) & 7);
            tall = 3 + (int) ((h >>> 18) & 3);
        }
        w = Math.min(w, room);
        d = Math.min(d, room);
        // Jitter inside the cell, so the grid reads as a grid without being a ruler.
        int ox = (int) Math.floorMod(h >>> 24, room - w + 1);
        int oz = (int) Math.floorMod(h >>> 32, room - d + 1);
        int oy = (int) Math.floorMod(h >>> 40, 9);
        int x0 = cx * CELL + LANE / 2 + ox;
        int z0 = cz * CELL + LANE / 2 + oz;
        int y0 = LOW + cy * CELL_Y + oy;
        int y1 = Math.min(HIGH, y0 + tall);
        if (y1 - y0 < 3 || nearSlab(x0, y0, z0, x0 + w, y1, z0 + d)) {
            return null;
        }
        return new Box(x0, y0, z0, x0 + w, y1, z0 + d);
    }

    /** Does a block come within the clear space round any region's arrival slab? */
    static boolean nearSlab(int x0, int y0, int z0, int x1, int y1, int z1) {
        int slot = KamuiSpace.slotAt((x0 + x1) * 0.5);
        BlockPos c = KamuiData.arrivalBlock(slot);
        boolean across = x1 > c.getX() - SLAB_CLEAR && x0 <= c.getX() + SLAB_CLEAR && z1 > c.getZ() - SLAB_CLEAR && z0 <= c.getZ() + SLAB_CLEAR;
        boolean height = y1 > c.getY() - SLAB_CLEAR_Y && y0 <= c.getY() + SLAB_CLEAR_Y;
        return across && height;
    }

    private static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

}
