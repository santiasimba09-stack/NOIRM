package com.noirm.client.ink;

import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.function.Consumer;

/**
 * The heads of the beasts jutsu take the shape of, modelled here from sections like a boat's hull: the dragon (fire, water, earth,
 * lightning, wood), the shark. A head looks along +z, about 2 long, its neck at 0.
 */
public final class InkHeads {
    static final InkMesh DRAGON_TOP = new InkMesh(), DRAGON_JAW = new InkMesh(), DRAGON_HORNS = new InkMesh(), DRAGON_FANGS = new InkMesh(), DRAGON_LOWER_FANGS = new InkMesh(),
            DRAGON_EYES = new InkMesh(), DRAGON_MANE = new InkMesh(), DRAGON_BROWS = new InkMesh();
    static final InkMesh SHARK_TOP = new InkMesh(), SHARK_JAW = new InkMesh(), SHARK_TEETH = new InkMesh(), SHARK_LOWER_TEETH = new InkMesh(), SHARK_EYES = new InkMesh(), SHARK_FIN = new InkMesh();
    static final InkMesh HOUND_TOP = new InkMesh(), HOUND_JAW = new InkMesh(), HOUND_EARS = new InkMesh(), CAT_EARS = new InkMesh(), HOUND_FANGS = new InkMesh(), HOUND_LOWER_FANGS = new InkMesh(), HOUND_EYES = new InkMesh(),
            HOUND_MANE = new InkMesh();
    static final InkMesh BIRD_BODY = new InkMesh(), BIRD_WING = new InkMesh();

    private InkHeads() {}

    /** z, middle height, half width, height above, height below, how square (1 round, 0.5 boxy). */
    static void loft(InkMesh m, float[][] sections, int sides, int smooth) {
        int rows = (sections.length - 1) * smooth;
        Vector3f[][] at = new Vector3f[rows + 1][sides];
        for (int i = 0; i <= rows; i++) {
            float t = i / (float) smooth;
            int k = Math.min(sections.length - 2, (int) t);
            float f = t - k;
            float[] s = new float[6];
            for (int c = 0; c < 6; c++) {
                float a = sections[Math.max(0, k - 1)][c], b = sections[k][c], d = sections[k + 1][c], e = sections[Math.min(sections.length - 1, k + 2)][c];
                s[c] = 0.5f * (2 * b + (d - a) * f + (2 * a - 5 * b + 4 * d - e) * f * f + (3 * b - a - 3 * d + e) * f * f * f);
            }
            for (int j = 0; j < sides; j++) {
                float a = j / (float) sides * Mth.TWO_PI, cos = Mth.cos(a), sin = Mth.sin(a);
                float x = Math.signum(cos) * (float) Math.pow(Math.abs(cos), s[5]) * Math.max(0, s[2]);
                float y = Math.signum(sin) * (float) Math.pow(Math.abs(sin), s[5]) * Math.max(0, sin > 0 ? s[3] : s[4]);
                at[i][j] = new Vector3f(x, s[1] + y, s[0]);
            }
        }
        Vector3f[][] n = new Vector3f[rows + 1][sides];
        for (int i = 0; i <= rows; i++) {
            for (int j = 0; j < sides; j++) {
                Vector3f along = new Vector3f(at[Math.min(rows, i + 1)][j]).sub(at[Math.max(0, i - 1)][j]), round = new Vector3f(at[i][(j + 1) % sides]).sub(at[i][(j + sides - 1) % sides]);
                n[i][j] = round.cross(along);
                if (n[i][j].lengthSquared() < 1e-10f) {
                    n[i][j].set(0, 0, i == 0 ? -1 : 1);
                }
                n[i][j].normalize();
                Vector3f out = new Vector3f(at[i][j]).sub(0, middle(at[i]), at[i][j].z);
                if (n[i][j].dot(out) < 0) {
                    n[i][j].negate();
                }
            }
        }
        for (int i = 0; i < rows; i++) {
            for (int j = 0; j < sides; j++) {
                int l = (j + 1) % sides;
                put(m, at[i][j], n[i][j], i, j, rows, sides);
                put(m, at[i][l], n[i][l], i, j + 1, rows, sides);
                put(m, at[i + 1][l], n[i + 1][l], i + 1, j + 1, rows, sides);
                put(m, at[i][j], n[i][j], i, j, rows, sides);
                put(m, at[i + 1][l], n[i + 1][l], i + 1, j + 1, rows, sides);
                put(m, at[i + 1][j], n[i + 1][j], i + 1, j, rows, sides);
            }
        }
        for (int end = 0; end < 2; end++) { // closed at both ends
            int i = end * rows;
            Vector3f c = new Vector3f(0, middle(at[i]), at[i][0].z), out = new Vector3f(0, 0, end * 2 - 1);
            for (int j = 0; j < sides; j++) {
                put(m, c, out, i, j, rows, sides);
                put(m, at[i][j], out, i, j, rows, sides);
                put(m, at[i][(j + 1) % sides], out, i, j + 1, rows, sides);
            }
        }
    }

