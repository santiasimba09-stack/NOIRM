package com.noirm.client.creator;

import net.minecraft.util.Mth;

/** Hue, strength and light of a colour, each 0 to 1. */
final class Colours {
    private Colours() {}

    static float[] hsv(int rgb) {
        float r = (rgb >> 16 & 255) / 255f;
        float g = (rgb >> 8 & 255) / 255f;
        float b = (rgb & 255) / 255f;
        float max = Math.max(r, Math.max(g, b));
        float d = max - Math.min(r, Math.min(g, b));
        float h = d == 0 ? 0 : max == r ? (g - b) / d % 6f : max == g ? (b - r) / d + 2f : (r - g) / d + 4f;
        return new float[] {(h / 6f + 1f) % 1f, max == 0 ? 0 : d / max, max};
    }

    static int rgb(float[] hsv) {
        return Mth.hsvToRgb(Math.min(0.9999f, hsv[0]), hsv[1], hsv[2]) & 0xFFFFFF;
    }
}
