package com.noirm.client.science;

import com.noirm.science.ChakraGauge;
import com.noirm.science.PotentialScan;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * The body scanner's readout (docs/WAVE_SCIENCE.md): a turning double helix on the left whose rungs light up in each
 * stat's colour by its growth rate, the potential grade decoding big in the middle, the seven growth bars, and on the
 * right the findings, section by section, typing in (born with, natures, blood, birth, body).
 */
public class ScanScreen extends Screen {
    private static final String[] SHORT = {"TAI", "SPD", "VIT", "RES", "DUR", "CTL", "WIL"};
    private static final int[] STAT_COLORS = {0xFFFF7A5A, 0xFF6AFFB0, 0xFFFF5A9A, 0xFF5A9AFF, 0xFFC8C8D8, 0xFF4FE8FF, 0xFFC08AFF};

    private final PotentialScan.Result result;
    private float age;
    private int scroll;

    public ScanScreen(PotentialScan.Result result) {
        super(Component.translatable("screen.noirm.scan"));
        this.result = result;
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
    public boolean mouseScrolled(double mouseX, double mouseY, double delta) {
        scroll = Math.max(0, scroll - (int) Math.signum(delta));
        return true;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float t = age + partialTick;
        g.fill(0, 0, width, height, HoloUi.alpha(0xA0010408, HoloUi.ease(t, 0, 6)));
        int pw = Math.min(440, width - 20), ph = Math.min(260, height - 20);
        int px = (width - pw) / 2, py = (height - ph) / 2;
        float open = HoloUi.ease(t, 0, 10);
        HoloUi.panel(g, px, py, pw, ph, t, open);
        if (open < 0.95f) {
            return;
        }
        String head = Component.translatable("screen.noirm.scan.head").getString().toUpperCase(Locale.ROOT);
        HoloUi.glowText(g, font, HoloUi.decode(head, HoloUi.ease(t, 8, 20) * 1.4f, 5), px + 8, py + 6, HoloUi.CYAN);
        g.fill(px + 6, py + 17, px + pw - 6, py + 18, HoloUi.CYAN_FAINT);

        // The helix.
        helix(g, px + 34, py + 26, ph - 40, t);

        // The grade.
        float gradeIn = HoloUi.ease(t, 18, 26);
        int gx = px + 104;
        g.drawString(font, Component.translatable("screen.noirm.scan.grade"), gx - 20, py + 28, HoloUi.CYAN_DIM, false);
        String grade = gradeIn < 1 ? HoloUi.decode(result.grade(), gradeIn, (long) (t / 2)) : result.grade();
        int gradeColor = switch (result.grade()) {
            case "S" -> HoloUi.GOLD;
            case "A" -> HoloUi.GREEN;
            case "B" -> HoloUi.CYAN;
            case "C" -> HoloUi.WHITE;
            default -> HoloUi.PINK;
        };
        float pulse = 1f + 0.04f * Mth.sin(t * 0.2f);
        HoloUi.dot(g, gx, py + 66, 26 * gradeIn, HoloUi.alpha(gradeColor, 0.35f));
        HoloUi.arc(g, gx, py + 66, 22, -Mth.HALF_PI, -Mth.HALF_PI + Mth.TWO_PI * gradeIn, 1.5f, gradeColor);
        HoloUi.bigText(g, font, grade, gx, py + 67, 4f * pulse, gradeColor);

        // Growth bars.
        int barsY = py + 102;
        for (int i = 0; i < Math.min(SHORT.length, result.growth().length); i++) {
            float in = HoloUi.ease(t, 22 + i * 2, 12);
            float gr = result.growth()[i];
            int y = barsY + i * 13;
            g.drawString(font, SHORT[i], gx - 34, y, HoloUi.alpha(STAT_COLORS[i], in), false);
            HoloUi.bar(g, gx - 10, y + 2, 50, 4, Mth.clamp((gr - 0.5f) / 1.5f, 0f, 1f) * in, STAT_COLORS[i], t + i * 5);
            String v = String.format(Locale.ROOT, "×%.2f", gr);
            g.pose().pushPose();
            g.pose().translate(gx + 43, y + 1, 0);
            g.pose().scale(0.7f, 0.7f, 1f);
            g.drawString(font, v, 0, 0, HoloUi.alpha(gr >= 1.2f ? HoloUi.GOLD : HoloUi.WHITE, in), false);
            g.pose().popPose();
        }

        // Findings, typing in by section.
        int fx = px + 170, fy = py + 24, fw = pw - 180;
        List<Row> rows = rows(fw);
        int perPage = (ph - 40) / 10;
        scroll = Math.min(scroll, Math.max(0, rows.size() - perPage));
        float typed = Math.max(0, t - 26) * 1.6f; // rows shown so far
        for (int i = scroll; i < Math.min(rows.size(), scroll + perPage); i++) {
            if (i > typed) {
                break;
            }
            Row row = rows.get(i);
            int y = fy + (i - scroll) * 10;
            String text = row.text;
            if (i > typed - 1) {
                text = HoloUi.decode(text, typed - i, i * 7L);
            }
            if (row.header) {
                HoloUi.glowText(g, font, text, fx, y, HoloUi.CYAN);
                g.fill(fx + font.width(text) + 4, y + 4, fx + fw, y + 5, HoloUi.CYAN_FAINT);
            } else {
                g.drawString(font, text, fx + 6, y, row.color, false);
            }
        }
        if (rows.size() > perPage) {
            g.drawString(font, "▲▼", px + pw - 18, py + ph - 12, HoloUi.CYAN_DIM, false);
        }
        g.drawString(font, Component.translatable("screen.noirm.close_hint"), px + 8, py + ph - 11, HoloUi.alpha(HoloUi.CYAN_DIM, 0.7f), false);
    }

    private record Row(String text, int color, boolean header) {}

    private List<Row> rows(int width) {
        List<Row> out = new ArrayList<>();
        String section = "";
        for (PotentialScan.Line line : result.lines()) {
            if (!line.section().equals(section)) {
                section = line.section();
                out.add(new Row(Component.translatable("screen.noirm.scan.section." + section).getString().toUpperCase(Locale.ROOT),
                        HoloUi.CYAN, true));
            }
            int color = 0xFF000000 | line.color();
            for (var part : font.split(line.text(), width - 8)) {
                StringBuilder sb = new StringBuilder();
                part.accept((index, style, codePoint) -> {
                    sb.appendCodePoint(codePoint);
                    return true;
                });
                out.add(new Row(sb.toString(), color, false));
            }
        }
        return out;
    }

    /** A double helix turning on its axis: two strands of dots, rungs between them coloured by stat. */
    private void helix(GuiGraphics g, float cx, float top, float height, float t) {
        float in = HoloUi.ease(t, 4, 20);
        int rungs = 22;
        float amp = 16;
        for (int i = 0; i < rungs; i++) {
            float f = i / (float) (rungs - 1);
            float y = top + f * height * in;
            float phase = f * Mth.TWO_PI * 1.6f + t * 0.06f;
            float x1 = cx + Mth.sin(phase) * amp, x2 = cx + Mth.sin(phase + Mth.PI) * amp;
            float depth1 = Mth.cos(phase), depth2 = -depth1;
            int stat = i % ChakraGauge.STATS.length;
            float gr = stat < result.growth().length ? result.growth()[stat] : 1f;
            int col = STAT_COLORS[stat];
            float scanY = top + ((t * 1.5f) % height);
            boolean lit = Math.abs(y - scanY) < 8;
            HoloUi.line(g, x1, y, x2, y, 1f, HoloUi.alpha(col, lit ? 0.9f : 0.25f + 0.25f * Mth.clamp(gr - 0.7f, 0f, 1f)));
            HoloUi.dot(g, x1, y, 2.2f + depth1, HoloUi.alpha(HoloUi.CYAN, 0.55f + 0.4f * depth1));
            HoloUi.dot(g, x2, y, 2.2f + depth2, HoloUi.alpha(0xFF8AB8FF, 0.55f + 0.4f * depth2));
        }
        float scanY = top + ((t * 1.5f) % height);
        g.fill((int) (cx - amp - 6), (int) scanY, (int) (cx + amp + 6), (int) scanY + 1, 0xA0FFFFFF);
        g.fillGradient((int) (cx - amp - 6), (int) scanY - 8, (int) (cx + amp + 6), (int) scanY, 0x004FE8FF, 0x404FE8FF);
    }
}
