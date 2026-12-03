package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.entity.MasterNinja;
import com.noirm.entity.SparringNinja;
import com.noirm.health.HealthCurve;
import com.noirm.master.MasterSystem;
import com.noirm.mission.PlayerRank;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import com.noirm.training.TrainingSystem;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * The feel wave (docs/WAVE_FEEL.md): the NOIRM health curve for players and ninjas, heals that keep their share of the
 * bar, and spars that adapt to the student and can't one-shot.
 */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FeelGameTests {
    private static final ResourceLocation KAKASHI = Noirm.id("kakashi");

    private FeelGameTests() {}

    /** 15 hearts at the start, ~45 as a chunin, ~90 as a jonin, 200+ at the top; past vanilla's 1024 cap for bosses. */
    @GameTest(template = "empty", batch = "noirm_feel_curve")
    public static void healthCurveHitsTheOwnersNumbers(GameTestHelper helper) {
        helper.assertTrue(HealthCurve.player(10, 0) == 30f, "a new player: 30 health (15 hearts)");
        helper.assertTrue(HealthCurve.player(21, PlayerRank.CHUNIN.ordinal()) >= 80f, "a chunin: about 40 hearts");
        helper.assertTrue(HealthCurve.player(36, PlayerRank.JONIN.ordinal()) >= 175f, "a jonin: about 90-100 hearts");
        helper.assertTrue(HealthCurve.player(85, PlayerRank.KAGE_CANDIDATE.ordinal()) >= 400f, "fully trained: 200+ hearts");
        Player player = helper.makeMockPlayer();
        ShinobiData data = ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
        data.career().setRank(PlayerRank.KAGE_CANDIDATE);
        TrainingSystem.applyVitality(player, 400f);
        helper.assertTrue(player.getMaxHealth() > 1024f, "past vanilla's 1024 cap: " + player.getMaxHealth());
        helper.assertTrue(player.getHealth() == player.getMaxHealth(), "full health stays full when the bar grows");
        player.setHealth(100f);
        TrainingSystem.applyVitality(player, 401f);
        helper.assertTrue(player.getHealth() == 100f, "a hurt player keeps their health when the bar grows");
        helper.succeed();
    }

    /** Ninjas use the same curve (with a little extra), and equals end up 3-4x tougher than before at the top. */
    @GameTest(template = "empty", batch = "noirm_feel_npc")
    public static void ninjasFollowTheCurve(GameTestHelper helper) {
        SparringNinja ninja = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 1.5f, 1f, 1.5f);
        ninja.setStat(TrainingSystem.Stat.VITALITY, 100f);
        ninja.setCombatStats(100f, 100f);
        float expected = HealthCurve.npc(100f, 100f) * (float) (double) com.noirm.config.NoirmConfig.NPC_HEALTH.get();
        helper.assertTrue(Math.abs(ninja.getMaxHealth() - expected) < 0.5f, "an S-class ninja: " + ninja.getMaxHealth() + " vs " + expected);
        helper.assertTrue(HealthCurve.npc(100f, 100f) >= 3f * HealthCurve.legacyNpc(100f), "3x+ the old health at the top");
        helper.assertTrue(HealthCurve.ratio(ninja) > 3f, "so their heals scale with it: " + HealthCurve.ratio(ninja));
        ninja.discard();
        helper.succeed();
    }

    /** A heal fills the same share of the bar it used to; a fall hurts the same share too. */
    @GameTest(template = "empty", batch = "noirm_feel_heal")
    public static void healsAndFallsKeepTheirShare(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        ShinobiData data = ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
        data.setVitality(50f);
        TrainingSystem.applyVitality(player, 50f, 0);
        float ratio = HealthCurve.ratio(player);
        helper.assertTrue(ratio > 3f, "the bar is 3x+ bigger at vitality 50: " + ratio);
        player.setHealth(10f);
        player.heal(4f);
        helper.assertTrue(Math.abs(player.getHealth() - (10f + 4f * ratio)) < 0.05f, "a 4-point heal is now " + 4f * ratio + ": " + player.getHealth());
        HealthCurve.healShare(player, 0.25f);
        helper.assertTrue(player.getHealth() > 10f + 4f * ratio + player.getMaxHealth() * 0.24f, "a share heal is a share of the bar");
        helper.succeed();
    }

    /** Kakashi spars at the student's level (x a small edge), never above his own stats, and never one-shots. */
    @GameTest(template = "empty", batch = "noirm_feel_spar", timeoutTicks = 60)
    public static void sparsAdaptToTheStudent(GameTestHelper helper) {
        MasterNinja kakashi = helper.spawnWithNoFreeWill(NoirmEntities.MASTER.get(), 1.5f, 1f, 1.5f);
        kakashi.setMaster(KAKASHI);
        Player player = helper.makeMockPlayer();
        Vec3 at = helper.absoluteVec(new Vec3(0.5, 1, 0.5));
        player.moveTo(at.x, at.y, at.z);
        ShinobiData data = ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
        float full = kakashi.combatTaijutsu();
        kakashi.beginSpar(player);
        float edge = MasterSystem.sparEdge(player, KAKASHI, kakashi.definition());
        helper.assertTrue(edge >= 1.1f && edge <= MasterSystem.SPAR_MAX_EDGE, "a small edge: " + edge);
        helper.assertTrue(kakashi.combatTaijutsu() <= data.getTaijutsu() * MasterSystem.SPAR_MAX_EDGE + 0.01f,
                "against a fresh student he fights at their level: taijutsu " + kakashi.combatTaijutsu() + " (his own " + full + ")");
        float before = player.getHealth();
        player.invulnerableTime = 0;
        player.hurt(kakashi.damageSources().mobAttack(kakashi), 500f);
        helper.assertTrue(player.isAlive() && before - player.getHealth() <= player.getMaxHealth() * MasterSystem.SPAR_HIT_CAP + 0.01f,
                "a Raikiri-sized blow takes at most 12%: " + before + " -> " + player.getHealth());
        kakashi.endSpar(false, "message.noirm.master.called_off");
        // A student far stronger than him: he's capped at his own stats.
        data.setTaijutsu(5000f);
        data.setSpeed(5000f);
        data.setVitality(5000f);
        kakashi.beginSpar(player);
        helper.assertTrue(Math.abs(kakashi.combatTaijutsu() - full) < 0.01f, "never above his own: " + kakashi.combatTaijutsu());
        kakashi.endSpar(false, "message.noirm.master.called_off");
        kakashi.discard();
        helper.succeed();
    }
}
