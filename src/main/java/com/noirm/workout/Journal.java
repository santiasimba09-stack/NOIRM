package com.noirm.workout;

import com.noirm.network.NoirmNetwork;
import com.noirm.workout.Exercise.Kind;
import java.util.List;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.player.Player;

/** What gets written down: days in a row, records, the daily set, a promise to yourself. */
public final class Journal {
    /** The daily set: push-ups, sit-ups, squats, and blocks run. */
    public static final int[] DAILY = {100, 100, 100, 1500};
    /** One day off in this many keeps a streak. */
    public static final int REST_EVERY = 7;
    /** Days a promise may take. */
    public static final int VOW_DAYS = 5;
    /** A whole streak counts this many days. */
    private static final int MOST = 1000;

    private Journal() {}

    /** The journal opens: the land's records and the crew, which only the server knows. */
    static void pages(ServerPlayer player) {
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        net.minecraft.nbt.ListTag land = new net.minecraft.nbt.ListTag(), crew = new net.minecraft.nbt.ListTag();
        Records.of(player.serverLevel()).held().forEach((key, h) -> {
            net.minecraft.nbt.CompoundTag one = new net.minecraft.nbt.CompoundTag();
            one.putString("key", key);
            one.putString("who", h.who());
            one.putFloat("value", h.value());
            one.putBoolean("mine", h.player() && h.who().equals(player.getScoreboardName()));
            land.add(one);
        });
        for (com.noirm.entity.SparringNinja n : com.noirm.ally.CrewPackets.loaded(player)) {
            net.minecraft.nbt.CompoundTag one = new net.minecraft.nbt.CompoundTag();
            one.putInt("id", n.getId());
            one.putString("name", n.getDisplayName().getString());
            one.putString("plan", n.allyState().plan);
            crew.add(one);
        }
        tag.put("land", land);
        tag.put("crew", crew);
        tag.putString("skip", Montage.refuses(player) == null ? "" : net.minecraft.network.chat.Component.Serializer.toJson(Montage.refuses(player)));
        NoirmNetwork.sendToPlayer(player, new GymPackets.Pages(tag));
    }

    /** The day in the game, from its clock. */
    public static long day(Player player) {
        return player.level().getDayTime() / Body.DAY;
    }

    /** A repetition (or a stretch of road or water) was done. */
    static void trained(Player player, Body body, Exercise e, float kilos, float total) {
        body.add("reps_" + e.id(), 1);
        int slot = switch (e.id()) {
            case "pushup", "pushup_one" -> 0;
            case "situp" -> 1;
            case "squat", "front_squat", "back_squat" -> 2;
            default -> -1;
        };
        if (slot >= 0) {
            daily(player, body, slot, 1);
        }
        if (body.vowGoal > 0 && body.vow.equals(e.id())) {
            vowed(player, body, 1);
        }
        Programme.did(player, body, e);
        came(player, body);
    }

    /** They trained today: the streak, being in shape. */
    static void came(Player player, Body body) {
        long today = day(player);
        if (body.lastDay == today) {
            return;
        }
        long missed = body.lastDay < 0 ? 0 : today - body.lastDay - 1;
        if (body.lastDay >= 0 && missed > 0 && missed + body.restDays <= 1) {
            body.restDays += (int) missed; // the one day off
        } else if (missed > 0) {
            body.streak = 0;
            body.restDays = 0;
        }
        body.streak = Math.min(MOST, body.streak + 1);
        if (body.streak % REST_EVERY == 0) {
            body.restDays = 0;
        }
        body.bestStreak = Math.max(body.bestStreak, body.streak);
        body.shape = Math.min(1f, body.shape + 0.25f); // it comes back quickly
        body.lastDay = today;
        body.touch();
        if (body.streak >= 3) {
            player.displayClientMessage(Component.translatable("message.noirm.gym.streak", body.streak).withStyle(ChatFormatting.GOLD), false);
        }
    }

    /** Part of the daily set done. */
    static void daily(Player player, Body body, int slot, int much) {
        long today = day(player);
        if (body.todayDay != today) {
            if (body.todayDay >= 0 && today - body.todayDay > 1) {
                body.dailyStreak = 0;
            }
            java.util.Arrays.fill(body.today, 0);
            body.todayDay = today;
        }
        boolean was = done(body);
        body.today[slot] += much;
        body.touch();
        if (!body.daily || was || !done(body)) {
            return;
        }
        body.dailyStreak++;
        int days = body.dailyStreak;
        player.displayClientMessage(Component.translatable("message.noirm.gym.daily_done", days).withStyle(ChatFormatting.GOLD), false);
        Gains.work(player, "strength", 40f);
        Gains.work(player, "stamina", 40f);
        Gains.work(player, "speed", 25f);
        if (player.level() instanceof ServerLevel level) {
            Workouts.golden(level, player, 40);
        }
        if (days == 10 || days == 30 || days == 100) {
            for (Walls.Of of : Walls.Of.values()) {
                Walls.feat(player, of);
            }
            player.displayClientMessage(Component.translatable("message.noirm.gym.daily_" + days).withStyle(ChatFormatting.YELLOW, ChatFormatting.ITALIC), false);
        }
    }

