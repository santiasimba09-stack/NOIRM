package com.noirm.combat;

import com.noirm.awakening.AwakeningSystem;
import com.noirm.biju.BijuSystem;
import com.noirm.dojutsu.Byakugan;
import com.noirm.dojutsu.Sharingan;
import com.noirm.jutsu.HyugaTechniques;
import com.noirm.jutsu.Substitution;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.training.TrainingSystem;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.enchantment.EnchantmentHelper;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

import java.util.Comparator;
import java.util.List;
import java.util.UUID;
import java.util.function.BooleanSupplier;

/**
 * The combat rules. Everything here runs on the server; clients only send button presses and
 * show the results. All tuning numbers are constants at the top (moves themselves are JSON).
 */
public final class CombatSystem {
    /** How long an early button press is remembered (paused during hit-stop). */
    public static final int BUFFER_TICKS = 10;
    /**
     * How far past both bodies' edges a parried hit still counts as a blow in reach (a long sword, a ravager's head);
     * from further off it is a shot ({@link #blowInReach}).
     */
    public static final float BLOW_REACH = 3.5f;
    /** After a move ends, how long the next press still continues the combo route. */
    public static final int COMBO_RESET_TICKS = 10;

    public static final int DODGE_TICKS = 10;
    /** The first ticks of a dodge can't be hit. */
    public static final int DODGE_IFRAMES = 6;
    /** Being "hit" during the first ticks of a dodge counts as a perfect dodge. */
    public static final int PERFECT_DODGE_TICKS = 3;
    public static final float DODGE_STAMINA_COST = 20f;
    public static final double DODGE_SPEED = 1.0;
    /** A {@code fast_attack} follow-up (Iai's draw-step): the next attack's wind-up is at most this. */
    public static final int FAST_ATTACK_WINDUP = 2;
    /** Struggles: the defender's swing counts as "meeting" yours in its active frames or this last bit of its wind-up. */
    public static final int STRUGGLE_LATE_WINDUP = 1;

    /** Raising guard this many ticks before a hit lands parries it. */
    public static final int PARRY_WINDOW = 5;
    public static final float GUARD_DAMAGE_MULTIPLIER = 0.25f;
    public static final float GUARD_STAMINA_COST = 4f;
    public static final int POSTURE_BREAK_STUN = 30;
    public static final int PARRY_STUN = 16;
    /** A guard raised this few ticks before the blow is a perfect parry (it gives a vanish pip back). */
    public static final int PERFECT_PARRY = 2;
    public static final float PARRY_POSTURE_DAMAGE = 25f;
    /** Posture damage from vanilla attacks (zombies, arrows…), per point of damage. */
    public static final float VANILLA_POSTURE_PER_DAMAGE = 3f;
    /** Unguarded hits still build some posture. */
    public static final float UNGUARDED_POSTURE_RATIO = 0.5f;
    public static final int POSTURE_REGEN_DELAY = 40;

    /** How long a clinch lasts at most. */
    public static final int CLINCH_TICKS = 50;
    /** Breaking out of a clinch costs this much more stamina than a dodge. */
    public static final float CLINCH_ESCAPE_COST = 1.5f;
    /** A grab whiffs on anyone this wide (tailed beasts). */
    public static final float MAX_GRAB_WIDTH = 1.5f;
    /** Getting grabbed mid-swing: the swing wins and the grabber reels. */
    public static final int GRAB_BROKEN_STUN = 12;
    public static final int KNOCKDOWN_TICKS = 32;
    /** Hits that push at least this hard slam the target into a wall behind them. */
    public static final float WALL_SPLAT_KNOCKBACK = 0.8f;
    public static final float WALL_SPLAT_DAMAGE = 0.4f;
    public static final int WALL_SPLAT_STUN = 24;
    /** Airborne hits keep the target floating, up to this many; each one hurts 10% less. */
    public static final int MAX_JUGGLE = 5;
    public static final double JUGGLE_FLOAT = 0.28;

    public static final double FOCUS_RADIUS = 10;
    public static final int FOCUS_TICKS = 20;
    /** Enemies caught in a focus moment act at this fraction of normal speed. */
    public static final float FOCUS_TIME_SCALE = 0.3f;

    /**
     * Perception focus (blueprint §3): an incoming attack your perception slows by at least this
     * much (0.15 = it plays 15% slower) gives you the focus feel (cool edges, muffled world). The
     * client's effect is strongest from {@link #PERCEPTION_FOCUS_FULL} (40%) up.
     */
    public static final float PERCEPTION_FOCUS_MIN = 0.15f;
    public static final float PERCEPTION_FOCUS_FULL = 0.40f;
    /** Only heavy attacks (hit-stop 4+) trigger it, like the blueprint's "incoming heavy threats". */
    public static final boolean PERCEPTION_FOCUS_HEAVY_ONLY = true;
    /**
     * Just-frame parry: a parry of an attack in perception focus negates it, breaks the attacker's
     * posture and opens a counter window: an attack you start within it hits ×{@link #COUNTER_DAMAGE}
     * and can't be guarded or parried.
     */
    public static final int COUNTER_TICKS = 10;
    public static final float COUNTER_DAMAGE = 1.5f;

    // ---- Combat animation rebuild (2026-11): sub-stances, dodge counters, dash strikes, guard breaks, enders

    /** Sub-stances: you stay aggressive this long after landing a hit (and while a string goes on). */
    public static final int AGGRESSIVE_TICKS = 30;
    /** …and defensive this long after taking a hit (and while guarding). */
    public static final int DEFENSIVE_TICKS = 24;
    /** The air stance starts after this many ticks off the ground (not on every step or hop). */
    public static final int AIR_STANCE_TICKS = 4;

    /**
     * Dodge into counter: a perfect dodge opens a window of this many ticks; the next attack you
     * start in it becomes your style's counter, thrown from {@link #DODGE_COUNTER_DISTANCE} blocks
     * behind the enemy (or beside them, after a side dodge), with a {@link #DODGE_COUNTER_WINDUP}-tick
     * wind-up. It hits like a parry counter: ×{@link #COUNTER_DAMAGE}, can't be guarded.
     */
    public static final int DODGE_COUNTER_WINDOW = 14;
    public static final float DODGE_COUNTER_DISTANCE = 1.2f;
    public static final int DODGE_COUNTER_WINDUP = 1;
    /** A dodge this far sideways (strafe) counters from the side instead of from behind. */
    public static final float DODGE_COUNTER_SIDE = 0.35f;
    /** The enemy must be this close for the counter to reach them. */
    public static final double DODGE_COUNTER_RANGE = 6.0;

    /**
     * Dash strike: sprinting into an attack (the forward inputs). The wind-up is this many ticks
     * shorter (never under 1), the fighter carries this much extra lunge, and the hit does
     * ×{@link #DASH_STRIKE_DAMAGE} damage and ×{@link #DASH_STRIKE_POSTURE} posture.
     */
    public static final int DASH_STRIKE_WINDUP_CUT = 1;
    public static final float DASH_STRIKE_LUNGE = 0.45f;
    public static final float DASH_STRIKE_DAMAGE = 1.2f;
    public static final float DASH_STRIKE_POSTURE = 1.3f;
    /** A player counts as dashing from this horizontal speed (blocks/tick) or while sprinting. */
    public static final double DASH_STRIKE_SPEED = 0.18;

    /** Guard break ({@code "guard_break": true}): a guard that blocks it shatters; the hit then does this share of its damage. */
    public static final float GUARD_BREAK_DAMAGE = 0.6f;

    /** Combo enders: a launch sends the target up at least this fast… */
    public static final float ENDER_LAUNCH_LIFT = 0.8f;
    /** …a splat blasts them away at least this hard (into a wall if one is there)… */
    public static final float ENDER_SPLAT_KNOCKBACK = 1.4f;
    /** …and every ender shakes the camera this much more. */
    public static final float ENDER_SHAKE = 0.3f;

    /** Hit-stop: short and sharp. No hit freezes the fighters longer than this; a wall splat adds this much. */
    public static final int MAX_HITSTOP = 5;
    public static final int WALL_SPLAT_HITSTOP = 2;

    /**
     * Weapons. Each hit adds this share of the held weapon's attack damage (what it adds over bare
     * fists, so Strength potions count too), scaled by how heavy the move is: its damage over
     * {@link #WEAPON_REFERENCE_DAMAGE}, kept between {@link #WEAPON_WEIGHT_MIN} and
     * {@link #WEAPON_WEIGHT_MAX}. Taijutsu doesn't multiply the weapon part, so fists stay the
     * thing to train; enchantments (Sharpness, Smite, Bane) add their full bonus like vanilla.
     */
    public static final float WEAPON_DAMAGE_SHARE = 0.6f;
    public static final float WEAPON_REFERENCE_DAMAGE = 4f;
    public static final float WEAPON_WEIGHT_MIN = 0.6f;
    public static final float WEAPON_WEIGHT_MAX = 1.5f;
    /** Knockback enchantment: extra push per level. */
    public static final float KNOCKBACK_PER_LEVEL = 0.4f;
    /** Fire Aspect: seconds on fire per level (vanilla's 4). */
    public static final int FIRE_ASPECT_SECONDS = 4;
    /** Sweeping Edge: the swing's arc widens by this many degrees per level. */
    public static final float SWEEP_ARC_PER_LEVEL = 20f;
    /** Guarding with a shield in either hand: this much of a blocked hit gets through, and posture builds slower. */
    public static final float SHIELD_DAMAGE_MULTIPLIER = 0f;
    public static final float SHIELD_POSTURE_MULTIPLIER = 0.6f;

    // ---- Fighting styles (the styles wave, docs/COMBAT_DESIGN.md "Fighting styles"). The per-style numbers live in
    // each style JSON's "identity" and each move's "effects"; these are the shared rules around them.

    /** A hit lands "from behind" (backstab) when the attacker stands behind the target: facing · offset below this. */
    public static final double BACKSTAB_DOT = -0.35;
    /** An evasive guard's sway: a dodge this share as far as the style's own, for this share of its stamina. */
    public static final float SWAY_DISTANCE = 0.45f;
    public static final float SWAY_STAMINA = 0.5f;
    /** A counter stance's riposte (a parry answered at once with the style's counter) winds up in at most this. */
    public static final int RIPOSTE_WINDUP = 1;
    /** Stamina drain against an NPC: this much posture per point instead. */
    public static final float DRAIN_POSTURE_PER_STAMINA = 0.5f;
    /** An armoured strike takes the knockback of hits that land on it × this. */
    public static final float ARMOUR_KNOCKBACK = 0.3f;

    private static final UUID GUARD_SLOW_ID = UUID.fromString("6f4a3c1e-2b7d-4e0a-9c55-1d2e3f4a5b6c");
    /** A style's combat-mode movement speed ({@code identity.move_speed}). */
    private static final UUID STYLE_SPEED_ID = UUID.fromString("2b8e4d61-7c3a-4f19-a0d2-5e6f7a8b9c0d");

    /** True while NOIRM itself is applying a hit, so the damage events don't handle it twice. */
    private static boolean applyingHit;
    /** True while that hit is a heavy one (hit-stop 4+ or a knockdown): gore uses it to sever limbs. */
    private static boolean applyingHeavy;

    /** What happens to an incoming attack. */
    public enum Outcome { HIT, GUARDED, PARRIED, DODGED }

    private CombatSystem() {}

    // ---------------------------------------------------------------- actions

    public static void setCombatMode(LivingEntity entity, boolean enabled) {
        CombatState state = CombatStates.get(entity);
        if (state.combatMode == enabled) {
            return;
        }
        state.combatMode = enabled;
        if (!enabled) {
            FlowSystem.reset(state);
            state.wantsGuard = false;
            stopGuard(entity, state);
            clearBuffer(state);
        }
        state.markDirty();
    }

    /** Starts an attack now if possible, otherwise remembers it briefly. Returns true if it started. */
    public static boolean requestAttack(LivingEntity entity, AttackInput input) {
        if (com.noirm.chakra.Charging.charging(entity)) {
            return false; // gathering chakra takes the whole body
        }
        if (Struggle.press(entity)) {
            return false; // locked in a struggle: every press pushes
        }
        if (Scenes.inScene(entity)) {
            return false; // the scene plays itself
        }
        if (SealLock.blocksMelee(entity)) {
            return false; // hands busy forming seals: refused, not buffered
        }
        if (HyugaTechniques.press(entity)) {
            return false; // the 64 Palms: every press is a beat
        }
        if (com.noirm.dojutsu.SunsEye.layHand(entity)) {
            return false; // a palm that heals (the Sun's Eye, sneaking, at a friend)
        }
        if (com.noirm.dojutsu.Susanoo.strike(entity, input)) {
            return true; // the giant swings instead (docs/WAVE_MANGEKYO.md)
        }
        CombatState state = CombatStates.get(entity);
        if (input.isHeavy() && Scenes.tryFinisher(entity, state)) {
            return true; // their posture is broken: this press is the finisher
        }
        if (input.isHeavy() && FlowSystem.hooks(entity).heavyPress(entity, state)) {
            return true; // the style made something else of it (Silent Killing's Quiet End)
        }
        state.duel.pressedAt = entity.level().getGameTime();
        if (canAttack(state)) {
            return startAttack(entity, state, input);
        }
        if (state.phase != CombatPhase.STAGGER) {
            clearBuffer(state);
            state.bufferedAttack = input;
            state.bufferTicks = BUFFER_TICKS;
        }
        return false;
    }

    /**
     * Dodges in a direction relative to where the entity faces ({@code forward}/{@code strafe}
     * in -1..1, strafe positive = left). No direction = step back.
     */
    public static boolean requestDodge(LivingEntity entity, float forward, float strafe) {
        return requestDodge(entity, forward, strafe, false);
    }

    /** The dodge key this soon after a blow landed swaps you for a log (the Substitution, if you know it and it's rested). */
    public static final int LOG_WINDOW = 9;

    /**
     * The dodge key: the context ({@link Evasions#context}) picks the evasion. {@code backHeld}: S has been held for a
     * moment (a backflip rather than the roll).
     */
    public static boolean requestDodge(LivingEntity entity, float forward, float strafe, boolean backHeld) {
        return requestDodge(entity, Evasions.context(entity, forward, strafe, backHeld));
    }

    /** The dodge key in a given context (what {@link Evasions#context} sees; tests craft their own). */
    public static boolean requestDodge(LivingEntity entity, EvasionContext c) {
        if (com.noirm.chakra.Charging.charging(entity)) {
            return false;
        }
        if (com.noirm.aburame.Drain.isDrained(entity)) {
            return false; // eaten down to nothing: no strength left to dodge (docs/ABURAME.md)
        }
        if (com.noirm.rinnegan.RinneArts.drawn(entity)) {
            return false; // on the way to somebody's hand
        }
        CombatState state = CombatStates.get(entity);
        if (state.clinchedBy != null) {
            return escapeClinch(entity, state);
        }
        long now = entity.level().getGameTime();
        if (state.phase == CombatPhase.DODGE && CombatState.open(now, state.chainFollowOpen, state.chainFollowClose)) {
            // A chain follow-up: this evasion can cancel into one of a few others (a wall kick into an air step).
            List<ResourceLocation> into = state.chainInto;
            ResourceLocation id = Evasions.choose(entity, c, into::contains);
            if (id != null && performEvasion(entity, state, id, Evasions.orRoll(id), c, 1f, 1f, null)) {
                return true;
            }
        }
        if (canDodge(state)) {
            ResourceLocation id = Evasions.choose(entity, c);
            return performEvasion(entity, state, id, Evasions.orRoll(id), c, 1f, 1f, null);
        }
        if (state.phase == CombatPhase.STAGGER && now - state.lastHitTaken <= LOG_WINDOW && com.noirm.jutsu.Substitution.escape(entity)) {
            enterPhase(entity, state, CombatPhase.IDLE, 0); // what they are beating on was a log
            focus(entity);
            return true;
        }
        float forward = c.forward(), strafe = c.strafe();
        boolean backHeld = c.backHeld();
        if (state.phase == CombatPhase.ACTIVE || state.phase == CombatPhase.DODGE) {
            clearBuffer(state);
            state.bufferedDodge = true;
            state.bufferedForward = forward;
            state.bufferedStrafe = strafe;
            state.bufferedBackHeld = backHeld;
            state.bufferTicks = BUFFER_TICKS;
        }
        return false;
    }

