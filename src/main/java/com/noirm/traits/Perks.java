package com.noirm.traits;

import com.noirm.clan.Clan;
import com.noirm.clan.WorldClans;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.JutsuDefinition;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.training.TrainingSystem;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.WeakHashMap;

/**
 * Everything a character's blood and talents add up to: the clan's perks plus each talent's
 * modifiers, summed per {@link Perk}. Players read theirs from {@code ShinobiData}; NPC ninjas from
 * their clan and the talents saved on them ({@link NpcTalents}). Cached until something changes.
 */
public final class Perks {
    /** No multiplier goes below this (a pile of −% can't make something free or useless). */
    public static final float MIN_MULTIPLIER = 0.1f;
    /** Dodges through a liquid or smoke body never pass this chance. */
    public static final float MAX_DODGE = 0.8f;
    /** Late Bloomer: XP below this stat value ×(1 − {@link #BLOOMER_SLOW}), at or above it ×(1 + {@link #BLOOMER_FAST}). */
    public static final float BLOOMER_STAT = 30f;
    public static final float BLOOMER_SLOW = 0.25f;
    public static final float BLOOMER_FAST = 0.6f;
    /** Rough control (the Uzumaki, the Senju, Jūgo's clan): full penalty at or below this CTL… */
    public static final float ROUGH_FULL_BELOW = 10f;
    /** …fading to nothing at this CTL. */
    public static final float ROUGH_GONE_AT = 50f;
    /** Genjutsu lose this many times the rough-control penalty (fine illusions need fine control). */
    public static final float ROUGH_GENJUTSU = 2f;
    /**
     * NPC ninjas feel like their clan but don't blow up the difficulty: their raw combat perks (health,
     * healing, damage dealt and taken, jutsu power) count at this share. Identity perks (liquid and smoke
     * bodies, poison immunity, resistances, weaknesses) count in full.
     */
    public static final float NPC_COMBAT_SHARE = 0.5f;
    /**
     * NPC ninjas' clan chakra pool is capped at this multiple (an Uzumaki ninja has ×3, not ×100), so a clan
     * NPC casts a bit more often than others but can still run dry.
     */
    public static final float NPC_POOL_CAP = 3f;
    private static final java.util.Set<Perk> NPC_SCALED = java.util.EnumSet.of(Perk.MAX_HEALTH, Perk.HEALTH_REGEN,
            Perk.MELEE_DAMAGE, Perk.DAMAGE_TAKEN, Perk.JUTSU_POWER, Perk.GENJUTSU_POWER,
            Perk.PARRY_WINDOW, Perk.GUARD); // a Hyūga ninja's guard is good, not a wall (wave "Hyūga")
    /** NPC totals are rebuilt at most this often (ticks). */
    private static final int NPC_CACHE_TICKS = 40;

    /** Behaviours whose jutsu count as genjutsu, and medical techniques. */
    public static final Set<String> GENJUTSU_BEHAVIORS = Set.of("genjutsu", "mirage", "tree_bind", "tsukuyomi");
    public static final Set<String> MEDICAL_BEHAVIORS = Set.of("heal", "medic_palm", "healing_field", "hundred_healings", "regen_burst");

    private static final Map<LivingEntity, NpcCache> NPC = new WeakHashMap<>();

    private record NpcCache(int tick, EnumMap<Perk, Float> totals) {}

    private Perks() {}

    // ---------------------------------------------------------------- totals

    /**
     * Sums clan perks and talents' modifiers (a sleeping gift, {@code ~id}, gives nothing yet). A tiered id
     * ({@code id#3}, wave 5) multiplies the gift's good modifiers by its tier's scale; costs stay as they are.
     */
    public static EnumMap<Perk, Float> resolve(Map<String, Float> clanPerks, List<String> talents) {
        EnumMap<Perk, Float> totals = new EnumMap<>(Perk.class);
        add(totals, clanPerks);
        for (String id : talents) {
            if (Talents.isSleeping(id)) {
                continue;
            }
            Talent talent = Talents.get(id);
            if (talent != null) {
                int tier = Talents.tier(id);
                if (tier <= 1 || talent.kind() == Talent.Kind.NEGATIVE) {
                    add(totals, talent.modifiers());
                } else {
                    addScaled(totals, talent.modifiers(), com.noirm.gifts.GiftGrowth.scale(tier));
                }
            }
        }
        return totals;
    }

    /** Adds modifiers with their good side multiplied by {@code scale} (a cost, the bad side, stays). */
    static void addScaled(EnumMap<Perk, Float> totals, Map<String, Float> modifiers, float scale) {
        modifiers.forEach((key, amount) -> {
            Perk perk = Perk.byKey(key);
            if (perk != null) {
                float a = perk.good(amount) ? amount * scale : amount;
                totals.merge(perk, a, perk.kind() == Perk.Kind.FLAG ? Math::max : Float::sum);
            }
        });
    }

