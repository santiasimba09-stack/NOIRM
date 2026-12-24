package com.noirm.star;

import com.noirm.Noirm;
import com.noirm.gear.GearItem;
import com.noirm.gear.GearMaterial;
import com.noirm.gear.GearPerk;
import com.noirm.weapon.NinjaBladeItem;
import com.noirm.weapon.WeaponTiers;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.PickaxeItem;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/**
 * Star metal: what lies in the heart of a star that has come down (docs/WAVE_RINNEGAN_2.md). There is no other way to it than to have one fall.
 * All of it wants to go down: the swords throw whoever is in the air to the ground, the armour lets its owner fall like a star ({@link StarWear}),
 * the pick and the spade take a whole ring of blocks, the axe a whole tree ({@link StarTools}).
 *
 * <p>Pictures: {@code tools/weapongen/gen_star.py} (icons, tools, blocks) and {@code tools/gear/star_wear.py} (worn).
 */
public final class StarMetal {
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, Noirm.MOD_ID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, Noirm.MOD_ID);
    /** Everything that is forged or found, in the order of the creative tab. */
    public static final List<RegistryObject<? extends Item>> ALL = new ArrayList<>();

    /** A cracked lump of the star itself, still hot. */
    public static final RegistryObject<Block> HEART = BLOCKS.register("star_heart", () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_BLACK)
            .strength(24f, 1200f).sound(SoundType.ANCIENT_DEBRIS).requiresCorrectToolForDrops().lightLevel(s -> 9).emissiveRendering((s, l, p) -> false)));
    public static final RegistryObject<Block> BLOCK = BLOCKS.register("star_metal_block", () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.TERRACOTTA_BLUE)
            .strength(40f, 1200f).sound(SoundType.NETHERITE_BLOCK).requiresCorrectToolForDrops().lightLevel(s -> 7)));

    public static final RegistryObject<Item> HEART_ITEM = item("star_heart", () -> new BlockItem(HEART.get(), rare()));
    public static final RegistryObject<Item> BLOCK_ITEM = item("star_metal_block", () -> new BlockItem(BLOCK.get(), rare()));
    public static final RegistryObject<Item> RAW = item("raw_star_metal", () -> new Item(rare()));
    public static final RegistryObject<Item> INGOT = item("star_metal_ingot", () -> new Item(rare()));

    public static final RegistryObject<NinjaBladeItem> KATANA = item("star_katana", () -> new NinjaBladeItem("star_katana", rare()));
    public static final RegistryObject<NinjaBladeItem> NODACHI = item("star_nodachi", () -> new NinjaBladeItem("star_nodachi", rare()));
    public static final RegistryObject<Item> PICKAXE = item("star_pickaxe", () -> new PickaxeItem(WeaponTiers.STAR, 1, -2.8f, rare()));
    public static final RegistryObject<Item> AXE = item("star_axe", () -> new AxeItem(WeaponTiers.STAR, 5f, -3f, rare()));
    public static final RegistryObject<Item> SHOVEL = item("star_shovel", () -> new ShovelItem(WeaponTiers.STAR, 1.5f, -3f, rare()));
    public static final RegistryObject<Item> HOE = item("star_hoe", () -> new HoeItem(WeaponTiers.STAR, -5, 0f, rare()));

    public static final RegistryObject<Item> HELMET = worn("star_helmet", ArmorItem.Type.HELMET);
    public static final RegistryObject<Item> CHESTPLATE = worn("star_chestplate", ArmorItem.Type.CHESTPLATE);
    public static final RegistryObject<Item> LEGGINGS = worn("star_leggings", ArmorItem.Type.LEGGINGS);
    public static final RegistryObject<Item> BOOTS = worn("star_boots", ArmorItem.Type.BOOTS);

    private StarMetal() {}

    private static Item.Properties rare() {
        return new Item.Properties().rarity(Rarity.EPIC).fireResistant();
    }

    private static <T extends Item> RegistryObject<T> item(String id, Supplier<T> made) {
        RegistryObject<T> item = ITEMS.register(id, made);
        ALL.add(item);
        return item;
    }

    private static RegistryObject<Item> worn(String id, ArmorItem.Type type) {
        return item(id, () -> new GearItem(GearMaterial.STAR, type, "star", GearPerk.STAR, 0f, rare()));
    }

    /** Lumps of it where something has struck: {@code many} at most, in the solid ground round {@code at}. */
    public static int leave(ServerLevel level, BlockPos at, int many, int wide) {
        int left = 0;
        for (int i = 0; i < many * 6 && left < many; i++) {
            BlockPos.MutableBlockPos p = at.offset(level.random.nextInt(wide * 2 + 1) - wide, 3, level.random.nextInt(wide * 2 + 1) - wide).mutable();
            for (int down = 0; down < 14 && level.getBlockState(p).getCollisionShape(level, p).isEmpty(); down++) {
                p.move(0, -1, 0);
            }
            if (!level.getBlockState(p).getCollisionShape(level, p).isEmpty() && level.getBlockState(p).getDestroySpeed(level, p) >= 0 && level.getBlockEntity(p) == null && !level.getBlockState(p).is(HEART.get())) {
                level.setBlock(p, HEART.get().defaultBlockState(), 3);
                com.noirm.vfx.Vfx.burst(level, com.noirm.vfx.Vfx.glow(0xFFE2A0, 0xE0501A, 0.4f, 0.05f, 26), Vec3.atCenterOf(p).add(0, 0.7, 0), 6, 0.4, 0.05);
                left++;
            }
        }
        return left;
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        modBus.addListener(StarMetal::creativeTabs);
    }

    private static void creativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.COMBAT) {
            List.of(KATANA, NODACHI, AXE, HELMET, CHESTPLATE, LEGGINGS, BOOTS).forEach(event::accept);
        } else if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            List.of(SHOVEL, PICKAXE, AXE, HOE).forEach(event::accept);
        } else if (event.getTabKey() == CreativeModeTabs.INGREDIENTS) {
            List.of(RAW, INGOT).forEach(event::accept);
        } else if (event.getTabKey() == CreativeModeTabs.NATURAL_BLOCKS) {
            event.accept(HEART_ITEM);
        } else if (event.getTabKey() == CreativeModeTabs.BUILDING_BLOCKS) {
            event.accept(BLOCK_ITEM);
        }
    }
}
