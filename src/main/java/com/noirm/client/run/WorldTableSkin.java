package com.noirm.client.run;

import com.mojang.blaze3d.systems.RenderSystem;
import com.noirm.Noirm;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * Draws the world table's pieces (docs/WAVE_UNIQUE_RUNS.md): the desk, the folding parchment map, hanko seals, wax
 * seals, wooden tokens, tally marks and the props, all from {@code textures/gui/world_table/} (made by
 * {@code tools/uigen/gen_world_table.py}; the atlas layout is in its docstring).
 */
public final class WorldTableSkin {
    public static final ResourceLocation ATLAS = Noirm.id("textures/gui/world_table/atlas.png");
    public static final ResourceLocation DESK = Noirm.id("textures/gui/world_table/desk.png");
    public static final ResourceLocation MAP = Noirm.id("textures/gui/world_table/map.png");
    public static final ResourceLocation LIGHT = Noirm.id("textures/gui/world_table/light.png");
    public static final ResourceLocation VIGNETTE = Noirm.id("textures/gui/world_table/vignette.png");

    /** Ink on parchment. */
    public static final int INK = 0xFF2A1D12;
    public static final int INK_DIM = 0xFF5C4630;
    public static final int INK_FAINT = 0xFF8A7458;
    public static final int SEAL_RED = 0xFFB0281E;
    public static final int GOLD_INK = 0xFF9A6A12;
    public static final int PAPER = 0xFFEFE3C6;
    /** Tier colours that read on paper (Civilian … Sage). */
    public static final int[] TIER_INK = {0xFF6B6258, 0xFF3F7A2E, 0xFF2C5D8F, 0xFF6A3E9C, 0xFFA8701A, 0xFFB0281E};

    private WorldTableSkin() {}

    private static void blit(GuiGraphics g, int x, int y, int u, int v, int w, int h) {
        if (w > 0 && h > 0) {
            g.blit(ATLAS, x, y, u, v, w, h, 256, 256);
        }
    }

    static void tint(GuiGraphics g, int argb, float alpha) {
        RenderSystem.enableBlend();
        float a = ((argb >>> 24) & 0xFF) / 255f;
        g.setColor(((argb >> 16) & 0xFF) / 255f, ((argb >> 8) & 0xFF) / 255f, (argb & 0xFF) / 255f, (a == 0 ? 1f : a) * alpha);
    }

    static void untint(GuiGraphics g) {
        g.setColor(1f, 1f, 1f, 1f);
    }

    /** The desk, tiled over the whole screen. */
    public static void desk(GuiGraphics g, int w, int h) {
        for (int x = 0; x < w; x += 128) {
            for (int y = 0; y < h; y += 128) {
                g.blit(DESK, x, y, 0, 0, Math.min(128, w - x), Math.min(128, h - y), 128, 128);
            }
        }
    }

    /** A stretched soft light or shadow texture. */
    public static void stretched(GuiGraphics g, ResourceLocation tex, int x, int y, int w, int h, int argb, float alpha) {
        RenderSystem.enableBlend();
        tint(g, argb, alpha);
        g.blit(tex, x, y, w, h, 0, 0, 128, 128, 128, 128);
        untint(g);
    }

    /** The parchment sheet: nine-slice, border 16, edges and middle tiled. */
    public static void parchment(GuiGraphics g, int x, int y, int w, int h) {
        RenderSystem.enableBlend();
        int b = Math.min(16, Math.min(w / 2, h / 2));
        int u = 0, v = 0, uw = 96, vh = 96;
        int cw = uw - 32, ch = vh - 32;
        int mw = w - 2 * b, mh = h - 2 * b;
        blit(g, x, y, u, v, b, b);
        blit(g, x + w - b, y, u + uw - b, v, b, b);
        blit(g, x, y + h - b, u, v + vh - b, b, b);
        blit(g, x + w - b, y + h - b, u + uw - b, v + vh - b, b, b);
        for (int dx = 0; dx < mw; dx += cw) {
            int sw = Math.min(cw, mw - dx);
            blit(g, x + b + dx, y, u + 16, v, sw, b);
            blit(g, x + b + dx, y + h - b, u + 16, v + vh - b, sw, b);
            for (int dy = 0; dy < mh; dy += ch) {
                blit(g, x + b + dx, y + b + dy, u + 16, v + 16, sw, Math.min(ch, mh - dy));
            }
        }
        for (int dy = 0; dy < mh; dy += ch) {
            int sh = Math.min(ch, mh - dy);
            blit(g, x, y + b + dy, u, v + 16, b, sh);
            blit(g, x + w - b, y + b + dy, u + uw - b, v + 16, b, sh);
        }
    }

