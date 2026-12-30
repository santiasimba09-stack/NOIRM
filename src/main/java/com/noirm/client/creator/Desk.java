package com.noirm.client.creator;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.systems.RenderSystem;
import com.noirm.Noirm;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Map;

/**
 * The creator's furniture ({@code tools/uigen/gen_creator_ui.py}): paper, wooden tags, lacquer, icons. The pieces lie on one picture
 * at three pixels to a GUI pixel, {@code ui.json} says where. Ink on paper is drawn without a shadow, text on lacquer with one.
 */
final class Desk {
    static final int INK = 0xFF2A1A14;
    static final int INK_DIM = 0xFF6B4F38;
    static final int INK_FAINT = 0xFF8A6C49;
    static final int RED = 0xFFB0281E;
    static final int GOLD_INK = 0xFF94620E;
    static final int BONE = 0xFFF3E7CC;
    static final int BONE_DIM = 0xFFB9A68A;
    static final int GOLD = 0xFFF0C868;
    /** GUI pixel to picture pixel. */
    private static final int P = 3;

    private static final ResourceLocation SHEET = Noirm.id("textures/gui/creator/ui.png");
    private static final Map<String, int[]> PIECES = new HashMap<>();
    private static int size = 768;

    static {
        try (InputStream in = Desk.class.getResourceAsStream("/assets/noirm/textures/gui/creator/ui.json")) {
            JsonObject file = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            size = file.get("size").getAsInt();
            file.getAsJsonObject("pieces").entrySet().forEach(e -> {
                var a = e.getValue().getAsJsonArray();
                PIECES.put(e.getKey(), new int[] {a.get(0).getAsInt(), a.get(1).getAsInt(), a.get(2).getAsInt(), a.get(3).getAsInt()});
            });
        } catch (Exception e) {
            Noirm.LOGGER.error("Could not read the creator's furniture", e);
        }
    }

    private Desk() {}

    private static int[] piece(String name) {
        return PIECES.getOrDefault(name, new int[] {0, 0, 1, 1});
    }

    static void tint(GuiGraphics g, int argb) {
        RenderSystem.enableBlend();
        g.setColor((argb >> 16 & 255) / 255f, (argb >> 8 & 255) / 255f, (argb & 255) / 255f, (argb >>> 24) / 255f);
    }

    static void untint(GuiGraphics g) {
        g.setColor(1f, 1f, 1f, 1f);
    }

    static int alpha(int rgb, float a) {
        return Math.round(Math.max(0f, Math.min(1f, a)) * 255f) << 24 | rgb & 0xFFFFFF;
    }

    /** A piece, stretched to {@code w} x {@code h}, times a colour. */
    static void draw(GuiGraphics g, String name, int x, int y, int w, int h, int argb) {
        int[] p = piece(name);
        tint(g, argb);
        g.blit(SHEET, x, y, w, h, p[0], p[1], p[2], p[3], size, size);
        untint(g);
    }

    static void draw(GuiGraphics g, String name, int x, int y, int w, int h) {
        draw(g, name, x, y, w, h, 0xFFFFFFFF);
    }

    /** A piece whose corners keep their size. */
    static void nine(GuiGraphics g, String name, int x, int y, int w, int h, int corner, float a) {
        int[] p = piece(name);
        int c = Math.min(corner, Math.min(w, h) / 2);
        int q = corner * P;
        int[] xs = {x, x + c, x + w - c, x + w};
        int[] ys = {y, y + c, y + h - c, y + h};
        int[] us = {p[0], p[0] + q, p[0] + p[2] - q, p[0] + p[2]};
        int[] vs = {p[1], p[1] + q, p[1] + p[3] - q, p[1] + p[3]};
        tint(g, alpha(0xFFFFFF, a));
        for (int i = 0; i < 3; i++) {
            for (int j = 0; j < 3; j++) {
                if (xs[i + 1] > xs[i] && ys[j + 1] > ys[j]) {
                    g.blit(SHEET, xs[i], ys[j], xs[i + 1] - xs[i], ys[j + 1] - ys[j], us[i], vs[j], us[i + 1] - us[i], vs[j + 1] - vs[j], size, size);
                }
            }
        }
        untint(g);
    }

