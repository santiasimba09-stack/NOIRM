package com.noirm.client.eyes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.client.vfx.Chakra;
import com.noirm.client.vfx.Noise;
import com.noirm.vfx.fx.Tones;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * A lion's head of chakra fire (docs/WAVE_BOTH_EYES.md): a skull and a jaw carved as smooth meshes (cross-sections along the
 * head, measured off a real lion: a broad flat crown, a heavy brow, a long square muzzle), with teeth, eyes and a mane of
 * burning tongues in three rows. Its own space: forward +Z (the nose at 1), up +Y, the neck at 0; the caller scales it.
 */
final class LionHead {
    private static final int AROUND = 28;

    /** Cross-sections, back to front: z, middle y, half width, height above the middle, below it, how boxy (1 round, less boxier). */
    private static final float[][] SKULL = loft(new float[][] {
            {-0.12f, 0.02f, 0.22f, 0.20f, 0.16f, 1f}, {0.00f, 0.03f, 0.30f, 0.27f, 0.20f, 0.95f}, {0.12f, 0.04f, 0.335f, 0.29f, 0.215f, 0.88f},
            {0.24f, 0.05f, 0.35f, 0.285f, 0.22f, 0.82f}, {0.34f, 0.06f, 0.345f, 0.265f, 0.215f, 0.76f}, {0.42f, 0.06f, 0.325f, 0.235f, 0.205f, 0.72f},
            {0.49f, 0.055f, 0.285f, 0.195f, 0.19f, 0.74f}, {0.56f, 0.045f, 0.245f, 0.165f, 0.175f, 0.70f}, {0.65f, 0.035f, 0.235f, 0.15f, 0.165f, 0.62f},
            {0.75f, 0.03f, 0.24f, 0.135f, 0.165f, 0.56f}, {0.83f, 0.03f, 0.23f, 0.12f, 0.155f, 0.58f}, {0.895f, 0.035f, 0.18f, 0.095f, 0.11f, 0.68f},
            {0.93f, 0.04f, 0.09f, 0.05f, 0.05f, 0.8f}, {0.94f, 0.04f, 0.01f, 0.01f, 0.01f, 1f}}, true);

    /** The jaw, from its own hinge. */
    private static final float[][] JAW = loft(new float[][] {
            {-0.04f, 0f, 0.12f, 0.03f, 0.07f, 0.9f}, {0.06f, -0.01f, 0.21f, 0.035f, 0.10f, 0.8f}, {0.18f, -0.02f, 0.21f, 0.03f, 0.10f, 0.7f},
            {0.32f, -0.02f, 0.19f, 0.03f, 0.10f, 0.62f}, {0.44f, -0.01f, 0.175f, 0.03f, 0.125f, 0.6f}, {0.52f, 0.0f, 0.135f, 0.025f, 0.12f, 0.7f},
            {0.56f, 0.0f, 0.07f, 0.02f, 0.07f, 0.8f}, {0.57f, 0.0f, 0.005f, 0.005f, 0.005f, 1f}}, false);

    /** What the mane grows on: a thick ruff behind the face that thins away along the arm. */
    private static final float[][] RUFF = loft(new float[][] {
            {-1.00f, 0.0f, 0.01f, 0.01f, 0.01f, 1f}, {-0.78f, 0.0f, 0.13f, 0.13f, 0.12f, 1f}, {-0.50f, 0.01f, 0.27f, 0.27f, 0.25f, 1f},
            {-0.24f, 0.02f, 0.38f, 0.38f, 0.36f, 1f}, {-0.02f, 0.03f, 0.43f, 0.43f, 0.42f, 1f}, {0.14f, 0.03f, 0.42f, 0.41f, 0.39f, 1f},
            {0.25f, 0.03f, 0.36f, 0.35f, 0.32f, 1f}, {0.30f, 0.03f, 0.01f, 0.01f, 0.01f, 1f}}, false);

    /** The dark of the mouth, behind the teeth. */
    private static final float[][] THROAT = loft(new float[][] {
            {0.0f, 0f, 0.01f, 0.01f, 0.01f, 1f}, {0.05f, 0f, 0.17f, 0.07f, 0.07f, 0.9f}, {0.25f, 0.005f, 0.17f, 0.05f, 0.04f, 0.8f}, {0.42f, 0.015f, 0.14f, 0.025f, 0.02f, 0.8f},
            {0.47f, 0.015f, 0.01f, 0.01f, 0.01f, 1f}}, false);

