package com.noirm.dojutsu;

import com.noirm.Noirm;
import com.noirm.combat.AttackInput;
import com.noirm.combat.CombatStates;
import com.noirm.combat.CombatSystem;
import com.noirm.config.NoirmConfig;
import com.noirm.data.BodyMaps;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.JutsuContext;
import com.noirm.jutsu.JutsuEffects;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import com.noirm.world.Destruction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Susanoo: a giant of chakra built around the user, in their own colour (docs/WAVE_MANGEKYO.md). Raised with the
 * {@code mangekyo/susanoo} jutsu, it grows a stage every {@link #GROW_TICKS} up to what the user has {@link #earned}:
 * <ol>
 *   <li><b>ribs</b>: a shield; the user still fights with their own hands</li>
 *   <li><b>skeleton</b>: skull and arms; the user's blows are its fists, their grab its hand</li>
 *   <li><b>warrior</b>: armour and the pattern's weapon ({@link SusanooArms}); the jutsu key is the weapon's art</li>
 * </ol>
 * It stops most of every blow and has a strength of its own that those blows wear down: broken, it falls a stage.
 * Crew mates standing in it are covered too. What reaches the mind or the ears isn't stopped ({@link #through}).
 * Crouching, the key wears it close as armour (stage 3) or lets it go. It drains chakra and strains the eyes.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Susanoo {
    public static final int MAX_STAGE = 3;
    /** Ticks per stage of growth (Eternal: half). */
    public static final int GROW_TICKS = 30;
    /** Damage taken multiplier by stage (index 0 = none). */
    public static final float[] DEFENSE = {1f, 0.45f, 0.3f, 0.15f};
    /** How much stopped damage each stage can take before it breaks. */
    public static final float[] STRENGTH = {0f, 60f, 140f, 260f};
    /** Guarding with it: the damage that gets through is multiplied by this; the Yata Mirror lets none through. */
    public static final float GUARD = 0.5f;
    /** Chakra per second by stage. */
    public static final float[] DRAIN_PER_SECOND = {0f, 3f, 5f, 7f};
    public static final float ETERNAL_DRAIN = 0.6f;
    /** Worn close: half the drain, the second stage's defence. */
    public static final float WORN_DRAIN = 0.5f;
    /** Chakra to raise it, for a blow, and for the weapon's art (players). */
    public static final float SUMMON_COST = 25f;
    public static final float BLOW_COST = 3f;
    public static final float ART_COST = 18f;
    public static final int ART_COOLDOWN = 70;
    /** Eye strain: raising it, and per second while it stands (× stage). */
    public static final float SUMMON_STRAIN = 4f;
    public static final float STRAIN_PER_SECOND_PER_STAGE = 0.1f;
    /** Susanoo XP for the skeleton and the warrior; a foe beaten with it, and a second of fighting in it. */
    public static final int[] STAGE_XP = {0, 0, 150, 600};
    public static final int XP_KILL = 10;
    public static final int XP_SECOND = 1;
    /** Crew mates this close to the user stand inside it (stage 2 and up). */
    public static final double INSIDE = 2.5;
    /** The hand holds someone this long at most, and squeezes this hard every half second. */
    public static final int HOLD_TICKS = 60;
    public static final float SQUEEZE = 3f;
    /** The Totsuka Sword seals whoever is left under this share of their health (not the very great: over this much health). */
    public static final float SEAL_SHARE = 0.4f;
    public static final float SEAL_MAX_HEALTH = 400f;
    /** Weapons locked with another's ({@link SusanooClash}): what giving way costs the loser's giant, and being thrown apart costs both. */
    public static final float CLASH_LOSS = 95f, CLASH_TIE = 30f;
    public static final int CLASH_XP = 20;
    /** A ninja with nobody left to fight keeps it up this long. */
    public static final int NPC_IDLE_TICKS = 100;
    /** NPC Susanoo colour. */
    public static final int NPC_COLOR = 0x8A3CFF;

    /** What flies from it; the client draws each ({@code client/eyes/SusanooRenderer}). */
    public enum ShotKind { ARROW, SHURIKEN, BEADS, WAVE, BLADE }

    private static final class State {
        final int color;
        final SusanooArms arms;
        int ticks;
        int stage = 1;
        int limit;
        float strength = STRENGTH[1];
        boolean worn;
        boolean guard;
        boolean left;
        SusanooMove move = SusanooMove.NONE;
        int moveTick;
        int artCooldown;
        LivingEntity held;
        int heldTicks;
        float power = 1f;
        /** Ticks it has had no room to stand in, and whether its user was told it can't grow here. */
        int cramped;
        int idle;
        boolean told;

        State(int color, SusanooArms arms, int limit) {
            this.color = color;
            this.arms = arms;
            this.limit = limit;
        }
    }

    private static final class Shot {
        final LivingEntity owner;
        final ServerLevel level;
        final ShotKind kind;
        final Vec3 step;
        final float damage, radius;
        final SusanooMove move;
        final int color;
        final Set<Integer> struck = new HashSet<>();
        Vec3 at;
        int life;

        Shot(LivingEntity owner, ServerLevel level, ShotKind kind, SusanooMove move, Vec3 at, Vec3 step, int life, float damage, float radius, int color) {
            this.owner = owner;
            this.level = level;
            this.kind = kind;
            this.move = move;
            this.at = at;
            this.step = step;
            this.life = life;
            this.damage = damage;
            this.radius = radius;
            this.color = color;
        }
    }

    private static final Map<LivingEntity, State> ACTIVE = BodyMaps.weak();
    private static final List<Shot> SHOTS = new ArrayList<>();
    /** Set while something reaches past the giant (a genjutsu's wound, a sound). */
    private static boolean through;

    private Susanoo() {}

    // ---------------------------------------------------------------- asking about it

    public static int stage(LivingEntity entity) {
        State state = ACTIVE.get(entity);
        return state == null ? 0 : state.stage;
    }

    public static boolean isActive(LivingEntity entity) {
        return ACTIVE.containsKey(entity);
    }

    public static boolean isWorn(LivingEntity entity) {
        State state = ACTIVE.get(entity);
        return state != null && state.worn;
    }

    /** Its own strength left (0 without one). */
    public static float strength(LivingEntity entity) {
        State state = ACTIVE.get(entity);
        return state == null ? 0f : state.strength;
    }

    /** Ticks until its blow lands (-1: none on its way), and whether it is still drawing back from one. */
    public static int landsIn(LivingEntity entity) {
        State state = ACTIVE.get(entity);
        return state == null || state.move == SusanooMove.NONE || state.moveTick >= state.move.hit ? -1 : state.move.hit - state.moveTick;
    }

    public static boolean isSpent(LivingEntity entity) {
        State state = ACTIVE.get(entity);
        return state != null && state.move != SusanooMove.NONE && state.moveTick > state.move.hit;
    }

    /** Is {@code target} where the blow on its way will land? */
    public static boolean threatens(LivingEntity entity, LivingEntity target) {
        State state = ACTIVE.get(entity);
        return state != null && landsIn(entity) >= 0 && state.move.arc > 0
                && target.distanceTo(entity) <= state.move.reach + 1.5 && flat(entity).dot(target.position().subtract(entity.position()).multiply(1, 0, 1).normalize())
                >= Math.cos(Math.toRadians(state.move.arc + 12));
    }

    /** Who its hand holds, or null. */
    public static LivingEntity held(LivingEntity entity) {
        State state = ACTIVE.get(entity);
        return state == null ? null : state.held;
    }

    /** The highest stage {@code entity} can raise: training and eyes (an NPC's Mangekyō has had both). */
    public static int earned(LivingEntity entity) {
        if (!(entity instanceof Player player)) {
            return MAX_STAGE;
        }
        return ShinobiCapability.get(player).map(d -> earned(d.eyes())).orElse(1);
    }

    public static int earned(EyeData eyes) {
        int xp = eyes.arts().susanooXp();
        int stage = xp >= STAGE_XP[3] ? 3 : xp >= STAGE_XP[2] ? 2 : 1;
        return Math.min(MAX_STAGE, stage + (eyes.isEternal() ? 1 : 0)); // eyes that can't go blind hold more
    }

    /** The share of a blow that reaches {@code entity} through its own Susanoo (1 without one). */
    public static float defenseMultiplier(LivingEntity entity) {
        State state = ACTIVE.get(entity);
        return state == null ? 1f : DEFENSE[state.worn ? 2 : state.stage];
    }

    /** Runs {@code harm} as something no Susanoo stops: what enters by the eyes or the ears. */
    public static void through(Runnable harm) {
        boolean before = through;
        through = true;
        try {
            harm.run();
        } finally {
            through = before;
        }
    }

    // ---------------------------------------------------------------- raising and lowering it

    /** The jutsu: raise it; while it stands, the hand (stage 2) or the weapon's art (3); crouching, wear it close or let it go. */
    public static void cast(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        State state = ACTIVE.get(caster);
        if (state == null) {
            summon(caster, ctx.power());
        } else if (EyeWheel.second(caster)) {
            if (state.stage >= MAX_STAGE && !state.worn) {
                wear(caster, true);
            } else {
                dismiss(caster);
            }
        } else if (state.worn) {
            wear(caster, false);
        } else if (state.stage >= MAX_STAGE) {
            art(caster);
        } else if (state.stage == 2) {
            begin(caster, state, state.held == null ? SusanooMove.GRAB : SusanooMove.HURL);
        } else {
            MangekyoAbilities.message(caster, Component.translatable("message.noirm.susanoo.not_ready",
                    ShinobiCapability.get(caster instanceof Player p ? p : null).map(d -> d.eyes().arts().susanooXp()).orElse(0), STAGE_XP[2]));
        }
    }

    public static boolean summon(LivingEntity caster, float power) {
        if (ACTIVE.containsKey(caster) || !pay(caster, SUMMON_COST)) {
            return false;
        }
        State state = new State(color(caster), arms(caster), earned(caster));
        state.power = power;
        ACTIVE.put(caster, state);
        dirty(caster);
        Mangekyo.addStrain(caster, SUMMON_STRAIN);
        send(caster, state);
        if (caster.level() instanceof ServerLevel level) {
            Vfx.Palette palette = palette(state.color);
            Vfx.flash(level, caster.position().add(0, 1.2, 0), palette, 2.2f);
            Vfx.shockwave(level, caster.position(), palette, 4f);
            Vfx.quake(level, caster.position(), 0.4f, 14);
        }
        MangekyoAbilities.sound(caster, NoirmSounds.SUSANOO_RAISE.get(), 1.8f, 1f);
        return true;
    }

    public static void dismiss(LivingEntity entity) {
        end(entity, false);
    }

    private static void end(LivingEntity entity, boolean broken) {
        State state = ACTIVE.remove(entity);
        if (state == null) {
            return;
        }
        dirty(entity);
        entity.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        NoirmNetwork.sendToTrackingAndSelf(entity, new SusanooPackets.State(entity.getId(), 0, state.color, state.arms.ordinal(),
                broken ? 0 : 100, state.worn, false));
        if (entity.level() instanceof ServerLevel level) {
            Vfx.radial(level, Vfx.shard(state.color, 0.35f, 24), entity.position().add(0, 1.8, 0), broken ? 40 : 12, broken ? 0.45 : 0.12);
            Vfx.burst(level, Vfx.glow(state.color, 0x000000, 0.5f, 0.1f, 18), entity.position().add(0, 1.5, 0), 14, 0.9, 0.04);
        }
        MangekyoAbilities.sound(entity, broken ? NoirmSounds.SUSANOO_BREAK.get() : NoirmSounds.EYE_CLOSE.get(), 1.6f, broken ? 1f : 0.6f);
    }

    /** Pulled in close, it is armour on the user's own body (Madara wore his so): their own blows again, half the drain. */
    public static void wear(LivingEntity entity, boolean close) {
        State state = ACTIVE.get(entity);
        if (state == null || state.stage < MAX_STAGE || state.worn == close) {
            return;
        }
        state.worn = close;
        state.held = null;
        state.move = SusanooMove.NONE;
        send(entity, state);
        MangekyoAbilities.sound(entity, NoirmSounds.SUSANOO_GROW.get(), 1.2f, close ? 1.3f : 1f);
        MangekyoAbilities.message(entity, Component.translatable(close ? "message.noirm.susanoo.worn" : "message.noirm.susanoo.stage.3"));
    }

    // ---------------------------------------------------------------- its blows

    /**
     * An attack press while it stands: from the second stage the giant strikes instead of the user. Returns true if the
     * press was the giant's (the user's own body does nothing).
     */
    public static boolean strike(LivingEntity entity, AttackInput input) {
        State state = ACTIVE.get(entity);
        if (state == null || state.stage < 2 || state.worn) {
            return false;
        }
        if (state.move != SusanooMove.NONE && state.moveTick < state.move.ticks - 3) {
            return true; // still swinging (or its weapon is locked)
        }
        SusanooMove move;
        if (state.held != null) {
            move = SusanooMove.HURL;
        } else if (input == AttackInput.GRAB) {
            move = SusanooMove.GRAB;
        } else if (input.isHeavy()) {
            move = state.stage >= MAX_STAGE ? SusanooMove.SLAM : SusanooMove.BACKHAND;
        } else {
            state.left = !state.left;
            boolean blade = state.stage >= MAX_STAGE && state.arms != SusanooArms.BOW;
            move = blade ? (state.left ? SusanooMove.SLASH_R : SusanooMove.SLASH_L) : (state.left ? SusanooMove.PUNCH_R : SusanooMove.PUNCH_L);
        }
        begin(entity, state, move);
        return true;
    }

    /** The weapon's own art (stage 3). */
    public static boolean art(LivingEntity entity) {
        State state = ACTIVE.get(entity);
        if (state == null || state.stage < MAX_STAGE || state.worn) {
            return false;
        }
        if (state.artCooldown > 0) {
            return false;
        }
        SusanooMove move = switch (state.arms.art()) {
            case SEAL -> SusanooMove.SEAL;
            case ARROW -> SusanooMove.SHOOT;
            case MAGATAMA, SHURIKEN -> SusanooMove.THROW;
            case DRILL -> SusanooMove.DRILL;
            case CLEAVE -> SusanooMove.CLEAVE;
            case VOLLEY -> SusanooMove.VOLLEY;
        };
        if (!pay(entity, ART_COST)) {
            return false;
        }
        state.artCooldown = ART_COOLDOWN;
        state.move = move;
        state.moveTick = 0;
        NoirmNetwork.sendToTrackingAndSelf(entity, new SusanooPackets.Blow(entity.getId(), move.ordinal()));
        MangekyoAbilities.sound(entity, NoirmSounds.SUSANOO_GROW.get(), 0.9f, 1.5f);
        return true;
    }

    private static void begin(LivingEntity entity, State state, SusanooMove move) {
        if (!pay(entity, BLOW_COST)) {
            return;
        }
        state.move = move;
        state.moveTick = 0;
        NoirmNetwork.sendToTrackingAndSelf(entity, new SusanooPackets.Blow(entity.getId(), move.ordinal()));
        MangekyoAbilities.sound(entity, NoirmSounds.SUSANOO_SWING.get(), 1.5f, 0.95f + entity.getRandom().nextFloat() * 0.12f);
    }

    private static void tickMove(LivingEntity entity, State state) {
        if (state.artCooldown > 0) {
            state.artCooldown--;
        }
        if (state.held != null) {
            hold(entity, state);
        }
        SusanooMove move = state.move;
        if (move == SusanooMove.NONE) {
            return;
        }
        state.moveTick++;
        if (move == SusanooMove.DRILL && state.moveTick >= move.hit && state.moveTick < move.hit + 10 && state.moveTick % 2 == 0) {
            sweep(entity, state, move); // the spear turns: five bites
        } else if (state.moveTick == move.hit) {
            land(entity, state, move);
        }
        if (state.moveTick >= move.ticks) {
            state.move = SusanooMove.NONE;
        }
    }

    /** Lands {@code move} now. Returns how many were hit (public for tests). */
    public static int land(LivingEntity entity, SusanooMove move) {
        State state = ACTIVE.get(entity);
        return state == null ? 0 : land(entity, state, move);
    }

    private static int land(LivingEntity entity, State state, SusanooMove move) {
        if (!(entity.level() instanceof ServerLevel level)) {
            return 0;
        }
        Vfx.Palette palette = palette(state.color);
        Vec3 look = entity.getViewVector(1f);
        Vec3 flat = flat(entity);
        float damage = move.damage * power(entity, state);
        if (move.meets()) {
            for (LivingEntity target : inFront(entity, move)) {
                if (SusanooClash.meet(entity, target)) {
                    return 0; // neither lands: the weapons lock
                }
            }
        }
        switch (move) {
            case GRAB -> {
                LivingEntity target = inFront(entity, move).stream().filter(e -> e.getBbWidth() < 3.2f)
                        .min(java.util.Comparator.comparingDouble(entity::distanceToSqr)).orElse(null);
                if (target == null) {
                    return 0;
                }
                strikeOne(entity, target, state, move, damage, flat);
                state.held = target;
                state.heldTicks = 0;
                MangekyoAbilities.sound(entity, SoundEvents.PLAYER_ATTACK_KNOCKBACK, 1.2f, 0.5f);
                return 1;
            }
            case HURL -> {
                LivingEntity target = state.held;
                state.held = null;
                if (target == null || !target.isAlive()) {
                    return 0;
                }
                strikeOne(entity, target, state, move, damage, look);
                target.setDeltaMovement(look.scale(2.1).add(0, 0.25, 0));
                target.hurtMarked = true;
                target.fallDistance = 0;
                Vfx.quake(level, entity.position(), 0.3f, 12);
                return 1;
            }
            case SHOOT -> {
                shoot(entity, state, level, ShotKind.ARROW, move, look, 3.6f, 64, damage, 1.3f, 0);
                return 1;
            }
            case THROW -> {
                if (state.arms.art() == SusanooArms.Art.MAGATAMA) {
                    for (int i = -1; i <= 1; i++) {
                        shoot(entity, state, level, ShotKind.BEADS, move, look.yRot(i * 0.12f), 1.9f, 40, damage * 0.62f, 1.4f, i * 1.6f);
                    }
                    return 3;
                }
                shoot(entity, state, level, ShotKind.SHURIKEN, move, look, 1.7f, 44, damage, 2.2f, 0);
                return 1;
            }
            case CLEAVE -> {
                shoot(entity, state, level, ShotKind.WAVE, move, new Vec3(flat.x, Mth.clamp(look.y, -0.3, 0.3), flat.z).normalize(), 1.5f, 26, damage, 3f, 0);
                return sweep(entity, state, SusanooMove.SLASH_R) + 1;
            }
            case VOLLEY -> {
                List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, entity.getBoundingBox().inflate(28, 10, 28),
                        e -> JutsuEffects.isTarget(entity, e) && e.isAlive() && entity.hasLineOfSight(e)
                                && look.dot(e.getEyePosition().subtract(entity.getEyePosition()).normalize()) > 0.45);
                targets.sort(java.util.Comparator.comparingDouble(entity::distanceToSqr));
                for (int i = 0; i < 5; i++) {
                    Vec3 to = targets.isEmpty() ? look.yRot((i - 2) * 0.09f)
                            : targets.get(i % targets.size()).getBoundingBox().getCenter().subtract(muzzle(entity, (i - 2) * 1.6f)).normalize();
                    shoot(entity, state, level, ShotKind.BLADE, move, to, 2.6f, 34, damage, 0.9f, (i - 2) * 1.6f);
                }
                return 5;
            }
            default -> {
                int hits = sweep(entity, state, move);
                if (move == SusanooMove.SLAM) {
                    Vec3 at = entity.position().add(flat.scale(move.reach * 0.62));
                    Vfx.shockwave(level, at, palette, 5f);
                    Vfx.quake(level, at, 0.8f, 22);
                    Vfx.burst(level, Vfx.smoke(0x5A5048, 0.9f, 26), at, 22, 1.6, 0.06);
                    MangekyoAbilities.sound(entity, SoundEvents.GENERIC_EXPLODE, 0.9f, 0.6f);
                    breakGround(level, at, 2.6f, 22f);
                } else {
                    Vfx.cone(level, entity.position().add(0, 1.8, 0), flat, move.reach, palette, 1.2f);
                    Vfx.quake(level, entity.position(), 0.25f, 12);
                }
                return hits;
            }
        }
    }

    /** Could its weapon lock with another's now: standing whole (skeleton or warrior), swinging a blow that can meet, facing them? */
    static boolean swingsAt(LivingEntity entity, LivingEntity other) {
        State state = ACTIVE.get(entity);
        return state != null && state.stage >= 2 && !state.worn && state.held == null && state.move.meets()
                && state.moveTick >= 1 && state.moveTick <= state.move.hit + 4
                && flat(entity).dot(other.position().subtract(entity.position()).multiply(1, 0, 1).normalize()) > 0.3;
    }

    static void lock(LivingEntity entity) {
        State state = ACTIVE.get(entity);
        if (state != null) {
            state.move = SusanooMove.LOCK;
            state.moveTick = 0;
            NoirmNetwork.sendToTrackingAndSelf(entity, new SusanooPackets.Blow(entity.getId(), SusanooMove.LOCK.ordinal()));
        }
    }

    /** The lock is over; giving way costs {@code entity}'s giant {@code loss} of its strength. */
    static void unlock(LivingEntity entity, float loss) {
        State state = ACTIVE.get(entity);
        if (state == null) {
            return;
        }
        if (state.move == SusanooMove.LOCK) {
            state.move = SusanooMove.NONE;
            NoirmNetwork.sendToTrackingAndSelf(entity, new SusanooPackets.Blow(entity.getId(), SusanooMove.NONE.ordinal()));
        }
        state.strength -= loss;
        if (state.strength <= 0) {
            crack(entity, state);
        } else if (loss > 0) {
            send(entity, state);
        }
    }

    static int colorOf(LivingEntity entity) {
        State state = ACTIVE.get(entity);
        return state == null ? NPC_COLOR : state.color;
    }

    private static List<LivingEntity> inFront(LivingEntity entity, SusanooMove move) {
        Vec3 flat = flat(entity);
        double cos = Math.cos(Math.toRadians(move.arc));
        return entity.level().getEntitiesOfClass(LivingEntity.class, entity.getBoundingBox().inflate(move.reach, 5, move.reach), e -> {
            if (!JutsuEffects.isTarget(entity, e) || !e.isAlive() || e.distanceTo(entity) > move.reach + e.getBbWidth() / 2) {
                return false;
            }
            Vec3 to = new Vec3(e.getX() - entity.getX(), 0, e.getZ() - entity.getZ());
            return to.lengthSqr() < 2.2 || flat.dot(to.normalize()) >= cos;
        });
    }

    private static int sweep(LivingEntity entity, State state, SusanooMove move) {
        int hits = 0;
        float damage = move.damage * power(entity, state);
        for (LivingEntity target : inFront(entity, move)) {
            strikeOne(entity, target, state, move, damage, target.position().subtract(entity.position()));
            hits++;
        }
        if (hits > 0) {
            MangekyoAbilities.sound(entity, NoirmSounds.HIT_HEAVY.get(), 1.4f, 0.6f);
        }
        return hits;
    }

    private static void strikeOne(LivingEntity entity, LivingEntity target, State state, SusanooMove move, float damage, Vec3 direction) {
        JutsuEffects.hit(entity, target, damage, move.knockback, move.posture, 0, direction);
        if (entity.level() instanceof ServerLevel level) {
            Vfx.hit(level, target.getBoundingBox().getCenter(), palette(state.color), true);
        }
        if (move == SusanooMove.SEAL) {
            seal(entity, target, state);
        }
        if (!target.isAlive()) {
            addXp(entity, XP_KILL);
        }
    }

    /** The Totsuka Sword (Itachi's): whoever it runs through and can't resist is drawn into its gourd for good. */
    private static void seal(LivingEntity entity, LivingEntity target, State state) {
        if (!target.isAlive() || target.getMaxHealth() > SEAL_MAX_HEALTH || target.getHealth() > target.getMaxHealth() * SEAL_SHARE) {
            return;
        }
        if (target instanceof Player) {
            CombatSystem.stun(target, 60); // a player is only held in the sword's dream
            com.noirm.genjutsu.GenjutsuMinds.enter(entity, target, Noirm.id("mangekyo/tsukuyomi"), 120, null);
            return;
        }
        if (entity.level() instanceof ServerLevel level) {
            Vec3 at = target.getBoundingBox().getCenter();
            Vfx.spiral(level, target.position(), palette(state.color), target.getBbWidth() + 0.8f, target.getBbHeight() + 0.6f, 5f);
            Vfx.streak(level, at, entity.position().add(0, 2.5, 0), palette(state.color));
        }
        MangekyoAbilities.message(entity, Component.translatable("message.noirm.susanoo.sealed", target.getDisplayName()));
        MangekyoAbilities.sound(target, SoundEvents.SOUL_ESCAPE, 2f, 0.5f);
        target.invulnerableTime = 0;
        target.hurt(entity.damageSources().indirectMagic(entity, entity), target.getMaxHealth() * 20f);
    }

    /** Someone in its fist: held out in front, squeezed, thrown on the next press. */
    private static void hold(LivingEntity entity, State state) {
        LivingEntity target = state.held;
        if (!target.isAlive() || target.level() != entity.level() || ++state.heldTicks > HOLD_TICKS || target.distanceTo(entity) > 14) {
            state.held = null;
            return;
        }
        Vec3 at = entity.position().add(flat(entity).scale(state.stage >= MAX_STAGE ? 4.6 : 3.6)).add(0, state.stage >= MAX_STAGE ? 3 : 2, 0);
        target.teleportTo(at.x, at.y, at.z);
        target.setDeltaMovement(Vec3.ZERO);
        target.fallDistance = 0;
        if (state.heldTicks % 10 == 0) {
            CombatSystem.stun(target, 14);
            JutsuEffects.hit(entity, target, SQUEEZE * power(entity, state), 0, 6, 0, Vec3.ZERO);
        }
    }

    // ---------------------------------------------------------------- what flies

    private static Vec3 muzzle(LivingEntity entity, float side) {
        Vec3 flat = flat(entity);
        return entity.position().add(0, 3.4, 0).add(flat.scale(1.8)).add(new Vec3(-flat.z, 0, flat.x).scale(side));
    }

    private static void shoot(LivingEntity entity, State state, ServerLevel level, ShotKind kind, SusanooMove move, Vec3 dir, float speed,
                              double range, float damage, float radius, float side) {
        Vec3 from = muzzle(entity, side);
        if (kind != ShotKind.BLADE) { // aimed at what the user looks at, not parallel to it
            Vec3 eye = entity.getEyePosition();
            HitResult seen = level.clip(new ClipContext(eye, eye.add(dir.scale(range)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity));
            LivingEntity foe = side == 0 ? MangekyoAbilities.lookTarget(entity, range, 6) : null;
            Vec3 aim = foe != null ? foe.getBoundingBox().getCenter() : seen.getLocation();
            if (aim.distanceTo(from) > 3) {
                dir = aim.subtract(from).normalize();
            }
        }
        HitResult wall = level.clip(new ClipContext(from, from.add(dir.scale(range)), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, entity));
        double distance = wall.getType() == HitResult.Type.MISS ? range : wall.getLocation().distanceTo(from);
        int life = Math.max(1, Mth.ceil(distance / speed));
        Vec3 step = dir.scale(speed);
        SHOTS.add(new Shot(entity, level, kind, move, from, step, life, damage, radius, state.color));
        NoirmNetwork.sendToTrackingAndSelf(entity, new SusanooPackets.Shot(kind.ordinal(), state.color, from, step, life, radius));
        MangekyoAbilities.sound(entity, kind == ShotKind.ARROW ? SoundEvents.CROSSBOW_SHOOT : NoirmSounds.SUSANOO_SWING.get(), 1.8f, kind == ShotKind.ARROW ? 0.6f : 1.25f);
    }

    @SubscribeEvent
    public static void serverTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || SHOTS.isEmpty()) {
            return;
        }
        for (Iterator<Shot> it = SHOTS.iterator(); it.hasNext(); ) {
            Shot shot = it.next();
            if (tickShot(shot)) {
                it.remove();
            }
        }
    }

    private static boolean tickShot(Shot shot) {
        if (!shot.owner.isAlive() || shot.owner.level() != shot.level) {
            return true;
        }
        Vec3 next = shot.at.add(shot.step);
        boolean black = shot.kind == ShotKind.ARROW && hasFlames(shot.owner);
        for (LivingEntity target : shot.level.getEntitiesOfClass(LivingEntity.class, new AABB(shot.at, next).inflate(shot.radius),
                e -> JutsuEffects.isTarget(shot.owner, e) && e.isAlive() && !shot.struck.contains(e.getId()))) {
            shot.struck.add(target.getId());
            JutsuEffects.hit(shot.owner, target, shot.damage, shot.move.knockback, shot.move.posture, 0, shot.step);
            Vfx.hit(shot.level, target.getBoundingBox().getCenter(), palette(shot.color), true);
            if (black) {
                BlackFire.ignite(target, shot.owner, 3f, 160); // Sasuke's arrows are of the same black fire
            }
            if (shot.kind == ShotKind.SHURIKEN && target.isAlive() && !(target instanceof Player)) {
                target.setDeltaMovement(target.getDeltaMovement().add(0, 0.5, 0)); // torn off its feet by what turns inside it
            }
            if (!target.isAlive()) {
                addXp(shot.owner, XP_KILL);
            }
        }
        shot.at = next;
        if (--shot.life > 0) {
            return false;
        }
        Vfx.Palette palette = palette(shot.color);
        if (shot.kind == ShotKind.ARROW || shot.kind == ShotKind.BEADS) {
            Vfx.explosion(shot.level, shot.at, palette, shot.kind == ShotKind.ARROW ? 3.5f : 2.4f);
            Vfx.quake(shot.level, shot.at, 0.6f, 24);
            shot.level.playSound(null, shot.at.x, shot.at.y, shot.at.z, SoundEvents.GENERIC_EXPLODE, net.minecraft.sounds.SoundSource.PLAYERS, 1.4f, 0.8f);
            for (LivingEntity target : shot.level.getEntitiesOfClass(LivingEntity.class, new AABB(shot.at, shot.at).inflate(3),
                    e -> JutsuEffects.isTarget(shot.owner, e) && e.isAlive() && !shot.struck.contains(e.getId()))) {
                JutsuEffects.hit(shot.owner, target, shot.damage * 0.5f, 1.2f, 20, 0, target.position().subtract(shot.at));
            }
            breakGround(shot.level, shot.at, shot.kind == ShotKind.ARROW ? 2.6f : 1.8f, 20f);
        } else {
            Vfx.radial(shot.level, Vfx.shard(shot.color, 0.3f, 14), shot.at, 10, 0.2);
        }
        return true;
    }

    /** An arrow burns black when the archer's eyes hold the black flames. */
    private static boolean hasFlames(LivingEntity owner) {
        if (owner instanceof Player player) {
            return ShinobiCapability.get(player).map(d -> d.eyes().hasAbility(MangekyoAbility.AMATERASU)).orElse(false);
        }
        return owner instanceof SparringNinja ninja && java.util.Arrays.asList(MangekyoNpcs.abilities(ninja)).contains(MangekyoAbility.AMATERASU);
    }

    private static void breakGround(ServerLevel level, Vec3 at, float radius, float power) {
        if (NoirmConfig.SUSANOO_BREAKS_BLOCKS.get() && Destruction.enabled(level)) {
            Destruction.crater(level, at, radius, power);
        }
    }

    // ---------------------------------------------------------------- ticking

    @SubscribeEvent
    public static void livingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (!entity.level().isClientSide() && ACTIVE.containsKey(entity)) {
            tick(entity);
        }
    }

    /** One tick: grow, pay (chakra and strain), swing, collapse if the eyes closed or chakra ran out. */
    public static void tick(LivingEntity entity) {
        State state = ACTIVE.get(entity);
        if (state == null) {
            return;
        }
        if (!entity.isAlive() || !Mangekyo.canUse(entity, null)) {
            dismiss(entity);
            return;
        }
        if (entity instanceof SparringNinja ninja) { // nobody left to fight: it lets go
            state.idle = ninja.getTarget() == null || !ninja.getTarget().isAlive() ? state.idle + 1 : 0;
            if (state.idle > NPC_IDLE_TICKS) {
                dismiss(entity);
                return;
            }
        }
        boolean eternal = Mangekyo.isEternal(entity);
        state.ticks++;
        boolean bond = TomoeTree.has(entity, EyeSkill.GUARDIAN_BOND);
        int grow = eternal || bond ? GROW_TICKS / 2 : GROW_TICKS;
        if (state.stage < state.limit && state.ticks >= grow && !SusanooRoom.fits(entity, state.stage + 1)) {
            state.ticks = grow - 10; // it waits for the sky
            if (!state.told) {
                state.told = true;
                MangekyoAbilities.message(entity, Component.translatable("message.noirm.susanoo.no_room"));
            }
        } else if (state.stage < state.limit && state.ticks >= grow) {
            state.ticks = 0;
            state.told = false;
            state.stage++;
            state.strength = STRENGTH[state.stage];
            dirty(entity);
            send(entity, state);
            MangekyoAbilities.sound(entity, NoirmSounds.SUSANOO_GROW.get(), 1.8f, 1.1f - 0.08f * state.stage);
            MangekyoAbilities.message(entity, Component.translatable("message.noirm.susanoo.stage." + state.stage));
            if (entity.level() instanceof ServerLevel level) {
                Vfx.shockwave(level, entity.position(), palette(state.color), 3f + state.stage * 1.5f);
                Vfx.quake(level, entity.position(), 0.25f * state.stage, 18);
            }
        }
        float drain = DRAIN_PER_SECOND[state.stage] * (eternal ? ETERNAL_DRAIN : 1f) * (state.worn ? WORN_DRAIN : 1f) * (bond ? TomoeTree.BOND_DRAIN : 1f) / 20f;
        if (!pay(entity, drain)) {
            MangekyoAbilities.message(entity, Component.translatable("message.noirm.susanoo.collapses"));
            dismiss(entity);
            return;
        }
        if (entity.tickCount % 20 == 0) {
            Mangekyo.addStrain(entity, STRAIN_PER_SECOND_PER_STAGE * state.stage * (state.worn ? WORN_DRAIN : 1f));
            if (CombatStates.get(entity).isCombatMode()) {
                addXp(entity, XP_SECOND);
            }
        }
        if (entity.tickCount % 5 == 0 && state.stage > 1 && !state.worn) {
            state.cramped = SusanooRoom.cramped(entity, state.stage) ? state.cramped + 5 : 0;
            if (state.cramped >= 30) { // under a low roof it draws in, and grows again outside
                float share = state.strength / STRENGTH[state.stage];
                state.stage--;
                state.strength = Math.max(1f, share * STRENGTH[state.stage]);
                state.cramped = state.ticks = 0;
                state.held = null;
                state.move = SusanooMove.NONE;
                dirty(entity);
                send(entity, state);
                MangekyoAbilities.message(entity, Component.translatable("message.noirm.susanoo.no_room"));
                MangekyoAbilities.sound(entity, NoirmSounds.SUSANOO_GROW.get(), 1f, 1.3f);
            }
        }
        boolean guard = state.stage >= 2 && !state.worn && CombatStates.get(entity).isGuardHeld();
        if (guard != state.guard) {
            state.guard = guard;
            send(entity, state);
        }
        if (state.stage >= MAX_STAGE && !state.worn && entity.tickCount % 20 == 0) {
            entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 0, false, false));
        }
        tickMove(entity, state);
        if (entity.tickCount % 3 == 0 && entity.level() instanceof ServerLevel level) {
            // the chakra it burns off, climbing from its foot
            float wide = state.worn ? 0.7f : 0.9f + state.stage * 0.55f;
            Vfx.aura(level, entity.position(), wide, state.worn ? 1.6f : 1.2f + state.stage, palette(state.color), 2);
        }
    }

    /** Whose Susanoo {@code entity} stands in: its own, or a friend's close by (stage 2 and up). Null if none. */
    public static LivingEntity shelter(LivingEntity entity) {
        if (ACTIVE.containsKey(entity)) {
            return entity;
        }
        if (ACTIVE.isEmpty()) {
            return null;
        }
        for (Map.Entry<LivingEntity, State> entry : ACTIVE.entrySet()) {
            LivingEntity owner = entry.getKey();
            if (owner != null && entry.getValue().stage >= 2 && !entry.getValue().worn && owner.level() == entity.level()
                    && owner.distanceTo(entity) <= INSIDE && JutsuEffects.isFriendly(owner, entity)) {
                return owner;
            }
        }
        return null;
    }

    /** What it stops (after armour, before the user's own guard), and what that costs it. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void hurt(LivingHurtEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || through || ACTIVE.isEmpty()
                || event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)
                || event.getSource().is(net.minecraft.world.damagesource.DamageTypes.STARVE)) {
            return;
        }
        LivingEntity owner = shelter(entity);
        State state = owner == null ? null : ACTIVE.get(owner);
        if (state == null) {
            return;
        }
        float in = event.getAmount();
        float share = DEFENSE[state.worn ? 2 : state.stage];
        if (state.guard) {
            share *= state.arms.mirror() && state.stage >= MAX_STAGE ? 0f : GUARD;
        }
        event.setAmount(in * share);
        float stopped = in * (1f - share) * (state.guard && state.arms.mirror() ? 0.35f : 1f);
        state.strength -= stopped;
        addXp(owner, Math.round(stopped / 4f));
        if (entity.level() instanceof ServerLevel level) {
            Vec3 from = event.getSource().getSourcePosition();
            Vec3 at = entity.position().add(0, 1.4, 0);
            Vec3 side = from == null ? Vec3.ZERO : from.subtract(at).normalize().scale(state.worn ? 0.5 : 0.8 + state.stage * 0.4);
            Vfx.burst(level, Vfx.spark(state.color, 0.35f, 9), at.add(side), 8, 0.4, 0.14);
            Vfx.burst(level, Vfx.ring(state.color, 0.7f, 8), at.add(side), 1, 0, 0);
        }
        MangekyoAbilities.sound(owner, NoirmSounds.SUSANOO_HIT.get(), 1.2f, 0.92f + owner.getRandom().nextFloat() * 0.16f);
        if (state.strength <= 0) {
            crack(owner, state);
        } else {
            send(owner, state);
        }
    }

    /** Broken: the outer stage shatters and the one inside is left standing; the ribs broken, nothing is. */
    private static void crack(LivingEntity owner, State state) {
        if (state.stage <= 1 || state.worn) {
            MangekyoAbilities.message(owner, Component.translatable("message.noirm.susanoo.broken"));
            end(owner, true);
            return;
        }
        state.stage--;
        state.limit = state.stage; // it has to be raised again to come back whole
        state.strength = STRENGTH[state.stage];
        state.held = null;
        state.move = SusanooMove.NONE;
        dirty(owner);
        send(owner, state);
        MangekyoAbilities.message(owner, Component.translatable("message.noirm.susanoo.cracked"));
        MangekyoAbilities.sound(owner, NoirmSounds.SUSANOO_BREAK.get(), 1.8f, 0.9f);
        if (owner.level() instanceof ServerLevel level) {
            Vfx.radial(level, Vfx.shard(state.color, 0.4f, 26), owner.position().add(0, 3, 0), 40, 0.4);
        }
    }

    // ---------------------------------------------------------------- helpers

    private static float power(LivingEntity entity, State state) {
        return state.power * Mangekyo.powerScale(entity);
    }

    private static Vec3 flat(LivingEntity entity) {
        Vec3 look = entity.getViewVector(1f);
        Vec3 flat = new Vec3(look.x, 0, look.z);
        return flat.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, entity.getYRot()) : flat.normalize();
    }

    private static boolean pay(LivingEntity entity, float chakra) {
        if (entity instanceof Player player) {
            boolean paid = player.getAbilities().instabuild || ShinobiCapability.get(player).map(d -> d.tryConsumeChakra(chakra)).orElse(false);
            if (!paid && chakra >= 1f) {
                MangekyoAbilities.message(entity, Component.translatable("message.noirm.jutsu.no_chakra"));
            }
            return paid;
        }
        return !(entity instanceof SparringNinja ninja) || chakra >= 1f || ninja.tryUseChakra(chakra);
    }

    static void addXp(LivingEntity entity, int xp) {
        if (xp <= 0 || !(entity instanceof Player player)) {
            return;
        }
        ShinobiCapability.get(player).ifPresent(data -> {
            int before = earned(data.eyes());
            data.eyes().arts().addSusanooXp(data.eyes().growth().hasRead(com.noirm.clanlife.NakaLore.GUARDIAN) ? Math.round(xp * com.noirm.clanlife.NakaLore.GUARDIAN_GROWTH) : xp);
            int after = earned(data.eyes());
            State state = ACTIVE.get(entity);
            if (after > before) {
                player.displayClientMessage(Component.translatable("message.noirm.susanoo.earned." + after).withStyle(net.minecraft.ChatFormatting.LIGHT_PURPLE), false);
                if (state != null) {
                    state.limit = Math.max(state.limit, after); // it grows there and then
                    state.ticks = 0;
                }
            }
            data.markPowersDirty();
        });
    }

    private static void send(LivingEntity entity, State state) {
        NoirmNetwork.sendToTrackingAndSelf(entity, packet(entity, state));
    }

    private static SusanooPackets.State packet(LivingEntity entity, State state) {
        int health = Mth.clamp(Math.round(state.strength / STRENGTH[state.stage] * 100f), 1, 100);
        return new SusanooPackets.State(entity.getId(), state.stage, state.color, state.arms.ordinal(), health, state.worn, state.guard);
    }

    @SubscribeEvent
    public static void startTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer viewer && event.getTarget() instanceof LivingEntity target) {
            State state = ACTIVE.get(target);
            if (state != null) {
                NoirmNetwork.sendToPlayer(viewer, packet(target, state));
            }
        }
    }

    @SubscribeEvent
    public static void death(LivingDeathEvent event) {
        if (!event.getEntity().level().isClientSide()) {
            dismiss(event.getEntity());
        }
    }

    @SubscribeEvent
    public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        ACTIVE.remove(event.getEntity());
    }

    @SubscribeEvent
    public static void serverStopping(ServerStoppingEvent event) {
        ACTIVE.clear();
        SHOTS.clear();
    }

    private static void dirty(LivingEntity entity) {
        if (entity instanceof Player player) {
            ShinobiCapability.get(player).ifPresent(ShinobiData::markPowersDirty);
        }
    }

    private static SusanooArms arms(LivingEntity entity) {
        if (entity instanceof Player player) {
            return ShinobiCapability.get(player).map(d -> MangekyoPattern.of(d.eyes().pattern()).arms()).orElse(SusanooArms.SWORD);
        }
        return entity instanceof SparringNinja ninja ? MangekyoPattern.of(Mangekyo.lookPattern(ninja.mangekyoLook())).arms() : SusanooArms.SWORD;
    }

    private static int color(LivingEntity entity) {
        if (entity instanceof Player player) {
            return ShinobiCapability.get(player).map(d -> d.eyes().susanooColor()).orElse(NPC_COLOR);
        }
        return entity instanceof SparringNinja ninja ? MangekyoNpcs.susanooColor(ninja) : NPC_COLOR;
    }

    static Vfx.Palette palette(int color) {
        return new Vfx.Palette(lighten(color), color, darken(color), lighten(color));
    }

    private static int lighten(int color) {
        int r = (color >> 16) & 0xFF;
        int g = (color >> 8) & 0xFF;
        int b = color & 0xFF;
        return ((r + 255) / 2 << 16) | ((g + 255) / 2 << 8) | (b + 255) / 2;
    }

    private static int darken(int color) {
        return ((color >> 16 & 0xFF) / 5 << 16) | ((color >> 8 & 0xFF) / 5 << 8) | (color & 0xFF) / 5;
    }
}
