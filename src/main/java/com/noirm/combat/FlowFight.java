package com.noirm.combat;

import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.Map;
import java.util.function.Supplier;

/**
 * One fight in progress (part of {@link CombatState}): the exchanges with the current opponent (N5) and each style's own
 * state ({@link #styleState}: Garou's Hunger, Monster Mode and what was learned in this fight). Made on first use and dropped by
 * {@link FlowSystem} when the fighter has neither landed nor taken a hit for {@link FlowSystem#FIGHT_END_TICKS}.
 * Server only; nothing here is saved (what lasts, the learned moves and fragments, lives in {@link FlowBook}).
 */
public final class FlowFight {
    /** Game time this fight was last touched outside a hit (made, or Hunger set by a command): it keeps the fight alive. */
    long touched;

    // Exchanges (N5): a burst of hits between two fighters, then a separation.
    /** Entity id of the fighter this one is trading with, or -1. */
    int partner = -1;
    /** Exchanges survived against {@link #partner} so far in this fight. */
    int exchanges;
    /**
     * Exchanges survived against each other opponent in this fight (entity id -> count), so a fight against two or three
     * ninjas doesn't wipe the count every time the focus switches.
     */
    final Map<Integer, Integer> exchangesWith = new HashMap<>();
    /** An exchange is open (hits are flying), and the game time of its last hit. */
    boolean exchangeOpen;
    long lastExchangeHit;

    /** Until this game time the fighter is spent (Garou after Monster Mode) and deals {@link #spentDamage} of a blow. */
    long spentUntil;
    float spentDamage = 1f;

    /** The style whose hooks ran this fight's last tick, so leaving it mid-fight can be noticed. */
    ResourceLocation hooksStyle;
    /** Sets who this fight is with, as a first traded blow would (tests). */
    public void setPartner(net.minecraft.world.entity.LivingEntity other) {
        partner = other == null ? -1 : other.getId();
    }

    /** Each style's own part of the fight (Garou's {@link GarouFight}), keyed by its class. */
    private final Map<Class<?>, Object> styleState = new HashMap<>();

    public int exchanges() {
        return exchanges;
    }

    /**
     * Spent until {@code until}: every blow does {@code damage} of itself, whatever style or weapon throws it (so switching
     * style can't shake it off).
     */
    public void spend(long until, float damage) {
        spentUntil = until;
        spentDamage = damage;
    }

    /** The damage share while spent, or 1. */
    public float spent(long now) {
        return now < spentUntil ? spentDamage : 1f;
    }

    /** The style's own state for this fight, made on first use. */
    public <T> T styleState(Class<T> type, Supplier<T> make) {
        return type.cast(styleState.computeIfAbsent(type, k -> make.get()));
    }

    /** The style's own state for this fight, or null if it has none yet. */
    public <T> T styleStateIfPresent(Class<T> type) {
        Object state = styleState.get(type);
        return state == null ? null : type.cast(state);
    }
}
