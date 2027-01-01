package com.senrigan.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noirm.world.lands.LandDensity;
import com.noirm.world.lands.LandsChunkGenerator;
import com.senrigan.atlas.Atlas;
import net.minecraft.Util;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.NoiseColumn;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.BiomeManager;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Beardifier;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.blending.Blender;

import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executor;

/**
 * Makes the new land ({@code "type": "senrigan:land"}). It keeps everything of NOIRM's own generator that is about places (villages,
 * roads, which structures belong), but the ground itself comes from {@link Builder} instead of Minecraft's terrain noise.
 */
public final class SenriganGenerator extends LandsChunkGenerator {
    public static final Codec<SenriganGenerator> CODEC = RecordCodecBuilder.create(i -> i.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(ChunkGenerator::getBiomeSource),
            NoiseGeneratorSettings.CODEC.fieldOf("settings").forGetter(NoiseBasedChunkGenerator::generatorSettings)
    ).apply(i, i.stable(SenriganGenerator::new)));

    private final Map<AtlasMap, Builder> builders = new ConcurrentHashMap<>();
    /** We lay the ores and the growth of the deep dark ourselves. */
    private final boolean lean;

    public SenriganGenerator(BiomeSource biomes, Holder<NoiseGeneratorSettings> settings) {
        super(biomes, settings);
        lean = Lean.make(this);
    }

    @Override
    protected Codec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    private Builder builder(AtlasMap map) {
        return builders.computeIfAbsent(map, m -> new Builder(m, lean));
    }

    public static AtlasMap map(RandomState random) {
        return LandDensity.mapOf(random) instanceof AtlasMap m ? m : AtlasMap.of(0, 1);
    }

    @Override
    public CompletableFuture<ChunkAccess> createBiomes(Executor executor, RandomState random, Blender blender, StructureManager structures, ChunkAccess chunk) {
        return CompletableFuture.supplyAsync(Util.wrapThreadWithTaskName("init_biomes", () -> {
            chunk.fillBiomesFromNoise(biomeSource, random.sampler());
            return chunk;
        }), Util.backgroundExecutor());
    }

    @Override
    public CompletableFuture<ChunkAccess> fillFromNoise(Executor executor, Blender blender, RandomState random, StructureManager structures, ChunkAccess chunk) {
        Builder builder = builder(map(random));
        return CompletableFuture.supplyAsync(Util.wrapThreadWithTaskName("wgen_fill_noise", () -> {
            boolean near = structures.startsForStructure(chunk.getPos(), s -> s.terrainAdaptation() != net.minecraft.world.level.levelgen.structure.TerrainAdjustment.NONE).size() > 0;
            builder.build(chunk, near ? Beardifier.forStructuresInChunk(structures, chunk.getPos()) : null, near,
                    structures.startsForStructure(chunk.getPos(), s -> s.step() == GenerationStep.Decoration.SURFACE_STRUCTURES).size() > 0);
            return chunk;
        }), Util.backgroundExecutor());
    }

    @Override
    public void buildSurface(WorldGenRegion region, StructureManager structures, RandomState random, ChunkAccess chunk) {
        // the Builder has done it
    }

    @Override
    public void applyCarvers(WorldGenRegion region, long seed, RandomState random, BiomeManager biomes, StructureManager structures, ChunkAccess chunk, GenerationStep.Carving step) {
        // and the caves
    }

    @Override
    public void applyBiomeDecoration(net.minecraft.world.level.WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {
        super.applyBiomeDecoration(level, chunk, structures);
        var pos = chunk.getPos();
        if (lean && structures.startsForStructure(pos, s -> s.step() == GenerationStep.Decoration.UNDERGROUND_DECORATION
                && s.terrainAdaptation() == net.minecraft.world.level.levelgen.structure.TerrainAdjustment.BEARD_BOX).size() > 0) {
            AtlasMap map = map(level.getLevel().getChunkSource().randomState());
            builder(map).sculk().creep(chunk, map);
        }
        com.senrigan.life.Masonry.dress(level, pos, structures, map(level.getLevel().getChunkSource().randomState()).column(pos.getMiddleBlockX(), pos.getMiddleBlockZ()).kind);
    }

    @Override
    public int getBaseHeight(int x, int z, Heightmap.Types type, LevelHeightAccessor level, RandomState random) {
        return Builder.surface(map(random).column(x, z), type == Heightmap.Types.WORLD_SURFACE_WG || type == Heightmap.Types.WORLD_SURFACE
                || type == Heightmap.Types.MOTION_BLOCKING || type == Heightmap.Types.MOTION_BLOCKING_NO_LEAVES);
    }

    @Override
    public NoiseColumn getBaseColumn(int x, int z, LevelHeightAccessor level, RandomState random) {
        Spot s = map(random).column(x, z);
        BlockState[] all = new BlockState[getGenDepth()];
        int low = getMinY(), top = s.top();
        for (int i = 0; i < all.length; i++) {
            int y = low + i;
            all[i] = (y <= top ? Blocks.STONE : s.wet() && y <= s.water ? Blocks.WATER : Blocks.AIR).defaultBlockState();
        }
        return new NoiseColumn(low, all);
    }

    @Override
    public void addDebugScreenInfo(List<String> list, RandomState random, net.minecraft.core.BlockPos pos) {
        Spot s = map(random).column(pos.getX(), pos.getZ());
        list.add("Senrigan: " + s.kind.id + ", " + s.terrain.name().toLowerCase(java.util.Locale.ROOT) + ", ground " + String.format(java.util.Locale.ROOT, "%.1f", s.height)
                + (s.wet() ? ", water " + s.water : ""));
    }

    @Override
    public int getSeaLevel() {
        return (int) Atlas.SEA;
    }
}
