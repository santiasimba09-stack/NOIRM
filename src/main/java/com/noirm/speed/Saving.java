package com.noirm.speed;

import net.minecraft.server.MinecraftServer;
import net.minecraftforge.server.ServerLifecycleHooks;

/**
 * Saving without a stop. Every five minutes the game writes down all of the changed land in one tick, although it also saves up to twenty
 * pieces every tick while it has time. In your own world that sweep is left out as long as the ticks do have time; players,
 * NOIRM's own books and the world's own file are saved as always, and leaving the world saves everything as always.
 */
public final class Saving {
    private static final int EVERY = 6000;
    /** Over this many ms a tick the slow saving may not get its turn, so the sweep stays. */
    private static final float HAS_TIME = 35f;

    private Saving() {}

    public static boolean leavesItToTheTicks() {
        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        return server != null && server.isSingleplayer() && server.isSameThread() && server.isRunning()
                && leaves(server.getTickCount(), server.getAverageTickTime()) && SpeedSettings.smoothSaving();
    }

    /** Only the five-minute save itself, and only while the ticks have time to spare. */
    public static boolean leaves(int tick, float averageMs) {
        return tick > 0 && tick % EVERY == 0 && averageMs < HAS_TIME;
    }
}
