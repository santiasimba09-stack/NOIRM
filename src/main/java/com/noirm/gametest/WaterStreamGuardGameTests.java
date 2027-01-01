package com.noirm.gametest;

import static com.noirm.gametest.TestKit.*;
import static com.noirm.gametest.WaterStreamKit.*;

import com.noirm.Noirm;
import com.noirm.combat.CombatState;
import com.noirm.combat.CombatStates;
import com.noirm.combat.AttackInput;
import com.noirm.combat.CombatSystem;
import com.noirm.combat.WaterStreamProjectiles;
import com.noirm.combat.WaterStreamStyle;
import com.noirm.entity.SparringNinja;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Water Stream's guard and laid palm against what would cheapen them: a guard tapped for its parry window, the glance's
 * Flow farmed by a crowd, the Stone held behind your own attacks or against a golem's arm, and fight state handed to
 * every mob that swings at anyone. The rest of the defence is in {@link WaterStreamDefenseGameTests}.
 */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WaterStreamGuardGameTests {
    private WaterStreamGuardGameTests() {}

    /**
     * What a mob holds doesn't make its swing heavy for the Stone, but its own arm does: an iron golem's blow goes
     * through the laid palm (and leaves it laid), a zombie's swing with an iron sword still slides off.
     */
    @GameTest(template = "empty", batch = "noirm_ws_stone_heavy_arm", timeoutTicks = 40)
    public static void aHeavyArmGoesThroughTheStoneASwordDoesNot(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        net.minecraft.world.entity.monster.Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 0.9f, 1f, 1.6f);
        net.minecraft.world.entity.animal.IronGolem golem = helper.spawnWithNoFreeWill(EntityType.IRON_GOLEM, 2.3f, 1f, 2.0f);
        zombie.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
        ws.setInvulnerable(false);
        CombatState state = CombatStates.get(ws);
        state.setFlowPosition(WaterStreamStyle.STILL);
        // a held item's attack damage only counts once the zombie has ticked with it
        helper.runAfterDelay(3, () -> {
            face(golem, ws);
            face(ws, golem);
            WaterStreamStyle.onMoveStart(ws, state, WaterStreamStyle.STONE);
            float health = ws.getHealth();
            helper.assertTrue(ws.hurt(ws.damageSources().mobAttack(golem), 3f), "the golem's arm goes through the laid palm");
            helper.assertTrue(ws.getHealth() < health, "and lands");
            helper.assertTrue(WaterStreamStyle.stoneLaid(ws, state), "the Stone is still laid for a jab");
            ws.invulnerableTime = 0;
            face(zombie, ws);
            face(ws, zombie);
            helper.assertTrue(zombie.getAttributeValue(Attributes.ATTACK_DAMAGE) > 5, "the zombie holds its sword");
            float before = ws.getHealth();
            helper.assertFalse(ws.hurt(ws.damageSources().mobAttack(zombie), 3f), "the sword zombie's swing slides off");
            helper.assertTrue(ws.getHealth() == before, "no damage");
            near(helper, WaterStreamStyle.FLOW_SLIP, WaterStreamStyle.flow(state), "the slip's Flow, and only the slip's");
            zombie.discard();
            golem.discard();
            ws.discard();
            clearAround(helper);
        });
    }

    /**
     * A mob hitting a fighter whose style can't slip the blow, or a Water Stream fighter with no Stone laid, gets no
     * combat state of its own from it (a world of zombies fighting villagers stays free of fight bookkeeping).
     */
    @GameTest(template = "empty", batch = "noirm_ws_bystander", timeoutTicks = 20)
    public static void aMobHittingAnyoneElseGetsNoFightState(GameTestHelper helper) {
        SparringNinja basic = steady(ninja(helper, "basic", 0.5f, 0.5f));
        SparringNinja ws = steady(ninja(helper, "water_stream", 2.5f, 0.5f));
        net.minecraft.world.entity.monster.Zombie first = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 0.5f, 1f, 1.9f);
        net.minecraft.world.entity.monster.Zombie second = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 2.5f, 1f, 1.9f);
        basic.setInvulnerable(false);
        ws.setInvulnerable(false);
        face(basic, first);
        face(first, basic);
        face(ws, second);
        face(second, ws);
        CombatStates.get(basic);
        CombatStates.get(ws);
        helper.assertTrue(basic.hurt(basic.damageSources().mobAttack(first), 2f), "the zombie's swing lands on the basic fighter");
        helper.assertTrue(CombatStates.getIfPresent(first) == null, "and the zombie gets no fight state for it");
        helper.assertTrue(ws.hurt(ws.damageSources().mobAttack(second), 2f), "a swing at Water Stream with no Stone laid lands");
        helper.assertTrue(CombatStates.getIfPresent(second) == null, "and gets no fight state either");
        first.discard();
        second.discard();
        basic.discard();
        ws.discard();
        clearAround(helper);
    }

    /**
     * The glance's Flow comes once a beat ({@link WaterStreamStyle#SHOT_FLOW_TICKS}), not once a blow: two swings at
     * a held guard in the same beat pay once, the next beat pays again. Every one is still turned.
     */
    @GameTest(template = "empty", batch = "noirm_ws_glance_beat", timeoutTicks = 80)
    public static void theGlancePaysOnceABeat(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        net.minecraft.world.entity.monster.Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1.5f, 1f, 1.9f);
        ws.setInvulnerable(false);
        face(ws, zombie);
        face(zombie, ws);
        CombatState state = CombatStates.get(ws);
        state.setFlowPosition(WaterStreamStyle.STILL);
        CombatSystem.setGuard(ws, true);
        float[] after = new float[1];
        int at = 20;
        helper.runAfterDelay(at, () -> {
            helper.assertTrue(CombatSystem.classify(ws, state, zombie) == CombatSystem.Outcome.GUARDED, "a held guard, past the parry");
            float before = WaterStreamStyle.flow(state);
            float first = CombatSystem.onIncomingDamage(ws, ws.damageSources().mobAttack(zombie), 4f);
            near(helper, before + WaterStreamStyle.FLOW_GLANCE, WaterStreamStyle.flow(state), "the first glance pays");
            float second = CombatSystem.onIncomingDamage(ws, ws.damageSources().mobAttack(zombie), 4f);
            near(helper, before + WaterStreamStyle.FLOW_GLANCE, WaterStreamStyle.flow(state), "the second, in the same beat, doesn't");
            near(helper, first, second, "but it is turned just the same");
            after[0] = WaterStreamStyle.flow(state);
        });
        helper.runAfterDelay(at + WaterStreamStyle.SHOT_FLOW_TICKS + 1, () -> {
            float before = WaterStreamStyle.flow(state);
            CombatSystem.onIncomingDamage(ws, ws.damageSources().mobAttack(zombie), 4f);
            helper.assertTrue(WaterStreamStyle.flow(state) > before + WaterStreamStyle.FLOW_GLANCE * 0.5f,
                    "the next beat pays again: " + before + " -> " + WaterStreamStyle.flow(state));
            CombatSystem.setGuard(ws, false);
            zombie.discard();
            ws.discard();
            clearAround(helper);
        });
    }

    /**
     * The tap lock: a guard raised again straight after one that met no blow has no parry window, only a guard, however
     * long that guard was up (a 13-tick rhythm is no way round it); a guard that blocked a blow can be dropped and raised
     * at once and parries; and so does a guard raised after a real pause.
     */
    @GameTest(template = "empty", batch = "noirm_ws_tap_lock", timeoutTicks = 60)
    public static void aTappedGuardDoesNotParry(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        net.minecraft.world.entity.monster.Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1.5f, 1f, 1.9f);
        face(ws, zombie);
        face(zombie, ws);
        CombatState state = CombatStates.get(ws);
        state.setFlowPosition(WaterStreamStyle.STILL);
        CombatSystem.setGuard(ws, true);
        helper.assertFalse(WaterStreamStyle.tapLocked(ws, state), "a first guard is never locked");
        helper.assertTrue(CombatSystem.classify(ws, state, zombie) == CombatSystem.Outcome.PARRIED, "and parries as it rises");
        helper.runAfterDelay(13, () -> CombatSystem.setGuard(ws, false)); // up 13 ticks, met nothing
        helper.runAfterDelay(14, () -> {
            CombatSystem.setGuard(ws, true); // one tick down, then back up
            helper.assertTrue(WaterStreamStyle.tapLocked(ws, state), "raised a tick after a guard that met nothing: locked");
            helper.assertTrue(CombatSystem.classify(ws, state, zombie) == CombatSystem.Outcome.GUARDED, "no parry window, only a guard");
        });
        helper.runAfterDelay(15, () -> {
            float kept = CombatSystem.onIncomingDamage(ws, ws.damageSources().mobAttack(zombie), 2f);
            helper.assertTrue(kept > 0f, "the blow is blocked, not parried: " + kept);
        });
        helper.runAfterDelay(16, () -> CombatSystem.setGuard(ws, false)); // this guard met a blow
        helper.runAfterDelay(17, () -> {
            CombatSystem.setGuard(ws, true);
            helper.assertFalse(WaterStreamStyle.tapLocked(ws, state), "a guard that blocked a blow can be raised again at once");
            helper.assertTrue(CombatSystem.classify(ws, state, zombie) == CombatSystem.Outcome.PARRIED, "and it parries");
        });
        helper.runAfterDelay(18, () -> CombatSystem.setGuard(ws, false));
        helper.runAfterDelay(18 + WaterStreamStyle.TAP_LOCK_TICKS + 2, () -> {
            CombatSystem.setGuard(ws, true); // a real pause first
            helper.assertFalse(WaterStreamStyle.tapLocked(ws, state), "a guard raised after a pause isn't locked");
            helper.assertTrue(CombatSystem.classify(ws, state, zombie) == CombatSystem.Outcome.PARRIED, "it parries again");
            CombatSystem.setGuard(ws, false);
            zombie.discard();
            ws.discard();
            clearAround(helper);
        });
    }

    /**
     * The Stone is laid for the blow it was laid against: another move, a guard raised or its {@value
     * WaterStreamStyle#STONE_TICKS} ticks running out all lift it (a guard lowered again doesn't put it back).
     */
    @GameTest(template = "empty", batch = "noirm_ws_stone_lift", timeoutTicks = 40)
    public static void theStoneLiftsForAMoveAGuardOrTime(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        CombatState state = CombatStates.get(ws);
        state.setFlowPosition(WaterStreamStyle.STILL);
        WaterStreamStyle.onMoveStart(ws, state, WaterStreamStyle.STONE);
        helper.assertTrue(WaterStreamStyle.stoneLaid(ws, state), "laid");
        WaterStreamStyle.onMoveStart(ws, state, WaterStreamStyle.RIPPLE_PALM);
        helper.assertFalse(WaterStreamStyle.stoneLaid(ws, state), "a palm thrown lifts it");
        WaterStreamStyle.onMoveStart(ws, state, WaterStreamStyle.STONE);
        helper.assertTrue(WaterStreamStyle.stoneLaid(ws, state), "laid again");
        CombatSystem.setGuard(ws, true);
        helper.assertFalse(WaterStreamStyle.stoneLaid(ws, state), "a guard raised lifts it");
        helper.runAfterDelay(2, () -> {
            CombatSystem.setGuard(ws, false);
            helper.assertFalse(WaterStreamStyle.stoneLaid(ws, state), "and lowering the guard doesn't put it back");
            WaterStreamStyle.onMoveStart(ws, state, WaterStreamStyle.STONE);
            helper.assertTrue(WaterStreamStyle.stoneLaid(ws, state), "laid once more");
        });
        helper.runAfterDelay(2 + WaterStreamStyle.STONE_TICKS + 1, () -> {
            helper.assertFalse(WaterStreamStyle.stoneLaid(ws, state), "and it lasts no longer than its pose");
            ws.discard();
            clearAround(helper);
        });
    }

    /**
     * Laid through the real press (Still Water's third slot), the Stone is no hit of the string: the string count stays
     * where it was, so laying it again and again never builds a string toward the finisher.
     */
    @GameTest(template = "empty", batch = "noirm_ws_stone_string", timeoutTicks = 20)
    public static void theStoneIsNoHitOfTheString(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        CombatState state = CombatStates.get(ws);
        state.setFlowPosition(WaterStreamStyle.STILL);
        helper.assertTrue(state.flowString() == 0, "no string yet");
        helper.assertTrue(CombatSystem.requestAttack(ws, com.noirm.combat.AttackInput.THIRD), "the third press");
        helper.assertTrue(WaterStreamStyle.STONE.equals(state.moveId()), "lays the Stone");
        helper.assertTrue(WaterStreamStyle.stoneLaid(ws, state), "laid through the real press");
        helper.assertTrue(state.flowString() == 0, "and the string count is where it was: " + state.flowString());
        ws.discard();
        clearAround(helper);
    }

    /**
     * The tap lock is for a flutter, not for fighting: a guard dropped for a dodge or for a blow that reaches someone can
     * come straight back up with its parry window (the dodge and the landed blow clear the drop), and a guard pressed
     * again while it is up keeps the window it had (an NPC re-reading a wind-up gets no fresh one).
     */
    @GameTest(template = "empty", batch = "noirm_ws_tap_honest", timeoutTicks = 80)
    public static void aDodgeOrABlowBetweenGuardsIsNoTap(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        net.minecraft.world.entity.monster.Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1.5f, 1f, 1.9f);
        face(ws, zombie);
        face(zombie, ws);
        CombatState state = CombatStates.get(ws);
        state.setFlowPosition(WaterStreamStyle.STILL);
        CombatSystem.setGuard(ws, true);
        helper.runAfterDelay(20, () -> {
            CombatSystem.setGuard(ws, true); // pressed again while up: the same guard
            helper.assertTrue(CombatSystem.classify(ws, state, zombie) == CombatSystem.Outcome.GUARDED,
                    "a guard pressed again while up keeps its old window: " + (helper.getTick() - state.guardStartTick()));
        });
        helper.runAfterDelay(22, () -> {
            CombatSystem.setGuard(ws, false); // met nothing
            helper.assertTrue(CombatSystem.requestDodge(ws, -1f, 0f), "it sways back");
            helper.assertTrue(state.guardDownTick() < 0, "a dodge is no flutter: the drop is forgotten");
        });
        helper.runAfterDelay(22 + CombatSystem.DODGE_TICKS + 2, () -> {
            CombatSystem.setGuard(ws, true); // back up straight after the sway, well inside the lock's reach
            helper.assertTrue(state.isGuarding(), "the guard is up after the sway");
            helper.assertFalse(WaterStreamStyle.tapLocked(ws, state), "guard, sway, guard: not locked");
            CombatSystem.setGuard(ws, false);
            // the sway carried it back out of reach: step in again (a teleport, not a move) and face the zombie
            net.minecraft.world.phys.Vec3 home = helper.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 1.0, 0.9));
            ws.teleportTo(home.x, home.y, home.z);
            face(ws, zombie);
            helper.assertTrue(CombatSystem.requestAttack(ws, AttackInput.LIGHT), "a palm thrown at the zombie");
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(helper.getTick() > 22 + CombatSystem.DODGE_TICKS + 3, "the palm has been thrown");
            helper.assertTrue(state.phase() == com.noirm.combat.CombatPhase.RECOVERY || state.phase() == com.noirm.combat.CombatPhase.IDLE,
                    "the palm is done: " + state.phase());
            helper.assertTrue(state.guardDownTick() < 0, "the palm reached the zombie: a blow is no flutter either");
            CombatSystem.setGuard(ws, true); // up in the palm's recovery, a few ticks after the guard came down
            helper.assertTrue(state.isGuarding(), "the guard comes back up after the palm");
            helper.assertFalse(WaterStreamStyle.tapLocked(ws, state), "guard, palm, guard: not locked");
            CombatSystem.setGuard(ws, false);
            zombie.discard();
            ws.discard();
            clearStrays(helper);
        });
    }

    /**
     * A move thrown at air between two guards is still a flutter: only a blow that reaches someone clears the drop, so a
     * free move (a whiffed palm, the Stone) can't buy a fresh parry window every few ticks.
     */
    @GameTest(template = "empty", batch = "noirm_ws_tap_whiff", timeoutTicks = 40)
    public static void aPalmAtAirBetweenGuardsKeepsTheLock(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        CombatState state = CombatStates.get(ws);
        CombatSystem.setGuard(ws, true);
        helper.runAfterDelay(13, () -> {
            CombatSystem.setGuard(ws, false); // met nothing
            helper.assertTrue(CombatSystem.requestAttack(ws, AttackInput.LIGHT), "a palm thrown at nobody");
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(helper.getTick() > 14 && (state.phase() == com.noirm.combat.CombatPhase.RECOVERY
                    || state.phase() == com.noirm.combat.CombatPhase.IDLE), "the palm is done: " + state.phase());
            helper.assertTrue(helper.getTick() <= 13 + WaterStreamStyle.TAP_LOCK_TICKS, "still inside the lock's reach");
            helper.assertTrue(state.guardDownTick() >= 0, "a palm at air forgets nothing");
            CombatSystem.setGuard(ws, true);
            helper.assertTrue(state.isGuarding(), "the guard is up again");
            helper.assertTrue(WaterStreamStyle.tapLocked(ws, state), "guard, whiff, guard: still a flutter, locked");
            CombatSystem.setGuard(ws, false);
            ws.discard();
            clearStrays(helper);
        });
    }

    /** A fluttered guard only glances an arrow aside: the tap lock holds for shots too, and pays no Flow. */
    @GameTest(template = "empty", batch = "noirm_ws_tap_arrow", timeoutTicks = 40)
    public static void aTappedGuardDoesNotTurnAnArrowBack(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        CombatState state = CombatStates.get(ws);
        Arrow arrow = new Arrow(EntityType.ARROW, helper.getLevel());
        net.minecraft.world.phys.Vec3 at = helper.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 1.5, 2.0));
        arrow.moveTo(at.x, at.y, at.z, 0f, 0f);
        CombatSystem.holdTurn(ws, 0f); // facing south (+z), at the arrow
        CombatSystem.setGuard(ws, true);
        helper.assertTrue(WaterStreamProjectiles.turnsBack(ws, arrow), "a first guard turns it back");
        helper.runAfterDelay(13, () -> CombatSystem.setGuard(ws, false)); // met nothing
        helper.runAfterDelay(14, () -> {
            CombatSystem.setGuard(ws, true);
            helper.assertTrue(WaterStreamStyle.tapLocked(ws, state), "fluttered: locked");
            helper.assertFalse(WaterStreamProjectiles.turnsBack(ws, arrow), "a locked guard doesn't send it back");
            helper.assertTrue(WaterStreamProjectiles.glancesOff(ws, arrow), "it only glances off");
            float flow = WaterStreamStyle.flow(state);
            WaterStreamProjectiles.glance(ws, arrow);
            helper.assertTrue(WaterStreamStyle.flow(state) == flow, "a glance pays no Flow: " + flow + " then " + WaterStreamStyle.flow(state));
            CombatSystem.setGuard(ws, false);
            CombatSystem.setGuard(ws, true);
            helper.assertTrue(state.lastGuardMet(), "but the guard met it: the next guard is no flutter");
            helper.assertFalse(WaterStreamStyle.tapLocked(ws, state), "so it isn't locked");
            CombatSystem.setGuard(ws, false);
            arrow.discard();
            ws.discard();
            clearAround(helper);
        });
    }
    /**
     * A Water Stream NPC raises its guard for the blow, not the wind-up: against a slow heavy (a beast's slam, an
     * 18-tick wind-up, far longer than the parry window) it waits and goes up half a window before the hit, so the blow
     * meets a parry, not a plain block.
     */
    @GameTest(template = "empty", batch = "noirm_ws_npc_timed_guard", timeoutTicks = 40)
    public static void aWaterStreamNinjaRaisesItsGuardForTheBlow(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        SparringNinja foe = steady(ninja(helper, "beast", 1.5f, 2.0f));
        face(ws, foe);
        face(foe, ws);
        CombatState state = CombatStates.get(ws);
        CombatState theirs = CombatStates.get(foe);
        com.noirm.entity.NinjaFightGoal goal = new com.noirm.entity.NinjaFightGoal(ws);
        boolean[] met = new boolean[1];
        float[] before = new float[1];
        helper.runAfterDelay(2, () -> {
            before[0] = WaterStreamStyle.flow(state);
            helper.assertTrue(CombatSystem.requestAttack(foe, AttackInput.HEAVY), "the slam is wound up");
            helper.assertTrue(theirs.phaseLength() >= 2 * CombatSystem.parryWindow(ws), "a wind-up far longer than the window: "
                    + theirs.phaseLength());
            helper.assertTrue(goal.answerWindup(foe, false) == com.noirm.entity.NinjaFightGoal.CounterPlan.LATER, "it waits for the blow");
            helper.assertFalse(state.isGuarding(), "no guard yet");
        });
        for (int at = 3; at <= 24; at++) {
            helper.runAfterDelay(at, () -> {
                goal.tickGuardPlan();
                if (!met[0] && theirs.phase() == com.noirm.combat.CombatPhase.WINDUP && theirs.phaseLength() - theirs.phaseTime() <= 1f) {
                    met[0] = true; // the last tick of the wind-up: the blow lands next
                    helper.assertTrue(state.isGuarding(), "the guard is up for the blow");
                    helper.assertTrue(CombatSystem.classify(ws, state, foe) == CombatSystem.Outcome.PARRIED,
                            "and its window meets it: " + (helper.getTick() - state.guardStartTick()) + " ticks up");
                }
            });
        }
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(met[0], "the slam came");
            // and the real blow was turned: a Redirect pays its Flow (a plain block would pay none)
            helper.assertTrue(WaterStreamStyle.flow(state) >= before[0] + WaterStreamStyle.FLOW_REDIRECT,
                    "the slam was Redirected: Flow " + before[0] + " then " + WaterStreamStyle.flow(state));
            CombatSystem.setGuard(ws, false);
            foe.discard();
            ws.discard();
            clearAround(helper);
        });
    }

    /**
     * A Water Stream NPC whose guard is up and has met a blow, facing a second blow its window no longer reaches, drops
     * it and raises it again for that blow (down and up after a blow met is no flutter), and the second blow is
     * Redirected too; were it never met, the guard would stay up as a plain block.
     */
    @GameTest(template = "empty", batch = "noirm_ws_npc_reraise", timeoutTicks = 80)
    public static void aMetGuardIsRaisedAgainForTheNextBlow(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        SparringNinja foe = steady(ninja(helper, "beast", 1.5f, 2.0f));
        face(ws, foe);
        face(foe, ws);
        CombatState state = CombatStates.get(ws);
        CombatState theirs = CombatStates.get(foe);
        com.noirm.entity.NinjaFightGoal goal = new com.noirm.entity.NinjaFightGoal(ws);
        CombatSystem.setGuard(ws, true);
        helper.runAfterDelay(10, () -> helper.assertTrue(CombatSystem.requestAttack(foe, AttackInput.LIGHT), "a claw thrown at the guard"));
        float[] before = new float[1];
        helper.runAfterDelay(40, () -> {
            helper.assertTrue(state.isGuarding() && state.guardMet(), "the guard is still up and met the claw: " + state.isGuarding() + " " + state.guardMet() + " " + ws.position().subtract(foe.position()) + " " + theirs.phase() + " hp " + ws.getHealth());
            helper.assertTrue(theirs.phase() == com.noirm.combat.CombatPhase.IDLE, "the claw is done: " + theirs.phase());
            before[0] = WaterStreamStyle.flow(state);
            helper.assertTrue(CombatSystem.requestAttack(foe, AttackInput.HEAVY), "now the slam");
            com.noirm.entity.NinjaFightGoal.CounterPlan plan = goal.answerWindup(foe, false);
            helper.assertTrue(plan == com.noirm.entity.NinjaFightGoal.CounterPlan.LATER, "dropped, to be raised for the slam: " + plan);
            helper.assertFalse(state.isGuarding(), "the old guard is down");
        });
        for (int at = 41; at <= 62; at++) {
            helper.runAfterDelay(at, goal::tickGuardPlan);
        }
        helper.runAfterDelay(68, () -> {
            helper.assertTrue(WaterStreamStyle.flow(state) >= before[0] + WaterStreamStyle.FLOW_REDIRECT,
                    "the slam was Redirected by the guard raised again: Flow " + before[0] + " then " + WaterStreamStyle.flow(state));
            CombatSystem.setGuard(ws, false);
            foe.discard();
            ws.discard();
            clearAround(helper);
        });
    }

    /**
     * A Water Stream NPC whose guard would come up tap locked sways instead, and one whose guard is already up but met
     * nothing keeps it as a plain block (dropping it would be the flutter itself).
     */
    @GameTest(template = "empty", batch = "noirm_ws_npc_locked_sway", timeoutTicks = 40)
    public static void aLockedWaterStreamNinjaSwaysInstead(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        SparringNinja foe = steady(ninja(helper, "beast", 1.5f, 2.0f));
        face(ws, foe);
        face(foe, ws);
        CombatState theirs = CombatStates.get(foe);
        com.noirm.entity.NinjaFightGoal goal = new com.noirm.entity.NinjaFightGoal(ws);
        CombatSystem.setGuard(ws, true);
        helper.runAfterDelay(10, () -> {
            helper.assertTrue(CombatSystem.requestAttack(foe, AttackInput.LIGHT), "a claw wound up");
            helper.assertTrue(goal.answerWindup(foe, false) == com.noirm.entity.NinjaFightGoal.CounterPlan.HOLD,
                    "a guard up that met nothing is kept: a block, not a flutter");
            CombatSystem.setGuard(ws, false); // met nothing
        });
        helper.runAfterDelay(12, () -> {
            helper.assertTrue(theirs.phase() == com.noirm.combat.CombatPhase.WINDUP, "the claw is still coming");
            helper.assertTrue(goal.answerWindup(foe, false) == com.noirm.entity.NinjaFightGoal.CounterPlan.SWAY,
                    "a guard raised now would be locked: it sways instead");
            foe.discard();
            ws.discard();
            clearAround(helper);
        });
    }
    /**
     * The locked guard's tell (a dull knock, a grey puff) shows only for a blow inside the window the guard would have
     * had: not for an honest guard, and not once that window has passed (the blow is then a plain late guard).
     */
    @GameTest(template = "empty", batch = "noirm_ws_lock_tell", timeoutTicks = 80)
    public static void theLockTellShowsOnlyInTheLostWindow(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        net.minecraft.world.entity.monster.Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1.5f, 1f, 1.9f);
        face(ws, zombie);
        CombatState state = CombatStates.get(ws);
        CombatSystem.setGuard(ws, true);
        helper.assertFalse(WaterStreamStyle.showsLockTell(ws, state, zombie), "an honest guard gives no tell");
        helper.runAfterDelay(13, () -> CombatSystem.setGuard(ws, false)); // met nothing
        helper.runAfterDelay(14, () -> {
            CombatSystem.setGuard(ws, true);
            helper.assertTrue(WaterStreamStyle.tapLocked(ws, state), "fluttered: locked");
            helper.assertTrue(WaterStreamStyle.showsLockTell(ws, state, zombie), "a blow in the lost window: the tell");
        });
        helper.runAfterDelay(14 + CombatSystem.parryWindow(ws) + 6, () -> {
            helper.assertFalse(WaterStreamStyle.showsLockTell(ws, state, zombie), "past the window: no tell");
            CombatSystem.setGuard(ws, false);
        });
        helper.runAfterDelay(14 + CombatSystem.parryWindow(ws) + 6 + WaterStreamStyle.TAP_LOCK_TICKS + 2, () -> {
            CombatSystem.setGuard(ws, true); // a calm while later: an honest guard again
            helper.assertFalse(WaterStreamStyle.tapLocked(ws, state), "not locked after a calm beat");
            helper.assertFalse(WaterStreamStyle.showsLockTell(ws, state, zombie), "and no tell");
            CombatSystem.setGuard(ws, false);
            zombie.discard();
            ws.discard();
            clearAround(helper);
        });
    }
    /**
     * A raised guard that is tap locked can never parry, so the NPC sways out of a blow rather than holding it: the
     * claw finds no guard, only air (a real evasion, through the goal's own timed sway).
     */
    @GameTest(template = "empty", batch = "noirm_ws_npc_locked_up_sway", timeoutTicks = 60)
    public static void aRaisedLockedGuardSwaysOutOfTheBlow(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        ws.setInvulnerable(false); // so a claw that found it would show
        SparringNinja foe = steady(ninja(helper, "beast", 1.5f, 2.0f));
        face(ws, foe);
        face(foe, ws);
        CombatState state = CombatStates.get(ws);
        com.noirm.entity.NinjaFightGoal goal = new com.noirm.entity.NinjaFightGoal(ws);
        CombatSystem.setGuard(ws, true);
        helper.runAfterDelay(13, () -> CombatSystem.setGuard(ws, false)); // met nothing
        boolean[] swayed = new boolean[1];
        float[] whole = new float[1]; // its health as the claw winds up (its most can grow mid-fight, so that is no measure)
        helper.runAfterDelay(14, () -> {
            CombatSystem.setGuard(ws, true);
            whole[0] = ws.getHealth();
            helper.assertTrue(WaterStreamStyle.tapLocked(ws, state), "fluttered: the raised guard is locked");
            helper.assertTrue(CombatSystem.requestAttack(foe, AttackInput.LIGHT), "a claw wound up");
            // (read: the sway goes off on its earliest lead, no random spread, so the claw meets its i-frames)
            helper.assertTrue(goal.answerWindup(foe, true) == com.noirm.entity.NinjaFightGoal.CounterPlan.SWAY,
                    "a locked guard can't parry: it sways");
        });
        float[] after = new float[1]; // and once the claw is over: the sway carries it off the arena's floor, where rock or a hole may hurt it later
        StringBuilder log = new StringBuilder();
        for (int at = 15; at <= 34; at++) {
            int t = at;
            helper.runAfterDelay(at, () -> {
                goal.tickGuardPlan();
                after[0] = ws.getHealth();
                swayed[0] |= state.phase() == com.noirm.combat.CombatPhase.DODGE;
                log.append(" ").append(t).append(":").append(state.phase()).append("/").append(CombatStates.get(foe).phase()).append("/").append(Math.round(ws.getHealth() * 10) / 10f).append("/").append(Math.round(ws.distanceTo(foe) * 10) / 10f);
            });
        }
        helper.runAfterDelay(40, () -> {
            helper.assertTrue(swayed[0], "it swayed out of the way of the claw");
            helper.assertTrue(CombatStates.get(foe).phase() != com.noirm.combat.CombatPhase.ACTIVE, "the claw is over");
            helper.assertTrue(after[0] > whole[0] - 1f, "and the claw (3 damage) missed it, from " + whole[0] + " of " + ws.getMaxHealth() + ":" + log);
            helper.assertFalse(state.guardMet(), "and no locked guard took it");
            CombatSystem.setGuard(ws, false);
            foe.discard();
            ws.discard();
            clearAround(helper);
        });
    }

    /**
     * The timed guard counts the wind-up in real ticks: against a slowed attacker (its moves at 0.6 speed, an 18-unit
     * wind-up that lasts 30 ticks) the guard still goes up half a window before the slam lands, and it is Redirected.
     */
    @GameTest(template = "empty", batch = "noirm_ws_npc_slowed_foe", timeoutTicks = 80)
    public static void theTimedGuardMeetsASlowedBlow(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        SparringNinja foe = steady(ninja(helper, "beast", 1.5f, 2.0f));
        face(ws, foe);
        face(foe, ws);
        CombatState state = CombatStates.get(ws);
        CombatState theirs = CombatStates.get(foe);
        com.noirm.entity.NinjaFightGoal goal = new com.noirm.entity.NinjaFightGoal(ws);
        float[] before = new float[1];
        helper.runAfterDelay(2, () -> {
            theirs.setTimeScale(0.6f, 200);
            before[0] = WaterStreamStyle.flow(state);
            helper.assertTrue(CombatSystem.requestAttack(foe, AttackInput.HEAVY), "the slam is wound up, slowed");
            helper.assertTrue(CombatSystem.phaseTicksLeft(foe, theirs) > theirs.phaseLength() + 5f,
                    "a slowed wind-up lasts longer in ticks: " + CombatSystem.phaseTicksLeft(foe, theirs));
            helper.assertTrue(goal.answerWindup(foe, false) == com.noirm.entity.NinjaFightGoal.CounterPlan.LATER, "it waits for the blow");
        });
        for (int at = 3; at <= 50; at++) {
            helper.runAfterDelay(at, goal::tickGuardPlan);
        }
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(WaterStreamStyle.flow(state) >= before[0] + WaterStreamStyle.FLOW_REDIRECT,
                    "the slowed slam was Redirected: Flow " + before[0] + " then " + WaterStreamStyle.flow(state));
            CombatSystem.setGuard(ws, false);
            foe.discard();
            ws.discard();
            clearAround(helper);
        });
    }
    /**
     * A planned guard that falls due while the NPC is caught in a move of its own can't go up: it sways instead. And a
     * plan dropped with the fight (the goal stopped) never fires later.
     */
    @GameTest(template = "empty", batch = "noirm_ws_npc_plan_edges", timeoutTicks = 60)
    public static void aPlanCaughtInAMoveSwaysAndAStoppedOneNeverFires(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        SparringNinja foe = steady(ninja(helper, "beast", 1.5f, 2.0f));
        SparringNinja calm = steady(ninja(helper, "water_stream", 4.5f, 0.5f));
        face(ws, foe);
        face(foe, ws);
        CombatState state = CombatStates.get(ws);
        CombatState calmState = CombatStates.get(calm);
        com.noirm.entity.NinjaFightGoal goal = new com.noirm.entity.NinjaFightGoal(ws);
        com.noirm.entity.NinjaFightGoal stopped = new com.noirm.entity.NinjaFightGoal(calm);
        boolean[] swayed = new boolean[1];
        boolean[] calmGuarded = new boolean[1];
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(CombatSystem.requestAttack(foe, AttackInput.HEAVY), "the slam is wound up");
            helper.assertTrue(goal.answerWindup(foe, false) == com.noirm.entity.NinjaFightGoal.CounterPlan.LATER, "a guard planned");
            helper.assertTrue(stopped.answerWindup(foe, false) == com.noirm.entity.NinjaFightGoal.CounterPlan.LATER, "another planned");
            stopped.stop(); // the fight ended for this one: its plan goes with it
        });
        // caught in its own palm when the guard falls due (the slam's last few ticks)
        helper.runAfterDelay(12, () -> {
            // turned away, so its palm lands on no one (a palm that hit the beast would stagger it out of the slam)
            CombatSystem.holdTurn(ws, ws.getYRot() + 180f);
            helper.assertTrue(CombatSystem.requestAttack(ws, AttackInput.LIGHT), "its own palm, thrown at nobody");
        });
        for (int at = 3; at <= 30; at++) {
            helper.runAfterDelay(at, () -> {
                goal.tickGuardPlan();
                stopped.tickGuardPlan();
                swayed[0] |= state.phase() == com.noirm.combat.CombatPhase.DODGE;
                calmGuarded[0] |= calmState.isGuarding();
            });
        }
        helper.runAfterDelay(36, () -> {
            helper.assertTrue(swayed[0], "caught in a move when its guard was due, it swayed instead");
            helper.assertFalse(calmGuarded[0], "the stopped goal's plan never fired");
            foe.discard();
            ws.discard();
            calm.discard();
            clearAround(helper);
        });
    }
}
