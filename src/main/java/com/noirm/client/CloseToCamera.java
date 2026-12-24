package com.noirm.client;

import com.noirm.Noirm;
import net.minecraft.client.Minecraft;
import net.minecraft.world.entity.LivingEntity;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Fights are played from behind: whoever stands with their head in the camera isn't drawn while they do, or a mop of hair is all one sees. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class CloseToCamera {
    private static final double ROOM = 0.55;

    @SubscribeEvent
    public static void headInTheCamera(RenderLivingEvent.Pre<?, ?> event) {
        Minecraft mc = Minecraft.getInstance();
        LivingEntity body = event.getEntity();
        if (body == mc.player || body.level() != mc.level || mc.screen != null || mc.options.getCameraType().isFirstPerson() || mc.getCameraEntity() == body) {
            return;
        }
        if (body.getBoundingBox().inflate(ROOM, 0.35, ROOM).contains(mc.gameRenderer.getMainCamera().getPosition())) {
            event.setCanceled(true);
        }
    }

    private CloseToCamera() {
    }
}
