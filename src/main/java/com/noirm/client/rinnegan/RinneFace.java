package com.noirm.client.rinnegan;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.client.EyeHole;
import com.noirm.client.eyes.EyeMarks;
import com.noirm.rinnegan.Rinnegan;
import com.noirm.rinnegan.RinnePath;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;

/**
 * What the rings do on a living face: light runs outward through them, slowly, in the colour of the path they are turned to;
 * faster while they open; and the fine rings themselves up close. In the head's space, cut by the lids ({@link EyeHole}).
 */
public final class RinneFace {
    private RinneFace() {}

    public static void over(PoseStack stack, MultiBufferSource buffers, LivingEntity entity, int look, int rings, EyeHole right, EyeHole left, float[] iris, float opening,
                            float time, int light) {
        RinnePath path = Rinnegan.ringPath(look);
        int color = path.color();
        int soft = mix(color, 0xD8CCFF, 0.45f);
        glow(stack, buffers, rings, iris, soft, light, opening);
        // two rings of light on their way out
        VertexConsumer out = buffers.getBuffer(RenderType.lightning());
        Matrix4f pose = stack.last().pose();
        for (int side = rings == 1 ? 1 : -1; side <= 1; side += 2) {
            EyeHole hole = side < 0 ? right : left;
            for (int k = 0; k < 2 && hole != null; k++) {
                float t = Mth.frac(time * (0.011f + 0.05f * (1 - opening)) + k * 0.5f + entity.getId() * 0.13f);
                float r = hole.r() * (0.25f + 2.6f * t), a = 0.55f * Mth.sin(t * Mth.PI);
                ring(out, pose, hole, r, 0.05f + 0.05f * t, soft, a);
            }
        }
    }

    /** The rings on their way out of a pupil ({@code grown} 0-1): what the eye was goes under, ring by ring. */
    public static void forming(PoseStack stack, MultiBufferSource buffers, EyeHole hole, float grown) {
        VertexConsumer out = buffers.getBuffer(RenderType.debugQuads());
        Matrix4f pose = stack.last().pose();
        float far = REACH * grown;
        int bands = 26;
        for (int b = 0; b < bands; b++) {
            float r0 = far * b / bands, r1 = far * (b + 1) / bands, mid = (r0 + r1) / 2f;
            boolean line = Mth.frac(mid / REACH * 5f + 0.12f) < 0.24f;
            band(out, pose, hole, r0, r1, b < 2 ? PUPIL : b == bands - 1 && grown < 1f ? 0xF4EEFF : line ? LINE : FIELD, -4.045f);
        }
    }

    /** The eye itself up close: rings over the whole of it, and on one of them the tomoe of the Sharingan it was. */
    public static void rings(PoseStack stack, MultiBufferSource buffers, EyeHole hole, boolean tomoe) {
        VertexConsumer out = buffers.getBuffer(RenderType.debugQuads());
        Matrix4f pose = stack.last().pose();
        float step = REACH / 5f;
        band(out, pose, hole, 0f, step * 0.34f, PUPIL, Z_RINGS);
        for (int i = 0; i < 6; i++) {
            float r0 = i == 0 ? step * 0.34f : i * step + step * 0.12f;
            band(out, pose, hole, r0, (i + 1) * step - step * 0.12f, i % 2 == 0 ? FIELD : 0x9A88D0, Z_RINGS);
            band(out, pose, hole, (i + 1) * step - step * 0.12f, (i + 1) * step + step * 0.12f, LINE, Z_RINGS);
        }
        if (tomoe) {
            for (int k = 0; k < 6; k++) {
                float a = Mth.HALF_PI + k * Mth.TWO_PI / 3f + (k < 3 ? 0f : Mth.PI / 3f), r = k < 3 ? step : step * 2f;
                comma(out, pose, hole, a, r, step * 0.36f);
            }
        }
    }

