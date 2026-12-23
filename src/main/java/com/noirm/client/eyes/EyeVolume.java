package com.noirm.client.eyes;

import com.noirm.Noirm;
import com.noirm.vfx.VfxSettings;
import net.minecraft.client.resources.sounds.Sound;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.client.sounds.SoundManager;
import net.minecraft.client.sounds.WeighedSoundEvents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundSource;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.sound.PlaySoundEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** The eyes' own volume (the slider on the Eyes screen): everything under {@code eye.} and the Sharingan's ring, scaled. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class EyeVolume {
    private EyeVolume() {}

    /** 0–1, for the heartbeats the client plays itself. */
    public static float scale() {
        return VfxSettings.eyeVolume() / 100f;
    }

    @SubscribeEvent
    public static void eyeSound(PlaySoundEvent event) {
        SoundInstance sound = event.getSound();
        if (sound == null || VfxSettings.eyeVolume() >= 100 || !Noirm.MOD_ID.equals(sound.getLocation().getNamespace())) {
            return;
        }
        String path = sound.getLocation().getPath();
        if (path.startsWith("eye.") || path.equals("big.sharingan")) {
            event.setSound(VfxSettings.eyeVolume() <= 0 ? null : new Quieter(sound, scale()));
        }
    }

    /** The same sound, less loud. */
    private record Quieter(SoundInstance sound, float by) implements SoundInstance {
        @Override
        public ResourceLocation getLocation() {
            return sound.getLocation();
        }

        @Override
        public WeighedSoundEvents resolve(SoundManager manager) {
            return sound.resolve(manager);
        }

        @Override
        public Sound getSound() {
            return sound.getSound();
        }

        @Override
        public SoundSource getSource() {
            return sound.getSource();
        }

        @Override
        public boolean isLooping() {
            return sound.isLooping();
        }

        @Override
        public boolean isRelative() {
            return sound.isRelative();
        }

        @Override
        public int getDelay() {
            return sound.getDelay();
        }

        @Override
        public float getVolume() {
            return sound.getVolume() * by;
        }

        @Override
        public float getPitch() {
            return sound.getPitch();
        }

        @Override
        public double getX() {
            return sound.getX();
        }

        @Override
        public double getY() {
            return sound.getY();
        }

        @Override
        public double getZ() {
            return sound.getZ();
        }

        @Override
        public Attenuation getAttenuation() {
            return sound.getAttenuation();
        }
    }
}
