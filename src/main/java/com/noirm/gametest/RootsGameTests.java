package com.noirm.gametest;

import com.mojang.authlib.GameProfile;
import com.noirm.Noirm;
import com.noirm.chakra.ChakraLooks;
import com.noirm.creator.CharacterCreator;
import com.noirm.creator.Childhood;
import com.noirm.creator.CreatorData;
import com.noirm.creator.CreatorPackets;
import com.noirm.creator.Kin;
import com.noirm.creator.PlayerLook;
import com.noirm.creator.PlayerLook.Slot;
import com.noirm.living.origin.FamilyTrades;
import com.noirm.living.rival.OldFriend;
import com.noirm.living.rival.Rival;
import com.noirm.living.rival.Rivals;
import com.noirm.player.ShinobiCapability;
import com.noirm.player.ShinobiData;
import com.noirm.world.village.FamilyHouse;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.common.util.FakePlayer;
import net.minecraftforge.common.util.FakePlayerFactory;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;
import java.util.UUID;

/** Where you come from (docs/WAVE_ROOTS.md): the family's house and trade, the friend who becomes the rival, stance and run, the chakra's shape. */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class RootsGameTests {
    private RootsGameTests() {}

    private static FakePlayer newcomer(GameTestHelper helper) {
        FakePlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "noirm_roots"));
        Vec3 at = helper.absoluteVec(new Vec3(1.5, 1, 1.5));
        player.moveTo(at.x, at.y, at.z, 0f, 0f);
        return player;
    }

    @GameTest(template = "empty", batch = "noirm_roots")
    public static void everyTradeHasItsCorner(GameTestHelper helper) {
        helper.assertTrue(FamilyTrades.all().size() == 8, "eight trades: " + FamilyTrades.all().keySet());
        for (Childhood.Choice choice : Childhood.get("noirm.family") == null ? Childhood.all().values().stream().filter(m -> m.kind().equals(Childhood.FAMILY)).findFirst().orElseThrow().choices()
                : Childhood.get("noirm.family").choices()) {
            FamilyTrades.Trade trade = FamilyTrades.all().get(choice.id());
            helper.assertTrue(trade != null, choice.id() + " has a file");
            helper.assertTrue(trade.blocks().size() == trade.corner().size() && !trade.blocks().contains(Blocks.AIR), choice.id() + ": every block is one: " + trade.corner());
            trade.gifts().forEach(g -> helper.assertTrue(!g.stack().isEmpty(), choice.id() + ": " + g.item() + " is a thing"));
            helper.assertTrue(!trade.gifts().isEmpty(), choice.id() + " gives something");
        }
        helper.succeed();
    }

    /** The house takes free ground, nobody's work, and what is in it follows how the family is. */
    @GameTest(template = "empty", batch = "noirm_roots_house", timeoutTicks = 200)
    public static void theHouseTakesFreeGround(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos from = helper.absolutePos(new BlockPos(1, 0, 1)).atY(232); // over every hill
        int half = 34;
        try {
            for (BlockPos p : BlockPos.betweenClosed(from.offset(-half, 0, -half), from.offset(half, 0, half))) {
                boolean fields = p.getX() > from.getX() - 4; // what somebody built covers more than half of it
                level.setBlock(p, fields ? Blocks.OAK_PLANKS.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
            FamilyHouse.Site site = FamilyHouse.find(level, from.above(), 12, 0, 60);
            helper.assertTrue(site != null, "there is room");
            helper.assertTrue(site.centre().getX() < from.getX() - 4 - FamilyHouse.WIDE / 2, "on the free side: " + site.centre().subtract(from));
            List<Block> corner = FamilyTrades.get("smith").blocks();
            FamilyHouse.build(level, site, 7L, FamilyHouse.State.LIVED, corner, 2);
            helper.assertTrue(level.getBlockEntity(FamilyHouse.chest(level, site)) instanceof Container, "the family's chest");
            int[] lived = count(level, site, corner);
            helper.assertTrue(lived[0] == 3 && lived[1] == corner.size(), "their two beds, yours and the smith's corner: " + lived[0] + ", " + lived[1]);
            for (BlockPos p : BlockPos.betweenClosed(from.offset(-3, 0, -half), from.offset(half, 0, half))) {
                helper.assertTrue(level.getBlockState(p).is(Blocks.OAK_PLANKS), "nobody's work was touched: " + p.subtract(from));
            }
            ((Container) level.getBlockEntity(FamilyHouse.chest(level, site))).setItem(3, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND));
            FamilyHouse.refurnish(level, site, 7L, FamilyHouse.State.MOURNING, corner, 0);
            helper.assertTrue(count(level, site, corner)[0] == 1, "only yours is left");
            helper.assertTrue(((Container) level.getBlockEntity(FamilyHouse.chest(level, site))).getItem(3).is(net.minecraft.world.item.Items.DIAMOND), "what you kept there is still yours");
        } finally {
            for (BlockPos p : BlockPos.betweenClosed(from.offset(-half, -8, -half), from.offset(half, 16, half))) {
                if (!level.getBlockState(p).isAir()) {
                    if (level.getBlockEntity(p) instanceof Container c) {
                        c.clearContent();
                    }
                    level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
                }
            }
        }
        helper.succeed();
    }

    private static int[] count(ServerLevel level, FamilyHouse.Site site, List<Block> corner) {
        int beds = 0;
        java.util.Set<Block> seen = new java.util.HashSet<>();
        for (BlockPos p : BlockPos.betweenClosed(site.centre().offset(-7, -1, -7), site.centre().offset(7, 6, 7))) {
            BlockState s = level.getBlockState(p);
            beds += s.getBlock() instanceof BedBlock && s.getValue(BedBlock.PART) == net.minecraft.world.level.block.state.properties.BedPart.HEAD ? 1 : 0;
            if (corner.contains(s.getBlock())) {
                seen.add(s.getBlock());
            }
        }
        return new int[] {beds, seen.size()};
    }

    /** The one you grew up with goes, once, and is the same person as your rival; saved and loaded too. */
    @GameTest(template = "empty", batch = "noirm_roots_friend")
    public static void aFriendBecomesTheRival(GameTestHelper helper) {
        FakePlayer player = newcomer(helper);
        Kin kin = Kin.roll(player.server, RandomSource.create(11));
        helper.assertTrue(kin.known() && !kin.father().isEmpty() && !kin.mother().isEmpty() && !kin.friend().isEmpty(), "everybody has a name");
        OldFriend.begin(player, kin, "");
        helper.assertTrue(Rivals.of(player) == null || !Rivals.of(player).name.equals(kin.friend()), "no answer, no friend");
        OldFriend.begin(player, kin, OldFriend.QUARREL);
        Rival r = Rivals.of(player);
        helper.assertTrue(r.name.equals(kin.friend()) && r.look.equals(kin.friendLook()) && r.phase.equals(OldFriend.FRIEND), "they are with you first");
        helper.assertTrue(OldFriend.step(player, "leave"), "their last day");
        r.leaves -= 5; // and you were not there
        OldFriend.tick(player, r);
        helper.assertTrue(r.phase.isEmpty(), "they left: '" + r.phase + "'");
        helper.assertTrue(!OldFriend.step(player, "leave"), "only once");
        helper.assertTrue(r.name.equals(kin.friend()) && r.look.equals(kin.friendLook()) && r.clans.equals(kin.friendClans()) && r.bond.equals(OldFriend.QUARREL), "the same person");
        helper.succeed();
    }

    /** Only what can be picked is kept, and a rare chakra you are born with stays. */
    @GameTest(template = "empty", batch = "noirm_roots")
    public static void theChakraYouPick(GameTestHelper helper) {
        helper.assertTrue(ChakraLooks.common().size() == 6 && ChakraLooks.isCommon("cold") && !ChakraLooks.isCommon("regal") && !ChakraLooks.isCommon("nonsense"), "six to pick from");
        for (String wish : new String[] {"cold", "regal", "nonsense"}) {
            FakePlayer player = newcomer(helper);
            ShinobiData data = ShinobiCapability.get(player).orElseThrow(IllegalStateException::new);
            CharacterCreator.beginFirstJoin(player, data);
            CharacterCreator.finish(player, data, new CreatorPackets.Finish(new PlayerLook(), "Hana", List.of(), "peace", "", "", wish));
            CreatorData creator = data.creator();
            helper.assertTrue(creator.chakra().equals(wish.equals("cold") ? "cold" : ""), wish + " kept as '" + creator.chakra() + "'");
            String born = data.chakraIdentity().texture();
            helper.assertTrue(!wish.equals("cold") || born.equals("cold") || !ChakraLooks.isCommon(born), "yours is cold, or rarer: " + born);
        }
        helper.succeed();
    }

    /** Looks from before keep the old stance and run; every new stance has its animations. */
    @GameTest(template = "empty", batch = "noirm_roots")
    public static void stancesAndRuns(GameTestHelper helper) {
        PlayerLook look = PlayerLook.random(RandomSource.create(5)).set(Slot.STANCE, 3).set(Slot.RUN, 2);
        PlayerLook back = PlayerLook.load(look.save());
        helper.assertTrue(back.id(Slot.STANCE).equals("wide") && back.id(Slot.RUN).equals("strides"), "saved and loaded");
        CompoundTag old = look.save();
        old.remove("stance");
        old.remove("run");
        PlayerLook before = PlayerLook.load(old);
        helper.assertTrue(before.id(Slot.STANCE).equals("book") && before.id(Slot.RUN).equals("swept"), "an old look stands and runs as it did: " + before.id(Slot.STANCE) + ", " + before.id(Slot.RUN));
        for (int i = 1; i < Slot.STANCE.size(); i++) {
            for (String kind : new String[] {"", "_aggressive", "_defensive", "_low", "_air"}) {
                String file = "/assets/noirm/player_animation/stance_own_" + Slot.STANCE.option(i) + kind + ".json";
                helper.assertTrue(RootsGameTests.class.getResource(file) != null, file);
            }
        }
        helper.succeed();
    }
}
