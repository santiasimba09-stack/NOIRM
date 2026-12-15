package com.noirm.gametest;

import static com.noirm.gametest.TestKit.floor;

import com.noirm.Noirm;
import com.noirm.biju.BeastChakra;
import com.noirm.biju.BeastLife;
import com.noirm.biju.BeastMood;
import com.noirm.biju.BeastPowers;
import com.noirm.biju.BijuData;
import com.noirm.biju.BijuSystem;
import com.noirm.biju.BondStep;
import com.noirm.biju.CloakLooks;
import com.noirm.biju.TailGuard;
import com.noirm.biju.TailLash;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Pig;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * The full beast system (docs/POWERS_DESIGN.md "The beast system", 0.48): the beast's chakra pool opened by stage and
 * spent first, a dry pool ending the cloak, tails that wind up, sweep and guard, the bond ladder, moods, the true name,
 * and each beast's power.
 */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class BeastSystemGameTests {
    private static final float EPS = 0.5f;

    private BeastSystemGameTests() {}

    private static Player jinchuriki(GameTestHelper helper, int beast) {
        Player player = helper.makeMockPlayer();
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        player.moveTo(at.x, at.y, at.z, 0f, 0f);
        BijuSystem.seal(player, data(player), beast);
        data(player).biju().setUnlockedTails(beast);
        return player;
    }

    private static ShinobiData data(Player player) {
        return ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
    }

    /** Presses the cloak key until {@code tails} are drawn (the cooldown from an earlier cloak cleared first). */
    private static void drawTo(Player player, int tails) {
        BijuData biju = data(player).biju();
        if (biju.cloakStage() == 0) {
            biju.setCooldownTicks(0);
        }
        for (int i = 0; i < 12 && (biju.cloakTails() < tails || biju.cloakStage() == 0); i++) {
            BijuSystem.toggleCloak(player);
        }
    }

    private static void near(GameTestHelper helper, float expected, float actual, String what) {
        helper.assertTrue(Math.abs(expected - actual) < EPS, what + ": expected " + expected + ", got " + actual);
    }

    private static void done(GameTestHelper helper, Player player) {
        player.discard();
        CloakLooks.forget(helper.getLevel());
        helper.succeed();
    }

    /** The beast's pool is immense, the cloak opens a share of it by stage, and it's spent before your own chakra. */
    @GameTest(template = "empty", batch = "noirm_beast_chakra")
    public static void theCloakOpensTheBeastsChakraByStage(GameTestHelper helper) {
        helper.assertTrue(BeastChakra.pool(1) == 2000f && BeastChakra.pool(9) == 20000f, "One-Tail 2,000 … Nine-Tails 20,000");
        Player player = jinchuriki(helper, 9);
        ShinobiData data = data(player);
        BijuData biju = data.biju();
        biju.setBond(0);
        near(helper, 20000f, biju.beastChakra(), "a full beast before the cloak");
        helper.assertTrue(biju.lent() == 0f, "nothing on your bar yet");
        drawTo(player, 1);
        near(helper, 20000f * BeastChakra.V1_SHARE / 3f, biju.lent(), "one tail opens a third of version 1's quarter");
        drawTo(player, 3);
        near(helper, 20000f * BeastChakra.V1_SHARE, biju.lent(), "three tails: version 1's whole quarter");
        drawTo(player, 9);
        near(helper, 20000f * BeastChakra.V2_SHARE, biju.lent(), "every tail without partnership: version 2's 60 %");
        near(helper, 20000f - biju.lent(), biju.beastChakra(), "what's on your bar came out of the beast");
        // Spent first: your own bar doesn't move until the beast's chakra is gone.
        data.setChakra(50f);
        float lent = biju.lent();
        helper.assertTrue(data.tryConsumeChakra(100f), "100 is fine with the beast's chakra, though you only have 50");
        near(helper, 50f, data.getChakra(), "your own chakra untouched");
        near(helper, lent - 100f, biju.lent(), "the beast paid");
        near(helper, 50f + biju.lent(), data.getUsableChakra(), "usable = yours + the beast's");
        // Letting go returns what's left.
        float left = biju.beastChakra() + biju.lent();
        BijuSystem.endCloak(player, data);
        helper.assertTrue(biju.lent() == 0f && biju.lentMax() == 0f, "nothing lent once the cloak is off");
        near(helper, left, biju.beastChakra(), "the unspent chakra went back to the beast");
        // Partners: full Tailed Beast Mode opens all of it.
        biju.setBeastChakra(BeastChakra.pool(9));
        biju.setCooldownTicks(0);
        biju.setBond(90);
        drawTo(player, 9);
        helper.assertTrue(com.noirm.biju.BeastBond.fullMode(biju), "every tail as partners is full mode");
        near(helper, 20000f, biju.lent(), "full mode: the whole pool");
        BijuSystem.endCloak(player, data);
        done(helper, player);
    }

    /** The cloak lasts as long as the beast's chakra; dry, it fades and leaves you tired. The pool refills with the bond. */
    @GameTest(template = "empty", batch = "noirm_beast_dry")
    public static void aDryPoolEndsTheCloakAndRefillsWithTheBond(GameTestHelper helper) {
        Player player = jinchuriki(helper, 4);
        ShinobiData data = data(player);
        BijuData biju = data.biju();
        drawTo(player, 1);
        helper.assertTrue(biju.lentMax() > 0f && BeastChakra.upkeep(biju) > 0f, "the cloak burns its chakra while it's on");
        float before = biju.lent();
        helper.assertFalse(BeastChakra.tickSecond(player, data), "a full bar doesn't run dry in a second");
        near(helper, before - BeastChakra.upkeep(biju), biju.lent(), "one second's upkeep");
        biju.setLent(0.01f, biju.lentMax());
        helper.assertTrue(BeastChakra.tickSecond(player, data), "the last of it runs out");
        helper.assertTrue(biju.cloakStage() == 0, "the cloak fades");
        helper.assertTrue(player.hasEffect(MobEffects.WEAKNESS) && player.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "and you're tired");
        // Refill: a partner's beast refills three times as fast as a prisoner's.
        biju.setBond(-100);
        biju.setBeastChakra(0f);
        BeastChakra.refill(biju, 10f);
        float prisoner = biju.beastChakra();
        biju.setBond(90);
        biju.setBeastChakra(0f);
        BeastChakra.refill(biju, 10f);
        float partner = biju.beastChakra();
        helper.assertTrue(prisoner > 0f && partner > prisoner * 2.9f, "refill by bond: prisoner " + prisoner + ", partner " + partner);
        done(helper, player);
    }

    /** A free tail takes part of a hit for beast chakra; a busy one can't; a beast that hates you never guards. */
    @GameTest(template = "empty", batch = "noirm_beast_guard", timeoutTicks = 60)
    public static void freeTailsGuardForBeastChakra(GameTestHelper helper) {
        floor(helper);
        Player player = jinchuriki(helper, 9);
        BijuData biju = data(player).biju();
        biju.setBond(30);
        drawTo(player, 1);
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 2.5f, 1f, 1.5f);
        var hit = player.damageSources().mobAttack(zombie);
        float lent = biju.lent();
        helper.assertTrue(TailGuard.chance(biju) > 0f, "a trusting beast guards sometimes");
        near(helper, 10f, TailGuard.guard(player, hit, 10f, 0.99f), "a bad roll: no guard");
        float left = TailGuard.guard(player, hit, 10f, 0f);
        near(helper, 10f * (1f - TailGuard.GUARD_SHARE), left, "the tail takes its share");
        near(helper, lent - 10f * TailGuard.GUARD_SHARE * TailGuard.COST_PER_DAMAGE, biju.lent(), "and costs beast chakra");
        helper.assertTrue(TailLash.freeTails(player) == 0, "the only tail is busy guarding");
        near(helper, 10f, TailGuard.guard(player, hit, 10f, 0f), "so the next hit gets through");
        TailLash.landAll(player);
        helper.assertTrue(TailLash.freeTails(player) == 1, "the tail is back");
        // An arrow: swatted out of the air.
        Arrow arrow = new Arrow(helper.getLevel(), zombie);
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 2, 2.5));
        arrow.moveTo(at.x, at.y, at.z);
        helper.getLevel().addFreshEntity(arrow);
        helper.assertTrue(TailGuard.deflect(player, arrow, 4f, 0f) && arrow.isRemoved(), "the tail swats the arrow away");
        arrow.discard();
        TailLash.landAll(player);
        // A prisoner's beast lets you take it.
        biju.setBond(-100);
        helper.assertTrue(TailGuard.chance(biju) == 0f, "a beast that hates you never guards");
        near(helper, 10f, TailGuard.guard(player, hit, 10f, 0f), "even with a perfect roll");
        // Shukaku's sand takes more.
        helper.assertTrue(BeastPowers.guardShare(1) > TailGuard.GUARD_SHARE && BeastPowers.guardBonus(1) > 0f, "Shukaku guards more and takes more");
        BijuSystem.endCloak(player, data(player));
        zombie.discard();
        done(helper, player);
    }

    /** Tails wind up before they land; three enemies in reach get one sweep; your hit sends a slam. */
    @GameTest(template = "empty", batch = "noirm_beast_sweep", timeoutTicks = 60)
    public static void tailsWindUpAndSweepACrowd(GameTestHelper helper) {
        floor(helper);
        Player player = jinchuriki(helper, 9);
        BijuData biju = data(player).biju();
        biju.setBond(0);
        drawTo(player, 3);
        Zombie a = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 0.5f, 1f, 0.5f);
        Zombie b = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 2.5f, 1f, 0.5f);
        Zombie c = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 2.5f, 1f, 2.5f);
        float full = a.getHealth();
        TailLash.ready(player);
        TailLash.tick(player);
        helper.assertTrue(TailLash.pending(player).size() == 1 && TailLash.pending(player).get(0).kind() == TailLash.Kind.SWEEP,
                "three in reach: a sweep, " + TailLash.pending(player));
        helper.assertTrue(TailLash.Kind.SWEEP.windup(9) > TailLash.Kind.SWEEP.windup(1), "heavier stages swing slower");
        helper.assertTrue(a.getHealth() == full, "nothing lands during the wind-up");
        TailLash.landAll(player);
        helper.assertTrue(a.getHealth() < full && b.getHealth() < full && c.getHealth() < full, "the sweep catches all three");
        helper.assertTrue(TailLash.lengthScale(2, false) > TailLash.lengthScale(1, false), "version 2's tails are bigger");
        TailLash.ready(player);
        TailLash.tick(player);
        helper.assertFalse(TailLash.pending(player).isEmpty(), "the next strike winds up");
        BijuSystem.endCloak(player, data(player));
        helper.assertTrue(TailLash.pending(player).isEmpty(), "letting the cloak go cancels strikes on their way");
        a.discard();
        b.discard();
        c.discard();
        done(helper, player);
    }

    /** The bond ladder, the beast's moods and its true name. */
    @GameTest(template = "empty", batch = "noirm_beast_life")
    public static void theBeastHasMoodsAndAName(GameTestHelper helper) {
        helper.assertTrue(BondStep.of(-100) == BondStep.PRISONER && BondStep.of(0) == BondStep.WARY && BondStep.of(85) == BondStep.PARTNER,
                "six steps on the old -100 … 100 bond");
        Player player = jinchuriki(helper, 9);
        ShinobiData data = data(player);
        BijuData biju = data.biju();
        helper.assertFalse(biju.knowsName(), "a new beast keeps its name to itself");
        biju.setBond(-60);
        BeastLife.tickSecond(player, data, false);
        helper.assertTrue(biju.mood() == BeastMood.ANGRY, "a hated host makes it angry: " + biju.mood());
        biju.setBond(30);
        biju.setMood(BeastMood.CALM, 0L);
        float trusting = TailGuard.chance(biju);
        BeastLife.feel(player, biju, BeastMood.ANGRY);
        helper.assertTrue(TailGuard.chance(biju) < trusting, "an angry beast guards less");
        BeastLife.feel(player, biju, BeastMood.PROUD);
        helper.assertTrue(TailGuard.chance(biju) > trusting, "a proud one more");
        biju.setBond(45);
        com.noirm.biju.BeastBond.changeBond(player, biju, 10);
        helper.assertTrue(BondStep.of(biju.bond()) == BondStep.ALLY, "an ally now: " + biju.bond());
        helper.assertTrue(biju.knowsName(), "and it tells you its name");
        helper.assertTrue(BeastLife.Tone.of(-60) == BeastLife.Tone.HOSTILE && BeastLife.Tone.of(60) == BeastLife.Tone.WARM, "it talks as it feels");
        helper.assertTrue(BeastLife.voice(player, biju, BeastLife.Event.CLOAK), "it speaks");
        helper.assertFalse(BeastLife.voice(player, biju, BeastLife.Event.CLOAK), "but not twice in a minute");
        done(helper, player);
    }

    /** Each beast's power comes with its tails: Matatabi's fire, Saiken's acid, Isobu's shell, Kokuō's knockback. */
    @GameTest(template = "empty", batch = "noirm_beast_powers", timeoutTicks = 60)
    public static void eachBeastHasItsOwnPower(GameTestHelper helper) {
        floor(helper);
        Player player = jinchuriki(helper, 2);
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 2.5f, 1f, 1.5f);
        helper.assertFalse(zombie.isOnFire(), "not burning yet");
        TailLash.lash(player, zombie, 1, 0);
        helper.assertTrue(zombie.isOnFire(), "Matatabi's tails burn");
        BijuSystem.seal(player, data(player), 6);
        zombie.clearFire();
        zombie.invulnerableTime = 0;
        TailLash.lash(player, zombie, 1, 0);
        helper.assertTrue(zombie.hasEffect(MobEffects.WITHER), "Saiken's acid eats the undead (poison can't)");
        Pig pig = helper.spawnWithNoFreeWill(EntityType.PIG, 2.5f, 1f, 2.5f);
        TailLash.lash(player, pig, 1, 0);
        helper.assertTrue(pig.hasEffect(MobEffects.POISON), "Saiken's tails poison the living");
        pig.discard();
        BijuSystem.seal(player, data(player), 3);
        drawTo(player, 1);
        float isobu = BijuSystem.defenseMultiplier(player);
        BijuSystem.endCloak(player, data(player));
        BijuSystem.seal(player, data(player), 2);
        data(player).biju().setUnlockedTails(2);
        drawTo(player, 1);
        helper.assertTrue(isobu < BijuSystem.defenseMultiplier(player), "Isobu's shell takes more off");
        BijuSystem.endCloak(player, data(player));
        helper.assertTrue(BeastPowers.knockback(5) > 1f && BeastPowers.extraReach(8) > 0f && BeastPowers.refill(9) > 1f,
                "Kokuō knocks far, Gyūki reaches further, Kurama refills fastest");
        zombie.discard();
        done(helper, player);
    }
}