package com.noirm.run;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * A world's run (docs/WAVE_UNIQUE_RUNS.md): its {@link RunSettings} (null until the world first starts) and each
 * character's {@link RunCard}. Saved in the overworld's data folder as {@code noirm_run.dat}.
 */
public final class RunData extends SavedData {
    static final String NAME = "noirm_run";

    private RunSettings settings;
    private final Map<UUID, RunCard> cards = new HashMap<>();

    public static RunData get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(RunData::load, RunData::new, NAME);
    }

    /** The saved settings, or null before the world first started with run settings. */
    public RunSettings settings() {
        return settings;
    }

    void setSettings(RunSettings settings) {
        this.settings = settings;
        setDirty();
    }

    public RunCard card(UUID player) {
        return cards.get(player);
    }

    public void putCard(UUID player, RunCard card) {
        cards.put(player, card);
        setDirty();
    }

    public void removeCard(UUID player) {
        if (cards.remove(player) != null) {
            setDirty();
        }
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        if (settings != null) {
            tag.put("Settings", settings.save(new CompoundTag()));
        }
        CompoundTag c = new CompoundTag();
        cards.forEach((id, card) -> c.put(id.toString(), card.save()));
        tag.put("Cards", c);
        return tag;
    }

    static RunData load(CompoundTag tag) {
        RunData data = new RunData();
        if (tag.contains("Settings")) {
            RunSettings s = new RunSettings();
            s.load(tag.getCompound("Settings"));
            data.settings = s;
        }
        CompoundTag c = tag.getCompound("Cards");
        for (String key : c.getAllKeys()) {
            try {
                data.cards.put(UUID.fromString(key), RunCard.load(c.getCompound(key)));
            } catch (IllegalArgumentException ignored) {
                // a broken key: skip it
            }
        }
        return data;
    }
}
