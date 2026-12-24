package com.noirm.client.rinnegan;

import com.noirm.client.eyes.IrisArt;
import com.noirm.client.eyes.MangekyoWheel;
import com.noirm.client.ui.Theme;
import com.noirm.rinnegan.RinneArts;
import com.noirm.rinnegan.RinneData;
import com.noirm.rinnegan.RinneHunger;
import com.noirm.rinnegan.RinnePath;
import com.noirm.rinnegan.RinneTrade;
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
        if (CentreView.bar()) {
            holding(g, mc, partial);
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
        float gx = x + 2 * w + gap + 16, gy = y + h / 2f, r = 9.5f;
        int tint = 0xFF000000 | path.color();
        IrisArt.halo(g, gx, gy, 0, r, 0xD0100B1E, 0xD0100B1E, 1f);
        Signs.draw(g, Signs.of(path), gx, gy, 14f, Theme.mix(tint, 0xFFFFFFFF, 0.5f), 1f);
        for (int which = 0; which < 2; which++) {
            float rest = ClientRinne.rest(path, which), a0 = -Mth.HALF_PI + which * Mth.PI + 0.12f, whole = Mth.PI - 0.24f;
            IrisArt.wedge(g, gx, gy, r, r + 2.2f, a0, a0 + whole, 0x90000000, 0x90000000, 1f);
            IrisArt.wedge(g, gx, gy, r, r + 2.2f, a0, a0 + whole * (1 - rest), rest > 0 ? 0xFF7A7096 : tint, rest > 0 ? 0xFF7A7096 : tint, 1f);
        }
        if (one) { // the places the eye can still trade
            int left = ClientRinne.trades();
            float rests = ClientRinne.tradeRests();
            for (int i = 0; i < ClientRinne.mostTrades(); i++) {
                float px = x + w + gap + w / 2f + (i - (ClientRinne.mostTrades() - 1) / 2f) * 5f, py = y + h + 4f;
                IrisArt.halo(g, px, py, 0, 1.9f, 0xC0100B1E, 0xC0100B1E, 1f);
                IrisArt.halo(g, px, py, 0, 1.3f, i < left ? 0xFFF1EBFF : 0xFF4A4266, i < left ? 0xFFCDBEFF : 0xFF4A4266, 1f);
            }
            float dx = x + w + gap + w / 2f + 15, dy = y + h + 4f, door = DoorWheel.rest(); // and the next door
            IrisArt.halo(g, dx, dy, 0, 3.4f, 0xC0100B1E, 0xC0100B1E, 1f);
            IrisArt.wedge(g, dx, dy, 1.7f, 2.7f, -Mth.HALF_PI, -Mth.HALF_PI + Mth.TWO_PI * (1 - door), door > 0 ? 0xFF7A7096 : 0xFFF1EBFF, door > 0 ? 0xFF7A7096 : 0xFFCDBEFF, 1f);
            if (left < ClientRinne.mostTrades()) {
                IrisArt.wedge(g, x + w + gap + w / 2f, y + h + 4f, 8.2f, 9.2f, 0.25f, 0.25f + (Mth.PI - 0.5f) * (1 - rests), 0xFF9A8CC8, 0xFF9A8CC8, 1f);
            }
        }
        if (ClientRinne.state().which() == RinneData.Eyes.BOTH) { // under the two eyes: the shadows and the stars
            for (int i = 0; i < 2; i++) {
                float px = x + i * (w + gap) + w / 2f, py = y + h + 5.5f, rest = ClientRinne.ownRests(i);
                int on = i == 0 ? 0xFFCDBEFF : 0xFFFFC98A;
                IrisArt.halo(g, px, py, 0, 3.6f, 0xC0100B1E, 0xC0100B1E, 1f);
                IrisArt.wedge(g, px, py, 1.9f, 3f, -Mth.HALF_PI, -Mth.HALF_PI + Mth.TWO_PI * (1 - rest), rest > 0 ? 0xFF7A7096 : on, rest > 0 ? 0xFF7A7096 : on, 1f);
                IrisArt.halo(g, px, py, 0, 0.9f, rest > 0 ? 0xFF7A7096 : 0xFFFFFFFF, rest > 0 ? 0xFF7A7096 : on, 1f);
            }
        }
        if (ClientRinne.open() && !CentreView.found()) { // until they have found it once
            net.minecraft.network.chat.Component centre = net.minecraft.network.chat.Component.translatable("hud.noirm.centre.way", CentreView.KEY.getTranslatedKeyMessage());
            com.noirm.client.ui.Ui.small(g, font, centre, Math.round(gx + r + 6), Math.round(gy - 3), com.noirm.client.ui.Ui.smallScale(), Theme.mix(tint, 0xFFFFFFFF, 0.5f + 0.3f * Mth.sin(time * 0.12f)));
        }
        CentreView.word(g, font, x, y + h + 13, false, partial);
        hoard(g, mc, gx, gy, r + 3.4f, partial);
        holding(g, mc, partial);
    }

    /** What the Hungry have eaten beyond their fill: six pieces of a ring, in its colours. */
    static void hoard(GuiGraphics g, Minecraft mc, float gx, float gy, float r, float partial) {
        HungerView.Shown shown = HungerView.shown(mc.player.getId());
        if (shown == null || shown.full(partial) <= 0.004f) {
            return;
        }
        float full = shown.full(partial) * RinneHunger.RINGS, breaks = shown.breaks(partial);
        int[] colors = shown.rings;
        for (int i = 0; i < RinneHunger.RINGS && i < colors.length; i++) {
            float step = Mth.TWO_PI / RinneHunger.RINGS, a0 = -Mth.HALF_PI + i * step + 0.06f, there = Mth.clamp(full - i, 0f, 1f);
            float jump = breaks > 0 ? 1.3f * Mth.sin((mc.player.tickCount + partial) * 1.9f + i * 2) : 0f;
            IrisArt.wedge(g, gx, gy, r, r + 2.6f, a0, a0 + step - 0.12f, 0x80100B1E, 0x80100B1E, 1f);
            if (there > 0f) {
                int color = 0xFF000000 | (colors[i] == 0 ? RinnePath.PRETA.color() : colors[i]);
                IrisArt.wedge(g, gx, gy, r + jump, r + 2.6f + jump, a0, a0 + (step - 0.12f) * there, Theme.mix(color, 0xFFFFFFFF, 0.45f), color, 1f);
            }
        }
        if (breaks > 0) { // how long it still holds
            String left = String.format(java.util.Locale.ROOT, "%.1f", breaks / 20f);
            g.drawString(mc.font, left, Math.round(gx + r + 6), Math.round(gy - 4), 0xFFFF6A5A, true);
        }
    }

    /** What is being held back, as rings that close round the crosshair. */
    private static void holding(GuiGraphics g, Minecraft mc, float partial) {
        int what = ClientRinne.holding();
        float held = ClientRinne.held(partial);
        if (what < 0 || what > 1 && what != 101 || held < RinneArts.TAP || mc.screen != null) {
            return;
        }
        float whole = what == 0 ? RinneArts.great(ClientRinne.rings(RinnePath.DEVA)) : what == 1 ? RinneArts.MOON : com.noirm.rinnegan.RinneOwn.RAISED, t = Mth.clamp((held - RinneArts.TAP) / (whole - RinneArts.TAP), 0f, 1f);
        float cx = g.guiWidth() / 2f, cy = g.guiHeight() / 2f;
        int color = what == 101 ? 0xFFFFD9A6 : 0xFF000000 | Theme.mix(0xFF000000 | ClientRinne.path().color(), 0xFFFFFFFF, 0.4f);
        for (int i = 0; i < 5; i++) {
            float come = Mth.clamp(t * 5 - i, 0f, 1f);
            if (come > 0) {
                RinneArt.ring(g, cx, cy, 9 + i * 5.5f + (1 - come) * 26, 0.55f + 0.12f * i, i, held * 0.012f * (i % 2 == 0 ? 1 : -1), color, come * (t >= 1f ? 0.95f : 0.6f));
            }
        }
    }
}
