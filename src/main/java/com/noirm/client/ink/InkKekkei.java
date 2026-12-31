package com.noirm.client.ink;

import com.noirm.vfx.ink.Ink;
import com.noirm.vfx.ink.InkLook;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

import static com.noirm.client.ink.InkKinds.INK;
import static com.noirm.client.ink.InkKinds.ball;
import static com.noirm.client.ink.InkKinds.cloud;
import static com.noirm.client.ink.InkKinds.dust;
import static com.noirm.client.ink.InkKinds.ease;
import static com.noirm.client.ink.InkKinds.flat;
import static com.noirm.client.ink.InkKinds.hash;
import static com.noirm.client.ink.InkKinds.smooth;
import static com.noirm.client.ink.InkPass.*;

/** How the shapes of the combined natures are drawn (docs/WAVE_CHAKRA_LOOKS.md): ice, clay, suns, dust, iron sand and above all wood. */
public final class InkKekkei {
    private static final InkTones STORM = new InkTones(0x8492B8, 0x56607E, 0x343A50, 0x1C202E, 0x06070C);
    /** Trees that flower. */
    static final InkTones BLOSSOM = new InkTones(0xFFE9F2, 0xF9A8CC, 0xE2689F, 0xA8386F, 0x4A1030);
    private static final Vec3 UP = new Vec3(0, 1, 0);

    private InkKekkei() {}

    static void draw(InkWorld.Fx fx, InkTones t, int stuff, Vec3 at, Vec3 to, float age, float end, Minecraft mc) {
        Ink a = fx.ask;
        float s = a.size, w = a.wide, seed = a.seed * 0.37f % 97f, life = Math.max(1, a.life), u = Mth.clamp(age / life, 0, 1);
        float over = InkKinds.ending(fx), broken = fx.kept ? Mth.clamp(end / over, 0, 1) : smooth(life - Math.min(10, life * 0.3f), life, age);
        switch (a.kind) {
            case SPEAR -> spear(t, stuff, at, to.subtract(at), s, w, age, broken, seed);
            case ENCASE -> encase(t, stuff, at, s, w, age, broken, seed);
            case COIL -> coil(t, stuff, at, s, w, a.power, a.look == InkLook.HAIR, age, broken, seed);
            case SUN -> sun(t, at, s * ease(age / 5f), age, broken, seed);
            case THUNDERHEAD -> thunderhead(a.look == InkLook.STORM ? STORM : t, at, s * ease(age / 10f + 0.2f), broken, seed, age, a.look == InkLook.STORM);
            case RAY -> ray(t, at, to, s, w, a.power, age, life, seed);
            case MASS -> {
                if (a.look == InkLook.BUGS || a.look == InkLook.BEES) {
                    InkSpirit.swarm(t, at, s, w, age, broken, seed);
                } else {
                    mass(t, stuff, at, s, w, age, broken, seed);
                }
            }
            case EFFIGY -> effigy(t, at, to.subtract(at), s, a.power, age, broken, seed);
            case SPIDER -> spider(t, at, to.subtract(at), s, age, broken, seed);
            case ROOT -> root(InkLooks.tones(a.look), stuff, at, to, s, w, a.power, a.edge != 0, age, broken, seed);
            case RIBS -> ribs(t, stuff, at, s, w, age, broken, seed);
            case STAKES -> stakes(t, stuff, at, to, s, w, age, broken, seed);
            case HAND -> hand(t, stuff, at, to.subtract(at), s, w, a.power, broken, seed);
            case WHALE -> whale(a, t, stuff, at, to, s, age, life, seed);
            case CHAIN -> chain(t, at, to, s, w, age, broken, seed);
            case UNMAKE -> unmake(t, at, mc.level.getEntity(a.on), age, life, seed);
            case FRAME -> frame(t, at, s, a.power > 0, age, broken, seed);
            default -> { }
        }
    }

    private static Vec3 across2(Vec3 a, Vec3 b) {
        Vec3 side = a.cross(b);
        return side.lengthSqr() < 1e-6 ? across(b) : side.normalize();
    }

    private static Vec3 across(Vec3 way) {
        Vec3 side = way.cross(UP);
        return side.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : side.normalize();
    }

    // ------------------------------------------------------------------ ice

    /** One long crystal, younger ones grown along its shaft, a collar of barbs, a blunt end. */
    static void spear(InkTones t, int stuff, Vec3 at, Vec3 way, float s, float thick, float age, float broken, float seed) {
        float turn = age * 0.07f, g = s * 0.4f * thick;
        shaft(t, stuff, at, way, turn, 0, -s * 0.36f, 0, 0, g, s * 0.62f, broken, seed, INK);
        shaft(t, stuff, at, way, turn + 0.5f, 0, -s * 0.2f, 0, 0, g * 0.66f, s * 0.7f, broken, seed + 1, INK);
        shaft(t, stuff, at, way, turn + 0.2f, 0, 0, 0, 0, g * 0.36f, s * 0.66f, broken, seed + 2, INK * 0.8f);
        shaft(t, stuff, at, way, turn + 0.4f, 0, -s * 0.3f, 0, Mth.PI, g * 0.72f, s * 0.36f, broken, seed + 1, INK);
        for (int i = 0; i < 3; i++) {
            shaft(t, stuff, at, way, turn + i * 2.1f, g * 0.15f, -s * (0.34f - 0.06f * i), -0.05f, 0, g * 0.5f, s * (0.56f - 0.1f * i), broken, seed + 2 + i, 0.03f);
        }
        for (int i = 0; i < 6; i++) {
            shaft(t, stuff, at, way, turn + i * 1.047f, g * 0.13f, -s * (0.24f + 0.07f * (i % 2)), 2.55f, 0, g * 0.55f, s * (i % 2 == 0 ? 0.27f : 0.18f), broken, seed + 6 + i, 0.03f);
        }
        body(InkShapes.LINES, LINES, STROKE, t).at(at).facing(way).turn(Mth.HALF_PI, 0, 0).p(s * 0.24f, 1, 0.012f + s * 0.004f, 1.2f).q(3, 0, 0, 0).life(age / 22f, 0).seed(seed);
        if (stuff == ICE && broken <= 0) { // the cold falling off it
            cloud(InkLooks.STEAM, at.add(0, -s * 0.1, 0), s * 0.32f, 0.2f + (age / 30f) % 0.75f, 2, -s * 0.18f, 0, 0.8f, seed + (int) (age / 22.5f));
        }
    }

