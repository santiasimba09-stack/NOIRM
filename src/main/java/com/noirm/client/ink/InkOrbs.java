package com.noirm.client.ink;

import com.noirm.clan.Nature;
import com.noirm.vfx.ink.InkLook;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

import static com.noirm.client.ink.InkPass.*;

/** Every nature as one small thing that hangs in the air: the wheel of the J screen, and the signs made from it. */
public final class InkOrbs {
    private static final Vec3 UP = new Vec3(0, 1, 0);
    private static final InkTones ASLEEP = new InkTones(0x4A4C58, 0x343642, 0x242630, 0x15161D, 0x08080C);

    private InkOrbs() {}

    /** How {@code nature} is drawn while it is not yours: a dull stone of its colour. */
    private static InkTones asleep(Nature nature) {
        return ASLEEP.edged(0xFF000000 | nature.color(), 0.18f);
    }

    /** @param woken 0: still asleep, 1: yours */
    public static void draw(Nature nature, Vec3 at, float r, float woken, float age, float seed) {
        if (woken < 0.5f) {
            body(InkShapes.ROCK, LUMP, STONE, asleep(nature)).at(at).turn(0.3f, age * 0.012f + seed, 0).size(r * 0.8f).ink(0.035f).seed(seed);
            return;
        }
        InkLook look = InkLook.of(nature);
        InkTones t = InkLooks.tones(look);
        int stuff = InkLooks.stuff(look);
        switch (nature) {
            case FIRE, YIN, EXPLOSION -> {
                body(InkShapes.BIG_BALL, LUMP, stuff, t).at(at).size(r * 0.82f).p(r * 0.16f, 2.4f, 4f, 0.5f).ink(0.04f).seed(seed);
                body(InkShapes.FLAME_RING, FLAMES, stuff, t).at(at.add(0, -r * 0.25, 0)).turn(0, age * 0.02f, 0).size(r * 0.66f, 1, r * 0.66f).p(r * 1.25f, 1.9f, 0.3f, 1.9f).ink(0.03f).seed(seed);
                if (nature == Nature.EXPLOSION) {
                    body(InkShapes.STAR, LUMP, PLAIN, new InkTones(t.core(), t.core(), t.light(), t.mid(), t.ink())).at(at.add(0, 0, r * 0.75)).turn(0, 0, age * 0.03f).size(r * 0.62f, r * 0.62f, 0.05f).ink(0.03f).seed(seed).bothSides();
                }
            }
            case SCORCH -> InkKekkei.sun(t, at, r * 0.95f, age, 0, seed);
            case WATER -> {
                body(InkShapes.BIG_BALL, LUMP, WATER, t).at(at).size(r).p(0.1f, 2.4f, 2.2f, 0.4f).ink(0.04f).seed(seed);
                circle(at, r * 1.45f, 0.35f, age * 0.05f, r * 0.13f, t, WATER, seed);
            }
            case WIND -> {
                body(InkShapes.BALL, LUMP, WIND, t).at(at).turn(0, age * 0.08f, 0).size(r * 0.72f).p(0.04f, 3, 4, 0).ink(0.03f).seed(seed);
                for (int i = 0; i < 3; i++) {
                    InkKinds.blade(t, WIND, at.add(Mth.cos(age * 0.1f + i * 2.094f) * r * 0.35, (i - 1) * r * 0.45, Mth.sin(age * 0.1f + i * 2.094f) * r * 0.35), new Vec3(-Mth.sin(age * 0.1f + i * 2.094f), 0, Mth.cos(age * 0.1f + i * 2.094f)), r * 1.7f, 0.1f, 6, 0, seed + i);
                }
            }
            case EARTH -> {
                body(InkShapes.ROCK, LUMP, STONE, t).at(at).turn(0.4f, age * 0.018f, 0).size(r * 0.95f).ink(0.045f).seed(seed);
                for (int i = 0; i < 4; i++) {
                    float g = age * 0.03f + i * Mth.HALF_PI;
                    body(InkShapes.ROCK, LUMP, STONE, t).at(at.add(Mth.cos(g) * r * 1.35, Mth.sin(g * 1.3f + i) * r * 0.4, Mth.sin(g) * r * 1.35)).turn(g, g * 1.4f, 0).size(r * (0.16f + 0.05f * i)).ink(0.02f).seed(seed + i);
                }
            }
            case LIGHTNING, STORM -> {
                InkKinds.ball(t, LIGHTNING, at, r * 0.72f, age + 20, 0, seed);
                for (int i = 0; i < 3; i++) {
                    float g = (int) (age / 2.5f) * 1.9f + i * 2.1f, h = (int) (age / 2.5f) * 0.7f + i;
                    body(InkShapes.BOLT, BOLT, LIGHTNING, t).at(at).p(r * 0.11f, r * 0.7f, 0.4f, 1).q(Mth.cos(g) * r * 1.5f, Mth.sin(h) * r * 1.3f, Mth.sin(g) * r * 0.6f, 1).ink(0.03f).seed(seed + i + (int) (age / 2.5f));
                }
            }
            case ICE -> {
                for (int i = 0; i < 7; i++) {
                    float g = i * 0.9f + age * 0.012f;
                    Vec3 way = i == 0 ? UP : new Vec3(Mth.cos(g), Mth.sin(i * 2.4f) * 0.9f, Mth.sin(g));
                    Body b = body(InkShapes.ONE_CRYSTAL, LUMP, ICE, t).at(at).facing(way).turn(Mth.HALF_PI, 0, 0);
                    b.size(r * 0.34f, r * (1.05f + 0.25f * InkKinds.hash(i + seed)), r * 0.34f).ink(0.03f).seed(seed + i);
                }
            }
            case WOOD -> {
                body(InkShapes.BIG_BALL, LUMP, WOOD, t).at(at).turn(0.2f, age * 0.015f, 0.3f).size(r * 0.78f, r * 0.78f, r * 0.78f).p(0.06f, 2.2f, 0, 0).ink(0.04f).seed(seed);
                for (int i = 0; i < 3; i++) {
                    root(at, r, age, i, t, seed);
                }
                InkTones leaf = InkLooks.tones(InkLook.LEAVES);
                for (int i = 0; i < 7; i++) {
                    float g = i * 0.898f + age * 0.015f;
                    body(InkShapes.ONE_CRYSTAL, LUMP, WOOD, leaf).at(at.add(Mth.cos(g) * r * 0.9, Mth.sin(i * 1.9f) * r * 0.8, Mth.sin(g) * r * 0.9)).turn(1.1f, g + i, 0.4f).size(r * 0.17f, r * 0.42f, r * 0.05f).ink(0.018f).seed(seed + i);
                }
            }
            case LAVA -> {
                body(InkShapes.BIG_BALL, LUMP, LAVA, t).at(at).turn(0, age * 0.02f, 0).size(r * 0.95f).p(0.1f, 2, 1.2f, 0.5f).ink(0.045f).seed(seed);
                body(InkShapes.FEW_PUFFS, PIECES, LAVA, t).at(at).size(r * 0.8f, -r * 2f, r * 0.8f).p(r * 0.2f, 1.2f, 0, 0.6f).q(0, 0, 0, 1).life((InkPass.seconds(0) * 0.6f + seed) % 1, 0).ink(0.02f).seed(seed);
            }
            case BOIL -> {
                for (int i = 0; i < 7; i++) {
                    float g = i * 0.9f + age * 0.02f, k = 0.6f + 0.4f * InkKinds.hash(i + seed), rise = Mth.sin(age * 0.05f + i) * 0.12f;
                    body(InkShapes.BIG_BALL, CLOUD, SMOKE, t).at(at.add(Mth.cos(g) * r * 0.55, (Mth.sin(i * 2.1f) * 0.55f + rise) * r, Mth.sin(g) * r * 0.55)).size(r * 0.55f * k).p(0.2f, 1.7f, 0.6f, 0).ink(0.03f).seed(seed + i);
                }
            }
            case MAGNET -> {
                body(InkShapes.BIG_BALL, LUMP, SAND, t).at(at).turn(0, age * 0.03f, 0).size(r * 0.7f).p(0.14f, 3.4f, 1.5f, 0.4f).ink(0.035f).seed(seed);
                for (int i = 0; i < 6; i++) {
                    float g = age * 0.045f + i * 1.0472f;
                    Vec3 off = new Vec3(Mth.cos(g) * r * 1.25, Mth.sin(g * 2) * r * 0.25, Mth.sin(g) * r * 1.25);
                    Body b = body(InkShapes.ONE_CRYSTAL, LUMP, SAND, t).at(at.add(off)).facing(new Vec3(-off.z, 0.1, off.x)).turn(Mth.HALF_PI, 0, 0);
                    b.size(r * 0.15f, r * 0.62f, r * 0.15f).ink(0.02f).seed(seed + i);
                }
            }
            case DUST -> {
                body(InkShapes.CUBE, LUMP, PLAIN, t).at(at).turn(age * 0.02f + 0.5f, age * 0.03f, 0).size(r * 0.62f).solid(0.4f).ink(0.04f).bothSides().seed(seed);
                body(InkShapes.BALL, LUMP, CHAKRA, InkLooks.tones(InkLook.CHAKRA)).at(at).size(r * 0.34f).p(0.03f, 3, 6, 0).ink(0.03f).seed(seed);
            }
            case YANG -> {
                body(InkShapes.BIG_BALL, LUMP, CHAKRA, t).at(at).size(r * 0.8f).p(0.05f, 3, 4, 0.2f).ink(0.04f).seed(seed);
                body(InkShapes.LINES, LINES, STROKE, t).at(at).size(1, r * 0.3f, 1).p(r * 1.5f, 1, 0.022f, 2).q(3, 0, 0, 0).life((age / 24) % 1, 0).seed(seed);
            }
            case YIN_YANG -> {
                InkTones white = InkLooks.tones(InkLook.WHITE), black = InkLooks.tones(InkLook.SHADOW);
                for (int i = 0; i < 2; i++) {
                    float g = age * 0.05f + i * Mth.PI;
                    Vec3 off = new Vec3(Mth.cos(g) * r * 0.42, Mth.sin(g) * r * 0.42, 0);
                    body(InkShapes.BIG_BALL, LUMP, PLAIN, i == 0 ? white : black).at(at.add(off)).size(r * 0.56f).p(0.03f, 2, 3, 0).ink(0.04f).seed(seed + i);
                    body(InkShapes.BALL, LUMP, PLAIN, i == 0 ? black : white).at(at.add(off).add(0, 0, r * 0.46)).size(r * 0.16f).ink(0.02f).seed(seed + i);
                }
            }
            default -> body(InkShapes.BIG_BALL, LUMP, stuff, t).at(at).size(r * 0.85f).p(0.05f, 3, 4, 0).ink(0.04f).seed(seed);
        }
    }

