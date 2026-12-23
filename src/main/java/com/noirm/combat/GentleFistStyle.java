package com.noirm.combat;

import com.noirm.Noirm;
import com.noirm.dojutsu.Byakugan;
import com.noirm.dojutsu.HyugaPackets;
import com.noirm.dojutsu.HyugaPackets.Kind;
import com.noirm.dojutsu.Tenketsu;
import com.noirm.jutsu.HyugaTechniques;
import com.noirm.player.ShinobiCapability;
import com.noirm.sound.NoirmSounds;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.Set;

/**
 * The Gentle Fist (docs/WAVE_BOTH_EYES.md), the Hyūga's palm art, as a flow style. Low, side-on, open hands, always going
 * round the other fighter and never jumping away from them.
 * <ul>
 *   <li><b>Three positions</b> (tools/animgen/gen_flow_styles.py): <b>Field</b>, the long low stance at the edge of the
 *       circle; <b>Circle</b>, side-on and walking round them; <b>Heart</b>, inside their arms.</li>
 *   <li><b>Gates</b> ({@link Tenketsu}): every palm closes chakra points where you look. Knee Gate goes for the legs, Wrist
 *       Gate for the arms, Temple Gate for the head, Heart Gate and the two finishers for the chest, Turning Heaven for
 *       everyone round you ({@link #GATES}).</li>
 *   <li><b>The trigram</b> (0-100) grows under your feet with every palm that lands ({@link #bar}); a hit taken breaks a
 *       piece off. Full, the next finisher is {@link #OPEN_FIELD}: it opens the field and the 64 Palms follow, in rhythm
 *       ({@link HyugaTechniques}).</li>
 *   <li><b>The circle</b>: Willow Step, Turning Palm, Gliding Gate and Temple Gate carry you round the enemy, to the side
 *       you are strafing to.</li>
 *   <li><b>Far Palm</b>: with nobody within {@value #NEAR} blocks and someone within {@value #FAR}, the heavy palm is
 *       charged and thrown: the blow crosses the gap.</li>
 * </ul>
 */
public final class GentleFistStyle {
    public static final ResourceLocation STYLE = Noirm.id("gentle_fist");
    public static final String FIELD = "field", CIRCLE = "circle", HEART = "heart";
    public static final ResourceLocation OPEN_FIELD = move("open_field"), FAR_PALM = move("far_palm"),
            TURNING_HEAVEN = move("turning_heaven"), NEEDLES = move("needle_palms");
    /** The gate a move goes for, whatever its thrower looks at. */
    public static final Map<ResourceLocation, Tenketsu.Gate> GATES = Map.of(
            move("knee_gate"), Tenketsu.Gate.LEGS, move("wrist_gate"), Tenketsu.Gate.ARMS, move("temple_gate"), Tenketsu.Gate.HEAD,
            move("heart_gate"), Tenketsu.Gate.CHEST, move("falling_mountain"), Tenketsu.Gate.CHEST,
            move("hollow_breath"), Tenketsu.Gate.CHEST);
    /** Moves that step round the enemy as they start. */
    static final Set<ResourceLocation> ROUND = Set.of(move("willow_step"), move("turning_palm"), move("gliding_gate"), move("temple_gate"));
    /** How hard a step round goes, blocks a tick. */
    static final double STEP = 0.42;

    public static final float FULL = 100f;
    /** What the bar gets for a jab, a break and a finisher that land, for one into a guard, and for a gate shut. */
    public static final float BAR_JAB = 7f, BAR_BREAK = 12f, BAR_FINISHER = 16f, BAR_GUARDED = 3f, BAR_GATE = 12f;
    /** What a clean hit taken breaks off, and the bleed after this many ticks without landing anything. */
    public static final float BAR_TAKEN = 9f, BAR_BLEED = 0.6f;
    public static final int BAR_IDLE = 80;
    /** A half-filled trigram is kept this long after the last blow. */
    static final int FIGHT_MEMORY = 300;
    public static final double NEAR = 3.1, FAR = 5.6;

    private GentleFistStyle() {}

    static ResourceLocation move(String path) {
        return Noirm.id("gentle_fist/" + path);
    }

    /** What a palm of this style is worth. {@code power}: 0 a needle palm to 1 a finisher, for the look of it. */
    public record Blow(float points, float power) {}

    /** The blow {@code move} strikes (null or another style's move: a plain light or heavy palm). */
    public static Blow blow(ResourceLocation move, boolean heavy) {
        CombatMove def = move == null ? null : CombatData.move(move);
        MoveFlow.Weight weight = def == null || def.flow().isEmpty() ? heavy ? MoveFlow.Weight.BREAK : MoveFlow.Weight.JAB : def.flow().get().weight();
        if (NEEDLES.equals(move)) {
            return new Blow(Byakugan.JAB_POINTS * 0.5f, 0f);
        }
        return switch (weight) {
            case FINISHER -> new Blow(Byakugan.FINISHER_POINTS, 1f);
            case BREAK -> new Blow(Byakugan.BREAK_POINTS, 0.6f);
            default -> new Blow(Byakugan.JAB_POINTS, 0.25f);
        };
    }

