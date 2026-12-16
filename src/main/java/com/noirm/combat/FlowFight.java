package com.noirm.combat;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * One fight in progress (part of {@link CombatState}): the exchanges with the current opponent (N5) and, for
 * Garou's Monster Style, Hunger, Monster Mode and what was learned in this fight. Made on first use and dropped by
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
    /** Monster Mode: Hunger fed back since the mode (or the Awakening) started, capped at {@link GarouStyle#MONSTER_FEED_MAX}. */
    float monsterFed;
    /** An exchange is open (hits are flying), and the game time of its last hit. */
    boolean exchangeOpen;
    long lastExchangeHit;

    // Garou: Hunger and Monster Mode.
    float hunger;
    /** 0 = off, 1 = Monster Mode, 2 = Awakened. */
    int monsterStage;
    /** Ticks Monster Mode has run (stage 1 starts it; stage 2 keeps counting). */
    int monsterTicks;
    /** The Awakened stage already happened in this fight (once per fight). */
    boolean awakenedUsed;
    /** No Hunger is gained before this game time (after Monster Mode burns out). */
    long hungerFrozenUntil;
    /** Eat It is ready again at this game time. */
    long eatItReadyAt;
    /** The highest clothes-tear step shown so far (0-3), so each tear plays once. */
    int tearShown;
    /** Garou dropped into Remnant once this fight, the first time he fell under half health. */
    boolean remnantDropped;

    // Garou: learning in this fight.
    /** Attacker's move id -> times it has hit this fighter in this fight. */
    final Map<ResourceLocation, Integer> seen = new HashMap<>();
    /** Moves learned in this fight (at most {@link GarouStyle#LEARN_PER_FIGHT}). */
    final List<ResourceLocation> learnedHere = new ArrayList<>();
    /** The learned moves' auto-guard rolls; seeded so a test can make them repeatable. */
    Random rolls = new Random();

    public int exchanges() {
        return exchanges;
    }

    public float hunger() {
        return hunger;
    }

    public int monsterStage() {
        return monsterStage;
    }

    public boolean awakenedUsed() {
        return awakenedUsed;
    }

    public List<ResourceLocation> learnedHere() {
        return List.copyOf(learnedHere);
    }

    /** Makes the auto-guard rolls repeatable (game tests). */
    public void reseed(long seed) {
        rolls = new Random(seed);
    }
}