    private static final float HINGE_Y = -0.13f, HINGE_Z = 0.30f;
    private static final Tones TEETH = new Tones(0xFFFFFF, 0xF2F8FF, 0xAFC6E0);
    private static final Tones DARK = new Tones(0x203A66, 0x0C1830, 0x04060E);

    private LionHead() {}

    /** Positions and normals (6 floats a point) of a stack of sections; the skull's face is carved in: brows, sockets, cheeks. */
    private static float[][] loft(float[][] sections, boolean face) {
        int rows = sections.length;
        float[][] p = new float[rows][(AROUND + 1) * 6];
        for (int j = 0; j < rows; j++) {
            float[] s = sections[j];
            for (int i = 0; i <= AROUND; i++) {
                double a = Math.PI * 2 * i / AROUND;
                float c = pow((float) Math.cos(a), s[5]), n = pow((float) Math.sin(a), s[5]);
                float x = s[2] * c, y = s[1] + (n > 0 ? s[3] : s[4]) * n, z = s[0];
                if (face) {
                    float side = Math.abs(x);
                    float brow = bump(z, 0.45f, 0.07f) * bump(side, 0.15f, 0.08f) * Math.max(0, n);
                    float socket = bump(z, 0.53f, 0.05f) * bump(side, 0.15f, 0.06f) * Math.max(0, n);
                    float bridge = bump(side, 0f, 0.06f) * Math.max(0, n) * (z > 0.45f && z < 0.95f ? 1 : 0);
                    float cheek = bump(z, 0.36f, 0.12f) * bump(y, -0.02f, 0.1f);
                    y += 0.05f * brow - 0.05f * socket + 0.022f * bridge;
                    x += Math.signum(x) * 0.045f * cheek;
                    z += 0.05f * brow;
                    // the whisker pads: two round cushions either side of a groove under the nose
                    float lip = bump(z, 0.80f, 0.1f) * bump(side, 0.13f, 0.08f) * Math.max(0, 0.5f - n);
                    y -= 0.045f * lip;
                    x += Math.signum(x) * 0.035f * lip;
                    z += 0.02f * lip;
                }
                p[j][i * 6] = x;
                p[j][i * 6 + 1] = y;
                p[j][i * 6 + 2] = z;
            }
        }
        for (int j = 0; j < rows; j++) {
            for (int i = 0; i <= AROUND; i++) {
                int before = (i + AROUND - 1) % AROUND, after = (i + 1) % AROUND;
                int lo = Math.max(0, j - 1), hi = Math.min(rows - 1, j + 1);
                float ax = p[j][after * 6] - p[j][before * 6], ay = p[j][after * 6 + 1] - p[j][before * 6 + 1], az = p[j][after * 6 + 2] - p[j][before * 6 + 2];
                int k = i % AROUND * 6;
                float bx = p[hi][k] - p[lo][k], by = p[hi][k + 1] - p[lo][k + 1], bz = p[hi][k + 2] - p[lo][k + 2];
                float nx = ay * bz - az * by, ny = az * bx - ax * bz, nz = ax * by - ay * bx;
                float len = (float) Math.sqrt(nx * nx + ny * ny + nz * nz);
                if (len < 1e-7f) {
                    nx = 0;
                    ny = 0;
                    nz = j == 0 ? -1 : 1;
                    len = 1;
                }
                p[j][i * 6 + 3] = nx / len;
                p[j][i * 6 + 4] = ny / len;
                p[j][i * 6 + 5] = nz / len;
            }
        }
        return p;
    }

    private static float bump(float v, float at, float wide) {
        float d = (v - at) / wide;
        return (float) Math.exp(-d * d);
    }

    private static float pow(float v, float p) {
        return Math.signum(v) * (float) Math.pow(Math.abs(v), p);
    }

    private static void mesh(VertexConsumer vc, PoseStack.Pose pose, float[][] m, int row, float fire, float alpha, int seed) {
        Matrix4f at = pose.pose();
        Matrix3f n = pose.normal();
        for (int j = 0; j + 1 < m.length; j++) {
            for (int i = 0; i < AROUND; i++) {
                put(vc, at, n, m, j, i, row, fire, alpha, seed);
                put(vc, at, n, m, j, i + 1, row, fire, alpha, seed);
                put(vc, at, n, m, j + 1, i + 1, row, fire, alpha, seed);
                put(vc, at, n, m, j + 1, i, row, fire, alpha, seed);
            }
        }
    }

