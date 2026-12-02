package com.noirm.world.lands;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderGetter;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.RegistryOps;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.biome.Climate;

import java.util.Arrays;
import java.util.stream.Stream;

/**
 * The NOIRM world's biomes ({@code "type": "noirm:lands"}): each column's biome comes from its land
 * on the {@link LandMap} ({@link LandBiome#at}), never from vanilla's climate noises. The map is found
 * through the sampler (see {@link LandDensity}).
 */
public final class LandBiomeSource extends BiomeSource {
    public static final Codec<LandBiomeSource> CODEC = RecordCodecBuilder.create(i -> i.group(
            RegistryOps.retrieveGetter(Registries.BIOME)
    ).apply(i, i.stable(LandBiomeSource::new)));

    private final Holder<Biome>[] biomes;

    @SuppressWarnings("unchecked")
    public LandBiomeSource(HolderGetter<Biome> getter) {
        LandBiome[] all = LandBiome.values();
        biomes = new Holder[all.length];
        for (int i = 0; i < all.length; i++) {
            biomes[i] = getter.getOrThrow(ResourceKey.create(Registries.BIOME, new ResourceLocation(all[i].id)));
        }
    }

    @Override
    protected Codec<? extends BiomeSource> codec() {
        return CODEC;
    }

    @Override
    protected Stream<Holder<Biome>> collectPossibleBiomes() {
        return Arrays.stream(biomes);
    }

    public Holder<Biome> biome(LandBiome biome) {
        return biomes[biome.ordinal()];
    }

    @Override
    public Holder<Biome> getNoiseBiome(int qx, int qy, int qz, Climate.Sampler sampler) {
        LandMap map = LandDensity.mapOf(sampler);
        if (map == null) {
            map = LandMap.of(0);
        }
        int x = qx << 2, z = qz << 2;
        return biomes[LandBiome.at(map, map.column(x, z), qy << 2).ordinal()];
    }
}
