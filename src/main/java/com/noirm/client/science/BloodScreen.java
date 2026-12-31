package com.noirm.client.science;

import com.noirm.Noirm;
import com.noirm.client.ui.Theme;
import com.noirm.science.ChakraGauge;
import com.noirm.science.PotentialScan;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/** Blood paper, read: the drop runs out into the sheet and writes what somebody was born with, line after line (0.66.0). */
public class BloodScreen extends Screen {
    private static final ResourceLocation SHEET = Noirm.id("textures/gui/gym/blood.png");
    private static final int W = 300, H = 236;

    private record Row(FormattedCharSequence text, int color, boolean head) {}

    private final PotentialScan.Result result;
    private final Paper paper = new Paper();
    private final List<Row> rows = new ArrayList<>();
    private float age;
    private int scroll;

    public BloodScreen(PotentialScan.Result result) {
        super(Component.translatable("screen.noirm.scan"));
        this.result = result;
    }

    @Override
    protected void init() {
        rows.clear();
        String section = "";
        for (PotentialScan.Line line : result.lines()) {
            if (!line.section().equals(section)) {
                section = line.section();
                rows.add(new Row(Component.translatable("screen.noirm.scan.section." + section).getVisualOrderText(), Paper.INK, true));
            }
            int color = Theme.mix(0xFF000000 | line.color(), Paper.INK, 0.62f); // the colours were made for a dark screen
            font.split(Component.literal(line.text().getString()), 150).forEach(s -> rows.add(new Row(s, color, false)));
        }
    }

    @Override
    public void tick() {
        age += 1;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        float t = age + partial;
        int x0 = (width - W) / 2, y0 = Math.max(2, (height - H) / 2);
        g.fill(0, 0, width, height, Theme.alpha(0xFF0A0706, 0.55f * Mth.clamp(t / 6f, 0f, 1f)));
        g.blit(SHEET, x0, y0, 0, 0, W, H, W, H);
        // the grade, in the drop
        float in = Mth.clamp((t - 6f) / 14f, 0f, 1f);
        g.pose().pushPose();
        g.pose().translate(x0 + 54, y0 + 50, 0);
        g.pose().scale(4f, 4f, 1f);
        paper.write(g, result.grade(), -font.width(result.grade()) / 2f + 0.5f, -4, Theme.alpha(0xFFF4E6D2, in));
        g.pose().popPose();
        // how fast each thing grows in them
        int y = y0 + 100;
        for (int i = 0; i < Math.min(ChakraGauge.STATS.length, result.growth().length); i++, y += 17) {
            float k = Mth.clamp((t - 14f - i * 3f) / 12f, 0f, 1f), grows = result.growth()[i];
            int color = grows >= 1.15f ? Paper.RED : grows < 0.95f ? Paper.FADED : Paper.INK;
            paper.write(g, paper.fit(Component.translatable("stat.noirm." + ChakraGauge.STATS[i].toLowerCase(Locale.ROOT)).getString(), 62), x0 + 18, y, Theme.alpha(color, k));
            String much = String.format(Locale.ROOT, "×%.2f", grows);
            paper.write(g, much, x0 + 108 - font.width(much), y, Theme.alpha(color, k));
            paper.bar(g, x0 + 18, y + 9, 90, (grows - 0.5f) / 1.5f * k, Theme.alpha(color, 0.75f * k));
        }
        // what the blood says
        int per = (H - 36) / 10, x = x0 + 126;
        scroll = Mth.clamp(scroll, 0, Math.max(0, rows.size() - per));
        for (int i = scroll; i < Math.min(rows.size(), scroll + per); i++) {
            Row row = rows.get(i);
            float k = Mth.clamp((t - 18f - i * 2f) / 8f, 0f, 1f);
            if (k <= 0.03f) {
                continue;
            }
            int ry = y0 + 18 + (i - scroll) * 10;
            g.drawString(font, row.text, x + (row.head ? 0 : 5), ry, Theme.alpha(row.color, k), false);
            if (row.head) {
                paper.stroke(g, x + font.width(row.text) + 4, ry + 4, 150 - font.width(row.text) - 4, Theme.alpha(Paper.INK, k));
            }
        }
        if (rows.size() > per) {
            int h = per * 10, bar = Math.max(8, h * per / rows.size()), at = y0 + 18 + (h - bar) * scroll / (rows.size() - per);
            g.fill(x0 + W - 14, at, x0 + W - 13, at + bar, Paper.FADED);
        }
        super.render(g, mouseX, mouseY, partial);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double delta) {
        scroll -= (int) Math.signum(delta);
        return true;
    }
}
