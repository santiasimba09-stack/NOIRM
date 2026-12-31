package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.combat.CombatData;
import com.noirm.combat.StyleSkill;
import com.noirm.player.ShinobiData;
import com.noirm.science.DreamScroll;
import com.noirm.science.Science;
import com.noirm.training.Skills;
import com.noirm.training.TrainingSystem;
import com.noirm.wear.WearSlot;
import com.noirm.wear.Wearables;
import com.noirm.workout.ArmWrestle;
import com.noirm.workout.Body;
import com.noirm.workout.Exercise;
import com.noirm.workout.Gains;
import com.noirm.workout.Journal;
import com.noirm.workout.Lift;
import com.noirm.workout.LiftEntity;
import com.noirm.workout.Load;
import com.noirm.workout.Mind;
import com.noirm.workout.Montage;
import com.noirm.workout.NinjaDrills;
import com.noirm.workout.Posts;
import com.noirm.workout.Programme;
import com.noirm.workout.Records;
import com.noirm.workout.Uproot;
import com.noirm.workout.Walls;
import com.noirm.workout.Weights;
import com.noirm.workout.WildPlaces;
import com.noirm.workout.Workouts;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LiquidBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.noirm.gametest.TestKit.clearStrays;
import static com.noirm.gametest.TestKit.floor;

