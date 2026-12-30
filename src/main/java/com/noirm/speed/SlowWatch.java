package com.noirm.speed;

import com.noirm.Noirm;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.Deque;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Names what made the game stop for a moment (docs/WAVE_SENRIGAN_1.md). While a tick (or a frame) runs normally this costs nothing; only when
 * one has already taken {@link #LATE} ms does a small thread of its own look, every few ms, at what the game is doing, and count
 * it. The worst are kept for the page "What is slow" and written to the log in one line, so a report says the cause by itself.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class SlowWatch {
    /** One slow moment: when, how long, and its causes with their share, biggest first. */
    public record Moment(long when, int ms, boolean world, List<Cause> causes) {}

    public record Cause(String key, String where, float share) {}

    private static final int LATE = 70, LOOK_EVERY = 8, WORTH_LOGGING = 400, KEPT = 24;

    /** The world (the server's ticks) and the picture (the frames). */
    public static final SlowWatch WORLD = new SlowWatch(true), PICTURE = new SlowWatch(false);
    private static final Deque<Moment> MOMENTS = new ArrayDeque<>();
    private static Thread looker;

    private final boolean world;
    private volatile Thread watched;
    private volatile long began;
    private final Map<String, Integer> seen = new HashMap<>();
    private final Map<String, String> wheres = new HashMap<>();
    private int looks;
    private long lastLog;

    private SlowWatch(boolean world) {
        this.world = world;
    }

    /** The watched thread starts a tick or a frame. */
    public void begin() {
        watched = Thread.currentThread();
        began = System.nanoTime();
        if (looker == null) {
            start();
        }
    }

    private static synchronized void start() {
        if (looker == null) {
            looker = new Thread(SlowWatch::look, "NOIRM slow watch");
            looker.setDaemon(true);
            looker.setPriority(Thread.MAX_PRIORITY - 1);
            looker.start();
        }
    }

    /** It is done. */
    public void end() {
        long start = began;
        began = 0;
        if (start == 0) {
            return;
        }
        int ms = (int) ((System.nanoTime() - start) / 1_000_000);
        if (ms < LATE) {
            return;
        }
        Moment moment;
        synchronized (seen) {
            int total = Math.max(1, looks);
            List<Cause> causes = new ArrayList<>();
            seen.forEach((key, count) -> causes.add(new Cause(key, wheres.getOrDefault(key, ""), count / (float) total)));
            causes.sort(Comparator.comparingDouble(Cause::share).reversed());
            moment = new Moment(System.currentTimeMillis(), ms, world, List.copyOf(causes.subList(0, Math.min(4, causes.size()))));
            seen.clear();
            wheres.clear();
            looks = 0;
        }
        if (moment.causes().isEmpty()) {
            return;
        }
        synchronized (MOMENTS) {
            MOMENTS.addFirst(moment);
            if (MOMENTS.size() > KEPT) { // the mildest of them goes, never one of the last three
                Moment mildest = MOMENTS.stream().skip(3).min(Comparator.comparingInt(Moment::ms)).orElseThrow();
                MOMENTS.remove(mildest);
            }
        }
        long now = System.nanoTime();
        if (ms >= WORTH_LOGGING && now - lastLog > 3_000_000_000L) {
            lastLog = now;
            StringBuilder text = new StringBuilder();
            moment.causes().forEach(c -> text.append(text.isEmpty() ? "" : ", ").append(Math.round(c.share() * 100)).append("% ").append(c.key()).append(" (").append(c.where()).append(')'));
            Noirm.LOGGER.info("Slow {}: {} ms: {}", world ? "tick" : "frame", ms, text);
        }
    }

    /** The slow moments of this game, newest first. */
    public static List<Moment> moments() {
        synchronized (MOMENTS) {
            return List.copyOf(MOMENTS);
        }
    }

    public static void forget() {
        synchronized (MOMENTS) {
            MOMENTS.clear();
        }
    }

    // ---------------------------------------------------------------- the small thread

    private static void look() {
        while (true) {
            try {
                Thread.sleep(LOOK_EVERY);
                WORLD.glance();
                PICTURE.glance();
            } catch (InterruptedException e) {
                return;
            } catch (RuntimeException e) {
                Noirm.LOGGER.debug("Slow watch", e);
            }
        }
    }

    private void glance() {
        long start = began;
        Thread thread = watched;
        if (start == 0 || thread == null || System.nanoTime() - start < LATE * 1_000_000L) {
            return;
        }
        StackTraceElement[] stack = thread.getStackTrace();
        if (stack.length == 0 || began != start) {
            return;
        }
        String[] cause = Causes.of(stack);
        synchronized (seen) {
            looks++;
            seen.merge(cause[0], 1, Integer::sum);
            wheres.putIfAbsent(cause[0], cause[1]);
        }
    }

    // ---------------------------------------------------------------- the world's ticks

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void slowTickBegins(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            WORLD.begin();
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void slowTickEnds(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.END) {
            WORLD.end();
        }
    }

    @SubscribeEvent
    public static void slowWorldStops(ServerStoppedEvent event) {
        WORLD.began = 0;
    }
}
