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

/**
 * Water Stream Rock Smashing Fist (docs/COMBAT_DESIGN.md "Water Stream"): Flow, the Redirect every parry becomes,
 * many-palm moves, Stone in the Stream, projectiles turned back, Silver Fang's three lessons and the ultimate. Also the
 * last review's Garou leftovers that need a second style to test (a flurry teaches him once, the Mimic copies).
 */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WaterStreamGameTests {
    private static final ResourceLocation WS = WaterStreamStyle.STYLE;
    private static final String SILVER_FANG = "noirm:silver_fang";

    private WaterStreamGameTests() {}

    // ------------------------------------------------------------ data

    /** Four positions, a Flow bar and palm trails; the palm counts and the pull are in the move data; a counter stance. */
    @GameTest(template = "empty")
    public static void waterStreamLoads(GameTestHelper helper) {
        CombatStyle style = CombatData.style(WS);
        helper.assertTrue(style != null && style.flow().isPresent(), "Water Stream is a flow style");
        FlowStyle flow = style.flow().get();
        helper.assertTrue(flow.positions().stream().map(FlowStyle.Position::id).toList()
                .equals(List.of("still", "stream", "torrent", "eddy")), "four positions: " + flow.positions());
        helper.assertTrue("flow".equals(flow.resource()) && "palm".equals(flow.trail().kind()), "a Flow bar and palm trails");
        helper.assertTrue(WaterStreamStyle.COUNTER.equals(style.counterMove()), "every parry answers with the Redirect Palm");
        helper.assertTrue(palms(helper, "flowing_palms") == 5, "Flowing Palms: five palms");
        helper.assertTrue(palms(helper, "rock_smash") == 12 && palms(helper, "rock_smashing_fist") == 12, "the floods: twelve palms");
        helper.assertTrue(palms(helper, "ripple_palm") == 1, "a plain palm is one palm");
        MoveFlow hook = CombatData.move(Noirm.id("water_stream/silver_hook")).flow().orElseThrow();
        helper.assertTrue(hook.pull() > 1f, "the Silver Hook pulls");
        CombatMove ultimate = CombatData.move(WaterStreamStyle.ULTIMATE);
        helper.assertTrue(ultimate.hit().knockback() == 0f,
                "the ultimate's palms don't knock back (it would halve the last palm's push)");
        helper.succeed();
    }

    // ------------------------------------------------------------ palms

    /**
     * Flowing Palms is five blows, not one: each palm hits again (the swing forgets who it hit on each beat). Counted
     * as the game counts them, by the hurt events the target takes, and the target cries out on the first palm only
     * (its hurt sound, heard by the server's sound event, once).
     */
    @GameTest(template = "empty", batch = "noirm_ws_palms", timeoutTicks = 100)
    public static void flowingPalmsLandFiveTimes(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        SparringNinja target = steady(ninja(helper, "basic", 1.5f, 1.7f));
        target.setInvulnerable(false);
        face(ws, target);
        face(target, ws);
        CombatState state = CombatStates.get(ws);
        state.setFlowPosition(WaterStreamStyle.STREAM);
        helper.assertTrue(CombatSystem.requestAttack(ws, AttackInput.LIGHT), "the flurry starts");
        helper.assertTrue(Noirm.id("water_stream/flowing_palms").equals(state.moveId()), "Stream's jab is Flowing Palms: " + state.moveId());
        int[] hits = {0}, cries = {0};
        java.util.function.Consumer<LivingHurtEvent> hurt = e -> {
            if (e.getEntity() == target) {
                hits[0]++;
            }
        };
        java.util.function.Consumer<PlayLevelSoundEvent.AtPosition> sound = e -> {
            // its own cry only: other tests run side by side in this level, and their ninjas cry out too
            if (e.getLevel() == helper.getLevel() && e.getSound() != null && e.getSound().value() == SoundEvents.PLAYER_HURT
                    && e.getPosition().distanceToSqr(target.position()) < 1.0e-2) {
                cries[0]++;
            }
        };
        java.util.function.Consumer<LivingHurtEvent> hurtListener = listen(helper, LivingHurtEvent.class, 100, hurt);
        java.util.function.Consumer<PlayLevelSoundEvent.AtPosition> soundListener = listen(helper, PlayLevelSoundEvent.AtPosition.class, 100, sound);
        helper.succeedWhen(() -> {
            helper.assertTrue(state.phase() != CombatPhase.WINDUP && state.phase() != CombatPhase.ACTIVE, "the flurry is over");
            MinecraftForge.EVENT_BUS.unregister(hurtListener);
            MinecraftForge.EVENT_BUS.unregister(soundListener);
            helper.assertTrue(hits[0] == 5, "five palms landed: " + hits[0]);
            helper.assertTrue(cries[0] == 1, "one cry, on the first palm; the rest land quiet: " + cries[0]);
            helper.assertFalse(target.isSilent(), "and the target isn't left silenced");
            clearAround(helper);
        });
    }

    /** Garou learns from what hits him, but a flurry is one move: five palms count once, the second flurry teaches it. */
    @GameTest(template = "empty", batch = "noirm_ws_garou_watch", timeoutTicks = 200)
    public static void aFlurryTeachesGarouOnce(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        SparringNinja garou = steady(ninja(helper, "garou", 1.5f, 1.7f));
        garou.setInvulnerable(false);
        face(ws, garou);
        face(garou, ws);
        ResourceLocation palms = Noirm.id("water_stream/flowing_palms");
        CombatState state = CombatStates.get(ws);
        CombatState his = CombatStates.get(garou);
        state.setFlowPosition(WaterStreamStyle.STREAM);
        helper.assertTrue(CombatSystem.requestAttack(ws, AttackInput.LIGHT), "the first flurry");
        helper.runAfterDelay(40, () -> {
            helper.assertFalse(GarouMimic.knows(garou, his, palms), "five palms of one flurry are one blow to learn from");
            float hunger = FlowSystem.hooks(garou).resource(his);
            helper.assertTrue(hunger > 0f && hunger <= GarouStyle.HUNGER_HIT_TAKEN + 0.01f,
                    "and one blow's Hunger, not five: " + hunger);
            garou.setHealth(garou.getMaxHealth());
            face(ws, garou);
            state.setFlowPosition(WaterStreamStyle.STREAM);
            state.setFlowString(0);
            helper.assertTrue(CombatSystem.requestAttack(ws, AttackInput.LIGHT), "the second flurry");
        });
        helper.runAfterDelay(80, () -> {
            helper.assertTrue(GarouMimic.knows(garou, his, palms), "the second flurry teaches it (" + GarouStyle.LEARN_HITS + " hits)");
            clearAround(helper);
        });
    }

    /**
     * Garou eats a flood's first palm (it's guardable), but answers with his own blow: Rock Smash is paid for with Flow,
     * so his Eat It can't throw it back (CombatSystem's riposte asks FlowSystem.copyable).
     */
    @GameTest(template = "empty", batch = "noirm_ws_garou_eat", timeoutTicks = 120)
    public static void garouCantThrowAFloodBack(GameTestHelper helper) {
        SparringNinja garou = steady(ninja(helper, "garou", 1.5f, 1.7f));
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        garou.setInvulnerable(false);
        face(ws, garou);
        face(garou, ws);
        CombatState his = CombatStates.get(garou);
        CombatState state = CombatStates.get(ws);
        CombatSystem.setGuard(garou, true);
        garou.setShiftKeyDown(true);
        helper.runAfterDelay(CombatSystem.PARRY_WINDOW + 3, () -> {
            helper.assertTrue(GarouMimic.canEatIt(garou, his), "ready to eat it");
            state.setFlowPosition(WaterStreamStyle.TORRENT);
            WaterStreamStyle.setFlow(ws, 60f);
            face(ws, garou);
            helper.assertTrue(CombatSystem.requestAttack(ws, AttackInput.THIRD), "the flood comes");
            helper.assertTrue(WaterStreamStyle.ROCK_SMASH.equals(state.moveId()), "Rock Smash: " + state.moveId());
        });
        helper.succeedWhen(() -> {
            helper.assertFalse(GarouMimic.canEatIt(garou, his), "he ate a palm");
            helper.assertTrue(his.moveId() != null && !WaterStreamStyle.ROCK_SMASH.equals(his.moveId()),
                    "and answered with his own blow, not the flood: " + his.moveId());
            garou.setShiftKeyDown(false);
            clearAround(helper);
        });
    }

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
     * A fast fighter loses no palms: at double speed a flood crosses two beats some ticks, and both land. Two lanes,
     * normal and double speed, deal the same damage.
     */
    @GameTest(template = "empty", batch = "noirm_ws_fast_palms", timeoutTicks = 120)
    public static void aFastFloodLosesNoPalms(GameTestHelper helper) {
        clearStrays(helper);
        openFloor(helper, 0, 0, 4, 3, 3);
        SparringNinja slow = steady(ninja(helper, "water_stream", 0.5f, 0.5f));
        SparringNinja fast = steady(ninja(helper, "water_stream", 3.5f, 0.5f));
        SparringNinja a = steady(ninja(helper, "basic", 0.5f, 1.7f));
        SparringNinja b = steady(ninja(helper, "basic", 3.5f, 1.7f));
        SparringNinja[] fighters = {slow, fast}, targets = {a, b};
        float[] start = new float[2];
        for (int i = 0; i < 2; i++) {
            targets[i].setInvulnerable(false);
            face(fighters[i], targets[i]);
            start[i] = targets[i].getHealth();
            CombatState state = CombatStates.get(fighters[i]);
            state.setFlowPosition(WaterStreamStyle.TORRENT);
            WaterStreamStyle.setFlow(fighters[i], 60f);
        }
        CombatStates.get(fast).setTimeScale(2f, 100);
        for (int i = 0; i < 2; i++) {
            helper.assertTrue(CombatSystem.requestAttack(fighters[i], AttackInput.THIRD)
                    && WaterStreamStyle.ROCK_SMASH.equals(CombatStates.get(fighters[i]).moveId()), "Rock Smash " + i);
        }
        helper.runAfterDelay(60, () -> {
            float normal = start[0] - a.getHealth(), quick = start[1] - b.getHealth();
            helper.assertTrue(normal > 0f, "the normal flood landed: " + normal);
            helper.assertTrue(Math.abs(quick - normal) < normal * 0.1f, "double speed, the same palms: " + quick + " vs " + normal);
            clearAround(helper);
        });
    }

    /** The palms are an even beat apart, and the last waits its gather: Rock Smash's beats, from its data. */
    @GameTest(template = "empty")
    public static void theLastPalmWaitsItsGather(GameTestHelper helper) {
        CombatMove move = CombatData.move(WaterStreamStyle.ROCK_SMASH);
        MoveFlow flow = move.flow().orElseThrow();
        int active = move.timing().active(), palms = flow.palms(), gather = flow.lastGather();
        helper.assertTrue(palms == 12 && gather >= 3, "twelve palms and a gather: " + palms + ", " + gather);
        float beat = (active - gather) / (float) palms;
        int last = -1;
        for (float t = 0.1f; t <= active; t += 0.1f) {
            int b = flow.beatAt(t, active);
            helper.assertTrue(b >= last && b <= palms - 1, "beats only go forward: " + b + " at " + t);
            last = b;
        }
        helper.assertTrue(last == palms - 1, "the last palm lands");
        float lastAt = (palms - 1) * beat + gather;
        helper.assertTrue(flow.beatAt(lastAt - 0.2f, active) == palms - 2, "the gather: still the eleventh palm just before");
        helper.assertTrue(flow.beatAt(lastAt + 0.2f, active) == palms - 1, "then the last");
        helper.assertTrue(flow.beatAt(beat * 3 + 0.1f, active) == 3, "an even beat before it");
        // the animation agrees: its strike marker is the first palm (CombatRebuildGameTests checks the timing)
        helper.succeed();
    }

    /** The Silver Hook draws them in: the target ends closer than it stood. */
    @GameTest(template = "empty", batch = "noirm_ws_pull", timeoutTicks = 100)
    public static void theSilverHookPulls(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.2f));
        SparringNinja target = steady(ninja(helper, "basic", 1.5f, 2.6f));
        target.setInvulnerable(false);
        face(ws, target);
        CombatState state = CombatStates.get(ws);
        state.setFlowPosition(WaterStreamStyle.STREAM);
        helper.assertTrue(CombatSystem.requestAttack(ws, AttackInput.THIRD), "the hook");
        helper.assertTrue(Noirm.id("water_stream/silver_hook").equals(state.moveId()), "Stream's third slot: " + state.moveId());
        double start = ws.distanceTo(target);
        helper.succeedWhen(() -> {
            helper.assertTrue(ws.distanceTo(target) < start - 0.3, "pulled in: " + start + " -> " + ws.distanceTo(target));
            clearAround(helper);
        });
    }

    // ------------------------------------------------------------ the Redirect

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
    @GameTest(template = "empty", batch = "noirm_ws_redirect_numbers")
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
        Vec3 push = academy.getDeltaMovement();
        double along = Math.sqrt(WaterStreamStyle.STUMBLE * WaterStreamStyle.STUMBLE + WaterStreamStyle.STUMBLE_SIDE * WaterStreamStyle.STUMBLE_SIDE);
        helper.assertTrue(Math.abs(push.horizontalDistance() - along) < 0.02, "they stumble on past: " + push);
        helper.assertTrue(theirs.posture() - posture >= WaterStreamStyle.PERFECT_POSTURE - 0.01f, "a perfect one costs them balance");
        near(helper, WaterStreamStyle.PERFECT_TURN, Mth.wrapDegrees(academy.getYRot() - yaw), "and turns them, back to you");
        // a second Redirect from Eddy isn't armed: just the Redirect's own Flow
        WaterStreamStyle.redirect(ws, state, academy, theirs, false);
        near(helper, expected + WaterStreamStyle.FLOW_REDIRECT, WaterStreamStyle.flow(state), "an Eddy Redirect adds only its own");
        academy.discard();
        ws.discard();
        clearAround(helper);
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
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(Math.abs(Mth.wrapDegrees(academy.getYRot() - turned)) < 20f,
                    "still turned away five ticks on: " + academy.getYRot() + " vs " + turned);
            helper.assertTrue(Math.abs(Mth.wrapDegrees(academy.getYHeadRot() - turned)) < 20f,
                    "its head too: " + academy.getYHeadRot() + " vs " + turned);
            helper.assertTrue(academy.getTarget() == ws, "and it still means to fight you");
        });
        helper.runAfterDelay(WaterStreamStyle.TURN_HOLD_TICKS + 2, () -> {
            helper.assertFalse(CombatStates.get(academy).turnedAway(helper.getLevel().getGameTime()), "the beat is over");
            academy.discard();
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
        float blow = CombatSystem.blowForce(academy, theirs, ws); // the whole blow, from their side
        helper.assertTrue(blow >= CombatData.move(theirs.moveId()).hit().damage(), "at least the move's own damage: " + blow);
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

    /** Still Water widens the parry window; Eddy's moves and the counter hit harder. */
    @GameTest(template = "empty")
    public static void stillWaterAndEddyNumbers(GameTestHelper helper) {
        SparringNinja ws = ninja(helper, "water_stream", 0.5f, 0.5f);
        SparringNinja other = ninja(helper, "basic", 2.5f, 2.5f);
        CombatState state = CombatStates.get(ws);
        state.setFlowPosition(WaterStreamStyle.STILL);
        int still = FlowSystem.parryBonus(ws, other);
        state.setFlowPosition(WaterStreamStyle.STREAM);
        int stream = FlowSystem.parryBonus(ws, other);
        helper.assertTrue(still - stream == WaterStreamStyle.ARMED_PARRY_BONUS, "Still Water: +" + WaterStreamStyle.ARMED_PARRY_BONUS
                + " parry ticks (" + still + " vs " + stream + ")");
        near(helper, WaterStreamStyle.EDDY_DAMAGE, WaterStreamStyle.damageMultiplier(ws, state, WaterStreamStyle.COUNTER), "the counter");
        near(helper, WaterStreamStyle.EDDY_DAMAGE, WaterStreamStyle.damageMultiplier(ws, state, Noirm.id("water_stream/side_palm")), "an Eddy move");
        near(helper, 1f, WaterStreamStyle.damageMultiplier(ws, state, WaterStreamStyle.RIPPLE_PALM), "a Still Water move");
        near(helper, 1f, WaterStreamStyle.damageMultiplier(other, CombatStates.get(other), WaterStreamStyle.COUNTER), "another style");
        ws.discard();
        other.discard();
        helper.succeed();
    }

    /**
     * Standing calm in Still Water fills the bar a little each second, but only between blows traded with a real
     * opponent: a lone fighter whose bar was set (a fight with nobody in it) gains nothing.
     */
    @GameTest(template = "empty", batch = "noirm_ws_still", timeoutTicks = 100)
    public static void stillWaterFillsTheBar(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        SparringNinja foe = steady(ninja(helper, "water_stream", 1.5f, 1.9f));
        SparringNinja alone = steady(ninja(helper, "water_stream", 0.5f, 2.6f)); // behind the foe, out of the jab
        ws.setInvulnerable(false);
        face(ws, foe);
        face(foe, ws);
        CombatState state = CombatStates.get(ws);
        CombatState lone = CombatStates.get(alone);
        helper.assertTrue(WaterStreamStyle.flow(state) == 0f, "no fight, no bar");
        WaterStreamStyle.setFlow(alone, 0f); // a fight with nobody in it
        helper.assertTrue(CombatSystem.requestAttack(foe, AttackInput.LIGHT), "a jab comes: the blow that starts the fight");
        helper.succeedWhen(() -> {
            helper.assertTrue(FlowSystem.partner(ws, state) == foe, "the jab made them partners");
            helper.assertTrue(WaterStreamStyle.flow(state) >= WaterStreamStyle.FLOW_STILL, "a calm second after the blow: " + WaterStreamStyle.flow(state) + " (" + state.phase() + ")");
            helper.assertTrue(WaterStreamStyle.flow(lone) == 0f, "calm alone fills nothing: " + WaterStreamStyle.flow(lone));
            clearAround(helper);
        });
    }

    // ------------------------------------------------------------ Stone in the Stream, projectiles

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

    // ------------------------------------------------------------ Silver Fang's lessons

    /** Without the lessons a player throws the plain palms; each lesson opens its move, the ultimate needs a full bar. */
    @GameTest(template = "empty")
    public static void lessonsOpenTheMoves(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        StyleSystem.grant(player, WS);
        helper.assertTrue(StyleSystem.choose(player, WS), "Water Stream chosen");
        ShinobiData data = ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
        CombatState state = CombatStates.get(player);
        FlowStyle flow = FlowSystem.flowOf(player);
        FlowStyle.Position still = flow.position(WaterStreamStyle.STILL);
        FlowStyle.Position torrent = flow.position(WaterStreamStyle.TORRENT);
        same(helper, WaterStreamStyle.RIPPLE_PALM, WaterStreamStyle.deckOverride(player, state, still, "third"), "no stone lesson: a plain palm");
        same(helper, WaterStreamStyle.TORRENT_PALM, WaterStreamStyle.deckOverride(player, state, torrent, "third"), "no Rock Smash lesson");
        same(helper, WaterStreamStyle.CRASHING_CURRENT, WaterStreamStyle.finisherOverride(player, state, torrent), "Torrent's finisher before Rock Smash");
        data.masters().learn(SILVER_FANG, "stone_in_the_stream");
        same(helper, null, WaterStreamStyle.deckOverride(player, state, still, "third"), "the stone, learned");
        data.masters().learn(SILVER_FANG, "rock_smash");
        same(helper, WaterStreamStyle.TORRENT_PALM, WaterStreamStyle.deckOverride(player, state, torrent, "third"), "learned, but no Flow for it");
        WaterStreamStyle.setFlow(player, 60f);
        same(helper, null, WaterStreamStyle.deckOverride(player, state, torrent, "third"), "learned, and 50 Flow in the bar");
        same(helper, null, WaterStreamStyle.finisherOverride(player, state, torrent), "Riverbed, now Rock Smash is taught");
        state.setFlowString(3);
        WaterStreamStyle.onMoveStart(player, state, WaterStreamStyle.ROCK_SMASH);
        near(helper, 10f, WaterStreamStyle.flow(state), "Rock Smash costs 50");
        helper.assertTrue(state.flowString() == 2, "and doesn't use up a hit of the string");
        WaterStreamStyle.setFlow(player, WaterStreamStyle.FLOW_MAX);
        helper.assertFalse(WaterStreamStyle.ultimateReady(player, state), "a full bar alone isn't the ultimate");
        data.masters().learn(SILVER_FANG, "rock_smashing_fist");
        same(helper, WaterStreamStyle.ULTIMATE, WaterStreamStyle.finisherOverride(player, state, still), "the third lesson and a full bar");
        same(helper, WaterStreamStyle.ULTIMATE, WaterStreamStyle.finisherOverride(player, state, torrent), "from any position");
        same(helper, WaterStreamStyle.TORRENT_PALM, WaterStreamStyle.deckOverride(player, state, torrent, "third"),
                "a full bar is kept for the ultimate: Rock Smash waits");
        WaterStreamStyle.onMoveStart(player, state, WaterStreamStyle.ULTIMATE);
        helper.assertTrue(WaterStreamStyle.flow(state) == 0f, "the ultimate empties the bar");
        WaterStreamStyle.HOOKS.everyTick(player, state, player.level().getGameTime());
        near(helper, WaterStreamStyle.FLOW_MAX, WaterStreamStyle.flow(state), "a flood that never touched anyone gives its Flow back");
        helper.assertTrue(MasterPerks.has(player, WaterStreamStyle.PERK_ULTIMATE), "Silver Fang's lessons are perks");
        helper.succeed();
    }

    /**
     * The ultimate's last palm breaks their posture outright and holds the world for its hitstop; then the flood
     * carries them off (about 14 blocks), less by their knockback resistance. A wall right behind them is a slam at
     * once; a wall met in flight is a slam too. Four lanes side by side down an open floor (the arena is underground).
     */
    @GameTest(template = "empty", batch = "noirm_ws_ultimate", timeoutTicks = 100)
    public static void theLastPalmCarriesThemAway(GameTestHelper helper) {
        clearStrays(helper);
        openFloor(helper, 0, 0, 7, 20, 3);
        // lanes along +z: free (x 0.5), half resistance (x 2.5), a wall in flight at z 7 (x 4.5), a wall right behind (x 6.5)
        float[] lanes = {0.5f, 2.5f, 4.5f, 6.5f};
        SparringNinja[] ws = new SparringNinja[4], target = new SparringNinja[4];
        for (int i = 0; i < 4; i++) {
            ws[i] = steady(ninja(helper, "water_stream", lanes[i], 0.5f));
            target[i] = steady(ninja(helper, "basic", lanes[i], 1.7f));
            target[i].setInvulnerable(false);
            face(ws[i], target[i]);
        }
        target[1].getAttribute(Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0.5);
        for (int y = 1; y <= 3; y++) {
            helper.setBlock(new BlockPos(4, y, 7), Blocks.STONE);
            helper.setBlock(new BlockPos(6, y, 2), Blocks.STONE);
        }
        double[] startZ = new double[4];
        float[] health = new float[4];
        for (int i = 0; i < 4; i++) {
            startZ[i] = target[i].getZ();
            health[i] = target[i].getHealth();
            WaterStreamStyle.ultimateLastPalm(ws[i], CombatStates.get(ws[i]), target[i], CombatStates.get(target[i]), 2f);
        }
        CombatState theirs = CombatStates.get(target[0]);
        helper.assertTrue(theirs.phase() == CombatPhase.STAGGER, "their balance broken");
        helper.assertTrue(CombatStates.get(ws[0]).hitstop() >= WaterStreamStyle.ULTIMATE_HITSTOP, "the world holds on the last palm");
        helper.assertTrue(WaterStreamStyle.launching(ws[0]) && !WaterStreamStyle.launching(ws[3]), "the free one is in the flood's hands");
        helper.assertTrue(target[3].getHealth() < health[3], "a wall right behind: slammed into it at once");
        helper.runAfterDelay(WaterStreamStyle.ULTIMATE_HITSTOP - 1, () -> helper.assertTrue(
                Math.abs(target[0].getZ() - startZ[0]) < 0.3, "held still through the hitstop: " + (target[0].getZ() - startZ[0])));
        helper.runAfterDelay(WaterStreamStyle.ULTIMATE_HITSTOP + WaterStreamStyle.LAUNCH_TICKS, () -> {
            double free = target[0].getZ() - startZ[0], resisted = target[1].getZ() - startZ[1];
            helper.assertTrue(free > 9.0, "the flood carried them far (about 14 blocks): " + free);
            helper.assertTrue(resisted < free * 0.7 && resisted > 2.0, "half the push at half resistance: " + resisted + " vs " + free);
            helper.assertTrue(target[2].getZ() < helper.absolutePos(new BlockPos(4, 1, 7)).getZ() + 0.01,
                    "the wall in flight stopped them: " + target[2].getZ());
            helper.assertTrue(target[2].getHealth() < health[2], "and they were slammed into it");
            for (int i = 0; i < 4; i++) {
                target[i].discard();
                ws[i].discard();
            }
            clearAround(helper);
        });
    }

    /** The last palm's arc can catch two: each one it strikes is held, then carried off (not only the last one). */
    @GameTest(template = "empty", batch = "noirm_ws_ultimate_two", timeoutTicks = 100)
    public static void theLastPalmCarriesEveryoneItStrikes(GameTestHelper helper) {
        clearStrays(helper);
        openFloor(helper, 0, 0, 7, 20, 3);
        SparringNinja ws = steady(ninja(helper, "water_stream", 3.5f, 0.5f));
        SparringNinja left = steady(ninja(helper, "basic", 3.3f, 1.9f));
        SparringNinja right = steady(ninja(helper, "basic", 3.7f, 1.9f));
        double[] startZ = {left.getZ(), right.getZ()};
        for (SparringNinja target : new SparringNinja[]{left, right}) {
            target.setInvulnerable(false);
            WaterStreamStyle.ultimateLastPalm(ws, CombatStates.get(ws), target, CombatStates.get(target), 2f);
        }
        helper.assertTrue(WaterStreamStyle.launchCount(ws) == 2, "both in the flood's hands: " + WaterStreamStyle.launchCount(ws));
        helper.runAfterDelay(WaterStreamStyle.ULTIMATE_HITSTOP + WaterStreamStyle.LAUNCH_TICKS, () -> {
            double a = left.getZ() - startZ[0], b = right.getZ() - startZ[1];
            helper.assertTrue(a > 8.0 && b > 8.0, "both carried far: " + a + " and " + b);
            left.discard();
            right.discard();
            ws.discard();
            clearAround(helper);
        });
    }

    /**
     * A flood counts once on the first palm that touches each target, not on its first palm: a target that steps in
     * after the opener missed still feeds Garou's Hunger once.
     */
    @GameTest(template = "empty", batch = "noirm_ws_missed_opener", timeoutTicks = 100)
    public static void aMissedOpenerStillCountsOnce(GameTestHelper helper) {
        clearStrays(helper);
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        SparringNinja garou = steady(ninja(helper, "garou", 2.6f, 0.5f)); // beside, out of the palms' reach
        garou.setInvulnerable(false);
        ws.setYRot(0f);
        ws.setYHeadRot(0f);
        ws.setYBodyRot(0f);
        CombatState state = CombatStates.get(ws);
        CombatState his = CombatStates.get(garou);
        state.setFlowPosition(WaterStreamStyle.STREAM);
        helper.assertTrue(CombatSystem.requestAttack(ws, AttackInput.LIGHT), "Flowing Palms");
        boolean[] stepped = {false};
        float[] health = {garou.getHealth()};
        helper.onEachTick(() -> {
            if (!stepped[0] && state.phase() == CombatPhase.ACTIVE && state.palmBeat() >= 2) {
                stepped[0] = true;
                BlockPos front = helper.absolutePos(new BlockPos(1, 1, 1));
                garou.teleportTo(front.getX() + 0.5, garou.getY(), front.getZ() + 0.7);
                face(garou, ws);
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(stepped[0] && state.phase() != CombatPhase.ACTIVE, "the flood ran on past the opener");
            helper.assertTrue(garou.getHealth() < health[0], "the later palms landed");
            float hunger = FlowSystem.hooks(garou).resource(his);
            helper.assertTrue(hunger > 0f && hunger <= GarouStyle.HUNGER_HIT_TAKEN + 0.01f,
                    "one blow's Hunger, though the opener missed him: " + hunger);
            garou.discard();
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

    /** Only the ultimate's last palm breaks a guard; the eleven before it don't. */
    @GameTest(template = "empty")
    public static void theLastPalmBreaksAGuard(GameTestHelper helper) {
        SparringNinja ws = ninja(helper, "water_stream", 1.5f, 1.5f);
        CombatState state = CombatStates.get(ws);
        state.setPalmBeat(10);
        helper.assertFalse(WaterStreamStyle.HOOKS.breaksGuard(ws, state, WaterStreamStyle.ULTIMATE), "the eleventh palm doesn't");
        state.setPalmBeat(11);
        helper.assertTrue(WaterStreamStyle.HOOKS.breaksGuard(ws, state, WaterStreamStyle.ULTIMATE), "the twelfth breaks any guard");
        helper.assertFalse(WaterStreamStyle.HOOKS.breaksGuard(ws, state, WaterStreamStyle.ROCK_SMASH), "Rock Smash's doesn't");
        state.setPalmBeat(0);
        helper.assertTrue(!WaterStreamStyle.HOOKS.copyable(WaterStreamStyle.ULTIMATE) && !WaterStreamStyle.HOOKS.copyable(WaterStreamStyle.ROCK_SMASH)
                && !WaterStreamStyle.HOOKS.copyable(WaterStreamStyle.STONE) && WaterStreamStyle.HOOKS.copyable(WaterStreamStyle.RIPPLE_PALM),
                "the floods and the Stone are Water Stream's alone (Mimic and Eat It can't copy them)");
        ws.discard();
        helper.succeed();
    }

    /**
     * The ultimate through real presses: a full bar, a string of palms, and the finisher press is the Rock Smashing
     * Fist. The bar empties, twelve palms land, the last carries them off.
     */
    @GameTest(template = "empty", batch = "noirm_ws_ultimate_real", timeoutTicks = 300)
    public static void theUltimateFromRealPresses(GameTestHelper helper) {
        clearStrays(helper);
        openFloor(helper, 0, 0, 2, 20, 3); // the flood carries them far down +z (the arena is underground)
        SparringNinja ws = steady(ninja(helper, "water_stream", 0.5f, 0.5f));
        // beside the swing (out of its arc) while the string builds, so the jabs don't knock it away
        SparringNinja target = steady(ninja(helper, "basic", 2.5f, 0.5f));
        target.setInvulnerable(false);
        ws.setYRot(0f);
        ws.setYHeadRot(0f);
        ws.setYBodyRot(0f);
        CombatState state = CombatStates.get(ws);
        WaterStreamStyle.setFlow(ws, WaterStreamStyle.FLOW_MAX);
        boolean[] started = {false};
        int[] hits = {0};
        float[] last = {target.getHealth()};
        double[] startZ = {0};
        helper.onEachTick(() -> {
            if (!started[0]) {
                CombatSystem.requestAttack(ws, AttackInput.LIGHT);
                if (WaterStreamStyle.ULTIMATE.equals(state.moveId()) && state.phase() == CombatPhase.WINDUP) {
                    started[0] = true;
                    target.teleportTo(helper.absolutePos(new BlockPos(0, 1, 1)).getX() + 0.5,
                            target.getY(), helper.absolutePos(new BlockPos(0, 1, 1)).getZ() + 0.6);
                    face(target, ws);
                    startZ[0] = target.getZ();
                }
            } else {
                if (target.getHealth() < last[0] - 1.0e-3f) {
                    hits[0]++;
                }
                last[0] = target.getHealth();
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(started[0], "the string's last press threw the Rock Smashing Fist");
            helper.assertTrue(WaterStreamStyle.flow(state) < WaterStreamStyle.FLOW_MAX, "the bar emptied");
            helper.assertTrue(hits[0] >= 12, "twelve palms landed: " + hits[0]);
            helper.assertTrue(target.getZ() - startZ[0] > 9.0, "the last carried them far: " + (target.getZ() - startZ[0]));
            target.discard();
            clearAround(helper);
        });
    }

    // ------------------------------------------------------------ Garou's Mimic (the last review's leftovers)

    /** The Mimic slots follow a move learned this very tick (the cache is keyed by value, not by a hash). */
    @GameTest(template = "empty")
    public static void mimicFollowsNewMoves(GameTestHelper helper) {
        SparringNinja garou = ninja(helper, "garou", 1.5f, 1.5f);
        CombatState state = CombatStates.get(garou);
        ResourceLocation jab = Noirm.id("basic/jab"), hook = Noirm.id("basic/hook");
        GarouMimic.learn(garou, state, jab);
        helper.assertTrue(GarouMimic.mimicMoves(garou, state).contains(jab), "the jab in Mimic");
        GarouMimic.learn(garou, state, hook);
        List<ResourceLocation> slots = GarouMimic.mimicMoves(garou, state);
        helper.assertTrue(slots.contains(jab) && slots.contains(hook), "the same tick, the hook too: " + slots);
        garou.discard();
        helper.succeed();
    }

    /** Mimic copies a fist fighter's stance, never a sword stance onto empty hands. */
    @GameTest(template = "empty", batch = "noirm_ws_mimic_stance", timeoutTicks = 100)
    public static void mimicCopiesOnlyBareHandedStances(GameTestHelper helper) {
        SparringNinja garou = steady(ninja(helper, "garou", 1.5f, 1.9f));
        SparringNinja academy = steady(ninja(helper, "basic", 1.5f, 0.5f));
        garou.setInvulnerable(false);
        face(academy, garou);
        face(garou, academy);
        CombatState state = CombatStates.get(garou);
        CombatState theirs = CombatStates.get(academy);
        helper.assertTrue(CombatSystem.requestAttack(academy, AttackInput.LIGHT), "a jab makes them partners");
        boolean[] armed = {false};
        helper.succeedWhen(() -> {
            if (!armed[0]) {
                ResourceLocation copied = GarouMimic.mimicStance(garou, state);
                helper.assertTrue(copied != null && copied.equals(theirs.stanceAnimation()), "a bare-handed stance is copied: " + copied);
                academy.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
                armed[0] = true;
            }
            helper.assertTrue(GarouMimic.mimicStance(garou, state) == null, "a sword stance isn't");
            clearAround(helper);
        });
    }

    // ------------------------------------------------------------ helpers

    private static int palms(GameTestHelper helper, String move) {
        CombatMove m = CombatData.move(Noirm.id("water_stream/" + move));
        helper.assertTrue(m != null && m.flow().isPresent(), move + " is a flow move");
        return m.flow().get().palms();
    }

    private static Arrow arrow(GameTestHelper helper, SparringNinja at, SparringNinja archer) {
        Arrow arrow = new Arrow(EntityType.ARROW, helper.getLevel());
        arrow.setOwner(archer);
        double dz = Math.signum(archer.getZ() - at.getZ());
        double dx = Math.signum(archer.getX() - at.getX());
        arrow.setPos(at.getX() + dx * 0.8, at.getY() + 1.2, at.getZ() + dz * 0.8);
        arrow.setDeltaMovement(new Vec3(-dx * 1.5, 0, -dz * 1.5));
        return arrow;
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
     * A Water Stream NPC fighting for real (its own fight goal) takes the calm between blows: struck once, it stands
     * its ground in Still Water until it has taken a calm second's Flow, instead of pressing straight back in.
     */
    @GameTest(template = "empty", batch = "noirm_ws_npc_calm", timeoutTicks = 120)
    public static void aWaterStreamNinjaTakesTheCalm(GameTestHelper helper) {
        SparringNinja ws = steady(fighter(helper, "water_stream", 1.5f, 0.5f));
        SparringNinja foe = steady(ninja(helper, "water_stream", 1.5f, 1.9f));
        ws.setInvulnerable(false);
        face(ws, foe);
        face(foe, ws);
        ws.setTarget(foe); // its fight goal runs: it would press in, if the calm didn't hold it
        CombatState state = CombatStates.get(ws);
        helper.assertTrue(CombatSystem.requestAttack(foe, AttackInput.LIGHT), "the blow that starts the fight");
        for (int delay : new int[] {35, 70}) {
            helper.runAfterDelay(delay, () -> {
                face(foe, ws);
                CombatSystem.requestAttack(foe, AttackInput.LIGHT); // and more blows, as a fight has (it may be busy: fine)
            });
        }
        helper.succeedWhen(() -> {
            helper.assertTrue(ws.getTarget() == foe, "it is still fighting");
            helper.assertTrue(WaterStreamStyle.flow(state) >= WaterStreamStyle.FLOW_STILL,
                    "it took a calm second: " + WaterStreamStyle.flow(state) + " (" + state.phase() + ", " + state.flowPosition() + ")");
            clearAround(helper);
        });
    }

    /**
     * A player hit by a flood's later palm doesn't cry out for anyone to hear (a player's cry ignores setSilent, so
     * the cry is muted by what plays where, not by the victim's silence). Only the cry: another sound at their spot
     * still plays, an ordinary hit's cry plays, and a later palm that kills is heard dying.
     */
    @GameTest(template = "empty", batch = "noirm_ws_quiet_player", timeoutTicks = 40)
    public static void aLaterPalmOnAPlayerIsQuiet(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        player.moveTo(helper.absoluteVec(new Vec3(1.5, 2, 1.5)));
        int[] cries = {0}, other = {0}, deaths = {0};
        java.util.function.Consumer<PlayLevelSoundEvent.AtPosition> sound = e -> {
            if (e.getLevel() != helper.getLevel() || e.getSound() == null || e.getPosition().distanceToSqr(player.position()) >= 1.0e-2) {
                return; // another test's sound
            }
            if (e.getSound().value() == SoundEvents.PLAYER_HURT) {
                cries[0]++;
            } else if (e.getSound().value() == SoundEvents.PLAYER_DEATH) {
                deaths[0]++;
            } else if (e.getSound().value() == SoundEvents.PLAYER_ATTACK_STRONG) {
                other[0]++;
            }
        };
        java.util.function.Consumer<PlayLevelSoundEvent.AtPosition> listener = listen(helper, PlayLevelSoundEvent.AtPosition.class, 40, sound);
        try {
            float full = player.getHealth();
            helper.assertTrue(player.hurt(player.damageSources().generic(), 1f), "an ordinary blow lands");
            helper.assertTrue(cries[0] == 1, "and is heard: " + cries[0]);
            player.invulnerableTime = 0;
            boolean landed = QuietPalms.quietly(player, player.damageSources().generic(), () -> {
                helper.getLevel().playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.PLAYER_ATTACK_STRONG,
                        net.minecraft.sounds.SoundSource.PLAYERS, 1f, 1f); // the blow's own sound, at the same spot
                return player.hurt(player.damageSources().generic(), 1f);
            });
            helper.assertTrue(landed, "a later palm lands");
            helper.assertTrue(player.getHealth() < full - 1.5f, "both took health: " + player.getHealth());
            helper.assertTrue(cries[0] == 1, "the later palm is quiet: " + cries[0]);
            helper.assertTrue(other[0] == 1, "but only the cry is muted: the blow's own sound played " + other[0]);
            helper.assertFalse(QuietPalms.muted(helper.getLevel(), player.position(), SoundEvents.PLAYER_HURT), "and nothing stays muted after it");
            player.invulnerableTime = 0;
            player.setHealth(1f);
            QuietPalms.quietly(player, player.damageSources().generic(), () -> player.hurt(player.damageSources().generic(), 5f));
            helper.assertTrue(player.isDeadOrDying(), "a later palm that kills");
            helper.assertTrue(deaths[0] == 1, "is heard dying: " + deaths[0]);
        } finally {
            MinecraftForge.EVENT_BUS.unregister(listener);
        }
        helper.succeed();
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
     * A real perfect Redirect, from a guard raised in the last tick before the blow: the bar fills with the perfect
     * share, the attacker is turned away and held, and the Redirect Palm lands on their back.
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
        helper.assertTrue(CombatSystem.requestAttack(academy, AttackInput.LIGHT), "the jab comes");
        boolean[] raised = {false}, turned = {false}, carried = {true};
        helper.succeedWhen(() -> {
            if (!raised[0] && theirs.phase() == CombatPhase.WINDUP && theirs.phaseLength() - theirs.phaseTime() <= 1.01f) {
                raised[0] = true;
                CombatSystem.setGuard(ws, true); // the last tick before it lands: perfect
            }
            turned[0] |= theirs.turnedAway(helper.getLevel().getGameTime());
            if (WaterStreamStyle.COUNTER.equals(state.moveId()) && state.phase() != CombatPhase.IDLE) {
                carried[0] &= WaterStreamStyle.turnedForce(ws, state) >= 1f; // a turned jab never comes back weaker than nothing turned
            }
            float perfect = WaterStreamStyle.FLOW_REDIRECT + WaterStreamStyle.FLOW_ARMED + WaterStreamStyle.FLOW_PERFECT;
            helper.assertTrue(WaterStreamStyle.flow(state) >= perfect, "a perfect Redirect fills " + perfect + ": " + WaterStreamStyle.flow(state));
            helper.assertTrue(turned[0], "and turns them away, held");
            helper.assertTrue(academy.getHealth() < health, "the Redirect Palm landed");
            helper.assertTrue(carried[0], "the turned jab came back no weaker than nothing turned");
            helper.assertTrue(ws.getHealth() == ws.getMaxHealth(), "the jab took nothing");
            helper.assertTrue(state.phase() == CombatPhase.IDLE, "the Redirect Palm is over");
            WaterStreamStyle.onMoveStart(ws, state, WaterStreamStyle.COUNTER); // a second Redirect Palm
            near(helper, WaterStreamStyle.EDDY_DAMAGE, WaterStreamStyle.damageMultiplier(ws, state, WaterStreamStyle.COUNTER),
                    "one answer: a second Redirect Palm carries nothing turned");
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

    /** A ninja with its own will (goals running): for the tests of how an NPC fights, not only what a blow does. */
    private static SparringNinja fighter(GameTestHelper helper, String style, float x, float z) {
        floor(helper);
        SparringNinja ninja = helper.spawn(NoirmEntities.SPARRING_NINJA.get(), x, 1f, z);
        ninja.setCombatStyle(Noirm.id(style));
        ninja.joinClan(TestClans.PLAIN);
        return ninja;
    }

    private static SparringNinja ninja(GameTestHelper helper, String style, float x, float z) {
        floor(helper);
        SparringNinja ninja = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), x, 1f, z);
        ninja.setCombatStyle(Noirm.id(style));
        ninja.joinClan(TestClans.PLAIN);
        return ninja;
    }

    private static void same(GameTestHelper helper, ResourceLocation expected, ResourceLocation actual, String what) {
        helper.assertTrue(java.util.Objects.equals(expected, actual), what + ": expected " + expected + ", got " + actual);
    }

    private static void near(GameTestHelper helper, float expected, float actual, String what) {
        helper.assertTrue(Math.abs(expected - actual) < 1.0e-3f, what + ": expected " + expected + ", got " + actual);
    }
}
