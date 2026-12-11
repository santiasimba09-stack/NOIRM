package com.noirm.gifts;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noirm.Noirm;
import com.noirm.clan.Nature;
import com.noirm.data.CodecJsonLoader;
import com.noirm.entity.SparringNinja;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.traits.NpcTalents;
import com.noirm.traits.Perk;
import com.noirm.traits.Talent;
import com.noirm.traits.TalentData;
import com.noirm.traits.Talents;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * <b>Trait growth</b> (docs/WAVE_UNIQUE_RUNS.md, wave 5): gifts climb five tiers, combine into rarer gifts, and flaws
 * flip into strengths once overcome. The numbers live in {@code data/noirm/trait_growth/rules.json}
 * ({@code tools/traitgen/gen_growth.py}).
 *
 * <ul>
 *   <li><b>Tiers</b> I–V multiply a gift's good modifiers ({@link #scale}); growth points come from stat points gained
 *   ({@link #trained}); II–IV arrive by themselves, V (legendary) needs full growth and a master's lesson.</li>
 *   <li><b>Combinations</b> are gifts with a recipe ({@link Talent#recipe}): owning every part at its tier awakens them.</li>
 *   <li><b>Flips</b>: a flaw overcome becomes its strength ({@link #overcome}).</li>
 *   <li>Rarely, a death knocks a gift down a tier ({@link #death}).</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class GiftGrowth {
    public static final int MAX_TIER = 5;
    /** The tier a gift can only reach with a master. */
    public static final int LEGENDARY = 5;
    /** Crew mates grow up to this tier (they take no lessons). */
    public static final int ALLY_MAX_TIER = 4;
    static final String NPC_GROWTH = "NoirmGiftGrowth";

    /** The tunable numbers. */
    public record Rules(List<Integer> thresholds, List<Float> scales, int linkedPoints, int otherPoints,
                        Map<String, List<String>> familyStats, float loseChance, float masterShare,
                        Map<String, List<String>> masters, Map<String, String> flips) {
        public static final Rules DEFAULT = new Rules(List.of(30, 90, 200, 400), List.of(1f, 1.25f, 1.5f, 1.8f, 2.25f), 2, 1,
                Map.of("body", List.of("taijutsu", "speed", "vitality", "durability"), "chakra", List.of("reserves", "control"),
                        "mind", List.of("control", "willpower"), "spirit", List.of("willpower", "vitality")),
                0.02f, 0.5f, Map.of(), Map.of());
        public static final Codec<Rules> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.INT.listOf().optionalFieldOf("thresholds", DEFAULT.thresholds).forGetter(Rules::thresholds),
                Codec.FLOAT.listOf().optionalFieldOf("scales", DEFAULT.scales).forGetter(Rules::scales),
                Codec.INT.optionalFieldOf("linked_points", DEFAULT.linkedPoints).forGetter(Rules::linkedPoints),
                Codec.INT.optionalFieldOf("other_points", DEFAULT.otherPoints).forGetter(Rules::otherPoints),
                Codec.unboundedMap(Codec.STRING, Codec.STRING.listOf()).optionalFieldOf("family_stats", DEFAULT.familyStats)
                        .forGetter(Rules::familyStats),
                Codec.FLOAT.optionalFieldOf("lose_chance", DEFAULT.loseChance).forGetter(Rules::loseChance),
                Codec.FLOAT.optionalFieldOf("master_share", DEFAULT.masterShare).forGetter(Rules::masterShare),
                Codec.unboundedMap(Codec.STRING, Codec.STRING.listOf()).optionalFieldOf("masters", Map.of()).forGetter(Rules::masters),
                Codec.unboundedMap(Codec.STRING, Codec.STRING).optionalFieldOf("flips", Map.of()).forGetter(Rules::flips)
        ).apply(i, Rules::new));
    }

    private static Rules loaded = Rules.DEFAULT;
    private static Rules current = Rules.DEFAULT;
    /** Tests: the death roll's value (below the chance = a tier lost); negative = random. */
    public static float forceLoseRoll = -1f;

    private GiftGrowth() {}

    public static Rules rules() {
        return current;
    }

    /** Tests: swap the rules for a while ({@link #reset} after). */
    public static void set(Rules rules) {
        current = rules == null ? Rules.DEFAULT : rules;
    }

    public static void reset() {
        current = loaded;
    }

    @SubscribeEvent
    public static void addReloadListeners(AddReloadListenerEvent event) {
        event.addListener(new CodecJsonLoader<>("trait_growth", Rules.CODEC, files -> {
            loaded = files.getOrDefault(Noirm.id("rules"), Rules.DEFAULT);
            current = loaded;
        }));
    }

    // ---------------------------------------------------------------- numbers

    /** What tier {@code tier} multiplies a gift's good modifiers by. */
    public static float scale(int tier) {
        List<Float> s = current.scales();
        if (s.isEmpty() || tier <= 1) {
            return 1f;
        }
        return s.get(Math.min(tier, s.size()) - 1);
    }

    /** The growth points tier {@code tier} needs (0 for I). */
    public static int threshold(int tier) {
        List<Integer> t = current.thresholds();
        if (tier <= 1 || t.isEmpty()) {
            return 0;
        }
        return t.get(Math.min(tier - 1, t.size()) - 1);
    }

    /** Whether a gift climbs tiers: gifts and mixed gifts, not flaws. */
    public static boolean grows(Talent t) {
        return t != null && t.kind() != Talent.Kind.NEGATIVE;
    }

    /** Growth points a gift gets for {@code points} stat points in {@code stat}. */
    public static int pointsFor(Talent t, String stat, int points) {
        List<String> linked = current.familyStats().getOrDefault(t.family().getSerializedName(), List.of());
        return points * (linked.contains(stat) ? current.linkedPoints() : current.otherPoints());
    }

    /** "I".."V". */
    public static String roman(int tier) {
        return switch (Math.max(1, Math.min(MAX_TIER, tier))) {
            case 1 -> "I";
            case 2 -> "II";
            case 3 -> "III";
            case 4 -> "IV";
            default -> "V";
        };
    }

    /** The tier's ink: grey, green, blue, purple, gold (legendary). */
    public static int tierColor(int tier) {
        return switch (Math.max(1, Math.min(MAX_TIER, tier))) {
            case 1 -> 0xB8B8C0;
            case 2 -> 0x7FD38A;
            case 3 -> 0x6AB8FF;
            case 4 -> 0xC08AF0;
            default -> 0xFFC830;
        };
    }

    /** "Keen Eyes III" in the tier's ink. */
    public static MutableComponent tiered(String id, int tier) {
        return Component.translatable(Talent.translationKey(id)).append(" " + roman(tier))
                .withStyle(s -> s.withColor(tierColor(tier)));
    }

    // ---------------------------------------------------------------- growth

    /** Training raised {@code stat} by {@code points}: every working gift grows; tiers and combinations follow. */
    public static void trained(Player player, ShinobiData data, String stat, int points) {
        if (points <= 0) {
            return;
        }
        TalentData talents = data.talents();
        for (String id : talents.active()) {
            Talent t = Talents.get(id);
            if (grows(t)) {
                talents.setGrowth(id, talents.growth(id) + pointsFor(t, stat, points));
            }
        }
        checkTiers(player, data);
        checkCombos(player, data);
        data.markDirty();
    }

    /** Tiers II-IV that growth has earned arrive (V waits for a master). Returns the gifts that rose. */
    public static List<String> checkTiers(Player player, ShinobiData data) {
        TalentData talents = data.talents();
        List<String> rose = new ArrayList<>();
        for (String id : talents.active()) {
            if (!grows(Talents.get(id))) {
                continue;
            }
            int tier = talents.tier(id);
            int next = tier;
            while (next < LEGENDARY - 1 && talents.growth(id) >= threshold(next + 1)) {
                next++;
            }
            if (next > tier) {
                talents.setTier(id, next);
                rose.add(id);
                announce(player, talents, id, next, null);
            }
        }
        if (!rose.isEmpty()) {
            data.markPowersDirty();
        }
        return rose;
    }

    /**
     * One tier up for {@code id} (a master's lesson, a command). Growth catches up to the new tier. Returns whether it
     * rose ({@code by}: the master's name for the message, or null).
     */
    public static boolean raise(Player player, ShinobiData data, String id, Component by) {
        TalentData talents = data.talents();
        if (!talents.has(id) || !grows(Talents.get(id)) || talents.tier(id) >= MAX_TIER) {
            return false;
        }
        setTier(player, data, id, talents.tier(id) + 1, by);
        return true;
    }

    /** Sets a gift's tier (growth catches up), announces a rise, and checks combinations. */
    public static void setTier(Player player, ShinobiData data, String id, int tier, Component by) {
        TalentData talents = data.talents();
        int before = talents.tier(id);
        int t = Math.max(1, Math.min(MAX_TIER, tier));
        talents.setTier(id, t);
        talents.setGrowth(id, Math.max(talents.growth(id), threshold(t)));
        if (t > before) {
            announce(player, talents, id, t, by);
        }
        checkCombos(player, data);
        data.markPowersDirty();
        data.markDirty();
    }

    private static void announce(Player player, TalentData talents, String id, int tier, Component by) {
        if (player == null) {
            return;
        }
        if (talents.isHidden(id)) {
            Talent t = Talents.get(id);
            player.sendSystemMessage(Component.translatable("gift.noirm.tier.hidden_up",
                    Component.translatable((t == null ? Talent.Family.QUIRK : t.family()).translationKey())).withStyle(ChatFormatting.GRAY));
            return;
        }
        MutableComponent name = tiered(id, tier);
        if (by != null) {
            player.sendSystemMessage(Component.translatable("gift.noirm.tier.taught", by, name).withStyle(ChatFormatting.GOLD));
        } else {
            player.sendSystemMessage(Component.translatable("gift.noirm.tier.up", name).withStyle(ChatFormatting.GOLD));
        }
        if (tier >= LEGENDARY) {
            Gifts.title(player, Component.translatable("gift.noirm.tier.legendary").withStyle(s -> s.withColor(tierColor(LEGENDARY))), name);
            player.level().playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.9f, 1f);
        } else {
            player.level().playSound(null, player.blockPosition(), SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.7f, 0.9f + 0.1f * tier);
        }
    }

    // ---------------------------------------------------------------- combinations

    /** Whether {@code data} meets a combination's recipe (every part working at its tier, and its nature). */
    public static boolean recipeMet(ShinobiData data, Talent combo) {
        TalentData talents = data.talents();
        for (Map.Entry<String, Integer> part : combo.recipe().entrySet()) {
            if (!talents.has(part.getKey()) || talents.isSleeping(part.getKey()) || talents.tier(part.getKey()) < part.getValue()) {
                return false;
            }
        }
        return combo.recipeNature().isEmpty() || natureOf(combo.recipeNature()) != null
                && data.identity().affinity(natureOf(combo.recipeNature())) > 0f;
    }

    /** Combinations whose recipes are now met awaken. Returns them. */
    public static List<String> checkCombos(Player player, ShinobiData data) {
        List<String> woke = new ArrayList<>();
        for (Map.Entry<String, Talent> e : Talents.combos().entrySet()) {
            if (data.talents().has(e.getKey()) || !recipeMet(data, e.getValue())) {
                continue;
            }
            awaken(player, data, e.getKey(), e.getValue());
            woke.add(e.getKey());
        }
        return woke;
    }

    /** A combination awakens: its parts are known from now on. */
    static void awaken(Player player, ShinobiData data, String id, Talent combo) {
        TalentData talents = data.talents();
        talents.addEarned(id);
        combo.recipe().keySet().forEach(talents::reveal);
        data.markPowersDirty();
        data.markDirty();
        if (player == null) {
            return;
        }
        MutableComponent parts = Component.empty();
        boolean first = true;
        for (String part : combo.recipe().keySet()) {
            if (!first) {
                parts.append(" + ");
            }
            parts.append(tiered(part, talents.tier(part)));
            first = false;
        }
        MutableComponent name = Component.translatable(Talent.translationKey(id)).withStyle(ChatFormatting.GOLD);
        player.sendSystemMessage(Component.translatable("gift.noirm.combo.awakened", name, parts).withStyle(ChatFormatting.YELLOW));
        Gifts.title(player, Component.translatable("gift.noirm.combo.title").withStyle(ChatFormatting.GOLD), name);
        player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 0.8f, 1.3f);
    }

    static Nature natureOf(String name) {
        for (Nature n : Nature.values()) {
            if (n.getSerializedName().equals(name)) {
                return n;
            }
        }
        return null;
    }

    // ---------------------------------------------------------------- flaws overcome

    /** The strength a flaw turns into once overcome (null if it has none). */
    public static String flipOf(String flaw) {
        String to = current.flips().get(flaw);
        return to != null && Talents.get(to) != null ? to : null;
    }

    /**
     * {@code flaw} was just overcome (its training cure, the mindscape's fear trial): it flips into its strength.
     * The caller has removed the flaw. Returns the new gift, or null.
     */
    public static String overcome(Player player, ShinobiData data, String flaw) {
        String to = flipOf(flaw);
        if (to == null || !data.talents().addEarned(to)) {
            return null;
        }
        data.markPowersDirty();
        data.markDirty();
        if (player != null) {
            MutableComponent name = Component.translatable(Talent.translationKey(to)).withStyle(ChatFormatting.GOLD);
            player.sendSystemMessage(Component.translatable("gift.noirm.flip", Component.translatable(Talent.translationKey(flaw)), name)
                    .withStyle(ChatFormatting.YELLOW));
            Gifts.title(player, Component.translatable("gift.noirm.flip.title").withStyle(ChatFormatting.GOLD), name);
        }
        checkCombos(player, data);
        return to;
    }

    // ---------------------------------------------------------------- losing a tier (rarely)

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void died(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer || event.isCanceled()) {
            return;
        }
        ShinobiCapability.get(player).ifPresent(data -> death(player, data, player.getRandom()));
    }

    /** A death: with the rules' small chance, one gift of tier II+ drops a tier. Returns the gift, or null. */
    public static String death(Player player, ShinobiData data, RandomSource random) {
        float roll = forceLoseRoll >= 0f ? forceLoseRoll : random.nextFloat();
        if (roll >= current.loseChance()) {
            return null;
        }
        List<String> high = data.talents().active().stream().filter(id -> data.talents().tier(id) >= 2).toList();
        if (high.isEmpty()) {
            return null;
        }
        String id = high.get(random.nextInt(high.size()));
        int tier = data.talents().tier(id) - 1;
        data.talents().setTier(id, tier);
        data.talents().setGrowth(id, threshold(tier));
        data.markPowersDirty();
        data.markDirty();
        if (player != null && !data.talents().isHidden(id)) {
            player.sendSystemMessage(Component.translatable("gift.noirm.tier.lost", tiered(id, tier)).withStyle(ChatFormatting.RED));
        }
        return id;
    }

    // ---------------------------------------------------------------- masters

    /** The families a master raises (by the master's id path, e.g. "might_guy"). */
    public static List<String> families(String master) {
        return current.masters().getOrDefault(master, List.of());
    }

    /**
     * The gift a master would raise: one of their families, known, below V, with at least {@code master_share} of the
     * growth toward its next tier (all of it for V); the most advanced first. Null if none.
     */
    public static String masterPick(ShinobiData data, String master) {
        List<String> families = families(master);
        TalentData talents = data.talents();
        String best = null;
        float bestShare = -1f;
        for (String id : talents.active()) {
            Talent t = Talents.get(id);
            if (!grows(t) || talents.isHidden(id) || !families.contains(t.family().getSerializedName()) || talents.tier(id) >= MAX_TIER) {
                continue;
            }
            int tier = talents.tier(id);
            int from = threshold(tier), to = threshold(tier + 1);
            float share = to <= from ? 1f : (talents.growth(id) - from) / (float) (to - from);
            float needed = tier + 1 >= LEGENDARY ? 1f : current.masterShare();
            if (share >= needed && (share > bestShare || share == bestShare && best != null && tier > talents.tier(best))) {
                best = id;
                bestShare = share;
            }
        }
        return best;
    }

    /** A master's "Raise a gift" lesson. Returns whether a gift rose. */
    public static boolean masterRaise(Player player, ShinobiData data, String master, Component masterName) {
        String id = masterPick(data, master);
        return id != null && raise(player, data, id, masterName);
    }

    // ---------------------------------------------------------------- crew mates

    /** A crew mate gained {@code points} in {@code stat}: their gifts grow too (up to IV). */
    public static void allyTrained(SparringNinja ninja, String stat, int points) {
        if (points <= 0) {
            return;
        }
        List<String> gifts = NpcTalents.of(ninja);
        if (gifts.isEmpty()) {
            return;
        }
        CompoundTag growth = ninja.getPersistentData().getCompound(NPC_GROWTH);
        List<String> out = new ArrayList<>();
        List<String> rose = new ArrayList<>();
        for (String raw : gifts) {
            String id = Talents.bare(raw);
            Talent t = Talents.get(id);
            if (!grows(t)) {
                out.add(raw);
                continue;
            }
            int g = growth.getInt(id) + pointsFor(t, stat, points);
            growth.putInt(id, g);
            int tier = Talents.tier(raw);
            int next = tier;
            while (next < ALLY_MAX_TIER && g >= threshold(next + 1)) {
                next++;
            }
            if (next > tier) {
                rose.add(Talents.withTier(id, next));
            }
            out.add(Talents.withTier(id, next));
        }
        ninja.getPersistentData().put(NPC_GROWTH, growth);
        if (!rose.isEmpty()) {
            NpcTalents.set(ninja, out);
            Player leader = ninja.leaderId() == null ? null : ninja.level().getPlayerByUUID(ninja.leaderId());
            if (leader != null) {
                for (String r : rose) {
                    leader.sendSystemMessage(Component.translatable("gift.noirm.tier.ally_up", ninja.getDisplayName(),
                            tiered(Talents.bare(r), Talents.tier(r))).withStyle(ChatFormatting.GOLD));
                }
            }
        }
    }

    /** An NPC's growth points for a gift (tests, inspect). */
    public static int npcGrowth(SparringNinja ninja, String id) {
        return ninja.getPersistentData().getCompound(NPC_GROWTH).getInt(id);
    }

    // ---------------------------------------------------------------- the sheet

    /**
     * Synergy lines for the sheet: gifts that push the same perk as your clan or another gift, and combinations that
     * stir (every part known, tiers still short). Secret recipes stay hidden until then.
     */
    public static List<Component> synergies(ShinobiData data) {
        List<Component> out = new ArrayList<>();
        TalentData talents = data.talents();
        List<String> known = talents.active().stream().filter(id -> !talents.isHidden(id) && grows(Talents.get(id))).toList();
        Map<String, Float> clan = data.identity().perks();
        for (int a = 0; a < known.size(); a++) {
            String id = known.get(a);
            Talent t = Talents.get(id);
            for (Map.Entry<String, Float> m : t.modifiers().entrySet()) {
                Perk perk = Perk.byKey(m.getKey());
                if (perk == null || !perk.good(m.getValue())) {
                    continue;
                }
                Float c = clan.get(m.getKey());
                if (c != null && perk.good(c)) {
                    out.add(Component.translatable("gift.noirm.synergy.clan", tiered(id, talents.tier(id)),
                            Component.literal(data.identity().clanName()), Component.translatable(perk.translationKey(), "")
                                    .withStyle(ChatFormatting.AQUA)).withStyle(ChatFormatting.GRAY));
                    break;
                }
            }
            for (int b = a + 1; b < known.size(); b++) {
                String other = known.get(b);
                String shared = sharedGood(t, Talents.get(other));
                if (shared != null) {
                    out.add(Component.translatable("gift.noirm.synergy.pair", tiered(id, talents.tier(id)), tiered(other, talents.tier(other)),
                            Component.translatable("perk.noirm." + shared, "").withStyle(ChatFormatting.AQUA)).withStyle(ChatFormatting.GRAY));
                }
            }
        }
        for (Map.Entry<String, Talent> e : Talents.combos().entrySet()) {
            if (talents.has(e.getKey())) {
                continue;
            }
            Talent combo = e.getValue();
            boolean allKnown = combo.recipe().keySet().stream().allMatch(p -> talents.has(p) && !talents.isHidden(p));
            if (!allKnown || recipeMet(data, combo)) {
                continue;
            }
            MutableComponent needs = Component.empty();
            boolean first = true;
            for (Map.Entry<String, Integer> part : combo.recipe().entrySet()) {
                if (!first) {
                    needs.append(", ");
                }
                int have = talents.tier(part.getKey());
                needs.append(Component.translatable(Talent.translationKey(part.getKey())).append(" " + roman(part.getValue())
                        + (have >= part.getValue() ? " ✔" : " (" + roman(have) + ")"))
                        .withStyle(have >= part.getValue() ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
                first = false;
            }
            if (!combo.recipeNature().isEmpty() && natureOf(combo.recipeNature()) != null) {
                Nature n = natureOf(combo.recipeNature());
                needs.append(", ").append(Component.translatable(n.translationKey())
                        .withStyle(data.identity().affinity(n) > 0f ? ChatFormatting.GREEN : ChatFormatting.YELLOW));
            }
            out.add(Component.translatable("gift.noirm.synergy.stirs", needs).withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        return out;
    }

    /** A good perk two gifts both push, or null. */
    static String sharedGood(Talent a, Talent b) {
        for (Map.Entry<String, Float> m : a.modifiers().entrySet()) {
            Perk perk = Perk.byKey(m.getKey());
            Float o = b.modifiers().get(m.getKey());
            if (perk != null && o != null && perk.good(m.getValue()) && perk.good(o)) {
                return m.getKey();
            }
        }
        return null;
    }
}
