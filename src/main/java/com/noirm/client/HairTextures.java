package com.noirm.client;

import com.mojang.blaze3d.platform.NativeImage;
import com.noirm.Noirm;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;

import java.io.InputStream;
import java.util.Optional;

/**
 * Hair paint. The atlas ({@code textures/entity/hair/locks.png}, drawn by {@code tools/skingen/gen_hair.py}) holds no colours: its red
 * channel says which TONE a pixel has (shine, base, shadow, dark, ink, outline, or the fixed colour of something tied into the hair), its
 * green how far along the lock it is and its blue where across it. Here the tones become a hair colour's own {@link #ramp}, flat like a
 * drawn cel, once per look.
 *
 * <p>A look whose dye picks out whole locks (streaks, a split, a coloured fringe) gets a texture twice as tall: the lower half is the
 * same paint in the second colour, and {@code HairShape} puts those locks there. 512×256, 512 KB of video memory (twice that with a second
 * colour); the oldest are released past {@link #MAX_CACHED}.
 */
public final class HairTextures {
    private static final int MAX_CACHED = 40;
    private static final ResourceLocation SOURCE = Noirm.id("textures/entity/hair/locks.png");
    private static final int TONE_STEP = 12;

    /** Dye patterns painted along every lock (PlayerLook's HAIR_DYE order; the rest pick whole locks). */
    static final int DYE_PLAIN = 0;
    static final int DYE_TIPS = 1;
    static final int DYE_ROOTS = 2;
    static final int DYE_OMBRE = 3;
    static final int DYE_HIGHLIGHTS = 4;

    /** What is tied into hair, tones 6 to 15: accent, gold, steel, cloth and black, each lit and in shadow (gen_hair.py's FIXED). */
    private static final int[] FIXED = {0xB22A28, 0x70141C, 0xE8B854, 0x966422, 0xC4CCD6, 0x68707E, 0xE2D6BE, 0x96866E, 0x34323C, 0x1A181E};

    private static byte[] tone;
    private static byte[] along;
    private static byte[] across;
    private static int width;
    private static int height;
    /** By look (colour, second colour, dye), oldest first (a primitive map: a lookup every frame allocates nothing). */
    private static final it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap<ResourceLocation> TEXTURES =
            new it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap<>();

    private HairTextures() {}

