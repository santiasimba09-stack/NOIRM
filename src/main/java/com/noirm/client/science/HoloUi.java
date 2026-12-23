package com.noirm.client.science;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/**
 * The science screens' hologram kit: translucent deep-blue panels with bright corner brackets, scanlines and a sweep,
 * glowing lines and polygons (for the radar chart and the helix), bars with a moving sheen, chips, and text that
 * decodes from random glyphs as it appears.
 */
public final class HoloUi {
    public static final int CYAN = 0xFF4FE8FF;
    public static final int CYAN_DIM = 0xFF1F84B0;
    public static final int CYAN_FAINT = 0x661F84B0;
    public static final int WHITE = 0xFFE6FFFF;
    public static final int DEEP = 0xC8051424;
    public static final int DEEPER = 0xE0030B14;
    public static final int PINK = 0xFFFF5A9A;
    public static final int GOLD = 0xFFFFD86A;
    public static final int GREEN = 0xFF6AFFB0;
    public static final int AMBER = 0xFFFFAA4A;
    private static final String GLYPHS = "0123456789ABCDEF#%$&@<>/\\=+*:;";

    private HoloUi() {}

    /** Smooth 0→1 over {@code length} ticks starting at {@code start} (an ease-out). */
    public static float ease(float t, float start, float length) {
        float x = Mth.clamp((t - start) / length, 0f, 1f);
        return 1f - (1f - x) * (1f - x) * (1f - x);
    }

    public static int alpha(int argb, float a) {
        int base = argb >>> 24;
        return ((int) (base * Mth.clamp(a, 0f, 1f)) << 24) | (argb & 0xFFFFFF);
    }

    /** A panel: dark glass, a hairline frame, bright corner brackets, scanlines, a sweep line moving down. */
    public static void panel(GuiGraphics g, int x, int y, int w, int h, float time, float open) {
        if (open <= 0f) {
            return;
        }
        // Opens from its middle: first wide, then tall.
        float ow = ease(open, 0f, 0.5f), oh = ease(open, 0.3f, 0.7f);
        int cw = Math.max(2, (int) (w * ow)), ch = Math.max(2, (int) (h * Math.max(0.04f, oh)));
        int cx = x + (w - cw) / 2, cy = y + (h - ch) / 2;
        g.fill(cx, cy, cx + cw, cy + ch, DEEP);
        for (int sy = cy; sy < cy + ch; sy += 3) {
            g.fill(cx, sy, cx + cw, sy + 1, 0x14000000);
        }
        // faint grid
        for (int gx = cx + 12; gx < cx + cw; gx += 12) {
            g.fill(gx, cy, gx + 1, cy + ch, 0x0A4FE8FF);
        }
        int sweep = cy + (int) ((time * 1.6f) % Math.max(1, ch));
        g.fillGradient(cx, Math.max(cy, sweep - 10), cx + cw, sweep, 0x004FE8FF, 0x224FE8FF);
        g.fill(cx, sweep, cx + cw, Math.min(cy + ch, sweep + 1), 0x554FE8FF);
        frame(g, cx, cy, cw, ch, CYAN_DIM);
        brackets(g, cx, cy, cw, ch, CYAN, 6);
    }

