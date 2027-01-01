package com.senrigan.far;

import java.io.IOException;
import java.util.Arrays;
import java.util.function.IntUnaryOperator;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/** 16x16 columns of land that somebody has seen, at one size of step. A column without runs hasn't been seen. */
public final class FarCell {
    public static final int SIZE = 16;
    static final int HIGH = 576;

    final int[] start;
    final long[] runs;

    FarCell(int[] start, long[] runs) {
        this.start = start;
        this.runs = runs;
    }

    boolean knows(int i, int j) {
        int c = j * SIZE + i;
        return start[c] < start[c + 1];
    }

    /** Collects a cell's runs, column by column, from the top down. */
    public static final class Maker {
        private final int[] start = new int[SIZE * SIZE + 1];
        private long[] runs = new long[SIZE * SIZE * 6];
        private int n, c;

        public void add(int from, int top, int mat, int light) {
            if (from >= top) {
                return;
            }
            if (n > start[c]) {
                long p = runs[n - 1];
                if (FarTile.from(p) == top && FarTile.mat(p) == mat && (FarTile.light(p) == light || mat == Mats.INSIDE)) {
                    runs[n - 1] = FarTile.run(from, FarTile.top(p), mat, FarTile.light(p));
                    return;
                }
            }
            if (n == runs.length) {
                runs = Arrays.copyOf(runs, n * 2);
            }
            runs[n++] = FarTile.run(from, top, mat, light);
        }

        public void next() {
            start[++c] = n;
        }

        public FarCell done() {
            return new FarCell(start, Arrays.copyOf(runs, n));
        }
    }

    // ================================================================ on disk

    /** Each thread's own paper and tools for squeezing. */
    private static final class Desk {
        final Deflater in = new Deflater(4, true);
        final Inflater out = new Inflater(true);
        byte[] plain = new byte[1 << 14], tight = new byte[1 << 13];
        int at, end;

        void small(int v) {
            for (; (v & ~127) != 0; v >>>= 7) {
                plain[at++] = (byte) (v & 127 | 128);
            }
            plain[at++] = (byte) v;
        }

        int small() throws IOException {
            int v = 0;
            for (int s = 0; s < 35; s += 7) {
                if (at >= end) {
                    break;
                }
                int b = plain[at++];
                v |= (b & 127) << s;
                if (b >= 0) {
                    return v;
                }
            }
            throw new IOException("Bad number");
        }
    }

    private static final ThreadLocal<Desk> DESK = ThreadLocal.withInitial(Desk::new);

    /** Squeezes a cell. Materials are written as numbers of the file's own list. */
    byte[] pack(IntUnaryOperator number) {
        Desk d = DESK.get();
        int most = SIZE * SIZE * 3 + runs.length * 12;
        if (d.plain.length < most) {
            d.plain = new byte[most * 2];
        }
        d.at = 0;
        // like beside like: first how many runs, then tops, lengths, materials, lights
        for (int c = 0; c < SIZE * SIZE; c++) {
            d.small(start[c + 1] - start[c]);
        }
        int last = 0;
        for (int c = 0; c < SIZE * SIZE; c++) {
            for (int r = start[c]; r < start[c + 1]; r++) {
                int top = FarTile.top(runs[r]), at = r == start[c] ? last : FarTile.from(runs[r - 1]);
                d.small(top - at << 1 ^ top - at >> 31);
                if (r == start[c]) {
                    last = top;
                }
            }
        }
        for (long r : runs) {
            d.small(FarTile.top(r) - FarTile.from(r));
        }
        int was = -1, is = 0;
        for (long r : runs) {
            if (FarTile.mat(r) != was) {
                was = FarTile.mat(r);
                is = number.applyAsInt(was);
            }
            d.small(is);
        }
        for (long r : runs) {
            d.plain[d.at++] = (byte) FarTile.light(r);
        }
        d.in.reset();
        d.in.setInput(d.plain, 0, d.at);
        d.in.finish();
        int n = 0;
        while (!d.in.finished()) {
            if (n == d.tight.length) {
                d.tight = Arrays.copyOf(d.tight, n * 2);
            }
            n += d.in.deflate(d.tight, n, d.tight.length - n);
        }
        return Arrays.copyOf(d.tight, n);
    }

