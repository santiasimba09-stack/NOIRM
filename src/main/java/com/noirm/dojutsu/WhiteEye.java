package com.noirm.dojutsu;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;

/** What a player's Byakugan has grown into (part of {@link EyeData}): its training and the Sun's Eye (docs/WAVE_BOTH_EYES.md). */
public final class WhiteEye {
    /** Training needed for each level of the eye, 0 the first. */
    public static final int[] LEVELS = {0, 250, 800, 1800, 3500, 6000};

    private int xp;
    /** 0 asleep, 1 First Light, 2 Morning, 3 Noon, 4 High Sun ({@link SunsEye}). */
    private int sun;
    private float sunGrowth;
    /** Game time a teacher's boost ends ({@link ByakuganSight#train}). */
    private long guidedUntil;

    public int xp() {
        return xp;
    }

    public void setXp(int value) {
        xp = Mth.clamp(value, 0, LEVELS[LEVELS.length - 1]);
    }

    /** How trained the eye is, 0-5. */
    public int level() {
        int level = 0;
        while (level + 1 < LEVELS.length && xp >= LEVELS[level + 1]) {
            level++;
        }
        return level;
    }

    public int sun() {
        return sun;
    }

    public void setSun(int stage) {
        sun = Mth.clamp(stage, 0, SunsEye.STAGES);
    }

    public float sunGrowth() {
        return sunGrowth;
    }

    public void setSunGrowth(float value) {
        sunGrowth = Math.max(0f, value);
    }

    public long guidedUntil() {
        return guidedUntil;
    }

    public void setGuidedUntil(long gameTime) {
        guidedUntil = gameTime;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("Xp", xp);
        tag.putInt("Sun", sun);
        tag.putFloat("SunGrowth", sunGrowth);
        tag.putLong("Guided", guidedUntil);
        return tag;
    }

    public void load(CompoundTag tag) {
        setXp(tag.getInt("Xp"));
        setSun(tag.getInt("Sun"));
        setSunGrowth(tag.getFloat("SunGrowth"));
        guidedUntil = tag.getLong("Guided");
    }
}
