package com.senrigan.atlas;

/** Seeded 3D simplex noise, about [-1, 1] (public-domain algorithm), safe to share between threads. */
public final class Noise3 {
    private final long seed;

    public Noise3(long seed) {
        this.seed = Rand.mix(seed ^ 0x33444E4FL);
    }

    private double corner(int i, int j, int k, double x, double y, double z) {
        double t = .6 - x * x - y * y - z * z;
        if (t <= 0) {
            return 0;
        }
        int h = (int) ((i * 0x9E3779B97F4A7C15L ^ j * 0xC2B2AE3D27D4EB4FL ^ k * 0x165667B19E3779F9L ^ seed) * 0xD6E8FEB86659FD93L >>> 60);
        double u = h < 8 ? x : y, v = h < 4 ? y : h == 12 || h == 14 ? x : z;
        t *= t;
        return t * t * (((h & 1) == 0 ? u : -u) + ((h & 2) == 0 ? v : -v));
    }

    public double at(double x, double y, double z) {
        double s = (x + y + z) / 3;
        int i = Noise2.floor(x + s), j = Noise2.floor(y + s), k = Noise2.floor(z + s);
        double t = (i + j + k) / 6.0;
        double x0 = x - i + t, y0 = y - j + t, z0 = z - k + t;
        int i1, j1, k1, i2, j2, k2;
        if (x0 >= y0) {
            if (y0 >= z0) {
                i1 = 1; j1 = 0; k1 = 0; i2 = 1; j2 = 1; k2 = 0;
            } else if (x0 >= z0) {
                i1 = 1; j1 = 0; k1 = 0; i2 = 1; j2 = 0; k2 = 1;
            } else {
                i1 = 0; j1 = 0; k1 = 1; i2 = 1; j2 = 0; k2 = 1;
            }
        } else if (y0 < z0) {
            i1 = 0; j1 = 0; k1 = 1; i2 = 0; j2 = 1; k2 = 1;
        } else if (x0 < z0) {
            i1 = 0; j1 = 1; k1 = 0; i2 = 0; j2 = 1; k2 = 1;
        } else {
            i1 = 0; j1 = 1; k1 = 0; i2 = 1; j2 = 1; k2 = 0;
        }
        double g = 1 / 6.0;
        return 32 * (corner(i, j, k, x0, y0, z0)
                + corner(i + i1, j + j1, k + k1, x0 - i1 + g, y0 - j1 + g, z0 - k1 + g)
                + corner(i + i2, j + j2, k + k2, x0 - i2 + 2 * g, y0 - j2 + 2 * g, z0 - k2 + 2 * g)
                + corner(i + 1, j + 1, k + 1, x0 - 1 + 3 * g, y0 - 1 + 3 * g, z0 - 1 + 3 * g));
    }
}
