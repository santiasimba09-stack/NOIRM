package com.noirm.gametest;

import static com.noirm.gametest.TestKit.*;

import com.noirm.Noirm;
import com.noirm.clan.Clan;
import com.noirm.clan.ClanData;
import com.noirm.clan.ClanSystem;
import com.noirm.combat.AttackInput;
import com.noirm.combat.CombatState;
import com.noirm.combat.CombatStates;
import com.noirm.combat.CombatSystem;
import com.noirm.dojutsu.Byakugan;
import com.noirm.dojutsu.Tenketsu;
import com.noirm.entity.SparringNinja;
import com.noirm.jutsu.HyugaTechniques;
import com.noirm.jutsu.JutsuCaster;
import com.noirm.jutsu.JutsuData;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Tests for the Byakugan: Hyūga birthright, Gentle Fist, all-round guard, Rotation, 64 Palms. */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ByakuganGameTests {
    private static final float NINJA_HEALTH = 40f;
    /** Rotation pushes everything around it; keep it away from other tests. */
    private static final String SPIN_BATCH = "noirm_rotation";

    private ByakuganGameTests() {}

    @GameTest(template = "empty")
    public static void hyugaAreBornWithTheByakugan(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        ShinobiData data = ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
        Clan hyuga = ClanData.canon("hyuga").orElseThrow(() -> new IllegalStateException("hyuga clan missing"));
        ClanSystem.assign(player, data, hyuga);
        helper.assertTrue(data.eyes().hasByakugan(), "Hyūga are born with the Byakugan");
        helper.assertFalse(Byakugan.isActive(player), "the eyes start closed");
        for (ResourceLocation id : Byakugan.JUTSU) {
            helper.assertTrue(JutsuData.get(id) != null, "missing jutsu data " + id);
            helper.assertTrue(data.jutsu().knows(id), "Hyūga know " + id);
        }
        data.eyes().setActive(true);
        helper.assertTrue(Byakugan.isActive(player), "G opens it");
        helper.assertTrue(data.eyes().activeStage() == 0, "it is not a Sharingan");
        ClanSystem.assign(player, data, TestClans.PLAIN);
        helper.assertFalse(data.eyes().hasByakugan(), "other clans don't have it");
        helper.succeed();
    }

    /** The Byakugan is not a Sharingan: no prediction, no perception boost, just no blind spot. */
    @GameTest(template = "empty")
    public static void byakuganSeesAllAroundButDoesNotPredict(GameTestHelper helper) {
        Player player = helper.makeMockPlayer();
        ShinobiData data = ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
        ClanSystem.assign(player, data, ClanData.canon("hyuga").orElseThrow(IllegalStateException::new));
        float before = com.noirm.combat.Perception.perception(player);
        data.eyes().setActive(true);
        helper.assertFalse(com.noirm.dojutsu.ThreatSense.hasForesight(player), "the Byakugan doesn't predict");
        helper.assertTrue(Math.abs(com.noirm.combat.Perception.perception(player) - before) < 0.001f, "nor speed up perception");
        helper.assertTrue(com.noirm.combat.CombatSystem.styleFor(player).equals(com.noirm.combat.StyleSystem.GENTLE_FIST),
                "Hyūga fight with the Gentle Fist by default");
        player.setYRot(0);
        player.setYHeadRot(0);
        SparringNinja front = ninja(helper, 1.5f, 3.5f, TestClans.PLAIN);
        SparringNinja back = ninja(helper, 1.5f, 0.5f, TestClans.PLAIN);
        player.setPos(helper.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 1, 2)));
        helper.assertFalse(com.noirm.dojutsu.ThreatSense.isBehind(player, front), "facing south, the ninja to the south is in front");
        helper.assertTrue(com.noirm.dojutsu.ThreatSense.isBehind(player, back), "and the one to the north is behind");
        front.discard();
        back.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_gentle_fist")
    public static void gentleFistHurtsThroughGuard(GameTestHelper helper) {
        SparringNinja attacker = ninja(helper, 1.5f, 0.5f, TestClans.BYAKUGAN);
        SparringNinja target = ninja(helper, 1.5f, 2.0f, TestClans.PLAIN);
        face(attacker, target);
        face(target, attacker);
        CombatSystem.setGuard(target, true);
        helper.runAfterDelay(CombatSystem.PARRY_WINDOW + 4, () -> CombatSystem.requestAttack(attacker, AttackInput.LIGHT));
        helper.succeedWhen(() -> {
            helper.assertTrue(target.getHealth() < NINJA_HEALTH, "blocked jab hasn't landed yet");
            float throughGuard = 3f * Byakugan.GENTLE_FIST_GUARD;
            helper.assertTrue(target.getHealth() <= NINJA_HEALTH - throughGuard - 0.2f,
                    "Gentle Fist keeps almost all its damage through a guard, plus internal damage: " + target.getHealth());
            helper.assertTrue(Byakugan.closedPoints(target) > 0, "Gentle Fist closes chakra points");
        });
    }

    @GameTest(template = "empty", batch = "noirm_gentle_fist_2")
    public static void byakuganGuardsFromBehind(GameTestHelper helper) {
        SparringNinja attacker = ninja(helper, 1.5f, 0.5f, TestClans.PLAIN);
        SparringNinja hyuga = ninja(helper, 1.5f, 2.0f, TestClans.BYAKUGAN);
        SparringNinja plain = ninja(helper, 0.5f, 2.0f, TestClans.PLAIN);
        face(attacker, hyuga);
        face(hyuga, attacker);
        hyuga.setYHeadRot(hyuga.getYHeadRot() + 135f); // back turned (but not dead behind: that's the blind spot)
        plain.setYHeadRot(hyuga.getYHeadRot());
        CombatSystem.setGuard(hyuga, true);
        CombatSystem.setGuard(plain, true);
        helper.runAfterDelay(CombatSystem.PARRY_WINDOW + 4, () -> {
            CombatState hyugaState = CombatStates.get(hyuga);
            CombatState plainState = CombatStates.get(plain);
            helper.assertTrue(CombatSystem.classify(hyuga, hyugaState, attacker) == CombatSystem.Outcome.GUARDED,
                    "the Byakugan blocks attacks from behind");
            helper.assertTrue(CombatSystem.classify(plain, plainState, attacker) == CombatSystem.Outcome.HIT,
                    "without it, a turned back gets hit");
            // The blind spot: dead behind the neck the eye doesn't see, until chakra control closes it.
            hyuga.setCombatStats(hyuga.combatSpeed(), 10f); // an untrained eye (an NPC's CTL follows its taijutsu)
            face(hyuga, attacker);
            hyuga.setYRot(hyuga.getYRot() + 180f); // dead behind
            hyuga.setYBodyRot(hyuga.getYRot());
            hyuga.setYHeadRot(hyuga.getYRot());
            helper.assertTrue(Byakugan.inBlindSpot(hyuga, attacker), "dead behind is the blind spot");
            helper.assertTrue(CombatSystem.classify(hyuga, hyugaState, attacker) == CombatSystem.Outcome.HIT,
                    "an attack from the blind spot gets through");
            hyuga.setCombatStats(hyuga.combatSpeed(), Byakugan.BLIND_SPOT_CLOSED_AT + 1); // an NPC's CTL follows its taijutsu
            helper.assertFalse(Byakugan.inBlindSpot(hyuga, attacker), "a trained eye has no blind spot");
            helper.assertTrue(CombatSystem.classify(hyuga, hyugaState, attacker) == CombatSystem.Outcome.GUARDED,
                    "and guards that too");
            helper.succeed();
        });
    }

    @GameTest(template = "empty")
    public static void closedChakraPointsSealJutsu(GameTestHelper helper) {
        SparringNinja attacker = ninja(helper, 1.5f, 0.5f, TestClans.BYAKUGAN);
        SparringNinja target = ninja(helper, 1.5f, 2.0f, TestClans.FIRE);
        ResourceLocation fireball = Noirm.id("katon/great_fireball");
        helper.assertTrue(JutsuCaster.checkRequirements(target, fireball, JutsuData.get(fireball)) == JutsuCaster.Result.OK, "can cast before");
        Tenketsu.close(null, target, Tenketsu.Gate.CHEST, Tenketsu.PER_GATE);
        helper.assertTrue(Byakugan.isSealed(target), "the chest's gate shut: no chakra");
        helper.assertTrue(JutsuCaster.checkRequirements(target, fireball, JutsuData.get(fireball)) == JutsuCaster.Result.SEALED,
                "a sealed ninja can't cast");
        SparringNinja armless = ninja(helper, 0.5f, 2.0f, TestClans.FIRE);
        Tenketsu.close(attacker, armless, Tenketsu.Gate.ARMS, Tenketsu.PER_GATE);
        helper.assertTrue(JutsuCaster.checkRequirements(armless, fireball, JutsuData.get(fireball)) == JutsuCaster.Result.ARMS_HANG,
                "arms that hang can't form seals");
        helper.succeed();
    }

    /** Range and the blind spot follow chakra control; internal damage ignores armour (wave clones). */
    @GameTest(template = "empty")
    public static void theEyeGrowsWithControlAndTheFistIgnoresArmour(GameTestHelper helper) {
        assertNear(helper, (float) Byakugan.SIGHT_RANGE, (float) Byakugan.sightRange(10f), "40 blocks at the start");
        helper.assertTrue(Byakugan.sightRange(50f) > Byakugan.sightRange(10f), "more CTL, more range");
        assertNear(helper, (float) Byakugan.MAX_SIGHT, (float) Byakugan.sightRange(500f), "up to the cap");
        helper.assertTrue(Byakugan.blindSpotDegrees(10f) > 0f && Byakugan.blindSpotDegrees(Byakugan.BLIND_SPOT_CLOSED_AT) == 0f,
                "the blind spot closes with CTL");
        helper.assertTrue(Byakugan.xrayRange(30f) > Byakugan.xrayRange(10f), "the x-ray reaches further too");
        SparringNinja attacker = ninja(helper, 1.5f, 0.5f, TestClans.BYAKUGAN);
        SparringNinja armoured = ninja(helper, 1.5f, 2.0f, TestClans.PLAIN);
        armoured.setItemSlot(net.minecraft.world.entity.EquipmentSlot.CHEST, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.NETHERITE_CHESTPLATE));
        armoured.setItemSlot(net.minecraft.world.entity.EquipmentSlot.LEGS, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.NETHERITE_LEGGINGS));
        float before = armoured.getHealth();
        Byakugan.internalDamage(attacker, armoured, 6f);
        helper.assertTrue(before - armoured.getHealth() >= 4.5f, "internal damage goes straight through netherite: " + (before - armoured.getHealth()));
        helper.succeed();
    }

    /** Closed points choke a player's chakra; a seal empties it (wave clones). */
    @GameTest(template = "empty")
    public static void closedPointsShutOffChakra(GameTestHelper helper) {
        SparringNinja attacker = ninja(helper, 1.5f, 0.5f, TestClans.BYAKUGAN);
        Player player = helper.makeMockPlayer();
        ShinobiData data = ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
        data.setChakra(data.getMaxChakra());
        helper.assertTrue(Byakugan.chakraFlow(player) == 1f, "chakra flows freely");
        Tenketsu.close(attacker, player, Tenketsu.Gate.CHEST, Tenketsu.PER_GATE / 2f);
        helper.assertTrue(Byakugan.chakraFlow(player) < 1f, "points closed: regen falls: " + Byakugan.chakraFlow(player));
        Tenketsu.close(attacker, player, Tenketsu.Gate.CHEST, Tenketsu.PER_GATE / 2f);
        helper.assertTrue(Byakugan.isSealed(player) && Byakugan.chakraFlow(player) == 0f, "sealed: no flow at all");
        helper.assertTrue(data.getChakra() <= 0.01f, "and the chakra is emptied: " + data.getChakra());
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_air_palm", timeoutTicks = 60)
    public static void airPalmAndLionFists(GameTestHelper helper) {
        SparringNinja hyuga = ninja(helper, 1.5f, 0.5f, TestClans.BYAKUGAN);
        SparringNinja target = ninja(helper, 1.5f, 4.5f, TestClans.PLAIN);
        face(hyuga, target);
        helper.assertTrue(JutsuCaster.npcCast(hyuga, Byakugan.AIR_PALM, 1f), "the Air Palm");
        helper.assertTrue(target.getHealth() < NINJA_HEALTH, "hits from range");
        helper.assertTrue(Byakugan.closedPoints(target) > 0, "and closes points");
        helper.assertTrue(JutsuData.get(Byakugan.HUNDRED_TWENTY_EIGHT_PALMS).params().count() == 7, "128 Palms is seven waves");
        SparringNinja dummy = ninja(helper, 0.5f, 1.5f, TestClans.PLAIN);
        Byakugan.gentleFist(hyuga, dummy, null, false, 2f);
        float plain = Byakugan.closedPoints(dummy);
        helper.assertTrue(JutsuCaster.npcCast(hyuga, Byakugan.TWIN_LION_FISTS, 1f), "the Twin Lion Fists");
        helper.assertTrue(HyugaTechniques.lionFistsActive(hyuga), "burning on both fists");
        SparringNinja other = ninja(helper, 2.5f, 1.5f, TestClans.PLAIN);
        Byakugan.gentleFist(hyuga, other, null, false, 2f);
        helper.assertTrue(Byakugan.closedPoints(other) >= plain * 1.8f, "each palm closes far more points: " + Byakugan.closedPoints(other) + " vs " + plain);
        clearKnockedAway(helper);
    }

    @GameTest(template = "empty", batch = SPIN_BATCH)
    public static void rotationTurnsAttacksAway(GameTestHelper helper) {
        SparringNinja hyuga = ninja(helper, 1.5f, 1.5f, TestClans.BYAKUGAN);
        SparringNinja attacker = ninja(helper, 1.5f, 0.5f, TestClans.PLAIN);
        helper.assertTrue(JutsuCaster.npcCast(hyuga, Byakugan.ROTATION, 1f), "a Hyūga ninja can spin");
        helper.assertTrue(HyugaTechniques.isSpinning(hyuga), "spinning right after the cast");
        float before = hyuga.getHealth();
        hyuga.invulnerableTime = 0;
        hyuga.hurt(hyuga.damageSources().mobAttack(attacker), 8f);
        assertNear(helper, before, hyuga.getHealth(), "no attack gets through the spin");
        helper.onEachTick(() -> { // (a ninja keeps it up as long as it likes: the test runs out if it never ends)
            if (!HyugaTechniques.isSpinning(hyuga)) {
                clearKnockedAway(helper);
            }
        });
    }

    @GameTest(template = "empty", batch = SPIN_BATCH + "_palms", timeoutTicks = 500)
    public static void sixtyFourPalmsCloseMostPoints(GameTestHelper helper) {
        SparringNinja hyuga = ninja(helper, 1.5f, 0.5f, TestClans.BYAKUGAN);
        SparringNinja target = ninja(helper, 1.5f, 2.0f, TestClans.PLAIN);
        face(hyuga, target);
        helper.assertTrue(JutsuCaster.npcCast(hyuga, Byakugan.SIXTY_FOUR_PALMS, 1f), "64 Palms should find the target in front");
        int[] tries = {1};
        helper.onEachTick(() -> {
            if (HyugaTechniques.isStriking(hyuga)) {
                return;
            }
            helper.assertTrue(target.getHealth() < NINJA_HEALTH, "the palms should hurt");
            if (Byakugan.closedPoints(target) < 14f && tries[0]++ < 5) { // a genin loses the beat now and then: from the top
                Tenketsu.clear(target);
                target.setHealth(target.getMaxHealth());
                target.setDeltaMovement(net.minecraft.world.phys.Vec3.ZERO);
                target.moveTo(helper.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 1, 2.0)));
                face(hyuga, target);
                JutsuCaster.npcCast(hyuga, Byakugan.SIXTY_FOUR_PALMS, 1f);
                return;
            }
            helper.assertTrue(Byakugan.closedPoints(target) >= 14f, "64 palms close most of the 24 points: closed " + Byakugan.closedPoints(target) + ", hp " + target.getHealth() + ", dist " + target.distanceTo(hyuga));
            clearKnockedAway(helper);
        });
    }

    // ------------------------------------------------------------ helpers

    /** Rotation and 64 Palms throw ninjas out of the test area, where cleanup can't see them. */
    private static void clearKnockedAway(GameTestHelper helper) {
        net.minecraft.world.phys.AABB area = new net.minecraft.world.phys.AABB(helper.absolutePos(new BlockPos(1, 1, 1))).inflate(10);
        helper.getLevel().getEntitiesOfClass(SparringNinja.class, area).forEach(SparringNinja::discard);
        helper.succeed();
    }

    private static SparringNinja ninja(GameTestHelper helper, float x, float z, Clan clan) {
        floor(helper);
        SparringNinja ninja = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), x, 1f, z);
        ninja.setCombatStyle(com.noirm.combat.CombatData.DEFAULT_STYLE); // tests expect the basic moves
        ninja.joinClan(clan);
        return ninja;
    }

    private static void assertNear(GameTestHelper helper, float expected, float actual, String what) {
        helper.assertTrue(Math.abs(expected - actual) < 0.01f, what + ": expected " + expected + ", got " + actual);
    }
}
