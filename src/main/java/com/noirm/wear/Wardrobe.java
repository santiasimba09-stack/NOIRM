package com.noirm.wear;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.noirm.Noirm;
import com.noirm.gear.Drapes;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Every garment there is, read from the mod's own files when the game starts (both sides need them: many are items). */
public final class Wardrobe {
    private static final String FILE = "/assets/" + Noirm.MOD_ID + "/wear/wardrobe.json", LOOKS = "/assets/" + Noirm.MOD_ID + "/wear/looks.json";
    private static Map<String, Garment> garments;
    private static Map<String, Look> looks;

    /** How an item looks when it is worn: where it goes, and the garments it is made of. */
    public record Look(WearSlot slot, List<Worn> garments) {}

    private Wardrobe() {}

    public static Garment garment(String id) {
        return garments().get(id);
    }

    public static Collection<Garment> all() {
        return garments().values();
    }

    /** The look of one of the mod's items by its id (without "noirm:"), or null. */
    public static synchronized Look look(String item) {
        if (looks == null) {
            looks = loadLooks();
        }
        return looks.get(item);
    }

    public static synchronized Map<String, Look> looks() {
        look("");
        return looks;
    }

    private static synchronized Map<String, Garment> garments() {
        if (garments == null) {
            garments = load();
        }
        return garments;
    }

    /** Reads the files again (a developer's reload). */
    public static synchronized void forget() {
        garments = null;
        looks = null;
    }

    private static JsonObject read(String file) throws Exception {
        try (InputStream in = Wardrobe.class.getResourceAsStream(file)) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        }
    }

    private static Map<String, Garment> load() {
        Map<String, Garment> out = new LinkedHashMap<>();
        try {
            for (Map.Entry<String, JsonElement> e : read(FILE).entrySet()) {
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
                List<Drapes.Part> drapes = new ArrayList<>();
                if (o.has("drapes")) {
                    o.getAsJsonArray("drapes").forEach(d -> drapes.add(Drapes.parse(e.getKey(), d.getAsJsonObject())));
                }
                List<String> cloth = new ArrayList<>();
                if (o.has("drape")) {
                    o.getAsJsonArray("drape").forEach(d -> cloth.add(d.getAsString()));
                }
                List<Garment.Place> crests = new ArrayList<>();
                if (o.has("crests")) {
                    o.getAsJsonArray("crests").forEach(k -> {
                        JsonArray a = k.getAsJsonArray();
                        crests.add(new Garment.Place(a.get(0).getAsInt(), a.get(1).getAsString(), a.get(2).getAsFloat(), a.get(3).getAsFloat(), a.get(4).getAsFloat(), a.get(5).getAsFloat()));
                    });
                }
                out.put(e.getKey(), new Garment(e.getKey(), slot(o), colours, letters(o, "skin"), letters(o, "mesh"), List.copyOf(cloth), List.copyOf(drapes),
                        o.has("sleeve") ? o.get("sleeve").getAsFloat() : 0f, o.has("leg") ? o.get("leg").getAsFloat() : 0f, Set.copyOf(hides), List.copyOf(crests),
                        o.has("item") && o.get("item").getAsBoolean(), o.has("price") ? o.get("price").getAsInt() : 60, o.has("glow")));
            }
        } catch (Exception e) {
            throw new IllegalStateException("Could not read " + FILE, e);
        }
        return out;
    }

    private static Map<String, Look> loadLooks() {
        Map<String, Look> out = new LinkedHashMap<>();
        for (Garment g : garments().values()) {
            if (g.item()) {
                out.put(g.id(), new Look(g.slot(), List.of(Worn.of(g))));
            }
        }
        try {
            for (Map.Entry<String, JsonElement> e : read(LOOKS).entrySet()) {
                JsonObject o = e.getValue().getAsJsonObject();
                List<Worn> worn = new ArrayList<>();
                o.getAsJsonArray("wear").forEach(w -> {
                    Worn one = Worn.parse(w.getAsString());
                    if (one == null) {
                        throw new IllegalStateException(e.getKey() + " wears " + w + ", which there is not");
                    }
                    worn.add(one);
                });
                out.put(e.getKey(), new Look(slot(o), List.copyOf(worn)));
            }
        } catch (Exception e) {
            throw new IllegalStateException("Could not read " + LOOKS, e);
        }
        return out;
    }

    private static WearSlot slot(JsonObject o) {
        return WearSlot.valueOf(o.get("slot").getAsString().toUpperCase(Locale.ROOT));
    }

    private static String letters(JsonObject o, String key) {
        StringBuilder out = new StringBuilder();
        if (o.has(key)) {
            o.getAsJsonArray(key).forEach(c -> out.append(c.getAsString()));
        }
        return out.toString();
    }
}
