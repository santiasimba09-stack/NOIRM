package com.noirm.client.vfx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * A liquid shell of chakra around one model cube (docs/WAVE_UNIQUE_RUNS.md wave 4): a rounded box (a superellipsoid)
 * a little bigger than the cube, its surface heaving with noise that moves over time, drawn with the chakra shader. The
 * surface coordinates (around, along) go to the shader so its boiling sticks to the body. Allocation-free: one scratch
 * grid reused for every cube.
 */
public final class ShellMesh {
    /** How boxy the shell is: 1 = an ellipsoid, smaller = closer to the cube's corners. */
    static final float BOXY = 0.55f;
    private static final int MAX = 40;
    private static final float[] X = new float[MAX * MAX], Y = new float[MAX * MAX], Z = new float[MAX * MAX];
    private static final float[] NX = new float[MAX * MAX], NY = new float[MAX * MAX], NZ = new float[MAX * MAX];

    private ShellMesh() {}

    /**
     * Draws the shell around {@code cube} (in the pose the visitor gave).
     *
     * @param inflate blocks out from the cube
     * @param wobble  blocks the surface heaves
     * @param time    seconds (moves the heave)
     * @param seed    per wearer, so two shells don't move alike
     */
    public static void draw(VertexConsumer vc, PoseStack.Pose pose, ModelPart.Cube cube, int rings, int stacks, float inflate,
                            float wobble, float time, int seed, int row, float bubble, float alpha, int flags) {
        rings = Math.min(rings, MAX - 1);
        stacks = Math.min(stacks, MAX - 1);
        float cx = (cube.minX + cube.maxX) / 32f, cy = (cube.minY + cube.maxY) / 32f, cz = (cube.minZ + cube.maxZ) / 32f;
        float rx = (cube.maxX - cube.minX) / 32f + inflate, ry = (cube.maxY - cube.minY) / 32f + inflate, rz = (cube.maxZ - cube.minZ) / 32f + inflate;
        float e = BOXY;
        float s = seed * 0.37f;
        for (int j = 0; j <= stacks; j++) {
            double phi = -Math.PI / 2 + Math.PI * j / stacks;
            float cp = (float) Math.cos(phi), sp = (float) Math.sin(phi);
            for (int i = 0; i <= rings; i++) {
                double theta = 2 * Math.PI * i / rings;
                float ct = (float) Math.cos(theta), st = (float) Math.sin(theta);
                // superellipsoid point and its normal
                float px = rx * sgnPow(cp, e) * sgnPow(ct, e);
                float py = ry * sgnPow(sp, e);
                float pz = rz * sgnPow(cp, e) * sgnPow(st, e);
                float nx = sgnPow(cp, 2 - e) * sgnPow(ct, 2 - e) / rx;
                float ny = sgnPow(sp, 2 - e) / ry;
                float nz = sgnPow(cp, 2 - e) * sgnPow(st, 2 - e) / rz;
                float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                if (len < 1.0E-5f) {
                    nx = 0;
                    ny = sp < 0 ? -1 : 1;
                    nz = 0;
                } else {
                    nx /= len;
                    ny /= len;
                    nz /= len;
                }
                // the heave: a slow swell plus a rising boil
                float h = Noise.fbm(px * 3.1f + s, py * 3.1f + time * 1.4f, pz * 3.1f - s) - 0.5f;
                float d = wobble * 2f * h;
                int k = j * MAX + i;
                X[k] = cx + px + nx * d;
                Y[k] = cy + py + ny * d;
                Z[k] = cz + pz + nz * d;
                NX[k] = nx;
                NY[k] = ny;
                NZ[k] = nz;
            }
        }
        Matrix4f m = pose.pose();
        Matrix3f n = pose.normal();
        for (int j = 0; j < stacks; j++) {
            for (int i = 0; i < rings; i++) {
                // counter-clockwise from outside, so back-face culling keeps the outer surface
                put(vc, m, n, j * MAX + i, i, j, rings, stacks, row, bubble, alpha, flags, seed);
                put(vc, m, n, (j + 1) * MAX + i, i, j + 1, rings, stacks, row, bubble, alpha, flags, seed);
                put(vc, m, n, (j + 1) * MAX + i + 1, i + 1, j + 1, rings, stacks, row, bubble, alpha, flags, seed);
                put(vc, m, n, j * MAX + i + 1, i + 1, j, rings, stacks, row, bubble, alpha, flags, seed);
            }
        }
    }

    private static void put(VertexConsumer vc, Matrix4f m, Matrix3f n, int k, int i, int j, int rings, int stacks, int row,
                            float bubble, float alpha, int flags, int seed) {
        Chakra.vertex(vc, m, n, X[k], Y[k], Z[k], i / (float) rings, j / (float) stacks, NX[k], NY[k], NZ[k], row, Chakra.SHELL_MODE,
                bubble, alpha, flags, seed);
    }

    /** A point on the shell (part space, blocks) at {@code around} (0–1) and {@code up} (-1 bottom … 1 top). */
    public static void point(ModelPart.Cube cube, float inflate, float around, float up, float[] out) {
        float cx = (cube.minX + cube.maxX) / 32f, cy = (cube.minY + cube.maxY) / 32f, cz = (cube.minZ + cube.maxZ) / 32f;
        float rx = (cube.maxX - cube.minX) / 32f + inflate, ry = (cube.maxY - cube.minY) / 32f + inflate, rz = (cube.maxZ - cube.minZ) / 32f + inflate;
        double phi = up * Math.PI / 2, theta = around * 2 * Math.PI;
        float cp = (float) Math.cos(phi), sp = (float) Math.sin(phi);
        out[0] = cx + rx * sgnPow(cp, BOXY) * sgnPow((float) Math.cos(theta), BOXY);
        out[1] = cy + ry * sgnPow(sp, BOXY);
        out[2] = cz + rz * sgnPow(cp, BOXY) * sgnPow((float) Math.sin(theta), BOXY);
    }

    static float sgnPow(float v, float p) {
        float a = Math.abs(v);
        if (a < 1.0E-6f) {
            return 0f;
        }
        float r = (float) Math.pow(a, p);
        return v < 0 ? -r : r;
    }
}
