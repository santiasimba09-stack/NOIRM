package com.noirm.client.wear;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.noirm.Noirm;
import net.minecraft.client.Minecraft;

import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The part of a garment that stands off the body ({@code assets/noirm/wear/mesh/<id>.json}): quads on the body's bones, in model pixels. A limb's
 * pieces are written once, x counted from the body's side outward, and worn on both sides.
 */
final class GarmentMesh {
    static final GarmentMesh EMPTY = new GarmentMesh(List.of());
    private static final Map<String, GarmentMesh> LOADED = new HashMap<>();

    enum Bone { BODY, HEAD, ARMS, RARM, LARM, LEGS, RLEG, LLEG }

    /**
     * @param points  x, y, z of each corner, four to a quad
     * @param normals the same, smooth where two quads meet at less than a right angle
     * @param uv      u, v of each corner
     * @param rigid   the height whose bend it follows as a stiff piece, or NaN: it bends like cloth
     */
    record Piece(Bone bone, float[] points, float[] normals, float[] uv, float rigid) {}

    final List<Piece> pieces;

    private GarmentMesh(List<Piece> pieces) {
        this.pieces = pieces;
    }

    static GarmentMesh of(String id) {
        return LOADED.computeIfAbsent(id, GarmentMesh::load);
    }

    static void clear() {
        LOADED.clear();
    }

    private static GarmentMesh load(String id) {
        try (Reader in = Minecraft.getInstance().getResourceManager().openAsReader(Noirm.id("wear/mesh/" + id + ".json"))) {
            List<Piece> pieces = new ArrayList<>();
            for (JsonElement e : JsonParser.parseReader(in).getAsJsonObject().getAsJsonArray("parts")) {
                JsonObject o = e.getAsJsonObject();
                float[] p = floats(o.getAsJsonArray("p"));
                pieces.add(new Piece(Bone.valueOf(o.get("bone").getAsString().toUpperCase(java.util.Locale.ROOT)), p, normals(p), floats(o.getAsJsonArray("t")),
                        o.has("rigid") ? o.get("rigid").getAsFloat() : Float.NaN));
            }
            return new GarmentMesh(pieces);
        } catch (Exception e) {
            Noirm.LOGGER.warn("Could not read the garment mesh {}", id, e);
            return EMPTY;
        }
    }

    private static float[] floats(JsonArray a) {
        float[] out = new float[a.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = a.get(i).getAsFloat();
        }
        return out;
    }

    private static float[] normals(float[] p) {
        int quads = p.length / 12;
        float[][] flat = new float[quads][];
        Map<Long, List<Integer>> meet = new HashMap<>();
        for (int q = 0; q < quads; q++) {
            int a = q * 12;
            // across the two diagonals
            float ax = p[a + 6] - p[a], ay = p[a + 7] - p[a + 1], az = p[a + 8] - p[a + 2];
            float bx = p[a + 9] - p[a + 3], by = p[a + 10] - p[a + 4], bz = p[a + 11] - p[a + 5];
            float x = ay * bz - az * by, y = az * bx - ax * bz, z = ax * by - ay * bx;
            float l = Math.max(1e-6f, (float) Math.sqrt(x * x + y * y + z * z));
            flat[q] = new float[] {-x / l, -y / l, -z / l}; // corners run clockwise seen from outside
            for (int c = 0; c < 4; c++) {
                meet.computeIfAbsent(place(p, a + c * 3), k -> new ArrayList<>()).add(q);
            }
        }
        float[] out = new float[p.length];
        for (int q = 0; q < quads; q++) {
            for (int c = 0; c < 4; c++) {
                int i = q * 12 + c * 3;
                float x = 0, y = 0, z = 0;
                for (int other : meet.get(place(p, i))) {
                    float[] n = flat[other];
                    if (n[0] * flat[q][0] + n[1] * flat[q][1] + n[2] * flat[q][2] > 0.45f) {
                        x += n[0];
                        y += n[1];
                        z += n[2];
                    }
                }
                float l = Math.max(1e-6f, (float) Math.sqrt(x * x + y * y + z * z));
                out[i] = x / l;
                out[i + 1] = y / l;
                out[i + 2] = z / l;
            }
        }
        return out;
    }

    private static long place(float[] p, int i) {
        return (long) Math.round((p[i] + 40f) * 100f) << 40 | (long) Math.round((p[i + 1] + 40f) * 100f) << 20 | Math.round((p[i + 2] + 40f) * 100f);
    }
}
