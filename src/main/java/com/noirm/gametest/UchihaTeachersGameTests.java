package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.bounty.BingoBook;
import com.noirm.bounty.BingoEntry;
import com.noirm.bounty.BingoEvents;
import com.noirm.clanlife.ClanDeeds;
import com.noirm.clanlife.NightVisits;
import com.noirm.clanlife.RiverMeeting;
import com.noirm.clanlife.WithoutTheMask;
import com.noirm.dojutsu.Sharingan;
import com.noirm.entity.SparringNinja;
import com.noirm.genjutsu.GenjutsuMinds;
import com.noirm.genjutsu.NeverThere;
import com.noirm.heart.Asks;
import com.noirm.heart.Heart;
import com.noirm.living.history.NamedUchiha;
import com.noirm.master.MasterPerks;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.player.AttackEntityEvent;
import net.minecraftforge.event.entity.player.PlayerInteractEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** The famous Uchiha who come to teach you or walk with you, and the elite's trick of never having been there. */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class UchihaTeachersGameTests {
    private static final String BATCH = "noirm_uchihateachers";

    private UchihaTeachersGameTests() {}

    private static ShinobiData data(ServerPlayer player) {
        return ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
    }

    private static ServerPlayer player(GameTestHelper helper) {
        TestKit.openHall(helper, -11, -11, 13, 13, 5);
        ServerPlayer player = ProgressGameTests.player(helper);
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        player.moveTo(at.x, at.y, at.z, 0, 0);
        clear(helper, player); // (whoever an earlier run left there)
        data(player).eyes().setSharinganStage(3);
        data(player).setChakra(100);
        return player;
    }

    private static void tick(ServerPlayer player) {
        TickEvent.PlayerTickEvent event = new TickEvent.PlayerTickEvent(TickEvent.Phase.END, player);
        NightVisits.nightVisitTick(event);
        RiverMeeting.riverMeetingTick(event);
        WithoutTheMask.withoutTheMaskTick(event);
    }

    private static void strike(ServerPlayer player, Entity target) {
        MinecraftForge.EVENT_BUS.post(new AttackEntityEvent(player, target));
    }

    private static void speak(ServerPlayer player, Entity target) {
        MinecraftForge.EVENT_BUS.post(new PlayerInteractEvent.EntityInteract(player, net.minecraft.world.InteractionHand.MAIN_HAND, target));
    }

    private static List<SparringNinja> about(GameTestHelper helper, ServerPlayer player) {
        return helper.getLevel().getEntitiesOfClass(SparringNinja.class, new AABB(player.blockPosition()).inflate(26, 6, 26), Entity::isAlive);
    }

    private static void clear(GameTestHelper helper, ServerPlayer player) {
        about(helper, player).forEach(Entity::discard);
        TestKit.clearStrays(helper, 26);
    }

    @GameTest(template = "empty", batch = BATCH + "_itachi", timeoutTicks = 200)
    public static void itachiTestsAndThenTeaches(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        NightVisits.mark(player, "beat");
        helper.assertTrue(NightVisits.stage(player) == NightVisits.MARKED && NightVisits.begin(player), "he comes");
        NightVisits.test(player);
        helper.assertTrue(GenjutsuMinds.inScene(player), "his illusion");
        helper.runAfterDelay(10, () -> {
            GenjutsuMinds.release(player, true);
            tick(player);
            helper.assertTrue(NightVisits.he(player, false) != null && about(helper, player).size() == NightVisits.COPIES, "five of him: " + about(helper, player).size());
        });
        helper.runAfterDelay(30, () -> {
                SparringNinja not = NightVisits.he(player, false);
                player.moveTo(player.getX() + 2, player.getY(), player.getZ() + 1);
                tick(player);
                strike(player, not);
                helper.assertTrue(!not.isAlive() || not.isRemoved(), "that one was crows");
                helper.assertTrue(NightVisits.stage(player) == NightVisits.MARKED, "one mistake is allowed");
                strike(player, NightVisits.he(player, true));
                helper.assertTrue(NightVisits.stage(player) == NightVisits.PUPIL && about(helper, player).isEmpty(), "the real one, and he goes");
                // the first lesson
                helper.assertTrue(NightVisits.begin(player), "he comes back");
                NightVisits.begin(player, NightVisits.Lesson.STILL_MIND);
                GenjutsuMinds.release(player, true);
                tick(player);
                helper.assertTrue(NightVisits.knows(player, NightVisits.Lesson.STILL_MIND), "learned");
                // a finger is enough, once you know how
                SparringNinja dummy = NoirmEntities.SPARRING_NINJA.get().create(helper.getLevel());
                helper.assertTrue(!NightVisits.pointed(player, dummy, 20f), "not before the lesson");
                NightVisits.learn(player, NightVisits.Lesson.POINTED);
                float before = data(player).getChakra();
                helper.assertTrue(NightVisits.pointed(player, dummy, 20f) && Math.abs(before - data(player).getChakra() - 10f) < 0.01f, "half as much again");
                NightVisits.setStage(player, NightVisits.STRANGER);
                helper.assertTrue(!NightVisits.knows(player, NightVisits.Lesson.POINTED), "forgotten");
                clear(helper, player);
                helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = BATCH + "_crows", timeoutTicks = 60)
    public static void theItachiYouBeatWasOnlyCrows(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ServerLevel level = helper.getLevel();
        BingoBook book = BingoBook.get(level.getServer());
        List<BingoEntry> before = List.copyOf(book.entries());
        List.copyOf(before).stream().filter(e -> NamedUchiha.ROLE.equals(e.role)).forEach(book::remove);
        BingoEntry page = NamedUchiha.appear(level, RandomSource.create(4), "itachi");
        try {
            SparringNinja he = BingoEvents.spawn(level, book, page, player.blockPosition());
            helper.assertTrue(he != null, "he's about");
            he.setHealth(1f);
            he.hurt(level.damageSources().playerAttack(player), 500f);
            helper.assertTrue(he.isRemoved() && page.active() && NightVisits.stage(player) == NightVisits.MARKED, "crows: his page stays, and he has seen you");
            helper.assertTrue(!NightVisits.onlyCrows(he, player), "only the first time");
        } finally {
            book.remove(page);
            NightVisits.setStage(player, NightVisits.STRANGER);
            clear(helper, player);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH + "_shisui", timeoutTicks = 400)
    public static void shisuiIsSavedAndCaught(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        helper.assertTrue(RiverMeeting.force(player, "saved"), "he finds you");
        RiverMeeting.force(player, "forget");
        clear(helper, player);
        helper.assertTrue(!RiverMeeting.leavesImage(player), "no image yet");
        // the hunters
        player.moveTo(helper.absoluteVec(new Vec3(1.5, 1, -9.5)).x, player.getY(), helper.absoluteVec(new Vec3(1.5, 1, -9.5)).z, 0, 0);
        helper.assertTrue(RiverMeeting.force(player, "meet") && about(helper, player).size() >= 3, "somebody on their knees and those round them");
        RiverMeeting.stepIn(player);
        about(helper, player).stream().filter(n -> n.getPersistentData().getBoolean("NoirmRiverHunter")).forEach(Entity::discard);
        tick(player);
        helper.assertTrue(RiverMeeting.stage(player) == RiverMeeting.SAVED, "saved");
        RiverMeeting.startChase(player);
        SparringNinja[] foe = new SparringNinja[1];
        helper.onEachTick(() -> {
            if (foe[0] == null && helper.getTick() % 9 == 0 && RiverMeeting.stage(player) < RiverMeeting.CAUGHT) {
                about(helper, player).stream().findFirst().ifPresent(he -> strike(player, he));
            }
        });
        helper.runAfterDelay(100, () -> {
            helper.assertTrue(RiverMeeting.stage(player) == RiverMeeting.CAUGHT && RiverMeeting.leavesImage(player), "six touches: " + RiverMeeting.stage(player));
            foe[0] = NoirmEntities.SPARRING_NINJA.get().create(helper.getLevel());
            foe[0].moveTo(player.getX() + 3, player.getY(), player.getZ());
            TestKit.steady(foe[0]);
            foe[0].setCombatStats(10, 10);
            helper.getLevel().addFreshEntity(foe[0]);
            foe[0].setTarget(player);
            RiverMeeting.leaveImage(helper.getLevel(), player, player.position());
            helper.assertTrue(foe[0].getTarget() == null, "they stare at what you left behind");
        });
        helper.runAfterDelay(100 + RiverMeeting.FOOLED + 6, () -> {
            helper.assertTrue(foe[0].getTarget() == player, "and then look round");
            RiverMeeting.force(player, "forget");
            clear(helper, player);
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = BATCH + "_obito", timeoutTicks = 100)
    public static void obitoOnlyTalksToALovingHeart(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        Heart.of(player).setHate(60);
        Heart.of(player).setLove(10);
        helper.assertTrue(WithoutTheMask.force(player, "meet"), "he stands there");
        speak(player, about(helper, player).get(0));
        helper.assertTrue(about(helper, player).isEmpty() && !Asks.waiting(player) && WithoutTheMask.stage(player) == WithoutTheMask.STRANGER, "he sees himself in you, and goes: " + about(helper, player).size() + " " + Asks.waiting(player) + " " + WithoutTheMask.stage(player));
        Heart.of(player).setHate(0);
        Heart.of(player).setLove(50);
        helper.assertTrue(WithoutTheMask.force(player, "fought"), "he's back");
        speak(player, about(helper, player).get(0));
        helper.assertTrue(Asks.waiting(player), "he asks for your help");
        Asks.answer(player, 0);
        List<SparringNinja> raiders = about(helper, player).stream().filter(n -> n.getPersistentData().getBoolean("NoirmRiverHunter")).toList();
        helper.assertTrue(!raiders.isEmpty(), "raiders come");
        raiders.forEach(Entity::discard);
        tick(player);
        helper.assertTrue(WithoutTheMask.stage(player) == WithoutTheMask.STOOD, "you stood together");
        SparringNinja he = about(helper, player).get(0);
        speak(player, he);
        Asks.answer(player, 0);
        helper.assertTrue(WithoutTheMask.stage(player) == WithoutTheMask.TOGETHER && player.getUUID().equals(he.leaderId()) && !he.isInvulnerable(), "and he walks with you");
        WithoutTheMask.force(player, "forget");
        clear(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH + "_never", timeoutTicks = 60)
    public static void anEliteWasNeverThere(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        SparringNinja foe = NoirmEntities.SPARRING_NINJA.get().create(helper.getLevel());
        foe.moveTo(player.getX(), player.getY(), player.getZ() + 2, 180, 0);
        TestKit.steady(foe);
        foe.setCombatStats(160, 160);
        foe.setSharinganStage(3);
        foe.setNoAi(true);
        helper.getLevel().addFreshEntity(foe);
        TestKit.face(player, foe);
        float held = NeverThere.chance(foe, player);
        ClanDeeds.of(player).put("Itachi", new net.minecraft.nbt.CompoundTag());
        ClanDeeds.of(player).getCompound("Itachi").putBoolean("still_mind", true);
        helper.assertTrue(held > 0 && NeverThere.chance(foe, player) < held, "a still mind is harder to lead");
        NeverThere.spin(foe, player);
        LivingAttackEvent blow = new LivingAttackEvent(foe, helper.getLevel().damageSources().playerAttack(player), 5f);
        NeverThere.neverThere(blow);
        helper.assertTrue(blow.isCanceled() && foe.position().subtract(player.position()).dot(player.getLookAngle()) < 0, "crows, and they're behind you");
        LivingAttackEvent next = new LivingAttackEvent(foe, helper.getLevel().damageSources().playerAttack(player), 5f);
        NeverThere.neverThere(next);
        helper.assertTrue(!next.isCanceled(), "the next one lands");
        GenjutsuMinds.release(player, false);
        clear(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH + "_kakashi", timeoutTicks = 40)
    public static void kakashisEyeLessons(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ShinobiData data = data(player);
        data.eyes().setActive(true);
        data.eyes().growth().setKnowsKey(true);
        float full = drains(player, data);
        data.masters().learn("noirm:kakashi", "steady_eye");
        helper.assertTrue(MasterPerks.has(data, MasterPerks.STEADY_EYE), "learned");
        float steady = drains(player, data);
        helper.assertTrue(full > 0 && Math.abs(steady - full * MasterPerks.STEADY_DRAIN) < 0.01f, "drinks less: " + steady + " of " + full);
        data.eyes().setTransplanted(true);
        helper.assertTrue(!Sharingan.obeys(data), "a borrowed eye does as it likes");
        data.masters().learn("noirm:kakashi", "borrowed_light");
        helper.assertTrue(Sharingan.obeys(data), "until it trusts you");
        Sharingan.cover(player, data, true);
        Sharingan.tick(player, data);
        helper.assertTrue(data.eyes().isCovered(), "it stays shut without a headband");
        helper.succeed();
    }

    private static float drains(ServerPlayer player, ShinobiData data) {
        data.setChakra(100);
        float before = data.getChakra();
        for (int i = 0; i < 10; i++) {
            Sharingan.tick(player, data);
        }
        return before - data.getChakra();
    }
}
