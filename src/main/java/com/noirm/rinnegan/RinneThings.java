package com.noirm.rinnegan;

import com.noirm.Noirm;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** What the Rinnegan adds to the game's lists. */
public final class RinneThings {
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, Noirm.MOD_ID);

    public static final RegistryObject<EntityType<LittleMoon>> LITTLE_MOON = ENTITIES.register("little_moon",
            () -> EntityType.Builder.<LittleMoon>of(LittleMoon::new, MobCategory.MISC).sized(1f, 1f).clientTrackingRange(20).updateInterval(20).fireImmune()
                    .build(Noirm.id("little_moon").toString()));

    public static final RegistryObject<EntityType<RinneDoor>> DOOR = ENTITIES.register("rinne_door",
            () -> EntityType.Builder.<RinneDoor>of(RinneDoor::new, MobCategory.MISC).sized(2.7f, 3.8f).clientTrackingRange(8).updateInterval(20).fireImmune()
                    .build(Noirm.id("rinne_door").toString()));

    private RinneThings() {}

    public static void register(IEventBus bus) {
        ENTITIES.register(bus);
    }
}
