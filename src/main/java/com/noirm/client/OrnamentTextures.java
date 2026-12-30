package com.noirm.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.noirm.Noirm;
import com.noirm.creator.Tones;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.io.IOException;
import java.io.InputStream;

/**
 * The paint of what is worn in the hair ({@code textures/entity/hair/ornaments.png}, from {@code tools/skingen/gen_ornaments.py}) in the
 * colour it was picked in: a pixel with alpha 254 names a tone of that colour, the rest (gold, wood, linen, leaves) keep their own.
 */
final class OrnamentTextures {
    private static final ResourceLocation SOURCE = Noirm.id("textures/entity/hair/ornaments.png");
    private static final int MAX_CACHED = 24;
    private static final it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap<ResourceLocation> TEXTURES = new it.unimi.dsi.fastutil.ints.Int2ObjectLinkedOpenHashMap<>();
    private static boolean missing;

    private OrnamentTextures() {}

    /** The paint in a colour, or null if there is none. */
    static ResourceLocation get(int rgb) {
        rgb &= 0xFFFFFF;
        ResourceLocation id = TEXTURES.getAndMoveToLast(rgb);
        if (id != null || missing) {
            return id;
        }
        Minecraft mc = Minecraft.getInstance();
        try (InputStream in = mc.getResourceManager().open(SOURCE)) {
            NativeImage image = NativeImage.read(in);
            int[] tones = Tones.hair(rgb);
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    int abgr = image.getPixelRGBA(x, y);
                    if (abgr >>> 24 == 254) {
                        int c = tones[Math.min(4, abgr & 255)];
                        image.setPixelRGBA(x, y, 0xFF000000 | ((c & 0xFF) << 16) | (c & 0xFF00) | ((c >> 16) & 0xFF));
                    }
                }
            }
            if (TEXTURES.size() >= MAX_CACHED) {
                mc.getTextureManager().release(TEXTURES.removeFirst());
            }
            id = Noirm.id(String.format("dynamic/ornament_%06x", rgb));
            mc.getTextureManager().register(id, new DynamicTexture(image));
            TEXTURES.put(rgb, id);
            return id;
        } catch (IOException e) {
            Noirm.LOGGER.warn("Could not read {}", SOURCE, e);
            missing = true;
            return null;
        }
    }
}
