package com.noirm.dojutsu;

import com.noirm.combat.Struggle;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;

/**
 * Two Susanoo swing at each other in the same moment: the weapons lock over their users' heads, and it becomes a
 * {@link Struggle} (press attack, in rhythm). Whoever gives way has their giant cracked and is thrown back.
 */
public final class SusanooClash {
    private SusanooClash() {}

    /** {@code entity}'s blow is landing on {@code target}: do they lock? */
    static boolean meet(LivingEntity entity, LivingEntity target) {
        if (!Susanoo.isActive(target) || !Susanoo.swingsAt(target, entity) || !Susanoo.swingsAt(entity, target)) {
            return false;
        }
        Struggle struggle = Struggle.start(entity, target, Struggle.Kind.GIANT, bias(entity), bias(target), outcome -> {
            boolean tie = outcome == Struggle.Outcome.TIE;
            Susanoo.unlock(entity, tie ? Susanoo.CLASH_TIE : outcome == Struggle.Outcome.A_WINS ? 0 : Susanoo.CLASH_LOSS);
            Susanoo.unlock(target, tie ? Susanoo.CLASH_TIE : outcome == Struggle.Outcome.B_WINS ? 0 : Susanoo.CLASH_LOSS);
            if (!tie) {
                Susanoo.addXp(outcome == Struggle.Outcome.A_WINS ? entity : target, Susanoo.CLASH_XP);
            }
            end(entity, target);
        });
        if (struggle == null) {
            return false;
        }
        Susanoo.lock(entity);
        Susanoo.lock(target);
        return true;
    }

    /** A warrior outweighs a skeleton; whole outweighs cracked; eyes that never fade outweigh both. */
    private static float bias(LivingEntity entity) {
        int stage = Susanoo.stage(entity);
        return (stage >= Susanoo.MAX_STAGE ? 1.5f : 1f) * (0.6f + 0.4f * Susanoo.strength(entity) / Susanoo.STRENGTH[Math.max(1, stage)])
                * (Mangekyo.isEternal(entity) ? Mangekyo.ETERNAL_POWER : 1f);
    }

    /** What a clash looks and sounds like ({@code age} 0: as they meet). Called by {@code combat/CombatEffects}. */
    public static void effects(ServerLevel level, LivingEntity a, LivingEntity b, Vec3 at, int age, float meter) {
        Vfx.Palette pa = Susanoo.palette(Susanoo.colorOf(a)), pb = Susanoo.palette(Susanoo.colorOf(b));
        if (age == 0) {
            Vfx.flash(level, at, pa, 3f);
            Vfx.flash(level, at, pb, 2.2f);
            Vfx.shockwave(level, a.position().add(b.position()).scale(0.5), pa, 9f);
            Vfx.radial(level, Vfx.spark(0xFFFFFF, 0.3f, 14), at, 26, 0.7);
            Vfx.quake(level, at, 1f, 26);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.ANVIL_LAND, SoundSource.PLAYERS, 1.6f, 0.5f);
            level.playSound(null, at.x, at.y, at.z, SoundEvents.TRIDENT_THUNDER, SoundSource.PLAYERS, 0.7f, 1.3f);
            return;
        }
        // the point where they grind slides toward whoever is giving way
        Vec3 toB = b.position().subtract(a.position()).multiply(1, 0, 1).normalize();
        Vec3 point = at.add(toB.scale(meter * 1.4));
        Vfx.burst(level, Vfx.spark(pa.mid(), 0.32f, 9), point, 5, 0.25, 0.42);
        Vfx.burst(level, Vfx.spark(pb.mid(), 0.32f, 9), point, 5, 0.25, 0.42);
        Vfx.burst(level, Vfx.glow(0xFFFFFF, meter > 0 ? pa.mid() : pb.mid(), 0.9f, 0.2f, 5), point, 1, 0.1, 0);
        Vfx.quake(level, a.position(), 0.16f + 0.2f * Math.abs(meter), 6);
        if (age % 9 == 0) {
            Vfx.burst(level, Vfx.ring(age % 18 == 0 ? pa.mid() : pb.mid(), 3.4f, 9), a.position().add(b.position()).scale(0.5).add(0, 0.1, 0), 1, 0, 0);
            level.playSound(null, point.x, point.y, point.z, SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 1.1f, 0.5f + 0.3f * Math.abs(meter));
        }
    }

    private static void end(LivingEntity a, LivingEntity b) {
        if (a.level() instanceof ServerLevel level) {
            Vec3 at = a.position().add(b.position()).scale(0.5);
            Vfx.shockwave(level, at, Susanoo.palette(Susanoo.colorOf(a)), 8f);
            Vfx.quake(level, at, 0.9f, 22);
            level.playSound(null, at.x, at.y, at.z, NoirmSounds.SWING_HEAVY.get(), SoundSource.PLAYERS, 1.5f, 0.5f);
        }
    }
}
