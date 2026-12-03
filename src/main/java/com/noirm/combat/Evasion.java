package com.noirm.combat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * One evasion, loaded from {@code data/<namespace>/combat/evasions/<path>.json} (the wave brief is
 * {@code docs/WAVE_COMBAT_EVASION.md}; how to add one is in {@code docs/COMBAT_DESIGN.md}). The dodge key (and NPC AI)
 * asks {@link Evasions#choose}: of the evasions a fighter may use ({@link Who}) whose context matches ({@link When}),
 * the one with the highest {@code priority} goes off.
 *
 * @param priority   higher wins when several match (the roll is 0)
 * @param fromStyle  take the motion, timing, cost and look from the style's own dodge ({@code identity.dodge}); the
 *                   roll does, so every style's dodge stays as it was
 * @param action     {@code move} (a dodge), {@code substitution} (arms the Substitution: a log takes the next hit) or
 *                   {@code jutsu} (casts {@code jutsu} as a reflex: Body Flicker, Rotation)
 * @param jutsu      the jutsu it needs and casts (its chakra and cooldown are paid); the fighter must know it
 * @param motion     how it moves the body
 * @param timing     how long it lasts, its invulnerable start and its perfect window
 * @param cost       stamina (× {@link CombatSystem#DODGE_STAMINA_COST}), chakra and its own cooldown
 * @param animations its look per direction ({@code forward}, {@code back}, {@code left}, {@code right}) or {@code any}
 * @param when       the context it needs
 * @param who        who may use it
 * @param followUps  what it can cancel into, each with its window
 * @param npcWeight  × how often NPC AI reaches for it when it matches (0 = never)
 */
public record Evasion(int priority, boolean fromStyle, Action action, Optional<ResourceLocation> jutsu, Motion motion, Timing timing,
                      Cost cost, Map<String, ResourceLocation> animations, When when, Who who, List<FollowUp> followUps, float npcWeight) {

    public static final Codec<Evasion> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.INT.optionalFieldOf("priority", 0).forGetter(Evasion::priority),
            Codec.BOOL.optionalFieldOf("from_style", false).forGetter(Evasion::fromStyle),
            Codec.STRING.xmap(Action::of, Action::id).optionalFieldOf("action", Action.MOVE).forGetter(Evasion::action),
            ResourceLocation.CODEC.optionalFieldOf("jutsu").forGetter(Evasion::jutsu),
            Motion.CODEC.optionalFieldOf("motion", Motion.DEFAULT).forGetter(Evasion::motion),
            Timing.CODEC.optionalFieldOf("timing", Timing.DEFAULT).forGetter(Evasion::timing),
            Cost.CODEC.optionalFieldOf("cost", Cost.DEFAULT).forGetter(Evasion::cost),
            Codec.unboundedMap(Codec.STRING, ResourceLocation.CODEC).optionalFieldOf("animations", Map.of()).forGetter(Evasion::animations),
            When.CODEC.optionalFieldOf("when", When.ANY).forGetter(Evasion::when),
            Who.CODEC.optionalFieldOf("who", Who.ANYONE).forGetter(Evasion::who),
            FollowUp.CODEC.listOf().optionalFieldOf("follow_ups", List.of()).forGetter(Evasion::followUps),
            Codec.floatRange(0f, 10f).optionalFieldOf("npc_weight", 1f).forGetter(Evasion::npcWeight)
    ).apply(i, Evasion::new));

    /** The follow-up of this kind, if it has one. */
    public Optional<FollowUp> followUp(FollowUp.Kind kind) {
        for (FollowUp f : followUps) {
            if (f.kind() == kind) {
                return Optional.of(f);
            }
        }
        return Optional.empty();
    }

    public enum Action {
        MOVE("move"), SUBSTITUTION("substitution"), JUTSU("jutsu");

        private final String id;

        Action(String id) {
            this.id = id;
        }

        public String id() {
            return id;
        }

        static Action of(String id) {
            for (Action a : values()) {
                if (a.id.equals(id)) {
                    return a;
                }
            }
            return MOVE;
        }
    }

    /**
     * @param type      {@code dash} (a push in the chosen direction), {@code orbit} (around the target you're locked
     *                  on, ending facing them), {@code wall} (off the wall you're next to, away and up), {@code none}
     * @param direction {@code input} (where you steer; none = back), {@code back}, {@code random_side}
     * @param speed     how hard it pushes (× {@link CombatSystem#DODGE_SPEED})
     * @param lift      upward speed (blocks/tick); in the air an evasion with lift replaces your fall
     * @param curve     optional: the push is applied again on each of these ticks, × the value (a displacement curve);
     *                  empty = one push and the body slides
     * @param arc       {@code orbit}: degrees travelled around the target
     */
    public record Motion(String type, String direction, float speed, float lift, List<Float> curve, float arc) {
        public static final Motion DEFAULT = new Motion("dash", "input", 1f, 0.12f, List.of(), 70f);
        public static final Codec<Motion> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.optionalFieldOf("type", "dash").forGetter(Motion::type),
                Codec.STRING.optionalFieldOf("direction", "input").forGetter(Motion::direction),
                Codec.floatRange(0f, 4f).optionalFieldOf("speed", 1f).forGetter(Motion::speed),
                Codec.floatRange(0f, 2f).optionalFieldOf("lift", 0.12f).forGetter(Motion::lift),
                Codec.floatRange(0f, 4f).listOf().optionalFieldOf("curve", List.of()).forGetter(Motion::curve),
                Codec.floatRange(0f, 360f).optionalFieldOf("arc", 70f).forGetter(Motion::arc)
        ).apply(i, Motion::new));
    }

    /** @param ticks how long it lasts; @param iframes its invulnerable start; @param perfect a hit this early is a perfect dodge */
    public record Timing(int ticks, int iframes, int perfect) {
        public static final Timing DEFAULT = new Timing(CombatSystem.DODGE_TICKS, CombatSystem.DODGE_IFRAMES, CombatSystem.PERFECT_DODGE_TICKS);
        public static final Codec<Timing> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(1, 60).optionalFieldOf("ticks", CombatSystem.DODGE_TICKS).forGetter(Timing::ticks),
                Codec.intRange(0, 60).optionalFieldOf("iframes", CombatSystem.DODGE_IFRAMES).forGetter(Timing::iframes),
                Codec.intRange(0, 30).optionalFieldOf("perfect", CombatSystem.PERFECT_DODGE_TICKS).forGetter(Timing::perfect)
        ).apply(i, Timing::new));
    }

    /** @param stamina × {@link CombatSystem#DODGE_STAMINA_COST}; @param chakra chakra on top (players); @param cooldown ticks before it can be used again */
    public record Cost(float stamina, float chakra, int cooldown) {
        public static final Cost DEFAULT = new Cost(1f, 0f, 0);
        public static final Codec<Cost> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.floatRange(0f, 10f).optionalFieldOf("stamina", 1f).forGetter(Cost::stamina),
                Codec.floatRange(0f, 1000f).optionalFieldOf("chakra", 0f).forGetter(Cost::chakra),
                Codec.intRange(0, 6000).optionalFieldOf("cooldown", 0).forGetter(Cost::cooldown)
        ).apply(i, Cost::new));
    }

    /**
     * The context it needs. Each flag: {@code true} = must be so, {@code false} = must not be, absent = either.
     *
     * @param directions where the fighter steers: any of {@code forward}, {@code back}, {@code side}, {@code none} (empty = any)
     * @param backHeld   S held for a moment ({@link Evasions#BACK_HELD_TICKS}), not just tapped
     * @param lockedOn   locked on to a target
     * @param airborne   off the ground for a few ticks
     * @param nearWall   a wall right where you dodge (or beside you in the air)
     * @param incoming   a hit is landing right now (an enemy's last wind-up ticks or its active frames)
     * @param crouching  the ninja modifier (sneak held): ninja techniques
     * @param guarding   guard held
     */
    public record When(List<String> directions, Optional<Boolean> backHeld, Optional<Boolean> lockedOn, Optional<Boolean> airborne,
                       Optional<Boolean> nearWall, Optional<Boolean> incoming, Optional<Boolean> crouching, Optional<Boolean> guarding) {
        public static final When ANY = new When(List.of(), Optional.empty(), Optional.empty(), Optional.empty(), Optional.empty(),
                Optional.empty(), Optional.empty(), Optional.empty());
        public static final Codec<When> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.listOf().optionalFieldOf("direction", List.of()).forGetter(When::directions),
                Codec.BOOL.optionalFieldOf("back_held").forGetter(When::backHeld),
                Codec.BOOL.optionalFieldOf("locked_on").forGetter(When::lockedOn),
                Codec.BOOL.optionalFieldOf("airborne").forGetter(When::airborne),
                Codec.BOOL.optionalFieldOf("near_wall").forGetter(When::nearWall),
                Codec.BOOL.optionalFieldOf("incoming").forGetter(When::incoming),
                Codec.BOOL.optionalFieldOf("crouching").forGetter(When::crouching),
                Codec.BOOL.optionalFieldOf("guarding").forGetter(When::guarding)
        ).apply(i, When::new));

        boolean matches(EvasionContext c) {
            return (directions.isEmpty() || directions.contains(c.direction()))
                    && flag(backHeld, c.backHeld()) && flag(lockedOn, c.lockTarget() != null) && flag(airborne, c.airborne())
                    && flag(nearWall, c.wallNormal() != null) && flag(incoming, c.incoming() != null)
                    && flag(crouching, c.crouching()) && flag(guarding, c.guarding());
        }

        private static boolean flag(Optional<Boolean> want, boolean actual) {
            return want.isEmpty() || want.get() == actual;
        }
    }

    /**
     * Who may use it (all must hold; empty = anyone).
     *
     * @param styles     only while fighting in one of these styles
     * @param clans      only for these clans (clan ids, e.g. {@code hyuga})
     * @param minClass   at least this class (D, C, B, A, S: {@code bounty.NinjaClass})
     * @param minTaijutsu at least this much taijutsu
     * @param minSpeed   at least this much speed
     */
    public record Who(List<ResourceLocation> styles, List<String> clans, Optional<String> minClass, float minTaijutsu, float minSpeed) {
        public static final Who ANYONE = new Who(List.of(), List.of(), Optional.empty(), 0f, 0f);
        public static final Codec<Who> CODEC = RecordCodecBuilder.create(i -> i.group(
                ResourceLocation.CODEC.listOf().optionalFieldOf("styles", List.of()).forGetter(Who::styles),
                Codec.STRING.listOf().optionalFieldOf("clans", List.of()).forGetter(Who::clans),
                Codec.STRING.optionalFieldOf("min_class").forGetter(Who::minClass),
                Codec.floatRange(0f, 10000f).optionalFieldOf("min_taijutsu", 0f).forGetter(Who::minTaijutsu),
                Codec.floatRange(0f, 10000f).optionalFieldOf("min_speed", 0f).forGetter(Who::minSpeed)
        ).apply(i, Who::new));
    }

    /**
     * What an evasion can cancel into.
     *
     * @param kind   {@code counter} (after a perfect dodge: the style's counter, from behind or beside), {@code dash_strike}
     *               (the next attack comes out as a dash strike), {@code fast_attack} (the next attack's wind-up is cut to
     *               {@link CombatSystem#FAST_ATTACK_WINDUP}), {@code jutsu} (a jutsu may start before it ends),
     *               {@code evasion} (another evasion, from {@code into}, before it ends)
     * @param window ticks it stays open
     * @param opens  the evasion's tick it opens on (-1 = when the i-frames end; counters open on the perfect dodge)
     * @param into   {@code evasion}: the evasions it can chain into
     */
    public record FollowUp(Kind kind, int window, int opens, List<ResourceLocation> into) {
        public static final Codec<FollowUp> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.comapFlatMap(Kind::parse, Kind::id).fieldOf("type").forGetter(FollowUp::kind),
                Codec.intRange(0, 100).optionalFieldOf("window", 10).forGetter(FollowUp::window),
                Codec.intRange(-1, 60).optionalFieldOf("opens", -1).forGetter(FollowUp::opens),
                ResourceLocation.CODEC.listOf().optionalFieldOf("into", List.of()).forGetter(FollowUp::into)
        ).apply(i, FollowUp::new));

        /** The evasion tick this opens on. */
        public int opensAt(Timing timing) {
            return opens >= 0 ? opens : timing.iframes();
        }

        public enum Kind {
            COUNTER("counter"), DASH_STRIKE("dash_strike"), FAST_ATTACK("fast_attack"), JUTSU("jutsu"), EVASION("evasion");

            private final String id;

            Kind(String id) {
                this.id = id;
            }

            public String id() {
                return id;
            }

            static com.mojang.serialization.DataResult<Kind> parse(String id) {
                for (Kind k : values()) {
                    if (k.id.equals(id)) {
                        return com.mojang.serialization.DataResult.success(k);
                    }
                }
                return com.mojang.serialization.DataResult.error(() -> "unknown follow-up type " + id);
            }
        }
    }
}
