package com.noirm.living.history;

import com.noirm.living.ClanRelicItem;
import com.noirm.nature.NatureItems;
import com.noirm.weapon.MistBladeItem;
import com.noirm.weapon.MistBlades;
import com.noirm.world.Land;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * The small overgrown ruins the world roll hides things in (docs/WAVE_UNIQUE.md): a cracked stone floor, broken
 * pillars, moss and vines, and a chest. Built on demand, the first time a player it matters to comes near
 * ({@link HistoryTicker}): a clan's relic for one of that clan, a fallen swordsman's blade for anyone.
 */
public final class Ruins {
    private Ruins() {}

    /** Builds {@code cache}'s ruin and fills its chest. Returns the chest's position (null if the chunk isn't loaded). */
    public static BlockPos build(ServerLevel level, WorldHistory.Cache cache) {
        if (!Land.ready(level, cache.pos)) {
            return null;
        }
        return build(level, cache, level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cache.pos));
    }

    /** Builds {@code cache}'s ruin standing on {@code base} (its chest at {@code base}). */
    public static BlockPos build(ServerLevel level, WorldHistory.Cache cache, BlockPos base) {
        RandomSource r = RandomSource.create(cache.pos.asLong());
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                if (Math.abs(dx) == 3 && Math.abs(dz) == 3 || r.nextInt(6) == 0) {
                    continue; // a ragged edge, missing stones
                }
                BlockPos at = base.offset(dx, -1, dz);
                BlockState floor = r.nextInt(3) == 0 ? Blocks.MOSSY_STONE_BRICKS.defaultBlockState()
                        : r.nextBoolean() ? Blocks.CRACKED_STONE_BRICKS.defaultBlockState() : Blocks.STONE_BRICKS.defaultBlockState();
                level.setBlock(at, floor, 2);
                for (int y = 0; y < 4; y++) {
                    level.setBlock(base.offset(dx, y, dz), Blocks.AIR.defaultBlockState(), 2);
                }
            }
        }
        int[][] corners = {{-2, -2}, {2, -2}, {-2, 2}, {2, 2}};
        for (int[] c : corners) {
            int height = 1 + r.nextInt(3);
            for (int y = 0; y < height; y++) {
                level.setBlock(base.offset(c[0], y, c[1]), (y == height - 1 && r.nextBoolean() ? Blocks.MOSSY_STONE_BRICK_SLAB
                        : Blocks.MOSSY_STONE_BRICKS).defaultBlockState(), 2);
            }
            if (height >= 2) {
                level.setBlock(base.offset(c[0], 0, c[1] + (c[1] > 0 ? -1 : 1)), Blocks.MOSS_CARPET.defaultBlockState(), 2);
            }
        }
        level.setBlock(base.offset(1, 0, 0), Blocks.MOSS_CARPET.defaultBlockState(), 2);
        level.setBlock(base.offset(-1, 0, 1), Blocks.CANDLE.defaultBlockState(), 2);
        BlockPos chest = base;
        level.setBlock(chest, Blocks.CHEST.defaultBlockState(), 2);
        if (level.getBlockEntity(chest) instanceof ChestBlockEntity box) {
            int slot = 13;
            for (ItemStack stack : loot(cache, r)) {
                box.setItem(slot++, stack);
            }
        }
        cache.built = true;
        return chest;
    }

    static java.util.List<ItemStack> loot(WorldHistory.Cache cache, RandomSource r) {
        if ("blade".equals(cache.kind)) {
            MistBladeItem blade = MistBlades.byId(cache.what);
            return blade == null ? java.util.List.of() : java.util.List.of(new ItemStack(blade));
        }
        return java.util.List.of(ClanRelicItem.of(cache.what, null), NatureItems.jutsuScroll(r.nextBoolean() ? "B" : "C"));
    }
}
