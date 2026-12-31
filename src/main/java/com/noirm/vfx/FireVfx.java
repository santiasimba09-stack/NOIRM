package com.noirm.vfx;

import com.noirm.vfx.ink.Ink;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Fire release, the way the owner's references draw it (docs/ART_STYLE.md, "Jutsu effects"):
 * big layered <b>cellular</b> flame masses (yellow-white veins between orange cells, deep red
 * edges, a dark smoky rim), tongues curling up off them, ash and embers drifting, and blasts that
 * throw dust and rock.
 *
 * <p>The flame sprites carry their own colours ({@code tools/vfxgen/gen_particles.py}); a tint of
 * white keeps them as drawn, and each cell darkens toward smoke as it dies. Works on both sides
 * like {@link Vfx}: projectile trails call it on the client, impacts on the server.
 *
 * <p>Budget: the options below are made once; trails spawn a handful of particles a tick, and the
 * client thins them out with distance ({@code VfxParticle}).
 */
public final class FireVfx {
    /** A flame cell's colour as it dies: the fire cools to a dark smoky red. */
    private static final int COOLED = 0x6A2412;
    private static final int EMBER = 0xFFB030;
    private static final int SMOKE_DARK = 0x1E120E;
    private static final int ASH_GREY = 0x5A5450;
    private static final int DUST = 0x8A7A62;
    private static final int GLOW_HOT = 0xFFF2C0;
    private static final int GLOW_ORANGE = 0xFF6A10;

    private FireVfx() {}

