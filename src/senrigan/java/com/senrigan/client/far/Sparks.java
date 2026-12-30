package com.senrigan.client.far;

import org.lwjgl.system.MemoryUtil;

import java.nio.FloatBuffer;

/** The list of flat pictures on the horizon this frame, ready for the graphics card. */
final class Sparks {
    static final int LIGHT = 0, SMOKE = 1, PILLAR = 2, RING = 3, SHIP = 4;
    static final int FLOATS = 13, MOST = 6000;
    private static final float[] CORNERS = {-1, -1, 1, -1, 1, 1, -1, -1, 1, 1, -1, 1};

    private final FloatBuffer b = MemoryUtil.memAllocFloat(MOST * 6 * FLOATS);
    int count;
    /** The eye, and how much of a light or a puff is left at a distance. */
    double ex, ey, ez;
    float thick;

    void start(double x, double y, double z, float thick) {
        b.clear();
        count = 0;
        ex = x;
        ey = y;
        ez = z;
        this.thick = thick;
    }

    void add(int kind, double x, double y, double z, float wide, float high, float red, float green, float blue, float alpha, float own) {
        if (count >= MOST || alpha < .004f) {
            return;
        }
        float rx = (float) (x - ex), ry = (float) (y - ey), rz = (float) (z - ez);
        float left = (float) Math.exp(-thick * Math.sqrt(rx * rx + rz * rz) * (kind == LIGHT || kind == PILLAR ? .45 : .8));
        for (int i = 0; i < 12; i += 2) {
            b.put(rx).put(ry).put(rz).put(CORNERS[i]).put(CORNERS[i + 1]).put(wide).put(high).put(red).put(green).put(blue).put(alpha * left).put(kind).put(own);
        }
        count++;
    }

    void add(int kind, double x, double y, double z, float wide, float high, int colour, float bright, float alpha, float own) {
        add(kind, x, y, z, wide, high, (colour >> 16 & 255) / 255f * bright, (colour >> 8 & 255) / 255f * bright, (colour & 255) / 255f * bright, alpha, own);
    }

    FloatBuffer data() {
        return b.flip();
    }

    void close() {
        MemoryUtil.memFree(b);
    }
}
