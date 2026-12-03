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
    NEUTRAL("neutral");

    /** The five great kinds, in a fixed order (each world shuffles them). */
    public static final LandKind[] GREAT = {FIRE, WIND, WATER, LIGHTNING, EARTH};

    public final String id;

    LandKind(String id) {
        this.id = id;
    }

    /** The look of this land's villages (a neutral land's follow their biome instead). */
    public VillagePalette palette() {
        return switch (this) {
            case FIRE, NEUTRAL -> VillagePalette.LEAF;
            case WIND -> VillagePalette.SAND;
            case WATER -> VillagePalette.MIST;
            case LIGHTNING -> VillagePalette.CLOUD;
            case EARTH -> VillagePalette.STONE;
        };
    }

    public boolean great() {
        return this != NEUTRAL;
    }
}