    private static void shaft(InkTones t, int stuff, Vec3 at, Vec3 way, float round, float out, float along, float lean, float flip, float thick, float long_, float broken, float seed, float line) {
        Body b = body(InkShapes.ONE_CRYSTAL, LUMP, stuff, t).at(at).facing(way).turn(Mth.HALF_PI, 0, 0);
        b.place.rotateY(round).translate(out, along, 0).rotateZ(lean);
        if (flip != 0) {
            b.place.rotateX(flip);
        }
        b.size(thick, long_, thick).life(1, broken).ink(line).seed(seed);
    }

    /** Shut in. Ice: a great clear crystal with the prey inside and dull ones crowding round its foot. Anything else: wet lumps set up to the neck. */
    private static void encase(InkTones t, int stuff, Vec3 at, float r, float h, float age, float broken, float seed) {
        if (stuff == ICE) {
            float up = ease(age / 16f);
            Body b = body(InkShapes.ONE_CRYSTAL, LUMP, ICE, t).at(at.x, at.y - 0.1, at.z).turn(0, seed, 0);
            b.size(r * 6.4f * (0.5f + 0.5f * up), h * 1.75f * up, r * 6.4f * (0.5f + 0.5f * up)).solid(0.52f).life(1, broken).ink(INK).seed(seed);
            for (int i = 0; i < 9; i++) {
                float g = i * 0.6981f + hash(seed + i) * 0.4f, high = h * (i % 3 == 0 ? 1.0f : 0.45f + 0.35f * hash(seed + i * 3)) * ease((age - i * 0.9f) / 9f), out = r * (1.2f + 0.35f * hash(seed + i * 5));
                Body c = body(InkShapes.ONE_CRYSTAL, LUMP, ICE, t).at(at.x + Mth.cos(g) * out, at.y - 0.12, at.z + Mth.sin(g) * out).turn(0, -g, -(0.2f + 0.4f * hash(seed + i * 7)));
                c.size(r * 2.5f, high, r * 2.5f).life(1, broken).ink(INK * 0.8f).seed(seed + i);
            }
            body(InkShapes.DOME, LUMP, ICE, t).at(at).size(r * 2.6f * up, 0.09f, r * 2.6f * up).p(0.16f, 3, 0, 0).life(1, broken).ink(0.03f).seed(seed);
            if (age < 40) {
                cloud(InkLooks.STEAM, at, r * 2.3f, age / 40f, 1, 0.3f, 0, 0.8f, seed);
            }
            if (broken > 0) {
                body(InkShapes.SLIVERS, PIECES, ICE, t).at(at.add(0, h * 0.5, 0)).size(r * 2.6f, h * 0.8f, r * 2.6f).p(0.16f + r * 0.1f, 2, h * 0.6f, 0.1f).q(0, 1.5f, 0, 1).life(broken, 0).ink(0.025f).seed(seed);
            }
            return;
        }
        int n = 4;
        for (int i = 0; i < n; i++) {
            float up = ease((age - i * 2.5f) / 6f);
            if (up > 0) {
                float y = h * (0.1f + 0.2f * i) * up, thick = r * (1.55f - 0.17f * i);
                body(InkShapes.BIG_BALL, LUMP, stuff == PLAIN ? MUD : stuff, t).at(at.x, at.y + y, at.z).turn(0, seed + i * 1.7f, 0).size(thick * up, h * 0.19f, thick * up).p(0.22f, 1.7f, age < 26 ? 1.4f : 0, 0).life(1, broken).ink(INK).seed(seed + i * 3);
            }
        }
        body(InkShapes.DOME, LUMP, stuff == PLAIN ? MUD : stuff, t).at(at).size(r * 2.4f * ease(age / 7f), 0.16f, r * 2.4f * ease(age / 7f)).p(0.2f, 2.4f, 0, 0).life(1, broken).ink(0.04f).seed(seed);
    }

    /** A horned whale of ice thrown up out of the ground, falling on its prey. */
    private static void whale(Ink a, InkTones t, int stuff, Vec3 at, Vec3 to, float s, float age, float life, float seed) {
        InkKinds.flyingBeast(a, t, stuff, at, to, s, age, life, seed, true);
        float head = Math.min(1, com.noirm.vfx.ink.InkPaths.head(age, life)), broken = smooth(life * 0.7f, life, age);
        Vec3 nose = com.noirm.vfx.ink.InkPaths.beast(at, to, head, age, seed, s, true), before = com.noirm.vfx.ink.InkPaths.beast(at, to, Math.max(0, head - 0.05f), age, seed, s, true);
        Vec3 way = nose.subtract(before);
        if (way.lengthSqr() > 1e-6) {
            Body horn = body(InkShapes.ONE_CRYSTAL, LUMP, stuff, t).at(nose.add(way.normalize().scale(s * 1.2))).facing(way).turn(Mth.HALF_PI, 0, 0);
            horn.place.translate(0, s * 0.2f, 0).rotateY(age * 0.1f);
            horn.size(s * 1.1f, s * 3.4f, s * 1.1f).life(1, broken).ink(INK).seed(seed);
        }
    }

    // ------------------------------------------------------------------ what grips

