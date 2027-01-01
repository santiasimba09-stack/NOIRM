package com.noirm.gametest;

import static com.noirm.gametest.TestKit.*;

import com.noirm.Noirm;
import com.noirm.entity.MasterNinja;
import com.noirm.entity.ShadowClone;
import com.noirm.hound.NinjaHound;
import com.noirm.master.ApprenticeRecord;
import com.noirm.master.Apprentices;
import com.noirm.master.Apprenticeship;
import com.noirm.master.BellTest;
import com.noirm.master.MasterBoss;
import com.noirm.master.MasterData;
import com.noirm.master.MasterDefinition;
import com.noirm.master.MasterItems;
import com.noirm.master.MasterPerks;
import com.noirm.master.MasterProgress;
import com.noirm.master.MasterSystem;
import com.noirm.master.MasterWorld;
import com.noirm.master.NinkenPack;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import com.noirm.training.CloneTraining;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The canon masters' apprenticeship (wave "masters", part 1) and Kakashi: bond, arcs, clones, the bells, boss, graduation. */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ApprenticeGameTests {
    private static final ResourceLocation KAKASHI = Noirm.id("kakashi");

    private ApprenticeGameTests() {}

    // ---------------------------------------------------------------- helpers

    private static MasterNinja kakashi(GameTestHelper helper) {
        MasterNinja master = helper.spawnWithNoFreeWill(NoirmEntities.MASTER.get(), 1.5f, 1f, 1.5f);
        master.setMaster(KAKASHI);
        return master;
    }

    private static ShinobiData data(Player player) {
        return ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
    }

    private static MasterDefinition def() {
        return MasterData.get(KAKASHI);
    }

    private static String key(Component c) {
        return c != null && c.getContents() instanceof TranslatableContents t ? t.getKey() : String.valueOf(c);
    }

    private static ShadowClone clone(GameTestHelper helper, Player owner) {
        ShadowClone clone = NoirmEntities.SHADOW_CLONE.get().create(helper.getLevel());
        Vec3 at = helper.absoluteVec(new Vec3(2.5, 1, 0.5));
        clone.moveTo(at.x, at.y, at.z);
        clone.setOwner(owner);
        helper.getLevel().addFreshEntity(clone);
        return clone;
    }

    private static void nextDays(GameTestHelper helper, int days) {
        var level = helper.getLevel().getServer().overworld();
        level.setDayTime(level.getDayTime() + 24000L * days);
    }

    // ---------------------------------------------------------------- data

    @GameTest(template = "empty", batch = "noirm_apprentice")
    public static void kakashiLoadsWithHisApprenticeship(GameTestHelper helper) {
        MasterDefinition def = def();
        helper.assertTrue(def != null && Apprentices.isCanon(def), "kakashi.json loads with an apprenticeship");
        Apprenticeship app = def.apprentice();
        helper.assertTrue(app.arcs().size() >= 10, "a long apprenticeship: " + app.arcs().size() + " arcs");
        helper.assertTrue("bell".equals(def.trial()), "his test is the bell test");
        for (String arc : app.graduation().arcs()) {
            helper.assertTrue(app.arc(arc).isPresent(), "graduation arc exists: " + arc);
        }
        for (MasterDefinition.Lesson lesson : def.lessons()) {
            helper.assertTrue(lesson.arc().isEmpty() || app.arc(lesson.arc()).isPresent(), "lesson's arc exists: " + lesson.id());
            helper.assertTrue(!lesson.teachesJutsu() || com.noirm.jutsu.JutsuData.get(lesson.jutsu()) != null, "lesson jutsu exists: " + lesson.id());
            helper.assertTrue(lesson.teachesJutsu() || MasterPerks.known(lesson), "lesson perk known: " + lesson.id());
        }
        for (ResourceLocation item : app.graduation().items()) {
            helper.assertTrue(net.minecraftforge.registries.ForgeRegistries.ITEMS.containsKey(item), "graduation item exists: " + item);
        }
        for (String id : List.of("raiton/raikiri", "raiton/lightning_clone", "hound/ninken_pack")) {
            helper.assertTrue(com.noirm.jutsu.JutsuData.get(Noirm.id(id)) != null, "jutsu loads: " + id);
        }
        // The classic masters stay classic.
        for (ResourceLocation classic : List.of(MasterData.MIGHT_GUY, MasterData.SCHOLAR, MasterData.MEDIC)) {
            helper.assertFalse(Apprentices.isCanon(MasterData.get(classic)), classic + " has no apprenticeship");
        }
        helper.succeed();
    }

    // ---------------------------------------------------------------- bond

    @GameTest(template = "empty", batch = "noirm_apprentice_bond")
    public static void bondClimbsTiersCappedBeforeTheTest(GameTestHelper helper) {
        floor(helper);
        MasterNinja master = kakashi(helper);
        Player player = helper.makeMockPlayer();
        ShinobiData data = data(player);
        helper.assertTrue(Apprentices.tier(0) == Apprentices.STRANGER && Apprentices.tier(10) == Apprentices.ACQUAINTANCE
                && Apprentices.tier(30) == Apprentices.STUDENT && Apprentices.tier(70) == Apprentices.DISCIPLE
                && Apprentices.tier(150) == Apprentices.SUCCESSOR, "five tiers");
        helper.assertTrue(key(MasterSystem.sparBlocker(player, master)).equals("screen.noirm.master.why.bond"), "a stranger can't take his test");
        Apprentices.addBond(player, data, KAKASHI, 500);
        ApprenticeRecord rec = Apprentices.record(data, KAKASHI);
        helper.assertTrue(rec.bond < Apprentices.TIERS[Apprentices.STUDENT], "before the test the bond stops short of student: " + rec.bond);
        helper.assertTrue(MasterSystem.sparBlocker(player, master) == null, "an acquaintance may take it");
        // Gifts: loved, then not again today; tomorrow a disliked one costs bond.
        rec.bond = 10;
        ItemStack novel = new ItemStack(MasterItems.JOKE_NOVEL.get(), 2);
        helper.assertTrue(Apprentices.gift(player, master, novel), "the joke novel is taken");
        helper.assertTrue(rec.bond == 10 + Apprentices.GIFT_LOVED && novel.getCount() == 1, "he loves it: " + rec.bond);
        helper.assertFalse(Apprentices.gift(player, master, novel), "one gift a day");
        nextDays(helper, 1);
        Apprentices.gift(player, master, new ItemStack(Items.CAKE));
        helper.assertTrue(rec.bond == 10 + Apprentices.GIFT_LOVED + Apprentices.GIFT_DISLIKED, "he dislikes sweets: " + rec.bond);
        // Passing the test makes you his student.
        MasterSystem.passTest(player, KAKASHI);
        helper.assertTrue(Apprentices.tier(rec.bond) == Apprentices.STUDENT, "passed: a student, bond " + rec.bond);
        Apprentices.addBond(player, data, KAKASHI, 100);
        helper.assertTrue(Apprentices.tier(rec.bond) >= Apprentices.DISCIPLE, "and the cap is gone");
        master.discard();
        helper.succeed();
    }

    // ---------------------------------------------------------------- arcs

    @GameTest(template = "empty", batch = "noirm_apprentice_arc")
    public static void arcStepsWaitForTheirProgress(GameTestHelper helper) {
        floor(helper);
        MasterNinja master = kakashi(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        ShinobiData data = data(player);
        MasterSystem.passTest(player, KAKASHI);
        ApprenticeRecord rec = Apprentices.record(data, KAKASHI);
        helper.assertTrue("chakra_feet".equals(rec.arc) && rec.step == 0, "the first arc starts at once: " + rec.arc);
        Apprentices.talk(player, master);
        helper.assertTrue(rec.step == 1, "the story step ends when you talk");
        Apprentices.progress(player, "water_walk", 50);
        helper.assertTrue(rec.step == 1 && rec.progress == 0, "a drill only counts its own event");
        Apprentices.progress(player, "tree_climb", 50);
        helper.assertTrue(rec.step == 1 && rec.progress >= 49, "50 of 90 seconds: " + rec.progress);
        Apprentices.progress(player, "tree_climb", 40);
        helper.assertTrue(rec.step == 2, "90 seconds of climbing: next step");
        Apprentices.progress(player, "water_walk", 90);
        helper.assertTrue(rec.step == 3, "the spar step");
        float bond = rec.bond;
        Apprentices.onSparEnded(player, master, true, false);
        helper.assertTrue(rec.arcsDone.contains("chakra_feet") && rec.bond > bond, "a passed spar ends the arc and raises the bond");
        helper.assertTrue("speed".equals(rec.arc), "the next arc starts: " + rec.arc);
        helper.assertTrue(rec.hasHomework(), "and the master's eye set homework");
        // Speed: story, sprint, a day's wait, spar.
        Apprentices.talk(player, master);
        Apprentices.progress(player, "sprint", 300);
        helper.assertTrue(rec.step == 2, "the wait step");
        Apprentices.talk(player, master);
        Apprentices.tick(player, data);
        helper.assertTrue(rec.step == 2, "a wait step doesn't end the same day");
        nextDays(helper, 1);
        Apprentices.tick(player, data);
        helper.assertTrue(rec.step == 3, "the next day it's over");
        master.discard();
        ProgressGameTests.leave(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_apprentice_clones")
    public static void clonesSpeedUpDrillsAtAFatigueCost(GameTestHelper helper) {
        floor(helper);
        MasterNinja master = kakashi(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        ShinobiData data = data(player);
        MasterSystem.passTest(player, KAKASHI);
        ApprenticeRecord rec = Apprentices.record(data, KAKASHI);
        Apprentices.talk(player, master); // past the story: the tree climbing drill
        Apprentices.progress(player, "tree_climb", 10);
        helper.assertTrue(Math.abs(rec.progress - 10) < 0.01, "alone: 10 seconds count 10, got " + rec.progress);
        float fatigue = CloneTraining.fatigue(player);
        ShadowClone a = clone(helper, player), b = clone(helper, player);
        helper.assertTrue(Apprentices.helpingClones(player) == 2, "two clones drill beside you");
        Apprentices.progress(player, "tree_climb", 10);
        float expected = 10 + 10 * (1 + 2 * CloneTraining.CLONE_TRAIN_SHARE);
        helper.assertTrue(Math.abs(rec.progress - expected) < 0.01, "with two clones: " + rec.progress + " (expected " + expected + ")");
        helper.assertTrue(CloneTraining.fatigue(player) > fatigue, "and the mind tires");
        helper.assertTrue(rec.cloneRemark, "he remarked on the clones");
        a.discard();
        b.discard();
        master.discard();
        ProgressGameTests.leave(helper, player);
        helper.succeed();
    }

    // ---------------------------------------------------------------- the bell test

    @GameTest(template = "empty", batch = "noirm_apprentice_bell", timeoutTicks = 60)
    public static void bellTestNeedsATeammate(GameTestHelper helper) {
        floor(helper);
        MasterNinja master = kakashi(helper);
        Player player = helper.makeMockPlayer();
        player.moveTo(helper.absoluteVec(new Vec3(0.5, 1, 0.5)));
        ShinobiData data = data(player);
        Apprentices.addBond(player, data, KAKASHI, Apprentices.TIERS[Apprentices.ACQUAINTANCE]);
        // 1. Alone: he takes a bell, but keeping it fails.
        helper.assertTrue(BellTest.wants(player, master) && MasterSystem.startSpar(player, master), "the bell test starts");
        helper.assertTrue(BellTest.active(master), "it's a bell test");
        master.invulnerableTime = 0;
        master.hurt(master.damageSources().playerAttack(player), 1f);
        helper.assertTrue(BellTest.trial(master).studentHasBell() && player.getInventory().contains(new ItemStack(MasterItems.TRAINING_BELL.get())),
                "a clean hit takes a bell");
        helper.assertTrue(master.isSparring(), "but taking it alone doesn't pass");
        master.endSpar(false, "message.noirm.master.time_up");
        helper.assertFalse(data.masters().passed(KAKASHI.toString()), "time ran out: failed");
        helper.assertFalse(player.getInventory().contains(new ItemStack(MasterItems.TRAINING_BELL.get())), "the bell goes back");
        helper.assertTrue(Apprentices.record(data, KAKASHI).bellFails == 1, "a failure counts (for his hints)");

        // 2. Putting a teammate first: take the bell, hand it to your clone.
        ShadowClone mate = clone(helper, player);
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(MasterSystem.startSpar(player, master), "a second try");
            master.invulnerableTime = 0;
            master.hurt(master.damageSources().playerAttack(player), 1f);
            helper.assertTrue(BellTest.giveBell(player, mate), "the bell goes to the teammate");
            helper.assertTrue(data.masters().passed(KAKASHI.toString()), "putting a teammate first passes");

            mate.discard();
            master.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "noirm_apprentice_bell_team", timeoutTicks = 40)
    public static void aTeammateTakingTheBellPasses(GameTestHelper helper) {
        floor(helper);
        MasterNinja master = kakashi(helper);
        Player player = helper.makeMockPlayer();
        player.moveTo(helper.absoluteVec(new Vec3(0.5, 1, 0.5)));
        ShinobiData data = data(player);
        Apprentices.addBond(player, data, KAKASHI, Apprentices.TIERS[Apprentices.ACQUAINTANCE]);
        ShadowClone mate = clone(helper, player);
        helper.assertTrue(MasterSystem.startSpar(player, master), "the bell test starts");
        master.invulnerableTime = 0;
        master.hurt(master.damageSources().mobAttack(mate), 1f);
        helper.assertFalse(master.isSparring(), "the clone took the bell: over");
        helper.assertTrue(data.masters().passed(KAKASHI.toString()), "teamwork passes");
        helper.assertTrue(Apprentices.tier(Apprentices.record(data, KAKASHI).bond) == Apprentices.STUDENT, "and you're his student");
        mate.discard();
        master.discard();
        helper.succeed();
    }

    // ---------------------------------------------------------------- lessons

    @GameTest(template = "empty", batch = "noirm_apprentice")
    public static void kakashisLessonsOpenWithTheirArcs(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        ShinobiData data = data(player);
        MasterDefinition def = def();
        MasterSystem.passTest(player, KAKASHI);
        MasterDefinition.Lesson chidori = def.lesson("chidori").orElseThrow();
        helper.assertTrue(key(MasterSystem.lessonBlocker(player, data, KAKASHI, def, chidori)).equals("screen.noirm.master.why.arc"),
                "Chidori waits for its arc");
        ApprenticeRecord rec = Apprentices.record(data, KAKASHI);
        Apprenticeship.Arc copy = def.apprentice().arc("copy").orElseThrow();
        helper.assertTrue(key(Apprentices.arcBlocker(data, KAKASHI, rec, copy)).equals("screen.noirm.master.why.sharingan"),
                "copying needs a Sharingan");
        Apprenticeship.Arc kamui = def.apprentice().arc("kamui").orElseThrow();
        rec.bond = Apprentices.TIERS[Apprentices.DISCIPLE];
        rec.arcsDone.add("copy");
        helper.assertTrue(key(Apprentices.arcBlocker(data, KAKASHI, rec, kamui)).equals("screen.noirm.master.why.mangekyo"),
                "Kamui needs a Mangekyō");
        rec.arcsDone.add("chidori");
        helper.assertFalse(key(MasterSystem.lessonBlocker(player, data, KAKASHI, def, chidori)).equals("screen.noirm.master.why.arc"),
                "with the arc done, Chidori is past that gate");
        // Finishing an arc teaches its lesson (a perk: nothing else stands in the way).
        Apprenticeship.Arc team = def.apprentice().arc("teamwork").orElseThrow();
        Apprentices.startArc(player, data, KAKASHI, rec, team);
        for (int i = 0; i < team.steps().size(); i++) {
            Apprentices.completeStep(player, data, KAKASHI, def, rec);
        }
        helper.assertTrue(rec.arcsDone.contains("teamwork"), "the arc is done");
        helper.assertTrue(MasterPerks.has(data, MasterPerks.TEAM_TACTICS), "and Team Tactics is learned");
        ProgressGameTests.leave(helper, player);
        helper.succeed();
    }

    // ---------------------------------------------------------------- the boss

    @GameTest(template = "empty", batch = "noirm_apprentice_boss", timeoutTicks = 60)
    public static void killedHeReturnsWithAGrudge(GameTestHelper helper) {
        floor(helper);
        MasterNinja master = kakashi(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        ShinobiData data = data(player);
        MasterWorld world = MasterWorld.of(helper.getLevel().getServer());
        world.revive(KAKASHI);
        float calm = master.getMaxHealth();
        master.hurt(master.damageSources().playerAttack(player), 1f);
        helper.assertTrue(master.mode() == MasterNinja.Mode.CALM, "the first hit is a warning");
        master.hurt(master.damageSources().playerAttack(player), 1f);
        helper.assertTrue(master.mode() == MasterNinja.Mode.CALM, "and so is the second: a fist never starts a real fight");
        com.noirm.master.MasterBoss.startBoss(master, player);
        helper.assertTrue(master.mode() == MasterNinja.Mode.BOSS && master.modePlayer() == player, "asking for it does");
        helper.assertTrue(master.getMaxHealth() > calm, "at legend tier: " + calm + " -> " + master.getMaxHealth());
        for (int i = 0; i < 4 && master.isAlive(); i++) {
            master.getPersistentData().putLong("NoirmLastEvasion", helper.getLevel().getGameTime()); // no log this time
            master.invulnerableTime = 0;
            master.hurt(master.damageSources().playerAttack(player), 100000f);
        }
        helper.assertTrue(master.isDeadOrDying(), "he can be killed");
        long today = Apprentices.day(helper.getLevel());
        helper.assertTrue(world.isDead(KAKASHI, today), "gone for a while");
        ApprenticeRecord rec = Apprentices.record(data, KAKASHI);
        helper.assertTrue(rec.grudgeUntil > today, "and he holds a grudge");
        helper.assertTrue(key(MasterSystem.lessonBlocker(player, data, KAKASHI, def(), def().lesson("chidori").orElseThrow()))
                .equals("screen.noirm.master.why.grudge"), "no lessons while it lasts");
        nextDays(helper, def().apprentice().boss().returnDays());
        long later = Apprentices.day(helper.getLevel());
        helper.assertFalse(world.isDead(KAKASHI, later), "he comes back after the return days");
        helper.assertTrue(rec.grudgeUntil > later, "still sore");
        nextDays(helper, def().apprentice().boss().grudgeDays());
        helper.assertTrue(rec.grudgeUntil <= Apprentices.day(helper.getLevel()), "and forgives in the end");
        world.revive(KAKASHI);
        ProgressGameTests.leave(helper, player);
        helper.succeed();
    }

    // ---------------------------------------------------------------- graduation and rivals

    @GameTest(template = "empty", batch = "noirm_apprentice")
    public static void graduationGivesTitleOutfitAndSabre(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        ShinobiData data = data(player);
        MasterDefinition def = def();
        MasterSystem.passTest(player, KAKASHI);
        ApprenticeRecord rec = Apprentices.record(data, KAKASHI);
        rec.arcsDone.addAll(def.apprentice().graduation().arcs().subList(1, def.apprentice().graduation().arcs().size()));
        rec.bond = Apprentices.TIERS[Apprentices.DISCIPLE];
        helper.assertFalse(Apprentices.canGraduate(def, rec), "one arc short: not yet");
        rec.arcsDone.addAll(def.apprentice().graduation().arcs());
        helper.assertTrue(Apprentices.tryGraduate(player, data, KAKASHI, def, rec), "graduates");
        helper.assertTrue(rec.graduated && rec.bond >= Apprentices.TIERS[Apprentices.SUCCESSOR], "his successor");
        helper.assertTrue(data.masters().titles().contains("title.noirm.disciple_kakashi"), "with the title");
        helper.assertTrue(player.getInventory().contains(new ItemStack(com.noirm.weapon.NinjaBlades.WHITE_CHAKRA_SABRE.get())), "his father's sabre");
        helper.assertTrue(player.getInventory().contains(new ItemStack(com.noirm.gear.NoirmGear.COPY_NINJA_VEST.get())), "his outfit");
        helper.assertFalse(Apprentices.tryGraduate(player, data, KAKASHI, def, rec), "only once");
        ProgressGameTests.leave(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_apprentice")
    public static void rivalsWontShareAPupil(GameTestHelper helper) {
        MasterProgress progress = new MasterProgress();
        Apprenticeship rivalOfGuy = new Apprenticeship(List.of(), List.of(), List.of(), List.of(MasterData.MIGHT_GUY), "",
                Apprenticeship.Routine.DEFAULT, 0, 0, List.of(), Apprenticeship.Graduation.NONE, Apprenticeship.Boss.DEFAULT, 0f);
        helper.assertTrue(Apprentices.rivalBlocker(progress, KAKASHI, rivalOfGuy) == null, "no other master: no rivalry");
        progress.pass(MasterData.MIGHT_GUY.toString());
        helper.assertTrue(key(Apprentices.rivalBlocker(progress, KAKASHI, rivalOfGuy)).equals("screen.noirm.master.why.rival"),
                "a pupil of a rival is refused");
        helper.assertTrue(Apprentices.rivalBlocker(progress, KAKASHI, def().apprentice()) == null, "Kakashi has no rivals");
        // Save and load keeps the apprenticeship.
        progress.apprentice(KAKASHI.toString()).bond = 42;
        progress.apprentice(KAKASHI.toString()).arcsDone.add("speed");
        progress.addTitle("title.noirm.disciple_kakashi");
        MasterProgress loaded = new MasterProgress();
        loaded.load(progress.save());
        helper.assertTrue(loaded.apprentice(KAKASHI.toString()).bond == 42 && loaded.apprentice(KAKASHI.toString()).arcsDone.contains("speed")
                && loaded.titles().contains("title.noirm.disciple_kakashi"), "saved and loaded");
        helper.succeed();
    }

    // ---------------------------------------------------------------- the master's eye, aid, the pack

    @GameTest(template = "empty", batch = "noirm_apprentice")
    public static void theMastersEyeSetsHomework(GameTestHelper helper) {
        helper.assertTrue("guards".equals(Apprentices.habitOf(new MasterNinja.SparStats(2, 8, 1, 1))), "takes hits: guard");
        helper.assertTrue("dodges".equals(Apprentices.habitOf(new MasterNinja.SparStats(1, 2, 9, 1))), "only guards: dodge");
        helper.assertTrue("jutsu".equals(Apprentices.habitOf(new MasterNinja.SparStats(5, 1, 1, 0))), "no jutsu: use them");
        Player player = helper.makeMockPlayer();
        ShinobiData data = data(player);
        MasterSystem.passTest(player, KAKASHI);
        ApprenticeRecord rec = Apprentices.record(data, KAKASHI);
        rec.homework = "jutsu";
        rec.homeworkTarget = 2;
        rec.homeworkUntil = Apprentices.day(helper.getLevel()) + 3;
        float bond = rec.bond;
        Apprentices.homework(player, "hits");
        helper.assertTrue(rec.homeworkDone == 0, "only its own kind counts");
        Apprentices.homework(player, "jutsu");
        Apprentices.homework(player, "jutsu");
        helper.assertFalse(rec.hasHomework(), "done");
        helper.assertTrue(rec.bond > bond, "for a bonus");
        // The pattern memory: a master who read a repeated opener sets clean-hit homework.
        floor(helper);
        MasterNinja master = kakashi(helper);
        for (int i = 0; i < 12; i++) {
            com.noirm.combat.PatternMemory.note(master, player, "test_opener");
        }
        helper.assertTrue(com.noirm.combat.PatternMemory.patternsRead(master, player) > 0, "he read the pattern");
        Apprentices.masterEye(player, master, rec);
        helper.assertTrue("hits".equals(rec.homework), "homework from the pattern memory: " + rec.homework);
        helper.assertTrue(com.noirm.combat.PatternMemory.patternsRead(master, player) == 0, "and a fresh eye for next time");
        master.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_apprentice_aid", timeoutTicks = 60)
    public static void aMasterComesToHisDownedPupil(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        ShinobiData data = data(player);
        MasterWorld world = MasterWorld.of(helper.getLevel().getServer());
        world.revive(KAKASHI);
        world.helped(KAKASHI, Long.MIN_VALUE / 2);
        MasterSystem.passTest(player, KAKASHI);
        MasterBoss.forceAid = 1f;
        try {
            Apprentices.record(data, KAKASHI).bond = Apprentices.TIERS[Apprentices.ACQUAINTANCE];
            helper.assertTrue(MasterBoss.comeToAid(player, "downed") == null, "an acquaintance isn't helped");
            Apprentices.record(data, KAKASHI).bond = Apprentices.TIERS[Apprentices.DISCIPLE];
            MasterNinja master = MasterBoss.comeToAid(player, "downed");
            helper.assertTrue(master != null && master.mode() == MasterNinja.Mode.AID && master.modePlayer() == player, "a disciple is");
            helper.assertTrue(MasterBoss.comeToAid(player, "ambush") == null, "not twice in a day");
            master.discard();
            world.setBody(KAKASHI, null);
        } finally {
            MasterBoss.forceAid = -1f;
        }
        ProgressGameTests.leave(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_kakashi_pack", timeoutTicks = 80)
    public static void theNinkenPackPinsItsTargetDown(GameTestHelper helper) {
        floor(helper);
        Player player = helper.makeMockPlayer();
        player.moveTo(helper.absoluteVec(new Vec3(0.5, 1, 0.5)));
        LivingEntity target = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, 2.5f, 1f, 2.5f);
        List<NinjaHound> pack = NinkenPack.spawn(helper.getLevel(), player, target, 3, 40);
        helper.assertTrue(pack.size() == 3 && pack.stream().allMatch(NinkenPack::isPackHound), "three ninken answer");
        helper.assertTrue(pack.get(0).getTarget() == target, "on the target");
        target.hurt(target.damageSources().mobAttack(pack.get(0)), 1f);
        helper.assertTrue(target.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN), "a bite pins it down");
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(pack.stream().allMatch(h -> h.isRemoved()), "and they go home when time is up");
            target.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "noirm_kakashi_lclone", timeoutTicks = 40)
    public static void aLightningCloneBurstsWhenStruck(GameTestHelper helper) {
        floor(helper);
        Player player = helper.makeMockPlayer();
        player.moveTo(helper.absoluteVec(new Vec3(0.5, 1, 0.5)));
        ShadowClone clone = clone(helper, player);
        clone.getPersistentData().putFloat(NinkenPack.LIGHTNING_CLONE, 6f);
        clone.getPersistentData().putInt(NinkenPack.LIGHTNING_CLONE + "Stun", 30);
        LivingEntity foe = helper.spawnWithNoFreeWill(net.minecraft.world.entity.EntityType.ZOMBIE, 2.5f, 1f, 1.5f);
        float health = foe.getHealth();
        clone.dispel();
        helper.assertTrue(foe.getHealth() < health, "the burst hurts whoever is near: " + foe.getHealth());
        helper.assertTrue(foe.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN), "and numbs them");
        foe.discard();
        helper.succeed();
    }
}
