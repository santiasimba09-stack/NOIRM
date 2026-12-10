package com.noirm.client.mind;

import com.mojang.blaze3d.platform.GlStateManager;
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
 * The mindscape's sky (dimension effects {@code noirm:mindscape}, docs/WAVE_SCIENCE.md S2): you are underwater in
 * your own head. A dark dome fading from the trial's mood colour at the horizon to black overhead, a huge pale moon
 * low over the doors with a halo and ripples spreading from it, great sealing chains hanging out of the dark and
 * swaying, bubbles rising, and flickers of memory (warm and cold sparks) drifting past. Fog in the mood colour closes
 * in; everything eases to the next trial's colour when it begins.
 */
public final class MindscapeSky extends DimensionSpecialEffects {
    private static final float DOME = 100f;
    private static final int BUBBLES = 220, SPARKS = 90, CHAINS = 14;
    private static final float[] BX = new float[BUBBLES], BY = new float[BUBBLES], BZ = new float[BUBBLES], BS = new float[BUBBLES];
    private static final float[] SX = new float[SPARKS], SY = new float[SPARKS], SZ = new float[SPARKS], SW = new float[SPARKS];
    private static final float[] CA = new float[CHAINS], CD = new float[CHAINS], CL = new float[CHAINS];

    static {
        RandomSource r = RandomSource.create(0x3D1A5CAL);
        for (int i = 0; i < BUBBLES; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = 6 + r.nextDouble() * 60;
            BX[i] = (float) (Math.cos(a) * d);
            BZ[i] = (float) (Math.sin(a) * d);
            BY[i] = (float) (r.nextDouble() * 90);
            BS[i] = 0.05f + r.nextFloat() * 0.18f;
        }
        for (int i = 0; i < SPARKS; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = 12 + r.nextDouble() * 50;
            SX[i] = (float) (Math.cos(a) * d);
            SZ[i] = (float) (Math.sin(a) * d);
            SY[i] = (float) (r.nextDouble() * 30 - 8);
            SW[i] = r.nextFloat();
        }
        for (int i = 0; i < CHAINS; i++) {
            CA[i] = (float) (i * Math.PI * 2 / CHAINS + r.nextDouble() * 0.3);
            CD[i] = 55 + r.nextFloat() * 30;
            CL[i] = 30 + r.nextFloat() * 45;
        }
    }

    public MindscapeSky() {
        super(Float.NaN, false, SkyType.NONE, false, false);
    }

    /** The fog colour: the mood colour, deep and dark. */
    static float[] fog() {
        float[] m = ClientMind.mood();
        return new float[]{m[0] * 0.13f + 0.005f, m[1] * 0.13f + 0.01f, m[2] * 0.13f + 0.02f};
    }

