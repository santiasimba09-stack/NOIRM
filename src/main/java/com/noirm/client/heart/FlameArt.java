package com.noirm.client.heart;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** Flames and light drawn as soft shapes on a screen (no texture): the candle of a heart, the small lights of the way back. */
public final class FlameArt {
    private static final int STEPS = 26;

    private FlameArt() {}

    /** A pool of light: {@code color} in the middle, nothing at {@code r}. */
    public static void light(GuiGraphics g, float cx, float cy, float r, float squash, int color, float alpha, boolean glow) {
        BufferBuilder b = begin(glow);
        Matrix4f m = g.pose().last().pose();
        for (int ring = 0; ring < 4; ring++) {
            float r0 = r * ring / 4f, r1 = r * (ring + 1) / 4f, a0 = alpha * fall(ring / 4f), a1 = alpha * fall((ring + 1) / 4f);
            for (int i = 0; i < 40; i++) {
                float p = Mth.TWO_PI * i / 40, q = Mth.TWO_PI * (i + 1) / 40;
                quad(b, m, cx + Mth.cos(p) * r0, cy + Mth.sin(p) * r0 * squash, cx + Mth.cos(p) * r1, cy + Mth.sin(p) * r1 * squash,
                        cx + Mth.cos(q) * r1, cy + Mth.sin(q) * r1 * squash, cx + Mth.cos(q) * r0, cy + Mth.sin(q) * r0 * squash, color, a0, a1, a1, a0);
            }
        }
        end(b);
    }

    private static float fall(float t) {
        return (1f - t) * (1f - t);
    }

    /**
     * One tongue of flame standing on ({@code cx}, {@code cy}): fat near the foot, drawn out to a tip that licks from side to
     * side. {@code wild}: how much it whips about. Core colour in the middle, {@code edge} at the rim, soft outside.
     */
    public static void tongue(GuiGraphics g, float cx, float cy, float w, float h, float time, float seed, float wild, int core, int edge, float alpha, boolean glow) {
        if (h < 0.5f || w < 0.3f || alpha <= 0.01f) {
            return;
        }
        BufferBuilder b = begin(glow);
        Matrix4f m = g.pose().last().pose();
        float soft = Math.max(1.2f, w * 0.35f);
        for (int i = 0; i < STEPS; i++) {
            float t0 = i / (float) STEPS, t1 = (i + 1) / (float) STEPS;
            float x0 = cx + sway(t0, time, seed, wild) * w, x1 = cx + sway(t1, time, seed, wild) * w, y0 = cy - h * t0, y1 = cy - h * t1;
            float w0 = width(t0, time, seed, wild) * w, w1 = width(t1, time, seed, wild) * w;
            float a0 = alpha * (0.55f + 0.45f * Math.min(1f, t0 * 5f)) * (1f - 0.35f * t0), a1 = alpha * (0.55f + 0.45f * Math.min(1f, t1 * 5f)) * (1f - 0.35f * t1);
            for (int side = -1; side <= 1; side += 2) {
                // core to rim, then the rim melting away
                float in0 = w0 * 0.45f, in1 = w1 * 0.45f;
                quad(b, m, x0, y0, x0 + side * in0, y0, x1 + side * in1, y1, x1, y1, core, a0, a0, a1, a1);
                shade(b, m, x0 + side * in0, y0, x0 + side * w0, y0, x1 + side * w1, y1, x1 + side * in1, y1, core, edge, a0, a1);
                quad(b, m, x0 + side * w0, y0, x0 + side * (w0 + soft * w0 / Math.max(w, 0.1f)), y0, x1 + side * (w1 + soft * w1 / Math.max(w, 0.1f)), y1, x1 + side * w1, y1, edge, a0, 0, 0, a1);
            }
        }
        end(b);
    }

    private static float width(float t, float time, float seed, float wild) {
        float body = (float) Math.pow(Math.sin(Math.PI * Math.pow(t * 0.94f + 0.06f, 0.62f)), 0.9);
        float lick = 1f + (0.05f + 0.16f * wild) * t * Mth.sin(time * (7f + 3f * wild) + seed * 9f - t * 9f);
        return Math.max(0f, body * lick);
    }

    private static float sway(float t, float time, float seed, float wild) {
        float s = Mth.sin(time * 2.1f + seed * 5f - t * 2.2f) * 0.35f + Mth.sin(time * 5.3f + seed * 11f - t * 5f) * (0.12f + 0.5f * wild);
        return s * t * t;
    }

    static BufferBuilder begin(boolean glow) {
        RenderSystem.enableBlend();
        RenderSystem.disableCull();
        if (glow) {
            RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        } else {
            RenderSystem.defaultBlendFunc();
        }
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        return b;
    }

    static void end(BufferBuilder b) {
        BufferUploader.drawWithShader(b.end());
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    static void quad(BufferBuilder b, Matrix4f m, float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3, int c, float a0, float a1, float a2, float a3) {
        put(b, m, x0, y0, c, a0);
        put(b, m, x1, y1, c, a1);
        put(b, m, x2, y2, c, a2);
        put(b, m, x3, y3, c, a3);
    }

    private static void shade(BufferBuilder b, Matrix4f m, float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3, int in, int out, float a0, float a1) {
        put(b, m, x0, y0, in, a0);
        put(b, m, x1, y1, out, a0);
        put(b, m, x2, y2, out, a1);
        put(b, m, x3, y3, in, a1);
    }

    private static void put(BufferBuilder b, Matrix4f m, float x, float y, int c, float a) {
        b.vertex(m, x, y, 0).color(c >> 16 & 255, c >> 8 & 255, c & 255, (int) (255 * Mth.clamp(a, 0f, 1f))).endVertex();
    }
}
