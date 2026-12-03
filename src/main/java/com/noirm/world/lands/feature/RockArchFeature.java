package com.noirm.world.lands.feature;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;

/**
 * A wind-carved arch or a natural stone bridge: two thick feet and a curved span between them, in
 * bands of coloured rock, its skin pitted by the wind. Its feet land on the ground on both sides, and
 * the space under the span is left open to walk through.
 */
public class RockArchFeature extends Feature<ArchConfig> {
    public RockArchFeature() {
        super(ArchConfig.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<ArchConfig> context) {
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        ArchConfig config = context.config();
        int span = config.span().sample(random), height = config.height().sample(random), thick = config.thickness().sample(random);
        BlockPos origin = Shapes3.fit(level, context.origin(), span / 2 + thick * 2 + 1);
        if (!Shapes3.onGround(level, origin)) {
            return false;
        }
        double angle = random.nextDouble() * Math.PI * 2, ca = Math.cos(angle), sa = Math.sin(angle);
        int band = random.nextInt(config.palette().size());
        // Each foot stands on its own ground; the span rises from the higher one.
        int[] feet = new int[2];
        for (int side = 0; side < 2; side++) {
            double s = side == 0 ? -span / 2.0 : span / 2.0;
            feet[side] = Shapes3.ground(level, origin.getX() + (int) Math.round(ca * s), origin.getZ() + (int) Math.round(sa * s));
        }
        int base = Math.max(feet[0], feet[1]);
        if (Math.abs(feet[0] - feet[1]) > height / 2) {
            return false; // too steep for an arch here
        }
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int side = 0; side < 2; side++) {
            double s = side == 0 ? -span / 2.0 : span / 2.0;
            int fx = origin.getX() + (int) Math.round(ca * s), fz = origin.getZ() + (int) Math.round(sa * s);
            double r = thick * 1.3;
            for (int y = feet[side] - 3; y <= base; y++) {
                disc(level, pos, config, fx, y, fz, r, band);
            }
        }
        int steps = span * 4;
        for (int k = 0; k <= steps; k++) {
            double a = Math.PI * k / steps;
            double along = -Math.cos(a) * span / 2.0;
            double y = base + height * Math.pow(Math.sin(a), config.flat());
            double r = thick * (1 + 0.5 * (1 - Math.sin(a)));
            ball(level, pos, config, origin.getX() + ca * along, y, origin.getZ() + sa * along, r, band);
        }
        return true;
    }

    private static void disc(WorldGenLevel level, BlockPos.MutableBlockPos pos, ArchConfig c, int x, int y, int z, double r, int band) {
        int ri = (int) Math.ceil(r);
        for (int dx = -ri; dx <= ri; dx++) {
            for (int dz = -ri; dz <= ri; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d <= r) {
                    pos.set(x + dx, y, z + dz);
                    rock(level, pos, c, d > r - 1.1, band, true);
                }
            }
        }
    }

    private static void ball(WorldGenLevel level, BlockPos.MutableBlockPos pos, ArchConfig c, double cx, double cy, double cz, double r, int band) {
        int ri = (int) Math.ceil(r);
        int bx = (int) Math.round(cx), by = (int) Math.round(cy), bz = (int) Math.round(cz);
        for (int dx = -ri; dx <= ri; dx++) {
            for (int dy = -ri; dy <= ri; dy++) {
                for (int dz = -ri; dz <= ri; dz++) {
                    double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (d <= r) {
                        pos.set(bx + dx, by + dy, bz + dz);
                        rock(level, pos, c, d > r - 1.1, band, false);
                    }
                }
            }
        }
    }

    /** One block of rock, banded by height; the skin pitted with small wind holes. */
    private static void rock(WorldGenLevel level, BlockPos pos, ArchConfig c, boolean skin, int band, boolean force) {
        long h = Shapes3.hash(pos.getX(), pos.getY(), pos.getZ());
        if (skin && Math.floorMod(h, 9) == 0) {
            return;
        }
        BlockState here = level.getBlockState(pos);
        if (!force && !here.isAir() && !Shapes3.free(level, pos) && !here.is(Blocks.WATER)) {
            return;
        }
        if (force && !here.isAir() && !Shapes3.free(level, pos) && !Shapes3.natural(here) && !here.is(Blocks.WATER)) {
            return;
        }
        int n = c.palette().size();
        level.setBlock(pos, c.palette().get(Math.floorMod(pos.getY() / 2 + band + (int) Math.floorMod(h >> 9, 2), n)), 2);
    }
}
