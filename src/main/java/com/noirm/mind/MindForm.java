package com.noirm.mind;

/**
 * How a mindscape figure looks (docs/WAVE_SCIENCE.md, S2), drawn by {@code client.mind.MindFigures} with the mind shader:
 * the ordinal travels in {@code SparringNinja}'s synced data (0 = an ordinary ninja).
 */
public enum MindForm {
    NONE,
    /** Smoke-black ink with a violet rim and white-hot eyes (the flooded hall's shades, the curse's snakes). */
    SHADE,
    /** Faded sepia, soft-edged, with grain (your past: parents, the memory you fight). */
    MEMORY,
    /** Violet-red, flickering (your fear, Orochimaru's shard). */
    PHANTOM,
    /** Ivory with black geometric lines (Kāma's vessel). */
    VESSEL,
    /** You, inverted: black with a red rim and red eyes (the dark self, the rival's shadow). */
    DARK,
    /** Living wood: brown with moving grain (the cells' wood clones). */
    WOOD,
    /** Boiling red-orange chakra (the beast's claws). */
    BEAST;

    public static MindForm of(int ordinal) {
        MindForm[] all = values();
        return ordinal > 0 && ordinal < all.length ? all[ordinal] : NONE;
    }
}
