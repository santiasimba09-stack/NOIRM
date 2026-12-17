package com.noirm.combat;

import com.noirm.Noirm;
import net.minecraft.core.Holder;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;

import java.lang.reflect.Method;
import java.util.function.BooleanSupplier;

/**
 * A many-palm move is one blow to everyone watching: the victim cries out on its first palm, and the later palms land
 * quiet. {@link #quietly} runs a later palm's damage with the victim's hurt cry muted (only that sound: a hit
 * sound, a guard's clang or the death cry still plays). It works by where the sound plays rather than the victim's
 * {@code setSilent}, which a player's cry ignores. The victim's own client also plays its cry from the damage event;
 * client.HurtCryThrottle keeps that to vanilla's pace.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class QuietPalms {
    /** LivingEntity.getHurtSound(DamageSource) (SRG name), looked up once; null if it can't be found. */
    private static final Method HURT_SOUND = find();

    /** The victim of the later palm landing now (only inside {@link #quietly}), and the cry it would make. */
    private static LivingEntity victim;
    private static SoundEvent cry;

    private QuietPalms() {
    }

    private static Method find() {
        try {
            return ObfuscationReflectionHelper.findMethod(LivingEntity.class, "m_7975_", DamageSource.class);
        } catch (RuntimeException e) {
            Noirm.LOGGER.warn("NOIRM: no getHurtSound to read; quiet palms mute any hurt sound at the victim", e);
            return null;
        }
    }

    /** The cry {@code entity} makes when {@code source} hurts it, or null when unknown (any hurt sound matches then). */
    static SoundEvent hurtSound(LivingEntity entity, DamageSource source) {
        if (HURT_SOUND == null || source == null) {
            return null;
        }
        try {
            return (SoundEvent) HURT_SOUND.invoke(entity, source);
        } catch (ReflectiveOperationException | RuntimeException e) {
            return null;
        }
    }

    /** Runs {@code hurt} (a later palm landing on {@code target} as {@code source}) with the target's hurt cry muted. */
    public static boolean quietly(LivingEntity target, DamageSource source, BooleanSupplier hurt) {
        LivingEntity wasVictim = victim;
        SoundEvent wasCry = cry;
        victim = target;
        cry = hurtSound(target, source);
        try {
            return hurt.getAsBoolean();
        } finally {
            victim = wasVictim;
            cry = wasCry;
        }
    }

    /**
     * Whether {@code sound}, played at {@code at} in {@code level}, is a quiet palm's victim crying out: its hurt
     * sound, at its spot, while it lives (a palm that kills is heard).
     */
    public static boolean muted(Level level, Vec3 at, SoundEvent sound) {
        LivingEntity v = victim;
        if (v == null || sound == null || v.level() != level || v.isDeadOrDying() || v.position().distanceToSqr(at) >= 1.0e-6) {
            return false;
        }
        SoundEvent expected = cry;
        return expected != null ? expected == sound || expected.getLocation().equals(sound.getLocation())
                : sound.getLocation().getPath().contains("hurt");
    }

    private static SoundEvent value(Holder<SoundEvent> holder) {
        return holder == null ? null : holder.value();
    }

    /** A sound played at a spot: cancelled if it is a quiet palm's victim crying out. */
    @SubscribeEvent
    public static void atPosition(PlayLevelSoundEvent.AtPosition event) {
        if (!event.getLevel().isClientSide() && muted(event.getLevel(), event.getPosition(), value(event.getSound()))) {
            event.setCanceled(true);
        }
    }

    /** The same, for a sound played from the victim itself. */
    @SubscribeEvent
    public static void atEntity(PlayLevelSoundEvent.AtEntity event) {
        if (!event.getLevel().isClientSide() && event.getEntity() != null
                && muted(event.getLevel(), event.getEntity().position(), value(event.getSound()))) {
            event.setCanceled(true);
        }
    }
}
