package com.noirm.workout;

import com.noirm.combat.CombatEffects;
import com.noirm.entity.MasterNinja;
import com.noirm.entity.ShadowClone;
import com.noirm.entity.SparringNinja;
import com.noirm.workout.Exercise.Part;
import java.util.Comparator;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;

/** Somebody at your side: the last repetition with their help, and blows on a body that learns to bear them. */
public final class Partner {
    public static final double NEAR = 5;

    private Partner() {}

    /** Whoever trains with them: their crew, a master, their own shadow clone, another player. */
    public static LivingEntity of(Player player) {
        return player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(NEAR, 2, NEAR), e -> e != player && e.isAlive()
                        && (e instanceof ShadowClone c ? c.ownerEntity() == player : e instanceof MasterNinja || e instanceof SparringNinja n && com.noirm.ally.Crew.sameSide(player, n) || e instanceof Player p && !p.isSpectator()))
                .stream().min(Comparator.comparingDouble(e -> e.distanceToSqr(player))).orElse(null);
    }

    /** Nothing left, and somebody there: one more, together. Once a set. */
    static boolean oneMore(ServerPlayer player, Workouts.Session s) {
        LivingEntity who = s.helped || s.set < 2 || s.exercise.kind() != Exercise.Kind.REPS ? null : of(player);
        if (who == null) {
            return false;
        }
        s.helped = true;
        s.effort = Math.max(0f, 1f - 1.6f / Math.max(2, s.possible()));
        s.lastRep = player.level().getGameTime();
        look(who, player);
        player.displayClientMessage(Component.translatable("message.noirm.partner.more." + player.getRandom().nextInt(4), who.getDisplayName()).withStyle(ChatFormatting.GOLD), true);
        player.level().playSound(null, who.blockPosition(), SoundEvents.NOTE_BLOCK_BASEDRUM.value(), SoundSource.PLAYERS, 1.2f, 0.7f);
        for (Part p : s.exercise.parts().keySet()) {
            Gains.work(player, p.key(), 3f);
        }
        return true;
    }

    /** A blow into the belly, on the beat. {@code quality} below 0.35: they weren't ready. */
    static void strikes(ServerPlayer player, float quality) {
        LivingEntity who = of(player);
        if (who == null) {
            Workouts.end(player, false);
            return;
        }
        ServerLevel level = player.serverLevel();
        look(who, player);
        Vec3 front = Vec3.directionFromRotation(0, player.yBodyRot);
        if (who instanceof SparringNinja n) { // before them, an arm's length away
            Vec3 at = player.position().add(front.scale(1.35));
            if (who.position().distanceToSqr(at) > 1.2) {
                n.getNavigation().moveTo(at.x, at.y, at.z, 1.1);
            }
        }
        var move = com.noirm.combat.CombatData.move(com.noirm.Noirm.id("strong_fist/straight"));
        if (move != null) {
            move.animation().ifPresent(a -> CombatEffects.play(who, a, 14));
        }
        Vec3 belly = player.position().add(0, 1.05, 0).add(front.scale(0.3));
        boolean ready = quality >= 0.35f;
        level.sendParticles(ready ? ParticleTypes.CRIT : ParticleTypes.POOF, belly.x, belly.y, belly.z, ready ? 5 : 3, 0.1, 0.1, 0.1, 0.12);
        level.playSound(null, player.blockPosition(), ready ? SoundEvents.PLAYER_ATTACK_STRONG : SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.PLAYERS, 0.8f, ready ? 0.7f + 0.2f * quality : 0.6f);
        if (!ready && player.getHealth() > player.getMaxHealth() * 0.3f) {
            player.hurt(player.damageSources().generic(), player.getMaxHealth() * 0.02f);
        }
    }

    private static void look(LivingEntity who, LivingEntity at) {
        if (who instanceof Player) {
            return;
        }
        who.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, at.getEyePosition());
        who.yBodyRot = who.getYRot();
    }
}
