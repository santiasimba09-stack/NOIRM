package com.noirm.master;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * The canon masters' side of the world (saved with the overworld): each one exists once per world, so this keeps
 * the one roaming body ({@link #body}), when a killed master comes back ({@link #returnDay}), when they last came to
 * a pupil's aid, and the memorial stones found so far (Kakashi's place; rumours point at them).
 */
public final class MasterWorld extends SavedData {
    private static final String NAME = "noirm_masters";

    private final Map<String, UUID> bodies = new HashMap<>();
    private final Map<String, Long> deadUntil = new HashMap<>();
    private final Map<String, Long> lastHelp = new HashMap<>();
    private final List<BlockPos> stones = new ArrayList<>();

    public static MasterWorld of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(MasterWorld::load, MasterWorld::new, NAME);
    }

    // ---------------------------------------------------------------- the one body

    /** The roaming master's entity id, or null when they're away. */
    public UUID body(ResourceLocation master) {
        return bodies.get(master.toString());
    }

    public void setBody(ResourceLocation master, UUID id) {
        if (id == null) {
            bodies.remove(master.toString());
        } else {
            bodies.put(master.toString(), id);
        }
        setDirty();
    }

    // ---------------------------------------------------------------- death and return

    /** Killed: gone until {@code day}. */
    public void kill(ResourceLocation master, long day) {
        deadUntil.put(master.toString(), day);
        bodies.remove(master.toString());
        setDirty();
    }

    public boolean isDead(ResourceLocation master, long today) {
        return deadUntil.getOrDefault(master.toString(), -1L) > today;
    }

    /** The day a killed master comes back (-1 if never killed). */
    public long returnDay(ResourceLocation master) {
        return deadUntil.getOrDefault(master.toString(), -1L);
    }

    public void revive(ResourceLocation master) {
        deadUntil.remove(master.toString());
        setDirty();
    }

    // ---------------------------------------------------------------- aid

    public long lastHelp(ResourceLocation master) {
        return lastHelp.getOrDefault(master.toString(), Long.MIN_VALUE / 2);
    }

    public void helped(ResourceLocation master, long gameTime) {
        lastHelp.put(master.toString(), gameTime);
        setDirty();
    }

    // ---------------------------------------------------------------- memorial stones

    public List<BlockPos> stones() {
        return java.util.Collections.unmodifiableList(stones);
    }

    /** Remembers a memorial stone (once). Returns whether it was new. */
    public boolean addStone(BlockPos pos) {
        for (BlockPos known : stones) {
            if (known.distManhattan(pos) < 8) {
                return false;
            }
        }
        stones.add(pos.immutable());
        setDirty();
        return true;
    }

    public BlockPos nearestStone(BlockPos from, int range) {
        BlockPos best = null;
        double bestSq = (double) range * range;
        for (BlockPos stone : stones) {
            double sq = stone.distSqr(from);
            if (sq <= bestSq) {
                best = stone;
                bestSq = sq;
            }
        }
        return best;
    }

    // ---------------------------------------------------------------- saving

    public static MasterWorld load(CompoundTag tag) {
        MasterWorld world = new MasterWorld();
        CompoundTag bodies = tag.getCompound("Bodies");
        for (String key : bodies.getAllKeys()) {
            world.bodies.put(key, bodies.getUUID(key));
        }
        CompoundTag dead = tag.getCompound("DeadUntil");
        for (String key : dead.getAllKeys()) {
            world.deadUntil.put(key, dead.getLong(key));
        }
        CompoundTag help = tag.getCompound("LastHelp");
        for (String key : help.getAllKeys()) {
            world.lastHelp.put(key, help.getLong(key));
        }
        for (Tag t : tag.getList("Stones", Tag.TAG_COMPOUND)) {
            world.stones.add(NbtUtils.readBlockPos((CompoundTag) t));
        }
        return world;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        CompoundTag b = new CompoundTag();
        bodies.forEach(b::putUUID);
        tag.put("Bodies", b);
        CompoundTag d = new CompoundTag();
        deadUntil.forEach(d::putLong);
        tag.put("DeadUntil", d);
        CompoundTag h = new CompoundTag();
        lastHelp.forEach(h::putLong);
        tag.put("LastHelp", h);
        ListTag list = new ListTag();
        stones.forEach(s -> list.add(NbtUtils.writeBlockPos(s)));
        tag.put("Stones", list);
        return tag;
    }
}
