package com.noirm.genjutsu;

import com.noirm.bounty.NinjaClass;
import com.noirm.dojutsu.EyeData;
import com.noirm.dojutsu.EyeSkill;
import com.noirm.dojutsu.Sharingan;
import com.noirm.entity.SparringNinja;
import com.noirm.gifts.GiftRules;
import com.noirm.jutsu.JutsuEffects;
import com.noirm.jutsu.SpiritTechniques;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.science.TrainingGear;
import com.noirm.world.hunt.HunterSquads;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * How strong a Sharingan's genjutsu is, whose eyes meet, and what that gives (docs/WAVE_BOTH_EYES.md): one number, the
 * caster's eyes against the target's mind, that every suggestion, every held mind and every duel is measured with.
 */
public final class GazePower {
    /** Do two pairs of eyes meet? */
    public enum Contact { MET, AWAY, AT_FEET, BLIND }

    /** Someone looking further than this from your eyes doesn't meet them (degrees). */
    static final double MEETS = 70;
    public static final float PER_TOMOE = 0.5f, MANGEKYO = 0.8f, ETERNAL = 0.5f, PER_SKILL = 0.12f, PER_STAR = 0.06f;
    /** A ninja this good has practised its genjutsu far longer than you (the owner: "they should have more prowess"). */
    public static final float PER_CLASS = 0.35f;
    /** An open Sharingan (per tomoe) stands up to another's gaze. */
    public static final float OPEN_EYE = 0.22f;
    /** An experienced ninja (class A and up) who knows what the eyes do looks at your feet this often. */
    static final float LOOKS_DOWN = 0.3f;
    /** A mind held by an equal: this long; every whole point of strength more makes it about eighty times longer. */
    public static final int EQUAL_TICKS = 400;
    static final double GROWTH = 1.9;
    /** "For years": three of the game's. */
    public static final long YEARS = 3L * 365 * 24000;

    private GazePower() {}

    /** The strength of {@code caster}'s own eyes (0: none open). */
    public static float eyes(LivingEntity caster) {
        int stage = Sharingan.activeStage(caster);
        if (stage <= 0) {
            return 0f;
        }
        float power = PER_TOMOE * stage;
        if (caster instanceof SparringNinja ninja) {
            power += ninja.mangekyoLook() != 0 ? MANGEKYO : 0f;
            return power + PER_CLASS * Math.max(0, NinjaClass.of(ninja).ordinal() - NinjaClass.B.ordinal());
        }
        if (caster instanceof Player player) {
            ShinobiData data = ShinobiCapability.get(player).orElse(null);
            if (data != null) {
                EyeData eyes = data.eyes();
                power += (eyes.isMangekyoActive() ? MANGEKYO : 0f) + (eyes.isEternal() ? ETERNAL : 0f);
                for (EyeSkill skill : EyeSkill.values()) {
                    power += skill.path() == EyeSkill.Path.HYPNOSIS && eyes.growth().has(skill) ? PER_SKILL : 0f;
                }
                power += PER_STAR * data.jutsu().masteryLevel(Sharingan.GENJUTSU);
                power *= com.noirm.heart.Heart.power(caster);
            }
        }
        return power;
    }

    /** The caster's eyes and mind against the target's: 1 = an even match. */
    public static float ratio(LivingEntity caster, LivingEntity target) {
        float mind = SpiritTechniques.mind(caster) / Math.max(1f, SpiritTechniques.mind(target));
        return eyes(caster) * mind / (1f + OPEN_EYE * Sharingan.activeStage(target));
    }

    /** A whisper: easy on an ordinary mind. */
    public static float suggestChance(LivingEntity caster, LivingEntity target) {
        return chance(caster, target, 0.35f + 0.38f * ratio(caster, target));
    }

    /** Taking a whole mind. */
    public static float holdChance(LivingEntity caster, LivingEntity target) {
        return chance(caster, target, 0.18f + 0.32f * ratio(caster, target));
    }

    private static float chance(LivingEntity caster, LivingEntity target, float base) {
        if (fortress(target)) {
            return caster != null && beastWhy(caster, target).isEmpty() && base > 0 ? Mth.clamp(0.10f + 0.22f * ratio(caster, target), 0.05f, 0.9f) : 0f;
        }
        return Mth.clamp(base * com.noirm.traits.Perks.genjutsuTakeMultiplier(target) * HunterSquads.gazeMultiplier(caster, target), 0.03f, 0.97f);
    }

