package com.noirm.client.rinnegan;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.noirm.client.ui.Theme;
import com.noirm.rinnegan.RinnePath;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** The rings, drawn big with triangles: brushed ink on still water. Nothing in it is a circle drawn by a machine. */
public final class RinneArt {
    public static final int LIGHT = 0xFFF1EBFF, BODY = 0xFFB7A8E6, DEEP = 0xFF6A57A8, EDGE = 0xFF2A1C50, INK = 0xFF150D2B;
    private static final int SEGMENTS = 72;
    /** Where the rings lie (share of the radius). */
    private static final float[] RINGS = {0.24f, 0.42f, 0.60f, 0.78f, 0.955f};

    private RinneArt() {}

    /**
     * The whole eye, radius {@code r}. {@code rings}: how many have come (a fraction is one growing out of the pupil);
     * {@code tomoe}: 0-1, the six on the two inner rings (one eye); {@code path}: the wedge that is lit (null: none).
     */
    public static void eye(GuiGraphics g, float cx, float cy, float r, float rings, float tomoe, float spin, RinnePath path, float time, float alpha) {
        begin(g);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        Matrix4f m = g.pose().last().pose();
        b.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        band(b, m, cx, cy, r * 0.98f, r * 1.12f, INK, INK & 0xFFFFFF, alpha); // the limbal shadow
        band(b, m, cx, cy, 0, r * 0.5f, LIGHT, BODY, alpha);
        band(b, m, cx, cy, r * 0.5f, r, BODY, DEEP, alpha);
        if (path != null && path != RinnePath.OUTER) { // its part of the wheel holds a light
            int c = 0xFF000000 | path.color();
            float mid = angle(path), half = Mth.PI / 6;
            wedge(b, m, cx, cy, r * 0.12f, r * 0.955f, mid - half, mid + half, Theme.alpha(c, 0.10f), Theme.alpha(c, 0.62f), alpha);
        } else if (path != null) {
            band(b, m, cx, cy, r * 0.60f, r * 0.955f, Theme.alpha(0xFF000000 | path.color(), 0f), Theme.alpha(0xFF000000 | path.color(), 0.6f), alpha);
        }
        for (int i = 0; i < 90; i++) { // fibres, as in any eye: they run out from the pupil and some are lit
            float a = i * Mth.TWO_PI / 90 + 0.03f * Mth.sin(i * 7.3f), lit = 0.5f + 0.5f * Mth.sin(i * 2.399f + time * 0.35f);
            float from = 0.13f + 0.16f * Mth.frac(i * 0.618f), to = 0.62f + 0.33f * Mth.frac(i * 0.382f);
            wedge(b, m, cx, cy, r * from, r * to, a - 0.007f, a + 0.007f, i % 3 == 0 ? 0x00FFFFFF : 0x002A1C50, i % 3 == 0 ? (int) (70 * lit) << 24 | 0xFFFFFF : 0x342A1C50, alpha);
        }
        for (int k = 0; k < 3; k++) { // light on water: slow bands that drift through it
            float t = Mth.frac(time * 0.07f + k / 3f), at = r * (0.15f + 0.8f * t), glow = 0.22f * Mth.sin(t * Mth.PI);
            band(b, m, cx, cy, at - r * 0.07f, at, 0x00FFFFFF, (int) (255 * glow) << 24 | 0xFFFFFF, alpha);
            band(b, m, cx, cy, at, at + r * 0.05f, (int) (255 * glow) << 24 | 0xFFFFFF, 0x00FFFFFF, alpha);
        }
        for (int i = 0; i < 6; i++) { // the six spokes, hardly there
            float a = -Mth.HALF_PI + Mth.PI / 6 + i * Mth.PI / 3;
            wedge(b, m, cx, cy, r * 0.24f, r * 0.955f, a - 0.006f, a + 0.006f, 0x18150D2B, 0x50150D2B, alpha);
        }
        for (int i = 0; i < RINGS.length; i++) {
            float come = Mth.clamp(rings - i, 0f, 1f);
            if (come <= 0f) {
                continue;
            }
            float at = RINGS[i] * r * (1 - (1 - come) * (1 - come));
            float breath = 1f + 0.006f * Mth.sin(time * 1.1f + i * 1.7f);
            brush(b, m, cx, cy, at * breath, r * (0.030f + 0.012f * i / 4f) * (0.5f + 0.5f * come), i, spin * (i % 2 == 0 ? 1 : -0.6f), alpha);
        }
        band(b, m, cx, cy, 0, r * 0.085f, INK, INK, alpha);
        if (tomoe > 0f) {
            for (int k = 0; k < 6; k++) {
                float ring = RINGS[k % 2] * r, a = spin * (k % 2 == 0 ? 1 : -0.6f) - Mth.HALF_PI + k * Mth.PI / 3;
                comma(b, m, cx, cy, ring, a, r * 0.055f * tomoe, k % 2 == 0 ? 1 : -1, alpha);
            }
        }
        shade(b, m, cx, cy, r, alpha); // the lid's shadow over the upper half
        // the wet light on it
        band(b, m, cx - r * 0.30f, cy - r * 0.34f, 0, r * 0.05f, 0xF0FFFFFF, 0xC0FFFFFF, alpha);
        band(b, m, cx - r * 0.30f, cy - r * 0.34f, r * 0.05f, r * 0.13f, 0xC0FFFFFF, 0x00FFFFFF, alpha);
        band(b, m, cx + r * 0.36f, cy + r * 0.42f, 0, r * 0.06f, 0x60FFFFFF, 0x00FFFFFF, alpha);
        BufferUploader.drawWithShader(b.end());
        end();
    }

