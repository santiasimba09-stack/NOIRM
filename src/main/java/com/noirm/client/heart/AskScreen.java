package com.noirm.client.heart;

import com.noirm.client.eyes.IrisArt;
import com.noirm.client.rinnegan.RinneArt;
import com.noirm.client.ui.HoverTracker;
import com.noirm.client.ui.NoirmStyled;
import com.noirm.client.ui.ScreenMotion;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.client.ui.UiSounds;
import com.noirm.heart.Asks;
import com.noirm.heart.HeartPackets;
import com.noirm.network.NoirmNetwork;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

import org.lwjgl.glfw.GLFW;
import java.util.ArrayList;
import java.util.List;

/** Someone asks, and waits for an answer: a few lines that come one after the other, then the choices. Escape = the last one. */
public final class AskScreen extends Screen implements NoirmStyled {
    private static final int W = 300;
    private static final String[] GLYPHS = {"問", "団", "闇", "白", "輪"};
    private static final int[] TINTS = {Theme.SEAL, 0xFFD02028, 0xFF7A2A98, 0xFF8FA8D8, 0xFF9C84F0};

    private final HeartPackets.Ask ask;
    private final ScreenMotion motion = new ScreenMotion();
    private final HoverTracker hover = new HoverTracker();
    private final long since = System.currentTimeMillis();
    private boolean answered;
    /** The answer the keys stand on. */
    private int at;

    private AskScreen(HeartPackets.Ask ask) {
        super(ask.title());
        this.ask = ask;
    }

    /** The question is there; it is put when there is a moment for it ({@link AskWaits}). */
    public static void open(HeartPackets.Ask ask) {
        AskWaits.ask(ask);
    }

    static void show(HeartPackets.Ask ask) {
        Minecraft.getInstance().setScreen(new AskScreen(ask));
    }

    @Override
    protected void init() {
        if (!motion.started()) {
            motion.open();
        }
    }