    private static void circle(Vec3 at, float r, float tilt, float turn, float thick, InkTones t, int stuff, float seed) {
        Body b = body(InkShapes.TUBE, SPINE, stuff, t);
        for (int i = 0; i < 12; i++) {
            float k = i / 11f, g = turn + k * 4.6f;
            b.spine(i, at.x + Mth.cos(g) * r, at.y + Mth.sin(g) * r * tilt, at.z + Mth.sin(g) * r, thick * Mth.sin(k * Mth.PI));
        }
        b.size(1, 1, r * 4).p(0, 1, 0.1f, 6).ink(0.025f).seed(seed);
    }

    private static void root(Vec3 at, float r, float age, int n, InkTones t, float seed) {
        Body b = body(InkShapes.TUBE, SPINE, WOOD, t);
        for (int i = 0; i < 12; i++) {
            float k = i / 11f, g = n * 2.094f + k * 5.2f + age * 0.012f, high = (k - 0.5f) * 2;
            float flat = Mth.sqrt(Math.max(0, 1 - high * high * 0.7f)) * r * 0.98f;
            b.spine(i, at.x + Mth.cos(g) * flat, at.y + high * r, at.z + Mth.sin(g) * flat, r * 0.15f * (0.3f + 0.7f * Mth.sin(k * Mth.PI)));
        }
        b.size(1, 1, r * 4).p(0, 1, 0, 1).ink(0.025f).seed(seed + n);
    }

    /** What flows from a nature into the one it makes: dull and thin while that one sleeps, bright when it is yours. */
    public static void flow(Nature from, Vec3 a, Vec3 b, float woken, boolean ready, float age, float seed) {
        InkTones t = woken > 0.5f ? InkLooks.tones(InkLook.of(from)) : ready ? InkLooks.tones(InkLook.GOLD) : asleep(from);
        Body line = body(InkShapes.TUBE, SPINE, woken > 0.5f ? CHAKRA : PLAIN, t);
        Vec3 way = b.subtract(a), side = new Vec3(-way.y, way.x, 0).normalize();
        float thick = woken > 0.5f ? 0.035f : ready ? 0.026f : 0.014f;
        for (int i = 0; i < 12; i++) {
            float k = i / 11f;
            Vec3 p = a.add(way.scale(k)).add(side.scale(Mth.sin(k * 9 - age * 0.12f + seed) * (woken > 0.5f || ready ? 0.045 : 0) * Mth.sin(k * Mth.PI)));
            line.spine(i, p.x, p.y, p.z - 0.05, thick);
        }
        line.size(1, 1, (float) way.length()).ink(woken > 0.5f ? 0.02f : 0).seed(seed);
    }
}
