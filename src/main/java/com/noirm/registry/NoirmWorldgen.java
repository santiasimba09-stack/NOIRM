package com.noirm.registry;

import com.mojang.serialization.Codec;
import com.noirm.Noirm;
import com.noirm.world.lands.ElderSeatPiece;
import com.noirm.world.lands.ElderSeatStructure;
import com.noirm.world.lands.LandBiomeSource;
import com.noirm.world.lands.LandDensity;
import com.noirm.world.lands.LandsChunkGenerator;
import com.noirm.world.lands.PlannedPlacement;
import com.noirm.world.lands.feature.ArchConfig;
import com.noirm.world.lands.feature.ClearOfPlanFilter;
import com.noirm.world.lands.feature.CliffVeinFeature;
import com.noirm.world.lands.feature.FallenLogFeature;
import com.noirm.world.lands.feature.LedgePathFeature;
import com.noirm.world.lands.feature.OasisFeature;
import com.noirm.world.lands.feature.RockArchFeature;
import com.noirm.world.lands.feature.StiltRuinFeature;
import com.noirm.world.lands.feature.VeinConfig;
import com.noirm.world.lands.feature.GiantLeafPlantFeature;
import com.noirm.world.lands.feature.LandmarkPlacement;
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
import net.minecraft.world.level.levelgen.feature.configurations.SimpleBlockConfiguration;
import net.minecraft.world.level.levelgen.placement.PlacementModifierType;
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
    private static final DeferredRegister<PlacementModifierType<?>> MODIFIERS = DeferredRegister.create(Registries.PLACEMENT_MODIFIER_TYPE, Noirm.MOD_ID);

    public static final RegistryObject<Codec<? extends DensityFunction>> LAND = DENSITY.register("land", LandDensity.CODEC::codec);
    public static final RegistryObject<Codec<? extends BiomeSource>> LANDS_BIOMES = BIOME_SOURCES.register("lands", () -> LandBiomeSource.CODEC);
    public static final RegistryObject<Codec<? extends ChunkGenerator>> LANDS_GENERATOR = GENERATORS.register("lands", () -> LandsChunkGenerator.CODEC);
    public static final RegistryObject<StructurePlacementType<PlannedPlacement>> PLANNED_PLACEMENT = PLACEMENTS.register("planned",
            () -> () -> PlannedPlacement.CODEC);
    public static final RegistryObject<StructureType<ElderSeatStructure>> ELDER_SEAT = TYPES.register("myoboku_elders",
            () -> () -> ElderSeatStructure.CODEC);
    public static final RegistryObject<StructurePieceType> ELDER_SEAT_PIECE = PIECES.register("myoboku_elders_piece",
            () -> (StructurePieceType.ContextlessType) ElderSeatPiece::new);

    public static final RegistryObject<StructureType<com.noirm.world.village.LonelyShrine>> LONELY_SHRINE = TYPES.register("lonely_shrine",
            () -> () -> com.noirm.world.village.LonelyShrine.CODEC);
    public static final RegistryObject<StructurePieceType> LONELY_SHRINE_PIECE = PIECES.register("lonely_shrine_piece",
            () -> (StructurePieceType.ContextlessType) com.noirm.world.village.LonelyShrine.Piece::new);

    public static final RegistryObject<StructureType<com.noirm.world.wild.WildTraining>> WILD_TRAINING = TYPES.register("wild_training",
            () -> () -> com.noirm.world.wild.WildTraining.CODEC);
    public static final RegistryObject<StructurePieceType> WILD_TRAINING_PIECE = PIECES.register("wild_training_piece",
            () -> (StructurePieceType.ContextlessType) com.noirm.world.wild.WildTraining.Piece::new);

    public static final RegistryObject<Feature<NoneFeatureConfiguration>> GIANT_TREE = FEATURES.register("giant_tree", GiantTreeFeature::new);
    public static final RegistryObject<Feature<SpireConfig>> ROCK_SPIRE = FEATURES.register("rock_spire", RockSpireFeature::new);
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> HORN_PILLAR = FEATURES.register("horn_pillar", HornPillarFeature::new);
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> GIANT_LEAF_PLANT = FEATURES.register("giant_leaf_plant", GiantLeafPlantFeature::new);
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> GIANT_MUSHROOM = FEATURES.register("giant_mushroom", GiantMushroomFeature::new);

    public static final RegistryObject<Feature<ArchConfig>> ROCK_ARCH = FEATURES.register("rock_arch", RockArchFeature::new);
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> OASIS = FEATURES.register("oasis", OasisFeature::new);
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> STILT_RUIN = FEATURES.register("stilt_ruin", StiltRuinFeature::new);
    public static final RegistryObject<Feature<NoneFeatureConfiguration>> FALLEN_LOG = FEATURES.register("fallen_log", FallenLogFeature::new);
    public static final RegistryObject<Feature<VeinConfig>> CLIFF_VEIN = FEATURES.register("cliff_vein", CliffVeinFeature::new);
    public static final RegistryObject<Feature<SimpleBlockConfiguration>> LEDGE_PATH = FEATURES.register("ledge_path", LedgePathFeature::new);

    public static final RegistryObject<PlacementModifierType<LandmarkPlacement.Modifier>> LANDMARK = MODIFIERS.register("landmark",
            () -> () -> LandmarkPlacement.Modifier.CODEC);
    public static final RegistryObject<PlacementModifierType<ClearOfPlanFilter>> CLEAR_OF_PLAN = MODIFIERS.register("clear_of_plan",
            () -> () -> ClearOfPlanFilter.CODEC);

    private NoirmWorldgen() {}

    public static void register(IEventBus modBus) {
        DENSITY.register(modBus);
        BIOME_SOURCES.register(modBus);
        GENERATORS.register(modBus);
        PLACEMENTS.register(modBus);
        TYPES.register(modBus);
        PIECES.register(modBus);
        FEATURES.register(modBus);
        MODIFIERS.register(modBus);
    }
}