    private static void add(EnumMap<Perk, Float> totals, Map<String, Float> modifiers) {
        modifiers.forEach((key, amount) -> {
            Perk perk = Perk.byKey(key);
            if (perk != null) {
                totals.merge(perk, amount, perk.kind() == Perk.Kind.FLAG ? Math::max : Float::sum);
            }
        });
    }

    /** A player's totals. */
    public static EnumMap<Perk, Float> totals(ShinobiData data) {
        TalentData talents = data.talents();
        long key = ((long) data.identity().version() << 40) ^ ((long) talents.changes() << 16) ^ Talents.version()
                ^ ((long) data.dna().changes() << 52) // foreign blood (docs/WAVE_DNA.md)
                ^ ((long) data.creator().childhood().hashCode() << 8) // what you did as a child
                ^ ((long) data.talk().changes() << 22) // words, plans and gifts of people
                ^ ((long) data.chakraIdentity().changes() << 28) ^ ((long) com.noirm.chakra.ChakraLooks.version() << 34); // chakra identity (wave 5)
        EnumMap<Perk, Float> cached = talents.cached(key);
        if (cached == null) {
            cached = resolve(data.identity().perks(), talents.tiered()); // sleeping gifts wait (wave 3), tiers scale (wave 5)
            com.noirm.chakra.ChakraIdentity.contribute(cached, data.chakraIdentity()); // texture and quality (wave 5)
            add(cached, com.noirm.creator.Childhood.perks(data.creator().childhood()));
            add(cached, data.identity().housePerks()); // the Hyūga main or branch house (ClanHouses)
            com.noirm.dna.Genome.contribute(cached, data.dna());
            com.noirm.talk.Boosts.contribute(cached, data);
            talents.cache(key, cached);
        }
        return cached;
    }

    /** Any living thing's totals: players, NPC ninjas, nothing for everything else. */
    public static Map<Perk, Float> totals(LivingEntity entity) {
        if (entity instanceof Player player) {
            ShinobiData data = ShinobiCapability.get(player).orElse(null);
            return data == null ? Map.of() : totals(data);
        }
        if (entity instanceof SparringNinja ninja && !ninja.level().isClientSide()) {
            NpcCache cache = NPC.get(ninja);
            if (cache == null || ninja.tickCount - cache.tick >= NPC_CACHE_TICKS || ninja.tickCount < cache.tick) {
                EnumMap<Perk, Float> totals = resolve(clanPerks(ninja), NpcTalents.of(ninja));
                com.noirm.chakra.ChakraIdentity.contribute(totals, com.noirm.chakra.ChakraIdentity.of(ninja)); // wave 5
                NPC_SCALED.forEach(p -> totals.computeIfPresent(p, (k, v) -> v * NPC_COMBAT_SHARE));
                cache = new NpcCache(ninja.tickCount, totals);
                NPC.put(ninja, cache);
            }
            return cache.totals;
        }
        return Map.of();
    }

    /** Rebuilds an NPC's totals next time (its clan or talents changed). */
    public static void forget(LivingEntity entity) {
        NPC.remove(entity);
    }

    private static Map<String, Float> clanPerks(SparringNinja ninja) {
        if (ninja.clanId().isEmpty() || ninja.getServer() == null) {
            return Map.of();
        }
        if (!ninja.blood().dominant().isEmpty()) {
            return ninja.blood().perks(); // a rolled bloodline: each perk from one parent (docs/WAVE_UNIQUE.md)
        }
        return WorldClans.get(ninja.getServer()).find(ninja.clanId()).map(Clan::perks).orElse(Map.of());
    }

    public static float get(ShinobiData data, Perk perk) {
        return totals(data).getOrDefault(perk, 0f);
    }

    public static float get(LivingEntity entity, Perk perk) {
        return totals(entity).getOrDefault(perk, 0f);
    }

    public static boolean has(LivingEntity entity, Perk perk) {
        return get(entity, perk) > 0f;
    }

    /** 1 + the amount, for PERCENT perks (never below {@link #MIN_MULTIPLIER}). */
    public static float mult(ShinobiData data, Perk perk) {
        return Math.max(MIN_MULTIPLIER, 1f + get(data, perk));
    }

    public static float mult(LivingEntity entity, Perk perk) {
        return Math.max(MIN_MULTIPLIER, 1f + get(entity, perk));
    }

    // ---------------------------------------------------------------- the rules other systems ask for

    /** Jutsu with sealing in their bones: clan sealing jutsu and anything with "seal" in its id. */
    public static boolean isSealing(ResourceLocation id) {
        return id != null && (id.getPath().contains("seal") || ClanJutsu.SEALING.contains(id));
    }

