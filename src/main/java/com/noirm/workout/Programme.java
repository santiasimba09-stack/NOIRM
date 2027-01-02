package com.noirm.workout;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.noirm.Noirm;
import com.noirm.master.Apprentices;
import com.noirm.entity.MasterNinja;
import com.noirm.player.ShinobiCapability;
import com.noirm.workout.Exercise.Part;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.ChatFormatting;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.registries.ForgeRegistries;

/**
 * A master's own training ({@code data/noirm/exercise/programmes.json}): so many days, one to four sessions a day at their hour, each with things to do that grow with the
 * body and with every day. A missed day costs one. At the end a wall falls, the hands know the master's style better, and there may be a present.
 */
public record Programme(String id, int days, int aDay, List<Map<String, Integer>> sessions, ResourceLocation style, String wall, ResourceLocation gift, Map<String, Float> train) {
    /** With the master near, everything is worth this much more; what belongs to the session as well. */
    public static final float NEAR = 0.3f, ON_PLAN = 0.2f;
    /** Every day asks for this much more than the first. */
    public static final float GROWS = 0.03f;
    /** Each session finished is worth this much of a master's word, and the whole programme this much, for each of its values. */
    public static final float SESSION = 18f, WHOLE = 45f;
    private static final String FILE = "/data/" + Noirm.MOD_ID + "/exercise/programmes.json";
    private static Map<String, Programme> all;

    /** Where somebody is with it (in {@link Body}). */
    public static final class Going {
        public String id = "";
        /** Days done, the session of today that comes next, and the days let slip. */
        public int day, session, missed;
        /** The game day this counts for. */
        public long date = -1;
        public final Map<String, Integer> did = new LinkedHashMap<>();

        public Programme programme() {
            return get(id);
        }

        CompoundTag save() {
            CompoundTag t = new CompoundTag(), d = new CompoundTag();
            t.putString("id", id);
            t.putIntArray("at", new int[] {day, session, missed});
            t.putLong("date", date);
            did.forEach(d::putInt);
            t.put("did", d);
            return t;
        }

        void load(CompoundTag t) {
            id = t.getString("id");
            int[] at = java.util.Arrays.copyOf(t.getIntArray("at"), 3);
            day = at[0];
            session = at[1];
            missed = at[2];
            date = t.contains("date") ? t.getLong("date") : -1;
            did.clear();
            CompoundTag d = t.getCompound("did");
            d.getAllKeys().forEach(k -> did.put(k, d.getInt(k)));
            if (get(id) == null) {
                id = "";
            }
        }
    }

    public static synchronized Map<String, Programme> all() {
        if (all == null) {
            Map<String, Programme> read = new LinkedHashMap<>();
            try (var in = new InputStreamReader(Programme.class.getResourceAsStream(FILE), StandardCharsets.UTF_8)) {
                JsonParser.parseReader(in).getAsJsonObject().entrySet().forEach(e -> read.put(e.getKey(), parse(e.getKey(), e.getValue().getAsJsonObject())));
            } catch (Exception e) {
                throw new IllegalStateException("Can't read " + FILE, e);
            }
            all = Collections.unmodifiableMap(read);
        }
        return all;
    }

    public static Programme get(String id) {
        return id == null || id.isEmpty() ? null : all().get(id);
    }

    private static Programme parse(String id, JsonObject o) {
        List<Map<String, Integer>> sessions = new ArrayList<>();
        o.getAsJsonArray("sessions").forEach(s -> {
            Map<String, Integer> one = new LinkedHashMap<>();
            s.getAsJsonObject().entrySet().forEach(e -> one.put(e.getKey(), e.getValue().getAsInt()));
            sessions.add(one);
        });
        Map<String, Float> train = new LinkedHashMap<>();
        o.getAsJsonObject("train").entrySet().forEach(e -> train.put(e.getKey(), e.getValue().getAsFloat()));
        return new Programme(id, o.get("days").getAsInt(), Mth.clamp(o.get("a_day").getAsInt(), 1, 4), sessions, o.has("style") ? new ResourceLocation(o.get("style").getAsString()) : null,
                o.get("wall").getAsString(), o.has("gift") ? new ResourceLocation(o.get("gift").getAsString()) : null, train);
    }

