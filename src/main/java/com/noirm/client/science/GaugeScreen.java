package com.noirm.client.science;

import com.noirm.bounty.NinjaClass;
import com.noirm.science.ChakraGauge;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.Locale;

/**
 * The chakra gauge's hologram (docs/WAVE_SCIENCE.md): a heptagon radar chart of the seven stats on the left (rings at
 * the drill cap and the sim cap, the shape growing out as it opens), and on the right the reading: who, their class and
 * power, then each stat's value; for yourself also its XP to the next point, growth, boost and what still teaches it.
 * Chakra, regen, cost and strain cuts and running boosts underneath.
 */
public class GaugeScreen extends Screen {
    private static final String[] SHORT = {"TAI", "SPD", "VIT", "RES", "DUR", "CTL", "WIL"};
    private static final int[] CAP_COLORS = {HoloUi.GREEN, HoloUi.CYAN, HoloUi.AMBER, HoloUi.PINK};

    /** Where the bars start, after a stat's name and value. */
    private static final int BAR_X = 110;

    private final ChakraGauge.Reading reading;
    private float age;

    public GaugeScreen(ChakraGauge.Reading reading) {
        super(Component.translatable("screen.noirm.gauge"));
        this.reading = reading;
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
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float t = age + partialTick;
        g.fill(0, 0, width, height, HoloUi.alpha(0xE0010408, HoloUi.ease(t, 0, 6)));
        int pw = Math.min(430, width - 20), ph = Math.min(250, height - 20);
        int px = (width - pw) / 2, py = (height - ph) / 2;
        float open = HoloUi.ease(t, 0, 10);
        HoloUi.panel(g, px, py, pw, ph, t, open);
        if (open < 0.95f) {
            return;
        }
        float reveal = HoloUi.ease(t, 8, 30);
        // Header.
        String head = Component.translatable("screen.noirm.gauge.head").getString().toUpperCase(Locale.ROOT);
        HoloUi.glowText(g, font, HoloUi.decode(head, reveal * 1.5f, 3), px + 8, py + 6, HoloUi.CYAN);
        Component era = Component.translatable(reading.modern() ? "screen.noirm.gauge.modern" : "screen.noirm.gauge.classic");
        g.drawString(font, era, px + pw - 8 - font.width(era), py + 6, HoloUi.CYAN_DIM, false);
        g.fill(px + 6, py + 17, px + pw - 6, py + 18, HoloUi.CYAN_FAINT);

        int chartSize = Math.min(ph - 92, 150);
        radar(g, px + 14 + chartSize / 2f + 10, py + 28 + chartSize / 2f + 6, chartSize / 2f, t);

        int rx = px + chartSize + 46, ry = py + 24, rw = pw - (rx - px) - 10;
        String name = reading.name().getString();
        HoloUi.glowText(g, font, HoloUi.decode(name, reveal * 1.3f, 11), rx, ry, HoloUi.WHITE);
        Component tag = NinjaClass.tag(reading.classCode());
        int tx = rx + font.width(name) + 6;
        HoloUi.chip(g, font, tag, tx, ry - 1, HoloUi.GOLD);
        String power = Component.translatable(reading.self() ? "screen.noirm.gauge.power_self" : "screen.noirm.gauge.power",
                Math.round(reading.power()), String.format(Locale.ROOT, "%.2f", reading.ratio())).getString();
        g.drawString(font, HoloUi.decode(power, reveal * 1.2f, 17), rx, ry + 12, HoloUi.CYAN_DIM, false);

        int rowY = ry + 28;
        for (int i = 0; i < reading.rows().size(); i++) {
            ChakraGauge.Row row = reading.rows().get(i);
            float rowReveal = HoloUi.ease(t, 14 + i * 3, 10);
            if (rowReveal <= 0) {
                continue;
            }
            int y = rowY + i * 18;
            String label = Component.translatable("stat.noirm." + row.key().toLowerCase(Locale.ROOT)).getString();
            String value = row.known() ? String.format(Locale.ROOT, "%.1f", row.value()) : "??";
            com.noirm.client.ui.Ui.text(g, font, Component.literal(HoloUi.decode(label, rowReveal, i)), rx, y, BAR_X - 10 - font.width(value),
                    HoloUi.alpha(HoloUi.WHITE, rowReveal));
            g.drawString(font, value, rx + BAR_X - 6 - font.width(value), y, HoloUi.alpha(HoloUi.CYAN, rowReveal), false);
            if (reading.self()) {
                float frac = row.toNext() <= 0 ? 1f : row.xp() / row.toNext();
                HoloUi.bar(g, rx + BAR_X, y + 2, Math.max(30, rw - BAR_X - 60), 4, frac * rowReveal, CAP_COLORS[Mth.clamp(row.cap(), 0, 3)], t + i * 7);
                String extra = String.format(Locale.ROOT, "×%.2f", row.growth() * row.boost());
                g.drawString(font, extra, rx + rw - 56, y - 1, row.boost() > 1.001f ? HoloUi.GOLD : HoloUi.CYAN_DIM, false);
                Component cap = Component.translatable("screen.noirm.gauge.cap." + row.cap());
                g.pose().pushPose();
                g.pose().translate(rx + rw - 22, y, 0);
                g.pose().scale(0.6f, 0.6f, 1f);
                HoloUi.chip(g, font, cap, 0, 0, CAP_COLORS[Mth.clamp(row.cap(), 0, 3)]);
                g.pose().popPose();
                String xp = Math.round(row.xp()) + "/" + Math.round(row.toNext());
                g.pose().pushPose();
                g.pose().translate(rx + BAR_X, y + 8, 0);
                g.pose().scale(0.6f, 0.6f, 1f);
                g.drawString(font, xp, 0, 0, HoloUi.CYAN_DIM, false);
                g.pose().popPose();
            } else {
                float bar = row.known() ? row.value() / 100f : 0.15f + 0.1f * Mth.sin(t * 0.3f + i);
                HoloUi.bar(g, rx + BAR_X, y + 2, Math.max(30, rw - BAR_X), 4, bar * rowReveal, row.known() ? HoloUi.CYAN : HoloUi.PINK, t + i * 7);
            }
        }

        // Chakra and boosts, along the bottom.
        int by = py + ph - 34;
        g.fill(px + 6, by - 4, px + pw - 6, by - 3, HoloUi.CYAN_FAINT);
        if (reading.self() || reading.maxChakra() > 0) {
            g.drawString(font, Component.translatable("screen.noirm.gauge.chakra", Math.round(reading.chakra()), Math.round(reading.maxChakra())),
                    px + 10, by, HoloUi.WHITE, false);
            HoloUi.bar(g, px + 10, by + 11, 150, 5, reading.maxChakra() <= 0 ? 0 : reading.chakra() / reading.maxChakra() * reveal, 0xFF4A90F0, t);
            g.drawString(font, Component.translatable("screen.noirm.gauge.cuts", String.format(Locale.ROOT, "%.1f", reading.regen()),
                    Math.round(reading.costCut() * 100), Math.round(reading.strainCut() * 100)), px + 170, by + 1, HoloUi.CYAN_DIM, false);
        }
        int bx = px + 170, bline = by + 12;
        for (int i = 0; i < Math.min(2, reading.boosts().size()); i++) {
            g.drawString(font, reading.boosts().get(i), bx, bline + i * 9, HoloUi.GOLD, false);
        }
        g.drawString(font, Component.translatable("screen.noirm.close_hint"), px + pw - 8 - font.width(Component.translatable("screen.noirm.close_hint")),
                py + ph - 11, HoloUi.alpha(HoloUi.CYAN_DIM, 0.7f), false);
    }

