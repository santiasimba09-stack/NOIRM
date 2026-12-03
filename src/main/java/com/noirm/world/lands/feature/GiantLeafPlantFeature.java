package com.noirm.world.lands.feature;

import com.noirm.registry.NoirmBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * Mount Myōboku's giant leaf plant: a tall curved green stalk, taller than the trees, ending in one
 * enormous broad leaf that droops at the edges like an umbrella (often over a path).
 */
public class GiantLeafPlantFeature extends Feature<NoneFeatureConfiguration> {
    public GiantLeafPlantFeature() {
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
        BlockState stalk = NoirmBlocks.MYOBOKU_STALK.get().defaultBlockState();
        BlockState leaf = NoirmBlocks.MYOBOKU_LEAF.get().defaultBlockState();
        int height = 14 + random.nextInt(14);
        double angle = random.nextDouble() * Math.PI * 2, ca = Math.cos(angle), sa = Math.sin(angle);
        double lean = Math.min(6, (0.18 + random.nextDouble() * 0.2) * height);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        double x = 0, z = 0;
        for (int y = -1; y <= height; y++) {
            double t = Math.max(0, y) / (double) height;
            x = ca * lean * t * t;
            z = sa * lean * t * t;
            pos.setWithOffset(origin, (int) Math.floor(x), y, (int) Math.floor(z));
            Shapes3.put(level, pos, stalk, y < 0);
            if (height > 20 && y < height / 3) {
                pos.move(1, 0, 0);
                Shapes3.put(level, pos, stalk, false);
            }
        }
        // The leaf: an ellipse longer along the lean, drooping toward its rim, with a stalk-coloured midrib.
        BlockPos top = origin.offset((int) Math.floor(x), height, (int) Math.floor(z));
        double len = 6 + random.nextInt(3), wid = len * (0.6 + random.nextDouble() * 0.2);
        int reach = (int) Math.ceil(len) + 1;
        for (int dx = -reach; dx <= reach; dx++) {
            for (int dz = -reach; dz <= reach; dz++) {
                double along = dx * ca + dz * sa + 1.5, across = -dx * sa + dz * ca;
                double e = (along * along) / (len * len) + (across * across) / (wid * wid);
                if (e > 1) {
                    continue;
                }
                int droop = (int) Math.round(-3.2 * e - 0.25 * along);
                pos.setWithOffset(top, dx, droop + 1, dz);
                Shapes3.put(level, pos, Math.abs(across) < 0.6 && e < 0.85 ? stalk : leaf, false);
            }
        }
        return true;
    }
}
