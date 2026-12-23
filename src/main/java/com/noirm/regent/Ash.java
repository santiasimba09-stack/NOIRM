package com.noirm.regent;

import com.noirm.Noirm;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

/** What the ash field adds to the game. */
public final class Ash {
    private static final DeferredRegister<EntityType<?>> ENTITIES = DeferredRegister.create(ForgeRegistries.ENTITY_TYPES, Noirm.MOD_ID);

    public static final RegistryObject<EntityType<FallingStar>> FALLING_STAR = ENTITIES.register("falling_star",
            () -> EntityType.Builder.<FallingStar>of(FallingStar::new, MobCategory.MISC).sized(1.3f, 1.3f).clientTrackingRange(16).updateInterval(20).fireImmune()
                    .build(Noirm.id("falling_star").toString()));

    private Ash() {}

    public static void register(IEventBus bus) {
        ENTITIES.register(bus);
    }
}