    public static void frame(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x, y, x + w, y + 1, alpha(color, 0.6f));
        g.fill(x, y + h - 1, x + w, y + h, alpha(color, 0.6f));
        g.fill(x, y, x + 1, y + h, alpha(color, 0.6f));
        g.fill(x + w - 1, y, x + w, y + h, alpha(color, 0.6f));
    }

    public static void brackets(GuiGraphics g, int x, int y, int w, int h, int color, int len) {
        g.fill(x - 1, y - 1, x + len, y + 1, color);
        g.fill(x - 1, y - 1, x + 1, y + len, color);
        g.fill(x + w - len, y - 1, x + w + 1, y + 1, color);
        g.fill(x + w - 1, y - 1, x + w + 1, y + len, color);
        g.fill(x - 1, y + h - 1, x + len, y + h + 1, color);
        g.fill(x - 1, y + h - len, x + 1, y + h + 1, color);
        g.fill(x + w - len, y + h - 1, x + w + 1, y + h + 1, color);
        g.fill(x + w - 1, y + h - len, x + w + 1, y + h + 1, color);
    }

    /** A bar with a dark track, a glowing fill and a sheen running along it. */
    public static void bar(GuiGraphics g, int x, int y, int w, int h, float fill, int color, float time) {
        g.fill(x, y, x + w, y + h, 0x80020810);
        int fw = (int) (w * Mth.clamp(fill, 0f, 1f));
        if (fw > 0) {
            g.fill(x, y, x + fw, y + h, alpha(color, 0.75f));
            g.fill(x, y, x + fw, y + 1, alpha(0xFFFFFFFF, 0.35f));
            int sheen = x + (int) ((time * 2.5f) % (w + 30)) - 15;
            int s0 = Math.max(x, sheen), s1 = Math.min(x + fw, sheen + 8);
            if (s1 > s0) {
                g.fill(s0, y, s1, y + h, 0x50FFFFFF);
            }
        }
        g.fill(x, y + h, x + w, y + h + 1, alpha(color, 0.25f));
    }

    /** A small labelled chip (a cap state, a tag). Returns its width. */
    public static int chip(GuiGraphics g, Font font, Component text, int x, int y, int color) {
        int w = font.width(text) + 6;
        g.fill(x, y, x + w, y + 10, alpha(color, 0.18f));
        frame(g, x, y, w, 10, color);
        g.drawString(font, text, x + 3, y + 1, color, false);
        return w;
    }

    /** {@code text} with its last characters still scrambled, by {@code progress} (0 → all scrambled, 1 → plain). */
    public static String decode(String text, float progress, long seed) {
        if (progress >= 1f) {
            return text;
        }
        int shown = (int) (text.length() * Mth.clamp(progress, 0f, 1f));
        StringBuilder sb = new StringBuilder(text.length());
        sb.append(text, 0, shown);
        long h = seed * 31 + (long) (progress * 40);
        for (int i = shown; i < text.length(); i++) {
            char c = text.charAt(i);
            if (c == ' ') {
                sb.append(' ');
                continue;
            }
            h = h * 6364136223846793005L + 1442695040888963407L;
            sb.append(GLYPHS.charAt((int) ((h >>> 33) % GLYPHS.length())));
        }
        return sb.toString();
    }

    /** Text with a soft glow (drawn twice, offset, in a dim colour) then the text. */
    public static void glowText(GuiGraphics g, Font font, String text, int x, int y, int color) {
        int glow = alpha(color, 0.25f);
        g.drawString(font, text, x + 1, y, glow, false);
        g.drawString(font, text, x - 1, y, glow, false);
        g.drawString(font, text, x, y + 1, glow, false);
        g.drawString(font, text, x, y, color, false);
    }

    /** Big text (scaled), centred on {@code cx}. */
    public static void bigText(GuiGraphics g, Font font, String text, float cx, float cy, float scale, int color) {
        g.pose().pushPose();
        g.pose().translate(cx, cy, 0);
        g.pose().scale(scale, scale, 1f);
        glowText(g, font, text, -font.width(text) / 2, -4, color);
        g.pose().popPose();
    }

    // ---------------------------------------------------------------- lines and shapes (screen space)

    private static BufferBuilder begin(VertexFormat.Mode mode) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull(); // arcs and fans run clockwise: with culling on they'd be invisible
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(mode, DefaultVertexFormat.POSITION_COLOR);
        return b;
    }

    private static void end(BufferBuilder b) {
        BufferUploader.drawWithShader(b.end());
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
    }

    /** A line {@code width} pixels thick. */
    public static void line(GuiGraphics g, float x0, float y0, float x1, float y1, float width, int argb) {
        Matrix4f m = g.pose().last().pose();
        float dx = x1 - x0, dy = y1 - y0, len = Mth.sqrt(dx * dx + dy * dy);
        if (len < 0.001f) {
            return;
        }
        float nx = -dy / len * width / 2, ny = dx / len * width / 2;
        int a = argb >>> 24, r = argb >> 16 & 0xFF, gr = argb >> 8 & 0xFF, bl = argb & 0xFF;
        BufferBuilder b = begin(VertexFormat.Mode.QUADS);
        b.vertex(m, x0 + nx, y0 + ny, 0).color(r, gr, bl, a).endVertex();
        b.vertex(m, x1 + nx, y1 + ny, 0).color(r, gr, bl, a).endVertex();
        b.vertex(m, x1 - nx, y1 - ny, 0).color(r, gr, bl, a).endVertex();
        b.vertex(m, x0 - nx, y0 - ny, 0).color(r, gr, bl, a).endVertex();
        end(b);
    }

    /** A glowing line: a wide faint stroke under a thin bright one. */
    public static void glowLine(GuiGraphics g, float x0, float y0, float x1, float y1, int argb) {
        line(g, x0, y0, x1, y1, 3f, alpha(argb, 0.25f));
        line(g, x0, y0, x1, y1, 1f, argb);
    }

    /** A filled polygon around {@code (cx, cy)} (a fan): {@code xs}/{@code ys} its points in order. */
    public static void fan(GuiGraphics g, float cx, float cy, float[] xs, float[] ys, int centre, int edge) {
        Matrix4f m = g.pose().last().pose();
        BufferBuilder b = begin(VertexFormat.Mode.TRIANGLE_FAN);
        b.vertex(m, cx, cy, 0).color(centre >> 16 & 0xFF, centre >> 8 & 0xFF, centre & 0xFF, centre >>> 24).endVertex();
        for (int i = 0; i <= xs.length; i++) {
            int k = i % xs.length;
            b.vertex(m, xs[k], ys[k], 0).color(edge >> 16 & 0xFF, edge >> 8 & 0xFF, edge & 0xFF, edge >>> 24).endVertex();
        }
        end(b);
    }

    /** A small diamond (a vertex marker, a copy left). */
    public static void diamond(GuiGraphics g, float x, float y, float r, int argb) {
        fan(g, x, y, new float[]{x, x + r, x, x - r}, new float[]{y - r, y, y + r, y}, argb, argb);
    }

    /** A dot of light: a soft disc. */
    public static void dot(GuiGraphics g, float x, float y, float r, int argb) {
        int n = 10;
        float[] xs = new float[n], ys = new float[n];
        for (int i = 0; i < n; i++) {
            float a = i * Mth.TWO_PI / n;
            xs[i] = x + Mth.cos(a) * r;
            ys[i] = y + Mth.sin(a) * r;
        }
        fan(g, x, y, xs, ys, argb, alpha(argb, 0f));
    }

    /** A ring (an arc from {@code a0} to {@code a1} radians, clockwise from the right), {@code width} thick. */
    public static void arc(GuiGraphics g, float cx, float cy, float r, float a0, float a1, float width, int argb) {
        Matrix4f m = g.pose().last().pose();
        int segs = Math.max(4, (int) (Math.abs(a1 - a0) * r / 3));
        int a = argb >>> 24, rr = argb >> 16 & 0xFF, gg = argb >> 8 & 0xFF, bb = argb & 0xFF;
        BufferBuilder b = begin(VertexFormat.Mode.QUADS);
        for (int i = 0; i < segs; i++) {
            float t0 = a0 + (a1 - a0) * i / segs, t1 = a0 + (a1 - a0) * (i + 1) / segs;
            float c0 = Mth.cos(t0), s0 = Mth.sin(t0), c1 = Mth.cos(t1), s1 = Mth.sin(t1);
            b.vertex(m, cx + c0 * (r - width / 2), cy + s0 * (r - width / 2), 0).color(rr, gg, bb, a).endVertex();
            b.vertex(m, cx + c0 * (r + width / 2), cy + s0 * (r + width / 2), 0).color(rr, gg, bb, a).endVertex();
            b.vertex(m, cx + c1 * (r + width / 2), cy + s1 * (r + width / 2), 0).color(rr, gg, bb, a).endVertex();
            b.vertex(m, cx + c1 * (r - width / 2), cy + s1 * (r - width / 2), 0).color(rr, gg, bb, a).endVertex();
        }
        end(b);
    }

    /** Thin scanlines and a vignette over the whole screen (the sim HUD's frame). */
    public static void screenFrame(GuiGraphics g, int width, int height, float time, float strength) {
        int a = (int) (40 * strength);
        if (a <= 0) {
            return;
        }
        int edge = Math.max(30, width / 10);
        int c = (a << 24) | 0x0A3A5A;
        g.fillGradient(0, 0, width, edge, c, 0);
        g.fillGradient(0, height - edge, width, height, 0, c);
        int len = 18;
        int col = alpha(CYAN, 0.5f * strength);
        brackets(g, 8, 8, width - 16, height - 16, col, len);
    }
}
