package com.noirm.dojutsu;

/**
 * How big the giant stands at each stage, for both sides: the server gives its user room, reach and a higher eye, the
 * client draws it ({@code client/giant}, model from {@code tools/giantgen}). Index = stage.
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

    private SusanooShape() {}
}
