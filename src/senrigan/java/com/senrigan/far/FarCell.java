package com.senrigan.far;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.Arrays;
import java.util.function.IntUnaryOperator;
import java.util.zip.Deflater;
import java.util.zip.DeflaterOutputStream;
import java.util.zip.InflaterInputStream;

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

    /** Squeezes a cell. Materials are written as numbers of the file's own list. */
    byte[] pack(IntUnaryOperator number) throws IOException {
        ByteArrayOutputStream bytes = new ByteArrayOutputStream(1024);
        Deflater d = new Deflater(6, true);
        try (DataOutputStream out = new DataOutputStream(new DeflaterOutputStream(bytes, d, 2048))) {
            // like beside like: first how many runs, then tops, lengths, materials, lights
            for (int c = 0; c < SIZE * SIZE; c++) {
                small(out, start[c + 1] - start[c]);
            }
            int last = 0;
            for (int c = 0; c < SIZE * SIZE; c++) {
                for (int r = start[c]; r < start[c + 1]; r++) {
                    int top = FarTile.top(runs[r]), at = r == start[c] ? last : FarTile.from(runs[r - 1]);
                    small(out, top - at << 1 ^ top - at >> 31);
                    if (r == start[c]) {
                        last = top;
                    }
                }
            }
            for (long r : runs) {
                small(out, FarTile.top(r) - FarTile.from(r));
            }
            for (long r : runs) {
                small(out, number.applyAsInt(FarTile.mat(r)));
            }
            for (long r : runs) {
                out.writeByte(FarTile.light(r));
            }
        } finally {
            d.end();
        }
        return bytes.toByteArray();
    }

    static FarCell unpack(byte[] packed, IntUnaryOperator mat) throws IOException {
        java.util.zip.Inflater inflater = new java.util.zip.Inflater(true);
        try (DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(new InflaterInputStream(new ByteArrayInputStream(packed), inflater, 1024), 2048))) {
            int[] start = new int[SIZE * SIZE + 1];
            for (int c = 0; c < SIZE * SIZE; c++) {
                start[c + 1] = start[c] + small(in);
            }
            int n = start[SIZE * SIZE], last = 0;
            if (n > SIZE * SIZE * HIGH) {
                throw new IOException("Too many runs");
            }
            int[] tops = new int[n], from = new int[n], mats = new int[n];
            int[] step = new int[n];
            for (int r = 0; r < n; r++) {
                int v = small(in);
                step[r] = v >>> 1 ^ -(v & 1);
            }
            for (int r = 0; r < n; r++) {
                from[r] = small(in);
            }
            for (int c = 0; c < SIZE * SIZE; c++) {
                for (int r = start[c]; r < start[c + 1]; r++) {
                    tops[r] = step[r] + (r == start[c] ? last : from[r - 1]);
                    from[r] = tops[r] - from[r];
                    if (r == start[c]) {
                        last = tops[r];
                    }
                    if (from[r] < 0 || tops[r] > 1023) {
                        throw new IOException("Bad run");
                    }
                }
            }
            for (int r = 0; r < n; r++) {
                mats[r] = mat.applyAsInt(small(in));
            }
            long[] runs = new long[n];
            for (int r = 0; r < n; r++) {
                runs[r] = FarTile.run(from[r], tops[r], mats[r], in.readByte() & 15);
            }
            return new FarCell(start, runs);
        } finally {
            inflater.end();
        }
    }

    static void small(DataOutputStream out, int v) throws IOException {
        for (; (v & ~127) != 0; v >>>= 7) {
            out.writeByte(v & 127 | 128);
        }
        out.writeByte(v);
    }

    static int small(DataInputStream in) throws IOException {
        int v = 0;
        for (int s = 0; s < 35; s += 7) {
            int b = in.readByte();
            v |= (b & 127) << s;
            if (b >= 0) {
                return v;
            }
        }
        throw new IOException("Bad number");
    }

    // ================================================================ one size up

    /**
     * A cell with steps twice as wide, a quarter of it drawn anew from a finer one.
     *
     * @param was the coarse cell so far, or null
     * @param qx  which quarter (0 or 1)
     */
    static FarCell coarser(FarCell was, FarCell fine, int qx, int qz) {
        Maker m = new Maker();
        int[] mat = new int[HIGH / 2 + 2], light = new int[mat.length], votes = new int[mat.length], best = new int[mat.length];
        for (int j = 0; j < SIZE; j++) {
            for (int i = 0; i < SIZE; i++) {
                if (i >> 3 == qx && j >> 3 == qz) {
                    merge(m, fine, (i & 7) * 2, (j & 7) * 2, mat, light, votes, best);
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

    private static void merge(Maker m, FarCell f, int x, int z, int[] mat, int[] light, int[] votes, int[] best) {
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
        high = Math.min(high, mat.length - 1);
        Arrays.fill(votes, 0, high + 1, 0);
        Arrays.fill(best, 0, high + 1, 0);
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
                    if (weight > best[v]) {
                        best[v] = weight;
                        mat[v] = is;
                    }
                    light[v] = Math.max(light[v], l);
                }
            }
        }
        int need = Math.max(1, (known * 2 * 3 + 7) / 8);
        for (int v = high - 1; v >= 0; v--) {
            if (votes[v] >= need) {
                m.add(v, v + 1, mat[v], light[v]);
            }
        }
    }
}
