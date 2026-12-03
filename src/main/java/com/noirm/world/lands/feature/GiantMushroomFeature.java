package com.noirm.world.lands.feature;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HugeMushroomBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/** A giant red-capped mushroom of Mount Myōboku's undergrowth: a thick pale stem and a broad domed cap. */
public class GiantMushroomFeature extends Feature<NoneFeatureConfiguration> {
    public GiantMushroomFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        BlockPos origin = context.origin();
        RandomSource random = context.random();
        if (!level.getBlockState(origin.below()).is(BlockTags.DIRT)) {
            return false;
        }
        int height = 7 + random.nextInt(8);
        int r = 4 + random.nextInt(4);
        BlockState stem = Blocks.MUSHROOM_STEM.defaultBlockState();
        BlockState cap = Blocks.RED_MUSHROOM_BLOCK.defaultBlockState().setValue(HugeMushroomBlock.DOWN, false);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int thick = r >= 6 ? 1 : 0;
        for (int y = -1; y < height; y++) {
            for (int dx = 0; dx <= thick; dx++) {
                for (int dz = 0; dz <= thick; dz++) {
                    pos.setWithOffset(origin, dx, y, dz);
                    Shapes3.put(level, pos, stem, y < 0);
                }
            }
        }
        int ry = Math.max(2, r / 2 + 1);
        for (int dx = -r; dx <= r + thick; dx++) {
            for (int dz = -r; dz <= r + thick; dz++) {
                for (int dy = 0; dy <= ry; dy++) {
                    double fx = (dx - thick / 2.0) / (r + 0.5), fz = (dz - thick / 2.0) / (r + 0.5), fy = dy / (double) (ry + 0.5);
                    double d = fx * fx + fz * fz + fy * fy;
                    if (d > 1) {
                        continue;
                    }
                    boolean shell = d > 0.55 || dy == ry;
                    if (!shell) {
                        continue;
                    }
                    pos.setWithOffset(origin, dx, height + dy - 1, dz);
                    Shapes3.put(level, pos, cap, false);
                }
            }
        }
        return true;
    }
}