    @Override
    public Vec3 getBrightnessDependentFogColor(Vec3 fogColor, float brightness) {
        float[] f = fog();
        return new Vec3(f[0], f[1], f[2]);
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
        float[] mood = ClientMind.mood();
        int mr = (int) (mood[0] * 255), mg = (int) (mood[1] * 255), mb = (int) (mood[2] * 255);
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        Matrix4f m = poseStack.last().pose();

        // The dome: mood colour at the horizon, black overhead, a dim band below.
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int ring = 48;
        float[] lats = {-0.6f, -0.08f, 0.12f, 0.45f, 1.0f, Mth.HALF_PI};
        float[] glow = {0.05f, 0.55f, 0.32f, 0.12f, 0.03f, 0f};
        for (int j = 0; j < lats.length - 1; j++) {
            for (int i = 0; i < ring; i++) {
                float l0 = i * Mth.TWO_PI / ring, l1 = (i + 1) * Mth.TWO_PI / ring;
                // a slow wave of light running round the horizon
                float w0 = 0.75f + 0.25f * Mth.sin(l0 * 3 + t * 0.01f), w1 = 0.75f + 0.25f * Mth.sin(l1 * 3 + t * 0.01f);
                dome(b, m, l0, lats[j], mr, mg, mb, (int) (255 * glow[j] * w0));
                dome(b, m, l1, lats[j], mr, mg, mb, (int) (255 * glow[j] * w1));
                dome(b, m, l1, lats[j + 1], mr, mg, mb, (int) (255 * glow[j + 1] * w1));
                dome(b, m, l0, lats[j + 1], mr, mg, mb, (int) (255 * glow[j + 1] * w0));
            }
        }
        BufferUploader.drawWithShader(b.end());

        // The moon: low over the doors (+z), huge and pale, with a halo and ripples spreading out of it.
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        poseStack.pushPose();
        poseStack.mulPose(Axis.XP.rotationDegrees(-14f)); // a little above the horizon
        m = poseStack.last().pose();
        float mz = 90f, size = 15f;
        b.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        int segs = 48;
        for (int i = 0; i < segs; i++) {
            float a0 = i * Mth.TWO_PI / segs, a1 = (i + 1) * Mth.TWO_PI / segs;
            // the disc, a touch of the mood in its shadowed side
            b.vertex(m, 0, 0, mz).color(236, 240, 246, 235).endVertex();
            b.vertex(m, Mth.cos(a0) * size, Mth.sin(a0) * size, mz).color(lerp(200, mr, 0.3f), lerp(212, mg, 0.3f), lerp(226, mb, 0.3f), 220).endVertex();
            b.vertex(m, Mth.cos(a1) * size, Mth.sin(a1) * size, mz).color(lerp(200, mr, 0.3f), lerp(212, mg, 0.3f), lerp(226, mb, 0.3f), 220).endVertex();
        }
        BufferUploader.drawWithShader(b.end());
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < segs; i++) {
            float a0 = i * Mth.TWO_PI / segs, a1 = (i + 1) * Mth.TWO_PI / segs;
            annulus(b, m, a0, a1, size, size * 2.6f, mz, 200, 215, 235, 90, 0); // the halo
            for (int k = 0; k < 3; k++) { // ripples, one after another
                float p = ((t * 0.004f) + k / 3f) % 1f;
                float r0 = size * (1.1f + p * 3.5f);
                int a = (int) (70 * (1 - p) * (1 - p));
                annulus(b, m, a0, a1, r0, r0 + 0.6f, mz, mr + 80, mg + 80, mb + 80, a, a);
            }
        }
        BufferUploader.drawWithShader(b.end());
        poseStack.popPose();
        m = poseStack.last().pose();

        // The sealing chains: hanging out of the dark, swaying, lit faintly in the mood colour.
        RenderSystem.defaultBlendFunc();
        b.begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
        for (int c = 0; c < CHAINS; c++) {
            float baseX = Mth.cos(CA[c]) * CD[c], baseZ = Mth.sin(CA[c]) * CD[c];
            float sway = Mth.sin(t * 0.008f + c * 1.7f) * 2.5f;
            float topY = 70f, len = CL[c], link = 1.6f;
            int links = (int) (len / link);
            for (int k = 0; k < links; k++) {
                float y0 = topY - k * link, y1 = y0 - link * 1.15f;
                float f0 = k / (float) links, f1 = (k + 1f) / links;
                float x0 = baseX + sway * f0 * f0, x1 = baseX + sway * f1 * f1;
                int a = (int) (150 * (0.35f + 0.65f * f0));
                float w = 0.55f;
                boolean side = k % 2 == 0;
                // one link: a long diamond, alternately facing x and z
                float dx = side ? w : 0, dz = side ? 0 : w;
                float midY = (y0 + y1) / 2, mx = (x0 + x1) / 2;
                line(b, m, x0, y0, baseZ, mx + dx, midY, baseZ + dz, 40 + mr / 3, 40 + mg / 3, 46 + mb / 3, a);
                line(b, m, mx + dx, midY, baseZ + dz, x1, y1, baseZ, 40 + mr / 3, 40 + mg / 3, 46 + mb / 3, a);
                line(b, m, x0, y0, baseZ, mx - dx, midY, baseZ - dz, 40 + mr / 3, 40 + mg / 3, 46 + mb / 3, a);
                line(b, m, mx - dx, midY, baseZ - dz, x1, y1, baseZ, 40 + mr / 3, 40 + mg / 3, 46 + mb / 3, a);
            }
        }
        BufferUploader.drawWithShader(b.end());

