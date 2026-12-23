package com.noirm.gametest;

import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;

/** Small helpers shared by the game tests (statically imported). */
final class TestKit {
    private TestKit() {}

    /**
     * Takes the dice out of a sparring ninja (skill fix-flaky-test, cause 7): an ordinary clan if
     * it has none, no tailed beast, no pills in its pouch and full health. Without this its first
     * tick may roll a random clan (a Senju heals, a Hyūga sees through), a jinchūriki's cloak and
     * tails, or a blood pill that undoes the hit a test just checked.
     */
    static com.noirm.entity.SparringNinja steady(com.noirm.entity.SparringNinja ninja) {
        if (ninja.clanId().isEmpty()) {
            ninja.joinClan(TestClans.PLAIN);
        }
        ninja.sealBeast(0);
        com.noirm.pills.NpcPills.setPouch(ninja, com.noirm.pills.NpcPills.Kind.BLOOD, 0);
        com.noirm.pills.NpcPills.setPouch(ninja, com.noirm.pills.NpcPills.Kind.SOLDIER, 0);
        ninja.setHealth(ninja.getMaxHealth());
        return ninja;
    }

    /** How long {@link #settle} may hold the server for chunks (ms): a minute's worth of ticks would run past in that time. */
    private static final long SETTLE_MS = 10_000;

    /**
     * Waits, at once and in real time, until every chunk over {@code x0..x1} × {@code z0..z1} (test coordinates) ticks
     * its entities. The test server runs its ticks as fast as it can while chunks load on other threads, so on a busy
     * machine a test could start (and give up) before the ground round it was awake: what it spawns there is saved but
     * found by no search and never moves. A wait counted in ticks doesn't help, since 60 of them pass in an instant.
     */
    static void settle(GameTestHelper helper, int x0, int z0, int x1, int z1) {
        net.minecraft.server.level.ServerLevel level = helper.getLevel();
        AABB area = new AABB(helper.absolutePos(new BlockPos(x0, 1, z0)), helper.absolutePos(new BlockPos(x1, 1, z1)));
        java.util.List<net.minecraft.world.level.ChunkPos> chunks = net.minecraft.world.level.ChunkPos.rangeClosed(
                new net.minecraft.world.level.ChunkPos(BlockPos.containing(area.minX, area.minY, area.minZ)),
                new net.minecraft.world.level.ChunkPos(BlockPos.containing(area.maxX, area.maxY, area.maxZ))).toList();
        java.util.function.BooleanSupplier awake = () -> chunks.stream()
                .allMatch(c -> level.isPositionEntityTicking(c.getMiddleBlockPosition((int) area.minY)));
        if (awake.getAsBoolean()) {
            return;
        }
        long start = net.minecraft.Util.getMillis();
        for (net.minecraft.world.level.ChunkPos chunk : chunks) {
            level.getChunkSource().addRegionTicket(net.minecraft.server.level.TicketType.PORTAL, chunk, 3, chunk.getWorldPosition());
        }
        while (!awake.getAsBoolean() && net.minecraft.Util.getMillis() - start < SETTLE_MS) {
            if (!level.getChunkSource().pollTask()) {
                java.util.concurrent.locks.LockSupport.parkNanos(200_000);
            }
        }
        com.noirm.Noirm.LOGGER.info("Game test ground at {} was asleep: waited {} ms, awake {}", helper.absolutePos(BlockPos.ZERO).toShortString(),
                net.minecraft.Util.getMillis() - start, awake.getAsBoolean());
    }

