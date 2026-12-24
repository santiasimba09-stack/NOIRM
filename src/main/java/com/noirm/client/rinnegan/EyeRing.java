package com.noirm.client.rinnegan;

import com.noirm.client.eyes.IrisArt;
import com.noirm.client.ui.Anim;
import com.noirm.client.ui.HoverTracker;
import com.noirm.client.ui.Theme;
import com.noirm.sound.NoirmSounds;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/** A ring of windows round the eye, turned while a key is held and answered by letting go of it: the eight animals, the six bodies. */
abstract class EyeRing extends Screen {
    private final long born = Anim.now();
    private final HoverTracker hover = new HoverTracker();
    /** What is being held, and let go of on the one that is wanted. */
    final KeyMapping key;
    final int color;
    private int picked = -1, sounded = -1;

    EyeRing(Component title, KeyMapping key, int color) {
        super(title);
        this.key = key;
        this.color = 0xFF000000 | color;
    }

    abstract int count();

    /** What stands in window {@code i}: {@code h} 0-1 how much it is looked at. */
    abstract void inside(GuiGraphics g, int i, float x, float y, float r, float h, float time, float come);

    abstract Component name(int i);

    abstract Component line(int i);

    /** A second line, or null. */
    Component more(int i) {
        return null;
    }

    /** How much life it has, 0-1; under 0: it isn't there. */
    float life(int i) {
        return -1;
    }

    abstract void chosen(int i);

    /** Let go in the middle, on the eye itself. */
    void middle() {}

    private float ring() {
        return Math.min(Math.min(width * 0.27f, height * 0.29f), 142);
    }

    private float cx() {
        return width / 2f;
    }

    private float cy() {
        return height * 0.42f;
    }

    private float angle(int i) {
        return -Mth.HALF_PI + i * Mth.TWO_PI / count();
    }

    private void point(double mx, double my) {
        float dx = (float) mx - cx(), dy = (float) my - cy(), d = Mth.sqrt(dx * dx + dy * dy), part = Mth.TWO_PI / count();
        picked = d < ring() * 0.30f ? -1 : (int) Math.floor(((float) Mth.atan2(dy, dx) + Mth.HALF_PI + part / 2 + Mth.TWO_PI) % Mth.TWO_PI / part) % count();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        com.noirm.time.TimeFlow.set(0.5f);
        point(mx, my);
        if (picked != sounded) {
            sounded = picked;
            if (picked >= 0) {
                Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(NoirmSounds.RINNE_DROP.get(), 0.8f + picked * 0.05f, 0.5f));
            }
        }
        float come = Anim.easeOutCubic(Anim.clamp01((Anim.now() - born) / 280f)), time = (Anim.now() % 1000000) / 1000f, cx = cx(), cy = cy(), r = ring();
        g.fill(0, 0, width, height, Theme.alpha(0xFF05030A, 0.55f * come));
        IrisArt.halo(g, cx, cy, 0, r * 1.9f, 0x50100A20, 0x00100A20, come);
        for (int i = 0; i < 6; i++) {
            float at = Mth.frac(i / 6f + time * 0.045f);
            RinneArt.ring(g, cx, cy, r * (0.30f + 1.35f * at), 0.8f, i, time * 0.03f * (i % 2 == 0 ? 1 : -1), color, come * 0.28f * Mth.sin(at * Mth.PI));
        }
        for (int i = 0; i < count(); i++) {
            if (i != picked) {
                window(g, i, cx, cy, r, come, time);
            }
        }
        if (picked >= 0) {
            window(g, picked, cx, cy, r, come, time);
        }
        RinneArt.eye(g, cx, cy, r * 0.24f, 5f, 1f, time * (picked >= 0 ? 0.5f : 0.2f), ClientRinne.path(), time, come);
        below(g, come);
    }

    private void window(GuiGraphics g, int i, float cx, float cy, float ring, float come, float time) {
        float h = hover.get(i, picked == i), a = angle(i) + (1 - come) * 0.7f, d = ring * (0.45f + 0.55f * come), small = Math.min(1f, 6.4f / count());
        float x = cx + Mth.cos(a) * d, y = cy + Mth.sin(a) * d, r = ring * (0.385f * small + 0.07f * h) * (0.6f + 0.4f * come) * (1 + 0.006f * Mth.sin(time * 1.6f + i * 2));
        IrisArt.halo(g, x, y, r, r * (1.20f + 0.14f * h), Theme.alpha(color, 0.16f + 0.34f * h), color & 0xFFFFFF, come);
        IrisArt.halo(g, x, y, 0, r, 0xFF151023, 0xFF07050D, come);
        IrisArt.halo(g, x, y, r, r + 1.5f, 0xFF07050D, 0xFF07050D, come);
        inside(g, i, x, y, r, h, time, come);
        float life = life(i);
        for (int k = 0; k < 2 + Math.round(h); k++) {
            RinneArt.ring(g, x, y, r * (1.005f + 0.085f * k) + h * 0.9f * Mth.sin(time * 9 + k * 2), 0.9f - 0.2f * k, i * 3 + k, time * 0.12f * (k % 2 == 0 ? 1 : -1),
                    k == 0 ? Theme.mix(color, 0xFFFFFFFF, 0.3f + 0.7f * h) : color, come * (0.85f - 0.3f * k));
        }
        if (life >= 0) { // it is out: its life goes round its window
            IrisArt.wedge(g, x, y, r * 1.02f, r * 1.02f + 2.2f, -Mth.HALF_PI, -Mth.HALF_PI + Mth.TWO_PI * Mth.clamp(life, 0, 1), 0xFFFFFFFF, color, come);
        }
    }

    private void below(GuiGraphics g, float come) {
        Component title = picked < 0 ? getTitle() : name(picked), more = picked < 0 ? null : more(picked);
        java.util.List<net.minecraft.util.FormattedCharSequence> lines = new java.util.ArrayList<>(font.split(picked < 0 ? hint() : line(picked), Math.min(340, width - 40)));
        int bright = lines.size(), w = font.width(title);
        if (more != null) {
            lines.addAll(font.split(more, Math.min(340, width - 40)));
        }
        for (var line : lines) {
            w = Math.max(w, font.width(line));
        }
        int high = 21 + 11 * lines.size(), y = Math.min(Math.round(cy() + ring() * 1.50f), height - high + 2);
        IrisArt.plate(g, Math.round(cx() - w / 2f) - 10, y - 6, w + 20, high, color, come);
        g.drawString(font, title, Math.round(cx() - font.width(title) / 2f), y, Theme.alpha(0xFFFFFFFF, come), true);
        for (int i = 0; i < lines.size(); i++) {
            g.drawString(font, lines.get(i), Math.round(cx() - font.width(lines.get(i)) / 2f), y + 12 + 11 * i, Theme.alpha(i < bright ? 0xFFD8CFEA : 0xFFA398C0, come), true);
        }
    }

    abstract Component hint();

    private void choose() {
        if (picked >= 0) {
            chosen(picked);
        } else {
            middle();
        }
        Minecraft.getInstance().setScreen(null);
    }

    @Override
    public boolean keyReleased(int keyCode, int scanCode, int modifiers) {
        if (key.matches(keyCode, scanCode) || PathWheel.FIRST.matches(keyCode, scanCode)) {
            choose();
            return true;
        }
        return super.keyReleased(keyCode, scanCode, modifiers);
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        if (key.matchesMouse(button) || PathWheel.FIRST.matchesMouse(button)) {
            choose();
            return true;
        }
        return super.mouseReleased(mx, my, button);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        point(mx, my);
        choose();
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