/** The body and what trains it (docs/WAVE_TRAINING.md): loads, repetitions, food and sleep, walls, weights, programmes, drills, the places. */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public class WorkoutGameTests {
    private static final String BATCH = "noirm_workout";

    /** Somebody ordinary on a stone floor, with breath to spare. */
    private static ServerPlayer somebody(GameTestHelper helper, float level) {
        floor(helper);
        ServerPlayer p = ProgressGameTests.player(helper);
        p.setOnGround(true);
        ShinobiData d = ProgressGameTests.data(p);
        for (Exercise.Part part : Exercise.Part.values()) {
            d.body().setLevel(part, level);
        }
        d.skills().set(Skills.Skill.STRENGTH, level);
        d.skills().set(Skills.Skill.STAMINA, level);
        d.setStamina(d.getMaxStamina());
        return p;
    }

    private static Body body(ServerPlayer p) {
        return ProgressGameTests.data(p).body();
    }

    // ================================================================ what a body can lift

    @GameTest(template = "empty", batch = BATCH)
    public static void whatYouLiftDecidesHowOften(GameTestHelper helper) {
        helper.assertTrue(Load.reps(100f, 101f) == 0 && Load.reps(100f, 100f) == 1, "at the limit once, past it never");
        helper.assertTrue(Load.reps(100f, 50f) == 31, "half of it thirty times: " + Load.reps(100f, 50f));
        helper.assertTrue(Math.abs(Load.press(10f) - 40f) < 0.01f && Math.abs(Load.press(100f) - 4000f) < 0.5f, "40 kg at the start, four tonnes at 100");
        ServerPlayer p = somebody(helper, 10f);
        for (String id : new String[] {"pushup", "situp", "squat", "pullup"}) {
            int reps = Load.reps(p, Exercise.get(id), 0f);
            helper.assertTrue(reps >= 3 && reps < 60, "a beginner has a few " + id + " in them: " + reps);
        }
        float fresh = Load.most(p, Exercise.get("press"));
        body(p).setTired(Exercise.Part.ARMS, 1f);
        helper.assertTrue(Load.most(p, Exercise.get("press")) < fresh * 0.85f, "tired arms lift less");
        helper.succeed();
    }

    /** Repetitions teach a third now, a third with food, a third with sleep; none come faster than a body moves. */
    @GameTest(template = "empty", batch = "noirm_workout_reps", timeoutTicks = 200)
    public static void pushupsTeachNowWithFoodAndWithSleep(GameTestHelper helper) {
        ServerPlayer p = somebody(helper, 20f);
        Body b = body(p);
        Exercise pushup = Exercise.get("pushup");
        helper.assertTrue(Workouts.begin(p, pushup, null), "they get down");
        helper.assertFalse(Workouts.rep(p, 1f), "not before a body could have moved");
        float arms = b.exact(Exercise.Part.ARMS);
        int[] did = {0};
        helper.onEachTick(() -> {
            if (did[0] < 6 && helper.getTick() % (pushup.pace() + 2) == 0) {
                did[0] += Workouts.rep(p, 1f) ? 1 : 0;
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(did[0] >= 6, "six push-ups");
            helper.assertTrue(Workouts.of(p) != null && Workouts.of(p).set == 6, "in one set");
            helper.assertTrue(b.exact(Exercise.Part.ARMS) > arms, "the arms grew a little at once");
            helper.assertTrue(b.tired(Exercise.Part.ARMS) > 0f && b.warm(p.level().getGameTime()), "tired and warm");
            helper.assertTrue(b.waiting(false) > 0f && b.waiting(true) > 0f, "the rest waits for food and sleep");
            float before = b.exact(Exercise.Part.ARMS);
            Gains.eat(p, Gains.MEAL, true);
            helper.assertTrue(b.waiting(false) == 0f && b.exact(Exercise.Part.ARMS) > before, "a meal brings its third in");
            before = b.exact(Exercise.Part.ARMS);
            Gains.sleep(p, 1f);
            helper.assertTrue(b.waiting(true) == 0f && b.exact(Exercise.Part.ARMS) > before, "a night the last");
            Workouts.end(p, false);
            helper.assertTrue(Workouts.of(p) == null, "and up again");
        });
    }

    /** What is too heavy stays on the ground; what isn't is taken, and let go again. */
    @GameTest(template = "empty", batch = "noirm_workout_lift")
    public static void aStoneIsTakenOrStaysWhereItIs(GameTestHelper helper) {
        ServerPlayer p = somebody(helper, 10f);
        LiftEntity huge = LiftEntity.make(p.level(), Lift.get("stone"), 5000f, p.position().add(0, 0, 1), 0f);
        LiftEntity small = LiftEntity.make(p.level(), Lift.get("stone"), 20f, p.position().add(0, 0, 1), 0f);
        p.level().addFreshEntity(huge);
        p.level().addFreshEntity(small);
        helper.assertFalse(Workouts.begin(p, Exercise.get("press"), huge), "five tonnes don't move");
        helper.assertTrue(Workouts.begin(p, Exercise.get("press"), small), "twenty kilos do");
        helper.assertTrue(Workouts.of(p).possible() >= 5, "several times: " + Workouts.of(p).possible());
        Workouts.end(p, false);
        helper.assertTrue(small.isAlive() && Workouts.of(p) == null, "and back down");
        huge.discard();
        small.discard();
        helper.succeed();
    }

    // ================================================================ worn weights, walls, records

    @GameTest(template = "empty", batch = "noirm_workout_weights")
    public static void wornWeightsSlowTeachAndFall(GameTestHelper helper) {
        ServerPlayer p = somebody(helper, 30f);
        helper.assertTrue(Weights.ratio(p) == 0f && !Weights.drop(p), "nothing worn, nothing falls");
        int light = Load.reps(p, Exercise.get("pushup"), 0f);
        Wearables.of(p).set(WearSlot.WEIGHTS, Weights.WeightsItem.of(120f));
        helper.assertTrue(Weights.worn(p) == 120f && Weights.slowed(p) > 0.05f, "120 kg slow them: " + Weights.slowed(p));
        helper.assertTrue(Weights.teaches(p, TrainingSystem.Stat.SPEED) > 1.1f, "and teach more");
        helper.assertTrue(Load.reps(p, Exercise.get("pushup"), 0f) < light, "and count in every push-up");
        helper.assertTrue(Weights.drop(p) && Weights.worn(p) == 0f && Weights.slowed(p) == 0f, "off, and they move as they can");
        clearStrays(helper);
        floor(helper);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void aWallFallsToAFeat(GameTestHelper helper) {
        ServerPlayer p = somebody(helper, 20f);
        helper.assertFalse(Walls.feat(p, Walls.Of.STRENGTH), "no wall near, no wall falls");
        float wall = Body.WALLS[0];
        ProgressGameTests.data(p).skills().set(Skills.Skill.STRENGTH, wall - 1f);
        helper.assertTrue(Walls.stops(p, Walls.Of.STRENGTH, wall), "ordinary work stops here");
        helper.assertTrue(Walls.feat(p, Walls.Of.STRENGTH), "something great breaks it");
        helper.assertFalse(Walls.stops(p, Walls.Of.STRENGTH, wall), "and on it goes");
        helper.assertTrue(Walls.ceiling(body(p), Walls.Of.STRENGTH) == Body.WALLS[1], "to the next one");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void recordsAreKept(GameTestHelper helper) {
        ServerPlayer p = somebody(helper, 20f);
        Body b = body(p);
        helper.assertTrue(b.best("test_kilos", 100f) && !b.best("test_kilos", 90f) && b.best("test_kilos", 101f), "only better ones count");
        helper.assertTrue(b.fastest("test_time", 60f) && !b.fastest("test_time", 70f) && b.fastest("test_time", 50f), "and shorter times");
        String key = "kg_press";
        var held = Records.of(helper.getLevel()).held().get(key);
        float than = held == null ? 100f : held.value() + 1f;
        Journal.record(p, key, than);
        held = Records.of(helper.getLevel()).held().get(key);
        helper.assertTrue(held != null && held.player() && held.value() == than, "the land's record is theirs");
        // the body goes through a save whole
        b.setLevel(Exercise.Part.LEGS, 33f).setHands(12f);
        Body again = new Body();
        again.load(b.save());
        helper.assertTrue(again.level(Exercise.Part.LEGS) == 33f && again.hands() == 12f && again.record("test_kilos") == 101f, "and all of it is saved");
        helper.succeed();
    }

    // ================================================================ masters' programmes, days in one go

    @GameTest(template = "empty", batch = BATCH)
    public static void everyProgrammeAsksForWhatThereIs(GameTestHelper helper) {
        ServerPlayer p = somebody(helper, 15f);
        helper.assertTrue(Programme.all().size() >= 5, "several masters train you: " + Programme.all().keySet());
        for (Programme one : Programme.all().values()) {
            helper.assertTrue(one.days() >= 3, one.id() + " lasts days");
            for (int day = 0; day < one.days(); day++) {
                for (int n = 0; n < one.aDay(); n++) {
                    var asks = one.asks(body(p), day, n);
                    helper.assertFalse(asks.isEmpty(), one.id() + " asks for something on day " + day);
                    for (var ask : asks.entrySet()) {
                        String what = ask.getKey();
                        boolean known = Exercise.get(what) != null || what.startsWith("mind_") && Mind.game(what.substring(5)) != null
                                || Programme.word(what).getString().length() > 0 && !Programme.word(what).getString().startsWith("programme.noirm");
                        helper.assertTrue(known && ask.getValue() > 0, one.id() + " asks for " + what);
                    }
                }
            }
        }
        Programme guy = Programme.get("might_guy");
        helper.assertTrue(guy != null && guy.days() >= 10, "Guy's is a long one");
        Programme.begin(p, "might_guy");
        helper.assertTrue(body(p).programme().programme() == guy, "begun");
        Programme.begin(p, Programme.all().keySet().stream().filter(k -> !k.equals("might_guy")).findFirst().orElseThrow());
        helper.assertTrue(body(p).programme().programme() == guy, "one at a time");
        Programme.quit(p);
        helper.assertTrue(body(p).programme().programme() == null, "and given up");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_workout_days")
    public static void daysPassInOneScene(GameTestHelper helper) {
        var over = helper.getLevel().getServer().overworld();
        long clock = over.getDayTime();
        try {
            ServerPlayer p = somebody(helper, 15f);
            Programme.begin(p, "might_guy");
            float before = body(p).sum();
            var grew = Montage.pass(p, 3);
            helper.assertFalse(grew.isEmpty(), "three days leave a mark");
            helper.assertTrue(body(p).sum() > before && body(p).streak() >= 3, "on the body and the streak");
            helper.assertTrue(over.getDayTime() / Body.DAY == clock / Body.DAY + 3, "and the days are gone");
        } finally {
            over.setDayTime(clock);
        }
        helper.succeed();
    }

    // ================================================================ against somebody, for the head, with the eyes shut

    @GameTest(template = "empty", batch = BATCH)
    public static void anArmIsWonByTimingAndStrength(GameTestHelper helper) {
        helper.assertTrue(ArmWrestle.worth(1f, 100f, 100f) > ArmWrestle.worth(0.5f, 100f, 100f), "timing");
        helper.assertTrue(ArmWrestle.worth(0.1f, 100f, 100f) < 0f, "a bad push gives ground");
        helper.assertTrue(ArmWrestle.worth(1f, 200f, 100f) > ArmWrestle.worth(1f, 100f, 200f) * 2f, "strength");
        helper.assertTrue(ArmWrestle.worth(1f, 100f, 1_000_000f) > 0f, "but nobody is hopeless");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void aScoreIsNeverMoreThanTimeAllows(GameTestHelper helper) {
        ServerPlayer p = somebody(helper, 15f);
        helper.assertTrue(Mind.finish(p, 50) == 0f, "no game, no score");
        Mind.begin(p, "seals");
        float worth = Mind.finish(p, 100_000);
        helper.assertTrue(worth > 0f && worth < 3f, "a hundred thousand in no time counts as one: " + worth);
        helper.assertTrue(body(p).record("mind_seals") <= 1f, "and isn't a record");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void theLogsComeByHowWellYouDodge(GameTestHelper helper) {
        ServerPlayer p = somebody(helper, 15f);
        helper.assertTrue(Posts.logs(p) == 1, "one log to begin with");
        body(p).add("dodged", 60);
        helper.assertTrue(Posts.logs(p) == 2, "then five");
        body(p).add("dodged", 200);
        helper.assertTrue(Posts.logs(p) == 2, "with the eyes open still five");
        p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Science.BLINDFOLD.get()));
        helper.assertTrue(Posts.logs(p) == 3, "and blindfolded");
        helper.succeed();
    }

    /** Practising a style makes it theirs, slower and slower; every style has blows for a kata. */
    @GameTest(template = "empty", batch = BATCH)
    public static void aStyleIsPractised(GameTestHelper helper) {
        ServerPlayer p = somebody(helper, 15f);
        var style = CombatData.DEFAULT_STYLE;
        ShinobiData d = ProgressGameTests.data(p);
        d.styles().setSkill(style.toString(), 0f);
        StyleSkill.practise(p, style, 10f);
        float first = StyleSkill.of(d, style);
        d.styles().setSkill(style.toString(), 80f);
        StyleSkill.practise(p, style, 10f);
        float late = StyleSkill.of(d, style) - 80f;
        helper.assertTrue(first > 0f && late > 0f && late < first / 5f, "first " + first + ", late " + late);
        helper.assertTrue(StyleSkill.rank(0f) == 0 && StyleSkill.rank(100f) == StyleSkill.RANKS.length - 1, "ranks from first to last");
        helper.assertTrue(StyleSkill.kata(style).size() >= 3, "a kata of several blows");
        d.setTaijutsu(80f);
        float ahead = StyleSkill.rests(p, d);
        d.setTaijutsu(5f);
        helper.assertTrue(ahead < 1f && StyleSkill.rests(p, d) > ahead, "taijutsu far ahead of the body grows slower");
        helper.succeed();
    }

    // ================================================================ the world

    @GameTest(template = "empty", batch = "noirm_workout_tear")
    public static void aStrongBodyTearsOutATree(GameTestHelper helper) {
        ServerPlayer p = somebody(helper, 100f);
        BlockPos trunk = new BlockPos(1, 1, 2);
        for (int i = 0; i < 3; i++) {
            helper.setBlock(trunk.above(i), Blocks.OAK_LOG);
        }
        LiftEntity log = Uproot.tear(p, helper.absolutePos(trunk));
        helper.assertTrue(log != null && Math.abs(log.kilos() - 3 * Uproot.WOOD) < 1f, "the whole trunk: " + (log == null ? 0 : log.kilos()));
        helper.assertBlockPresent(Blocks.AIR, trunk);
        Workouts.end(p, false);
        log.discard();
        helper.assertTrue(Uproot.weighs(Blocks.DIAMOND_BLOCK.defaultBlockState()) == 0f, "not everything comes out");
        clearStrays(helper);
        helper.succeed();
    }

    /** At the foot of a waterfall they train standing, not swimming, and right under it. */
    @GameTest(template = "empty", batch = "noirm_workout_fall")
    public static void aWaterfallIsAPlaceToTrain(GameTestHelper helper) {
        ServerPlayer p = somebody(helper, 20f);
        helper.assertFalse(WildPlaces.underFall(p), "dry");
        BlockState falling = Blocks.WATER.defaultBlockState().setValue(LiquidBlock.LEVEL, 8);
        BlockPos foot = helper.absolutePos(new BlockPos(1, 1, 1));
        try {
            for (int i = 0; i < 4; i++) {
                helper.getLevel().setBlock(foot.above(i), falling, 2 | 16);
            }
            p.moveTo(foot.getX() + 0.9, foot.getY(), foot.getZ() + 0.9);
            p.setOnGround(true);
            helper.assertTrue(WildPlaces.underFall(p), "under the water");
            helper.assertTrue(Workouts.begin(p, Exercise.get("pushup"), null), "push-ups under it");
            helper.assertTrue(Math.abs(p.getX() - foot.getX() - 0.5) < 0.01 && Math.abs(p.getZ() - foot.getZ() - 0.5) < 0.01, "right where it falls");
            Workouts.end(p, false);
        } finally {
            for (int i = 3; i >= 0; i--) {
                helper.getLevel().setBlock(foot.above(i), Blocks.AIR.defaultBlockState(), 2 | 16);
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void groundsHaveLessons(GameTestHelper helper) {
        BlockPos ground = new BlockPos(100, 64, -300);
        java.util.EnumSet<NinjaDrills.Kind> seen = java.util.EnumSet.noneOf(NinjaDrills.Kind.class);
        for (int i = 0; i < 60; i++) {
            NinjaDrills.Kind kind = NinjaDrills.lesson(ground, i, 6, true);
            helper.assertTrue(kind == NinjaDrills.lesson(ground, i, 6, true), "everybody on it has the same lesson");
            seen.add(kind);
        }
        helper.assertTrue(seen.size() >= 4, "and not one all day: " + seen);
        helper.assertTrue(NinjaDrills.busy(1000) && !NinjaDrills.busy(18000), "by day, not at midnight");
        helper.succeed();
    }

    /** The dream scroll is carried and never used up; a blood paper takes a drop and is gone. */
    @GameTest(template = "empty", batch = BATCH)
    public static void theScrollStaysAndThePaperIsUsed(GameTestHelper helper) {
        ServerPlayer p = somebody(helper, 20f);
        helper.assertFalse(DreamScroll.carries(p), "none yet");
        p.getInventory().add(new ItemStack(Science.DREAM_SCROLL.get()));
        helper.assertTrue(DreamScroll.carries(p), "now they carry one");
        ItemStack paper = new ItemStack(Science.BLOOD_PAPER.get(), 2);
        paper.finishUsingItem(helper.getLevel(), p);
        helper.assertTrue(paper.getCount() == 1, "one paper used");
        helper.succeed();
    }
}
