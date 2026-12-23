package com.noirm.client.eyes;

import com.noirm.client.MangekyoEffects;
import com.noirm.client.ui.Anim;
import com.noirm.client.ui.NoirmStyled;
import com.noirm.client.ui.Theme;
import com.noirm.dojutsu.Mangekyo;
import com.noirm.genjutsu.GazePackets;
import com.noirm.network.NoirmNetwork;
import com.noirm.sound.NoirmSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * Eye against eye, from inside: the foe's eye fills the dark, rings close on its iris, and you strike as each one lands
 * (any key or a click). A ring that turns black is a lie: let it pass. Walking backwards in the first half second looks away.
 */
public final class DuelScreen extends Screen implements NoirmStyled {
    private static final int TICK = 50, SHOWN = 1150, LIE = 380;

    private final GazePackets.Duel duel;
    private final long born = Anim.now();
    /** 0 waiting, 1 right, 2 wrong; and when it was settled. */
    private final int[] how;
    private final long[] when;
    private float push;
    private int over;
    private long overAt;

    private DuelScreen(GazePackets.Duel duel) {
        super(Component.translatable("screen.noirm.duel"));
        this.duel = duel;
        how = new int[duel.beats().length];
        when = new long[how.length];
        push = duel.edge();
    }

    public static void begin(GazePackets.Duel duel) {
        Minecraft.getInstance().setScreen(new DuelScreen(duel));
    }

    public static void over(boolean won) {
        if (Minecraft.getInstance().screen instanceof DuelScreen screen) {
            screen.over = won ? 1 : 2;
            screen.overAt = Anim.now();
        }
    }

    private float now() {
        return Anim.now() - born;
    }

    private float beat(int i) {
        return duel.beats()[i] * TICK;
    }

    private boolean lie(int i) {
        return (duel.lies() & 1 << i) != 0;
    }

    @Override
    public void tick() {
        for (int i = 0; i < how.length; i++) {
            if (how[i] == 0 && now() > beat(i) + duel.window() + 30) {
                settle(i, lie(i));
                NoirmNetwork.sendToServer(new GazePackets.Beat(i, GazePackets.Beat.PASSED));
            }
        }
        if (over != 0 && Anim.now() - overAt > 420) {
            Minecraft.getInstance().setScreen(null);
        } else if (now() > 15000) { // never stuck in here
            Minecraft.getInstance().setScreen(null);
        }
    }

    private void settle(int i, boolean right) {
        how[i] = right ? 1 : 2;
        when[i] = Anim.now();
        push += right ? 1f / how.length : -0.4f / how.length;
        Minecraft.getInstance().getSoundManager().play(right ? SimpleSoundInstance.forUI(NoirmSounds.SHARINGAN.get(), 1.1f + 0.08f * i, 0.5f)
                : SimpleSoundInstance.forUI(NoirmSounds.GENJUTSU_SHATTER.get(), 0.7f, 0.4f));
    }

    private void press() {
        if (over != 0) {
            return;
        }
        int next = -1;
        for (int i = 0; i < how.length && next < 0; i++) {
            next = how[i] == 0 ? i : -1;
        }
        if (next < 0 || beat(next) - now() > 420) {
            return; // nothing near enough to strike at
        }
        int off = Math.round(now() - beat(next));
        settle(next, !lie(next) && Math.abs(off) <= duel.window());
        NoirmNetwork.sendToServer(new GazePackets.Beat(next, off));
    }

