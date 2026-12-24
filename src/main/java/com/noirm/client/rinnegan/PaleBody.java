package com.noirm.client.rinnegan;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.Noirm;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;

/** Somebody drawn once more, pale and see-through: a soul on its way out, a shadow nobody else sees. */
public final class PaleBody {
    private static final ResourceLocation WHITE = Noirm.id("textures/misc/spacetime_white.png");
    /** Is one being drawn now? What hangs on bodies (names, arms, rings) leaves them alone then. */
    private static boolean drawing;

    private PaleBody() {}

    public static boolean drawing() {
        return drawing;
    }

    /** Runs {@code work}, which draws such a body in its own way. */
    static void drawing(Runnable work) {
        boolean was = drawing;
        drawing = true;
        try {
            work.run();
        } finally {
            drawing = was;
        }
    }

    /** At the stack's place. {@code color}: what its own colours are mixed with; {@code flat}: only that colour, as one shape. */
    static void draw(PoseStack stack, MultiBufferSource buffers, Entity body, float partial, int color, float alpha, boolean flat) {
        if (body == null || alpha <= 0.01f) {
            return;
        }
        @SuppressWarnings("unchecked")
        EntityRenderer<Entity> renderer = (EntityRenderer<Entity>) Minecraft.getInstance().getEntityRenderDispatcher().getRenderer(body);
        float r = (color >> 16 & 255) / 255f, g = (color >> 8 & 255) / 255f, b = (color & 255) / 255f;
        MultiBufferSource pale = asked -> {
            if (asked.format() != DefaultVertexFormat.NEW_ENTITY) {
                return Nothing.INSTANCE;
            }
            return new Pale(buffers.getBuffer(flat ? RenderType.entityTranslucentEmissive(WHITE) : Skins.pale(asked)), r, g, b, alpha, !flat);
        };
        boolean was = drawing;
        drawing = true;
        stack.pushPose();
        try {
            renderer.render(body, Mth.rotLerp(partial, body.yRotO, body.getYRot()), partial, stack, pale, LightTexture.FULL_BRIGHT);
        } catch (RuntimeException e) {
            // one that can't be drawn like this isn't
        } finally {
            drawing = was;
            stack.popPose();
        }
    }

    /** Every layer keeps its own picture, whatever it was to be drawn with. */
    private static final class Skins {
        private static final java.util.regex.Pattern PICTURE = java.util.regex.Pattern.compile("Optional\\[([a-z0-9_.-]+:[a-z0-9_./-]+)]");
        private static final java.util.Map<RenderType, RenderType> KNOWN = new java.util.WeakHashMap<>();

        static RenderType pale(RenderType asked) {
            return KNOWN.computeIfAbsent(asked, type -> {
                java.util.regex.Matcher found = PICTURE.matcher(type.toString());
                return RenderType.entityTranslucent(found.find() ? new ResourceLocation(found.group(1)) : WHITE);
            });
        }
    }

    private static final class Pale implements VertexConsumer {
        private final VertexConsumer out;
        private final float r, g, b, a;
        private final boolean mixes;

        Pale(VertexConsumer out, float r, float g, float b, float a, boolean mixes) {
            this.out = out;
            this.r = r;
            this.g = g;
            this.b = b;
            this.a = a;
            this.mixes = mixes;
        }

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            out.vertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer color(int red, int green, int blue, int alpha) {
            float light = mixes ? (red + green + blue) / 765f * 0.35f + 0.65f : 1f;
            out.color((int) (255 * r * light), (int) (255 * g * light), (int) (255 * b * light), alpha < 8 ? 0 : (int) (a * 255));
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            out.uv(u, v);
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            out.overlayCoords(OverlayTexture.NO_OVERLAY);
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            out.uv2(LightTexture.FULL_BRIGHT);
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            out.normal(x, y, z);
            return this;
        }

        @Override
        public void endVertex() {
            out.endVertex();
        }

        @Override
        public void defaultColor(int red, int green, int blue, int alpha) {}

        @Override
        public void unsetDefaultColor() {}
    }

    private enum Nothing implements VertexConsumer {
        INSTANCE;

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
        public void endVertex() {}

        @Override
        public void defaultColor(int red, int green, int blue, int alpha) {}

        @Override
        public void unsetDefaultColor() {}
    }
}
