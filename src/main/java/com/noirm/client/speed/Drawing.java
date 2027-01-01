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
    /** The world is being drawn, seen from the camera: every body's corners are counted from the eye. */
    private static boolean world;
    private static boolean eye;
    private static int whole, far, wholeBefore, farBefore;

    private Drawing() {}

    public static boolean simple() {
        return simple;
    }

    /**
     * Whether corners are counted from the eye that looks at them, so a face that looks away can be left out before it is written. Not in a
     * screen (no eye there, everything is seen from the front) nor while a shader pack draws shadows (the sun looks).
     */
    public static boolean fromEye() {
        return eye;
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
        eye = world && !Speed.inShadowPass();
        if (simple) {
            far++;
        } else {
            whole++;
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void drawingEnds(RenderLivingEvent.Post<?, ?> event) {
        simple = eye = false;
    }

    @SubscribeEvent
    public static void drawingStage(RenderLevelStageEvent event) {
        simple = eye = false; // (somebody cancelled in the middle)
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            world = false;
        }
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_SKY) {
            world = true;
            wholeBefore = whole;
            farBefore = far;
            whole = far = 0;
        }
    }
}
