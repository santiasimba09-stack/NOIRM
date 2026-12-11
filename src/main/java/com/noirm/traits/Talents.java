package com.noirm.traits;

import com.noirm.Noirm;
import com.noirm.data.CodecJsonLoader;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * The talent list ({@code data/noirm/traits/}) and the perk packages generated clans are made of
 * ({@code data/noirm/clan_perks/}), and how talents are rolled.
 *
 * <p><b>Rolling:</b> the run's base count of gifts ({@link com.noirm.run.RunSettings#gifts}, 2 by default),
 * plus one more {@value #THIRD_CHANCE} of the time and another {@value #FOURTH_CHANCE} of the time. Each pick is
 * weighted by the talent's {@code weight} × the clan's bias for it (raised to {@value #BIAS_POWER}: clans count more
 * since wave 3); no repeats, nothing a pick excludes, and at most the run's number of flaws
 * ({@link com.noirm.run.RunSettings#flaws}).
 *
 * <p><b>Born gifts</b> ({@link #rollBorn}, players): some come out hidden ({@code "?id"}) and a late bloomer's gift
 * sleeps ({@code "~id"}); {@link TalentData#set} reads the marks (docs/WAVE_UNIQUE_RUNS.md, wave 3).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Talents {
    public static final int MIN_TALENTS = 2;
    public static final float THIRD_CHANCE = 0.5f;
    public static final float FOURTH_CHANCE = 0.25f;
    /** The classic number of flaws (the run setting decides now: {@link com.noirm.run.RunSettings#flaws}). */
    public static final int MAX_NEGATIVE = 1;
    /** Clans bias their members' gifts this much harder: a bias b becomes b^this. */
    public static final float BIAS_POWER = 1.5f;
    /** Marks on a rolled id: a hidden gift, a sleeping gift (also hidden). */
    public static final char HIDDEN = '?', SLEEPING = '~';
    /** The share of characters with a late bloomer's sleeping gift, as a share of the run's hidden setting (25 % → 15 %). */
    public static final float BLOOM_PER_HIDDEN = 0.6f;
    /** Perk packages a generated clan is made of. */
    public static final int PACKAGES_PER_CLAN = 2;

    private static Map<String, Talent> talents = Map.of();
    private static Map<String, Talent> packages = Map.of();
    /** Bumped on every reload, so cached perk totals are rebuilt. */
    private static int version;

    private Talents() {}

    public static Map<String, Talent> all() {
        return talents;
    }

    public static Talent get(String id) {
        return id == null ? null : talents.get(bare(id));
    }

    /** A rolled id without its hidden or sleeping mark, or its tier ({@code id#3}, wave 5). */
    public static String bare(String raw) {
        if (raw == null || raw.isEmpty()) {
            return raw;
        }
        String s = raw.charAt(0) == HIDDEN || raw.charAt(0) == SLEEPING ? raw.substring(1) : raw;
        int hash = s.indexOf(TIER);
        return hash < 0 ? s : s.substring(0, hash);
    }

    /** The tier mark: {@code keen_eyes#3} is Keen Eyes at tier III (only where perks are summed: players' tiered lists, NPCs). */
    public static final char TIER = '#';

    /** The tier an id carries (1 without a mark). */
    public static int tier(String raw) {
        int hash = raw == null ? -1 : raw.indexOf(TIER);
        if (hash < 0) {
            return 1;
        }
        try {
            return Math.max(1, Math.min(5, Integer.parseInt(raw.substring(hash + 1))));
        } catch (NumberFormatException e) {
            return 1;
        }
    }

    /** An id with its tier (no mark at tier I). */
    public static String withTier(String id, int tier) {
        String bare = bare(id);
        return tier <= 1 ? bare : bare + TIER + tier;
    }

    /** The combination gifts (they have a recipe), by id. */
    public static Map<String, Talent> combos() {
        Map<String, Talent> out = new TreeMap<>();
        talents.forEach((id, t) -> {
            if (t.isCombo()) {
                out.put(id, t);
            }
        });
        return out;
    }

    /** Whether a rolled id is marked hidden (sleeping ones are hidden too). */
    public static boolean isHidden(String raw) {
        return raw != null && !raw.isEmpty() && (raw.charAt(0) == HIDDEN || raw.charAt(0) == SLEEPING);
    }

    /** Whether a rolled id is a late bloomer's sleeping gift. */
    public static boolean isSleeping(String raw) {
        return raw != null && !raw.isEmpty() && raw.charAt(0) == SLEEPING;
    }

    public static List<String> bare(List<String> raw) {
        return raw.stream().map(Talents::bare).toList();
    }

    public static Map<String, Talent> packages() {
        return packages;
    }

    public static int version() {
        return version;
    }

    @SubscribeEvent
    public static void addReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new CodecJsonLoader<>("traits", Talent.CODEC, loaded -> {
            talents = byPath(loaded);
            version++;
        }));
        event.addListener(new CodecJsonLoader<>("clan_perks", Talent.CODEC, loaded -> {
            packages = byPath(loaded);
            version++;
        }));
    }

    private static Map<String, Talent> byPath(Map<ResourceLocation, Talent> loaded) {
        Map<String, Talent> out = new TreeMap<>(); // sorted: the same seed always rolls the same
        loaded.forEach((id, t) -> out.put(id.getPath(), t));
        warnUnknownPerks(out);
        return Collections.unmodifiableMap(out);
    }

    private static void warnUnknownPerks(Map<String, Talent> map) {
        map.forEach((id, t) -> t.modifiers().keySet().stream().filter(k -> Perk.byKey(k) == null)
                .forEach(k -> Noirm.LOGGER.warn("Talent/package {} names an unknown perk: {}", id, k)));
    }

    // ---------------------------------------------------------------- rolling

    /** A fresh set of talents (the run's base count, maybe one or two more), biased by a clan's {@code talent_bias}. */
    public static List<String> roll(RandomSource random, Map<String, Float> bias) {
        com.noirm.run.RunSettings run = com.noirm.run.RunSettings.current();
        int base = run.gifts();
        int count = base + (random.nextFloat() < THIRD_CHANCE ? 1 : 0);
        if (count > base && random.nextFloat() < FOURTH_CHANCE) {
            count++;
        }
        return pick(talents, random, stronger(bias), count, run.flaws(), runFactors());
    }

    /**
     * A character's born gifts: {@link #roll}, then each hideable one may come out hidden ({@code "?id"}), and a late
     * bloomer gets one more gift that sleeps ({@code "~id"}): some by chance, every weak start (score 0 or less).
     * The run's hidden setting at 0 turns both off (the classic numbers, the game-test server).
     */
    public static List<String> rollBorn(RandomSource random, Map<String, Float> bias) {
        List<String> picked = roll(random, bias);
        float hidden = com.noirm.run.RunSettings.current().hidden();
        if (hidden <= 0f) {
            return picked;
        }
        List<String> out = new ArrayList<>();
        for (String id : picked) {
            Talent t = talents.get(id);
            out.add(t != null && t.hideable() && random.nextFloat() < hidden ? HIDDEN + id : id);
        }
        if (com.noirm.gifts.Gifts.score(picked) <= com.noirm.gifts.Gifts.WEAK_START || random.nextFloat() < hidden * BLOOM_PER_HIDDEN) {
            String bloom = bloomGift(random, bias, picked);
            if (bloom != null) {
                out.add(SLEEPING + bloom);
            }
        }
        return out;
    }

    /** A gift (never a flaw or a mixed one) for a late bloomer, not clashing with what they have. */
    public static String bloomGift(RandomSource random, Map<String, Float> bias, List<String> have) {
        Map<String, Talent> gifts = new TreeMap<>();
        talents.forEach((id, t) -> {
            if (t.kind() == Talent.Kind.POSITIVE && t.weight() > 0) {
                gifts.put(id, t);
            }
        });
        List<String> chosen = new ArrayList<>(bare(have));
        int before = chosen.size();
        List<String> one = pick(gifts, random, stronger(bias), 1, 0, runFactors(), chosen);
        return one.size() > before ? one.get(one.size() - 1) : null;
    }

    /** A clan's bias, made stronger ({@value #BIAS_POWER}): ×2 becomes ×2.8, ×0.5 becomes ×0.35. */
    public static Map<String, Float> stronger(Map<String, Float> bias) {
        if (bias.isEmpty()) {
            return bias;
        }
        Map<String, Float> out = new java.util.HashMap<>();
        bias.forEach((k, v) -> out.put(k, v <= 0f ? 0f : (float) Math.pow(v, BIAS_POWER)));
        return out;
    }

    /** The run's odds on gifts (docs/WAVE_UNIQUE_RUNS.md): each talent's multiplier from its tier and its own setting. */
    static Map<String, Float> runFactors() {
        List<com.noirm.run.RunOdds.Item> items = com.noirm.run.RunCatalog.serverItems(com.noirm.run.RunSettings.Category.GIFTS);
        float[] f = com.noirm.run.RunOdds.factors(com.noirm.run.RunSettings.current(), com.noirm.run.RunSettings.Category.GIFTS, items, 1f);
        Map<String, Float> out = new java.util.HashMap<>();
        for (int i = 0; i < f.length; i++) {
            out.put(items.get(i).id(), f[i]);
        }
        return out;
    }

    /** Perk packages for a generated clan. */
    public static List<String> rollPackages(RandomSource random) {
        return pick(packages, random, Map.of(), PACKAGES_PER_CLAN, 1);
    }

    static List<String> pick(Map<String, Talent> from, RandomSource random, Map<String, Float> bias, int count, int maxNegative) {
        return pick(from, random, bias, count, maxNegative, Map.of());
    }

    static List<String> pick(Map<String, Talent> from, RandomSource random, Map<String, Float> bias, int count, int maxNegative,
                             Map<String, Float> run) {
        return pick(from, random, bias, count, maxNegative, run, new ArrayList<>());
    }

    /** Picks {@code count} more into {@code chosen} (which may hold some already) and returns it. */
    static List<String> pick(Map<String, Talent> from, RandomSource random, Map<String, Float> bias, int count, int maxNegative,
                             Map<String, Float> run, List<String> chosen) {
        int negatives = 0;
        for (int n = 0; n < count; n++) {
            List<String> ids = new ArrayList<>();
            List<Float> weights = new ArrayList<>();
            float total = 0f;
            for (Map.Entry<String, Talent> e : from.entrySet()) {
                String id = e.getKey();
                Talent t = e.getValue();
                if (chosen.contains(id) || t.weight() <= 0 || t.kind() == Talent.Kind.NEGATIVE && negatives >= maxNegative
                        || clashes(from, chosen, id)) {
                    continue;
                }
                float w = t.weight() * Math.max(0f, bias.getOrDefault(id, 1f)) * run.getOrDefault(id, 1f);
                if (w <= 0f) {
                    continue;
                }
                ids.add(id);
                weights.add(w);
                total += w;
            }
            if (ids.isEmpty()) {
                break;
            }
            float roll = random.nextFloat() * total;
            String picked = ids.get(ids.size() - 1);
            for (int i = 0; i < ids.size(); i++) {
                roll -= weights.get(i);
                if (roll <= 0f) {
                    picked = ids.get(i);
                    break;
                }
            }
            chosen.add(picked);
            if (from.get(picked).kind() == Talent.Kind.NEGATIVE) {
                negatives++;
            }
        }
        return chosen;
    }

    /** Whether {@code id} excludes, or is excluded by, something already chosen. */
    private static boolean clashes(Map<String, Talent> from, List<String> chosen, String id) {
        Talent t = from.get(id);
        for (String c : chosen) {
            Talent other = from.containsKey(c) ? from.get(c) : talents.get(c);
            if (t.excludes().contains(c) || other != null && other.excludes().contains(id)) {
                return true;
            }
        }
        return false;
    }

    /** The perks of some packages, summed, and their talent bias multiplied together. */
    public static Map<String, Float> packagePerks(List<String> ids) {
        Map<String, Float> perks = new TreeMap<>();
        for (String id : ids) {
            Talent p = packages.get(id);
            if (p != null) {
                p.modifiers().forEach((k, v) -> perks.merge(k, v, Float::sum));
            }
        }
        return perks;
    }

    public static Map<String, Float> packageBias(List<String> ids) {
        Map<String, Float> bias = new TreeMap<>();
        for (String id : ids) {
            Talent p = packages.get(id);
            if (p != null) {
                p.talentBias().forEach((k, v) -> bias.merge(k, v, (a, b) -> a * b));
            }
        }
        return bias;
    }
}
