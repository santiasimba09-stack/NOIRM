package com.noirm.dojutsu;

import net.minecraft.nbt.CompoundTag;

/**
 * What a player has made of their Mangekyō (docs/WAVE_MANGEKYO.md): how far their Susanoo has come, the day
 * Kotoamatsukami was last used, and the abilities an Eternal Mangekyō kept from its donor. Part of {@link EyeData}.
 */
public final class EyeArts {
    private int susanooXp;
    /** What fighting without sight has taught the ears ({@link BlindFight}). */
    private int hearingXp;
    /** The world day Kotoamatsukami was last used; -1: never. */
    private long kotoDay = -1;
    /** The donor's abilities, living on in Eternal eyes. */
    private MangekyoAbility donorLeft;
    private MangekyoAbility donorRight;
    /** What burning with the black fire has taught ({@link FlameShape}). */
    private int fire;
    /** Not saved: the eyes are open but the Mangekyō is held shut, so they show plain tomoe. */
    private boolean shut;

    public int susanooXp() {
        return susanooXp;
    }

    public void setSusanooXp(int xp) {
        susanooXp = Math.max(0, xp);
    }

    public void addSusanooXp(int xp) {
        setSusanooXp(susanooXp + xp);
    }

    public int fire() {
        return fire;
    }

    public void setFire(int fire) {
        this.fire = Math.max(0, fire);
    }

    public int hearingXp() {
        return hearingXp;
    }

    public void addHearingXp(int xp) {
        hearingXp = Math.max(0, hearingXp + xp);
    }

    public long kotoDay() {
        return kotoDay;
    }

    public void setKotoDay(long day) {
        kotoDay = day;
    }

    public MangekyoAbility donor(EyeSide side) {
        return side == EyeSide.LEFT ? donorLeft : donorRight;
    }

    public void setDonor(MangekyoAbility left, MangekyoAbility right) {
        donorLeft = left;
        donorRight = right;
    }

    public boolean isShut() {
        return shut;
    }

    public void setShut(boolean shut) {
        this.shut = shut;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("SusanooXp", susanooXp);
        tag.putInt("HearingXp", hearingXp);
        tag.putLong("KotoDay", kotoDay);
        tag.putInt("Fire", fire);
        tag.putString("DonorLeft", donorLeft == null ? "" : donorLeft.key());
        tag.putString("DonorRight", donorRight == null ? "" : donorRight.key());
        return tag;
    }

    public void load(CompoundTag tag) {
        susanooXp = Math.max(0, tag.getInt("SusanooXp"));
        hearingXp = Math.max(0, tag.getInt("HearingXp"));
        kotoDay = tag.contains("KotoDay") ? tag.getLong("KotoDay") : -1;
        fire = Math.max(0, tag.getInt("Fire"));
        donorLeft = MangekyoAbility.now(MangekyoAbility.byKey(tag.getString("DonorLeft")));
        donorRight = MangekyoAbility.now(MangekyoAbility.byKey(tag.getString("DonorRight")));
        shut = false;
    }
}
