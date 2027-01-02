package com.noirm.training;

import com.noirm.combat.CombatStats;
import com.noirm.combat.Perception;
import com.noirm.entity.TrainingDummy;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;

import java.util.UUID;

/**
 * Practice makes you stronger. Landing hits and parrying train <b>taijutsu</b>; dodging and
 * sprinting train <b>speed</b>; taking hits and surviving trains <b>vitality</b> (max health);
 * spending chakra trains <b>reserves</b> (max chakra and its regen). Each point costs more
 * experience than the last.
 *
 * <p>Solo drills (the training dummy, running, dodging in the air) only take you to
 * {@link #DRILL_CAP}. Past that you need real opponents, and stronger ones teach more. Speed
 * also makes you move faster (see {@code Movement}).
 */
public final class TrainingSystem {
    public enum Stat {
        TAIJUTSU("Taijutsu"), SPEED("Speed"), VITALITY("Vitality"), RESERVES("Reserves"),
        /** DUR (APX 0.1): negates a share of incoming damage; see {@link Durability}. */
        DURABILITY("Durability");

        private final String key;

        Stat(String key) {
            this.key = key;
        }

        /** Name used in save data and translation keys. */
        public String key() {
            return key;
        }
    }

    /** Solo drills stop teaching at this stat value. */
    public static final float DRILL_CAP = 30f;
    /** XP for a landed light hit; heavies add {@link #HEAVY_HIT_BONUS}, a blocked hit gives half. */
    public static final float HIT_XP = 2f;
    public static final float HEAVY_HIT_BONUS = 1f;
    public static final float GUARDED_FACTOR = 0.5f;
    public static final float PARRY_XP = 6f;
    public static final float DODGE_XP = 1f;
    public static final float PERFECT_DODGE_XP = 6f;
    /** Slipping a real opponent's attack with a dodge (not perfect): this × how much they teach (APX 0.1). */
    public static final float DODGE_REAL_XP = 2f;
    /** A hit landed within {@link #FAST_STRING_TICKS} of your last one: speed XP × how much the target teaches. */
    public static final float FAST_STRING_XP = 1f;
    public static final int FAST_STRING_TICKS = 15;
    /** Closing in on a fleeing or moving opponent: speed XP per second × how much they teach. */
    public static final float CHASE_XP = 1.5f;
    /** Both of you must cover at least this many blocks in that second. */
    public static final double CHASE_MIN_MOVE = 2.0;
    public static final double CHASE_MAX_DISTANCE = 24.0;
    /** Body Flicker: speed XP per cast (in a fight × how much the opponent teaches; alone, a drill). */
    public static final float FLICKER_XP = 3f;
    /** A real fight teaches more than a drill, scaled by how strong the opponent is compared to you. */
    public static final float REAL_FIGHT_BONUS = 1.5f;
    public static final float MIN_OPPONENT_RATIO = 0.25f;
    public static final float MAX_OPPONENT_RATIO = 3f;
    /** +0.4% movement speed per speed point above 10 (speed 100 = +36%). */

    /** Vitality: XP per point of damage taken (and survived). */
    public static final float VITALITY_XP_PER_DAMAGE = 2f;
    /** Reserves: XP per point of chakra spent (jutsu, eyes…). */
    public static final float RESERVES_XP_PER_CHAKRA = 0.25f;
    /**
     * Chakra spent teaches Reserves ÷ (the blood's pool multiplier ^ this). A pool a hundred times bigger
     * that refills a hundred times faster could otherwise burn chakra nonstop and train Reserves (and so
     * jutsu power) far faster than anyone; at 0.5 an Uzumaki (×100) learns 1/10 per point spent.
     */
    public static final float SPEND_XP_POOL_EXPONENT = 0.5f;
    /** +5 max chakra per reserves point above 10 (double at 30). */
    public static final float CHAKRA_PER_RESERVES = 5f;
    /** +2% chakra regen per reserves point above 10. */
    public static final float REGEN_PER_RESERVES = 0.02f;

    private static final UUID HEALTH_MODIFIER_ID = UUID.fromString("8b1e2c3d-4f5a-4b6c-9d7e-0a1b2c3d4e5f");
    private static final UUID SPEED_MODIFIER_ID = UUID.fromString("3c1f8e52-6a0b-4d8e-9b7f-2e5a4c6d8f10");

