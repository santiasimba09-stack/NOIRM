package com.noirm.client.rinnegan;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.client.ui.Theme;
import com.noirm.rinnegan.KeptMoons;
import com.noirm.rinnegan.RinnePackets;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.DimensionSpecialEffects;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterDimensionSpecialEffectsEvent;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.ViewportEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/** The moons that stayed, in the sky over the land; and the sky over such a moon, with the earth in it ({@link KeptMoons}). */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class MoonSky extends DimensionSpecialEffects {
    private static final ResourceLocation MOON = Noirm.id("textures/environment/kept_moon.png"), EARTH = Noirm.id("textures/environment/earth.png"), CLOUDS = Noirm.id("textures/environment/earth_clouds.png");
    /** Half as wide as the sky is far (the game's own moon: 20). */
    private static final float BIG = 27f;

    private static List<KeptMoons.Moon> moons = List.of();
    private static final Map<UUID, Float> THERE = new HashMap<>();
    private static boolean first = true;
    private static int way, ways;
    private static boolean up;
    private static float dark, darkBefore;

    public MoonSky() {
        super(Float.NaN, false, SkyType.NONE, false, false);
    }

    public static void moons(RinnePackets.Moons all) {
        for (KeptMoons.Moon moon : all.all()) {
            THERE.putIfAbsent(moon.owner(), first ? 1f : 0f); // a new one comes out slowly
        }
        first = false;
        moons = all.all();
        THERE.keySet().removeIf(id -> moons.stream().noneMatch(m -> m.owner().equals(id)));
    }

    /** They leave the ground, and in so many ticks they are somewhere else. */
    static void voyage(int ticks, boolean upwards) {
        way = ways = ticks;
        up = upwards;
        QuietScreen.hush(ticks + 50);
    }

    @SubscribeEvent
    public static void moonsRise(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END || mc.isPaused()) {
            return;
        }
        if (mc.level == null) {
            moons = List.of();
            THERE.clear();
            first = true;
            way = 0;
            dark = darkBefore = 0;
            return;
        }
        THERE.replaceAll((id, there) -> Math.min(1f, there + 0.012f));
        darkBefore = dark;
        if (way > 0) {
            way--;
            dark = Mth.clamp(1.25f - way / (ways * 0.55f), 0f, 1f);
        } else {
            dark = Math.max(0f, dark - 0.045f);
        }
    }

    // ---------------------------------------------------------------- over the land

    @SubscribeEvent
    public static void keptMoons(RenderLevelStageEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_SKY || moons.isEmpty() || mc.level == null || mc.level.dimension() != Level.OVERWORLD) {
            return;
        }
        float partial = event.getPartialTick(), night = Mth.clamp(mc.level.getStarBrightness(partial) * 2f, 0f, 1f), clear = 1 - mc.level.getRainLevel(partial);
        if (clear <= 0.02f) {
            return;
        }
        PoseStack stack = event.getPoseStack();
        RenderSystem.enableBlend();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        for (KeptMoons.Moon moon : moons) {
            float there = THERE.getOrDefault(moon.owner(), 1f), ease = there * there * (3 - 2 * there);
            Vec3 at = KeptMoons.direction(moon.owner());
            stack.pushPose();
            stack.mulPose(new Quaternionf().rotationTo(0f, 0f, 1f, (float) at.x, (float) at.y, (float) at.z));
            stack.translate(0, 0, 100);
            stack.mulPose(Axis.ZP.rotationDegrees(18 + moon.slot() * 47));
            Matrix4f m = stack.last().pose();
            float size = BIG * (0.35f + 0.65f * ease);
            RenderSystem.blendFuncSeparate(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA, com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE,
                    com.mojang.blaze3d.platform.GlStateManager.SourceFactor.ONE, com.mojang.blaze3d.platform.GlStateManager.DestFactor.ZERO);
            glow(m, size * 0.9f, size * 1.9f, 0xCFC4FF, (0.10f + 0.24f * night + 0.7f * (1 - ease)) * clear * Math.min(1f, there * 6));
            RenderSystem.defaultBlendFunc();
            disc(m, size, ease * clear * Mth.lerp(night, 0.62f, 1f), Mth.lerp(night, 1f, 0.94f));
            stack.popPose();
        }
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    private static void disc(Matrix4f m, float size, float alpha, float lit) {
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, MOON);
        RenderSystem.setShaderColor(lit, lit, Math.min(1f, lit * 1.04f), alpha);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX);
        b.vertex(m, -size, size, 0).uv(0, 0).endVertex();
        b.vertex(m, size, size, 0).uv(1, 0).endVertex();
        b.vertex(m, size, -size, 0).uv(1, 1).endVertex();
        b.vertex(m, -size, -size, 0).uv(0, 1).endVertex();
        BufferUploader.drawWithShader(b.end());
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
    }

    private static void glow(Matrix4f m, float in, float out, int color, float alpha) {
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.TRIANGLE_STRIP, DefaultVertexFormat.POSITION_COLOR);
        int red = color >> 16 & 255, green = color >> 8 & 255, blue = color & 255;
        for (int i = 0; i <= 48; i++) {
            float a = i * Mth.TWO_PI / 48;
            b.vertex(m, Mth.cos(a) * in, Mth.sin(a) * in, 0).color(red, green, blue, (int) (255 * Mth.clamp(alpha, 0f, 1f))).endVertex();
            b.vertex(m, Mth.cos(a) * out, Mth.sin(a) * out, 0).color(red, green, blue, 0).endVertex();
        }
        BufferUploader.drawWithShader(b.end());
    }

    // ---------------------------------------------------------------- up there

    @Override
    public Vec3 getBrightnessDependentFogColor(Vec3 fog, float brightness) {
        return new Vec3(0.02, 0.018, 0.045);
    }

    @Override
    public boolean isFoggyAt(int x, int y) {
        return false;
    }

    @Override
    public boolean renderClouds(ClientLevel level, int ticks, float partial, PoseStack pose, double x, double y, double z, Matrix4f projection) {
        return true;
    }

    @Override
    public boolean renderSnowAndRain(ClientLevel level, int ticks, float partial, LightTexture light, double x, double y, double z) {
        return true;
    }

    @Override
    public boolean tickRain(ClientLevel level, int ticks, Camera camera) {
        return true;
    }

    @Override
    public boolean renderSky(ClientLevel level, int ticks, float partial, PoseStack stack, Camera camera, Matrix4f projection, boolean foggy, Runnable fog) {
        float time = ticks + partial;
        RenderSystem.depthMask(false);
        RenderSystem.disableDepthTest();
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        stars(stack, time);
        // the sun goes round as it does down there; the earth shows its day and its night by it
        float day = (level.getDayTime() % 24000L + partial) / 24000f * Mth.TWO_PI;
        Vec3 sun = new Vec3(Mth.cos(day) * 0.95, 0.36, -0.30 + 0.62 * Mth.sin(day + 0.5f)).normalize(); // mostly behind whoever looks at the earth: a full one, a half one, and for an hour a thin one
        RenderSystem.blendFuncSeparate(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.SRC_ALPHA, com.mojang.blaze3d.platform.GlStateManager.DestFactor.ONE,
                com.mojang.blaze3d.platform.GlStateManager.SourceFactor.ONE, com.mojang.blaze3d.platform.GlStateManager.DestFactor.ZERO);
        turnedTo(stack, sun, () -> {
            glow(stack.last().pose(), 0f, 30f, 0xFFE9C8, 0.34f);
            glow(stack.last().pose(), 0f, 9f, 0xFFF6E6, 0.9f);
            glow(stack.last().pose(), 3.4f, 5.5f, 0xFFFFFF, 1f);
            glow(stack.last().pose(), 0f, 3.6f, 0xFFFFFF, 1f);
        });
        turnedTo(stack, KeptMoons.EARTH, () -> {
            glow(stack.last().pose(), 29f, 50f, 0x3A78E0, 0.42f);
            glow(stack.last().pose(), 29.4f, 34f, 0x9CD0FF, 0.75f);
        });
        RenderSystem.defaultBlendFunc();
        globe(stack, sun, EARTH, 30f, time * 0.00016f, true);
        globe(stack, sun, CLOUDS, 30.4f, time * 0.00026f + 0.3f, false);
        RenderSystem.enableCull();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        return true;
    }

    private static void turnedTo(PoseStack stack, Vec3 at, Runnable draw) {
        Vec3 way = at.normalize();
        stack.pushPose();
        stack.mulPose(new Quaternionf().rotationTo(0f, 0f, 1f, (float) way.x, (float) way.y, (float) way.z));
        stack.translate(0, 0, 100);
        draw.run();
        stack.popPose();
    }

    /** The night all round: deep blue, a band of dust across it, and more stars than one has ever seen. */
    private static void stars(PoseStack stack, float time) {
        Matrix4f m = stack.last().pose();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int rows = 14, sides = 32;
        for (int row = 0; row < rows; row++) {
            for (int i = 0; i < sides; i++) {
                for (int q = 0; q < 4; q++) {
                    float v = (row + (q >= 2 ? 1 : 0)) * Mth.PI / rows, a = (i + (q == 1 || q == 2 ? 1 : 0)) * Mth.TWO_PI / sides;
                    float x = Mth.sin(v) * Mth.cos(a), y = Mth.cos(v), z = Mth.sin(v) * Mth.sin(a), band = band(x, y, z);
                    b.vertex(m, x * 110, y * 110, z * 110).color(0.018f + 0.085f * band, 0.014f + 0.06f * band, 0.045f + 0.15f * band, 1f).endVertex();
                }
            }
        }
        RandomSource random = RandomSource.create(4711);
        for (int i = 0; i < 1900; i++) {
            float x = random.nextFloat() * 2 - 1, y = random.nextFloat() * 2 - 1, z = random.nextFloat() * 2 - 1, d = x * x + y * y + z * z, roll = random.nextFloat(), hue = random.nextFloat(), beat = random.nextFloat();
            if (d > 1 || d < 0.01f) {
                continue;
            }
            d = 1 / Mth.sqrt(d);
            x *= d;
            y *= d;
            z *= d;
            float dust = band(x, y, z);
            if (i > 700 && roll > dust * 1.3f) { // most of them lie in the band
                continue;
            }
            float size = i < 60 ? 0.34f + 0.3f * hue : 0.10f + 0.16f * roll, lit = (i < 60 ? 0.9f : 0.35f + 0.5f * hue) * (0.82f + 0.18f * Mth.sin(time * (0.03f + 0.08f * beat) + beat * 40));
            float red = hue < 0.25f ? 0.72f : 1f, green = hue < 0.25f ? 0.82f : hue > 0.8f ? 0.86f : 0.97f, blue = hue > 0.8f ? 0.72f : 1f;
            // two sides across the way to it
            float len = Mth.sqrt(x * x + z * z), ax = len < 0.01f ? 1 : -z / len, az = len < 0.01f ? 0 : x / len, bx = -y * az, by = x * az - z * ax, bz = y * ax;
            for (int q = 0; q < 4; q++) {
                float s = (q == 0 || q == 3 ? -1 : 1) * size, t = (q < 2 ? -1 : 1) * size;
                b.vertex(m, x * 105 + ax * s + bx * t, y * 105 + by * t, z * 105 + az * s + bz * t).color(red, green, blue, lit).endVertex();
            }
        }
        BufferUploader.drawWithShader(b.end());
    }

    /** How much of the band of dust lies in this direction, 0-1. */
    private static float band(float x, float y, float z) {
        float off = Math.abs(x * 0.52f + y * 0.62f - z * 0.58f), curl = 0.09f * Mth.sin(x * 7 + z * 5) + 0.05f * Mth.sin(y * 13 - x * 9);
        float t = Mth.clamp(1 - Math.abs(off + curl) / 0.36f, 0f, 1f);
        return t * t;
    }

    /** A ball with a picture round it, lit from where the sun is. */
    private static void globe(PoseStack stack, Vec3 sun, ResourceLocation picture, float r, float turn, boolean solid) {
        Vec3 at = KeptMoons.EARTH;
        stack.pushPose();
        stack.translate(at.x * 100, at.y * 100, at.z * 100);
        Quaternionf tilt = new Quaternionf().rotateZ(0.40f).rotateX(-0.16f);
        Matrix4f m = stack.last().pose();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, picture);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        int rows = 24, sides = 48;
        org.joml.Vector3f p = new org.joml.Vector3f();
        float[][] v = new float[4][6];
        for (int row = 0; row < rows; row++) {
            for (int i = 0; i < sides; i++) {
                boolean seen = false;
                for (int q = 0; q < 4; q++) {
                    float la = (row + (q >= 2 ? 1 : 0)) * Mth.PI / rows, u = (i + (q == 1 || q == 2 ? 1 : 0)) / (float) sides, lo = (u + turn) * Mth.TWO_PI;
                    tilt.transform(p.set(Mth.sin(la) * Mth.cos(lo), Mth.cos(la), Mth.sin(la) * Mth.sin(lo)));
                    float faces = (float) -(p.x * at.x + p.y * at.y + p.z * at.z), light = (float) (p.x * sun.x + p.y * sun.y + p.z * sun.z);
                    float day = Mth.clamp((light + 0.14f) / 0.42f, 0f, 1f), edge = Mth.clamp(1.15f - faces, 0f, 1f);
                    seen |= faces > 0.24f;
                    v[q] = new float[] {p.x * r, p.y * r, p.z * r, u, la / Mth.PI, solid ? 0.055f + 0.98f * day - 0.16f * edge : 0.03f + 0.97f * day};
                }
                if (!seen) {
                    continue;
                }
                for (float[] c : v) {
                    float l = Mth.clamp(c[5], 0f, 1f);
                    b.vertex(m, c[0], c[1], c[2]).uv(c[3], c[4]).color(l, l, solid ? Math.min(1f, l + 0.045f) : l, 1f).endVertex();
                }
            }
        }
        BufferUploader.drawWithShader(b.end());
        stack.popPose();
    }

    @SubscribeEvent
    public static void clearOverThere(ViewportEvent.RenderFog event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null && mc.level.dimension() == KeptMoons.PLACE && event.getCamera().getFluidInCamera() == net.minecraft.world.level.material.FogType.NONE) { // there is no air for a haze
            event.setNearPlaneDistance(900f);
            event.setFarPlaneDistance(1000f);
            event.setCanceled(true);
        }
    }

    /** The dark between down here and up there. */
    private static void between(GuiGraphics g, float partial, int width, int height) {
        float t = Mth.lerp(partial, darkBefore, dark);
        if (t <= 0.01f) {
            return;
        }
        g.fill(0, 0, width, height, Theme.alpha(0xFF06040F, t));
        RandomSource random = RandomSource.create(99);
        float gone = (ways - way + partial) / Math.max(1f, ways);
        for (int i = 0; i < 130; i++) { // stars run past
            float x = random.nextFloat() * width, speed = 0.5f + random.nextFloat() * 1.6f, y = Mth.frac(random.nextFloat() + (up ? 1 : -1) * gone * speed) * height;
            int tall = Math.round(1 + 26 * speed * Mth.clamp(way / (float) Math.max(1, ways) * 1.6f, 0f, 1f) * t);
            g.fill((int) x, (int) y, (int) x + 1, (int) y + tall, Theme.alpha(i % 5 == 0 ? 0xFFCDBEFF : 0xFFFFFFFF, t * (0.25f + 0.5f * random.nextFloat())));
        }
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class MoonSkyRegistration {
        private MoonSkyRegistration() {}

        @SubscribeEvent
        public static void registerMoonSky(RegisterDimensionSpecialEffectsEvent event) {
            event.register(Noirm.id("moon"), new MoonSky());
        }

        @SubscribeEvent
        public static void registerVoyage(RegisterGuiOverlaysEvent event) {
            event.registerAboveAll("moon_voyage", (gui, g, partial, width, height) -> between(g, partial, width, height));
        }
    }
}
