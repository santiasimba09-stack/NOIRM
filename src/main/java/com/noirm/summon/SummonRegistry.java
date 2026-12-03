package com.noirm.summon;

import com.noirm.Noirm;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** The summon system's items: the contract scroll and toad oil (the toad entity itself is {@code NoirmEntities.MYOBOKU_TOAD}). */
public final class SummonRegistry {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, Noirm.MOD_ID);

    public static final RegistryObject<Item> CONTRACT_SCROLL = ITEMS.register("summoning_contract",
            () -> new ContractScrollItem(new Item.Properties().stacksTo(1)));
    /** Toad oil from Myōboku: drink it for a head start on nature energy and a calmer stone (the Sage training's crutch). */
    public static final RegistryObject<Item> TOAD_OIL = ITEMS.register("toad_oil",
            () -> new ToadOilItem(new Item.Properties().stacksTo(16)));

    private SummonRegistry() {}

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        modBus.addListener(SummonRegistry::creativeTabs);
    }

    private static void creativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.TOOLS_AND_UTILITIES) {
            event.accept(CONTRACT_SCROLL);
        } else if (event.getTabKey() == CreativeModeTabs.FOOD_AND_DRINKS) {
            event.accept(TOAD_OIL);
        }
    }
}