    public Component label() {
        return Component.translatable("master.noirm." + id);
    }

    // ------------------------------------------------------------ what is asked

    /** The session number {@code n} of day {@code day}, for this body. */
    public Map<String, Integer> asks(Body body, int day, int n) {
        Map<String, Integer> out = new LinkedHashMap<>();
        float level = 0f;
        for (Part p : Part.values()) {
            level += body.level(p) / Part.values().length;
        }
        float much = Mth.clamp(0.45f + level / 45f, 0.6f, 4f) * (1f + GROWS * day) * (body.easy() ? 0.5f : 1f);
        sessions.get((day * aDay + n) % sessions.size()).forEach((what, base) ->
                out.put(what, base <= 5 ? base : Math.max(5, Math.round(base * much / 5f) * 5)));
        return out;
    }

    /** The hour of the day (in ticks) from which a session can be done: dawn, late morning, afternoon, dusk. */
    public int from(int n) {
        return aDay == 1 ? 0 : n * 12000 / aDay;
    }

    /** "Push-ups" for a key of a session. */
    public static Component word(String key) {
        Exercise e = Exercise.get(key);
        return key.startsWith("mind_") ? Component.translatable("mind.noirm." + key.substring(5)) : e != null && !key.equals("tree_run") ? e.label() : Component.translatable("programme.noirm.do." + key);
    }

    public static boolean metres(String key) {
        return key.equals("run") || key.equals("handwalk");
    }

    // ------------------------------------------------------------ on it

    public static void begin(ServerPlayer player, String id) {
        Body body = Body.of(player);
        Programme p = get(id);
        if (body == null || p == null || !body.programme.id.isEmpty()) {
            return;
        }
        Going g = body.programme;
        g.id = id;
        g.day = g.session = g.missed = 0;
        g.did.clear();
        g.date = Journal.day(player);
        // whoever comes late in the day begins with what is left of it
        body.touch();
        player.sendSystemMessage(Component.translatable("programme.noirm.begin." + (p.aDay >= 3 ? "hard" : "calm"), p.label(), p.days, p.aDay).withStyle(ChatFormatting.GOLD));
        tells(player, body);
    }

    public static void quit(ServerPlayer player) {
        Body body = Body.of(player);
        if (body != null && !body.programme.id.isEmpty()) {
            player.sendSystemMessage(Component.translatable("programme.noirm.quit", body.programme.programme().label()).withStyle(ChatFormatting.GRAY));
            body.programme.id = "";
            body.programme.did.clear();
            body.touch();
        }
    }

    /** What comes next, in the chat. */
    static void tells(ServerPlayer player, Body body) {
        Going g = body.programme;
        Programme p = g.programme();
        if (p == null || g.session >= p.aDay) {
            return;
        }
        MutableComponent list = Component.empty();
        p.asks(body, g.day, g.session).forEach((what, n) -> list.append(list.getSiblings().isEmpty() ? "" : ", ").append(word(what)).append(" " + n + (metres(what) ? " m" : "")));
        player.sendSystemMessage(Component.translatable("programme.noirm.next", g.day + 1, p.days, g.session + 1, p.aDay, list).withStyle(ChatFormatting.YELLOW));
    }

    /** Can the next session be done at this hour? */
    public static boolean open(Player player, Going g) {
        Programme p = g.programme();
        return p != null && g.date == Journal.day(player) && g.session < p.aDay && player.level().getDayTime() % Body.DAY >= p.from(g.session);
    }