    /**
     * Whether {@code attacker}'s bare hands strike chakra points: the eye open, and no other art in them (the Gentle Fist
     * itself, or hands that never learned a style).
     */
    public static boolean strikes(LivingEntity attacker) {
        if (!Byakugan.isActive(attacker) || !FlowSystem.bareHanded(attacker)) {
            return false;
        }
        ResourceLocation style = CombatSystem.styleFor(attacker);
        return STYLE.equals(style) || CombatData.DEFAULT_STYLE.equals(style) || FlowSystem.UNTRAINED.equals(style);
    }

    /** The gate {@code move} always strikes, or null: the one it is aimed at. */
    public static Tenketsu.Gate gate(ResourceLocation move) {
        return move == null ? null : GATES.get(move);
    }

    static final class Fight {
        float bar;
        long lastLanded = Long.MIN_VALUE;
        int paid = -1, stepped = -1, shown = -1, shownAt;
        boolean told;
    }

    private static Fight fight(CombatState state) {
        return state.fight().styleState(Fight.class, Fight::new);
    }

    private static Fight fightIfPresent(CombatState state) {
        return state == null || state.fight == null ? null : state.fight.styleStateIfPresent(Fight.class);
    }

    public static float bar(CombatState state) {
        Fight f = fightIfPresent(state);
        return f == null ? 0f : f.bar;
    }

    /** Sets the bar (tests, {@code /noirm duel trigram}). */
    public static void setBar(LivingEntity entity, float bar) {
        fight(CombatStates.get(entity)).bar = Mth.clamp(bar, 0f, FULL);
    }

    private static void add(LivingEntity entity, Fight f, float amount) {
        boolean before = f.bar >= FULL;
        f.bar = Mth.clamp(f.bar + amount, 0f, FULL);
        if (!before && f.bar >= FULL) {
            entity.level().playSound(null, entity.getX(), entity.getY(), entity.getZ(), NoirmSounds.TRIGRAM_FULL.get(), SoundSource.PLAYERS, 0.7f, 1f);
            if (entity instanceof Player player && !f.told && knows64(entity)) {
                f.told = true;
                player.displayClientMessage(Component.translatable("message.noirm.gentle_fist.full"), true);
            }
        }
    }

    /** Knows the 64 Palms: a player learns them, an NPC of the clan has them. */
    static boolean knows64(LivingEntity entity) {
        return !(entity instanceof Player player)
                || ShinobiCapability.get(player).map(d -> d.jutsu().knows(Byakugan.SIXTY_FOUR_PALMS)).orElse(false);
    }

    /** The weight of what {@code f} has to show: the trigram on the ground, told to everyone near when it changes. */
    private static void trigram(LivingEntity entity, Fight f, long now) {
        int share = Math.round(f.bar / 5f);
        if (share != f.shown || share > 0 && now - f.shownAt >= 30) {
            f.shown = share;
            f.shownAt = (int) now;
            HyugaPackets.show(entity, Kind.TRIGRAM, share == 0 ? 0 : 50, f.bar / FULL, 0);
        }
    }

