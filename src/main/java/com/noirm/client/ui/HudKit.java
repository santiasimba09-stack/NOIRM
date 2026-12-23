package com.noirm.client.ui;

import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/**
 * HUD pieces: no panels, just outlined captions and thin bars on an ink-brush smear over the world. Values (numbers)
 * fade in when they change and fade out again (see {@link Smooth#recency()}).
 */
public final class HudKit {
    /** A bar row: caption line + 3-px bar. */
    public static final int BAR_ROW = 15;
    public static final int BAR_H = 3;
    public static final int TRACK = 0x90000000;

    /** Nearly solid text is drawn solid: a see-through letter over its own dark edge turns to mud on a bright sky. */
    private static final float SOLID = 0.7f;

    private HudKit() {}

    /** Outlined text with alpha 0..1 (skipped when nearly invisible: the font ignores tiny alphas). */
    public static void text(GuiGraphics g, Font font, String text, int x, int y, int color, float alpha) {
        if (alpha < 0.03f) {
            return;
        }
        alpha = alpha > SOLID ? 1f : alpha;
        outline(g, font, text, x, y, alpha);
        g.drawString(font, text, x, y, Theme.fade(color, alpha), false);
    }

    public static void text(GuiGraphics g, Font font, Component text, int x, int y, int color, float alpha) {
        if (alpha < 0.03f) {
            return;
        }
        alpha = alpha > SOLID ? 1f : alpha;
        outline(g, font, text.getString(), x, y, alpha);
        g.drawString(font, text, x, y, Theme.fade(color, alpha), false);
    }

    /** A dark edge all round the letters (as vanilla does for the experience level): reads on a bright sky and on a dark cave alike. */
    private static void outline(GuiGraphics g, Font font, String text, int x, int y, float alpha) {
        int dark = Theme.fade(0xFF14100C, alpha);
        g.drawString(font, text, x + 1, y, dark, false);
        g.drawString(font, text, x - 1, y, dark, false);
        g.drawString(font, text, x, y + 1, dark, false);
        g.drawString(font, text, x, y - 1, dark, false);
    }

    /**
     * "LABEL            80/100" over a thin bar. The number shows at {@code valueAlpha}
     * (1 just after a change, fading out). Returns the y below the row.
     */
    public static int barRow(GuiGraphics g, Font font, int x, int y, int w, String label, String value, float valueAlpha,
                             Smooth smooth, int color) {
        text(g, font, label, x, y, Theme.mix(color, Theme.TEXT, 0.72f), 1f); // solid: a see-through letter over its own shadow turns to mud
        if (value != null) {
            text(g, font, value, x + w - font.width(value), y, Theme.TEXT, valueAlpha);
        }
        int barY = y + font.lineHeight + 1;
        // an ink smear under the bar (the ninja look), so it reads over bright skies too
        Skin.stroke(g, x - 3, barY - 1, w + 6, BAR_H + 2, 0xFF000000, 0.6f);
        Ui.bar(g, x, barY, w, BAR_H, smooth.value(), smooth.ghost(), color, TRACK);
        return y + BAR_ROW;
    }
}
