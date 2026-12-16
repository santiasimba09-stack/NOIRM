package com.noirm.dojutsu.kamui;

import com.noirm.Noirm;
import com.noirm.gear.GearItem;
import com.noirm.gear.GearMaterial;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.ArmorItem;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.feature.configurations.NoneFeatureConfiguration;
import net.minecraft.world.level.material.MapColor;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** The Kamui's things: its stone, the prisms that fill it, the vortex, and the eyepatch (docs/WAVE_EYES.md). */
public final class KamuiRegistry {
    private static final DeferredRegister<Block> BLOCKS = DeferredRegister.create(ForgeRegistries.BLOCKS, Noirm.MOD_ID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, Noirm.MOD_ID);
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, Noirm.MOD_ID);
    private static final DeferredRegister<Feature<?>> FEATURES = DeferredRegister.create(Registries.FEATURE, Noirm.MOD_ID);

    /** The pale grey stone of the Kamui's prisms (hard as obsidian: the dimension isn't for mining). */
    public static final RegistryObject<Block> KAMUI_STONE = BLOCKS.register("kamui_stone",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.STONE).strength(50f, 1200f)
                    .sound(SoundType.DEEPSLATE).requiresCorrectToolForDrops()));
    /** Its shaded underside. */
    public static final RegistryObject<Block> KAMUI_STONE_DARK = BLOCKS.register("kamui_stone_dark",
            () -> new Block(BlockBehaviour.Properties.of().mapColor(MapColor.COLOR_GRAY).strength(50f, 1200f)
                    .sound(SoundType.DEEPSLATE).requiresCorrectToolForDrops()));

    public static final RegistryObject<Item> KAMUI_STONE_ITEM = ITEMS.register("kamui_stone",
            () -> new BlockItem(KAMUI_STONE.get(), new Item.Properties()));
    public static final RegistryObject<Item> KAMUI_STONE_DARK_ITEM = ITEMS.register("kamui_stone_dark",
            () -> new BlockItem(KAMUI_STONE_DARK.get(), new Item.Properties()));

    /** A plain cloth eyepatch: covers a transplanted eye (like the slanted forehead protector) so it can rest. */
    public static final RegistryObject<Item> EYEPATCH = ITEMS.register("eyepatch",
            () -> new GearItem(GearMaterial.CLOTH, ArmorItem.Type.HELMET, "eyepatch", new Item.Properties()));

    public static final RegistryObject<EntityType<KamuiVortex>> KAMUI_VORTEX = ENTITIES.register("kamui_vortex",
            () -> EntityType.Builder.<KamuiVortex>of(KamuiVortex::new, MobCategory.MISC)
                    .sized(0.5f, 0.5f).clientTrackingRange(8).updateInterval(1).noSummon().fireImmune()
                    .build(Noirm.id("kamui_vortex").toString()));

    public static final RegistryObject<Feature<NoneFeatureConfiguration>> KAMUI_BOXES = FEATURES.register("kamui_boxes", KamuiBoxesFeature::new);

    private KamuiRegistry() {}

    public static void register(IEventBus modBus) {
        BLOCKS.register(modBus);
        ITEMS.register(modBus);
        ENTITIES.register(modBus);
        FEATURES.register(modBus);
        modBus.addListener(KamuiRegistry::creativeTabs);
    }

    private static void creativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.COMBAT) {
            event.accept(EYEPATCH);
        } else if (event.getTabKey() == CreativeModeTabs.NATURAL_BLOCKS) {
            event.accept(KAMUI_STONE_ITEM);
            event.accept(KAMUI_STONE_DARK_ITEM);
        }
    }
}
