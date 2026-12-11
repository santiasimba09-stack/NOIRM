package com.noirm.gametest;

import static com.noirm.gametest.TestKit.*;

import com.noirm.Noirm;
import com.noirm.combat.Evasions;
import com.noirm.dna.Desecration;
import com.noirm.dna.Samples;
import com.noirm.entity.MasterNinja;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.JutsuContext;
import com.noirm.jutsu.JutsuData;
import com.noirm.master.ApprenticeRecord;
import com.noirm.master.Apprentices;
import com.noirm.master.Apprenticeship;
import com.noirm.master.MasterBoss;
import com.noirm.master.MasterData;
import com.noirm.master.MasterDefinition;
import com.noirm.master.MasterSystem;
import com.noirm.orochimaru.CellStudies;
import com.noirm.orochimaru.CurseMark;
import com.noirm.orochimaru.DarkBargain;
import com.noirm.orochimaru.EdoTensei;
import com.noirm.orochimaru.Hideouts;
import com.noirm.orochimaru.Kabuto;
import com.noirm.orochimaru.MindFight;
import com.noirm.orochimaru.Orochimaru;
import com.noirm.orochimaru.OrochimaruBoss;
import com.noirm.orochimaru.OrochimaruRegistry;
import com.noirm.orochimaru.Snake;
import com.noirm.orochimaru.SnakeArts;
import com.noirm.orochimaru.SoundFour;
import com.noirm.orochimaru.Subject;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import com.noirm.summon.SummonContracts;
import com.noirm.summon.Summons;
import com.noirm.world.hunt.Heat;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/**
 * Wave "Orochimaru" (docs/WAVE_OROCHIMARU.md): his data and rivalry, the Dark Bargain (interview, fever, failure), the
 * Curse Mark (levels, takeovers, sealing, his voice), Edo Tensei's price, Cell Studies, the subject, Kabuto and the
 * implant odds, the mind fight, Shed Skin, the snake contract, the lab builder, the Leaf's prices, heat, the Sound Four
 * and the boss phases.
 */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class OrochimaruGameTests {
    private OrochimaruGameTests() {}

    // ---------------------------------------------------------------- helpers

    private static MasterNinja orochimaru(GameTestHelper helper) {
        MasterNinja master = helper.spawnWithNoFreeWill(NoirmEntities.MASTER.get(), 1.5f, 1f, 1.5f);
        master.setMaster(Orochimaru.ID);
        return master;
    }

    private static ShinobiData data(ServerPlayer player) {
        return ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
    }

    private static MasterDefinition def() {
        return MasterData.get(Orochimaru.ID);
    }

    private static ApprenticeRecord rec(ServerPlayer player) {
        return Apprentices.record(data(player), Orochimaru.ID);
    }

    private static ApprenticeRecord inArc(ServerPlayer player, String arc) {
        if (!data(player).masters().passed(Orochimaru.ID.toString())) {
            MasterSystem.passTest(player, Orochimaru.ID);
        }
        ApprenticeRecord rec = rec(player);
        rec.arcsDone.remove(arc);
        Apprentices.startArc(player, data(player), Orochimaru.ID, rec, def().apprentice().arc(arc).orElseThrow());
        return rec;
    }

    private static SparringNinja ninja(GameTestHelper helper, float x, float z) {
        SparringNinja n = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), x, 1f, z);
        n.setPersistenceRequired();
        return n;
    }

    // ---------------------------------------------------------------- data and rivalry

    @GameTest(template = "empty", batch = "noirm_orochimaru")
    public static void orochimaruAndTheSnakeContractLoad(GameTestHelper helper) {
        MasterDefinition def = def();
        helper.assertTrue(def != null && Apprentices.isCanon(def), "orochimaru.json loads with an apprenticeship");
        Apprenticeship app = def.apprentice();
        helper.assertTrue(app.arcs().size() == 10, "10 chapters after the two-part test (12 in all): " + app.arcs().size());
        helper.assertTrue(DarkBargain.TRIAL.equals(def.trial()), "his test is the Dark Bargain");
        helper.assertTrue(Hideouts.HOME.equals(app.home()), "he lives in his labs");
        helper.assertTrue(app.rivals().contains(Noirm.id("jiraiya")) && app.rivals().contains(Noirm.id("tsunade")), "Jiraiya and Tsunade are rivals");
        for (MasterDefinition.Lesson lesson : def.lessons()) {
            if (lesson.isService()) {
                continue; // Raise a gift (wave 5): a service every master offers, outside the apprenticeship
            }
            helper.assertTrue(JutsuData.get(lesson.jutsu()) != null, "lesson jutsu exists: " + lesson.jutsu());
            helper.assertTrue(app.arc(lesson.arc()).isPresent(), "lesson arc exists: " + lesson.arc());
        }
        for (Apprenticeship.Arc arc : app.arcs()) {
            for (Apprenticeship.Step step : arc.steps()) {
                if (step.event().startsWith("jutsu:")) {
                    helper.assertTrue(JutsuData.get(ResourceLocation.tryParse(step.event().substring(6))) != null, "step jutsu exists: " + step.event());
                }
            }
        }
        for (String j : List.of("curse/curse_mark", "curse/curse_mark_2", "fuinjutsu/evil_sealing_method", "snake/shed_skin")) {
            helper.assertTrue(JutsuData.get(Noirm.id(j)) != null, "jutsu loads: " + j);
        }
        helper.assertTrue(SummonContracts.get(SummonContracts.SNAKES) != null, "the snake contract loads");
        helper.assertTrue(Evasions.get(Noirm.id("shed_skin")) != null, "Shed Skin is an evasion");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_orochimaru")
    public static void hisPupilsAreRefusedByJiraiya(GameTestHelper helper) {
        ServerPlayer player = ProgressGameTests.player(helper);
        MasterSystem.passTest(player, Orochimaru.ID);
        MasterDefinition jiraiya = MasterData.get(Noirm.id("jiraiya"));
        helper.assertTrue(Apprentices.rivalBlocker(data(player).masters(), Noirm.id("jiraiya"), jiraiya.apprentice()) != null,
                "Jiraiya refuses Orochimaru's pupil");
        helper.assertTrue(Math.abs(Orochimaru.priceFactor(player, true) - Orochimaru.LEAF_PRICE) < 1e-4, "Leaf villages charge more");
        helper.assertTrue(Orochimaru.priceFactor(player, false) == 1f, "other villages don't");
        helper.assertTrue(Heat.parts(player).get("sound") >= Orochimaru.SOUND_HEAT, "Sound-marked heat");
        helper.succeed();
    }

    // ---------------------------------------------------------------- the Dark Bargain

    @GameTest(template = "empty", batch = "noirm_orochimaru")
    public static void theInterviewRemembersYourAnswers(GameTestHelper helper) {
        floor(helper);
        MasterNinja master = orochimaru(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        ApprenticeRecord rec = rec(player);
        Apprentices.talk(player, master);
        Apprentices.choose(player, Orochimaru.ID, "q_fear_dark");
        Apprentices.choose(player, Orochimaru.ID, "q_want_knowledge");
        Apprentices.choose(player, Orochimaru.ID, "q_price_friends");
        helper.assertTrue("dark".equals(rec.flag(DarkBargain.FEAR)) && "knowledge".equals(rec.flag(DarkBargain.WANT))
                && "friends".equals(rec.flag(DarkBargain.PRICE)), "the three answers are kept");
        helper.assertTrue(rec.flagInt(DarkBargain.QUESTION) == 3, "the interview is over");
        helper.assertTrue(Apprentices.tier(rec.bond) >= Apprentices.ACQUAINTANCE, "he's curious now");
        Apprentices.choose(player, Orochimaru.ID, "door_mark");
        helper.assertTrue("mark".equals(rec.flag(DarkBargain.DOOR)), "door A chosen");
        master.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_orochimaru")
    public static void enoughBreathsGiveTheMark(GameTestHelper helper) {
        ServerPlayer player = ProgressGameTests.player(helper);
        ApprenticeRecord rec = rec(player);
        rec.setFlag(DarkBargain.QUESTION, 3);
        rec.setFlag(DarkBargain.DOOR, "mark");
        rec.setFlag(CurseMark.VARIANT, "heaven");
        rec.setFlag(CurseMark.LEVEL, 0);
        DarkBargain.startFever(player, null);
        DarkBargain.Fever f = DarkBargain.fever(player);
        helper.assertTrue(f != null && f.need() >= DarkBargain.MIN_BREATHS, "the fever starts");
        for (int i = 0; i < f.need(); i++) {
            DarkBargain.breathe(player, true);
        }
        helper.assertTrue(DarkBargain.fever(player) == null, "the fever is over");
        helper.assertTrue(CurseMark.level(rec) == 1, "the Mark, level 1");
        helper.assertTrue(data(player).masters().passed(Orochimaru.ID.toString()), "his pupil");
        helper.assertTrue(data(player).jutsu().knows(CurseMark.CURSE_MARK), "the stage 1 jutsu");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_orochimaru")
    public static void aFailedFeverCostsDaysNotYourLife(GameTestHelper helper) {
        ServerPlayer player = ProgressGameTests.player(helper);
        ApprenticeRecord rec = rec(player);
        rec.setFlag(DarkBargain.QUESTION, 3);
        rec.setFlag(DarkBargain.DOOR, "mark");
        rec.setFlag(CurseMark.VARIANT, "earth");
        rec.setFlag(CurseMark.LEVEL, 0);
        DarkBargain.startFever(player, null);
        for (int i = 0; i < DarkBargain.MISS_STREAK; i++) {
            DarkBargain.breathe(player, false);
        }
        helper.assertTrue(player.isAlive(), "never death");
        helper.assertTrue(player.hasEffect(OrochimaruRegistry.SNAKE_WEAKNESS.get()), "three days weaker");
        helper.assertTrue(rec.flags.containsKey(DarkBargain.FAIL_UNTIL), "a retry date");
        helper.assertFalse(data(player).masters().passed(Orochimaru.ID.toString()), "not his pupil yet");
        helper.assertTrue(CurseMark.level(rec) == 0, "no Mark");
        helper.succeed();
    }

    // ---------------------------------------------------------------- the Curse Mark

    @GameTest(template = "empty", batch = "noirm_orochimaru")
    public static void levelOneBoostsAndErodesChakra(GameTestHelper helper) {
        ServerPlayer player = ProgressGameTests.player(helper);
        CurseMark.give(player, "heaven", 1);
        ShinobiData data = data(player);
        data.setChakra(100f);
        CurseMark.activate(player, 1);
        helper.assertTrue(player.hasEffect(OrochimaruRegistry.CURSE_MARK_1.get()), "level 1 is on");
        tickMark(player);
        helper.assertTrue(data.getChakra() < 100f, "chakra erodes: " + data.getChakra());
        helper.succeed();
    }

    /** One second of the Mark's tick. */
    static void tickMark(ServerPlayer player) {
        CurseMark.tick(player, data(player), Orochimaru.recIfAny(player));
    }

    @GameTest(template = "empty", batch = "noirm_orochimaru")
    public static void levelTwoEndsInExhaustion(GameTestHelper helper) {
        ServerPlayer player = ProgressGameTests.player(helper);
        CurseMark.give(player, "earth", 2);
        CurseMark.activate(player, 2);
        helper.assertTrue(player.hasEffect(OrochimaruRegistry.CURSE_MARK_2.get()), "level 2 is on");
        player.removeEffect(OrochimaruRegistry.CURSE_MARK_2.get());
        player.addEffect(new net.minecraft.world.effect.MobEffectInstance(OrochimaruRegistry.CURSE_MARK_2.get(), 10, 0));
        tickMark(player);
        helper.assertTrue(!player.hasEffect(OrochimaruRegistry.CURSE_MARK_2.get()) && player.hasEffect(OrochimaruRegistry.CURSE_EXHAUSTION.get()),
                "spent: exhaustion follows");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_orochimaru")
    public static void theMarkTakesOverAndSealingStopsIt(GameTestHelper helper) {
        ServerPlayer player = ProgressGameTests.player(helper);
        CurseMark.give(player, "heaven", 1);
        ApprenticeRecord rec = rec(player);
        CurseMark.forceChance = 1f;
        try {
            helper.assertTrue(CurseMark.rollTakeover(player, rec, CurseMark.TAKEOVER_CHANCE), "a takeover");
            helper.assertTrue(player.hasEffect(OrochimaruRegistry.CURSE_TAKEOVER.get()), "taken");
            player.removeEffect(OrochimaruRegistry.CURSE_TAKEOVER.get());
            helper.assertTrue(Apprentices.choose(player, Orochimaru.KAKASHI, "oro_seal"), "Kakashi seals it");
            helper.assertTrue(CurseMark.sealed(player, rec), "sealed");
            helper.assertFalse(CurseMark.rollTakeover(player, rec, 1f), "no takeover while sealed");
        } finally {
            CurseMark.forceChance = -1f;
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_orochimaru")
    public static void whenHeLivesInTheMarkHeCanSurpriseYou(GameTestHelper helper) {
        ServerPlayer player = ProgressGameTests.player(helper);
        CurseMark.give(player, "heaven", 1);
        ApprenticeRecord rec = rec(player);
        rec.setFlag(CurseMark.POSSESSED, 1);
        CurseMark.forceChance = 1f;
        try {
            player.hurt(player.damageSources().fellOutOfWorld(), 1f);
            helper.assertTrue(player.hasEffect(OrochimaruRegistry.CURSE_TAKEOVER.get()), "a new fight: he takes you");
        } finally {
            CurseMark.forceChance = -1f;
        }
        helper.assertTrue(Apprentices.choose(player, Orochimaru.JIRAIYA, "oro_seal"), "Jiraiya seals it");
        helper.assertFalse(CurseMark.possessed(rec), "and shuts him out for good");
        helper.succeed();
    }

    // ---------------------------------------------------------------- experiments

    @GameTest(template = "empty", batch = "noirm_orochimaru_edo")
    public static void edoTenseiCostsMaxHealthForGood(GameTestHelper helper) {
        floor(helper);
        clearStrays(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        SparringNinja fallen = ninja(helper, 1.5f, 1.5f);
        EdoTensei.remember(player, fallen, false);
        fallen.discard();
        double before = player.getMaxHealth();
        SparringNinja raised = EdoTensei.raise(player);
        helper.assertTrue(raised != null && EdoTensei.isRaised(raised), "the dead walk");
        helper.assertTrue(player.getUUID().equals(raised.leaderId()), "on your side");
        helper.assertTrue(player.getMaxHealth() < before * 0.95, "max health is lower: " + player.getMaxHealth() + " < " + before);
        helper.assertTrue(Desecration.marked(player), "the Leaf noticed");
        helper.assertTrue(Heat.parts(player).get("sound") > 0f, "heat");
        helper.assertTrue(EdoTensei.raise(player) == null, "one at a time, once a week");
        EdoTensei.applyCost(player, rec(player));
        helper.assertTrue(player.getMaxHealth() < before * 0.95, "and it stays");
        raised.discard();
        EdoTensei.clearAll();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_orochimaru")
    public static void cellStudiesApplyAndCanBeUndone(GameTestHelper helper) {
        ServerPlayer player = ProgressGameTests.player(helper);
        ApprenticeRecord rec = rec(player);
        MasterSystem.passTest(player, Orochimaru.ID);
        double before = player.getMaxHealth();
        rec.setFlag("study_1", CellStudies.FLEXIBLE_JOINTS);
        CellStudies.active(rec);
        callStudies(player, rec);
        helper.assertTrue(player.getMaxHealth() < before, "Flexible Joints costs max health");
        rec.graduated = true;
        Apprentices.choose(player, Orochimaru.ID, "undo_" + CellStudies.FLEXIBLE_JOINTS);
        callStudies(player, rec);
        helper.assertTrue(Math.abs(player.getMaxHealth() - before) < 1e-3, "undone");
        helper.succeed();
    }

    private static void callStudies(ServerPlayer player, ApprenticeRecord rec) {
        CellStudies.tick(player, rec);
    }

    @GameTest(template = "empty", batch = "noirm_orochimaru_subject")
    public static void handingOverASubjectHasAPrice(GameTestHelper helper) {
        floor(helper);
        clearStrays(helper);
        MasterNinja master = orochimaru(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        CurseMark.give(player, "heaven", 1);
        ApprenticeRecord rec = inArc(player, "fear");
        Apprentices.completeStep(player, data(player), Orochimaru.ID, def(), rec); // past the story
        SparringNinja rogue = ninja(helper, 0.5f, 0.5f);
        Subject.take(player, master, rec, rogue);
        helper.assertTrue(rec.step == 2, "the subject step is done");
        Apprentices.choose(player, Orochimaru.ID, "hand_over");
        helper.assertTrue(rogue.isRemoved(), "the cell door closes");
        helper.assertTrue(CurseMark.hatred(rec) >= Subject.HATRED, "hatred");
        helper.assertTrue(CurseMark.level(rec) == 2, "the Mark advances");
        helper.assertTrue("hand_over".equals(rec.flag("subject")), "the choice is recorded");
        master.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_orochimaru_subject_free")
    public static void freeingTheSubjectAmusesHimAndKabutoNotices(GameTestHelper helper) {
        floor(helper);
        clearStrays(helper);
        MasterNinja master = orochimaru(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        ApprenticeRecord rec = inArc(player, "fear");
        Apprentices.completeStep(player, data(player), Orochimaru.ID, def(), rec);
        SparringNinja rogue = ninja(helper, 0.5f, 0.5f);
        Subject.take(player, master, rec, rogue);
        Apprentices.choose(player, Orochimaru.ID, "free");
        helper.assertTrue("1".equals(rec.flag("disobeyed")), "he remembers the disobedience");
        helper.assertTrue(rec.flagInt(Kabuto.TRUST) == 1, "Kabuto's trust grows");
        helper.assertTrue(CurseMark.hatred(rec) == 0f, "no hatred");
        master.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_orochimaru_kabuto")
    public static void kabutoJoinsAndHisProcedureRaisesImplantOdds(GameTestHelper helper) {
        floor(helper);
        clearStrays(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        ApprenticeRecord rec = rec(player);
        helper.assertTrue(CellStudies.implantFactor(data(player)) == 1f, "no help yet");
        rec.setFlag(CellStudies.PROCEDURE, 1);
        helper.assertTrue(Math.abs(CellStudies.implantFactor(data(player)) - CellStudies.PROCEDURE_FACTOR) < 1e-4, "his procedure");
        CellStudies.procedureUsed(data(player));
        helper.assertTrue(CellStudies.implantFactor(data(player)) == 1f, "used once");
        rec.setFlag(Kabuto.TRUST, Kabuto.JOIN_AT);
        helper.assertTrue(Kabuto.join(player, rec), "Kabuto comes with you");
        List<SparringNinja> kabuto = helper.getLevel().getEntitiesOfClass(SparringNinja.class, player.getBoundingBox().inflate(8), Kabuto::is);
        helper.assertTrue(!kabuto.isEmpty() && player.getUUID().equals(kabuto.get(0).leaderId()), "a crew mate");
        helper.assertTrue(kabuto.get(0).allyState().occupation() == com.noirm.ally.Occupation.MEDIC, "a medic");
        helper.assertTrue(Math.abs(CellStudies.implantFactor(data(player)) - CellStudies.KABUTO_FACTOR) < 1e-4, "better implant odds");
        kabuto.forEach(Entity::discard);
        helper.succeed();
    }

    // ---------------------------------------------------------------- the mind fight

    @GameTest(template = "empty", batch = "noirm_orochimaru_mind", timeoutTicks = 200)
    public static void winningTheMindFightTakesSomeOfHisPower(GameTestHelper helper) {
        floor(helper);
        clearStrays(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        ApprenticeRecord rec = rec(player);
        rec.setFlag(DarkBargain.FEAR, "dark");
        MindFight.start(player, rec);
        MindFight.Fight f = MindFight.fight(player);
        helper.assertTrue(f != null && f.foes().size() == 1, "room one: one echo");
        for (int wave = 0; wave < 3; wave++) {
            f.foes().forEach(Entity::discard);
            MindFight.tick(player, f);
        }
        helper.assertTrue(f.phase == 2, "the hall after three rooms");
        MindFight.holdPillarsDone(player, f);
        helper.assertTrue(f.phase == 3 && f.foes().get(0) instanceof Snake s && s.kind() == Snake.Kind.WHITE, "the White Snake");
        f.foes().forEach(Entity::discard);
        MindFight.tick(player, f);
        helper.assertTrue(MindFight.fight(player) == null && "win".equals(rec.flag(MindFight.FLAG)), "won");
        helper.assertTrue(CellStudies.has(rec, CellStudies.SNAKE_SENSE), "Snake Sense for good");
        helper.assertTrue("1".equals(rec.flag(SnakeArts.KUSANAGI_FLAG)), "the Kusanagi upgraded");
        clearStrays(helper);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_orochimaru_mind_lose", timeoutTicks = 200)
    public static void losingTheMindFightLetsHimLiveInYourMark(GameTestHelper helper) {
        floor(helper);
        clearStrays(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        CurseMark.give(player, "heaven", 1);
        ApprenticeRecord rec = rec(player);
        MindFight.start(player, rec);
        player.setHealth(2f);
        player.hurt(player.damageSources().fellOutOfWorld(), 10f);
        helper.assertTrue(player.isAlive(), "you never die in your own mind");
        helper.assertTrue("lose".equals(rec.flag(MindFight.FLAG)), "lost");
        helper.assertTrue(CurseMark.possessed(rec), "he lives in your Mark");
        helper.assertTrue(player.hasEffect(OrochimaruRegistry.MIND_SCAR.get()), "days of stat loss");
        clearStrays(helper);
        helper.succeed();
    }

    // ---------------------------------------------------------------- techniques and summons

    @GameTest(template = "empty", batch = "noirm_orochimaru")
    public static void shedSkinSlipsAwayAndCounts(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        ApprenticeRecord rec = inArc(player, "hands_of_snakes");
        Vec3 was = player.position();
        ResourceLocation id = Noirm.id("snake/shed_skin");
        SnakeArts.shedSkin(new JutsuContext(player, id, JutsuData.get(id), 1f, 1f));
        helper.assertTrue(player.position().distanceTo(was) > 1 || !player.level().noCollision(player), "you slip away (or a wall held you)");
        helper.assertTrue(rec.progress >= 1f || rec.step > 0, "the chapter counts the shed: " + rec.progress);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_orochimaru_summon")
    public static void theSnakeContractSummonsASnake(GameTestHelper helper) {
        floor(helper);
        clearStrays(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        player.getAbilities().instabuild = true;
        Summons.data(player).sign(SummonContracts.SNAKES.toString());
        Entity e = Summons.summon(player, SummonContracts.SNAKES, 1);
        helper.assertTrue(e instanceof Snake s && s.kind() == Snake.Kind.PARTNER && s.isOwnedBy(player), "the snake partner answers: " + e
                + (e instanceof Snake s3 ? " " + s3.kind() + " owner " + s3.getOwnerUUID() : ""));
        Entity small = Summons.summon(player, SummonContracts.SNAKES, 0);
        helper.assertTrue(small instanceof Snake s2 && s2.kind() == Snake.Kind.WILD, "a small snake");
        helper.assertTrue(Summons.summon(player, SummonContracts.SNAKES, 3) instanceof Snake big && big.kind() != Snake.Kind.GIANT,
                "no giant without the bond");
        clearStrays(helper);
        helper.succeed();
    }

    // ---------------------------------------------------------------- the labs

    @GameTest(template = "empty", batch = "noirm_orochimaru")
    public static void theLabBuildsItsStudy(GameTestHelper helper) {
        // origin chosen so the study's sample chest lands at (1, 1, 1) of the test area; the build is clipped to it
        BlockPos origin = helper.absolutePos(new BlockPos(23, 1 + Hideouts.DEPTH, -2));
        BlockPos a = helper.absolutePos(new BlockPos(0, 0, 0)), b = helper.absolutePos(new BlockPos(2, 3, 2));
        Hideouts.build(helper.getLevel(), BoundingBox.fromCorners(a, b), origin, 42L);
        helper.assertBlockPresent(Blocks.CHEST, new BlockPos(1, 1, 1));
        helper.assertBlockPresent(Blocks.BOOKSHELF, new BlockPos(0, 1, 0));
        if (helper.getLevel().getBlockEntity(helper.absolutePos(new BlockPos(1, 1, 1))) instanceof Container chest) {
            helper.assertTrue(Samples.isSample(chest.getItem(0)), "a rare sample in his chest");
            chest.clearContent();
        } else {
            helper.fail("no chest entity");
        }
        helper.assertTrue(Hideouts.box(origin).isInside(helper.absolutePos(new BlockPos(1, 1, 1))), "the chest is inside the lab's box");
        helper.succeed();
    }

    // ---------------------------------------------------------------- the Sound Four and the boss

    @GameTest(template = "empty", batch = "noirm_orochimaru_sound_four")
    public static void theSoundFourGuardAndLeaveHisPupilsAlone(GameTestHelper helper) {
        floor(helper);
        clearStrays(helper);
        List<SparringNinja> four = SoundFour.spawn(helper.getLevel(), helper.absoluteVec(new Vec3(1.5, 1, 1.5)));
        helper.assertTrue(four.size() == 4, "four guards");
        helper.assertTrue(four.stream().map(SoundFour::role).distinct().count() == 4, "each with a role");
        ServerPlayer pupil = ProgressGameTests.player(helper);
        MasterSystem.passTest(pupil, Orochimaru.ID);
        SparringNinja tayuya = four.get(0);
        tayuya.setTarget(pupil);
        SoundFour.tick(tayuya);
        helper.assertTrue(tayuya.getTarget() == null, "his pupils aren't attacked");
        SparringNinja sakon = four.stream().filter(n -> "sakon".equals(SoundFour.role(n))).findFirst().orElseThrow();
        sakon.setHealth(sakon.getMaxHealth() * 0.4f);
        SoundFour.tick(sakon);
        helper.assertTrue(helper.getLevel().getEntitiesOfClass(SparringNinja.class, sakon.getBoundingBox().inflate(6),
                n -> "ukon".equals(SoundFour.role(n))).size() == 1, "Ukon splits off Sakon");
        helper.assertTrue(sakon.hasEffect(OrochimaruRegistry.CURSE_MARK_1.get()), "their own curse marks flare");
        clearStrays(helper);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_orochimaru_boss", timeoutTicks = 200)
    public static void theBossEndsInTheWhiteSnakeAndAConcession(GameTestHelper helper) {
        floor(helper);
        clearStrays(helper);
        MasterNinja master = orochimaru(helper);
        ServerPlayer player = ProgressGameTests.player(helper);
        MasterBoss.startBoss(master, player);
        OrochimaruBoss.tick(master);
        master.setHealth(master.getMaxHealth() * 0.65f);
        OrochimaruBoss.tick(master);
        helper.assertTrue(OrochimaruBoss.fight(master).phase == 2, "the Ritual");
        master.setHealth(master.getMaxHealth() * 0.35f);
        OrochimaruBoss.tick(master);
        OrochimaruBoss.Fight f = OrochimaruBoss.fight(master);
        helper.assertTrue(f.phase == 3 && f.white != null && f.white.kind() == Snake.Kind.WHITE, "the true form");
        float before = master.getHealth();
        helper.assertFalse(OrochimaruBoss.hurt(master, player.damageSources().playerAttack(player), 5f), "he can't be hit inside the snake");
        f.white.hurt(player.damageSources().playerAttack(player), 10f);
        helper.assertTrue(master.getHealth() < before, "hitting the White Snake hurts him");
        master.setHealth(master.getMaxHealth() * 0.05f);
        OrochimaruBoss.tick(master);
        helper.assertTrue(f.phase == 4, "the last skin: he flees");
        OrochimaruBoss.hurt(master, player.damageSources().playerAttack(player), 1f);
        helper.assertTrue(master.mode() == MasterNinja.Mode.CALM && master.isAlive(), "caught, he concedes");
        master.discard();
        clearStrays(helper);
        helper.succeed();
    }
}
