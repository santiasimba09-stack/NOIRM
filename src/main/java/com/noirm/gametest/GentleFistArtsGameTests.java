package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.clan.Clan;
import com.noirm.clan.ClanSystem;
import com.noirm.combat.CombatSystem;
import com.noirm.dojutsu.Byakugan;
import com.noirm.combat.CombatStates;
import com.noirm.dojutsu.GentleFistArts;
import com.noirm.dojutsu.Tenketsu;
import com.noirm.dojutsu.XRayScanner;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Wave "Hyūga": the Gentle Fist's own arts (targeted tenketsu, organ strikes, chakra burst, reopening points, palm
 * parry) and the Byakugan lag fix (the x-ray scanned a slice per tick).
 */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class GentleFistArtsGameTests {
    private static final String BATCH = "noirm_gentle_fist_arts";

    private GentleFistArtsGameTests() {}

    private static SparringNinja ninja(GameTestHelper helper, float x, float z, Clan clan) {
        for (int bx = 0; bx < 3; bx++) {
            for (int bz = 0; bz < 3; bz++) {
                helper.setBlock(new BlockPos(bx, 0, bz), Blocks.STONE);
            }
        }
        SparringNinja ninja = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), x, 1f, z);
        ninja.setCombatStyle(com.noirm.combat.CombatData.DEFAULT_STYLE);
        ninja.joinClan(clan);
        return ninja;
    }

    /** Four gates of six points: each shuts something down when its last point closes, and they open again with rest. */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 100)
    public static void theFourGates(GameTestHelper helper) {
        helper.assertTrue(GentleFistArts.gateAt(0.1f) == Tenketsu.Gate.LEGS, "low is the legs");
        helper.assertTrue(GentleFistArts.gateAt(0.6f) == Tenketsu.Gate.CHEST, "the middle is the chest");
        helper.assertTrue(GentleFistArts.gateAt(0.8f) == Tenketsu.Gate.ARMS, "the shoulders are the arms");
        helper.assertTrue(GentleFistArts.gateAt(0.95f) == Tenketsu.Gate.HEAD, "the crown is the head");
        SparringNinja hyuga = ninja(helper, 0.5f, 0.5f, TestClans.BYAKUGAN);
        SparringNinja target = ninja(helper, 2.5f, 2.5f, TestClans.PLAIN);
        CombatSystem.setGuard(target, true);
        Tenketsu.close(hyuga, target, Tenketsu.Gate.ARMS, 5f);
        helper.assertFalse(Tenketsu.shut(target, Tenketsu.Gate.ARMS), "five of six: the arms still hold");
        Tenketsu.close(hyuga, target, Tenketsu.Gate.ARMS, 1f);
        helper.assertTrue(Byakugan.armsHang(target), "the sixth: they hang");
        helper.assertFalse(CombatStates.get(target).isGuarding(), "and the guard falls");
        Tenketsu.close(hyuga, target, Tenketsu.Gate.LEGS, 7f);
        helper.assertTrue(Tenketsu.shut(target, Tenketsu.Gate.LEGS), "the legs go limp");
        helper.assertTrue(Tenketsu.closed(target, Tenketsu.Gate.CHEST) == 1f, "what doesn't fit goes on to the next gate: " + Tenketsu.closed(target, Tenketsu.Gate.CHEST));
        helper.runAfterDelay(14, () -> {
            helper.assertTrue(target.hasEffect(MobEffects.MOVEMENT_SLOWDOWN), "limp legs are slow");
            Tenketsu.reopen(target, 24f);
            helper.assertFalse(Tenketsu.shut(target, Tenketsu.Gate.LEGS) || Byakugan.armsHang(target), "opened again");
            hyuga.discard();
            target.discard();
            helper.succeed();
        });
    }

    /** "They die from chakra depletion": the 24th point closes, they fall to their knees, and it is over. A giant only reels. */
    @GameTest(template = "empty", batch = "noirm_gentle_fist_end", timeoutTicks = 120)
    public static void theLastPointKills(GameTestHelper helper) {
        SparringNinja hyuga = ninja(helper, 0.5f, 0.5f, TestClans.BYAKUGAN);
        SparringNinja target = ninja(helper, 2.5f, 2.5f, TestClans.PLAIN);
        SparringNinja giant = ninja(helper, 0.5f, 2.5f, TestClans.PLAIN);
        giant.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(Tenketsu.GIANT_HEALTH);
        giant.setHealth(giant.getMaxHealth());
        Tenketsu.closeAll(hyuga, target, 20f);
        helper.assertFalse(Tenketsu.depleting(target), "four still open");
        Tenketsu.closeAll(hyuga, target, 4f);
        helper.assertTrue(Tenketsu.depleting(target) && target.isAlive(), "all 24 closed: on their knees");
        Tenketsu.closeAll(hyuga, giant, 24f);
        helper.assertTrue(giant.isAlive() && !Tenketsu.depleting(giant), "a giant doesn't die of it");
        helper.assertTrue(giant.getHealth() < giant.getMaxHealth() && Tenketsu.closed(giant) == 0f, "it loses a share of its life and its points burst open");
        helper.runAfterDelay(Tenketsu.DEPLETION + 6, () -> {
            helper.assertFalse(target.isAlive(), "the chakra is gone, and they with it");
            hyuga.discard();
            giant.discard();
            helper.succeed();
        });
    }

    /** The class decides how much a palm closes. */
    @GameTest(template = "empty", batch = BATCH)
    public static void aStrongerBodyHoldsItsPoints(GameTestHelper helper) {
        SparringNinja hyuga = ninja(helper, 0.5f, 0.5f, TestClans.BYAKUGAN);
        SparringNinja target = ninja(helper, 2.5f, 2.5f, TestClans.PLAIN);
        float even = Tenketsu.resistance(hyuga, target);
        target.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH).setBaseValue(160);
        target.setHealth(160);
        target.setCombatStats(90, 90);
        float far = Tenketsu.resistance(hyuga, target);
        helper.assertTrue(even <= 1.25f && far < even && far >= 0.2f, "harder to close on someone stronger: " + even + " -> " + far);
        hyuga.discard();
        target.discard();
        helper.succeed();
    }

    /** A heavy hit leaves the organs bleeding: damage keeps coming for a few seconds. */
    @GameTest(template = "empty", batch = BATCH, timeoutTicks = 120)
    public static void organStrikeBleeds(GameTestHelper helper) {
        SparringNinja hyuga = ninja(helper, 0.5f, 0.5f, TestClans.BYAKUGAN);
        SparringNinja target = ninja(helper, 2.5f, 2.5f, TestClans.PLAIN);
        float start = target.getHealth();
        GentleFistArts.organStrike(hyuga, target, 8f);
        helper.assertTrue(GentleFistArts.bleeding(target), "bleeding inside");
        helper.runAfterDelay(50, () -> {
            helper.assertTrue(target.getHealth() < start - 1f, "the bleed hurt: " + start + " -> " + target.getHealth());
            hyuga.discard();
            target.discard();
            helper.succeed();
        });
    }

    /** Pushing chakra into someone forming hand seals breaks the jutsu. */
    @GameTest(template = "empty", batch = BATCH)
    public static void chakraBurstBreaksSeals(GameTestHelper helper) {
        Player caster = helper.makeMockPlayer();
        caster.getAbilities().instabuild = false;
        ShinobiData data = ShinobiCapability.get(caster).orElseThrow();
        ClanSystem.assign(caster, data, TestClans.FIRE);
        ResourceLocation fireball = Noirm.id("katon/great_fireball");
        data.jutsu().learn(fireball, false);
        data.jutsu().equip(0, fireball);
        data.setChakra(data.getMaxChakra());
        helper.assertTrue(JutsuCaster.onKey(caster, 0, true) == JutsuCaster.Result.OK, "the fireball starts");
        JutsuCaster.Casting casting = JutsuCaster.casting(caster);
        helper.assertTrue(casting != null && casting.sealing(), "forming hand seals");
        SparringNinja hyuga = ninja(helper, 0.5f, 0.5f, TestClans.BYAKUGAN);
        helper.assertTrue(GentleFistArts.chakraBurst(hyuga, caster, false), "a Gentle Fist hit bursts the flow");
        helper.assertTrue(JutsuCaster.casting(caster) == null, "and the jutsu is gone");
        helper.assertFalse(GentleFistArts.chakraBurst(hyuga, caster, false), "nothing left to break");
        hyuga.discard();
        helper.succeed();
    }

    /** A Byakugan bearer forces their own closed points open, and healing opens them all. */
    @GameTest(template = "empty", batch = BATCH)
    public static void byakuganReopensOwnPoints(GameTestHelper helper) {
        SparringNinja attacker = ninja(helper, 0.5f, 0.5f, TestClans.PLAIN);
        SparringNinja hyuga = ninja(helper, 2.5f, 2.5f, TestClans.BYAKUGAN);
        helper.assertTrue(GentleFistArts.canReopen(hyuga), "the eye sees its own network");
        Tenketsu.close(attacker, hyuga, Tenketsu.Gate.HEAD, 5f);
        Tenketsu.reopen(hyuga, GentleFistArts.tuning().reopenPerSecond());
        helper.assertTrue(Math.abs(Byakugan.closedPoints(hyuga) - (5f - GentleFistArts.tuning().reopenPerSecond())) < 0.01f, "points reopen: " + Byakugan.closedPoints(hyuga));
        Tenketsu.close(attacker, hyuga, Tenketsu.Gate.CHEST, Tenketsu.PER_GATE);
        helper.assertTrue(Byakugan.isSealed(hyuga), "sealed");
        Tenketsu.clear(hyuga);
        helper.assertFalse(Byakugan.isSealed(hyuga), "a healer's hands open them all");
        attacker.discard();
        hyuga.discard();
        helper.succeed();
    }

    /** Guard raised with the eye open: an arrow is turned back at its shooter. */
    @GameTest(template = "empty", batch = BATCH)
    public static void palmParryTurnsArrowsBack(GameTestHelper helper) {
        SparringNinja hyuga = ninja(helper, 1.5f, 0.5f, TestClans.BYAKUGAN);
        SparringNinja archer = ninja(helper, 1.5f, 2.5f, TestClans.PLAIN);
        TestKit.face(hyuga, archer);
        CombatSystem.setGuard(hyuga, true);
        Arrow arrow = new Arrow(EntityType.ARROW, helper.getLevel());
        arrow.setOwner(archer);
        arrow.setPos(hyuga.getX(), hyuga.getY() + 1.2, hyuga.getZ() + 0.8);
        arrow.setDeltaMovement(new Vec3(0, 0, -1.5));
        helper.assertTrue(GentleFistArts.palmParries(hyuga, arrow), "the palm parries it");
        GentleFistArts.turnBack(hyuga, arrow);
        helper.assertTrue(arrow.getDeltaMovement().z > 0, "it flies back toward the archer");
        helper.assertTrue(arrow.getOwner() == hyuga, "now the Hyūga's");
        CombatSystem.setGuard(hyuga, false);
        SparringNinja plain = ninja(helper, 0.5f, 1.5f, TestClans.PLAIN);
        CombatSystem.setGuard(plain, true);
        helper.assertFalse(GentleFistArts.palmParries(plain, arrow), "no eye, no palm parry");
        arrow.discard();
        hyuga.discard();
        archer.discard();
        plain.discard();
        helper.succeed();
    }

    /** The lag fix: the x-ray never looks at more than its per-tick budget, and finishes a pass in a few ticks. */
    @GameTest(template = "empty", batch = BATCH)
    public static void xrayScanIsSpreadOverTicks(GameTestHelper helper) {
        XRayScanner scanner = new XRayScanner();
        BlockPos eye = helper.absolutePos(new BlockPos(1, 1, 1));
        long t0 = System.nanoTime();
        int ticks = 0;
        int most = 0;
        long time = helper.getLevel().getGameTime();
        do {
            most = Math.max(most, scanner.step(helper.getLevel(), eye, Byakugan.MAX_XRAY, time + ticks));
            ticks++;
        } while (scanner.scanning() && ticks < 200);
        long micros = (System.nanoTime() - t0) / 1000;
        Noirm.LOGGER.info("Byakugan x-ray: widest pass (r={}) took {} ticks, at most {} blocks per tick, {} µs in all",
                Byakugan.MAX_XRAY, ticks, most, micros);
        helper.assertTrue(most <= XRayScanner.BLOCKS_PER_STEP, "within the per-tick budget");
        helper.assertTrue(ticks > 1 && ticks < 60, "spread over a few ticks: " + ticks);
        helper.assertTrue(scanner.finds().size() <= XRayScanner.MAX_RESULTS, "capped finds");
        helper.succeed();
    }
}
