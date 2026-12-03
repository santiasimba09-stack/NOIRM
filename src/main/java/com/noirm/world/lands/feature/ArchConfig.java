package com.noirm.world.lands.feature;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.valueproviders.IntProvider;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.configurations.FeatureConfiguration;

import java.util.List;

/**
 * A rock arch's look: the rock bands from bottom to top ({@code palette}), the span between its feet,
 * its height, its thickness, and how flat its top is ({@code flat}: 1 a round arch, lower a flatter
 * natural bridge).
 */
public record ArchConfig(List<BlockState> palette, IntProvider span, IntProvider height, IntProvider thickness, float flat)
        implements FeatureConfiguration {
    public static final Codec<ArchConfig> CODEC = RecordCodecBuilder.create(i -> i.group(
            BlockState.CODEC.listOf().fieldOf("palette").forGetter(ArchConfig::palette),
            IntProvider.codec(6, 28).fieldOf("span").forGetter(ArchConfig::span),
            IntProvider.codec(6, 40).fieldOf("height").forGetter(ArchConfig::height),
            IntProvider.codec(2, 6).fieldOf("thickness").forGetter(ArchConfig::thickness),
            Codec.floatRange(0.2f, 1.5f).optionalFieldOf("flat", 1f).forGetter(ArchConfig::flat)
    ).apply(i, ArchConfig::new));
}
