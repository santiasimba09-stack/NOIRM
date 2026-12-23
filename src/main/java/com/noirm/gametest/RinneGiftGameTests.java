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
        SparringNinja weak = ninja(helper, 10f, 1.5f, 2.6f), good = ninja(helper, 45f, 2.6f, 1.5f), great = ninja(helper, 160f, 0.5f, 1.5f);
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
        helper.assertTrue(EyeFear.meet(great, player, EyeFear.Dread.RINGS) == EyeFear.Answer.SPEAKS && great.getTarget() == player, "the best speak, and fight");
        helper.assertTrue(EyeFear.meet(good, player, EyeFear.Dread.RINGS) == EyeFear.Answer.NONE, "the same eyes surprise nobody twice in a minute");
        helper.assertTrue(EyeFear.answer(NinjaClass.S, true, EyeFear.Dread.TOMOE) == EyeFear.Answer.NONE, "a legend has seen a Sharingan before");
        weak.discard();
        good.discard();
        great.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_eye_fear_run", timeoutTicks = 100)
    public static void whoRunsGetsAway(GameTestHelper helper) {
        ServerPlayer player = RinneganGameTests.uchiha(helper, "senju");
        ShinobiData data = RinneganGameTests.data(player);
        TestKit.settle(helper, -10, -10, 12, 12);
        SparringNinja weak = ninja(helper, 10f, 1.5f, 3.5f);
        weak.setNoAi(false);
        weak.goalSelector.addGoal(0, new EyeFear.Run(weak)); // (a test ninja without a will of its own has lost its goals)
        Rinnegan.give(player, data, RinneData.Eyes.BOTH);
        Vec3 from = weak.position();
        EyeFear.meet(weak, player, EyeFear.Dread.RINGS);
        helper.succeedWhen(() -> {
            helper.assertTrue(weak.distanceTo(player) > from.distanceTo(player.position()) + 3, "away from the eyes: " + weak.distanceTo(player));
            weak.discard();
        });
    }
}
