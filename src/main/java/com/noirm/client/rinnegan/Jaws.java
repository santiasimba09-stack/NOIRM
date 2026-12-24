package com.noirm.client.rinnegan;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.noirm.client.vfx.Chakra;
import com.noirm.vfx.fx.Tones;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/**
 * What stands round the Hungry while they eat: the jaws of something far bigger, seen like breath on glass. Whoever is inside them is
 * safe; whatever comes between the teeth is gone, and they clap shut on it. The teeth lie in two rows, like a wheel cut in half.
 */
final class Jaws {
    private static final Tones BONE = new Tones(0xFFF9EA, 0xC9BFA6, 0x3A3327);
    private static final int TEETH = 17, GUMS = 28, ROUND = 6;
    /** How far apart they stand (radians, each), and how long a bite takes (ticks). */
    static final float GAPE = 0.62f;
    /** The lower one lies on the ground like a trap; the upper one stands high over everything. */
    private static final float OVER = 1.45f, UNDER = 0.30f;
    static final float BITE = 11f;

    private Jaws() {}

    /** The gape {@code since} ticks after a bite began: shut in two ticks, slowly open again. */
    static float gape(float since) {
        if (since >= BITE || since < 0) {
            return GAPE;
        }
        float shut = since < 2f ? since / 2f : 1f - Mth.square((since - 2f) / (BITE - 2f));
        return GAPE * (1f - 0.93f * Mth.clamp(shut, 0f, 1f));
    }

    /** At the stack's place (between the jaws' hinges), looking along +z. */
    static void draw(VertexConsumer out, PoseStack stack, float reach, float gape, float there, int color, float time, float alpha) {
        int bone = Chakra.row(BONE), flesh = Chakra.row(new Tones(Chakra.lerp(color, 0xFFFFFF, 0.55f), Chakra.lerp(color, 0x101018, 0.25f), Chakra.lerp(color, 0x000000, 0.72f)));
        float size = reach * (0.55f + 0.45f * there);
        for (int half = 0; half < 2; half++) {
            boolean upper = half == 0;
            stack.pushPose();
            stack.translate(0, 0, -0.42 * size);
            stack.mulPose(Axis.XP.rotation((upper ? -OVER : UNDER) * gape * there + 0.02f * Mth.sin(time * 0.13f + half * 2)));
            gum(out, stack, size, upper, flesh, alpha * there);
            for (int row = 0; row < 2; row++) { // the second row stands behind the first, smaller and leaning in
                for (int i = 0; i < TEETH; i++) {
                    float s = (i + (upper ? 0.5f : 0f) + row * 0.5f) / TEETH * 2f - 1f + 0.5f / TEETH;
                    if (Math.abs(s) > 1f) {
                        continue;
                    }
                    float front = 1f - Math.abs(s), fang = i == 5 || i == TEETH - 6 ? 1.55f : 1f;
                    float tall = size * (0.10f + 0.13f * front) * fang * (row == 0 ? 1f : 0.55f) * (0.9f + 0.2f * Mth.frac(Mth.sin(i * 12.9f + half * 7) * 437.5f));
                    tooth(out, stack, size, s, row, upper, tall, tall * 0.23f + size * 0.012f, bone, alpha * there * (row == 0 ? 1f : 0.8f));
                }
            }
            stack.popPose();
        }
    }

    /** Along the arch: {@code s} -1 (behind on one side) to 1. */
    private static void arch(Vector3f to, float size, float s, float in) {
        float a = s * 1.95f, r = size * (1f - in);
        to.set(Mth.sin(a) * r * 0.86f, 0, Mth.cos(a) * r + size * 0.42f);
    }

    private static void gum(VertexConsumer out, PoseStack stack, float size, boolean upper, int row, float alpha) {
        Vector3f at = new Vector3f(), next = new Vector3f();
        float up = upper ? 1 : -1;
        for (int i = 0; i < GUMS; i++) {
            float s0 = i / (float) GUMS * 2 - 1, s1 = (i + 1) / (float) GUMS * 2 - 1;
            arch(at, size, s0, 0);
            arch(next, size, s1, 0);
            float t0 = size * 0.075f * (0.35f + 0.65f * (1 - s0 * s0)), t1 = size * 0.075f * (0.35f + 0.65f * (1 - s1 * s1));
            for (int k = 0; k < ROUND; k++) {
                float b0 = k * Mth.TWO_PI / ROUND, b1 = (k + 1) * Mth.TWO_PI / ROUND;
                ring(out, stack, at, s0, t0, b0, up, row, alpha, i / (float) GUMS, k / (float) ROUND);
                ring(out, stack, at, s0, t0, b1, up, row, alpha, i / (float) GUMS, (k + 1f) / ROUND);
                ring(out, stack, next, s1, t1, b1, up, row, alpha, (i + 1f) / GUMS, (k + 1f) / ROUND);
                ring(out, stack, next, s1, t1, b0, up, row, alpha, (i + 1f) / GUMS, k / (float) ROUND);
            }
        }
    }

