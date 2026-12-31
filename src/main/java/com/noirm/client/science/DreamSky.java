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
 * The sky of a dream (dimension effects {@code noirm:simulation}, 0.66.0): a deep night that pales to mist at the horizon, a moon far too large, low behind whoever is
 * remembered, bars of cloud drawn across it with a brush that ran dry, and mountains in three washes of ink. Nothing is sharp far away, as in any dream.
 */
public final class DreamSky extends DimensionSpecialEffects {
    /** The mist (also the clear colour). */
    static final float FOG_R = 0.36f, FOG_G = 0.38f, FOG_B = 0.47f;
    private static final float FAR = 100f;
    private static final int RIDGE = 120;
    private static final float[][] RIDGES = new float[3][RIDGE + 1];
    private static final float[][] BARS = new float[16][];

    static {
        RandomSource r = RandomSource.create(0xD4EA3L);
        for (int k = 0; k < 3; k++) {
            float[] at = new float[7], much = new float[7];
            for (int o = 0; o < 7; o++) {
                at[o] = r.nextFloat() * 7f;
                much[o] = 1f / (1.3f + o * 1.1f);
            }
            for (int i = 0; i <= RIDGE; i++) {
                float a = i * Mth.TWO_PI / RIDGE, h = 0;
                for (int o = 0; o < 7; o++) {
                    h += much[o] * (1f - Math.abs(Mth.sin(a * (2 + o * 3 + k) * 0.5f + at[o]))) * 0.8f;
                }
                RIDGES[k][i] = (4f + h * 6.5f) * (1.5f - k * 0.38f);
            }
            RIDGES[k][RIDGE] = RIDGES[k][0];
        }
        for (int i = 0; i < BARS.length; i++) { // where round the sky, how high, how long, how thick, how fast, how dark
            boolean moon = i < 5;
            BARS[i] = new float[] {moon ? -26f + r.nextFloat() * 40f : 40f + r.nextFloat() * 280f, moon ? 8f + i * 5.5f + r.nextFloat() * 2f : 8f + r.nextFloat() * 40f, 26f + r.nextFloat() * 38f,
                    0.8f + r.nextFloat() * 1.8f, 0.002f + r.nextFloat() * 0.004f, 0.35f + r.nextFloat() * 0.4f};
        }
    }