    /** A stroke of the brush under a word: its start and its frayed end keep their shape, only the middle is as long as needed. */
    static void stroke(GuiGraphics g, int x, int y, int w, int h, int argb) {
        int[] p = piece("brush");
        int end = Math.min(16, w / 2);
        int start = w - end;
        tint(g, argb);
        g.blit(SHEET, x, y, start, h, p[0], p[1], Math.min(p[2] - end * P, start * P), p[3], size, size);
        g.blit(SHEET, x + start, y, end, h, p[0] + p[2] - end * P, p[1], end * P, p[3], size, size);
        untint(g);
    }

    /** A piece laid side by side. */
    static void across(GuiGraphics g, String name, int x, int y, int w, int h) {
        int[] p = piece(name);
        int step = p[2] / P;
        RenderSystem.enableBlend();
        for (int dx = 0; dx < w; dx += step) {
            int n = Math.min(step, w - dx);
            g.blit(SHEET, x + dx, y, n, h, p[0], p[1], n * P, p[3], size, size);
        }
    }

    static void icon(GuiGraphics g, String name, int x, int y, int px, int argb) {
        draw(g, "i_" + name, x, y, px, px, argb);
    }

    // ------------------------------------------------------------ words

    /** Cut with "…" to fit. */
    static String fit(Font font, String text, int w) {
        return font.width(text) <= w ? text : font.plainSubstrByWidth(text, Math.max(0, w - font.width("…"))) + "…";
    }

    static void ink(GuiGraphics g, Font font, Component text, int x, int y, int w, int argb) {
        g.drawString(font, fit(font, text.getString(), w), x, y, argb, false);
    }

    /** The first line of wrapped words, colours kept, with "…" when there is more. */
    static net.minecraft.util.FormattedCharSequence fitted(Font font, Component text, int w) {
        if (font.width(text) <= w) {
            return text.getVisualOrderText();
        }
        return net.minecraft.locale.Language.getInstance().getVisualOrder(net.minecraft.network.chat.FormattedText.composite(font.substrByWidth(text, w - font.width("…")),
                net.minecraft.network.chat.FormattedText.of("…")));
    }

    static void centred(GuiGraphics g, Font font, String text, int cx, int y, int argb, boolean shadow) {
        g.drawString(font, text, cx - font.width(text) / 2, y, argb, shadow);
    }

    /** Small words in the middle, on at most {@code lines} lines; smaller still when one line must do. */
    static void small(GuiGraphics g, Font font, Component text, int cx, int y, int w, int lines, int argb) {
        float k = lines == 1 ? Math.max(0.5f, Math.min(0.75f, w / (float) Math.max(1, font.width(text)))) : 0.75f;
        var split = font.split(text, Math.round(w / k) + 1);
        for (int i = 0; i < Math.min(lines, split.size()); i++) {
            g.pose().pushPose();
            g.pose().translate(cx - font.width(split.get(i)) * k / 2f, y + i * 7 + (0.75f - k) * 6, 0);
            g.pose().scale(k, k, 1f);
            g.drawString(font, split.get(i), 0, 0, argb, false);
            g.pose().popPose();
        }
    }

    /** Text {@code k} times its size. */
    static void scaled(GuiGraphics g, Font font, String text, float x, float y, float k, int argb, boolean shadow) {
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        g.pose().scale(k, k, 1f);
        g.drawString(font, text, 0, 0, argb, shadow);
        g.pose().popPose();
    }

    /** Words wrapped to {@code w}; the y below them. */
    static int words(GuiGraphics g, Font font, Component text, int x, int y, int w, int argb) {
        for (var line : font.split(text, w)) {
            g.drawString(font, line, x, y, argb, false);
            y += 10;
        }
        return y;
    }
}