    /** Ropes climbing round a body, pulling tight at the end; wood puts out twigs and leaves. */
    private static void coil(InkTones t, int stuff, Vec3 at, float r, float h, float thick, boolean hair, float age, float broken, float seed) {
        int n = stuff == METAL ? 2 : hair ? 4 : 3;
        float up = ease(age / 10f), turns = 1.75f;
        for (int j = 0; j < n; j++) {
            float from = seed + j * Mth.TWO_PI / n, way = j == 2 ? -1 : 1;
            Body b = body(stuff == METAL ? InkShapes.LINKS : InkShapes.TUBE, SPINE, stuff, t);
            for (int i = 0; i < 12; i++) {
                float k = i / 11f, g = from + way * k * turns * Mth.TWO_PI, tight = 1 + 0.9f * (1 - Math.min(1, k * 5)) - 0.12f * k + 0.05f * Mth.sin(age * 0.5f + k * 6 + j);
                b.spine(i, at.x + Mth.cos(g) * r * tight, at.y - 0.15 + k * h * (0.7f + 0.14f * j) + (j - 1) * h * 0.1 + 0.06 * Mth.sin(k * 9 + j * 2), at.z + Mth.sin(g) * r * tight, thick * (1.25f - 0.75f * k));
            }
            b.size(1, 1, h * 3).p(0, up, stuff == METAL ? 0 : 0.14f, stuff == SAND ? 5 : 0).life(1, broken).ink(INK * 0.8f).seed(seed + j);
            if (hair) { // it stands on end: needles all along it
                for (int i = 0; i < 12; i++) {
                    float k = 0.08f + 0.075f * i, g = from + way * k * turns * Mth.TWO_PI, tight = 1 + 0.05f * Mth.sin(age * 0.5f + k * 6 + j);
                    Vec3 out = new Vec3(Mth.cos(g), 0.35 + 0.5 * hash(seed + i), Mth.sin(g)), p = at.add(Mth.cos(g) * r * tight, k * h * (0.7f + 0.14f * j) + (j - 1) * h * 0.1, Mth.sin(g) * r * tight);
                    body(InkShapes.ONE_CRYSTAL, LUMP, stuff, t).at(p).facing(out).turn(Mth.HALF_PI, 0, 0).size(thick * 0.5f, thick * (3.2f + 2 * hash(seed + i * 3)) * up, thick * 0.5f).life(1, broken).ink(INK * 0.4f).seed(seed + i);
                }
            } else if (stuff == WOOD && up > 0.7f) {
                for (int i = 0; i < 2; i++) {
                    float k = 0.42f + 0.33f * i + 0.08f * j, g = from + way * k * turns * Mth.TWO_PI, grown = ease((age - 9 - i * 3 - j) / 6f);
                    Vec3 p = at.add(Mth.cos(g) * r, k * h * 0.85, Mth.sin(g) * r);
                    twig(t, p, new Vec3(Mth.cos(g), 0.7, Mth.sin(g)), thick * 4.2f * grown, thick * 0.4f, broken, seed + i * 5 + j);
                }
            }
        }
        if (age < 16) {
            dust(at, r * 1.8f, age, 16, seed, 0.6f);
        }
    }

    private static void twig(InkTones t, Vec3 from, Vec3 way, float long_, float thick, float broken, float seed) {
        if (long_ < 0.05f) {
            return;
        }
        Vec3 d = way.normalize().scale(long_), side = across(way).scale(long_ * 0.16 * (hash(seed) - 0.5) * 2);
        Body b = body(InkShapes.TUBE, SPINE, WOOD, t);
        for (int i = 0; i < 12; i++) {
            float k = i / 11f;
            Vec3 p = from.add(d.scale(k)).add(side.scale(Math.sin(k * 3))).add(0, long_ * 0.12 * k * k, 0);
            b.spine(i, p.x, p.y, p.z, thick * (1 - 0.8f * k));
        }
        b.size(1, 1, long_).p(0, 1, 0.1f, 0).life(1, broken).ink(INK * 0.6f).seed(seed);
        leaves(InkLooks.tones(InkLook.LEAVES), from.add(d).add(0, long_ * 0.1, 0), long_ * 0.34f, broken, seed);
    }

    /** A drawn tuft of leaves. */
    static void leaves(InkTones g, Vec3 at, float r, float broken, float seed) {
        if (r < 0.03f) {
            return;
        }
        for (int i = 0; i < (r > 0.7f ? 3 : 2); i++) {
            float a = seed + i * 2.2f;
            body(r > 0.6f ? InkShapes.BIG_BALL : InkShapes.BALL, LUMP, SMOKE, g).at(at.x + Mth.cos(a) * r * 0.55, at.y + (i == 1 ? 0.35 : 0) * r, at.z + Mth.sin(a) * r * 0.55).turn(0, a, 0).size(r * (1 - 0.17f * i), r * 0.62f, r * (1 - 0.17f * i))
                    .p(0.42f, 2.6f, 0.25f, 0).life(1, broken).ink(INK * 0.7f).seed(seed + i * 3);
        }
    }

    /** A chain, link by link. */
    static void chain(InkTones t, Vec3 at, Vec3 to, float s, float hang, float age, float broken, float seed) {
        Vec3 way = to.subtract(at), side = across(way);
        Vec3 lift = side.cross(way.normalize());
        float len = (float) way.length();
        int parts = Mth.clamp(Math.round(len / (s * 30)), 1, 4); // a mesh holds twenty-two links
        for (int j = 0; j < parts; j++) {
            Body b = body(InkShapes.LINKS, SPINE, METAL, t);
            for (int i = 0; i < 12; i++) {
                float k = (j + i / 11f) / parts;
                double sway = Math.sin(k * 7 - age * 0.45 + seed) * s * 1.6 * Math.sin(k * Math.PI), up = Math.sin(k * Math.PI) * hang;
                Vec3 p = at.add(way.scale(k)).add(lift.scale(up)).add(side.scale(sway));
                b.spine(i, p.x, p.y, p.z, s);
            }
            float out = ease(age / 6f) * parts - j;
            if (out > 0) {
                b.size(1, 1, len / parts).p(0, Math.min(1, out), 0, 0).life(1, broken).ink(0.03f).seed(seed + j);
            }
        }
    }

    // ------------------------------------------------------------------ light

