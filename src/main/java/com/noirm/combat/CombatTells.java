package com.noirm.combat;

import com.noirm.bounty.Legendary;
import com.noirm.bounty.NinjaClass;
import com.noirm.entity.TailedBeast;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import org.joml.Vector3f;

/**
 * Enemy tells (the evasion wave, part 3): before a big blow a strong NPC flashes a readable warning, and its wind-up is
 * stretched to give a fair reaction window. White glint = parryable (guard, parry or dodge); red glint with a low hum =
 * unblockable (only a dodge). The data is the move's {@code tell} ({@link CombatMove.Tell}); moves without one get a
 * red {@link #GUARD_BREAK_TICKS} if they break guards, a white {@link #DEFAULT_TICKS} if they're heavy, none otherwise.
 */
public final class CombatTells {
    /** A heavy move's tell when its JSON has none. */
    public static final int DEFAULT_TICKS = 8;
    /** A guard-breaking move's tell when its JSON has none: red (unblockable), this long. */
    public static final int GUARD_BREAK_TICKS = 9;
    /** Fair reaction windows: a tell is never shorter or longer than this (after difficulty). */
    public static final int MIN_TICKS = 6, MAX_TICKS = 12;
    /** × the tell's ticks by difficulty: easy (and peaceful) gives more time, hard less. */
    public static final float EASY = 1.25f, NORMAL = 1f, HARD = 0.85f;

    private static final DustParticleOptions RED = new DustParticleOptions(new Vector3f(1f, 0.15f, 0.1f), 1.4f);

    private CombatTells() {}

    /** Does {@code entity} show tells: NPCs of class B or more, legends and tailed beasts (players never do). */
    public static boolean shows(LivingEntity entity) {
        if (entity instanceof Player) {
            return false;
        }
        return entity instanceof TailedBeast || Legendary.isLegendary(entity) || NinjaClass.of(entity).ordinal() >= NinjaClass.B.ordinal();
    }

    /** The tell {@code entity} shows before {@code move}, or null. */
    public static CombatMove.Tell tellFor(LivingEntity entity, CombatMove move) {
        if (!shows(entity)) {
            return null;
        }
        if (move.tell().isPresent()) {
            return move.tell().get().ticks() > 0 ? move.tell().get() : null;
        }
        if (move.hit().guardBreak()) {
            return new CombatMove.Tell(GUARD_BREAK_TICKS, CombatMove.Tell.Type.UNBLOCKABLE); // a guard can't stop it: say so
        }
        return move.hit().isHeavy() ? new CombatMove.Tell(DEFAULT_TICKS, CombatMove.Tell.Type.PARRYABLE) : null;
    }

    /** The tell's length on this world's difficulty, clamped to a fair window. */
    public static int ticks(LivingEntity entity, CombatMove.Tell tell) {
        Difficulty difficulty = entity.level().getDifficulty();
        float scale = switch (difficulty) {
            case PEACEFUL, EASY -> EASY;
            case HARD -> HARD;
            default -> NORMAL;
        };
        return Mth.clamp(Math.round(tell.ticks() * scale), MIN_TICKS, MAX_TICKS);
    }

    /** The glint at the striking hand, a ring and a sound; red and low for an unblockable blow. */
    static void show(LivingEntity entity, CombatMove.Tell tell) {
        if (!(entity.level() instanceof ServerLevel level)) {
            return;
        }
        Vec3 facing = Vec3.directionFromRotation(0, entity.getYHeadRot());
        Vec3 hand = entity.position().add(facing.scale(entity.getBbWidth() * 0.6 + 0.3)).add(0, entity.getBbHeight() * 0.72, 0);
        boolean red = tell.type() == CombatMove.Tell.Type.UNBLOCKABLE;
        if (red) {
            level.sendParticles(RED, hand.x, hand.y, hand.z, 10, 0.12, 0.12, 0.12, 0);
            level.sendParticles(ParticleTypes.FLAME, hand.x, hand.y, hand.z, 3, 0.05, 0.05, 0.05, 0.01);
            level.playSound(null, entity.getX(), entity.getY(), entity.getZ(), SoundEvents.EVOKER_PREPARE_ATTACK, SoundSource.HOSTILE, 0.7f, 0.7f);
        } else {
            level.sendParticles(ParticleTypes.END_ROD, hand.x, hand.y, hand.z, 4, 0.05, 0.05, 0.05, 0.01);
            level.sendParticles(ParticleTypes.FLASH, hand.x, hand.y, hand.z, 1, 0, 0, 0, 0);
            level.playSound(null, entity.getX(), entity.getY(), entity.getZ(), SoundEvents.NOTE_BLOCK_BELL.get(), SoundSource.HOSTILE, 0.5f, 1.9f);
        }
    }
}
