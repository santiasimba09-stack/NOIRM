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
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/**
 * Suiryu's Void Fist (docs/COMBAT_DESIGN.md "Void Fist"), the third of the five flow styles. Canon: maximum damage
 * through a constant flow, built on twisting the whole body; a spinning air barrage, a stomp that plants the foot and a
 * twisting rising punch after it; one body part hardened to block; and against a weaker opponent, the legs alone.
 * <ul>
 *   <li><b>Torque</b> (0-100): +{@value #TORQUE_HIT} for every blow that lands clean, +{@value #TORQUE_BREAK} for a
 *       break, +{@value #TORQUE_GUARDED} into a guard; -{@value #TORQUE_HIT_TAKEN} for each clean blow taken (it shakes
 *       the coil loose); after {@value #TORQUE_IDLE_TICKS} ticks without landing anything it bleeds
 *       {@value #TORQUE_BLEED} a tick. A finisher lets it all go: the finisher hits
 *       {@code 1 + }{@value #TORQUE_RELEASE_MAX}{@code  x torque/100} harder, and the bar is empty again.</li>
 *   <li><b>Hard Point</b> (Suiryu's first lesson): a parry is a hardened forearm. The attacker's arm meets stone:
 *       {@value #HARD_POINT_POSTURE} posture to them ({@value #HARD_POINT_PERFECT_POSTURE} on a perfect one) and
 *       +{@value #TORQUE_HARD_POINT} Torque.</li>
 *   <li><b>Legs Only</b> (the second lesson): against a foe this much slower to read
 *       ({@link Perception#slowFactor} of at least {@value #LEGS_ONLY_SLOW}), Loose's and Coil's light and heavy become
 *       kicks, and every blow hits {@value #LEGS_ONLY_DAMAGE}x. He tells them so, once a fight.</li>
 *   <li><b>Earth Splitter</b> (the third lesson): Root's finisher becomes the stomp and the rising twist as one blow,
 *       through any guard.</li>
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
    public static final String EVENT_HARD_POINT = "hard_point", EVENT_TORQUE_FULL = "torque_full", EVENT_RELEASE = "torque_release";

    public static final float TORQUE_MAX = 100f;
    public static final float TORQUE_HIT = 8f, TORQUE_BREAK = 14f, TORQUE_GUARDED = 3f, TORQUE_HIT_TAKEN = 30f;
    public static final float TORQUE_HARD_POINT = 20f;
    public static final int TORQUE_IDLE_TICKS = 40;
    public static final float TORQUE_BLEED = 2f;
    /** A finisher with a full bar hits this much harder on top (1.6x at 100). */
    public static final float TORQUE_RELEASE_MAX = 0.6f;
    /** A release from at least this much is a real one: its own burst, and Suiryu's third drill counts it. */
    public static final float RELEASE_BIG = 80f;
    public static final float HARD_POINT_POSTURE = 8f, HARD_POINT_PERFECT_POSTURE = 18f;
    public static final float LEGS_ONLY_SLOW = 1.25f, LEGS_ONLY_DAMAGE = 1.1f;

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
        boolean fullShown, legsShown;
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

    static LivingEntity partner(LivingEntity entity, CombatState state) {
        if (state.fight == null || state.fight.partner < 0) {
            return null;
        }
        Entity e = entity.level().getEntity(state.fight.partner);
        return e instanceof LivingEntity living ? living : null;
    }

    private static void addTorque(LivingEntity entity, Fight f, float amount) {
        float before = f.torque;
        f.torque = Mth.clamp(f.torque + amount, 0f, TORQUE_MAX);
        if (before < TORQUE_MAX && f.torque >= TORQUE_MAX) {
            if (entity instanceof Player player) {
                Apprentices.progress(player, EVENT_TORQUE_FULL, 1f);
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
        public float damageMultiplier(LivingEntity attacker, CombatState state, ResourceLocation moveId, LivingEntity target) {
            float m = 1f;
            Fight f = state.fight == null ? null : state.fight.styleStateIfPresent(Fight.class);
            if (f != null && f.releasing != null && f.releasing.equals(moveId)) {
                m *= 1f + TORQUE_RELEASE_MAX * f.released / TORQUE_MAX;
            }
            LivingEntity foe = target != null ? target : partner(attacker, state);
            if (legsOnly(attacker, foe)) {
                m *= LEGS_ONLY_DAMAGE;
            }
            return m;
        }

        @Override
        public ResourceLocation deckOverride(LivingEntity entity, CombatState state, FlowStyle.Position position, String slot) {
            if (!(LOOSE.equals(position.id()) || COIL.equals(position.id())) || !("light".equals(slot) || "heavy".equals(slot))) {
                return null;
            }
            LivingEntity foe = state.fight == null ? null : partner(entity, state);
            if (!legsOnly(entity, foe)) {
                return null;
            }
            Fight f = fight(state);
            if (!f.legsShown && entity instanceof Player player) {
                f.legsShown = true;
                player.displayClientMessage(Component.translatable("message.noirm.void_fist.legs_only").withStyle(ChatFormatting.GOLD), true);
            }
            boolean loose = LOOSE.equals(position.id());
            return move("light".equals(slot) ? (loose ? "snap_kick" : "coil_roundhouse") : (loose ? "switch_kick" : "corkscrew_kick"));
        }

        @Override
        public ResourceLocation finisherOverride(LivingEntity entity, CombatState state, FlowStyle.Position position) {
            return ROOT.equals(position.id()) && knows(entity, PERK_EARTH_SPLITTER) ? EARTH_SPLITTER : null;
        }

        @Override
        public boolean breaksGuard(LivingEntity attacker, CombatState state, ResourceLocation moveId) {
            return EARTH_SPLITTER.equals(moveId);
        }

        @Override
        public void onMoveStart(LivingEntity entity, CombatState state, ResourceLocation id, MoveFlow flow) {
            Fight f = fight(state);
            if (flow != null && flow.weight() == MoveFlow.Weight.FINISHER && id != null && id.getNamespace().equals(STYLE.getNamespace())
                    && id.getPath().startsWith("void_fist/")) {
                // the finisher lets the whole bar go: its hits carry it, and the bar is empty
                f.released = f.torque;
                f.releasing = id;
                f.torque = 0f;
                f.fullShown = false;
                if (f.released >= RELEASE_BIG) {
                    release(entity, f.released);
                }
            } else {
                f.releasing = null;
                f.released = 0f;
            }
        }

        @Override
        public void onHitLanded(LivingEntity attacker, CombatState state, LivingEntity target, ResourceLocation moveId, boolean guarded) {
            Fight f = fight(state);
            if (f.releasing != null && f.releasing.equals(moveId)) {
                return; // a release builds nothing
            }
            CombatMove move = CombatData.move(moveId);
            boolean heavy = move != null && move.flow().map(fl -> fl.weight() == MoveFlow.Weight.BREAK).orElse(false);
            if (!state.firstContact(target)) {
                return; // the air barrage winds once per kick string, not once per kick
            }
            f.lastLanded = attacker.level().getGameTime();
            addTorque(attacker, f, guarded ? TORQUE_GUARDED : heavy ? TORQUE_BREAK : TORQUE_HIT);
        }

        @Override
        public void onHitTaken(LivingEntity target, CombatState state, LivingEntity attacker, CombatState attackerState,
                               ResourceLocation moveId, CombatMove move, boolean guarded) {
            if (!guarded) {
                Fight f = fight(state);
                f.torque = Math.max(0f, f.torque - TORQUE_HIT_TAKEN);
            }
        }

        @Override
        public void onParried(LivingEntity defender, CombatState state, LivingEntity attacker, CombatState attackerState, boolean perfect) {
            hardPoint(defender, state, attacker, perfect);
        }

        @Override
        public void tick(LivingEntity entity, CombatState state, FlowFight fight, long now) {
            Fight f = fight.styleState(Fight.class, Fight::new);
            if (f.torque > 0f && f.lastLanded != Long.MIN_VALUE && now - f.lastLanded > TORQUE_IDLE_TICKS) {
                f.torque = Math.max(0f, f.torque - TORQUE_BLEED);
            }
        }

        @Override
        public float resource(CombatState state) {
            return torque(state);
        }

        @Override
        public int trailColour(LivingEntity entity, CombatState state, ResourceLocation moveId, int base) {
            return releasing(state) >= RELEASE_BIG ? PALETTE.accent() : base;
        }

        @Override
        public boolean copyable(ResourceLocation moveId) {
            return !EARTH_SPLITTER.equals(moveId); // a lesson of Suiryu's, not a move you can steal by watching
        }
    };

    /** Hard Point: a parry meets a hardened forearm; the blow's arm jars on it. */
    static void hardPoint(LivingEntity defender, CombatState state, LivingEntity attacker, boolean perfect) {
        if (!isVoidFist(defender) || !knows(defender, PERK_HARD_POINT)) {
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
        if (defender instanceof Player player) {
            Apprentices.progress(player, EVENT_HARD_POINT, 1f);
            if (perfect) {
                player.displayClientMessage(Component.translatable("message.noirm.void_fist.hard_point").withStyle(ChatFormatting.GRAY), true);
            }
        }
    }

    /** A big release: the coil let go in one blow (a gold ring and dust at the feet). */
    static void release(LivingEntity entity, float torque) {
        if (entity.level() instanceof ServerLevel level) {
            Vfx.burst(level, Vfx.ring(PALETTE.accent(), 1.6f, 10), entity.position().add(0, 0.1, 0), 1, 0, 0);
            Vfx.spiral(level, entity.position().add(0, 0.4, 0), PALETTE, 0.8f, 1.2f, torque / TORQUE_MAX * 1.5f);
            level.playSound(null, entity.getX(), entity.getY(), entity.getZ(), SoundEvents.PLAYER_ATTACK_STRONG,
                    SoundSource.PLAYERS, 0.9f, 0.7f);
        }
        if (entity instanceof Player player) {
            Apprentices.progress(player, EVENT_RELEASE, 1f);
            player.displayClientMessage(Component.translatable("message.noirm.void_fist.release").withStyle(ChatFormatting.GOLD), true);
        }
    }
}
