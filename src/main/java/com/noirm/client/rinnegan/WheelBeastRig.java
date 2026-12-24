package com.noirm.client.rinnegan;

import com.noirm.client.model.BakedBbModel;
import com.noirm.client.model.CreatureRig;
import com.noirm.rinnegan.BeastKind;
import com.noirm.rinnegan.RinneBeast;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * How the eight animals of the wheel move: nothing is played back, everything follows from how fast they go, where they look
 * and what they are doing. A positive turn about x lifts the front of a part and swings a leg forward.
 */
final class WheelBeastRig {
    static final int SEGMENTS = 16;

    /** What one of them remembers from frame to frame. */
    static final class State {
        final long seed;
        float phase, run, lookYaw, lookPitch, spin, fold, flap, roll, pitch, open, tongue, lastYaw, lastTicks = -1;
        /** What it does, how many ticks for, and for how many it will. */
        int act;
        float age;
        boolean air;
        /** How far away what it is after is, in the model's pixels, and how high it stands. */
        float far;
        /** The centipede's way (world), newest first. */
        final List<Vector3f> trail = new ArrayList<>();
        net.minecraft.world.phys.Vec3 from;
        final Vector3f at = new Vector3f();
        Vector3f coil;
        float coilWide = 1, coilHigh = 2, rear, carries;
        /** How thin it is, because it stands before the camera (0-1). */
        float gives;
        /** The dog's heads: where each is on its way to (yaw, pitch, how far back its neck begins, how large). */
        int heads = 1;
        final List<float[]> necks = new ArrayList<>();

        State(long seed) {
            this.seed = seed;
        }

        float wander(float t, int n, float every) { // a slow, never repeating look round
            float x = t / every + n * 7.3f;
            int i = Mth.floor(x);
            float f = CreatureRig.smooth((x - i) * 3f - 1f);
            return Mth.lerp(f, CreatureRig.hash(seed + n, i), CreatureRig.hash(seed + n, i + 1)) * 2 - 1;
        }
    }

    private WheelBeastRig() {}

    static void pose(BakedBbModel model, BeastKind kind, State s, float t) {
        model.resetPose();
        switch (kind) {
            case CHAMELEON -> chameleon(model, s, t);
            case DOG -> dog(model, s, t);
            case BIRD -> bird(model, s, t);
            case RHINO -> rhino(model, s, t);
            case OX -> ox(model, s, t);
            case CENTIPEDE -> centipede(model, s, t);
            case LOBSTER -> lobster(model, s, t);
            case PANDA -> panda(model, s, t);
        }
    }

    // ---------------------------------------------------------------- small words

    private static void rx(BakedBbModel m, String part, float by) {
        BakedBbModel.Part p = m.part(part);
        if (p != null) {
            p.xRot += by;
        }
    }

    private static void ry(BakedBbModel m, String part, float by) {
        BakedBbModel.Part p = m.part(part);
        if (p != null) {
            p.yRot += by;
        }
    }

    private static void rz(BakedBbModel m, String part, float by) {
        BakedBbModel.Part p = m.part(part);
        if (p != null) {
            p.zRot += by;
        }
    }

    private static void move(BakedBbModel m, String part, float x, float y, float z) {
        BakedBbModel.Part p = m.part(part);
        if (p != null) {
            p.x += x;
            p.y += y;
            p.z += z;
        }
    }

    private static float bump(float x, float from, float top, float to) {
        return x <= from || x >= to ? 0 : x < top ? CreatureRig.smooth((x - from) / (top - from)) : CreatureRig.smooth((to - x) / (to - top));
    }

    private static boolean is(State s, int act) {
        return s.act == act;
    }

    /** A bite in two halves: drawn back (0-1) and thrown forward (0-1). */
    private static float back(State s) {
        return is(s, RinneBeast.BITE) ? bump(s.age, 0, 3.4f, 5) : is(s, RinneBeast.READY) || is(s, RinneBeast.READY2) ? CreatureRig.smooth(s.age / 6) : 0;
    }

    private static float lunge(State s) {
        return is(s, RinneBeast.BITE) ? bump(s.age, 3.4f, 5.6f, 12) : 0;
    }

    private static float ready2(State s, float over) {
        return is(s, RinneBeast.READY2) ? CreatureRig.smooth(s.age / over) : 0;
    }

    private static void breathe(BakedBbModel m, String part, float t, float much) {
        BakedBbModel.Part p = m.part(part);
        if (p != null) {
            float b = 1 + much * (0.5f + 0.5f * Mth.sin(t * 2.1f));
            p.scaleX *= b;
            p.scaleY *= 1 + (b - 1) * 0.6f;
        }
    }

