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
 *       or targets it touches, and never on a dummy or an animal; each blow that lands on him clean shakes
 *       {@value #TORQUE_HIT_TAKEN} loose, once per blow (a flood's palms count once); {@value #TORQUE_IDLE_TICKS} ticks
 *       without landing anything and it bleeds {@value #TORQUE_BLEED} a tick. It carries through strings: a finisher stays
 *       plain until the bar is full. With a full bar the next finisher <b>releases</b> it: the bar empties as it starts and
 *       its hits do {@value #RELEASE_DAMAGE}x (a guard takes them too). The payoff (the gold ring, the word, Suiryu's drill)
 *       comes on its first clean contact: a whiffed or guarded release pays nothing. Leaving the style empties the bar.</li>
 *   <li><b>The stomp</b>: the Stomp and Earth Splitter crack the ground as the foot plants ({@link #shock}): dust, a stone
 *       ring, and {@value #SHOCK_POSTURE} posture to anyone else standing within {@value #SHOCK_RADIUS} blocks. The Rising
 *       Dragon thrown within {@value #LINK_TICKS} ticks of a Stomp that landed hits {@value #LINK_DAMAGE}x (the canon
 *       pair: the stomp, then the twisting rising punch).</li>
 *   <li><b>Hard Point</b> (Suiryu's first lesson): a parry is a hardened forearm: {@value #HARD_POINT_POSTURE} posture to
 *       the attacker ({@value #HARD_POINT_PERFECT_POSTURE} on a perfect one), the stone sound and Torque; for
 *       {@value #HARD_POINT_HOLD} ticks after it the arm stays hard, and a held guard lets only {@value #HARD_POINT_GLANCE}
 *       of a blow through. Only a real opponent counts (a player, a ninja, a monster), for the lesson's drill too.</li>
 *   <li><b>Legs Only</b> (the second lesson): against a foe this much slower to read ({@link Perception#slowFactor} of at
 *       least {@value #LEGS_ONLY_SLOW}), every punch becomes a kick: Loose's and Coil's light and heavy, Root's palm and
 *       rising punch, the Loose and Coil finishers and the counter ({@link #LEGS}), unless a player put their own move in a
 *       slot. He holds back: his kicks hit {@value #LEGS_ONLY_DAMAGE}x, and that's the whole trade: he doesn't need his
 *       hands. He says so once a fight (a Void Fist NPC tells a weaker player). The drill counts kicks landed.</li>
 *   <li><b>Earth Splitter</b> (the third lesson): Root's finisher becomes the stomp and the rising twist as one blow,
 *       through any guard.</li>
 *   <li>The air barrage and Void Tempest leave the ground: he hops {@value #HOP_LEAD} ticks before the first kick. Gold
 *       specks gather at his hands past half a bar.</li>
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
    /** A released finisher (a full bar) hits this many times as hard. */
    public static final float RELEASE_DAMAGE = 1.6f;
    public static final float HARD_POINT_POSTURE = 8f, HARD_POINT_PERFECT_POSTURE = 18f;
    /** After a Hard Point parry the arm stays hard this long; a held guard then lets this share of a blow through. */
    public static final int HARD_POINT_HOLD = 20;
    public static final float HARD_POINT_GLANCE = 0.75f;
    public static final float LEGS_ONLY_SLOW = 1.25f, LEGS_ONLY_DAMAGE = 0.85f;
    /** The barrage's hop (blocks a tick, up), given this many ticks before the first kick. */
    public static final double HOP = 0.32;
    public static final int HOP_LEAD = 2;
    /** How far into Earth Splitter's wind-up the foot plants (its animation, gen_flow_styles.stomp_rise's plant). */
    public static final float STOMP_PLANT = 0.62f;
    /** The stomp's quake: posture to everyone else standing within this many blocks (more from Earth Splitter). */
    public static final float SHOCK_POSTURE = 6f, SHOCK_POSTURE_BIG = 10f;
    public static final double SHOCK_RADIUS = 2.0;
    /** The Rising Dragon straight after a Stomp that landed (within this many ticks) hits this much harder. */
    public static final int LINK_TICKS = 30;
    public static final float LINK_DAMAGE = 1.25f;

    /**
     * Legs Only's swaps, by position and slot ("finisher" for the finisher): every punch has a kick. Slots that are kicks
     * already (Loose's third, Coil's knee, Root's stomp and sweep, all of Spin) keep their own.
     */
    public static final java.util.Map<String, java.util.Map<String, ResourceLocation>> LEGS = java.util.Map.of(
            LOOSE, java.util.Map.of("light", move("snap_kick"), "heavy", move("switch_kick"), "finisher", move("crescent_kick")),
            COIL, java.util.Map.of("light", move("coil_roundhouse"), "heavy", move("corkscrew_kick"), "finisher", move("dragon_kick")),
            ROOT, java.util.Map.of("light", move("root_kick"), "third", move("rising_heel")));
    /** The counter in Legs Only. */
    public static final ResourceLocation RETURN_KICK = move("return_kick");
    /** The kicks Legs Only swaps in (and nothing else throws). */
    public static final java.util.Set<ResourceLocation> LEGS_KICKS = java.util.Set.of(move("snap_kick"), move("switch_kick"),
            move("crescent_kick"), move("coil_roundhouse"), move("corkscrew_kick"), move("dragon_kick"), move("root_kick"),
            move("rising_heel"), RETURN_KICK);
    /** Every kick: these count for Suiryu's second drill. */
    public static final java.util.Set<ResourceLocation> KICKS = java.util.Set.of(move("snap_kick"), move("switch_kick"),
            move("crescent_kick"), move("coil_roundhouse"), move("corkscrew_kick"), move("dragon_kick"), move("root_kick"),
            move("rising_heel"), RETURN_KICK, move("lazy_kick"), move("spin_kick"), move("air_barrage"), move("heel_drop"),
            move("void_tempest"), move("darting_kick"), move("root_breaker"), move("stomp"));
    public static final ResourceLocation VOID_TEMPEST = move("void_tempest"), RISING_DRAGON = move("rising_dragon");

    private VoidFistStyle() {}

    static ResourceLocation move(String path) {
        return Noirm.id("void_fist/" + path);
    }

    /** Per-fight state. */
    public static final class Fight {
        float torque;
        long lastLanded = Long.MIN_VALUE;
        /** The Torque a finisher took with it as it started, and which finisher (its hits use it, then it's gone). */
        ResourceLocation releasing;
        boolean releasePaid, fullShown, legsShown, linked;
        long hardUntil = Long.MIN_VALUE, stompLanded = Long.MIN_VALUE;
        /** The move (its serial) that last wound the bar, and the blow (attacker and serial) that last shook it. */
        int woundSerial = -1, shakenBy = -1, shakenSerial = -1, shockSerial = -1, hopSerial = -1;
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
        f.shakenSerial = -1;
    }

    /** Whether the finisher now under way is a release (a full bar let go). */
    public static boolean releasing(CombatState state) {
        Fight f = state == null || state.fight == null ? null : state.fight.styleStateIfPresent(Fight.class);
        return f != null && f.releasing != null;
    }

    /** Whether the release under way has paid out (landed clean). */
    public static boolean releasePaid(CombatState state) {
        Fight f = state == null || state.fight == null ? null : state.fight.styleStateIfPresent(Fight.class);
        return f != null && f.releasing != null && f.releasePaid;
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
            if (f == null) {
                return LEGS_KICKS.contains(moveId) ? LEGS_ONLY_DAMAGE : 1f;
            }
            float m = f.releasing != null && f.releasing.equals(moveId) ? RELEASE_DAMAGE : 1f;
            if (RISING_DRAGON.equals(moveId) && f.linked) {
                m *= LINK_DAMAGE;
            }
            if (LEGS_KICKS.contains(moveId)) {
                m *= LEGS_ONLY_DAMAGE; // holding back
            }
            return m;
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
            if (legsOnly(entity, FlowSystem.partner(entity, state))) {
                // legs only: Loose's and Coil's kick finishers; Root keeps its sweep (Earth Splitter is a punch)
                return LEGS.getOrDefault(position.id(), java.util.Map.of()).get("finisher");
            }
            return ROOT.equals(position.id()) && knows(entity, PERK_EARTH_SPLITTER) ? EARTH_SPLITTER : null;
        }

        @Override
        public ResourceLocation counterOverride(LivingEntity entity, CombatState state) {
            return legsOnly(entity, FlowSystem.partner(entity, state)) ? RETURN_KICK : null;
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
            Fight f = state.fight == null ? null : state.fight.styleStateIfPresent(Fight.class);
            return f != null && isVoidFist(defender) && knows(defender, PERK_HARD_POINT)
                    && defender.level().getGameTime() < f.hardUntil ? HARD_POINT_GLANCE : 1f;
        }

        @Override
        public void tick(LivingEntity entity, CombatState state, FlowFight fight, long now) {
            Fight f = fight.styleState(Fight.class, Fight::new);
            if (f.torque > 0f && f.lastLanded != Long.MIN_VALUE && now - f.lastLanded > TORQUE_IDLE_TICKS) {
                f.torque = Math.max(0f, f.torque - TORQUE_BLEED);
            }
            if (f.torque < TORQUE_MAX * 0.9f) {
                f.fullShown = false; // a bar that bled and fills again says so again
            }
            if (f.torque >= TORQUE_MAX * 0.5f && now % (f.torque >= TORQUE_MAX ? 4 : 8) == 0
                    && entity.level() instanceof ServerLevel level) {
                // the coil, seen: gold specks gathering at both hands (faster with a full bar)
                Vec3 fwd = Vec3.directionFromRotation(0, entity.getYRot()).scale(0.3);
                Vec3 side = new Vec3(-fwd.z, 0, fwd.x);
                Vec3 chest = entity.position().add(0, 1.05, 0).add(fwd);
                int n = f.torque >= TORQUE_MAX ? 2 : 1;
                Vfx.burst(level, Vfx.glow(PALETTE.accent(), PALETTE.mid(), 0.12f, 0.04f, 8), chest.add(side), n, 0.08, 0.01);
                Vfx.burst(level, Vfx.glow(PALETTE.accent(), PALETTE.mid(), 0.12f, 0.04f, 8), chest.subtract(side), n, 0.08, 0.01);
            }
        }

        @Override
        public void everyTick(LivingEntity entity, CombatState state, long now) {
            if (state.fight == null || state.moveId() == null) {
                return;
            }
            Fight f = state.fight.styleStateIfPresent(Fight.class);
            if (f == null) {
                return;
            }
            if ((AIR_BARRAGE.equals(state.moveId()) || VOID_TEMPEST.equals(state.moveId())) && f.hopSerial != state.moveSerial()
                    && state.phase() == CombatPhase.WINDUP && CombatSystem.phaseTicksLeft(entity, state) <= HOP_LEAD) {
                // up off the ground just before the first kick, so the kicks are thrown in the air
                f.hopSerial = state.moveSerial();
                if (entity.onGround()) {
                    Vec3 v = entity.getDeltaMovement();
                    entity.setDeltaMovement(v.x, Math.max(v.y, HOP), v.z);
                    entity.hurtMarked = true;
                }
            }
            if (f.shockSerial == state.moveSerial()) {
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
                f.releasePaid = false;
                f.fullShown = false;
                f.linked = false;
            }
        }

        @Override
        public float resource(CombatState state) {
            return torque(state);
        }

        @Override
        public int trailColour(LivingEntity entity, CombatState state, ResourceLocation moveId, int base) {
            return releasing(state) ? PALETTE.accent() : base;
        }

        @Override
        public boolean copyable(ResourceLocation moveId) {
            return !EARTH_SPLITTER.equals(moveId); // a lesson of Suiryu's, not a move you can steal by watching
        }
    };

    /** Legs Only: a slot whose move is a punch becomes a kick against a slower foe (null otherwise, or a player's own pick). */
    static ResourceLocation legsDeck(LivingEntity entity, CombatState state, FlowStyle.Position position, String slot) {
        ResourceLocation kick = LEGS.getOrDefault(position.id(), java.util.Map.of()).get(slot);
        if (kick == null || "finisher".equals(slot) || !legsOnly(entity, FlowSystem.partner(entity, state))
                || FlowSystem.playerDeck(entity, position.id(), slot) != null) {
            return null; // a player's own pick for the slot wins
        }
        return kick;
    }

    static void onMoveStart(LivingEntity entity, CombatState state, ResourceLocation id, MoveFlow flow) {
        Fight f = fight(state);
        f.releasing = null;
        f.releasePaid = false;
        f.linked = RISING_DRAGON.equals(id) && f.stompLanded != Long.MIN_VALUE
                && entity.level().getGameTime() - f.stompLanded <= LINK_TICKS;
        if (f.linked && entity.level() instanceof ServerLevel level) {
            Vfx.spiral(level, entity.position().add(0, 0.2, 0), PALETTE, 0.6f, 1.6f, 1.2f); // the twist rising off the stomp
        }
        if (flow != null && flow.weight() == MoveFlow.Weight.FINISHER && id != null && id.getPath().startsWith("void_fist/")
                && f.torque >= TORQUE_MAX) {
            // a full bar: this finisher lets it all go (the bar empties now; the payoff comes on its first clean contact)
            f.releasing = id;
            f.torque = 0f;
            f.fullShown = false;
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
                release(attacker, target);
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
        addTorque(attacker, f, gain);
        if (STOMP.equals(moveId) && !guarded) {
            f.stompLanded = attacker.level().getGameTime();
        }
        if (!guarded && KICKS.contains(moveId) && attacker instanceof Player player) {
            Apprentices.progress(player, EVENT_KICK, 1f);
        }
    }

    /** Hard Point: a parry meets a hardened forearm; the blow's arm jars on it. The drill counts every parry in the style. */
    static void hardPoint(LivingEntity defender, CombatState state, LivingEntity attacker, boolean perfect) {
        if (!isVoidFist(defender) || attacker == null || !FlowSystem.worthMastering(attacker)) {
            return; // only a real opponent: no farming the drill on a chicken
        }
        if (defender instanceof Player player) {
            Apprentices.progress(player, EVENT_HARD_POINT, 1f);
        }
        if (!knows(defender, PERK_HARD_POINT)) {
            return;
        }
        Fight f = fight(state);
        f.hardUntil = defender.level().getGameTime() + HARD_POINT_HOLD;
        f.lastLanded = defender.level().getGameTime(); // a held block is part of the flow: the bar doesn't bleed
        addTorque(defender, f, TORQUE_HARD_POINT * (perfect ? 1f : 0.5f));
        CombatSystem.addPostureDamage(attacker, perfect ? HARD_POINT_PERFECT_POSTURE : HARD_POINT_POSTURE);
        if (defender.level() instanceof ServerLevel level) {
            // at the raised forearm: chest height, a little forward and to the lead (left) side
            Vec3 fwd = Vec3.directionFromRotation(0, defender.getYRot());
            Vec3 at = defender.position().add(0, 1.15, 0).add(fwd.scale(0.45)).add(new Vec3(fwd.z, 0, -fwd.x).scale(0.2));
            Vfx.burst(level, Vfx.glow(STONE, 0x3A3A38, 0.3f, 0.08f, 6), at, perfect ? 10 : 6, 0.15, 0.02);
            level.playSound(null, defender.getX(), defender.getY(), defender.getZ(), SoundEvents.STONE_HIT,
                    SoundSource.PLAYERS, 1.0f, perfect ? 0.6f : 0.8f);
        }
        if (perfect && defender instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.noirm.void_fist.hard_point").withStyle(ChatFormatting.GRAY), true);
        }
    }

    /** The foot plants: the ground cracks round him (dust, a stone ring, the block's sound) and shakes those standing near. */
    static void shock(LivingEntity entity, boolean big) {
        if (!(entity.level() instanceof ServerLevel level) || !entity.onGround()) {
            return; // a stomp in the air plants nothing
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
        for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, entity.getBoundingBox().inflate(SHOCK_RADIUS, 0.5, SHOCK_RADIUS),
                e -> e != entity && e.isAlive() && e.onGround() && e.distanceToSqr(entity) <= SHOCK_RADIUS * SHOCK_RADIUS
                        && e != FlowSystem.partner(entity, CombatStates.get(entity)) && !e.isAlliedTo(entity)
                        && FlowSystem.worthMastering(e) && !dodging(e))) {
            CombatSystem.addPostureDamage(near, big ? SHOCK_POSTURE_BIG : SHOCK_POSTURE); // the ground jumps under them
        }
    }

    /** Whether {@code e} is inside a dodge's invulnerable frames (the quake passes under a dodge, as a blow does). */
    static boolean dodging(LivingEntity e) {
        CombatState s = CombatStates.get(e);
        return s.phase() == CombatPhase.DODGE && s.phaseTime() < s.dodgeIframes();
    }

    /** A release lands: the coil let go in one blow (a gold ring and spiral at the impact, the word, Suiryu's drill). */
    static void release(LivingEntity entity, LivingEntity target) {
        if (entity.level() instanceof ServerLevel level) {
            Vec3 at = target == null ? entity.position() : target.position();
            Vfx.burst(level, Vfx.ring(PALETTE.accent(), 1.6f, 10), at.add(0, 0.1, 0), 1, 0, 0);
            Vfx.spiral(level, at.add(0, 0.4, 0), PALETTE, 0.8f, 1.2f, 1.5f);
            level.playSound(null, entity.getX(), entity.getY(), entity.getZ(), SoundEvents.PLAYER_ATTACK_STRONG,
                    SoundSource.PLAYERS, 0.9f, 0.7f);
        }
        if (entity instanceof Player player) {
            Apprentices.progress(player, EVENT_RELEASE, 1f);
            player.displayClientMessage(Component.translatable("message.noirm.void_fist.release").withStyle(ChatFormatting.GOLD), true);
        }
    }
}
