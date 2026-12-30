package com.noirm.world.lands;

import com.noirm.world.village.VillagePalette;

/**
 * The kind of a land in the NOIRM world. The five great lands each have a hidden village of their
 * own look; neutral lands are the small lands between them.
 */
public enum LandKind {
    FIRE("fire"),
    WIND("wind"),
    WATER("water"),
    LIGHTNING("lightning"),
    EARTH("earth"),
    NEUTRAL("neutral"),
    // Senrigan's small lands, and the lands nobody has mapped (never in the old land)
    RAIN("rain"),
    IRON("iron"),
    GRASS("grass"),
    WATERFALL("waterfall"),
    SOUND("sound"),
    RIVERS("rivers"),
    HOT_WATER("hot_water"),
    FROST("frost"),
    TEA("tea"),
    WAVES("waves"),
    WHIRLPOOL("whirlpool"),
    UNKNOWN("unknown");

    /** The five great kinds, in a fixed order (each world shuffles them). */
    public static final LandKind[] GREAT = {FIRE, WIND, WATER, LIGHTNING, EARTH};

    public final String id;

    LandKind(String id) {
        this.id = id;
    }

    /** Senrigan's eleven small lands. */
    public static final LandKind[] SMALL = {RAIN, IRON, GRASS, WATERFALL, SOUND, RIVERS, HOT_WATER, FROST, TEA, WAVES, WHIRLPOOL};

    /** The look of this land's villages (a neutral land's follow their biome instead). */
    public VillagePalette palette() {
        return switch (this) {
            case FIRE, NEUTRAL, GRASS, WATERFALL, RIVERS, TEA, HOT_WATER, SOUND, UNKNOWN -> VillagePalette.LEAF;
            case WIND -> VillagePalette.SAND;
            case WATER, RAIN, WAVES, WHIRLPOOL -> VillagePalette.MIST;
            case LIGHTNING -> VillagePalette.CLOUD;
            case FROST, IRON -> VillagePalette.SNOW;
            case EARTH -> VillagePalette.STONE;
        };
    }

    public boolean great() {
        return ordinal() < NEUTRAL.ordinal();
    }
}
