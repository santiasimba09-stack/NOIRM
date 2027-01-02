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
    /** Hot springs found so far (Jiraiya's haunts; wave "Jiraiya"). */
    private final List<BlockPos> springs = new ArrayList<>();
    /** The Mist camps ({@link MistCamp}): the fire's place, and whose it is. */
    private final Map<BlockPos, ResourceLocation> camps = new java.util.LinkedHashMap<>();
    /** Masters away on a story errand (not roaming), with the reason ("" = not away). */
    private final Map<String, String> away = new HashMap<>();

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

    // ---------------------------------------------------------------- hot springs

    public List<BlockPos> springs() {
        return java.util.Collections.unmodifiableList(springs);
    }

    /** Remembers a hot spring (once; within 24 blocks of a known one counts as the same). Returns whether it was new. */
    public boolean addSpring(BlockPos pos) {
        for (BlockPos known : springs) {
            if (known.distManhattan(pos) < 24) {
                return false;
            }
        }
        springs.add(pos.immutable());
        setDirty();
        return true;
    }

    /** Forgets a hot spring (tests clean up after themselves). */
    public void removeSpring(BlockPos pos) {
        springs.removeIf(s -> s.equals(pos));
        setDirty();
    }

    public BlockPos nearestSpring(BlockPos from, int range) {
        BlockPos best = null;
        double bestSq = (double) range * range;
        for (BlockPos spring : springs) {
            double sq = spring.distSqr(from);
            if (sq <= bestSq) {
                best = spring;
                bestSq = sq;
            }
        }
        return best;
    }

    // ---------------------------------------------------------------- the Mist camps

    /** Remembers a camp. A master with one camp to their name (Zabuza) moves to the new one. */
    public void addCamp(BlockPos fire, ResourceLocation master) {
        if (MistCamp.ZABUZA.equals(master) || MasterCamps.CAMPS.containsKey(master)) {
            camps.values().removeIf(master::equals);
        }
        camps.put(fire.immutable(), master);
        setDirty();
    }

    public void removeCamp(BlockPos fire) {
        camps.remove(fire);
        setDirty();
    }

    public ResourceLocation campMaster(BlockPos fire) {
        return camps.get(fire);
    }

    /** {@code master}'s camp, or null. */
    public BlockPos campOf(ResourceLocation master) {
        return camps.entrySet().stream().filter(e -> e.getValue().equals(master)).map(Map.Entry::getKey).findFirst().orElse(null);
    }

    public BlockPos nearestCamp(BlockPos from, int range) {
        BlockPos best = null;
        double bestSq = (double) range * range;
        for (BlockPos camp : camps.keySet()) {
            double sq = camp.distSqr(from);
            if (sq <= bestSq) {
                best = camp;
                bestSq = sq;
            }
        }
        return best;
    }

    // ---------------------------------------------------------------- away on a story errand

    public boolean isAway(ResourceLocation master) {
        return !away.getOrDefault(master.toString(), "").isEmpty();
    }

    public String awayReason(ResourceLocation master) {
        return away.getOrDefault(master.toString(), "");
    }

    /** Sends a master away (a non-empty {@code reason}) or brings them back ({@code ""}). */
    public void setAway(ResourceLocation master, String reason) {
        if (reason == null || reason.isEmpty()) {
            away.remove(master.toString());
        } else {
            away.put(master.toString(), reason);
            bodies.remove(master.toString());
        }
        setDirty();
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
        for (Tag t : tag.getList("Springs", Tag.TAG_COMPOUND)) {
            world.springs.add(NbtUtils.readBlockPos((CompoundTag) t));
        }
        for (Tag t : tag.getList("Camps", Tag.TAG_COMPOUND)) {
            ResourceLocation master = ResourceLocation.tryParse(((CompoundTag) t).getString("Master"));
            if (master != null) {
                world.camps.put(NbtUtils.readBlockPos((CompoundTag) t), master);
            }
        }
        CompoundTag aw = tag.getCompound("Away");
        for (String key : aw.getAllKeys()) {
            world.away.put(key, aw.getString(key));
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
        ListTag sp = new ListTag();
        springs.forEach(s -> sp.add(NbtUtils.writeBlockPos(s)));
        tag.put("Springs", sp);
        ListTag ca = new ListTag();
        camps.forEach((fire, master) -> {
            CompoundTag c = NbtUtils.writeBlockPos(fire);
            c.putString("Master", master.toString());
            ca.add(c);
        });
        tag.put("Camps", ca);
        CompoundTag aw = new CompoundTag();
        away.forEach(aw::putString);
        tag.put("Away", aw);
        return tag;
    }
}
