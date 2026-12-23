package com.noirm.dojutsu;

import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import it.unimi.dsi.fastutil.longs.LongList;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Who lit which black flame, kept with the world (docs/WAVE_BOTH_EYES.md). A player's flames never die: they burn for as
 * long as they are written here, and go out, near or far, the moment their owner wants them to. Anyone else's burn down.
 */
public final class FlameLedger extends SavedData {
    private static final String NAME = "noirm_black_flames";

    private record Flame(UUID owner, boolean lasting) {}

    private final Long2ObjectOpenHashMap<Flame> flames = new Long2ObjectOpenHashMap<>();
    /** How many lasting flames each owner has. */
    private final Map<UUID, Integer> lasting = new HashMap<>();

    public static FlameLedger get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(FlameLedger::read, FlameLedger::new, NAME);
    }

    /** Who lit the flame at {@code pos}, or null. */
    public UUID owner(BlockPos pos) {
        Flame flame = flames.get(pos.asLong());
        return flame == null ? null : flame.owner();
    }

    /** Does the flame at {@code pos} burn until its owner says otherwise? */
    public boolean lasts(BlockPos pos) {
        Flame flame = flames.get(pos.asLong());
        return flame != null && flame.lasting();
    }

    public int count(UUID owner) {
        return lasting.getOrDefault(owner, 0);
    }

    void lit(BlockPos pos, UUID owner, boolean lasts) {
        forget(pos);
        flames.put(pos.asLong(), new Flame(owner, lasts));
        if (lasts) {
            lasting.merge(owner, 1, Integer::sum);
        }
        setDirty();
    }

    void forget(BlockPos pos) {
        Flame old = flames.remove(pos.asLong());
        if (old != null) {
            if (old.lasting()) {
                lasting.computeIfPresent(old.owner(), (o, n) -> n <= 1 ? null : n - 1);
            }
            setDirty();
        }
    }

    /** Where {@code owner}'s flames burn. */
    LongList of(UUID owner) {
        LongList out = new LongArrayList();
        flames.long2ObjectEntrySet().fastForEach(e -> {
            if (e.getValue().owner().equals(owner)) {
                out.add(e.getLongKey());
            }
        });
        return out;
    }

    public static FlameLedger read(CompoundTag tag) {
        FlameLedger ledger = new FlameLedger();
        for (Tag each : tag.getList("Owners", Tag.TAG_COMPOUND)) {
            CompoundTag of = (CompoundTag) each;
            UUID owner = of.getUUID("Id");
            for (long at : of.getLongArray("At")) {
                ledger.lit(BlockPos.of(at), owner, true);
            }
        }
        return ledger;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        ListTag owners = new ListTag();
        for (UUID owner : lasting.keySet()) {
            LongList at = new LongArrayList();
            flames.long2ObjectEntrySet().fastForEach(e -> {
                if (e.getValue().lasting() && e.getValue().owner().equals(owner)) {
                    at.add(e.getLongKey());
                }
            });
            CompoundTag of = new CompoundTag();
            of.putUUID("Id", owner);
            of.putLongArray("At", at.toLongArray());
            owners.add(of);
        }
        tag.put("Owners", owners);
        return tag;
    }
}
