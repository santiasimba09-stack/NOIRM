package com.noirm.wear;

import java.util.List;
import java.util.Locale;
import java.util.stream.Stream;

/** Where something is worn, bottom to top: on the skin, as armour (Minecraft's own four slots), on top of everything, or carried. */
public enum WearSlot {
    LEGS(Kind.SKIN), UNDER(Kind.SKIN), BOTTOM(Kind.SKIN), FEET(Kind.SKIN), TOP(Kind.SKIN), HANDS(Kind.SKIN),
    ARMOR_FEET(Kind.ARMOUR), ARMOR_LEGS(Kind.ARMOUR), ARMOR_CHEST(Kind.ARMOUR), ARMOR_HEAD(Kind.ARMOUR),
    BELT(Kind.OVER), NECK(Kind.OVER), FACE(Kind.OVER), FOREHEAD(Kind.OVER), CLOAK(Kind.OVER),
    BACK(Kind.CARRIED), LEFT_HIP(Kind.CARRIED), RIGHT_HIP(Kind.CARRIED), POUCH(Kind.CARRIED),
    /** Weights on wrists, ankles and chest, under everything ({@code workout/Weights}). */
    WEIGHTS(Kind.CARRIED);

    public enum Kind { SKIN, ARMOUR, OVER, CARRIED }

    /** The places that are ours, in the order they are kept and shown: everything but Minecraft's armour slots. */
    public static final List<WearSlot> OURS = List.of(UNDER, TOP, BOTTOM, HANDS, LEGS, FEET, CLOAK, NECK, BELT, FOREHEAD, FACE, BACK, LEFT_HIP, RIGHT_HIP, POUCH, WEIGHTS);

    public final Kind kind;

    WearSlot(Kind kind) {
        this.kind = kind;
    }

    /** Its number among {@link #OURS}, or -1 for armour. */
    public int index() {
        return OURS.indexOf(this);
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }

    public static Stream<WearSlot> ours() {
        return OURS.stream();
    }
}
