package com.noirm.gametest;

import com.noirm.Noirm;
import com.noirm.economy.RyoPouchItem;
import com.noirm.mission.CareerItems;
import com.noirm.world.village.VillageBuilder;
import com.noirm.world.village.VillageCanvas;
import com.noirm.world.village.VillageKind;
import com.noirm.world.village.VillageLoot;
import com.noirm.world.village.VillagePalette;
import com.noirm.world.village.VillagePlan.LotType;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.LootTable;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.gametest.GameTestHolder;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

import java.util.List;

/** The chests and barrels of our villages, outposts, the Falls and Amado's labs hold loot from the mod (0.46.0). */
@GameTestHolder(Noirm.MOD_ID)
@PrefixGameTestTemplate(false)
public final class VillageLootGameTests {
    private VillageLootGameTests() {}

    private static List<ItemStack> roll(ServerLevel level, ResourceLocation id, BlockPos at) {
        LootTable table = level.getServer().getLootData().getLootTable(id);
        LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, Vec3.atCenterOf(at)).create(LootContextParamSets.CHEST);
        return table.getRandomItems(params);
    }

    private static String lootTable(BlockEntity be) {
        return be instanceof RandomizableContainerBlockEntity ? be.saveWithoutMetadata().getString("LootTable") : "";
    }

    /** Every table loads (an unknown item would empty it) and gives something; the Kage's vault pays real ryo. */
    @GameTest(template = "empty", batch = "noirm_loot_tables")
    public static void everyStructureLootTableGivesSomething(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos at = helper.absolutePos(new BlockPos(1, 1, 1));
        for (ResourceLocation id : VillageLoot.ALL) {
            helper.assertTrue(level.getServer().getLootData().getLootTable(id) != LootTable.EMPTY, "no loot table " + id + " (a bad item name?)");
            int items = 0;
            for (int i = 0; i < 20; i++) {
                items += roll(level, id, at).size();
            }
            helper.assertTrue(items > 0, id + " gave nothing in 20 chests");
        }
        int ryo = 0;
        for (int i = 0; i < 30; i++) {
            for (ItemStack stack : roll(level, VillageLoot.KAGE, at)) {
                if (stack.is(CareerItems.RYO_POUCH.get())) {
                    ryo += RyoPouchItem.amount(stack);
                }
            }
        }
        helper.assertTrue(ryo > 0, "the Kage's vault holds pouches with ryo in them");
        helper.succeed();
    }

    /** Each kind of building gets its own room's loot; every chest in an outpost is a supply box. */
    @GameTest(template = "empty", batch = "noirm_loot_tables")
    public static void buildingsPickTheirRoomsLoot(GameTestHelper helper) {
        helper.assertTrue(VillageLoot.forLot(VillageKind.TOWN, LotType.RAMEN_SHOP) == VillageLoot.KITCHEN, "ramen in the ramen shop");
        helper.assertTrue(VillageLoot.forLot(VillageKind.CAPITAL, LotType.GUARD_POST) == VillageLoot.ARMORY, "weapons at the guard post");
        helper.assertTrue(VillageLoot.forLot(VillageKind.CAPITAL, LotType.HOSPITAL) == VillageLoot.HOSPITAL, "medicine in the hospital");
        helper.assertTrue(VillageLoot.forLot(VillageKind.CAPITAL, LotType.ACADEMY) == VillageLoot.ACADEMY, "practice gear at the Academy");
        helper.assertTrue(VillageLoot.forLot(VillageKind.TOWN, LotType.HOUSE) == VillageLoot.HOUSE, "food at home");
        helper.assertTrue(VillageLoot.forLot(VillageKind.OUTPOST, LotType.HOUSE) == VillageLoot.OUTPOST, "supplies in an outpost");
        helper.assertTrue(VillageLoot.street(VillageKind.TOWN) == VillageLoot.STREET, "produce in street barrels");
        // The canvas stocks what it places while a table is set, and nothing otherwise.
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(1, 1, 1));
        VillageCanvas canvas = new VillageCanvas(level, new BoundingBox(origin).inflatedBy(2), origin, Rotation.NONE);
        canvas.loot = VillageLoot.KITCHEN;
        canvas.set(0, 0, 0, Blocks.CHEST);
        canvas.set(1, 0, 0, Blocks.BARREL);
        canvas.loot = null;
        canvas.set(0, 0, 1, Blocks.BARREL);
        try {
            helper.assertTrue(lootTable(level.getBlockEntity(origin)).equals(VillageLoot.KITCHEN.toString()), "the chest got the kitchen's loot");
            helper.assertTrue(lootTable(level.getBlockEntity(origin.east())).equals(VillageLoot.KITCHEN.toString()), "so did the barrel");
            helper.assertTrue(lootTable(level.getBlockEntity(origin.south())).isEmpty(), "with no table set, a barrel stays empty");
        } finally {
            for (BlockPos p : List.of(origin, origin.east(), origin.south())) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        helper.succeed();
    }

    /** A whole outpost: every chest and barrel it built holds the outpost's supplies. */
    @GameTest(template = "empty", batch = "noirm_loot_outpost", timeoutTicks = 40)
    public static void anOutpostsChestsHoldSupplies(GameTestHelper helper) {
        ServerLevel level = helper.getLevel();
        BlockPos origin = helper.absolutePos(new BlockPos(1, 1, 1));
        BoundingBox area = new BoundingBox(origin.getX() - 18, origin.getY() - 15, origin.getZ() - 18,
                origin.getX() + 18, origin.getY() + 18, origin.getZ() + 18);
        BlockState[] saved = new BlockState[area.getXSpan() * area.getYSpan() * area.getZSpan()];
        int i = 0;
        for (BlockPos pos : BlockPos.betweenClosed(area.minX(), area.minY(), area.minZ(), area.maxX(), area.maxY(), area.maxZ())) {
            saved[i++] = level.getBlockState(pos);
        }
        VillageBuilder.build(level, area, VillageKind.OUTPOST, VillagePalette.LEAF, origin, Rotation.NONE, 42L);
        try {
            int containers = 0;
            int at = 0;
            for (BlockPos pos : BlockPos.betweenClosed(area.minX(), area.minY(), area.minZ(), area.maxX(), area.maxY(), area.maxZ())) {
                BlockState was = saved[at++];
                // only what the outpost built: a scan this wide can reach a neighbouring test's chest
                if (level.getBlockState(pos) != was && VillageLoot.holdsLoot(level.getBlockState(pos).getBlock())) {
                    containers++;
                    String table = lootTable(level.getBlockEntity(pos));
                    helper.assertTrue(table.equals(VillageLoot.OUTPOST.toString()), "a container at " + pos.subtract(origin) + " holds " + table);
                }
            }
            helper.assertTrue(containers > 0, "the outpost has chests or barrels");
        } finally {
            level.getEntitiesOfClass(LivingEntity.class, AABB.of(area).inflate(2), e -> !(e instanceof Player)).forEach(LivingEntity::discard);
            i = 0;
            for (BlockPos pos : BlockPos.betweenClosed(area.minX(), area.minY(), area.minZ(), area.maxX(), area.maxY(), area.maxZ())) {
                BlockState old = saved[i++];
                if (level.getBlockState(pos) != old) {
                    if (level.getBlockEntity(pos) instanceof RandomizableContainerBlockEntity box) {
                        box.setLootTable(null, 0L); // (or breaking it would spill the supplies)
                        box.clearContent();
                    }
                    level.setBlock(pos, old, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
            }
            level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, AABB.of(area).inflate(2)).forEach(e -> e.discard());
        }
        helper.succeed();
    }
}
