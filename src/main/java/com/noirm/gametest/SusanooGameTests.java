package com.noirm.gametest;

import static com.noirm.gametest.TestKit.face;
import static com.noirm.gametest.TestKit.floor;
import static com.noirm.gametest.TestKit.steady;

import com.noirm.Noirm;
import com.noirm.combat.AttackInput;
import com.noirm.combat.Struggle;
import com.noirm.dojutsu.BlindFight;
import com.noirm.dojutsu.MangekyoPattern;
import com.noirm.dojutsu.Susanoo;
import com.noirm.dojutsu.SusanooArms;
import com.noirm.dojutsu.SusanooMove;
import com.noirm.dojutsu.SusanooTactics;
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
        for (int stage = 1; stage <= Susanoo.WHOLE; stage++) {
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

    /** Under a low roof it won't grow, and one already standing draws in; in the open it grows. */
    @GameTest(template = "empty", batch = "noirm_sus_room")
    public static void susanooStandsOnlyWhereItHasRoom(GameTestHelper helper) {
        Player player = MangekyoTestKit.user(helper, MangekyoPattern.ITACHI);
        MangekyoTestKit.data(player).eyes().arts().setSusanooXp(600);
        roof(helper, net.minecraft.world.level.block.Blocks.STONE);
        MangekyoTestKit.raise(player);
        helper.assertTrue(Susanoo.stage(player) == 1, "three blocks of room: only the ribs, got " + Susanoo.stage(player));
        roof(helper, net.minecraft.world.level.block.Blocks.AIR);
        grow(player);
        helper.assertTrue(Susanoo.stage(player) == 3, "the open sky: all of it, got " + Susanoo.stage(player));
        roof(helper, net.minecraft.world.level.block.Blocks.OAK_LEAVES);
        grow(player);
        helper.assertTrue(Susanoo.stage(player) == 3, "leaves are no roof");
        roof(helper, net.minecraft.world.level.block.Blocks.STONE);
        grow(player);
        helper.assertTrue(Susanoo.stage(player) < 3, "stone is: it draws in, got " + Susanoo.stage(player));
        roof(helper, net.minecraft.world.level.block.Blocks.AIR);
        Susanoo.dismiss(player);
        helper.succeed();
    }

    /** Two giants swing at each other: the weapons lock, and whoever gives way has theirs cracked. */
    @GameTest(template = "empty", batch = "noirm_sus_clash")
    public static void twoSusanooLockTheirWeapons(GameTestHelper helper) {
        Player player = MangekyoTestKit.user(helper, MangekyoPattern.MADARA);
        MangekyoTestKit.data(player).eyes().arts().setSusanooXp(600);
        MangekyoTestKit.raise(player);
        SparringNinja foe = rival(helper, player);
        face(player, foe);
        face(foe, player);
        float mine = Susanoo.strength(player), theirs = Susanoo.strength(foe);
        helper.assertTrue(Susanoo.strike(foe, AttackInput.LIGHT) && Susanoo.strike(player, AttackInput.LIGHT), "both swing");
        for (int i = 0; i < 9 && !Struggle.isStruggling(player); i++) {
            MangekyoTestKit.fill(MangekyoTestKit.data(player));
            Susanoo.tick(player);
            Susanoo.tick(foe);
        }
        Struggle lock = Struggle.of(player);
        helper.assertTrue(lock != null && lock == Struggle.of(foe) && lock.kind() == Struggle.Kind.GIANT, "the weapons lock");
        helper.assertTrue(Susanoo.strength(player) == mine && Susanoo.strength(foe) == theirs, "neither blow landed");
        helper.assertFalse(Susanoo.strike(foe, AttackInput.HEAVY) && Susanoo.landsIn(foe) > 4, "no swinging out of it");
        lock.push(2f); // A (whose blow met the other's) bears down
        helper.runAfterDelay(3, () -> {
            helper.assertTrue(!Struggle.isStruggling(player), "decided");
            helper.assertTrue(lock.outcome() == Struggle.Outcome.A_WINS, "A won");
            float lost = Math.max(mine - Susanoo.strength(player), theirs - Susanoo.strength(foe));
            helper.assertTrue(lost >= Susanoo.CLASH_LOSS - 0.1f, "the loser's giant pays for it, lost " + lost);
            Susanoo.dismiss(player);
            Susanoo.dismiss(foe);
            foe.discard();
            helper.succeed();
        });
    }

    /** What a ninja does about a giant: raises its own if it can, keeps out of reach if it can't, fights from inside. */
    @GameTest(template = "empty", batch = "noirm_sus_tactics")
    public static void ninjasReactToASusanoo(GameTestHelper helper) {
        Player player = MangekyoTestKit.user(helper, MangekyoPattern.MADARA);
        MangekyoTestKit.data(player).eyes().arts().setSusanooXp(600);
        SparringNinja plain = steady(helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 2.5f, 1f, 1.5f));
        helper.assertTrue(SusanooTactics.tick(plain, player, 2) == SusanooTactics.Answer.NONE, "no giant: the fight as always");
        MangekyoTestKit.raise(player);
        helper.assertTrue(SusanooTactics.tick(plain, player, 2) == SusanooTactics.Answer.JUTSU, "without one: out of reach, and jutsu");
        plain.discard();
        SparringNinja uchiha = rival(helper, player);
        helper.assertTrue(Susanoo.stage(uchiha) >= 2, "a Mangekyō ninja's own stands");
        face(uchiha, player);
        boolean swung = false;
        for (int i = 0; i < 200 && !swung; i++) {
            helper.assertTrue(SusanooTactics.tick(uchiha, player, 3) == SusanooTactics.Answer.DONE, "inside its own it fights with it");
            swung = Susanoo.landsIn(uchiha) >= 0;
        }
        helper.assertTrue(swung, "and it swings");
        Susanoo.dismiss(uchiha);
        Susanoo.dismiss(player);
        com.noirm.combat.CombatSystem.setGuard(uchiha, false);
        uchiha.discard();
        helper.succeed();
    }

    /** Without sight you hear steps; with practice further, and even a breath. */
    @GameTest(template = "empty", batch = "noirm_blind_fight")
    public static void theBlindHearWhatMoves(GameTestHelper helper) {
        Player player = MangekyoTestKit.user(helper, MangekyoPattern.ITACHI);
        ShinobiData data = MangekyoTestKit.data(player);
        helper.assertFalse(BlindFight.isBlind(player), "it sees");
        data.eyes().setStrain(100f);
        helper.assertTrue(BlindFight.isBlind(player), "eyes gone dark");
        SparringNinja foe = steady(helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 2.5f, 1f, 0.5f));
        BlindFight.listen(player, data);
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(BlindFight.listen(player, data) == 0, "whoever stands still is lost to a beginner");
            foe.setPos(foe.getX(), foe.getY(), foe.getZ() + 1.4);
            foe.setOnGround(true);
        });
        helper.runAfterDelay(4, () -> {
            helper.assertTrue(BlindFight.listen(player, data) >= 1, "a step rings");
            helper.assertTrue(BlindFight.level(data) == 1, "level 1");
            data.eyes().arts().addHearingXp(BlindFight.LEVEL_XP[2]);
            helper.assertTrue(BlindFight.level(data) == 3, "learned");
            foe.discard();
            helper.succeed();
        });
    }

    /** On legs its user hangs in its breast: higher eyes, longer strides, and nothing of it left when it goes. */
    @GameTest(template = "empty", batch = "noirm_sus_whole")
    public static void theWholeBodyCarriesItsUser(GameTestHelper helper) {
        Player player = MangekyoTestKit.user(helper, MangekyoPattern.MADARA);
        float eyes = player.getEyeHeight(), step = player.getStepHeight();
        double speed = player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
        MangekyoTestKit.data(player).eyes().arts().setSusanooXp(Susanoo.STAGE_XP[Susanoo.WHOLE]);
        MangekyoTestKit.raise(player);
        helper.assertTrue(Susanoo.stage(player) == Susanoo.WHOLE, "it stands whole, got " + Susanoo.stage(player));
        helper.assertTrue(player.getEyeHeight() > 10 && player.getBbHeight() > 11, "its user's eyes are in its breast, at " + player.getEyeHeight());
        helper.assertTrue(player.getStepHeight() > step + 2, "it steps over a wall, " + player.getStepHeight());
        helper.assertTrue(player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) > speed * 1.2, "and strides");
        helper.assertFalse(player.getAbilities().mayfly, "without wings");
        Susanoo.wear(player, true);
        helper.assertTrue(player.getEyeHeight() == eyes, "worn close they stand on the ground again");
        Susanoo.wear(player, false);
        grow(player);
        helper.assertTrue(player.getEyeHeight() > 10, "let out it rises again");
        Susanoo.dismiss(player);
        helper.assertTrue(player.getEyeHeight() == eyes && player.getStepHeight() == step
                && Math.abs(player.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) - speed) < 1e-4, "nothing of it is left");
        helper.succeed();
    }

    /** Only eyes that never fade raise the colossus; it flies, and it holds the weapon of the eyes they took in. */
    @GameTest(template = "empty", batch = "noirm_sus_colossus")
    public static void eternalEyesRaiseTheColossus(GameTestHelper helper) {
        Player player = MangekyoTestKit.user(helper, MangekyoPattern.MADARA);
        player.getAbilities().mayfly = false;
        ShinobiData data = MangekyoTestKit.data(player);
        data.eyes().arts().setSusanooXp(9000);
        helper.assertTrue(Susanoo.earned(player) == Susanoo.WHOLE, "mortal eyes stop at the whole body");
        data.eyes().setDonorPattern(MangekyoPattern.SASUKE.ordinal());
        data.eyes().setEternal(true);
        MangekyoTestKit.raise(player);
        grow(player);
        helper.assertTrue(Susanoo.stage(player) == Susanoo.COLOSSUS, "Eternal ones don't, got " + Susanoo.stage(player));
        helper.assertTrue(player.getEyeHeight() > 17 && player.getAbilities().mayfly, "it stands over the trees and can fly");
        SusanooArms before = Susanoo.armsOf(player);
        helper.assertTrue(Susanoo.otherArms(player) == MangekyoPattern.SASUKE.arms() && Susanoo.change(player), "it has the donor's weapon too");
        helper.assertTrue(Susanoo.armsOf(player) == MangekyoPattern.SASUKE.arms() && Susanoo.otherArms(player) == before, "drawn, the other laid down");
        Susanoo.dismiss(player);
        helper.assertFalse(player.getAbilities().mayfly, "without it, no wings");
        helper.succeed();
    }

    /** From the warrior on it lands with a shock; and crouched inside, the hands are the user's own. */
    @GameTest(template = "empty", batch = "noirm_sus_shock")
    public static void theWarriorLandsWithAShock(GameTestHelper helper) {
        TestKit.clearStrays(helper, 16);
        Player player = MangekyoTestKit.user(helper, MangekyoPattern.MADARA);
        helper.assertTrue(Susanoo.shock(player, 3) == -1, "a body alone doesn't");
        MangekyoTestKit.data(player).eyes().arts().setSusanooXp(600);
        MangekyoTestKit.raise(player);
        SparringNinja foe = steady(helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 2.5f, 1f, 1.5f));
        float health = foe.getHealth();
        helper.assertTrue(Susanoo.shock(player, 0.3f) == 0, "a step is no jump");
        helper.assertTrue(Susanoo.shock(player, 1.3f) == 1 && foe.getHealth() < health && foe.getDeltaMovement().y > 0.2, "a jump throws them over");
        helper.assertTrue(Susanoo.shock(player, 1.3f) == 0, "not twice in a breath");
        player.setShiftKeyDown(true);
        helper.assertFalse(Susanoo.strike(player, AttackInput.LIGHT), "crouched, their own hands");
        player.setShiftKeyDown(false);
        helper.assertTrue(Susanoo.strike(player, AttackInput.LIGHT), "standing, the giant's");
        Susanoo.dismiss(player);
        foe.discard();
        TestKit.clearStrays(helper);
        helper.succeed();
    }

    /** Blind, whoever once stood in the warrior still raises it, for twice the chakra. */
    @GameTest(template = "empty", batch = "noirm_sus_blind")
    public static void theBlindRaiseItForDouble(GameTestHelper helper) {
        Player player = MangekyoTestKit.user(helper, MangekyoPattern.MADARA);
        player.getAbilities().instabuild = false;
        ShinobiData data = MangekyoTestKit.data(player);
        data.eyes().arts().setSusanooXp(Susanoo.STAGE_XP[Susanoo.WARRIOR] - 1);
        data.eyes().setStrain(100f);
        helper.assertFalse(com.noirm.dojutsu.Mangekyo.canUse(player, null), "blind too soon: gone");
        data.eyes().arts().setSusanooXp(Susanoo.STAGE_XP[Susanoo.WARRIOR]);
        MangekyoTestKit.fill(data);
        float before = data.getChakra();
        helper.assertTrue(com.noirm.dojutsu.Mangekyo.canUse(player, null) && Susanoo.summon(player, 1f), "the hands remember");
        helper.assertTrue(Math.abs(before - data.getChakra() - Susanoo.SUMMON_COST * Susanoo.BLIND_COST) < 0.5f, "for double, paid " + (before - data.getChakra()));
        Susanoo.tick(player);
        helper.assertTrue(Susanoo.isActive(player), "and it stands");
        Susanoo.dismiss(player);
        helper.succeed();
    }

    private static SparringNinja rival(GameTestHelper helper, Player against) {
        SparringNinja foe = steady(helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 2.5f, 1f, 1.5f));
        com.noirm.dojutsu.MangekyoNpcs.makeMangekyo(foe, foe.getRandom(), MangekyoPattern.SASUKE);
        foe.setTarget(against); // with nobody to fight it would let go
        Susanoo.summon(foe, 1f);
        for (int i = 0; i < 170; i++) {
            foe.tryUseChakra(-0.5f);
            Susanoo.tick(foe);
        }
        return foe;
    }

    private static void grow(Player player) {
        for (int i = 0; i < 200; i++) {
            player.tickCount++;
            MangekyoTestKit.fill(MangekyoTestKit.data(player));
            Susanoo.tick(player);
        }
    }

    private static void roof(GameTestHelper helper, net.minecraft.world.level.block.Block block) {
        for (int x = -1; x < 4; x++) {
            for (int z = -1; z < 4; z++) {
                helper.setBlock(x, 4, z, block);
            }
        }
    }
}
