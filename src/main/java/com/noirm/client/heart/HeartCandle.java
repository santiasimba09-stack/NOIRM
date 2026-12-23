package com.noirm.client.heart;

import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.heart.Heart;
import com.noirm.heart.HeartData;
import com.noirm.heart.HeartPackets;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * What a heart carries, shown as one candle (docs/WAVE_BOTH_EYES.md): love is its warm core and the light it throws, hatred
 * the black tongues round it and the smoke. Never a number.
 */
public final class HeartCandle {
    private static HeartPackets.Candle now = HeartPackets.Candle.UNLIT;
    private static float hate, love;
    private static long last;

    private HeartCandle() {}

    public static void accept(HeartPackets.Candle candle) {
        now = candle;
    }

    public static HeartPackets.Candle now() {
        return now;
    }

    /** The whole tab: the candle in its niche on the left, what moved it on the right. */
    public static void render(GuiGraphics g, Font font, int x, int y, int w, int h) {
        long t = System.currentTimeMillis();
        float step = Mth.clamp((t - last) / 600f, 0f, 1f);
        last = t;
        hate += (now.hate() / 100f - hate) * step;
        love += (now.love() / 100f - love) * step;
        boolean dark = now.path() == HeartData.Path.DARK.ordinal() || now.path() == HeartData.Path.BACK.ordinal();
        float time = (t % 1000000) / 1000f;
        int nw = Math.min(150, w * 2 / 5);
        niche(g, x, y, nw, h, time, dark);
        int tx = x + nw + Theme.S5, tw = w - nw - Theme.S5, ty = y + 4;
        ty = Ui.wrap(g, font, Component.translatable(mood(dark)), tx, ty, tw, ty + 44, dark ? 0xFFC080D8 : hate > love ? 0xFFD8A0B0 : Theme.TEXT);
        ty += 6;
        if (now.path() == HeartData.Path.BACK.ordinal()) {
            ty = way(g, font, tx, ty, tw, time);
        }
        ty = Ui.section(g, font, tx, ty, tw, Component.translatable("heart.noirm.moved"), Theme.TEXT_DIM) + 2;
        if (now.deeds().isEmpty()) {
            Ui.wrap(g, font, Component.translatable("heart.noirm.nothing"), tx, ty, tw, y + h, Theme.TEXT_DIM);
            return;
        }
        for (HeartData.Deed deed : now.deeds()) {
            if (ty > y + h - 12) {
                break;
            }
            float flick = 1f + 0.12f * Mth.sin(time * 6 + ty);
            if (deed.hateful()) {
                FlameArt.tongue(g, tx + 5, ty + 10, 3f, 10f * flick, time, ty, 0.7f, 0xFF12040E, 0xFF8A2A70, 0.95f, false);
            } else {
                FlameArt.tongue(g, tx + 5, ty + 10, 2.6f, 9f * flick, time, ty, 0.1f, 0xFFFFF0B8, 0xFFFF9430, 0.9f, true);
            }
            Ui.text(g, font, Component.translatable("heart.noirm.deed." + deed.why()), tx + 14, ty + 2, tw - 60, deed.hateful() ? 0xFFD8A0C0 : Theme.TEXT);
            Ui.textRight(g, font, Component.translatable("heart.noirm.day", deed.day() + 1).getString(), tx + tw, ty + 2, Theme.TEXT_DIM);
            ty += 14;
        }
        if (ty < y + h - 34) {
            Ui.wrap(g, font, Component.translatable(now.blood() ? "heart.noirm.why.uchiha" : "heart.noirm.why.other"), tx, ty + 6, tw, y + h, Theme.TEXT_DIM);
        }
    }

    private static String mood(boolean dark) {
        if (now.path() == HeartData.Path.BACK.ordinal()) {
            return "heart.noirm.mood.back";
        }
        if (dark) {
            return "heart.noirm.mood.dark";
        }
        if (now.path() == HeartData.Path.RETURNED.ordinal() && hate < 0.3f) {
            return "heart.noirm.mood.returned";
        }
        if (hate < 0.12f && love < 0.12f) {
            return "heart.noirm.mood.quiet";
        }
        if (Math.abs(hate - love) < 0.15f && hate > 0.3f) {
            return "heart.noirm.mood.torn";
        }
        return hate > love ? hate > 0.7f ? "heart.noirm.mood.burning" : hate > 0.35f ? "heart.noirm.mood.cold" : "heart.noirm.mood.uneasy"
                : love > 0.6f ? "heart.noirm.mood.full" : "heart.noirm.mood.warm";
    }

