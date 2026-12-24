package com.noirm.client.creator;

import com.noirm.client.run.ClientRun;
import com.noirm.run.RunSettings;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;

import java.util.ArrayList;
import java.util.List;

/** The first step: the world you are born into, how often fate lets you ask again, and whether you take your time. */
final class WorldPage extends FatePage {
    WorldPage(CreatorScreen screen) {
        super(screen);
    }

    @Override
    void draw(Pad p, int x, int y, int w, int h) {
        GuiGraphics g = p.g;
        RunSettings run = ClientRun.settings();
        int bottom = y + h - 12;
        y = heading(p, "step.world", Component.translatable("creator.noirm.world.title"), x, y, w);
        // the age, written large
        Signs.draw(g, "era." + run.era().key(), x - 4, y - 2, 62, Desk.alpha(Desk.INK, Math.min(1f, open * 1.3f)));
        int tx = x + 64;
        int tw = w - 64;
        Desk.scaled(g, p.font, Desk.fit(p.font, Component.translatable("run.noirm.era." + run.era().key()).getString(), Math.round(tw / 1.25f)), tx, y + 4, 1.25f, Desk.INK, false);
        int ly = y + 19;
        ly = line(p, "run.noirm.storyteller." + run.storyteller().key() + ".by", "run.noirm.storyteller." + run.storyteller().key() + ".desc", tx, ly, tw);
        ly = line(p, "run.noirm.canon." + run.canon().key(), "run.noirm.canon." + run.canon().key() + ".desc", tx, ly, tw);
        line(p, "run.noirm.preset." + run.preset().key(), "run.noirm.preset." + run.preset().key() + ".desc", tx, ly, tw);
        y += 66;
        // its rules
        List<RunSettings.Rule> rules = new ArrayList<>(run.rules());
        for (RunSettings.Rule rule : rules) {
            Desk.icon(g, "star", x + 1, y, 8, Desk.RED);
            Component name = Component.translatable("run.noirm.rule." + rule.key());
            Desk.ink(g, p.font, name, x + 13, y, w - 13, Desk.RED);
            p.area(x, y - 1, w, 11, null, name, Component.translatable("run.noirm.rule." + rule.key() + ".desc"));
            y += 12;
        }
        Desk.draw(g, "line", x, y + 1, w, 3, 0x605A3A22);
        y += 9;
        // how often fate can be asked again
        g.drawString(p.font, Component.translatable("creator.noirm.world.rerolls"), x, y, Desk.INK, false);
        y += 13;
        RunSettings.Part[] parts = RunSettings.Part.values();
        int n = parts.length + (run.shared() > 0 ? 1 : 0);
        int step = w / n;
        for (int i = 0; i < n; i++) {
            boolean shared = i == parts.length;
            String key = shared ? "shared" : parts[i].key();
            int cx = x + step * i + step / 2;
            String sign = shared ? "card" : switch (parts[i]) {
                case CLAN -> "you.clan";
                case GIFTS -> "you.gifts";
                case ORIGIN -> "origin.clan_heir";
                case BIRTH -> "step.birth";
            };
            Signs.draw(g, sign, cx - 19, y, 19, Desk.INK_DIM);
            Desk.scaled(g, p.font, "" + (shared ? run.shared() : run.rolls(parts[i])), cx + 3, y + 4, 1.5f, shared ? Desk.GOLD_INK : Desk.RED, false);
            Desk.centred(g, p.font, Desk.fit(p.font, Component.translatable("creator.noirm.world.pool." + key).getString(), step - 2), cx, y + 21, Desk.INK_DIM, false);
            p.area(cx - step / 2, y, step, 30, null, Component.translatable("creator.noirm.world.pool." + key + ".tip"));
        }
        y += 34;
        if (run.pity()) {
            y = Desk.words(g, p.font, Component.translatable("creator.noirm.world.pity"), x, y, w, Desk.INK_FAINT);
        }
        // the two ways through
        int sh = 42;
        int sy = bottom - sh * 2 - 4;
        way(p, "slow", "step.birth", x, sy, w, sh, () -> screen.go(CreatorScreen.Step.BIRTH));
        way(p, "quick", "quick", x, sy + sh + 4, w, sh, screen::quick);
    }

    private int line(Pad p, String key, String tip, int x, int y, int w) {
        Desk.ink(p.g, p.font, Component.translatable(key), x, y, w, Desk.INK_DIM);
        p.area(x, y - 1, w, 11, null, Component.translatable(tip));
        return y + 12;
    }

    private void way(Pad p, String id, String sign, int x, int y, int w, int h, Runnable click) {
        strip(p, "way_" + id, x, y, w, h, false, click);
        float a = p.glow("way_ink" + id, p.over(x, y, w, h));
        Signs.draw(p.g, sign, x + 8, y + 6, 28, a > 0.5f ? Desk.RED : Desk.INK);
        p.g.drawString(p.font, Component.translatable("creator.noirm.world." + id), x + 44, y + 7, a > 0.5f ? Desk.RED : Desk.INK, false);
        Desk.words(p.g, p.font, Component.translatable("creator.noirm.world." + id + ".desc"), x + 44, y + 18, w - 52, Desk.INK_DIM);
    }
}
