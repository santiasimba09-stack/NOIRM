package com.noirm.client.giant;

import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.VertexBuffer;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.noirm.Noirm;
import net.minecraft.client.Minecraft;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.DataInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPInputStream;

/**
 * The giant's body: smooth pieces hung on bones, written by {@code tools/giantgen/gen_giant.py}. Lengths are blocks here
 * (the generator's pixels / 16). Each bone keeps one buffer a layer (1 cage, 2 skeleton, 3 guardian and its weapons, 4 legs,
 * 5 colossus) on the graphics card; {@link Rig} says where the bones are.
 */
public final class GiantMesh {
    public static final int LAYERS = 5;
    private static final ResourceLocation FILE = Noirm.id("models/giant/kagemori.bin"), HUSK = Noirm.id("models/giant/utsuro.bin");
    private static GiantMesh loaded, husk;

    public final String[] names;
    final int[] parent;
    /** x y z of each bone's joint. */
    final float[] pivot;
    /** Buffers by layer (1-based), then bone; null where a bone has nothing in that layer. */
    final VertexBuffer[][] parts;
    /** x y z of the place on each bone's weapon or limb farthest from its joint. */
    final float[] tip;
    private final Map<String, Integer> index = new HashMap<>();

    private GiantMesh(String[] names, int[] parent, float[] pivot) {
        this.names = names;
        this.parent = parent;
        this.pivot = pivot;
        this.parts = new VertexBuffer[LAYERS + 1][names.length];
        this.tip = pivot.clone();
        for (int i = 0; i < names.length; i++) {
            index.put(names[i], i);
        }
    }

    /** Null until the resources are in (or if the file is broken). */
    public static GiantMesh get() {
        return loaded;
    }

    /** The body of Utsuro, the Hollow ({@code tools/giantgen/gen_utsuro.py}): layer 1 the husk, layer 2 loose pieces round nothing. */
    public static GiantMesh husk() {
        return husk;
    }

    public int bone(String name) {
        Integer i = index.get(name);
        if (i == null) {
            throw new IllegalArgumentException("the giant has no bone " + name);
        }
        return i;
    }

    public boolean has(String name) {
        return index.containsKey(name);
    }

    /** What {@code bone} holds of {@code layer}, or null. */
    public VertexBuffer part(int layer, int bone) {
        return parts[layer][bone];
    }

    /** Where {@code bone}'s joint is at rest: axis 0 x, 1 y, 2 z, in blocks. */
    public float pivotOf(int bone, int axis) {
        return pivot[bone * 3 + axis];
    }

    private static GiantMesh read(ResourceManager resources, ResourceLocation file) throws IOException {
        try (DataInputStream in = new DataInputStream(new java.io.BufferedInputStream(new GZIPInputStream(resources.open(file)), 1 << 16))) {
            byte[] magic = in.readNBytes(4);
            if (!"NGM1".equals(new String(magic, java.nio.charset.StandardCharsets.US_ASCII))) {
                throw new IOException("not a giant: " + file);
            }
            int n = in.readUnsignedShort();
            String[] names = new String[n];
            int[] parent = new int[n];
            float[] pivot = new float[n * 3];
            for (int i = 0; i < n; i++) {
                names[i] = in.readUTF();
                parent[i] = in.readShort();
                for (int k = 0; k < 3; k++) {
                    pivot[i * 3 + k] = in.readFloat() / 16f;
                }
            }
            GiantMesh mesh = new GiantMesh(names, parent, pivot);
            Map<Integer, List<Piece>> pieces = new LinkedHashMap<>();
            int grids = in.readInt();
            for (int g = 0; g < grids; g++) {
                int bone = in.readUnsignedShort(), layer = in.readUnsignedByte(), rows = in.readUnsignedShort(), cols = in.readUnsignedShort();
                boolean flip = in.readUnsignedByte() != 0;
                pieces.computeIfAbsent(layer * 4096 + bone, k -> new ArrayList<>()).add(new Piece(rows, cols, flip, in.readNBytes(rows * cols * Piece.VERTEX)));
            }
            pieces.forEach((key, list) -> mesh.parts[key / 4096][key % 4096] = buffer(list));
            pieces.forEach((key, list) -> list.forEach(p -> p.farthest(mesh, key % 4096)));
            VertexBuffer.unbind();
            return mesh;
        }
    }