    /**
     * A specific evasion (NPC AI and tests): goes off if {@code entity} may use it now, whatever the context. Returns
     * true if it did.
     */
    public static boolean requestEvasion(LivingEntity entity, ResourceLocation id, float forward, float strafe) {
        return requestEvasion(entity, id, Evasions.context(entity, forward, strafe, false));
    }

    public static boolean requestEvasion(LivingEntity entity, ResourceLocation id, EvasionContext context) {
        CombatState state = CombatStates.get(entity);
        Evasion evasion = Evasions.orRoll(id);
        if (state.clinchedBy != null || !canDodge(state) || com.noirm.aburame.Drain.isDrained(entity)
                || !Evasions.ROLL.equals(id) && (Evasions.get(id) == null || !Evasions.mayUse(entity, id, evasion))) {
            return false;
        }
        return performEvasion(entity, state, id, evasion, context, 1f, 1f, null);
    }

    /**
     * Raise or lower guard. A raised request waits until the fighter is free. The style decides what a
     * fresh press does first: during your own wind-up a feinting style cancels the attack (a feint); an
     * evasive style never blocks, it sways out of the way (a short dodge).
     */
    public static void setGuard(LivingEntity entity, boolean raised) {
        raised &= !com.noirm.chakra.Charging.charging(entity);
        CombatState state = CombatStates.get(entity);
        boolean pressed = raised && !state.guardHeld;
        state.guardHeld = raised;
        if (raised) {
            StyleIdentity identity = StyleSystem.identityOf(entity);
            if (pressed && state.phase == CombatPhase.WINDUP && identity.feint().isPresent()
                    && feint(entity, state, identity.feint().get())) {
                return;
            }
            if (identity.guard().evasive()) {
                state.wantsGuard = false;
                if (pressed) {
                    sway(entity, state, identity);
                }
                return;
            }
        }
        state.wantsGuard = raised && BijuSystem.canGuard(entity);
        if (!state.wantsGuard) {
            stopGuard(entity, state);
        } else if (mayGuard(entity, state)) {
            startGuard(entity, state);
        }
    }

    /** Free to start a jutsu: not mid-attack, dodging, staggered or guarding. */
    public static boolean canAct(LivingEntity entity) {
        CombatState state = CombatStates.getIfPresent(entity);
        return !com.noirm.chakra.Charging.charging(entity) && (state == null || !state.guarding
                && (state.phase == CombatPhase.IDLE || state.phase == CombatPhase.RECOVERY
                || state.phase == CombatPhase.DODGE && CombatState.open(entity.level().getGameTime(), state.jutsuFollowOpen, state.jutsuFollowClose)));
    }

    /** Stuns a fighter (interrupting what they were doing) for {@code ticks}. Used by jutsu. */
    public static void stun(LivingEntity entity, int ticks) {
        CombatState state = CombatStates.get(entity);
        stopGuard(entity, state);
        stagger(entity, state, ticks);
    }

    /** Ends a stun early (a genjutsu broken by Kai). Does nothing if they aren't staggered. */
    public static void clearStun(LivingEntity entity) {
        CombatState state = CombatStates.getIfPresent(entity);
        if (state != null && state.phase == CombatPhase.STAGGER) {
            enterPhase(entity, state, CombatPhase.IDLE, 0);
        }
    }

    /** Knocks a fighter flat (at least {@link #KNOCKDOWN_TICKS} of stun, a thud and dust). Used by jutsu. */
    public static void knockDown(LivingEntity entity, int ticks) {
        stun(entity, Math.max(KNOCKDOWN_TICKS, ticks));
        CombatEffects.knockdown(entity);
    }

    /** Game time this fighter's posture last broke ({@code Long.MIN_VALUE} if never). For masters' tests. */
    public static long lastPostureBreak(LivingEntity entity) {
        CombatState state = CombatStates.getIfPresent(entity);
        return state == null ? Long.MIN_VALUE : state.lastPostureBreak;
    }

    /** The entity id of whoever's blow last shook this fighter's balance (-1: unknown). */
    public static int shakenBy(LivingEntity entity) {
        CombatState state = CombatStates.getIfPresent(entity);
        return state == null ? -1 : state.shakenBy;
    }

    /** Posture damage from a jutsu (may break the guard). */
    public static void addPostureDamage(LivingEntity entity, float amount) {
        CombatStates.get(entity).shakenBy = -1;
        addPosture(entity, CombatStates.get(entity), amount);
    }

    /**
     * Turns {@code entity} by {@code degrees} and holds it there for {@code ticks}: its body and head both, and an NPC's
     * fight goal keeps that facing instead of snapping back to its target ({@code NinjaFightGoal}). A player's view is
     * theirs: only NPCs and mobs are turned.
     */
    public static void turnAway(LivingEntity entity, float degrees, int ticks) {
        if (entity instanceof net.minecraft.world.entity.player.Player) {
            return;
        }
        float yaw = Mth.wrapDegrees(entity.getYRot() + degrees);
        CombatState state = CombatStates.get(entity);
        state.turnedYaw = yaw;
        state.turnedUntil = entity.level().getGameTime() + ticks;
        holdTurn(entity, yaw);
    }

    /**
     * Holds a turned vanilla mob facing away for the whole turn. Its moving and looking goals are switched off every
     * tick of the turn (vanilla turns them back on every 5 ticks, in Mob.updateControlFlags, after the goals have run),
     * and its path and gaze are held along the turned line. When the turn ends nothing is switched back by hand:
     * vanilla's own update turns the goals on again within 5 ticks, as it would for a mob with a rider.
     * NOIRM's ninjas hold their own turn in their fight goal.
     */
    static void holdTurned(LivingEntity entity, CombatState state) {
        if (!(entity instanceof Mob mob) || entity instanceof com.noirm.entity.SparringNinja
                || !state.turnedAway(state.clock) || !mob.isAlive()) {
            return;
        }
        mob.goalSelector.disableControlFlag(Goal.Flag.MOVE);
        mob.goalSelector.disableControlFlag(Goal.Flag.LOOK);
        holdTurn(mob, state.turnedYaw);
        mob.getNavigation().stop();
        Vec3 ahead = mob.getEyePosition().add(Vec3.directionFromRotation(0f, state.turnedYaw).scale(4.0));
        mob.getLookControl().setLookAt(ahead.x, ahead.y, ahead.z, 60f, 60f);
    }

    /** Sets every facing an entity has (body, head, look) to {@code yaw}. */
    public static void holdTurn(LivingEntity entity, float yaw) {
        entity.setYRot(yaw);
        entity.setYHeadRot(yaw);
        entity.yBodyRot = yaw;
        entity.yRotO = yaw;
        entity.yHeadRotO = yaw;
        entity.yBodyRotO = yaw;
    }

    /** Is the fighter staggered right now? */
    public static boolean isStaggered(LivingEntity entity) {
        CombatState state = CombatStates.getIfPresent(entity);
        return state != null && state.phase == CombatPhase.STAGGER;
    }

    /** Could this fighter start an attack this tick (rather than buffering it)? */
    public static boolean canAttackNow(LivingEntity entity) {
        return canAttack(CombatStates.get(entity));
    }

    // ---------------------------------------------------------------- tick

    /** Advances one fighter by one server tick. */
    public static void tick(LivingEntity entity) {
        CombatState state = CombatStates.getIfPresent(entity);
        if (state == null) {
            return;
        }
        state.clock = entity.level().getGameTime();
        holdTurned(entity, state);
        FlowSystem.tick(entity, state);
        FightCore.tick(entity, state);
        if (state.timeScaleTicks > 0 && --state.timeScaleTicks == 0) {
            state.timeScale = 1f;
        }
        if (state.counterTicks > 0) {
            state.counterTicks--;
        }
        if (state.dodgeCounterTicks > 0 && --state.dodgeCounterTicks == 0) {
            state.dodgeCounterFrom = null;
        }
        if (state.feintTicks > 0) {
            state.feintTicks--;
        }
        updateStyleSpeed(entity, state);
        if (entity instanceof Player) {
            boolean sneaking = entity.isShiftKeyDown();
            if (sneaking && !state.wasSneaking) {
                state.sneakPressedAt = entity.level().getGameTime();
            }
            state.wasSneaking = sneaking;
        }
        state.airTicks = entity.onGround() || entity.isInWater() ? 0 : state.airTicks + 1;
        if (state.airTicks == 0) {
            state.airEvasionUsed = false;
        }
        if (state.phase == CombatPhase.DODGE && state.evasion != null) {
            evasionMotion(entity, state);
        }
        updateSubStance(entity, state);
        if (state.postureRegenDelay > 0) {
            state.postureRegenDelay--;
        } else if (state.posture > 0) {
            state.posture = Math.max(0f, state.posture - (state.guarding ? 0.6f : 0.4f));
        }
        if (state.wantsGuard && !state.guarding && mayGuard(entity, state)) {
            startGuard(entity, state);
        }
        if (state.clinchTarget != null) {
            tickClinch(entity, state);
        }
        if (state.juggleHits > 0 && entity.onGround()) {
            state.juggleHits = 0;
        }
        if (state.hitstop > 0) {
            state.hitstop--;
            return;
        }
        if (state.bufferTicks > 0 && --state.bufferTicks == 0) {
            clearBuffer(state);
        }
        if (state.phase == CombatPhase.IDLE) {
            if (state.comboResetTicks > 0 && --state.comboResetTicks == 0) {
                state.comboFrom = null;
            }
        } else {
            state.phaseTime += state.timeScale * com.noirm.jutsu.ModeSystem.actionSpeed(entity);
            if (state.phase == CombatPhase.ACTIVE && !state.move.hit().touchesNothing()) {
                sweep(entity, state); // a move that touches nothing (Stone in the Stream: a laid palm) lands no hit at all
            }
            if (state.phaseTime >= state.phaseLength) {
                advance(entity, state);
            }
        }
        consumeBuffer(entity, state);
    }

    // ---------------------------------------------------------------- incoming damage (all sources)

    /** Called before damage is applied. Returns true if the attack is avoided entirely. */
    public static boolean onIncomingAttack(LivingEntity target, DamageSource source) {
        if (applyingHit) {
            return false;
        }
        if (Scenes.shields(target) && !source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return true; // in a paired scene: nobody else can touch either of them
        }
        Entity attacker = source.getEntity();
        if (substituted(target, attacker) || HyugaTechniques.deflect(target, attacker)) {
            return true;
        }
        CombatState state = CombatStates.getIfPresent(target);
        if (state == null) {
            return false;
        }
        Outcome outcome = classify(target, state, attacker);
        // a mob's own melee meets Water Stream's laid palm too (NOIRM's moves meet it in applyHit)
        // (the attacker's state is only looked up while something could slip off the target, a laid Stone: a zombie
        // hitting anyone else gets no combat state of its own from this)
        if (outcome == Outcome.HIT && attacker instanceof LivingEntity living && FlowSystem.slipReady(target, state)
                && blowInReach(source, attacker, target) && FlowSystem.slipsOff(target, state, living, CombatStates.get(living))) {
            return true;
        }
        return switch (outcome) {
            case DODGED -> {
                onDodged(target, state, attacker);
                yield true;
            }
            case PARRIED -> {
                if (!blowInReach(source, attacker, target)) {
                    onShotParried(target, state, attacker); // a shot or a jutsu, not a blow: its thrower isn't in reach
                } else {
                    onParried(target, state, attacker);
                }
                yield true;
            }
            default -> false;
        };
    }

    /**
     * Whether a hit parried outside NOIRM's own moves is a blow its thrower could be answered for: a mob's or a player's
     * own melee (a fist, a bite, a blade; not a jutsu that names its caster as the source, nor a technique hurting
     * through {@link #techniqueHurt} or {@link #asTechnique} with a melee source: a tail lash, a stomp), from within
     * {@link #BLOW_REACH} blocks of the target's edge. Anything else is a shot ({@link #onShotParried}).
     */
    public static boolean blowInReach(DamageSource source, Entity attacker, LivingEntity target) {
        boolean melee = source.is(net.minecraft.world.damagesource.DamageTypes.MOB_ATTACK)
                || source.is(net.minecraft.world.damagesource.DamageTypes.MOB_ATTACK_NO_AGGRO)
                || source.is(net.minecraft.world.damagesource.DamageTypes.PLAYER_ATTACK);
        return techniqueDepth == 0 && melee && attacker != null && source.getDirectEntity() == attacker
                && attacker.distanceTo(target) <= BLOW_REACH + (attacker.getBbWidth() + target.getBbWidth()) / 2f;
    }

    /** How many NOIRM techniques are hurting right now with a melee damage source (see {@link #techniqueHurt}). */
    private static int techniqueDepth;

    /**
     * Hurts {@code target} for a NOIRM technique that uses its caster's melee damage source (so armour, thorns and
     * kill credit work as for a blow) but isn't a blow: a tail lash, a giant's stomp, a sword wave. A guard turns it as
     * a shot, so its caster isn't staggered or answered from out of reach. Returns what {@code hurt} returns.
     */
    public static boolean techniqueHurt(LivingEntity target, DamageSource source, float amount) {
        techniqueDepth++;
        try {
            return target.hurt(source, amount);
        } finally {
            techniqueDepth--;
        }
    }

    /** Runs {@code hurt} as a technique (as {@link #techniqueHurt}), for one that hurts through a helper of its own. */
    public static void asTechnique(Runnable hurt) {
        techniqueDepth++;
        try {
            hurt.run();
        } finally {
            techniqueDepth--;
        }
    }

    /** Called when damage is about to be applied. Returns the (possibly reduced) amount. */
    public static float onIncomingDamage(LivingEntity target, DamageSource source, float amount) {
        if (applyingHit) {
            return amount;
        }
        CombatState state = CombatStates.getIfPresent(target);
        if (state == null) {
            return amount;
        }
        Entity attacker = source.getEntity();
        if (attacker != null) {
            state.lastHitTaken = target.level().getGameTime();
        }
        if (classify(target, state, attacker) == Outcome.GUARDED) {
            boolean shield = blocksWithShield(target, amount);
            StyleIdentity.Guard guard = StyleSystem.identityOf(target).guard();
            state.shakenBy = attacker == null ? -1 : attacker.getId();
            float sturdy = guardKept(target);
            // Still Water turns part of a mob's own blow aside as it does a NOIRM move's (not a shot: that has no reach)
            float glance = attacker instanceof LivingEntity living && blowInReach(source, attacker, target)
                    ? FlowSystem.guardGlance(target, state, living) : 1f;
            absorbGuardedHit(target, state, amount * glance * VANILLA_POSTURE_PER_DAMAGE * (shield ? SHIELD_POSTURE_MULTIPLIER : guard.posture()) * sturdy, amount * glance);
            return amount * glance * (shield ? SHIELD_DAMAGE_MULTIPLIER : guard.keep()) * sturdy;
        }
        if (attacker != null) {
            state.shakenBy = attacker.getId();
            addPosture(target, state, amount * VANILLA_POSTURE_PER_DAMAGE * UNGUARDED_POSTURE_RATIO);
        }
        return amount;
    }

    /** How an attack from {@code attacker} would resolve against {@code target} right now. */
    public static Outcome classify(LivingEntity target, CombatState state, Entity attacker) {
        if (state.phase == CombatPhase.DODGE && state.phaseTime < state.dodgeIframes
                || target.level().getGameTime() <= state.duel.safeUntil) { // the end of a vanish
            return Outcome.DODGED;
        }
        if (state.guarding && attacker != null && (isFacing(target, attacker) || Byakugan.sees(target, attacker))) {
            long sinceRaised = target.level().getGameTime() - state.guardStartTick;
            return sinceRaised <= parryWindow(target) + FlowSystem.parryBonus(target, attacker) && FlowSystem.parryAllowed(target, state)
                    ? Outcome.PARRIED : Outcome.GUARDED;
        }
        return Outcome.HIT;
    }

    /**
     * The {@code guard} perk (the Hyūga): the share of damage and posture a guard still lets through, 1 without it
     * (+0.3 → 0.7). Gentle Fist and pierce aren't affected: what a guard can't stop it can't stop.
     */
    public static float guardKept(LivingEntity entity) {
        float bonus = com.noirm.traits.Perks.get(entity, com.noirm.traits.Perk.GUARD);
        return Math.max(com.noirm.traits.Perks.MIN_MULTIPLIER, 1f - bonus);
    }

