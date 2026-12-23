package com.noirm.gametest;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.noirm.Noirm;
import com.noirm.clan.ClanData;
import com.noirm.combat.CombatSystem;
import com.noirm.entity.NinjaLook;
import com.noirm.entity.SparringNinja;
import com.noirm.registry.NoirmEntities;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;
import net.minecraftforge.registries.ForgeRegistries;

import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** The small things an audit of the whole mod found out of place (docs/CHANGELOG.md, 0.54.0), kept from coming back. */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class PolishGameTests {
    private static final String BATCH = "noirm_polish";

    private PolishGameTests() {}

    /** Every block you can place comes back when you break it (the lab machines used to vanish), or says it drops nothing. */
    @GameTest(template = "empty", batch = BATCH)
    public static void everyBlockDropsSomething(GameTestHelper helper) {
        List<String> lost = new ArrayList<>();
        for (Block block : ForgeRegistries.BLOCKS.getValues()) {
            var id = ForgeRegistries.BLOCKS.getKey(block);
            if (id == null || !id.getNamespace().equals(Noirm.MOD_ID) || block.getLootTable().equals(BuiltInLootTables.EMPTY)
                    || block.asItem() == Items.AIR) {
                continue;
            }
            var drops = Block.getDrops(block.defaultBlockState(), helper.getLevel(), helper.absolutePos(new BlockPos(1, 1, 1)), null, null,
                    new ItemStack(Items.NETHERITE_PICKAXE));
            if (drops.isEmpty() && !helper.getLevel().getServer().getLootData().getElementOptional(
                    net.minecraft.world.level.storage.loot.LootDataType.TABLE, block.getLootTable()).isPresent()) {
                lost.add(id.getPath());
            }
        }
        helper.assertTrue(lost.isEmpty(), "these blocks have no loot table: " + lost);
        helper.succeed();
    }

    /** A crew mate you let go doesn't turn on you the moment you raise your guard, also after a save; others still pick fights. */
    @GameTest(template = "empty", batch = BATCH)
    public static void aDismissedCrewMatePartsAsAFriend(GameTestHelper helper) {
        Player leader = helper.makeMockPlayer();
        Player stranger = helper.makeMockPlayer();
        CombatSystem.setCombatMode(leader, true);
        CombatSystem.setCombatMode(stranger, true);
        SparringNinja mate = helper.spawnWithNoFreeWill(NoirmEntities.SPARRING_NINJA.get(), 1.5f, 1f, 1.5f);
        mate.joinClan(TestClans.PLAIN);
        mate.joinCrew(leader.getUUID());
        mate.leaveCrew();
        helper.assertFalse(mate.wouldChallenge(leader), "they part as friends");
        helper.assertTrue(mate.wouldChallenge(stranger), "but they're their own ninja again");
        CompoundTag tag = new CompoundTag();
        mate.saveWithoutId(tag);
        SparringNinja loaded = NoirmEntities.SPARRING_NINJA.get().create(helper.getLevel());
        loaded.load(tag);
        helper.assertFalse(loaded.wouldChallenge(leader), "and it's remembered after a save");
        CombatSystem.setCombatMode(leader, false);
        CombatSystem.setCombatMode(stranger, false);
        mate.discard();
        helper.succeed();
    }

    /** Named masters look like themselves (a fixed look, not a stranger's random one), and every bloodline has a name to show. */
    @GameTest(template = "empty", batch = BATCH)
    public static void mastersAndBloodlinesAreThemselves(GameTestHelper helper) {
        for (String folder : NinjaLook.FIXED_FOLDERS) {
            helper.assertTrue(NinjaLook.decode(NinjaLook.key(folder, 1)).values().equals(NinjaLook.decode(NinjaLook.key(folder, 99)).values()),
                    folder + " is one fixed look");
            helper.assertTrue(NinjaLook.decode(NinjaLook.key(folder, 1)).folder().equals(folder), folder + " has its own table");
        }
        helper.assertTrue(NinjaLook.decode("human_monster:1").get("hair_color").equals("#dfe2e8"), "Garou's hair is silver");
        helper.assertTrue(NinjaLook.decode("aburame_head:1").get("accessory").equals("shades"), "Shibi wears the clan's dark glasses");
        JsonObject lang = JsonParser.parseReader(new InputStreamReader(
                PolishGameTests.class.getResourceAsStream("/assets/noirm/lang/en_us.json"), StandardCharsets.UTF_8)).getAsJsonObject();
        ClanData.canonClans().forEach(clan -> clan.kekkeiGenkai().ifPresent(k ->
                helper.assertTrue(lang.has("kekkei.noirm." + k), "the bloodline " + k + " has a name")));
        helper.succeed();
    }
}
