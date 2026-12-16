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
 */
public record MoveFlow(String from, String to, Weight weight) {
    public static final Codec<MoveFlow> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.STRING.fieldOf("from").forGetter(MoveFlow::from),
            Codec.STRING.optionalFieldOf("to", "").forGetter(MoveFlow::to),
            Weight.CODEC.optionalFieldOf("weight", Weight.JAB).forGetter(MoveFlow::weight)
    ).apply(i, MoveFlow::new));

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
