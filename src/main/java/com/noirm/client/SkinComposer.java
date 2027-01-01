package com.noirm.client;

import com.mojang.blaze3d.platform.GlStateManager;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.noirm.Noirm;
import com.noirm.creator.Portrait;
import com.noirm.creator.SkinPaint;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import org.lwjgl.opengl.GL11;
import org.lwjgl.opengl.GL12;
import org.lwjgl.system.MemoryUtil;

import java.io.InputStream;
import java.lang.ref.WeakReference;
import java.nio.ByteBuffer;
import java.nio.IntBuffer;
import java.util.Arrays;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.zip.DataFormatException;
import java.util.zip.Deflater;
import java.util.zip.Inflater;

/**
 * Loads the skin part images and puts painted skins ({@link SkinPaint}) on the graphics card, for {@link PlayerSkins} and
 * {@link NinjaSkins}. Each part is kept only as the rectangle where it has pixels, and a painted skin lives only on the card (a
 * megabyte each); the front of its head can be sent again by itself when the face moves ({@link LiveSkin}).
 */
public final class SkinComposer {
    private static final String LOOK = "textures/entity/look/";
    private static final Map<String, Optional<Packed>> PARTS = new HashMap<>();
    private static IntBuffer sending;

    private SkinComposer() {}

    /** Paints somebody (any thread; takes a few milliseconds). */
    static SkinPaint.Skin paint(Portrait who) {
        return SkinPaint.paint(who, SkinComposer::part);
    }

    /** A part picture kept small: nearly all of it is empty, and it is only read while somebody is painted. */
    private static final class Packed {
        private final int x, y, w, h;
        private final byte[] bytes;
        private WeakReference<SkinPaint.Part> open;

        Packed(SkinPaint.Part part) {
            x = part.x();
            y = part.y();
            w = part.w();
            h = part.h();
            ByteBuffer raw = ByteBuffer.allocate(w * h * 4);
            raw.asIntBuffer().put(part.argb());
            Deflater d = new Deflater(Deflater.BEST_SPEED);
            d.setInput(raw.array());
            d.finish();
            byte[] out = new byte[raw.capacity() + 1024];
            int n = 0;
            while (!d.finished()) {
                n += d.deflate(out, n, out.length - n);
            }
            d.end();
            bytes = Arrays.copyOf(out, n);
            open = new WeakReference<>(part);
        }

        SkinPaint.Part open() {
            SkinPaint.Part part = open.get();
            if (part == null) {
                ByteBuffer raw = ByteBuffer.allocate(w * h * 4);
                Inflater i = new Inflater();
                i.setInput(bytes);
                try {
                    int n = 0, got;
                    while (n < raw.capacity() && (got = i.inflate(raw.array(), n, raw.capacity() - n)) > 0) {
                        n += got;
                    }
                } catch (DataFormatException e) {
                    throw new IllegalStateException(e); // our own bytes
                } finally {
                    i.end();
                }
                int[] argb = new int[w * h];
                raw.asIntBuffer().get(argb);
                open = new WeakReference<>(part = new SkinPaint.Part(x, y, w, h, argb));
            }
            return part;
        }
    }

    private static synchronized SkinPaint.Part part(String name) {
        return PARTS.computeIfAbsent(name, n -> {
            ResourceLocation id = Noirm.id((n.startsWith("wear/") ? "textures/entity/" : LOOK) + n + ".png");
            Optional<Resource> resource = Minecraft.getInstance().getResourceManager().getResource(id);
            if (resource.isEmpty()) {
                Noirm.LOGGER.warn("Missing skin part {}", id);
                return Optional.empty();
            }
            try (InputStream in = resource.get().open(); NativeImage image = NativeImage.read(in)) {
                int[] argb = image.getPixelsRGBA(); // ABGR
                for (int i = 0; i < argb.length; i++) {
                    int c = argb[i];
                    argb[i] = c & 0xFF00FF00 | (c & 0xFF) << 16 | c >> 16 & 0xFF;
                }
                return argb.length == SkinPaint.SIZE * SkinPaint.SIZE ? Optional.of(new Packed(SkinPaint.Part.crop(argb))) : Optional.empty();
            } catch (Exception e) {
                Noirm.LOGGER.warn("Could not read skin part {}", id, e);
                return Optional.empty();
            }
        }).map(Packed::open).orElse(null);
    }

    /** Puts a whole painted picture on the card. */
    public static AbstractTexture onCard(int[] argb) {
        return new Painted(argb);
    }

    /** Only what somebody wears, for a body whose skin we don't paint (any thread). */
    public static int[] clothes(java.util.List<com.noirm.wear.Worn> worn) {
        return SkinPaint.clothes(new Portrait().dress(worn, com.noirm.client.wear.WearTextures::crestOnSkin), SkinComposer::part);
    }

    /** Forgets the part images (resource reload). */
    static synchronized void clear() {
        PARTS.clear();
        SkinPaint.clear();
    }

    /**
     * Colours a gray tint-layer value: gray 128 is the base colour, every 40 levels one shading
     * step (the same rule as pixlib.tint / tone in the Python generators).
     */
    public static int tint(int rgb, int grayValue) {
        double k = (grayValue - 128) / 40.0;
        int r = tone((rgb >> 16) & 0xFF, k);
        int g = tone((rgb >> 8) & 0xFF, k);
        int b = tone(rgb & 0xFF, k);
        return (r << 16) | (g << 8) | b;
    }

    private static int tone(int v, double k) {
        if (k >= 0) {
            return Math.min(255, (int) (v * (1 + 0.13 * k) + 14 * k));
        }
        return Math.max(0, (int) (v * (1 + 0.2 * k)));
    }

    /** Sends ARGB pixels into the texture that is bound. */
    private static void send(int[] argb, int x, int y, int w, int h) {
        if (sending == null || sending.capacity() < argb.length) {
            if (sending != null) {
                MemoryUtil.memFree(sending);
            }
            sending = MemoryUtil.memAllocInt(argb.length);
        }
        sending.clear();
        sending.put(argb).flip();
        GlStateManager._pixelStore(GL11.GL_UNPACK_ROW_LENGTH, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_PIXELS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_SKIP_ROWS, 0);
        GlStateManager._pixelStore(GL11.GL_UNPACK_ALIGNMENT, 4);
        GlStateManager._texSubImage2D(GL11.GL_TEXTURE_2D, 0, x, y, w, h, GL12.GL_BGRA, GL12.GL_UNSIGNED_INT_8_8_8_8_REV, MemoryUtil.memAddress(sending));
    }

    /** A painted skin on the graphics card (made and changed on the render thread). */
    static final class Painted extends AbstractTexture {
        Painted(int[] argb) {
            TextureUtil.prepareImage(getId(), SkinPaint.SIZE, SkinPaint.SIZE);
            bind();
            send(argb, 0, 0, SkinPaint.SIZE, SkinPaint.SIZE);
        }

        /** Shows another face on it. */
        void face(int[] argb) {
            bind();
            send(argb, SkinPaint.FACE_AT, SkinPaint.FACE_AT, SkinPaint.FACE, SkinPaint.FACE);
        }

        @Override
        public void load(ResourceManager manager) {
            // painted in code, nothing to load
        }
    }
}
