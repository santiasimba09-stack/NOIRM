package com.noirm.training;

import com.noirm.player.ShinobiData;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.util.Mth;

import java.util.Locale;

/** A player's nine {@link Skills}: values and the experience toward the next point. Saved in ShinobiData as "Skills". */
public final class SkillData {
    private final float[] value = new float[Skills.Skill.values().length];
    private final float[] xp = new float[value.length];
    /** The max-stamina bonus included in the max right now. */
    private float appliedStamina;
    private boolean dirty = true;
    /** Stamina spent since the last tick (trains Stamina; not saved). */
    private float staminaSpent;

    public SkillData() {
        java.util.Arrays.fill(value, ShinobiData.DEFAULT_STAT);
    }

    public float get(Skills.Skill skill) {
        return value[skill.ordinal()];
    }

    public void set(Skills.Skill skill, float to) {
        value[skill.ordinal()] = Float.isFinite(to) ? Mth.clamp(to, 1f, ShinobiData.MAX_STAT) : ShinobiData.DEFAULT_STAT;
        dirty = true;
    }

    float xp(Skills.Skill skill) {
        return xp[skill.ordinal()];
    }

    void setXp(Skills.Skill skill, float to) {
        xp[skill.ordinal()] = Float.isFinite(to) ? Math.max(0f, to) : 0f;
        dirty = true;
    }

    /** Progress toward the next point, 0..1. */
    public float progress(Skills.Skill skill) {
        return Mth.clamp(xp(skill) / TrainingSystem.xpToNext(get(skill)), 0f, 1f);
    }

    public void spentStamina(float amount) {
        staminaSpent += Math.max(0f, amount);
    }

    float takeStaminaSpent() {
        float spent = staminaSpent;
        staminaSpent = 0f;
        return spent;
    }

    boolean takeDirty() {
        boolean was = dirty;
        dirty = false;
        return was;
    }

    float appliedStamina() {
        return appliedStamina;
    }

    void setAppliedStamina(float bonus) {
        appliedStamina = bonus;
    }

    /**
     * What a body that already trained must be good at: each skill starts at a share of the stats it grows beside.
     * Used for a new character (after the clan's starting bonuses) and once for worlds from before the skills.
     */
    public void seed(ShinobiData d) {
        lift(Skills.Skill.NINJUTSU, d.getReserves());
        lift(Skills.Skill.GENJUTSU, (d.getWillpower() + d.getControl()) / 2f);
        lift(Skills.Skill.INTELLIGENCE, (d.getWillpower() + d.getControl()) / 2f);
        lift(Skills.Skill.STRENGTH, (d.getTaijutsu() + d.getDurability()) / 2f);
        lift(Skills.Skill.STAMINA, (d.getVitality() + d.getSpeed()) / 2f);
        lift(Skills.Skill.SEALS, d.getControl());
        lift(Skills.Skill.KENJUTSU, d.getTaijutsu());
        lift(Skills.Skill.THROWING, d.getSpeed());
        lift(Skills.Skill.PERCEPTION, (d.getSpeed() + d.getTaijutsu()) / 2f);
        dirty = true;
    }

    private void lift(Skills.Skill skill, float beside) {
        set(skill, Math.max(get(skill), ShinobiData.DEFAULT_STAT + (beside - ShinobiData.DEFAULT_STAT) * Skills.SEED_SHARE));
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        for (Skills.Skill skill : Skills.Skill.values()) {
            String key = skill.name().toLowerCase(Locale.ROOT);
            tag.putFloat(key, get(skill));
            tag.putFloat(key + "_xp", xp(skill));
        }
        tag.putFloat("applied_stamina", appliedStamina);
        return tag;
    }

    public void load(CompoundTag tag) {
        for (Skills.Skill skill : Skills.Skill.values()) {
            String key = skill.name().toLowerCase(Locale.ROOT);
            set(skill, tag.contains(key) ? tag.getFloat(key) : ShinobiData.DEFAULT_STAT);
            setXp(skill, tag.getFloat(key + "_xp"));
        }
        appliedStamina = tag.getFloat("applied_stamina");
        staminaSpent = 0f;
        dirty = true;
    }
}
