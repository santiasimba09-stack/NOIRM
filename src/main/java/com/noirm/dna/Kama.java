package com.noirm.dna;

import com.noirm.Noirm;
import com.noirm.player.ShinobiData;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;

/**
 * Kāma in a simple first form (docs/WAVE_GENETICS.md; the full system, with the Ōtsutsuki boss, is a later wave): a
 * god's backup living in your palm. The owner's answers: it grows <b>only when used</b>, the palm <b>blocks chakra
 * only</b>, the stages are palm, spread, horn and gate, and at 100 % the god comes back (for now: a crushing fit and
 * the mark falls back; later: an Ōtsutsuki boss). Using Kāma's release ({@link #RELEASE}) is what feeds it.
 */
public final class Kama {
    public static final String KIND = "kama";
    public static final ResourceLocation RELEASE = Noirm.id("kama/kama_release");
    /** Takeover per second while the release is on. */
    public static final float GROWTH = 0.5f;
    /** The palm: chance to swallow a chakra attack (not a punch or a blade), and the chakra it gives back. */
    public static final float ABSORB_CHANCE = 0.25f, ABSORB_CHAKRA = 10f;
    /** Stage thresholds: spread, horn, gate. */
    public static final float SPREAD = 25f, HORN = 50f, GATE = 80f;
    /** At 100 %: where the mark falls back to after the fit. */
    public static final float AFTER_FIT = 70f;

    private Kama() {}

    /** 0 palm, 1 spread, 2 horn, 3 gate. */
    public static int stage(float kama) {
        return kama >= GATE ? 3 : kama >= HORN ? 2 : kama >= SPREAD ? 1 : 0;
    }

    public static String stageKey(float kama) {
        return switch (stage(kama)) {
            case 1 -> "spread";
            case 2 -> "horn";
            case 3 -> "gate";
            default -> "palm";
        };
    }

    /** Whether {@code data}'s Kāma is known and working. */
    public static boolean active(ShinobiData data) {
        return Births.body(data, KIND) && !data.dna().birthSecret();
    }

    /** Once a second while the release is on: the mark spreads. */
    public static void feed(Player player, ShinobiData data, float amount) {
        DnaData dna = data.dna();
        if (amount > 0f && com.noirm.mind.MindData.flag(player, com.noirm.mind.MindData.KAMA_RESOLVE)) {
            amount *= com.noirm.mind.MindWays.KAMA_RESOLVE_FACTOR; // you stood before the vessel in your mind and walked away
        }
        int before = stage(dna.kama());
        dna.setKama(dna.kama() + amount);
        int after = stage(dna.kama());
        if (after > before) {
            player.sendSystemMessage(Component.translatable("message.noirm.kama.stage." + stageKey(dna.kama())).withStyle(ChatFormatting.DARK_PURPLE));
        }
        if (dna.kama() >= 100f) {
            godWakes(player, data);
        }
        data.markPowersDirty();
    }

    /** 100 %: the god tries to come back. For now a fit; the Ōtsutsuki boss comes with the Kāma wave. */
    public static void godWakes(Player player, ShinobiData data) {
        data.dna().setKama(AFTER_FIT);
        com.noirm.jutsu.ModeSystem.end(player);
        player.addEffect(new MobEffectInstance(MobEffects.WITHER, 20 * 8, 1, false, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN, 20 * 8, 3, false, false, true));
        player.addEffect(new MobEffectInstance(MobEffects.DARKNESS, 20 * 8, 0, false, false, true));
        player.level().playSound(null, player.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.PLAYERS, 1.5f, 0.6f);
        player.sendSystemMessage(Component.translatable("message.noirm.kama.god_wakes").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.BOLD));
    }

    /** A chakra attack: projectiles, magic and explosions (not punches or blades). */
    public static boolean chakraAttack(DamageSource source) {
        return source.is(DamageTypes.MAGIC) || source.is(DamageTypes.INDIRECT_MAGIC) || source.is(DamageTypes.EXPLOSION)
                || source.is(DamageTypes.PLAYER_EXPLOSION)
                || source.getDirectEntity() != null && source.getEntity() != null && source.getDirectEntity() != source.getEntity();
    }

    /** The palm swallows a chakra attack now and then. Returns true if it did (the damage is cancelled). */
    public static boolean absorb(Player player, ShinobiData data, DamageSource source, float roll) {
        if (!active(data) || !chakraAttack(source) || roll >= ABSORB_CHANCE) {
            return false;
        }
        data.setChakra(Math.min(data.getMaxChakra(), data.getChakra() + ABSORB_CHAKRA));
        if (player.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.REVERSE_PORTAL, player.getX(), player.getY() + 1.1, player.getZ(), 12, 0.3, 0.3, 0.3, 0.05);
        }
        player.level().playSound(null, player.blockPosition(), SoundEvents.ENDERMAN_TELEPORT, SoundSource.PLAYERS, 0.6f, 0.5f);
        return true;
    }
}
