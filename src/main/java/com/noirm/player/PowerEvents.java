package com.noirm.player;

import com.noirm.Noirm;
import com.noirm.awakening.AwakeningSystem;
import com.noirm.biju.BijuSystem;
import com.noirm.clan.Clan;
import com.noirm.clan.ClanSystem;
import com.noirm.clan.ClanTrait;
import com.noirm.clan.WorldClans;
import com.noirm.combat.CombatStates;
import com.noirm.dojutsu.Sharingan;
import com.noirm.dojutsu.Byakugan;
import com.noirm.dojutsu.ThreatSense;
import com.noirm.jutsu.HyugaTechniques;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.network.NoirmNetwork;
import com.noirm.network.PowerPackets;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Hooks the powers (clan, jutsu, Sharingan, awakening, biju) into the game. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class PowerEvents {
    private PowerEvents() {}

    /** A newcomer is born into a clan: rarely canon, otherwise one this world knows or a new one. */
    @SubscribeEvent
    public static void loggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        ShinobiCapability.get(player).ifPresent(data -> {
            if (data.creator().mode() != com.noirm.creator.CreatorData.Mode.NONE) {
                com.noirm.creator.CharacterCreator.resume(player, data); // logged out mid-creation
            } else if (!data.identity().isAssigned() && com.noirm.creator.CharacterCreator.enabled(player.server)
                    && !(player instanceof net.minecraftforge.common.util.FakePlayer)) {
                // The character creation screen: the clan comes from its rolls (blueprint §6).
                com.noirm.creator.CharacterCreator.beginFirstJoin(player, data);
            } else if (!data.identity().isAssigned()) {
                Clan clan = WorldClans.get(player.server).rollForNewcomer(player.getRandom());
                ClanSystem.assign(player, data, clan);
                player.sendSystemMessage(ClanSystem.describe(data.identity()));
                com.noirm.traits.PerkEvents.rollFresh(player, data); // personal talents
                BijuSystem.maybeBornJinchuriki(player, data, player.getRandom().nextFloat(), player.getRandom());
                player.sendSystemMessage(net.minecraft.network.chat.Component.translatable("message.noirm.clan.hint"));
            }
            data.markPowersDirty();
        });
        PowerVisuals.broadcast(player);
        com.noirm.network.NoirmNetwork.sendToPlayer(player, com.noirm.network.JutsuCatalogPacket.fromData());
    }

    /** After /reload (or joining), everyone gets the up-to-date list of jutsu. */
    @SubscribeEvent
    public static void datapackSync(net.minecraftforge.event.OnDatapackSyncEvent event) {
        com.noirm.network.JutsuCatalogPacket catalog = com.noirm.network.JutsuCatalogPacket.fromData();
        if (event.getPlayer() != null) {
            com.noirm.network.NoirmNetwork.sendToPlayer(event.getPlayer(), catalog);
        } else {
            event.getPlayerList().getPlayers().forEach(p -> com.noirm.network.NoirmNetwork.sendToPlayer(p, catalog));
        }
    }

    @SubscribeEvent
    public static void startTracking(PlayerEvent.StartTracking event) {
        if (event.getEntity() instanceof ServerPlayer viewer && event.getTarget() instanceof Player target) {
            PowerVisuals.sendTo(viewer, target);
        }
    }

    @SubscribeEvent
    public static void playerTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        ShinobiCapability.get(player).ifPresent(data -> {
            Sharingan.tick(player, data);
            Byakugan.tick(player, data);
            ThreatSense.tick(player);
            AwakeningSystem.tick(player, data);
            com.noirm.chakra.Depletion.tick(player, data);
            BijuSystem.tick(player, data);
            if (player.tickCount % 20 == 0) {
                com.noirm.biju.BeastBond.tickSecond(player, data);
            }
            CombatStates.get(player).setMaxPosture(com.noirm.combat.CombatState.DEFAULT_MAX_POSTURE
                    + (data.identity().has(ClanTrait.IRON_BODY) ? 30 : 0)
                    + com.noirm.traits.Perks.get(data, com.noirm.traits.Perk.POSTURE)); // clan blood, talents
            if (JutsuCaster.casting(player) != null && player.tickCount % 5 == 0) {
                data.markPowersDirty(); // keep the charge/channel bar moving
            }
            if (data.consumePowersDirty()) {
                NoirmNetwork.sendToPlayer(player, PowerPackets.SyncPowers.of(player, data));
            }
        });
    }

    /** Charging and channeling, for players and NPCs alike. */
    @SubscribeEvent
    public static void livingTick(LivingEvent.LivingTickEvent event) {
        if (!event.getEntity().level().isClientSide()) {
            JutsuCaster.tick(event.getEntity());
            com.noirm.chakra.Charging.tick(event.getEntity());
            com.noirm.chakra.Aura.tick(event.getEntity());
            HyugaTechniques.tick(event.getEntity());
            com.noirm.jutsu.ModeSystem.tick(event.getEntity());
            com.noirm.jutsu.CanonTechniques.tick(event.getEntity());
            com.noirm.jutsu.TaijutsuTechniques.tick(event.getEntity());
        }
    }

    /** Runs after guard and armor have reduced the hit: the awakening may save the player. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void hurt(LivingHurtEvent event) {
        if (event.getEntity() instanceof ServerPlayer player && !event.isCanceled()) {
            event.setAmount(AwakeningSystem.onIncomingDamage(player, event.getAmount(), player.getRandom()));
        }
    }

    /** Legs whose points are closed don't jump (both sides: the player's own client moves them). */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void limpLegs(LivingEvent.LivingJumpEvent event) {
        LivingEntity entity = event.getEntity();
        if (com.noirm.dojutsu.Tenketsu.shut(entity, com.noirm.dojutsu.Tenketsu.Gate.LEGS)) {
            entity.setDeltaMovement(entity.getDeltaMovement().multiply(0.6, 0.12, 0.6));
        }
    }

    /** Resolve: builds from damage dealt and taken in a fight. */
    @SubscribeEvent
    public static void damage(LivingDamageEvent event) {
        LivingEntity victim = event.getEntity();
        if (victim.level().isClientSide() || event.getAmount() <= 0) {
            return;
        }
        if (victim instanceof Player downed && com.noirm.downed.Downed.isDowned(downed)) {
            return; // the finishing blow builds nothing (v0.35.1)
        }
        if (event.getSource().getEntity() instanceof LivingEntity from && from != victim) {
            com.noirm.chakra.Aura.blow(victim, from, event.getAmount());
            if (event.getSource().is(net.minecraft.world.damagesource.DamageTypes.INDIRECT_MAGIC)) {
                com.noirm.jutsu.Mastery.landed(from, victim, event.getAmount() >= victim.getHealth());
            }
        }
        if (victim instanceof ServerPlayer player && event.getSource().getEntity() instanceof LivingEntity foe && foe != player) {
            com.noirm.dojutsu.SunsEye.onHurt(player, victim.getHealth() - event.getAmount());
        }
        if (victim instanceof Player player && event.getSource().getEntity() != null) {
            AwakeningSystem.onDamageTaken(player, com.noirm.training.TrainingSystem.trainableDamage(player, event.getAmount()));
        }
        if (victim instanceof Player player) {
            com.noirm.training.TrainingSystem.onDamageTaken(player, event.getSource(), event.getAmount());
            com.noirm.talk.FightEye.hurt(player, event.getSource(), event.getAmount());
        }
        if (event.getSource().getEntity() instanceof Player attacker && attacker != victim) {
            AwakeningSystem.onDamageDealt(attacker, victim, event.getAmount());
        }
    }
}
