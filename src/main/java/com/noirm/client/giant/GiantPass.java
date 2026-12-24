package com.noirm.client.giant;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.noirm.Noirm;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import net.minecraft.util.Mth;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterShadersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/**
 * Draws giants the way a manga page would: first into a picture of their own (behind whatever of the world stands before
 * them), then that picture over the world with ink where one part passes before another and flames climbing off its edges
 * (shaders {@code noirm_giant} and {@code noirm_giant_over}).
 */
public final class GiantPass {
    /** One giant, or one thing it threw: pieces with their places, and how they look now. Places are from the camera. */
    public static final class Figure {
        final List<VertexBuffer> parts = new ArrayList<>();
        final List<Matrix4f> places = new ArrayList<>();
        final List<Float> grown = new ArrayList<>();
        public int color;
        /** How big the model is drawn, 0–1 how far it has come apart, 0–1 how cracked it is, how solid. */
        public float size = 1f, fall, cracks, solid = 1f;
        /** What drags its cloth, in blocks. */
        public final Vector3f wind = new Vector3f();
        /** The middle of whoever stands in it, the way up, and how wide a window they get (0: none). */
        public final Vector3f user = new Vector3f(), up = new Vector3f(0, 1, 0);
        public float window;
        public final Vector3f feet = new Vector3f();
        /** How far it reaches to its sides and up, flames and all, in blocks: nothing is drawn outside that. */
        public float wide = 4f, tall = 6f;
        /** How far its flames climb (0: none) and how strong its ink is. */
        public float flames = 1f, ink = 1f;
        /** Not chakra but dead wood and iron ({@code noirm_husk}): how light the day is on it (0-1), and whether it is only its breath. */
        public boolean wood;
        public float day = 1f, breath;

        public void add(VertexBuffer part, Matrix4f place, float grow) {
            parts.add(part);
            places.add(place);
            grown.add(grow);
        }
    }

    static ShaderInstance body, over, wood;
    private static TextureTarget picture;

    private GiantPass() {}

    public static boolean ready() {
        return body != null && over != null && wood != null;
    }

