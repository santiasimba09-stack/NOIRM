package com.noirm.clanlife;

import com.noirm.Noirm;
import com.noirm.registry.NoirmBlocks;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** What the great clans' life adds to the registries besides blocks and items (docs/WAVE_BOTH_EYES.md). */
public final class ClanRegistry {
    private static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITIES = DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, Noirm.MOD_ID);

    public static final RegistryObject<BlockEntityType<NakaTabletBlock.Stone>> TABLET_ENTITY = BLOCK_ENTITIES.register("naka_tablet",
            () -> BlockEntityType.Builder.of(NakaTabletBlock.Stone::new, NoirmBlocks.NAKA_TABLET.get()).build(null));

    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, Noirm.MOD_ID);

    /** Ties up whoever has given up (clanlife/Arrests). */
    public static final RegistryObject<Item> ARREST_ROPE = ITEMS.register("arrest_rope", () -> new RopeItem(new Item.Properties().stacksTo(4)));
    /** The Uchiha's war fan: a gift, never sold (clanlife/WarFanItem). */
    public static final RegistryObject<WarFanItem> WAR_FAN = ITEMS.register("war_fan",
            () -> new WarFanItem(new Item.Properties().rarity(net.minecraft.world.item.Rarity.EPIC).fireResistant()));

    private ClanRegistry() {}

    public static void register(IEventBus modBus) {
        BLOCK_ENTITIES.register(modBus);
        ITEMS.register(modBus);
        modBus.addListener(ClanRegistry::tab);
    }

    private static void tab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.COMBAT) {
            event.accept(WAR_FAN);
        } else if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(ARREST_ROPE);
        }
    }
}
