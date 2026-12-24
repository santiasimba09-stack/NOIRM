package com.noirm.client.eyes;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.noirm.client.ui.Theme;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** A big Sharingan drawn with triangles (smooth at any size): the iris, the ring, the pupil and its turning tomoe. */
public final class IrisArt {
    private static final int SEGMENTS = 56;

    private IrisArt() {}

    /** The colours of an iris, from the middle out: the light, the body, the rim, the edge, the fibres, the track, the pupil. */
    private record Hue(int light, int body, int rim, int edge, int fibre, int track, int pupil, int shade) {}

    private static final Hue RED = new Hue(0xFFF02A26, 0xFFC4101A, 0xFF7A060E, 0xFF160306, 0x50FF7A5A, 0xB0300408, 0xFF080103, 0xFF0C0204);
    /** A child of both clans: white, the tomoe on a red track. */
    private static final Hue WHITE = new Hue(0xFFFFFFFF, 0xFFEFEAFB, 0xFFA8A0D2, 0xFF3A345C, 0x509088C0, 0xFFC01828, 0xFFDDD6F2, 0xFF1A1630);

    /** An iris of radius {@code r} with {@code tomoe} tomoe, turned by {@code spin} radians. */
    public static void sharingan(GuiGraphics g, float cx, float cy, float r, float tomoe, float spin, float alpha) {
        iris(g, cx, cy, r, tomoe, spin, alpha, RED);
    }

    /** The local player's own: white for a child of both clans. */
    public static void mine(GuiGraphics g, float cx, float cy, float r, float tomoe, float spin, float alpha) {
        iris(g, cx, cy, r, tomoe, spin, alpha, com.noirm.client.ClientPowers.localFused() ? WHITE : RED);
    }

    private static void iris(GuiGraphics g, float cx, float cy, float r, float tomoe, float spin, float alpha, Hue hue) {
        begin(g);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        Matrix4f m = g.pose().last().pose();
        b.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        disc(b, m, cx, cy, 0, r * 1.10f, hue.shade, hue.shade & 0xFFFFFF, alpha, r * 0.97f); // the limbal shadow
        ring(b, m, cx, cy, 0, r * 0.62f, hue.light, hue.body, alpha);
        ring(b, m, cx, cy, r * 0.62f, r * 0.93f, hue.body, hue.rim, alpha);
        ring(b, m, cx, cy, r * 0.93f, r, hue.edge, hue.edge, alpha);
        for (int i = 0; i < 40; i++) { // fibres
            float a = i * Mth.TWO_PI / 40 + 0.05f * Mth.sin(i * 12.9f);
            blade(b, m, cx, cy, a, r * 0.24f, r * (0.70f + 0.18f * Mth.sin(i * 7.7f)), r * 0.014f, hue.fibre, alpha);
        }
        ring(b, m, cx, cy, r * 0.565f, r * 0.60f, hue.track, hue.track, alpha); // the track the tomoe run on
        if (hue != RED) {
            ring(b, m, cx, cy, r * 0.18f, r * 0.215f, hue.rim, hue.rim, alpha);
        }
        ring(b, m, cx, cy, 0, r * 0.19f, hue.pupil, hue.pupil, alpha);
        int whole = Mth.ceil(tomoe);
        for (int i = 0; i < whole; i++) {
            float grown = Mth.clamp(tomoe - i, 0f, 1f);
            tomoe(b, m, cx, cy, r, spin + i * Mth.TWO_PI / Math.max(1, whole), grown, alpha);
        }
        BufferUploader.drawWithShader(b.end());
        end();
    }

    /** One comma: a round head on the track, and a tail that curls after it. */
    private static void tomoe(BufferBuilder b, Matrix4f m, float cx, float cy, float r, float at, float size, float alpha) {
        float track = r * 0.58f, head = r * 0.135f * size;
        float hx = cx + Mth.cos(at) * track, hy = cy + Mth.sin(at) * track;
        ring(b, m, hx, hy, 0, head, 0xFF080103, 0xFF080103, alpha);
        int n = 14;
        float px = 0, py = 0, pw = 0;
        for (int i = 0; i <= n; i++) {
            float f = i / (float) n;
            float a = at - f * 0.78f * size; // trailing behind the turn
            float out = track + head * (0.35f + 1.15f * f * f);
            float x = cx + Mth.cos(a) * out, y = cy + Mth.sin(a) * out, w = head * 0.86f * (1 - f * f);
            if (i > 0) {
                float a0 = at - (i - 1f) / n * 0.78f * size;
                quad(b, m, px - Mth.cos(a0) * pw, py - Mth.sin(a0) * pw, px + Mth.cos(a0) * pw, py + Mth.sin(a0) * pw,
                        x + Mth.cos(a) * w, y + Mth.sin(a) * w, x - Mth.cos(a) * w, y - Mth.sin(a) * w, 0xFF080103, alpha);
            }
            px = x;
            py = y;
            pw = w;
        }
    }