    @Override
    public void tick() {
        motion.tick();
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void onClose() {
        pick(ask.options().size() - 1);
    }

    private void pick(int index) {
        if (!answered) {
            answered = true;
            UiSounds.click();
            NoirmNetwork.CHANNEL.sendToServer(new HeartPackets.Answer(ask.id(), index));
            motion.close(super::onClose);
        }
    }

    private List<List<FormattedCharSequence>> lines() {
        List<List<FormattedCharSequence>> out = new ArrayList<>();
        for (Component c : ask.text()) {
            out.add(font.split(c, W - 2 * Theme.S6));
        }
        return out;
    }

    private int textHeight(List<List<FormattedCharSequence>> lines) {
        int n = 0;
        for (List<FormattedCharSequence> part : lines) {
            n += part.size() * 11 + 6;
        }
        return n;
    }

    private int top(int h) {
        return (height - h) / 2;
    }

    private int buttonsAt(List<List<FormattedCharSequence>> lines) {
        return 38 + textHeight(lines) + 4;
    }

    private float shown() {
        return (System.currentTimeMillis() - since) / 1000f;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        List<List<FormattedCharSequence>> lines = lines();
        int options = ask.options().size(), h = buttonsAt(lines) + options * 24 + Theme.S4, x = (width - W) / 2, y = top(h), tint = TINTS[ask.mood().ordinal()];
        float time = shown();
        boolean dark = ask.mood() == Asks.Mood.DARK;
        motion.scrim(g, width, height);
        if (dark) {
            // the world closes in, to the beat of a heart
            float beat = (float) Math.pow(Math.max(0, Mth.sin(time * 4.4f)), 6);
            for (int side = 0; side < 2; side++) {
                FlameArt.light(g, side == 0 ? 0 : width, height / 2f, width * (0.36f + 0.03f * beat), 1.6f, 0x3A0848, 0.75f + 0.2f * beat, false);
            }
            for (int i = 0; i < 16; i++) {
                float fx = width * (i + 0.5f) / 16, high = 34 + 24 * Mth.sin(i * 2.3f) + 14 * beat;
                FlameArt.tongue(g, fx, height + 4, 16, high * Math.min(1, time), time, i, 0.9f, 0xFF08020A, 0xFF5A1470, 0.9f, false);
            }
        }
        if (ask.mood() == Asks.Mood.RINNE) { // the wheel turns behind them, and they look at you over the words
            float come = Mth.clamp(time * 1.6f, 0f, 1f), cy = y - 18f;
            IrisArt.halo(g, width / 2f, cy, 0, height * 0.75f, 0x4A3A2A80, 0x003A2A80, come);
            for (int k = 0; k < 7; k++) {
                float r = 34 + 27 * k + 2.5f * Mth.sin(time * 0.8f - k);
                RinneArt.ring(g, width / 2f, cy, r, 1.3f - 0.1f * k, k, time * (k % 2 == 0 ? 0.10f : -0.07f), k % 3 == 0 ? 0xFFD8CCFF : 0xFF7E6CD0, come * 0.5f * (1f - k * 0.1f) * Mth.clamp(time * 3f - k * 0.3f, 0f, 1f));
            }
            float open = Mth.clamp(time * 2f - 0.4f, 0f, 1f), blink = time % 5.3f < 0.16f ? 0.15f : 1f;
            for (int side = -1; side <= 1; side += 2) {
                float ex = width / 2f + side * 25;
                IrisArt.halo(g, ex, cy, 0, 26, 0x70B9A4FF, 0x00B9A4FF, open);
                g.pose().pushPose();
                g.pose().translate(ex, cy, 0);
                g.pose().scale(1f, open * blink, 1f);
                RinneArt.eye(g, 0, 0, 11f, 4f, 0f, time * 0.15f, null, time, open);
                g.pose().popPose();
            }
        }
        motion.begin(g);
        Ui.panel(g, x, y, W, h);
        if (dark) {
            FlameArt.light(g, x + W / 2f, y + h, W * 0.55f, 0.5f, 0x5A1470, 0.35f, true);
        }
        Ui.header(g, font, x + Theme.S5, y + Theme.S4, W - 2 * Theme.S5, GLYPHS[ask.mood().ordinal()], tint, title, null, Theme.TEXT_DIM);
        int ty = y + 38;
        for (int i = 0; i < lines.size(); i++) {
            float a = Mth.clamp((time - 0.25f - i * 0.7f) / 0.5f, 0f, 1f);
            if (a > 0.03f) {
                for (int k = 0; k < lines.get(i).size(); k++) {
                    g.drawString(font, lines.get(i).get(k), x + Theme.S6, ty + k * 11, Theme.alpha(Theme.TEXT, a), false);
                }
            }
            ty += lines.get(i).size() * 11 + 6;
        }
        for (int i = 0; i < options; i++) {
            int by = y + buttonsAt(lines) + i * 24;
            Ui.button(g, font, x + Theme.S5, by, W - 2 * Theme.S5, 20, ask.options().get(i), hover.get(i, mx, my, x + Theme.S5, by, W - 2 * Theme.S5, 20), ready(), tint, i == at);
        }
        motion.end(g);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        int options = ask.options().size();
        if (key == GLFW.GLFW_KEY_DOWN || key == GLFW.GLFW_KEY_S || key == GLFW.GLFW_KEY_TAB) {
            at = (at + 1) % options;
        } else if (key == GLFW.GLFW_KEY_UP || key == GLFW.GLFW_KEY_W) {
            at = (at + options - 1) % options;
        } else if (ready() && (key == GLFW.GLFW_KEY_ENTER || key == GLFW.GLFW_KEY_KP_ENTER || key == GLFW.GLFW_KEY_SPACE)) {
            pick(at);
        } else if (ready() && key >= GLFW.GLFW_KEY_1 && key < GLFW.GLFW_KEY_1 + options) {
            pick(key - GLFW.GLFW_KEY_1);
        } else {
            return super.keyPressed(key, scan, modifiers);
        }
        return true;
    }

    /** The choices wait for the words, so nobody answers a question they haven't read by clicking too soon. */
    private boolean ready() {
        return shown() > Math.min(1.6f, 0.3f + 0.4f * ask.text().size());
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        List<List<FormattedCharSequence>> lines = lines();
        int options = ask.options().size(), x = (width - W) / 2, y = top(buttonsAt(lines) + options * 24 + Theme.S4);
        if (ready()) {
            for (int i = 0; i < options; i++) {
                if (Ui.in(mx, my, x + Theme.S5, y + buttonsAt(lines) + i * 24, W - 2 * Theme.S5, 20)) {
                    pick(i);
                    return true;
                }
            }
        }
        return super.mouseClicked(mx, my, button);
    }
}
