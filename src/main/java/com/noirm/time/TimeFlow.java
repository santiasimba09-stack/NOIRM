package com.noirm.time;

import net.minecraft.server.MinecraftServer;

/**
 * How fast the world runs (docs/WAVE_BOTH_EYES.md): slowed while the eyes' wheels are open, stopped for a moment when a
 * Mangekyō opens. Only for someone who plays alone: the client asks ({@link #set}) every frame it wants it, and both the
 * client's clock ({@code TimerMixin}) and the world inside the same game ({@code MinecraftServerMixin}) follow. If nobody
 * asks for {@link #KEEPS} ms the world runs at its own pace again, so nothing can leave it stopped.
 */
public final class TimeFlow {
    private static final long KEEPS = 350;
    private static volatile float scale = 1f;
    private static volatile long until;
    private static float credit;
    private static long real, shown;

    private TimeFlow() {}

    /** Runs the world at {@code speed} (0 stopped, 1 as ever) until asked otherwise, or for {@link #KEEPS} ms. */
    public static void set(float speed) {
        scale = Math.max(0f, Math.min(1f, speed));
        until = System.currentTimeMillis() + KEEPS;
    }

    public static float scale() {
        return System.currentTimeMillis() < until ? scale : 1f;
    }

    /** Server thread: is this one of the ticks a slowed world leaves out? Never with company, or on a real server. */
    public static boolean skips(MinecraftServer server) {
        float now = scale();
        if (now >= 1f || server.isDedicatedServer() || server.isPublished() || server.getPlayerCount() > 1) {
            credit = 1f;
            return false;
        }
        credit += now;
        if (credit >= 1f) {
            credit -= 1f;
            return false;
        }
        return true;
    }

    /** Render thread: the clock the game's own ticks and frames run by, which falls behind the real one while time is slow. */
    public static long clock(long now) {
        if (real == 0) {
            shown = now;
        } else {
            float speed = scale();
            shown += speed >= 1f ? now - real : (long) Math.floor((now - real) * speed + Math.random()); // (whole ms: the remainder evens out)
        }
        real = now;
        return shown;
    }
}
