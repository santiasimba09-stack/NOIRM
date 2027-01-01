package com.noirm.client.ink;

import com.mojang.blaze3d.pipeline.RenderTarget;
import com.mojang.blaze3d.pipeline.TextureTarget;
import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.ShaderInstance;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * The light round drawn jutsu and the air that trembles over fire: the shining bodies are drawn once more into a small picture (a third of
 * the screen's size, hidden behind the world by its depth), that is spread out twice and laid over the world. {@code shaders/core/noirm_shine}.
 * Works on whatever picture is being drawn into, so a shader pack's too (then after the pack is done).
 */
final class InkShine {
    private static final int SMALLER = 3;
    static ShaderInstance shader;
    private static TextureTarget small, other, copy;

    private InkShine() {}

    /** {@code bodies} draws the shining bodies into the small picture; it gets the world's depth picture. */
    static void draw(Minecraft mc, float much, float grey, float time, java.util.function.IntConsumer bodies) {
        RenderTarget main = InkPass.canvas(mc);
        if (shader == null || much <= 0 && grey <= 0 || main.getDepthTextureId() < 0) {
            return;
        }
        int into = GL11.glGetInteger(GL30.GL_DRAW_FRAMEBUFFER_BINDING);
        int w = Math.max(1, main.width / SMALLER), h = Math.max(1, main.height / SMALLER);
        small = sized(small, w, h, true);
        other = sized(other, w, h, false);
        copy = sized(copy, main.width, main.height, false);
        small.setClearColor(0, 0, 0, 0);
        small.clear(Minecraft.ON_OSX);
        small.bindWrite(true);
        bodies.accept(main.getDepthTextureId());

        RenderSystem.disableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        shader.safeGetUniform("Way").set(0);
        for (int i = 0; i < 3; i++) {
            float wide = i == 0 ? 1 : i == 1 ? 2.2f : 4.2f;
            spread(small, other, wide / w, 0);
            spread(other, small, 0, wide / h);
        }
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, into);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, copy.frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, main.width, main.height, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_NEAREST);
        GlStateManager._glBindFramebuffer(GL30.GL_FRAMEBUFFER, into);
        GlStateManager._viewport(0, 0, main.width, main.height);
        shader.safeGetUniform("Way").set(1);
        shader.safeGetUniform("Step").set(1f / main.width, 1f / main.height);
        shader.safeGetUniform("Time").set(time);
        shader.safeGetUniform("Much").set(much);
        shader.safeGetUniform("Grey").set(grey);
        RenderSystem.setShaderTexture(0, small.getColorTextureId());
        RenderSystem.setShaderTexture(1, copy.getColorTextureId());
        RenderSystem.colorMask(true, true, true, false);
        page();
        RenderSystem.colorMask(true, true, true, true);
        RenderSystem.enableDepthTest();
        RenderSystem.depthMask(true);
        RenderSystem.enableCull();
    }

    private static void spread(TextureTarget from, TextureTarget to, float x, float y) {
        to.bindWrite(true);
        shader.safeGetUniform("Step").set(x, y);
        RenderSystem.setShaderTexture(0, from.getColorTextureId());
        RenderSystem.setShaderTexture(1, from.getColorTextureId());
        page();
    }

    private static void page() {
        RenderSystem.setShader(() -> shader);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION);
        b.vertex(-1, -1, 0).endVertex();
        b.vertex(1, -1, 0).endVertex();
        b.vertex(1, 1, 0).endVertex();
        b.vertex(-1, 1, 0).endVertex();
        BufferUploader.drawWithShader(b.end());
    }

    private static TextureTarget sized(TextureTarget t, int w, int h, boolean depth) {
        if (t == null) {
            t = new TextureTarget(w, h, depth, Minecraft.ON_OSX);
            t.setFilterMode(GL11.GL_LINEAR);
        } else if (t.width != w || t.height != h) {
            t.resize(w, h, Minecraft.ON_OSX);
            t.setFilterMode(GL11.GL_LINEAR);
        }
        return t;
    }
}
