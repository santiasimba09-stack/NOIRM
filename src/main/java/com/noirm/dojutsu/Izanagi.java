package com.noirm.dojutsu;

import com.noirm.Noirm;
import com.noirm.combat.CombatSystem;
import com.noirm.data.BodyMaps;
import com.noirm.dna.HashiramaCells;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.JutsuContext;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.PowerVisuals;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.vfx.Vfx;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Izanagi (ch. 479-481): for a minute whatever kills you was a dream. Each death is undone: you are back where you stood two
 * seconds before it, whole enough to go on. The price is the eye that dreams it, for good, whether you died or not. Learned
 * at the clan's tablet with three tomoe; an implanted eye goes first. Hashirama's cells stretch the dream (Danzō, ch. 477).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Izanagi {
    public static final ResourceLocation JUTSU = Noirm.id("sharingan/izanagi");
    public static final int TICKS = 1200;
    /** How far back a death throws you, and how long nothing touches you after it (the client shows it running backwards). */
    public static final int BACK = 40, SAFE = 45;
    /** You come back with at least this share of your health. */
    public static final float MIN_HEALTH = 0.5f;
    /** Hashirama's cells: this much longer. */
    public static final float CELLS = 1.5f;

    private record Moment(long time, Vec3 pos, float yaw, float pitch, float health) {}

    private static final class Dream {
        long since, until, safeUntil;
        EyeSide eye;
        int deaths;
        final Deque<Moment> trail = new ArrayDeque<>();
    }

    private static final Map<LivingEntity, Dream> DREAMS = BodyMaps.weak();

    private Izanagi() {}

    /** The jutsu itself (its two seconds of holding are the yes). */
    public static void cast(JutsuContext ctx) {
        begin(ctx.caster(), ctx.params().duration());
    }

    /** The eye that would pay: an implanted one, else the right, else the left; null if none still sees. */
    public static EyeSide pays(EyeData eyes) {
        if (eyes.sharinganStage() == 0) {
            return null;
        }
        if (eyes.isTransplanted()) {
            return eyes.isBlind(eyes.implantSide()) ? null : eyes.implantSide();
        }
        return !eyes.isBlind(EyeSide.RIGHT) ? EyeSide.RIGHT : !eyes.isBlind(EyeSide.LEFT) ? EyeSide.LEFT : null;
    }

    public static boolean begin(LivingEntity entity, int ticks) {
        if (isDreaming(entity) || entity.level().isClientSide()) {
            return false;
        }
        Dream dream = new Dream();
        if (entity instanceof Player player) {
            EyeData eyes = ShinobiCapability.get(player).map(ShinobiData::eyes).orElse(null);
            dream.eye = eyes == null ? null : pays(eyes);
            if (dream.eye == null) {
                return false;
            }
        }
        long now = entity.level().getGameTime();
        dream.since = now;
        dream.until = now + Math.round(ticks * (HashiramaCells.izanagiMultiplier(entity) < 1f ? CELLS : 1f));
        dream.trail.add(moment(entity, now));
        DREAMS.put(entity, dream);
        if (entity instanceof ServerPlayer player) {
            NoirmNetwork.sendToPlayer(player, new ForbiddenPackets.Dream((int) (dream.until - now), dream.eye.ordinal(), 0));
            player.displayClientMessage(Component.translatable("izanagi.noirm.begins", Component.translatable("izanagi.noirm.eye." + dream.eye.key())).withStyle(ChatFormatting.RED), true);
        }
        if (entity.level() instanceof ServerLevel level) {
            Vfx.burst(level, Vfx.ring(0xFFFFFF, 1.6f, 20), entity.getEyePosition(), 1, 0, 0);
            Vfx.burst(level, Vfx.ring(0xD00010, 2.4f, 24), entity.position().add(0, 0.05, 0), 1, 0, 0);
            level.playSound(null, entity.blockPosition(), SoundEvents.BEACON_POWER_SELECT, SoundSource.PLAYERS, 1f, 0.5f);
        }
        return true;
    }

    public static boolean isDreaming(LivingEntity entity) {
        Dream dream = DREAMS.get(entity);
        return dream != null && dream.until >= entity.level().getGameTime();
    }

    /** Deaths undone in this dream (tests). */
    public static int undone(LivingEntity entity) {
        Dream dream = DREAMS.get(entity);
        return dream == null ? 0 : dream.deaths;
    }

    private static Moment moment(LivingEntity e, long now) {
        return new Moment(now, e.position(), e.getYRot(), e.getXRot(), e.getHealth());
    }

    @SubscribeEvent
    public static void dreamTick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || DREAMS.isEmpty()) {
            return;
        }
        Dream dream = DREAMS.get(entity);
        if (dream == null) {
            return;
        }
        long now = entity.level().getGameTime();
        if (now > dream.until) {
            end(entity);
            return;
        }
        if (now > dream.safeUntil && (entity.onGround() || entity.isInWater()) && !entity.isInLava() && !entity.isOnFire()) {
            dream.trail.addLast(moment(entity, now));
            while (dream.trail.size() > 80) {
                dream.trail.removeFirst();
            }
        }
        if (entity instanceof SparringNinja && entity.level() instanceof ServerLevel level && entity.tickCount % 12 == 0) {
            Vfx.burst(level, Vfx.glow(0xFFFFFF, 0xC00018, 0.18f, 0.02f, 16), entity.getEyePosition(), 1, 0.12, 0.01);
        }
    }

    /** Nothing touches someone whose time is running backwards. */
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void dreamAttack(LivingAttackEvent event) {
        Dream dream = DREAMS.isEmpty() ? null : DREAMS.get(event.getEntity());
        if (dream != null && dream.safeUntil > event.getEntity().level().getGameTime() && !event.getSource().is(DamageTypes.GENERIC_KILL)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void dreamDeath(LivingDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level().isClientSide() || !isDreaming(entity) || event.getSource().is(DamageTypes.GENERIC_KILL)) {
            return;
        }
        event.setCanceled(true);
        undo(entity, DREAMS.get(entity));
    }

    private static void undo(LivingEntity entity, Dream dream) {
        long now = entity.level().getGameTime();
        Moment back = dream.trail.peekFirst();
        for (Moment m : dream.trail) {
            back = m.time() <= now - BACK ? m : back;
        }
        Vec3 from = entity.position();
        dream.deaths++;
        dream.safeUntil = now + SAFE;
        dream.trail.clear();
        entity.setHealth(Math.max(back.health(), entity.getMaxHealth() * MIN_HEALTH));
        entity.clearFire();
        entity.setTicksFrozen(0);
        entity.setAirSupply(entity.getMaxAirSupply());
        BlackFire.douse(entity);
        for (MobEffectInstance effect : List.copyOf(entity.getActiveEffects())) {
            if (effect.getEffect().getCategory() == MobEffectCategory.HARMFUL) {
                entity.removeEffect(effect.getEffect());
            }
        }
        entity.fallDistance = 0;
        entity.stopRiding();
        entity.setDeltaMovement(Vec3.ZERO);
        if (entity instanceof ServerPlayer player) {
            player.teleportTo(player.serverLevel(), back.pos().x, back.pos().y, back.pos().z, back.yaw(), back.pitch());
            NoirmNetwork.sendToPlayer(player, new ForbiddenPackets.Dream((int) (dream.until - now), dream.eye.ordinal(), dream.deaths));
            CombatSystem.stun(player, BACK);
        } else {
            entity.teleportTo(back.pos().x, back.pos().y, back.pos().z);
        }
        dream.trail.add(moment(entity, now));
        if (entity.level() instanceof ServerLevel level) {
            // where it died: the body comes apart like a dream does
            Vfx.burst(level, Vfx.smoke(0xF0F0F0, 0.8f, 24), from.add(0, 1, 0), 14, 0.4, 0.03);
            Vfx.burst(level, Vfx.glow(0xFFFFFF, 0xD0D0E0, 0.3f, 0.02f, 26), from.add(0, 1, 0), 20, 0.35, 0.09);
            Vfx.burst(level, Vfx.ring(0xFFFFFF, 3f, 20), back.pos().add(0, 0.05, 0), 1, 0, 0);
            level.playSound(null, back.pos().x, back.pos().y, back.pos().z, SoundEvents.TOTEM_USE, SoundSource.PLAYERS, 0.8f, 0.5f);
        }
        if (!(entity instanceof Player)) {
            end(entity); // a ninja's dream is one death long
        }
    }

    /** The dream is over and the eye that dreamt it closes. */
    public static void end(LivingEntity entity) {
        Dream dream = DREAMS.remove(entity);
        if (dream == null) {
            return;
        }
        if (entity instanceof ServerPlayer player) {
            NoirmNetwork.sendToPlayer(player, new ForbiddenPackets.Dream(0, dream.eye.ordinal(), dream.deaths));
        }
        close(entity, dream.eye);
    }

    /** One eye's light goes out for good: the price of both forbidden jutsu. */
    public static void close(LivingEntity entity, EyeSide side) {
        if (entity instanceof SparringNinja ninja) {
            int gone = ninja.getPersistentData().getInt("NoirmEyesGone") + 1;
            ninja.getPersistentData().putInt("NoirmEyesGone", gone);
            if (gone >= 2) {
                ninja.setSharinganStage(0);
            }
        } else if (entity instanceof Player player && side != null) {
            ShinobiCapability.get(player).ifPresent(data -> {
                data.eyes().setGone(side, true);
                data.markPowersDirty();
                player.sendSystemMessage(Component.translatable("izanagi.noirm.closed", Component.translatable("izanagi.noirm.eye." + side.key())).withStyle(ChatFormatting.DARK_RED));
                if (player instanceof ServerPlayer p) {
                    PowerVisuals.broadcast(p);
                    EyeSync.send(p);
                }
            });
        }
        entity.level().playSound(null, entity.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1f, 0.5f);
    }

    /** Logging out ends it, eye and all (it must not be a way out of the price). */
    @SubscribeEvent
    public static void dreamerLeaves(PlayerEvent.PlayerLoggedOutEvent event) {
        end(event.getEntity());
    }

    /** Forgets a dream with no price (tests, cleanup). */
    public static void forget(LivingEntity entity) {
        DREAMS.remove(entity);
    }

    /** Holding the seal of either forbidden jutsu: says what it will cost. */
    public static void warn(Player player, String behavior) {
        if (behavior.equals("izanagi") || behavior.equals("izanami")) {
            ShinobiCapability.get(player).map(d -> pays(d.eyes())).ifPresent(side -> player.displayClientMessage(
                    Component.translatable("izanagi.noirm.warn", Component.translatable("izanagi.noirm.eye." + side.key())).withStyle(ChatFormatting.RED), true));
        }
    }
}