    /** The hair paint for a look: the main colour, the second colour and the dye (HAIR_DYE index). Null if the atlas is missing. */
    public static ResourceLocation get(int rgb, int rgb2, int dye) {
        rgb &= 0xFFFFFF;
        rgb2 &= 0xFFFFFF;
        boolean tall = HairLayer.altMode(dye) > 0;
        int pattern = dye >= DYE_PLAIN && dye <= DYE_HIGHLIGHTS ? dye : DYE_PLAIN;
        if (!tall && pattern == DYE_PLAIN) {
            rgb2 = rgb;
        }
        long key = ((tall ? 8L : (long) pattern) << 48) | ((long) rgb2 << 24) | rgb;
        ResourceLocation id = TEXTURES.getAndMoveToLast(key);
        if (id != null) {
            return id;
        }
        if (TEXTURES.size() >= MAX_CACHED) {
            Minecraft.getInstance().getTextureManager().release(TEXTURES.removeFirst());
        }
        if (!loadSource()) {
            return null;
        }
        int[] one = palette(rgb);
        int[] two = palette(rgb2);
        NativeImage image = new NativeImage(width, tall ? height * 2 : height, false);
        for (int y = 0; y < height; y++) {
            for (int x = 0; x < width; x++) {
                int i = y * width + x;
                int k = tone[i];
                if (k < 0) {
                    image.setPixelRGBA(x, y, 0);
                    if (tall) {
                        image.setPixelRGBA(x, y + height, 0);
                    }
                    continue;
                }
                int c = tall || k >= 5 ? one[k] : mix(one[k], two[k], amount(pattern, (along[i] & 255) / 255f, (across[i] & 255) / 255f));
                image.setPixelRGBA(x, y, abgr(c));
                if (tall) {
                    image.setPixelRGBA(x, y + height, abgr(two[k]));
                }
            }
        }
        id = Noirm.id(String.format("dynamic/hair_%06x_%06x_%d", rgb, rgb2, tall ? 8 : pattern));
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(image));
        TEXTURES.put(key, id);
        return id;
    }

    /** NativeImage is ABGR. */
    private static int abgr(int rgb) {
        return 0xFF000000 | ((rgb & 0xFF) << 16) | (rgb & 0xFF00) | ((rgb >> 16) & 0xFF);
    }

    private static int[] palette(int rgb) {
        int[] out = new int[6 + FIXED.length];
        System.arraycopy(ramp(rgb), 0, out, 0, 6);
        System.arraycopy(FIXED, 0, out, 6, FIXED.length);
        return out;
    }

    /**
     * The hair's six tones from its colour: shine, base, shadow, dark, ink and the outline. The same sums as {@code ramp} in
     * tools/skingen/hair_kit.py. Black hair is lifted to a dark blue-grey, or its shape would be lost.
     */
    public static int[] ramp(int rgb) {
        double[] c = {((rgb >> 16) & 255) / 255.0, ((rgb >> 8) & 255) / 255.0, (rgb & 255) / 255.0};
        double luma = c[0] * 0.299 + c[1] * 0.587 + c[2] * 0.114;
        double lift = Math.max(0, 1 - luma / 0.22) * 0.8;
        double[] dark = {0.225, 0.215, 0.27};
        double top = 1e-3;
        double least = 1;
        for (int k = 0; k < 3; k++) {
            c[k] += (dark[k] - c[k]) * lift;
            top = Math.max(top, c[k]);
            least = Math.min(least, c[k]);
        }
        double sat = (top - least) / top;
        double[] white = {0.5, 0.49, 0.48};
        double[] shadowGrey = {0.66, 0.66, 0.70};
        double[] shadowWarm = {0.72, 0.60, 0.62};
        double[] darkGrey = {0.38, 0.38, 0.42};
        double[] darkWarm = {0.44, 0.32, 0.36};
        double[] inks = {0.14, 0.11, 0.13};
        double[] black = {8 / 255.0, 5 / 255.0, 8 / 255.0};
        double[][] out = new double[6][3];
        for (int k = 0; k < 3; k++) {
            out[0][k] = c[k] + (c[k] / top * 0.5 + white[k] - c[k]) * (0.52 + 0.2 * luma);
            out[1][k] = c[k];
            out[2][k] = c[k] * (shadowGrey[k] * (1 - sat) + shadowWarm[k] * sat);
            out[3][k] = c[k] * (darkGrey[k] * (1 - sat) + darkWarm[k] * sat);
            out[4][k] = c[k] * inks[k];
            out[5][k] = out[4][k] * 0.4 + black[k] * 0.6;
        }
        int[] tones = new int[6];
        for (int i = 0; i < 6; i++) {
            for (int k = 0; k < 3; k++) {
                tones[i] = (tones[i] << 8) | (int) Math.round(Math.max(0, Math.min(1, out[i][k])) * 255);
            }
        }
        return tones;
    }

    /** How much of the second colour a pixel gets (0..1) for a dye pattern: hard, jagged edges, like the rest of the paint. */
    static float amount(int pattern, float along, float across) {
        float jag = Math.abs((across * 3f) % 1f - 0.5f) * 2f;
        return switch (pattern) {
            case DYE_TIPS -> along > 0.5f + jag * 0.16f ? 1f : 0f;
            case DYE_ROOTS -> along < 0.18f + jag * 0.12f ? 1f : 0f;
            case DYE_OMBRE -> Math.max(0f, Math.min(1f, (float) Math.floor((along + jag * 0.09f) * 5f) / 4f));
            case DYE_HIGHLIGHTS -> (across > 0.16f && across < 0.36f && along > 0.12f + jag * 0.1f) || (across > 0.70f && across < 0.82f && along > 0.25f) ? 1f : 0f;
            default -> 0f;
        };
    }

    private static int mix(int a, int b, float t) {
        if (t <= 0f) {
            return a;
        }
        if (t >= 1f) {
            return b;
        }
        int r = Math.round(((a >> 16) & 0xFF) + (((b >> 16) & 0xFF) - ((a >> 16) & 0xFF)) * t);
        int g = Math.round(((a >> 8) & 0xFF) + (((b >> 8) & 0xFF) - ((a >> 8) & 0xFF)) * t);
        int bl = Math.round((a & 0xFF) + ((b & 0xFF) - (a & 0xFF)) * t);
        return (r << 16) | (g << 8) | bl;
    }

    private static boolean loadSource() {
        if (tone != null) {
            return tone.length > 0;
        }
        tone = new byte[0];
        Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(SOURCE);
        if (resource.isEmpty()) {
            Noirm.LOGGER.warn("Missing hair texture {}", SOURCE);
            return false;
        }
        try (InputStream in = resource.get().open(); NativeImage image = NativeImage.read(in)) {
            width = image.getWidth();
            height = image.getHeight();
            byte[] k = new byte[width * height];
            along = new byte[k.length];
            across = new byte[k.length];
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int abgr = image.getPixelRGBA(x, y);
                    int i = y * width + x;
                    k[i] = (abgr >>> 24) == 0 ? -1 : (byte) Math.min(15, Math.round((abgr & 255) / (float) TONE_STEP));
                    along[i] = (byte) ((abgr >> 8) & 255);
                    across[i] = (byte) ((abgr >> 16) & 255);
                }
            }
            tone = k;
            return true;
        } catch (Exception e) {
            Noirm.LOGGER.warn("Could not read {}", SOURCE, e);
            return false;
        }
    }

    /** Forget everything (resource reload). */
    static void clear() {
        tone = null;
        TEXTURES.values().forEach(id -> Minecraft.getInstance().getTextureManager().release(id));
        TEXTURES.clear();
    }
}
