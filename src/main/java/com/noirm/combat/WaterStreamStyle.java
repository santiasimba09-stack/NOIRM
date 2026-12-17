package com.noirm.combat;

import com.noirm.Noirm;
import com.noirm.master.Apprentices;
import com.noirm.master.MasterPerks;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

/**
 * Silver Fang's Water Stream Rock Smashing Fist (docs/COMBAT_DESIGN.md "Water Stream"), the second of the five flow
 * styles. Open hands that turn a blow aside like water round a rock, then a flood of palms:
 * <ul>
 *   <li><b>Redirect</b>: every parry. The attacker stumbles on past, you turn side-on into <b>Eddy</b>, and the counter
 *       stance answers at once with the Redirect Palm (identity {@code guard.type: counter}). Guarding in Still Water
 *       widens the window {@value #ARMED_PARRY_BONUS} ticks; perception widens it more (up to
 *       {@value #PERCEPTION_PARRY_MAX}). A <b>perfect</b> Redirect (the blow lands within {@value #PERFECT_TICKS}
 *       ticks of the guard going up, or a just-frame parry) also turns an NPC's back to you and rocks its balance.</li>
 *   <li><b>Flow</b> (0-100): +{@value #FLOW_REDIRECT} per Redirect (+{@value #FLOW_ARMED} from Still Water,
 *       +{@value #FLOW_PERFECT} if perfect), +{@value #FLOW_SLIP} when a jab slides off the Stone, +{@value #FLOW_STILL}
 *       a second standing still and ready in Still Water within {@value #STILL_WINDOW_TICKS} ticks of a blow traded with a real opponent. Rock Smash costs
 *       {@value #ROCK_SMASH_COST}. At 100, with Silver Fang's third lesson, the next finisher is the Rock Smashing Fist
 *       itself: twelve palms, and the last breaks any guard, breaks their balance outright and carries them about 14
 *       blocks (or slams them into the wall in the way). The bar empties.</li>
 *   <li><b>Many palms</b>: Flowing Palms (5), Rock Smash (12) and the ultimate (12) hit once per beat of their active
 *       frames ({@link MoveFlow#palms()}, CombatSystem.palmBeat). Outside the fight they are one blow: a weapon's bonus
 *       is shared over the palms, and wear, enchantments, training and Garou's Hunger count the first palm only.</li>
 *   <li><b>Stone in the Stream</b> (Silver Fang's first lesson): while the palm is laid ({@value #STONE_TICKS} ticks,
 *       the move's length; another move, a guard or a dodge lifts it) the next jab you face slides off it and misses:
 *       no parry, no counter, a little Flow; then it rests {@value #STONE_REST_TICKS} ticks. A flood that touches no one gives its Flow back.</li>
 *   <li><b>Projectiles</b>: a guard raised in the window turns an arrow, a trident or a thrown weapon back at its
 *       thrower; a later guard sends it glancing aside. Other projectiles (jutsu, fireballs) are not turned.</li>
 * </ul>
 */
public final class WaterStreamStyle {
    public static final ResourceLocation STYLE = Noirm.id("water_stream");
    /** Silver-blue: the trail, the Redirect, the full bar. */
    public static final Vfx.Palette PALETTE = new Vfx.Palette(0xFFFFFF, 0x9FC8E8, 0x1A3A5A, 0xE8F6FF);

    public static final String STILL = "still", STREAM = "stream", TORRENT = "torrent", EDDY = "eddy";
    public static final ResourceLocation RIPPLE_PALM = move("ripple_palm"), STONE = move("stone_in_stream"),
            RIVER_TURN = move("river_turn"), TORRENT_PALM = move("torrent_palm"), ROCK_SMASH = move("rock_smash"),
            CRASHING_CURRENT = move("crashing_current"), ULTIMATE = move("rock_smashing_fist"), COUNTER = move("redirect_palm");

    /** Silver Fang's three lessons (masters/silver_fang.json), in order. */
    public static final String PERK_STONE = "water_stream_stone", PERK_ROCK_SMASH = "water_stream_rock_smash",
            PERK_ULTIMATE = "water_stream_ultimate";
    /** The drill events his lessons count ({@link Apprentices#progress}). */
    public static final String EVENT_REDIRECT = "redirect", EVENT_PERFECT = "redirect_perfect", EVENT_STILL = "still_water";

    public static final float FLOW_MAX = 100f, FLOW_REDIRECT = 20f, FLOW_ARMED = 10f, FLOW_PERFECT = 10f, FLOW_STILL = 3f;
    /** A projectile turned back is half a Redirect; a jab slid off the Stone the same. */
    public static final float FLOW_PROJECTILE = 10f, FLOW_SLIP = 10f;
    /** A mob's own melee (no NOIRM move) up to this attack damage is a light blow the Stone can take (a zombie: 3). */
    public static final float OWN_MELEE_LIGHT = 6f;
    /**
     * A lesser turn (a parried shot, an arrow sent back, a late guard's glance) pays Flow, and a drill count, at most once
     * this often (ticks): a hail of snowballs or a multishot volley isn't a lesson each.
     */
    public static final int SHOT_FLOW_TICKS = 20;
    public static final float ROCK_SMASH_COST = 50f;
    /** A blow that lands within this many ticks of the guard going up is a perfect Redirect (one more against a slowed attacker). */
    public static final int PERFECT_TICKS = 2;
    /** Extra parry window when the guard goes up in Still Water, and the most perception adds. */
    public static final int ARMED_PARRY_BONUS = 2, PERCEPTION_PARRY_MAX = 3;
    /**
     * The Redirect: the attacker stumbles on along their own line this fast, and this much to the side, so they end up
     * beside you (about a block), still inside the Redirect Palm's reach.
     */
    public static final double STUMBLE = 0.15, STUMBLE_SIDE = 0.4;
    /** A jab that slides off the Stone carries its thrower on a step this fast, off balance. */
    public static final double SLIP_STUMBLE = 0.3;
    /** A perfect Redirect rocks the attacker's balance this much and turns an NPC this far (degrees). */
    public static final float PERFECT_POSTURE = 20f, PERFECT_TURN = 150f;
    /** A blow that turns them (a perfect Redirect, River Turn) holds an NPC facing away this long (not one tick). */
    public static final int TURN_HOLD_TICKS = 12;
    /** River Turn spins an NPC it lands on this far (degrees), held for {@link #TURN_HOLD_TICKS}. */
    public static final float RIVER_TURN_DEGREES = 120f;
    /**
     * The Redirect Palm turns their own force back: its damage scales with the blow it turned, that blow's damage over
     * {@link #TURNED_FORCE_REF} (a plain jab's 3: a jab comes back as it was, Flowing Palms about 1.4x, a heavy kick the full
     * {@link #TURNED_FORCE_MAX}), kept between {@link #TURNED_FORCE_MIN} and {@link #TURNED_FORCE_MAX}.
     */
    public static final float TURNED_FORCE_REF = 3f, TURNED_FORCE_MIN = 1f, TURNED_FORCE_MAX = 1.75f;
    /** The share of a weapon's edge a Redirect turns back with the blow (the rest stays in the blade). */
    public static final float TURNED_EDGE_SHARE = 0.15f;
    /** Ticks after a Redirect in which a Redirect Palm still carries the turned force back. */
    public static final int TURNED_TICKS = 30;
    /**
     * A guard raised in Still Water but outside the parry window still turns part of the blow aside: only this share
     * of the guarded damage and posture reaches it, and the turn is a little Flow ({@link #FLOW_GLANCE}).
     */
    public static final float GUARD_GLANCE = 0.7f, FLOW_GLANCE = 3f;
    /** How long after a blow it took a Water Stream NPC stands its ground for the calm (then it fights on regardless). */
    public static final int NPC_CALM_TICKS = 50;
    public static final int STONE_TICKS = 10;
    /**
     * The tap lock: a guard up for no more than {@link #TAP_GUARD_TICKS} that parried nothing, dropped and raised again
     * within {@link #TAP_LOCK_TICKS}, has no parry window ({@link #tapLocked}).
     */
    public static final int TAP_GUARD_TICKS = 12, TAP_LOCK_TICKS = 15;
    /** What a shut window takes off the parry window: more than any window there is. */
    static final int TAP_LOCK_SHUT = 1000;
    /** While the Stone is laid, a faint ripple at his feet this often (ticks), this wide (blocks): the tell. */
    static final int STONE_RIPPLE_TICKS = 5;
    static final float STONE_RIPPLE_RADIUS = 0.9f;
    /** After a jab slips off the Stone, the palm can't be laid again for this long (no wall of Stones against jabs). */
    public static final int STONE_REST_TICKS = 60;
    /** Standing still means not having moved a hundredth of a block for this many ticks (players and NPCs alike). */
    public static final int STILL_TICKS = 10;
    /** The last palm of a flood (Rock Smash, the ultimate) lands this many palms' damage: the blow that matters. */
    public static final float LAST_PALM_DAMAGE = 2.5f;
    /** Moves thrown from Eddy (and the counter) hit this much harder: the attacker's back is half turned. */
    public static final float EDDY_DAMAGE = 1.10f;
    /** A projectile that glances off a late guard keeps this share of its speed. */
    public static final double PROJECTILE_GLANCE = 0.45;
    /**
     * The ultimate's last palm: horizontal speed and lift (about 14 blocks through the air, less by the target's
     * knockback resistance) and the posture it deals (a sure break).
     */
    public static final double ULTIMATE_PUSH = 1.8, ULTIMATE_LIFT = 0.4;
    public static final float ULTIMATE_POSTURE = 1000f;
    /** The last palm holds the world this long, and slams a target that meets a wall for this many palms' damage. */
    public static final int ULTIMATE_HITSTOP = 5;
    public static final float ULTIMATE_SPLAT_PALMS = 3f;
    /**
     * After the last palm's hitstop the flood carries them this many ticks: a wall they meet on the way is a slam (the
     * palm's damage times {@link #ULTIMATE_SPLAT_PALMS}), not a soft stop.
     */
    public static final int LAUNCH_TICKS = 24;
    /** Still Water fills the bar only this soon after a blow traded with someone who fights back (not a dummy). */
    public static final long STILL_WINDOW_TICKS = 60L;
    /** A fight with this much Flow in the bar lasts this long after the last blow (the bar isn't lost to a short pause). */
    public static final float FLOW_KEEP = 50f;
    public static final long FLOW_KEEP_TICKS = 600L;