    private static void put(VertexConsumer vc, Matrix4f at, Matrix3f n, float[][] m, int j, int i, int row, float fire, float alpha, int seed) {
        float[] r = m[j];
        int k = i * 6;
        Chakra.vertex(vc, at, n, r[k], r[k + 1], r[k + 2], i / (float) AROUND, j / (float) (m.length - 1), r[k + 3], r[k + 4], r[k + 5], row,
                Chakra.FIGURE, fire, alpha, Chakra.INK, seed);
    }

    /**
     * Draws the head.
     *
     * @param open how far the jaws stand open, 0-1
     * @param grow 0-1 as it forms out of the fist: the mane first, the face last
     */
    static void draw(PoseStack stack, MultiBufferSource buffers, Tones tones, float time, float open, float grow, float alpha, int seed) {
        int row = Chakra.row(tones);
        PoseStack.Pose pose = stack.last();
        // behind the face: the mane, three rows of tongues, the back row the longest
        int deep = Chakra.row(new Tones(tones.mid(), Chakra.lerp(tones.mid(), tones.edge(), 0.55f), tones.edge()));
        mesh(buffers.getBuffer(Chakra.SHELL), pose, RUFF, deep, 1f, alpha * Mth.clamp(grow * 1.4f, 0f, 1f), seed + 9);
        mane(buffers.getBuffer(Chakra.SHEET), pose, row, deep, time, grow, alpha, seed);
        float faceAlpha = alpha * Mth.clamp((grow - 0.35f) / 0.5f, 0f, 1f);
        if (faceAlpha <= 0.02f) {
            return;
        }
        VertexConsumer solid = buffers.getBuffer(Chakra.SHELL);
        ears(solid, pose, row, deep, faceAlpha, seed);
        float hang = 0.06f + 0.62f * open; // radians the jaw hangs
        stack.pushPose();
        stack.translate(0, HINGE_Y, HINGE_Z);
        stack.mulPose(com.mojang.math.Axis.XP.rotation(hang));
        mesh(solid, stack.last(), JAW, row, 0.8f, faceAlpha, seed + 3);
        int white = Chakra.row(TEETH);
        mesh(solid, stack.last(), THROAT, Chakra.row(DARK), 0.2f, faceAlpha, seed + 5);
        VertexConsumer tufts = buffers.getBuffer(Chakra.SHEET);
        for (int i = 0; i < 9; i++) { // the beard, off the chin and along the jaw
            float back = i / 2 / 4f, sideways = i == 0 ? 0 : (i % 2 == 0 ? 1 : -1) * (0.05f + 0.13f * back);
            float wave = Noise.noise(time * 2.4f + i * 2.1f, 9f, seed * 0.13f) - 0.5f;
            tongue(tufts, stack.last(), sideways, -0.10f, 0.50f - 0.42f * back, sideways * 1.2f + wave * 0.3f, -1f, -0.35f - 0.7f * back, 1, 0,
                    (0.26f + 0.12f * back) * (1f + 0.4f * wave), 0.06f, i % 3 == 0 ? row : deep, faceAlpha, seed + i * 13);
        }
        for (int side = -1; side <= 1; side += 2) { // the lower fangs
            tooth(solid, stack.last(), side * 0.10f, 0.03f, 0.455f, 0.03f, 0.115f, white, faceAlpha);
            tooth(solid, stack.last(), side * 0.04f, 0.03f, 0.49f, 0.015f, 0.035f, white, faceAlpha);
            for (int i = 0; i < 3; i++) {
                tooth(solid, stack.last(), side * 0.135f, 0.03f, 0.35f - 0.085f * i, 0.022f, 0.05f, white, faceAlpha);
            }
        }
        stack.popPose();
        mesh(solid, pose, SKULL, row, 0.8f, faceAlpha, seed);
        for (int side = -1; side <= 1; side += 2) { // the upper fangs, longer, outside the lower ones
            tooth(solid, pose, side * 0.13f, -0.11f, 0.825f, 0.036f, -0.175f, white, faceAlpha);
            tooth(solid, pose, side * 0.045f, -0.10f, 0.865f, 0.017f, -0.045f, white, faceAlpha);
            for (int i = 0; i < 3; i++) {
                tooth(solid, pose, side * 0.155f, -0.12f, 0.70f - 0.085f * i, 0.024f, -0.06f, white, faceAlpha);
            }
        }
        features(buffers, pose, tones, faceAlpha, time, seed);
    }