    /**
     * Game ticks until {@code entity}'s current phase ends: its phase clock runs at its time scale times its action
     * speed (a slowed fighter's wind-up lasts longer in ticks than its length says), so an NPC timing an answer to it
     * counts in ticks.
     */
    public static float phaseTicksLeft(LivingEntity entity, CombatState state) {
        float rate = Math.max(0.05f, state.timeScale * com.noirm.jutsu.ModeSystem.actionSpeed(entity));
        return Math.max(0f, state.phaseLength - state.phaseTime) / rate;
    }

    /** {@code entity}'s parry window in ticks: {@link #PARRY_WINDOW} × its style's ({@code identity.guard.parry_window}). */
    public static int parryWindow(LivingEntity entity) {
        return com.noirm.dojutsu.TomoeTree.window(entity, Math.round(PARRY_WINDOW * StyleSystem.identityOf(entity).guard().parryWindow()
                * com.noirm.traits.Perks.mult(entity, com.noirm.traits.Perk.PARRY_WINDOW))); // clan blood (the Hyūga), talents
    }

    /**
     * Vanilla adds its own knockback to every hit. For NOIRM's attacks only the move's own
     * {@code knockback} should apply, so light hits keep the target in range and combos connect.
     */
    public static boolean shouldCancelVanillaKnockback() {
        return applyingHit || quietKnockback;
    }

    /** Set while {@link #withoutVanillaKnockback} runs. */
    private static boolean quietKnockback;

    /**
     * Runs {@code hit} (a jutsu's damage) without vanilla's extra push, for techniques that hold
     * their target in place between blows (64 Palms' waves). Guard, dodge and parry still apply.
     */
    public static void withoutVanillaKnockback(Runnable hit) {
        boolean was = quietKnockback;
        quietKnockback = true;
        try {
            hit.run();
        } finally {
            quietKnockback = was;
        }
    }

    /**
     * Runs {@code hit} as damage no guard, parry or dodge can stop and with no vanilla push: the Gentle Fist's
     * internal damage, which lands inside the body after the palm already connected.
     */
    public static void unblockable(Runnable hit) {
        boolean was = applyingHit;
        boolean quiet = quietKnockback;
        applyingHit = true;
        quietKnockback = true;
        try {
            hit.run();
        } finally {
            applyingHit = was;
            quietKnockback = quiet;
        }
    }

    /**
     * The whole force of the blow {@code attacker} is throwing at {@code target}, from its side and with no cost to
     * anyone: the move's damage over all its palms, with Perception, the weapon and the attacker's flow multipliers
     * (mastery, its style, a spent fighter's weakness). An attacker with no NOIRM move swings its vanilla attack
     * damage. What a Redirect turns (and the Redirect Palm sends back); a parried shot is never one (onShotParried).
     */
    public static float blowForce(LivingEntity attacker, CombatState state, LivingEntity target) {
        if (state == null || state.move == null) {
            AttributeInstance attack = attacker.getAttribute(Attributes.ATTACK_DAMAGE);
            return attack == null ? 0f : (float) attack.getValue();
        }
        CombatMove.Hit hit = state.move.hit();
        MoveFlow played = FlowSystem.flowFor(attacker, state, state.moveId, state.move);
        int palms = played == null ? 1 : Math.max(1, played.palms());
        float flow = FlowSystem.damageMultiplier(attacker, state, state.moveId, state.move, target);
        return (hit.damage() * palms * Perception.damageMultiplier(attacker) + weaponDamage(attacker, target, hit.damage())) * flow;
    }

    /**
     * The part of {@link #blowForce} a held weapon adds (its edge, not the blow's shape): a NOIRM move's weapon bonus,
     * or a mob's attack damage above its bare-handed base. 0 with nothing in hand.
     */
    public static float weaponForce(LivingEntity attacker, CombatState state, LivingEntity target) {
        if (state == null || state.move == null) {
            AttributeInstance attack = attacker.getAttribute(Attributes.ATTACK_DAMAGE);
            return attack == null ? 0f : (float) Math.max(0.0, attack.getValue() - attack.getBaseValue());
        }
        float flow = FlowSystem.damageMultiplier(attacker, state, state.moveId, state.move, target);
        return weaponDamage(attacker, target, state.move.hit().damage()) * flow;
    }

    /** True while a NOIRM move's hit is being applied (rather than a vanilla attack). */
    public static boolean isApplyingHit() {
        return applyingHit;
    }

    /** True while a heavy NOIRM hit (hit-stop 4+ or a knockdown) is being applied. */
    public static boolean isApplyingHeavyHit() {
        return applyingHit && applyingHeavy;
    }

    // ---------------------------------------------------------------- focus