    /** Darker from the top down, inside the circle. */
    private static void shade(BufferBuilder b, Matrix4f m, float cx, float cy, float r, float alpha) {
        int n = 40;
        for (int i = 0; i < n; i++) {
            float x0 = -1 + 2f * i / n, x1 = -1 + 2f * (i + 1) / n, y0 = -Mth.sqrt(1 - x0 * x0), y1 = -Mth.sqrt(1 - x1 * x1);
            float f0 = -0.05f + 0.25f * x0 * x0, f1 = -0.05f + 0.25f * x1 * x1;
            if (y0 > f0 || y1 > f1) {
                continue;
            }
            point(b, m, cx + x0 * r, cy + y0 * r, 0x9C0C0720, alpha);
            point(b, m, cx + x1 * r, cy + y1 * r, 0x9C0C0720, alpha);
            point(b, m, cx + x1 * r, cy + f1 * r, 0x000C0720, alpha);
            point(b, m, cx + x0 * r, cy + y0 * r, 0x9C0C0720, alpha);
            point(b, m, cx + x1 * r, cy + f1 * r, 0x000C0720, alpha);
            point(b, m, cx + x0 * r, cy + f0 * r, 0x000C0720, alpha);
        }
    }

    /** One brushed ring by itself (the world outside the eye, screens, the HUD). */
    public static void ring(GuiGraphics g, float cx, float cy, float r, float wide, int seed, float spin, int color, float alpha) {
        begin(g);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        brush(b, g.pose().last().pose(), cx, cy, r, wide, seed, spin, color, alpha);
        BufferUploader.drawWithShader(b.end());
        end();
    }

    /** The middle of a path's part of the wheel (radians, clockwise from the right): gods on top, then round to the right. */
    public static float angle(RinnePath path) {
        return -Mth.HALF_PI + path.ordinal() * Mth.PI / 3;
    }

    private static void brush(BufferBuilder b, Matrix4f m, float cx, float cy, float at, float wide, int seed, float spin, float alpha) {
        brush(b, m, cx, cy, at, wide, seed, spin, INK, alpha);
    }

    /** A line that swells, thins and almost breaks where the brush was lifted. */
    private static void brush(BufferBuilder b, Matrix4f m, float cx, float cy, float at, float wide, int seed, float spin, int color, float alpha) {
        for (int i = 0; i < SEGMENTS; i++) {
            float a0 = i * Mth.TWO_PI / SEGMENTS, a1 = (i + 1) * Mth.TWO_PI / SEGMENTS;
            float w0 = weight(a0, seed) * wide, w1 = weight(a1, seed) * wide;
            float c0 = Mth.cos(a0 + spin), s0 = Mth.sin(a0 + spin), c1 = Mth.cos(a1 + spin), s1 = Mth.sin(a1 + spin);
            float soft = Math.min(0.7f, wide * 0.5f);
            strip(b, m, cx, cy, c0, s0, c1, s1, at - w0, at + w0, at - w1, at + w1, color, color, alpha);
            strip(b, m, cx, cy, c0, s0, c1, s1, at + w0, at + w0 + soft, at + w1, at + w1 + soft, color, color & 0xFFFFFF, alpha);
            strip(b, m, cx, cy, c0, s0, c1, s1, at - w0 - soft, at - w0, at - w1 - soft, at - w1, color & 0xFFFFFF, color, alpha);
        }
    }

