package com.senrigan.client.far;

import com.senrigan.far.Mats;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.FoliageColor;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL15;
import org.lwjgl.opengl.GL30;
import org.lwjgl.opengl.GL31;
import org.lwjgl.system.MemoryUtil;

import java.nio.FloatBuffer;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** What every material of the far land looks like: its picture on the block atlas (whatever resource pack is on) and the colour it has from afar. */
final class FarLook {
    private static final int TEXELS = 6, MOST = 16384;

    private int buffer, texture, known;
    private final Map<TextureAtlasSprite, float[]> plain = new HashMap<>();

    FarLook() {
        buffer = GL15.glGenBuffers();
        GL15.glBindBuffer(GL31.GL_TEXTURE_BUFFER, buffer);
        GL15.glBufferData(GL31.GL_TEXTURE_BUFFER, MOST * TEXELS * 16L, GL15.GL_DYNAMIC_DRAW);
        texture = GL11.glGenTextures();
        GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, texture);
        GL31.glTexBuffer(GL31.GL_TEXTURE_BUFFER, GL30.GL_RGBA32F, buffer);
        GL11.glBindTexture(GL31.GL_TEXTURE_BUFFER, 0);
        GL15.glBindBuffer(GL31.GL_TEXTURE_BUFFER, 0);
    }

    int texture() {
        return texture;
    }

    /** Everything is asked for again: the seasons or a resource pack changed. */
    void again() {
        known = 0;
        plain.clear();
    }

    /** Looks up the materials that are new since the last frame. */
    void refresh(ClientLevel level) {
        int n = Math.min(Mats.count(), MOST);
        if (known >= n) {
            return;
        }
        n = Math.min(n, known + 64);
        FloatBuffer b = MemoryUtil.memAllocFloat((n - known) * TEXELS * 4);
        for (int i = known; i < n; i++) {
            write(b, level, Mats.get(i));
        }
        GL15.glBindBuffer(GL31.GL_TEXTURE_BUFFER, buffer);
        GL15.glBufferSubData(GL31.GL_TEXTURE_BUFFER, known * TEXELS * 16L, b.flip());
        GL15.glBindBuffer(GL31.GL_TEXTURE_BUFFER, 0);
        MemoryUtil.memFree(b);
        known = n;
    }

    private void write(FloatBuffer b, ClientLevel level, Mats.Mat m) {
        BlockState s = m.block().defaultBlockState();
        TextureAtlasSprite[] sprites = new TextureAtlasSprite[2];
        int[] tints = {-1, -1};
        int kind = m.block() == Blocks.GRASS_BLOCK ? 2 : m.block() == Blocks.ICE ? 3 : 0;
        Biome biome = m.biome().isEmpty() ? null : level.registryAccess().registryOrThrow(Registries.BIOME).get(ResourceLocation.tryParse(m.biome()));
        if (m.block() instanceof LiquidBlock) {
            boolean water = m.block() == Blocks.WATER;
            kind = water ? 1 : 0;
            sprites[0] = sprites[1] = Minecraft.getInstance().getModelManager().getBlockModelShaper().getParticleIcon(s);
            tints[0] = tints[1] = water ? biome == null ? 0x3F76E4 : biome.getWaterColor() : -1;
        } else {
            var model = Minecraft.getInstance().getBlockRenderer().getBlockModel(s);
            RandomSource r = RandomSource.create(42);
            for (int i = 0; i < 2; i++) {
                List<BakedQuad> q = model.getQuads(s, i == 0 ? Direction.UP : Direction.NORTH, r);
                if (q.isEmpty()) {
                    sprites[i] = model.getParticleIcon();
                    tints[i] = m.block() instanceof LeavesBlock ? tint(s, m.block(), biome, 0) : -1;
                } else {
                    sprites[i] = q.get(0).getSprite();
                    tints[i] = q.get(0).isTinted() ? tint(s, m.block(), biome, q.get(0).getTintIndex()) : -1;
                }
            }
        }
        for (TextureAtlasSprite p : sprites) {
            b.put(p.getU0()).put(p.getV0()).put(p.getU1() - p.getU0()).put(p.getV1() - p.getV0());
        }
        for (int i = 0; i < 2; i++) {
            float[] c = plain.computeIfAbsent(sprites[i], FarLook::average);
            float r = c[0] * (tints[i] >> 16 & 255) / 255, g = c[1] * (tints[i] >> 8 & 255) / 255, bl = c[2] * (tints[i] & 255) / 255;
            if (kind == 1) { // seen from afar water is deeper than its texture
                r *= .62f;
                g *= .74f;
                bl *= .86f;
            }
            b.put(r).put(g).put(bl).put(m.glow());
        }
        for (int i = 0; i < 2; i++) {
            b.put((tints[i] >> 16 & 255) / 255f).put((tints[i] >> 8 & 255) / 255f).put((tints[i] & 255) / 255f).put(kind);
        }
    }

    private static int tint(BlockState s, Block block, Biome biome, int index) {
        if (block == Blocks.GRASS_BLOCK) {
            return biome == null ? 0x79C05A : biome.getGrassColor(0, 0);
        }
        int own = Minecraft.getInstance().getBlockColors().getColor(s, null, null, index);
        return biome != null && block instanceof LeavesBlock && (own == FoliageColor.getDefaultColor() || own == -1 && !(block == Blocks.CHERRY_LEAVES)) ? biome.getFoliageColor() : own;
    }

    /** The colour a picture melts into when it gets small, as the atlas's own small copies do it. */
    private static float[] average(TextureAtlasSprite s) {
        double r = 0, g = 0, b = 0, n = 0;
        int w = s.contents().width(), h = s.contents().height();
        for (int y = 0; y < h; y++) {
            for (int x = 0; x < w; x++) {
                int c = s.getPixelRGBA(0, x, y);
                if ((c >>> 24) > 25) {
                    r += Math.pow((c & 255) / 255.0, 2.2);
                    g += Math.pow((c >> 8 & 255) / 255.0, 2.2);
                    b += Math.pow((c >> 16 & 255) / 255.0, 2.2);
                    n++;
                }
            }
        }
        if (n == 0) {
            return new float[] {.5f, .5f, .5f};
        }
        // holes let the dark behind them through
        double dark = .72 + .28 * n / (w * h);
        return new float[] {(float) (Math.pow(r / n, 1 / 2.2) * dark), (float) (Math.pow(g / n, 1 / 2.2) * dark), (float) (Math.pow(b / n, 1 / 2.2) * dark)};
    }

    void close() {
        GL15.glDeleteBuffers(buffer);
        GL11.glDeleteTextures(texture);
    }
}
