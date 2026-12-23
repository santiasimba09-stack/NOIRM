package com.noirm.client.giant;

import com.noirm.dojutsu.SusanooArms;
import com.noirm.dojutsu.SusanooMove;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/**
 * How the giant holds itself and moves. A blow is a row of angles for its wind-up and one for its strike ({@link #key}); the
 * hips lead it, the arm follows and the hand comes last, so it whips. Under that it is never still: it breathes, looks about,
 * flexes its fingers, leans into its walk and swings back when it stops, and on legs its feet go as far as the ground does.
 */
public final class GiantPose {
    // right arm x y z, elbow, wrist, curl of the fingers · the same for the left · turn, lean, nod
    static final int N = 15;
    private static final float[] IDLE = {20, 6, 15, 58, 4, 26, 22, 6, 15, 54, 4, 30, 0, 4, 2};
    private static final float[] ARMED = {34, 10, 19, 62, -22, 82, 24, 4, 17, 58, -4, 44, -4, 6, 2};
    private static final float[] GUARD = {92, -42, 6, 78, -10, 60, 100, -48, 4, 70, 0, 50, 0, -5, 10};
    private static final float[] MIRROR = {34, 8, 20, 60, -26, 82, 82, 6, 8, 46, 0, 20, 20, 2, 4};
    private static final float[] HOLD = {84, -6, 8, 16, 0, 56, 22, 0, 22, 56, 0, 38, -10, 7, 6};
    /** Ticks the hips are ahead of the shoulder, and the hand behind it. */
    private static final float LEAD = 1.6f, WHIP = 1.1f;

    private final float[] lead = new float[N], arm = new float[N], whip = new float[N];

    /** What a giant's body remembers from frame to frame. */
    public static final class Body {
        private Vec3 last;
        private float forward, side, rise, gait, amount;
        private float leanX, leanXv, leanZ, leanZv, twist, twistV, drop, dropV;
        private float yaw = Float.NaN;
        private boolean grounded = true;
        private float fell, air;
        /** Where its cloth is dragged, in blocks of the world. */
        public final org.joml.Vector3f drag = new org.joml.Vector3f();

        /** {@code dt}: seconds since the last frame; {@code size}: how big it is drawn. */
        public void step(Vec3 at, float yawNow, boolean onGround, float dt, float size, boolean legs) {
            if (last == null || last.distanceToSqr(at) > 100 || dt <= 0) {
                last = at;
                yaw = yawNow;
                return;
            }
            Vec3 v = at.subtract(last).scale(1 / dt);
            last = at;
            double a = Math.toRadians(yawNow);
            float ahead = (float) (-Math.sin(a) * v.x + Math.cos(a) * v.z), right = (float) (-Math.cos(a) * v.x - Math.sin(a) * v.z);
            float soft = 1f - (float) Math.exp(-dt * 9);
            forward += (Mth.clamp(ahead, -14, 14) - forward) * soft;
            side += (Mth.clamp(right, -14, 14) - side) * soft;
            rise += (Mth.clamp((float) v.y, -30, 30) - rise) * soft;
            float speed = Mth.sqrt(forward * forward + side * side);
            amount += (Mth.clamp(speed / 4.3f, 0f, 1.35f) - amount) * (1f - (float) Math.exp(-dt * 5));
            float stride = legs ? 7f * size : 3.2f + 1.6f * size; // blocks for two steps
            gait += (forward < -0.4f ? -1 : 1) * speed * dt / stride * Mth.TWO_PI;
            float turned = Float.isNaN(yaw) ? 0 : Mth.wrapDegrees(yawNow - yaw) / dt;
            yaw = yawNow;
            // springs: so much weight leans late and swings past
            float k = 26f / size, c = 5.2f / Mth.sqrt(size);
            leanXv += ((forward * 0.021f - leanX) * k - leanXv * c) * dt;
            leanX += leanXv * dt;
            leanZv += ((side * 0.018f - leanZ) * k - leanZv * c) * dt;
            leanZ += leanZv * dt;
            twistV += ((Mth.clamp(turned * 0.0011f, -0.35f, 0.35f) - twist) * k - twistV * c) * dt;
            twist += twistV * dt;
            if (!onGround) {
                air += dt;
                fell = Math.max(fell, -rise);
            } else {
                float hard = legs ? 11f : 4f; // on legs a kerb is nothing to it
                if (!grounded && fell > hard) {
                    dropV += Math.min(legs ? 1.8f : 2.4f, (fell - hard * 0.6f) * 0.12f); // it sinks into its landing
                }
                air = 0;
                fell = 0;
            }
            grounded = onGround;
            dropV += (-drop * 60f - dropV * 9f) * dt;
            drop = Mth.clamp(drop + dropV * dt, -0.12f, legs ? 0.24f : 0.34f);
            float ease = 1f - (float) Math.exp(-dt * 4);
            drag.lerp(new org.joml.Vector3f((float) Mth.clamp(-v.x * 0.075, -1, 1), Mth.clamp(-rise * 0.05f, -0.5f, 1.1f), (float) Mth.clamp(-v.z * 0.075, -1, 1)), ease);
        }

