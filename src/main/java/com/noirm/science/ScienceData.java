package com.noirm.science;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.entity.player.Player;

/**
 * What science remembers about a player, server side only and kept through death (Forge's persisted player NBT, under
 * {@value #KEY}): the simulator's records ({@link SimRecords}), the last time they trained with tech
 * ({@link TechViews}), their best scores at the machines, their sim wins and losses, and where to send them back from
 * an inner world ({@link InnerWorlds}).
 */
public final class ScienceData {
    public static final String KEY = "noirm_science";

    private ScienceData() {}

    /** The player's science compound (created and attached if missing; changes to it are saved). */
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

    /** A sub-compound of {@link #root} (created and attached if missing). */
    public static CompoundTag sub(Player player, String key) {
        CompoundTag root = root(player);
        if (!root.contains(key, Tag.TAG_COMPOUND)) {
            root.put(key, new CompoundTag());
        }
        return root.getCompound(key);
    }

    // ---------------------------------------------------------------- tech training (TechViews)

    /** The game time of the last tech training, or {@link Long#MIN_VALUE} / 2 if never. */
    public static long lastTech(Player player) {
        CompoundTag root = root(player);
        return root.contains("LastTech") ? root.getLong("LastTech") : Long.MIN_VALUE / 2;
    }

    /** {@code player} just trained with tech (a sim fight, a drug, a machine, a gauge reading). */
    public static void usedTech(Player player, String what) {
        CompoundTag root = root(player);
        root.putLong("LastTech", player.level().getGameTime());
        root.putString("LastTechWhat", what);
    }

    public static String lastTechWhat(Player player) {
        return root(player).getString("LastTechWhat");
    }

    public static void clearTech(Player player) {
        CompoundTag root = root(player);
        root.remove("LastTech");
        root.remove("LastTechWhat");
    }

    // ---------------------------------------------------------------- bests and counts

    public static int best(Player player, String key) {
        return root(player).getInt("Best" + key);
    }

    /** Records a score; returns true if it beat the old best. */
    public static boolean offerBest(Player player, String key, int score) {
        CompoundTag root = root(player);
        if (score > root.getInt("Best" + key)) {
            root.putInt("Best" + key, score);
            return true;
        }
        return false;
    }

    public static int count(Player player, String key) {
        return root(player).getInt("Count" + key);
    }

    public static void add(Player player, String key, int n) {
        CompoundTag root = root(player);
        root.putInt("Count" + key, root.getInt("Count" + key) + n);
    }
}
