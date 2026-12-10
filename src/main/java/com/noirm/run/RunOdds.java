package com.noirm.run;

import com.noirm.run.RunSettings.Category;
import com.noirm.run.RunSettings.Rule;
import com.noirm.run.RunSettings.Tier;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;

/**
 * The odds math (docs/WAVE_UNIQUE_RUNS.md), shared by the server's rolls and the NOIRM World screen's live odds so
 * both always agree. An item's <b>tier</b> comes from its share of its category at base odds ({@link #tier}); the
 * settings multiply its weight by that tier's multiplier, its own multiplier, the kekkei genkai and eyes multipliers
 * (clans) and, while pity is on during a creator roll, the pity boost. Every share is then renormalised.
 */
public final class RunOdds {
    /** Lower bounds of Civilian, Genin, Chūnin, Jōnin, Kage (Sage is below the last): 10 %, 4 %, 1.5 %, 0.5 %, 0.1 %. */
    public static final float[] DEFAULT_THRESHOLDS = {0.10f, 0.04f, 0.015f, 0.005f, 0.001f};
    /** Kekkei genkai that are eyes: the eyes multiplier covers the clans that carry them. */
    public static final Set<String> EYES = Set.of("sharingan", "byakugan", "ketsuryugan", "rinnegan", "tenseigan", "jogan");

    private static float[] thresholds = DEFAULT_THRESHOLDS.clone();

    /** A rollable thing: its base weight; for clans whether it carries a kekkei genkai, and whether that's eyes. */
    public record Item(String id, float weight, boolean kekkei, boolean eyes) {
        public static Item of(String id, float weight) {
            return new Item(id, weight, false, false);
        }
    }

    /** One line of an odds table: base share and tier, the settings' factor, and the share of one roll now. */
    public record Row(Item item, float baseShare, Tier tier, float factor, float share) {
        public String id() {
            return item.id();
        }
    }

    private RunOdds() {}

    /** Set from {@code data/noirm/run/tiers.json} (and read from the jar by the title-screen catalog). */
    public static void setThresholds(float[] lowerBounds) {
        if (lowerBounds != null && lowerBounds.length == DEFAULT_THRESHOLDS.length) {
            thresholds = lowerBounds.clone();
        }
    }

    public static float[] thresholds() {
        return thresholds.clone();
    }

    /** The tier of an item whose base share of its category is {@code share} (0–1). */
    public static Tier tier(float share) {
        for (int i = 0; i < thresholds.length; i++) {
            if (share >= thresholds[i]) {
                return Tier.values()[i];
            }
        }
        return Tier.SAGE;
    }

    // ---------------------------------------------------------------- pity

    private static Category pityCategory;
    private static int pityMisses;

    /** Runs a creator roll with {@code misses} pity on {@code category} (only counts while the settings have pity on). */
    public static <T> T withPity(Category category, int misses, Supplier<T> roll) {
        Category before = pityCategory;
        int beforeMisses = pityMisses;
        pityCategory = category;
        pityMisses = Math.max(0, misses);
        try {
            return roll.get();
        } finally {
            pityCategory = before;
            pityMisses = beforeMisses;
        }
    }

    /** The pity boost on rare tiers for {@code misses} misses: ×(1 + 0.25 × misses). */
    public static float pityBoost(int misses) {
        return 1f + RunSettings.PITY_STEP * Math.max(0, misses);
    }

    // ---------------------------------------------------------------- factors

    /** What the settings multiply this item's weight by (0 = never). */
    public static float factor(RunSettings s, Category c, Item item, Tier tier) {
        float f = s.tier(c, tier) * s.item(c, item.id());
        if (c == Category.CLANS) {
            if (item.kekkei()) {
                f *= s.kekkei();
            }
            if (item.eyes()) {
                f *= s.eyes();
            }
            if (s.has(Rule.KEKKEI_WORLD) && !item.kekkei()) {
                f = 0f; // everyone has a kekkei genkai: only those clans are born
            }
        }
        if (s.pity() && pityCategory == c && tier.rare()) {
            f *= pityBoost(pityMisses);
        }
        return Math.max(0f, f);
    }

    /** Base shares of {@code items} (times {@code scale}, the part of the category they cover). */
    public static float[] baseShares(List<Item> items, float scale) {
        float total = 0f;
        for (Item item : items) {
            total += Math.max(0f, item.weight());
        }
        float[] out = new float[items.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = total <= 0f ? 0f : scale * Math.max(0f, items.get(i).weight()) / total;
        }
        return out;
    }

    /** Each item's settings factor (by its tier at base odds). */
    public static float[] factors(RunSettings s, Category c, List<Item> items, float scale) {
        float[] shares = baseShares(items, scale);
        float[] out = new float[items.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = factor(s, c, items.get(i), tier(shares[i]));
        }
        return out;
    }

    /** The full table: base share, tier, factor and the share of one roll under these settings. */
    public static List<Row> table(RunSettings s, Category c, List<Item> items, float baseScale, float scaleNow) {
        float[] shares = baseShares(items, baseScale);
        float[] factors = factors(s, c, items, baseScale);
        float adjusted = 0f;
        for (int i = 0; i < factors.length; i++) {
            adjusted += Math.max(0f, items.get(i).weight()) * factors[i];
        }
        List<Row> rows = new ArrayList<>();
        for (int i = 0; i < items.size(); i++) {
            float w = Math.max(0f, items.get(i).weight()) * factors[i];
            rows.add(new Row(items.get(i), shares[i], tier(shares[i]), factors[i], adjusted <= 0f ? 0f : scaleNow * w / adjusted));
        }
        return rows;
    }

    /** The share of clan rolls that are canon clans under {@code s} ({@code dataShare} from {@code clan_odds}). */
    public static float canonShare(RunSettings s, float dataShare) {
        if (s.has(Rule.KEKKEI_WORLD)) {
            return 1f; // generated clans carry no kekkei genkai of their own
        }
        return s.canonShareSetting() < 0f ? dataShare : s.canonShareSetting();
    }

    /** "1 in 37" for a share; "never" for 0. */
    public static String oneIn(float share) {
        if (share <= 0f) {
            return "-";
        }
        float n = 1f / share;
        if (n < 1.05f) {
            return "1";
        }
        if (n >= 10f) {
            return String.valueOf(Math.round(n));
        }
        String one = String.format(java.util.Locale.ROOT, "%.1f", n);
        return one.endsWith(".0") ? one.substring(0, one.length() - 2) : one; // "1 in 2", "1 in 2.5"
    }

    /** "3.5%", "0.04%" (two significant digits for small shares). */
    public static String percent(float share) {
        float p = share * 100f;
        if (p <= 0f) {
            return "0%";
        }
        if (p >= 10f) {
            return Math.round(p) + "%";
        }
        if (p >= 1f) {
            return String.format(java.util.Locale.ROOT, "%.1f%%", p);
        }
        return String.format(java.util.Locale.ROOT, p >= 0.1f ? "%.2f%%" : "%.3f%%", p);
    }
}
