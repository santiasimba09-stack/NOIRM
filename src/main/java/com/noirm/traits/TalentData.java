package com.noirm.traits;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

/**
 * A player's personal talents (part of {@code ShinobiData}, saved as "Talents") and the
 * bookkeeping for perks that change a maximum (applied once, so they can be taken back).
 *
 * <p>{@link #version}: 0 = a character made before talents existed. On their next login they roll
 * talents once and get their clan's perks ({@code PerkEvents.migrate}).
 *
 * <p>Gifts and flaws (docs/WAVE_UNIQUE_RUNS.md, wave 3): some gifts are <b>hidden</b> (they work; the player doesn't
 * know them yet) and a late bloomer's gift <b>sleeps</b> (no effect until it wakes). {@link #set} reads the marks a
 * born roll puts on ids ({@code ?id}, {@code ~id}). Days are counted from {@link #bornDay}, the world day the
 * character first lived; cure progress and Photographic Memory's watch counts are kept here too.
 */
public final class TalentData {
    /** The current version of talents and clan perks. */
    public static final int CURRENT = 1;

    private final List<String> talents = new ArrayList<>();
    private final Set<String> hidden = new LinkedHashSet<>();
    private final Set<String> sleeping = new LinkedHashSet<>();
    /** {@link #bornDay} before the character's first day (a born day may be below 0 once days have been passed by command). */
    public static final long UNBORN = Long.MIN_VALUE;
    /** The world day this character first lived ({@link #UNBORN}: not yet). */
    private long bornDay = UNBORN;
    /** Training points gained against each curable flaw. */
    private final Map<String, Integer> cure = new TreeMap<>();
    /** Photographic Memory: jutsu id → times watched. */
    private final Map<String, Integer> watched = new TreeMap<>();
    /** Whether the weak start's dream came. */
    private boolean dreamt;
    /** Wave 5 (trait growth): each gift's tier above I (absent = I). */
    private final Map<String, Integer> tiers = new TreeMap<>();
    /** Growth points each gift has gathered toward its tiers. */
    private final Map<String, Integer> growth = new TreeMap<>();
    /** Gifts gained in life (combinations, flaws overcome, given by command): not born, so heirs never inherit them. */
    private final Set<String> earned = new LinkedHashSet<>();
    /** Night-born and Sun-born: the regen factor right now (not saved; set every second by {@code Gifts}). */
    private float timeFactor = 1f;
    private int version;
    /** Max stamina currently added by perks (so a change replaces it, never stacks). */
    private float appliedStamina;
    /** Whether the Inuzuka hound was handed out. */
    private boolean houndGiven;
    /** Bumped on every change: cached perk totals are rebuilt. */
    private int changes;

    // the cached totals (not saved)
    private EnumMap<Perk, Float> cache;
    private long cacheKey = Long.MIN_VALUE;

    public List<String> talents() {
        return Collections.unmodifiableList(talents);
    }

    public boolean has(String id) {
        return talents.contains(id);
    }

    /** The talents that work right now (sleeping ones don't). */
    public List<String> active() {
        if (sleeping.isEmpty()) {
            return talents();
        }
        return talents.stream().filter(t -> !sleeping.contains(t)).toList();
    }

    public boolean isHidden(String id) {
        return hidden.contains(id) || sleeping.contains(id);
    }

    public boolean isSleeping(String id) {
        return sleeping.contains(id);
    }

    public Set<String> hidden() {
        return Collections.unmodifiableSet(hidden);
    }

    public Set<String> sleeping() {
        return Collections.unmodifiableSet(sleeping);
    }

    /** Sets the talents; ids may carry a born roll's marks ({@code ?id} hidden, {@code ~id} sleeping). */
    public void set(List<String> ids) {
        talents.clear();
        hidden.clear();
        sleeping.clear();
        cure.clear();
        tiers.clear();
        growth.clear();
        earned.clear();
        for (String raw : ids) {
            String id = Talents.bare(raw);
            if (talents.contains(id)) {
                continue;
            }
            talents.add(id);
            if (Talents.isSleeping(raw)) {
                sleeping.add(id);
            } else if (Talents.isHidden(raw)) {
                hidden.add(id);
            }
        }
        changes++;
    }

