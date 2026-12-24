package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.clan.ClanSystem;
import com.noirm.clanlife.CagedBird;
import com.noirm.clanlife.CagedSeal;
import com.noirm.clanlife.ClanDeeds;
import com.noirm.clanlife.ClanGrounds;
import com.noirm.clanlife.ClanPeople;
import com.noirm.clanlife.ClanRivalry;
import com.noirm.clanlife.EyeHunters;
import com.noirm.clanlife.HouseLessons;
import com.noirm.clanlife.HouseOrders;
import com.noirm.clanlife.HouseRespect;
import com.noirm.clanlife.HyugaPeople;
import com.noirm.clanlife.Spar;
import com.noirm.clanlife.StolenNight;
import com.noirm.dojutsu.Byakugan;
import com.noirm.entity.SparringNinja;
import com.noirm.heart.Asks;
import com.noirm.living.Lineage;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import java.util.List;
import java.util.function.Consumer;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** The two houses of the Hyūga: the mark, respect, lessons, orders, the stolen night, eye hunters, the rivalry. */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HyugaLifeGameTests {
    private static final String BATCH = "noirm_hyugalife";

    private HyugaLifeGameTests() {}

    private static ShinobiData data(ServerPlayer player) {
        return ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
    }

    private static ServerPlayer hyuga(GameTestHelper helper, Vec3 at, String house) {
        ServerPlayer player = ProgressGameTests.player(helper);
        player.moveTo(at.x, at.y, at.z, 0, 0);
        ClanSystem.assign(player, data(player), Lineage.clan(helper.getLevel().getServer(), ClanGrounds.HYUGA).orElseThrow());
        CagedSeal.setHouse(player, house);
        return player;
    }

    private static SparringNinja ninja(GameTestHelper helper, Vec3 at, String clan) {
        SparringNinja n = NoirmEntities.SPARRING_NINJA.get().create(helper.getLevel());
        n.moveTo(at.x, at.y, at.z, 180, 0);
        TestKit.steady(n);
        if (clan != null) {
            Lineage.clan(helper.getLevel().getServer(), clan).ifPresent(n::joinClan);
        }
        helper.getLevel().addFreshEntity(n);
        return n;
    }

    private static Vec3 at(GameTestHelper helper, double x, double z) {
        return helper.absoluteVec(new Vec3(x, 2, z));
    }

    /** Quarters on paper only, round the test, for as long as {@code body} runs. */
    private static void grounds(GameTestHelper helper, Consumer<ClanGrounds.Grounds> body) {
        ServerLevel level = helper.getLevel();
        ClanGrounds all = ClanGrounds.of(level);
        BlockPos centre = helper.absolutePos(new BlockPos(1, 2, 1));
        for (String spot : List.of("centre", "head", "branch0", "dojo", "child", "pond", "gate", "inner_gate")) {
            all.put(ClanGrounds.HYUGA, centre, spot, centre);
        }
        ClanGrounds.Grounds g = all.nearest(ClanGrounds.HYUGA, centre, 4);
        try {
            body.accept(g);
        } finally {
            all.remove(g);
        }
    }

    @GameTest(template = "empty", batch = BATCH + "_mark", timeoutTicks = 200)
    public static void theMarkClosesButNeverKills(GameTestHelper helper) {
        TestKit.openHall(helper, 0, 0, 2, 2, 3); // (three health left: no cave beside the floor, and nobody comes in)
        ServerPlayer branch = hyuga(helper, at(helper, 1.5, 1.5), "branch"), main = hyuga(helper, at(helper, 1.5, 0.5), "main");
        helper.assertTrue(CagedSeal.sealed(branch) && !CagedSeal.mainHouse(branch), "a branch-born player carries the mark");
        helper.assertTrue(!CagedSeal.sealed(main) && CagedSeal.mainHouse(main), "an heir doesn't");
        helper.assertTrue(!CagedSeal.close(main, main, false, 1f), "nothing to close on the main house");
        data(branch).setChakra(80);
        SparringNinja n = ninja(helper, at(helper, 0.5, 1.5), ClanGrounds.HYUGA);
        n.getPersistentData().putBoolean("NoirmSealed", true);
        n.setHealth(3f);
        helper.assertTrue(CagedSeal.close(main, branch, true, 1f) && CagedSeal.close(main, n, false, 1f), "it closes");
        helper.assertTrue(CagedSeal.inPain(branch) && !CagedSeal.close(main, branch, true, 1f), "not twice at once");
        helper.assertTrue(data(branch).getChakra() < 45, "half the chakra goes: " + data(branch).getChakra());
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(n.isAlive() && n.getHealth() >= 2f, "never the last heart: " + n.getHealth() + ", last hurt by " + n.getLastDamageSource());
            helper.assertTrue(!CagedSeal.inPain(n), "and it lets go");
            n.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = BATCH + "_cruel", timeoutTicks = 60)
    public static void aCruelHeirIsCastOut(GameTestHelper helper) {
        TestKit.floor(helper);
        ServerPlayer main = hyuga(helper, at(helper, 1.5, 0.5), "main");
        data(main).jutsu().learn(HyugaPeople.SIGN, false);
        SparringNinja n = ninja(helper, at(helper, 1.5, 2.5), ClanGrounds.HYUGA);
        n.getPersistentData().putBoolean("NoirmSealed", true);
        TestKit.face(main, n);
        int before = HouseRespect.get(main);
        helper.assertTrue(CagedSeal.sign(main), "the sign reaches who they look at");
        helper.assertTrue(HouseRespect.get(main) == before + HouseRespect.CRUEL, "the clan saw it: " + HouseRespect.get(main));
        helper.assertTrue(!CagedSeal.sign(main), "not again at once");
        HouseRespect.set(main, HouseRespect.CAST_OUT + 5);
        HouseRespect.add(main, HouseRespect.CRUEL);
        helper.assertTrue(CagedSeal.sealed(main) && !data(main).jutsu().knows(HyugaPeople.SIGN), "cast out: the mark for the heir, and no sign any more");
        n.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH + "_lesson", timeoutTicks = 60)
    public static void aFewGoodLessonsTeachAnArt(GameTestHelper helper) {
        TestKit.floor(helper);
        ServerPlayer main = hyuga(helper, at(helper, 1.5, 0.5), "main");
        ShinobiData d = data(main);
        helper.assertTrue(d.eyes().hasByakugan() && d.jutsu().knows(Byakugan.BORN_WITH.get(0)), "born with the eyes and the air palm");
        SparringNinja teacher = ninja(helper, at(helper, 1.5, 2.5), ClanGrounds.HYUGA);
        for (HouseLessons.Lesson lesson : HouseLessons.Lesson.values()) {
            if (lesson.teaches == null) {
                continue;
            }
            d.jutsu().forget(lesson.teaches);
            if (lesson.needs != null) {
                d.jutsu().learn(lesson.needs, false);
            }
            helper.assertTrue(HouseLessons.open(main, lesson), lesson + " is open");
            HouseLessons.finish(main, teacher, lesson, false);
            helper.assertTrue(HouseLessons.done(main, lesson) == 0, "a bad lesson doesn't count");
            for (int i = 0; i < lesson.times; i++) {
                helper.assertTrue(!d.jutsu().knows(lesson.teaches), lesson + " takes " + lesson.times);
                HouseLessons.finish(main, teacher, lesson, true);
            }
            helper.assertTrue(d.jutsu().knows(lesson.teaches) && !HouseLessons.open(main, lesson), lesson + " teaches " + lesson.teaches);
            helper.assertTrue(HouseLessons.today(main, lesson.teacher), "one lesson a day");
        }
        teacher.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH + "_orders", timeoutTicks = 60)
    public static void ordersAreDoneOrPaidFor(GameTestHelper helper) {
        TestKit.floor(helper);
        ServerPlayer branch = hyuga(helper, at(helper, 1.5, 0.5), "branch");
        grounds(helper, g -> {
            HouseOrders.bird(branch, g);
            helper.assertTrue(Asks.waiting(branch), "the bird asks");
            Asks.answer(branch, 2);
            helper.assertTrue(HouseOrders.order(branch) == null && !ClanDeeds.of(branch).contains("PainDue"), "it may be put away once, and costs nothing");
            HouseOrders.bird(branch, g);
            Asks.answer(branch, 1);
            helper.assertTrue(HouseOrders.order(branch) != null, "the second time the last answer is yes");
            int before = HouseRespect.get(branch);
            HouseOrders.done(branch);
            helper.assertTrue(HouseOrders.order(branch) == null && HouseRespect.get(branch) > before, "done: respect");
            HouseOrders.bird(branch, g);
            before = HouseRespect.get(branch);
            Asks.answer(branch, 1);
            helper.assertTrue(HouseRespect.get(branch) < before && ClanDeeds.of(branch).contains("PainDue"), "refused: standing lost, and pain to come");
            CagedSeal.setHouse(branch, "main");
            ClanDeeds.of(branch).remove("PainDue");
            HouseOrders.failed(branch, true);
            helper.assertTrue(!ClanDeeds.of(branch).contains("PainDue"), "nobody hurts an heir for it");
        });
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH + "_open", timeoutTicks = 60)
    public static void openingTheCageFreesEveryone(GameTestHelper helper) {
        TestKit.floor(helper);
        ServerPlayer branch = hyuga(helper, at(helper, 1.5, 0.5), "branch");
        SparringNinja teacher = ninja(helper, at(helper, 1.5, 2.5), ClanGrounds.HYUGA), kin = ninja(helper, at(helper, 0.5, 2.5), ClanGrounds.HYUGA);
        teacher.getPersistentData().putBoolean("NoirmSealed", true);
        kin.getPersistentData().putBoolean("NoirmSealed", true);
        grounds(helper, g -> {
            CagedBird.open(branch, teacher, g);
            helper.assertTrue(CagedBird.stage(branch) == 4 && g.has(CagedBird.OPENED), "the story is over");
            helper.assertTrue(!CagedSeal.sealed(teacher) && !CagedSeal.sealed(kin), "no mark on anyone here");
            CagedSeal.free(branch);
            helper.assertTrue(CagedSeal.freed(branch) && !CagedSeal.sealed(branch) && !CagedSeal.close(null, branch, true, 1f), "nor on you, ever again");
        });
        teacher.discard();
        kin.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH + "_stolen", timeoutTicks = 60)
    public static void theStolenNightHasAPrice(GameTestHelper helper) {
        TestKit.floor(helper);
        ServerPlayer branch = hyuga(helper, at(helper, 1.5, 0.5), "branch");
        grounds(helper, g -> {
            ServerLevel level = helper.getLevel();
            StolenNight.force(level, g, "dawn");
            helper.assertTrue(g.has("affair_lost") && !g.has("affair_night") && g.spots().keySet().stream().anyMatch(s -> s.startsWith("dead:branch")), "nobody came: the teacher paid " + g.spots().keySet());
            StolenNight.force(level, g, "undo");
            helper.assertTrue(!g.has("affair_lost") && !g.has("away:heir"), "and undone");
            ClanGrounds.of(level).mark(g, "affair_night");
            StolenNight.faked(branch, g, false);
            helper.assertTrue(HouseRespect.get(branch) < 10, "a doll fools nobody twice: " + HouseRespect.get(branch));
            StolenNight.force(level, g, "undo");
        });
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH + "_hunters", timeoutTicks = 60)
    public static void eyeHuntersComeInThrees(GameTestHelper helper) {
        TestKit.floor(helper);
        ServerPlayer branch = hyuga(helper, at(helper, 1.5, 1.5), "branch");
        for (String who : List.of("cloud", "mist", "hyuga")) {
            helper.assertTrue(EyeHunters.come(branch, who) == 3, who + " send three");
        }
        List<SparringNinja> about = helper.getLevel().getEntitiesOfClass(SparringNinja.class, branch.getBoundingBox().inflate(80), EyeHunters::isHunter);
        about.forEach(net.minecraft.world.entity.Entity::discard);
        helper.assertTrue(about.size() == 9 && about.stream().allMatch(n -> n.getTarget() == branch), "nine of them, all after the same eyes: " + about.size());
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH + "_rivals", timeoutTicks = 260)
    public static void rivalsStopBeforeItGetsBad(GameTestHelper helper) {
        TestKit.openFloor(helper, -1, -1, 3, 3, 4);
        SparringNinja red = ninja(helper, at(helper, 0.5, 1.5), ClanGrounds.UCHIHA), white = ninja(helper, at(helper, 2.5, 1.5), ClanGrounds.HYUGA);
        SparringNinja[] won = new SparringNinja[1];
        helper.assertTrue(Spar.bout(red, white, w -> won[0] = w), "a friendly fight begins");
        helper.assertTrue(Spar.between(red, white) && !Spar.bout(red, white, w -> {}), "between those two only");
        helper.onEachTick(() -> { // one blow may be dodged
            if (won[0] == null && helper.getTick() % 5 == 0) {
                white.hurt(helper.getLevel().damageSources().mobAttack(red), white.getMaxHealth() * 5);
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(won[0] == red, "the red one won, not " + won[0]);
            helper.assertTrue(white.isAlive() && red.getTarget() == null, "and nobody is dead");
            red.discard();
            white.discard();
        });
    }

    @GameTest(template = "empty", batch = BATCH + "_people", timeoutTicks = 60)
    public static void bothClansHaveSomethingToSay(GameTestHelper helper) {
        TestKit.floor(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        Vec3 here = at(helper, 1.5, 1.5);
        player.moveTo(here.x, here.y, here.z, 0, 0);
        helper.assertTrue(!ClanRivalry.now(player), "nobody to argue");
        SparringNinja red = ninja(helper, at(helper, 0.5, 1.5), ClanGrounds.UCHIHA), white = ninja(helper, at(helper, 2.5, 1.5), ClanGrounds.HYUGA);
        helper.assertTrue(ClanRivalry.now(player), "they have words");
        helper.assertTrue(ClanPeople.partOf(red) == null, "ordinary people of the clan");
        red.discard();
        white.discard();
        helper.succeed();
    }
}