    /** Legends, masters, two open Rinnegan and the great beasts' own bodies can't be whispered to. */
    public static boolean fortress(LivingEntity target) {
        return NinjaClass.code(target) == NinjaClass.LEGENDARY_CODE || target instanceof com.noirm.entity.MasterNinja
                || com.noirm.rinnegan.RinneBody.whole(target) || target instanceof com.noirm.entity.TailedBeast || target instanceof net.minecraft.world.entity.boss.enderdragon.EnderDragon
                || target instanceof net.minecraft.world.entity.boss.wither.WitherBoss;
    }

    /**
     * Why {@code caster}'s eyes can't take a tailed beast now ("" = they can try). Only a Mangekyō can, and only one that has
     * been fought down to half its strength; an Eternal one needs no such help.
     */
    public static String beastWhy(LivingEntity caster, LivingEntity target) {
        if (!(target instanceof com.noirm.entity.TailedBeast beast)) {
            return "gaze.noirm.why.fortress";
        }
        if (!com.noirm.dojutsu.Mangekyo.isActive(caster)) {
            return "gaze.noirm.why.beast_eyes";
        }
        boolean eternal = caster instanceof Player player && ShinobiCapability.get(player).map(d -> d.eyes().isEternal()).orElse(false);
        return eternal || beast.isSubdued() || beast.getHealth() < beast.getMaxHealth() * 0.5f ? "" : "gaze.noirm.why.beast_strong";
    }

    /** How long a beast stays held: a day by a Mangekyō, a week by an Eternal one. */
    public static long beastTicks(LivingEntity caster) {
        return caster instanceof Player player && ShinobiCapability.get(player).map(d -> d.eyes().isEternal()).orElse(false) ? 7 * 24000L : 24000L;
    }

    /** How long a mind stays held at this {@link #ratio}: seconds for an equal, days for a weak one, years at the top. */
    public static long holdTicks(float ratio) {
        double ticks = EQUAL_TICKS * Math.pow(10, (ratio - 1) * GROWTH);
        return Math.max(60, Math.min(YEARS, (long) ticks));
    }

    // ---------------------------------------------------------------- the eyes meet

    public static Contact contact(LivingEntity caster, LivingEntity target) {
        if (GiftRules.blindTo(target) || target instanceof Player p && TrainingGear.blindfolded(p) || GiftRules.blindTo(caster)) {
            return Contact.BLIND;
        }
        if (target instanceof com.noirm.entity.TailedBeast) {
            return Contact.MET; // eyes the size of a door
        }
        Vec3 to = caster.getEyePosition().subtract(target.getEyePosition());
        Vec3 look = target.getViewVector(1f);
        if (target instanceof Player) {
            // where their eyes rest on you: under the chest, they're watching your feet
            double flat = Math.sqrt(to.x * to.x + to.z * to.z);
            double ahead = Math.max(0.05, Math.sqrt(look.x * look.x + look.z * look.z));
            double at = target.getEyeY() + look.y / ahead * flat;
            // turned your way, however far down they look (a steep look down is still at your feet)
            boolean yourWay = (look.x * to.x + look.z * to.z) / (ahead * Math.max(0.05, flat)) > 0.6;
            if (yourWay && at < caster.getY() + caster.getBbHeight() * 0.45) {
                return Contact.AT_FEET;
            }
        }
        if (look.dot(to.normalize()) < Math.cos(Math.toRadians(MEETS))) {
            return Contact.AWAY;
        }
        if (target instanceof SparringNinja ninja && ninja.getTarget() == caster && NinjaClass.of(ninja).ordinal() >= NinjaClass.A.ordinal()
                && Sharingan.activeStage(ninja) == 0 && !JutsuEffects.isFriendly(caster, ninja) && ninja.getRandom().nextFloat() < LOOKS_DOWN) {
            return Contact.AT_FEET;
        }
        return Contact.MET;
    }

    /** What the caster is told when no eyes were met. */
    public static Component told(Contact contact, LivingEntity target) {
        return Component.translatable("message.noirm.gaze." + contact.name().toLowerCase(java.util.Locale.ROOT), target.getDisplayName());
    }
}
