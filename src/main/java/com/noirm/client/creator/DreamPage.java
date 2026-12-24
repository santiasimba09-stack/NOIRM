package com.noirm.client.creator;

import com.noirm.creator.Dreams;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

/** What you want from your life. */
final class DreamPage extends FatePage {
    private String over = "";

    DreamPage(CreatorScreen screen) {
        super(screen);
    }

    @Override
    void draw(Pad p, int x, int y, int w, int h) {
        GuiGraphics g = p.g;
        int bottom = y + h - 12;
        y = heading(p, "step.dream", Component.translatable("creator.noirm.dream.title"), x, y, w);
        y = words(p, Component.translatable("creator.noirm.dream.lead"), x, y - 1, w, Desk.INK_FAINT, open) + 4;
        int gap = 4;
        int tw = (w - gap * 2) / 3;
        int th = 50;
        String resting = "";
        for (int i = 0; i < Dreams.ALL.size(); i++) {
            String id = Dreams.ALL.get(i);
            int tx = x + i % 3 * (tw + gap);
            int ty = y + i / 3 * (th + gap);
            boolean on = id.equals(screen.dream());
            boolean hover = p.over(tx, ty, tw, th);
            float a = p.glow("dream_" + id, hover);
            Desk.nine(g, on ? "tile_chosen" : "tile", tx, ty, tw, th, 8, 1f);
            if (a > 0f && !on) {
                Desk.nine(g, "tile_hover", tx, ty, tw, th, 8, a);
            }
            int size = Math.round(29 + 3 * a);
            int in = Math.round(Math.max(0f, 1f - (open * 1.6f - i * 0.06f)) * 6);
            Signs.draw(g, "dream." + id, tx + tw / 2 - size / 2, ty + 18 - size / 2 + in, size, on ? Desk.RED : Desk.INK);
            Desk.small(g, p.font, Component.translatable("dream.noirm." + id), tx + tw / 2, ty + th - 14, tw - 14, 1, on ? Desk.RED : Desk.INK_DIM);
            if (on) {
                Desk.draw(g, "ring", tx - 3, ty - 3, tw + 6, th + 6);
            }
            if (hover) {
                resting = id;
            }
            p.area(tx, ty, tw, th, () -> {
                screen.dream(id);
                CreatorSounds.brush();
            });
        }
        over = resting;
        y += 3 * (th + gap) + 5;
        String shown = over.isEmpty() ? screen.dream() : over;
        if (!shown.isEmpty()) {
            Desk.centred(g, p.font, "“" + Component.translatable("dream.noirm." + shown + ".title").getString() + "”", x + w / 2, y, Desk.RED, false);
            Desk.words(g, p.font, Component.translatable("dream.noirm." + shown + ".words"), x, y + 13, w, Desk.INK);
        } else {
            words(p, Component.translatable("creator.noirm.dream.none"), x, y, w, Desk.INK_FAINT, 1f);
        }
        if (y + 60 < bottom) {
            words(p, Component.translatable("creator.noirm.dream.note"), x, bottom - 20, w, Desk.INK_FAINT, 1f);
        }
    }
}
