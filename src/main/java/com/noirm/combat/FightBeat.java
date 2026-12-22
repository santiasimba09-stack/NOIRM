package com.noirm.combat;

import net.minecraft.world.entity.LivingEntity;

/**
 * The fight's beat (N6): an exchange runs at the tempo of whoever opened it ({@link DuelStyle#tempo}), counted from its
 * first hit and paused by hit-stop. A strike thrown in it is nudged so it lands on a beat, and a press on the beat
 * itself hits the opponent's balance a little harder. Guard, parry and dodge never wait for it.
 */
public final class FightBeat {
    /** How far a wind-up may be moved to land on the beat; slow tempos (under {@link #SLOW_BPM}) may move it further. */
    public static final int NUDGE = 1, SLOW_NUDGE = 2;
    public static final int SLOW_BPM = 130;
    /** A press this close to a beat (ticks) is on it. */
    public static final float WINDOW = 1f;
    public static final float ON_BEAT_POSTURE = 1.1f;

    private FightBeat() {}

    /** The exchange opened with {@code opener}'s hit: both fighters count from here. */
    static void open(LivingEntity opener, Duel a, Duel b, long now) {
        a.beat = b.beat = DuelStyle.of(opener).beat();
        a.beatFrom = b.beatFrom = now;
    }

    static void close(Duel duel) {
        duel.beat = 0f;
    }

    /** Hit-stop holds the beat too. */
    static void tick(CombatState state) {
        if (state.duel.beat > 0f && state.hitstop > 0) {
            state.duel.beatFrom += 1;
        }
    }

    /** How far {@code time} is from the nearest beat (negative: just before it). 0 beat = no exchange. */
    public static double offset(double time, double from, float beat) {
        double x = (time - from) / beat;
        return (x - Math.rint(x)) * beat;
    }

    static boolean onBeat(Duel duel, long pressedAt) {
        return duel.beat > 0f && pressedAt >= duel.beatFrom && Math.abs(offset(pressedAt, duel.beatFrom, duel.beat)) <= WINDOW;
    }

    /**
     * {@code windup} moved by at most a tick (two at a slow tempo) so the strike lands on a beat, never under
     * {@link CombatSystem#FAST_ATTACK_WINDUP}. {@code speed}: how fast the fighter's clock runs (a slowed one's wind-up
     * lasts longer in ticks).
     */
    static float nudge(Duel duel, long now, float windup, float speed) {
        if (duel.beat <= 0f || windup <= CombatSystem.FAST_ATTACK_WINDUP) {
            return windup;
        }
        int most = 1200f / duel.beat < SLOW_BPM ? SLOW_NUDGE : NUDGE;
        double off = offset(now + windup / speed, duel.beatFrom, duel.beat);
        long move = Math.round(off);
        if (move == 0 || Math.abs(move) > most) {
            return windup; // on the beat already, or too far off to catch it
        }
        return Math.max(CombatSystem.FAST_ATTACK_WINDUP, windup - move * speed);
    }
}
