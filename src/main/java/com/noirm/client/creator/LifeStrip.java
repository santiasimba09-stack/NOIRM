package com.noirm.client.creator;

import com.noirm.creator.CreatorPackets;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** The scroll that hangs on the left while fate is told: what is written on it so far. */
final class LifeStrip {
    private final CreatorScreen screen;

    LifeStrip(CreatorScreen screen) {
        this.screen = screen;
    }

    void draw(Pad p, int x, int y, int h) {
        GuiGraphics g = p.g;
        CreatorPackets.State s = screen.state();
        int w = 60;
        g.fill(x + 3, y + 4, x + w + 3, y + h + 2, 0x50000000);
        Desk.nine(g, "strip", x, y, w, h, 6, 1f);
        g.fill(x - 1, y - 3, x + w + 1, y + 3, 0xFF1C1210);
        g.fill(x, y - 2, x + w, y + 2, 0xFF7D5434);
        g.fill(x - 1, y + h - 4, x + w + 1, y + h + 2, 0xFF1C1210);
        g.fill(x, y + h - 3, x + w, y + h + 1, 0xFF7D5434);
        int n = s.origin().isEmpty() ? 4 : 5;
        int step = (h - 12) / n;
        int cx = x + w / 2;
        int iy = y + 8;
        boolean birth = screen.told("birth");
        item(p, "birth", birth ? "birth." + s.birth() : null, null, birth ? Component.translatable("birth.noirm." + s.birth()) : null, cx, iy, step, CreatorScreen.Step.BIRTH);
        iy += step;
        if (n == 5) {
            boolean origin = screen.told("origin");
            item(p, "origin", origin ? "origin." + s.origin() : null, null, origin ? Component.translatable("living.origin." + s.origin()) : null, cx, iy, step, CreatorScreen.Step.CHILDHOOD);
            iy += step;
        }
        boolean clan = screen.told("clan") && screen.roll() != null;
        item(p, "clan", null, clan ? screen.roll().clanId() : null, clan ? Component.literal(screen.roll().clanName()) : null, cx, iy, step, CreatorScreen.Step.YOU);
        iy += step;
        String name = screen.name();
        item(p, "name", name.isEmpty() ? null : "you.name", null, name.isEmpty() ? null : Component.literal(name), cx, iy, step, CreatorScreen.Step.YOU);
        iy += step;
        String dream = screen.dream();
        item(p, "dream", dream.isEmpty() ? null : "dream." + dream, null, dream.isEmpty() ? null : Component.translatable("dream.noirm." + dream), cx, iy, step, CreatorScreen.Step.DREAM);
    }

    private void item(Pad p, String id, String sign, String clan, Component text, int cx, int y, int step, CreatorScreen.Step to) {
        GuiGraphics g = p.g;
        boolean known = text != null;
        float in = p.glow("life_" + id, known);
        float a = p.glow("life_over_" + id, p.over(cx - 28, y, 56, step));
        int size = Math.min(24, step - 16);
        int s = Math.round(size * (1f + 0.6f * Mth.sin(in * Mth.PI)));
        int ink = known ? com.noirm.client.ui.Theme.mix(Desk.INK, Desk.RED, a) : Desk.alpha(Desk.INK_FAINT, 0.5f);
        if (clan != null) {
            Crests.draw(g, clan, cx - s / 2, y + size / 2 - s / 2, s, Desk.RED);
        } else {
            Signs.draw(g, sign == null ? "unknown" : sign, cx - s / 2, y + size / 2 - s / 2, s, ink);
        }
        String words = (known ? text : Component.translatable("creator.noirm.life." + id)).getString();
        Desk.small(g, p.font, Component.literal(words), cx, y + size + 1, 54, step - size >= 20 ? 2 : 1, known ? Desk.INK : Desk.INK_FAINT);
        p.area(cx - 28, y, 56, step, () -> screen.go(to));
    }
}
