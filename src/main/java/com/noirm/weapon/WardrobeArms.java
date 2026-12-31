package com.noirm.weapon;

import com.noirm.Noirm;
import net.minecraft.tags.ItemTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.DropExperienceBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

/** The weapons and tools of the wardrobe wave (0.65.0; docs/WEAPONS.md): what is new beside the blades there were. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class WardrobeArms {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, Noirm.MOD_ID);
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, Noirm.MOD_ID);
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, Noirm.MOD_ID);
    /** In creative-tab order. */
    public static final List<RegistryObject<? extends Item>> ALL = new ArrayList<>();
    /** Weapons made of chakra metal: chakra goes into them twice as fast. */
    public static final TagKey<Item> CHAKRA_METAL_MADE = ItemTags.create(Noirm.id("chakra_metal_made"));

    public static final RegistryObject<NinjaBladeItem> SCYTHE = item("scythe", () -> new NinjaBladeItem("scythe", new Item.Properties().rarity(Rarity.UNCOMMON)));
    public static final RegistryObject<NinjaBladeItem> SAI = item("sai", () -> new NinjaBladeItem("sai", new Item.Properties()));
    public static final RegistryObject<GiantFanItem> GIANT_FAN = item("giant_fan", GiantFanItem::new);
    public static final RegistryObject<WarBowItem> BOW = item("bow", () -> new WarBowItem(new Item.Properties().durability(700).rarity(Rarity.UNCOMMON)));
    public static final RegistryObject<GunItem> GUN = item("gun", () -> new GunItem(new Item.Properties().durability(180)));

    public static final RegistryObject<ThrowingWeaponItem> SMOKE_BOMB = item("smoke_bomb", () -> new ThrowingWeaponItem(new Item.Properties().stacksTo(16), ThrowStats.SMOKE_BOMB, 0f, 0f, null, false));
    public static final RegistryObject<ThrowingWeaponItem> FLASH_BOMB = item("flash_bomb", () -> new ThrowingWeaponItem(new Item.Properties().stacksTo(16), ThrowStats.FLASH_BOMB, 0f, 0f, null, false));
    public static final RegistryObject<NinjaWire> NINJA_WIRE = item("ninja_wire", () -> new NinjaWire(new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> BELL_TRAP = item("bell_trap", () -> new Item(new Item.Properties().stacksTo(16)));
    public static final RegistryObject<Item> SPIKE_TRAP = item("spike_trap", () -> new Item(new Item.Properties().stacksTo(16)));
    public static final RegistryObject<WeaponScrollItem> WEAPON_SCROLL = item("weapon_scroll", () -> new WeaponScrollItem(new Item.Properties().stacksTo(1).rarity(Rarity.UNCOMMON)));

    public static final RegistryObject<WeaponCare.CoatingItem> COATING_NUMBING = item("coating_numbing", () -> new WeaponCare.CoatingItem(WeaponCare.Coat.NUMBING));
    public static final RegistryObject<WeaponCare.CoatingItem> COATING_WEAKENING = item("coating_weakening", () -> new WeaponCare.CoatingItem(WeaponCare.Coat.WEAKENING));
    public static final RegistryObject<WeaponCare.CoatingItem> COATING_FIRE = item("coating_fire", () -> new WeaponCare.CoatingItem(WeaponCare.Coat.FIRE));
    public static final RegistryObject<WeaponCare.WhetstoneItem> WHETSTONE = item("whetstone", WeaponCare.WhetstoneItem::new);
    public static final RegistryObject<SmithHammerItem> SMITH_HAMMER = item("smith_hammer", SmithHammerItem::new);

    public static final RegistryObject<Block> CHAKRA_ORE = BLOCKS.register("chakra_metal_ore", () -> new DropExperienceBlock(BlockBehaviour.Properties.of()
            .mapColor(MapColor.DEEPSLATE).requiresCorrectToolForDrops().strength(5f, 4f).sound(SoundType.DEEPSLATE).lightLevel(s -> 4), net.minecraft.util.valueproviders.UniformInt.of(3, 6)));
    public static final RegistryObject<BlockItem> CHAKRA_ORE_ITEM = item("chakra_metal_ore", () -> new BlockItem(CHAKRA_ORE.get(), new Item.Properties()));
    public static final RegistryObject<Item> RAW_CHAKRA_METAL = item("raw_chakra_metal", () -> new Item(new Item.Properties().rarity(Rarity.UNCOMMON)));
    public static final RegistryObject<Item> CHAKRA_METAL_INGOT = item("chakra_metal_ingot", () -> new Item(new Item.Properties().rarity(Rarity.UNCOMMON)));

    /** Not for hands: what the bow and the gun send off. */
    public static final RegistryObject<ThrowingWeaponItem> WAR_ARROW = ITEMS.register("war_arrow", () -> new ThrowingWeaponItem(new Item.Properties(), ThrowStats.WAR_ARROW, 0f, 0f, null, false));
    public static final RegistryObject<ThrowingWeaponItem> BULLET = ITEMS.register("bullet", () -> new ThrowingWeaponItem(new Item.Properties(), ThrowStats.BULLET, 0f, 0f, null, false));

    public static final RegistryObject<EntityType<TripWire>> TRIP_WIRE = ENTITIES.register("trip_wire", () -> EntityType.Builder.<TripWire>of(TripWire::new, MobCategory.MISC)
            .sized(0.25f, 0.25f).clientTrackingRange(4).updateInterval(20).fireImmune().build(Noirm.id("trip_wire").toString()));

    private WardrobeArms() {}

    private static <T extends Item> RegistryObject<T> item(String id, Supplier<T> factory) {
        RegistryObject<T> item = ITEMS.register(id, factory);
        ALL.add(item);
        return item;
    }

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        ENTITIES.register(modBus);
    }

    @SubscribeEvent
    public static void addArmsToCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.COMBAT) {
            ALL.forEach(item -> event.accept(item.get()));
        }
    }
}
