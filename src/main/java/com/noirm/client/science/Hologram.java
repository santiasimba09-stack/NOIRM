package com.noirm.client.science;

import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.noirm.Noirm;
import com.noirm.entity.SparringNinja;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.util.ObfuscationReflectionHelper;
import org.joml.Matrix4f;

import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.Method;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Simulator copies drawn as holograms (docs/WAVE_SCIENCE.md): every textured entity part (the body, armour, hair, eye
 * decals, drapes) is re-routed to a hologram render type with the same texture, drawn by
 * {@code shaders/core/rendertype_noirm_hologram} (cyan ramp, rim light, scanlines, a sweeping band, flicker, glitch
 * slices, additive). Anything else (lines, particles, untextured parts) is drawn as usual. Under the copy a projector
 * ring of light turns slowly.
 *
 * <p>The texture of a render type isn't public: it's read once per render type by reflection
 * ({@code RenderType.CompositeRenderType.state → CompositeState.textureState → cutoutTexture()}), by SRG names so it
 * works in the built jar too, and cached. If that ever fails, copies are drawn normally (and it's logged once).
 */
public final class Hologram {
    private static ShaderInstance shader;
    private static final Map<ResourceLocation, RenderType> TYPES = new HashMap<>();
    /** Render type → its texture, or {@link #NONE}. */
    private static final Map<RenderType, ResourceLocation> TEXTURES = new IdentityHashMap<>();
    private static final ResourceLocation NONE = Noirm.id("none");
    private static Field stateField, textureStateField;
    private static Method cutoutTexture;
    private static boolean broken;

    private Hologram() {}

    /** A buffer source that turns {@code buffers}' entity parts into hologram parts. */
    public static MultiBufferSource buffers(MultiBufferSource buffers) {
        if (shader == null || broken) {
            return buffers;
        }
        return type -> {
            ResourceLocation texture = texture(type);
            if (texture == null || type.format() != DefaultVertexFormat.NEW_ENTITY) {
                return buffers.getBuffer(type);
            }
            return buffers.getBuffer(TYPES.computeIfAbsent(texture, HoloType::of));
        };
    }

    /** The texture a render type draws with, or null (the mind figures use it too). */
    public static ResourceLocation textureOf(RenderType type) {
        return texture(type);
    }

    /** The texture a render type draws with, or null. */
    static ResourceLocation texture(RenderType type) {
        ResourceLocation cached = TEXTURES.get(type);
        if (cached != null) {
            return cached == NONE ? null : cached;
        }
        ResourceLocation found = null;
        try {
            if (stateField == null) {
                Class<?> composite = Class.forName("net.minecraft.client.renderer.RenderType$CompositeRenderType");
                stateField = ObfuscationReflectionHelper.findField(composite, "f_110511_");
                Class<?> state = Class.forName("net.minecraft.client.renderer.RenderType$CompositeState");
                textureStateField = ObfuscationReflectionHelper.findField(state, "f_110576_");
                Class<?> shard = Class.forName("net.minecraft.client.renderer.RenderStateShard$EmptyTextureStateShard");
                cutoutTexture = ObfuscationReflectionHelper.findMethod(shard, "m_142706_");
            }
            if (stateField.getDeclaringClass().isInstance(type)) {
                Object state = stateField.get(type);
                Object shard = textureStateField.get(state);
                Object tex = cutoutTexture.invoke(shard);
                if (tex instanceof Optional<?> opt && opt.isPresent() && opt.get() instanceof ResourceLocation rl) {
                    found = rl;
                }
            }
        } catch (ReflectiveOperationException | RuntimeException e) {
            if (!broken) {
                Noirm.LOGGER.warn("Simulator holograms fall back to normal drawing: {}", e.toString());
            }
            broken = true;
        }
        TEXTURES.put(type, found == null ? NONE : found);
        return found;
    }

    /** Whether the hologram look works (shader loaded, reflection fine): tests and the smoke run log it. */
    public static boolean ready() {
        return shader != null && !broken;
    }

    // ---------------------------------------------------------------- the projector ring

    /** A slowly turning ring of light on the ground under a copy, with tick marks, and a faint disc. */
    public static void projector(SparringNinja ninja, float partialTick, PoseStack pose, MultiBufferSource buffers) {
        VertexConsumer vc = buffers.getBuffer(RenderType.lightning());
        float t = (ninja.tickCount + partialTick);
        pose.pushPose();
        pose.translate(0, 0.02, 0);
        Matrix4f m = pose.last().pose();
        float r = 0.9f;
        int segs = 40;
        float spin = t * 0.03f;
        for (int i = 0; i < segs; i++) {
            float a0 = spin + i * Mth.TWO_PI / segs, a1 = spin + (i + 1) * Mth.TWO_PI / segs;
            float pulse = 0.55f + 0.45f * Mth.sin(t * 0.15f + i * 0.6f);
            int alpha = (int) (110 * pulse);
            ring(vc, m, a0, a1, r - 0.05f, r, 0x60, 0xE8, 0xFF, alpha);
            if (i % 5 == 0) {
                ring(vc, m, a0, a0 + 0.04f, r + 0.02f, r + 0.16f, 0xC8, 0xFF, 0xFF, 150);
            }
            ring(vc, m, -a0 * 1.6f, -a1 * 1.6f, 0.45f, 0.48f, 0x30, 0xA0, 0xFF, (int) (70 * pulse));
            ring(vc, m, a0, a1, 0f, r, 0x10, 0x60, 0xA0, 22);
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

    // ---------------------------------------------------------------- the render type

    private static final class HoloType extends RenderType {
        private static final ShaderStateShard SHADER = new ShaderStateShard(() -> shader);

        static RenderType of(ResourceLocation texture) {
            return create("noirm_hologram", DefaultVertexFormat.NEW_ENTITY, VertexFormat.Mode.QUADS, 256, true, true,
                    CompositeState.builder()
                            .setShaderState(SHADER)
                            .setTextureState(new TextureStateShard(texture, false, false))
                            .setTransparencyState(LIGHTNING_TRANSPARENCY)
                            .setCullState(NO_CULL)
                            .setLightmapState(LIGHTMAP)
                            .setOverlayState(OVERLAY)
                            .setWriteMaskState(COLOR_WRITE)
                            .createCompositeState(true));
        }

        private HoloType(String name, VertexFormat format, VertexFormat.Mode mode, int size, boolean crumbling, boolean sort,
                         Runnable setup, Runnable clear) {
            super(name, format, mode, size, crumbling, sort, setup, clear);
        }
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class HologramShaderRegistration {
        private HologramShaderRegistration() {}

        @SubscribeEvent
        public static void registerHologramShader(RegisterShadersEvent event) throws IOException {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), Noirm.id("rendertype_noirm_hologram"),
                    DefaultVertexFormat.NEW_ENTITY), loaded -> shader = loaded);
        }
    }
}