    /** Something was done: does the session ask for it? */
    static void did(Player player, Body body, String what, int n) {
        com.noirm.talk.FightEye.note(player, what, n);
        Going g = body.programme;
        if (g.id.isEmpty() || !(player instanceof ServerPlayer server)) {
            return;
        }
        today(server, body);
        if (!open(player, g)) {
            return;
        }
        Map<String, Integer> asks = g.programme().asks(body, g.day, g.session);
        Integer goal = asks.get(what);
        if (goal == null) {
            return;
        }
        int before = g.did.getOrDefault(what, 0), now = Math.min(goal, before + n);
        if (now == before) {
            return;
        }
        g.did.put(what, now);
        body.touch();
        if (near(player, g.id) != null && now / 25 != before / 25 && player.getRandom().nextInt(2) == 0) {
            say(server, g, "shout." + player.getRandom().nextInt(6));
        }
        if (now == goal) {
            player.displayClientMessage(Component.translatable("programme.noirm.part_done", word(what), goal).withStyle(ChatFormatting.GOLD), true);
        }
        if (asks.entrySet().stream().allMatch(e -> g.did.getOrDefault(e.getKey(), 0) >= e.getValue())) {
            sessionDone(server, body);
        }
    }

    /** An exercise's repetition, by every name a session may call it. */
    static void did(Player player, Body body, Exercise e) {
        if (body.programme.id.isEmpty() && !com.noirm.player.ShinobiCapability.get(player).map(d -> d.talk().plan.on()).orElse(false)) {
            return;
        }
        String as = switch (e.id()) {
            case "pushup_one" -> "pushup";
            case "front_squat", "back_squat" -> "squat";
            default -> e.id();
        };
        did(player, body, as, 1);
        if (e.group().equals("weight")) {
            did(player, body, "weight", 1);
        } else if (e.inWater()) {
            did(player, body, "swim", 1);
        }
    }