    /** A four-sided fang, {@code length} up (or down, when negative) from its root. */
    private static void tooth(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float r, float length, int row, float alpha) {
        Matrix4f m = pose.pose();
        Matrix3f n = pose.normal();
        float tipZ = z - 0.012f * Math.signum(length);
        for (int i = 0; i < 4; i++) {
            double a0 = Math.PI / 2 * i + Math.PI / 4, a1 = a0 + Math.PI / 2;
            if (length < 0) {
                double swap = a0;
                a0 = a1;
                a1 = swap;
            }
            float x0 = (float) Math.cos(a0) * r, z0 = (float) Math.sin(a0) * r, x1 = (float) Math.cos(a1) * r, z1 = (float) Math.sin(a1) * r;
            float nx = (x0 + x1) / 2 / r, nz = (z0 + z1) / 2 / r;
            Chakra.vertex(vc, m, n, x + x0, y, z + z0, 0, 0, nx, 0.2f, nz, row, Chakra.FIGURE, 0, alpha, 0, 1);
            Chakra.vertex(vc, m, n, x, y + length, tipZ, 0, 1, nx, 0.2f, nz, row, Chakra.FIGURE, 0, alpha, 0, 1);
            Chakra.vertex(vc, m, n, x, y + length, tipZ, 0, 1, nx, 0.2f, nz, row, Chakra.FIGURE, 0, alpha, 0, 1);
            Chakra.vertex(vc, m, n, x + x1, y, z + z1, 1, 0, nx, 0.2f, nz, row, Chakra.FIGURE, 0, alpha, 0, 1);
        }
    }

    private static void ears(VertexConsumer vc, PoseStack.Pose pose, int light, int deep, float alpha, int seed) {
        Matrix4f m = pose.pose();
        Matrix3f n = pose.normal();
        int steps = 8;
        for (int side = -1; side <= 1; side += 2) {
            float cx = side * 0.29f, cy = 0.29f, cz = 0.33f;
            for (int face = -1; face <= 1; face += 2) { // the cup in front, dark inside; the back behind
                int row = face > 0 ? deep : light;
                for (int i = 0; i < steps; i++) {
                    double a0 = Math.PI * i / steps, a1 = Math.PI * (i + 1) / steps;
                    if (side * face > 0) {
                        double swap = a0;
                        a0 = a1;
                        a1 = swap;
                    }
                    ear(vc, m, n, cx, cy, cz, side, face, 0, row, alpha, seed);
                    ear(vc, m, n, cx, cy, cz, side, face, 0, row, alpha, seed);
                    earRim(vc, m, n, cx, cy, cz, side, face, a0, row, alpha, seed);
                    earRim(vc, m, n, cx, cy, cz, side, face, a1, row, alpha, seed);
                }
            }
        }
    }

    private static void ear(VertexConsumer vc, Matrix4f m, Matrix3f n, float cx, float cy, float cz, int side, int face, float up, int row, float alpha, int seed) {
        Chakra.vertex(vc, m, n, cx + side * 0.03f, cy + 0.05f + up, cz - 0.03f + (face > 0 ? -0.012f : -0.03f), 0.5f, 0.2f, side * 0.3f, face > 0 ? -0.2f : 0.5f,
                face, row, Chakra.FIGURE, 0.5f, alpha, 0, seed);
    }

    private static void earRim(VertexConsumer vc, Matrix4f m, Matrix3f n, float cx, float cy, float cz, int side, int face, double a, int row, float alpha, int seed) {
        float x = (float) Math.cos(a) * 0.13f, y = (float) Math.pow(Math.sin(a), 0.7) * 0.23f;
        Chakra.vertex(vc, m, n, cx + side * 0.03f + x + side * y * 0.35f, cy + y, cz + 0.015f - y * 0.12f, 0.5f + x, y, side * 0.4f, 0.7f, face * 0.6f, row,
                Chakra.FIGURE, 0.5f, alpha, Chakra.INK, seed);
    }

