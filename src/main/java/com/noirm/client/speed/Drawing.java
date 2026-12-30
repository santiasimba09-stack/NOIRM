package com.noirm.client.speed;

import com.noirm.Noirm;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.client.event.RenderLivingEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** Whether the body being drawn right now is drawn simply ({@link Speed#simple}): asked once for each body, read by all its layers. */
@Mod.EventBusSubscriber(modid = Noirm.MOD_ID, value = Dist.CLIENT)
public final class Drawing {
    private static boolean simple;

    private Drawing() {}

    public static boolean simple() {
        return simple;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void drawingBegins(RenderLivingEvent.Pre<?, ?> event) {
        simple = Speed.simple(event.getEntity());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void drawingEnds(RenderLivingEvent.Post<?, ?> event) {
        simple = false;
    }

    @SubscribeEvent
    public static void drawingStage(RenderLevelStageEvent event) {
        simple = false; // (somebody cancelled in the middle)
    }
}
