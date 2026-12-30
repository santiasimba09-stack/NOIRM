package com.senrigan.life;

import com.noirm.entity.SparringNinja;
import com.noirm.world.wild.WildSpawner;
import com.senrigan.Senrigan;
import com.senrigan.world.Ahead;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.LongArrayTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Pillager;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.Set;

/** Who lives in what others left: bandits instead of pillagers, and somebody on watch at every old building. */
@Mod.EventBusSubscriber(modid = Senrigan.ID)
public final class Folk {
    static final ResourceLocation BANDITS = Senrigan.id("bandits"), WATCH = Senrigan.id("watch");
    /** Old buildings that have a watch, by their vanilla names. */
    private static final Set<String> WATCHED = Set.of("desert_pyramid", "jungle_pyramid", "igloo", "swamp_hut", "mansion", "trail_ruins", "shipwreck_beached");
    /** No more bandits than this round one spot. */
    private static final int CROWD = 7;

    private static final class Watched extends SavedData {
        final Set<Long> done = new HashSet<>();

        static Watched of(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(tag -> {
                Watched w = new Watched();
                for (long k : tag.getLongArray("done")) {
                    w.done.add(k);
                }
                return w;
            }, Watched::new, "senrigan_watch");
        }

        @Override
        public CompoundTag save(CompoundTag tag) {
            tag.put("done", new LongArrayTag(done.stream().mapToLong(Long::longValue).toArray()));
            return tag;
        }
    }

    private static final ArrayDeque<BlockPos> COMING = new ArrayDeque<>();

    private Folk() {}

    @SubscribeEvent
    public static void pillager(EntityJoinLevelEvent event) {
        if (event.getEntity().getType() != EntityType.PILLAGER || !(event.getLevel() instanceof ServerLevel level) || !Ahead.ours(level)) {
            return;
        }
        Pillager p = (Pillager) event.getEntity();
        if (p.hasActiveRaid() || p.isPersistenceRequired() && p.hasCustomName()) {
            return;
        }
        event.setCanceled(true);
        synchronized (COMING) {
            if (COMING.size() < 16) {
                COMING.add(p.blockPosition());
            }
        }
    }

    @SubscribeEvent
    public static void tick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level) || !Ahead.ours(level)) {
            return;
        }
        BlockPos next;
        synchronized (COMING) {
            next = COMING.poll();
        }
        if (next != null && level.isPositionEntityTicking(next) && crowd(level, next) < CROWD) {
            WildSpawner.spawn(level, BANDITS, next, danger(level, next), level.random);
        }
        if (level.getGameTime() % 60 == 11) {
            for (ServerPlayer p : level.players()) {
                if (!p.isSpectator()) {
                    watch(level, p);
                }
            }
        }
    }

    private static int crowd(ServerLevel level, BlockPos at) {
        return level.getEntitiesOfClass(SparringNinja.class, new AABB(at).inflate(48, 40, 48)).size();
    }

    private static float danger(ServerLevel level, BlockPos at) {
        var near = level.getNearestPlayer(at.getX(), at.getY(), at.getZ(), 200, false);
        long played = near instanceof ServerPlayer p ? p.getStats().getValue(net.minecraft.stats.Stats.CUSTOM.get(net.minecraft.stats.Stats.PLAY_TIME)) : 0;
        return WildSpawner.danger(level, at, played);
    }

    /** An old building within 60 blocks that nobody has come near before gets its watch. */
    private static void watch(ServerLevel level, ServerPlayer p) {
        ChunkPos at = p.chunkPosition();
        var names = level.registryAccess().registryOrThrow(Registries.STRUCTURE);
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                ChunkPos c = new ChunkPos(at.x + dx, at.z + dz);
                if (!level.hasChunk(c.x, c.z)) {
                    continue;
                }
                for (StructureStart start : level.structureManager().startsForStructure(c, s -> {
                    ResourceLocation id = names.getKey(s);
                    return id != null && id.getNamespace().equals("minecraft") && WATCHED.contains(id.getPath());
                })) {
                    if (!start.isValid()) {
                        continue;
                    }
                    Watched w = Watched.of(level);
                    if (!w.done.add(start.getChunkPos().toLong())) {
                        continue;
                    }
                    w.setDirty();
                    BlockPos mid = start.getBoundingBox().getCenter();
                    BlockPos spot = WildSpawner.findSpot(level, level.getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, mid), level.random, 2, 18);
                    if (spot != null) {
                        WildSpawner.spawn(level, WATCH, spot, danger(level, spot), level.random);
                    }
                }
            }
        }
    }
}
