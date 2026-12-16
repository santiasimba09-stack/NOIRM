package com.noirm.aura;

import java.util.Locale;

/**
 * What a character's aura is doing (docs/WAVE_UNIQUE_RUNS.md wave 6). The owner: "a personal aura, shown only in fights
 * and when charging; calm, charging, angry, exhausted, powered-up". Checked in this order: {@link #SAGE} first, then
 * {@link #POWERED}, {@link #CHARGING}, {@link #GATHERING}, {@link #EXHAUSTED}, {@link #ANGRY}, {@link #CALM}; out of a
 * fight it is {@link #HIDDEN}.
 */
public enum AuraState {
    /** Out of a fight: nothing shows (sensors still feel the colour). */
    HIDDEN,
    /** In a fight, nothing special: a thin breathing outline in your colour. */
    CALM,
    /** Holding a charge jutsu: the dust ring, small stones lifting, the air rippling. */
    CHARGING,
    /** Drawing nature energy: the world flows in. */
    GATHERING,
    /** Badly hurt (or dark chakra) in a fight: red spikes. */
    ANGRY,
    /** Low on chakra in a fight: the aura flickers and breaks. */
    EXHAUSTED,
    /** A mode, a beast cloak or an awakening is on: the aura burns high. */
    POWERED,
    /** Sage Mode: the school's calm breathing shimmer. */
    SAGE;

    public boolean visible() {
        return this != HIDDEN;
    }

    /** Big enough for a shaped aura (shark, lion, dragon) to come out. */
    public boolean showsShape() {
        return this == CHARGING || this == POWERED || this == ANGRY;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static AuraState byId(String id) {
        for (AuraState s : values()) {
            if (s.id().equals(id)) {
                return s;
            }
        }
        return null;
    }
}