    private WaterStreamStyle() {}

    static ResourceLocation move(String name) {
        return Noirm.id("water_stream/" + name);
    }

    /** Water Stream's part of a fight. */
    public static final class Fight {
        float flow;
        long stoneUntil;
        /** Third presses a ninja held back from the Stone because no jab was coming (see {@link #ninjaPress}). */
        int stonesWithheld;
        /** The guard as last seen (for the tap lock): up?, when it came up and went down, whether it parried. */
        boolean guardSeen, guardParried, lastGuardTap;
        long guardSeenStart = -1, guardDownAt = -1;
        /** This guard's parry window is shut: it was raised straight after a quick guard that parried nothing. */
        boolean tapLocked;
        boolean fullAnnounced;
        /** The ultimate's last palm in flight, one per target it struck (its arc can catch two). */
        final List<Launch> launches = new ArrayList<>();
        /** Flow a flood paid when it started, given back if it ends having touched no one; and which flood. */
        float paid;
        ResourceLocation paidFor;
        /** After a slip, no Stone until then. */
        long stoneRestUntil;
        /** Where the fighter last stood, and since when (stillness, read from position, not the stale motion). */
        double stillX, stillZ;
        long stillSince;
        /**
         * The force of the blow the last Redirect turned (0: nothing turned), and when: the next Redirect Palm thrown
         * within {@link WaterStreamStyle#TURNED_TICKS} sends it back, once ({@code turnedFor}: that palm's throw, -1 until it's thrown).
         */
        float turnedForce;
        long turnedAt;
        int turnedFor = -1;
        /** When a lesser turn (a shot, an arrow sent back, a glance) last paid (see {@link WaterStreamStyle#lesserTurnPays}). */
        long shotFlowAt = Long.MIN_VALUE / 2;
        /** The exchange (its last blow's tick) whose calm second an NPC has already taken: it holds still once each. */
        long calmTaken = Long.MIN_VALUE;

        public float flow() {
            return flow;
        }
    }

    /**
     * The ultimate's last palm in flight: {@code target} is held still until {@code release} (the hitstop), then thrown
     * at {@code velocity}; until {@code until} a wall it runs into slams it.
     */
    static final class Launch {
        final LivingEntity target;
        final Vec3 velocity;
        final long release, until;
        final float slamDamage;
        boolean thrown;

        Launch(LivingEntity target, Vec3 velocity, long release, float slamDamage) {
            this.target = target;
            this.velocity = velocity;
            this.release = release;
            this.until = release + LAUNCH_TICKS;
            this.slamDamage = slamDamage;
        }
    }

