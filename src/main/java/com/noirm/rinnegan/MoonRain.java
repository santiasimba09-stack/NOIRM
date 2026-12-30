package com.noirm.rinnegan;

import com.noirm.regent.FallingStar;
import com.noirm.sound.NoirmSounds;
import com.noirm.star.StarMetal;
import com.noirm.vfx.Vfx;
import com.noirm.world.Destruction;
import com.noirm.world.Land;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;

import java.util.ArrayList;
import java.util.List;

/** A star has struck a moon where it hung (docs/WAVE_RINNEGAN_2.md, answer 29): the sky goes white, and then the moon rains down, over a wide piece of land. */
final class MoonRain {
    /** How far the pieces go, in radii of the moon; how many lumps at the most, and the small burning ones between them. */
    private static final float FAR = 5.5f;
    private static final int LUMPS = 24, SPARKS = 16;

    private MoonRain() {}

    /** {@code where} and {@code what}: the crust of the moon, from its middle at {@code heart}. */
    static void falls(ServerLevel level, LivingEntity by, Vec3 heart, float radius, float starRadius, Vec3 way, float power, List<BlockPos> where, List<BlockState> what) {
        RandomSource random = level.random;
        Rinnegan.near(level, heart, RinneStar.HEARD, new RinnePackets.Star(heart, radius + starRadius * 0.5f, RinnePackets.Star.MOON));
        Rinnegan.ripple(level, heart, radius, 260f, 70, 1.8f, 7f, 0xFFE2B0, 0);
        Rinnegan.ripple(level, heart, radius * 0.5f, 150f, 90, 1.2f, 4f, 0xD8CCFF, 0);
        Rinnegan.ripple(level, new Vec3(heart.x, ground(level, heart.x, heart.z) + 0.3, heart.z), 2f, 150f, 60, 0.8f, 4f, 0xFFD8B0, RinnePackets.Ripple.FLAT | RinnePackets.Ripple.DUST);
        Vfx.radial(level, Vfx.glow(0xFFE2A0, 0xE0501A, 2.2f, 0.1f, 60), heart, 90, 2.2);
        Vfx.radial(level, Vfx.shard(0x6E6258, 2f, 80), heart, 110, 2.0);
        Vfx.quake(level, heart, 1.2f, 240);
        List<BlockPos> dust = new ArrayList<>();
        List<BlockState> of = new ArrayList<>();
        for (int i = 0; i < where.size() && of.size() < 420; i += Math.max(1, where.size() / 420)) {
            dust.add(BlockPos.containing(heart).offset(where.get(i)));
            of.add(what.get(i));
        }
        if (!of.isEmpty()) {
            Rinnegan.near(level, heart, 300, RinnePackets.Blocks.away(heart, 2.6f, dust, of));
        }
        int lumps = where.isEmpty() ? 0 : Math.min(LUMPS, 9 + Math.round(radius * 0.6f));
        for (int i = 0; i < lumps; i++) {
            BlockPos core = where.get(random.nextInt(where.size()));
            double wide = 1.6 + random.nextFloat() * (radius * 0.10 + 0.9);
            List<BlockPos> its = new ArrayList<>();
            List<BlockState> blocks = new ArrayList<>();
            BlockPos pivot = BlockPos.containing(heart).offset(core);
            for (int k = 0; k < where.size() && its.size() < 150; k++) {
                if (where.get(k).distSqr(core) <= wide * wide) {
                    its.add(BlockPos.containing(heart).offset(where.get(k)));
                    blocks.add(what.get(k));
                }
            }
            // the heaviest go on the way the star was going; the rest everywhere, thinner the farther out
            float a = i * 2.39996f + random.nextFloat() * 0.7f;
            double far = radius * (0.8 + FAR * Math.sqrt((i + 0.5) / lumps)) * (0.8 + 0.4 * random.nextFloat());
            Vec3 at = heart.add(Mth.cos(a) * far + way.x * radius * 1.6, 0, Mth.sin(a) * far + way.z * radius * 1.6);
            int ticks = 44 + (int) (far * 0.32) + random.nextInt(26), waits = 1 + random.nextInt(14) + i / 2;
            RinneClock.later(level, waits, () -> lump(level, by, heart, pivot, its, blocks, at, ticks, (float) wide, power));
        }
        for (int i = 0; i < SPARKS; i++) {
            float a = random.nextFloat() * Mth.TWO_PI;
            double far = radius * (0.5 + FAR * 1.25 * Math.sqrt(random.nextFloat()));
            Vec3 at = new Vec3(heart.x + Mth.cos(a) * far, 0, heart.z + Mth.sin(a) * far);
            RinneClock.later(level, 20 + random.nextInt(120), () -> {
                if (Land.ready(level, BlockPos.containing(at))) {
                    FallingStar.call(level, by, at.add(0, ground(level, at.x, at.z), 0), false, 24 + level.random.nextInt(20));
                }
            });
        }
        RinneDread.under(level, by, new Vec3(heart.x, ground(level, heart.x, heart.z), heart.z), radius * FAR, 200, () -> heart);
    }

    private static double ground(ServerLevel level, double x, double z) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z));
    }

    private static void lump(ServerLevel level, LivingEntity by, Vec3 heart, BlockPos pivot, List<BlockPos> its, List<BlockState> blocks, Vec3 to, int ticks, float wide, float power) {
        if (its.isEmpty() || !Land.ready(level, BlockPos.containing(to))) {
            return;
        }
        Vec3 lands = new Vec3(to.x, ground(level, to.x, to.z), to.z);
        Rinnegan.near(level, lands, 300, RinnePackets.Hang.burning(heart, pivot, its, blocks, lands.add(0, 0.5, 0), ticks));
        RinneClock.later(level, ticks, () -> {
            Vec3 at = new Vec3(lands.x, ground(level, lands.x, lands.z), lands.z);
            GroundWave.strike(level, by != null && by.isAlive() ? by : null, at, 3.2f + wide * 1.7f, 0.42f * power);
            Vfx.explosion(level, at.add(0, 1, 0), new Vfx.Palette(0xFFF0C0, 0xFF7A20, 0x2A1810), wide * 1.5f);
            level.playSound(null, at.x, at.y, at.z, NoirmSounds.RINNE_STAR_BLAST.get(), SoundSource.PLAYERS, 3.4f, 1.25f + level.random.nextFloat() * 0.3f);
            RinneClock.later(level, 30, () -> rests(level, at, blocks, wide));
        });
    }

    /** What is left of a lump: a heap of what it was made of in the hole it made, and now and then something out of the star. */
    private static void rests(ServerLevel level, Vec3 at, List<BlockState> blocks, float wide) {
        if (!Destruction.enabled(level)) {
            return;
        }
        BlockPos middle = BlockPos.containing(at);
        for (int i = 0; i < blocks.size() / 2; i++) {
            double a = level.random.nextFloat() * Math.PI * 2, d = level.random.nextGaussian() * wide * 0.7;
            BlockPos.MutableBlockPos p = middle.offset((int) Math.round(Math.cos(a) * d), 4, (int) Math.round(Math.sin(a) * d)).mutable();
            for (int down = 0; down < 18 && level.getBlockState(p.below()).getCollisionShape(level, p.below()).isEmpty(); down++) {
                p.move(0, -1, 0);
            }
            if (level.getBlockState(p).canBeReplaced() && level.getFluidState(p).isEmpty()) {
                Destruction.lay(level, p, blocks.get(i));
            }
        }
        if (level.random.nextInt(5) == 0) {
            StarMetal.leave(level, middle, 1, 1);
        }
    }
}
