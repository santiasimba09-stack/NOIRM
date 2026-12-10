package com.noirm.world.falls;

import com.mojang.serialization.Codec;
import com.noirm.registry.NoirmStructures;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureType;

import java.util.Optional;

/**
 * The Falls of Truth (docs/WAVE_SCIENCE.md S2): a tall cliff with a wide curtain of water pouring into a pool, a stone
 * seat in the pool facing the falls, a hollow behind the curtain, and Taiko's hut, where the falls master lives.
 * Meditate facing the falls and your mind opens in seconds ({@code mind.MindWays}). Rare (one try every 56 chunks,
 * {@code worldgen/structure_set/falls_of_truth.json}), in hills, mountains and jungles
 * ({@code tags/worldgen/biome/has_structure/falls_of_truth.json}), never within {@value #MIN_DISTANCE} blocks of the
 * world's centre. Built in code by {@link FallsBuilder}, one {@link FallsPiece}. {@code /locate structure
 * noirm:falls_of_truth} finds it; {@code /noirm mind falls} builds one where you stand.
 */
public class FallsStructure extends Structure {
    public static final Codec<FallsStructure> CODEC = simpleCodec(FallsStructure::new);

    public static final int MIN_DISTANCE = 800;
    public static final int MAX_SLOPE = 14;
    private static final int[][] SAMPLES = {{0, 0}, {10, 0}, {-10, 0}, {0, 10}, {0, -10}, {7, 7}, {-7, -7}, {7, -7}, {-7, 7}};

    public FallsStructure(StructureSettings settings) {
        super(settings);
    }

    public static boolean farEnough(int x, int z) {
        return (long) x * x + (long) z * z >= (long) MIN_DISTANCE * MIN_DISTANCE;
    }

    @Override
    protected Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        ChunkPos chunk = context.chunkPos();
        int cx = chunk.getMiddleBlockX(), cz = chunk.getMiddleBlockZ();
        if (!farEnough(cx, cz)) {
            return Optional.empty();
        }
        int sea = context.chunkGenerator().getSeaLevel();
        int min = Integer.MAX_VALUE, max = Integer.MIN_VALUE, centre = 0;
        for (int i = 0; i < SAMPLES.length; i++) {
            int ground = ground(context, cx + SAMPLES[i][0], cz + SAMPLES[i][1]);
            if (ground == Integer.MIN_VALUE || ground <= sea) {
                return Optional.empty();
            }
            if (i == 0) {
                centre = ground;
            }
            min = Math.min(min, ground);
            max = Math.max(max, ground);
            if (max - min > MAX_SLOPE) {
                return Optional.empty();
            }
        }
        int floor = Math.max(min + 2, Math.min(centre, (min + max) / 2));
        BlockPos origin = new BlockPos(cx, floor, cz);
        long seed = context.random().nextLong();
        return Optional.of(new GenerationStub(origin, pieces -> pieces.addPiece(new FallsPiece(origin, seed))));
    }

    private static int ground(GenerationContext context, int x, int z) {
        var height = context.heightAccessor();
        NoiseColumn column = context.chunkGenerator().getBaseColumn(x, z, height, context.randomState());
        int surface = Integer.MIN_VALUE;
        for (int y = height.getMaxBuildHeight() - 1; y >= height.getMinBuildHeight(); y--) {
            BlockState state = column.getBlock(y);
            if (surface == Integer.MIN_VALUE && !state.isAir()) {
                surface = y + 1;
            }
            if (state.blocksMotion()) {
                return surface > y + 1 ? Integer.MIN_VALUE : y + 1;
            }
        }
        return Integer.MIN_VALUE;
    }

    @Override
    public StructureType<?> type() {
        return NoirmStructures.FALLS_OF_TRUTH.get();
    }
}
