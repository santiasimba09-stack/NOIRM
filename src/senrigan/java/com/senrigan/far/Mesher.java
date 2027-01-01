package com.senrigan.far;

import java.util.Arrays;

/**
 * Turns a tile into faces, merged as far as they are alike. A face is eight bytes: where it is in its cube of 32 steps (5 bits each), how
 * wide and high (5 each), which way it looks (3), its material (16), the number of its cube on the graphics card (16, filled in when it
 * is sent there) and the light on it (4).
 */
public final class Mesher {
    /** Which way a face looks. */
    public static final int UP = 0, DOWN = 1, WEST = 2, EAST = 3, NORTH = 4, SOUTH = 5, SIDES = 6;
    public static final int CUBE_SHIFT = 44;
    private static final int N = FarTile.SIZE;
    /** At the edge of a tile a side goes this many steps deeper, so a coarser neighbour leaves no crack. */
    private static final int SKIRT = 2;

    /** The faces of a tile, sorted by cube (from the bottom up) and then by side. */
    public static final class Mesh {
        /** The tile's level and place, and the lowest and highest step seen in it (the tile itself isn't kept). */
        public final int level, x, z, bottom, top;
        /** Null once they are on the card: thousands of tiles stay, and nobody reads them again. */
        public long[] faces;
        /** Lowest cube, how many, and where each cube's sides begin in {@link #faces} (one more at the end). */
        public final int low, cubes;
        public final int[] first;

        Mesh(FarTile tile, long[] faces, int low, int cubes, int[] first) {
            level = tile.level;
            x = tile.x;
            z = tile.z;
            bottom = tile.low;
            top = tile.high;
            this.faces = faces;
            this.low = low;
            this.cubes = cubes;
            this.first = first;
        }
    }

    private static long face(int x, int y, int z, int w, int h, int side, int mat, int light) {
        return x | (long) y << 5 | (long) z << 10 | (long) (w - 1) << 15 | (long) (h - 1) << 20 | (long) side << 25 | (long) mat << 28 | (long) light << 60;
    }

    private long[] out = new long[4096];
    private int[] group = new int[4096];
    private int n;

    private void put(int cube, long f) {
        if (n == out.length) {
            out = Arrays.copyOf(out, n * 2);
            group = Arrays.copyOf(group, n * 2);
        }
        out[n] = f;
        group[n++] = cube * SIDES + (int) (f >>> 25 & 7);
    }

    public Mesh mesh(FarTile t) {
        n = 0;
        flats(t, true);
        if (t.level <= 2) {
            flats(t, false);
        }
        for (int side = WEST; side <= SOUTH; side++) {
            walls(t, side);
        }
        int lo = Integer.MAX_VALUE, hi = -1;
        for (int i = 0; i < n; i++) {
            lo = Math.min(lo, group[i] / SIDES);
            hi = Math.max(hi, group[i] / SIDES);
        }
        if (n == 0) {
            return new Mesh(t, new long[0], 0, 0, new int[1]);
        }
        int cubes = hi - lo + 1;
        int[] first = new int[cubes * SIDES + 1];
        for (int i = 0; i < n; i++) {
            first[group[i] - lo * SIDES + 1]++;
        }
        for (int i = 1; i < first.length; i++) {
            first[i] += first[i - 1];
        }
        int[] at = first.clone();
        long[] sorted = new long[n];
        for (int i = 0; i < n; i++) {
            sorted[at[group[i] - lo * SIDES]++] = out[i];
        }
        return new Mesh(t, sorted, lo, cubes, first);
    }

    // ================================================================ tops and undersides

    private void flats(FarTile t, boolean up) {
        boolean[] done = new boolean[t.runs.length];
        for (int z = 0; z < N; z++) {
            for (int x = 0; x < N; x++) {
                int c = FarTile.column(x, z);
                for (int r = t.start[c]; r < t.start[c + 1]; r++) {
                    if (done[r] || !open(t, c, r, up)) {
                        continue;
                    }
                    long run = t.runs[r];
                    int y = up ? FarTile.top(run) - 1 : FarTile.from(run), mat = FarTile.mat(run), light = FarTile.light(run), w = 1, d = 1;
                    while (x + w < N && like(t, FarTile.column(x + w, z), y, mat, light, up, done) >= 0) {
                        w++;
                    }
                    grow:
                    while (z + d < N) {
                        for (int i = 0; i < w; i++) {
                            if (like(t, FarTile.column(x + i, z + d), y, mat, light, up, done) < 0) {
                                break grow;
                            }
                        }
                        d++;
                    }
                    for (int j = 0; j < d; j++) {
                        for (int i = 0; i < w; i++) {
                            done[like(t, FarTile.column(x + i, z + j), y, mat, light, up, done)] = true;
                        }
                    }
                    put(y >> 5, face(x, y & 31, z, w, d, up ? UP : DOWN, mat, light));
                }
            }
        }
    }