    /** Lays a 3×3 stone floor so fighters don't fall into the void. */
    static void floor(GameTestHelper helper) {
        settle(helper, -6, -6, 8, 8);
        for (int x = 0; x < 3; x++) {
            for (int z = 0; z < 3; z++) {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
    }

    /**
     * Lays a stone floor over {@code x0..x1} × {@code z0..z1} (test coordinates, y 0) with
     * {@code height} blocks of air above it. Use it for any floor bigger than the 3×3 arena: the
     * game-test world is a normal world and the tests stand about 60 blocks underground, so outside
     * the small space the framework clears round each test there is solid deepslate (or whatever an
     * earlier test left there). A mob put down there is buried and can't walk out.
     */
    static void openFloor(GameTestHelper helper, int x0, int z0, int x1, int z1, int height) {
        settle(helper, x0 - 2, z0 - 2, x1 + 2, z1 + 2);
        for (int x = x0; x <= x1; x++) {
            for (int z = z0; z <= z1; z++) {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
                for (int y = 1; y <= height; y++) {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.AIR);
                }
            }
        }
    }

    /** {@link #openFloor} inside stone walls and a roof: gravel, water or lava around the arena can't come in. */
    static void openHall(GameTestHelper helper, int x0, int z0, int x1, int z1, int height) {
        for (int x = x0 - 1; x <= x1 + 1; x++) {
            for (int z = z0 - 1; z <= z1 + 1; z++) {
                boolean wall = x < x0 || x > x1 || z < z0 || z > z1;
                for (int y = wall ? 0 : height + 1; y <= height + 1; y++) {
                    helper.setBlock(new BlockPos(x, y, z), Blocks.STONE);
                }
            }
        }
        openFloor(helper, x0, z0, x1, z1, height);
    }

    /** Turns {@code entity} to look straight at {@code other}. */
    static void face(LivingEntity entity, LivingEntity other) {
        float yaw = (float) (Mth.atan2(other.getZ() - entity.getZ(), other.getX() - entity.getX()) * Mth.RAD_TO_DEG) - 90f;
        entity.setYRot(yaw);
        entity.yRotO = yaw;
        entity.setYHeadRot(yaw);
        entity.yHeadRotO = yaw;
        entity.setYBodyRot(yaw);
        entity.setXRot(0);
    }

    /**
     * Removes everything a test threw far out of its area, then succeeds. Only for tests in their
     * own batch: the 14-block reach would also wipe neighbouring tests.
     */
    static void clearAround(GameTestHelper helper) {
        clearStrays(helper);
        helper.succeed();
    }

    /**
     * Removes every mob within 14 blocks (not players). Tests sit only a few blocks apart and a test
     * that failed leaves its fighters behind, so a test that counts or fights what's around it calls
     * this first. Only for tests in their own batch, like {@link #clearAround}.
     */
    static void clearStrays(GameTestHelper helper) {
        clearStrays(helper, 14);
    }

    /** As {@link #clearStrays(GameTestHelper)}, {@code reach} blocks round the arena (e.g. a jutsu's range). */
    static void clearStrays(GameTestHelper helper, int reach) {
        AABB area = new AABB(helper.absolutePos(new BlockPos(1, 1, 1))).inflate(reach);
        helper.getLevel().getEntitiesOfClass(LivingEntity.class, area, e -> !(e instanceof Player)).forEach(LivingEntity::discard);
    }

    /**
     * Adds {@code listener} to the Forge bus for one test and takes it off again after {@code timeoutTicks}, so a
     * failing test can't leave it hearing every later test: the listener takes itself off the first time it hears
     * anything past its time (that needs no scheduling, so it also holds when the test fails before its first tick),
     * and a scheduled unregister covers a quiet bus. It hears only events that are still going ahead: a sound
     * another handler cancelled was never played. Unregister it yourself too when the test succeeds (a second
     * unregister is harmless). Filter what it hears to your own test: the bus carries every test running beside it
     * (check_gametests.py). Returns the registered listener, which is what {@code unregister} needs.
     */
    static <T extends net.minecraftforge.eventbus.api.Event> java.util.function.Consumer<T> listen(GameTestHelper helper, Class<T> type,
            int timeoutTicks, java.util.function.Consumer<T> listener) {
        long until = helper.getLevel().getGameTime() + Math.max(1, timeoutTicks);
        java.util.function.Consumer<T>[] self = new java.util.function.Consumer[1];
        self[0] = event -> {
            if (helper.getLevel().getGameTime() > until) {
                net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(self[0]);
                return;
            }
            listener.accept(event);
        };
        net.minecraftforge.common.MinecraftForge.EVENT_BUS.addListener(net.minecraftforge.eventbus.api.EventPriority.LOWEST, false, type, self[0]);
        helper.runAfterDelay(Math.max(1, timeoutTicks - 1), () -> net.minecraftforge.common.MinecraftForge.EVENT_BUS.unregister(self[0]));
        return self[0];
    }

    /**
     * Runs {@code then} on the first tick {@code ready} holds (or after {@code maxWait} ticks), and {@code check}
     * {@code after} ticks later. Call it from the test body: it is scheduled once there, because a callback that
     * schedules another one can crash the whole test server (see tools/dev/check_gametests.py).
     */
    static void whenReady(GameTestHelper helper, java.util.function.BooleanSupplier ready, int maxWait, Runnable then, int after, Runnable check) {
        long[] started = {-1};
        int[] waited = {0};
        helper.onEachTick(() -> {
            if (started[0] < 0) {
                if (ready.getAsBoolean() || waited[0]++ >= maxWait) {
                    started[0] = helper.getTick();
                    then.run();
                }
            } else if (helper.getTick() == started[0] + after) {
                check.run();
            }
        });
    }
}
