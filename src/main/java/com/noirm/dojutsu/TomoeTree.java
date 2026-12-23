package com.noirm.dojutsu;

import com.noirm.dojutsu.EyeGrowth.Branch;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

/**
 * The tomoe tree (docs/WAVE_SHARINGAN.md): every tomoe brings points for three branches, Insight, Hypnosis and Body.
 * A rank needs as many tomoe as its number, the fourth a Mangekyō. More points come from fighting on with three tomoe.
 * The branches only work while the eyes are open.
 */
public final class TomoeTree {
    public static final int MAX_RANK = 4;
    /** Points at 0, 1, 2 and 3 tomoe. */
    static final int[] POINTS = {0, 1, 3, 6};
    /** With three tomoe, one more point for each this much Sharingan XP. */
    public static final int XP_PER_POINT = 900;

    // Insight
    public static final double SEAL_RANGE = 16, SEAL_RANGE_FAR = 24;
    /** Rank 2: a swing at you is read this much sooner (its wind-up is that much longer to your eyes), at most half again. */
    public static final int EARLIER_TICKS = 6;
    public static final float EARLIER_MOST = 0.5f;
    // Hypnosis
    public static final float GENJUTSU_RANGE = 4f, GENJUTSU_TIME = 1.4f, GENJUTSU_COST = 0.75f;
    /** Rank 3: a second mind within this many blocks of the first. */
    public static final double SECOND_MIND = 6;
    // Body
    public static final float SPEED = 0.10f;
    public static final int WINDOW_TICKS = 1;
    public static final float PERCEPTION = 0.25f;

    private static final UUID SPEED_ID = UUID.fromString("6a0e2f0c-8a56-4e0b-9f0e-52ad5a5d7e54");
    private static final AttributeModifier SPEED_MODIFIER = new AttributeModifier(SPEED_ID, "noirm tomoe tree speed", SPEED,
            AttributeModifier.Operation.MULTIPLY_TOTAL);

    private TomoeTree() {}

    /** All the points these eyes have earned. */
    public static int points(EyeData eyes) {
        int stage = eyes.sharinganStage();
        int points = POINTS[stage] + (eyes.hasMangekyo() ? 1 : 0);
        if (stage == EyeData.MAX_STAGE) {
            points += Math.max(0, eyes.sharinganXp() - Sharingan.STAGE_XP[EyeData.MAX_STAGE]) / XP_PER_POINT;
        }
        points = Math.min(points, 3 * (eyes.hasMangekyo() ? MAX_RANK : MAX_RANK - 1));
        return eyes.isTransplanted() ? (points + 1) / 2 : points; // one borrowed eye learns half as much
    }

    public static int free(EyeData eyes) {
        return Math.max(0, points(eyes) - eyes.growth().spent());
    }

    /** The highest rank these eyes could hold in a branch: one a tomoe, the fourth with a Mangekyō. */
    public static int ceiling(EyeData eyes) {
        return eyes.hasMangekyo() ? MAX_RANK : eyes.sharinganStage();
    }

    public static boolean canTake(EyeData eyes, Branch branch) {
        return free(eyes) > 0 && eyes.growth().rank(branch) < ceiling(eyes);
    }

    /** Takes the next rank of {@code branch}; false if there is no point for it or the eyes aren't there yet. */
    public static boolean take(ShinobiData data, Branch branch) {
        EyeData eyes = data.eyes();
        if (!canTake(eyes, branch)) {
            return false;
        }
        eyes.growth().setRank(branch, eyes.growth().rank(branch) + 1);
        data.markPowersDirty();
        return true;
    }

    public static void reset(ShinobiData data) {
        for (Branch branch : Branch.values()) {
            data.eyes().growth().setRank(branch, 0);
        }
        data.markPowersDirty();
    }

    /** {@code entity}'s rank in {@code branch} right now: 0 with the eyes closed, and for anyone but a player. */
    public static int rank(LivingEntity entity, Branch branch) {
        if (!(entity instanceof Player player)) {
            return 0;
        }
        return ShinobiCapability.get(player).map(d -> d.eyes().activeStage() > 0 ? d.eyes().growth().rank(branch) : 0).orElse(0);
    }

    /** The parry and perfect-dodge windows, in ticks, after the timing shock of a new tomoe and the Body branch. */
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
        return rank(entity, Branch.BODY) >= 2 ? out + WINDOW_TICKS : out;
    }

    /** How long a wind-up of {@code ticks} by someone else is, to {@code target}'s eyes. */
    public static float windup(LivingEntity target, float ticks) {
        if (target == null || ticks <= 1f || rank(target, Branch.INSIGHT) < 2 || !ThreatSense.hasForesight(target)) {
            return ticks;
        }
        return ticks + Math.min(EARLIER_TICKS, ticks * EARLIER_MOST);
    }

    /** Every so often on the server: the Body branch's speed is on exactly while the eyes are open. */
    static void tickBody(Player player) {
        AttributeInstance speed = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        boolean want = rank(player, Branch.BODY) >= 1;
        boolean has = speed.getModifier(SPEED_ID) != null;
        if (want && !has) {
            speed.addTransientModifier(SPEED_MODIFIER);
        } else if (!want && has) {
            speed.removeModifier(SPEED_ID);
        }
    }
}
