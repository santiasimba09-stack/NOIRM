package com.senrigan.far;

import com.senrigan.Senrigan;

import java.io.BufferedInputStream;
import java.io.BufferedOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * What has been seen of a world, kept on disk at every size of step, laid over what its plan says. A file holds 16x16 cells of one
 * level. When the files outgrow their share, the finest and oldest go first: the rough shape of a place stays.
 */
public final class FarStore implements FarSource {
    private static final int MAGIC = 0x53465631, EDGE = 16, HELD = 160;

    private static final class Region {
        final long key;
        final byte[][] cells = new byte[EDGE * EDGE][];
        final List<String> names = new ArrayList<>();
        final Map<Integer, Integer> numbers = new HashMap<>();
        int[] mats = new int[0];
        boolean dirty;

        Region(long key) {
            this.key = key;
        }

        int number(int mat) {
            return numbers.computeIfAbsent(mat, k -> {
                names.add(Mats.name(mat));
                return names.size() - 1;
            });
        }

        int mat(int number) {
            if (number >= mats.length) {
                int n = mats.length;
                mats = java.util.Arrays.copyOf(mats, names.size());
                for (int i = n; i < mats.length; i++) {
                    mats[i] = Mats.byName(names.get(i));
                }
            }
            return number < mats.length ? mats[number] : Mats.INSIDE;
        }
    }

    private final Path folder;
    private final FarSource plan;
    /** Regions that exist on disk or in memory. */
    private final Set<Long> there = ConcurrentHashMap.newKeySet();
    private final LinkedHashMap<Long, Region> held = new LinkedHashMap<>(64, .75f, true);

    /** @param plan what to show where nobody has been, or null for nothing */
    public FarStore(Path folder, FarSource plan) {
        this.folder = folder;
        this.plan = plan;
        try {
            Files.createDirectories(folder);
            try (var files = Files.newDirectoryStream(folder, "*.far")) {
                for (Path f : files) {
                    String[] p = f.getFileName().toString().split("\\.");
                    if (p.length == 4) {
                        there.add(FarTile.key(Integer.parseInt(p[0]), Integer.parseInt(p[1]), Integer.parseInt(p[2])));
                    }
                }
            }
        } catch (IOException | RuntimeException e) {
            Senrigan.LOG.warn("Can't read what was seen of this world in {}", folder, e);
        }
    }

    private Path file(long key) {
        return folder.resolve((key >>> 58) + "." + (key << 6 >> 35) + "." + (key << 35 >> 35) + ".far");
    }

    // ================================================================ showing

    @Override
    public FarTile make(int level, int tx, int tz) {
        int x0 = tx * FarTile.SIZE - 1, z0 = tz * FarTile.SIZE - 1, a = x0 >> 4, b = z0 >> 4;
        FarCell[] cells = new FarCell[16];
        boolean any = false;
        for (int j = 0; j < 4; j++) {
            for (int i = 0; i < 4; i++) {
                any |= (cells[j * 4 + i] = cell(level, a + i, b + j)) != null;
            }
        }
        FarTile base = plan == null ? null : plan.make(level, tx, tz);
        if (!any && base != null) {
            return base;
        }
        FarTile.Maker m = new FarTile.Maker();
        for (int j = -1; j <= FarTile.SIZE; j++) {
            for (int i = -1; i <= FarTile.SIZE; i++) {
                int x = x0 + 1 + i, z = z0 + 1 + j;
                FarCell c = cells[((z >> 4) - b) * 4 + (x >> 4) - a];
                if (c != null && c.knows(x & 15, z & 15)) {
                    int k = (z & 15) * 16 + (x & 15);
                    for (int r = c.start[k]; r < c.start[k + 1]; r++) {
                        long run = c.runs[r];
                        m.add(FarTile.from(run), FarTile.top(run), FarTile.mat(run), FarTile.light(run));
                    }
                } else if (base != null) {
                    m.add(base, FarTile.column(i, j));
                }
                m.next();
            }
        }
        return m.done(level, tx, tz);
    }

