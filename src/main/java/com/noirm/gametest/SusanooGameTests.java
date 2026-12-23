package com.noirm.gametest;

import static com.noirm.gametest.TestKit.face;
import static com.noirm.gametest.TestKit.floor;
import static com.noirm.gametest.TestKit.steady;

import com.noirm.Noirm;
import com.noirm.combat.AttackInput;
import com.noirm.dojutsu.MangekyoPattern;
import com.noirm.dojutsu.Susanoo;
import com.noirm.dojutsu.SusanooArms;
import com.noirm.dojutsu.SusanooMove;
import com.noirm.entity.SparringNinja;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Susanoo (docs/WAVE_MANGEKYO.md): how it grows, what it takes, what it deals, who stands in it. */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class SusanooGameTests {
    private SusanooGameTests() {}

    @GameTest(template = "empty", batch = "noirm_sus_grow")
    public static void susanooRisesOnlyAsFarAsItWasTrained(GameTestHelper helper) {
        Player player = MangekyoTestKit.user(helper, MangekyoPattern.ITACHI);
        ShinobiData data = MangekyoTestKit.data(player);
        for (int stage = 1; stage <= Susanoo.MAX_STAGE; stage++) {
            data.eyes().arts().setSusanooXp(Susanoo.STAGE_XP[stage]);
            helper.assertTrue(Susanoo.earned(player) == stage, "training for stage " + stage);
            MangekyoTestKit.raise(player);
            helper.assertTrue(Susanoo.stage(player) == stage, "it stops at stage " + stage + ", got " + Susanoo.stage(player));
            helper.assertTrue(Susanoo.strike(player, AttackInput.LIGHT) == (stage > 1), "ribs have no arms to strike with, stage " + stage);
            Susanoo.dismiss(player);
            helper.assertTrue(!Susanoo.isActive(player), "let go");
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_sus_guard")
    public static void susanooTakesTheBlowAndBreaks(GameTestHelper helper) {
        Player player = MangekyoTestKit.user(helper, MangekyoPattern.MADARA);
        MangekyoTestKit.data(player).eyes().arts().setSusanooXp(600);
        MangekyoTestKit.raise(player);
        SparringNinja foe = steady(helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 2.5f, 1f, 1.5f));
        float full = Susanoo.strength(player), health = player.getHealth();
        player.invulnerableTime = 0;
        player.hurt(player.damageSources().mobAttack(foe), 10f);
        float lost = health - player.getHealth();
        helper.assertTrue(lost <= 10f * Susanoo.DEFENSE[3] + 0.6f, "the warrior lets almost nothing through, lost " + lost);
        helper.assertTrue(Susanoo.strength(player) < full, "but it takes the blow itself");
        for (int i = 0; i < 40 && Susanoo.isActive(player); i++) {
            player.setHealth(player.getMaxHealth());
            player.invulnerableTime = 0;
            player.hurt(player.damageSources().mobAttack(foe), 40f);
        }
        helper.assertTrue(!Susanoo.isActive(player), "enough blows break it");
        foe.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_sus_through")
    public static void whatEntersByTheEyesPassesSusanoo(GameTestHelper helper) {
        Player player = MangekyoTestKit.user(helper, MangekyoPattern.SASUKE);
        MangekyoTestKit.data(player).eyes().arts().setSusanooXp(600);
        MangekyoTestKit.raise(player);
        float strength = Susanoo.strength(player), health = player.getHealth();
        player.invulnerableTime = 0;
        Susanoo.through(() -> player.hurt(player.damageSources().magic(), 4f));
        helper.assertTrue(health - player.getHealth() > 3f, "all of it arrives, lost " + (health - player.getHealth()));
        helper.assertTrue(Susanoo.strength(player) == strength, "Susanoo itself never felt it");
        Susanoo.dismiss(player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_sus_blow")
    public static void susanooStrikesAndHolds(GameTestHelper helper) {
        TestKit.clearStrays(helper, 16);
        Player player = MangekyoTestKit.user(helper, MangekyoPattern.THORN_CROWN);
        MangekyoTestKit.data(player).eyes().arts().setSusanooXp(600);
        MangekyoTestKit.raise(player);
        SparringNinja foe = steady(helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 2.5f, 1f, 1.5f));
        face(player, foe);
        float health = foe.getHealth();
        helper.assertTrue(Susanoo.land(player, SusanooMove.SLASH_R) == 1 && foe.getHealth() < health, "the sword lands");
        helper.assertTrue(Susanoo.land(player, SusanooMove.GRAB) == 1 && Susanoo.held(player) == foe, "the hand closes on them");
        Susanoo.dismiss(player);
        helper.assertTrue(Susanoo.held(player) == null, "and opens when it goes");
        foe.discard();
        TestKit.clearStrays(helper);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_sus_worn")
    public static void wornCloseItIsArmour(GameTestHelper helper) {
        Player player = MangekyoTestKit.user(helper, MangekyoPattern.MADARA);
        MangekyoTestKit.data(player).eyes().arts().setSusanooXp(600);
        MangekyoTestKit.raise(player);
        Susanoo.wear(player, true);
        helper.assertTrue(Susanoo.isWorn(player), "drawn in close");
        helper.assertTrue(Susanoo.defenseMultiplier(player) == Susanoo.DEFENSE[2], "it guards less than the giant");
        helper.assertTrue(!Susanoo.strike(player, AttackInput.LIGHT), "your own hands fight again");
        Susanoo.wear(player, false);
        helper.assertTrue(!Susanoo.isWorn(player) && Susanoo.isActive(player), "and let out again");
        Susanoo.dismiss(player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_sus_inside")
    public static void crewStandInsideIt(GameTestHelper helper) {
        Player player = MangekyoTestKit.user(helper, MangekyoPattern.ITACHI);
        MangekyoTestKit.data(player).eyes().arts().setSusanooXp(600);
        MangekyoTestKit.raise(player);
        SparringNinja mate = steady(helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 1.5f, 1f, 1.5f));
        SparringNinja other = steady(helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 1.5f, 1f, 0.5f));
        mate.joinCrew(player.getUUID());
        helper.assertTrue(Susanoo.shelter(mate) == player, "a crew mate this near is inside");
        helper.assertTrue(Susanoo.shelter(other) == null, "a stranger isn't");
        Susanoo.dismiss(player);
        mate.discard();
        other.discard();
        helper.succeed();
    }

    /** Every weapon has a pattern that brings it, and every pattern a Susanoo colour. */
    @GameTest(template = "empty", batch = "noirm_sus_arms")
    public static void everyWeaponHasAPattern(GameTestHelper helper) {
        for (SusanooArms arms : SusanooArms.values()) {
            helper.assertTrue(java.util.Arrays.stream(MangekyoPattern.values()).anyMatch(p -> p.arms() == arms), "a pattern with " + arms);
        }
        for (MangekyoPattern pattern : MangekyoPattern.values()) {
            helper.assertTrue(pattern.rollColor(helper.getLevel().random) != 0, "a colour for " + pattern);
        }
        helper.succeed();
    }
}
