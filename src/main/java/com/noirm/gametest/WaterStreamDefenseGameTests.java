package com.noirm.gametest;

import static com.noirm.gametest.TestKit.*;

import com.noirm.Noirm;
import com.noirm.combat.AttackInput;
import com.noirm.combat.CombatData;
import com.noirm.combat.CombatMove;
import com.noirm.combat.CombatPhase;
import com.noirm.combat.CombatState;
import com.noirm.combat.CombatStates;
import com.noirm.combat.CombatStyle;
import com.noirm.combat.CombatSystem;
import com.noirm.combat.FlowStyle;
import com.noirm.combat.FlowSystem;
import com.noirm.combat.GarouMimic;
import com.noirm.combat.GarouStyle;
import com.noirm.combat.MoveFlow;
import com.noirm.combat.QuietPalms;
import com.noirm.combat.StyleSystem;
import com.noirm.combat.WaterStreamProjectiles;
import com.noirm.combat.WaterStreamStyle;
import com.noirm.entity.SparringNinja;
import com.noirm.master.MasterPerks;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.projectile.ThrownTrident;
import net.minecraft.world.InteractionHand;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.projectile.Snowball;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraft.sounds.SoundEvents;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.PlayLevelSoundEvent;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import static com.noirm.gametest.WaterStreamKit.*;

