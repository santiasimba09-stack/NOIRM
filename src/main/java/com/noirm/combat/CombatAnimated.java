package com.noirm.combat;

import net.minecraft.resources.ResourceLocation;

/**
 * A non-player fighter whose client model plays the same keyframe animations as players do.
 * The combat system calls this (server side) when a move or dodge starts; the entity syncs it
 * to clients, which play {@code animation} stretched to {@code durationTicks}.
 */
public interface CombatAnimated {
    void playCombatAnimation(ResourceLocation animation, int durationTicks);

    /** As above, fading in over {@code blendTicks} (> 0) instead of the animation's own blend (Garou's copied moves). */
    default void playCombatAnimation(ResourceLocation animation, int durationTicks, int blendTicks) {
        playCombatAnimation(animation, durationTicks);
    }

    /**
     * The fighter's sub-stance changed (or its style did): sync the stance it shows. {@code stance}
     * is null when the style lists none (the client then picks the style's own).
     */
    default void setCombatStance(ResourceLocation stance, SubStance subStance, int switchTicks) {
    }
}
