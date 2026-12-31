package com.noirm.vfx;

import com.noirm.vfx.ink.Ink;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import com.noirm.registry.NoirmBlocks;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * Wood Release, the way the owner's references draw it (docs/ART_STYLE.md, "Wood Release ideas"):
 * raw grey-green wood, not glowing chakra. Everything that comes out of the ground throws up a
 * heavy skirt of dust, rock and splinters, and settles slowly; the only light is a faint green
 * pulse of chakra where the wood is born.
 *
 * <p>Budget: counts scale with size but stay capped; the client thins particles with distance
 * ({@code VfxParticle}). The big techniques call {@link #emerge} a few times a tick at most.
 */
public final class WoodVfx {
    public static final int DUST = 0x8C8572;
    public static final int DUST_DARK = 0x4E493C;
    public static final int ROCK = 0x4A4438;
    public static final int BARK = 0x7F8A68;
    public static final int BARK_DARK = 0x3A4230;
    /** The faint chakra green under new growth. */
    public static final int SAP = 0xC8FF8A;
    public static final int SAP_DEEP = 0x3F8A2A;

    private WoodVfx() {}

    /** A wood chunk (the Wood Release block breaking). */
    public static BlockParticleOption chunk() {
        return new BlockParticleOption(ParticleTypes.BLOCK, NoirmBlocks.MOKUTON_WOOD.get().defaultBlockState());
    }

    /** Heavy rolling dust that hangs in the air. */
    public static VfxOptions dust(float size, int life) {
        return new VfxOptions(VfxKind.SOOT, DUST, DUST_DARK, size, size * 2.4f, life, -0.0015f, 0.9f);
    }

    public static VfxOptions splinter(float size, int life) {
        return new VfxOptions(VfxKind.SHARD, BARK, BARK_DARK, size, size * 0.6f, life, 0.07f, 0.95f);
    }

    public static VfxOptions rock(float size, int life) {
        return new VfxOptions(VfxKind.SHARD, ROCK, 0x2A261E, size, size * 0.7f, life, 0.08f, 0.96f);
    }

    /**
     * Wood bursting out of the ground at {@code at} ({@code radius} wide): a pale-green pulse at
     * the root, rock and turf blown up, splinters, and a skirt of dust rolling out and rising slowly.
     * Strong first frame, slow decay. Shakes the camera for anything big.
     */
    public static void emerge(Level level, Vec3 at, float radius) {
        float r = Math.max(0.6f, Math.min(radius, 6f));
        Ink.of(InkKind.STONES, InkLook.EARTH).at(at).size(r).life(24 + (int) (r * 3)).near().send(level);
        Ink.of(InkKind.SKIRT, InkLook.SMOKE).at(at).size(r * 1.5).wide(1).life(28 + (int) (r * 4)).near().send(level);
        Ink.of(InkKind.SLIVERS, InkLook.WOOD).at(at.add(0, 0.4, 0)).size(r * 0.9).life(20).near().send(level);
        if (level instanceof ServerLevel server) {
            server.sendParticles(chunk(), at.x, at.y + 0.6, at.z, (int) (4 + r * 3), r * 0.3, 0.4, r * 0.3, 0.2);
        }
        if (r >= 1.5f) {
            Vfx.quake(level, at, Math.min(1.1f, r * 0.18f), r * 7);
        }
    }

    /** A trunk's rising tip: chips and dust thrown off as it pushes up. */
    public static void tip(Level level, Vec3 at, float size) {
        Vfx.burst(level, splinter(0.12f, 20), at, 2, size * 0.4, 0.08);
        if (level.random.nextInt(4) == 0) {
            Vfx.burst(level, dust(size * 0.5f, 26), at, 3, size * 0.3, 0.01);
        }
    }

    /** Wood breaking up and falling apart (a clone, the dragon, the colossus' limbs). */
    public static void crumble(Level level, Vec3 at, float size) {
        Ink.of(InkKind.SLIVERS, InkLook.WOOD).at(at).size(size * 0.7).life(18).near().send(level);
        Ink.of(InkKind.PUFF, InkLook.COLOR).edge(DUST).at(at).size(size * 0.8).life(26).near().send(level);
        if (level instanceof ServerLevel server) {
            server.sendParticles(chunk(), at.x, at.y, at.z, (int) (4 + size * 4), size * 0.4, size * 0.4, size * 0.4, 0.1);
        }
    }

    /** A crack of earth running along the ground from {@code from} to {@code to} (roots racing under it). */
    public static void rootLine(Level level, Vec3 from, Vec3 to) {
        double length = to.distanceTo(from);
        if (length < 0.1) {
            return;
        }
        for (double d = 0; d <= length; d += 1.6) {
            Ink.of(InkKind.STONES, InkLook.EARTH).at(from.lerp(to, d / length)).size(0.5).life(16).near().send(level);
        }
        Ink.of(InkKind.SKIRT, InkLook.SMOKE).at(to).size(1).wide(0.6).life(16).near().send(level);
    }

    /** Faint green motes drawn into the caster's clasped hands while the wood answers. */
    public static void gather(Level level, Vec3 hands) {
        Ink.of(InkKind.GATHER, InkLook.LEAVES).at(hands).size(0.35).wide(8).life(5).near().send(level);
    }
}
