package com.senrigan.client.map;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.systems.RenderSystem;
import com.noirm.client.run.NoirmWorldScreen;
import com.noirm.client.run.WorldTableSkin;
import com.senrigan.Senrigan;
import com.senrigan.world.AtlasMap;
import com.senrigan.world.Beginning;
import com.senrigan.world.MapSketch;
import com.senrigan.world.SenriganGenerator;
import net.minecraft.Util;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.worldselection.CreateWorldScreen;
import net.minecraft.client.gui.screens.worldselection.WorldCreationUiState;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.RandomState;
import org.lwjgl.opengl.GL11;

import java.util.concurrent.CompletableFuture;

/** The picture of the world on the Create World screen: which world it shows, the drawing of it (in the background) and its texture. */
public final class WorldSketch implements NoirmWorldScreen.WorldPicture {
    private static final ResourceLocation PLACE = Senrigan.id("world_sketch");
    private static CompletableFuture<MapSketch.Picture> drawing;
    private static MapSketch.Picture shown;
    private static DynamicTexture texture;
    private static long seed;
    private static AtlasMap known, asked;
    static long since;

    private static WorldCreationUiState state(Screen createWorld) {
        return createWorld instanceof CreateWorldScreen s ? s.getUiState() : null;
    }

    private static SenriganGenerator generator(Screen createWorld) {
        WorldCreationUiState state = state(createWorld);
        ChunkGenerator g = state == null ? null : state.getSettings().selectedDimensions().overworld();
        return g instanceof SenriganGenerator s ? s : null;
    }

    static long seed(Screen createWorld) {
        return state(createWorld).getSettings().options().seed();
    }

    static void seed(Screen createWorld, String text) {
        state(createWorld).setSeed(text);
        Beginning.land = 0;
    }

    /** The drawing of the world this screen would make, or null while it is on its way. */
    static MapSketch.Picture picture(Screen createWorld) {
        SenriganGenerator g = generator(createWorld);
        if (g == null) {
            return null;
        }
        long now = seed(createWorld);
        if (asked == null || now != seed) {
            seed = now;
            Beginning.land = 0;
            var noises = state(createWorld).getSettings().worldgenLoadContext().lookupOrThrow(Registries.NOISE);
            asked = SenriganGenerator.map(RandomState.create(g.generatorSettings().value(), noises, now));
        }
        return picture(asked);
    }

    /** The drawing of a world, or null while it is on its way. One is kept. */
    static MapSketch.Picture picture(AtlasMap map) {
        if (known != map) {
            known = map;
            shown = null;
            drawing = CompletableFuture.supplyAsync(() -> MapSketch.draw(map.tileAt(0, 0)), Util.ioPool());
        }
        if (drawing != null && drawing.isDone()) {
            try {
                show(drawing.join());
            } catch (RuntimeException e) {
                Senrigan.LOG.error("The world could not be drawn", e);
            }
            drawing = null;
        }
        return shown;
    }