    private TrainingSystem() {}

    /**
     * XP needed to go from {@code stat} to the next point: 100 at 10, 260 at 30, 945 at 100,
     * 5545 at 300. No cap: past 50 it just keeps getting steeper.
     */
    public static float xpToNext(float stat) {
        float s = (float) Math.floor(stat);
        float past = Math.max(0f, s - 50f);
        return 20f + 8f * s + 0.05f * past * past;
    }

    public static float stat(ShinobiData data, Stat stat) {
        return switch (stat) {
            case TAIJUTSU -> data.getTaijutsu();
            case SPEED -> data.getSpeed();
            case VITALITY -> data.getVitality();
            case RESERVES -> data.getReserves();
            case DURABILITY -> data.getDurability();
        };
    }

    public static void setStat(ShinobiData data, Stat stat, float value) {
        switch (stat) {
            case TAIJUTSU -> data.setTaijutsu(value);
            case SPEED -> data.setSpeed(value);
            case VITALITY -> data.setVitality(value);
            case RESERVES -> data.setReserves(value);
            case DURABILITY -> data.setDurability(value);
        }
    }

    /** Progress toward the next point, 0..1 (for the HUD). */
    public static float progress(ShinobiData data, Stat stat) {
        return Mth.clamp(data.training().xp(stat) / xpToNext(stat(data, stat)), 0f, 1f);
    }

    // ---------------------------------------------------------------- hooks from combat

    /** A NOIRM melee hit landed (possibly on a guard). */
    public static void onHitLanded(LivingEntity attacker, LivingEntity target, boolean heavy, boolean guarded) {
        if (attacker instanceof Player player && !player.level().isClientSide()) {
            com.noirm.talk.FightEye.landed(player, target);
            float xp = (HIT_XP + (heavy ? HEAVY_HIT_BONUS : 0f)) * (guarded ? GUARDED_FACTOR : 1f);
            float teaches = opponentFactor(player, target, Stat.TAIJUTSU);
            com.noirm.weapon.Moveset armed = com.noirm.weapon.WeaponMoves.movesetOf(player);
            grant(player, Stat.TAIJUTSU, xp * teaches * (armed == null ? 1f : 0.4f)); // a blade teaches the blade first
            if (armed != null) {
                Skills.grant(player, Skills.Skill.KENJUTSU, xp * opponent(player, target, Skills.Skill.KENJUTSU));
            }
            if (heavy) {
                Skills.grant(player, Skills.Skill.STRENGTH, 1.5f * opponent(player, target, Skills.Skill.STRENGTH));
            }
            Supplementary.onExchange(player, target);
            com.noirm.arts.SpiritPaths.noteBody(player); // body training: Yang's drill
            if (target instanceof TrainingDummy) {
                com.noirm.progress.BeginningsTrigger.training(player); // "Path of the Shinobi": first training
            }
            ShinobiCapability.get(player).ifPresent(d -> {
                // A fast string (hit after hit) trains speed too.
                if (d.training().fight().hit(player, target instanceof TrainingDummy) <= FAST_STRING_TICKS) {
                    grant(player, Stat.SPEED, FAST_STRING_XP * opponentFactor(player, target, Stat.SPEED));
                }
            });
        } else if (attacker instanceof com.noirm.entity.ShadowClone clone) {
            // A clone learns from its own hits like you would (a dummy only up to the drill cap), and hands it back.
            float factor = clone.ownerEntity() instanceof Player owner ? opponentFactor(owner, target, Stat.TAIJUTSU) : 1f;
            clone.storeXp((HIT_XP + (heavy ? HEAVY_HIT_BONUS : 0f)) * (guarded ? GUARDED_FACTOR : 1f) * factor);
        } else if (attacker instanceof com.noirm.entity.SparringNinja ninja) {
            com.noirm.ally.AllyTraining.onHitLanded(ninja, target, heavy, guarded);
        }
    }

