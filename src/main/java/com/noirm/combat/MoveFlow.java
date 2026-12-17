package com.noirm.combat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.StringRepresentable;

/**
 * A move's part in the combat redesign (docs/COMBAT_DESIGN.md "The combat redesign"): the flow position it starts in and
 * ends in (N1), and its weight (N3). Only the new styles' moves carry it; the old styles' moves don't.
 *
 * @param from   the position this move can be thrown from (its style's {@link FlowStyle.Position#id()})
 * @param to     the position it leaves you in (the next press picks from that position's deck); defaults to {@code from}
 * @param weight jab (fast, chains, safe on block), break (slower, cracks a guard: a blocked break lets
 *               {@link FlowSystem#BREAK_GUARD_KEEP} through) or finisher (the string's last hit)
 * @param palms  how many times the move hits in its active frames (Water Stream's Flowing Palms: 5; Rock Smash and the ultimate: 12).
 *               Each palm is a full hit of the move's {@code hit} block, so its damage is per palm. 1 for most moves.
 * @param pull   blocks a clean hit drags the target toward the attacker (Silver Hook), 0 for none. Lives here and not
 *               in the move's {@code hit} block, which is at the codec's sixteen-field limit.
 */
public record MoveFlow(String from, String to, Weight weight, int palms, float pull) {
    public static final Codec<MoveFlow> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("from").forGetter(MoveFlow::from),
            Codec.STRING.optionalFieldOf("to", "").forGetter(MoveFlow::to),
            Weight.CODEC.optionalFieldOf("weight", Weight.JAB).forGetter(MoveFlow::weight),
            Codec.intRange(1, 20).optionalFieldOf("palms", 1).forGetter(MoveFlow::palms),
            Codec.floatRange(0f, 4f).optionalFieldOf("pull", 0f).forGetter(MoveFlow::pull)
    ).apply(i, MoveFlow::new));

    /** A one-hit move with no pull. */
    public MoveFlow(String from, String to, Weight weight) {
        this(from, to, weight, 1, 0f);
    }

    /** Where the move leaves you: {@code to}, or {@code from} when it names none. */
    public String end() {
        return to.isEmpty() ? from : to;
    }

    /** The three move weights (N3). */
    public enum Weight implements StringRepresentable {
        JAB("jab"), BREAK("break"), FINISHER("finisher");

        public static final Codec<Weight> CODEC = StringRepresentable.fromEnum(Weight::values);
        private final String name;

        Weight(String name) {
            this.name = name;
        }

        @Override
        public String getSerializedName() {
            return name;
        }
    }
}
