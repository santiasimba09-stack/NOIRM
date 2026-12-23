package com.noirm.living;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.mojang.serialization.Codec;
import com.mojang.serialization.Dynamic;
import com.mojang.serialization.JsonOps;
import com.noirm.Noirm;
import com.noirm.data.CodecJsonLoader;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.Map;
import java.util.TreeMap;

/**
 * The living world's data ({@code data/noirm/living/}, docs/WAVE_UNIQUE.md "Part B as built"): {@code tuning.json}
 * (every number), {@code eras/*.json} (the Seven Swordsmen generations) {@code origins/*.json} and {@code named/*.json}. Read as plain
 * JSON so a missing key falls back to the default in code ({@link #num}); reloaded by {@code /reload}.
 */
public final class LivingData {
    /** JSON in, JSON out (we read fields ourselves, with defaults). */
    static final Codec<JsonElement> JSON = Codec.PASSTHROUGH.xmap(d -> d.convert(JsonOps.INSTANCE).getValue(),
            j -> new Dynamic<>(JsonOps.INSTANCE, j));

    private static JsonObject tuning = new JsonObject();
    private static Map<String, JsonObject> eras = Map.of();
    private static Map<String, JsonObject> origins = Map.of();
    private static Map<String, JsonObject> named = Map.of();

    private LivingData() {}

    static void accept(Map<ResourceLocation, JsonElement> files) {
        JsonObject t = new JsonObject();
        Map<String, JsonObject> e = new TreeMap<>(), o = new TreeMap<>(), n = new TreeMap<>();
        files.forEach((id, json) -> {
            if (!id.getNamespace().equals(Noirm.MOD_ID) || !json.isJsonObject()) {
                return;
            }
            String path = id.getPath();
            if (path.equals("tuning")) {
                json.getAsJsonObject().entrySet().forEach(en -> t.add(en.getKey(), en.getValue()));
            } else if (path.startsWith("eras/")) {
                e.put(path.substring(5), json.getAsJsonObject());
            } else if (path.startsWith("origins/")) {
                o.put(path.substring(8), json.getAsJsonObject());
            } else if (path.startsWith("named/")) {
                n.put(path.substring(6), json.getAsJsonObject());
            }
        });
        tuning = t;
        eras = Map.copyOf(e);
        origins = Map.copyOf(o);
        named = Map.copyOf(n);
    }

    /** The whole tuning file (read only). */
    public static JsonObject tuning() {
        return tuning;
    }

    public static Map<String, JsonObject> eras() {
        return eras;
    }

    public static Map<String, JsonObject> origins() {
        return origins;
    }

    /** People canon knows by name who walk the world ({@code named/*.json}). */
    public static Map<String, JsonObject> named() {
        return named;
    }

    /** A number from {@code tuning.json}: {@code "section.key"} ({@code fallback} when missing or not a number). */
    public static float num(String path, float fallback) {
        JsonElement el = find(path);
        try {
            return el != null && el.isJsonPrimitive() ? el.getAsFloat() : fallback;
        } catch (NumberFormatException | UnsupportedOperationException ex) {
            return fallback;
        }
    }

    public static int integer(String path, int fallback) {
        return Math.round(num(path, fallback));
    }

    public static boolean flag(String path, boolean fallback) {
        JsonElement el = find(path);
        return el != null && el.isJsonPrimitive() && el.getAsJsonPrimitive().isBoolean() ? el.getAsBoolean() : fallback;
    }

    private static JsonElement find(String path) {
        JsonElement at = tuning;
        for (String part : path.split("\\.")) {
            if (at == null || !at.isJsonObject()) {
                return null;
            }
            at = at.getAsJsonObject().get(part);
        }
        return at;
    }

    // ---------------------------------------------------------------- small JSON helpers for eras and origins

    public static String str(JsonObject o, String key, String fallback) {
        JsonElement el = o == null ? null : o.get(key);
        return el != null && el.isJsonPrimitive() ? el.getAsString() : fallback;
    }

    public static float num(JsonObject o, String key, float fallback) {
        JsonElement el = o == null ? null : o.get(key);
        try {
            return el != null && el.isJsonPrimitive() ? el.getAsFloat() : fallback;
        } catch (NumberFormatException ex) {
            return fallback;
        }
    }

    public static JsonArray arr(JsonObject o, String key) {
        JsonElement el = o == null ? null : o.get(key);
        return el != null && el.isJsonArray() ? el.getAsJsonArray() : new JsonArray();
    }

    public static JsonObject obj(JsonObject o, String key) {
        JsonElement el = o == null ? null : o.get(key);
        return el != null && el.isJsonObject() ? el.getAsJsonObject() : new JsonObject();
    }

    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
    public static final class LivingDataLoader {
        private LivingDataLoader() {}

        @SubscribeEvent
        public static void addReloadListeners(AddReloadListenerEvent event) {
            event.addListener(new CodecJsonLoader<>("living", JSON, LivingData::accept));
        }
    }
}