    /** The way back: a small light for everyone saved and spared so far. */
    private static int way(GuiGraphics g, Font font, int x, int y, int w, float time) {
        int half = (w - 8) / 2;
        lights(g, font, x, y, half, now.saved(), Heart.BACK_SAVED, "heart.noirm.way.saved", time);
        lights(g, font, x + half + 8, y, half, now.spared(), Heart.BACK_SPARED, "heart.noirm.way.spared", time);
        return y + 38;
    }

    private static void lights(GuiGraphics g, Font font, int x, int y, int w, int have, int need, String label, float time) {
        Ui.well(g, x, y, w, 32);
        Ui.textCentered(g, font, Ui.fit(font, Component.translatable(label).getString(), w - 4), x + w / 2, y + 21, Theme.TEXT_DIM);
        for (int i = 0; i < need; i++) {
            int cx = x + w / 2 + Math.round((i - (need - 1) / 2f) * 14);
            g.fill(cx - 2, y + 13, cx + 2, y + 18, 0xFFD8CDB8);
            if (i < have) {
                FlameArt.light(g, cx, y + 9, 11, 1f, 0xFF9A30, 0.4f, true);
                FlameArt.tongue(g, cx, y + 13, 2.2f, 8f + Mth.sin(time * 7 + i * 2), time, i, 0.1f, 0xFFFFF0B8, 0xFFFF9430, 1f, true);
            }
        }
    }

