package com.noirm.client.eyes;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.noirm.Noirm;
import com.noirm.client.ByakuganVision;
import com.noirm.client.ClientPowers;
import com.noirm.client.vfx.Chakra;
import com.noirm.client.vfx.VfxDefs;
import com.noirm.dojutsu.Byakugan;
import com.noirm.dojutsu.SightReport;
import com.noirm.dojutsu.XRayScanner;
import com.noirm.vfx.VfxSettings;
import com.noirm.vfx.fx.Tones;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.client.renderer.RenderStateShard;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.EntityRenderersEvent;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;
import org.joml.Matrix4f;
import org.joml.Vector3f;

import java.util.Map;
import java.util.OptionalDouble;

/**
 * What the world looks like through an open Byakugan ({@link WhiteSight}; docs/WAVE_BOTH_EYES.md): everyone keeps their body and
 * their chakra shines through it, and through any wall; whoever is hidden shows as a faint shape round it. A tailed beast's
 * chakra has the beast's colour, what a closed point feeds is black and broken, poison runs green. Focused, the world goes dark
 * ({@code white_sight.fsh}), walls are left as outlines and the rooms behind them show ({@link WallLines}).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class WhiteSightView {
    /** Lines are drawn for at most this many bodies within this far; the rest are lights. */
    static final int MOST_LINES = 24, MOST_LIGHTS = 96;
    static final double LINES_RANGE = 56, LINES_RANGE_FOCUSED = 80;
    /** Seconds of the dark spreading from the eye. */
    private static final float SPREADS = 0.55f;

    private static final Tones PALE = new Tones(0xFFFFFF, 0xA9DBFF, 0x2F6FD0), SICK = new Tones(0xE6FFB0, 0x7BC23A, 0x2C5A12), WARM = new Tones(0xFFE9DC, 0xFF9C78, 0xB23A24);
    private static final int GOLD = 0xFFD27A, GREEN = 0x7DFFA0;

    private static final XRayScanner XRAY = new XRayScanner();
    private static final WallLines WALLS = new WallLines();
    private static final MultiBufferSource.BufferSource SHAPES = MultiBufferSource.immediateWithBuffers(Map.of(Types.HIDDEN, new BufferBuilder(1 << 16),
            Types.BOXES, new BufferBuilder(1 << 12)), new BufferBuilder(256));

    private static PostChain chain;
    private static PostPass pass;
    private static boolean failed;
    private static int width, height;

    private WhiteSightView() {}

    @SubscribeEvent
    public static void scan(TickEvent.ClientTickEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (event.phase != TickEvent.Phase.END) {
            return;
        }
        if (mc.level == null || mc.player == null || !ClientPowers.localByakuganActive()) {
            if (XRAY.scanning() || !XRAY.finds().isEmpty()) {
                XRAY.reset();
            }
            WALLS.reset();
            return;
        }
        net.minecraft.core.BlockPos eye = net.minecraft.core.BlockPos.containing(WhiteSight.eye());
        XRAY.step(mc.level, eye, Byakugan.xrayRange(WhiteSight.control()), mc.level.getGameTime());
        if (WhiteSight.dark(1f) > 0f) {
            WALLS.step(mc.level, eye, mc.level.getGameTime());
        }
    }

    // ---------------------------------------------------------------- the world

    /** After the clouds, before the Hyūga's own lights ({@link HyugaView}), which stay bright. */
    @SubscribeEvent(priority = EventPriority.HIGH)
    public static void sight(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_WEATHER) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        float partial = event.getPartialTick(), dark = WhiteSight.dark(partial);
        boolean open = ClientPowers.localByakuganActive();
        if (mc.level == null || mc.player == null || !open && dark <= 0f) {
            return;
        }
        PoseStack view = RenderSystem.getModelViewStack();
        view.pushPose();
        view.setIdentity();
        RenderSystem.applyModelViewMatrix();
        Vec3 eye = event.getCamera().getPosition();
        if (dark > 0f && VfxSettings.darkView() > 0) {
            darken(mc, event.getProjectionMatrix(), dark, partial);
            WALLS.draw(event.getPoseStack(), event.getProjectionMatrix(), eye, dark * 0.5f * (0.4f + 0.006f * VfxSettings.darkView()));
        }
        if (open) {
            boxes(event.getPoseStack().last().pose(), eye);
            bodies(mc, event.getPoseStack(), event.getCamera(), partial, dark);
        }
        view.popPose();
        RenderSystem.applyModelViewMatrix();
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(Minecraft.useShaderTransparency());
    }

    private static void bodies(Minecraft mc, PoseStack stack, Camera camera, float partial, float dark) {
        Vec3 eye = camera.getPosition();
        double linesRange = Mth.lerp(dark, LINES_RANGE, LINES_RANGE_FOCUSED);
        VertexConsumer over = Chakra.WORLD.getBuffer(Chakra.SEEN), light = Chakra.WORLD.getBuffer(Chakra.SEEN_GLOW);
        float time = (mc.level.getGameTime() % 24000 + partial) / 20f;
        int lines = 0, lights = 0;
        Vector3f at = new Vector3f();
        for (LivingEntity entity : WhiteSight.targets()) {
            if (entity.isRemoved() || !entity.isAlive() || entity.level() != mc.level) {
                continue;
            }
            if (entity == mc.player && !WhiteSight.away() || entity == mc.getCameraEntity()) {
                continue;
            }
            Vec3 off = entity.getPosition(partial).subtract(eye);
            double distance = off.length();
            SightReport.Body body = WhiteSight.body(entity.getId());
            // a body right against the eye would fill the view with light
            float near = (float) Mth.clamp((distance - 0.6) / 1.4, 0.25, 1);
            if (entity == mc.player) { // your own, left behind: not while the view is still stepping out of it
                near = (float) Mth.clamp((distance - 2.2) / 2.5, 0, 1);
                if (near <= 0.02f) {
                    continue;
                }
            }
            at.set((float) off.x, (float) (off.y + entity.getBbHeight() * 0.62), (float) off.z);
            stack.last().pose().transformPosition(at);
            double big = Math.max(entity.getBbHeight(), entity.getBbWidth());
            if (at.z > big + 1) { // behind the camera
                continue;
            }
            if (lines < MOST_LINES && distance <= linesRange + big * 6) {
                lines++;
                lines(mc, stack, entity, body, off, distance, partial, time, near, dark, over, light);
                if (body != null && body.casting() != null && distance < 48) {
                    name(mc, stack, camera, entity, off, body);
                }
            } else if (lights++ < MOST_LIGHTS) {
                int row = Chakra.row(tones(entity, body));
                float size = (float) Math.max(big * 0.7, distance * 0.012);
                ChakraLines.dot(light, at, size * 1.6f, row, Chakra.HALO, 0.55f + 0.3f * dark, entity.getId() & 255);
                ChakraLines.dot(light, at, size * 0.5f, row, Chakra.HALO, 0.9f, entity.getId() & 255);
            }
        }
        // the faint shapes first, their chakra on top
        SHAPES.endBatch(Types.HIDDEN);
        Chakra.flushSeen(Chakra.WORLD);
        mc.renderBuffers().bufferSource().endBatch();
    }

    /** Your own arms, drawn after everything else: as dark as the rest ({@code mixin/GameRendererMixin}). */
    public static void arms(boolean before) {
        float dark = before ? WhiteSight.dark(Minecraft.getInstance().getFrameTime()) * VfxSettings.darkView() / 100f : 0f;
        RenderSystem.setShaderColor(1f - 0.78f * dark, 1f - 0.68f * dark, 1f - 0.45f * dark, 1f);
    }

    /** The colour of a body's chakra: a beast's is its own, and that of whoever lets it out. */
    static Tones tones(LivingEntity entity, SightReport.Body body) {
        return body != null && body.tails() > 0 && body.is(SightReport.CLOAKED) ? VfxDefs.cloak(body.tails()).tones(1, false) : PALE;
    }

    private static void lines(Minecraft mc, PoseStack stack, LivingEntity entity, SightReport.Body body, Vec3 off, double distance, float partial, float time, float near,
                              float dark, VertexConsumer over, VertexConsumer light) {
        boolean casting = body != null && body.casting() != null;
        float power = casting ? 1f : body == null || body.chakra() < 0 ? 0.15f : 0.15f + 0.55f * body.chakra();
        float faint = body != null && body.is(SightReport.CLONE) ? 0.6f : 1f; // half of somebody's chakra
        int belly = body != null && body.tails() > 0 ? Chakra.row(VfxDefs.cloak(body.tails()).tones(1, false)) : -1;
        int sick = body != null && (body.is(SightReport.POISON) || body.is(SightReport.ILL)) ? Chakra.row(SICK) : -1;
        double size = Math.max(1, entity.getBbHeight() / 2.5);
        ChakraLines.Look look = new ChakraLines.Look(over, light, Chakra.row(tones(entity, body)), ClientPowers.points(entity.getId()), power,
                near * faint * (0.72f + 0.28f * dark), distance < 9 * size ? 2 : distance < 26 * size ? 1 : 0, time * (body != null && body.is(SightReport.GENJUTSU) ? 2.2f : 1f),
                entity.getId() & 1023, 0f, belly, sick, casting);
        int hidden = entity instanceof Enemy ? 0xFF8A6C : 0x86B4FF;
        // compared with what's in front as if it stood a body's depth nearer, so it never counts as hidden behind its own clothes
        float pull = (float) Math.max(0.4, 1 - (0.5 + entity.getBbWidth()) / Math.max(1, distance));
        Sight sight = new Sight(look, new Pulled(SHAPES.getBuffer(Types.HIDDEN), pull), hidden, Math.round((38 + 46 * dark) * near));
        EntityRenderer<? super LivingEntity> renderer = mc.getEntityRenderDispatcher().getRenderer(entity);
        stack.pushPose();
        stack.translate(off.x, off.y, off.z);
        Vec3 offset = renderer.getRenderOffset(entity, partial);
        stack.translate(offset.x, offset.y, offset.z);
        try {
            renderer.render(entity, Mth.lerp(partial, entity.yRotO, entity.getYRot()), partial, stack, sight, LightTexture.FULL_BRIGHT);
        } catch (RuntimeException ignored) {
            // a renderer from another mod that can't draw this way just isn't shown
        }
        stack.popPose();
        if (!sight.told) {
            CUBES.draw(look);
        }
    }

    /** What the hands are shaping, over the head. */
    private static void name(Minecraft mc, PoseStack stack, Camera camera, LivingEntity entity, Vec3 off, SightReport.Body body) {
        Component text = com.noirm.dojutsu.Sharingan.jutsuName(body.casting());
        Font font = mc.font;
        stack.pushPose();
        stack.translate(off.x, off.y + entity.getBbHeight() + 0.75, off.z);
        stack.mulPose(camera.rotation());
        float s = 0.022f * (float) Mth.clamp(off.length() / 9, 1, 3);
        stack.scale(-s, -s, s);
        font.drawInBatch(text, -font.width(text) / 2f, 0, 0xFFCFE8FF, false, stack.last().pose(), mc.renderBuffers().bufferSource(), Font.DisplayMode.SEE_THROUGH, 0x50060A14,
                LightTexture.FULL_BRIGHT);
        stack.popPose();
    }

    private static final CubeLines CUBES = new CubeLines();

    /** Draws a body as its hidden shape and lets its layer add the lines; the boxes are kept for bodies that have no such layer. */
    private static final class Sight implements MultiBufferSource, HyugaLayer.LinesOnly {
        private final ChakraLines.Look look;
        private final VertexConsumer shape, both;
        private RenderType first;
        boolean told;

        Sight(ChakraLines.Look look, VertexConsumer hidden, int rgb, int alpha) {
            this.look = look;
            this.shape = ByakuganVision.tinted(hidden, alpha << 24 | rgb);
            this.both = new Twice(shape, CUBES.clear());
        }

        @Override
        public ChakraLines.Look look() {
            told = true;
            return look;
        }

        @Override
        public VertexConsumer getBuffer(RenderType type) {
            if (type.outline().isEmpty() || type.mode() != VertexFormat.Mode.QUADS) {
                return ByakuganVision.nothing();
            }
            if (first == null) {
                first = type;
            }
            return type == first ? both : shape;
        }
    }

    /** Every vertex nearer to the eye along its own line of sight: the picture stays, only the depth changes. */
    private static final class Pulled extends net.minecraftforge.client.model.pipeline.VertexConsumerWrapper {
        private final float by;

        Pulled(VertexConsumer into, float by) {
            super(into);
            this.by = by;
        }

        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            return super.vertex(x * by, y * by, z * by);
        }
    }

    /** One stream of vertices into two. */
    private record Twice(VertexConsumer a, VertexConsumer b) implements VertexConsumer {
        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            a.vertex(x, y, z);
            b.vertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer color(int r, int g, int bl, int al) {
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
            a.endVertex();
            b.endVertex();
        }

        @Override
        public void defaultColor(int r, int g, int bl, int al) {}

        @Override
        public void unsetDefaultColor() {}
    }

    /** Ores and chests close by, as thin boxes. */
    private static void boxes(Matrix4f pose, Vec3 eye) {
        if (XRAY.finds().isEmpty()) {
            return;
        }
        VertexConsumer out = SHAPES.getBuffer(Types.BOXES);
        for (XRayScanner.Find find : XRAY.finds()) {
            float x = (float) (find.x() - eye.x), y = (float) (find.y() - eye.y), z = (float) (find.z() - eye.z);
            float in = find.container() ? 0.06f : 0.12f, a = in, b = 1 - in;
            int rgb = find.container() ? GREEN : GOLD;
            for (int i = 0; i < 4; i++) {
                float u = (i & 1) == 0 ? a : b, v = (i & 2) == 0 ? a : b;
                segment(out, pose, x + a, y + u, z + v, x + b, y + u, z + v, rgb, 1, 0, 0);
                segment(out, pose, x + u, y + a, z + v, x + u, y + b, z + v, rgb, 0, 1, 0);
                segment(out, pose, x + u, y + v, z + a, x + u, y + v, z + b, rgb, 0, 0, 1);
            }
        }
        RenderSystem.disableDepthTest();
        RenderSystem.lineWidth(Math.max(1.5f, Minecraft.getInstance().getWindow().getHeight() / 540f));
        SHAPES.endBatch(Types.BOXES);
    }

    private static void segment(VertexConsumer out, Matrix4f pose, float x0, float y0, float z0, float x1, float y1, float z1, int rgb, int nx, int ny, int nz) {
        Vector3f n = pose.transformDirection(new Vector3f(nx, ny, nz));
        out.vertex(pose, x0, y0, z0).color(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, 150).normal(n.x, n.y, n.z).endVertex();
        out.vertex(pose, x1, y1, z1).color(rgb >> 16 & 255, rgb >> 8 & 255, rgb & 255, 150).normal(n.x, n.y, n.z).endVertex();
    }

    // ---------------------------------------------------------------- the dark

    private static void darken(Minecraft mc, Matrix4f projection, float dark, float partial) {
        RenderTarget main = mc.getMainRenderTarget();
        if (failed || !ensure(mc, main)) {
            return;
        }
        var effect = pass.getEffect();
        float t = Mth.clamp(dark / SPREADS, 0f, 1f);
        effect.safeGetUniform("Strength").set(Math.min(1f, dark * 3f) * VfxSettings.darkView() / 100f);
        effect.safeGetUniform("Reach").set(dark >= 0.99f ? 2000f : 3f + 240f * t * t * t);
        effect.safeGetUniform("Clock").set((System.currentTimeMillis() % 1000000L) / 1000f);
        effect.safeGetUniform("Depth").set(projection.m22(), projection.m32());
        effect.safeGetUniform("Away").set(WhiteSight.away() ? 1f : 0f);
        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.resetTextureMatrix();
        chain.process(partial);
        main.bindWrite(true);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(org.lwjgl.opengl.GL11.GL_LEQUAL);
        RenderSystem.activeTexture(org.lwjgl.opengl.GL13.GL_TEXTURE0);
    }

    private static boolean ensure(Minecraft mc, RenderTarget main) {
        if (chain == null) {
            try {
                chain = new PostChain(mc.getTextureManager(), mc.getResourceManager(), main, Noirm.id("shaders/post/white_sight.json"));
                RenderTarget swap = chain.getTempTarget("swap");
                pass = chain.addPass("noirm:white_sight", main, swap);
                pass.addAuxAsset("DepthSampler", main::getDepthTextureId, main.width, main.height);
                chain.addPass("blit", swap, main);
                width = -1;
            } catch (Exception e) {
                Noirm.LOGGER.warn("NOIRM Byakugan shader didn't load, playing without the dark view: {}", e.toString());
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

    /** (the shard constants are only open to a subclass) */
    private static final class Types extends RenderType {
        /** A flat colour, only where something stands in front. */
        static final RenderType HIDDEN = create("noirm_white_sight_hidden", DefaultVertexFormat.POSITION_COLOR, VertexFormat.Mode.QUADS, 4096, false, false,
                CompositeState.builder().setShaderState(POSITION_COLOR_SHADER).setTransparencyState(TRANSLUCENT_TRANSPARENCY)
                        .setDepthTestState(new DepthTestStateShard(">", 516)).setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE).createCompositeState(false));
        static final RenderType BOXES = create("noirm_white_sight_boxes", DefaultVertexFormat.POSITION_COLOR_NORMAL, VertexFormat.Mode.LINES, 4096, false, false,
                CompositeState.builder().setShaderState(RENDERTYPE_LINES_SHADER).setLineState(new RenderStateShard.LineStateShard(OptionalDouble.empty()))
                        .setTransparencyState(TRANSLUCENT_TRANSPARENCY).setDepthTestState(NO_DEPTH_TEST).setCullState(NO_CULL).setWriteMaskState(COLOR_WRITE)
                        .createCompositeState(false));

        private Types(String name, VertexFormat format, VertexFormat.Mode mode, int size, boolean crumbling, boolean sort, Runnable setup, Runnable clear) {
            super(name, format, mode, size, crumbling, sort, setup, clear);
        }
    }

    // ---------------------------------------------------------------- everyone shaped like a person has lines

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class WhiteSightLayers {
        private WhiteSightLayers() {}

        @SubscribeEvent(priority = EventPriority.LOWEST)
        public static void addLines(EntityRenderersEvent.AddLayers event) {
            for (EntityType<?> type : ForgeRegistries.ENTITY_TYPES) {
                try {
                    @SuppressWarnings("unchecked")
                    var renderer = event.getRenderer((EntityType<LivingEntity>) type);
                    add(renderer);
                } catch (RuntimeException ignored) {
                    // no living renderer: nothing to add to
                }
            }
        }

        @SuppressWarnings({"unchecked", "rawtypes"})
        private static void add(Object renderer) {
            if (renderer instanceof LivingEntityRenderer living && living.getModel() instanceof HumanoidModel) {
                if (!HyugaLayer.on(living)) {
                    living.addLayer(new HyugaLayer(living));
                }
            }
        }
    }
}
