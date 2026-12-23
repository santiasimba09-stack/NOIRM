package com.noirm.rinnegan;

import java.util.Locale;

/**
 * The seven paths of the wheel (docs/WAVE_RINNEGAN.md). Six are the realms of the Wheel of Life, each with a mood, a colour and
 * two powers on the same two keys; the seventh is what stands outside the wheel. {@code tone} is the pitch its rings sound at.
 */
public enum RinnePath {
    DEVA("天", 0xB9A4FF, 0.62f),
    ASURA("修", 0xFF7A3C, 0.74f),
    ANIMAL("獣", 0xC8A060, 0.83f),
    PRETA("餓", 0x5AD0B0, 0.94f),
    HUMAN("人", 0x9FD8FF, 1.05f),
    NARAKA("獄", 0xE8485A, 0.55f),
    OUTER("外", 0x9BE86A, 0.48f);

    private final String glyph;
    private final int color;
    private final float tone;

    RinnePath(String glyph, int color, float tone) {
        this.glyph = glyph;
        this.color = color;
        this.tone = tone;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public String glyph() {
        return glyph;
    }

    /** 0xRRGGBB. */
    public int color() {
        return color;
    }

    public float tone() {
        return tone;
    }

    public static RinnePath byId(int id) {
        RinnePath[] all = values();
        return all[Math.floorMod(id, all.length)];
    }

    public static RinnePath byKey(String key) {
        for (RinnePath path : values()) {
            if (path.key().equals(key)) {
                return path;
            }
        }
        return DEVA;
    }
}