    public DreamSky() {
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
    public boolean renderClouds(ClientLevel level, int ticks, float partialTick, PoseStack poseStack, double camX, double camY, double camZ, Matrix4f projectionMatrix) {
        return true; // none
    }

    @Override
    public boolean renderSnowAndRain(ClientLevel level, int ticks, float partialTick, net.minecraft.client.renderer.LightTexture lightTexture, double camX, double camY, double camZ) {
        return true; // none
    }

    @Override
    public boolean tickRain(ClientLevel level, int ticks, Camera camera) {
        return true;
    }

    @Override
    public boolean renderSky(ClientLevel level, int ticks, float partialTick, PoseStack poseStack, Camera camera, Matrix4f projectionMatrix, boolean isFoggy, Runnable setupFog) {
        float t = ticks + partialTick;
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        RenderSystem.disableCull();
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        Matrix4f m = poseStack.last().pose();

        // the night, in bands from the mist up
        float[] high = {-90, -4, 5, 16, 34, 60, 90};
        int[] tone = {mist(), mist(), 0x565A75, 0x343853, 0x1C1F36, 0x10111F, 0x0A0A14};
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (int j = 0; j < high.length - 1; j++) {
            for (int i = 0; i < 32; i++) {
                float a0 = i * 11.25f, a1 = a0 + 11.25f;
                at(b, m, a0, high[j], FAR, tone[j], 255);
                at(b, m, a1, high[j], FAR, tone[j], 255);
                at(b, m, a1, high[j + 1], FAR, tone[j + 1], 255);
                at(b, m, a0, high[j + 1], FAR, tone[j + 1], 255);
            }
        }
        // stars, few and still
        RandomSource r = RandomSource.create(41);
        for (int i = 0; i < 240; i++) {
            float a = r.nextFloat() * 360f, h = 20f + r.nextFloat() * 68f, s = 0.08f + r.nextFloat() * 0.14f;
            int alpha = (int) ((90 + 120 * r.nextFloat()) * (0.75f + 0.25f * Mth.sin(t * 0.04f + i)));
            at(b, m, a - s, h - s, 99f, 0xE8E4DC, alpha);
            at(b, m, a + s, h - s, 99f, 0xE8E4DC, alpha);
            at(b, m, a + s, h + s, 99f, 0xE8E4DC, alpha);
            at(b, m, a - s, h + s, 99f, 0xE8E4DC, alpha);
        }
        BufferUploader.drawWithShader(b.end());

        // the moon: behind them, north
        disc(b, m, 0, 21, 44, 0xC9CBE0, 60, 0xC9CBE0, 0);
        disc(b, m, 0, 21, 22, 0xE4E0D8, 90, 0xD0D0E0, 0);
        disc(b, m, 0, 21, 13.5f, 0xF6F0E2, 255, 0xE6DECB, 255);
        disc(b, m, -3.6f, 24, 3.2f, 0xCFC6B4, 110, 0xD8D0BE, 0); // its seas
        disc(b, m, 3.8f, 19, 4.6f, 0xCFC6B4, 100, 0xD8D0BE, 0);
        disc(b, m, -1.5f, 15, 2.6f, 0xCFC6B4, 90, 0xD8D0BE, 0);

        // cloud, one dry stroke after another
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        for (float[] c : BARS) {
            float mid = c[0] + (t * c[4]) % 360f;
            int n = 22;
            for (int i = 0; i < n; i++) {
                float k0 = i / (float) n, k1 = (i + 1) / (float) n;
                float th0 = c[3] * thick(k0, c[1]), th1 = c[3] * thick(k1, c[1]);
                float x0 = mid + (k0 - 0.5f) * c[2], x1 = mid + (k1 - 0.5f) * c[2];
                float y0 = c[1] + Mth.sin(k0 * 5f + c[0]) * 0.5f, y1 = c[1] + Mth.sin(k1 * 5f + c[0]) * 0.5f;
                int a0 = (int) (255 * c[5] * Mth.sin(k0 * Mth.PI)), a1 = (int) (255 * c[5] * Mth.sin(k1 * Mth.PI));
                at(b, m, x0, y0 - th0, 97f, 0x2B2D44, a0);
                at(b, m, x1, y1 - th1, 97f, 0x2B2D44, a1);
                at(b, m, x1, y1 + th1 * 0.4f, 97f, 0x4A4C66, a1 / 2);
                at(b, m, x0, y0 + th0 * 0.4f, 97f, 0x4A4C66, a0 / 2);
            }
        }
        // mountains, the far ones paler, all of them standing in the mist
        int[] ink = {0x6F7389, 0x4C5068, 0x2C2E42};
        for (int k = 0; k < 3; k++) {
            for (int i = 0; i < RIDGE; i++) {
                float a0 = i * 360f / RIDGE + k * 40f, a1 = (i + 1) * 360f / RIDGE + k * 40f, h0 = RIDGES[k][i], h1 = RIDGES[k][i + 1];
                at(b, m, a0, -5f, 95f - k, mist(), 255);
                at(b, m, a1, -5f, 95f - k, mist(), 255);
                at(b, m, a1, h1, 95f - k, ink[k], 255);
                at(b, m, a0, h0, 95f - k, ink[k], 255);
            }
        }
        BufferUploader.drawWithShader(b.end());
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        RenderSystem.depthMask(true);
        return true;
    }

    private static float thick(float k, float seed) {
        return Mth.sin(k * Mth.PI) * (0.7f + 0.3f * Mth.sin(k * 17f + seed) + 0.2f * Mth.sin(k * 41f + seed * 3f));
    }

    private static int mist() {
        return (int) (FOG_R * 255) << 16 | (int) (FOG_G * 255) << 8 | (int) (FOG_B * 255);
    }

    private static void disc(BufferBuilder b, Matrix4f m, float x, float y, float r, int mid, int midAlpha, int rim, int rimAlpha) {
        b.begin(VertexFormat.Mode.TRIANGLES, DefaultVertexFormat.POSITION_COLOR);
        for (int i = 0; i < 48; i++) {
            float a0 = i * Mth.TWO_PI / 48, a1 = (i + 1) * Mth.TWO_PI / 48;
            at(b, m, x, y, 98f, mid, midAlpha);
            at(b, m, x + Mth.cos(a0) * r, y + Mth.sin(a0) * r, 98f, rim, rimAlpha);
            at(b, m, x + Mth.cos(a1) * r, y + Mth.sin(a1) * r, 98f, rim, rimAlpha);
        }
        BufferUploader.drawWithShader(b.end());
    }

    /** A point of the sky: degrees round from the north, degrees up. */
    private static void at(BufferBuilder b, Matrix4f m, float round, float up, float far, int rgb, int alpha) {
        float a = round * Mth.DEG_TO_RAD, h = up * Mth.DEG_TO_RAD, c = Mth.cos(h) * far;
        b.vertex(m, Mth.sin(a) * c, Mth.sin(h) * far, -Mth.cos(a) * c).color(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, Mth.clamp(alpha, 0, 255)).endVertex();
    }

    /** Whether the client is in a dream. */
    public static boolean inside() {
        Minecraft mc = Minecraft.getInstance();
        return mc.level != null && mc.level.dimension().location().equals(Noirm.id("simulation"));
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class DreamSkyRegistration {
        private DreamSkyRegistration() {}

        @SubscribeEvent
        public static void registerDreamSky(RegisterDimensionSpecialEffectsEvent event) {
            event.register(Noirm.id("simulation"), new DreamSky());
        }
    }

    /** The mist that closes in where the dream ends. */
    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
    public static final class DreamFogEvents {
        private DreamFogEvents() {}

        @SubscribeEvent(priority = EventPriority.LOW)
        public static void dreamFog(ViewportEvent.RenderFog event) {
            if (!inside() || event.getMode() == FogRenderer.FogMode.FOG_SKY) {
                return;
            }
            event.setNearPlaneDistance(14f);
            event.setFarPlaneDistance(Math.min(event.getFarPlaneDistance(), 62f));
            event.setCanceled(true);
        }

        @SubscribeEvent(priority = EventPriority.LOW)
        public static void dreamFogColor(ViewportEvent.ComputeFogColor event) {
            if (!inside()) {
                return;
            }
            event.setRed(FOG_R);
            event.setGreen(FOG_G);
            event.setBlue(FOG_B);
        }
    }
}
