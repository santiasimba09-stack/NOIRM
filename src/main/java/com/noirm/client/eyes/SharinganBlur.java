package com.noirm.client.eyes;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.noirm.Noirm;
import com.noirm.client.ClientPowers;
import com.noirm.dojutsu.EyeSync;
import com.noirm.dojutsu.SharinganAwakening;
import com.noirm.impact.FeelSettings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * The world out of focus as a dormant Sharingan presses to open (question 27, "go crazy"), and the grey and the red
 * ring of the moment it does ({@link AwakeningScene}). A post shader over the world, under the HUD
 * ({@code shaders/program/sharingan_blur.fsh}); if it can't load there is simply no blur.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class SharinganBlur {
    /** From this pressure the world slips; at full pressure it never quite clears. */
    static final float FROM = 75f;
    private static final int BEAT_MS = 1150;

    private static PostChain chain;
    private static PostPass pass;
    private static boolean failed;
    private static int width, height;
    /** The blur the pressure asks for, eased. */
    private static float level;
    private static long lastFrame;

    private SharinganBlur() {}

    /** How strongly {@code pressure} (0–100) blurs the world. */
    static float wanted(float pressure) {
        return pressure < FROM ? 0f : 0.35f + 0.65f * Mth.clamp((pressure - FROM) / (SharinganAwakening.MAX_PRESSURE - FROM), 0f, 1f);
    }

    /** An open Mangekyō takes this much of the world's colour (the owner: "a tiny bit"). */
    private static final float MANGEKYO_GREY = 0.16f;
    /** How far the Mangekyō's grey has come in. */
    private static float open;

    /** Worn eyes don't focus any more: from 60 strain, worse to the end; an Eternal Mangekyō never blurs. */
    static float strained() {
        var powers = ClientPowers.get();
        if (powers == null || !powers.mangekyo() || powers.eternal() || powers.blind() || powers.mangekyoStrain() < BLUR_STRAIN) {
            return 0f;
        }
        float worn = (powers.mangekyoStrain() - BLUR_STRAIN) / (100f - BLUR_STRAIN);
        return (0.14f + 0.30f * worn) * (powers.eyesActive() ? 1f : 0.6f);
    }

    /** The strain at which sight begins to blur (question 181). */
    static final float BLUR_STRAIN = 60f;

    private static float pressure() {
        var powers = ClientPowers.get();
        return powers == null || powers.sharinganStage() > 0 ? 0f : powers.sharinganPressure();
    }

    /** "Lub-dub", 0–1, at {@code ms} into the beat. */
    private static float beat(long ms) {
        float t = (ms % BEAT_MS) / 50f;
        return Mth.clamp((float) (Math.exp(-(t - 1) * (t - 1) / 2.5) + 0.7 * Math.exp(-(t - 5) * (t - 5) / 2.5)), 0f, 1f);
    }

    @SubscribeEvent
    public static void heart(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase == TickEvent.Phase.END && mc.player != null && !mc.isPaused() && wanted(pressure()) > 0f && level > 0.2f
                && System.currentTimeMillis() % BEAT_MS < 50) {
            mc.player.playSound(SoundEvents.WARDEN_HEARTBEAT, (0.35f + 0.4f * level) * com.noirm.client.eyes.EyeVolume.scale(), 1.05f);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void blur(RenderGuiEvent.Pre event) {
        Minecraft mc = Minecraft.getInstance();
        if (failed || mc.player == null) {
            return;
        }
        long now = System.currentTimeMillis();
        float dt = Math.min(200, now - lastFrame) / 1000f;
        lastFrame = now;
        float target = Math.max(Math.max(wanted(pressure()), strained()), com.noirm.client.rinnegan.ClientRinne.blur());
        level += Mth.clamp(target - level, -dt * 0.5f, dt * 1.2f);
        // it comes and goes in slow waves until the pressure is full
        float wave = 0.55f + 0.45f * Mth.sin(now % 100000 / 1000f * 1.9f);
        float s = level * Mth.lerp(level, wave, 0.75f + 0.25f * wave);
        float beat = beat(now) * (FeelSettings.flashes() ? 1f : 0.3f) * (pressure() < FROM ? 0.25f : 1f);
        float grey = level * 0.35f, ring = -1f;
        EyeSync.EyeState eyes = ClientEyes.state();
        open += Mth.clamp((eyes.mangekyo() && eyes.active() && !eyes.shut() ? 1f : 0f) - open, -dt * 2f, dt * 3f);
        grey = Math.max(grey, open * MANGEKYO_GREY);
        if (AwakeningScene.playing()) {
            s = Math.max(s, AwakeningScene.blur());
            grey = Math.max(grey, AwakeningScene.grey());
            ring = AwakeningScene.ring();
            beat = Math.max(beat, AwakeningScene.beat());
        }
        if (s < 0.01f && grey < 0.01f && ring < 0f) {
            return;
        }
        RenderTarget main = mc.getMainRenderTarget();
        if (!ensure(mc, main)) {
            return;
        }
        pass.getEffect().safeGetUniform("Strength").set(s);
        pass.getEffect().safeGetUniform("Beat").set(beat);
        pass.getEffect().safeGetUniform("Grey").set(grey);
        pass.getEffect().safeGetUniform("Ring").set(ring);
        pass.getEffect().safeGetUniform("Clock").set(now % 100000 / 1000f);
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.resetTextureMatrix();
        chain.process(event.getPartialTick());
        main.bindWrite(true);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
    }

    private static boolean ensure(Minecraft mc, RenderTarget main) {
        if (chain == null) {
            try {
                chain = new PostChain(mc.getTextureManager(), mc.getResourceManager(), main, Noirm.id("shaders/post/sharingan_blur.json"));
                RenderTarget swap = chain.getTempTarget("swap");
                pass = chain.addPass("noirm:sharingan_blur", main, swap);
                chain.addPass("blit", swap, main);
                width = -1;
            } catch (Exception e) {
                Noirm.LOGGER.warn("NOIRM Sharingan blur shader didn't load, playing without it: {}", e.toString());
                failed = true;
                chain = null;
                return false;
            }
        }
        if (main.width != width || main.height != height) {
            width = main.width;
            height = main.height;
            chain.resize(width, height);
        }
        return true;
    }
}
