package com.noirm.client;

import com.noirm.creator.FacePaint;
import net.minecraft.util.Mth;

/**
 * What shows of one eye between its lids, in the head's space (model pixels: x from the middle of the face, y down with the chin at 0),
 * so light and patterns can be drawn inside it: whatever would lie past a lid slides onto it.
 *
 * @param x     the iris
 * @param upper the upper lid as (x, y) pairs from one corner to the other, x growing
 * @param lower the lower lid
 */
public record EyeHole(float x, float y, float r, float[] upper, float[] lower) {
    /** How much of the opening the lash line takes. */
    private static final float LASH = 0.04f;

    /** The eye of a painted face as it is right now; null if it is shut. */
    static EyeHole of(FacePaint.Opening o) {
        if (o == null || o.lower()[5] - o.upper()[5] < 0.22f) {
            return null;
        }
        return new EyeHole(o.x() - 4f, o.y() - 8f, o.r(), points(o.upper(), LASH), points(o.lower(), 0f));
    }

    /** The same with nothing hidden behind the lash line. */
    static EyeHole whole(FacePaint.Opening o) {
        return new EyeHole(o.x() - 4f, o.y() - 8f, o.r(), points(o.upper(), 0f), points(o.lower(), 0f));
    }

    /** An account's own skin. side -1: their right eye. */
    static EyeHole account(int side) {
        float[] iris = Faces.ACCOUNT;
        float x = side * iris[0];
        return new EyeHole(x, iris[1], iris[2], new float[] {x - 1f, iris[3], x + 1f, iris[3]}, new float[] {x - 1f, iris[4], x + 1f, iris[4]});
    }

    private static float[] points(float[] lid, float down) {
        float[] out = new float[lid.length];
        int n = lid.length / 2;
        boolean grows = lid[0] < lid[lid.length - 2];
        for (int i = 0; i < n; i++) {
            int k = grows ? i : n - 1 - i;
            out[i * 2] = lid[k * 2] - 4f;
            out[i * 2 + 1] = lid[k * 2 + 1] - 8f + down;
        }
        return out;
    }

    public float left() {
        return Math.max(upper[0], lower[0]);
    }

    public float right() {
        return Math.min(upper[upper.length - 2], lower[lower.length - 2]);
    }

    public float inX(float px) {
        return Mth.clamp(px, left(), right());
    }

    /** y between the lids at a place that is already {@link #inX}. */
    public float inY(float px, float py) {
        float top = at(upper, px);
        float bottom = Math.max(top, at(lower, px));
        return Mth.clamp(py, top, bottom);
    }

    private static float at(float[] lid, float px) {
        for (int i = 2; i < lid.length; i += 2) {
            if (px <= lid[i]) {
                float w = lid[i] - lid[i - 2];
                return w <= 0f ? lid[i + 1] : Mth.lerp((px - lid[i - 2]) / w, lid[i - 1], lid[i + 1]);
            }
        }
        return lid[lid.length - 1];
    }
}
