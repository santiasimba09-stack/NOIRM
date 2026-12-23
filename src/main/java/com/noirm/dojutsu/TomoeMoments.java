package com.noirm.dojutsu;

import com.noirm.dojutsu.EyeGrowth.Moment;
import com.noirm.entity.SparringNinja;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;

import java.util.List;

/**
 * The moments that bring the second and the third tomoe (docs/WAVE_SHARINGAN.md). With the XP full the eyes wait for
 * one: a loss, payback, a last stand, a fight without a scratch, a comrade saved, another Sharingan beaten. The third
 * tomoe takes a different one from the second. One that comes before the eyes are ready still teaches a little.
 */
public final class TomoeMoments {
    /** After each new tomoe: how long, and by how much, the parry and perfect-dodge windows shrink. */
    public static final int SHOCK_TICKS = 2400;
    public static final float SHOCK = 0.2f;
    /** XP for a moment that came too early (once a day for each kind). */
    public static final int EARLY_XP = 60;
    /** A last stand: under this share of your health, then a win over someone at least this strong (× yours). */
    public static final float LOW_HEALTH = 0.2f, EQUAL = 1f;
    /** Untouched: this many perfect answers in a row. */
    public static final int UNTOUCHED = 5;
    /** Shield: a comrade under this share of their health, at most this far away. */
    public static final float SHIELD_HEALTH = 0.3f;
    public static final double SHIELD_RANGE = 24;

    private TomoeMoments() {}

    /** The XP for the next tomoe is there: only a moment is missing. */
    public static boolean waiting(EyeData eyes) {
        int stage = eyes.sharinganStage();
        return stage > 0 && stage < EyeData.MAX_STAGE && eyes.sharinganXp() >= Sharingan.STAGE_XP[stage + 1];
    }

    /** Could {@code moment} still bring a tomoe to these eyes? */
    public static boolean open(EyeData eyes, Moment moment) {
        return eyes.sharinganStage() > 0 && eyes.sharinganStage() < EyeData.MAX_STAGE && !eyes.growth().moments().contains(moment);
    }

    /** {@code moment} happened. True if it brought a tomoe. */
    public static boolean happened(Player player, ShinobiData data, Moment moment) {
        EyeData eyes = data.eyes();
        if (!open(eyes, moment) || moment != Moment.LOSS && eyes.activeStage() == 0) {
            return false;
        }
        if (!waiting(eyes)) {
            if (moment != Moment.LOSS && eyes.growth().takeEarly(moment, player.level().getDayTime() / 24000L)) {
                player.displayClientMessage(Component.translatable("message.noirm.sharingan.moment_early",
                        Component.translatable("eyemoment.noirm." + moment.key())).withStyle(ChatFormatting.DARK_RED), true);
                Sharingan.addXp(player, data, EARLY_XP);
            }
            return false;
        }
        eyes.growth().moments().add(moment);
        Sharingan.advance(player, data, "message.noirm.sharingan.tomoe_growth");
        SharinganAwakening.growthMoment(player, data, moment);
        return true;
    }

    /** The XP just filled: the eyes say what they are waiting for (once). */
    static void ask(Player player, EyeData eyes) {
        if (waiting(eyes) && !eyes.growth().askedForMoment) {
            eyes.growth().askedForMoment = true;
            player.displayClientMessage(Component.translatable("message.noirm.sharingan.waiting").withStyle(ChatFormatting.RED), false);
        }
    }

    // ---------------------------------------------------------------- the fight, as the eyes follow it

    /** A blow landed on {@code player} that left them with {@code healthLeft}. */
    static void hurt(Player player, EyeData eyes, float healthLeft) {
        EyeGrowth growth = eyes.growth();
        growth.streak = 0;
        if (healthLeft > 0 && healthLeft <= player.getMaxHealth() * LOW_HEALTH) {
            growth.wasLow = true;
        }
    }

    /** A perfect dodge or parry with the eyes open. */
    static void answered(Player player, ShinobiData data) {
        EyeGrowth growth = data.eyes().growth();
        if (data.eyes().activeStage() > 0 && Sharingan.inFight(data.eyes(), player.level().getGameTime()) && ++growth.streak >= UNTOUCHED) {
            growth.streak = 0;
            happened(player, data, Moment.UNTOUCHED);
        }
    }

    /** The fight is over: what happened in it no longer counts. */
    static void fightOver(EyeData eyes) {
        eyes.growth().streak = 0;
        eyes.growth().wasLow = false;
    }

    /** {@code player} beat {@code foe} (killed them, or made them yield). */
    public static void won(Player player, LivingEntity foe) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null || data.eyes().sharinganStage() == 0) {
            return;
        }
        EyeData eyes = data.eyes();
        EyeGrowth growth = eyes.growth();
        boolean last = growth.wasLow && Math.max(eyes.foeRatio(), SharinganAwakening.foeRatio(player, foe)) >= EQUAL;
        boolean payback = isNemesis(growth, foe);
        growth.wasLow = false;
        if (payback) {
            growth.setNemesis("", "");
        }
        boolean any = payback && happened(player, data, Moment.PAYBACK)
                || Sharingan.activeStage(foe) > 0 && happened(player, data, Moment.EYE_TO_EYE)
                || last && happened(player, data, Moment.LAST_STAND)
                || shielded(player, foe) && happened(player, data, Moment.SHIELD);
    }

    /** {@code foe} beat {@code player}: remembered until the player pays them back. */
    public static void lost(Player player, LivingEntity foe) {
        ShinobiCapability.get(player).ifPresent(d -> d.eyes().growth().setNemesis(foe.getUUID().toString(),
                foe instanceof SparringNinja ? foe.getName().getString() : ""));
    }

    static boolean isNemesis(EyeGrowth growth, LivingEntity foe) {
        return !growth.nemesis().isEmpty() && (growth.nemesis().equals(foe.getUUID().toString())
                || !growth.nemesisName().isEmpty() && foe instanceof SparringNinja && growth.nemesisName().equals(foe.getName().getString()));
    }

    /** Was {@code foe} after a comrade of {@code player} who is nearly down? */
    private static boolean shielded(Player player, LivingEntity foe) {
        for (SparringNinja mate : comrades(player, SHIELD_RANGE)) {
            if (mate != foe && mate.getHealth() < mate.getMaxHealth() * SHIELD_HEALTH && after(foe, mate)) {
                return true;
            }
        }
        return false;
    }

    static List<SparringNinja> comrades(Player player, double range) {
        return player.level().getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(range),
                n -> n.isAlive() && player.getUUID().equals(n.leaderId()));
    }

    static boolean after(LivingEntity foe, LivingEntity mate) {
        return foe instanceof Mob mob && mob.getTarget() == mate || mate.getLastHurtByMob() == foe;
    }
}