    /** Eyes that burn, a dark brow over each, the nose, the line of the mouth and the whisker marks. */
    private static void features(MultiBufferSource buffers, PoseStack.Pose pose, Tones tones, float alpha, float time, int seed) {
        VertexConsumer sheet = buffers.getBuffer(Chakra.SHEET);
        Matrix4f m = pose.pose();
        Matrix3f n = pose.normal();
        int dark = Chakra.row(DARK), white = Chakra.row(TEETH);
        for (int side = -1; side <= 1; side += 2) {
            // the socket's shadow, then the eye: a slanted almond, its outer corner high
            stroke(sheet, m, n, side * 0.075f, 0.165f, 0.602f, side * 0.235f, 0.235f, 0.50f, 0.062f, 0.03f, dark, alpha);
            stroke(sheet, m, n, side * 0.085f, 0.172f, 0.612f, side * 0.215f, 0.222f, 0.527f, 0.040f, 0.03f, white, alpha);
            stroke(sheet, m, n, side * 0.055f, 0.218f, 0.585f, side * 0.265f, 0.292f, 0.475f, 0.026f, 0.03f, dark, alpha * 0.9f);
            // the mouth's line, up at the corner
            stroke(sheet, m, n, side * 0.01f, -0.055f, 0.935f, side * 0.17f, -0.115f, 0.885f, 0.016f, 0.05f, dark, alpha * 0.85f);
            stroke(sheet, m, n, side * 0.17f, -0.125f, 0.89f, side * 0.265f, -0.085f, 0.53f, 0.016f, 0.05f, dark, alpha * 0.85f);
            for (int i = 0; i < 3; i++) {
                stroke(sheet, m, n, side * 0.20f, -0.02f - 0.035f * i, 0.86f - 0.02f * i, side * 0.25f, 0.0f - 0.045f * i, 0.71f, 0.009f, 0.05f, dark, alpha * 0.7f);
            }
        }
        // the nose: a broad dark wedge
        for (int side = -1; side <= 1; side += 2) {
            Chakra.vertex(sheet, m, n, 0, 0.135f, 0.935f, 0.5f, 0.5f, 0, 0.3f, 1, dark, Chakra.FIGURE, 0.2f, alpha, 0, seed);
            Chakra.vertex(sheet, m, n, side * 0.13f, 0.14f, 0.92f, 1f, 0.6f, 0, 0.3f, 1, dark, Chakra.FIGURE, 0.2f, alpha, 0, seed);
            Chakra.vertex(sheet, m, n, side * 0.085f, 0.04f, 0.968f, 0.8f, 0.3f, 0, 0.3f, 1, dark, Chakra.FIGURE, 0.2f, alpha, 0, seed);
            Chakra.vertex(sheet, m, n, 0, -0.055f, 0.972f, 0.5f, 0, 0, 0.3f, 1, dark, Chakra.FIGURE, 0.2f, alpha, 0, seed);
        }
        VertexConsumer glow = buffers.getBuffer(Chakra.GLOW);
        int row = Chakra.row(tones);
        for (int side = -1; side <= 1; side += 2) { // a trail of light off each eye
            float flick = 0.8f + 0.2f * Noise.noise(time * 9f, side * 3f, seed);
            stroke(glow, m, n, side * 0.12f, 0.185f, 0.60f, side * 0.33f, 0.31f, 0.34f, 0.05f * flick, 0.02f, row, alpha * 0.8f);
        }
    }

    /** A stroke thin at both ends lying on the head from one point to another, {@code half} wide, lifted off by {@code lift}. */
    private static void stroke(VertexConsumer vc, Matrix4f m, Matrix3f n, float ax, float ay, float az, float bx, float by, float bz, float half, float lift, int row, float alpha) {
        // across the stroke, and roughly out of the face: up and forward
        float dx = bx - ax, dy = by - ay, dz = bz - az;
        float ox = Math.signum(ax + bx) * 0.35f, oy = 0.45f, oz = 0.8f;
        float sx = dy * oz - dz * oy, sy = dz * ox - dx * oz, sz = dx * oy - dy * ox;
        float len = (float) Math.sqrt(sx * sx + sy * sy + sz * sz);
        sx *= half / len;
        sy *= half / len;
        sz *= half / len;
        float lx = ox * lift * 0.4f, ly = oy * lift * 0.4f, lz = oz * lift * 0.4f;
        Chakra.vertex(vc, m, n, ax - sx + lx, ay - sy + ly, az - sz + lz, 0, 0, ox, oy, oz, row, Chakra.STROKE, 0f, alpha, 0, 0);
        Chakra.vertex(vc, m, n, ax + sx + lx, ay + sy + ly, az + sz + lz, 1, 0, ox, oy, oz, row, Chakra.STROKE, 0f, alpha, 0, 0);
        Chakra.vertex(vc, m, n, bx + sx + lx, by + sy + ly, bz + sz + lz, 1, 1, ox, oy, oz, row, Chakra.STROKE, 0f, alpha, 0, 0);
        Chakra.vertex(vc, m, n, bx - sx + lx, by - sy + ly, bz - sz + lz, 0, 1, ox, oy, oz, row, Chakra.STROKE, 0f, alpha, 0, 0);
    }

