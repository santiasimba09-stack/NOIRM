package com.noirm.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.noirm.client.ui.NoirmStyled;
import com.noirm.client.ui.ScreenMotion;
import com.noirm.client.ui.TabStrip;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.network.SyncShinobiDataPacket;
import com.noirm.training.SkillPackets;
import com.noirm.training.Skills;
import com.noirm.training.Skills.Skill;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;

import java.util.ArrayList;
import java.util.List;

/**
 * Your record (the J screen's Stats tab): the eight arts every village writes down, drawn as an octagon with five
 * stars to a side, and beside it what NOIRM adds: kenjutsu, throwing, perception and the body's own numbers. Point at
 * one to read what it does and what makes it grow.
 */
public class StatsScreen extends Screen implements NoirmStyled {
    private static final int PAD = Theme.S5;

    private record Line(String key, Component name, float value, float progress, int color) {}

    private final ScreenMotion motion = new ScreenMotion();
    private final TabStrip tabs = new TabStrip();
    private String[] tabLabels;
    private int px, py, pw, ph;
    private float grown;

    public StatsScreen() {
        super(Component.translatable("screen.noirm.jutsu.tab.stats"));
        tabs.snap(ArtsScreens.TAB_STATS);
    }

    @Override
    protected void init() {
        pw = Math.min(width - 16, 520);
        ph = Math.min(height - 8, 300);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        tabLabels = ArtsScreens.tabLabels();
        if (!motion.started()) {
            motion.open();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void tick() {
        motion.tick();
        grown = Math.min(1f, grown + 0.09f);
    }

    @Override
    public void onClose() {
        motion.close(super::onClose);
    }

    private static Line skill(Skill s) {
        SkillPackets.Sync mine = SkillPackets.mine;
        return new Line(s.key(), s.label(), mine.of(s), mine.progress()[s.ordinal()], s.color);
    }

    private static Line stat(String key, float value, float progress, int color) {
        return new Line(key, Component.translatable("skill.noirm." + key), value, progress, color);
    }

    /** The eight arts, clockwise from the top. */
    private static List<Line> record(SyncShinobiDataPacket s) {
        return List.of(skill(Skill.NINJUTSU), stat("taijutsu", s.taijutsu(), s.taijutsuProgress(), 0xFFE8A050), skill(Skill.GENJUTSU),
                skill(Skill.INTELLIGENCE), skill(Skill.STRENGTH), stat("speed", s.speed(), s.speedProgress(), 0xFF6FD3E8),
                skill(Skill.STAMINA), skill(Skill.SEALS));
    }

    private static List<Line> own(SyncShinobiDataPacket s) {
        List<Line> out = new ArrayList<>();
        out.add(skill(Skill.KENJUTSU));
        out.add(skill(Skill.THROWING));
        out.add(skill(Skill.PERCEPTION));
        out.add(stat("vitality", s.vitality(), s.vitalityProgress(), 0xFFD25A5A));
        out.add(stat("durability", s.durability(), s.durabilityProgress(), 0xFFB0A090));
        out.add(stat("reserves", s.reserves(), s.reservesProgress(), 0xFF4A90F0));
        out.add(stat("control", s.control(), s.controlProgress(), 0xFF7FD36A));
        out.add(stat("willpower", s.willpower(), s.willpowerProgress(), 0xFFE8C060));
        return out;
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        motion.scrim(g, width, height);
        motion.begin(g);
        Ui.panel(g, px, py, pw, ph);
        tabs.draw(g, font, px + PAD, py + PAD, pw - PAD * 2, tabLabels, ArtsScreens.TAB_STATS, new int[]{Theme.SEAL}, mouseX, mouseY);
        SyncShinobiDataPacket s = ClientShinobiData.get();
        if (s == null) {
            Ui.textCentered(g, font, Component.translatable("screen.noirm.jutsu.loading").getString(), px + pw / 2, py + ph / 2, Theme.TEXT_DIM);
            motion.end(g);
            return;
        }
        motion.beginContent(g);
        int top = py + PAD + Theme.ROW + Theme.S4, bottom = py + ph - PAD;
        int noteH = 34;
        int right = px + pw - PAD, split = px + PAD + (pw - PAD * 3) * 56 / 100;
        Line under = octagon(g, record(s), px + PAD, top, split - px - PAD, bottom - noteH - top - 4, mouseX, mouseY,
                Mth.clamp(grown + partialTick * 0.09f, 0f, 1f));
        int x = split + PAD, w = right - x;
        int y = Ui.section(g, font, x, top + 3, w, Component.translatable("screen.noirm.stats.own"), Theme.TEXT_DIM);
        List<Line> own = own(s);
        int rowH = Math.min(24, (bottom - noteH - 4 - y) / own.size());
        for (int i = 0; i < own.size(); i++) {
            if (i == 3) {
                Ui.hairline(g, x, y - 2, w);
            }
            Line line = own.get(i);
            boolean over = Ui.in(mouseX, mouseY, x, y, w, rowH);
            if (over) {
                g.fill(x - 2, y - 1, x + w + 2, y + rowH - 2, Theme.RAISED_HOVER);
                under = line;
            }
            Ui.text(g, font, line.name(), x + 2, y + 2, w - 34, over ? Theme.TEXT : line.color());
            Ui.textRight(g, font, String.valueOf(Math.round(line.value())), x + w - 2, y + 2, Theme.TEXT);
            Ui.bar(g, x + 2, y + 12, w - 4, 2, line.progress(), line.color());
            y += rowH;
        }
        Ui.hairline(g, px + PAD, bottom - noteH, pw - PAD * 2);
        int ny = bottom - noteH + 5;
        if (under == null) {
            Ui.wrap(g, font, Component.translatable("screen.noirm.stats.hint"), px + PAD, ny, pw - PAD * 2, bottom, Theme.TEXT_FAINT);
        } else {
            int after = Ui.wrap(g, font, Component.translatable("skill.noirm." + under.key() + ".does"), px + PAD, ny, pw - PAD * 2, bottom, Theme.TEXT);
            Ui.wrap(g, font, Component.translatable("skill.noirm." + under.key() + ".grows"), px + PAD, after, pw - PAD * 2, bottom, Theme.TEXT_DIM);
        }
        motion.endContent(g);
        motion.end(g);
    }

    private static float reach(float value) {
        float[] at = {0f, 10f, 30f, 60f, 110f, 200f};
        for (int i = 1; i < at.length; i++) {
            if (value < at[i]) {
                return (i - 1 + (value - at[i - 1]) / (at[i] - at[i - 1])) / 5f;
            }
        }
        return 1f;
    }

    /** The octagon: five rings, eight arts; returns the one under the mouse. */
    private Line octagon(GuiGraphics g, List<Line> arts, int x, int y, int w, int h, int mouseX, int mouseY, float t) {
        float cx = x + w / 2f, cy = y + h / 2f + 3, r = Math.min(w / 2f - 52, h / 2f - 20);
        float open = 1f - (1f - t) * (1f - t) * (1f - t);
        int n = arts.size();
        float[] c = new float[n], s = new float[n];
        for (int i = 0; i < n; i++) {
            c[i] = Mth.sin(i * Mth.TWO_PI / n);
            s[i] = -Mth.cos(i * Mth.TWO_PI / n);
        }
        Matrix4f m = g.pose().last().pose();
        for (int ring = 5; ring >= 1; ring--) {
            float k = r * ring / 5f;
            fan(m, cx, cy, c, s, i -> k, ring % 2 == 0 ? Theme.fade(Theme.RAISED, 0.9f) : Theme.fade(Theme.WELL, 0.9f), 0);
        }
        for (int ring = 1; ring <= 5; ring++) {
            float k = r * ring / 5f;
            outline(m, cx, cy, c, s, i -> k, ring == 5 ? Theme.IRON : Theme.HAIRLINE, ring == 5 ? 0.9f : 0.5f);
        }
        java.util.function.IntToDoubleFunction out = i -> Math.max(0.04f, reach(arts.get(i).value())) * r * open;
        for (int i = 0; i < n; i++) {
            line(m, cx, cy, cx + c[i] * r, cy + s[i] * r, Theme.HAIRLINE, 0.4f);
        }
        colours(m, cx, cy, c, s, out, arts);
        outline(m, cx, cy, c, s, out, 0xFFF2E6CC, 0.9f);
        Line under = null;
        float total = 0;
        for (int i = 0; i < n; i++) {
            Line art = arts.get(i);
            float stars = Skills.stars(art.value());
            total += stars;
            float d = (float) out.applyAsDouble(i);
            int dx = Math.round(cx + c[i] * d), dy = Math.round(cy + s[i] * d);
            g.fill(dx - 1, dy - 1, dx + 2, dy + 2, 0xFF1A1412);
            g.fill(dx, dy, dx + 1, dy + 1, 0xFFFFFFFF);
            int lx = Math.round(cx + c[i] * (r + 9)), ly = Math.round(cy + s[i] * (r + 13)) - 9;
            String name = art.name().getString();
            String mark = "★".repeat((int) stars) + (stars % 1f > 0f ? "½" : "");
            int tw = Math.max(font.width(name), font.width(mark) + font.width(" " + Math.round(art.value())));
            int left = Math.abs(c[i]) < 0.1f ? lx - tw / 2 : c[i] > 0 ? lx : lx - tw;
            left = Mth.clamp(left, x, x + w - tw);
            boolean over = Ui.in(mouseX, mouseY, left - 3, ly - 2, tw + 6, 21);
            if (over) {
                under = art;
                g.fill(left - 3, ly - 2, left + tw + 3, ly + 19, Theme.RAISED_HOVER);
            }
            g.drawString(font, name, left, ly, over ? Theme.TEXT : art.color(), false);
            g.drawString(font, mark, left, ly + 9, Theme.GOLD, false);
            g.drawString(font, " " + Math.round(art.value()), left + font.width(mark), ly + 9, Theme.TEXT_DIM, false);
        }
        String sum = Component.translatable("screen.noirm.stats.total", total % 1f == 0 ? String.valueOf((int) total) : String.valueOf(total)).getString();
        g.drawString(font, sum, x, y + h - 6, Theme.TEXT_DIM, false);
        return under;
    }

    // ---------------------------------------------------------------- shapes

    private static void put(BufferBuilder b, Matrix4f m, float x, float y, int argb, float alpha) {
        b.vertex(m, x, y, 0).color(argb >> 16 & 255, argb >> 8 & 255, argb & 255, Math.round((argb >>> 24) * alpha)).endVertex();
    }

    private static BufferBuilder start(VertexFormat.Mode mode) {
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(mode, DefaultVertexFormat.POSITION_COLOR);
        return b;
    }

    private static void end(BufferBuilder b) {
        BufferUploader.drawWithShader(b.end());
        RenderSystem.enableCull();
    }

    private static void fan(Matrix4f m, float cx, float cy, float[] c, float[] s, java.util.function.IntToDoubleFunction r, int color, int unused) {
        BufferBuilder b = start(VertexFormat.Mode.TRIANGLE_FAN);
        put(b, m, cx, cy, color, 1f);
        for (int i = 0; i <= c.length; i++) {
            float d = (float) r.applyAsDouble(i % c.length);
            put(b, m, cx + c[i % c.length] * d, cy + s[i % c.length] * d, color, 1f);
        }
        end(b);
    }

    /** The filled shape: every corner in its art's own colour, dark at the heart, like ink that ran. */
    private static void colours(Matrix4f m, float cx, float cy, float[] c, float[] s, java.util.function.IntToDoubleFunction r, List<Line> arts) {
        BufferBuilder b = start(VertexFormat.Mode.TRIANGLE_FAN);
        put(b, m, cx, cy, 0xFF3A1E1A, 0.75f);
        for (int i = 0; i <= c.length; i++) {
            int k = i % c.length;
            float d = (float) r.applyAsDouble(k);
            put(b, m, cx + c[k] * d, cy + s[k] * d, arts.get(k).color(), 0.72f);
        }
        end(b);
    }

    private static void outline(Matrix4f m, float cx, float cy, float[] c, float[] s, java.util.function.IntToDoubleFunction r, int color, float thick) {
        for (int i = 0; i < c.length; i++) {
            int k = (i + 1) % c.length;
            float a = (float) r.applyAsDouble(i), z = (float) r.applyAsDouble(k);
            line(m, cx + c[i] * a, cy + s[i] * a, cx + c[k] * z, cy + s[k] * z, color, thick);
        }
    }

    private static void line(Matrix4f m, float x0, float y0, float x1, float y1, int color, float thick) {
        float dx = x1 - x0, dy = y1 - y0, len = Mth.sqrt(dx * dx + dy * dy);
        if (len < 1e-3f) {
            return;
        }
        float nx = -dy / len * thick * 0.5f, ny = dx / len * thick * 0.5f;
        BufferBuilder b = start(VertexFormat.Mode.QUADS);
        put(b, m, x0 + nx, y0 + ny, color, 1f);
        put(b, m, x1 + nx, y1 + ny, color, 1f);
        put(b, m, x1 - nx, y1 - ny, color, 1f);
        put(b, m, x0 - nx, y0 - ny, color, 1f);
        end(b);
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        if (motion.closing()) {
            return true;
        }
        int t = tabs.at(mouseX, mouseY);
        if (button == 0 && t >= 0 && t != ArtsScreens.TAB_STATS) {
            if (minecraft != null) {
                minecraft.getSoundManager().play(net.minecraft.client.resources.sounds.SimpleSoundInstance.forUI(
                        net.minecraft.sounds.SoundEvents.UI_BUTTON_CLICK.value(), 1f, 0.35f));
            }
            ArtsScreens.switchTo(t);
            return true;
        }
        return super.mouseClicked(mouseX, mouseY, button);
    }
}
