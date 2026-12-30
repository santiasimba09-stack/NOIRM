package com.senrigan.wild;

import java.util.Locale;

/** The new land's own animals: their size, strength, pace, and the hours they sleep (game time of day). */
public enum WildKind {
    /** Roots in the ground in small herds; a mother with young warns you, then charges. */
    BOAR(1.0f, 22, 5, 2, .24, 14500, 22500),
    /** Asleep by day, about at night; plays dead when it is hurt. */
    TANUKI(.8f, 12, 2, 0, .25, 1500, 11500),
    /** Lives in troops, grooms, climbs, sits in hot springs, and trades what it found for fruit. */
    MONKEY(.8f, 14, 2, 0, .27, 13500, 23000),
    /** Four blocks of old river: lies in the shallows by day and hunts fish and frogs at night. */
    GIANT_SALAMANDER(1.25f, 70, 9, 6, .16, 1000, 11000),
    /** The giant forest's fright: comes down the trunks at whatever walks in the dark. */
    GIANT_CENTIPEDE(1.0f, 64, 8, 8, .30, 500, 11500);

    public final float scale, health, attack, armour;
    public final double pace;
    private final int bed, up;

    WildKind(float scale, float health, float attack, float armour, double pace, int bed, int up) {
        this.scale = scale;
        this.health = health;
        this.attack = attack;
        this.armour = armour;
        this.pace = pace;
        this.bed = bed;
        this.up = up;
    }

    public String id() {
        return name().toLowerCase(Locale.ROOT);
    }

    /** Whether it would rather be asleep at this hour. */
    public boolean sleepy(long dayTime) {
        long t = Math.floorMod(dayTime, 24000L);
        return t >= bed && t < up;
    }
}
