package com.senrigan.world;

import com.google.common.base.Suppliers;
import com.senrigan.Senrigan;
import net.minecraft.core.Holder;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeGenerationSettings;
import net.minecraft.world.level.biome.FeatureSorter;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import java.util.function.Supplier;

/** Takes off a generator's list what {@link Veins} and {@link Sculk} lay themselves. Everything else a biome brings, other mods' ores too, stays. */
final class Lean {
    private static final String SETTINGS = "f_223021_", STEPS = "f_223020_";

    /** Whether it worked; if not, Minecraft goes on laying its ores and we lay none. */
    static boolean make(ChunkGenerator generator) {
        try {
            Map<Biome, BiomeGenerationSettings> kept = new ConcurrentHashMap<>();
            Function<Holder<Biome>, BiomeGenerationSettings> settings = b -> kept.computeIfAbsent(b.value(), k -> less(k.getGenerationSettings()));
            Supplier<List<FeatureSorter.StepFeatureData>> steps = Suppliers.memoize(() -> FeatureSorter.buildFeaturesPerStep(
                    List.copyOf(generator.getBiomeSource().possibleBiomes()), b -> settings.apply(b).features(), true));
            ObfuscationReflectionHelper.setPrivateValue(ChunkGenerator.class, generator, settings, SETTINGS);
            ObfuscationReflectionHelper.setPrivateValue(ChunkGenerator.class, generator, steps, STEPS);
            return true;
        } catch (RuntimeException e) {
            Senrigan.LOG.warn("Minecraft lays its own ores here", e);
            return false;
        }
    }

    private static BiomeGenerationSettings less(BiomeGenerationSettings all) {
        var some = new BiomeGenerationSettings.PlainBuilder();
        for (var stage : all.getCarvingStages()) {
            all.getCarvers(stage).forEach(c -> some.addCarver(stage, c));
        }
        int step = 0;
        for (var list : all.features()) {
            for (Holder<PlacedFeature> f : list) {
                if (!ours(f)) {
                    some.addFeature(step, f);
                }
            }
            step++;
        }
        return some.build();
    }

    private static boolean ours(Holder<PlacedFeature> f) {
        ResourceLocation id = f.unwrapKey().map(k -> k.location()).orElse(null);
        return id != null && id.getNamespace().equals("minecraft") && (Veins.STAND_FOR.contains(id.getPath()) || Sculk.STAND_FOR.contains(id.getPath()));
    }

    private Lean() {}
}