    /** Everything that changes a jutsu's power: all jutsu, genjutsu, medical, sealing. */
    public static float jutsuPowerMultiplier(LivingEntity caster, ResourceLocation id, JutsuDefinition def) {
        Map<Perk, Float> t = totals(caster);
        if (t.isEmpty()) {
            return 1f;
        }
        // A body art (chakra_free: the Hyūga's techniques) isn't ninjutsu: the clan's weak-ninjutsu penalty skips it.
        float bonus = def.chakraFree() ? 0f : t.getOrDefault(Perk.JUTSU_POWER, 0f);
        if (GENJUTSU_BEHAVIORS.contains(def.behavior())) {
            bonus += t.getOrDefault(Perk.GENJUTSU_POWER, 0f) - ROUGH_GENJUTSU * roughControl(caster, t);
        }
        if (id.getPath().startsWith("medical/") || MEDICAL_BEHAVIORS.contains(def.behavior())) {
            bonus += t.getOrDefault(Perk.MEDICAL_POWER, 0f);
        }
        if (isSealing(id)) {
            bonus += t.getOrDefault(Perk.SEALING_POWER, 0f);
        }
        return Math.max(MIN_MULTIPLIER, 1f + bonus);
    }

    /** Everything that changes a jutsu's chakra cost. */
    public static float jutsuCostMultiplier(LivingEntity caster, ResourceLocation id) {
        Map<Perk, Float> t = totals(caster);
        if (t.isEmpty()) {
            return 1f;
        }
        float bonus = t.getOrDefault(Perk.JUTSU_COST, 0f) + (isSealing(id) ? t.getOrDefault(Perk.SEALING_COST, 0f) : 0f)
                + roughControl(caster, t);
        return Math.max(MIN_MULTIPLIER, 1f + bonus);
    }

    /** The rough-control penalty right now: full at low CTL, gone by {@link #ROUGH_GONE_AT}. Players only. */
    public static float roughControl(LivingEntity caster, Map<Perk, Float> t) {
        float rough = t.getOrDefault(Perk.ROUGH_CONTROL, 0f);
        if (rough <= 0f || !(caster instanceof Player player)) {
            return 0f;
        }
        float ctl = ShinobiCapability.get(player).map(ShinobiData::getControl).orElse(ShinobiData.DEFAULT_STAT);
        return rough * net.minecraft.util.Mth.clamp((ROUGH_GONE_AT - ctl) / (ROUGH_GONE_AT - ROUGH_FULL_BELOW), 0f, 1f);
    }

    /**
     * How many times a normal shinobi's chakra pool this player's blood gives: 1 + chakra_pool, plus
     * jinchuriki_pool while a beast is sealed inside (an Uzumaki: 100, an Uzumaki jinchūriki: 150). At least 0.1.
     */
    public static float poolMultiplier(ShinobiData data) {
        float pool = get(data, Perk.CHAKRA_POOL);
        if (data.biju().isJinchuriki()) {
            pool += get(data, Perk.JINCHURIKI_POOL);
        }
        return Math.max(MIN_MULTIPLIER, 1f + pool);
    }

    /** An NPC ninja's clan pool multiplier: its clan's, between 1 and {@link #NPC_POOL_CAP} (never below 1 for NPCs). */
    public static float npcPoolMultiplier(LivingEntity ninja) {
        return net.minecraft.util.Mth.clamp(1f + get(ninja, Perk.CHAKRA_POOL), 1f, NPC_POOL_CAP);
    }

    /** How much more a loud chakra draws attention: wild-ninja tries and how far mobs notice you, ×this. */
    public static float beaconMultiplier(LivingEntity entity) {
        return 1f + Math.max(0f, get(entity, Perk.CHAKRA_BEACON));
    }

    /** XP multiplier for a trained stat: all stats, that stat, Late Bloomer. */
    public static float statXpMultiplier(ShinobiData data, String stat, float value) {
        EnumMap<Perk, Float> t = totals(data);
        if (t.isEmpty()) {
            return 1f;
        }
        Perk own = switch (stat) {
            case "taijutsu" -> Perk.XP_TAIJUTSU;
            case "speed" -> Perk.XP_SPEED;
            case "vitality" -> Perk.XP_VITALITY;
            case "reserves" -> Perk.XP_RESERVES;
            case "durability" -> Perk.XP_DURABILITY;
            case "control" -> Perk.XP_CONTROL;
            case "willpower" -> Perk.XP_WILLPOWER;
            default -> null;
        };
        float bonus = t.getOrDefault(Perk.STAT_XP, 0f) + (own == null ? 0f : t.getOrDefault(own, 0f));
        if (t.getOrDefault(Perk.LATE_BLOOMER, 0f) > 0f) {
            bonus += value < BLOOMER_STAT ? -BLOOMER_SLOW : BLOOMER_FAST;
        }
        return Math.max(MIN_MULTIPLIER, 1f + bonus);
    }

