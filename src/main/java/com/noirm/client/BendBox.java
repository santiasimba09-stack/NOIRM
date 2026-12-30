package com.noirm.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Set;

/**
 * One of Steve's 12-pixel boxes (an arm, a leg, the torso) as a single skin that bends in the middle: straight it is exactly the plain
 * box, bent its sides curve around the joint, so an elbow or a knee has no crack and no lid. How far it is bent comes from the part that
 * used to hold the other half ({@code joint}), which still carries whatever hangs on it: held items, sleeves, trails.
 */
final class BendBox extends ModelPart.Cube implements SelfDrawn {
    /** The rows the sides are cut into, in pixels from the top, and how much of the bend each row's edge takes. */
    private static final float[] ROWS = {0f, 4f, 5f, 6f, 7f, 8f, 12f};
    private static final float[] FOLLOWS = {0f, 0f, 0.156f, 0.5f, 0.844f, 1f, 1f};
    private static final float MIDDLE = 6f;
    private static final int MIDDLE_ROW = 3;

    private final ModelPart joint;
    /** The top bends (a torso), not the bottom. */
    private final boolean topBends;
    private final boolean ends;
    private final float[] x = new float[2];
    private final float[] y = new float[ROWS.length];
    private final float[] z = new float[2];
    private final float middle;
    /** Per side (front, back, their right, their left): texture edges at the first and second corner. */
    private final float[] us;
    private final float[] vs = new float[ROWS.length];
    private final float[] lid;
    /** Along the joint's middle, for the bend being drawn. */
    private float midSin;
    private float midCos;
    private static final Vector3f POS = new Vector3f();
    private static final Vector3f NRM = new Vector3f();

    /**
     * @param u     the box's corner in the texture's 64-pixel layout, standing 12 high
     * @param grow  how far it stands off the plain box, at the ends {@code growEnds}
     * @param ends  whether it has a top and a bottom
     */
    BendBox(ModelPart joint, boolean topBends, int u, int v, float x0, float y0, float z0, int w, int d, float grow, float growEnds, boolean mirror,
            float texW, float texH, boolean ends) {
        super(u, v, x0, y0, z0, w, 12, d, grow, growEnds, grow, mirror, texW, texH, Set.of());
        this.joint = joint;
        this.topBends = topBends;
        this.ends = ends;
        x[0] = (mirror ? x0 + w + grow : x0 - grow) / 16f;
        x[1] = (mirror ? x0 - grow : x0 + w + grow) / 16f;
        z[0] = (z0 - grow) / 16f;
        z[1] = (z0 + d + grow) / 16f;
        for (int i = 0; i < ROWS.length; i++) {
            y[i] = (y0 + ROWS[i] + (i == 0 ? -growEnds : i == ROWS.length - 1 ? growEnds : 0f)) / 16f;
            vs[i] = (v + d + ROWS[i]) / texH;
        }
        middle = (y0 + MIDDLE) / 16f;
        float a = u / texW;
        float b = (u + d) / texW;
        float c = (u + d + w) / texW;
        float e = (u + 2 * d + w) / texW;
        float f = (u + 2 * d + 2 * w) / texW;
        us = new float[] {b, c, e, f, a, b, c, e};
        lid = new float[] {b, c, (u + d + 2 * w) / texW, v / texH, (v + d) / texH};
    }

