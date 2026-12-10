package com.noirm.mind;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;

/**
 * What the mindscape remembers about a player (docs/WAVE_SCIENCE.md, S2), server side only and kept through death
 * (Forge's persisted player NBT, under {@value #KEY}): the trials won, the day a failed trial may be tried again, the
 * gifts the trials leave behind (a beast that trusts you one tail more, a Kāma that grows slower, cells you hold better,
 * a Mark that lost its voice, a dark self accepted), the seconds you've endured genjutsu anywhere, and the master's seal.
 */
public final class MindData {
    public static final String KEY = "noirm_mindscape";
    /** Genjutsu endured: this much resistance per {@link #ENDURE_STEP} seconds caught … */
    public static final float ENDURE_RESIST = 0.05f;
    public static final int ENDURE_STEP = 600;
    /** … up to this much from enduring alone. */
    public static final float ENDURE_CAP = 0.25f;
    /** The flooded hall won: more resistance; the dark self accepted: more again. All of it together at most {@link #RESIST_CAP}. */
    public static final float HALL_RESIST = 0.05f, ACCEPT_RESIST = 0.10f, RESIST_CAP = 0.35f;

    private MindData() {}

    /** The player's mind compound (created and attached if missing; changes to it are saved). */
    public static CompoundTag root(Player player) {
        CompoundTag forge = player.getPersistentData();
        if (!forge.contains(Player.PERSISTED_NBT_TAG, Tag.TAG_COMPOUND)) {
            forge.put(Player.PERSISTED_NBT_TAG, new CompoundTag());
        }
        CompoundTag persisted = forge.getCompound(Player.PERSISTED_NBT_TAG);
        if (!persisted.contains(KEY, Tag.TAG_COMPOUND)) {
            persisted.put(KEY, new CompoundTag());
        }
        return persisted.getCompound(KEY);
    }

    private static CompoundTag sub(Player player, String key) {
        CompoundTag root = root(player);
        if (!root.contains(key, Tag.TAG_COMPOUND)) {
            root.put(key, new CompoundTag());
        }
        return root.getCompound(key);
    }

    // ---------------------------------------------------------------- trials

    public static boolean won(Player player, Trial trial) {
        return sub(player, "Won").getBoolean(trial.id());
    }

    public static void setWon(Player player, Trial trial, boolean won) {
        if (won) {
            sub(player, "Won").putBoolean(trial.id(), true);
        } else {
            sub(player, "Won").remove(trial.id());
        }
    }

    /** How many times {@code trial} was won (the fear can be faced again for another chance). */
    public static int wins(Player player, Trial trial) {
        return sub(player, "Wins").getInt(trial.id());
    }

    public static void addWin(Player player, Trial trial) {
        CompoundTag t = sub(player, "Wins");
        t.putInt(trial.id(), t.getInt(trial.id()) + 1);
    }

    /** The day {@code trial} was last failed (or last faced, for the fear's daily retry), or -1. */
    public static long lastDay(Player player, Trial trial) {
        CompoundTag t = sub(player, "Day");
        return t.contains(trial.id()) ? t.getLong(trial.id()) : -1L;
    }

    public static void setLastDay(Player player, Trial trial, long day) {
        if (day < 0) {
            sub(player, "Day").remove(trial.id());
        } else {
            sub(player, "Day").putLong(trial.id(), day);
        }
    }

    // ---------------------------------------------------------------- gifts and flags

    public static boolean flag(Player player, String key) {
        return root(player).getBoolean(key);
    }

    public static void setFlag(Player player, String key, boolean on) {
        if (on) {
            root(player).putBoolean(key, true);
        } else {
            root(player).remove(key);
        }
    }

    /** The dark self accepted (the end of the chain). */
    public static final String ACCEPTED = "Accepted";
    /** The beast's tug-of-war won: one more tail held safely. */
    public static final String BEAST_CONTROL = "BeastControl";
    /** Kāma's pull resisted: it grows slower. */
    public static final String KAMA_RESOLVE = "KamaResolve";
    /** Orochimaru's shard beaten: the Mark's takeovers come half as often. */
    public static final String CURSE_QUIET = "CurseQuiet";
    /** The takeover held back: the cells spread slower. */
    public static final String CELLS_HOLD = "CellsHold";
    /** The master's seal on your mind's door: a short meditation anywhere opens it. */
    public static final String SEAL = "Seal";

    public static int count(Player player, String key) {
        return root(player).getInt(key);
    }

    public static void add(Player player, String key, int n) {
        CompoundTag root = root(player);
        root.putInt(key, root.getInt(key) + n);
    }

    // ---------------------------------------------------------------- genjutsu endurance (everywhere)

    /** Seconds spent caught in a genjutsu, anywhere (each one trains resistance). */
    public static int endured(Player player) {
        return root(player).getInt("Endured");
    }

    public static void setEndured(Player player, int seconds) {
        root(player).putInt("Endured", Math.max(0, seconds));
    }

    /** The genjutsu resistance the mind has earned: enduring, the flooded hall, the dark self (0..{@link #RESIST_CAP}). */
    public static float genjutsuResist(Player player) {
        float endured = Math.min(ENDURE_CAP, endured(player) / (float) ENDURE_STEP * ENDURE_RESIST);
        float hall = won(player, Trial.HALL) ? HALL_RESIST : 0f;
        float accepted = flag(player, ACCEPTED) ? ACCEPT_RESIST : 0f;
        return Mth.clamp(endured + hall + accepted, 0f, RESIST_CAP);
    }

    /** Forgets everything (the command's reset). */
    public static void clear(Player player) {
        CompoundTag forge = player.getPersistentData();
        if (forge.contains(Player.PERSISTED_NBT_TAG, Tag.TAG_COMPOUND)) {
            forge.getCompound(Player.PERSISTED_NBT_TAG).remove(KEY);
        }
    }
}
