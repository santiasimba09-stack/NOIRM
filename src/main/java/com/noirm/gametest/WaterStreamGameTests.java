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
import com.noirm.combat.WaterStreamLaunch;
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
 * Water Stream Rock Smashing Fist (docs/COMBAT_DESIGN.md "Water Stream"), on the attack: Flow, many-palm moves and
 * quiet palms, the calm between blows, Silver Fang's three lessons and the ultimate; also Garou's Mimic leftovers that
 * need a second style. The defence (the Redirect, the Stone, turned shots, the glance) is in
 * {@link WaterStreamDefenseGameTests} and {@link WaterStreamGuardGameTests}; shared helpers in {@link WaterStreamKit}.
 */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class WaterStreamGameTests {
    private WaterStreamGameTests() {}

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
        // only the palms count, each by its own fighter: what a test before this one left in the air is not theirs
        float[] dealt = new float[2];
        StringBuilder told = new StringBuilder();
        java.util.function.Consumer<net.minecraftforge.event.entity.living.LivingDamageEvent> hurt = e -> {
            for (int i = 0; i < 2; i++) {
                if (e.getEntity() == targets[i]) {
                    boolean theirs = e.getSource().getEntity() == fighters[i];
                    dealt[i] += theirs ? e.getAmount() : 0f;
                    told.append(String.format(java.util.Locale.ROOT, " %d@%d:%.2f%s", i, helper.getTick(), e.getAmount(), theirs ? "" : " by " + e.getSource()));
                }
            }
        };
        var hurtListener = listen(helper, net.minecraftforge.event.entity.living.LivingDamageEvent.class, 70, hurt);
        for (int i = 0; i < 2; i++) {
            targets[i].setInvulnerable(false);
            face(fighters[i], targets[i]);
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
            MinecraftForge.EVENT_BUS.unregister(hurtListener);
            float normal = dealt[0], quick = dealt[1];
            helper.assertTrue(normal > 0f, "the normal flood landed: " + normal);
            helper.assertTrue(Math.abs(quick - normal) < normal * 0.1f, "double speed, the same palms: " + quick + " vs " + normal + told);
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
        ring(helper, net.minecraft.world.level.block.Blocks.STONE); // the jab knocked them off the 3x3 floor, now and then into water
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
            ring(helper, net.minecraft.world.level.block.Blocks.AIR);
            clearAround(helper);
        });
    }

    /** A wall two high round the 3x3 floor. */
    private static void ring(GameTestHelper helper, net.minecraft.world.level.block.Block block) {
        for (int i = -1; i <= 3; i++) {
            for (int y = 1; y <= 2; y++) {
                for (int[] at : new int[][]{{i, -1}, {i, 3}, {-1, i}, {3, i}}) {
                    helper.setBlock(new net.minecraft.core.BlockPos(at[0], y, at[1]), block);
                }
            }
        }
    }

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
        openHall(helper, 0, 0, 7, 20, 3); // (gravel or water next door fell into the lanes: one run in many worlds)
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
            WaterStreamLaunch.ultimateLastPalm(ws[i], CombatStates.get(ws[i]), target[i], CombatStates.get(target[i]), 2f);
        }
        CombatState theirs = CombatStates.get(target[0]);
        helper.assertTrue(theirs.phase() == CombatPhase.STAGGER, "their balance broken");
        helper.assertTrue(CombatStates.get(ws[0]).hitstop() >= WaterStreamStyle.ULTIMATE_HITSTOP, "the world holds on the last palm");
        helper.assertTrue(WaterStreamLaunch.launchCount(ws[0]) > 0 && WaterStreamLaunch.launchCount(ws[3]) == 0, "the free one is in the flood's hands");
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
        openHall(helper, 0, 0, 7, 20, 3); // (gravel or water next door fell into the lanes: one run in many worlds)
        SparringNinja ws = steady(ninja(helper, "water_stream", 3.5f, 0.5f));
        SparringNinja left = steady(ninja(helper, "basic", 3.3f, 1.9f));
        SparringNinja right = steady(ninja(helper, "basic", 3.7f, 1.9f));
        double[] startZ = {left.getZ(), right.getZ()};
        for (SparringNinja target : new SparringNinja[]{left, right}) {
            target.setInvulnerable(false);
            WaterStreamLaunch.ultimateLastPalm(ws, CombatStates.get(ws), target, CombatStates.get(target), 2f);
        }
        helper.assertTrue(WaterStreamLaunch.launchCount(ws) == 2, "both in the flood's hands: " + WaterStreamLaunch.launchCount(ws));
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
        TestKit.openHall(helper, 0, 0, 2, 20, 4); // the flood carries them far down +z (the arena is underground: gravel fell into an open one)
        SparringNinja ws = steady(ninja(helper, "water_stream", 0.5f, 0.5f));
        SparringNinja post = steady(ninja(helper, "basic", 0.5f, 1.8f)); // what the jabs land on: a miss ends the string (C8)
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
                post.setHealth(post.getMaxHealth());
                post.teleportTo(ws.getX(), ws.getY(), ws.getZ() + 1.3);
                CombatSystem.requestAttack(ws, AttackInput.LIGHT);
                if (WaterStreamStyle.ULTIMATE.equals(state.moveId()) && state.phase() == CombatPhase.WINDUP) {
                    started[0] = true;
                    post.discard();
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
            helper.assertTrue(target.getZ() - startZ[0] > 9.0, "the last carried them far: " + (target.getZ() - startZ[0]) + " (at " + helper.relativeVec(target.position())
                    + ", hits " + hits[0] + ", ahead " + helper.getLevel().getBlockState(target.blockPosition().offset(0, 0, 1)).getBlock() + ")");
            target.discard();
            clearAround(helper);
        });
    }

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

    /**
     * A Water Stream NPC fighting for real (its own fight goal) takes the calm between blows: struck once, it stands
     * its ground in Still Water until it has taken a calm second's Flow, instead of pressing straight back in.
     */
    @GameTest(template = "empty", batch = "noirm_ws_npc_calm", timeoutTicks = 260)
    public static void aWaterStreamNinjaTakesTheCalm(GameTestHelper helper) {
        SparringNinja ws = steady(fighter(helper, "water_stream", 1.5f, 0.5f));
        SparringNinja foe = steady(ninja(helper, "water_stream", 1.5f, 1.9f));
        ws.setInvulnerable(false);
        face(ws, foe);
        face(foe, ws);
        ws.setTarget(foe); // its fight goal runs: it would press in, if the calm didn't hold it
        CombatState state = CombatStates.get(ws);
        helper.assertTrue(CombatSystem.requestAttack(foe, AttackInput.LIGHT), "the blow that starts the fight");
        for (int delay = 35; delay <= 210; delay += 35) {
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
}
