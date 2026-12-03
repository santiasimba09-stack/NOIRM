package com.noirm.master;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Set;

/**
 * A player's standing with the masters (part of {@code ShinobiData}): whose tests they passed,
 * which lessons they learned ({@code "<master>/<lesson>"}), and the styles masters granted them.
 */
public final class MasterProgress {
    private final Set<String> passed = new LinkedHashSet<>();
    private final Set<String> lessons = new LinkedHashSet<>();
    private final Set<String> styles = new LinkedHashSet<>();
    /** The canon masters' apprenticeships, by master id ({@link ApprenticeRecord}). */
    private final java.util.Map<String, ApprenticeRecord> apprentices = new java.util.LinkedHashMap<>();
    /** Lesson trials (wave "feel"), by {@code "<master>/<lesson>"}: started ones, in progress or passed. */
    private final java.util.Map<String, LessonTrials.State> trials = new java.util.LinkedHashMap<>();
    /** Titles earned by graduating ("Disciple of ..."), as lang keys. */
    private final Set<String> titles = new LinkedHashSet<>();

    /** This player's record with {@code master} (made on first use). */
    public ApprenticeRecord apprentice(String master) {
        return apprentices.computeIfAbsent(master, k -> new ApprenticeRecord());
    }

    /** The record if there is one (null otherwise; nothing is made). */
    public ApprenticeRecord apprenticeIfAny(String master) {
        return apprentices.get(master);
    }

    public java.util.Map<String, ApprenticeRecord> apprentices() {
        return Collections.unmodifiableMap(apprentices);
    }

    /** The trial state for a lesson, or null if its trial hasn't been started. */
    public LessonTrials.State trial(String master, String lesson) {
        return trials.get(master + "/" + lesson);
    }

    public LessonTrials.State startTrial(String master, String lesson) {
        return trials.computeIfAbsent(master + "/" + lesson, k -> new LessonTrials.State());
    }

    public java.util.Map<String, LessonTrials.State> trials() {
        return Collections.unmodifiableMap(trials);
    }

    public Set<String> titles() {
        return Collections.unmodifiableSet(titles);
    }

    public boolean addTitle(String key) {
        return titles.add(key);
    }

    public boolean passed(String master) {
        return passed.contains(master);
    }

    public boolean pass(String master) {
        return passed.add(master);
    }

    public boolean learned(String master, String lesson) {
        return lessons.contains(master + "/" + lesson);
    }

    public void learn(String master, String lesson) {
        lessons.add(master + "/" + lesson);
    }

    /** A style a master lets you use regardless of its taijutsu requirement. */
    public boolean hasStyle(String style) {
        return styles.contains(style);
    }

    public boolean grantStyle(String style) {
        return styles.add(style);
    }

    public Set<String> passedTests() {
        return Collections.unmodifiableSet(passed);
    }

    public void clear() {
        passed.clear();
        lessons.clear();
        styles.clear();
        apprentices.clear();
        trials.clear();
        titles.clear();
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.put("Passed", list(passed));
        tag.put("Lessons", list(lessons));
        tag.put("Styles", list(styles));
        CompoundTag app = new CompoundTag();
        apprentices.forEach((k, v) -> app.put(k, v.save()));
        tag.put("Apprentices", app);
        tag.put("Titles", list(titles));
        CompoundTag tr = new CompoundTag();
        trials.forEach((k, v) -> tr.put(k, v.save()));
        tag.put("Trials", tr);
        return tag;
    }

    public void load(CompoundTag tag) {
        clear();
        read(tag.getList("Passed", Tag.TAG_STRING), passed);
        read(tag.getList("Lessons", Tag.TAG_STRING), lessons);
        read(tag.getList("Styles", Tag.TAG_STRING), styles);
        CompoundTag app = tag.getCompound("Apprentices");
        for (String key : app.getAllKeys()) {
            apprentices.put(key, ApprenticeRecord.load(app.getCompound(key)));
        }
        read(tag.getList("Titles", Tag.TAG_STRING), titles);
        CompoundTag tr = tag.getCompound("Trials");
        for (String key : tr.getAllKeys()) {
            trials.put(key, LessonTrials.State.load(tr.getCompound(key)));
        }
    }

    private static ListTag list(Set<String> values) {
        ListTag list = new ListTag();
        values.forEach(v -> list.add(StringTag.valueOf(v)));
        return list;
    }

    private static void read(ListTag list, Set<String> into) {
        list.forEach(t -> into.add(t.getAsString()));
    }
}