    private static void ring(VertexConsumer out, PoseStack stack, Vector3f mid, float s, float thick, float b, float up, int row, float alpha, float u, float v) {
        float a = s * 1.95f, side = Mth.cos(b), high = Mth.sin(b);
        float nx = Mth.sin(a) * side, nz = Mth.cos(a) * side;
        Chakra.vertex(out, stack.last().pose(), stack.last().normal(), mid.x + nx * thick, mid.y + (high * 1.25f + 0.7f) * thick * up, mid.z + nz * thick, u, v, nx, high * up, nz, row,
                Chakra.FIGURE, 0.7f, alpha, Chakra.INK, 3);
    }

    private static void tooth(VertexConsumer out, PoseStack stack, float size, float s, int row, boolean upper, float tall, float wide, int bone, float alpha) {
        Vector3f root = new Vector3f();
        arch(root, size, s, row * 0.07f);
        float a = s * 1.95f, down = upper ? -1 : 1;
        float ox = Mth.sin(a), oz = Mth.cos(a), tx = oz, tz = -ox; // outward, and along the arch
        float lean = 0.24f + 0.25f * row; // the point leans in
        float px = root.x - ox * tall * lean, py = root.y + down * tall, pz = root.z - oz * tall * lean;
        float mx = root.x + ox * tall * 0.10f, my = root.y + down * tall * 0.5f, mz = root.z + oz * tall * 0.10f; // bent, like a claw
        for (int k = 0; k < 4; k++) {
            float b0 = k * Mth.HALF_PI, b1 = (k + 1) * Mth.HALF_PI;
            float c0 = Mth.cos(b0), s0 = Mth.sin(b0), c1 = Mth.cos(b1), s1 = Mth.sin(b1);
            float nx = ox * (c0 + c1) + tx * (s0 + s1), nz = oz * (c0 + c1) + tz * (s0 + s1), n = 1f / Mth.sqrt(nx * nx + nz * nz + 0.2f);
            float x0 = ox * c0 + tx * s0, z0 = oz * c0 + tz * s0, x1 = ox * c1 + tx * s1, z1 = oz * c1 + tz * s1, half = wide * 0.72f;
            put(out, stack, root.x + x0 * wide, root.y, root.z + z0 * wide, 0, 0, nx * n, -0.2f * down * n, nz * n, bone, alpha);
            put(out, stack, root.x + x1 * wide, root.y, root.z + z1 * wide, 1, 0, nx * n, -0.2f * down * n, nz * n, bone, alpha);
            put(out, stack, mx + x1 * half, my, mz + z1 * half, 1, 0.5f, nx * n, 0.2f * down * n, nz * n, bone, alpha);
            put(out, stack, mx + x0 * half, my, mz + z0 * half, 0, 0.5f, nx * n, 0.2f * down * n, nz * n, bone, alpha);
            put(out, stack, mx + x0 * half, my, mz + z0 * half, 0, 0.5f, nx * n, 0.2f * down * n, nz * n, bone, alpha);
            put(out, stack, mx + x1 * half, my, mz + z1 * half, 1, 0.5f, nx * n, 0.2f * down * n, nz * n, bone, alpha);
            put(out, stack, px, py, pz, 0.5f, 1, nx * n, 0.5f * down * n, nz * n, bone, alpha);
            put(out, stack, px, py, pz, 0.5f, 1, nx * n, 0.5f * down * n, nz * n, bone, alpha);
        }
    }

    private static void put(VertexConsumer out, PoseStack stack, float x, float y, float z, float u, float v, float nx, float ny, float nz, int row, float alpha) {
        Chakra.vertex(out, stack.last().pose(), stack.last().normal(), x, y, z, u, v, nx, ny, nz, row, Chakra.FIGURE, 0.25f, alpha, 0, 5);
    }
}
