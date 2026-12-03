package com.noirm.world.lands.feature;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.SimpleBlockConfiguration;

/**
 * A ledge path across a steep slope: a shelf two blocks wide that follows the slope's contour, cut into
 * the rock on the uphill side and built out with rubble on the downhill side, rising gently. It turns a
 * mountainside into somewhere to walk ({@code state}: the rubble).
 */
public class LedgePathFeature extends Feature<SimpleBlockConfiguration> {
    public static final int HALF = 12;

    public LedgePathFeature() {
        super(SimpleBlockConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<SimpleBlockConfiguration> context) {
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        BlockPos origin = Shapes3.fit(level, context.origin(), HALF + 6);
        int x0 = origin.getX(), z0 = origin.getZ();
        // The slope: which way is uphill, and is it steep enough to need a path?
        double gx = Shapes3.ground(level, x0 + 5, z0) - Shapes3.ground(level, x0 - 5, z0);
        double gz = Shapes3.ground(level, x0, z0 + 5) - Shapes3.ground(level, x0, z0 - 5);
        double steep = Math.hypot(gx, gz);
        if (steep < 8) {
            return false;
        }
        double ux = gx / steep, uz = gz / steep; // uphill
        double ax = -uz, az = ux;               // along the contour
        double bend = (random.nextDouble() - 0.5) * 0.04;
        int y = origin.getY();
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int cut = 0;
        for (int i = -HALF; i <= HALF; i++) {
            double t = i + HALF;
            double px = x0 + ax * i + ux * bend * i * i, pz = z0 + az * i + uz * bend * i * i;
            int py = y + (int) Math.floor(t / 5.0);
            for (double w = 0; w <= 1.5; w += 0.75) {
                int x = (int) Math.floor(px + ux * w), z = (int) Math.floor(pz + uz * w);
                // The floor.
                pos.set(x, py - 1, z);
                BlockState floor = level.getBlockState(pos);
                if (!floor.isSolid() && floor.getFluidState().isEmpty()) {
                    level.setBlock(pos, context.config().toPlace().getState(random, pos), 2);
                    pos.set(x, py - 2, z);
                    if (!level.getBlockState(pos).isSolid()) {
                        level.setBlock(pos, context.config().toPlace().getState(random, pos), 2);
                    }
                }
                // Headroom cut into the rock.
                for (int h = 0; h < 3; h++) {
                    pos.set(x, py + h, z);
                    if (Shapes3.natural(level.getBlockState(pos))) {
                        level.setBlock(pos, net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 2);
                        cut++;
                    }
                }
            }
        }
        return cut > 0;
    }
}
