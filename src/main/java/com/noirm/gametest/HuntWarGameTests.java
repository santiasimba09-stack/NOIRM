package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.clan.ClanSystem;
import com.noirm.clan.Nature;
import com.noirm.config.NoirmConfig;
import com.noirm.entity.SparringNinja;
import com.noirm.registry.NoirmEntities;
import com.noirm.player.ShinobiData;
import com.noirm.world.event.WorldEvents;
import com.noirm.world.hunt.Heat;
import com.noirm.world.hunt.HunterSquads;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

import static com.noirm.gametest.TestKit.floor;

/**
 * Hunter squads and world events (docs/WAVE_WORLD.md): heat rises with who you are and what you did; a hunt
 * goes shadow → gather → wait → warn → ambush with a squad prepared against your nature; killing the scout
 * calls it off; the counter-nature wheel; a war starts, scores, brings its Kage and ends; the XP multiplier and
 * its cap; and the event commands.
 */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class HuntWarGameTests {
    private HuntWarGameTests() {}

    private static ServerPlayer player(GameTestHelper helper) {
        ServerPlayer player = ProgressGameTests.player(helper);
        ClanSystem.assign(player, ProgressGameTests.data(player), TestClans.FIRE);
        Heat.clear(player);
        return player;
    }

    @GameTest(template = "empty", batch = "noirm_hunt_heat")
    public static void heatRisesWithEyesKillsAndBounty(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        ShinobiData data = ProgressGameTests.data(player);
        float base = Heat.of(player);
        data.eyes().setSharinganStage(1);
        float eyes = Heat.of(player);
        helper.assertTrue(Math.abs(eyes - base - Heat.SHARINGAN) < 0.01f, "a Sharingan adds " + Heat.SHARINGAN + " (" + base + " → " + eyes + ")");
        Heat.hunterKilled(player);
        float killed = Heat.of(player);
        helper.assertTrue(killed >= eyes + Heat.PER_KILL + 1f, "a hunter killed adds heat and a bounty (" + eyes + " → " + killed + ")");
        helper.assertTrue(Heat.bounty(player) == Heat.BOUNTY_PER_KILL, "the bounty grows per kill");
        helper.assertTrue(Heat.chancePerMinute(Heat.MIN_TO_HUNT - 1, 100) == 0f, "too little heat: never hunted");
        helper.assertTrue(Heat.chancePerMinute(60, 100) > Heat.chancePerMinute(30, 100), "more heat: hunted sooner");
        helper.assertTrue(Heat.squadSize(0, 6) == 3 && Heat.squadSize(100, 6) == 6 && Heat.squadSize(100, 4) == 4, "squad size grows with heat, capped");
        helper.assertTrue(Heat.strength(50) > Heat.strength(10), "stronger with more heat");
        Heat.clear(player);
        ProgressGameTests.leave(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_hunt_fame")
    public static void killingNinjasSpreadsFameThatFades(GameTestHelper helper) {
        ServerPlayer player = player(helper);
        SparringNinja victim = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), new BlockPos(1, 1, 1));
        try {
            helper.assertTrue(Heat.fameHeat(player) == 0f, "no kills, no fame");
            float before = Heat.of(player);
            // Any ninja killed by your hand (the death hook in HunterSquads): fame by its class.
            float expected = Heat.famePerKill(com.noirm.bounty.NinjaClass.of(victim));
            net.minecraftforge.common.ForgeHooks.onLivingDeath(victim, helper.getLevel().damageSources().playerAttack(player));
            helper.assertTrue(Math.abs(Heat.fameHeat(player) - expected) < 0.01f, "a ninja killed: fame +" + expected + " (got " + Heat.fameHeat(player) + ")");
            helper.assertTrue(Heat.of(player) > before && Heat.parts(player).get("fame") > 0f, "it shows in your heat and its breakdown");
            Heat.ninjaKilled(player, com.noirm.bounty.NinjaClass.S);
            helper.assertTrue(Heat.famePerKill(com.noirm.bounty.NinjaClass.S) == 5f * Heat.famePerKill(com.noirm.bounty.NinjaClass.D), "an S-class kill weighs 5 D-class ones");
            float fame = Heat.fameHeat(player);
            helper.assertTrue(fame >= expected + 5f - 0.01f, "stronger kills, more fame (" + fame + ")");
            for (int i = 0; i < 20; i++) {
                Heat.ninjaKilled(player, com.noirm.bounty.NinjaClass.S);
            }
            helper.assertTrue(Heat.fameHeat(player) <= NoirmConfig.f(NoirmConfig.HUNT_FAME_MAX) + 0.01f, "capped at fameMax");
            // Ten minutes of play later: 2 less (1 per 5 minutes).
            var stat = net.minecraft.stats.Stats.CUSTOM.get(net.minecraft.stats.Stats.PLAY_TIME);
            float capped = Heat.fameHeat(player);
            player.getStats().setValue(player, stat, player.getStats().getValue(stat) + 2 * NoirmConfig.HUNT_FAME_FADE_MINUTES.get() * 1200);
            helper.assertTrue(Math.abs(Heat.fameHeat(player) - (capped - 2f)) < 0.01f, "fame fades slowly (" + capped + " → " + Heat.fameHeat(player) + ")");
            NoirmConfig.HUNT_FAME_PER_KILL.override(0.0);
            float now = Heat.fameHeat(player);
            Heat.ninjaKilled(player, com.noirm.bounty.NinjaClass.S);
            helper.assertTrue(Heat.fameHeat(player) == now, "famePerKill 0 turns it off");
        } finally {
            NoirmConfig.resetAll();
            victim.discard();
            Heat.clear(player);
            ProgressGameTests.leave(helper, player);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_hunt_counter")
    public static void huntersPickTheCounterNature(GameTestHelper helper) {
        helper.assertTrue(HunterSquads.counterTo(Nature.LIGHTNING) == Nature.WIND, "wind beats lightning");
        helper.assertTrue(HunterSquads.counterTo(Nature.WIND) == Nature.FIRE, "fire beats wind");
        helper.assertTrue(HunterSquads.counterTo(Nature.FIRE) == Nature.WATER, "water beats fire");
        helper.assertTrue(HunterSquads.counterTo(Nature.EARTH) == Nature.LIGHTNING, "lightning beats earth");
        helper.assertTrue(HunterSquads.counterTo(null) == null, "no nature, no counter");
        ServerPlayer player = player(helper); // a Fire clan
        HunterSquads.Intel intel = HunterSquads.observe(player);
        helper.assertTrue(intel.main() == Nature.FIRE && intel.counter() == Nature.WATER, "a Fire user gets Water hunters: " + intel);
        ProgressGameTests.leave(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_hunt_phases", timeoutTicks = 200)
    public static void aHuntGoesFromShadowToAmbush(GameTestHelper helper) {
        floor(helper);
        ServerLevel level = helper.getLevel();
        ServerPlayer player = player(helper);
        HunterSquads.Hunt hunt = HunterSquads.start(player, true);
        helper.assertTrue(hunt != null && hunt.phase == HunterSquads.Phase.SHADOW, "a forced hunt starts shadowing");
        Entity scout = level.getEntity(hunt.scout);
        helper.assertTrue(scout instanceof SparringNinja s && s.hasEffect(MobEffects.INVISIBILITY), "the scout is there, hidden");
        helper.assertTrue(HunterSquads.isScout(scout) && HunterSquads.steers((SparringNinja) scout), "the hunt moves its scout");
        helper.assertTrue(!com.noirm.world.wild.WildNinjas.wouldAttack((SparringNinja) scout, player), "a scout never starts a fight");
        helper.assertTrue(HunterSquads.advance(player) == HunterSquads.Phase.GATHER, "shadow → gather");
        helper.assertTrue(HunterSquads.advance(player) == HunterSquads.Phase.WAIT, "gather → the scout reports");
        helper.assertTrue(hunt.scout == null && hunt.intel != null && hunt.intel.counter() == Nature.WATER, "it learned the counter: " + hunt.intel);
        helper.assertTrue(HunterSquads.advance(player) == HunterSquads.Phase.WARN, "wait → the warning");
        helper.assertTrue(HunterSquads.advance(player) == HunterSquads.Phase.AMBUSH, "warn → the ambush");
        helper.assertTrue(!hunt.hunters.isEmpty(), "hunters came");
        for (UUID id : hunt.hunters) {
            Entity e = level.getEntity(id);
            helper.assertTrue(e instanceof SparringNinja n && n.natures().getOrDefault(Nature.WATER, 0f) >= 1f, "every hunter learned Water");
            helper.assertTrue(com.noirm.world.wild.WildNinjas.wouldAttack((SparringNinja) e, player), "hunters go for the hunted");
        }
        List<UUID> hunters = List.copyOf(hunt.hunters);
        helper.assertTrue(HunterSquads.stop(player) && HunterSquads.hunt(player) == null, "the hunt can be called off");
        for (UUID id : hunters) {
            helper.assertTrue(level.getEntity(id) == null, "the hunters leave with it");
        }
        Heat.clear(player);
        ProgressGameTests.leave(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_hunt_scout", timeoutTicks = 200)
    public static void killingTheScoutCallsTheHuntOff(GameTestHelper helper) {
        floor(helper);
        ServerPlayer player = player(helper);
        HunterSquads.Hunt hunt = HunterSquads.start(player, true);
        helper.assertTrue(hunt != null, "a hunt started");
        Entity scout = helper.getLevel().getEntity(hunt.scout);
        float before = Heat.killHeat(player);
        // (The scout rolls its clan like any ninja: a smoke or liquid body or a substitution can let one blow through.)
        helper.assertTrue(TestHits.land((SparringNinja) scout, helper.getLevel().damageSources().playerAttack(player), 10000f), "the blow lands");
        helper.assertTrue(HunterSquads.hunt(player) == null, "the scout died before reporting: no hunt");
        helper.assertTrue(Heat.killHeat(player) > before, "killing it raised your heat");
        helper.assertTrue(Heat.nextHunt(player) > 0, "and the cooldown started");
        Heat.clear(player);
        ProgressGameTests.leave(helper, player);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_event_war", timeoutTicks = 200)
    public static void aWarStartsScoresAndEnds(GameTestHelper helper) {
        floor(helper);
        ServerLevel level = helper.getLevel();
        WorldEvents events = WorldEvents.get(level.getServer());
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        try {
            helper.assertTrue(events.start(level, WorldEvents.Kind.WAR, at), "the war starts");
            helper.assertTrue(WorldEvents.current() == WorldEvents.Kind.WAR && events.front().equals(at), "it's on, at the front");
            helper.assertTrue(WorldEvents.xpMultiplier(null) == 5f, "XP ×5 in a war (born in war: very strong or dead young)");
            NoirmConfig.WAR_XP.override(7.0);
            helper.assertTrue(WorldEvents.xpMultiplier(null) == 7f, "the cap leaves room above ×5");
            NoirmConfig.WAR_XP.override(50.0);
            helper.assertTrue(WorldEvents.xpMultiplier(null) == WorldEvents.MAX_XP, "never above ×" + WorldEvents.MAX_XP);
            NoirmConfig.WAR_XP.reset();
            List<SparringNinja> a = events.squad(level, WorldEvents.SIDE_A, null);
            List<SparringNinja> b = events.squad(level, WorldEvents.SIDE_B, null);
            helper.assertTrue(!a.isEmpty() && !b.isEmpty(), "both sides send squads");
            helper.assertTrue(WorldEvents.sameSide(a.get(0), a.get(a.size() - 1)) && !WorldEvents.sameSide(a.get(0), b.get(0)), "sides are sides");
            helper.assertTrue(com.noirm.world.wild.WildNinjas.wouldAttack(a.get(0), b.get(0)), "they fight the other side");
            helper.assertTrue(!com.noirm.world.wild.WildNinjas.wouldAttack(a.get(0), a.get(a.size() - 1)) || a.size() == 1, "not their own");
            a.get(0).hurt(level.damageSources().generic(), 10000f);
            helper.assertTrue(events.score(WorldEvents.SIDE_B) == 1, "a side-A ninja down: B scores");
            SparringNinja kage = events.summonKage(level, WorldEvents.SIDE_B);
            helper.assertTrue(kage != null && events.finalBattle() && kage.getUUID().equals(events.boss()), "the losing side's Kage comes");
            kage.hurt(level.damageSources().generic(), 100000f);
            helper.assertTrue(events.kind() == WorldEvents.Kind.NONE && WorldEvents.current() == WorldEvents.Kind.NONE, "the Kage fell: the war is over");
            helper.assertTrue(WorldEvents.xpMultiplier(null) == 1f && WorldEvents.soldiers(0) == 0, "XP back to normal, soldiers gone home");
            for (SparringNinja n : b) {
                helper.assertTrue(n.isRemoved() || !n.isAlive(), "the other side went home too");
            }
        } finally {
            NoirmConfig.WAR_XP.reset();
            if (events.kind() != WorldEvents.Kind.NONE) {
                events.finish(level, WorldEvents.SIDE_NEUTRAL);
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_event_commands", timeoutTicks = 100)
    public static void eventCommandsStartAndStop(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        var source = level.getServer().createCommandSourceStack().withLevel(level).withPermission(4).withSuppressedOutput()
                .withPosition(helper.absoluteVec(new net.minecraft.world.phys.Vec3(1.5, 1, 1.5)));
        var commands = level.getServer().getCommands();
        try {
            commands.performPrefixedCommand(source, "noirm event start uprising");
            helper.assertTrue(WorldEvents.current() == WorldEvents.Kind.UPRISING, "the command starts an uprising");
            helper.assertTrue(WorldEvents.wildRateMultiplier() == WorldEvents.UPRISING_RATE && WorldEvents.rogueWeightMultiplier() > 1,
                    "more rogues during an uprising");
            commands.performPrefixedCommand(source, "noirm event status");
            commands.performPrefixedCommand(source, "noirm event stop");
            helper.assertTrue(WorldEvents.current() == WorldEvents.Kind.NONE && WorldEvents.wildRateMultiplier() == 1f, "the command stops it");
        } finally {
            WorldEvents events = WorldEvents.get(level.getServer());
            if (events.kind() != WorldEvents.Kind.NONE) {
                events.finish(level, WorldEvents.SIDE_NEUTRAL);
            }
        }
        helper.succeed();
    }
}
