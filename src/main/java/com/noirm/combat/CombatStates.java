package com.noirm.combat;

import net.minecraft.world.entity.LivingEntity;

import java.util.Map;

/**
 * Finds each fighter's {@link CombatState}, per body ({@link com.noirm.data.BodyMaps}): a player who respawns is a
 * new entity with the same id and starts with a fresh state, not the dead body's. When an entity is gone, its state
 * is garbage-collected. Server thread only.
 */
public final class CombatStates {
    private static final Map<LivingEntity, CombatState> STATES = com.noirm.data.BodyMaps.weak();

    private CombatStates() {}

    /** The entity's state, created on first use. */
    public static CombatState get(LivingEntity entity) {
        if (entity == null) {
            return new CombatState(); // (nobody: a blank state that nothing keeps)
        }
        return STATES.computeIfAbsent(entity, e -> new CombatState());
    }

    /** The entity's state, or null if it has never fought. */
    public static CombatState getIfPresent(LivingEntity entity) {
        return entity == null ? null : STATES.get(entity);
    }
}
