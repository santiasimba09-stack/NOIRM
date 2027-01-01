package com.noirm.gametest;

import static com.noirm.gametest.TestKit.floor;

import com.noirm.Noirm;
import com.noirm.combat.CombatSystem;
import com.noirm.entity.MasterNinja;
import com.noirm.entity.SparringNinja;
import com.noirm.entity.VillageMerchant;
import com.noirm.master.DiceBet;
import com.noirm.master.MasterCamps;
import com.noirm.master.MasterData;
import com.noirm.master.MasterLife;
import com.noirm.master.MasterSystem;
import com.noirm.master.MasterTalk;
import com.noirm.master.Pupils;
import com.noirm.master.method.Methods;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import com.noirm.talk.Boosts;
import com.noirm.talk.FightEye;
import com.noirm.talk.Neighbours;
import com.noirm.talk.People;
import com.noirm.talk.Plans;
import com.noirm.talk.Talk;
import java.util.List;
import java.util.stream.Collectors;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

/** Masters as people (docs/WAVE_MASTERS_PEOPLE.md): talks, plans, rounds and their peace, lives, pupils, neighbours, camps. */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MasterPeopleGameTests {
    private static final String BATCH = "noirm_people_";

    private MasterPeopleGameTests() {}

    private static ServerPlayer player(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        player.setGameMode(GameType.SURVIVAL);
        return player;
    }

    private static MasterNinja master(GameTestHelper helper, String id) {
        MasterNinja master = MasterSystem.spawn(helper.getLevel(), Noirm.id(id), helper.absoluteVec(new Vec3(1.5, 1, 2.4)), 180f);
        helper.assertTrue(master != null, id + " exists");
        return master;
    }

    /** Picks the answer whose key ends like this. */
    private static void say(GameTestHelper helper, ServerPlayer player, String key) {
        Talk.Conversation c = Talk.of(player);
        helper.assertTrue(c != null, "still talking, for " + key);
        List<Component> answers = c.answers();
        for (int i = 0; i < answers.size(); i++) {
            if (answers.get(i).getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t && t.getKey().equals("talk.noirm.you." + key)) {
                Talk.answer(player, c.id(), i, false);
                return;
            }
        }
        helper.fail("no answer '" + key + "' among " + answers.stream().map(Component::getString).collect(Collectors.joining(" | ")));
    }

    private static String said(ServerPlayer player) {
        Talk.Conversation c = Talk.of(player);
        return c == null ? "" : c.said().stream().map(Component::getString).collect(Collectors.joining(" "));
    }

    private static void done(GameTestHelper helper, ServerPlayer player, Entity... others) {
        ProgressGameTests.leave(helper, player);
        for (Entity e : others) {
            e.discard();
        }
        helper.getLevel().getEntitiesOfClass(SparringNinja.class, new AABB(helper.absolutePos(new BlockPos(1, 1, 1))).inflate(14),
                n -> n.getPersistentData().contains("NoirmPupil")).forEach(Entity::discard);
        helper.succeed();
    }

    /** Every line has its words, every gesture is one we made, every hour something a master does, and everything they hold exists. */
    @GameTest(template = "empty", batch = BATCH + "data")
    public static void everybodyKnowsTheirLines(GameTestHelper helper) {
        helper.assertTrue(People.all().size() >= 38, "people: " + People.all().size());
        Language words = Language.getInstance();
        People.all().forEach((id, p) -> {
            p.topics().values().forEach(lines -> lines.forEach(l -> {
                helper.assertTrue(words.has(l.key()), "words for " + l.key());
                helper.assertTrue(l.gesture().isEmpty() || Talk.GESTURES.containsKey(l.gesture()), id + " makes an unknown gesture: " + l.gesture());
            }));
            for (int hour = 0; hour < 24; hour++) {
                String doing = MasterLife.hour(p, hour * 1000L);
                helper.assertTrue(MasterLife.DOINGS.contains(doing), id + " at " + hour + ": " + doing);
            }
            p.holds().values().forEach(item -> helper.assertTrue(ForgeRegistries.ITEMS.containsKey(new ResourceLocation(item)), id + " holds " + item));
        });
        MasterData.all().keySet().forEach(id -> helper.assertTrue(People.known(id.getPath()), id + " is a person"));
        helper.succeed();
    }

    /** You meet, they say something and wait; you chat, and you say goodbye. */
    @GameTest(template = "empty", batch = BATCH + "talk")
    public static void aTalkHasABeginningAndAnEnd(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        MasterNinja guy = master(helper, "might_guy");
        Talk.Conversation c = MasterTalk.open(player, guy);
        helper.assertTrue(c != null && !said(player).isEmpty() && c.answers().size() >= 4, "he greets you and waits: " + said(player));
        String first = said(player);
        say(helper, player, "talk");
        helper.assertTrue(!said(player).isEmpty() && !said(player).equals(first), "he tells you something else");
        helper.assertTrue(Talk.talkingWith(guy) == player, "he is in a talk");
        Talk.of(player).close();
        helper.assertTrue(Talk.of(player) == null && Talk.talkingWith(guy) == null, "and out of it");
        MasterTalk.open(player, guy);
        helper.assertTrue(!said(player).equals(first), "he knows you now");
        done(helper, player, guy);
    }

    /** A weakness, a plan against it, the work, and the way back to who gave it. */
    @GameTest(template = "empty", batch = BATCH + "plan")
    public static void aPlanIsDoneAndTold(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ShinobiData data = ProgressGameTests.data(player);
        MasterNinja guy = master(helper, "might_guy");
        Plans.begin(player, data, "might_guy", new FightEye.Flaw("left", 1f, 3, 6));
        var plan = data.talk().plan;
        helper.assertTrue(plan.on() && plan.target == 12 && !plan.ready, "the plan asks for 12");
        FightEye.note(player, "answer_right", 5);
        helper.assertTrue(plan.done == 0, "the other side doesn't count");
        FightEye.note(player, "answer_left", 11);
        helper.assertTrue(plan.done == 11 && !plan.ready, "eleven");
        FightEye.note(player, "answer_left", 4);
        helper.assertTrue(plan.ready, "done");
        ShinobiData copy = new ShinobiData();
        copy.talk().load(data.talk().save());
        helper.assertTrue(copy.talk().plan.ready && copy.talk().plan.by.equals("might_guy"), "and saved");
        MasterTalk.open(player, guy);
        say(helper, player, "done");
        helper.assertTrue(!data.talk().plan.on(), "he takes it back with a word of praise: " + said(player));
        done(helper, player, guy);
    }

    /** Words before a fight: once a day, and they weigh something. */
    @GameTest(template = "empty", batch = BATCH + "words")
    public static void wordsStayForAWhile(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ShinobiData data = ProgressGameTests.data(player);
        People.Person guy = People.get("might_guy");
        helper.assertTrue(!guy.words().isEmpty() && Boosts.wordsLeft(player, data.talk(), guy), "he has words for you");
        Boosts.speakWords(player, data, guy);
        helper.assertTrue(!Boosts.wordsLeft(player, data.talk(), guy), "once a day");
        helper.assertTrue(data.talk().wordsUntil > player.level().getGameTime() && data.talk().wordsBy.equals("might_guy"), "you carry them");
        done(helper, player);
    }

    /** A round begins with a bow, ends, and then there is peace: your last punches don't start a real fight. */
    @GameTest(template = "empty", batch = BATCH + "round", timeoutTicks = 160)
    public static void aRoundEndsInPeace(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        MasterNinja guy = master(helper, "might_guy");
        helper.assertTrue(MasterTalk.round(player, guy, MasterNinja.Round.LIGHT), "a light round begins");
        helper.assertTrue(guy.isSparring() && guy.getTarget() == null, "he bows first");
        helper.runAfterDelay(10, () -> {
            helper.assertTrue(guy.getTarget() == null, "still bowing");
            guy.endSpar(true, "message.noirm.round.touches");
            helper.assertTrue(guy.atPeace() && !guy.isSparring() && guy.getTarget() == null, "peace");
            for (int i = 0; i < 5; i++) {
                guy.invulnerableTime = 0;
                guy.hurt(player.damageSources().playerAttack(player), 4f);
            }
            helper.assertTrue(guy.mode() == MasterNinja.Mode.CALM && guy.getTarget() == null, "he doesn't mind your last punches");
        });
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(guy.mode() == MasterNinja.Mode.CALM && guy.getTarget() == null && guy.getHealth() >= guy.getMaxHealth() - 0.5f, "calm and well");
            done(helper, player, guy);
        });
    }

    /** Only your own blows pass your test. */
    @GameTest(template = "empty", batch = BATCH + "stranger", timeoutTicks = 80)
    public static void anothersBlowIsNotYourTest(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        MasterNinja guy = master(helper, "might_guy");
        SparringNinja other = TestKit.steady(helper.spawn(NoirmEntities.SPARRING_NINJA.get(), new BlockPos(0, 1, 0)));
        other.setNoAi(true);
        guy.beginSpar(player);
        helper.runAfterDelay(5, () -> CombatSystem.breakPosture(guy, other));
        helper.runAfterDelay(10, () -> {
            helper.assertTrue(guy.isSparring(), "the test goes on");
            CombatSystem.breakPosture(guy, player);
        });
        helper.runAfterDelay(15, () -> {
            helper.assertTrue(!guy.isSparring() && ProgressGameTests.data(player).masters().passed("noirm:might_guy"), "and yours ends it");
            done(helper, player, guy, other);
        });
    }

    /** What they do goes by what they are told, and their class lives around them under its own names. */
    @GameTest(template = "empty", batch = BATCH + "life", timeoutTicks = 200)
    public static void aMasterHasADayAndAClass(GameTestHelper helper) {
        floor(helper);
        MasterNinja guy = master(helper, "might_guy");
        Pupils.attend(guy);
        List<SparringNinja> class_ = Pupils.near(guy);
        helper.assertTrue(class_.size() == 2, "two pupils: " + class_.size());
        helper.assertTrue(class_.stream().map(n -> n.getName().getString()).collect(Collectors.toSet()).containsAll(List.of("Renji", "Mai")), "Renji and Mai");
        Pupils.attend(guy);
        helper.assertTrue(Pupils.near(guy).size() == 2, "nobody twice");
        guy.life().tell("sit");
        helper.runAfterDelay(120, () -> {
            helper.assertTrue(guy.life().doing().equals("sit"), "he sits: " + guy.life().doing());
            class_.forEach(Entity::discard);
            guy.discard();
            helper.succeed();
        });
    }

    /** A villager has a name, knows one thing, and doesn't tell it twice in a day; a hidden master gives you work. */
    @GameTest(template = "empty", batch = BATCH + "street")
    public static void anyoneTeachesSomething(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ShinobiData data = ProgressGameTests.data(player);
        VillageMerchant v = helper.spawn(NoirmEntities.VILLAGE_MERCHANT.get(), new BlockPos(1, 1, 2));
        v.setup(VillageMerchant.Role.CIVILIAN, 0, v.blockPosition(), null, 2);
        v.getPersistentData().putString(Neighbours.TAG, "no");
        helper.assertTrue(!v.givenName().isEmpty() && v.calledAs().getString().equals(v.givenName()), "a name of their own: " + v.calledAs().getString());
        helper.assertTrue(Neighbours.open(player, v) != null, "they talk to you");
        say(helper, player, "learn");
        helper.assertTrue(Neighbours.teachers(data) == 1, "one teacher");
        String lesson = said(player);
        say(helper, player, "learn");
        helper.assertTrue(Neighbours.teachers(data) == 1 && !said(player).equals(lesson), "not twice: '" + lesson + "' then '" + said(player) + "', teachers " + Neighbours.teachers(data));
        Talk.of(player).close();
        v.getPersistentData().putString(Neighbours.TAG, "hidden_cook");
        Neighbours.open(player, v);
        helper.assertTrue(Talk.of(player).person.id().equals("hidden_cook") && !said(player).isEmpty(), "somebody else, really: " + said(player));
        Talk.of(player).close();
        done(helper, player, v);
    }

    /** Tsunade's dice: two for you and you are her student, two for her and you pay. */
    @GameTest(template = "empty", batch = BATCH + "dice")
    public static void diceMakeAStudent(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ShinobiData data = ProgressGameTests.data(player);
        MasterNinja tsunade = master(helper, "tsunade");
        helper.assertTrue(DiceBet.is(tsunade), "she bets");
        Talk.Conversation c = Talk.open(player, tsunade, MasterTalk.person(tsunade));
        DiceBet.settle(c, MasterTalk::menu, 1, DiceBet.NEED);
        helper.assertTrue(!data.masters().passed("noirm:tsunade"), "lost");
        DiceBet.settle(Talk.open(player, tsunade, MasterTalk.person(tsunade)), MasterTalk::menu, DiceBet.NEED, 1);
        helper.assertTrue(data.masters().passed("noirm:tsunade"), "won");
        Talk.of(player).close();
        done(helper, player, tsunade);
    }

    /** Every way of teaching can be begun and given up, and leaves the master free again. */
    @GameTest(template = "empty", batch = BATCH + "method", timeoutTicks = 400)
    public static void everyWayOfTeachingBegins(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        List<String> ids = MasterData.all().keySet().stream().map(ResourceLocation::getPath).filter(id -> Methods.has(People.get(id))).sorted().toList();
        helper.assertTrue(ids.size() >= 12, "masters with a way of their own: " + ids.size());
        int[] begun = {0};
        MasterNinja[] now = {null};
        boolean[] game = {false};
        for (int i = 0; i < ids.size(); i++) {
            String id = ids.get(i);
            helper.runAfterDelay(1 + i * 20L, () -> {
                now[0] = master(helper, id);
                game[0] = Methods.begin(player, now[0]);
                begun[0] += game[0] ? 1 : 0;
            });
            helper.runAfterDelay(16 + i * 20L, () -> {
                if (game[0]) {
                    Methods.finish(player, false);
                    helper.assertTrue(!Methods.busy(now[0]) && !Methods.playing(player), id + " is free again");
                }
                Talk.Conversation c = Talk.of(player);
                if (c != null) {
                    c.close();
                }
                now[0].discard();
            });
        }
        helper.runAfterDelay(ids.size() * 20L + 5, () -> {
            helper.assertTrue(begun[0] >= 8, "games begun: " + begun[0]);
            done(helper, player);
        });
    }

    /** Homes for those who had none: built around a fire, one each. */
    @GameTest(template = "empty", batch = BATCH + "camps")
    public static void theHomelessGetHomes(GameTestHelper helper) {
        BlockPos at = helper.absolutePos(new BlockPos(1, 30, 1));
        AABB box = new AABB(at).inflate(8, 8, 8);
        for (ResourceLocation id : MasterCamps.CAMPS.keySet()) {
            helper.assertTrue(MasterData.get(id) != null, id + " is a master");
            MasterCamps.pitch(helper.getLevel(), at, Direction.SOUTH, id);
            helper.assertTrue(helper.getLevel().getBlockState(at).is(Blocks.CAMPFIRE), id + " has a fire");
            long blocks = BlockPos.betweenClosedStream(box).filter(p -> !helper.getLevel().getBlockState(p).isAir()).count();
            helper.assertTrue(blocks > 12, id + " has a place: " + blocks);
            BlockPos.betweenClosedStream(box).forEach(p -> helper.getLevel().setBlock(p, Blocks.AIR.defaultBlockState(), 18));
        }
        helper.getLevel().getEntitiesOfClass(Entity.class, box.inflate(4), e -> !(e instanceof net.minecraft.world.entity.player.Player)).forEach(Entity::discard);
        com.noirm.master.MasterWorld.of(helper.getLevel().getServer()).removeCamp(at);
        helper.succeed();
    }
}
