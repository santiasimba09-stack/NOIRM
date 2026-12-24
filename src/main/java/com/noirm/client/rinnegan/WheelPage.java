package com.noirm.client.rinnegan;

import com.noirm.client.eyes.IrisArt;
import com.noirm.client.eyes.MangekyoWheel;
import com.noirm.client.ui.Anim;
import com.noirm.client.ui.HoverTracker;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.rinnegan.RinneData;
import com.noirm.rinnegan.RinnePackets;
import com.noirm.rinnegan.RinnePath;
import com.noirm.rinnegan.Rinnegan;
import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * The Rinnegan's page of the Eyes screen: the wheel, laid flat. Six paths and the one in the middle, each as bright as it is known,
 * and round them the twelve pictures, which take their colours as the path under them grows. Point at a path to read it, at a
 * picture to hear again what it said. Before the eyes open, only the pictures that were dreamt are there.
 */
public final class WheelPage {
    private static final HoverTracker HOVER = new HoverTracker();

    private WheelPage() {}

    /** Is there anything to show: rings, or the days before them. */
    public static boolean any() {
        RinnePackets.State state = ClientRinne.state();
        return state.which() != RinneData.Eyes.NONE || state.days() >= 0 && dreamt() > 0;
    }

    /** How many of the twelve pictures have been dreamt. */
    private static int dreamt() {
        RinnePackets.State state = ClientRinne.state();
        if (state.which() != RinneData.Eyes.NONE) {
            return 12;
        }
        int n = 0;
        for (int i = 0; i < Mth.clamp(Rinnegan.DAYS - state.days(), 0, Rinnegan.NIGHTS.length); i++) {
            n += Rinnegan.NIGHTS[i].length;
        }
        return n;
    }

    private static float grown(RinnePath path) {
        return ClientRinne.state().used()[path.ordinal()] / 100f;
    }

    public static void render(GuiGraphics g, Font font, int x, int y, int w, int h, int mx, int my) {
        RinnePackets.State state = ClientRinne.state();
        boolean has = state.which() != RinneData.Eyes.NONE;
        float time = Anim.now() % 1000000 / 1000f, rim = Math.min(w * 0.27f, h * 0.485f), r = rim / 1.25f, cx = x + rim + 4, cy = y + h / 2f;
        float dx = mx - cx, dy = my - cy, far = Mth.sqrt(dx * dx + dy * dy), at = (float) ((Mth.atan2(dy, dx) + Mth.HALF_PI + Mth.TWO_PI) % Mth.TWO_PI);
        RinnePath over = !has || far > r ? null : far < r * 0.31f ? RinnePath.OUTER : RinnePath.byId((int) ((at + Mth.PI / 6) % Mth.TWO_PI / (Mth.PI / 3)));
        int picture = far > r * 1.015f && far < r * 1.25f ? (int) (at / (Mth.PI / 6)) % 12 : -1, dreamt = dreamt();
        if (picture >= dreamt) {
            picture = -1;
        }
        g.fill(x, y, x + w, y + h, 0xFF0C0917);
        IrisArt.halo(g, cx, cy, r * 0.9f, r * 1.42f, 0x30B9A4FF, 0x00B9A4FF, 1f);
        for (RinnePath path : RinnePath.values()) {
            if (path != RinnePath.OUTER) {
                wedge(g, font, cx, cy, r, path, over == path, has);
            }
        }
        for (int i = 0; i < 12; i++) {
            float a = -Mth.HALF_PI + Mth.PI / 12 + i * Mth.PI / 6, lift = HOVER.get(40 + i, picture == i);
            boolean there = i < dreamt;
            int paper = !there ? 0xFF3B3546 : has ? WheelDream.paperOf(i, 0xFFD8CCB6) : 0xFFD8CCB6;
            IrisArt.wedge(g, cx, cy, r * 1.015f, r * (1.24f + 0.02f * lift), a - Mth.PI / 12 + 0.008f, a + Mth.PI / 12 - 0.008f, paper, Theme.mix(paper, 0xFFFFFFFF, 0.25f * lift), 1f);
            if (there) {
                WheelDream.picture(g, i, cx + Mth.cos(a) * r * 1.128f, cy + Mth.sin(a) * r * 1.128f, r * (0.205f + 0.03f * lift), a + Mth.HALF_PI, 1f, 1f, has ? WheelDream.inkOf(i) : 0xFF16121A);
            }
        }
        for (int i = 0; i < 3; i++) {
            RinneArt.ring(g, cx, cy, r * new float[] {0.315f, 1.005f, 1.25f}[i], r * 0.010f, i + 1, 0, 0xFFCDBEFF, 0.8f);
        }
        if (has) {
            float lift = HOVER.get(30, over == RinnePath.OUTER);
            RinneArt.eye(g, cx, cy, r * (0.285f + 0.015f * lift), 5f, state.which() == RinneData.Eyes.ONE ? 1f : 0f, time * 0.2f, over != null ? over : ClientRinne.path(), time, 1f);
        }
        int tx = Math.round(cx + rim + 14), tw = x + w - tx - 8, bottom = y + h - 6;
        if (picture >= 0) {
            said(g, font, tx, y + 10, tw, bottom, picture, has);
        } else if (over != null) {
            path(g, font, tx, y + 10, tw, bottom, over);
        } else if (has) {
            whole(g, font, tx, y + 10, tw, bottom, state);
        } else {
            coming(g, font, tx, y + 10, tw, bottom, state, dreamt);
        }
    }

