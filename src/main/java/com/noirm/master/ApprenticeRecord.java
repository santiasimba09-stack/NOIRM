package com.noirm.master;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.StringTag;
import net.minecraft.nbt.Tag;

import java.util.LinkedHashSet;
import java.util.Set;

/**
 * Where a player stands with one canon master (part of {@link MasterProgress}, saved with {@code ShinobiData};
 * server-only, the screen and the Handbook get it as text): the bond, the arcs done, the arc and step in progress,
 * the grudge, graduation, and the master's homework. Days are in-game days ({@link Apprentices#day}).
 */
public final class ApprenticeRecord {
    public float bond;
    public final Set<String> arcsDone = new LinkedHashSet<>();
    /** The arc in progress ("" = none yet), its step index and the progress on a counted step. */
    public String arc = "";
    public int step;
    public float progress;
    /** The day the current step started (for wait steps). */
    public long stepDay;
    /** No lessons or spars before this day (they were killed by this player). */
    public long grudgeUntil = -1;
    public boolean graduated;
    public long lastGiftDay = -1;
    public long lastTalkDay = -1;
    /** The master already remarked on the clones helping with this step. */
    public boolean cloneRemark;
    /** The master's eye: homework set after a spar ("" = none): its kind, target and progress, and its deadline. */
    public String homework = "";
    public int homeworkTarget;
    public int homeworkDone;
    public long homeworkUntil;
    /** The bell test: attempts that failed (he gives more hints each time). */
    public int bellFails;
    /**
     * Free-form story flags for this master (wave "Jiraiya"): choices made ({@code choice} steps write their
     * {@code flag}), test acts, the novel's tones, the late arc's outcome. Kept for later waves to read.
     */
    public final java.util.Map<String, String> flags = new java.util.LinkedHashMap<>();

    public String flag(String key) {
        return flags.getOrDefault(key, "");
    }

    public int flagInt(String key) {
        try {
            return Integer.parseInt(flags.getOrDefault(key, "0"));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    public void setFlag(String key, Object value) {
        flags.put(key, String.valueOf(value));
    }

    public boolean hasHomework() {
        return !homework.isEmpty();
    }

    public void clearHomework() {
        homework = "";
        homeworkTarget = 0;
        homeworkDone = 0;
        homeworkUntil = 0;
    }

    public CompoundTag save() {
        CompoundTag tag = new CompoundTag();
        tag.putFloat("Bond", bond);
        ListTag done = new ListTag();
        arcsDone.forEach(a -> done.add(StringTag.valueOf(a)));
        tag.put("ArcsDone", done);
        tag.putString("Arc", arc);
        tag.putInt("Step", step);
        tag.putFloat("Progress", progress);
        tag.putLong("StepDay", stepDay);
        tag.putLong("GrudgeUntil", grudgeUntil);
        tag.putBoolean("Graduated", graduated);
        tag.putLong("LastGift", lastGiftDay);
        tag.putLong("LastTalk", lastTalkDay);
        tag.putBoolean("CloneRemark", cloneRemark);
        tag.putString("Homework", homework);
        tag.putInt("HomeworkTarget", homeworkTarget);
        tag.putInt("HomeworkDone", homeworkDone);
        tag.putLong("HomeworkUntil", homeworkUntil);
        tag.putInt("BellFails", bellFails);
        CompoundTag f = new CompoundTag();
        flags.forEach(f::putString);
        tag.put("Flags", f);
        return tag;
    }

    public static ApprenticeRecord load(CompoundTag tag) {
        ApprenticeRecord r = new ApprenticeRecord();
        r.bond = tag.getFloat("Bond");
        tag.getList("ArcsDone", Tag.TAG_STRING).forEach(t -> r.arcsDone.add(t.getAsString()));
        r.arc = tag.getString("Arc");
        r.step = tag.getInt("Step");
        r.progress = tag.getFloat("Progress");
        r.stepDay = tag.getLong("StepDay");
        r.grudgeUntil = tag.contains("GrudgeUntil") ? tag.getLong("GrudgeUntil") : -1;
        r.graduated = tag.getBoolean("Graduated");
        r.lastGiftDay = tag.contains("LastGift") ? tag.getLong("LastGift") : -1;
        r.lastTalkDay = tag.contains("LastTalk") ? tag.getLong("LastTalk") : -1;
        r.cloneRemark = tag.getBoolean("CloneRemark");
        r.homework = tag.getString("Homework");
        r.homeworkTarget = tag.getInt("HomeworkTarget");
        r.homeworkDone = tag.getInt("HomeworkDone");
        r.homeworkUntil = tag.getLong("HomeworkUntil");
        r.bellFails = tag.getInt("BellFails");
        CompoundTag f = tag.getCompound("Flags");
        for (String key : f.getAllKeys()) {
            r.flags.put(key, f.getString(key));
        }
        return r;
    }
}
