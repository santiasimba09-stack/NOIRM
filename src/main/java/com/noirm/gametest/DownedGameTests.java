package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.config.NoirmConfig;
import com.noirm.downed.Carry;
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

    /**
     * v0.35.1 (owner report): being executed while downed sent Vitality and Durability to 10000, because the
     * finishing blow ({@code Float.MAX_VALUE} damage) counted as a lesson. Now it teaches nothing, and saves
     * that were already inflated are repaired once on load.
     */
    @GameTest(template = "empty", batch = "noirm_downed_noxp", timeoutTicks = 100)
    public static void anExecutionTrainsNothingAndInflatedSavesAreRepaired(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        SparringNinja enemy = ninja(helper);
        try {
            var data = ProgressGameTests.data(player);
            data.setVitality(20f);
            data.setDurability(20f);
            float vit = data.getVitality(), dur = data.getDurability();
            float vitXp = data.training().xp(com.noirm.training.TrainingSystem.Stat.VITALITY);
            float durXp = data.training().xp(com.noirm.training.TrainingSystem.Stat.DURABILITY);
            Downed.goDown(player);
            // The finishing blow as the damage pipeline sees it (sent directly: test players have spawn protection).
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingDamageEvent(
                    player, helper.getLevel().damageSources().mobAttack(enemy), Float.MAX_VALUE));
            enemy.setTarget(player);
            int need = NoirmConfig.DOWNED_EXECUTE_TICKS.get();
            Downed.tick(player, Downed.state(player), need);
            Downed.tick(player, Downed.state(player), need);
            helper.assertTrue(!player.isAlive(), "the enemy finished the downed player");
            helper.assertTrue(Math.abs(data.getVitality() - vit) < 0.01f && Math.abs(data.getDurability() - dur) < 0.01f,
                    "the execution trained nothing: VIT " + data.getVitality() + ", DUR " + data.getDurability());
            float vitXpAfter = data.training().xp(com.noirm.training.TrainingSystem.Stat.VITALITY);
            float durXpAfter = data.training().xp(com.noirm.training.TrainingSystem.Stat.DURABILITY);
            helper.assertTrue(Float.isFinite(vitXpAfter) && Float.isFinite(durXpAfter) && vitXpAfter - vitXp < 1f && durXpAfter - durXp < 1f,
                    "no XP from the execution: VIT xp " + vitXpAfter + ", DUR xp " + durXpAfter);
            helper.assertTrue(Float.isFinite(data.training().fight().damagePercent()) && data.training().fight().damagePercent() <= 100f,
                    "the kill-XP damage log stays sane: " + data.training().fight().damagePercent());
            // An absurd grant is refused, whatever its source.
            com.noirm.training.TrainingSystem.grant(player, com.noirm.training.TrainingSystem.Stat.VITALITY, Float.POSITIVE_INFINITY);
            com.noirm.training.TrainingSystem.grant(player, com.noirm.training.TrainingSystem.Stat.VITALITY, Float.NaN);
            helper.assertTrue(Math.abs(data.getVitality() - vit) < 0.01f, "infinite or NaN XP is ignored");

            // A save from before the fix: VIT and DUR stuck at the cap, Infinity XP. Loading it repairs them once.
            net.minecraft.nbt.CompoundTag old = data.save();
            old.remove(com.noirm.player.ShinobiData.STATS_REPAIRED_TAG);
            old.putFloat("Vitality", com.noirm.player.ShinobiData.MAX_STAT);
            old.putFloat("Durability", com.noirm.player.ShinobiData.MAX_STAT);
            for (String other : new String[] {"Speed", "Reserves", "Control", "Willpower"}) {
                old.putFloat(other, 10f);
            }
            old.putFloat("Taijutsu", 35f);
            old.getCompound("Training").putFloat("DurabilityXp", Float.POSITIVE_INFINITY);
            var loaded = new com.noirm.player.ShinobiData();
            loaded.load(old);
            helper.assertTrue(loaded.getVitality() == 35f && loaded.getDurability() == 35f,
                    "inflated stats go back to the highest believable one: VIT " + loaded.getVitality() + ", DUR " + loaded.getDurability());
            helper.assertTrue(loaded.getTaijutsu() == 35f, "the others are untouched");
            float xpLoaded = loaded.training().xp(com.noirm.training.TrainingSystem.Stat.DURABILITY);
            helper.assertTrue(Float.isFinite(xpLoaded), "infinite XP is cleared on load: " + xpLoaded);
            // Saved again by this version: a later cheat to the cap stays.
            net.minecraft.nbt.CompoundTag fresh = loaded.save();
            fresh.putFloat("Durability", com.noirm.player.ShinobiData.MAX_STAT);
            var again = new com.noirm.player.ShinobiData();
            again.load(fresh);
            helper.assertTrue(again.getDurability() == com.noirm.player.ShinobiData.MAX_STAT, "the repair runs only once per player");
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

    // ------------------------------------------------------------ the polish wave (docs/WAVE_DOWNED_POLISH.md)

    @GameTest(template = "empty", batch = "noirm_downed_prone", timeoutTicks = 100)
    public static void aDownedBodyLiesProneWithACrawlingHitbox(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        SparringNinja beaten = ninja(helper);
        try {
            Downed.goDown(player);
            helper.assertTrue(Downed.looksDowned(player) && player.getPose() == net.minecraft.world.entity.Pose.SWIMMING,
                    "downed: forced prone pose");
            helper.assertTrue(player.getBbHeight() < 1f, "the crawling hitbox (" + player.getBbHeight() + ")");
            Downed.revive(player, net.minecraft.network.chat.Component.empty());
            helper.assertTrue(!Downed.looksDowned(player) && player.getPose() == net.minecraft.world.entity.Pose.STANDING
                    && player.getBbHeight() > 1.5f, "back up: standing, full height");
            beaten.setYielded(player.getUUID(), helper.getLevel().getGameTime() + 1000);
            helper.assertTrue(beaten.getPose() == net.minecraft.world.entity.Pose.SWIMMING && beaten.getBbHeight() < 1f,
                    "a beaten ninja lies prone too (" + beaten.getBbHeight() + ")");
        } finally {
            beaten.discard();
            done(helper, player);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_downed_carry", timeoutTicks = 100)
    public static void aRescuerCarriesYouToSafetyThenRevives(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        SparringNinja friend = ninja(helper);
        SparringNinja enemy = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), new BlockPos(1, 1, 1).offset(0, 0, 0));
        try {
            friend.makeResident(helper.absolutePos(new BlockPos(1, 1, 1)), 5);
            enemy.moveTo(player.getX() + 6, player.getY(), player.getZ()); // near, but too far to finish you
            enemy.setTarget(player);
            double walk = friend.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED);
            Downed.goDown(player);
            Downed.tick(player, Downed.state(player), 5);
            helper.assertTrue(Carry.isCarried(player) && player.getVehicle() == friend && Carry.isCarrying(friend),
                    "an enemy near: the friend picks you up");
            helper.assertTrue(friend.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) < walk * 0.8,
                    "the carrier walks slower");
            boolean blocked = net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(
                    new net.minecraftforge.event.entity.living.LivingAttackEvent(enemy, helper.getLevel().damageSources().mobAttack(friend), 4f));
            helper.assertTrue(blocked, "the carrier can't attack");
            NoirmConfig.DOWNED_BLEED_SECONDS.override(0);
            Downed.tick(player, Downed.state(player), 5);
            helper.assertTrue(player.isAlive() && Downed.isDowned(player), "carried: the bleed-out clock stands still");
            Carry.Carrying c = Carry.ofBody(player);
            Carry.tick(helper.getLevel(), c, 5);
            helper.assertTrue(Carry.isCarried(player) && c.safe == 0, "enemies near: still carried, not safe yet");
            enemy.discard(); // got away
            Carry.tick(helper.getLevel(), c, NoirmConfig.DOWNED_REVIVE_TICKS.get());
            helper.assertTrue(!Carry.isCarried(player) && !player.isPassenger() && !Downed.isDowned(player) && player.isAlive(),
                    "safe: put down and revived");
            helper.assertTrue(Downed.isWounded(player) && !Downed.looksDowned(player), "up, wounded, standing");
            helper.assertTrue(Math.abs(friend.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) - walk) < 1.0e-6,
                    "the carrier walks normally again");
        } finally {
            enemy.discard();
            friend.discard();
            done(helper, player);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_downed_drop", timeoutTicks = 100)
    public static void aHardHitMakesTheCarrierDropYou(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        SparringNinja friend = ninja(helper);
        try {
            friend.makeResident(helper.absolutePos(new BlockPos(1, 1, 1)), 5);
            Downed.goDown(player);
            helper.assertTrue(Carry.pickUp(friend, player), "picked up");
            var source = helper.getLevel().damageSources().generic();
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingHurtEvent(friend, source, 1f));
            helper.assertTrue(Carry.isCarried(player), "a light hit: still carried");
            float hard = (float) NoirmConfig.f(NoirmConfig.DOWNED_CARRY_DROP_DAMAGE);
            net.minecraftforge.common.MinecraftForge.EVENT_BUS.post(new net.minecraftforge.event.entity.living.LivingHurtEvent(friend, source, hard));
            helper.assertTrue(!Carry.isCarried(player) && !player.isPassenger() && Downed.isDowned(player), "a hard hit: dropped, still down");
            helper.assertTrue(!Carry.canCarry(friend), "and the carrier can't pick you up again at once");
        } finally {
            friend.discard();
            done(helper, player);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_downed_npc_carry", timeoutTicks = 100)
    public static void aDownedNinjaIsCarriedOffByAnAlly(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        SparringNinja beaten = ninja(helper);
        SparringNinja mate = ninja(helper);
        try {
            beaten.setYielded(player.getUUID(), helper.getLevel().getGameTime() + 1000);
            helper.assertTrue(Carry.pickUp(mate, beaten) && beaten.getVehicle() == mate, "its ally picks it up");
            Carry.Carrying c = Carry.ofBody(beaten);
            helper.assertTrue(Carry.isThreat(beaten, mate, player), "the victor is a threat to it");
            helper.assertTrue(!Carry.canCarry(beaten) && Carry.isCarrying(mate), "the carried can't carry; the carrier is busy");
            Carry.tick(helper.getLevel(), c, NoirmConfig.DOWNED_REVIVE_TICKS.get());
            helper.assertTrue(!Carry.isCarried(beaten) && !beaten.isPassenger() && !beaten.isYielded()
                    && beaten.getPose() == net.minecraft.world.entity.Pose.STANDING, "safe: it gets back up");
        } finally {
            beaten.discard();
            mate.discard();
            done(helper, player);
        }
        helper.succeed();
    }

    /** The owner, 2026-12-09: "make ninjas deactivate fight mode when downed, im getting attacked by dying ninjas". */
    @GameTest(template = "empty", batch = "noirm_downed_stop", timeoutTicks = 100)
    public static void aDownedNinjaStopsFighting(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        try {
            SparringNinja enemy = ninja(helper);
            enemy.setTarget(player);
            helper.assertTrue(enemy.getTarget() == player, "it's fighting you");
            com.noirm.ally.Crew.yieldTo(enemy, player);
            helper.assertTrue(enemy.isYielded() && enemy.getTarget() == null, "down: it drops its target");
            enemy.setTarget(player);
            helper.assertTrue(enemy.getTarget() == null, "and takes no new one while it's down");
            helper.assertFalse(new com.noirm.entity.NinjaFightGoal(enemy).canUse(), "its fight goal won't run");
            helper.assertTrue(com.noirm.jutsu.ModeSystem.activeModes(enemy).isEmpty(), "no mode stays on");
            enemy.discard();
        } finally {
            done(helper, player);
        }
        helper.succeed();
    }
}
