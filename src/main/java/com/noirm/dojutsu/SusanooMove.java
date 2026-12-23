package com.noirm.dojutsu;

/**
 * Every blow a Susanoo can throw: how long it takes, when it lands (ticks), how far it reaches and how wide (degrees to
 * each side), and what it does. The client plays the pose of the same name ({@code client/eyes/SusanooPose}).
 */
public enum SusanooMove {
    NONE(0, 0, 0, 0, 0, 0, 0),
    PUNCH_R(13, 6, 5.5f, 34, 13f, 1.3f, 26f),
    PUNCH_L(13, 6, 5.5f, 34, 13f, 1.3f, 26f),
    BACKHAND(18, 8, 6f, 75, 17f, 2.2f, 40f),
    SLASH_R(15, 7, 8f, 62, 20f, 1.4f, 34f),
    SLASH_L(15, 7, 8f, 62, 20f, 1.4f, 34f),
    /** Overhead: lands on a spot in front and shakes the ground there. */
    SLAM(24, 13, 8.5f, 26, 32f, 1.8f, 60f),
    GRAB(16, 7, 6.5f, 30, 4f, 0f, 20f),
    HURL(13, 6, 0, 0, 14f, 0f, 60f),
    // the weapons' arts
    SEAL(26, 13, 12f, 11, 34f, 0.6f, 50f),
    DRILL(24, 9, 8f, 20, 9f, 0.5f, 18f),
    CLEAVE(22, 11, 0, 0, 28f, 1.6f, 50f),
    SHOOT(26, 17, 0, 0, 38f, 1.2f, 50f),
    THROW(20, 10, 0, 0, 24f, 1.2f, 40f),
    VOLLEY(22, 8, 0, 0, 9f, 0.4f, 14f),
    /** Weapons locked with another Susanoo ({@link SusanooClash}): held until one gives way. */
    LOCK(46, 4, 0, 0, 0, 0, 0);

    public final int ticks, hit;
    public final float reach, arc, damage, knockback, posture;

    SusanooMove(int ticks, int hit, float reach, float arc, float damage, float knockback, float posture) {
        this.ticks = ticks;
        this.hit = hit;
        this.reach = reach;
        this.arc = arc;
        this.damage = damage;
        this.knockback = knockback;
        this.posture = posture;
    }

    /** A blow of the arm or the blade: two of them can meet. */
    public boolean meets() {
        return arc > 0 && this != GRAB && this != SEAL;
    }

    public static SusanooMove byIndex(int index) {
        SusanooMove[] all = values();
        return index >= 0 && index < all.length ? all[index] : NONE;
    }
}
