package com.noirm.vfx;

import com.noirm.vfx.ink.Ink;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;

import java.util.List;

/**
 * The look of Water Release's S-rank, the Leviathan Maelstrom (jutsu/WaterTechniques): deep sea blue
 * with white foam, never a flat cyan. Three pieces: a whirlpool turning on the ground, a churning
 * sphere of water (the prison), and the leviathan, a long serpent of water with a pale head that rises
 * out of the vortex and crashes down.
 */
public final class WaterVfx {
    /** Deep water, sea blue, foam white, and the dark of the abyss. */
    public static final int DEEP = 0x0A3C8C;
    public static final int SEA = 0x1E8CFF;
    public static final int FOAM = 0xEAFBFF;
    public static final int ABYSS = 0x020C24;

    private WaterVfx() {}

    /**
     * A whirlpool of {@code radius} turning at {@code center} (tick {@code age}): spiral arms of water
     * sweeping inward over the ground, a ring of white foam at the edge, spray thrown up.
     */
    public static void whirlpool(ServerLevel level, Vec3 center, float radius, int age, float rise) {
        Ink.of(InkKind.WHIRL, InkLook.WATER).at(center).size(Math.max(0.9, radius * 0.35 + rise)).wide(radius).life(6).near().send(level);
        Ink.of(InkKind.POOL, InkLook.WATER).at(center).size(radius * 0.9).life(6).near().send(level);
        if (age % 6 == 0) {
            Ink.of(InkKind.SPLASH, InkLook.WATER).at(center).size(radius * 0.7).life(12).send(level);
        }
    }

    /**
     * The prison: a sphere of water of {@code radius} round {@code center}, its surface churning (two
     * bands winding opposite ways), bubbles rising inside, foam where it meets the ground.
     */
    public static void prison(ServerLevel level, Vec3 center, float radius, int age) {
        Ink.of(InkKind.BALL, InkLook.WATER).at(center).size(radius).power(1).life(6).near().send(level);
    }

    /** The leviathan: a dragon of water that climbs in a spiral round {@code center} and dives back on it, {@code ticks} later. */
    public static void leviathan(ServerLevel level, Vec3 center, float size, int ticks) {
        Ink.of(InkKind.DRAGON, InkLook.WATER).at(center).to(center.add(0, 0.6, 0)).size(size).life(Math.round(ticks / com.noirm.vfx.ink.InkPaths.FLIES)).send(level);
    }

    /** The crash: a column of water bursting up, two rings of foam rolling out, spray everywhere. */
    public static void crash(ServerLevel level, Vec3 at, float radius) {
        Ink.of(InkKind.SPLASH, InkLook.WATER).at(at).size(radius).life(26).send(level);
        Ink.of(InkKind.PILLAR, InkLook.WATER).at(at).size(radius * 2.2).wide(radius * 0.6).life(24).send(level);
        Ink.of(InkKind.SHOCK, InkLook.WATER).at(at).size(radius * 2).life(18).send(level);
        Vfx.quake(level, at, 1.0f, radius * 4);
    }
}