    /** Water Stream's hooks into the flow engine ({@link FlowSystem#HOOKS}). */
    public static final FlowHooks HOOKS = new FlowHooks() {
        @Override
        public float damageMultiplier(LivingEntity attacker, CombatState state, ResourceLocation moveId) {
            return WaterStreamStyle.damageMultiplier(attacker, state, moveId);
        }

        @Override
        public float damageMultiplier(LivingEntity attacker, CombatState state, ResourceLocation moveId, LivingEntity target) {
            return WaterStreamStyle.damageMultiplier(attacker, state, moveId) * lastPalmDamage(attacker, state, moveId);
        }

        @Override
        public ResourceLocation deckOverride(LivingEntity entity, CombatState state, FlowStyle.Position position, String slot) {
            return WaterStreamStyle.deckOverride(entity, state, position, slot);
        }

        @Override
        public ResourceLocation finisherOverride(LivingEntity entity, CombatState state, FlowStyle.Position position) {
            return WaterStreamStyle.finisherOverride(entity, state, position);
        }

        @Override
        public int trailColour(LivingEntity entity, CombatState state, ResourceLocation moveId, int base) {
            return ULTIMATE.equals(moveId) || flow(state) >= FLOW_MAX ? 0xFFFFFF : base;
        }

        @Override
        public int modeStage(CombatState state) {
            return flow(state) >= FLOW_MAX ? 1 : 0;
        }

        @Override
        public float resource(CombatState state) {
            return flow(state);
        }

        @Override
        public boolean keepFightAlive(CombatState state, long quiet, long now) {
            // like Garou's limits, the bar outlasts a sword drawn mid-fight: any style's hooks may keep the fight
            return flow(state) >= FLOW_KEEP && quiet <= FLOW_KEEP_TICKS;
        }

        @Override
        public int parryBonus(LivingEntity defender, Entity attacker) {
            return WaterStreamStyle.parryBonus(defender, attacker);
        }

        @Override
        public int perfectWindow(LivingEntity defender, LivingEntity attacker) {
            return PERFECT_TICKS + (Perception.slowFactor(defender, attacker) >= 1.5f ? 1 : 0);
        }

        @Override
        public void onParried(LivingEntity defender, CombatState state, LivingEntity attacker, CombatState attackerState, boolean perfect) {
            redirect(defender, state, attacker, attackerState, perfect);
        }

        @Override
        public void onShotParried(LivingEntity defender, CombatState state, Entity shooter) {
            if (!isWaterStream(defender)) {
                return;
            }
            Fight f = fight(state);
            seeGuard(defender, state, f);
            f.guardParried = true;
            if (lesserTurnPays(defender, f, shooter)) {
                addFlow(defender, f, FLOW_PROJECTILE); // a shot turned aside: a little Flow, nobody to answer
            }
        }

        @Override
        public void onPalm(LivingEntity attacker, CombatState state, ResourceLocation moveId, int beat) {
            WaterStreamStyle.palmGhosts(attacker, moveId, beat);
        }

        @Override
        public boolean slipReady(LivingEntity target, CombatState state) {
            return WaterStreamStyle.stoneLaid(target, state);
        }

        @Override
        public boolean slipsOff(LivingEntity target, CombatState state, LivingEntity attacker, CombatState attackerState) {
            return WaterStreamStyle.slipsOff(target, state, attacker, attackerState);
        }

        @Override
        public void onBlowParried(LivingEntity attacker, CombatState state, LivingEntity defender) {
            WaterStreamStyle.floodParried(attacker, state);
        }

        @Override
        public float guardGlance(LivingEntity defender, CombatState state, LivingEntity attacker) {
            return WaterStreamStyle.guardGlance(defender, state, attacker);
        }

        @Override
        public void onMoveStart(LivingEntity entity, CombatState state, ResourceLocation id, MoveFlow flow) {
            WaterStreamStyle.onMoveStart(entity, state, id);
        }

        @Override
        public void onHitLanded(LivingEntity attacker, CombatState state, LivingEntity target, ResourceLocation moveId, boolean guarded) {
            WaterStreamStyle.onHitLanded(attacker, state, target, moveId, guarded);
        }

        @Override
        public void everyTick(LivingEntity entity, CombatState state, long now) {
            WaterStreamStyle.everyTick(entity, state, now);
        }

        @Override
        public boolean copyable(ResourceLocation moveId) {
            return !flowOnly(moveId);
        }

        @Override
        public boolean breaksGuard(LivingEntity attacker, CombatState state, ResourceLocation moveId) {
            return isWaterStream(attacker) && ULTIMATE.equals(moveId) && lastPalm(attacker, state, moveId);
        }

        @Override
        public void afterHit(LivingEntity attacker, CombatState state, LivingEntity target, CombatState targetState,
                             ResourceLocation moveId, boolean guarded, float damage) {
            if (isWaterStream(attacker) && ULTIMATE.equals(moveId) && lastPalm(attacker, state, moveId)) {
                ultimateLastPalm(attacker, state, target, targetState, damage);
            } else if (isWaterStream(attacker) && ROCK_SMASH.equals(moveId) && lastPalm(attacker, state, moveId) && !guarded) {
                lastPalmWeight(attacker, state, target, targetState, 3, false);
            }
        }
    };

    /**
     * Whether the move {@code state} is throwing is on its last palm (true for a one-palm move). Read through the same
     * flow the engine plays ({@link FlowSystem#flowFor}), as {@link #lastPalmDamage} does, so the two always agree.
     */
    static boolean lastPalm(LivingEntity attacker, CombatState state, ResourceLocation moveId) {
        CombatMove move = state.move != null && moveId.equals(state.moveId) ? state.move : CombatData.move(moveId);
        return state.onLastPalm(move == null ? null : FlowSystem.flowFor(attacker, state, moveId, move));
    }

    /**
     * Moves only Water Stream throws: Rock Smash and the Rock Smashing Fist need the Flow bar, and the Stone is a lesson,
     * not a blow, so another style (Garou's Mimic, his Eat It riposte) can't learn or copy them.
     */
    public static boolean flowOnly(ResourceLocation id) {
        return ROCK_SMASH.equals(id) || ULTIMATE.equals(id) || STONE.equals(id);
    }

    public static boolean isWaterStream(LivingEntity entity) {
        return STYLE.equals(CombatSystem.styleFor(entity));
    }

    /** Water Stream's part of this fight, made on first use. */
    public static Fight fight(CombatState state) {
        return state.fight().styleState(Fight.class, Fight::new);
    }

    /** A ninja's third press, held back from the Stone by {@link #ninjaPress}, went through as the plain palm. */
    public static void stoneWithheld(LivingEntity ninja) {
        CombatState state = CombatStates.getIfPresent(ninja);
        if (state != null && isWaterStream(ninja)) {
            fight(state).stonesWithheld++;
        }
    }

    /** How many times a ninja's third press went through as the plain palm because no jab was coming. */
    public static int stonesWithheld(CombatState state) {
        Fight f = state == null || state.fight == null ? null : state.fight.styleStateIfPresent(Fight.class);
        return f == null ? 0 : f.stonesWithheld;
    }

    /** The Flow in the bar (0 with no fight). */
    public static float flow(CombatState state) {
        Fight f = state == null || state.fight == null ? null : state.fight.styleStateIfPresent(Fight.class);
        return f == null ? 0f : f.flow;
    }

    /** Sets the bar (tests, {@code /noirm flow water}). */
    public static void setFlow(LivingEntity entity, float flow) {
        fight(CombatStates.get(entity)).flow = Mth.clamp(flow, 0f, FLOW_MAX);
    }

    /** A Silver Fang lesson: a player needs it; an NPC of the style (a master, a rival) has it. */
    public static boolean knows(LivingEntity entity, String perk) {
        return !(entity instanceof Player) || MasterPerks.has(entity, perk);
    }

    /** Whether the next finisher would be the Rock Smashing Fist: a full bar and the third lesson. */
    public static boolean ultimateReady(LivingEntity entity, CombatState state) {
        return flow(state) >= FLOW_MAX && knows(entity, PERK_ULTIMATE);
    }

    static void addFlow(LivingEntity entity, Fight f, float amount) {
        boolean wasFull = f.flow >= FLOW_MAX;
        f.flow = Math.min(FLOW_MAX, f.flow + amount);
        if (!wasFull && f.flow >= FLOW_MAX && !f.fullAnnounced) {
            f.fullAnnounced = true;
            if (entity instanceof Player player) {
                String key = knows(entity, PERK_ULTIMATE) ? "message.noirm.water_stream.full_ultimate" : "message.noirm.water_stream.full";
                player.displayClientMessage(Component.translatable(key).withStyle(ChatFormatting.AQUA), true);
            }
            entity.level().playSound(null, entity.getX(), entity.getY(), entity.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME,
                    SoundSource.PLAYERS, 1.0f, 0.8f);
        }
        if (f.flow < FLOW_MAX) {
            f.fullAnnounced = false;
        }
    }

    // ---------------------------------------------------------------- numbers

    public static float damageMultiplier(LivingEntity attacker, CombatState state, ResourceLocation moveId) {
        if (!isWaterStream(attacker) || moveId == null) {
            return 1f;
        }
        if (COUNTER.equals(moveId)) {
            return EDDY_DAMAGE * turnedForce(attacker, state);
        }
        CombatMove move = CombatData.move(moveId);
        MoveFlow flow = move == null ? null : FlowSystem.flowFor(attacker, state, moveId, move);
        return flow != null && EDDY.equals(flow.from()) ? EDDY_DAMAGE : 1f;
    }