    private static void look(BakedBbModel m, State s, float t, String neck, String head, float much) {
        float idle = 1 - s.run, yaw = s.lookYaw + s.wander(t, 1, 3.1f) * 0.30f * idle, pitch = s.lookPitch + s.wander(t, 2, 4.3f) * 0.10f * idle;
        ry(m, neck, -yaw * 0.4f * much);
        rx(m, neck, -pitch * 0.4f * much);
        ry(m, head, -yaw * 0.6f * much);
        rx(m, head, -pitch * 0.6f * much);
        rz(m, head, s.wander(t, 3, 5.7f) * 0.10f * idle * much);
    }

    /** Four legs that carry something: a trot that opens into a gallop. */
    private static void legs(BakedBbModel m, State s, float swing, float lift) {
        float a = Mth.lerp(s.run, 0.30f, 1f) * swing * Math.min(1f, s.run * 4f), gallop = CreatureRig.smooth(s.run * 2.4f - 1.2f);
        leg(m, "fl", s.phase, a, lift, true);
        leg(m, "fr", s.phase + Mth.lerp(gallop, Mth.PI, 0.7f), a, lift, true);
        leg(m, "bl", s.phase + Mth.PI, a, lift, false);
        leg(m, "br", s.phase + Mth.lerp(gallop, 0, Mth.PI + 0.7f), a, lift, false);
        float bob = Mth.sin(s.phase * (gallop > 0.5f ? 1 : 2)) * Math.min(1f, s.run * 3);
        move(m, "body", 0, bob * (0.35f + 0.8f * gallop), 0);
        rx(m, "body", Mth.sin(s.phase + 0.6f) * 0.075f * gallop);
        rz(m, "body", Mth.sin(s.phase) * 0.025f * (1 - gallop) * Math.min(1, s.run * 3) + s.roll * 0.5f);
        rx(m, "neck", -Mth.sin(s.phase + 0.2f) * 0.07f * gallop);
    }

    private static void leg(BakedBbModel m, String which, float phase, float a, float lift, boolean front) {
        float up = Math.max(0, Mth.cos(phase)) * Math.min(1f, a * 3), sw = Mth.sin(phase) * a, bend = up * lift;
        rx(m, "leg_" + which, sw + (front ? 0.35f * bend : 0.5f * bend));
        rx(m, "shin_" + which, front ? -bend : -bend * 0.8f);
        rx(m, "foot_" + which, -(sw * 0.7f) - (front ? -0.5f : -0.2f) * bend);
    }

    private static void tail(BakedBbModel m, State s, float t, int n, float up, float side, float rate) {
        for (int i = 0; i < n; i++) {
            float k = (i + 1f) / n;
            ry(m, "tail" + i, Mth.sin(t * rate - i * 0.65f) * side * k + s.roll * 0.3f);
            rx(m, "tail" + i, -up / n + Mth.sin(t * rate * 0.6f - i * 0.5f) * side * 0.3f * k);
        }
    }

    // ---------------------------------------------------------------- the eight

    private static void chameleon(BakedBbModel m, State s, float t) {
        sprawl(m, s);
        // the old hesitation: a step, and a step back
        float rock = Mth.sin(t * 2.6f) * 0.7f * (1 - s.run * 0.6f);
        move(m, "body", 0, -0.4f + Mth.sin(t * 1.3f) * 0.15f, rock);
        for (String leg : new String[] {"fl", "fr", "bl", "br"}) {
            rx(m, "leg_" + leg, -rock * 0.05f);
        }
        breathe(m, "body", t, 0.02f);
        look(m, s, t, "neck", "head", 1f);
        // each eye has its own mind
        rx(m, "eye_l", s.wander(t, 11, 0.9f) * 0.6f);
        rx(m, "eye_r", s.wander(t, 12, 1.1f) * 0.6f);
        float back = back(s), lunge = lunge(s), out = s.tongue;
        rx(m, "neck", 0.25f * back - 0.25f * lunge);
        move(m, "neck", 0, 0, 1.6f * back - 2.6f * lunge);
        rx(m, "jaw", -0.55f * Math.max(out > 0 ? 1 : 0, Math.max(lunge, back * 0.4f)) - 0.02f * Mth.sin(t * 2));
        BakedBbModel.Part tongue = m.part("tongue");
        if (tongue != null) {
            tongue.visible = out > 0.01f;
            tongue.scaleZ = Math.max(0.05f, out * Math.max(10, s.far) / 6.8f);
        }
        // the snake: it looks where the animal doesn't, and strikes over its back
        for (int i = 0; i < 8; i++) {
            float k = i / 7f, over = is(s, RinneBeast.ART2) ? bump(s.age, -2, 5.5f, 18) : 0, draw = ready2(s, 8) * (1 - over), bite = lunge * (0.30f + 0.08f * k) - 0.18f * draw - over * (0.44f + 0.02f * i);
            ry(m, "tail" + i, (Mth.sin(t * 1.5f - i * 0.7f) * 0.17f + s.wander(t, 5, 2.4f) * 0.10f) * (1 - lunge));
            rx(m, "tail" + i, 0.02f + 0.13f * (i < 4 ? 1 : -0.7f) + Mth.sin(t * 1.1f - i * 0.5f) * 0.05f + bite);
        }
        rx(m, "snake", -0.5f + 0.4f * Mth.sin(t * 0.9f) * (1 - lunge) - 0.4f * lunge);
        rx(m, "snake_jaw", 0.10f + 0.7f * Math.max(Math.max(lunge, is(s, RinneBeast.ART2) || is(s, RinneBeast.READY2) ? 1 : 0), bump(s.wander(t, 6, 3f), 0.6f, 0.8f, 1f)));
    }

