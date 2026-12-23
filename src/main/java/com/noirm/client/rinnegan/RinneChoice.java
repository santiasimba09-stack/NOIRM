package com.noirm.client.rinnegan;

import com.noirm.client.MangekyoEffects;
import com.noirm.client.eyes.ClientEyes;
import com.noirm.client.eyes.IrisArt;
import com.noirm.client.ui.Anim;
import com.noirm.client.ui.NoirmStyled;
import com.noirm.client.ui.Theme;
import com.noirm.client.ui.Ui;
import com.noirm.client.ui.UiSounds;
import com.noirm.network.NoirmNetwork;
import com.noirm.rinnegan.RinnePackets;
import com.noirm.sound.NoirmSounds;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;

/** Asked once: one eye, or both. Two faces look back at you; the one you point at opens its eyes wider. Pressed and held to decide. */
public final class RinneChoice extends Screen implements NoirmStyled {
    /** How long the button is held (ms): it can't be taken back. */
    private static final int SURE = 1400;

    private final long born = Anim.now();
    private final float[] wide = new float[2];
    private int over = -1, pressed = -1;
    private long pressedAt;
    private boolean decided;

    public RinneChoice() {
        super(Component.translatable("screen.noirm.rinnegan_choice"));
    }

    private float held() {
        return pressed < 0 ? 0f : Mth.clamp((Anim.now() - pressedAt) / (float) SURE, 0f, 1f);
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        float in = Anim.easeOutCubic(Mth.clamp((Anim.now() - born) / 900f, 0f, 1f)), time = (Anim.now() - born) / 1000f;
        g.fill(0, 0, width, height, Theme.alpha(0xFF07050C, in));
        over = my > height * 0.16f && my < height * 0.92f ? mx < width / 2 ? 0 : 1 : -1;
        float r = Math.min(width * 0.066f, height * 0.13f);
        Component title = Component.translatable("screen.noirm.rinnegan_choice");
        g.pose().pushPose();
        g.pose().translate(width / 2f, height * 0.075f, 0);
        g.pose().scale(1.6f, 1.6f, 1f);
        g.drawString(font, title, -font.width(title) / 2, 0, Theme.alpha(0xFFE4DAFF, in), true);
        g.pose().popPose();
        float dt = Math.min(0.1f, minecraft.getDeltaFrameTime() / 20f);
        for (int side = 0; side < 2; side++) {
            boolean on = (pressed >= 0 ? pressed : over) == side;
            wide[side] += Mth.clamp((on ? 1f : 0f) - wide[side], -dt * 4f, dt * 4f);
            float o = Anim.easeInOutCubic(wide[side]), cx = width * (side == 0 ? 0.255f : 0.745f), cy = height * 0.34f, alpha = in * (0.45f + 0.55f * o);
            float lid = (0.42f + 0.58f * o) * blink(time + side * 2.7f), w = r * 1.42f, h = r * 0.84f;
            for (int eye = 0; eye < 2; eye++) { // as they'd face you: their left eye is on the right
                float ex = cx + (eye == 0 ? -1 : 1) * r * 1.68f;
                boolean rings = side == 1 || eye == 1;
                g.enableScissor(Math.round(ex - w), Math.round(cy - h * 1.2f), Math.round(ex + w), Math.round(cy + h * 1.2f));
                IrisArt.almond(g, ex, cy, w, h, lid, 0xFFEDE6DC, alpha);
                if (rings) {
                    IrisArt.almond(g, ex, cy, w, h, lid, RinneArt.DEEP, alpha);
                    RinneArt.eye(g, ex, cy, r * 1.48f, 5f, side == 0 ? 1f : 0f, time * 0.12f, null, time, alpha);
                } else {
                    MangekyoEffects.drawPattern(g, ex, cy, Math.round(r * 1.62f), Math.max(0, ClientEyes.state().pattern()), time * 14f, alpha);
                }
                IrisArt.lids(g, ex, cy, w, h, lid, 0xFF07050C, in);
                g.disableScissor();
            }
            if (on && held() > 0) {
                for (int k = 0; k < 3; k++) {
                    float past = Mth.frac(time * 0.7f + k / 3f);
                    RinneArt.ring(g, cx, cy, r * (2.4f + 2.2f * past) * (0.6f + held()), 0.9f, k, time * 0.2f, 0xFFCDBEFF, 0.6f * (1 - past) * held());
                }
            }
            String key = side == 0 ? "one" : "both";
            Component name = Component.translatable("screen.noirm.rinnegan_choice." + key);
            int ty = Math.round(cy + r * 1.75f);
            g.drawString(font, name, Math.round(cx - font.width(name) / 2f), ty, Theme.alpha(0xFFFFFFFF, alpha), true);
            ty += 15;
            float small = Ui.smallScale();
            int tw = Math.round(Math.min(230, width / 2f - 30) / small);
            for (int line = 1; line <= 4; line++) {
                for (FormattedCharSequence one : font.split(Component.translatable("screen.noirm.rinnegan_choice." + key + "." + line), tw)) {
                    g.pose().pushPose();
                    g.pose().translate(cx - font.width(one) * small / 2f, ty, 0);
                    g.pose().scale(small, small, 1f);
                    g.drawString(font, one, 0, 0, Theme.alpha(line == 4 ? 0xFFC79A9A : 0xFFD6CDE6, alpha), false);
                    g.pose().popPose();
                    ty += Math.round(10 * small) + 1;
                }
                ty += 4;
            }
        }
        Component hint = Component.translatable("screen.noirm.rinnegan_choice.hold");
        g.drawString(font, hint, (width - font.width(hint)) / 2, height - 16, Theme.alpha(Theme.TEXT_DIM, in * (0.7f + 0.3f * Mth.sin(time * 2f))), true);
        if (held() >= 1f && !decided) {
            decided = true;
            NoirmNetwork.sendToServer(new RinnePackets.Say(RinnePackets.Say.CHOOSE, pressed));
            onClose();
        }
    }

    private static float blink(float time) {
        float t = time % 6.1f;
        return t < 0.18f ? Math.abs(t - 0.09f) / 0.09f : 1f;
    }

    @Override
    public boolean mouseClicked(double mx, double my, int button) {
        if (over >= 0) {
            pressed = over;
            pressedAt = Anim.now();
            UiSounds.click();
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(NoirmSounds.RINNE_BOWL.get(), pressed == 0 ? 0.9f : 0.67f, 0.7f));
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double mx, double my, int button) {
        pressed = -1;
        return true;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
