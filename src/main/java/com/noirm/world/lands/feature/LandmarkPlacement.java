package com.noirm.world.lands.feature;

import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noirm.registry.NoirmWorldgen;
import com.noirm.world.lands.LandMap;
import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.placement.PlacementContext;
import net.minecraft.world.level.levelgen.placement.PlacementModifier;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;

import java.util.stream.Stream;

/**
 * Keeps landmarks apart ({@code "type": "noirm:landmark"}): the world is cut into cells of
 * {@code cell}×{@code cell} chunks, and each cell holds at most one landmark of a group (the features
 * that share a {@code salt}). A cell belongs to one of the group's {@code slots} (a feature takes
 * {@code weight} of them, from {@code slot} on), picks one of its chunks away from its far edges, and
 * builds there with the given {@code chance}. So every landmark has open ground around it, never a wall
 * of them. Put it first in a placement list (it runs once per chunk).
 */
public record LandmarkPlacement(int cell, int salt, int slot, int weight, int slots, float chance) {
    public static final MapCodec<LandmarkPlacement> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.intRange(1, 16).fieldOf("cell").forGetter(LandmarkPlacement::cell),
            Codec.INT.fieldOf("salt").forGetter(LandmarkPlacement::salt),
            Codec.intRange(0, 63).optionalFieldOf("slot", 0).forGetter(LandmarkPlacement::slot),
            Codec.intRange(1, 64).optionalFieldOf("weight", 1).forGetter(LandmarkPlacement::weight),
            Codec.intRange(1, 64).optionalFieldOf("slots", 1).forGetter(LandmarkPlacement::slots),
            Codec.floatRange(0, 1).optionalFieldOf("chance", 1f).forGetter(LandmarkPlacement::chance)
    ).apply(i, LandmarkPlacement::new));
    public static final Codec<LandmarkPlacement> CODEC = MAP_CODEC.codec();

    /** Whether the chunk (cx, cz) holds this feature's landmark (pure: the same answer every time). */
    public boolean holds(int cx, int cz) {
        int gx = Math.floorDiv(cx, cell), gz = Math.floorDiv(cz, cell);
        long h = LandMap.mix(gx * 341873128712L + gz * 132897987541L + salt * 0x9E3779B97F4A7C15L);
        int owner = (int) Math.floorMod(h, slots);
        if (owner < slot || owner >= slot + weight) {
            return false;
        }
        // Pick a chunk inside the cell, away from its last row and column, so neighbouring cells' picks keep a gap.
        int range = cell >= 3 ? cell - 1 : cell;
        int px = (int) Math.floorMod(h >>> 12, range), pz = (int) Math.floorMod(h >>> 24, range);
        if (cx - gx * cell != px || cz - gz * cell != pz) {
            return false;
        }
        return ((h >>> 40) & 0xFFFF) / 65536f < chance;
    }

    public static final class Modifier extends PlacementModifier {
        public static final Codec<Modifier> CODEC = MAP_CODEC.xmap(Modifier::new, m -> m.rule).codec();
        public final LandmarkPlacement rule;

        Modifier(LandmarkPlacement rule) {
            this.rule = rule;
        }

        @Override
        public Stream<BlockPos> getPositions(PlacementContext context, RandomSource random, BlockPos pos) {
            return rule.holds(pos.getX() >> 4, pos.getZ() >> 4) ? Stream.of(pos) : Stream.empty();
        }

        @Override
        public PlacementModifierType<?> type() {
            return NoirmWorldgen.LANDMARK.get();
        }
    }
}
