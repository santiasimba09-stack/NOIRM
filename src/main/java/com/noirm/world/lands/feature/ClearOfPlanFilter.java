package com.noirm.world.lands.feature;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noirm.registry.NoirmWorldgen;
import com.noirm.world.lands.LandDensity;
import com.noirm.world.lands.LandMap;
import com.noirm.world.lands.LandPlan;
import com.noirm.world.lands.Road;
import com.noirm.world.lands.Settlement;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementFilter;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;

/**
 * Keeps a feature off the plan ({@code "type": "noirm:clear_of_plan", "margin": n}): nothing grows
 * within {@code margin} blocks of a road or of a settlement's levelled ground, so roads stay open and
 * villages have room. Outside a NOIRM world it lets everything through.
 */
public final class ClearOfPlanFilter extends PlacementFilter {
    public static final Codec<ClearOfPlanFilter> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.intRange(0, 64).fieldOf("margin").forGetter(f -> f.margin)
    ).apply(i, ClearOfPlanFilter::new));

    public final int margin;

    public ClearOfPlanFilter(int margin) {
        this.margin = margin;
    }

    @Override
    protected boolean shouldPlace(PlacementContext context, RandomSource random, BlockPos pos) {
        LandMap map = LandDensity.mapOf(context.getLevel());
        return map == null || clear(map, pos.getX(), pos.getZ(), margin);
    }

    /** Whether (x, z) is at least {@code margin} blocks from every road and settlement ground. */
    public static boolean clear(LandMap map, int x, int z, int margin) {
        for (LandPlan plan : map.plansAround(x, z)) {
            for (Settlement s : plan.settlements) {
                double reach = s.role().flat + margin;
                if (Math.abs(x - s.x()) <= reach && Math.abs(z - s.z()) <= reach && s.distanceTo(x, z) <= reach) {
                    return false;
                }
            }
            for (Road r : plan.roads) {
                if (r.touches(x, z, x, z, margin + r.width) && r.distance(x + 0.5, z + 0.5) <= r.width / 2.0 + margin) {
                    return false;
                }
            }
        }
        return true;
    }

    @Override
    public PlacementModifierType<?> type() {
        return NoirmWorldgen.CLEAR_OF_PLAN.get();
    }
}
