package com.noirm.dojutsu.kamui;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.FeaturePlaceContext;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;

/**
 * The Kamui dimension's endless prisms (ch. 467; the anime's earthen boxes): plain rectangular blocks of stone
 * floating in the dark at every height, some tall like pillars, some long like beams, some wide like floors,
 * with plenty of empty space between them. A few per chunk; never on a region's arrival slab
 * ({@link KamuiSpace#ensureBuilt} clears around it).
 */
public class KamuiBoxesFeature extends Feature<NoneFeatureConfiguration> {
    /** Prisms are placed between these heights. */
    public static final int LOW = 30;
    public static final int HIGH = 190;

    public KamuiBoxesFeature() {
        super(NoneFeatureConfiguration.CODEC);
    }

    @Override
    public boolean place(FeaturePlaceContext<NoneFeatureConfiguration> context) {
        WorldGenLevel level = context.level();
        RandomSource random = context.random();
        BlockPos chunk = new BlockPos(context.origin().getX() & ~15, 0, context.origin().getZ() & ~15);
        int count = random.nextInt(10) < 3 ? 2 : 1;
        if (random.nextInt(10) < 2) {
            count = 0; // some chunks hold only darkness
        }
        BlockState stone = KamuiRegistry.KAMUI_STONE.get().defaultBlockState();
        BlockState dark = KamuiRegistry.KAMUI_STONE_DARK.get().defaultBlockState();
        boolean placed = false;
        for (int i = 0; i < count; i++) {
            int kind = random.nextInt(10);
            int sx;
            int sy;
            int sz;
            if (kind < 4) { // a pillar
                sx = 2 + random.nextInt(4);
                sz = 2 + random.nextInt(4);
                sy = 8 + random.nextInt(22);
            } else if (kind < 7) { // a beam
                boolean alongX = random.nextBoolean();
                sx = alongX ? 9 + random.nextInt(8) : 2 + random.nextInt(3);
                sz = alongX ? 2 + random.nextInt(3) : 9 + random.nextInt(8);
                sy = 2 + random.nextInt(3);
            } else { // a floor
                sx = 5 + random.nextInt(8);
                sz = 5 + random.nextInt(8);
                sy = 2 + random.nextInt(4);
            }
            int x0 = chunk.getX() + random.nextInt(Math.max(1, 17 - Math.min(sx, 16)));
            int z0 = chunk.getZ() + random.nextInt(Math.max(1, 17 - Math.min(sz, 16)));
            int y0 = LOW + random.nextInt(HIGH - LOW - sy);
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int dx = 0; dx < sx; dx++) {
                for (int dz = 0; dz < sz; dz++) {
                    for (int dy = 0; dy < sy; dy++) {
                        pos.set(x0 + dx, y0 + dy, z0 + dz);
                        // Darker underneath and in thin bands, like layered rock seen from below.
                        boolean shade = dy == 0 || (sy > 6 && (y0 + dy) % 7 == 0);
                        level.setBlock(pos, shade ? dark : stone, 2);
                    }
                }
            }
            placed = true;
        }
        return placed;
    }
}