    /** Draws {@code figures}, all of one colour, as one picture. {@code seconds}: the time their flames run on. */
    public static void draw(List<Figure> figures, Matrix4f proj, float seconds) {
        if (figures.isEmpty() || !ready()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        RenderTarget main = mc.getMainRenderTarget();
        if (picture == null || picture.width != main.width || picture.height != main.height || picture.isStencilEnabled() != main.isStencilEnabled()) {
            if (picture != null) {
                picture.destroyBuffers();
            }
            picture = new TextureTarget(main.width, main.height, true, Minecraft.ON_OSX);
            if (main.isStencilEnabled()) {
                picture.enableStencil(); // the depth can only be copied between pictures of one kind
            }
            picture.setClearColor(0, 0, 0, 0);
        }
        picture.clear(Minecraft.ON_OSX);
        picture.copyDepthFrom(main);
        picture.bindWrite(true);
        RenderSystem.enableDepthTest();
        RenderSystem.depthFunc(515);
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        RenderSystem.enableCull();
        for (Figure f : figures) {
            body(f, proj, seconds);
        }
        VertexBuffer.unbind();
        main.bindWrite(true);
        over(figures, proj, seconds);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableBlend();
    }

    private static void body(Figure f, Matrix4f proj, float seconds) {
        ShaderInstance s = f.wood ? wood : body;
        s.PROJECTION_MATRIX.set(proj);
        s.MODEL_VIEW_MATRIX.set(new Matrix4f());
        tint(s, f.color);
        s.safeGetUniform("Time").set(seconds);
        s.safeGetUniform("Fall").set(f.fall);
        s.safeGetUniform("Day").set(f.day);
        s.safeGetUniform("Breath").set(f.breath);
        s.safeGetUniform("Cracks").set(f.cracks);
        s.safeGetUniform("Solid").set(f.solid);
        s.safeGetUniform("Wind").set(f.wind.x, f.wind.y, f.wind.z);
        s.safeGetUniform("User").set(f.user.x, f.user.y, f.user.z);
        s.safeGetUniform("UserUp").set(f.up.x, f.up.y, f.up.z);
        s.safeGetUniform("Window").set(f.window);
        s.safeGetUniform("FogStart").set(RenderSystem.getShaderFogStart());
        s.safeGetUniform("FogEnd").set(RenderSystem.getShaderFogEnd());
        float[] fog = RenderSystem.getShaderFogColor();
        s.safeGetUniform("FogColor").set(fog[0], fog[1], fog[2], fog[3]);
        com.mojang.blaze3d.shaders.Uniform grow = s.getUniform("Grow");
        float last = -1;
        s.apply();
        for (int i = 0; i < f.parts.size(); i++) {
            float g = f.grown.get(i);
            if (g != last && grow != null) {
                grow.set(g);
                grow.upload();
                last = g;
            }
            s.MODEL_VIEW_MATRIX.set(f.places.get(i));
            s.MODEL_VIEW_MATRIX.upload();
            f.parts.get(i).bind();
            f.parts.get(i).draw();
        }
        s.clear();
    }

    private static void over(List<Figure> figures, Matrix4f proj, float seconds) {
        Figure first = figures.get(0);
        for (Figure f : figures) { // the nearest sets how big ink and flames are
            if (f.feet.lengthSquared() / (f.size * f.size) < first.feet.lengthSquared() / (first.size * first.size)) {
                first = f;
            }
        }
        float w = picture.width, h = picture.height;
        float dist = Math.max(1.5f, first.feet.length());
        float block = proj.m11() * h * 0.5f / dist;
        Vector4f at = proj.transform(new Vector4f(first.feet, 1f));
        float ax = at.w > 0.05f ? at.x / at.w * 0.5f + 0.5f : 0.5f, ay = at.w > 0.05f ? at.y / at.w * 0.5f + 0.5f : -0.5f;
        ShaderInstance s = over;
        tint(s, first.color);
        s.safeGetUniform("Time").set(seconds);
        s.safeGetUniform("DepthK").set(proj.m32(), proj.m22());
        s.safeGetUniform("Pixel").set(1f / w, 1f / h);
        s.safeGetUniform("Anchor").set(Mth.clamp(ax, -4f, 5f), Mth.clamp(ay, -4f, 5f));
        s.safeGetUniform("Block").set(block);
        float ux = first.up.x, uy = first.up.y, seen = (float) Math.sqrt(ux * ux + uy * uy); // seen from above, up is short
        float stretch = seen < 1e-3f ? 0f : Math.max(seen, 0.35f) / seen;
        s.safeGetUniform("Lift").set(ux * stretch, seen < 1e-3f ? 0.35f : uy * stretch);
        s.safeGetUniform("Flames").set(first.flames);
        s.safeGetUniform("Ink").set(first.ink);
        s.safeGetUniform("Size").set(first.size);
        s.safeGetUniform("User").set(first.user.x, first.user.y, first.user.z);
        s.safeGetUniform("UserUp").set(first.up.x, first.up.y, first.up.z);
        s.safeGetUniform("Window").set(first.window);
        s.safeGetUniform("Lens").set(1f / proj.m00(), 1f / proj.m11());
        s.setSampler("Giant", picture.getColorTextureId());
        s.setSampler("GiantDepth", picture.getDepthTextureId());
        RenderSystem.enableDepthTest(); // it leaves its depth, or the clouds behind it would be drawn over it
        RenderSystem.depthFunc(519);
        RenderSystem.depthMask(first.solid > 0.75f);
        RenderSystem.disableCull();
        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(GlStateManager.SourceFactor.SRC_ALPHA, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA, GlStateManager.SourceFactor.ONE, GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.setShader(() -> over);
        float[] box = box(figures, proj);
        BufferBuilder out = Tesselator.getInstance().getBuilder();
        out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        out.vertex(box[0], box[1], 0).endVertex();
        out.vertex(box[2], box[1], 0).endVertex();
        out.vertex(box[2], box[3], 0).endVertex();
        out.vertex(box[0], box[3], 0).endVertex();
        BufferUploader.drawWithShader(out.end());
        RenderSystem.depthFunc(515);
    }

    /** The part of the screen they can cover: left, bottom, right, top, -1..1. */
    private static float[] box(List<Figure> figures, Matrix4f proj) {
        float[] box = {1, 1, -1, -1};
        for (Figure f : figures) {
            for (int up = 0; up <= 1; up++) {
                for (int corner = 0; corner < 4; corner++) { // round it, square to the camera
                    Vector4f p = new Vector4f(f.feet, 1f).add(f.up.x * (up * f.tall - 1), f.up.y * (up * f.tall - 1), f.up.z * (up * f.tall - 1), 0)
                            .add((corner & 1) == 0 ? -f.wide : f.wide, 0, (corner & 2) == 0 ? -f.wide : f.wide, 0);
                    proj.transform(p);
                    if (p.w < 0.2f) {
                        return new float[] {-1, -1, 1, 1}; // it goes past the camera
                    }
                    box[0] = Math.min(box[0], p.x / p.w);
                    box[1] = Math.min(box[1], p.y / p.w);
                    box[2] = Math.max(box[2], p.x / p.w);
                    box[3] = Math.max(box[3], p.y / p.w);
                }
            }
        }
        for (int i = 0; i < 4; i++) {
            box[i] = Mth.clamp(box[i], -1f, 1f);
        }
        return box;
    }

    private static void tint(ShaderInstance s, int color) {
        s.safeGetUniform("Tint").set((color >> 16 & 0xFF) / 255f, (color >> 8 & 0xFF) / 255f, (color & 0xFF) / 255f);
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class GiantShaderRegistration {
        private GiantShaderRegistration() {}

        @SubscribeEvent
        public static void registerGiantShaders(RegisterShadersEvent event) throws IOException {
            event.registerShader(new ShaderInstance(event.getResourceProvider(), Noirm.id("noirm_giant"), DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL), loaded -> body = loaded);
            event.registerShader(new ShaderInstance(event.getResourceProvider(), Noirm.id("noirm_husk"), DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL), loaded -> wood = loaded);
            event.registerShader(new ShaderInstance(event.getResourceProvider(), Noirm.id("noirm_giant_over"), DefaultVertexFormat.POSITION), loaded -> over = loaded);
        }
    }
}
