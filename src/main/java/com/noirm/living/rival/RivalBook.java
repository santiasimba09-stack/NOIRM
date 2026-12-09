package com.noirm.living.rival;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Every player's rival in this world (saved data {@code noirm_rivals}). */
public final class RivalBook extends SavedData {
    public static final String NAME = "noirm_rivals";
    final Map<UUID, Rival> rivals = new HashMap<>();

    public static RivalBook get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(RivalBook::load, RivalBook::new, NAME);
    }

    public Rival of(UUID player) {
        return rivals.get(player);
    }

    public void put(UUID player, Rival rival) {
        rivals.put(player, rival);
        setDirty();
    }

    public void remove(UUID player) {
        rivals.remove(player);
        setDirty();
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        rivals.forEach((id, r) -> tag.put(id.toString(), r.save()));
        return tag;
    }

    public static RivalBook load(CompoundTag tag) {
        RivalBook b = new RivalBook();
        for (String key : tag.getAllKeys()) {
            try {
                b.rivals.put(UUID.fromString(key), Rival.load(tag.getCompound(key)));
            } catch (IllegalArgumentException ignored) {
                // not a player id
            }
        }
        return b;
    }
}
