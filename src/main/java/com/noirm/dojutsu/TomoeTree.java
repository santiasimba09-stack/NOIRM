package com.noirm.dojutsu;

import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

/**
 * The Sharingan's skill tree (docs/WAVE_BOTH_EYES.md): {@link EyeSkill}s grow outwards from the pupil on six paths. Every
 * tomoe, a Mangekyō and an Eternal one bring points, and fighting on with three tomoe brings more. What is learned only
 * works while the eyes are open.
 */
public final class TomoeTree {
    /** Points at 0, 1, 2 and 3 tomoe; for the Mangekyō; for eyes that no longer fade. */
    static final int[] POINTS = {0, 2, 5, 9};
    public static final int MANGEKYO_POINTS = 4, ETERNAL_POINTS = 3;
    /** With three tomoe, one more point for each this much Sharingan XP. */
    public static final int XP_PER_POINT = 700;

    // Insight
    public static final double SEAL_RANGE = 16, SEAL_RANGE_FAR = 24;
    /** Early warning: a swing at you is read this much sooner (its wind-up is that much longer to your eyes), at most half again. */
    public static final int EARLIER_TICKS = 6;
    public static final float EARLIER_MOST = 0.5f;
    /** Opening: after this long watching one fighter, one hit lands this much harder; then you watch again. */
    public static final int OPENING_TICKS = 160;
    public static final float OPENING_DAMAGE = 1.35f, OPENING_POSTURE = 1.6f;
    // Copy
    public static final float COPIED_COST = 0.85f;
    /** Same seals: for this long after reading a jutsu you know, you cast it without seals. */
    public static final int SAME_SEALS_TICKS = 80;
    // Hypnosis
    public static final float GENJUTSU_RANGE = 4f, GENJUTSU_TIME = 1.4f, GENJUTSU_COST = 0.75f;
    /** A second mind within this many blocks of the first. */
    public static final double SECOND_MIND = 6;
    // Body
    public static final float SPEED = 0.10f;
    public static final int WINDOW_TICKS = 1;
    public static final float PERCEPTION = 0.25f;
    /** Red trail: a perfect dodge leaves an image that holds the attacker's eyes this long. */
    public static final int TRAIL_TICKS = 14;
    /** Spare breath: chakra a perfect dodge or parry gives back. */
    public static final float BREATH = 6f;
    // The Price
    public static final float DRY_EYES = 0.75f, DRY_COST = 0.85f, SECOND_LIGHT = 0.75f, BOUNDLESS = 1.2f, TWIN_COST = 0.5f, BOND_DRAIN = 0.75f;
    public static final int TWIN_TICKS = 100;

    private static final UUID SPEED_ID = UUID.fromString("6a0e2f0c-8a56-4e0b-9f0e-52ad5a5d7e54");
    private static final AttributeModifier SPEED_MODIFIER = new AttributeModifier(SPEED_ID, "noirm tomoe tree speed", SPEED,
            AttributeModifier.Operation.MULTIPLY_TOTAL);

    private TomoeTree() {}

    /** All the points these eyes have earned. */
    public static int points(EyeData eyes) {
        int stage = eyes.sharinganStage();
        int points = POINTS[stage] + (eyes.hasMangekyo() ? MANGEKYO_POINTS : 0) + (eyes.isEternal() ? ETERNAL_POINTS : 0);
        if (stage == EyeData.MAX_STAGE) {
            points += Math.max(0, eyes.sharinganXp() - Sharingan.STAGE_XP[EyeData.MAX_STAGE]) / XP_PER_POINT;
        }
        points = eyes.isTransplanted() ? (points + 1) / 2 : points; // one borrowed eye learns half as much
        int all = 0;
        for (EyeSkill skill : EyeSkill.values()) {
            all += skill.ring() <= ceiling(eyes) ? skill.cost() : 0;
        }
        return Math.min(points, all);
    }

    public static int free(EyeData eyes) {
        return Math.max(0, points(eyes) - eyes.growth().spent());
    }

    /** The outermost ring these eyes reach: one a tomoe, the fourth with a Mangekyō, the fifth with an Eternal one. */
    public static int ceiling(EyeData eyes) {
        return eyes.isEternal() ? 5 : eyes.hasMangekyo() ? 4 : eyes.sharinganStage();
    }

    public static boolean canTake(EyeData eyes, EyeSkill skill) {
        EyeGrowth growth = eyes.growth();
        return !growth.has(skill) && skill.ring() <= ceiling(eyes) && free(eyes) >= skill.cost()
                && (skill.after().isEmpty() || skill.after().stream().anyMatch(growth::has));
    }

    /** Learns {@code skill}; false if the points, the eyes or the way to it are missing. */
    public static boolean take(ShinobiData data, EyeSkill skill) {
        if (skill == null || !canTake(data.eyes(), skill)) {
            return false;
        }
        data.eyes().growth().learn(skill);
        data.markPowersDirty();
        return true;
    }

    public static void reset(ShinobiData data) {
        data.eyes().growth().forgetSkills();
        data.markPowersDirty();
    }

    /** Does {@code entity} have {@code skill} right now: never with the eyes closed, and only players learn. */
    public static boolean has(LivingEntity entity, EyeSkill skill) {
        return entity instanceof Player player
                && ShinobiCapability.get(player).map(d -> d.eyes().activeStage() > 0 && d.eyes().growth().has(skill)).orElse(false);
    }

    /** The parry and perfect-dodge windows, in ticks, after the timing shock of a new tomoe and the Body path. */
    public static int window(LivingEntity entity, int ticks) {
        if (ticks <= 0 || !(entity instanceof Player player)) {
            return ticks;
        }
        EyeData eyes = ShinobiCapability.get(player).map(ShinobiData::eyes).orElse(null);
        if (eyes == null || eyes.sharinganStage() == 0) {
            return ticks;
        }
        int out = ticks;
        if (eyes.growth().shockTicks() > 0) {
            out = Math.max(1, Math.round(out * (1f - TomoeMoments.SHOCK)));
        }
        return has(entity, EyeSkill.SHARP_TIMING) ? out + WINDOW_TICKS : out;
    }

    /** How long a wind-up of {@code ticks} by someone else is, to {@code target}'s eyes. */
    public static float windup(LivingEntity target, float ticks) {
        if (target == null || ticks <= 1f || !has(target, EyeSkill.EARLY_WARNING) || !ThreatSense.hasForesight(target)) {
            return ticks;
        }
        return ticks + Math.min(EARLIER_TICKS, ticks * EARLIER_MOST);
    }

    /** Every so often on the server: the Body path's speed is on exactly while the eyes are open. */
    static void tickBody(Player player) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        boolean want = has(player, EyeSkill.LIGHT_FEET);
        boolean has = speed.getModifier(SPEED_ID) != null;
        if (want && !has) {
            speed.addTransientModifier(SPEED_MODIFIER);
        } else if (!want && has) {
            speed.removeModifier(SPEED_ID);
        }
    }
}
