package com.noirm.world.lands.feature;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * An old fallen trunk of the Land of Fire, lying on the forest floor (or across a stream as a log
 * bridge), green with moss and dotted with mushrooms. Low enough to step onto and run along.
 */
public class FallenLogFeature extends Feature<NoneFeatureConfiguration> {
    public FallenLogFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        int len = 6 + random.nextInt(8);
        BlockPos origin = Shapes3.fit(level, context.origin(), len / 2 + 2);
        if (!level.getBlockState(origin.below()).is(BlockTags.DIRT)) {
            return false;
        }
        Direction dir = random.nextBoolean() ? Direction.EAST : Direction.SOUTH;
        BlockState log = (random.nextInt(3) == 0 ? Blocks.DARK_OAK_LOG : Blocks.OAK_LOG).defaultBlockState()
                .setValue(RotatedPillarBlock.AXIS, dir.getAxis());
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int y = origin.getY();
        int placed = 0;
        for (int i = -len / 2; i < len - len / 2; i++) {
            int x = origin.getX() + dir.getStepX() * i, z = origin.getZ() + dir.getStepZ() * i;
            pos.set(x, y, z);
            if (!Shapes3.free(level, pos)) {
                break; // ran into a bank or a tree
            }
            level.setBlock(pos, log, 2);
            placed++;
            pos.set(x, y + 1, z);
            if (Shapes3.free(level, pos)) {
                int roll = random.nextInt(10);
                if (roll < 5) {
                    level.setBlock(pos, Blocks.MOSS_CARPET.defaultBlockState(), 2);
                } else if (roll == 5) {
                    level.setBlock(pos, (random.nextBoolean() ? Blocks.BROWN_MUSHROOM : Blocks.RED_MUSHROOM).defaultBlockState(), 2);
                }
            }
        }
        return placed >= 3;
    }
}
