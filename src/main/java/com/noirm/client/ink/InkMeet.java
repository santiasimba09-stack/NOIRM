package com.noirm.client.ink;

import com.noirm.vfx.ink.Ink;
import com.noirm.vfx.ink.InkLook;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import static com.noirm.client.ink.InkKinds.INK;
import static com.noirm.client.ink.InkKinds.ease;
import static com.noirm.client.ink.InkKinds.hash;
import static com.noirm.client.ink.InkKinds.smooth;
import static com.noirm.client.ink.InkPass.*;

/** What is drawn where one jutsu meets another, a guard or a wall (jutsu/JutsuMeeting; docs/WAVE_CHAKRA_LOOKS.md). */
final class InkMeet {
    private static final InkTones WHITE = new InkTones(0xFFFFFF, 0xFFFFFF, 0xFFFFFF, 0xF2F6FF, 0xCAD6EA), BLACK = new InkTones(0x18161C, 0x0A090C, 0x000000, 0x000000, 0xFFFFFF);
    private static final Vec3 UP = new Vec3(0, 1, 0);

    private InkMeet() {}

    static void draw(InkWorld.Fx fx, InkTones t, int stuff, Vec3 at, Vec3 to, float age, float end, Minecraft mc) {
        Ink a = fx.ask;
        float seed = a.seed * 0.37f % 97f, life = Math.max(1, a.life);
        float broken = fx.kept ? Mth.clamp(end / InkKinds.ending(fx), 0, 1) : smooth(life * 0.6f, life, age);
        switch (a.kind) {
            case CLASH -> seam(t, other(a), stuff == LIGHTNING, InkLooks.stuff(theirs(a)) == LIGHTNING, at, to.subtract(at), a.size * ease(age / 5f), age, broken, seed);
            case NECK -> neck(t, stuff, at, to, a.size, a.wide, a.power > 0, age, broken, seed);
            case SPLIT -> split(t, stuff, at, to.subtract(at), a.size, a.wide, age, life, seed);
            case ECLIPSE -> eclipse(at, a.size, age, broken, seed);
            default -> { }
        }
    }

    private static InkLook theirs(Ink a) {
        InkLook[] looks = InkLook.values();
        return looks[Mth.clamp(Math.round(a.power), 0, looks.length - 1)];
    }

    private static InkTones other(Ink a) {
        return InkLooks.tones(theirs(a));
    }

    /** The bright line between two that push: a ragged sheet of white seen from its edge, with both colours torn out sideways. */
    private static void seam(InkTones one, InkTones two, boolean sparksOne, boolean sparksTwo, Vec3 at, Vec3 way, float r, float age, float broken, float seed) {
        if (r < 0.05f) {
            return;
        }
        int step = (int) (age / 2);
        Vec3 dir = way.normalize();
        float throb = 1 + 0.16f * Mth.sin(age * 1.9f) + 0.1f * (hash(seed + step) - 0.5f);
        body(InkShapes.BIG_BALL, LUMP, PLAIN, WHITE).at(at).facing(way).size(r * throb, r * throb, r * 0.13f).p(0.16f, 3.2f, 9, 0).life(1, broken).seed(seed);
        for (int side = 0; side < 2; side++) {
            InkTones t = side == 0 ? one : two;
            Vec3 by = at.add(dir.scale((side == 0 ? -1 : 1) * r * 0.16));
            body(InkShapes.RING, LUMP, PLAIN, new InkTones(0xFFFFFF, t.core(), t.light(), t.mid(), t.ink())).at(by).facing(way).turn(Mth.HALF_PI, 0, 0).size(r * 1.08f * throb).p(0.1f, 4, 7, 0).life(1, Math.max(0.25f, broken)).ink(INK).seed(seed + side * 7).bothSides();
            body(InkShapes.MANY_LINES, LINES, STROKE, t).at(by).facing(way).turn(Mth.HALF_PI, 0, 0).size(1, 0.16f, 1).p(r * 2.1f, r * 0.9f, 0.02f + r * 0.035f, 0).q(1, 0, 0, 0).life(age / 8f + side * 0.5f, 0).ink(0.012f).seed(seed + side * 13);
        }
        body(InkShapes.MANY_LINES, LINES, STROKE, WHITE).at(at).facing(way).turn(Mth.HALF_PI, 0, 0).size(1, 0.05f, 1).p(r * 2.7f, r * 0.5f, 0.015f + r * 0.02f, 0).q(1, 0, 0, 0).life(age / 6f, 0).seed(seed + 29);
        Vec3 x = dir.cross(UP), side = x.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : x.normalize(), up = side.cross(dir);
        for (int i = 0; i < 4; i++) { // it cannot hold: now and then a bolt whips out of the line
            if (!(i % 2 == 0 ? sparksOne : sparksTwo)) {
                continue;
            }
            float k = seed + i * 11.3f + (int) (age / 3 + i * 0.33f) * 5.7f, g = hash(k) * Mth.TWO_PI, far = r * (1.5f + 1.6f * hash(k + 1));
            InkKinds.bolt(i % 2 == 0 ? one : two, at, at.add(side.scale(Mth.cos(g) * far)).add(up.scale(Mth.sin(g) * far)).add(dir.scale((hash(k + 2) - 0.5) * r)), 0.03f + r * 0.03f, r * 0.4f, age % 3, 4, k, 1);
        }
    }

