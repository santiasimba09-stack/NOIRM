package com.senrigan.far;

import java.util.Arrays;

/**
 * A square of far land: 32x32 columns and one more on every side, so faces at the edge are right. A column of level L is 2^L blocks
 * wide and is a list of runs from the top down. Heights are in steps of 2^L blocks from the bottom of the world.
 */
public final class FarTile {
    public static final int SIZE = 32, RIM = 1, SIDE = SIZE + 2 * RIM, LEVELS = 7, BOTTOM = -64;

    public final int level, x, z;
    /** Where each column's runs begin in {@link #runs}; one more entry than there are columns. */
    public final int[] start;
    public final long[] runs;
    /** Lowest and highest step anything is seen at. */
    public final int low, high;

    public FarTile(int level, int x, int z, int[] start, long[] runs) {
        this.level = level;
        this.x = x;
        this.z = z;
        this.start = start;
        this.runs = runs;
        int lo = Integer.MAX_VALUE, hi = 0;
        for (int c = 0; c + 1 < start.length; c++) {
            if (start[c] < start[c + 1]) {
                hi = Math.max(hi, top(runs[start[c]]));
                long last = runs[start[c + 1] - 1];
                lo = Math.min(lo, mat(last) == Mats.INSIDE ? top(last) : from(last));
            }
        }
        low = Math.min(lo, hi);
        high = hi;
    }

    /** One run: from (inclusive), top (exclusive), what it is made of, how much light falls on it (0 to 15). */
    public static long run(int from, int top, int mat, int light) {
        return from | (long) top << 10 | (long) mat << 20 | (long) light << 36;
    }

    public static int from(long r) {
        return (int) (r & 1023);
    }

    public static int top(long r) {
        return (int) (r >>> 10 & 1023);
    }

    public static int mat(long r) {
        return (int) (r >>> 20 & 0xFFFF);
    }

    public static int light(long r) {
        return (int) (r >>> 36 & 15);
    }

    /** The column at a place in the tile, -1 to 32. */
    public static int column(int i, int j) {
        return (j + RIM) * SIDE + i + RIM;
    }

    /** Blocks along one side. */
    public static int span(int level) {
        return SIZE << level;
    }

    public static long key(int level, int x, int z) {
        return (long) level << 58 | (x & 0x1FFFFFFFL) << 29 | z & 0x1FFFFFFFL;
    }

    /** Collects runs column by column. */
    public static final class Maker {
        private final int[] start = new int[SIDE * SIDE + 1];
        private long[] runs = new long[SIDE * SIDE * 4];
        private int n, c;

        /** Runs must come from the top down and not overlap; one like the last is joined to it. */
        public void add(int from, int top, int mat, int light) {
            if (from >= top) {
                return;
            }
            if (n > start[c]) {
                long p = runs[n - 1];
                if (from(p) == top && mat(p) == mat && light(p) == light) {
                    runs[n - 1] = run(from, top(p), mat, light);
                    return;
                }
            }
            if (n == runs.length) {
                runs = Arrays.copyOf(runs, n * 2);
            }
            runs[n++] = run(from, top, mat, light);
        }

        public void add(FarTile t, int column) {
            for (int i = t.start[column]; i < t.start[column + 1]; i++) {
                add(from(t.runs[i]), top(t.runs[i]), mat(t.runs[i]), light(t.runs[i]));
            }
        }

        public void next() {
            start[++c] = n;
        }

        public FarTile done(int level, int x, int z) {
            return new FarTile(level, x, z, start, Arrays.copyOf(runs, n));
        }
    }
}
