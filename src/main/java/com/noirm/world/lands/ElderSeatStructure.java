package com.noirm.world.lands;

import com.mojang.serialization.Codec;
import com.noirm.registry.NoirmWorldgen;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

/**
 * Mount Myōboku's elders' seat ({@code noirm:myoboku_elders}): a round sandstone terrace with a pond,
 * lantern pedestals, a raised seat for the Great Toad Sage and a giant leaf over it, in the middle of
 * each Myōboku region. Placed only where the plan put one ({@code noirm:planned}, role {@code elders}).
 *
 * <p><b>Hook for the masters wave:</b> the elder toads and the Sage training come later; they find
 * this place with {@code /locate structure noirm:myoboku_elders} or {@link LandPlanner} (role ELDERS).
 */
public class ElderSeatStructure extends Structure {
    public static final Codec<ElderSeatStructure> CODEC = simpleCodec(ElderSeatStructure::new);

    public ElderSeatStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        LandMap map = LandDensity.mapOf(context.randomState());
        if (map == null) {
            return Optional.empty();
        }
        Settlement s = map.planner().settlementAt(SettlementRole.ELDERS, context.chunkPos().x, context.chunkPos().z);
        if (s == null) {
            return Optional.empty();
        }
        BlockPos origin = new BlockPos(s.x(), s.y(), s.z());
        return Optional.of(new GenerationStub(origin, pieces -> pieces.addPiece(new ElderSeatPiece(origin, s.facing()))));
    }

    @Override
    public StructureType<?> type() {
        return NoirmWorldgen.ELDER_SEAT.get();
    }
}