    /** Whether somebody has been at a place. */
    public boolean knows(int x, int z) {
        long key = FarTile.key(0, x >> 8, z >> 8);
        if (!there.contains(key)) {
            return false;
        }
        Region r = region(key);
        synchronized (r) {
            return r.cells[(z >> 4 & 15) * EDGE + (x >> 4 & 15)] != null;
        }
    }

    /** A cell as it was last seen, or null. */
    public FarCell cell(int level, int x, int z) {
        long key = FarTile.key(level, x >> 4, z >> 4);
        if (!there.contains(key)) {
            return null;
        }
        Region r = region(key);
        synchronized (r) {
            byte[] c = r.cells[(z & 15) * EDGE + (x & 15)];
            if (c == null) {
                return null;
            }
            try {
                return FarCell.unpack(c, r::mat);
            } catch (IOException e) {
                r.cells[(z & 15) * EDGE + (x & 15)] = null;
                return null;
            }
        }
    }

    // ================================================================ remembering

    /** Takes in a freshly seen piece of land (level 0, a chunk). Returns whether it looks different from before. */
    public boolean keep(int x, int z, FarCell seen) {
        FarCell c = seen;
        synchronized (turn(x >> WHOLE, z >> WHOLE)) {
            for (int level = 0; level <= WHOLE; level++) {
                if (level > 0) {
                    c = FarCell.coarser(cell(level, x >> 1, z >> 1), c, x & 1, z & 1);
                    x >>= 1;
                    z >>= 1;
                }
                if (!put(level, x, z, c)) {
                    return level > 0;
                }
            }
        }
        over(x, z, c);
        return true;
    }

    /** At this level one cell is as large as one of the game's files. */
    private static final int WHOLE = 5;
    private final Object[] turns = java.util.stream.Stream.generate(Object::new).limit(16).toArray();

    /** Whoever writes about a square of 512 blocks has it alone meanwhile. */
    private Object turn(int rx, int rz) {
        return turns[(rx & 3) * 4 + (rz & 3)];
    }

    /** The levels above a whole file. */
    private void over(int x, int z, FarCell c) {
        synchronized (turns) {
            for (int level = WHOLE + 1; level < FarTile.LEVELS; level++) {
                c = FarCell.coarser(cell(level, x >> 1, z >> 1), c, x & 1, z & 1);
                x >>= 1;
                z >>= 1;
                if (!put(level, x, z, c)) {
                    return;
                }
            }
        }
    }

    /**
     * Takes in a whole file of the game at once (32x32 chunks, null where there is nothing new). Every size of step is worked out once,
     * not once for each chunk. Returns how many look different from before.
     */
    public int keepAll(int rx, int rz, FarCell[] seen) {
        int news = 0, n = FarDisk.EDGE;
        FarCell[] fine = seen;
        FarCell whole;
        synchronized (turn(rx, rz)) {
            for (int i = 0; i < fine.length; i++) {
                if (fine[i] != null) {
                    if (put(0, rx * n + i % n, rz * n + i / n, fine[i])) {
                        news++;
                    } else {
                        fine[i] = null;
                    }
                }
            }
            for (int level = 1; level <= WHOLE; level++) {
                n >>= 1;
                FarCell[] next = new FarCell[n * n];
                for (int i = 0; i < next.length; i++) {
                    int a = (i / n) * 2 * (n * 2) + i % n * 2;
                    FarCell p = fine[a], q = fine[a + 1], r = fine[a + n * 2], s = fine[a + n * 2 + 1];
                    if (p == null && q == null && r == null && s == null) {
                        continue;
                    }
                    int x = rx * n + i % n, z = rz * n + i / n;
                    next[i] = FarCell.coarser(p != null && q != null && r != null && s != null ? null : cell(level, x, z), p, q, r, s);
                    put(level, x, z, next[i]);
                }
                fine = next;
            }
            whole = fine[0];
        }
        if (whole != null) {
            over(rx, rz, whole);
        }
        return news;
    }

    private boolean put(int level, int x, int z, FarCell c) {
        long key = FarTile.key(level, x >> 4, z >> 4);
        there.add(key);
        Region r = region(key);
        boolean news = pack(r, (z & 15) * EDGE + (x & 15), c);
        if (news) {
            synchronized (held) { // another thread may have put it away a moment ago
                held.putIfAbsent(key, r);
            }
        }
        return news;
    }