    /**
     * What a Redirect keeps of the blow it turned, before {@link #TURNED_FORCE_REF}: the blow's own shape (its damage,
     * every palm of a flood, Perception) whole, and only {@link #TURNED_EDGE_SHARE} of the weapon's edge on top, so a
     * blade adds a little to what comes back but never makes a jab into the full answer, and never makes it weaker.
     */
    public static float turnedForceOf(LivingEntity attacker, CombatState attackerState, LivingEntity defender) {
        boolean parried = attackerState != null && attackerState.parriedBlow >= 0f; // as thrown, not as staggered
        float edge = parried ? attackerState.parriedEdge : CombatSystem.weaponForce(attacker, attackerState, defender);
        float blow = parried ? attackerState.parriedBlow : CombatSystem.blowForce(attacker, attackerState, defender);
        return Math.max(0f, blow - edge) + edge * TURNED_EDGE_SHARE;
    }

    /**
     * What the Redirect Palm makes of the blow it turned (1 with nothing turned): their own force, sent back. It holds
     * for the Redirect Palm thrown within {@link #TURNED_TICKS} of the turn (and, before one is thrown, for the one
     * that would be), and that palm only.
     */
    public static float turnedForce(LivingEntity fighter, CombatState state) {
        Fight f = state == null || state.fight == null ? null : state.fight.styleStateIfPresent(Fight.class);
        if (f == null || f.turnedForce <= 0f) {
            return 1f;
        }
        boolean inCounter = COUNTER.equals(state.moveId) && state.phase != CombatPhase.IDLE;
        boolean waiting = !inCounter && f.turnedFor < 0 && fighter.level().getGameTime() - f.turnedAt <= TURNED_TICKS;
        boolean answering = f.turnedFor >= 0 && f.turnedFor == state.moveSerial && COUNTER.equals(state.moveId);
        if (!waiting && !answering) {
            return 1f;
        }
        return Mth.clamp(f.turnedForce / TURNED_FORCE_REF, TURNED_FORCE_MIN, TURNED_FORCE_MAX);
    }

    /** A flood's last palm lands {@link #LAST_PALM_DAMAGE} palms' damage; every other blow 1. */
    static float lastPalmDamage(LivingEntity attacker, CombatState state, ResourceLocation moveId) {
        if (!isWaterStream(attacker) || !(ROCK_SMASH.equals(moveId) || ULTIMATE.equals(moveId)) || state.move == null) {
            return 1f;
        }
        MoveFlow flow = FlowSystem.flowFor(attacker, state, moveId, state.move);
        return flow != null && flow.palms() > 1 && state.onLastPalm(flow) ? LAST_PALM_DAMAGE : 1f;
    }

    /** Extra parry-window ticks: guarding from Still Water, and perception against a slower attacker. */
    static int parryBonus(LivingEntity defender, Entity attacker) {
        if (!isWaterStream(defender)) {
            return 0;
        }
        CombatState state = CombatStates.getIfPresent(defender);
        if (state != null && state.guarding && tapLocked(defender, state)) {
            return -TAP_LOCK_SHUT; // a tapped guard: plain guard only, no parry and no Redirect (the glance still turns)
        }
        int bonus = state != null && armed(state) ? ARMED_PARRY_BONUS : 0;
        LivingEntity living = attacker instanceof LivingEntity l ? l
                : attacker instanceof Projectile p && p.getOwner() instanceof LivingEntity o ? o : null;
        if (living != null) {
            bonus += Math.min(PERCEPTION_PARRY_MAX, Math.round(3f * (Perception.slowFactor(defender, living) - 1f)));
        }
        return bonus;
    }

    /**
     * Whether this guard's parry window is shut by the tap lock: a guard raised within {@link #TAP_LOCK_TICKS} of
     * dropping one that was up no more than {@link #TAP_GUARD_TICKS} and parried nothing. Water Stream's window is the
     * widest there is, so tapping the guard twice a second would otherwise turn every blow and fill the bar; the calm
     * answer is a guard raised and held for the blow, not a flutter. Decided once per raise.
     */
    public static boolean tapLocked(LivingEntity defender, CombatState state) {
        Fight f = fight(state);
        seeGuard(defender, state, f);
        return state.guarding && f.tapLocked;
    }

    /** Follows the guard up and down (every tick, and whenever a parry asks): decides the tap lock as it rises. */
    static void seeGuard(LivingEntity entity, CombatState state, Fight f) {
        long now = entity.level().getGameTime();
        if (f.guardSeen && (!state.guarding || state.guardStartTick != f.guardSeenStart)) {
            // the guard we knew went down (or went down and up again between two looks)
            f.lastGuardTap = (state.guarding ? state.guardStartTick : now) - f.guardSeenStart <= TAP_GUARD_TICKS && !f.guardParried;
            f.guardDownAt = state.guarding ? state.guardStartTick : now;
            f.guardSeen = false;
        }
        if (state.guarding && !f.guardSeen) {
            f.guardSeen = true;
            f.guardSeenStart = state.guardStartTick;
            f.guardParried = false;
            f.tapLocked = f.lastGuardTap && f.guardDownAt >= 0 && state.guardStartTick - f.guardDownAt <= TAP_LOCK_TICKS;
            f.stoneUntil = 0; // a guard raised lifts the laid palm
        }
    }

    /** Whether the Stone is laid right now: the next jab {@code target} faces would slide off. */
    public static boolean stoneLaid(LivingEntity target, CombatState state) {
        Fight f = state == null || state.fight == null ? null : state.fight.styleStateIfPresent(Fight.class);
        return f != null && isWaterStream(target) && target.level().getGameTime() < f.stoneUntil;
    }

    /** Whether the Stone is resting after a slip ({@link #STONE_REST_TICKS}): it can't be laid again yet. */
    public static boolean stoneResting(LivingEntity entity, CombatState state) {
        Fight f = state == null || state.fight == null ? null : state.fight.styleStateIfPresent(Fight.class);
        return f != null && entity.level().getGameTime() < f.stoneRestUntil;
    }

    /** Standing in Still Water (or no position yet: the style starts there). */
    static boolean armed(CombatState state) {
        return state.flowPosition == null || STILL.equals(state.flowPosition);
    }

    // ---------------------------------------------------------------- routing

    /**
     * Rock Smash needs the second lesson and 50 Flow, and isn't thrown while the ultimate is ready (it would spend the
     * full bar); Stone in the Stream needs the first lesson. Without them: the plain palm.
     */
    public static ResourceLocation deckOverride(LivingEntity entity, CombatState state, FlowStyle.Position position, String slot) {
        FlowStyle flow = FlowSystem.flowOf(entity);
        ResourceLocation id = flow == null ? null : FlowSystem.deckMove(entity, flow, position, slot);
        if (ROCK_SMASH.equals(id) && (!(knows(entity, PERK_ROCK_SMASH) && flow(state) >= ROCK_SMASH_COST) || ultimateReady(entity, state))) {
            return TORRENT_PALM;
        }
        if (STONE.equals(id) && (!knows(entity, PERK_STONE) || stoneResting(entity, state))) {
            return RIPPLE_PALM; // no lesson, or the palm is resting after a slip: the plain palm, not a press that does nothing
        }
        return null;
    }

    /**
     * What a ninja really presses: a Stone in the Stream is laid only against a jab already winding up (a Stone laid at
     * random rests uselessly for {@link #STONE_REST_TICKS}); otherwise the third press becomes the plain palm.
     */
    public static AttackInput ninjaPress(LivingEntity ninja, LivingEntity target, AttackInput press) {
        if (press != AttackInput.THIRD || !isWaterStream(ninja)) {
            return press;
        }
        CombatState state = CombatStates.getIfPresent(ninja);
        if (state == null) {
            return press;
        }
        ResourceLocation from = state.phase == CombatPhase.RECOVERY ? state.moveId : state.comboFrom;
        return STONE.equals(CombatSystem.resolveMove(ninja, from, press)) && !jabComing(target) ? AttackInput.LIGHT : press;
    }