        // Bubbles rising (little rings) and sparks of memory drifting.
        RenderSystem.blendFunc(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE);
        b.begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < BUBBLES; i++) {
            float y = (BY[i] + t * 0.04f * (0.6f + BS[i] * 3)) % 90f - 20f;
            float x = BX[i] + Mth.sin(t * 0.03f + i) * 0.6f, z = BZ[i];
            float s = BS[i] * 2.2f;
            int a = (int) (90 * Mth.clamp(1f - Math.abs(y - 15f) / 40f, 0f, 1f));
            for (int k = 0; k < 6; k++) {
                float a0 = k * Mth.TWO_PI / 6, a1 = (k + 1) * Mth.TWO_PI / 6;
                line(b, m, x + Mth.cos(a0) * s, y + Mth.sin(a0) * s, z, x + Mth.cos(a1) * s, y + Mth.sin(a1) * s, z, 170, 220, 235, a);
            }
        }
        BufferUploader.drawWithShader(b.end());
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < SPARKS; i++) {
            float y = SY[i] + Mth.sin(t * 0.01f + i * 0.7f) * 3f;
            float x = SX[i] + Mth.cos(t * 0.004f + i) * 4f, z = SZ[i] + Mth.sin(t * 0.004f + i) * 4f;
            float flicker = Mth.clamp(Mth.sin(t * 0.05f * (0.5f + SW[i]) + i * 3.1f) * 1.6f - 0.4f, 0f, 1f);
            boolean warm = SW[i] > 0.5f;
            int r = warm ? 255 : 150, g = warm ? 190 : 220, bl = warm ? 110 : 255;
            float s = 0.12f + SW[i] * 0.2f;
            int a = (int) (200 * flicker);
            b.vertex(m, x - s, y, z).color(r, g, bl, a).endVertex();
            b.vertex(m, x, y + s * 2.5f, z).color(r, g, bl, a).endVertex();
            b.vertex(m, x + s, y, z).color(r, g, bl, a).endVertex();
            b.vertex(m, x, y - s * 2.5f, z).color(r, g, bl, a).endVertex();
        }
        BufferUploader.drawWithShader(b.end());

        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        return true;
    }

    private static int lerp(int a, int b, float f) {
        return Mth.clamp((int) (a + (b - a) * f), 0, 255);
    }

    private static void dome(BufferBuilder b, Matrix4f m, float lon, float lat, int r, int g, int bl, int a) {
        float c = Mth.cos(lat);
        b.vertex(m, Mth.cos(lon) * c * DOME, Mth.sin(lat) * DOME, Mth.sin(lon) * c * DOME).color(r, g, bl, Mth.clamp(a, 0, 255)).endVertex();
    }

    private static void annulus(BufferBuilder b, Matrix4f m, float a0, float a1, float r0, float r1, float z, int r, int g, int bl, int aIn, int aOut) {
        r = Math.min(r, 255);
        g = Math.min(g, 255);
        bl = Math.min(bl, 255);
        float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
        b.vertex(m, c0 * r0, s0 * r0, z).color(r, g, bl, aIn).endVertex();
        b.vertex(m, c0 * r1, s0 * r1, z).color(r, g, bl, aOut).endVertex();
        b.vertex(m, c1 * r1, s1 * r1, z).color(r, g, bl, aOut).endVertex();
        b.vertex(m, c1 * r0, s1 * r0, z).color(r, g, bl, aIn).endVertex();
    }

    private static void line(BufferBuilder b, Matrix4f m, float x0, float y0, float z0, float x1, float y1, float z1, int r, int g, int bl, int a) {
        r = Math.min(r, 255);
        g = Math.min(g, 255);
        bl = Math.min(bl, 255);
        b.vertex(m, x0, y0, z0).color(r, g, bl, a).endVertex();
        b.vertex(m, x1, y1, z1).color(r, g, bl, a).endVertex();
    }

    /** Whether the client is inside a mindscape. */
    public static boolean inside() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && mc.level.dimension().location().equals(Noirm.id("mindscape"));
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class MindSkyRegistration {
        private MindSkyRegistration() {}

        @SubscribeEvent
        public static void registerMindSky(RegisterDimensionSpecialEffectsEvent event) {
            event.register(Noirm.id("mindscape"), new MindscapeSky());
        }
    }

    /** Fog in the mood colour, close: the hall's far pillars fade into it. */
    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
    public static final class MindFogEvents {
        private MindFogEvents() {}

        @SubscribeEvent(priority = EventPriority.LOW)
        public static void mindFog(ViewportEvent.RenderFog event) {
            if (!inside() || event.getMode() == FogRenderer.FogMode.FOG_SKY) {
                return;
            }
            event.setNearPlaneDistance(6f);
            event.setFarPlaneDistance(Math.min(event.getFarPlaneDistance(), 46f));
            event.setCanceled(true);
        }

        @SubscribeEvent(priority = EventPriority.LOW)
        public static void mindFogColor(ViewportEvent.ComputeFogColor event) {
            if (!inside()) {
                return;
            }
            float[] f = fog();
            event.setRed(f[0]);
            event.setGreen(f[1]);
            event.setBlue(f[2]);
        }
    }
}
