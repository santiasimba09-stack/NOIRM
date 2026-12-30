package com.noirm.client.creator;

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

/**
 * Your chakra round your own figure on the creator's page about it: every texture moves its own way. Smooth ones flow, warm ones lick
 * and throw embers, cold ones sink and snow, electric ones crack, jagged ones stand up in splinters, heavy ones lie at your feet and lift stones.
 */
final class Wisps {
    /** The colour of chakra when the blood names none. */
    static final int PLAIN = 0x5AB4FF;

    private float time;
    private float shown;
    private String texture = "";
    private int colour = PLAIN;
    private Matrix4f at;
    private BufferBuilder out;

    /** @param want what to show, "" for one that has no shape yet, null for nothing */
    void live(String want, int rgb, float dt) {
        time += dt / 60f;
        boolean same = want != null && want.equals(texture);
        shown = Mth.clamp(shown + (same ? 0.05f : -0.09f) * dt, 0f, 1f);
        if (shown <= 0f && want != null) {
            texture = want;
        }
        colour = rgb == 0 ? PLAIN : rgb;
    }

    /** @param block GUI pixels to a block of the figure; {@code front}: the part before it */
    void draw(GuiGraphics g, float cx, float floor, float block, boolean front) {
        if (shown <= 0f) {
            return;
        }
        g.flush();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        g.pose().pushPose();
        g.pose().translate(cx, floor, front ? 200f : 0f);
        g.pose().scale(block, -block, 1f); // from here on in blocks, up is up
        at = g.pose().last().pose();
        out = Tesselator.getInstance().getBuilder();
        float a = shown * shown * (3f - 2f * shown) * (front ? 0.5f : 1f);
        if (!front) { // the evening goes dark round it
            out.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
            glow(0f, 0.95f, 2.6f, 2.3f, 0x0A0610, 0.86f * a);
            BufferUploader.drawWithShader(out.end());
        }
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        out.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        if (!front) {
            glow(0f, 0.95f, 0.85f, 1.35f, colour, 0.30f * a);
        }
        switch (texture) {
            case "warm" -> warm(a, front);
            case "cold" -> cold(a, front);
            case "electric" -> electric(a, front);
            case "jagged" -> jagged(a, front);
            case "heavy" -> heavy(a, front);
            default -> smooth(a, front);
        }
        BufferUploader.drawWithShader(out.end());
        g.pose().popPose();
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    // ------------------------------------------------------------ the textures

    /** Long ribbons that rise and close over the head. */
    private void smooth(float a, boolean front) {
        int n = front ? 4 : 11;
        for (int i = 0; i < n; i++) {
            float r = rand(i + (front ? 40 : 0), 1);
            float life = frac(time * (0.16f + 0.07f * r) + rand(i, 2));
            float side = i % 2 == 0 ? 1f : -1f;
            float from = side * (0.18f + 0.34f * rand(i, 3));
            float[] px = new float[13];
            float[] py = new float[13];
            float[] pw = new float[13];
            for (int j = 0; j < 13; j++) {
                float t = j / 12f;
                float h = life * 1.7f - 0.35f + t * 0.95f;
                py[j] = h;
                px[j] = from * (1f + 0.55f * Mth.sin(Mth.clamp(h / 2f, 0f, 1f) * Mth.PI)) * (1f - 0.55f * Mth.clamp((h - 1.5f) / 0.9f, 0f, 1f))
                        + 0.07f * Mth.sin(h * 3.4f + time * 2.1f + i * 1.7f);
                pw[j] = (0.05f + 0.05f * r) * Mth.sin(t * Mth.PI);
            }
            ribbon(px, py, pw, colour, 0.75f * a * Mth.sin(life * Mth.PI));
        }
    }

    /** Tongues of flame off the shoulders and arms, and embers. */
    private void warm(float a, boolean front) {
        int n = front ? 6 : 24;
        int hot = mix(colour, 0xFFC060, 0.35f);
        for (int i = 0; i < n; i++) {
            float life = frac(time * (0.75f + 0.4f * rand(i, 1)) + rand(i, 2));
            float base = (front ? 0.1f : 0.0f) + 1.75f * rand(i, 3);
            float side = (rand(i, 4) - 0.5f) * 2f;
            float x0 = side * (base < 0.75f ? 0.26f : base < 1.45f ? 0.46f : 0.25f);
            float tall = (0.34f + 0.36f * rand(i, 5)) * (0.6f + 0.4f * Mth.sin(life * Mth.PI));
            float[] px = new float[8];
            float[] py = new float[8];
            float[] pw = new float[8];
            for (int j = 0; j < 8; j++) {
                float t = j / 7f;
                py[j] = base + life * 0.35f + t * tall;
                px[j] = x0 * (1f + 0.16f * t) + 0.08f * t * Mth.sin(time * 9f + i * 2.1f + t * 4f);
                pw[j] = 0.13f * (1f - t) * (0.35f + 0.65f * Math.min(1f, t * 5f));
            }
            ribbon(px, py, pw, i % 3 == 0 ? hot : colour, 0.8f * a * Mth.sin(life * Mth.PI));
        }
        for (int i = 0; i < (front ? 8 : 18); i++) {
            float life = frac(time * (0.28f + 0.2f * rand(i, 6)) + rand(i, 7));
            float x = (rand(i, 8) - 0.5f) * 1.5f + 0.12f * Mth.sin(time * 3f + i);
            dot(x, 0.2f + life * 2.3f, 0.018f + 0.014f * rand(i, 9), hot, a * (1f - life) * (0.6f + 0.4f * Mth.sin(time * 21f + i * 3f)));
        }
    }

    /** Breath that sinks, and crystals that turn as they fall. */
    private void cold(float a, boolean front) {
        int pale = mix(colour, 0xFFFFFF, 0.4f);
        for (int i = 0; i < (front ? 5 : 14); i++) {
            float life = frac(time * (0.10f + 0.05f * rand(i, 1)) + rand(i, 2));
            float side = rand(i, 3) < 0.5f ? -1f : 1f;
            float x = side * (0.2f + 0.25f * rand(i, 4) + life * 0.75f);
            float y = Math.max(0.05f, 1.5f - life * 1.75f);
            glow(x, y, 0.26f + 0.3f * life, 0.13f + 0.08f * life, colour, 0.42f * a * Mth.sin(life * Mth.PI));
        }
        for (int i = 0; i < (front ? 7 : 16); i++) {
            float life = frac(time * (0.13f + 0.08f * rand(i, 5)) + rand(i, 6));
            float x = (rand(i, 7) - 0.5f) * 1.9f + 0.1f * Mth.sin(time * 1.3f + i);
            float y = 2.25f - life * 2.3f;
            float size = 0.035f + 0.035f * rand(i, 8);
            float turn = time * (0.6f + rand(i, 9)) + i;
            for (int k = 0; k < 3; k++) {
                float dx = Mth.cos(turn + k * Mth.PI / 3f) * size;
                float dy = Mth.sin(turn + k * Mth.PI / 3f) * size;
                line(x - dx, y - dy, x + dx, y + dy, size * 0.16f, pale, a * Mth.sin(life * Mth.PI));
            }
        }
    }

    /** Bolts that run over the body and are gone. */
    private void electric(float a, boolean front) {
        int white = mix(colour, 0xFFFFFF, 0.65f);
        for (int i = 0; i < (front ? 3 : 8); i++) {
            float beat = time * (5f + 3f * rand(i, 1)) + rand(i, 2) * 9f;
            int now = Mth.floor(beat);
            float age = beat - now;
            if (rand(now, i + 11) < 0.35f) {
                continue; // it is quiet for a moment
            }
            float side = rand(now, i + 12) < 0.5f ? -1f : 1f;
            float x = side * (0.12f + 0.4f * rand(now, i + 13));
            float y = 0.1f + 1.7f * rand(now, i + 14);
            float ex = side * (0.4f + 0.55f * rand(now, i + 15));
            float ey = y + (rand(now, i + 16) - 0.35f) * 1.3f;
            float b = a * (1f - age) * (1f - age);
            float lx = x, ly = y;
            for (int j = 1; j <= 7; j++) {
                float t = j / 7f;
                float off = j == 7 ? 0f : 0.17f;
                float nx = Mth.lerp(t, x, ex) + (rand(now * 7 + j, i + 17) - 0.5f) * off;
                float ny = Mth.lerp(t, y, ey) + (rand(now * 7 + j, i + 18) - 0.5f) * off;
                line(lx, ly, nx, ny, 0.055f, colour, 0.5f * b);
                line(lx, ly, nx, ny, 0.014f, white, b);
                if (j == 3 || j == 5) {
                    float fx = nx + (rand(now * 7 + j, i + 19) - 0.3f) * 0.3f * side;
                    float fy = ny + (rand(now * 7 + j, i + 20) - 0.5f) * 0.36f;
                    line(nx, ny, fx, fy, 0.01f, white, 0.7f * b);
                }
                lx = nx;
                ly = ny;
            }
        }
    }

    /** Splinters: they stand up out of you, shiver and break off. */
    private void jagged(float a, boolean front) {
        for (int i = 0; i < (front ? 7 : 30); i++) {
            float life = frac(time * (0.5f + 0.35f * rand(i, 1)) + rand(i, 2));
            float base = 1.85f * rand(i, 3);
            float side = rand(i, 4) < 0.5f ? -1f : 1f;
            float x0 = side * (base < 0.75f ? 0.17f : base < 1.45f ? 0.38f : 0.2f) * (front ? 0.7f : 1f);
            float lean = side * (0.35f + 0.5f * rand(i, 5));
            float tall = (0.26f + 0.42f * rand(i, 6)) * (life < 0.18f ? life / 0.18f : 1f);
            float up = life > 0.6f ? (life - 0.6f) * 0.9f : 0f; // broken off
            float shiver = 0.012f * (rand(Mth.floor(time * 24f), i) - 0.5f);
            float x = x0 + lean * up + shiver;
            float y = base + up;
            float dx = lean * tall, dy = tall;
            float len = Mth.sqrt(dx * dx + dy * dy);
            float nx = -dy / len * 0.045f, ny = dx / len * 0.045f;
            float b = 0.85f * a * (life > 0.6f ? 1f - (life - 0.6f) / 0.4f : 1f);
            int edge = mix(colour, 0xFFFFFF, 0.45f);
            tri(x + nx, y + ny, x + dx, y + dy, x + dx * 0.3f, y + dy * 0.3f, colour, b * 0.55f);
            tri(x - nx, y - ny, x + dx, y + dy, x + dx * 0.3f, y + dy * 0.3f, edge, b);
        }
    }

    /** It lies on the ground like water, presses, and small stones leave the floor. */
    private void heavy(float a, boolean front) {
        for (int i = 0; i < 4; i++) { // rings go out over the floor
            float life = frac(time * 0.32f + i / 4f);
            float r = 0.25f + 1.05f * life;
            float lx = 0f, ly = 0f;
            for (int j = 0; j <= 28; j++) {
                float t = Mth.PI * j / 28f + (front ? Mth.PI : 0f);
                float x = Mth.cos(t) * r;
                float y = 0.02f + Mth.sin(t) * r * 0.17f;
                if (j > 0) {
                    line(lx, ly, x, y, 0.03f, colour, 0.8f * a * (1f - life));
                }
                lx = x;
                ly = y;
            }
        }
        for (int i = 0; i < (front ? 6 : 12); i++) { // slow and thick, low down
            float t = time * 0.5f + i * 2.4f;
            float x = Mth.sin(t * 0.7f + i) * 0.75f;
            glow(x, 0.12f + 0.1f * Mth.sin(t), 0.4f, 0.17f, colour, 0.33f * a);
        }
        for (int i = 0; i < (front ? 5 : 11); i++) {
            float life = frac(time * (0.12f + 0.06f * rand(i, 1)) + rand(i, 2));
            float x = (rand(i, 3) - 0.5f) * 1.9f;
            float y = life * life * 1.25f;
            float s = 0.028f + 0.035f * rand(i, 4);
            float turn = time * 0.9f + i;
            float b = a * Math.min(1f, (1f - life) * 2.5f);
            float c = Mth.cos(turn) * s, d = Mth.sin(turn) * s;
            tri(x + c, y + d, x - d, y + c, x - c, y - d, mix(colour, 0xFFFFFF, 0.25f), b);
            tri(x + c, y + d, x - c, y - d, x + d, y - c, colour, b);
        }
        for (int i = 0; i < (front ? 2 : 6); i++) { // what does rise, barely does
            float x = (i - 2.5f) * 0.2f + (front ? 0.4f : 0f);
            float tall = 0.5f + 0.2f * Mth.sin(time * 1.1f + i * 1.9f);
            glow(x, tall * 0.5f, 0.16f, tall, colour, 0.35f * a);
        }
    }

    // ------------------------------------------------------------ shapes

    /** A band along a line, bright in the middle and gone at its edges. */
    private void ribbon(float[] x, float[] y, float[] w, int rgb, float a) {
        for (int i = 1; i < x.length; i++) {
            float dx = x[i] - x[i - 1], dy = y[i] - y[i - 1];
            float len = Math.max(1.0e-4f, Mth.sqrt(dx * dx + dy * dy));
            float nx = -dy / len, ny = dx / len;
            float t0 = (i - 1f) / (x.length - 1), t1 = i / (x.length - 1f);
            float a0 = a * Mth.sin(t0 * Mth.PI * 0.9f + 0.15f), a1 = a * Mth.sin(t1 * Mth.PI * 0.9f + 0.15f);
            for (int side = -1; side <= 1; side += 2) {
                float ox0 = x[i - 1] + nx * w[i - 1] * side, oy0 = y[i - 1] + ny * w[i - 1] * side;
                float ox1 = x[i] + nx * w[i] * side, oy1 = y[i] + ny * w[i] * side;
                point(x[i - 1], y[i - 1], rgb, a0);
                point(x[i], y[i], rgb, a1);
                point(ox0, oy0, rgb, 0f);
                point(ox0, oy0, rgb, 0f);
                point(x[i], y[i], rgb, a1);
                point(ox1, oy1, rgb, 0f);
            }
        }
    }

    private void line(float x0, float y0, float x1, float y1, float w, int rgb, float a) {
        float dx = x1 - x0, dy = y1 - y0;
        float len = Math.max(1.0e-4f, Mth.sqrt(dx * dx + dy * dy));
        float nx = -dy / len * w, ny = dx / len * w;
        for (int side = -1; side <= 1; side += 2) {
            point(x0, y0, rgb, a);
            point(x1, y1, rgb, a);
            point(x0 + nx * side, y0 + ny * side, rgb, 0f);
            point(x0 + nx * side, y0 + ny * side, rgb, 0f);
            point(x1, y1, rgb, a);
            point(x1 + nx * side, y1 + ny * side, rgb, 0f);
        }
    }

    private void glow(float x, float y, float rx, float ry, int rgb, float a) {
        for (int i = 0; i < 20; i++) {
            float t0 = Mth.TWO_PI * i / 20f, t1 = Mth.TWO_PI * (i + 1) / 20f;
            float cx0 = Mth.cos(t0), sy0 = Mth.sin(t0), cx1 = Mth.cos(t1), sy1 = Mth.sin(t1);
            float in = 0.45f; // a soft fall-off in two steps
            point(x, y, rgb, a);
            point(x + cx0 * rx * in, y + sy0 * ry * in, rgb, a * 0.42f);
            point(x + cx1 * rx * in, y + sy1 * ry * in, rgb, a * 0.42f);
            point(x + cx0 * rx * in, y + sy0 * ry * in, rgb, a * 0.42f);
            point(x + cx0 * rx, y + sy0 * ry, rgb, 0f);
            point(x + cx1 * rx * in, y + sy1 * ry * in, rgb, a * 0.42f);
            point(x + cx1 * rx * in, y + sy1 * ry * in, rgb, a * 0.42f);
            point(x + cx0 * rx, y + sy0 * ry, rgb, 0f);
            point(x + cx1 * rx, y + sy1 * ry, rgb, 0f);
        }
    }

    private void dot(float x, float y, float r, int rgb, float a) {
        tri(x - r, y, x, y + r, x + r, y, rgb, a);
        tri(x - r, y, x, y - r, x + r, y, rgb, a);
    }

    private void tri(float x0, float y0, float x1, float y1, float x2, float y2, int rgb, float a) {
        point(x0, y0, rgb, a);
        point(x1, y1, rgb, a);
        point(x2, y2, rgb, a);
    }

    private void point(float x, float y, int rgb, float a) {
        out.vertex(at, x, y, 0f).color(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, Mth.clamp(Math.round(a * 255f), 0, 255)).endVertex();
    }

    private static int mix(int a, int b, float t) {
        int r = Math.round(Mth.lerp(t, a >> 16 & 255, b >> 16 & 255));
        int g = Math.round(Mth.lerp(t, a >> 8 & 255, b >> 8 & 255));
        int l = Math.round(Mth.lerp(t, a & 255, b & 255));
        return r << 16 | g << 8 | l;
    }

    private static float frac(float v) {
        return v - Mth.floor(v);
    }

    /** The same number between 0 and 1 for the same pair, always. */
    private static float rand(int i, int salt) {
        int h = i * 374761393 + salt * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65536f;
    }
}
