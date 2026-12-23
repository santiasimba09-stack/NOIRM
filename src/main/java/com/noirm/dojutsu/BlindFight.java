package com.noirm.dojutsu;

import com.noirm.Noirm;
import com.noirm.ally.Crew;
import com.noirm.combat.CombatPhase;
import com.noirm.combat.CombatState;
import com.noirm.combat.CombatStates;
import com.noirm.data.BodyMaps;
import com.noirm.network.MistPackets;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.science.TrainingGear;
import com.noirm.sound.NoirmSounds;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;

/**
 * Fighting blind (docs/WAVE_MANGEKYO.md): eyes the Mangekyō has put out, or a blindfold. What you can't see you hear:
 * footsteps and blows ring on the ground where they are, as in Zabuza's mist. It is learned, by fighting and dodging
 * without sight ({@link EyeArts#hearingXp}):
 * <ol>
 *   <li>steps and swings, close by;</li>
 *   <li>further, and a blow being drawn back against you rings before it comes;</li>
 *   <li>further still, and even whoever stands still: you hear them breathe.</li>
 * </ol>
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class BlindFight {
    /** Hearing XP for each level, and how far each hears. */
    public static final int[] LEVEL_XP = {0, 60, 240};
    public static final double[] RANGE = {12, 18, 26};
    /** Hearing XP: a second of fighting blind, a real blow dodged or parried blind. */
    public static final int XP_SECOND = 1, XP_DODGE = 5;
    public static final double BREATH = 12;
    private static final int EVERY = 2;
    private static final double STEP = 0.95;

    /** What one body has made of noise since it was last listened to. */
    private static final class Trace {
        Vec3 last;
        double walked;
        long swing = -1;
        long at = -1;
        float loud;
        boolean drawn;
    }

    private static final Map<LivingEntity, Trace> TRACES = BodyMaps.weak();

    private BlindFight() {}

    /** Without sight: every eye gone dark, or a cloth over them. */
    public static boolean isBlind(Player player) {
        return TrainingGear.blindfolded(player) || eyesGone(player);
    }

    public static boolean eyesGone(Player player) {
        return ShinobiCapability.get(player).map(d -> d.eyes().hasMangekyo() && !d.eyes().isEternal() && d.eyes().isBlind()).orElse(false);
    }

    /** 1–3. */
    public static int level(ShinobiData data) {
        int xp = data.eyes().arts().hearingXp();
        return xp >= LEVEL_XP[2] ? 3 : xp >= LEVEL_XP[1] ? 2 : 1;
    }

    @SubscribeEvent
    public static void blindTick(TickEvent.PlayerTickEvent event) {
        if (event.phase == TickEvent.Phase.END && event.player instanceof ServerPlayer player && player.tickCount % EVERY == 0 && isBlind(player)) {
            ShinobiCapability.get(player).ifPresent(data -> listen(player, data));
        }
    }

    /** Hears what moves round {@code player}. Returns how many were heard (public for tests). */
    public static int listen(Player player, ShinobiData data) {
        int level = level(data);
        if (player instanceof ServerPlayer server && player.tickCount % 20 == 0) {
            NoirmNetwork.sendToPlayer(server, new EyeArtPackets.Hearing(level, eyesGone(player)));
            if (CombatStates.get(player).isCombatMode()) {
                learn(player, XP_SECOND);
            }
        }
        double range = RANGE[level - 1];
        int heard = 0;
        for (LivingEntity e : player.level().getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(range),
                o -> o != player && o.isAlive() && !o.isSpectator() && o.distanceToSqr(player) <= range * range)) {
            float loud = noise(e);
            Trace trace = TRACES.get(e);
            boolean foe = !Crew.sameSide(player, e);
            boolean drawing = level >= 2 && foe && drawsOn(e, player);
            if (drawing && !trace.drawn) { // the breath before the blow
                loud = 1f;
                if (player instanceof ServerPlayer server) {
                    server.playNotifySound(NoirmSounds.SWING_LIGHT.get(), SoundSource.HOSTILE, 0.5f, 1.8f);
                }
            }
            trace.drawn = drawing;
            if (loud <= 0f && level >= 3 && (player.tickCount + e.getId()) % 24 < EVERY && e.distanceToSqr(player) < BREATH * BREATH) {
                loud = 0.16f;
            }
            if (loud > 0f) {
                heard++;
                if (player instanceof ServerPlayer server) {
                    float near = (float) (1 - 0.6 * e.distanceTo(player) / range);
                    NoirmNetwork.sendToPlayer(server, new MistPackets.Ripple(e.position(), loud * near, foe));
                }
            }
        }
        return heard;
    }

    /** How loud {@code e} was since the last listen (0: nothing), once for every listener of this tick. */
    private static float noise(LivingEntity e) {
        Trace trace = TRACES.computeIfAbsent(e, k -> new Trace());
        long now = e.level().getGameTime();
        if (trace.at == now) {
            return trace.loud;
        }
        double moved = trace.last == null || now - trace.at > EVERY * 4 ? 0 : e.position().subtract(trace.last).horizontalDistance();
        trace.at = now;
        trace.last = e.position();
        trace.loud = 0;
        if (moved > 3) {
            trace.walked = 0; // a vanish makes no footsteps
        } else if (e.onGround() || e.isInWater()) {
            trace.walked += moved;
            if (trace.walked >= (e.isShiftKeyDown() ? STEP * 2 : STEP)) {
                trace.walked = 0;
                trace.loud = e.isShiftKeyDown() ? 0.12f : e.isSprinting() ? 0.7f : 0.42f;
            }
        }
        CombatState state = CombatStates.getIfPresent(e);
        if (state != null && state.moveSerial() != trace.swing) {
            trace.loud = trace.swing < 0 || state.phase() == CombatPhase.IDLE ? trace.loud : 0.85f;
            trace.swing = state.moveSerial();
        }
        return trace.loud;
    }

    private static boolean drawsOn(LivingEntity e, Player player) {
        CombatState state = CombatStates.getIfPresent(e);
        return state != null && state.phase() == CombatPhase.WINDUP && e.distanceTo(player) < 5
                && e.getViewVector(1f).dot(player.position().subtract(e.position()).normalize()) > 0.4;
    }

    /** {@code player} slipped or turned a real blow: without sight, that is what teaches it. */
    public static void onEvaded(Player player) {
        if (!player.level().isClientSide() && isBlind(player)) {
            learn(player, XP_DODGE);
        }
    }

    static void learn(Player player, int xp) {
        ShinobiCapability.get(player).ifPresent(data -> {
            int before = level(data);
            data.eyes().arts().addHearingXp(xp);
            int after = level(data);
            if (after > before) {
                player.displayClientMessage(Component.translatable("message.noirm.blind_fight." + after).withStyle(ChatFormatting.AQUA), false);
            }
        });
    }
}
