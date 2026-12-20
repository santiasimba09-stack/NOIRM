package com.noirm.combat;

import com.noirm.Noirm;
import com.noirm.vfx.Vfx;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Water Stream against what's thrown at it (part of {@link WaterStreamStyle}): a guard raised in the parry window turns
 * an arrow, trident or thrown weapon back at its thrower; a later guard still sends it glancing aside. Other shots a
 * guard parries go through CombatSystem's shot parry (a little Flow, nobody to answer).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class WaterStreamProjectiles {
    private WaterStreamProjectiles() {
    }

    /** What a guard can turn: arrows, tridents and thrown weapons (AbstractArrow), not jutsu or fireballs. */
    public static boolean turnable(Projectile projectile) {
        return projectile instanceof AbstractArrow;
    }

    /** Whether {@code defender}'s guard is up, facing it, inside the parry window: the projectile goes back. */
    public static boolean turnsBack(LivingEntity defender, Projectile projectile) {
        CombatState state = CombatStates.getIfPresent(defender);
        if (!WaterStreamStyle.isWaterStream(defender) || !turnable(projectile) || state == null || !state.guarding
                || !CombatSystem.isFacing(defender, projectile)) {
            return false;
        }
        // a fluttered guard (the tap lock) only guards against an arrow too: it glances, it doesn't go back
        return WaterStreamStyle.inParryWindow(defender, state, projectile) && !WaterStreamStyle.tapLocked(defender, state);
    }

    /** Whether a later guard, still facing it, sends the projectile glancing aside. */
    public static boolean glancesOff(LivingEntity defender, Projectile projectile) {
        CombatState state = CombatStates.getIfPresent(defender);
        return WaterStreamStyle.isWaterStream(defender) && turnable(projectile) && state != null && state.guarding
                && CombatSystem.isFacing(defender, projectile);
    }

    @SubscribeEvent
    public static void projectile(ProjectileImpactEvent event) {
        Projectile projectile = event.getProjectile();
        if (projectile.level().isClientSide() || event.getImpactResult() != ProjectileImpactEvent.ImpactResult.DEFAULT
                || !(event.getRayTraceResult() instanceof EntityHitResult hit)
                || !(hit.getEntity() instanceof LivingEntity defender) || projectile.getOwner() == defender) {
            return;
        }
        if (turnsBack(defender, projectile)) {
            turnBack(defender, projectile);
        } else if (glancesOff(defender, projectile)) {
            glance(defender, projectile);
        } else {
            return;
        }
        event.setImpactResult(ProjectileImpactEvent.ImpactResult.SKIP_ENTITY);
    }

    /**
     * Sends {@code projectile} back at whoever threw it, now the defender's; half a Redirect's Flow
     * when someone worth mastering threw it, once per {@link WaterStreamStyle#SHOT_FLOW_TICKS} (a dispenser's arrow, a
     * snowman's or the rest of a multishot volley is only turned).
     */
    public static void turnBack(LivingEntity defender, Projectile projectile) {
        Vec3 motion = projectile.getDeltaMovement();
        Entity thrower = projectile.getOwner();
        Vec3 back = thrower != null ? thrower.getEyePosition().subtract(projectile.position()).normalize() : motion.normalize().scale(-1);
        projectile.setDeltaMovement(back.scale(Math.max(0.6, motion.length())));
        if (!(projectile instanceof ThrownTrident)) {
            projectile.setOwner(defender); // now yours: it can hit its archer (a trident keeps its owner, or its Loyalty would bring it home to you)
        }
        projectile.hurtMarked = true;
        // half a Redirect's Flow, from an archer worth mastering, once per volley (lesserTurnPays); no drill count: Silver
        // Fang's lesson is turning a fighter's own force, not an archer's arrows
        CombatState state = CombatStates.get(defender);
        state.markGuardMet(); // a guard that sent a shot back met it (no tap)
        WaterStreamStyle.Fight fight = WaterStreamStyle.fight(state);
        boolean pays = WaterStreamStyle.lesserTurnPays(defender, fight, thrower);
        if (pays) {
            WaterStreamStyle.addFlow(defender, fight, WaterStreamStyle.FLOW_PROJECTILE);
        }
        defender.level().playSound(null, defender.getX(), defender.getY(), defender.getZ(), SoundEvents.PLAYER_ATTACK_SWEEP,
                SoundSource.PLAYERS, 0.8f, 1.8f);
        if (defender.level() instanceof ServerLevel level) {
            Vfx.burst(level, Vfx.glow(WaterStreamStyle.PALETTE.mid(), WaterStreamStyle.PALETTE.edge(), 0.4f, 0.1f, 6), projectile.position(), 8, 0.2, 0.05);
        }
        if (defender instanceof Player player) {
            player.displayClientMessage(Component.translatable("message.noirm.water_stream.turned_back").withStyle(ChatFormatting.AQUA), true);
        }
    }

    /** Turns {@code projectile} a quarter aside, slower: it misses, and nothing comes back. */
    public static void glance(LivingEntity defender, Projectile projectile) {
        CombatState state = CombatStates.getIfPresent(defender);
        if (state != null) {
            if (WaterStreamStyle.tapLocked(defender, state) && WaterStreamStyle.inParryWindow(defender, state, projectile)) {
                WaterStreamVfx.lockedGuard(defender, projectile); // the tell: a shot in the window met a fluttered guard
            }
            state.markGuardMet(); // a guard that glanced a shot met it (no tap)
        }
        Vec3 motion = projectile.getDeltaMovement();
        Vec3 aside = new Vec3(-motion.z, motion.y * 0.5, motion.x).normalize().scale(motion.length() * WaterStreamStyle.PROJECTILE_GLANCE);
        projectile.setDeltaMovement(aside);
        projectile.hurtMarked = true;
        defender.level().playSound(null, defender.getX(), defender.getY(), defender.getZ(), SoundEvents.PLAYER_ATTACK_NODAMAGE,
                SoundSource.PLAYERS, 0.7f, 1.4f);
    }
}
