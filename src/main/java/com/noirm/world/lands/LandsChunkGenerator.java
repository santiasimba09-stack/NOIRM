package com.noirm.world.lands;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.NoiseBasedChunkGenerator;
import net.minecraft.world.level.levelgen.NoiseGeneratorSettings;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.StructureSet;

import java.util.Set;

/**
 * The NOIRM world's generator ({@code "type": "noirm:lands"} in the {@code noirm:noirm} world preset):
 * vanilla's noise generator (so caves, ores, aquifers, mineshafts, strongholds and the End portal all
 * work as usual) with three changes:
 * <ul>
 *   <li>The structures that don't belong are left out: vanilla villages (ninja towns replace them)
 *   and NOIRM's randomly scattered villages (the {@link LandPlanner plan} places ours here).</li>
 *   <li>The world's {@link LandMap} is remembered by its level seed, for code that only has that.</li>
 *   <li>After a chunk's decoration, the roads through it are laid ({@link RoadCarver}).</li>
 * </ul>
 */
public final class LandsChunkGenerator extends NoiseBasedChunkGenerator {
    public static final Codec<LandsChunkGenerator> CODEC = RecordCodecBuilder.create(i -> i.group(
            BiomeSource.CODEC.fieldOf("biome_source").forGetter(ChunkGenerator::getBiomeSource),
            NoiseGeneratorSettings.CODEC.fieldOf("settings").forGetter(NoiseBasedChunkGenerator::generatorSettings)
    ).apply(i, i.stable(LandsChunkGenerator::new)));

    /** Structure sets left out of the NOIRM world. */
    public static final Set<ResourceKey<StructureSet>> LEFT_OUT = Set.of(
            set("minecraft", "villages"),
            set("noirm", "hidden_villages"),
            set("noirm", "hidden_village_wards"),
            set("noirm", "ninja_towns"),
            set("noirm", "ninja_settlements"));

    private static ResourceKey<StructureSet> set(String ns, String path) {
        return ResourceKey.create(Registries.STRUCTURE_SET, new ResourceLocation(ns, path));
    }

    public LandsChunkGenerator(BiomeSource biomes, Holder<NoiseGeneratorSettings> settings) {
        super(biomes, settings);
    }

    @Override
    protected Codec<? extends ChunkGenerator> codec() {
        return CODEC;
    }

    @Override
    public ChunkGeneratorStructureState createState(HolderLookup<StructureSet> sets, RandomState random, long seed) {
        LandMap map = LandDensity.mapOf(random);
        if (map != null) {
            LandMap.bind(seed, map);
        }
        HolderLookup<StructureSet> kept = new HolderLookup.Delegate<>(sets) {
            @Override
            public java.util.stream.Stream<Holder.Reference<StructureSet>> listElements() {
                return super.listElements().filter(h -> LEFT_OUT.stream().noneMatch(h::is));
            }
        };
        return ChunkGeneratorStructureState.createForNormal(random, seed, biomeSource, kept);
    }

    @Override
    public void applyBiomeDecoration(WorldGenLevel level, ChunkAccess chunk, StructureManager structures) {
        super.applyBiomeDecoration(level, chunk, structures);
        LandMap map = LandDensity.mapOf(level.getLevel().getChunkSource().randomState());
        if (map != null) {
            RoadCarver.carve(level, chunk, map);
        }
    }
}
