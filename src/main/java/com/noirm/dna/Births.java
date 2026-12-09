package com.noirm.dna;

import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;
import com.noirm.Noirm;
import com.noirm.clan.Clan;
import com.noirm.clan.ClanData;
import com.noirm.data.CodecJsonLoader;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Births (docs/WAVE_GENETICS.md, wave G1 "Born different"): what a new character's body is, rolled in the creator with
 * each clan roll beside the clan, purity, talents and origin. Most people are born in a village; a few come out of a
 * lab. Each birth is a file in {@code data/noirm/births/<id>.json} ({@code /reload}):
 * <ul>
 *   <li>{@code weight}: how often it is rolled; {@code rarity}: common, uncommon, rare, legendary (the creator's colour);</li>
 *   <li>{@code perks}: perk keys ({@code com.noirm.traits.Perk}), in full for life (Genome.contribute);</li>
 *   <li>{@code implants}: clan DNA already in the body, fully expressed (Orochimaru's test subjects);</li>
 *   <li>{@code cells}: born carrying Hashirama cells (a Yamato-like survivor);</li>
 *   <li>{@code clone}: a perfect clone: the quality roll adds to every rolled stat (CharacterCreator.finalStats) and picks
 *   the Sage Transformation;</li>
 *   <li>{@code heat}: hunter heat for life (labs keep records; hunters read them).</li>
 * </ul>
 */
public final class Births {
    /** An ordinary village birth: the fallback whenever a birth is missing or unknown. */
    public static final String VILLAGE = "village";
    /** A perfect clone's quality is rolled in this range. */
    public static final float QUALITY_MIN = 0.5f, QUALITY_MAX = 1f;
    /** Stat points a perfect clone of quality 1 adds to each of the five rolled stats (scaled by quality). */
    public static final float CLONE_STATS = 4f;
    /** The full Sage Transformation (horn and shroud): its chance at the worst and best clone quality. */
    public static final float HORN_AT_WORST = 0.1f, HORN_AT_BEST = 0.8f;
    public static final ResourceLocation SAGE_SHROUD = Noirm.id("clone/sage_transformation");
    public static final ResourceLocation SAGE_HORN = Noirm.id("clone/sage_transformation_full");

    /** Clan DNA already in a lab body at birth. */
    public record Implants(int min, int max, float purityMin, float purityMax) {
        public static final Implants NONE = new Implants(0, 0, 0.7f, 0.9f);
        public static final Codec<Implants> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.intRange(0, 8).optionalFieldOf("min", 0).forGetter(Implants::min),
                Codec.intRange(0, 8).optionalFieldOf("max", 0).forGetter(Implants::max),
                Codec.floatRange(0, 1).optionalFieldOf("purity_min", 0.7f).forGetter(Implants::purityMin),
                Codec.floatRange(0, 1).optionalFieldOf("purity_max", 0.9f).forGetter(Implants::purityMax)
        ).apply(i, Implants::new));
    }

    /** One birth file. */
    public record Birth(float weight, String rarity, Map<String, Float> perks, Implants implants, boolean cells, boolean lab,
                        float heat) {
        public static final Codec<Birth> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.floatRange(0, 100_000).optionalFieldOf("weight", 1f).forGetter(Birth::weight),
                Codec.STRING.optionalFieldOf("rarity", "common").forGetter(Birth::rarity),
                Codec.unboundedMap(Codec.STRING, Codec.FLOAT).optionalFieldOf("perks", Map.of()).forGetter(Birth::perks),
                Implants.CODEC.optionalFieldOf("implants", Implants.NONE).forGetter(Birth::implants),
                Codec.BOOL.optionalFieldOf("cells", false).forGetter(Birth::cells),
                Codec.BOOL.optionalFieldOf("clone", false).forGetter(Birth::lab),
                Codec.FLOAT.optionalFieldOf("heat", 0f).forGetter(Birth::heat)
        ).apply(i, Birth::new));

        public static final Birth PLAIN = new Birth(1f, "common", Map.of(), Implants.NONE, false, false, 0f);
    }

    private static Map<String, Birth> all = Map.of();

    private Births() {}

    static void accept(Map<ResourceLocation, Birth> files) {
        Map<String, Birth> out = new TreeMap<>();
        files.forEach((id, birth) -> {
            if (id.getNamespace().equals(Noirm.MOD_ID)) {
                out.put(id.getPath(), birth);
            }
        });
        all = Map.copyOf(out);
    }

    /** Every birth by id (sorted). */
    public static Map<String, Birth> all() {
        return all;
    }

    public static boolean exists(String id) {
        return all.containsKey(id);
    }

    /** The birth {@code id}, or a plain village birth. */
    public static Birth get(String id) {
        Birth birth = id == null ? null : all.get(id);
        return birth == null ? Birth.PLAIN : birth;
    }

    /** {@code id}, or the village birth if it is empty or unknown. */
    public static String orVillage(String id) {
        return id == null || id.isEmpty() || !all.containsKey(id) && !VILLAGE.equals(id) ? VILLAGE : id;
    }

    /** A weighted random birth (village if no data is loaded). */
    public static String roll(RandomSource random) {
        float total = 0f;
        for (Birth b : all.values()) {
            total += Math.max(0f, b.weight());
        }
        if (total <= 0f) {
            return VILLAGE;
        }
        float pick = random.nextFloat() * total;
        for (Map.Entry<String, Birth> e : all.entrySet()) {
            pick -= Math.max(0f, e.getValue().weight());
            if (pick <= 0f) {
                return e.getKey();
            }
        }
        return VILLAGE;
    }

    /** The share of births that are {@code id} (0–1), from the weights. */
    public static float share(String id) {
        float total = 0f;
        for (Birth b : all.values()) {
            total += Math.max(0f, b.weight());
        }
        return total <= 0f ? 0f : Math.max(0f, get(id).weight()) / total;
    }

    /** How well a lab body turned out, {@link #QUALITY_MIN}–{@link #QUALITY_MAX}. */
    public static float rollQuality(RandomSource random) {
        return QUALITY_MIN + random.nextFloat() * (QUALITY_MAX - QUALITY_MIN);
    }

    /** Points a perfect clone adds to each rolled stat (0 for any other birth). */
    public static int cloneStats(String id, float quality) {
        return get(id).lab() ? Math.round(CLONE_STATS * Mth.clamp(quality, 0f, 1f)) : 0;
    }

    /** The chance a perfect clone of {@code quality} gets the full Sage Transformation (the horn) instead of the shroud. */
    public static float hornChance(float quality) {
        float t = Mth.clamp((quality - QUALITY_MIN) / (QUALITY_MAX - QUALITY_MIN), 0f, 1f);
        return HORN_AT_WORST + (HORN_AT_BEST - HORN_AT_WORST) * t;
    }

    /** The perks of {@code id} (empty for the village). */
    public static Map<String, Float> perks(String id) {
        return get(id).perks();
    }

    /** Hunter heat for {@code data}'s birth. */
    public static float heat(ShinobiData data) {
        return get(data.dna().birth()).heat();
    }

    /**
     * Gives {@code player} the body of birth {@code id} (the creator's finish, after the clan is set): any foreign
     * blood from an earlier body is cleared; a test subject's clan DNA goes in fully expressed; a survivor's
     * Hashirama cells go in; a perfect clone learns its Sage Transformation. {@code random} rolls the lab's choices.
     */
    public static void apply(Player player, ShinobiData data, String id, float quality, RandomSource random) {
        String birth = orVillage(id);
        Birth b = get(birth);
        DnaData dna = data.dna();
        dna.clear(); // a new body
        dna.setBirth(birth, quality);
        long now = player.level().getGameTime();
        int count = b.implants().max() <= 0 ? 0
                : b.implants().min() + random.nextInt(Math.max(1, b.implants().max() - b.implants().min() + 1));
        List<String> pool = new ArrayList<>();
        for (Clan clan : ClanData.canonClans()) {
            if (!data.identity().hasBlood(clan.id()) && !clan.perks().containsKey("colony") && !clan.perks().containsKey("hound")) {
                pool.add(clan.id()); // (the hive and the hound don't come with blood)
            }
        }
        for (int i = 0; i < count && !pool.isEmpty(); i++) {
            String clan = pool.remove(random.nextInt(pool.size()));
            float purity = b.implants().purityMin() + random.nextFloat() * Math.max(0f, b.implants().purityMax() - b.implants().purityMin());
            DnaData.Implant implant = new DnaData.Implant(clan, purity, now - Math.round(daysToFull() * Samples.DAY), 1f);
            dna.addImplant(implant); // the tick sees it fully expressed and teaches the clan's techniques
        }
        if (b.cells()) {
            HashiramaCells.bornWith(player, data);
        }
        if (b.lab()) {
            // (the quality's stat points are in CharacterCreator.finalStats, so the creator shows them)
            ResourceLocation sage = random.nextFloat() < hornChance(quality) ? SAGE_HORN : SAGE_SHROUD;
            if (data.jutsu().learn(sage, false)) {
                data.jutsu().equipIfRoom(sage);
            }
        }
        data.markPowersDirty();
        data.markDirty();
    }

    /** "You were born …" for chat (nothing for a plain village birth). */
    public static Component describe(ShinobiData data) {
        String birth = orVillage(data.dna().birth());
        Component name = Component.translatable("birth.noirm." + birth).withStyle(colour(get(birth).rarity()));
        return Component.translatable("message.noirm.birth.born", name,
                Component.translatable("birth.noirm." + birth + ".desc")).withStyle(ChatFormatting.GRAY);
    }

    /** The chat colour of a rarity. */
    public static ChatFormatting colour(String rarity) {
        return switch (rarity) {
            case "uncommon" -> ChatFormatting.GREEN;
            case "rare" -> ChatFormatting.AQUA;
            case "legendary" -> ChatFormatting.LIGHT_PURPLE;
            default -> ChatFormatting.WHITE;
        };
    }

    /** Game days an implant needs to express fully (config), so a birth implant can be dated far enough back. */
    private static double daysToFull() {
        return Math.max(0.0, com.noirm.config.NoirmConfig.DNA_EXPRESSION_DAYS.get()) + 1.0;
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
    public static final class BirthLoader {
        private BirthLoader() {}

        @SubscribeEvent
        public static void addReloadListeners(AddReloadListenerEvent event) {
            event.addListener(new CodecJsonLoader<>("births", Birth.CODEC, Births::accept));
        }
    }
}
