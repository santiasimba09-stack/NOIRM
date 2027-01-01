package com.senrigan.world;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noirm.world.lands.LandDensity;
import com.noirm.world.lands.LandKind;
import com.senrigan.Senrigan;
import com.senrigan.atlas.Ground;
import com.senrigan.atlas.Terrain;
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
import java.util.Locale;
import java.util.stream.Stream;

/** Which biome lies where: the country of each column, its waters, coasts, snow and caves ({@code "type": "senrigan:land"}). */
public final class SenriganBiomes extends BiomeSource {
    public static final Codec<SenriganBiomes> CODEC = RecordCodecBuilder.create(i -> i.group(RegistryOps.retrieveGetter(Registries.BIOME)).apply(i, i.stable(SenriganBiomes::new)));

    private static final Terrain[] LANDS = Terrain.values();
    private static final int SEA = LANDS.length, SEA_WARM = SEA + 1, SEA_COLD = SEA + 2, SEA_MIST = SEA + 3, COAST = SEA + 4, COAST_COLD = SEA + 5,
            RIVER = SEA + 6, RIVER_COLD = SEA + 7, SNOW = SEA + 8, TOADS = SEA + 9, LUSH = SEA + 10, DRIP = SEA + 11, DARK = SEA + 12, ALL = SEA + 13;

    private final Holder<Biome>[] biomes;

    /** The name of every biome here, in the order {@link #surface} counts them. */
    public static String[] names() {
        String[] out = new String[ALL];
        for (int i = 0; i < ALL; i++) {
            out[i] = id(i).toString();
        }
        return out;
    }

    private static final String[] MORE = {"sea", "sea_warm", "sea_cold", "sea_mist", "coast", "coast_cold", "river", "river_cold", "snow_peaks"};

    private static ResourceLocation id(int i) {
        return i < SEA ? Senrigan.id(LANDS[i].name().toLowerCase(Locale.ROOT)) : i < TOADS ? Senrigan.id(MORE[i - SEA])
                : i == TOADS ? new ResourceLocation("noirm", "myoboku") : new ResourceLocation(i == LUSH ? "lush_caves" : i == DRIP ? "dripstone_caves" : "deep_dark");
    }

    @SuppressWarnings("unchecked")
    public SenriganBiomes(HolderGetter<Biome> getter) {
        biomes = new Holder[ALL];
        for (int i = 0; i < ALL; i++) {
            ResourceLocation id = id(i);
            biomes[i] = getter.getOrThrow(ResourceKey.create(Registries.BIOME, id));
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

    @Override
    public Holder<Biome> getNoiseBiome(int qx, int qy, int qz, Climate.Sampler sampler) {
        AtlasMap map = LandDensity.mapOf(sampler) instanceof AtlasMap m ? m : AtlasMap.of(0, 1);
        return biomes[at(map.column((qx << 2) + 2, (qz << 2) + 2), qy << 2, map.make)];
    }

    static boolean cold(Terrain t) {
        return switch (t) {
            case IRON_SNOW, FROST_PINES, FAR_SNOW -> true;
            default -> false;
        };
    }

    /** The deep dark's highest block under a spot, or the world's floor where there is none: under all rough country, on newer land only in some regions. */
    static int darkFrom(Spot s, int make) {
        boolean dark = s.rough > .28 && !s.on(Ground.SEA) && (make < 2 || Math.floorMod(s.region * 13 + 5, 10) < 3);
        return dark ? Math.min(-23, (int) Math.ceil(s.height - 34) - 1) : -64;
    }

    static int at(Spot s, int y, int make) {
        if (y < s.height - 34 && !s.on(Ground.SEA)) {
            if (y < -22 && darkFrom(s, make) > -64) {
                return DARK;
            }
            // Caves of their own kind lie under whole regions: green ones under wet countries, dripping stone under dry ones.
            int k = Math.floorMod(s.region * 7 + (y < 0 ? 3 : 0), 5);
            if (k < 2) {
                return s.terrain.wet >= .8 ? LUSH : DRIP;
            }
        }
        return surface(s);
    }

    static int surface(Spot s) {
        if (s.on(Shapes.MYOBOKU)) {
            return TOADS;
        }
        Terrain t = s.terrain;
        if (s.on(Ground.SEA)) {
            return cold(t) ? SEA_COLD : t.land == LandKind.WATER ? SEA_MIST : t.land == LandKind.WIND || t == Terrain.FAR_JUNGLE || t == Terrain.FAR_SAVANNA ? SEA_WARM : SEA;
        }
        if (s.on(Ground.RIVER) && s.half > 5) {
            return cold(t) ? RIVER_COLD : RIVER;
        }
        if (s.on(Ground.SHORE) && t != Terrain.TIDE_MARSH) {
            return cold(t) ? COAST_COLD : COAST;
        }
        return s.height > snow(t) ? SNOW : t.ordinal();
    }

    /** From this height on snow stays lying and water freezes in a biome: the game's own rule, from the temperatures in our biome files. */
    static int freezes(int biome) {
        if (biome == SNOW || biome == SEA_COLD || biome == RIVER_COLD || biome == COAST_COLD) {
            return -64;
        }
        return biome >= Terrain.values().length ? 1000 : switch (Terrain.values()[biome]) {
            case IRON_SNOW, FROST_PINES, FAR_SNOW -> -64;
            case STORM_PEAKS -> 104;
            case FAR_TAIGA -> 160;
            case CLOUD_MEADOWS -> 280;
            default -> 1000;
        };
    }

    /** Above this height a country's ground is snow. */
    static double snow(Terrain t) {
        return switch (t.land) {
            case WIND -> 330;
            case EARTH -> t == Terrain.RED_BADLANDS ? 300 : 210;
            case LIGHTNING -> 214;
            case IRON -> 60;
            case FROST -> 95;
            case WATER, WAVES -> 190;
            default -> t == Terrain.FAR_SNOW ? 60 : t == Terrain.FAR_TAIGA ? 150 : 180;
        };
    }
}
