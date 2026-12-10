package com.noirm.world.falls;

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

/** The Falls of Truth in one piece: {@link #postProcess} runs {@link FallsBuilder} once per chunk, clipped to it. */
public class FallsPiece extends StructurePiece {
    private final BlockPos origin;
    private final long seed;

    public FallsPiece(BlockPos origin, long seed) {
        super(NoirmStructures.FALLS_PIECE.get(), 0, FallsBuilder.box(origin));
        this.origin = origin;
        this.seed = seed;
    }

    public FallsPiece(CompoundTag tag) {
        super(NoirmStructures.FALLS_PIECE.get(), tag);
        this.origin = BlockPos.of(tag.getLong("Origin"));
        this.seed = tag.getLong("Seed");
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putLong("Origin", origin.asLong());
        tag.putLong("Seed", seed);
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
                            BoundingBox chunkBox, ChunkPos chunkPos, BlockPos pivot) {
        FallsBuilder.build(level, chunkBox, origin, seed, true);
    }
}
