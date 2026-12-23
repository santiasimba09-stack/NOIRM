package com.noirm.client.eyes;

import com.noirm.client.model.BakedBbModel;
import com.noirm.dojutsu.SusanooArms;
import com.noirm.dojutsu.SusanooMove;
import net.minecraft.util.Mth;

/**
 * How a Susanoo holds itself. A pose is a row of angles (degrees); each blow is a wind-up, a strike held for a moment and
 * the way back, timed by {@link SusanooMove}. Arms hang straight down in the model: x lifts them forward, y swings a lifted
 * arm sideways, z spreads them out from the body (the left arm mirrors the right's y and z).
 */
final class SusanooPose {
    // right arm x y z, elbow, wrist, curl of the fingers · the same for the left · turn, lean, nod
    static final int N = 15;
    private static final float[] IDLE = {16, 0, 13, 34, 0, 24, 16, 0, 13, 34, 0, 24, 0, 3, 0};
    private static final float[] ARMED = {26, 4, 16, 48, -34, 78, 22, 0, 16, 52, -10, 60, 0, 4, 0};
    private static final float[] GUARD = {84, -34, 6, 62, -40, 80, 92, -40, 4, 58, 0, 70, 0, -4, 8};
    private static final float[] MIRROR = {30, 0, 18, 46, -30, 80, 88, 18, 2, 40, 0, 70, 24, 2, 4};
    private static final float[] HOLD = {82, -6, 6, 14, 0, 52, 18, 0, 20, 44, 0, 34, -10, 6, 6};

    private SusanooPose() {}

    /** The pose of {@code move} at its height ({@code strike}) or its wind-up. */
    private static float[] key(SusanooMove move, boolean strike) {
        return switch (move) {
            case PUNCH_R -> strike ? new float[] {92, -16, 2, 4, 0, 95, 6, 0, 22, 62, 0, 70, 30, 12, 6}
                    : new float[] {-34, 0, 30, 104, 0, 95, 44, -8, 12, 50, 0, 60, -34, 0, 2};
            case PUNCH_L -> strike ? new float[] {6, 0, 22, 62, 0, 70, 92, -16, 2, 4, 0, 95, -30, 12, 6}
                    : new float[] {44, -8, 12, 50, 0, 60, -34, 0, 30, 104, 0, 95, 34, 0, 2};
            case BACKHAND, SLASH_L -> strike ? new float[] {78, 62, 10, 10, -62, 88, 0, 0, 34, 40, 0, 50, -38, 10, 4}
                    : new float[] {86, -74, 0, 60, -30, 88, 30, 0, 14, 50, 0, 50, 42, 4, 2};
            case SLASH_R, CLEAVE -> strike ? new float[] {74, -66, 0, 14, -66, 88, 4, 0, 36, 44, 0, 50, 40, 12, 6}
                    : new float[] {96, 76, 22, 58, -10, 88, 36, 0, 10, 46, 0, 50, -42, 0, 0};
            case SLAM -> strike ? new float[] {62, -12, 2, 8, -46, 92, 58, -12, 2, 10, -40, 92, 0, 26, 16}
                    : new float[] {176, -10, 8, 46, 24, 92, 168, -10, 8, 52, 20, 92, 0, -14, -14};
            case GRAB -> strike ? new float[] {88, -4, 4, 6, 0, 46, 10, 0, 24, 50, 0, 40, 20, 14, 10}
                    : new float[] {40, 24, 34, 74, -20, -6, 20, 0, 20, 50, 0, 40, -24, 4, 4};
            case HURL -> strike ? new float[] {66, -30, 4, 8, 24, 6, 10, 0, 30, 40, 0, 40, 38, 18, 8}
                    : new float[] {150, 18, 22, 66, 0, 60, 34, 0, 16, 40, 0, 40, -34, -8, -8};
            case SEAL, DRILL -> strike ? new float[] {90, -8, 2, 0, -90, 92, 4, 0, 34, 48, 0, 60, 30, 14, 6}
                    : new float[] {8, 10, 34, 96, -96, 92, 58, -20, 8, 40, 0, 60, -46, 2, 2};
            case SHOOT -> strike ? new float[] {82, 40, 30, 96, 0, 20, 90, -4, 0, 2, 0, 90, -58, 0, 0}
                    : new float[] {86, -20, 4, 30, 0, 80, 90, -8, 0, 4, 0, 90, -50, 0, 0};
            case THROW -> strike ? new float[] {70, -48, 4, 6, 10, 4, 6, 0, 32, 44, 0, 40, 42, 16, 8}
                    : new float[] {118, 62, 40, 82, 0, 60, 48, -10, 12, 36, 0, 40, -46, -4, 0};
            case VOLLEY -> strike ? new float[] {86, -4, 10, 6, 40, -4, 86, -4, 10, 6, 40, -4, 0, 8, 6}
                    : new float[] {40, 20, 50, 70, 0, 20, 40, 20, 50, 70, 0, 20, 0, -8, -6};
            // both hands on the weapon, leaning into the other's
            case LOCK -> strike ? new float[] {104, -30, 4, 44, -20, 92, 98, -34, 4, 50, -14, 92, 0, 20, 10}
                    : new float[] {150, -14, 8, 50, 10, 92, 140, -14, 8, 56, 8, 92, 0, -8, -8};
            case NONE -> IDLE;
        };
    }

