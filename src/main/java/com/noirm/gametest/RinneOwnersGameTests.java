package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.ally.Crew;
import com.noirm.config.NoirmConfig;
import com.noirm.entity.SparringNinja;
import com.noirm.player.ShinobiData;
import com.noirm.registry.NoirmItems;
import com.noirm.rinnegan.RinneData;
import com.noirm.rinnegan.RinneEyesItem;
import com.noirm.rinnegan.RinneNpcs;
import com.noirm.rinnegan.RinnePath;
import com.noirm.rinnegan.RinneSigns;
import com.noirm.rinnegan.RinneSix;
import com.noirm.rinnegan.RinneTeachers;
import com.noirm.rinnegan.Rinnegan;
import com.noirm.rinnegan.VillageAwe;
import com.noirm.world.village.VillagePalette;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/** Who else has the rings, what a village does when it sees yours, and the signs before they open (docs/WAVE_RINNEGAN.md). */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RinneOwnersGameTests {
    private RinneOwnersGameTests() {}

    @GameTest(template = "empty", batch = "noirm_rinne_npc_late")
    public static void whoIsBeatenEarlyOpensThemLate(GameTestHelper helper) {
        ServerPlayer player = RinneganGameTests.uchiha(helper, "");
        SparringNinja plain = RinnePathsGameTests.ninja(helper, 0.5f, 2.5f), ringed = RinnePathsGameTests.ninja(helper, 2.5f, 2.5f);
        RinneNpcs.make(ringed, RinneNpcs.Kind.WILD, RinnePath.ASURA, 2, false);
        helper.assertTrue(Rinnegan.rings(ringed.mangekyoLook()) == 0, "nobody can tell before a fight");
        ringed.setHealth(1f);
        Crew.yieldTo(plain, player);
        Crew.yieldTo(ringed, player);
        helper.assertTrue(plain.isYielded(), "an ordinary ninja gives up");
        helper.assertTrue(!ringed.isYielded() && ringed.getHealth() >= ringed.getMaxHealth() * 0.45f, "this one isn't finished: " + ringed.getHealth());
        helper.assertTrue(Rinnegan.rings(ringed.mangekyoLook()) == 2, "their eyes open");
        Crew.yieldTo(ringed, player);
        helper.assertTrue(ringed.isYielded(), "but only once");
        TestKit.clearStrays(helper);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_rinne_npc_mercy")
    public static void theirEyesAreTakenOrTheyStayAndTeach(GameTestHelper helper) {
        ServerPlayer player = RinnePathsGameTests.ringed(helper);
        ShinobiData data = RinneganGameTests.data(player);
        SparringNinja spared = RinnePathsGameTests.ninja(helper, 2.5f, 2.5f);
        RinneNpcs.make(spared, RinneNpcs.Kind.WILD, RinnePath.PRETA, 2, true);
        RinneNpcs.mercy(player, spared.getId(), true);
        helper.assertTrue(spared.isAlive(), "nobody who still stands gives them up");
        spared.setYielded(player.getUUID(), helper.getLevel().getGameTime() + 400);
        RinneNpcs.mercy(player, spared.getId(), false);
        helper.assertTrue(spared.isAlive() && !spared.isYielded() && spared.isNoAi() && RinneNpcs.kind(spared) == RinneNpcs.Kind.TEACHER, "left alone, they sit down and stay");
        RinnePath best = RinneNpcs.best(spared);
        float before = Rinnegan.grown(data.eyes().rinne(), best);
        RinneTeachers.lesson(player, spared);
        float after = Rinnegan.grown(data.eyes().rinne(), best);
        helper.assertTrue(after > before, "a lesson: " + before + " to " + after);
        RinneTeachers.lesson(player, spared);
        helper.assertTrue(Rinnegan.grown(data.eyes().rinne(), best) == after, "one a day");
        spared.discard();

        SparringNinja taken = RinnePathsGameTests.ninja(helper, 1.5f, 2.5f);
        RinneNpcs.make(taken, RinneNpcs.Kind.WILD, RinnePath.DEVA, 2, true);
        taken.setYielded(player.getUUID(), helper.getLevel().getGameTime() + 400);
        RinneNpcs.mercy(player, taken.getId(), true);
        helper.assertFalse(taken.isAlive(), "they don't live without them");
        List<ItemEntity> eyes = helper.getLevel().getEntitiesOfClass(ItemEntity.class, player.getBoundingBox().inflate(6), i -> i.getItem().is(NoirmItems.RINNEGAN_EYES.get()));
        helper.assertTrue(eyes.size() == 1, "their eyes are yours: " + eyes.size());
        TestKit.clearStrays(helper);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_rinne_npc_crew")
    public static void aCrewMateCanCarryThemAndBorrowedEyesAreWeaker(GameTestHelper helper) {
        ServerPlayer player = RinneganGameTests.uchiha(helper, "");
        ShinobiData data = RinneganGameTests.data(player);
        SparringNinja mate = RinnePathsGameTests.ninja(helper, 2.5f, 2.5f);
        var eyes = RinneEyesItem.of("somebody");
        RinneNpcs.given(player, mate, eyes);
        helper.assertTrue(eyes.isEmpty() && RinneNpcs.kind(mate) == RinneNpcs.Kind.CREW && Rinnegan.rings(mate.mangekyoLook()) == 2, "they have them now");
        var more = RinneEyesItem.of("somebody else");
        RinneNpcs.given(player, mate, more);
        helper.assertFalse(more.isEmpty(), "nobody wears two pairs");
        mate.discard();
        Rinnegan.give(player, data, RinneData.Eyes.BORROWED);
        float borrowed = Rinnegan.power(player);
        Rinnegan.give(player, data, RinneData.Eyes.BOTH);
        helper.assertTrue(borrowed < Rinnegan.power(player), "somebody else's never see as well as your own: " + borrowed);
        TestKit.clearStrays(helper);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_rinne_npc_nagato")
    public static void nagatoSitsMadaraWaitsAndSomebodyWalksPast(GameTestHelper helper) {
        TestKit.openHall(helper, -10, -10, 12, 12, 8);
        ServerLevel level = helper.getLevel();
        SparringNinja nagato = RinneNpcs.spawn(level, RinneNpcs.Kind.NAGATO, RinnePathsGameTests.at(helper, 1, 1, 1));
        helper.assertTrue(nagato != null && nagato.isNoAi() && RinneNpcs.kind(nagato) == RinneNpcs.Kind.NAGATO, "he sits");
        helper.assertTrue((nagato.mangekyoLook() & RinneSix.THRONE) != 0 && Rinnegan.rings(nagato.mangekyoLook()) == 2, "in front of his wheel, his eyes open");
        helper.assertTrue(nagato.getMainHandItem().isEmpty() && nagato.getMaxHealth() > 200, "with empty hands: " + nagato.getMaxHealth());
        SparringNinja madara = RinneNpcs.spawn(level, RinneNpcs.Kind.MADARA, RinnePathsGameTests.at(helper, 6, 1, 6));
        helper.assertTrue(madara != null && Rinnegan.rings(madara.mangekyoLook()) == 0, "Madara keeps his for later");
        madara.discard();
        SparringNinja stranger = RinneNpcs.spawn(level, RinneNpcs.Kind.STRANGER, RinnePathsGameTests.at(helper, -5, 1, -5));
        helper.assertTrue(stranger != null, "somebody comes down the road");
        helper.assertTrue(Rinnegan.rings(stranger.mangekyoLook()) == 2 && !stranger.getItemBySlot(net.minecraft.world.entity.EquipmentSlot.HEAD).isEmpty(), "rings under a straw hat");
        for (SparringNinja one : new SparringNinja[] {stranger, nagato}) {
            helper.assertFalse(RinneSix.any(one), "nobody has stood up yet");
            one.discard();
        }
        TestKit.clearStrays(helper, 24);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_rinne_villages", timeoutTicks = 200)
    public static void aGreatGateShutsAndOpensAgain(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        Set<VillageAwe.Mood> moods = EnumSet.noneOf(VillageAwe.Mood.class);
        for (int i = 0; i < 60; i++) {
            BlockPos centre = new BlockPos(i * 97, 70, i * 211);
            moods.add(VillageAwe.mood(centre));
            helper.assertTrue(VillageAwe.mood(centre) == VillageAwe.mood(centre), "a village never changes its mind");
        }
        helper.assertTrue(moods.size() == 3, "all three kinds exist: " + moods);

        // a wall 12 blocks south of the middle, with a way through it 7 wide and 5 high
        TestKit.openHall(helper, -8, 6, 10, 18, 9);
        for (int x = -8; x <= 10; x++) {
            for (int y = 1; y <= 8; y++) {
                if (Math.abs(x - 1) > 3 || y > 5) {
                    helper.setBlock(new BlockPos(x, y, 13), Blocks.STONE);
                }
            }
        }
        VillageAwe.Village village = new VillageAwe.Village(RinnePathsGameTests.at(helper, 1, 1, 1), 12, VillagePalette.values()[0]);
        List<VillageAwe.Gate> gates = VillageAwe.gates(level, village).stream().filter(g -> g.middle().equals(RinnePathsGameTests.at(helper, 1, 1, 13))).toList();
        helper.assertTrue(gates.size() == 1 && gates.get(0).half() == 3 && gates.get(0).high() == 5, "one gateway in the wall: " + gates);
        VillageAwe.shut(level, gates.get(0), village.palette().gateDoor().defaultBlockState());
        helper.runAfterDelay(60, () -> {
            for (int x = -2; x <= 4; x++) {
                for (int y = 1; y <= 5; y++) {
                    helper.assertTrue(helper.getBlockState(new BlockPos(x, y, 13)).is(village.palette().gateDoor()), "nobody gets through at " + x + ", " + y);
                }
            }
            VillageAwe.openAll(level);
            for (int x = -2; x <= 4; x++) {
                helper.assertBlockPresent(Blocks.AIR, new BlockPos(x, 2, 13));
            }
            helper.assertBlockPresent(Blocks.STONE, new BlockPos(6, 2, 13));
            helper.succeed();
        });
    }

    @GameTest(template = "empty", batch = "noirm_rinne_signs")
    public static void theAnimalsStopAndStare(GameTestHelper helper) {
        ServerPlayer player = RinneganGameTests.uchiha(helper, "");
        TestKit.clearStrays(helper, 20);
        List<Animal> herd = new ArrayList<>();
        herd.add(helper.spawnWithNoFreeWill(EntityType.COW, 2.5f, 1f, 2.5f));
        helper.assertTrue(RinneSigns.stare(player) == 0, "one alone isn't a sign");
        herd.add(helper.spawnWithNoFreeWill(EntityType.SHEEP, 0.5f, 1f, 2.5f));
        helper.assertTrue(RinneSigns.stare(player) == 2 && herd.stream().allMatch(RinneSigns::stares), "two of them stop and look");
        herd.forEach(Animal::discard);
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_rinne_signs")
    public static void theWheelRemembersYourFirstAndYourLast(GameTestHelper helper) {
        RinneData rinne = new RinneData();
        rinne.died("the first", false);
        rinne.died("the second", false);
        rinne.died("a friend", true);
        rinne.died("a better friend", true);
        RinneData again = new RinneData();
        net.minecraft.nbt.CompoundTag tag = new net.minecraft.nbt.CompoundTag();
        rinne.save(tag);
        again.load(tag);
        helper.assertTrue(again.first().equals("the first") && again.lost().equals("a better friend"), "what the dreams show of you: " + again.first() + ", " + again.lost());
        helper.succeed();
    }

    @GameTest(template = "empty", batch = "noirm_rinne_npc_rare")
    public static void onlyAFewOfTheBestHaveThem(GameTestHelper helper) {
        NoirmConfig.RINNE_NPCS.override(0d);
        helper.assertFalse(RinneNpcs.chosen(com.noirm.bounty.NinjaClass.S, 0f), "nobody, if you want nobody");
        NoirmConfig.RINNE_NPCS.reset();
        int best = 0, plain = 0;
        for (int i = 0; i < 10_000; i++) {
            best += RinneNpcs.chosen(com.noirm.bounty.NinjaClass.S, i / 10_000f) ? 1 : 0;
            plain += RinneNpcs.chosen(com.noirm.bounty.NinjaClass.C, i / 10_000f) ? 1 : 0;
        }
        helper.assertTrue(plain == 0 && best > 0 && best < 500, "a tiny percentage of the strongest, and none of the rest: " + best + ", " + plain);
        helper.succeed();
    }
}
