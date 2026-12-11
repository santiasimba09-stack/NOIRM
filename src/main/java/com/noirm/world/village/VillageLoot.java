package com.noirm.world.village;

import com.noirm.Noirm;
import com.noirm.world.village.VillagePlan.LotType;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.ChestBlock;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;

import java.util.List;

/**
 * What the chests and barrels of our villages hold: each building's containers get the loot table of its kind of room
 * ({@code data/noirm/loot_tables/chests/village/*.json}, written by {@code tools/lootgen/gen_structure_loot.py}).
 * Homes keep food and a few tools, kitchens ramen, the Academy practice gear, the armoury weapons, the hospital
 * medicine, the Kage tower its vault; every chest in an outpost is a soldier's supply box. The table rolls the first
 * time someone opens it, so {@code /reload} changes chests nobody has opened yet.
 */
public final class VillageLoot {
    public static final ResourceLocation HOUSE = table("village/house");
    public static final ResourceLocation CHIEF = table("village/chief");
    public static final ResourceLocation KITCHEN = table("village/kitchen");
    public static final ResourceLocation SHOP = table("village/shop");
    public static final ResourceLocation STOREHOUSE = table("village/storehouse");
    public static final ResourceLocation GARDEN = table("village/garden");
    public static final ResourceLocation ACADEMY = table("village/academy");
    public static final ResourceLocation TRAINING = table("village/training");
    public static final ResourceLocation HOSPITAL = table("village/hospital");
    public static final ResourceLocation ARMORY = table("village/armory");
    public static final ResourceLocation KAGE = table("village/kage");
    public static final ResourceLocation SHRINE = table("village/shrine");
    public static final ResourceLocation ONSEN = table("village/onsen");
    public static final ResourceLocation CLAN = table("village/clan");
    public static final ResourceLocation STREET = table("village/street");
    public static final ResourceLocation OUTPOST = table("outpost");
    public static final ResourceLocation FALLS = table("falls_supply");
    public static final ResourceLocation LAB = table("lab_supply");

    /** Every table above (the game test checks each one loads and gives something). */
    public static final List<ResourceLocation> ALL = List.of(HOUSE, CHIEF, KITCHEN, SHOP, STOREHOUSE, GARDEN, ACADEMY, TRAINING,
            HOSPITAL, ARMORY, KAGE, SHRINE, ONSEN, CLAN, STREET, OUTPOST, FALLS, LAB);

    private VillageLoot() {}

    private static ResourceLocation table(String path) {
        return new ResourceLocation(Noirm.MOD_ID, "chests/" + path);
    }

    /** The table for the containers of a building of {@code type} in a village of {@code kind} (null: a lone building). */
    public static ResourceLocation forLot(VillageKind kind, LotType type) {
        if (kind == VillageKind.OUTPOST) {
            return OUTPOST;
        }
        return switch (type) {
            case CHIEF_HOUSE, INN -> CHIEF;
            case RESTAURANT, RAMEN_SHOP -> KITCHEN;
            case SHOP, STALL -> SHOP;
            case WAREHOUSE, YARD -> STOREHOUSE;
            case GARDEN, PARK, GIANT_TREE -> GARDEN;
            case ACADEMY -> ACADEMY;
            case TRAINING_GROUND, JONIN_STATION -> TRAINING;
            case HOSPITAL -> HOSPITAL;
            case GUARD_POST, WATCHTOWER -> ARMORY;
            case KAGE_TOWER -> KAGE;
            case SHRINE, CEMETERY -> SHRINE;
            case ONSEN -> ONSEN;
            case CLAN_COMPOUND -> CLAN;
            default -> HOUSE;
        };
    }

    /** The table for barrels standing on a village's streets. */
    public static ResourceLocation street(VillageKind kind) {
        return kind == VillageKind.OUTPOST ? OUTPOST : STREET;
    }

    public static boolean holdsLoot(Block block) {
        return block instanceof ChestBlock || block instanceof BarrelBlock;
    }

    /** Gives the chest or barrel at {@code pos} the loot table {@code table} (it rolls when first opened). */
    public static void stock(BlockGetter level, BlockPos pos, ResourceLocation table) {
        if (table != null) {
            RandomizableContainerBlockEntity.setLootTable(level, RandomSource.create(pos.asLong() * 31L + table.hashCode()), pos, table);
        }
    }
}
