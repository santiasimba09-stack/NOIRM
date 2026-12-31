package com.noirm.client.wear;

import com.mojang.blaze3d.platform.NativeImage;
import com.noirm.Noirm;
import com.noirm.creator.Tones;
import com.noirm.wear.Worn;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;

import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;

/** The pictures of garments' meshes, painted in the colours they are worn in: one for each kind and colouring, shared by everybody. */
final class WearTextures {
    private static final int MAX = 160;
    private static final Map<String, ResourceLocation> PAINTED = new LinkedHashMap<>(64, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, ResourceLocation> eldest) {
            if (size() > MAX) {
                Minecraft.getInstance().getTextureManager().release(eldest.getValue());
                return true;
            }
            return false;
        }
    };
    private static int counter;

    private WearTextures() {}

    static ResourceLocation of(Worn worn) {
        return PAINTED.computeIfAbsent(worn.key(), k -> paint(worn));
    }

    static void clear() {
        PAINTED.values().forEach(id -> Minecraft.getInstance().getTextureManager().release(id));
        PAINTED.clear();
    }

    private static ResourceLocation paint(Worn worn) {
        NativeImage out = null;
        String channels = worn.garment().mesh();
        for (int c = 0; c < channels.length(); c++) {
            char channel = channels.charAt(c);
            ResourceLocation id = Noirm.id("textures/entity/wear/" + worn.garment().id() + "_m" + channel + ".png");
            try (InputStream in = Minecraft.getInstance().getResourceManager().open(id); NativeImage part = NativeImage.read(in)) {
                if (out == null) {
                    out = new NativeImage(part.getWidth(), part.getHeight(), true);
                }
                int[] table = channel == 'r' ? null : Tones.table(Tones.cloth(worn.colour(channel)));
                for (int y = 0; y < part.getHeight(); y++) {
                    for (int x = 0; x < part.getWidth(); x++) {
                        int src = part.getPixelRGBA(x, y); // ABGR
                        int a = src >>> 24;
                        if (a == 0) {
                            continue;
                        }
                        int bgr = src & 0xFFFFFF;
                        if (table != null) {
                            int rgb = table[src & 255];
                            bgr = (rgb & 255) << 16 | rgb & 0xFF00 | rgb >> 16 & 255;
                        }
                        out.setPixelRGBA(x, y, over(out.getPixelRGBA(x, y), a, bgr));
                    }
                }
            } catch (Exception e) {
                Noirm.LOGGER.warn("Could not read {}", id, e);
            }
        }
        ResourceLocation id = Noirm.id("dynamic/wear_" + counter++);
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(out == null ? new NativeImage(1, 1, true) : out));
        return id;
    }

    private static int over(int under, int a, int bgr) {
        int b = under >>> 24;
        if (a == 255 || b == 0) {
            return a << 24 | bgr;
        }
        int rest = b * (255 - a) / 255;
        int sum = a + rest;
        int out = sum << 24;
        for (int s = 0; s <= 16; s += 8) {
            out |= ((bgr >> s & 255) * a + (under >> s & 255) * rest) / sum << s;
        }
        return out;
    }
}