    /** White hot, its outside boiling, a crown of tongues turning round it. */
    static void sun(InkTones t, Vec3 at, float r, float age, float broken, float seed) {
        if (r < 0.02f) {
            return;
        }
        body(r > 0.5f ? InkShapes.BIG_BALL : InkShapes.BALL, LUMP, PLAIN, new InkTones(t.core(), t.core(), t.light(), t.mid(), t.dark())).at(at).size(r).p(0.07f, 2.8f, 5, 0).life(1, broken).ink(INK).seed(seed);
        body(InkShapes.BIG_BALL, LUMP, FIRE, t).at(at).turn(age * 0.09f, age * 0.13f, 0).size(r * 1.12f).p(0.16f, 2.4f, 5, 0).life(1, Math.max(broken, 0.46f)).ink(r > 0.3f ? 0.04f : 0.02f).seed(seed + 2);
        for (int i = 0; i < 2; i++) { // the crown
            Body b = body(InkShapes.FLAME_RING, FLAMES, FIRE, t).at(at).turn(0.5f + i * 1.5f + 0.2f * Mth.sin(age * 0.1f), age * 0.12f + i * 2, i * 0.9f);
            b.size(r * 0.86f, 1, r * 0.86f).p(r * 0.42f, 2.2f, 0.4f, 2.2f).q(0, 0.9f, 0, 0).life(1, broken).ink(r > 0.4f ? 0.03f : 0).seed(seed + i * 5);
        }
        body(InkShapes.LINES, LINES, STROKE, t).at(at).p(r * 2.1f, r * 0.9f, r * 0.05f + 0.01f, 0).q(1, 0, 0, 0).life((age / 13f) % 1, 0).seed(seed + (int) (age / 13));
    }

    /** A cloud that stays: dark billows, its belly lit from inside now and then. */
    static void thunderhead(InkTones t, Vec3 at, float r, float gone, float seed, float age, boolean crackles) {
        int step = (int) (age / 3);
        boolean flash = crackles && hash(seed + step * 3.7f) > 0.72f;
        InkTones lit = flash ? new InkTones(0xFFFFFF, 0xBFD6FF, 0x6B82C4, 0x2E3A70, t.ink()) : t;
        for (int i = 0; i < 3; i++) {
            float g = seed + i * 2.09f + age * 0.006f;
            Vec3 p = i == 0 ? at : at.add(Mth.cos(g) * r * 0.55, -r * 0.08, Mth.sin(g) * r * 0.55);
            cloud(i == step % 3 ? lit : t, p, r * (i == 0 ? 0.85f : 0.62f), 0.3f + 0.05f * Mth.sin(age * 0.05f + i) + gone * 0.65f, 0, r * 0.12f, 0, 1.05f, seed + i * 7);
        }
        if (crackles && gone <= 0) {
            for (int i = 0; i < 4; i++) {
                float k = seed + (int) (age / 2) * 5.3f + i * 3.1f, g = hash(k) * Mth.TWO_PI, l = g + 1 + hash(k + 1) * 2;
                Vec3 p = at.add(Mth.cos(g) * r * 0.7, -r * (0.1 + 0.4 * hash(k + 2)), Mth.sin(g) * r * 0.7), q = at.add(Mth.cos(l) * r * 0.75, -r * (0.2 + 0.4 * hash(k + 3)), Mth.sin(l) * r * 0.75);
                if (hash(k + 4) > 0.4f) {
                    body(InkShapes.BOLT, BOLT, LIGHTNING, InkLooks.tones(InkLook.STORM)).at(p).p(0.02f + r * 0.02f, r * 0.35f, 0.4f, 0).q((float) (q.x - p.x), (float) (q.y - p.y), (float) (q.z - p.z), 0.6f).ink(0.025f).seed(k);
                }
            }
        }
    }

    /** A ray that swings out and comes back: its head runs ahead, its tail follows it home. */
    private static void ray(InkTones t, Vec3 at, Vec3 to, float s, float swing, float round, float age, float life, float seed) {
        Vec3 way = to.subtract(at), side = across(way), lift = side.cross(way.normalize());
        Vec3 out = side.scale(Math.cos(round * Mth.TWO_PI)).add(lift.scale(Math.sin(round * Mth.TWO_PI)));
        float head = ease(age / Math.min(7, life * 0.4f)), tail = smooth(life * 0.55f, life, age), len = (float) way.length() + swing;
        for (int c = 0; c < 2; c++) { // a dark blue sheath, a white thread in it
            Body b = body(InkShapes.TUBE, SPINE, c == 0 ? CHAKRA : PLAIN, c == 0 ? t : new InkTones(0xFFFFFF, 0xFFFFFF, 0xFFFFFF, t.light(), t.mid()));
            for (int i = 0; i < 12; i++) {
                float k = i / 11f, bend = Mth.sin((float) Math.pow(k, 0.62) * Mth.PI);
                Vec3 p = at.add(way.scale(k)).add(out.scale(swing * bend)).add(lift.scale(0.12 * swing * Math.sin(k * 9 + seed)));
                b.spine(i, p.x, p.y, p.z, s * (c == 0 ? 1 : 0.5f) * (i == 11 ? 0.3f : 1) * (1 - 0.35f * tail));
            }
            b.size(1, 1, len).p(Math.min(tail, 0.99f), Math.max(head, tail + 0.01f), 0.04f, 14).ink(c == 0 ? INK : 0).seed(seed);
        }
        if (head >= 1 && tail < 0.4f) {
            InkKinds.flash(t, to, s * 6, age % 5, 5, seed + (int) (age / 5));
        }
    }

    // ------------------------------------------------------------------ iron sand

