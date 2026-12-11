package com.noirm.client.vfx;

/** Smooth 3D value noise (0–1), the same shape as the chakra shader's, for morphing shells on the CPU. */
public final class Noise {
    private Noise() {}

    private static float hash(int x, int y, int z) {
        int h = x * 374761393 + y * 668265263 + z * 1274126177;
        h = (h ^ (h >>> 13)) * 1274126177;
        h ^= h >>> 16;
        return (h & 0xFFFFFF) / (float) 0xFFFFFF;
    }

    public static float noise(float x, float y, float z) {
        int ix = (int) Math.floor(x), iy = (int) Math.floor(y), iz = (int) Math.floor(z);
        float fx = x - ix, fy = y - iy, fz = z - iz;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        fz = fz * fz * (3 - 2 * fz);
        float a = lerp(hash(ix, iy, iz), hash(ix + 1, iy, iz), fx);
        float b = lerp(hash(ix, iy + 1, iz), hash(ix + 1, iy + 1, iz), fx);
        float c = lerp(hash(ix, iy, iz + 1), hash(ix + 1, iy, iz + 1), fx);
        float d = lerp(hash(ix, iy + 1, iz + 1), hash(ix + 1, iy + 1, iz + 1), fx);
        return lerp(lerp(a, b, fy), lerp(c, d, fy), fz);
    }

    /** Two octaves. */
    public static float fbm(float x, float y, float z) {
        return noise(x, y, z) * 0.65f + noise(x * 2.07f + 5.3f, y * 2.07f, z * 2.07f + 1.7f) * 0.35f;
    }

    private static float lerp(float a, float b, float t) {
        return a + (b - a) * t;
    }
}
