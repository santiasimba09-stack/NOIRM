package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.config.NoirmConfig;
import com.noirm.entity.SparringNinja;
import com.noirm.player.ShinobiData;
import com.noirm.rinnegan.KeptMoons;
import com.noirm.rinnegan.RinneData;
import com.noirm.rinnegan.RinneHusk;
import com.noirm.rinnegan.RinneMastery;
import com.noirm.rinnegan.RinneNpcs;
import com.noirm.rinnegan.RinnePath;
import com.noirm.rinnegan.RinneShade;
import com.noirm.rinnegan.RinneShades;
import com.noirm.rinnegan.RinneTrade;
import com.noirm.rinnegan.RinneVerdict;
import com.noirm.rinnegan.Rinnegan;
import com.noirm.star.StarMetal;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.living.LivingAttackEvent;
import net.minecraftforge.event.entity.living.LivingChangeTargetEvent;
import net.minecraftforge.event.level.SleepFinishedTimeEvent;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** What the second round of the Rinnegan brought (docs/WAVE_RINNEGAN_2.md). */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RinnePolishGameTests {
    private RinnePolishGameTests() {}

    // ---------------------------------------------------------------- mastery

    /** "mastery must matter": five rings for every path, each further than the last, and they grow from who was beaten. */
    @GameTest(template = "empty", batch = "noirm_rinne_mastery")
    public static void fiveRingsAndEachIsFurther(GameTestHelper helper) {
        for (int i = 0; i <= 5; i++) {
            float grown = i / 5f;
            helper.assertTrue(Math.abs(RinneMastery.grown(RinneMastery.tenths(grown)) - grown) < 0.01f, "there and back again: " + grown);
            helper.assertTrue(RinneMastery.rings(RinneMastery.grown(RinneMastery.tenths(grown) + 1)) == i, "whole rings at " + grown + ": " + RinneMastery.rings(RinneMastery.grown(RinneMastery.tenths(grown) + 1)));
        }
        for (int i = 1; i < RinneMastery.RINGS.length; i++) {
            helper.assertTrue(RinneMastery.RINGS[i] > RinneMastery.RINGS[i - 1], "ring " + i + " is further away");
        }
        helper.assertTrue(RinneMastery.strength(1f) > 2.5f * RinneMastery.strength(0f), "whole mastery is worth it: " + RinneMastery.strength(0f) + " to " + RinneMastery.strength(1f));
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 1, 1);
        SparringNinja weak = RinnePathsGameTests.ninja(helper, 0.5f, 2.5f), strong = RinnePathsGameTests.ninja(helper, 2.5f, 2.5f);
        weak.setCombatStats(10, 10);
        strong.setCombatStats(160, 160);
        float none = RinneMastery.worth(zombie), little = RinneMastery.worth(weak), much = RinneMastery.worth(strong);
        helper.assertTrue(none < 1f && little < much / 5f, "a zombie teaches nothing, a master a lot: " + none + ", " + little + ", " + much);
        List.of(zombie, weak, strong).forEach(Entity::discard);
        helper.succeed();
    }

    /** The world's own rule for servers: anybody, one, nobody. */
    @GameTest(template = "empty", batch = "noirm_rinne_rule")
    public static void aWorldCanSayNo(GameTestHelper helper) {
        ServerPlayer player = RinneganGameTests.uchiha(helper, "senju");
        try {
            NoirmConfig.RINNEGAN.override("off");
            helper.assertFalse(Rinnegan.allowed(player), "nobody wakes them");
            NoirmConfig.RINNEGAN.override("normal");
            helper.assertTrue(Rinnegan.allowed(player), "anybody may");
        } finally {
            NoirmConfig.RINNEGAN.reset();
        }
        helper.succeed();
    }

    // ---------------------------------------------------------------- the moon you keep

    @GameTest(template = "empty", batch = "noirm_rinne_kept_moon")
    public static void aKeptMoonTakesItsShareAndGivesItBack(GameTestHelper helper) {
        ServerPlayer player = RinnePathsGameTests.ringed(helper);
        ShinobiData data = RinneganGameTests.data(player);
        float whole = data.getMaxChakra();
        helper.assertTrue(KeptMoons.keep(player), "it rises");
        helper.assertTrue(data.getMaxChakra() < whole * 0.95f, "and holds on to some of your chakra: " + data.getMaxChakra() + " of " + whole);
        helper.assertFalse(KeptMoons.keep(player), "nobody has two");
        helper.assertTrue(KeptMoons.direction(player.getUUID()).y > 0.2, "it hangs up there");
        helper.assertTrue(KeptMoons.letGo(player) && Math.abs(data.getMaxChakra() - whole) < 0.01f, "let go, it is all yours again");
        helper.assertFalse(KeptMoons.letGo(player), "and there is nothing more to let go");
        helper.succeed();
    }

    /** Another dimension's beds never move the sun; the moon's do. */
    @GameTest(template = "empty", batch = "noirm_rinne_moon_night")
    public static void aNightOnTheMoonIsANightOnTheEarth(GameTestHelper helper) {
        ServerLevel earth = helper.getLevel().getServer().overworld(), moon = earth.getServer().getLevel(KeptMoons.PLACE);
        helper.assertTrue(moon != null, "there is a moon to sleep on");
        long before = earth.getDayTime();
        try {
            earth.setDayTime(before - before % 24000L + 15000L);
            MinecraftForge.EVENT_BUS.post(new SleepFinishedTimeEvent(moon, 24000L, 15000L));
            helper.assertTrue(earth.getDayTime() == before - before % 24000L + 24000L, "it is morning down there: " + earth.getDayTime() % 24000L);
        } finally {
            earth.setDayTime(before);
        }
        helper.succeed();
    }

    // ---------------------------------------------------------------- big things

    /** A falling star asked fifty thousand blocks for water every tick, and the server stood still (EntityWadeMixin). */
    @GameTest(template = "empty", batch = "noirm_rinne_wade", timeoutTicks = 60)
    public static void whatIsHugeWadesWithItsFeet(GameTestHelper helper) {
        TestKit.floor(helper);
        ServerPlayer player = RinnePathsGameTests.ringed(helper);
        RinneHusk husk = RinneHusk.call(player, helper.absoluteVec(new Vec3(1.5, 1, -24)), 1f);
        AABB box = husk.getBoundingBox();
        helper.assertTrue(box.getXsize() > 10, "it is huge: " + box.getXsize());
        long from = System.nanoTime();
        for (int i = 0; i < 40; i++) {
            husk.baseTick();
        }
        double each = (System.nanoTime() - from) / 40e6;
        helper.assertTrue(husk.getBoundingBox().equals(box), "and as huge as before afterwards");
        helper.assertTrue(each < 4, "a moment of it costs nothing: " + each + " ms");
        husk.discard();
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, 1, 2, 1);
        helper.setBlock(new BlockPos(1, 2, 1), Blocks.WATER);
        zombie.baseTick();
        helper.assertTrue(zombie.isInWater(), "everybody else gets wet like always");
        zombie.discard();
        helper.setBlock(new BlockPos(1, 2, 1), Blocks.AIR);
        helper.succeed();
    }

    /** What a star leaves in the ground, once in a while: ore of its own. */
    @GameTest(template = "empty", batch = "noirm_rinne_star_metal")
    public static void aStarLeavesMetalInTheGround(GameTestHelper helper) {
        for (BlockPos p : BlockPos.betweenClosed(0, 0, 0, 2, 0, 2)) {
            helper.setBlock(p, Blocks.STONE);
        }
        int left = StarMetal.leave(helper.getLevel(), helper.absolutePos(new BlockPos(1, 1, 1)), 3, 1), found = 0;
        for (BlockPos p : BlockPos.betweenClosed(0, 0, 0, 2, 0, 2)) {
            if (helper.getBlockState(p).is(StarMetal.HEART.get())) {
                found++;
                helper.setBlock(p, Blocks.STONE);
            }
        }
        helper.assertTrue(left >= 1 && found == left, "lumps of it: " + left + ", found " + found);
        helper.succeed();
    }

    // ---------------------------------------------------------------- trading with a piece of the world

    @GameTest(template = "empty", batch = "noirm_rinne_trade_block", timeoutTicks = 60)
    public static void aBlockTakesYourPlace(GameTestHelper helper) {
        TestKit.openHall(helper, -6, -6, 8, 12, 6);
        ServerPlayer player = RinnePathsGameTests.ringed(helper);
        SparringNinja who = RinnePathsGameTests.ninja(helper, 1.5f, 1.5f);
        BlockPos stone = RinnePathsGameTests.at(helper, 1, 1, 7);
        helper.getLevel().setBlockAndUpdate(stone, Blocks.GOLD_BLOCK.defaultBlockState());
        helper.getLevel().setBlockAndUpdate(stone.above(), Blocks.GOLD_BLOCK.defaultBlockState());
        List<BlockPos> piece = RinneTrade.piece(helper.getLevel(), stone, who);
        helper.assertTrue(piece.size() == 2, "as much of it as they are tall: " + piece);
        Vec3 was = who.position();
        helper.assertTrue(RinneTrade.start(player, who, piece), "it starts");
        helper.succeedWhen(() -> {
            helper.assertTrue(who.position().distanceTo(Vec3.atBottomCenterOf(stone)) < 1.2, "they stand where the stone was: " + who.position());
            helper.assertTrue(helper.getLevel().getBlockState(BlockPos.containing(was)).is(Blocks.GOLD_BLOCK), "and it stands where they were");
            helper.assertFalse(helper.getLevel().getBlockState(stone).is(Blocks.GOLD_BLOCK), "there is only one of it");
            BlockPos.betweenClosedStream(BlockPos.containing(was).offset(-1, 0, -1), BlockPos.containing(was).offset(1, 3, 1)).forEach(p -> {
                if (helper.getLevel().getBlockState(p).is(Blocks.GOLD_BLOCK)) {
                    helper.getLevel().setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
                }
            });
            who.discard();
        });
    }

    // ---------------------------------------------------------------- those who are talking

    /** Passing ninja picked fights with somebody who only came to answer one question. */
    @GameTest(template = "empty", batch = "noirm_rinne_talks")
    public static void nobodyInterruptsThem(GameTestHelper helper) {
        TestKit.openHall(helper, -10, -10, 12, 12, 8);
        ServerLevel level = helper.getLevel();
        SparringNinja stranger = RinneNpcs.spawn(level, RinneNpcs.Kind.STRANGER, RinnePathsGameTests.at(helper, 1, 1, 1)), nagato = RinneNpcs.spawn(level, RinneNpcs.Kind.NAGATO, RinnePathsGameTests.at(helper, 6, 1, 6)),
                other = RinnePathsGameTests.ninja(helper, -3.5f, 1.5f);
        Zombie zombie = helper.spawnWithNoFreeWill(EntityType.ZOMBIE, -3, 1, 4);
        for (SparringNinja one : new SparringNinja[] {stranger, nagato}) {
            LivingChangeTargetEvent picks = new LivingChangeTargetEvent(other, one, LivingChangeTargetEvent.LivingTargetType.MOB_TARGET);
            MinecraftForge.EVENT_BUS.post(picks);
            helper.assertTrue(picks.isCanceled(), "nobody picks a fight with " + RinneNpcs.kind(one));
            helper.assertTrue(RinneNpcs.ownWords(one), RinneNpcs.kind(one) + " says their own words and nothing else");
        }
        LivingAttackEvent bite = new LivingAttackEvent(nagato, level.damageSources().mobAttack(zombie), 4f);
        MinecraftForge.EVENT_BUS.post(bite);
        helper.assertTrue(bite.isCanceled(), "no zombie gets between Nagato and whoever he talks to");
        helper.assertFalse(RinneNpcs.ownWords(other), "everybody else says what everybody says");
        List.of(stranger, nagato, other, zombie).forEach(Entity::discard);
        TestKit.clearStrays(helper, 24);
        helper.succeed();
    }

    /** The bell hears the same in somebody every time it is asked, and has words for it. */
    @GameTest(template = "empty", batch = "noirm_rinne_verdict")
    public static void theBellHearsTheSameTwice(GameTestHelper helper) {
        SparringNinja one = RinnePathsGameTests.ninja(helper, 1.5f, 1.5f);
        int hears = RinneVerdict.hears(one);
        helper.assertTrue(hears >= 0 && hears == RinneVerdict.hears(one), "always the same: " + hears);
        helper.assertTrue(RinneVerdict.heard(hears).getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents, "and it can be told");
        one.discard();
        helper.succeed();
    }

    /** More of them step out as the Path of the eyes grows, and each has its own place beside you. */
    @GameTest(template = "empty", batch = "noirm_rinne_shades_many", timeoutTicks = 60)
    public static void moreShadowsForWhoHasLearnt(GameTestHelper helper) {
        helper.assertTrue(RinneShades.count(1f) > RinneShades.count(0f), "a master has more: " + RinneShades.count(0f) + " to " + RinneShades.count(1f));
        ServerPlayer player = RinnePathsGameTests.ringed(helper);
        RinneShades.rise(player, RinneShades.count(1f), 1f, 600);
        List<RinneShade> all = List.copyOf(RinneShades.of(player));
        helper.assertTrue(all.size() == RinneShades.count(1f), "all of them: " + all.size());
        RinneShades.home(player);
        all.forEach(Entity::discard);
        helper.succeed();
    }

    /** Both eyes, one path chosen, put away: what they learnt stays, wherever it is kept. */
    @GameTest(template = "empty", batch = "noirm_rinne_mastery")
    public static void whatWasLearntIsKept(GameTestHelper helper) {
        ServerPlayer player = RinnePathsGameTests.ringed(helper);
        ShinobiData data = RinneganGameTests.data(player);
        RinneMastery.set(player, data, 0.6f, RinnePath.ASURA);
        RinneData rinne = data.eyes().rinne();
        helper.assertTrue(RinneMastery.rings(rinne, RinnePath.ASURA) == 3 && RinneMastery.rings(rinne, RinnePath.PRETA) == 0, "three rings of one path: " + RinneMastery.rings(rinne, RinnePath.ASURA));
        Rinnegan.putAway(player, data);
        helper.assertTrue(RinneMastery.rings(rinne, RinnePath.ASURA) == 3, "still there with the eyes shut");
        helper.assertFalse(RinneMastery.all(rinne), "and it isn't everything");
        RinneMastery.set(player, data, 1f, null);
        helper.assertTrue(RinneMastery.all(rinne), "now it is");
        helper.succeed();
    }
}
