package com.noirm.registry;

import com.mojang.serialization.Codec;
import com.noirm.Noirm;
import com.noirm.world.lands.ElderSeatPiece;
import com.noirm.world.lands.ElderSeatStructure;
import com.noirm.world.lands.LandBiomeSource;
import com.noirm.world.lands.LandDensity;
import com.noirm.world.lands.LandsChunkGenerator;
import com.noirm.world.lands.PlannedPlacement;
import com.noirm.world.lands.feature.GiantLeafPlantFeature;
import com.noirm.world.lands.feature.GiantMushroomFeature;
import com.noirm.world.lands.feature.GiantTreeFeature;
import com.noirm.world.lands.feature.HornPillarFeature;
import com.noirm.world.lands.feature.RockSpireFeature;
import com.noirm.world.lands.feature.SpireConfig;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.levelgen.structure.placement.StructurePlacementType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

/**
 * The NOIRM world type's code pieces (world wave 1): the land map's density function, biome source
 * and generator, the planned-settlement placement, the elders' seat and the land features. The world
 * preset, noise settings, biomes and structure sets that use them are data
 * ({@code data/noirm/worldgen/}); see {@code docs/WORLDGEN.md}.
 */
public final class NoirmWorldgen {
    private static final DeferredRegister<Codec<? extends DensityFunction>> DENSITY = DeferredRegister.create(Registries.DENSITY_FUNCTION_TYPE, Noirm.MOD_ID);
    private static final DeferredRegister<Codec<? extends BiomeSource>> BIOME_SOURCES = DeferredRegister.create(Registries.BIOME_SOURCE, Noirm.MOD_ID);
    private static final DeferredRegister<Codec<? extends ChunkGenerator>> GENERATORS = DeferredRegister.create(Registries.CHUNK_GENERATOR, Noirm.MOD_ID);
    private static final DeferredRegister<StructurePlacementType<?>> PLACEMENTS = DeferredRegister.create(Registries.STRUCTURE_PLACEMENT, Noirm.MOD_ID);
    private static final DeferredRegister<StructureType<?>> TYPES = DeferredRegister.create(Registries.STRUCTURE_TYPE, Noirm.MOD_ID);
    private static final DeferredRegister<StructurePieceType> PIECES = DeferredRegister.create(Registries.STRUCTURE_PIECE, Noirm.MOD_ID);
    private static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, Noirm.MOD_ID);

    public static final RegistryObject<Codec<? extends DensityFunction>> LAND = DENSITY.register("land", LandDensity.CODEC::codec);
    public static final RegistryObject<Codec<? extends BiomeSource>> LANDS_BIOMES = BIOME_SOURCES.register("lands", () -> LandBiomeSource.CODEC);
    public static final RegistryObject<Codec<? extends ChunkGenerator>> LANDS_GENERATOR = GENERATORS.register("lands", () -> LandsChunkGenerator.CODEC);
    public static final RegistryObject<StructurePlacementType<PlannedPlacement>> PLANNED_PLACEMENT = PLACEMENTS.register("planned",
            () -> () -> PlannedPlacement.CODEC);
    public static final RegistryObject<StructureType<ElderSeatStructure>> ELDER_SEAT = TYPES.register("myoboku_elders",
            () -> () -> ElderSeatStructure.CODEC);
    public static final RegistryObject<StructurePieceType> ELDER_SEAT_PIECE = PIECES.register("myoboku_elders_piece",
            () -> (StructurePieceType.ContextlessType) ElderSeatPiece::new);

    public static final RegistryObject<Feature<NoneFeatureConfiguration>> GIANT_TREE = FEATURES.register("giant_tree", GiantTreeFeature::new);
    public static final RegistryObject<Feature<SpireConfig>> ROCK_SPIRE = FEATURES.register("rock_spire", RockSpireFeature::new);
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> HORN_PILLAR = FEATURES.register("horn_pillar", HornPillarFeature::new);
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> GIANT_LEAF_PLANT = FEATURES.register("giant_leaf_plant", GiantLeafPlantFeature::new);
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> GIANT_MUSHROOM = FEATURES.register("giant_mushroom", GiantMushroomFeature::new);

    private NoirmWorldgen() {}

    public static void register(IEventBus modBus) {
        DENSITY.register(modBus);
        BIOME_SOURCES.register(modBus);
        GENERATORS.register(modBus);
        PLACEMENTS.register(modBus);
        TYPES.register(modBus);
        PIECES.register(modBus);
        FEATURES.register(modBus);
    }
}
