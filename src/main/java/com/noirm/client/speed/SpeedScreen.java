package com.noirm.client.speed;

import com.mojang.blaze3d.platform.GlUtil;
import com.noirm.client.ui.HoverTracker;
import com.noirm.client.ui.NoirmStyled;
import com.noirm.client.ui.ScreenMotion;
import com.noirm.client.ui.Skin;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.client.ui.UiSounds;
import com.noirm.speed.SlowWatch;
import com.noirm.speed.SpeedSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.language.I18n;
import net.minecraft.client.server.IntegratedServer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraftforge.fml.ModList;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * "What is slow right now": live numbers, the four levels and the 30 second test on the left; on the right every moment the game stood
 * still, with its cause in plain words and what helps ({@link SlowWatch}).
 */
public final class SpeedScreen extends Screen implements NoirmStyled {
    private static final int ROW = 25;
    /** Under this much memory, with this many mods, more of it is the first advice. */
    private static final long LITTLE = 5_600L << 20;
    private static final int MANY_MODS = 60;

    /** The companion mod's page about the far view, when it is there: gives the page for the screen to come back to. */
    public static java.util.function.UnaryOperator<Screen> far;

    private final ScreenMotion motion = new ScreenMotion();
    private final HoverTracker hover = new HoverTracker();
    private int px, py, pw, ph, left, right, rightW, scroll;
    private int levelY, testY, listY, listH;
    private long copied;
    private float tickMs;

    public SpeedScreen() {
        super(Component.translatable("speed.noirm.title"));
    }

