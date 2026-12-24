package com.noirm.rinnegan;

import com.noirm.Noirm;
import com.noirm.combat.WaterStreamProjectiles;
import com.noirm.dojutsu.EyeData;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Projectile;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.entity.living.LivingFallEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.entity.living.LivingKnockBackEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * What open rings do for whoever carries them without a key being pressed (the owner: "the eyes of god ... you should be near
 * invincible"): blows lose most of their weight, what is thrown stops in the air, no gaze takes hold, and chakra comes back fast enough
 * to be spent like a god spends it.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class RinneBody {
    /** The share of a blow that still lands: one eye, both, and both when every path has been practised. */
    public static final float ONE_TAKES = 0.7f, BOTH_TAKE = 0.5f, MASTERED_TAKE = 0.3f;
    /** How much faster chakra comes back while the rings are open. */
    public static final float ONE_REGEN = 1.8f, BOTH_REGEN = 3f;
    /** Chakra for one arrow or kunai stopped in the air. */
    private static final float STOP_COST = 3f;

    /** A fall of more blocks than this ends on a ring one can see. */
    private static final float SOFT = 6f;

    private RinneBody() {}

    private static RinneData open(LivingEntity body) {
        return body instanceof Player player ? ShinobiCapability.get(player).filter(d -> d.eyes().isRinneOpen()).map(d -> d.eyes().rinne()).orElse(null) : null;
    }

    /** Are both rings of {@code body} its own, and open? */
    public static boolean whole(LivingEntity body) {
        RinneData rinne = open(body);
        return rinne != null && rinne.eyes() == RinneData.Eyes.BOTH;
    }

    /** How well the whole wheel is known, 0-1 (half of it after 160 uses of any path). */
    public static float wisdom(RinneData rinne) {
        float used = 0f;
        for (RinnePath path : RinnePath.values()) {
            used += rinne.used(path);
        }
        return used / (used + 160f);
    }

    /** The share of a blow {@code body} still takes. */
    public static float takes(LivingEntity body) {
        RinneData rinne = open(body);
        if (rinne == null) {
            return Rinnegan.isOpen(body) ? ONE_TAKES : 1f; // a ninja that carries them
        }
        return switch (rinne.eyes()) {
            case ONE -> ONE_TAKES;
            case BOTH -> Mth.lerp(wisdom(rinne), BOTH_TAKE, MASTERED_TAKE);
            default -> 1f;
        };
    }

    /** Chakra regeneration × this. */
    public static float regen(EyeData eyes) {
        return !eyes.isRinneOpen() ? 1f : switch (eyes.rinne().eyes()) {
            case ONE -> ONE_REGEN;
            case BOTH -> BOTH_REGEN;
            default -> 1f;
        };
    }

    @SubscribeEvent
    public static void ringedHurt(LivingHurtEvent event) {
        if (event.getEntity() instanceof Player player && ShinobiCapability.get(player).map(d -> d.eyes().rinne().choosing() || d.eyes().rinne().meeting()).orElse(false)) {
            event.setCanceled(true); // the world has stopped for them
            return;
        }
        if (!event.getEntity().level().isClientSide() && !event.getSource().is(DamageTypeTags.BYPASSES_INVULNERABILITY) && event.getSource().getEntity() != null) {
            event.setAmount(event.getAmount() * takes(event.getEntity()));
        }
    }

    @SubscribeEvent
    public static void ringedShoved(LivingKnockBackEvent event) {
        if (whole(event.getEntity())) {
            event.setStrength(event.getStrength() * 0.35f);
        }
    }

    /** Two open rings push back at the ground before it hurts; one softens it. */
    @SubscribeEvent
    public static void ringedLands(LivingFallEvent event) {
        LivingEntity body = event.getEntity();
        if (open(body) == null || event.getDistance() <= 3f || RinneArms.out(body)) {
            return;
        }
        event.setDamageMultiplier(event.getDamageMultiplier() * (whole(body) ? 0f : takes(body)));
        if (whole(body) && event.getDistance() > SOFT && body.level() instanceof ServerLevel level) {
            float wide = Mth.clamp(event.getDistance() * 0.22f, 2f, 9f);
            Rinnegan.ripple(level, body.position().add(0, 0.15, 0), 0.4f, wide, 14, 0.9f, 0.8f, RinnePath.DEVA.color(), RinnePackets.Ripple.FLAT | RinnePackets.Ripple.DUST);
            level.playSound(null, body.getX(), body.getY(), body.getZ(), com.noirm.sound.NoirmSounds.RINNE_PUSH.get(), SoundSource.PLAYERS, 0.8f, 1.25f);
        }
    }

    /** What is thrown at two open rings, from whichever side, stops at a small ring in the air and falls. */
    @SubscribeEvent
    public static void ringedShot(ProjectileImpactEvent event) {
        Projectile shot = event.getProjectile();
        if (!(shot.level() instanceof ServerLevel level) || event.getImpactResult() != ProjectileImpactEvent.ImpactResult.DEFAULT
                || !(event.getRayTraceResult() instanceof EntityHitResult hit) || !(hit.getEntity() instanceof Player player) || shot.getOwner() == player
                || !WaterStreamProjectiles.turnable(shot) || !whole(player)) {
            return;
        }
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null || !data.tryConsumeChakra(STOP_COST)) {
            return;
        }
        Vec3 motion = shot.getDeltaMovement();
        Rinnegan.ripple(level, shot.position(), 0.1f, 1.3f, 9, 0.8f, 0.35f, data.eyes().rinne().path().color(), 0);
        level.playSound(null, shot.getX(), shot.getY(), shot.getZ(), SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.9f, 0.55f);
        shot.setDeltaMovement(motion.scale(-0.06).add(0, -0.05, 0));
        shot.hurtMarked = true;
        event.setImpactResult(ProjectileImpactEvent.ImpactResult.SKIP_ENTITY);
    }
}