    /** Whether {@code target} is winding up a light blow: the moment a ninja lays the Stone for. */
    public static boolean jabComing(LivingEntity target) {
        CombatState other = target == null ? null : CombatStates.getIfPresent(target);
        return other != null && other.phase() == CombatPhase.WINDUP && other.move != null && lightBlow(target, other);
    }

    /**
     * The finisher: the Rock Smashing Fist from any position with a full bar and the third lesson; Torrent's
     * Riverbed only once Rock Smash is taught (Crashing Current before).
     */
    public static ResourceLocation finisherOverride(LivingEntity entity, CombatState state, FlowStyle.Position position) {
        if (!isWaterStream(entity)) {
            return null;
        }
        if (ultimateReady(entity, state)) {
            return ULTIMATE;
        }
        return TORRENT.equals(position.id()) && !knows(entity, PERK_ROCK_SMASH) ? CRASHING_CURRENT : null;
    }

    // ---------------------------------------------------------------- the Redirect

    /** A parry by a Water Stream fighter: the attacker flows on past, you turn into Eddy, and the bar fills. */
    public static void redirect(LivingEntity defender, CombatState state, LivingEntity attacker, CombatState attackerState, boolean perfect) {
        if (!isWaterStream(defender)) {
            return;
        }
        Fight f = fight(state);
        seeGuard(defender, state, f);
        f.guardParried = true; // a guard that turned a blow is no tap (the tap lock)
        boolean armed = armed(state);
        addFlow(defender, f, FLOW_REDIRECT + (armed ? FLOW_ARMED : 0f) + (perfect ? FLOW_PERFECT : 0f));
        // the force of the blow you turned (every palm of a flood, its weight): the Redirect Palm gives it back
        f.turnedForce = turnedForceOf(attacker, attackerState, defender);
        f.turnedAt = defender.level().getGameTime();
        f.turnedFor = -1;
        // the blow's own momentum carries them on along their line, a little to the side, out past you
        Vec3 line = Vec3.directionFromRotation(0, attacker.getYHeadRot());
        Vec3 side = new Vec3(-line.z, 0, line.x);
        Vec3 push = line.scale(STUMBLE).add(side.scale(STUMBLE_SIDE));
        attacker.setDeltaMovement(push.x, Math.max(attacker.getDeltaMovement().y, 0.05), push.z);
        attacker.hurtMarked = true;
        if (perfect) {
            CombatSystem.addPostureDamage(attacker, PERFECT_POSTURE);
            CombatSystem.turnAway(attacker, PERFECT_TURN, TURN_HOLD_TICKS); // an NPC: spun round, and held there a beat
            state.counterTicks = CombatSystem.COUNTER_TICKS;
        }
        state.flowPosition = EDDY;
        state.flowString = 0;
        if (defender.level() instanceof ServerLevel level) {
            Vec3 at = defender.position().add(0, 1.1, 0).add(Vec3.directionFromRotation(0, defender.getYHeadRot()).scale(0.6));
            Vfx.burst(level, Vfx.glow(PALETTE.mid(), PALETTE.edge(), 0.35f, 0.1f, 8), at, perfect ? 14 : 8, 0.3, 0.04);
            // the turn itself: water wound once round the hands, and spray thrown off along their line
            Vfx.spiral(level, defender.position().add(0, 0.6, 0), PALETTE, 0.7f, 0.9f, perfect ? 1.5f : 1f);
            spray(level, at, Vec3.directionFromRotation(0, attacker.getYHeadRot()), perfect ? 10 : 6);
            if (perfect) {
                Vfx.burst(level, Vfx.ring(PALETTE.accent(), 1.2f, 8), defender.position().add(0, 0.1, 0), 1, 0, 0);
            }
            level.playSound(null, defender.getX(), defender.getY(), defender.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP,
                    SoundSource.PLAYERS, 0.7f, perfect ? 1.9f : 1.5f);
        }
        if (defender instanceof Player player) {
            Apprentices.progress(player, EVENT_REDIRECT, 1f);
            if (perfect) {
                Apprentices.progress(player, EVENT_PERFECT, 1f);
                player.displayClientMessage(Component.translatable("message.noirm.water_stream.perfect").withStyle(ChatFormatting.AQUA), true);
            }
        }
    }

