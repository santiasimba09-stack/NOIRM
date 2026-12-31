package com.noirm.client.workout;

import com.noirm.Noirm;
import net.minecraft.client.Minecraft;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.ClientPlayerNetworkEvent;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Keeps the training people see going, tick by tick. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class GymTicks {
    private GymTicks() {}

    @SubscribeEvent
    public static void gymTick(TickEvent.ClientTickEvent event) {
        if (event.phase == TickEvent.Phase.END && !Minecraft.getInstance().isPaused()) {
            GymView.tick();
        }
    }

    @SubscribeEvent
    public static void gymLeft(ClientPlayerNetworkEvent.LoggingOut event) {
        GymView.clear();
    }
}
