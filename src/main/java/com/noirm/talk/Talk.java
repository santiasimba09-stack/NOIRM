package com.noirm.talk;

import com.noirm.Noirm;
import com.noirm.combat.CombatEffects;
import com.noirm.master.Apprentices;
import com.noirm.network.NoirmNetwork;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingDamageEvent;
import net.minecraftforge.event.entity.player.PlayerEvent;
import net.minecraftforge.event.server.ServerStoppedEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/**
 * Talking (docs/WAVE_MASTERS_PEOPLE.md). Somebody says something, page after page, you answer, and so on until one of you has had enough. The box beside their head is the
 * client's ({@code client/talk/TalkBox}); what is said and what an answer does is decided here. The world goes on meanwhile: a blow, or {@link #EARSHOT} blocks, ends it.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
public final class Talk {
    public static final double EARSHOT = 8;
    /** Nobody is asked to read more answers than this. */
    public static final int MOST_ANSWERS = 6;

    /** An answer and what it leads to. */
    public record Option(Component text, Consumer<Conversation> then) {}

    private static final Map<UUID, Conversation> TALKS = new HashMap<>();
    private static int count;

    private Talk() {}

    /** One talk between a player and somebody. */
    public static final class Conversation {
        public final ServerPlayer player;
        public final LivingEntity who;
        public final People.Person person;
        public final ShinobiData data;
        /** What they can notice about you, when the talk began. */
        public final Set<String> facts;
        private int id;
        private final List<Component> pages = new ArrayList<>();
        private List<Option> options = List.of();
        private Runnable onEnd = () -> {};
        /** Somebody has read the last page and nothing more comes. */
        private long quietUntil;
        private boolean sent, over;
        /** The last answer came before they had finished speaking. */
        public boolean cut;
        private boolean minded;

        private Conversation(ServerPlayer player, LivingEntity who, People.Person person, ShinobiData data) {
            this.player = player;
            this.who = who;
            this.person = person;
            this.data = data;
            this.facts = TalkFacts.of(player, who, person, data);
        }

        public RandomSource random() {
            return player.getRandom();
        }

        /** They say this (a page of its own). */
        public Conversation say(Component text) {
            pages.add(text);
            return this;
        }

        /** They say what fits best on a topic; nothing when they have nothing to say about it. */
        public Conversation say(String topic, Object... args) {
            People.Line line = pick(topic);
            if (line != null) {
                speak(line, args);
            }
            return this;
        }

        public Conversation speak(People.Line line, Object... args) {
            data.talk().hear(line.memory(), Apprentices.day(player.level()));
            pages.add(line.text(args.length == 0 ? new Object[] {player.getName()} : args)); // %s: your name, unless there is more to say
            gesture(who, line.gesture());
            return this;
        }

        public People.Line pick(String topic) {
            return Talk.pick(person, topic, facts, data, random(), Apprentices.day(player.level()));
        }

        /** Do they have a line for this? */
        public boolean can(String topic) {
            return People.lines(person, topic).stream().anyMatch(l -> fits(l, facts));
        }

        /** Then they wait for one of these. */
        public void ask(List<Option> answers) {
            options = List.copyOf(answers.subList(0, Math.min(MOST_ANSWERS, answers.size())));
            send();
        }

        /** They say it and that was that. */
        public void end() {
            options = List.of();
            send();
        }

        /** {@code run} once this is over, however it ends. */
        public void onEnd(Runnable run) {
            onEnd = run;
        }

        private void send() {
            if (over) {
                return;
            }
            id = ++count;
            sent = true;
            int letters = pages.stream().mapToInt(c -> c.getString().length()).sum();
            quietUntil = options.isEmpty() ? player.level().getGameTime() + 60 + letters * 2L : Long.MAX_VALUE;
            if (pages.isEmpty() && options.isEmpty()) {
                finish(this, true);
                return;
            }
            NoirmNetwork.sendToPlayer(player, new TalkPackets.Show(id, who.getId(), TalkPackets.Voice.of(person), List.copyOf(pages), options.stream().map(Option::text).toList()));
            last = List.copyOf(pages);
            pages.clear();
        }

        /** What was said last, and the answers there are (tests). */
        private List<Component> last = List.of();

        public List<Component> said() {
            return last;
        }

        public List<Component> answers() {
            return options.stream().map(Option::text).toList();
        }

        public int id() {
            return id;
        }

        public boolean isOver() {
            return over;
        }

        /** Shuts the box at once (a screen opens, a fight begins). */
        public void close() {
            finish(this, true);
        }
    }

    // ------------------------------------------------------------ beginning and ending

    /** {@code player} and {@code who} start to talk; an older talk of theirs is over. Null if there is nobody to talk to. */
    public static Conversation open(ServerPlayer player, LivingEntity who, People.Person person) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return null;
        }
        Conversation before = TALKS.remove(player.getUUID());
        if (before != null) {
            before.over = true;
            before.onEnd.run();
        }
        Conversation c = new Conversation(player, who, person, data);
        TalkData.Memory m = data.talk().of(person.id().isEmpty() ? "nobody" : TalkFacts.memoryOf(who, person));
        long today = Apprentices.day(player.level());
        if (m.met < 0) {
            m.met = today;
        }
        m.talks++;
        m.last = today;
        TALKS.put(player.getUUID(), c);
        face(who, player);
        return c;
    }

    public static Conversation of(Player player) {
        return TALKS.get(player.getUUID());
    }

    /** Is somebody in the middle of a talk with {@code who}? */
    public static ServerPlayer talkingWith(Entity who) {
        for (Conversation c : TALKS.values()) {
            if (c.who == who) {
                return c.player;
            }
        }
        return null;
    }

    private static void finish(Conversation c, boolean tell) {
        if (c.over) {
            return;
        }
        c.over = true;
        TALKS.remove(c.player.getUUID(), c);
        if (tell && c.sent) {
            NoirmNetwork.sendToPlayer(c.player, new TalkPackets.Over(c.id));
        }
        c.onEnd.run();
    }

    /** From the client: answer number {@code which} of the page with this number, or -1 when they walked away. */
    public static void answer(ServerPlayer player, int talk, int which, boolean cut) {
        Conversation c = TALKS.get(player.getUUID());
        if (c == null || c.id != talk || c.over) {
            return;
        }
        if (which < 0 || which >= c.options.size() || !c.who.isAlive()) {
            finish(c, false);
            return;
        }
        c.cut = cut;
        Option o = c.options.get(which);
        c.options = List.of();
        if (cut && !c.minded && c.random().nextInt(6) == 0) {
            c.minded = true; // once is enough
            c.say("cut"); // they weren't done speaking
        }
        o.then().accept(c);
        if (!c.over && c.options.isEmpty() && !c.pages.isEmpty()) {
            c.end();
        } else if (!c.over && c.options.isEmpty() && c.id == talk) {
            finish(c, true); // the answer led nowhere: that was the goodbye
        }
    }

    @SubscribeEvent
    public static void talkTick(TickEvent.PlayerTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.player instanceof ServerPlayer player)) {
            return;
        }
        Conversation c = TALKS.get(player.getUUID());
        if (c == null) {
            return;
        }
        if (!c.who.isAlive() || c.who.isRemoved() || !player.isAlive() || c.who.level() != player.level() || c.who.distanceTo(player) > EARSHOT
                || player.level().getGameTime() > c.quietUntil || c.who instanceof Mob mob && mob.getTarget() != null) {
            finish(c, true);
            return;
        }
        face(c.who, player);
        if (c.who instanceof Mob mob) {
            mob.getNavigation().stop();
        }
    }

    /** Talking is over when somebody gets hit. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void talkHit(LivingDamageEvent event) {
        if (TALKS.isEmpty() || event.getEntity().level().isClientSide() || event.getAmount() <= 0) {
            return;
        }
        for (Conversation c : List.copyOf(TALKS.values())) {
            if (c.who == event.getEntity() || c.player == event.getEntity()) {
                finish(c, true);
            }
        }
    }

    @SubscribeEvent
    public static void talkDeath(net.minecraftforge.event.entity.living.LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            FightEye.ended(player, false);
        }
    }

    @SubscribeEvent
    public static void talkGone(PlayerEvent.PlayerLoggedOutEvent event) {
        TALKS.remove(event.getEntity().getUUID());
    }

    @SubscribeEvent
    public static void talkStops(ServerStoppedEvent event) {
        TALKS.clear();
    }

    /** Turns to somebody, head and body. */
    public static void face(LivingEntity who, Entity to) {
        double dx = to.getX() - who.getX(), dz = to.getZ() - who.getZ();
        float yaw = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90f;
        if (who instanceof Mob mob) {
            mob.getLookControl().setLookAt(to, 40f, 40f);
            if (Math.abs(Mth.wrapDegrees(yaw - mob.getYRot())) > 30) {
                mob.setYRot(Mth.rotLerp(0.35f, mob.getYRot(), yaw));
                mob.setYBodyRot(mob.getYRot());
            }
        }
    }

    // ------------------------------------------------------------ what is said

    /** Does a line fit what is known? {@code !x}: only when x is not so. */
    public static boolean fits(People.Line line, Set<String> facts) {
        for (String c : line.when()) {
            if (c.startsWith("!") ? facts.contains(c.substring(1)) : !facts.contains(c)) {
                return false;
            }
        }
        return true;
    }

    /**
     * The line that fits best: the more it notices, the better, something of their own before something anybody would say, and never again what was heard today while there is
     * something else. Null when nothing fits.
     */
    public static People.Line pick(People.Person person, String topic, Set<String> facts, ShinobiData data, RandomSource random, long today) {
        People.Line best = null;
        double score = Double.NEGATIVE_INFINITY;
        for (People.Line line : People.lines(person, topic)) {
            if (!fits(line, facts)) {
                continue;
            }
            long heard = data == null ? -1 : data.talk().heard(line.memory());
            double s = Math.min(4, line.when().size()) * 1.1 + (line.person().equals(person.id()) ? 1.6 : 0) + random.nextDouble() * 2.2;
            if (heard >= 0) {
                s -= heard >= today ? 20 : Math.max(0.5, 6 - (today - heard));
            }
            if (s > score) {
                score = s;
                best = line;
            }
        }
        return best;
    }

    /** Says something in passing to everybody near: no answers, the box goes by itself. */
    public static void mutter(LivingEntity who, People.Person person, Component text, double range) {
        if (who.level() instanceof net.minecraft.server.level.ServerLevel level) {
            NoirmNetwork.sendNear(level, who.position(), range, new TalkPackets.Word(who.getId(), TalkPackets.Voice.of(person), text, false));
        }
    }

    /** One short word, called out. */
    public static void shout(LivingEntity who, People.Person person, Component text, double range) {
        if (who.level() instanceof net.minecraft.server.level.ServerLevel level) {
            NoirmNetwork.sendNear(level, who.position(), range, new TalkPackets.Word(who.getId(), TalkPackets.Voice.of(person), text, true));
        }
    }

    /** To one player only. */
    public static void tell(ServerPlayer player, LivingEntity who, People.Person person, Component text, boolean loud) {
        NoirmNetwork.sendToPlayer(player, new TalkPackets.Word(who.getId(), TalkPackets.Voice.of(person), text, loud));
    }

    /** A line on a topic in passing; false when they have none. */
    public static boolean remark(ServerPlayer player, LivingEntity who, People.Person person, String topic, boolean loud, Object... args) {
        ShinobiData data = ShinobiCapability.get(player).orElse(null);
        if (data == null) {
            return false;
        }
        long today = Apprentices.day(player.level());
        People.Line line = pick(person, topic, TalkFacts.of(player, who, person, data), data, player.getRandom(), today);
        if (line == null) {
            return false;
        }
        data.talk().hear(line.memory(), today);
        gesture(who, line.gesture());
        tell(player, who, person, line.text(args.length == 0 ? new Object[] {player.getName()} : args), loud);
        return true;
    }

    /** What the body does with the words: {@code talk_<name>}. */
    public static void gesture(LivingEntity who, String name) {
        if (who instanceof com.noirm.entity.MasterNinja m && m.life().seated()) {
            return; // a cup in their hands
        }
        if (!name.isEmpty() && !(who instanceof net.minecraft.world.entity.npc.AbstractVillager)) {
            CombatEffects.play(who, Noirm.id("talk_" + name), GESTURES.getOrDefault(name, 40));
        }
    }

    /** How long each gesture takes (they are made by {@code tools/animgen/gen_talk.py}). */
    public static final Map<String, Integer> GESTURES = Map.ofEntries(Map.entry("nod", 20), Map.entry("shake", 24), Map.entry("point", 36), Map.entry("cross", 70), Map.entry("bow", 40),
            Map.entry("thumb", 50), Map.entry("shrug", 30), Map.entry("scratch", 46), Map.entry("think", 60), Map.entry("open", 40), Map.entry("fist", 40), Map.entry("wave", 36),
            Map.entry("laugh", 44), Map.entry("hips", 70), Map.entry("shoulder", 50), Map.entry("help", 40), Map.entry("slump", 60));
}
