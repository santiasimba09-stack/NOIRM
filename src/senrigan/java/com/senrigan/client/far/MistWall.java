package com.senrigan.client.far;

import com.noirm.world.lands.Settlement;
import org.lwjgl.system.MemoryUtil;

import java.nio.ByteBuffer;

/** The white wall round the main island of the Mist: a ring of about a kilometre, never quite round. */
final class MistWall {
    static final int SIDE = 64, CELL = 64;

    /** The corner of the square it lies in, and how thick it is; 0 when there is none near. */
    double x, z;
    float thick;
    private byte[] ring;
    private Settlement of;
    private volatile Made made;

    private record Made(Settlement of, int x, int z, byte[] ring) {}

    /** The capital whose wall is wanted, or null. */
    void round(Settlement capital) {
        Made m = made;
        if (capital == null || m != null && m.of.equals(capital)) {
            if (capital == null && m != null) {
                made = null;
            }
            return;
        }
        int x0 = capital.x() - SIDE * CELL / 2, z0 = capital.z() - SIDE * CELL / 2;
        byte[] out = new byte[SIDE * SIDE];
        double own = (capital.x() * 31L + capital.z() & 1023) / 163.0;
        for (int j = 0; j < SIDE; j++) {
            for (int i = 0; i < SIDE; i++) {
                double dx = (i + .5 - SIDE / 2) * CELL, dz = (j + .5 - SIDE / 2) * CELL, d = Math.hypot(dx, dz), a = Math.atan2(dz, dx);
                double r = 1080 * (1 + .09 * Math.sin(a * 2 + own) + .07 * Math.sin(a * 3 - own * 2) + .04 * Math.sin(a * 7 + own * 3));
                double b = (d - r) / (d < r ? 210 : 260);
                out[j * SIDE + i] = (byte) (255 * Math.exp(-b * b * 1.6));
            }
        }
        made = new Made(capital, x0, z0, out);
    }

    /** Takes over what was worked out. Returns the new picture for the card, or null. */
    ByteBuffer fresh() {
        Made m = made;
        if (m == null) {
            thick = 0;
            of = null;
            ring = null;
            return null;
        }
        if (m.of.equals(of)) {
            return null;
        }
        of = m.of;
        x = m.x;
        z = m.z;
        ring = m.ring;
        thick = .011f;
        return MemoryUtil.memAlloc(ring.length).put(ring).flip();
    }

    /** How deep in the wall a spot is, 0 to 1. */
    float at(double px, double py, double pz) {
        if (ring == null || py > 170) {
            return 0;
        }
        double u = (px - x) / CELL - .5, v = (pz - z) / CELL - .5;
        int i = (int) Math.floor(u), j = (int) Math.floor(v);
        if (i < 0 || j < 0 || i >= SIDE - 1 || j >= SIDE - 1) {
            return 0;
        }
        double a = u - i, b = v - j;
        double m = (cell(i, j) * (1 - a) + cell(i + 1, j) * a) * (1 - b) + (cell(i, j + 1) * (1 - a) + cell(i + 1, j + 1) * a) * b;
        return (float) (m * Math.min(1, (170 - py) / 50));
    }

    private double cell(int i, int j) {
        return (ring[j * SIDE + i] & 255) / 255.0;
    }

    /** The middle of the island. */
    Settlement of() {
        return of;
    }
}
