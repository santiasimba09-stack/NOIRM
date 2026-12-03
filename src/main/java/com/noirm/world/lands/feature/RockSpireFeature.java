package com.noirm.world.lands.feature;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;

/**
 * A tall rock spire: a rough column that narrows to a point, leaning a little, with bands of a second
 * rock every few blocks (Earth's rock spires, Wind's red stacks, Lightning's needles).
 */
public class RockSpireFeature extends Feature<SpireConfig> {
    public RockSpireFeature() {
        super(SpireConfig.CODEC);
    }

    @Override
    public boolean place(net.minecraft.world.level.levelgen.feature.FeaturePlaceContext<SpireConfig> context) {
        WorldGenLevel level = context.level();
        BlockPos origin = context.origin();
        RandomSource random = context.random();
        SpireConfig config = context.config();
        if (!Shapes3.onGround(level, origin)) {
            return false;
        }
        int height = config.height().sample(random);
        double radius = config.radius().sample(random) + 0.5;
        double leanX = (random.nextDouble() - 0.5) * 0.25, leanZ = (random.nextDouble() - 0.5) * 0.25;
        int bandEvery = 4 + random.nextInt(4);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = -4; y < height; y++) {
            double t = Math.max(0, y) / (double) height;
            double r = radius * Math.pow(1 - t, 0.75) + 0.35 + 0.5 * Math.sin(y * 0.7 + radius);
            double cx = leanX * Math.max(0, y), cz = leanZ * Math.max(0, y);
            int ri = (int) Math.ceil(r);
            for (int dx = -ri; dx <= ri; dx++) {
                for (int dz = -ri; dz <= ri; dz++) {
                    double fx = dx - cx + Math.floor(cx), fz = dz - cz + Math.floor(cz);
                    if (fx * fx + fz * fz > r * r) {
                        continue;
                    }
                    pos.setWithOffset(origin, dx + (int) Math.floor(cx), y, dz + (int) Math.floor(cz));
                    boolean band = Math.floorMod(y, bandEvery) == 0 || y >= height - 2;
                    Shapes3.put(level, pos, (band ? config.band() : config.body()).getState(random, pos), y < 0);
                }
            }
        }
        return true;
    }
}
