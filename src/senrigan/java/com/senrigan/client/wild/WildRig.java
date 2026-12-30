package com.senrigan.client.wild;

import com.noirm.client.model.BakedBbModel;
import com.noirm.client.model.CreatureRig;
import com.senrigan.wild.WildBeast;
import com.senrigan.wild.WildKind;
import net.minecraft.util.Mth;
import org.joml.Matrix3f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.List;

/**
 * How the new land's animals move: gaits driven by the ground they cover, breath, blinks, ears and tails with a mind of their
 * own, and one posture per thing they do ({@link WildBeast#act}), each eased in and out so they lie down and get up.
 */
final class WildRig {
    /** What one animal's body remembers between frames. */
    static final class State {
        final long seed;
        final float[] w = new float[12];
        final CreatureRig.Blinker blink;
        final CreatureRig.Twitch earL, earR, flick;
        final CreatureRig.Spring tail = new CreatureRig.Spring();
        float run, phase, lookYaw, lookPitch, lastTicks = -1, lastYaw, swim;
        int act;
        float age;
        // the centipede's way
        net.minecraft.world.phys.Vec3 from;
        final Vector3f at = new Vector3f();
        final List<Vector3f> trail = new ArrayList<>();

        State(long seed) {
            this.seed = seed;
            blink = new CreatureRig.Blinker(seed);
            earL = new CreatureRig.Twitch(seed + 1, 2, 7, .35f);
            earR = new CreatureRig.Twitch(seed + 2, 2, 8, .35f);
            flick = new CreatureRig.Twitch(seed + 3, 3, 9, .6f);
        }

        /** A slow wandering number, -1 to 1. */
        float wander(float t, int n, float every) {
            float s = t / every + CreatureRig.hash(seed, n) * 50;
            int i = Mth.floor(s);
            float f = CreatureRig.smooth((s - i) * 2.2f);
            return Mth.lerp(f, CreatureRig.hash(seed + n, i), CreatureRig.hash(seed + n, i + 1)) * 2 - 1;
        }
    }

    private WildRig() {}

    private static void rx(BakedBbModel m, String part, float a) {
        BakedBbModel.Part p = m.part(part);
        if (p != null) {
            p.xRot += a;
        }
    }

    private static void ry(BakedBbModel m, String part, float a) {
        BakedBbModel.Part p = m.part(part);
        if (p != null) {
            p.yRot += a;
        }
    }

