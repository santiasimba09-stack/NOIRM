package com.noirm.client.eyes;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.FogRenderer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/**
 * The Kamui dimension's sky (effects {@code noirm:kamui}): no sun, no stars, no up or down. A pale grey haze all
 * round (the light is even and comes from nowhere: the dimension type's ambient light), darkening to slate above
 * and below, and far overhead the slow turning of a vast darker spiral, the space's own swirl. The same grey fog
 * swallows the far prisms, so the grid fades out instead of ending.
 */
public final class KamuiSky extends DimensionSpecialEffects {
    private static final float DOME = 100f;
    /** The void's colours: the horizon haze and the deep dark above and below. */
    static final float[] HAZE = {0.50f, 0.51f, 0.55f};
    static final float[] DEEP = {0.28f, 0.28f, 0.31f};
    /**
     * The overhead swirl: much darker than the slate it crosses (the zenith is about 71,71,79), so it reads plainly
     * from the slab without drawing the eye from the prisms.
     */
    static final int SWIRL_ALPHA = 210;
    static final int[] SWIRL = {22, 20, 30};
    /** Fog from here (clear) to there (all haze): about four grid cells of prisms can be seen. */
    static final float FOG_NEAR = 24f;
    static final float FOG_FAR = 128f;

    public KamuiSky() {
        super(Float.NaN, false, SkyType.NONE, false, false);
    }

    @Override
    public Vec3 getBrightnessDependentFogColor(Vec3 fogColor, float brightness) {
        return new Vec3(HAZE[0], HAZE[1], HAZE[2]);
    }

    @Override
    public boolean isFoggyAt(int x, int y) {
        return false;
    }

    @Override
    public boolean renderClouds(ClientLevel level, int ticks, float partialTick, PoseStack poseStack, double camX, double camY, double camZ,
                                Matrix4f projectionMatrix) {
        return true;
    }

    @Override
    public boolean renderSnowAndRain(ClientLevel level, int ticks, float partialTick, net.minecraft.client.renderer.LightTexture lightTexture,
                                     double camX, double camY, double camZ) {
        return true;
    }

    @Override
    public boolean tickRain(ClientLevel level, int ticks, Camera camera) {
        return true;
    }

    @Override
    public boolean renderSky(ClientLevel level, int ticks, float partialTick, PoseStack poseStack, Camera camera, Matrix4f projectionMatrix,
                             boolean isFoggy, Runnable setupFog) {
        float t = ticks + partialTick;
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        Matrix4f m = poseStack.last().pose();

        // The dome: haze at the horizon, the deep dark above and below.
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int ring = 40;
        float[] lats = {-90, -40, -12, 0, 12, 40, 90};
        for (int band = 0; band < lats.length - 1; band++) {
            float la0 = lats[band] * Mth.DEG_TO_RAD, la1 = lats[band + 1] * Mth.DEG_TO_RAD;
            float f0 = 1f - Math.min(1f, Math.abs(lats[band]) / 50f), f1 = 1f - Math.min(1f, Math.abs(lats[band + 1]) / 50f);
            for (int i = 0; i < ring; i++) {
                float lo0 = i * Mth.TWO_PI / ring, lo1 = (i + 1) * Mth.TWO_PI / ring;
                vertex(b, m, lo0, la0, f0);
                vertex(b, m, lo1, la0, f0);
                vertex(b, m, lo1, la1, f1);
                vertex(b, m, lo0, la1, f1);
            }
        }
        BufferUploader.drawWithShader(b.end());

        // The far swirl overhead: slate arms turning very slowly.
        poseStack.pushPose();
        poseStack.mulPose(Axis.XP.rotationDegrees(90f));
        poseStack.mulPose(Axis.ZP.rotationDegrees(t * 0.05f));
        Matrix4f s = poseStack.last().pose();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int arms = 5;
        int steps = 60;
        for (int arm = 0; arm < arms; arm++) {
            float base = arm * Mth.TWO_PI / arms;
            for (int i = 0; i < steps; i++) {
                float r0 = 4 + i * 1.4f, r1 = 4 + (i + 1) * 1.4f;
                float a0 = base + i * 0.11f, a1 = base + (i + 1) * 0.11f;
                float w0 = 0.6f + i * 0.09f, w1 = 0.6f + (i + 1) * 0.09f;
                int alpha0 = (int) (SWIRL_ALPHA * (1f - i / (float) steps)), alpha1 = (int) (SWIRL_ALPHA * (1f - (i + 1) / (float) steps));
                swirlPoint(b, s, a0, r0 - w0, alpha0);
                swirlPoint(b, s, a0, r0 + w0, alpha0);
                swirlPoint(b, s, a1, r1 + w1, alpha1);
                swirlPoint(b, s, a1, r1 - w1, alpha1);
            }
        }
        BufferUploader.drawWithShader(b.end());
        poseStack.popPose();

        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        return true;
    }

    private static void vertex(BufferBuilder b, Matrix4f m, float lon, float lat, float haze) {
        float c = Mth.cos(lat);
        float r = Mth.lerp(haze, DEEP[0], HAZE[0]), g = Mth.lerp(haze, DEEP[1], HAZE[1]), bl = Mth.lerp(haze, DEEP[2], HAZE[2]);
        b.vertex(m, Mth.cos(lon) * c * DOME, Mth.sin(lat) * DOME, Mth.sin(lon) * c * DOME).color(r, g, bl, 1f).endVertex();
    }

    private static void swirlPoint(BufferBuilder b, Matrix4f m, float angle, float radius, int alpha) {
        b.vertex(m, Mth.cos(angle) * radius, Mth.sin(angle) * radius, -DOME * 0.95f).color(SWIRL[0], SWIRL[1], SWIRL[2], Mth.clamp(alpha, 0, 255)).endVertex();
    }

    /** Whether the client is in the Kamui dimension. */
    public static boolean inside() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && mc.level.dimension().location().equals(Noirm.id("kamui"));
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class KamuiSkyRegistration {
        private KamuiSkyRegistration() {}

        @SubscribeEvent
        public static void registerKamuiSky(RegisterDimensionSpecialEffectsEvent event) {
            event.register(Noirm.id("kamui"), new KamuiSky());
        }
    }

    /** Grey fog: the far prisms fade into the haze. */
    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
    public static final class KamuiFogEvents {
        private KamuiFogEvents() {}

        @SubscribeEvent(priority = EventPriority.LOW)
        public static void kamuiFog(ViewportEvent.RenderFog event) {
            if (!inside() || event.getMode() == FogRenderer.FogMode.FOG_SKY) {
                return;
            }
            event.setNearPlaneDistance(FOG_NEAR);
            event.setFarPlaneDistance(Math.min(event.getFarPlaneDistance(), FOG_FAR));
            event.setCanceled(true);
        }

        @SubscribeEvent(priority = EventPriority.LOW)
        public static void kamuiFogColor(ViewportEvent.ComputeFogColor event) {
            if (!inside()) {
                return;
            }
            event.setRed(HAZE[0]);
            event.setGreen(HAZE[1]);
            event.setBlue(HAZE[2]);
        }
    }
}
