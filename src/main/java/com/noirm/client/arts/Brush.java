package com.noirm.client.arts;

import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.client.ui.Anim;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

/** Round strokes of a brush on the screen: thick and thin, drawn anew twelve times a second like the jutsu. */
final class Brush {
    private Brush() {}

    static void ring(GuiGraphics g, float x, float y, float r, float thick, int color, float alpha, int seed) {
        arc(g, x, y, r, thick, 0, Mth.TWO_PI, color, alpha, seed);
    }

    static void arc(GuiGraphics g, float x, float y, float r, float thick, float from, float to, int color, float alpha, int seed) {
        int n = Math.max(3, Math.round(Math.abs(to - from) * (6 + r * 0.16f)));
        int frame = (int) (Anim.now() / 83) % 97 + seed * 13;
        boolean round = Math.abs(to - from) > 6.2f;
        VertexConsumer b = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f m = g.pose().last().pose();
        int a = Math.round(Mth.clamp(alpha, 0, 1) * (color >>> 24)) << 24 | color & 0xFFFFFF;
        for (int i = 0; i < n; i++) {
            point(b, m, x, y, r, thick, from, to, i, n, a, frame, round, false);
            point(b, m, x, y, r, thick, from, to, i + 1, n, a, frame, round, true);
        }
        g.flush();
    }

    private static void point(VertexConsumer b, Matrix4f m, float x, float y, float r, float thick, float from, float to, int i, int n, int color, int frame, boolean round, boolean back) {
        float k = i / (float) n, a = from + (to - from) * k;
        int s = round ? i % n : i;
        float rough = 0.72f + 0.45f * hash(s * 3 + frame), swing = (hash(s + frame * 7) - 0.5f) * 0.8f;
        float t = thick * rough * (round ? 0.75f + 0.35f * Mth.sin(a + 0.6f) : 1);
        float in = r - t / 2 + swing, out = r + t / 2 + swing;
        float c = Mth.cos(a), d = Mth.sin(a);
        if (back) {
            b.vertex(m, x + c * in, y + d * in, 0).color(color).endVertex();
            b.vertex(m, x + c * out, y + d * out, 0).color(color).endVertex();
        } else {
            b.vertex(m, x + c * out, y + d * out, 0).color(color).endVertex();
            b.vertex(m, x + c * in, y + d * in, 0).color(color).endVertex();
        }
    }

    static void dot(GuiGraphics g, float x, float y, float r, int color) {
        VertexConsumer b = g.bufferSource().getBuffer(RenderType.gui());
        Matrix4f m = g.pose().last().pose();
        for (int i = 0; i < 6; i++) { // a fan out of quads, two sides at a time
            for (int j : new int[]{0, 3, 2, 1}) {
                float a = (i * 2 + j) * Mth.TWO_PI / 12;
                boolean heart = j == 3;
                b.vertex(m, heart ? x : x + Mth.cos(a) * r, heart ? y : y + Mth.sin(a) * r, 0).color(color).endVertex();
            }
        }
        g.flush();
    }

    private static float hash(int i) {
        int h = i * 374761393 + 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65535f;
    }
}