    /** One heavy body of sand: it swells and folds, grains stream round it, points form under it. */
    static void mass(InkTones t, int stuff, Vec3 at, float r, float h, float age, float broken, float seed) {
        float up = ease(age / 12f);
        body(InkShapes.BIG_BALL, LUMP, stuff, t).at(at).turn(0, age * 0.03f, 0).size(r * up, h * up, r * up).p(0.3f, 1.35f, 1.5f, 0).life(1, broken).ink(INK).seed(seed);
        for (int i = 0; i < 4; i++) {
            float g = seed + i * 1.571f - age * 0.035f, far = r * (0.55f + 0.16f * Mth.sin(age * 0.07f + i * 2));
            body(InkShapes.BIG_BALL, LUMP, stuff, t).at(at.x + Mth.cos(g) * far * up, at.y + h * 0.25 * Mth.sin(age * 0.08f + i * 1.9f), at.z + Mth.sin(g) * far * up).size(r * 0.52f * up, h * 0.82f * up, r * 0.52f * up).p(0.34f, 1.6f, 1.7f, 0).life(1, broken).ink(INK).seed(seed + i * 5);
        }
        for (int i = 0; i < 9; i++) {
            float g = seed + i * 2.4f - age * 0.03f, far = r * 0.95f * Mth.sqrt((i + 0.5f) / 9), long_ = h * (0.7f + 0.8f * hash(seed + i)) * up * (0.8f + 0.2f * Mth.sin(age * 0.2f + i));
            body(InkShapes.ONE_CRYSTAL, LUMP, stuff, t).at(at.x + Mth.cos(g) * far, at.y - h * 0.35 * up, at.z + Mth.sin(g) * far).turn(Mth.PI, 0, 0).size(r * 0.55f * up, long_, r * 0.55f * up).p(0.03f, 3, 2, 0).life(1, broken).ink(INK * 0.8f).seed(seed + i);
        }
        body(InkShapes.LINES, LINES, STROKE, t).at(at.add(0, -h * 0.4, 0)).size(1, h, 1).p(r * 1.35f * up, 1, 0.03f + r * 0.012f, 1.1f).q(3, 0, 0, 0).life(age / 16f, 0).seed(seed);
    }

    // ------------------------------------------------------------------ clay

    private static void lump(int stuff, InkTones t, Vec3 at, Vec3 face, float x, float y, float z, float a, float b, float c, float lean, float broken, float seed) {
        Body q = body(InkShapes.BIG_BALL, LUMP, stuff, t).at(at).facing(face);
        q.place.translate(x, y, z).rotateZ(lean);
        q.size(a, b, c).p(0.035f, 2, 0, 0).life(1, broken).ink(INK).seed(seed);
    }

    /** A squat figure of white clay: a round belly, stub arms spread, two holes for eyes, a slack mouth. It swells before it goes off. */
    private static void effigy(InkTones t, Vec3 at, Vec3 to, float s, float swollen, float age, float broken, float seed) {
        Vec3 face = flat(to);
        float fat = 1 + 0.45f * swollen + 0.03f * swollen * Mth.sin(age * 2.4f);
        InkTones hole = InkLooks.tones(InkLook.SHADOW);
        lump(MUD, t, at, face, 0, s * 0.36f, 0, s * 0.27f * fat, s * 0.27f * fat, s * 0.25f * fat, 0, broken, seed);
        lump(MUD, t, at, face, 0, s * 0.58f, 0, s * 0.2f * fat, s * 0.16f, s * 0.18f * fat, 0, broken, seed + 1);
        lump(MUD, t, at, face, 0, s * 0.82f, s * 0.02f, s * 0.165f, s * 0.175f, s * 0.16f, 0, broken, seed + 2);
        for (int k = -1; k <= 1; k += 2) {
            lump(MUD, t, at, face, k * s * 0.3f * fat, s * 0.56f, 0, s * 0.17f, s * 0.075f, s * 0.08f, k * 0.45f, broken, seed + 3 + k);
            lump(MUD, t, at, face, k * s * 0.45f * fat, s * 0.66f, 0, s * 0.085f, s * 0.08f, s * 0.08f, 0, broken, seed + 6 + k);
            lump(MUD, t, at, face, k * s * 0.15f, s * 0.1f, 0, s * 0.11f, s * 0.14f, s * 0.12f, k * 0.14f, broken, seed + 9 + k);
            lump(PLAIN, hole, at, face, k * s * 0.065f, s * 0.86f, s * 0.165f, s * 0.026f, s * 0.036f, s * 0.02f, 0, broken, seed);
        }
        lump(PLAIN, hole, at, face, 0, s * 0.755f, s * 0.165f, s * 0.05f * (1 + swollen), s * 0.018f * (1 + 2 * swollen), s * 0.02f, 0, broken, seed);
        lump(PLAIN, hole, at, face, 0, s * 0.37f, s * 0.245f * fat, s * 0.035f, s * 0.035f, s * 0.012f, 0, broken, seed); // a thumb's print in its belly
        if (swollen > 0.02f) { // light comes through where it cracks
            InkTones hot = InkLooks.tones(InkLook.EXPLOSION);
            body(InkShapes.BIG_BALL, LUMP, LIGHTNING, new InkTones(hot.core(), hot.light(), hot.mid(), hot.dark(), hot.ink())).at(at.add(0, s * 0.36, 0)).size(s * 0.28f * fat).p(0.06f, 2.4f, 0, 0).life(1, 0.86f - 0.3f * swollen).seed(seed + 8);
            body(InkShapes.LINES, LINES, STROKE, hot).at(at.add(0, s * 0.5, 0)).p(s * 0.7f, s * 0.4f, s * 0.012f + 0.01f, 0).q(1, 0, 0, 0).life((age / 6f) % 1, 0).seed(seed + (int) (age / 6));
        }
    }

