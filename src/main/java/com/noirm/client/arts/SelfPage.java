package com.noirm.client.arts;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.network.SyncShinobiDataPacket;
import com.noirm.training.SkillPackets;
import com.noirm.training.Skills;
import com.noirm.training.Skills.Skill;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import java.util.ArrayList;
import java.util.List;
import com.noirm.client.ClientShinobiData;
import com.noirm.network.PowerPackets;
import net.minecraft.world.phys.Vec3;

/** You: your face close up, the eight arts round an octagon, your own numbers, your eyes. */
final class SelfPage extends Page {
    private record Line(String key, Component name, float value, float progress, int color) {}

    private long since = com.noirm.client.ui.Anim.now();

    SelfPage(ArtsScreen screen) {
        super(screen);
    }

    @Override
    void shown() {
        screen.stage.alone("stance", new Vec3(0, 1.3, 0), 3.6f, 3);
        since = com.noirm.client.ui.Anim.now();
    }

    private int left() {
        return Mth.clamp(width() * 26 / 100, 96, 200);
    }

    @Override
    void before(PowerPackets.SyncPowers powers) {
        screen.stage.aside = -(width() - left()) / (float) width();
        screen.stage.above = -0.06f;
    }

    @Override
    void draw(GuiGraphics g, PowerPackets.SyncPowers powers, int mouseX, int mouseY, float partial) {
        SyncShinobiDataPacket s = ClientShinobiData.get();
        if (s == null) {
            return;
        }
        int w = width(), h = height(), x = left(), top = ArtsScreen.TOP + 4, noteH = 32, bottom = h - 6 - noteH;
        ArtsScreen.wash(g, x - 30, 0, x + 20, h, 0x000A0B11, 0xC80A0B11);
        ArtsScreen.wash(g, x + 20, 0, w, h, 0xC80A0B11, 0xE00A0B11);
        int numbers = Mth.clamp((w - x) * 34 / 100, 92, 170), split = w - numbers - 12;
        Line under = octagon(g, record(s), x + 8, top, split - x - 18, bottom - top, mouseX, mouseY, com.noirm.client.ui.Anim.progress(since, 620));
        int y = top + 4;
        List<Line> own = own(s);
        boolean eyes = powers.sharinganStage() > 0 || powers.sharinganPressure() >= 0;
        int rowH = Math.min(22, (bottom - y - (eyes ? 46 : 0)) / own.size());
        for (Line line : own) {
            boolean over = Ui.in(mouseX, mouseY, split, y, numbers, rowH);
            if (over) {
                g.fill(split - 3, y - 2, split + numbers + 3, y + rowH - 3, 0x30FFFFFF);
                under = line;
            }
            Ui.text(g, font(), line.name(), split, y, numbers - 30, over ? 0xFFFFFFFF : line.color());
            Ui.textRight(g, font(), String.valueOf(Math.round(line.value())), split + numbers, y, Theme.TEXT);
            Ui.bar(g, split, y + Math.min(11, rowH - 6), numbers, 2, line.progress(), line.color());
            y += rowH;
        }
        if (eyes) {
            eyes(g, powers, split, y + 3, numbers, bottom);
        }
        int ny = h - noteH - 2;
        if (under == null) {
            Ui.wrap(g, font(), Component.translatable("screen.noirm.stats.hint"), x + 8, ny, w - x - 20, h - 2, 0xFF8A8690);
        } else {
            int after = Ui.wrap(g, font(), Component.translatable("skill.noirm." + under.key() + ".does"), x + 8, ny, w - x - 20, h - 2, Theme.TEXT);
            Ui.wrap(g, font(), Component.translatable("skill.noirm." + under.key() + ".grows"), x + 8, after, w - x - 20, h - 2, Theme.TEXT_DIM);
        }
    }

    /** The Sharingan: its tomoe and growth, or, asleep, how close it feels to waking. */
    private void eyes(GuiGraphics g, PowerPackets.SyncPowers powers, int x, int y, int w, int bottom) {
        int red = 0xFFE85050, stage = powers.sharinganStage();
        if (stage > 0) {
            y = Ui.wrap(g, font(), Component.translatable("screen.noirm.eyes.sharingan", "●".repeat(stage) + "○".repeat(3 - stage)), x, y, w, bottom, red) + 1;
            float progress = com.noirm.client.PowerHud.sharinganProgress(powers);
            if (progress < 0) {
                Ui.wrap(g, font(), Component.translatable("screen.noirm.eyes.mature"), x, y, w, bottom, Theme.GOLD);
            } else {
                Ui.bar(g, x, y + 1, w, 3, progress, 0xFFD02020);
                Ui.wrap(g, font(), Component.translatable("screen.noirm.eyes.grows"), x, y + 7, w, bottom, Theme.TEXT_DIM);
            }
        } else {
            y = Ui.wrap(g, font(), Component.translatable("screen.noirm.eyes.dormant"), x, y, w, bottom, 0xFFB05050) + 1;
            Ui.wrap(g, font(), Component.translatable("screen.noirm.eyes.pressure." + com.noirm.dojutsu.SharinganAwakening.hintTier(powers.sharinganPressure())), x, y, w, bottom, Theme.TEXT);
        }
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
            int tw = Math.max(font().width(name), font().width(mark) + font().width(" " + Math.round(art.value())));
            int left = Math.abs(c[i]) < 0.1f ? lx - tw / 2 : c[i] > 0 ? lx : lx - tw;
            left = Mth.clamp(left, x, x + w - tw);
            boolean over = Ui.in(mouseX, mouseY, left - 3, ly - 2, tw + 6, 21);
            if (over) {
                under = art;
                g.fill(left - 3, ly - 2, left + tw + 3, ly + 19, Theme.RAISED_HOVER);
            }
            g.drawString(font(), name, left, ly, over ? Theme.TEXT : art.color(), false);
            g.drawString(font(), mark, left, ly + 9, Theme.GOLD, false);
            g.drawString(font(), " " + Math.round(art.value()), left + font().width(mark), ly + 9, Theme.TEXT_DIM, false);
        }
        String sum = Component.translatable("screen.noirm.stats.total", total % 1f == 0 ? String.valueOf((int) total) : String.valueOf(total)).getString();
        g.drawString(font(), sum, x, y + h - 6, Theme.TEXT_DIM, false);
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
}
