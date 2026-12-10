package com.noirm.amado;

import com.noirm.Noirm;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** Amado's items (docs/WAVE_GENETICS.md, G2). */
public final class AmadoRegistry {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, Noirm.MOD_ID);

    /** Kara lab notes: the "secrets" Amado trades for (found in his labs' chests; Kara intel). */
    public static final RegistryObject<Item> LAB_NOTES = ITEMS.register("lab_notes",
            () -> new Item(new Item.Properties().rarity(Rarity.UNCOMMON)));

    private AmadoRegistry() {}

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        modBus.addListener(AmadoRegistry::creativeTabs);
        Amado.init();
    }

    private static void creativeTabs(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.INGREDIENTS) {
            event.accept(LAB_NOTES);
        }
    }
}