    public static final FlowHooks HOOKS = new FlowHooks() {
        @Override
        public ResourceLocation deckOverride(LivingEntity entity, CombatState state, FlowStyle.Position position, String slot) {
            if (!"heavy".equals(slot) || CombatSystem.findTarget(entity, NEAR) != null) {
                return null;
            }
            LivingEntity far = CombatSystem.findTarget(entity, FAR);
            return far != null && far.distanceTo(entity) > NEAR ? FAR_PALM : null;
        }

        @Override
        public boolean pickable(ResourceLocation moveId) {
            return !OPEN_FIELD.equals(moveId) && !FAR_PALM.equals(moveId);
        }

        @Override
        public boolean copyable(ResourceLocation moveId) {
            return false; // whose hands don't know the eye can't close a point
        }

        @Override
        public ResourceLocation finisherOverride(LivingEntity entity, CombatState state, FlowStyle.Position position) {
            return bar(state) >= FULL && Byakugan.isActive(entity) && knows64(entity) ? OPEN_FIELD : null;
        }

        @Override
        public void onMoveStart(LivingEntity entity, CombatState state, ResourceLocation id, MoveFlow flow) {
            Fight f = fight(state);
            if (ROUND.contains(id) && f.stepped != state.moveSerial()) {
                f.stepped = state.moveSerial();
                stepRound(entity, state);
            }
        }

        @Override
        public void onHitLanded(LivingEntity attacker, CombatState state, LivingEntity target, ResourceLocation moveId, boolean guarded) {
            Fight f = fight(state);
            f.lastLanded = attacker.level().getGameTime();
            attacker.level().playSound(null, target.getX(), target.getY() + 1, target.getZ(),
                    (blow(moveId, false).power() >= 0.5f ? NoirmSounds.PALM_HEAVY : NoirmSounds.PALM).get(), SoundSource.PLAYERS, 1f,
                    0.95f + attacker.getRandom().nextFloat() * 0.1f);
            if (f.paid == state.moveSerial() || !Byakugan.isActive(attacker) || !FlowSystem.worthMastering(target)) {
                return;
            }
            f.paid = state.moveSerial();
            float power = blow(moveId, false).power();
            add(attacker, f, guarded ? BAR_GUARDED : power >= 1f ? BAR_FINISHER : power >= 0.5f ? BAR_BREAK : BAR_JAB);
        }

        @Override
        public void afterHit(LivingEntity attacker, CombatState state, LivingEntity target, CombatState targetState,
                             ResourceLocation moveId, boolean guarded, float damage) {
            if (OPEN_FIELD.equals(moveId)) {
                fight(state).bar = 0f;
                if (!guarded && target.isAlive()) {
                    HyugaTechniques.openField(attacker, target);
                }
            } else if (TURNING_HEAVEN.equals(moveId)) {
                HyugaPackets.show(attacker, Kind.DOME, 5, 2.4f, 1);
            } else if (FAR_PALM.equals(moveId)) {
                HyugaPackets.show(attacker, Kind.AIR, 8, target.distanceTo(attacker), 0);
            }
        }

        @Override
        public void onHitTaken(LivingEntity target, CombatState state, LivingEntity attacker, CombatState attackerState,
                               ResourceLocation moveId, CombatMove move, boolean guarded) {
            Fight f = fightIfPresent(state);
            if (f != null && !guarded) {
                f.bar = Math.max(0f, f.bar - BAR_TAKEN);
            }
        }

        @Override
        public void tick(LivingEntity entity, CombatState state, FlowFight fight, long now) {
            Fight f = fight.styleState(Fight.class, Fight::new);
            if (f.bar > 0f && f.lastLanded != Long.MIN_VALUE && now - f.lastLanded > BAR_IDLE) {
                f.bar = Math.max(0f, f.bar - BAR_BLEED);
            }
            f.told &= f.bar >= FULL * 0.9f;
            trigram(entity, f, now);
        }

        @Override
        public float resource(CombatState state) {
            return bar(state);
        }

        @Override
        public boolean keepFightAlive(CombatState state, long quiet, long now) {
            return quiet <= FIGHT_MEMORY && bar(state) > 0f;
        }

        @Override
        public void onStyleLeft(LivingEntity entity, CombatState state, FlowFight fight) {
            Fight f = fight.styleStateIfPresent(Fight.class);
            if (f != null) {
                f.bar = 0f;
                trigram(entity, f, entity.level().getGameTime());
            }
        }

        @Override
        public int trailColour(LivingEntity entity, CombatState state, ResourceLocation moveId, int base) {
            return Byakugan.colour(entity);
        }
    };

    /** A gate shut under {@code attacker}'s palm: the trigram takes a bite. */
    public static void gateShut(LivingEntity attacker) {
        if (attacker != null && STYLE.equals(CombatSystem.styleFor(attacker))) {
            add(attacker, fight(CombatStates.get(attacker)), BAR_GATE);
        }
    }

    /**
     * The step round them: to the side you are moving to, or on the way you were already going. A push along the circle,
     * with just enough of a pull inwards to stay on it.
     */
    private static void stepRound(LivingEntity entity, CombatState state) {
        LivingEntity enemy = FlowSystem.partner(entity, state);
        if (enemy == null) {
            enemy = CombatSystem.findTarget(entity, 4.5);
        }
        if (enemy == null || !entity.onGround() || Tenketsu.shut(entity, Tenketsu.Gate.LEGS)) {
            return;
        }
        Vec3 to = new Vec3(enemy.getX() - entity.getX(), 0, enemy.getZ() - entity.getZ());
        double away = to.length();
        if (away < 0.3) {
            return;
        }
        to = to.scale(1 / away);
        Vec3 left = new Vec3(to.z, 0, -to.x);
        Vec3 going = entity.getDeltaMovement();
        double side = entity.xxa != 0 ? entity.xxa : going.x * left.x + going.z * left.z;
        if (Math.abs(side) < 0.02) {
            side = (state.moveSerial() / 3 & 1) == 0 ? 1 : -1;
        }
        double keep = Mth.clamp((away - 2.1) * 0.35, -0.2, 0.35);
        Vec3 push = left.scale(Math.signum(side) * STEP).add(to.scale(keep));
        entity.setDeltaMovement(push.x, going.y, push.z);
        entity.hurtMarked = true;
    }
}