    public static boolean done(Body body) {
        for (int i = 0; i < DAILY.length; i++) {
            if (body.today[i] < DAILY[i]) {
                return false;
            }
        }
        return true;
    }

    /** A set (or run, or swim) is over: was it a best? */
    static void finished(Player player, Body body, Workouts.Session s) {
        Exercise e = s.exercise;
        if (e.kind() == Kind.REPS && s.kilos > 0f) {
            boolean first = body.record("kg_" + e.id()) <= 0f; // the very first one is only noted down
            if (body.best("kg_" + e.id(), s.kilos) && !first) {
                record(player, "kg_" + e.id(), s.kilos);
            }
        } else if (e.inWater() && s.metres > 30f) {
            boolean first = body.record("swim_far") <= 0f;
            if (body.best("swim_far", Math.round(s.metres)) && !first) {
                record(player, "swim_far", Math.round(s.metres));
            }
        } else if (s.best > 2 && e.kind() != Kind.STROKE && s.best > body.record("reps_" + e.id())) {
            boolean first = body.record("reps_" + e.id()) <= 0f;
            body.best("reps_" + e.id(), s.best);
            if (s.best >= 10 && !first) {
                record(player, "reps_" + e.id(), s.best);
            }
        }
    }

    /** A record in words: "120 kg", "3200 m", "80". */
    public static String told(String key, float value) {
        if (key.startsWith("reps_") || key.equals("wooden_man")) {
            return "x" + Math.round(value);
        }
        return key.endsWith("_far") || key.endsWith("_high") || key.endsWith("_deep") ? Math.round(value) + " m" : LiftEntity.kilos(value);
    }

    /** A new best, on the screen of whoever made it ("kg_press", "thrown", "run_fast"...). */
    public static void record(Player player, String key, float value) {
        if (player instanceof ServerPlayer server) {
            NoirmNetwork.sendToPlayer(server, new GymPackets.Moment("record", key, List.of(new Gains.Grew(key, 0f, value))));
            player.level().playSound(null, player.blockPosition(), SoundEvents.NOTE_BLOCK_BASEDRUM.value(), SoundSource.PLAYERS, 1.4f, 0.6f);
        }
        Records.offer(player, key, value);
    }

    /** "{@code goal} of {@code what} before the week is over, or it all starts again." */
    static void vow(ServerPlayer player, Body body, String what, int goal) {
        if (body.vowGoal > 0 || Exercise.get(what) == null || goal < 20 || goal > 5000) {
            return;
        }
        body.vow = what;
        body.vowGoal = goal;
        body.vowDone = 0;
        body.vowDay = day(player);
        body.touch();
        player.displayClientMessage(Component.translatable("message.noirm.gym.vow", goal, Exercise.get(what).label(), VOW_DAYS).withStyle(ChatFormatting.GOLD), false);
    }

    private static void vowed(Player player, Body body, int n) {
        body.vowDone += n;
        if (body.vowDone < body.vowGoal) {
            return;
        }
        Exercise e = Exercise.get(body.vow);
        float worth = Math.min(150f, body.vowGoal * 0.25f);
        for (var part : e.parts().entrySet()) {
            Gains.work(player, part.getKey().key(), worth * part.getValue());
        }
        Gains.work(player, "willpower", worth * 0.5f);
        body.streak = Math.min(MOST, body.streak + 2);
        body.add("vows", 1);
        body.vowGoal = body.vowDone = 0;
        body.vow = "";
        player.displayClientMessage(Component.translatable("message.noirm.gym.vow_kept").withStyle(ChatFormatting.GOLD), false);
        if (player.level() instanceof ServerLevel level) {
            Workouts.golden(level, player, 40);
        }
    }

    /** A new day: promises that ran out, and a body that did nothing for five days. */
    static void newDay(Player player, Body body) {
        body.page();
        if (player instanceof ServerPlayer server) {
            Programme.today(server, body);
        }
        long today = day(player);
        if (body.vowGoal > 0 && today - body.vowDay > VOW_DAYS) {
            body.vowGoal = body.vowDone = 0;
            body.vow = "";
            body.streak = 0;
            player.displayClientMessage(Component.translatable("message.noirm.gym.vow_broken").withStyle(ChatFormatting.RED), false);
        }
        if (body.lastDay >= 0 && today - body.lastDay > 5) {
            body.shape = Math.max(0f, body.shape - 0.2f);
        }
        body.touch();
    }
}