    private static VertexBuffer buffer(List<Piece> pieces) {
        int quads = 0;
        for (Piece p : pieces) {
            quads += (p.rows - 1) * (p.cols - 1);
        }
        BufferBuilder out = new BufferBuilder(quads * 4 * DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL.getVertexSize() + 64);
        out.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_TEX_COLOR_NORMAL);
        for (Piece p : pieces) {
            for (int r = 0; r < p.rows - 1; r++) {
                for (int c = 0; c < p.cols - 1; c++) {
                    int a = r * p.cols + c, b = a + 1, d = a + p.cols, e = d + 1;
                    p.put(out, a);
                    p.put(out, p.flip ? d : b);
                    p.put(out, e);
                    p.put(out, p.flip ? b : d);
                }
            }
        }
        VertexBuffer buffer = new VertexBuffer(VertexBuffer.Usage.STATIC);
        buffer.bind();
        buffer.upload(out.end());
        return buffer;
    }

    private void close() {
        for (VertexBuffer[] layer : parts) {
            for (VertexBuffer part : layer) {
                if (part != null) {
                    part.close();
                }
            }
        }
    }

    /** A grid of places as the file keeps it. */
    private record Piece(int rows, int cols, boolean flip, byte[] raw) {
        static final int VERTEX = 16;

        void put(BufferBuilder out, int i) {
            int o = i * VERTEX;
            out.vertex(s16(o) / 1024f, s16(o + 2) / 1024f, s16(o + 4) / 1024f)
                    .uv((raw[o + 9] & 0xFF) / 255f, ((raw[o + 10] & 0xFF) << 8 | raw[o + 11] & 0xFF) / 64f)
                    .color(raw[o + 12] & 0xFF, raw[o + 13] & 0xFF, raw[o + 14] & 0xFF, raw[o + 15] & 0xFF)
                    .normal(raw[o + 6] / 127f, raw[o + 7] / 127f, raw[o + 8] / 127f)
                    .endVertex();
        }

        void farthest(GiantMesh mesh, int bone) {
            int b = bone * 3;
            for (int i = 0; i < rows * cols; i++) {
                int o = i * VERTEX;
                float x = s16(o) / 1024f, y = s16(o + 2) / 1024f, z = s16(o + 4) / 1024f;
                if (far(mesh.pivot, b, x, y, z) > far(mesh.pivot, b, mesh.tip[b], mesh.tip[b + 1], mesh.tip[b + 2])) {
                    mesh.tip[b] = x;
                    mesh.tip[b + 1] = y;
                    mesh.tip[b + 2] = z;
                }
            }
        }

        private static float far(float[] from, int b, float x, float y, float z) {
            return (x - from[b]) * (x - from[b]) + (y - from[b + 1]) * (y - from[b + 1]) + (z - from[b + 2]) * (z - from[b + 2]);
        }

        private short s16(int o) {
            return (short) ((raw[o] & 0xFF) << 8 | raw[o + 1] & 0xFF);
        }
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
    public static final class GiantMeshRegistration {
        private GiantMeshRegistration() {}

        @SubscribeEvent
        public static void registerGiantMesh(RegisterClientReloadListenersEvent event) {
            event.registerReloadListener((ResourceManagerReloadListener) resources -> {
                loaded = again(resources, FILE, loaded);
                husk = again(resources, HUSK, husk);
            });
        }
    
        private static GiantMesh again(ResourceManager resources, ResourceLocation file, GiantMesh old) {
            try {
                GiantMesh mesh = read(resources, file);
                if (old != null) {
                    old.close();
                }
                return mesh;
            } catch (IOException | RuntimeException e) {
                Noirm.LOGGER.error("Could not read the giant's body {}", file, e);
                return old;
            }
        }
    }
}
