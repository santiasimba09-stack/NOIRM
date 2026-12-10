package com.noirm.client.science;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;

/**
 * The jump into (or out of) the simulation: columns of glyphs rush down the screen in cyan, a white flash, then the
 * picture comes back through scanlines. About a second and a half, drawn over everything.
 */
public final class DataRush {
    public static final int TICKS = 34;
    private static long startedAt = -1000;
    private static boolean entering;
    private static final String GLYPHS = "01アイウエオカキクケコ#%&$@<>/\\=+*ABCDEF";

    private DataRush() {}

    public static void start(boolean in) {
        entering = in;
        startedAt = ScienceClient.now();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.playSound(in ? net.minecraft.sounds.SoundEvents.BEACON_POWER_SELECT : net.minecraft.sounds.SoundEvents.BEACON_DEACTIVATE,
                    0.6f, in ? 1.8f : 1.4f);
        }
    }

    static void render(GuiGraphics g, int width, int height, float partialTick) {
        float t = ScienceClient.now() - startedAt + partialTick;
        if (t < 0 || t > TICKS) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        float f = t / TICKS;
        // Darkness swells then falls away; a white flash at the turn.
        float dark = f < 0.45f ? f / 0.45f : 1f - (f - 0.45f) / 0.55f;
        g.fill(0, 0, width, height, HoloUi.alpha(0xFF010812, Mth.clamp(dark * 1.1f, 0f, 0.95f)));
        float flash = Math.max(0f, 1f - Math.abs(f - 0.45f) * 9f);
        if (flash > 0) {
            g.fill(0, 0, width, height, HoloUi.alpha(0xFFDFFFFF, flash * 0.85f));
        }
        // Glyph rain.
        RandomSource r = RandomSource.create(startedAt);
        int cols = width / 9;
        for (int c = 0; c < cols; c++) {
            float speed = 6 + r.nextFloat() * 10;
            float offset = r.nextFloat() * height;
            int len = 6 + r.nextInt(14);
            float head = (offset + t * speed * (entering ? 1 : -1)) % (height + len * 9);
            if (head < 0) {
                head += height + len * 9;
            }
            for (int k = 0; k < len; k++) {
                float y = head - k * 9;
                if (y < -9 || y > height) {
                    continue;
                }
                char ch = GLYPHS.charAt((int) ((c * 31 + k * 7 + (int) (t * 0.5f)) % GLYPHS.length()));
                float a = (1f - k / (float) len) * dark;
                int color = k == 0 ? HoloUi.alpha(0xFFFFFFFF, a) : HoloUi.alpha(HoloUi.CYAN, a * 0.8f);
                g.drawString(mc.font, String.valueOf(ch), c * 9, (int) y, color, false);
            }
        }
        // Scanlines as the picture comes back.
        if (f > 0.45f) {
            float a = (1f - f) * 1.2f;
            for (int y = 0; y < height; y += 2) {
                g.fill(0, y, width, y + 1, HoloUi.alpha(0xFF000000, a * 0.35f));
            }
            int band = (int) (height * ((f - 0.45f) / 0.55f));
            g.fill(0, band, width, band + 2, HoloUi.alpha(HoloUi.CYAN, a));
        }
    }
}
