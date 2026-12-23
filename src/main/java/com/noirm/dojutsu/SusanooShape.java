package com.noirm.dojutsu;

import net.minecraft.util.Mth;

/**
 * How big the giant stands at each stage and how fast it forms, for both sides: the server gives its user room, reach and a
 * higher eye ({@link SusanooBody}), the client draws it ({@code client/giant}, model from {@code tools/giantgen}).
 * Index = stage.
 */
public final class SusanooShape {
    /** The model (7.6 blocks to the top of its head, without legs) is drawn at this size. */
    public static final float[] SCALE = {0.5f, 0.6f, 0.8f, 1f, 1.4f, 2.3f};
    /** The model's legs: how much higher its hips are once it has them. */
    public static final float LEGS = 74f / 16f;
    /** From the ground to the top of its head (the antlers go higher). */
    public static final float[] HEIGHT = {0f, 2.8f, 5.4f, 7.6f, 17f, 28f};
    /** Its user's feet: on the ground until it has legs, then in its breast. */
    public static final float[] HEART = {0f, 0f, 0f, 0f, 10.5f, 17.2f};
    /** Worn close it is drawn on the user's own body. */
    public static final float WORN = 0.3f;
    /** Ticks a stage takes to form. The next begins when it is whole. */
    public static final int[] FORM = {1, 30, 34, 44, 60, 80};
    /** Its arms reach this many times as far as the warrior's, and strike this many times as hard. */
    public static final float[] REACH = {1f, 1f, 1f, 1f, 1.6f, 2.5f};
    public static final float[] FORCE = {1f, 1f, 1f, 1f, 1.4f, 2f};

    private SusanooShape() {}

    /** {@code built} (3.4: the warrior whole, 0.4 of its legs) after {@code ticks} more of growing towards {@code stage}. */
    public static float build(float built, int stage, float ticks) {
        if (built >= stage) {
            return stage;
        }
        int next = Math.min(stage, Mth.floor(built) + 1);
        return Math.min(stage, built + ticks / FORM[next] * (stage - built > 1f ? 1.8f : 1f)); // behind: it hurries
    }

    /** How high over the ground its user's feet are when {@code built} of it stands. */
    public static float heart(float built) {
        int whole = Mth.clamp(Mth.floor(built), 0, HEART.length - 1), next = Math.min(whole + 1, HEART.length - 1);
        float t = built - whole;
        return Mth.lerp(t * t * (3f - 2f * t), HEART[whole], HEART[next]);
    }
}
