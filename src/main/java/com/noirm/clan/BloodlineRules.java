package com.noirm.clan;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noirm.Noirm;
import com.noirm.data.CodecJsonLoader;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * The tunable numbers of the bloodline system ({@code data/noirm/bloodlines/rules.json}, docs/WAVE_UNIQUE.md
 * Part A, docs/TUNING.md): how often a character is pure, how perks split between the parents, how many
 * nature affinities a character rolls, the rare pairs, the half-blood specials, the awakening odds and the
 * chakra colours. {@code /reload} picks up changes.
 *
 * @param pureChance      chance (0-1) that a roll is a pure single clan (otherwise a father's and a mother's clan)
 * @param dominantShare   chance (0-1) that each perk (or trait) is inherited from the dominant parent
 * @param natureCounts    chance of rolling 1, 2, 3… elemental affinities (normalised)
 * @param lookBlendChance chance (0-1) that hair, eyes or skin is a blend of both parents
 * @param rarePairs       rival or very powerful pairs: kept only {@code keep} of the time (otherwise the second clan is rerolled)
 * @param rarePairHeat    heat a rare pair adds (hunters notice)
 * @param rarePairRespect respect multiplier from crew mates of either rare-pair clan (both clans distrust you)
 * @param dormant         odds that a crisis awakens the dormant kekkei genkai
 * @param release         odds that a crisis awakens a two-nature release (Lava, Boil…) from two born natures
 * @param kekkeiPerks     kekkei genkai → the perk keys that belong to it (held back while it sleeps)
 * @param specials        half-blood specials: a named bonus for a canon-linked pair
 * @param chakra          the chakra colour roll
 * @param natureBias      clan → weight per elemental nature (unlisted clans: from the clan's own natures)
 */
public record BloodlineRules(float pureChance, float dominantShare, List<Float> natureCounts, float lookBlendChance,
                             List<RarePair> rarePairs, float rarePairHeat, float rarePairRespect, Odds dormant, Odds release,
                             Map<String, List<String>> kekkeiPerks, List<Special> specials, ChakraRoll chakra, NatureBias natureBias) {

    /** A rival or very powerful pair, kept only {@code keep} (0-1) of the times it is rolled. */
    public record RarePair(List<String> clans, float keep) {
        public static final Codec<RarePair> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.listOf().fieldOf("clans").forGetter(RarePair::clans),
                Codec.FLOAT.optionalFieldOf("keep", 0.05f).forGetter(RarePair::keep)
        ).apply(i, RarePair::new));

        public boolean matches(String a, String b) {
            return clans.size() == 2 && (clans.get(0).equals(a) && clans.get(1).equals(b) || clans.get(0).equals(b) && clans.get(1).equals(a));
        }
    }

    /**
     * A crisis's odds: {@code chance} the first time, {@code perCrisis} more for every crisis that didn't
     * awaken it (so it is earned); {@code tripleFactor} scales a three-nature release (Dust).
     */
    public record Odds(float chance, float perCrisis, float tripleFactor) {
        public static final Codec<Odds> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.optionalFieldOf("chance", 0.1f).forGetter(Odds::chance),
                Codec.FLOAT.optionalFieldOf("per_crisis", 0.1f).forGetter(Odds::perCrisis),
                Codec.FLOAT.optionalFieldOf("triple_factor", 1f).forGetter(Odds::tripleFactor)
        ).apply(i, Odds::new));

        /** The chance after {@code crises} crises that didn't awaken it (0-1). */
        public float after(int crises, boolean triple) {
            return Math.min(1f, (chance + perCrisis * Math.max(0, crises)) * (triple ? tripleFactor : 1f));
        }
    }

    /**
     * A half-blood special: a canon-linked pair's named bonus (lang {@code bloodline.noirm.special.<id>}). It names
     * its pair with {@code clans}, or a {@code relation} kind from {@code clan_relations.json} (clan revision: the
     * Ino–Shika–Chō special belongs to the {@code partnership}, Blood of the First to {@code kin}): any two clans of
     * one such relation match.
     */
    public record Special(String id, List<String> clans, Map<String, Float> perks, String relation) {
        public static final Codec<Special> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("id").forGetter(Special::id),
                Codec.STRING.listOf().optionalFieldOf("clans", List.of()).forGetter(Special::clans),
                Codec.unboundedMap(Codec.STRING, Codec.FLOAT).optionalFieldOf("perks", Map.of()).forGetter(Special::perks),
                Codec.STRING.optionalFieldOf("relation", "").forGetter(Special::relation)
        ).apply(i, Special::new));

        public Special(String id, List<String> clans, Map<String, Float> perks) {
            this(id, clans, perks, "");
        }

        public boolean matches(String a, String b) {
            if (clans.size() == 2 && (clans.get(0).equals(a) && clans.get(1).equals(b) || clans.get(0).equals(b) && clans.get(1).equals(a))) {
                return true;
            }
            return !relation.isEmpty() && ClanRelations.between(a, b).stream().anyMatch(r -> r.kind().getSerializedName().equals(relation));
        }
    }

    /** The chakra colour: {@code classicShare} of characters get a hue in {@code classicHue} (canon blue), the rest any hue. */
    public record ChakraRoll(float classicShare, List<Float> classicHue, List<Float> saturation, List<Float> brightness) {
        public static final ChakraRoll DEFAULT = new ChakraRoll(0.4f, List.of(190f, 220f), List.of(0.55f, 0.9f), List.of(0.85f, 1f));
        public static final Codec<ChakraRoll> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.optionalFieldOf("classic_share", 0.4f).forGetter(ChakraRoll::classicShare),
                Codec.FLOAT.listOf().optionalFieldOf("classic_hue", DEFAULT.classicHue).forGetter(ChakraRoll::classicHue),
                Codec.FLOAT.listOf().optionalFieldOf("saturation", DEFAULT.saturation).forGetter(ChakraRoll::saturation),
                Codec.FLOAT.listOf().optionalFieldOf("brightness", DEFAULT.brightness).forGetter(ChakraRoll::brightness)
        ).apply(i, ChakraRoll::new));
    }

    /** Clan → weight per elemental nature; {@code baseline} is shared among the natures a clan doesn't list. */
    public record NatureBias(float baseline, Map<String, Map<String, Float>> clans) {
        public static final NatureBias DEFAULT = new NatureBias(10f, Map.of());
        public static final Codec<NatureBias> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.FLOAT.optionalFieldOf("baseline", 10f).forGetter(NatureBias::baseline),
                Codec.unboundedMap(Codec.STRING, Codec.unboundedMap(Codec.STRING, Codec.FLOAT)).optionalFieldOf("clans", Map.of())
                        .forGetter(NatureBias::clans)
        ).apply(i, NatureBias::new));
    }

    /** Used before the data loads (and if the file is missing): the numbers in rules.json. */
    public static final BloodlineRules DEFAULT = new BloodlineRules(0.3f, 0.6f, List.of(0.89f, 0.10f, 0.01f), 0.25f,
            List.of(), 20f, 0.5f, new Odds(0.25f, 0.25f, 1f), new Odds(0.06f, 0.04f, 0.35f), Map.of(), List.of(),
            ChakraRoll.DEFAULT, NatureBias.DEFAULT);

    public static final Codec<BloodlineRules> CODEC = RecordCodecBuilder.create(i -> i.group(
            Codec.FLOAT.optionalFieldOf("pure_chance", DEFAULT.pureChance).forGetter(BloodlineRules::pureChance),
            Codec.FLOAT.optionalFieldOf("dominant_share", DEFAULT.dominantShare).forGetter(BloodlineRules::dominantShare),
            Codec.FLOAT.listOf().optionalFieldOf("nature_counts", DEFAULT.natureCounts).forGetter(BloodlineRules::natureCounts),
            Codec.FLOAT.optionalFieldOf("look_blend_chance", DEFAULT.lookBlendChance).forGetter(BloodlineRules::lookBlendChance),
            RarePair.CODEC.listOf().optionalFieldOf("rare_pairs", List.of()).forGetter(BloodlineRules::rarePairs),
            Codec.FLOAT.optionalFieldOf("rare_pair_heat", DEFAULT.rarePairHeat).forGetter(BloodlineRules::rarePairHeat),
            Codec.FLOAT.optionalFieldOf("rare_pair_respect", DEFAULT.rarePairRespect).forGetter(BloodlineRules::rarePairRespect),
            Odds.CODEC.optionalFieldOf("dormant", DEFAULT.dormant).forGetter(BloodlineRules::dormant),
            Odds.CODEC.optionalFieldOf("release", DEFAULT.release).forGetter(BloodlineRules::release),
            Codec.unboundedMap(Codec.STRING, Codec.STRING.listOf()).optionalFieldOf("kekkei_perks", Map.of()).forGetter(BloodlineRules::kekkeiPerks),
            Special.CODEC.listOf().optionalFieldOf("specials", List.of()).forGetter(BloodlineRules::specials),
            ChakraRoll.CODEC.optionalFieldOf("chakra", ChakraRoll.DEFAULT).forGetter(BloodlineRules::chakra),
            NatureBias.CODEC.optionalFieldOf("nature_bias", NatureBias.DEFAULT).forGetter(BloodlineRules::natureBias)
    ).apply(i, BloodlineRules::new));

    private static BloodlineRules current = DEFAULT;

    public static BloodlineRules get() {
        return current;
    }

    /** Tests: swap the rules for a while (call {@link #reset} after). */
    public static void set(BloodlineRules rules) {
        current = rules == null ? DEFAULT : rules;
    }

    private static BloodlineRules loaded = DEFAULT;

    /** Back to the loaded file's rules. */
    public static void reset() {
        current = loaded;
    }

    /**
     * The rare pair for these two clans, if they are one: every {@code rivals} and {@code grudge} relation in
     * {@code clan_relations.json} (its {@code rare_keep}), then the extra powerful pairs in {@code rare_pairs}.
     */
    public Optional<RarePair> rarePair(String a, String b) {
        for (ClanRelations.Relation r : ClanRelations.between(a, b)) {
            if (r.kind() == ClanRelations.Kind.RIVALS || r.kind() == ClanRelations.Kind.GRUDGE) {
                return Optional.of(new RarePair(List.of(a, b), r.rareKeep()));
            }
        }
        return rarePairs.stream().filter(p -> p.matches(a, b)).findFirst();
    }

    /** The half-blood special for these two clans, if any. */
    public Optional<Special> special(String a, String b) {
        return specials.stream().filter(s -> s.matches(a, b)).findFirst();
    }

    /** The special with this id (any pair). */
    public Optional<Special> special(String id) {
        return specials.stream().filter(s -> s.id().equals(id)).findFirst();
    }

    /** The perks that belong to a kekkei genkai (held back while it is dormant). */
    public List<String> kekkeiPerks(String kekkei) {
        return kekkeiPerks.getOrDefault(kekkei, List.of());
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
    public static final class BloodlineRulesLoader {
        private BloodlineRulesLoader() {}

        @SubscribeEvent
        public static void addReloadListeners(AddReloadListenerEvent event) {
            event.addListener(new CodecJsonLoader<>("bloodlines", CODEC, files -> {
                loaded = files.getOrDefault(Noirm.id("rules"), DEFAULT);
                current = loaded;
            }));
        }
    }
}
