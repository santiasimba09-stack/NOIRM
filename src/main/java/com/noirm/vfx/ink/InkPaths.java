package com.noirm.vfx.ink;

import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;

/** The way a drawn beast flies ({@link InkKind#DRAGON}, {@link InkKind#SHARK}): the client draws it there, the server hits there. */
public final class InkPaths {
    /** The share of its time it takes to arrive; the rest it comes apart. */
    public static final float FLIES = 0.7f;

    private InkPaths() {}

    /** Where a root or trunk ({@link InkKind#ROOT}) runs, {@code k} of its way from {@code at} to {@code to}. */
    public static Vec3 root(Vec3 at, Vec3 to, double k, double thick, double bend, double seed) {
        Vec3 way = to.subtract(at), side = way.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : side.normalize();
        double swing = Math.min(way.length() * 0.07, thick * 1.5) * Math.min(1, k * 3);
        return at.add(way.scale(k)).add(0, Math.sin(k * Math.PI * 0.86) * bend, 0).add(side.scale(Math.sin(k * 7.3 + seed) * swing)).add(side.cross(way.normalize()).scale(Math.cos(k * 6.1 + seed * 1.7) * swing));
    }

    /** How thick it is there. */
    public static double rootThick(double k, double thick) {
        return thick * (1 - 0.8 * Math.pow(k, 1.25)) * (1 + 0.75 * Math.max(0, 1 - k * 7));
    }

    /** What the client makes of an effect's seed. */
    public static float seed(int asked) {
        return (asked & 0x7FFF) * 0.37f % 97f;
    }

    /** How far along its way the head is, 0-1 (a little over 1 at the end), {@code age} of {@code life} ticks in. */
    public static float head(float age, float life) {
        float u = Mth.clamp(age / (life * FLIES), 0, 1);
        return (float) (1.12 * u * u * (3 - 2 * u) * 0.5 + 1.12 * u * 0.5);
    }

    /** The share of its time a wave rolls; the rest it breaks. */
    public static final float ROLLS = 0.82f;

    /** How far along its way a rolling wave is, 0-1. */
    public static float wave(float age, float life) {
        float k = Mth.clamp(age / (life * ROLLS), 0, 1);
        return k * (2 - k) * 0.35f + k * 0.65f;
    }

    /** Up out of the ground in a coil, over the top, down on the target. {@code k}: how far along, {@code size} its head. */
    public static Vec3 beast(Vec3 at, Vec3 to, float k, float age, float seed, float size, boolean shark) {
        Vec3 way = to.subtract(at), flat = new Vec3(way.x, 0, way.z);
        double len = flat.length();
        if (len < 1.5 && !shark) { // it hunts what stands where it rises: up round it in a spiral, over, straight down
            double g = seed + Math.min(k, 0.75f) * 11, r = size * 2 * Math.sin(Math.min(1, k * 1.25) * Math.PI) * (0.6 + 0.4 * k);
            return new Vec3(at.x + Math.cos(g) * r, Mth.lerp(k, at.y, to.y) + Math.sin(Math.pow(k, 0.85) * Math.PI) * size * 6.5, at.z + Math.sin(g) * r);
        }
        Vec3 ahead = len < 1e-3 ? new Vec3(0, 0, 1) : flat.scale(1 / len), side = new Vec3(-ahead.z, 0, ahead.x);
        double rise = shark ? size * 1.5 : Math.min(Math.max(4.5, len * 0.6), size * 7);
        double go = shark ? k : Math.pow(k, 1.7), up = Math.sin(Math.pow(k, 0.62) * Math.PI) * rise;
        double coil = shark ? 0 : Math.sin(k * 9.5 + seed) * size * 2.3 * (1 - k) * Math.min(1, k * 5) + Math.sin(k * 14 - age * 0.35) * size * 0.35 * (1 - k);
        return new Vec3(at.x + ahead.x * len * go + side.x * coil, Mth.lerp(k, at.y, to.y) + up, at.z + ahead.z * len * go + side.z * coil);
    }
}