    private static float middle(Vector3f[] ring) {
        float y = 0;
        for (Vector3f v : ring) {
            y += v.y;
        }
        return y / ring.length;
    }

    private static void put(InkMesh m, Vector3f p, Vector3f n, int i, int j, int rows, int sides) {
        m.corner(p.x, p.y, p.z, n.x, n.y, n.z, j / (float) sides, i / (float) rows);
    }

    /** A horn, tooth, whisker or lock: thick at {@code thick[0]}, bent through its points to a tip. */
    static void horn(InkMesh m, float thick, float flat, float... points) {
        int n = points.length / 3, cuts = Math.max(3, (n - 1) * 4), sides = 6;
        Vector3f[] line = new Vector3f[cuts + 1];
        for (int i = 0; i <= cuts; i++) {
            float t = i / (float) cuts * (n - 1);
            int k = Math.min(n - 2, (int) t);
            float f = t - k;
            Vector3f v = new Vector3f();
            for (int c = 0; c < 3; c++) {
                float a = points[Math.max(0, k - 1) * 3 + c], b = points[k * 3 + c], d = points[(k + 1) * 3 + c], e = points[Math.min(n - 1, k + 2) * 3 + c];
                v.setComponent(c, 0.5f * (2 * b + (d - a) * f + (2 * a - 5 * b + 4 * d - e) * f * f + (3 * b - a - 3 * d + e) * f * f * f));
            }
            line[i] = v;
        }
        Vector3f[][] at = new Vector3f[cuts + 1][sides], nn = new Vector3f[cuts + 1][sides];
        for (int i = 0; i <= cuts; i++) {
            Vector3f d = new Vector3f(line[Math.min(cuts, i + 1)]).sub(line[Math.max(0, i - 1)]).normalize();
            Vector3f side = new Vector3f(d).cross(Math.abs(d.y) > 0.95f ? new Vector3f(0, 0, 1) : new Vector3f(0, 1, 0)).normalize(), up = new Vector3f(side).cross(d);
            float w = thick * (1 - (float) Math.pow(i / (float) cuts, 1.4));
            for (int j = 0; j < sides; j++) {
                float a = j / (float) sides * Mth.TWO_PI;
                nn[i][j] = new Vector3f(side).mul(Mth.cos(a) * flat).add(new Vector3f(up).mul(Mth.sin(a))).normalize();
                at[i][j] = new Vector3f(line[i]).add(new Vector3f(side).mul(Mth.cos(a) * w * flat)).add(new Vector3f(up).mul(Mth.sin(a) * w));
            }
        }
        for (int i = 0; i < cuts; i++) {
            for (int j = 0; j < sides; j++) {
                int l = (j + 1) % sides;
                put(m, at[i][j], nn[i][j], i, j, cuts, sides);
                put(m, at[i][l], nn[i][l], i, j + 1, cuts, sides);
                put(m, at[i + 1][l], nn[i + 1][l], i + 1, j + 1, cuts, sides);
                put(m, at[i][j], nn[i][j], i, j, cuts, sides);
                put(m, at[i + 1][l], nn[i + 1][l], i + 1, j + 1, cuts, sides);
                put(m, at[i + 1][j], nn[i + 1][j], i + 1, j, cuts, sides);
            }
        }
    }