    /** A perfect dodge or parry: everyone near {@code center} slows down for a moment. */
    public static void focus(LivingEntity center) {
        AABB area = center.getBoundingBox().inflate(FOCUS_RADIUS);
        for (LivingEntity other : center.level().getEntitiesOfClass(LivingEntity.class, area, e -> e != center && e.isAlive())) {
            CombatState state = CombatStates.get(other);
            state.timeScale = FOCUS_TIME_SCALE;
            state.timeScaleTicks = FOCUS_TICKS;
            other.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, FOCUS_TICKS, 3, false, false));
        }
        for (Projectile projectile : center.level().getEntitiesOfClass(Projectile.class, area)) {
            projectile.setDeltaMovement(projectile.getDeltaMovement().scale(FOCUS_TIME_SCALE));
        }
        CombatEffects.focus(center);
    }

    // ---------------------------------------------------------------- routing (public for tests)

    /**
     * Which move {@code input} starts, continuing {@code from}'s combo route if it has one, in the
     * fighter's current sub-stance (a move's {@code variants} swap in another move for it).
     */
    public static ResourceLocation resolveMove(LivingEntity entity, ResourceLocation from, AttackInput input) {
        CombatState state = CombatStates.getIfPresent(entity);
        return variant(resolveBase(entity, from, input), state == null ? SubStance.NEUTRAL : state.subStance);
    }

    /** {@code id}'s variant for {@code sub} (one step, so variants can't loop), or {@code id} itself. */
    public static ResourceLocation variant(ResourceLocation id, SubStance sub) {
        CombatMove move = id == null ? null : CombatData.move(id);
        if (move == null || sub == SubStance.NEUTRAL) {
            return id;
        }
        ResourceLocation other = move.variants().get(sub);
        return other != null && CombatData.move(other) != null ? other : id;
    }

    private static ResourceLocation resolveBase(LivingEntity entity, ResourceLocation from, AttackInput input) {
        CombatState state = CombatStates.getIfPresent(entity);
        if (state != null && state.clinchTarget != null) {
            // In a clinch, the grab's routes decide everything: knees, headbutt, throw.
            CombatMove grab = CombatData.move(state.clinchMove);
            return grab == null ? null : route(grab, input);
        }
        // The redesign's flow styles: the position's deck and finisher decide (FlowSystem); old styles fall through.
        ResourceLocation flow = FlowSystem.resolve(entity, state, from, input);
        if (flow != null) {
            return flow;
        }
        if (from != null) {
            CombatMove previous = CombatData.move(from);
            ResourceLocation next = previous == null ? null : route(previous, input);
            if (next != null) {
                return next;
            }
        }
        CombatStyle style = CombatData.style(styleFor(entity));
        return style == null ? null : com.noirm.weapon.WeaponFeel.instead(entity, style.opener(input), false, input == AttackInput.BACK_LIGHT);
    }

    private static ResourceLocation route(CombatMove move, AttackInput input) {
        ResourceLocation next = move.next().get(input);
        if (next == null && input.fallback() != null) {
            next = move.next().get(input.fallback());
        }
        return next;
    }

    /** The fighting style an entity uses: a player's choice, or an NPC's own. */
    public static ResourceLocation styleFor(LivingEntity entity) {
        // A weapon in hand (kunai, staff, sword) brings its own moveset.
        ResourceLocation weapon = com.noirm.weapon.WeaponMoves.styleFor(entity);
        if (weapon != null) {
            // ...or the weapon style the fighter chose for it (an iai katana, a reverse-grip tantō).
            ResourceLocation alt = StyleSystem.weaponStyle(entity, com.noirm.weapon.WeaponMoves.movesetOf(entity));
            return alt != null && CombatData.style(alt) != null ? alt : weapon;
        }
        if (entity instanceof Player player) {
            var data = ShinobiCapability.get(player).orElse(null);
            if (data != null) {
                return StyleSystem.styleOf(data);
            }
        }
        if (entity instanceof CombatStats stats && stats.combatStyle() != null) {
            return stats.combatStyle();
        }
        return CombatData.DEFAULT_STYLE;
    }

    // ---------------------------------------------------------------- internals

    static boolean canAttack(CombatState state) {
        if (state.guarding) {
            return false;
        }
        return state.phase == CombatPhase.IDLE
                || (state.phase == CombatPhase.RECOVERY && state.phaseTime >= state.move.timing().cancelAfter())
                // After a perfect dodge the counter cuts the roll short (once its invulnerable start is over).
                || (state.phase == CombatPhase.DODGE && state.dodgeCounterTicks > 0 && state.phaseTime >= state.dodgePerfect)
                // An evasion's attack follow-ups (a forward step into a dash strike, a draw-step into a fast draw).
                || (state.phase == CombatPhase.DODGE && (CombatState.open(state.clock, state.dashFollowOpen, state.dashFollowClose)
                        || CombatState.open(state.clock, state.fastFollowOpen, state.fastFollowClose)));
    }

    static boolean canDodge(CombatState state) {
        return state.phase == CombatPhase.IDLE || state.phase == CombatPhase.WINDUP || state.phase == CombatPhase.RECOVERY;
    }

    static boolean canGuard(CombatState state) {
        return state.phase == CombatPhase.IDLE || state.phase == CombatPhase.RECOVERY;
    }

    /** C14: a flow style's jab can be cancelled into a guard; a break or a finisher is a commitment. */
    private static boolean mayGuard(LivingEntity entity, CombatState state) {
        if (!canGuard(state) || state.phase == CombatPhase.IDLE) {
            return canGuard(state);
        }
        MoveFlow.Weight weight = FlowSystem.weight(entity, state, state.moveId, state.move);
        return weight == null || weight == MoveFlow.Weight.JAB;
    }

    private static boolean startAttack(LivingEntity entity, CombatState state, AttackInput input) {
        if (SealLock.blocksMelee(entity)) {
            clearBuffer(state); // an attack buffered before the seals doesn't fire through them
            return false;
        }
        ResourceLocation from = state.phase == CombatPhase.RECOVERY ? state.moveId : state.comboFrom;
        if (from != null && state.struckThisMove.isEmpty() && state.hitThisSwing.isEmpty() && from.equals(state.moveId)
                && FlowSystem.weight(entity, state, from, state.move) == MoveFlow.Weight.JAB) {
            from = null; // C8: a jab that met nobody ends the string
        }
        updateSubStance(entity, state);
        // A perfect dodge just opened a window: this attack is the style's counter, from behind or beside.
        LivingEntity dodged = state.dodgeCounterTicks > 0 ? state.dodgeCounterFrom : null;
        boolean dodgeCounter = dodged != null && dodged.isAlive() && dodged.level() == entity.level()
                && entity.distanceTo(dodged) <= DODGE_COUNTER_RANGE && state.clinchTarget == null && input != AttackInput.GRAB;
        if (!dodgeCounter && input != AttackInput.GRAB) {
            MirrorStrike.arm(entity, state); // two tomoe read their move: this attack is it
        }
        // A counter stance just parried: this attack is the style's counter, thrown at once (no slip: rooted).
        boolean riposte = state.riposte && !dodgeCounter && input != AttackInput.GRAB;
        state.riposte = false;
        // Eat It throws back a copy of the move that hit (riposteMove); other ripostes use the style's counter.
        boolean thrownBack = riposte && state.riposteMove != null;
        ResourceLocation id = thrownBack ? state.riposteMove
                : dodgeCounter || riposte ? dodgeCounterMove(entity) : resolveMove(entity, from, input);
        state.riposteMove = null;
        CombatMove move = id == null ? null : CombatData.move(id);
        if (move == null) {
            return false;
        }
        StyleIdentity identity = StyleSystem.identityOf(entity);
        long now = entity.level().getGameTime();
        boolean dashFollow = !dodgeCounter && !riposte && input != AttackInput.GRAB && CombatState.open(now, state.dashFollowOpen, state.dashFollowClose);
        boolean fastFollow = !dodgeCounter && !riposte && input != AttackInput.GRAB && CombatState.open(now, state.fastFollowOpen, state.fastFollowClose);
        state.dashFollowClose = state.fastFollowClose = CombatState.NEVER; // used (or passed up) by this attack
        boolean dash = !dodgeCounter && (dashFollow || isDashInput(entity, input));
        if (dodgeCounter) {
            slipAround(entity, state, dodged);
        }
        LivingEntity target = dodgeCounter ? dodged
                : findTarget(entity, move.hit().range() + com.noirm.senjutsu.SageMode.reachBonus(entity) + com.noirm.creator.Stature.reach(entity) + 1.5f);
        float slow = target == null ? 1f : Perception.slowFactor(target, entity);
        float windup = move.timing().windup() * slow * com.noirm.weapon.WeaponFeel.windup(entity);
        if (dodgeCounter) {
            windup = Math.min(windup, DODGE_COUNTER_WINDUP);
        } else if (riposte) {
            windup = Math.min(windup, RIPOSTE_WINDUP);
        } else {
            int jitter = identity.strike().jitter();
            if (jitter > 0 && windup > 1f) {
                // Irregular timing (the Drunken Fist): the same move never winds up the same way twice.
                windup = Math.max(1f, windup + entity.getRandom().nextInt(jitter * 2 + 1) - jitter);
            }
            if (dash && windup > 1f) {
                windup = Math.max(1f, windup - DASH_STRIKE_WINDUP_CUT);
            }
            if (fastFollow) {
                windup = Math.min(windup, FAST_ATTACK_WINDUP);
            }
        }
        // The fight core: the initiative is a tick faster, and a strike in an exchange falls on its beat.
        if (!dodgeCounter && !riposte) {
            if (state.duel.initiative && windup > 1f) {
                windup = Math.max(1f, windup - FightCore.INITIATIVE_WINDUP);
            }
            windup = FightBeat.nudge(state.duel, now, windup, state.timeScale * com.noirm.jutsu.ModeSystem.actionSpeed(entity));
        }
        windup = com.noirm.dojutsu.TomoeTree.windup(target, windup); // the Insight branch reads it sooner
        state.duel.initiative = false;
        state.duel.onBeat = FightBeat.onBeat(state.duel, state.duel.pressedAt);
        // Just feinted: the real attack comes out fast, and slips through the guard the feint drew.
        boolean feintFollow = !dodgeCounter && !riposte && state.feintTicks > 0 && identity.feint().isPresent();
        if (feintFollow) {
            windup = Math.min(windup, identity.feint().get().windup());
            state.feintTicks = 0;
        }
        state.feintArmed = feintFollow;
        // A strong NPC's tell: a readable glint, and at least the tell's wind-up (a fair window to react).
        CombatMove.Tell tell = dodgeCounter || riposte ? null : CombatTells.tellFor(entity, move);
        if (tell != null) {
            windup = Math.max(windup, CombatTells.ticks(entity, tell));
            CombatTells.show(entity, tell);
        }
        state.unblockable = tell != null && tell.type() == CombatMove.Tell.Type.UNBLOCKABLE;
        // Perception focus: the defender sees this (heavy) attack coming in slow motion.
        if (target != null && slow - 1f >= PERCEPTION_FOCUS_MIN && (!PERCEPTION_FOCUS_HEAVY_ONLY || move.hit().isHeavy())) {
            state.perceivedBy = target.getId();
            state.perceivedSlowdown = slow - 1f;
            CombatEffects.perceptionFocus(target, entity, Math.round(windup) + move.timing().active(), slow - 1f);
        } else {
            state.perceivedBy = -1;
            state.perceivedSlowdown = 0f;
        }
        // Started inside the counter window after a just-frame parry (or a perfect dodge): this attack is the counter.
        state.counterArmed = state.counterTicks > 0 || dodgeCounter || riposte;
        state.counterTicks = 0;
        state.dodgeCountering = dodgeCounter;
        state.dodgeCounterTicks = 0;
        state.dodgeCounterFrom = null;
        state.dashStrike = dash;
        CombatMove previous = from == null ? null : CombatData.move(from);
        state.comboDepth = !dodgeCounter && !riposte && previous != null && route(previous, input) != null ? state.comboDepth + 1 : 0;
        int blend = GarouMimic.copiedBlend(entity, state, id, thrownBack); // before onStart moves him out of Mimic
        state.moveSerial++; // counted before the hooks, so a style's onMoveStart sees this throw's own serial
        FlowSystem.onStart(entity, state, id, move, dodgeCounter || riposte ? null : from); // positions, strings (and the depth)
        state.patternFrom = state.comboDepth > 0 ? from : null;
        PatternMemory.onAttack(entity, id, state.patternFrom); // ninjas fighting you remember your strings
        if (entity instanceof Player who) {
            com.noirm.talk.FightEye.swung(who, id, state.comboDepth == 0);
        }

        if (target != null) {
            Sharingan.onAttackWindup(entity, target, Math.round(windup));
            Byakugan.onAttackWindup(entity, target, Math.round(windup));
        }
        clearBuffer(state);
        state.moveId = id;
        state.move = move;
        state.comboFrom = null;
        state.hitThisSwing.clear();
        state.palmBeat = 0;
        state.struckThisMove.clear();
        if (windup > 0) {
            enterPhase(entity, state, CombatPhase.WINDUP, windup);
        } else {
            enterPhase(entity, state, CombatPhase.ACTIVE, move.timing().active());
            onActiveStart(entity, state);
        }
        CombatEffects.attackStarted(entity, move, Math.round(windup) + move.timing().active() + move.timing().recovery(), blend);
        if (dash) {
            CombatEffects.dashStrike(entity);
        }
        return true;
    }

    /** The style's dodge counter. */
    private static ResourceLocation dodgeCounterMove(LivingEntity entity) {
        ResourceLocation own = FlowSystem.hooks(entity).counterOverride(entity, CombatStates.get(entity));
        if (own != null && CombatData.move(own) != null) {
            return own;
        }
        CombatStyle style = CombatData.style(styleFor(entity));
        ResourceLocation id = style == null ? CombatStyle.DEFAULT_COUNTER : style.counterMove();
        return CombatData.move(id) != null ? id : CombatStyle.DEFAULT_COUNTER;
    }

    /**
     * A dash strike: the forward inputs (sent while sprinting). NPCs ask for them only when they
     * mean to dash; a player must really be moving fast (or sprinting) when it reaches the server.
     */
    private static boolean isDashInput(LivingEntity entity, AttackInput input) {
        if (input != AttackInput.FORWARD_LIGHT && input != AttackInput.FORWARD_HEAVY) {
            return false;
        }
        if (!(entity instanceof Player)) {
            return true;
        }
        Vec3 motion = entity.getDeltaMovement();
        return entity.isSprinting() || motion.x * motion.x + motion.z * motion.z >= DASH_STRIKE_SPEED * DASH_STRIKE_SPEED;
    }

    /**
     * The dodge counter's slip: to {@link #DODGE_COUNTER_DISTANCE} behind {@code enemy} (beside
     * them after a side dodge), facing them. Stays put if a wall is in the way.
     */
    private static void slipAround(LivingEntity entity, CombatState state, LivingEntity enemy) {
        Vec3 facing = Vec3.directionFromRotation(0, enemy.getYRot());
        Vec3 side = new Vec3(-facing.z, 0, facing.x); // the enemy's left
        Vec3 offset;
        if (Math.abs(state.dodgeStrafe) >= DODGE_COUNTER_SIDE) {
            // A side dodge: come in from the side you dodged to (as seen from the enemy).
            Vec3 toMe = entity.position().subtract(enemy.position());
            offset = side.scale(Math.signum(toMe.dot(side)) == 0 ? 1 : Math.signum(toMe.dot(side)));
        } else {
            offset = facing.scale(-1);
        }
        double reach = DODGE_COUNTER_DISTANCE + enemy.getBbWidth() / 2;
        Vec3 spot = enemy.position().add(offset.scale(reach));
        Vec3 from = entity.position();
        AABB moved = entity.getBoundingBox().move(spot.subtract(from));
        if (!entity.level().noCollision(entity, moved)) {
            spot = from; // no room: counter from where you stand
        }
        double dx = enemy.getX() - spot.x, dz = enemy.getZ() - spot.z;
        float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90f;
        if (entity instanceof net.minecraft.server.level.ServerPlayer player) {
            player.connection.teleport(spot.x, spot.y, spot.z, yaw, player.getXRot());
        } else {
            entity.moveTo(spot.x, spot.y, spot.z, yaw, entity.getXRot());
        }
        entity.setYRot(yaw);
        entity.setYHeadRot(yaw);
        entity.setYBodyRot(yaw);
        entity.setDeltaMovement(Vec3.ZERO);
        entity.hurtMarked = true;
        CombatEffects.dodgeCounter(entity, from, spot);
    }

    // ---------------------------------------------------------------- sub-stances

    /**
     * The sub-stance {@code entity} is in now: air (off the ground for a while), low (crouching),
     * defensive (guarding, or hit recently), aggressive (in a string, or landed a hit recently), or
     * neutral. Whichever of the last two happened more recently wins. A style without that
     * sub-stance stays neutral.
     */
    public static SubStance pickSubStance(LivingEntity entity) {
        CombatState state = CombatStates.get(entity);
        CombatStyle style = CombatData.style(styleFor(entity));
        SubStance sub = rawSubStance(entity, state);
        return style == null || style.has(sub) ? sub : SubStance.NEUTRAL;
    }

    private static SubStance rawSubStance(LivingEntity entity, CombatState state) {
        if (state.airTicks >= AIR_STANCE_TICKS && !entity.onGround()) {
            return SubStance.AIR;
        }
        if (entity.isCrouching()) {
            return SubStance.LOW;
        }
        long now = entity.level().getGameTime();
        boolean attacking = state.phase == CombatPhase.WINDUP || state.phase == CombatPhase.ACTIVE || state.phase == CombatPhase.RECOVERY;
        boolean defensive = state.guarding || now - state.lastHitTaken <= DEFENSIVE_TICKS;
        boolean aggressive = (attacking && state.comboDepth >= 1) || now - state.lastHitDealt <= AGGRESSIVE_TICKS;
        if (state.guarding) {
            return SubStance.DEFENSIVE;
        }
        if (defensive && aggressive) {
            return state.lastHitTaken >= state.lastHitDealt ? SubStance.DEFENSIVE : SubStance.AGGRESSIVE;
        }
        return defensive ? SubStance.DEFENSIVE : aggressive ? SubStance.AGGRESSIVE : SubStance.NEUTRAL;
    }

    /** Recomputes the sub-stance and its stance; tells the HUD and the animation when they change. */
    private static void updateSubStance(LivingEntity entity, CombatState state) {
        SubStance sub = pickSubStance(entity);
        CombatStyle style = CombatData.style(styleFor(entity));
        CombatStyle.Stance stance = style == null ? null : style.stance(sub);
        ResourceLocation animation = stance == null ? null : stance.animation();
        ResourceLocation position = FlowSystem.stance(entity, state, sub);
        if (position != null) {
            animation = position; // a flow style stands in its position's stance
        }
        int switchTicks = stance == null ? 2 : stance.switchTicks();
        if (sub != state.subStance || !java.util.Objects.equals(animation, state.stanceAnimation) || switchTicks != state.stanceSwitch) {
            state.subStance = sub;
            state.stanceAnimation = animation;
            state.stanceSwitch = switchTicks;
            state.markDirty();
            if (entity instanceof CombatAnimated animated) {
                animated.setCombatStance(animation, sub, switchTicks);
            }
        }
    }

    /** A dodge picked by context (a buffered dodge going off). */
    private static boolean doDodge(LivingEntity entity, CombatState state, float forward, float strafe) {
        EvasionContext c = Evasions.context(entity, forward, strafe, state.bufferedBackHeld);
        ResourceLocation id = Evasions.choose(entity, c);
        return performEvasion(entity, state, id, Evasions.orRoll(id), c, 1f, 1f, null);
    }

    /**
     * The style's own dodge (the roll) scaled: {@code reach} and {@code staminaShare} scale its distance and cost (a
     * sway is a small dodge); {@code animation} overrides the look (null = the style's for that direction).
     */
    private static boolean doDodge(LivingEntity entity, CombatState state, float forward, float strafe, float reach, float staminaShare,
                                   ResourceLocation animation) {
        EvasionContext c = Evasions.context(entity, forward, strafe, false);
        return performEvasion(entity, state, Evasions.ROLL, Evasions.orRoll(Evasions.ROLL), c, reach, staminaShare, animation);
    }

    /**
     * Performs {@code evasion} (see {@link Evasion}): pays for it (stamina, chakra, its jutsu), moves the body, sets its
     * i-frames and perfect window, plays its look and opens its follow-ups. A {@code from_style} evasion (the roll)
     * takes all of that from the style's own dodge, so every style dodges as it always did.
     */
    static boolean performEvasion(LivingEntity entity, CombatState state, ResourceLocation id, Evasion evasion, EvasionContext c,
                                  float reach, float staminaShare, ResourceLocation animation) {
        StyleIdentity.Dodge style = StyleSystem.identityOf(entity).dodge();
        boolean fromStyle = evasion.fromStyle();
        float forward = c.forward(), strafe = c.strafe();
        if (forward == 0 && strafe == 0) {
            forward = -1;
        }
        Player player = entity instanceof Player p ? p : null;
        boolean free = player != null && player.getAbilities().instabuild;
        float stamina = DODGE_STAMINA_COST * (fromStyle ? style.stamina() : evasion.cost().stamina()) * staminaShare;
        float chakra = evasion.cost().chakra();
        ShinobiData data = player == null ? null : ShinobiCapability.get(player).orElse(null);
        if (data != null && !free && (data.getStamina() < stamina || data.getUsableChakra() < chakra)) {
            CombatEffects.outOfStamina(entity);
            return false;
        }
        if (chakra > 0 && entity instanceof com.noirm.entity.SparringNinja ninja && ninja.chakra() < chakra) {
            return false;
        }
        if (evasion.jutsu().isPresent() && evasion.action() != Evasion.Action.MOVE) {
            // A ninja evasion: the jutsu is paid (its chakra, its cooldown) and, for a jutsu action, cast now.
            if (!com.noirm.jutsu.JutsuCaster.castAsEvasion(entity, evasion.jutsu().get(), evasion.action() == Evasion.Action.JUTSU)) {
                return false;
            }
        }
        if (data != null && !free) {
            data.tryConsumeStamina(stamina);
            if (chakra > 0) {
                data.tryConsumeChakra(chakra);
            }
        } else if (chakra > 0 && entity instanceof com.noirm.entity.SparringNinja ninja) {
            ninja.tryUseChakra(chakra);
        }
        stopGuard(entity, state);
        clearBuffer(state);
        float length = Mth.sqrt(forward * forward + strafe * strafe);
        forward /= length;
        strafe /= length;
        Evasion.Motion motion = evasion.motion();
        if ("random_side".equals(motion.direction())) {
            forward = -0.3f;
            strafe = entity.getRandom().nextBoolean() ? 1f : -1f;
        } else if ("back".equals(motion.direction())) {
            forward = -1;
            strafe = 0;
        }
        state.dodgeStrafe = strafe;
        long now = entity.level().getGameTime();
        state.clock = now;
        int ticks = fromStyle ? style.ticks() : evasion.timing().ticks();
        int iframes = fromStyle ? style.iframes() : evasion.timing().iframes();
        int perfect = fromStyle ? style.perfect() : evasion.timing().perfect();
        float yaw = entity.getYRot() * Mth.DEG_TO_RAD;
        double x = strafe * Mth.cos(yaw) - forward * Mth.sin(yaw);
        double z = forward * Mth.cos(yaw) + strafe * Mth.sin(yaw);
        double speed = DODGE_SPEED * (fromStyle ? style.speed() : motion.speed()) * reach;
        float lift = fromStyle ? style.lift() : motion.lift();
        state.orbitAround = null;
        state.evasionSpeed = 0;
        switch (fromStyle ? "dash" : motion.type()) {
            case "orbit" -> {
                LivingEntity around = c.lockTarget();
                if (around != null) {
                    // Around the target: the step per tick so the whole arc fits in the evasion's moving ticks.
                    int moving = Math.max(1, motion.curve().isEmpty() ? Math.max(iframes, ticks / 2) : motion.curve().size());
                    state.orbitAround = around;
                    state.orbitSign = strafe >= 0 ? 1f : -1f;
                    state.orbitStep = motion.arc() * Mth.DEG_TO_RAD / moving;
                    state.evasionSpeed = moving; // ticks left to orbit
                    entity.setDeltaMovement(0, entity.onGround() ? lift : entity.getDeltaMovement().y, 0);
                } else {
                    entity.setDeltaMovement(x * speed, entity.onGround() ? lift : entity.getDeltaMovement().y, z * speed);
                }
            }
            case "wall" -> {
                Vec3 out = c.wallNormal() != null ? c.wallNormal() : new Vec3(x, 0, z);
                entity.setDeltaMovement(out.x * speed, lift, out.z * speed);
                state.airEvasionUsed = false; // off the wall: one more air step
                entity.fallDistance = 0;
            }
            case "none" -> {
                Vec3 m = entity.getDeltaMovement();
                entity.setDeltaMovement(m.x * 0.3, entity.onGround() ? 0 : Math.max(m.y, 0), m.z * 0.3);
            }
            default -> {
                double y = entity.onGround() ? lift : (c.airborne() && lift > 0.2f ? lift : entity.getDeltaMovement().y);
                entity.setDeltaMovement(x * speed, y, z * speed);
                if (!fromStyle && !motion.curve().isEmpty()) {
                    state.evasionDirX = x;
                    state.evasionDirZ = z;
                    state.evasionSpeed = speed;
                }
            }
        }
        if (c.airborne() && evasion.when().airborne().orElse(false)) {
            state.airEvasionUsed = true;
            entity.fallDistance = 0;
        }
        entity.hurtMarked = true;

        state.moveId = null;
        state.move = null;
        state.comboFrom = null;
        state.perfectDodgeUsed = false;
        state.dodgeIframes = iframes;
        state.dodgePerfect = com.noirm.dojutsu.TomoeTree.window(entity, perfect);
        state.evasion = evasion;
        state.evasionId = id;
        state.evasions++;
        if (evasion.cost().cooldown() > 0) {
            state.evasionReadyAt.put(id, now + evasion.cost().cooldown());
        }
        openFollowUps(state, evasion, now, iframes);
        if (evasion.action() == Evasion.Action.SUBSTITUTION) {
            // The log waits for the hit that's coming (at least as long as the evasion).
            com.noirm.jutsu.Substitution.arm(entity, Math.max(ticks, Math.min(40, c.incomingTicks() + 2)));
        }
        enterPhase(entity, state, CombatPhase.DODGE, ticks);
        com.noirm.movement.MovementFeel.noteDodge(entity); // a dodge is the roll that skips landing recovery
        ResourceLocation look = animation != null ? animation
                : fromStyle ? dodgeAnimation(style, forward, strafe) : evasionAnimation(evasion, style, forward, strafe);
        CombatEffects.dodge(entity, forward, strafe, ticks, look);
        TrainingSystem.onDodge(entity);
        return true;
    }

    /** Opens the evasion's follow-up windows (the counter opens later, on a perfect dodge). */
    private static void openFollowUps(CombatState state, Evasion evasion, long now, int iframes) {
        state.dashFollowOpen = state.dashFollowClose = CombatState.NEVER;
        state.fastFollowOpen = state.fastFollowClose = CombatState.NEVER;
        state.jutsuFollowOpen = state.jutsuFollowClose = CombatState.NEVER;
        state.chainFollowOpen = state.chainFollowClose = CombatState.NEVER;
        state.chainInto = List.of();
        for (Evasion.FollowUp f : evasion.followUps()) {
            long open = now + (f.opens() >= 0 ? f.opens() : iframes);
            long close = open + f.window();
            switch (f.kind()) {
                case DASH_STRIKE -> { state.dashFollowOpen = open; state.dashFollowClose = close; }
                case FAST_ATTACK -> { state.fastFollowOpen = open; state.fastFollowClose = close; }
                case JUTSU -> { state.jutsuFollowOpen = open; state.jutsuFollowClose = close; }
                case EVASION -> { state.chainFollowOpen = open; state.chainFollowClose = close; state.chainInto = f.into(); }
                case COUNTER -> { }
            }
        }
    }

    /** Each tick of an evasion: a displacement curve keeps pushing, an orbit keeps circling its target. */
    private static void evasionMotion(LivingEntity entity, CombatState state) {
        int tick = (int) state.phaseTime;
        LivingEntity around = state.orbitAround;
        if (around != null) {
            if (state.evasionSpeed <= 0 || !around.isAlive() || around.level() != entity.level()) {
                state.orbitAround = null;
                return;
            }
            state.evasionSpeed--;
            Vec3 center = around.position();
            Vec3 from = entity.position().subtract(center);
            double radius = Math.max(1.2, Math.sqrt(from.x * from.x + from.z * from.z));
            double angle = Math.atan2(from.z, from.x) - state.orbitSign * state.orbitStep;
            Vec3 next = center.add(Math.cos(angle) * radius, 0, Math.sin(angle) * radius);
            Vec3 m = entity.getDeltaMovement();
            entity.setDeltaMovement(next.x - entity.getX(), m.y, next.z - entity.getZ());
            if (!(entity instanceof Player)) {
                float yaw = (float) (Mth.atan2(center.z - next.z, center.x - next.x) * Mth.RAD_TO_DEG) - 90f;
                entity.setYRot(yaw);
                entity.setYHeadRot(yaw);
                entity.setYBodyRot(yaw);
            }
            entity.hurtMarked = true;
            return;
        }
        List<Float> curve = state.evasion.motion().curve();
        if (state.evasionSpeed > 0 && tick < curve.size()) {
            double v = state.evasionSpeed * curve.get(tick);
            Vec3 m = entity.getDeltaMovement();
            entity.setDeltaMovement(state.evasionDirX * v, m.y, state.evasionDirZ * v);
            entity.hurtMarked = true;
        }
    }

    /** An evasion's look for the direction it went: its own clip, else the style's dodge for that direction. */
    static ResourceLocation evasionAnimation(Evasion evasion, StyleIdentity.Dodge style, float forward, float strafe) {
        String direction = Math.abs(strafe) > Math.abs(forward) ? (strafe > 0 ? "left" : "right") : forward >= 0 ? "forward" : "back";
        ResourceLocation own = evasion.animations().get(direction);
        if (own == null) {
            own = evasion.animations().get("any");
        }
        return own != null ? own : dodgeAnimation(style, forward, strafe);
    }

    private static void startGuard(LivingEntity entity, CombatState state) {
        if (state.phase == CombatPhase.RECOVERY) {
            enterPhase(entity, state, CombatPhase.IDLE, 0);
        }
        if (!state.guarding) {
            state.lastGuardMet = state.guardMet; // the guard's history (a style may judge its rhythm: FlowHooks.parryAllowed)
            state.guardMet = false;
            // a guard already up isn't raised again: pressing it again (an NPC re-reading a wind-up) keeps its window
            state.guardStartTick = entity.level().getGameTime();
        }
        state.guarding = true;
        state.comboFrom = null;
        clearBuffer(state);
        AttributeInstance speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null && speed.getModifier(GUARD_SLOW_ID) == null) {
            // The style's guard speed: an armoured guard plods, a parry guard stays light on its feet.
            float factor = StyleSystem.identityOf(entity).guard().speed();
            speed.addTransientModifier(new AttributeModifier(GUARD_SLOW_ID, "noirm_guard", factor - 1f, AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
        state.markDirty();
        notifyListener(entity, state);
    }

    private static void stopGuard(LivingEntity entity, CombatState state) {
        if (!state.guarding) {
            return;
        }
        state.guarding = false;
        state.guardDownTick = entity.level().getGameTime();
        AttributeInstance speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(GUARD_SLOW_ID);
        }
        state.markDirty();
        notifyListener(entity, state);
    }

    private static void advance(LivingEntity entity, CombatState state) {
        switch (state.phase) {
            case WINDUP -> {
                enterPhase(entity, state, CombatPhase.ACTIVE, state.move.timing().active());
                onActiveStart(entity, state);
            }
            case ACTIVE -> enterPhase(entity, state, CombatPhase.RECOVERY,
                    Math.max(1, state.move.timing().recovery() - FlowSystem.recoveryCut(entity, state.moveId, state.move)));
            case RECOVERY -> {
                state.comboFrom = state.moveId;
                state.comboResetTicks = COMBO_RESET_TICKS;
                enterPhase(entity, state, CombatPhase.IDLE, 0);
            }
            case DODGE, STAGGER -> enterPhase(entity, state, CombatPhase.IDLE, 0);
            case IDLE -> { }
        }
    }

    private static void enterPhase(LivingEntity entity, CombatState state, CombatPhase phase, float length) {
        if (phase == CombatPhase.DODGE || phase == CombatPhase.STAGGER) {
            // the guard came down for a dodge or a stun, not a flutter: no tap lock after it (a blow that touches
            // someone clears it too, in applyHit; a move thrown at air doesn't, or a Stone between guards would reset it)
            state.guardDownTick = -1;
        }
        state.phase = phase;
        state.phaseTime = 0;
        state.phaseLength = length;
        notifyListener(entity, state);
    }

    private static void consumeBuffer(LivingEntity entity, CombatState state) {
        if (state.bufferTicks <= 0) {
            return;
        }
        if (state.bufferedDodge && canDodge(state)) {
            doDodge(entity, state, state.bufferedForward, state.bufferedStrafe);
        } else if (state.bufferedAttack != null && canAttack(state)) {
            startAttack(entity, state, state.bufferedAttack);
        }
    }

    private static void clearBuffer(CombatState state) {
        state.bufferedAttack = null;
        state.bufferedDodge = false;
        state.bufferTicks = 0;
    }

    private static void onActiveStart(LivingEntity entity, CombatState state) {
        float lunge = state.move.hit().lunge() + (state.dashStrike ? DASH_STRIKE_LUNGE : 0f);
        if (lunge > 0) {
            Vec3 facing = Vec3.directionFromRotation(0, entity.getYHeadRot());
            entity.setDeltaMovement(entity.getDeltaMovement().add(facing.x * lunge, 0, facing.z * lunge));
            entity.hurtMarked = true;
        }
        CombatEffects.swing(entity, state.move);
        com.noirm.weapon.WeaponFeel.followThrough(entity, state.move);
        MoveFlow flow = FlowSystem.flowFor(entity, state, state.moveId, state.move);
        if (flow != null && flow.palms() > 1) {
            FlowSystem.palm(entity, state); // a flood's first palm (the later ones come from sweep)
        }
    }

    private static void sweep(LivingEntity attacker, CombatState state) {
        MoveFlow flow = FlowSystem.flowFor(attacker, state, state.moveId, state.move);
        if (flow == null || flow.palms() <= 1) {
            sweepOnce(attacker, state);
            return;
        }
        // A many-palm move (MoveFlow#palms: Water Stream's floods) splits its active frames into beats; each new beat may
        // hit the same targets again. A fast fighter (action speed) can cross more than one beat in a tick: every beat
        // crossed still lands, in order, so no palm of the flood is lost.
        int beat = flow.beatAt(state.phaseTime, state.phaseLength);
        ResourceLocation moveId = state.moveId;
        sweepOnce(attacker, state);
        while (state.palmBeat < beat && state.phase == CombatPhase.ACTIVE && moveId.equals(state.moveId)) {
            state.palmBeat++;
            state.hitThisSwing.clear();
            FlowSystem.palm(attacker, state);
            sweepOnce(attacker, state);
        }
    }

    private static void sweepOnce(LivingEntity attacker, CombatState state) {
        CombatMove.Hit hit = state.move.hit();
        float range = hit.range() + com.noirm.senjutsu.SageMode.reachBonus(attacker) // Sage Mode's aura reaches a little further
                + com.noirm.creator.Stature.reach(attacker); // and so do long arms
        AABB area = attacker.getBoundingBox().inflate(range + 1);
        int sweeping = sweepingLevel(attacker);
        float arc = Math.min(360f, hit.arc() + SWEEP_ARC_PER_LEVEL * sweeping);
        int hits = 0;
        for (LivingEntity target : attacker.level().getEntitiesOfClass(LivingEntity.class, area,
                t -> t != attacker && t.isAlive() && !t.isSpectator() && !attacker.isAlliedTo(t) && !com.noirm.ally.Crew.sameSide(attacker, t)
                        && !state.hitThisSwing.contains(t.getId()) && inSwing(attacker, t, range, arc))) {
            // The weapon wears once per swing, like vanilla (on the first one hit); the rest is the sweep.
            boolean first = state.hitThisSwing.isEmpty();
            state.hitThisSwing.add(target.getId());
            applyHit(attacker, state, target, state.move, first);
            checkBroken(target, attacker);
            if (state.move == null || state.phase == CombatPhase.STAGGER) {
                return; // a clash or a parry stopped the swing here
            }
            hits++;
        }
        com.noirm.aburame.Swarms.meleeSweep(attacker, range, hit.damage()); // a swing thins any enemy swarm in its path
        if (hit.damage() > 0) { // bronze is no body, but it can be struck
            com.noirm.rinnegan.RinneBell.swing(attacker, range, (hit.damage() * Perception.damageMultiplier(attacker) + weaponDamage(attacker, null, hit.damage()))
                    * FightCore.damage(state));
        }
        if (hits > 0 && sweeping > 0 && attacker.level() instanceof net.minecraft.server.level.ServerLevel level) {
            Vec3 front = attacker.position().add(Vec3.directionFromRotation(0, attacker.getYHeadRot()).scale(1.2))
                    .add(0, attacker.getBbHeight() * 0.55, 0);
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.SWEEP_ATTACK, front.x, front.y, front.z, 1, 0, 0, 0, 0);
            level.playSound(null, attacker.getX(), attacker.getY(), attacker.getZ(), com.noirm.sound.NoirmSounds.SWING_HEAVY.get(),
                    attacker.getSoundSource(), 1f, 1f);
        }
    }

    private static void applyHit(LivingEntity attacker, CombatState attackerState, LivingEntity target, CombatMove move, boolean firstOfSwing) {
        if (move.hit().damage() > 0) {
            attackerState.guardDownTick = -1; // the guard came down for a blow that reached someone: no flutter
        }
        if (substituted(target, attacker) || HyugaTechniques.deflect(target, attacker)) {
            return;
        }
        if (Scenes.inScene(target)) {
            return; // in a paired scene: out of reach
        }
        if (com.noirm.rinnegan.RinneArms.catches(target, attacker)) {
            return; // one of the Warriors' arms was watching
        }
        CombatState targetState = CombatStates.get(target);
        if (strongMeet(attacker, attackerState, target, targetState)) {
            return; // two strong attacks met: a struggle instead of a hit
        }
        if (FightCore.clash(attacker, attackerState, target, targetState)) {
            return; // two strikes met: a clash, and neither lands
        }
        Outcome outcome = classify(target, targetState, attacker);
        if (outcome == Outcome.DODGED) {
            onDodged(target, targetState, attacker);
            return;
        }
        if (outcome == Outcome.HIT && FlowSystem.autoGuard(target, targetState, attacker, attackerState.moveId)) {
            outcome = Outcome.GUARDED; // Garou has seen this one: he blocks it by himself
            CombatEffects.guarded(target);
        }
        if (outcome == Outcome.GUARDED || outcome == Outcome.PARRIED) {
            com.noirm.weapon.WeaponFeel.sparks(attacker, target, outcome == Outcome.PARRIED);
        }
        // A counter (after a just-frame parry) can't be guarded or parried.
        boolean counter = attackerState.hasCounter();
        // ...and neither can a blow whose red tell said so (a strong NPC's unblockable move): only a dodge works.
        if ((counter || attackerState.unblockable) && (outcome == Outcome.GUARDED || outcome == Outcome.PARRIED)) {
            outcome = Outcome.HIT;
        }
        // A flood's later palms come too close together to time: only its first palm can be parried, the rest are
        // guarded (or dodged), so a flood that has started keeps pouring through a parry.
        if (outcome == Outcome.PARRIED && attackerState.palmBeat > 0) {
            outcome = Outcome.GUARDED;
        }
        // Water Stream's Stone in the Stream: the next jab slides off the laid palm. Not a parry: nobody is staggered and
        // no counter comes, the blow only misses (a counter or a red tell still lands). The style pays it out itself.
        if (outcome == Outcome.HIT && !counter && !attackerState.unblockable && move.hit().clinch() == CombatMove.Hit.Clinch.NONE
                && FlowSystem.slipsOff(target, targetState, attacker, attackerState)) {
            return;
        }
        // Eat It takes a guarded blow on purpose; a perfect parry is still a parry (it wins outright)
        if (outcome == Outcome.GUARDED && move.hit().clinch() == CombatMove.Hit.Clinch.NONE && !move.hit().guardBreak()
                && !FlowSystem.breaksGuard(attacker, attackerState, attackerState.moveId) && FlowSystem.canEatIt(target, targetState)) {
            eatIt(attacker, attackerState, target, targetState, move);
            return;
        }
        if (outcome == Outcome.PARRIED) {
            onParried(target, targetState, attacker);
            return;
        }
        CombatMove.Hit hit = move.hit();
        if (hit.clinch() == CombatMove.Hit.Clinch.GRAB) {
            grab(attacker, attackerState, target, targetState);
            return; // grabs ignore guard: that's what they're for
        }
        // A fighter held in your clinch can't guard.
        boolean guarded = outcome == Outcome.GUARDED && targetState.clinchedBy != attacker;
        // A guard break shatters the guard that blocks it (a parry still beats it, above).
        // (or a flow style says this blow does: the Rock Smashing Fist's last palm breaks any guard)
        boolean guardBroken = guarded && (hit.guardBreak() || FlowSystem.breaksGuard(attacker, attackerState, attackerState.moveId));
        if (guardBroken) {
            postureBreak(target, targetState);
            CombatEffects.guardBreak(attacker, target);
            guarded = false;
        }
        long now = attacker.level().getGameTime();
        targetState.lastHitTaken = now;
        // Gentle Fist (Byakugan open): more posture damage, and a guard keeps out less.
        boolean gentleFist = GentleFistStyle.strikes(attacker);
        Strike strike = strike(attacker, attackerState, target, targetState, move, gentleFist);
        float damage = strike.damage();
        float posture = strike.posture();
        StyleIdentity style = StyleSystem.identityOf(attacker);
        CombatMove.Effects effects = move.effects();
        if (guardBroken) {
            damage *= GUARD_BREAK_DAMAGE;
        }
        if (counter) {
            damage *= COUNTER_DAMAGE;
            attackerState.counterArmed = false;
            attackerState.counterTicks = 0;
            CombatEffects.counterHit(attacker, target);
        }
        // The defender's style: an armoured strike in progress shrugs off part of the hit and doesn't flinch.
        StyleIdentity.Guard defence = StyleSystem.identityOf(target).guard();
        float armour = armourOf(targetState);
        if (armour > 0f && (hit.isHeavy() || hit.knockdown()) && com.noirm.weapon.WeaponFeel.great(target)) {
            armour = 0f; // a great blade's own weight carries it through light hits, never through a heavy one
        }
        if (armour > 0f && !guardBroken) {
            damage *= 1f - armour;
            CombatEffects.armoured(target);
        }
        boolean airborne = !target.onGround() && !guarded;
        if (airborne) {
            damage *= Math.max(0.5f, 1f - 0.1f * targetState.juggleHits);
        }
        if (guarded) {
            if (target instanceof Player who) {
                com.noirm.talk.FightEye.answered(who, attacker, "guard");
            }
            boolean shield = !gentleFist && blocksWithShield(target, damage); // Gentle Fist goes through shields
            float pierce = hit.pierce();
            if (attackerState.feintArmed && style.feint().isPresent()) {
                // The feint drew the guard up: the real blow slips through it and rocks it harder.
                pierce = Math.max(pierce, style.feint().get().pierce());
                posture *= style.feint().get().posture();
                CombatEffects.feintLanded(attacker, target);
            }
            float sturdy = guardKept(target); // the guard perk (Hyūga): a sturdier guard
            targetState.shakenBy = attacker.getId();
            float glance = FlowSystem.guardGlance(target, targetState, attacker); // Still Water turns part of it aside
            posture *= glance;
            damage *= glance;
            absorbGuardedHit(target, targetState, posture * (shield ? SHIELD_POSTURE_MULTIPLIER : defence.posture()) * sturdy, damage);
            float kept = Math.max(gentleFist ? Byakugan.GENTLE_FIST_GUARD : (shield ? SHIELD_DAMAGE_MULTIPLIER : defence.keep()) * sturdy, pierce);
            // a blocked break still lets half through (weighed as it is thrown: a copied finisher on a Mimic button is a jab)
            damage *= FlowSystem.guardKeep(FlowSystem.weight(attacker, attackerState, attackerState.moveId, move), kept);
        } else {
            if (!guardBroken) {
                targetState.shakenBy = attacker.getId();
                addPosture(target, targetState, posture * UNGUARDED_POSTURE_RATIO);
            }
            boolean floored = hit.knockdown() || hit.ender() == CombatMove.Hit.Ender.KNOCKDOWN;
            if (armour <= 0f || floored) {
                stagger(target, targetState, floored ? Math.max(hit.hitstun(), KNOCKDOWN_TICKS) : hit.hitstun());
            }
        }
        boolean loaded = com.noirm.master.ChakraStrength.loads(attacker, hit.isHeavy() || hit.knockdown(), guarded); // Tsunade's fist
        if (loaded) {
            damage *= com.noirm.master.ChakraStrength.DAMAGE;
        }
        attackerState.feintArmed = false;
        if (hit.clinch() == CombatMove.Hit.Clinch.RELEASE && attackerState.clinchTarget == target) {
            releaseClinch(attacker, attackerState);
        }

        // a many-palm move is one blow for everything outside the fight: the weapon wears, enchantments fire, training
        // counts and the victim cries out on its first contact only: a later palm lands quiet (QuietPalms)
        boolean firstPalm = attackerState.firstContact(target);
        boolean hurt;
        applyingHit = true;
        applyingHeavy = hit.isHeavy() || hit.knockdown();
        try {
            target.invulnerableTime = 0;
            float dealt = damage;
            DamageSource source = damageSource(attacker);
            BooleanSupplier landing = () -> ChakraReinforcement.hurt(target, source, dealt, ChakraReinforcement.Kind.MELEE);
            hurt = firstPalm ? landing.getAsBoolean() : QuietPalms.quietly(target, source, landing);
        } finally {
            applyingHit = false;
            applyingHeavy = false;
        }
        if (!hurt) {
            return;
        }
        attacker.setLastHurtMob(target); // like a vanilla attack: crew mates fight what their leader fights
        attackerState.lastHitDealt = now;
        FlowSystem.onHitLanded(attacker, attackerState, target, targetState, attackerState.moveId, move, guarded);
        if (firstPalm) {
            FightCore.hitLanded(attacker, attackerState, target, targetState, attackerState.moveId,
                    FlowSystem.weight(attacker, attackerState, attackerState.moveId, move), guarded);
        }
        CombatMove.Hit.Ender ender = guarded ? CombatMove.Hit.Ender.NONE : hit.ender();
        applyWeaponEffects(attacker, target, guarded, firstOfSwing && firstPalm);

        float yaw = attacker.getYHeadRot() * Mth.DEG_TO_RAD;
        float knockback = (hit.knockback() + KNOCKBACK_PER_LEVEL * EnchantmentHelper.getKnockbackBonus(attacker)) * (guarded ? 0.4f : 1f)
                * (armour > 0f ? ARMOUR_KNOCKBACK : 1f);
        boolean great = com.noirm.weapon.WeaponFeel.great(attacker);
        if (great) {
            knockback *= com.noirm.weapon.WeaponFeel.GREAT_KNOCKBACK;
        }
        if (loaded) {
            knockback = Math.max(0.6f, knockback) * com.noirm.master.ChakraStrength.THROW;
            com.noirm.master.ChakraStrength.landed(attacker, target);
        }
        if (ender == CombatMove.Hit.Ender.SPLAT) {
            knockback = Math.max(knockback, ENDER_SPLAT_KNOCKBACK);
        }
        boolean splatted = !guarded && knockback >= WALL_SPLAT_KNOCKBACK && wallSplat(attacker, target, targetState, damage, knockback);
        if (knockback > 0 && !splatted) {
            target.knockback(knockback, Mth.sin(yaw), -Mth.cos(yaw));
        }
        float lift = ender == CombatMove.Hit.Ender.LAUNCH ? Math.max(hit.lift(), ENDER_LAUNCH_LIFT) : hit.lift();
        if (!guarded && !splatted && lift > 0) {
            Vec3 motion = target.getDeltaMovement();
            target.setDeltaMovement(motion.x, Math.max(motion.y, lift), motion.z);
        } else if (airborne && firstPalm && !splatted && targetState.juggleHits < MAX_JUGGLE) {
            // Juggle: hits in the air keep them up, a little less each time.
            Vec3 motion = target.getDeltaMovement();
            target.setDeltaMovement(motion.x * 0.5, Math.max(motion.y, JUGGLE_FLOAT), motion.z * 0.5);
        }
        if (airborne && firstPalm) {
            targetState.juggleHits++; // a flood's later palms don't stack the juggle (one blow, one float)
        }
        if (!guarded && (hit.knockdown() || ender == CombatMove.Hit.Ender.KNOCKDOWN) && !splatted) {
            Vec3 motion = target.getDeltaMovement();
            target.setDeltaMovement(motion.x, Math.max(motion.y, 0.3), motion.z);
            CombatEffects.knockdown(target);
        }
        if (hit.chakra() > 0) {
            drainChakra(target, targetState, hit.chakra() * (guarded ? 0.5f : 1f));
        }
        float drain = style.strike().staminaDrain() + effects.staminaDrain();
        if (drain > 0f) {
            drainStamina(target, targetState, drain * (guarded ? 0.5f : 1f));
        }
        if (effects.recoil() > 0f) {
            // Hit and run: spring back out of reach after it lands.
            Vec3 back = Vec3.directionFromRotation(0, attacker.getYHeadRot()).scale(-effects.recoil());
            attacker.setDeltaMovement(back.x, Math.max(attacker.getDeltaMovement().y, 0.12), back.z);
            attacker.hurtMarked = true;
        }
        target.hurtMarked = true;
        if (firstPalm) {
            StyleLearning.onStyleHit(attacker, target);
            TrainingSystem.onHitLanded(attacker, target, hit.isHeavy(), guarded);
        }
        if (gentleFist) {
            Byakugan.gentleFist(attacker, target, attackerState.moveId, hit.isHeavy(), damage); // internal damage, closed points
        }
        int hitstop = Math.min(MAX_HITSTOP, guarded ? hit.hitstop() / 2 : splatted ? hit.hitstop() + WALL_SPLAT_HITSTOP : hit.hitstop());
        MoveFlow.Weight heft = guarded || attackerState.palmBeat > 0 ? null
                : FlowSystem.weight(attacker, attackerState, attackerState.moveId, move);
        if (heft != null) {
            hitstop = Math.max(hitstop, FightCore.hitstop(heft)); // K14: a jab ticks, a break bites, a finisher holds
        }
        if (great && attackerState.palmBeat <= 0) {
            hitstop += com.noirm.weapon.WeaponFeel.GREAT_HITSTOP;
        }
        if (!guarded) {
            // Hits that land (wave 2): the heavier the blow against their health, the longer the world holds.
            hitstop += com.noirm.impact.Impact.hitstopBonus(target);
        }
        if (heft != null) {
            hitstop = Math.min(FightCore.MAX_HITSTOP, hitstop);
        }
        attackerState.hitstop = Math.max(attackerState.hitstop, hitstop);
        targetState.hitstop = Math.max(targetState.hitstop, hitstop);
        CombatEffects.hitstop(attacker, target, hitstop);
        CombatEffects.hitLanded(attacker, target, move, guarded, targetState, attackerState.palmBeat);
        if (ender != CombatMove.Hit.Ender.NONE || splatted) {
            CombatEffects.ender(attacker, target, splatted ? CombatMove.Hit.Ender.SPLAT : ender, hit);
        }
        if (!guarded && (splatted || ender == CombatMove.Hit.Ender.LAUNCH || ender == CombatMove.Hit.Ender.SPLAT
                || lift >= FightCore.LAUNCH_LIFT || knockback >= WALL_SPLAT_KNOCKBACK)) {
            FightCore.launched(attacker, target); // the chase is on
        }
        // last of all, after the engine's own knockback and juggle: a flow style's word on where they end up
        FlowSystem.afterHit(attacker, attackerState, target, targetState, attackerState.moveId, guarded, damage);
        attackerState.struckThisMove.add(target.getId());
    }

    /**
     * Holds both fighters still for {@code ticks} (at least what they already have): a blow that must land with
     * weight, like the Rock Smashing Fist's last palm.
     */
    static void holdHitstop(LivingEntity attacker, CombatState attackerState, LivingEntity target, CombatState targetState, int ticks) {
        attackerState.hitstop = Math.max(attackerState.hitstop, ticks);
        targetState.hitstop = Math.max(targetState.hitstop, ticks);
        CombatEffects.hitstop(attacker, target, ticks);
    }

    /** The attacker's side of a blow's numbers: what it would do before guard, counter, armour and juggling. */
    record Strike(float damage, float posture) {}

    /**
     * A blow's damage and posture from the attacker's side: the move, Perception, the weapon, chakra reinforcement, a
     * dash, a backstab, the air, momentum and the flow styles (mastery, the circle, Garou's modes, both sides). Shared
     * by a normal hit and Eat It, so an eaten blow is the same blow, only halved.
     */
    private static Strike strike(LivingEntity attacker, CombatState attackerState, LivingEntity target, CombatState targetState,
                                 CombatMove move, boolean gentleFist) {
        CombatMove.Hit hit = move.hit();
        float posture = hit.posture() * (gentleFist ? Byakugan.GENTLE_FIST_POSTURE : 1f);
        // a weapon's bonus is for the whole blow: a many-palm move shares it out over its palms
        MoveFlow played = FlowSystem.flowFor(attacker, attackerState, attackerState.moveId, move);
        int palms = played == null ? 1 : Math.max(1, played.palms());
        float damage = hit.damage() * Perception.damageMultiplier(attacker) + weaponDamage(attacker, target, hit.damage()) / palms;
        // Chakra reinforcement: Reserves and CTL harden the fist (or the blade's edge); costs a little chakra.
        damage = Math.max(damage, com.noirm.weapon.WeaponFeel.edge(attacker, target, hit.damage()) / palms); // steel goes through skin
        damage *= StyleSkill.damage(attacker); // how well they know the style
        posture *= StyleSkill.posture(attacker);
        damage *= com.noirm.workout.Body.arms(attacker); // trained arms, sore or strained ones
        damage *= ChakraReinforcement.strike(attacker, target, target.position().add(0, target.getBbHeight() * 0.6, 0));
        if (attackerState.dashStrike) {
            damage *= DASH_STRIKE_DAMAGE;
            posture *= DASH_STRIKE_POSTURE;
        }
        // The attacker's style and the move's own hooks: backstab, aerial, momentum.
        StyleIdentity style = StyleSystem.identityOf(attacker);
        CombatMove.Effects effects = move.effects();
        float backstab = style.strike().backstab() * effects.backstab();
        if (backstab > 1f && isBehind(attacker, target)) {
            damage *= backstab;
            CombatEffects.backstab(attacker, target);
        }
        float aerial = style.strike().aerial() * effects.aerial();
        if (aerial != 1f && !attacker.onGround() && !attacker.isInWater()) {
            damage *= aerial;
            posture *= aerial;
        }
        if (style.strike().momentum() > 0f && attackerState.comboDepth > 0) {
            damage *= 1f + Math.min(style.strike().momentumMax(), style.strike().momentum() * attackerState.comboDepth);
        }
        // The redesign: move mastery, the style circle, Garou's exchanges and Monster Mode (both sides).
        damage *= FlowSystem.damageMultiplier(attacker, attackerState, attackerState.moveId, move, target) * FlowSystem.damageTaken(target, targetState);
        posture *= FlowSystem.postureMultiplier(attacker, attackerState, attackerState.moveId, move, target);
        if (com.noirm.dojutsu.EyeFight.takeOpening(attacker, target)) { // the eyes found where the guard fails
            damage *= com.noirm.dojutsu.TomoeTree.OPENING_DAMAGE;
            posture *= com.noirm.dojutsu.TomoeTree.OPENING_POSTURE;
        }
        return new Strike(damage * FightCore.damage(attackerState), posture * FightCore.posture(attackerState));
    }

    /**
     * Garou's Eat It: guard + sneak as a guarded hit lands. He takes it at half damage on purpose (a quarter of that comes
     * back as health, Hunger rises, his balance takes more than a guard would) and throws the very same move straight
     * back (GarouMimic).
     */
    private static void eatIt(LivingEntity attacker, CombatState attackerState, LivingEntity target, CombatState targetState, CombatMove move) {
        long now = attacker.level().getGameTime();
        Strike strike = strike(attacker, attackerState, target, targetState, move, GentleFistStyle.strikes(attacker));
        float damage = strike.damage() * FlowSystem.eatItShare(target);
        targetState.lastHitTaken = now;
        // eating it is still taking it: the blow rocks him like a guarded one (and can break him)
        // (harder than a guard: eating a blow costs balance, so it is a gamble, not a better block)
        addPosture(target, targetState, strike.posture() * StyleSystem.identityOf(target).guard().posture() * FlowSystem.eatItPosture(target));
        boolean broke = targetState.phase == CombatPhase.STAGGER; // the gamble lost: no Hunger, no heal, no answer
        boolean hurt;
        applyingHit = true;
        try {
            target.invulnerableTime = 0;
            hurt = ChakraReinforcement.hurt(target, damageSource(attacker), damage, ChakraReinforcement.Kind.MELEE);
        } finally {
            applyingHit = false;
        }
        attackerState.lastHitDealt = now;
        FlowSystem.ateIt(target, targetState, hurt ? damage : 0f, broke);
        FlowSystem.onHitLanded(attacker, attackerState, target, targetState, attackerState.moveId, move, true);
        attackerState.struckThisMove.add(target.getId()); // an eaten palm is the flood's first contact too
        attackerState.hitstop = Math.max(attackerState.hitstop, 3);
        targetState.hitstop = Math.max(targetState.hitstop, 3);
        CombatEffects.hitstop(attacker, target, 3);
        ResourceLocation copy = attackerState.moveId;
        CombatMove copied = copy == null ? null : CombatData.move(copy);
        stopGuard(target, targetState); // the guard comes back up after (the button is still held)
        if (broke || targetState.phase == CombatPhase.STAGGER) {
            return; // the blow broke his posture: eating it was a gamble, and he lost it (no answer)
        }
        targetState.riposte = true;
        // he copies a fist, not a sword: an armed blow gets his own counter back instead
        targetState.riposteMove = copied != null && copied.hit().clinch() == CombatMove.Hit.Clinch.NONE
                && FlowSystem.bareHanded(attacker) && FlowSystem.copyable(attacker, copy) ? copy : null;
        if (!startAttack(target, targetState, AttackInput.LIGHT)) {
            targetState.riposte = false;
            targetState.riposteMove = null;
        } else {
            targetState.counterArmed = false; // a fast answer, not a counter: it can be guarded
        }
    }

    /**
     * Do two strong attacks meet here (the evasion wave's struggles)? {@code target} is swinging back at {@code attacker}
     * in the same moment (its active frames, or the last tick of its wind-up), facing them and within its own reach, and
     * both blows are heavy (or both are armed and one is heavy: a blade lock). If so, a {@link Struggle} starts.
     */
    static boolean strongMeet(LivingEntity attacker, CombatState attackerState, LivingEntity target, CombatState targetState) {
        CombatMove mine = attackerState.move, theirs = targetState.move;
        if (mine == null || theirs == null || attackerState.hasCounter() || targetState.hasCounter()
                || mine.hit().clinch() != CombatMove.Hit.Clinch.NONE || theirs.hit().clinch() != CombatMove.Hit.Clinch.NONE) {
            return false;
        }
        boolean swinging = targetState.phase == CombatPhase.ACTIVE
                || targetState.phase == CombatPhase.WINDUP && targetState.phaseLength - targetState.phaseTime <= STRUGGLE_LATE_WINDUP;
        if (!swinging || !isFacing(target, attacker) || target.distanceTo(attacker) > theirs.hit().range() + 0.75f) {
            return false;
        }
        boolean heavyA = mine.hit().isHeavy(), heavyB = theirs.hit().isHeavy();
        boolean armed = !attacker.getMainHandItem().isEmpty() && com.noirm.weapon.WeaponMoves.styleFor(attacker.getMainHandItem()) != null
                && !target.getMainHandItem().isEmpty() && com.noirm.weapon.WeaponMoves.styleFor(target.getMainHandItem()) != null;
        Struggle.Kind kind;
        if (heavyA && heavyB) {
            kind = armed ? Struggle.Kind.WEAPON : Struggle.Kind.STRIKE;
        } else if (armed && (heavyA || heavyB)) {
            kind = Struggle.Kind.WEAPON;
        } else {
            return false;
        }
        return Struggle.start(attacker, target, kind, 1f, 1f, outcome -> {
            if (outcome != Struggle.Outcome.TIE) {
                FightCore.struggleWon(outcome == Struggle.Outcome.A_WINS ? attacker : target);
            }
        }) != null;
    }

    /**
     * The Substitution takes the hit (a log in your place, you behind them). Made as an evasion, it then opens the
     * evasion's counter window like a perfect dodge.
     */
    private static boolean substituted(LivingEntity target, Entity attacker) {
        if (!Substitution.trySubstitute(target, attacker)) {
            return false;
        }
        CombatState state = CombatStates.getIfPresent(target);
        if (state != null && state.evasion != null && state.evasion.action() == Evasion.Action.SUBSTITUTION
                && attacker instanceof LivingEntity enemy) {
            int window = state.evasion.followUp(Evasion.FollowUp.Kind.COUNTER).map(Evasion.FollowUp::window).orElse(0);
            if (window > 0) {
                state.dodgeCounterTicks = window;
                state.dodgeCounterFrom = enemy;
                state.dodgeStrafe = 0f; // from behind
            }
            CombatEffects.perfectDodge(target);
            focus(target);
        }
        return true;
    }

    private static void onDodged(LivingEntity target, CombatState state, Entity attacker) {
        if (state.phase == CombatPhase.DODGE && !state.perfectDodgeUsed && state.phaseTime < state.dodgePerfect) {
            state.perfectDodgeUsed = true;
            int window = state.evasion == null ? DODGE_COUNTER_WINDOW
                    : state.evasion.followUp(Evasion.FollowUp.Kind.COUNTER).map(Evasion.FollowUp::window).orElse(0);
            if (attacker instanceof LivingEntity enemy && window > 0) {
                state.dodgeCounterTicks = window; // your next attack: a counter from behind or beside
                state.dodgeCounterFrom = enemy;
            }
            CombatEffects.perfectDodge(target);
            com.noirm.dojutsu.EyeFight.perfect(target, attacker, true);
            if (attacker instanceof LivingEntity enemy && FightCore.rank(target) >= 0) {
                FightCore.slipped(target, state, enemy);
            }
            TrainingSystem.onAttackDodged(target, attacker, true);
            AwakeningSystem.onClutch(target);
            focus(target);
        } else {
            TrainingSystem.onAttackDodged(target, attacker, false); // APX 0.1: dodging real attacks trains speed
        }
    }

    /**
     * A projectile parried: a snowball, a fireball, a jutsu (one a style turns back itself, like an arrow at a Water
     * Stream guard, never gets here). The shot misses and the defender's style may take a little from it, but its
     * shooter is out of reach: no stagger, no posture, no Redirect, no riposte.
     */
    private static void onShotParried(LivingEntity defender, CombatState defenderState, Entity shooter) {
        defenderState.guardMet = true;
        CombatEffects.parry(defender);
        TrainingSystem.onParry(defender, shooter);
        FlowSystem.shotParried(defender, defenderState, shooter);
    }

    private static void onParried(LivingEntity defender, CombatState defenderState, Entity attacker) {
        defenderState.guardMet = true;
        if (attacker instanceof LivingEntity livingAttacker && isJustFrame(defender, CombatStates.get(livingAttacker))) {
            onJustFrameParry(defender, defenderState, livingAttacker, CombatStates.get(livingAttacker));
            return;
        }
        CombatEffects.parry(defender);
        TrainingSystem.onParry(defender, attacker);
        AwakeningSystem.onClutch(defender);
        if (attacker instanceof LivingEntity livingAttacker) {
            CombatState attackerState = CombatStates.get(livingAttacker);
            recordParriedBlow(livingAttacker, attackerState, defender);
            if (defender.level().getGameTime() - defenderState.guardStartTick <= PERFECT_PARRY) {
                MirrorStrike.read(defender, livingAttacker, attackerState);
                com.noirm.dojutsu.EyeFight.perfect(defender, livingAttacker, false);
            }
            attackerState.shakenBy = defender.getId();
            addPosture(livingAttacker, attackerState, PARRY_POSTURE_DAMAGE);
            if (attackerState.phase != CombatPhase.STAGGER) {
                stagger(livingAttacker, attackerState, PARRY_STUN);
            }
            FightCore.parried(defender, defenderState, livingAttacker, attackerState,
                    defender.level().getGameTime() - defenderState.guardStartTick <= PERFECT_PARRY);
            FlowSystem.parried(defender, defenderState, livingAttacker, attackerState, false); // Water Stream's Redirect
            checkBroken(livingAttacker, defender);
            com.noirm.weapon.Disarm.parried(defender, livingAttacker);
            FlowSystem.blowParried(livingAttacker, attackerState, defender);
            attackerState.parriedBlow = -1f;
            riposteIfCounterStance(defender, defenderState);
        }
        focus(defender);
    }

    /** Keeps the parried blow's force before the parry staggers its thrower (see {@link CombatState#parriedBlow}). */
    static void recordParriedBlow(LivingEntity attacker, CombatState attackerState, LivingEntity defender) {
        attackerState.parriedBlow = blowForce(attacker, attackerState, defender);
        attackerState.parriedEdge = weaponForce(attacker, attackerState, defender);
        attackerState.parriedLight = FlowSystem.hooks(defender).turnsLight(attacker, attackerState);
    }

    /** A counter stance ({@code identity.guard.type: counter}) answers a parry at once with the style's counter move. */
    private static void riposteIfCounterStance(LivingEntity defender, CombatState state) {
        if (!StyleSystem.identityOf(defender).guard().counter() || !state.guarding) {
            return;
        }
        stopGuard(defender, state); // the guard comes back up after the counter (the button is still held)
        state.riposte = true;
        if (!startAttack(defender, state, AttackInput.LIGHT)) {
            state.riposte = false;
        }
    }

    /** The attack being parried is one {@code defender}'s perception is slowing (perception focus). */
    static boolean isJustFrame(LivingEntity defender, CombatState attackerState) {
        return attackerState.perceivedBy == defender.getId()
                && (attackerState.phase == CombatPhase.WINDUP || attackerState.phase == CombatPhase.ACTIVE);
    }

    /**
     * Just-frame parry (blueprint §3): no damage, the attacker's posture breaks (a full stun), and
     * the defender gets {@link #COUNTER_TICKS} to start a counter.
     */
    private static void onJustFrameParry(LivingEntity defender, CombatState defenderState, LivingEntity attacker, CombatState attackerState) {
        CombatEffects.parry(defender);
        CombatEffects.justFrame(defender, attacker);
        TrainingSystem.onParry(defender, attacker);
        AwakeningSystem.onClutch(defender);
        if (defender instanceof net.minecraft.world.entity.player.Player player) {
            com.noirm.progress.CombatFeatTrigger.justFrameParry(player); // "Path of the Shinobi"
        }
        recordParriedBlow(attacker, attackerState, defender);
        MirrorStrike.read(defender, attacker, attackerState);
        com.noirm.dojutsu.EyeFight.perfect(defender, attacker, false);
        attackerState.perceivedBy = -1;
        attackerState.counterArmed = false;
        attackerState.counterTicks = 0;
        postureBreak(attacker, attackerState);
        defenderState.counterTicks = COUNTER_TICKS;
        defenderState.counterArmed = false;
        FightCore.parried(defender, defenderState, attacker, attackerState, true);
        FlowSystem.parried(defender, defenderState, attacker, attackerState, true);
        checkBroken(attacker, defender);
        FlowSystem.blowParried(attacker, attackerState, defender);
        attackerState.parriedBlow = -1f;
        riposteIfCounterStance(defender, defenderState);
        focus(defender);
    }

    /** Opens a dodge-counter window as if {@code entity} had just perfectly dodged {@code enemy} (tests, debugging). */
    public static void openDodgeCounter(LivingEntity entity, LivingEntity enemy, float strafe) {
        CombatState state = CombatStates.get(entity);
        state.dodgeCounterTicks = DODGE_COUNTER_WINDOW;
        state.dodgeCounterFrom = enemy;
        state.dodgeStrafe = strafe;
    }

    /** Opens a counter window as if {@code entity} had just made a just-frame parry (tests, debugging). */
    public static void openCounterWindow(LivingEntity entity) {
        CombatState state = CombatStates.get(entity);
        state.counterTicks = COUNTER_TICKS;
    }

    /** Applies posture (and stamina, for players) from a blocked hit. May break the guard. */
    private static void absorbGuardedHit(LivingEntity target, CombatState state, float posture, float damage) {
        state.guardMet = true;
        CombatEffects.guarded(target);
        TrainingSystem.onGuarded(target); // counts toward kill XP
        if (target instanceof Player player && !player.getAbilities().instabuild) {
            boolean paid = ShinobiCapability.get(player)
                    .map(d -> d.tryConsumeStamina(GUARD_STAMINA_COST + damage * 0.5f)).orElse(true);
            if (!paid) {
                postureBreak(target, state);
                return;
            }
        }
        addPosture(target, state, posture);
    }

    private static void addPosture(LivingEntity entity, CombatState state, float amount) {
        amount *= 1f - StyleSystem.identityOf(entity).guard().armour(); // posture armour (Iron Body, sumo)
        if (amount <= 0) {
            return;
        }
        state.posture = Math.min(state.maxPosture, state.posture + amount);
        state.postureRegenDelay = POSTURE_REGEN_DELAY;
        if (state.posture >= state.maxPosture) {
            postureBreak(entity, state);
        }
    }

    /** Posture full (or out of stamina while blocking): guard drops and the fighter is stunned. */
    private static void postureBreak(LivingEntity entity, CombatState state) {
        state.wantsGuard = false;
        stopGuard(entity, state);
        state.posture = 0;
        state.lastPostureBreak = entity.level().getGameTime();
        clearBuffer(state);
        enterPhase(entity, state, CombatPhase.STAGGER, POSTURE_BREAK_STUN);
        state.markDirty();
        CombatEffects.postureBreak(entity);
        com.noirm.talk.FightEye.broken(entity);
    }

    /** Breaks {@code target}'s posture outright, as {@code attacker}'s doing: the finisher's window opens (commands, tests). */
    public static void breakPosture(LivingEntity target, LivingEntity attacker) {
        CombatStates.get(target).shakenBy = attacker == null ? -1 : attacker.getId();
        postureBreak(target, CombatStates.get(target));
        checkBroken(target, attacker);
    }

    /** Did {@code target}'s posture break this very tick, by {@code attacker}'s doing? Then the finisher is on. */
    static void checkBroken(LivingEntity target, LivingEntity attacker) {
        CombatState state = CombatStates.getIfPresent(target);
        if (state != null && target.isAlive() && state.phase == CombatPhase.STAGGER && state.duel.finisherFor != state.lastPostureBreak
                && state.lastPostureBreak == target.level().getGameTime()) {
            state.duel.finisherFor = state.lastPostureBreak;
            Scenes.broken(attacker, target);
            com.noirm.weapon.Disarm.broken(target, attacker);
        }
    }

    /** Lets go of whatever {@code entity} was doing (a string, a stagger, a guard): free to act this tick. */
    static void breakFree(LivingEntity entity, CombatState state) {
        stopGuard(entity, state);
        clearBuffer(state);
        if (state.clinchTarget != null) {
            releaseClinch(entity, state);
        }
        state.hitstop = 0;
        state.comboFrom = null;
        enterPhase(entity, state, CombatPhase.IDLE, 0);
    }

    private static void stagger(LivingEntity entity, CombatState state, int ticks) {
        if (ticks <= 0 || com.noirm.rinnegan.RinneArts.firm(entity)) {
            return;
        }
        if (state.phase == CombatPhase.STAGGER && state.phaseLength - state.phaseTime >= ticks) {
            return;
        }
        clearBuffer(state);
        state.comboFrom = null;
        FlowSystem.resetAfterHit(entity, state); // hit: back to the first position (or where the style keeps you)
        if (state.clinchTarget != null) {
            releaseClinch(entity, state); // hit while grappling: you let go
        }
        enterPhase(entity, state, CombatPhase.STAGGER, ticks);
    }

    // ---------------------------------------------------------------- clinch

    /**
     * A grab connected. Grabs beat guard; strikes beat grabs (grab someone mid-swing and you eat
     * it); too-big targets can't be held.
     */
    private static void grab(LivingEntity attacker, CombatState attackerState, LivingEntity target, CombatState targetState) {
        if (targetState.phase == CombatPhase.ACTIVE || target.getBbWidth() > MAX_GRAB_WIDTH || targetState.clinchTarget != null) {
            stagger(attacker, attackerState, GRAB_BROKEN_STUN);
            CombatEffects.grabBroken(attacker);
            return;
        }
        if (targetState.clinchedBy != null && targetState.clinchedBy != attacker) {
            return;
        }
        targetState.wantsGuard = false;
        stopGuard(target, targetState);
        attackerState.clinchTarget = target;
        attackerState.clinchMove = attackerState.moveId;
        attackerState.clinchTicks = CLINCH_TICKS;
        targetState.clinchedBy = attacker;
        stagger(target, targetState, CLINCH_TICKS);
        attackerState.markDirty();
        CombatEffects.grabbed(attacker, target);
    }

    private static void tickClinch(LivingEntity holder, CombatState state) {
        LivingEntity target = state.clinchTarget;
        if (--state.clinchTicks <= 0 || !target.isAlive() || !holder.isAlive() || target.level() != holder.level()
                || holder.distanceTo(target) > 4 || state.phase == CombatPhase.STAGGER || state.phase == CombatPhase.DODGE) {
            releaseClinch(holder, state);
            return;
        }
        // Keep them pulled in close, in front, and unable to act.
        Vec3 front = holder.position().add(Vec3.directionFromRotation(0, holder.getYRot()).scale(0.9));
        Vec3 pull = front.subtract(target.position());
        target.setDeltaMovement(pull.x * 0.5, target.getDeltaMovement().y, pull.z * 0.5);
        target.hurtMarked = true;
        CombatState targetState = CombatStates.get(target);
        if (targetState.phase != CombatPhase.STAGGER || targetState.phaseLength - targetState.phaseTime < 3) {
            enterPhase(target, targetState, CombatPhase.STAGGER, 3);
        }
    }

    /** Lets go of whoever {@code holder} has in a clinch. */
    public static void releaseClinch(LivingEntity holder, CombatState state) {
        LivingEntity target = state.clinchTarget;
        state.clinchTarget = null;
        state.clinchMove = null;
        state.clinchTicks = 0;
        state.markDirty();
        if (target != null) {
            CombatState targetState = CombatStates.get(target);
            if (targetState.clinchedBy == holder) {
                targetState.clinchedBy = null;
                if (targetState.phase == CombatPhase.STAGGER && targetState.phaseLength - targetState.phaseTime > 6) {
                    targetState.phaseLength = targetState.phaseTime + 6; // a moment to recover, not the whole clinch
                }
            }
        }
    }

    /** The held fighter breaks free with a dodge: costly, but it shoves both apart. */
    private static boolean escapeClinch(LivingEntity entity, CombatState state) {
        LivingEntity holder = state.clinchedBy;
        if (entity instanceof Player player && !player.getAbilities().instabuild) {
            boolean paid = ShinobiCapability.get(player)
                    .map(d -> d.tryConsumeStamina(DODGE_STAMINA_COST * CLINCH_ESCAPE_COST)).orElse(true);
            if (!paid) {
                CombatEffects.outOfStamina(entity);
                return false;
            }
        }
        CombatState holderState = CombatStates.get(holder);
        releaseClinch(holder, holderState);
        state.clinchedBy = null;
        enterPhase(entity, state, CombatPhase.IDLE, 0);
        Vec3 away = entity.position().subtract(holder.position());
        Vec3 flat = new Vec3(away.x, 0, away.z).lengthSqr() < 1e-4 ? new Vec3(1, 0, 0) : new Vec3(away.x, 0, away.z).normalize();
        entity.setDeltaMovement(flat.x * 0.7, 0.15, flat.z * 0.7);
        entity.hurtMarked = true;
        holder.setDeltaMovement(-flat.x * 0.4, 0.05, -flat.z * 0.4);
        holder.hurtMarked = true;
        stagger(holder, holderState, 8);
        CombatEffects.clinchEscape(entity);
        return true;
    }

    // ---------------------------------------------------------------- impacts

    /**
     * A strong hit with a wall right behind the target: they slam into it instead of flying. More
     * damage, a long stun, and the wall cracks (or breaks, for strong enough fighters).
     */
    static boolean wallSplat(LivingEntity attacker, LivingEntity target, CombatState targetState, float damage, float knockback) {
        return wallSplat(attacker, target, targetState, damage, Vec3.directionFromRotation(0, attacker.getYHeadRot()),
                0.6 + knockback * 1.6);
    }

    /** The same, looking for the wall along {@code dir} (horizontal) up to {@code reach} blocks behind the target. */
    static boolean wallSplat(LivingEntity attacker, LivingEntity target, CombatState targetState, float damage, Vec3 dir, double reach) {
        BlockPos wall = wallBehind(target, dir, reach);
        if (wall == null) {
            return false;
        }
        splatInto(attacker, target, targetState, damage, wall);
        return true;
    }

    /** The first solid block within {@code reach} of {@code target} along {@code dir}, at chest height (null: none). */
    static BlockPos wallBehind(LivingEntity target, Vec3 dir, double reach) {
        for (double d = 0.4; d <= reach; d += 0.3) {
            Vec3 at = target.position().add(dir.x * (d + target.getBbWidth() / 2), 0.9, dir.z * (d + target.getBbWidth() / 2));
            BlockPos pos = BlockPos.containing(at);
            if (target.level().getBlockState(pos).blocksMotion()) {
                return pos;
            }
        }
        return null;
    }

    /** Slams {@code target} into {@code wall}: more damage, a long stun, and the wall cracks (or breaks). */
    static void splatInto(LivingEntity attacker, LivingEntity target, CombatState targetState, float damage,
                          BlockPos wall) {
        target.setDeltaMovement(Vec3.ZERO);
        applyingHit = true;
        try {
            target.invulnerableTime = 0;
            ChakraReinforcement.hurt(target, damageSource(attacker), damage * WALL_SPLAT_DAMAGE, ChakraReinforcement.Kind.MELEE);
        } finally {
            applyingHit = false;
        }
        stagger(target, targetState, WALL_SPLAT_STUN);
        if (target.isAlive() && target.level() instanceof net.minecraft.server.level.ServerLevel level) { // the last blow leaves the house standing
            float taijutsu = attacker instanceof Player player
                    ? ShinobiCapability.get(player).map(d -> d.getTaijutsu()).orElse(10f)
                    : attacker instanceof CombatStats stats ? stats.combatTaijutsu() : 10f;
            com.noirm.world.Destruction.smashWall(level, wall, damage / 6f * (taijutsu / 10f));
        }
        CombatEffects.wallSplat(target, Vec3.atCenterOf(wall));
    }

    /** Gentle Fist: chakra knocked out of the target's network. NPCs lose posture instead. */
    private static void drainChakra(LivingEntity target, CombatState state, float amount) {
        if (target instanceof Player player) {
            ShinobiCapability.get(player).ifPresent(d -> d.setChakra(Math.max(0f, d.getChakra() - amount)));
        } else {
            addPosture(target, state, amount * 0.5f);
        }
        CombatEffects.chakraStruck(target);
    }

    /** Pressure points (Viper): stamina knocked out of a player; an NPC, who has none, loses posture instead. */
    public static void drainStamina(LivingEntity target, CombatState state, float amount) {
        if (target instanceof Player player) {
            if (!player.getAbilities().instabuild) {
                ShinobiCapability.get(player).ifPresent(d -> {
                    d.setStamina(Math.max(0f, d.getStamina() - amount));
                    d.markDirty();
                });
            }
        } else {
            addPosture(target, state, amount * DRAIN_POSTURE_PER_STAMINA);
        }
        CombatEffects.staminaStruck(target);
    }

    /** Is {@code attacker} behind {@code target} (outside the arc it faces)? */
    public static boolean isBehind(LivingEntity attacker, LivingEntity target) {
        Vec3 facing = Vec3.directionFromRotation(0, target.getYHeadRot());
        Vec3 offset = attacker.position().subtract(target.position());
        double horizontal = Math.sqrt(offset.x * offset.x + offset.z * offset.z);
        return horizontal > 0.01 && (facing.x * offset.x + facing.z * offset.z) / horizontal < BACKSTAB_DOT;
    }

    /** The armour of the move {@code state}'s fighter is winding up or striking with (0 = none). */
    private static float armourOf(CombatState state) {
        return state.move != null && (state.phase == CombatPhase.WINDUP || state.phase == CombatPhase.ACTIVE)
                ? state.move.effects().armour() : 0f;
    }

    // ---------------------------------------------------------------- styles: feints, sways, speed

    /**
     * A feint: guard pressed during your own wind-up (a feinting style) cancels the attack at once, no
     * recovery. For a moment after, your next attack comes out fast and slips through a raised guard.
     */
    private static boolean feint(LivingEntity entity, CombatState state, StyleIdentity.Feint feint) {
        if (entity instanceof Player player && !player.getAbilities().instabuild) {
            boolean paid = ShinobiCapability.get(player).map(d -> d.tryConsumeStamina(feint.cost())).orElse(true);
            if (!paid) {
                CombatEffects.outOfStamina(entity);
                return false;
            }
        }
        state.wantsGuard = false; // the press was the feint, not a guard
        state.moveId = null;
        state.move = null;
        state.comboFrom = null;
        state.counterArmed = false;
        state.perceivedBy = -1;
        state.perceivedSlowdown = 0f;
        clearBuffer(state);
        state.feintTicks = feint.window();
        state.feints++;
        enterPhase(entity, state, CombatPhase.IDLE, 0);
        CombatEffects.feint(entity);
        return true;
    }

    /** Throws a feint now if {@code entity} is winding up in a feinting style (NPCs, tests). */
    public static boolean tryFeint(LivingEntity entity) {
        CombatState state = CombatStates.get(entity);
        StyleIdentity identity = StyleSystem.identityOf(entity);
        return state.phase == CombatPhase.WINDUP && identity.feint().isPresent() && feint(entity, state, identity.feint().get());
    }

    /** An evasive guard's sway: a short, cheap dodge to the side (alternating), instead of a block. */
    private static void sway(LivingEntity entity, CombatState state, StyleIdentity identity) {
        if (!canDodge(state)) {
            return;
        }
        float side = state.sways % 2 == 0 ? 1f : -1f;
        ResourceLocation animation = com.noirm.Noirm.id(side > 0 ? "dodge_sway_left" : "dodge_sway_right");
        if (doDodge(entity, state, -0.35f, side, SWAY_DISTANCE, SWAY_STAMINA, animation)) {
            state.sways++;
        }
    }

    /** The style's combat-mode speed ({@code identity.move_speed}), applied while in combat mode (always, for NPC fighters). */
    private static void updateStyleSpeed(LivingEntity entity, CombatState state) {
        float want = state.combatMode || !(entity instanceof Player) ? StyleSystem.identityOf(entity).moveSpeed() : 1f;
        if (Math.abs(want - state.styleSpeed) < 1.0e-3f) {
            return;
        }
        state.styleSpeed = want;
        AttributeInstance speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed == null) {
            return;
        }
        speed.removeModifier(STYLE_SPEED_ID);
        if (Math.abs(want - 1f) > 1.0e-3f) {
            speed.addTransientModifier(new AttributeModifier(STYLE_SPEED_ID, "noirm_style", want - 1f, AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
    }

    /**
     * The dodge's animation: the style's own for that direction ({@code identity.dodge.animations}),
     * else the kind's: {@code roll} keeps the rolls and side steps; the others play {@code dodge_<kind>_<direction>}.
     */
    static ResourceLocation dodgeAnimation(StyleIdentity.Dodge dodge, float forward, float strafe) {
        String direction = Math.abs(strafe) > Math.abs(forward) ? (strafe > 0 ? "left" : "right") : forward >= 0 ? "forward" : "back";
        ResourceLocation own = dodge.animations().get(direction);
        if (own != null) {
            return own;
        }
        if ("roll".equals(dodge.kind()) || !DODGE_KINDS.contains(dodge.kind())) {
            return com.noirm.Noirm.id(switch (direction) {
                case "left" -> "dodge_side_left";
                case "right" -> "dodge_side_right";
                case "forward" -> "forward_roll";
                default -> "backward_roll";
            });
        }
        return com.noirm.Noirm.id("dodge_" + dodge.kind() + "_" + direction);
    }

    /** Dodge kinds with their own animations ({@code dodge_<kind>_<forward|back|left|right>}). */
    public static final java.util.Set<String> DODGE_KINDS = java.util.Set.of("step", "hop", "slide", "flip", "sway");

    private static void notifyListener(LivingEntity entity, CombatState state) {
        if (entity instanceof CombatListener listener) {
            listener.onCombatStateChanged(state);
        }
    }

    /** Is {@code target} within {@code range} blocks and inside the attacker's swing arc? */
    static boolean inSwing(LivingEntity attacker, LivingEntity target, double range, float arcDegrees) {
        Vec3 offset = target.position().add(0, target.getBbHeight() / 2, 0)
                .subtract(attacker.position().add(0, attacker.getBbHeight() / 2, 0));
        double horizontal = Math.sqrt(offset.x * offset.x + offset.z * offset.z);
        if (horizontal - target.getBbWidth() / 2 > range || Math.abs(offset.y) > 2.5) {
            return false;
        }
        if (horizontal < 0.5) {
            return true;
        }
        Vec3 facing = Vec3.directionFromRotation(0, attacker.getYHeadRot());
        double cos = (facing.x * offset.x + facing.z * offset.z) / horizontal;
        return cos >= Math.cos(Math.toRadians(arcDegrees / 2));
    }

    /** Is {@code target} facing {@code source} closely enough to block it (within 75°)? */
    static boolean isFacing(LivingEntity target, Entity source) {
        Vec3 offset = source.position().subtract(target.position());
        double horizontal = Math.sqrt(offset.x * offset.x + offset.z * offset.z);
        if (horizontal < 0.01) {
            return true;
        }
        Vec3 facing = Vec3.directionFromRotation(0, target.getYHeadRot());
        return (facing.x * offset.x + facing.z * offset.z) / horizontal >= Math.cos(Math.toRadians(75));
    }

    /** Who an attack is aimed at, for perception: a mob's target, or whoever is in front. */
    static LivingEntity findTarget(LivingEntity attacker, double range) {
        if (attacker instanceof Mob mob && mob.getTarget() != null && mob.distanceTo(mob.getTarget()) <= range + 1) {
            return mob.getTarget();
        }
        AABB area = attacker.getBoundingBox().inflate(range);
        return attacker.level().getEntitiesOfClass(LivingEntity.class, area,
                        t -> t != attacker && t.isAlive() && inSwing(attacker, t, range, 120))
                .stream().min(Comparator.comparingDouble(attacker::distanceToSqr)).orElse(null);
    }

    static DamageSource damageSource(LivingEntity attacker) {
        return attacker instanceof Player player
                // blow: a NOIRM move landing (its parries are handled in applyHit, not by damage type)
                ? attacker.damageSources().playerAttack(player)
                : attacker.damageSources().mobAttack(attacker);
    }

    // ---------------------------------------------------------------- weapons

    /**
     * What the weapon in hand adds to a hit of {@code moveDamage}: a share of its attack damage
     * scaled by the move's weight, plus its enchantment bonus against this target, times the
     * fighter's state (locked in, cloak, mode). 0 with bare hands. See {@link #WEAPON_DAMAGE_SHARE}.
     */
    public static float weaponDamage(LivingEntity attacker, LivingEntity target, float moveDamage) {
        AttributeInstance attack = attacker.getAttribute(Attributes.ATTACK_DAMAGE);
        float bonus = attack == null ? 0f : Math.max(0f, (float) (attack.getValue() - attack.getBaseValue()));
        if (com.noirm.weapon.WeaponMoves.movesetOf(attacker) == com.noirm.weapon.Moveset.TWIN) {
            for (var modifier : attacker.getOffhandItem().getAttributeModifiers(net.minecraft.world.entity.EquipmentSlot.MAINHAND).get(Attributes.ATTACK_DAMAGE)) {
                bonus += (float) modifier.getAmount() * com.noirm.weapon.WeaponFeel.SECOND_BLADE; // the other blade
            }
        }
        float weight = Mth.clamp(moveDamage / WEAPON_REFERENCE_DAMAGE, WEAPON_WEIGHT_MIN, WEAPON_WEIGHT_MAX);
        float enchanted = target == null ? 0f : EnchantmentHelper.getDamageBonus(attacker.getMainHandItem(), target.getMobType());
        float extra = bonus * WEAPON_DAMAGE_SHARE * weight + enchanted;
        return extra <= 0 ? 0f : extra * Perception.stateMultiplier(attacker);
    }

    /**
     * After a landed hit the weapon in hand acts like it does in vanilla: Fire Aspect sets the
     * target alight (not through a guard), the enchantment hooks run (Bane of Arthropods' slowness,
     * Thorns on the target's armor…), and the weapon wears once per swing. A player's broken
     * weapon leaves their hand.
     */
    private static void applyWeaponEffects(LivingEntity attacker, LivingEntity target, boolean guarded, boolean firstOfSwing) {
        int fire = EnchantmentHelper.getFireAspect(attacker);
        if (fire > 0 && !guarded && target.isAlive()) {
            target.setSecondsOnFire(fire * FIRE_ASPECT_SECONDS);
        }
        EnchantmentHelper.doPostHurtEffects(target, attacker);
        EnchantmentHelper.doPostDamageEffects(attacker, target);
        ItemStack weapon = attacker.getMainHandItem();
        if (!firstOfSwing || weapon.isEmpty()) {
            return;
        }
        if (attacker instanceof Player player) {
            ItemStack before = weapon.copy();
            weapon.hurtEnemy(target, player);
            if (weapon.isEmpty()) {
                net.minecraftforge.event.ForgeEventFactory.onPlayerDestroyItem(player, before, net.minecraft.world.InteractionHand.MAIN_HAND);
                player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
            }
        } else {
            weapon.getItem().hurtEnemy(weapon, target, attacker);
        }
    }

    /** The Sweeping Edge level of the weapon in hand (only weapons that can sweep, like swords). */
    private static int sweepingLevel(LivingEntity attacker) {
        ItemStack weapon = attacker.getMainHandItem();
        return weapon.canPerformAction(net.minecraftforge.common.ToolActions.SWORD_SWEEP)
                ? EnchantmentHelper.getItemEnchantmentLevel(net.minecraft.world.item.enchantment.Enchantments.SWEEPING_EDGE, weapon) : 0;
    }

    /** The shield {@code entity} holds (off hand first), or an empty stack. */
    public static ItemStack heldShield(LivingEntity entity) {
        for (ItemStack stack : new ItemStack[] {entity.getOffhandItem(), entity.getMainHandItem()}) {
            if (stack.canPerformAction(net.minecraftforge.common.ToolActions.SHIELD_BLOCK)) {
                return stack;
            }
        }
        return ItemStack.EMPTY;
    }

    /**
     * A guarded hit on a fighter holding a shield: the shield takes it, with its block sound, and
     * wears like vanilla (1 + the damage, for hits of 3 or more). False without a shield.
     */
    private static boolean blocksWithShield(LivingEntity target, float damage) {
        ItemStack shield = heldShield(target);
        if (shield.isEmpty()) {
            return false;
        }
        if (damage >= 3f) {
            net.minecraft.world.entity.EquipmentSlot slot = target.getOffhandItem() == shield
                    ? net.minecraft.world.entity.EquipmentSlot.OFFHAND : net.minecraft.world.entity.EquipmentSlot.MAINHAND;
            shield.hurtAndBreak(1 + Mth.floor(damage), target, e -> e.broadcastBreakEvent(slot));
        }
        target.level().playSound(null, target.getX(), target.getY(), target.getZ(), com.noirm.sound.NoirmSounds.GUARD.get(),
                target.getSoundSource(), 0.9f, 0.9f + target.getRandom().nextFloat() * 0.2f);
        return true;
    }
}