    /** One tomoe on a ring: a drop and its tail. */
    private static void comma(VertexConsumer out, Matrix4f pose, EyeHole hole, float angle, float ring, float size) {
        float x = hole.x() + Mth.cos(angle) * ring, y = hole.y() - Mth.sin(angle) * ring;
        int n = 8;
        for (int i = 0; i < n; i++) {
            float a = i * Mth.TWO_PI / n, b = (i + 1) * Mth.TWO_PI / n;
            quad(out, pose, hole, PUPIL, Z_RINGS - 0.006f, x, y, x + Mth.cos(a) * size, y + Mth.sin(a) * size, x + Mth.cos(b) * size, y + Mth.sin(b) * size, x, y);
        }
        for (int i = 0; i < 3; i++) {
            float a = angle + (i * 0.30f + 0.12f) * 1.2f, b = angle + ((i + 1) * 0.30f + 0.12f) * 1.2f;
            float wa = size * (0.85f - 0.27f * i), wb = size * (0.85f - 0.27f * (i + 1)), ra = ring + size * 0.35f, rb = ring + size * 0.45f;
            quad(out, pose, hole, PUPIL, Z_RINGS - 0.006f,
                    hole.x() + Mth.cos(a) * (ra - wa / 2), hole.y() - Mth.sin(a) * (ra - wa / 2), hole.x() + Mth.cos(a) * (ra + wa / 2), hole.y() - Mth.sin(a) * (ra + wa / 2),
                    hole.x() + Mth.cos(b) * (rb + wb / 2), hole.y() - Mth.sin(b) * (rb + wb / 2), hole.x() + Mth.cos(b) * (rb - wb / 2), hole.y() - Mth.sin(b) * (rb - wb / 2));
        }
    }

    private static void quad(VertexConsumer out, Matrix4f pose, EyeHole hole, int color, float z, float... at) {
        for (int i = 0; i < 8; i += 2) {
            float x = hole.inX(at[i]);
            out.vertex(pose, x / 16f, hole.inY(x, at[i + 1]) / 16f, z / 16f).color(color >> 16 & 255, color >> 8 & 255, color & 255, 255).endVertex();
        }
    }

    /** How far out the last ring lies, in model pixels, and what the eye is coloured in. */
    private static final float REACH = 1.42f;
    private static final float Z_RINGS = -4.02f;
    private static final int PUPIL = 0x120A24;
    private static final int LINE = 0x2A1C50;
    private static final int FIELD = 0xA998DC;

    /** A piece of the eye between two circles, cut off at its edges. */
    private static void band(VertexConsumer out, Matrix4f pose, EyeHole hole, float r0, float r1, int color, float z) {
        int n = 24;
        for (int i = 0; i < n; i++) {
            float a = i * Mth.TWO_PI / n, b = (i + 1) * Mth.TWO_PI / n;
            float ca = Mth.cos(a), sa = Mth.sin(a), cb = Mth.cos(b), sb = Mth.sin(b), x = hole.x(), y = hole.y();
            quad(out, pose, hole, color, z, x + ca * r0, y + sa * r0, x + cb * r0, y + sb * r0, x + cb * r1, y + sb * r1, x + ca * r1, y + sa * r1);
        }
    }

    private static void glow(PoseStack stack, MultiBufferSource buffers, int rings, float[] iris, int color, int light, float opening) {
        EyeMarks.shine(stack, buffers, iris[0], iris[1], color, light, opening, rings == 2, 0.42f, 0.55f);
        EyeMarks.shine(stack, buffers, iris[0], iris[1], mix(color, 0xFFFFFF, 0.5f), light, opening, rings == 2, 0.25f, -0.45f); // and a bright heart
    }

    /** A thin ring of light cut off at the lids. */
    private static void ring(VertexConsumer out, Matrix4f pose, EyeHole hole, float r, float wide, int color, float alpha) {
        int n = 20;
        int cr = color >> 16 & 255, cg = color >> 8 & 255, cb = color & 255, al = (int) (alpha * 255);
        float z = -4.05f / 16f;
        for (int i = 0; i < n; i++) {
            float a = i * Mth.TWO_PI / n, b = (i + 1) * Mth.TWO_PI / n;
            float[] at = {Mth.cos(a) * r, Mth.sin(a) * r, Mth.cos(b) * r, Mth.sin(b) * r, Mth.cos(b) * (r + wide), Mth.sin(b) * (r + wide), Mth.cos(a) * (r + wide), Mth.sin(a) * (r + wide)};
            boolean in = true;
            for (int k = 0; k < 8 && in; k += 2) {
                float x = hole.x() + at[k], y = hole.y() + at[k + 1];
                in = x == hole.inX(x) && y == hole.inY(x, y);
            }
            for (int k = 0; k < 8 && in; k += 2) {
                out.vertex(pose, (hole.x() + at[k]) / 16f, (hole.y() + at[k + 1]) / 16f, z).color(cr, cg, cb, al).endVertex();
            }
        }
    }

    private static int mix(int a, int b, float t) {
        int r = Math.round(Mth.lerp(t, a >> 16 & 255, b >> 16 & 255)), g = Math.round(Mth.lerp(t, a >> 8 & 255, b >> 8 & 255)), bl = Math.round(Mth.lerp(t, a & 255, b & 255));
        return r << 16 | g << 8 | bl;
    }
}
