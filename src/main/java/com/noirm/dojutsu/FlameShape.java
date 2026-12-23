package com.noirm.dojutsu;

import com.noirm.player.ShinobiData;

/**
 * The shapes black fire takes for whoever has burned enough with it (Kagutsuchi, now part of Amaterasu itself): a spear,
 * thorns that stand round you, and calling every flame you lit to strike at once. Learned one after the other by using
 * the fire ({@link EyeArts#fire}); the tree's Fire hands know them all.
 */
public enum FlameShape {
    SPEAR(3), THORNS(7), CALL(12);

    /** What one use of the black fire teaches, and one foe who falls while burning. */
    public static final int PER_USE = 1, PER_FALL = 2;

    private final int needs;

    FlameShape(int needs) {
        this.needs = needs;
    }

    /** How much burning it takes to learn it. */
    public int needs() {
        return needs;
    }

    public boolean known(ShinobiData data) {
        return data.eyes().arts().fire() >= needs || data.eyes().growth().has(EyeSkill.FIRE_HANDS);
    }

    public static FlameShape of(String use) {
        for (FlameShape shape : values()) {
            if (shape.name().equalsIgnoreCase(use)) {
                return shape;
            }
        }
        return null;
    }
}
