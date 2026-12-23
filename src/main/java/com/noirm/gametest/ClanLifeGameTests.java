package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.clan.ClanSystem;
import com.noirm.clanlife.Arrests;
import com.noirm.clanlife.ClanDeeds;
import com.noirm.clanlife.ClanGrounds;
import com.noirm.clanlife.ClanPeople;
import com.noirm.clanlife.ClanRegistry;
import com.noirm.clanlife.Massacre;
import com.noirm.clanlife.NakaHall;
import com.noirm.clanlife.NakaLore;
import com.noirm.clanlife.Spar;
import com.noirm.clanlife.WarFanItem;
import com.noirm.clanlife.WarFanStory;
import com.noirm.dojutsu.EyeSide;
import com.noirm.dojutsu.Izanagi;
import com.noirm.dojutsu.Sharingan;
import com.noirm.entity.SparringNinja;
import com.noirm.heart.Asks;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmBlocks;
import com.noirm.registry.NoirmEntities;
import com.noirm.world.village.ClanCompounds;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** The great clans' quarters and what happens in them (docs/WAVE_BOTH_EYES.md). */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class ClanLifeGameTests {
    private ClanLifeGameTests() {}

    private static ShinobiData data(ServerPlayer player) {
        return ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
    }

    private static ServerPlayer player(GameTestHelper helper, Vec3 at) {
        ServerPlayer player = ProgressGameTests.player(helper);
        player.moveTo(at.x, at.y, at.z, 0, 0);
        ClanSystem.assign(player, data(player), TestClans.SHARINGAN);
        return player;
    }

    private static SparringNinja ninja(GameTestHelper helper, Vec3 at) {
        SparringNinja n = NoirmEntities.SPARRING_NINJA.get().create(helper.getLevel());
        n.moveTo(at.x, at.y, at.z, 180, 0);
        TestKit.steady(n);
        helper.getLevel().addFreshEntity(n);
        return n;
    }

    /** Raises quarters of {@code style} high above the test, checks them, and takes them down again. */
    private static void raised(GameTestHelper helper, int style, java.util.function.BiConsumer<ServerLevel, ClanGrounds.Grounds> check) {
        ServerLevel level = helper.getLevel();
        BlockPos middle = helper.absolutePos(BlockPos.ZERO).atY(230);
        ClanCompounds.raise(level, middle, style);
        ClanGrounds grounds = ClanGrounds.of(level);
        ClanGrounds.Grounds g = grounds.nearest(style == 0 ? ClanGrounds.UCHIHA : style == 1 ? ClanGrounds.HYUGA : ClanGrounds.SHRINE, middle, 12);
        try {
            helper.assertTrue(g != null, "the quarters are written down");
            check.accept(level, g);
        } finally {
            if (g != null) {
                grounds.remove(g);
            }
            for (BlockPos p : BlockPos.betweenClosed(middle.offset(-34, -24, -34), middle.offset(34, 26, 34))) {
                if (!level.getBlockState(p).isAir()) {
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
                }
            }
            level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, new net.minecraft.world.phys.AABB(middle).inflate(40)).forEach(net.minecraft.world.entity.Entity::discard);
        }
    }

    private static void standable(GameTestHelper helper, ServerLevel level, ClanGrounds.Grounds g, String... spots) {
        for (String name : spots) {
            BlockPos at = g.spot(name);
            helper.assertTrue(at != null, g.clan + ": no " + name);
            helper.assertTrue(level.getBlockState(at).getCollisionShape(level, at).max(net.minecraft.core.Direction.Axis.Y) < 0.2 && level.getBlockState(at.above()).getCollisionShape(level, at.above()).isEmpty(),
                    g.clan + ": " + name + " is walled in by " + level.getBlockState(at) + " / " + level.getBlockState(at.above()));
            helper.assertTrue(!level.getBlockState(at.below()).isAir(), g.clan + ": nothing under " + name);
        }
    }

    @GameTest(template = "empty", batch = "noirm_clanlife_uchiha", timeoutTicks = 200)
    public static void theUchihaQuarterHidesAHallUnderItsShrine(GameTestHelper helper) {
        raised(helper, 0, (level, g) -> {
            standable(helper, level, g, "centre", "gate", "head", "captain", "station", "cell0", "cell1", "home0", "home1", "jetty", "shrine");
            BlockPos mat = g.spot("tatami");
            helper.assertTrue(level.getBlockState(mat).is(NoirmBlocks.SEALED_TATAMI.get()), "the seventh mat is a door, not " + level.getBlockState(mat));
            NakaHall.dig(level, ClanGrounds.of(level), g);
            helper.assertTrue(g.has("hall") && level.getBlockState(g.spot("tablet")).is(NoirmBlocks.NAKA_TABLET.get()), "the stone stands in the hall");
            standable(helper, level, g, "hall", "hall_door");
            for (int y = 1; y <= 8; y++) {
                helper.assertTrue(level.getBlockState(mat.below(y)).is(Blocks.LADDER), "a ladder " + y + " below the mat");
            }
            helper.assertTrue(NakaHall.hallAt(level, g.spot("tablet")) == g && NakaHall.hallAt(level, g.spot("head")) == null, "the hall knows its own");
        });
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_clanlife_hyuga", timeoutTicks = 200)
    public static void theHyugaLiveInTwoHouses(GameTestHelper helper) {
        raised(helper, 1, (level, g) -> {
            standable(helper, level, g, "centre", "gate", "inner_gate", "branch0", "branch1", "branch2", "branch3", "head", "child", "dojo", "pond");
            BlockPos head = g.spot("head"), branch = g.spot("branch0");
            helper.assertTrue(head.getY() > branch.getY() && head.getZ() < g.spot("inner_gate").getZ() && branch.getZ() > g.spot("inner_gate").getZ(), "the main house stands higher and behind the inner gate");
        });
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_clanlife_shrine", timeoutTicks = 200)
    public static void aLonelyShrineHasTheSameMat(GameTestHelper helper) {
        raised(helper, 2, (level, g) -> {
            standable(helper, level, g, "shrine");
            helper.assertTrue(level.getBlockState(g.spot("tatami")).is(NoirmBlocks.SEALED_TATAMI.get()), "its seventh mat is a door too");
            NakaHall.dig(level, ClanGrounds.of(level), g);
            helper.assertTrue(level.getBlockState(g.spot("tablet")).is(NoirmBlocks.NAKA_TABLET.get()), "the same stone below");
        });
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_clanlife_stone")
    public static void theStoneGivesWhatTheEyesCanRead(GameTestHelper helper) {
        TestKit.floor(helper);
        ServerPlayer player = player(helper, helper.absoluteVec(new Vec3(0.5, 1, 0.5)));
        ShinobiData data = data(player);
        BlockPos stone = helper.absolutePos(new BlockPos(1, 1, 2));
        helper.getLevel().setBlockAndUpdate(stone, NoirmBlocks.NAKA_TABLET.get().defaultBlockState());
        helper.assertTrue(NakaLore.deepest(data.eyes()) == -1 && !NakaLore.read(player, stone, 0), "plain eyes see scratches");
        for (int i = 0; i < 3; i++) {
            Sharingan.advance(player, data, "x");
        }
        Sharingan.setActive(player, data, false);
        helper.assertFalse(NakaLore.read(player, stone, 0), "it needs an open eye");
        Sharingan.setActive(player, data, true);
        helper.assertTrue(NakaLore.deepest(data.eyes()) == NakaLore.FORBIDDEN && !NakaLore.read(player, stone, NakaLore.GUARDIAN), "three tomoe stop at the third part");
        int fires = data.jutsu().known().size();
        helper.assertTrue(NakaLore.read(player, stone, NakaLore.FIRE) && NakaLore.read(player, stone, NakaLore.FORBIDDEN), "it can be read");
        helper.assertTrue(data.jutsu().knows(Izanagi.JUTSU) && data.jutsu().known().size() > fires, "Izanagi is written there");
        helper.assertTrue(data.eyes().growth().hasRead(NakaLore.FIRE) && !data.eyes().growth().hasRead(NakaLore.GUARDIAN), "what was read is remembered");
        ShinobiData copy = new ShinobiData();
        copy.load(data.save());
        helper.assertTrue(copy.eyes().growth().hasRead(NakaLore.FORBIDDEN), "and kept");
        helper.getLevel().removeBlock(stone, false);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_clanlife_rope", timeoutTicks = 200)
    public static void whoGivesUpCanBeTiedAndHandedOver(GameTestHelper helper) {
        TestKit.floor(helper);
        ServerPlayer player = player(helper, helper.absoluteVec(new Vec3(0.5, 1, 0.5)));
        SparringNinja n = ninja(helper, helper.absoluteVec(new Vec3(1.5, 1, 1.5)));
        ServerLevel level = helper.getLevel();
        helper.assertFalse(Arrests.tie(player, n), "nobody who still stands lets themselves be tied");
        com.noirm.ally.Crew.yieldTo(n, player);
        helper.assertTrue(Arrests.tie(player, n) && Arrests.isTied(n) && !n.isYielded(), "who gave up is tied");
        n.setTarget(player);
        helper.runAfterDelay(10, () -> {
            helper.assertTrue(n.getTarget() == null, "tied hands don't fight");
            ClanGrounds grounds = ClanGrounds.of(level);
            BlockPos here = helper.absolutePos(new BlockPos(1, 1, 1));
            ClanGrounds.Grounds g = grounds.put(ClanGrounds.UCHIHA, here, "station", here);
            grounds.put(ClanGrounds.UCHIHA, here, "cell1", here);
            int before = com.noirm.economy.Ryo.balance(player);
            Arrests.handOver(player, n, g);
            grounds.remove(g);
            helper.assertTrue(!Arrests.isTied(n) && com.noirm.economy.Ryo.balance(player) == before + Arrests.OTHERS, "the desk pays for anyone you bring");
            n.discard();
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "noirm_clanlife_spar")
    public static void aSparEndsBeforeAnyoneFalls(GameTestHelper helper) {
        TestKit.floor(helper);
        ServerPlayer player = player(helper, helper.absoluteVec(new Vec3(0.5, 1, 0.5)));
        SparringNinja n = ninja(helper, helper.absoluteVec(new Vec3(1.5, 1, 1.5)));
        boolean[] won = new boolean[1];
        helper.assertTrue(Spar.start(player, n, w -> won[0] = w) && Spar.between(player, n) && !Spar.start(player, n, w -> {}), "one match at a time");
        n.hurt(helper.getLevel().damageSources().playerAttack(player), 10000);
        helper.assertTrue(n.isAlive(), "a friendly fight kills nobody");
        Spar.finish(player, true);
        helper.assertTrue(won[0] && !Spar.sparring(player) && n.getTarget() == null && n.getHealth() >= n.getMaxHealth() * 0.59f, "it ends well for both");
        n.discard();
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_clanlife_fan")
    public static void theWarFanThrowsBackPeopleAndJutsu(GameTestHelper helper) {
        TestKit.floor(helper);
        ServerPlayer player = player(helper, helper.absoluteVec(new Vec3(0.5, 1, 0.5)));
        SparringNinja n = ninja(helper, helper.absoluteVec(new Vec3(0.5, 1, 2.6)));
        WarFanStory.setStage(player, 4);
        helper.assertTrue(player.getInventory().contains(new ItemStack(ClanRegistry.WAR_FAN.get())) && WarFanStory.stage(player) == 4, "the gift is in your hands");
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(ClanRegistry.WAR_FAN.get()));
        WarFanItem.blow(player, 1);
        helper.assertTrue(n.getDeltaMovement().z > 1.2, "the storm throws them back, got " + n.getDeltaMovement());
        n.discard();
        helper.assertFalse(WarFanItem.turnsJutsu(player), "lowered, it turns nothing");
        com.noirm.combat.CombatSystem.setCombatMode(player, true);
        com.noirm.combat.CombatSystem.setGuard(player, true);
        helper.assertTrue(WarFanItem.turnsJutsu(player) && !WarFanItem.turnsJutsu(player), "raised, it sends one back and then rests");
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_clanlife_massacre")
    public static void afterTheNightNobodyComesBack(GameTestHelper helper) {
        TestKit.floor(helper);
        ServerLevel level = helper.getLevel();
        ClanGrounds grounds = ClanGrounds.of(level);
        BlockPos here = helper.absolutePos(new BlockPos(1, 1, 1));
        ClanGrounds.Grounds g = grounds.put(ClanGrounds.UCHIHA, here, "centre", here);
        try {
            long day = level.getDayTime() / 24000L;
            Massacre.newDay(level, 1, net.minecraft.util.RandomSource.create(1));
            helper.assertFalse(g.has("signs"), "never before day " + Massacre.FIRST_DAY);
            Massacre.decide(level, g, day);
            helper.assertTrue(g.has("signs") && Massacre.nightOf(g) == day + Massacre.SIGNS, "there are signs first");
            ClanGrounds copy = ClanGrounds.load(grounds.save(new net.minecraft.nbt.CompoundTag()));
            ClanGrounds.Grounds again = copy.nearest(ClanGrounds.UCHIHA, here, 2);
            helper.assertTrue(again != null && again.has("signs") && again.spot("centre").equals(here), "all of it is kept");
            var history = com.noirm.living.history.WorldHistory.get(level.getServer());
            var before = history.power.get(ClanGrounds.UCHIHA);
            Massacre.end(level, g, null);
            helper.assertTrue(g.gone() && !g.has("signs") && Massacre.nightOf(g) == -1, "and then they're gone");
            if (before == null) {
                history.power.remove(ClanGrounds.UCHIHA);
            } else {
                history.power.put(ClanGrounds.UCHIHA, before);
            }
            Massacre.force(level, g, "undo");
            helper.assertFalse(g.gone(), "the command can take it back");
        } finally {
            grounds.remove(g);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_clanlife_ask")
    public static void theCaptainHandsOutNames(GameTestHelper helper) {
        TestKit.floor(helper);
        ServerPlayer player = player(helper, helper.absoluteVec(new Vec3(0.5, 1, 0.5)));
        ServerLevel level = helper.getLevel();
        ClanGrounds grounds = ClanGrounds.of(level);
        BlockPos here = helper.absolutePos(new BlockPos(1, 1, 1));
        ClanGrounds.Grounds g = grounds.put(ClanGrounds.UCHIHA, here, "captain", here);
        SparringNinja captain = ninja(helper, helper.absoluteVec(new Vec3(1.5, 1, 1.5)));
        try {
            Arrests.captain(player, captain, g);
            Asks.answer(player, 0);
            helper.assertTrue(ClanDeeds.of(player).contains("Job") && player.getInventory().contains(new ItemStack(ClanRegistry.ARREST_ROPE.get())), "a name and a rope");
        } finally {
            grounds.remove(g);
            captain.discard();
        }
        helper.succeed();
    }
}