    private static void show(MapSketch.Picture p) {
        int n = MapSketch.SIZE;
        NativeImage image = new NativeImage(n, n, false);
        for (int j = 0; j < n; j++) {
            for (int i = 0; i < n; i++) {
                int c = p.pixels()[j * n + i];
                image.setPixelRGBA(i, j, 0xFF000000 | (c & 255) << 16 | c & 0xFF00 | c >> 16 & 255);
            }
        }
        if (texture == null) {
            texture = new DynamicTexture(image);
            Minecraft.getInstance().getTextureManager().register(PLACE, texture);
        } else {
            texture.setPixels(image);
            texture.upload();
        }
        // drawn smaller than it is: half-size copies keep the thin lines soft
        texture.bind();
        RenderSystem.texParameter(GL11.GL_TEXTURE_2D, 0x813D, 3);
        org.lwjgl.opengl.GL30.glGenerateMipmap(GL11.GL_TEXTURE_2D);
        RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MIN_FILTER, GL11.GL_LINEAR_MIPMAP_LINEAR);
        RenderSystem.texParameter(GL11.GL_TEXTURE_2D, GL11.GL_TEXTURE_MAG_FILTER, GL11.GL_LINEAR);
        shown = p;
        since = Util.getMillis();
    }

    /** Draws the part of the map from (u, v), {@code part} wide (0 to 1), into a box; it unrolls from the left when it is new. */
    static void paint(GuiGraphics g, int x, int y, int w, int h, float u, float v, float partW, float partH, float alpha) {
        float come = Math.min(1, (Util.getMillis() - since) / 900f);
        come = 1 - (1 - come) * (1 - come) * (1 - come);
        RenderSystem.enableBlend();
        g.setColor(1, 1, 1, alpha);
        int n = MapSketch.SIZE, wide = Math.max(1, Math.round(w * come));
        g.pose().pushPose();
        g.pose().translate(x, y, 0);
        var pose = g.pose().last().pose();
        RenderSystem.setShaderTexture(0, PLACE);
        RenderSystem.setShader(net.minecraft.client.renderer.GameRenderer::getPositionTexShader);
        var b = com.mojang.blaze3d.vertex.Tesselator.getInstance().getBuilder();
        b.begin(com.mojang.blaze3d.vertex.VertexFormat.Mode.QUADS, com.mojang.blaze3d.vertex.DefaultVertexFormat.POSITION_TEX);
        float u1 = u + partW * wide / w;
        b.vertex(pose, 0, h, 0).uv(u, v + partH).endVertex();
        b.vertex(pose, wide, h, 0).uv(u1, v + partH).endVertex();
        b.vertex(pose, wide, 0, 0).uv(u1, v).endVertex();
        b.vertex(pose, 0, 0, 0).uv(u, v).endVertex();
        com.mojang.blaze3d.vertex.BufferUploader.drawWithShader(b.end());
        g.pose().popPose();
        g.setColor(1, 1, 1, 1);
    }

    /** A brush going round while the map is on its way. */
    static void waiting(GuiGraphics g, int x, int y, int w, int h, float alpha) {
        double t = Util.getMillis() / 1000.0;
        var font = Minecraft.getInstance().font;
        Component line = Component.translatable("senrigan.map.drawing");
        int a = Math.max(5, Math.round(alpha * 255)) << 24;
        int cx = x + w / 2, cy = y + h / 2 - 6;
        for (int i = 0; i < 26; i++) {
            double at = t * 3.2 - i * .16;
            int px = (int) Math.round(cx + Math.cos(at) * 15), py = (int) Math.round(cy + Math.sin(at) * 10);
            int s = i < 6 ? 2 : 1;
            g.fill(px, py, px + s, py + s, Math.max(5, Math.round(alpha * (255 - i * 9))) << 24 | 0x2A1D12);
        }
        float scale = w < 200 ? .75f : 1;
        g.pose().pushPose();
        g.pose().translate(cx, cy + 18, 0);
        g.pose().scale(scale, scale, 1);
        g.drawString(font, line, -font.width(line) / 2, 0, a | WorldTableSkin.INK_DIM & 0xFFFFFF, false);
        g.pose().popPose();
    }

    // ---------------------------------------------------------------- on NOIRM's world table

    @Override
    public boolean has(Screen createWorld) {
        return generator(createWorld) != null;
    }

    @Override
    public void draw(GuiGraphics g, Screen createWorld, int x, int y, int w, int h, float alpha, boolean over) {
        if (alpha < .03f) {
            return;
        }
        if (picture(createWorld) == null) {
            waiting(g, x, y, w, h, alpha);
        } else {
            float wide = .94f, high = wide * h / w;
            paint(g, x, y, w, h, .03f, .5f - high / 2, wide, high, alpha);
        }
        int edge = Math.max(5, Math.round(alpha * (over ? 255 : 150))) << 24 | (over ? WorldTableSkin.SEAL_RED : WorldTableSkin.INK_DIM) & 0xFFFFFF;
        g.renderOutline(x, y, w, h, edge);
    }

    @Override
    public Screen open(Screen createWorld, Screen back) {
        return new WorldMapScreen(createWorld, back);
    }
}