    /** The folds of the map: soft creases where it was folded in three across and two down. */
    public static void folds(GuiGraphics g, int x, int y, int w, int h, float alpha) {
        int a = Math.round(34 * alpha);
        int light = Math.round(40 * alpha);
        for (int i = 1; i < 3; i++) {
            int fx = x + w * i / 3;
            g.fill(fx, y + 6, fx + 1, y + h - 6, a << 24 | 0x2A1D12);
            g.fill(fx + 1, y + 6, fx + 2, y + h - 6, light << 24 | 0xFFF6DC);
        }
        int fy = y + h / 2;
        g.fill(x + 6, fy, x + w - 6, fy + 1, a << 24 | 0x2A1D12);
        g.fill(x + 6, fy + 1, x + w - 6, fy + 2, light << 24 | 0xFFF6DC);
    }

    /** The ink map, scaled to fit {@code w} (keeps its 256:176 shape); returns its height. */
    public static int map(GuiGraphics g, int x, int y, int w, float alpha) {
        int h = w * 176 / 256;
        RenderSystem.enableBlend();
        g.setColor(1f, 1f, 1f, alpha);
        g.blit(MAP, x, y, w, h, 0, 0, 256, 176, 256, 176);
        untint(g);
        return h;
    }

    /** A hanko seal ({@code size} px): stamped (a solid disc, the glyph in paper) or just its carved ring. */
    public static void hanko(GuiGraphics g, Font font, int x, int y, int size, String glyph, boolean stamped, int colour, float alpha) {
        tint(g, colour, alpha);
        g.blit(ATLAS, x, y, size, size, stamped ? 128 : 96, 0, 32, 32, 256, 256);
        untint(g);
        if (glyph != null && !glyph.isEmpty()) {
            int tw = font.width(glyph);
            int c = stamped ? PAPER : colour;
            float scale = size >= 26 ? 2f : 1f;
            g.pose().pushPose();
            g.pose().translate(x + size / 2f - tw * scale / 2f, y + size / 2f - 4 * scale, 0);
            g.pose().scale(scale, scale, 1f);
            g.drawString(font, glyph, 0, 0, Math.round(alpha * 255) << 24 | c & 0xFFFFFF, false);
            g.pose().popPose();
        }
    }

    /** A wax seal: lit red (on) or dull and cracked (off). 24×24, drawn at {@code size}. */
    public static void wax(GuiGraphics g, int x, int y, int size, boolean on) {
        RenderSystem.enableBlend();
        g.blit(ATLAS, x, y, size, size, on ? 160 : 184, 0, 24, 24, 256, 256);
    }

    /** A wooden tag button: 0 normal, 1 hover, 2 chosen (red lacquer); {@code dim} greys it (disabled). */
    public static void token(GuiGraphics g, int x, int y, int w, int h, int state, boolean dim) {
        RenderSystem.enableBlend();
        if (dim) {
            g.setColor(0.6f, 0.6f, 0.6f, 0.75f);
        }
        int v = state == 2 ? 32 : state == 1 ? 16 : 0;
        int b = 4;
        int cw = 48 - 2 * b;
        blit(g, x, y, 208, v, b, h / 2);
        blit(g, x, y + h / 2, 208, v + 16 - (h - h / 2), b, h - h / 2);
        for (int dx = b; dx < w - b; dx += cw) {
            int sw = Math.min(cw, w - b - dx);
            blit(g, x + dx, y, 208 + b, v, sw, h / 2);
            blit(g, x + dx, y + h / 2, 208 + b, v + 16 - (h - h / 2), sw, h - h / 2);
        }
        blit(g, x + w - b, y, 256 - b, v, b, h / 2);
        blit(g, x + w - b, y + h / 2, 256 - b, v + 16 - (h - h / 2), b, h - h / 2);
        untint(g);
    }

