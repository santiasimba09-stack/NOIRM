package com.noirm.client.speed;

import com.noirm.Noirm;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Things worked out on other threads before they are needed (a garment's picture, a hairstyle's shape), so the frame that first shows them
 * only has to fetch them. Whoever needs one that nobody asked for makes it on the spot. Render thread only, but for the work itself.
 */
public final class Early<K, V> {
    /** Our own two threads: the game's are full of land while somebody runs, and a ninja can't wait for that. */
    public static final ExecutorService HANDS = Executors.newFixedThreadPool(2, work -> {
        Thread t = new Thread(work, "NOIRM tailor");
        t.setDaemon(true);
        t.setPriority(Thread.NORM_PRIORITY - 1);
        return t;
    });

    private final Map<K, CompletableFuture<V>> waiting = new LinkedHashMap<>();
    private final int most;
    private final Consumer<V> end;

    /** @param most how many may lie ready; older ones nobody came for are let go with {@code end} */
    public Early(int most, Consumer<V> end) {
        this.most = most;
        this.end = end;
    }

    /** Asks for one; the same again is the same work. */
    public CompletableFuture<V> ask(K key, Supplier<V> work) {
        CompletableFuture<V> on = waiting.get(key);
        if (on == null) {
            waiting.put(key, on = CompletableFuture.supplyAsync(work, HANDS));
            for (Iterator<CompletableFuture<V>> i = waiting.values().iterator(); waiting.size() > most && i.hasNext(); ) {
                CompletableFuture<V> old = i.next();
                if (old.isDone()) {
                    i.remove();
                    drop(old);
                }
            }
        }
        return on;
    }

    /** The finished one, which is the caller's from now on; made now if nobody asked before. */
    public V take(K key, Supplier<V> work) {
        CompletableFuture<V> on = waiting.remove(key);
        if (on != null) {
            try {
                return on.join();
            } catch (RuntimeException e) {
                Noirm.LOGGER.warn("Could not prepare {}", key, e);
            }
        }
        return work.get();
    }

    public void clear() {
        List<CompletableFuture<V>> all = new ArrayList<>(waiting.values());
        waiting.clear();
        all.forEach(this::drop);
    }

    private void drop(CompletableFuture<V> on) {
        on.thenAccept(v -> {
            if (v != null) {
                end.accept(v);
            }
        });
    }
}
