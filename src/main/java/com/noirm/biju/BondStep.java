package com.noirm.biju;

import java.util.Locale;

/**
 * The six steps of your bond with the beast (docs/POWERS_DESIGN.md "The beast system"; the owner, 2026-12-15: "expand
 * the bond into a fully functioning beast system"). Canon follows Naruto: a prisoner the beast hates, grudging loans of
 * chakra, then trust, then partners. Each step is one row of numbers so they live in one place:
 * <ul>
 *   <li>{@code guard}: the chance a free tail steps in front of a hit ({@link TailGuard});</li>
 *   <li>{@code refill}: how fast the beast's chakra refills while the cloak is off ({@link BeastChakra#refill});</li>
 *   <li>{@code burn}: how hard version 2 burns you (1 = as before 0.48, 0 = not at all).</li>
 * </ul>
 * The steps sit on top of the old -100 … 100 bond, so every save keeps its place.
 */
public enum BondStep {
    PRISONER(-100, 0f, 0.5f, 1.5f),
    RESENTFUL(-50, 0.2f, 0.75f, 1.25f),
    WARY(-10, 0.4f, 1f, 1f),
    TRUSTING(20, 0.5f, 1.15f, 0.75f),
    ALLY(50, 0.6f, 1.3f, 0.5f),
    PARTNER(80, 0.75f, 1.5f, 0f);

    /** The bond where this step starts. */
    public final int from;
    public final float guard;
    public final float refill;
    public final float burn;

    BondStep(int from, float guard, float refill, float burn) {
        this.from = from;
        this.guard = guard;
        this.refill = refill;
        this.burn = burn;
    }

    public static BondStep of(int bond) {
        BondStep step = PRISONER;
        for (BondStep s : values()) {
            if (bond >= s.from) {
                step = s;
            }
        }
        return step;
    }

    /** "message.noirm.beast.step.ally" and so on. */
    public String key() {
        return "message.noirm.beast.step." + name().toLowerCase(Locale.ROOT);
    }
}