/**
 * Water Stream on the defence: every parry a Redirect (and the force it turns back, once), Stone in the Stream against
 * any light blow (a ninja's, a mob's own), arrows and tridents turned back, the late guard's glance, and the shots that
 * are no Redirect at all.
 */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WaterStreamDefenseGameTests {
    private WaterStreamDefenseGameTests() {}

    /** The Stone in the Stream lands no hit of its own: no damage, nothing for Garou's Hunger, nothing to parry. */
    @GameTest(template = "empty", batch = "noirm_ws_stone_touch", timeoutTicks = 60)
    public static void theStoneLandsNoHit(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        SparringNinja garou = steady(ninja(helper, "garou", 1.5f, 1.7f));
        garou.setInvulnerable(false);
        face(ws, garou);
        CombatState state = CombatStates.get(ws);
        CombatState his = CombatStates.get(garou);
        float health = garou.getHealth();
        helper.assertTrue(CombatData.move(WaterStreamStyle.STONE).hit().touchesNothing(), "the Stone's hit block touches nothing");
        state.setFlowPosition(WaterStreamStyle.STILL);
        helper.assertTrue(CombatSystem.requestAttack(ws, AttackInput.THIRD), "the Stone");
        helper.assertTrue(WaterStreamStyle.STONE.equals(state.moveId()), "Still Water's third slot: " + state.moveId());
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(garou.getHealth() >= health, "no damage");
            helper.assertTrue(FlowSystem.hooks(garou).resource(his) == 0f, "no Hunger for Garou");
            helper.assertTrue(state.phase() != CombatPhase.STAGGER, "nothing landed that could be parried");
            clearAround(helper);
        });
    }

    /**
     * A perfect Redirect (the guard up just before the blow lands) spins the attacker and carries them out to your
     * right, the way your hand swept them, and the Redirect Palm, driven out at your right, still finds them there.
     */
    @GameTest(template = "empty", batch = "noirm_ws_perfect_counter", timeoutTicks = 100)
    public static void aPerfectRedirectsPalmFindsTheSpunAttacker(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 1.9f));
        SparringNinja academy = steady(ninja(helper, "basic", 1.5f, 0.5f));
        ws.setInvulnerable(false);
        academy.setInvulnerable(false);
        face(academy, ws);
        face(ws, academy);
        CombatState state = CombatStates.get(ws);
        CombatState theirs = CombatStates.get(academy);
        float health = academy.getHealth();
        float posture = theirs.posture();
        boolean[] answered = {false};
        helper.runAfterDelay(2, () -> helper.assertTrue(CombatSystem.requestAttack(academy, AttackInput.LIGHT), "the jab comes"));
        helper.runAfterDelay(3, () -> CombatSystem.setGuard(ws, true)); // late, just before it lands: perfect
        Vec3 facing = Vec3.directionFromRotation(0, ws.getYHeadRot());
        Vec3 yourRight = new Vec3(-facing.z, 0, facing.x);
        boolean[] spun = {false};
        boolean[] carried = {false};
        helper.succeedWhen(() -> {
            answered[0] |= WaterStreamStyle.COUNTER.equals(state.moveId());
            spun[0] |= theirs.turnedAway(helper.getLevel().getGameTime());
            carried[0] |= academy.getDeltaMovement().dot(yourRight) > 0.05;
            helper.assertTrue(theirs.posture() - posture >= WaterStreamStyle.PERFECT_POSTURE - 0.01f, "a perfect Redirect: " + (theirs.posture() - posture));
            helper.assertTrue(spun[0], "it spun them");
            helper.assertTrue(carried[0], "and carried them out to your right");
            helper.assertTrue(answered[0], "the Redirect Palm answered");
            helper.assertTrue(academy.getHealth() < health, "and landed on the spun, stumbled attacker");
            clearAround(helper);
        });
    }

    /** A parry is a Redirect: the bar fills, and the counter stance answers at once with the Redirect Palm. */
    @GameTest(template = "empty", batch = "noirm_ws_redirect", timeoutTicks = 100)
    public static void aParryIsARedirect(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 1.9f));
        SparringNinja academy = steady(ninja(helper, "basic", 1.5f, 0.5f));
        ws.setInvulnerable(false);
        academy.setInvulnerable(false);
        face(academy, ws);
        face(ws, academy);
        CombatState state = CombatStates.get(ws);
        float theirs = academy.getHealth();
        boolean[] answered = {false};
        helper.runAfterDelay(2, () -> {
            CombatSystem.setGuard(ws, true); // raised as the jab starts: inside the parry window
            face(academy, ws);
            helper.assertTrue(CombatSystem.requestAttack(academy, AttackInput.LIGHT), "the jab comes");
        });
        helper.succeedWhen(() -> {
            answered[0] |= WaterStreamStyle.COUNTER.equals(state.moveId());
            float armed = WaterStreamStyle.FLOW_REDIRECT + WaterStreamStyle.FLOW_ARMED;
            helper.assertTrue(WaterStreamStyle.flow(state) >= armed, "a Redirect from Still Water fills " + armed + ": " + WaterStreamStyle.flow(state));
            helper.assertTrue(ws.getHealth() == ws.getMaxHealth(), "the jab took nothing");
            helper.assertTrue(answered[0], "the Redirect Palm answered");
            helper.assertTrue(academy.getHealth() < theirs, "and landed: they stumbled beside you, not out of reach");
            clearAround(helper);
        });
    }

    /** The Redirect's numbers: Flow, Eddy, the stumble along their own line, and a perfect one's posture and turn. */
    @GameTest(template = "empty", batch = "noirm_ws_redirect_numbers", timeoutTicks = 40)
    public static void aPerfectRedirectTurnsThem(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 1.9f));
        SparringNinja academy = steady(ninja(helper, "basic", 1.5f, 0.5f));
        face(academy, ws);
        face(ws, academy);
        CombatState state = CombatStates.get(ws);
        CombatState theirs = CombatStates.get(academy);
        state.setFlowString(3);
        float yaw = academy.getYRot();
        float posture = theirs.posture();
        WaterStreamStyle.redirect(ws, state, academy, theirs, true);
        float expected = WaterStreamStyle.FLOW_REDIRECT + WaterStreamStyle.FLOW_ARMED + WaterStreamStyle.FLOW_PERFECT;
        near(helper, expected, WaterStreamStyle.flow(state), "Flow from a perfect Redirect out of Still Water");
        helper.assertTrue(WaterStreamStyle.EDDY.equals(state.flowPosition()) && state.flowString() == 0, "you turn into Eddy, a fresh string");
        helper.assertTrue(theirs.posture() - posture >= WaterStreamStyle.PERFECT_POSTURE - 0.01f, "a perfect one costs them balance");
        // the carry waits for the hand: nothing moves them before the sweep goes across
        helper.assertTrue(academy.getDeltaMovement().horizontalDistance() < 0.05, "not carried before the hand sweeps: " + academy.getDeltaMovement());
        helper.assertTrue(Math.abs(Mth.wrapDegrees(academy.getYRot() - yaw)) < 1f, "nor spun yet");
        Vec3 facing = Vec3.directionFromRotation(0, ws.getYHeadRot());
        Vec3 yourRight = new Vec3(-facing.z, 0, facing.x);
        helper.runAfterDelay(WaterStreamStyle.REDIRECT_CARRY_TICKS + 1, () -> {
            // to the side the lead hand sweeps the blow: the Redirect Palm carries it from your left across to your right
            Vec3 push = academy.getDeltaMovement();
            helper.assertTrue(push.dot(yourRight) > 0.05, "carried out to your right, where your hand swept them: " + push);
            near(helper, WaterStreamStyle.PERFECT_TURN, Mth.wrapDegrees(academy.getYRot() - yaw), "and spun round, back to you");
            // a second Redirect from Eddy isn't armed: just the Redirect's own Flow
            WaterStreamStyle.redirect(ws, state, academy, theirs, false);
            near(helper, expected + WaterStreamStyle.FLOW_REDIRECT, WaterStreamStyle.flow(state), "an Eddy Redirect adds only its own");
            academy.discard();
            ws.discard();
            clearAround(helper);
        });
    }

    /**
     * A perfect Redirect's turn holds against an NPC that is fighting you: its fight goal (which faces its target every
     * tick) keeps the turned facing for the turn's beat, instead of snapping back in a few ticks.
     */
    @GameTest(template = "empty", batch = "noirm_ws_turn_holds", timeoutTicks = 60)
    public static void aPerfectTurnHoldsItsBeat(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 1.9f));
        SparringNinja academy = steady(fighter(helper, "basic", 1.5f, 0.5f)); // free will: its fight goal runs
        face(academy, ws);
        face(ws, academy);
        academy.setTarget(ws);
        float turned = Mth.wrapDegrees(academy.getYRot() + WaterStreamStyle.PERFECT_TURN);
        WaterStreamStyle.redirect(ws, CombatStates.get(ws), academy, CombatStates.get(academy), true);
        helper.runAfterDelay(WaterStreamStyle.REDIRECT_CARRY_TICKS + 5, () -> {
            helper.assertTrue(Math.abs(Mth.wrapDegrees(academy.getYRot() - turned)) < 20f,
                    "still turned away five ticks on: " + academy.getYRot() + " vs " + turned);
            helper.assertTrue(Math.abs(Mth.wrapDegrees(academy.getYHeadRot() - turned)) < 20f,
                    "its head too: " + academy.getYHeadRot() + " vs " + turned);
            helper.assertTrue(academy.getTarget() == ws, "and it still means to fight you");
        });
        helper.runAfterDelay(WaterStreamStyle.REDIRECT_CARRY_TICKS + WaterStreamStyle.TURN_HOLD_TICKS + 2, () -> {
            helper.assertFalse(CombatStates.get(academy).turnedAway(helper.getLevel().getGameTime()), "the beat is over");
            academy.discard();
            ws.discard();
            clearAround(helper);
        });
    }

    /**
     * A sword doesn't max out the turn: a Redirect keeps only a little of the blade's edge and a light blow comes back as
     * a light answer ({@link WaterStreamStyle#TURNED_LIGHT_MAX}), so a sword's jab comes back as a jab (never weaker than
     * a bare one) and a heavy kick heavier than either.
     */
    @GameTest(template = "empty", batch = "noirm_ws_turned_sword")
    public static void aSwordDoesNotMaxTheTurn(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 1.9f));
        SparringNinja[] fighters = new SparringNinja[4]; // a jab and a heavy, each bare-handed and with a sword
        for (int i = 0; i < 4; i++) {
            fighters[i] = steady(ninja(helper, "basic", 0.3f + i * 0.8f, 0.5f));
            if (i % 2 == 1) {
                fighters[i].setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,
                        new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD));
            }
            face(fighters[i], ws);
        }
        // the sword's attack damage reaches the attribute, and the drawing cut (a heavier move of its own) is past
        helper.runAfterDelay(com.noirm.weapon.WeaponFeel.DRAW_CUT_TICKS + 2, () -> {
            for (int i = 0; i < 4; i++) {
                helper.assertTrue(CombatSystem.requestAttack(fighters[i], i < 2 ? AttackInput.LIGHT : AttackInput.HEAVY), "blow " + i);
            }
            float[] turn = new float[4];
            for (int i = 0; i < 4; i++) {
                turn[i] = Mth.clamp(WaterStreamStyle.turnedForceOf(fighters[i], CombatStates.get(fighters[i]), ws)
                        / WaterStreamStyle.TURNED_FORCE_REF, WaterStreamStyle.TURNED_FORCE_MIN, WaterStreamStyle.TURNED_FORCE_MAX);
            }
            float edge = CombatSystem.weaponForce(fighters[1], CombatStates.get(fighters[1]), ws);
            helper.assertTrue(edge > 1f, "the sword has an edge: " + edge);
            helper.assertTrue(turn[1] >= turn[0], "a sword's jab comes back no weaker than a bare jab: " + turn[1] + " vs " + turn[0]);
            // a sword brings its own moveset, whose light swings harder than a bare jab, but it comes back as a jab
            helper.assertTrue(turn[1] <= WaterStreamStyle.TURNED_LIGHT_MAX + 0.001f, "the sword (+" + edge
                    + ") jab comes back as a jab: " + turn[0] + " -> " + turn[1] + " (at most " + WaterStreamStyle.TURNED_LIGHT_MAX + ")");
            helper.assertTrue(turn[3] >= turn[2], "a sword's heavy comes back no weaker than a bare heavy: " + turn[3] + " vs " + turn[2]);
            helper.assertTrue(turn[2] >= turn[0] + 0.2f, "a heavy comes back clearly heavier than a jab: " + turn[2] + " vs " + turn[0]);
            for (SparringNinja f : fighters) {
                f.discard();
            }
            ws.discard();
            clearAround(helper);
        });
    }

    /** The Redirect Palm sends their own force back: its damage scales with the blow it turned, once. */
    @GameTest(template = "empty", batch = "noirm_ws_turned_force")
    public static void theRedirectPalmSendsTheirForceBack(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 1.9f));
        SparringNinja academy = steady(ninja(helper, "basic", 1.5f, 0.5f));
        face(academy, ws);
        face(ws, academy);
        CombatState state = CombatStates.get(ws);
        CombatState theirs = CombatStates.get(academy);
        helper.assertTrue(CombatSystem.requestAttack(academy, AttackInput.HEAVY), "a heavy blow comes");
        float blow = WaterStreamStyle.turnedForceOf(academy, theirs, ws); // the whole blow, from their side
        helper.assertTrue(blow >= CombatData.move(theirs.moveId()).hit().damage() - 0.01f, "at least the move's own damage: " + blow);
        float expected = Mth.clamp(blow / WaterStreamStyle.TURNED_FORCE_REF, WaterStreamStyle.TURNED_FORCE_MIN, WaterStreamStyle.TURNED_FORCE_MAX);
        WaterStreamStyle.redirect(ws, state, academy, theirs, false);
        near(helper, expected, WaterStreamStyle.turnedForce(ws, state), "their blow of " + blow + ", turned");
        helper.assertTrue(expected >= 1f, "never weaker than a Redirect Palm with nothing turned: " + expected);
        near(helper, WaterStreamStyle.EDDY_DAMAGE * expected, WaterStreamStyle.damageMultiplier(ws, state, WaterStreamStyle.COUNTER),
                "the Redirect Palm carries it");
        WaterStreamStyle.onMoveStart(ws, state, WaterStreamStyle.RIPPLE_PALM);
        near(helper, 1f, WaterStreamStyle.turnedForce(ws, state), "another blow first: the turned force is gone");
        WaterStreamStyle.redirect(ws, state, academy, theirs, false);
        near(helper, expected, WaterStreamStyle.turnedForce(ws, state), "turned again");
        helper.runAfterDelay(WaterStreamStyle.TURNED_TICKS + 1, () -> {
            near(helper, 1f, WaterStreamStyle.turnedForce(ws, state), "answered too late: the turned force is gone");
            academy.discard();
            ws.discard();
            clearAround(helper);
        });
    }

    /** Stone in the Stream: the next jab you face slips off you, once. */
    @GameTest(template = "empty", batch = "noirm_ws_stone", timeoutTicks = 40)
    public static void aJabSlipsOffTheStone(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        SparringNinja jabber = steady(ninja(helper, "water_stream", 1.5f, 1.9f));
        face(ws, jabber);
        face(jabber, ws);
        CombatState state = CombatStates.get(ws);
        CombatState theirs = CombatStates.get(jabber);
        helper.assertTrue(CombatSystem.requestAttack(jabber, AttackInput.LIGHT), "a Ripple Palm comes");
        helper.assertFalse(WaterStreamStyle.slipsOff(ws, state, jabber, theirs), "no stone, no slip");
        WaterStreamStyle.onMoveStart(ws, state, WaterStreamStyle.STONE);
        helper.assertTrue(WaterStreamStyle.slipsOff(ws, state, jabber, theirs), "the stone: it slips off");
        near(helper, WaterStreamStyle.FLOW_SLIP, WaterStreamStyle.flow(state), "a slip is a little Flow");
        helper.assertFalse(WaterStreamStyle.slipsOff(ws, state, jabber, theirs), "one jab, then it's spent");
        WaterStreamStyle.onMoveStart(ws, state, WaterStreamStyle.STONE);
        helper.assertFalse(WaterStreamStyle.slipsOff(ws, state, jabber, theirs), "and the Stone rests a while after a slip");
        FlowStyle flow = FlowSystem.flowOf(ws);
        same(helper, WaterStreamStyle.RIPPLE_PALM, WaterStreamStyle.deckOverride(ws, state, flow.position(WaterStreamStyle.STILL), "third"),
                "while it rests, the slot throws the plain palm (not a laid palm that does nothing)");
        ws.discard();
        jabber.discard();
        clearAround(helper);
    }

    /**
     * A ninja lays the Stone only to meet a jab already winding up: with nothing coming, its third press in Still Water
     * is the plain palm; against a wound-up jab, the Stone. Other presses and other styles pass through untouched.
     */
    @GameTest(template = "empty", batch = "noirm_ws_stone_npc", timeoutTicks = 40)
    public static void aNinjaLaysTheStoneOnlyForAJab(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        SparringNinja jabber = steady(ninja(helper, "water_stream", 1.5f, 1.9f));
        face(ws, jabber);
        face(jabber, ws);
        CombatStates.get(ws).setFlowPosition(WaterStreamStyle.STILL);
        helper.assertTrue(WaterStreamStyle.STONE.equals(CombatSystem.resolveMove(ws, null, AttackInput.THIRD)),
                "Still Water's third slot is the Stone");
        helper.assertTrue(WaterStreamStyle.ninjaPress(ws, jabber, AttackInput.THIRD) == AttackInput.LIGHT, "nothing coming: the plain palm");
        helper.assertTrue(WaterStreamStyle.ninjaPress(ws, jabber, AttackInput.HEAVY) == AttackInput.HEAVY, "other presses pass through");
        helper.assertTrue(CombatSystem.requestAttack(jabber, AttackInput.LIGHT), "a Ripple Palm winds up");
        helper.assertTrue(WaterStreamStyle.jabComing(jabber), "a jab is coming");
        helper.assertTrue(WaterStreamStyle.ninjaPress(ws, jabber, AttackInput.THIRD) == AttackInput.THIRD, "against a jab: the Stone");
        ws.discard();
        jabber.discard();
        clearAround(helper);
    }

    /**
     * The same through a ninja's own fight: one that fights a foe who never swings throws its strings, and never lays
     * the Stone at the air.
     */
    @GameTest(template = "empty", batch = "noirm_ws_stone_npc_fight", timeoutTicks = 600)
    public static void aFightingNinjaNeverLaysTheStoneAtAir(GameTestHelper helper) {
        SparringNinja ws = steady(fighter(helper, "water_stream", 1.5f, 0.5f));
        SparringNinja foe = steady(ninja(helper, "basic", 1.5f, 1.9f)); // stands there, never swings
        foe.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(400); // four good blows end one of 40
        foe.setHealth(foe.getMaxHealth());
        face(ws, foe);
        ws.setTarget(foe);
        CombatState state = CombatStates.get(ws);
        int[] presses = {0}, stones = {0}, withheld = {0};
        int[] serial = {-1};
        helper.onEachTick(() -> {
            // where the ninja stands, its third press would be the Stone: held back (a palm) with no jab coming
            if (WaterStreamStyle.ninjaPress(ws, foe, AttackInput.THIRD) == AttackInput.LIGHT) {
                withheld[0]++;
            }
            if (state.moveId() != null && state.moveSerial() != serial[0]) {
                serial[0] = state.moveSerial();
                presses[0]++;
                if (WaterStreamStyle.STONE.equals(state.moveId())) {
                    stones[0]++;
                }
            }
        });
        // until it has fought a while and pressed the third button at a foe who never swings (held back as a palm)
        helper.succeedWhen(() -> {
            helper.assertTrue(stones[0] == 0, "it laid no Stone at a foe who never swung: " + stones[0]);
            helper.assertTrue(presses[0] >= 6, "it fought: " + presses[0] + " moves");
            helper.assertTrue(withheld[0] >= 1, "and stood where its third press is the Stone, held back");
            ws.discard();
            foe.discard();
            clearStrays(helper);
        });
    }

    /**
     * The Stone through a real jab: it misses. Not a parry: the jabber isn't staggered, no Redirect Palm answers, no
     * Redirect drill counts; only the slip's Flow.
     */
    @GameTest(template = "empty", batch = "noirm_ws_stone_real", timeoutTicks = 60)
    public static void theStoneTurnsARealJab(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        SparringNinja jabber = steady(ninja(helper, "water_stream", 1.5f, 1.9f)); // a flow jab: Ripple Palm
        ws.setInvulnerable(false);
        face(ws, jabber);
        face(jabber, ws);
        CombatState state = CombatStates.get(ws);
        CombatState theirs = CombatStates.get(jabber);
        WaterStreamStyle.onMoveStart(ws, state, WaterStreamStyle.STONE);
        helper.assertTrue(CombatSystem.requestAttack(jabber, AttackInput.LIGHT), "the jab comes");
        boolean[] staggered = {false}, answered = {false};
        helper.succeedWhen(() -> {
            staggered[0] |= theirs.phase() == CombatPhase.STAGGER;
            answered[0] |= WaterStreamStyle.COUNTER.equals(state.moveId());
            helper.assertTrue(theirs.phase() == CombatPhase.IDLE, "the jab is over");
            helper.assertTrue(ws.getHealth() == ws.getMaxHealth(), "it slipped off: no damage");
            near(helper, WaterStreamStyle.FLOW_SLIP, WaterStreamStyle.flow(state), "the slip's Flow, not a Redirect's");
            helper.assertFalse(staggered[0], "not a parry: the jabber isn't staggered");
            helper.assertFalse(answered[0], "and no counter answers it");
            clearAround(helper);
        });
    }

    /** A guard raised in time turns an arrow back at its archer (now yours, +Flow); a later guard sends it glancing. */
    @GameTest(template = "empty", batch = "noirm_ws_arrows", timeoutTicks = 60)
    public static void arrowsTurnBackOrGlance(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        SparringNinja archer = steady(ninja(helper, "basic", 1.5f, 2.5f));
        face(ws, archer);
        CombatSystem.setGuard(ws, true);
        CombatState state = CombatStates.get(ws);
        Arrow arrow = arrow(helper, ws, archer);
        helper.assertTrue(WaterStreamProjectiles.turnsBack(ws, arrow), "raised just now: it goes back");
        WaterStreamProjectiles.turnBack(ws, arrow);
        helper.assertTrue(arrow.getDeltaMovement().z > 0, "it flies back toward the archer: " + arrow.getDeltaMovement());
        helper.assertTrue(arrow.getOwner() == ws, "and is now the Water Stream fighter's");
        near(helper, WaterStreamStyle.FLOW_PROJECTILE, WaterStreamStyle.flow(state), "half a Redirect's Flow");
        arrow.discard();
        SparringNinja plain = steady(ninja(helper, "basic", 0.5f, 1.5f));
        CombatSystem.setGuard(plain, true);
        Arrow other = arrow(helper, plain, archer);
        helper.assertFalse(WaterStreamProjectiles.turnsBack(plain, other) || WaterStreamProjectiles.glancesOff(plain, other), "another style doesn't");
        other.discard();
        plain.discard();
        // only arrows, tridents and thrown weapons turn: a snowball (or a jutsu) doesn't
        Snowball snowball = new Snowball(EntityType.SNOWBALL, helper.getLevel());
        snowball.setOwner(archer);
        snowball.setPos(ws.getX(), ws.getY() + 1.2, ws.getZ() + 0.8);
        snowball.setDeltaMovement(0, 0, -1.5);
        helper.assertFalse(WaterStreamProjectiles.turnsBack(ws, snowball) || WaterStreamProjectiles.glancesOff(ws, snowball), "a snowball isn't turned");
        snowball.discard();
        // nobody threw it (a dispenser): it goes back, but there's no Flow in it
        // (Projectile.setOwner(null) keeps the old owner in 1.20.1, so the stray is built without one)
        Arrow stray = new Arrow(EntityType.ARROW, helper.getLevel());
        stray.setPos(ws.getX(), ws.getY() + 1.2, ws.getZ() + 0.8);
        stray.setDeltaMovement(0, 0, -1.5);
        helper.assertTrue(stray.getOwner() == null, "the stray has no thrower");
        WaterStreamProjectiles.turnBack(ws, stray);
        near(helper, WaterStreamStyle.FLOW_PROJECTILE, WaterStreamStyle.flow(state), "an ownerless arrow adds no Flow");
        stray.discard();
        helper.runAfterDelay(CombatSystem.parryWindow(ws) + WaterStreamStyle.ARMED_PARRY_BONUS + WaterStreamStyle.PERCEPTION_PARRY_MAX + 2, () -> {
            Arrow late = arrow(helper, ws, archer);
            Vec3 before = late.getDeltaMovement();
            helper.assertFalse(WaterStreamProjectiles.turnsBack(ws, late), "too late to turn it back");
            helper.assertTrue(WaterStreamProjectiles.glancesOff(ws, late), "but the guard still turns it aside");
            WaterStreamProjectiles.glance(ws, late);
            Vec3 after = late.getDeltaMovement();
            helper.assertTrue(after.length() < before.length() && Math.abs(after.normalize().dot(before.normalize())) < 0.2,
                    "aside and slower: " + before + " -> " + after);
            helper.assertTrue(late.getOwner() == archer, "and still the archer's");
            late.discard();
            CombatSystem.setGuard(ws, false);
            clearAround(helper);
        });
    }

    /** A real trident through the impact event: turned back by a fresh guard, it stays its thrower's (Loyalty still works). */
    @GameTest(template = "empty", batch = "noirm_ws_trident", timeoutTicks = 60)
    public static void aTridentTurnsBackAndStaysTheirs(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        SparringNinja thrower = steady(ninja(helper, "basic", 1.5f, 2.5f));
        face(ws, thrower);
        CombatState state = CombatStates.get(ws);
        CombatSystem.setGuard(ws, true);
        ThrownTrident trident = new ThrownTrident(helper.getLevel(), thrower, new ItemStack(Items.TRIDENT));
        trident.setPos(ws.getX(), ws.getY() + 1.2, ws.getZ() + 1.3);
        trident.setDeltaMovement(0, 0, -1.2);
        helper.getLevel().addFreshEntity(trident);
        boolean[] turned = {false};
        helper.onEachTick(() -> turned[0] |= trident.getDeltaMovement().z > 0.3);
        helper.succeedWhen(() -> {
            helper.assertTrue(turned[0], "the trident went back toward its thrower");
            helper.assertTrue(trident.getOwner() == thrower, "and is still its thrower's");
            near(helper, WaterStreamStyle.FLOW_PROJECTILE, WaterStreamStyle.flow(state), "a turned projectile's Flow");
            helper.assertTrue(ws.getHealth() == ws.getMaxHealth(), "it never struck the Water Stream fighter");
            trident.discard();
            CombatSystem.setGuard(ws, false);
            clearAround(helper);
        });
    }

    /**
     * The Stone takes any light blow, not only a flow style's jab (another style's jab, a weapon's), and a flood whose
     * first palm slides off it pours past entirely: every palm misses, for one slip's Flow.
     */
    @GameTest(template = "empty", batch = "noirm_ws_stone_any", timeoutTicks = 80)
    public static void theStoneTakesAnyJabAndAWholeFlood(GameTestHelper helper) {
        clearStrays(helper);
        openFloor(helper, 0, 0, 4, 3, 3);
        SparringNinja wsA = steady(ninja(helper, "water_stream", 0.5f, 0.5f));
        SparringNinja plain = steady(ninja(helper, "basic", 0.5f, 1.9f)); // no flow data: a plain jab
        SparringNinja wsB = steady(ninja(helper, "water_stream", 3.5f, 0.5f));
        SparringNinja flood = steady(ninja(helper, "water_stream", 3.5f, 1.9f)); // Flowing Palms, five palms
        SparringNinja[] stones = {wsA, wsB}, attackers = {plain, flood};
        for (int i = 0; i < 2; i++) {
            stones[i].setInvulnerable(false);
            face(stones[i], attackers[i]);
            face(attackers[i], stones[i]);
            WaterStreamStyle.onMoveStart(stones[i], CombatStates.get(stones[i]), WaterStreamStyle.STONE);
        }
        CombatStates.get(flood).setFlowPosition(WaterStreamStyle.STREAM);
        helper.assertTrue(CombatSystem.requestAttack(plain, AttackInput.LIGHT), "a plain jab comes");
        helper.assertTrue(CombatSystem.requestAttack(flood, AttackInput.LIGHT)
                && Noirm.id("water_stream/flowing_palms").equals(CombatStates.get(flood).moveId()), "a flood of palms comes");
        helper.succeedWhen(() -> {
            for (int i = 0; i < 2; i++) {
                CombatState theirs = CombatStates.get(attackers[i]);
                helper.assertTrue(theirs.phase() == CombatPhase.IDLE, "blow " + i + " is over");
                helper.assertTrue(stones[i].getHealth() == stones[i].getMaxHealth(), "it all slid off " + i + ": " + stones[i].getHealth());
                near(helper, WaterStreamStyle.FLOW_SLIP, WaterStreamStyle.flow(CombatStates.get(stones[i])), "one slip's Flow " + i);
            }
            clearAround(helper);
        });
    }

    /**
     * A flood's Flow is spent once it touches someone, a parry included (no free retry of a 50-Flow flood), and given
     * back only when it touches nobody: one lane throws Rock Smash at air, the other into a parry.
     */
    @GameTest(template = "empty", batch = "noirm_ws_flood_cost", timeoutTicks = 100)
    public static void aParriedFloodKeepsItsCost(GameTestHelper helper) {
        clearStrays(helper);
        openFloor(helper, 0, 0, 4, 3, 3);
        SparringNinja air = steady(ninja(helper, "water_stream", 0.5f, 0.5f));
        SparringNinja parried = steady(ninja(helper, "water_stream", 3.5f, 0.5f));
        SparringNinja guard = steady(ninja(helper, "basic", 3.5f, 1.9f));
        face(parried, guard);
        face(guard, parried);
        air.setYRot(0f);
        air.setYHeadRot(0f);
        SparringNinja[] fighters = {air, parried};
        for (SparringNinja f : fighters) {
            CombatStates.get(f).setFlowPosition(WaterStreamStyle.TORRENT);
            WaterStreamStyle.setFlow(f, 60f);
            helper.assertTrue(CombatSystem.requestAttack(f, AttackInput.THIRD)
                    && WaterStreamStyle.ROCK_SMASH.equals(CombatStates.get(f).moveId()), "Rock Smash");
            near(helper, 10f, WaterStreamStyle.flow(CombatStates.get(f)), "paid as it starts");
        }
        boolean[] staggered = {false};
        helper.runAfterDelay(6, () -> CombatSystem.setGuard(guard, true)); // raised just before the first palm: a parry
        helper.succeedWhen(() -> {
            staggered[0] |= CombatStates.get(parried).phase() == CombatPhase.STAGGER;
            helper.assertTrue(CombatStates.get(air).phase() == CombatPhase.IDLE && CombatStates.get(parried).phase() == CombatPhase.IDLE,
                    "both floods are over");
            helper.assertTrue(staggered[0], "the parried one was staggered by the parry");
            near(helper, 60f, WaterStreamStyle.flow(CombatStates.get(air)), "a flood into air gives its Flow back");
            near(helper, 10f, WaterStreamStyle.flow(CombatStates.get(parried)), "a parried flood keeps its cost");
            clearAround(helper);
        });
    }

    /**
     * A guard up in Still Water but past the parry window still turns part of the blow: a little Flow, once for a
     * whole flood (its five palms are one blow), no Redirect, no counter.
     */
    @GameTest(template = "empty", batch = "noirm_ws_glance", timeoutTicks = 80)
    public static void aLateGuardInStillWaterGlances(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 1.9f));
        SparringNinja academy = steady(ninja(helper, "water_stream", 1.5f, 0.5f)); // Flowing Palms, five palms
        ws.setInvulnerable(false);
        face(academy, ws);
        face(ws, academy);
        CombatState state = CombatStates.get(ws);
        CombatSystem.setGuard(ws, true); // up long before the blow: a guard, not a parry
        boolean[] answered = {false};
        helper.runAfterDelay(14, () -> {
            face(academy, ws);
            CombatStates.get(academy).setFlowPosition(WaterStreamStyle.STREAM);
            helper.assertTrue(CombatSystem.requestAttack(academy, AttackInput.LIGHT)
                    && Noirm.id("water_stream/flowing_palms").equals(CombatStates.get(academy).moveId()), "the flood comes into the guard");
        });
        helper.succeedWhen(() -> {
            answered[0] |= WaterStreamStyle.COUNTER.equals(state.moveId());
            helper.assertTrue(CombatStates.get(academy).phase() == CombatPhase.IDLE && helper.getTick() > 20, "the flood is over");
            near(helper, WaterStreamStyle.FLOW_GLANCE, WaterStreamStyle.flow(state), "one glance's Flow for the whole flood, not a Redirect's");
            helper.assertFalse(answered[0], "no counter: it was a guard");
            CombatSystem.setGuard(ws, false);
            clearAround(helper);
        });
    }

    /**
     * The Stone takes a flood that first reaches you on a later palm (its opening palm went wide) like any first
     * touch: that palm slides off, and so does the rest of the flood.
     */
    @GameTest(template = "empty", batch = "noirm_ws_late_flood_stone", timeoutTicks = 80)
    public static void theStoneTakesAFloodThatReachesItLate(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        SparringNinja flood = steady(ninja(helper, "water_stream", 1.5f, 1.9f));
        ws.setInvulnerable(false);
        face(ws, flood);
        face(flood, ws);
        flood.setYRot(flood.getYRot() + 180f); // its opening palm goes wide
        flood.setYHeadRot(flood.getYRot());
        CombatState theirs = CombatStates.get(flood);
        theirs.setFlowPosition(WaterStreamStyle.STREAM);
        helper.assertTrue(CombatSystem.requestAttack(flood, AttackInput.LIGHT)
                && Noirm.id("water_stream/flowing_palms").equals(theirs.moveId()), "a flood, thrown wide");
        helper.runAfterDelay(6, () -> {
            face(flood, ws); // past its first palm: the rest pour onto you
            WaterStreamStyle.onMoveStart(ws, CombatStates.get(ws), WaterStreamStyle.STONE);
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(helper.getTick() > 10 && theirs.phase() == CombatPhase.IDLE, "the flood is over");
            helper.assertTrue(ws.getHealth() == ws.getMaxHealth(), "it all slid off: " + ws.getHealth());
            near(helper, WaterStreamStyle.FLOW_SLIP, WaterStreamStyle.flow(CombatStates.get(ws)), "one slip's Flow");
            clearAround(helper);
        });
    }

    /**
     * A flood that slid off the Stone is that one flood: the attacker's next flood, whose opening palm misses and whose
     * later palms reach you, lands (it isn't taken for the old one), with no Stone laid.
     */
    @GameTest(template = "empty", batch = "noirm_ws_next_flood", timeoutTicks = 100)
    public static void theNextFloodIsNotTheOneThatSlid(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        SparringNinja flood = steady(ninja(helper, "water_stream", 1.5f, 1.9f));
        ws.setInvulnerable(false);
        face(ws, flood);
        face(flood, ws);
        WaterStreamStyle.onMoveStart(ws, CombatStates.get(ws), WaterStreamStyle.STONE);
        CombatState theirs = CombatStates.get(flood);
        theirs.setFlowPosition(WaterStreamStyle.STREAM);
        helper.assertTrue(CombatSystem.requestAttack(flood, AttackInput.LIGHT), "the first flood");
        helper.runAfterDelay(30, () -> {
            helper.assertTrue(ws.getHealth() == ws.getMaxHealth(), "the first flood slid off whole");
            face(flood, ws);
            flood.setYRot(flood.getYRot() + 180f); // its opening palm goes wide
            flood.setYHeadRot(flood.getYRot());
            theirs.setFlowPosition(WaterStreamStyle.STREAM);
            helper.assertTrue(CombatSystem.requestAttack(flood, AttackInput.LIGHT)
                    && Noirm.id("water_stream/flowing_palms").equals(theirs.moveId()), "the next flood");
        });
        helper.runAfterDelay(36, () -> face(flood, ws)); // past its first palm: the rest pour onto you
        helper.succeedWhen(() -> {
            helper.assertTrue(helper.getTick() > 50 && theirs.phase() == CombatPhase.IDLE, "the next flood is over");
            helper.assertTrue(ws.getHealth() < ws.getMaxHealth(), "its later palms landed: no Stone was laid for them");
            clearAround(helper);
        });
    }

    /**
     * A real perfect Redirect, from a guard raised in the last tick before a heavy kick: the bar fills with the perfect
     * share, the attacker is turned away and held, and the Redirect Palm lands on their back carrying the kick's force,
     * once (a second Redirect Palm carries nothing).
     */
    @GameTest(template = "empty", batch = "noirm_ws_real_perfect", timeoutTicks = 80)
    public static void aRealPerfectRedirect(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 1.9f));
        SparringNinja academy = steady(ninja(helper, "basic", 1.5f, 0.5f));
        ws.setInvulnerable(false);
        academy.setInvulnerable(false);
        face(academy, ws);
        face(ws, academy);
        CombatState state = CombatStates.get(ws);
        CombatState theirs = CombatStates.get(academy);
        float health = academy.getHealth();
        helper.assertTrue(CombatSystem.requestAttack(academy, AttackInput.HEAVY), "a heavy kick comes (heavier than a jab: its turn shows)");
        boolean[] raised = {false}, turned = {false};
        float[] carried = {0f};
        helper.succeedWhen(() -> {
            if (!raised[0] && theirs.phase() == CombatPhase.WINDUP && theirs.phaseLength() - theirs.phaseTime() <= 1.01f) {
                raised[0] = true;
                CombatSystem.setGuard(ws, true); // the last tick before it lands: perfect
            }
            turned[0] |= theirs.turnedAway(helper.getLevel().getGameTime());
            if (WaterStreamStyle.COUNTER.equals(state.moveId()) && state.phase() != CombatPhase.IDLE) {
                carried[0] = Math.max(carried[0], WaterStreamStyle.turnedForce(ws, state)); // what the answer sends back
            }
            float perfect = WaterStreamStyle.FLOW_REDIRECT + WaterStreamStyle.FLOW_ARMED + WaterStreamStyle.FLOW_PERFECT;
            helper.assertTrue(WaterStreamStyle.flow(state) >= perfect, "a perfect Redirect fills " + perfect + ": " + WaterStreamStyle.flow(state));
            helper.assertTrue(turned[0], "and turns them away, held");
            helper.assertTrue(academy.getHealth() < health, "the Redirect Palm landed");
            helper.assertTrue(carried[0] > WaterStreamStyle.TURNED_FORCE_MIN + 0.2f, "the answer carried the heavy kick back: " + carried[0]);
            helper.assertTrue(ws.getHealth() == ws.getMaxHealth(), "the kick took nothing");
            helper.assertTrue(state.phase() == CombatPhase.IDLE, "the Redirect Palm is over");
            WaterStreamStyle.onMoveStart(ws, state, WaterStreamStyle.COUNTER); // a second Redirect Palm
            near(helper, WaterStreamStyle.EDDY_DAMAGE, WaterStreamStyle.damageMultiplier(ws, state, WaterStreamStyle.COUNTER),
                    "one answer: a second Redirect Palm carries nothing turned (the kick's " + carried[0] + " is spent)");
            CombatSystem.setGuard(ws, false);
            clearAround(helper);
        });
    }

    /**
     * The Redirect Palm sends their force back, for real: two lanes far apart, the same Redirect, one turning a jab and
     * one a whole flood (five palms of force). The flood's answer takes more out of its thrower.
     */
    @GameTest(template = "empty", batch = "noirm_ws_force_back", timeoutTicks = 100)
    public static void aHeavierBlowComesBackHeavier(GameTestHelper helper) {
        clearStrays(helper);
        openFloor(helper, 0, 0, 6, 3, 3);
        SparringNinja[] stream = {steady(ninja(helper, "water_stream", 0.5f, 1.9f)), steady(ninja(helper, "water_stream", 5.5f, 1.9f))};
        SparringNinja[] thrower = {steady(ninja(helper, "basic", 0.5f, 0.5f)), steady(ninja(helper, "water_stream", 5.5f, 0.5f))};
        boolean[] raised = new boolean[2];
        float[] carried = new float[2];
        for (int i = 0; i < 2; i++) {
            thrower[i].setInvulnerable(false);
            face(thrower[i], stream[i]);
            face(stream[i], thrower[i]);
        }
        CombatStates.get(thrower[1]).setFlowPosition(WaterStreamStyle.STREAM);
        helper.assertTrue(CombatSystem.requestAttack(thrower[0], AttackInput.LIGHT), "a jab");
        helper.assertTrue(CombatSystem.requestAttack(thrower[1], AttackInput.LIGHT)
                && Noirm.id("water_stream/flowing_palms").equals(CombatStates.get(thrower[1]).moveId()), "a flood");
        helper.succeedWhen(() -> {
            for (int i = 0; i < 2; i++) {
                CombatState theirs = CombatStates.get(thrower[i]);
                if (!raised[i] && theirs.phase() == CombatPhase.WINDUP && theirs.phaseLength() - theirs.phaseTime() <= 1.01f) {
                    raised[i] = true;
                    CombatSystem.setGuard(stream[i], true); // both turned the same way, on the last tick
                }
                CombatState mine = CombatStates.get(stream[i]);
                if (WaterStreamStyle.COUNTER.equals(mine.moveId()) && mine.phase() != CombatPhase.IDLE) {
                    carried[i] = Math.max(carried[i], WaterStreamStyle.turnedForce(stream[i], mine)); // what this answer sends back
                }
            }
            for (int i = 0; i < 2; i++) {
                helper.assertTrue(carried[i] > 0f && CombatStates.get(stream[i]).phase() == CombatPhase.IDLE,
                        "Redirect Palm " + i + " answered and is over");
            }
            helper.assertTrue(carried[0] >= WaterStreamStyle.TURNED_FORCE_MIN, "a turned jab comes back no weaker: " + carried[0]);
            helper.assertTrue(carried[1] > carried[0] + 0.1f, "the flood came back heavier: " + carried[1] + " vs " + carried[0]);
            for (int i = 0; i < 2; i++) {
                CombatSystem.setGuard(stream[i], false);
                stream[i].discard();
                thrower[i].discard();
            }
            clearAround(helper);
        });
    }

    /**
     * A shot parried (a snowball: a Water Stream guard turns back only arrows and thrown weapons) is no Redirect: a
     * little Flow, and its thrower, out of reach, isn't staggered, turned or answered.
     */
    @GameTest(template = "empty", batch = "noirm_ws_shot_parry", timeoutTicks = 40)
    public static void aParriedShotIsNoRedirect(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 1.9f));
        SparringNinja shooter = steady(ninja(helper, "basic", 1.5f, 0.5f));
        ws.setInvulnerable(false);
        face(ws, shooter);
        face(shooter, ws);
        CombatState state = CombatStates.get(ws);
        CombatSystem.setGuard(ws, true); // raised just now: inside the parry window
        Snowball snowball = new Snowball(helper.getLevel(), shooter);
        snowball.setPos(ws.getX(), ws.getEyeY(), ws.getZ() - 0.5);
        ws.hurt(ws.damageSources().thrown(snowball, shooter), 1f);
        helper.runAfterDelay(2, () -> {
            near(helper, WaterStreamStyle.FLOW_PROJECTILE, WaterStreamStyle.flow(state), "a shot's Flow, not a Redirect's");
            CombatState theirs = CombatStates.get(shooter);
            helper.assertTrue(theirs.phase() != CombatPhase.STAGGER, "the thrower isn't staggered from out of reach");
            helper.assertFalse(theirs.turnedAway(helper.getLevel().getGameTime()), "nor turned");
            helper.assertFalse(WaterStreamStyle.COUNTER.equals(state.moveId()), "and no Redirect Palm answers it");
            helper.assertTrue(state.flowPosition() == null || !WaterStreamStyle.EDDY.equals(state.flowPosition()), "nor into Eddy");
            CombatSystem.setGuard(ws, false);
            snowball.discard();
            clearAround(helper);
        });
    }

    /**
     * The lesser turns (a shot parried, an arrow sent back, a late guard's glance) pay once a beat, and only from someone
     * worth mastering: a snow golem's snowball gives nothing, the rest of a multishot volley nothing, and the next
     * arrow a beat later pays again.
     */
    @GameTest(template = "empty", batch = "noirm_ws_turn_pay", timeoutTicks = 60)
    public static void theLesserTurnsPayOnceABeat(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        SparringNinja archer = steady(ninja(helper, "basic", 1.5f, 2.5f));
        net.minecraft.world.entity.animal.SnowGolem golem = helper.spawnWithNoFreeWill(EntityType.SNOW_GOLEM, 0.5f, 1f, 2.5f);
        ws.setInvulnerable(false);
        face(ws, archer);
        CombatState state = CombatStates.get(ws);
        CombatSystem.setGuard(ws, true); // raised just now: inside the parry window
        Snowball snowball = new Snowball(helper.getLevel(), golem);
        snowball.setPos(ws.getX(), ws.getEyeY(), ws.getZ() + 0.5);
        ws.hurt(ws.damageSources().thrown(snowball, golem), 1f);
        snowball.discard();
        near(helper, 0f, WaterStreamStyle.flow(state), "a snow golem's snowball is nothing to learn from");
        Arrow first = arrow(helper, ws, archer);
        WaterStreamProjectiles.turnBack(ws, first);
        near(helper, WaterStreamStyle.FLOW_PROJECTILE, WaterStreamStyle.flow(state), "the first arrow of the volley pays");
        Arrow second = arrow(helper, ws, archer);
        WaterStreamProjectiles.turnBack(ws, second);
        helper.assertTrue(second.getOwner() == ws, "the rest of the volley is turned all the same");
        near(helper, WaterStreamStyle.FLOW_PROJECTILE, WaterStreamStyle.flow(state), "but pays nothing more");
        first.discard();
        second.discard();
        helper.runAfterDelay(WaterStreamStyle.SHOT_FLOW_TICKS + 1, () -> {
            float before = WaterStreamStyle.flow(state);
            Arrow later = arrow(helper, ws, archer);
            WaterStreamProjectiles.turnBack(ws, later);
            near(helper, before + WaterStreamStyle.FLOW_PROJECTILE, WaterStreamStyle.flow(state), "a beat later the next one pays");
            later.discard();
            CombatSystem.setGuard(ws, false);
            golem.discard();
            archer.discard();
            ws.discard();
            clearAround(helper);
        });
    }

    /**
     * A mob's own blow (a zombie's swing, no NOIRM move) meets the laid palm like a ninja's jab: it slides off for the
     * slip's Flow, once; and a late guard in Still Water turns part of the next one aside, as it does a move's.
     */
    @GameTest(template = "empty", batch = "noirm_ws_stone_mob", timeoutTicks = 40)
    public static void aMobsOwnBlowMeetsTheStoneAndTheGlance(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        net.minecraft.world.entity.monster.Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1.5f, 1f, 1.9f);
        ws.setInvulnerable(false);
        face(ws, zombie);
        face(zombie, ws);
        CombatState state = CombatStates.get(ws);
        state.setFlowPosition(WaterStreamStyle.STILL);
        WaterStreamStyle.onMoveStart(ws, state, WaterStreamStyle.STONE);
        float health = ws.getHealth();
        helper.assertFalse(ws.hurt(ws.damageSources().mobAttack(zombie), 3f), "the zombie's swing slides off the laid palm");
        helper.assertTrue(ws.getHealth() == health, "no damage");
        near(helper, WaterStreamStyle.FLOW_SLIP, WaterStreamStyle.flow(state), "the slip's Flow");
        ws.invulnerableTime = 0;
        CombatSystem.setGuard(ws, true);
        helper.runAfterDelay(CombatSystem.parryWindow(ws) + 3, () -> {
            // past the parry window: a plain guard, which Still Water turns partly aside (the bar is armed by the slip)
            float before = WaterStreamStyle.flow(state);
            ws.invulnerableTime = 0;
            float kept = CombatSystem.onIncomingDamage(ws, ws.damageSources().mobAttack(zombie), 4f);
            float plain = 4f * com.noirm.combat.StyleSystem.identityOf(ws).guard().keep() * CombatSystem.guardKept(ws);
            helper.assertTrue(kept < plain - 0.01f, "the glance turns part of it aside: " + kept + " of a plain guard's " + plain);
            helper.assertTrue(WaterStreamStyle.flow(state) > before, "and gives a little Flow");
            CombatSystem.setGuard(ws, false);
            zombie.discard();
            ws.discard();
            clearAround(helper);
        });
    }

    /**
     * A jutsu that names its caster as the source (bug bites, a ninken's fang) from out of reach is a shot, not a blow:
     * parried, it gives the shot's Flow; the caster isn't staggered, turned or answered.
     */
    @GameTest(template = "empty", batch = "noirm_ws_far_jutsu", timeoutTicks = 20)
    public static void aDistantJutsuIsNoRedirect(GameTestHelper helper) {
        openFloor(helper, 0, 0, 2, 7, 3);
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        SparringNinja caster = steady(ninja(helper, "basic", 1.5f, 7.5f));
        ws.setInvulnerable(false);
        face(ws, caster);
        face(caster, ws);
        CombatState state = CombatStates.get(ws);
        helper.assertFalse(CombatSystem.blowInReach(ws.damageSources().indirectMagic(caster, caster), caster, ws), "a jutsu is no blow");
        helper.assertFalse(CombatSystem.blowInReach(ws.damageSources().mobAttack(caster), caster, ws), "nor a swing from 7 blocks");
        SparringNinja close = steady(ninja(helper, "basic", 1.5f, 1.9f));
        helper.assertTrue(CombatSystem.blowInReach(ws.damageSources().mobAttack(close), close, ws), "a swing in reach is a blow");
        CombatSystem.asTechnique(() -> helper.assertFalse(CombatSystem.blowInReach(ws.damageSources().mobAttack(close), close, ws),
                "but a technique dealt through the same source, in reach, is a shot (a tail's lash, a summon's strike)"));
        close.discard();
        CombatSystem.setGuard(ws, true);
        ws.hurt(ws.damageSources().indirectMagic(caster, caster), 1f);
        helper.runAfterDelay(2, () -> {
            near(helper, WaterStreamStyle.FLOW_PROJECTILE, WaterStreamStyle.flow(state), "a shot's Flow, not a Redirect's");
            CombatState theirs = CombatStates.get(caster);
            helper.assertTrue(theirs.phase() != CombatPhase.STAGGER, "the caster isn't staggered from afar");
            helper.assertFalse(theirs.turnedAway(helper.getLevel().getGameTime()), "nor turned");
            helper.assertFalse(WaterStreamStyle.COUNTER.equals(state.moveId()), "and no Redirect Palm swings at the air");
            CombatSystem.setGuard(ws, false);
            caster.discard();
            ws.discard();
            clearAround(helper);
        });
    }

    /**
     * A mob with its own AI (a husk that has been hunting a ninja for a while, so its attack goal is running) stays
     * turned for the whole beat a perfect Redirect gives it, past vanilla's 5-tick control-flag refresh, instead of
     * snapping straight back; then it hunts again.
     */
    @GameTest(template = "empty", batch = "noirm_ws_turned_mob", timeoutTicks = 130)
    public static void aTurnedMobStaysTurned(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        net.minecraft.world.entity.monster.Husk husk = helper.spawn(EntityType.HUSK, 1.5f, 1f, 2.2f);
        face(husk, ws);
        husk.setTarget(ws);
        float[] turned = new float[1];
        helper.runAfterDelay(30, () -> { // hunting for 30 ticks: its goals are running, not waiting to start
            CombatSystem.turnAway(husk, 180f, 20);
            turned[0] = CombatStates.get(husk).turnedYaw();
        });
        for (int at : new int[] {36, 41, 47}) { // across two vanilla flag refreshes
            helper.runAfterDelay(at, () -> helper.assertTrue(Math.abs(Mth.wrapDegrees(husk.getYHeadRot() - turned[0])) < 15f,
                    "still turned, " + (at - 30) + " ticks on: " + husk.getYHeadRot() + " vs " + turned[0]));
        }
        // after the beat its own attack goal runs again at some point (a zombie's attack goal stops whenever its path is
        // done, pressed up against the ninja, and is tried again every 20 ticks, so it is watched over a window)
        // and it faces the ninja again (or presses up against it, where the bearing is undefined) at some point in it
        boolean[] moved = new boolean[1];
        boolean[] faced = new boolean[1];
        for (int at = 60; at <= 108; at++) {
            helper.runAfterDelay(at, () -> {
                moved[0] |= husk.goalSelector.getRunningGoals()
                        .anyMatch(g -> g.getFlags().contains(net.minecraft.world.entity.ai.goal.Goal.Flag.MOVE));
                double dx = ws.getX() - husk.getX(), dz = ws.getZ() - husk.getZ();
                float toward = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90f;
                float off = Math.abs(Mth.wrapDegrees(husk.getYHeadRot() - toward));
                faced[0] |= dx * dx + dz * dz < 0.8 * 0.8 || off < 45f;
            });
        }
        helper.runAfterDelay(110, () -> {
            double dx = ws.getX() - husk.getX(), dz = ws.getZ() - husk.getZ();
            float toward = (float) (Mth.atan2(dz, dx) * Mth.RAD_TO_DEG) - 90f;
            float off = Math.abs(Mth.wrapDegrees(husk.getYHeadRot() - toward));
            // the turn is over: its own goals have the legs and eyes again (its melee attack goal, chasing the ninja)
            helper.assertTrue(moved[0], "its own move goal ran again after the beat");
            helper.assertTrue(husk.getTarget() == ws, "it still hunts the ninja after the beat");
            helper.assertTrue(faced[0], "and faces it again after the beat (never within 45 degrees; now " + off + " off, "
                    + String.format("%.2f", Math.sqrt(dx * dx + dz * dz)) + " blocks away)");
            husk.discard();
            ws.discard();
            clearAround(helper);
        });
    }
}
