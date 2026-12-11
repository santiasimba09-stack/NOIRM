package com.noirm.traits;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import net.minecraft.util.StringRepresentable;

import java.util.List;
import java.util.Map;

/**
 * A personal talent ({@code data/noirm/traits/<id>.json}): rolled per character, not per clan.
 * Clans make some likelier ({@code "talent_bias"} in the clan file), but two members of one clan
 * can still be very different. The same format describes a perk package for generated clans
 * ({@code data/noirm/clan_perks/<id>.json}), whose {@code talent_bias} passes on to the clan.
 *
 * @param kind      positive, mixed (a strength with a cost) or negative
 * @param weight    how often it's rolled, relative to the others
 * @param modifiers {@link Perk} key → amount
 * @param excludes  talents (or packages) that can't come with this one
 * @param talentBias packages only: talent id → × likelier for the clan's members
 * @param family    the gift's family (docs/WAVE_UNIQUE_RUNS.md, wave 3: Gifts and flaws)
 * @param hideable  whether a born gift may start hidden (obvious ones like Blind never do)
 * @param cure      a flaw training can wear away, or {@link Cure#NONE}
 * @param recipe    a combination gift (wave 5, trait growth): the gifts it needs → their lowest tier (empty: not a combo)
 * @param recipeNature a combination that also needs this nature's affinity ("" none)
 */
public record Talent(Kind kind, int weight, Map<String, Float> modifiers, List<String> excludes, Map<String, Float> talentBias,
                     Family family, boolean hideable, Cure cure, Map<String, Integer> recipe, String recipeNature) {

    public Talent(Kind kind, int weight, Map<String, Float> modifiers, List<String> excludes, Map<String, Float> talentBias) {
        this(kind, weight, modifiers, excludes, talentBias, Family.QUIRK, true, Cure.NONE);
    }

    public Talent(Kind kind, int weight, Map<String, Float> modifiers, List<String> excludes, Map<String, Float> talentBias,
                  Family family, boolean hideable, Cure cure) {
        this(kind, weight, modifiers, excludes, talentBias, family, hideable, cure, Map.of(), "");
    }

    /** Whether this gift is a combination of others (it awakens, nobody is born with it). */
    public boolean isCombo() {
        return !recipe.isEmpty();
    }

    /** The seven families of gifts and flaws. */
    public enum Family implements StringRepresentable {
        BODY, CHAKRA, MIND, SPIRIT, SOCIAL, CRAFT, QUIRK;

        public static final Codec<Family> CODEC = StringRepresentable.fromEnum(Family::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        public String translationKey() {
            return "gift.noirm.family." + getSerializedName();
        }

        /** The family's ink on screens. */
        public int color() {
            return switch (this) {
                case BODY -> 0xE08A5A;
                case CHAKRA -> 0x6AB8FF;
                case MIND -> 0xB08AE0;
                case SPIRIT -> 0xF0D070;
                case SOCIAL -> 0x7FD38A;
                case CRAFT -> 0xC8A878;
                case QUIRK -> 0xE070B0;
            };
        }
    }

    /**
     * How a flaw is worn away by effort: {@code points} stat points gained in {@code stat} ("any" for every stat).
     * {@link #NONE} (0 points) can't be cured by training (the mindscape's fear trial still can).
     */
    public record Cure(String stat, int points) {
        public static final Cure NONE = new Cure("", 0);
        public static final Codec<Cure> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.optionalFieldOf("stat", "any").forGetter(Cure::stat),
                Codec.intRange(0, 500).optionalFieldOf("points", 0).forGetter(Cure::points)
        ).apply(i, Cure::new));

        public boolean curable() {
            return points > 0;
        }

        public boolean counts(String gained) {
            return curable() && ("any".equals(stat) || stat.equals(gained));
        }
    }

    public enum Kind implements StringRepresentable {
        POSITIVE, MIXED, NEGATIVE;

        public static final Codec<Kind> CODEC = StringRepresentable.fromEnum(Kind::values);

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        /** Chat/screen colour: gold, amber, red. */
        public int color() {
            return switch (this) {
                case POSITIVE -> 0x7FD3C8;
                case MIXED -> 0xE0B060;
                case NEGATIVE -> 0xE06A5A;
            };
        }
    }

    public static final Codec<Talent> CODEC = RecordCodecBuilder.create(i -> i.group(
            Kind.CODEC.optionalFieldOf("kind", Kind.POSITIVE).forGetter(Talent::kind),
            Codec.intRange(0, 1000).optionalFieldOf("weight", 10).forGetter(Talent::weight),
            Codec.unboundedMap(Codec.STRING, Codec.FLOAT).optionalFieldOf("modifiers", Map.of()).forGetter(Talent::modifiers),
            Codec.STRING.listOf().optionalFieldOf("excludes", List.of()).forGetter(Talent::excludes),
            Codec.unboundedMap(Codec.STRING, Codec.FLOAT).optionalFieldOf("talent_bias", Map.of()).forGetter(Talent::talentBias),
            Family.CODEC.optionalFieldOf("family", Family.QUIRK).forGetter(Talent::family),
            Codec.BOOL.optionalFieldOf("hideable", true).forGetter(Talent::hideable),
            Cure.CODEC.optionalFieldOf("cure", Cure.NONE).forGetter(Talent::cure),
            Codec.unboundedMap(Codec.STRING, Codec.intRange(1, 5)).optionalFieldOf("recipe", Map.of()).forGetter(Talent::recipe),
            Codec.STRING.optionalFieldOf("recipe_nature", "").forGetter(Talent::recipeNature)
    ).apply(i, Talent::new));

    public static String translationKey(String id) {
        return "talent.noirm." + id;
    }

    public static String descriptionKey(String id) {
        return "talent.noirm." + id + ".desc";
    }
}