    /** The brush line (under an active tab, a chosen row), tinted. */
    public static void brushLine(GuiGraphics g, int x, int y, int w, int h, int colour, float alpha) {
        tint(g, colour, alpha);
        g.blit(ATLAS, x, y, w, h, 96, 32, 96, 10, 256, 256);
        untint(g);
    }

    /** {@code n} tally marks: four strokes and a slash through each five. Returns the width used. */
    public static int tallies(GuiGraphics g, int x, int y, int n, int colour, int maxWidth) {
        int cx = x;
        tint(g, colour, 1f);
        for (int i = 0; i < n; i++) {
            int inGroup = i % 5;
            if (inGroup == 4) {
                // the slash across the four
                g.pose().pushPose();
                g.pose().translate(cx - 11, y + 10, 0);
                g.pose().mulPose(com.mojang.math.Axis.ZP.rotationDegrees(-62f));
                g.blit(ATLAS, 0, 0, 96, 44, 6, 14, 256, 256);
                g.pose().popPose();
                cx += 4;
            } else {
                if (cx + 4 > x + maxWidth) {
                    break;
                }
                g.blit(ATLAS, cx, y, 96, 44, 6, 12, 256, 256);
                cx += 3;
            }
        }
        untint(g);
        return cx - x;
    }

    /** A brass tack (map corners). */
    public static void tack(GuiGraphics g, int x, int y) {
        RenderSystem.enableBlend();
        blit(g, x, y, 120, 44, 16, 16);
    }

    /** A red map pin. */
    public static void pin(GuiGraphics g, int x, int y) {
        RenderSystem.enableBlend();
        blit(g, x, y, 104, 44, 12, 12);
    }

    public static void kunai(GuiGraphics g, int x, int y) {
        RenderSystem.enableBlend();
        blit(g, x, y, 0, 96, 64, 16);
    }

    public static void brush(GuiGraphics g, int x, int y) {
        RenderSystem.enableBlend();
        blit(g, x, y, 64, 96, 80, 12);
    }

    public static void inkstone(GuiGraphics g, int x, int y) {
        RenderSystem.enableBlend();
        blit(g, x, y, 144, 96, 40, 40);
    }

    public static void scrolls(GuiGraphics g, int x, int y) {
        RenderSystem.enableBlend();
        blit(g, x, y, 184, 96, 64, 32);
    }

    public static void candle(GuiGraphics g, int x, int y, float flicker) {
        RenderSystem.enableBlend();
        blit(g, x, y, 0, 136, 16, 40);
        // the flame: additive-looking, swaying a little
        g.pose().pushPose();
        g.pose().translate(x + 8, y + 4, 0);
        g.pose().scale(1f + flicker * 0.08f, 1f + flicker * 0.15f, 1f);
        g.setColor(1f, 1f, 1f, 0.85f + flicker * 0.15f);
        g.blit(ATLAS, -6, -15, 16, 136, 12, 16, 256, 256);
        untint(g);
        g.pose().popPose();
    }

    public static void compass(GuiGraphics g, int x, int y, int size, float alpha) {
        RenderSystem.enableBlend();
        g.setColor(1f, 1f, 1f, alpha);
        g.blit(ATLAS, x, y, size, size, 48, 136, 48, 48, 256, 256);
        untint(g);
    }

    public static void inkStain(GuiGraphics g, int x, int y, int size, float alpha) {
        RenderSystem.enableBlend();
        g.setColor(1f, 1f, 1f, alpha);
        g.blit(ATLAS, x, y, size, size, 96, 136, 64, 64, 256, 256);
        untint(g);
    }

    /** Ink text, no shadow. */
    public static void ink(GuiGraphics g, Font font, Component text, int x, int y, int colour) {
        g.drawString(font, text, x, y, colour, false);
    }

    public static void ink(GuiGraphics g, Font font, String text, int x, int y, int colour) {
        g.drawString(font, text, x, y, colour, false);
    }
}
