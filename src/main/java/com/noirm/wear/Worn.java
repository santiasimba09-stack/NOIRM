package com.noirm.wear;

import java.util.Arrays;

/**
 * A garment as somebody wears it: its colours and how far the sleeves or legs are rolled up.
 *
 * @param length 1: as made, 0: as short as it goes
 */
public record Worn(Garment garment, int main, int second, int trim, float length) {
    public static Worn of(Garment g) {
        return new Worn(g, g.colours()[0], g.colours()[1], g.colours()[2], 1f);
    }

    public int colour(char channel) {
        return switch (channel) { case '0' -> main; case '1' -> second; default -> trim; };
    }

    /** How long the sleeves (or legs) are now, in model pixels; 99 if it has none. */
    public float limb(float made) {
        return made <= 0f || length >= 1f ? 99f : Garment.SHORTEST + (made - Garment.SHORTEST) * Math.max(0f, length);
    }

    /** Everything its painted picture depends on. */
    public String key() {
        return garment.id() + '.' + Integer.toHexString(main) + '.' + Integer.toHexString(second) + '.' + Integer.toHexString(trim);
    }

    /** "id", "id#rrggbb#rrggbb#rrggbb", "id@0.5": the short way to write one, for ninja looks and tests. */
    public static Worn parse(String s) {
        float length = 1f;
        int at = s.indexOf('@');
        if (at >= 0) {
            length = Float.parseFloat(s.substring(at + 1));
            s = s.substring(0, at);
        }
        String[] a = s.split("#");
        Garment g = Wardrobe.garment(a[0]);
        if (g == null) {
            return null;
        }
        int[] c = Arrays.copyOf(g.colours(), 3);
        for (int i = 1; i < a.length && i <= 3; i++) {
            if (!a[i].isEmpty()) {
                c[i - 1] = Integer.parseInt(a[i], 16);
            }
        }
        return new Worn(g, c[0], c[1], c[2], length);
    }
}
