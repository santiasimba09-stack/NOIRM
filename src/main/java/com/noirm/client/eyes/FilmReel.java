package com.noirm.client.eyes;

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
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import org.joml.Matrix4f;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL30;

/**
 * The last two seconds of what was on the screen, kept as small pictures while somebody needs them (Izanagi, Izanami), so
 * they can be shown again, backwards. Holds nothing on the graphics card when nobody does.
 */
final class FilmReel {
    /** Pictures kept, and the time between two of them. */
    static final int FRAMES = 24;
    static final long EVERY = 85;
    private static final int WIDEST = 960;

    private static final RenderTarget[] REEL = new RenderTarget[FRAMES];
    /** How many were ever taken; the newest is {@code taken - 1}. */
    private static int taken;
    private static long lastAt;

    private FilmReel() {}

    /** Takes a picture of what is drawn so far, if it is time for one. */
    static void shoot() {
        long now = System.currentTimeMillis();
        if (now - lastAt < EVERY) {
            return;
        }
        lastAt = now;
        RenderTarget main = Minecraft.getInstance().getMainRenderTarget();
        int w = Math.min(WIDEST, main.width), h = Math.max(1, Math.round(main.height * (w / (float) main.width))), slot = taken % FRAMES;
        if (REEL[slot] == null || REEL[slot].width != w || REEL[slot].height != h) {
            if (REEL[slot] != null) {
                REEL[slot].destroyBuffers();
            }
            REEL[slot] = new TextureTarget(w, h, false, Minecraft.ON_OSX);
            REEL[slot].setFilterMode(GL11.GL_LINEAR);
        }
        GlStateManager._glBindFramebuffer(GL30.GL_READ_FRAMEBUFFER, main.frameBufferId);
        GlStateManager._glBindFramebuffer(GL30.GL_DRAW_FRAMEBUFFER, REEL[slot].frameBufferId);
        GlStateManager._glBlitFrameBuffer(0, 0, main.width, main.height, 0, 0, w, h, GL11.GL_COLOR_BUFFER_BIT, GL11.GL_LINEAR);
        main.bindWrite(true);
        taken++;
    }

    static int kept() {
        return Math.min(taken, FRAMES);
    }

    /** Draws the picture {@code ago} pictures back (0 = the newest) over the whole screen, in strips pushed sideways by {@code tear} of its width. */
    static void show(Matrix4f m, int width, int height, float ago, float tear, float time, float alpha) {
        if (kept() == 0) {
            return;
        }
        int back = Mth.clamp((int) ago, 0, kept() - 1);
        RenderTarget frame = REEL[Math.floorMod(taken - 1 - back, FRAMES)];
        if (frame == null) {
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionTexColorShader);
        RenderSystem.setShaderTexture(0, frame.getColorTextureId());
        RenderSystem.setShaderColor(1f, 1f, 1f, 1f);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR);
        int strips = tear > 0 ? 36 : 1, a = (int) (255 * Mth.clamp(alpha, 0f, 1f));
        for (int i = 0; i < strips; i++) {
            float y0 = height * i / (float) strips, y1 = height * (i + 1) / (float) strips;
            float n = Mth.sin(i * 12.9f + (int) (time * 24) * 7.7f) * Mth.sin(i * 0.7f + time * 9f);
            float push = tear * n * (Math.abs(n) > 0.55f ? 1f : 0.15f);
            float v0 = 1f - i / (float) strips, v1 = 1f - (i + 1) / (float) strips;
            b.vertex(m, 0, y1, 0).uv(push, v1).color(255, 255, 255, a).endVertex();
            b.vertex(m, width, y1, 0).uv(1 + push, v1).color(255, 255, 255, a).endVertex();
            b.vertex(m, width, y0, 0).uv(1 + push, v0).color(255, 255, 255, a).endVertex();
            b.vertex(m, 0, y0, 0).uv(push, v0).color(255, 255, 255, a).endVertex();
        }
        BufferUploader.drawWithShader(b.end());
        RenderSystem.enableDepthTest();
    }

    /** Turns the colours of everything drawn so far over ({@code amount} 0-1: dark to light, red to blue-green). */
    static void negative(Matrix4f m, int width, int height, float amount) {
        if (amount <= 0) {
            return;
        }
        RenderSystem.enableBlend();
        RenderSystem.disableDepthTest();
        RenderSystem.blendFunc(GlStateManager.SourceFactor.ONE_MINUS_DST_COLOR, GlStateManager.DestFactor.ONE_MINUS_SRC_COLOR);
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        BufferBuilder b = Tesselator.getInstance().getBuilder();
        b.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        int c = (int) (255 * Mth.clamp(amount, 0f, 1f));
        b.vertex(m, 0, height, 0).color(c, c, c, 255).endVertex();
        b.vertex(m, width, height, 0).color(c, c, c, 255).endVertex();
        b.vertex(m, width, 0, 0).color(c, c, c, 255).endVertex();
        b.vertex(m, 0, 0, 0).color(c, c, c, 255).endVertex();
        BufferUploader.drawWithShader(b.end());
        RenderSystem.defaultBlendFunc();
        RenderSystem.enableDepthTest();
    }

    /** Forgets the film and frees the graphics card. */
    static void burn() {
        for (int i = 0; i < FRAMES; i++) {
            if (REEL[i] != null) {
                REEL[i].destroyBuffers();
                REEL[i] = null;
            }
        }
        taken = 0;
    }
}
