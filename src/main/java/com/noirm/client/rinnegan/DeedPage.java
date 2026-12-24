package com.noirm.client.rinnegan;

import com.noirm.client.eyes.IrisArt;
import com.noirm.client.ui.HoverTracker;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.rinnegan.RinneDeed;
import com.noirm.rinnegan.RinneScreens;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.List;

/** What has been done with these eyes, counted; the name people gave whoever wears them; and the places that carry it. */
public final class DeedPage implements RinnePage {
    private static final int[] SIGNS = {Signs.GREAT, Signs.PUSH, Signs.WHEEL, Signs.PULL, Signs.READ, Signs.SOUL, Signs.DRINK, Signs.ARMS, Signs.JUDGED, Signs.WARM, Signs.WAKE, Signs.STAR, Signs.MOON, Signs.EYE};
    private static final int[] TINTS = {0xFFB9A4FF, 0xFFB9A4FF, 0xFFE05A5A, 0xFFB9A4FF, 0xFF9ED8FF, 0xFF9ED8FF, 0xFFFFC46A, 0xFFFF8A6A, 0xFFE0A05A, 0xFFE0A05A, 0xFFF1EBFF, 0xFFFFC98A, 0xFFCDBEFF, 0xFFE05A5A};
    private static List<Component> words = List.of();
    private int scroll;

    static void named(RinneScreens.Roster roster) {
        words = roster.words();
        BeastPage.told(roster);
    }

    /** The name they have earned, or null. */
    static Component earned() {
        return words.isEmpty() || words.get(0).getString().isEmpty() ? null : words.get(0);
    }

    @Override
    public void render(RinneScreen s, GuiGraphics g, int x, int y, int w, int h, int mx, int my, float time) {
        Font font = s.font();
        int[] deeds = SixPage.deeds();
        int side = Math.min(190, Math.round(w * 0.34f)), gw = w - side - 8, n = RinneDeed.values().length, cols = gw > 320 ? 3 : 2, rows = Mth.positiveCeilDiv(n, cols), cw = gw / cols, ch = Math.min(44, h / rows);
        float small = Ui.smallScale();
        for (int i = 0; i < n; i++) {
            int px = x + i % cols * cw, py = y + i / cols * ch, much = i < deeds.length ? deeds[i] : 0;
            float hv = s.hover.get(HoverTracker.key(6, i), mx, my, px, py, cw - 4, ch - 4);
            RinneScreen.plate(g, px, py, cw - 4, ch - 4, TINTS[i], much > 0 ? 0.25f + 0.5f * hv : 0.3f * hv);
            float size = Math.min(ch - 10, 26);
            IrisArt.halo(g, px + 4 + size / 2, py + (ch - 4) / 2f, 0, size * 0.62f, 0xFF0A0716, 0xFF0A0716, 1f);
            Signs.draw(g, SIGNS[i], px + 4 + size / 2, py + (ch - 4) / 2f, size, much > 0 ? Theme.mix(TINTS[i], 0xFFFFFFFF, 0.35f) : 0xFF4A4266, 1f);
            int tx = Math.round(px + size + 11);
            g.drawString(font, String.valueOf(much), tx, py + (ch - 4) / 2 - 9, much > 0 ? 0xFFFFFFFF : 0xFF6B618A, true);
            RinneScreen.small(g, font, Component.translatable("deed.noirm." + RinneDeed.byId(i).key()), tx, py + (ch - 4) / 2 + 2, px + cw - 8 - tx, py + ch - 3, much > 0 ? 0xFFB9AED2 : 0xFF6B618A);
        }
        int sx = x + w - side, ty = y;
        RinneScreen.plate(g, sx, y, side, h, RinneScreen.TINT, 0.1f);
        Component name = earned();
        ty = Ui.wrap(g, font, Component.translatable("screen.noirm.rinne.deeds.name"), sx + 8, ty + 8, side - 16, y + h, 0xFF8E82AE);
        ty = Ui.wrap(g, font, name == null ? Component.translatable("screen.noirm.rinne.deeds.no_name") : name, sx + 8, ty + 1, side - 16, ty + 32, name == null ? 0xFF8E82AE : 0xFFFFFFFF) + 6;
        Ui.hairline(g, sx + 8, ty, side - 16);
        ty = Ui.wrap(g, font, Component.translatable("screen.noirm.rinne.deeds.places"), sx + 8, ty + 6, side - 16, y + h, 0xFF8E82AE) + 1;
        int rowsLeft = Math.max(1, (y + h - 6 - ty) / 20), all = Math.max(0, words.size() - 1);
        scroll = Mth.clamp(scroll, 0, Math.max(0, all - rowsLeft));
        if (all == 0) {
            RinneScreen.small(g, font, Component.translatable("screen.noirm.rinne.deeds.no_places"), sx + 8, ty, side - 16, y + h - 6, 0xFF8E82AE);
        }
        for (int i = 0; i < rowsLeft && scroll + i < all; i++) {
            RinneScreen.small(g, font, words.get(1 + scroll + i), sx + 8, ty + i * 20, side - 18, ty + i * 20 + 18, 0xFFD8CFEA);
        }
        Ui.scrollbar(g, sx + side - 5, ty, rowsLeft * 20, scroll, rowsLeft, all, 0xFF8A7CB4);
    }

    @Override
    public void scroll(double mx, double my, double delta) {
        scroll -= (int) Math.signum(delta);
    }
}
