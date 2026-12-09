package com.noirm.living.history;

import java.util.Locale;

/** Where a clan stands in this world (the world roll): it changes how often its people turn up. */
public enum ClanPower {
    /** Everywhere: ×1.5 in clan rolls. */
    DOMINANT,
    /** Here and there: ×1. */
    SCATTERED,
    /** A handful left: ×0.3, and its last members get a story (docs/WAVE_UNIQUE.md, "last of your blood"). */
    NEARLY_EXTINCT;

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static ClanPower byKey(String key) {
        for (ClanPower p : values()) {
            if (p.key().equals(key)) {
                return p;
            }
        }
        return SCATTERED;
    }
}