    @Override
    protected void init() {
        pw = Math.min(width - 12, 440);
        ph = Math.min(height - 12, 240);
        px = (width - pw) / 2;
        py = (height - ph) / 2;
        left = Math.min(190, (pw - 30) * 45 / 100);
        right = px + 10 + left + 10;
        rightW = px + pw - 10 - right;
        if (!motion.started()) {
            motion.open();
            UiSounds.open();
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        motion.tick();
        motion.scrim(g, width, height);
        motion.begin(g);
        Skin.panel(g, px, py, pw, ph);
        Ui.header(g, font, px + 10, py + 8, pw - 20, "速", Theme.SEAL, title, Component.translatable("speed.noirm.mods", ModList.get().size()), Theme.TEXT_DIM);
        now(g, mx, my, px + 10, py + 30, left);
        Ui.vline(g, right - 5, py + 30, ph - 40);
        Component tip = slow(g, mx, my, right, py + 30, rightW);
        motion.end(g);
        super.render(g, mx, my, partial);
        if (tip != null) {
            List<FormattedCharSequence> lines = new ArrayList<>();
            for (String part : tip.getString().split("\n")) {
                lines.addAll(font.split(Component.literal(part), 230));
            }
            g.renderTooltip(font, lines, mx, my);
        }
    }

    // ---------------------------------------------------------------- right now

    private void now(GuiGraphics g, int mx, int my, int x, int y, int w) {
        Minecraft mc = Minecraft.getInstance();
        y = Ui.section(g, font, x, y, w, Component.translatable("speed.noirm.now"), Theme.GOLD);
        int fps = mc.getFps();
        y = number(g, x, y, w, "speed.noirm.fps", String.valueOf(fps), fps / 120f, fps >= 60 ? Theme.GREEN : fps >= 35 ? Theme.AMBER : Theme.RED);
        IntegratedServer server = mc.getSingleplayerServer();
        if (server != null) {
            tickMs = server.getAverageTickTime();
            y = number(g, x, y, w, "speed.noirm.tick", I18n.get("speed.noirm.of_ms", Math.round(tickMs), 50), tickMs / 50f,
                    tickMs < 30 ? Theme.GREEN : tickMs < 48 ? Theme.AMBER : Theme.RED);
        }
        Runtime java = Runtime.getRuntime();
        long most = java.maxMemory(), used = java.totalMemory() - java.freeMemory();
        boolean little = most < LITTLE && ModList.get().size() > MANY_MODS;
        y = number(g, x, y, w, "speed.noirm.memory", I18n.get("speed.noirm.of_gb", gb(used), gb(most)), used / (float) most, little ? Theme.AMBER : Theme.CHAKRA);
        Ui.text(g, font, Component.translatable("speed.noirm.bodies", Drawing.whole(), Drawing.far(), Unseen.count()), x, y, w, Theme.TEXT_DIM);
        y += 11;
        int bottom = py + ph - 10;
        testY = bottom - 16;
        boolean measured = !SpeedTest.results().isEmpty();
        levelY = testY - 22 - (measured ? 10 : 0);
        Component advice = Component.translatable(little ? "speed.noirm.advice.memory" : Speed.strain() > 1f ? "speed.noirm.advice.picture"
                : tickMs > 48 ? "speed.noirm.advice.world" : "speed.noirm.advice.fine");
        Ui.wrap(g, font, advice, x, y + 2, w, levelY - 14, little ? Theme.AMBER : Theme.TEXT_DIM);
        Ui.text(g, font, Component.translatable("speed.noirm.level"), x, levelY - 11, w, Theme.TEXT_DIM);
        SpeedSettings.Level[] levels = SpeedSettings.Level.values();
        for (int i = 0; i < levels.length; i++) {
            int sx = Ui.segX(x, w, i, levels.length), sw = Ui.segW(w, i, levels.length);
            Ui.segment(g, font, x, levelY, w, 16, i, levels.length, Component.translatable("speed.noirm.level." + levels[i].id()),
                    SpeedSettings.level() == levels[i], hover.get(i, mx, my, sx, levelY, sw, 16), Theme.GOLD);
            if (measured) {
                SpeedTest.Result r = SpeedTest.results().get(levels[i]);
                if (r != null) {
                    String text = String.valueOf(r.fps());
                    g.drawString(font, text, sx + (sw - font.width(text)) / 2, levelY + 18, r.smooth(75) ? Theme.GREEN : Theme.AMBER, false);
                }
            }
        }
        int tw = testW();
        Ui.button(g, font, x, testY, tw, 16, Component.translatable("speed.noirm.test"), hover.get(10, mx, my, x, testY, tw, 16), true, Theme.GOLD, true);
        if (far != null) {
            Ui.button(g, font, x + tw + 6, testY, tw, 16, Component.translatable("speed.noirm.far"), hover.get(13, mx, my, x + tw + 6, testY, tw, 16), true, Theme.GOLD, false);
        }
    }

    private int testW() {
        return far == null ? left : (left - 6) / 2;
    }

    private int number(GuiGraphics g, int x, int y, int w, String key, String value, float part, int color) {
        Ui.textRight(g, font, value, x + w, y, color);
        Ui.text(g, font, Component.translatable(key), x, y, w - font.width(value) - 6, Theme.TEXT);
        Ui.bar(g, x, y + 10, w, 3, Mth.clamp(part, 0f, 1f), color);
        return y + 17;
    }

    private static String gb(long bytes) {
        return String.format(java.util.Locale.ROOT, "%.1f", bytes / 1073741824.0);
    }

    // ---------------------------------------------------------------- what was slow

    private static Component name(String cause) {
        return cause.startsWith("mod:") ? Component.translatable("speed.noirm.cause.mod", cause.substring(4)) : Component.translatable("speed.noirm.cause." + cause);
    }

    /** Draws the list; returns the tooltip for the row under the mouse. */
    private Component slow(GuiGraphics g, int mx, int my, int x, int y, int w) {
        List<SlowWatch.Moment> moments = SlowWatch.moments();
        y = Ui.section(g, font, x, y, w, Component.translatable("speed.noirm.slow"), Theme.GOLD);
        listY = y;
        int buttons = py + ph - 26;
        listH = Math.max(ROW, buttons - 4 - y);
        int rows = listH / ROW;
        scroll = Mth.clamp(scroll, 0, Math.max(0, moments.size() - rows));
        Component tip = null;
        if (moments.isEmpty()) {
            Ui.wrap(g, font, Component.translatable("speed.noirm.slow.none"), x, y + 4, w, buttons, Theme.TEXT_DIM);
        }
        for (int i = 0; i < rows && i + scroll < moments.size(); i++) {
            SlowWatch.Moment m = moments.get(i + scroll);
            SlowWatch.Cause first = m.causes().get(0);
            int ry = y + i * ROW, rw = w - 6;
            boolean over = Ui.in(mx, my, x, ry, rw, ROW - 2);
            int color = m.ms() >= 1000 ? Theme.RED : m.ms() >= 250 ? Theme.AMBER : Theme.TEXT_DIM;
            Ui.card(g, x, ry, rw, ROW - 2, color);
            String ms = m.ms() >= 1000 ? I18n.get("speed.noirm.s", String.format(java.util.Locale.ROOT, "%.1f", m.ms() / 1000f)) : I18n.get("speed.noirm.ms", m.ms());
            Ui.textRight(g, font, ms, x + rw - 5, ry + 3, color);
            Ui.text(g, font, name(first.key()), x + 7, ry + 3, rw - 16 - font.width(ms), Theme.TEXT);
            long ago = Math.max(0, (System.currentTimeMillis() - m.when()) / 1000);
            Component when = Component.translatable(ago < 60 ? "speed.noirm.ago.s" : "speed.noirm.ago.m", ago < 60 ? ago : ago / 60);
            Component line = Component.translatable(m.world() ? "speed.noirm.row.world" : "speed.noirm.row.picture", when);
            Ui.text(g, font, line, x + 7, ry + 13, rw - 12, Theme.TEXT_FAINT);
            if (over) {
                StringBuilder text = new StringBuilder();
                for (SlowWatch.Cause c : m.causes()) {
                    text.append(Math.round(c.share() * 100)).append("% ").append(name(c.key()).getString()).append('\n');
                }
                String help = "speed.noirm.tip." + (first.key().startsWith("mod:") ? "mod" : first.key());
                if (I18n.exists(help)) {
                    text.append(I18n.get(help));
                }
                tip = Component.literal(text.toString().strip());
            }
        }
        if (moments.size() > rows) {
            Ui.scrollbar(g, x + w - 3, y, rows * ROW - 2, scroll, rows, moments.size(), Theme.GOLD);
        }
        int half = (w - 6) / 2;
        boolean justCopied = System.currentTimeMillis() - copied < 1500;
        Ui.button(g, font, x, buttons, half, 16, Component.translatable(justCopied ? "speed.noirm.copied" : "speed.noirm.copy"),
                hover.get(11, mx, my, x, buttons, half, 16), true, Theme.GOLD, false);
        Ui.button(g, font, x + half + 6, buttons, half, 16, Component.translatable("speed.noirm.forget"),
                hover.get(12, mx, my, x + half + 6, buttons, half, 16), !moments.isEmpty(), Theme.GOLD, false);
        return tip;
    }

    /** Everything on this page as text, in English keys: to paste to whoever looks after the mod. No names in it. */
    private String report() {
        Minecraft mc = Minecraft.getInstance();
        Runtime java = Runtime.getRuntime();
        StringBuilder out = new StringBuilder("NOIRM ").append(ModList.get().getModFileById("noirm").versionString())
                .append(", mods ").append(ModList.get().size()).append("\n").append(GlUtil.getCpuInfo()).append(" / ").append(GlUtil.getRenderer())
                .append("\nmemory ").append(gb(java.totalMemory() - java.freeMemory())).append(" of ").append(gb(java.maxMemory())).append(" GB, view ")
                .append(mc.options.getEffectiveRenderDistance()).append(", fps ").append(mc.getFps()).append(", tick ").append(Math.round(tickMs))
                .append(" ms, level ").append(SpeedSettings.level().id()).append("\n");
        for (Map.Entry<SpeedSettings.Level, SpeedTest.Result> e : SpeedTest.results().entrySet()) {
            out.append("test ").append(e.getKey().id()).append(": ").append(e.getValue().fps()).append(" fps, worst ").append(e.getValue().worst()).append("\n");
        }
        for (SlowWatch.Moment m : SlowWatch.moments()) {
            out.append(m.world() ? "world " : "picture ").append(m.ms()).append(" ms:");
            m.causes().forEach(c -> out.append(' ').append(Math.round(c.share() * 100)).append("% ").append(c.key()).append(" (").append(c.where()).append(")"));
            out.append("\n");
        }
        return out.toString();
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (button == 0) {
            int x = px + 10, buttons = py + ph - 26, half = (rightW - 6) / 2;
            SpeedSettings.Level[] levels = SpeedSettings.Level.values();
            for (int i = 0; i < levels.length; i++) {
                if (Ui.in(mx, my, Ui.segX(x, left, i, levels.length), levelY, Ui.segW(left, i, levels.length), 16)) {
                    SpeedSettings.setLevel(levels[i]);
                    UiSounds.click();
                    return true;
                }
            }
            if (far != null && Ui.in(mx, my, x + testW() + 6, testY, testW(), 16)) {
                UiSounds.click();
                Minecraft.getInstance().setScreen(far.apply(this));
                return true;
            }
            if (Ui.in(mx, my, x, testY, testW(), 16)) {
                UiSounds.click();
                SpeedTest.start();
                return true;
            }
            if (Ui.in(mx, my, right, buttons, half, 16)) {
                UiSounds.click();
                Minecraft.getInstance().keyboardHandler.setClipboard(report());
                copied = System.currentTimeMillis();
                return true;
            }
            if (Ui.in(mx, my, right + half + 6, buttons, half, 16)) {
                UiSounds.click();
                SlowWatch.forget();
                return true;
            }
        }
        return super.mouseClicked(mx, my, button);
    }

    @Override
    public boolean mouseScrolled(double mx, double my, double by) {
        scroll -= (int) Math.signum(by);
        return true;
    }

    @Override
    public void onClose() {
        motion.close(super::onClose);
        UiSounds.close();
    }
}
