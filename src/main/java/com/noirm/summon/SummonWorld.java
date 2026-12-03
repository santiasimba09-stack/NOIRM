package com.noirm.summon;

import com.noirm.Noirm;
import com.noirm.world.lands.ElderSeatPiece;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderSet;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.HashMap;
import java.util.Map;

/**
 * Where each contract's home is in this world (saved with the overworld): {@code "myoboku"} is the elders' seat of
 * Mount Myōboku. It's found once (the nearest generated {@code noirm:myoboku_elders}); a world without one (not the
 * NOIRM world type) gets a small elders' seat built far out, so reverse summoning always has somewhere to go.
 */
public final class SummonWorld extends SavedData {
    private static final String NAME = "noirm_summons";
    public static final String MYOBOKU = "myoboku";
    public static final ResourceKey<Structure> ELDERS = ResourceKey.create(Registries.STRUCTURE, Noirm.id("myoboku_elders"));
    /** How far (in chunks) the elders' seat is looked for. */
    public static final int SEARCH_CHUNKS = 100;
    /** Where the pocket seat goes in a world without Myōboku: this far east of the world spawn. */
    public static final int POCKET_DISTANCE = 1500;

    private final Map<String, BlockPos> homes = new HashMap<>();

    public static SummonWorld of(ServerLevel any) {
        return any.getServer().overworld().getDataStorage().computeIfAbsent(SummonWorld::load, SummonWorld::new, NAME);
    }

    public BlockPos known(String home) {
        return homes.get(home);
    }

    public void forget(String home) {
        homes.remove(home);
        setDirty();
    }

    public void set(String home, BlockPos pos) {
        homes.put(home, pos.immutable());
        setDirty();
    }

    /** The home's position (the seat's centre, standing height), found or built on first use. Null for an unknown home. */
    public static BlockPos home(ServerLevel any, String home) {
        SummonWorld world = of(any);
        BlockPos known = world.known(home);
        if (known != null || !MYOBOKU.equals(home)) {
            return known;
        }
        ServerLevel overworld = any.getServer().overworld();
        BlockPos found = locateSeat(overworld, overworld.getSharedSpawnPos());
        if (found == null) {
            found = buildPocketSeat(overworld, overworld.getSharedSpawnPos().offset(POCKET_DISTANCE, 0, 0));
        }
        world.set(home, found);
        return found;
    }

    /** The nearest generated elders' seat (its centre), or null. */
    public static BlockPos locateSeat(ServerLevel level, BlockPos from) {
        var registry = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        var holder = registry.getHolder(ELDERS).orElse(null);
        if (holder == null) {
            return null;
        }
        var located = level.getChunkSource().getGenerator().findNearestMapStructure(level, HolderSet.direct(holder), from, SEARCH_CHUNKS, false);
        if (located == null) {
            return null;
        }
        BlockPos approx = located.getFirst();
        StructureStart start = level.structureManager().getStructureAt(approx, holder.value());
        if (!start.isValid()) {
            level.getChunk(approx); // generate it, then ask again
            start = level.structureManager().getStructureAt(approx, holder.value());
        }
        if (start.isValid()) {
            BoundingBox box = start.getBoundingBox();
            return new BlockPos(box.getCenter().getX(), box.minY() + 6, box.getCenter().getZ());
        }
        return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, approx);
    }

    /** A small elders' seat built at {@code near} (on the ground there): the pocket Myōboku. */
    public static BlockPos buildPocketSeat(ServerLevel level, BlockPos near) {
        level.getChunk(near);
        BlockPos ground = level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, near);
        ElderSeatPiece piece = new ElderSeatPiece(ground, 0);
        BoundingBox box = piece.getBoundingBox();
        for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++) {
            for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) {
                level.getChunk(cx, cz);
            }
        }
        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(), box,
                new net.minecraft.world.level.ChunkPos(ground), ground);
        return ground;
    }

    public static SummonWorld load(CompoundTag tag) {
        SummonWorld world = new SummonWorld();
        CompoundTag homes = tag.getCompound("Homes");
        for (String key : homes.getAllKeys()) {
            world.homes.put(key, NbtUtils.readBlockPos(homes.getCompound(key)));
        }
        return world;
    }

    @Override
    public CompoundTag save(CompoundTag tag) {
        CompoundTag h = new CompoundTag();
        homes.forEach((k, v) -> h.put(k, NbtUtils.writeBlockPos(v)));
        tag.put("Homes", h);
        return tag;
    }
}
