package com.noirm.client.eyes;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.client.vfx.Chakra;
import com.noirm.client.vfx.Noise;

/**
 * Chakra lines for a body that isn't shaped like a person (a wolf, a toad, a tailed beast): it listens to the boxes the
 * model is drawn from, takes the middle line of each, and joins them into one net that starts at the biggest box, where the heart
 * is ({@link ChakraLines} does people).
 */
final class CubeLines implements VertexConsumer {
    private static final int MOST = 56;

    /** For each box: the two ends of its middle line, how thick it is, how much it holds. */
    private final float[][] bones = new float[MOST][8];
    private final float[] box = new float[24 * 3], face = new float[18];
    private int corners, count;
    private final int[] near = new int[MOST];
    private final boolean[] joined = new boolean[MOST];

    CubeLines clear() {
        corners = count = 0;
        return this;
    }

    @Override
    public VertexConsumer vertex(double x, double y, double z) {
        box[corners * 3] = (float) x;
        box[corners * 3 + 1] = (float) y;
        box[corners * 3 + 2] = (float) z;
        if (++corners == 24) {
            corners = 0;
            take();
        }
        return this;
    }

    /** A whole box has been drawn: six faces, in whatever order. */
    private void take() {
        if (count >= MOST) {
            return;
        }
        float[] best = null, middle = new float[3];
        float longest = 0, volume = 1, thin = Float.MAX_VALUE;
        for (int i = 0; i < 72; i++) {
            middle[i % 3] += box[i] / 24f;
        }
        java.util.Arrays.fill(face, 0f);
        for (int i = 0; i < 72; i++) {
            face[i / 12 * 3 + i % 3] += box[i] / 4f - middle[i % 3] / 4f;
        }
        int used = 0;
        for (int f = 0; f < 6; f++) {
            if ((used >> f & 1) != 0) {
                continue;
            }
            int other = -1; // the opposite face lies just as far on the other side of the middle
            float off = Float.MAX_VALUE;
            for (int g = f + 1; g < 6; g++) {
                float o = square(face[f * 3] + face[g * 3], face[f * 3 + 1] + face[g * 3 + 1], face[f * 3 + 2] + face[g * 3 + 2]);
                if ((used >> g & 1) == 0 && o < off) {
                    off = o;
                    other = g;
                }
            }
            if (other < 0) {
                break;
            }
            used |= 1 << f | 1 << other;
            float[] d = {face[other * 3] - face[f * 3], face[other * 3 + 1] - face[f * 3 + 1], face[other * 3 + 2] - face[f * 3 + 2]};
            float len = (float) Math.sqrt(d[0] * d[0] + d[1] * d[1] + d[2] * d[2]);
            volume *= Math.max(len, 0.01f);
            thin = Math.min(thin, len);
            if (len > longest) {
                longest = len;
                best = d;
            }
        }
        if (best == null || volume < 2e-5f) {
            return;
        }
        for (int i = 0; i < count; i++) { // a second skin over the same box (fur, a hat): once is enough
            float[] o = bones[i];
            float dx = (o[0] + o[3]) / 2 - middle[0], dy = (o[1] + o[4]) / 2 - middle[1], dz = (o[2] + o[5]) / 2 - middle[2];
            if (dx * dx + dy * dy + dz * dz < 0.0016f) {
                return;
            }
        }
        float[] bone = bones[count++];
        for (int i = 0; i < 3; i++) {
            bone[i] = middle[i] - best[i] * 0.46f;
            bone[3 + i] = middle[i] + best[i] * 0.46f;
        }
        bone[6] = thin;
        bone[7] = volume;
    }

    boolean any() {
        return count > 0;
    }

    /** Draws the net (the points are in view space already). */
    void draw(ChakraLines.Look look) {
        if (count == 0) {
            return;
        }
        int heart = 0;
        for (int i = 1; i < count; i++) {
            if (bones[i][7] > bones[heart][7]) {
                heart = i;
            }
        }
        for (int i = 0; i < count; i++) {
            joined[i] = false;
            near[i] = heart;
        }
        joined[heart] = true;
        float[] h = bones[heart];
        float hx = (h[0] + h[3]) / 2, hy = (h[1] + h[4]) / 2, hz = (h[2] + h[5]) / 2;
        float body = (float) Math.cbrt(h[7]);
        thread(look, h[0], h[1], h[2], hx, hy, hz, h[3], h[4], h[5], body, 3, 0);
        for (int step = 1; step < count; step++) { // the nearest box not joined yet, to the nearest that is
            int next = -1;
            float shortest = Float.MAX_VALUE;
            for (int i = 0; i < count; i++) {
                if (!joined[i]) {
                    float d = gap(bones[i], bones[near[i]]);
                    if (d < shortest) {
                        shortest = d;
                        next = i;
                    }
                }
            }
            joined[next] = true;
            float[] b = bones[next], to = bones[near[next]];
            float px = (to[0] + to[3]) / 2, py = (to[1] + to[4]) / 2, pz = (to[2] + to[5]) / 2;
            float d0 = square(b[0] - px, b[1] - py, b[2] - pz), d1 = square(b[3] - px, b[4] - py, b[5] - pz);
            int in = d0 <= d1 ? 0 : 3, out = 3 - in;
            // it leaves its neighbour at whichever end is closer
            float e0 = square(to[0] - b[in], to[1] - b[in + 1], to[2] - b[in + 2]), e1 = square(to[3] - b[in], to[4] - b[in + 1], to[5] - b[in + 2]);
            int end = near[next] == heart && Math.min(e0, e1) > square(px - b[in], py - b[in + 1], pz - b[in + 2]) ? -1 : e0 <= e1 ? 0 : 3;
            thread(look, end < 0 ? px : to[end], end < 0 ? py : to[end + 1], end < 0 ? pz : to[end + 2], b[in], b[in + 1], b[in + 2], b[out], b[out + 1], b[out + 2],
                    Math.max(b[6], body * 0.12f), look.detail() > 0 && b[7] > h[7] * 0.02f ? 2 : 1, next);
            for (int i = 0; i < count; i++) {
                if (!joined[i] && gap(bones[i], b) < gap(bones[i], bones[near[i]])) {
                    near[i] = next;
                }
            }
        }
        heart(look, hx, hy, hz, body);
    }

