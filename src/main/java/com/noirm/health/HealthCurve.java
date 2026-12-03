package com.noirm.health;

import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * The NOIRM health curve (wave "feel", docs/WAVE_FEEL.md): one formula for players and NPC ninjas, so fights between
 * equals last about 3-4x longer than before while damage stays the same.
 *
 * <pre>max health = BASE + PER_VITALITY x (vitality - 10) + RANK_BONUS[rank]</pre>
 *
 * A new player (vitality 10, academy) has 30 health (15 hearts); a chunin with vitality ~21 about 90 (45 hearts);
 * a jonin with vitality ~36 about 180 (90 hearts); a kage candidate with vitality 85 about 400 (200 hearts).
 * NPC ninjas use the same curve from their vitality and a rank worked out from their strength (class D-S), plus
 * {@link #NPC_BONUS} (they don't read fights as well as a human, so they always had a little more).
 *
 * <p>Heals and environmental damage were tuned for the old health totals: {@link #ratio} (new curve / old formula)
 * scales them so a pill, a medical jutsu or a fall takes the same share of the bar as before ({@link HealthEvents}).
 */
public final class HealthCurve {
    /** Health at vitality 10 with no rank (15 hearts). */
    public static final float BASE = 30f;
    /** Health per vitality point above 10 (the old curve gave 0.5). */
    public static final float PER_VITALITY = 3.5f;
    /** Extra health by rank: academy, genin, chunin, jonin, ANBU, kage candidate. */
    public static final float[] RANK_BONUS = {0f, 10f, 25f, 60f, 80f, 110f};
    /** NPC ninjas: the same curve plus this much (the old NPC base was 40 against the players' 20). */
    public static final float NPC_BONUS = 20f;
    /** NPC "rank" from strength ((speed + taijutsu) / 2): genin, chunin, jonin, ANBU, kage candidate from these. */
    public static final float[] NPC_RANK_STRENGTH = {15f, 28f, 45f, 65f, 80f};
    /** Never less than this (vitality can drop below 10 for a frail build). */
    public static final float MIN_HEALTH = 10f;
    /** The highest max health anything can have (vanilla stops at 1024; raised by RangedAttributeMixin). */
    public static final double HEALTH_CAP = 100_000d;

    private HealthCurve() {}

    /** A player's max health (before clan and talent perks) at this vitality and rank (0 = academy). */
    public static float player(float vitality, int rank) {
        return Math.max(MIN_HEALTH, BASE + PER_VITALITY * (vitality - ShinobiData.DEFAULT_STAT) + rankBonus(rank));
    }

    /** An NPC ninja's max health (before the difficulty setting) from their vitality and strength. */
    public static float npc(float vitality, float strength) {
        return Math.max(MIN_HEALTH, player(vitality, npcRank(strength)) + NPC_BONUS);
    }

    public static float rankBonus(int rank) {
        return RANK_BONUS[Math.max(0, Math.min(RANK_BONUS.length - 1, rank))];
    }

    /** An NPC's rank (0 academy .. 5 kage candidate) from their strength. */
    public static int npcRank(float strength) {
        int rank = 0;
        for (float min : NPC_RANK_STRENGTH) {
            if (strength >= min) {
                rank++;
            }
        }
        return rank;
    }

    /** The health the old formula gave a player (20 + 0.5 per vitality point above 10). */
    public static float legacyPlayer(float vitality) {
        return Math.max(1f, 20f + 0.5f * (vitality - ShinobiData.DEFAULT_STAT));
    }

    /** The health the old formula gave an NPC ninja (40 + 1 per vitality point above 10). */
    public static float legacyNpc(float vitality) {
        return Math.max(20f, 40f + (vitality - ShinobiData.DEFAULT_STAT));
    }

    /**
     * How much bigger this fighter's health bar is than it used to be (1 for anything off the curve: vanilla mobs,
     * beasts). Flat heals and environmental damage are multiplied by this.
     */
    public static float ratio(LivingEntity entity) {
        if (entity instanceof Player player) {
            ShinobiData data = ShinobiCapability.get(player).orElse(null);
            if (data == null) {
                return 1f;
            }
            float v = data.getVitality();
            return Math.max(1f, player(v, data.career().rank().ordinal()) / legacyPlayer(v));
        }
        if (entity instanceof com.noirm.entity.SparringNinja ninja && !(entity instanceof com.noirm.entity.ShadowClone)) {
            float v = ninja.combatVitality();
            return Math.max(1f, npc(v, (ninja.combatSpeed() + ninja.combatTaijutsu()) / 2f) / legacyNpc(v));
        }
        return 1f;
    }

    /** Heals a share of max health directly (no heal scaling: it's already a share of the bar). */
    public static void healShare(LivingEntity entity, float share) {
        if (entity.isAlive()) {
            entity.setHealth(Math.min(entity.getMaxHealth(), entity.getHealth() + entity.getMaxHealth() * share));
        }
    }
}
