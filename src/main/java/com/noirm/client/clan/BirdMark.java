package com.noirm.client.clan;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * The mark of the caged bird, drawn stroke by stroke (no texture): two bars that meet over and under a small bird, and a
 * hook on either side. Our own sign. The same strokes go on a screen, on a forehead, and in the air when the mark breaks.
 */
public final class BirdMark {
    /** {x0, y0, control x, control y, x1, y1, width}: x to the right, y down, the whole mark in -1..1. */
    private static final float[][] BENDS = {
            {0, -1, -1.3f, -0.05f, 0, 1, 1f}, {0, -1, 1.3f, -0.05f, 0, 1, 1f},
            {0, -1, 0, -0.7f, 0, -0.44f, 0.8f},
            {0, 0.2f, -0.16f, -0.3f, -0.47f, -0.24f, 1.15f}, {0, 0.2f, 0.16f, -0.3f, 0.47f, -0.24f, 1.15f},
            {0, 0.16f, 0.02f, 0.4f, 0, 0.6f, 0.75f},
            {-0.9f, -0.66f, -1.22f, 0, -0.9f, 0.66f, 0.85f}, {0.9f, -0.66f, 1.22f, 0, 0.9f, 0.66f, 0.85f}};
    public static final int STROKES = BENDS.length;
    private static final int STEPS = 14;

    private BirdMark() {}

    static float x(int stroke, float t) {
        float[] b = BENDS[stroke];
        return (1 - t) * (1 - t) * b[0] + 2 * t * (1 - t) * b[2] + t * t * b[4];
    }

    static float y(int stroke, float t) {
        float[] b = BENDS[stroke];
        return (1 - t) * (1 - t) * b[1] + 2 * t * (1 - t) * b[3] + t * t * b[5];
    }

    /** How wide the brush is at {@code t} of a stroke: it lands, presses and lifts. */
    private static float brush(int stroke, float t) {
        return BENDS[stroke][6] * (0.35f + 0.65f * (float) Math.pow(Math.sin(Math.PI * Mth.clamp(0.08f + 0.86f * t, 0, 1)), 0.6));
    }

    /** How much of {@code stroke} stands when the whole mark has come {@code progress} (0-1) of the way: one after the other. */
    static float stands(int stroke, float progress) {
        return Mth.clamp(progress * STROKES - stroke, 0f, 1f);
    }

    /** On a screen, {@code size} from its middle to its top. {@code blur}: how much wider the soft rim round a stroke is. */
    public static void screen(GuiGraphics g, float cx, float cy, float size, float progress, float width, int colour, float alpha, float blur, boolean glow) {
        if (alpha <= 0.01f || progress <= 0f) {
            return;
        }
        Batch b = new Batch(g, glow);
        for (int s = 0; s < STROKES; s++) {
            stroke(b, s, 0f, stands(s, progress), cx, cy, size, 0f, width, colour, alpha, blur);
        }
        b.end();
    }

    /** One stroke of it (or a piece, from {@code from} to {@code to}), turned by {@code turn} round the piece's own middle. */
    static void stroke(Batch b, int s, float from, float to, float cx, float cy, float size, float turn, float width, int colour, float alpha, float blur) {
        if (to - from < 0.01f) {
            return;
        }
        float mx = x(s, (from + to) / 2), my = y(s, (from + to) / 2), cos = Mth.cos(turn), sin = Mth.sin(turn);
        int n = Math.max(2, Math.round(STEPS * (to - from)));
        float px = 0, py = 0, pnx = 0, pny = 0, pw = 0;
        for (int i = 0; i <= n; i++) {
            float t = from + (to - from) * i / n, e = 0.01f;
            float dx = x(s, Math.min(1, t + e)) - x(s, Math.max(0, t - e)), dy = y(s, Math.min(1, t + e)) - y(s, Math.max(0, t - e));
            float len = Math.max(1e-5f, Mth.sqrt(dx * dx + dy * dy)), rx = x(s, t) - mx, ry = y(s, t) - my;
            float qx = cx + size * (mx + rx * cos - ry * sin), qy = cy + size * (my + rx * sin + ry * cos);
            float nx = -(dx * sin + dy * cos) / len, ny = (dx * cos - dy * sin) / len, w = width * brush(s, t) * 0.5f;
            if (i > 0) {
                b.quad(px - pnx * pw, py - pny * pw, px + pnx * pw, py + pny * pw, qx + nx * w, qy + ny * w, qx - nx * w, qy - ny * w, colour, alpha, alpha, alpha, alpha);
                if (blur > 0) {
                    float o0 = pw + blur, o1 = w + blur;
                    b.quad(px + pnx * pw, py + pny * pw, px + pnx * o0, py + pny * o0, qx + nx * o1, qy + ny * o1, qx + nx * w, qy + ny * w, colour, alpha * 0.55f, 0, 0, alpha * 0.55f);
                    b.quad(px - pnx * pw, py - pny * pw, px - pnx * o0, py - pny * o0, qx - nx * o1, qy - ny * o1, qx - nx * w, qy - ny * w, colour, alpha * 0.55f, 0, 0, alpha * 0.55f);
                }
            }
            if (blur > 0 && (i == 0 || i == n)) { // the ends are round, or the light would stop at a cut
                b.cap(qx, qy, w, (float) Mth.atan2(ny, nx) + (i == 0 ? 0 : -Mth.PI), colour, alpha, alpha * 0.55f, blur);
            }
            px = qx;
            py = qy;
            pnx = nx;
            pny = ny;
            pw = w;
        }
    }