    /**
     * Fills {@code out} with the pose now. {@code tick}: ticks since the blow began (with the partial tick); {@code guard}
     * 0–1 how far the guard is up; {@code armed}: it holds its weapon.
     */
    static void at(float[] out, SusanooMove move, float tick, float guard, boolean armed, boolean holding, SusanooArms arms, float time) {
        float[] rest = armed ? ARMED : IDLE;
        for (int i = 0; i < N; i++) {
            out[i] = rest[i];
        }
        if (holding) {
            blend(out, HOLD, 1f);
        }
        if (guard > 0f) {
            blend(out, armed && arms.mirror() ? MIRROR : GUARD, guard);
        }
        if (move != SusanooMove.NONE && tick < move.ticks) {
            float wind = move.hit - 2.5f;
            if (tick < wind) {
                blend(out, key(move, false), ease(tick / wind));
            } else if (tick < move.hit) {
                blend(out, key(move, false), 1f);
                blend(out, key(move, true), (float) Math.pow((tick - wind) / (move.hit - wind), 1.8)); // the blow itself is quick
            } else {
                float back = (tick - move.hit - 3f) / Math.max(1f, move.ticks - move.hit - 3f);
                blend(out, key(move, true), 1f - ease(Mth.clamp(back, 0f, 1f)));
            }
        }
        if (move == SusanooMove.LOCK && tick > move.hit && tick < move.ticks) { // it strains against the other
            float strain = Mth.sin(tick * 1.9f) * 2.2f + Mth.sin(tick * 3.7f) * 1.2f;
            out[0] += strain;
            out[6] += strain;
            out[13] += Mth.sin(tick * 0.35f) * 3.5f;
        }
        float calm = move == SusanooMove.NONE ? 1f : 0.3f; // it breathes
        float b = Mth.sin(time * 1.5f) * calm;
        out[0] += b * 1.6f;
        out[6] += Mth.sin(time * 1.5f + 0.6f) * 1.6f * calm;
        out[2] += b * 1.4f;
        out[8] += b * 1.4f;
        out[13] += b * 0.7f;
    }

    private static float ease(float t) {
        t = Mth.clamp(t, 0f, 1f);
        return t * t * (3f - 2f * t);
    }

    private static void blend(float[] out, float[] to, float by) {
        for (int i = 0; i < N; i++) {
            out[i] += (to[i] - out[i]) * by;
        }
    }

    static void apply(BakedBbModel model, float[] p, float headPitch) {
        arm(model, "r", 1, p, 0);
        arm(model, "l", -1, p, 6);
        BakedBbModel.Part root = model.part("root");
        root.yRot += rad(p[12]) * 0.55f;
        root.xRot += -rad(p[13]) * 0.6f;
        model.part("skull").xRot += -rad(p[14]) - headPitch * 0.7f;
        model.part("skull").yRot += -rad(p[12]) * 0.45f; // its eyes stay on what it strikes
    }

    private static void arm(BakedBbModel model, String side, int s, float[] p, int o) {
        BakedBbModel.Part arm = model.part("arm_" + side);
        arm.xRot += rad(p[o]);
        arm.yRot -= s * rad(p[o + 1]);
        arm.zRot += s * rad(p[o + 2]);
        model.part("fore_" + side).xRot += rad(p[o + 3]);
        model.part("hand_" + side).xRot += rad(p[o + 4]);
        for (int f = 0; f < 4; f++) {
            float curl = -s * rad(p[o + 5]);
            model.part("finger_" + side + f).zRot += curl * (0.9f + f * 0.05f);
            model.part("tip_" + side + f).zRot += curl * 0.95f;
        }
        model.part("thumb_" + side).xRot += -rad(p[o + 5]) * 0.3f;
    }

    private static float rad(float degrees) {
        return degrees * Mth.DEG_TO_RAD;
    }
}
