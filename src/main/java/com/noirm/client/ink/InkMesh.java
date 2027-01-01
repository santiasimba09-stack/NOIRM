package com.noirm.client.ink;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.blaze3d.vertex.VertexFormatElement;
import com.google.common.collect.ImmutableMap;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Arrays;

/**
 * A shape at rest for {@link InkPass}: triangles written once to the graphics card. Each corner has a place, a normal, two
 * coordinates on the surface (round it, along it) and four numbers of the piece it belongs to; the shader does the rest.
 */
public final class InkMesh {
    public static final VertexFormat FORMAT = new VertexFormat(ImmutableMap.of(
            "Position", element(3), "Normal", element(3), "Around", element(2), "Part", element(4)));
    private static final int FLOATS = 12;

    private float[] data = new float[FLOATS * 256];
    private int count;
    private float px, py, pz, pw;
    private VertexBuffer buffer;
    /** A place inside what is being built: flat faces turn away from it (null: they stay as they are given). */
    Vector3f inside;

    private static VertexFormatElement element(int size) {
        return new VertexFormatElement(0, VertexFormatElement.Type.FLOAT, VertexFormatElement.Usage.GENERIC, size);
    }

    /** The piece the next corners belong to. */
    public InkMesh part(float x, float y, float z, float w) {
        px = x;
        py = y;
        pz = z;
        pw = w;
        return this;
    }

    public void corner(float x, float y, float z, float nx, float ny, float nz, float u, float v) {
        if ((count + 1) * FLOATS > data.length) {
            data = Arrays.copyOf(data, data.length * 2);
        }
        int i = count++ * FLOATS;
        data[i] = x;
        data[i + 1] = y;
        data[i + 2] = z;
        data[i + 3] = nx;
        data[i + 4] = ny;
        data[i + 5] = nz;
        data[i + 6] = u;
        data[i + 7] = v;
        data[i + 8] = px;
        data[i + 9] = py;
        data[i + 10] = pz;
        data[i + 11] = pw;
    }

    /** A flat triangle; {@code u}: which face it is, so its edges can be found. */
    public void flat(Vector3f a, Vector3f b, Vector3f c, float ua, float va, float ub, float vb, float uc, float vc) {
        Vector3f n = new Vector3f(b).sub(a).cross(new Vector3f(c).sub(a));
        if (n.lengthSquared() < 1e-12f) {
            return;
        }
        n.normalize();
        if (inside != null && n.dot(new Vector3f(a).add(b).add(c).div(3).sub(inside)) < 0) {
            n.negate();
            corner(a.x, a.y, a.z, n.x, n.y, n.z, ua, va);
            corner(c.x, c.y, c.z, n.x, n.y, n.z, uc, vc);
            corner(b.x, b.y, b.z, n.x, n.y, n.z, ub, vb);
            return;
        }
        corner(a.x, a.y, a.z, n.x, n.y, n.z, ua, va);
        corner(b.x, b.y, b.z, n.x, n.y, n.z, ub, vb);
        corner(c.x, c.y, c.z, n.x, n.y, n.z, uc, vc);
    }

    public void flatQuad(Vector3f a, Vector3f b, Vector3f c, Vector3f d, float u0, float u1, float v0, float v1) {
        flat(a, b, c, u0, v0, u1, v0, u1, v1);
        flat(a, c, d, u0, v0, u1, v1, u0, v1);
    }

    /** Takes in another mesh, moved. Its pieces stay what they were unless {@code part} is given. */
    public InkMesh add(InkMesh other, Matrix4f place, float[] part) {
        Vector3f p = new Vector3f(), n = new Vector3f();
        for (int k = 0; k < other.count; k++) {
            int i = k * FLOATS;
            float[] d = other.data;
            place.transformPosition(p.set(d[i], d[i + 1], d[i + 2]));
            place.transformDirection(n.set(d[i + 3], d[i + 4], d[i + 5])).normalize();
            if (part != null) {
                part(part[0], part[1], part[2], part[3]);
            } else {
                part(d[i + 8], d[i + 9], d[i + 10], d[i + 11]);
            }
            corner(p.x, p.y, p.z, n.x, n.y, n.z, d[i + 6], d[i + 7]);
        }
        return this;
    }

    public int triangles() {
        return count / 3;
    }

    /** The buffer on the graphics card (written on first use, on the drawing thread). */
    VertexBuffer buffer() {
        if (buffer == null) {
            faceOut();
            BufferBuilder out = new BufferBuilder(Math.max(256, count * FLOATS * 4 / 6 + 64));
            out.begin(VertexFormat.Mode.TRIANGLES, FORMAT);
            for (int k = 0; k < count; k++) {
                int i = k * FLOATS;
                floats(out, i, 3);
                floats(out, i + 3, 3);
                floats(out, i + 6, 2);
                floats(out, i + 8, 4);
                out.endVertex();
            }
            buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
            buffer.bind();
            buffer.upload(out.end());
            VertexBuffer.unbind();
            data = null; // it lives on the card from now on
        }
        return buffer;
    }

    /** Turns every triangle so that its front is on the side its normals point to. */
    private void faceOut() {
        Vector3f a = new Vector3f(), b = new Vector3f(), c = new Vector3f();
        for (int k = 0; k + 2 < count; k += 3) {
            int i = k * FLOATS, j = i + FLOATS, l = j + FLOATS;
            a.set(data[i], data[i + 1], data[i + 2]);
            b.set(data[j], data[j + 1], data[j + 2]).sub(a);
            c.set(data[l], data[l + 1], data[l + 2]).sub(a);
            b.cross(c);
            if (b.x * (data[i + 3] + data[j + 3] + data[l + 3]) + b.y * (data[i + 4] + data[j + 4] + data[l + 4]) + b.z * (data[i + 5] + data[j + 5] + data[l + 5]) < 0) {
                for (int f = 0; f < FLOATS; f++) {
                    float t = data[j + f];
                    data[j + f] = data[l + f];
                    data[l + f] = t;
                }
            }
        }
    }

    private void floats(BufferBuilder out, int from, int n) {
        for (int i = 0; i < n; i++) {
            out.putFloat(i * 4, data[from + i]);
        }
        out.nextElement();
    }
}
