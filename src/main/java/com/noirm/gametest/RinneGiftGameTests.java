package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.bounty.NinjaClass;
import com.noirm.dojutsu.EyeFear;
import com.noirm.dojutsu.EyeWheel;
import com.noirm.dojutsu.Mangekyo;
import com.noirm.downed.Downed;
import com.noirm.entity.SparringNinja;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import com.noirm.rinnegan.RinneBody;
import com.noirm.rinnegan.RinneData;
import com.noirm.rinnegan.RinneTrade;
import com.noirm.rinnegan.Rinnegan;
import com.noirm.rinnegan.SageGift;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.entity.living.LivingDeathEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** The one ringed eye the Sage lends, the switch between all three eyes, and what they do to whoever sees them (docs/WAVE_RINNEGAN.md). */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RinneGiftGameTests {
    private RinneGiftGameTests() {}

    private static SparringNinja ninja(GameTestHelper helper, float strength, float x, float z) {
        SparringNinja ninja = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), x, 1f, z);
        ninja.setCombatStyle(com.noirm.combat.CombatData.DEFAULT_STYLE);
        ninja.sealBeast(0);
        ninja.joinClan(TestClans.PLAIN);
        ninja.setCombatStats(strength, strength);
        return TestKit.steady(ninja);
    }

    private static LivingDeathEvent dies(ServerPlayer player, SparringNinja by) {
        LivingDeathEvent death = new LivingDeathEvent(player, player.damageSources().mobAttack(by));
        Downed.onDeath(death);
        return death;
    }

    @GameTest(template = "empty", batch = "noirm_rinne_gift")
    public static void theSageLendsOneEyeToWhoFellToSomethingGreat(GameTestHelper helper) {
        ServerPlayer player = RinneganGameTests.uchiha(helper, "");
        ShinobiData data = RinneganGameTests.data(player);
        RinneData rinne = data.eyes().rinne();
        SparringNinja weak = ninja(helper, 20f, 1.5f, 2.5f), great = ninja(helper, 160f, 2.5f, 1.5f);
        helper.assertTrue(NinjaClass.of(great) == NinjaClass.S && SageGift.great(great) && !SageGift.great(weak), "only the greatest count: " + NinjaClass.of(great));
        helper.assertFalse(SageGift.saves(player, player.damageSources().mobAttack(weak)) || rinne.meeting(), "nobody waits for who falls to a common ninja");
        helper.assertFalse(SageGift.saves(player, player.damageSources().fall()), "nor to a cliff");
        helper.assertFalse(SageGift.answer(player, data, SageGift.END), "nobody has asked yet");

        LivingDeathEvent death = dies(player, great);
        helper.assertTrue(death.isCanceled() && rinne.meeting() && !Downed.isDowned(player), "they stand at the water, not in the grass");
        LivingHurtEvent blow = new LivingHurtEvent(player, player.damageSources().mobAttack(great), 50f);
        RinneBody.ringedHurt(blow);
        helper.assertTrue(blow.isCanceled(), "nothing reaches them there");
        RinneData copy = new RinneData();
        RinneData.load(copy, RinneData.save(rinne));
        helper.assertTrue(copy.meeting(), "whoever leaves in the middle of it finds him still there");

        helper.assertTrue(SageGift.answer(player, data, SageGift.END), "the answer");
        helper.assertTrue(rinne.eyes() == RinneData.Eyes.ONE && Rinnegan.isOpen(player) && !rinne.meeting(), "one eye is a ring");
        helper.assertTrue(player.getHealth() == player.getMaxHealth(), "and they are whole again");
        long now = helper.getLevel().getGameTime();
        helper.assertTrue(rinne.trades(now) == RinneTrade.THREE + SageGift.END_TRADES, "it ends fights: one trade more, " + rinne.trades(now));
        helper.assertFalse(SageGift.saves(player, player.damageSources().mobAttack(great)), "it happens once in a life");
        weak.discard();
        great.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_rinne_gift_safe")
    public static void theEyeThatKeepsOthersSafe(GameTestHelper helper) {
        ServerPlayer player = RinneganGameTests.uchiha(helper, "");
        ShinobiData data = RinneganGameTests.data(player);
        SageGift.meet(player, data);
        SageGift.answer(player, data, SageGift.SAFE);
        LivingHurtEvent blow = new LivingHurtEvent(player, player.damageSources().generic(), 10f);
        SageGift.keptHurt(blow);
        helper.assertTrue(Math.abs(blow.getAmount() - 10f * SageGift.SAFE_TAKES) < 0.01f, "a fifth less: " + blow.getAmount());
        Rinnegan.putAway(player, data);
        blow = new LivingHurtEvent(player, player.damageSources().generic(), 10f);
        SageGift.keptHurt(blow);
        helper.assertTrue(blow.getAmount() == 10f, "only while it is open");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_rinne_gift")
    public static void oneKeyGoesRoundAllThreeEyes(GameTestHelper helper) {
        ServerPlayer player = RinneganGameTests.uchiha(helper, "senju");
        ShinobiData data = RinneganGameTests.data(player);
        Rinnegan.give(player, data, RinneData.Eyes.BOTH);
        helper.assertTrue(EyeFear.of(player) == EyeFear.Dread.RINGS, "the rings are open");
        EyeWheel.tap(player);
        helper.assertTrue(EyeFear.of(player) == EyeFear.Dread.MANGEKYO, "then the Mangekyō: " + EyeFear.of(player));
        EyeWheel.tap(player);
        helper.assertTrue(EyeFear.of(player) == EyeFear.Dread.TOMOE && Mangekyo.look(data.eyes()) == 0, "then the plain Sharingan: " + EyeFear.of(player));
        EyeWheel.tap(player);
        helper.assertTrue(EyeFear.of(player) == EyeFear.Dread.RINGS, "and the rings again: " + EyeFear.of(player));
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_eye_fear", timeoutTicks = 60)
    public static void whoSeesTheRingsRunsFreezesOrSpeaks(GameTestHelper helper) {
        ServerPlayer player = RinneganGameTests.uchiha(helper, "senju");
        ShinobiData data = RinneganGameTests.data(player);
        SparringNinja weak = coward(helper, 1.5f, 2.6f), good = ninja(helper, 45f, 2.6f, 1.5f), great = ninja(helper, 160f, 0.5f, 1.5f);
        data.eyes().setActive(false);
        helper.assertTrue(EyeFear.of(player) == EyeFear.Dread.NONE && !EyeFear.daunted(weak, player), "closed eyes frighten nobody");
        Rinnegan.give(player, data, RinneData.Eyes.BOTH);
        helper.assertTrue(EyeFear.daunted(weak, player) && !EyeFear.daunted(good, player), "the weak don't even pick a fight");
        for (SparringNinja ninja : new SparringNinja[] {weak, good, great}) {
            ninja.setTarget(player);
        }
        helper.assertTrue(EyeFear.meet(weak, player, EyeFear.Dread.RINGS) == EyeFear.Answer.RUNS, "the weak run");
        helper.assertTrue(EyeFear.runsFrom(weak) == player && weak.getTarget() == null, "and let go of whom they were fighting");
        weak.setTarget(player);
        helper.assertTrue(weak.getTarget() == null, "nothing turns them round");
        helper.assertTrue(EyeFear.meet(good, player, EyeFear.Dread.RINGS) == EyeFear.Answer.FREEZES, "the good stand there");
        helper.assertTrue(com.noirm.combat.CombatStates.get(good).phase() == com.noirm.combat.CombatPhase.STAGGER, "for a moment too long");
        helper.assertTrue(com.noirm.combat.CombatStates.get(weak).phase() == com.noirm.combat.CombatPhase.STAGGER, "and so do those who are about to run");
        helper.assertFalse(com.noirm.combat.CombatSystem.isStaggered(great), "not the best");
        helper.assertTrue(EyeFear.meet(great, player, EyeFear.Dread.RINGS) == EyeFear.Answer.SPEAKS && great.getTarget() == player, "the best speak, and fight");
        helper.assertTrue(EyeFear.meet(good, player, EyeFear.Dread.RINGS) == EyeFear.Answer.NONE, "the same eyes surprise nobody twice in a minute");
        helper.assertTrue(EyeFear.answer(NinjaClass.S, true, EyeFear.Dread.TOMOE) == EyeFear.Answer.NONE, "a legend has seen a Sharingan before");
        weak.discard();
        good.discard();
        great.discard();
        helper.succeed();
    }

    /** One of the weak who does what most of them do. */
    private static SparringNinja coward(GameTestHelper helper, float x, float z) {
        for (int i = 0; i < 200; i++) {
            SparringNinja ninja = ninja(helper, 10f, x, z);
            if (!EyeFear.brave(ninja)) {
                return ninja;
            }
            ninja.discard();
        }
        throw new IllegalStateException("two hundred brave ones in a row");
    }

    @GameTest(template = "empty", batch = "noirm_eye_fear_run", timeoutTicks = 160)
    public static void whoRunsGetsAway(GameTestHelper helper) {
        ServerPlayer player = RinneganGameTests.uchiha(helper, "senju");
        ShinobiData data = RinneganGameTests.data(player);
        TestKit.openHall(helper, -4, -6, 26, 9, 5);
        TestKit.settle(helper, -4, -6, 26, 9);
        SparringNinja weak = coward(helper, 6.5f, 1.5f);
        weak.setNoAi(false);
        weak.goalSelector.addGoal(0, new EyeFear.Run(weak)); // (a test ninja without a will of its own has lost its goals)
        Rinnegan.give(player, data, RinneData.Eyes.BOTH);
        double near = weak.distanceTo(player);
        EyeFear.meet(weak, player, EyeFear.Dread.RINGS);
        helper.succeedWhen(() -> {
            helper.assertTrue(weak.distanceTo(player) > near + 4, "away from the eyes: " + weak.distanceTo(player) + ", " + near + " before");
            weak.discard();
        });
    }

    /** The owner: "you can be hit out of it, but it has to be a hard hit". */
    @GameTest(template = "empty", batch = "noirm_rinne_hard_hit", timeoutTicks = 60)
    public static void onlyAHardBlowBreaksAGatheringPush(GameTestHelper helper) {
        ServerPlayer player = RinneganGameTests.uchiha(helper, "senju");
        ShinobiData data = RinneganGameTests.data(player);
        SparringNinja ninja = ninja(helper, 45f, 2.5f, 2.5f);
        Rinnegan.give(player, data, RinneData.Eyes.BOTH);
        data.setChakra(data.getMaxChakra());
        com.noirm.rinnegan.RinneArts.press(player, data, 0, true);
        for (int i = 0; i < 20; i++) {
            com.noirm.rinnegan.RinneArts.tick(player, data); // (a test player isn't in the level's list)
        }
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(com.noirm.rinnegan.RinneArts.firm(player), "it gathers");
            com.noirm.combat.CombatSystem.stun(player, 12);
            helper.assertFalse(com.noirm.combat.CombatSystem.isStaggered(player), "a small blow doesn't move them");
            com.noirm.rinnegan.RinneArts.hardBlow(new net.minecraftforge.event.entity.living.LivingDamageEvent(player, player.damageSources().mobAttack(ninja), player.getMaxHealth() * 0.05f));
            helper.assertTrue(com.noirm.rinnegan.RinneArts.firm(player), "nor does a scratch");
            com.noirm.rinnegan.RinneArts.hardBlow(new net.minecraftforge.event.entity.living.LivingDamageEvent(player, player.damageSources().mobAttack(ninja), player.getMaxHealth() * 0.2f));
            helper.assertTrue(!com.noirm.rinnegan.RinneArts.firm(player) && com.noirm.combat.CombatSystem.isStaggered(player), "a hard one does");
            ninja.discard();
            helper.succeed();
        });
    }

    /** "at max you should be able to just pull the tailed beast", and "extra damage" for the blow that meets them on the way. */
    @GameTest(template = "empty", batch = "noirm_rinne_pull_met", timeoutTicks = 40)
    public static void aMasteredPullMovesBeastsAndMeetsThemWithABlow(GameTestHelper helper) {
        ServerPlayer player = RinneganGameTests.uchiha(helper, "senju");
        ShinobiData data = RinneganGameTests.data(player);
        Rinnegan.give(player, data, RinneData.Eyes.BOTH);
        float first = com.noirm.rinnegan.RinneArts.pulls(player);
        helper.assertTrue(first < 2f, "a person at first: " + first);
        data.eyes().rinne().use(com.noirm.rinnegan.RinnePath.DEVA, com.noirm.rinnegan.RinneMastery.tenths(1f));
        helper.assertTrue(com.noirm.rinnegan.RinneArts.pulls(player) > 40f, "and then a tailed beast: " + com.noirm.rinnegan.RinneArts.pulls(player));
        SparringNinja ninja = ninja(helper, 45f, 1.5f, 5.5f);
        TestKit.face(player, ninja);
        helper.assertTrue(com.noirm.rinnegan.RinneArts.pull(player, 1f) == ninja, "they come");
        LivingHurtEvent met = new LivingHurtEvent(ninja, player.damageSources().playerAttack(player), 10f), late = new LivingHurtEvent(ninja, player.damageSources().playerAttack(player), 10f);
        com.noirm.rinnegan.RinneArts.metOnTheWay(met);
        com.noirm.rinnegan.RinneArts.metOnTheWay(late);
        helper.assertTrue(Math.abs(met.getAmount() - 10f * com.noirm.rinnegan.RinneArts.MET) < 0.01f && late.getAmount() == 10f, "the first blow counts for more: " + met.getAmount());
        ninja.discard();
        helper.succeed();
    }
}
