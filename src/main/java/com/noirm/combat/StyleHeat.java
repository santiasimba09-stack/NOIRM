package com.noirm.combat;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

/**
 * Fight heat (N19), 0 to 5: it rises with varied moves, hits on the beat, clashes, vanish duels, chases and finishers,
 * and falls when you are hit or stand around. At {@link #MAX} the style's ultimate is ready. It never changes damage.
 */
public final class StyleHeat {
    public static final float MAX = 5f;
    /** A clean hit with a move not used lately; each recent use of the same move divides it. */
    public static final float HIT = 0.3f;
    public static final int MEMORY = 6;
    public static final float ON_BEAT = 0.12f, CLASH = 0.6f, VANISH = 0.3f, CHASE = 0.4f, EXTENSION = 0.2f, FINISHER = 1f, PERFECT = 0.3f;
    /** Lost when a blow lands on you, and each tick once {@link #IDLE_TICKS} pass without a hit either way. */
    public static final float HURT = 0.2f, IDLE = 0.015f;
    public static final int IDLE_TICKS = 80;

    private StyleHeat() {}

    static void add(LivingEntity entity, Duel duel, float amount) {
        duel.heat = Math.max(0f, Math.min(MAX, duel.heat + amount));
        if (amount > 0f) {
            duel.heatedAt = entity.level().getGameTime();
        }
        if (!duel.hot && duel.heat >= MAX) {
            duel.hot = true;
            if (DuelStyle.of(entity).ultimate().isPresent()) {
                Director.ready(entity);
            }
        } else if (duel.heat < MAX - 1.5f) {
            duel.hot = false; // a graze doesn't take the ultimate away; a real beating does
        }
    }

    static void hit(LivingEntity attacker, Duel duel, ResourceLocation move) {
        int same = 0;
        for (ResourceLocation id : duel.recent) {
            same += id.equals(move) ? 1 : 0;
        }
        add(attacker, duel, HIT / (1 + same) + (duel.onBeat ? ON_BEAT : 0f));
        if (move != null) {
            duel.recent.addLast(move);
            if (duel.recent.size() > MEMORY) {
                duel.recent.removeFirst();
            }
        }
    }

    static void tick(LivingEntity entity, CombatState state, long now) {
        Duel duel = state.duel;
        if (duel.heat > 0f && now - Math.max(duel.heatedAt, Math.max(state.lastHitDealt, state.lastHitTaken)) > IDLE_TICKS) {
            add(entity, duel, -IDLE);
            if (duel.heat <= 0f) {
                duel.recent.clear();
            }
        }
    }

    /** Whether the style's ultimate may be thrown. */
    public static boolean ready(Duel duel) {
        return duel.hot;
    }

    /** Sets the heat outright (commands, tests). */
    public static void set(LivingEntity entity, float heat) {
        Duel duel = CombatStates.get(entity).duel;
        duel.heat = 0f;
        duel.hot = false;
        add(entity, duel, heat);
    }

    static void spend(Duel duel) {
        duel.heat = 0f;
        duel.hot = false;
        duel.recent.clear();
    }
}
