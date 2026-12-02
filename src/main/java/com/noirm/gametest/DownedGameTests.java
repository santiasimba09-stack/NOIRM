package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.config.NoirmConfig;
import com.noirm.downed.Downed;
import com.noirm.entity.SparringNinja;
import com.noirm.registry.NoirmEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerPlayer;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import static com.noirm.gametest.TestKit.floor;

/**
 * The downed system (docs/WAVE_WORLD.md): a player collapses instead of dying, bleeds out if nobody comes, is
 * finished by an enemy standing over them (unless it's hit), gets up wounded when a friend helps, and dies for
 * real when downed again while wounded. A yielded enemy ninja can be executed or spared.
 */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class DownedGameTests {
    private DownedGameTests() {}

    private static ServerPlayer player(GameTestHelper helper) {
        floor(helper);
        Downed.testing = true;
        ServerPlayer player = ProgressGameTests.player(helper);
        player.setGameMode(net.minecraft.world.level.GameType.SURVIVAL);
        return player;
    }

    private static void done(GameTestHelper helper, ServerPlayer player) {
        Downed.testing = false;
        NoirmConfig.resetAll();
        ProgressGameTests.leave(helper, player);
    }

    private static SparringNinja ninja(GameTestHelper helper) {
        return helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), new BlockPos(1, 1, 1));
    }

    @GameTest(template = "empty", batch = "noirm_downed_bleed", timeoutTicks = 100)
    public static void aPlayerGoesDownThenBleedsOut(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        try {
            // (A new test player has spawn protection, so the death and attack events are sent directly.)
            boolean saved = net.minecraftforge.common.ForgeHooks.onLivingDeath(player, helper.getLevel().damageSources().generic());
            helper.assertTrue(saved && player.isAlive() && Downed.isDowned(player) && player.getHealth() <= 1f, "0 health: downed, not dead");
            boolean blocked = net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                    new net.minecraftforge.event.entity.living.LivingAttackEvent(player, helper.getLevel().damageSources().generic(), 1000f));
            helper.assertTrue(blocked && Downed.isDowned(player), "a downed player takes no more damage");
            NoirmConfig.DOWNED_BLEED_SECONDS.override(0);
            Downed.tick(player, Downed.state(player), 5);
            helper.assertTrue(!player.isAlive() && !Downed.isDowned(player), "nobody came: bled out, a normal death");
        } finally {
            done(helper, player);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_downed_execute", timeoutTicks = 100)
    public static void anEnemyFinishesYouUnlessHit(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        SparringNinja enemy = ninja(helper);
        try {
            Downed.goDown(player);
            enemy.setTarget(player);
            int need = NoirmConfig.DOWNED_EXECUTE_TICKS.get();
            Downed.tick(player, Downed.state(player), need / 2);
            enemy.hurt(helper.getLevel().damageSources().generic(), 1f); // interrupted
            Downed.tick(player, Downed.state(player), need / 2);
            helper.assertTrue(player.isAlive() && Downed.state(player).execute == 0, "a hit stops the finisher");
            enemy.hurtTime = 0;
            Downed.tick(player, Downed.state(player), need);
            Downed.tick(player, Downed.state(player), need);
            helper.assertTrue(!player.isAlive(), "left alone over you, the enemy finishes you");
        } finally {
            enemy.discard();
            done(helper, player);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_downed_revive", timeoutTicks = 100)
    public static void aFriendGetsYouUpWounded(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        SparringNinja friend = ninja(helper);
        try {
            friend.makeResident(helper.absolutePos(new BlockPos(1, 1, 1)), 5);
            Downed.goDown(player);
            Downed.tick(player, Downed.state(player), NoirmConfig.DOWNED_REVIVE_TICKS.get());
            helper.assertTrue(!Downed.isDowned(player) && player.isAlive() && player.getHealth() >= Downed.MIN_REVIVE_HEALTH,
                    "a village resident beside you gets you up");
            helper.assertTrue(Downed.isWounded(player), "wounded for a while");
            boolean saved = net.minecraftforge.common.ForgeHooks.onLivingDeath(player, helper.getLevel().damageSources().generic());
            helper.assertTrue(!saved && !Downed.isDowned(player), "down again while wounded: a real death");
        } finally {
            friend.discard();
            done(helper, player);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_downed_npc", timeoutTicks = 100)
    public static void aYieldedNinjaCanBeExecutedOrSpared(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        SparringNinja executed = ninja(helper);
        SparringNinja spared = ninja(helper);
        try {
            long until = helper.getLevel().getGameTime() + 1000;
            executed.setYielded(player.getUUID(), until);
            spared.setYielded(player.getUUID(), until);
            helper.assertTrue(player.getUUID().equals(executed.yieldedTo()), "yielded to the player");
            executed.hurt(helper.getLevel().damageSources().playerAttack(player), 1f);
            helper.assertTrue(!executed.isAlive(), "striking a yielded enemy executes it");
            Downed.spare(player, spared);
            helper.assertTrue(spared.isRemoved(), "a spared enemy flees");
        } finally {
            executed.discard();
            spared.discard();
            done(helper, player);
        }
        helper.succeed();
    }
}