    private static boolean pack(Region r, int at, FarCell c) {
        synchronized (r) {
            byte[] packed = c.pack(r::number);
            if (java.util.Arrays.equals(packed, r.cells[at])) {
                return false;
            }
            r.cells[at] = packed;
            r.dirty = true;
            return true;
        }
    }

    private Region region(long key) {
        List<Region> out = null;
        Region r;
        synchronized (held) {
            r = held.get(key);
            if (r != null) {
                return r;
            }
            r = load(key);
            held.put(key, r);
            if (held.size() > HELD) {
                out = new ArrayList<>();
                var it = held.values().iterator();
                while (held.size() - out.size() > HELD * 3 / 4) {
                    out.add(it.next());
                }
                for (Region o : out) { // written before it is forgotten, so nobody reads the old file in between
                    save(o);
                    held.remove(o.key);
                }
            }
        }
        return r;
    }

    private Region load(long key) {
        Region r = new Region(key);
        Path f = file(key);
        if (!Files.exists(f)) {
            return r;
        }
        try (DataInputStream in = new DataInputStream(new BufferedInputStream(Files.newInputStream(f), 1 << 16))) {
            if (in.readInt() != MAGIC) {
                return r;
            }
            int n = in.readInt();
            for (int i = 0; i < n; i++) {
                r.names.add(in.readUTF());
            }
            for (int i = 0; i < n; i++) {
                r.numbers.putIfAbsent(r.mat(i), i);
            }
            for (int i = 0; i < r.cells.length; i++) {
                int len = in.readInt();
                if (len > 0 && len < 1 << 20) {
                    r.cells[i] = in.readNBytes(len);
                }
            }
        } catch (IOException | RuntimeException e) {
            Senrigan.LOG.warn("What was seen in {} can't be read and starts anew", f, e);
        }
        return r;
    }

    private void save(Region r) {
        synchronized (r) {
            if (!r.dirty) {
                return;
            }
            Path f = file(r.key), t = f.resolveSibling(f.getFileName() + ".new");
            try {
                try (DataOutputStream out = new DataOutputStream(new BufferedOutputStream(Files.newOutputStream(t), 1 << 16))) {
                    out.writeInt(MAGIC);
                    out.writeInt(r.names.size());
                    for (String s : r.names) {
                        out.writeUTF(s);
                    }
                    for (byte[] c : r.cells) {
                        out.writeInt(c == null ? 0 : c.length);
                        if (c != null) {
                            out.write(c);
                        }
                    }
                }
                Files.move(t, f, StandardCopyOption.REPLACE_EXISTING);
                r.dirty = false;
            } catch (IOException e) {
                Senrigan.LOG.warn("Can't write down what was seen in {}", f, e);
            }
        }
    }

    /** Writes everything new to disk. */
    public void save() {
        List<Region> all;
        synchronized (held) {
            all = new ArrayList<>(held.values());
        }
        all.forEach(this::save);
    }

    /** Makes room when the files have outgrown their share: the finest go first, among those the ones seen longest ago. */
    public void tidy(long most) {
        record Old(Path file, int level, long time, long size) {}
        List<Old> all = new ArrayList<>();
        long sum = 0;
        try (var files = Files.newDirectoryStream(folder, "*.far")) {
            for (Path f : files) {
                Old o = new Old(f, f.getFileName().toString().charAt(0) - '0', Files.getLastModifiedTime(f).toMillis(), Files.size(f));
                all.add(o);
                sum += o.size;
            }
            all.sort(Comparator.comparingInt((Old o) -> o.level).thenComparingLong(o -> o.time));
            for (Old o : all) {
                if (sum <= most) {
                    return;
                }
                String[] p = o.file.getFileName().toString().split("\\.");
                long key = FarTile.key(o.level, Integer.parseInt(p[1]), Integer.parseInt(p[2]));
                synchronized (held) {
                    held.remove(key);
                    there.remove(key);
                    Files.deleteIfExists(o.file);
                }
                sum -= o.size;
            }
        } catch (IOException | RuntimeException e) {
            Senrigan.LOG.warn("Can't tidy {}", folder, e);
        }
    }
}
