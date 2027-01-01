package com.noirm.master;

import com.noirm.Noirm;
import com.noirm.combat.CombatSystem;
import com.noirm.entity.ShadowClone;
import com.noirm.hound.HoundLook;
import com.noirm.hound.HoundRegistry;
import com.noirm.hound.NinjaHound;
import com.noirm.jutsu.JutsuBehaviors;
import com.noirm.jutsu.JutsuContext;
import com.noirm.jutsu.JutsuEffects;
import com.noirm.registry.NoirmEntities;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * Kakashi's summons and tricks (docs/WAVE_MASTERS.md, section B), as jutsu behaviours:
 * <ul>
 *   <li>{@code ninken_pack}: a pack of ninken (the hound tech, no contract record needed) answers in smoke for
 *       {@code duration} ticks, tracks the target you look at (or whatever last hurt you), and <b>pins it down</b>:
 *       each bite roots it ({@link #PIN_TICKS}). They never replace your own hound.</li>
 *   <li>{@code lightning_clone}: a shadow clone made of lightning. When it's struck or runs out, it bursts:
 *       {@code damage} and a stun on everyone near it but you.</li>
 * </ul>
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class NinkenPack {
    /** The persistent-data key holding a pack hound's last tick (game time). */
    public static final String PACK_UNTIL = "NoirmPackUntil";
    public static final String LIGHTNING_CLONE = "NoirmLightningClone";
    /** A pack bite roots its target this long (ticks). */
    public static final int PIN_TICKS = 30;
    /** A pack hound's level (stats like a grown hound). */
    public static final int PACK_LEVEL = 4;
    public static final int DEFAULT_PACK = 4;
    public static final int DEFAULT_PACK_TICKS = 20 * 30;
    /** The lightning clone's burst radius. */
    public static final double BURST_RADIUS = 3.5;

    private NinkenPack() {}

    // ================================================================ the pack

    /** The jutsu: {@code count} hounds for {@code duration} ticks. */
    public static void cast(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        LivingEntity target = JutsuBehaviors.lookTarget(caster, Math.max(8, ctx.params().range()), 30);
        if (target == null) {
            target = caster.getLastHurtByMob();
        }
        int count = ctx.params().count() > 0 ? ctx.params().count() : DEFAULT_PACK;
        int ticks = ctx.params().duration() > 0 ? ctx.params().duration() : DEFAULT_PACK_TICKS;
        spawn(ctx.level(), caster, target, count, ticks);
    }

    /** A boss calls the pack on {@code target}. */
    public static List<NinjaHound> summon(LivingEntity owner, LivingEntity target, int count) {
        if (!(owner.level() instanceof ServerLevel level)) {
            return List.of();
        }
        return spawn(level, owner, target, count, DEFAULT_PACK_TICKS);
    }

    public static List<NinjaHound> spawn(ServerLevel level, LivingEntity owner, LivingEntity target, int count, int ticks) {
        List<NinjaHound> pack = new java.util.ArrayList<>();
        long until = level.getGameTime() + ticks;
        for (int i = 0; i < count; i++) {
            NinjaHound hound = HoundRegistry.NINJA_HOUND.get().create(level);
            if (hound == null) {
                continue;
            }
            double angle = Math.toRadians(owner.getYRot()) + Math.PI / 2 + (i - (count - 1) / 2.0) * 0.7;
            Vec3 at = owner.position().add(Math.cos(angle) * 1.8, 0, Math.sin(angle) * 1.8);
            if (!level.noCollision(hound, hound.getType().getAABB(at.x, at.y, at.z))) {
                at = owner.position();
            }
            hound.moveTo(at.x, at.y, at.z, owner.getYRot(), 0f);
            hound.bondTo(owner);
            hound.setLook(HoundLook.roll(level.getRandom()));
            hound.setHoundLevel(PACK_LEVEL);
            hound.applyStats();
            hound.setHealth(hound.getMaxHealth());
            hound.setCustomName(Component.translatable("entity.noirm.ninken"));
            hound.getPersistentData().putLong(PACK_UNTIL, until);
            level.addFreshEntity(hound);
            if (target != null && target != owner) {
                hound.setTarget(target);
            }
            com.noirm.vfx.ink.Ink.of(com.noirm.vfx.ink.InkKind.PUFF, com.noirm.vfx.ink.InkLook.STEAM).at(at.add(0, 0.4, 0)).size(0.8).life(24).send(level);
            pack.add(hound);
        }
        level.playSound(null, owner.blockPosition(), SoundEvents.WOLF_HOWL, SoundSource.NEUTRAL, 0.8f, 1.2f);
        return pack;
    }

    public static boolean isPackHound(LivingEntity entity) {
        return entity instanceof NinjaHound && entity.getPersistentData().contains(PACK_UNTIL);
    }

    /** Pack hounds go home in smoke when their time is up (or their summoner is gone), and keep after the target. */
    @SubscribeEvent
    public static void tick(LivingEvent.LivingTickEvent event) {
        LivingEntity entity = event.getEntity();
        if (!(entity instanceof NinjaHound hound) || entity.level().isClientSide() || entity.tickCount % 10 != 0
                || !entity.getPersistentData().contains(PACK_UNTIL)) {
            return;
        }
        LivingEntity owner = hound.getOwner();
        if (entity.level().getGameTime() > entity.getPersistentData().getLong(PACK_UNTIL) || owner == null || !owner.isAlive()) {
            if (entity.level() instanceof ServerLevel level) {
                com.noirm.vfx.ink.Ink.of(com.noirm.vfx.ink.InkKind.PUFF, com.noirm.vfx.ink.InkLook.STEAM).at(entity.position().add(0, 0.4, 0)).size(0.8).life(24).send(level);
            }
            entity.discard();
            return;
        }
        if (hound.getTarget() == null || !hound.getTarget().isAlive()) {
            LivingEntity next = owner instanceof Mob mob ? mob.getTarget() : owner.getLastHurtMob();
            if (next == null || !next.isAlive()) {
                next = owner.getLastHurtByMob();
            }
            if (next != null && next.isAlive() && next != owner && !isPackHound(next)) {
                hound.setTarget(next);
            }
        }
    }

    /** The pin-down: a pack hound's bite roots its target. */
    @SubscribeEvent
    public static void bite(LivingHurtEvent event) {
        if (event.getSource().getEntity() instanceof LivingEntity hound && isPackHound(hound) && !event.getEntity().level().isClientSide()) {
            LivingEntity victim = event.getEntity();
            victim.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, PIN_TICKS, 6, false, true));
            CombatSystem.stun(victim, PIN_TICKS / 3);
        }
    }

    // ================================================================ the lightning clone

    /** The jutsu: one clone of lightning beside the caster. */
    public static void lightningClone(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        ServerLevel level = ctx.level();
        ShadowClone clone = NoirmEntities.SHADOW_CLONE.get().create(level);
        if (clone == null) {
            return;
        }
        Vec3 side = Vec3.directionFromRotation(0, caster.getYRot() + 90).scale(1.5);
        Vec3 at = caster.position().add(side);
        if (!level.noCollision(clone, clone.getType().getAABB(at.x, at.y, at.z))) {
            at = caster.position();
        }
        clone.moveTo(at.x, at.y, at.z, caster.getYRot(), 0f);
        clone.setOwner(caster);
        clone.setLife(ctx.params().duration() > 0 ? ctx.params().duration() : 400);
        clone.getPersistentData().putFloat(LIGHTNING_CLONE, Math.max(1f, ctx.params().damage() * ctx.power()));
        clone.getPersistentData().putInt(LIGHTNING_CLONE + "Stun", Math.max(10, ctx.params().stun()));
        clone.setMadeOf(ShadowClone.Made.LIGHTNING);
        level.addFreshEntity(clone);
        com.noirm.vfx.LightningVfx.contact(level, at.add(0, 1, 0), 1.0f);
        level.playSound(null, caster.blockPosition(), com.noirm.sound.NoirmSounds.LIGHTNING_SNAP.get(), SoundSource.PLAYERS, 0.7f, 1.4f);
    }

    /** Called when a shadow clone pops: a lightning clone bursts. */
    public static void onClonePopped(ShadowClone clone) {
        if (!clone.getPersistentData().contains(LIGHTNING_CLONE) || !(clone.level() instanceof ServerLevel level)) {
            return;
        }
        float damage = clone.getPersistentData().getFloat(LIGHTNING_CLONE);
        int stun = clone.getPersistentData().getInt(LIGHTNING_CLONE + "Stun");
        LivingEntity owner = clone.ownerEntity();
        Vec3 at = clone.position().add(0, 1, 0);
        for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, clone.getBoundingBox().inflate(BURST_RADIUS),
                e -> e != clone && e != owner && e.isAlive() && (owner == null || JutsuEffects.isTarget(owner, e)))) {
            Vec3 push = near.position().subtract(clone.position()).normalize();
            JutsuEffects.hit(owner == null ? clone : owner, near, damage, 0.5f, 40f, 0, push);
            CombatSystem.stun(near, stun);
            near.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, stun, 3, false, true));
        }
        com.noirm.vfx.Vfx.discharge(level, at, (float) BURST_RADIUS, 6, com.noirm.vfx.Vfx.LIGHTNING);
        com.noirm.vfx.LightningVfx.groundForks(level, clone.position(), (float) BURST_RADIUS, 6);
        level.playSound(null, clone.blockPosition(), com.noirm.sound.NoirmSounds.LIGHTNING_SNAP.get(), SoundSource.NEUTRAL, 1f, 0.9f);
    }
}
