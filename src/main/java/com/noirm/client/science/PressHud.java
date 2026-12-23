package com.noirm.client.science;

import com.noirm.science.SciencePackets;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;

/**
 * The chakra press's dial (docs/WAVE_SCIENCE.md), above the hotbar: a half circle with the target band glowing on
 * it and the needle swinging across. Use the press when the needle is inside the band. A hit flashes the band white and
 * shrinks it; a miss flashes red. The streak and the best streak sit under it.
 */
public final class PressHud {
    private static long flashAt = -100;
    private static int flashKind;

    private PressHud() {}

    static void flash(int result) {
        flashAt = ScienceClient.now();
        flashKind = result;
    }

    /** The needle {@code ticks} after the last state: a triangle wave between 0 and 1. */
    static float needle(SciencePackets.PressState s, float ticks) {
        float p = s.needle() + s.dir() * s.speed() * ticks;
        float x = ((p % 2f) + 2f) % 2f;
        return x <= 1f ? x : 2f - x;
    }

    static void render(GuiGraphics g, int width, int height, float partialTick) {
        SciencePackets.PressState s = ScienceClient.pressState();
        if (s == null) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        float age = ScienceClient.pressAge() + partialTick;
        float t = ScienceClient.now() + partialTick;
        int cx = width / 2, cy = height / 2 - 14; // over the crosshair: the chat would hide it lower down
        float r = 34;
        // Track.
        g.fill(cx - 46, cy - 44, cx + 46, cy + 14, 0xC0051424);
        HoloUi.brackets(g, cx - 46, cy - 44, 92, 58, HoloUi.CYAN_DIM, 4);
        HoloUi.arc(g, cx, cy, r, Mth.PI, Mth.TWO_PI, 3f, 0x801F84B0);
        for (int i = 0; i <= 10; i++) {
            float a = Mth.PI + i * Mth.PI / 10;
            float len = i % 5 == 0 ? 6 : 3;
            HoloUi.line(g, cx + Mth.cos(a) * (r + 3), cy + Mth.sin(a) * (r + 3), cx + Mth.cos(a) * (r + 3 + len), cy + Mth.sin(a) * (r + 3 + len),
                    1f, HoloUi.CYAN_DIM);
        }
        // The band.
        float since = ScienceClient.now() - flashAt + partialTick;
        float flash = Math.max(0f, 1f - since / 8f);
        int bandColor = flashKind > 0 && flash > 0 ? HoloUi.WHITE : HoloUi.GREEN;
        float b0 = Mth.PI + (s.centre() - s.width() / 2) * Mth.PI, b1 = Mth.PI + (s.centre() + s.width() / 2) * Mth.PI;
        HoloUi.arc(g, cx, cy, r, b0, b1, 7f, HoloUi.alpha(bandColor, 0.35f + 0.25f * Mth.sin(t * 0.3f)));
        HoloUi.arc(g, cx, cy, r, b0, b1, 3f, bandColor);
        // The needle.
        float v = needle(s, age);
        float a = Mth.PI + v * Mth.PI;
        boolean inside = Math.abs(v - s.centre()) <= s.width() / 2;
        int needleColor = inside ? HoloUi.GREEN : HoloUi.CYAN;
        HoloUi.glowLine(g, cx, cy, cx + Mth.cos(a) * (r + 6), cy + Mth.sin(a) * (r + 6), needleColor);
        HoloUi.dot(g, cx + Mth.cos(a) * r, cy + Mth.sin(a) * r, 4, HoloUi.alpha(needleColor, 0.8f));
        HoloUi.dot(g, cx, cy, 3, HoloUi.WHITE);
        if (flashKind < 0 && flash > 0) {
            g.fill(cx - 46, cy - 44, cx + 46, cy + 14, HoloUi.alpha(HoloUi.PINK, flash * 0.35f));
        }
        Component streak = Component.translatable("hud.noirm.press.streak", s.streak(), s.best());
        g.drawString(mc.font, streak, cx - mc.font.width(streak) / 2, cy + 3, s.streak() > 0 ? HoloUi.GOLD : HoloUi.CYAN, false);
        Component misses = Component.translatable("hud.noirm.press.misses", s.misses(), com.noirm.science.Machines.PRESS_MAX_MISSES);
        g.pose().pushPose();
        g.pose().translate(cx, cy - 61, 0);
        g.pose().scale(0.75f, 0.75f, 1f);
        g.drawString(mc.font, Component.translatable("hud.noirm.press.hint"), -mc.font.width(Component.translatable("hud.noirm.press.hint")) / 2, 0,
                HoloUi.WHITE, true);
        g.drawString(mc.font, misses, -mc.font.width(misses) / 2, 10, s.misses() > 6 ? HoloUi.PINK : HoloUi.CYAN, true);
        g.pose().popPose();
    }
}
