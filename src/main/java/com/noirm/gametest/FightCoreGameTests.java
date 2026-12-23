package com.noirm.gametest;

import static com.noirm.gametest.TestKit.*;
import static com.noirm.gametest.WaterStreamKit.*;

import com.noirm.Noirm;
import com.noirm.combat.AttackInput;
import com.noirm.combat.CombatPhase;
import com.noirm.combat.CombatState;
import com.noirm.combat.CombatStates;
import com.noirm.combat.CombatSystem;
import com.noirm.combat.DuelStyle;
import com.noirm.combat.FightBeat;
import com.noirm.combat.FightCore;
import com.noirm.combat.Scenes;
import com.noirm.combat.StyleHeat;
import com.noirm.entity.SparringNinja;
import com.noirm.player.ShinobiCapability;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The fight core every style shares (docs/WAVE_FIGHT_CORE.md): clashes, vanishes, chases, extensions, the beat, heat, finishers, ultimates. */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public class FightCoreGameTests {
    private static final String[] STYLES = {"basic", "untrained", "gentle_fist", "water_stream", "garou", "void_fist", "strong_fist", "silent_killing"};

    /** A chūnin-or-better duellist that only does what the test tells it. */
    private static SparringNinja duellist(GameTestHelper helper, String style, float x, float z) {
        SparringNinja ninja = ninja(helper, style, x, z);
        ninja.setCombatStats(60f, 60f);
        helper.assertTrue(FightCore.rank(ninja) >= 1, "a duellist of class C or better: " + FightCore.rank(ninja));
        return ninja;
    }

    private static SparringNinja[] pair(GameTestHelper helper, String style) {
        openFloor(helper, -4, -4, 6, 6, 4);
        SparringNinja a = duellist(helper, style, 1.5f, 0.8f), b = duellist(helper, style, 1.5f, 2.2f);
        face(a, b);
        face(b, a);
        return new SparringNinja[]{a, b};
    }

    private static void end(GameTestHelper helper, LivingEntity... all) {
        for (LivingEntity e : all) {
            e.discard();
        }
        helper.succeed();
    }

    /** Every style's rhythm, finisher and ultimate point at scenes that exist, last a sensible time and hurt once. */
    @GameTest(template = "empty")
    public static void everyStyleHasItsScenes(GameTestHelper helper) {
        for (String id : STYLES) {
            SparringNinja ninja = ninja(helper, id, 1.5f, 1.5f);
            DuelStyle style = DuelStyle.of(ninja);
            helper.assertTrue(style.tempo() >= 100 && style.tempo() <= 200, id + " keeps a rhythm: " + style.tempo());
            scene(helper, style.finisher(), 14, 45);
            style.ultimate().ifPresent(u -> scene(helper, u, 40, 90));
            ninja.discard();
        }
        helper.succeed();
    }

    private static void scene(GameTestHelper helper, ResourceLocation id, int min, int max) {
        Scenes.Scene scene = Scenes.get(id);
        helper.assertTrue(scene != null, "scene " + id + " exists");
        helper.assertTrue(scene.ticks() >= min && scene.ticks() <= max, id + " lasts " + scene.ticks());
        helper.assertTrue(scene.beats().stream().anyMatch(b -> "heavy".equals(b.hit())), id + " ends on a heavy blow");
        helper.assertTrue(scene.beats().stream().allMatch(b -> b.at() < scene.ticks()), id + "'s beats fit in it");
    }

    @GameTest(template = "empty", batch = "noirm_core_clash", timeoutTicks = 60)
    public static void twoStrikesMeet(GameTestHelper helper) {
        SparringNinja[] p = pair(helper, "void_fist");
        SparringNinja a = p[0], b = p[1];
        float ha = a.getHealth(), hb = b.getHealth();
        double apart = a.distanceTo(b);
        helper.assertTrue(CombatSystem.requestAttack(a, AttackInput.LIGHT) && CombatSystem.requestAttack(b, AttackInput.LIGHT), "both strike");
        helper.runAfterDelay(20, () -> {
            helper.assertTrue(a.getHealth() == ha && b.getHealth() == hb, "neither blow lands: " + a.getHealth() + ", " + b.getHealth());
            helper.assertTrue(a.distanceTo(b) > apart + 1.5, "both slide back: " + apart + " to " + a.distanceTo(b));
            helper.assertTrue(CombatStates.get(a).duel().heat() > 0.5f, "a clash heats the fight");
            end(helper, a, b);
        });
    }

    /** A training partner of class D fights as plainly as ever: the first blow lands. */
    @GameTest(template = "empty", batch = "noirm_core_clash_genin", timeoutTicks = 60)
    public static void geninDontClash(GameTestHelper helper) {
        SparringNinja[] p = pair(helper, "void_fist");
        SparringNinja a = p[0], b = p[1];
        a.setCombatStats(10f, 10f);
        b.setCombatStats(10f, 10f);
        helper.assertTrue(FightCore.rank(a) == 0, "class D: " + FightCore.rank(a));
        float ha = a.getHealth(), hb = b.getHealth();
        CombatSystem.requestAttack(a, AttackInput.LIGHT);
        CombatSystem.requestAttack(b, AttackInput.LIGHT);
        helper.runAfterDelay(12, () -> {
            helper.assertTrue(a.getHealth() < ha || b.getHealth() < hb, "somebody was hit");
            end(helper, a, b);
        });
    }

    @GameTest(template = "empty", batch = "noirm_core_vanish", timeoutTicks = 60)
    public static void vanishAndVanishBack(GameTestHelper helper) {
        SparringNinja[] p = pair(helper, "void_fist");
        SparringNinja a = p[0], b = p[1];
        b.setShiftKeyDown(true);
        helper.assertFalse(FightCore.tryVanish(b, CombatStates.get(b)), "nothing to vanish from");
        float hb = b.getHealth();
        CombatSystem.requestAttack(a, AttackInput.LIGHT);
        helper.runAfterDelay(1, () -> {
            helper.assertTrue(FightCore.dodgeKey(b, 0f, 0f, false), "sneak and dodge");
            helper.assertTrue(CombatStates.get(b).duel().pips() == FightCore.MAX_PIPS - 1, "costs a pip");
            helper.assertTrue(b.getZ() < a.getZ(), "and comes out behind the attacker");
            a.setShiftKeyDown(true);
        });
        helper.runAfterDelay(3, () -> {
            helper.assertTrue(FightCore.dodgeKey(a, 0f, 0f, false), "the one left behind answers");
            helper.assertTrue(CombatStates.get(a).duel().vanishChain() == 2, "a back-and-forth: " + CombatStates.get(a).duel().vanishChain());
        });
        helper.runAfterDelay(15, () -> {
            helper.assertTrue(b.getHealth() == hb, "nobody was hit");
            end(helper, a, b);
        });
    }

    @GameTest(template = "empty", batch = "noirm_core_pips", timeoutTicks = 200)
    public static void pipsComeBackInTheQuiet(GameTestHelper helper) {
        SparringNinja a = duellist(helper, "void_fist", 1.5f, 1.5f);
        CombatStates.get(a).duel().setPips(0);
        a.setShiftKeyDown(true);
        helper.assertFalse(FightCore.tryVanish(a, CombatStates.get(a)), "no pip, no vanish");
        helper.runAfterDelay(5, () -> {
            helper.assertTrue(CombatStates.get(a).duel().pips() == FightCore.MAX_PIPS, "no fight on: all of them are back");
            end(helper, a);
        });
    }

    @GameTest(template = "empty", batch = "noirm_core_chase", timeoutTicks = 60)
    public static void chaseAfterALaunch(GameTestHelper helper) {
        SparringNinja[] p = pair(helper, "void_fist");
        SparringNinja a = p[0], b = p[1];
        b.hurt(b.damageSources().mobAttack(a), 1f);
        b.setPos(b.position().add(0, 0, 3));
        helper.assertFalse(FightCore.tryChase(a, CombatStates.get(a)), "nobody was launched");
        FightCore.jutsuHit(a, b);
        CombatSystem.setCombatMode(a, true);
        FightCore.jutsuHit(a, b);
        b.setDeltaMovement(0, 0.6, 0.4);
        helper.runAfterDelay(2, () -> {
            double before = a.distanceTo(b);
            helper.assertTrue(FightCore.tryChase(a, CombatStates.get(a)), "a jutsu's launch opens the chase too");
            helper.assertTrue(a.distanceTo(b) < before - 0.5 && a.distanceTo(b) < 3.2, "right on them: " + before + " to " + a.distanceTo(b));
            helper.assertFalse(FightCore.tryChase(a, CombatStates.get(a)), "once per launch");
            end(helper, a, b);
        });
    }

    @GameTest(template = "empty", batch = "noirm_core_extend", timeoutTicks = 60)
    public static void chakraBuysOneMoreHit(GameTestHelper helper) {
        SparringNinja[] p = pair(helper, "void_fist");
        SparringNinja a = p[0], b = p[1];
        a.setChakra(a.maxChakra());
        float chakra = a.chakra();
        CombatState state = CombatStates.get(a);
        helper.assertFalse(FightCore.tryExtend(a, state), "nothing landed yet");
        CombatSystem.requestAttack(a, AttackInput.LIGHT);
        helper.succeedWhen(() -> {
            helper.assertTrue(b.getHealth() < b.getMaxHealth(), "waiting for the jab");
            helper.assertTrue(FightCore.tryExtend(a, state), "the landed jab is extended");
            helper.assertTrue(a.chakra() < chakra * 0.9f, "for chakra: " + chakra + " to " + a.chakra());
            helper.assertTrue(state.phase() == CombatPhase.IDLE && state.duel().extensions() == 1, "free to go on at once");
            a.discard();
            b.discard();
        });
    }

    /** A jab at the air ends the string; a jab can turn into a guard, a finisher can't. */
    @GameTest(template = "empty", batch = "noirm_core_missed", timeoutTicks = 80)
    public static void missedJabEndsTheString(GameTestHelper helper) {
        SparringNinja a = duellist(helper, "void_fist", 1.5f, 1.5f);
        CombatSystem.requestAttack(a, AttackInput.LIGHT);
        helper.runAfterDelay(7, () -> {
            CombatSystem.requestAttack(a, AttackInput.LIGHT);
            helper.assertTrue(CombatStates.get(a).comboDepth() == 0, "no string through the air: " + CombatStates.get(a).comboDepth());
            end(helper, a);
        });
    }

    @GameTest(template = "empty")
    public static void theBeatNudges(GameTestHelper helper) {
        helper.assertTrue(Math.abs(FightBeat.offset(108, 100, 8f)) < 1e-6, "a full beat later is on it");
        helper.assertTrue(Math.abs(FightBeat.offset(107, 100, 8f) + 1) < 1e-6, "a tick early");
        helper.assertTrue(Math.abs(FightBeat.offset(113, 100, 8f) + 3) < 1e-6, "three before the second beat");
        helper.succeed();
    }

    /** Three exchanges toe to toe, and the next blocked blow pushes them apart. */
    @GameTest(template = "empty", batch = "noirm_core_apart", timeoutTicks = 60)
    public static void crowdedFightersPart(GameTestHelper helper) {
        SparringNinja[] p = pair(helper, "void_fist");
        double[] before = new double[1];
        helper.runAfterDelay(4, () -> { // once they stand on the floor
            before[0] = p[0].distanceTo(p[1]);
            FightCore.separate(p[0], p[1], FightCore.SEPARATION);
        });
        helper.runAfterDelay(18, () -> {
            double moved = p[0].distanceTo(p[1]) - before[0];
            helper.assertTrue(moved > 2.2 && moved < 4.5, "about three blocks apart: " + moved);
            end(helper, p[0], p[1]);
        });
    }

    private static Player player(GameTestHelper helper, SparringNinja at) {
        Player player = helper.makeMockPlayer();
        Vec3 spot = at.position().add(0, 0, -1.6);
        player.moveTo(spot.x, spot.y, spot.z, 0f, 0f);
        face(player, at);
        ShinobiCapability.get(player).ifPresent(d -> d.flow().setMercy(false));
        return player;
    }

    @GameTest(template = "empty", batch = "noirm_core_finisher", timeoutTicks = 100)
    public static void brokenPostureOpensTheFinisher(GameTestHelper helper) {
        openFloor(helper, -4, -4, 6, 8, 4);
        SparringNinja foe = duellist(helper, "basic", 1.5f, 1.5f), other = duellist(helper, "basic", 2.8f, 1.5f);
        Player player = player(helper, foe);
        helper.assertFalse(Scenes.inScene(foe), "no scene yet");
        CombatSystem.breakPosture(foe, player);
        helper.assertTrue(CombatSystem.requestAttack(player, AttackInput.HEAVY), "heavy: the finisher");
        helper.assertTrue(Scenes.inScene(foe) && Scenes.inScene(player), "both are in it");
        float full = foe.getHealth();
        foe.hurt(foe.damageSources().mobAttack(other), 6f);
        helper.assertTrue(foe.getHealth() == full, "nobody else can touch them meanwhile");
        helper.assertTrue(StyleHeat.FINISHER <= CombatStates.get(player).duel().heat(), "and it heats the fight");
        helper.succeedWhen(() -> {
            helper.assertFalse(Scenes.inScene(foe), "waiting for its end");
            float lost = full - foe.getHealth();
            helper.assertTrue(foe.isAlive() && lost > foe.getMaxHealth() * 0.05f && lost <= foe.getMaxHealth() * 0.3f,
                    "a quarter of their health at most: " + lost + " of " + foe.getMaxHealth());
            foe.discard();
            other.discard();
            CombatStates.get(player);
        });
    }

    /** Under 30% health it kills; never with mercy on, and never someone with a name of their own. */
    @GameTest(template = "empty", batch = "noirm_core_finisher_kill", timeoutTicks = 200)
    public static void finishersKillTheWeakened(GameTestHelper helper) {
        openFloor(helper, -4, -4, 6, 8, 4);
        SparringNinja foe = duellist(helper, "basic", 1.5f, 1.5f);
        foe.setCustomName(Component.literal("Izumo"));
        Player player = player(helper, foe);
        foe.setHealth(foe.getMaxHealth() * 0.2f);
        helper.assertTrue(Scenes.start(player, foe, DuelStyle.of(player).finisher(), false), "a finisher on a named ninja");
        SparringNinja[] nobody = new SparringNinja[1];
        helper.runAfterDelay(40, () -> {
            helper.assertTrue(foe.isAlive() && foe.getHealth() >= 0.9f, "a name of their own: they live, at " + foe.getHealth());
            SparringNinja plain = nobody[0] = duellist(helper, "basic", 1.5f, 1.5f);
            foe.discard();
            plain.setHealth(plain.getMaxHealth() * 0.2f);
            player.moveTo(plain.getX(), plain.getY(), plain.getZ() - 1.6);
            helper.assertTrue(Scenes.start(player, plain, DuelStyle.of(player).finisher(), false), "and on a nobody");
        });
        helper.runAfterDelay(80, () -> {
            SparringNinja plain = nobody[0];
            helper.assertTrue(plain.isDeadOrDying() || plain.isYielded(), "dies: " + plain.getHealth());
            plain.discard();
            helper.succeed();
        });
    }

    /** Full heat, and each ultimate plays to the end, throws its target back and spends the heat. */
    @GameTest(template = "empty", batch = "noirm_core_ultimate", timeoutTicks = 400)
    public static void ultimatesSpendTheHeat(GameTestHelper helper) {
        List<String> styles = List.of("water_stream", "garou", "void_fist", "silent_killing");
        SparringNinja[][] pairs = new SparringNinja[styles.size()][];
        float[] full = new float[1];
        for (int i = 0; i < styles.size(); i++) {
            int n = i;
            String style = styles.get(i);
            helper.runAfterDelay(1 + 90L * i, () -> {
                SparringNinja a = (pairs[n] = pair(helper, style))[0];
                helper.assertFalse(Scenes.ultimate(a), style + ": not without heat");
                StyleHeat.set(a, StyleHeat.MAX);
                helper.assertTrue(StyleHeat.ready(CombatStates.get(a).duel()), "hot");
                helper.assertTrue(Scenes.ultimate(a), style + "'s ultimate");
                helper.assertTrue(CombatStates.get(a).duel().heat() == 0f, "spends it");
                full[0] = pairs[n][1].getHealth();
            });
            helper.runAfterDelay(87 + 90L * i, () -> {
                SparringNinja a = pairs[n][0], b = pairs[n][1];
                helper.assertFalse(Scenes.inScene(a), style + ": over");
                helper.assertTrue(b.isAlive() && b.getHealth() < full[0], style + " hurt them: " + b.getHealth() + " of " + full[0]);
                a.discard();
                b.discard();
                clearStrays(helper);
            });
        }
        helper.runAfterDelay(90L * styles.size(), helper::succeed);
    }

    @GameTest(template = "empty")
    public static void flowBookKeepsMercy(GameTestHelper helper) {
        var book = new com.noirm.combat.FlowBook();
        book.setMercy(true);
        book.addFinisherPrompt();
        helper.assertTrue(book.seeScene("noirm:garou_finisher") && !book.seeScene("noirm:garou_finisher"), "the title shows once");
        var again = new com.noirm.combat.FlowBook();
        again.load(book.save());
        helper.assertTrue(again.mercy() && again.finisherPrompts() == 1 && !again.seeScene("noirm:garou_finisher"), "all saved");
        helper.succeed();
    }
}
