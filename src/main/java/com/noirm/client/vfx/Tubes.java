package com.noirm.client.vfx;

import com.mojang.blaze3d.vertex.VertexConsumer;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * Tapered tubes of chakra along a polyline (tails in the world, ears, horns and spikes on a body), drawn with the
 * chakra shader's tube mode: rings of {@code sides} vertices, one per point, facing out so back-face culling keeps the
 * outside. Not thread-safe (one scratch buffer; everything draws on the render thread).
 */
public final class Tubes {
    static final int MAX_POINTS = 65;
    static final int MAX_SIDES = 12;
    private static final float[] RX = new float[MAX_POINTS * (MAX_SIDES + 1)], RY = new float[RX.length], RZ = new float[RX.length];
    private static final float[] NX = new float[RX.length], NY = new float[RX.length], NZ = new float[RX.length];
    private static final Vector3f TAN = new Vector3f(), REF = new Vector3f(), B = new Vector3f(), N = new Vector3f();

    private Tubes() {}

    /**
     * Draws a tube through {@code count} points ({@code x/y/z}) with radius {@code r[i]} at each, in {@code pose}'s space
     * ({@code normal} its normal matrix). {@code mode} is the shader mode ({@link Chakra#TUBE} or {@link Chakra#SHELL_MODE}).
     */
    public static void draw(VertexConsumer vc, Matrix4f pose, Matrix3f normal, float[] x, float[] y, float[] z, float[] r, int count,
                            int sides, int row, int mode, float bubble, float alpha, int flags, int seed) {
        count = Math.min(count, MAX_POINTS);
        sides = Math.min(sides, MAX_SIDES);
        if (count < 2) {
            return;
        }
        for (int s = 0; s < count; s++) {
            int a = Math.max(0, s - 1), c = Math.min(count - 1, s + 1);
            TAN.set(x[c] - x[a], y[c] - y[a], z[c] - z[a]);
            if (TAN.lengthSquared() < 1.0E-10f) {
                TAN.set(0, 1, 0);
            }
            TAN.normalize();
            if (Math.abs(TAN.y) < 0.9f) {
                REF.set(0, 1, 0);
            } else {
                REF.set(1, 0, 0);
            }
            TAN.cross(REF, B).normalize();
            B.cross(TAN, N).normalize();
            for (int k = 0; k <= sides; k++) {
                double ang = 2 * Math.PI * k / sides;
                float ca = (float) Math.cos(ang), sa = (float) Math.sin(ang);
                float dx = N.x * ca + B.x * sa, dy = N.y * ca + B.y * sa, dz = N.z * ca + B.z * sa;
                int i = s * (MAX_SIDES + 1) + k;
                RX[i] = x[s] + dx * r[s];
                RY[i] = y[s] + dy * r[s];
                RZ[i] = z[s] + dz * r[s];
                NX[i] = dx;
                NY[i] = dy;
                NZ[i] = dz;
            }
        }
        for (int s = 0; s < count - 1; s++) {
            for (int k = 0; k < sides; k++) {
                put(vc, pose, normal, s, k, count, sides, row, mode, bubble, alpha, flags, seed);
                put(vc, pose, normal, s, k + 1, count, sides, row, mode, bubble, alpha, flags, seed);
                put(vc, pose, normal, s + 1, k + 1, count, sides, row, mode, bubble, alpha, flags, seed);
                put(vc, pose, normal, s + 1, k, count, sides, row, mode, bubble, alpha, flags, seed);
            }
        }
    }

    private static void put(VertexConsumer vc, Matrix4f pose, Matrix3f normal, int s, int k, int count, int sides, int row, int mode,
                            float bubble, float alpha, int flags, int seed) {
        int i = s * (MAX_SIDES + 1) + k;
        Chakra.vertex(vc, pose, normal, RX[i], RY[i], RZ[i], k / (float) sides, s / (float) (count - 1), NX[i], NY[i], NZ[i], row, mode,
                bubble, alpha, flags, seed);
    }
}
