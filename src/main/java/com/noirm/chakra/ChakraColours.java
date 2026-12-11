package com.noirm.chakra;

import java.util.List;
import java.util.Locale;

/** Names for chakra colours ("pale blue", "crimson"), and colours by name for commands (wave 5). */
public final class ChakraColours {
    /** The named colours commands accept, with their RGB. Black, white and gold are the rare ones. */
    public static final List<Named> NAMED = List.of(
            new Named("blue", 0x3A8CFF), new Named("sky", 0x8AD8FF), new Named("teal", 0x2FD0B8), new Named("green", 0x4AE06A),
            new Named("yellow", 0xFFE14A), new Named("orange", 0xFF9A2A), new Named("red", 0xFF3A2A), new Named("crimson", 0xB0102A),
            new Named("pink", 0xFF7AC8), new Named("violet", 0xA06AFF), new Named("purple", 0x7A2AD0),
            new Named("black", 0x14101C), new Named("white", 0xF4F6FF), new Named("gold", 0xFFC830));

    public record Named(String name, int rgb) {}

    private ChakraColours() {}

    /** A colour by name or "#RRGGBB"; -1 if neither. */
    public static int parse(String text) {
        String s = text.toLowerCase(Locale.ROOT).trim();
        for (Named n : NAMED) {
            if (n.name().equals(s)) {
                return n.rgb();
            }
        }
        String hex = s.startsWith("#") ? s.substring(1) : s;
        if (hex.length() == 6) {
            try {
                return Integer.parseInt(hex, 16);
            } catch (NumberFormatException ignored) {
                return -1;
            }
        }
        return -1;
    }

    /** The lang key of the nearest name for a colour ({@code chakra.noirm.colour.<name>}). */
    public static String nameKey(int rgb) {
        return "chakra.noirm.colour." + name(rgb);
    }

    public static String name(int rgb) {
        if (rgb == 0) {
            return "blue";
        }
        float r = ((rgb >> 16) & 0xFF) / 255f, g = ((rgb >> 8) & 0xFF) / 255f, b = (rgb & 0xFF) / 255f;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        float v = max, s = max <= 0f ? 0f : (max - min) / max;
        if (v < 0.22f) {
            return "black";
        }
        if (s < 0.14f) {
            return v > 0.8f ? "white" : "grey";
        }
        float h;
        if (max == r) {
            h = 60f * (((g - b) / (max - min)) % 6f);
        } else if (max == g) {
            h = 60f * (((b - r) / (max - min)) + 2f);
        } else {
            h = 60f * (((r - g) / (max - min)) + 4f);
        }
        if (h < 0) {
            h += 360f;
        }
        if (h < 12f || h >= 345f) {
            return v < 0.75f ? "crimson" : "red";
        }
        if (h < 38f) {
            return "orange";
        }
        if (h < 50f) {
            return s > 0.6f ? "gold" : "orange";
        }
        if (h < 68f) {
            return "yellow";
        }
        if (h < 160f) {
            return "green";
        }
        if (h < 185f) {
            return "teal";
        }
        if (h < 205f) {
            return "sky";
        }
        if (h < 250f) {
            return "blue";
        }
        if (h < 275f) {
            return "violet";
        }
        if (h < 310f) {
            return "purple";
        }
        return "pink";
    }
}
