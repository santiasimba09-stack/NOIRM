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
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * Births (docs/WAVE_GENETICS.md, wave G1 "Born different"): what a new character's body is. Rolled in the creator on
 * its own Birth tab, with its own rerolls, beside the clan, purity, talents and origin; applied when the creator
 * finishes. Most people are born in a village; some are born strong or frail or with a small mutation; a few come out
 * of a lab. Each birth is a file in {@code data/noirm/births/<id>.json} ({@code /reload}):
 * <ul>
 *   <li>{@code weight}; {@code rarity}: common, uncommon, rare, legendary (the creator's colour);</li>
 *   <li>{@code perks}: perk keys ({@code com.noirm.traits.Perk}), for life (Genome.contribute), even while secret;</li>
 *   <li>{@code body}: {@code stats} (added to the five rolled stats), {@code mutations} (one perk set picked at random),
 *   {@code implants} (clan DNA already in, fully expressed), {@code cells} (born with Hashirama cells), {@code clone}
 *   (a perfect clone: quality → stats and the Sage Transformation), {@code awaken} (the dormant blood or an Uchiha's
 *   first tomoe already awake), {@code body} ({@code engineered}: Kawaki's dial body; {@code kama}: a god's mark; {@code prosthetic}:
 *   born without the right arm, Amado's scientific arm in its place), and
 *   {@code jutsu} (known once the birth is known);</li>
 *   <li>{@code story}: {@code secret} (the chance it starts hidden), {@code reveal_days} [min, max], {@code maker}
 *   (orochimaru, amado: a kill switch used at most once), {@code heat} (lab records hunters read).</li>
 * </ul>
 */
public final class Births {
    /** An ordinary village birth: the fallback whenever a birth is missing or unknown. */
    public static final String VILLAGE = "village";
    /** The body kind of a child born with a prosthetic arm (Amado's lab child). */
    public static final String PROSTHETIC = "prosthetic";
    /** Birth rerolls on the creator's Birth tab. */
    public static final int REROLLS = 3;
    /** A perfect clone's quality is rolled in this range. */
    public static final float QUALITY_MIN = 0.5f, QUALITY_MAX = 1f;
    /** Stat points a perfect clone of quality 1 adds to each of the five rolled stats (scaled by quality). */
    public static final float CLONE_STATS = 4f;
    /** The full Sage Transformation (horn and shroud): its chance at the worst and best clone quality. */
    public static final float HORN_AT_WORST = 0.1f, HORN_AT_BEST = 0.8f;
    public static final ResourceLocation SAGE_SHROUD = Noirm.id("clone/sage_transformation");
    public static final ResourceLocation SAGE_HORN = Noirm.id("clone/sage_transformation_full");
    /** The maker tries the kill switch on a given in-game day with this chance (once in a life). */
    public static final float KILL_SWITCH_DAILY = 0.04f;
    /** The kill switch: how long you drop (ticks). */
    public static final int KILL_SWITCH_TICKS = 20 * 6;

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

    /** What the body is made of besides perks. */
    public record Body(Implants implants, boolean cells, boolean lab, boolean awaken, String kind, List<ResourceLocation> jutsu,
                       int stats, Map<String, Map<String, Float>> mutations) {
        public static final Body PLAIN = new Body(Implants.NONE, false, false, false, "", List.of(), 0, Map.of());
        public static final Codec<Body> CODEC = RecordCodecBuilder.create(i -> i.group(
                Implants.CODEC.optionalFieldOf("implants", Implants.NONE).forGetter(Body::implants),
                Codec.BOOL.optionalFieldOf("cells", false).forGetter(Body::cells),
                Codec.BOOL.optionalFieldOf("clone", false).forGetter(Body::lab),
                Codec.BOOL.optionalFieldOf("awaken", false).forGetter(Body::awaken),
                Codec.STRING.optionalFieldOf("body", "").forGetter(Body::kind),
                ResourceLocation.CODEC.listOf().optionalFieldOf("jutsu", List.of()).forGetter(Body::jutsu),
                Codec.intRange(-10, 10).optionalFieldOf("stats", 0).forGetter(Body::stats),
                Codec.unboundedMap(Codec.STRING, Codec.unboundedMap(Codec.STRING, Codec.FLOAT)).optionalFieldOf("mutations", Map.of())
                        .forGetter(Body::mutations)
        ).apply(i, Body::new));
    }

    /** Who knows about it: secrecy, the maker's kill switch, lab records. */
    public record Story(float secret, List<Integer> revealDays, String maker, float heat) {
        public static final Story PLAIN = new Story(0f, List.of(3, 10), "", 0f);
        public static final Codec<Story> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.floatRange(0, 1).optionalFieldOf("secret", 0f).forGetter(Story::secret),
                Codec.INT.listOf().optionalFieldOf("reveal_days", List.of(3, 10)).forGetter(Story::revealDays),
                Codec.STRING.optionalFieldOf("maker", "").forGetter(Story::maker),
                Codec.FLOAT.optionalFieldOf("heat", 0f).forGetter(Story::heat)
        ).apply(i, Story::new));
    }

    /** One birth file. */
    public record Birth(float weight, String rarity, Map<String, Float> perks, Body body, Story story) {
        public static final Codec<Birth> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.floatRange(0, 100_000).optionalFieldOf("weight", 1f).forGetter(Birth::weight),
                Codec.STRING.optionalFieldOf("rarity", "common").forGetter(Birth::rarity),
                Codec.unboundedMap(Codec.STRING, Codec.FLOAT).optionalFieldOf("perks", Map.of()).forGetter(Birth::perks),
                Body.CODEC.optionalFieldOf("body", Body.PLAIN).forGetter(Birth::body),
                Story.CODEC.optionalFieldOf("story", Story.PLAIN).forGetter(Birth::story)
        ).apply(i, Birth::new));

        public static final Birth PLAIN = new Birth(1f, "common", Map.of(), Body.PLAIN, Story.PLAIN);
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
        return id == null || id.isEmpty() || !all.containsKey(id) ? VILLAGE : id;
    }

    // ================================================================ rolling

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

    /** Whether birth {@code id} starts hidden, rolled. */
    public static boolean rollSecret(String id, RandomSource random) {
        return random.nextFloat() < get(id).story().secret();
    }

    /** One of {@code id}'s mutations at random ("" if it has none). */
    public static String rollMutation(String id, RandomSource random) {
        List<String> keys = new ArrayList<>(new java.util.TreeSet<>(get(id).body().mutations().keySet()));
        return keys.isEmpty() ? "" : keys.get(random.nextInt(keys.size()));
    }

    /** Points a perfect clone adds to each rolled stat (0 for any other birth). */
    public static int cloneStats(String id, float quality) {
        return get(id).body().lab() ? Math.round(CLONE_STATS * Mth.clamp(quality, 0f, 1f)) : 0;
    }

    /** Everything birth {@code id} adds to each of the five rolled stats (born strong or frail, a clone's quality). */
    public static int statBonus(String id, float quality) {
        return get(id).body().stats() + cloneStats(id, quality);
    }

    /** The chance a perfect clone of {@code quality} gets the full Sage Transformation (the horn) instead of the shroud. */
    public static float hornChance(float quality) {
        float t = Mth.clamp((quality - QUALITY_MIN) / (QUALITY_MAX - QUALITY_MIN), 0f, 1f);
        return HORN_AT_WORST + (HORN_AT_BEST - HORN_AT_WORST) * t;
    }

    // ================================================================ what it gives

    /** The perks of a body born as {@code dna.birth()}: the birth's, its mutation's, and the engineered body's dial. */
    static void contribute(java.util.function.BiConsumer<String, Float> sink, DnaData dna) {
        Birth b = get(dna.birth());
        b.perks().forEach(sink);
        if (!dna.mutation().isEmpty()) {
            b.body().mutations().getOrDefault(dna.mutation(), Map.of()).forEach(sink);
        }
        if (Engineered.KIND.equals(b.body().kind()) || Engineered.KIND.equals(dna.surgery())) {
            Engineered.contribute(sink, dna);
        }
        com.noirm.prosthetic.Prosthetics.contribute(sink, dna.prosthetics()); // lost arms and prosthetics (G2 part 2)
    }

    /** The perks of {@code id} (empty for the village). */
    public static Map<String, Float> perks(String id) {
        return get(id).perks();
    }

    /** Hunter heat for {@code data}'s birth (only once the records are known: a secret birth has no heat yet). */
    public static float heat(ShinobiData data) {
        return data.dna().birthSecret() ? 0f : get(data.dna().birth()).story().heat();
    }

    /** Whether {@code data}'s body is of kind {@code kind} ({@code engineered}, {@code kama}): born so, or rebuilt by surgery. */
    public static boolean body(ShinobiData data, String kind) {
        return kind.equals(get(data.dna().birth()).body().kind()) || kind.equals(data.dna().surgery());
    }

    /** Who holds {@code data}'s kill switch: the surgeon who planted one, else the birth's maker ("" if nobody). */
    public static String maker(DnaData dna) {
        return !dna.maker().isEmpty() ? dna.maker() : get(dna.birth()).story().maker();
    }

    /**
     * Gives {@code player} the body of birth {@code id} (the creator's finish, after the clan is set): any foreign
     * blood from an earlier body is cleared; stat points are added; a test subject's clan DNA goes in fully expressed;
     * a survivor's cells go in; a mutation is picked; what sleeps in the blood wakes; the maker's kill switch is armed.
     * A secret birth hides itself and keeps its techniques until it is revealed. {@code random} rolls the lab's choices.
     */
    public static void apply(Player player, ShinobiData data, String id, float quality, boolean secret, RandomSource random) {
        String birth = orVillage(id);
        Birth b = get(birth);
        DnaData dna = data.dna();
        dna.clear(); // a new body
        dna.setSurgery("");
        dna.setMaker("");
        dna.setBirth(birth, quality);
        dna.setMutation(rollMutation(birth, random));
        long now = player.level().getGameTime();
        List<Integer> days = b.story().revealDays();
        int lo = days.isEmpty() ? 3 : Math.max(0, days.get(0));
        int hi = days.size() < 2 ? lo : Math.max(lo, days.get(1));
        dna.setSecret(secret, secret ? now + Math.round((lo + random.nextInt(hi - lo + 1)) * (double) Samples.DAY) : 0L);
        dna.setKillSwitch(!b.story().maker().isEmpty(), false);
        int bonus = statBonus(birth, quality);
        if (bonus != 0) {
            data.setReserves(Math.max(1f, data.getReserves() + bonus));
            data.setTaijutsu(Math.max(1f, data.getTaijutsu() + bonus));
            data.setSpeed(Math.max(1f, data.getSpeed() + bonus));
            data.setControl(Math.max(1f, data.getControl() + bonus));
            data.setWillpower(Math.max(1f, data.getWillpower() + bonus));
        }
        Implants im = b.body().implants();
        int count = im.max() <= 0 ? 0 : im.min() + random.nextInt(Math.max(1, im.max() - im.min() + 1));
        List<String> pool = new ArrayList<>();
        for (Clan clan : ClanData.canonClans()) {
            if (!data.identity().hasBlood(clan.id()) && !clan.perks().containsKey("colony") && !clan.perks().containsKey("hound")) {
                pool.add(clan.id()); // (the hive and the hound don't come with blood)
            }
        }
        for (int i = 0; i < count && !pool.isEmpty(); i++) {
            String clan = pool.remove(random.nextInt(pool.size()));
            float purity = im.purityMin() + random.nextFloat() * Math.max(0f, im.purityMax() - im.purityMin());
            dna.addImplant(new DnaData.Implant(clan, purity, now - Math.round(daysToFull() * Samples.DAY), 1f, true)); // his lab work is clean
        }
        if (b.body().cells()) {
            HashiramaCells.bornWith(player, data);
        }
        if (b.body().awaken()) {
            awaken(player, data);
        }
        if (Engineered.KIND.equals(b.body().kind())) {
            dna.setDial(Engineered.DEFAULT_ATTACK);
        }
        if (PROSTHETIC.equals(b.body().kind())) {
            com.noirm.prosthetic.Prosthetics.bornWith(player, data); // Amado's lab child: his arm from the start
        }
        if (!secret) {
            teach(data, random);
        }
        data.markPowersDirty();
        data.markDirty();
    }

    /** Teaches what a known birth's body can do: its listed techniques, a clone's Sage Transformation. */
    static void teach(ShinobiData data, RandomSource random) {
        DnaData dna = data.dna();
        Birth b = get(dna.birth());
        List<ResourceLocation> learn = new ArrayList<>(b.body().jutsu());
        if (b.body().lab()) {
            learn.add(random.nextFloat() < hornChance(dna.birthQuality()) ? SAGE_HORN : SAGE_SHROUD);
        }
        for (ResourceLocation id : learn) {
            if (com.noirm.jutsu.JutsuData.get(id) != null && data.jutsu().learn(id, false)) {
                data.jutsu().equipIfRoom(id);
            }
        }
    }

    /** What sleeps in the blood is awake at birth: a second clan's kekkei genkai; an Uchiha's first tomoe. */
    static void awaken(Player player, ShinobiData data) {
        if (data.identity().hasDormant()) {
            com.noirm.clan.Bloodlines.awakenDormant(player, data);
        }
        if (data.identity().hasSharingan() && data.eyes().sharinganStage() < 1) {
            data.eyes().setSharinganStage(1);
        }
    }

    /** The secret comes out: a message, the techniques, the heat. Returns false if there was nothing to reveal. */
    public static boolean reveal(Player player, ShinobiData data, String why) {
        DnaData dna = data.dna();
        if (!dna.birthSecret()) {
            return false;
        }
        dna.setSecret(false, 0L);
        teach(data, player.getRandom());
        String birth = orVillage(dna.birth());
        player.sendSystemMessage(Component.translatable("message.noirm.birth.revealed." + why,
                Component.translatable("birth.noirm." + birth).withStyle(colour(get(birth).rarity()))).withStyle(ChatFormatting.LIGHT_PURPLE));
        player.sendSystemMessage(Component.translatable("birth.noirm." + birth + ".desc").withStyle(ChatFormatting.GRAY));
        data.markPowersDirty();
        data.markDirty();
        return true;
    }

    /** Hides the birth again ({@code /noirm birth hide}, for testing): it reveals itself after {@code days}. */
    public static void hide(Player player, ShinobiData data, double days) {
        data.dna().setSecret(true, player.level().getGameTime() + Math.round(days * Samples.DAY));
        data.markPowersDirty();
    }

    /** A near-death crisis (AwakeningSystem): a secret birth comes out. */
    public static void onCrisis(Player player, ShinobiData data) {
        reveal(player, data, "crisis");
    }

    // ================================================================ the maker's kill switch

    /** The maker speaks the phrase: you drop for a few seconds. Used once. Returns false if no switch is armed. */
    public static boolean fireKillSwitch(Player player, ShinobiData data) {
        DnaData dna = data.dna();
        if (!dna.killSwitch() || dna.killSwitchUsed()) {
            return false;
        }
        dna.setKillSwitch(true, true);
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, KILL_SWITCH_TICKS, 6, false, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, KILL_SWITCH_TICKS, 4, false, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 40, 0, false, false, true));
        String maker = maker(dna);
        player.sendSystemMessage(Component.translatable("message.noirm.birth.kill_switch",
                Component.translatable("birth.noirm.maker." + (maker.isEmpty() ? "unknown" : maker))).withStyle(ChatFormatting.DARK_RED));
        reveal(player, data, "kill_switch");
        data.markDirty();
        return true;
    }

    /** Takes the kill switch out (a scientist's surgery in wave G2; {@code /noirm birth killswitch remove} now). */
    public static boolean removeKillSwitch(ShinobiData data) {
        if (!data.dna().killSwitch()) {
            return false;
        }
        data.dna().setKillSwitch(false, data.dna().killSwitchUsed());
        data.markDirty();
        return true;
    }

    /** Once a second: secrets reveal on their day, the engineered body cools, the maker may test the switch. */
    public static void tick(Player player, ShinobiData data) {
        DnaData dna = data.dna();
        long now = player.level().getGameTime();
        if (dna.birthSecret() && dna.revealAt() > 0L && now >= dna.revealAt()) {
            reveal(player, data, "days");
        }
        if (body(data, Engineered.KIND)) {
            Engineered.tickSecond(player, data);
        }
        if (dna.killSwitch() && !dna.killSwitchUsed() && now % Samples.DAY < 20L
                && player.getRandom().nextFloat() < KILL_SWITCH_DAILY) {
            fireKillSwitch(player, data);
        }
    }

    // ================================================================ text

    /** "Birth: …" for chat. A secret birth shows as a village birth. */
    public static Component describe(ShinobiData data) {
        String birth = data.dna().birthSecret() ? VILLAGE : orVillage(data.dna().birth());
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
