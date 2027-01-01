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
    /** Every garment is painted on a picture this large, and uses about a twentieth of it. */
    static final int WIDE = 512, HIGH = 768;
    static final GarmentMesh EMPTY = new GarmentMesh(List.of());
    private static final Map<String, GarmentMesh> LOADED = new java.util.concurrent.ConcurrentHashMap<>();

    enum Bone { BODY, HEAD, ARMS, RARM, LARM, LEGS, RLEG, LLEG }

    /**
     * @param points  x, y, z of each corner, four to a quad
     * @param normals the same, smooth where two quads meet at less than a right angle
     * @param uv      u, v of each corner
     * @param rigid   the height whose bend it follows as a stiff piece, or NaN: it bends like cloth
     */
    record Piece(Bone bone, float[] points, float[] normals, float[] uv, float rigid) {}

    final List<Piece> pieces;

    /** The parts of its picture that are on it: from x, y, how wide, how high, and where they go on the small one that is kept. */
    final List<int[]> islands;
    /** How large the small one is. */
    final int wide, high;

    private GarmentMesh(List<Piece> whole) {
        islands = islands(whole);
        int[] size = pack(islands);
        wide = size[0];
        high = size[1];
        pieces = new ArrayList<>();
        for (Piece piece : whole) {
            float[] t = piece.uv(), to = new float[t.length];
            for (int q = 0; q < t.length; q += 8) {
                int[] on = on(islands, t, q);
                for (int c = q; c < q + 8; c += 2) {
                    to[c] = (t[c] * WIDE - on[0] + on[4]) / wide;
                    to[c + 1] = (t[c + 1] * HIGH - on[1] + on[5]) / high;
                }
            }
            pieces.add(new Piece(piece.bone(), piece.points(), piece.normals(), to, piece.rigid()));
        }
    }

    /** What the quad at {@code q} covers of the picture, two pixels wider all round: x, y, width, height. */
    private static int[] covers(float[] t, int q) {
        float x0 = 9, y0 = 9, x1 = -9, y1 = -9;
        for (int c = q; c < q + 8; c += 2) {
            x0 = Math.min(x0, t[c]);
            x1 = Math.max(x1, t[c]);
            y0 = Math.min(y0, t[c + 1]);
            y1 = Math.max(y1, t[c + 1]);
        }
        int x = Math.max(0, (int) Math.floor(x0 * WIDE) - 2), y = Math.max(0, (int) Math.floor(y0 * HIGH) - 2);
        return new int[] {x, y, Math.min(WIDE, (int) Math.ceil(x1 * WIDE) + 2) - x, Math.min(HIGH, (int) Math.ceil(y1 * HIGH) + 2) - y, 0, 0};
    }

    private static List<int[]> islands(List<Piece> pieces) {
        List<int[]> out = new ArrayList<>();
        for (Piece piece : pieces) {
            for (int q = 0; q < piece.uv().length; q += 8) {
                int[] add = covers(piece.uv(), q);
                for (boolean grown = true; grown; ) { // one that touches another becomes one with it
                    grown = false;
                    for (int i = out.size() - 1; i >= 0; i--) {
                        int[] o = out.get(i);
                        if (o[0] < add[0] + add[2] && add[0] < o[0] + o[2] && o[1] < add[1] + add[3] && add[1] < o[1] + o[3]) {
                            out.remove(i);
                            int x = Math.min(o[0], add[0]), y = Math.min(o[1], add[1]);
                            add = new int[] {x, y, Math.max(o[0] + o[2], add[0] + add[2]) - x, Math.max(o[1] + o[3], add[1] + add[3]) - y, 0, 0};
                            grown = true;
                        }
                    }
                }
                out.add(add);
            }
        }
        return out;
    }

    private static int[] on(List<int[]> islands, float[] t, int q) {
        int[] c = covers(t, q);
        for (int[] o : islands) {
            if (c[0] >= o[0] && c[1] >= o[1] && c[0] + c[2] <= o[0] + o[2] && c[1] + c[3] <= o[1] + o[3]) {
                return o;
            }
        }
        throw new IllegalStateException();
    }

    /** Lays them side by side, the tallest first, in the width that takes least room. */
    private static int[] pack(List<int[]> islands) {
        islands.sort(java.util.Comparator.comparingInt((int[] o) -> -o[3]).thenComparingInt(o -> -o[2]));
        int least = Integer.MAX_VALUE, best = WIDE, widest = islands.stream().mapToInt(o -> o[2]).max().orElse(1);
        for (int wide = widest; wide <= WIDE; wide += 16) {
            int area = lay(islands, wide) * wide;
            if (area < least) {
                least = area;
                best = wide;
            }
        }
        return new int[] {best, Math.max(1, lay(islands, best))};
    }

    private static int lay(List<int[]> islands, int wide) {
        int x = 0, y = 0, row = 0;
        for (int[] o : islands) {
            if (x + o[2] > wide) {
                x = 0;
                y += row;
                row = 0;
            }
            o[4] = x;
            o[5] = y;
            x += o[2];
            row = Math.max(row, o[3]);
        }
        return y + row;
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