    private static float square(float x, float y, float z) {
        return x * x + y * y + z * z;
    }

    private static float gap(float[] a, float[] b) {
        return Math.min(Math.min(square(a[0] - b[0], a[1] - b[1], a[2] - b[2]), square(a[0] - b[3], a[1] - b[4], a[2] - b[5])),
                Math.min(square(a[3] - b[0], a[4] - b[1], a[5] - b[2]), square(a[3] - b[3], a[4] - b[4], a[5] - b[5])));
    }

    /** Through three points, {@code threads} of them wound about each other. */
    private static void thread(ChakraLines.Look look, float ax, float ay, float az, float bx, float by, float bz, float cx, float cy, float cz, float thick,
                               int threads, int id) {
        int steps = look.detail() == 2 ? 14 : look.detail() == 1 ? 10 : 5;
        float round = Math.min(thick * 0.16f, 0.5f), wild = Math.min(thick * 0.14f, 0.4f) * (0.6f + 0.8f * look.power());
        for (int s = 0; s < (look.detail() == 0 ? 1 : threads); s++) {
            ChakraLines.STRIP.clear();
            float n = id * 5.3f + s * 3.1f + look.seed() * 0.17f;
            for (int i = 0; i <= steps; i++) {
                float t = i / (float) steps, u = 1 - t;
                float loose = (float) Math.sin(Math.PI * t), turn = 2.1f * s + t * 5f + look.time() * 0.9f;
                // a curve that passes the middle point
                float mx = 2 * bx - (ax + cx) / 2, my = 2 * by - (ay + cy) / 2, mz = 2 * bz - (az + cz) / 2;
                float x = u * u * ax + 2 * u * t * mx + t * t * cx, y = u * u * ay + 2 * u * t * my + t * t * cy, z = u * u * az + 2 * u * t * mz + t * t * cz;
                x += ((float) Math.cos(turn) * round + (Noise.noise(t * 4 + n, look.time() * 1.7f, 1.5f) - 0.5f) * 2 * wild) * loose;
                y += ((float) Math.sin(turn) * round + (Noise.noise(t * 4 + n, look.time() * 1.7f, 5.5f) - 0.5f) * 2 * wild) * loose;
                z += (Noise.noise(t * 4 + n, look.time() * 1.7f, 9.5f) - 0.5f) * 2 * wild * loose;
                ChakraLines.STRIP.add(x, y, z);
            }
            ChakraLines.strand(look, false, Math.min(thick * 16 * 0.055f, 4f) * (s == 0 ? 1f : 0.7f) + 0.16f, 1f, id * 13 + s,
                    look.sick() >= 0 && s == threads - 1 ? look.sick() : look.row());
        }
    }

    private static void heart(ChakraLines.Look look, float x, float y, float z, float body) {
        float radius = body * 0.26f, beat = 1f + 0.12f * (float) Math.pow(Math.max(0, Math.sin(look.time() * 6.6f)), 6);
        int steps = look.detail() == 0 ? 10 : 24;
        for (int l = 0; l < (look.detail() == 0 ? 1 : 3); l++) {
            float lean = 1.1f * l + look.time() * 0.4f * (l % 2 == 0 ? 1 : -1);
            ChakraLines.STRIP.clear();
            for (int i = 0; i <= steps; i++) {
                float a = 6.2831853f * i / steps;
                float r = radius * beat * (1 + 0.55f * (Noise.fbm((float) Math.cos(a) * 1.6f + l * 11.7f, (float) Math.sin(a) * 1.6f + look.seed() * 0.3f, look.time() * 1.8f) * 2 - 1));
                float cx = (float) Math.cos(a) * r, cy = (float) Math.sin(a) * r;
                ChakraLines.STRIP.add(x + cx * (float) Math.cos(lean), y + cy, z + cx * (float) Math.sin(lean) * 0.8f);
            }
            ChakraLines.strand(look, false, Math.min(body * 16 * 0.05f, 5f) + 0.16f, 1f, 71 + l, look.row());
        }
        ChakraLines.dot(look.light(), new org.joml.Vector3f(x, y, z), radius * 3.2f * beat, look.row(), Chakra.HALO, look.alpha() * (0.35f + 0.35f * look.power()), 7);
    }

    @Override
    public VertexConsumer color(int r, int g, int b, int a) {
        return this;
    }

    @Override
    public VertexConsumer uv(float u, float v) {
        return this;
    }

    @Override
    public VertexConsumer overlayCoords(int u, int v) {
        return this;
    }

    @Override
    public VertexConsumer uv2(int u, int v) {
        return this;
    }

    @Override
    public VertexConsumer normal(float x, float y, float z) {
        return this;
    }

    @Override
    public void endVertex() {}

    @Override
    public void defaultColor(int r, int g, int b, int a) {}

    @Override
    public void unsetDefaultColor() {}
}
