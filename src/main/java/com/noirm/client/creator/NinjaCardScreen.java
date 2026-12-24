package com.noirm.client.creator;

import com.noirm.client.ui.NoirmStyled;
import com.noirm.creator.NinjaCard;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import org.lwjgl.glfw.GLFW;

/** Looking at a ninja card: yours, or one somebody handed you. Touch it to turn it over. */
public final class NinjaCardScreen extends Screen implements NoirmStyled {
    private final CardShow show;
    private final Pad pad = new Pad();
    private long last;
    private float fade;
    private boolean leaving;

    public NinjaCardScreen(NinjaCard card, boolean arrives) {
        super(Component.translatable("item.noirm.ninja_card"));
        show = new CardShow(card, arrives);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public void removed() {
        show.release();
    }

    @Override
    public void render(GuiGraphics g, int mx, int my, float partial) {
        long now = Util.getMillis();
        float dt = last == 0 ? 0f : Math.min(100f, now - last) / 50f;
        last = now;
        fade = Mth.clamp(fade + (leaving ? -dt : dt) / 5f, 0f, 1f);
        if (leaving && fade <= 0f) {
            Minecraft.getInstance().setScreen(null);
            return;
        }
        g.fill(0, 0, width, height, Desk.alpha(0x0C0706, 0.72f * fade));
        pad.begin(g, font, mx, my, dt * 3f);
        float size = Math.min(1.25f, (height - 44f) / CardPainter.H);
        show.draw(g, width / 2f, (height - 28) / 2f + (1f - fade) * 14f, size, mx, my, dt, fade);
        if (show.landed() && !leaving) {
            buttons(pad, show, width / 2, height - 24, Component.translatable("run.noirm.card.close"), "back", this::onClose);
        }
        pad.tips();
    }

    /** Turn it over, keep a picture, and the way out. */
    static void buttons(Pad pad, CardShow show, int cx, int y, Component out, String icon, Runnable leave) {
        pad.button("card_flip", "flip", Component.translatable("card.noirm.flip"), cx - 154, y, 98, 18, false, true, show::flip);
        pad.button("card_save", "camera", Component.translatable("card.noirm.save"), cx - 50, y, 98, 18, false, true, show::save);
        pad.button("card_out", icon, out, cx + 54, y, 110, 18, true, true, leave);
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        if (leaving || pad.click(x, y)) {
            return true;
        }
        if (!show.landed()) {
            show.hurry();
        } else if (show.over(x, y)) {
            show.flip();
        } else {
            onClose();
        }
        return true;
    }

    @Override
    public boolean mouseReleased(double x, double y, int button) {
        pad.release();
        return super.mouseReleased(x, y, button);
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        if (key == GLFW.GLFW_KEY_SPACE || key == GLFW.GLFW_KEY_F) {
            show.flip();
            return true;
        }
        if (Minecraft.getInstance().options.keyInventory.matches(key, scan)) {
            onClose();
            return true;
        }
        return super.keyPressed(key, scan, modifiers);
    }

    @Override
    public void onClose() {
        leaving = true;
    }
}
