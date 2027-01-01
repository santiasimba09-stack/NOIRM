package com.noirm.client.speed;

import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.blaze3d.platform.TextureUtil;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.noirm.Noirm;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.AbstractTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;

import java.util.ArrayList;
import java.util.List;

/**
 * Large shared pictures on the graphics card that hold many small ones: hair in every colour, clothes as they are worn. Everybody who is drawn
 * from the same one is drawn in the same go, and nothing of it stays in the game's own memory. Render thread only.
 */
public final class Sheet {
    private static final int SIZE = 2048, STEP = 16;
    private static final List<Page> PAGES = new ArrayList<>();
    private static int counter;

    private Sheet() {}

    /** A small picture's place on a shared one. */
    public static final class Spot {
        /** The shared picture. */
        public final ResourceLocation texture;
        /** Where its left top corner is, and how large it is, as parts of the shared picture. */
        public final float u, v, w, h;
        private final Page page;
        private final Shelf shelf;
        private final int x, wide;
        private boolean gone;

        private Spot(Page page, Shelf shelf, int x, int wide, int w, int h) {
            this.page = page;
            this.shelf = shelf;
            this.x = x;
            this.wide = wide;
            texture = page.id;
            u = x / (float) SIZE;
            v = shelf.y / (float) SIZE;
            this.w = w / (float) SIZE;
            this.h = h / (float) SIZE;
        }

        /** Sends part of a picture ({@code sx sy w h}) to ({@code dx dy}) in this place. */
        public void put(NativeImage from, int sx, int sy, int dx, int dy, int w, int h) {
            page.bind();
            from.upload(0, x + dx, shelf.y + dy, sx, sy, w, h, false, false);
        }

        /** Gives the place back. */
        public void free() {
            if (!gone) {
                gone = true;
                shelf.free(x, wide);
            }
        }

        /** Whoever writes corners by himself, with the small picture's own u and v. */
        public VertexConsumer over(VertexConsumer out) {
            return new Over(out, this);
        }
    }

    /** A whole picture on the sheet; it is let go of after. */
    public static Spot keep(NativeImage image) {
        Spot spot = take(image.getWidth(), image.getHeight());
        spot.put(image, 0, 0, 0, 0, image.getWidth(), image.getHeight());
        image.close();
        return spot;
    }

    /** A free place of this size, at most {@value #SIZE} each way. What was there before is still to be seen until it is written over. */
    public static Spot take(int w, int h) {
        int wide = round(w), high = round(h);
        for (Page page : PAGES) {
            Spot spot = page.take(wide, high, w, h);
            if (spot != null) {
                return spot;
            }
        }
        Page page = new Page();
        PAGES.add(page);
        return page.take(wide, high, w, h);
    }

    /** How many shared pictures there are (16 MB on the card each). */
    public static int pages() {
        return PAGES.size();
    }

    private static int round(int size) {
        return Math.max(1, (size + STEP - 1) / STEP) * STEP;
    }

    private static final class Page extends AbstractTexture {
        final ResourceLocation id = Noirm.id("dynamic/sheet_" + counter++);
        final List<Shelf> shelves = new ArrayList<>();
        int used;

        Page() {
            TextureUtil.prepareImage(getId(), SIZE, SIZE);
            Minecraft.getInstance().getTextureManager().register(id, this);
        }

        /** On the lowest shelf it fits on without wasting more than a third, or a new one. */
        Spot take(int wide, int high, int w, int h) {
            Shelf best = null;
            int at = -1;
            for (Shelf shelf : shelves) {
                if (shelf.high >= high && (shelf.high * 2 <= high * 3 || shelf.empty()) && (best == null || shelf.high < best.high)) {
                    int x = shelf.find(wide);
                    if (x >= 0) {
                        best = shelf;
                        at = x;
                    }
                }
            }
            if (best == null) {
                if (used + high > SIZE) {
                    return null;
                }
                best = new Shelf(used, high);
                used += high;
                shelves.add(best);
                at = 0;
            }
            best.fill(at, wide);
            return new Spot(this, best, at, wide, w, h);
        }

        @Override
        public void load(ResourceManager manager) {}
    }

    /** A strip of a page, in steps of {@value #STEP} pixels. */
    private static final class Shelf {
        final int y, high;
        private final java.util.BitSet taken = new java.util.BitSet(SIZE / STEP);

        Shelf(int y, int high) {
            this.y = y;
            this.high = high;
        }

        boolean empty() {
            return taken.isEmpty();
        }

        int find(int wide) {
            int need = wide / STEP;
            for (int from = taken.nextClearBit(0); from + need <= SIZE / STEP; ) {
                int end = taken.nextSetBit(from);
                if (end < 0 || end - from >= need) {
                    return from * STEP;
                }
                from = taken.nextClearBit(end);
            }
            return -1;
        }

        void fill(int x, int wide) {
            taken.set(x / STEP, (x + wide) / STEP);
        }

        void free(int x, int wide) {
            taken.clear(x / STEP, (x + wide) / STEP);
        }
    }

    private record Over(VertexConsumer out, Spot spot) implements VertexConsumer {
        @Override
        public VertexConsumer vertex(double x, double y, double z) {
            out.vertex(x, y, z);
            return this;
        }

        @Override
        public VertexConsumer color(int r, int g, int b, int a) {
            out.color(r, g, b, a);
            return this;
        }

        @Override
        public VertexConsumer uv(float u, float v) {
            out.uv(spot.u + u * spot.w, spot.v + v * spot.h);
            return this;
        }

        @Override
        public VertexConsumer overlayCoords(int u, int v) {
            out.overlayCoords(u, v);
            return this;
        }

        @Override
        public VertexConsumer uv2(int u, int v) {
            out.uv2(u, v);
            return this;
        }

        @Override
        public VertexConsumer normal(float x, float y, float z) {
            out.normal(x, y, z);
            return this;
        }

        @Override
        public void endVertex() {
            out.endVertex();
        }

        @Override
        public void vertex(float x, float y, float z, float r, float g, float b, float a, float u, float v, int overlay, int light, float nx, float ny, float nz) {
            out.vertex(x, y, z, r, g, b, a, spot.u + u * spot.w, spot.v + v * spot.h, overlay, light, nx, ny, nz);
        }

        @Override
        public void defaultColor(int r, int g, int b, int a) {
            out.defaultColor(r, g, b, a);
        }

        @Override
        public void unsetDefaultColor() {
            out.unsetDefaultColor();
        }
    }
}