    private static void sessionDone(ServerPlayer player, Body body) {
        Going g = body.programme;
        Programme p = g.programme();
        g.did.clear();
        g.session++;
        p.train.forEach((key, share) -> Gains.work(player, key, SESSION * share));
        Workouts.golden(player.serverLevel(), player, 30);
        player.level().playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_BASEDRUM.value(), SoundSource.PLAYERS, 1.5f, 0.55f);
        if (g.session < p.aDay) {
            player.sendSystemMessage(Component.translatable("programme.noirm.session_done", g.session, p.aDay, Component.translatable("programme.noirm.hour." + p.from(g.session) / 3000)).withStyle(ChatFormatting.GOLD));
            return;
        }
        g.day++;
        g.missed = 0;
        ShinobiCapability.get(player).ifPresent(d -> Apprentices.addBond(player, d, Noirm.id(p.id), 1.5f));
        if (g.day >= p.days) {
            finish(player, body);
        } else {
            player.sendSystemMessage(Component.translatable("programme.noirm.day_done", g.day, p.days).withStyle(ChatFormatting.GOLD));
        }
    }

    /** All its days are done. */
    static void finish(ServerPlayer player, Body body) {
        Programme p = body.programme.programme();
        body.programme.id = "";
        body.programme.did.clear();
        body.add("programme_" + p.id, 1);
        p.train.forEach((key, share) -> Gains.give(player, key, WHOLE * p.days * share * 0.5f));
        for (Walls.Of of : Walls.Of.values()) {
            if (of.name().equalsIgnoreCase(p.wall)) {
                Walls.feat(player, of);
            }
        }
        if (p.style != null) {
            com.noirm.combat.StyleSkill.practise(player, p.style, 60f);
        }
        ShinobiCapability.get(player).ifPresent(d -> Apprentices.addBond(player, d, Noirm.id(p.id), 20f));
        Item gift = p.gift == null ? null : ForgeRegistries.ITEMS.getValue(p.gift);
        if (gift != null && gift != net.minecraft.world.item.Items.AIR && body.count("programme_" + p.id) == 1) {
            ItemStack stack = new ItemStack(gift);
            if (!player.addItem(stack)) {
                player.drop(stack, false);
            }
            player.sendSystemMessage(Component.translatable("programme.noirm.gift", p.label(), new ItemStack(gift).getHoverName()).withStyle(ChatFormatting.LIGHT_PURPLE));
        }
        player.sendSystemMessage(Component.translatable("programme.noirm.finished", p.days, p.label()).withStyle(ChatFormatting.GOLD, ChatFormatting.BOLD));
        player.level().playSound(null, player.blockPosition(), SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.8f, 0.9f);
        Workouts.golden(player.serverLevel(), player, 80);
        body.touch();
    }

    /** The day it counts for: a day let slip costs one. */
    static void today(ServerPlayer player, Body body) {
        Going g = body.programme;
        Programme p = g.programme();
        long today = Journal.day(player);
        if (p == null || g.date == today) {
            return;
        }
        boolean whole = g.session >= p.aDay;
        int slipped = (int) Math.min(100, Math.max(0, today - g.date - 1)) + (whole ? 0 : 1);
        g.date = today;
        g.session = 0;
        g.did.clear();
        if (slipped > 0) {
            g.missed += slipped;
            g.day = Math.max(0, g.day - slipped);
            player.sendSystemMessage(Component.translatable("programme.noirm.slipped", p.label(), g.day).withStyle(ChatFormatting.RED));
        }
        body.touch();
        tells(player, body);
    }

    // ------------------------------------------------------------ the master

    /** Their master, when close by. */
    public static MasterNinja near(Player player, String id) {
        for (MasterNinja m : player.level().getEntitiesOfClass(MasterNinja.class, player.getBoundingBox().inflate(20, 8, 20))) {
            if (m.masterId() != null && m.masterId().getPath().equals(id)) {
                return m;
            }
        }
        return null;
    }

    private static void say(ServerPlayer player, Going g, String line) {
        player.sendSystemMessage(Component.translatable("programme.noirm.says", g.programme().label(), Component.translatable("programme.noirm." + line)).withStyle(ChatFormatting.GREEN));
    }

    /** What it adds to a repetition. */
    static float teaches(Player player, Body body, Exercise e) {
        Going g = body.programme;
        Programme p = g.programme();
        if (p == null || g.session >= p.aDay) {
            return 0f;
        }
        Map<String, Integer> asks = p.sessions.get((g.day * p.aDay + g.session) % p.sessions.size());
        boolean on = asks.containsKey(e.id()) || asks.containsKey("weight") && e.group().equals("weight") || asks.containsKey("swim") && e.inWater();
        return on ? ON_PLAN + (near(player, g.id) != null ? NEAR : 0f) : 0f;
    }

    /** The work of {@code days} days at once, by what it trains: for the days that pass in a scene ({@link Montage}). */
    Map<String, Float> work(Body body, int days) {
        Map<String, Float> out = new LinkedHashMap<>();
        for (int d = 0; d < days; d++) {
            for (int n = 0; n < aDay; n++) {
                asks(body, body.programme.day + d, n).forEach((what, much) -> {
                    Exercise e = Exercise.get(what.equals("weight") ? "press" : what.equals("swim") ? "crawl" : what);
                    if (e == null || what.equals("tree_run") || e.train().isEmpty()) {
                        out.merge(what.startsWith("mind_") ? "perception" : "control", 8f * Math.min(4, much), Float::sum);
                        return;
                    }
                    float worth = (metres(what) ? much / 4.5f * 1.2f : much * 1.9f);
                    e.train().forEach((key, share) -> out.merge(key, worth * share * 0.6f, Float::sum));
                    e.parts().forEach((part, share) -> out.merge(part.key(), worth * share * 0.6f, Float::sum));
                });
                train.forEach((key, share) -> out.merge(key, SESSION * share, Float::sum));
            }
        }
        return out;
    }
}
