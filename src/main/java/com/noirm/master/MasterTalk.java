package com.noirm.master;

import com.noirm.Noirm;
import com.noirm.combat.CombatSystem;
import com.noirm.entity.MasterNinja;
import com.noirm.master.method.Methods;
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
import java.util.List;
import java.util.Map;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * A talk with a master (docs/WAVE_MASTERS_PEOPLE.md): they greet you by what they see, ask you something now and then, and then it is your turn: what do you see when I fight,
 * teach me, spar with me, let's talk, I have a fight ahead. After a spar they come and say what they thought of it.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class MasterTalk {
    /** A day's first talk, a round fought, a story heard: a little closer each time (the four with an apprenticeship have their own count for the first). */
    public static final float DAILY = 1.5f, ROUND = 2f, STORY = 1f;
    public static final float ROUND_XP = 30f;
    /** Below this part of your health they help you up after a spar. */
    public static final float HELP_UP = 0.3f;

    private MasterTalk() {}

    public static People.Person person(MasterNinja master) {
        ResourceLocation id = master.masterId();
        return People.get(id == null ? "" : id.getPath());
    }

    /** Somebody walks up to a master and speaks. */
    public static Talk.Conversation open(ServerPlayer player, MasterNinja master) {
        People.Person person = person(master);
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        MasterDefinition def = master.definition();
        if (data == null || def == null) {
            return null;
        }
        if (Methods.busy(master)) {
            Talk.remark(player, master, person, "busy", false);
            return null;
        }
        long today = Apprentices.day(player.level());
        TalkData.Memory before = data.talk().ifKnown(person.id());
        boolean newDay = before == null || before.last != today;
        CombatSystem.setCombatMode(player, false); // hands down
        Talk.Conversation c = Talk.open(player, master, person);
        if (c == null) {
            return null;
        }
        master.life().wake();
        if (newDay && before != null && !Apprentices.isCanon(def)) {
            Bond.add(player, data, master.masterId(), DAILY);
        }
        if (c.facts.contains("first")) {
            if (person.has("meet")) {
                c.say("meet");
            } else {
                c.say(Component.translatable(def.greeting()));
            }
        } else if (c.facts.contains("plandone")) {
            c.say("hello.plandone");
        } else {
            c.say("hello");
        }
        if (!c.facts.contains("first") && newDay && question(c)) {
            return c;
        }
        menu(c);
        return c;
    }

    /** They ask you something, and remember what you said. */
    private static boolean question(Talk.Conversation c) {
        TalkData.Memory m = c.data.talk().of(c.person.id());
        List<People.Ask> open = c.person.asks().stream().filter(a -> !m.flags.containsKey(a.line().id()) && Talk.fits(a.line(), c.facts)).toList();
        if (open.isEmpty()) {
            return false;
        }
        People.Ask ask = open.get(0);
        m.flags.put(ask.line().id(), "1");
        c.speak(ask.line());
        List<Talk.Option> answers = new ArrayList<>();
        for (People.Reply r : ask.replies()) {
            String key = ask.line().key() + "." + r.id();
            answers.add(new Talk.Option(Component.translatable(key), x -> {
                x.say(Component.translatable(key + ".re", x.player.getName()));
                if (r.bond() != 0) {
                    Bond.add(x.player, x.data, Noirm.id(x.person.id()), r.bond());
                }
                int is = r.remember().indexOf('=');
                if (is > 0) {
                    m.flags.put(r.remember().substring(0, is), r.remember().substring(is + 1));
                }
                x.data.markDirty();
                menu(x);
            }));
        }
        c.ask(answers);
        return true;
    }

    private static MasterNinja master(Talk.Conversation c) {
        return (MasterNinja) c.who;
    }

    /** Your turn. */
    public static void menu(Talk.Conversation c) {
        MasterNinja master = master(c);
        TalkData talk = c.data.talk();
        List<Talk.Option> o = new ArrayList<>();
        o.add(new Talk.Option(Plans.you(talk.plan.on() && talk.plan.ready ? "done" : talk.plan.on() && talk.plan.by.equals(c.person.id()) ? "going" : "see"), x -> Plans.look(x, MasterTalk::afterLook)));
        o.add(new Talk.Option(Plans.you("teach"), MasterTalk::teach));
        boolean passed = c.data.masters().passed(master.masterId().toString());
        if (!passed) {
            o.add(new Talk.Option(Plans.you("test"), x -> test(x, master)));
        } else if (c.person.has("spar.no")) {
            if (BellTest.wants(c.player, master)) {
                o.add(new Talk.Option(Plans.you("test"), x -> test(x, master)));
            }
        } else {
            o.add(new Talk.Option(Plans.you("spar"), MasterTalk::spars));
        }
        o.add(new Talk.Option(Plans.you("talk"), x -> {
            x.say("chat");
            chat(x);
        }));
        if (Boosts.wordsLeft(c.player, talk, c.person)) {
            o.add(new Talk.Option(Plans.you("words"), x -> {
                x.say("words");
                Boosts.speakWords(x.player, x.data, x.person);
                x.end();
            }));
        }
        o.add(new Talk.Option(Plans.you("bye"), x -> {
            x.say("bye");
            x.end();
        }));
        c.ask(o);
    }

    private static void afterLook(Talk.Conversation c) {
        Methods.gift(c);
        menu(c);
    }

    private static void test(Talk.Conversation c, MasterNinja master) {
        Component blocker = MasterSystem.sparBlocker(c.player, master);
        if (blocker != null) {
            c.say("no");
            c.say(blocker);
            menu(c);
            return;
        }
        if (DiceBet.is(master)) {
            DiceBet.offer(c, MasterTalk::menu);
            return;
        }
        Talk.Conversation now = c;
        c.close();
        if (MasterSystem.startSpar(c.player, master) && master.isSparring()) {
            master.bowFirst();
            Talk.remark(c.player, master, now.person, "test.begin", true);
        }
    }

    // ------------------------------------------------------------ learning

    private static void teach(Talk.Conversation c) {
        MasterNinja master = master(c);
        c.say("teach");
        List<Talk.Option> o = new ArrayList<>();
        o.add(new Talk.Option(Plans.you("scroll"), x -> {
            x.close();
            MasterPackets.open(x.player, master);
        }));
        if (Methods.has(c.person)) {
            o.add(new Talk.Option(Plans.you("method"), x -> Methods.offer(x, master, MasterTalk::menu)));
        }
        o.add(new Talk.Option(Plans.you("back"), MasterTalk::menu));
        c.ask(o);
    }

    // ------------------------------------------------------------ a round

    private static void spars(Talk.Conversation c) {
        MasterNinja master = master(c);
        if (BellTest.wants(c.player, master)) {
            c.close();
            MasterSystem.startSpar(c.player, master);
            return;
        }
        if (c.player.getHealth() < c.player.getMaxHealth() * MasterSystem.SPAR_MIN_HEALTH) {
            c.say("spar.hurt");
            menu(c);
            return;
        }
        c.say("spar");
        List<Talk.Option> o = new ArrayList<>();
        for (MasterNinja.Round r : new MasterNinja.Round[] {MasterNinja.Round.LIGHT, MasterNinja.Round.UNTOUCHED, MasterNinja.Round.SERIOUS}) {
            o.add(new Talk.Option(Plans.you("spar." + r.name().toLowerCase(java.util.Locale.ROOT)), x -> round(x.player, master, r)));
        }
        if (c.data.talk().plan.on() && !c.data.talk().plan.ready) {
            o.add(1, new Talk.Option(Plans.you("spar.practice"), x -> round(x.player, master, MasterNinja.Round.PRACTICE)));
        }
        if (Apprentices.isCanon(master.definition())) {
            o.add(new Talk.Option(Plans.you("spar.real"), x -> {
                x.say("real");
                x.ask(List.of(new Talk.Option(Plans.you("real.yes"), y -> {
                    y.close();
                    MasterBoss.startBoss(master, y.player);
                }), new Talk.Option(Plans.you("real.no"), y -> {
                    y.say("real.no");
                    menu(y);
                })));
            }));
        }
        o.add(new Talk.Option(Plans.you("back"), MasterTalk::menu));
        c.ask(o);
    }

    /** Begins a friendly round, if both are free. */
    public static boolean round(ServerPlayer player, MasterNinja master, MasterNinja.Round kind) {
        Talk.Conversation c = Talk.of(player);
        if (c != null) {
            c.close();
        }
        if (master.isSparring() || master.mode() != MasterNinja.Mode.CALM || Methods.busy(master)) {
            return false;
        }
        master.beginRound(player, kind);
        Talk.remark(player, master, person(master), "spar.begin", true);
        return true;
    }

    /** The round is over: hands down, somebody helps you up, and then they tell you what they saw. */
    static void afterSpar(ServerPlayer player, MasterNinja master, boolean won) {
        CombatSystem.setCombatMode(player, false);
        MasterNinja.SparStats s = master.sparStats();
        MasterNinja.Round kind = master.round();
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null || master.masterId() == null) {
            return;
        }
        if (kind != MasterNinja.Round.TEST) {
            int today = (int) Apprentices.day(player.level());
            TalkData.Memory m = data.talk().of(person(master).id());
            if (Methods.number(m, "round") != today + 1) { // the day's first round counts for something
                m.flags.put("round", String.valueOf(today + 1));
                Bond.add(player, data, master.masterId(), won ? ROUND : ROUND * 0.5f);
                TrainingSystem.grant(player, kind == MasterNinja.Round.UNTOUCHED ? TrainingSystem.Stat.SPEED : TrainingSystem.Stat.TAIJUTSU, ROUND_XP * (won ? 1.5f : 1f) * (kind == MasterNinja.Round.SERIOUS ? 2f : 1f));
            }
        }
        later(player, 30, () -> comment(player, master, won, kind, s));
    }

    /** {@code run} in so many ticks, if the player is still there. */
    public static void later(ServerPlayer player, int ticks, Runnable run) {
        WAITING.add(new Later(player.level().getGameTime() + ticks, player, run));
    }

    /** Words that come a breath later. */
    private record Later(long at, ServerPlayer player, Runnable run) {}

    private static final List<Later> WAITING = new ArrayList<>();

    @SubscribeEvent
    public static void masterTalkTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || WAITING.isEmpty()) {
            return;
        }
        for (Later l : List.copyOf(WAITING)) {
            if (l.player.hasDisconnected() || l.player.level().getGameTime() >= l.at) {
                WAITING.remove(l);
                if (!l.player.hasDisconnected()) {
                    l.run.run();
                }
            }
        }
    }

    @SubscribeEvent
    public static void masterTalkStops(ServerStoppedEvent event) {
        WAITING.clear();
    }

    static void comment(ServerPlayer player, MasterNinja master, boolean won, MasterNinja.Round kind, MasterNinja.SparStats s) {
        if (!player.isAlive() || !master.isAlive() || master.isSparring() || player.distanceTo(master) > 24 || player.level() != master.level() || Talk.of(player) != null) {
            return;
        }
        if (player.distanceTo(master) > 5) {
            master.getNavigation().moveTo(player, 1.1); // they come over to you
        }
        if (player.distanceTo(master) > Talk.EARSHOT - 1) {
            Talk.remark(player, master, person(master), won ? "spar.won" : "spar.lost", false, s.landed(), s.taken());
            return;
        }
        Talk.Conversation c = Talk.open(player, master, person(master));
        if (c == null) {
            return;
        }
        if (player.getHealth() < player.getMaxHealth() * HELP_UP) {
            c.say("help");
            Talk.gesture(master, "help");
            player.setHealth(player.getMaxHealth() * 0.5f);
        }
        String what = kind == MasterNinja.Round.TEST ? "test." : kind == MasterNinja.Round.UNTOUCHED ? "untouched." : kind == MasterNinja.Round.SERIOUS ? "serious." : "spar.";
        c.say(what + (won ? "won" : "lost"), s.landed(), s.taken());
        if (kind == MasterNinja.Round.TEST) {
            if (won) {
                menu(c);
            } else {
                c.ask(List.of(new Talk.Option(Plans.you("see"), x -> Plans.look(x, MasterTalk::afterLook)), new Talk.Option(Plans.you("bye"), x -> {
                    x.say("bye");
                    x.end();
                })));
            }
            return;
        }
        c.ask(List.of(new Talk.Option(Plans.you("again"), x -> {
            if (x.player.getHealth() < x.player.getMaxHealth() * MasterSystem.SPAR_MIN_HEALTH) {
                x.say("spar.hurt");
                menu(x);
            } else {
                round(x.player, master, kind);
            }
        }), new Talk.Option(Plans.you("see"), x -> Plans.look(x, MasterTalk::afterLook)), new Talk.Option(Plans.you("thanks"), x -> {
            x.say("bye");
            x.end();
        })));
    }

    private static final Map<MasterNinja, Long> CAUGHT = com.noirm.data.BodyMaps.weak();

    /** Somebody hit a master who isn't fighting: the blow is caught, and that is all. */
    public static void struck(MasterNinja master, ServerPlayer player) {
        long now = master.level().getGameTime();
        Long last = CAUGHT.get(master);
        if (last != null && now - last < 50) {
            return;
        }
        CAUGHT.put(master, now);
        master.level().playSound(null, master.blockPosition(), net.minecraft.sounds.SoundEvents.PLAYER_ATTACK_WEAK, net.minecraft.sounds.SoundSource.NEUTRAL, 1f, 0.8f);
        Talk.face(master, player);
        People.Person person = person(master);
        if (!Talk.remark(player, master, person, master.atPeace() ? "catch" : "punch", false)) {
            player.displayClientMessage(Component.translatable("message.noirm.master.not_like_that", master.getDisplayName()), true);
        }
        Talk.gesture(master, master.atPeace() ? "open" : "shake");
    }

    // ------------------------------------------------------------ just talking

    private static void chat(Talk.Conversation c) {
        List<Talk.Option> o = new ArrayList<>();
        o.add(new Talk.Option(Plans.you("how"), x -> {
            x.say("how");
            chat(x);
        }));
        TalkData.Memory m = c.data.talk().of(c.person.id());
        List<People.Line> story = c.person.own("story");
        int told = Methods.number(m, "story");
        if (!story.isEmpty()) {
            o.add(new Talk.Option(Plans.you(told == 0 ? "story" : "story.more"), x -> {
                if (told >= story.size()) {
                    x.say("story.end");
                } else if (!Talk.fits(story.get(told), x.facts)) {
                    x.say("story.later");
                } else {
                    x.speak(story.get(told));
                    m.flags.put("story", String.valueOf(told + 1));
                    Bond.add(x.player, x.data, Noirm.id(x.person.id()), STORY);
                }
                chat(x);
            }));
        }
        o.add(new Talk.Option(Plans.you("news"), x -> {
            Component rumour = x.random().nextInt(3) == 0 ? null : MasterRoaming.rumour(x.player);
            if (rumour == null) {
                x.say("news");
            } else {
                x.say(rumour);
            }
            chat(x);
        }));
        List<String> others = MasterData.all().keySet().stream().map(ResourceLocation::getPath).filter(id -> !id.equals(c.person.id()) && !c.person.own("about:" + id).isEmpty()).sorted().toList();
        if (!others.isEmpty()) {
            String next = others.get(Math.floorMod(Methods.number(m, "about"), others.size()));
            o.add(new Talk.Option(Plans.you("about", Plans.who(next)), x -> {
                x.say("about:" + next);
                m.flags.put("about", String.valueOf(Methods.number(m, "about") + 1));
                chat(x);
            }));
        }
        if (!c.person.pupils().isEmpty()) {
            o.add(new Talk.Option(Plans.you("pupils"), x -> {
                x.say("pupils");
                chat(x);
            }));
        }
        o.add(new Talk.Option(Plans.you("back"), MasterTalk::menu));
        c.ask(o);
    }

    /** What a player's masters would say of them (used by the handbook): the plan they follow, in one line; null when there is none. */
    public static Component plan(Player player) {
        return ShinobiCapability.get(player).map(d -> d.talk().plan.on() ? (Component) Plans.asks(d.talk().plan) : null).orElse(null);
    }
}
