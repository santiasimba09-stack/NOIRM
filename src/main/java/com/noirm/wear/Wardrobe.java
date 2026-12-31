package com.noirm.wear;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.noirm.Noirm;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Every garment there is, read from the mod's own file when the game starts (both sides need it: each is an item). */
public final class Wardrobe {
    private static final String FILE = "/assets/" + Noirm.MOD_ID + "/wear/wardrobe.json";
    private static Map<String, Garment> garments;

    private Wardrobe() {}

    public static Garment garment(String id) {
        return garments().get(id);
    }

    public static Collection<Garment> all() {
        return garments().values();
    }

    private static synchronized Map<String, Garment> garments() {
        if (garments == null) {
            garments = load();
        }
        return garments;
    }

    /** Reads the file again (a developer's reload). */
    public static synchronized void forget() {
        garments = null;
    }

    private static Map<String, Garment> load() {
        Map<String, Garment> out = new LinkedHashMap<>();
        try (InputStream in = Wardrobe.class.getResourceAsStream(FILE)) {
            JsonObject root = JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
            for (Map.Entry<String, JsonElement> e : root.entrySet()) {
                JsonObject o = e.getValue().getAsJsonObject();
                int[] colours = new int[3];
                JsonArray c = o.getAsJsonArray("colours");
                for (int i = 0; i < 3; i++) {
                    colours[i] = Integer.parseInt(c.get(Math.min(i, c.size() - 1)).getAsString().substring(1), 16);
                }
                Set<String> hides = new HashSet<>();
                if (o.has("hides")) {
                    o.getAsJsonArray("hides").forEach(h -> hides.add(h.getAsString()));
                }
                out.put(e.getKey(), new Garment(e.getKey(), WearSlot.valueOf(o.get("slot").getAsString().toUpperCase(Locale.ROOT)), colours, letters(o, "skin"),
                        letters(o, "mesh"), o.has("sleeve") ? o.get("sleeve").getAsFloat() : 0f, o.has("leg") ? o.get("leg").getAsFloat() : 0f, Set.copyOf(hides)));
            }
        } catch (Exception e) {
            throw new IllegalStateException("Could not read " + FILE, e);
        }
        return out;
    }

    private static String letters(JsonObject o, String key) {
        StringBuilder out = new StringBuilder();
        if (o.has(key)) {
            o.getAsJsonArray(key).forEach(c -> out.append(c.getAsString()));
        }
        return out.toString();
    }
}
