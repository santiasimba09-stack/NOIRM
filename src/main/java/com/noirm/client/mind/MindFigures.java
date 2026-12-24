package com.noirm.client.mind;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.noirm.Noirm;
import com.noirm.client.science.Hologram;
import com.noirm.entity.SparringNinja;
import com.noirm.mind.MindForm;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;

import java.io.IOException;
import java.util.HashMap;
import java.util.Map;

/**
 * The people inside your mind (docs/WAVE_SCIENCE.md S2): mind figures are sparring ninjas with a {@link MindForm}, and
 * every textured part of them is drawn by {@code shaders/core/rendertype_noirm_mind} in that form's look (ink shades,
 * sepia memories, flickering phantoms, Kāma's crimson lines, wood, beast chakra). The form rides in each vertex's
 * colour. The dark self wears your own skin, in negative, and none of a stranger's hair or gear. Under each figure
 * the water ripples in the form's colour.
 */
public final class MindFigures {
    private static ShaderInstance shader;
    private static final Map<ResourceLocation, RenderType> TYPES = new HashMap<>();
    private static boolean logged;

    private MindFigures() {}

    /** The form's colour (ripples, the HUD). */
    public static int color(MindForm form) {
        return switch (form) {
            case SHADE -> 0x30C8D0;
            case MEMORY -> 0xF0B060;
            case PHANTOM -> 0xFF2040;
            case VESSEL -> 0xFF1030;
            case DARK -> 0xA040FF;
            case WOOD -> 0x60E050;
            case BEAST -> 0xFF7020;
            default -> 0xFFFFFF;
        };
    }

    /** The skin to draw {@code ninja} with, or null to keep its own (the dark self wears yours). */
    public static ResourceLocation texture(SparringNinja ninja) {
        if (MindForm.of(ninja.mindForm()) != MindForm.DARK) {
            return null;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return null;
        }
        ResourceLocation own = com.noirm.client.PlayerSkins.override(mc.player);
        return own != null ? own : mc.player.getSkinTextureLocation();
    }

    /** Whether the mind look works (the shader loaded). */
    public static boolean ready() {
        return shader != null && Hologram.ready();
    }

    /** A buffer source that draws {@code ninja}'s parts in its form; with {@code onlyTexture}, other textures are left out. */
    public static MultiBufferSource buffers(MultiBufferSource buffers, SparringNinja ninja, ResourceLocation onlyTexture) {
        MindForm form = MindForm.of(ninja.mindForm());
        if (!logged) {
            logged = true;
            Noirm.LOGGER.info("Mind figures: shader {}, holograms {}", shader != null ? "loaded" : "MISSING", Hologram.ready() ? "ready" : "broken");
        }
        if (shader == null) {
            return buffers;
        }
        int code = Mth.clamp(form.ordinal(), 0, 7) * 32;
        return type -> {
            ResourceLocation texture = Hologram.textureOf(type);
            if (texture == null || type.format() != DefaultVertexFormat.NEW_ENTITY) {
                return buffers.getBuffer(type);
            }
            if (onlyTexture != null && !onlyTexture.equals(texture)) {
                return Nothing.INSTANCE;
            }
            return new Coded(buffers.getBuffer(TYPES.computeIfAbsent(texture, MindType::of)), code);
        };
    }

    /** Somebody in ink and paper (the Rinnegan's shadows): {@code red}: their edge burns, they are somebody else's. Null: the shader isn't there. */
    public static MultiBufferSource inked(MultiBufferSource buffers, float alpha, boolean red) {
        return shader == null ? null : type -> {
            ResourceLocation texture = Hologram.textureOf(type);
            return texture == null || type.format() != DefaultVertexFormat.NEW_ENTITY ? Nothing.INSTANCE
                    : new Inked(buffers.getBuffer(TYPES.computeIfAbsent(texture, MindType::of)), alpha, red ? 0 : 255);
        };
    }

    /** Only light, running in lines over whatever is drawn: too much chakra under a skin. Null: the shader isn't there. */
    public static MultiBufferSource lines(MultiBufferSource buffers, int color, float strong) {
        int packed = (color >> 19 & 31) << 11 | (color >> 10 & 63) << 5 | color >> 3 & 31; // two bytes are all that is left of a vertex' colour
        return shader == null ? null : type -> {
            ResourceLocation texture = Hologram.textureOf(type);
            return texture == null || type.format() != DefaultVertexFormat.NEW_ENTITY || texture.getPath().contains("eyes") ? Nothing.INSTANCE // (an eye's own pixels are far finer)
                    : new Lined(buffers.getBuffer(TYPES.computeIfAbsent(texture, MindType::of)), packed >> 8, packed & 255, strong);
        };
    }

    // ---------------------------------------------------------------- the ripple under a figure

    /** Rings spreading on the water under a figure, in its form's colour. */
    public static void ripple(SparringNinja ninja, float partialTick, PoseStack pose, MultiBufferSource buffers) {
        VertexConsumer vc = buffers.getBuffer(RenderType.lightning());
        int c = color(MindForm.of(ninja.mindForm()));
        int r = c >> 16 & 255, g = c >> 8 & 255, b = c & 255;
        float t = ninja.tickCount + partialTick;
        pose.pushPose();
        pose.translate(0, 0.03, 0);
        Matrix4f m = pose.last().pose();
        int segs = 36;
        for (int k = 0; k < 3; k++) {
            float p = ((t * 0.012f) + k / 3f) % 1f;
            float r0 = 0.3f + p * 1.6f;
            int a = (int) (120 * (1 - p));
            for (int i = 0; i < segs; i++) {
                float a0 = i * Mth.TWO_PI / segs, a1 = (i + 1) * Mth.TWO_PI / segs;
                ring(vc, m, a0, a1, r0, r0 + 0.05f, r, g, b, a);
            }
        }
        pose.popPose();
    }

