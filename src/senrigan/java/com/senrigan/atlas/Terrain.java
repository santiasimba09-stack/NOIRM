package com.senrigan.atlas;

import com.noirm.world.lands.LandKind;

/**
 * The kinds of country a region can be: which land has it, how high it lies above the sea, how much it rolls, how wet it
 * is (rivers gather faster) and how much of its land it should take. The fine shape of each is in {@link Ground}; trees,
 * stone and animals follow its biomes.
 */
public enum Terrain {
    //            land                base roll  wet  share  map colour
    LEAF_FOREST(LandKind.FIRE, 10, 16, 1.0, 1.0, 0x5E8C46),
    ELDER_FOREST(LandKind.FIRE, 14, 12, 1.0, 0.0, 0x2F5E33),
    MAPLE_HILLS(LandKind.FIRE, 18, 26, 1.0, 0.7, 0xB5653A),
    GREEN_PLAINS(LandKind.FIRE, 7, 7, 1.0, 0.7, 0x93B763),
    RIVER_WOODS(LandKind.FIRE, 5, 8, 2.0, 0.6, 0x4F8F5C),

    GREAT_DUNES(LandKind.WIND, 9, 9, 0.12, 1.2, 0xE0C07C),
    MESAS(LandKind.WIND, 12, 10, 0.2, 0.9, 0xC98750),
    SALT_FLATS(LandKind.WIND, 6, 2, 0.1, 0.4, 0xE9DEC6),
    WIND_ROCKS(LandKind.WIND, 14, 14, 0.15, 0.6, 0xC9A66B),
    THORN_STEPPE(LandKind.WIND, 11, 12, 0.4, 0.5, 0xBDB269),

    MIST_ISLES(LandKind.WATER, 9, 18, 1.2, 1.0, 0x6F9C86),
    PINE_STACKS(LandKind.WATER, 8, 14, 1.0, 0.8, 0x5B8B7C),
    TIDE_MARSH(LandKind.WATER, 3, 4, 1.5, 0.5, 0x7E9E7A),

    STORM_PEAKS(LandKind.LIGHTNING, 52, 50, 1.0, 1.1, 0x8D9299),
    CLOUD_MEADOWS(LandKind.LIGHTNING, 44, 30, 1.0, 0.8, 0x9DB48C),
    GREY_STEPPE(LandKind.LIGHTNING, 24, 22, 0.8, 0.8, 0xA3A78F),

    ROCK_WASTES(LandKind.EARTH, 26, 20, 0.5, 1.0, 0xA08B70),
    STONE_FOREST(LandKind.EARTH, 16, 12, 0.8, 0.8, 0x8F8F78),
    RED_BADLANDS(LandKind.EARTH, 28, 18, 0.3, 0.7, 0xAE7452),
    HIGH_GRASS(LandKind.EARTH, 34, 24, 0.7, 0.7, 0xAEA567),

    RAIN_LAKES(LandKind.RAIN, 4, 5, 2.4, 1, 0x6E868C),
    IRON_SNOW(LandKind.IRON, 40, 26, 0.9, 1, 0xE4E8EC),
    GRASS_SEA(LandKind.GRASS, 9, 13, 1.0, 1, 0xA3C063),
    CASCADES(LandKind.WATERFALL, 46, 26, 1.8, 1, 0x5F9F74),
    TERRACES(LandKind.SOUND, 14, 26, 1.2, 1, 0xB3AC62),
    RIVER_MEADOWS(LandKind.RIVERS, 6, 9, 2.6, 1, 0x86AE72),
    STEAM_SPRINGS(LandKind.HOT_WATER, 16, 22, 1.1, 1, 0xB59A7E),
    FROST_PINES(LandKind.FROST, 20, 24, 1.0, 1, 0xBFD2DA),
    TEA_HILLS(LandKind.TEA, 14, 26, 1.0, 1, 0x7DAA58),
    WAVE_ISLES(LandKind.WAVES, 7, 12, 1.0, 1, 0x7BA684),
    WHIRL_RUINS(LandKind.WHIRLPOOL, 10, 18, 1.0, 1, 0x97806F),

    FAR_JUNGLE(LandKind.UNKNOWN, 12, 20, 1.6, 1, 0x3F8A3F),
    FAR_SAVANNA(LandKind.UNKNOWN, 14, 12, 0.5, 1, 0xB4A757),
    FAR_TAIGA(LandKind.UNKNOWN, 18, 24, 1.0, 1, 0x4F7560),
    FAR_PLAINS(LandKind.UNKNOWN, 8, 10, 1.0, 1, 0x8DB360),
    FAR_ASH(LandKind.UNKNOWN, 20, 26, 0.5, 0.6, 0x6B6460),
    FAR_SNOW(LandKind.UNKNOWN, 14, 18, 0.8, 0.7, 0xE6ECF0);

    public final LandKind land;
    public final double base, roll, wet, share;
    public final int colour;

    Terrain(LandKind land, double base, double roll, double wet, double share, int colour) {
        this.land = land;
        this.base = base;
        this.roll = roll;
        this.wet = wet;
        this.share = share;
        this.colour = colour;
    }
}