    /** A clay spider at a run. */
    private static void spider(InkTones t, Vec3 at, Vec3 to, float s, float age, float broken, float seed) {
        Vec3 face = flat(to), side = new Vec3(-face.z, 0, face.x);
        float bob = 0.05f * s * Mth.sin(age * 2.6f);
        lump(MUD, t, at, face, 0, s * 0.5f + bob, -s * 0.38f, s * 0.36f, s * 0.3f, s * 0.42f, 0, broken, seed);
        lump(MUD, t, at, face, 0, s * 0.44f + bob, s * 0.18f, s * 0.21f, s * 0.18f, s * 0.24f, 0, broken, seed + 1);
        for (int k = -1; k <= 1; k += 2) {
            lump(PLAIN, InkLooks.tones(InkLook.SHADOW), at, face, k * s * 0.09f, s * 0.52f + bob, s * 0.37f, s * 0.035f, s * 0.04f, s * 0.03f, 0, broken, seed);
            for (int j = 0; j < 4; j++) {
                float ph = age * 1.5f + j * 1.9f + (k > 0 ? Mth.PI : 0), reach = (1.5f - j) * 0.42f, step = Mth.sin(ph) * 0.24f, up = Math.max(0, Mth.cos(ph)) * 0.2f;
                Vec3 hip = at.add(side.scale(k * s * 0.17)).add(face.scale(s * (0.14 + reach * 0.16))).add(0, s * 0.44 + bob, 0);
                Vec3 foot = at.add(side.scale(k * s * 0.95)).add(face.scale(s * (reach + step))).add(0, s * up, 0), knee = hip.lerp(foot, 0.45).add(0, s * 0.62, 0);
                Body l = body(InkShapes.TUBE, SPINE, MUD, t);
                for (int i = 0; i < 12; i++) {
                    float q = i / 11f;
                    Vec3 p = hip.scale((1 - q) * (1 - q)).add(knee.scale(2 * q * (1 - q))).add(foot.scale(q * q));
                    l.spine(i, p.x, p.y, p.z, s * 0.07f * (1 - 0.65f * q));
                }
                l.size(1, 1, s).p(0, 1, 0, 0).life(1, broken).ink(INK * 0.7f).seed(seed + j);
            }
        }
    }

    // ------------------------------------------------------------------ wood

    /**
     * A root or a trunk: it shoves up out of the ground, twisting, thick at its foot; a younger one winds round it, branches stand off it, and if it bears
     * leaves they open last.
     */
    static void root(InkTones t, int stuff, Vec3 at, Vec3 to, float s, float bend, float leaf, boolean blossom, float age, float broken, float seed) {
        Vec3 way = to.subtract(at), side = across(way), out = side.cross(way.normalize());
        float len = (float) way.length(), up = ease(age / (6 + len * 0.55f)), swing = Math.min(len * 0.07f, s * 1.5f);
        InkTones green = blossom ? BLOSSOM : InkLooks.tones(InkLook.LEAVES);
        Vec3[] p = new Vec3[12];
        float[] thick = new float[12];
        Body b = body(InkShapes.TUBE, SPINE, stuff, t);
        for (int i = 0; i < 12; i++) {
            float k = i / 11f;
            double live = Math.sin(age * 0.09 + k * 5 + seed) * 0.12 * k * swing;
            p[i] = com.noirm.vfx.ink.InkPaths.root(at, to, k, s, bend, seed).add(side.scale(live));
            thick[i] = (float) com.noirm.vfx.ink.InkPaths.rootThick(k, s);
            b.spine(i, p[i].x, p[i].y, p[i].z, thick[i]);
        }
        b.size(1, 1, len).p(0, up, 0.2f, 0).life(1, broken).ink(INK * (s > 0.5f ? 1.4f : 0.9f)).seed(seed);
        if (s > 0.22f) { // the one winding round it
            Body v = body(InkShapes.TUBE, SPINE, stuff, new InkTones(t.core(), t.core(), t.light(), t.mid(), t.ink()));
            for (int i = 0; i < 12; i++) {
                float k = i / 11f, g = k * 11 + seed;
                Vec3 c = p[i].add(side.scale(Math.cos(g) * thick[i] * 1.02)).add(out.scale(Math.sin(g) * thick[i] * 1.02));
                v.spine(i, c.x, c.y, c.z, s * 0.24f * (1 - 0.6f * k));
            }
            v.size(1, 1, len).p(0, up, 0.12f, 0).life(1, broken).ink(INK * 0.8f).seed(seed + 5);
        }
        int n = s > 0.5f ? 5 : s > 0.2f ? 3 : 0;
        for (int i = 0; i < n; i++) {
            float k = 0.34f + 0.6f * i / n, grown = ease((up - k) * 5) * ease((age - 8 - i * 2) / 8f);
            if (grown <= 0) {
                continue;
            }
            int j = Math.min(10, (int) (k * 11));
            float g = seed * 3 + i * 2.4f;
            Vec3 d = side.scale(Math.cos(g)).add(out.scale(Math.sin(g))).add(way.normalize().scale(0.75));
            float long_ = (s * 3.4f + len * 0.05f) * (1 - 0.4f * k) * grown;
            branch(t, stuff, p[j], d, long_, thick[j] * 0.42f, green, leaf, grown, broken, seed + i * 7);
        }
        if (leaf > 0 && up >= 0.98f) {
            leaves(green, p[11], (s * 1.5f + len * 0.05f) * leaf * ease((age - 10 - len * 0.55f) / 10f), broken, seed + 3);
        }
    }

    private static void branch(InkTones t, int stuff, Vec3 from, Vec3 way, float long_, float thick, InkTones green, float leaf, float grown, float broken, float seed) {
        Vec3 d = way.normalize().scale(long_), side = across(way);
        Body b = body(InkShapes.TUBE, SPINE, stuff, t);
        Vec3 last = from;
        for (int i = 0; i < 12; i++) {
            float k = i / 11f;
            Vec3 p = from.add(d.scale(k)).add(side.scale(Math.sin(k * 4 + seed) * long_ * 0.09 * k)).add(0, long_ * 0.28 * k * k, 0);
            b.spine(i, p.x, p.y, p.z, thick * (1 - 0.86f * k));
            last = p;
        }
        b.size(1, 1, long_).p(0, 1, 0.12f, 0).life(1, broken).ink(INK * 0.9f).seed(seed);
        if (leaf > 0) {
            leaves(green, last, long_ * 0.4f * leaf * grown, broken, seed);
        }
    }

