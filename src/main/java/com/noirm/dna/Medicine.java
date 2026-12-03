package com.noirm.dna;

import com.noirm.entity.SparringNinja;
import com.noirm.player.ShinobiData;
import com.noirm.traits.Perk;
import com.noirm.traits.Perks;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

/**
 * Medical skill, 0–100, for DNA work (docs/WAVE_DNA.md): what a body knows about bodies. Built from what
 * NOIRM already trains: pharmacology (the apothecary, Tsunade's lessons later), medical jutsu and their
 * mastery, the Medical Power perk (Senju blood) and chakra control. It cuts the rejection chance, raises
 * the genetic load you can carry and Hashirama survival, and widens the lab's green zone.
 */
public final class Medicine {
    /** Pharmacology (1–100) counts this much. */
    public static final float PHARMACOLOGY_SHARE = 0.4f;
    /** Each medical jutsu known, and each mastery level on one. */
    public static final float PER_MEDICAL_JUTSU = 4f;
    public static final float PER_MASTERY_LEVEL = 1f;
    public static final float JUTSU_CAP = 35f;
    /** The Medical Power perk × this (Senju +0.8 = 12), at most {@link #PERK_CAP}. */
    public static final float PERK_SHARE = 15f;
    public static final float PERK_CAP = 15f;
    /** CTL / this, at most {@link #CONTROL_CAP}. */
    public static final float CONTROL_DIVISOR = 10f;
    public static final float CONTROL_CAP = 10f;
    /** A medic crew mate counts as a helper within this many blocks. */
    public static final double HELPER_RANGE = 8;

    private Medicine() {}

    public static float skill(ShinobiData data) {
        float pharmacology = data.pills().pharmacology() * PHARMACOLOGY_SHARE;
        float jutsu = 0f;
        for (ResourceLocation id : data.jutsu().known()) {
            if (id.getPath().startsWith("medical/")) {
                jutsu += PER_MEDICAL_JUTSU + PER_MASTERY_LEVEL * data.jutsu().masteryLevel(id);
            }
        }
        float perk = Math.min(PERK_CAP, Math.max(0f, Perks.get(data, Perk.MEDICAL_POWER)) * PERK_SHARE);
        float control = Math.min(CONTROL_CAP, data.getControl() / CONTROL_DIVISOR);
        return Mth.clamp(pharmacology + Math.min(JUTSU_CAP, jutsu) + perk + control, 0f, 100f);
    }

    /** Whether a medic is at hand: a crew mate of {@code player} with the medic job nearby (Tsunade and Kabuto join later). */
    public static boolean helperNear(Player player) {
        return !player.level().getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(HELPER_RANGE),
                n -> n.isAlive() && player.getUUID().equals(n.leaderId())
                        && n.allyState().occupation() == com.noirm.ally.Occupation.MEDIC).isEmpty();
    }
}
