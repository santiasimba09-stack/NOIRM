package com.noirm.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.noirm.Noirm;
import com.noirm.living.news.LetterItem;
import com.noirm.sound.NoirmSounds;
import com.noirm.client.ui.Theme;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraft.world.item.ItemStack;

import java.util.List;

/** A letter held open before you: it unrolls, the brush strokes come up line by line, and a click or any key rolls it up again. */
public final class LetterScreen extends Screen {
    private static final ResourceLocation SCROLL = Noirm.id("textures/gui/news/scroll.png");
    /** Seconds to unroll; seconds a line of ink takes. */
    private static final float UNROLL = .42f, LINE = .28f;

    private final Component text;
    private final long day, opened = System.currentTimeMillis();
    private long closed;

    private LetterScreen(ItemStack letter) {
        super(LetterItem.title(letter));
        text = LetterItem.text(letter);
        day = LetterItem.day(letter);
    }

    public static void open(ItemStack letter) {
        Minecraft.getInstance().setScreen(new LetterScreen(letter));
    }

    @Override
    public void render(GuiGraphics g, int mouseX, int mouseY, float partial) {
        float t = (System.currentTimeMillis() - opened) / 1000f, shut = closed == 0 ? 0 : (System.currentTimeMillis() - closed) / 1000f / .25f;
        if (shut >= 1) {
            super.onClose();
            return;
        }
        float open = Mth.clamp(t / UNROLL, 0, 1);
        open = (1 - (1 - open) * (1 - open)) * (1 - shut * shut);
        g.fill(0, 0, width, height, Theme.fade(0x70000000, open));
        int full = Math.min(300, width - 36);
        List<FormattedCharSequence> lines = font.split(text, full - 52);
        int h = Math.min(height - 24, Math.max(112, 78 + lines.size() * 11)), w = Math.max(8, Math.round(full * open)), x = (width - w) / 2, top = (height - h) / 2;
        int u = Math.round(128 * (1 - open));
        RenderSystem.enableBlend();
        g.fill(x + 4, top + 6, x + w + 5, top + h + 6, 0x50000000);
        g.blit(SCROLL, x, top, w, h, u, 0, Math.max(2, 256 - 2 * u), 128, 256, 256);
        g.blit(SCROLL, x - 7, top - 8, 12, h + 16, 240, 128, 16, 128, 256, 256);
        g.blit(SCROLL, x + w - 5, top - 8, 12, h + 16, 240, 128, 16, 128, 256, 256);
        if (open < .98f) {
            return;
        }
        int cx = width / 2, left = cx - full / 2 + 26;
        float ink = t - UNROLL;
        int tw = font.width(title);
        g.drawString(font, title, cx - tw / 2, top + 15, ink(0x8A1E18, ink * 4), false);
        int rule = Math.round((tw / 2f + 14) * Mth.clamp(ink * 3, 0, 1));
        g.fill(cx - rule, top + 27, cx + rule, top + 28, 0xB08A1E18);
        for (int i = 0; i < lines.size() && top + 36 + i * 11 < top + h - 26; i++) {
            float a = (ink - .2f - i * LINE) / LINE;
            if (a <= 0) {
                break;
            }
            int y = top + 36 + i * 11, upTo = Math.round(font.width(lines.get(i)) * Math.min(1, a)) + 2;
            g.enableScissor(left, y - 2, left + upTo, y + 11); // the brush goes along the line
            g.drawString(font, lines.get(i), left, y, 0xFF1A1410, false);
            g.disableScissor();
        }
        float sign = ink - .2f - lines.size() * LINE;
        if (sign > 0) {
            Component when = Component.translatable("gui.noirm.letter.day", day);
            g.drawString(font, when, left, top + h - 20, ink(0x6A5136, sign * 3), false);
            float press = Mth.clamp(1.7f - sign * 5, 1, 1.7f); // the seal comes down
            int s = Math.round(18 * press), sx = cx + full / 2 - 36, sy = top + h - 21;
            g.setColor(1, 1, 1, Mth.clamp(sign * 6, 0, 1));
            g.blit(SCROLL, sx - s / 2, sy - s / 2, s, s, 47, 131, 18, 24, 256, 256);
            g.setColor(1, 1, 1, 1);
        }
        Component hint = Component.translatable("gui.noirm.letter.burn");
        if (top + h + 22 < height) {
            g.drawString(font, hint, cx - font.width(hint) / 2, top + h + 12, ink(0xD8C8A8, sign * 2), true);
        }
    }

    private static int ink(int rgb, float a) {
        return Mth.clamp(Math.round(a * 255), 5, 255) << 24 | rgb;
    }

    @Override
    public boolean mouseClicked(double x, double y, int button) {
        onClose();
        return true;
    }

    @Override
    public boolean keyPressed(int key, int scan, int modifiers) {
        onClose();
        return true;
    }

    @Override
    public void onClose() {
        if (closed == 0 && System.currentTimeMillis() - opened > 250) {
            closed = System.currentTimeMillis();
            Minecraft.getInstance().getSoundManager().play(SimpleSoundInstance.forUI(NoirmSounds.NEWS_SCROLL.get(), 1.25f, .6f));
        }
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
