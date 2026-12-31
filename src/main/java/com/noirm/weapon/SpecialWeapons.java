package com.noirm.weapon;

import com.noirm.Noirm;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.ArrayList;
import java.util.List;

/**
 * Special weapons (see {@code docs/WEAPONS.md}, "Special weapons"): the kusarigama, and the numbers of what fans and chains do. The five early
 * legendary blades went in 0.65.0; the famous ones ({@link MistBlades}) took their place. Effects: {@link SpecialWeaponEvents}.
 */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class SpecialWeapons {
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, Noirm.MOD_ID);
    /** Every special weapon, in creative-tab order. */
    public static final List<RegistryObject<SpecialWeaponItem>> ALL = new ArrayList<>();

    // ---- effect numbers ----
    /** The giant fan: how hard a hit blows the target back (horizontal, then up). */
    public static final double GALE_PUSH = 1.1;
    public static final double GALE_LIFT = 0.25;
    /** Speed a reflected projectile flies back at (× its own). */
    public static final double REFLECT_SPEED = 1.0;
    /** Kusarigama: pull strength, and the distance beyond which it pulls. */
    public static final double CHAIN_PULL = 0.55;
    public static final double CHAIN_MIN_DISTANCE = 2.5;

    /** 5 damage, 1.4 swings/s, its own moveset, +2 reach. Drags the target in. */
    public static final RegistryObject<SpecialWeaponItem> KUSARIGAMA = item("kusarigama",
            () -> new SpecialWeaponItem(WeaponTiers.NINJATO, 2, -2.6f, Moveset.CHAIN, 2.0, SpecialWeaponItem.Power.CHAIN,
                    new Item.Properties().rarity(Rarity.UNCOMMON)));

    private SpecialWeapons() {}

    private static RegistryObject<SpecialWeaponItem> item(String id, java.util.function.Supplier<SpecialWeaponItem> factory) {
        RegistryObject<SpecialWeaponItem> item = ITEMS.register(id, factory);
        ALL.add(item);
        return item;
    }

    public static void register(IEventBus modBus) {
        ITEMS.register(modBus);
    }

    /** Worlds from before: each of the five becomes the nearest honest weapon. */
    @Mod.EventBusSubscriber(modid = Noirm.MOD_ID)
    public static final class OldNames {
        private static final java.util.Map<String, java.util.function.Supplier<? extends Item>> NOW = java.util.Map.of(
                "crescent_cleaver", NinjaBlades.NODACHI, "sharkskin_greatsword", NinjaBlades.NODACHI, "thunder_fangs", NinjaBlades.KATANA,
                "reedcutter", NinjaBlades.KATANA, "gale_gunbai", WardrobeArms.GIANT_FAN);

        private OldNames() {}

        @SubscribeEvent
        public static void renamed(net.minecraftforge.registries.MissingMappingsEvent event) {
            event.getMappings(ForgeRegistries.Keys.ITEMS, Noirm.MOD_ID).forEach(m -> {
                var now = NOW.get(m.getKey().getPath());
                if (now != null) {
                    m.remap(now.get());
                }
            });
        }
    }

    @SubscribeEvent
    public static void addToCreativeTab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.COMBAT) {
            ALL.forEach(item -> event.accept(item.get()));
        }
    }
}
