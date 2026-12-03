package com.noirm.world.lands.feature;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * A desert oasis: a still pool sunk into the sand, a ring of grass and reeds around it, lily pads, and
 * two to four leaning palms with drooping fronds. It only forms where the sand around holds the water.
 */
public class OasisFeature extends Feature<NoneFeatureConfiguration> {
    public OasisFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        double rx = 4 + random.nextInt(4), rz = 3 + random.nextInt(4);
        BlockPos origin = Shapes3.fit(level, context.origin(), (int) (rx * 1.8) + 6);
        if (!level.getBlockState(origin.below()).is(BlockTags.SAND)) {
            return false;
        }
        int water = origin.getY() - 1;
        // The ground all around must stand at least as high as the water, or it would spill.
        for (int k = 0; k < 16; k++) {
            double a = k * Math.PI / 8;
            int x = origin.getX() + (int) Math.round(Math.cos(a) * rx * 1.3), z = origin.getZ() + (int) Math.round(Math.sin(a) * rz * 1.3);
            int g = Shapes3.ground(level, x, z);
            if (g < water + 1 || g > water + 6) {
                return false;
            }
        }
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockState grass = Blocks.GRASS_BLOCK.defaultBlockState();
        int reach = (int) Math.ceil(rx * 1.7);
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                double e = (dx * dx) / (rx * rx) + (dz * dz) / (rz * rz);
                int x = origin.getX() + dx, z = origin.getZ() + dz;
                if (e < 1) {
                    int depth = 1 + (int) ((1 - e) * 3);
                    for (int y = water + 6; y > water; y--) {
                        pos.set(x, y, z);
                        level.setBlock(pos, Blocks.AIR.defaultBlockState(), 2);
                    }
                    for (int y = water; y > water - depth; y--) {
                        pos.set(x, y, z);
                        level.setBlock(pos, Blocks.WATER.defaultBlockState(), 2);
                    }
                    pos.set(x, water - depth, z);
                    level.setBlock(pos, (random.nextInt(3) == 0 ? Blocks.CLAY : Blocks.SAND).defaultBlockState(), 2);
                    if (e < 0.7 && random.nextInt(9) == 0) {
                        pos.set(x, water + 1, z);
                        level.setBlock(pos, Blocks.LILY_PAD.defaultBlockState(), 2);
                    }
                } else if (e < 2.6) {
                    // The bank: solid down to the water's level, grass on top near the pool, reeds at the edge.
                    int g = Shapes3.ground(level, x, z);
                    for (int y = water; y < g - 1; y++) {
                        pos.set(x, y, z);
                        if (!level.getBlockState(pos).isSolid()) {
                            level.setBlock(pos, Blocks.SAND.defaultBlockState(), 2);
                        }
                    }
                    pos.set(x, water, z);
                    if (!level.getBlockState(pos).isSolid()) {
                        level.setBlock(pos, Blocks.SAND.defaultBlockState(), 2);
                    }
                    int top = Math.max(g - 1, water);
                    if (e < 1.9 || random.nextInt(3) == 0) {
                        pos.set(x, top, z);
                        level.setBlock(pos, grass, 2);
                        pos.set(x, top + 1, z);
                        if (level.getBlockState(pos).isAir()) {
                            if (e < 1.35 && top == water && random.nextInt(3) == 0) {
                                int cane = 1 + random.nextInt(3);
                                for (int i = 0; i < cane; i++) {
                                    level.setBlock(pos.set(x, top + 1 + i, z), Blocks.SUGAR_CANE.defaultBlockState(), 2);
                                }
                            } else if (random.nextInt(3) == 0) {
                                level.setBlock(pos, (random.nextInt(4) == 0 ? Blocks.FERN : Blocks.GRASS).defaultBlockState(), 2);
                            }
                        }
                    }
                }
            }
        }
        int palms = 2 + random.nextInt(3);
        double start = random.nextDouble() * Math.PI * 2;
        for (int p = 0; p < palms; p++) {
            double a = start + p * Math.PI * 2 / palms + random.nextDouble() * 0.6;
            int x = origin.getX() + (int) Math.round(Math.cos(a) * rx * 1.45), z = origin.getZ() + (int) Math.round(Math.sin(a) * rz * 1.45);
            palm(level, new BlockPos(x, Shapes3.ground(level, x, z), z), a + Math.PI, random);
        }
        return true;
    }

    /** A palm leaning toward {@code toward} (the pool): a curved trunk and a star of drooping fronds. */
    static void palm(WorldGenLevel level, BlockPos base, double toward, RandomSource random) {
        BlockState log = Blocks.JUNGLE_LOG.defaultBlockState();
        BlockState leaves = Blocks.JUNGLE_LEAVES.defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        int height = 5 + random.nextInt(5);
        double lean = 1.5 + random.nextDouble() * 2;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int tx = 0, tz = 0;
        for (int y = 0; y < height; y++) {
            double t = y / (double) height;
            tx = (int) Math.round(Math.cos(toward) * lean * t * t);
            tz = (int) Math.round(Math.sin(toward) * lean * t * t);
            pos.setWithOffset(base, tx, y, tz);
            Shapes3.put(level, pos, log, false);
        }
        BlockPos top = base.offset(tx, height, tz);
        Shapes3.put(level, top, leaves, false);
        int fronds = 6 + random.nextInt(3);
        for (int f = 0; f < fronds; f++) {
            double a = f * Math.PI * 2 / fronds + random.nextDouble() * 0.3;
            int len = 3 + random.nextInt(2);
            for (int i = 1; i <= len; i++) {
                int dy = i <= 1 ? 0 : -(i - 1) / 2 - (i == len ? 1 : 0);
                pos.setWithOffset(top, (int) Math.round(Math.cos(a) * i), dy, (int) Math.round(Math.sin(a) * i));
                Shapes3.put(level, pos, leaves, false);
            }
        }
    }
}
