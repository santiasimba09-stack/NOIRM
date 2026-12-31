package com.noirm.world.village;

import com.mojang.serialization.Codec;
import com.noirm.registry.NoirmWorldgen;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;

/**
 * A Naka shrine that nobody sweeps any more, alone in a forest ({@code noirm:lonely_shrine}): for worlds whose villages stood
 * before the great clans had their quarters, and for whoever walks far. The same seven mats, the same way down.
 */
public final class LonelyShrine extends Structure {
    public static final Codec<LonelyShrine> CODEC = simpleCodec(LonelyShrine::new);
    static final int W = 17, D = 21;
    private static final int STEEP = 4;

    public LonelyShrine(StructureSettings settings) {
        super(settings);
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        int x = context.chunkPos().getMiddleBlockX(), z = context.chunkPos().getMiddleBlockZ(), low = Integer.MAX_VALUE, high = Integer.MIN_VALUE, sum = 0;
        for (int[] c : new int[][] {{0, 0}, {-8, -10}, {8, -10}, {-8, 10}, {8, 10}}) {
            int y = context.chunkGenerator().getFirstOccupiedHeight(x + c[0], z + c[1], Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
            int top = context.chunkGenerator().getFirstOccupiedHeight(x + c[0], z + c[1], Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
            if (top > y) {
                return Optional.empty(); // water
            }
            low = Math.min(low, y);
            high = Math.max(high, y);
            sum += y;
        }
        if (high - low > STEEP) {
            return Optional.empty();
        }
        BlockPos origin = new BlockPos(x, Math.round(sum / 5f) + 1, z);
        int turn = context.random().nextInt(4);
        return Optional.of(new GenerationStub(origin, pieces -> pieces.addPiece(new Piece(origin, turn))));
    }

    @Override
    public StructureType<?> type() {
        return NoirmWorldgen.LONELY_SHRINE.get();
    }

    /** Draws it, one chunk at a time. */
    public static final class Piece extends StructurePiece {
        private final BlockPos origin;
        private final int turn;

        Piece(BlockPos origin, int turn) {
            super(NoirmWorldgen.LONELY_SHRINE_PIECE.get(), 0, new BoundingBox(origin.getX() - 13, origin.getY() - 6, origin.getZ() - 13,
                    origin.getX() + 13, origin.getY() + 16, origin.getZ() + 13));
            this.origin = origin;
            this.turn = turn;
        }

        public Piece(CompoundTag tag) {
            super(NoirmWorldgen.LONELY_SHRINE_PIECE.get(), tag);
            this.origin = new BlockPos(tag.getInt("OX"), tag.getInt("OY"), tag.getInt("OZ"));
            this.turn = tag.getInt("Turn");
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putInt("OX", origin.getX());
            tag.putInt("OY", origin.getY());
            tag.putInt("OZ", origin.getZ());
            tag.putInt("Turn", turn);
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random, BoundingBox box, ChunkPos chunk, BlockPos pivot) {
            draw(new VillageCanvas(level, box, origin, Rotation.values()[turn]));
        }
    }

    /** The clearing, the shrine, and what the forest did to it since. */
    public static void draw(VillageCanvas canvas) {
        VillagePlan.Lot lot = new VillagePlan.Lot(VillagePlan.LotType.CLAN_COMPOUND, -W / 2, -D / 2, W / 2, D / 2, Direction.SOUTH, 1, 2, canvas.origin.asLong());
        LotFrame f = new LotFrame(canvas, VillagePalette.LEAF, lot);
        RandomSource r = RandomSource.create(canvas.origin.asLong());
        for (int u = 0; u < f.w; u++) {
            for (int v = 0; v < f.d; v++) {
                double edge = Math.max(Math.abs(u - f.w / 2) / (f.w / 2.0), Math.abs(v - f.d / 2) / (f.d / 2.0));
                int tall = edge > 0.9 ? 3 + r.nextInt(3) : 10;
                f.fill(u, 0, v, u, tall, v, Blocks.AIR);
                BlockState under = Blocks.DIRT.defaultBlockState();
                for (int y = -2; y >= -5; y--) {
                    if (f.get(u, y, v).isAir() || !f.get(u, y, v).getFluidState().isEmpty()) {
                        f.set(u, y, v, under);
                    }
                }
                int pick = r.nextInt(12);
                f.set(u, -1, v, pick < 6 ? Blocks.GRASS_BLOCK : pick < 9 ? Blocks.PODZOL : pick < 11 ? Blocks.MOSS_BLOCK : Blocks.COARSE_DIRT);
                if (edge > 0.55 && r.nextInt(5) == 0) {
                    f.set(u, 0, v, r.nextInt(3) == 0 ? Blocks.FERN : r.nextInt(2) == 0 ? Blocks.MOSS_CARPET : Blocks.GRASS);
                }
            }
        }
        ClanCompounds.nakaShrine(f, f.w / 2, 2);
        // the stones that prove one's strength, with the names of who lifted them (workout/WildPlaces)
        float[] kilos = {90, 320, 1200};
        for (int i = 0; i < 3; i++) {
            int u = f.w / 2 + 5 + (i == 1 ? 1 : 0), v = 13 + i * 3;
            f.fill(u, 0, v, u, 2, v, Blocks.AIR);
            f.set(u, -1, v, Blocks.POLISHED_ANDESITE);
            com.noirm.world.wild.WildTraining.stone(canvas, f.x(u, v), f.z(u, v), "stone", kilos[i], true);
            f.fill(u - 1, 0, v, u - 1, 1, v, Blocks.AIR);
            com.noirm.world.wild.WildTraining.sign(canvas, f.x(u - 1, v), f.z(u - 1, v), 4);
        }
        for (int i = 0; i < 26; i++) { // moss on the roof, vines of leaves over the walls
            int u = 2 + r.nextInt(f.w - 4), v = 1 + r.nextInt(12);
            for (int y = 12; y > 3; y--) {
                if (!f.get(u, y, v).isAir()) {
                    if (f.get(u, y + 1, v).isAir()) {
                        f.set(u, y + 1, v, Blocks.MOSS_CARPET);
                    }
                    break;
                }
            }
        }
    }
}
