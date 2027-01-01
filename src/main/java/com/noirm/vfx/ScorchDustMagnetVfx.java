package com.noirm.vfx;

import com.noirm.vfx.ink.Ink;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import com.noirm.clan.Nature;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;

/**
 * The look of three kekkei genkai (docs/CHAKRA_WAVE.md, Part 1):
 * <ul>
 *   <li><b>Scorch</b>: small suns. A solid white core, an orange body, a pale rim, and a faint heat
 *       haze rising off them; what they touch dries out in bursts of steam.</li>
 *   <li><b>Dust</b>: pale, exact geometry. Cubes and cones drawn by their white-hot edges, faint
 *       light on the faces, motes of matter coming apart.</li>
 *   <li><b>Magnet</b>: black iron sand that moves like a liquid: dark grains streaming along curves,
 *       heavy dark billows for volume, and a glitter of tiny pale sparks.</li>
 * </ul>
 * Same rules as {@link Vfx}: a strong first frame, then a slower decay. Works on both sides.
 */
public final class ScorchDustMagnetVfx {
    // Scorch
    public static final int SUN_WHITE = 0xFFFFF4;
    public static final int SUN_CORE = 0xFFF0B0;
    public static final int SUN_ORANGE = 0xFF8A10;
    public static final int SUN_RED = 0xB83000;
    public static final int SUN_RIM = 0xFFE6A0;
    public static final int STEAM = 0xFFFFFF;
    // Dust
    public static final int DUST_WHITE = 0xFFFFFF;
    public static final int DUST_PALE = 0xE4F2FF;
    public static final int DUST_EDGE = 0x8AA8C0;
    // Magnet
    public static final int SAND_BLACK = 0x0A0A10;
    public static final int SAND_DARK = 0x22222E;
    public static final int GLINT = 0xD8E0FF;
    public static final int FIELD = 0x6A6AB0;

    private ScorchDustMagnetVfx() {}

    // ================================================================ Scorch

    /** One tick of a scorch orb of {@code size}: solid white core, orange body, pale rim, heat haze. */
    public static void sun(Level level, Vec3 at, Vec3 motion, float size) {
        Ink.of(InkKind.SUN, InkLook.SCORCH).at(at).size(size).life(3).near().send(level);
        if (level.random.nextInt(3) == 0) {
            Vfx.one(level, FireVfx.ember(16), at, motion.scale(-0.2).add(level.random.nextGaussian() * 0.04, 0.06, level.random.nextGaussian() * 0.04));
        }
    }

    /** A sun bursting: a white flash, a ring of heat, a puff of steam. */
    public static void sunBurst(Level level, Vec3 at, float size) {
        Ink.of(InkKind.BLAST, InkLook.SCORCH).at(at).size(size).power(-1).life(16).near().send(level);
        steam(level, at, 4, size * 0.5);
    }

    /** White steam rising: water boiled out of a body. */
    public static void steam(Level level, Vec3 at, int count, double spread) {
        Ink.of(InkKind.PUFF, InkLook.STEAM).at(at.add(0, 0.2, 0)).size(0.3 + spread + count * 0.05).life(26).near().send(level);
    }

    /** A body drying out: steam gushing off it and dry flakes falling. */
    public static void desiccate(Level level, Entity body, float strength) {
        Vec3 feet = body.position();
        float h = body.getBbHeight();
        steam(level, feet.add(0, h * 0.6, 0), (int) (5 + strength * 4), body.getBbWidth() * 0.5);
        Vfx.burst(level, new VfxOptions(VfxKind.SHARD, 0xC8B088, 0x6A5A40, 0.08f, 0.05f, 24, 0.04f, 0.95f), feet.add(0, h * 0.6, 0),
                (int) (4 + strength * 3), body.getBbWidth() * 0.4, 0.04);
    }

    /** Suns circling a body (the Scorching Halo, a latched Steaming Murder): {@code count} of them at {@code radius}. */
    public static void orbitSuns(Level level, Vec3 center, float radius, int count, float size, long tick, double height) {
        for (int k = 0; k < count; k++) {
            double a = tick * 0.22 + k * Math.PI * 2 / count;
            double y = Math.sin(tick * 0.12 + k * 1.7) * height;
            sun(level, center.add(Math.cos(a) * radius, y, Math.sin(a) * radius), Vec3.ZERO, size);
        }
    }

    // ================================================================ Dust


    /** The twelve edges of a cube of half-size {@code half} at {@code center}, plus a faint glow on the faces. */
    public static void cube(Level level, Vec3 center, double half, float width, int life) {
        Ink.of(InkKind.FRAME, InkLook.DUST).at(center).size(half * 2).power(half > 0.5 ? 1 : 0).life(life + 2).near().send(level);
    }

