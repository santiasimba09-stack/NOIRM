package com.noirm.wear;

import com.noirm.gear.Drapes;

import java.util.List;
import java.util.Set;

/**
 * One kind of clothing ({@code assets/noirm/wear/wardrobe.json}, made by {@code tools/wear/gen_wear.py}).
 *
 * @param colours its three colours as made: main, second, trim
 * @param skin    which channels are painted on the skin ("0", "1", "2", "r": its own colours)
 * @param mesh    which channels the part that stands off the body has (empty: it has none)
 * @param drape   the same for the cloth that hangs and moves
 * @param drapes  that cloth ({@code gear/Drapes})
 * @param sleeve  how long its sleeves are as made, in model pixels from the shoulder; 0: none
 * @param leg     the same from the hip
 * @param hides   what it covers whole: "feet", "hands", "hair", "crown" (only the top of the hair), "face"
 * @param crests  where a crest can go
 * @param item    worn as an item of its own (otherwise it is only the look of another item)
 * @param glows   its trim is lit from inside
 */
public record Garment(String id, WearSlot slot, int[] colours, String skin, String mesh, List<String> drape, List<Drapes.Part> drapes, float sleeve, float leg,
                      Set<String> hides, List<Place> crests, boolean item, int price, boolean glows) {
    /** Sleeves and legs can be rolled up to this at the least. */
    public static final float SHORTEST = 1.5f;

    /** A place for a crest: 0 the back, 1 the chest, 2 the shoulders; in which picture ("s" the skin, "m" the mesh, "d0" its first cloth), where, how big (model pixels). */
    public record Place(int where, String picture, float u, float v, float w, float h) {}
}
