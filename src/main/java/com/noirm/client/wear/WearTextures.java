package com.noirm.client.wear;

import com.mojang.blaze3d.platform.NativeImage;
import com.noirm.Noirm;
import com.noirm.client.SkinComposer;
import com.noirm.client.creator.Crests;
import com.noirm.client.speed.Early;
import com.noirm.client.speed.Sheet;
import com.noirm.creator.SkinPaint;
import com.noirm.creator.Tones;
import com.noirm.wear.Garment;
import com.noirm.wear.OwnCrest;
import com.noirm.wear.Patterns;
import com.noirm.wear.Worn;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;

import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

/**
 * The pictures of garments, painted in the colours, patterns and crests they are worn in: one for each kind and colouring, shared by
 * everybody. "m" is the part that stands off the body, "d0", "d1" the cloth that hangs; what lies on the skin is painted with the skin.
 */
public final class WearTextures {
    /** Pixels to a model pixel. */
    private static final int P = 8, CREST = 64;
    private static final Map<String, Sheet.Spot> PAINTED = cache(400, Sheet.Spot::free);
    private static final Map<String, ResourceLocation> SKINS = cache(96, id -> Minecraft.getInstance().getTextureManager().release(id));
    private static final Map<String, int[]> CRESTS = new java.util.concurrent.ConcurrentHashMap<>();
    /** Pictures made on other threads for people who are about to be seen. */
    private static final Early<String, NativeImage> EARLY = new Early<>(128, NativeImage::close);
    private static final Early<String, int[]> EARLY_SKINS = new Early<>(20, i -> {});
    private static int counter;

    private WearTextures() {}

    private static <V> Map<String, V> cache(int most, java.util.function.Consumer<V> end) {
        return new LinkedHashMap<>(64, 0.75f, true) {
            @Override
            protected boolean removeEldestEntry(Map.Entry<String, V> eldest) {
                if (size() > most) {
                    end.accept(eldest.getValue());
                    return true;
                }
                return false;
            }
        };
    }

    static Sheet.Spot of(Worn worn) {
        return PAINTED.computeIfAbsent(worn.key(), k -> paint(k, worn, "m", worn.garment().mesh()));
    }

    /** Its trim alone, for what is lit from inside. */
    static Sheet.Spot glow(Worn worn) {
        return PAINTED.computeIfAbsent(worn.key() + "/glow", k -> paint(k, worn, "m", "2"));
    }

    /** The picture of its {@code n}th hanging cloth. */
    public static Sheet.Spot cloth(Worn worn, int n) {
        return PAINTED.computeIfAbsent(worn.key() + "/d" + n, k -> paint(k, worn, "d" + n, worn.garment().drape().get(n)));
    }

    /** What lies on the skin of all these, on a picture of its own; null if nothing does. */
    static ResourceLocation onSkin(List<Worn> clothes) {
        String key = skinKey(clothes);
        return key.isEmpty() ? null : SKINS.computeIfAbsent(key, k -> register(SkinComposer.onCard(EARLY_SKINS.take(k, () -> SkinComposer.clothes(clothes)))));
    }

    private static String skinKey(List<Worn> clothes) {
        StringBuilder key = new StringBuilder();
        for (Worn worn : clothes) {
            if (!worn.garment().skin().isEmpty()) {
                key.append('|').append(worn.key()).append('@').append(Math.round(worn.length() * 100));
            }
        }
        return key.toString();
    }

    /** Starts on the pictures of what somebody wears before they are drawn ({@link com.noirm.client.speed.Tailor}). */
    public static void prepare(LivingEntity who, List<CompletableFuture<?>> work) {
        List<Worn> clothes = WornBy.of(who);
        for (Worn worn : clothes) {
            if (!worn.garment().mesh().isEmpty()) {
                early(work, worn.key(), worn, "m", worn.garment().mesh());
                if (worn.garment().glows()) {
                    early(work, worn.key() + "/glow", worn, "m", "2");
                }
            }
            for (int n = 0; n < worn.garment().drape().size(); n++) {
                early(work, worn.key() + "/d" + n, worn, "d" + n, worn.garment().drape().get(n));
            }
        }
        String key = skinKey(clothes);
        if (!key.isEmpty() && !SKINS.containsKey(key)) {
            work.add(EARLY_SKINS.ask(key, () -> SkinComposer.clothes(clothes)));
        }
    }

    private static void early(List<CompletableFuture<?>> work, String key, Worn worn, String picture, String channels) {
        if (!PAINTED.containsKey(key)) {
            work.add(EARLY.ask(key, () -> {
                GarmentMesh.of(worn.garment().id());
                return picture(worn, picture, channels);
            }));
        }
    }

    static void clear() {
        PAINTED.values().forEach(Sheet.Spot::free);
        PAINTED.clear();
        SKINS.values().forEach(id -> Minecraft.getInstance().getTextureManager().release(id));
        SKINS.clear();
        CRESTS.clear();
        EARLY.clear();
        EARLY_SKINS.clear();
    }

    private static ResourceLocation register(AbstractTexture texture) {
        ResourceLocation id = Noirm.id("dynamic/wear_" + counter++);
        Minecraft.getInstance().getTextureManager().register(id, texture);
        return id;
    }

