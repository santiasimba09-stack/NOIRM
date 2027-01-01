package com.noirm.clan;

import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import java.util.function.Supplier;

/**
 * Bloodlines (docs/WAVE_UNIQUE.md Part A, numbers in {@link BloodlineRules}): rolling a character's one or
 * two clans with real genetics, and waking what sleeps in the blood.
 *
 * <ul>
 *   <li><b>Pure or mixed:</b> {@code pure_chance} of rolls are one clan at full strength; the rest are a
 *       father's and a mother's clan, one of them dominant (its kekkei genkai works from the start).</li>
 *   <li><b>Per-perk inheritance:</b> every perk and trait of either clan comes from one parent at random
 *       ({@code dominant_share} for the dominant one). If that parent lacks it, the character lacks it.
 *       Values are never above a parent's, so the clans' caps and balance hold.</li>
 *   <li><b>The dormant kekkei genkai:</b> the second clan's sleeps (with its perks, its combined nature and its
 *       clan jutsu) until a crisis (the near-death awakening) wakes it; each crisis that doesn't makes the next likelier.</li>
 *   <li><b>Rare pairs</b> are mostly rerolled away; the few kept are distrusted and hunted.</li>
 *   <li><b>Half-blood specials:</b> a canon-linked pair's named bonus.</li>
 *   <li><b>Natures:</b> 1, 2 or 3 elemental affinities, picked with both clans' bias; a crisis can fuse two born
 *       natures into their release (Lava, Boil…: Mei Terumī), very rarely.</li>
 * </ul>
 */
public final class Bloodlines {
    private Bloodlines() {}

    // ================================================================ rolling

    /** A newcomer's blood from this world's clan odds (the creator, NPC ninjas). */
    public static Bloodline roll(MinecraftServer server, RandomSource random) {
        WorldClans clans = WorldClans.get(server);
        return roll(() -> clans.rollForNewcomer(random), random);
    }

    /** A newcomer's blood, each parent's clan drawn by {@code picker}. */
    public static Bloodline roll(Supplier<Clan> picker, RandomSource random) {
        BloodlineRules rules = BloodlineRules.get();
        Clan first = picker.get();
        if (random.nextFloat() < rules.pureChance()) {
            return rolledPure(first, random);
        }
        Clan second = null;
        for (int tries = 0; tries < 8 && second == null; tries++) {
            Clan other = picker.get();
            if (other.id().equals(first.id())) {
                continue;
            }
            Optional<BloodlineRules.RarePair> rare = rules.rarePair(first.id(), other.id());
            if (rare.isPresent() && random.nextFloat() >= rare.get().keep()) {
                continue; // rival or very powerful pairs are possible but very rare
            }
            second = other;
        }
        if (second == null) {
            return rolledPure(first, random);
        }
        boolean swap = random.nextBoolean();
        return mix(swap ? second : first, swap ? first : second, random.nextBoolean(), random);
    }

    /**
     * Another partner for {@code kept} (the creator's kept clan): never the same clan, nor {@code old}, the one it had;
     * rare pairs stay as rare as in {@link #roll}. Null if the world has nobody else.
     */
    public static Clan partner(Supplier<Clan> picker, Clan kept, String old, RandomSource random) {
        Clan last = null;
        for (int tries = 0; tries < 40; tries++) {
            Clan other = picker.get();
            if (other.id().equals(kept.id()) || other.id().equals(old)) {
                continue;
            }
            last = other;
            Optional<BloodlineRules.RarePair> rare = BloodlineRules.get().rarePair(kept.id(), other.id());
            if (rare.isEmpty() || random.nextFloat() < rare.get().keep()) {
                return other;
            }
        }
        return last;
    }

    /** A child of these two parents (Part B's parents): pure when they share a clan. */
    public static Bloodline child(Clan father, Clan mother, RandomSource random) {
        if (father.id().equals(mother.id())) {
            return rolledPure(father, random);
        }
        boolean fatherDominant = random.nextBoolean();
        return mix(fatherDominant ? father : mother, fatherDominant ? mother : father, fatherDominant, random);
    }

    /** A pure character with rolled natures, chakra colour and looks (the full perks and traits of the clan). */
    public static Bloodline rolledPure(Clan clan, RandomSource random) {
        Bloodline base = Bloodline.pure(clan);
        Map<Nature, Float> natures = rollNatures(clan, null, random);
        int[] look = rollLook(clan, null, random);
        return new Bloodline(clan.id(), "", true, base.picks(), base.traits(), natures, "", "", false,
                rollChakraColor(random), look[0], look[1], look[2]);
    }