    /** The candle itself, in a dark alcove whose stones catch its light. */
    private static void niche(GuiGraphics g, int x, int y, int w, int h, float time, boolean dark) {
        g.enableScissor(x, y, x + w, y + h);
        g.fill(x, y, x + w, y + h, 0xFF0B080C);
        float flick = 0.92f + 0.05f * Mth.sin(time * 9.1f) + 0.03f * Mth.sin(time * 23f);
        float warm = 0.25f + 0.75f * love, cold = dark ? Math.max(0.8f, hate) : hate;
        float cx = x + w / 2f, foot = y + h - 26, tall = Math.min(70, h * 0.32f), top = foot - tall;
        // the stones of the wall, lit from the flame
        int rows = h / 14 + 1;
        for (int r = 0; r < rows; r++) {
            for (int c = -1; c < w / 24 + 1; c++) {
                int bx = x + c * 24 + (r % 2) * 12, by = y + r * 14;
                float dx = (bx + 12 - cx) / w, dy = (by + 7 - top + 14) / (float) h, d = Mth.sqrt(dx * dx + dy * dy);
                float lit = Mth.clamp(1f - d * 1.55f, 0f, 1f) * flick;
                int base = Theme.mix(0xFF120E14, Theme.mix(0xFF6A4326, 0xFF46204E, cold > warm ? 0.85f : cold * 0.6f), lit * (0.35f + 0.55f * Math.max(warm, cold * 0.8f)));
                g.fill(bx + 1, by + 1, bx + 23, by + 13, base);
                g.fill(bx + 1, by + 1, bx + 23, by + 2, Theme.mix(base, 0xFFFFD090, lit * 0.12f));
            }
        }
        FlameArt.light(g, cx, top - 14, w * (0.45f + 0.35f * warm), 1.1f, 0xFFA040, (0.20f + 0.35f * warm) * flick, true);
        if (cold > 0.05f) {
            FlameArt.light(g, cx, top - 20, w * (0.3f + 0.45f * cold), 1.2f, dark ? 0x7A1890 : 0x8A2050, 0.5f * cold * flick, true);
        }
        // the shelf and the dish
        g.fillGradient(x, (int) foot, x + w, y + h, 0xFF2A1E1A, 0xFF100B0C);
        g.fill(x, (int) foot, x + w, (int) foot + 1, Theme.mix(0xFF4A3428, 0xFFFFC070, 0.35f * warm));
        g.fill((int) cx - 24, (int) foot - 2, (int) cx + 24, (int) foot + 2, 0xFF5A4636);
        g.fill((int) cx - 20, (int) foot + 2, (int) cx + 20, (int) foot + 4, 0xFF3A2C24);
        // the wax, melted down on one side, and black where hatred burns
        int wax = Theme.mix(0xFFE9DCC4, 0xFF2A2026, dark ? 0.8f : cold * 0.55f), shade = Theme.mix(wax, 0xFF000000, 0.45f);
        int half = 11, wy = (int) top;
        for (int i = -half; i < half; i++) {
            float e = i / (float) half;
            int c = Theme.mix(wax, shade, Mth.clamp(e * 0.55f + 0.45f + 0.35f * e * e, 0f, 1f));
            int lip = (int) (2.5f * Mth.sin(i * 0.7f) + (i > 4 ? 3 : 0));
            g.fill((int) cx + i, wy + Math.max(0, lip), (int) cx + i + 1, (int) foot - 2, c);
            g.fill((int) cx + i, wy + Math.max(0, lip), (int) cx + i + 1, wy + Math.max(0, lip) + 9, Theme.alpha(cold > warm ? 0xFF8A3A78 : 0xFFFFB860, 0.45f * (1f - Math.abs(e)) * flick));
        }
        int[][] drips = {{-half - 2, 6, 22}, {-3, 4, 15}, {half - 1, 8, 34}, {4, 3, 9}};
        for (int[] d : drips) {
            g.fill((int) cx + d[0], wy + d[1], (int) cx + d[0] + 3, wy + d[2], Theme.mix(wax, shade, d[0] > 0 ? 0.6f : 0.1f));
            g.fill((int) cx + d[0], wy + d[2], (int) cx + d[0] + 3, wy + d[2] + 2, wax);
        }
        g.fill((int) cx - 1, wy - 5, (int) cx + 1, wy + 2, 0xFF1A1210);
        // the flame: black tongues behind, the warm core, one black tongue in front when it's winning
        float base = wy - 2, size = Math.min(1.25f, h / 210f);
        float hot = (26 + 26 * warm) * size * flick, black = (24 + 62 * cold) * size;
        if (cold > 0.04f) {
            for (int i = 0; i < 5; i++) {
                float off = (i - 2) * (2.6f + 2.2f * cold), high = black * (1f - 0.13f * Math.abs(i - 2)) * (0.9f + 0.12f * Mth.sin(time * 4.3f + i * 2.1f));
                FlameArt.tongue(g, cx + off, base + 1, (5f + 5.5f * cold) * size, high, time, i * 1.7f, 0.3f + 0.7f * cold, 0xFF0A0208, dark ? 0xFF6A1A86 : 0xFF7A1C44, 0.5f + 0.45f * cold, false);
            }
            smoke(g, cx, base - black * 0.8f, time, cold, y);
        }
        float core = dark ? 0.35f + 0.3f * love : 1f;
        FlameArt.tongue(g, cx, base, 8.5f * size * (0.8f + 0.4f * warm), hot, time, 3f, 0.06f + 0.25f * cold, 0xFFFFC860, 0xFFFF7A1E, 0.8f * core, true);
        FlameArt.tongue(g, cx, base, 5f * size * (0.8f + 0.4f * warm), hot * 0.68f, time, 3f, 0.04f, 0xFFFFF6D8, 0xFFFFD070, 0.95f * core, true);
        FlameArt.tongue(g, cx, base + 1, 3f * size, hot * 0.22f, time, 3f, 0f, 0xFF4060C0, 0xFF6080E0, 0.6f * core, true);
        if (cold > 0.55f) {
            FlameArt.tongue(g, cx + 1.5f, base + 1, 3.6f * size * cold, black * 0.55f, time, 8.3f, 0.9f, 0xFF0A0208, 0xFF5A1464, 0.85f, false);
        }
        // sparks
        for (int i = 0; i < 9; i++) {
            float life = (time * (0.22f + 0.05f * i) + i * 0.37f) % 1f, sx = cx + Mth.sin(i * 2.4f + life * 5) * (6 + 16 * life), sy = base - hot * 0.6f - life * h * 0.42f;
            boolean violet = i % 3 != 0 && cold > warm * 0.8f;
            float a = (1f - life) * (violet ? cold : warm) * 0.9f;
            FlameArt.light(g, sx, sy, 2.1f, 1f, violet ? 0xC050E0 : 0xFFB050, a, true);
        }
        g.disableScissor();
        Ui.outline(g, x, y, w, h, Theme.mix(0xFF2A2228, dark ? 0xFF6A1A86 : 0xFFB06A2A, 0.35f));
    }

    private static void smoke(GuiGraphics g, float cx, float from, float time, float amount, int top) {
        for (int i = 0; i < 7; i++) {
            float life = (time * 0.16f + i / 7f) % 1f, yy = from - life * Math.max(10, from - top);
            float xx = cx + Mth.sin(life * 7f + i + time * 0.6f) * (4 + 14 * life);
            FlameArt.light(g, xx, yy, 7 + 16 * life, 1.25f, 0x0C060E, 0.55f * amount * Mth.sin(life * Mth.PI), false);
        }
    }
}
