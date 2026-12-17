package com.noirm.client;

import com.noirm.Noirm;
import net.minecraft.client.Minecraft;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Set;

/**
 * Your own cry when you're hit, at vanilla's pace. Vanilla can't hurt you twice within 10 ticks, so you never cry out
 * faster than that; NOIRM's floods land a palm every couple of ticks, and your client plays your cry from each palm's
 * damage event (the server mutes it for everyone else: CombatSystem.quietly). This lets one cry through per
 * {@link #MIN_GAP} ticks, so a flood is one cry, as it is for anyone watching.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class HurtCryThrottle {
    /** Ticks between two of your own cries (vanilla's hurt invulnerability is 10). */
    public static final int MIN_GAP = 8;

    /** Every sound a player cries out with when hurt (Player.getHurtSound). */
    private static final Set<SoundEvent> CRIES = Set.of(SoundEvents.PLAYER_HURT, SoundEvents.PLAYER_HURT_DROWN,
            SoundEvents.PLAYER_HURT_ON_FIRE, SoundEvents.PLAYER_HURT_FREEZE, SoundEvents.PLAYER_HURT_SWEET_BERRY_BUSH);

    private static long lastCry = Long.MIN_VALUE / 2;

    private HurtCryThrottle() {
    }

    @SubscribeEvent
    public static void onSound(PlayLevelSoundEvent.AtPosition event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null || event.getLevel() != mc.level || event.getSound() == null
                || !CRIES.contains(event.getSound().value()) || event.getPosition().distanceToSqr(mc.player.position()) > 1.0e-4) {
            return;
        }
        long now = mc.level.getGameTime();
        if (now - lastCry < MIN_GAP) {
            event.setCanceled(true);
        } else {
            lastCry = now;
        }
    }
}