    /**
     * Two clans: {@code dominant}'s kekkei genkai is awake, {@code second}'s sleeps. Each perk and trait of
     * either comes from one parent; the second clan's kekkei genkai perks are held back while it sleeps.
     */
    public static Bloodline mix(Clan dominant, Clan second, boolean fatherDominant, RandomSource random) {
        BloodlineRules rules = BloodlineRules.get();
        String dormant = second.kekkeiGenkai().orElse("");
        Set<String> held = new java.util.HashSet<>(rules.kekkeiPerks(dormant));
        List<Bloodline.PerkPick> picks = new ArrayList<>();
        Set<String> keys = new TreeSet<>(dominant.perks().keySet());
        keys.addAll(second.perks().keySet());
        for (String key : keys) {
            boolean fromDominant = random.nextFloat() < rules.dominantShare();
            Float d = dominant.perks().get(key);
            Float s = secondBorn(second, key) ? second.perks().get(key) : null; // clan revision: power types
            if (s != null && PARTNER_BOND.contains(key)) {
                fromDominant = false; // the partner bond (hound, colony) comes with the blood
            } else if (s == null && d != null && second.perks().containsKey(key)) {
                fromDominant = true; // the second parent's is withheld (hiden, family): the dominant's own
            }
            if (d != null) {
                picks.add(new Bloodline.PerkPick(key, d, Bloodline.DOMINANT, fromDominant));
            }
            if (s != null) {
                byte source = !dormant.isEmpty() && held.contains(key) ? Bloodline.DORMANT : Bloodline.SECOND;
                picks.add(new Bloodline.PerkPick(key, s, source, !fromDominant));
            }
        }
        Optional<BloodlineRules.Special> special = rules.special(dominant.id(), second.id());
        special.ifPresent(sp -> new java.util.TreeMap<>(sp.perks()).forEach(
                (k, v) -> picks.add(new Bloodline.PerkPick(k, v, Bloodline.SPECIAL, true))));
        List<ClanTrait> traits = new ArrayList<>();
        Set<ClanTrait> all = new LinkedHashSet<>(dominant.traits());
        all.addAll(second.traits());
        for (ClanTrait trait : all) {
            boolean fromDominant = random.nextFloat() < rules.dominantShare();
            if (fromDominant ? dominant.traits().contains(trait) : second.traits().contains(trait)) {
                traits.add(trait);
            }
        }
        Map<Nature, Float> natures = rollNatures(dominant, second, random);
        int[] look = rollLook(dominant, second, random);
        return new Bloodline(dominant.id(), second.id(), fatherDominant, List.copyOf(picks), List.copyOf(traits), natures,
                dormant, special.map(BloodlineRules.Special::id).orElse(""), rules.rarePair(dominant.id(), second.id()).isPresent(),
                rollChakraColor(random), look[0], look[1], look[2]);
    }

    // ================================================================ power types (clan revision, docs/CLANS.md)

    /** Perks a {@code family} second clan passes on: its name's reputation only, no bloodline perks. */
    public static final java.util.Set<String> REPUTATION = java.util.Set.of("crew_respect", "resolve");
    /** Perks that are a partnership's bond (the Inuzuka hound, the Aburame colony): always passed on. */
    public static final java.util.Set<String> PARTNER_BOND = java.util.Set.of("hound", "colony");

    /**
     * Whether a second clan's perk is born: a {@code bloodline} or {@code partnership} clan's all are (per-perk
     * genetics); a {@code hiden} clan's arts aren't (a parent or origin teaches them: {@link #teachHiden}); a
     * {@code family} passes its name's reputation only.
     */
    public static boolean secondBorn(Clan second, String perk) {
        return switch (second.powerType()) {
            case BLOODLINE, PARTNERSHIP -> true;
            case HIDEN -> false;
            case FAMILY -> REPUTATION.contains(perk);
        };
    }

    /** Whether a second clan's clan jutsu come with the blood (not hiden arts, and a family has none). */
    public static boolean bornWithJutsu(Clan second) {
        return second.powerType() == Clan.PowerType.BLOODLINE || second.powerType() == Clan.PowerType.PARTNERSHIP;
    }

    /**
     * A parent or origin teaches a hiden clan's arts (Part B's teachers; the cheat {@code /noirm bloodline teach}):
     * the clan's secret techniques may be used and are learned. Returns how many were new; 0 for a clan that isn't
     * hiden or isn't found.
     */
    public static int teachHiden(Player player, String clanId) {
        if (player.getServer() == null) {
            return 0;
        }
        Clan clan = WorldClans.get(player.getServer()).find(clanId).orElse(null);
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (clan == null || data == null || clan.powerType() != Clan.PowerType.HIDEN) {
            return 0;
        }
        int learned = 0;
        for (ResourceLocation id : clan.clanJutsu()) {
            data.identity().addClanJutsu(id);
            if (data.jutsu().learn(id, false)) {
                data.jutsu().equipIfRoom(id);
                learned++;
            }
        }
        data.markDirty();
        data.markPowersDirty();
        return learned;
    }