    /** {@code defender} parried {@code attacker}. */
    public static void onParry(LivingEntity defender, Entity attacker) {
        if (defender instanceof Player player && !player.level().isClientSide()) {
            com.noirm.talk.FightEye.answered(player, attacker, "parry");
            grant(player, Stat.TAIJUTSU, PARRY_XP * opponentFactor(player, attacker, Stat.TAIJUTSU)
                    * com.noirm.science.TrainingGear.blindMultiplier(player)); // a blindfold: you sense instead of see
            Skills.grant(player, Skills.Skill.PERCEPTION, 5f * opponent(player, attacker, Skills.Skill.PERCEPTION));
            Skills.grant(player, Skills.Skill.INTELLIGENCE, opponent(player, attacker, Skills.Skill.INTELLIGENCE)); // reading them
            com.noirm.dojutsu.BlindFight.onEvaded(player);
            ShinobiCapability.get(player).ifPresent(d -> d.training().fight().parried(player));
            com.noirm.clanlife.HouseLessons.turned(player, attacker instanceof LivingEntity by ? by : null);
        }
    }

    /** Any dodge: a drill, so it only teaches below the cap. */
    public static void onDodge(LivingEntity entity) {
        if (entity instanceof com.noirm.entity.SparringNinja ninja) {
            com.noirm.ally.AllyTraining.onDodge(ninja);
        }
        if (entity instanceof Player player && !player.level().isClientSide()) {
            grant(player, Stat.SPEED, drillFactor(player, Stat.SPEED) * DODGE_XP * com.noirm.science.TrainingGear.blindMultiplier(player));
        }
    }

    /** A dodge that slipped a real attack at the last moment. */
    public static void onPerfectDodge(LivingEntity entity) {
        if (entity instanceof Player player && !player.level().isClientSide()) {
            grant(player, Stat.SPEED, PERFECT_DODGE_XP * com.noirm.science.TrainingGear.blindMultiplier(player));
        }
    }

    /**
     * A dodge slipped an attack from {@code attacker} (APX 0.1: speed is trained in combat). A
     * perfect dodge gives {@link #PERFECT_DODGE_XP}, any other {@link #DODGE_REAL_XP}, both times
     * how much the attacker teaches (stronger foes more; past the drill cap only real ones).
     */
    public static void onAttackDodged(LivingEntity entity, Entity attacker, boolean perfect) {
        if (!(entity instanceof Player player) || player.level().isClientSide()) {
            return;
        }
        boolean known = attacker != null && attacker != player;
        com.noirm.talk.FightEye.answered(player, attacker, "dodge");
        float blind = com.noirm.science.TrainingGear.blindMultiplier(player); // a blindfold doubles it
        if (perfect) {
            grant(player, Stat.SPEED, PERFECT_DODGE_XP * (known ? opponentFactor(player, attacker, Stat.SPEED) : 1f) * blind);
        } else if (known) {
            grant(player, Stat.SPEED, DODGE_REAL_XP * opponentFactor(player, attacker, Stat.SPEED) * blind);
        }
        if (known) {
            Skills.grant(player, Skills.Skill.PERCEPTION, (perfect ? 5f : 2f) * opponent(player, attacker, Skills.Skill.PERCEPTION) * blind);
            com.noirm.dojutsu.BlindFight.onEvaded(player);
            ShinobiCapability.get(player).ifPresent(d -> d.training().fight().dodged(player, perfect));
            com.noirm.clanlife.HouseLessons.turned(player, attacker instanceof LivingEntity by ? by : null);
        }
    }

    /** {@code entity} blocked a hit with their guard (counts toward kill XP). */
    public static void onGuarded(LivingEntity entity) {
        if (entity instanceof Player player && !player.level().isClientSide()) {
            ShinobiCapability.get(player).ifPresent(d -> d.training().fight().guarded(player));
            com.noirm.clanlife.HouseLessons.turned(player, null);
        }
    }

    /** A jutsu was cast: Body Flicker trains speed; every cast counts toward kill XP. */
    public static void onJutsuCast(Player player, String behavior) {
        if (player.level().isClientSide()) {
            return;
        }
        ShinobiCapability.get(player).ifPresent(d -> d.training().fight().jutsu(player));
        com.noirm.talk.FightEye.cast(player);
        if ("flicker".equals(behavior)) {
            LivingEntity foe = KillXp.currentFoe(player);
            grant(player, Stat.SPEED, FLICKER_XP * (foe != null ? opponentFactor(player, foe, Stat.SPEED) : drillFactor(player, Stat.SPEED)));
        }
    }

