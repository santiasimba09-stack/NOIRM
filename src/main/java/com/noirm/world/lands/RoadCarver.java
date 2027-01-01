package com.noirm.world.lands;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.FluidState;

import java.util.ArrayList;
import java.util.List;

/**
 * Lays the planned roads into a chunk once it's decorated: a dirt road on the ground (trees, plants
 * and snow cleared above it), and a plank bridge with rails where it crosses water. The roads stop at
 * each settlement's levelled ground (the villages pave their own streets).
 */
public final class RoadCarver {
    /** How high above the road trees and plants are cleared. */
    public static final int CLEARANCE = 5;

    private RoadCarver() {}

    public static void carve(WorldGenLevel level, ChunkAccess chunk, LandMap map) {
        int x0 = chunk.getPos().getMinBlockX(), z0 = chunk.getPos().getMinBlockZ();
        List<Road> roads = new ArrayList<>();
        List<int[]> pieces = new ArrayList<>(); // only what can reach this chunk: a road is hundreds of pieces long
        List<Settlement> places = new ArrayList<>();
        for (LandPlan plan : map.plansAround(x0 + 8, z0 + 8)) {
            for (Road r : plan.roads) {
                if (r.touches(x0, z0, x0 + 15, z0 + 15, 4) && !roads.contains(r)) {
                    int[] near = r.pieces(x0, z0, x0 + 16, z0 + 16, r.width / 2.0 + 1);
                    if (near.length > 0) {
                        roads.add(r);
                        pieces.add(near);
                    }
                }
            }
            places.addAll(plan.settlements);
        }
        if (roads.isEmpty()) {
            return;
        }
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int lx = 0; lx < 16; lx++) {
            for (int lz = 0; lz < 16; lz++) {
                int x = x0 + lx, z = z0 + lz;
                double best = Double.MAX_VALUE;
                Road on = null;
                for (int i = 0; i < roads.size(); i++) {
                    Road r = roads.get(i);
                    double d = r.distance(x + 0.5, z + 0.5, pieces.get(i)) - r.width / 2.0;
                    if (d < best) {
                        best = d;
                        on = r;
                    }
                }
                if (on == null || best > 0 || insidePlace(places, x, z)) {
                    continue;
                }
                boolean edge = best > -1;
                layColumn(level, pos, x, z, map.column(x, z).kind, edge, LandMap.mix((long) x * 31 + z));
            }
        }
    }

    private static boolean insidePlace(List<Settlement> places, int x, int z) {
        for (Settlement s : places) {
            int r = s.role().flat - 3;
            if (Math.abs(x - s.x()) <= r && Math.abs(z - s.z()) <= r && s.distanceTo(x, z) <= r) {
                return true;
            }
        }
        return false;
    }

    private static void layColumn(WorldGenLevel level, BlockPos.MutableBlockPos pos, int x, int z, LandKind kind, boolean edge, long hash) {
        int top = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
        int y = top;
        // Down through trees, plants and snow to the ground or the water.
        for (; y > level.getMinBuildHeight(); y--) {
            pos.set(x, y, z);
            BlockState state = level.getBlockState(pos);
            if (!state.getFluidState().isEmpty()) {
                break; // water: a bridge
            }
            if (state.isAir() || clearable(state)) {
                continue;
            }
            break;
        }
        pos.set(x, y, z);
        BlockState ground = level.getBlockState(pos);
        FluidState fluid = ground.getFluidState();
        if (!fluid.isEmpty() && !ground.blocksMotion()) {
            // A bridge: planks just above the water, rails along the sides.
            int deck = y + 1;
            pos.set(x, deck, z);
            level.setBlock(pos, Blocks.SPRUCE_PLANKS.defaultBlockState(), 2);
            if (edge) {
                level.setBlock(pos.move(0, 1, 0), Blocks.SPRUCE_FENCE.defaultBlockState(), 2);
            } else {
                for (int i = 1; i <= 3; i++) {
                    pos.set(x, deck + i, z);
                    if (clearable(level.getBlockState(pos))) {
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                    }
                }
            }
            // A post down to the bed every few blocks.
            if ((hash & 7) == 0 && edge) {
                for (int py = y; py > y - 12; py--) {
                    pos.set(x, py, z);
                    if (level.getBlockState(pos).blocksMotion()) {
                        break;
                    }
                    level.setBlock(pos, Blocks.SPRUCE_LOG.defaultBlockState(), 2);
                }
            }
            return;
        }
        if (!ground.blocksMotion()) {
            return;
        }
        pos.set(x, y, z);
        level.setBlock(pos, surface(kind, ground, hash), 2);
        // Fill a hollow just under the road.
        pos.set(x, y - 1, z);
        if (!level.getBlockState(pos).blocksMotion()) {
            level.setBlock(pos, Blocks.DIRT.defaultBlockState(), 2);
        }
        for (int i = 1; i <= CLEARANCE; i++) {
            pos.set(x, y + i, z);
            BlockState above = level.getBlockState(pos);
            if (!above.isAir() && clearable(above)) {
                level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
            }
        }
    }

    /** What the road is made of: packed dirt, a little coarse dirt and gravel (and sandstone in the deserts). */
    private static BlockState surface(LandKind kind, BlockState ground, long hash) {
        int roll = (int) ((hash >>> 8) & 15);
        Block block;
        if (kind == LandKind.WIND && (ground.is(BlockTags.SAND) || ground.is(BlockTags.TERRACOTTA))) {
            block = roll < 9 ? Blocks.SMOOTH_SANDSTONE : roll < 13 ? Blocks.COARSE_DIRT : Blocks.PACKED_MUD;
        } else if (kind == LandKind.EARTH || kind == LandKind.LIGHTNING) {
            block = roll < 10 ? Blocks.DIRT_PATH : roll < 13 ? Blocks.GRAVEL : Blocks.COARSE_DIRT;
        } else {
            block = roll < 13 ? Blocks.DIRT_PATH : Blocks.COARSE_DIRT;
        }
        return block.defaultBlockState();
    }

    /** Trees, plants, snow and the like: cleared off a road. */
    static boolean clearable(BlockState state) {
        if (!state.getFluidState().isEmpty()) {
            return false;
        }
        return state.is(BlockTags.LOGS) || state.is(BlockTags.LEAVES) || state.is(BlockTags.REPLACEABLE) || state.is(BlockTags.FLOWERS)
                || state.is(BlockTags.SAPLINGS) || state.is(Blocks.SNOW) || state.is(Blocks.CACTUS) || state.is(Blocks.SUGAR_CANE)
                || state.is(Blocks.BAMBOO) || state.is(Blocks.SWEET_BERRY_BUSH) || state.is(Blocks.RED_MUSHROOM_BLOCK)
                || state.is(Blocks.BROWN_MUSHROOM_BLOCK) || state.is(Blocks.MUSHROOM_STEM) || state.is(Blocks.PUMPKIN)
                || state.is(Blocks.MOSS_CARPET) || state.is(BlockTags.CAVE_VINES) || state.is(Blocks.VINE);
    }
}