    private static void wedge(GuiGraphics g, Font font, float cx, float cy, float r, RinnePath path, boolean on, boolean has) {
        float lift = HOVER.get(path.ordinal(), on), mid = RinneArt.angle(path), half = Mth.PI / 6 - 0.02f, grown = has ? grown(path) : 0;
        int tint = 0xFF000000 | path.color();
        IrisArt.wedge(g, cx, cy, r * 0.335f, r * 0.985f, mid - half, mid + half, Theme.mix(0xFF15102A, tint, has ? 0.05f + 0.22f * lift : 0), Theme.mix(0xFF0E0A1C, tint, has ? 0.10f + 0.26f * lift : 0.03f), 1f);
        if (grown > 0) { // filled from the middle out, as far as it is known
            float to = Mth.lerp(grown, r * 0.335f, r * 0.985f);
            IrisArt.wedge(g, cx, cy, r * 0.335f, to, mid - half, mid + half, Theme.mix(0xFF15102A, tint, 0.18f + 0.15f * lift), Theme.mix(0xFF15102A, tint, 0.50f + 0.20f * lift), 0.95f);
            IrisArt.wedge(g, cx, cy, to - r * 0.012f, to, mid - half, mid + half, tint, tint, 0.9f);
        }
        if (has) {
            float px = cx + Mth.cos(mid) * r * 0.66f, py = cy + Mth.sin(mid) * r * 0.66f, scale = Math.max(1f, Math.round(r / 34f * 2) / 2f);
            MangekyoWheel.glyph(g, font, path.glyph(), px, py - 5, scale * (1 + 0.10f * lift), Theme.mix(tint, 0xFFFFFFFF, 0.55f + 0.45f * lift), 1f);
            Component name = Component.translatable("path.noirm." + path.key() + ".short");
            float small = Ui.smallScale();
            Ui.small(g, font, name, Math.round(px - font.width(name) * small / 2), Math.round(py + 4.5f * scale), small, Theme.mix(0xFFC6BCDC, 0xFFFFFFFF, lift));
        }
    }

    // ---------------------------------------------------------------- beside it

    private static int title(GuiGraphics g, Font font, int x, int y, int w, Component title, int color) {
        y = Ui.wrap(g, font, title, x, y, w, y + 24, color);
        Ui.hairline(g, x, y + 1, w);
        return y + 7;
    }

    private static void path(GuiGraphics g, Font font, int x, int y, int w, int bottom, RinnePath path) {
        String key = "path.noirm." + path.key();
        int tint = Theme.mix(0xFF000000 | path.color(), 0xFFFFFFFF, 0.25f), known = ClientRinne.state().used()[path.ordinal()];
        y = title(g, font, x, y, w, Component.translatable(key), tint);
        y = Ui.wrap(g, font, Component.translatable(key + ".realm"), x, y, w, bottom, Theme.TEXT_DIM) + 4;
        g.drawString(font, Component.translatable("screen.noirm.eyes.wheel.known", known), x, y, Theme.TEXT_DIM, false);
        Ui.bar(g, x, y + 11, w, 4, known / 100f, tint);
        g.fill(x + w / 2, y + 9, x + w / 2 + 1, y + 17, 0xA0FFFFFF);
        y += 23;
        for (int which = 0; which < 2; which++) {
            var button = which == 0 ? PathWheel.FIRST : PathWheel.SECOND;
            int rest = ClientRinne.restTicks(path, which);
            Component line = Component.literal("[").append(button.getTranslatedKeyMessage()).append("] ").append(Component.translatable(key + (which == 0 ? ".first" : ".second")));
            y = Ui.wrap(g, font, rest > 0 ? line.copy().append("  " + Mth.ceil(rest / 20f) + "s") : line, x, y, w, bottom, rest > 0 ? Theme.TEXT_DIM : Theme.TEXT) + 4;
        }
        Ui.wrap(g, font, Component.translatable(known >= 50 ? "screen.noirm.eyes.wheel.coloured" : "screen.noirm.eyes.wheel.grows").withStyle(ChatFormatting.ITALIC), x, y + 2, w, bottom, Theme.TEXT_FAINT);
    }

