package com.noirm.client.creator;

import com.noirm.Noirm;
import com.noirm.sound.NoirmSounds;
import com.noirm.vfx.VfxSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The quiet music of the character creator: it comes up slowly with the screen, steps back while something rare is told and while the ninja
 * card is shown, and is gone soon after the eyes open. It follows the game's Music volume; the note in the tray switches it off for good
 * ({@code creatorMusic} in noirm-client.toml).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
final class CreatorMusic {
    private static final float LOUD = 0.60f, BEHIND = 0.26f;
    /** A tick's share of the way: about four seconds in, about three out. */
    private static final float RISES = 0.0075f, FALLS = 0.011f;

    private static Loop loop;
    private static int hushed;

    private CreatorMusic() {}

    /** Steps back for so many ticks. */
    static void hush(int ticks) {
        hushed = Math.max(hushed, ticks);
    }

    static boolean on() {
        return VfxSettings.creatorMusic();
    }

    static void toggle() {
        VfxSettings.set("creator_music", String.valueOf(!on()));
    }

    @SubscribeEvent
    public static void creatorMusicTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            loop = null;
            hushed = 0;
            return;
        }
        if (hushed > 0) {
            hushed--;
        }
        float wants = !on() ? 0f : mc.screen instanceof CreatorScreen screen ? hushed > 0 || screen.showing() ? BEHIND : LOUD : Waking.out() || FirstSight.out() ? BEHIND : 0f;
        if (wants > 0f) {
            if (loop == null || loop.isStopped() || !mc.getSoundManager().isActive(loop) && loop.age > 40) {
                loop = new Loop();
                mc.getSoundManager().play(loop);
            }
            mc.getMusicManager().stopPlaying(); // not two at once
        }
        if (loop != null) {
            loop.wants = wants;
            if (loop.isStopped()) {
                loop = null;
            }
        }
    }

    private static final class Loop extends AbstractTickableSoundInstance {
        float wants;
        int age;

        Loop() {
            super(NoirmSounds.CREATOR_MUSIC.get(), SoundSource.MUSIC, RandomSource.create());
            looping = true;
            delay = 0;
            relative = true;
            attenuation = SoundInstance.Attenuation.NONE;
            volume = 0.001f;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            age++;
            volume = Mth.clamp(volume + Mth.clamp(wants - volume, -FALLS, RISES), 0f, 1f);
            if (wants <= 0f && volume <= 0f) {
                stop();
            }
        }
    }
}
