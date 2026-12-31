package com.senrigan.client;

import com.noirm.client.LandClient;
import com.noirm.client.run.NoirmWorldScreen;
import com.senrigan.Senrigan;
import com.senrigan.client.far.FarView;
import com.senrigan.client.map.WorldSketch;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** New worlds are the new land, and their map lies on NOIRM's world table. */
@Mod.EventBusSubscriber(modid = Senrigan.ID, value = Dist.CLIENT, bus = Mod.EventBusSubscriber.Bus.MOD)
public final class SenriganClient {
    private SenriganClient() {}

    @SubscribeEvent
    public static void senriganSetup(FMLClientSetupEvent event) {
        LandClient.newWorlds = ResourceKey.create(Registries.WORLD_PRESET, Senrigan.id("senrigan"));
        NoirmWorldScreen.picture = new WorldSketch();
        com.noirm.client.speed.SpeedScreen.far = com.senrigan.client.far.FarScreen::new;
        net.minecraftforge.fml.ModList.get().getModContainerById(Senrigan.ID).ifPresent(c -> c.registerExtensionPoint(net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory.class,
                () -> new net.minecraftforge.client.ConfigScreenHandler.ConfigScreenFactory((mc, back) -> new com.senrigan.client.far.FarScreen(back))));
    }

    @SubscribeEvent
    public static void senriganPictures(RegisterClientReloadListenersEvent event) {
        event.registerReloadListener((ResourceManagerReloadListener) m -> FarView.again());
    }
}
