package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.entity.SparringNinja;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.Vfx;
import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.List;

/**
 * Whoever fell comes back: a green light gathers where they fell, rings run into it, and they are lying there, and sit up, and don't know
 * what happened. Whoever brought them back they never raise a hand against. For a whole village it goes out from the caller like a wave.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RinneReturn {
    /** In a body's own data: who brought it back; and that it is back at all (nobody takes it out of the world for being dead). */
    public static final String BY = "noirm_returned_by", BACK = "noirm_returned";
    /** Ticks until the light is a body, and until that body stands and looks round. */
    public static final int GATHERS = 44, SITS = 70;
    static final int COLOR = 0x8CF0B4;
    private static final int LINES = 10;

    private RinneReturn() {}

    /** Whose light {@code by} looks at: the nearest to the middle of their view, or null. */
    static WheelDead.Dead looked(LivingEntity by, List<WheelDead.Dead> round) {
        Vec3 eye = by.getEyePosition(), look = by.getLookAngle();
        WheelDead.Dead best = null;
        double most = 0;
        for (WheelDead.Dead one : round) {
            Vec3 off = one.at().add(0, 0.6, 0).subtract(eye);
            double far = off.length(), turned = off.normalize().dot(look), needs = Math.cos(Math.atan2(1.1, far));
            if (turned > needs && turned - needs > most - 1e-9) {
                most = turned - needs;
                best = one;
            }
        }
        return best;
    }

    /** One of them, {@code after} ticks from now. */
    public static void bring(LivingEntity by, WheelDead.Dead one, int after) {
        bring(by, one, after, false);
    }

    /** {@code weak}: a soul that was held for a while, and still shakes. */
    static void bring(LivingEntity by, WheelDead.Dead one, int after, boolean weak) {
        ServerLevel level = (ServerLevel) by.level();
        WheelDead dead = WheelDead.of(level.getServer());
        if (dead.find(one.id()) == null) {
            return;
        }
        dead.forget(one.id());
        Vec3 at = stands(level, one.at());
        RinneClock.later(level, 1 + after, () -> {
            RinneArts.sound(level, at, NoirmSounds.RINNE_RETURN.get(), 1.6f, 0.95f + level.random.nextFloat() * 0.1f);
            for (int i = 0; i < 4; i++) {
                int k = i;
                RinneClock.later(level, 1 + i * 9, () -> {
                    Rinnegan.ripple(level, at.add(0, 0.08, 0), 4.2f - 0.5f * k, 0.3f, 16, 0.9f, 0.5f, COLOR, RinnePackets.Ripple.FLAT);
                    Vfx.burst(level, Vfx.spark(COLOR, 0.10f, 26), at.add(0, 0.3 + k * 0.35, 0), 14, 0.5, 0.05);
                });
            }
        });
        RinneClock.later(level, 1 + after + GATHERS, () -> wakes(level, by, one, at, weak));
    }

    /** Room for somebody where they fell, or above it. */
    private static Vec3 stands(ServerLevel level, Vec3 at) {
        BlockPos p = BlockPos.containing(at.x, at.y + 0.2, at.z);
        for (int up = 0; up < 24; up++) {
            if (!level.getBlockState(p.above(up)).blocksMotion() && !level.getBlockState(p.above(up + 1)).blocksMotion()) {
                return up == 0 ? RinneBells.floor(level, at.add(0, 1, 0)) : new Vec3(at.x, p.getY() + up, at.z);
            }
        }
        return at;
    }

    private static void wakes(ServerLevel level, LivingEntity by, WheelDead.Dead one, Vec3 at, boolean weak) {
        LivingEntity body = one.rise(level, at, level.random.nextFloat() * 360f);
        if (body == null) {
            return;
        }
        body.getPersistentData().putUUID(BY, Kin.head(by));
        body.getPersistentData().putBoolean(BACK, true);
        RinneDeed.did(by, RinneDeed.WOKEN, 1);
        if (body instanceof SparringNinja ninja) {
            if (ninja.isYielded()) {
                ninja.setPose(net.minecraft.world.entity.Pose.STANDING);
            }
            ninja.setLastHurtByMob(null);
            ninja.setNoAi(true);
        }
        if (body instanceof Mob mob) {
            mob.setTarget(null);
        }
        if (weak) {
            body.setHealth(body.getMaxHealth() * 0.4f);
            body.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.WEAKNESS, 2400, 1));
            body.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN, 1200, 0));
        }
        level.addFreshEntity(body);
        if (WheelDead.pet(body)) {
            pet(level, by, body);
            return;
        }
        RinneReckoning.woke(level, body, by);
        boolean hates = body instanceof SparringNinja ninja && RinneGrudge.takes(level, ninja, one.by());
        RinneArts.pose(body, "up", SITS);
        Vec3 heart = body.getBoundingBox().getCenter();
        Rinnegan.ripple(level, heart, 0.2f, 3.4f, 18, 0.9f, 0.6f, COLOR, 0);
        Vfx.burst(level, Vfx.spark(COLOR, 0.14f, 30), heart, 22, 0.4, 0.14);
        RinneClock.later(level, SITS, () -> {
            if (body instanceof SparringNinja ninja) {
                ninja.setNoAi(false);
            }
            if (hates && body instanceof SparringNinja ninja && body.isAlive()) {
                RinneGrudge.goes(level, ninja);
                return;
            }
            if (body.isAlive() && by.isAlive() && by.level() == level && body.distanceTo(by) < 48) {
                body.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, by.getEyePosition());
                if (by instanceof Player player && (body instanceof SparringNinja || body instanceof net.minecraft.world.entity.npc.AbstractVillager)) {
                    player.sendSystemMessage(Component.translatable("message.noirm.rinnegan.woke", body.getDisplayName(),
                            Component.translatable("message.noirm.rinnegan.woke." + (1 + level.random.nextInt(LINES)))).withStyle(ChatFormatting.GRAY));
                }
            }
        });
    }

    /** An animal doesn't ask what happened. It shakes itself, and comes. */
    private static void pet(ServerLevel level, LivingEntity by, LivingEntity body) {
        Vec3 heart = body.getBoundingBox().getCenter();
        Rinnegan.ripple(level, heart, 0.2f, 2.8f, 18, 0.8f, 0.5f, COLOR, 0);
        Vfx.burst(level, Vfx.spark(COLOR, 0.14f, 30), heart, 18, 0.4, 0.12);
        if (body instanceof net.minecraft.world.entity.TamableAnimal tame) {
            tame.setOrderedToSit(false);
            tame.setInSittingPose(false);
        }
        RinneClock.later(level, 24, () -> {
            if (body.isAlive() && by.isAlive() && by.level() == level && body instanceof Mob mob) {
                mob.getLookControl().setLookAt(by, 60, 60);
                mob.playAmbientSound();
                mob.getNavigation().moveTo(by, 1.35);
                level.sendParticles(net.minecraft.core.particles.ParticleTypes.HEART, body.getX(), body.getEyeY() + 0.4, body.getZ(), 6, 0.4, 0.3, 0.4, 0.02);
                if (by instanceof Player player) {
                    player.sendSystemMessage(Component.translatable("message.noirm.rinnegan.woke.pet." + level.random.nextInt(3), body.getDisplayName()).withStyle(ChatFormatting.GRAY));
                }
            }
        });
    }

    /** All of {@code round}, the nearest first: the light goes out from {@code by} over everything, and they get up behind it. */
    static void everybody(LivingEntity by, List<WheelDead.Dead> round) {
        ServerLevel level = (ServerLevel) by.level();
        RinneArts.pose(by, "everybody", 90);
        RinneArts.sound(level, by.position(), NoirmSounds.RINNE_RETURN.get(), 6f, 0.7f);
        RinneArts.sound(level, by.position(), NoirmSounds.RINNE_BOWL.get(), 5f, 0.5f);
        double far = round.stream().mapToDouble(d -> d.at().distanceTo(by.position())).max().orElse(20);
        Rinnegan.ripple(level, by.position().add(0, 0.2, 0), 1f, (float) far + 24, 80, 1.3f, 3f, COLOR, RinnePackets.Ripple.FLAT);
        Rinnegan.ripple(level, by.getEyePosition().add(0, 1, 0), 0.5f, (float) far + 30, 90, 0.7f, 4f, COLOR, 0);
        for (int t = 0; t < 60; t += 3) { // sparks go up everywhere the wave has been
            float share = t / 60f;
            RinneClock.later(level, 1 + t, () -> {
                for (int i = 0; i < 7; i++) {
                    float a = level.random.nextFloat() * Mth.TWO_PI;
                    double r = far * share;
                    Vec3 p = RinneBells.floor(level, by.position().add(Mth.cos(a) * r, 6, Mth.sin(a) * r));
                    Vfx.burst(level, Vfx.spark(COLOR, 0.16f, 50), p.add(0, 0.4, 0), 5, 0.6, 0.10);
                }
            });
        }
        for (WheelDead.Dead one : round) {
            bring(by, one, 20 + (int) Math.round(one.at().distanceTo(by.position()) / Math.max(1, far) * 60) + level.random.nextInt(8));
        }
        RinneClock.later(level, 200, () -> { // and then all of them know who it was
            for (LivingEntity body : level.getEntitiesOfClass(LivingEntity.class, new AABB(by.position(), by.position()).inflate(far + 8), e -> e.getPersistentData().hasUUID(BY) && Kin.head(by).equals(e.getPersistentData().getUUID(BY)))) {
                body.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, by.getEyePosition());
                RinneArts.pose(body, "bow_down", 70);
            }
            if (by instanceof ServerPlayer player) {
                Rinnegan.tell(player, "message.noirm.rinnegan.all_back", round.size());
                RinneCompany.sees(player, "woken");
            }
        });
    }

    /** Was {@code body} brought back by {@code by}? */
    public static boolean broughtBack(LivingEntity body, LivingEntity by) {
        return body.getPersistentData().hasUUID(BY) && Kin.head(by).equals(body.getPersistentData().getUUID(BY));
    }

    /** Nobody raises a hand against whoever gave them their life back. */
    @SubscribeEvent
    public static void neverYou(LivingChangeTargetEvent event) {
        LivingEntity to = event.getNewTarget();
        if (to != null && event.getEntity().getPersistentData().hasUUID(BY) && Kin.head(to).equals(event.getEntity().getPersistentData().getUUID(BY))) {
            event.setCanceled(true);
        }
    }

    // ---------------------------------------------------------------- the wheel turns once more

    private static final int AGAIN = 10, HONEST = 5;

    /** Whoever has every ring of this path stands up again where they fell, once in ten days (in five, if they told the Sage the truth). */
    @net.minecraftforge.eventbus.api.SubscribeEvent(priority = net.minecraftforge.eventbus.api.EventPriority.HIGH)
    public static void onceMore(net.minecraftforge.event.entity.living.LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !RinneMastery.has(player, RinnePath.OUTER, 5) || event.getSource().is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) {
            return;
        }
        com.noirm.player.ShinobiData data = com.noirm.player.ShinobiCapability.get(player).orElse(null);
        long day = Rinnegan.day(player.level());
        if (data == null || data.eyes().isBlind() || day - data.eyes().rinne().lastLife() < (data.eyes().rinne().honest() ? HONEST : AGAIN)) {
            return;
        }
        event.setCanceled(true);
        data.eyes().rinne().lived(day);
        player.setHealth(player.getMaxHealth());
        player.removeAllEffects();
        player.clearFire();
        player.fallDistance = 0;
        player.invulnerableTime = 60;
        ServerLevel level = player.serverLevel();
        RinneArts.pose(player, "rise", RinneSix.RISES);
        Rinnegan.ripple(level, player.position().add(0, 1, 0), 16f, 0.3f, 24, 1.3f, 1.4f, COLOR, 0);
        RinneClock.later(level, 24, () -> {
            Rinnegan.ripple(level, player.position().add(0, 1, 0), 0.4f, 26f, 34, 1.3f, 1.8f, COLOR, RinnePackets.Ripple.COLOUR);
            RinneArts.sound(level, player.position(), com.noirm.sound.NoirmSounds.RINNE_BOWL.get(), 3f, 0.7f);
        });
        RinneArts.sound(level, player.position(), com.noirm.sound.NoirmSounds.RINNE_TURN.get(), 2f, 0.4f);
        Rinnegan.tell(player, "message.noirm.rinnegan.once_more", data.eyes().rinne().honest() ? HONEST : AGAIN);
    }
}
