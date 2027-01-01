package com.noirm.talk;

import com.google.gson.Gson;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.noirm.Noirm;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimpleJsonResourceReloadListener;
import net.minecraft.util.GsonHelper;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Everybody who can talk: {@code data/noirm/people/*.json}, written by {@code tools/talk/gen_talk.py} from the texts in {@code tools/talk/*.talk}. A person has a voice, a
 * seal and lines by topic; what they don't have themselves they say the way people of their tone do ({@code like}).
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class People {
    /** One thing to say: when it fits ({@code if}), what the body does with it, and its words ({@code talk.noirm.<person>.<id>}). */
    public record Line(String person, String id, List<String> when, String gesture) {
        public String key() {
            return "talk.noirm." + person + "." + id;
        }

        public String memory() {
            return person + "." + id;
        }

        public Component text(Object... args) {
            return Component.translatable(key(), args);
        }
    }

    /** An answer to a question of theirs: what it does to the bond, and what they'll remember. */
    public record Reply(String id, float bond, String remember) {}

    public record Ask(Line line, List<Reply> replies) {}

    /** A part of somebody's day: from this tick of it they do this. */
    public record Hour(int from, String doing) {}

    public record PupilDef(String name, String look, String tone) {}

    /** Somebody. {@code like}: whose lines they fall back on, in order. */
    public record Person(String id, String tone, float pitch, float speed, String seal, int edge, List<String> like, Map<String, List<Line>> topics, List<Ask> asks,
                         List<Hour> day, Map<String, String> holds, List<PupilDef> pupils, Map<String, Float> words, int minutes, Map<String, Float> field, Map<String, Float> gift,
                         JsonObject method) {
        public List<Line> own(String topic) {
            return topics.getOrDefault(topic, List.of());
        }

        public boolean has(String topic) {
            return !own(topic).isEmpty();
        }
    }

    private static final Person NOBODY = new Person("nobody", "plain", 1f, 1f, "人", 0x5A4028, List.of(), Map.of(), List.of(), List.of(), Map.of(), List.of(), Map.of(), 0, Map.of(),
            Map.of(), new JsonObject());
    private static Map<String, Person> all = Map.of();

    private People() {}

    public static Person get(String id) {
        return all.getOrDefault(id, NOBODY);
    }

    public static boolean known(String id) {
        return all.containsKey(id);
    }

    public static Map<String, Person> all() {
        return all;
    }

    /** Every line somebody could say on a topic: their own first, then those they fall back on. */
    public static List<Line> lines(Person person, String topic) {
        List<Line> out = new ArrayList<>(person.own(topic));
        for (String like : person.like()) {
            out.addAll(get(like).own(topic));
        }
        return out;
    }

    private static Map<String, Float> floats(JsonObject o, String key) {
        Map<String, Float> out = new LinkedHashMap<>();
        if (o.has(key)) {
            o.getAsJsonObject(key).entrySet().forEach(e -> out.put(e.getKey(), e.getValue().getAsFloat()));
        }
        return Map.copyOf(out);
    }

    private static Line line(String person, JsonObject o) {
        List<String> when = new ArrayList<>();
        if (o.has("if")) {
            o.getAsJsonArray("if").forEach(c -> when.add(c.getAsString()));
        }
        return new Line(person, o.get("id").getAsString(), List.copyOf(when), GsonHelper.getAsString(o, "do", ""));
    }

    static Person parse(String id, JsonObject o) {
        Map<String, List<Line>> topics = new HashMap<>();
        for (Map.Entry<String, JsonElement> e : GsonHelper.getAsJsonObject(o, "topics", new JsonObject()).entrySet()) {
            List<Line> lines = new ArrayList<>();
            e.getValue().getAsJsonArray().forEach(l -> lines.add(line(id, l.getAsJsonObject())));
            topics.put(e.getKey(), List.copyOf(lines));
        }
        List<Ask> asks = new ArrayList<>();
        for (JsonElement e : GsonHelper.getAsJsonArray(o, "asks", new JsonArray())) {
            JsonObject a = e.getAsJsonObject();
            List<Reply> replies = new ArrayList<>();
            a.getAsJsonArray("answers").forEach(r -> replies.add(new Reply(r.getAsJsonObject().get("id").getAsString(), GsonHelper.getAsFloat(r.getAsJsonObject(), "bond", 0f),
                    GsonHelper.getAsString(r.getAsJsonObject(), "set", ""))));
            asks.add(new Ask(line(id, a), List.copyOf(replies)));
        }
        List<Hour> day = new ArrayList<>();
        GsonHelper.getAsJsonArray(o, "day", new JsonArray()).forEach(h -> day.add(new Hour(h.getAsJsonObject().get("from").getAsInt(), h.getAsJsonObject().get("do").getAsString())));
        Map<String, String> holds = new HashMap<>();
        GsonHelper.getAsJsonObject(o, "holds", new JsonObject()).entrySet().forEach(h -> holds.put(h.getKey(), h.getValue().getAsString()));
        List<PupilDef> pupils = new ArrayList<>();
        GsonHelper.getAsJsonArray(o, "pupils", new JsonArray()).forEach(p -> pupils.add(new PupilDef(p.getAsJsonObject().get("name").getAsString(),
                GsonHelper.getAsString(p.getAsJsonObject(), "look", ""), GsonHelper.getAsString(p.getAsJsonObject(), "tone", "pupil"))));
        List<String> like = new ArrayList<>();
        GsonHelper.getAsJsonArray(o, "like", new JsonArray()).forEach(l -> like.add(l.getAsString()));
        return new Person(id, GsonHelper.getAsString(o, "tone", "plain"), GsonHelper.getAsFloat(o, "pitch", 1f), GsonHelper.getAsFloat(o, "speed", 1f),
                GsonHelper.getAsString(o, "seal", "人"), Integer.parseInt(GsonHelper.getAsString(o, "edge", "5A4028"), 16), List.copyOf(like), Map.copyOf(topics), List.copyOf(asks),
                List.copyOf(day), Map.copyOf(holds), List.copyOf(pupils), floats(o, "words"), GsonHelper.getAsInt(o, "minutes", 10), floats(o, "field"), floats(o, "gift"),
                GsonHelper.getAsJsonObject(o, "method", new JsonObject()));
    }

    @SubscribeEvent
    public static void peopleReload(AddReloadListenerEvent event) {
        event.addListener(new SimpleJsonResourceReloadListener(new Gson(), "people") {
            @Override
            protected void apply(Map<ResourceLocation, JsonElement> files, ResourceManager manager, ProfilerFiller profiler) {
                Map<String, Person> loaded = new HashMap<>();
                files.forEach((id, json) -> {
                    try {
                        loaded.put(id.getPath(), parse(id.getPath(), json.getAsJsonObject()));
                    } catch (RuntimeException e) {
                        Noirm.LOGGER.error("Invalid people file {}", id, e);
                    }
                });
                all = Map.copyOf(loaded);
                Noirm.LOGGER.info("Loaded {} people", loaded.size());
            }
        });
    }
}
