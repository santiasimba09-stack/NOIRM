package com.noirm.world.lands.feature;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;
import net.minecraft.world.level.levelgen.feature.stateproviders.BlockStateProvider;

/** A vein showing in a cliff face: what it's made of and how long it runs. */
public record VeinConfig(BlockStateProvider vein, IntProvider length) implements FeatureConfiguration {
    public static final Codec<VeinConfig> CODEC = RecordCodecBuilder.create(i -> i.group(
            BlockStateProvider.CODEC.fieldOf("vein").forGetter(VeinConfig::vein),
            IntProvider.codec(2, 40).fieldOf("length").forGetter(VeinConfig::length)
    ).apply(i, VeinConfig::new));
}
