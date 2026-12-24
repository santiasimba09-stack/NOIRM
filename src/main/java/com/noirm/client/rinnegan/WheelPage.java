package com.noirm.client.rinnegan;

import com.noirm.client.eyes.IrisArt;
import com.noirm.client.ui.Anim;
import com.noirm.client.ui.HoverTracker;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.rinnegan.RinneData;
import com.noirm.rinnegan.RinneMastery;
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
        g.fill(x, y, x + w, y + h, 0xFF0C0917);
        draw(g, font, x, y, w, h, mx, my, null);
    }

    /** The page as the Rinnegan's own screen shows it: a click keeps a path open, and beside it stand its five rings and what each one gives. */
    static final class Mastered implements RinnePage {
        private RinnePath kept;

        @Override
        public void render(RinneScreen s, GuiGraphics g, int x, int y, int w, int h, int mx, int my, float time) {
            RinnePath over = draw(g, s.font(), x, y, w, h, mx, my, kept == null ? ClientRinne.path() : kept);
            if (over != null) {
                s.hits.add(new RinneScreen.Hit(x, y, w, h, () -> kept = over, () -> kept = null, null));
            }
        }
    }

    private static RinnePath draw(GuiGraphics g, Font font, int x, int y, int w, int h, int mx, int my, RinnePath kept) {
        RinnePackets.State state = ClientRinne.state();
        boolean has = state.which() != RinneData.Eyes.NONE;
        float time = Anim.now() % 1000000 / 1000f, rim = Math.min(w * 0.27f, h * 0.485f), r = rim / 1.25f, cx = x + rim + 4, cy = y + h / 2f;
        float dx = mx - cx, dy = my - cy, far = Mth.sqrt(dx * dx + dy * dy), at = (float) ((Mth.atan2(dy, dx) + Mth.HALF_PI + Mth.TWO_PI) % Mth.TWO_PI);
        RinnePath over = !has || far > r ? null : far < r * 0.31f ? RinnePath.OUTER : RinnePath.byId((int) ((at + Mth.PI / 6) % Mth.TWO_PI / (Mth.PI / 3)));
        int picture = far > r * 1.015f && far < r * 1.25f ? (int) (at / (Mth.PI / 6)) % 12 : -1, dreamt = dreamt();
        if (picture >= dreamt) {
            picture = -1;
        }
        IrisArt.halo(g, cx, cy, r * 0.9f, r * 1.42f, 0x30B9A4FF, 0x00B9A4FF, 1f);
        for (RinnePath path : RinnePath.values()) {
            if (path != RinnePath.OUTER) {
                wedge(g, font, cx, cy, r, path, over == path || over == null && kept == path, has);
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
        } else if (over != null || kept != null) {
            path(g, font, tx, kept == null ? y + 10 : y + 2, tw, bottom, over != null ? over : kept);
        } else if (has) {
            whole(g, font, tx, y + 10, tw, bottom, state);
        } else {
            coming(g, font, tx, y + 10, tw, bottom, state, dreamt);
        }
        return over;
    }

    private static void wedge(GuiGraphics g, Font font, float cx, float cy, float r, RinnePath path, boolean on, boolean has) {
        float lift = HOVER.get(path.ordinal(), on), mid = RinneArt.angle(path), half = Mth.PI / 6 - 0.02f, grown = has ? grown(path) : 0;
        int tint = 0xFF000000 | path.color();
        IrisArt.wedge(g, cx, cy, r * 0.335f, r * 0.985f, mid - half, mid + half, Theme.mix(0xFF15102A, tint, has ? 0.05f + 0.22f * lift : 0), Theme.mix(0xFF0E0A1C, tint, has ? 0.10f + 0.26f * lift : 0.03f), 1f);
        float in = r * 0.335f, out = r * 0.985f;
        if (grown > 0) { // filled from the middle out, ring after ring, as far as it is known
            float to = Mth.lerp(grown, in, out);
            IrisArt.wedge(g, cx, cy, in, to, mid - half, mid + half, Theme.mix(0xFF15102A, tint, 0.18f + 0.15f * lift), Theme.mix(0xFF15102A, tint, 0.50f + 0.20f * lift), 0.95f);
            IrisArt.wedge(g, cx, cy, to - r * 0.012f, to, mid - half, mid + half, tint, tint, 0.9f);
        }
        for (int k = 1; has && k <= RinneMastery.RINGS.length; k++) {
            float at = Mth.lerp(k / (float) RinneMastery.RINGS.length, in, out);
            boolean whole = grown * RinneMastery.RINGS.length + 1e-3f >= k;
            IrisArt.wedge(g, cx, cy, at - r * (whole ? 0.010f : 0.004f), at, mid - half, mid + half, whole ? Theme.mix(tint, 0xFFFFFFFF, 0.5f) : 0x508A7CB4, whole ? Theme.mix(tint, 0xFFFFFFFF, 0.5f) : 0x508A7CB4, 1f);
        }
        if (has) {
            float px = cx + Mth.cos(mid) * r * 0.66f, py = cy + Mth.sin(mid) * r * 0.66f, scale = Math.max(1f, Math.round(r / 34f * 2) / 2f);
            IrisArt.halo(g, px, py - 3, 0, 13 * scale, 0x900A0716, 0x000A0716, 1f);
            Signs.draw(g, Signs.of(path), px, py - 5, 15 * scale * (1 + 0.10f * lift), Theme.mix(tint, 0xFFFFFFFF, 0.6f + 0.4f * lift), 1f);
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

    /** A path, how far it has come, and its five rings: what each has given or will. */
    private static void path(GuiGraphics g, Font font, int x, int y, int w, int bottom, RinnePath path) {
        String key = "path.noirm." + path.key();
        int tint = Theme.mix(0xFF000000 | path.color(), 0xFFFFFFFF, 0.25f), rings = ClientRinne.rings(path), all = RinneMastery.RINGS.length;
        y = title(g, font, x, y, w, Component.translatable(key), tint);
        int learnt = ClientRinne.state().learnt(path), from = rings == 0 ? 0 : RinneMastery.RINGS[rings - 1] * 10, to = RinneMastery.RINGS[Math.min(rings, all - 1)] * 10;
        Component line = rings >= all ? Component.translatable("screen.noirm.rinne.wheel.whole") : Component.translatable("screen.noirm.rinne.wheel.next", rings + 1, Mth.ceil((to - learnt) / 10f));
        y = RinneScreen.small(g, font, line, x, y, w, bottom, Theme.TEXT_DIM) + 2;
        int each = (w - 4 * (all - 1)) / all;
        for (int i = 0; i < all; i++) { // five pieces, one for each ring
            float full = i < rings ? 1f : i == rings ? Mth.clamp((learnt - from) / (float) Math.max(1, to - from), 0f, 1f) : 0f;
            Ui.bar(g, x + i * (each + 4), y, each, 4, full, tint);
        }
        y += 11;
        for (int i = 1; i <= all; i++) {
            boolean has = i <= rings, next = i == rings + 1;
            float py = y + 5;
            IrisArt.halo(g, x + 5, py, 0, 5.2f, has ? Theme.mix(tint, 0xFFFFFFFF, 0.3f) : 0xFF1B1430, has ? tint : 0xFF1B1430, 1f);
            for (int k = 0; k < Math.min(i, 3); k++) {
                RinneArt.ring(g, x + 5, py, 5.2f - 1.8f * k, 0.6f, i + k, 0, has ? 0xFF150D2B : next ? tint : 0xFF4A4266, 1f);
            }
            y = Math.max(y + 11, RinneScreen.small(g, font, Component.translatable(key + ".ring" + i), x + 15, y + 1, w - 15, bottom, has ? 0xFFF0EAFB : next ? 0xFFB9AED2 : 0xFF756B92)) + 3;
        }
        Ui.hairline(g, x, y, w);
        y += 5;
        for (int which = 0; which < 2; which++) {
            var button = which == 0 ? PathWheel.FIRST : PathWheel.SECOND;
            int rest = ClientRinne.restTicks(path, which), kx = x + RinneScreen.cap(g, font, button, x, y) + 4;
            CentreView.mouse(g, kx, y, which, tint, 1f);
            Component does = Component.translatable(key + (which == 0 ? ".first" : ".second"));
            y = Math.max(y + 13, RinneScreen.small(g, font, rest > 0 ? does.copy().append("  " + Mth.ceil(rest / 20f) + "s") : does, kx + 12, y + 1, w - (kx + 12 - x), bottom, rest > 0 ? Theme.TEXT_DIM : Theme.TEXT)) + 2;
        }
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
