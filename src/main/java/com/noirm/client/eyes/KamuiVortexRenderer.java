package com.noirm.client.eyes;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;
import com.noirm.Noirm;
import com.noirm.dojutsu.kamui.KamuiVortex;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;
import org.joml.Matrix3f;
import org.joml.Matrix4f;

/**
 * The left eye's vortex: spiral layers facing the camera, each turning its own way and speed, growing with the
 * charge. A dark core that swallows the light, cool grey arms around it, and a thin dark rim that ripples where
 * space bends at the edge; a pale halo brightens once the barrier is big enough to take the target whole.
 * Snapping shut, it spins up and shrinks to a point. A flash (the right eye) is a quick, smaller swirl that opens
 * and closes round the user (in first person, {@link KamuiScreenSwirl} draws it round the screen's edges instead).
 * A veil (the right eye's user while intangible) is a faint, slow ripple round the body that never fills in.
 * Every layer sits a little in front of the target, toward the camera, so the body doesn't hide it.
 * Textures: {@code tools/kamuigen/gen_kamui.py}.
 */
public class KamuiVortexRenderer extends EntityRenderer<KamuiVortex> {
    private static final ResourceLocation ARMS = Noirm.id("textures/entity/kamui_vortex.png");
    private static final ResourceLocation CORE = Noirm.id("textures/entity/kamui_vortex_core.png");
    private static final ResourceLocation RING = Noirm.id("textures/entity/kamui_vortex_ring.png");

    public KamuiVortexRenderer(EntityRendererProvider.Context context) {
        super(context);
    }

    @Override
    public void render(KamuiVortex vortex, float yaw, float partialTick, PoseStack pose, MultiBufferSource buffers, int light) {
        float t = vortex.tickCount + partialTick;
        if (vortex.isVeil()) {
            veil(vortex, t, pose, buffers);
            super.render(vortex, yaw, partialTick, pose, buffers, light);
            return;
        }
        boolean flash = vortex.mode() == 3;
        float closing = vortex.closing(partialTick);
        float grow = flash ? 0.9f * vortex.flashWave(partialTick) : 0.25f + 0.85f * Mth.clamp(vortex.progress(), 0f, 1f);
        boolean ready = vortex.mode() == 1;
        float pulse = ready ? 1f + 0.06f * Mth.sin(t * 0.9f) : 1f;
        float size = vortex.size() * grow * pulse * (1f - closing * closing);
        if (size <= 0.01f) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        Entity target = vortex.level().getEntity(vortex.targetId());
        if (flash && target != null && target == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson()) {
            return; // on the camera it would fill the screen: KamuiScreenSwirl draws it round the edges instead
        }
        float spin = 1f + closing * 4f + (flash ? 2f : 0f);
        pose.pushPose();
        // In front of the target, not through its middle: drawn at its centre the body hides the near half.
        Vec3 toCamera = entityRenderDispatcher.camera.getPosition().subtract(vortex.getPosition(partialTick));
        double distance = toCamera.length();
        if (target != null && distance > 0.05) {
            double push = Math.min(target.getBbWidth() * 0.6 + 0.1, distance * 0.5);
            Vec3 step = toCamera.scale(push / distance);
            pose.translate(step.x, step.y, step.z);
        }
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        pose.mulPose(Axis.YP.rotationDegrees(180f));
        // The rim: a thin dark ripple just outside the arms, breathing slowly (space bending at the edge).
        float breathe = 1f + 0.04f * Mth.sin(t * 0.35f);
        // each layer a hair nearer the camera than the last, so the depth they write (VortexType) never fights
        layer(pose, buffers, RING, size * 1.5f * breathe, t * 1.5f, 0x30, 0x30, 0x3C, 0xD0);
        pose.translate(0, 0, LAYER_STEP);
        // The outer arms: cool grey, slow, turning clockwise.
        layer(pose, buffers, ARMS, size * 1.25f, -t * 4f * spin, 0xA8, 0xAC, 0xBC, 0xD8);
        pose.translate(0, 0, LAYER_STEP);
        // The middle arms: darker, faster, the other way.
        layer(pose, buffers, ARMS, size * 0.9f, t * 7f * spin + 40f, 0x40, 0x3A, 0x48, 0xFF);
        pose.translate(0, 0, LAYER_STEP);
        // The core: near black, turning fast; it eats the light.
        layer(pose, buffers, CORE, size * 0.6f, -t * 11f * spin, 0x08, 0x06, 0x10, 0xFF);
        if (ready) {
            // A pale halo when it's big enough: let go now and it takes them.
            pose.translate(0, 0, LAYER_STEP);
            layer(pose, buffers, ARMS, size * 1.4f, t * 2f, 0xE8, 0xE8, 0xFF, (int) (90 + 50 * Mth.sin(t * 0.6f)));
        }
        pose.popPose();
        super.render(vortex, yaw, partialTick, pose, buffers, light);
    }

