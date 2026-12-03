package com.noirm.world.lands.feature;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * A giant broadleaf tree of the Land of Fire: a 2×2 trunk 22-34 blocks tall on spreading roots,
 * branches reaching out from its upper half and a broad, layered crown on each.
 */
public class GiantTreeFeature extends Feature<NoneFeatureConfiguration> {
    public GiantTreeFeature() {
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
        boolean dark = random.nextInt(4) == 0;
        BlockState log = (dark ? Blocks.DARK_OAK_LOG : Blocks.OAK_LOG).defaultBlockState();
        BlockState leaves = (dark ? Blocks.DARK_OAK_LEAVES : random.nextInt(3) == 0 ? Blocks.JUNGLE_LEAVES : Blocks.OAK_LEAVES)
                .defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        int height = 22 + random.nextInt(13);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        // Trunk (2×2), sunk two blocks into the ground.
        for (int y = -2; y < height; y++) {
            for (int dx = 0; dx <= 1; dx++) {
                for (int dz = 0; dz <= 1; dz++) {
                    pos.setWithOffset(origin, dx, y, dz);
                    Shapes3.put(level, pos, log, y < 0);
                }
            }
        }
        // Roots.
        for (int k = 0; k < 4; k++) {
            int sx = k % 2 == 0 ? (k == 0 ? -1 : 2) : random.nextInt(2);
            int sz = k % 2 == 1 ? (k == 1 ? -1 : 2) : random.nextInt(2);
            int ddx = Integer.signum(sx == -1 ? -1 : sx == 2 ? 1 : 0), ddz = Integer.signum(sz == -1 ? -1 : sz == 2 ? 1 : 0);
            int len = 2 + random.nextInt(3);
            for (int i = 0; i < len; i++) {
                pos.setWithOffset(origin, sx + ddx * i, 2 - i, sz + ddz * i);
                Shapes3.put(level, pos, log.setValue(RotatedPillarBlock.AXIS, ddx != 0 ? Direction.Axis.X : Direction.Axis.Z), false);
            }
        }
        // Branches with crowns, and the top crown.
        int branches = 4 + random.nextInt(3);
        for (int b = 0; b < branches; b++) {
            double angle = random.nextDouble() * Math.PI * 2;
            int y0 = (int) (height * (0.5 + 0.45 * random.nextDouble()));
            int len = 4 + random.nextInt(5);
            double x = 0.5, z = 0.5, y = y0;
            for (int i = 0; i < len; i++) {
                x += Math.cos(angle);
                z += Math.sin(angle);
                y += 0.5;
                pos.setWithOffset(origin, (int) Math.floor(x), (int) y, (int) Math.floor(z));
                Shapes3.put(level, pos, log.setValue(RotatedPillarBlock.AXIS, Math.abs(Math.cos(angle)) > 0.7 ? Direction.Axis.X
                        : Math.abs(Math.sin(angle)) > 0.7 ? Direction.Axis.Z : Direction.Axis.Y), false);
            }
            crown(level, origin.offset((int) Math.floor(x), (int) y, (int) Math.floor(z)), 3 + random.nextInt(3), leaves, random);
        }
        crown(level, origin.offset(0, height, 0), 5 + random.nextInt(2), leaves, random);
        return true;
    }

    /** A flattened ball of leaves, a little ragged at the edge. */
    private static void crown(WorldGenLevel level, BlockPos centre, int r, BlockState leaves, RandomSource random) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int ry = Math.max(2, r / 2 + 1);
        for (int dx = -r; dx <= r + 1; dx++) {
            for (int dz = -r; dz <= r + 1; dz++) {
                for (int dy = -ry + 1; dy <= ry; dy++) {
                    double fx = (dx - 0.5) / (r + 0.5), fz = (dz - 0.5) / (r + 0.5), fy = dy / (double) ry;
                    double d = fx * fx + fz * fz + fy * fy;
                    if (d > 1 || (d > 0.75 && random.nextInt(3) == 0)) {
                        continue;
                    }
                    pos.setWithOffset(centre, dx, dy, dz);
                    Shapes3.put(level, pos, leaves, false);
                }
            }
        }
    }
}