    /** A beast that leans with all its weight against what holds it: its neck bent in a great bow behind it. */
    private static void neck(InkTones t, int stuff, Vec3 at, Vec3 to, float s, float high, boolean shark, float age, float broken, float seed) {
        boolean crackles = stuff == LIGHTNING;
        int what = crackles ? CHAKRA : stuff;
        Vec3 way = to.subtract(at), flat = InkKinds.flat(way), side = flat.cross(UP);
        double len = Math.max(1, way.length());
        float out = ease(age / 6f);
        Body b = body(InkShapes.TUBE, SPINE, what, t);
        Vec3[] p = new Vec3[12];
        for (int i = 0; i < 12; i++) {
            float k = i / 11f, bow = Mth.sin(k * Mth.PI);
            double wind = Math.sin(k * 7.5 - age * 0.5 + seed) * s * 0.75 * bow, rise = bow * (high + s * 1.1) * (0.85 + 0.15 * Math.sin(age * 0.37 + seed));
            p[i] = at.add(way.scale(k * out)).add(side.scale(wind)).add(0, rise + Math.sin(k * 6 - age * 0.6) * s * 0.3 * bow, 0);
            b.spine(i, p[i].x, p[i].y, p[i].z, s * (shark ? 0.25f + 0.6f * Mth.sin((0.12f + k * 0.62f) * Mth.PI) : 0.62f * (0.3f + 0.7f * (float) Math.pow(k, 0.45))));
        }
        b.size(1, 1, (float) len).p(0, 1, what == STONE ? 0.12f : 0.1f, what == STONE ? 0 : 5).life(1, broken).ink(INK * 1.3f).seed(seed);
        if (!shark) {
            Body f = body(InkShapes.FINS, SPINE, what, t);
            System.arraycopy(b.spine, 0, f.spine, 0, 48);
            f.hasSpine = true;
            f.far = b.far;
            f.size(1, 1, b.size[2]).p(0, 1, 0, 0).life(1, broken).ink(INK).seed(seed + 3).bothSides();
        }
        Vec3 shove = way.normalize().scale(Mth.sin(age * 1.7f) * s * 0.12), nose = p[11].add(shove).add(0, Mth.sin(age * 2.3f) * s * 0.05, 0), dir = nose.subtract(p[9]).normalize().lerp(way.normalize(), 0.5).normalize();
        float open = 0.75f + 0.25f * Mth.sin(age * 0.9f);
        if (shark) {
            InkHeads.shark(q -> q.at(nose).facing(dir), what, t, InkLooks.BONE, InkLooks.RED_EYES, s, open, INK, broken, seed);
        } else {
            InkHeads.dragon(q -> q.at(nose).facing(dir), what, t, InkLooks.BONE, what == FIRE || what == LAVA ? InkLooks.BONE : InkLooks.EYES, s * 1.3f, open, what == STONE ? 0 : what, INK, broken, seed);
            InkKinds.whiskers(t, what, nose, dir, s * 1.3f, age, broken, seed);
        }
        if (crackles) {
            int step = (int) (age / 2);
            for (int i = 0; i < 7; i++) {
                float k = seed + step * 9.1f + i * 3.7f;
                Vec3 d = new Vec3(hash(k + 1) - 0.5, hash(k + 2) - 0.5, hash(k + 3) - 0.5).normalize().scale(s * (1.2 + 1.8 * hash(k + 4)));
                body(InkShapes.BOLT, BOLT, LIGHTNING, t).at(p[Math.min(11, 2 + (int) (hash(k) * 10))]).p(0.03f + s * 0.035f, s * 0.6f, 0.4f, 0).q((float) d.x, (float) d.y, (float) d.z, 1).ink(0.03f).seed(k);
            }
        }
    }