        public float walking() {
            return amount;
        }

        public float sinceGround() {
            return air;
        }
    }

    /** What the giant is doing this frame. */
    public static final class Now {
        public SusanooMove move = SusanooMove.NONE;
        /** Ticks since the blow began, and seconds on its own clock. */
        public float tick, seconds;
        public float guard, headPitch;
        public boolean armed, holding, flying;
        public SusanooArms arms = SusanooArms.SWORD;
        /** 0–1: how much of its legs and wings there is. */
        public float legs, wings;
    }

    /** The pose of {@code move} at its height ({@code strike}) or its wind-up. */
    private static float[] key(SusanooMove move, boolean strike) {
        return switch (move) {
            case PUNCH_R -> strike ? new float[] {94, -18, 2, 4, 0, 100, 2, 6, 26, 78, 0, 74, 36, 15, 6}
                    : new float[] {-40, 4, 32, 116, 6, 100, 52, -10, 14, 60, 0, 60, -40, -2, 2};
            case PUNCH_L -> strike ? new float[] {2, 6, 26, 78, 0, 74, 94, -18, 2, 4, 0, 100, -36, 15, 6}
                    : new float[] {52, -10, 14, 60, 0, 60, -40, 4, 32, 116, 6, 100, 40, -2, 2};
            case BACKHAND, SLASH_L -> strike ? new float[] {78, 74, 12, 8, -58, 90, -4, 6, 38, 52, 0, 54, -44, 12, 4}
                    : new float[] {88, -82, 0, 74, -22, 90, 34, 0, 16, 60, 0, 54, 48, 5, 2};
            case SLASH_R, CLEAVE -> strike ? new float[] {72, -74, 0, 12, -62, 90, 0, 6, 40, 56, 0, 54, 46, 14, 6}
                    : new float[] {98, 84, 24, 66, 4, 90, 42, 0, 12, 56, 0, 50, -48, -2, 0};
            case SLAM -> strike ? new float[] {60, -14, 2, 6, -44, 94, 56, -14, 2, 8, -38, 94, 0, 32, 18}
                    : new float[] {182, -10, 8, 54, 32, 94, 174, -10, 8, 60, 28, 94, 0, -18, -16};
            case GRAB -> strike ? new float[] {90, -4, 4, 6, 0, 50, 6, 4, 26, 62, 0, 44, 24, 16, 10}
                    : new float[] {44, 26, 36, 84, -14, -8, 24, 0, 22, 60, 0, 44, -28, 4, 4};
            case HURL -> strike ? new float[] {64, -32, 4, 6, 26, 2, 6, 6, 32, 50, 0, 44, 44, 22, 8}
                    : new float[] {156, 20, 24, 76, 4, 64, 38, 0, 18, 50, 0, 44, -40, -10, -8};
            case SEAL, DRILL -> strike ? new float[] {92, -8, 2, 0, -90, 94, 0, 6, 38, 58, 0, 64, 36, 17, 6}
                    : new float[] {2, 12, 36, 108, -100, 94, 62, -22, 8, 48, 0, 64, -52, 2, 2};
            case SHOOT -> strike ? new float[] {82, 46, 32, 108, 0, 18, 90, -4, 0, 2, 0, 92, -62, 0, 0}
                    : new float[] {86, -20, 4, 34, 0, 82, 90, -8, 0, 4, 0, 92, -52, 0, 0};
            case THROW -> strike ? new float[] {68, -52, 4, 6, 10, 2, 2, 6, 34, 54, 0, 44, 48, 20, 8}
                    : new float[] {122, 70, 42, 92, 0, 62, 52, -10, 14, 46, 0, 44, -52, -5, 0};
            case VOLLEY -> strike ? new float[] {88, -4, 12, 6, 42, -6, 88, -4, 12, 6, 42, -6, 0, 11, 6}
                    : new float[] {42, 24, 54, 82, 0, 20, 42, 24, 54, 82, 0, 20, 0, -11, -8};
            // both hands on the weapon, leaning into the other's
            case LOCK -> strike ? new float[] {106, -30, 4, 52, -16, 94, 100, -34, 4, 58, -10, 94, 0, 24, 10}
                    : new float[] {152, -14, 8, 58, 14, 94, 142, -14, 8, 64, 12, 94, 0, -10, -8};
            case NONE -> IDLE;
        };
    }

