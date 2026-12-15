package com.noirm.biju;

import java.util.Locale;

/**
 * How the beast feels right now (docs/POWERS_DESIGN.md "The beast system"; the owner: "I want the beast to feel
 * alive"). Moods come and go on their own ({@link BeastLife}) and change what it gives:
 * <ul>
 *   <li>ASLEEP: no requests, no comments; asking for chakra wakes it (a grudging beast resents that);</li>
 *   <li>ANGRY: a smaller share of chakra and half the guarding (a hated host, a broken promise);</li>
 *   <li>PROUD: a little more guarding and a faster refill (a fight won together, a request kept);</li>
 *   <li>CURIOUS: another beast or jinchūriki is near;</li>
 *   <li>CALM: the rest of the time.</li>
 * </ul>
 */
public enum BeastMood {
    CALM(1f, 1f, 1f),
    CURIOUS(1f, 1f, 1f),
    ASLEEP(1f, 1f, 1f),
    ANGRY(0.7f, 0.5f, 0.75f),
    PROUD(1f, 1.15f, 1.25f);

    /** Multiplies the share of chakra the cloak opens, the guard chance and the refill. */
    public final float share, guard, refill;

    BeastMood(float share, float guard, float refill) {
        this.share = share;
        this.guard = guard;
        this.refill = refill;
    }

    public String key() {
        return "message.noirm.beast.mood." + name().toLowerCase(Locale.ROOT);
    }
}
