package com.noirm.wear;

import java.util.Locale;

/** Where something is worn, bottom to top: on the skin, as armour (Minecraft's own four slots), on top of everything, or carried. */
public enum WearSlot {
    LEGS(Kind.SKIN), UNDER(Kind.SKIN), BOTTOM(Kind.SKIN), FEET(Kind.SKIN), TOP(Kind.SKIN), HANDS(Kind.SKIN),
    ARMOR_FEET(Kind.ARMOUR), ARMOR_LEGS(Kind.ARMOUR), ARMOR_CHEST(Kind.ARMOUR), ARMOR_HEAD(Kind.ARMOUR),
    BELT(Kind.OVER), NECK(Kind.OVER), FACE(Kind.OVER), FOREHEAD(Kind.OVER), CLOAK(Kind.OVER),
    BACK(Kind.CARRIED), LEFT_HIP(Kind.CARRIED), RIGHT_HIP(Kind.CARRIED), POUCH(Kind.CARRIED);

    public enum Kind { SKIN, ARMOUR, OVER, CARRIED }

    public final Kind kind;

    WearSlot(Kind kind) {
        this.kind = kind;
    }

    public String key() {
        return name().toLowerCase(Locale.ROOT);
    }
}