    private static float weight(float a, int seed) {
        float lifted = 0.5f + 0.5f * Mth.cos(a - seed * 2.3f);
        return 0.42f + 0.62f * (1 - lifted * lifted * lifted * lifted) + 0.10f * Mth.sin(a * 5 + seed) + 0.06f * Mth.sin(a * 11 + seed * 3);
    }

    private static void comma(BufferBuilder b, Matrix4f m, float cx, float cy, float ring, float at, float size, int way, float alpha) {
        float hx = cx + Mth.cos(at) * ring, hy = cy + Mth.sin(at) * ring;
        band(b, m, hx, hy, 0, size, INK, INK, alpha);
        int n = 10;
        for (int i = 0; i < n; i++) {
            float f0 = i / (float) n, f1 = (i + 1) / (float) n;
            float a0 = at - way * f0 * 0.95f, a1 = at - way * f1 * 0.95f, w0 = size * 0.85f * (1 - f0), w1 = size * 0.85f * (1 - f1);
            float r0 = ring + size * 0.9f * f0, r1 = ring + size * 0.9f * f1;
            strip(b, m, cx, cy, Mth.cos(a0), Mth.sin(a0), Mth.cos(a1), Mth.sin(a1), r0 - w0, r0 + w0, r1 - w1, r1 + w1, INK, INK, alpha);
        }
    }

    // ---------------------------------------------------------------- triangles

    private static void begin(GuiGraphics g) {
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    private static void end() {
        RenderSystem.enableCull();
    }

    private static void band(BufferBuilder b, Matrix4f m, float cx, float cy, float r0, float r1, int inner, int outer, float alpha) {
        for (int i = 0; i < SEGMENTS; i++) {
            float a0 = i * Mth.TWO_PI / SEGMENTS, a1 = (i + 1) * Mth.TWO_PI / SEGMENTS;
            strip(b, m, cx, cy, Mth.cos(a0), Mth.sin(a0), Mth.cos(a1), Mth.sin(a1), r0, r1, r0, r1, inner, outer, alpha);
        }
    }

    private static void wedge(BufferBuilder b, Matrix4f m, float cx, float cy, float r0, float r1, float from, float to, int inner, int outer, float alpha) {
        int n = Math.max(1, Mth.ceil((to - from) * 14));
        for (int i = 0; i < n; i++) {
            float a0 = from + (to - from) * i / n, a1 = from + (to - from) * (i + 1) / n;
            strip(b, m, cx, cy, Mth.cos(a0), Mth.sin(a0), Mth.cos(a1), Mth.sin(a1), r0, r1, r0, r1, inner, outer, alpha);
        }
    }

    private static void strip(BufferBuilder b, Matrix4f m, float cx, float cy, float c0, float s0, float c1, float s1, float in0, float out0, float in1, float out1,
                              int inner, int outer, float alpha) {
        point(b, m, cx + c0 * in0, cy + s0 * in0, inner, alpha);
        point(b, m, cx + c0 * out0, cy + s0 * out0, outer, alpha);
        point(b, m, cx + c1 * out1, cy + s1 * out1, outer, alpha);
        point(b, m, cx + c0 * in0, cy + s0 * in0, inner, alpha);
        point(b, m, cx + c1 * out1, cy + s1 * out1, outer, alpha);
        point(b, m, cx + c1 * in1, cy + s1 * in1, inner, alpha);
    }

    private static void point(BufferBuilder b, Matrix4f m, float x, float y, int c, float alpha) {
        b.vertex(m, x, y, 0).color(c >> 16 & 0xFF, c >> 8 & 0xFF, c & 0xFF, (int) ((c >>> 24) * Mth.clamp(alpha, 0f, 1f))).endVertex();
    }
}