    private static void ring(VertexConsumer vc, Matrix4f m, float a0, float a1, float r0, float r1, int red, int green, int blue, int alpha) {
        float c0 = Mth.cos(a0), s0 = Mth.sin(a0), c1 = Mth.cos(a1), s1 = Mth.sin(a1);
        vc.vertex(m, c0 * r0, 0, s0 * r0).color(red, green, blue, alpha).endVertex();
        vc.vertex(m, c0 * r1, 0, s0 * r1).color(red, green, blue, alpha).endVertex();
        vc.vertex(m, c1 * r1, 0, s1 * r1).color(red, green, blue, alpha).endVertex();
        vc.vertex(m, c1 * r0, 0, s1 * r0).color(red, green, blue, alpha).endVertex();
    }

    // ---------------------------------------------------------------- the vertex colour carries the form

    /** Passes everything through, but every colour becomes (form code, 255, 255, alpha). */
    private record Coded(VertexConsumer out, int code) implements VertexConsumer {
        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            out.vertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            out.color(code, 255, 255, a);
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            out.uv(u, v);
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            out.overlayCoords(u, v);
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            out.uv2(u, v);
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
        public void vertex(float x, float y, float z, float r, float g, float b, float a, float u, float v, int overlay, int light,
                           float nx, float ny, float nz) {
            out.vertex(x, y, z, code / 255f, 1f, 1f, a, u, v, overlay, light, nx, ny, nz);
        }

        @Override
        public void defaultColor(int r, int g, int b, int a) {
            out.defaultColor(code, 255, 255, a);
        }

        @Override
        public void unsetDefaultColor() {
            out.unsetDefaultColor();
        }
    }

    /** The same for somebody in ink: form 0, whose they are in green, how solid in alpha. */
    private record Inked(VertexConsumer out, float strong, int mine) implements VertexConsumer {
        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            out.vertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            out.color(0, mine, 255, a < 8 ? 0 : (int) (255 * strong));
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            out.uv(u, v);
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            out.overlayCoords(u, v);
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            out.uv2(u, v);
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
        public void vertex(float x, float y, float z, float r, float g, float b, float a, float u, float v, int overlay, int light,
                           float nx, float ny, float nz) {
            out.vertex(x, y, z, 0f, mine / 255f, 1f, a < 0.03f ? 0 : strong, u, v, overlay, light, nx, ny, nz);
        }

        @Override
        public void defaultColor(int r, int g, int b, int a) {
            out.defaultColor(0, mine, 255, a);
        }

        @Override
        public void unsetDefaultColor() {
            out.unsetDefaultColor();
        }
    }

    /** The same for light in lines: form 8, its colour in green and blue, how much of it in alpha. */
    private record Lined(VertexConsumer out, int high, int low, float strong) implements VertexConsumer {
        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            out.vertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            out.color(255, high, low, a < 8 ? 0 : (int) (255 * strong));
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            out.uv(u, v);
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            out.overlayCoords(u, v);
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            out.uv2(u, v);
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
        public void vertex(float x, float y, float z, float r, float g, float b, float a, float u, float v, int overlay, int light,
                           float nx, float ny, float nz) {
            out.vertex(x, y, z, 1f, high / 255f, low / 255f, a < 0.03f ? 0 : strong, u, v, overlay, light, nx, ny, nz);
        }

        @Override
        public void defaultColor(int r, int g, int b, int a) {
            out.defaultColor(255, high, low, a);
        }

        @Override
        public void unsetDefaultColor() {
            out.unsetDefaultColor();
        }
    }

    /** Draws nothing (a stranger's hair and gear on your dark self). */
    private enum Nothing implements VertexConsumer {
        INSTANCE;

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            return this;
        }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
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
        public void defaultColor(int r, int g, int b, int a) {
        }

        @Override
        public void unsetDefaultColor() {
        }
    }

    // ---------------------------------------------------------------- the render type

    private static final class MindType extends RenderType {
        private static final ShaderStateShard SHADER = new ShaderStateShard(() -> shader);

        static RenderType of(ResourceLocation texture) {
            return create("noirm_mind_figure", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, true, true,
                    CompositeState.builder()
                            .setShaderState(SHADER)
                            .setTextureState(new TextureStateShard(texture, false, false))
                            .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                            .setCullState(CULL)
                            .setLightmapState(LIGHTMAP)
                            .setOverlayState(OVERLAY)
                            .createCompositeState(true));
        }

        private MindType(String name, VertexFormat format, VertexFormat.Mode mode, int size, boolean crumbling, boolean sort,
                         Runnable setup, Runnable clear) {
            super(name, format, mode, size, crumbling, sort, setup, clear);
        }
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class MindShaderRegistration {
        private MindShaderRegistration() {}

        @SubscribeEvent
        public static void registerMindShader(RegisterShadersEvent event) throws IOException {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), Noirm.id("rendertype_noirm_mind"),
                    DefaultVertexFormat.NEW_ENTITY), loaded -> {
                shader = loaded;
                Noirm.LOGGER.info("Mind figures: shader loaded");
            });
        }
    }
}