    /** A ring of light (or any flat ring) between two radii. */
    public static void halo(GuiGraphics g, float cx, float cy, float r0, float r1, int inner, int outer, float alpha) {
        begin(g);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        ring(b, g.pose().last().pose(), cx, cy, r0, r1, inner, outer, alpha);
        BufferUploader.drawWithShader(b.end());
        end();
    }

    /** A slice of a ring from angle {@code a0} to {@code a1} (radians), shaded from the inside out, its edges a hair soft. */
    public static void wedge(GuiGraphics g, float cx, float cy, float r0, float r1, float a0, float a1, int inner, int outer, float alpha) {
        begin(g);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        Matrix4f m = g.pose().last().pose();
        b.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        int n = Math.max(2, Mth.ceil(Math.abs(a1 - a0) * 14));
        float soft = 0.6f;
        for (int i = 0; i < n; i++) {
            float f = a0 + (a1 - a0) * i / n, t = a0 + (a1 - a0) * (i + 1) / n;
            arc(b, m, cx, cy, r0, r1, f, t, inner, outer, alpha);
            arc(b, m, cx, cy, r1, r1 + soft, f, t, outer, outer & 0xFFFFFF, alpha);
            arc(b, m, cx, cy, r0 - soft, r0, f, t, inner & 0xFFFFFF, inner, alpha);
        }
        BufferUploader.drawWithShader(b.end());
        end();
    }

    private static void arc(BufferBuilder b, Matrix4f m, float cx, float cy, float r0, float r1, float a0, float a1, int inner, int outer, float alpha) {
        float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
        point(b, m, cx + c0 * r0, cy + s0 * r0, inner, alpha);
        point(b, m, cx + c0 * r1, cy + s0 * r1, outer, alpha);
        point(b, m, cx + c1 * r1, cy + s1 * r1, outer, alpha);
        point(b, m, cx + c0 * r0, cy + s0 * r0, inner, alpha);
        point(b, m, cx + c1 * r1, cy + s1 * r1, outer, alpha);
        point(b, m, cx + c1 * r0, cy + s1 * r0, inner, alpha);
    }

