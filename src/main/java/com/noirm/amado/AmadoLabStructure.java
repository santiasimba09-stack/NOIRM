package com.noirm.amado;

import com.mojang.serialization.Codec;
import com.noirm.registry.NoirmStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

/**
 * Amado's hidden lab (docs/WAVE_GENETICS.md, G2): rare (one try every 60 chunks,
 * {@code worldgen/structure_set/amado_labs.json}), in plains, savannas, deserts, badlands, hills and snowy land
 * ({@code tags/worldgen/biome/has_structure/amado_lab.json}), kept away from hidden villages and Orochimaru's hideouts by
 * the set's exclusion zone and from the world's centre. Built in code by {@link AmadoLabs#build}, one {@link AmadoLabPiece}.
 * {@code /locate structure noirm:amado_lab} finds it; villagers' rumours of a scientist point the way.
 */
public class AmadoLabStructure extends Structure {
    public static final Codec<AmadoLabStructure> CODEC = simpleCodec(AmadoLabStructure::new);
    public static final int MIN_DISTANCE = 800;

    public AmadoLabStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        ChunkPos chunk = context.chunkPos();
        int cx = chunk.getMiddleBlockX(), cz = chunk.getMiddleBlockZ();
        if ((long) cx * cx + (long) cz * cz < (long) MIN_DISTANCE * MIN_DISTANCE) {
            return Optional.empty();
        }
        int ground = context.chunkGenerator().getFirstOccupiedHeight(cx, cz, Heightmap.Types.WORLD_SURFACE_WG,
                context.heightAccessor(), context.randomState());
        int sea = context.chunkGenerator().getSeaLevel();
        if (ground <= sea + 1 || ground - AmadoLabs.DEPTH - AmadoLabs.LOWER - 8 < context.heightAccessor().getMinBuildHeight()) {
            return Optional.empty();
        }
        BlockPos origin = new BlockPos(cx, ground, cz);
        long seed = context.random().nextLong();
        return Optional.of(new GenerationStub(origin, pieces -> pieces.addPiece(new AmadoLabPiece(origin, seed))));
    }

    @Override
    public StructureType<?> type() {
        return NoirmStructures.AMADO_LAB.get();
    }
}
