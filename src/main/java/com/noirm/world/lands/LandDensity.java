package com.noirm.world.lands;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noirm.registry.NoirmWorldgen;
import net.minecraft.util.KeyDispatchDataCodec;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.levelgen.DensityFunction;
import net.minecraft.world.level.levelgen.RandomState;

/**
 * The land map inside Minecraft's terrain recipe ({@code "type": "noirm:land"} in
 * {@code data/noirm/worldgen/density_function/lands/*.json} and the {@code noirm:lands} noise settings).
 *
 * <p>Each one gives one number per column from the {@link LandMap}: the ground's height
 * ({@code offset}, in vanilla's units), how smooth it is ({@code factor}), how spiky
 * ({@code jaggedness}), whether it's good land to spawn on ({@code continents}), or nothing at all
 * ({@code probe}: it sits in the router's temperature slot so the biome source and the structure
 * placements can find the world's land map through the {@link Climate.Sampler}).
 *
 * <p><b>The seed:</b> density functions never see the world seed, only seeded noises. So each holds
 * the {@code noirm:land_seed} noise and, once Minecraft has seeded it, reads a few values from it and
 * turns them into the land map's seed: the same world seed always gives the same lands.
 */
public final class LandDensity implements DensityFunction.SimpleFunction {
    public enum Channel implements StringRepresentable {
        OFFSET, FACTOR, JAGGEDNESS, CONTINENTS, PROBE;

        public static final Codec<Channel> CODEC = StringRepresentable.fromEnum(Channel::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final KeyDispatchDataCodec<LandDensity> CODEC = KeyDispatchDataCodec.of(RecordCodecBuilder.mapCodec(i -> i.group(
            NoiseHolder.CODEC.fieldOf("noise").forGetter(d -> d.noise),
            Channel.CODEC.fieldOf("channel").forGetter(d -> d.channel),
            com.mojang.serialization.Codec.STRING.optionalFieldOf("map", "classic").forGetter(d -> d.kind)
    ).apply(i, LandDensity::new)));

    /** One block of height in vanilla's depth units (the gradient runs from 1.5 at y -64 to -1.5 at y 320). */
    public static final double PER_BLOCK = 3.0 / 384.0;

    private final NoiseHolder noise;
    private final Channel channel;
    /** Which kind of map ({@link LandMap#MAKERS}). */
    private final String kind;
    private volatile LandMap map;

    public LandDensity(NoiseHolder noise, Channel channel, String kind) {
        this.noise = noise;
        this.channel = channel;
        this.kind = kind;
    }

    /** The land map this function draws from (built from its seeded noise). */
    public LandMap map() {
        LandMap m = map;
        if (m == null) {
            m = LandMap.MAKERS.getOrDefault(kind, LandMap::of).apply(seedOf(noise));
            map = m;
        }
        return m;
    }

    /** A land seed read from a seeded noise (0 if it isn't seeded yet). */
    public static long seedOf(NoiseHolder holder) {
        if (holder.noise() == null) {
            return 0;
        }
        long seed = 0x4E4F49524DL; // "NOIRM"
        for (int i = 0; i < 4; i++) {
            double v = holder.getValue(1000.5 + i * 7919.25, 0, -2000.25 + i * 104729.5);
            seed = LandMap.mix(seed ^ Double.doubleToLongBits(v));
        }
        return seed;
    }

    /** The land map of a world's terrain noise, or null if the world isn't a NOIRM world. */
    public static LandMap mapOf(Climate.Sampler sampler) {
        return sampler != null && sampler.temperature() instanceof LandDensity d ? d.map() : null;
    }

    public static LandMap mapOf(RandomState state) {
        return state == null ? null : mapOf(state.sampler());
    }

    /** A map a test sandbox generates chunks with on this thread (its region's level is the test world). */
    public static final ThreadLocal<LandMap> SANDBOX = new ThreadLocal<>();

    /** The land map of the world a feature or decoration step is generating, or null outside a NOIRM world. */
    public static LandMap mapOf(net.minecraft.world.level.WorldGenLevel level) {
        LandMap sandbox = SANDBOX.get();
        return sandbox != null ? sandbox : mapOf(level.getLevel().getChunkSource().randomState());
    }

    @Override
    public double compute(FunctionContext context) {
        if (channel == Channel.PROBE) {
            return 0;
        }
        LandMap.Column c = map().column(context.blockX(), context.blockZ());
        return switch (channel) {
            case OFFSET -> (c.height - 128) * PER_BLOCK;
            case FACTOR -> c.factor;
            case JAGGEDNESS -> c.jagged;
            case CONTINENTS -> c.height < LandMap.SEA_LEVEL + 2 ? -1 : c.has(LandMap.SITE) ? -0.5 : c.neutral() ? 1 : 0.4;
            case PROBE -> 0;
        };
    }

    @Override
    public DensityFunction mapAll(Visitor visitor) {
        return visitor.apply(new LandDensity(visitor.visitNoise(noise), channel, kind));
    }

    /** The old land ends at y 320; the others may go higher. */
    private boolean tall() {
        return !kind.equals("classic");
    }

    @Override
    public double minValue() {
        return channel == Channel.OFFSET ? tall() ? -2 : -1.5 : channel == Channel.CONTINENTS ? -1 : 0;
    }

    @Override
    public double maxValue() {
        return switch (channel) {
            case OFFSET -> tall() ? 3.2 : 1.5;
            case FACTOR -> 20;
            case JAGGEDNESS, CONTINENTS -> 1;
            case PROBE -> 0;
        };
    }

    @Override
    public KeyDispatchDataCodec<? extends DensityFunction> codec() {
        return CODEC;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof LandDensity d && d.channel == channel && d.kind.equals(kind) && d.noise.equals(noise);
    }

    @Override
    public int hashCode() {
        return noise.hashCode() * 31 + channel.hashCode();
    }
}
