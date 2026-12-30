package com.senrigan.sky;

import java.util.HashMap;
import java.util.Map;

/** How much of each {@link Weather} a country gets (0 never, 1 usual, 2 very often), and the colours it comes in. */
public record Climate(double[] share, int[] leaves, int dust) {
    private static final int[] GREEN = {0x7FA64A, 0x5F8F3A, 0xA3B557}, MAPLE = {0xD8662B, 0xC23F22, 0xE0A03A}, PETALS = {0xF2B8CC, 0xE89DB8, 0xFFDCE6},
            STRAW = {0xC9B56A, 0xB39A4E, 0xDCCB8A}, PINE = {0x4E6B4A, 0x6F7F4E, 0x8A7A4A};
    private static final int SAND = 0xDDB980, RED = 0xC98A5E, ASH = 0x8A827C, PALE = 0xE8DCC2;
    private static final Map<String, Climate> ALL = new HashMap<>();
    /** Anywhere this land's own countries aren't: no weather of ours. */
    public static final Climate NONE = new Climate(new double[6], GREEN, SAND);

    private static void put(String names, double storm, double sand, double fog, double snow, double sun, double leaf, int[] leaves, int dust) {
        for (String n : names.split(" ")) {
            ALL.put(n, new Climate(new double[] {storm, sand, fog, snow, sun, leaf}, leaves, dust));
        }
    }

    static {
        put("leaf_forest", .7, 0, .7, 0, 1.1, 1.4, GREEN, SAND);
        put("elder_forest", .5, 0, 1.2, 0, .3, .8, GREEN, SAND);
        put("maple_hills", .6, 0, .7, 0, 1, 1.9, MAPLE, SAND);
        put("green_plains", .8, 0, .7, 0, 1.2, 1, GREEN, SAND);
        put("river_woods", .8, 0, 1.3, 0, 1.1, .9, GREEN, SAND);
        put("great_dunes", 0, 1.35, 0, 0, 0, 0, STRAW, SAND);
        put("mesas", 0, 1.1, 0, 0, 0, 0, STRAW, RED);
        put("salt_flats", 0, 1.1, 0, 0, 0, 0, STRAW, PALE);
        put("wind_rocks", 0, 1.3, 0, 0, 0, 0, STRAW, SAND);
        put("thorn_steppe", .5, .8, 0, 0, .4, .7, STRAW, SAND);
        put("mist_isles", .7, 0, 1.8, 0, .4, .5, PINE, SAND);
        put("pine_stacks", .9, 0, 1.4, 0, .7, .7, PINE, SAND);
        put("tide_marsh", .8, 0, 1.6, 0, .7, .3, STRAW, SAND);
        put("storm_peaks", 1.8, 0, .6, 0, 0, 0, PINE, SAND);
        put("cloud_meadows", 1.4, 0, .9, 0, .7, .8, GREEN, SAND);
        put("grey_steppe", 1.5, 0, .5, 0, .5, .7, STRAW, SAND);
        put("rock_wastes", .5, .9, 0, 0, .2, .3, STRAW, RED);
        put("stone_forest", .8, 0, 1, 0, .8, .8, GREEN, SAND);
        put("red_badlands", 0, 1.1, 0, 0, 0, 0, STRAW, RED);
        put("high_grass", .9, .4, .4, 0, .8, 1.2, STRAW, RED);
        put("rain_lakes", 1.5, 0, 1.3, 0, .8, .2, GREEN, SAND);
        put("iron_snow frost_pines snow_peaks far_snow river_cold sea_cold coast_cold", 0, 0, .5, 1.4, 0, 0, PINE, SAND);
        put("grass_sea", .9, 0, .5, 0, 1.2, 1.5, STRAW, SAND);
        put("cascades", .8, 0, 1.1, 0, 1.6, .7, GREEN, SAND);
        put("terraces", .8, 0, 1, 0, 1.2, .9, GREEN, SAND);
        put("river_meadows", .8, 0, 1.2, 0, 1.4, .9, GREEN, SAND);
        put("steam_springs", .6, 0, 1.4, 0, 1, .8, MAPLE, SAND);
        put("tea_hills", .5, 0, 1.1, 0, 1.3, 1.7, PETALS, SAND);
        put("wave_isles", 1, 0, .7, 0, 1.3, .7, PETALS, SAND);
        put("whirl_ruins", 1.2, 0, 1.2, 0, .7, .4, STRAW, SAND);
        put("far_jungle", 1.3, 0, 1.2, 0, 1.2, .5, GREEN, SAND);
        put("far_savanna", .7, .5, 0, 0, .7, .8, STRAW, SAND);
        put("far_taiga", .8, 0, .9, 0, .6, .6, PINE, SAND);
        put("far_plains", .8, 0, .6, 0, 1.1, 1.1, GREEN, SAND);
        put("far_ash", 0, 1.4, .4, 0, 0, 0, STRAW, ASH);
        put("sea", 1.2, 0, .8, 0, .9, 0, GREEN, SAND);
        put("sea_warm", .9, 0, .2, 0, 1, 0, GREEN, SAND);
        put("sea_mist", .8, 0, 2, 0, .3, 0, GREEN, SAND);
        put("coast river", .9, 0, .8, 0, 1.1, .5, GREEN, SAND);
    }

    /** The climate of one of our biomes, by the last part of its id. */
    public static Climate of(String biome) {
        return ALL.getOrDefault(biome, NONE);
    }

    public double of(Weather.Kind kind) {
        return share[kind.ordinal()];
    }
}
