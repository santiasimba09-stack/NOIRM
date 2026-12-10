package com.noirm.client.science;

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
import net.minecraft.util.RandomSource;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

/**
 * The simulation's sky (dimension effects {@code noirm:simulation}): a deep blue-black void under a wireframe dome
 * that turns slowly, a grid floor stretching to the horizon far below, a bright horizon line, and motes of data
 * drifting up. Teal fog closes in at the arena's edge. No sun, no moon, no clouds, no weather.
 */
public final class SimulationSky extends DimensionSpecialEffects {
    /** Fog colour (also the clear colour): near-black teal. */
    public static final float FOG_R = 0.015f, FOG_G = 0.055f, FOG_B = 0.09f;
    private static final float DOME = 110f;
    private static final int MOTES = 260;
    private static final float[] MOTE_X = new float[MOTES], MOTE_Y = new float[MOTES], MOTE_Z = new float[MOTES], MOTE_S = new float[MOTES];

    static {
        RandomSource r = RandomSource.create(0x51A5EEDL);
        for (int i = 0; i < MOTES; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = 25 + r.nextDouble() * 70;
            MOTE_X[i] = (float) (Math.cos(a) * d);
            MOTE_Z[i] = (float) (Math.sin(a) * d);
            MOTE_Y[i] = (float) (r.nextDouble() * 120 - 40);
            MOTE_S[i] = 0.1f + r.nextFloat() * 0.25f;
        }
    }

    public SimulationSky() {
        super(Float.NaN, false, SkyType.NONE, false, false);
    }

    @Override
    public Vec3 getBrightnessDependentFogColor(Vec3 fogColor, float brightness) {
        return new Vec3(FOG_R, FOG_G, FOG_B);
    }

    @Override
    public boolean isFoggyAt(int x, int y) {
        return false;
    }

    @Override
    public boolean renderClouds(ClientLevel level, int ticks, float partialTick, PoseStack poseStack, double camX, double camY, double camZ,
                                Matrix4f projectionMatrix) {
        return true; // none
    }

