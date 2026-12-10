package com.noirm.run;

import com.noirm.science.TechAge;
import io.netty.buffer.Unpooled;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.FloatTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;

import java.io.ByteArrayOutputStream;
import java.util.Base64;
import java.util.EnumSet;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * How a run is set up (docs/WAVE_UNIQUE_RUNS.md, wave 1): the rerolls each part of the character creator gives, the
 * odds of every roll (a multiplier per rarity tier and per item), the world rules, the surprise quirk, and the era,
 * storyteller and canon level later waves build on. One copy lives in each world ({@link RunData}); the server's is
 * {@link #current()}. Chosen on the NOIRM World screen before a world is made, or with {@code /noirm run}.
 */
public final class RunSettings {
    /** The most rerolls a part (or the shared pool) can have. */
    public static final int MAX_ROLLS = 20;
    /** The biggest odds multiplier. */
    public static final float MAX_MULT = 10f;
    /** Pity: each miss adds this much to the Jōnin, Kage and Sage tiers' odds for that part (when pity is on). */
    public static final float PITY_STEP = 0.25f;
    public static final float DEFAULT_JINCHURIKI = 0.03f;
    public static final float DEFAULT_QUIRK = 1f / 3f;
    /** The share code's prefix (and format version). */
    public static final String CODE_PREFIX = "NR2-";
    /** Codes made before gifts and flaws (0.43.0–0.44.0) still read; their gift settings come out as the defaults. */
    public static final String OLD_CODE_PREFIX = "NR1-";
    /** Gifts and flaws (wave 3): the base count of born gifts, the most flaws, the share of born gifts hidden. */
    public static final int DEFAULT_GIFTS = 2, MAX_GIFTS = 5, DEFAULT_FLAWS = 2, MAX_FLAWS = 3;
    public static final float DEFAULT_HIDDEN = 0.25f;

    /** The four kinds of creator rerolls. */
    public enum Part {
        CLAN, GIFTS, ORIGIN, BIRTH;

        public String key() {
            return keyOf(this);
        }

        /** The odds category this part's rolls draw from. */
        public Category category() {
            return switch (this) {
                case CLAN -> Category.CLANS;
                case GIFTS -> Category.GIFTS;
                case ORIGIN -> Category.ORIGINS;
                case BIRTH -> Category.BIRTHS;
            };
        }
    }

    /** What the odds settings cover. */
    public enum Category {
        CLANS, BIRTHS, ORIGINS, GIFTS;

        public String key() {
            return keyOf(this);
        }
    }

    /** Rarity tiers, in canon words: set by how rare an item is at its base odds ({@link RunOdds#tier}). */
    public enum Tier {
        CIVILIAN(0xFFB8B0A0), GENIN(0xFF8FC97A), CHUNIN(0xFF6FA8DC), JONIN(0xFFB38CE6), KAGE(0xFFF0B84A), SAGE(0xFFFF6B5A);

        public final int colour;

        Tier(int colour) {
            this.colour = colour;
        }

        public String key() {
            return keyOf(this);
        }

        /** Jōnin and rarer: what pity helps. */
        public boolean rare() {
            return ordinal() >= JONIN.ordinal();
        }
    }

    /** How much of the canon cast the world keeps (wave 13 uses it). */
    public enum CanonLevel {
        CANON, MIXED, ORIGINAL;

        public String key() {
            return keyOf(this);
        }
    }

    /** When the world starts (wave 13 adds its full effects; the tech age follows it now). */
    public enum Era {
        WARRING_STATES, THIRD_WAR, PRESENT, BORUTO;

        public String key() {
            return keyOf(this);
        }

        /** The tech age this era forces, or null to roll it as before (the present). */
        public TechAge techAge() {
            return switch (this) {
                case WARRING_STATES, THIRD_WAR -> TechAge.CLASSIC;
                case BORUTO -> TechAge.MODERN;
                case PRESENT -> null;
            };
        }
    }

    /** Who tells the world's story (wave 14 adds its effects). */
    public enum Storyteller {
        PATIENT_SAGE, WANDERING_BARD, WAR_GOD, SHADOW;

        public String key() {
            return keyOf(this);
        }
    }

    /** World rules: any number at once (docs/WAVE_UNIQUE_RUNS.md). */
    public enum Rule {
        SCARCE_CHAKRA, NO_SEALS, FREE_BEASTS, KEKKEI_WORLD, LONG_DAYS;

        public String key() {
            return keyOf(this);
        }

        /** Whether a world can roll it as a surprise quirk (no seals is too harsh to spring on anyone). */
        public boolean quirkable() {
            return this != NO_SEALS;
        }
    }

    private RunPreset preset = RunPreset.CANON_STORY;
    private CanonLevel canon = CanonLevel.MIXED;
    private Era era = Era.PRESENT;
    private Storyteller storyteller = Storyteller.PATIENT_SAGE;
    private final int[] rolls = new int[Part.values().length];
    private int shared;
    private boolean pity;
    private final float[][] tiers = new float[Category.values().length][Tier.values().length];
    /** Per-item multipliers, "category:id" (e.g. "clans:uchiha") → multiplier; 0 = never. */
    private final Map<String, Float> items = new TreeMap<>();
    /** The share of clan rolls that are canon clans (0–1); below 0 = the data's ({@code clan_odds/canon.json}). */
    private float canonShare = -1f;
    private float jinchuriki = DEFAULT_JINCHURIKI;
    private float kekkei = 1f;
    private float eyes = 1f;
    private final EnumSet<Rule> rules = EnumSet.noneOf(Rule.class);
    private float quirkChance = DEFAULT_QUIRK;
    /** The rule this world rolled by itself (also in {@link #rules}), or null. */
    private Rule quirk;
    /** A world made before run settings existed (0.43.0). */
    private boolean legacy;
    private int gifts = DEFAULT_GIFTS;
    private int flaws = DEFAULT_FLAWS;
    private float hidden = DEFAULT_HIDDEN;

    public RunSettings() {
        RunPreset.CANON_STORY.apply(this);
    }

    // ---------------------------------------------------------------- the server's copy

    /** Before a world starts (and on the test server): the classic numbers. */
    private static RunSettings current = classic();

    /** The running world's settings (server side; the classic numbers when no world runs). */
    public static RunSettings current() {
        return current;
    }

    static void setCurrent(RunSettings settings) {
        current = settings == null ? classic() : settings;
    }

    /**
     * The numbers before 0.43.0 (clan 4, gifts 5, origin 3, birth 3 rerolls, no shared pool, base odds, no rules):
     * the game-test server runs on these so older tests keep their meaning.
     */
    public static RunSettings classic() {
        RunSettings s = new RunSettings();
        s.preset = RunPreset.CUSTOM;
        s.rolls[Part.CLAN.ordinal()] = 4;
        s.rolls[Part.GIFTS.ordinal()] = 5;
        s.rolls[Part.ORIGIN.ordinal()] = 3;
        s.rolls[Part.BIRTH.ordinal()] = 3;
        s.shared = 0;
        s.quirkChance = 0f;
        s.gifts = DEFAULT_GIFTS;
        s.flaws = 1; // one flaw at most, and nothing hidden or sleeping: older tests keep their meaning
        s.hidden = 0f;
        return s;
    }

    public static RunSettings preset(RunPreset preset) {
        RunSettings s = new RunSettings();
        preset.apply(s);
        return s;
    }

    public RunSettings copy() {
        RunSettings s = new RunSettings();
        s.load(save(new CompoundTag()));
        return s;
    }

    // ---------------------------------------------------------------- getters and setters

    public RunPreset preset() {
        return preset;
    }

    /** Called by {@link RunPreset#apply}; everything else marks the settings {@link RunPreset#CUSTOM}. */
    void setPresetOnly(RunPreset preset) {
        this.preset = preset;
    }

    private void custom() {
        preset = RunPreset.CUSTOM;
    }

    public CanonLevel canon() {
        return canon;
    }

    public void setCanon(CanonLevel canon) {
        this.canon = canon;
        custom();
    }

    public Era era() {
        return era;
    }

    public void setEra(Era era) {
        this.era = era;
        custom();
    }

    public Storyteller storyteller() {
        return storyteller;
    }

    public void setStoryteller(Storyteller storyteller) {
        this.storyteller = storyteller;
        custom();
    }

    public int rolls(Part part) {
        return rolls[part.ordinal()];
    }

    public void setRolls(Part part, int n) {
        rolls[part.ordinal()] = clampRolls(n);
        custom();
    }

    public int shared() {
        return shared;
    }

    public void setShared(int n) {
        shared = clampRolls(n);
        custom();
    }

    /** Every reroll the settings give a character, shared pool included. */
    public int totalRolls() {
        int n = shared;
        for (int r : rolls) {
            n += r;
        }
        return n;
    }

    public boolean pity() {
        return pity;
    }

    public void setPity(boolean on) {
        pity = on;
        custom();
    }

    public float tier(Category category, Tier tier) {
        return tiers[category.ordinal()][tier.ordinal()];
    }

    public void setTier(Category category, Tier tier, float mult) {
        tiers[category.ordinal()][tier.ordinal()] = clampMult(mult);
        custom();
    }

    /** An item's own multiplier (1 when untouched). */
    public float item(Category category, String id) {
        return items.getOrDefault(category.key() + ":" + id, 1f);
    }

    public void setItem(Category category, String id, float mult) {
        float m = clampMult(mult);
        if (Math.abs(m - 1f) < 1e-4f) {
            items.remove(category.key() + ":" + id);
        } else {
            items.put(category.key() + ":" + id, m);
        }
        custom();
    }

    public Map<String, Float> items() {
        return java.util.Collections.unmodifiableMap(items);
    }

    /** The canon share setting: below 0 means "the data's" (use {@link RunOdds#canonShare} for the value in effect). */
    public float canonShareSetting() {
        return canonShare;
    }

    public void setCanonShare(float share) {
        canonShare = share < 0f ? -1f : Math.min(1f, share);
        custom();
    }

    public float jinchuriki() {
        return jinchuriki;
    }

    public void setJinchuriki(float chance) {
        jinchuriki = Math.max(0f, Math.min(1f, chance));
        custom();
    }

    public float kekkei() {
        return kekkei;
    }

    public void setKekkei(float mult) {
        kekkei = clampMult(mult);
        custom();
    }

    public float eyes() {
        return eyes;
    }

    public void setEyes(float mult) {
        eyes = clampMult(mult);
        custom();
    }

    public boolean has(Rule rule) {
        return rules.contains(rule);
    }

    public EnumSet<Rule> rules() {
        return EnumSet.copyOf(rules.isEmpty() ? EnumSet.noneOf(Rule.class) : rules);
    }

    public void setRule(Rule rule, boolean on) {
        if (on) {
            rules.add(rule);
        } else {
            rules.remove(rule);
            if (quirk == rule) {
                quirk = null;
            }
        }
        custom();
    }

    public float quirkChance() {
        return quirkChance;
    }

    public void setQuirkChance(float chance) {
        quirkChance = Math.max(0f, Math.min(1f, chance));
        custom();
    }

    public Rule quirk() {
        return quirk;
    }

    /** The world rolls its surprise: one rule not already on (the preset stays as it was). */
    void setQuirk(Rule rule) {
        quirk = rule;
        if (rule != null) {
            rules.add(rule);
        }
    }

    public boolean legacy() {
        return legacy;
    }

    /** How many gifts a character is born with before the extra chances (1–5). */
    public int gifts() {
        return gifts;
    }

    public void setGifts(int n) {
        gifts = Math.max(1, Math.min(MAX_GIFTS, n));
        custom();
    }

    /** The most flaws (weaknesses) one character can roll (0–3). */
    public int flaws() {
        return flaws;
    }

    public void setFlaws(int n) {
        flaws = Math.max(0, Math.min(MAX_FLAWS, n));
        custom();
    }

    /** The share of born gifts that start hidden (0–1); 0 also turns sleeping gifts off. */
    public float hidden() {
        return hidden;
    }

    public void setHidden(float share) {
        hidden = Float.isNaN(share) ? 0f : Math.max(0f, Math.min(1f, share));
        custom();
    }

    /** Called by {@link RunPreset#apply}: the preset's gift numbers. */
    void presetGifts(int giftCount, int flawCount, float hiddenShare) {
        gifts = giftCount;
        flaws = flawCount;
        hidden = hiddenShare;
    }

    void setLegacy(boolean legacy) {
        this.legacy = legacy;
    }

    /** Fields presets set without turning the settings into Custom. */
    void presetValues(int clan, int gifts, int origin, int birth, int sharedPool, float[] tierMults, float jinchurikiChance,
                      float kekkeiMult, float eyesMult, float quirk, CanonLevel level, Era startEra, Storyteller teller) {
        rolls[Part.CLAN.ordinal()] = clan;
        rolls[Part.GIFTS.ordinal()] = gifts;
        rolls[Part.ORIGIN.ordinal()] = origin;
        rolls[Part.BIRTH.ordinal()] = birth;
        shared = sharedPool;
        for (float[] row : tiers) {
            System.arraycopy(tierMults, 0, row, 0, row.length);
        }
        items.clear();
        canonShare = -1f;
        jinchuriki = jinchurikiChance;
        kekkei = kekkeiMult;
        eyes = eyesMult;
        rules.clear();
        this.quirk = null;
        quirkChance = quirk;
        pity = false;
        canon = level;
        era = startEra;
        storyteller = teller;
    }

    private static int clampRolls(int n) {
        return Math.max(0, Math.min(MAX_ROLLS, n));
    }

    private static float clampMult(float m) {
        return Float.isNaN(m) ? 1f : Math.max(0f, Math.min(MAX_MULT, m));
    }

    // ---------------------------------------------------------------- saving

    public CompoundTag save(CompoundTag tag) {
        tag.putString("Preset", preset.key());
        tag.putString("Canon", canon.key());
        tag.putString("Era", era.key());
        tag.putString("Storyteller", storyteller.key());
        tag.putIntArray("Rolls", rolls.clone());
        tag.putInt("Shared", shared);
        tag.putBoolean("Pity", pity);
        CompoundTag t = new CompoundTag();
        for (Category c : Category.values()) {
            ListTag list = new ListTag();
            for (float f : tiers[c.ordinal()]) {
                list.add(FloatTag.valueOf(f));
            }
            t.put(c.key(), list);
        }
        tag.put("Tiers", t);
        CompoundTag i = new CompoundTag();
        items.forEach(i::putFloat);
        tag.put("Items", i);
        tag.putFloat("CanonShare", canonShare);
        tag.putFloat("Jinchuriki", jinchuriki);
        tag.putFloat("Kekkei", kekkei);
        tag.putFloat("Eyes", eyes);
        ListTag r = new ListTag();
        rules.forEach(rule -> r.add(StringTag.valueOf(rule.key())));
        tag.put("Rules", r);
        tag.putFloat("QuirkChance", quirkChance);
        tag.putString("Quirk", quirk == null ? "" : quirk.key());
        tag.putBoolean("Legacy", legacy);
        tag.putInt("Gifts", gifts);
        tag.putInt("Flaws", flaws);
        tag.putFloat("Hidden", hidden);
        return tag;
    }

    public void load(CompoundTag tag) {
        preset = byKey(RunPreset.class, tag.getString("Preset"), RunPreset.CUSTOM);
        canon = byKey(CanonLevel.class, tag.getString("Canon"), CanonLevel.MIXED);
        era = byKey(Era.class, tag.getString("Era"), Era.PRESENT);
        storyteller = byKey(Storyteller.class, tag.getString("Storyteller"), Storyteller.PATIENT_SAGE);
        int[] r = tag.getIntArray("Rolls");
        for (int k = 0; k < rolls.length; k++) {
            rolls[k] = k < r.length ? clampRolls(r[k]) : 0;
        }
        shared = clampRolls(tag.getInt("Shared"));
        pity = tag.getBoolean("Pity");
        CompoundTag t = tag.getCompound("Tiers");
        for (Category c : Category.values()) {
            ListTag list = t.getList(c.key(), Tag.TAG_FLOAT);
            for (int k = 0; k < Tier.values().length; k++) {
                tiers[c.ordinal()][k] = k < list.size() ? clampMult(list.getFloat(k)) : 1f;
            }
        }
        items.clear();
        CompoundTag i = tag.getCompound("Items");
        for (String key : i.getAllKeys()) {
            items.put(key, clampMult(i.getFloat(key)));
        }
        canonShare = tag.contains("CanonShare") ? tag.getFloat("CanonShare") : -1f;
        jinchuriki = tag.contains("Jinchuriki") ? Math.max(0f, Math.min(1f, tag.getFloat("Jinchuriki"))) : DEFAULT_JINCHURIKI;
        kekkei = tag.contains("Kekkei") ? clampMult(tag.getFloat("Kekkei")) : 1f;
        eyes = tag.contains("Eyes") ? clampMult(tag.getFloat("Eyes")) : 1f;
        rules.clear();
        ListTag rl = tag.getList("Rules", Tag.TAG_STRING);
        for (int k = 0; k < rl.size(); k++) {
            Rule rule = byKey(Rule.class, rl.getString(k), null);
            if (rule != null) {
                rules.add(rule);
            }
        }
        quirkChance = tag.contains("QuirkChance") ? Math.max(0f, Math.min(1f, tag.getFloat("QuirkChance"))) : DEFAULT_QUIRK;
        quirk = byKey(Rule.class, tag.getString("Quirk"), null);
        legacy = tag.getBoolean("Legacy");
        gifts = tag.contains("Gifts") ? Math.max(1, Math.min(MAX_GIFTS, tag.getInt("Gifts"))) : DEFAULT_GIFTS;
        flaws = tag.contains("Flaws") ? Math.max(0, Math.min(MAX_FLAWS, tag.getInt("Flaws"))) : DEFAULT_FLAWS;
        hidden = tag.contains("Hidden") ? Math.max(0f, Math.min(1f, tag.getFloat("Hidden"))) : DEFAULT_HIDDEN;
    }

    /** For packets: everything, compactly. */
    public void write(FriendlyByteBuf buf) {
        buf.writeByte(preset.ordinal());
        buf.writeByte(canon.ordinal());
        buf.writeByte(era.ordinal());
        buf.writeByte(storyteller.ordinal());
        for (int r : rolls) {
            buf.writeByte(r);
        }
        buf.writeByte(shared);
        buf.writeBoolean(pity);
        for (float[] row : tiers) {
            for (float f : row) {
                buf.writeFloat(f);
            }
        }
        buf.writeVarInt(items.size());
        items.forEach((k, v) -> {
            buf.writeUtf(k, 128);
            buf.writeFloat(v);
        });
        buf.writeFloat(canonShare);
        buf.writeFloat(jinchuriki);
        buf.writeFloat(kekkei);
        buf.writeFloat(eyes);
        int mask = 0;
        for (Rule rule : rules) {
            mask |= 1 << rule.ordinal();
        }
        buf.writeVarInt(mask);
        buf.writeFloat(quirkChance);
        buf.writeByte(quirk == null ? -1 : quirk.ordinal());
        buf.writeBoolean(legacy);
        buf.writeByte(gifts);
        buf.writeByte(flaws);
        buf.writeFloat(hidden);
    }

    public static RunSettings read(FriendlyByteBuf buf) {
        return read(buf, true);
    }

    /** {@code withGifts} false: an old ({@value #OLD_CODE_PREFIX}) code without the gift settings. */
    static RunSettings read(FriendlyByteBuf buf, boolean withGifts) {
        RunSettings s = new RunSettings();
        s.preset = pick(RunPreset.values(), buf.readByte(), RunPreset.CUSTOM);
        s.canon = pick(CanonLevel.values(), buf.readByte(), CanonLevel.MIXED);
        s.era = pick(Era.values(), buf.readByte(), Era.PRESENT);
        s.storyteller = pick(Storyteller.values(), buf.readByte(), Storyteller.PATIENT_SAGE);
        for (int k = 0; k < s.rolls.length; k++) {
            s.rolls[k] = clampRolls(buf.readByte());
        }
        s.shared = clampRolls(buf.readByte());
        s.pity = buf.readBoolean();
        for (float[] row : s.tiers) {
            for (int k = 0; k < row.length; k++) {
                row[k] = clampMult(buf.readFloat());
            }
        }
        s.items.clear();
        int n = Math.min(buf.readVarInt(), 512);
        for (int k = 0; k < n; k++) {
            s.items.put(buf.readUtf(128), clampMult(buf.readFloat()));
        }
        s.canonShare = buf.readFloat();
        s.jinchuriki = Math.max(0f, Math.min(1f, buf.readFloat()));
        s.kekkei = clampMult(buf.readFloat());
        s.eyes = clampMult(buf.readFloat());
        int mask = buf.readVarInt();
        s.rules.clear();
        for (Rule rule : Rule.values()) {
            if ((mask & 1 << rule.ordinal()) != 0) {
                s.rules.add(rule);
            }
        }
        s.quirkChance = Math.max(0f, Math.min(1f, buf.readFloat()));
        int q = buf.readByte();
        s.quirk = q >= 0 && q < Rule.values().length ? Rule.values()[q] : null;
        s.legacy = buf.readBoolean();
        if (withGifts) {
            s.gifts = Math.max(1, Math.min(MAX_GIFTS, buf.readByte()));
            s.flaws = Math.max(0, Math.min(MAX_FLAWS, buf.readByte()));
            s.hidden = Math.max(0f, Math.min(1f, buf.readFloat()));
        } else {
            s.gifts = DEFAULT_GIFTS;
            s.flaws = DEFAULT_FLAWS;
            s.hidden = DEFAULT_HIDDEN;
        }
        return s;
    }

    // ---------------------------------------------------------------- share codes

    /** A short code holding every setting, and the world seed when given ("NR1-…"). */
    public String toCode(String seed) {
        FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.buffer());
        write(buf);
        buf.writeUtf(seed == null ? "" : seed, 64);
        byte[] raw = new byte[buf.readableBytes()];
        buf.readBytes(raw);
        buf.release();
        Deflater deflater = new Deflater(Deflater.BEST_COMPRESSION, true);
        deflater.setInput(raw);
        deflater.finish();
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] chunk = new byte[256];
        while (!deflater.finished()) {
            out.write(chunk, 0, deflater.deflate(chunk));
        }
        deflater.end();
        return CODE_PREFIX + Base64.getUrlEncoder().withoutPadding().encodeToString(out.toByteArray());
    }

    /** What a code holds: the settings and the seed ("" if none). */
    public record Decoded(RunSettings settings, String seed) {}

    /** Reads a code made by {@link #toCode}; null if it isn't one. */
    public static Decoded fromCode(String code) {
        if (code == null) {
            return null;
        }
        String c = code.trim();
        boolean old = c.startsWith(OLD_CODE_PREFIX);
        if (!c.startsWith(CODE_PREFIX) && !old) {
            return null;
        }
        try {
            byte[] packed = Base64.getUrlDecoder().decode(c.substring(CODE_PREFIX.length())); // both prefixes are 4 long
            Inflater inflater = new Inflater(true);
            inflater.setInput(packed);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] chunk = new byte[256];
            int guard = 0;
            while (!inflater.finished() && guard++ < 64) {
                int n = inflater.inflate(chunk);
                if (n == 0 && (inflater.needsInput() || inflater.needsDictionary())) {
                    break;
                }
                out.write(chunk, 0, n);
            }
            inflater.end();
            FriendlyByteBuf buf = new FriendlyByteBuf(Unpooled.wrappedBuffer(out.toByteArray()));
            RunSettings s = read(buf, !old);
            s.legacy = false;
            String seed = buf.readableBytes() > 0 ? buf.readUtf(64) : "";
            return new Decoded(s, seed);
        } catch (IllegalArgumentException | IndexOutOfBoundsException | DataFormatException e) {
            return null;
        }
    }

    // ---------------------------------------------------------------- words

    /** "A Canon story world in the present, told by the Patient Sage · 6/6/4/4 rerolls +3 shared · long days". */
    public MutableComponent summary() {
        MutableComponent out = Component.translatable("run.noirm.summary",
                Component.translatable("run.noirm.preset." + preset.key()),
                Component.translatable("run.noirm.era." + era.key() + ".in"),
                Component.translatable("run.noirm.storyteller." + storyteller.key() + ".by"),
                Component.translatable("run.noirm.canon." + canon.key()));
        out.append(" · ").append(Component.translatable("run.noirm.summary.rolls", rolls(Part.CLAN), rolls(Part.GIFTS),
                rolls(Part.ORIGIN), rolls(Part.BIRTH), shared));
        if (!rules.isEmpty()) {
            MutableComponent list = Component.empty();
            boolean first = true;
            for (Rule rule : rules) {
                if (!first) {
                    list.append(", ");
                }
                first = false;
                list.append(Component.translatable("run.noirm.rule." + rule.key()));
            }
            out.append(" · ").append(list.withStyle(ChatFormatting.GOLD));
        }
        return out;
    }

    // ---------------------------------------------------------------- helpers

    static String keyOf(Enum<?> e) {
        return e.name().toLowerCase(Locale.ROOT);
    }

    public static <E extends Enum<E>> E byKey(Class<E> type, String key, E fallback) {
        if (key == null) {
            return fallback;
        }
        for (E e : type.getEnumConstants()) {
            if (keyOf(e).equals(key.toLowerCase(Locale.ROOT))) {
                return e;
            }
        }
        return fallback;
    }

    private static <E> E pick(E[] values, int index, E fallback) {
        return index >= 0 && index < values.length ? values[index] : fallback;
    }

    @Override
    public boolean equals(Object o) {
        if (!(o instanceof RunSettings other)) {
            return false;
        }
        return save(new CompoundTag()).equals(other.save(new CompoundTag()));
    }

    @Override
    public int hashCode() {
        return save(new CompoundTag()).hashCode();
    }
}
