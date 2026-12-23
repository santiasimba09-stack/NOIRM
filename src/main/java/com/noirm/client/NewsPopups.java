package com.noirm.client;

import com.noirm.Noirm;
import com.noirm.client.ui.HudKit;
import com.noirm.client.ui.Theme;
import com.noirm.living.news.NewsTier;
import com.noirm.sound.NoirmSounds;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;

/**
 * World-news popups in three sizes (docs/WAVE_UNIQUE.md, "World news"): a small banner sliding down at the top
 * (local), an ink scroll unrolling under it with a paper sound (regional), and a full-screen brush-stroke title over a
 * dimmed screen with a drum hit (world). One at a time; the rest wait in a short queue.
 */
public final class NewsPopups {
    private record Popup(NewsTier tier, Component title, Component text) {
        long millis() {
            return switch (tier) {
                case LOCAL -> 4500L;
                case REGIONAL -> 6500L;
                case WORLD -> 7500L;
            };
        }
    }

    private static final Deque<Popup> QUEUE = new ArrayDeque<>();
    private static Popup current;
    private static long startedAt;

    private NewsPopups() {}

    public static void show(NewsTier tier, Component title, Component text) {
        if (QUEUE.size() < 6) {
            QUEUE.add(new Popup(tier, title, text));
        }
    }

