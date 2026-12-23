package com.noirm.client;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.noirm.Noirm;
import com.noirm.dojutsu.Byakugan;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.gui.overlay.ForgeGui;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Bodies as flat see-through shapes of one colour, for every way of seeing without eyes: the blindfold's and the blind's chakra
 * sense ({@link com.noirm.client.science.BlindfoldSight}) and what stands behind a wall for an open Byakugan
 * ({@link com.noirm.client.eyes.WhiteSightView}, which draws the rest of that eye's sight). Also the eye's pale rim.
 */
public final class ByakuganVision {
    private ByakuganVision() {}

    /** Pale veins at the screen edges while the eye is open. */
    static void renderVignette(ForgeGui gui, GuiGraphics graphics, float partialTick, int width, int height) {
        if (!ClientPowers.localByakuganActive() || gui.getMinecraft().options.hideGui) {
            return;
        }
        int color = 0x50D8D0FF;
        int edge = Math.max(24, width / 12);
        graphics.fillGradient(0, 0, width, edge, color, 0);
        graphics.fillGradient(0, height - edge, width, height, 0, color);
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class VignetteRegistration {
        private VignetteRegistration() {}

        @SubscribeEvent
        public static void registerOverlays(RegisterGuiOverlaysEvent event) {
            event.registerBelowAll("byakugan_vignette", ByakuganVision::renderVignette);
        }
    }

    /**
     * Draws {@code entity} as a flat see-through silhouette of {@code argb} into {@code buffers} (the blindfold's chakra
     * sight uses it too, docs/WAVE_SCIENCE.md). End the batch with {@link #flushSilhouettes}.
     */
    public static void silhouette(LivingEntity entity, float partialTick, Vec3 cam, PoseStack poseStack, MultiBufferSource.BufferSource buffers,
                                  int argb) {
        Minecraft minecraft = Minecraft.getInstance();
        double x = Mth.lerp(partialTick, entity.xOld, entity.getX()) - cam.x;
        double y = Mth.lerp(partialTick, entity.yOld, entity.getY()) - cam.y;
        double z = Mth.lerp(partialTick, entity.zOld, entity.getZ()) - cam.z;
        poseStack.pushPose();
        poseStack.translate(x, y, z);
        EntityRenderer<? super LivingEntity> renderer = minecraft.getEntityRenderDispatcher().getRenderer(entity);
        try {
            renderer.render(entity, Mth.lerp(partialTick, entity.yRotO, entity.getYRot()), partialTick, poseStack,
                    new Silhouettes(buffers, argb), 0xF000F0);
        } catch (RuntimeException ignored) {
            // A modded renderer that can't draw this way just isn't shown.
        }
        poseStack.popPose();
    }

    /** Whatever is drawn into it comes out in {@code argb}, positions only. */
    public static VertexConsumer tinted(VertexConsumer into, int argb) {
        return new Tinted(into, argb);
    }

    /** A model drawn into this comes out as a flat shape of {@code argb} (end with {@link #flushSilhouettes}). */
    public static MultiBufferSource shapes(MultiBufferSource.BufferSource buffers, int argb) {
        return new Silhouettes(buffers, argb);
    }

    /** Swallows what is drawn into it. */
    public static VertexConsumer nothing() {
        return NoVertices.INSTANCE;
    }

    /** The silhouette buffer itself (flat colour quads, no depth test), for anything else drawn in the same pass. */
    public static VertexConsumer silhouetteBuffer(MultiBufferSource.BufferSource buffers) {
        return buffers.getBuffer(XRayType.SILHOUETTE);
    }

    /** Draws the silhouettes queued so far, through walls. */
    public static void flushSilhouettes(MultiBufferSource.BufferSource buffers) {
        RenderSystem.disableDepthTest();
        buffers.endBatch(XRayType.SILHOUETTE);
        RenderSystem.enableDepthTest();
    }

    /** Sends every model quad to the see-through silhouette type, in one color; drops the rest. */
    private record Silhouettes(MultiBufferSource.BufferSource buffers, int color) implements MultiBufferSource {
        @Override
        public VertexConsumer getBuffer(RenderType type) {
            if (type.outline().isEmpty()) {
                return NoVertices.INSTANCE;
            }
            return new Tinted(buffers.getBuffer(XRayType.SILHOUETTE), color);
        }
    }

    /** Keeps only position and forces the color (the silhouette format has nothing else). */
    private static final class Tinted implements VertexConsumer {
        private final VertexConsumer delegate;
        private final int r;
        private final int g;
        private final int b;
        private final int a;

        Tinted(VertexConsumer delegate, int argb) {
            this.delegate = delegate;
            this.a = argb >>> 24;
            this.r = argb >> 16 & 0xFF;
            this.g = argb >> 8 & 0xFF;
            this.b = argb & 0xFF;
        }

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            delegate.vertex(x, y, z).color(r, g, b, a);
            return this;
        }

        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            return this;
        }

        @Override
        public void endVertex() {
            delegate.endVertex();
        }

        @Override
        public void defaultColor(int red, int green, int blue, int alpha) {
        }

        @Override
        public void unsetDefaultColor() {
        }
    }

    private static final class NoVertices implements VertexConsumer {
        static final NoVertices INSTANCE = new NoVertices();

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            return this;
        }

        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha) {
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            return this;
        }

        @Override
        public void endVertex() {
        }

        @Override
        public void defaultColor(int red, int green, int blue, int alpha) {
        }

        @Override
        public void unsetDefaultColor() {
        }
    }

    /** A translucent, no-depth-test, color-only render type. Subclassing gives access to the shard constants. */
    private static final class XRayType extends RenderType {
        static final RenderType SILHOUETTE = RenderType.create("noirm_byakugan_silhouette", DefaultVertexFormat.POSITION_COLOR,
                VertexFormat.Mode.QUADS, 4096, false, false, // no per-frame sorting: it's a flat glow
                CompositeState.builder()
                        .setShaderState(POSITION_COLOR_SHADER)
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setDepthTestState(NO_DEPTH_TEST)
                        .setCullState(NO_CULL)
                        .setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false));

        private XRayType(String name, VertexFormat format, VertexFormat.Mode mode, int size, boolean crumbling, boolean sort,
                         Runnable setup, Runnable clear) {
            super(name, format, mode, size, crumbling, sort, setup, clear);
        }
    }
}
