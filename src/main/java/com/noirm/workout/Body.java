package com.noirm.workout;

import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.training.Skills;
import com.noirm.training.TrainingSystem;
import com.noirm.workout.Exercise.Part;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

/**
 * A body that trains (docs/WAVE_TRAINING.md): its four parts with a level, tiredness, soreness and strains each, the gains that wait for food and for sleep,
 * being in shape, the streak, records, hard hands and what was eaten ahead. In ShinobiData as "Body"; the server owns it, the owner's screen gets a copy.
 */
public final class Body {
    /** A body weighs this many kilos. */
    public static final float WEIGHT = 70f;
    /** What a part's level shows on the body, a step each (client/BodyShape). */
    public static final float[] SHOWS = {20f, 34f, 54f, 85f, 140f};
    /** Points of strength where it stops until you do something great (a walls' feat: {@link Walls}). */
    public static final int[] WALLS = {50, 100, 200, 400, 800};
    /** Food eaten ahead, in hunger points; the Akimichi hold more. */
    public static final float STORE = 60f, STORE_AKIMICHI = 200f;
    public static final long DAY = 24000L;

    private static final int N = Part.values().length;
    final float[] level = {10f, 10f, 10f, 10f}, xp = new float[N];
    final float[] tired = new float[N], sore = new float[N];
    final long[] strainUntil = new long[N];
    final Map<String, Float> food = new LinkedHashMap<>(), sleep = new LinkedHashMap<>();
    final Map<String, Float> records = new LinkedHashMap<>();
    /** Counters that outlive a day: total reps, metres swum, jumps over the plant... */
    final Map<String, Integer> counts = new LinkedHashMap<>();
    final Map<UUID, Integer> partners = new HashMap<>();
    /** Not kept: seconds in a hot spring, and sitting still there. */
    int soaking, sits;
    int streak, bestStreak, restDays, wallsBroken, wallsBrokenSpeed, wallsBrokenStamina;
    /** The day (game day) of the last training, and of the last night slept. */
    long lastDay = -1, lastSlept = -1;
    /** In shape: 0 to 1, a bonus of up to a tenth. */
    float shape;
    long warmUntil, pumpedUntil, soakedUntil, sweatUntil;
    /** Hands hardened on posts, 0 to 200; how sore the knuckles are now, 0 to 1. */
    float hands, knuckles;
    /** Throws into the middle, one after the other. */
    int throwRow;
    float stored;
    boolean grows = true, easy;
    String vow = "";
    int vowDone, vowGoal;
    long vowDay;
    /** Today's set, if one was chosen: push-ups, sit-ups, squats, metres run. */
    boolean daily;
    final int[] today = new int[4];
    long todayDay = -1;
    int dailyStreak;
    /** A master's programme they follow. */
    final Programme.Going programme = new Programme.Going();
    /** For the journal: what all of it came to at the end of each day, and how much work each day had; the newest last. */
    final List<Float> curve = new ArrayList<>(), worked = new ArrayList<>();
    float workToday;
    /** A meal that makes training worth more: by how much, until when. */
    float fuel;
    long fuelUntil;
    boolean dirty = true;
    // only while playing
    int foodBefore = 20;
    long newestDay = -1;
    net.minecraft.world.phys.Vec3 swumFrom;
    float perilWorth;
    long perilAt, perilLast = -100000, limitUntil;

    /** A player's body; on a client only its own player's is known (a copy). */
    public static Body of(Player player) {
        if (player.level().isClientSide()) {
            return GymPackets.MINE;
        }
        return ShinobiCapability.get(player).map(ShinobiData::body).orElse(null);
    }

    public void touch() {
        dirty = true;
    }

    // ------------------------------------------------------------ values

    public float level(Part part) {
        return level[part.ordinal()];
    }

    /** Level with the part toward the next one. */
    public float exact(Part part) {
        return level(part) + Mth.clamp(xp[part.ordinal()] / TrainingSystem.xpToNext(level(part)), 0f, 0.999f);
    }

