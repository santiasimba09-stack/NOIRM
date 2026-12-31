package com.noirm.client.wear;

import com.noirm.gear.MaskItem;
import com.noirm.wear.Wardrobe;
import com.noirm.wear.Wearables;
import com.noirm.wear.Worn;
import net.minecraft.world.item.DyeableLeatherItem;
import net.minecraft.world.item.ItemStack;

/** Items whose look follows something on them: a mask pushed aside, a dyed cape. */
final class SpecialLooks {
    private SpecialLooks() {}

    /** The garment as this very item wears it, or null to leave it out. */
    static Worn of(ItemStack stack, Worn worn) {
        if (stack.getItem() instanceof DyeableLeatherItem dye && dye.hasCustomColor(stack)) {
            return new Worn(worn.garment(), dye.getColor(stack), worn.second(), worn.trim(), worn.length(), worn.pattern(), worn.patternColour(), worn.crest(), worn.own(), worn.crestPlace());
        }
        String id = worn.garment().id();
        if (id.startsWith("band_") && !id.endsWith("_tilt") && stack.hasTag() && stack.getTag().getInt(Wearables.BAND) > 0) {
            var moved = Wardrobe.garment(id + Wearables.BAND_PLACES[stack.getTag().getInt(Wearables.BAND) % Wearables.BAND_PLACES.length]);
            return moved == null ? worn : other(worn, moved);
        }
        if (stack.getItem() instanceof com.noirm.gear.WheelCoatItem) {
            int path = com.noirm.gear.WheelCoatItem.path(stack).color() & 0xFFFFFF;
            return new Worn(worn.garment(), worn.main(), path, worn.trim(), 1f, 0, 0, "", new byte[0], 0);
        }
        if (MaskItem.isAside(stack)) {
            var aside = Wardrobe.garment(worn.garment().id() + "_aside");
            return aside == null ? worn : other(worn, aside);
        }
        return worn;
    }

    private static Worn other(Worn worn, com.noirm.wear.Garment garment) {
        return new Worn(garment, worn.main(), worn.second(), worn.trim(), 1f, 0, 0, "", new byte[0], 0);
    }
}
