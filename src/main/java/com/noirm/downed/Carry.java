package com.noirm.downed;

import com.noirm.Noirm;
import com.noirm.config.NoirmConfig;
import com.noirm.entity.SparringNinja;
import com.noirm.hound.NinjaHound;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.util.LandRandomPos;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityMountEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Carrying a downed body to safety (docs/WAVE_DOWNED_POLISH.md). A rescuer picks the body up (it rides the
 * carrier, so every client sees it move smoothly), walks slower, can't attack, runs from the enemies and, once
 * nobody hostile is near for a moment, puts the body down and it gets up. A hard hit on the carrier drops the body.
 * Works for downed players (carried by crew, residents, neutral ninjas, a great hound, or a player who sneak-uses
 * them) and for yielded enemy ninjas (carried off by their group mates). Server side, in memory.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Carry {
    /** No enemy this close: safe. Also how far rescuers look for enemies before choosing to carry. */
    public static final double SAFE_RADIUS = 16;
    /** The carrier walks this much slower. */
    public static final double SLOW = 0.35;
    /** After dropping a body, a carrier can't pick one up for this long. */
    public static final int PICKUP_COOLDOWN = 60;
    /** A player carrier puts the body down by sneaking this long. */
    public static final int PUT_DOWN_TICKS = 20;
    /** NPC carriers run this far from the enemies at a time. */
    static final int FLEE_DISTANCE = 12;
    private static final UUID SLOW_ID = UUID.fromString("6b1f0d4e-2c37-4f4a-9a51-6a0f3e2d7c11");

    /** One body being carried. */
    public static final class Carrying {
        public final LivingEntity carrier;
        public final LivingEntity body;
        public final long since;
        /** Ticks with no enemy near. */
        public int safe;
        int sneak;

        Carrying(LivingEntity carrier, LivingEntity body, long since) {
            this.carrier = carrier;
            this.body = body;
            this.since = since;
        }
    }

    private static final Map<UUID, Carrying> BY_CARRIER = new HashMap<>();
    private static final Map<UUID, Carrying> BY_BODY = new HashMap<>();
    private static final Map<UUID, Long> COOLDOWN = new HashMap<>();
    /** Set while we take a body off ourselves (the dismount guard lets it through). */
    private static boolean releasing;

    private Carry() {}

    // ------------------------------------------------------------ questions

    public static boolean isCarrying(Entity entity) {
        return BY_CARRIER.containsKey(entity.getUUID());
    }

    public static boolean isCarried(Entity entity) {
        return BY_BODY.containsKey(entity.getUUID());
    }

    public static Carrying ofCarrier(Entity carrier) {
        return BY_CARRIER.get(carrier.getUUID());
    }

    public static Carrying ofBody(Entity body) {
        return BY_BODY.get(body.getUUID());
    }

    /** A downed body: a downed player, or a yielded ninja. */
    public static boolean isDownedBody(Entity entity) {
        if (entity instanceof ServerPlayer player) {
            return Downed.isDowned(player);
        }
        return entity instanceof SparringNinja ninja && ninja.isYielded();
    }

    /** Whether {@code carrier} could carry a body at all (a humanoid, a great hound, a player). */
    public static boolean canCarry(LivingEntity carrier) {
        if (!carrier.isAlive() || carrier.isPassenger() || carrier.isVehicle() || isCarrying(carrier)
                || carrier.level().getGameTime() < COOLDOWN.getOrDefault(carrier.getUUID(), 0L)) {
            return false;
        }
        if (carrier instanceof Player player) {
            return !player.isSpectator() && !(player instanceof ServerPlayer sp && Downed.isDowned(sp));
        }
        if (carrier instanceof NinjaHound hound) {
            return hound.canBeRidden(); // a great hound: on its back
        }
        return carrier instanceof SparringNinja ninja && !ninja.isYielded();
    }

    /**
     * Who threatens {@code body} (and its {@code carrier}, may be null) within {@code radius}: for a downed player,
     * mobs after them or their carrier, monsters, and hostile ninjas; for a downed ninja, the player who beat it
     * and anything after it.
     */
    public static List<LivingEntity> threats(LivingEntity body, LivingEntity carrier, double radius) {
        List<LivingEntity> out = new ArrayList<>();
        for (LivingEntity e : body.level().getEntitiesOfClass(LivingEntity.class, body.getBoundingBox().inflate(radius),
                e -> e.isAlive() && e != body && e != carrier)) {
            if (threatens(body, carrier, e)) {
                out.add(e);
            }
        }
        return out;
    }

    /** Whether {@code e} is a threat to {@code body} (carried by {@code carrier}, may be null). */
    public static boolean isThreat(LivingEntity body, LivingEntity carrier, LivingEntity e) {
        return threatens(body, carrier, e);
    }

    static boolean threatens(LivingEntity body, LivingEntity carrier, LivingEntity e) {
        if (e instanceof Mob mob && mob.getTarget() != null && (mob.getTarget() == body || mob.getTarget() == carrier)) {
            return !(mob instanceof SparringNinja n && (n.isYielded() || isCarrying(n)));
        }
        if (body instanceof SparringNinja ninja) {
            return e instanceof Player p && p.getUUID().equals(ninja.yieldedTo()) && !p.isSpectator();
        }
        if (!(body instanceof ServerPlayer player) || isCarrying(e)) {
            return false;
        }
        if (e instanceof SparringNinja ninja) {
            return !ninja.isYielded() && com.noirm.world.wild.WildNinjas.wouldAttack(ninja, player);
        }
        return e instanceof Enemy && e instanceof Mob;
    }

    // ------------------------------------------------------------ picking up, dropping

    /** {@code carrier} picks up {@code body} (a downed player or a yielded ninja). True if it did. */
    public static boolean pickUp(LivingEntity carrier, LivingEntity body) {
        if (!(carrier.level() instanceof ServerLevel level) || !isDownedBody(body) || isCarried(body) || !canCarry(carrier)
                || body.isPassenger() || body.isVehicle()) {
            return false;
        }
        if (!body.startRiding(carrier, true)) {
            return false;
        }
        Carrying c = new Carrying(carrier, body, level.getGameTime());
        BY_CARRIER.put(carrier.getUUID(), c);
        BY_BODY.put(body.getUUID(), c);
        AttributeInstance speed = carrier.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null && speed.getModifier(SLOW_ID) == null) {
            speed.addTransientModifier(new AttributeModifier(SLOW_ID, "noirm carrying", -SLOW, AttributeModifier.Operation.MULTIPLY_TOTAL));
        }
        if (carrier instanceof Mob mob) {
            mob.setTarget(null);
        }
        level.playSound(null, carrier.blockPosition(), SoundEvents.ARMOR_EQUIP_LEATHER, SoundSource.NEUTRAL, 1f, 0.7f);
        if (body instanceof ServerPlayer p) {
            p.displayClientMessage(Component.translatable("downed.noirm.carried", carrier.getDisplayName()).withStyle(ChatFormatting.GREEN), true);
        }
        if (carrier instanceof ServerPlayer p) {
            p.displayClientMessage(Component.translatable("downed.noirm.carrying", body.getDisplayName()).withStyle(ChatFormatting.GREEN), true);
        }
        return true;
    }

    /** The body comes off the carrier (still downed). {@code cooldown}: the carrier can't pick one up for a moment. */
    public static void drop(Carrying c, ServerLevel level, boolean cooldown) {
        LivingEntity carrier = c.carrier;
        LivingEntity body = c.body;
        BY_CARRIER.remove(carrier.getUUID(), c);
        BY_BODY.remove(body.getUUID(), c);
        AttributeInstance speed = carrier.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) {
            speed.removeModifier(SLOW_ID);
        }
        if (cooldown) {
            COOLDOWN.put(carrier.getUUID(), level.getGameTime() + PICKUP_COOLDOWN);
        }
        if (body.isPassenger()) {
            releasing = true;
            try {
                body.stopRiding();
            } finally {
                releasing = false;
            }
            Vec3 at = carrier.position();
            body.teleportTo(at.x, at.y, at.z);
        }
    }

    /** Safe: the body is put down and gets up. */
    static void finish(Carrying c, ServerLevel level, LivingEntity carrier, LivingEntity body) {
        drop(c, level, false);
        if (body instanceof ServerPlayer player) {
            Downed.revive(player, Component.translatable("downed.noirm.carried_safe", carrier.getDisplayName()));
        } else if (body instanceof SparringNinja ninja) {
            ninja.recoverFromYield(); // back on their feet, wounded, with their group
        }
    }

    // ------------------------------------------------------------ every few ticks

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || BY_CARRIER.isEmpty() || event.getServer().getTickCount() % 5 != 0) {
            return;
        }
        for (Carrying c : new ArrayList<>(BY_CARRIER.values())) {
            if (c.carrier.level() instanceof ServerLevel level) {
                tick(level, c, 5);
            }
        }
    }

    /** One step of {@code ticks} for a carried body (public for tests). */
    public static void tick(ServerLevel level, Carrying c, int ticks) {
        LivingEntity carrier = c.carrier;
        LivingEntity body = c.body;
        if (carrier.isRemoved() || body.isRemoved() || !carrier.isAlive() || !body.isAlive() || !isDownedBody(body)
                || body.getVehicle() != carrier) {
            drop(c, level, false);
            return;
        }
        List<LivingEntity> threats = threats(body, carrier, SAFE_RADIUS);
        c.safe = threats.isEmpty() ? c.safe + ticks : 0;
        if (carrier instanceof Mob mob) {
            mob.setTarget(null);
            if (!threats.isEmpty() && mob instanceof PathfinderMob runner && (mob.getNavigation().isDone() || level.getGameTime() % 20 < ticks)) {
                Vec3 from = centre(threats);
                Vec3 to = LandRandomPos.getPosAway(runner, FLEE_DISTANCE, 7, from);
                if (to == null) {
                    Vec3 away = carrier.position().subtract(from).multiply(1, 0, 1);
                    to = carrier.position().add(away.lengthSqr() < 1.0e-4 ? new Vec3(1, 0, 0) : away.normalize().scale(FLEE_DISTANCE));
                }
                mob.getNavigation().moveTo(to.x, to.y, to.z, 1.25);
            } else if (threats.isEmpty()) {
                mob.getNavigation().stop();
            }
        }
        if (carrier instanceof Player player) {
            c.sneak = player.isShiftKeyDown() ? c.sneak + ticks : 0;
            if (c.sneak >= PUT_DOWN_TICKS) {
                drop(c, level, true); // put down where they stand (still downed)
                return;
            }
        }
        boolean safe = c.safe >= NoirmConfig.DOWNED_REVIVE_TICKS.get();
        boolean tooLong = level.getGameTime() - c.since >= NoirmConfig.DOWNED_CARRY_MAX_SECONDS.get() * 20L;
        if (safe || tooLong) {
            finish(c, level, carrier, body);
        } else if (body instanceof ServerPlayer p && level.getGameTime() % 20 < ticks) {
            p.displayClientMessage(Component.translatable(threats.isEmpty() ? "downed.noirm.bar_carried_safe" : "downed.noirm.bar_carried",
                    carrier.getDisplayName()).withStyle(ChatFormatting.GREEN), true);
        }
    }

    private static Vec3 centre(List<LivingEntity> entities) {
        Vec3 sum = Vec3.ZERO;
        for (LivingEntity e : entities) {
            sum = sum.add(e.position());
        }
        return sum.scale(1.0 / entities.size());
    }

    // ------------------------------------------------------------ events

    /** Sneak + use on a downed player: pick them up. */
    @SubscribeEvent
    public static void onInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getLevel().isClientSide() || event.getHand() != InteractionHand.MAIN_HAND || !event.getEntity().isShiftKeyDown()
                || !(event.getTarget() instanceof ServerPlayer body) || !Downed.isDowned(body)) {
            return;
        }
        if (pickUp(event.getEntity(), body)) {
            event.setCanceled(true);
            event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
        }
    }

    /** A carrier can't fight: its hits (and jutsu) do nothing. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void onAttacked(LivingAttackEvent event) {
        if (event.getSource().getEntity() != null && isCarrying(event.getSource().getEntity())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onPlayerAttack(AttackEntityEvent event) {
        if (isCarrying(event.getEntity())) {
            event.setCanceled(true);
        }
    }

    /** A hard hit on the carrier: the body falls. */
    @SubscribeEvent(priority = EventPriority.LOW)
    public static void onHurt(LivingHurtEvent event) {
        LivingEntity carrier = event.getEntity();
        Carrying c = ofCarrier(carrier);
        if (c != null && carrier.level() instanceof ServerLevel level && event.getAmount() >= NoirmConfig.f(NoirmConfig.DOWNED_CARRY_DROP_DAMAGE)) {
            drop(c, level, true);
            level.playSound(null, carrier.blockPosition(), SoundEvents.PLAYER_ATTACK_KNOCKBACK, SoundSource.NEUTRAL, 1f, 0.8f);
            if (c.body instanceof ServerPlayer p) {
                p.displayClientMessage(Component.translatable("downed.noirm.dropped").withStyle(ChatFormatting.RED), true);
            }
        }
    }

    /** A carried body stays on (sneaking doesn't get a downed player off); our own drops go through. */
    @SubscribeEvent
    public static void onMount(EntityMountEvent event) {
        if (event.isDismounting() && !releasing && event.getEntityMounting().isAlive() && isCarried(event.getEntityMounting())
                && !event.getLevel().isClientSide()) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel level)) {
            return;
        }
        Carrying c = ofCarrier(event.getEntity());
        if (c == null) {
            c = ofBody(event.getEntity());
        }
        if (c != null) {
            drop(c, level, false);
        }
    }

    @SubscribeEvent
    public static void onServerStopped(ServerStoppedEvent event) {
        BY_CARRIER.clear();
        BY_BODY.clear();
        COOLDOWN.clear();
    }
}
