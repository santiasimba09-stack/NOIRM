package com.noirm.combat;

import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.phys.Vec3;

import java.util.Iterator;
import java.util.List;

/**
 * The weight of a flood's last palm: the hitstop, burst and sound every flood ends on, and the Rock Smashing Fist's
 * throw, which holds its targets through the hitstop, carries them about 14 blocks and slams them into a wall met on
 * the way. The numbers stay with the style ({@link WaterStreamStyle#ULTIMATE_PUSH} and the rest).
 */
public final class WaterStreamLaunch {
    private WaterStreamLaunch() {
    }

    /**
     * The ultimate's last palm in flight: {@code target} is held still until {@code release} (the hitstop), then thrown
     * at {@code velocity}; until {@code until} a wall it runs into slams it.
     */
    static final class Launch {
        final LivingEntity target;
        final Vec3 velocity;
        final long release, until;
        final float slamDamage;
        boolean thrown;

        Launch(LivingEntity target, Vec3 velocity, long release, float slamDamage) {
            this.target = target;
            this.velocity = velocity;
            this.release = release;
            this.until = release + WaterStreamStyle.LAUNCH_TICKS;
            this.slamDamage = slamDamage;
        }
    }

    /**
     * The Rock Smashing Fist's last palm (after the engine's own knockback, through any guard): their balance breaks
     * outright and the flood carries them about 14 blocks, or slams them into the wall in the way.
     * {@code palmDamage}: what this palm dealt.
     */
    public static void ultimateLastPalm(LivingEntity attacker, CombatState state, LivingEntity target, CombatState targetState,
                                        float palmDamage) {
        CombatSystem.addPostureDamage(target, WaterStreamStyle.ULTIMATE_POSTURE);
        Vec3 away = target.position().subtract(attacker.position()).multiply(1, 0, 1);
        Vec3 dir = away.lengthSqr() < 1.0e-4 ? Vec3.directionFromRotation(0, attacker.getYHeadRot()) : away.normalize();
        float slam = palmDamage * WaterStreamStyle.ULTIMATE_SPLAT_PALMS;
        lastPalmWeight(attacker, state, target, targetState, WaterStreamStyle.ULTIMATE_HITSTOP, true);
        // a wall right behind them: the palm drives them into it now
        if (CombatSystem.wallSplat(attacker, target, targetState, slam, dir, 1.2)) {
            return;
        }
        // otherwise the world holds for the hitstop, then the flood carries them (tickLaunch); a wall met in flight slams
        double resist = target.getAttribute(Attributes.KNOCKBACK_RESISTANCE) == null ? 0.0
                : Mth.clamp(target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE), 0.0, 1.0);
        double keep = 1.0 - resist;
        Vec3 velocity = new Vec3(dir.x * WaterStreamStyle.ULTIMATE_PUSH * keep, WaterStreamStyle.ULTIMATE_LIFT * keep, dir.z * WaterStreamStyle.ULTIMATE_PUSH * keep);
        target.setDeltaMovement(0, Math.min(0, target.getDeltaMovement().y), 0);
        target.hurtMarked = true;
        List<Launch> launches = WaterStreamStyle.fight(state).launches;
        launches.removeIf(l -> l.target == target);
        launches.add(new Launch(target, velocity, attacker.level().getGameTime() + WaterStreamStyle.ULTIMATE_HITSTOP, slam));
    }

    /** The last palm's targets, every tick of the attacker: held through the hitstop, thrown, slammed into a wall met. */
    static void tickLaunch(LivingEntity attacker, CombatState state, long now) {
        WaterStreamStyle.Fight f = state.fight == null ? null : state.fight.styleStateIfPresent(WaterStreamStyle.Fight.class);
        if (f == null || f.launches.isEmpty()) {
            return;
        }
        for (Iterator<Launch> it = f.launches.iterator(); it.hasNext(); ) {
            if (!tickLaunch(attacker, it.next(), now)) {
                it.remove();
            }
        }
    }

    /** One target of the last palm; false once its flight is over. */
    private static boolean tickLaunch(LivingEntity attacker, Launch launch, long now) {
        LivingEntity target = launch.target;
        if (!target.isAlive() || target.level() != attacker.level() || now > launch.until) {
            return false;
        }
        if (now < launch.release) {
            target.setDeltaMovement(0, Math.min(0, target.getDeltaMovement().y), 0); // the world holds
            target.hurtMarked = true;
            return true;
        }
        if (!launch.thrown) {
            launch.thrown = true;
            target.setDeltaMovement(launch.velocity);
            target.hurtMarked = true;
            if (attacker.level() instanceof ServerLevel level) {
                Vfx.burst(level, Vfx.glow(WaterStreamStyle.PALETTE.accent(), WaterStreamStyle.PALETTE.mid(), 0.5f, 0.15f, 12),
                        target.position().add(0, target.getBbHeight() * 0.5, 0), 16, 0.4, 0.2);
            }
            return true;
        }
        if (target.horizontalCollision) {
            Vec3 dir = launch.velocity.multiply(1, 0, 1).normalize();
            BlockPos wall = CombatSystem.wallBehind(target, dir, 1.0);
            if (wall != null) {
                CombatSystem.splatInto(attacker, target, CombatStates.get(target), launch.slamDamage, wall);
            }
            return false;
        }
        if (now % 2 == 0 && attacker.level() instanceof ServerLevel level) {
            // the wake of the flood behind them
            Vfx.burst(level, Vfx.glow(WaterStreamStyle.PALETTE.mid(), WaterStreamStyle.PALETTE.edge(), 0.3f, 0.1f, 8),
                    target.position().add(0, target.getBbHeight() * 0.5, 0), 3, 0.2, 0.02);
        }
        return true;
    }

    /** Whether the ultimate's last palm is carrying someone right now (tests). */
    public static boolean launching(LivingEntity attacker) {
        CombatState state = CombatStates.getIfPresent(attacker);
        WaterStreamStyle.Fight f = state == null || state.fight == null ? null : state.fight.styleStateIfPresent(WaterStreamStyle.Fight.class);
        return f != null && !f.launches.isEmpty();
    }

    /** How many the ultimate's last palm is carrying right now (tests). */
    public static int launchCount(LivingEntity attacker) {
        CombatState state = CombatStates.getIfPresent(attacker);
        WaterStreamStyle.Fight f = state == null || state.fight == null ? null : state.fight.styleStateIfPresent(WaterStreamStyle.Fight.class);
        return f == null ? 0 : f.launches.size();
    }

    /** The last palm of a flood lands heavier than the rest: the world holds, the water bursts, the sound drops. */
    static void lastPalmWeight(LivingEntity attacker, CombatState state, LivingEntity target, CombatState targetState,
                               int hitstop, boolean ultimate) {
        CombatSystem.holdHitstop(attacker, state, target, targetState, Math.min(CombatSystem.MAX_HITSTOP, hitstop));
        if (attacker.level() instanceof ServerLevel level) {
            Vec3 at = target.position().add(0, target.getBbHeight() * 0.55, 0);
            Vfx.burst(level, Vfx.glow(WaterStreamStyle.PALETTE.core(), WaterStreamStyle.PALETTE.mid(), ultimate ? 0.6f : 0.4f, 0.2f, 14), at, ultimate ? 32 : 14,
                    ultimate ? 0.6 : 0.35, ultimate ? 0.14 : 0.08);
            if (ultimate) {
                Vfx.burst(level, Vfx.ring(WaterStreamStyle.PALETTE.accent(), 2.4f, 10), at, 1, 0, 0);
            }
            level.playSound(null, target.getX(), target.getY(), target.getZ(), SoundEvents.GENERIC_SPLASH, SoundSource.PLAYERS,
                    ultimate ? 1.2f : 0.8f, ultimate ? 0.6f : 0.9f);
            level.playSound(null, target.getX(), target.getY(), target.getZ(), NoirmSounds.SWING_HEAVY.get(),
                    SoundSource.PLAYERS, 1.0f, ultimate ? 0.7f : 0.9f);
        }
    }
}
