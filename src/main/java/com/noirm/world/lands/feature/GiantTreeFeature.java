package com.noirm.world.lands.feature;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * An ancient broadleaf tree of the Land of Fire: a 2×2 trunk 24-38 blocks tall standing on buttress
 * roots you can climb and run along, two or three long, nearly level limbs two blocks wide (branch
 * runs for a ninja), a few rising branches, and broad crowns with gaps that let shafts of light through
 * and vines hanging under them. Moss grows on the roots and limbs.
 */
public class GiantTreeFeature extends Feature<NoneFeatureConfiguration> {
    public GiantTreeFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        BlockPos origin = Shapes3.fit(level, context.origin(), 20);
        if (!level.getBlockState(origin.below()).is(BlockTags.DIRT)) {
            return false;
        }
        boolean dark = random.nextInt(4) == 0;
        BlockState log = (dark ? Blocks.DARK_OAK_LOG : Blocks.OAK_LOG).defaultBlockState();
        BlockState leaves = (dark ? Blocks.DARK_OAK_LEAVES : random.nextInt(3) == 0 ? Blocks.JUNGLE_LEAVES : Blocks.OAK_LEAVES)
                .defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
        int height = 24 + random.nextInt(15);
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
        // Buttress roots: fins that leave the trunk a few blocks up and sweep down into the ground.
        int roots = 4 + random.nextInt(3);
        double turn = random.nextDouble() * Math.PI * 2;
        for (int k = 0; k < roots; k++) {
            double a = turn + k * Math.PI * 2 / roots + (random.nextDouble() - 0.5) * 0.5;
            root(level, origin, a, 3 + random.nextInt(3), 4 + random.nextInt(4), log, random);
        }
        // Long level limbs, two wide, then rising branches; each ends in a crown.
        int limbs = 2 + random.nextInt(2);
        for (int b = 0; b < limbs; b++) {
            double a = turn + Math.PI / limbs * (2 * b + 1) + (random.nextDouble() - 0.5) * 0.6;
            int y0 = (int) (height * (0.42 + 0.15 * random.nextDouble()));
            BlockPos end = branch(level, origin, a, y0, 9 + random.nextInt(6), 0.18, true, log, random);
            crown(level, end.above(), 3 + random.nextInt(2), leaves, random);
        }
        int branches = 3 + random.nextInt(3);
        for (int b = 0; b < branches; b++) {
            double a = random.nextDouble() * Math.PI * 2;
            int y0 = (int) (height * (0.65 + 0.3 * random.nextDouble()));
            BlockPos end = branch(level, origin, a, y0, 4 + random.nextInt(4), 0.55, false, log, random);
            crown(level, end, 3 + random.nextInt(3), leaves, random);
        }
        crown(level, origin.offset(0, height, 0), 5 + random.nextInt(2), leaves, random);
        return true;
    }

    private static BlockState along(BlockState log, double angle) {
        double c = Math.abs(Math.cos(angle)), s = Math.abs(Math.sin(angle));
        return log.setValue(RotatedPillarBlock.AXIS, c > 0.7 ? Direction.Axis.X : s > 0.7 ? Direction.Axis.Z : Direction.Axis.Y);
    }

    /** A buttress root: a fin from {@code rise} up the trunk sweeping out {@code len} blocks into the ground. */
    private static void root(WorldGenLevel level, BlockPos origin, double a, int rise, int len, BlockState log, RandomSource random) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockState flat = along(log, a);
        for (int i = 1; i <= len; i++) {
            double t = i / (double) len;
            int top = (int) Math.round(rise * Math.pow(1 - t, 1.6));
            int x = (int) Math.floor(0.5 + Math.cos(a) * (i + 0.6)), z = (int) Math.floor(0.5 + Math.sin(a) * (i + 0.6));
            for (int y = top; y >= -2; y--) {
                pos.setWithOffset(origin, x, y, z);
                if (y < 0 && !Shapes3.free(level, pos) && !level.getBlockState(pos).is(BlockTags.DIRT)) {
                    break;
                }
                Shapes3.put(level, pos, y == top ? flat : log, y < 0);
            }
            pos.setWithOffset(origin, x, top + 1, z);
            if (random.nextInt(3) == 0 && Shapes3.free(level, pos)) {
                level.setBlock(pos, Blocks.MOSS_CARPET.defaultBlockState(), 2);
            }
        }
    }

    /** A branch out from the trunk; {@code wide} makes it two blocks wide (a limb to run along). Returns its tip. */
    private static BlockPos branch(WorldGenLevel level, BlockPos origin, double a, int y0, int len, double rise, boolean wide, BlockState log,
                                   RandomSource random) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        BlockState piece = along(log, a);
        double x = 0.5, z = 0.5, y = y0;
        double sx = -Math.sin(a), sz = Math.cos(a);
        for (int i = 0; i < len; i++) {
            x += Math.cos(a);
            z += Math.sin(a);
            y += rise;
            pos.setWithOffset(origin, (int) Math.floor(x), (int) y, (int) Math.floor(z));
            Shapes3.put(level, pos, piece, false);
            if (wide) {
                pos.setWithOffset(origin, (int) Math.floor(x + sx * 0.9), (int) y, (int) Math.floor(z + sz * 0.9));
                Shapes3.put(level, pos, piece, false);
                pos.move(0, 1, 0);
                if (random.nextInt(4) == 0 && Shapes3.free(level, pos)) {
                    level.setBlock(pos, Blocks.MOSS_CARPET.defaultBlockState(), 2);
                }
            }
        }
        return origin.offset((int) Math.floor(x), (int) y, (int) Math.floor(z));
    }

    /** A flattened ball of leaves, ragged at the edge, with a gap or two for light and vines hanging under it. */
    private static void crown(WorldGenLevel level, BlockPos centre, int r, BlockState leaves, RandomSource random) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int ry = Math.max(2, r / 2 + 1);
        double gapA = random.nextDouble() * Math.PI * 2;
        double gapX = Math.cos(gapA) * r * 0.55, gapZ = Math.sin(gapA) * r * 0.55, gapR = r * 0.3;
        for (int dx = -r; dx <= r + 1; dx++) {
            for (int dz = -r; dz <= r + 1; dz++) {
                double fx = (dx - 0.5) / (r + 0.5), fz = (dz - 0.5) / (r + 0.5);
                boolean gap = r >= 4 && (dx - gapX) * (dx - gapX) + (dz - gapZ) * (dz - gapZ) < gapR * gapR;
                int lowest = Integer.MAX_VALUE;
                for (int dy = -ry + 1; dy <= ry; dy++) {
                    double fy = dy / (double) ry;
                    double d = fx * fx + fz * fz + fy * fy;
                    if (gap || d > 1 || (d > 0.75 && random.nextInt(3) == 0)) {
                        continue;
                    }
                    pos.setWithOffset(centre, dx, dy, dz);
                    Shapes3.put(level, pos, leaves, false);
                    lowest = Math.min(lowest, dy);
                }
                if (lowest != Integer.MAX_VALUE && fx * fx + fz * fz > 0.45 && random.nextInt(7) == 0) {
                    hangVine(level, centre.offset(dx, lowest - 1, dz), 2 + random.nextInt(5));
                }
            }
        }
    }

    /** Vines hanging from the leaves above. */
    private static void hangVine(WorldGenLevel level, BlockPos top, int len) {
        BlockState vine = Blocks.VINE.defaultBlockState().setValue(VineBlock.UP, true);
        BlockPos.MutableBlockPos pos = top.mutable();
        for (int i = 0; i < len && level.getBlockState(pos).isAir(); i++) {
            level.setBlock(pos, vine, 2);
            pos.move(0, -1, 0);
        }
    }
}