    private static boolean open(FarTile t, int c, int r, boolean up) {
        long run = t.runs[r];
        if (up) {
            return r == t.start[c] || FarTile.from(t.runs[r - 1]) > FarTile.top(run);
        }
        return FarTile.from(run) > 0 && (r + 1 == t.start[c + 1] || FarTile.top(t.runs[r + 1]) < FarTile.from(run));
    }

    /** The run of a column that has the same open face at a height, or -1. */
    private static int like(FarTile t, int c, int y, int mat, int light, boolean up, boolean[] done) {
        for (int r = t.start[c]; r < t.start[c + 1]; r++) {
            long run = t.runs[r];
            int at = up ? FarTile.top(run) - 1 : FarTile.from(run);
            if (at == y) {
                return !done[r] && FarTile.mat(run) == mat && FarTile.light(run) == light && open(t, c, r, up) ? r : -1;
            }
            if (FarTile.top(run) <= y) {
                return -1;
            }
        }
        return -1;
    }

    // ================================================================ walls

    /** Strips of the last column that a like one may join: from, top, material and light, where it began. */
    private final int[] sFrom = new int[2048], sTop = new int[2048], sMat = new int[2048], sLight = new int[2048], sAt = new int[2048], sLast = new int[2048];

    private void walls(FarTile t, int side) {
        boolean x = side == WEST || side == EAST;
        int step = side == WEST || side == NORTH ? -1 : 1;
        for (int a = 0; a < N; a++) {
            boolean edge = step < 0 ? a == 0 : a == N - 1;
            int held = 0;
            for (int b = 0; b < N; b++) {
                int c = x ? FarTile.column(a, b) : FarTile.column(b, a), o = x ? FarTile.column(a + step, b) : FarTile.column(b, a + step);
                int before = held, q = t.start[o], end = t.start[o + 1];
                for (int r = t.start[c]; r < t.start[c + 1]; r++) {
                    long run = t.runs[r];
                    int from = FarTile.from(run), top = FarTile.top(run), mat = FarTile.mat(run), light = FarTile.light(run);
                    // what of this run does the column beside it leave open?
                    while (q < end && FarTile.from(t.runs[q]) >= top) {
                        q++;
                    }
                    int y = top;
                    for (int k = q; y > from; k++) {
                        int over = k < end ? FarTile.top(t.runs[k]) : 0, under = k < end ? FarTile.from(t.runs[k]) : 0;
                        int stop = Math.max(from, Math.min(y, over));
                        if (stop < y) {
                            held = strip(side, a, b, stop, y, mat, light, held, before);
                        }
                        if (edge && k < end && stop > from) {
                            // closed here, but the neighbour may be drawn coarser
                            int deep = Math.max(from, Math.max(under, stop - SKIRT));
                            boolean surface = k == t.start[o] || FarTile.from(t.runs[k - 1]) > over;
                            if (surface && deep < stop) {
                                held = strip(side, a, b, deep, stop, mat, light, held, before);
                            }
                        }
                        if (k >= end) {
                            break;
                        }
                        y = Math.min(y, under);
                    }
                }
                // what nobody continued is finished
                int kept = 0;
                for (int i = 0; i < held; i++) {
                    if (sLast[i] == b) {
                        sFrom[kept] = sFrom[i];
                        sTop[kept] = sTop[i];
                        sMat[kept] = sMat[i];
                        sLight[kept] = sLight[i];
                        sAt[kept] = sAt[i];
                        sLast[kept++] = b;
                    } else {
                        wall(side, a, i);
                    }
                }
                held = kept;
            }
            for (int i = 0; i < held; i++) {
                wall(side, a, i);
            }
        }
    }

    /** Joins a strip to one of the column before, or opens a new one. */
    private int strip(int side, int a, int b, int from, int top, int mat, int light, int held, int before) {
        for (int i = 0; i < before; i++) {
            if (sLast[i] == b - 1 && sTop[i] == top && sFrom[i] == from && sMat[i] == mat && sLight[i] == light) {
                sLast[i] = b;
                return held;
            }
        }
        if (held == sFrom.length) {
            return held;
        }
        sFrom[held] = from;
        sTop[held] = top;
        sMat[held] = mat;
        sLight[held] = light;
        sAt[held] = b;
        sLast[held] = b;
        return held + 1;
    }

    private void wall(int side, int a, int i) {
        boolean x = side == WEST || side == EAST;
        int w = sLast[i] - sAt[i] + 1;
        for (int y = sFrom[i]; y < sTop[i]; ) {
            int h = Math.min(sTop[i], (y >> 5) + 1 << 5) - y;
            put(y >> 5, face(x ? a : sAt[i], y & 31, x ? sAt[i] : a, w, h, side, sMat[i], sLight[i]));
            y += h;
        }
    }
}