    private static void said(GuiGraphics g, Font font, int x, int y, int w, int bottom, int picture, boolean has) {
        RinnePath path = WheelDream.under(picture);
        y = title(g, font, x, y, w, Component.translatable("screen.noirm.eyes.wheel.picture", picture + 1), 0xFFE2D6BE);
        y = Ui.wrap(g, font, Component.translatable("rinnegan.noirm.wheel." + picture).withStyle(ChatFormatting.ITALIC), x, y, w, bottom, Theme.TEXT) + 6;
        if (has) {
            Ui.wrap(g, font, Component.translatable("screen.noirm.eyes.wheel.over", Component.translatable("path.noirm." + path.key())), x, y, w, bottom, Theme.TEXT_DIM);
        }
    }

    private static void whole(GuiGraphics g, Font font, int x, int y, int w, int bottom, RinnePackets.State state) {
        y = title(g, font, x, y, w, Component.translatable("screen.noirm.eyes.wheel." + state.which().key()), 0xFFCDBEFF);
        y = Ui.wrap(g, font, Component.translatable("screen.noirm.eyes.wheel." + state.which().key() + ".text"), x, y, w, bottom, Theme.TEXT_DIM) + 5;
        float all = 0;
        for (RinnePath path : RinnePath.values()) {
            all += grown(path) / RinnePath.values().length;
        }
        g.drawString(font, Component.translatable("screen.noirm.eyes.wheel.round", Math.round(all * 100)), x, y, Theme.TEXT_DIM, false);
        Ui.bar(g, x, y + 11, w, 4, all, 0xFFB9A4FF);
        y += 22;
        if (state.which() == RinneData.Eyes.BOTH) {
            y = Ui.wrap(g, font, Component.translatable("screen.noirm.path_wheel.own.shades", PathWheel.FIRST.getTranslatedKeyMessage()), x, y, w, bottom, Theme.TEXT) + 4;
            y = Ui.wrap(g, font, Component.translatable("screen.noirm.path_wheel.own.stars", PathWheel.SECOND.getTranslatedKeyMessage()), x, y, w, bottom, Theme.TEXT) + 4;
        } else if (state.which() == RinneData.Eyes.ONE) {
            y = Ui.wrap(g, font, Component.translatable("screen.noirm.path_wheel.own.one", PathWheel.FIRST.getTranslatedKeyMessage(), ClientRinne.trades()), x, y, w, bottom, Theme.TEXT) + 4;
            y = Ui.wrap(g, font, Component.translatable("screen.noirm.path_wheel.own.door", PathWheel.SECOND.getTranslatedKeyMessage()), x, y, w, bottom, Theme.TEXT) + 4;
        }
        Ui.wrap(g, font, Component.translatable("screen.noirm.eyes.wheel.point").withStyle(ChatFormatting.ITALIC), x, y + 2, w, bottom, Theme.TEXT_FAINT);
    }

    private static void coming(GuiGraphics g, Font font, int x, int y, int w, int bottom, RinnePackets.State state, int dreamt) {
        y = title(g, font, x, y, w, Component.translatable("screen.noirm.eyes.wheel.coming"), 0xFFCDBEFF);
        y = Ui.wrap(g, font, Component.translatable("screen.noirm.eyes.wheel.dreamt", dreamt), x, y, w, bottom, Theme.TEXT) + 5;
        Ui.wrap(g, font, Component.translatable("screen.noirm.eyes.wheel.wait").withStyle(ChatFormatting.ITALIC), x, y, w, bottom, Theme.TEXT_FAINT);
    }
}
