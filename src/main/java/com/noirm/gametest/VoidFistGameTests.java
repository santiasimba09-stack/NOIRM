package com.noirm.gametest;

import static com.noirm.gametest.TestKit.*;
import static com.noirm.gametest.WaterStreamKit.near;
import static com.noirm.gametest.WaterStreamKit.ninja;
import static com.noirm.gametest.WaterStreamKit.same;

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
import com.noirm.combat.MoveFlow;
import com.noirm.combat.StyleSystem;
import com.noirm.combat.VoidFistStyle;
import com.noirm.entity.SparringNinja;
import com.noirm.master.MasterPerks;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingHurtEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** Suiryu's Void Fist (combat.VoidFistStyle): Torque, its release, Hard Point, Legs Only and Earth Splitter. */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class VoidFistGameTests {
    private VoidFistGameTests() {}

    static final String SUIRYU = "noirm:suiryu";

    static MoveFlow flow(String move) {
        return CombatData.move(Noirm.id("void_fist/" + move)).flow().orElseThrow();
    }

    /** Four positions, a Torque bar, fist trails, the Hard Return counter; the spinning moves land a kick a beat. */
    @GameTest(template = "empty")
    public static void voidFistLoads(GameTestHelper helper) {
        CombatStyle style = CombatData.style(VoidFistStyle.STYLE);
        helper.assertTrue(style != null && style.flow().isPresent(), "Void Fist is a flow style");
        FlowStyle flow = style.flow().get();
        helper.assertTrue(flow.positions().stream().map(FlowStyle.Position::id).toList()
                .equals(List.of("loose", "coil", "root", "spin")), "four positions: " + flow.positions());
        helper.assertTrue("torque".equals(flow.resource()), "a Torque bar");
        helper.assertTrue("noirm:silent_killing".equals(flow.beats()), "Void Fist reads Silent Killing: " + flow.beats());
        same(helper, VoidFistStyle.COUNTER, style.counterMove(), "a parry answers with the Hard Return");
        helper.assertTrue(flow("air_barrage").palms() == 4, "the air barrage: four kicks");
        helper.assertTrue(flow("void_tempest").palms() == 3 && flow("void_tempest").weight() == MoveFlow.Weight.FINISHER,
                "Void Tempest: a three-kick finisher");
        helper.assertTrue(flow("stomp").weight() == MoveFlow.Weight.BREAK && "root".equals(flow("stomp").end()),
                "the stomp is Root's break and keeps you rooted");
        helper.assertTrue("spin".equals(flow("rising_dragon").end()), "the rising twist after the stomp turns you into Spin");
        helper.assertTrue(FlowSystem.HOOKS.get(VoidFistStyle.STYLE) == VoidFistStyle.HOOKS, "the style's rules are registered");
        helper.succeed();
    }

    /** Every lesson of Suiryu's teaches something the game knows (a perk missing from MasterPerks can't be learned). */
    @GameTest(template = "empty")
    public static void suiryusLessonsAreReal(GameTestHelper helper) {
        com.noirm.master.MasterDefinition suiryu = com.noirm.master.MasterData.get(ResourceLocation.tryParse(SUIRYU));
        helper.assertTrue(suiryu != null && suiryu.lessons().size() == 3, "Suiryu teaches three lessons");
        for (com.noirm.master.MasterDefinition.Lesson lesson : suiryu.lessons()) {
            helper.assertTrue(MasterPerks.known(lesson), "a real perk: " + lesson.id());
        }
        // and every master's perk or service lesson, so the next style's can't slip through the same way
        com.noirm.master.MasterData.all().forEach((id, def) -> def.lessons().forEach(lesson -> {
            if (!lesson.teachesJutsu() && !lesson.teachesStyle()) {
                helper.assertTrue(MasterPerks.known(lesson), id + "'s lesson " + lesson.id() + " teaches a perk or service the game knows");
            }
        }));
        helper.assertTrue(CombatData.move(VoidFistStyle.EARTH_SPLITTER).hit().guardBreak(), "Earth Splitter goes through any guard");
        helper.assertFalse(FlowSystem.deckable(VoidFistStyle.STYLE, Noirm.id("void_fist/snap_kick")),
                "the Legs Only kicks are the lesson's, not a deck pick");
        helper.assertTrue(FlowSystem.deckable(VoidFistStyle.STYLE, Noirm.id("void_fist/heel_drop")), "Spin's own kicks are");
        helper.succeed();
    }

    /** Each landed move winds Torque once (a break more, a guarded blow a little); a clean blow taken shakes it loose. */
    @GameTest(template = "empty")
    public static void torqueWindsAndShakesLoose(GameTestHelper helper) {
        SparringNinja vf = ninja(helper, "void_fist", 1.5f, 0.5f);
        SparringNinja foe = ninja(helper, "basic", 1.5f, 1.7f);
        SparringNinja other = ninja(helper, "basic", 0.5f, 1.7f);
        CombatState state = CombatStates.get(vf);
        ResourceLocation jab = Noirm.id("void_fist/flick_jab");
        VoidFistStyle.HOOKS.onHitLanded(vf, state, foe, jab, false);
        near(helper, VoidFistStyle.TORQUE_HIT, VoidFistStyle.torque(state), "a jab winds it");
        VoidFistStyle.HOOKS.onHitLanded(vf, state, other, jab, false);
        near(helper, VoidFistStyle.TORQUE_HIT, VoidFistStyle.torque(state), "the same move on a second foe winds nothing more");
        VoidFistStyle.newMove(state);
        VoidFistStyle.HOOKS.onHitLanded(vf, state, foe, Noirm.id("void_fist/corkscrew"), false);
        near(helper, VoidFistStyle.TORQUE_HIT + VoidFistStyle.TORQUE_BREAK, VoidFistStyle.torque(state), "a break winds more");
        VoidFistStyle.newMove(state);
        VoidFistStyle.HOOKS.onHitLanded(vf, state, foe, jab, true);
        near(helper, 25f, VoidFistStyle.torque(state), "into a guard: a little");
        CombatState foeState = CombatStates.get(foe);
        CombatMove basicJab = CombatData.move(Noirm.id("basic/jab"));
        VoidFistStyle.HOOKS.onHitTaken(vf, state, foe, foeState, Noirm.id("basic/jab"), basicJab, true);
        near(helper, 25f, VoidFistStyle.torque(state), "a blow he guards costs nothing");
        VoidFistStyle.setTorque(vf, 70f);
        VoidFistStyle.HOOKS.onHitTaken(vf, state, foe, foeState, Noirm.id("basic/jab"), basicJab, false);
        VoidFistStyle.HOOKS.onHitTaken(vf, state, foe, foeState, Noirm.id("basic/jab"), basicJab, false);
        near(helper, 70f - VoidFistStyle.TORQUE_HIT_TAKEN, VoidFistStyle.torque(state), "one blow (a flood's palms) shakes it once");
        VoidFistStyle.newMove(state);
        VoidFistStyle.HOOKS.onHitTaken(vf, state, foe, foeState, Noirm.id("basic/jab"), basicJab, false);
        near(helper, 70f - 2 * VoidFistStyle.TORQUE_HIT_TAKEN, VoidFistStyle.torque(state), "a new blow shakes it again");
        VoidFistStyle.newMove(state);
        VoidFistStyle.HOOKS.onHitTaken(vf, state, foe, foeState, Noirm.id("basic/jab"), basicJab, false);
        near(helper, 0f, VoidFistStyle.torque(state), "never below 0");
        VoidFistStyle.setTorque(vf, 99f);
        VoidFistStyle.newMove(state);
        VoidFistStyle.HOOKS.onHitLanded(vf, state, foe, jab, false);
        near(helper, VoidFistStyle.TORQUE_MAX, VoidFistStyle.torque(state), "the bar stops at 100");
        vf.discard();
        foe.discard();
        other.discard();
        helper.succeed();
    }

    /**
     * The constant flow: a finisher is plain and keeps the bar until it's full. With a full bar the finisher releases
     * it: the bar empties as it starts, its hits are 1.6x, and the payoff comes on its first clean contact only.
     */
    @GameTest(template = "empty")
    public static void aFullBarReleases(GameTestHelper helper) {
        SparringNinja vf = ninja(helper, "void_fist", 1.5f, 0.5f);
        SparringNinja foe = ninja(helper, "void_fist", 1.5f, 1.7f);
        CombatState state = CombatStates.get(vf);
        ResourceLocation spiral = Noirm.id("void_fist/void_spiral");
        VoidFistStyle.setTorque(vf, 60f);
        VoidFistStyle.HOOKS.onMoveStart(vf, state, spiral, flow("void_spiral"));
        near(helper, 60f, VoidFistStyle.torque(state), "under a full bar the finisher keeps it");
        near(helper, 1f, VoidFistStyle.HOOKS.damageMultiplier(vf, state, spiral, foe), "and hits plain");
        VoidFistStyle.HOOKS.onHitLanded(vf, state, foe, spiral, false);
        near(helper, 60f + VoidFistStyle.TORQUE_BREAK, VoidFistStyle.torque(state), "a plain finisher winds like a break");
        VoidFistStyle.setTorque(vf, VoidFistStyle.TORQUE_MAX);
        VoidFistStyle.HOOKS.onMoveStart(vf, state, spiral, flow("void_spiral"));
        near(helper, 0f, VoidFistStyle.torque(state), "a full bar: the finisher empties it");
        near(helper, VoidFistStyle.RELEASE_DAMAGE, VoidFistStyle.HOOKS.damageMultiplier(vf, state, spiral, foe),
                "and its hits carry all of it");
        VoidFistStyle.HOOKS.onHitLanded(vf, state, foe, spiral, true);
        near(helper, 0f, VoidFistStyle.torque(state), "a release winds nothing");
        helper.assertFalse(VoidFistStyle.releasePaid(state), "a guarded release pays nothing");
        VoidFistStyle.HOOKS.onHitLanded(vf, state, foe, spiral, false);
        helper.assertTrue(VoidFistStyle.releasePaid(state), "the first clean contact pays it");
        ResourceLocation jab = Noirm.id("void_fist/flick_jab");
        VoidFistStyle.HOOKS.onMoveStart(vf, state, jab, flow("flick_jab"));
        near(helper, 1f, VoidFistStyle.HOOKS.damageMultiplier(vf, state, spiral, foe), "the next move spends the release");
        // the canon pair: the Rising Dragon straight off a Stomp that landed hits harder; not off anything else
        VoidFistStyle.newMove(state);
        VoidFistStyle.HOOKS.onHitLanded(vf, state, foe, VoidFistStyle.STOMP, false);
        VoidFistStyle.HOOKS.onMoveStart(vf, state, VoidFistStyle.RISING_DRAGON, flow("rising_dragon"));
        near(helper, VoidFistStyle.LINK_DAMAGE, VoidFistStyle.HOOKS.damageMultiplier(vf, state, VoidFistStyle.RISING_DRAGON, foe),
                "the stomp, then the rising twist");
        CombatState foeState = CombatStates.get(foe);
        VoidFistStyle.HOOKS.onMoveStart(foe, foeState, VoidFistStyle.RISING_DRAGON, flow("rising_dragon"));
        near(helper, 1f, VoidFistStyle.HOOKS.damageMultiplier(foe, foeState, VoidFistStyle.RISING_DRAGON, vf), "with no stomp before it: plain");
        vf.discard();
        foe.discard();
        helper.succeed();
    }

    /** Torque holds while he keeps landing; two seconds without a blow and it bleeds away. Leaving the style empties it. */
    @GameTest(template = "empty")
    public static void torqueBleedsWhenIdle(GameTestHelper helper) {
        SparringNinja vf = ninja(helper, "void_fist", 1.5f, 0.5f);
        SparringNinja foe = ninja(helper, "basic", 1.5f, 1.7f);
        CombatState state = CombatStates.get(vf);
        VoidFistStyle.setTorque(vf, 50f);
        VoidFistStyle.HOOKS.onHitLanded(vf, state, foe, Noirm.id("void_fist/flick_jab"), false);
        long now = vf.level().getGameTime();
        VoidFistStyle.HOOKS.tick(vf, state, state.fight(), now + VoidFistStyle.TORQUE_IDLE_TICKS);
        near(helper, 50f + VoidFistStyle.TORQUE_HIT, VoidFistStyle.torque(state), "kept while the blows keep coming");
        VoidFistStyle.HOOKS.tick(vf, state, state.fight(), now + VoidFistStyle.TORQUE_IDLE_TICKS + 1);
        near(helper, 50f + VoidFistStyle.TORQUE_HIT - VoidFistStyle.TORQUE_BLEED, VoidFistStyle.torque(state), "then it bleeds");
        VoidFistStyle.HOOKS.onStyleLeft(vf, state, state.fight());
        near(helper, 0f, VoidFistStyle.torque(state), "drawing a weapon empties the bar (no banking it)");
        vf.discard();
        foe.discard();
        helper.succeed();
    }

    /**
     * Hard Point: a parry jars the attacker's balance and winds Torque, a perfect one more, and a held guard lets less
     * through. A player needs the lesson, but the drill counts every parry in the style, before it too.
     */
    @GameTest(template = "empty")
    public static void hardPointJarsTheAttacker(GameTestHelper helper) {
        SparringNinja vf = ninja(helper, "void_fist", 1.5f, 0.5f);
        SparringNinja foe = ninja(helper, "basic", 1.5f, 1.7f);
        CombatState state = CombatStates.get(vf);
        CombatState foeState = CombatStates.get(foe);
        float before = foeState.posture();
        VoidFistStyle.HOOKS.onParried(vf, state, foe, foeState, false);
        near(helper, before + VoidFistStyle.HARD_POINT_POSTURE, foeState.posture(), "a parry jars their balance");
        near(helper, VoidFistStyle.TORQUE_HARD_POINT * 0.5f, VoidFistStyle.torque(state), "and winds a little Torque");
        VoidFistStyle.HOOKS.onParried(vf, state, foe, foeState, true);
        near(helper, before + VoidFistStyle.HARD_POINT_POSTURE + VoidFistStyle.HARD_POINT_PERFECT_POSTURE, foeState.posture(),
                "a perfect one jars it more");
        near(helper, VoidFistStyle.TORQUE_HARD_POINT * 1.5f, VoidFistStyle.torque(state), "and winds the full amount");
        near(helper, VoidFistStyle.HARD_POINT_GLANCE, VoidFistStyle.HOOKS.guardGlance(vf, state, foe),
                "for a second after a parry, a held guard is hardened too");
        SparringNinja fresh = ninja(helper, "void_fist", 0.5f, 0.5f);
        near(helper, 1f, VoidFistStyle.HOOKS.guardGlance(fresh, CombatStates.get(fresh), foe), "but not before any parry");
        fresh.discard();

        Player player = helper.makeMockPlayer();
        StyleSystem.grant(player, VoidFistStyle.STYLE);
        helper.assertTrue(StyleSystem.choose(player, VoidFistStyle.STYLE), "Void Fist chosen");
        ShinobiData data = ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
        com.noirm.master.MasterDefinition suiryu = com.noirm.master.MasterData.get(ResourceLocation.tryParse(SUIRYU));
        com.noirm.master.LessonTrials.start(player, data, ResourceLocation.tryParse(SUIRYU), suiryu, suiryu.lesson("hard_point").orElseThrow());
        CombatState ps = CombatStates.get(player);
        float foeBefore = foeState.posture();
        VoidFistStyle.HOOKS.onParried(player, ps, foe, foeState, true);
        near(helper, foeBefore, foeState.posture(), "no lesson, no Hard Point");
        near(helper, 1f, VoidFistStyle.HOOKS.guardGlance(player, ps, foe), "nor a hardened guard");
        com.noirm.master.LessonTrials.State trial = data.masters().trial(SUIRYU, "hard_point");
        helper.assertTrue(trial != null && trial.progress > 0f, "but the drill counts the parry: " + (trial == null ? "no trial" : trial.progress));
        data.masters().learn(SUIRYU, "hard_point");
        VoidFistStyle.HOOKS.onParried(player, ps, foe, foeState, true);
        near(helper, foeBefore + VoidFistStyle.HARD_POINT_PERFECT_POSTURE, foeState.posture(), "the first lesson: Hard Point");
        vf.discard();
        foe.discard();
        helper.succeed();
    }

    /**
     * Legs Only (the second lesson): against a foe slower to read every punch is a kick (the real deck resolve, the
     * finishers, the counter), and he holds back (softer); against an equal, the fists stay. Earth Splitter (the third):
     * Root's finisher, through a guard.
     */
    @GameTest(template = "empty")
    public static void lessonsOpenTheMoves(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        StyleSystem.grant(player, VoidFistStyle.STYLE);
        helper.assertTrue(StyleSystem.choose(player, VoidFistStyle.STYLE), "Void Fist chosen");
        ShinobiData data = ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
        data.setSpeed(60f);
        data.setTaijutsu(60f);
        CombatState state = CombatStates.get(player);
        SparringNinja weak = ninja(helper, "basic", 1.5f, 1.7f);
        weak.setCombatStats(ShinobiData.DEFAULT_STAT, ShinobiData.DEFAULT_STAT);
        helper.assertTrue(com.noirm.combat.Perception.slowFactor(player, weak) >= VoidFistStyle.LEGS_ONLY_SLOW,
                "the ninja is slower to read than a 60/60 player: " + com.noirm.combat.Perception.slowFactor(player, weak));
        helper.assertFalse(VoidFistStyle.legsOnly(player, weak), "no lesson: fists, whoever it is");
        FlowStyle flow = FlowSystem.flowOf(player);
        FlowStyle.Position root = flow.position(VoidFistStyle.ROOT);
        same(helper, null, VoidFistStyle.HOOKS.finisherOverride(player, state, root), "Root Breaker before the third lesson");
        data.masters().learn(SUIRYU, "hard_point");
        data.masters().learn(SUIRYU, "legs_only");
        helper.assertTrue(VoidFistStyle.legsOnly(player, weak), "the second lesson: legs only against the slower foe");
        near(helper, VoidFistStyle.LEGS_ONLY_DAMAGE, VoidFistStyle.HOOKS.damageMultiplier(player, state, Noirm.id("void_fist/snap_kick"), weak),
                "softer: he's holding back");
        // the real deck: the fight's partner is the weak ninja once they trade a blow
        state.fight().setPartner(weak);
        state.setFlowPosition(VoidFistStyle.LOOSE);
        same(helper, Noirm.id("void_fist/snap_kick"), FlowSystem.resolve(player, state, null, AttackInput.LIGHT), "Loose's light is a kick");
        same(helper, Noirm.id("void_fist/switch_kick"), FlowSystem.resolve(player, state, null, AttackInput.HEAVY), "Loose's heavy too");
        state.setFlowPosition(VoidFistStyle.ROOT);
        same(helper, Noirm.id("void_fist/root_kick"), FlowSystem.resolve(player, state, null, AttackInput.LIGHT), "Root's palm is a kick");
        same(helper, Noirm.id("void_fist/rising_heel"), VoidFistStyle.HOOKS.deckOverride(player, state, root, "third"),
                "and the rising punch a rising heel");
        same(helper, null, VoidFistStyle.HOOKS.deckOverride(player, state, root, "heavy"), "the Stomp is a leg already");
        same(helper, Noirm.id("void_fist/crescent_kick"), VoidFistStyle.HOOKS.finisherOverride(player, state, flow.position(VoidFistStyle.LOOSE)),
                "Loose's finisher is a kick");
        same(helper, VoidFistStyle.RETURN_KICK, VoidFistStyle.HOOKS.counterOverride(player, state), "and the counter");
        VoidFistStyle.HOOKS.onHitLanded(player, state, weak, Noirm.id("void_fist/snap_kick"), false);
        near(helper, VoidFistStyle.TORQUE_HIT, VoidFistStyle.torque(state), "a kick winds like any jab");
        data.setSpeed(ShinobiData.DEFAULT_STAT);
        data.setTaijutsu(ShinobiData.DEFAULT_STAT);
        helper.assertFalse(VoidFistStyle.legsOnly(player, weak), "against an equal (both 10/10): fists");
        state.setFlowPosition(VoidFistStyle.LOOSE);
        same(helper, Noirm.id("void_fist/flick_jab"), FlowSystem.resolve(player, state, null, AttackInput.LIGHT), "the fists are back");
        same(helper, null, VoidFistStyle.HOOKS.counterOverride(player, state), "and the Hard Return");
        data.masters().learn(SUIRYU, "earth_splitter");
        same(helper, VoidFistStyle.EARTH_SPLITTER, VoidFistStyle.HOOKS.finisherOverride(player, state, root), "the third lesson");
        same(helper, null, VoidFistStyle.HOOKS.finisherOverride(player, state, flow.position(VoidFistStyle.LOOSE)), "Root's alone");
        helper.assertFalse(VoidFistStyle.HOOKS.copyable(VoidFistStyle.EARTH_SPLITTER), "Garou can't steal a lesson by watching it");
        helper.assertTrue(MasterPerks.has(player, VoidFistStyle.PERK_EARTH_SPLITTER), "Suiryu's lessons are perks");
        weak.discard();
        helper.succeed();
    }

    /**
     * Through real presses: Spin's heavy is the air barrage, four kicks land, and it winds the bar once, as a break
     * (the kicks are one move).
     */
    @GameTest(template = "empty", batch = "noirm_vf_barrage", timeoutTicks = 100)
    public static void theAirBarrageLandsFourKicks(GameTestHelper helper) {
        SparringNinja vf = steady(ninja(helper, "void_fist", 1.5f, 0.5f));
        SparringNinja target = steady(ninja(helper, "basic", 1.5f, 1.7f));
        target.setInvulnerable(false);
        face(vf, target);
        face(target, vf);
        CombatState state = CombatStates.get(vf);
        state.setFlowPosition(VoidFistStyle.SPIN);
        helper.assertTrue(CombatSystem.requestAttack(vf, AttackInput.HEAVY), "the barrage starts");
        same(helper, VoidFistStyle.AIR_BARRAGE, state.moveId(), "Spin's heavy is the air barrage");
        int[] hits = {0};
        java.util.function.Consumer<LivingHurtEvent> hurt = e -> {
            if (e.getEntity() == target) {
                hits[0]++;
            }
        };
        java.util.function.Consumer<LivingHurtEvent> listener = listen(helper, LivingHurtEvent.class, 100, hurt);
        helper.succeedWhen(() -> {
            helper.assertTrue(state.phase() != CombatPhase.WINDUP && state.phase() != CombatPhase.ACTIVE, "the barrage is over");
            MinecraftForge.EVENT_BUS.unregister(listener);
            helper.assertTrue(hits[0] == 4, "four kicks landed: " + hits[0]);
            near(helper, VoidFistStyle.TORQUE_BREAK, VoidFistStyle.torque(state), "wound once, as a break");
            clearAround(helper);
        });
    }
}
