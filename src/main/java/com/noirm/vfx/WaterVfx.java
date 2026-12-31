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
        level.sendParticles(ParticleTypes.BUBBLE, center.x, center.y, center.z, 4, radius * 0.4, radius * 0.4, radius * 0.4, 0.05);
    }

    /**
     * The leviathan: {@code body} is the path of its head over the last ticks (newest first). The head
     * is pale and bright with two white eyes and an open jaw of foam; the body thins toward the tail
     * and sheds spray.
     */
    public static void leviathan(ServerLevel level, List<Vec3> body, float scale) {
        if (body.isEmpty()) {
            return;
        }
        int n = body.size();
        for (int i = n - 1; i >= 1; i--) {
            float t = i / (float) n;
            float size = scale * (2.0f - t * 1.4f);
            Vec3 at = body.get(i);
            Vfx.one(level, Vfx.glow(i % 4 == 0 ? FOAM : SEA, DEEP, size, size * 0.7f, 4), at, Vec3.ZERO);
            // A second glow halfway to the next segment, so the body reads as one unbroken serpent.
            Vec3 mid = at.add(body.get(i - 1)).scale(0.5);
            Vfx.one(level, Vfx.glow(SEA, DEEP, size * 0.9f, size * 0.6f, 4), mid, Vec3.ZERO);
            if (i % 3 == 0) {
                Vfx.one(level, Vfx.glow(DEEP, ABYSS, size * 1.3f, size, 3), at, Vec3.ZERO);
                level.sendParticles(ParticleTypes.FALLING_WATER, at.x, at.y, at.z, 2, size * 0.3, size * 0.3, size * 0.3, 0);
            }
        }
        Vec3 head = body.get(0);
        Vec3 behind = body.size() > 1 ? body.get(1) : head.subtract(0, 1, 0);
        Vec3 dir = head.subtract(behind);
        dir = dir.lengthSqr() < 1e-6 ? new Vec3(0, 1, 0) : dir.normalize();
        Vec3 side = dir.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1e-6 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 up = side.cross(dir).normalize();
        float h = scale * 2.6f;
        // Skull and snout, the two eyes, the jaw of foam opening below.
        Vfx.one(level, Vfx.glow(FOAM, SEA, h, h * 0.8f, 3), head, Vec3.ZERO);
        Vfx.one(level, Vfx.glow(SEA, DEEP, h * 1.3f, h, 3), head.subtract(dir.scale(scale * 0.5)), Vec3.ZERO);
        Vfx.one(level, Vfx.glow(0xFFFFFF, FOAM, h * 0.28f, h * 0.22f, 3), head.add(side.scale(scale * 0.45)).add(up.scale(scale * 0.35)), Vec3.ZERO);
        Vfx.one(level, Vfx.glow(0xFFFFFF, FOAM, h * 0.28f, h * 0.22f, 3), head.subtract(side.scale(scale * 0.45)).add(up.scale(scale * 0.35)), Vec3.ZERO);
        Vec3 jaw = head.add(dir.scale(scale * 0.7)).subtract(up.scale(scale * 0.45));
        Vfx.one(level, Vfx.glow(FOAM, SEA, h * 0.6f, h * 0.3f, 3), jaw, dir.scale(0.05));
        for (int s = -1; s <= 1; s += 2) {
            Vec3 horn = head.subtract(dir.scale(scale * 0.4)).add(up.scale(scale * 0.8)).add(side.scale(s * scale * 0.5));
            Vfx.one(level, Vfx.spark(FOAM, scale * 0.5f, 5), horn, up.scale(0.04).subtract(dir.scale(0.06)));
        }
        level.sendParticles(ParticleTypes.SPLASH, head.x, head.y, head.z, 8, scale * 0.5, scale * 0.5, scale * 0.5, 0.1);
    }

    /** The crash: a column of water bursting up, two rings of foam rolling out, spray everywhere. */
    public static void crash(ServerLevel level, Vec3 at, float radius) {
        Ink.of(InkKind.SPLASH, InkLook.WATER).at(at).size(radius).life(26).send(level);
        Ink.of(InkKind.PILLAR, InkLook.WATER).at(at).size(radius * 2.2).wide(radius * 0.6).life(24).send(level);
        Ink.of(InkKind.SHOCK, InkLook.WATER).at(at).size(radius * 2).life(18).send(level);
        level.sendParticles(ParticleTypes.SPLASH, at.x, at.y + 0.5, at.z, 60, radius * 0.6, 0.6, radius * 0.6, 0.5);
        Vfx.quake(level, at, 1.0f, radius * 4);
    }
}
