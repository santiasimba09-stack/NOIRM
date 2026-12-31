package com.noirm.client.science;

import com.noirm.client.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;

/** Falling asleep and waking up: the lids close, heavy, open once more a little, and close; and the other way round. */
final class DreamVeil {
    static final int TICKS = 34;
    private static long began = -1000;
    private static boolean asleep;

    private DreamVeil() {}

    static void start(boolean falling) {
        asleep = falling;
        began = ScienceClient.now();
        Minecraft mc = Minecraft.getInstance();
        if (mc.player != null) {
            mc.player.playSound(falling ? SoundEvents.SOUL_ESCAPE : SoundEvents.AMETHYST_BLOCK_CHIME, falling ? 2f : 0.8f, 0.6f);
        }
    }

    static void render(GuiGraphics g, int width, int height, float partial) {
        float t = ScienceClient.now() - began + partial;
        if (t < 0 || t > TICKS) {
            return;
        }
        float k = t / TICKS; // they are there already when the packet comes: it only ever opens
        float open = k < 0.3f ? 0f : k < 0.5f ? 0.28f * Mth.sin((k - 0.3f) / 0.2f * Mth.PI) : (k - 0.5f) / 0.5f;
        open = open * open * (3f - 2f * open);
        int ink = ink();
        g.pose().pushPose();
        g.pose().translate(0, 0, 600); // over everything, the icons of the hotbar too
        int cells = 48;
        for (int i = 0; i < cells; i++) { // two lids, bent
            int x0 = width * i / cells, x1 = width * (i + 1) / cells;
            float c = (i + 0.5f) / cells * 2f - 1f, bend = Mth.sqrt(Math.max(0f, 1f - c * c * 0.55f));
            int gap = Math.round(height * 0.78f * open * bend), top = height / 2 - gap, low = height / 2 + gap;
            g.fill(x0, 0, x1, top, ink);
            g.fill(x0, low, x1, height, ink);
            g.fillGradient(x0, top, x1, top + 26, ink, Theme.alpha(ink, 0f));
            g.fillGradient(x0, low - 26, x1, low, Theme.alpha(ink, 0f), ink);
        }
        g.pose().popPose();
    }

    static int ink() {
        return asleep ? 0xFF0B0B12 : 0xFF17100C;
    }

    static boolean covers() {
        return ScienceClient.now() - began < TICKS;
    }
}
