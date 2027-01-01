package com.noirm.client;

import com.noirm.client.speed.Early;
import com.noirm.client.speed.Sheet;
import com.mojang.blaze3d.platform.NativeImage;
import com.noirm.Noirm;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;

import java.io.InputStream;
import java.util.List;
import java.util.Optional;
import java.util.concurrent.CompletableFuture;

/**
 * Hair paint. The atlas ({@code textures/entity/hair/locks.png}, drawn by {@code tools/skingen/gen_hair.py}) holds no colours: its red
 * channel says which TONE a pixel has (shine, base, shadow, dark, ink, outline, or the fixed colour of something tied into the hair), its
 * green how far along the lock it is and its blue where across it. Here the tones become a hair colour's own {@link com.noirm.creator.Tones#hair tones}, flat like a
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
    /** {@link #strand} of every pixel: the same for every colour. */
    private static float[] strands;
    private static int width;
    private static int height;
    /** By look (colour, second colour, dye), oldest first (a primitive map: a lookup every frame allocates nothing). */
    private static final it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap<Sheet.Spot> TEXTURES =
            new it.unimi.dsi.fastutil.longs.Long2ObjectLinkedOpenHashMap<>();

    private static final Early<Long, NativeImage> EARLY = new Early<>(16, NativeImage::close);

    private HairTextures() {}

    /** The hair paint for a look: the main colour, the second colour and the dye (HAIR_DYE index). Null if the atlas is missing. */
    public static Sheet.Spot get(int rgb, int rgb2, int dye) {
        long key = key(rgb, rgb2, dye);
        Sheet.Spot id = TEXTURES.getAndMoveToLast(key);
        if (id != null) {
            return id;
        }
        if (TEXTURES.size() >= MAX_CACHED) {
            TEXTURES.removeFirst().free();
        }
        NativeImage image = EARLY.take(key, () -> picture(key));
        if (image == null) {
            return null;
        }
        id = Sheet.keep(image);
        TEXTURES.put(key, id);
        return id;
    }

    private static long key(int rgb, int rgb2, int dye) {
        boolean tall = HairLayer.altMode(dye) > 0;
        int pattern = dye >= DYE_PLAIN && dye <= DYE_HIGHLIGHTS ? dye : DYE_PLAIN;
        return ((tall ? 8L : (long) pattern) << 48) | ((long) ((!tall && pattern == DYE_PLAIN ? rgb : rgb2) & 0xFFFFFF) << 24) | rgb & 0xFFFFFF;
    }

    /** Starts on a plain hair colour before it is seen. */
    static void prepare(int rgb, List<CompletableFuture<?>> work) {
        long key = key(rgb, rgb, DYE_PLAIN);
        if (!TEXTURES.containsKey(key)) {
            work.add(EARLY.ask(key, () -> picture(key)));
        }
    }

    /** The paint of a {@link #key} (any thread); null if the source is missing. */
    private static NativeImage picture(long key) {
        if (!loadSource()) {
            return null;
        }
        int pattern = (int) (key >> 48), rgb = (int) key & 0xFFFFFF, rgb2 = (int) (key >> 24) & 0xFFFFFF;
        boolean tall = pattern == 8;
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
                float strand = k < 5 ? strands[i] : 1f;
                image.setPixelRGBA(x, y, abgr(times(c, strand)));
                if (tall) {
                    image.setPixelRGBA(x, y + height, abgr(times(two[k], strand)));
                }
            }
        }
        return image;
    }

    /** Single strands along a lock, lighter and darker, some of them broken off: so it is hair and not something moulded. */
    private static float strand(int x, int across, int along) {
        float a = noise(x * 1.9f + 7f, along * 0.012f), b = noise(x * 0.63f + 90f, along * 0.03f), c = noise(across * 0.05f + 300f, along * 0.045f);
        return 1f + (a - 0.5f) * 0.34f + (b - 0.5f) * 0.26f + (c - 0.5f) * 0.18f;
    }

    /** Smooth along y only, 0 to 1. */
    private static float noise(float x, float y) {
        int i = (int) Math.floor(x), j = (int) Math.floor(y);
        float t = y - j;
        t = t * t * (3f - 2f * t);
        return hash(i, j) * (1f - t) + hash(i, j + 1) * t;
    }

    private static float hash(int i, int j) {
        int h = i * 374761393 + j * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65535f;
    }

    private static int times(int rgb, float k) {
        return Math.min(255, (int) ((rgb >> 16 & 255) * k)) << 16 | Math.min(255, (int) ((rgb >> 8 & 255) * k)) << 8 | Math.min(255, (int) ((rgb & 255) * k));
    }

    /** NativeImage is ABGR. */
    private static int abgr(int rgb) {
        return 0xFF000000 | ((rgb & 0xFF) << 16) | (rgb & 0xFF00) | ((rgb >> 16) & 0xFF);
    }

    private static int[] palette(int rgb) {
        int[] out = new int[6 + FIXED.length];
        System.arraycopy(com.noirm.creator.Tones.hair(rgb), 0, out, 0, 6);
        System.arraycopy(FIXED, 0, out, 6, FIXED.length);
        return out;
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

    private static synchronized boolean loadSource() {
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
            strands = new float[k.length];
            for (int y = 0; y < height; y++) {
                for (int x = 0; x < width; x++) {
                    int abgr = image.getPixelRGBA(x, y);
                    int i = y * width + x;
                    k[i] = (abgr >>> 24) == 0 ? -1 : (byte) Math.min(15, Math.round((abgr & 255) / (float) TONE_STEP));
                    along[i] = (byte) ((abgr >> 8) & 255);
                    across[i] = (byte) ((abgr >> 16) & 255);
                    strands[i] = k[i] < 0 || k[i] >= 5 ? 1f : strand(x, across[i] & 255, along[i] & 255);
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
    static synchronized void clear() {
        tone = null;
        EARLY.clear();
        TEXTURES.values().forEach(Sheet.Spot::free);
        TEXTURES.clear();
    }
}
