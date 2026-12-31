package com.noirm.wear;

import java.util.Set;

/**
 * One kind of clothing ({@code assets/noirm/wear/wardrobe.json}, made by {@code tools/wear/gen_wear.py}).
 *
 * @param colours its three colours as made: main, second, trim
 * @param skin    which channels are painted on the skin ("0", "1", "2", "r": its own colours)
 * @param mesh    which channels the part that stands off the body has (empty: it has none)
 * @param sleeve  how long its sleeves are as made, in model pixels from the shoulder; 0: none
 * @param leg     the same from the hip
 * @param hides   what it covers whole: "feet", "hands", "hair"
 */
public record Garment(String id, WearSlot slot, int[] colours, String skin, String mesh, float sleeve, float leg, Set<String> hides) {
    /** Something painted on the skin of the sleeves or legs can be rolled up to this at the least. */
    public static final float SHORTEST = 1.5f;
}