    private static void rz(BakedBbModel m, String part, float a) {
        BakedBbModel.Part p = m.part(part);
        if (p != null) {
            p.zRot += a;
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

    private static void breathe(BakedBbModel m, String part, float t, float rate, float much) {
        BakedBbModel.Part p = m.part(part);
        if (p != null) {
            float b = Mth.sin(t * rate) * much;
            p.scaleX *= 1 + b;
            p.scaleY *= 1 + b * .7f;
        }
    }

    static void pose(BakedBbModel m, WildKind kind, State s, float t, boolean baby) {
        m.resetPose();
        switch (kind) {
            case BOAR -> boar(m, s, t);
            case TANUKI -> tanuki(m, s, t);
            case MONKEY -> monkey(m, s, t);
            case GIANT_SALAMANDER -> salamander(m, s, t);
            case GIANT_CENTIPEDE -> centipede(m, s, t);
        }
        if (baby) {
            BakedBbModel.Part head = m.part("head");
            if (head != null) {
                head.scaleX = head.scaleY = head.scaleZ = 1.35f;
            }
        }
    }

    private static void leg(BakedBbModel m, State s, String which, float phase, float a, float lift, boolean front, float down) {
        float up = Math.max(0, Mth.cos(phase)) * Math.min(1, a * 3), sw = Mth.sin(phase) * a, bend = up * lift, free = 1 - down;
        rx(m, "leg_" + which, (sw + (front ? .35f : .5f) * bend) * free);
        rx(m, "shin_" + which, (front ? -bend : -bend * .8f) * free);
        rx(m, "foot_" + which, (-(sw * .7f) - (front ? -.5f : -.2f) * bend) * free);
    }

    private static void four(BakedBbModel m, State s, float swing, float lift, float down) {
        float a = Mth.lerp(s.run, .35f, 1) * swing * Math.min(1, s.run * 5), gallop = CreatureRig.smooth(s.run * 2.4f - 1.3f);
        leg(m, s, "fl", s.phase, a, lift, true, down);
        leg(m, s, "fr", s.phase + Mth.lerp(gallop, Mth.PI, .7f), a, lift, true, down);
        leg(m, s, "bl", s.phase + Mth.PI, a, lift, false, down);
        leg(m, s, "br", s.phase + Mth.lerp(gallop, 0, Mth.PI + .7f), a, lift, false, down);
        float k = Math.min(1, s.run * 3);
        move(m, "body", 0, Mth.sin(s.phase * (gallop > .5f ? 1 : 2)) * .45f * k, 0);
        rx(m, "body", Mth.sin(s.phase) * .09f * gallop);
    }

    private static void look(BakedBbModel m, State s, float t, float free) {
        float idle = (1 - s.run) * free, yaw = (s.lookYaw + s.wander(t, 1, 3.1f) * .3f * idle) * free, pitch = (s.lookPitch + s.wander(t, 2, 4.3f) * .1f * idle) * free;
        ry(m, "neck", -yaw * .4f);
        rx(m, "neck", -pitch * .4f);
        ry(m, "head", -yaw * .6f);
        rx(m, "head", -pitch * .6f);
        rz(m, "head", s.wander(t, 3, 5.7f) * .1f * idle);
    }

    private static void ears(BakedBbModel m, State s, float t, float back) {
        rz(m, "ear_l", s.earL.value(t) * .5f - back * .4f);
        rz(m, "ear_r", -s.earR.value(t) * .5f + back * .4f);
        rx(m, "ear_l", -back * .5f);
        rx(m, "ear_r", -back * .5f);
    }

    /** Folds four legs under a body that lies down: {@code k} how far, {@code high} how many pixels the body sinks. */
    private static void lie(BakedBbModel m, float k, float high, float side) {
        move(m, "body", 0, -high * k, 0);
        for (String front : new String[] {"fl", "fr"}) {
            float o = front.endsWith("l") ? 1 : -1;
            move(m, "leg_" + front, .4f * o * k, -high * .86f * k, .8f * k);
            rx(m, "leg_" + front, 1.25f * k);
            rx(m, "shin_" + front, -2.45f * k);
            rx(m, "foot_" + front, 1.0f * k);
        }
        for (String back : new String[] {"bl", "br"}) {
            float o = back.endsWith("l") ? 1 : -1;
            move(m, "leg_" + back, .9f * o * k, -high * .86f * k, 0);
            rx(m, "leg_" + back, 1.35f * k);
            rx(m, "shin_" + back, -2.2f * k);
            rx(m, "foot_" + back, .85f * k);
        }
        rz(m, "body", side * k);
    }

    private static void boar(BakedBbModel m, State s, float t) {
        float eat = s.w[WildBeast.EAT], sit = s.w[WildBeast.SIT], sleep = s.w[WildBeast.SLEEP], warn = s.w[WildBeast.WARN], charge = s.w[WildBeast.CHARGE], down = Math.max(sit, sleep);
        four(m, s, .75f, 1.1f, down);
        lie(m, down, 5.0f, .10f * sleep);
        look(m, s, t, 1 - Math.max(Math.max(eat, sleep), Math.max(warn, charge)));
        // Nose in the earth: pushes, lifts, chews.
        float push = Mth.sin(t * 5.2f) * .10f + Mth.sin(t * 1.7f) * .10f;
        rx(m, "neck", -.62f * eat + push * eat - .45f * warn - .5f * charge - .35f * sleep);
        rx(m, "head", -.42f * eat + push * .8f * eat - .15f * warn - .2f * charge - .12f * sleep);
        ry(m, "head", Mth.sin(t * 1.1f) * .25f * eat);
        ry(m, "neck", .35f * sleep);
        rx(m, "body", -.05f * eat - .07f * warn);
        rx(m, "jaw", -.12f * eat * Math.max(0, Mth.sin(t * 9)) - .06f - .2f * charge);
        // One hoof scrapes.
        rx(m, "leg_fl", .5f * Mth.sin(s.age * .7f) * warn);
        rx(m, "shin_fl", -.8f * Math.max(0, Mth.cos(s.age * .7f)) * warn);
        ears(m, s, t, Math.max(warn, charge));
        s.tail.step(0, 40, 5, .05f);
        rz(m, "tail0", Mth.sin(t * 7) * .5f * s.flick.value(t) + Mth.sin(t * 2.1f) * .15f);
        rx(m, "tail0", 1.1f * Math.max(charge, s.run * s.run));
        breathe(m, "body", t, down > .5f ? 1.5f : 2.4f, .012f + .012f * sleep);
    }

    private static void tanuki(BakedBbModel m, State s, float t) {
        float eat = s.w[WildBeast.EAT], sit = s.w[WildBeast.SIT], sleep = s.w[WildBeast.SLEEP], play = s.w[WildBeast.PLAY], dead = s.w[WildBeast.DEAD], up = Math.max(sit, play);
        four(m, s, .85f, 1.2f, Math.max(Math.max(sleep, dead), up));
        lie(m, sleep, 3.3f, .12f);
        look(m, s, t, 1 - Math.max(Math.max(eat, sleep), dead));
        // Curled up with its nose under its tail.
        ry(m, "neck", .95f * sleep);
        ry(m, "head", .75f * sleep);
        rx(m, "head", -.35f * sleep);
        for (int i = 0; i < 3; i++) {
            ry(m, "tail" + i, -.62f * sleep + s.wander(t, 20 + i, 2.6f) * .16f * (1 - sleep) * (1 - dead));
            rx(m, "tail" + i, (i == 0 ? -.10f : .06f) + .10f * Mth.sin(t * 1.6f - i * .8f) * (1 - sleep) + .22f * s.run - .25f * up * (i == 0 ? 1 : .2f));
        }
        // Sitting up on its seat, front paws in the air; playing, they drum on the belly.
        rx(m, "root", 0);
        move(m, "body", 0, .3f * up, 1.6f * up);
        rx(m, "body", .95f * up);
        rx(m, "neck", -.45f * up);
        rx(m, "head", -.40f * up);
        for (int side = -1; side <= 1; side += 2) {
            String k = side > 0 ? "l" : "r";
            float drum = Math.max(0, Mth.sin(t * 6.283f + (side > 0 ? 0 : Mth.PI)));
            move(m, "leg_f" + k, 0, 5.2f * up, 2.2f * up);
            rx(m, "leg_f" + k, (1.15f - .1f * sit + .25f * drum * play) * up);
            rx(m, "shin_f" + k, (-.35f + (.9f * drum - .2f) * play) * up);
            rz(m, "leg_f" + k, -side * .25f * play);
            move(m, "leg_b" + k, .7f * side * up, -1.6f * up, -1.0f * up);
            rx(m, "leg_b" + k, 1.35f * up);
            rx(m, "shin_b" + k, -.35f * up);
            rx(m, "foot_b" + k, .4f * up);
        }
        rz(m, "head", Mth.sin(t * 3.14f) * .16f * play);
        // Dead, as far as anybody can tell: on its back, four paws up, one ear listening.
        if (dead > .01f) {
            rz(m, "root", Mth.PI * dead);
            move(m, "root", 0, 10.6f * dead, 0);
            for (String l : new String[] {"fl", "fr", "bl", "br"}) {
                rx(m, "leg_" + l, (l.startsWith("f") ? .35f : -.35f) * dead);
                rx(m, "shin_" + l, (l.startsWith("f") ? -.9f : .5f) * dead);
                rz(m, "leg_" + l, (l.endsWith("l") ? .3f : -.3f) * dead);
            }
            rx(m, "neck", .35f * dead);
            rx(m, "jaw", -.45f * dead);
        }
        rx(m, "neck", -.55f * eat);
        rx(m, "head", (-.35f + .12f * Mth.sin(t * 4.4f)) * eat);
        rx(m, "jaw", -.15f * eat * Math.max(0, Mth.sin(t * 8)));
        ears(m, s, t, .5f * s.run);
        breathe(m, "body", t, sleep > .5f ? 1.4f : 2.6f, (.014f + .014f * sleep) * (1 - .8f * dead));
    }

    private static void monkey(BakedBbModel m, State s, float t) {
        float eat = s.w[WildBeast.EAT], sit = s.w[WildBeast.SIT], sleep = s.w[WildBeast.SLEEP], groom = s.w[WildBeast.GROOM], play = s.w[WildBeast.PLAY], cling = s.w[WildBeast.CLING];
        // The model sits. Standing on all fours tips the trunk forward over the hands.
        float seat = Math.min(1, eat + sit + sleep + groom + play), stand = 1 - Math.max(seat, cling), k = Math.min(1, s.run * 5) * stand, a = Mth.lerp(s.run, .4f, 1) * .75f * k;
        BakedBbModel.Part fruit = m.part("fruit");
        if (fruit != null) {
            fruit.visible = eat > .3f || play > .3f;
        }
        move(m, "body", 0, 3.6f * stand + Math.abs(Mth.sin(s.phase)) * .5f * k, 2.2f * stand);
        rx(m, "body", -1.15f * stand);
        rx(m, "neck", .95f * stand);
        move(m, "neck", 0, -.4f * stand, .8f * stand);
        look(m, s, t, (1 - sleep) * (1 - groom) * (1 - eat * .5f));
        for (int side = -1; side <= 1; side += 2) {
            String e = side > 0 ? "_l" : "_r", b = side > 0 ? "_bl" : "_br";
            float p = s.phase + (side > 0 ? 0 : Mth.PI), sw = Mth.sin(p) * a, up = Math.max(0, Mth.cos(p)) * k;
            rx(m, "arm" + e, 1.15f * stand + sw + .35f * up);
            rx(m, "fore" + e, -.7f * up);
            float q = s.phase + (side > 0 ? Mth.PI : 0), sb = Mth.sin(q) * a, ub = Math.max(0, Mth.cos(q)) * k;
            move(m, "leg" + b, 0, 3.4f * stand, 3.2f * stand);
            rx(m, "leg" + b, .25f * stand + sb + .5f * ub);
            rx(m, "shin" + b, -.35f * stand - .8f * ub);
            rx(m, "foot" + b, .1f * stand - sb * .6f);
            BakedBbModel.Part leg = m.part("leg" + b), shin = m.part("shin" + b);
            if (leg != null && shin != null) {
                leg.scaleY *= 1 + .45f * stand;
            }
            // Seated: knees up and out, arms resting on them.
            rx(m, "leg" + b, 1.25f * seat);
            rx(m, "shin" + b, -1.35f * seat);
            rx(m, "foot" + b, .10f * seat);
            ry(m, "leg" + b, -side * .35f * seat);
            rx(m, "arm" + e, .42f * seat * (1 - eat) * (1 - groom));
            rx(m, "fore" + e, .30f * seat * (1 - eat) * (1 - groom));
            // Clinging to a trunk.
            rx(m, "arm" + e, 2.1f * cling + .35f * cling * Mth.sin(t * 5 + (side > 0 ? 0 : Mth.PI)) * s.swim);
            rx(m, "fore" + e, .35f * cling);
            rz(m, "arm" + e, side * .2f * cling);
            rx(m, "leg" + b, 1.3f * cling);
            rx(m, "shin" + b, -1.5f * cling);
            ry(m, "leg" + b, -side * .5f * cling);
            // Grooming: both hands busy in somebody's fur.
            float pick = Mth.sin(t * 6 + side * 1.4f) * .16f;
            rx(m, "arm" + e, (1.05f + pick * .4f) * groom);
            rx(m, "fore" + e, (.45f + pick) * groom);
            ry(m, "arm" + e, side * .22f * groom);
        }
        rx(m, "head", (-.35f + .06f * Mth.sin(t * 2.3f)) * groom);
        // Eating: the left hand brings the fruit up, bites, and down again.
        float bite = CreatureRig.smooth(.5f + .9f * Mth.sin(t * 1.9f)) * eat;
        rx(m, "arm_l", (.75f + .55f * bite) * eat);
        rx(m, "fore_l", (.55f + 1.15f * bite) * eat);
        ry(m, "arm_l", .35f * bite);
        rx(m, "arm_r", .45f * eat);
        rx(m, "fore_r", .25f * eat);
        rx(m, "jaw", -.35f * Math.max(0, Mth.sin(t * 9)) * eat * (1 - bite * .4f));
        // Playing: tosses the fruit and catches it.
        float toss = Math.max(0, Mth.sin(t * 3.4f)) * play;
        rx(m, "arm_l", (.9f + .5f * toss) * play);
        rx(m, "arm_r", (.9f + .4f * toss) * play);
        move(m, "fruit", -1.8f * play, 9 * toss * toss, -1.2f * play);
        rx(m, "head", .35f * toss);
        // Asleep: chin on the chest, arms round the knees.
        rx(m, "body", -.18f * sleep);
        rx(m, "neck", -.35f * sleep);
        rx(m, "head", -.40f * sleep);
        rx(m, "arm_l", .5f * sleep);
        rx(m, "arm_r", .5f * sleep);
        ears(m, s, t, 0);
        breathe(m, "body", t, sleep > .5f ? 1.5f : 2.5f, .013f + .012f * sleep);
    }

    private static void salamander(BakedBbModel m, State s, float t) {
        float sit = Math.max(s.w[WildBeast.SIT], s.w[WildBeast.SLEEP]), yawn = s.w[WildBeast.YAWN] * CreatureRig.envelope(s.age / 20f, 2.9f), bite = s.w[WildBeast.BITE], sleep = s.w[WildBeast.SLEEP];
        float walk = Math.min(1, s.run * 4), swim = s.swim, wave = Mth.sin(s.phase) * walk;
        // Belly on the ground; the whole animal bends from side to side, legs on opposite corners reaching.
        move(m, "body", 0, -1.6f - .8f * sit + Mth.sin(t * 1.3f) * .8f * swim, 0);
        ry(m, "body", wave * .13f);
        rz(m, "body", Mth.sin(s.phase + .8f) * .05f * walk + Mth.sin(t * .9f) * .06f * swim);
        ry(m, "neck", -wave * .2f);
        look(m, s, t, .7f * (1 - sleep));
        String[] legs = {"fl", "br", "fr", "bl"};
        for (int i = 0; i < 4; i++) {
            float p = s.phase + (i < 2 ? 0 : Mth.PI), side = legs[i].endsWith("l") ? 1 : -1, up = Math.max(0, Mth.cos(p)) * walk * (1 - swim);
            move(m, "leg_" + legs[i], 0, -.8f - .6f * sit, 0);
            ry(m, "leg_" + legs[i], side * -Mth.sin(p) * .5f * walk * (1 - swim) + side * -.95f * swim);
            rz(m, "leg_" + legs[i], side * (up * .4f + .12f + .10f * sit));
            rz(m, "shin_" + legs[i], -side * up * .3f);
        }
        for (int i = 0; i < 6; i++) {
            float k = .10f + .05f * i;
            ry(m, "tail" + i, Mth.sin(s.phase - .7f - i * .62f) * k * (1.2f * walk + .5f * swim) + Mth.sin(t * .8f - i * .5f) * .035f * (1 - walk) + .12f * sit * (i > 1 ? 1 : 0) * (s.seed % 2 == 0 ? 1 : -1));
            rx(m, "tail" + i, -.03f * (1 - swim) - .03f * sit);
        }
        rx(m, "head", .22f * yawn + .16f * bite);
        rx(m, "jaw", -.03f - .62f * yawn - .5f * bite * CreatureRig.envelope(s.age / 20f, .6f));
        breathe(m, "body", t, 1.1f, .014f);
    }

    private static final int SEGMENTS = 18;

    private static void centipede(BakedBbModel m, State s, float t) {
        float walk = Math.min(1, s.run * 4), rest = Math.max(s.w[WildBeast.SIT], s.w[WildBeast.SLEEP]), bite = s.w[WildBeast.BITE] * CreatureRig.envelope(s.age / 20f, .55f);
        for (int i = 0; i < SEGMENTS; i++) {
            for (int side = -1; side <= 1; side += 2) {
                String leg = "leg_" + (side > 0 ? "l" : "r") + i;
                // Legs move in waves that run up the body.
                float p = s.phase * 1.7f + i * .85f + (side > 0 ? 0 : 1.6f), idle = Mth.sin(t * 1.3f + i * .9f + side) * .05f;
                ry(m, leg, side * (Mth.sin(p) * .42f * walk + idle));
                rz(m, leg, side * (Math.max(0, Mth.cos(p)) * .34f * walk + idle * .5f));
            }
        }
        rx(m, "head", .1f - .3f * bite - s.lookPitch * .4f - .2f * rest);
        ry(m, "head", -s.lookYaw * .6f + .15f * s.wander(t, 70, 1.6f) * (1 - rest));
        move(m, "head", 0, 0, -2.6f * bite);
        for (int side = -1; side <= 1; side += 2) {
            String k = side > 0 ? "l" : "r";
            ry(m, "claw_" + k, side * (-.08f - .55f * (1 - bite) * Math.max(s.w[WildBeast.BITE], 0) + .14f * bite + .10f * Mth.sin(t * 2.2f)));
            rx(m, "feeler_" + k, .25f * Mth.sin(t * 2.3f + side) + .15f * Mth.sin(t * 5.1f + side * 2));
            ry(m, "feeler_" + k, side * .25f * Mth.sin(t * 1.7f + side));
        }
    }

    // ------------------------------------------------------------------ the centipede's way

    /** Remembers where the head has been. */
    static void trace(State s, net.minecraft.world.phys.Vec3 now, float yaw) {
        if (s.from == null || s.from.distanceToSqr(now) > 200 * 200) {
            s.from = now;
            s.trail.clear();
        }
        Vector3f at = now.subtract(s.from).toVector3f();
        s.at.set(at);
        if (!s.trail.isEmpty() && s.trail.get(0).distanceSquared(at) > 9) {
            s.trail.clear();
        }
        if (s.trail.isEmpty()) {
            float bx = Mth.sin(yaw), bz = -Mth.cos(yaw);
            for (int i = 0; i < 90; i++) {
                float w = .4f * Mth.sin(i * .14f);
                s.trail.add(new Vector3f(at.x + bx * i * .15f + w * bz, at.y, at.z + bz * i * .15f - w * bx));
            }
        } else if (s.trail.get(0).distanceSquared(at) > .012f) {
            s.trail.add(0, new Vector3f(at));
            if (s.trail.size() > 200) {
                s.trail.remove(s.trail.size() - 1);
            }
        }
    }

    private static Vector3f along(State s, float far) {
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

    /** Lays the segments along the way the head took. {@code unturn}: the world's directions in the model's. */
    static void lay(BakedBbModel m, State s, Matrix3f unturn, float size, float t) {
        float step = 8f / 16 * size;
        Vector3f[] at = new Vector3f[SEGMENTS + 1];
        for (int i = 0; i <= SEGMENTS; i++) {
            at[i] = along(s, i * step).sub(s.at);
            float side = Mth.sin(t * 3.2f * Math.max(.15f, s.run * 2) - i * .7f) * .06f * size * Math.min(1, i / 3f);
            at[i].add(side, 0, side * .6f);
        }
        Matrix3f was = new Matrix3f();
        for (int i = 0; i < SEGMENTS; i++) {
            Vector3f way = unturn.transform(new Vector3f(at[i + 1]).sub(at[i]));
            if (way.lengthSquared() < 1e-6f) {
                way.set(0, 0, 1);
            }
            way.normalize();
            Matrix3f now = new Matrix3f().rotationYXZ((float) Mth.atan2(way.x, way.z), (float) -Math.asin(Mth.clamp(way.y, -1, 1)), 0);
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
}