    /** Motes of matter coming apart: tiny white sparks drifting up and out. */
    public static void motes(Level level, Vec3 at, int count, double spread) {
        if (count > 9) {
            Ink.of(InkKind.SLIVERS, InkLook.DUST).at(at).size(Math.max(0.4, spread)).power(1).life(20).near().send(level);
        }
        Vfx.burst(level, new VfxOptions(VfxKind.SHARD, DUST_WHITE, DUST_EDGE, 0.08f, 0.02f, 18, -0.01f, 0.94f), at, Math.min(10, count), spread, 0.03);
    }

    /**
     * A square cone (a pyramid of light) from {@code apex} along {@code dir}, {@code length} long and
     * {@code radius} wide at its base: four edges, the base square, and faint rings inside.
     */
    public static void cone(Level level, Vec3 apex, Vec3 dir, double length, double radius, int life) {
        Ink.of(InkKind.CONE, InkLook.DUST).at(apex).along(dir.scale(length)).size(radius).life(life + 2).near().send(level);
    }

    /** A Dust shell around a body: a slowly turning cube of edges. */
    public static void dustShell(Level level, Vec3 center, double half, long tick) {
        Ink.of(InkKind.FRAME, InkLook.DUST).at(center).size(half * 2.1).life(5).near().send(level);
    }

    // ================================================================ Magnet

    /** A grain of iron sand flowing with {@code velocity} (heavy, a touch of drag, no gravity: it is held). */
    public static VfxOptions grain(float size, int life) {
        return new VfxOptions(VfxKind.SHARD, SAND_BLACK, SAND_DARK, size, size * 0.7f, life, 0f, 0.9f);
    }

    /** A dark billow of sand: what gives a stream its volume. */
    public static VfxOptions billow(float size, int life) {
        return new VfxOptions(VfxKind.SOOT, SAND_BLACK, SAND_DARK, size, size * 1.3f, life, 0f, 0.88f);
    }

    public static VfxOptions glint(int life) {
        return new VfxOptions(VfxKind.SPARK, 0xFFFFFF, GLINT, 0.07f, 0.02f, life, 0f, 0.9f);
    }

    /** A blob of iron sand at {@code at}: billows, grains churning, a glitter. */
    public static void sandMass(Level level, Vec3 at, Vec3 motion, float size) {
        Ink.of(InkKind.BALL, InkLook.IRON_SAND).at(at).size(size * 0.5).life(4).near().send(level);
        if (level.random.nextInt(2) == 0) {
            Vfx.one(level, grain(0.12f, 10), at.add(level.random.nextGaussian() * size * 0.4, level.random.nextGaussian() * size * 0.4, level.random.nextGaussian() * size * 0.4), motion);
        }
    }

    /**
     * A stream of iron sand along a quadratic curve from {@code a} through {@code bend} to {@code b},
     * drawn up to {@code progress} (0–1) of its length, {@code thickness} wide.
     */
    public static void stream(Level level, Vec3 a, Vec3 bend, Vec3 b, double progress, float thickness) {
        Vec3 tip = curve(a, bend, b, progress);
        double rise = curve(a, bend, b, progress * 0.5).y - (a.y + tip.y) / 2;
        Ink.of(InkKind.ARM, InkLook.IRON_SAND).at(a).to(tip).size(thickness * 0.55).wide(rise).power(1).life(5).near().send(level);
    }

    /** Point {@code t} along the quadratic curve a → bend → b. */
    public static Vec3 curve(Vec3 a, Vec3 bend, Vec3 b, double t) {
        double u = 1 - t;
        return a.scale(u * u).add(bend.scale(2 * u * t)).add(b.scale(t * t));
    }

    /** Magnetic field loops around a body: pale arcs from the top of it to its feet. */
    public static void fieldLines(Level level, Entity body, long tick) {
        Ink.of(InkKind.ARCS, InkLook.PURPLE_LIGHTNING).on(body).size(body.getBbWidth() + 0.3).wide(3).power(body.getBbHeight()).life(6).key(body, 10).send(level);
    }

    /** Iron sand dome around a body (the shield): grains running over a sphere's surface, billows at the base. */
    public static void sandDome(Level level, Vec3 feet, double radius, long tick) {
        Ink.of(InkKind.DOME, InkLook.IRON_SAND).at(feet).size(radius * 1.08).power(1).wide(Math.max(2.5, radius * 1.5)).life(5).near().send(level);
    }

    /** A thrown needle of iron sand: a dark streak and a glint at the tip. */
    public static void needle(Level level, Vec3 at, Vec3 motion) {
        Ink.of(InkKind.LANCE, InkLook.IRON_SAND).at(at).to(at.add(motion)).size(1.9).wide(0.17).life(6).send(level);
    }

    /** Iron sand hitting the ground: a dark splash of grains, a ring, a glitter. */
    public static void sandImpact(Level level, Vec3 at, float r) {
        Ink.of(InkKind.SPLASH, InkLook.IRON_SAND).at(at).size(Math.max(0.5, r)).life(18).near().send(level);
        Ink.of(InkKind.SKIRT, InkLook.SMOKE).at(at).size(r).wide(0.6).life(18).near().send(level);
    }

    // ================================================================ projectile trails

}