    /**
     * Damage taken (after armor). Surviving real fights trains vitality; falls, fire and the like
     * are drills.
     */
    public static void onDamageTaken(Player player, net.minecraft.world.damagesource.DamageSource source, float amount) {
        amount = trainableDamage(player, amount);
        if (player.level().isClientSide() || amount <= 0 || player.getAbilities().invulnerable) {
            return;
        }
        Entity attacker = source.getEntity();
        float factor = attacker != null && attacker != player ? opponentFactor(player, attacker, Stat.VITALITY) : drillFactor(player, Stat.VITALITY);
        // Per point of the old health bar: a bigger bar (the NOIRM curve) soaks more damage, but doesn't train faster.
        grant(player, Stat.VITALITY, amount * VITALITY_XP_PER_DAMAGE * factor / com.noirm.health.HealthCurve.ratio(player));
        if (attacker != null && attacker != player) {
            Supplementary.onExchange(player, attacker);
        }
    }

    /**
     * How much of a hit of {@code amount} may teach anything (v0.35.1): nothing while downed (the
     * finishing blow is not a lesson), nothing if it's NaN or infinite, and never more than the
     * health it could actually take (at most a full health bar).
     */
    public static float trainableDamage(Player player, float amount) {
        if (!Float.isFinite(amount) || amount <= 0f || com.noirm.downed.Downed.isDowned(player)) {
            return 0f;
        }
        return Math.min(amount, Math.min(Math.max(0f, player.getHealth()), player.getMaxHealth()));
    }

    /**
     * Every server tick: running trains speed, chakra spent trains reserves, and the stats set
     * movement speed, max health and max chakra.
     */
    public static void tick(Player player, ShinobiData data) {
        Skills.tick(player, data);
        float spent = data.training().takeChakraSpent();
        if (spent > 0 && !player.getAbilities().instabuild) {
            grant(player, Stat.RESERVES, spendXp(data, spent));
        }
        Supplementary.tick(player, data);
        KillXp.tick(player, data);
        com.noirm.talk.FightEye.tick(player, data);
        if (player instanceof net.minecraft.server.level.ServerPlayer server && player.tickCount % 20 == 0) {
            com.noirm.talk.Boosts.tick(server, data);
        }
        applyMovementBonus(player, data.getSpeed());
        applyVitality(player, data.getVitality());
        applyReserves(data);
        if (player.tickCount % 40 == 0) {
            com.noirm.clan.NatureSystem.checkStatUnlocks(player, data);
            com.noirm.clan.NatureSystem.checkWaitingUnlocks(player, data); // mastery-chain jutsu that waited for Reserves
        }
    }

    /** Max health from vitality and rank: the NOIRM health curve ({@link com.noirm.health.HealthCurve}). */
    public static void applyVitality(Player player, float vitality) {
        int rank = ShinobiCapability.get(player).map(d -> d.career().rank().ordinal()).orElse(0);
        applyVitality(player, vitality, rank);
    }

    public static void applyVitality(Player player, float vitality, int rank) {
        AttributeInstance health = player.getAttribute(Attributes.MAX_HEALTH);
        if (health == null) {
            return;
        }
        // The attribute's base is vanilla's 20: the modifier adds the rest of the curve. It is permanent (saved with
        // the player), so logging in with 300 health doesn't clamp you to 20 before the first tick.
        double amount = com.noirm.health.HealthCurve.player(vitality, rank) - health.getBaseValue();
        AttributeModifier current = health.getModifier(HEALTH_MODIFIER_ID);
        if (current != null && Math.abs(current.getAmount() - amount) < 1e-6) {
            return;
        }
        float before = player.getMaxHealth();
        boolean full = player.getHealth() >= before - 1e-3f;
        health.removeModifier(HEALTH_MODIFIER_ID);
        if (amount != 0) {
            health.addPermanentModifier(new AttributeModifier(HEALTH_MODIFIER_ID, "noirm_vitality", amount, AttributeModifier.Operation.ADDITION));
        }
        if (full && player.isAlive()) {
            player.setHealth(player.getMaxHealth()); // full stays full (also a fresh respawn at vanilla's 20)
        } else if (player.getHealth() > player.getMaxHealth()) {
            player.setHealth(player.getMaxHealth());
        }
    }

    /** Reserves XP for {@code spent} chakra: {@link #RESERVES_XP_PER_CHAKRA} each, softened for big pools ({@link #SPEND_XP_POOL_EXPONENT}). */
    public static float spendXp(ShinobiData data, float spent) {
        float pool = Math.max(1f, com.noirm.traits.Perks.poolMultiplier(data));
        return spent * RESERVES_XP_PER_CHAKRA / (float) Math.pow(pool, SPEND_XP_POOL_EXPONENT);
    }

