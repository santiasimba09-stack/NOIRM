package com.senrigan.world;

import com.noirm.living.origin.Opening;
import com.senrigan.Senrigan;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.concurrent.CompletableFuture;

/** Where a new world begins, and where a new life in it wakes up. */
@Mod.EventBusSubscriber(modid = Senrigan.ID)
public final class Beginning {
    /** The land picked on the map of the Create World screen (0: any), for the next new world. */
    public static volatile long land;
    /** How far from where you wake up the land is made before your eyes open. */
    private static final int READY = 500;

    /** The land that was picked for this world, while it is still open. */
    private static ServerLevel chosenIn;
    private static long chosen;

    private Beginning() {}

    public static void register() {
        Opening.finder = Beginning::view;
    }

    private static CompletableFuture<Opening.View> view(ServerLevel level, BlockPos near, long salt) {
        if (!Ahead.ours(level)) {
            return null;
        }
        AtlasMap map = SenriganGenerator.map(level.getChunkSource().randomState());
        if (level == chosenIn && map.column(near.getX(), near.getZ()).land != chosen) {
            near = level.getSharedSpawnPos(); // (the land picked on the map wins over the nearest great village)
        }
        return view(level, map, near, Opening.Way.values()[(int) (salt >>> 9 & 3)], salt);
    }

    /** {@code /senrigan wake <way>}: that way of waking up, from here, once more. */
    static void again(net.minecraft.server.level.ServerPlayer player, Opening.Way way) {
        ServerLevel level = player.server.overworld();
        view(level, SenriganGenerator.map(level.getChunkSource().randomState()), player.blockPosition(), way, player.getRandom().nextLong())
                .thenAccept(v -> {
                    if (v != null) {
                        com.noirm.living.origin.Birthplace.again(player, v);
                    }
                });
    }

    private static CompletableFuture<Opening.View> view(ServerLevel level, AtlasMap map, BlockPos near, Opening.Way way, long salt) {
        return CompletableFuture.supplyAsync(() -> {
            long t = System.nanoTime();
            Outlook.Found f = Outlook.near(map, near.getX(), near.getZ(), way, salt);
            Senrigan.LOG.info("A view for {}: {} ({} ms)", way, f, (System.nanoTime() - t) / 1_000_000);
            return f;
        }, net.minecraft.Util.backgroundExecutor()).thenApplyAsync(f -> f == null ? null : new Opening.View(new BlockPos(f.x(), f.y(), f.z()), f.yaw(), f.way(),
                map.column(f.x(), f.z()).kind.id, Ahead.wake(level, f.x(), f.z(), READY)), level.getServer());
    }

    @SubscribeEvent
    public static void spawn(LevelEvent.CreateSpawnPosition event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !Ahead.ours(level)) {
            return;
        }
        AtlasMap map = SenriganGenerator.map(level.getChunkSource().randomState());
        Outlook.Found f = Outlook.start(map, land, level.getSeed());
        Senrigan.LOG.info("The world begins at {} (land asked for: {})", f, Long.toHexString(land));
        chosenIn = land == 0 ? null : level;
        chosen = land;
        land = 0;
        BlockPos at = f == null ? new BlockPos(0, 100, 0) : new BlockPos(f.x(), f.y(), f.z());
        event.getSettings().setSpawn(at, f == null ? 0 : f.yaw());
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void over(net.minecraftforge.event.server.ServerStoppedEvent event) {
        chosenIn = null;
    }
}
