package com.noirm.combat;

import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Garou's part of one fight ({@link FlowFight#styleState}): Hunger, Monster Mode and what was learned in this fight.
 * The engine never reads it; {@link GarouStyle}, {@link GarouMimic} and {@link GarouMonster} do, through Garou's
 * {@link FlowHooks}. Server only, never saved (what
 * lasts lives in {@link FlowBook}).
 */
public final class GarouFight {
    float hunger;
    /** 0 = off, 1 = Monster Mode, 2 = Awakened. */
    int monsterStage;
    /** Ticks Monster Mode has run (stage 1 starts it; stage 2 keeps counting). */
    int monsterTicks;
    /** Hunger fed back since the mode (or the Awakening) started, capped at {@link GarouStyle#MONSTER_FEED_MAX}. */
    float monsterFed;
    /** The Awakened stage already happened in this fight (once per fight). */
    boolean awakenedUsed;
    /** No Hunger is gained before this game time (after Monster Mode burns out). */
    long hungerFrozenUntil;
    /** Eat It is ready again at this game time. */
    long eatItReadyAt;
    /** No auto-guard before this game time: right after an Eat It he is still swallowing the blow. */
    long autoGuardOffUntil;
    /** Exhausted (the mode burned out) until this game time: his blows are weaker. */
    long exhaustedUntil;
    /** The highest clothes-tear step shown so far (0-3), so each tear plays once. */
    int tearShown;
    /** An Eat It is being paid for: the hit's own onHitTaken that follows adds no Hunger and teaches like a clean hit. */
    boolean eating;
    /** The Eat It under way broke his posture: he lost the gamble, so the eaten blow teaches nothing. */
    boolean eatBroke;
    /** He dropped into Remnant once this fight, the first time he fell under half health. */
    boolean remnantDropped;
    /** Attacker's move id -> times it has hit him in this fight. */
    final Map<ResourceLocation, Integer> seen = new HashMap<>();
    /** Moves learned in this fight (at most {@link GarouStyle#LEARN_PER_FIGHT}). */
    final List<ResourceLocation> learnedHere = new ArrayList<>();
    /**
     * Mimic's three buttons as last worked out, with the game tick and a key of what they came from (the style book's
     * moves, pins and fragment, and this fight's learned moves): a hit asks for them several times in one tick.
     */
    long mimicAt = Long.MIN_VALUE;
    List<Object> mimicKey;
    List<ResourceLocation> mimicCache;
    /** The learned moves' auto-guard rolls; seeded so a test can make them repeatable. */
    Random rolls = new Random();

    public float hunger() {
        return hunger;
    }

    public int monsterStage() {
        return monsterStage;
    }

    public boolean awakenedUsed() {
        return awakenedUsed;
    }

    /** True while the mode's burn-out leaves him exhausted. */
    public boolean exhausted(long now) {
        return now < exhaustedUntil;
    }

    public List<ResourceLocation> learnedHere() {
        return List.copyOf(learnedHere);
    }

    /** Makes the auto-guard rolls repeatable (game tests). */
    public void reseed(long seed) {
        rolls = new Random(seed);
    }
}
