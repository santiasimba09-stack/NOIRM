package com.noirm.client.impact;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.noirm.Noirm;
import com.noirm.impact.FeelSettings;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderGuiEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/**
 * The impact frame (docs/WAVE_UNIQUE_RUNS.md wave 2): for about a tenth of a second the world becomes a manga panel,
 * light turned to ink, every edge inked in the hitter's colour, speed lines bursting from the blow. A post shader
 * ({@code shaders/program/impact_frame.fsh}) run over the world before the HUD is drawn, so the hotbar stays clear.
 * If the shader can't load (an old driver, a shader pack), an overlay stands in: a white flash, an inverted
 * screen and the same lines. Off with {@code flashes = false}; at most one every {@link #COOLDOWN_MS}.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class ImpactFrame {
    /** How long it holds, in ms (a few frames). */
    public static final long DURATION_MS = 120;
    /** The shortest gap between two frames. */
    public static final long COOLDOWN_MS = 1500;

    private static PostChain chain;
    private static PostPass pass;
    private static boolean failed;
    private static int width, height;

    private static long startMs = -COOLDOWN_MS;
    private static float r = 1f, g = 0.25f, b = 0.2f;
    private static Vec3 at = Vec3.ZERO;
    private static float seed;

    private ImpactFrame() {}

    /** Starts a frame centred on {@code where} (world space) in {@code colour}; false if off or too soon. */
    public static boolean trigger(Vec3 where, int colour) {
        if (!FeelSettings.flashes()) {
            return false;
        }
        long now = System.currentTimeMillis();
        if (now - startMs < COOLDOWN_MS) {
            return false;
        }
        startMs = now;
        at = where;
        r = ((colour >> 16) & 0xFF) / 255f;
        g = ((colour >> 8) & 0xFF) / 255f;
        b = (colour & 0xFF) / 255f;
        seed = (float) (now % 1000) / 37f;
        return true;
    }

    /** 0–1 while a frame shows: in at once, a short hold, then out. */
    public static float strength() {
        long t = System.currentTimeMillis() - startMs;
        if (t < 0 || t > DURATION_MS) {
            return 0f;
        }
        float u = t / (float) DURATION_MS;
        return u < 0.7f ? 1f : 1f - (u - 0.7f) / 0.3f;
    }

    public static boolean usingShader() {
        return chain != null && !failed;
    }

    /** Runs the post shader over the world, before the HUD. */
    @SubscribeEvent
    public static void beforeHud(RenderGuiEvent.Pre event) {
        float s = strength();
        if (s <= 0f || failed) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        if (!ensureChain(mc, main)) {
            return;
        }
        float[] centre = screenPoint(mc, at);
        pass.getEffect().safeGetUniform("Strength").set(s);
        pass.getEffect().safeGetUniform("Accent").set(r, g, b);
        pass.getEffect().safeGetUniform("Center").set(centre[0], centre[1]);
        pass.getEffect().safeGetUniform("Seed").set(seed);
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.resetTextureMatrix();
        chain.process(event.getPartialTick());
        main.bindWrite(true);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
    }

    private static boolean ensureChain(Minecraft mc, RenderTarget main) {
        if (chain == null) {
            try {
                chain = new PostChain(mc.getTextureManager(), mc.getResourceManager(), main, Noirm.id("shaders/post/impact_frame.json"));
                RenderTarget swap = chain.getTempTarget("swap");
                pass = chain.addPass("noirm:impact_frame", main, swap);
                chain.addPass("blit", swap, main);
                width = -1;
            } catch (Exception e) {
                Noirm.LOGGER.warn("NOIRM impact frame shader didn't load, using the overlay instead: {}", e.toString());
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

    /** Where {@code world} falls on the screen, 0–1 from the bottom left (the shader's texture space). */
    private static float[] screenPoint(Minecraft mc, Vec3 world) {
        Camera camera = mc.gameRenderer.getMainCamera();
        Vec3 rel = world.subtract(camera.getPosition());
        Matrix4f view = new Matrix4f().rotationY(Mth.PI).rotate(camera.rotation().conjugate(new org.joml.Quaternionf()));
        Matrix4f proj = mc.gameRenderer.getProjectionMatrix(mc.options.fov().get());
        Vector4f v = new Vector4f((float) rel.x, (float) rel.y, (float) rel.z, 1f);
        view.transform(v);
        proj.transform(v);
        if (v.w <= 0.01f) {
            return new float[]{0.5f, 0.5f};
        }
        float x = Mth.clamp(v.x / v.w * 0.5f + 0.5f, 0f, 1f);
        float y = Mth.clamp(v.y / v.w * 0.5f + 0.5f, 0f, 1f);
        return new float[]{x, y};
    }

    /** The stand-in when the shader can't run: an inverted, flashed screen with dark lines (an overlay). */
    static void renderFallback(ForgeGui gui, GuiGraphics gfx, float partialTick, int w, int h) {
        float s = strength();
        if (s <= 0f || usingShader()) {
            return;
        }
        gfx.flush();
        // Invert what's behind: white drawn with (1 - dst) blending.
        RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionColorShader);
        RenderSystem.enableBlend();
        RenderSystem.blendFunc(com.mojang.blaze3d.platform.GlStateManager.SourceFactor.ONE_MINUS_DST_COLOR,
                com.mojang.blaze3d.platform.GlStateManager.DestFactor.ZERO);
        RenderSystem.disableCull();
        com.mojang.blaze3d.vertex.BufferBuilder bb = com.mojang.blaze3d.vertex.Tesselator.getInstance().getBuilder();
        bb.begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_COLOR);
        Matrix4f m = gfx.pose().last().pose();
        bb.vertex(m, 0, h, 0).color(1f, 1f, 1f, 1f).endVertex();
        bb.vertex(m, w, h, 0).color(1f, 1f, 1f, 1f).endVertex();
        bb.vertex(m, w, 0, 0).color(1f, 1f, 1f, 1f).endVertex();
        bb.vertex(m, 0, 0, 0).color(1f, 1f, 1f, 1f).endVertex();
        com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(bb.end());
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        int a = (int) (s * 110) << 24;
        gfx.fill(0, 0, w, h, a | ((int) (r * 255) << 16) | ((int) (g * 255) << 8) | (int) (b * 255));
        gfx.flush();
        SpeedLines.rays(gfx, w / 2f, h / 2f, 44, (long) (seed * 1000), 0.28f, 0x000000, s * 0.85f);
    }
}