    public Body setLevel(Part part, float to) {
        level[part.ordinal()] = Float.isFinite(to) ? Mth.clamp(to, 1f, ShinobiData.MAX_STAT) : 10f;
        dirty = true;
        return this;
    }

    public void setHands(float to) {
        hands = Mth.clamp(to, 0f, 200f);
        dirty = true;
    }

    /** Fresh as after three quiet days: nothing tired, sore, strained or bleeding. */
    public void rest() {
        java.util.Arrays.fill(tired, 0f);
        java.util.Arrays.fill(sore, 0f);
        java.util.Arrays.fill(strainUntil, 0L);
        knuckles = 0f;
        dirty = true;
    }

    public float tired(Part part) {
        return tired[part.ordinal()];
    }

    public void setTired(Part part, float to) {
        tired[part.ordinal()] = Mth.clamp(to, 0f, 1.2f);
        dirty = true;
    }

    public float sore(Part part) {
        return sore[part.ordinal()];
    }

    public boolean strained(Part part, long now) {
        return strainUntil[part.ordinal()] > now;
    }

    /** The whole body's tiredness, 0 to 1. */
    public float tired() {
        float sum = 0f;
        for (float t : tired) {
            sum += Math.min(1f, t);
        }
        return sum / N;
    }

    public float shape() {
        return shape;
    }

    public int streak() {
        return streak;
    }

    public float hands() {
        return hands;
    }

    public float stored() {
        return stored;
    }

    public boolean easy() {
        return easy;
    }

    public boolean grows() {
        return grows;
    }

    public Map<String, Float> records() {
        return java.util.Collections.unmodifiableMap(records);
    }

    public float record(String id) {
        return records.getOrDefault(id, 0f);
    }

    public int count(String id) {
        return counts.getOrDefault(id, 0);
    }

    public Programme.Going programme() {
        return programme;
    }

    /** All four parts and the way to the next step. */
    public float sum() {
        float sum = 0f;
        for (Part p : Part.values()) {
            sum += exact(p);
        }
        return sum;
    }

    public List<Float> curve() {
        return curve;
    }

    public List<Float> worked() {
        return worked;
    }

    public float workToday() {
        return workToday;
    }

    public String vow() {
        return vow;
    }

    public int vowDone() {
        return vowDone;
    }

    public int vowGoal() {
        return vowGoal;
    }

    public boolean daily() {
        return daily;
    }

    /** Today's part of the daily set: push-ups, sit-ups, squats, metres. */
    public int today(int slot, long day) {
        return todayDay == day ? today[slot] : 0;
    }

    /** A day is over: the journal's page of it. */
    void page() {
        curve.add(sum());
        worked.add(workToday);
        workToday = 0f;
        while (curve.size() > 60) {
            curve.remove(0);
        }
        while (worked.size() > 14) {
            worked.remove(0);
        }
    }

    public float waiting(boolean forSleep) {
        float sum = 0f;
        for (float f : (forSleep ? sleep : food).values()) {
            sum += f;
        }
        return sum;
    }

    /** Steps of muscle on a part (0 to 5), from what it has done. */
    public int grown(Part part) {
        int steps = 0;
        if (grows) {
            for (float at : SHOWS) {
                steps += level(part) >= at ? 1 : 0;
            }
        }
        return steps;
    }

    public boolean warm(long now) {
        return warmUntil > now;
    }

    public boolean pumped(long now) {
        return pumpedUntil > now;
    }

    public boolean soaked(long now) {
        return soakedUntil > now;
    }

    // ------------------------------------------------------------ change

    /** Warm water: everything aches less, and what is strained heals twice as fast meanwhile. */
    void eased(float much) {
        for (int i = 0; i < N; i++) {
            sore[i] = Math.max(0f, sore[i] - much);
            tired[i] = Math.max(0f, tired[i] - much);
            if (strainUntil[i] > 0) {
                strainUntil[i] -= 6000; // four rounds of it: a whole day
            }
        }
    }