    // ================================================================ natures

    /** How many elemental affinities to roll: 1, 2 or 3 ({@code nature_counts}). */
    public static int rollNatureCount(RandomSource random) {
        List<Float> counts = BloodlineRules.get().natureCounts();
        float total = 0f;
        for (float c : counts) {
            total += Math.max(0f, c);
        }
        float roll = random.nextFloat() * total;
        for (int i = 0; i < counts.size(); i++) {
            roll -= Math.max(0f, counts.get(i));
            if (roll < 0f) {
                return Math.min(i + 1, Nature.BASIC.size());
            }
        }
        return 1;
    }

    /** One clan's weight per elemental nature (normalised to 1): its {@code nature_bias} entry, or its own natures. */
    public static Map<Nature, Float> bias(Clan clan) {
        BloodlineRules.NatureBias bias = BloodlineRules.get().natureBias();
        Map<Nature, Float> raw = new EnumMap<>(Nature.class);
        Map<String, Float> listed = bias.clans().get(clan.id());
        if (listed != null) {
            listed.forEach((k, v) -> {
                for (Nature n : Nature.BASIC) {
                    if (n.getSerializedName().equals(k)) {
                        raw.put(n, Math.max(0f, v));
                    }
                }
            });
        } else {
            clan.natures().forEach((n, a) -> {
                if (n.isBasic() && n.isElemental()) {
                    raw.put(n, a * 40f);
                }
            });
        }
        int unlisted = (int) Nature.BASIC.stream().filter(n -> !raw.containsKey(n)).count();
        for (Nature n : Nature.BASIC) {
            if (!raw.containsKey(n)) {
                raw.put(n, bias.baseline() / Math.max(1, unlisted));
            }
        }
        float total = 0f;
        for (float v : raw.values()) {
            total += v;
        }
        Map<Nature, Float> out = new EnumMap<>(Nature.class);
        for (Nature n : Nature.BASIC) {
            out.put(n, total <= 0f ? 1f / Nature.BASIC.size() : raw.get(n) / total);
        }
        return out;
    }

    /** Both parents' bias, half each ({@code second} null: one clan's). */
    public static Map<Nature, Float> bias(Clan a, Clan b) {
        Map<Nature, Float> first = bias(a);
        if (b == null) {
            return first;
        }
        Map<Nature, Float> other = bias(b);
        Map<Nature, Float> out = new EnumMap<>(Nature.class);
        for (Nature n : Nature.BASIC) {
            out.put(n, 0.5f * first.get(n) + 0.5f * other.get(n));
        }
        return out;
    }

    /**
     * The natures a character is born with: 1-3 elemental affinities picked with the clans' bias (the first
     * one primary, the others natural, or the clan's own stronger affinity: an Uchiha's Fire is 2.0), plus the
     * dominant clan's combined natures (its kekkei genkai) and both clans' Yin and Yang.
     */
    public static Map<Nature, Float> rollNatures(Clan dominant, Clan second, RandomSource random) {
        Map<Nature, Float> weights = new EnumMap<>(bias(dominant, second));
        int count = rollNatureCount(random);
        Map<Nature, Float> out = new EnumMap<>(Nature.class);
        for (int i = 0; i < count && !weights.isEmpty(); i++) {
            float total = 0f;
            for (float w : weights.values()) {
                total += w;
            }
            float roll = random.nextFloat() * total;
            Nature picked = null;
            for (Map.Entry<Nature, Float> e : weights.entrySet()) {
                picked = e.getKey();
                roll -= e.getValue();
                if (roll < 0f) {
                    break;
                }
            }
            weights.remove(picked);
            float clanAffinity = Math.max(dominant.natures().getOrDefault(picked, 0f),
                    second == null ? 0f : second.natures().getOrDefault(picked, 0f));
            float base = i == 0 ? Clan.PRIMARY_AFFINITY : Clan.SECONDARY_AFFINITY;
            out.put(picked, Math.max(base, clanAffinity));
        }
        dominant.natures().forEach((n, a) -> {
            if (!n.isBasic() || !n.isElemental()) {
                out.merge(n, a, Math::max);
            }
        });
        if (second != null) {
            second.natures().forEach((n, a) -> {
                if (!n.isElemental()) { // Yin and Yang run in either parent's blood
                    out.merge(n, a, Math::max);
                }
            });
        }
        return out;
    }

