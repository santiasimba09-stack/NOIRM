package com.senrigan.atlas;

/** Small, fast, seeded 2D simplex noise (public-domain algorithm), about [-1, 1], safe to share between threads. */
public final class Noise2 {
    private static final double F = 0.5 * (Math.sqrt(3) - 1), G = (3 - Math.sqrt(3)) / 6;
    private final long seed;

    public Noise2(long seed) {
        this.seed = Rand.mix(seed ^ 0x53454E52L);
    }

    private double corner(int i, int j, double x, double y) {
        double t = 0.5 - x * x - y * y;
        if (t <= 0) {
            return 0;
        }
        int h = (int) ((i * 0x9E3779B97F4A7C15L ^ j * 0xC2B2AE3D27D4EB4FL ^ seed) * 0xD6E8FEB86659FD93L >>> 56);
        // sixteen directions: smoother than eight, and no table to share
        double gx = GX[h & 15], gy = GX[(h + 4) & 15];
        t *= t;
        return t * t * (gx * x + gy * y);
    }

    private static final double[] GX = new double[16];

    static {
        for (int i = 0; i < 16; i++) {
            GX[i] = Math.cos(i * Math.PI / 8 + 0.2);
        }
    }

    public double at(double x, double y) {
        double s = (x + y) * F;
        int i = floor(x + s), j = floor(y + s);
        double t = (i + j) * G;
        double x0 = x - (i - t), y0 = y - (j - t);
        int a = x0 > y0 ? 1 : 0, b = 1 - a;
        return 99.2 * (corner(i, j, x0, y0) + corner(i + a, j + b, x0 - a + G, y0 - b + G) + corner(i + 1, j + 1, x0 - 1 + 2 * G, y0 - 1 + 2 * G));
    }

    /** Several layers of it, each twice as fine and {@code keep} times as strong. */
    public double fbm(double x, double y, int layers, double keep) {
        double sum = 0, amp = 1, norm = 0;
        for (int i = 0; i < layers; i++) {
            sum += amp * at(x + i * 31.7, y - i * 17.3);
            norm += amp;
            amp *= keep;
            x *= 2;
            y *= 2;
        }
        return sum / norm;
    }

    public double fbm(double x, double y, int layers) {
        return fbm(x, y, layers, 0.5);
    }

    /** Ridge lines: 1 on the ridges, 0 far from them. */
    public double ridged(double x, double y, int layers) {
        double sum = 0, amp = 1, norm = 0, w = 1;
        for (int i = 0; i < layers; i++) {
            double v = 1 - Math.abs(at(x + i * 13.1, y + i * 7.7));
            v *= v * w;
            w = Math.min(1, v * 1.6);
            sum += amp * v;
            norm += amp;
            amp *= 0.5;
            x *= 2;
            y *= 2;
        }
        return sum / norm;
    }

    static int floor(double v) {
        int i = (int) v;
        return v < i ? i - 1 : i;
    }
}
