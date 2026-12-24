package com.noirm.client.rinnegan;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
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
 * faster while they open. Drawn over the rings themselves ({@code client/EyeDecalLayer}), in the head's space.
 */
public final class RinneFace {
    private RinneFace() {}

    public static void over(PoseStack stack, MultiBufferSource buffers, LivingEntity entity, int look, int rings, float[] iris, float opening, float time, int light) {
        RinnePath path = Rinnegan.ringPath(look);
        int color = path.color();
        int soft = mix(color, 0xD8CCFF, 0.45f);
        glow(stack, buffers, rings, iris, soft, light, opening);
        // two rings of light on their way out
        VertexConsumer out = buffers.getBuffer(RenderType.lightning());
        Matrix4f pose = stack.last().pose();
        for (int side = rings == 1 ? 1 : -1; side <= 1; side += 2) {
            for (int k = 0; k < 2; k++) {
                float t = Mth.frac(time * (0.011f + 0.05f * (1 - opening)) + k * 0.5f + entity.getId() * 0.13f);
                float r = iris[2] * (0.25f + 2.6f * t), a = 0.55f * Mth.sin(t * Mth.PI);
                ring(out, pose, side * iris[0], iris[1], r, 0.05f + 0.05f * t, iris[3], iris[4], soft, a);
            }
        }
    }

    /** The rings on their way out of both pupils ({@code grown} 0-1): what the eye was goes under, ring by ring. */
    public static void forming(PoseStack stack, MultiBufferSource buffers, float[] iris, float grown) {
        VertexConsumer out = buffers.getBuffer(RenderType.debugQuads());
        Matrix4f pose = stack.last().pose();
        float whole = 1.0f, far = whole * 1.42f * grown;
        int bands = 26;
        for (int side = -1; side <= 1; side += 2) {
            for (int b = 0; b < bands; b++) {
                float r0 = far * b / bands, r1 = far * (b + 1) / bands, mid = (r0 + r1) / 2f;
                boolean line = Mth.frac(mid / (whole * 1.42f) * 5f + 0.12f) < 0.24f;
                int color = b < 2 ? 0x120A24 : b == bands - 1 && grown < 1f ? 0xF4EEFF : line ? 0x2A1C50 : 0xA998DC;
                band(out, pose, side * iris[0], iris[1], r0, r1, whole, iris[3], iris[4], color);
            }
        }
    }

    /** A piece of the eye between two circles, cut off at its edges. */
    private static void band(VertexConsumer out, Matrix4f pose, float x, float y, float r0, float r1, float half, float top, float bottom, int color) {
        int n = 32, cr = color >> 16 & 255, cg = color >> 8 & 255, cb = color & 255;
        float z = -4.045f / 16f;
        for (int i = 0; i < n; i++) {
            float a0 = i * Mth.TWO_PI / n, a1 = (i + 1) * Mth.TWO_PI / n;
            float[][] corners = {{a0, r0}, {a1, r0}, {a1, r1}, {a0, r1}};
            for (float[] c : corners) {
                out.vertex(pose, (x + Mth.clamp(Mth.cos(c[0]) * c[1], -half, half)) / 16f, Mth.clamp(y + Mth.sin(c[0]) * c[1], top, bottom) / 16f, z).color(cr, cg, cb, 255).endVertex();
            }
        }
    }

    private static void glow(PoseStack stack, MultiBufferSource buffers, int rings, float[] iris, int color, int light, float opening) {
        EyeMarks.shine(stack, buffers, iris[0], iris[1], color, light, opening, rings == 2, 0.42f, 0.55f);
        EyeMarks.shine(stack, buffers, iris[0], iris[1], mix(color, 0xFFFFFF, 0.5f), light, opening, rings == 2, 0.25f, -0.45f); // and a bright heart
    }

    /** A thin ring cut off at the lids. */
    private static void ring(VertexConsumer out, Matrix4f pose, float x, float y, float r, float wide, float top, float bottom, int color, float alpha) {
        int n = 20;
        float half = 1.05f; // how far the eye reaches to either side
        int cr = color >> 16 & 255, cg = color >> 8 & 255, cb = color & 255, a = (int) (alpha * 255);
        for (int i = 0; i < n; i++) {
            float a0 = i * Mth.TWO_PI / n, a1 = (i + 1) * Mth.TWO_PI / n;
            float x0 = Mth.cos(a0) * r, y0 = Mth.sin(a0) * r, x1 = Mth.cos(a1) * r, y1 = Mth.sin(a1) * r;
            float g = (r + wide) / r;
            if (Math.max(Math.abs(x0), Math.abs(x1)) * g > half || Math.min(y0, y1) * g + y < top || Math.max(y0, y1) * g + y > bottom) {
                continue;
            }
            float z = -4.05f / 16f;
            out.vertex(pose, (x + x0) / 16f, (y + y0) / 16f, z).color(cr, cg, cb, a).endVertex();
            out.vertex(pose, (x + x1) / 16f, (y + y1) / 16f, z).color(cr, cg, cb, a).endVertex();
            out.vertex(pose, (x + x1 * g) / 16f, (y + y1 * g) / 16f, z).color(cr, cg, cb, a).endVertex();
            out.vertex(pose, (x + x0 * g) / 16f, (y + y0 * g) / 16f, z).color(cr, cg, cb, a).endVertex();
        }
    }

    private static int mix(int a, int b, float t) {
        int r = Math.round(Mth.lerp(t, a >> 16 & 255, b >> 16 & 255)), g = Math.round(Mth.lerp(t, a >> 8 & 255, b >> 8 & 255)), bl = Math.round(Mth.lerp(t, a & 255, b & 255));
        return r << 16 | g << 8 | bl;
    }
}