    /** The heptagon: rings at 25/50/75/100, the drill and sim caps dashed, the stats' shape, pulsing vertices. */
    private void radar(GuiGraphics g, float cx, float cy, float r, float t) {
        int n = ChakraGauge.STATS.length;
        float grow = HoloUi.ease(t, 10, 26);
        float max = 100f;
        for (ChakraGauge.Row row : reading.rows()) {
            if (row.known()) {
                max = Math.max(max, row.value());
            }
        }
        float[] ax = new float[n], ay = new float[n];
        for (int i = 0; i < n; i++) {
            float a = -Mth.HALF_PI + i * Mth.TWO_PI / n + (1 - grow) * 0.6f;
            ax[i] = Mth.cos(a);
            ay[i] = Mth.sin(a);
        }
        // Rings.
        for (int k = 1; k <= 4; k++) {
            float rr = r * k / 4f * grow;
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                HoloUi.line(g, cx + ax[i] * rr, cy + ay[i] * rr, cx + ax[j] * rr, cy + ay[j] * rr, 1f, HoloUi.alpha(HoloUi.CYAN_DIM, 0.45f));
            }
        }
        // Cap rings: drill (green) and sim (cyan), dashed.
        float[] caps = {com.noirm.training.TrainingSystem.DRILL_CAP, com.noirm.science.Simulator.CAP};
        int[] capCol = {HoloUi.GREEN, HoloUi.CYAN};
        for (int c = 0; c < caps.length; c++) {
            float rr = r * caps[c] / max * grow;
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                for (int d = 0; d < 6; d += 2) {
                    float f0 = d / 6f, f1 = (d + 1) / 6f;
                    HoloUi.line(g, cx + Mth.lerp(f0, ax[i], ax[j]) * rr, cy + Mth.lerp(f0, ay[i], ay[j]) * rr,
                            cx + Mth.lerp(f1, ax[i], ax[j]) * rr, cy + Mth.lerp(f1, ay[i], ay[j]) * rr, 1f, HoloUi.alpha(capCol[c], 0.55f));
                }
            }
        }
        // Axes and labels.
        for (int i = 0; i < n; i++) {
            HoloUi.line(g, cx, cy, cx + ax[i] * r * grow, cy + ay[i] * r * grow, 1f, HoloUi.alpha(HoloUi.CYAN_DIM, 0.6f));
            String label = SHORT[i];
            float lx = cx + ax[i] * (r + 12), ly = cy + ay[i] * (r + 10);
            g.drawString(font, label, (int) (lx - font.width(label) / 2f), (int) (ly - 4), HoloUi.alpha(HoloUi.WHITE, grow), false);
        }
        // The shape.
        float[] xs = new float[n], ys = new float[n];
        for (int i = 0; i < n; i++) {
            ChakraGauge.Row row = i < reading.rows().size() ? reading.rows().get(i) : null;
            float v = row == null ? 0 : row.known() ? row.value() / max : 0.12f + 0.06f * Mth.sin(t * 0.4f + i * 1.7f);
            float wobble = 1 + 0.015f * Mth.sin(t * 0.2f + i);
            xs[i] = cx + ax[i] * r * v * grow * wobble;
            ys[i] = cy + ay[i] * r * v * grow * wobble;
        }
        HoloUi.fan(g, cx, cy, xs, ys, 0x504FE8FF, 0x302A9CFF);
        for (int i = 0; i < n; i++) {
            int j = (i + 1) % n;
            HoloUi.glowLine(g, xs[i], ys[i], xs[j], ys[j], HoloUi.CYAN);
        }
        for (int i = 0; i < n; i++) {
            float pulse = 2f + 0.8f * Mth.sin(t * 0.25f + i);
            HoloUi.dot(g, xs[i], ys[i], pulse + 2, 0x904FE8FF);
            HoloUi.diamond(g, xs[i], ys[i], 2f, HoloUi.WHITE);
        }
        HoloUi.dot(g, cx, cy, 4 + Mth.sin(t * 0.3f), 0xA0FFFFFF);
    }
}
