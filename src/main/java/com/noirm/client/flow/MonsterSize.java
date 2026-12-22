package com.noirm.client.flow;

import com.noirm.combat.GarouMonster;
import com.noirm.combat.GarouStyle;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;

import java.util.Map;

/**
 * Garou's Monster Mode reads bigger (canon: the monster swells): the model grows a little in the mode and a little more
 * Awakened, easing in and out over about half a second. Only the drawing grows; the hitbox stays the same. Every client
 * reads the stage from the mode's speed modifier, which syncs to everyone watching (ninjas, players, yourself).
 */
public final class MonsterSize {
    /** How much bigger he draws in Monster Mode, and Awakened. */
    public static final float MONSTER = 1.08f, AWAKENED = 1.12f;
    /** Share of the way to the new size covered per tick (about half a second to settle). */
    static final float EASE_PER_TICK = 0.25f;

    private static final Map<LivingEntity, float[]> SIZE = com.noirm.data.BodyMaps.weak(); // {size, last time}

    private MonsterSize() {}

    /**
     * 0 calm, 1 Monster Mode, 2 Awakened, read from Monster Mode's speed modifier, which the server syncs to every client
     * that sees him: so a ninja mid-leap, another player and your own Garou all grow alike.
     */
    static int stage(LivingEntity entity) {
        AttributeInstance speed = entity.getAttribute(Attributes.MOVEMENT_SPEED);
        AttributeModifier mode = speed == null ? null : speed.getModifier(GarouMonster.SPEED_ID);
        if (mode == null || mode.getAmount() <= 0) {
            return 0;
        }
        return mode.getAmount() >= (GarouStyle.MONSTER_SPEED + GarouStyle.AWAKENED_SPEED) / 2f ? 2 : 1;
    }

    /** The scale to draw {@code entity} at this frame (1 for nearly everyone). */
    public static float scale(LivingEntity entity, float partialTick) {
        int stage = stage(entity);
        float target = stage >= 2 ? AWAKENED : stage == 1 ? MONSTER : 1f;
        float[] size = SIZE.get(entity);
        if (size == null) {
            if (target == 1f) {
                return 1f; // the common case: nothing stored, nothing to ease
            }
            size = new float[] {1f, entity.tickCount + partialTick};
            SIZE.put(entity, size);
        }
        float time = entity.tickCount + partialTick;
        float dt = Math.max(0f, Math.min(5f, time - size[1]));
        size[1] = time;
        size[0] += (target - size[0]) * Math.min(1f, dt * EASE_PER_TICK);
        if (Math.abs(target - size[0]) < 0.002f) {
            size[0] = target;
            if (target == 1f) {
                SIZE.remove(entity);
            }
        }
        return size[0];
    }
}
