package com.noirm.gametest;

import static com.noirm.gametest.TestKit.*;

import com.noirm.Noirm;
import com.noirm.ally.Crew;
import com.noirm.combat.CombatData;
import com.noirm.combat.CombatSystem;
import com.noirm.combat.StyleSystem;
import com.noirm.entity.MasterNinja;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.jutsu.JutsuData;
import com.noirm.jutsu.ModeSystem;
import com.noirm.master.MasterData;
import com.noirm.master.MasterSystem;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import java.util.List;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Masters (Might Guy): data, the spar, lessons; the Eight Gates and the Front Lotus. */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class MasterGameTests {
    private static final ResourceLocation GATE_1 = Noirm.id("taijutsu/gate_of_opening");
    private static final ResourceLocation GATE_2 = Noirm.id("taijutsu/gate_of_limit");
    private static final ResourceLocation LOTUS = Noirm.id("taijutsu/front_lotus");
    private static final ResourceLocation PEACOCK = Noirm.id("taijutsu/morning_peacock");
    private static final String GUY = MasterData.MIGHT_GUY.toString();

    private MasterGameTests() {}

    @GameTest(template = "empty", batch = "noirm_master_spawn")
    public static void masterComesFromDataAndKeepsThePeace(GameTestHelper helper) {
        floor(helper);
        helper.assertTrue(MasterData.get(MasterData.MIGHT_GUY) != null, "might_guy.json is loaded");
        MasterNinja guy = master(helper);
        helper.assertTrue(guy.definition() != null, "he knows who he is");
        helper.assertTrue(guy.getName().getContents() instanceof TranslatableContents t && t.getKey().equals("master.noirm.might_guy"),
                "named from his data: " + guy.getName());
        helper.assertTrue(Noirm.id("strong_fist").equals(guy.combatStyle()), "fights with the Strong Fist, got " + guy.combatStyle());
        helper.assertTrue(guy.outfit().startsWith("taijutsu_master:"), "wears his jumpsuit look, got " + guy.outfit());
        helper.assertTrue(guy.knownJutsu().isEmpty(), "spars with his body, not jutsu");
        Player player = player(helper);
        CombatSystem.setCombatMode(player, true);
        helper.assertFalse(guy.wouldChallenge(player), "never picks a fight, even with someone in combat mode");
        helper.assertFalse(Crew.recruit(player, guy), "can't be recruited");
        float health = guy.getHealth();
        helper.assertFalse(guy.hurt(guy.damageSources().playerAttack(player), 5f), "outside a spar he isn't hit");
        helper.assertTrue(guy.getHealth() == health && guy.getTarget() == null, "and doesn't fight back");
        // Saved and loaded, he's still Guy.
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        guy.saveWithoutId(tag);
        helper.assertTrue(GUY.equals(tag.getString("Master")), "the master id is saved");
        guy.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_master_spar", timeoutTicks = 60)
    public static void sparEndsWithoutDeathAndRecordsAPass(GameTestHelper helper) {
        floor(helper);
        MasterNinja guy = master(helper);
        Player player = player(helper);
        ShinobiData data = ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
        helper.assertFalse(StyleSystem.available(data).contains(Noirm.id("strong_fist")), "no Strong Fist at taijutsu 10");

        // 1. Guy wins: the student stops at low health, alive, and hasn't passed.
        helper.assertTrue(MasterSystem.startSpar(player, guy), "the spar starts");
        helper.assertTrue(guy.isSparring() && guy.sparPartner() == player, "Guy is sparring the player");
        helper.assertTrue(guy.getMaxHealth() < 80f, "he holds back: " + guy.getMaxHealth() + " health in a spar");
        // A huge blow takes at most SPAR_HIT_CAP of the student's health (no one-shots); blows keep coming until they fall.
        float before = player.getHealth();
        player.invulnerableTime = 0;
        player.hurt(guy.damageSources().mobAttack(guy), 1000f);
        helper.assertTrue(before - player.getHealth() <= player.getMaxHealth() * MasterSystem.SPAR_HIT_CAP + 0.01f,
                "one blow takes at most 12%: " + before + " -> " + player.getHealth());
        helper.assertTrue(guy.isSparring(), "one blow doesn't end it");
        for (int i = 0; i < 20 && guy.isSparring(); i++) {
            player.invulnerableTime = 0;
            player.hurt(guy.damageSources().mobAttack(guy), 1000f);
        }
        helper.assertTrue(player.isAlive() && player.getHealth() >= 1f, "the student survives the beating, health " + player.getHealth());
        helper.assertFalse(guy.isSparring(), "and the spar ends");
        helper.assertFalse(data.masters().passed(GUY), "without a pass");
        player.invulnerableTime = 0;
        player.setHealth(player.getMaxHealth());
        player.hurt(guy.damageSources().mobAttack(guy), 5f);
        helper.assertTrue(player.getHealth() == player.getMaxHealth(), "outside a spar, Guy's hits do nothing");

        // 2. The student wears Guy down: he survives, and the test is passed.
        helper.assertTrue(MasterSystem.startSpar(player, guy), "a second spar");
        guy.invulnerableTime = 0;
        guy.hurt(guy.damageSources().playerAttack(player), 1000f);
        helper.assertTrue(guy.isAlive(), "Guy survives too");
        helper.assertFalse(guy.isSparring(), "the spar ends");
        helper.assertTrue(data.masters().passed(GUY), "and the test is passed");
        helper.assertTrue(StyleSystem.available(data).contains(Noirm.id("strong_fist")), "which grants the Strong Fist below taijutsu 18");
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(guy.getHealth() == guy.getMaxHealth() && guy.getMaxHealth() >= 80f,
                    "back to full strength after: " + guy.getHealth() + "/" + guy.getMaxHealth());

            // 3. Clean hits: six land, the sixth passes.
            helper.assertTrue(MasterSystem.startSpar(player, guy), "a third spar");
            for (int i = 0; i < 6; i++) {
                helper.assertTrue(guy.isSparring(), "still sparring before hit " + (i + 1));
                guy.invulnerableTime = 0;
                guy.hurt(guy.damageSources().playerAttack(player), 1f);
            }
            helper.assertTrue(guy.cleanHits() == 6 && !guy.isSparring(), "six clean hits end it, got " + guy.cleanHits());
            guy.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "noirm_master_lessons")
    public static void lessonsAreEarnedWithTrials(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        ShinobiData data = ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
        var guy = MasterData.MIGHT_GUY;
        var def = MasterData.get(guy);
        helper.assertFalse(MasterSystem.learn(player, guy, "gate_of_opening"), "not before the test");
        MasterSystem.passTest(player, guy);
        // Asking starts the trial (sprint 120 s, defeat 5, pass a spar): no taijutsu, rank or mastery needed.
        helper.assertFalse(MasterSystem.learn(player, guy, "gate_of_opening"), "asking starts the trial instead");
        var why = MasterSystem.lessonBlocker(data, guy, def, def.lesson("gate_of_opening").orElseThrow());
        helper.assertTrue(why != null && why.getContents() instanceof TranslatableContents t && t.getKey().equals("screen.noirm.master.why.trial"),
                "and the screen shows the trial: " + why);
        com.noirm.master.LessonTrials.progress(player, "sprint", 120f);
        for (int i = 0; i < 5; i++) {
            com.noirm.master.LessonTrials.progress(player, "kill", 1f);
        }
        helper.assertFalse(data.jutsu().knows(GATE_1), "not until the last step");
        com.noirm.master.LessonTrials.onSparEnded(player, guy, false);
        helper.assertFalse(data.jutsu().knows(GATE_1), "a lost spar doesn't count");
        com.noirm.master.LessonTrials.onSparEnded(player, guy, true);
        helper.assertTrue(data.jutsu().knows(GATE_1), "trial passed: the Gate of Opening, at taijutsu " + data.getTaijutsu());
        helper.assertFalse(MasterSystem.learn(player, guy, "gate_of_opening"), "a lesson is learned once");
        // The chain still runs in order.
        helper.assertTrue(MasterSystem.lessonBlocker(data, guy, def, def.lesson("morning_peacock").orElseThrow()) != null,
                "the Peacock needs the Gate of Limit lesson first");
        MasterSystem.learn(player, guy, "front_lotus");
        for (int i = 0; i < 10; i++) {
            com.noirm.master.LessonTrials.progress(player, "jutsu:" + GATE_1, 1f);
        }
        com.noirm.master.LessonTrials.onSparEnded(player, guy, true);
        helper.assertTrue(data.jutsu().knows(LOTUS), "the Front Lotus after its own trial");
        helper.succeed();
    }

    /** No lesson of any master asks for a rank, a stat or a mastery level (owner, wave "feel"). */
    @GameTest(template = "empty", batch = "noirm_master_lessons")
    public static void noLessonHasARankStatOrMasteryGate(GameTestHelper helper) {
        var resources = helper.getLevel().getServer().getResourceManager()
                .listResources("masters", path -> path.getPath().endsWith(".json"));
        helper.assertTrue(resources.size() >= 6, "the masters' files: " + resources.size());
        for (var entry : resources.entrySet()) {
            try (var reader = entry.getValue().openAsReader()) {
                var json = com.google.gson.JsonParser.parseReader(reader).getAsJsonObject();
                helper.assertFalse(json.has("test") && json.getAsJsonObject("test").has("min_taijutsu"), entry.getKey() + ": no taijutsu to spar");
                for (var element : json.has("lessons") ? json.getAsJsonArray("lessons") : new com.google.gson.JsonArray()) {
                    var lesson = element.getAsJsonObject();
                    for (String gate : List.of("taijutsu", "speed", "control", "rank", "mastery")) {
                        helper.assertFalse(lesson.has(gate), entry.getKey() + " / " + lesson.get("id") + " has a " + gate + " gate");
                    }
                    helper.assertTrue(lesson.has("trial") || lesson.has("arc") || lesson.has("service"),
                            entry.getKey() + " / " + lesson.get("id") + " is earned with a trial or an arc");
                }
            } catch (java.io.IOException e) {
                helper.fail("can't read " + entry.getKey());
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_master_gates", timeoutTicks = 120)
    public static void gatesHaveATimeLimitNotSelfDamage(GameTestHelper helper) {
        floor(helper);
        SparringNinja ninja = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 1.5f, 1f, 1.5f);
        ninja.joinClan(TestClans.PLAIN);
        ninja.sealBeast(0);
        ninja.setInvulnerable(false);
        ninja.setCombatStats(10f, 10f); // an untrained body: the base time limit
        var lotus = JutsuData.get(LOTUS);
        helper.assertTrue(JutsuCaster.checkRequirements(ninja, LOTUS, lotus) == JutsuCaster.Result.NEEDS_GATE, "the Lotus needs a gate open");
        helper.assertFalse(com.noirm.jutsu.EightGates.unlimited(ninja, 1), "an untrained body has a time limit");
        helper.assertTrue(JutsuCaster.npcCast(ninja, GATE_1, 1f), "open the Gate of Opening");
        helper.assertTrue(ModeSystem.gateTier(ninja) == 1, "gate tier 1 is open");
        helper.assertTrue(ModeSystem.damageMultiplier(ninja) > 1.4f && ModeSystem.actionSpeed(ninja) > 1.2f, "harder, faster taijutsu");
        helper.assertTrue(JutsuCaster.checkRequirements(ninja, LOTUS, lotus) == JutsuCaster.Result.OK, "now the Lotus can be used");
        helper.assertTrue(JutsuCaster.checkRequirements(ninja, PEACOCK, JutsuData.get(PEACOCK)) == JutsuCaster.Result.NEEDS_GATE,
                "the Morning Peacock needs the second tier");
        float full = ninja.getHealth();
        helper.runAfterDelay(40, () -> {
            helper.assertTrue(ninja.getHealth() >= full, "the gate no longer burns health: " + ninja.getHealth() + " of " + full);
            ModeSystem.end(ninja);
            // A trained body: the limit grows, and past the line it's gone.
            float base = com.noirm.jutsu.EightGates.limitSeconds(ninja, 1);
            ninja.setCombatStats(10f, 25f);
            float trained = com.noirm.jutsu.EightGates.limitSeconds(ninja, 1);
            helper.assertTrue(trained > base, "training lengthens the gate: " + base + "s -> " + trained + "s");
            helper.assertTrue(com.noirm.jutsu.EightGates.limitSeconds(ninja, 2) < trained, "the second gate is harder to hold");
            ninja.setCombatStats(10f, com.noirm.jutsu.EightGates.UNLIMITED_AVERAGE[1] + 1);
            helper.assertTrue(com.noirm.jutsu.EightGates.unlimited(ninja, 1), "a trained body holds the first gate with no limit");
            helper.assertTrue(com.noirm.jutsu.EightGates.limitTicks(ninja, 1) == Long.MAX_VALUE, "no time limit");
            // Time's up: the gate slams shut without hurting, and can't reopen until the body recovers.
            ninja.setCombatStats(10f, 10f);
            com.noirm.jutsu.EightGates.slamShut(ninja, 1);
            helper.assertTrue(ninja.getHealth() >= full, "slamming shut doesn't hurt");
            helper.assertTrue(JutsuCaster.checkRequirements(ninja, GATE_1, JutsuData.get(GATE_1)) == JutsuCaster.Result.TOO_HURT,
                    "and won't open again on a worn-out body");
            com.noirm.jutsu.EightGates.rest(ninja);
            helper.assertTrue(JutsuData.get(GATE_2).mode().orElseThrow().gate() == 2, "the Gate of Limit is tier 2");
            clearAround(helper);
        });
    }

    @GameTest(template = "empty", batch = "noirm_master_lotus", timeoutTicks = 100)
    public static void frontLotusLaunchesAndKnocksDown(GameTestHelper helper) {
        floor(helper);
        SparringNinja caster = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 1.5f, 1f, 0.5f);
        caster.joinClan(TestClans.PLAIN);
        caster.sealBeast(0);
        caster.setCombatStyle(CombatData.DEFAULT_STYLE);
        SparringNinja target = helper.spawn(NoirmEntities.SPARRING_NINJA.get(), 1.5f, 1f, 2.0f);
        target.joinClan(TestClans.PLAIN);
        target.sealBeast(0);
        target.setCombatStyle(CombatData.DEFAULT_STYLE);
        face(caster, target);
        double startY = target.getY();
        float startHealth = target.getHealth();
        helper.assertTrue(JutsuCaster.npcCast(caster, GATE_1, 1f), "open the gate");
        helper.assertTrue(JutsuCaster.npcCast(caster, LOTUS, 1f), "the Front Lotus");
        boolean[] launched = {false};
        helper.onEachTick(() -> {
            if (target.getY() > startY + 0.8) {
                launched[0] = true;
            }
            if (launched[0] && target.onGround() && target.getHealth() < startHealth * 0.85f && CombatSystem.isStaggered(target)) {
                helper.assertTrue(target.isAlive(), "a sparring-weight Lotus doesn't kill a fresh ninja");
                ModeSystem.end(caster);
                clearAround(helper); // launched high, slammed down, knocked flat
            }
        });
    }

    // ------------------------------------------------------------ helpers

    private static MasterNinja master(GameTestHelper helper) {
        MasterNinja guy = helper.spawnWithNoFreeWill(NoirmEntities.MASTER.get(), 1.5f, 1f, 1.5f);
        guy.setMaster(MasterData.MIGHT_GUY);
        return guy;
    }

    /** A mock player standing in the test area (a spar ends if the student is far away). */
    private static Player player(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        Vec3 at = helper.absoluteVec(new Vec3(0.5, 1, 0.5));
        player.moveTo(at.x, at.y, at.z);
        return player;
    }
}
