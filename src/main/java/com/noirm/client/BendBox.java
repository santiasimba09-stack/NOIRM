package com.noirm.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.client.speed.Corners;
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
    /** The bare body: no holes in its picture. */
    private final boolean solid;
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
    /** Which way the side being drawn faces. */
    private int way;
    /** Where the corners of the box being drawn are. */
    private static final float[] SET = new float[ROWS.length * 12];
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
        this.solid = ends && grow == 0f;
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
        Corners.open(out, r, g, b, a, overlay, light);
        float bend = joint.xRot;
        midSin = Mth.sin(bend / 2f);
        midCos = Mth.cos(bend / 2f);
        int n = ROWS.length;
        boolean far = com.noirm.client.speed.Drawing.simple(); // far away: a bend is one edge, and a small one isn't there
        boolean bent = Math.abs(bend) > (far ? 0.12f : 1e-3f);
        boolean closed = solid && a >= 1f && com.noirm.client.speed.Drawing.fromEye(); // nobody sees the inside of a box without holes
        int step = bent ? far ? MIDDLE_ROW : 1 : n - 1;
        for (int i = 0; i < n; i += step) {
            row(pose, i, bent ? bend * follow(i) : 0f);
        }
        float side = x[0] < x[1] ? 1f : -1f; // a mirrored box is wound the other way
        float spare = bent ? 0.35f : 0f;
        for (int i = 0; i + 1 < n; i += step) {
            int j = i + step;
            float km = bent ? bend * (follow(i) + follow(j)) / 2f : 0f;
            float sm = Mth.sin(km), cm = Mth.cos(km);
            quad(normal, 0f, sm, -cm, i, j, 1, 0, us[1], us[0], closed, spare); // front
            quad(normal, 0f, -sm, cm, i, j, 3, 2, us[3], us[2], closed, spare); // back
            quad(normal, -side, 0f, 0f, i, j, 0, 3, us[5], us[4], closed, 0f); // their right
            quad(normal, side, 0f, 0f, i, j, 2, 1, us[7], us[6], closed, 0f); // their left
        }
        if (ends) {
            end(normal, 0, -1f, bent ? bend * follow(0) : 0f, lid[1], lid[0], closed);
            end(normal, n - 1, 1f, bent ? bend * follow(n - 1) : 0f, lid[2], lid[1], closed);
        }
        Corners.close();
    }

    private float follow(int row) {
        return topBends ? 1f - FOLLOWS[row] : FOLLOWS[row];
    }

    /** Puts a row's four corners where they belong: round the box from (x0, z0). */
    private void row(Matrix4f pose, int row, float angle) {
        float s = Mth.sin(angle), c = Mth.cos(angle);
        float dy = y[row] - middle;
        for (int k = 0; k < 4; k++) {
            float px = x[k == 0 || k == 3 ? 0 : 1], pz = z[k < 2 ? 0 : 1];
            float py = dy * c - pz * s;
            float qz = dy * s + pz * c;
            // in the crook of the joint neither half goes past the line between them
            float past = py * midCos + qz * midSin;
            if (row < MIDDLE_ROW ? past > 0f : past < 0f) {
                py -= past * midCos;
                qz -= past * midSin;
            }
            pose.transformPosition(px, middle + py, qz, POS);
            int o = (row * 4 + k) * 3;
            SET[o] = POS.x;
            SET[o + 1] = POS.y;
            SET[o + 2] = POS.z;
        }
    }

    /** One side between two rows, from its first corner round to its second. */
    private void quad(Matrix3f normal, float nx, float ny, float nz, int i, int j, int first, int second, float ua, float ub, boolean closed, float spare) {
        normal.transform(nx, ny, nz, NRM);
        if (closed && away((i * 4 + first) * 3, spare)) {
            return;
        }
        way = Corners.way(NRM.x, NRM.y, NRM.z);
        corner(i, first, ua, vs[i]);
        corner(i, second, ub, vs[i]);
        corner(j, second, ub, vs[j]);
        corner(j, first, ua, vs[j]);
    }

    /** The top or the bottom. */
    private void end(Matrix3f normal, int row, float up, float angle, float ua, float ub, boolean closed) {
        normal.transform(0f, up * Mth.cos(angle), up * Mth.sin(angle), NRM);
        if (closed && away(row * 12, 0f)) {
            return;
        }
        way = Corners.way(NRM.x, NRM.y, NRM.z);
        boolean top = up < 0f;
        float v0 = top ? lid[3] : lid[4], v1 = top ? lid[4] : lid[3];
        corner(row, top ? 2 : 1, ua, v0);
        corner(row, top ? 3 : 0, ub, v0);
        corner(row, top ? 0 : 3, ub, v1);
        corner(row, top ? 1 : 2, ua, v1);
    }

    /** Whether the side that looks along NRM and holds this corner turns its back on the eye, {@code spare} of its distance to be sure. */
    private static boolean away(int o, float spare) {
        float px = SET[o], py = SET[o + 1], pz = SET[o + 2];
        float to = NRM.x * px + NRM.y * py + NRM.z * pz;
        return to > Corners.SWAY && (spare == 0f || to * to > spare * spare * (px * px + py * py + pz * pz));
    }

    private void corner(int row, int k, float u, float v) {
        int o = (row * 4 + k) * 3;
        Corners.put(SET[o], SET[o + 1], SET[o + 2], u, v, way);
    }
}