    /** Stone in the Stream: a jab you face slips off you while it lasts (one jab, then it's spent). */
    public static boolean slipsOff(LivingEntity target, CombatState state, LivingEntity attacker, CombatState attackerState) {
        if (!isWaterStream(target) || state.fight == null) {
            return false;
        }
        Fight f = state.fight.styleStateIfPresent(Fight.class);
        long now = target.level().getGameTime();
        if (f == null || attackerState == null) {
            return false;
        }
        boolean ownMelee = attackerState.move == null; // a mob's own blow (a zombie's swing, a wolf's bite): one touch
        if (!ownMelee && attackerState.palmBeat > 0) {
            if (attackerState.slidOff(target)) {
                return true; // the flood whose first touch slid off: the rest of it pours past the laid palm too
            }
            if (!attackerState.firstContact(target)) {
                return false; // a flood already pouring onto you: the Stone is laid against a blow, not into one
            }
            // else a flood that first reaches you on a later palm: the Stone takes it like a first palm
        }
        if (now >= f.stoneUntil || !CombatSystem.isFacing(target, attacker) || !lightBlow(attacker, attackerState)) {
            return false;
        }
        f.stoneUntil = 0;
        if (!ownMelee) {
            attackerState.markSlid(target);
        }
        f.stoneRestUntil = now + STONE_REST_TICKS;
        addFlow(target, f, FLOW_SLIP);
        // the jab's own weight carries its thrower on a step, off balance for a beat
        Vec3 line = Vec3.directionFromRotation(0, attacker.getYHeadRot());
        attacker.setDeltaMovement(line.x * SLIP_STUMBLE, Math.max(attacker.getDeltaMovement().y, 0.02), line.z * SLIP_STUMBLE);
        attacker.hurtMarked = true;
        if (target.level() instanceof ServerLevel level) {
            Vec3 at = target.position().add(0, 1.2, 0).add(Vec3.directionFromRotation(0, target.getYHeadRot()).scale(0.5));
            Vfx.burst(level, Vfx.glow(PALETTE.mid(), PALETTE.edge(), 0.3f, 0.08f, 6), at, 6, 0.2, 0.03);
            level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.PLAYER_ATTACK_NODAMAGE,
                    SoundSource.PLAYERS, 0.8f, 1.6f);
        }
        if (target instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.noirm.water_stream.stone").withStyle(ChatFormatting.AQUA), true);
        }
        return true;
    }

    /**
     * A blow light enough for the Stone: a jab of a flow style, or (any other style, a weapon, a mob) any blow that isn't
     * heavy. Breaks, finishers and heavy blows go through.
     */
    static boolean lightBlow(LivingEntity attacker, CombatState attackerState) {
        if (attackerState.move == null) {
            // a mob's own melee: light unless its own arm hits like a heavy (a ravager, an iron golem, a warden); what
            // it holds doesn't make a jab a haymaker (a zombie with an iron sword still slips off the Stone)
            return CombatSystem.blowForce(attacker, attackerState, null) - CombatSystem.weaponForce(attacker, attackerState, null)
                    <= OWN_MELEE_LIGHT;
        }
        MoveFlow.Weight weight = FlowSystem.weight(attacker, attackerState, attackerState.moveId, attackerState.move);
        return weight != null ? weight == MoveFlow.Weight.JAB : !attackerState.move.hit().isHeavy();
    }

    /**
     * Whether a lesser turn pays now (Flow, and for arrows a drill count): only one from someone worth mastering (a player
     * or a monster, not a snowman or a friend's dummy), and at most once per {@link #SHOT_FLOW_TICKS}. A pay is taken.
     */
    static boolean lesserTurnPays(LivingEntity defender, Fight f, Entity from) {
        if (!(from instanceof LivingEntity living) || !FlowSystem.worthMastering(living)) {
            return false;
        }
        long now = defender.level().getGameTime();
        if (now - f.shotFlowAt < SHOT_FLOW_TICKS) {
            return false;
        }
        f.shotFlowAt = now;
        return true;
    }

    /**
     * A guard up in Still Water, past the parry window: the blow still meets a turning palm, not a wall. Part of it is
     * turned aside ({@link #GUARD_GLANCE} reaches the guard) and the turn adds a little Flow (a lesser turn: once a beat,
     * {@link #lesserTurnPays}). Any blow, light or heavy.
     */
    static float guardGlance(LivingEntity defender, CombatState state, LivingEntity attacker) {
        if (!isWaterStream(defender) || !armed(state) || !CombatSystem.isFacing(defender, attacker)) {
            return 1f;
        }
        CombatState theirs = CombatStates.getIfPresent(attacker); // none: a mob's own swing, a first touch each time
        if (theirs != null && !theirs.firstContact(defender)) {
            return GUARD_GLANCE; // a flood's later palms are turned too, but the Flow is for the blow, once
        }
        Fight f = fight(state);
        if (lesserTurnPays(defender, f, attacker)) {
            addFlow(defender, f, FLOW_GLANCE);
        }
        if (defender.level() instanceof ServerLevel level) {
            Vec3 at = defender.position().add(0, 1.1, 0).add(Vec3.directionFromRotation(0, defender.getYHeadRot()).scale(0.5));
            spray(level, at, Vec3.directionFromRotation(0, defender.getYHeadRot() + 70f), 4);
        }
        return GUARD_GLANCE;
    }

    /** A flood's first palm was parried: it touched them, so the Flow it took stays spent (no free retry). */
    static void floodParried(LivingEntity attacker, CombatState state) {
        Fight f = state.fight == null ? null : state.fight.styleStateIfPresent(Fight.class);
        if (f != null && f.paidFor != null && f.paidFor.equals(state.moveId)) {
            f.paid = 0f;
            f.paidFor = null;
        }
    }

    /**
     * The many hands of a flood: every palm leaves a fading ghost of the forearm where it struck, beside the real one
     * (left and right in turn, high and low round the line), so a flood reads as a wall of open hands rather than one
     * arm pumping. The Rock Smashing Fist leaves a denser fan, a ribbon of palms.
     */
    static void palmGhosts(LivingEntity attacker, ResourceLocation moveId, int beat) {
        if (!(attacker.level() instanceof ServerLevel level) || !isWaterStream(attacker)) {
            return;
        }
        boolean ultimate = ULTIMATE.equals(moveId);
        Vec3 facing = Vec3.directionFromRotation(0, attacker.getYHeadRot());
        Vec3 side = new Vec3(-facing.z, 0, facing.x);
        double hand = (beat % 2 == 0 ? 1 : -1) * 0.22; // right, then left
        Vec3 chest = attacker.position().add(0, attacker.getBbHeight() * 0.72, 0);
        int ghosts = ultimate ? 4 : 2;
        for (int g = 0; g <= ghosts; g++) {
            // the real palm's line first, then the ghosts fanned evenly round it (a ring of open hands, turned a little
            // further each beat so the flood's palms never stack in one place)
            double angle = Math.toRadians(360.0 * (g - 1) / ghosts + 37.0 * beat);
            double lift = g == 0 ? 0 : Math.sin(angle) * GHOST_RING;
            double spread = g == 0 ? 0 : Math.cos(angle) * GHOST_RING;
            Vec3 palm = chest.add(facing.scale(1.05 - 0.08 * g)).add(side.scale(hand + spread)).add(0, lift, 0);
            Vec3 elbow = palm.subtract(facing.scale(0.5)).add(side.scale(hand * 0.4)).add(0, -0.08, 0);
            ghostHand(level, elbow, palm, side, g, g == 0 ? PALETTE.core() : PALETTE.mid());
        }
    }

    /** Particles in one ghost hand: {@value #GHOST_ARM} along the forearm, a palm, {@value #GHOST_FINGERS} fingers. */
    static final int GHOST_ARM = 5;
    /** How far (blocks) the ghost hands sit round the real palm. */
    static final double GHOST_RING = 0.22;
    static final int GHOST_FINGERS = 4;
    /**
     * Blocks between the ghost fingers, and each finger's glow size. A glow's size is its half width, so a finger is
     * 0.07 across: the gap leaves a dark line between two fingers and four read as a hand, not a bar.
     */
    static final double GHOST_FINGER_GAP = 0.09;
    static final float GHOST_FINGER_SIZE = 0.035f;

    /**
     * One ghost hand, drawn so it reads as an arm and an open palm rather than a dot: a streak of glows from the
     * elbow to the wrist that thickens toward the hand, a flat palm, and four fingers fanned upward (a palm strike
     * is thrown fingers up). Ghosts after the first ({@code g} &gt; 0) are smaller and fade sooner.
     */
    static void ghostHand(ServerLevel level, Vec3 elbow, Vec3 palm, Vec3 side, int g, int core) {
        float fade = g == 0 ? 1f : 0.75f;
        int life = 4 + g;
        Vec3 wrist = elbow.add(palm.subtract(elbow).scale(0.85));
        for (int i = 0; i < GHOST_ARM; i++) {
            double t = i / (double) (GHOST_ARM - 1);
            float size = (0.07f + 0.07f * (float) t) * fade;
            Vfx.burst(level, Vfx.glow(PALETTE.mid(), PALETTE.edge(), size, 0.02f, life - 1), elbow.add(wrist.subtract(elbow).scale(t)), 1, 0, 0);
        }
        Vfx.burst(level, Vfx.glow(core, PALETTE.edge(), 0.12f * fade, 0.05f, life), palm, 1, 0, 0);
        for (int f = 0; f < GHOST_FINGERS; f++) {
            double across = (f - (GHOST_FINGERS - 1) / 2.0) * GHOST_FINGER_GAP; // spread wider than a glow, so they read
            double up = 0.24 - Math.abs(across) * 0.4; // 0.24 for the middle fingers, about 0.18 for the outer two
            Vec3 tip = palm.add(side.scale(across)).add(0, up, 0);
            Vfx.burst(level, Vfx.glow(core, PALETTE.edge(), GHOST_FINGER_SIZE * fade, 0.02f, life), tip, 1, 0, 0);
        }
    }

    /** Water thrown off a palm along {@code dir}: a fan of splash droplets and a faint silver cone. */
    static void spray(ServerLevel level, Vec3 at, Vec3 dir, int count) {
        Vec3 d = dir.normalize();
        for (int i = 0; i < count; i++) {
            double t = 0.15 + 0.12 * i;
            Vec3 p = at.add(d.scale(t));
            level.sendParticles(net.minecraft.core.particles.ParticleTypes.SPLASH, p.x, p.y, p.z, 2, 0.08, 0.08, 0.08, 0.05);
        }
        Vfx.cone(level, at, d, 1.2, PALETTE, 0.5f);
    }

    // ---------------------------------------------------------------- moves

    public static void onMoveStart(LivingEntity entity, CombatState state, ResourceLocation id) {
        if (!isWaterStream(entity)) {
            return;
        }
        Fight f = fight(state);
        long now = entity.level().getGameTime();
        if (COUNTER.equals(id) && f.turnedForce > 0f && f.turnedFor < 0 && now - f.turnedAt <= TURNED_TICKS) {
            f.turnedFor = state.moveSerial; // this Redirect Palm answers the turned blow
        } else {
            f.turnedForce = 0f; // the turned force is for the one Redirect Palm that answers it, not a later blow
            f.turnedFor = -1;
        }
        if (!STONE.equals(id)) {
            f.stoneUntil = 0; // any other move lifts the laid palm: the Stone is a held answer, not a shield to attack behind
        }
        if (STONE.equals(id)) {
            if (now >= f.stoneRestUntil) {
                f.stoneUntil = now + STONE_TICKS;
            }
        } else if (ROCK_SMASH.equals(id)) {
            pay(f, id, Math.min(f.flow, ROCK_SMASH_COST));
            // a string extender: the flood doesn't use up a hit of the string
            state.flowString = Math.max(1, state.flowString - 1);
            state.comboDepth = Math.max(0, state.flowString - 1);
        } else if (ULTIMATE.equals(id)) {
            pay(f, id, f.flow);
            f.fullAnnounced = false;
            if (entity instanceof Player player) {
                player.displayClientMessage(Component.translatable("message.noirm.water_stream.ultimate")
                        .withStyle(ChatFormatting.WHITE, ChatFormatting.BOLD), true);
            }
            if (entity.level() instanceof ServerLevel level) {
                Vfx.burst(level, Vfx.ring(PALETTE.accent(), 2.0f, 12), entity.position().add(0, 0.1, 0), 1, 0, 0);
                level.playSound(null, entity.getX(), entity.getY(), entity.getZ(), SoundEvents.PLAYER_SPLASH_HIGH_SPEED,
                        SoundSource.PLAYERS, 1.0f, 1.2f);
            }
        }
    }

    /** A flood takes its Flow as it starts; it keeps it once it touches someone ({@link #refundUntouched}). */
    static void pay(Fight f, ResourceLocation id, float cost) {
        f.flow = Math.max(0f, f.flow - cost);
        f.paid = cost;
        f.paidFor = id;
    }

    /**
     * A flood that ends having touched no one (a jab broke the wind-up, the first palm was parried or dodged, it hit air)
     * gives its Flow back: the bar is spent on a flood, not on a press.
     */
    static void refundUntouched(LivingEntity entity, CombatState state, Fight f) {
        if (f.paidFor == null) {
            return;
        }
        boolean running = f.paidFor.equals(state.moveId)
                && (state.phase == CombatPhase.WINDUP || state.phase == CombatPhase.ACTIVE);
        if (!running) {
            f.flow = Math.min(FLOW_MAX, f.flow + f.paid);
            f.paid = 0f;
            f.paidFor = null;
        }
    }

    static void onHitLanded(LivingEntity attacker, CombatState state, LivingEntity target, ResourceLocation moveId, boolean guarded) {
        if (!isWaterStream(attacker) || moveId == null) {
            return;
        }
        Fight paid = state.fight == null ? null : state.fight.styleStateIfPresent(Fight.class);
        if (paid != null && moveId.equals(paid.paidFor)) {
            paid.paid = 0f; // it touched someone (even a guard): the Flow is spent
            paid.paidFor = null;
        }
        // (the turned force stays for the whole Redirect Palm, every target its arc catches; the next move clears it)
        if (attacker.level() instanceof ServerLevel level) {
            // every open-hand palm throws water off along its line
            Vec3 dir = target.position().subtract(attacker.position()).multiply(1, 0, 1);
            Vec3 at = target.position().add(0, target.getBbHeight() * 0.6, 0).subtract(dir.normalize().scale(target.getBbWidth() * 0.5));
            spray(level, at, dir.lengthSqr() < 1.0e-6 ? Vec3.directionFromRotation(0, attacker.getYHeadRot()) : dir, guarded ? 2 : 4);
        }
        if (guarded) {
            return;
        }
        if (RIVER_TURN.equals(moveId)) {
            CombatSystem.turnAway(target, RIVER_TURN_DEGREES, TURN_HOLD_TICKS); // the river turns them half round
        }
    }

    /**
     * The Rock Smashing Fist's last palm (after the engine's own knockback, through any guard): their balance breaks
     * outright and the flood carries them about 14 blocks, or slams them into the wall in the way.
     * {@code palmDamage}: what this palm dealt.
     */
    public static void ultimateLastPalm(LivingEntity attacker, CombatState state, LivingEntity target, CombatState targetState,
                                        float palmDamage) {
        CombatSystem.addPostureDamage(target, ULTIMATE_POSTURE);
        Vec3 away = target.position().subtract(attacker.position()).multiply(1, 0, 1);
        Vec3 dir = away.lengthSqr() < 1.0e-4 ? Vec3.directionFromRotation(0, attacker.getYHeadRot()) : away.normalize();
        float slam = palmDamage * ULTIMATE_SPLAT_PALMS;
        lastPalmWeight(attacker, state, target, targetState, ULTIMATE_HITSTOP, true);
        // a wall right behind them: the palm drives them into it now
        if (CombatSystem.wallSplat(attacker, target, targetState, slam, dir, 1.2)) {
            return;
        }
        // otherwise the world holds for the hitstop, then the flood carries them (tickLaunch); a wall met in flight slams
        double resist = target.getAttribute(Attributes.KNOCKBACK_RESISTANCE) == null ? 0.0
                : Mth.clamp(target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);
        double keep = 1.0 - resist;
        Vec3 velocity = new Vec3(dir.x * ULTIMATE_PUSH * keep, ULTIMATE_LIFT * keep, dir.z * ULTIMATE_PUSH * keep);
        target.setDeltaMovement(0, Math.min(0, target.getDeltaMovement().y), 0);
        target.hurtMarked = true;
        List<Launch> launches = fight(state).launches;
        launches.removeIf(l -> l.target == target);
        launches.add(new Launch(target, velocity, attacker.level().getGameTime() + ULTIMATE_HITSTOP, slam));
    }

    /** The last palm's targets, every tick of the attacker: held through the hitstop, thrown, slammed into a wall met. */
    static void tickLaunch(LivingEntity attacker, CombatState state, long now) {
        Fight f = state.fight == null ? null : state.fight.styleStateIfPresent(Fight.class);
        if (f == null || f.launches.isEmpty()) {
            return;
        }
        for (Iterator<Launch> it = f.launches.iterator(); it.hasNext(); ) {
            if (!tickLaunch(attacker, it.next(), now)) {
                it.remove();
            }
        }
    }

    /** One target of the last palm; false once its flight is over. */
    private static boolean tickLaunch(LivingEntity attacker, Launch launch, long now) {
        LivingEntity target = launch.target;
        if (!target.isAlive() || target.level() != attacker.level() || now > launch.until) {
            return false;
        }
        if (now < launch.release) {
            target.setDeltaMovement(0, Math.min(0, target.getDeltaMovement().y), 0); // the world holds
            target.hurtMarked = true;
            return true;
        }
        if (!launch.thrown) {
            launch.thrown = true;
            target.setDeltaMovement(launch.velocity);
            target.hurtMarked = true;
            if (attacker.level() instanceof ServerLevel level) {
                Vfx.burst(level, Vfx.glow(PALETTE.accent(), PALETTE.mid(), 0.5f, 0.15f, 12),
                        target.position().add(0, target.getBbHeight() * 0.5, 0), 16, 0.4, 0.2);
            }
            return true;
        }
        if (target.horizontalCollision) {
            Vec3 dir = launch.velocity.multiply(1, 0, 1).normalize();
            BlockPos wall = CombatSystem.wallBehind(target, dir, 1.0);
            if (wall != null) {
                CombatSystem.splatInto(attacker, target, CombatStates.get(target), launch.slamDamage, wall);
            }
            return false;
        }
        if (now % 2 == 0 && attacker.level() instanceof ServerLevel level) {
            // the wake of the flood behind them
            Vfx.burst(level, Vfx.glow(PALETTE.mid(), PALETTE.edge(), 0.3f, 0.1f, 8),
                    target.position().add(0, target.getBbHeight() * 0.5, 0), 3, 0.2, 0.02);
        }
        return true;
    }

    /** Whether the ultimate's last palm is carrying someone right now (tests). */
    public static boolean launching(LivingEntity attacker) {
        CombatState state = CombatStates.getIfPresent(attacker);
        Fight f = state == null || state.fight == null ? null : state.fight.styleStateIfPresent(Fight.class);
        return f != null && !f.launches.isEmpty();
    }

    /** How many the ultimate's last palm is carrying right now (tests). */
    public static int launchCount(LivingEntity attacker) {
        CombatState state = CombatStates.getIfPresent(attacker);
        Fight f = state == null || state.fight == null ? null : state.fight.styleStateIfPresent(Fight.class);
        return f == null ? 0 : f.launches.size();
    }

    /** The last palm of a flood lands heavier than the rest: the world holds, the water bursts, the sound drops. */
    static void lastPalmWeight(LivingEntity attacker, CombatState state, LivingEntity target, CombatState targetState,
                               int hitstop, boolean ultimate) {
        CombatSystem.holdHitstop(attacker, state, target, targetState, Math.min(CombatSystem.MAX_HITSTOP, hitstop));
        if (attacker.level() instanceof ServerLevel level) {
            Vec3 at = target.position().add(0, target.getBbHeight() * 0.55, 0);
            Vfx.burst(level, Vfx.glow(PALETTE.core(), PALETTE.mid(), ultimate ? 0.6f : 0.4f, 0.2f, 14), at, ultimate ? 32 : 14,
                    ultimate ? 0.6 : 0.35, ultimate ? 0.14 : 0.08);
            if (ultimate) {
                Vfx.burst(level, Vfx.ring(PALETTE.accent(), 2.4f, 10), at, 1, 0, 0);
            }
            level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS,
                    ultimate ? 1.2f : 0.8f, ultimate ? 0.6f : 0.9f);
            level.playSound(null, target.getX(), target.getY(), target.getZ(), NoirmSounds.SWING_HEAVY.get(),
                    SoundSource.PLAYERS, 1.0f, ultimate ? 0.7f : 0.9f);
        }
    }

    static void everyTick(LivingEntity entity, CombatState state, long now) {
        tickLaunch(entity, state, now);
        if (!isWaterStream(entity)) {
            return;
        }
        // made on first need: a fighter who has only been struck so far still has the calm to take
        Fight held = state.fight == null ? null : fight(state);
        if (held != null) {
            refundUntouched(entity, state, held);
            seeGuard(entity, state, held); // the tap lock, and a raised guard lifts the laid palm
            if (state.phase == CombatPhase.DODGE) {
                held.stoneUntil = 0; // and so does a dodge: the Stone is laid standing, not on the move
            }
            if (now < held.stoneUntil && (held.stoneUntil - now) % STONE_RIPPLE_TICKS == 0
                    && entity.level() instanceof ServerLevel level) {
                // the tell: while the Stone is laid, a faint ripple parts around his feet, a stone standing in the water
                Vfx.burst(level, Vfx.ring(PALETTE.edge(), STONE_RIPPLE_RADIUS, STONE_RIPPLE_TICKS + 2),
                        entity.position().add(0, 0.05, 0), 1, 0, 0);
            }
        }
        boolean ready = state.phase == CombatPhase.IDLE && !state.guarding && armed(state);
        boolean still = held != null && standingStill(entity, held, now);
        if (now % 20 == 0 && ready && still && calmBetweenBlows(entity, state, now)) {
            addFlow(entity, held, FLOW_STILL); // the calm between blows fills the bar
            held.calmTaken = lastBlow(state);
            if (entity instanceof Player player && state.combatMode) {
                Apprentices.progress(player, EVENT_STILL, 1f); // Silver Fang's drill: a second of calm, mid-fight
            }
        }
        if (flow(state) >= FLOW_MAX && now % 4 == 0 && entity.level() instanceof ServerLevel level) {
            // the full bar: a faint silver mist rising off the hands
            Vfx.burst(level, Vfx.glow(PALETTE.accent(), PALETTE.mid(), 0.18f, 0.05f, 10), entity.position().add(0, 1.0, 0), 2, 0.35, 0.02);
        }
    }

    /** The tick of this fight's last blow, given, taken or turned. */
    static long lastBlow(CombatState state) {
        return Math.max(state.fight == null ? Long.MIN_VALUE : state.fight.touched, Math.max(state.lastHitDealt, state.lastHitTaken));
    }

    /**
     * An NPC of the style takes the calm too: in Still Water, between blows, with room in the bar, it stands its ground
     * (no new string, no stepping in) until it has taken one calm second from this exchange. It still guards and
     * parries while it waits; a player chooses their own stillness.
     */
    public static boolean npcHoldsStill(LivingEntity npc, CombatState state, long now) {
        if (npc instanceof Player || !isWaterStream(npc) || state.fight == null || state.phase != CombatPhase.IDLE
                || !armed(state) || flow(state) >= FLOW_MAX) {
            return false;
        }
        Fight f = state.fight.styleStateIfPresent(Fight.class);
        long taken = state.lastHitTaken;
        // only after a blow it took (not its own landing jab, which would break its strings), and not for long
        return now - taken <= NPC_CALM_TICKS && (f == null || f.calmTaken < taken) && calmBetweenBlows(npc, state, now);
    }

    /**
     * Whether {@code entity} hasn't moved a hundredth of a block for {@link #STILL_TICKS} ticks. Read from where it
     * stands, not from its motion, which a server never sees change for a walking player.
     */
    static boolean standingStill(LivingEntity entity, Fight f, long now) {
        double dx = entity.getX() - f.stillX, dz = entity.getZ() - f.stillZ;
        if (dx * dx + dz * dz > 1.0e-4) {
            f.stillX = entity.getX();
            f.stillZ = entity.getZ();
            f.stillSince = now;
        }
        return now - f.stillSince >= STILL_TICKS;
    }

    /**
     * The calm between blows that fills the bar: a blow traded (or turned) within {@link #STILL_WINDOW_TICKS}, with
     * someone who fights back and is still there (a player, a ninja, a monster: not a training dummy). Standing still
     * on its own, or a bar kept alive by {@link #FLOW_KEEP}, fills nothing.
     */
    static boolean calmBetweenBlows(LivingEntity entity, CombatState state, long now) {
        FlowFight fight = state.fight;
        if (fight == null) {
            return false;
        }
        long quiet = now - Math.max(fight.touched, Math.max(state.lastHitDealt, state.lastHitTaken));
        LivingEntity partner = FlowSystem.partner(entity, state);
        return quiet <= STILL_WINDOW_TICKS && partner != null && FlowSystem.worthMastering(partner)
                && partner.distanceToSqr(entity) <= 16 * 16;
    }
}
