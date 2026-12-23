package com.noirm.client.rinnegan;

import com.noirm.client.eyes.IrisArt;
import com.noirm.client.eyes.MangekyoWheel;
import com.noirm.client.ui.Theme;
import com.noirm.rinnegan.RinneArts;
import com.noirm.rinnegan.RinneData;
import com.noirm.rinnegan.RinnePath;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.util.Mth;

/** The rings in the corner: the eye icons with their rings, the path they are turned to, and its two powers with what is left of their rest. */
public final class RinneHud {
    private RinneHud() {}

    /** Over the two eye icons ({@code x}, {@code y}: the first one's corner; the wearer's left eye is the second). */
    public static void eyes(GuiGraphics g, int x, int y, int w, int h, int gap, float partial) {
        Minecraft mc = Minecraft.getInstance();
        if (!ClientRinne.has() || mc.player == null) {
            return;
        }
        float time = mc.player.tickCount + partial, open = ClientRinne.open() ? 1f : 0.16f;
        boolean one = ClientRinne.state().which() == RinneData.Eyes.ONE;
        RinnePath path = ClientRinne.path();
        for (int side = one ? 1 : 0; side < 2; side++) {
            float cx = x + side * (w + gap) + w / 2f, cy = y + h / 2f;
            g.fill(Math.round(cx - w / 2f), y, Math.round(cx + w / 2f), y + h, 0);
            IrisArt.almond(g, cx, cy, w / 2f + 1f, h / 2f + 1f, 1f, 0xFF0C0818, 1f);
            IrisArt.almond(g, cx, cy, w / 2f, h / 2f, open, RinneArt.DEEP, 1f);
            if (open == 1f) {
                g.enableScissor(Math.round(cx - w / 2f), y + 1, Math.round(cx + w / 2f), y + h - 1);
                RinneArt.eye(g, cx, cy, h * 0.62f, 5f, one ? 1f : 0f, time * 0.02f, path, time / 20f, 1f);
                g.disableScissor();
            }
        }
        // the path, and a small arc for each key
        Font font = mc.font;
        float gx = x + 2 * w + gap + 13, gy = y + h / 2f, r = 9.5f;
        int tint = 0xFF000000 | path.color();
        IrisArt.halo(g, gx, gy, 0, r, 0xD0100B1E, 0xD0100B1E, 1f);
        MangekyoWheel.glyph(g, font, path.glyph(), gx, gy, 1f, Theme.mix(tint, 0xFFFFFFFF, 0.5f), 1f);
        for (int which = 0; which < 2; which++) {
            float rest = ClientRinne.rest(path, which), a0 = -Mth.HALF_PI + which * Mth.PI + 0.12f, whole = Mth.PI - 0.24f;
            IrisArt.wedge(g, gx, gy, r, r + 2.2f, a0, a0 + whole, 0x90000000, 0x90000000, 1f);
            IrisArt.wedge(g, gx, gy, r, r + 2.2f, a0, a0 + whole * (1 - rest), rest > 0 ? 0xFF7A7096 : tint, rest > 0 ? 0xFF7A7096 : tint, 1f);
        }
        holding(g, mc, partial);
    }

    /** What is being held back, as rings that close round the crosshair. */
    private static void holding(GuiGraphics g, Minecraft mc, float partial) {
        int what = ClientRinne.holding();
        float held = ClientRinne.held(partial);
        if (what < 0 || held < RinneArts.TAP || mc.screen != null) {
            return;
        }
        float whole = what == 0 ? RinneArts.GREAT : RinneArts.MOON, t = Mth.clamp((held - RinneArts.TAP) / (whole - RinneArts.TAP), 0f, 1f);
        float cx = g.guiWidth() / 2f, cy = g.guiHeight() / 2f;
        int color = 0xFF000000 | Theme.mix(0xFF000000 | ClientRinne.path().color(), 0xFFFFFFFF, 0.4f);
        for (int i = 0; i < 5; i++) {
            float come = Mth.clamp(t * 5 - i, 0f, 1f);
            if (come > 0) {
                RinneArt.ring(g, cx, cy, 9 + i * 5.5f + (1 - come) * 26, 0.55f + 0.12f * i, i, held * 0.012f * (i % 2 == 0 ? 1 : -1), color, come * (t >= 1f ? 0.95f : 0.6f));
            }
        }
    }
}
