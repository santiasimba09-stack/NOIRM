package com.noirm.rinnegan;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/** What the world itself keeps of the rings: the day the stranger was last rolled for, gates that are shut, who has prayed to whom. */
final class RinneWorld extends SavedData {
    private static final String NAME = "noirm_rinne_world";

    /** The last day a stranger was rolled for, and when one comes (game time, -1: nobody). */
    long day = -1, comes = -1;
    /** Every block that stands in a gateway only because somebody was afraid. */
    final Set<BlockPos> shut = new HashSet<>();
    /** The day each player was last given something by those who pray to them. */
    final Map<UUID, Long> gave = new LinkedHashMap<>();

    /** Whoever opened them first in this world. */
    UUID first;

    static RinneWorld of(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(RinneWorld::load, RinneWorld::new, NAME);
    }

    private static RinneWorld load(CompoundTag tag) {
        RinneWorld world = new RinneWorld();
        world.day = tag.getLong("Day");
        world.comes = tag.getLong("Comes");
        world.first = tag.hasUUID("First") ? tag.getUUID("First") : null;
        for (long at : tag.getLongArray("Shut")) {
            world.shut.add(BlockPos.of(at));
        }
        for (Tag one : tag.getList("Gave", Tag.TAG_COMPOUND)) {
            world.gave.put(((CompoundTag) one).getUUID("Who"), ((CompoundTag) one).getLong("Day"));
        }
        return world;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        tag.putLong("Day", day);
        tag.putLong("Comes", comes);
        if (first != null) {
            tag.putUUID("First", first);
        }
        tag.putLongArray("Shut", shut.stream().mapToLong(BlockPos::asLong).toArray());
        ListTag list = new ListTag();
        gave.forEach((who, when) -> {
            CompoundTag one = new CompoundTag();
            one.putUUID("Who", who);
            one.putLong("Day", when);
            list.add(one);
        });
        tag.put("Gave", list);
        return tag;
    }
}
