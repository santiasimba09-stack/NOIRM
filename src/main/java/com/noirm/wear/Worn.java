package com.noirm.wear;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.ItemStack;

import java.util.Arrays;

/**
 * A garment as somebody wears it. The item carries what was changed about it in its "Wear" tag; anything not written there is as made.
 *
 * @param main       its colours
 * @param length     how far the sleeves or legs are rolled up; 1: as made, 0: as short as it goes
 * @param pattern    a pattern over the main colour (an index in {@link Patterns}), 0: plain
 * @param crest      what is sewn on: "" nothing, a crest's name, or "own"
 * @param own        the wearer's own crest ({@link OwnCrest}), if that is what is sewn on
 * @param crestPlace where: 0 the back, 1 the chest, 2 the shoulders
 */
public record Worn(Garment garment, int main, int second, int trim, float length, int pattern, int patternColour, String crest, byte[] own, int crestPlace) {
    public static final String TAG = "Wear";
    private static final byte[] NONE = new byte[0];

    public static Worn of(Garment g) {
        return new Worn(g, g.colours()[0], g.colours()[1], g.colours()[2], 1f, 0, 0xFFFFFF, "", NONE, 0);
    }

    /** The same with what the item says about it. */
    public Worn with(ItemStack stack) {
        CompoundTag tag = stack.hasTag() ? stack.getTagElement(TAG) : null;
        return tag == null ? this : new Worn(garment, tag.contains("A") ? tag.getInt("A") : main, tag.contains("B") ? tag.getInt("B") : second,
                tag.contains("C") ? tag.getInt("C") : trim, tag.contains("L") ? Math.max(0f, Math.min(1f, tag.getFloat("L"))) : length,
                tag.contains("P") ? tag.getInt("P") : pattern, tag.contains("Pc") ? tag.getInt("Pc") : patternColour, tag.getString("K"), tag.getByteArray("Own"), tag.getInt("Kp"));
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
        String s = garment.id() + '.' + Integer.toHexString(main) + '.' + Integer.toHexString(second) + '.' + Integer.toHexString(trim);
        if (pattern != 0) {
            s += ".p" + pattern + '.' + Integer.toHexString(patternColour);
        }
        return crest.isEmpty() ? s : s + ".k" + crest + crestPlace + (own.length == 0 ? "" : "." + Arrays.hashCode(own));
    }

    /** "id", "id#rrggbb#rrggbb#rrggbb", "id@0.5", "id%pattern:rrggbb": the short way to write one (wear/looks.json). */
    public static Worn parse(String s) {
        float length = 1f;
        int pattern = 0, ink = 0xFFFFFF, p = s.indexOf('%');
        if (p >= 0) {
            String[] how = s.substring(p + 1).split(":");
            pattern = Integer.parseInt(how[0]);
            ink = Integer.parseInt(how[1], 16);
            s = s.substring(0, p);
        }
        int at = s.indexOf('@');
        if (at >= 0) {
            length = Float.parseFloat(s.substring(at + 1));
            s = s.substring(0, at);
        }
        String[] a = s.split("#", -1);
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
        return new Worn(g, c[0], c[1], c[2], length, pattern, ink, "", NONE, 0);
    }
}
