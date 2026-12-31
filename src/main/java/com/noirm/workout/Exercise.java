package com.noirm.workout;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.noirm.Noirm;
import com.noirm.training.Skills;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.Collections;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;

/**
 * One exercise ({@code data/noirm/exercise/exercises.json}, read when the game starts, on both sides): how it is done, what it asks of the body and what it
 * trains. Its movement is {@code player_animation/gym_<id>.json}, drawn by phase: 0 is the start of a repetition, 0.5 the bottom, 1 the start again.
 */
public record Exercise(String id, String group, Kind kind, int pace, float mult, float body, Load load, float stamina, Map<String, Float> train, Map<Part, Float> parts,
                       Map<Part, Integer> need, String harder, float speed) {
    /** REPS: down and up; HOLD: stay there; BEAT: a steady beat; STROKE: arm by arm through the water. */
    public enum Kind { REPS, HOLD, BEAT, STROKE }

    /** Where a weight goes: nowhere, in both hands, in one, across the back or shoulders, or on the end of a shaft. */
    public enum Load { NONE, TWO, ONE, BACK, SHAFT }

    /** The four parts of a body that grow, tire and ache by themselves. */
    public enum Part {
        ARMS, LEGS, CORE, LUNGS;

        public String key() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }

        public Component label() {
            return Component.translatable("body.noirm." + key());
        }
    }

    private static final String FILE = "/data/" + Noirm.MOD_ID + "/exercise/exercises.json";
    private static Map<String, Exercise> all;

    public static synchronized Map<String, Exercise> all() {
        if (all == null) {
            Map<String, Exercise> read = new LinkedHashMap<>();
            try (var in = new InputStreamReader(Exercise.class.getResourceAsStream(FILE), StandardCharsets.UTF_8)) {
                for (Map.Entry<String, JsonElement> e : JsonParser.parseReader(in).getAsJsonObject().entrySet()) {
                    read.put(e.getKey(), parse(e.getKey(), e.getValue().getAsJsonObject()));
                }
            } catch (Exception e) {
                throw new IllegalStateException("Can't read " + FILE, e);
            }
            all = Collections.unmodifiableMap(read);
        }
        return all;
    }

    /** Null when there is no such exercise. */
    public static Exercise get(String id) {
        return id == null ? null : all().get(id);
    }

    public static Collection<Exercise> group(String group) {
        return all().values().stream().filter(e -> e.group.equals(group)).toList();
    }

    private static Exercise parse(String id, JsonObject o) {
        Map<String, Float> train = new LinkedHashMap<>();
        o.getAsJsonObject("train").entrySet().forEach(e -> train.put(e.getKey(), e.getValue().getAsFloat()));
        for (String key : train.keySet()) {
            if (Skills.Skill.byKey(key) == null && !"speed taijutsu vitality durability reserves control willpower".contains(key)) {
                throw new IllegalArgumentException(id + " trains something unknown: " + key);
            }
        }
        Map<Part, Float> parts = new EnumMap<>(Part.class);
        o.getAsJsonObject("parts").entrySet().forEach(e -> parts.put(part(e.getKey()), e.getValue().getAsFloat()));
        Map<Part, Integer> need = new EnumMap<>(Part.class);
        if (o.has("need")) {
            o.getAsJsonObject("need").entrySet().forEach(e -> need.put(part(e.getKey()), e.getValue().getAsInt()));
        }
        return new Exercise(id, o.get("group").getAsString(), Kind.valueOf(up(o, "kind")), o.get("pace").getAsInt(), o.get("mult").getAsFloat(), o.get("body").getAsFloat(),
                Load.valueOf(up(o, "load")), o.get("stamina").getAsFloat(), Collections.unmodifiableMap(train), Collections.unmodifiableMap(parts), Collections.unmodifiableMap(need),
                o.has("harder") ? o.get("harder").getAsString() : "", o.has("speed") ? o.get("speed").getAsFloat() : 1f);
    }

    private static String up(JsonObject o, String key) {
        return o.get(key).getAsString().toUpperCase(java.util.Locale.ROOT);
    }

    private static Part part(String key) {
        return Part.valueOf(key.toUpperCase(java.util.Locale.ROOT));
    }

    public ResourceLocation animation() {
        return Noirm.id("gym_" + id);
    }

    public Component label() {
        return Component.translatable("exercise.noirm." + id);
    }

    public boolean inWater() {
        return group.equals("water");
    }
}
