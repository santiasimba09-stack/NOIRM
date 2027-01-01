package com.noirm.master.method;

import com.noirm.Noirm;
import com.noirm.entity.MasterNinja;
import com.noirm.master.Apprentices;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.talk.Bond;
import com.noirm.talk.Boosts;
import com.noirm.talk.People;
import com.noirm.talk.Plans;
import com.noirm.talk.Talk;
import com.noirm.talk.TalkData;
import com.noirm.training.TrainingSystem;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.function.Consumer;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.GsonHelper;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Everybody teaches their own way (docs/WAVE_MASTERS_PEOPLE.md): one races you, one has you sit still while the world falls down around you, one throws stones, one hunts you.
 * Each has five steps, one a day; what it trains stands in the person's file ({@code method}). The games themselves are in {@link Games}.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Methods {
    public static final int STEPS = 5;
    /** What a step is worth: to the stat it trains, and to the bond. A lost one still taught something. */
    public static final float XP = 70f, BOND = 3f, LOST = 0.3f;
    /** From here on, with one weakness cured and a pupil's bond, they give what stays. */
    public static final int GIFT_STEP = 3;

    static final Map<String, BiFunction<ServerPlayer, MasterNinja, Game>> KINDS = Map.of("race", Games.Race::new, "still", Games.Still::new, "blind", Games.Blind::new,
            "stones", Games.Stones::new, "hide", Games.Hide::new, "tag", Games.Tag::new, "sneak", Games.Sneak::new);
    private static final Map<UUID, Game> GOING = new HashMap<>();

    private Methods() {}

    /** Something going on between a player and a master. */
    abstract static class Game {
        final ServerPlayer player;
        final MasterNinja master;
        final People.Person person;
        final int level;
        int ticks;

        Game(ServerPlayer player, MasterNinja master) {
            this.player = player;
            this.master = master;
            this.person = People.get(master.masterId().getPath());
            this.level = Math.min(STEPS, 1 + step(player, person));
        }

        /** 0: it goes on; 1: done; -1: not this time. */
        abstract int tick();

        void end() {}

        void show(String what, Object... args) {
            if (ticks % 10 == 0) {
                player.displayClientMessage(Component.translatable("talk.noirm.game." + what, args).withStyle(ChatFormatting.GOLD), true);
            }
        }
    }

    public static boolean has(People.Person person) {
        return person.method().has("kind");
    }

    public static boolean busy(MasterNinja master) {
        for (Game g : GOING.values()) {
            if (g.master == master) {
                return true;
            }
        }
        return false;
    }

    public static boolean playing(ServerPlayer player) {
        return GOING.containsKey(player.getUUID());
    }

    /** How far {@code player} has come with somebody's own way: 0 to {@link #STEPS}. */
    public static int step(ServerPlayer player, People.Person person) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        return data == null ? 0 : number(data.talk().ifKnown(person.id()), "method");
    }

    public static int number(TalkData.Memory m, String key) {
        try {
            return m == null ? 0 : Integer.parseInt(m.flags.getOrDefault(key, "0"));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    /** They offer it in the talk; {@code back}: what comes after a no. */
    public static void offer(Talk.Conversation c, MasterNinja master, Consumer<Talk.Conversation> back) {
        String kind = GsonHelper.getAsString(c.person.method(), "kind", "");
        TalkData.Memory m = c.data.talk().of(c.person.id());
        int day = (int) Apprentices.day(c.player.level());
        if (number(m, "methodday") == day + 1) {
            c.say("method.tomorrow");
            back.accept(c);
            return;
        }
        int step = number(m, "method");
        c.say(step >= STEPS ? "method.all" : step > 0 ? "method.again" : "method.what");
        if (kind.equals("quiz")) {
            Questions.ask(c, back, new ArrayList<>(), 0);
            return;
        }
        if (kind.equals("price")) {
            Questions.price(c, back);
            return;
        }
        c.ask(List.of(new Talk.Option(Plans.you("method.yes"), x -> {
            x.close();
            begin(x.player, master);
        }), new Talk.Option(Plans.you("method.no"), x -> {
            x.say("method.refused");
            back.accept(x);
        })));
    }

    /** It begins. */
    public static boolean begin(ServerPlayer player, MasterNinja master) {
        People.Person person = People.get(master.masterId().getPath());
        var kind = KINDS.get(GsonHelper.getAsString(person.method(), "kind", ""));
        if (kind == null || playing(player) || busy(master) || master.isSparring()) {
            return false;
        }
        GOING.put(player.getUUID(), kind.apply(player, master));
        Talk.remark(player, master, person, "method.begin", true);
        return true;
    }

    /** It is over; tests call it too. */
    public static void finish(ServerPlayer player, boolean won) {
        Game g = GOING.remove(player.getUUID());
        if (g == null) {
            return;
        }
        g.end();
        g.master.getNavigation().stop();
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null || !player.isAlive()) {
            return;
        }
        Talk.Conversation c = player.distanceTo(g.master) < Talk.EARSHOT ? Talk.open(player, g.master, g.person) : null;
        reward(player, data, g.person, won);
        if (c != null) {
            c.say(won ? "method.won" : "method.lost");
            gift(c);
            c.end();
        } else {
            Talk.remark(player, g.master, g.person, won ? "method.won" : "method.lost", false);
        }
    }

    /** What the day's lesson was worth. */
    static void reward(ServerPlayer player, ShinobiData data, People.Person person, boolean won) {
        TalkData.Memory m = data.talk().of(person.id());
        int today = (int) Apprentices.day(player.level());
        boolean first = number(m, "methodday") != today + 1;
        String stat = GsonHelper.getAsString(person.method(), "train", "taijutsu").toUpperCase(Locale.ROOT);
        if (won) {
            m.flags.put("method", String.valueOf(Math.min(STEPS, number(m, "method") + 1)));
            m.flags.put("methodday", String.valueOf(today + 1));
        }
        if (first) {
            TrainingSystem.grant(player, TrainingSystem.Stat.valueOf(stat), XP * (won ? 1f + 0.25f * number(m, "method") : LOST));
            if (won) {
                Bond.add(player, data, Noirm.id(person.id()), BOND);
            }
        }
        data.markDirty();
    }

    /** Is it time for the one thing that stays? They say so themselves. */
    public static void gift(Talk.Conversation c) {
        TalkData.Memory m = c.data.talk().ifKnown(c.person.id());
        if (m == null || c.person.gift().isEmpty() || c.data.talk().gifts().contains(c.person.id()) || number(m, "method") < GIFT_STEP || Plans.cures(m) < 1
                || Bond.tier(c.data, Noirm.id(c.person.id())) < Apprentices.STUDENT) {
            return;
        }
        c.say("gift");
        Boosts.give(c.player, c.data, c.person);
    }

    @SubscribeEvent
    public static void methodTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || GOING.isEmpty()) {
            return;
        }
        for (Game g : List.copyOf(GOING.values())) {
            if (!g.player.isAlive() || g.player.hasDisconnected() || !g.master.isAlive() || g.master.isRemoved() || g.player.level() != g.master.level()) {
                GOING.remove(g.player.getUUID());
                g.end();
                continue;
            }
            int r = g.tick();
            g.ticks++;
            if (r != 0) {
                finish(g.player, r > 0);
            }
        }
    }

    /** One step of a game without the clock of the server (tests). */
    public static int step(ServerPlayer player) {
        Game g = GOING.get(player.getUUID());
        if (g == null) {
            return 0;
        }
        int r = g.tick();
        g.ticks++;
        return r;
    }

    @SubscribeEvent
    public static void pebble(ProjectileImpactEvent event) {
        if (!event.getProjectile().level().isClientSide() && event.getProjectile().getPersistentData().contains(Games.Stones.PEBBLE)
                && event.getRayTraceResult() instanceof net.minecraft.world.phys.EntityHitResult hit && hit.getEntity() instanceof ServerPlayer p && GOING.get(p.getUUID()) instanceof Games.Stones s) {
            s.hits++;
        }
    }

    @SubscribeEvent
    public static void methodsStop(ServerStoppedEvent event) {
        GOING.clear();
    }
}
