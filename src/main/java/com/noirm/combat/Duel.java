package com.noirm.combat;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayDeque;
import java.util.Deque;

/**
 * One fighter's part of the shared fight core (docs/WAVE_FIGHT_CORE.md), held by {@link CombatState}: vanish pips, the
 * chase and the chakra extension, initiative, separations, the fight's beat, heat and the finisher window. Server only
 * and never saved. The rules are in {@link FightCore}, {@link FightBeat}, {@link StyleHeat} and {@link Scenes}.
 */
public final class Duel {
    // Vanish (N7)
    int pips = FightCore.MAX_PIPS;
    int pipClock;
    /** Nothing touches the fighter until this game time (inclusive): the end of a vanish. */
    long safeUntil = CombatState.NEVER;
    /** Who last vanished behind this fighter, and when: the answer has to come within {@link FightCore#VANISH_ANSWER}. */
    LivingEntity vanishedBy;
    long vanishedByAt = CombatState.NEVER;
    /** This fighter's own last vanish, waiting to see whether it is answered. */
    LivingEntity vanishedOn;
    long vanishedAt = CombatState.NEVER;
    /** Vanishes so far in this back-and-forth. */
    int vanishChain;
    /** The last fighter whose blow landed here. */
    LivingEntity lastAttacker;

    // Chase (N8)
    LivingEntity launched;
    long launchedAt = CombatState.NEVER;
    long chaseReadyAt = CombatState.NEVER;
    /** A jutsu of ours just hit this target: did it launch them? Checked over the next ticks. */
    LivingEntity jutsuTarget;
    long jutsuHitAt = CombatState.NEVER;

    // Chakra extension (N4)
    int extensions;

    // Clash (N11) and separations (D1, K2)
    long clashReadyAt = CombatState.NEVER;
    /** A slide that starts once the freeze is over: when, and its push. */
    long slideAt = CombatState.NEVER;
    Vec3 slide = Vec3.ZERO;
    /** Exchanges ended without the two fighters drawing apart. */
    int crowded;
    int parryChain;

    // Exchange: clean hits, initiative (D9-D11)
    /** Clean touches in the exchange that is open, by either side. */
    int exchangeHits;
    boolean landedLast;
    boolean initiative;
    /** Clean hits taken in a row without landing one / blows blocked in a row (an NPC's call and response). */
    int hitsInRow;
    int blockedInRow;

    // The beat (N6)
    /** Ticks between two beats (0 = no exchange open), and when beat 0 was. */
    float beat;
    double beatFrom;
    /** Game time of the attack press the next move answers, and whether that move was on the beat. */
    long pressedAt = CombatState.NEVER;
    boolean onBeat;
    boolean glinted;

    // Heat (N19)
    float heat;
    boolean hot;
    long heatedAt = CombatState.NEVER;
    final Deque<ResourceLocation> recent = new ArrayDeque<>();

    // Finisher (N10)
    LivingEntity broken;
    long finisherUntil = CombatState.NEVER;

    /** The posture break (its game time) that already opened a finisher on this fighter. */
    long finisherFor = Long.MIN_VALUE;

    // NPC plans
    LivingEntity npcClashWith;
    long npcVanishAt = CombatState.NEVER;
    long npcFinishAt = CombatState.NEVER;
    int syncHash;

    public int pips() {
        return pips;
    }

    public void setPips(int value) {
        pips = Math.max(0, Math.min(FightCore.MAX_PIPS, value));
        pipClock = 0;
    }

    public float heat() {
        return heat;
    }

    public boolean initiative() {
        return initiative;
    }

    public int vanishChain() {
        return vanishChain;
    }

    public int extensions() {
        return extensions;
    }

    public float beat() {
        return beat;
    }

    /** Exchanges ended with the two still toe to toe. */
    public int crowded() {
        return crowded;
    }

    public void setCrowded(int exchanges) {
        crowded = exchanges;
    }

    /** Whether the finisher window on {@code target} is open. */
    public boolean canFinish(LivingEntity target, long now) {
        return broken == target && now <= finisherUntil;
    }
}