    private static void dog(BakedBbModel m, State s, float t) {
        legs(m, s, 0.72f, 1.0f);
        breathe(m, "body", t * 1.6f, 0.02f);
        rx(m, "body", -0.06f * back(s) + 0.05f * lunge(s));
        tail(m, s, t, 5, 0.5f - 0.5f * s.run, 0.24f, 4.5f);
    }

    /** The parts of a head that comes apart into two. */
    static final java.util.Set<String> HEAD = java.util.Set.of("neck", "head", "jaw", "ear_l", "ear_r");

    /** Where the {@code i}th of {@code n} heads wants to be: three abreast, the next rows over and behind them. */
    private static float[] place(int i, int n) {
        int row = 0, in = i, wide = 3;
        while (in >= wide) {
            in -= wide;
            row++;
            wide = 3 + row;
        }
        int left = n - (i - in), here = Math.min(wide, left);
        // (the first of them stays in the middle: 0, 1, -1, 2, -2 ...)
        float side = here % 2 == 1 ? (in + 1) / 2 * (in % 2 == 1 ? 1 : -1) : (in / 2 + 0.5f) * (in % 2 == 0 ? 1 : -1);
        float spread = Math.min(0.62f, 1.5f / Math.max(1, here - 1)) * (1 + 0.12f * row), size = n <= 2 ? 0.94f : n <= 4 ? 0.84f : n <= 9 ? 0.74f : 0.64f;
        return new float[] {side * spread, 0.42f * row - (n > 1 ? 0.06f : 0) + (Math.abs(side) > 1 ? 0.10f : 0), row, i == 0 && n == 1 ? 1 : size};
    }

    /** Heads part from the one they were, and go back into it. */
    static void part(State s, int heads, float dt) {
        int shown = Math.min(heads, 24);
        while (s.necks.size() < shown) {
            int i = s.necks.size();
            s.necks.add(i == 0 ? place(0, 1) : s.necks.get((i - 1) / 2).clone());
        }
        for (int i = s.necks.size() - 1; i >= 0; i--) {
            float[] now = s.necks.get(i), to = i < shown ? place(i, shown) : s.necks.get((i - 1) / 2);
            float off = 0;
            for (int k = 0; k < 4; k++) {
                now[k] = CreatureRig.approach(now[k], to[k], dt, 0.13f);
                off += Math.abs(now[k] - to[k]);
            }
            if (i >= shown && off < 0.05f && i == s.necks.size() - 1) {
                s.necks.remove(i);
            }
        }
        s.heads = heads;
    }