    private static void begin(Popup popup) {
        current = popup;
        startedAt = System.currentTimeMillis();
        Minecraft mc = Minecraft.getInstance();
        if (popup.tier == NewsTier.REGIONAL) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(NoirmSounds.NEWS_SCROLL.get(), 1f, 0.9f));
        } else if (popup.tier == NewsTier.WORLD) {
            mc.getSoundManager().play(SimpleSoundInstance.forUI(NoirmSounds.NEWS_DRUM.get(), 1f, 1f));
        }
    }

    private static void render(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        long now = System.currentTimeMillis();
        if (current == null || now - startedAt > current.millis()) {
            current = null;
            Popup next = com.noirm.client.rinnegan.RinneOpening.running() ? null : QUEUE.poll(); // one title at a time
            if (next == null) {
                return;
            }
            begin(next);
        }
        float t = (now - startedAt) / (float) current.millis();
        float fade = Mth.clamp(Math.min(t / 0.08f, (1f - t) / 0.12f), 0f, 1f);
        Font font = Minecraft.getInstance().font;
        switch (current.tier) {
            case LOCAL -> banner(g, font, width, t, fade);
            case REGIONAL -> scroll(g, font, width, t, fade);
            case WORLD -> brush(g, font, width, height, t, fade);
        }
    }

    /** Local: a thin dark strip that slides down to just under the HUD, a red seal dot, title and line. */
    private static void banner(GuiGraphics g, Font font, int width, float t, float fade) {
        int w = Math.min(260, width - 20);
        int x = width / 2 - w / 2;
        int y = Math.round(24 + 28 * Mth.clamp(t / 0.08f, 0f, 1f)); // slides down to just under the HUD bars
        g.fill(x, y, x + w, y + 24, Theme.fade(0xE0100C0C, fade));
        g.fill(x, y + 23, x + w, y + 24, Theme.fade(Theme.SEAL, fade));
        g.fill(x + 6, y + 8, x + 10, y + 12, Theme.fade(Theme.SEAL, fade));
        HudKit.text(g, font, current.title, x + 14, y + 3, Theme.GOLD, fade);
        HudKit.text(g, font, cut(font, current.text, w - 20), x + 14, y + 13, Theme.TEXT_DIM, fade);
    }

    /** Regional: a parchment scroll that unrolls sideways from its centre, wooden rods at both ends, ink text. */
    private static void scroll(GuiGraphics g, Font font, int width, float t, float fade) {
        int full = Math.min(300, width - 30);
        float open = Mth.clamp(t / 0.15f, 0f, 1f);
        open = 1f - (1f - open) * (1f - open);
        int w = Math.max(8, Math.round(full * open));
        List<FormattedCharSequence> lines = font.split(current.text, full - 24);
        int h = 26 + Math.min(3, lines.size()) * 10;
        int x = width / 2 - w / 2;
        int y = 56; // under the HUD bars (top left)
        int paper = 0xFFE9DDC0, shade = 0xFFD2C29E, ink = 0xFF1A1410;
        g.fill(x, y, x + w, y + h, Theme.fade(paper, fade));
        g.fill(x, y + h - 3, x + w, y + h, Theme.fade(shade, fade));
        for (int i = 0; i < w; i += 7) { // fibres
            g.fill(x + i, y + 2 + (i * 13) % (h - 4), x + i + 3, y + 3 + (i * 13) % (h - 4), Theme.fade(shade, fade * 0.6f));
        }
        g.fill(x - 4, y - 3, x, y + h + 3, Theme.fade(0xFF4A2E1C, fade)); // rods
        g.fill(x + w, y - 3, x + w + 4, y + h + 3, Theme.fade(0xFF4A2E1C, fade));
        if (open >= 0.98f) {
            Component title = current.title;
            g.drawString(font, title, width / 2 - font.width(title) / 2, y + 5, Theme.fade(0xFF8A1E18, Math.max(fade, 0.02f)), false); // ink on paper: no dark edge
            g.fill(width / 2 - font.width(title) / 2, y + 15, width / 2 + font.width(title) / 2, y + 16, Theme.fade(0xFF8A1E18, fade * 0.7f));
            int ly = y + 20;
            for (int i = 0; i < Math.min(3, lines.size()); i++) {
                FormattedCharSequence line = lines.get(i);
                int lw = font.width(line);
                int a = Mth.clamp(Math.round(fade * 255), 4, 255);
                g.drawString(font, line, width / 2 - lw / 2, ly, (a << 24) | (ink & 0xFFFFFF), false);
                ly += 10;
            }
        }
    }

    /** World: the screen dims, a black brush stroke sweeps across the middle, a big title, then the line under it. */
    private static void brush(GuiGraphics g, Font font, int width, int height, float t, float fade) {
        g.fill(0, 0, width, height, Theme.fade(0x90000000, fade));
        float sweep = Mth.clamp(t / 0.12f, 0f, 1f);
        int cy = height / 2 - 20;
        int sw = Math.round(width * sweep);
        for (int row = -16; row <= 16; row++) { // a ragged stroke: each row a little shorter or longer
            int jag = (int) (Math.sin(row * 1.7) * 9 + Math.cos(row * 0.6) * 6);
            int edge = Math.abs(row) > 12 ? 40 : 0;
            g.fill(0, cy + row, Math.max(0, sw - edge + jag), cy + row + 1, Theme.fade(0xF0080606, fade));
        }
        g.fill(0, cy + 17, sw, cy + 18, Theme.fade(Theme.SEAL, fade));
        if (sweep >= 1f) {
            float scale = 3f;
            Component title = current.title;
            g.pose().pushPose();
            g.pose().translate(width / 2f - font.width(title) * scale / 2f, cy - 12, 0);
            g.pose().scale(scale, scale, 1f);
            HudKit.text(g, font, title, 0, 0, 0xFFF2E8D8, fade);
            g.pose().popPose();
            List<FormattedCharSequence> lines = font.split(current.text, Math.min(360, width - 40));
            int ly = cy + 26;
            for (int i = 0; i < Math.min(3, lines.size()); i++) {
                FormattedCharSequence line = lines.get(i);
                int a = Mth.clamp(Math.round(fade * 255), 4, 255);
                g.drawString(font, line, width / 2 - font.width(line) / 2, ly, (a << 24) | (Theme.GOLD & 0xFFFFFF), true);
                ly += 11;
            }
        }
    }

    private static String cut(Font font, Component text, int w) {
        String s = text.getString();
        return font.width(s) <= w ? s : font.plainSubstrByWidth(s, w - font.width("…")) + "…";
    }

    /** Registers the overlay while the game loads. */
    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class NewsPopupRegistration {
        private NewsPopupRegistration() {}

        @SubscribeEvent
        public static void registerNewsOverlay(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("world_news", NewsPopups::render);
        }
    }
}
