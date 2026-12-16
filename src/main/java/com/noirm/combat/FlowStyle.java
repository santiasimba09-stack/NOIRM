package com.noirm.combat;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.resources.ResourceLocation;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * A new style's flow (docs/COMBAT_DESIGN.md "The combat redesign"): its positions, each with a stance and a deck of moves
 * on the three attack buttons (N1, N2), the string length after which the next press throws the position's finisher, the
 * style it beats in the circle (+{@link FlowSystem#CIRCLE_POSTURE} posture damage), its trail, and its resource.
 *
 * @param positions    the style's positions; the first is where you start and where a hit sends you back to
 * @param stringLength the hit that becomes the finisher (5 = the 5th press of a string)
 * @param beats        the style this one is a little stronger against (the circle), or ""
 * @param trail        how its strikes look in the air (colour and kind; {@link Trail})
 * @param resource     the style's own resource ({@code hunger} for Garou), or ""
 * @param untrained    true for the starter style (no mastery bonuses, nothing to unlock)
 */
public record FlowStyle(List<Position> positions, int stringLength, String beats, Trail trail, String resource, boolean untrained) {
    public static final Codec<FlowStyle> CODEC = RecordCodecBuilder.create(i -> i.group(
            net.minecraft.util.ExtraCodecs.nonEmptyList(Position.CODEC.listOf()).fieldOf("positions").forGetter(FlowStyle::positions),
            Codec.intRange(2, 12).optionalFieldOf("string_length", 5).forGetter(FlowStyle::stringLength),
            Codec.STRING.optionalFieldOf("beats", "").forGetter(FlowStyle::beats),
            Trail.CODEC.optionalFieldOf("trail", Trail.NONE).forGetter(FlowStyle::trail),
            Codec.STRING.optionalFieldOf("resource", "").forGetter(FlowStyle::resource),
            Codec.BOOL.optionalFieldOf("untrained", false).forGetter(FlowStyle::untrained)
    ).apply(i, FlowStyle::new));

    /** The position called {@code id}, or the first one. */
    public Position position(String id) {
        if (id != null && !id.isEmpty()) {
            for (Position p : positions) {
                if (p.id().equals(id)) {
                    return p;
                }
            }
        }
        return positions.get(0);
    }

    public String firstPosition() {
        return positions.get(0).id();
    }

    /** The index of {@code id} (0 when unknown). */
    public int indexOf(String id) {
        for (int n = 0; n < positions.size(); n++) {
            if (positions.get(n).id().equals(id)) {
                return n;
            }
        }
        return 0;
    }

    /**
     * One position (N1): its normal loadout and, for a style with a mode (Garou's Monster Mode), the loadout it swaps to
     * while the mode is on.
     */
    public record Position(String id, Loadout base, Optional<Loadout> mode) {
        public static final Codec<Position> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Position::id),
                Loadout.MAP_CODEC.forGetter(Position::base),
                Loadout.CODEC.optionalFieldOf("mode").forGetter(Position::mode)
        ).apply(i, Position::new));

        public Loadout loadout(boolean modeOn) {
            return modeOn && mode.isPresent() ? mode.get() : base;
        }
    }

    /**
     * What a position holds: its stance (the looping idle) and its default deck ({@code light}, {@code heavy}, {@code third}:
     * left click, right click, Sneak + left click), and the finisher the string's last press throws from it.
     */
    public record Loadout(ResourceLocation stance, Map<String, ResourceLocation> deck, Optional<ResourceLocation> finisher) {
        public static final com.mojang.serialization.MapCodec<Loadout> MAP_CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
                ResourceLocation.CODEC.fieldOf("stance").forGetter(Loadout::stance),
                Codec.unboundedMap(Codec.STRING, ResourceLocation.CODEC).fieldOf("deck").forGetter(Loadout::deck),
                ResourceLocation.CODEC.optionalFieldOf("finisher").forGetter(Loadout::finisher)
        ).apply(i, Loadout::new));
        public static final Codec<Loadout> CODEC = MAP_CODEC.codec();
    }

    /**
     * A style's look in the air (C6): its strikes leave a {@code kind} of trail ({@code palm}, {@code claw}, {@code fist},
     * {@code none}) in {@code color}; the move's mastery decides how bright.
     */
    public record Trail(int color, String kind) {
        public static final Trail NONE = new Trail(0xFFFFFF, "none");
        public static final Codec<Trail> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.comapFlatMap(Trail::parseColour, c -> String.format("#%06X", c))
                        .optionalFieldOf("color", 0xFFFFFF).forGetter(Trail::color),
                Codec.STRING.optionalFieldOf("kind", "none").forGetter(Trail::kind)
        ).apply(i, Trail::new));

        /** "#9A0A0A" or "9A0A0A" as a colour, or a readable error (a typo in a style file names itself, not a crash). */
        static com.mojang.serialization.DataResult<Integer> parseColour(String s) {
            try {
                return com.mojang.serialization.DataResult.success(Integer.parseInt(s.replace("#", ""), 16) & 0xFFFFFF);
            } catch (NumberFormatException e) {
                return com.mojang.serialization.DataResult.error(() -> "not a colour like #9A0A0A: " + s);
            }
        }
    }
}
