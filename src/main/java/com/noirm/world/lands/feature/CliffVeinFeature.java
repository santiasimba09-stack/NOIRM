package com.noirm.world.lands.feature;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;

/**
 * A vein that shows in a cliff: crystal and ore in the Earth wastes, glassy fulgurite streaks in the
 * Lightning peaks. It looks for a rock face rising beside the spot and runs a crooked line down it,
 * mostly in the exposed skin so it can be seen from the valley.
 */
public class CliffVeinFeature extends Feature<VeinConfig> {
    public CliffVeinFeature() {
        super(VeinConfig.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<VeinConfig> context) {
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        BlockPos origin = Shapes3.fit(level, context.origin(), 12);
        int y0 = origin.getY();
        // Find a face: a spot nearby whose ground stands at least 5 higher.
        int fx = 0, fz = 0, top = -1;
        Direction toward = null;
        for (Direction d : Direction.Plane.HORIZONTAL) {
            for (int i = 2; i <= 7; i++) {
                int x = origin.getX() + d.getStepX() * i, z = origin.getZ() + d.getStepZ() * i;
                int g = Shapes3.ground(level, x, z);
                if (g >= y0 + 5 && g > top) {
                    top = g;
                    fx = x - d.getStepX();
                    fz = z - d.getStepZ();
                    toward = d;
                    break;
                }
            }
        }
        if (toward == null) {
            return false;
        }
        Direction along = toward.getClockWise();
        int length = context.config().length().sample(random);
        int y = y0 + 1 + random.nextInt(Math.max(1, top - y0 - 2));
        double side = 0;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int placed = 0;
        for (int i = 0; i < length; i++) {
            side = Math.max(-4, Math.min(4, side + random.nextInt(3) - 1));
            int x = fx + along.getStepX() * (int) side, z = fz + along.getStepZ() * (int) side;
            // Step into the face until the rock.
            for (int k = 0; k < 4; k++) {
                pos.set(x + toward.getStepX() * k, y, z + toward.getStepZ() * k);
                if (Shapes3.natural(level.getBlockState(pos))) {
                    level.setBlock(pos, context.config().vein().getState(random, pos), 2);
                    placed++;
                    if (random.nextInt(3) == 0) {
                        pos.move(toward);
                        if (Shapes3.natural(level.getBlockState(pos))) {
                            level.setBlock(pos, context.config().vein().getState(random, pos), 2);
                        }
                    }
                    break;
                }
            }
            y += random.nextInt(4) == 0 ? 0 : -1;
            if (y < y0) {
                break;
            }
        }
        return placed > 0;
    }
}