    private static void at(float[] out, Now now, float tick) {
        float[] rest = now.armed ? ARMED : IDLE;
        System.arraycopy(rest, 0, out, 0, N);
        if (now.armed && now.arms == SusanooArms.BOW) {
            out[11] = 88; // its left hand holds the bow
        }
        if (now.armed && now.arms == SusanooArms.TWIN_BLADES) {
            System.arraycopy(ARMED, 0, out, 6, 6);
        }
        if (now.holding) {
            blend(out, HOLD, 1f);
        }
        if (now.guard > 0f) {
            blend(out, now.armed && now.arms.mirror() ? MIRROR : GUARD, now.guard);
        }
        SusanooMove move = now.move;
        if (move != SusanooMove.NONE && tick > 0 && tick < move.ticks + 6) {
            float wind = move.hit - 2.6f;
            if (tick < wind) {
                float t = tick / wind;
                blend(out, key(move, false), Mth.sin(t * Mth.HALF_PI) * (1f + 0.06f * Mth.sin(t * Mth.PI))); // quickly up, then it hangs
            } else if (tick < move.hit) {
                blend(out, key(move, false), 1f);
                blend(out, key(move, true), (float) Math.pow((tick - wind) / (move.hit - wind), 1.9));
            } else {
                float since = tick - move.hit;
                float back = Mth.clamp((since - 3f) / Math.max(1f, move.ticks + 6 - move.hit - 3f), 0f, 1f);
                float past = 1f + 0.10f * Mth.sin(Math.min(since, 6f) / 6f * Mth.PI); // past the mark, and back to it
                blend(out, key(move, true), (1f - ease(back)) * past);
            }
        }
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

    /** Sets {@code rig} to what {@code now} asks for; {@code b} is the body as {@link Body#step} left it. */
    public void apply(Rig rig, Now now, Body b, int seed) {
        float s = now.seconds + seed % 97 * 1.7f;
        boolean calm = now.move == SusanooMove.NONE;
        float still = (calm ? 1f : 0.25f) * (1f - now.guard * 0.6f);
        at(lead, now, now.tick + LEAD);
        at(arm, now, now.tick);
        at(whip, now, now.tick - WHIP);
        float[] p = arm;
        p[3] = whip[3];
        p[4] = whip[4];
        p[5] = whip[5];
        p[9] = whip[9];
        p[10] = whip[10];
        p[11] = whip[11];
        float turn = lead[12], lean = lead[13], nod = p[14];

        // breath, a slow sway, and arms that never hang quite still
        float breath = Mth.sin(s * 1.25f), sway = Mth.sin(s * 0.52f), other = Mth.sin(s * 0.37f + 1.3f);
        p[0] += (breath * 1.8f + other * 3.2f) * still;
        p[6] += (Mth.sin(s * 1.25f + 0.7f) * 1.8f + Mth.sin(s * 0.41f) * 3.4f) * still;
        p[2] += (breath * 1.7f + sway * 1.6f) * still;
        p[8] += (breath * 1.7f - sway * 1.6f) * still;
        p[3] += Mth.sin(s * 0.63f + 0.4f) * 4f * still;
        p[9] += Mth.sin(s * 0.57f + 2.1f) * 4f * still;
        turn += other * 3f * still;
        float tilt = sway * 1.7f * still;

        // now and then it does something of its own accord
        float round = s / 13f, phase = (round - Mth.floor(round)) * 13f / 3.4f;
        float lookY = (Mth.sin(s * 0.23f) * 11f + Mth.sin(s * 0.61f + 2f) * 6f) * still, lookX = Mth.sin(s * 0.31f + 0.8f) * 4f * still;
        if (phase < 1f && now.guard <= 0f && calm && !now.holding) {
            float up = Mth.sin(phase * Mth.PI);
            up *= up;
            switch (Math.floorMod(Mth.floor(round), 4)) {
                case 0 -> { // rolls its shoulders and its neck
                    tilt += Mth.sin(phase * Mth.TWO_PI) * 6f;
                    lookY += Mth.sin(phase * Mth.TWO_PI) * 20f;
                    p[2] += up * 14f;
                    p[8] += up * 14f;
                    lean -= up * 7f;
                }
                case 1 -> { // lifts its left hand and closes it
                    p[6] += up * 44f;
                    p[9] += up * 26f;
                    p[11] += (phase > 0.5f ? 70f : -26f) * up;
                    lookX -= up * 10f;
                }
                case 2 -> { // looks down at whoever stands in it
                    lookX += up * 26f;
                    lean += up * 5f;
                }
                default -> { // searches far to both sides
                    lookY += Mth.sin(phase * Mth.TWO_PI) * 38f;
                    turn += Mth.sin(phase * Mth.TWO_PI) * 9f;
                    lookX -= up * 8f;
                }
            }
        }

        // its walk
        float go = b.amount * (now.flying ? 0.3f : 1f), g = b.gait;
        float swing = Mth.sin(g) * (13f + 9f * now.legs) * go * (calm ? 1f : 0.3f);
        p[0] -= swing + 9f * go * still;
        p[6] += swing - 9f * go * still;
        p[3] += 8f * go * still;
        p[9] += 8f * go * still;
        turn += Mth.sin(g) * 6.5f * go;
        tilt += Mth.cos(g) * 2.6f * go;
        float bob = Mth.cos(2 * g) * (now.legs > 0.5f ? 0.1f : 0.07f) * go;
        float air = Mth.clamp(b.air * 3f, 0f, 1f) * (now.flying ? 0.4f : 1f);
        p[2] += air * 24f;
        p[8] += air * 24f;
        p[0] -= air * Mth.clamp(b.rise * 1.6f, -22f, 22f);
        p[6] -= air * Mth.clamp(b.rise * 1.6f, -22f, 22f);

        int root = rig.bone("root"), waist = rig.bone("waist"), chest = rig.bone("chest"), neck = rig.bone("neck"), head = rig.bone("head");
        rig.move(root, 0, bob + (now.legs > 0.5f ? 0 : Mth.sin(s * 0.9f) * 0.06f * still) - b.drop * (1.6f + 2f * now.legs), 0);
        rig.turn(root, 0, rad(turn) * 0.2f, 0);
        rig.turn(waist, -rad(lean) * 0.5f - b.leanX * 0.55f - b.drop * 0.9f, rad(turn) * 0.32f + b.twist * 0.5f, -b.leanZ * 0.6f + rad(tilt) * 0.5f);
        rig.turn(chest, -rad(lean) * 0.45f - b.leanX * 0.5f - b.drop * 0.7f + breath * 0.016f * still, rad(turn) * 0.42f + b.twist * 0.6f, -b.leanZ * 0.4f - rad(tilt) * 0.8f);
        rig.size(chest, 1f + 0.007f * breath);
        float faceY = -rad(turn) * 0.62f - b.twist * 1.7f + rad(lookY), faceX = -rad(nod) - now.headPitch * 0.7f + rad(lean) * 0.5f + b.leanX * 0.8f + b.drop - rad(lookX);
        rig.turn(neck, faceX * 0.4f, faceY * 0.4f, rad(tilt) * 0.2f);
        rig.turn(head, faceX * 0.6f, faceY * 0.6f, rad(tilt) * 0.3f);
        float cry = now.move == SusanooMove.SLAM || now.move == SusanooMove.LOCK ? 0.34f : now.move == SusanooMove.NONE ? 0f : 0.16f;
        float open = calm ? 0f : Mth.sin(Mth.clamp(now.tick / (now.move.ticks + 4f), 0f, 1f) * Mth.PI) * cry;
        rig.turn(rig.bone("jaw"), 0.03f + 0.02f * breath * still + open, 0, 0);
        for (int i = 0; i < 7; i++) { // its ribs open and close with its breath, like hands
            float o = Mth.sin(s * 1.25f - i * 0.22f) * 0.022f * still;
            rig.turn(rig.bone("rib_r" + i), 0, o, o * 0.7f);
            rig.turn(rig.bone("rib_l" + i), 0, -o, -o * 0.7f);
        }
        if (now.move == SusanooMove.LOCK && now.tick > now.move.hit) { // it strains against the other
            float strain = Mth.sin(now.tick * 1.9f) * 2.2f + Mth.sin(now.tick * 3.7f) * 1.2f;
            p[0] += strain;
            p[6] += strain;
        }
        arm(rig, "r", 1, p, 0, s, still);
        arm(rig, "l", -1, p, 6, s, still);
        if (now.legs > 0f) {
            legs(rig, now, b, s, still);
        }
        if (now.wings > 0f) {
            float beat = now.flying ? Mth.sin(s * 3.1f) * 0.34f : Mth.sin(s * 0.8f) * 0.055f;
            float late = now.flying ? Mth.sin(s * 3.1f - 0.7f) * 0.3f : Mth.sin(s * 0.8f - 0.8f) * 0.06f;
            float shut = (1f - now.wings) * 0.9f;
            if (!calm) { // it throws them up and back before a blow, and beats them down behind it
                float blow = now.tick < now.move.hit - 2.6f ? ease(now.tick / (now.move.hit - 2.6f)) : 1f - ease((now.tick - now.move.hit + 2.6f) / (now.move.ticks + 6 - now.move.hit));
                float down = Mth.sin(Mth.clamp((now.tick - now.move.hit + 2.6f) / 11f, 0f, 1f) * Mth.PI);
                beat += blow * 0.42f - down * 0.36f;
                late += blow * 0.2f - down * 0.5f;
                shut += blow * 0.4f;
            }
            for (int side = 1; side >= -1; side -= 2) {
                String d = side > 0 ? "r" : "l";
                rig.turn(rig.bone("wing_" + d + 0), 0, side * (0.06f * breath * still + shut), side * (beat - shut * 0.6f));
                rig.turn(rig.bone("wing_" + d + 1), 0, side * (0.05f * sway + shut), side * (late + shut * 0.3f));
            }
            rig.turn(rig.bone("halo"), 0, 0, s * 0.12f);
        }
    }

    private static void arm(Rig rig, String side, int s, float[] p, int o, float time, float still) {
        int arm = rig.bone("arm_" + side);
        rig.turn(arm, rad(p[o]), -s * rad(p[o + 1]), s * rad(p[o + 2]));
        rig.turn(rig.bone("mantle_" + side), rad(p[o]) * 0.22f, -s * rad(p[o + 1]) * 0.3f, s * rad(p[o + 2]) * 0.35f + s * Math.max(0, rad(p[o] - 60)) * 0.28f);
        rig.turn(rig.bone("fore_" + side), rad(p[o + 3]), 0, 0);
        rig.turn(rig.bone("hand_" + side), rad(p[o + 4]), 0, 0);
        for (int f = 0; f < 4; f++) {
            float curl = -s * rad(p[o + 5] * (0.9f + f * 0.05f) + Mth.sin(time * 1.15f - f * 0.75f + s) * 7f * still);
            rig.turn(rig.bone("finger_" + side + f), 0, 0, curl * 0.92f);
            rig.turn(rig.bone("tip_" + side + f), 0, 0, curl * 0.88f);
        }
        rig.turn(rig.bone("thumb_" + side), rad(p[o + 5]) * -0.12f, 0, -s * rad(p[o + 5]) * 0.42f);
        rig.turn(rig.bone("thumbtip_" + side), rad(p[o + 5]) * -0.2f, 0, -s * rad(p[o + 5]) * 0.4f);
    }

    /** Two legs that carry it: thighs swing, knees bend on the way through, soles stay level while they stand. */
    private static void legs(Rig rig, Now now, Body b, float time, float still) {
        float go = Math.min(1f, b.amount) * (now.flying ? 0f : 1f);
        float air = Mth.clamp(b.air * 3f, 0f, 1f);
        float reach = b.forward < -0.4f ? 0.7f : 1f;
        float sink = 0;
        for (int side = 1; side >= -1; side -= 2) {
            String d = side > 0 ? "r" : "l";
            float g = b.gait + (side > 0 ? 0 : Mth.PI);
            float thigh = Mth.sin(g) * 27f * go * reach + 7f, bend = 13f + Math.max(0, Mth.cos(g)) * 46f * go;
            if (now.move != SusanooMove.NONE && go < 0.4f) { // it steps into its blows
                float in = Mth.sin(Mth.clamp(now.tick / now.move.ticks, 0f, 1f) * Mth.PI);
                thigh += (side > 0 ? -14f : 20f) * in;
                bend += (side > 0 ? 6f : 18f) * in;
            }
            thigh += b.drop * 90f;
            bend += b.drop * 170f;
            thigh = Mth.lerp(air, thigh, now.flying ? -6f + side * 5f + Mth.sin(time * 1.1f + side) * 3f : 34f + side * 10f);
            bend = Mth.lerp(air, bend, now.flying ? 24f + side * 7f : 52f);
            rig.turn(rig.bone("leg_" + d), rad(thigh), 0, side * rad(4f + 3f * (1 - go)) - b.leanZ * 0.5f);
            rig.turn(rig.bone("shin_" + d), -rad(bend), 0, 0);
            float level = Mth.lerp(air, bend - thigh, -34f);
            rig.turn(rig.bone("foot_" + d), rad(level) - rad(Math.max(0, Mth.cos(g)) * 16f * go), 0, -side * rad(4f));
            for (int j = 0; j < 5; j++) {
                float front = 1f - j / 4f;
                rig.turn(rig.bone("hem_" + d + j), rad(thigh) * (0.62f * front + 0.18f) - b.leanX * 0.4f, 0, side * (0.03f * Mth.sin(time * 0.9f + j) + 0.12f * air));
            }
            // how far the standing leg brings the hips down
            float down = 38f - 38f * Mth.cos(rad(thigh)) + 36f - 36f * Mth.cos(rad(thigh - bend));
            sink = side > 0 ? down : Math.min(sink, down);
        }
        rig.move(rig.bone("root"), 0, -sink / 16f * now.legs * (1f - air), 0);
    }

    private static float rad(float degrees) {
        return degrees * Mth.DEG_TO_RAD;
    }
}
