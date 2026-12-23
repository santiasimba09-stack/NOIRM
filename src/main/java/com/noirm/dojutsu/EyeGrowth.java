package com.noirm.dojutsu;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;

import java.util.Collection;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * How one player's Sharingan has grown (docs/WAVE_SHARINGAN.md): what was learned in its skill tree ({@link EyeSkill}), the moments that
 * brought each tomoe, the ledger of everything the eyes have seen, and the timing shock. Part of {@link EyeData}.
 */
public final class EyeGrowth {
    /** What can bring the second and the third tomoe once the XP is there. */
    public enum Moment {
        LOSS, PAYBACK, LAST_STAND, UNTOUCHED, SHIELD, EYE_TO_EYE;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }
    }

    /** One line of the ledger. {@code move}: a taijutsu move, not a jutsu; {@code day}: the world day it was first seen. */
    public static final class Seen {
        public final String id;
        public final boolean move;
        public final String from;
        public final long day;
        public int watches;
        public boolean copied;

        public Seen(String id, boolean move, String from, long day) {
            this.id = id;
            this.move = move;
            this.from = from;
            this.day = day;
        }
    }

    /** Ledger lines kept at most (moves and jutsu together); the mod has about 600 of both. */
    public static final int MAX_LEDGER = 1000;

    /** What the ranks of the old tree (Insight, Hypnosis, Body) became. */
    private static final EyeSkill[][] OLD_RANKS = {
            {EyeSkill.FAR_HANDS, EyeSkill.EARLY_WARNING, EyeSkill.QUICK_STUDY, EyeSkill.BLOOD_SECRETS},
            {EyeSkill.LONG_GAZE, EyeSkill.DEEP_GAZE, EyeSkill.SECOND_MIND, EyeSkill.NO_ESCAPE},
            {EyeSkill.LIGHT_FEET, EyeSkill.SHARP_TIMING, EyeSkill.TRUE_MIRROR, EyeSkill.SLOW_WORLD}};

    private final Set<EyeSkill> skills = EnumSet.noneOf(EyeSkill.class);
    private final Set<Moment> moments = EnumSet.noneOf(Moment.class);
    private final Map<String, Seen> ledger = new LinkedHashMap<>();
    /** The eye key has been pressed once: until then the eyes close by themselves and the card shows it. */
    private boolean knowsKey;
    private int shockTicks;
    private boolean resetUsed;
    /** Which of the four looks their genjutsu has ({@code GenjutsuLook}). */
    private int look;
    /** Who last beat you: their id, and a ninja's name ("" = nobody). */
    private String nemesis = "";
    private String nemesisName = "";
    /** The last world day each moment gave its early XP (a moment before the eyes were ready). */
    private final long[] earlyDay = new long[Moment.values().length];

    // The current fight. Not saved.
    int streak;
    boolean wasLow;
    long lastKindTick = Long.MIN_VALUE / 2;
    boolean askedForMoment;

    private int chapters;
    private long fireDay = Long.MIN_VALUE / 2;

    public EyeGrowth() {
        java.util.Arrays.fill(earlyDay, -1);
    }

    public boolean has(EyeSkill skill) {
        return skills.contains(skill);
    }

    public void learn(EyeSkill skill) {
        skills.add(skill);
    }

    public void forgetSkills() {
        skills.clear();
    }

    /** Everything learned, as bits ({@link EyeSkill#bit()}). */
    public long skillBits() {
        long bits = 0;
        for (EyeSkill skill : skills) {
            bits |= skill.bit();
        }
        return bits;
    }

    public int spent() {
        int sum = 0;
        for (EyeSkill skill : skills) {
            sum += skill.cost();
        }
        return sum;
    }

    public Set<Moment> moments() {
        return moments;
    }

    public int momentBits() {
        int bits = 0;
        for (Moment m : moments) {
            bits |= 1 << m.ordinal();
        }
        return bits;
    }

    public Collection<Seen> ledger() {
        return ledger.values();
    }

    public Seen seen(String id) {
        return ledger.get(id);
    }

    /** The ledger's line for {@code id}, written now if it is new (null if the ledger is full). */
    public Seen note(String id, boolean move, String from, long day) {
        Seen line = ledger.get(id);
        if (line == null && ledger.size() < MAX_LEDGER) {
            line = new Seen(id, move, from, day);
            ledger.put(id, line);
        }
        return line;
    }

    /** How many jutsu and moves the eyes have made their own. */
    public int copies() {
        return (int) ledger.values().stream().filter(s -> s.copied).count();
    }

    public boolean knowsKey() {
        return knowsKey;
    }

    public void setKnowsKey(boolean knows) {
        knowsKey = knows;
    }

    public int shockTicks() {
        return shockTicks;
    }

    public void setShockTicks(int ticks) {
        shockTicks = Math.max(0, ticks);
    }

    public boolean resetUsed() {
        return resetUsed;
    }

    public void setResetUsed(boolean used) {
        resetUsed = used;
    }

    public int look() {
        return look;
    }

    public void setLook(int look) {
        this.look = look;
    }

    public String nemesis() {
        return nemesis;
    }

    public String nemesisName() {
        return nemesisName;
    }

    public void setNemesis(String id, String name) {
        nemesis = id;
        nemesisName = name;
    }

    /** Whether {@code moment} may still give its early XP on world day {@code day}; marks it given. */
    boolean takeEarly(Moment moment, long day) {
        if (earlyDay[moment.ordinal()] == day) {
            return false;
        }
        earlyDay[moment.ordinal()] = day;
        return true;
    }

    /** Back to eyes that never opened (the ledger goes with them). */
    public void clear() {
        skills.clear();
        java.util.Arrays.fill(earlyDay, -1);
        moments.clear();
        ledger.clear();
        knowsKey = false;
        shockTicks = 0;
        resetUsed = false;
        look = 0;
        chapters = 0;
        fireDay = Long.MIN_VALUE / 2;
        nemesis = "";
        nemesisName = "";
        streak = 0;
        wasLow = false;
    }

    /** The chapters of the Naka tablet these eyes have read (bit per chapter, clanlife/NakaLore), and the day it last taught a jutsu. */
    public int chapters() {
        return chapters;
    }

    public boolean hasRead(int chapter) {
        return (chapters & 1 << chapter) != 0;
    }

    public void read(int chapter) {
        chapters |= 1 << chapter;
    }

    public long fireDay() {
        return fireDay;
    }

    public void setFireDay(long day) {
        fireDay = day;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        ListTag learned = new ListTag();
        for (EyeSkill skill : skills) {
            learned.add(net.minecraft.nbt.StringTag.valueOf(skill.key()));
        }
        tag.put("Skills", learned);
        tag.putInt("Moments", momentBits());
        tag.putBoolean("KnowsKey", knowsKey);
        tag.putInt("Shock", shockTicks);
        tag.putBoolean("ResetUsed", resetUsed);
        tag.putInt("Look", look);
        tag.putInt("Chapters", chapters);
        tag.putLong("FireDay", fireDay);
        tag.putString("Nemesis", nemesis);
        tag.putString("NemesisName", nemesisName);
        tag.putLongArray("Early", earlyDay.clone());
        ListTag lines = new ListTag();
        for (Seen s : ledger.values()) {
            CompoundTag line = new CompoundTag();
            line.putString("Id", s.id);
            line.putBoolean("Move", s.move);
            line.putString("From", s.from);
            line.putLong("Day", s.day);
            line.putInt("Watches", s.watches);
            line.putBoolean("Copied", s.copied);
            lines.add(line);
        }
        tag.put("Ledger", lines);
        return tag;
    }

    public void load(CompoundTag tag) {
        clear();
        for (Tag t : tag.getList("Skills", Tag.TAG_STRING)) {
            EyeSkill skill = EyeSkill.byKey(t.getAsString());
            if (skill != null) {
                skills.add(skill);
            }
        }
        int[] ranks = tag.getIntArray("Ranks"); // before 0.56.0: three branches of four ranks each
        for (int b = 0; b < OLD_RANKS.length && b < ranks.length; b++) {
            for (int r = 0; r < ranks[b] && r < OLD_RANKS[b].length; r++) {
                skills.add(OLD_RANKS[b][r]);
            }
        }
        int bits = tag.getInt("Moments");
        for (Moment m : Moment.values()) {
            if ((bits & 1 << m.ordinal()) != 0) {
                moments.add(m);
            }
        }
        knowsKey = tag.getBoolean("KnowsKey");
        shockTicks = Math.max(0, tag.getInt("Shock"));
        resetUsed = tag.getBoolean("ResetUsed");
        look = tag.getInt("Look");
        chapters = tag.getInt("Chapters");
        fireDay = tag.contains("FireDay") ? tag.getLong("FireDay") : Long.MIN_VALUE / 2;
        nemesis = tag.getString("Nemesis");
        nemesisName = tag.getString("NemesisName");
        long[] early = tag.getLongArray("Early");
        System.arraycopy(early, 0, earlyDay, 0, Math.min(early.length, earlyDay.length));
        for (Tag t : tag.getList("Ledger", Tag.TAG_COMPOUND)) {
            CompoundTag line = (CompoundTag) t;
            Seen s = note(line.getString("Id"), line.getBoolean("Move"), line.getString("From"), line.getLong("Day"));
            if (s != null) {
                s.watches = line.getInt("Watches");
                s.copied = line.getBoolean("Copied");
            }
        }
    }
}