    // ---------------------------------------------------------------- drawing

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partialTick) {
        float t = now(), in = Anim.easeOutCubic(Anim.clamp01(t / 350f)), out = over == 0 ? 0 : Anim.clamp01((Anim.now() - overAt) / 420f);
        float cx = width / 2f, cy = height * 0.46f, far = Mth.sqrt(cx * cx + cy * cy) * 1.3f;
        g.fill(0, 0, width, height, Theme.alpha(0xFF0A0103, 0.94f * in * (1 - out)));
        IrisArt.halo(g, cx, cy, 0, far, Theme.alpha(0xFF6A0A10, 0.55f), 0x00200004, in * (1 - out));
        float hit = 0, miss = 0;
        for (int i = 0; i < how.length; i++) {
            float f = how[i] == 0 ? 0 : Math.max(0, 1 - (Anim.now() - when[i]) / 260f);
            hit = Math.max(hit, how[i] == 1 ? f : 0);
            miss = Math.max(miss, how[i] == 2 ? f : 0);
        }
        float shake = miss * 5;
        cx += Mth.sin(t * 0.09f) * shake;
        cy += Mth.cos(t * 0.11f) * shake;
        // the foe's eye leans over you when it is winning and shrinks back when you are
        float r = height * 0.19f * (1.05f - 0.25f * Mth.clamp(push - 0.35f, -1f, 1f)) * (0.8f + 0.2f * in) * (over == 2 ? 1 + 5 * out * out : 1);
        float open = Mth.clamp(in * 1.2f, 0f, 1f) * (over == 1 ? 1 - out : 1) * (1 - 0.2f * hit);
        IrisArt.almond(g, cx, cy, r * 2.15f, r * 1.22f, open, Theme.mix(0xFFE8DED6, 0xFFB02020, 0.18f + 0.3f * miss), in * (1 - 0.6f * out));
        int turn = duel.look();
        if (turn > 0) {
            MangekyoEffects.drawPattern(g, cx, cy, Math.round(r * 2), Mangekyo.lookPattern(turn), t * 0.05f, in * (1 - out));
        } else {
            IrisArt.sharingan(g, cx, cy, r, Mth.clamp(-turn, 1, 3), t * 0.0016f, in * (1 - out));
        }
        IrisArt.lids(g, cx, cy, r * 2.2f, r * 1.35f, open, 0xFF120204, in * (1 - out));
        for (int i = how.length - 1; i >= 0; i--) {
            ring(g, cx, cy, r, i, t, in * (1 - out));
        }
        struggle(g, in * (1 - out));
        Component title = Component.translatable(duel.again() && t < 1400 ? "screen.noirm.duel.again" : "screen.noirm.duel.hint");
        float shown = duel.again() && t < 1400 ? 1f : Mth.clamp((2600 - t) / 500f, 0f, 1f);
        if (shown > 0.05f && over == 0) {
            g.drawString(font, title, Math.round(width / 2f - font.width(title) / 2f), Math.round(height * 0.80f), Theme.alpha(0xFFF0DCD4, shown * in), true);
        }
    }

    private void ring(GuiGraphics g, float cx, float cy, float r, int i, float t, float alpha) {
        float left = beat(i) - t;
        if (how[i] != 0) {
            float f = (Anim.now() - when[i]) / 260f;
            if (f < 1) {
                int c = how[i] == 1 ? 0xFFFFE8C0 : 0xFF200408;
                float at = r * (1 + (how[i] == 1 ? 0.55f : 0.12f) * f);
                IrisArt.halo(g, cx, cy, at - r * 0.05f * (1 - f), at + r * 0.05f * (1 - f), c, c, alpha * (1 - f));
            }
            return;
        }
        if (left > SHOWN || left < -duel.window() - 30) {
            return;
        }
        float f = Math.max(0f, left / SHOWN), at = r * (1 + 2.4f * f * f), wide = r * (0.022f + 0.03f * (1 - f));
        boolean black = lie(i) && left < LIE;
        int c = black ? 0xFF050005 : Theme.mix(0xFFFFD8A0, 0xFFE02028, Math.min(1, f * 1.4f));
        float a = alpha * Mth.clamp((SHOWN - left) / 220f, 0f, 1f);
        IrisArt.halo(g, cx, cy, at - wide * 3, at + wide * 3, Theme.alpha(c, 0.05f), Theme.alpha(c, 0.05f), a);
        IrisArt.halo(g, cx, cy, at - wide, at + wide, c, c, a);
        if (black) { // cracks of violet light: it was never there
            for (int k = 0; k < 9; k++) {
                float a0 = k * Mth.TWO_PI / 9 + t * 0.002f;
                IrisArt.wedge(g, cx, cy, at - wide * 1.4f, at + wide * 1.4f, a0, a0 + 0.12f, 0xFF9040C0, 0xFF9040C0, a);
            }
        }
    }

    /** Whose will is winning, as a line of light between two dark ones. */
    private void struggle(GuiGraphics g, float alpha) {
        int w = Math.min(220, width - 60), x = (width - w) / 2, y = Math.round(height * 0.88f);
        float at = Mth.clamp(0.5f + (push - 0.45f) * 0.9f, 0.03f, 0.97f);
        g.fill(x - 1, y - 1, x + w + 1, y + 4, Theme.alpha(0xFF000000, 0.7f * alpha));
        g.fill(x, y, x + Math.round(w * at), y + 3, Theme.alpha(0xFFFFB070, alpha));
        g.fill(x + Math.round(w * at), y, x + w, y + 3, Theme.alpha(0xFF6A0810, alpha));
        g.fill(x + Math.round(w * at) - 1, y - 2, x + Math.round(w * at) + 1, y + 5, Theme.alpha(0xFFFFFFFF, alpha));
    }

    // ---------------------------------------------------------------- keys

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        Minecraft mc = Minecraft.getInstance();
        if (now() < 600 && (mc.options.keyDown.matches(key, scan) || key == org.lwjgl.glfw.GLFW.GLFW_KEY_ESCAPE)) {
            NoirmNetwork.sendToServer(new GazePackets.Beat(com.noirm.genjutsu.EyeDuel.EYES_AWAY, 0));
            return true;
        }
        press();
        return true;
    }

    @Override
    public boolean mouseClicked(double mouseX, double mouseY, int button) {
        press();
        return true;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
