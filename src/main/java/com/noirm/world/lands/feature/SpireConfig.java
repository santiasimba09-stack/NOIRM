package com.noirm.world.lands.feature;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;

import java.util.Optional;

/**
 * A rock spire's blocks (the body, and the bands and cap) and its size. Optional extras: a wider flat
 * {@code cap} on top (a wind-carved hoodoo), the chance of a {@code ledge} path spiralling up around it,
 * and {@code vein} blocks showing in its skin ({@code vein_chance} per block: crystal, ore, fulgurite).
 */
public record SpireConfig(BlockStateProvider body, BlockStateProvider band, IntProvider height, IntProvider radius, int cap, float ledge,
                          Optional<BlockStateProvider> vein, float veinChance) implements FeatureConfiguration {
    public static final Codec<SpireConfig> CODEC = RecordCodecBuilder.create(i -> i.group(
            BlockStateProvider.CODEC.fieldOf("body").forGetter(SpireConfig::body),
            BlockStateProvider.CODEC.fieldOf("band").forGetter(SpireConfig::band),
            IntProvider.codec(4, 80).fieldOf("height").forGetter(SpireConfig::height),
            IntProvider.codec(1, 8).fieldOf("radius").forGetter(SpireConfig::radius),
            Codec.intRange(0, 4).optionalFieldOf("cap", 0).forGetter(SpireConfig::cap),
            Codec.floatRange(0, 1).optionalFieldOf("ledge", 0f).forGetter(SpireConfig::ledge),
            BlockStateProvider.CODEC.optionalFieldOf("vein").forGetter(SpireConfig::vein),
            Codec.floatRange(0, 1).optionalFieldOf("vein_chance", 0f).forGetter(SpireConfig::veinChance)
    ).apply(i, SpireConfig::new));
}