    static FarCell unpack(byte[] packed, IntUnaryOperator mat) throws IOException {
        Desk d = DESK.get();
        d.out.reset();
        d.out.setInput(packed);
        int m = 0;
        try {
            while (!d.out.finished()) {
                if (m == d.plain.length) {
                    d.plain = Arrays.copyOf(d.plain, m * 2);
                }
                int got = d.out.inflate(d.plain, m, d.plain.length - m);
                if (got == 0 && !d.out.finished() && m < d.plain.length || m > 1 << 23) {
                    throw new IOException("Cut short");
                }
                m += got;
            }
        } catch (java.util.zip.DataFormatException e) {
            throw new IOException(e);
        }
        d.at = 0;
        d.end = m;
        int[] start = new int[SIZE * SIZE + 1];
        for (int c = 0; c < SIZE * SIZE; c++) {
            start[c + 1] = start[c] + d.small();
        }
        int n = start[SIZE * SIZE], last = 0;
        if (n < 0 || n > SIZE * SIZE * HIGH) {
            throw new IOException("Too many runs");
        }
        long[] runs = new long[n];
        for (int r = 0; r < n; r++) {
            int v = d.small();
            runs[r] = v >>> 1 ^ -(v & 1);
        }
        for (int c = 0; c < SIZE * SIZE; c++) {
            for (int r = start[c]; r < start[c + 1]; r++) {
                int top = (int) runs[r] + (r == start[c] ? last : FarTile.from(runs[r - 1])), from = top - d.small();
                if (r == start[c]) {
                    last = top;
                }
                if (from < 0 || top > 1023 || from > top) {
                    throw new IOException("Bad run");
                }
                runs[r] = FarTile.run(from, top, 0, 0);
            }
        }
        int was = -1, is = 0;
        for (int r = 0; r < n; r++) {
            int v = d.small();
            if (v != was) {
                was = v;
                is = mat.applyAsInt(v);
            }
            runs[r] |= (long) is << 20;
        }
        if (d.at + n > m) {
            throw new IOException("Cut short");
        }
        for (int r = 0; r < n; r++) {
            runs[r] |= (long) (d.plain[d.at++] & 15) << 36;
        }
        return new FarCell(start, runs);
    }

    // ================================================================ one size up

    /**
     * A cell with steps twice as wide, a quarter of it drawn anew from a finer one.
     *
     * @param was the coarse cell so far, or null
     * @param qx  which quarter (0 or 1)
     */
    static FarCell coarser(FarCell was, FarCell fine, int qx, int qz) {
        return coarser(was, qx + 2 * qz == 0 ? fine : null, qx + 2 * qz == 1 ? fine : null, qx + 2 * qz == 2 ? fine : null, qx + 2 * qz == 3 ? fine : null);
    }

    /** So many different things in a step of eight blocks are listened to. */
    private static final int SAY = 5;

    /** The same with all four quarters at hand; what is null stays as it was. */
    static FarCell coarser(FarCell was, FarCell a, FarCell b, FarCell c0, FarCell d) {
        Maker m = new Maker();
        int[] light = new int[HIGH / 2 + 2], votes = new int[light.length];
        long[] said = new long[light.length * SAY];
        for (int j = 0; j < SIZE; j++) {
            for (int i = 0; i < SIZE; i++) {
                FarCell fine = j < 8 ? i < 8 ? a : b : i < 8 ? c0 : d;
                if (fine != null) {
                    merge(m, fine, (i & 7) * 2, (j & 7) * 2, said, light, votes);
                } else if (was != null) {
                    int c = j * SIZE + i;
                    for (int r = was.start[c]; r < was.start[c + 1]; r++) {
                        long run = was.runs[r];
                        m.add(FarTile.from(run), FarTile.top(run), FarTile.mat(run), FarTile.light(run));
                    }
                }
                m.next();
            }
        }
        return m.done();
    }

    private static void merge(Maker m, FarCell f, int x, int z, long[] said, int[] light, int[] votes) {
        int known = 0, high = 0;
        for (int q = 0; q < 4; q++) {
            int c = (z + (q >> 1)) * SIZE + x + (q & 1);
            if (f.start[c] < f.start[c + 1]) {
                known++;
                high = Math.max(high, FarTile.top(f.runs[f.start[c]]) + 1 >> 1);
            }
        }
        if (known == 0) {
            return;
        }
        high = Math.min(high, light.length - 1);
        Arrays.fill(votes, 0, high + 1, 0);
        Arrays.fill(said, 0, (high + 1) * SAY, 0);
        Arrays.fill(light, 0, high + 1, 0);
        for (int q = 0; q < 4; q++) {
            int c = (z + (q >> 1)) * SIZE + x + (q & 1);
            for (int r = f.start[c]; r < f.start[c + 1]; r++) {
                long run = f.runs[r];
                int from = FarTile.from(run), top = Math.min(FarTile.top(run), high * 2), is = FarTile.mat(run), l = FarTile.light(run);
                for (int y = from; y < top; y++) {
                    int v = y >> 1;
                    votes[v]++;
                    // what lies open on top speaks loudest, the dark inside hardly
                    int weight = is == Mats.INSIDE ? 1 : y == top - 1 ? 8 + (y & 1) : 2 + (y & 1);
                    for (int k = v * SAY, end = k + SAY; k < end; k++) { // what most of it is made of, not what shouts once
                        if (said[k] == 0) {
                            said[k] = (long) is << 32 | weight;
                            break;
                        } else if ((int) (said[k] >>> 32) == is) {
                            said[k] += weight;
                            break;
                        }
                    }
                    light[v] = Math.max(light[v], l);
                }
            }
        }
        int need = Math.max(1, (known * 2 * 3 + 7) / 8);
        for (int v = high - 1; v >= 0; v--) {
            if (votes[v] >= need) {
                long most = said[v * SAY];
                for (int k = v * SAY + 1; k < v * SAY + SAY; k++) {
                    if ((int) said[k] > (int) most) {
                        most = said[k];
                    }
                }
                m.add(v, v + 1, (int) (most >>> 32), light[v]);
            }
        }
    }
}
