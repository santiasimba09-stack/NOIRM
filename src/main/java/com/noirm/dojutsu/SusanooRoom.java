package com.noirm.dojutsu;

import net.minecraft.core.BlockPos;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;

/**
 * How much room a Susanoo has over its user's head. Under a low roof it stands smaller (the client draws it so), won't
 * grow, and after a moment draws in a stage; in the open it grows again. Leaves are no roof.
 */
public final class SusanooRoom {
    /** How tall each stage stands, in blocks (the renderer's scales). */
    public static final float[] HEIGHT = {0f, 2.8f, 5.4f, 7.6f};
    /** The share of that it needs to grow into a stage, and to keep it. */
    private static final float GROW = 0.7f, KEEP = 0.52f;
    private static final double SIDE = 0.8;

    private SusanooRoom() {}

    /** Clear blocks over {@code entity}'s feet, up to {@code most}: the lowest of the roof over it and just beside it. */
    public static float above(LivingEntity entity, float most) {
        float room = most;
        for (int i = 0; i < 5; i++) {
            double x = entity.getX() + (i == 1 ? SIDE : i == 2 ? -SIDE : 0), z = entity.getZ() + (i == 3 ? SIDE : i == 4 ? -SIDE : 0);
            room = Math.min(room, column(entity.level(), x, entity.getY(), z, entity.getBbHeight(), room));
        }
        return room;
    }

    private static float column(Level level, double x, double y, double z, float from, float most) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int up = Mth.floor(from); up < most; up++) {
            at.set(x, y + 0.01 + up, z);
            BlockState state = level.getBlockState(at);
            if (!state.isAir() && !state.is(BlockTags.LEAVES) && !state.getCollisionShape(level, at).isEmpty()) {
                return Math.max(from, (float) (at.getY() - y));
            }
        }
        return most;
    }

    static boolean fits(LivingEntity entity, int stage) {
        return above(entity, HEIGHT[stage]) >= HEIGHT[stage] * GROW;
    }

    static boolean cramped(LivingEntity entity, int stage) {
        return above(entity, HEIGHT[stage]) < HEIGHT[stage] * KEEP;
    }
}
