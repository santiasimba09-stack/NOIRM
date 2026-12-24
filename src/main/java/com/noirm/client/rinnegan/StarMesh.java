package com.noirm.client.rinnegan;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.util.Mth;
import org.joml.Vector3f;

/** The stone of a falling star, made once: broken like stone breaks, with rings cut into the side that looks at the ground (-Y). */
final class StarMesh {
    private static final int FINE = 56;
    private static VertexBuffer mesh;

    private StarMesh() {}

    static VertexBuffer get() {
        if (mesh == null) {
            BufferBuilder b = new BufferBuilder(1 << 21);
            b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR_NORMAL);
            Vector3f n = new Vector3f();
            for (int face = 0; face < 6; face++) {
                for (int i = 0; i < FINE; i++) {
                    for (int k = 0; k < FINE; k++) {
                        int[][] at = {{i, k}, {i + 1, k}, {i + 1, k + 1}, {i, k + 1}};
                        for (int[] p : at) {
                            Vector3f dir = dir(face, p[0] / (float) FINE, p[1] / (float) FINE);
                            float high = high(dir), ring = ring(dir);
                            normal(dir, n);
                            b.vertex(dir.x * high, dir.y * high, dir.z * high)
                                    .color(Mth.clamp((high - 0.72f) / 0.5f, 0f, 1f), ring, crack(dir), 1f).normal(n.x, n.y, n.z).endVertex();
                        }
                    }
                }
            }
            mesh = new VertexBuffer(VertexBuffer.Usage.STATIC);
            mesh.bind();
            mesh.upload(b.end());
            VertexBuffer.unbind();
        }
        return mesh;
    }

    static Vector3f dir(int face, float u, float w) {
        // (tangents, so that the squares near the corners aren't smaller than those in the middle)
        float a = (float) Math.tan((u - 0.5) * Math.PI / 2), b = (float) Math.tan((w - 0.5) * Math.PI / 2);
        return (switch (face) {
            case 0 -> new Vector3f(1, a, b);
            case 1 -> new Vector3f(-1, b, a);
            case 2 -> new Vector3f(b, 1, a);
            case 3 -> new Vector3f(a, -1, b);
            case 4 -> new Vector3f(a, b, 1);
            default -> new Vector3f(b, a, -1);
        }).normalize();
    }

    private static void normal(Vector3f dir, Vector3f out) {
        Vector3f side = (Math.abs(dir.y) > 0.9f ? new Vector3f(1, 0, 0) : new Vector3f(0, 1, 0)).cross(dir).normalize(), up = new Vector3f(dir).cross(side);
        float e = 0.014f;
        Vector3f a = new Vector3f(dir).add(new Vector3f(side).mul(e)).normalize(), b = new Vector3f(dir).add(new Vector3f(up).mul(e)).normalize(), c = new Vector3f(dir);
        a.mul(high(a));
        b.mul(high(b));
        c.mul(high(c));
        a.sub(c).cross(b.sub(c), out).normalize();
        if (out.dot(dir) < 0) {
            out.negate();
        }
    }

    /** How deep in a cut ring (0-1): five of them round the point that looks down, and the edge of the hole in their middle. */
    static float ring(Vector3f dir) {
        float angle = (float) Math.acos(Mth.clamp(-dir.y, -1f, 1f));
        if (angle > 1.16f || angle < 0.10f) {
            return 0f;
        }
        float f = Math.abs(Mth.frac(angle / 0.2f) - 0.5f) * 2; // 1 on a ring
        return Mth.clamp((f - 0.72f) / 0.16f, 0f, 1f) * Mth.clamp((1.16f - angle) / 0.05f, 0f, 1f);
    }

    static float high(Vector3f d) {
        float big = fbm(d.x * 1.7f + 3, d.y * 1.7f, d.z * 1.7f + 1), rough = fbm(d.x * 4.2f, d.y * 4.2f + 5, d.z * 4.2f);
        float broken = Math.round(big * 6) / 6f * 0.5f + big * 0.5f; // in steps, as stone breaks
        float angle = (float) Math.acos(Mth.clamp(-d.y, -1f, 1f)), flat = 1 - Mth.clamp((angle - 0.7f) / 0.6f, 0f, 1f);
        float high = 0.78f + 0.44f * Mth.lerp(flat * 0.75f, broken, 0.5f) + 0.10f * (rough - 0.5f) * (1 - 0.5f * flat);
        high -= 0.035f * ring(d);
        return angle < 0.10f ? high - 0.09f : high;
    }

    private static float crack(Vector3f d) {
        return 1 - Math.min(1f, Math.abs(fbm(d.x * 2.6f + 11, d.y * 2.6f, d.z * 2.6f) - 0.5f) * 5f);
    }

    private static float fbm(float x, float y, float z) {
        return noise(x, y, z) * 0.55f + noise(x * 2.1f + 5, y * 2.1f, z * 2.1f) * 0.28f + noise(x * 4.3f, y * 4.3f + 3, z * 4.3f) * 0.17f;
    }

    private static float noise(float x, float y, float z) {
        int ix = Mth.floor(x), iy = Mth.floor(y), iz = Mth.floor(z);
        float fx = x - ix, fy = y - iy, fz = z - iz;
        fx = fx * fx * (3 - 2 * fx);
        fy = fy * fy * (3 - 2 * fy);
        fz = fz * fz * (3 - 2 * fz);
        return Mth.lerp(fz, Mth.lerp(fy, Mth.lerp(fx, hash(ix, iy, iz), hash(ix + 1, iy, iz)), Mth.lerp(fx, hash(ix, iy + 1, iz), hash(ix + 1, iy + 1, iz))),
                Mth.lerp(fy, Mth.lerp(fx, hash(ix, iy, iz + 1), hash(ix + 1, iy, iz + 1)), Mth.lerp(fx, hash(ix, iy + 1, iz + 1), hash(ix + 1, iy + 1, iz + 1))));
    }

    private static float hash(int x, int y, int z) {
        int h = x * 374761393 + y * 668265263 + z * 1274126177;
        h = (h ^ h >>> 13) * 1103515245;
        return (h ^ h >>> 16 & 0x7fffffff) % 1000 / 1000f * 0.5f + 0.5f * ((h >>> 8 & 1023) / 1023f);
    }
}