    /** Max chakra from reserves: adjusts the max by the change in bonus since last time. */
    public static void applyReserves(ShinobiData data) {
        float bonus = (data.getReserves() - ShinobiData.DEFAULT_STAT) * CHAKRA_PER_RESERVES;
        // Clan blood and talents: a flat amount, then the whole pool ×(1 + chakra_pool) (the Uzumaki's huge reserves).
        float flat = com.noirm.traits.Perks.get(data, com.noirm.traits.Perk.MAX_CHAKRA);
        // poolMultiplier counts a sealed beast's chakra on top of an already huge pool (the Uzumaki).
        // A scarce-chakra world halves every pool (docs/WAVE_UNIQUE_RUNS.md): ×0.5 on the whole, so it nets out here too.
        float pool = com.noirm.traits.Perks.poolMultiplier(data) * com.noirm.run.RunRules.chakraScale()
                * com.noirm.heart.Heart.chakraScale(data) - 1f; // hatred makes chakra thick (docs/WAVE_BOTH_EYES.md)
        bonus += flat + pool * (ShinobiData.DEFAULT_MAX_CHAKRA + bonus + flat);
        float applied = data.training().appliedChakraBonus();
        if (Math.abs(bonus - applied) > 1e-4) {
            data.setMaxChakra(data.getMaxChakra() - applied + bonus);
            data.training().setAppliedChakraBonus(bonus);
        }
    }

    // ---------------------------------------------------------------- rules (public for tests)

    /**
     * How much a fight against {@code target} teaches: the dummy is a drill; real opponents
     * (hostile mobs, ninjas, players) teach more the stronger they are; animals teach nothing.
     */
    public static float opponentFactor(Player player, Entity target, Stat stat) {
        if (target instanceof TrainingDummy) {
            return drillFactor(player, stat);
        }
        if (!(target instanceof LivingEntity living) || !(target instanceof Enemy || target instanceof Player || target instanceof CombatStats)) {
            return 0f;
        }
        float ratio = Perception.basePower(living) / Math.max(1f, Perception.basePower(player));
        float factor = Mth.clamp(ratio, MIN_OPPONENT_RATIO, MAX_OPPONENT_RATIO) * REAL_FIGHT_BONUS
                * com.noirm.world.event.WorldEvents.xpMultiplier(player); // a war or a skirmish: real fights teach more
        return com.noirm.science.Simulator.isCopy(target) ? com.noirm.science.Simulator.factor(player, stat, factor) : factor; // a sim copy: a share, to the sim cap
    }

    /** As {@link #opponentFactor}, for a skill: the dummy only teaches it to the drill cap. */
    static float opponent(Player player, Entity target, Skills.Skill skill) {
        return target instanceof TrainingDummy ? alone(Skills.of(player, skill)) : opponentFactor(player, target, Stat.TAIJUTSU);
    }

    /** What training without a real enemy is worth at this value: all of it below {@link #DRILL_CAP}, then less and less, but never nothing (docs/WAVE_TRAINING.md). */
    public static float alone(float value) {
        return value < DRILL_CAP ? 1f : 0.35f * DRILL_CAP / value;
    }

    /** The same for a stat of theirs. */
    public static float drillFactor(Player player, Stat stat) {
        return ShinobiCapability.get(player).map(d -> alone(stat(d, stat))).orElse(0f);
    }

