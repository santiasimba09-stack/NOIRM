package com.noirm.client;

import com.noirm.Noirm;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvents;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Set;

/**
 * Your own cry when you're hit, at vanilla's pace. Vanilla can't hurt you twice within 10 ticks, so you never cry out
 * faster than that; NOIRM's floods land a palm every couple of ticks, and your client plays your cry from each palm's
 * damage event straight into its sound engine (the server mutes it for everyone else: combat.QuietPalms). This lets
 * one cry through and drops every cry of yours that follows within {@link #MIN_GAP} ticks of the last one, played or
 * dropped, so a flood is one cry, as it is for anyone watching.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.FORGE, value = Dist.CLIENT)
public final class HurtCryThrottle {
    /** Ticks between two of your own cries (vanilla's hurt invulnerability is 10). */
    public static final int MIN_GAP = 8;

    /** Every sound a player cries out with when hurt (Player.getHurtSound). */
    private static final Set<ResourceLocation> CRIES = Set.of(SoundEvents.PLAYER_HURT.getLocation(),
            SoundEvents.PLAYER_HURT_DROWN.getLocation(), SoundEvents.PLAYER_HURT_ON_FIRE.getLocation(),
            SoundEvents.PLAYER_HURT_FREEZE.getLocation(), SoundEvents.PLAYER_HURT_SWEET_BERRY_BUSH.getLocation());

    /** The level the last cry was in (a new world or dimension starts fresh) and when it was. */
    private static ClientLevel level;
    private static long lastCry;

    private HurtCryThrottle() {
    }

    /** Whether a cry of yours at {@code now} plays (true) or comes too soon after the last one (false). */
    static boolean allow(ClientLevel in, long now) {
        boolean fresh = in != level || now - lastCry >= MIN_GAP || now < lastCry;
        level = in;
        lastCry = now;
        return fresh;
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onSound(PlaySoundEvent event) {
        SoundInstance sound = event.getOriginalSound();
        Minecraft mc = Minecraft.getInstance();
        if (sound == null || event.getSound() == null || mc.player == null || mc.level == null || !CRIES.contains(sound.getLocation())
                || mc.player.distanceToSqr(sound.getX(), sound.getY(), sound.getZ()) > 1.0) {
            return; // not your own cry
        }
        if (!allow(mc.level, mc.level.getGameTime())) {
            event.setSound(null);
        }
    }
}