    /** A house of ribs: they rise in a ring, bow over each other and lock. */
    private static void ribs(InkTones t, int stuff, Vec3 at, float r, float h, float age, float broken, float seed) {
        int n = 15;
        for (int j = 0; j < n; j++) {
            float from = j * Mth.TWO_PI / n, up = ease((age - (j * 7 % n) * 0.35f) / 9f), thick = r * 0.205f * (j % 3 == 0 ? 1.15f : 0.95f);
            if (up <= 0) {
                continue;
            }
            Body b = body(InkShapes.TUBE, SPINE, stuff, t);
            for (int i = 0; i < 12; i++) {
                float k = i / 11f, g = from + 0.75f * k * k, c = Mth.cos(k * 1.6f), out = r * (0.06f + 0.94f * (float) Math.pow(Math.max(0, c), 0.7f)) * (1 + 0.1f * Mth.sin(k * 3.1f));
                b.spine(i, at.x + Mth.cos(g) * out, at.y - 0.4 + Mth.sin(k * 1.6f) * (h + 0.4), at.z + Mth.sin(g) * out, thick * (1.2f - 0.62f * k));
            }
            b.size(1, 1, r * 2).p(0, up, 0.2f, 0).life(1, broken).ink(INK).seed(seed + j * 3);
            if (j % 4 == 1) {
                float k = 0.55f + 0.25f * hash(seed + j), g = from + 0.75f * k * k, out = r * (float) Math.pow(Mth.cos(k * 1.6f), 0.7f);
                leaves(InkLooks.tones(InkLook.LEAVES), at.add(Mth.cos(g) * out * 1.05, Mth.sin(k * 1.6f) * h + 0.1, Mth.sin(g) * out * 1.05), r * 0.17f * ease((age - 13) / 8f), broken, seed + j);
            }
        }
        Body knot = body(InkShapes.BIG_BALL, LUMP, stuff, t).at(at.x, at.y + h * 0.985, at.z);
        knot.size(r * 0.34f * ease((age - 8) / 5f), r * 0.2f, r * 0.34f * ease((age - 8) / 5f)).p(0.2f, 2, 0, 0).life(1, broken).ink(INK).seed(seed);
        if (age < 22) {
            dust(at, r * 1.3f, age, 22, seed, 0.9f);
        }
    }

    /** Branches as sharp as spears bursting out of the ground every way at once, thorns on them. */
    private static void stakes(InkTones t, int stuff, Vec3 at, Vec3 to, float s, float w, float age, float broken, float seed) {
        Vec3 lean = to.subtract(at);
        lean = lean.horizontalDistanceSqr() < 1e-4 ? Vec3.ZERO : flat(lean).scale(0.35);
        int n = 15;
        for (int j = 0; j < n; j++) {
            float g = j * 2.39996f + seed, d = Mth.sqrt(j / (float) n), up = ease((age - 5 * hash(seed + j * 3)) / 5f), long_ = s * (1.2f - 0.5f * d) * (0.8f + 0.4f * hash(seed + j)), thick = s * 0.062f * (1.25f - 0.4f * d);
            if (up <= 0) {
                continue;
            }
            Vec3 foot = at.add(Mth.cos(g) * d * w * 0.6, -0.3, Mth.sin(g) * d * w * 0.6), way = new Vec3(Mth.cos(g) * d * 0.95, 1, Mth.sin(g) * d * 0.95).add(lean).normalize().scale(long_), side = across(way);
            Body b = body(InkShapes.TUBE, SPINE, stuff, t);
            Vec3[] p = new Vec3[12];
            for (int i = 0; i < 12; i++) {
                float k = i / 11f;
                p[i] = foot.add(way.scale(k)).add(side.scale(Math.sin(k * 2.6 + j) * long_ * 0.05)).add(0, -0.1 * long_ * d * k * k, 0);
                b.spine(i, p[i].x, p[i].y, p[i].z, thick * (1.5f - k * 0.7f) * (i == 11 ? 0.02f : i == 10 ? 0.6f : 1));
            }
            b.size(1, 1, long_).p(0, up, 0.14f, 0).life(1, broken).ink(INK).seed(seed + j);
            for (int c = 0; c < 2 && up > 0.9f; c++) { // thorns
                int i = 4 + c * 3 + j % 2;
                float g2 = seed + j * 1.3f + c * 2.6f;
                Vec3 e = side.scale(Math.cos(g2)).add(side.cross(way.normalize()).scale(Math.sin(g2))).add(way.normalize().scale(0.9)).normalize();
                Body q = body(InkShapes.ONE_CRYSTAL, LUMP, stuff, t).at(p[i]).facing(e).turn(Mth.HALF_PI, 0, 0);
                q.size(thick * 2.6f, long_ * 0.17f, thick * 2.6f).life(1, broken).ink(INK * 0.7f).seed(seed + c);
            }
        }
        dust(at, w * 1.4f, age, 20, seed, 0.9f);
        body(InkShapes.STONES, PIECES, STONE, InkKinds.ground(at, InkLooks.tones(InkLook.EARTH))).at(at).size(w, w * 1.2f, w).p(0.1f + w * 0.06f, 1.7f, w * 1.3f, 0.12f).q(1, 1.4f, 0, 1).life(age / 24f, 0).ink(0.03f).seed(seed);
    }

    /**
     * A hand as large as it is asked for, standing up from its wrist: palm, four fingers of three joints, a thumb, and the arm under it. {@code close}
     * bends the fingers over the palm.
     */
    static void hand(InkTones t, int stuff, Vec3 at, Vec3 palm, float s, float arm, float close, float broken, float seed) {
        Vec3 face = flat(palm);
        hand(t, stuff, at, UP.scale(Math.cos(0.5 * close)).add(face.scale(Math.sin(0.5 * close) + 0.12)).normalize(), face, at.add(0, -arm, 0).add(face.scale(-Math.sin(1.4) * arm * 0.18)), s, arm, close, broken, seed);
    }