    /** One of the dog's heads, the others left as they are. */
    static void dogHead(BakedBbModel m, State s, float t, int i) {
        for (String part : HEAD) {
            BakedBbModel.Part p = m.part(part);
            if (p != null) {
                p.resetPose();
            }
        }
        float[] at = s.necks.get(i);
        int n = s.necks.size();
        BakedBbModel.Part neck = m.part("neck");
        neck.scaleX = neck.scaleY = neck.scaleZ = at[3];
        neck.x += -at[0] * 3.2f;
        neck.y += at[2] * 2.2f;
        neck.z += at[2] * 3.4f + Math.abs(at[0]) * 1.4f;
        neck.yRot -= at[0];
        neck.xRot += at[1] - at[2] * 0.12f;
        float turn = i % 3 * 6;
        boolean storm = is(s, RinneBeast.ART), howl = is(s, RinneBeast.ART2);
        float snap = storm ? Math.max(bump(s.age - turn, 1, 4.4f, 9), bump(s.age - turn - 18, 1, 4.4f, 9)) : lunge(s) * (i == 0 ? 1 : 0.55f + 0.45f * CreatureRig.hash(s.seed, i)), draw = storm ? bump(s.age - turn, -2, 1, 3) : back(s);
        float up = howl ? CreatureRig.envelope(s.age / 20f, 1.7f) : 0, free = (1 - Math.max(snap, draw)) * (1 - up);
        float yaw = s.lookYaw * (i == 0 ? 1 : 0.45f) + s.wander(t, 20 + i * 3, 1.7f + 0.2f * (i % 4)) * (i == 0 ? 0.25f : 0.42f) * free, pitch = s.lookPitch * 0.6f + s.wander(t, 21 + i * 3, 2.3f) * 0.16f * free;
        neck.yRot -= yaw * 0.4f;
        neck.xRot += -pitch * 0.4f + 0.30f * draw - 0.42f * snap + 0.55f * up + 0.03f * Mth.sin(t * 2 + i);
        neck.y -= 0.6f * snap;
        neck.z += 2.4f * draw - 5.2f * snap;
        ry(m, "head", -yaw * 0.6f + at[0] * 0.55f * (snap + up * 0.3f + 0.35f));
        rx(m, "head", -pitch * 0.6f - at[1] * 0.75f + 0.25f * snap + 0.75f * up - 0.05f);
        rz(m, "head", s.wander(t, 22 + i * 3, 3.1f) * 0.22f * free);
        float pant = 0.07f * Math.max(0, Mth.sin(t * 9 + i)) * (0.4f + s.run);
        rx(m, "jaw", 0.20f * (1 - Math.max(draw, up)) * (n > 1 ? 0.6f : 1) - 0.42f * Math.max(draw, snap > 0.55f ? -0.8f : snap) - pant - 0.5f * up + 0.04f * up * Mth.sin(t * 30));
        float twitch = bump(s.wander(t, 40 + i, 0.8f), 0.55f, 0.75f, 1f), flat = Math.max(snap, draw);
        rz(m, "ear_l", -0.3f * twitch);
        rz(m, "ear_r", 0.3f * twitch);
        rx(m, "ear_l", -0.45f * flat);
        rx(m, "ear_r", -0.45f * flat);
    }

    /** Legs that stand out to the sides: they reach, and set down. */
    private static void sprawl(BakedBbModel m, State s) {
        float a = Math.min(1, s.run * 3.5f);
        String[] legs = {"fl", "br", "fr", "bl"};
        for (int i = 0; i < 4; i++) {
            float p = s.phase + (i < 2 ? 0 : Mth.PI) + (i % 2) * 0.5f, side = legs[i].endsWith("l") ? 1 : -1, up = Math.max(0, Mth.cos(p)) * a;
            ry(m, "leg_" + legs[i], side * Mth.sin(p) * 0.42f * a);
            rz(m, "leg_" + legs[i], side * up * 0.42f);
            rz(m, "shin_" + legs[i], -side * up * 0.30f);
        }
        rz(m, "body", Mth.sin(s.phase) * 0.05f * a + s.roll * 0.5f);
        ry(m, "body", Mth.sin(s.phase) * 0.06f * a);
    }

    private static void bird(BakedBbModel m, State s, float t) {
        float air = 1 - s.fold, beat = Mth.sin(s.flap), after = Mth.sin(s.flap - 0.75f), last = Mth.sin(s.flap - 1.5f), hard = s.open;
        rx(m, "body", s.pitch * air);
        rz(m, "body", s.roll * air);
        move(m, "body", 0, -beat * 1.1f * hard * air, 0);
        rx(m, "head", -s.pitch * 0.55f * air);
        rx(m, "neck", -s.pitch * 0.35f * air - 0.35f * air);
        look(m, s, t, "neck", "head", 0.8f);
        BakedBbModel.Part drill = m.part("drill");
        if (drill != null) {
            drill.zRot += s.spin;
            rz(m, "drill_mid", s.spin * 0.8f);
            rz(m, "drill_tip", s.spin * 1.3f);
        }
        rx(m, "jaw", -0.35f * Math.max(back(s), lunge(s)) - 0.03f);
        move(m, "neck", 0, 0, 2 * back(s) - 3.5f * lunge(s));
        rx(m, "neck", 0.3f * back(s) - 0.5f * lunge(s));
        for (int side = -1; side <= 1; side += 2) {
            String k = side > 0 ? "l" : "r";
            float glide = 0.16f * (1 - hard);
            rz(m, "wing_" + k, side * ((0.72f * beat * hard + glide) * air - 0.30f * s.fold));
            rz(m, "mid_" + k, side * ((0.48f * after * hard - glide * 0.5f) * air + 0.08f * s.fold));
            rz(m, "tip_" + k, side * ((0.42f * last * hard + 0.10f) * air + 0.06f * s.fold));
            ry(m, "wing_" + k, side * (-1.15f * s.fold - 0.16f * air));
            ry(m, "mid_" + k, side * (2.25f * s.fold + 0.12f * air));
            ry(m, "tip_" + k, side * (-2.20f * s.fold - 0.30f * air));
            float walk = Mth.sin(s.phase + (side > 0 ? 0 : Mth.PI)) * 0.5f * Math.min(1, s.run * 3) * s.fold, grabs = s.carries, trails = air * (1 - grabs);
            rx(m, "leg_b" + k, walk - 1.15f * trails + 0.25f * grabs * air);
            rx(m, "shin_b" + k, -0.5f * trails - Math.max(0, walk) * 0.6f);
            rx(m, "foot_b" + k, -walk * 0.5f - 0.6f * trails);
            rz(m, "leg_b" + k, side * -0.16f * grabs);
        }
        rx(m, "tail0", 0.12f * Mth.sin(t * 1.7f) - 0.15f * s.fold + 0.1f * beat * hard * air);
        rz(m, "tail0", -s.roll * 0.6f);
        breathe(m, "body", t, 0.015f);
    }

