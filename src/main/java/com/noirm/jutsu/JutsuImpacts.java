package com.noirm.jutsu;

import com.noirm.clan.Nature;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.FireVfx;
import com.noirm.vfx.KekkeiVfxA;
import com.noirm.vfx.LightningVfx;
import com.noirm.vfx.Vfx;
import com.noirm.vfx.ink.Ink;
import com.noirm.vfx.ink.InkKind;
import com.noirm.vfx.ink.InkLook;
import com.noirm.world.Destruction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.phys.Vec3;

/** How a jutsu of each nature lands (docs/WAVE_CHAKRA_LOOKS.md): what is seen, what it does to the ground, what is heard. */
public final class JutsuImpacts {
    private JutsuImpacts() {}

    /** A big one, with its marks on the ground. {@code damage} sets how hard the ground is hit. */
    static void land(ServerLevel level, Nature nature, Vec3 at, Vec3 way, float radius, float damage) {
        Arts.parts(level, at.subtract(way.lengthSqr() < 1e-6 ? Vec3.ZERO : way.normalize().scale(0.4)), way, InkLook.of(nature), 0.35 + Math.min(1.2, radius * 0.16));
        burst(level, nature, at, radius);
        Destruction.natureImpact(level, at, way, nature, radius, Math.max(0.5f, damage / 8f));
        level.playSound(null, at.x, at.y, at.z, NoirmSounds.forNature(nature, NoirmSounds.Kind.IMPACT), SoundSource.PLAYERS, 0.8f + radius * 0.1f, 1.15f - Math.min(0.3f, radius * 0.04f));
    }

    /** Only what is seen. */
    /** What isn't of a nature's making: bees that close over someone, bones that go in. False: it lands like its nature. */
    static boolean own(ServerLevel level, JutsuProjectile.Look look, Vec3 at, Vec3 way) {
        if (look == JutsuProjectile.Look.BEES) {
            Ink.of(InkKind.MASS, InkLook.BEES).at(at).size(0.9).wide(0.9).life(44).send(level);
            return true;
        }
        if (look == JutsuProjectile.Look.BONE) {
            Ink.of(InkKind.FLASH, InkLook.BONE).at(at).size(0.45).life(5).near().send(level);
            Ink.of(InkKind.SLIVERS, InkLook.BONE).at(at).size(0.4).life(14).near().send(level);
            return true;
        }
        return false;
    }

    public static void burst(ServerLevel level, Nature nature, Vec3 at, float r) {
        if (nature == null) {
            Vfx.explosion(level, at, Vfx.NEUTRAL, r);
            return;
        }
        InkLook look = InkLook.of(nature);
        Vec3 floor = FireVfx.floorBelow(level, at, 4);
        switch (nature) {
            case FIRE -> FireVfx.blast(level, at, r);
            case WATER -> { // it stands up in a crown, falls, and runs out over the ground
                Ink.of(InkKind.SPLASH, look).at(floor).size(r * 0.95).life(18 + (int) (r * 3)).near().send(level);
                Ink.of(InkKind.BLAST, look).at(at).size(r * 0.7).power(-1).life(14 + (int) (r * 2)).near().send(level);
                Ink.of(InkKind.POOL, look).at(floor).size(r * 1.1).life(30).near().send(level);
                quake(level, at, r);
            }
            case LIGHTNING, STORM -> {
                Ink.of(InkKind.FLASH, look).at(at).size(r * 0.8).life(8).near().send(level);
                Ink.of(InkKind.FORKS, look).at(floor).size(r * 1.4).wide(5 + r * 1.5).life(14).near().send(level);
                Ink.of(InkKind.SKIRT, InkLook.SMOKE).at(floor).size(r).wide(0.7).life(20).near().send(level);
                Ink.of(InkKind.STONES, InkLook.EARTH).at(floor).size(r * 0.6).life(20).near().send(level);
                quake(level, at, r);
            }
            case WIND -> { // cuts flying apart in every direction, and the air pushed away
                Ink.of(InkKind.RINGS, look).at(at).along(new Vec3(0, 1, 0)).wide(r * 0.3).size(r * 1.7).life(12).near().send(level);
                for (int i = 0; i < 4 + (int) r; i++) {
                    double g = (i + level.random.nextDouble()) / (4 + (int) r) * Math.PI * 2, up = level.random.nextGaussian() * 0.35;
                    Vec3 out = new Vec3(Math.cos(g), up, Math.sin(g)).scale(r);
                    Vec3 across = new Vec3(-Math.sin(g), level.random.nextGaussian() * 0.8, Math.cos(g)).normalize().scale(r * 0.7);
                    Ink.of(InkKind.CUT, look).at(at.add(out).subtract(across)).to(at.add(out).add(across)).size(0.16 + r * 0.03).life(9 + i % 3).send(level);
                }
                Ink.of(InkKind.SKIRT, InkLook.SMOKE).at(floor).size(r * 1.3).wide(0.9).life(24).near().send(level);
                quake(level, at, r * 0.7f);
            }
            case EARTH -> {
                Ink.of(InkKind.STONES, look).at(at).size(r).life(24 + (int) (r * 3)).near().send(level);
                Ink.of(InkKind.SPIKES, look).at(floor).size(0.5 + r * 0.45).wide(r * 0.8).life(26).near().send(level);
                Ink.of(InkKind.SKIRT, InkLook.SMOKE).at(floor).size(r * 1.5).wide(1).life(30 + (int) (r * 3)).near().send(level);
                quake(level, at, r * 1.3f);
            }
            case WOOD -> {
                Ink.of(InkKind.SLIVERS, look).at(at).size(r).life(24).near().send(level);
                Ink.of(InkKind.SKIRT, InkLook.SMOKE).at(floor).size(r * 1.3).wide(0.9).life(28).near().send(level);
                quake(level, at, r);
            }
            case ICE, LAVA, BOIL, EXPLOSION -> KekkeiVfxA.impact(level, nature, at, r);
            case MAGNET -> {
                Ink.of(InkKind.SPLASH, look).at(floor).size(r).life(22).near().send(level);
                Ink.of(InkKind.SPIKES, look).at(floor).size(0.6 + r * 0.5).wide(r * 0.7).life(24).near().send(level);
                quake(level, at, r);
            }
            case DUST -> {
                Ink.of(InkKind.CUBE, look).at(at).size(r * 1.5).life(20).near().send(level);
                quake(level, at, r);
            }
            default -> Vfx.explosion(level, at, Vfx.palette(nature), r);
        }
        if (nature == Nature.LIGHTNING) {
            LightningVfx.pool(level, at, r * 1.3f, 10);
        }
    }

    private static void quake(ServerLevel level, Vec3 at, float r) {
        if (r >= 2.5f) {
            Vfx.quake(level, at, Math.min(1.2f, r * 0.14f), r * 4);
        }
    }
}