    /** The same on both sides. */
    static void horns(InkMesh m, float thick, float flat, float... points) {
        horn(m, thick, flat, points);
        float[] other = points.clone();
        for (int i = 0; i < other.length; i += 3) {
            other[i] = -other[i];
        }
        horn(m, thick, flat, other);
    }

    private static void eye(InkMesh m, float x, float y, float z, float size, float turn) {
        for (int side = -1; side <= 1; side += 2) {
            m.add(InkShapes.ball(2), new Matrix4f().translate(x * side, y, z).rotateZ(turn * side).rotateY(0.45f * side).scale(size * 0.34f, size * 0.42f, size), null);
        }
    }

    static {
        // ---- the dragon
        loft(DRAGON_TOP, new float[][] {{-0.75f, 0.05f, 0.5f, 0.42f, 0.4f, 0.9f}, {-0.35f, 0.1f, 0.68f, 0.56f, 0.4f, 0.8f}, {0.05f, 0.12f, 0.7f, 0.6f, 0.24f, 0.7f}, {0.3f, 0.12f, 0.52f, 0.42f, 0.18f, 0.7f},
                {0.7f, 0.1f, 0.4f, 0.27f, 0.14f, 0.65f}, {1.1f, 0.1f, 0.4f, 0.27f, 0.15f, 0.65f}, {1.32f, 0.12f, 0.42f, 0.34f, 0.18f, 0.75f}, {1.5f, 0.06f, 0.3f, 0.2f, 0.16f, 0.85f}, {1.58f, 0.02f, 0.08f, 0.06f, 0.06f, 1f}}, 16, 4);
        horns(DRAGON_TOP, 0.16f, 0.8f, 0.2f, 0.34f, 1.2f, 0.3f, 0.5f, 1.32f, 0.26f, 0.46f, 1.5f); // nostrils
        horns(DRAGON_TOP, 0.13f, 0.7f, 0.42f, 0.06f, 0.95f, 0.5f, 0.0f, 1.12f, 0.4f, -0.16f, 1.38f); // lips drawn up
        loft(DRAGON_JAW, new float[][] {{-0.4f, 0f, 0.42f, 0.14f, 0.24f, 0.8f}, {0f, -0.02f, 0.46f, 0.1f, 0.24f, 0.75f}, {0.5f, -0.02f, 0.34f, 0.06f, 0.18f, 0.7f}, {1.05f, 0.03f, 0.31f, 0.06f, 0.2f, 0.7f}, {1.28f, 0.08f, 0.2f, 0.05f, 0.18f, 0.85f},
                {1.36f, 0.08f, 0.05f, 0.02f, 0.05f, 1f}}, 14, 4);
        horns(DRAGON_JAW, 0.13f, 0.6f, 0.12f, -0.18f, 1.1f, 0.16f, -0.42f, 1.02f, 0.12f, -0.66f, 0.72f); // beard
        horns(DRAGON_JAW, 0.15f, 0.5f, 0.36f, -0.1f, 0.1f, 0.6f, -0.34f, -0.2f, 0.72f, -0.4f, -0.75f);
        horns(DRAGON_HORNS, 0.19f, 0.95f, 0.34f, 0.5f, -0.3f, 0.56f, 0.98f, -0.8f, 0.6f, 1.14f, -1.5f, 0.86f, 1.52f, -2.1f);
        horns(DRAGON_HORNS, 0.11f, 0.9f, 0.55f, 0.98f, -0.8f, 0.72f, 1.34f, -0.9f, 0.86f, 1.62f, -1.2f);
        horns(DRAGON_HORNS, 0.1f, 0.9f, 0.62f, 0.3f, -0.4f, 1.0f, 0.5f, -0.8f, 1.16f, 0.52f, -1.35f);
        horns(DRAGON_BROWS, 0.19f, 0.6f, 0.2f, 0.46f, 0.62f, 0.46f, 0.6f, 0.3f, 0.66f, 0.66f, -0.1f, 0.86f, 0.82f, -0.6f); // a heavy brow over the eye
        for (int i = 0; i < 6; i++) { // the ridge down its nose and head
            horn(DRAGON_BROWS, 0.12f - i * 0.004f, 0.45f, 0, 0.3f + 0.075f * i, 0.95f - i * 0.28f, 0, 0.5f + 0.085f * i, 0.8f - i * 0.3f, 0, 0.62f + 0.1f * i, 0.5f - i * 0.34f);
        }
        float[][] fangs = {{0.33f, 1.38f, 0.46f}, {0.37f, 1.18f, 0.24f}, {0.36f, 1.0f, 0.2f}, {0.36f, 0.82f, 0.3f}, {0.38f, 0.64f, 0.18f}, {0.42f, 0.48f, 0.16f}, {0.13f, 1.5f, 0.22f}};
        for (float[] f : fangs) {
            horns(DRAGON_FANGS, 0.055f + f[2] * 0.06f, 0.9f, f[0], 0.0f, f[1], f[0] * 1.02f, -f[2] * 0.5f, f[1] + 0.02f, f[0] * 0.96f, -f[2], f[1] - f[2] * 0.22f);
        }
        float[][] low = {{0.24f, 1.24f, 0.4f}, {0.29f, 1.04f, 0.2f}, {0.29f, 0.86f, 0.2f}, {0.3f, 0.66f, 0.26f}, {0.32f, 0.48f, 0.15f}, {0.09f, 1.3f, 0.18f}};
        for (float[] f : low) {
            horns(DRAGON_LOWER_FANGS, 0.05f + f[2] * 0.06f, 0.9f, f[0], 0.02f, f[1], f[0] * 1.03f, f[2] * 0.5f, f[1] + 0.02f, f[0], f[2], f[1] - f[2] * 0.2f);
        }
        eye(DRAGON_EYES, 0.5f, 0.36f, 0.3f, 0.21f, -0.35f);
        java.util.Random r = new java.util.Random(9);
        for (int i = 0; i < 15; i++) { // the mane, streaming back
            float a = (i / 14f * 2 - 1) * 2.35f + Mth.HALF_PI, d = 0.52f, l = 1.0f + r.nextFloat() * 0.9f;
            float x = Mth.cos(a), y = Mth.sin(a);
            horn(DRAGON_MANE, 0.2f, 0.55f, x * d, y * d, -0.45f, x * (d + 0.4f), y * (d + 0.36f) + 0.08f, -0.95f, x * (d + 0.42f), y * (d + 0.4f) + 0.05f, -0.9f - l * 0.55f, x * (d + 0.7f), y * (d + 0.66f) + 0.2f, -0.9f - l);
        }

        // ---- the shark
        loft(SHARK_TOP, new float[][] {{-1.2f, 0.05f, 0.62f, 0.6f, 0.5f, 0.95f}, {-0.5f, 0.08f, 0.68f, 0.62f, 0.36f, 0.9f}, {0f, 0.1f, 0.62f, 0.5f, 0.2f, 0.85f}, {0.5f, 0.12f, 0.5f, 0.34f, 0.14f, 0.85f}, {0.95f, 0.14f, 0.32f, 0.2f, 0.12f, 0.9f}, {1.25f, 0.14f, 0.1f, 0.08f, 0.07f, 1f}}, 16, 4);
        loft(SHARK_JAW, new float[][] {{-0.8f, -0.1f, 0.5f, 0.12f, 0.34f, 0.9f}, {-0.2f, -0.06f, 0.48f, 0.08f, 0.26f, 0.8f}, {0.25f, 0f, 0.38f, 0.05f, 0.18f, 0.8f}, {0.52f, 0.05f, 0.16f, 0.03f, 0.1f, 0.9f}}, 14, 4);
        for (int i = 0; i < 8; i++) {
            float a = i / 7f, x = 0.5f - 0.36f * a * a, z = 0.02f + 0.66f * a;
            horns(SHARK_TEETH, 0.07f, 0.5f, x, 0f, z, x, -0.1f, z + 0.01f, x * 0.96f, -0.22f, z - 0.02f);
            horns(SHARK_LOWER_TEETH, 0.06f, 0.5f, x * 0.82f, 0.02f, z * 0.72f, x * 0.82f, 0.1f, z * 0.72f, x * 0.8f, 0.2f, z * 0.72f - 0.02f);
        }
        eye(SHARK_EYES, 0.52f, 0.28f, 0.28f, 0.11f, -0.2f);
        horn(SHARK_FIN, 0.62f, 0.13f, 0, -0.1f, -1.0f, 0, 0.75f, -1.35f, 0, 1.5f, -2.0f);
        horns(SHARK_FIN, 0.13f, 3.2f, 0.2f, -0.1f, -1.0f, 1.0f, -0.4f, -1.4f, 1.7f, -0.62f, -2.1f);
        for (int side = -1; side <= 1; side += 2) { // the gills
            for (int i = 0; i < 4; i++) {
                horn(SHARK_FIN, 0.05f, 0.6f, side * 0.6f, 0.3f, -0.55f - i * 0.16f, side * 0.68f, 0f, -0.6f - i * 0.16f, side * 0.6f, -0.24f, -0.52f - i * 0.16f);
            }
        }

        // ---- the hound and the panther
        loft(HOUND_TOP, new float[][] {{-0.7f, 0.02f, 0.44f, 0.4f, 0.4f, 0.95f}, {-0.3f, 0.12f, 0.56f, 0.46f, 0.32f, 0.85f}, {0.05f, 0.14f, 0.54f, 0.4f, 0.2f, 0.75f}, {0.3f, 0.12f, 0.4f, 0.26f, 0.14f, 0.7f}, {0.7f, 0.08f, 0.29f, 0.17f, 0.12f, 0.7f},
                {1.08f, 0.08f, 0.25f, 0.17f, 0.13f, 0.75f}, {1.22f, 0.08f, 0.16f, 0.12f, 0.1f, 0.9f}, {1.27f, 0.08f, 0.04f, 0.03f, 0.03f, 1f}}, 14, 3);
        loft(HOUND_JAW, new float[][] {{-0.35f, -0.02f, 0.34f, 0.08f, 0.2f, 0.85f}, {0.1f, -0.03f, 0.33f, 0.06f, 0.18f, 0.75f}, {0.6f, 0f, 0.22f, 0.05f, 0.13f, 0.75f}, {1.0f, 0.03f, 0.17f, 0.04f, 0.1f, 0.85f}, {1.08f, 0.04f, 0.04f, 0.02f, 0.03f, 1f}}, 12, 3);
        horns(HOUND_EARS, 0.19f, 0.5f, 0.32f, 0.4f, -0.22f, 0.46f, 0.82f, -0.4f, 0.5f, 1.1f, -0.72f);
        horns(HOUND_EARS, 0.11f, 0.6f, 0.2f, 0.38f, 0.34f, 0.42f, 0.5f, 0.12f, 0.6f, 0.58f, -0.2f); // brows
        horns(CAT_EARS, 0.17f, 0.75f, 0.34f, 0.36f, -0.3f, 0.48f, 0.62f, -0.44f, 0.5f, 0.72f, -0.62f);
        horns(CAT_EARS, 0.1f, 0.6f, 0.2f, 0.38f, 0.34f, 0.42f, 0.48f, 0.12f, 0.58f, 0.5f, -0.2f);
        float[][] bites = {{0.19f, 1.04f, 0.36f}, {0.23f, 0.8f, 0.16f}, {0.26f, 0.62f, 0.18f}, {0.3f, 0.42f, 0.14f}, {0.09f, 1.16f, 0.12f}};
        for (float[] f : bites) {
            horns(HOUND_FANGS, 0.05f + f[2] * 0.08f, 0.9f, f[0], 0f, f[1], f[0] * 1.02f, -f[2] * 0.5f, f[1] + 0.02f, f[0] * 0.95f, -f[2], f[1] - f[2] * 0.25f);
            horns(HOUND_LOWER_FANGS, 0.045f + f[2] * 0.06f, 0.9f, f[0] * 0.84f, 0.02f, f[1] - 0.12f, f[0] * 0.86f, f[2] * 0.4f, f[1] - 0.1f, f[0] * 0.84f, f[2] * 0.75f, f[1] - 0.14f);
        }
        eye(HOUND_EYES, 0.38f, 0.3f, 0.24f, 0.15f, -0.4f);
        for (int i = 0; i < 9; i++) { // the ruff on its neck
            float a = (i / 8f * 2 - 1) * 1.9f + Mth.HALF_PI, x = Mth.cos(a), y = Mth.sin(a), l = 0.7f + (i * 7 % 5) * 0.12f;
            horn(HOUND_MANE, 0.17f, 0.55f, x * 0.4f, y * 0.4f, -0.4f, x * 0.68f, y * 0.66f, -0.8f, x * 0.86f, y * 0.86f + 0.06f, -0.8f - l);
        }

        // ---- the clay bird: a round body, a beak, a tail, two bent wings
        loft(BIRD_BODY, new float[][] {{-0.9f, 0.08f, 0.12f, 0.05f, 0.05f, 1f}, {-0.4f, 0f, 0.3f, 0.24f, 0.24f, 1f}, {0.1f, 0f, 0.34f, 0.3f, 0.32f, 1f}, {0.42f, 0.16f, 0.2f, 0.2f, 0.2f, 1f}, {0.7f, 0.3f, 0.22f, 0.22f, 0.18f, 1f}, {0.92f, 0.28f, 0.1f, 0.08f, 0.08f, 1f}, {1.2f, 0.2f, 0.02f, 0.02f, 0.02f, 1f}}, 12, 3);
        horns(BIRD_BODY, 0.16f, 0.3f, 0.02f, 0.06f, -0.75f, 0.14f, 0.1f, -1.2f, 0.3f, 0.12f, -1.6f);
        horn(BIRD_WING, 0.09f, 3.4f, 0.2f, 0.1f, 0.1f, 0.9f, 0.34f, 0.12f, 1.5f, 0.3f, -0.2f, 2.0f, 0.12f, -0.75f);
        horn(BIRD_WING, 0.06f, 3f, 0.7f, 0.24f, 0f, 1.0f, 0.22f, -0.5f, 1.2f, 0.12f, -0.95f);
    }

