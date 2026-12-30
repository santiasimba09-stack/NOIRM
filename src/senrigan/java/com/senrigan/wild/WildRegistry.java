package com.senrigan.wild;

import com.senrigan.Senrigan;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacements;
import net.minecraft.world.item.CreativeModeTabs;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraftforge.common.ForgeSpawnEggItem;
import net.minecraftforge.event.BuildCreativeModeTabContentsEvent;
import net.minecraftforge.event.entity.EntityAttributeCreationEvent;
import net.minecraftforge.event.entity.SpawnPlacementRegisterEvent;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.EnumMap;
import java.util.Map;

/** The new land's animals: their types, attributes, eggs and where they may appear (how often: the biomes, gen_senrigan.py). */
public final class WildRegistry {
    private static final DeferredRegister<EntityType<?>> TYPES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, Senrigan.ID);
    private static final DeferredRegister<Item> ITEMS = DeferredRegister.create(ForgeRegistries.ITEMS, Senrigan.ID);
    public static final Map<WildKind, RegistryObject<EntityType<WildBeast>>> ALL = new EnumMap<>(WildKind.class);
    private static final Map<WildKind, RegistryObject<Item>> EGGS = new EnumMap<>(WildKind.class);

    public static final RegistryObject<EntityType<WildBeast>> BOAR = put(WildKind.BOAR, MobCategory.CREATURE, 1.05f, 1.05f, 0x4E392A, 0xE2D8BE),
            TANUKI = put(WildKind.TANUKI, MobCategory.CREATURE, .6f, .62f, 0x8A6E50, 0x30241F),
            MONKEY = put(WildKind.MONKEY, MobCategory.CREATURE, .6f, .85f, 0x8C7F6A, 0xC2604E),
            GIANT_SALAMANDER = put(WildKind.GIANT_SALAMANDER, MobCategory.CREATURE, 1.7f, .95f, 0x4A3C2C, 0x94846A),
            GIANT_CENTIPEDE = put(WildKind.GIANT_CENTIPEDE, MobCategory.MONSTER, 1.3f, .85f, 0x1C1212, 0xB8641C);

    private WildRegistry() {}

    private static RegistryObject<EntityType<WildBeast>> put(WildKind kind, MobCategory group, float wide, float high, int shell, int spots) {
        var type = TYPES.<EntityType<WildBeast>>register(kind.id(), () -> EntityType.Builder.<WildBeast>of((t, level) -> new WildBeast(t, level, kind), group)
                .sized(wide, high).clientTrackingRange(10).build(Senrigan.id(kind.id()).toString()));
        ALL.put(kind, type);
        EGGS.put(kind, ITEMS.register(kind.id() + "_spawn_egg", () -> new ForgeSpawnEggItem(type, shell, spots, new Item.Properties())));
        return type;
    }

    public static void register(IEventBus bus) {
        TYPES.register(bus);
        ITEMS.register(bus);
        bus.addListener(WildRegistry::attributes);
        bus.addListener(WildRegistry::places);
        bus.addListener(WildRegistry::tab);
    }

    private static void attributes(EntityAttributeCreationEvent event) {
        ALL.forEach((kind, type) -> event.put(type.get(), WildBeast.attributes(kind).build()));
    }

    private static void places(SpawnPlacementRegisterEvent event) {
        ALL.forEach((kind, type) -> event.register(type.get(), kind == WildKind.GIANT_SALAMANDER ? SpawnPlacements.Type.NO_RESTRICTIONS : SpawnPlacements.Type.ON_GROUND,
                kind == WildKind.GIANT_SALAMANDER ? Heightmap.Types.OCEAN_FLOOR : Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, WildBeast::spawns, SpawnPlacementRegisterEvent.Operation.REPLACE));
    }

    private static void tab(BuildCreativeModeTabContentsEvent event) {
        if (event.getTabKey() == CreativeModeTabs.SPAWN_EGGS) {
            EGGS.values().forEach(event::accept);
        }
    }
}