    /** The talents with their marks, as a born roll writes them. */
    public List<String> marked() {
        return talents.stream().map(t -> sleeping.contains(t) ? Talents.SLEEPING + t : hidden.contains(t) ? Talents.HIDDEN + t : t).toList();
    }

    /** As {@link #marked}, with each known gift's tier ({@code id#3}) for names on screens and in chat (wave 5). */
    public List<String> markedTiered() {
        return talents.stream().map(t -> sleeping.contains(t) ? Talents.SLEEPING + t : hidden.contains(t) ? Talents.HIDDEN + t
                : Talents.withTier(t, tier(t))).toList();
    }

    public boolean add(String id) {
        if (talents.contains(id)) {
            return false;
        }
        talents.add(id);
        changes++;
        return true;
    }

    /** Adds a gift that starts hidden or sleeping. */
    public boolean add(String id, boolean hide, boolean sleep) {
        if (!add(id)) {
            return false;
        }
        if (sleep) {
            sleeping.add(id);
        } else if (hide) {
            hidden.add(id);
        }
        return true;
    }

    public boolean remove(String id) {
        boolean removed = talents.remove(id);
        if (removed) {
            hidden.remove(id);
            sleeping.remove(id);
            cure.remove(id);
            tiers.remove(id);
            growth.remove(id);
            earned.remove(id);
            changes++;
        }
        return removed;
    }

    // ---------------------------------------------------------------- tiers (wave 5)

    /** A gift's tier, 1 (I) to 5 (V, legendary). */
    public int tier(String id) {
        return tiers.getOrDefault(id, 1);
    }

    public void setTier(String id, int tier) {
        int t = Math.max(1, Math.min(5, tier));
        Integer before = t <= 1 ? tiers.remove(id) : tiers.put(id, t);
        if (before == null ? t > 1 : before != t) {
            changes++;
        }
    }

    public int growth(String id) {
        return growth.getOrDefault(id, 0);
    }

    public void setGrowth(String id, int points) {
        if (points <= 0) {
            growth.remove(id);
        } else {
            growth.put(id, points);
        }
    }

    public boolean isEarned(String id) {
        return earned.contains(id);
    }

    public Set<String> earned() {
        return Collections.unmodifiableSet(earned);
    }

    /** Adds a gift won in life (a combination, a flaw overcome). */
    public boolean addEarned(String id) {
        if (!add(id)) {
            return false;
        }
        earned.add(id);
        return true;
    }

    /** The working gifts with their tiers ({@code id#3}), for summing perks. */
    public List<String> tiered() {
        List<String> out = new ArrayList<>();
        for (String id : active()) {
            out.add(Talents.withTier(id, tier(id)));
        }
        return out;
    }

    /** The player learns a hidden gift (a sleeping one stays asleep). Returns whether it was hidden. */
    public boolean reveal(String id) {
        boolean was = hidden.remove(id);
        if (was) {
            changes++;
        }
        return was;
    }

    /** A sleeping gift wakes (and is known). Returns whether it slept. */
    public boolean wake(String id) {
        boolean was = sleeping.remove(id);
        hidden.remove(id);
        if (was) {
            changes++;
        }
        return was;
    }

    public long bornDay() {
        return bornDay;
    }

    public void setBornDay(long day) {
        bornDay = day;
    }

    public int cureProgress(String id) {
        return cure.getOrDefault(id, 0);
    }

    public void setCureProgress(String id, int points) {
        if (points <= 0) {
            cure.remove(id);
        } else {
            cure.put(id, points);
        }
    }

    /** Photographic Memory: one more watch of {@code jutsu}; returns the count now. */
    public int watch(String jutsu) {
        return watched.merge(jutsu, 1, Integer::sum);
    }

    public int watched(String jutsu) {
        return watched.getOrDefault(jutsu, 0);
    }

    public void forgetWatched(String jutsu) {
        watched.remove(jutsu);
    }

