package com.senrigan.client.sky;

import com.senrigan.SenriganSounds;
import com.senrigan.sky.Weather.Kind;
import net.minecraft.client.Minecraft;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.LightLayer;

import java.util.function.Supplier;

/** Four loops of wind, each as loud as its weather is strong where you stand, softer under a roof. */
final class SkySounds {
    private static final Loop[] LOOPS = new Loop[6];

    private SkySounds() {}

    static void tick(Minecraft mc) {
        play(mc, Kind.STORM, SenriganSounds.WIND, .8f);
        play(mc, Kind.SAND, SenriganSounds.SAND, .9f);
        play(mc, Kind.SNOW, SenriganSounds.SNOW, .9f);
        play(mc, Kind.LEAVES, SenriganSounds.LEAVES, .55f);
    }

    /** 1 in the open, about a third indoors. */
    private static float open(Minecraft mc) {
        return mc.level == null ? 0 : .3f + .7f * mc.level.getBrightness(LightLayer.SKY, mc.gameRenderer.getMainCamera().getBlockPosition()) / 15f;
    }

    private static void play(Minecraft mc, Kind kind, Supplier<SoundEvent> sound, float most) {
        Loop loop = LOOPS[kind.ordinal()];
        if (loop != null && (loop.isStopped() || ++loop.age > 40 && !mc.getSoundManager().isActive(loop))) {
            LOOPS[kind.ordinal()] = loop = null;
        }
        if (loop == null && SkyClient.FELT[kind.ordinal()] > .03f) {
            LOOPS[kind.ordinal()] = loop = new Loop(kind, sound.get(), most);
            mc.getSoundManager().play(loop);
        }
    }

    private static final class Loop extends AbstractTickableSoundInstance {
        private final Kind kind;
        private final float most;
        private int age;

        Loop(Kind kind, SoundEvent sound, float most) {
            super(sound, SoundSource.WEATHER, RandomSource.create());
            this.kind = kind;
            this.most = most;
            looping = true;
            relative = true;
            attenuation = SoundInstance.Attenuation.NONE;
            volume = .001f;
        }

        @Override
        public boolean canStartSilent() {
            return true;
        }

        @Override
        public void tick() {
            Minecraft mc = Minecraft.getInstance();
            float want = mc.level == null ? 0 : Mth.sqrt(SkyClient.FELT[kind.ordinal()]) * most * open(mc);
            volume += (want - volume) * .08f;
            if (mc.level == null || SkyClient.FELT[kind.ordinal()] < .01f && volume < .01f) {
                stop();
            }
        }
    }
}
