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
    private static int whole, far, wholeBefore, farBefore;

    private Drawing() {}

    public static boolean simple() {
        return simple;
    }

    /** Bodies drawn whole in the last frame. */
    public static int whole() {
        return wholeBefore;
    }

    /** Bodies drawn simply in the last frame. */
    public static int far() {
        return farBefore;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void drawingBegins(RenderLivingEvent.Pre<?, ?> event) {
        simple = Speed.simple(event.getEntity());
        if (simple) {
            far++;
        } else {
            whole++;
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void drawingEnds(RenderLivingEvent.Post<?, ?> event) {
        simple = false;
    }

    @SubscribeEvent
    public static void drawingStage(RenderLevelStageEvent event) {
        simple = false; // (somebody cancelled in the middle)
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            wholeBefore = whole;
            farBefore = far;
            whole = far = 0;
        }
    }
}
