package com.noirm.client.rinnegan;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.noirm.Noirm;
import com.noirm.rinnegan.RinnePackets;
import com.mojang.blaze3d.vertex.PoseStack;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.EffectInstance;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;

/**
 * Rings through the air ({@code shaders/program/rinne_ripple.fsh}): the picture bends where a wave passes. The four strongest
 * show at once. If the shader can't load, the rings are simply not seen (the ground, the dust and the sound still are).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class RippleView {
    private static final int AT_ONCE = 4;

    /** One wave on its way, by the game's own clock. */
    private static final class Wave {
        final RinnePackets.Ripple said;
        final int born;

        Wave(RinnePackets.Ripple said, int born) {
            this.said = said;
            this.born = born;
        }

        float at(float partial) {
            return (clock - born + partial) / Math.max(1, said.ticks());
        }
    }

    private static final List<Wave> WAVES = new ArrayList<>();
    /** Ticks of the picture's own time: a stopped world doesn't stop the rings. */
    private static int clock;
    private static PostChain chain;
    private static PostPass pass;
    private static boolean failed;
    private static int width, height;

    private RippleView() {}

    /** The view's own turn (roll and all), as the world was drawn with; at {@code AFTER_LEVEL} the event carries the projection instead. */
    private static final Matrix4f VIEW = new Matrix4f();

    public static void add(RinnePackets.Ripple ripple) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            WAVES.add(new Wave(ripple, clock));
            if (WAVES.size() > 24) {
                WAVES.remove(0);
            }
        }
    }

    /** What the ring looks like {@code t} (0-1) through its way: fast at first when it opens, faster at the end when it closes. */
    private static float radius(RinnePackets.Ripple r, float t) {
        float ease = r.to() >= r.from() ? 1 - (float) Math.pow(1 - t, 2.2) : t * t;
        return Mth.lerp(ease, r.from(), r.to());
    }

    private static float strength(RinnePackets.Ripple r, float t) {
        float in = Mth.clamp(t * 12f, 0f, 1f), out = r.to() >= r.from() ? (float) Math.pow(1 - t, 0.8) : Mth.clamp((1 - t) * 7f, 0f, 1f);
        return r.strength() * in * out;
    }

    @SubscribeEvent
    public static void rippleClock(net.minecraftforge.event.TickEvent.ClientTickEvent event) {
        if (chain != null && Minecraft.getInstance().getOverlay() != null) { // the resources are being read again: so is the shader
            chain.close();
            chain = null;
        }
        if (event.phase == net.minecraftforge.event.TickEvent.Phase.END && !Minecraft.getInstance().isPaused()) {
            clock++;
            for (Wave wave : WAVES) {
                if ((wave.said.flags() & RinnePackets.Ripple.DUST) != 0) {
                    dust(wave);
                }
            }
        }
    }

    @SubscribeEvent(priority = EventPriority.LOW)
    public static void ripples(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_WEATHER) {
            VIEW.set(event.getPoseStack().last().pose());
        }
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            WAVES.clear();
            return;
        }
        float partial = event.getPartialTick();
        for (Iterator<Wave> it = WAVES.iterator(); it.hasNext(); ) {
            float t = it.next().at(partial);
            if (t >= 1f || t < -0.5f) {
                it.remove();
            }
        }
        float hush = ClientRinne.hush(partial);
        RinneOpening.Grey held = RinneOpening.grey();
        if (WAVES.isEmpty() && hush <= 0.004f && held == null || failed) {
            return;
        }
        RenderTarget main = mc.getMainRenderTarget();
        if (!ensure(mc, main)) {
            return;
        }
        List<Wave> shown = new ArrayList<>(WAVES);
        shown.sort(Comparator.comparingDouble(w -> -(strength(w.said, Mth.clamp(w.at(partial), 0f, 1f)) + ((w.said.flags() & RinnePackets.Ripple.COLOUR) != 0 ? 100 : 0))));
        EffectInstance effect = pass.getEffect();
        Matrix4f projection = event.getProjectionMatrix();
        Vec3 eye = event.getCamera().getPosition();
        float grey = 0f, soft = 1f;
        for (int i = 0; i < AT_ONCE; i++) {
            if (i >= shown.size()) {
                effect.safeGetUniform("Kind" + i).set(1f, 0f, 0f, 0f);
                continue;
            }
            Wave wave = shown.get(i);
            RinnePackets.Ripple r = wave.said;
            float t = Mth.clamp(wave.at(partial), 0f, 1f), s = strength(r, t), size = radius(r, t);
            Vec3 rel = r.at().subtract(eye);
            Vector3f c = VIEW.transformPosition((float) rel.x, (float) rel.y, (float) rel.z, new Vector3f());
            float wide = r.width() * (r.to() >= r.from() ? 0.7f + 0.6f * t : 1.15f - 0.4f * t);
            effect.safeGetUniform("Ring" + i).set(c.x, c.y, c.z, size);
            effect.safeGetUniform("Kind" + i).set(wide, s, (r.flags() & RinnePackets.Ripple.FLAT) != 0 ? 1f : 0f, 1f);
            effect.safeGetUniform("Tint" + i).set((r.color() >> 16 & 255) / 255f, (r.color() >> 8 & 255) / 255f, (r.color() & 255) / 255f);
            if (i == 0 && (r.flags() & RinnePackets.Ripple.COLOUR) != 0) {
                grey = Mth.clamp((1 - t) * 5f, 0f, 1f);
                soft = wide * 1.6f;
            }
        }
        if (grey <= 0f && held != null) { // the held breath before the ring: no colour anywhere
            effect.safeGetUniform("Ring0").set(0f, 0f, 0f, -50f);
            effect.safeGetUniform("Kind0").set(1f, 0f, 0f, 0f);
            grey = held.much();
        }
        effect.safeGetUniform("Grey").set(grey, soft);
        Vec3 kept = RinneOpening.eyes(); // in a world without colour the eyes keep theirs
        Vector3f face = kept == null ? new Vector3f() : VIEW.transformPosition(kept.subtract(eye).toVector3f());
        effect.safeGetUniform("Eyes").set(face.x, face.y, face.z, kept == null ? 0f : 0.34f);
        int tint = ClientRinne.path().color();
        effect.safeGetUniform("Hush").set(hush, (tint >> 16 & 255) / 255f, (tint >> 8 & 255) / 255f, (tint & 255) / 255f);
        effect.safeGetUniform("Depth").set(projection.m22(), projection.m32());
        effect.safeGetUniform("Focal").set(projection.m00(), projection.m11());
        effect.safeGetUniform("Clock").set((System.currentTimeMillis() % 1000000L) / 1000f);
        PoseStack stack = RenderSystem.getModelViewStack();
        stack.pushPose();
        stack.setIdentity();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.resetTextureMatrix();
        chain.process(partial);
        main.bindWrite(true);
        stack.popPose();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(org.lwjgl.opengl.GL11.GL_LEQUAL);
        RenderSystem.activeTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0);
    }

    /** The wall of dust a ring drives before it. */
    private static void dust(Wave wave) {
        var level = Minecraft.getInstance().level;
        RinnePackets.Ripple r = wave.said;
        float t = wave.at(0f);
        if (level == null || t < 0f || t > 0.8f) {
            return;
        }
        float size = radius(r, t), step = radius(r, Math.min(1f, t + 1f / r.ticks())) - size;
        int n = Mth.clamp((int) (size * 2.2f), 8, 74);
        var random = level.random;
        for (int i = 0; i < n; i++) {
            float a = random.nextFloat() * Mth.TWO_PI, d = size + random.nextFloat() * step;
            double x = r.at().x + Mth.cos(a) * d, z = r.at().z + Mth.sin(a) * d;
            int top = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING, Mth.floor(x), Mth.floor(z));
            double y = Math.abs(top - r.at().y) < 14 ? top : r.at().y;
            float thick = (0.5f + r.to() * 0.022f) * (1 - 0.5f * t), out = 0.10f + step * 0.32f;
            int shade = random.nextBoolean() ? 0xB8AA98 : 0x8E8273;
            level.addAlwaysVisibleParticle(com.noirm.vfx.Vfx.smoke(shade, thick * (1.4f + random.nextFloat()), 22 + random.nextInt(26)), true,
                    x, y + 0.3 + random.nextFloat() * thick, z, Mth.cos(a) * out, 0.03 + random.nextFloat() * 0.09, Mth.sin(a) * out);
        }
    }

    private static boolean ensure(Minecraft mc, RenderTarget main) {
        if (chain == null) {
            try {
                chain = new PostChain(mc.getTextureManager(), mc.getResourceManager(), main, Noirm.id("shaders/post/rinne_ripple.json"));
                RenderTarget swap = chain.getTempTarget("swap");
                pass = chain.addPass("noirm:rinne_ripple", main, swap);
                pass.addAuxAsset("DepthSampler", main::getDepthTextureId, main.width, main.height);
                chain.addPass("blit", swap, main);
                width = -1;
            } catch (Exception e) {
                Noirm.LOGGER.warn("NOIRM Rinnegan shader didn't load, playing without the bent air: {}", e.toString());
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