    /** The white of an eye with lids: an almond {@code 2 w} wide, open by {@code open} (0–1). */
    public static void almond(GuiGraphics g, float cx, float cy, float w, float h, float open, int color, float alpha) {
        begin(g);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        Matrix4f m = g.pose().last().pose();
        b.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < SEGMENTS; i++) {
            float x0 = -w + 2 * w * i / SEGMENTS, x1 = -w + 2 * w * (i + 1) / SEGMENTS;
            float h0 = lid(x0 / w) * h * open, h1 = lid(x1 / w) * h * open;
            quad(b, m, cx + x0, cy - h0, cx + x0, cy + h0 * 0.8f, cx + x1, cy + h1 * 0.8f, cx + x1, cy - h1, color, alpha);
        }
        BufferUploader.drawWithShader(b.end());
        end();
    }

    /** Everything of the box {@code 2 w × 2 h} that is not the almond: the lids, over the iris. */
    public static void lids(GuiGraphics g, float cx, float cy, float w, float h, float open, int color, float alpha) {
        lids(g, cx, cy, w, h, open, color, alpha, false);
    }

    /** The same, in a circle as wide as the eye instead of a box ({@code round}). */
    public static void lids(GuiGraphics g, float cx, float cy, float w, float h, float open, int color, float alpha, boolean round) {
        begin(g);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        Matrix4f m = g.pose().last().pose();
        b.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < SEGMENTS; i++) {
            float x0 = -w + 2 * w * i / SEGMENTS, x1 = -w + 2 * w * (i + 1) / SEGMENTS;
            float h0 = lid(x0 / w) * h * open, h1 = lid(x1 / w) * h * open;
            float e0 = round ? (float) Math.sqrt(Math.max(0, w * w - x0 * x0)) : h * 1.25f, e1 = round ? (float) Math.sqrt(Math.max(0, w * w - x1 * x1)) : h * 1.25f;
            quad(b, m, cx + x0, cy - e0, cx + x0, cy - h0, cx + x1, cy - h1, cx + x1, cy - e1, color, alpha);
            quad(b, m, cx + x0, cy + h0 * 0.8f, cx + x0, cy + e0, cx + x1, cy + e1, cx + x1, cy + h1 * 0.8f, color, alpha);
            float t = h * 0.07f; // the lash line
            quad(b, m, cx + x0, cy - h0 - t, cx + x0, cy - h0 + t * 0.4f, cx + x1, cy - h1 + t * 0.4f, cx + x1, cy - h1 - t, 0xFF060203, alpha);
        }
        BufferUploader.drawWithShader(b.end());
        end();
    }

    private static float lid(float x) {
        return (float) Math.pow(Math.max(0, 1 - x * x), 0.75);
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

    private static void disc(BufferBuilder b, Matrix4f m, float cx, float cy, float r0, float r1, int inner, int outer, float alpha, float from) {
        ring(b, m, cx, cy, Math.max(r0, from), r1, inner, outer, alpha);
    }

    private static void ring(BufferBuilder b, Matrix4f m, float cx, float cy, float r0, float r1, int inner, int outer, float alpha) {
        for (int i = 0; i < SEGMENTS; i++) {
            float a0 = i * Mth.TWO_PI / SEGMENTS, a1 = (i + 1) * Mth.TWO_PI / SEGMENTS;
            float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
            point(b, m, cx + c0 * r0, cy + s0 * r0, inner, alpha);
            point(b, m, cx + c0 * r1, cy + s0 * r1, outer, alpha);
            point(b, m, cx + c1 * r1, cy + s1 * r1, outer, alpha);
            point(b, m, cx + c0 * r0, cy + s0 * r0, inner, alpha);
            point(b, m, cx + c1 * r1, cy + s1 * r1, outer, alpha);
            point(b, m, cx + c1 * r0, cy + s1 * r0, inner, alpha);
        }
    }

    private static void blade(BufferBuilder b, Matrix4f m, float cx, float cy, float a, float r0, float r1, float w, int color, float alpha) {
        float c = Mth.cos(a), s = Mth.sin(a);
        point(b, m, cx + c * r0 - s * w, cy + s * r0 + c * w, color, alpha);
        point(b, m, cx + c * r0 + s * w, cy + s * r0 - c * w, color, alpha);
        point(b, m, cx + c * r1, cy + s * r1, color & 0xFFFFFF, alpha);
    }

    private static void quad(BufferBuilder b, Matrix4f m, float x0, float y0, float x1, float y1, float x2, float y2, float x3, float y3,
                             int color, float alpha) {
        point(b, m, x0, y0, color, alpha);
        point(b, m, x1, y1, color, alpha);
        point(b, m, x2, y2, color, alpha);
        point(b, m, x0, y0, color, alpha);
        point(b, m, x2, y2, color, alpha);
        point(b, m, x3, y3, color, alpha);
    }

    private static void point(BufferBuilder b, Matrix4f m, float x, float y, int c, float alpha) {
        b.vertex(m, x, y, 0).color(c >> 16 & 0xFF, c >> 8 & 0xFF, c & 0xFF, (int) ((c >>> 24) * Mth.clamp(alpha, 0f, 1f))).endVertex();
    }

    /** One strand of a living iris between two points given by angle and radius, thick in the middle, bending a little on its way. */
    public record Strand(float a0, float r0, float a1, float r1, float width, int from, int to) {}

    /** Many strands at once (each is a curve of {@code steps} pieces). */
    public static void strands(GuiGraphics g, float cx, float cy, Iterable<Strand> all, float alpha) {
        begin(g);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        Matrix4f m = g.pose().last().pose();
        b.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        int steps = 8;
        for (Strand s : all) {
            float px = 0, py = 0, pw = 0;
            int pc = s.from();
            for (int i = 0; i <= steps; i++) {
                float f = i / (float) steps, ease = f * f * (3 - 2 * f);
                float a = Mth.lerp(ease, s.a0(), s.a1()), r = Mth.lerp(f, s.r0(), s.r1());
                float x = cx + Mth.cos(a) * r, y = cy + Mth.sin(a) * r, w = s.width() * (0.45f + 0.55f * Mth.sin(f * Mth.PI));
                int c = Theme.mix(s.from(), s.to(), f);
                if (i > 0) {
                    float dx = x - px, dy = y - py, len = Math.max(0.001f, Mth.sqrt(dx * dx + dy * dy));
                    float nx = -dy / len, ny = dx / len;
                    point(b, m, px + nx * pw, py + ny * pw, pc, alpha);
                    point(b, m, px - nx * pw, py - ny * pw, pc, alpha);
                    point(b, m, x - nx * w, y - ny * w, c, alpha);
                    point(b, m, px + nx * pw, py + ny * pw, pc, alpha);
                    point(b, m, x - nx * w, y - ny * w, c, alpha);
                    point(b, m, x + nx * w, y + ny * w, c, alpha);
                }
                px = x;
                py = y;
                pw = w;
                pc = c;
            }
        }
        BufferUploader.drawWithShader(b.end());
        end();
    }

    /** A dark plate behind text, a thin line of {@code edge} above and below it. */
    public static void plate(GuiGraphics g, int x, int y, int w, int h, int edge, float alpha) {
        int dark = Theme.alpha(0xFF08040A, 0.86f * alpha), line = Theme.alpha(edge, 0.8f * alpha);
        g.fill(x + 1, y, x + w - 1, y + h, dark);
        g.fill(x, y + 1, x + 1, y + h - 1, dark);
        g.fill(x + w - 1, y + 1, x + w, y + h - 1, dark);
        g.fill(x + 4, y, x + w - 4, y + 1, line);
        g.fill(x + 4, y + h - 1, x + w - 4, y + h, line);
    }
}
