package com.noirm.dojutsu;

import com.noirm.Noirm;
import com.noirm.combat.CombatSystem;
import com.noirm.data.BodyMaps;
import com.noirm.genjutsu.GazePackets;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.sound.NoirmSounds;
import net.minecraft.nbt.ListTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.item.ItemTossEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.player.EntityItemPickupEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.level.BlockEvent;
import net.minecraftforge.event.level.ExplosionEvent;
import net.minecraftforge.eventbus.api.Event;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Living the next few seconds before they come (docs/WAVE_BOTH_EYES.md). For three seconds (five with the longer
 * glimpse) everything goes on as it will; then it is all back where it was, you and every creature round you, and only
 * you know what they are about to do (the client replays their moves as red ghosts). Dying in it only wakes you.
 * Nothing in a vision is real: no block breaks, no item changes hands, nothing dies.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Glimpse {
    public static final int TICKS = 60, LONG_TICKS = 100;
    public static final double RANGE = 24;
    public static final float CHAKRA = 30f;
    public static final int REST = 1800;

    private record Snap(LivingEntity body, Vec3 at, Vec3 motion, float yaw, float head, float pitch, float health, float absorption, int fire,
                        List<MobEffectInstance> effects, LivingEntity target, int air) {
        static Snap of(LivingEntity e) {
            return new Snap(e, e.position(), e.getDeltaMovement(), e.getYRot(), e.getYHeadRot(), e.getXRot(), e.getHealth(), e.getAbsorptionAmount(),
                    e.getRemainingFireTicks(), e.getActiveEffects().stream().map(MobEffectInstance::new).toList(),
                    e instanceof Mob mob ? mob.getTarget() : null, e.getAirSupply());
        }

        void restore() {
            if (body.isRemoved()) {
                return;
            }
            if (body instanceof ServerPlayer player) {
                player.connection.teleport(at.x, at.y, at.z, yaw, pitch);
            } else {
                body.moveTo(at.x, at.y, at.z, yaw, pitch);
                body.setYHeadRot(head);
                body.setYBodyRot(yaw);
            }
            body.setDeltaMovement(motion);
            body.hurtMarked = true;
            body.fallDistance = 0;
            body.removeAllEffects();
            effects.forEach(body::addEffect);
            body.setHealth(health);
            body.setAbsorptionAmount(absorption);
            body.setRemainingFireTicks(fire);
            body.setAirSupply(air);
            CombatSystem.clearStun(body);
            if (body instanceof Mob mob) {
                mob.getNavigation().stop();
                mob.setTarget(target != null && target.isAlive() ? target : null);
            }
        }
    }

    private static final class Seen {
        final Snap me;
        final List<Snap> others = new ArrayList<>();
        final List<Entity> made = new ArrayList<>();
        final ListTag things;
        final float chakra, stamina;
        final int food, xp;
        final Vec3 from;
        final long until;

        Seen(ServerPlayer player, ShinobiData data, long until) {
            me = Snap.of(player);
            things = player.getInventory().save(new ListTag());
            chakra = data.getChakra();
            stamina = data.getStamina();
            food = player.getFoodData().getFoodLevel();
            xp = player.totalExperience;
            from = player.position();
            this.until = until;
        }
    }

    private static final Map<ServerPlayer, Seen> SEEING = BodyMaps.weak();
    private static final Map<ServerPlayer, Long> READY = BodyMaps.weak();

    private Glimpse() {}

    /** Why {@code player} can't look ahead now (a language key), or empty. */
    public static String why(ServerPlayer player) {
        if (Sharingan.activeStage(player) < Sharingan.COPY_STAGE) {
            return "gaze.noirm.why.tomoe_3";
        }
        if (!TomoeTree.has(player, EyeSkill.GLIMPSE)) {
            return "gaze.noirm.why.skill";
        }
        if (SEEING.containsKey(player) || !player.getAbilities().instabuild && READY.getOrDefault(player, 0L) > player.level().getGameTime()) {
            return "gaze.noirm.why.rest";
        }
        if (player.isPassenger() || player.serverLevel().players().stream().anyMatch(p -> p != player && !p.isSpectator() && p.distanceTo(player) < RANGE * 1.5)) {
            return "gaze.noirm.why.others";
        }
        return player.getAbilities().instabuild || ShinobiCapability.get(player).map(d -> d.getChakra() >= CHAKRA).orElse(false) ? "" : "gaze.noirm.why.chakra";
    }

    public static boolean isSeeing(Entity entity) {
        return entity instanceof ServerPlayer && SEEING.containsKey(entity);
    }

    public static boolean look(ServerPlayer player) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null || !why(player).isEmpty() || !player.getAbilities().instabuild && !data.tryConsumeChakra(CHAKRA)) {
            return false;
        }
        int ticks = TomoeTree.has(player, EyeSkill.LONG_GLIMPSE) ? LONG_TICKS : TICKS;
        Seen seen = new Seen(player, data, player.level().getGameTime() + ticks);
        for (LivingEntity e : player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(RANGE), e -> !(e instanceof Player) && e.isAlive())) {
            seen.others.add(Snap.of(e));
        }
        SEEING.put(player, seen);
        READY.put(player, player.level().getGameTime() + REST);
        player.playNotifySound(NoirmSounds.EYE_MANGEKYO.get(), SoundSource.PLAYERS, 0.9f, 0.7f);
        NoirmNetwork.sendToPlayer(player, new GazePackets.Vision(ticks, false));
        return true;
    }

    /** The vision ends and the present comes back (public for tests). */
    public static void wake(ServerPlayer player, boolean died) {
        Seen seen = SEEING.remove(player);
        if (seen == null) {
            return;
        }
        seen.made.forEach(Entity::discard);
        seen.others.forEach(Snap::restore);
        seen.me.restore();
        player.getInventory().load(seen.things);
        player.inventoryMenu.broadcastChanges();
        player.getFoodData().setFoodLevel(seen.food);
        if (player.totalExperience > seen.xp) {
            player.giveExperiencePoints(seen.xp - player.totalExperience);
        }
        ShinobiCapability.get(player).ifPresent(data -> {
            data.setChakra(seen.chakra);
            data.setStamina(seen.stamina);
        });
        player.playNotifySound(NoirmSounds.GENJUTSU_SHATTER.get(), SoundSource.PLAYERS, 0.7f, 1.4f);
        NoirmNetwork.sendToPlayer(player, new GazePackets.Vision(0, died));
        player.displayClientMessage(Component.translatable(died ? "message.noirm.glimpse.died" : "message.noirm.glimpse.over"), true);
    }

    // ---------------------------------------------------------------- nothing in it is real

    /** Whose vision {@code at} lies in, or null. */
    private static Seen around(net.minecraft.world.level.LevelAccessor level, Vec3 at) {
        if (SEEING.isEmpty()) {
            return null;
        }
        for (Map.Entry<ServerPlayer, Seen> e : SEEING.entrySet()) {
            if (e.getKey().level() == level && (e.getValue().from.distanceTo(at) <= RANGE + 12 || e.getKey().position().distanceTo(at) <= RANGE + 12)) {
                return e.getValue();
            }
        }
        return null;
    }

    @SubscribeEvent
    public static void glimpseTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || SEEING.isEmpty()) {
            return;
        }
        SEEING.forEach((player, seen) -> {
            if (player.isRemoved()) {
                SEEING.remove(player);
                seen.others.forEach(Snap::restore);
            } else if (player.level().getGameTime() >= seen.until) {
                wake(player, false);
            }
        });
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void glimpseDeath(LivingDeathEvent event) {
        LivingEntity body = event.getEntity();
        if (SEEING.isEmpty() || body.level().isClientSide()) {
            return;
        }
        if (body instanceof ServerPlayer player && SEEING.containsKey(player)) {
            event.setCanceled(true);
            player.setHealth(1f);
            wake(player, true);
            return;
        }
        for (Seen seen : SEEING.values()) {
            if (seen.others.stream().anyMatch(s -> s.body() == body)) {
                event.setCanceled(true); // it falls, for now
                body.setHealth(1f);
                CombatSystem.stun(body, LONG_TICKS);
                return;
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void glimpseBreak(BlockEvent.BreakEvent event) {
        if (isSeeing(event.getPlayer())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void glimpsePlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getEntity() != null && around(event.getLevel(), event.getPos().getCenter()) != null) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void glimpseExplosion(ExplosionEvent.Detonate event) {
        if (around(event.getLevel(), event.getExplosion().getPosition()) != null) {
            event.getAffectedBlocks().clear();
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void glimpseUse(PlayerInteractEvent.RightClickBlock event) {
        if (isSeeing(event.getEntity())) {
            event.setUseBlock(Event.Result.DENY);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void glimpseTouch(PlayerInteractEvent.EntityInteract event) {
        if (isSeeing(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void glimpseToss(ItemTossEvent event) {
        if (isSeeing(event.getPlayer())) {
            event.getEntity().discard(); // (the inventory comes back whole)
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void glimpsePickup(EntityItemPickupEvent event) {
        if (isSeeing(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void glimpseJoin(EntityJoinLevelEvent event) {
        if (!event.getLevel().isClientSide() && !(event.getEntity() instanceof Player) && !event.loadedFromDisk()) {
            Seen seen = around(event.getLevel(), event.getEntity().position());
            if (seen != null && !(event.getEntity() instanceof ItemEntity)) {
                seen.made.add(event.getEntity());
            }
        }
    }

    @SubscribeEvent
    public static void loggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            wake(player, false);
        }
    }

    @SubscribeEvent
    public static void dimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        SEEING.remove(event.getEntity());
    }
}