    static void bird(Vec3At at, int stuff, InkTones tones, float size, float flap, float line, float broken, float seed) {
        part(BIRD_BODY, stuff, tones, at::put, size, line, broken, seed, 0, 0);
        for (int side = 0; side < 2; side++) {
            InkPass.Body b = InkPass.body(BIRD_WING, InkPass.LUMP, stuff, tones);
            at.put(b);
            if (side == 1) {
                b.place.rotateZ(Mth.PI); // the same wing turned over
            }
            b.place.rotateZ(side == 0 ? flap : -flap);
            b.size(size).ink(line).life(1, broken).seed(seed).bothSides();
        }
    }

    interface Vec3At {
        void put(InkPass.Body b);
    }

    /**
     * Draws the dragon's head. {@code place}: puts it in the world on a body. {@code open} 0-1: its jaws; {@code mane}: what its mane is
     * made of (0: none).
     */
    static void dragon(Consumer<InkPass.Body> place, int stuff, InkTones tones, InkTones bone, InkTones eyes, float size, float open, int mane, float line, float broken, float seed) {
        part(DRAGON_TOP, stuff, tones, place, size, line, broken, seed, -open * 0.32f, 0.05f);
        part(DRAGON_BROWS, stuff, tones, place, size, line, broken, seed + 1, -open * 0.32f, 0.05f);
        part(DRAGON_HORNS, stuff, tones, place, size, line, broken, seed + 2, -open * 0.32f, 0);
        part(DRAGON_FANGS, InkPass.PLAIN, bone, place, size, line * 0.6f, broken, seed, -open * 0.32f, 0);
        part(DRAGON_EYES, InkPass.PLAIN, eyes, place, size, line, broken, seed, -open * 0.32f, 0);
        part(DRAGON_JAW, stuff, tones, place, size, line, broken, seed + 3, open * 0.55f, 0.04f);
        part(DRAGON_LOWER_FANGS, InkPass.PLAIN, bone, place, size, line * 0.6f, broken, seed, open * 0.55f, 0);
        if (mane != 0) {
            part(DRAGON_MANE, mane, tones, place, size, line, broken, seed + 5, 0, 0.12f);
        }
    }

