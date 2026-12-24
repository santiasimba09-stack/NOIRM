package com.noirm.client.anim;

import com.noirm.client.anim.SkeletonPose.Bone;
import net.minecraft.util.Mth;

/**
 * Somebody who hangs in the middle of the wheel ({@link com.noirm.rinnegan.RinneCentre}): held up by the chest, one knee drawn up, the hands
 * open at the sides, everything breathing at its own pace. Ahead they lie down on the air with the arms behind them; backwards they
 * sit in it; straight up they are an arrow, and coming down the arms open like wings.
 */
final class CentrePose {
    private CentrePose() {}

    /** How far the whole body tips over (radians, forward is negative). */
    static float lean(float drift) {
        return drift > 0 ? -1.12f * drift * drift * (1.6f - 0.6f * drift) : 0.42f * -drift;
    }

    static float roll(float slip) {
        return -0.34f * slip;
    }

    static void pose(SkeletonPose p, float drift, float slip, float climb, float time, boolean arms, boolean jets) {
        float ahead = Math.max(0f, drift), back = Math.max(0f, -drift), up = Math.max(0f, climb) * (1f - ahead), down = Math.max(0f, -climb) * (1f - ahead);
        float still = Math.max(0f, 1f - ahead - back * 0.6f - up);
        float a = Mth.sin(time * 0.085f), b = Mth.sin(time * 0.085f - 0.9f), c = Mth.sin(time * 0.061f + 1.7f);
        // the chest carries everything else, and the chin follows it
        p.set(Bone.TORSO, SkeletonPose.RX, -0.10f * still + 0.10f * back + 0.03f * a);
        p.set(Bone.TORSO, SkeletonPose.RY, 0.10f * slip + 0.04f * c * still);
        p.set(Bone.TORSO, SkeletonPose.BEND, -0.05f * still - 0.10f * up);
        p.set(Bone.HEAD, SkeletonPose.RX, p.get(Bone.HEAD, SkeletonPose.RX) - lean(drift) * -0.72f - 0.12f * up + 0.10f * down);
        // legs: one drawn up, one hanging; together and long when they fly
        float kick = 0.10f * Mth.sin(time * 0.23f) * ahead;
        p.set(Bone.RIGHT_LEG, SkeletonPose.RX, -0.62f * still + 0.06f * b + 0.10f * ahead + kick - 0.75f * back - 0.35f * down);
        p.set(Bone.LEFT_LEG, SkeletonPose.RX, 0.14f * still + 0.08f * a + 0.06f * ahead - kick - 0.45f * back - 0.05f * down);
        p.set(Bone.RIGHT_LEG, SkeletonPose.BEND, 1.15f * still + 0.10f * a * still + 0.12f * ahead + 1.05f * back + 0.7f * down);
        p.set(Bone.LEFT_LEG, SkeletonPose.BEND, 0.34f * still + 0.08f * b * still + 0.34f * ahead + 0.75f * back + 0.4f * down);
        p.set(Bone.RIGHT_LEG, SkeletonPose.RZ, 0.10f * still + 0.04f - 0.10f * slip);
        p.set(Bone.LEFT_LEG, SkeletonPose.RZ, -0.06f * still - 0.04f - 0.10f * slip);
        if (!arms) {
            return;
        }
        for (int s = -1; s <= 1; s += 2) { // -1 the right one
            Bone arm = s < 0 ? Bone.RIGHT_ARM : Bone.LEFT_ARM;
            float own = s < 0 ? a : b, out = 0.42f * still + 0.10f * up + (jets ? 0.62f : 0.30f) * ahead + 0.55f * back + 1.15f * down + 0.05f * own * still;
            p.set(arm, SkeletonPose.RX, 0.16f * still + 0.10f * up + (jets ? 0.35f : 0.62f) * ahead - 0.30f * back + 0.04f * own);
            p.set(arm, SkeletonPose.RY, -s * 0.55f * still); // open palms
            p.set(arm, SkeletonPose.RZ, -s * out);
            p.set(arm, SkeletonPose.BEND, 0.36f * still + 0.10f * ahead + 0.5f * back + 0.3f * down + 0.06f * own * still);
        }
    }
}