    // ================================================================ chakra colour and looks

    /** A chakra colour of one's own: often a canon blue, otherwise any hue ({@code chakra}). */
    public static int rollChakraColor(RandomSource random) {
        BloodlineRules.ChakraRoll c = BloodlineRules.get().chakra();
        float hue = random.nextFloat() < c.classicShare() ? range(c.classicHue(), random, 190f, 220f) : random.nextFloat() * 360f;
        float sat = range(c.saturation(), random, 0.55f, 0.9f);
        float val = range(c.brightness(), random, 0.85f, 1f);
        return Mth.hsvToRgb((hue % 360f) / 360f, Mth.clamp(sat, 0f, 1f), Mth.clamp(val, 0f, 1f)) & 0xFFFFFF;
    }

    private static float range(List<Float> range, RandomSource random, float lo, float hi) {
        float a = range.size() > 0 ? range.get(0) : lo;
        float b = range.size() > 1 ? range.get(1) : hi;
        return a + random.nextFloat() * (b - a);
    }

    /** Hair, eyes and skin from both parents (sometimes a blend): -1 where nothing is rolled. */
    public static int[] rollLook(Clan dominant, Clan second, RandomSource random) {
        float blend = BloodlineRules.get().lookBlendChance();
        int hair = parentColour(clanHair(dominant, random), second == null ? -1 : clanHair(second, random), blend, random);
        int eyes = parentColour(dominant.look().map(Clan.Look::defaultEyes).orElse(-1),
                second == null ? -1 : second.look().map(Clan.Look::defaultEyes).orElse(-1), blend, random);
        int skin = -1;
        if (second != null) { // a mixed child: each parent's skin, or between them
            int[] tones = com.noirm.creator.PlayerLook.Tone.SKIN.palette();
            skin = parentColour(tones[random.nextInt(tones.length)], tones[random.nextInt(tones.length)], blend, random);
        }
        return new int[]{hair, eyes, skin};
    }

    private static int clanHair(Clan clan, RandomSource random) {
        List<String> hair = clan.look().map(Clan.Look::hair).orElse(List.of());
        return hair.isEmpty() ? -1 : Clan.Look.rgb(hair.get(random.nextInt(hair.size())));
    }

    private static int parentColour(int a, int b, float blendChance, RandomSource random) {
        if (a < 0 || b < 0) {
            return a >= 0 ? a : b;
        }
        if (random.nextFloat() < blendChance) {
            return blend(a, b);
        }
        return random.nextBoolean() ? a : b;
    }

    /** Halfway between two colours. */
    public static int blend(int a, int b) {
        int r = (((a >> 16) & 0xFF) + ((b >> 16) & 0xFF)) / 2;
        int g = (((a >> 8) & 0xFF) + ((b >> 8) & 0xFF)) / 2;
        int bl = ((a & 0xFF) + (b & 0xFF)) / 2;
        return (r << 16) | (g << 8) | bl;
    }

    // ================================================================ the blood awakening

    /**
     * A crisis (the near-death awakening, {@code AwakeningSystem.awaken}) may wake what sleeps in the blood:
     * first the dormant kekkei genkai, then a two-nature release. Returns the title to show instead of the
     * usual one, or null. {@code roll} is 0-1 (random in play, fixed in tests).
     */
    public static String onCrisis(Player player, ShinobiData data, float roll) {
        ClanIdentity identity = data.identity();
        BloodlineRules rules = BloodlineRules.get();
        if (identity.hasDormant()) {
            if (roll < rules.dormant().after(identity.dormantCrises(), false)
                    + com.noirm.traits.Perks.get(data, com.noirm.traits.Perk.DORMANT_WAKE)) { // Awakened Blood (WAVE_GENETICS G1)
                awakenDormant(player, data);
                return "title.noirm.awakening.bloodline";
            }
            identity.addDormantCrisis();
            player.sendSystemMessage(Component.translatable("message.noirm.bloodline.stirs",
                    kekkeiName(identity.lineage().dormantKekkei())).withStyle(ChatFormatting.DARK_PURPLE));
            return null;
        }
        List<Nature> candidates = releaseCandidates(identity);
        if (candidates.isEmpty() || !identity.awakenedRelease().isEmpty()) {
            return null;
        }
        Nature nature = candidates.get(Math.min(candidates.size() - 1, (int) (roll * 997) % candidates.size()));
        if (roll < rules.release().after(identity.releaseCrises(), nature.tier() >= 3)) {
            awakenRelease(player, data, nature);
            return "title.noirm.awakening.release";
        }
        identity.addReleaseCrisis();
        return null;
    }