    /** The same with its fingers along {@code up}, its palm to {@code front}, its arm coming from {@code elbow}. */
    static void hand(InkTones t, int stuff, Vec3 at, Vec3 up, Vec3 front, Vec3 elbow, float s, float arm, float close, float broken, float seed) {
        Vec3 side = across2(front, up);
        front = side.cross(up).normalize().scale(side.cross(up).dot(front) < 0 ? -1 : 1);
        if (arm > 0.05f) {
            Body b = body(InkShapes.TUBE, SPINE, stuff, t);
            for (int i = 0; i < 12; i++) {
                float k = i / 11f;
                Vec3 p = elbow.lerp(at.add(up.scale(s * 0.12)), k).add(front.scale(-Math.sin(k * Math.PI) * arm * 0.05));
                b.spine(i, p.x, p.y, p.z, s * (0.2f - 0.03f * Mth.sin(k * 3.1f) + (1 - k) * (1 - k) * 0.12f));
            }
            b.size(1, 1, arm).p(0, 1, 0.14f, 0).life(1, broken).ink(INK * 1.2f).seed(seed);
        }
        for (int i = 0; i < 3; i++) { // the palm, three thick strands side by side
            Body b = body(InkShapes.TUBE, SPINE, stuff, t);
            float x = (i - 1) * 0.145f;
            for (int j = 0; j < 12; j++) {
                float k = j / 11f;
                Vec3 p = at.add(side.scale(s * x * (0.6 + 0.5 * k))).add(up.scale(s * (0.02 + 0.47 * k))).add(front.scale(s * 0.05 * Math.sin(k * 3) * (i == 1 ? -1 : 0.6)));
                b.spine(j, p.x, p.y, p.z, s * (0.125f + 0.02f * Mth.sin(k * 3)));
            }
            b.size(1, 1, s * 0.5f).p(0, 1, 0.12f, 0).life(1, broken).ink(INK * 1.2f).seed(seed + 1 + i);
        }
        for (int i = 0; i < 5; i++) {
            boolean thumb = i == 4;
            float x = thumb ? -0.27f : (i - 1.5f) * 0.128f, long_ = thumb ? 0.36f : 0.5f - 0.05f * Math.abs(i - 1.6f), spread = thumb ? -0.75f : (i - 1.5f) * 0.16f * (1 - close);
            Vec3 p = at.add(side.scale(s * x)).add(up.scale(s * (thumb ? 0.16 : 0.48))), d = up.scale(Math.cos(spread)).add(side.scale(Math.sin(spread))).add(front.scale(thumb ? 0.3 : 0.05)).normalize();
            Vec3 hinge = thumb ? side.scale(0.8).add(front.scale(0.6)).normalize() : front;
            Body b = body(InkShapes.TUBE, SPINE, stuff, t);
            for (int j = 0; j < 12; j++) {
                float k = j / 11f;
                boolean joint = j == 4 || j == 8;
                b.spine(j, p.x, p.y, p.z, s * (thumb ? 0.07f : 0.064f) * (1 - 0.34f * k) * (joint ? 1.2f : 1) * (j == 11 ? 0.45f : 1));
                float bend = (0.05f + 1.75f * close) / 11f * (thumb ? 0.7f : 1);
                d = d.scale(Math.cos(bend)).add(hinge.scale(Math.sin(bend))).normalize();
                hinge = hinge.subtract(d.scale(hinge.dot(d))).normalize();
                p = p.add(d.scale(s * long_ / 11));
            }
            b.size(1, 1, s * long_).p(0, 1, 0.08f, 0).life(1, broken).ink(INK).seed(seed + 5 + i);
        }
    }

    // ------------------------------------------------------------------ the Particle Style

    /** Twelve white edges and hardly any walls. */
    static void frame(InkTones t, Vec3 at, float s, boolean heart, float age, float broken, float seed) {
        float h = s * 0.5f * ease(age / 5f), e = 0.02f + s * 0.012f;
        for (int axis = 0; axis < 3; axis++) {
            for (int c = 0; c < 4; c++) {
                float a = (c & 1) * 2 - 1, b = (c >> 1) * 2 - 1;
                Body q = body(InkShapes.CUBE, LUMP, LIGHTNING, t).at(at).turn(0, age * 0.02f, 0);
                q.place.translate(axis == 0 ? 0 : a * h, axis == 1 ? 0 : axis == 0 ? a * h : b * h, axis == 2 ? 0 : b * h);
                q.size(axis == 0 ? h + e : e, axis == 1 ? h + e : e, axis == 2 ? h + e : e).life(1, broken).ink(0.03f + s * 0.008f).seed(seed);
            }
        }
        body(InkShapes.CUBE, LUMP, MUD, t).at(at).turn(0, age * 0.02f, 0).size(h * 0.985f).solid(0.13f).life(1, broken).seed(seed).bothSides();
        if (heart) { // what does the work: a white grain with light running out of it into the corners
            float r = h * (0.12f + 0.02f * Mth.sin(age * 1.7f));
            body(InkShapes.BIG_BALL, LUMP, PLAIN, t).at(at).size(r).p(0.05f, 3, 5, 0).life(1, broken).ink(0.03f + s * 0.006f).seed(seed);
            body(InkShapes.MANY_LINES, LINES, STROKE, t).at(at).p(h * 1.05f, h * 0.7f, 0.012f + h * 0.016f, 0).q(1, 0, 0, 0).life((age / 7f) % 1, 0).seed(seed + (int) (age / 7));
        }
    }

    /** Somebody taken apart: motes of what they were go up and away. That they are white all over is {@link InkWorld#blank}. */
    private static void unmake(InkTones t, Vec3 feet, Entity body, float age, float life, float seed) {
        float w = body == null ? 0.5f : body.getBbWidth() * 0.7f, h = body == null ? 1.8f : body.getBbHeight();
        for (int i = 0; i < 34; i++) {
            float start = hash(seed + i * 1.9f) * 0.5f, k = Mth.clamp((age / life - start) / (1 - start), 0, 1);
            if (k <= 0 || k >= 1) {
                continue;
            }
            float g = hash(seed + i * 3.3f) * Mth.TWO_PI, out = w * (0.3f + 0.7f * hash(seed + i * 5.1f)) * (1 + k * 1.1f), r = (0.05f + 0.07f * hash(seed + i * 7)) * (1 - k);
            body(InkShapes.CUBE, LUMP, LIGHTNING, t).at(feet.x + Mth.cos(g + k) * out, feet.y + h * hash(seed + i * 2.7f) + k * k * 1.6, feet.z + Mth.sin(g + k) * out).turn(k * 3 + i, k * 4, i).size(r).ink(0.02f).seed(seed + i);
        }
    }
}