    public static float statXpMultiplier(ShinobiData data, TrainingSystem.Stat stat) {
        return statXpMultiplier(data, stat.key().toLowerCase(java.util.Locale.ROOT), TrainingSystem.stat(data, stat));
    }

    /** Less chance to be caught in a genjutsu: × this (0.2..1). */
    public static float genjutsuTakeMultiplier(LivingEntity target) {
        float mind = target instanceof net.minecraft.world.entity.player.Player p
                ? ShinobiCapability.get(p).map(d -> com.noirm.mind.MindWays.genjutsuResist(p, d)).orElse(0f) : 0f; // the mindscape
        return Math.max(0.2f, 1f - get(target, Perk.GENJUTSU_RESIST) - mind - com.noirm.training.Skills.genjutsuWard(target));
    }

    /** The starting-stat bonus of some perks and talents (creation). */
    public static float startBonus(Map<String, Float> clanPerks, List<String> talents, Perk perk) {
        return resolve(clanPerks, talents).getOrDefault(perk, 0f);
    }

    // ---------------------------------------------------------------- describing

    /** One line per perk, "Chakra pool +35%", green when it helps and red when it hurts. */
    public static List<Component> lines(Map<String, Float> modifiers) {
        List<Component> out = new ArrayList<>();
        for (Perk perk : Perk.values()) {
            Float amount = modifiers.get(perk.key());
            if (amount == null || amount == 0f) {
                continue;
            }
            out.add(line(perk, amount));
        }
        return out;
    }

    /** All perks on one line, comma-separated. */
    public static MutableComponent inline(Map<String, Float> modifiers) {
        MutableComponent text = Component.empty();
        List<Component> lines = lines(modifiers);
        for (int i = 0; i < lines.size(); i++) {
            if (i > 0) {
                text.append(Component.literal(", ").withStyle(ChatFormatting.GRAY));
            }
            text.append(lines.get(i));
        }
        return text;
    }

    /** Jutsu names, comma-separated. */
    public static MutableComponent jutsuNames(List<ResourceLocation> ids) {
        MutableComponent text = Component.empty();
        for (int i = 0; i < ids.size(); i++) {
            if (i > 0) {
                text.append(", ");
            }
            text.append(Component.translatable("jutsu." + ids.get(i).getNamespace() + "." + ids.get(i).getPath().replace('/', '.'))
                    .withStyle(ChatFormatting.GOLD));
        }
        return text;
    }

    public static MutableComponent line(Perk perk, float amount) {
        return Component.translatable(perk.translationKey(), perk.format(amount))
                .withStyle(perk.good(amount) ? ChatFormatting.GREEN : ChatFormatting.RED);
    }

    /** A player's gifts by name, the hidden ones as "??? (family)". */
    public static MutableComponent talentNames(TalentData data) {
        return talentNames(data.markedTiered());
    }

    /** "Deep Reserves, Prodigy, Cursed Luck" coloured by kind, with each description on hover (ids may carry marks). */
    public static MutableComponent talentNames(List<String> ids) {
        MutableComponent text = Component.empty();
        boolean first = true;
        for (String id : ids) {
            if (!first) {
                text.append(Component.literal(", ").withStyle(ChatFormatting.GRAY));
            }
            Talent t = Talents.get(id);
            if (Talents.isHidden(id)) { // a hidden or sleeping gift (wave 3): only its family shows
                ProfileSync.TalentView view = ProfileSync.TalentView.of(id);
                text.append(view.name().withStyle(s -> s.withColor(view.color()).withHoverEvent(new net.minecraft.network.chat.HoverEvent(
                        net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT, view.description()))));
                first = false;
                continue;
            }
            int color = t == null ? 0xAAAAAA : t.kind().color();
            MutableComponent hover = Component.translatable(Talent.descriptionKey(Talents.bare(id)));
            if (t != null) {
                for (Component l : lines(t.modifiers())) {
                    hover.append("\n").append(l);
                }
            }
            text.append(Component.translatable(Talent.translationKey(Talents.bare(id))).withStyle(s -> s.withColor(color)
                    .withHoverEvent(new net.minecraft.network.chat.HoverEvent(net.minecraft.network.chat.HoverEvent.Action.SHOW_TEXT, hover))));
            int tier = Talents.tier(id);
            if (tier > 1) { // wave 5: the tier in its ink
                text.append(Component.literal(" " + com.noirm.gifts.GiftGrowth.roman(tier))
                        .withStyle(s -> s.withColor(com.noirm.gifts.GiftGrowth.tierColor(tier))));
            }
            first = false;
        }
        if (first) {
            text.append(Component.translatable("talent.noirm.none").withStyle(ChatFormatting.GRAY));
        }
        return text;
    }
}
