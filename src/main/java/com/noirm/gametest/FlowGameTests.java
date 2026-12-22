package com.noirm.gametest;

import static com.noirm.gametest.TestKit.*;

import com.noirm.Noirm;
import com.noirm.client.anim.KeyframeAnimation;
import com.noirm.client.anim.SkeletonPose;
import com.noirm.client.anim.SkeletonPose.Bone;
import com.noirm.combat.AttackInput;
import com.noirm.combat.CombatData;
import com.noirm.combat.CombatMove;
import com.noirm.combat.CombatPhase;
import com.noirm.combat.CombatState;
import com.noirm.combat.CombatStates;
import com.noirm.combat.CombatStyle;
import com.noirm.combat.CombatSystem;
import com.noirm.combat.FlowBook;
import com.noirm.combat.FlowFight;
import com.noirm.combat.FlowStyle;
import com.noirm.combat.FlowSystem;
import com.noirm.combat.GarouFight;
import com.noirm.combat.GarouMimic;
import com.noirm.combat.GarouMonster;
import com.noirm.combat.GarouStyle;
import com.noirm.combat.HeroHunt;
import com.noirm.combat.MoveFlow;
import com.noirm.combat.StyleSystem;
import com.noirm.entity.SparringNinja;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * The combat redesign's flow styles (docs/COMBAT_DESIGN.md "Flow styles"): positions and their decks, strings that end in
 * a finisher, the move weights (N3) and their held wind-ups (N28), breaks through a guard, the circle, move mastery, and
 * Garou: Hunger, Monster Mode, Awakened, Eat It and learning the moves that hit him.
 */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FlowGameTests {
    private static final ResourceLocation GAROU = Noirm.id("garou");
    private static final ResourceLocation UNTRAINED = Noirm.id("untrained");

    private FlowGameTests() {}

    // ------------------------------------------------------------ data

    /** Garou has four positions and a Hunger bar; Untrained two, nothing to master; every deck move is a flow move. */
    @GameTest(template = "empty")
    public static void flowStylesLoad(GameTestHelper helper) {
        FlowStyle garou = flow(helper, GAROU);
        helper.assertTrue(garou.positions().stream().map(FlowStyle.Position::id).toList()
                .equals(List.of("prowl", "mimic", "feral", "remnant")), "Garou's four positions: " + garou.positions());
        helper.assertTrue("hunger".equals(garou.resource()) && "claw".equals(garou.trail().kind()), "a Hunger bar and claw trails");
        helper.assertTrue("noirm:void_fist".equals(garou.beats()), "Garou beats Void Fist in the circle (Suiryu fell to him)");
        helper.assertTrue(garou.positions().stream().allMatch(p -> p.mode().isPresent()), "every position has a Monster Mode deck");
        FlowStyle untrained = flow(helper, UNTRAINED);
        helper.assertTrue(untrained.untrained() && untrained.positions().size() == 2 && untrained.stringLength() == 4,
                "Untrained: two positions, strings of 4");
        for (ResourceLocation id : deckMoves()) {
            CombatMove move = CombatData.move(id);
            helper.assertTrue(move != null && move.flow().isPresent(), id + " is a flow move");
        }
        helper.succeed();
    }

    /**
     * N3: jabs wind up in 3-5 ticks, breaks and finishers in 8-14; a position's break hits harder than its jab and its
     * finisher harder than its break. N28: a break or finisher holds its wind-up pose for 2 ticks before the snap.
     */
    @GameTest(template = "empty")
    public static void flowMovesFollowTheirWeight(GameTestHelper helper) {
        Map<String, KeyframeAnimation> all = AnimationGameTests.loadAll(helper);
        int held = 0;
        for (ResourceLocation id : deckMoves()) {
            CombatMove move = CombatData.move(id);
            int w = move.timing().windup();
            MoveFlow.Weight weight = move.weight();
            if (weight == MoveFlow.Weight.JAB) {
                helper.assertTrue(w >= 3 && w <= 5, id + ": a jab winds up in 3-5 ticks, not " + w);
                continue;
            }
            helper.assertTrue(w >= 8 && w <= 14, id + ": a " + weight + " winds up in 8-14 ticks, not " + w);
            KeyframeAnimation anim = all.get(move.animation().get().getPath());
            helper.assertTrue(anim != null && heldFor(anim, w) >= 1.9f, id + " holds its wind-up pose (N28): "
                    + (anim == null ? "no animation" : heldFor(anim, w)));
            held++;
        }
        helper.assertTrue(held >= 10, "checked the breaks' and finishers' holds: " + held);
        for (ResourceLocation style : List.of(GAROU, UNTRAINED)) {
            for (FlowStyle.Position p : flow(helper, style).positions()) {
                CombatMove light = CombatData.move(p.base().deck().get("light"));
                CombatMove heavy = CombatData.move(p.base().deck().get("heavy"));
                CombatMove finisher = CombatData.move(p.base().finisher().orElseThrow());
                helper.assertTrue(heavy.hit().damage() > light.hit().damage() && finisher.hit().damage() > heavy.hit().damage(),
                        style + "/" + p.id() + ": jab < break < finisher");
                helper.assertTrue(heavy.weight() == MoveFlow.Weight.BREAK && finisher.weight() == MoveFlow.Weight.FINISHER,
                        style + "/" + p.id() + ": heavy is a break, the finisher a finisher");
            }
        }
        helper.succeed();
    }

    // ------------------------------------------------------------ positions and strings

    /** Each button throws the position's own move; mid-string the last press is the finisher; a dash opens with the dash move. */
    @GameTest(template = "empty")
    public static void decksFollowThePosition(GameTestHelper helper) {
        SparringNinja garou = ninja(helper, "garou", 1.5f, 1.5f);
        CombatState state = CombatStates.get(garou);
        state.setFlowPosition("prowl");
        same(helper, "garou/fang_rake", CombatSystem.resolveMove(garou, null, AttackInput.LIGHT), "Prowl light");
        same(helper, "garou/dirty_step", CombatSystem.resolveMove(garou, null, AttackInput.HEAVY), "Prowl heavy");
        same(helper, "garou/throat_feint", CombatSystem.resolveMove(garou, null, AttackInput.THIRD), "Prowl third");
        same(helper, "garou/hunting_lunge", CombatSystem.resolveMove(garou, null, AttackInput.FORWARD_LIGHT), "the dash opener");
        state.setFlowPosition("feral");
        same(helper, "garou/rolling_fang", CombatSystem.resolveMove(garou, null, AttackInput.LIGHT), "Feral light");
        same(helper, "garou/pounce", CombatSystem.resolveMove(garou, null, AttackInput.HEAVY), "Feral heavy");
        ResourceLocation from = Noirm.id("garou/rolling_fang");
        state.setFlowString(1);
        same(helper, "garou/rolling_fang", CombatSystem.resolveMove(garou, from, AttackInput.LIGHT), "early in a string: the deck");
        state.setFlowString(4);
        same(helper, "garou/ankle_bite", CombatSystem.resolveMove(garou, from, AttackInput.LIGHT), "the 5th press: Feral's finisher");
        state.setFlowString(0);
        state.setFlowPosition(null);
        same(helper, "garou/fang_rake", CombatSystem.resolveMove(garou, null, AttackInput.LIGHT), "no position yet: the first (Prowl)");
        helper.succeed();
    }

    /** A move leaves you in its "to" position: Prowl's Dirty Step drops into Feral. */
    @GameTest(template = "empty", batch = "noirm_flow_step")
    public static void movesCarryYouToTheirPosition(GameTestHelper helper) {
        SparringNinja garou = ninja(helper, "garou", 1.5f, 1.5f);
        CombatState state = CombatStates.get(garou);
        state.setFlowPosition("prowl");
        helper.assertTrue(CombatSystem.requestAttack(garou, AttackInput.HEAVY), "Dirty Step starts");
        helper.assertTrue("feral".equals(state.flowPosition()), "and leaves him in Feral: " + state.flowPosition());
        helper.assertTrue(state.flowString() == 1, "the first hit of a fresh string: " + state.flowString());
        helper.succeed();
    }

    /**
     * Real presses, chained as a player mashes: Garou's string is 5 long, so presses 1-4 throw deck moves and the 5th
     * (and never the 6th) is a finisher; the press after it opens a fresh string. This is the timing the HUD's pips show.
     */
    @GameTest(template = "empty", batch = "noirm_flow_chain", timeoutTicks = 400)
    public static void theFifthPressIsTheFinisher(GameTestHelper helper) {
        SparringNinja garou = ninja(helper, "garou", 1.5f, 0.8f);
        SparringNinja post = steady(ninja(helper, "basic", 1.5f, 2.2f)); // a string needs someone to land on (C8)
        CombatState state = CombatStates.get(garou);
        java.util.List<ResourceLocation> thrown = new java.util.ArrayList<>();
        int[] hitsSeen = new int[8];
        CombatPhase[] last = {CombatPhase.IDLE};
        helper.onEachTick(() -> {
            face(garou, post);
            CombatSystem.requestAttack(garou, AttackInput.LIGHT);
            CombatPhase phase = state.phase();
            if (phase == CombatPhase.WINDUP && last[0] != CombatPhase.WINDUP && thrown.size() < hitsSeen.length) {
                hitsSeen[thrown.size()] = FlowSystem.liveHits(state);
                thrown.add(state.moveId());
            }
            last[0] = phase;
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(thrown.size() >= 6, "six presses landed: " + thrown);
            for (int i = 0; i < 6; i++) {
                CombatMove move = CombatData.move(thrown.get(i));
                boolean finisher = move.flow().map(f -> f.weight() == MoveFlow.Weight.FINISHER).orElse(false);
                helper.assertTrue(finisher == (i == 4), "press " + (i + 1) + " (" + thrown.get(i) + ") "
                        + (i == 4 ? "is the finisher" : "is not a finisher") + ": " + thrown);
            }
            for (int i = 0; i < 5; i++) {
                helper.assertTrue(hitsSeen[i] == i + 1, "the HUD counts press " + (i + 1) + " as hit " + hitsSeen[i]);
            }
            helper.assertTrue(hitsSeen[5] == 1, "the press after the finisher opens a fresh string: " + hitsSeen[5]);
            post.discard();
            garou.discard(); // the lunges may have carried him out of the test's area
        });
    }

    // ------------------------------------------------------------ numbers

    /** Breaks and finishers push half their damage through a guard; jabs keep the guard's own share. */
    @GameTest(template = "empty")
    public static void breaksPushThroughAGuard(GameTestHelper helper) {
        CombatMove jab = CombatData.move(Noirm.id("garou/fang_rake"));
        CombatMove brk = CombatData.move(Noirm.id("garou/dirty_step"));
        CombatMove fin = CombatData.move(Noirm.id("garou/prowl_rend"));
        near(helper, 0.3f, FlowSystem.guardKeep(jab, 0.3f), "a jab: the guard's share");
        near(helper, FlowSystem.BREAK_GUARD_KEEP, FlowSystem.guardKeep(brk, 0.3f), "a break: half");
        near(helper, FlowSystem.BREAK_GUARD_KEEP, FlowSystem.guardKeep(fin, 0.1f), "a finisher: half");
        near(helper, 0.8f, FlowSystem.guardKeep(brk, 0.8f), "never less than the guard already lets through");
        helper.succeed();
    }

    /** The circle (T21): Garou beats Void Fist for 5% more posture damage, and not the other way round. */
    @GameTest(template = "empty")
    public static void theCircleIsFivePercent(GameTestHelper helper) {
        SparringNinja garou = ninja(helper, "garou", 0.5f, 0.5f);
        SparringNinja voidFist = ninja(helper, "void_fist", 2.5f, 0.5f);
        SparringNinja academy = ninja(helper, "basic", 1.5f, 2.5f);
        helper.assertTrue(FlowSystem.beats(garou, voidFist) && !FlowSystem.beats(voidFist, garou), "Garou beats Void Fist");
        helper.assertFalse(FlowSystem.beats(garou, academy), "but not the Academy");
        CombatMove jab = CombatData.move(Noirm.id("garou/fang_rake"));
        CombatState state = CombatStates.get(garou);
        float vsVoid = FlowSystem.postureMultiplier(garou, state, Noirm.id("garou/fang_rake"), jab, voidFist);
        float vsAcademy = FlowSystem.postureMultiplier(garou, state, Noirm.id("garou/fang_rake"), jab, academy);
        near(helper, 1f + FlowSystem.CIRCLE_POSTURE, vsVoid / vsAcademy, "+5% posture");
        helper.succeed();
    }

    /** B22: a move gets stronger the more you land it (levels at 8, 25, 60, 120, 250 hits), and recovers faster. */
    @GameTest(template = "empty")
    public static void movesMasterWithUse(GameTestHelper helper) {
        helper.assertTrue(FlowSystem.masteryLevel(0) == 0 && FlowSystem.masteryLevel(7) == 0 && FlowSystem.masteryLevel(8) == 1
                && FlowSystem.masteryLevel(60) == 3 && FlowSystem.masteryLevel(10_000) == 5, "the levels");
        Player player = garouPlayer(helper);
        ResourceLocation rake = Noirm.id("garou/fang_rake");
        CombatMove move = CombatData.move(rake);
        helper.assertTrue(FlowSystem.mastery(player, rake) == 0 && FlowSystem.recoveryCut(player, rake, move) == 0, "new: nothing");
        data(player).flow().setHits(rake.toString(), 60);
        helper.assertTrue(FlowSystem.mastery(player, rake) == 3, "60 hits: level 3");
        helper.assertTrue(FlowSystem.recoveryCut(player, rake, move) == 1, "a tick off the recovery");
        CombatState state = CombatStates.get(player);
        float m = FlowSystem.damageMultiplier(player, state, rake, move) / GarouStyle.damageMultiplier(player, state, rake);
        near(helper, 1f + 3 * FlowSystem.MASTERY_DAMAGE, m, "+4% damage a level");
        helper.succeed();
    }

    /** {@code /noirm flow deck}: a move the player puts on a button wins, but only from the position it starts in. */
    @GameTest(template = "empty")
    public static void yourDeckWinsInItsPosition(GameTestHelper helper) {
        Player player = garouPlayer(helper);
        FlowStyle flow = FlowSystem.flowOf(player);
        FlowStyle.Position prowl = flow.position("prowl");
        ResourceLocation step = Noirm.id("garou/dirty_step");
        helper.assertTrue(!step.equals(FlowSystem.deckMove(player, flow, prowl, "light")), "the deck's own jab first");
        data(player).flow().setDeckMove("noirm:garou", "prowl", "light", step.toString());
        helper.assertTrue(step.equals(FlowSystem.deckMove(player, flow, prowl, "light")), "the pick shows");
        helper.assertTrue(step.equals(FlowSystem.resolve(player, CombatStates.get(player), null, AttackInput.LIGHT)), "and throws");
        data(player).flow().setDeckMove("noirm:garou", "prowl", "light", "noirm:garou/mirror_jab");
        helper.assertTrue(!Noirm.id("garou/mirror_jab").equals(FlowSystem.deckMove(player, flow, prowl, "light")),
                "a mimic move doesn't start from prowl");
        ResourceLocation garou = Noirm.id("garou");
        helper.assertTrue(FlowSystem.deckable(garou, step), "a deck move can be picked");
        helper.assertFalse(FlowSystem.deckable(garou, Noirm.id("garou/prowl_rend")), "a finisher can't");
        helper.assertFalse(FlowSystem.deckable(garou, Noirm.id("garou/hunting_lunge")), "nor the dash opener");
        helper.assertFalse(FlowSystem.deckable(garou, Noirm.id("garou/monster_rake")), "nor a Monster Mode move");
        helper.assertFalse(FlowSystem.deckable(garou, Noirm.id("basic/jab")), "nor another style's");
        data(player).flow().setDeckMove("noirm:garou", "prowl", "light", "noirm:garou/monster_rake");
        helper.assertTrue(!Noirm.id("garou/monster_rake").equals(FlowSystem.deckMove(player, flow, prowl, "light")),
                "a saved pick that breaks the rules is ignored");
        helper.succeed();
    }

    /**
     * Trading blows in Monster Mode slows the drain but can't hold the mode up: each gain feeds at most 2, and 40 in all
     * (the review found hits taken refilled it to 100 and triggered the Awakening at full health).
     */
    @GameTest(template = "empty", batch = "noirm_flow_monster_feed", timeoutTicks = 100)
    public static void monsterModeCantBeFedForever(GameTestHelper helper) {
        SparringNinja garou = ninja(helper, "garou", 1.5f, 1.5f);
        CombatState state = CombatStates.get(garou);
        GarouMonster.setHunger(garou, GarouStyle.HUNGER_MAX);
        helper.runAfterDelay(2, () -> {
            GarouFight fight = GarouStyle.garou(state);
            helper.assertTrue(fight.monsterStage() == 1, "full Hunger: Monster Mode");
            GarouMonster.setHunger(garou, 20f);
            GarouMonster.feed(garou, GarouStyle.HUNGER_HIT_TAKEN + GarouStyle.HUNGER_KNOCKDOWN);
            near(helper, 20f + GarouStyle.MONSTER_FEED, fight.hunger(), "a hit in the mode feeds only a little");
            for (int n = 0; n < 40; n++) {
                GarouMonster.feed(garou, GarouStyle.HUNGER_HIT_TAKEN);
            }
            near(helper, 20f + GarouStyle.MONSTER_FEED_MAX, fight.hunger(), "and the mode's feeding stops at its cap");
            helper.assertTrue(fight.monsterStage() == 1 && !fight.awakenedUsed(), "full health: no Awakening, however hard the trade");
            GarouMonster.calm(garou);
            helper.succeed();
        });
    }

    /**
     * The engine names no style: each flow style brings its own hooks (Garou's), the rest play with positions and decks
     * alone; fragments come only from the other flow styles with something to master.
     */
    @GameTest(template = "empty")
    public static void stylesPlugInThroughHooks(GameTestHelper helper) {
        SparringNinja garou = ninja(helper, "garou", 0.5f, 0.5f);
        SparringNinja untrained = ninja(helper, "untrained", 2.5f, 0.5f);
        helper.assertTrue(FlowSystem.hooks(garou) == GarouStyle.HOOKS, "Garou's own hooks");
        helper.assertTrue(FlowSystem.hooks(untrained) == com.noirm.combat.FlowHooks.NONE, "Untrained has none");
        helper.assertFalse(FlowSystem.canEatIt(untrained, CombatStates.get(untrained)), "so no Eat It");
        near(helper, 1f, FlowSystem.damageTaken(untrained, CombatStates.get(untrained)), "and takes hits as they come");
        helper.assertFalse(GarouStyle.fragmentStyle(Noirm.id("garou")) || GarouStyle.fragmentStyle(Noirm.id("untrained"))
                || GarouStyle.fragmentStyle(Noirm.id("basic")), "no fragments from Garou, Untrained or an old style");
        helper.succeed();
    }

    /** A Garou keeps at most 12 learned moves: the oldest one not yet mastered goes first. */
    @GameTest(template = "empty")
    public static void learnedMovesAreCapped(GameTestHelper helper) {
        FlowBook book = new FlowBook();
        for (int n = 0; n < FlowBook.MAX_LEARNED + 2; n++) {
            book.learn("noirm:test/move_" + n);
            if (n == 0) {
                book.setPractice("noirm:test/move_0", GarouStyle.PRACTICE_MASTERED);
            }
        }
        helper.assertTrue(book.learnedMoves().size() == FlowBook.MAX_LEARNED, "kept " + book.learnedMoves().size());
        helper.assertTrue(book.hasLearned("noirm:test/move_0"), "the mastered one stays");
        helper.assertFalse(book.hasLearned("noirm:test/move_1") || book.hasLearned("noirm:test/move_2"), "the oldest others go");
        helper.assertTrue(book.hasLearned("noirm:test/move_" + (FlowBook.MAX_LEARNED + 1)), "the newest is in");
        helper.succeed();
    }

    /** Under half health, between moves, a Garou drops into Remnant once a fight, and Remnant hits harder while hurt. */
    @GameTest(template = "empty")
    public static void hurtGarouDropsIntoRemnant(GameTestHelper helper) {
        Player player = garouPlayer(helper);
        CombatState state = CombatStates.get(player);
        FlowFight fight = state.fight();
        ResourceLocation claw = Noirm.id("garou/stagger_claw");
        float healthy = GarouStyle.damageMultiplier(player, state, claw);
        GarouStyle.HOOKS.tick(player, state, fight, 0L);
        helper.assertFalse(GarouStyle.REMNANT.equals(state.flowPosition()), "no drop at full health");
        player.setHealth(player.getMaxHealth() * 0.4f);
        GarouStyle.HOOKS.tick(player, state, fight, 1L);
        helper.assertTrue(GarouStyle.REMNANT.equals(state.flowPosition()), "dropped into Remnant");
        near(helper, healthy * GarouStyle.REMNANT_DAMAGE, GarouStyle.damageMultiplier(player, state, claw), "Remnant hits harder hurt");
        state.setFlowPosition("prowl");
        GarouStyle.HOOKS.tick(player, state, fight, 2L);
        helper.assertTrue("prowl".equals(state.flowPosition()), "only once a fight");
        // the bonus follows where the move starts, not where he stands when it lands (it has carried him on by then)
        near(helper, healthy * GarouStyle.REMNANT_DAMAGE, GarouStyle.damageMultiplier(player, state, claw),
                "a Remnant move keeps its bonus wherever it ends");
        ResourceLocation rake = Noirm.id("garou/fang_rake");
        state.setFlowPosition(GarouStyle.REMNANT);
        near(helper, healthy, GarouStyle.damageMultiplier(player, state, rake), "a Prowl move gets none, even standing in Remnant");
        helper.succeed();
    }

    /**
     * The style book (GA27): a pinned move keeps its Mimic button while newer moves are learned, the other buttons take
     * the newest, an equipped fragment takes the last button, pins survive a save, and a forgotten move loses its pin.
     */
    @GameTest(template = "empty")
    public static void theStyleBookPinsMimicsButtons(GameTestHelper helper) {
        Player player = garouPlayer(helper);
        FlowBook book = data(player).flow();
        String[] moves = {"noirm:basic/jab", "noirm:basic/hook", "noirm:basic/backfist", "noirm:basic/body_shot", "noirm:basic/heavy_kick"};
        for (String m : moves) {
            book.learn(m);
        }
        helper.assertFalse(book.pinMimic(0, "noirm:basic/axe_kick", GarouStyle.MIMIC_SLOTS), "only a learned move can be pinned");
        helper.assertFalse(book.pinMimic(3, "noirm:basic/jab", GarouStyle.MIMIC_SLOTS), "there are three buttons");
        helper.assertTrue(book.pinMimic(1, "noirm:basic/jab", GarouStyle.MIMIC_SLOTS), "the oldest pinned to heavy");
        List<ResourceLocation> slots = GarouMimic.mimicMoves(player, null);
        same(helper, "basic/body_shot", slots.get(0), "light takes the second newest");
        same(helper, "basic/jab", slots.get(1), "heavy keeps its pin");
        same(helper, "basic/heavy_kick", slots.get(2), "third takes the newest");

        book.keepFragment("noirm:strong_fist", "noirm:basic/hook");
        helper.assertTrue(book.equipFragment("noirm:strong_fist"), "the fragment equips");
        slots = GarouMimic.mimicMoves(player, null);
        same(helper, "basic/hook", slots.get(2), "the fragment takes the last button");
        same(helper, "basic/jab", slots.get(1), "the pin stays");
        same(helper, "basic/heavy_kick", slots.get(0), "light takes the newest left");

        FlowBook copy = new FlowBook();
        copy.load(book.save());
        helper.assertTrue("noirm:basic/jab".equals(copy.mimicPin(1)), "the pin survives a save");

        for (int n = 0; n < FlowBook.MAX_LEARNED; n++) {
            book.learn("noirm:test/filler_" + n);
        }
        helper.assertFalse(book.hasLearned("noirm:basic/jab"), "the jab was forgotten");
        helper.assertTrue(book.mimicPin(1).isEmpty(), "and its pin went with it");
        book.clear();
        helper.succeed();
    }

    /** The flow book (decks, hits, learned moves, fragments) survives a save and a load. */
    @GameTest(template = "empty")
    public static void flowBookRoundTrip(GameTestHelper helper) {
        FlowBook book = new FlowBook();
        book.setDeckMove("noirm:garou", "prowl", "light", "noirm:garou/hunting_lunge");
        book.setHits("noirm:garou/fang_rake", 42);
        book.learn("noirm:basic/jab");
        book.setPractice("noirm:basic/jab", 7);
        book.keepFragment("noirm:water_stream", "noirm:water_stream/flowing_palm");
        book.equipFragment("noirm:water_stream");
        CompoundTag tag = book.save();
        FlowBook copy = new FlowBook();
        copy.load(tag);
        helper.assertTrue("noirm:garou/hunting_lunge".equals(copy.deckMove("noirm:garou", "prowl", "light")), "the deck");
        helper.assertTrue(copy.hits("noirm:garou/fang_rake") == 42, "the hits");
        helper.assertTrue(copy.hasLearned("noirm:basic/jab") && copy.practice("noirm:basic/jab") == 7, "the learned move");
        helper.assertTrue("noirm:water_stream/flowing_palm".equals(copy.fragment("noirm:water_stream")), "the fragment");
        helper.assertTrue("noirm:water_stream".equals(copy.equippedFragment()), "the equipped fragment");
        helper.succeed();
    }

    // ------------------------------------------------------------ Garou

    /** Hunger full: Monster Mode (bigger moves, takes less); under 35% health: Awakened (heals); burned out: exhausted. */
    @GameTest(template = "empty", batch = "noirm_flow_monster", timeoutTicks = 500)
    public static void hungerBecomesAMonster(GameTestHelper helper) {
        SparringNinja garou = ninja(helper, "garou", 1.5f, 1.5f);
        CombatState state = CombatStates.get(garou);
        state.setFlowPosition("prowl");
        GarouMonster.setHunger(garou, GarouStyle.HUNGER_MAX);
        helper.runAfterDelay(2, () -> {
            GarouFight fight = GarouStyle.garou(state);
            helper.assertTrue(fight.monsterStage() == 1, "full Hunger: Monster Mode");
            near(helper, GarouStyle.MONSTER_TAKEN, GarouStyle.damageTaken(state), "he takes less");
            same(helper, "garou/monster_rake", CombatSystem.resolveMove(garou, null, AttackInput.LIGHT), "the deck turns monstrous");
            garou.setHealth(garou.getMaxHealth() * 0.3f);
        });
        helper.runAfterDelay(5, () -> {
            GarouFight fight = GarouStyle.garou(state);
            helper.assertTrue(fight.monsterStage() == 2 && fight.awakenedUsed(), "hurt badly: Awakened");
            helper.assertTrue(garou.getHealth() > garou.getMaxHealth() * 0.45f, "and it heals: " + garou.getHealth());
            same(helper, "stance_garou_awakened", GarouStyle.HOOKS.stanceOverride(garou, state, null), "Awakened has its own stance");
            GarouMonster.setHunger(garou, 0.5f); // let it burn out
        });
        helper.runAfterDelay(9, () -> {
            GarouFight fight = GarouStyle.garou(state);
            helper.assertTrue(fight.monsterStage() == 0 && fight.hunger() == 0f, "burned out");
            helper.assertTrue(garou.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN)
                    && fight.exhausted(garou.level().getGameTime()), "and exhausted (slow, hits softer)");
            GarouMonster.setHunger(garou, GarouStyle.HUNGER_MAX);
        });
        helper.runAfterDelay(12, () -> {
            helper.assertTrue(GarouStyle.garou(state).monsterStage() == 1, "setHunger unfreezes it (the freeze is for fights)");
            GarouMonster.calm(garou);
            helper.assertTrue(GarouStyle.garou(state).monsterStage() == 0, "calm ends it with no exhaustion");
            helper.succeed();
        });
    }

    /** GA6: a move that hit him twice is learned, and he guards it on his own about 20% of the time. */
    @GameTest(template = "empty")
    public static void learnedMovesAreAutoGuarded(GameTestHelper helper) {
        SparringNinja garou = ninja(helper, "garou", 1.5f, 1.5f);
        CombatState state = CombatStates.get(garou);
        ResourceLocation jab = Noirm.id("basic/jab");
        helper.assertFalse(GarouMimic.autoGuard(garou, state, null, jab), "nothing learned: no auto-guard");
        GarouMimic.learn(garou, state, jab);
        helper.assertTrue(GarouMimic.knows(garou, state, jab), "learned");
        GarouStyle.garou(state).reseed(5L);
        int guarded = 0;
        for (int n = 0; n < 200; n++) {
            if (GarouMimic.autoGuard(garou, state, null, jab)) {
                guarded++;
            }
        }
        helper.assertTrue(guarded >= 28 && guarded <= 52, "auto-guarded " + guarded + " of 200 (about 20%)");
        helper.assertFalse(GarouMimic.autoGuard(garou, state, null, Noirm.id("basic/hook")), "only the learned move");
        helper.succeed();
    }

    /** Two clean hits from the same move teach it to a Garou fighter (and only clean hits). */
    @GameTest(template = "empty", batch = "noirm_flow_learn", timeoutTicks = 120)
    public static void twoHitsTeachAMove(GameTestHelper helper) {
        SparringNinja garou = steady(ninja(helper, "garou", 1.5f, 1.9f));
        SparringNinja academy = steady(ninja(helper, "basic", 1.5f, 0.5f));
        garou.setInvulnerable(false);
        face(academy, garou);
        face(garou, academy);
        ResourceLocation jab = Noirm.id("basic/jab");
        CombatState state = CombatStates.get(garou);
        helper.runAfterDelay(2, () -> helper.assertTrue(CombatSystem.requestAttack(academy, AttackInput.LIGHT), "the first jab"));
        helper.runAfterDelay(30, () -> {
            helper.assertFalse(GarouMimic.knows(garou, state, jab), "one hit isn't enough");
            net.minecraft.world.phys.Vec3 back = helper.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 1, 1.9));
            garou.moveTo(back.x, back.y, back.z, garou.getYRot(), 0f); // the first jab pushed him back a little
            garou.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
            face(academy, garou);
            face(garou, academy);
            helper.assertTrue(CombatSystem.requestAttack(academy, AttackInput.LIGHT), "the second jab");
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(GarouMimic.knows(garou, state, jab), "two hits: he's seen this one");
            clearAround(helper);
        });
    }

    /** Eat It (GA29): guard + sneak as a hit lands takes half of it, heals a little, and throws the same move back. */
    @GameTest(template = "empty", batch = "noirm_flow_eat", timeoutTicks = 100)
    public static void eatItTakesHalfAndAnswers(GameTestHelper helper) {
        SparringNinja garou = steady(ninja(helper, "garou", 1.5f, 1.9f));
        SparringNinja academy = steady(ninja(helper, "basic", 1.5f, 0.5f));
        garou.setInvulnerable(false);
        face(academy, garou);
        face(garou, academy);
        CombatState state = CombatStates.get(garou);
        CombatSystem.setGuard(garou, true);
        garou.setShiftKeyDown(true);
        helper.runAfterDelay(CombatSystem.PARRY_WINDOW + 3, () -> {
            helper.assertTrue(GarouMimic.canEatIt(garou, state), "guarding and crouched: ready to eat it");
            face(academy, garou);
            helper.assertTrue(CombatSystem.requestAttack(academy, AttackInput.LIGHT), "the jab comes");
        });
        float jab = CombatData.move(Noirm.id("basic/jab")).hit().damage();
        helper.succeedWhen(() -> {
            helper.assertTrue(state.fightIfPresent() != null && !GarouMimic.canEatIt(garou, state), "eaten (now on cooldown)");
            float lost = garou.getMaxHealth() - garou.getHealth();
            helper.assertTrue(lost > 0f && lost < jab * GarouStyle.EAT_IT_TAKEN, "took less than half the jab: " + lost);
            helper.assertTrue(GarouStyle.garou(state).hunger() >= GarouStyle.HUNGER_EAT_IT, "and fed his Hunger: " + GarouStyle.garou(state).hunger());
            garou.setShiftKeyDown(false);
            clearAround(helper);
        });
    }

    /**
     * Eat It feeds Hunger once (the eaten hit adds no second helping) and an eaten fist teaches like a clean hit; a plain
     * guard teaches nothing, and neither does a sword cut (a man with no sword can't copy one).
     */
    @GameTest(template = "empty")
    public static void eatItFeedsOnceAndTeaches(GameTestHelper helper) {
        Player player = garouPlayer(helper);
        CombatState state = CombatStates.get(player);
        SparringNinja academy = ninja(helper, "basic", 2.5f, 0.5f);
        CombatState theirs = CombatStates.get(academy);
        ResourceLocation jab = Noirm.id("basic/jab");
        for (int n = 0; n < GarouStyle.LEARN_HITS; n++) {
            GarouStyle.HOOKS.ateIt(player, state, 0f);
            GarouStyle.HOOKS.onHitTaken(player, state, academy, theirs, jab, CombatData.move(jab), true);
        }
        near(helper, GarouStyle.HUNGER_EAT_IT * GarouStyle.LEARN_HITS, GarouStyle.garou(state).hunger(), "each Eat It feeds once");
        helper.assertTrue(GarouMimic.knows(player, state, jab), "two eaten jabs: he's seen this one");
        ResourceLocation hook = Noirm.id("basic/hook");
        for (int n = 0; n < GarouStyle.LEARN_HITS; n++) {
            GarouStyle.HOOKS.onHitTaken(player, state, academy, theirs, hook, CombatData.move(hook), true);
        }
        helper.assertFalse(GarouMimic.knows(player, state, hook), "a plain guard teaches nothing");
        academy.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
        helper.assertFalse(FlowSystem.bareHanded(academy), "a sword in hand");
        for (int n = 0; n < GarouStyle.LEARN_HITS; n++) {
            GarouStyle.HOOKS.onHitTaken(player, state, academy, theirs, hook, CombatData.move(hook), false);
        }
        helper.assertFalse(GarouMimic.knows(player, state, hook), "an armed blow teaches nothing");
        academy.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.ItemStack.EMPTY);
        ResourceLocation counter = com.noirm.combat.CombatStyle.DEFAULT_COUNTER;
        for (int n = 0; n < GarouStyle.LEARN_HITS; n++) {
            GarouStyle.HOOKS.onHitTaken(player, state, academy, theirs, counter, CombatData.move(counter), false);
        }
        helper.assertFalse(GarouMimic.knows(player, state, counter), "a counter teaches nothing (it isn't a move you string)");
        clearAround(helper);
        helper.succeed();
    }

    /** A learned move on a Mimic button chains Mimic to Mimic like a jab; off a button, or outside Mimic, it has no flow. */
    @GameTest(template = "empty")
    public static void mimicMovesChain(GameTestHelper helper) {
        Player player = garouPlayer(helper);
        CombatState state = CombatStates.get(player);
        ResourceLocation jab = Noirm.id("basic/jab");
        data(player).flow().learn(jab.toString());
        state.setFlowPosition("prowl");
        helper.assertTrue(GarouStyle.HOOKS.borrowedFlow(player, state, jab) == null, "outside Mimic: no flow");
        state.setFlowPosition(GarouStyle.MIMIC);
        MoveFlow flow = GarouStyle.HOOKS.borrowedFlow(player, state, jab);
        helper.assertTrue(flow != null && GarouStyle.MIMIC.equals(flow.from()) && GarouStyle.MIMIC.equals(flow.end())
                && flow.weight() == MoveFlow.Weight.JAB, "on a button in Mimic: a Mimic jab, " + flow);
        helper.assertTrue(GarouStyle.HOOKS.borrowedFlow(player, state, Noirm.id("basic/hook")) == null, "a move he never learned: none");
        // a copied move that has a flow of its own (Untrained's, a fragment) still plays as Mimic's while it's on a button
        ResourceLocation untrained = Noirm.id("untrained/jab");
        data(player).flow().learn(untrained.toString());
        MoveFlow lent = FlowSystem.flowFor(player, state, untrained, CombatData.move(untrained));
        helper.assertTrue(lent != null && GarouStyle.MIMIC.equals(lent.from()) && GarouStyle.MIMIC.equals(lent.end()),
                "Untrained's jab from Mimic chains as Mimic's: " + lent);
        helper.succeed();
    }

    /** A just-frame guard is a parry even crouched: the parry wins outright, so Eat It doesn't fire (and stays ready). */
    @GameTest(template = "empty", batch = "noirm_flow_parry_eat", timeoutTicks = 100)
    public static void aParryBeatsEatIt(GameTestHelper helper) {
        SparringNinja garou = steady(ninja(helper, "garou", 1.5f, 1.9f));
        SparringNinja academy = steady(ninja(helper, "basic", 1.5f, 0.5f));
        garou.setInvulnerable(false);
        face(academy, garou);
        face(garou, academy);
        CombatState state = CombatStates.get(garou);
        CombatState theirs = CombatStates.get(academy);
        helper.runAfterDelay(2, () -> {
            garou.setShiftKeyDown(true);
            CombatSystem.setGuard(garou, true); // raised as the jab starts: it lands inside the parry window
            face(academy, garou);
            helper.assertTrue(CombatSystem.requestAttack(academy, AttackInput.LIGHT), "the jab comes");
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(theirs.phase() == CombatPhase.STAGGER, "parried: the attacker reels");
            helper.assertTrue(garou.getHealth() == garou.getMaxHealth(), "a parry takes nothing");
            helper.assertTrue(GarouMimic.canEatIt(garou, state), "and Eat It wasn't spent");
            garou.setShiftKeyDown(false);
            clearAround(helper);
        });
    }

    /** Eat It costs posture: with his balance nearly gone, the eaten blow breaks him, and there's no answer. */
    @GameTest(template = "empty", batch = "noirm_flow_eat_break", timeoutTicks = 100)
    public static void eatItCanBreakHim(GameTestHelper helper) {
        SparringNinja garou = steady(ninja(helper, "garou", 1.5f, 1.9f));
        SparringNinja academy = steady(ninja(helper, "basic", 1.5f, 0.5f));
        garou.setInvulnerable(false);
        face(academy, garou);
        face(garou, academy);
        CombatState state = CombatStates.get(garou);
        CombatSystem.setGuard(garou, true);
        garou.setShiftKeyDown(true);
        helper.runAfterDelay(CombatSystem.PARRY_WINDOW + 3, () -> {
            helper.assertTrue(GarouMimic.canEatIt(garou, state), "ready to eat it");
            CombatSystem.addPostureDamage(garou, state.maxPosture() - state.posture() - 0.5f);
            face(academy, garou);
            helper.assertTrue(CombatSystem.requestAttack(academy, AttackInput.LIGHT), "the jab comes");
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(state.phase() == CombatPhase.STAGGER, "the eaten blow broke his posture");
            helper.assertFalse(Noirm.id("basic/jab").equals(state.moveId()), "so no jab comes back");
            garou.setShiftKeyDown(false);
            clearAround(helper);
        });
    }

    /** Eat It answers in kind: the eaten jab comes straight back at them, as his own move. */
    @GameTest(template = "empty", batch = "noirm_flow_eat_back", timeoutTicks = 100)
    public static void eatItThrowsTheirMoveBack(GameTestHelper helper) {
        SparringNinja garou = steady(ninja(helper, "garou", 1.5f, 1.9f));
        SparringNinja academy = steady(ninja(helper, "basic", 1.5f, 0.5f));
        garou.setInvulnerable(false);
        face(academy, garou);
        face(garou, academy);
        CombatState state = CombatStates.get(garou);
        CombatSystem.setGuard(garou, true);
        garou.setShiftKeyDown(true);
        helper.runAfterDelay(CombatSystem.PARRY_WINDOW + 3, () -> {
            helper.assertTrue(GarouMimic.canEatIt(garou, state), "ready to eat it");
            face(academy, garou);
            helper.assertTrue(CombatSystem.requestAttack(academy, AttackInput.LIGHT), "the jab comes");
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(Noirm.id("basic/jab").equals(state.moveId()), "he throws their jab straight back");
            garou.setShiftKeyDown(false);
            clearAround(helper);
        });
    }

    /** Blocking isn't trading: a guarded blow feeds Hunger next to nothing (Eat It is how he feeds on a guard). */
    @GameTest(template = "empty")
    public static void blockingBarelyFeeds(GameTestHelper helper) {
        SparringNinja garou = ninja(helper, "garou", 1.5f, 1.5f);
        SparringNinja academy = ninja(helper, "basic", 2.5f, 0.5f);
        CombatState state = CombatStates.get(garou);
        ResourceLocation jab = Noirm.id("basic/jab");
        GarouStyle.HOOKS.onHitTaken(garou, state, academy, CombatStates.get(academy), jab, CombatData.move(jab), true);
        near(helper, GarouStyle.HUNGER_GUARDED_TAKEN, GarouStyle.garou(state).hunger(), "a blocked jab");
        GarouStyle.HOOKS.onHitTaken(garou, state, academy, CombatStates.get(academy), jab, CombatData.move(jab), false);
        near(helper, GarouStyle.HUNGER_GUARDED_TAKEN + GarouStyle.HUNGER_HIT_TAKEN, GarouStyle.garou(state).hunger(), "a clean one");
        helper.succeed();
    }

    /** The duel's slow start is for duels: against a mob the first exchanges hit full, against a fighter they hold back. */
    @GameTest(template = "empty", batch = "noirm_flow_duel_penalty")
    public static void slowStartOnlyInDuels(GameTestHelper helper) {
        SparringNinja garou = ninja(helper, "garou", 0.5f, 0.5f);
        SparringNinja fighter = ninja(helper, "basic", 2.5f, 0.5f);
        net.minecraft.world.entity.monster.Zombie zombie = helper.spawnWithNoFreeWill(
                net.minecraft.world.entity.EntityType.ZOMBIE, 0.5f, 2f, 2.5f);
        CombatState state = CombatStates.get(garou);
        ResourceLocation rake = Noirm.id("garou/fang_rake");
        float vsMob = GarouStyle.damageMultiplier(garou, state, rake, zombie);
        float vsFighter = GarouStyle.damageMultiplier(garou, state, rake, fighter);
        helper.assertTrue(GarouStyle.isDuelist(fighter) && !GarouStyle.isDuelist(zombie), "a fighter duels, a zombie doesn't");
        near(helper, GarouStyle.EARLY_DAMAGE, vsFighter / vsMob, "the slow start against a fighter only");
        zombie.discard();
        helper.succeed();
    }

    /** A blow that breaks him through Eat It pays nothing back: no Hunger, no heal (the cooldown still stands). */
    @GameTest(template = "empty")
    public static void aBrokenEatItPaysNothing(GameTestHelper helper) {
        SparringNinja garou = ninja(helper, "garou", 1.5f, 1.5f);
        garou.setInvulnerable(false);
        CombatState state = CombatStates.get(garou);
        garou.setHealth(garou.getMaxHealth() - 6f);
        float before = garou.getHealth();
        GarouStyle.HOOKS.ateIt(garou, state, 4f, true);
        near(helper, 0f, GarouStyle.garou(state).hunger(), "broken: no Hunger");
        near(helper, before, garou.getHealth(), "broken: no heal");
        CombatSystem.setGuard(garou, true);
        garou.setShiftKeyDown(true);
        helper.assertFalse(GarouMimic.canEatIt(garou, state), "the cooldown still stands");
        garou.setShiftKeyDown(false);
        CombatSystem.setGuard(garou, false);
        GarouStyle.HOOKS.ateIt(garou, state, 4f, false);
        near(helper, GarouStyle.HUNGER_EAT_IT, GarouStyle.garou(state).hunger(), "a clean Eat It feeds");
        helper.assertTrue(garou.getHealth() > before, "and heals");
        helper.succeed();
    }

    /** Auto-guard is a reflex for an idle Garou: not mid-swing, and not for a few seconds after an Eat It. */
    @GameTest(template = "empty")
    public static void autoGuardRestsAfterEatIt(GameTestHelper helper) {
        SparringNinja garou = ninja(helper, "garou", 1.5f, 1.5f);
        CombatState state = CombatStates.get(garou);
        ResourceLocation jab = Noirm.id("basic/jab");
        GarouMimic.learn(garou, state, jab);
        GarouStyle.garou(state).reseed(5L);
        state.setFlowPosition("prowl");
        GarouStyle.HOOKS.ateIt(garou, state, 0f);
        for (int n = 0; n < 100; n++) {
            helper.assertFalse(GarouMimic.autoGuard(garou, state, null, jab), "no reflex guard right after an Eat It");
        }
        helper.assertTrue(CombatSystem.requestAttack(garou, AttackInput.LIGHT), "he swings");
        helper.assertTrue(state.phase() != CombatPhase.IDLE, "mid-swing");
        for (int n = 0; n < 100; n++) {
            helper.assertFalse(GarouMimic.autoGuard(garou, state, null, jab), "no reflex guard mid-swing");
        }
        helper.succeed();
    }

    /** Monster Mode's deck wins in every position, Mimic included: a full Hunger plays the monster moves, not copies. */
    @GameTest(template = "empty", batch = "noirm_flow_monster_mimic", timeoutTicks = 100)
    public static void monsterModeOverridesMimic(GameTestHelper helper) {
        SparringNinja garou = ninja(helper, "garou", 1.5f, 1.5f);
        CombatState state = CombatStates.get(garou);
        GarouMimic.learn(garou, state, Noirm.id("basic/jab"));
        state.setFlowPosition(GarouStyle.MIMIC);
        GarouMonster.setHunger(garou, GarouStyle.HUNGER_MAX);
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(GarouStyle.garou(state).monsterStage() == 1, "full Hunger: Monster Mode");
            same(helper, "garou/monster_rake", CombatSystem.resolveMove(garou, null, AttackInput.LIGHT), "the monster deck, even in Mimic");
            GarouMonster.calm(garou);
            helper.succeed();
        });
    }

    /** A copied finisher on a Mimic button is thrown as a jab: copying a move doesn't copy its weight. */
    @GameTest(template = "empty")
    public static void copiedFinishersWeighAsJabs(GameTestHelper helper) {
        Player player = garouPlayer(helper);
        CombatState state = CombatStates.get(player);
        ResourceLocation haymaker = Noirm.id("untrained/haymaker");
        data(player).flow().learn(haymaker.toString());
        state.setFlowPosition(GarouStyle.MIMIC);
        helper.assertTrue(FlowSystem.weight(player, state, haymaker, CombatData.move(haymaker)) == MoveFlow.Weight.JAB,
                "Untrained's finisher from Mimic weighs as a jab");
        helper.assertTrue(GarouMimic.copiedBlend(player, state, haymaker) == GarouStyle.COPIED_BLEND_TICKS,
                "a copied move blends in from the copied stance");
        helper.assertTrue(GarouMimic.copiedBlend(player, state, Noirm.id("garou/mirror_jab")) == 0, "his own moves carry their own blend");
        state.setFlowPosition("prowl");
        helper.assertTrue(GarouMimic.copiedBlend(player, state, haymaker) == 0, "outside Mimic nothing is copied");
        helper.succeed();
    }

    /** Talking to Garou while his lesson waits on the Hero Hunt sends the heroes (once: talking again starts no second). */
    @GameTest(template = "empty", batch = "noirm_hero_hunt_talk", timeoutTicks = 100)
    public static void garouSendsTheHeroes(GameTestHelper helper) {
        floor(helper);
        net.minecraft.server.level.ServerPlayer player = ProgressGameTests.player(helper);
        ShinobiData data = ProgressGameTests.data(player);
        var garou = com.noirm.master.MasterData.get(HeroHunt.MASTER);
        helper.assertTrue(garou != null, "Garou the master");
        data.masters().startTrial(HeroHunt.MASTER.toString(), "way_of_the_monster");
        try {
            com.noirm.master.LessonTrials.talk(player, HeroHunt.MASTER, garou);
            HeroHunt.Hunt hunt = HeroHunt.hunt(player);
            helper.assertTrue(hunt != null && !hunt.heroes.isEmpty(), "talking to him starts the hunt");
            SparringNinja hero = (SparringNinja) helper.getLevel().getEntity(hunt.heroes.iterator().next());
            net.minecraft.world.item.ItemStack chest = hero.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.CHEST);
            helper.assertTrue(chest.hasTag() && chest.getTag().contains(com.noirm.gear.Drapes.SEWN_CAPE)
                    && hero.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty(), "heroes wear a cape, no mask");
            long leaders = hunt.heroes.stream().map(id -> helper.getLevel().getEntity(id))
                    .filter(e -> e != null && HeroHunt.isLeader(e)).count();
            helper.assertTrue(leaders == 1, "one hero leads the wave");
            helper.assertTrue(hunt.heroes.stream().map(id -> helper.getLevel().getEntity(id))
                    .allMatch(e -> e instanceof SparringNinja n && n.hasEffect(net.minecraft.world.effect.MobEffects.GLOWING) == HeroHunt.isLeader(n)),
                    "and only the leader glows");
            com.noirm.master.LessonTrials.talk(player, HeroHunt.MASTER, garou);
            helper.assertTrue(HeroHunt.hunt(player) == hunt, "talking again starts no second hunt");
        } finally {
            HeroHunt.stop(player);
            HeroHunt.resetReward(player);
            ProgressGameTests.leave(helper, player);
        }
        helper.succeed();
    }

    /** Drawing a weapon in Monster Mode ends it the hard way (exhausted), not for free. */
    @GameTest(template = "empty", batch = "noirm_flow_weapon_swap", timeoutTicks = 100)
    public static void aWeaponEndsMonsterModeTired(GameTestHelper helper) {
        SparringNinja garou = ninja(helper, "garou", 1.5f, 1.5f);
        CombatState state = CombatStates.get(garou);
        GarouMonster.setHunger(garou, GarouStyle.HUNGER_MAX);
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(GarouStyle.garou(state).monsterStage() == 1, "full Hunger: Monster Mode");
            garou.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND,
                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_SWORD));
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(GarouStyle.garou(state).monsterStage() == 0, "the sword ends the mode");
            helper.assertTrue(GarouStyle.garou(state).exhausted(garou.level().getGameTime())
                    && garou.hasEffect(net.minecraft.world.effect.MobEffects.MOVEMENT_SLOWDOWN), "and he's spent, as if it burned out");
            ResourceLocation jab = Noirm.id("basic/jab");
            near(helper, GarouStyle.EXHAUSTED_DAMAGE, FlowSystem.damageMultiplier(garou, state, jab, CombatData.move(jab)),
                    "the sword swings tired too");
            clearAround(helper);
        });
    }

    /**
     * The Hero Hunt (GA12): three waves (1, 2, 3 heroes) measured against your stats, who attack only you; clearing them
     * pays ryo and moves Garou's lesson trial on (the way to his style, T15).
     */
    @GameTest(template = "empty", batch = "noirm_hero_hunt", timeoutTicks = 100)
    public static void heroHuntWavesAndReward(GameTestHelper helper) {
        floor(helper);
        net.minecraft.server.level.ServerPlayer player = ProgressGameTests.player(helper);
        ShinobiData data = ProgressGameTests.data(player);
        data.setSpeed(80f);
        data.setTaijutsu(60f);
        helper.assertTrue(HeroHunt.heroStat(80f, 0) == 80f * HeroHunt.WAVE_STRENGTH[0] && HeroHunt.heroStat(1f, 2) == HeroHunt.MIN_STAT,
                "heroes scale to you, never under the floor");
        var garou = com.noirm.master.MasterData.get(Noirm.id("garou"));
        helper.assertTrue(garou != null && garou.style().isPresent() && !garou.grantsStyle(), "Garou teaches his style by lesson only");
        data.masters().startTrial("noirm:garou", "way_of_the_monster");
        try {
            HeroHunt.Hunt hunt = HeroHunt.start(player);
            helper.assertTrue(hunt != null && HeroHunt.start(player) == null, "one hunt at a time");
            helper.assertTrue(HeroHunt.cooldownLeft(player) > 0, "calling the next one waits (without cheats)");
            helper.assertTrue(hunt.heroes.size() == HeroHunt.WAVE_SIZE[0], "wave 1: " + hunt.heroes.size() + " heroes");
            SparringNinja hero = (SparringNinja) helper.getLevel().getEntity(hunt.heroes.iterator().next());
            near(helper, 80f * HeroHunt.WAVE_STRENGTH[0], hero.stat(com.noirm.training.TrainingSystem.Stat.SPEED), "the hero's speed follows yours");
            helper.assertTrue(com.noirm.world.wild.WildNinjas.wouldAttack(hero, player), "heroes come for you");
            helper.assertTrue(hero.getPersistentData().getBoolean(com.noirm.training.KillXp.REWARDED_TAG), "heroes give no kill XP");
            SparringNinja bystander = ninja(helper, "basic", 1.5f, 0.5f);
            helper.assertFalse(com.noirm.world.wild.WildNinjas.wouldAttack(hero, bystander), "and nobody else");
            helper.assertTrue(hero.getCustomName() != null && hero.getCustomName().getContents()
                    instanceof net.minecraft.network.chat.contents.TranslatableContents t
                    && t.getKey().equals(HeroHunt.isLeader(hero) ? "hero.noirm.leader.c" : "hero.noirm.rank.c"),
                    "wave 1 are C-Class heroes (its leader titled so): " + hero.getCustomName());
            var board = helper.getLevel().getScoreboard();
            helper.assertTrue(HeroHunt.isLeader(hero) && board.getPlayersTeam(hero.getScoreboardName()) != null
                    && HeroHunt.LEADER_TEAM.equals(board.getPlayersTeam(hero.getScoreboardName()).getName()),
                    "the wave's leader is in the gold team (it colours the glowing outline)");
            HeroHunt.tick(helper.getLevel(), player, hunt);
            helper.assertTrue(hunt.heroes.contains(hero.getUUID()), "a hero still standing keeps the wave up");
            helper.assertTrue(HeroHunt.skipWave(player) == 1 && hunt.heroes.size() == HeroHunt.WAVE_SIZE[1], "wave 2: two heroes");
            helper.assertTrue(board.getPlayersTeam(hero.getScoreboardName()) == null, "a leader gone for good leaves the gold team");
            helper.assertTrue(HeroHunt.skipWave(player) == 2 && hunt.heroes.size() == HeroHunt.WAVE_SIZE[2], "wave 3: three heroes");
            int ryo = com.noirm.economy.Ryo.balance(player);
            helper.assertTrue(HeroHunt.skipWave(player) == -1 && HeroHunt.hunt(player) == null, "the last wave down: the hunt is won");
            helper.assertTrue(com.noirm.economy.Ryo.balance(player) > ryo, "and it pays");
            helper.assertTrue(com.noirm.master.LessonTrials.passed(data, Noirm.id("garou"), garou.lesson("way_of_the_monster").orElseThrow()),
                    "Garou's trial counts the hunt");
            helper.assertFalse(HeroHunt.isHero(hero), "the heroes are gone");
            // Again the same day: the lesson still counts, the bounty doesn't pay twice (no ryo farm).
            int paid = com.noirm.economy.Ryo.balance(player);
            HeroHunt.start(player);
            HeroHunt.skipWave(player);
            HeroHunt.skipWave(player);
            helper.assertTrue(HeroHunt.skipWave(player) == -1, "won again");
            helper.assertTrue(com.noirm.economy.Ryo.balance(player) == paid, "but the bounty pays once a day");
        } finally {
            HeroHunt.stop(player);
            HeroHunt.resetReward(player);
            ProgressGameTests.leave(helper, player);
        }
        helper.succeed();
    }

    // ------------------------------------------------------------ helpers

    private static FlowStyle flow(GameTestHelper helper, ResourceLocation id) {
        CombatStyle style = CombatData.style(id);
        helper.assertTrue(style != null && style.flow().isPresent(), id + " is a flow style");
        return style.flow().get();
    }

    /** Every move in a flow style's decks and finishers, normal and in its mode. */
    private static List<ResourceLocation> deckMoves() {
        List<ResourceLocation> out = new ArrayList<>();
        for (ResourceLocation id : List.of(GAROU, UNTRAINED)) {
            CombatStyle style = CombatData.style(id);
            if (style == null || style.flow().isEmpty()) {
                continue;
            }
            for (FlowStyle.Position p : style.flow().get().positions()) {
                List<FlowStyle.Loadout> loadouts = new ArrayList<>(List.of(p.base()));
                p.mode().ifPresent(loadouts::add);
                for (FlowStyle.Loadout l : loadouts) {
                    for (ResourceLocation m : l.deck().values()) {
                        if (!out.contains(m)) {
                            out.add(m);
                        }
                    }
                    l.finisher().filter(m -> !out.contains(m)).ifPresent(out::add);
                }
            }
        }
        return out;
    }

    /** The longest stretch (ticks) before the hit tick in which the pose does not change. */
    private static float heldFor(KeyframeAnimation anim, int windup) {
        SkeletonPose a = new SkeletonPose(), b = new SkeletonPose();
        float step = 0.1f, best = 0f, run = 0f;
        for (float t = 0.5f; t + step < windup - 0.05f; t += step) {
            a.clear();
            b.clear();
            anim.sample(t, a);
            anim.sample(t + step, b);
            boolean still = true;
            for (Bone bone : Bone.values()) {
                for (int c = 0; c < SkeletonPose.CHANNELS && still; c++) {
                    if (a.isSet(bone, c) && Math.abs(a.get(bone, c) - b.get(bone, c)) > 1.0e-3f) {
                        still = false;
                    }
                }
            }
            run = still ? run + step : 0f;
            best = Math.max(best, run);
        }
        return best;
    }

    private static Player garouPlayer(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        StyleSystem.grant(player, GAROU);
        helper.assertTrue(StyleSystem.choose(player, GAROU), "Garou chosen");
        return player;
    }

    private static ShinobiData data(Player player) {
        return ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
    }

    private static SparringNinja ninja(GameTestHelper helper, String style, float x, float z) {
        floor(helper);
        SparringNinja ninja = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), x, 1f, z);
        ninja.setCombatStyle(Noirm.id(style));
        ninja.joinClan(TestClans.PLAIN);
        return ninja;
    }

    private static void same(GameTestHelper helper, String expected, ResourceLocation actual, String what) {
        helper.assertTrue(Noirm.id(expected).equals(actual), what + ": expected " + expected + ", got " + actual);
    }

    private static void near(GameTestHelper helper, float expected, float actual, String what) {
        helper.assertTrue(Math.abs(expected - actual) < 1.0e-3f, what + ": expected " + expected + ", got " + actual);
    }
}