    private static void rhino(BakedBbModel m, State s, float t) {
        legs(m, s, 0.50f, 0.8f);
        breathe(m, "body", t * 0.8f, 0.015f);
        look(m, s, t, "neck", "head", 0.7f);
        float ready = is(s, RinneBeast.READY) ? CreatureRig.smooth(s.age / 6) : 0, run = is(s, RinneBeast.ART) ? 1 : 0, digs = ready2(s, 12), heaves = is(s, RinneBeast.ART2) ? bump(s.age, -4, 4, 26) : 0;
        float back = back(s) * (1 - Math.max(ready, digs)), lunge = lunge(s);
        rx(m, "neck", -0.62f * digs * (1 - heaves) + 0.62f * heaves); // the horn goes into the ground, and comes up with it
        rx(m, "head", -0.55f * digs * (1 - heaves) + 0.35f * heaves);
        move(m, "neck", 0, -3.5f * digs, -1.5f * digs);
        rx(m, "body", -0.10f * digs + 0.14f * heaves);
        rx(m, "neck", -0.42f * Math.max(ready, run) - 0.20f * back + 0.55f * lunge);
        rx(m, "head", -0.12f * Math.max(ready, run) + 0.25f * lunge);
        move(m, "neck", 0, -1.2f * Math.max(ready, run), 1.5f * back - 2.6f * lunge);
        if (ready > 0) { // it paws the ground
            float paw = Mth.sin(s.age * 1.05f);
            rx(m, "leg_fl", 0.45f * paw * ready);
            rx(m, "shin_fl", -0.9f * Math.max(0, Mth.cos(s.age * 1.05f)) * ready);
            rx(m, "body", -0.05f * ready);
        }
        ears(m, s, t);
        tail(m, s, t, 3, -0.9f + 1.5f * run, 0.25f, 2.6f);
        rx(m, "jaw", 0.04f - 0.28f * Math.max(ready, lunge));
    }

    private static void ears(BakedBbModel m, State s, float t) {
        rz(m, "ear_l", -0.35f * bump(s.wander(t, 41, 0.9f), 0.5f, 0.7f, 1f));
        rz(m, "ear_r", 0.35f * bump(s.wander(t, 42, 1.1f), 0.5f, 0.7f, 1f));
    }

