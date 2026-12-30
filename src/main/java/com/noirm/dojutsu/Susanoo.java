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
import com.noirm.regent.FallingStar;
import com.noirm.regent.Regent;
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
 *   <li><b>warrior</b>: armour and the pattern's weapon ({@link SusanooArms}); the jutsu key is the weapon's art, and it
 *       lands from every jump with a shock</li>
 *   <li><b>whole body</b>: it stands on legs, its user in its breast ({@link SusanooBody}); it steps over walls and tramples trees</li>
 *   <li><b>colossus</b>: only for eyes that never fade; it has wings, and its blade cuts the land</li>
 * </ol>
 * It stops most of every blow and has a strength of its own that those blows wear down: broken, it falls a stage.
 * Crew mates standing in it are covered too. What reaches the mind or the ears isn't stopped ({@link #through}).
 * Crouching, the key wears it close as armour (stage 3 and up) or lets it go, and the user strikes with their own hands
 * (until it stands on legs). It drains chakra and strains the eyes; a blind user who once reached the warrior can still
 * raise it, for twice the chakra.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Susanoo {
    public static final int WARRIOR = 3, WHOLE = 4, COLOSSUS = 5, MAX_STAGE = COLOSSUS;
    /** Damage taken multiplier by stage (index 0 = none). */
    public static final float[] DEFENSE = {1f, 0.45f, 0.3f, 0.15f, 0.1f, 0.06f};
    /** How much stopped damage each stage can take before it breaks. */
    public static final float[] STRENGTH = {0f, 60f, 140f, 260f, 420f, 700f};
    /** Guarding with it: the damage that gets through is multiplied by this; the Yata Mirror lets none through. */
    public static final float GUARD = 0.5f;
    /** Chakra per second by stage. */
    public static final float[] DRAIN_PER_SECOND = {0f, 3f, 5f, 7f, 9f, 12f};
    /** On the wing, on top of that. Raised blind, all of it costs this many times as much. */
    public static final float FLIGHT_DRAIN = 4f;
    public static final float BLIND_COST = 2f;
    public static final float ETERNAL_DRAIN = 0.6f;
    /** Worn close: half the drain, the second stage's defence. */
    public static final float WORN_DRAIN = 0.5f;
    /** Chakra to raise it, for a blow, and for the weapon's art (players). */
    public static final float SUMMON_COST = 25f;
    public static final float BLOW_COST = 3f;
    public static final float ART_COST = 18f;
    public static final int ART_COOLDOWN = 70;
    /** Eye strain: raising it, and per second while it stands (× stage). */
    public static final float SUMMON_STRAIN = 2f;
    public static final float STRAIN_PER_SECOND_PER_STAGE = 0.05f;
    /** Susanoo XP for the skeleton, the warrior and the whole body (Eternal eyes are a stage ahead, and only they go on to the
     * colossus); a foe beaten with it, and a second of fighting in it. */
    public static final int[] STAGE_XP = {0, 0, 150, 600, 1500, 1500};
    public static final int XP_KILL = 10;
    public static final int XP_SECOND = 1;
    /** Coming down from a jump or a fall, from the warrior on: how wide the shock runs and what it does, by stage. */
    public static final float[] SHOCK_RADIUS = {0, 0, 0, 3.4f, 6.5f, 11f};
    public static final float[] SHOCK_DAMAGE = {0, 0, 0, 5f, 8f, 11f};
    /** From how high up (blocks): a jump of its own, not a step down. */
    public static final float[] SHOCK_FROM = {0, 0, 0, 0.8f, 3f, 4.6f};
    public static final int SHOCK_REST = 14;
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
    /** A ninja this strong (an S-rank's {@code NinjaClass.power}) can stand in the whole body. */
    public static final int NPC_WHOLE = 80;
    /** NPC Susanoo colour. */
    public static final int NPC_COLOR = 0x8A3CFF;

    /** What flies from it; the client draws each ({@code client/eyes/SusanooRenderer}). */
    public enum ShotKind { ARROW, SHURIKEN, BEADS, WAVE, BLADE }

    private static final class State {
        final int color;
        SusanooArms arms;
        /** The weapon of the eyes taken into Eternal ones; null without. */
        SusanooArms other;
        /** How much of it stands (3.4: the warrior, and 0.4 of its legs). */
        float built;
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
        long shockAt;
        double walked;
        Vec3 last;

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
        /** Digs this wide a furrow as it goes, through hills too (0: it stops at them). */
        float digs;
        int stage;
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

    /** What it fights with now (null without one), and what it could change to (null: it has only the one). */
    public static SusanooArms armsOf(LivingEntity entity) {
        State state = ACTIVE.get(entity);
        return state == null ? null : state.arms;
    }

    public static SusanooArms otherArms(LivingEntity entity) {
        State state = ACTIVE.get(entity);
        return state == null || state.stage < WARRIOR ? null : state.other;
    }

    /** How far its arms reach at {@code stage}, in blocks: the fists', then the blade's. */
    public static double reach(LivingEntity entity) {
        int stage = stage(entity);
        return (stage >= WARRIOR ? 8 : 5.5) * SusanooShape.REACH[stage];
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
                && target.distanceTo(entity) <= reach(state, state.move) + 1.5 && flat(entity).dot(target.position().subtract(entity.position()).multiply(1, 0, 1).normalize())
                >= Math.cos(Math.toRadians(state.move.arc + 12));
    }

    /** Who its hand holds, or null. */
    public static LivingEntity held(LivingEntity entity) {
        State state = ACTIVE.get(entity);
        return state == null ? null : state.held;
    }

    /** The highest stage {@code entity} can raise: training and eyes (an NPC's Mangekyō has had both). */
    public static int earned(LivingEntity entity) {
        if (entity instanceof SparringNinja ninja && ninja.getPersistentData().contains(LIMIT)) {
            return ninja.getPersistentData().getInt(LIMIT); // told how far to go (com.noirm.regent.Regent)
        }
        if (!(entity instanceof Player player)) {
            return !(entity instanceof SparringNinja ninja) ? WARRIOR : Mangekyo.isEternal(ninja) ? COLOSSUS
                    : com.noirm.bounty.NinjaClass.power(ninja) >= NPC_WHOLE ? WHOLE : WARRIOR;
        }
        return ShinobiCapability.get(player).map(d -> earned(d.eyes())).orElse(1);
    }

    public static int earned(EyeData eyes) {
        int xp = eyes.arts().susanooXp();
        int stage = xp >= STAGE_XP[WHOLE] ? WHOLE : xp >= STAGE_XP[WARRIOR] ? WARRIOR : xp >= STAGE_XP[2] ? 2 : 1;
        return stage + (eyes.isEternal() ? 1 : 0); // eyes that can't go blind hold more
    }

    /** Without sight (one eye dark, or both) it still answers whoever once stood in the warrior, for {@link #BLIND_COST}. */
    public static boolean blindly(EyeData eyes) {
        return eyes.hasMangekyo() && !eyes.isTransplanted() && eyes.workingEyes() < 2 && eyes.arts().susanooXp() >= STAGE_XP[WARRIOR];
    }

    private static boolean blindly(LivingEntity entity) {
        return entity instanceof Player player && ShinobiCapability.get(player).map(d -> blindly(d.eyes())).orElse(false);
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
        } else if (EyeWheel.use(caster).equals(CHANGE)) {
            change(caster);
        } else if (EyeWheel.second(caster)) {
            if (state.stage >= WARRIOR && !state.worn) {
                wear(caster, true);
            } else {
                dismiss(caster);
            }
        } else if (state.worn) {
            wear(caster, false);
        } else if (state.stage >= WARRIOR) {
            art(caster);
        } else if (state.stage == 2) {
            begin(caster, state, state.held == null ? SusanooMove.GRAB : SusanooMove.HURL);
        } else if (caster instanceof Player p) {
            MangekyoAbilities.message(caster, Component.translatable("message.noirm.susanoo.not_ready",
                    ShinobiCapability.get(p).map(d -> d.eyes().arts().susanooXp()).orElse(0), STAGE_XP[2]));
        }
    }

    public static boolean summon(LivingEntity caster, float power) {
        if (ACTIVE.containsKey(caster) || earned(caster) < 1 || !pay(caster, SUMMON_COST)) {
            return false;
        }
        State state = new State(color(caster), arms(caster), earned(caster));
        state.other = otherArmsOf(caster);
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

    /** Persistent data of a ninja: the highest stage they raise, whatever their eyes could. */
    public static final String LIMIT = "NoirmGiantLimit";

    /** What stands already may grow to {@code stage} now. */
    public static void allow(LivingEntity entity, int stage) {
        State state = ACTIVE.get(entity);
        if (state != null) {
            state.limit = stage;
            state.ticks = 0;
        }
    }

    /** {@code share} of its whole strength is gone at once (a seal bit it): it may crack. */
    public static void lose(LivingEntity entity, float share) {
        State state = ACTIVE.get(entity);
        if (state == null) {
            return;
        }
        state.strength -= STRENGTH[state.stage] * share;
        if (state.strength <= 0) {
            crack(entity, state);
        } else {
            send(entity, state);
        }
    }

    private static void end(LivingEntity entity, boolean broken) {
        State state = ACTIVE.remove(entity);
        if (state == null) {
            return;
        }
        dirty(entity);
        body(entity, null);
        entity.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
        NoirmNetwork.sendToTrackingAndSelf(entity, new SusanooPackets.State(entity.getId(), 0, state.color, state.arms.ordinal(),
                broken ? 0 : 100, state.worn, false));
        if (entity.level() instanceof ServerLevel level) {
            for (int i = 1; i < state.stage && state.stage >= WHOLE; i++) { // so much of it comes down from high up
                Vfx.radial(level, Vfx.shard(state.color, 0.6f, 34), entity.position().add(0, i * SusanooShape.HEIGHT[state.stage] / 5, 0), broken ? 26 : 10, broken ? 0.7 : 0.25);
            }
            Vfx.radial(level, Vfx.shard(state.color, 0.35f, 24), entity.position().add(0, 1.8, 0), broken ? 40 : 12, broken ? 0.45 : 0.12);
            Vfx.burst(level, Vfx.glow(state.color, 0x000000, 0.5f, 0.1f, 18), entity.position().add(0, 1.5, 0), 14, 0.9, 0.04);
        }
        MangekyoAbilities.sound(entity, broken ? NoirmSounds.SUSANOO_BREAK.get() : NoirmSounds.EYE_CLOSE.get(), 1.6f, broken ? 1f : 0.6f);
    }

    /** Pulled in close, it is armour on the user's own body (Madara wore his so): their own blows again, half the drain. */
    public static void wear(LivingEntity entity, boolean close) {
        State state = ACTIVE.get(entity);
        if (state == null || state.stage < WARRIOR || state.worn == close) {
            return;
        }
        state.worn = close;
        state.built = Math.min(state.built, WARRIOR); // its legs form anew when it is let out
        state.held = null;
        state.move = SusanooMove.NONE;
        body(entity, state);
        send(entity, state);
        MangekyoAbilities.sound(entity, NoirmSounds.SUSANOO_GROW.get(), 1.2f, close ? 1.3f : 1f);
        MangekyoAbilities.message(entity, Component.translatable(close ? "message.noirm.susanoo.worn" : "message.noirm.susanoo.stage." + state.stage));
    }

    /** The rim of the wheel that changes its weapon ({@code wheel.noirm.second.arms}). */
    public static final String CHANGE = "arms";

    /** Eternal eyes hold two patterns: the giant lays one's weapon down and draws the other's. */
    public static boolean change(LivingEntity entity) {
        State state = ACTIVE.get(entity);
        if (state == null || state.other == null || state.stage < WARRIOR || state.move == SusanooMove.LOCK) {
            return false;
        }
        SusanooArms drawn = state.other;
        state.other = state.arms;
        state.arms = drawn;
        state.move = SusanooMove.NONE;
        send(entity, state);
        MangekyoAbilities.sound(entity, NoirmSounds.SUSANOO_GROW.get(), 1.2f, 1.4f);
        MangekyoAbilities.message(entity, Component.translatable("message.noirm.susanoo.arms", Component.translatable("susanoo.noirm.arms." + drawn.key())));
        return true;
    }

    /** What it makes of its user's body now: how high they hang, how they walk, whether they fly ({@code null}: nothing any more). */
    private static void body(LivingEntity entity, State state) {
        boolean whole = state != null && !state.worn && state.stage >= WHOLE;
        SusanooBody.lift(entity, whole ? SusanooShape.heart(state.built) : 0f);
        SusanooBody.stride(entity, whole && state.built >= state.stage - 0.5f ? state.stage : 0);
        SusanooBody.wings(entity, whole && state.built >= COLOSSUS - 0.1f);
        if (whole && entity.isPassenger()) {
            entity.stopRiding();
        }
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
        if (entity.isShiftKeyDown() && entity instanceof Player && state.stage < WHOLE && state.held == null && state.move == SusanooMove.NONE) {
            return false; // crouched inside it, their own hands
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
            move = state.stage >= WARRIOR ? SusanooMove.SLAM : SusanooMove.BACKHAND;
        } else {
            state.left = !state.left;
            boolean blade = state.stage >= WARRIOR && state.arms != SusanooArms.BOW;
            move = blade ? (state.left ? SusanooMove.SLASH_R : SusanooMove.SLASH_L) : (state.left ? SusanooMove.PUNCH_R : SusanooMove.PUNCH_L);
        }
        begin(entity, state, move);
        return true;
    }

    /** The weapon's own art (stage 3 and up). */
    public static boolean art(LivingEntity entity) {
        State state = ACTIVE.get(entity);
        if (state == null || state.stage < WARRIOR || state.worn) {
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
            FallingStar.meet(entity, look, reach(state, move) * 1.4, damage * 2f); // what falls out of the sky can be struck there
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
                target.setDeltaMovement(look.scale(2.1 * SusanooShape.FORCE[state.stage]).add(0, 0.25, 0));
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
                shoot(entity, state, level, ShotKind.WAVE, move, new Vec3(flat.x, Mth.clamp(look.y, -0.3, 0.3), flat.z).normalize(),
                        state.stage >= COLOSSUS ? 2.4f : 1.5f, 26, damage, 3f, 0);
                return sweep(entity, state, SusanooMove.SLASH_R) + 1;
            }
            case VOLLEY -> {
                double far = 28 * Math.sqrt(SusanooShape.REACH[state.stage]);
                List<LivingEntity> targets = level.getEntitiesOfClass(LivingEntity.class, entity.getBoundingBox().inflate(far, 10, far),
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
                    float big = SusanooShape.SCALE[state.stage] / SusanooShape.SCALE[WARRIOR];
                    Vec3 at = ground(level, entity.position().add(flat.scale(reach(state, move) * 0.62)), entity.getY());
                    Vfx.shockwave(level, at, palette, 5f * big);
                    Vfx.quake(level, at, 0.8f, 22);
                    Vfx.burst(level, Vfx.smoke(0x5A5048, 0.9f, 26), at, 22, 1.6, 0.06);
                    MangekyoAbilities.sound(entity, SoundEvents.GENERIC_EXPLODE, 0.9f, 0.6f);
                    breakGround(level, state.stage, at, 2.6f * big, state.stage >= WHOLE ? 30f : 22f);
                } else {
                    if (move == SusanooMove.SLASH_R || move == SusanooMove.SLASH_L) {
                        cutLand(entity, state, level, move);
                    }
                    if (state.stage < WHOLE) { // larger ones leave a burning arc of their own (client/giant/BlowTrail)
                        Vfx.cone(level, entity.position().add(0, 1.8, 0), flat, reach(state, move), palette, 1.2f);
                    }
                    Vfx.quake(level, entity.position(), 0.25f, 12);
                }
                return hits;
            }
        }
    }

    /** From the whole body on, the blade doesn't stop at whoever it hits: it leaves its arc in the ground. */
    private static void cutLand(LivingEntity entity, State state, ServerLevel level, SusanooMove move) {
        if (state.stage < WHOLE || !breaks(state.stage)) {
            return;
        }
        boolean colossus = state.stage >= COLOSSUS;
        double far = reach(state, move) * 0.82;
        int cuts = colossus ? 9 : 5;
        for (int i = 0; i < cuts; i++) {
            Vec3 dir = flat(entity).yRot((float) Math.toRadians((i / (cuts - 1f) - 0.5f) * move.arc * 1.5f));
            Vec3 at = ground(level, entity.position().add(dir.scale(far)), entity.getY());
            if (Math.abs(at.y - entity.getY()) > (colossus ? 9 : 5)) {
                continue; // over a cliff's edge or high in a wall: the blade isn't there
            }
            breakGround(level, state.stage, at, (colossus ? 2.5f : 1.5f) * (1f - 0.4f * Math.abs(i / (cuts - 1f) - 0.5f) * 2f), 30f);
            Destruction.trample(level, at, colossus ? 4f : 2.5f, colossus ? 12f : 7f);
            if (i % 2 == 0) {
                Vfx.burst(level, Vfx.smoke(0x5A5048, 1.1f, 24), at.add(0, 0.6, 0), 6, 1.2, 0.08);
            }
        }
    }

    /** The ground under {@code at}, looked for from a little over {@code y} down. */
    private static Vec3 ground(ServerLevel level, Vec3 at, double y) {
        HitResult down = level.clip(new ClipContext(new Vec3(at.x, y + 6, at.z), new Vec3(at.x, y - 12, at.z), ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, null));
        return down.getType() == HitResult.Type.MISS ? new Vec3(at.x, y, at.z) : down.getLocation();
    }

    private static double reach(State state, SusanooMove move) {
        return move.reach * SusanooShape.REACH[state.stage];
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
        State state = ACTIVE.get(entity);
        double reach = state == null ? move.reach : reach(state, move), near = 2.2 * (state == null ? 1 : SusanooShape.REACH[state.stage]);
        return entity.level().getEntitiesOfClass(LivingEntity.class, entity.getBoundingBox().inflate(reach, 5, reach), e -> {
            if (!JutsuEffects.isTarget(entity, e) || !e.isAlive() || e.distanceTo(entity) > reach + e.getBbWidth() / 2) {
                return false;
            }
            Vec3 to = new Vec3(e.getX() - entity.getX(), 0, e.getZ() - entity.getZ());
            return to.lengthSqr() < near || flat.dot(to.normalize()) >= cos;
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

    /** Where its fist is, from its foot, by stage. */
    private static final double[] HOLD_FAR = {0, 0, 3.6, 4.6, 6.6, 10.5}, HOLD_HIGH = {0, 0, 2, 3, 10, 17};

    /** Someone in its fist: held out in front, squeezed, thrown on the next press. */
    private static void hold(LivingEntity entity, State state) {
        LivingEntity target = state.held;
        if (!target.isAlive() || target.level() != entity.level() || ++state.heldTicks > HOLD_TICKS || target.distanceTo(entity) > 14 * SusanooShape.REACH[state.stage]) {
            state.held = null;
            return;
        }
        Vec3 at = entity.position().add(flat(entity).scale(HOLD_FAR[state.stage])).add(0, HOLD_HIGH[state.stage], 0);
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
        State state = ACTIVE.get(entity);
        int stage = state == null ? WARRIOR : state.stage;
        float big = SusanooShape.SCALE[stage] / SusanooShape.SCALE[WARRIOR];
        return entity.position().add(0, stage >= WHOLE ? SusanooShape.HEART[stage] + 1.5 : 3.4, 0).add(flat.scale(1.8 * big)).add(new Vec3(-flat.z, 0, flat.x).scale(side * big));
    }

    private static void shoot(LivingEntity entity, State state, ServerLevel level, ShotKind kind, SusanooMove move, Vec3 dir, float speed,
                              double range, float damage, float radius, float side) {
        float big = SusanooShape.SCALE[state.stage] / SusanooShape.SCALE[WARRIOR];
        radius *= big;
        range *= Math.sqrt(big);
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
        boolean digs = kind == ShotKind.WAVE && state.stage >= WHOLE && breaks(state.stage); // a wave this big goes through the hill
        double distance = digs || wall.getType() == HitResult.Type.MISS ? range : wall.getLocation().distanceTo(from);
        int life = Math.max(1, Mth.ceil(distance / speed));
        Vec3 step = dir.scale(speed);
        Shot shot = new Shot(entity, level, kind, move, from, step, life, damage, radius, state.color);
        shot.stage = state.stage;
        shot.digs = digs ? 1.5f * big : 0;
        SHOTS.add(shot);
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
        if (shot.digs > 0) { // its furrow in the ground, and a way through whatever stands there
            Vec3 at = ground(shot.level, next, next.y - 4);
            if (next.y - at.y < 5 + shot.radius) {
                breakGround(shot.level, shot.stage, at, shot.digs, 30f);
            }
            breakGround(shot.level, shot.stage, next, shot.digs, 30f);
            Destruction.trample(shot.level, next.add(0, -shot.radius, 0), shot.radius, shot.radius * 2);
        }
        if (--shot.life > 0) {
            return false;
        }
        Vfx.Palette palette = palette(shot.color);
        if (shot.kind == ShotKind.ARROW || shot.kind == ShotKind.BEADS) {
            Vfx.explosion(shot.level, shot.at, palette, 2.6f * shot.radius / (shot.kind == ShotKind.ARROW ? 1f : 1.5f));
            Vfx.quake(shot.level, shot.at, 0.6f, 24);
            shot.level.playSound(null, shot.at.x, shot.at.y, shot.at.z, SoundEvents.GENERIC_EXPLODE, net.minecraft.sounds.SoundSource.PLAYERS, 1.4f, 0.8f);
            for (LivingEntity target : shot.level.getEntitiesOfClass(LivingEntity.class, new AABB(shot.at, shot.at).inflate(1.7 + shot.radius),
                    e -> JutsuEffects.isTarget(shot.owner, e) && e.isAlive() && !shot.struck.contains(e.getId()))) {
                JutsuEffects.hit(shot.owner, target, shot.damage * 0.5f, 1.2f, 20, 0, target.position().subtract(shot.at));
            }
            breakGround(shot.level, shot.stage, shot.at, shot.radius * (shot.kind == ShotKind.ARROW ? 2f : 1.3f), 20f);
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

    /** Does a giant of {@code stage} leave marks on the world ({@code eyes.susanooBreaks})? */
    private static boolean breaks(int stage) {
        return switch (NoirmConfig.SUSANOO_BREAKS.get()) {
            case "never" -> false;
            case "always" -> true;
            default -> stage >= WHOLE;
        };
    }

    private static void breakGround(ServerLevel level, int stage, Vec3 at, float radius, float power) {
        if (breaks(stage) && Destruction.enabled(level)) {
            if (stage >= COLOSSUS) { // the greatest of them open the land itself
                Destruction.great(level, at, radius, power);
            } else {
                Destruction.crater(level, at, radius, power);
            }
        }
        Regent.landed(level, at, radius); // (it may have been one of the stones on the ash field)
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
        int grow = SusanooShape.FORM[state.stage] / (eternal || bond ? 2 : 1);
        state.built = SusanooShape.build(state.built, state.worn ? WARRIOR : state.stage, eternal || bond ? 1.4f : 1f);
        if (state.stage >= WARRIOR && state.stage < state.limit && !state.worn && state.ticks >= grow) {
            burstOut(entity, state.stage + 1);
        }
        if (state.stage < state.limit && !state.worn && state.ticks >= grow && !SusanooRoom.fits(entity, state.stage + 1)) {
            state.ticks = grow - 10; // it waits for the sky
            if (!state.told) {
                state.told = true;
                MangekyoAbilities.message(entity, Component.translatable("message.noirm.susanoo.no_room"));
            }
        } else if (state.stage < state.limit && !state.worn && state.ticks >= grow) {
            state.ticks = 0;
            state.told = false;
            state.stage++;
            if (state.stage == WHOLE) {
                entity.removeEffect(MobEffects.MOVEMENT_SLOWDOWN);
            }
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
        body(entity, state);
        float drain = (DRAIN_PER_SECOND[state.stage] + (state.stage >= COLOSSUS && SusanooBody.isFlying(entity) ? FLIGHT_DRAIN : 0)) * (eternal ? ETERNAL_DRAIN : 1f) * (state.worn ? WORN_DRAIN : 1f) * (bond ? TomoeTree.BOND_DRAIN : 1f) / 20f;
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
                state.built = Math.min(state.built, state.stage);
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
        if (state.stage == WARRIOR && !state.worn && entity.tickCount % 20 == 0) { // on legs of its own it strides instead
            entity.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 30, 0, false, false));
        }
        tickMove(entity, state);
        tread(entity, state);
        if (entity.tickCount % 3 == 0 && entity.level() instanceof ServerLevel level) {
            // the chakra it burns off, climbing from its foot
            float wide = state.worn ? 0.7f : 0.9f + state.stage * 0.55f;
            Vfx.aura(level, entity.position(), wide, state.worn ? 1.6f : 1.2f + state.stage, palette(state.color), 2);
        }
    }

    /** What grows legs doesn't wait for a roof: it stands up through it (a house's, not a mountain's). */
    private static void burstOut(LivingEntity entity, int stage) {
        if (!(entity.level() instanceof ServerLevel level) || !breaks(stage) || SusanooRoom.fits(entity, stage)) {
            return;
        }
        int sky = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(entity.getX()), Mth.floor(entity.getZ()));
        if (sky - entity.getY() < 14) {
            Destruction.crush(level, entity.position(), stage >= COLOSSUS ? 4f : 3f, 2.2f, (float) (sky - entity.getY()) + 1, 30f);
        }
    }

    /** The weight of it on the land: trees go down before the whole body, and every step is felt. */
    private static void tread(LivingEntity entity, State state) {
        if (state.stage < WHOLE || state.worn || !(entity.level() instanceof ServerLevel level)) {
            state.last = null;
            return;
        }
        Vec3 now = entity.position();
        double moved = state.last == null ? 1 : now.subtract(state.last).multiply(1, 0, 1).length();
        boolean still = state.last != null && moved < 0.05;
        if (still && entity.tickCount % 8 != 0) {
            return;
        }
        if (still || entity.tickCount % 3 == 0 || state.last == null) {
            Vec3 ahead = (still ? flat(entity) : state.last == null ? Vec3.ZERO : now.subtract(state.last).multiply(1, 0, 1).normalize()).scale(1.5);
            if (breaks(state.stage)) {
                boolean colossus = state.stage >= COLOSSUS;
                Destruction.trample(level, now.add(ahead).add(0, 0.5, 0), colossus ? 5f : 3.2f, SusanooShape.HEIGHT[state.stage] * 0.9f);
                if (!entity.isShiftKeyDown()) { // it wades through houses, unless it treads with care
                    Destruction.crush(level, now.add(ahead), colossus ? 3.4f : 2.1f, SusanooBody.STEP[state.stage], SusanooShape.HEIGHT[state.stage] * 0.8f, 30f);
                }
            }
        }
        state.last = now;
        state.walked += entity.onGround() ? moved : 0;
        float step = 3.5f * SusanooShape.SCALE[state.stage]; // half the client's stride (client/giant/GiantPose)
        if (state.walked >= step) {
            state.walked = 0;
            Vec3 foot = now.add(flat(entity).yRot(entity.tickCount % 2 == 0 ? 1.2f : -1.2f).scale(SusanooShape.SCALE[state.stage]));
            Vfx.quake(level, foot, state.stage >= COLOSSUS ? 0.34f : 0.2f, 9);
            Vfx.burst(level, Vfx.smoke(0x5A5048, 0.9f, 22), foot, 5, 0.9, 0.05);
            level.playSound(null, foot.x, foot.y, foot.z, SoundEvents.RAVAGER_STEP, net.minecraft.sounds.SoundSource.PLAYERS, 1.6f, state.stage >= COLOSSUS ? 0.45f : 0.6f);
        }
    }

    // ---------------------------------------------------------------- coming down

    @SubscribeEvent
    public static void fall(net.minecraftforge.event.entity.living.LivingFallEvent event) {
        if (!event.getEntity().level().isClientSide() && shock(event.getEntity(), event.getDistance()) >= 0) {
            event.setCanceled(true); // the giant takes it
        }
    }

    /** Whoever may fly falls by another road ({@code Player.causeFallDamage}). */
    @SubscribeEvent
    public static void flyerFell(net.minecraftforge.event.entity.player.PlayerFlyableFallEvent event) {
        if (!event.getEntity().level().isClientSide()) {
            shock(event.getEntity(), event.getDistance());
        }
    }

    /** From the warrior on, {@code entity} comes down like what it is. Returns how many it threw over; -1 without such a giant. */
    public static int shock(LivingEntity entity, float fallen) {
        State state = ACTIVE.get(entity);
        if (state == null || state.stage < WARRIOR || state.worn || !(entity.level() instanceof ServerLevel level)) {
            return -1;
        }
        long now = level.getGameTime();
        if (fallen < SHOCK_FROM[state.stage] || now < state.shockAt) {
            return 0;
        }
        state.shockAt = now + SHOCK_REST;
        float far = Math.min(fallen, 24f), radius = SHOCK_RADIUS[state.stage] + far * 0.2f;
        float damage = (SHOCK_DAMAGE[state.stage] + far * 0.6f) * power(entity, state);
        int hit = 0;
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, new AABB(entity.position(), entity.position()).inflate(radius, 3.5, radius),
                e -> JutsuEffects.isTarget(entity, e) && e.isAlive() && e.distanceTo(entity) <= radius)) {
            float share = 1f - 0.6f * target.distanceTo(entity) / radius;
            JutsuEffects.hit(entity, target, damage * share, 1.1f * share, 34f * share, 0, target.position().subtract(entity.position()));
            target.setDeltaMovement(target.getDeltaMovement().add(0, 0.34 + 0.3 * share, 0));
            target.hurtMarked = true;
            hit++;
            if (!target.isAlive()) {
                addXp(entity, XP_KILL);
            }
        }
        Vfx.Palette palette = palette(state.color);
        Vec3 at = entity.position();
        Vfx.shockwave(level, at, palette, radius);
        Vfx.quake(level, at, Math.min(1.2f, 0.25f * (state.stage - 1) + far * 0.03f), 16 + state.stage * 2);
        Vfx.radial(level, Vfx.smoke(0x5A5048, 0.7f + 0.2f * state.stage, 26), at.add(0, 0.3, 0), 14 + state.stage * 5, 0.16 + 0.05 * state.stage);
        MangekyoAbilities.sound(entity, SoundEvents.GENERIC_EXPLODE, 0.7f, 0.75f - 0.08f * state.stage);
        if (state.stage >= WHOLE || far > 6) {
            breakGround(level, state.stage, at, state.stage >= COLOSSUS ? 4.2f : state.stage >= WHOLE ? 2.6f : 1.8f, 22f);
        }
        return hit;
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
            share *= state.arms.mirror() && state.stage >= WARRIOR ? 0f : GUARD;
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
        state.built = Math.min(state.built, state.stage);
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
        // raised without sight it pays in chakra, not in strength
        return state.power * (blindly(entity) ? com.noirm.heart.Heart.power(entity) : Mangekyo.powerScale(entity)) * SusanooShape.FORCE[state.stage];
    }

    private static Vec3 flat(LivingEntity entity) {
        Vec3 look = entity.getViewVector(1f);
        Vec3 flat = new Vec3(look.x, 0, look.z);
        return flat.lengthSqr() < 1e-4 ? Vec3.directionFromRotation(0, entity.getYRot()) : flat.normalize();
    }

    private static boolean pay(LivingEntity entity, float chakra) {
        if (entity instanceof Player player) {
            boolean paid = player.getAbilities().instabuild || ShinobiCapability.get(player).map(d ->
                    d.tryConsumeChakra(blindly(d.eyes()) ? chakra * BLIND_COST : chakra)).orElse(false);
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
        body(event.getEntity(), null);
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

    /** Eternal eyes keep the weapon of the eyes they took in (null: they never took any, or it is the same one). */
    private static SusanooArms otherArmsOf(LivingEntity entity) {
        int donor = entity instanceof Player player ? ShinobiCapability.get(player).map(d -> d.eyes().isEternal() ? d.eyes().donorPattern() : -1).orElse(-1)
                : entity instanceof SparringNinja ninja && Mangekyo.isEternal(ninja) ? Mangekyo.lookDonor(ninja.mangekyoLook()) : -1;
        SusanooArms arms = donor < 0 ? null : MangekyoPattern.of(donor).arms();
        return arms == arms(entity) ? null : arms;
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