    public boolean dreamt() {
        return dreamt;
    }

    public void setDreamt(boolean dreamt) {
        this.dreamt = dreamt;
    }

    public float timeFactor() {
        return timeFactor;
    }

    public void setTimeFactor(float factor) {
        timeFactor = factor;
    }

    public int version() {
        return version;
    }

    public void setVersion(int version) {
        this.version = version;
    }

    public float appliedStamina() {
        return appliedStamina;
    }

    public void setAppliedStamina(float value) {
        appliedStamina = value;
    }

    public boolean houndGiven() {
        return houndGiven;
    }

    public void setHoundGiven(boolean given) {
        houndGiven = given;
    }

    int changes() {
        return changes;
    }

    EnumMap<Perk, Float> cached(long key) {
        return key == cacheKey ? cache : null;
    }

    void cache(long key, EnumMap<Perk, Float> totals) {
        cacheKey = key;
        cache = totals;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        ListTag list = new ListTag();
        talents.forEach(t -> list.add(StringTag.valueOf(t)));
        tag.put("List", list);
        tag.putInt("Version", version);
        tag.putFloat("AppliedStamina", appliedStamina);
        tag.putBoolean("Hound", houndGiven);
        tag.put("Hidden", strings(hidden));
        tag.put("Sleeping", strings(sleeping));
        tag.putLong("BornDay", bornDay);
        CompoundTag c = new CompoundTag();
        cure.forEach(c::putInt);
        tag.put("Cure", c);
        CompoundTag w = new CompoundTag();
        watched.forEach(w::putInt);
        tag.put("Watched", w);
        tag.putBoolean("Dreamt", dreamt);
        CompoundTag tg = new CompoundTag();
        tiers.forEach(tg::putInt);
        tag.put("Tiers", tg);
        CompoundTag gr = new CompoundTag();
        growth.forEach(gr::putInt);
        tag.put("Growth", gr);
        tag.put("Earned", strings(earned));
        return tag;
    }

    public void load(CompoundTag tag) {
        talents.clear();
        for (Tag t : tag.getList("List", Tag.TAG_STRING)) {
            talents.add(t.getAsString());
        }
        version = tag.getInt("Version");
        appliedStamina = tag.getFloat("AppliedStamina");
        houndGiven = tag.getBoolean("Hound");
        hidden.clear();
        sleeping.clear();
        for (Tag t : tag.getList("Hidden", Tag.TAG_STRING)) {
            if (talents.contains(t.getAsString())) {
                hidden.add(t.getAsString());
            }
        }
        for (Tag t : tag.getList("Sleeping", Tag.TAG_STRING)) {
            if (talents.contains(t.getAsString())) {
                sleeping.add(t.getAsString());
            }
        }
        bornDay = tag.contains("BornDay") ? tag.getLong("BornDay") : UNBORN;
        cure.clear();
        CompoundTag c = tag.getCompound("Cure");
        c.getAllKeys().forEach(k -> cure.put(k, c.getInt(k)));
        watched.clear();
        CompoundTag w = tag.getCompound("Watched");
        w.getAllKeys().forEach(k -> watched.put(k, w.getInt(k)));
        dreamt = tag.getBoolean("Dreamt");
        tiers.clear();
        CompoundTag tg = tag.getCompound("Tiers");
        tg.getAllKeys().forEach(k -> {
            if (talents.contains(k) && tg.getInt(k) > 1) {
                tiers.put(k, Math.min(5, tg.getInt(k)));
            }
        });
        growth.clear();
        CompoundTag gr = tag.getCompound("Growth");
        gr.getAllKeys().forEach(k -> growth.put(k, gr.getInt(k)));
        earned.clear();
        for (Tag t : tag.getList("Earned", Tag.TAG_STRING)) {
            if (talents.contains(t.getAsString())) {
                earned.add(t.getAsString());
            }
        }
        changes++;
    }

    private static ListTag strings(Set<String> set) {
        ListTag list = new ListTag();
        set.forEach(s -> list.add(StringTag.valueOf(s)));
        return list;
    }
}