    /**
     * Wakes the dormant kekkei genkai: its perks arrive, its combined nature (Ice, Magnet) is granted, the
     * second clan's held-back clan jutsu are learned, and the eyes open (Sharingan, Byakugan). Returns false if
     * nothing sleeps.
     */
    public static boolean awakenDormant(Player player, ShinobiData data) {
        ClanIdentity identity = data.identity();
        if (!identity.hasDormant()) {
            return false;
        }
        String kekkei = identity.lineage().dormantKekkei();
        Clan second = player.getServer() == null ? null : WorldClans.get(player.getServer()).find(identity.lineage().second()).orElse(null);
        identity.awakenDormant();
        if (second != null) {
            second.natures().forEach((n, a) -> {
                if (!n.isBasic() && n.isElemental()) {
                    NatureSystem.grant(data, n, a);
                }
            });
            for (ResourceLocation id : second.clanJutsu()) {
                identity.addClanJutsu(id);
                if (data.jutsu().learn(id, false)) {
                    data.jutsu().equipIfRoom(id);
                }
            }
        }
        if ("sharingan".equals(kekkei)) {
            if (data.eyes().sharinganStage() == 0) {
                com.noirm.dojutsu.Sharingan.advance(player, data, "message.noirm.sharingan.awakened");
            }
        } else if ("byakugan".equals(kekkei)) {
            data.eyes().setByakugan(true);
            for (ResourceLocation id : com.noirm.dojutsu.Byakugan.BORN_WITH) {
                if (data.jutsu().learn(id, false)) {
                    data.jutsu().equipIfRoom(id);
                }
            }
        }
        player.sendSystemMessage(Component.translatable("message.noirm.bloodline.awakened", kekkeiName(kekkei),
                clanName(player.getServer(), identity.lineage().second())).withStyle(ChatFormatting.LIGHT_PURPLE));
        player.level().playSound(null, player.blockPosition(), SoundEvents.BEACON_ACTIVATE, SoundSource.PLAYERS, 1f, 0.7f);
        if (data.eyes().isFused()) { // both bloods in one eye
            player.sendSystemMessage(Component.translatable("message.noirm.eyes.fused").withStyle(ChatFormatting.WHITE));
        }
        data.markDirty();
        data.markPowersDirty();
        return true;
    }

    /**
     * The two-nature releases this character could awaken in a crisis: every elemental mix (Lava, Boil, Storm,
     * Ice, Magnet, Dust…) whose parts they were <i>born</i> with (natural affinity or more) and don't own yet.
     */
    public static List<Nature> releaseCandidates(ClanIdentity identity) {
        List<Nature> out = new ArrayList<>();
        Map<Nature, Float> born = identity.lineage().natures();
        for (Nature n : Nature.combined()) {
            if (!n.isElemental() || !com.noirm.arts.FusionTrial.fusable(n) || identity.affinity(n) > 0f) {
                continue;
            }
            boolean all = true;
            for (Nature part : n.components()) {
                all &= born.getOrDefault(part, 0f) >= Clan.SECONDARY_AFFINITY;
            }
            if (all) {
                out.add(n);
            }
        }
        return out;
    }

    /** Awakens a two-nature release (its affinity is the weaker born part's, at most primary). */
    public static void awakenRelease(Player player, ShinobiData data, Nature nature) {
        float affinity = Clan.PRIMARY_AFFINITY;
        for (Nature part : nature.components()) {
            affinity = Math.min(affinity, Math.max(Clan.SECONDARY_AFFINITY, data.identity().lineage().natures().getOrDefault(part, 0f)));
        }
        NatureSystem.grant(data, nature, affinity);
        data.identity().setAwakenedRelease(nature.getSerializedName());
        player.sendSystemMessage(Component.translatable("message.noirm.bloodline.release",
                Component.translatable(nature.translationKey()).withStyle(s -> s.withColor(nature.color()))).withStyle(ChatFormatting.GOLD));
        player.level().playSound(null, player.blockPosition(), SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.8f, 1.2f);
        data.markDirty();
        data.markPowersDirty();
    }

    // ================================================================ names

    public static Component kekkeiName(String kekkei) {
        return Component.translatable("creator.noirm.genetics.kekkei." + kekkei);
    }

    public static Component clanName(MinecraftServer server, String id) {
        if (server != null) {
            Optional<Clan> clan = WorldClans.get(server).find(id);
            if (clan.isPresent()) {
                return Component.literal(clan.get().name());
            }
        }
        return Component.literal(id);
    }
}
