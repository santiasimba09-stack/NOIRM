package com.noirm.world.lands;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noirm.registry.NoirmWorldgen;
import net.minecraft.core.Vec3i;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement;
import net.minecraft.world.level.levelgen.structure.placement.RandomSpreadType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;

import java.util.Optional;

/**
 * Places a structure where the {@link LandPlanner} planned a settlement of one {@code role}
 * ({@code "type": "noirm:planned"} in a structure set). Only the NOIRM world has a plan: anywhere else
 * this never places anything.
 *
 * <p>It's a {@code random_spread} placement on a grid of {@link #SPACING}-chunk squares (each holds
 * at most one planned place of a role, the planner keeps them further apart), so {@code /locate} and
 * the hidden village's wards ({@code noirm:village_wards}) work with it unchanged.
 */
public final class PlannedPlacement extends RandomSpreadStructurePlacement {
    public static final int SPACING = 8;

    public static final Codec<PlannedPlacement> CODEC = RecordCodecBuilder.create(i -> placementCodec(i)
            .and(RoleCodec.CODEC.fieldOf("role").forGetter(p -> new RoleCodec(p.role)))
            .apply(i, (offset, method, frequency, salt, zone, role) -> new PlannedPlacement(offset, method, frequency, salt, zone, role.role())));

    /** The role as a codec-friendly value. */
    record RoleCodec(SettlementRole role) implements StringRepresentable {
        static final Codec<RoleCodec> CODEC = Codec.STRING.xmap(s -> new RoleCodec(SettlementRole.byId(s)), RoleCodec::getSerializedName);

        @Override
        public String getSerializedName() {
            return role.id;
        }
    }

    private final SettlementRole role;

    public PlannedPlacement(Vec3i offset, FrequencyReductionMethod method, float frequency, int salt, Optional<ExclusionZone> zone,
                            SettlementRole role) {
        super(offset, method, frequency, salt, zone, SPACING, 0, RandomSpreadType.LINEAR);
        this.role = role;
    }

    public SettlementRole role() {
        return role;
    }

    /** The planned place in the grid square holding chunk (x, z), or the square's corner if there's none (it never places). */
    @Override
    public ChunkPos getPotentialStructureChunk(long seed, int x, int z) {
        int rx = Math.floorDiv(x, SPACING), rz = Math.floorDiv(z, SPACING);
        LandMap map = LandMap.forLevelSeed(seed);
        if (map != null) {
            Settlement s = map.planner().settlementInSquare(role, rx * SPACING, rz * SPACING, SPACING);
            if (s != null) {
                return new ChunkPos(s.chunkX(), s.chunkZ());
            }
        }
        return new ChunkPos(rx * SPACING, rz * SPACING);
    }

    @Override
    protected boolean isPlacementChunk(ChunkGeneratorStructureState state, int x, int z) {
        LandMap map = LandDensity.mapOf(state.randomState());
        return map != null && map.planner().settlementAt(role, x, z) != null;
    }

    @Override
    public StructurePlacementType<?> type() {
        return NoirmWorldgen.PLANNED_PLACEMENT.get();
    }
}