    /** Experience for a part, on the same curve as every stat. */
    void addPart(Part part, float amount) {
        int i = part.ordinal();
        xp[i] += amount;
        while (xp[i] >= TrainingSystem.xpToNext(level[i]) && level[i] < ShinobiData.MAX_STAT) {
            xp[i] -= TrainingSystem.xpToNext(level[i]);
            level[i] = (float) Math.floor(level[i]) + 1f;
        }
        dirty = true;
    }

    /** A new best? Keeps it. */
    public boolean best(String id, float value) {
        if (value <= record(id)) {
            return false;
        }
        records.put(id, value);
        dirty = true;
        return true;
    }

    /** As {@link #best}, for times: the shorter the better. */
    public boolean fastest(String id, float seconds) {
        float old = record(id);
        if (old > 0f && seconds >= old) {
            return false;
        }
        records.put(id, seconds);
        dirty = true;
        return true;
    }

    public int add(String id, int amount) {
        dirty = true;
        return counts.merge(id, amount, Integer::sum);
    }

    /** A world from before 0.66.0: the body already did what its stats say. */
    public void seed(ShinobiData d) {
        float strength = d.skills().get(Skills.Skill.STRENGTH), stamina = d.skills().get(Skills.Skill.STAMINA);
        setLevel(Part.ARMS, strength).setLevel(Part.CORE, (strength + d.getDurability()) / 2f).setLevel(Part.LEGS, (strength + d.getSpeed()) / 2f).setLevel(Part.LUNGS, stamina);
        wallsBroken = Walls.passed(strength);
        wallsBrokenSpeed = Walls.passed(d.getSpeed());
        wallsBrokenStamina = Walls.passed(stamina);
        hands = Mth.clamp((d.getTaijutsu() - 10f) * 0.5f, 0f, 60f);
    }

    // ------------------------------------------------------------ what a body does (server and drawing)

    /** Blows weaker or stronger by the arms: a strain costs a fifth, soreness a little; strong arms add up to a fifth. */
    public static float arms(LivingEntity entity) {
        return entity instanceof Player player && !player.level().isClientSide() ? value(player, Part.ARMS, 0.0012f, 0.25f) : 1f;
    }

    public static float legs(LivingEntity entity) {
        return entity instanceof Player player && !player.level().isClientSide() ? value(player, Part.LEGS, 0.0012f, 0.25f) : 1f;
    }

    private static float value(Player player, Part part, float each, float most) {
        Body body = of(player);
        if (body == null) {
            return 1f;
        }
        float v = 1f + Mth.clamp((body.level(part) - 10f) * each, 0f, most);
        if (body.strained(part, player.level().getGameTime())) {
            v *= 0.8f;
        }
        v *= 1f - 0.06f * body.sore(part);
        if (body.limitUntil > player.level().getGameTime()) {
            v *= 1.35f; // beyond their limits, for a moment
        }
        return body.tired() > 0.92f ? v * 0.9f : v; // on their last legs
    }

    // ------------------------------------------------------------ saving

    public CompoundTag save() {
        CompoundTag t = new CompoundTag();
        for (Part p : Part.values()) {
            int i = p.ordinal();
            CompoundTag one = new CompoundTag();
            one.putFloat("level", level[i]);
            one.putFloat("xp", xp[i]);
            one.putFloat("tired", tired[i]);
            one.putFloat("sore", sore[i]);
            one.putLong("strain", strainUntil[i]);
            t.put(p.key(), one);
        }
        t.put("food", floats(food));
        t.put("sleep", floats(sleep));
        t.put("records", floats(records));
        CompoundTag c = new CompoundTag();
        counts.forEach(c::putInt);
        t.put("counts", c);
        t.putIntArray("streaks", new int[] {streak, bestStreak, restDays, dailyStreak});
        t.putIntArray("walls", new int[] {wallsBroken, wallsBrokenSpeed, wallsBrokenStamina});
        t.putLongArray("times", new long[] {lastDay, lastSlept, warmUntil, pumpedUntil, soakedUntil, sweatUntil, vowDay, todayDay});
        t.putFloat("shape", shape);
        t.putFloat("hands", hands);
        t.putFloat("knuckles", knuckles);
        t.putFloat("stored", stored);
        t.putFloat("fuel", fuel);
        t.putLong("fuelUntil", fuelUntil);
        t.putBoolean("grows", grows);
        t.putBoolean("easy", easy);
        t.putBoolean("daily", daily);
        t.putString("vow", vow);
        t.putIntArray("vowed", new int[] {vowDone, vowGoal});
        t.putIntArray("today", today);
        t.put("programme", programme.save());
        t.putIntArray("curve", curve.stream().mapToInt(f -> Math.round(f * 10f)).toArray());
        t.putIntArray("worked", worked.stream().mapToInt(Math::round).toArray());
        t.putFloat("workToday", workToday);
        return t;
    }

