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
import com.noirm.combat.MoveFlow;
import com.noirm.combat.StyleSystem;
import com.noirm.combat.WaterStreamStyle;
import com.noirm.entity.SparringNinja;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;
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

    /** Flowing Palms is five blows, not one: each palm hits again (the swing forgets who it hit on each beat). */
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
        float[] last = {target.getHealth()};
        int[] hits = {0};
        helper.succeedWhen(() -> {
            if (target.getHealth() < last[0] - 1.0e-3f) {
                hits[0]++;
            }
            last[0] = target.getHealth();
            helper.assertTrue(state.phase() != CombatPhase.WINDUP && state.phase() != CombatPhase.ACTIVE, "the flurry is over");
            helper.assertTrue(hits[0] == 5, "five palms landed: " + hits[0]);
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
            helper.assertTrue(hunger > 0f && hunger <= com.noirm.combat.GarouStyle.HUNGER_HIT_TAKEN + 0.01f,
                    "and one blow's Hunger, not five: " + hunger);
            garou.setHealth(garou.getMaxHealth());
            face(ws, garou);
            state.setFlowPosition(WaterStreamStyle.STREAM);
            state.setFlowString(0);
            helper.assertTrue(CombatSystem.requestAttack(ws, AttackInput.LIGHT), "the second flurry");
        });
        helper.runAfterDelay(80, () -> {
            helper.assertTrue(GarouMimic.knows(garou, his, palms), "the second flurry teaches it (" + com.noirm.combat.GarouStyle.LEARN_HITS + " hits)");
            clearAround(helper);
        });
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

    /** Standing calm in Still Water fills the bar a little each second (only in a fight). */
    @GameTest(template = "empty", batch = "noirm_ws_still", timeoutTicks = 100)
    public static void stillWaterFillsTheBar(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 1.5f));
        CombatState state = CombatStates.get(ws);
        helper.assertTrue(WaterStreamStyle.flow(state) == 0f, "no fight, no bar");
        WaterStreamStyle.setFlow(ws, 0f); // starts a fight
        helper.succeedWhen(() -> {
            helper.assertTrue(WaterStreamStyle.flow(state) >= 2 * WaterStreamStyle.FLOW_STILL, "two calm seconds: " + WaterStreamStyle.flow(state));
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
        helper.assertTrue(WaterStreamStyle.turnsBack(ws, arrow), "raised just now: it goes back");
        WaterStreamStyle.turnBack(ws, arrow);
        helper.assertTrue(arrow.getDeltaMovement().z > 0, "it flies back toward the archer: " + arrow.getDeltaMovement());
        helper.assertTrue(arrow.getOwner() == ws, "and is now the Water Stream fighter's");
        near(helper, WaterStreamStyle.FLOW_PROJECTILE, WaterStreamStyle.flow(state), "half a Redirect's Flow");
        arrow.discard();
        SparringNinja plain = steady(ninja(helper, "basic", 0.5f, 1.5f));
        CombatSystem.setGuard(plain, true);
        Arrow other = arrow(helper, plain, archer);
        helper.assertFalse(WaterStreamStyle.turnsBack(plain, other) || WaterStreamStyle.glancesOff(plain, other), "another style doesn't");
        other.discard();
        plain.discard();
        // only arrows, tridents and thrown weapons turn: a snowball (or a jutsu) doesn't
        net.minecraft.world.entity.projectile.Snowball snowball = new net.minecraft.world.entity.projectile.Snowball(EntityType.SNOWBALL, helper.getLevel());
        snowball.setOwner(archer);
        snowball.setPos(ws.getX(), ws.getY() + 1.2, ws.getZ() + 0.8);
        snowball.setDeltaMovement(0, 0, -1.5);
        helper.assertFalse(WaterStreamStyle.turnsBack(ws, snowball) || WaterStreamStyle.glancesOff(ws, snowball), "a snowball isn't turned");
        snowball.discard();
        // nobody threw it (a dispenser): it goes back, but there's no Flow in it
        // (Projectile.setOwner(null) keeps the old owner in 1.20.1, so the stray is built without one)
        Arrow stray = new Arrow(EntityType.ARROW, helper.getLevel());
        stray.setPos(ws.getX(), ws.getY() + 1.2, ws.getZ() + 0.8);
        stray.setDeltaMovement(0, 0, -1.5);
        helper.assertTrue(stray.getOwner() == null, "the stray has no thrower");
        WaterStreamStyle.turnBack(ws, stray);
        near(helper, WaterStreamStyle.FLOW_PROJECTILE, WaterStreamStyle.flow(state), "an ownerless arrow adds no Flow");
        stray.discard();
        helper.runAfterDelay(CombatSystem.parryWindow(ws) + WaterStreamStyle.ARMED_PARRY_BONUS + WaterStreamStyle.PERCEPTION_PARRY_MAX + 2, () -> {
            Arrow late = arrow(helper, ws, archer);
            Vec3 before = late.getDeltaMovement();
            helper.assertFalse(WaterStreamStyle.turnsBack(ws, late), "too late to turn it back");
            helper.assertTrue(WaterStreamStyle.glancesOff(ws, late), "but the guard still turns it aside");
            WaterStreamStyle.glance(ws, late);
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
        WaterStreamStyle.onMoveStart(player, state, WaterStreamStyle.ULTIMATE);
        helper.assertTrue(WaterStreamStyle.flow(state) == 0f, "the ultimate empties the bar");
        helper.assertTrue(com.noirm.master.MasterPerks.has(player, WaterStreamStyle.PERK_ULTIMATE), "Silver Fang's lessons are perks");
        helper.succeed();
    }

    /**
     * The ultimate's last palm breaks their posture outright and the flood carries them off, less by their knockback
     * resistance; with a wall in the way they slam into it instead.
     */
    @GameTest(template = "empty", batch = "noirm_ws_ultimate")
    public static void theLastPalmCarriesThemAway(GameTestHelper helper) {
        SparringNinja ws = steady(ninja(helper, "water_stream", 1.5f, 0.5f));
        SparringNinja target = steady(ninja(helper, "basic", 1.5f, 1.7f));
        target.setInvulnerable(false);
        face(ws, target);
        CombatState state = CombatStates.get(ws);
        CombatState theirs = CombatStates.get(target);
        WaterStreamStyle.ultimateLastPalm(ws, state, target, theirs, 2f);
        Vec3 push = target.getDeltaMovement();
        helper.assertTrue(Math.abs(push.horizontalDistance() - WaterStreamStyle.ULTIMATE_PUSH) < 0.01 && push.z > 0
                && Math.abs(push.y - WaterStreamStyle.ULTIMATE_LIFT) < 0.01, "carried away from you: " + push);
        helper.assertTrue(theirs.phase() == CombatPhase.STAGGER, "their balance broken");
        helper.assertTrue(state.hitstop() >= WaterStreamStyle.ULTIMATE_HITSTOP, "the world holds on the last palm");
        // knockback resistance takes its share
        target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0.5);
        target.setDeltaMovement(Vec3.ZERO);
        WaterStreamStyle.ultimateLastPalm(ws, state, target, theirs, 2f);
        helper.assertTrue(Math.abs(target.getDeltaMovement().horizontalDistance() - WaterStreamStyle.ULTIMATE_PUSH * 0.5) < 0.01,
                "half the push at half resistance: " + target.getDeltaMovement());
        target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.KNOCKBACK_RESISTANCE).setBaseValue(0.0);
        // a wall right behind them: the flood slams them into it
        for (int y = 1; y <= 3; y++) {
            helper.setBlock(new net.minecraft.core.BlockPos(1, y, 2), net.minecraft.world.level.block.Blocks.STONE);
        }
        target.setDeltaMovement(Vec3.ZERO);
        float health = target.getHealth();
        WaterStreamStyle.ultimateLastPalm(ws, state, target, theirs, 2f);
        helper.assertTrue(target.getDeltaMovement().horizontalDistance() < 0.01, "stopped by the wall: " + target.getDeltaMovement());
        helper.assertTrue(target.getHealth() < health, "and slammed into it");
        target.discard();
        ws.discard();
        clearAround(helper);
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
        helper.assertTrue(WaterStreamStyle.flowOnly(WaterStreamStyle.ULTIMATE) && WaterStreamStyle.flowOnly(WaterStreamStyle.ROCK_SMASH)
                && !WaterStreamStyle.flowOnly(WaterStreamStyle.RIPPLE_PALM), "the floods are Water Stream's alone (Mimic can't copy them)");
        ws.discard();
        helper.succeed();
    }

    /**
     * The ultimate through real presses: a full bar, a string of palms, and the finisher press is the Rock Smashing
     * Fist. The bar empties, twelve palms land, the last carries them off.
     */
    @GameTest(template = "empty", batch = "noirm_ws_ultimate_real", timeoutTicks = 300)
    public static void theUltimateFromRealPresses(GameTestHelper helper) {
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
                    target.teleportTo(helper.absolutePos(new net.minecraft.core.BlockPos(0, 1, 1)).getX() + 0.5,
                            target.getY(), helper.absolutePos(new net.minecraft.core.BlockPos(0, 1, 1)).getZ() + 0.6);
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
            helper.assertTrue(target.getZ() - startZ[0] > 3.0, "the last carried them off: " + (target.getZ() - startZ[0]));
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
                academy.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_SWORD));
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
