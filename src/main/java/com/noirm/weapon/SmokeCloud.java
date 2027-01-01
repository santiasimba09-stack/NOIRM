package com.noirm.weapon;

import com.noirm.Noirm;
import com.noirm.combat.CombatSystem;
import com.noirm.dojutsu.Byakugan;
import com.noirm.sound.NoirmSounds;
import com.noirm.training.Skills;
import com.noirm.vfx.Vfx;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.ArrayList;
import java.util.List;

/** Smoke bombs (whoever stands in the cloud is lost from sight) and flash bombs (whoever looks is blinded). */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class SmokeCloud {
    public static final float RADIUS = 4f, FLASH_RADIUS = 10f;
    public static final float STEAM = 6.5f;
    public static final int STEAM_LASTS = 110;
    public static final int LASTS = 160, FLASH_STUN = 28, FLASH_BLIND = 60;
    /** Perception from which somebody finds you in the smoke anyway. */
    public static final float SEES_THROUGH = 70f;

    private record Cloud(ServerLevel level, Vec3 at, long until, float radius, boolean steam) {
        boolean holds(Vec3 p) {
            return at.distanceToSqr(p) < radius * radius;
        }
    }

    private static final List<Cloud> CLOUDS = new ArrayList<>();

    private SmokeCloud() {}

    public static void at(ServerLevel level, Vec3 at, Entity owner) {
        CLOUDS.add(new Cloud(level, at.add(0, 1, 0), level.getGameTime() + LASTS, RADIUS, false));
        level.playSound(null, at.x, at.y, at.z, NoirmSounds.WEAPON_SMOKE.get(), SoundSource.PLAYERS, 1f, 1f);
        for (int i = 0; i < 46; i++) {
            Vec3 way = new Vec3(level.random.nextGaussian(), level.random.nextGaussian() * 0.6 + 0.2, level.random.nextGaussian()).normalize().scale(0.16 + level.random.nextFloat() * 0.18);
            Vfx.one(level, Vfx.smoke(shade(level), 2.6f, 46), at.add(0, 0.6, 0), way);
        }
        for (Mob mob : level.getEntitiesOfClass(Mob.class, new AABB(at, at).inflate(32))) {
            if (mob.getTarget() != null && hides(mob, mob.getTarget())) {
                mob.setTarget(null);
                mob.getNavigation().stop();
            }
        }
    }

    /** Where fire met water: a wall of steam, bigger than a bomb's smoke and sooner gone. */
    public static void steam(ServerLevel level, Vec3 at, Entity owner) {
        CLOUDS.add(new Cloud(level, at.add(0, 1, 0), level.getGameTime() + STEAM_LASTS, STEAM, true));
        for (int i = 0; i < 14; i++) {
            Vec3 off = new Vec3(level.random.nextGaussian(), 0, level.random.nextGaussian()).scale(STEAM * 0.45);
            com.noirm.vfx.ink.Ink.of(com.noirm.vfx.ink.InkKind.PUFF, com.noirm.vfx.ink.InkLook.STEAM).at(at.add(off).add(0, 0.6 + level.random.nextDouble() * 2, 0)).size(2.2 + level.random.nextDouble() * 1.4).life(60 + level.random.nextInt(30)).send(level);
        }
        for (Mob mob : level.getEntitiesOfClass(Mob.class, new AABB(at, at).inflate(32))) {
            if (mob.getTarget() != null && hides(mob, mob.getTarget())) {
                mob.setTarget(null);
                mob.getNavigation().stop();
            }
        }
    }

    private static int shade(ServerLevel level) {
        int g = 0x8A + level.random.nextInt(0x38);
        return g << 16 | g << 8 | Math.min(255, g + 6);
    }

    /** Is there smoke between {@code watcher} and {@code target} that {@code watcher} cannot see through? */
    public static boolean hides(LivingEntity watcher, LivingEntity target) {
        if (CLOUDS.isEmpty() || watcher.distanceToSqr(target) < 2.2 * 2.2 || Byakugan.isActive(watcher)
                || Skills.of(watcher, Skills.Skill.PERCEPTION) >= SEES_THROUGH) {
            return false;
        }
        Vec3 a = watcher.getEyePosition(), b = target.position().add(0, target.getBbHeight() * 0.6, 0);
        for (Cloud cloud : CLOUDS) {
            if (cloud.level == watcher.level()) {
                double t = Math.max(0, Math.min(1, cloud.at.subtract(a).dot(b.subtract(a)) / Math.max(1e-4, b.distanceToSqr(a))));
                if (cloud.holds(a.lerp(b, t))) {
                    return true;
                }
            }
        }
        return false;
    }

    /** Does smoke stand at this place? */
    public static boolean thick(ServerLevel level, Vec3 at) {
        return CLOUDS.stream().anyMatch(c -> c.level == level && c.holds(at));
    }

    /** Blows every cloud of a world away. */
    public static void clear(ServerLevel level) {
        CLOUDS.removeIf(c -> c.level == level);
    }

    @SubscribeEvent
    public static void smokeTarget(LivingChangeTargetEvent event) {
        if (!CLOUDS.isEmpty() && event.getNewTarget() != null && !event.getEntity().level().isClientSide() && hides(event.getEntity(), event.getNewTarget())) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void smokeTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || CLOUDS.isEmpty()) {
            return;
        }
        CLOUDS.removeIf(c -> c.level.getGameTime() > c.until);
        for (Cloud c : CLOUDS) {
            long left = c.until - c.level.getGameTime();
            if (c.steam && left > 30 && left % 9 == 0) {
                Vec3 off = new Vec3(c.level.random.nextGaussian(), c.level.random.nextDouble(), c.level.random.nextGaussian()).multiply(STEAM * 0.45, 2.2, STEAM * 0.45);
                com.noirm.vfx.ink.Ink.of(com.noirm.vfx.ink.InkKind.PUFF, com.noirm.vfx.ink.InkLook.STEAM).at(c.at.add(off)).size(2.4).life(44).send(c.level);
            }
            for (int i = 0; i < (c.steam ? 0 : left > 40 ? 5 : 1); i++) {
                Vec3 off = new Vec3(c.level.random.nextGaussian(), c.level.random.nextGaussian() * 0.55, c.level.random.nextGaussian()).scale(RADIUS * 0.42);
                Vfx.one(c.level, Vfx.smoke(shade(c.level), 2.4f, 38), c.at.add(off), off.scale(0.004).add(0, 0.006, 0));
            }
            if (left % 10 == 0) {
                for (Mob mob : c.level.getEntitiesOfClass(Mob.class, new AABB(c.at, c.at).inflate(24))) {
                    if (mob.getTarget() != null && hides(mob, mob.getTarget())) {
                        mob.setTarget(null);
                    }
                }
            }
        }
    }

    @SubscribeEvent
    public static void smokeStopped(ServerStoppedEvent event) {
        CLOUDS.clear();
    }

    /** White light: everybody near who has it before their eyes stands there blind. Returns how many. */
    public static int flash(ServerLevel level, Vec3 at, Entity owner) {
        level.playSound(null, at.x, at.y, at.z, NoirmSounds.WEAPON_FLASH.get(), SoundSource.PLAYERS, 1.2f, 1f);
        level.sendParticles(ParticleTypes.FLASH, at.x, at.y, at.z, 3, 0.2, 0.2, 0.2, 0);
        Vfx.flash(level, at, Vfx.NEUTRAL, 6f);
        int blinded = 0;
        for (LivingEntity e : level.getEntitiesOfClass(LivingEntity.class, new AABB(at, at).inflate(FLASH_RADIUS))) {
            Vec3 to = at.subtract(e.getEyePosition());
            if (!e.isAlive() || e.isSpectator() || to.length() > FLASH_RADIUS || to.normalize().dot(Vec3.directionFromRotation(0, e.getYHeadRot())) < 0.1
                    || level.clip(new ClipContext(e.getEyePosition(), at, ClipContext.Block.VISUAL, ClipContext.Fluid.NONE, e)).getType() != HitResult.Type.MISS) {
                continue;
            }
            int longer = Byakugan.isActive(e) ? 2 : 1; // eyes that see everything see this too
            if (e instanceof Player) {
                e.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, FLASH_BLIND * longer, 0, false, false), owner);
            } else {
                CombatSystem.stun(e, FLASH_STUN * longer);
                e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, FLASH_BLIND * longer, 2, false, false), owner);
            }
            blinded++;
        }
        return blinded;
    }
}
