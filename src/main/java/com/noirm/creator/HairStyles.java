package com.noirm.creator;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.noirm.Noirm;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The hair (docs/ART_STYLE.md, "Hair"), read from {@code assets/noirm/hair/styles/<id>.json} and
 * {@code hair/fringes/<id>.json}, which {@code tools/skingen/gen_hair.py} writes. A style is a cap (how low the hair
 * grows on the scalp) and a list of {@link Lock}s: big tapered strand bundles with a ridge along their middle. The ones marked
 * {@code front} are its fringe, and a look can wear any other fringe with it ({@link #dressed}). A retired style is a small
 * file that names the style and the fringe it is drawn with now, so old saves still load.
 *
 * <p>This class has no client code, so game tests can check every style, and the server can name them. {@link HairShape}
 * turns a style into triangles, {@code client/HairLayer} draws them. Also here: what a helmet, hat, hood or mask does to the
 * hair ({@link Cover}, from {@code assets/noirm/hair/headgear.json}).
 */
public final class HairStyles {
    private static final String STYLES = "/assets/noirm/hair/styles/";
    private static final String FRINGES = "/assets/noirm/hair/fringes/";
    private static final String HEADGEAR = "/assets/noirm/hair/headgear.json";
    private static final String ATLAS = "/assets/noirm/hair/atlas.json";

    /**
     * One lock of hair, in model pixels relative to the head's pivot (the same fields as tools/skingen/hair_kit.py).
     *
     * @param pts      the middle line, x y z after one another; the game smooths it
     * @param width    how wide it is where it is widest; {@code ridge}: how proud its middle stands
     * @param segments how many pieces it is drawn in
     * @param bulge    where it is widest, 0 root to 1 tip; {@code base} and {@code tip}: how wide its ends are against that
     * @param cell     its paint, a cell of the hair atlas
     * @param swing    how freely it moves, 0 stiff to 1
     * @param up       the way it faces, or null for "away from the head" (or from {@code centre}, if there is one)
     * @param pivot    where it moves around
     * @param front    part of the fringe
     * @param shard    a thin side lock, left out when seen from far away
     */
    public record Lock(float[] pts, float width, float ridge, int segments, float bulge, float base, float tip, int cell, float swing,
                       float[] up, float[] centre, float[] pivot, boolean front, boolean shard) {
        public int points() {
            return pts.length / 3;
        }

        /** How low it reaches (y points down; the chin is at 0). */
        public float lowest() {
            float y = -40f;
            for (int i = 1; i < pts.length; i += 3) {
                y = Math.max(y, pts[i]);
            }
            return y;
        }
    }

    /** Where hair grows: how low it reaches every 15 degrees around the head, from the face over their left (90 = the top). */
    public record Line(float[] line, int tone, float lift) {
        /** The lowest angle with hair at an azimuth in degrees. */
        public float at(float azimuth) {
            float f = azimuth / 15f;
            int i = (int) Math.floor(f);
            float t = f - i;
            return line[Math.floorMod(i, 24)] * (1 - t) + line[Math.floorMod(i + 1, 24)] * t;
        }
    }

    /**
     * @param part  the painted scalp part under it ({@code ninja/parts/scalp_<part>})
     * @param cap   the flat hair under the locks, or null (shaved)
     * @param scalp the hair painted on the skin
     */
    public record Style(String id, String part, String fringe, Line cap, Line scalp, List<Lock> locks, boolean retired) {
        public boolean hangs() {
            return locks.stream().anyMatch(l -> !l.front() && l.lowest() > 1.2f);
        }
    }

    /** What a worn head piece does to the hair. */
    public enum Cover {
        /** Nothing in the way (masks, glasses). */
        NONE,
        /** A band around the head (forehead protectors): the hair is pressed in a little. */
        SQUASH,
        /** A hat or helmet: only the hair hanging below it shows. */
        CROWN,
        /** A hood: no hair at all. */
        ALL
    }

    private static final Map<String, Style> CACHE = new HashMap<>();
    private static final Map<String, List<Lock>> FRINGE_CACHE = new HashMap<>();
    private static JsonObject headgear;
    private static float[][] cells;
    private static int[] atlasSize;

    private HairStyles() {}

    /** Every style id, in the creator's order (the player's hair options, without "none"). */
    public static List<String> ids() {
        List<String> out = new ArrayList<>();
        for (int i = 0; i < PlayerLook.Slot.HAIR.size(); i++) {
            String id = PlayerLook.Slot.HAIR.option(i);
            if (!id.equals("none")) {
                out.add(id);
            }
        }
        return out;
    }

    /** True for a style new characters can pick: every one but the retired ones. */
    public static boolean listed(String id) {
        Style style = get(id);
        return style == null || !style.retired();
    }

    /** The style, or null if there's none by that id ("none", unknown or broken). */
    public static synchronized Style get(String id) {
        if (id == null || id.isEmpty() || id.equals("none")) {
            return null;
        }
        if (CACHE.containsKey(id)) {
            return CACHE.get(id);
        }
        Style style = null;
        try {
            style = read(id);
        } catch (RuntimeException e) {
            Noirm.LOGGER.warn("Could not read hair style {}", id, e);
        }
        CACHE.put(id, style);
        return style;
    }

    /** The locks of a fringe (none for "none", an unknown or a broken one). */
    public static synchronized List<Lock> fringe(String id) {
        return FRINGE_CACHE.computeIfAbsent(id, key -> {
            try {
                return readFringe(key);
            } catch (RuntimeException e) {
                Noirm.LOGGER.warn("Could not read hair fringe {}", key, e);
                return List.of();
            }
        });
    }

    /** The locks of a style worn with a fringe ("own" or empty: the one it comes with). */
    public static List<Lock> dressed(Style style, String fringe) {
        if (fringe == null || fringe.isEmpty() || fringe.equals("own")) {
            return style.locks();
        }
        List<Lock> out = new ArrayList<>();
        style.locks().stream().filter(l -> !l.front()).forEach(out::add);
        out.addAll(fringe(fringe));
        return out;
    }

    /** The painted part under the 3D hair ({@code ninja/parts/scalp_<name>}), or null for bald. */
    public static String scalp(String id) {
        Style style = get(id);
        return style == null ? null : style.part();
    }

    /** Reads a style file; throws with a reason if it's missing or malformed. */
    public static Style read(String id) {
        JsonObject json = json(STYLES + id + ".json");
        String fringe = json.get("fringe").getAsString();
        String part = json.get("part").getAsString();
        if (json.has("style")) { // a retired style: another one, with a fringe of its own
            Style now = read(json.get("style").getAsString());
            return new Style(json.get("id").getAsString(), part, fringe, now.cap(), now.scalp(), List.copyOf(dressed(now, fringe)), true);
        }
        return new Style(json.get("id").getAsString(), part, fringe, line(json, "cap"), line(json, "scalp"), locks(json), false);
    }

    /** Reads a fringe file. */
    public static List<Lock> readFringe(String id) {
        return locks(json(FRINGES + id + ".json"));
    }

    private static JsonObject json(String path) {
        try (InputStream in = HairStyles.class.getResourceAsStream(path)) {
            if (in == null) {
                throw new IllegalStateException("missing " + path);
            }
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (java.io.IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static Line line(JsonObject json, String key) {
        if (!json.has(key) || json.get(key).isJsonNull()) {
            return null;
        }
        JsonObject o = json.getAsJsonObject(key);
        return new Line(floats(o.getAsJsonArray("line")), o.get("tone").getAsInt(), o.has("h") ? o.get("h").getAsFloat() : 0f);
    }

    private static List<Lock> locks(JsonObject json) {
        List<Lock> locks = new ArrayList<>();
        for (JsonElement element : json.getAsJsonArray("locks")) {
            locks.add(lock(element.getAsJsonObject()));
        }
        return List.copyOf(locks);
    }

    private static Lock lock(JsonObject o) {
        JsonArray pts = o.getAsJsonArray("p");
        float[] p = new float[pts.size() * 3];
        for (int i = 0; i < pts.size(); i++) {
            JsonArray xyz = pts.get(i).getAsJsonArray();
            for (int k = 0; k < 3; k++) {
                p[i * 3 + k] = xyz.get(k).getAsFloat();
            }
        }
        float[] pivot = o.has("pivot") ? floats(o.getAsJsonArray("pivot")) : new float[]{p[0], p[1], p[2]};
        return new Lock(p, o.get("w").getAsFloat(), o.get("t").getAsFloat(), o.get("n").getAsInt(), o.get("b").getAsFloat(), o.get("base").getAsFloat(),
                o.get("tip").getAsFloat(), o.get("cell").getAsInt(), o.get("swing").getAsFloat(),
                o.has("up") ? floats(o.getAsJsonArray("up")) : null, o.has("c") ? floats(o.getAsJsonArray("c")) : null, pivot, o.has("front"), o.has("shard"));
    }

    private static float[] floats(JsonArray array) {
        float[] out = new float[array.size()];
        for (int i = 0; i < out.length; i++) {
            out[i] = array.get(i).getAsFloat();
        }
        return out;
    }

    /** The paint cells of the hair atlas ({@code textures/entity/hair/locks.png}): x, y, width and height in its pixels. */
    public static synchronized float[][] cells() {
        if (cells == null) {
            JsonObject json = json(ATLAS);
            JsonArray list = json.getAsJsonArray("cells");
            float[][] out = new float[list.size()][];
            for (int i = 0; i < out.length; i++) {
                out[i] = floats(list.get(i).getAsJsonArray());
            }
            atlasSize = new int[]{json.get("w").getAsInt(), json.get("h").getAsInt()};
            cells = out;
        }
        return cells;
    }

    /** The hair atlas' width and height. */
    public static int[] atlasSize() {
        cells();
        return atlasSize;
    }

    /** Everything wrong with a style (empty if it's fine): for the game tests. */
    public static List<String> problems(Style style) {
        List<String> out = new ArrayList<>();
        if (style.locks().isEmpty() && style.cap() != null) {
            out.add("no locks");
        }
        for (Line line : new Line[]{style.cap(), style.scalp()}) {
            if (line != null && line.line().length != 24) {
                out.add("a hairline needs 24 angles");
            }
        }
        if (style.scalp() == null || style.part() == null || style.part().isEmpty()) {
            out.add(style.id() + ": nothing painted on the scalp");
        }
        out.addAll(problems(style.id(), style.locks()));
        return out;
    }

    /** Everything wrong with a list of locks. */
    public static List<String> problems(String id, List<Lock> locks) {
        List<String> out = new ArrayList<>();
        if (locks.size() > 130) {
            out.add("too many locks to draw cheaply: " + locks.size());
        }
        for (int i = 0; i < locks.size(); i++) {
            Lock lock = locks.get(i);
            String at = id + " lock " + i + ": ";
            if (lock.points() < 2 || lock.points() > 12) {
                out.add(at + lock.points() + " points");
            }
            if (lock.segments() < 2 || lock.segments() > 14) {
                out.add(at + lock.segments() + " segments");
            }
            for (float v : lock.pts()) {
                if (!Float.isFinite(v) || Math.abs(v) > 24) {
                    out.add(at + "a point is out of range: " + v);
                    break;
                }
            }
            if (!(lock.width() > 0 && lock.width() < 8) || !(lock.ridge() > 0 && lock.ridge() < 4)) {
                out.add(at + "width " + lock.width() + ", ridge " + lock.ridge());
            }
            if (lock.cell() < 0 || lock.cell() >= cells().length) {
                out.add(at + "cell " + lock.cell());
            }
            if (lock.swing() < 0 || lock.swing() > 1) {
                out.add(at + "swing " + lock.swing());
            }
        }
        return out;
    }

    // ------------------------------------------------------------ head gear

    /** What the item worn on the head does to the hair (by its id, from headgear.json). */
    public static Cover cover(ItemStack head) {
        if (head.isEmpty()) {
            return Cover.NONE;
        }
        // asked every frame for everyone drawn: remembered per item
        return BY_ITEM.computeIfAbsent(head.getItem(), item -> {
            ResourceLocation key = ForgeRegistries.ITEMS.getKey(item);
            return key == null ? Cover.CROWN : cover(key);
        });
    }

    private static final Map<net.minecraft.world.item.Item, Cover> BY_ITEM = new java.util.concurrent.ConcurrentHashMap<>();

    public static synchronized Cover cover(ResourceLocation item) {
        JsonObject rules = headgear();
        String id = item.toString();
        for (Cover cover : new Cover[]{Cover.ALL, Cover.CROWN, Cover.SQUASH, Cover.NONE}) {
            JsonArray list = rules.getAsJsonArray(cover.name().toLowerCase(java.util.Locale.ROOT));
            if (list == null) {
                continue;
            }
            for (JsonElement prefix : list) {
                if (id.startsWith(prefix.getAsString())) {
                    return cover;
                }
            }
        }
        // anything else on the head (vanilla helmets, pumpkins, skulls) covers the crown
        return Cover.CROWN;
    }

    private static JsonObject headgear() {
        if (headgear == null) {
            try (InputStream in = HairStyles.class.getResourceAsStream(HEADGEAR)) {
                headgear = in == null ? new JsonObject()
                        : JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            } catch (Exception e) {
                Noirm.LOGGER.warn("Could not read {}", HEADGEAR, e);
                headgear = new JsonObject();
            }
        }
        return headgear;
    }
}