    private static Sheet.Spot paint(String key, Worn worn, String picture, String channels) {
        NativeImage out = EARLY.take(key, () -> picture(worn, picture, channels));
        GarmentMesh mesh = picture.equals("m") ? GarmentMesh.of(worn.garment().id()) : null;
        if (mesh == null || out.getWidth() != GarmentMesh.WIDE || out.getHeight() != GarmentMesh.HIGH) {
            return Sheet.keep(out);
        }
        Sheet.Spot spot = Sheet.take(mesh.wide, mesh.high); // only what is to be seen of it
        for (int[] o : mesh.islands) {
            spot.put(out, o[0], o[1], o[4], o[5], o[2], o[3]);
        }
        out.close();
        return spot;
    }

    /** A garment's picture in its colours, with its pattern and crest (any thread). */
    private static NativeImage picture(Worn worn, String picture, String channels) {
        NativeImage out = null;
        for (int c = 0; c < channels.length(); c++) {
            char channel = channels.charAt(c);
            ResourceLocation id = Noirm.id("textures/entity/wear/" + worn.garment().id() + "_" + picture + channel + ".png");
            try (InputStream in = Minecraft.getInstance().getResourceManager().open(id); NativeImage part = NativeImage.read(in)) {
                if (out == null) {
                    out = new NativeImage(part.getWidth(), part.getHeight(), true);
                }
                int[] table = channel == 'r' ? null : Tones.table(Tones.cloth(worn.colour(channel)));
                int[] printed = channel != '0' || worn.pattern() == 0 ? null : Tones.table(Tones.cloth(worn.patternColour()));
                for (int y = 0; y < part.getHeight(); y++) {
                    for (int x = 0; x < part.getWidth(); x++) {
                        int src = part.getPixelRGBA(x, y); // ABGR
                        int a = src >>> 24;
                        if (a == 0) {
                            continue;
                        }
                        int bgr = src & 0xFFFFFF;
                        if (table != null) {
                            int rgb = (printed != null && Patterns.at(worn.pattern(), (x + 0.5f) / P, (y + 0.5f) / P) ? printed : table)[src & 255];
                            bgr = swap(rgb);
                        }
                        out.setPixelRGBA(x, y, over(out.getPixelRGBA(x, y), a, bgr));
                    }
                }
            } catch (Exception e) {
                Noirm.LOGGER.warn("Could not read {}", id, e);
            }
        }
        if (out == null) {
            out = new NativeImage(1, 1, true);
        }
        Garment.Place place = place(worn, picture);
        if (place != null) {
            int[] crest = crest(worn);
            int x0 = Math.round(place.u() * P), y0 = Math.round(place.v() * P), w = Math.round(place.w() * P), h = Math.round(place.h() * P);
            for (int y = 0; y < h; y++) {
                for (int x = 0; x < w; x++) {
                    int argb = crest[y * CREST / h * CREST + x * CREST / w];
                    if (argb >>> 24 != 0 && x0 + x < out.getWidth() && y0 + y < out.getHeight()) {
                        out.setPixelRGBA(x0 + x, y0 + y, over(out.getPixelRGBA(x0 + x, y0 + y), argb >>> 24, swap(argb & 0xFFFFFF)));
                    }
                }
            }
        }
        return out;
    }

    private static int swap(int rgb) {
        return (rgb & 255) << 16 | rgb & 0xFF00 | rgb >> 16 & 255;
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

    // ------------------------------------------------------------ crests

    /** Where the crest it wears is, if that is in this picture. */
    private static Garment.Place place(Worn worn, String picture) {
        if (!worn.crest().isEmpty()) {
            for (Garment.Place p : worn.garment().crests()) {
                if (p.where() == worn.crestPlace() && p.picture().equals(picture)) {
                    return p;
                }
            }
        }
        return null;
    }

    /** The crest on a garment that lies on the skin, as a piece of the skin; null if it isn't there. */
    public static SkinPaint.Part crestOnSkin(Worn worn) {
        Garment.Place place = place(worn, "s");
        if (place == null) {
            return null;
        }
        int[] crest = crest(worn);
        int w = Math.round(place.w() * P), h = Math.round(place.h() * P);
        int[] out = new int[w * h];
        for (int i = 0; i < out.length; i++) {
            out[i] = crest[i / w * CREST / h * CREST + i % w * CREST / w];
        }
        return new SkinPaint.Part(Math.round(place.u() * P), Math.round(place.v() * P), w, h, out);
    }

    /** The crest's picture, ARGB: the wearer's own, or a clan's in the colour that shows best on this cloth. */
    static int[] crest(Worn worn) {
        int main = worn.main();
        boolean dark = (main >> 16 & 255) * 3 + (main >> 8 & 255) * 6 + (main & 255) < 1350;
        String key = worn.crest() + (worn.crest().equals("own") ? java.util.Arrays.hashCode(worn.own()) : dark ? "" : "-");
        return CRESTS.computeIfAbsent(key, k -> {
            int[] out;
            if (worn.crest().equals("own")) {
                out = new int[CREST * CREST];
                for (int i = 0; i < out.length; i++) {
                    int c = OwnCrest.get(worn.own(), i % CREST * OwnCrest.SIZE / CREST, i / CREST * OwnCrest.SIZE / CREST);
                    out[i] = c == 0 ? 0 : 0xFF000000 | OwnCrest.COLOURS[c];
                }
            } else {
                out = Crests.stencil(worn.crest(), CREST);
                for (int i = 0; i < out.length; i++) {
                    out[i] = out[i] << 24 | (dark ? 0xF1ECE2 : 0x1B1C24);
                }
            }
            return out;
        });
    }
}