    public void load(CompoundTag t) {
        for (Part p : Part.values()) {
            int i = p.ordinal();
            CompoundTag one = t.getCompound(p.key());
            setLevel(p, one.contains("level") ? one.getFloat("level") : 10f);
            xp[i] = sane(one.getFloat("xp"));
            tired[i] = Mth.clamp(sane(one.getFloat("tired")), 0f, 1.2f);
            sore[i] = Mth.clamp(sane(one.getFloat("sore")), 0f, 1f);
            strainUntil[i] = one.getLong("strain");
        }
        floats(t.getCompound("food"), food);
        floats(t.getCompound("sleep"), sleep);
        floats(t.getCompound("records"), records);
        counts.clear();
        CompoundTag c = t.getCompound("counts");
        c.getAllKeys().forEach(k -> counts.put(k, c.getInt(k)));
        int[] s = padded(t.getIntArray("streaks"), 4), w = padded(t.getIntArray("walls"), 3), v = padded(t.getIntArray("vowed"), 2), d = padded(t.getIntArray("today"), 4);
        streak = s[0];
        bestStreak = s[1];
        restDays = s[2];
        dailyStreak = s[3];
        wallsBroken = w[0];
        wallsBrokenSpeed = w[1];
        wallsBrokenStamina = w[2];
        vowDone = v[0];
        vowGoal = v[1];
        System.arraycopy(d, 0, today, 0, 4);
        long[] times = java.util.Arrays.copyOf(t.contains("times", Tag.TAG_LONG_ARRAY) ? t.getLongArray("times") : new long[] {-1, -1}, 8);
        lastDay = times[0];
        lastSlept = times[1];
        warmUntil = times[2];
        pumpedUntil = times[3];
        soakedUntil = times[4];
        sweatUntil = times[5];
        vowDay = times[6];
        todayDay = times[7];
        shape = Mth.clamp(sane(t.getFloat("shape")), 0f, 1f);
        hands = Mth.clamp(sane(t.getFloat("hands")), 0f, 200f);
        knuckles = Mth.clamp(sane(t.getFloat("knuckles")), 0f, 1f);
        stored = Math.max(0f, sane(t.getFloat("stored")));
        grows = !t.contains("grows") || t.getBoolean("grows");
        fuel = Mth.clamp(sane(t.getFloat("fuel")), 0f, 1f);
        fuelUntil = t.getLong("fuelUntil");
        easy = t.getBoolean("easy");
        daily = t.getBoolean("daily");
        vow = t.getString("vow");
        programme.load(t.getCompound("programme"));
        curve.clear();
        for (int f : t.getIntArray("curve")) {
            curve.add(f / 10f);
        }
        worked.clear();
        for (int f : t.getIntArray("worked")) {
            worked.add((float) f);
        }
        workToday = Math.max(0f, sane(t.getFloat("workToday")));
        dirty = true;
    }

    private static float sane(float f) {
        return Float.isFinite(f) ? f : 0f;
    }

    private static int[] padded(int[] a, int n) {
        return java.util.Arrays.copyOf(a, n);
    }

    private static CompoundTag floats(Map<String, Float> from) {
        CompoundTag t = new CompoundTag();
        from.forEach(t::putFloat);
        return t;
    }

    private static void floats(CompoundTag t, Map<String, Float> into) {
        into.clear();
        t.getAllKeys().forEach(k -> into.put(k, sane(t.getFloat(k))));
    }
}
