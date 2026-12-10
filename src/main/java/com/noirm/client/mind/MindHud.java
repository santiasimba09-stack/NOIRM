package com.noirm.client.mind;

import com.noirm.Noirm;
import com.noirm.client.science.HoloUi;
import com.noirm.mind.MindPackets;
import com.noirm.mind.TrialLogic;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The mindscape's HUD (docs/WAVE_SCIENCE.md S2): ink and moonlight, not the lab's cyan. In the hall, a quiet title and
 * the way out (sneak), with a ring that fills as you wake. In a trial: its name, a slow 3-2-1 of ink drops, the gauge
 * (the illusion's grip, the tug of war with the beast, how far the dark self accepts you, the takeover, Kāma's pull),
 * the time, and the edges of the screen closing in as things go badly. The end: a banner in the mood colour.
 */
public final class MindHud {
    private static final int INK = 0xD0050608, PAPER = 0xFFEDE6D6;

    private MindHud() {}

    static void render(ForgeGui gui, GuiGraphics g, float partialTick, int width, int height) {
        Minecraft mc = gui.getMinecraft();
        MindPackets.State s = ClientMind.state();
        if (!s.active() || mc.options.hideGui) {
            return;
        }
        Font font = mc.font;
        float t = ClientMind.now() + partialTick;
        float[] mood = ClientMind.mood();
        int moodRgb = ((int) (mood[0] * 255) << 16) | ((int) (mood[1] * 255) << 8) | (int) (mood[2] * 255);
        int moodColor = 0xFF000000 | moodRgb;
        TrialLogic.Gauge gauge = TrialLogic.Gauge.values()[Mth.clamp(s.gauge(), 0, TrialLogic.Gauge.values().length - 1)];
        float meter = s.meter() / 100f;

        // The edges close in: the grip, the takeover, the pull, the tug when you're losing it.
        float dread = switch (gauge) {
            case GRIP, TAKEOVER -> meter;
            case PULL -> meter * (0.75f + 0.25f * Mth.sin(t * 0.35f));
            case TUG -> Mth.clamp((0.5f - meter) * 2f, 0f, 1f);
            default -> 0f;
        };
        vignette(g, width, height, 0.25f + 0.55f * dread, dread > 0.5f ? 0x30000A : 0x000000);
        if (gauge == TrialLogic.Gauge.PULL || gauge == TrialLogic.Gauge.TAKEOVER) {
            vignette(g, width, height, dread * 0.45f * (0.6f + 0.4f * Mth.sin(t * 0.5f)), moodRgb);
        }

        int cx = width / 2;
        if (s.trial().isEmpty()) {
            // The hall: a quiet title, the way out, the wake ring.
            Component title = Component.translatable("mind.noirm.hud.hall");
            inkText(g, font, title, cx, 10, PAPER);
            Component hint = Component.translatable("mind.noirm.hud.hall_hint");
            g.drawString(font, hint, cx - font.width(hint) / 2, 22, HoloUi.alpha(PAPER, 0.55f), false);
            if (s.wake() > 0f) {
                ring(g, cx, height - 70, 12, s.wake(), moodColor);
                Component wake = Component.translatable("mind.noirm.hud.waking");
                g.drawString(font, wake, cx - font.width(wake) / 2, height - 52, PAPER, false);
            }
            return;
        }

        // The trial's name on a strip of ink.
        Component name = Component.translatable("mind.noirm.trial." + s.trial());
        int w = Math.max(150, font.width(name) + 90); // room for the clock at its right end
        brush(g, cx - w / 2, 6, w, 16, INK);
        g.fill(cx - w / 2 + 6, 21, cx + w / 2 - 6, 22, HoloUi.alpha(moodColor, 0.8f));
        inkText(g, font, name, cx, 10, PAPER);

        // The countdown: big, slow numbers.
        if (s.countdown() > 0) {
            int left = Math.max(0, s.countdown() - (int) ClientMind.sinceState());
            if (left > 0) {
                String n = String.valueOf(left / 20 + 1);
                float frac = (left % 20) / 20f;
                HoloUi.bigText(g, font, n, cx, height / 2f - 30, 3f + frac, HoloUi.alpha(PAPER, 0.4f + 0.6f * frac));
            }
        }

        // The clock.
        int seconds = Math.max(0, s.left() - (s.over() || s.countdown() > 0 ? 0 : (int) (ClientMind.sinceState() / 20)));
        String time = String.format(java.util.Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
        boolean late = s.total() > 0 && seconds <= 10;
        g.drawString(font, time, cx + w / 2 - font.width(time) - 8, 10, late ? 0xFFFF6060 : HoloUi.alpha(PAPER, 0.8f), false);

        // The gauge.
        if (gauge != TrialLogic.Gauge.NONE) {
            int bw = 150, bx = cx - bw / 2, by = 30;
            Component label = Component.translatable("mind.noirm.gauge." + gauge.name().toLowerCase(java.util.Locale.ROOT));
            g.drawString(font, label, cx - font.width(label) / 2, by + 9, HoloUi.alpha(PAPER, 0.75f), false);
            brush(g, bx - 2, by - 2, bw + 4, 8, INK);
            int fill = (int) (bw * Mth.clamp(meter, 0f, 1f));
            int bar = switch (gauge) {
                case GRIP -> 0xFF5AA8C8;
                case ACCEPT -> 0xFFB070FF;
                case TUG -> 0xFFFFB060;
                case TAKEOVER, PULL -> 0xFFE02040;
                default -> moodColor;
            };
            if (gauge == TrialLogic.Gauge.TUG) {
                // Yours from the left, the beast's from the right; the knot is where they meet.
                g.fill(bx, by, bx + fill, by + 4, 0xFFFFE0A0);
                g.fill(bx + fill, by, bx + bw, by + 4, 0xFFE04010);
                g.fill(bx + fill - 1, by - 2, bx + fill + 1, by + 6, PAPER);
            } else {
                g.fill(bx, by, bx + fill, by + 4, bar);
                if (fill > 0) {
                    float shine = 0.5f + 0.5f * Mth.sin(t * 0.25f);
                    g.fill(bx + fill - 2, by, bx + fill, by + 4, HoloUi.alpha(0xFFFFFFFF, 0.4f + 0.4f * shine));
                }
            }
        }

        // The end: a banner.
        long since = ClientMind.sinceOver();
        if (s.over() && since >= 0) {
            float in = Mth.clamp((since + partialTick) / 12f, 0f, 1f);
            int bh = 30, by = height / 2 - 50;
            brush(g, 0, by, width, (int) (bh * in), HoloUi.alpha(INK, 0.85f));
            g.fill(0, by, width, by + 1, HoloUi.alpha(moodColor, in));
            g.fill(0, by + (int) (bh * in) - 1, width, by + (int) (bh * in), HoloUi.alpha(moodColor, in));
            if (in >= 1f) {
                Component banner = Component.translatable(s.won() ? "mind.noirm.hud.won" : "mind.noirm.hud.failed");
                HoloUi.bigText(g, font, banner.getString(), cx, by + 15, 2f, s.won() ? PAPER : 0xFFFF7070);
            }
        }
    }

    /** Dark edges, {@code strength} 0..1, in {@code rgb}. */
    private static void vignette(GuiGraphics g, int width, int height, float strength, int rgb) {
        if (strength <= 0.01f) {
            return;
        }
        int steps = 16;
        int depthX = width / 5, depthY = height / 5;
        for (int i = 0; i < steps; i++) {
            float f = 1f - i / (float) steps;
            int a = (int) (strength * 150 * f * f / steps * 3);
            int c = (Mth.clamp(a, 0, 255) << 24) | rgb;
            int dx = depthX * i / steps, dy = depthY * i / steps, sx = depthX / steps + 1, sy = depthY / steps + 1;
            g.fill(dx, 0, dx + sx, height, c);
            g.fill(width - dx - sx, 0, width - dx, height, c);
            g.fill(0, dy, width, dy + sy, c);
            g.fill(0, height - dy - sy, width, height - dy, c);
        }
    }

    /** A strip of ink with ragged ends. */
    private static void brush(GuiGraphics g, int x, int y, int w, int h, int color) {
        g.fill(x + 3, y, x + w - 3, y + h, color);
        for (int i = 0; i < h; i++) {
            int jag = (i * 7 + 3) % 4;
            g.fill(x + jag, y + i, x + 3, y + i + 1, color);
            g.fill(x + w - 3, y + i, x + w - (i * 5 + 1) % 4, y + i + 1, color);
        }
    }

    private static void inkText(GuiGraphics g, Font font, Component text, int cx, int y, int color) {
        int x = cx - font.width(text) / 2;
        g.drawString(font, text, x + 1, y + 1, 0xA0000000, false);
        g.drawString(font, text, x, y, color, false);
    }

    /** A ring filling clockwise. */
    private static void ring(GuiGraphics g, int cx, int cy, int r, float fill, int color) {
        int dots = 40;
        for (int i = 0; i < dots; i++) {
            float a = i * Mth.TWO_PI / dots - Mth.HALF_PI;
            int x = cx + (int) (Mth.cos(a) * r), y = cy + (int) (Mth.sin(a) * r);
            boolean on = i < dots * fill;
            g.fill(x - 1, y - 1, x + 1, y + 1, on ? color : 0x40FFFFFF);
        }
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class MindHudRegistration {
        private MindHudRegistration() {}

        @SubscribeEvent
        public static void registerMindOverlays(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("mindscape", MindHud::render);
        }
    }
}
