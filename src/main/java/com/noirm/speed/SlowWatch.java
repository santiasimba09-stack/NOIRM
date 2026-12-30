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
    /** When this step began, and when it was seen to be done and only waiting for the next (0: not seen). */
    private volatile long began, rested;
    private final Map<String, Integer> seen = new HashMap<>();
    private final Map<String, String> wheres = new HashMap<>();
    private int looks;
    private long lastLog, cleaning;
    /** What a step takes on this computer, in ms (a slow computer's every frame isn't news). */
    private float usual = 20f;

    private SlowWatch(boolean world) {
        this.world = world;
    }

    /** The watched thread starts its next tick or frame: the last one is over. Called every time. */
    public void step() {
        if (began != 0) {
            end();
        }
        watched = Thread.currentThread();
        rested = 0;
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

    private void end() {
        long start = began, done = rested == 0 ? System.nanoTime() : rested;
        began = 0;
        int ms = (int) ((done - start) / 1_000_000);
        boolean late = ms >= Math.max(LATE, usual * 2.5f);
        usual += (Math.min(ms, 400) - usual) * (late ? 0.01f : 0.05f);
        if (ms < LATE - LOOK_EVERY * 2) {
            return;
        }
        long cleaned = cleaningTime();
        float memory = cleaning == 0 ? 0f : Math.min(1f, (cleaned - cleaning) / (float) Math.max(1, ms)); // the game stands still while Java tidies its memory
        cleaning = cleaned;
        if (!late) {
            synchronized (seen) {
                seen.clear();
                wheres.clear();
                looks = 0;
            }
            return;
        }
        Moment moment;
        synchronized (seen) {
            int total = Math.max(1, looks);
            List<Cause> causes = new ArrayList<>();
            seen.forEach((key, count) -> causes.add(new Cause(key, wheres.getOrDefault(key, ""), count / (float) total * (1f - memory))));
            if (memory > 0.05f) {
                causes.add(new Cause("memory", "", memory));
            }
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
        boolean waits = world && moment.causes().get(0).where().contains("waiting_land"); // (each of these can be fixed: tell them all)
        if ((ms >= WORTH_LOGGING || waits && ms >= 120) && now - lastLog > 3_000_000_000L) {
            lastLog = now;
            StringBuilder text = new StringBuilder();
            moment.causes().forEach(c -> text.append(text.isEmpty() ? "" : ", ").append(Math.round(c.share() * 100)).append("% ").append(c.key()).append(" (").append(c.where()).append(')'));
            Noirm.LOGGER.info("Slow {}: {} ms: {}", world ? "tick" : "frame", ms, text);
        }
    }

    /** Ms Java has spent tidying the memory since the game started. */
    private static long cleaningTime() {
        long sum = 0;
        for (var bean : java.lang.management.ManagementFactory.getGarbageCollectorMXBeans()) {
            sum += Math.max(0, bean.getCollectionTime());
        }
        return sum;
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
        if (start == 0 || rested != 0 || thread == null || System.nanoTime() - start < LATE * 1_000_000L) {
            return;
        }
        StackTraceElement[] stack = thread.getStackTrace();
        if (stack.length == 0 || began != start) {
            return;
        }
        if (resting(stack)) {
            if (rested == 0) {
                rested = System.nanoTime();
            }
            return;
        }
        String[] cause = Causes.of(stack);
        synchronized (seen) {
            looks++;
            seen.merge(cause[0], 1, Integer::sum);
            wheres.putIfAbsent(cause[0], cause[1]);
        }
    }

    /** Only waiting for its next turn (or for the frame limit): nothing slow about that. */
    private static boolean resting(StackTraceElement[] stack) {
        for (StackTraceElement frame : stack) {
            String name = frame.getClassName();
            if (name.startsWith("java.") || name.startsWith("jdk.") || name.equals("net.minecraft.util.thread.BlockableEventLoop")
                    || name.equals("net.minecraft.util.thread.ReentrantBlockableEventLoop")) {
                continue;
            }
            if (name.equals("org.lwjgl.glfw.GLFW")) {
                return frame.getMethodName().startsWith("glfwWaitEvents");
            }
            return name.equals("net.minecraft.server.MinecraftServer") && stack[0].getMethodName().startsWith("park");
        }
        return false;
    }

    // ---------------------------------------------------------------- the world's ticks

    /** From one tick's start to the next: what happens between ticks (land being finished) counts too. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void slowTickBegins(TickEvent.ServerTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            WORLD.step();
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void slowFrameBegins(TickEvent.RenderTickEvent event) {
        if (event.phase == TickEvent.Phase.START) {
            PICTURE.step();
        }
    }

    @SubscribeEvent
    public static void slowWorldStops(ServerStoppedEvent event) {
        WORLD.began = 0;
    }
}