    @Override
    public boolean renderSnowAndRain(ClientLevel level, int ticks, float partialTick, net.minecraft.client.renderer.LightTexture lightTexture,
                                     double camX, double camY, double camZ) {
        return true; // none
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
        RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA,
                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().getBuilder();

        // The dome: meridians and parallels, turning slowly.
        poseStack.pushPose();
        poseStack.mulPose(Axis.YP.rotationDegrees(t * 0.02f));
        Matrix4f m = poseStack.last().pose();
        b.begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
        int meridians = 24, steps = 32;
        for (int i = 0; i < meridians; i++) {
            float lon = i * Mth.TWO_PI / meridians;
            for (int j = 0; j < steps; j++) {
                float lat0 = j * (Mth.HALF_PI) / steps, lat1 = (j + 1) * (Mth.HALF_PI) / steps;
                int a0 = domeAlpha(lat0), a1 = domeAlpha(lat1);
                vertex(b, m, lon, lat0, 0x3F, 0xC8, 0xFF, a0);
                vertex(b, m, lon, lat1, 0x3F, 0xC8, 0xFF, a1);
            }
        }
        int parallels = 9, ring = 72;
        for (int j = 1; j <= parallels; j++) {
            float lat = j * Mth.HALF_PI / (parallels + 1);
            int a = domeAlpha(lat);
            for (int i = 0; i < ring; i++) {
                float l0 = i * Mth.TWO_PI / ring, l1 = (i + 1) * Mth.TWO_PI / ring;
                vertex(b, m, l0, lat, 0x2A, 0x9C, 0xFF, a);
                vertex(b, m, l1, lat, 0x2A, 0x9C, 0xFF, a);
            }
        }
        // A pulse running up one meridian now and then.
        float pulse = (t * 0.01f) % 1f;
        float plon = (float) Math.floor(t / 100f) * 2.3f;
        for (int j = 0; j < 6; j++) {
            float lat0 = Mth.clamp(pulse * Mth.HALF_PI - j * 0.03f, 0, Mth.HALF_PI), lat1 = Mth.clamp(lat0 + 0.03f, 0, Mth.HALF_PI);
            vertex(b, m, plon, lat0, 0xD8, 0xFF, 0xFF, 220 - j * 30);
            vertex(b, m, plon, lat1, 0xD8, 0xFF, 0xFF, 220 - j * 30);
        }
        BufferUploader.drawWithShader(b.end());
        poseStack.popPose();

        // The floor grid far below, and the horizon line.
        m = poseStack.last().pose();
        b.begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
        float y = -38f, span = 200f, cell = 10f;
        Vec3 cam = camera.getPosition();
        float offX = (float) (cam.x % cell), offZ = (float) (cam.z % cell);
        for (float g = -span; g <= span; g += cell) {
            int a = (int) (60 * (1 - Math.abs(g) / span));
            b.vertex(m, g - offX, y, -span).color(0x20, 0x90, 0xE0, 0).endVertex();
            b.vertex(m, g - offX, y, 0).color(0x20, 0x90, 0xE0, a).endVertex();
            b.vertex(m, g - offX, y, 0).color(0x20, 0x90, 0xE0, a).endVertex();
            b.vertex(m, g - offX, y, span).color(0x20, 0x90, 0xE0, 0).endVertex();
            b.vertex(m, -span, y, g - offZ).color(0x20, 0x90, 0xE0, 0).endVertex();
            b.vertex(m, 0, y, g - offZ).color(0x20, 0x90, 0xE0, a).endVertex();
            b.vertex(m, 0, y, g - offZ).color(0x20, 0x90, 0xE0, a).endVertex();
            b.vertex(m, span, y, g - offZ).color(0x20, 0x90, 0xE0, 0).endVertex();
        }
        for (int i = 0; i < 96; i++) {
            float l0 = i * Mth.TWO_PI / 96, l1 = (i + 1) * Mth.TWO_PI / 96;
            b.vertex(m, Mth.cos(l0) * DOME, -2f, Mth.sin(l0) * DOME).color(0x9F, 0xF4, 0xFF, 170).endVertex();
            b.vertex(m, Mth.cos(l1) * DOME, -2f, Mth.sin(l1) * DOME).color(0x9F, 0xF4, 0xFF, 170).endVertex();
        }
        BufferUploader.drawWithShader(b.end());

        // Motes of data drifting up.
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < MOTES; i++) {
            float my = ((MOTE_Y[i] + t * 0.03f * (0.5f + MOTE_S[i])) % 120f) - 40f;
            float x = MOTE_X[i], z = MOTE_Z[i], s = MOTE_S[i];
            int a = (int) (120 * (0.5f + 0.5f * Mth.sin(t * 0.05f + i)));
            b.vertex(m, x - s, my - s, z).color(0x9F, 0xF0, 0xFF, a).endVertex();
            b.vertex(m, x + s, my - s, z).color(0x9F, 0xF0, 0xFF, a).endVertex();
            b.vertex(m, x + s, my + s, z).color(0x9F, 0xF0, 0xFF, a).endVertex();
            b.vertex(m, x - s, my + s, z).color(0x9F, 0xF0, 0xFF, a).endVertex();
        }
        BufferUploader.drawWithShader(b.end());

        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        return true;
    }

    private static int domeAlpha(float lat) {
        return (int) (25 + 85 * Math.sin(lat) * (0.6 + 0.4 * Math.cos(lat * 2)));
    }

    private static void vertex(BufferBuilder b, Matrix4f m, float lon, float lat, int r, int g, int bl, int a) {
        float c = Mth.cos(lat);
        b.vertex(m, Mth.cos(lon) * c * DOME, Mth.sin(lat) * DOME - 2f, Mth.sin(lon) * c * DOME).color(r, g, bl, a).endVertex();
    }

    /** Whether the client is inside the simulation. */
    public static boolean inside() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && mc.level.dimension().location().equals(Noirm.id("simulation"));
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class SimSkyRegistration {
        private SimSkyRegistration() {}

        @SubscribeEvent
        public static void registerSimSky(RegisterDimensionSpecialEffectsEvent event) {
            event.register(Noirm.id("simulation"), new SimulationSky());
        }
    }

    /** Teal fog that closes in at the arena's walls. */
    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
    public static final class SimFogEvents {
        private SimFogEvents() {}

        @SubscribeEvent(priority = EventPriority.LOW)
        public static void simFog(ViewportEvent.RenderFog event) {
            if (!inside() || event.getMode() == FogRenderer.FogMode.FOG_SKY) {
                return;
            }
            event.setNearPlaneDistance(18f);
            event.setFarPlaneDistance(Math.min(event.getFarPlaneDistance(), 72f));
            event.setCanceled(true);
        }

        @SubscribeEvent(priority = EventPriority.LOW)
        public static void simFogColor(ViewportEvent.ComputeFogColor event) {
            if (!inside()) {
                return;
            }
            event.setRed(FOG_R);
            event.setGreen(FOG_G);
            event.setBlue(FOG_B);
        }
    }
}
