package com.noirm.world.lands.feature;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;

/**
 * The Mist's old waterside ruins, standing in the shallows: either a stilt hut (a rotten plank deck on
 * dark posts, broken walls, half a roof, vines, sometimes a forgotten chest) or an old dock reaching
 * from the shore out over the water, its planks gapped and its posts green.
 */
public class StiltRuinFeature extends Feature<NoneFeatureConfiguration> {
    public StiltRuinFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        int sea = level.getSeaLevel() - 1;
        BlockPos origin = null;
        // Look around its own chunk for shallow water (the shore wanders), a few tries.
        for (int t = 0; t < 8 && origin == null; t++) {
            BlockPos o = context.origin();
            BlockPos at = t == 0 ? o : new BlockPos((o.getX() & ~15) + random.nextInt(16), o.getY(), (o.getZ() & ~15) + random.nextInt(16));
            at = Shapes3.fit(level, new BlockPos(at.getX(), Shapes3.ground(level, at.getX(), at.getZ()), at.getZ()), 20);
            int depth = sea - at.getY() + 1;
            if (depth >= 1 && depth <= 6 && level.getBlockState(at).is(Blocks.WATER)) {
                origin = at;
            }
        }
        if (origin == null) {
            return false;
        }
        if (random.nextInt(5) < 2 && dock(level, origin, sea, random)) {
            return true;
        }
        hut(level, origin, sea, random);
        return true;
    }

    private static void hut(WorldGenLevel level, BlockPos origin, int sea, RandomSource random) {
        BlockState post = Blocks.DARK_OAK_LOG.defaultBlockState(), plank = Blocks.SPRUCE_PLANKS.defaultBlockState();
        int w = 5 + random.nextInt(3), l = 5 + random.nextInt(4), deck = sea + 2;
        int x0 = origin.getX() - w / 2, z0 = origin.getZ() - l / 2;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int dx = 0; dx < w; dx++) {
            for (int dz = 0; dz < l; dz++) {
                boolean edgeX = dx == 0 || dx == w - 1, edgeZ = dz == 0 || dz == l - 1;
                int x = x0 + dx, z = z0 + dz;
                if (edgeX && edgeZ || (edgeX || edgeZ) && (dx + dz) % 3 == 0 && random.nextBoolean()) {
                    postDown(level, pos, x, deck - 1, z, post);
                }
                if (random.nextInt(100) < 22 && !(edgeX && edgeZ)) {
                    continue; // rotten through
                }
                level.setBlock(pos.set(x, deck, z), plank, 2);
                if (random.nextInt(9) == 0) {
                    Shapes3.put(level, pos.set(x, deck + 1, z), Blocks.MOSS_CARPET.defaultBlockState(), false);
                }
            }
        }
        // Walls on two or three sides, two high, broken; a doorway on the first side.
        int sides = 2 + random.nextInt(2);
        int start = random.nextInt(4);
        for (int s = 0; s < sides; s++) {
            Direction side = Direction.from2DDataValue((start + s) % 4);
            for (int i = 0; i < Math.max(w, l); i++) {
                int dx, dz;
                switch (side) {
                    case NORTH -> { dx = i; dz = 0; }
                    case SOUTH -> { dx = i; dz = l - 1; }
                    case WEST -> { dx = 0; dz = i; }
                    default -> { dx = w - 1; dz = i; }
                }
                if (dx >= w || dz >= l) {
                    continue;
                }
                boolean door = s == 0 && Math.abs(i - Math.max(w, l) / 2) <= 0;
                for (int y = 1; y <= 2; y++) {
                    if (door || random.nextInt(100) < 30 || (y == 2 && i % 3 == 1)) {
                        continue;
                    }
                    Shapes3.put(level, pos.set(x0 + dx, deck + y, z0 + dz), plank, false);
                }
            }
        }
        // Half a roof of dark slabs, holed.
        BlockState slab = Blocks.DARK_OAK_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
        boolean alongX = random.nextBoolean();
        for (int dx = -1; dx <= w; dx++) {
            for (int dz = -1; dz <= l; dz++) {
                if ((alongX ? dx > w / 2 + 1 : dz > l / 2 + 1) || random.nextInt(100) < 25) {
                    continue;
                }
                Shapes3.put(level, pos.set(x0 + dx, deck + 3, z0 + dz), slab, false);
            }
        }
        // Vines down the posts' outer faces into the water.
        for (int k = 0; k < 4; k++) {
            int x = x0 + (k % 2 == 0 ? -1 : w), z = z0 + random.nextInt(l);
            Direction face = k % 2 == 0 ? Direction.EAST : Direction.WEST;
            for (int y = deck; y > sea && random.nextInt(5) > 0; y--) {
                if (!level.getBlockState(pos.set(x, y, z)).isAir()) {
                    break;
                }
                level.setBlock(pos, Blocks.VINE.defaultBlockState().setValue(VineBlock.getPropertyForFace(face), true), 2);
            }
        }
        if (random.nextInt(10) < 3) {
            BlockPos chest = new BlockPos(x0 + 1, deck + 1, z0 + 1);
            level.setBlock(chest.below(), plank, 2);
            level.setBlock(chest, Blocks.CHEST.defaultBlockState().setValue(ChestBlock.FACING, Direction.SOUTH), 2);
            RandomizableContainerBlockEntity.setLootTable(level, random, chest, BuiltInLootTables.SHIPWRECK_SUPPLY);
        }
    }

    /** An old dock from the nearest shore out to here; false if no shore is close. */
    private static boolean dock(WorldGenLevel level, BlockPos origin, int sea, RandomSource random) {
        Direction best = null;
        int bestLen = 99;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            for (int i = 3; i <= 16; i++) {
                if (Shapes3.ground(level, origin.getX() + d.getStepX() * i, origin.getZ() + d.getStepZ() * i) > sea + 1) {
                    if (i < bestLen) {
                        bestLen = i;
                        best = d;
                    }
                    break;
                }
            }
        }
        if (best == null) {
            return false;
        }
        BlockState post = Blocks.SPRUCE_LOG.defaultBlockState(), plank = Blocks.SPRUCE_PLANKS.defaultBlockState();
        int deck = sea + 1;
        Direction across = best.getClockWise();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int i = -2; i <= bestLen; i++) {
            for (int j = -1; j <= 1; j++) {
                int x = origin.getX() + best.getStepX() * i + across.getStepX() * j, z = origin.getZ() + best.getStepZ() * i + across.getStepZ() * j;
                if (j != 0 && i % 3 == 0) {
                    postDown(level, pos, x, deck, z, post);
                    if (random.nextBoolean()) {
                        Shapes3.put(level, pos.set(x, deck + 1, z), Blocks.SPRUCE_FENCE.defaultBlockState(), false);
                    }
                    continue;
                }
                if (random.nextInt(100) < 16) {
                    continue;
                }
                Shapes3.put(level, pos.set(x, deck, z), plank, false);
            }
        }
        // A wider landing at the far end with a mooring post.
        for (int i = -4; i <= -2; i++) {
            for (int j = -2; j <= 2; j++) {
                if (random.nextInt(100) < 20) {
                    continue;
                }
                int x = origin.getX() + best.getStepX() * i + across.getStepX() * j, z = origin.getZ() + best.getStepZ() * i + across.getStepZ() * j;
                Shapes3.put(level, pos.set(x, deck, z), plank, false);
            }
        }
        int mx = origin.getX() + best.getStepX() * -4, mz = origin.getZ() + best.getStepZ() * -4;
        postDown(level, pos, mx, deck + 1, mz, post);
        return true;
    }

    /** A post from {@code top} down into the bed. */
    private static void postDown(WorldGenLevel level, BlockPos.MutableBlockPos pos, int x, int top, int z, BlockState post) {
        for (int y = top; y > top - 16; y--) {
            pos.set(x, y, z);
            BlockState s = level.getBlockState(pos);
            if (!s.isAir() && !s.is(Blocks.WATER) && !s.canBeReplaced()) {
                break;
            }
            level.setBlock(pos, post, 2);
        }
    }
}
