package com.noirm.gametest;

import static com.noirm.gametest.TestKit.*;

import com.noirm.Noirm;
import com.noirm.combat.AttackInput;
import com.noirm.combat.CombatData;
import com.noirm.combat.CombatMove;
import com.noirm.combat.CombatPhase;
import com.noirm.combat.CombatState;
import com.noirm.combat.CombatStates;
import com.noirm.combat.CombatSystem;
import com.noirm.combat.CombatTells;
import com.noirm.combat.Evasion;
import com.noirm.combat.EvasionContext;
import com.noirm.combat.Evasions;
import com.noirm.combat.PatternMemory;
import com.noirm.combat.Struggle;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.Substitution;
import com.noirm.registry.NoirmEntities;
import com.noirm.training.TrainingSystem;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * The evasion wave (docs/WAVE_COMBAT_EVASION.md): evasions picked by context, their i-frames, perfect windows and
 * follow-ups, Substitution and Body Flicker as evasions, struggles, enemy tells and NPC pattern memory.
 */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class EvasionGameTests {
    private static final ResourceLocation ROLL = Noirm.id("roll");
    private static final ResourceLocation SLIP = Noirm.id("slip");
    private static final ResourceLocation BACKFLIP = Noirm.id("backflip");
    private static final ResourceLocation FORWARD_STEP = Noirm.id("forward_step");
    private static final ResourceLocation CIRCLE_STEP = Noirm.id("circle_step");
    private static final ResourceLocation AIR_STEP = Noirm.id("air_step");
    private static final ResourceLocation WALL_KICK = Noirm.id("wall_kick");
    private static final ResourceLocation DRAW_STEP = Noirm.id("draw_step");
    private static final ResourceLocation SUBSTITUTION = Noirm.id("substitution");
    private static final ResourceLocation BODY_FLICKER = Noirm.id("body_flicker");

    private EvasionGameTests() {}

    // ------------------------------------------------------------ evasions

    /** Every evasion file loads, and the default set is there. */
    @GameTest(template = "empty")
    public static void evasionDataLoads(GameTestHelper helper) {
        for (String id : new String[]{"roll", "forward_step", "backflip", "circle_step", "wall_kick", "air_step", "slip", "drunken_sway",
                "draw_step", "gale_step", "crane_leap", "body_flicker", "rotation", "substitution"}) {
            helper.assertTrue(Evasions.get(Noirm.id(id)) != null, "evasion " + id + " should load");
        }
        Evasion roll = Evasions.get(ROLL);
        helper.assertTrue(roll.fromStyle() && roll.priority() == 0, "the roll is the style's own dodge, the fallback");
        helper.succeed();
    }

    /** Context picks the evasion: direction, holding back, lock-on, air, a wall, an incoming hit. */
    @GameTest(template = "empty", batch = "noirm_evasion_context")
    public static void evasionPickedByContext(GameTestHelper helper) {
        SparringNinja ninja = ninja(helper, "basic", 1.5f, 1.5f);
        SparringNinja enemy = ninja(helper, "basic", 0.5f, 0.5f);
        helper.assertTrue(ROLL.equals(pick(ninja, "back", -1, 0, false, null, false, null)), "a tap back is the roll");
        helper.assertTrue(ROLL.equals(pick(ninja, "none", 0, 0, false, null, false, null)), "no steering is the roll");
        helper.assertTrue(BACKFLIP.equals(pick(ninja, "back", -1, 0, true, null, false, null)), "holding back is a backflip");
        helper.assertTrue(FORWARD_STEP.equals(pick(ninja, "forward", 1, 0, false, null, false, null)), "going in is a forward step");
        helper.assertTrue(ROLL.equals(pick(ninja, "side", 0, 1, false, null, false, null)), "sideways, not locked on: the roll");
        helper.assertTrue(CIRCLE_STEP.equals(pick(ninja, "side", 0, 1, false, enemy, false, null)), "locked on and sideways: a circle step");
        helper.assertTrue(AIR_STEP.equals(pick(ninja, "back", -1, 0, true, enemy, true, null)), "in the air: an air step");
        helper.assertTrue(WALL_KICK.equals(pick(ninja, "back", -1, 0, false, null, false, new Vec3(0, 0, 1))), "into a wall: a wall kick");
        EvasionContext incoming = Evasions.context(ninja, -1, 0, true).withIncoming(enemy, 3);
        helper.assertTrue(SLIP.equals(Evasions.choose(ninja, incoming)), "a hit landing now: a slip (over the backflip)");
        // A style evasion only for its style: the Iai draw-step.
        SparringNinja iai = ninja(helper, "blade_iai", 0.5f, 2.5f);
        helper.assertTrue(DRAW_STEP.equals(pick(iai, "side", 0, 1, false, null, false, null)), "Iai steps aside with a draw-step");
        helper.assertTrue(ROLL.equals(pick(ninja, "side", 0, 1, false, null, false, null)), "...and nobody else does");
        // The real context: a wall right behind is seen.
        helper.setBlock(new BlockPos(1, 1, 0), Blocks.STONE);
        helper.setBlock(new BlockPos(1, 2, 0), Blocks.STONE);
        ninja.moveTo(helper.absoluteVec(new Vec3(1.5, 1, 1.25)));
        ninja.setYRot(0); // facing +z: back is -z, where the wall is
        helper.assertTrue(Evasions.context(ninja, -1, 0, false).wallNormal() != null, "the wall behind is seen");
        helper.succeed();
    }

    /** A real incoming hit: an enemy's heavy in its last wind-up ticks makes the dodge a slip. */
    @GameTest(template = "empty", batch = "noirm_evasion_incoming", timeoutTicks = 40)
    public static void incomingHitMakesASlip(GameTestHelper helper) {
        SparringNinja attacker = ninja(helper, "basic", 1.5f, 0.5f);
        SparringNinja dodger = ninja(helper, "basic", 1.5f, 2.2f);
        face(attacker, dodger);
        face(dodger, attacker);
        helper.assertTrue(CombatSystem.requestAttack(attacker, AttackInput.HEAVY), "the heavy starts");
        helper.succeedWhen(() -> {
            EvasionContext c = Evasions.context(dodger, -1, 0, false);
            helper.assertTrue(c.incoming() == attacker, "the hit isn't landing yet");
            helper.assertTrue(SLIP.equals(Evasions.choose(dodger, c)), "a slip, got " + Evasions.choose(dodger, c));
            helper.assertTrue(CombatSystem.requestDodge(dodger, c), "it goes off");
            CombatState s = CombatStates.get(dodger);
            helper.assertTrue(SLIP.equals(s.evasionId()) && s.dodgePerfect() == 5 && s.dodgeIframes() == 6, "the slip's own windows");
            Struggle.clearAll();
            clearAround(helper);
        });
    }

    /** Each evasion has its own i-frames and perfect window; a hit in the perfect window opens its counter window. */
    @GameTest(template = "empty", batch = "noirm_evasion_frames", timeoutTicks = 40)
    public static void evasionFramesAndPerfectWindow(GameTestHelper helper) {
        SparringNinja attacker = ninja(helper, "basic", 1.5f, 0.5f);
        SparringNinja flipper = ninja(helper, "basic", 0.5f, 2.5f);
        SparringNinja slipper = ninja(helper, "basic", 2.5f, 2.5f);
        helper.assertTrue(CombatSystem.requestEvasion(flipper, BACKFLIP, -1f, 0f), "the backflip goes off");
        CombatState flip = CombatStates.get(flipper);
        CombatState slip = CombatStates.get(slipper);
        helper.assertTrue(flip.dodgeIframes() == 7 && flip.dodgePerfect() == 3 && flip.phaseLength() == 12, "backflip 12/7/3");
        helper.runAfterDelay(4, () -> {
            // Tick 4: inside the backflip's i-frames (7) but past its perfect window (3).
            helper.assertTrue(CombatSystem.onIncomingAttack(flipper, flipper.damageSources().mobAttack(attacker)), "the backflip is untouchable");
            helper.assertTrue(flip.dodgeCounterTicks() == 0, "past the backflip's perfect window: no counter");
        });
        helper.runAfterDelay(9, () -> {
            helper.assertTrue(CombatSystem.classify(flipper, flip, attacker) == CombatSystem.Outcome.HIT, "after the i-frames it can be hit");
            helper.assertTrue(CombatSystem.requestEvasion(slipper, SLIP, 0f, 1f), "the slip goes off");
            helper.assertTrue(slip.dodgeIframes() == 6 && slip.dodgePerfect() == 5 && slip.phaseLength() == 8, "slip 8/6/5");
        });
        helper.runAfterDelay(13, () -> {
            // Tick 4 of the slip: inside its perfect window (5), which the backflip's (3) would have missed.
            helper.assertTrue(CombatSystem.onIncomingAttack(slipper, slipper.damageSources().mobAttack(attacker)), "the slip is untouchable");
            helper.assertTrue(slip.dodgeCounterTicks() == 20, "inside its perfect window: a 20-tick counter window, got " + slip.dodgeCounterTicks());
        });
        helper.runAfterDelay(16, () -> clearAround(helper));
    }

    /** Follow-ups: a forward step into a dash strike, a draw-step into a fast draw, a wall kick into an air step. */
    @GameTest(template = "empty", batch = "noirm_evasion_followups", timeoutTicks = 40)
    public static void evasionFollowUpWindows(GameTestHelper helper) {
        SparringNinja stepper = ninja(helper, "basic", 0.5f, 0.5f);
        SparringNinja iai = ninja(helper, "blade_iai", 2.5f, 0.5f);
        SparringNinja kicker = ninja(helper, "basic", 1.5f, 2.5f);
        helper.assertTrue(CombatSystem.requestEvasion(stepper, FORWARD_STEP, 1f, 0f), "forward step");
        helper.assertTrue(CombatSystem.requestEvasion(iai, DRAW_STEP, 0f, 1f), "draw-step");
        helper.assertTrue(CombatSystem.requestEvasion(kicker, WALL_KICK, -1f, 0f), "wall kick");
        helper.runAfterDelay(4, () -> {
            EvasionContext air = new EvasionContext("back", -1, 0, false, null, true, null, null, 0, false, false);
            helper.assertTrue(CombatSystem.requestDodge(kicker, air), "the wall kick chains into...");
            helper.assertTrue(AIR_STEP.equals(CombatStates.get(kicker).evasionId()), "...an air step, got " + CombatStates.get(kicker).evasionId());
        });
        helper.runAfterDelay(7, () -> {
            helper.assertTrue(CombatSystem.requestAttack(stepper, AttackInput.LIGHT), "the step cancels into an attack");
            helper.assertTrue(CombatStates.get(stepper).isDashStrike(), "a dash strike");
            helper.assertTrue(CombatSystem.requestAttack(iai, AttackInput.LIGHT), "the draw-step cancels into an attack");
            CombatState s = CombatStates.get(iai);
            helper.assertTrue(s.phase() == CombatPhase.WINDUP && s.phaseLength() <= CombatSystem.FAST_ATTACK_WINDUP,
                    "a near-instant draw: " + s.phase() + " " + s.phaseLength());
        });
        helper.runAfterDelay(20, () -> clearAround(helper));
    }

    /** Substitution as an evasion: a log takes the hit, you're behind them, and the counter window opens. */
    @GameTest(template = "empty", batch = "noirm_evasion_substitution", timeoutTicks = 40)
    public static void substitutionAsEvasion(GameTestHelper helper) {
        SparringNinja attacker = ninja(helper, "basic", 1.5f, 0.5f);
        SparringNinja dodger = ninja(helper, "basic", 1.5f, 2.2f);
        face(attacker, dodger);
        EvasionContext c = Evasions.context(dodger, 0, 0, false).withIncoming(attacker, 6).withFlags(false, true, false);
        dodger.knownJutsu().remove(Noirm.id("universal/substitution")); // ninjas start knowing it: forget it first
        helper.assertFalse(CombatSystem.requestEvasion(dodger, SUBSTITUTION, c), "not without knowing the jutsu");
        dodger.teach(Noirm.id("universal/substitution"));
        float chakra = dodger.chakra();
        helper.assertTrue(SUBSTITUTION.equals(Evasions.choose(dodger, c)), "crouch + incoming picks the Substitution");
        helper.assertTrue(CombatSystem.requestDodge(dodger, c), "it goes off");
        helper.assertTrue(Substitution.isArmed(dodger) && dodger.chakra() < chakra, "armed, and its chakra is paid");
        Vec3 before = dodger.position();
        helper.assertTrue(CombatSystem.onIncomingAttack(dodger, dodger.damageSources().mobAttack(attacker)), "the log takes the hit");
        helper.assertTrue(dodger.position().distanceTo(before) > 1.5, "you reappear elsewhere");
        helper.assertTrue(CombatStates.get(dodger).dodgeCounterTicks() == 16, "the counter window opens");
        helper.assertFalse(Evasions.mayUse(dodger, SUBSTITUTION, Evasions.get(SUBSTITUTION)), "the jutsu's cooldown holds it back");
        helper.runAfterDelay(5, () -> clearAround(helper));
    }

    /** Body Flicker as an evasion: crouch + dodge with nothing incoming flickers behind the target, paying its chakra. */
    @GameTest(template = "empty", batch = "noirm_evasion_flicker", timeoutTicks = 40)
    public static void bodyFlickerAsEvasion(GameTestHelper helper) {
        openFloor(helper, -2, -2, 5, 5, 3);
        SparringNinja enemy = ninja(helper, "basic", 1.5f, 0.5f);
        SparringNinja ninja = ninja(helper, "basic", 1.5f, 3.5f);
        ninja.teach(Noirm.id("universal/body_flicker"));
        ninja.setTarget(enemy);
        face(ninja, enemy);
        face(enemy, ninja);
        float chakra = ninja.chakra();
        EvasionContext c = Evasions.context(ninja, 0, 0, false).withFlags(false, true, false);
        helper.assertTrue(BODY_FLICKER.equals(Evasions.choose(ninja, c)), "crouch, nothing incoming: the Body Flicker, got " + Evasions.choose(ninja, c));
        Vec3 before = ninja.position();
        helper.assertTrue(CombatSystem.requestDodge(ninja, c), "it goes off");
        helper.assertTrue(ninja.position().distanceTo(before) > 2, "flickered away from " + before + " to " + ninja.position());
        helper.assertTrue(ninja.chakra() < chakra, "its chakra is paid");
        helper.runAfterDelay(5, () -> clearAround(helper));
    }

    /** NPCs evade through the same system: their pick is one of the evasions that match. */
    @GameTest(template = "empty")
    public static void npcEvasionUsesTheSystem(GameTestHelper helper) {
        SparringNinja ninja = ninja(helper, "basic", 1.5f, 1.5f);
        SparringNinja enemy = ninja(helper, "basic", 0.5f, 0.5f);
        EvasionContext side = new EvasionContext("side", 0, 1, false, enemy, false, null, null, 0, false, false);
        for (int i = 0; i < 20; i++) {
            ResourceLocation id = Evasions.npcChoose(ninja, side);
            helper.assertTrue(ROLL.equals(id) || CIRCLE_STEP.equals(id), "only matching evasions, got " + id);
        }
        helper.succeed();
    }

    // ------------------------------------------------------------ struggles

    /** A struggle locks both; a full meter wins it: the loser is knocked back and staggered. */
    @GameTest(template = "empty", batch = "noirm_struggle_win", timeoutTicks = 40)
    public static void struggleStartsAndResolves(GameTestHelper helper) {
        SparringNinja a = ninja(helper, "basic", 1.5f, 0.5f);
        SparringNinja b = ninja(helper, "basic", 1.5f, 2.0f);
        Struggle s = Struggle.start(a, b, Struggle.Kind.STRIKE, 1f, 1f, null);
        helper.assertTrue(s != null && Struggle.isStruggling(a) && Struggle.isStruggling(b), "both are locked");
        helper.assertTrue(CombatSystem.isStaggered(a) && CombatSystem.isStaggered(b), "neither can act");
        helper.assertFalse(CombatSystem.requestDodge(a, -1f, 0f), "no dodging out of it");
        helper.assertTrue(Struggle.start(a, b, Struggle.Kind.STRIKE, 1f, 1f, null) == null, "no second struggle");
        s.push(2f);
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(s.outcome() == Struggle.Outcome.A_WINS, "A wins, got " + s.outcome());
            helper.assertFalse(Struggle.isStruggling(a), "it's over");
            helper.assertFalse(CombatSystem.isStaggered(a), "the winner is free");
            helper.assertTrue(CombatSystem.isStaggered(b), "the loser is staggered");
            helper.assertFalse(Struggle.free(a), "a short rest before the next struggle");
        });
        helper.runAfterDelay(6, () -> {
            Struggle.clearAll();
            clearAround(helper);
        });
    }

    /** Equal NPCs pushing at each other until time runs out: a tie, both thrown back. */
    @GameTest(template = "empty", batch = "noirm_struggle_tie", timeoutTicks = 80)
    public static void struggleTieThrowsBothBack(GameTestHelper helper) {
        SparringNinja a = ninja(helper, "basic", 1.5f, 0.5f);
        SparringNinja b = ninja(helper, "basic", 1.5f, 2.0f);
        Struggle s = Struggle.start(a, b, Struggle.Kind.STRIKE, 1f, 1f, null);
        helper.assertTrue(s != null, "it starts");
        helper.runAfterDelay(Struggle.rules().ticks() + 3, () -> {
            helper.assertTrue(s.outcome() == Struggle.Outcome.TIE, "equal push: a tie, got " + s.outcome() + " at " + s.meter());
            helper.assertTrue(CombatSystem.isStaggered(a) && CombatSystem.isStaggered(b), "both are thrown back and staggered");
            Struggle.clearAll();
            clearAround(helper);
        });
    }

    /** Two heavies meeting at the same moment start a struggle (two jabs don't). */
    @GameTest(template = "empty", batch = "noirm_struggle_meet", timeoutTicks = 40)
    public static void heaviesMeetingStruggle(GameTestHelper helper) {
        SparringNinja a = ninja(helper, "basic", 1.5f, 0.5f);
        SparringNinja b = ninja(helper, "basic", 1.5f, 2.0f);
        face(a, b);
        face(b, a);
        helper.assertTrue(CombatSystem.requestAttack(a, AttackInput.HEAVY) && CombatSystem.requestAttack(b, AttackInput.HEAVY), "both swing");
        helper.succeedWhen(() -> {
            helper.assertTrue(Struggle.isStruggling(a), "the heavies meet in a struggle");
            helper.assertTrue(Struggle.of(a) == Struggle.of(b) && Struggle.of(a).kind() == Struggle.Kind.STRIKE, "one strike struggle");
            Struggle.clearAll();
            clearAround(helper);
        });
    }

    // ------------------------------------------------------------ tells

    /** Tells live in the move JSON; strong NPCs show them (stretching the wind-up), weak ones and players don't. */
    @GameTest(template = "empty", batch = "noirm_tell_timing", timeoutTicks = 40)
    public static void tellTimingFromData(GameTestHelper helper) {
        CombatMove slam = CombatData.move(Noirm.id("beast/slam"));
        helper.assertTrue(slam.tell().isPresent() && slam.tell().get().ticks() == 10
                && slam.tell().get().type() == CombatMove.Tell.Type.UNBLOCKABLE, "the beast's slam: a 10-tick unblockable tell");
        SparringNinja jonin = ninja(helper, "basic", 1.5f, 2.5f);
        strengthen(jonin, 60f);
        CombatMove.Tell crush = CombatTells.tellFor(jonin, CombatData.move(Noirm.id("mountain/mountain_crush")));
        helper.assertTrue(crush != null && crush.type() == CombatMove.Tell.Type.UNBLOCKABLE, "guard breakers tell red");
        SparringNinja weak = ninja(helper, "basic", 0.5f, 0.5f);
        CombatMove heavy = CombatData.move(Noirm.id("basic/heavy_kick"));
        helper.assertTrue(CombatTells.tellFor(weak, heavy) == null, "a weak ninja shows no tell");
        CombatSystem.requestAttack(weak, AttackInput.HEAVY); // alone: nobody's perception stretches it
        helper.assertTrue(CombatStates.get(weak).phaseLength() == heavy.timing().windup(), "weak: the move's own wind-up");
        SparringNinja strong = ninja(helper, "basic", 2.5f, 0.5f);
        strengthen(strong, 60f);
        CombatMove.Tell tell = CombatTells.tellFor(strong, heavy);
        helper.assertTrue(tell != null && tell.ticks() == CombatTells.DEFAULT_TICKS, "a strong one shows the default tell on a heavy");
        int ticks = CombatTells.ticks(strong, tell);
        helper.assertTrue(ticks >= CombatTells.MIN_TICKS && ticks <= CombatTells.MAX_TICKS, "a fair window: " + ticks);
        helper.assertTrue(CombatTells.tellFor(strong, CombatData.move(Noirm.id("basic/jab"))) == null, "no tell on a jab");
        CombatSystem.requestAttack(strong, AttackInput.HEAVY);
        helper.assertTrue(CombatStates.get(strong).phaseLength() >= ticks, "strong: stretched to the tell, " + CombatStates.get(strong).phaseLength());
        helper.runAfterDelay(30, () -> clearAround(helper));
    }

    /** A red tell's blow goes through guard: only a dodge works. */
    @GameTest(template = "empty", batch = "noirm_tell_unblockable", timeoutTicks = 60)
    public static void unblockableTellIgnoresGuard(GameTestHelper helper) {
        SparringNinja attacker = ninja(helper, "beast", 1.5f, 0.5f);
        SparringNinja target = ninja(helper, "basic", 1.5f, 2.2f);
        strengthen(attacker, 60f);
        target.setInvulnerable(false);
        face(attacker, target);
        face(target, attacker);
        CombatSystem.setGuard(target, true);
        float health = target.getHealth();
        helper.assertTrue(CombatSystem.requestAttack(attacker, AttackInput.HEAVY), "the slam starts");
        helper.assertTrue(CombatStates.get(attacker).isUnblockable(), "a red tell");
        helper.succeedWhen(() -> {
            helper.assertTrue(target.getHealth() < health, "the guarded slam still lands");
            clearAround(helper);
        });
    }

    // ------------------------------------------------------------ pattern memory

    /** Repeating a string raises a ninja's read of it (faster for stronger ninjas); it fades over time. */
    @GameTest(template = "empty", batch = "noirm_pattern_memory", timeoutTicks = 100)
    public static void patternMemoryRisesAndDecays(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        player.moveTo(helper.absoluteVec(new Vec3(1.5, 1, 1.5)));
        SparringNinja genin = ninja(helper, "basic", 0.5f, 0.5f);
        SparringNinja jonin = ninja(helper, "basic", 2.5f, 0.5f);
        strengthen(jonin, 60f);
        genin.setTarget(player);
        jonin.setTarget(player);
        ResourceLocation jab = Noirm.id("basic/jab"), hook = Noirm.id("basic/hook");
        String key = PatternMemory.stringKey(jab, hook);
        helper.assertTrue(PatternMemory.adaptRate(jonin) > PatternMemory.adaptRate(genin), "a jonin adapts faster than a genin");
        for (int i = 0; i < 3; i++) {
            PatternMemory.onAttack(player, hook, jab);
        }
        float g = PatternMemory.score(genin, player, key), j = PatternMemory.score(jonin, player, key);
        helper.assertTrue(g > 0 && j > g, "both noticed, the jonin more: " + g + " vs " + j);
        helper.assertTrue(PatternMemory.hasRead(jonin, player, key), "the jonin has read it");
        helper.assertFalse(PatternMemory.hasRead(genin, player, key), "the genin hasn't yet");
        helper.assertTrue(PatternMemory.score(jonin, player, PatternMemory.openerKey(jab)) == 0f, "a different pattern is untouched");
        helper.runAfterDelay(60, () -> {
            float later = PatternMemory.score(jonin, player, key);
            helper.assertTrue(later < j * 0.85f && later > 0, "it fades: " + j + " -> " + later);
            PatternMemory.forget(genin);
            PatternMemory.forget(jonin);
            clearAround(helper);
        });
    }

    // ------------------------------------------------------------ helpers

    private static ResourceLocation pick(SparringNinja ninja, String direction, float forward, float strafe, boolean backHeld,
                                         SparringNinja lock, boolean airborne, Vec3 wall) {
        return Evasions.choose(ninja, new EvasionContext(direction, forward, strafe, backHeld, lock, airborne, wall, null, 0, false, false));
    }

    private static SparringNinja ninja(GameTestHelper helper, String style, float x, float z) {
        floor(helper);
        SparringNinja ninja = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), x, 1f, z);
        ninja.setCombatStyle(Noirm.id(style));
        ninja.joinClan(TestClans.PLAIN);
        return ninja;
    }

    /** All fighting stats to {@code value} (60: an A-class ninja). */
    private static void strengthen(SparringNinja ninja, float value) {
        for (TrainingSystem.Stat stat : new TrainingSystem.Stat[]{TrainingSystem.Stat.TAIJUTSU, TrainingSystem.Stat.SPEED,
                TrainingSystem.Stat.VITALITY, TrainingSystem.Stat.DURABILITY, TrainingSystem.Stat.RESERVES}) {
            ninja.setStat(stat, value);
        }
    }
}
