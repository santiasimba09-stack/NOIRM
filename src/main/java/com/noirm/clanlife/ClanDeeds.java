package com.noirm.clanlife;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;

/** What a player has done for (and to) the great clans; kept with the player, also after death. Server side only. */
public final class ClanDeeds {
    private static final String TAG = "NoirmClanLife";

    private ClanDeeds() {}

    public static CompoundTag of(Player player) {
        CompoundTag kept = player.getPersistentData().getCompound(Player.PERSISTED_NBT_TAG);
        if (!player.getPersistentData().contains(Player.PERSISTED_NBT_TAG)) {
            player.getPersistentData().put(Player.PERSISTED_NBT_TAG, kept);
        }
        if (!kept.contains(TAG)) {
            kept.put(TAG, new CompoundTag());
        }
        return kept.getCompound(TAG);
    }

    public static int count(Player player, String key) {
        return of(player).getInt(key);
    }

    public static int add(Player player, String key, int amount) {
        CompoundTag tag = of(player);
        tag.putInt(key, tag.getInt(key) + amount);
        return tag.getInt(key);
    }

    public static boolean has(Player player, String key) {
        return of(player).getBoolean(key);
    }

    public static void set(Player player, String key, boolean value) {
        of(player).putBoolean(key, value);
    }

    public static long day(Player player) {
        return player.level().getDayTime() / 24000L;
    }
}
