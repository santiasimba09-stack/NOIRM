package com.noirm.combat;

import com.noirm.Noirm;
import com.noirm.network.CombatClientPackets;
import com.noirm.network.NoirmNetwork;
import net.minecraft.core.Holder;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Connects the combat rules to the game: ticking fighters, and dodge/guard/parry for all damage. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class CombatEvents {
    private CombatEvents() {}

    /**
     * The client made a new body for this player (a respawn, a trip to another dimension, a login): tell it the
     * combat state again, so its combat mode, guard and stance match the server's. A respawned player is a new
     * entity and already starts with a fresh state ({@link CombatStates}); this makes sure the client hears it.
     */
    @SubscribeEvent
    public static void respawned(net.minecraftforge.event.entity.player.PlayerEvent.PlayerRespawnEvent event) {
        resync(event.getEntity());
    }

    @SubscribeEvent
    public static void changedDimension(net.minecraftforge.event.entity.player.PlayerEvent.PlayerChangedDimensionEvent event) {
        resync(event.getEntity());
    }

    @SubscribeEvent
    public static void loggedIn(net.minecraftforge.event.entity.player.PlayerEvent.PlayerLoggedInEvent event) {
        resync(event.getEntity());
    }

    private static void resync(net.minecraft.world.entity.player.Player player) {
        if (player instanceof ServerPlayer) {
            CombatStates.get(player).markDirty();
        }
    }

    @SubscribeEvent
    public static void livingTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide()) {
            return;
        }
        if (entity instanceof ServerPlayer player) {
            CombatState state = CombatStates.get(player);
            CombatSystem.tick(player);
            if (state.consumeDirty()) {
                NoirmNetwork.sendToPlayer(player, new CombatClientPackets.SyncState(
                        state.isCombatMode(), state.isGuarding(), state.posture(), state.maxPosture(),
                        state.subStance().ordinal(), state.stanceAnimation() == null ? "" : state.stanceAnimation().toString(),
                        state.stanceSwitch()));
            }
        } else {
            CombatSystem.tick(entity);
        }
    }

    /** Before damage: dodges and parries avoid the hit completely. */
    @SubscribeEvent
    public static void livingAttack(LivingAttackEvent event) {
        if (!event.getEntity().level().isClientSide() && event.getSource().getEntity() != null
                && com.noirm.jutsu.CanonTechniques.deflect(event.getEntity(), event.getSource().getEntity())) {
            event.setCanceled(true); // behind a Water Formation Wall
            return;
        }
        if (!event.getEntity().level().isClientSide() && CombatSystem.onIncomingAttack(event.getEntity(), event.getSource())) {
            event.setCanceled(true);
        }
    }

    /** NOIRM hits apply their own knockback; skip vanilla's extra push. */
    @SubscribeEvent
    public static void knockback(LivingKnockBackEvent event) {
        if (CombatSystem.shouldCancelVanillaKnockback()) {
            event.setCanceled(true);
        }
    }

    /** During damage: a raised guard reduces it and costs posture. */
    @SubscribeEvent
    public static void livingHurt(LivingHurtEvent event) {
        if (!event.getEntity().level().isClientSide()) {
            float amount = event.getAmount() * com.noirm.jutsu.ModeSystem.defenseMultiplier(event.getEntity())
                    * com.noirm.biju.BijuSystem.defenseMultiplier(event.getEntity())
                    / Perception.durability(event.getEntity());
            event.setAmount(CombatSystem.onIncomingDamage(event.getEntity(), event.getSource(), amount));
        }
    }

    /**
     * A flood's later palms land quiet: the victim's cry (its hurt sound) is heard on the first palm only, so twelve
     * palms are a patter of light hits (CombatEffects.hitLanded) and not twelve shouts.
     */
    @SubscribeEvent
    public static void quietPalmAtPosition(PlayLevelSoundEvent.AtPosition event) {
        Holder<SoundEvent> sound = event.getSound();
        if (CombatSystem.isApplyingHit() && sound != null && sound.value().getLocation().getPath().contains("hurt")
                && CombatSystem.quietPalmLanding()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void quietPalmAtEntity(PlayLevelSoundEvent.AtEntity event) {
        Holder<SoundEvent> sound = event.getSound();
        if (CombatSystem.isApplyingHit() && sound != null && sound.value().getLocation().getPath().contains("hurt")
                && CombatSystem.quietPalm(event.getEntity())) {
            event.setCanceled(true);
        }
    }
}