    /** On a forehead: in the head's own space (one unit = a block), {@code size} in model pixels, its light added on. */
    public static void face(Matrix4f m, VertexConsumer out, float cx, float cy, float z, float size, float progress, int colour, float alpha) {
        int r = colour >> 16 & 255, g = colour >> 8 & 255, b = colour & 255, a = (int) (255 * Mth.clamp(alpha, 0, 1));
        for (int s = 0; s < STROKES; s++) {
            float to = stands(s, progress);
            for (int i = 0; i < 8 && to > 0; i++) {
                float t0 = to * i / 8, t1 = to * (i + 1) / 8, x0 = x(s, t0), y0 = y(s, t0), x1 = x(s, t1), y1 = y(s, t1);
                float len = Math.max(1e-4f, Mth.sqrt((x1 - x0) * (x1 - x0) + (y1 - y0) * (y1 - y0)));
                float nx = -(y1 - y0) / len * 0.1f, ny = (x1 - x0) / len * 0.1f;
                float[][] at = {{x0 - nx, y0 - ny}, {x0 + nx, y0 + ny}, {x1 + nx, y1 + ny}, {x1 - nx, y1 - ny}};
                for (int side = 0; side < 2; side++) { // (seen from either side of the quad)
                    for (int k = 0; k < 4; k++) {
                        float[] p = at[side == 0 ? k : 3 - k];
                        out.vertex(m, (cx + p[0] * size) / 16f, (cy + p[1] * size) / 16f, z / 16f).color(r, g, b, a).endVertex();
                    }
                }
            }
        }
    }

    /** A run of soft shapes on a screen. */
    static final class Batch {
        private final BufferBuilder out;
        private final Matrix4f m;

        Batch(GuiGraphics g, boolean glow) {
            g.flush();
            RenderSystem.enableBlend();
            RenderSystem.disableCull();
            RenderSystem.disableDepthTest();
            if (glow) {
                RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
            } else {
                RenderSystem.defaultBlendFunc();
            }
            RenderSystem.setShader(GameRenderer::getPositionColorShader);
            m = g.pose().last().pose();
            out = Tesselator.getInstance().getBuilder();
            out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        }

        void quad(float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3, int c, float a0, float a1, float a2, float a3) {
            put(x0, y0, c, a0);
            put(x1, y1, c, a1);
            put(x2, y2, c, a2);
            put(x3, y3, c, a3);
        }

        private void put(float x, float y, int c, float a) {
            out.vertex(m, x, y, 0).color(c >> 16 & 255, c >> 8 & 255, c & 255, (int) (255 * Mth.clamp(a, 0f, 1f))).endVertex();
        }

        /** A limb: round at both ends, {@code r0} thick at one and {@code r1} at the other, its rim melting away over {@code soft}. */
        void limb(float x0, float y0, float r0, float x1, float y1, float r1, int c, float a, float soft) {
            float dx = x1 - x0, dy = y1 - y0, len = Math.max(1e-4f, Mth.sqrt(dx * dx + dy * dy)), nx = -dy / len, ny = dx / len;
            quad(x0 - nx * r0, y0 - ny * r0, x0 + nx * r0, y0 + ny * r0, x1 + nx * r1, y1 + ny * r1, x1 - nx * r1, y1 - ny * r1, c, a, a, a, a);
            if (soft > 0) {
                for (int s = -1; s <= 1; s += 2) {
                    quad(x0 + s * nx * r0, y0 + s * ny * r0, x0 + s * nx * (r0 + soft), y0 + s * ny * (r0 + soft), x1 + s * nx * (r1 + soft), y1 + s * ny * (r1 + soft),
                            x1 + s * nx * r1, y1 + s * ny * r1, c, a, 0, 0, a);
                }
            }
            float way = (float) Mth.atan2(dy, dx);
            cap(x0, y0, r0, way + Mth.HALF_PI, c, a, a, soft);
            cap(x1, y1, r1, way - Mth.HALF_PI, c, a, a, soft);
        }

        void cap(float x, float y, float r, float from, int c, float a, float rim, float soft) {
            for (int i = 0; i < 10; i++) {
                float p = from + Mth.PI * i / 10, q = from + Mth.PI * (i + 1) / 10;
                quad(x, y, x, y, x + Mth.cos(p) * r, y + Mth.sin(p) * r, x + Mth.cos(q) * r, y + Mth.sin(q) * r, c, a, a, a, a);
                if (soft > 0) {
                    quad(x + Mth.cos(p) * r, y + Mth.sin(p) * r, x + Mth.cos(p) * (r + soft), y + Mth.sin(p) * (r + soft), x + Mth.cos(q) * (r + soft), y + Mth.sin(q) * (r + soft),
                            x + Mth.cos(q) * r, y + Mth.sin(q) * r, c, rim, 0, 0, rim);
                }
            }
        }

        void end() {
            BufferUploader.drawWithShader(out.end());
            RenderSystem.defaultBlendFunc();
            RenderSystem.enableCull();
            RenderSystem.enableDepthTest();
            RenderSystem.disableBlend();
        }
    }
}
