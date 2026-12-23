package com.noirm.gametest;

import static com.noirm.gametest.TestKit.*;
import static com.noirm.gametest.WaterStreamKit.*;

import com.noirm.Noirm;
import com.noirm.combat.AttackInput;
import com.noirm.combat.CombatData;
import com.noirm.combat.CombatState;
import com.noirm.combat.CombatStates;
import com.noirm.combat.CombatStyle;
import com.noirm.combat.CombatSystem;
import com.noirm.combat.FightCore;
import com.noirm.combat.FlowStyle;
import com.noirm.combat.FlowSystem;
import com.noirm.combat.HiddenMist;
import com.noirm.combat.Scenes;
import com.noirm.combat.SilentKillingStyle;
import com.noirm.combat.StyleSystem;
import com.noirm.entity.MasterNinja;
import com.noirm.entity.SparringNinja;
import com.noirm.master.MasterData;
import com.noirm.master.MasterDefinition;
import com.noirm.master.MasterPerks;
import com.noirm.master.MasterSystem;
import com.noirm.master.MasterWorld;
import com.noirm.master.MistCamp;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Silent Killing (docs/WAVE_SILENT_KILLING.md): Behind, Shadow, the clone's vanish, the mist, Quiet End, the lessons, Zabuza and his camp. */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public class SilentKillingGameTests {
    private static final String SK = "silent_killing";

    private static SparringNinja duellist(GameTestHelper helper, String style, float x, float z) {
        SparringNinja ninja = ninja(helper, style, x, z);
        ninja.setCombatStats(60f, 60f);
        return ninja;
    }

    private static ShinobiData data(Player player) {
        return ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
    }

    /** A player who fights in the style, {@code back} blocks behind {@code foe} (who looks along +z). */
    private static Player killer(GameTestHelper helper, LivingEntity foe, double back) {
        Player player = helper.makeMockPlayer();
        data(player).styles().learn(SilentKillingStyle.STYLE.toString(), StyleSystem.MASTER);
        helper.assertTrue(StyleSystem.choose(player, SilentKillingStyle.STYLE), "the style is chosen");
        lookAway(foe);
        player.moveTo(foe.getX(), foe.getY(), foe.getZ() - back, 0f, 0f);
        face(player, foe);
        return player;
    }

    private static void lookAway(LivingEntity foe) {
        foe.setYRot(0f);
        foe.setYHeadRot(0f);
        foe.setYBodyRot(0f);
    }

    private static void done(GameTestHelper helper, LivingEntity... all) {
        for (LivingEntity e : all) {
            HiddenMist.clear(e);
            e.discard();
        }
        helper.succeed();
    }

    // ---------------------------------------------------------------- the style

    @GameTest(template = "empty")
    public static void silentKillingLoads(GameTestHelper helper) {
        CombatStyle style = CombatData.style(SilentKillingStyle.STYLE);
        helper.assertTrue(style != null && style.playable() && style.flow().isPresent(), "a flow style");
        FlowStyle flow = style.flow().get();
        helper.assertTrue(flow.positions().size() == 3 && flow.position("veil") != null && flow.position("fade") != null
                && flow.position("behind") != null, "three positions");
        helper.assertTrue(flow.beats().equals(WS.toString()), "reads Water Stream: " + flow.beats());
        near(helper, 1.5f, style.identity().strike().backstab(), "x1.5 from behind");
        helper.assertTrue(FlowSystem.HOOKS.get(SilentKillingStyle.STYLE) == SilentKillingStyle.HOOKS, "its rules are registered");
        helper.assertTrue(StyleSystem.scrollStyle(data(helper.makeMockPlayer()), helper.getLevel().random) != null, "a found style scroll still teaches something");
        helper.succeed();
    }

    /** Standing behind the one you fight is the position; it ends when they turn round. */
    @GameTest(template = "empty", batch = "noirm_sk_behind", timeoutTicks = 40)
    public static void behindIsWhereYouStand(GameTestHelper helper) {
        SparringNinja sk = duellist(helper, SK, 1.5f, 0.7f), foe = duellist(helper, "basic", 1.5f, 2.2f);
        face(sk, foe);
        lookAway(foe);
        CombatSystem.setCombatMode(sk, true);
        CombatState state = CombatStates.get(sk);
        helper.runAfterDelay(4, () -> {
            helper.assertTrue("behind".equals(state.flowPosition()), "behind them: " + state.flowPosition());
            face(foe, sk);
        });
        helper.runAfterDelay(8, () -> {
            helper.assertTrue("veil".equals(state.flowPosition()), "they turned: " + state.flowPosition());
            done(helper, sk, foe);
        });
    }

    /** Only blows from behind (or unseen) fill Shadow, once a move; a guarded one doesn't. */
    @GameTest(template = "empty")
    public static void blowsFromBehindFillShadow(GameTestHelper helper) {
        SparringNinja sk = duellist(helper, SK, 1.5f, 0.7f), foe = duellist(helper, "basic", 1.5f, 2.2f);
        CombatState state = CombatStates.get(sk);
        ResourceLocation rib = Noirm.id("silent_killing/hollow_rib");
        face(sk, foe);
        face(foe, sk);
        SilentKillingStyle.HOOKS.onHitLanded(sk, state, foe, rib, false);
        near(helper, 0f, SilentKillingStyle.shadow(state), "to their face: nothing");
        lookAway(foe);
        SilentKillingStyle.HOOKS.onHitLanded(sk, state, foe, rib, true);
        near(helper, 0f, SilentKillingStyle.shadow(state), "guarded: nothing");
        SilentKillingStyle.HOOKS.onHitLanded(sk, state, foe, rib, false);
        float once = SilentKillingStyle.shadow(state);
        helper.assertTrue(once == SilentKillingStyle.SHADOW_HIT || once == SilentKillingStyle.SHADOW_HIT * SilentKillingStyle.DAYLIGHT,
                "from behind (less in daylight): " + once);
        SilentKillingStyle.HOOKS.onHitLanded(sk, state, foe, rib, false);
        near(helper, once, SilentKillingStyle.shadow(state), "once a move");
        done(helper, sk, foe);
    }

    // ---------------------------------------------------------------- the vanish

    /** The vanish costs a dot, comes out behind them and strikes by itself. */
    @GameTest(template = "empty", batch = "noirm_sk_vanish", timeoutTicks = 60)
    public static void substitutionStrikesBack(GameTestHelper helper) {
        openFloor(helper, -4, -4, 6, 6, 4);
        SparringNinja foe = duellist(helper, "void_fist", 1.5f, 0.8f), sk = duellist(helper, SK, 1.5f, 2.2f);
        face(foe, sk);
        face(sk, foe);
        sk.setShiftKeyDown(true);
        float full = sk.getHealth(), theirs = foe.getHealth();
        CombatState state = CombatStates.get(sk);
        CombatSystem.requestAttack(foe, AttackInput.LIGHT);
        helper.runAfterDelay(1, () -> {
            helper.assertTrue(FightCore.dodgeKey(sk, 0f, 0f, false), "sneak and dodge");
            helper.assertTrue(state.duel().pips() == FightCore.MAX_PIPS - 1, "costs a dot: " + state.duel().pips());
            helper.assertTrue(CombatSystem.isBehind(sk, foe), "out behind them");
            helper.assertTrue(Noirm.id("silent_killing/ghost_cut").equals(state.moveId()), "already striking: " + state.moveId());
            helper.assertTrue(SilentKillingStyle.shadow(state) > 0f, "and Shadow grows");
        });
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(sk.getHealth() == full, "their blow hit a clone");
            helper.assertTrue(foe.getHealth() < theirs, "ours hit them");
            done(helper, sk, foe);
        });
    }

    /** With no dot left it takes 40 Shadow; in your own mist every second one is free. */
    @GameTest(template = "empty", batch = "noirm_sk_costs")
    public static void whatAVanishCosts(GameTestHelper helper) {
        SparringNinja sk = duellist(helper, SK, 1.5f, 1.5f);
        CombatState state = CombatStates.get(sk);
        state.duel().setPips(0);
        helper.assertFalse(SilentKillingStyle.HOOKS.payVanish(sk, state, true), "nothing to pay with");
        SilentKillingStyle.setShadow(sk, 50f);
        helper.assertTrue(SilentKillingStyle.HOOKS.payVanish(sk, state, false), "40 Shadow would do");
        near(helper, 50f, SilentKillingStyle.shadow(state), "asking is free");
        helper.assertTrue(SilentKillingStyle.HOOKS.payVanish(sk, state, true), "paid in Shadow");
        near(helper, 10f, SilentKillingStyle.shadow(state), "40 of it");
        state.duel().setPips(3);
        helper.assertTrue(HiddenMist.raise(sk, true), "the mist");
        int[] left = new int[3];
        for (int i = 0; i < 3; i++) {
            helper.assertTrue(SilentKillingStyle.HOOKS.payVanish(sk, state, true), "vanish " + i);
            left[i] = state.duel().pips();
        }
        helper.assertTrue(left[0] == 2 && left[1] == 2 && left[2] == 1, "every second one is free: " + left[0] + left[1] + left[2]);
        done(helper, sk);
    }

    // ---------------------------------------------------------------- the mist

    /** The mist hides its owner past arm's reach, not the others from them; beasts forget; it goes when cleared. */
    @GameTest(template = "empty", batch = "noirm_sk_mist", timeoutTicks = 60)
    public static void theMistHidesItsOwner(GameTestHelper helper) {
        openFloor(helper, -4, -4, 6, 6, 4);
        SparringNinja sk = duellist(helper, SK, 1.5f, -2.5f), foe = duellist(helper, "basic", 1.5f, 2.5f);
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, new Vec3(4.5, 1, 2.5));
        zombie.setTarget(sk);
        helper.assertTrue(zombie.getTarget() == sk, "the zombie is after them");
        helper.assertFalse(HiddenMist.hidden(foe, sk), "clear air");
        helper.assertTrue(HiddenMist.raise(sk, true) && !HiddenMist.raise(sk, true), "one mist at a time");
        helper.assertFalse(HiddenMist.hidden(foe, sk), "it takes a moment to rise");
        HiddenMist.thick(sk);
        helper.assertTrue(HiddenMist.hidden(foe, sk), "lost in it");
        helper.assertFalse(HiddenMist.hidden(sk, foe), "but the owner sees them");
        helper.runAfterDelay(3, () -> {
            helper.assertTrue(zombie.getTarget() == null, "the zombie forgot them");
            zombie.setTarget(sk);
            helper.assertTrue(zombie.getTarget() == null, "and can't find them");
            foe.moveTo(sk.getX(), sk.getY(), sk.getZ() + 1.5);
            helper.assertFalse(HiddenMist.hidden(foe, sk), "at arm's reach you see them");
            foe.moveTo(sk.getX(), sk.getY(), sk.getZ() + 5);
            HiddenMist.clear(sk);
            helper.assertFalse(HiddenMist.hidden(foe, sk), "gone");
            zombie.discard();
            done(helper, sk, foe);
        });
    }

    /** Footsteps are heard; whoever stands still isn't. */
    @GameTest(template = "empty", batch = "noirm_sk_heard", timeoutTicks = 60)
    public static void stepsAreHeardInTheMist(GameTestHelper helper) {
        openFloor(helper, -4, -4, 6, 6, 4);
        SparringNinja sk = duellist(helper, SK, -1.5f, 1.5f), foe = duellist(helper, "basic", 4.5f, 1.5f);
        HiddenMist.raise(sk, true);
        HiddenMist.thick(sk);
        helper.runAfterDelay(12, () -> helper.assertTrue(HiddenMist.heard(foe, sk) == null, "still: silence"));
        for (int i = 0; i < 8; i++) {
            helper.runAfterDelay(13 + i, () -> sk.setPos(sk.getX(), sk.getY(), sk.getZ() + 0.3));
        }
        helper.runAfterDelay(24, () -> {
            Vec3 heard = HiddenMist.heard(foe, sk);
            helper.assertTrue(heard != null && heard.distanceTo(sk.position()) < 2, "steps give them away: " + heard);
            done(helper, sk, foe);
        });
    }

    // ---------------------------------------------------------------- Quiet End

    /** Heavy from behind on a genin who hasn't noticed you ends the fight before it starts. */
    @GameTest(template = "empty", batch = "noirm_sk_quiet", timeoutTicks = 120)
    public static void quietEndTakesTheUnaware(GameTestHelper helper) {
        openFloor(helper, -4, -4, 6, 6, 4);
        SparringNinja foe = ninja(helper, "basic", 1.5f, 1.5f);
        foe.setCombatStats(10f, 10f);
        Player player = killer(helper, foe, 1.5);
        data(player).flow().setMercy(false);
        helper.assertTrue(CombatSystem.requestAttack(player, AttackInput.HEAVY), "heavy");
        helper.assertTrue(Scenes.inScene(foe) && Scenes.inScene(player), "the Quiet End");
        helper.succeedWhen(() -> {
            helper.assertTrue(foe.isDeadOrDying() || foe.isRemoved(), "it is over: " + foe.getHealth());
            foe.discard();
        });
    }

    /** With mercy on they are only out cold; someone who is after you gets no Quiet End at all. */
    @GameTest(template = "empty", batch = "noirm_sk_mercy", timeoutTicks = 120)
    public static void mercyLeavesThemAsleep(GameTestHelper helper) {
        openFloor(helper, -4, -4, 6, 6, 4);
        SparringNinja foe = ninja(helper, "basic", 1.5f, 1.5f);
        foe.setCombatStats(10f, 10f);
        Player player = killer(helper, foe, 1.5);
        data(player).flow().setMercy(true);
        foe.setTarget(player);
        helper.assertTrue(foe.getTarget() != player || !SilentKillingStyle.HOOKS.heavyPress(player, CombatStates.get(player)), "they saw you coming");
        foe.setTarget(null);
        lookAway(foe);
        helper.assertTrue(CombatSystem.requestAttack(player, AttackInput.HEAVY) && Scenes.inScene(foe), "now they haven't");
        helper.runAfterDelay(60, () -> {
            helper.assertTrue(foe.isAlive() && !Scenes.inScene(foe), "alive: " + foe.getHealth());
            done(helper, foe);
        });
    }

    // ---------------------------------------------------------------- lessons

    /** Smoke Palm, Collar Throw and the Eight Points are Zabuza's lessons; without them the light move comes instead. */
    @GameTest(template = "empty")
    public static void lessonsOpenTheMoves(GameTestHelper helper) {
        SparringNinja foe = duellist(helper, "basic", 1.5f, 1.5f);
        Player player = killer(helper, foe, 1.5);
        CombatState state = CombatStates.get(player);
        FlowStyle.Position veil = FlowSystem.flowOf(player).position("veil");
        same(helper, Noirm.id("silent_killing/sleeve_draw"), SilentKillingStyle.HOOKS.deckOverride(player, state, veil, "third"), "no lesson yet");
        helper.assertTrue(SilentKillingStyle.HOOKS.ultimateLocked(player) != null, "nor the Eight Points");
        for (String lesson : new String[]{"smoke_palm", "wire_trip", "collar_throw", "eight_points"}) {
            data(player).masters().learn(MistCamp.ZABUZA.toString(), lesson);
        }
        helper.assertTrue(SilentKillingStyle.HOOKS.deckOverride(player, state, veil, "third") == null, "learned: the Smoke Palm");
        helper.assertTrue(SilentKillingStyle.HOOKS.ultimateLocked(player) == null, "and the Eight Points");
        FlowStyle.Position fade = FlowSystem.flowOf(player).position("fade");
        same(helper, Noirm.id("silent_killing/ghost_cut"), SilentKillingStyle.HOOKS.deckOverride(player, state, fade, "third"), "a Wire Trip needs kunai in place");
        done(helper, foe);
    }

    @GameTest(template = "empty")
    public static void theMistMastersLessonsAreReal(GameTestHelper helper) {
        MasterDefinition zabuza = MasterData.get(MistCamp.ZABUZA), other = MasterData.get(MistCamp.SWORDSMAN);
        helper.assertTrue(zabuza != null && zabuza.lessons().size() == 4, "Zabuza teaches four");
        helper.assertTrue(other != null && other.lessons().size() == 3
                && other.lessons().stream().noneMatch(l -> "eight_points".equals(l.id())), "the swordsman all but the Eight Points");
        for (MasterDefinition def : new MasterDefinition[]{zabuza, other}) {
            helper.assertTrue(MasterSystem.MIST_TRIAL.equals(def.trial()) && def.lessons().stream().allMatch(MasterPerks::known), "lessons the game knows");
        }
        helper.succeed();
    }

    // ---------------------------------------------------------------- Zabuza

    /** His test: three exchanges in his mist, answered, and you pass; the mist leaves with the test. */
    @GameTest(template = "empty", batch = "noirm_sk_trial", timeoutTicks = 500)
    public static void survivingTheMistPasses(GameTestHelper helper) {
        openFloor(helper, -4, -4, 6, 6, 4);
        MasterNinja zabuza = MasterSystem.spawn(helper.getLevel(), MistCamp.ZABUZA, helper.absoluteVec(new Vec3(1.5, 1, 1.5)), 180f);
        helper.assertTrue(zabuza != null, "Zabuza stands there");
        zabuza.removeFreeWill();
        Player player = helper.makeMockPlayer();
        player.moveTo(zabuza.getX(), zabuza.getY(), zabuza.getZ() - 1.5, 0f, 0f);
        helper.assertTrue(MasterSystem.startSpar(player, zabuza), "the test starts");
        boolean[] misty = new boolean[1];
        helper.onEachTick(() -> {
            if (zabuza.isSparring()) {
                misty[0] |= HiddenMist.own(zabuza) != null;
                player.moveTo(zabuza.getX(), zabuza.getY(), zabuza.getZ() - 1.5, 0f, 0f);
                face(player, zabuza);
                if (helper.getTick() % 60 == 5) {
                    CombatSystem.requestAttack(player, AttackInput.LIGHT);
                }
                CombatSystem.tick(player);
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(data(player).masters().passed(MistCamp.ZABUZA.toString()), "waiting for the third exchange: "
                    + CombatStates.get(player).exchangesWith(zabuza) + ", sparring " + zabuza.isSparring());
            helper.assertTrue(misty[0], "it was in his mist");
            helper.assertTrue(HiddenMist.own(zabuza) == null, "which is gone");
            helper.assertTrue(StyleSystem.knows(data(player), SilentKillingStyle.STYLE), "and he teaches the style");
            zabuza.discard();
        });
    }

    /** Somebody who only stands there and is hit survives nothing: the exchange doesn't count. */
    @GameTest(template = "empty", batch = "noirm_sk_trial_idle", timeoutTicks = 500)
    public static void standingThereDoesNotPass(GameTestHelper helper) {
        openFloor(helper, -4, -4, 6, 6, 4);
        MasterNinja zabuza = MasterSystem.spawn(helper.getLevel(), MistCamp.ZABUZA, helper.absoluteVec(new Vec3(1.5, 1, 1.5)), 180f);
        zabuza.removeFreeWill();
        Player player = helper.makeMockPlayer();
        helper.assertTrue(MasterSystem.startSpar(player, zabuza), "the test starts");
        helper.onEachTick(() -> {
            player.moveTo(zabuza.getX(), zabuza.getY(), zabuza.getZ() - 1.5, 0f, 0f);
            if (helper.getTick() == 5) {
                FightCore.tryOut(zabuza, player, "clash"); // (a test player can't be struck: this closes an exchange they had no part in)
            }
            CombatSystem.tick(player);
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(CombatStates.get(player).exchangesWith(zabuza) >= 1, "waiting for the exchange to close: "
                    + CombatStates.get(player).exchangesWith(zabuza));
            helper.assertTrue(zabuza.isSparring() && zabuza.mistExchanges() == 0, "it counts for nothing: " + zabuza.mistExchanges());
            zabuza.endSpar(false, "message.noirm.master.time_up");
            zabuza.discard();
        });
    }

    /** A camp stands, is remembered through a save, and brings Zabuza to its fire. */
    @GameTest(template = "empty", batch = "noirm_sk_camp", timeoutTicks = 40)
    public static void zabuzasCampIsRemembered(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos fire = helper.absolutePos(new BlockPos(1, 1, 1)).above(40);
        BlockPos.betweenClosed(fire.offset(-3, -1, -4), fire.offset(3, -1, 4)).forEach(p -> level.setBlockAndUpdate(p, Blocks.STONE.defaultBlockState()));
        MistCamp.pitch(level, fire, net.minecraft.core.Direction.EAST, MistCamp.ZABUZA);
        MasterWorld world = MasterWorld.of(level.getServer());
        helper.assertTrue(level.getBlockState(fire).is(Blocks.CAMPFIRE) && fire.equals(world.campOf(MistCamp.ZABUZA)), "his camp");
        MasterWorld again = MasterWorld.load(world.save(new CompoundTag()));
        helper.assertTrue(MistCamp.ZABUZA.equals(again.campMaster(fire)), "saved");
        helper.assertTrue(fire.equals(again.nearestCamp(fire.offset(20, 0, 0), 64)) && again.nearestCamp(fire.offset(200, 0, 0), 64) == null, "found when near");
        MasterNinja zabuza = MistCamp.attend(level, fire);
        helper.assertTrue(zabuza != null && zabuza.blockPosition().distManhattan(fire) < 5, "he sits at the fire");
        helper.assertTrue(MistCamp.attend(level, fire) == zabuza, "one of him");
        zabuza.discard();
        world.removeCamp(fire);
        BlockPos.betweenClosed(fire.offset(-3, -1, -4), fire.offset(3, 3, 4)).forEach(p -> level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState()));
        helper.succeed();
    }
}
