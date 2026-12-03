package com.noirm.world.lands;

import com.noirm.registry.NoirmBlocks;
import com.noirm.registry.NoirmWorldgen;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/** Builds the elders' seat ({@link ElderSeatStructure}), one chunk at a time. */
public class ElderSeatPiece extends StructurePiece {
    public static final int RADIUS = 11;

    private final BlockPos origin;
    private final int facing;

    public ElderSeatPiece(BlockPos origin, int facing) {
        super(NoirmWorldgen.ELDER_SEAT_PIECE.get(), 0, new BoundingBox(origin.getX() - RADIUS - 1, origin.getY() - 6, origin.getZ() - RADIUS - 1,
                origin.getX() + RADIUS + 1, origin.getY() + 20, origin.getZ() + RADIUS + 1));
        this.origin = origin;
        this.facing = facing;
    }

    public ElderSeatPiece(CompoundTag tag) {
        super(NoirmWorldgen.ELDER_SEAT_PIECE.get(), tag);
        this.origin = new BlockPos(tag.getInt("OX"), tag.getInt("OY"), tag.getInt("OZ"));
        this.facing = tag.getInt("Facing");
    }

    @Override
    protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
        tag.putInt("OX", origin.getX());
        tag.putInt("OY", origin.getY());
        tag.putInt("OZ", origin.getZ());
        tag.putInt("Facing", facing);
    }

    @Override
    public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox box,
                            ChunkPos chunk, BlockPos pivot) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        int y = origin.getY();
        double fx = Math.cos(facing * Math.PI / 2), fz = Math.sin(facing * Math.PI / 2);
        for (int dx = -RADIUS; dx <= RADIUS; dx++) {
            for (int dz = -RADIUS; dz <= RADIUS; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d > RADIUS + 0.5) {
                    continue;
                }
                int x = origin.getX() + dx, z = origin.getZ() + dz;
                // Clear above, fill below.
                for (int h = 0; h < 18; h++) {
                    set(level, box, pos.set(x, y + h, z), Blocks.AIR.defaultBlockState());
                }
                for (int h = 1; h <= 5; h++) {
                    pos.set(x, y - h, z);
                    if (box.isInside(pos) && !level.getBlockState(pos).isSolidRender(level, pos)) {
                        level.setBlock(pos, Blocks.SANDSTONE.defaultBlockState(), 2);
                    }
                }
                BlockState floor = d > RADIUS - 1.2 ? Blocks.CUT_SANDSTONE.defaultBlockState()
                        : d < 2.8 ? Blocks.WATER.defaultBlockState()
                        : d < 3.6 ? Blocks.CHISELED_SANDSTONE.defaultBlockState()
                        : (Math.floorMod(dx + dz, 4) == 0 ? Blocks.MOSS_BLOCK : Blocks.SMOOTH_SANDSTONE).defaultBlockState();
                set(level, box, pos.set(x, y - 1, z), floor);
                if (d < 2.8) {
                    set(level, box, pos.set(x, y - 2, z), Blocks.CLAY.defaultBlockState());
                }
                // Lantern pedestals round the rim.
                double angle = Math.atan2(dz, dx);
                if (d > RADIUS - 2.2 && d < RADIUS - 1.2 && Math.floorMod(Math.round(angle / (Math.PI / 4) * 100), 100) < 8) {
                    set(level, box, pos.set(x, y, z), Blocks.CHISELED_SANDSTONE.defaultBlockState());
                    set(level, box, pos.set(x, y + 1, z), Blocks.LANTERN.defaultBlockState());
                }
                // The seat: a raised dais at the back, facing the pond.
                double along = -(dx * fx + dz * fz), across = -dx * fz + dz * fx;
                if (along > 5 && along < 8.5 && Math.abs(across) < 3.5) {
                    set(level, box, pos.set(x, y, z), Blocks.SMOOTH_SANDSTONE.defaultBlockState());
                    if (along > 6.5) {
                        set(level, box, pos.set(x, y + 1, z), Blocks.SMOOTH_SANDSTONE.defaultBlockState());
                    }
                }
                // A giant leaf over it all, on a stalk behind the seat.
                if (d < 9 && Math.abs(along - 9) < 0.7 && Math.abs(across) < 0.7) {
                    for (int h = 0; h < 13; h++) {
                        set(level, box, pos.set(x, y + h, z), NoirmBlocks.MYOBOKU_STALK.get().defaultBlockState());
                    }
                }
                if (d < 9.5) {
                    int droop = (int) Math.round(-2.5 * (d * d) / 90.0);
                    set(level, box, pos.set(x, y + 13 + droop, z), NoirmBlocks.MYOBOKU_LEAF.get().defaultBlockState());
                }
            }
        }
    }

    private static void set(WorldGenLevel level, BoundingBox box, BlockPos pos, BlockState state) {
        if (box.isInside(pos)) {
            level.setBlock(pos, state, 2);
        }
    }
}