    /** Adds XP and raises the stat for every threshold crossed. */
    public static void grant(Player player, Stat stat, float baseXp) {
        float xp = baseXp * com.noirm.config.NoirmConfig.f(com.noirm.config.NoirmConfig.TRAINING_SPEED) // config: progression.trainingSpeed
                * com.noirm.pills.PillEffects.trainingXpMultiplier(player) // a training meal (foods)
                * com.noirm.workout.Weights.teaches(player, stat) // training weights
                * com.noirm.living.history.LastOfClan.xpMultiplier(player); // the last of a nearly extinct clan (docs/WAVE_UNIQUE.md)
        if (!(xp > 0f) || !Float.isFinite(xp)) {
            return; // nothing, NaN or infinite (v0.35.1: never let one absurd hit max a stat)
        }
        CloneTraining.onOwnerXp(player, stat, baseXp); // idle shadow clones train alongside you
        ShinobiCapability.get(player).ifPresent(data -> {
            float value = stat(data, stat);
            if (value >= ShinobiData.MAX_STAT) {
                return;
            }
            float total = data.training().xp(stat) + xp * (stat == Stat.TAIJUTSU ? com.noirm.combat.StyleSkill.rests(player, data) : 1f) * Skills.learning(data) * com.noirm.traits.Perks.statXpMultiplier(data, stat) // talents, clan
                    * com.noirm.pills.PillEffects.statXpMultiplier(data, stat.key()) // a training drug (docs/WAVE_SCIENCE.md)
                    * com.noirm.science.TrainingGear.drainMultiplier(data, stat.key()); // the chakra drain band
            int gained = 0;
            while (total >= xpToNext(value) && value < ShinobiData.MAX_STAT) {
                if (stat == Stat.SPEED && com.noirm.workout.Walls.stops(player, com.noirm.workout.Walls.Of.SPEED, value + 1f)) {
                    total = Math.min(total, xpToNext(value)); // before the wall
                    break;
                }
                total -= xpToNext(value);
                value = Math.min(ShinobiData.MAX_STAT, (float) Math.floor(value) + 1f);
                gained++;
            }
            data.training().setXp(stat, total);
            com.noirm.hound.HoundEvents.ownerTrained(player, xp); // your hound learns beside you
            if (gained > 0) {
                setStat(data, stat, value);
                announce(player, stat, value);
                com.noirm.progress.StatTrigger.reached(player, stat, value - com.noirm.pills.PillEffects.statBonus(data, stat));
                com.noirm.gifts.Gifts.trained(player, data, stat.key().toLowerCase(java.util.Locale.ROOT), gained); // flaws worn away (wave 3)
            }
            data.markDirty();
        });
    }

    private static void announce(Player player, Stat stat, float value) {
        String key = "message.noirm.training." + stat.key().toLowerCase(java.util.Locale.ROOT) + "_up";
        player.sendSystemMessage(Component.translatable(key, Math.round(value)).withStyle(ChatFormatting.GOLD));
        player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.6f, 1.3f);
        if (value >= DRILL_CAP && value - 1 < DRILL_CAP) {
            player.sendSystemMessage(Component.translatable("message.noirm.training.drill_cap").withStyle(ChatFormatting.GRAY));
        }
        if (stat == Stat.TAIJUTSU) {
            com.noirm.combat.StyleSystem.onTaijutsuUp(player, value);
        }
    }

    /** Keeps the movement-speed modifier in line with the speed stat. */
    private static final UUID STEP_MODIFIER_ID = UUID.fromString("5d2b9a14-7c3e-4f21-8a6b-0e9c1d2f3a4b");

    private static void applyStep(Player player, double amount) {
        AttributeInstance step = player.getAttribute(net.minecraftforge.common.ForgeMod.STEP_HEIGHT_ADDITION.get());
        if (step == null) {
            return;
        }
        AttributeModifier current = step.getModifier(STEP_MODIFIER_ID);
        if (current != null && Math.abs(current.getAmount() - amount) < 1e-6) {
            return;
        }
        step.removeModifier(STEP_MODIFIER_ID);
        if (amount > 0) {
            step.addTransientModifier(new AttributeModifier(STEP_MODIFIER_ID, "noirm_speed_step", amount, AttributeModifier.Operation.ADDITION));
        }
    }

    public static void applyMovementBonus(Player player, float speed) {
        AttributeInstance movement = player.getAttribute(Attributes.MOVEMENT_SPEED);
        if (movement == null) {
            return;
        }
        double amount = com.noirm.player.Movement.runMultiplier(speed) - 1.0;
        applyStep(player, com.noirm.player.Movement.stepBonus(speed));
        AttributeModifier current = movement.getModifier(SPEED_MODIFIER_ID);
        if (current != null && Math.abs(current.getAmount() - amount) < 1e-6) {
            return;
        }
        movement.removeModifier(SPEED_MODIFIER_ID);
        if (amount != 0) {
            movement.addTransientModifier(new AttributeModifier(SPEED_MODIFIER_ID, "noirm_speed_stat", amount, AttributeModifier.Operation.MULTIPLY_BASE));
        }
    }
}
