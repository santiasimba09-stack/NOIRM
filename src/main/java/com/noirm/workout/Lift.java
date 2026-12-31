package com.noirm.workout;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.noirm.Noirm;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.util.Mth;

/**
 * A kind of thing to lift ({@code assets/noirm/gym/lifts.json}, written by {@code tools/weapongen/lifts.py}): its model and how much it weighs at the size it is
 * drawn. Sizes in pixels from where the hands hold it.
 */
public record Lift(String id, String model, float base, float up, float down, float front, float wide) {
    private static final String FILE = "/assets/" + Noirm.MOD_ID + "/gym/lifts.json";
    private static Map<String, Lift> all;

    public static synchronized Map<String, Lift> all() {
        if (all == null) {
            Map<String, Lift> read = new LinkedHashMap<>();
            try (var in = new InputStreamReader(Lift.class.getResourceAsStream(FILE), StandardCharsets.UTF_8)) {
                for (Map.Entry<String, JsonElement> e : JsonParser.parseReader(in).getAsJsonObject().entrySet()) {
                    JsonObject o = e.getValue().getAsJsonObject();
                    read.put(e.getKey(), new Lift(e.getKey(), o.get("model").getAsString(), o.get("base").getAsFloat(), o.get("up").getAsFloat(), o.get("down").getAsFloat(),
                            o.get("front").getAsFloat(), o.get("wide").getAsFloat()));
                }
            } catch (Exception e) {
                throw new IllegalStateException("Can't read " + FILE, e);
            }
            all = Collections.unmodifiableMap(read);
        }
        return all;
    }

    public static Lift get(String id) {
        return id == null ? null : all().get(id);
    }

    /** How much larger than drawn it is with this many kilos: the same stuff, so by the cube root. */
    public float size(float kilos) {
        return base <= 0f ? 1f : Mth.clamp((float) Math.cbrt(kilos / base), 0.6f, 6f);
    }
}
