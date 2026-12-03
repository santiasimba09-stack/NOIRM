package com.noirm.jiraiya;

import com.noirm.Noirm;
import com.noirm.jutsu.JutsuContext;
import com.noirm.master.Apprentices;
import com.noirm.player.ShinobiCapability;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.WeakHashMap;

/**
 * Frog Kata (蛙組手, wave "Jiraiya"): a taijutsu stance you switch on with its jutsu. Every blow that lands stretches
 * your reach a little ({@link #REACH_PER_HIT}, up to {@link #MAX_REACH}): the nature energy around you hits before
 * your fist does. {@link #RESET_TICKS} without landing one and the reach drops back. A dodge in the stance makes the
 * next blow reach {@link #DODGE_BONUS} further. Each blow costs {@link #STAMINA_PER_HIT} stamina. In Sage Mode the
 * stance hits harder ({@link #SAGE_DAMAGE}).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class FrogKata {
    public static final float REACH_PER_HIT = 0.5f, MAX_REACH = 2.5f, DODGE_BONUS = 1f;
    public static final int RESET_TICKS = 40;
    public static final float STAMINA_PER_HIT = 1.5f;
    public static final float SAGE_DAMAGE = 1.25f;

    /** One fighter's stance. */
    public static final class Stance {
        public int combo;
        public long lastHit;
        public boolean dodged;
    }

    private static final Map<LivingEntity, Stance> STANCES = new WeakHashMap<>();

    private FrogKata() {}

    public static boolean active(LivingEntity entity) {
        return STANCES.containsKey(entity);
    }

    public static Stance stance(LivingEntity entity) {
        return STANCES.get(entity);
    }

    /** {@code frog_kata}: into the stance, or out of it. */
    public static void toggle(JutsuContext ctx) {
        LivingEntity caster = ctx.caster();
        if (STANCES.remove(caster) != null) {
            if (caster instanceof Player p) {
                p.displayClientMessage(Component.translatable("message.noirm.frog_kata.off").withStyle(ChatFormatting.GRAY), true);
            }
            return;
        }
        STANCES.put(caster, new Stance());
        ctx.level().sendParticles(ParticleTypes.HAPPY_VILLAGER, caster.getX(), caster.getY() + 0.2, caster.getZ(), 12, 0.6, 0.1, 0.6, 0.02);
        ctx.level().playSound(null, caster.blockPosition(), SoundEvents.FROG_LONG_JUMP, SoundSource.PLAYERS, 1f, 0.8f);
        if (caster instanceof Player p) {
            p.displayClientMessage(Component.translatable("message.noirm.frog_kata.on").withStyle(ChatFormatting.GREEN), true);
        }
    }

    /** The extra reach right now (0 outside the stance). */
    public static float reachBonus(LivingEntity entity) {
        Stance s = STANCES.get(entity);
        if (s == null) {
            return 0f;
        }
        if (entity.level().getGameTime() - s.lastHit > RESET_TICKS) {
            s.combo = 0;
        }
        return Math.min(MAX_REACH, s.combo * REACH_PER_HIT) + (s.dodged ? DODGE_BONUS : 0f);
    }

    /** A dodge in the stance (the evasion system calls this): the next blow reaches further. */
    public static void onDodge(LivingEntity entity) {
        Stance s = STANCES.get(entity);
        if (s != null) {
            s.dodged = true;
        }
    }

    @SubscribeEvent
    public static void onHurt(LivingHurtEvent event) {
        if (!(event.getSource().getEntity() instanceof LivingEntity attacker) || event.getSource().getDirectEntity() != attacker
                || attacker.level().isClientSide()) {
            return;
        }
        Stance s = STANCES.get(attacker);
        if (s == null) {
            return;
        }
        long now = attacker.level().getGameTime();
        if (now - s.lastHit > RESET_TICKS) {
            s.combo = 0;
        }
        s.combo++;
        s.lastHit = now;
        s.dodged = false;
        if (com.noirm.senjutsu.SageMode.isActive(attacker)) {
            event.setAmount(event.getAmount() * SAGE_DAMAGE);
        }
        if (attacker instanceof Player p) {
            ShinobiCapability.get(p).ifPresent(d -> d.setStamina(Math.max(0f, d.getStamina() - STAMINA_PER_HIT)));
            Apprentices.progress(p, "frog_kata", 1f);
            p.displayClientMessage(Component.translatable("message.noirm.frog_kata.combo", s.combo,
                    String.format(java.util.Locale.ROOT, "%.1f", reachBonus(p))).withStyle(ChatFormatting.GREEN), true);
        }
        if (attacker.level() instanceof ServerLevel level) {
            var t = event.getEntity();
            level.sendParticles(ParticleTypes.SWEEP_ATTACK, t.getX(), t.getY() + t.getBbHeight() * 0.6, t.getZ(), 1, 0, 0, 0, 0);
        }
    }

    @SubscribeEvent
    public static void onStopped(ServerStoppedEvent event) {
        STANCES.clear();
    }
}
