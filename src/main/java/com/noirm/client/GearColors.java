package com.noirm.client;

import com.noirm.Noirm;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterColorHandlersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Clothes' icons take the colours they are dyed in, and a colour seal's ink its own. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, bus = Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public final class GearColors {
    private GearColors() {}

    @SubscribeEvent
    public static void itemColors(RegisterColorHandlersEvent.Item event) {
        event.register((stack, tint) -> { // clothes: one grey picture for each colour they are worn in (tools/wear/gen_icons.py)
            var look = tint > 2 ? null : com.noirm.wear.Wearables.look(stack);
            if (look == null || look.garments().isEmpty()) {
                return -1;
            }
            return look.garments().get(0).colour((char) ('0' + tint)) | 0xFF000000;
        }, com.noirm.wear.WearItems.all().values().stream().map(net.minecraftforge.registries.RegistryObject::get).toArray(net.minecraft.world.level.ItemLike[]::new));
        event.register((stack, tint) -> tint == 1 ? com.noirm.dojutsu.ColourSealItem.color(stack) : -1, com.noirm.registry.NoirmItems.COLOUR_SEAL.get());
    }
}
