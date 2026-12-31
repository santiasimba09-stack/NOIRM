package com.noirm.vfx;

import com.noirm.vfx.ink.Ink;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import com.noirm.clan.Nature;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;

/**
 * The look of the two basic natures this wave fills out (docs/CHAKRA_WAVE.md, Part 1):
 * <ul>
 *   <li><b>Wind</b>: pale grey-white crescents with a bright leading edge, visible rings of
 *       pressure, and grey dust kicked up wherever the air passes. A thin grey smoke behind each
 *       crescent keeps it readable against a bright sky.</li>
 *   <li><b>Earth</b>: heavy rock, dust and debris. Slow, weighty motion: dust that billows and
 *       hangs, chunks that arc and fall, the ground's own blocks thrown up.</li>
 * </ul>
 * Works on both sides, like {@link Vfx}.
 */
public final class WindEarthVfx {
    // Wind
    public static final int WIND_WHITE = 0xFFFFFF;
    public static final int WIND_PALE = 0xDCE6EA;
    public static final int WIND_GREY = 0x8C989E;
    public static final int WIND_DUST = 0xA6A8A6;
    // Earth
    public static final int ROCK_DARK = 0x2A221C;
    public static final int ROCK = 0x5E5040;
    public static final int EARTH_DUST = 0x8E7E66;
    public static final int EARTH_DUST_LIGHT = 0xB8A88E;

    private WindEarthVfx() {}

    // ================================================================ Wind

    /** Grey smoke that keeps wind readable on a bright day. */
    public static VfxOptions windSmoke(float size, int life) {
        return new VfxOptions(VfxKind.SMOKE, WIND_GREY, 0xC8D0D4, size, size * 1.8f, life, -0.002f, 0.88f);
    }

    /** Dust kicked up off the ground by the wind. */
    public static VfxOptions windDust(float size, int life) {
        return new VfxOptions(VfxKind.SOOT, WIND_DUST, 0xD4D6D4, size, size * 2f, life, -0.001f, 0.86f);
    }

    /**
     * A crescent blade of air at {@code center}, flying along {@code dir}, {@code width} from tip
     * to tip: a bright leading edge thickest in the middle, tips swept back, a grey wake.
     */
    public static void crescent(Level level, Vec3 center, Vec3 dir, double width, Vec3 velocity) {
        Ink.of(InkKind.BLADE, InkLook.WIND).at(center).to(center.add(velocity.lengthSqr() < 1e-4 ? dir.scale(0.6) : velocity.scale(8))).wide(width).life(8).near().send(level);
    }

    /**
     * A ring of pressure: points around {@code axis} at {@code radius}, flying outward, so the ring
     * visibly swells and thins out.
     */
    public static void pressureRing(Level level, Vec3 center, Vec3 axis, double radius, double expand, int life) {
        Ink.of(InkKind.RINGS, InkLook.WIND).at(center).along(axis.lengthSqr() < 1e-6 ? new Vec3(0, 1, 0) : axis).size(radius + expand * life).wide(radius).life(life).near().send(level);
    }

    /** Dust skirting outward over the ground (a gust landing, a tornado's foot). */
    public static void dustSkirt(Level level, Vec3 at, float r, int count) {
        Ink.of(InkKind.SKIRT, InkLook.SMOKE).at(at).size(r * 1.1).wide(Math.min(1, 0.3 + count * 0.04)).life(18 + (int) (r * 3)).near().send(level);
    }

    /**
     * One tick of a tornado at {@code base}: a funnel of crescents whirling round (wider at the top),
     * grey dust and the ground's own blocks dragged up, a ring of dust at its foot.
     */
    public static void tornado(Level level, Vec3 base, double radius, double height, long tick) {
        Ink.of(InkKind.WHIRL, InkLook.WIND).at(base).size(height).wide(radius).life(6).near().send(level);
        if (level instanceof ServerLevel server && tick % 6 == 0) {
            BlockState ground = groundBlock(server, base);
            server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), base.x, base.y + 0.5, base.z, 6, radius * 0.5, 0.3, radius * 0.5, 0.2);
        }
    }


    /** A vortex wrapping a body (Gale Wall): crescents racing round it at {@code radius}. */
    public static void windWall(Level level, Vec3 feet, double radius, double height, long tick) {
        Ink.of(InkKind.WHIRL, InkLook.WIND).at(feet).size(height).wide(radius).life(6).near().send(level);
    }

    // ================================================================ Earth

    public static VfxOptions earthDust(float size, int life) {
        return new VfxOptions(VfxKind.SOOT, EARTH_DUST, EARTH_DUST_LIGHT, size, size * 2.2f, life, -0.0015f, 0.9f);
    }

    /** A chunk of rock flying: falls heavily. */
    public static VfxOptions rock(float size, int life) {
        return new VfxOptions(VfxKind.SHARD, ROCK, ROCK_DARK, size, size * 0.8f, life, 0.09f, 0.97f);
    }

    /** The block under {@code at} (or packed mud), for block-chunk particles. */
    public static BlockState groundBlock(ServerLevel level, Vec3 at) {
        BlockPos pos = BlockPos.containing(at);
        for (int i = 0; i < 3; i++) {
            BlockState state = level.getBlockState(pos.below(i));
            if (!state.isAir() && state.getFluidState().isEmpty()) {
                return state;
            }
        }
        return Blocks.PACKED_MUD.defaultBlockState();
    }

    /**
     * The ground bursting at {@code at} with strength {@code r}: chunks of the ground's own block,
     * rocks arcing out and falling, a heavy billow of dust that hangs, a ring.
     */
    public static void groundBurst(Level level, Vec3 at, float r) {
        Ink.of(InkKind.STONES, InkLook.EARTH).at(at).size(r).life(22 + (int) (r * 3)).near().send(level);
        Ink.of(InkKind.SKIRT, InkLook.SMOKE).at(at).size(r * 1.4).wide(0.9).life(22 + (int) (r * 4)).near().send(level);
        if (level instanceof ServerLevel server) {
            BlockState ground = groundBlock(server, at);
            server.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground), at.x, at.y + 0.3, at.z, (int) (8 + r * 6),
                    r * 0.4, 0.2, r * 0.4, 0.25);
        }
    }

    /** A rock mass's surface churning (a hound's head, a boulder): dark billows and chips. */
    public static void rockMass(Level level, Vec3 at, Vec3 motion, float size) {
        Ink.of(InkKind.STONES, InkLook.EARTH).at(at).size(size * 0.6).life(14).near().send(level);
    }

    /** Heavy rock rings pressing down around a body (Added-Weight Rock). */
    public static void weightRings(Level level, Vec3 feet, double width, double height) {
        Ink.of(InkKind.HOOP, InkLook.EARTH).at(feet.add(0, height * 0.6, 0)).size(width).wide(0.14).life(12).near().send(level);
    }

    // ================================================================ projectile trails

}