    /** Just above the first solid ground at or below {@code at} (up to {@code depth} blocks down), for light pooling on the floor. */
    public static Vec3 floorBelow(Level level, Vec3 at, int depth) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(Math.floor(at.x), Math.floor(at.y + 0.01), Math.floor(at.z));
        for (int i = 0; i <= depth; i++) {
            BlockState below = level.getBlockState(pos.below());
            if (!below.getCollisionShape(level, pos.below()).isEmpty()) {
                return new Vec3(at.x, pos.getY() + 0.03, at.z);
            }
            pos.move(0, -1, 0);
        }
        return new Vec3(at.x, Math.floor(at.y + 0.01) + 0.03, at.z);
    }

    // ---------------------------------------------------------------- building blocks

    /** A cellular flame mass of {@code size} that lives {@code life} ticks and drifts with {@code gravity} (negative rises). */
    public static VfxOptions cell(float size, float endSize, int life, float gravity) {
        return new VfxOptions(VfxKind.FLAME, 0xFFFFFF, COOLED, size, endSize, life, gravity, 0.92f);
    }

    /** A cell that keeps its speed exactly (drag 1): it travels with a projectile it was given the velocity of. */
    public static VfxOptions riding(float size, float endSize, int life) {
        return new VfxOptions(VfxKind.FLAME, 0xFFFFFF, 0xFFD8B0, size, endSize, life, 0f, 1f);
    }

    /** A flame tongue licking up. */
    public static VfxOptions tongue(float size, int life) {
        return new VfxOptions(VfxKind.TONGUE, 0xFFFFFF, COOLED, size, size * 0.5f, life, -0.03f, 0.9f);
    }

    public static VfxOptions ember(int life) {
        return new VfxOptions(VfxKind.SPARK, 0xFFF0B0, EMBER, 0.09f, 0.03f, life, -0.006f, 0.96f);
    }

    public static VfxOptions ash(int life) {
        return new VfxOptions(VfxKind.ASH, ASH_GREY, 0x2A2624, 0.07f, 0.05f, life, 0.004f, 0.95f);
    }

    public static VfxOptions darkSmoke(float size, int life) {
        return new VfxOptions(VfxKind.SOOT, SMOKE_DARK, 0x4A4440, size, size * 2.0f, life, -0.006f, 0.93f);
    }

    /** A soft hot light behind the cells, so the mass glows. */
    public static VfxOptions heat(float size, int life) {
        return new VfxOptions(VfxKind.GLOW, GLOW_HOT, GLOW_ORANGE, size, size * 0.6f, life, 0f, 0.9f);
    }

    // ---------------------------------------------------------------- shapes





    /**
     * A fire blast of {@code radius}: a white-hot flash, a ball of flame cells bursting outward,
     * tongues thrown up, a shockwave ring with a skirt of dust, rock and splinters flying,
     * a column of dark smoke, embers and ash drifting down after.
     */
    public static void blast(Level level, Vec3 at, float radius) {
        float r = Math.max(0.8f, radius);
        Ink.of(InkKind.BLAST, InkLook.FIRE).at(at).size(r).life((int) (24 + r * 9)).near().send(level);
        for (int i = 0; i < 6 + r * 3; i++) {
            Vfx.one(level, ember(30 + level.random.nextInt(25)), at, new Vec3(level.random.nextGaussian() * 0.12 * r, 0.1 + level.random.nextDouble() * 0.12 * r, level.random.nextGaussian() * 0.12 * r));
        }
        if (r >= 2.5f) {
            Vfx.quake(level, at, Math.min(1.2f, r * 0.15f), r * 6);
        }
    }

    /** Dust skirting out along the ground and chunks of the ground itself flying (a shockwave's debris). */
    public static void groundDebris(Level level, Vec3 at, float r) {
        Ink.of(InkKind.STONES, InkLook.EARTH).at(at).size(r * 0.8).life(20 + (int) (r * 2)).near().send(level);
        Ink.of(InkKind.SKIRT, InkLook.SMOKE).at(at).size(r * 1.1).wide(0.8).life(20 + (int) (r * 3)).near().send(level);
    }

    /**
     * One tick of fire pouring out along {@code dir} (Fire Stream): flame cells flying out and
     * swelling, tongues off the sides, smoke and ash at the far end.
     */
    public static void stream(Level level, Vec3 from, Vec3 dir, double range) {
        Ink.of(InkKind.JET, InkLook.FIRE).at(from.add(dir.scale(0.45))).to(from.add(dir.scale(range))).size(0.55 + range * 0.13).life(5).near().send(level);
        Vec3 end = from.add(dir.scale(range));
        Vfx.one(level, ember(24), end, dir.scale(0.1).add(level.random.nextGaussian() * 0.08, 0.1, level.random.nextGaussian() * 0.08));
    }

    /**
     * One slice of a wall of fire {@code height} tall at {@code base} (Great Fire Annihilation,
     * Majestic Destroyer Flame): stacked flame cells, tongues licking off the top, smoke above.
     * Sent as a few batched packets, not one per particle.
     */
    public static void wallSlice(Level level, Vec3 base, double height, Vec3 dir, float thickness) {
        Ink.of(InkKind.FLAME_ROW, InkLook.FIRE).at(base).along(dir).size(thickness).wide(2.4 + thickness).power(height).life(6).near().send(level);
    }

    /** One tick of burning ground (oil still on fire): tongues and small cells sprouting from it. */
    public static void burningGround(Level level, Vec3 center, float radius) {
        Ink.of(InkKind.FLAMES, InkLook.FIRE).at(center).size(radius).life(6).near().send(level);
        if (level.random.nextInt(3) == 0) {
            Vfx.one(level, ember(26), center.add(level.random.nextGaussian() * radius * 0.5, 0.4, level.random.nextGaussian() * radius * 0.5), new Vec3(0, 0.08, 0));
        }
    }

    /** One tick of an ash cloud (Burning Ash): thick grey smoke, flakes fluttering, a few live embers in it. */
    public static void ashCloud(Level level, Vec3 center, float radius) {
        if (level.getGameTime() % 5 == 0) {
            Ink.of(InkKind.PUFF, InkLook.SMOKE).at(center).size(radius).life(34).send(level);
        }
        Vfx.burst(level, ash(40), center, 4, radius * 0.55, 0.03);
        Vfx.burst(level, ember(16), center, 1, radius * 0.5, 0.02);
    }

    /** The ash cloud catching: flame racing through the whole volume at once. */
    public static void ashIgnite(Level level, Vec3 center, float radius) {
        for (int i = 0; i < 5; i++) { // it catches from one side to the other
            Vec3 off = new Vec3(level.random.nextGaussian(), level.random.nextGaussian() * 0.4, level.random.nextGaussian()).scale(radius * 0.42);
            Ink.of(InkKind.BLAST, InkLook.EXPLOSION).at(center.add(off)).size(radius * 0.5).power(-1).life(22 + i * 3).send(level);
        }
        blast(level, center, radius * 0.9f);
    }
}
