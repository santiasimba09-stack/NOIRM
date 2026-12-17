package com.noirm.client;

import com.noirm.Noirm;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Set;

/**
 * Your own cry when you're hit, at vanilla's pace. Vanilla can't hurt you twice within 10 ticks, so you never cry out
 * faster than that; NOIRM's floods land a palm every couple of ticks, and your client plays your cry from each palm's
 * damage event straight into its sound engine (the server mutes the later palms' cries for everyone else:
 * combat.QuietPalms). This lets your cry play at most once per {@link #MIN_GAP} ticks, counted from the last one that
 * played, so a flood is one cry, as it is for anyone watching, and a long beating still cries at vanilla's pace.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class HurtCryThrottle {
    /** Ticks between two of your own cries (vanilla's hurt invulnerability is 10). */
    public static final int MIN_GAP = 8;

    /** Every sound a player cries out with when hurt (Player.getHurtSound). */
    private static final Set<ResourceLocation> CRIES = Set.of(SoundEvents.PLAYER_HURT.getLocation(),
            SoundEvents.PLAYER_HURT_DROWN.getLocation(), SoundEvents.PLAYER_HURT_ON_FIRE.getLocation(),
            SoundEvents.PLAYER_HURT_FREEZE.getLocation(), SoundEvents.PLAYER_HURT_SWEET_BERRY_BUSH.getLocation());

    private static final long NEVER = Long.MIN_VALUE / 2;
    /** Game time your last cry played (NEVER after leaving a world). */
    private static long lastCry = NEVER;

    private HurtCryThrottle() {
    }

    /** Whether a cry of yours at {@code now} plays (true, and it counts as the last) or comes too soon (false). */
    static boolean allow(long now) {
        if (now - lastCry < MIN_GAP && now >= lastCry) {
            return false;
        }
        lastCry = now;
        return true;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onSound(PlaySoundEvent event) {
        SoundInstance sound = event.getOriginalSound();
        Minecraft mc = Minecraft.getInstance();
        // your own cry is played right where you stand (LocalPlayer.playSound); another's comes from the server, at them
        if (sound == null || event.getSound() == null || mc.player == null || mc.level == null || !CRIES.contains(sound.getLocation())
                || mc.player.distanceToSqr(sound.getX(), sound.getY(), sound.getZ()) > 1.0e-4) {
            return;
        }
        if (!allow(mc.level.getGameTime())) {
            event.setSound(null);
        }
    }

    @SubscribeEvent
    public static void loggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        lastCry = NEVER;
    }
}
