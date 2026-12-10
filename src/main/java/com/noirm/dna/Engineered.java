package com.noirm.dna;

import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;

import java.util.function.BiConsumer;

/**
 * Kawaki's engineered body in a simple first form (docs/WAVE_GENETICS.md: G1 now, the full body with Amado in G2): a
 * body packed with microscopic scientific ninja tools. A <b>dial</b> sets how much of it goes into attack (0 = full
 * defence, 1 = full attack). Defence takes less damage and, at full defence, a killing blow leaves you standing once a
 * minute; attack hits harder, and above {@link #HOT} it heats up in a fight until the body <b>shuts down</b> and the
 * dial falls back to {@link #DEFAULT_ATTACK}. The limb forms (blade, spikes, hammer) are mode jutsu in
 * {@code data/noirm/jutsu/engineered/}. The dial is {@code /noirm birth dial <0-100>}.
 */
public final class Engineered {
    public static final String KIND = "engineered";
    /** Canon: 85/15 in battle (TBV ch. 35). */
    public static final float DEFAULT_ATTACK = 0.15f;
    /** Melee damage added at full attack; damage taken at full attack and full defence. */
    public static final float ATTACK_DAMAGE = 0.45f, ATTACK_TAKEN = 0.15f, DEFENCE_TAKEN = -0.35f;
    /** Above this attack share the body heats up while fighting. */
    public static final float HOT = 0.8f;
    /** Heat per second at full attack in a fight, cooling per second otherwise. */
    public static final float HEAT_RATE = 25f, COOL_RATE = 4f;
    /** "In a fight": hurt or hit something in the last this many ticks. */
    public static final int FIGHT_TICKS = 100;
    /** A shutdown: how long (ticks). */
    public static final int SHUTDOWN_TICKS = 20 * 5;
    /** Full defence ("even caught from behind he will never die"): at most this attack share, once per this many ticks. */
    public static final float LAST_STAND_DIAL = 0.05f;
    public static final int LAST_STAND_TICKS = 20 * 60;

    private Engineered() {}

    static void contribute(BiConsumer<String, Float> sink, DnaData dna) {
        float a = dna.dial();
        sink.accept("melee_damage", ATTACK_DAMAGE * a);
        sink.accept("damage_taken", ATTACK_TAKEN * a + DEFENCE_TAKEN * (1f - a));
    }

    /** Sets the dial (0–1). Returns false if this body has no dial. */
    public static boolean setDial(Player player, ShinobiData data, float attack) {
        if (!Births.body(data, KIND)) {
            return false;
        }
        data.dna().setDial(attack);
        data.markPowersDirty();
        return true;
    }

    /** Whether the body is shut down right now. */
    public static boolean shutDown(Player player, ShinobiData data) {
        return data.dna().shutdownUntil() > player.level().getGameTime();
    }

    static void tickSecond(Player player, ShinobiData data) {
        DnaData dna = data.dna();
        long now = player.level().getGameTime();
        boolean fighting = now - player.getLastHurtByMobTimestamp() < FIGHT_TICKS
                || player.tickCount - player.getLastHurtMobTimestamp() < FIGHT_TICKS;
        if (dna.dial() > HOT && fighting && !shutDown(player, data)) {
            dna.setOverheat(dna.overheat() + HEAT_RATE * (dna.dial() - HOT) / (1f - HOT));
            if (dna.overheat() >= 100f) {
                shutdown(player, data);
                return;
            }
        } else {
            dna.setOverheat(dna.overheat() - COOL_RATE);
        }
        if (dna.overheat() > 60f && player.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.CLOUD, player.getX(), player.getY() + 1.4, player.getZ(), 3, 0.3, 0.3, 0.3, 0.01);
        }
    }

    /** The three limb forms an engineered body knows. */
    public static final java.util.List<net.minecraft.resources.ResourceLocation> LIMBS = java.util.List.of(
            com.noirm.Noirm.id("engineered/limb_blade"), com.noirm.Noirm.id("engineered/limb_spikes"), com.noirm.Noirm.id("engineered/limb_hammer"));

    /**
     * Amado's surgery (G2): the body is rebuilt as an engineered one on top of the birth, the limb forms are learned,
     * and {@code surgeon} plants a kill switch (canon: he always keeps one). Returns false if it already is one.
     */
    public static boolean surgery(Player player, ShinobiData data, String surgeon) {
        if (Births.body(data, KIND)) {
            return false;
        }
        DnaData dna = data.dna();
        dna.setSurgery(KIND);
        dna.setDial(DEFAULT_ATTACK);
        dna.setOverheat(0f);
        dna.setMaker(surgeon);
        dna.setKillSwitch(true, false);
        for (net.minecraft.resources.ResourceLocation id : LIMBS) {
            if (com.noirm.jutsu.JutsuData.get(id) != null && data.jutsu().learn(id, false)) {
                data.jutsu().equipIfRoom(id);
            }
        }
        player.sendSystemMessage(Component.translatable("message.noirm.engineered.surgery").withStyle(ChatFormatting.AQUA));
        data.markPowersDirty();
        data.markDirty();
        return true;
    }

    /** Overheated: the body stops for a few seconds and the dial falls back. */
    public static void shutdown(Player player, ShinobiData data) {
        DnaData dna = data.dna();
        dna.setOverheat(0f);
        dna.setDial(DEFAULT_ATTACK);
        dna.setShutdownUntil(player.level().getGameTime() + SHUTDOWN_TICKS);
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, SHUTDOWN_TICKS, 5, false, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, SHUTDOWN_TICKS, 3, false, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.DIG_SLOWDOWN, SHUTDOWN_TICKS, 3, false, false, true));
        player.level().playSound(null, player.blockPosition(), SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.PLAYERS, 1f, 0.5f);
        player.sendSystemMessage(Component.translatable("message.noirm.engineered.shutdown").withStyle(ChatFormatting.RED));
        data.markPowersDirty();
    }

    /**
     * A blow that would kill: at full defence the body takes it and you stay up at half a heart, once a minute.
     * Returns the damage to let through.
     */
    public static float lastStand(Player player, ShinobiData data, float amount) {
        DnaData dna = data.dna();
        long now = player.level().getGameTime();
        if (dna.dial() > LAST_STAND_DIAL || amount < player.getHealth() || now - dna.lastStandAt() < LAST_STAND_TICKS) {
            return amount;
        }
        dna.setLastStandAt(now);
        player.sendSystemMessage(Component.translatable("message.noirm.engineered.last_stand").withStyle(ChatFormatting.AQUA));
        com.noirm.impact.PowerMoments.play(player, com.noirm.impact.PowerMoments.Form.LAST_STAND, 1,
                new com.noirm.vfx.Vfx.Palette(0xE8FFFF, 0x40C8E0, 0x0A2A30, 0xFFFFFF));
        return Math.max(0f, player.getHealth() - 1f);
    }
}