    static void shark(Consumer<InkPass.Body> place, int stuff, InkTones tones, InkTones bone, InkTones eyes, float size, float open, float line, float broken, float seed) {
        part(SHARK_TOP, stuff, tones, place, size, line, broken, seed, -open * 0.42f, 0.03f);
        part(SHARK_FIN, stuff, tones, place, size, line, broken, seed + 1, 0, 0.02f);
        part(SHARK_TEETH, InkPass.PLAIN, bone, place, size, line * 0.6f, broken, seed, -open * 0.42f, 0);
        part(SHARK_EYES, InkPass.PLAIN, eyes, place, size, line, broken, seed, -open * 0.42f, 0);
        part(SHARK_JAW, stuff, tones, place, size, line, broken, seed + 2, open * 0.6f, 0.03f);
        part(SHARK_LOWER_TEETH, InkPass.PLAIN, bone, place, size, line * 0.6f, broken, seed, open * 0.6f, 0);
    }

    /** A hound's head (or a panther's: shorter, flat ears, no ruff). */
    static void hound(Consumer<InkPass.Body> place, int stuff, InkTones tones, InkTones bone, InkTones eyes, float size, float open, boolean cat, float line, float broken, float seed) {
        Consumer<InkPass.Body> at = cat ? b -> {
            place.accept(b);
            b.place.scale(1.06f, 1, 0.8f);
        } : place;
        part(HOUND_TOP, stuff, tones, at, size, line, broken, seed, -open * 0.3f, 0.04f);
        part(cat ? CAT_EARS : HOUND_EARS, stuff, tones, at, size, line, broken, seed + 1, -open * 0.3f, 0.02f);
        part(HOUND_FANGS, InkPass.PLAIN, bone, at, size, line * 0.5f, broken, seed, -open * 0.3f, 0);
        part(HOUND_EYES, InkPass.PLAIN, eyes, at, size, line * 0.7f, broken, seed, -open * 0.3f, 0);
        part(HOUND_JAW, stuff, tones, at, size, line, broken, seed + 2, open * 0.6f, 0.03f);
        part(HOUND_LOWER_FANGS, InkPass.PLAIN, bone, at, size, line * 0.5f, broken, seed, open * 0.6f, 0);
        if (!cat) {
            part(HOUND_MANE, stuff, tones, at, size, line, broken, seed + 3, 0, 0.08f);
        }
    }

    private static void part(InkMesh mesh, int stuff, InkTones tones, Consumer<InkPass.Body> place, float size, float line, float broken, float seed, float pitch, float lumps) {
        InkPass.Body b = InkPass.body(mesh, InkPass.LUMP, stuff, tones);
        place.accept(b);
        if (pitch != 0) {
            b.place.translate(0, 0, -0.35f * size).rotateX(pitch).translate(0, pitch > 0 ? -0.16f * size : 0, 0.35f * size);
        } else {
            b.place.translate(0, 0, 0);
        }
        b.size(size).p(lumps, 2.4f, 5f, 0).ink(line).life(1, broken).seed(seed);
    }
}