    @Override
    public void compile(PoseStack.Pose at, VertexConsumer out, int light, int overlay, float r, float g, float b, float a) {
        Matrix4f pose = at.pose();
        Matrix3f normal = at.normal();
        float bend = joint.xRot;
        midSin = Mth.sin(bend / 2f);
        midCos = Mth.cos(bend / 2f);
        int n = ROWS.length;
        boolean far = com.noirm.client.speed.Drawing.simple(); // far away: a bend is one edge, and a small one isn't there
        boolean bent = Math.abs(bend) > (far ? 0.12f : 1e-3f);
        float side = x[0] < x[1] ? 1f : -1f; // a mirrored box is wound the other way
        for (int i = 0; i + 1 < n; i = far && bent ? i + MIDDLE_ROW : i + 1) {
            if (!bent && i > 0) {
                break; // straight: one tall quad to a side
            }
            int j = bent ? far ? i + MIDDLE_ROW : i + 1 : n - 1;
            float k0 = follow(i);
            float k1 = bent ? follow(j) : 0f;
            float s0 = Mth.sin(bend * k0), c0 = Mth.cos(bend * k0);
            float s1 = Mth.sin(bend * k1), c1 = Mth.cos(bend * k1);
            float km = bend * (k0 + k1) / 2f;
            float sm = Mth.sin(km), cm = Mth.cos(km);
            // front (z0) and back (z1)
            quad(out, pose, normal, 0f, sm, -cm, x[1], x[0], z[0], z[0], i, j, s0, c0, s1, c1, us[1], us[0], light, overlay, r, g, b, a);
            quad(out, pose, normal, 0f, -sm, cm, x[0], x[1], z[1], z[1], i, j, s0, c0, s1, c1, us[3], us[2], light, overlay, r, g, b, a);
            // their right (x0) and left (x1)
            quad(out, pose, normal, -side, 0f, 0f, x[0], x[0], z[0], z[1], i, j, s0, c0, s1, c1, us[5], us[4], light, overlay, r, g, b, a);
            quad(out, pose, normal, side, 0f, 0f, x[1], x[1], z[1], z[0], i, j, s0, c0, s1, c1, us[7], us[6], light, overlay, r, g, b, a);
        }
        if (ends) {
            end(out, pose, normal, 0, -1f, bend * follow(0), lid[1], lid[0], light, overlay, r, g, b, a);
            end(out, pose, normal, n - 1, 1f, bend * follow(n - 1), lid[2], lid[1], light, overlay, r, g, b, a);
        }
    }

    private float follow(int row) {
        return topBends ? 1f - FOLLOWS[row] : FOLLOWS[row];
    }

    /** Between two rows of one side: the first corner's x and z, then the second's. */
    private void quad(VertexConsumer out, Matrix4f pose, Matrix3f normal, float nx, float ny, float nz, float xa, float xb, float za, float zb, int i, int j,
                      float s0, float c0, float s1, float c1, float ua, float ub, int light, int overlay, float r, float g, float b, float a) {
        normal.transform(nx, ny, nz, NRM);
        corner(out, pose, i, xa, za, s0, c0, ua, vs[i], light, overlay, r, g, b, a);
        corner(out, pose, i, xb, zb, s0, c0, ub, vs[i], light, overlay, r, g, b, a);
        corner(out, pose, j, xb, zb, s1, c1, ub, vs[j], light, overlay, r, g, b, a);
        corner(out, pose, j, xa, za, s1, c1, ua, vs[j], light, overlay, r, g, b, a);
    }

    /** The top or the bottom. */
    private void end(VertexConsumer out, Matrix4f pose, Matrix3f normal, int row, float up, float angle, float ua, float ub, int light, int overlay,
                     float r, float g, float b, float a) {
        float s = Mth.sin(angle), c = Mth.cos(angle);
        normal.transform(0f, up * c, up * s, NRM);
        boolean top = up < 0f;
        float z0 = top ? z[1] : z[0], z1 = top ? z[0] : z[1];
        float v0 = top ? lid[3] : lid[4], v1 = top ? lid[4] : lid[3];
        corner(out, pose, row, x[1], z0, s, c, ua, v0, light, overlay, r, g, b, a);
        corner(out, pose, row, x[0], z0, s, c, ub, v0, light, overlay, r, g, b, a);
        corner(out, pose, row, x[0], z1, s, c, ub, v1, light, overlay, r, g, b, a);
        corner(out, pose, row, x[1], z1, s, c, ua, v1, light, overlay, r, g, b, a);
    }

    private void corner(VertexConsumer out, Matrix4f pose, int row, float px, float pz, float s, float c, float u, float v, int light, int overlay,
                        float r, float g, float b, float a) {
        float dy = y[row] - middle;
        float py = dy * c - pz * s;
        float qz = dy * s + pz * c;
        // in the crook of the joint neither half goes past the line between them
        float past = py * midCos + qz * midSin;
        if (row < MIDDLE_ROW ? past > 0f : past < 0f) {
            py -= past * midCos;
            qz -= past * midSin;
        }
        pose.transformPosition(px, middle + py, qz, POS);
        out.vertex(POS.x(), POS.y(), POS.z(), r, g, b, a, u, v, overlay, light, NRM.x(), NRM.y(), NRM.z());
    }
}
