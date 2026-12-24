package com.noirm.client.rinnegan;

import com.noirm.client.eyes.IrisArt;
import com.noirm.client.ui.Anim;
import com.noirm.client.ui.NoirmStyled;
import com.noirm.client.ui.Theme;
import com.noirm.network.NoirmNetwork;
import com.noirm.rinnegan.RinnePackets;
import com.noirm.rinnegan.RinnePath;
import com.noirm.sound.NoirmSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/**
 * Somebody with the rings lies at your feet ({@code rinnegan/RinneNpcs#mercy}): on the left an eye that is open and coming towards you,
 * on the right one that closes in peace. Their eyes are yours, or stay theirs and teach you.
 */
public final class MercyScreen extends Screen implements NoirmStyled {
    private final RinnePackets.Mercy who;
    private final long born = Anim.now();
    private final float[] warm = new float[2];
    private int over = -1;

    private MercyScreen(RinnePackets.Mercy who) {
        super(Component.translatable("screen.noirm.mercy"));
        this.who = who;
    }

    public static void open(RinnePackets.Mercy who) {
        Minecraft.getInstance().setScreen(new MercyScreen(who));
    }

    private float r() {
        return Math.min(width * 0.13f, height * 0.17f);
    }

    private float cx(int i) {
        return width / 2f + (i == 0 ? -1 : 1) * Math.min(width * 0.2f, 130);
    }

    private float cy() {
        return height * 0.46f;
    }

    private int at(double mx, double my) {
        for (int i = 0; i < 2; i++) {
            if (Math.abs(mx - cx(i)) < r() * 1.7f && Math.abs(my - cy()) < r() * 2.1f) {
                return i;
            }
        }
        return -1;
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        float alpha = Anim.easeOutCubic(Anim.clamp01((Anim.now() - born) / 420f)), time = (Anim.now() % 1000000) / 1000f, r = r(), cy = cy();
        int now = at(mx, my);
        if (now >= 0 && now != over) {
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(NoirmSounds.RINNE_TURN.get(), now == 0 ? 0.7f : 1.25f, 0.5f));
        }
        over = now;
        g.fill(0, 0, width, height, Theme.alpha(0xFF07050C, 0.72f * alpha));
        RinnePath path = RinnePath.byId(who.path());
        Component title = Component.translatable("screen.noirm.mercy.title", who.name());
        g.drawString(font, title, Math.round((width - font.width(title)) / 2f), Math.round(cy - r * 2.35f), Theme.alpha(0xFFF1EBFF, alpha), true);
        for (int i = 0; i < 2; i++) {
            warm[i] = Mth.lerp(0.18f, warm[i], over == i ? 1f : 0f);
            float w = warm[i], cx = cx(i), big = r * (0.92f + 0.12f * w), open = i == 0 ? 0.82f + 0.18f * w : 0.62f - 0.57f * w;
            int light = i == 0 ? 0xFFE0557A : 0xFF000000 | path.color();
            IrisArt.halo(g, cx, cy, big * 0.9f, big * (1.7f + 0.25f * w), Theme.alpha(light, 0.16f + 0.22f * w), Theme.alpha(light, 0f), alpha);
            // an eye behind lids: the almond's white, the iris, and the dark that closes over it
            IrisArt.almond(g, cx, cy, big * 1.5f, big * 0.98f, open, 0xFFEDE6F6, alpha);
            clipEye(g, cx, cy, big, open, i == 0 ? null : path, time, alpha);
            for (int k = 0; k < 2; k++) {
                RinneArt.ring(g, cx, cy, big * (1.72f + 0.16f * k), big * 0.018f, k + 1 + i * 2, time * (k == 0 ? 0.12f : -0.08f), light, alpha * (0.35f + 0.5f * w));
            }
            String key = "screen.noirm.mercy." + (i == 0 ? "take" : "leave");
            Component name = Component.translatable(key);
            int y = Math.round(cy + r * 2.12f);
            g.drawString(font, name, Math.round(cx - font.width(name) / 2f), y, Theme.alpha(over == i ? 0xFFFFFFFF : 0xFFCFC4E8, alpha), true);
            y += 13;
            Component what = i == 0 ? Component.translatable(key + ".what") : Component.translatable(key + ".what", Component.translatable("path.noirm." + path.key()));
            for (FormattedCharSequence line : font.split(what, Math.round(Math.min(width * 0.36f, 230)))) {
                g.drawString(font, line, Math.round(cx - font.width(line) / 2f), y, Theme.alpha(Theme.TEXT_DIM, alpha * (0.6f + 0.4f * w)), true);
                y += 10;
            }
        }
    }

    /** The iris, with the skin's dark over what the lids cover. */
    private void clipEye(GuiGraphics g, float cx, float cy, float big, float open, RinnePath path, float time, float alpha) {
        int half = Math.round(big * 0.98f * open);
        if (half < 2) {
            return;
        }
        g.enableScissor(Math.round(cx - big * 1.5f), Math.round(cy - half), Math.round(cx + big * 1.5f), Math.round(cy + half * 0.8f));
        RinneArt.eye(g, cx, cy, big * 0.80f, 5, 0, time * 0.1f, path, time, alpha);
        g.disableScissor();
        IrisArt.lids(g, cx, cy, big * 1.5f, big * 0.98f, open, 0xFF0B0812, alpha, true);
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        int picked = at(mx, my);
        if (picked < 0 || Anim.now() - born < 350) {
            return super.mouseClicked(mx, my, button);
        }
        NoirmNetwork.sendToServer(new RinnePackets.Verdict(who.body(), picked == 0));
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(picked == 0 ? NoirmSounds.RINNE_SOUL.get() : NoirmSounds.RINNE_BOWL.get(), 1f, 0.8f));
        onClose();
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
