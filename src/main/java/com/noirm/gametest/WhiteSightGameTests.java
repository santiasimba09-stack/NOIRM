package com.noirm.gametest;

import static com.noirm.gametest.TestKit.*;

import com.noirm.Noirm;
import com.noirm.bounty.NinjaClass;
import com.noirm.clan.Clan;
import com.noirm.dojutsu.BlindSpot;
import com.noirm.dojutsu.Byakugan;
import com.noirm.dojutsu.ByakuganSight;
import com.noirm.dojutsu.SightReport;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import com.noirm.training.TrainingSystem.Stat;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** What an open Byakugan reads in a body, how far it sees, and who finds its blind spot (docs/WAVE_BOTH_EYES.md "Byakugan sight"). */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WhiteSightGameTests {
    private WhiteSightGameTests() {}

    /** Wounds, poison and the jutsu in someone's hands. */
    @GameTest(template = "empty", batch = "noirm_white_sight_reads")
    public static void theWhiteEyeReadsABody(GameTestHelper helper) {
        SparringNinja body = ninja(helper, 1.5f, 1.5f, TestClans.FIRE);
        SightReport.Body well = SightReport.read(body);
        helper.assertTrue(!well.wounded() && !well.is(SightReport.POISON) && well.casting() == null && well.giant() == 0, "nothing is wrong with it");
        helper.assertTrue(well.chakra() > 0.9f, "full of chakra: " + well.chakra());
        body.setHealth(body.getMaxHealth() * 0.4f);
        body.addEffect(new MobEffectInstance(MobEffects.POISON, 200));
        body.addEffect(new MobEffectInstance(MobEffects.CONFUSION, 200));
        SightReport.Body hurt = SightReport.read(body);
        helper.assertTrue(hurt.wounded() && hurt.is(SightReport.POISON) && hurt.is(SightReport.ILL), "wounded, poisoned and ill");
        helper.succeed();
    }

    /** Whoever fights an open white eye long enough learns where it doesn't look, if they are good enough. */
    @GameTest(template = "empty", batch = "noirm_white_sight_blind")
    public static void onlyTheBestFindTheBlindSpot(GameTestHelper helper) {
        SparringNinja best = ninja(helper, 0.5f, 0.5f, TestClans.PLAIN), plain = ninja(helper, 2.5f, 0.5f, TestClans.PLAIN);
        for (Stat stat : new Stat[]{Stat.TAIJUTSU, Stat.SPEED, Stat.VITALITY, Stat.DURABILITY}) {
            best.setStat(stat, 100f);
            plain.setStat(stat, 15f);
        }
        helper.assertTrue(NinjaClass.power(best) >= BlindSpot.NOTICES_FROM, "one of the best");
        ServerPlayer eyes = ProgressGameTests.player(helper);
        ShinobiData data = ShinobiCapability.get(eyes).orElseThrow(IllegalStateException::new);
        data.eyes().setByakugan(true);
        data.eyes().setActive(true);
        eyes.setPos(best.position().add(1, 0, 1));
        helper.assertTrue(BlindSpot.has(eyes), "a fresh eye has a blind spot");
        for (int i = 0; i < BlindSpot.NOTICES_AFTER - 1; i++) {
            BlindSpot.study(plain, eyes);
            helper.assertFalse(BlindSpot.study(best, eyes), "it takes a long fight");
        }
        helper.assertTrue(BlindSpot.study(best, eyes), "now it knows");
        helper.assertFalse(BlindSpot.study(plain, eyes), "an ordinary ninja never does");
        // the way round: standing right in front, then right behind
        eyes.setYRot(0);
        eyes.setYHeadRot(0);
        best.setPos(eyes.position().add(0, 0, -2));
        helper.assertTrue(BlindSpot.wayRound(best, eyes) == 0f && Byakugan.inBlindSpot(eyes, best), "behind the neck");
        best.setPos(eyes.position().add(2, 0, 0)); // at its left
        helper.assertTrue(BlindSpot.wayRound(best, eyes) != 0f, "it still has to go round");
        helper.succeed();
    }

    /** Free up to a hundred blocks; a trained eye sees farther and can leave the body. */
    @GameTest(template = "empty")
    public static void aTrainedEyeSeesFartherAndLeavesTheBody(GameTestHelper helper) {
        helper.assertTrue(ByakuganSight.range(40, 5, 0) > ByakuganSight.range(40, 0, 0), "training widens it");
        helper.assertTrue(ByakuganSight.range(40, 0, 3) > ByakuganSight.range(40, 0, 0), "so does the Sun's Eye");
        helper.assertFalse(ByakuganSight.leavesBody(0, 0), "a new eye stays home");
        helper.assertTrue(ByakuganSight.leavesBody(ByakuganSight.LEAVES_BODY_AT, 0) && ByakuganSight.leavesBody(0, 3), "a trained one, or the Sun's, can go");
        helper.assertTrue(ByakuganSight.travel(5, 0) > ByakuganSight.travel(3, 0), "and goes farther each level");
        helper.succeed();
    }

    private static SparringNinja ninja(GameTestHelper helper, float x, float z, Clan clan) {
        floor(helper);
        SparringNinja ninja = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), x, 1f, z);
        ninja.joinClan(clan);
        return steady(ninja);
    }
}