    /**
     * Intangible: a faint rim and thin arms round the body, turning slowly and breathing, the outline of the body
     * half gone into the other side. Not drawn on your own camera in first person (the HUD shows the phase).
     */
    private void veil(KamuiVortex vortex, float t, PoseStack pose, MultiBufferSource buffers) {
        Minecraft mc = Minecraft.getInstance();
        Entity target = vortex.level().getEntity(vortex.targetId());
        if (target == null || target == mc.getCameraEntity() && mc.options.getCameraType().isFirstPerson()) {
            return;
        }
        float fadeIn = Mth.clamp(t / 10f, 0f, 1f); // after the flash, not on top of it
        float breathe = 1f + 0.06f * Mth.sin(t * 0.25f);
        float size = vortex.size() * 1.55f * breathe;
        pose.pushPose();
        pose.mulPose(entityRenderDispatcher.cameraOrientation());
        pose.mulPose(Axis.YP.rotationDegrees(180f));
        layer(pose, buffers, RING, size * 1.1f, t * 0.8f, 0x2C, 0x2A, 0x38, (int) (110 * fadeIn));
        pose.translate(0, 0, LAYER_STEP);
        layer(pose, buffers, ARMS, size, -t * 1.2f, 0x9A, 0x9E, 0xB4, (int) ((38 + 14 * Mth.sin(t * 0.4f)) * fadeIn));
        pose.popPose();
    }

    private static void layer(PoseStack pose, MultiBufferSource buffers, ResourceLocation texture, float size, float degrees,
                              int r, int g, int b, int a) {
        pose.pushPose();
        pose.mulPose(Axis.ZP.rotationDegrees(degrees));
        VertexConsumer v = buffers.getBuffer(VortexType.of(texture));
        Matrix4f m = pose.last().pose();
        Matrix3f n = pose.last().normal();
        float s = size * 0.5f;
        vertex(v, m, n, -s, -s, 0, 1, r, g, b, a);
        vertex(v, m, n, s, -s, 1, 1, r, g, b, a);
        vertex(v, m, n, s, s, 1, 0, r, g, b, a);
        vertex(v, m, n, -s, s, 0, 0, r, g, b, a);
        pose.popPose();
    }

    /** Blocks between two layers. */
    private static final float LAYER_STEP = 0.01f;

    /**
     * The emissive translucent type, but writing depth. The game draws its clouds after the entities, so a vortex that
     * leaves no depth behind has them painted straight over it: a strip of it went missing just above the horizon. The
     * shader drops nearly clear texels, so only the arms and the core block what comes after.
     */
    private static final class VortexType extends RenderType {
        private static final java.util.function.Function<ResourceLocation, RenderType> TYPES = net.minecraft.Util.memoize(texture ->
                create("noirm_kamui_vortex", com.mojang.blaze3d.vertex.DefaultVertexFormat.NEW_ENTITY,
                        com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, 256, false, true,
                        CompositeState.builder()
                                .setShaderState(RENDERTYPE_ENTITY_TRANSLUCENT_EMISSIVE_SHADER)
                                .setTextureState(new TextureStateShard(texture, false, false))
                                .setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                                .setCullState(NO_CULL)
                                .setWriteMaskState(COLOR_DEPTH_WRITE)
                                .setOverlayState(OVERLAY)
                                .createCompositeState(false)));

        static RenderType of(ResourceLocation texture) {
            return TYPES.apply(texture);
        }

        private VortexType(String name, com.mojang.blaze3d.vertex.VertexFormat format, com.mojang.blaze3d.vertex.VertexFormat.Mode mode,
                           int size, boolean crumbling, boolean sort, Runnable setup, Runnable clear) {
            super(name, format, mode, size, crumbling, sort, setup, clear);
        }
    }

    private static void vertex(VertexConsumer v, Matrix4f m, Matrix3f n, float x, float y, float u, float vv, int r, int g, int b, int a) {
        v.vertex(m, x, y, 0).color(r, g, b, a).uv(u, vv).overlayCoords(OverlayTexture.NO_OVERLAY).uv2(0xF000F0)
                .normal(n, 0, 0, 1).endVertex();
    }

    @Override
    public ResourceLocation getTextureLocation(KamuiVortex vortex) {
        return ARMS;
    }
}
