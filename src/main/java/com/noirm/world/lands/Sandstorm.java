package com.noirm.world.lands;

/**
 * When the Wind lands' sandstorms blow (a look only: no damage, no packets). Time is cut into
 * five-minute spells; about one spell in three is a storm, rising and falling over its first and last
 * half minute. Every client works it out from the world's game time, so everyone sees the same storm.
 */
public final class Sandstorm {
    public static final int SPELL = 6000;
    public static final int RAMP = 600;
    public static final int ONE_IN = 3;

    private Sandstorm() {}

    /** How strong the storm is at this game time, 0 (calm) to 1 (full). */
    public static float strength(long gameTime) {
        long spell = Math.floorDiv(gameTime, SPELL);
        if (Math.floorMod(LandMap.mix(spell * 0x9E3779B97F4A7C15L + 0x5A4D), ONE_IN) != 0) {
            return 0f;
        }
        long t = Math.floorMod(gameTime, SPELL);
        return Math.min(1f, Math.min(t, SPELL - t) / (float) RAMP);
    }

    /** The way the wind blows during this spell (radians). */
    public static double heading(long gameTime) {
        long spell = Math.floorDiv(gameTime, SPELL);
        return (Math.floorMod(LandMap.mix(spell + 77), 360)) * Math.PI / 180;
    }
}
