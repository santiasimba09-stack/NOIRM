package com.noirm.combat;

import com.noirm.Noirm;
import com.noirm.master.Apprentices;
import com.noirm.master.MasterPerks;
import com.noirm.vfx.Vfx;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Suiryu's Void Fist (docs/COMBAT_DESIGN.md "Suiryu's Void Fist"), the third of the five flow styles. Canon: maximum
 * damage through a constant flow, built on twisting the whole body; a spinning air barrage, a stomp that plants the foot
 * and a twisting rising punch after it; one body part hardened to block; and against a weaker opponent, the legs alone.
 * <ul>
 *   <li><b>Torque</b> (0-100), the constant flow: each move that lands clean winds it once (+{@value #TORQUE_HIT}, a
 *       break or a plain finisher +{@value #TORQUE_BREAK}, into a guard +{@value #TORQUE_GUARDED}), however many kicks
 *       or targets it touches; each move that lands on him clean shakes {@value #TORQUE_HIT_TAKEN} loose (once per move,
 *       not per palm); {@value #TORQUE_IDLE_TICKS} ticks without landing anything and it bleeds {@value #TORQUE_BLEED}
 *       a tick. It carries through strings: a finisher is plain until the bar is full. With a full bar the next
 *       finisher <b>releases</b> it: the bar empties as it starts, and its hits do {@code 1 + }{@value #TORQUE_RELEASE_MAX}x.
 *       The release pays (the gold ring, the word, Suiryu's drill) on its first clean contact; a whiffed or guarded one
 *       is wasted. Leaving the style empties the bar.</li>
 *   <li><b>Hard Point</b> (Suiryu's first lesson): a parry is a hardened forearm: {@value #HARD_POINT_POSTURE} posture
 *       to the attacker ({@value #HARD_POINT_PERFECT_POSTURE} on a perfect one), the stone sound, and Torque; a held
 *       guard lets only {@value #HARD_POINT_GLANCE} of a blow through. The drill counts every parry he makes in the style.</li>
 *   <li><b>Legs Only</b> (the second lesson): against a foe this much slower to read
 *       ({@link Perception#slowFactor} of at least {@value #LEGS_ONLY_SLOW}), Loose's and Coil's light and heavy become
 *       kicks: not harder, but he is toying with them, so they wind {@value #LEGS_ONLY_TORQUE}x the Torque. Suiryu says
 *       so, once a fight. The drill counts kicks landed.</li>
 *   <li><b>Earth Splitter</b> (the third lesson): Root's finisher becomes the stomp and the rising twist as one blow,
 *       through any guard.</li>
 *   <li>The Stomp and Earth Splitter crack the ground round him as the foot plants ({@link #shock}); the air barrage
 *       and Void Tempest leave the ground ({@value #HOP} up); gold specks gather at his hands as the bar fills.</li>
 * </ul>
 */
public final class VoidFistStyle {
    public static final ResourceLocation STYLE = Noirm.id("void_fist");
    /** Pale gold: the trail, the release, the full bar. Grey stone: Hard Point. */
    public static final Vfx.Palette PALETTE = new Vfx.Palette(0xFFF8E0, 0xE6D7A8, 0x5A4A20, 0xFFE890);
    public static final int STONE = 0x8A8A86;

    public static final String LOOSE = "loose", COIL = "coil", ROOT = "root", SPIN = "spin";
    public static final ResourceLocation STOMP = move("stomp"), ROOT_BREAKER = move("root_breaker"),
            EARTH_SPLITTER = move("earth_splitter"), AIR_BARRAGE = move("air_barrage"), COUNTER = move("hard_return");

    /** Suiryu's three lessons (masters/suiryu.json), in order. */
    public static final String PERK_HARD_POINT = "void_fist_hard_point", PERK_LEGS_ONLY = "void_fist_legs_only",
            PERK_EARTH_SPLITTER = "void_fist_earth_splitter";
    /** The drill events his lessons count ({@link Apprentices#progress}). */
    public static final String EVENT_HARD_POINT = "hard_point", EVENT_KICK = "void_kick", EVENT_RELEASE = "torque_release";

    public static final float TORQUE_MAX = 100f;
    public static final float TORQUE_HIT = 8f, TORQUE_BREAK = 14f, TORQUE_GUARDED = 3f, TORQUE_HIT_TAKEN = 30f;
    public static final float TORQUE_HARD_POINT = 20f;
    public static final int TORQUE_IDLE_TICKS = 40;
    public static final float TORQUE_BLEED = 2f;
    /** A released finisher hits this much harder on top (1.6x). */
    public static final float TORQUE_RELEASE_MAX = 0.6f;
    public static final float HARD_POINT_POSTURE = 8f, HARD_POINT_PERFECT_POSTURE = 18f;
    /** With Hard Point, a held guard (not a parry) lets this share of a guarded blow through. */
    public static final float HARD_POINT_GLANCE = 0.75f;
    public static final float LEGS_ONLY_SLOW = 1.25f, LEGS_ONLY_TORQUE = 1.5f;
    /** The barrage's hop (blocks a tick, up), and how far into the wind-up Earth Splitter's foot plants (its animation). */
    public static final double HOP = 0.32;
    public static final float STOMP_PLANT = 0.62f;

    /** The kicks Legs Only swaps in; with every other kick they count for Suiryu's second drill. */
    public static final java.util.Set<ResourceLocation> LEGS_KICKS = java.util.Set.of(move("snap_kick"), move("switch_kick"),
            move("coil_roundhouse"), move("corkscrew_kick"));
    public static final java.util.Set<ResourceLocation> KICKS = java.util.Set.of(move("snap_kick"), move("switch_kick"),
            move("coil_roundhouse"), move("corkscrew_kick"), move("lazy_kick"), move("spin_kick"), move("air_barrage"),
            move("heel_drop"), move("void_tempest"), move("darting_kick"), move("root_breaker"));
    public static final ResourceLocation VOID_TEMPEST = move("void_tempest");

    private VoidFistStyle() {}

    static ResourceLocation move(String path) {
        return Noirm.id("void_fist/" + path);
    }

    /** Per-fight state. */
    public static final class Fight {
        float torque;
        long lastLanded = Long.MIN_VALUE;
        /** The Torque a finisher took with it as it started, and which finisher (its hits use it, then it's gone). */
        float released;
        ResourceLocation releasing;
        boolean releasePaid, fullShown, legsShown;
        /** The move (its serial) that last wound the bar, and the blow (attacker and serial) that last shook it. */
        int woundSerial = -1, shakenBy = -1, shakenSerial = -1, shockSerial = -1, legsSerial = -1;
    }

    static Fight fight(CombatState state) {
        return state.fight().styleState(Fight.class, Fight::new);
    }

    public static boolean isVoidFist(LivingEntity entity) {
        return STYLE.equals(CombatSystem.styleFor(entity));
    }

    /** A Suiryu lesson: a player needs it; an NPC of the style (a master, a rival) has it. */
    public static boolean knows(LivingEntity entity, String perk) {
        return !(entity instanceof Player) || MasterPerks.has(entity, perk);
    }

    /** The Torque in the bar (0 with no fight). */
    public static float torque(CombatState state) {
        Fight f = state == null || state.fight == null ? null : state.fight.styleStateIfPresent(Fight.class);
        return f == null ? 0f : f.torque;
    }

    /** Sets the bar (tests). */
    public static void setTorque(LivingEntity entity, float torque) {
        fight(CombatStates.get(entity)).torque = Mth.clamp(torque, 0f, TORQUE_MAX);
    }

    /** Forgets which move last wound or shook the bar, so the next blow counts as a new move's (tests). */
    public static void newMove(CombatState state) {
        Fight f = fight(state);
        f.woundSerial = -1;
        f.shakenBy = -1;
    }

    /** What the finisher now under way carries (0 if none). */
    public static float releasing(CombatState state) {
        Fight f = state == null || state.fight == null ? null : state.fight.styleStateIfPresent(Fight.class);
        return f == null || f.releasing == null ? 0f : f.released;
    }

    /** Whether {@code entity} fights {@code foe} with the legs alone (the second lesson, a slower foe). */
    public static boolean legsOnly(LivingEntity entity, LivingEntity foe) {
        return foe != null && foe.isAlive() && knows(entity, PERK_LEGS_ONLY)
                && Perception.slowFactor(entity, foe) >= LEGS_ONLY_SLOW;
    }

    private static void addTorque(LivingEntity entity, Fight f, float amount) {
        float before = f.torque;
        f.torque = Mth.clamp(f.torque + amount, 0f, TORQUE_MAX);
        if (before < TORQUE_MAX && f.torque >= TORQUE_MAX) {
            if (entity instanceof Player player) {
                if (!f.fullShown) {
                    f.fullShown = true;
                    player.displayClientMessage(Component.translatable("message.noirm.void_fist.full").withStyle(ChatFormatting.GOLD), true);
                }
            }
            if (entity.level() instanceof ServerLevel level) {
                Vfx.burst(level, Vfx.ring(PALETTE.accent(), 1.0f, 8), entity.position().add(0, 0.1, 0), 1, 0, 0);
            }
        }
    }

    /** Void Fist's hooks into the flow engine ({@link FlowSystem#HOOKS}). */
    public static final FlowHooks HOOKS = new FlowHooks() {
        @Override
        public float damageMultiplier(LivingEntity attacker, CombatState state, ResourceLocation moveId) {
            Fight f = state.fight == null ? null : state.fight.styleStateIfPresent(Fight.class);
            return f != null && f.releasing != null && f.releasing.equals(moveId) ? 1f + TORQUE_RELEASE_MAX * f.released / TORQUE_MAX : 1f;
        }

        @Override
        public ResourceLocation deckOverride(LivingEntity entity, CombatState state, FlowStyle.Position position, String slot) {
            return legsDeck(entity, state, position, slot);
        }

        @Override
        public boolean pickable(ResourceLocation moveId) {
            return !LEGS_KICKS.contains(moveId); // the lesson swaps them in by itself; no deck slot holds them
        }

        @Override
        public ResourceLocation finisherOverride(LivingEntity entity, CombatState state, FlowStyle.Position position) {
            return ROOT.equals(position.id()) && knows(entity, PERK_EARTH_SPLITTER) ? EARTH_SPLITTER : null;
        }

        @Override
        public void onMoveStart(LivingEntity entity, CombatState state, ResourceLocation id, MoveFlow flow) {
            VoidFistStyle.onMoveStart(entity, state, id, flow);
        }

        @Override
        public void onHitLanded(LivingEntity attacker, CombatState state, LivingEntity target, ResourceLocation moveId, boolean guarded) {
            VoidFistStyle.onHitLanded(attacker, state, target, moveId, guarded);
        }

        @Override
        public void onHitTaken(LivingEntity target, CombatState state, LivingEntity attacker, CombatState attackerState,
                               ResourceLocation moveId, CombatMove move, boolean guarded) {
            if (guarded) {
                return;
            }
            Fight f = fight(state);
            int serial = attackerState == null ? -1 : attackerState.moveSerial();
            if (attacker != null && attackerState != null && f.shakenBy == attacker.getId() && f.shakenSerial == serial) {
                return; // a flood's later palms: one blow, shaken once
            }
            f.shakenBy = attacker == null ? -1 : attacker.getId();
            f.shakenSerial = serial;
            f.torque = Math.max(0f, f.torque - TORQUE_HIT_TAKEN);
        }

        @Override
        public void onParried(LivingEntity defender, CombatState state, LivingEntity attacker, CombatState attackerState, boolean perfect) {
            hardPoint(defender, state, attacker, perfect);
        }

        @Override
        public float guardGlance(LivingEntity defender, CombatState state, LivingEntity attacker) {
            return isVoidFist(defender) && knows(defender, PERK_HARD_POINT) ? HARD_POINT_GLANCE : 1f;
        }

        @Override
        public void tick(LivingEntity entity, CombatState state, FlowFight fight, long now) {
            Fight f = fight.styleState(Fight.class, Fight::new);
            if (f.torque > 0f && f.lastLanded != Long.MIN_VALUE && now - f.lastLanded > TORQUE_IDLE_TICKS) {
                f.torque = Math.max(0f, f.torque - TORQUE_BLEED);
            }
            if (f.torque >= TORQUE_MAX * 0.5f && now % (f.torque >= TORQUE_MAX ? 4 : 8) == 0
                    && entity.level() instanceof ServerLevel level) {
                // the coil, seen: gold specks gathering at the hands (faster with a full bar)
                Vec3 at = entity.position().add(0, 1.0, 0).add(Vec3.directionFromRotation(0, entity.getYHeadRot()).scale(0.35));
                Vfx.burst(level, Vfx.glow(PALETTE.accent(), PALETTE.mid(), 0.12f, 0.04f, 8), at, f.torque >= TORQUE_MAX ? 3 : 1, 0.25, 0.01);
            }
        }

        @Override
        public void everyTick(LivingEntity entity, CombatState state, long now) {
            if (state.fight == null || state.moveId() == null) {
                return;
            }
            Fight f = state.fight.styleStateIfPresent(Fight.class);
            if (f == null || f.shockSerial == state.moveSerial()) {
                return;
            }
            boolean stomp = STOMP.equals(state.moveId()) && state.phase() == CombatPhase.ACTIVE;
            boolean splitter = EARTH_SPLITTER.equals(state.moveId()) && (state.phase() == CombatPhase.ACTIVE
                    || state.phase() == CombatPhase.WINDUP && state.phaseTime() >= state.phaseLength() * STOMP_PLANT);
            if (stomp || splitter) {
                f.shockSerial = state.moveSerial();
                shock(entity, splitter);
            }
        }

        @Override
        public void onStyleLeft(LivingEntity entity, CombatState state, FlowFight fight) {
            Fight f = fight.styleStateIfPresent(Fight.class);
            if (f != null) {
                f.torque = 0f; // no banking a full bar behind a weapon
                f.releasing = null;
                f.released = 0f;
            }
        }

        @Override
        public float resource(CombatState state) {
            return torque(state);
        }

        @Override
        public int trailColour(LivingEntity entity, CombatState state, ResourceLocation moveId, int base) {
            return releasing(state) > 0f ? PALETTE.accent() : base;
        }

        @Override
        public boolean copyable(ResourceLocation moveId) {
            return !EARTH_SPLITTER.equals(moveId); // a lesson of Suiryu's, not a move you can steal by watching
        }
    };

    /** Legs Only: Loose's and Coil's light and heavy become kicks against a slower foe (null otherwise). */
    static ResourceLocation legsDeck(LivingEntity entity, CombatState state, FlowStyle.Position position, String slot) {
        if (!(LOOSE.equals(position.id()) || COIL.equals(position.id())) || !("light".equals(slot) || "heavy".equals(slot))) {
            return null;
        }
        if (!legsOnly(entity, FlowSystem.partner(entity, state))) {
            return null;
        }
        boolean loose = LOOSE.equals(position.id());
        return move("light".equals(slot) ? (loose ? "snap_kick" : "coil_roundhouse") : (loose ? "switch_kick" : "corkscrew_kick"));
    }

    static void onMoveStart(LivingEntity entity, CombatState state, ResourceLocation id, MoveFlow flow) {
        Fight f = fight(state);
        f.releasing = null;
        f.released = 0f;
        if (flow != null && flow.weight() == MoveFlow.Weight.FINISHER && id != null && id.getPath().startsWith("void_fist/")
                && f.torque >= TORQUE_MAX) {
            // a full bar: this finisher lets it all go (the bar empties now; the payoff comes on its first clean contact)
            f.released = f.torque;
            f.releasing = id;
            f.releasePaid = false;
            f.torque = 0f;
            f.fullShown = false;
        }
        if ((AIR_BARRAGE.equals(id) || VOID_TEMPEST.equals(id)) && entity.onGround()) {
            // he really leaves the ground for the spinning kicks
            Vec3 v = entity.getDeltaMovement();
            entity.setDeltaMovement(v.x, Math.max(v.y, HOP), v.z);
            entity.hurtMarked = true;
        }
        if (id != null && LEGS_KICKS.contains(id) && !f.legsShown) {
            f.legsShown = true;
            LivingEntity foe = FlowSystem.partner(entity, state);
            if (entity instanceof Player player) {
                player.displayClientMessage(Component.translatable("message.noirm.void_fist.legs_only").withStyle(ChatFormatting.GOLD), true);
            } else if (foe instanceof Player player) {
                // Suiryu (or any Void Fist NPC) tells you you aren't worth his fists
                player.displayClientMessage(Component.translatable("message.noirm.void_fist.legs_taunt", entity.getDisplayName())
                        .withStyle(ChatFormatting.GOLD), true);
            }
        }
    }

    static void onHitLanded(LivingEntity attacker, CombatState state, LivingEntity target, ResourceLocation moveId, boolean guarded) {
        Fight f = fight(state);
        if (f.releasing != null && f.releasing.equals(moveId)) {
            if (!guarded && !f.releasePaid) {
                f.releasePaid = true;
                release(attacker, target, f.released);
            }
            return; // a release winds nothing
        }
        if (f.woundSerial == state.moveSerial() || !FlowSystem.worthMastering(target)) {
            return; // one move winds once (a four-kick barrage, a sweep through a crowd); a training dummy or a chicken, never
        }
        f.woundSerial = state.moveSerial();
        f.lastLanded = attacker.level().getGameTime();
        CombatMove move = CombatData.move(moveId);
        MoveFlow.Weight weight = move == null ? null : move.flow().map(MoveFlow::weight).orElse(null);
        float gain = guarded ? TORQUE_GUARDED : weight == MoveFlow.Weight.BREAK || weight == MoveFlow.Weight.FINISHER ? TORQUE_BREAK : TORQUE_HIT;
        if (LEGS_KICKS.contains(moveId)) {
            gain *= LEGS_ONLY_TORQUE; // toying with them winds the coil faster
        }
        addTorque(attacker, f, gain);
        if (!guarded && KICKS.contains(moveId) && attacker instanceof Player player) {
            Apprentices.progress(player, EVENT_KICK, 1f);
        }
    }

    /** Hard Point: a parry meets a hardened forearm; the blow's arm jars on it. The drill counts every parry in the style. */
    static void hardPoint(LivingEntity defender, CombatState state, LivingEntity attacker, boolean perfect) {
        if (!isVoidFist(defender)) {
            return;
        }
        if (defender instanceof Player player) {
            Apprentices.progress(player, EVENT_HARD_POINT, 1f);
        }
        if (!knows(defender, PERK_HARD_POINT)) {
            return;
        }
        Fight f = fight(state);
        f.lastLanded = defender.level().getGameTime(); // a held block is part of the flow: the bar doesn't bleed
        addTorque(defender, f, TORQUE_HARD_POINT * (perfect ? 1f : 0.5f));
        if (attacker != null) {
            CombatSystem.addPostureDamage(attacker, perfect ? HARD_POINT_PERFECT_POSTURE : HARD_POINT_POSTURE);
        }
        if (defender.level() instanceof ServerLevel level) {
            Vec3 at = defender.position().add(0, 1.2, 0).add(Vec3.directionFromRotation(0, defender.getYHeadRot()).scale(0.5));
            Vfx.burst(level, Vfx.glow(STONE, 0x3A3A38, 0.3f, 0.08f, 6), at, perfect ? 10 : 6, 0.15, 0.02);
            level.playSound(null, defender.getX(), defender.getY(), defender.getZ(), SoundEvents.STONE_HIT,
                    SoundSource.PLAYERS, 1.0f, perfect ? 0.6f : 0.8f);
        }
        if (perfect && defender instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.noirm.void_fist.hard_point").withStyle(ChatFormatting.GRAY), true);
        }
    }

    /** The foot plants: the ground cracks round him (dust, a stone ring, the block's own break sound). */
    static void shock(LivingEntity entity, boolean big) {
        if (!(entity.level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 feet = entity.position().add(0, 0.05, 0);
        net.minecraft.world.level.block.state.BlockState ground = level.getBlockState(entity.blockPosition().below());
        if (!ground.isAir()) {
            level.sendParticles(new net.minecraft.core.particles.BlockParticleOption(net.minecraft.core.particles.ParticleTypes.BLOCK, ground),
                    feet.x, feet.y + 0.1, feet.z, big ? 40 : 22, big ? 0.9 : 0.6, 0.05, big ? 0.9 : 0.6, 0.15);
        }
        Vfx.burst(level, Vfx.ring(STONE, big ? 2.2f : 1.4f, 10), feet, 1, 0, 0);
        level.playSound(null, entity.getX(), entity.getY(), entity.getZ(), SoundEvents.STONE_BREAK, SoundSource.PLAYERS,
                big ? 1.2f : 0.9f, big ? 0.6f : 0.75f);
    }

    /** A release lands: the coil let go in one blow (a gold ring and spiral at the impact, the word, Suiryu's drill). */
    static void release(LivingEntity entity, LivingEntity target, float torque) {
        if (entity.level() instanceof ServerLevel level) {
            Vec3 at = target == null ? entity.position() : target.position();
            Vfx.burst(level, Vfx.ring(PALETTE.accent(), 1.6f, 10), at.add(0, 0.1, 0), 1, 0, 0);
            Vfx.spiral(level, at.add(0, 0.4, 0), PALETTE, 0.8f, 1.2f, torque / TORQUE_MAX * 1.5f);
            level.playSound(null, entity.getX(), entity.getY(), entity.getZ(), SoundEvents.PLAYER_ATTACK_STRONG,
                    SoundSource.PLAYERS, 0.9f, 0.7f);
        }
        if (entity instanceof Player player) {
            Apprentices.progress(player, EVENT_RELEASE, 1f);
            player.displayClientMessage(Component.translatable("message.noirm.void_fist.release").withStyle(ChatFormatting.GOLD), true);
        }
    }
}
