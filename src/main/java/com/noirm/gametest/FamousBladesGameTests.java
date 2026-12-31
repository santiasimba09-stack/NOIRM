package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.entity.SparringNinja;
import com.noirm.living.history.BladeDuels;
import com.noirm.living.history.FamousBlades;
import com.noirm.living.history.HistoryRoll;
import com.noirm.living.history.WorldHistory;
import com.noirm.weapon.MistBlades;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

/** Who has the famous weapons, what people know about it, and the fights over them (docs/WEAPONS.md). */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class FamousBladesGameTests {
    private FamousBladesGameTests() {}

    @GameTest(template = "empty", batch = "noirm_famous_roll", timeoutTicks = 200)
    public static void someHaveOwnersSomeLieInGravesSomeNobodyKnows(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        int owners = 0, graves = 0, lost = 0, unknown = 0;
        try {
            for (long seed = 1; seed <= 12; seed++) {
                WorldHistory h = HistoryRoll.roll(level, seed);
                helper.assertTrue(h.legends.size() == 6 && FamousBlades.all(h).stream().map(s -> s.blade).distinct().count() == 13, "one of each, thirteen in all");
                for (WorldHistory.Swordsman s : h.legends) {
                    boolean grave = h.caches.stream().anyMatch(c -> c.what.equals(s.blade));
                    owners += s.entry >= 0 ? 1 : 0;
                    graves += grave ? 1 : 0;
                    lost += s.entry < 0 && !grave ? 1 : 0;
                    helper.assertFalse(s.entry >= 0 && grave, s.id + " is in one place");
                    String said = ((TranslatableContents) FamousBlades.said(level.getServer(), s).getContents()).getKey();
                    helper.assertTrue(s.known != said.equals("living.blade.unknown"), s.id + ": what is said fits what is known: " + said);
                }
                unknown += (int) FamousBlades.all(h).stream().filter(s -> !s.known).count();
            }
            helper.assertTrue(owners > 10 && graves > 12 && lost > 5, "some of each: " + owners + " owners, " + graves + " graves, " + lost + " lost");
            helper.assertTrue(unknown > 40 && unknown < 120, "people know about half of them: " + unknown + " of 156 unknown");
        } finally {
            HistoryRoll.clear(level);
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_famous_rival", timeoutTicks = 100)
    public static void rivalsComeAndCanTakeIt(GameTestHelper helper) {
        for (int x = -7; x <= 9; x++) {
            for (int z = -7; z <= 9; z++) {
                helper.setBlock(new BlockPos(x, 0, z), net.minecraft.world.level.block.Blocks.STONE);
            }
        }
        ServerPlayer player = ProgressGameTests.player(helper);
        player.setPos(helper.absoluteVec(new Vec3(1.5, 1, 1.5)));
        SparringNinja rival = null;
        try {
            helper.assertTrue(FamousBlades.carried(player) == null, "nothing to come for");
            player.getInventory().setItem(3, new ItemStack(MistBlades.TOTSUKA.get()));
            helper.assertTrue(FamousBlades.carried(player) == MistBlades.TOTSUKA.get(), "that they would want");
            rival = BladeDuels.rival(player, MistBlades.TOTSUKA.get());
            helper.assertTrue(rival != null && rival.getTarget() == player && !rival.getMainHandItem().isEmpty(), "somebody comes for it, armed");
            BladeDuels.takes(player, rival);
            helper.assertTrue(rival.getMainHandItem().is(MistBlades.TOTSUKA.get()) && FamousBlades.carried(player) == null, "who wins takes it");
        } finally {
            if (rival != null) {
                rival.discard();
            }
            ProgressGameTests.leave(helper, player);
            for (int x = -7; x <= 9; x++) {
                for (int z = -7; z <= 9; z++) {
                    if (x < 0 || x > 2 || z < 0 || z > 2) {
                        helper.setBlock(new BlockPos(x, 0, z), net.minecraft.world.level.block.Blocks.AIR);
                    }
                }
            }
        }
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_famous_mist", timeoutTicks = 100)
    public static void theMistGivesAwayABladeNobodyHas(GameTestHelper helper) {
        TestKit.floor(helper);
        ServerLevel level = helper.getLevel();
        ServerPlayer player = ProgressGameTests.player(helper);
        player.setPos(helper.absoluteVec(new Vec3(1.5, 1, 1.5)));
        SparringNinja one = helper.spawnWithNoFreeWill(com.noirm.registry.NoirmEntities.SPARRING_NINJA.get(), 1.5f, 1f, 2.5f);
        try {
            WorldHistory h = HistoryRoll.roll(level, 7L);
            WorldHistory.Swordsman s = h.swordsmen.get(0);
            s.fallen = true;
            h.caches.removeIf(c -> c.what.equals(s.blade));
            BladeDuels.mark(one, player, true);
            BladeDuels.beaten(one, player);
            helper.assertTrue(player.getInventory().contains(new ItemStack(MistBlades.byId(h.swordsmen.stream().filter(x -> !x.holder.isEmpty()).findFirst().orElseThrow().blade))),
                    "the test is passed, the blade changes hands");
            BladeDuels.beaten(one, player);
            helper.assertTrue(h.swordsmen.stream().filter(x -> !x.holder.isEmpty()).count() == 1, "once");
        } finally {
            one.discard();
            HistoryRoll.clear(level);
            ProgressGameTests.leave(helper, player);
        }
        helper.succeed();
    }
}