    private static void ox(BakedBbModel m, State s, float t) {
        legs(m, s, 0.55f, 0.9f);
        breathe(m, "body", t * 0.9f, 0.018f);
        look(m, s, t, "neck", "head", 0.7f);
        float toll = is(s, RinneBeast.ART2) ? CreatureRig.envelope(s.age / 20f, 1.2f) : 0, swing = toll * Mth.sin((s.age - 2) * Mth.TWO_PI / 16f), rears = ready2(s, 12) + (is(s, RinneBeast.ART2) ? Mth.clamp(1 - s.age / 3f, 0, 1) : 0);
        ry(m, "neck", 0.55f * swing); // it swings them like somebody ringing for a fire
        rz(m, "head", 0.50f * swing);
        rx(m, "body", 0.34f * rears);
        move(m, "body", 0, 2.2f * rears, 2 * rears);
        rx(m, "leg_fl", 0.9f * rears);
        rx(m, "leg_fr", 0.6f * rears);
        rx(m, "shin_fl", -1.2f * rears);
        rx(m, "shin_fr", -0.9f * rears);
        float low = is(s, RinneBeast.READY) ? CreatureRig.smooth(s.age / 7) : is(s, RinneBeast.ART) ? Mth.clamp(1 - s.age / 2f, 0, 1) : back(s) * 0.6f;
        float toss = is(s, RinneBeast.ART) ? bump(s.age, 0, 2.6f, 14) : lunge(s) * 0.5f;
        rx(m, "neck", -0.62f * low + 0.75f * toss);
        rx(m, "head", -0.35f * low + 0.45f * toss);
        move(m, "neck", 0, -1.8f * low + 1.5f * toss, -1.8f * toss);
        rx(m, "body", -0.05f * low + 0.16f * toss);
        rx(m, "leg_fl", 0.7f * toss * (is(s, RinneBeast.ART) ? 1 : 0));
        rx(m, "shin_fl", -0.9f * toss * (is(s, RinneBeast.ART) ? 1 : 0));
        rx(m, "ring", Mth.sin(t * 2.3f) * 0.12f + s.run * Mth.sin(s.phase * 2) * 0.3f + 0.7f * low);
        ears(m, s, t);
        tail(m, s, t, 5, -1.45f + 1.3f * s.run, 0.20f, 2.2f);
        rx(m, "jaw", -0.04f - 0.10f * Math.max(0, Mth.sin(t * 5)) * bump(s.wander(t, 50, 6f), 0f, 0.4f, 1f) - 0.35f * toss);
    }

    private static void lobster(BakedBbModel m, State s, float t) {
        float grabs = s.carries, reach = ready2(s, 12), walk = Math.min(1, s.run * 4), back = back(s) * (1 - reach), lunge = lunge(s), foam = is(s, RinneBeast.ART) ? CreatureRig.envelope(s.age / 20f, 2.2f) : 0;
        move(m, "body", 0, 0.5f + 0.35f * Mth.sin(t * 1.8f) + Mth.sin(s.phase * 2) * 0.3f * walk, 0);
        rx(m, "body", 0.14f * Math.max(foam, back) + Mth.sin(t * 1.8f + 1) * 0.015f);
        rz(m, "body", s.roll * 0.3f);
        for (int side = -1; side <= 1; side += 2) {
            String k = side > 0 ? "l" : "r";
            for (int i = 0; i < 4; i++) {
                float p = s.phase + i * 1.6f + (side > 0 ? 0 : Mth.PI);
                ry(m, "legs" + i + "_" + k, side * Mth.sin(p) * 0.26f * walk);
                rz(m, "legs" + i + "_" + k, side * (Math.max(0, Mth.cos(p)) * 0.24f * walk + Mth.sin(t * 1.8f) * 0.02f));
                rz(m, "shins" + i + "_" + k, side * (-0.16f * Math.max(0, Mth.cos(p)) * walk - Mth.sin(t * 1.8f) * 0.02f));
            }
            float big = side > 0 ? 1 : 0.8f, idle = s.wander(t, side > 0 ? 60 : 61, 2.2f);
            ry(m, "claw_" + k, side * (0.10f * idle - 0.45f * foam - 0.35f * back + 0.25f * lunge * big));
            rx(m, "claw_" + k, 0.14f * idle + 0.45f * Math.max(foam, back) - 0.05f * lunge);
            move(m, "claw_" + k, 0, 0, 1.5f * back - 5f * lunge * big);
            if (side > 0) { // the one that breaks: open, out, shut round somebody, and up with them
                ry(m, "claw_l", 0.40f * reach - 0.05f * grabs);
                rx(m, "claw_l", 0.20f * reach + 0.10f * grabs + 0.03f * grabs * Mth.sin(t * 14));
                ry(m, "pinch_l", 0.55f * reach + 0.22f * grabs - 0.10f * grabs * Math.max(0, Mth.sin(t * 7)));
            }
            ry(m, "pinch_" + k, side * (0.04f + 0.5f * Math.max(back, foam * (0.5f + 0.5f * Mth.sin(t * 7 + side))) + 0.25f * bump(s.wander(t, side > 0 ? 62 : 63, 0.7f), 0.3f, 0.6f, 1f)) * (1 - lunge));
            ry(m, "eye_" + k, side * 0.12f * s.wander(t, side > 0 ? 64 : 65, 1.3f) - s.lookYaw * 0.4f);
            rx(m, "feeler_" + k, 0.20f * Mth.sin(t * 1.4f + side) + 0.1f * Mth.sin(t * 3.7f + side * 2));
            ry(m, "feeler_" + k, side * 0.18f * Mth.sin(t * 0.9f + side));
        }
        for (int i = 0; i < 6; i++) {
            rx(m, "tail" + i, -0.13f - 0.03f * i + 0.045f * Mth.sin(t * 1.8f - i * 0.5f) - 0.12f * Math.max(back, Math.max(foam, reach))); // carried high, like a scorpion's
        }
        rx(m, "jaw", -0.15f * Math.max(0, Mth.sin(t * 11)) * (0.25f + foam) - 0.25f * foam);
    }

