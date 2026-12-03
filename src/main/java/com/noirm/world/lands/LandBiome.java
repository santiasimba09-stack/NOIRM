package com.noirm.world.lands;

/**
 * Every biome the NOIRM world uses, and how a column picks one. Our own biomes cover most of each
 * land; a few vanilla ones are blended in for variety (and the vanilla rivers, seas and caves).
 */
public enum LandBiome {
    FIRE_FOREST("noirm:fire_forest"),
    FIRE_GIANT_GROVE("noirm:fire_giant_grove"),
    /** The Land of Fire's rivers: green water, mossy banks and beds, fallen logs across them. */
    FIRE_RIVER("noirm:fire_river"),
    WIND_DUNES("noirm:wind_dunes"),
    WIND_CANYONS("noirm:wind_canyons"),
    MIST_ISLES("noirm:mist_isles"),
    MIST_SEA("noirm:mist_sea"),
    LIGHTNING_PEAKS("noirm:lightning_peaks"),
    EARTH_WASTES("noirm:earth_wastes"),
    MYOBOKU("noirm:myoboku"),
    // vanilla blended in
    PLAINS("minecraft:plains"),
    SUNFLOWER_PLAINS("minecraft:sunflower_plains"),
    MEADOW("minecraft:meadow"),
    FOREST("minecraft:forest"),
    FLOWER_FOREST("minecraft:flower_forest"),
    BIRCH_FOREST("minecraft:birch_forest"),
    CHERRY_GROVE("minecraft:cherry_grove"),
    DESERT("minecraft:desert"),
    SAVANNA("minecraft:savanna"),
    SWAMP("minecraft:swamp"),
    BEACH("minecraft:beach"),
    WINDSWEPT_HILLS("minecraft:windswept_hills"),
    GROVE("minecraft:grove"),
    WINDSWEPT_GRAVELLY_HILLS("minecraft:windswept_gravelly_hills"),
    RIVER("minecraft:river"),
    OCEAN("minecraft:ocean"),
    DEEP_OCEAN("minecraft:deep_ocean"),
    LUKEWARM_OCEAN("minecraft:lukewarm_ocean"),
    LUSH_CAVES("minecraft:lush_caves"),
    DRIPSTONE_CAVES("minecraft:dripstone_caves"),
    DEEP_DARK("minecraft:deep_dark");

    public final String id;

    LandBiome(String id) {
        this.id = id;
    }

    public boolean ours() {
        return id.startsWith("noirm:");
    }

    /** The surface biome of a finished column. */
    public static LandBiome surface(LandMap map, LandMap.Column c) {
        double h = c.height;
        if (c.has(LandMap.SEA) || (h < LandMap.SEA_LEVEL - 2 && !c.has(LandMap.RIVER) && !c.has(LandMap.LAKE) && !c.has(LandMap.MYOBOKU))) {
            if (c.kind == LandKind.WATER) {
                return h < 44 ? DEEP_OCEAN : MIST_SEA;
            }
            if (c.has(LandMap.SEA)) {
                return h < 44 ? DEEP_OCEAN : c.kind == LandKind.WIND || c.kind == LandKind.FIRE ? LUKEWARM_OCEAN : OCEAN;
            }
        }
        if (c.has(LandMap.MYOBOKU)) {
            return MYOBOKU;
        }
        if (c.has(LandMap.RIVER) && h < LandMap.SEA_LEVEL + 0.5) {
            return c.kind == LandKind.FIRE ? FIRE_RIVER : RIVER;
        }
        double v = map.variety(c.x, c.z), w = map.variety2(c.x, c.z);
        return switch (c.kind) {
            case FIRE -> v > 0.38 ? FIRE_GIANT_GROVE : v < -0.62 ? PLAINS : v < -0.45 ? BIRCH_FOREST : w > 0.7 ? FOREST : FIRE_FOREST;
            case WIND -> c.has(LandMap.MESA) || c.has(LandMap.CANYON) ? WIND_CANYONS : v < -0.55 ? DESERT : v > 0.75 ? SAVANNA : WIND_DUNES;
            case WATER -> h < LandMap.SEA_LEVEL - 1 ? MIST_SEA : h < LandMap.SEA_LEVEL + 2 && w < 0 ? BEACH : v > 0.6 ? SWAMP : MIST_ISLES;
            case LIGHTNING -> h < 100 && v < -0.45 ? WINDSWEPT_HILLS : h > 150 && w > 0.4 ? GROVE : LIGHTNING_PEAKS;
            case EARTH -> v < -0.55 ? WINDSWEPT_GRAVELLY_HILLS : v > 0.75 ? SAVANNA : EARTH_WASTES;
            case NEUTRAL -> v < -0.5 ? SUNFLOWER_PLAINS : v < -0.1 ? PLAINS : v < 0.25 ? MEADOW : v < 0.55 ? FLOWER_FOREST : w > 0 ? CHERRY_GROVE : FOREST;
        };
    }

    /** The biome at block height y: the vanilla cave biomes deep down, the surface one above. */
    public static LandBiome at(LandMap map, LandMap.Column c, int y) {
        if (y < 0 && y < c.height - 40) {
            double v = map.variety(c.x * 3 + 777, c.z * 3 - 777);
            if (y < -24 && v > 0.62) {
                return DEEP_DARK;
            }
            if (v > 0.32) {
                return LUSH_CAVES;
            }
            if (v < -0.35) {
                return DRIPSTONE_CAVES;
            }
        }
        return surface(map, c);
    }
}