    /** It opens round what stands in its way and closes again behind it: {@code r} how wide that is, {@code thick} how much comes. */
    private static void split(InkTones t, int stuff, Vec3 at, Vec3 way, float r, float thick, float age, float life, float seed) {
        Vec3 dir = way.normalize(), x = dir.cross(UP), side = x.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : x.normalize(), up = side.cross(dir);
        int arms = 5;
        float head = ease(age / (life * 0.45f)), tail = smooth(life * 0.35f, life, age);
        for (int j = 0; j < arms; j++) {
            float g = Mth.PI * (j / (arms - 1f)) * 1.1f - 0.05f * Mth.PI; // left, over the head, right
            Vec3 off = side.scale(Mth.cos(g)).add(up.scale(Mth.sin(g) * 0.95));
            float wide = r * (1 + 0.22f * hash(seed + j)), reach = r * (3.2f + 1.3f * hash(seed + j + 3)), fat = thick * (0.75f + 0.5f * hash(seed + j + 9));
            if (stuff == LIGHTNING) {
                Vec3 from = at;
                for (int i = 1; i <= 4; i++) {
                    Vec3 q = bent(at, dir, off, i / 4f * head, wide, reach);
                    InkKinds.bolt(t, from, q, fat * 0.16f, r * 0.25f, age % 3, 4, seed + j * 5 + i + (int) (age / 3) * 2, 0);
                    from = q;
                }
                continue;
            }
            Body b = body(InkShapes.TUBE, SPINE, stuff == STONE ? MUD : stuff == SMOKE ? WIND : stuff, t);
            for (int i = 0; i < 12; i++) {
                float k = i / 11f, u = tail + (head - tail) * k;
                Vec3 q = bent(at, dir, off, u, wide, reach).add(0, Mth.sin(k * 6 - age * 0.8f + j) * fat * 0.16, 0);
                b.spine(i, q.x, q.y, q.z, fat * (0.25f + 0.75f * Mth.sin(Mth.clamp(k * 0.85f + 0.12f, 0, 1) * Mth.PI)));
            }
            b.size(1, 1, reach).p(0, 1, 0.24f, 8).life(1, tail * 0.8f).ink(INK).seed(seed + j * 4);
        }
        body(InkShapes.MANY_LINES, LINES, STROKE, t).at(at).facing(way).turn(Mth.HALF_PI, 0, 0).size(1, 0.3f, 1).p(r * 1.9f, r * 0.7f, 0.02f + r * 0.02f, 0).q(1, 1, 0, 0).life(age / 10f, 0).ink(0.012f).seed(seed);
    }

    private static Vec3 bent(Vec3 at, Vec3 dir, Vec3 off, float u, float wide, float reach) {
        float open = Mth.sin(Math.min(1, u * 2.2f) * Mth.HALF_PI) * (1 - 0.45f * smooth(0.45f, 1, u));
        return at.add(dir.scale(reach * u - wide * 0.25 * (1 - u))).add(off.scale(wide * open));
    }

    /** Two spheres ground into one: a great ball, half of it black and half white, that swallows every sound. */
    private static void eclipse(Vec3 at, float r, float age, float broken, float seed) {
        float beat = 1 + 0.035f * Mth.sin(age * 1.1f) + 0.02f * (hash(seed + (int) (age / 2)) - 0.5f);
        r *= beat;
        if (r < 0.03f) {
            return;
        }
        body(InkShapes.BIG_BALL, LUMP, PLAIN, BLACK).at(at).size(r).p(0.03f, 2.2f, 6, 0).life(1, broken).ink(0.05f + r * 0.03f).seed(seed);
        for (int j = 0; j < 7; j++) { // white strands wound over the black, half of them the other way
            float tilt = j * 0.53f + 0.3f, spin = age * (0.5f + 0.07f * j) * (j % 2 == 0 ? 1 : -1), long_ = 2.2f + 1.6f * hash(seed + j);
            Vec3 x = new Vec3(Mth.cos(j * 1.7f), 0, Mth.sin(j * 1.7f)), y = x.cross(UP).scale(Mth.sin(tilt)).add(0, Mth.cos(tilt), 0).normalize();
            Body b = body(InkShapes.TUBE, SPINE, PLAIN, WHITE);
            for (int i = 0; i < 12; i++) {
                float k = i / 11f, g = spin + k * long_;
                Vec3 p = at.add(x.scale(Mth.cos(g) * r * 1.01)).add(y.scale(Mth.sin(g) * r * 1.01));
                b.spine(i, p.x, p.y, p.z, r * (0.05f + 0.1f * hash(seed + j * 3)) * Mth.sin((k * 0.94f + 0.03f) * Mth.PI));
            }
            b.size(1, 1, r * long_).p(0, 1, 0, 0).life(1, broken).seed(seed + j);
        }
        for (int i = 0; i < 2; i++) {
            body(InkShapes.RING, LUMP, PLAIN, i == 0 ? WHITE : BLACK).at(at).turn(0.5f + i * 0.9f + age * 0.02f, 0, 0.3f - i * 0.7f).turn(0, age * 0.2f, 0).size(r * (1.35f + 0.22f * i)).p(0.05f, 3, 5, 0).life(1, Math.max(0.3f, broken)).ink(0.02f).seed(seed + 50 + i).bothSides();
        }
        body(InkShapes.MANY_LINES, LINES, STROKE, BLACK).at(at).p(r * 3.4f, r * 1.1f, 0.02f + r * 0.03f, 0).q(4, 0, 0, 0).life(age / 13f, 0).ink(0.014f).seed(seed + 70);
        int step = (int) (age / 2);
        for (int i = 0; i < 5; i++) {
            float k = seed + step * 7.7f + i * 3.1f;
            Vec3 d = new Vec3(hash(k) - 0.5, hash(k + 1) - 0.5, hash(k + 2) - 0.5).normalize();
            body(InkShapes.BOLT, BOLT, LIGHTNING, i % 2 == 0 ? BLACK : WHITE).at(at.add(d.scale(r * 0.95))).p(0.02f + r * 0.02f, r * 0.4f, 0.4f, 0).q((float) (d.x * r * 1.6), (float) (d.y * r * 1.6), (float) (d.z * r * 1.6), 1).ink(0.03f).seed(k);
        }
    }
}
