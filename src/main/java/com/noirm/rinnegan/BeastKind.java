package com.noirm.rinnegan;

import java.util.Locale;

/**
 * The eight animals of the Path of the Beasts: the old story's kinds in NOIRM's own bodies ({@code tools/beastgen/gen_wheel.py}).
 * Sizes are blocks for a beast nobody has practised with yet; {@link RinneBeast#size} grows with the path.
 */
public enum BeastKind {
    // scale: how large its model is drawn; pace: blocks a tick when it hunts; art rest: ticks between two of its own tricks
    CHAMELEON(2.2f, 1.9f, 2.6f, 130, 9, 0.34f, 5.0f, 110, 0x7AC890, 1.30f, true),
    DOG(1.9f, 1.6f, 2.7f, 110, 10, 0.44f, 3.4f, 70, 0xC05A44, 1.00f, true),
    BIRD(2.1f, 1.8f, 2.8f, 100, 8, 0.62f, 3.6f, 90, 0xE08A4A, 1.55f, true),
    RHINO(2.1f, 2.9f, 3.3f, 220, 13, 0.32f, 4.2f, 100, 0xA8A0C0, 0.62f, true),
    OX(2.1f, 2.5f, 3.6f, 200, 14, 0.34f, 4.4f, 90, 0x7E90C8, 0.70f, true),
    CENTIPEDE(1.9f, 1.8f, 1.2f, 150, 9, 0.40f, 3.6f, 130, 0xE0703A, 1.75f, false),
    LOBSTER(1.9f, 2.2f, 1.8f, 170, 12, 0.28f, 4.4f, 110, 0x6CC0D8, 1.15f, false),
    PANDA(2.0f, 2.2f, 4.2f, 320, 12, 0.28f, 3.8f, 80, 0xE8E4EC, 0.80f, false);

    public final float scale, width, height, pace, reach, voice;
    public final int life, bite, rest, color;
    /** Will it carry you? */
    public final boolean rides;

    BeastKind(float scale, float width, float height, int life, int bite, float pace, float reach, int rest, int color, float voice, boolean rides) {
        this.scale = scale;
        this.width = width;
        this.height = height;
        this.life = life;
        this.bite = bite;
        this.pace = pace;
        this.reach = reach;
        this.rest = rest;
        this.color = color;
        this.voice = voice;
        this.rides = rides;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static BeastKind byId(int id) {
        BeastKind[] all = values();
        return all[Math.floorMod(id, all.length)];
    }

    public static BeastKind byKey(String key) {
        for (BeastKind kind : values()) {
            if (kind.key().equals(key)) {
                return kind;
            }
        }
        return null;
    }
}
