package com.noirm.rinnegan;

import com.noirm.world.village.BuiltVillages;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.ai.village.poi.PoiManager;
import net.minecraft.world.entity.ai.village.poi.PoiTypes;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Something falls out of the sky, or gathers in it, over people's houses: somebody runs to the bells (docs/WAVE_RINNEGAN_2.md, answer 30). */
final class AlarmBells {
    private static final int EVERY = 13;
    /** Until when the bells of a village are being rung. */
    private static final Map<BlockPos, Long> RINGS = new HashMap<>();

    private AlarmBells() {}

    /** The bells of the village at or near {@code at} (within {@code reach}) are rung for {@code ticks}. Called again and again while it lasts. */
    static void ring(ServerLevel level, Vec3 at, int reach, int ticks) {
        BlockPos pos = BlockPos.containing(at);
        BuiltVillages all = BuiltVillages.of(level);
        BuiltVillages.Entry village = all.at(pos);
        village = village == null ? all.nearest(pos, reach) : village;
        BlockPos middle = village != null ? village.centre()
                : level.getPoiManager().findClosest(t -> t.is(PoiTypes.MEETING), pos, reach, PoiManager.Occupancy.ANY).orElse(null);
        if (middle == null) {
            return;
        }
        long now = level.getGameTime();
        Long before = RINGS.put(middle, now + ticks);
        if (before == null || before < now) {
            swing(level, middle, village == null ? 48 : village.radius() + 12, 0);
        }
    }

    private static void swing(ServerLevel level, BlockPos middle, int wide, int nth) {
        Long until = RINGS.get(middle);
        if (until == null || until < level.getGameTime() || until - level.getGameTime() > 2400) {
            RINGS.remove(middle);
            return;
        }
        List<BlockPos> bells = level.getPoiManager().findAll(t -> t.is(PoiTypes.MEETING), p -> true, middle, wide, PoiManager.Occupancy.ANY).toList();
        for (BlockPos bell : bells) {
            BlockState state = level.getBlockState(bell);
            if (state.getBlock() instanceof BellBlock block) {
                block.attemptToRing(level, bell, state.getValue(BellBlock.FACING));
            }
        }
        // one deep one that carries over the roofs, and past them
        level.playSound(null, middle.getX() + 0.5, middle.getY() + 12, middle.getZ() + 0.5, SoundEvents.BELL_BLOCK, SoundSource.BLOCKS, 5f, nth % 2 == 0 ? 0.62f : 0.7f);
        RinneClock.later(level, EVERY, () -> swing(level, middle, wide, nth + 1));
    }
}
