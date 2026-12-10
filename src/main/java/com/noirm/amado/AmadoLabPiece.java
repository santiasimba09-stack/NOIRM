package com.noirm.amado;

import com.noirm.registry.NoirmStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/** The whole lab in one piece: its surface centre and seed; {@link AmadoLabs#build} runs per chunk, clipped. */
public class AmadoLabPiece extends StructurePiece {
    private final BlockPos origin;
    private final long seed;

    public AmadoLabPiece(BlockPos origin, long seed) {
        super(NoirmStructures.AMADO_LAB_PIECE.get(), 0, AmadoLabs.box(origin));
        this.origin = origin;
        this.seed = seed;
    }

    public AmadoLabPiece(CompoundTag tag) {
        super(NoirmStructures.AMADO_LAB_PIECE.get(), tag);
        this.origin = BlockPos.of(tag.getLong("Origin"));
        this.seed = tag.getLong("Seed");
    }

    public BlockPos origin() {
        return origin;
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putLong("Origin", origin.asLong());
        tag.putLong("Seed", seed);
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
                            BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
        AmadoLabs.build(level, chunkBox, origin, seed);
    }
}