    /** Rows of tongues, back to front: z of the root, its radius, how long, how far it sweeps back, how many. */
    private static final float[][] MANE = {{-0.42f, 0.27f, 0.62f, 2.2f, 11}, {-0.18f, 0.38f, 0.62f, 1.5f, 14}, {0.02f, 0.41f, 0.56f, 1.0f, 16}, {0.16f, 0.39f, 0.46f, 0.7f, 18},
                {0.27f, 0.395f, 0.36f, 0.75f, 20}, {0.37f, 0.365f, 0.27f, 1.1f, 20}};

    private static void mane(VertexConsumer vc, PoseStack.Pose pose, int light, int deep, float time, float grow, float alpha, int seed) {
        for (int r = 0; r < MANE.length; r++) {
            float[] ring = MANE[r];
            int count = (int) ring[4];
            for (int i = 0; i < count; i++) {
                double a = Math.PI * 2 * (i + 0.5 * r) / count;
                float c = (float) Math.cos(a), s = (float) Math.sin(a);
                if (r == MANE.length - 1 && s < -0.35f) {
                    continue; // the jaw hangs there
                }
                float wave = Noise.noise(time * 2.2f + i * 1.7f, r * 5.1f, seed * 0.13f) - 0.5f;
                // longer under the chin and over the crown than at the cheeks
                float length = ring[2] * (1f + 0.3f * Math.abs(s) + 0.45f * wave) * Mth.clamp(grow * 1.6f - 0.12f * r, 0f, 1f);
                if (length < 0.03f) {
                    continue;
                }
                tongue(vc, pose, c * ring[1] * 0.92f, 0.03f + s * ring[1] * 0.92f, ring[0], c + wave * -s * 0.5f, s + wave * c * 0.5f + 0.18f, -ring[3] * (0.9f + 0.5f * wave),
                        -s, c, length, (float) (Math.PI * ring[1] / count) * 2.1f, (i + r) % 3 == 0 ? light : deep, alpha * 0.97f, seed + i * 7 + r * 53);
            }
        }
    }

    /** One tongue of fire from its root along a direction, {@code half} wide to each side along (tx, ty). */
    private static void tongue(VertexConsumer vc, PoseStack.Pose pose, float x, float y, float z, float dx, float dy, float dz, float tx, float ty, float length, float half,
                               int row, float alpha, int seed) {
        Matrix4f m = pose.pose();
        Matrix3f n = pose.normal();
        float len = length / (float) Math.sqrt(dx * dx + dy * dy + dz * dz), full = 0.55f;
        dx *= len;
        dy *= len;
        dz *= len;
        tx *= half;
        ty *= half;
        Chakra.vertex(vc, m, n, x - tx, y - ty, z, 0, 0, dx, dy, 0, row, Chakra.FLAME, full, alpha, Chakra.INK, seed);
        Chakra.vertex(vc, m, n, x + tx, y + ty, z, 1, 0, dx, dy, 0, row, Chakra.FLAME, full, alpha, Chakra.INK, seed);
        Chakra.vertex(vc, m, n, x + tx + dx, y + ty + dy, z + dz, 1, 1, dx, dy, 0, row, Chakra.FLAME, full, alpha, Chakra.INK, seed);
        Chakra.vertex(vc, m, n, x - tx + dx, y - ty + dy, z + dz, 0, 1, dx, dy, 0, row, Chakra.FLAME, full, alpha, Chakra.INK, seed);
    }
}
