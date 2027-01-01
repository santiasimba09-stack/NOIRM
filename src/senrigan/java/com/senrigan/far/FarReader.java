package com.senrigan.far;

import com.senrigan.Senrigan;
import net.minecraft.world.level.ChunkPos;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentLinkedQueue;
import java.util.concurrent.PriorityBlockingQueue;

/**
 * Goes through the land the game has made and put on disk, nearest first, and lets the far view know it: a world made ahead, one you
 * played before this mod, one somebody gave you. What was read once is only read again where the game wrote since.
 */
public final class FarReader {
    /** Whether the game holds a chunk now: what it knows is newer than the disk. */
    public interface Here {
        boolean holds(int x, int z);
    }

    private record Job(int x, int z, double far) {}

    private final Path region, notes;
    private final FarStore store;
    /** When each file was last read (seconds), and the file's own time then. */
    private final Map<Long, long[]> read = new HashMap<>();
    private final PriorityBlockingQueue<Job> jobs = new PriorityBlockingQueue<>(64, java.util.Comparator.comparingDouble(Job::far));
    private final ConcurrentLinkedQueue<Long> news = new ConcurrentLinkedQueue<>();
    private final Thread[] workers;
    private volatile boolean closed;
    private volatile Here here = (x, z) -> false;
    private volatile int waiting, chunks;
    private int ticks;
    private Thread look;

    public FarReader(Path region, Path notes, FarStore store) {
        this.region = region;
        this.notes = notes.resolve("read.dat");
        this.store = store;
        load();
        workers = new Thread[Math.max(1, Math.min(3, Runtime.getRuntime().availableProcessors() / 4 + 1))];
        for (int i = 0; i < workers.length; i++) {
            workers[i] = new Thread(this::work, "Senrigan reader " + i);
            workers[i].setDaemon(true);
            workers[i].setPriority(Thread.MIN_PRIORITY);
            workers[i].start();
        }
    }

    /** Every half minute: are there files in reach that the game wrote since they were read? */
    public void tick(double x, double z, int range, Here here) {
        this.here = here;
        if (ticks++ % 600 != 0 || waiting > 0 || look != null && look.isAlive()) {
            return;
        }
        look = new Thread(() -> look(x, z, range), "Senrigan looks for land");
        look.setDaemon(true);
        look.start();
    }

    private void look(double x, double z, int range) {
        try (var files = Files.newDirectoryStream(region, "r.*.mca")) {
            for (Path f : files) {
                String[] p = f.getFileName().toString().split("\\.");
                if (p.length != 4) {
                    continue;
                }
                int rx = Integer.parseInt(p[1]), rz = Integer.parseInt(p[2]);
                double dx = (rx + .5) * 512 - x, dz = (rz + .5) * 512 - z, far = Math.sqrt(dx * dx + dz * dz);
                if (far > range + 400) {
                    continue;
                }
                long time = Files.getLastModifiedTime(f).toMillis();
                synchronized (read) {
                    long[] was = read.get(ChunkPos.asLong(rx, rz));
                    if (was != null && was[1] == time) {
                        continue;
                    }
                    waiting++;
                }
                jobs.add(new Job(rx, rz, far));
            }
        } catch (IOException | RuntimeException e) {
            Senrigan.LOG.debug("No land to read in {}", region, e);
        }
    }

    private void work() {
        try (FarDisk disk = new FarDisk()) {
            while (!closed) {
                Job j;
                try {
                    j = jobs.take();
                } catch (InterruptedException e) {
                    return;
                }
                try {
                    one(disk, j.x, j.z);
                } catch (IOException | RuntimeException e) {
                    if (closed) {
                        return;
                    }
                    Senrigan.LOG.warn("Can't read the land of {} {}", j.x, j.z, e);
                }
                synchronized (read) {
                    if (--waiting == 0) {
                        store.save();
                        save();
                    }
                }
            }
        }
    }

    private void one(FarDisk disk, int rx, int rz) throws IOException {
        Path f = region.resolve("r." + rx + "." + rz + ".mca");
        long key = ChunkPos.asLong(rx, rz), time = Files.getLastModifiedTime(f).toMillis(), now = System.currentTimeMillis() / 1000, after;
        synchronized (read) {
            long[] was = read.get(key);
            after = was == null ? 0 : was[0];
        }
        FarCell[] cells = disk.read(f, after, i -> {
            int x = rx * 32 + (i & 31), z = rz * 32 + (i >> 5);
            return !closed && (!here.holds(x, z) || !store.knows(x << 4, z << 4)); // (known from disk at least, until the near world stands there)
        });
        if (closed) {
            return;
        }
        int n = store.keepAll(rx, rz, cells);
        chunks += n;
        if (n > 0) {
            news.add(key);
        }
        synchronized (read) {
            read.put(key, new long[] {now - 1, time});
        }
    }

    /** The next file that brought something new ({@link ChunkPos} of its place), or Long.MIN_VALUE. */
    public long news() {
        Long r = news.poll();
        return r == null ? Long.MIN_VALUE : r;
    }

    /** Files still to read, and chunks that were news so far. */
    public int waiting() {
        return waiting;
    }

    public int chunks() {
        return chunks;
    }

    private void load() {
        if (!Files.exists(notes)) {
            return;
        }
        try (DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(Files.newInputStream(notes)))) {
            for (int n = in.readInt(); n > 0; n--) {
                read.put(in.readLong(), new long[] {in.readLong(), in.readLong()});
            }
        } catch (IOException e) {
            read.clear();
        }
    }

    private void save() {
        Path t = notes.resolveSibling("read.new");
        try {
            try (DataOutputStream out = new DataOutputStream(new java.io.BufferedOutputStream(Files.newOutputStream(t)))) {
                synchronized (read) {
                    out.writeInt(read.size());
                    for (var e : read.entrySet()) {
                        out.writeLong(e.getKey());
                        out.writeLong(e.getValue()[0]);
                        out.writeLong(e.getValue()[1]);
                    }
                }
            }
            Files.move(t, notes, StandardCopyOption.REPLACE_EXISTING);
        } catch (IOException e) {
            Senrigan.LOG.warn("Can't note which land was read in {}", notes, e);
        }
    }

    public void close() {
        closed = true;
        for (Thread t : workers) {
            t.interrupt();
        }
    }
}
