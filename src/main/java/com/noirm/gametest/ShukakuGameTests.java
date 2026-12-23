package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.clan.Nature;
import com.noirm.config.NoirmConfig;
import com.noirm.entity.SparringNinja;
import com.noirm.entity.TailedBeast;
import com.noirm.model.BbModel;
import com.noirm.registry.NoirmEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/**
 * Shukaku, the One-Tail (docs/entities/shukaku.md): its own shape and configurable size, its moods, its idle habits
 * and its model. Its own batch: it is a big beast and wanders while it idles.
 */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ShukakuGameTests {
    private static final String BATCH = "noirm_shukaku";

    private ShukakuGameTests() {}

    @GameTest(template = "empty", batch = BATCH)
    public static void shukakuHasItsOwnShapeAndScale(GameTestHelper helper) {
        floor(helper);
        TailedBeast one = helper.spawnWithNoFreeWill(NoirmEntities.TAILED_BEAST.get(), 1.5f, 1f, 1.5f);
        one.setTails(1);
        helper.assertTrue(one.isShukaku(), "the One-Tail is Shukaku");
        float s = (float) (double) NoirmConfig.SHUKAKU_SCALE.get();
        helper.assertTrue(one.isGiant(), "by default Shukaku is the giant");
        helper.assertTrue(Math.abs(one.getBbWidth() - TailedBeast.GIANT_WIDTH * s) < 0.01f
                && Math.abs(one.getBbHeight() - TailedBeast.GIANT_HEIGHT * s) < 0.01f, "the giant's box");
        float tall = one.renderScale() * TailedBeast.GIANT_MODEL_HEIGHT;
        helper.assertTrue(tall > 55 && tall < 65, "about 60 blocks tall: " + tall);
        try {
            NoirmConfig.SHUKAKU_SCALE.override(2.0);
            one.refreshDimensions();
            helper.assertFalse(one.isGiant(), "below the giant threshold it is partner-sized");
            helper.assertTrue(Math.abs(one.getBbHeight() - TailedBeast.SHUKAKU_HEIGHT * 2f) < 0.01f, "creatures.shukakuSize sizes it");
        } finally {
            NoirmConfig.SHUKAKU_SCALE.reset();
            one.refreshDimensions();
        }
        helper.assertTrue(one.jutsuAffinity(Nature.WIND) > 0 && one.jutsuAffinity(Nature.FIRE) == 0, "wind, for the Drilling Air Bullet");
        TailedBeast two = helper.spawnWithNoFreeWill(NoirmEntities.TAILED_BEAST.get(), 1.5f, 1f, 1.5f);
        two.setTails(2);
        helper.assertFalse(two.isShukaku(), "the Two-Tails is not");
        helper.assertTrue(two.jutsuAffinity(Nature.WIND) == 0, "and has no wind");
        cleanUp(helper);
    }

    @GameTest(template = "empty", batch = BATCH)
    public static void shukakuMoodsFollowTheFight(GameTestHelper helper) {
        floor(helper);
        TailedBeast beast = helper.spawnWithNoFreeWill(NoirmEntities.TAILED_BEAST.get(), 1.5f, 1f, 1.5f);
        beast.setTails(1);
        helper.assertTrue(beast.mood() == TailedBeast.Mood.CALM, "calm at first");
        beast.setHealth(beast.getMaxHealth() * 0.3f);
        settle(beast);
        helper.assertTrue(beast.mood() == TailedBeast.Mood.TIRED, "worn down, it tires: " + beast.mood());
        beast.setHealth(beast.getMaxHealth());
        SparringNinja prey = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 0.5f, 1f, 0.5f);
        beast.setTarget(prey);
        settle(beast);
        helper.assertTrue(beast.mood() == TailedBeast.Mood.ANGRY, "a foe in reach makes it angry: " + beast.mood());
        prey.setHealth(prey.getMaxHealth() * 0.2f);
        settle(beast);
        helper.assertTrue(beast.mood() == TailedBeast.Mood.MANIC, "it smells blood: " + beast.mood());
        beast.subdue();
        beast.updateMood();
        helper.assertTrue(beast.mood() == TailedBeast.Mood.SUBDUED, "subdued at once, whatever the hold");
        prey.discard();
        cleanUp(helper);
    }

    /** Its own batch: it shrinks Shukaku to partner size for the whole server while it runs. */
    @GameTest(template = "empty", batch = BATCH + "_small", timeoutTicks = 400)
    public static void shukakuIdleHabitsSetAndClearTheAction(GameTestHelper helper) {
        floor(helper);
        NoirmConfig.SHUKAKU_SCALE.override(1.3); // the partner-sized one: a wandering giant would leave the test area
        TailedBeast beast = helper.spawn(NoirmEntities.TAILED_BEAST.get(), 1.5f, 1f, 1.5f);
        beast.setTails(1);
        beast.setAction(TailedBeast.ACTION_SNIFF);
        helper.assertTrue(beast.action() == TailedBeast.ACTION_SNIFF && beast.actionStart() == (int) helper.getLevel().getGameTime(),
                "an action carries its start time");
        beast.clearAction(TailedBeast.ACTION_LAUGH);
        helper.assertTrue(beast.action() == TailedBeast.ACTION_SNIFF, "clearing another action leaves this one");
        beast.clearAction(TailedBeast.ACTION_SNIFF);
        helper.assertTrue(beast.action() == TailedBeast.ACTION_NONE, "cleared");
        beast.readyIdleHabits();
        boolean[] seen = {false};
        helper.onEachTick(() -> {
            if (beast.action() != TailedBeast.ACTION_NONE) {
                seen[0] = true;
            }
        });
        helper.succeedWhen(() -> {
            helper.assertTrue(seen[0], "a calm Shukaku picks up an idle habit");
            helper.assertTrue(beast.action() == TailedBeast.ACTION_NONE, "and finishes it");
            beast.discard();
            NoirmConfig.SHUKAKU_SCALE.reset();
        });
    }

    /** The model the renderer draws: its bones (the animation finds them by name) and its two Blockbench clips. */
    @GameTest(template = "empty", batch = BATCH)
    public static void shukakuModelHasItsBonesAndClips(GameTestHelper helper) {
        BbModel model = BbModel.fromClasspath("/assets/noirm/models/bb/shukaku.bbmodel");
        helper.assertTrue(model != null, "models/bb/shukaku.bbmodel is in the mod");
        for (String bone : new String[]{"body", "belly", "chest", "head", "jaw", "brow", "lid_l", "lid_r", "ear_l", "ear_r_tip",
                "arm_l", "forearm_r", "hand_l", "leg_r", "shin_l", "foot_r", "tail1", "tail7"}) {
            helper.assertTrue(model.bone(bone) != null, "bone " + bone);
        }
        helper.assertTrue(model.animations.containsKey("drum") && model.animations.containsKey("laugh"), "the drum and laugh clips");
        BbModel big = BbModel.fromClasspath("/assets/noirm/models/bb/shukaku_giant.bbmodel");
        helper.assertTrue(big != null, "models/bb/shukaku_giant.bbmodel is in the mod");
        for (String bone : new String[]{"body", "belly", "chest", "head", "jaw", "brow", "lid_l", "lid_r", "eye_l", "ear_r_tip",
                "arm_r", "forearm_l", "hand_r", "leg_l", "shin_r", "foot_l", "tail1", "tail10"}) {
            helper.assertTrue(big.bone(bone) != null, "giant bone " + bone);
        }
        helper.assertTrue(big.cubes.size() > 150, "the giant is the detailed one: " + big.cubes.size() + " cubes");
        helper.assertTrue(big.animations.containsKey("drum") && big.animations.containsKey("laugh"), "the giant's clips");
        helper.succeed();
    }

    // ---------------------------------------------------------------- the giant (default size)

    private static final String GIANT_BATCH = "noirm_shukaku_giant";

    /** The 60-block giant: a boss with its own bar, six times the health, unpushable, walking through terrain. */
    @GameTest(template = "empty", batch = GIANT_BATCH)
    public static void giantShukakuIsABoss(GameTestHelper helper) {
        floor(helper);
        TailedBeast beast = helper.spawnWithNoFreeWill(NoirmEntities.TAILED_BEAST.get(), 1.5f, 1f, 1.5f);
        beast.setTails(1);
        helper.assertTrue(beast.isGiant(), "the giant");
        float health = TailedBeast.healthFor(1) * com.noirm.entity.BeastGiant.HEALTH * (float) (double) NoirmConfig.NPC_HEALTH.get();
        helper.assertTrue(Math.abs(beast.getMaxHealth() - health) < 0.5f, "six times the health: " + beast.getMaxHealth());
        helper.assertTrue(beast.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.FOLLOW_RANGE) >= 96, "sees far");
        helper.assertFalse(beast.isPushable(), "nothing shoves a giant");
        helper.runAfterDelay(2, () -> {
            helper.assertTrue(beast.noPhysics && beast.isNoGravity(), "it walks through trees and follows the ground itself");
            helper.assertTrue(beast.bossBar().isVisible(), "a boss bar");
            beast.discard();
            helper.succeed();
        });
    }

    /** The claw slam hits what is near the impact and spares what is out of reach; an Air Bullet bursts where aimed. */
    @GameTest(template = "empty", batch = GIANT_BATCH, timeoutTicks = 120)
    public static void giantSlamAndAirBulletHitWhereTheyLand(GameTestHelper helper) {
        floor(helper);
        NoirmConfig.TERRAIN_DESTRUCTION.override(false); // keep the test floor
        TailedBeast beast = helper.spawnWithNoFreeWill(NoirmEntities.TAILED_BEAST.get(), 1.5f, 1f, 1.5f);
        beast.setTails(1);
        SparringNinja near = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 0.5f, 1f, 0.5f);
        SparringNinja far = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 2.5f, 1f, 2.5f);
        far.teleportTo(far.getX() + 20, far.getY(), far.getZ());
        float nearStart = near.getHealth(), farStart = far.getHealth();
        beast.giant().clawSlam(helper.getLevel(), near.position());
        helper.assertTrue(near.getHealth() < nearStart, "the slam hits what's under it");
        helper.assertTrue(far.getHealth() == farStart, "and spares what's out of reach");
        SparringNinja target = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 2.5f, 1f, 0.5f);
        float targetStart = target.getHealth();
        beast.giant().fireAirBullet(target.position().add(0, 30, 0), target.position().add(0, 0.5, 0));
        helper.succeedWhen(() -> {
            helper.assertFalse(beast.giant().blastsInFlight(), "the wind ball lands");
            helper.assertTrue(target.getHealth() < targetStart, "and bursts on its target");
            NoirmConfig.TERRAIN_DESTRUCTION.reset();
            beast.discard();
            near.discard();
            far.discard();
            target.discard();
        });
    }

    private static void settle(TailedBeast beast) {
        for (int i = 0; i < 40; i++) {
            beast.updateMood();
        }
    }

    private static void floor(GameTestHelper helper) {
        TestKit.settle(helper, -6, -6, 8, 8);
        for (int x = 0; x < 3; x++) {
            for (int z = 0; z < 3; z++) {
                helper.setBlock(new BlockPos(x, 0, z), Blocks.STONE);
            }
        }
    }

    private static void cleanUp(GameTestHelper helper) {
        AABB area = new AABB(helper.absolutePos(new BlockPos(1, 1, 1))).inflate(12);
        helper.getLevel().getEntitiesOfClass(TailedBeast.class, area).forEach(TailedBeast::discard);
        helper.succeed();
    }
}
