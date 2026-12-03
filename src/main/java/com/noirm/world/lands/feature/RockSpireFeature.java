package com.noirm.world.lands.feature;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;

/**
 * A tall rock spire: a rough column that narrows to a point, leaning a little, with bands of a second
 * rock every few blocks (Earth's rock spires, Wind's red stacks and hoodoos, Lightning's storm-scarred
 * needles). Optionally a flat cap on top, veins showing in its skin, and a ledge path winding up it.
 */
public class RockSpireFeature extends Feature<SpireConfig> {
    public RockSpireFeature() {
        super(SpireConfig.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<SpireConfig> context) {
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        SpireConfig config = context.config();
        int height = config.height().sample(random);
        double radius = config.radius().sample(random) + 0.5;
        int reach = (int) Math.ceil(radius + 2 + config.cap() + height * 0.13 + (config.ledge() > 0 ? 2 : 0));
        BlockPos origin = Shapes3.fit(level, context.origin(), reach);
        if (!Shapes3.onGround(level, origin)) {
            return false;
        }
        double leanX = (random.nextDouble() - 0.5) * 0.25, leanZ = (random.nextDouble() - 0.5) * 0.25;
        int bandEvery = 4 + random.nextInt(4);
        boolean ledge = random.nextFloat() < config.ledge();
        double ledgeTurn = random.nextDouble() * Math.PI * 2, ledgeSpin = random.nextBoolean() ? 1 : -1;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int y = -4; y < height; y++) {
            double t = Math.max(0, y) / (double) height;
            double r = radius * Math.pow(1 - t, 0.75) + 0.35 + 0.5 * Math.sin(y * 0.7 + radius);
            double cx = leanX * Math.max(0, y), cz = leanZ * Math.max(0, y);
            int ri = (int) Math.ceil(r);
            for (int dx = -ri; dx <= ri; dx++) {
                for (int dz = -ri; dz <= ri; dz++) {
                    double fx = dx - cx + Math.floor(cx), fz = dz - cz + Math.floor(cz);
                    double d2 = fx * fx + fz * fz;
                    if (d2 > r * r) {
                        continue;
                    }
                    pos.setWithOffset(origin, dx + (int) Math.floor(cx), y, dz + (int) Math.floor(cz));
                    boolean band = Math.floorMod(y, bandEvery) == 0 || y >= height - 2;
                    BlockState state = (band ? config.band() : config.body()).getState(random, pos);
                    if (config.vein().isPresent() && d2 > (r - 1.2) * (r - 1.2) && random.nextFloat() < config.veinChance()) {
                        state = config.vein().get().getState(random, pos);
                    }
                    Shapes3.put(level, pos, state, y < 0);
                }
            }
            // The ledge: two blocks wide, a quarter turn every few blocks up, from head height to near the top.
            if (ledge && y >= 2 && y < height - 4 && r > 1.5) {
                double a = ledgeTurn + ledgeSpin * y * 0.42;
                for (double w = 0.6; w <= 2.2; w += 0.8) {
                    for (double da = -0.2; da <= 0.2; da += 0.2) {
                        int lx = (int) Math.floor(cx + Math.cos(a + da) * (r + w)), lz = (int) Math.floor(cz + Math.sin(a + da) * (r + w));
                        pos.setWithOffset(origin, lx, y, lz);
                        Shapes3.put(level, pos, config.band().getState(random, pos), false);
                    }
                }
            }
        }
        if (config.cap() > 0) {
            int top = height - 2;
            double cx = leanX * top, cz = leanZ * top;
            double cr = radius * Math.pow(2.0 / height, 0.75) + 1.2 + config.cap();
            int ri = (int) Math.ceil(cr);
            for (int dy = 0; dy < 2; dy++) {
                double rr = cr - dy * 0.8;
                for (int dx = -ri; dx <= ri; dx++) {
                    for (int dz = -ri; dz <= ri; dz++) {
                        if (dx * dx + dz * dz > rr * rr || Math.floorMod(Shapes3.hash(dx, top + dy, dz), 7) == 0) {
                            continue;
                        }
                        pos.setWithOffset(origin, dx + (int) Math.floor(cx), top + dy, dz + (int) Math.floor(cz));
                        Shapes3.put(level, pos, config.band().getState(random, pos), false);
                    }
                }
            }
        }
        return true;
    }
}
