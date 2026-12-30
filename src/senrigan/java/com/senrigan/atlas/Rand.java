package com.senrigan.atlas;

/** A tiny seeded random stream and hashes, the same on every machine. */
public final class Rand {
    private long s;

    public Rand(long seed) {
        s = seed;
    }

    public static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    public static long hash(long seed, long a, long b, long salt) {
        return mix(mix(mix(seed + salt * 0x9E3779B97F4A7C15L) ^ a * 0xBF58476D1CE4E5B9L) ^ b * 0x94D049BB133111EBL);
    }

    /** A hash as a number in [0, 1). */
    public static double unit(long h) {
        return (h >>> 11) * 0x1.0p-53;
    }

    public long next() {
        return mix(s += 0x9E3779B97F4A7C15L);
    }

    public double unit() {
        return unit(next());
    }

    /** In [a, b). */
    public double in(double a, double b) {
        return a + (b - a) * unit();
    }

    /** In [0, n). */
    public int below(int n) {
        return (int) (unit() * n);
    }

    public boolean chance(double p) {
        return unit() < p;
    }

    public double gauss() {
        return Math.sqrt(-2 * Math.log(1 - unit())) * Math.cos(2 * Math.PI * unit());
    }

    public <T> void shuffle(T[] a) {
        for (int i = a.length - 1; i > 0; i--) {
            int j = below(i + 1);
            T t = a[i];
            a[i] = a[j];
            a[j] = t;
        }
    }
}
