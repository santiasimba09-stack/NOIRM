package com.senrigan.atlas;

import java.util.Arrays;

/**
 * One tile of the world seen from above, worked out once from the seed: 32 x 32 km, a height every 32 blocks, the regions
 * and lands, and every river. Land never crosses a tile's edge (there is always sea), so tiles need nothing from each other.
 * All positions here are blocks from the tile's north-west corner.
 */
public final class Atlas {
    public static final int N = 1024, CELL = 32, SIZE = N * CELL;
    /** The first dry height: the sea's top block is one lower. */
    public static final double SEA = 63;

    public final long seed;
    public final int tx, tz;
    /** Ground height, how mountainous (0 to 1), how far inland (above 0 is land) and how much water runs through. */
    public final float[] height = new float[N * N], rough = new float[N * N], shore = new float[N * N];
    float[] water;
    char shape;
    public Region[] regions;
    /** How many lands the tile has; the first regions are their hearts, in order. */
    public int lands;
    public Rivers rivers;

    private static final int G = 128, GC = SIZE / G;
    private int[][] near;
    private final Noise2 bend;

    public Atlas(long seed, int tx, int tz) {
        this.seed = seed;
        this.tx = tx;
        this.tz = tz;
        bend = new Noise2(Rand.hash(seed, tx, tz, 3));
        new AtlasMaker(this).make();
    }

    public char shape() {
        return shape;
    }

    // ================================================================ regions

    /** Who a spot belongs to. */
    public static final class Own {
        /** The region here, the nearest other region, and the nearest region of another land (or -1). */
        public int region, next, other;
        /** Blocks to the border with each of those (half the difference of the distances). */
        public double edge, border;
    }

    void index() {
        near = new int[G * G][];
        double half = GC * Math.sqrt(.5);
        double[] d = new double[regions.length];
        int[] list = new int[regions.length];
        for (int j = 0; j < G; j++) {
            for (int i = 0; i < G; i++) {
                double x = (i + .5) * GC, z = (j + .5) * GC, low = 1e9;
                for (int r = 0; r < d.length; r++) {
                    d[r] = Math.hypot(regions[r].x - x, regions[r].z - z);
                    low = Math.min(low, d[r]);
                }
                // whoever can be nearest anywhere in the square, or near enough to matter for a border 900 blocks off
                int c = 0;
                for (int r = 0; r < d.length; r++) {
                    if (d[r] <= low + 2 * half + 1800) {
                        list[c++] = r;
                    }
                }
                near[j * G + i] = Arrays.copyOf(list, c);
            }
        }
    }

    private double bendX(double x, double z) {
        return x + 420 * bend.at(x / 1500, z / 1500) + 130 * bend.at(x / 430 + 9, z / 430);
    }

    private double bendZ(double x, double z) {
        return z + 420 * bend.at(x / 1500 + 77, z / 1500 - 31) + 130 * bend.at(x / 430, z / 430 + 40);
    }

    public int regionAt(double x, double z) {
        double bx = bendX(x, z), bz = bendZ(x, z), low = 1e18;
        int best = 0;
        for (int r : near[cell(bz) * G + cell(bx)]) {
            double dx = regions[r].x - bx, dz = regions[r].z - bz, d = dx * dx + dz * dz;
            if (d < low) {
                low = d;
                best = r;
            }
        }
        return best;
    }

    private static int cell(double v) {
        return Math.max(0, Math.min(G - 1, (int) (v / GC)));
    }

    /** Blocks to the nearest border between regions. */
    double edgeAt(double x, double z) {
        return own(x, z, new Own()).edge;
    }

    public Own own(double x, double z, Own o) {
        double bx = bendX(x, z), bz = bendZ(x, z);
        double d1 = 1e18, d2 = 1e18, d3 = 1e18;
        int a = 0, b = -1, c = -1;
        int[] list = near[cell(bz) * G + cell(bx)];
        for (int r : list) {
            double dx = regions[r].x - bx, dz = regions[r].z - bz, d = dx * dx + dz * dz;
            if (d < d1) {
                d2 = d1;
                b = a;
                d1 = d;
                a = r;
            } else if (d < d2) {
                d2 = d;
                b = r;
            }
        }
        int land = regions[a].land;
        for (int r : list) {
            if (regions[r].land != land) {
                double dx = regions[r].x - bx, dz = regions[r].z - bz, d = dx * dx + dz * dz;
                if (d < d3) {
                    d3 = d;
                    c = r;
                }
            }
        }
        o.region = a;
        o.next = b < 0 || d2 >= 1e17 ? -1 : b;
        o.other = c;
        double s = Math.sqrt(d1);
        o.edge = o.next < 0 ? 900 : (Math.sqrt(d2) - s) / 2;
        o.border = c < 0 ? 900 : (Math.sqrt(d3) - s) / 2;
        return o;
    }

    // ================================================================ reading the grids

    public double height(double x, double z) {
        return cubic(height, N, x / CELL - .5, z / CELL - .5);
    }

    public double rough(double x, double z) {
        return linear(rough, N, x / CELL - .5, z / CELL - .5);
    }

    public double shore(double x, double z) {
        return linear(shore, N, x / CELL - .5, z / CELL - .5);
    }

    static double linear(float[] v, int n, double x, double z) {
        int i = Noise2.floor(x), j = Noise2.floor(z);
        double fx = x - i, fz = z - j;
        int i1 = clamp(i + 1, n), j1 = clamp(j + 1, n) * n;
        i = clamp(i, n);
        j = clamp(j, n) * n;
        double a = v[j + i] + (v[j + i1] - v[j + i]) * fx, b = v[j1 + i] + (v[j1 + i1] - v[j1 + i]) * fx;
        return a + (b - a) * fz;
    }

    /** Smooth between the grid's points: a cubic B-spline, which never overshoots and has no creases. */
    static double cubic(float[] v, int n, double x, double z) {
        int i = Noise2.floor(x), j = Noise2.floor(z);
        double t = x - i, s = z - j;
        double u = 1 - t, a0 = u * u * u / 6, a1 = (4 - 6 * t * t + 3 * t * t * t) / 6, a3 = t * t * t / 6, a2 = 1 - a0 - a1 - a3;
        double w = 1 - s, b0 = w * w * w / 6, b1 = (4 - 6 * s * s + 3 * s * s * s) / 6, b3 = s * s * s / 6, b2 = 1 - b0 - b1 - b3;
        int i0 = clamp(i - 1, n), i1 = clamp(i, n), i2 = clamp(i + 1, n), i3 = clamp(i + 2, n);
        int j0 = clamp(j - 1, n) * n, j1 = clamp(j, n) * n, j2 = clamp(j + 1, n) * n, j3 = clamp(j + 2, n) * n;
        return b0 * (a0 * v[j0 + i0] + a1 * v[j0 + i1] + a2 * v[j0 + i2] + a3 * v[j0 + i3])
                + b1 * (a0 * v[j1 + i0] + a1 * v[j1 + i1] + a2 * v[j1 + i2] + a3 * v[j1 + i3])
                + b2 * (a0 * v[j2 + i0] + a1 * v[j2 + i1] + a2 * v[j2 + i2] + a3 * v[j2 + i3])
                + b3 * (a0 * v[j3 + i0] + a1 * v[j3 + i1] + a2 * v[j3 + i2] + a3 * v[j3 + i3]);
    }

    private static int clamp(int i, int n) {
        return i < 0 ? 0 : i >= n ? n - 1 : i;
    }

    public static double smooth(double t) {
        return t <= 0 ? 0 : t >= 1 ? 1 : t * t * (3 - 2 * t);
    }
}
