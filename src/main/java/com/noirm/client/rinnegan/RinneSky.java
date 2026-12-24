package com.noirm.client.rinnegan;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.noirm.Noirm;
import com.noirm.rinnegan.LittleMoon;
import com.noirm.rinnegan.RinneStar;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/**
 * The sky while something is torn out of the land: it goes the colour of the rings, darkest far from what does it, and great
 * faint rings stand in it round the seed.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class RinneSky {
    private static float much, before;
    private static Vec3 heart = Vec3.ZERO;

    /** Ticks of a darkness that somebody brought with him. */
    private static int dark;

    private RinneSky() {}

    static void dark(int ticks) {
        dark = ticks;
    }

    @SubscribeEvent
    public static void skyTick(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) {
            return;
        }
        float want = 0f;
        if (mc.level == null) {
            dark = 0;
        }
        if (mc.level != null && mc.player != null) {
            for (Entity e : mc.level.entitiesForRendering()) {
                if (e instanceof LittleMoon moon && moon.distanceToSqr(mc.player) < 220 * 220) {
                    heart = moon.middle(0f);
                    float age = moon.age(0f);
                    want = Math.max(want, switch (moon.phase()) {
                        case SEED -> Mth.clamp(age / LittleMoon.RISES, 0f, 1f) * 0.5f;
                        case GATHER -> 1f;
                        case WHOLE -> 0.30f;
                        case FALL -> 0.95f;
                        case RISE -> 0.75f * Mth.clamp(1.3f - age / LittleMoon.LEAVES, 0f, 1f);
                    });
                }
            }
            for (RinneStar star : StarView.stars(mc)) { // the sky bends round a star that comes down
                float shows = star.left(0f) > 0 ? star.shows(0f) * (0.42f + 0.33f * star.fallen(0f)) : 0f;
                if (shows > want) {
                    heart = star.middle(0f);
                    want = shows;
                }
            }
            if (StarView.dusk() > want) {
                want = StarView.dusk();
                heart = StarView.heart();
            }
            if (dark > 0) {
                dark--;
                if (want < 0.97f) {
                    want = 0.97f;
                    heart = mc.player.getEyePosition().add(220, 900, -160);
                }
            }
            float hush = ClientRinne.hush(0f);
            if (hush > want) {
                want = hush;
                heart = mc.player.getEyePosition().add(0, 1000, 0);
            }
        }
        before = much;
        much += Mth.clamp(want - much, -0.02f, 0.035f);
    }

    static float much(float partial) {
        return Mth.lerp(partial, before, much);
    }

    @SubscribeEvent
    public static void haze(ViewportEvent.ComputeFogColor event) {
        float m = much((float) event.getPartialTick());
        if (m > 0.003f) {
            float k = 0.92f * (1 - (1 - m) * (1 - m) * (1 - m)); // ahead of the sky, or far hills stand pale before a dark one
            event.setRed(Mth.lerp(k, event.getRed(), 0.10f));
            event.setGreen(Mth.lerp(k, event.getGreen(), 0.075f));
            event.setBlue(Mth.lerp(k, event.getBlue(), 0.19f));
        }
    }

    @SubscribeEvent
    public static void dome(RenderLevelStageEvent event) {
        float m = much(event.getPartialTick());
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY || m <= 0.003f) {
            return;
        }
        Vec3 to = heart.subtract(event.getCamera().getPosition());
        if (to.lengthSqr() < 1) {
            to = new Vec3(0, 1, 0);
        }
        PoseStack stack = event.getPoseStack();
        stack.pushPose();
        // the dome's own up points at the heart of it
        stack.mulPose(new org.joml.Quaternionf().rotationTo(0f, 1f, 0f, (float) to.normalize().x, (float) to.normalize().y, (float) to.normalize().z));
        Matrix4f pose = stack.last().pose();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int rows = 40, sides = 40;
        float time = (System.currentTimeMillis() % 1000000L) / 1000f;
        for (int row = 0; row < rows; row++) {
            float v0 = row * Mth.PI / rows, v1 = (row + 1) * Mth.PI / rows;
            for (int i = 0; i < sides; i++) {
                float a0 = i * Mth.TWO_PI / sides, a1 = (i + 1) * Mth.TWO_PI / sides;
                point(b, pose, v0, a0, m, time);
                point(b, pose, v0, a1, m, time);
                point(b, pose, v1, a1, m, time);
                point(b, pose, v1, a0, m, time);
            }
        }
        BufferUploader.drawWithShader(b.end());
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        stack.popPose();
    }

    private static void point(BufferBuilder b, Matrix4f pose, float v, float a, float m, float time) {
        float far = Math.min(1f, v / 1.9f), wave = 0.5f + 0.5f * Mth.sin(v * 15f + time * 0.9f);
        wave = wave * wave * wave * (1 - far);
        float red = Mth.lerp(far, 0.36f, 0.05f) + 0.34f * wave, green = Mth.lerp(far, 0.28f, 0.035f) + 0.28f * wave, blue = Mth.lerp(far, 0.62f, 0.12f) + 0.36f * wave;
        float alpha = m * Mth.clamp(Mth.lerp(far, 0.62f, 0.80f), 0f, 1f);
        b.vertex(pose, Mth.sin(v) * Mth.cos(a) * 60f, Mth.cos(v) * 60f, Mth.sin(v) * Mth.sin(a) * 60f).color(red, green, blue, alpha).endVertex();
    }
}