    private static void panda(BakedBbModel m, State s, float t) {
        float walk = Math.min(1, s.run * 3), sw = Mth.sin(s.phase), ready = is(s, RinneBeast.READY) ? CreatureRig.smooth(s.age / 8) : 0;
        float ball = is(s, RinneBeast.ART2) ? CreatureRig.smooth(s.age / 5) * CreatureRig.smooth((52 - s.age) / 5) : 0.6f * ready2(s, 12);
        float slam = is(s, RinneBeast.ART) ? bump(s.age, -3, 1.5f, 14) : 0, guard = is(s, RinneBeast.GUARD) ? bump(s.age, -2, 0.6f, 14) : 0, back = back(s) * (1 - ready), lunge = lunge(s);
        breathe(m, "body", t * 0.8f, 0.018f);
        move(m, "body", sw * 0.6f * walk, Math.abs(Mth.cos(s.phase)) * 0.6f * walk, 0);
        rz(m, "body", -sw * 0.07f * walk);
        rx(m, "body", 0.10f * ready - 0.38f * slam - 0.10f * s.run - 0.12f * lunge);
        look(m, s, t, "neck", "head", 0.9f);
        rx(m, "head", 0.10f * ready + 0.20f * slam - 0.22f * guard - 1.1f * ball);
        move(m, "neck", 0, -7 * ball, 5 * ball);
        rx(m, "body", -0.25f * ball);
        ears(m, s, t);
        for (int side = -1; side <= 1; side += 2) {
            String k = side > 0 ? "l" : "r";
            float p = side * sw * walk, strikes = side > 0 ? 1 : 0.15f;
            rx(m, "leg_b" + k, 0.5f * p);
            rx(m, "shin_b" + k, -0.4f * Math.max(0, side * Mth.cos(s.phase)) * walk);
            rx(m, "claw_" + k, -0.45f * p + 0.05f * Mth.sin(t * 1.7f + side) + 2.75f * ready + 1.15f * slam + 1.35f * guard + strikes * (2.2f * back + 1.1f * lunge));
            rz(m, "claw_" + k, side * (0.04f + 0.05f * Mth.sin(t * 1.7f) - 0.15f * ready));
            ry(m, "claw_" + k, side * 0.75f * guard + side * 0.5f * strikes * lunge);
            rx(m, "claw_" + k, 0.9f * ball); // knees up, arms round them
            ry(m, "claw_" + k, side * 0.55f * ball);
            move(m, "claw_" + k, -side * 3 * ball, -5 * ball, 1 * ball);
            rx(m, "leg_b" + k, 1.1f * ball);
            move(m, "leg_b" + k, -side * 1.5f * ball, 4 * ball, -3 * ball);
            rx(m, "fore_" + k, 1.0f * ball);
            rx(m, "fore_" + k, 0.5f * ready + 0.25f * slam + 1.0f * guard + 0.5f * back * strikes);
        }
        rx(m, "jaw", -0.04f - 0.35f * Math.max(ready, slam));
    }

    // ---------------------------------------------------------------- the centipede: its body goes where its head has been

    /** The way it came, one point a frame at most (kept from {@link State#from}, so that far places don't shake). */
    static void trace(State s, net.minecraft.world.phys.Vec3 now, float yaw) {
        if (s.from == null) {
            s.from = now;
        }
        Vector3f at = now.subtract(s.from).toVector3f();
        s.at.set(at);
        if (!s.trail.isEmpty() && s.trail.get(0).distanceSquared(at) > 9) {
            s.trail.clear();
        }
        if (s.trail.isEmpty()) {
            float bx = Mth.sin(yaw), bz = -Mth.cos(yaw);
            for (int i = 0; i < 120; i++) {
                float w = 0.35f * Mth.sin(i * 0.12f);
                s.trail.add(new Vector3f(at.x + bx * i * 0.15f + w * bz, at.y, at.z + bz * i * 0.15f - w * bx));
            }
        } else if (s.trail.get(0).distanceSquared(at) > 0.012f) {
            s.trail.add(0, at);
            if (s.trail.size() > 260) {
                s.trail.remove(s.trail.size() - 1);
            }
        }
    }

    /** A point of the centipede's way, {@code far} blocks behind its head (from {@link State#from}). */
    static Vector3f along(State s, float far) {
        Vector3f at = s.at;
        for (Vector3f next : s.trail) {
            float d = at.distance(next);
            if (d >= far) {
                return new Vector3f(at).lerp(next, far / Math.max(1e-4f, d));
            }
            far -= d;
            at = next;
        }
        return new Vector3f(at);
    }

