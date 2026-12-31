package com.noirm.jutsu;

import com.noirm.combat.CombatSystem;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Substitution Jutsu: for a moment after casting, the next hit lands on a log instead and you
 * reappear behind the attacker, who is briefly thrown off.
 */
public final class Substitution {
    private static final Map<LivingEntity, Long> ARMED_UNTIL = new WeakHashMap<>();
    private static final int ATTACKER_STUN = 12;

    private Substitution() {}

    public static void arm(LivingEntity entity, int ticks) {
        ARMED_UNTIL.put(entity, entity.level().getGameTime() + ticks);
    }

    public static boolean isArmed(LivingEntity entity) {
        Long until = ARMED_UNTIL.get(entity);
        return until != null && entity.level().getGameTime() <= until;
    }

    public static final net.minecraft.resources.ResourceLocation ID = com.noirm.Noirm.id("universal/substitution");
    /** Further off than this there is nobody to appear behind. */
    private static final double ESCAPE_REACH = 24.0;

    /**
     * The dodge key right after a blow landed: the body they hit was a log all along. Costs the jutsu's chakra and starts its rest. False if it can't be
     * done now.
     */
    public static boolean escape(LivingEntity entity) {
        LivingEntity attacker = entity.getLastHurtByMob();
        if (attacker == null || !attacker.isAlive() || attacker.distanceTo(entity) > ESCAPE_REACH || com.noirm.rinnegan.RinneArts.drawn(entity)
                || !JutsuCaster.castAsEvasion(entity, ID, false)) {
            return false;
        }
        arm(entity, 2);
        return trySubstitute(entity, attacker);
    }

    /** If armed, dodges this hit by swapping with a log. Returns true if the hit is avoided. */
    public static boolean trySubstitute(LivingEntity target, Entity attacker) {
        if (com.noirm.rinnegan.RinneArts.drawn(target)) {
            return false; // nobody slips out of the pull
        }
        if (attacker == null || attacker == target || !isArmed(target) || !(target.level() instanceof ServerLevel level)) {
            return false;
        }
        ARMED_UNTIL.remove(target);
        Vec3 from = target.position();
        Vec3 behind = Vec3.directionFromRotation(0, attacker.getYRot()).scale(-2.0);
        Vec3 destination = attacker.position().add(behind.x, 0, behind.z);
        // A wood clone of yours standing nearby takes your place instead of a log (Wood Clone).
        com.noirm.entity.WoodClone stand = com.noirm.entity.WoodClone.nearestOf(target, 24);
        if (stand != null) {
            destination = stand.position();
        } else if (!level.noCollision(target, target.getBoundingBox().move(destination.subtract(from)))) {
            destination = from.subtract(Vec3.directionFromRotation(0, target.getYRot()).scale(2.5));
        }
        com.noirm.clanlife.NightVisits.slipped(target, attacker);
        boolean crows = stand == null && com.noirm.clanlife.NightVisits.knows(target, com.noirm.clanlife.NightVisits.Lesson.CROW_STEP);
        if (!crows) {
            com.noirm.vfx.ink.Ink.of(com.noirm.vfx.ink.InkKind.PUFF, com.noirm.vfx.ink.InkLook.STEAM).at(from.add(0, 0.9, 0)).size(1.15).life(26).send(level);
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, Blocks.OAK_LOG.defaultBlockState()),
                    from.x, from.y + 1, from.z, 25, 0.3, 0.5, 0.3, 0.1);
            level.playSound(null, from.x, from.y, from.z, com.noirm.sound.NoirmSounds.WOOD_BURST.get(), SoundSource.PLAYERS, 1f, 0.89f);
        }
        target.teleportTo(destination.x, destination.y, destination.z);
        target.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, attacker.getEyePosition());
        com.noirm.vfx.ink.Ink.of(com.noirm.vfx.ink.InkKind.PUFF, com.noirm.vfx.ink.InkLook.STEAM).at(destination.add(0, 0.6, 0)).size(0.55).life(16).send(level);
        if (stand != null) {
            stand.standIn(from, attacker);
        }
        if (attacker instanceof LivingEntity living) {
            CombatSystem.stun(living, ATTACKER_STUN);
        }
        if (crows) {
            com.noirm.clanlife.NightVisits.crowStep(level, target, attacker, from, destination);
        }
        return true;
    }
}
