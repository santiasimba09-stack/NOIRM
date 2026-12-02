package com.noirm.world.lands.feature;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;

/** A rock spire's blocks (the body, and the bands and cap) and its size. */
public record SpireConfig(BlockStateProvider body, BlockStateProvider band, IntProvider height, IntProvider radius) implements FeatureConfiguration {
    public static final Codec<SpireConfig> CODEC = RecordCodecBuilder.create(i -> i.group(
            BlockStateProvider.CODEC.fieldOf("body").forGetter(SpireConfig::body),
            BlockStateProvider.CODEC.fieldOf("band").forGetter(SpireConfig::band),
            IntProvider.codec(4, 80).fieldOf("height").forGetter(SpireConfig::height),
            IntProvider.codec(1, 8).fieldOf("radius").forGetter(SpireConfig::radius)
    ).apply(i, SpireConfig::new));
}
