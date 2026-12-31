package com.noirm.wear;

import com.noirm.Noirm;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.LinkedHashMap;
import java.util.Map;

/** One item for every garment that is worn by itself (wear/wardrobe.json), and a creative tab with all clothes. */
public final class WearItems {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, Noirm.MOD_ID);
    private static final DeferredRegister<CreativeModeTab> TABS = DeferredRegister.create(Registries.CREATIVE_MODE_TAB, Noirm.MOD_ID);
    private static final Map<String, RegistryObject<Item>> ALL = new LinkedHashMap<>();

    static {
        for (Garment g : Wardrobe.all()) {
            if (g.item()) {
                ALL.put(g.id(), ITEMS.register(g.id(), () -> new WearItem(g.id(), new Item.Properties())));
            }
        }
        for (String id : SpecialPieces.all().keySet()) {
            ALL.put(id, ITEMS.register(id, () -> new SpecialPieces.PieceItem(id)));
        }
        TABS.register("clothes", () -> CreativeModeTab.builder().title(Component.translatable("itemGroup.noirm.clothes"))
                .icon(() -> new ItemStack(ALL.values().iterator().next().get()))
                .displayItems((parameters, out) -> {
                    ALL.values().forEach(i -> out.accept(i.get()));
                    com.noirm.gear.NoirmGear.ALL.forEach(i -> out.accept(i.get()));
                }).build());
    }

    private WearItems() {}

    public static Item get(String garment) {
        return ALL.get(garment).get();
    }

    public static Map<String, RegistryObject<Item>> all() {
        return ALL;
    }

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
        SpecialPieces.register(modBus);
        TABS.register(modBus);
    }
}
