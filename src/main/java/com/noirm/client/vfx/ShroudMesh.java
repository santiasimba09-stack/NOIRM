package com.noirm.client.vfx;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

/**
 * The beast cloak's flame shroud around one model cube (the owner's 2026-12-14 pass): a rounded box a little bigger than
 * the cube, like {@link ShellMesh}, but it doesn't heave. The chakra shader's shroud modes ({@link Chakra#SHROUD}) make it
 * see-through where it faces you and tear its outline into flames that rise. So the noise rises the same way on every
 * limb, each vertex carries its height above the feet (along the body's up) instead of the part's own coordinates. The
 * tops stretch up a little (flames standing off the head and shoulders) and the back streams behind a runner
 * ({@code trail}). Allocation-free.
 */
public final class ShroudMesh {
    private static final int MAX = 40;
    private static final Vector3f P = new Vector3f();
    private static final Vector3f N = new Vector3f();
    private static final float[] X = new float[MAX * MAX], Y = new float[MAX * MAX], Z = new float[MAX * MAX];
    private static final float[] NX = new float[MAX * MAX], NY = new float[MAX * MAX], NZ = new float[MAX * MAX];
    private static final float[] H = new float[MAX * MAX];

    private ShroudMesh() {}

    /**
     * Draws the shroud around {@code cube} (in the pose the visitor gave), in view space.
     *
     * @param inflate blocks out from the cube
     * @param up      the body's up, in view space (unit)
     * @param feet    the feet, in view space
     * @param back    the body's back, in view space (unit)
     * @param rise    blocks the upward-facing side stretches up
     * @param trail   blocks the backward-facing side streams back
     * @param mode    a shroud mode ({@link Chakra#SHROUD} + style)
     * @param energy  0–1: how hard the flames flicker
     */
    public static void draw(VertexConsumer vc, PoseStack.Pose pose, ModelPart.Cube cube, int rings, int stacks, float inflate,
                            Vector3f up, Vector3f feet, Vector3f back, float rise, float trail, int mode, int row, float energy,
                            float alpha, int flags, int seed) {
        rings = Math.min(rings, MAX - 1);
        stacks = Math.min(stacks, MAX - 1);
        float cx = (cube.minX + cube.maxX) / 32f, cy = (cube.minY + cube.maxY) / 32f, cz = (cube.minZ + cube.maxZ) / 32f;
        float rx = (cube.maxX - cube.minX) / 32f + inflate, ry = (cube.maxY - cube.minY) / 32f + inflate, rz = (cube.maxZ - cube.minZ) / 32f + inflate;
        float e = ShellMesh.BOXY;
        Matrix4f m = pose.pose();
        Matrix3f nm = pose.normal();
        for (int j = 0; j <= stacks; j++) {
            double phi = -Math.PI / 2 + Math.PI * j / stacks;
            float cp = (float) Math.cos(phi), sp = (float) Math.sin(phi);
            for (int i = 0; i <= rings; i++) {
                double theta = 2 * Math.PI * i / rings;
                float ct = (float) Math.cos(theta), st = (float) Math.sin(theta);
                float px = rx * ShellMesh.sgnPow(cp, e) * ShellMesh.sgnPow(ct, e);
                float py = ry * ShellMesh.sgnPow(sp, e);
                float pz = rz * ShellMesh.sgnPow(cp, e) * ShellMesh.sgnPow(st, e);
                float nx = ShellMesh.sgnPow(cp, 2 - e) * ShellMesh.sgnPow(ct, 2 - e) / rx;
                float ny = ShellMesh.sgnPow(sp, 2 - e) / ry;
                float nz = ShellMesh.sgnPow(cp, 2 - e) * ShellMesh.sgnPow(st, 2 - e) / rz;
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
                P.set(cx + px, cy + py, cz + pz);
                m.transformPosition(P);
                N.set(nx, ny, nz);
                nm.transform(N);
                N.normalize();
                float facingUp = Math.max(0f, N.dot(up));
                float facingBack = Math.max(0f, N.dot(back));
                float lift = rise * facingUp * facingUp;
                float stream = trail * facingBack;
                int k = j * MAX + i;
                X[k] = P.x + up.x * lift + back.x * stream;
                Y[k] = P.y + up.y * lift + back.y * stream;
                Z[k] = P.z + up.z * lift + back.z * stream;
                NX[k] = N.x;
                NY[k] = N.y;
                NZ[k] = N.z;
                H[k] = (X[k] - feet.x) * up.x + (Y[k] - feet.y) * up.y + (Z[k] - feet.z) * up.z;
            }
        }
        for (int j = 0; j < stacks; j++) {
            for (int i = 0; i < rings; i++) {
                // the same winding as ShellMesh: back-face culling keeps the outer surface
                put(vc, j * MAX + i, i, rings, mode, row, energy, alpha, flags, seed);
                put(vc, (j + 1) * MAX + i, i, rings, mode, row, energy, alpha, flags, seed);
                put(vc, (j + 1) * MAX + i + 1, i + 1, rings, mode, row, energy, alpha, flags, seed);
                put(vc, j * MAX + i + 1, i + 1, rings, mode, row, energy, alpha, flags, seed);
            }
        }
    }

    private static void put(VertexConsumer vc, int k, int i, int rings, int mode, int row, float energy, float alpha, int flags, int seed) {
        Chakra.vertex(vc, null, null, X[k], Y[k], Z[k], i / (float) rings, H[k], NX[k], NY[k], NZ[k], row, mode, energy, alpha, flags,
                seed);
    }
}
