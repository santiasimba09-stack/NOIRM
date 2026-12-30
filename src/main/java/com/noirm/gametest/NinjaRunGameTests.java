package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.movement.Leap;
import com.noirm.movement.NinjaRun;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Running like a ninja (docs/WAVE_SENRIGAN_1.md): how it starts, what it costs, what ends it, and the jump to the next branch. */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public class NinjaRunGameTests {
    @GameTest(template = "empty", batch = "noirm_ninja_run")
    public static void twoSecondsOfSprintBecomeARun(GameTestHelper helper) {
        helper.setBlock(new BlockPos(1, 0, 1), Blocks.STONE);
        Player player = helper.makeMockSurvivalPlayer();
        player.setPos(helper.absoluteVec(new Vec3(1.5, 1, 1.5)));
        player.setOnGround(true);
        ShinobiData data = ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
        data.setSpeed(10);
        double walk = player.getAttributeValue(Attributes.MOVEMENT_SPEED);
        player.setSprinting(true);
        for (int i = 0; i < NinjaRun.WIND_UP - 1; i++) {
            NinjaRun.tick(player);
        }
        helper.assertTrue(!NinjaRun.running(player), "not before two seconds");
        float full = data.getStamina();
        for (int i = 0; i < 120; i++) {
            NinjaRun.tick(player);
        }
        double pace = player.getAttributeValue(Attributes.MOVEMENT_SPEED) * 2.1585;
        helper.assertTrue(NinjaRun.running(player) && pace > 0.24 && pace <= 0.52, "a beginner's run (slower at the edge of what is loaded): " + pace);
        helper.assertTrue(data.getStamina() < full - 5, "full speed costs stamina: " + full + " to " + data.getStamina());
        helper.assertTrue(NinjaRun.top(50) > NinjaRun.top(10) * 1.7f, "a strong ninja is far faster");
        data.setStamina(5);
        NinjaRun.tick(player);
        float low = data.getStamina();
        for (int i = 0; i < 20; i++) {
            NinjaRun.tick(player);
        }
        helper.assertTrue(NinjaRun.running(player) && data.getStamina() > low, "tired: they cruise and catch their breath, " + low + " to " + data.getStamina());
        NinjaRun.stop(player);
        helper.assertTrue(!NinjaRun.running(player) && player.getAttributeValue(Attributes.MOVEMENT_SPEED) <= walk * 1.31, "and it leaves nothing behind");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_ninja_leap")
    public static void aLeapComesDownOnTheBranch(GameTestHelper helper) {
        var level = helper.getLevel();
        BlockPos here = helper.absolutePos(new BlockPos(1, 0, 1)).atY(230); // over every hill
        Vec3 look = new Vec3(1, 0.18, 0).normalize();
        BlockPos branch = here.offset(9, 2, 1);
        try {
            level.setBlockAndUpdate(here.below(), Blocks.OAK_LOG.defaultBlockState());
            level.setBlockAndUpdate(branch, Blocks.OAK_LOG.defaultBlockState());
            Player player = helper.makeMockSurvivalPlayer();
            player.setPos(Vec3.atBottomCenterOf(here));
            Leap.Plan plan = Leap.find(level, player, look, 0.6, 0.096);
            helper.assertTrue(plan != null, "it finds the branch");
            helper.assertTrue(BlockPos.containing(plan.land()).below().equals(branch), "this one: " + plan.land() + ", not " + branch);
            double x = 0, y = 0, v = plan.motion().y;
            for (int i = 0; i < plan.ticks(); i++) {
                x += plan.motion().x;
                y += v;
                v = (v - 0.096) * 0.98;
            }
            helper.assertTrue(Math.abs(here.getX() + 0.5 + x - plan.land().x) < 0.2 && y <= 3.05 && y > 1.9, "and comes down on it: " + x + ", " + y);
        } finally {
            level.removeBlock(here.below(), false);
            level.removeBlock(branch, false);
        }
        helper.succeed();
    }
}
