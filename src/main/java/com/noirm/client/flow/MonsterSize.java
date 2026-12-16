package com.noirm.client.flow;

import com.noirm.client.ClientPlayerState;
import com.noirm.entity.SparringNinja;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Garou's Monster Mode reads bigger (canon: the monster swells): the model grows a little in the mode and a little more
 * Awakened, easing in and out over about half a second. Only the drawing grows; the hitbox stays the same. Ninjas show
 * it from their synced stance; a player shows it on their own screen (the HUD knows their mode).
 */
public final class MonsterSize {
    /** How much bigger he draws in Monster Mode, and Awakened. */
    public static final float MONSTER = 1.08f, AWAKENED = 1.12f;
    /** Share of the way to the new size covered per tick (about half a second to settle). */
    static final float EASE_PER_TICK = 0.25f;

    private static final Map<LivingEntity, float[]> SIZE = new WeakHashMap<>(); // {size, last time}

    private MonsterSize() {}

    /** 0 calm, 1 Monster Mode, 2 Awakened, as this client can tell. */
    static int stage(LivingEntity entity) {
        if (entity instanceof SparringNinja ninja) {
            String stance = ninja.syncedStance();
            return stance.endsWith("stance_garou_awakened") ? 2 : stance.endsWith("stance_garou_monster") ? 1 : 0;
        }
        if (entity instanceof Player player && ClientPlayerState.isLocal(player)) {
            var state = FlowHud.state();
            return state == null || !state.style().endsWith("garou") ? 0 : state.stage();
        }
        return 0;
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