    /** Lays the segments along the trail, or round what it holds. {@code unturn}: the world's directions in the model's; {@code size}: blocks per block of the model. */
    static void lay(BakedBbModel m, State s, Matrix3f unturn, float size, float t) {
        float step = 4f / 16f * size, coil = s.coil == null ? 0 : CreatureRig.smooth(s.open);
        Vector3f[] at = new Vector3f[SEGMENTS + 1];
        for (int i = 0; i <= SEGMENTS; i++) {
            at[i] = along(s, i * step).sub(s.at);
            float side = Mth.sin(t * 3.2f - i * 0.7f) * 0.05f * size * Math.min(1, i / 3f);
            float up = Math.max(0, 1 - i / 6f);
            at[i].add(side, s.rear * size * 2.0f * up * up, side * 0.6f);
            if (coil > 0) {
                float a = i * step / Math.max(0.6f, s.coilWide) + t * 1.1f, k = 1 - i / (float) SEGMENTS;
                at[i].lerp(new Vector3f(s.coil).add(Mth.cos(a) * s.coilWide, s.coilHigh * (0.08f + 0.95f * k), Mth.sin(a) * s.coilWide), coil);
            }
        }
        Vector3f first = unturn.transform(new Vector3f(at[0])).mul(16f / size);
        BakedBbModel.Part root = m.part("root"), head = m.part("seg0");
        if (root == null || head == null) {
            return;
        }
        root.x += first.x;
        root.y += first.y;
        root.z += first.z + 10f - 5f * (1 - coil);
        Matrix3f was = new Matrix3f();
        for (int i = 0; i < SEGMENTS; i++) {
            Vector3f way = unturn.transform(new Vector3f(at[i + 1]).sub(at[i]));
            if (way.lengthSquared() < 1e-6f) {
                way.set(0, 0, 1);
            }
            way.normalize();
            Matrix3f now = new Matrix3f().rotationYXZ((float) Mth.atan2(way.x, way.z), (float) -Math.asin(Mth.clamp(way.y, -1, 1)), 0);
            if (coil > 0) { // its feet are on what it holds
                now.rotateZ(-1.35f * coil);
            }
            Vector3f turn = new Matrix3f(was).transpose().mul(now).getEulerAnglesZYX(new Vector3f());
            BakedBbModel.Part seg = m.part("seg" + i);
            if (seg != null) {
                seg.xRot += turn.x;
                seg.yRot += turn.y;
                seg.zRot += turn.z;
            }
            was = now;
        }
    }

    private static void centipede(BakedBbModel m, State s, float t) {
        float walk = Math.min(1, s.run * 4), back = back(s), lunge = lunge(s), hold = s.coil == null ? 0 : s.open;
        for (int i = 0; i < SEGMENTS; i++) {
            for (int side = -1; side <= 1; side += 2) {
                String k = side > 0 ? "_l" : "_r";
                float p = s.phase * 1.7f + i * 0.85f + (side > 0 ? 0 : 1.6f), idle = Mth.sin(t * 1.3f + i * 0.9f + side) * 0.06f;
                ry(m, "legs" + i + k, side * (Mth.sin(p) * 0.42f * walk + idle));
                rz(m, "legs" + i + k, side * (Math.max(0, Mth.cos(p)) * 0.40f * walk + idle * 0.5f - 0.5f * hold));
                rz(m, "shins" + i + k, side * -0.45f * hold);
            }
        }
        rx(m, "head", -0.75f * s.rear);
        rx(m, "head", 0.10f + 0.35f * back - 0.15f * lunge - s.lookPitch * 0.4f);
        ry(m, "head", -s.lookYaw * 0.6f + 0.15f * s.wander(t, 70, 1.6f));
        move(m, "head", 0, 1.2f * back, 1.5f * back - 2.4f * lunge);
        for (int side = -1; side <= 1; side += 2) {
            String k = side > 0 ? "l" : "r";
            ry(m, "claw_" + k, side * (-0.10f + 0.5f * back - 0.25f * lunge + 0.12f * Mth.sin(t * 2.2f)));
            rx(m, "feeler_" + k, 0.25f * Mth.sin(t * 2.3f + side) + 0.15f * Mth.sin(t * 5.1f + side * 2));
            ry(m, "feeler_" + k, side * 0.25f * Mth.sin(t * 1.7f + side));
            ry(m, "hook_" + k, side * 0.15f * Mth.sin(t * 1.9f));
        }
        rx(m, "jaw", -0.2f * Math.max(back, 0.5f + 0.5f * Mth.sin(t * 6)));
    }
}
