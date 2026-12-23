package com.noirm.heart;

import java.util.ArrayList;
import java.util.List;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;

/** What a heart carries (docs/WAVE_BOTH_EYES.md): hatred and love, side by side, and which way it went. Part of the eyes' data. */
public final class HeartData {
    /** OPEN: anything may happen. DARK: gave in to the hatred. BACK: walking out of it. RETURNED: came back, and can't fall again. */
    public enum Path { OPEN, DARK, BACK, RETURNED }

    /** Something that moved it. */
    public record Deed(String why, boolean hateful, long day) {}

    public static final float MAX = 100f;
    static final int DEEDS = 6;

    private float hate, love;
    private Path path = Path.OPEN;
    private long askedDay = -100;
    private int saved, spared;
    private float todayWarm;
    private long warmDay = -1;
    private final List<Deed> deeds = new ArrayList<>();
    /** Not saved: a loved one is in danger, until this game time; and when it may happen again. */
    long surgeUntil, nextSurge;

    public float hate() {
        return hate;
    }

    public float love() {
        return love;
    }

    public void setHate(float value) {
        hate = Mth.clamp(value, 0f, MAX);
    }

    public void setLove(float value) {
        love = Mth.clamp(value, 0f, MAX);
    }

    public Path path() {
        return path;
    }

    public void setPath(Path path) {
        this.path = path;
        if (path == Path.BACK) {
            saved = 0;
            spared = 0;
        }
    }

    public boolean isDark() {
        return path == Path.DARK || path == Path.BACK;
    }

    long askedDay() {
        return askedDay;
    }

    void setAskedDay(long day) {
        askedDay = day;
    }

    public int saved() {
        return saved;
    }

    public int spared() {
        return spared;
    }

    void addSaved() {
        saved++;
    }

    void addSpared() {
        spared++;
    }

    /** How much of today's quiet warmth (time with friends, meals) is still to be had; takes {@code amount} of it. */
    float warmth(long day, float amount, float most) {
        if (day != warmDay) {
            warmDay = day;
            todayWarm = 0;
        }
        float take = Math.min(amount, Math.max(0, most - todayWarm));
        todayWarm += take;
        return take;
    }

    public List<Deed> deeds() {
        return List.copyOf(deeds);
    }

    void deed(String why, boolean hateful, long day) {
        deeds.removeIf(d -> d.why().equals(why) && d.day() == day);
        deeds.add(0, new Deed(why, hateful, day));
        while (deeds.size() > DEEDS) {
            deeds.remove(deeds.size() - 1);
        }
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putFloat("Hate", hate);
        tag.putFloat("Love", love);
        tag.putString("Path", path.name());
        tag.putLong("Asked", askedDay);
        tag.putInt("Saved", saved);
        tag.putInt("Spared", spared);
        tag.putFloat("Warm", todayWarm);
        tag.putLong("WarmDay", warmDay);
        ListTag list = new ListTag();
        for (Deed d : deeds) {
            CompoundTag t = new CompoundTag();
            t.putString("Why", d.why());
            t.putBoolean("Hateful", d.hateful());
            t.putLong("Day", d.day());
            list.add(t);
        }
        tag.put("Deeds", list);
        return tag;
    }

    public void load(CompoundTag tag) {
        setHate(tag.getFloat("Hate"));
        setLove(tag.getFloat("Love"));
        path = Path.OPEN;
        for (Path p : Path.values()) {
            path = p.name().equals(tag.getString("Path")) ? p : path;
        }
        askedDay = tag.contains("Asked") ? tag.getLong("Asked") : -100;
        saved = tag.getInt("Saved");
        spared = tag.getInt("Spared");
        todayWarm = tag.getFloat("Warm");
        warmDay = tag.contains("WarmDay") ? tag.getLong("WarmDay") : -1;
        deeds.clear();
        for (Tag t : tag.getList("Deeds", Tag.TAG_COMPOUND)) {
            CompoundTag d = (CompoundTag) t;
            deeds.add(new Deed(d.getString("Why"), d.getBoolean("Hateful"), d.getLong("Day")));
        }
    }
}
