package com.noirm.world.lands.feature;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.material.Fluids;

/**
 * Mount Myōboku's rock: a huge curved horn of warm sandy stone that bends over as it rises (or, one
 * time in three, a natural arch), banded, eroded and pitted with small holes, often with a thin
 * waterfall pouring off its top. They may stand in the lakes.
 */
public class HornPillarFeature extends Feature<NoneFeatureConfiguration> {
    private static final BlockState[] ROCK = {
            Blocks.SMOOTH_SANDSTONE.defaultBlockState(), Blocks.SANDSTONE.defaultBlockState(), Blocks.SMOOTH_RED_SANDSTONE.defaultBlockState(),
            Blocks.ORANGE_TERRACOTTA.defaultBlockState(), Blocks.SMOOTH_SANDSTONE.defaultBlockState(), Blocks.TERRACOTTA.defaultBlockState()};

    public HornPillarFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        BlockPos origin = Shapes3.fit(level, context.origin(), 17);
        RandomSource random = context.random();
        if (!level.getBlockState(origin.below()).isSolidRender(level, origin.below())) {
            return false;
        }
        int band = random.nextInt(ROCK.length);
        if (random.nextInt(3) == 0) {
            arch(level, origin, random, band);
        } else {
            horn(level, origin, random, band);
        }
        return true;
    }

    private void horn(WorldGenLevel level, BlockPos origin, RandomSource random, int band) {
        int height = 24 + random.nextInt(22);
        double r0 = 3.5 + random.nextDouble() * 2.5;
        double angle = random.nextDouble() * Math.PI * 2;
        double curl = Math.min(11, (0.22 + random.nextDouble() * 0.2) * height); // stays within the next chunk
        double topX = 0, topZ = 0;
        for (int y = -4; y <= height; y++) {
            double t = Math.max(0, y) / (double) height;
            double off = curl * Math.pow(t, 2.2);
            double cx = Math.cos(angle) * off, cz = Math.sin(angle) * off;
            double r = r0 * (1 - 0.82 * Math.pow(t, 1.3)) + 0.6;
            disc(level, origin, cx, y, cz, r, band, random);
            topX = cx;
            topZ = cz;
        }
        if (random.nextInt(100) < 45) {
            waterfall(level, origin.offset((int) Math.floor(topX), height + 1, (int) Math.floor(topZ)));
        }
    }

    private void arch(WorldGenLevel level, BlockPos origin, RandomSource random, int band) {
        double span = 12 + random.nextInt(7), height = 14 + random.nextInt(14);
        double thick = 2.4 + random.nextDouble();
        double angle = random.nextDouble() * Math.PI * 2, ca = Math.cos(angle), sa = Math.sin(angle);
        // The legs, from under the ground.
        for (int side = -1; side <= 1; side += 2) {
            double lx = ca * side * span / 2, lz = sa * side * span / 2;
            for (int y = -4; y <= 0; y++) {
                disc(level, origin, lx, y, lz, thick * 1.6, band, random);
            }
        }
        int steps = (int) (span * 4);
        for (int k = 0; k <= steps; k++) {
            double a = Math.PI * k / steps;
            double along = -Math.cos(a) * span / 2, y = height * Math.sin(a);
            double r = thick * (1 + 0.6 * (1 - Math.sin(a)));
            ball(level, origin, ca * along, y, sa * along, r, band, random);
        }
        if (random.nextBoolean()) {
            waterfall(level, origin.offset(0, (int) height + (int) thick + 1, 0));
        }
    }

    private void disc(WorldGenLevel level, BlockPos origin, double cx, int y, double cz, double r, int band, RandomSource random) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int ri = (int) Math.ceil(r);
        for (int dx = -ri; dx <= ri; dx++) {
            for (int dz = -ri; dz <= ri; dz++) {
                double fx = dx + 0.5 - (cx - Math.floor(cx)), fz = dz + 0.5 - (cz - Math.floor(cz));
                double d = Math.sqrt(fx * fx + fz * fz);
                if (d > r) {
                    continue;
                }
                pos.setWithOffset(origin, dx + (int) Math.floor(cx), y, dz + (int) Math.floor(cz));
                rock(level, pos, d > r - 1.2, band, y < 0);
            }
        }
    }

    private void ball(WorldGenLevel level, BlockPos origin, double cx, double cy, double cz, double r, int band, RandomSource random) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int ri = (int) Math.ceil(r);
        for (int dx = -ri; dx <= ri; dx++) {
            for (int dy = -ri; dy <= ri; dy++) {
                for (int dz = -ri; dz <= ri; dz++) {
                    double d = Math.sqrt(dx * dx + dy * dy + dz * dz);
                    if (d > r) {
                        continue;
                    }
                    pos.setWithOffset(origin, dx + (int) Math.round(cx), dy + (int) Math.round(cy), dz + (int) Math.round(cz));
                    rock(level, pos, d > r - 1.2, band, false);
                }
            }
        }
    }

    /** One block of rock: banded by height; the outer skin pitted with holes and patched with moss. */
    private void rock(WorldGenLevel level, BlockPos pos, boolean skin, int band, boolean force) {
        long h = Shapes3.hash(pos.getX(), pos.getY(), pos.getZ());
        if (skin && Math.floorMod(h, 11) == 0) {
            return; // a small hole
        }
        BlockState here = level.getBlockState(pos);
        if (!force && !here.isAir() && !here.is(Blocks.WATER) && !Shapes3.free(level, pos)) {
            return;
        }
        BlockState state = skin && Math.floorMod(h >> 4, 19) == 0 ? Blocks.MOSS_BLOCK.defaultBlockState()
                : ROCK[Math.floorMod(pos.getY() / 3 + band + (int) Math.floorMod(h >> 9, 2), ROCK.length)];
        level.setBlock(pos, state, 2);
    }

    /** A spring on top: the water runs off the edge in a thin fall. */
    private static void waterfall(WorldGenLevel level, BlockPos top) {
        BlockPos at = top.below();
        level.setBlock(at, Blocks.WATER.defaultBlockState(), 2);
        level.scheduleTick(at, Fluids.WATER, 0);
    }
}
