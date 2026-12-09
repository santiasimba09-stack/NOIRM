package com.noirm.orochimaru;

import com.mojang.serialization.Codec;
import com.noirm.registry.NoirmStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

/**
 * Orochimaru's hidden lab (wave "Orochimaru", docs/WAVE_OROCHIMARU.md): rare (one try every 56 chunks,
 * {@code worldgen/structure_set/snake_hideouts.json}), in remote forests, taiga, swamps, jungles and mountains
 * ({@code tags/worldgen/biome/has_structure/snake_hideout.json}), kept away from hidden villages by the set's exclusion
 * zone and from the world's centre. Built in code by {@link Hideouts#build}, one {@link HideoutPiece}.
 * {@code /locate structure noirm:snake_hideout} finds it; villagers' rumours of missing ninja point the way.
 */
public class HideoutStructure extends Structure {
    public static final Codec<HideoutStructure> CODEC = simpleCodec(HideoutStructure::new);
    public static final int MIN_DISTANCE = 600;

    public HideoutStructure(StructureSettings settings) {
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
        if (ground <= sea + 1 || ground - Hideouts.DEPTH - 6 < context.heightAccessor().getMinBuildHeight()) {
            return Optional.empty();
        }
        BlockPos origin = new BlockPos(cx, ground, cz);
        long seed = context.random().nextLong();
        return Optional.of(new GenerationStub(origin, pieces -> pieces.addPiece(new HideoutPiece(origin, seed))));
    }

    @Override
    public StructureType<?> type() {
        return NoirmStructures.SNAKE_HIDEOUT.get();
    }
}
