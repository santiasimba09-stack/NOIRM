package com.noirm.combat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.util.Map;
import java.util.Optional;

/**
 * One attack, loaded from {@code data/<namespace>/combat/moves/<path>.json}. Times are in ticks
 * (20 per second).
 *
 * @param animation player animation to play (from {@code assets/<ns>/player_animation/})
 * @param timing    how long each phase lasts
 * @param hit       what happens to whoever is hit
 * @param next      combo routes: which move follows when this one is followed by each input
 * @param variants  the move that comes out instead while the fighter is in a given sub-stance
 *                  (a low sweep when crouching, an air kick in the air…)
 * @param effects   the move's own extra hooks (stamina drain, backstab, aerial, armour, recoil; see {@link Effects})
 * @param tell      the tell strong NPCs show before it (see {@link Tell}, {@link CombatTells}); heavy moves without one
 *                  get {@link CombatTells#DEFAULT_TICKS} as parryable
 * @param flow      the combat redesign's data (the position it starts and ends in, its weight); only the new styles'
 *                  moves have it (see {@link MoveFlow}, {@link FlowSystem})
 */
public record CombatMove(Optional<ResourceLocation> animation, Timing timing, Hit hit, Map<AttackInput, ResourceLocation> next,
                         Map<SubStance, ResourceLocation> variants, Effects effects, Optional<Tell> tell, Optional<MoveFlow> flow) {

    public static final Codec<CombatMove> CODEC = RecordCodecBuilder.create(i -> i.group(
            ResourceLocation.CODEC.optionalFieldOf("animation").forGetter(CombatMove::animation),
            Timing.CODEC.fieldOf("timing").forGetter(CombatMove::timing),
            Hit.CODEC.fieldOf("hit").forGetter(CombatMove::hit),
            Codec.unboundedMap(AttackInput.CODEC, ResourceLocation.CODEC).optionalFieldOf("next", Map.of()).forGetter(CombatMove::next),
            Codec.unboundedMap(SubStance.CODEC, ResourceLocation.CODEC).optionalFieldOf("variants", Map.of()).forGetter(CombatMove::variants),
            Effects.CODEC.optionalFieldOf("effects", Effects.NONE).forGetter(CombatMove::effects),
            Tell.CODEC.optionalFieldOf("tell").forGetter(CombatMove::tell),
            MoveFlow.CODEC.optionalFieldOf("flow").forGetter(CombatMove::flow)
    ).apply(i, CombatMove::new));

    /** The move's weight in the redesign (jab, break, finisher), or null for an old move without a {@code flow}. */
    public MoveFlow.Weight weight() {
        return flow.map(MoveFlow::weight).orElse(null);
    }

    /**
     * A tell (the evasion wave): strong NPCs (class B and up, legends, tailed beasts) flash it before the blow.
     *
     * @param ticks how long before the hit (the wind-up is stretched to at least this; × difficulty, clamped 6-12)
     * @param type  {@code parryable} (a white glint: guard, parry or dodge it) or {@code unblockable} (a red glint and a
     *              low warning: guard can't stop it, only a dodge)
     */
    public record Tell(int ticks, Type type) {
        public static final Codec<Tell> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, 40).optionalFieldOf("ticks", CombatTells.DEFAULT_TICKS).forGetter(Tell::ticks),
                Type.CODEC.optionalFieldOf("type", Type.PARRYABLE).forGetter(Tell::type)
        ).apply(i, Tell::new));

        public enum Type implements net.minecraft.util.StringRepresentable {
            PARRYABLE("parryable"), UNBLOCKABLE("unblockable");

            public static final Codec<Type> CODEC = net.minecraft.util.StringRepresentable.fromEnum(Type::values);
            private final String name;

            Type(String name) {
                this.name = name;
            }

            @Override
            public String getSerializedName() {
                return name;
            }
        }
    }

    /**
     * A move's own hooks, on top of its style's ({@link StyleIdentity.Strike}); all optional.
     *
     * @param staminaDrain stamina knocked out of a player it hits (NPCs: half as much posture)
     * @param backstab     × damage when it lands from behind
     * @param aerial       × damage when thrown in the air
     * @param armour       while this move winds up and strikes, hits don't stagger you and this share of their
     *                     damage is shrugged off (an armoured strike: Iron Body, sumo)
     * @param recoil       after it lands, you spring this far back (blocks/tick): hit and run
     */
    public record Effects(float staminaDrain, float backstab, float aerial, float armour, float recoil) {
        public static final Effects NONE = new Effects(0f, 1f, 1f, 0f, 0f);
        public static final Codec<Effects> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.floatRange(0f, 100f).optionalFieldOf("stamina_drain", 0f).forGetter(Effects::staminaDrain),
                Codec.floatRange(0.5f, 4f).optionalFieldOf("backstab", 1f).forGetter(Effects::backstab),
                Codec.floatRange(0.5f, 4f).optionalFieldOf("aerial", 1f).forGetter(Effects::aerial),
                Codec.floatRange(0f, 0.9f).optionalFieldOf("armour", 0f).forGetter(Effects::armour),
                Codec.floatRange(0f, 2f).optionalFieldOf("recoil", 0f).forGetter(Effects::recoil)
        ).apply(i, Effects::new));
    }

    public int totalTicks() {
        return timing.windup() + timing.active() + timing.recovery();
    }

    /**
     * @param windup      telegraph before the hit lands (stretched by the opponent's perception)
     * @param active      ticks during which the attack can connect
     * @param recovery    ticks after the attack before you're free again
     * @param cancelAfter ticks into recovery after which the next attack (combo) may start
     */
    public record Timing(int windup, int active, int recovery, int cancelAfter) {
        public static final Codec<Timing> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, 200).fieldOf("windup").forGetter(Timing::windup),
                Codec.intRange(1, 200).fieldOf("active").forGetter(Timing::active),
                Codec.intRange(0, 200).fieldOf("recovery").forGetter(Timing::recovery),
                Codec.intRange(0, 200).optionalFieldOf("cancel_after", 0).forGetter(Timing::cancelAfter)
        ).apply(i, Timing::new));
    }

    /**
     * @param damage    health damage before stat multipliers
     * @param posture   posture damage (how fast it breaks a guard)
     * @param range     reach in blocks
     * @param arc       width of the swing in degrees, centred on where the attacker faces
     * @param knockback horizontal push
     * @param lift      upward launch speed (launchers)
     * @param lunge     forward step the attacker takes when the hit comes out
     * @param hitstun   ticks the target is stunned (interrupts their attack)
     * @param hitstop   ticks both fighters freeze on impact (the "weight" of a hit)
     * @param shake     camera shake strength, 0–1
     * @param knockdown the target is floored: a long stun
     * @param chakra    chakra knocked out of the target (Gentle Fist strikes the chakra network)
     * @param pierce    fraction of the damage a guard can't stop (0 = normal guard)
     * @param clinch    {@code grab} starts a clinch, {@code hold} keeps it, {@code release} ends it
     * @param guardBreak a guard that blocks it breaks at once (posture break); a parry still beats it
     * @param ender     how a combo ender finishes the target: {@code launch} (sends them flying up),
     *                  {@code knockdown} (crumples them to the floor), {@code splat} (blasts them
     *                  away, into a wall if there is one), or {@code none}
     */
    public record Hit(float damage, float posture, float range, float arc, float knockback, float lift,
                      float lunge, int hitstun, int hitstop, float shake, boolean knockdown, float chakra,
                      float pierce, Clinch clinch, boolean guardBreak, Ender ender) {
        public static final Codec<Hit> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.floatRange(0, 1000).fieldOf("damage").forGetter(Hit::damage),
                Codec.floatRange(0, 1000).optionalFieldOf("posture", 0f).forGetter(Hit::posture),
                Codec.floatRange(0, 16).optionalFieldOf("range", 2.5f).forGetter(Hit::range),
                Codec.floatRange(1, 360).optionalFieldOf("arc", 90f).forGetter(Hit::arc),
                Codec.floatRange(0, 5).optionalFieldOf("knockback", 0.2f).forGetter(Hit::knockback),
                Codec.floatRange(0, 3).optionalFieldOf("lift", 0f).forGetter(Hit::lift),
                Codec.floatRange(0, 3).optionalFieldOf("lunge", 0f).forGetter(Hit::lunge),
                Codec.intRange(0, 100).optionalFieldOf("hitstun", 6).forGetter(Hit::hitstun),
                Codec.intRange(0, 20).optionalFieldOf("hitstop", 2).forGetter(Hit::hitstop),
                Codec.floatRange(0, 1).optionalFieldOf("shake", 0.3f).forGetter(Hit::shake),
                Codec.BOOL.optionalFieldOf("knockdown", false).forGetter(Hit::knockdown),
                Codec.floatRange(0, 1000).optionalFieldOf("chakra", 0f).forGetter(Hit::chakra),
                Codec.floatRange(0, 1).optionalFieldOf("pierce", 0f).forGetter(Hit::pierce),
                Clinch.CODEC.optionalFieldOf("clinch", Clinch.NONE).forGetter(Hit::clinch),
                Codec.BOOL.optionalFieldOf("guard_break", false).forGetter(Hit::guardBreak),
                Ender.CODEC.optionalFieldOf("ender", Ender.NONE).forGetter(Hit::ender)
        ).apply(i, Hit::new));

        /** How a combo ender finishes its target (see {@link CombatSystem}'s ENDER constants). */
        public enum Ender implements net.minecraft.util.StringRepresentable {
            NONE("none"), LAUNCH("launch"), KNOCKDOWN("knockdown"), SPLAT("splat");

            public static final Codec<Ender> CODEC = net.minecraft.util.StringRepresentable.fromEnum(Ender::values);
            private final String name;

            Ender(String name) {
                this.name = name;
            }

            @Override
            public String getSerializedName() {
                return name;
            }
        }

        /** How a move takes part in a clinch (grappling at close range). */
        public enum Clinch implements net.minecraft.util.StringRepresentable {
            NONE("none"), GRAB("grab"), HOLD("hold"), RELEASE("release");

            public static final Codec<Clinch> CODEC = net.minecraft.util.StringRepresentable.fromEnum(Clinch::values);
            private final String name;

            Clinch(String name) {
                this.name = name;
            }

            @Override
            public String getSerializedName() {
                return name;
            }
        }

        /** This much hit-stop (or more) makes a hit heavy. Was 4 before the 2026-11 rebuild shortened hit-stops by a tick. */
        public static final int HEAVY_HITSTOP = 3;

        /**
         * A "blow" that does nothing to whoever it touches (Water Stream's Stone in the Stream: a palm laid in the line of
         * attack): no damage, posture, push, lift, chakra, stun, clinch or ender. Its active frames sweep nobody, so it
         * lands no hit (a zero-damage hit would still count for training, Garou's Hunger and parries).
         */
        public boolean touchesNothing() {
            return damage <= 0f && posture <= 0f && knockback <= 0f && lift <= 0f && chakra <= 0f && hitstun == 0
                    && !knockdown && !guardBreak && clinch == Clinch.NONE && ender == Ender.NONE;
        }

        /** Heavy hits get weightier sounds and particles (and perception focus, gore). Enders always count. */
        public boolean isHeavy() {
            return hitstop >= HEAVY_HITSTOP || ender != Ender.NONE;
        }
    }
}
